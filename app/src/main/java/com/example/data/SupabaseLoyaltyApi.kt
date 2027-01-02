package com.example.data

import com.example.domain.buildDailyActivitySeries
import com.example.domain.isInactiveSince
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Phase 2, 3 & 5 Supabase APIs: shop discovery, stamp requests, owner approval/rejection,
 * atomic reward redemption, history, customers, analytics, preferences, and notifications.
 */
class SupabaseLoyaltyApi(private val client: SupabaseClient) {

    suspend fun getParticipatingShops(): List<ShopWithOffer> = withContext(Dispatchers.IO) {
        val token = client.getCurrentSession()?.accessToken
        client.ensureConfigured()
        val bizResponse = client.request(
            "GET",
            "/rest/v1/businesses?select=id,name,description,address,category,phone,operating_hours,latitude,longitude,inactive_reminder_days,request_cooldown_minutes,created_at&order=name.asc",
            null,
            token,
        )
        val progResponse = client.request(
            "GET",
            "/rest/v1/loyalty_programs?is_active=eq.true&order=version.desc",
            null,
            token,
        )
        val progMap = mutableMapOf<String, LoyaltyProgramRow>()
        val progArray = JSONArray(progResponse)
        for (i in 0 until progArray.length()) {
            val program = client.parseProgram(progArray.getJSONObject(i))
            if (program.businessId.isNotEmpty() && program.businessId !in progMap) {
                progMap[program.businessId] = program
            }
        }
        val bizArray = JSONArray(bizResponse)
        buildList {
            for (i in 0 until bizArray.length()) {
                val biz = client.parseBusiness(bizArray.getJSONObject(i))
                add(ShopWithOffer(business = biz, activeOffer = progMap[biz.id]))
            }
        }
    }

    suspend fun createStampRequest(
        businessId: String,
        idempotencyKey: String,
    ): CreateRequestResult = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_idempotency_key", idempotencyKey)
        }
        val response = client.request(
            "POST",
            "/rest/v1/rpc/create_stamp_request",
            body.toString(),
            session.accessToken,
        )
        val obj = JSONObject(response)
        CreateRequestResult(
            requestId = obj.getString("id"),
            status = obj.optString("status", "pending"),
            duplicate = obj.optBoolean("duplicate", false),
            businessName = obj.optString("business_name", "Shop"),
            expiresAt = obj.optString("expires_at", ""),
        )
    }

    suspend fun getCustomerCards(): List<LoyaltyCardSummary> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val uid = client.encodeParam(session.userId)
        val cardsJson = try {
            client.request(
                "GET",
                "/rest/v1/loyalty_cards?customer_id=eq.$uid&select=id,business_id,cycle_number,stamp_count,threshold_snapshot,reward_title_snapshot,status,created_at,businesses(name)&order=created_at.desc",
                null,
                session.accessToken,
            )
        } catch (_: Exception) {
            // Fallback without embedded businesses join in case of schema/embed issues
            client.request(
                "GET",
                "/rest/v1/loyalty_cards?customer_id=eq.$uid&select=id,business_id,cycle_number,stamp_count,threshold_snapshot,reward_title_snapshot,status,created_at&order=created_at.desc",
                null,
                session.accessToken,
            )
        }

        val pendingCardIds = mutableSetOf<String>()
        try {
            val reqJson = client.request(
                "GET",
                "/rest/v1/stamp_requests?customer_id=eq.$uid&status=eq.pending&select=loyalty_card_id",
                null,
                session.accessToken,
            )
            val reqArray = JSONArray(reqJson)
            for (i in 0 until reqArray.length()) {
                pendingCardIds.add(reqArray.getJSONObject(i).optString("loyalty_card_id"))
            }
        } catch (_: Exception) {
            // Non-fatal: still render customer cards even if pending-request lookup fails
        }

        val unlockedRewardMap = mutableMapOf<String, String>()
        try {
            val rewardJson = client.request(
                "GET",
                "/rest/v1/rewards?customer_id=eq.$uid&status=eq.unlocked&select=id,loyalty_card_id",
                null,
                session.accessToken,
            )
            val rewardArray = JSONArray(rewardJson)
            for (i in 0 until rewardArray.length()) {
                val r = rewardArray.getJSONObject(i)
                unlockedRewardMap[r.optString("loyalty_card_id")] = r.optString("id")
            }
        } catch (_: Exception) {
            // Non-fatal: still render customer cards even if reward lookup fails
        }

        // Reconcile stamp totals from the authoritative ledger so customer & owner always agree
        val ledgerSumByCard = mutableMapOf<String, Int>()
        try {
            val txJson = client.request(
                "GET",
                "/rest/v1/stamp_transactions?customer_id=eq.$uid&select=loyalty_card_id,delta",
                null,
                session.accessToken,
            )
            val txArray = JSONArray(txJson)
            for (i in 0 until txArray.length()) {
                val tx = txArray.getJSONObject(i)
                val cid = tx.optString("loyalty_card_id")
                if (cid.isNotBlank()) {
                    ledgerSumByCard[cid] = (ledgerSumByCard[cid] ?: 0) + tx.optInt("delta", 0)
                }
            }
        } catch (_: Exception) {
            // Non-fatal: fall back to loyalty_cards.stamp_count
        }

        val array = JSONArray(cardsJson)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.getString("id")
                val threshold = obj.optInt("threshold_snapshot", 1).coerceAtLeast(1)
                val storedCount = obj.optInt("stamp_count", 0).coerceAtLeast(0)
                val reconciledCount = if (id in ledgerSumByCard) {
                    (ledgerSumByCard[id] ?: 0).coerceIn(0, threshold)
                } else {
                    storedCount.coerceAtMost(threshold)
                }
                val bizName = obj.optJSONObject("businesses")?.optString("name").orEmpty().ifBlank { "Shop" }
                add(
                    LoyaltyCardSummary(
                        id = id,
                        businessId = obj.getString("business_id"),
                        businessName = bizName,
                        cycleNumber = obj.optInt("cycle_number", 1),
                        stampCount = reconciledCount,
                        threshold = threshold,
                        rewardTitle = obj.optString("reward_title_snapshot", "Reward"),
                        status = obj.optString("status", "active"),
                        hasPendingRequest = id in pendingCardIds,
                        unlockedRewardId = unlockedRewardMap[id],
                        createdAt = obj.optString("created_at", ""),
                    )
                )
            }
        }
    }

    suspend fun getCustomerHistory(): List<HistoryEvent> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val uid = client.encodeParam(session.userId)
        val reqJson = client.request(
            "GET",
            "/rest/v1/stamp_requests?customer_id=eq.$uid&select=id,status,rejection_reason,created_at,businesses(name)&order=created_at.desc&limit=50",
            null,
            session.accessToken,
        )
        val rewJson = client.request(
            "GET",
            "/rest/v1/rewards?customer_id=eq.$uid&select=id,reward_title,status,unlocked_at,redeemed_at,businesses(name)&order=unlocked_at.desc&limit=50",
            null,
            session.accessToken,
        )
        val txJson = client.request(
            "GET",
            "/rest/v1/stamp_transactions?customer_id=eq.$uid&entry_type=in.(reversal,referral_bonus)&select=id,entry_type,delta,reason,created_at,businesses(name)&order=created_at.desc&limit=35",
            null,
            session.accessToken,
        )

        val events = mutableListOf<HistoryEvent>()
        val reqArray = JSONArray(reqJson)
        for (i in 0 until reqArray.length()) {
            val obj = reqArray.getJSONObject(i)
            val bizName = obj.optJSONObject("businesses")?.optString("name").orEmpty().ifBlank { "Shop" }
            val status = obj.optString("status", "pending")
            val reason = obj.optNullableString("rejection_reason")
            val title = when (status) {
                "approved" -> "+1 stamp approved"
                "rejected" -> "Stamp request declined"
                "expired" -> "Stamp request expired"
                else -> "Stamp request pending"
            }
            events.add(
                HistoryEvent(
                    id = "req_${obj.getString("id")}",
                    businessName = bizName,
                    title = title,
                    subtitle = reason ?: "Status: $status",
                    status = status,
                    timestamp = obj.optString("created_at", ""),
                )
            )
        }

        val rewArray = JSONArray(rewJson)
        for (i in 0 until rewArray.length()) {
            val obj = rewArray.getJSONObject(i)
            val bizName = obj.optJSONObject("businesses")?.optString("name").orEmpty().ifBlank { "Shop" }
            val rewardTitle = obj.optString("reward_title", "Free reward")
            val status = obj.optString("status", "unlocked")
            val redeemedAt = obj.optNullableString("redeemed_at")
            events.add(
                HistoryEvent(
                    id = "rew_${obj.getString("id")}",
                    businessName = bizName,
                    title = if (status == "redeemed") "Reward redeemed: $rewardTitle" else "Reward unlocked: $rewardTitle",
                    subtitle = if (status == "redeemed") "Redeemed at shop" else "Ready to redeem",
                    status = status,
                    timestamp = redeemedAt ?: obj.optString("unlocked_at", ""),
                )
            )
        }

        val txArray = JSONArray(txJson)
        for (i in 0 until txArray.length()) {
            val obj = txArray.getJSONObject(i)
            val bizName = obj.optJSONObject("businesses")?.optString("name").orEmpty().ifBlank { "Shop" }
            val entryType = obj.optString("entry_type", "reversal")
            val delta = obj.optInt("delta", -1)
            val isReferralBonus = entryType == "referral_bonus"
            events.add(
                HistoryEvent(
                    id = "tx_${obj.getString("id")}",
                    businessName = bizName,
                    title = if (isReferralBonus) "Referral bonus (+$delta stamp)" else "Stamp reversed ($delta)",
                    subtitle = obj.optNullableString("reason") ?: if (isReferralBonus) "Bring a Friend reward" else "Adjustment by owner",
                    status = if (isReferralBonus) "approved" else "reversal",
                    timestamp = obj.optString("created_at", ""),
                )
            )
        }

        events.sortedByDescending { it.timestamp }
    }

    suspend fun getOwnerRequests(businessId: String): List<StampRequestRow> =
        withContext(Dispatchers.IO) {
            val session = client.requireSession()
            val bid = client.encodeParam(businessId)
            val json = client.request(
                "GET",
                "/rest/v1/stamp_requests?business_id=eq.$bid&status=eq.pending&select=id,business_id,loyalty_card_id,customer_id,status,confirmed_spend,rejection_reason,expires_at,created_at,profiles!stamp_requests_customer_id_fkey(full_name,email),loyalty_cards(loyalty_programs(rule_type,min_spend_amount))&order=created_at.asc",
                null,
                session.accessToken,
            )
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val profile = obj.optJSONObject("profiles")
                    val program = obj.optJSONObject("loyalty_cards")?.optJSONObject("loyalty_programs")
                    add(
                        StampRequestRow(
                            id = obj.getString("id"),
                            businessId = obj.getString("business_id"),
                            loyaltyCardId = obj.getString("loyalty_card_id"),
                            customerId = obj.getString("customer_id"),
                            customerName = profile?.optNullableString("full_name") ?: "Customer",
                            customerEmail = profile?.optNullableString("email").orEmpty(),
                            status = obj.optString("status", "pending"),
                            ruleType = program?.optString("rule_type", "stamps") ?: "stamps",
                            minSpendAmount = program?.let {
                                if (it.has("min_spend_amount") && !it.isNull("min_spend_amount")) {
                                    it.optDouble("min_spend_amount").takeIf { d -> !d.isNaN() }
                                } else null
                            },
                            expiresAt = obj.optString("expires_at", ""),
                            createdAt = obj.optString("created_at", ""),
                        )
                    )
                }
            }
        }

    suspend fun approveStampRequest(
        requestId: String,
        confirmedSpend: Double? = null,
        stampCount: Int = 1,
    ): ApproveRequestResult = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val safeStamps = stampCount.coerceIn(1, 10)
        val body = JSONObject().apply {
            put("p_request_id", requestId)
            put("p_confirmed_spend", confirmedSpend ?: JSONObject.NULL)
            put("p_stamp_count", safeStamps)
        }
        val response = client.request(
            "POST",
            "/rest/v1/rpc/approve_stamp_request",
            body.toString(),
            session.accessToken,
        )
        val obj = JSONObject(response)
        ApproveRequestResult(
            requestId = obj.optString("request_id", requestId),
            stampCount = obj.optInt("stamp_count", 0),
            threshold = obj.optInt("threshold", 1),
            rewardUnlocked = obj.optBoolean("reward_unlocked", false),
            stampsGranted = obj.optInt("stamps_granted", safeStamps),
            referralBonusAwarded = obj.optBoolean("referral_bonus_awarded", false),
            referralStatus = obj.optString("referral_status", if (obj.optBoolean("referral_bonus_awarded", false)) "rewarded" else "none"),
        )
    }

    suspend fun rejectStampRequest(requestId: String, reason: String? = null) =
        withContext(Dispatchers.IO) {
            val session = client.requireSession()
            val body = JSONObject().apply {
                put("p_request_id", requestId)
                put("p_reason", reason?.trim()?.ifEmpty { null } ?: JSONObject.NULL)
            }
            client.request(
                "POST",
                "/rest/v1/rpc/reject_stamp_request",
                body.toString(),
                session.accessToken,
            )
        }

    suspend fun getOwnerRecentApprovals(businessId: String): List<RecentApprovalRow> =
        withContext(Dispatchers.IO) {
            val session = client.requireSession()
            val bid = client.encodeParam(businessId)
            val stampJson = client.request(
                "GET",
                "/rest/v1/stamp_transactions?business_id=eq.$bid&entry_type=eq.stamp&select=id,business_id,loyalty_card_id,customer_id,delta,created_at,profiles!stamp_transactions_customer_id_fkey(full_name,email),loyalty_cards(status)&order=created_at.desc&limit=15",
                null,
                session.accessToken,
            )
            val revJson = client.request(
                "GET",
                "/rest/v1/stamp_transactions?business_id=eq.$bid&entry_type=eq.reversal&select=reversal_of",
                null,
                session.accessToken,
            )
            val reversedIds = mutableSetOf<String>()
            val revArray = JSONArray(revJson)
            for (i in 0 until revArray.length()) {
                revArray.getJSONObject(i).optNullableString("reversal_of")?.let { reversedIds.add(it) }
            }
            val array = JSONArray(stampJson)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.getString("id")
                    val profile = obj.optJSONObject("profiles")
                    val cardStatus = obj.optJSONObject("loyalty_cards")?.optString("status", "active") ?: "active"
                    add(
                        RecentApprovalRow(
                            transactionId = id,
                            businessId = obj.getString("business_id"),
                            loyaltyCardId = obj.getString("loyalty_card_id"),
                            customerId = obj.getString("customer_id"),
                            customerName = profile?.optNullableString("full_name") ?: "Customer",
                            customerEmail = profile?.optNullableString("email").orEmpty(),
                            stampsGranted = obj.optInt("delta", 1).coerceAtLeast(1),
                            isReversed = id in reversedIds,
                            cardCompleted = cardStatus == "completed",
                            createdAt = obj.optString("created_at", ""),
                        )
                    )
                }
            }
        }

    suspend fun reverseStampTransaction(transactionId: String, reason: String) =
        withContext(Dispatchers.IO) {
            val session = client.requireSession()
            val trimmed = reason.trim()
            if (trimmed.length < 3) {
                throw SupabaseException("Please enter a short reason (at least 3 characters).")
            }
            val body = JSONObject().apply {
                put("p_transaction_id", transactionId)
                put("p_reason", trimmed.take(200))
            }
            client.request(
                "POST",
                "/rest/v1/rpc/reverse_stamp_transaction",
                body.toString(),
                session.accessToken,
            )
        }

    suspend fun getOwnerUnlockedRewards(businessId: String): List<RewardRow> =
        withContext(Dispatchers.IO) {
            val session = client.requireSession()
            val bid = client.encodeParam(businessId)
            val json = client.request(
                "GET",
                "/rest/v1/rewards?business_id=eq.$bid&status=eq.unlocked&select=id,business_id,loyalty_card_id,customer_id,reward_title,status,unlocked_at,redeemed_at,profiles(full_name)&order=unlocked_at.asc",
                null,
                session.accessToken,
            )
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val profile = obj.optJSONObject("profiles")
                    add(
                        RewardRow(
                            id = obj.getString("id"),
                            businessId = obj.getString("business_id"),
                            loyaltyCardId = obj.getString("loyalty_card_id"),
                            customerId = obj.getString("customer_id"),
                            customerName = profile?.optNullableString("full_name") ?: "Customer",
                            rewardTitle = obj.optString("reward_title", "Reward"),
                            status = obj.optString("status", "unlocked"),
                            unlockedAt = obj.optString("unlocked_at", ""),
                            redeemedAt = obj.optNullableString("redeemed_at"),
                        )
                    )
                }
            }
        }

    suspend fun redeemReward(rewardId: String) = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().apply { put("p_reward_id", rewardId) }
        client.request("POST", "/rest/v1/rpc/redeem_reward", body.toString(), session.accessToken)
    }

    suspend fun getOwnerCustomersAndStats(
        businessId: String,
        inactiveReminderDays: Int = 15,
    ): Pair<List<CustomerSummary>, OwnerDashboardStats> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val bid = client.encodeParam(businessId)
        val cardsJson = client.request(
            "GET",
            "/rest/v1/loyalty_cards?business_id=eq.$bid&select=customer_id,cycle_number,stamp_count,threshold_snapshot,status,created_at,profiles(full_name,email)&order=created_at.desc",
            null,
            session.accessToken,
        )
        val txJson = client.request(
            "GET",
            "/rest/v1/stamp_transactions?business_id=eq.$bid&select=customer_id,entry_type,delta,created_at",
            null,
            session.accessToken,
        )
        val rewardsJson = client.request(
            "GET",
            "/rest/v1/rewards?business_id=eq.$bid&select=customer_id,status,redeemed_at",
            null,
            session.accessToken,
        )
        val pendingJson = client.request(
            "GET",
            "/rest/v1/stamp_requests?business_id=eq.$bid&status=eq.pending&select=id",
            null,
            session.accessToken,
        )

        val cardsArray = JSONArray(cardsJson)
        val txArray = JSONArray(txJson)
        val rewardsArray = JSONArray(rewardsJson)
        val pendingCount = JSONArray(pendingJson).length()

        val nameMap = mutableMapOf<String, String>()
        val emailMap = mutableMapOf<String, String>()
        val activeCardMap = mutableMapOf<String, Pair<Int, Int>>()
        val completedCyclesMap = mutableMapOf<String, Int>()
        val lastActivityMap = mutableMapOf<String, String>()
        val customerIds = mutableSetOf<String>()

        for (i in 0 until cardsArray.length()) {
            val obj = cardsArray.getJSONObject(i)
            val cid = obj.getString("customer_id")
            customerIds.add(cid)
            val profile = obj.optJSONObject("profiles")
            if (cid !in nameMap) nameMap[cid] = profile?.optNullableString("full_name") ?: "Customer"
            if (cid !in emailMap) emailMap[cid] = profile?.optNullableString("email").orEmpty()
            val status = obj.optString("status", "active")
            if (status == "completed") {
                completedCyclesMap[cid] = (completedCyclesMap[cid] ?: 0) + 1
            } else if (cid !in activeCardMap) {
                activeCardMap[cid] = obj.optInt("stamp_count", 0) to obj.optInt("threshold_snapshot", 1)
            }
            val created = obj.optString("created_at", "")
            if (created > (lastActivityMap[cid] ?: "")) lastActivityMap[cid] = created
        }

        val approvedStampsByCustomer = mutableMapOf<String, Int>()
        val stampTimestamps = mutableListOf<String>()
        var totalNetStamps = 0
        for (i in 0 until txArray.length()) {
            val obj = txArray.getJSONObject(i)
            val cid = obj.getString("customer_id")
            val delta = obj.optInt("delta", 0)
            val entryType = obj.optString("entry_type", "stamp")
            totalNetStamps += delta
            approvedStampsByCustomer[cid] = (approvedStampsByCustomer[cid] ?: 0) + delta
            val created = obj.optString("created_at", "")
            if (entryType == "stamp" && created.isNotBlank()) stampTimestamps.add(created)
            if (created > (lastActivityMap[cid] ?: "")) lastActivityMap[cid] = created
        }

        var unlockedTotal = 0
        var redeemedTotal = 0
        val redeemedTimestamps = mutableListOf<String>()
        val unlockedByCustomer = mutableMapOf<String, Int>()
        for (i in 0 until rewardsArray.length()) {
            val obj = rewardsArray.getJSONObject(i)
            val cid = obj.getString("customer_id")
            val status = obj.optString("status", "unlocked")
            unlockedTotal++
            if (status == "redeemed") {
                redeemedTotal++
                obj.optNullableString("redeemed_at")?.let { redeemedTimestamps.add(it) }
            } else {
                unlockedByCustomer[cid] = (unlockedByCustomer[cid] ?: 0) + 1
            }
        }

        val customers = customerIds.map { cid ->
            val (filled, threshold) = activeCardMap[cid] ?: (0 to 1)
            CustomerSummary(
                customerId = cid,
                name = nameMap[cid] ?: "Customer",
                email = emailMap[cid].orEmpty(),
                activeStamps = filled,
                activeThreshold = threshold,
                completedCycles = completedCyclesMap[cid] ?: 0,
                totalApprovedStamps = maxOf(0, approvedStampsByCustomer[cid] ?: 0),
                unlockedRewards = unlockedByCustomer[cid] ?: 0,
                lastActivity = lastActivityMap[cid].orEmpty(),
            )
        }.sortedByDescending { it.lastActivity }

        val safeDays = inactiveReminderDays.coerceIn(1, 180)
        val inactiveCount = customers.count {
            (it.totalApprovedStamps == 0 && it.unlockedRewards == 0) ||
                isInactiveSince(it.lastActivity, safeDays)
        }
        val activeCount = maxOf(0, customers.size - inactiveCount)
        val repeatCount = customers.count { it.totalApprovedStamps >= 2 || it.completedCycles >= 1 }
        val dailyActivity = buildDailyActivitySeries(stampTimestamps, redeemedTimestamps, days = 7)

        val stats = OwnerDashboardStats(
            registeredCustomers = customers.size,
            activeCustomers = activeCount,
            repeatCustomers = repeatCount,
            inactiveCustomers = inactiveCount,
            approvedStamps = maxOf(0, totalNetStamps),
            pendingRequests = pendingCount,
            rewardsUnlocked = unlockedTotal,
            rewardsRedeemed = redeemedTotal,
            inactiveThresholdDays = safeDays,
            dailyActivity = dailyActivity,
        )
        customers to stats
    }

    // ---- Phase 5: Customer preferences, notifications & reminders ----

    suspend fun getCustomerPreferences(): CustomerPreferences = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val uid = client.encodeParam(session.userId)
        val response = client.request(
            "GET",
            "/rest/v1/customer_preferences?user_id=eq.$uid&select=push_enabled,nearby_reminders_enabled,inactive_reminders_enabled&limit=1",
            null,
            session.accessToken,
        )
        val array = JSONArray(response)
        if (array.length() == 0) return@withContext CustomerPreferences()
        val obj = array.getJSONObject(0)
        CustomerPreferences(
            pushEnabled = obj.optBoolean("push_enabled", true),
            nearbyRemindersEnabled = obj.optBoolean("nearby_reminders_enabled", false),
            inactiveRemindersEnabled = obj.optBoolean("inactive_reminders_enabled", true),
        )
    }

    suspend fun saveCustomerPreferences(prefs: CustomerPreferences): CustomerPreferences =
        withContext(Dispatchers.IO) {
            val session = client.requireSession()
            val body = JSONObject().apply {
                put("user_id", session.userId)
                put("push_enabled", prefs.pushEnabled)
                put("nearby_reminders_enabled", prefs.nearbyRemindersEnabled)
                put("inactive_reminders_enabled", prefs.inactiveRemindersEnabled)
                put("updated_at", currentIsoUtc())
            }
            client.request(
                method = "POST",
                path = "/rest/v1/customer_preferences?on_conflict=user_id",
                jsonBody = body.toString(),
                accessToken = session.accessToken,
                extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"),
            )
            prefs
        }

    suspend fun getNotifications(): List<NotificationItem> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val uid = client.encodeParam(session.userId)
        val response = client.request(
            "GET",
            "/rest/v1/notification_history?user_id=eq.$uid&select=id,business_id,category,title,body,read_at,created_at,businesses(name)&order=created_at.desc&limit=50",
            null,
            session.accessToken,
        )
        val array = JSONArray(response)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(
                    NotificationItem(
                        id = obj.getString("id"),
                        businessId = obj.optNullableString("business_id"),
                        businessName = obj.optJSONObject("businesses")?.optNullableString("name"),
                        category = obj.optString("category", "general"),
                        title = obj.optString("title", "StampMate update"),
                        body = obj.optString("body", ""),
                        readAt = obj.optNullableString("read_at"),
                        createdAt = obj.optString("created_at", ""),
                    )
                )
            }
        }
    }

    suspend fun markNotificationRead(notificationId: String) = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val nid = client.encodeParam(notificationId)
        val uid = client.encodeParam(session.userId)
        val body = JSONObject().apply { put("read_at", currentIsoUtc()) }
        client.request(
            "PATCH",
            "/rest/v1/notification_history?id=eq.$nid&user_id=eq.$uid",
            body.toString(),
            session.accessToken,
        )
    }

    suspend fun markAllNotificationsRead() = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val uid = client.encodeParam(session.userId)
        val body = JSONObject().apply { put("read_at", currentIsoUtc()) }
        client.request(
            "PATCH",
            "/rest/v1/notification_history?user_id=eq.$uid&read_at=is.null",
            body.toString(),
            session.accessToken,
        )
    }

    suspend fun sendInactiveCustomerReminders(
        businessId: String,
        inactiveDays: Int,
    ): ReminderResult = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_inactive_days", inactiveDays.coerceIn(1, 180))
        }
        val response = client.request(
            "POST",
            "/rest/v1/rpc/send_inactive_customer_reminders",
            body.toString(),
            session.accessToken,
        )
        val obj = JSONObject(response)
        ReminderResult(
            sent = obj.optInt("sent", 0),
            skipped = obj.optInt("skipped", 0),
            inactiveDays = obj.optInt("inactive_days", inactiveDays),
        )
    }

    private fun currentIsoUtc(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date())
    }
}
