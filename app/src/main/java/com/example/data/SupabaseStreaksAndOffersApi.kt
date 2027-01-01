package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Phase 7 Supabase APIs:
 * - Daily customer streaks (24h expiry, owner approval, 3 free restorations)
 * - Shop offers & festival specials (owner CRUD + public customer discovery)
 */
class SupabaseStreaksAndOffersApi(private val client: SupabaseClient) {

    // ---- Customer Streaks ----

    suspend fun getCustomerStreaks(): List<CustomerStreakRow> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        // Primary path: server-authoritative Postgres now() via migration 006 RPC
        try {
            val rpcJson = client.request(
                "POST",
                "/rest/v1/rpc/get_customer_streaks",
                "{}",
                session.accessToken,
            )
            val fetchedAt = System.currentTimeMillis()
            val arr = JSONArray(rpcJson)
            return@withContext buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        CustomerStreakRow(
                            id = obj.getString("id"),
                            businessId = obj.getString("business_id"),
                            businessName = obj.optString("business_name", "Shop").ifBlank { "Shop" },
                            customerId = obj.getString("customer_id"),
                            currentStreak = obj.optInt("current_streak", 0),
                            longestStreak = obj.optInt("longest_streak", 0),
                            restorableStreak = obj.optInt("restorable_streak", 0),
                            freeRestoresRemaining = obj.optInt("free_restores_remaining", 3),
                            lastApprovedAt = obj.optNullableString("last_approved_at"),
                            hasPendingRequest = obj.optBoolean("has_pending_request", false),
                            serverActiveStreak = obj.optInt("effective_streak", 0),
                            serverRestorableStreak = obj.optInt("effective_restorable", 0),
                            serverIsExpired = obj.optBoolean("is_expired", true),
                            serverRemainingSeconds = obj.optInt("remaining_seconds", 0),
                            fetchedAtMillis = fetchedAt,
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Fallback for databases that have run 005 but not yet 006
        }

        val uid = client.encodeParam(session.userId)
        val rowsJson = client.request(
            "GET",
            "/rest/v1/customer_streaks?customer_id=eq.$uid&select=id,business_id,customer_id,current_streak,longest_streak,restorable_streak,free_restores_remaining,last_approved_at,businesses(name)&order=updated_at.desc",
            null,
            session.accessToken,
        )
        val pendingJson = client.request(
            "GET",
            "/rest/v1/streak_requests?customer_id=eq.$uid&status=eq.pending&select=business_id",
            null,
            session.accessToken,
        )
        val pendingBizIds = mutableSetOf<String>()
        val pendingArr = JSONArray(pendingJson)
        for (i in 0 until pendingArr.length()) {
            pendingBizIds.add(pendingArr.getJSONObject(i).optString("business_id"))
        }

        val arr = JSONArray(rowsJson)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val bizId = obj.getString("business_id")
                val bizName = obj.optJSONObject("businesses")?.optString("name").orEmpty().ifBlank { "Shop" }
                add(
                    CustomerStreakRow(
                        id = obj.getString("id"),
                        businessId = bizId,
                        businessName = bizName,
                        customerId = obj.getString("customer_id"),
                        currentStreak = obj.optInt("current_streak", 0),
                        longestStreak = obj.optInt("longest_streak", 0),
                        restorableStreak = obj.optInt("restorable_streak", 0),
                        freeRestoresRemaining = obj.optInt("free_restores_remaining", 3),
                        lastApprovedAt = obj.optNullableString("last_approved_at"),
                        hasPendingRequest = bizId in pendingBizIds,
                    )
                )
            }
        }
    }

    suspend fun getCustomerPendingStreakShopIds(): Set<String> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val uid = client.encodeParam(session.userId)
        val pendingJson = client.request(
            "GET",
            "/rest/v1/streak_requests?customer_id=eq.$uid&status=eq.pending&select=business_id",
            null,
            session.accessToken,
        )
        val result = mutableSetOf<String>()
        val arr = JSONArray(pendingJson)
        for (i in 0 until arr.length()) {
            result.add(arr.getJSONObject(i).optString("business_id"))
        }
        result
    }

    suspend fun requestStreakCheckin(businessId: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().put("p_business_id", businessId)
        val resp = client.request(
            "POST",
            "/rest/v1/rpc/request_streak_checkin",
            body.toString(),
            session.accessToken,
        )
        val obj = JSONObject(resp)
        obj.optBoolean("duplicate", false) to obj.optString("business_name", "Shop")
    }

    suspend fun restoreStreak(businessId: String): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().put("p_business_id", businessId)
        val resp = client.request(
            "POST",
            "/rest/v1/rpc/restore_streak",
            body.toString(),
            session.accessToken,
        )
        val obj = JSONObject(resp)
        obj.optInt("current_streak", 0) to obj.optInt("free_restores_remaining", 0)
    }

    // ---- Owner Streak Requests ----

    suspend fun getOwnerStreakRequests(businessId: String): List<StreakRequestRow> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val bid = client.encodeParam(businessId)
        val json = client.request(
            "GET",
            "/rest/v1/streak_requests?business_id=eq.$bid&status=eq.pending&select=id,business_id,customer_id,status,created_at&order=created_at.desc",
            null,
            session.accessToken,
        )
        val arr = JSONArray(json)
        if (arr.length() == 0) return@withContext emptyList()

        val customerIds = (0 until arr.length())
            .map { arr.getJSONObject(it).getString("customer_id") }
            .distinct()
        val profileMap = fetchProfileNames(customerIds, session.accessToken)

        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val cid = obj.getString("customer_id")
                val (name, email) = profileMap[cid] ?: ("Customer" to "")
                add(
                    StreakRequestRow(
                        id = obj.getString("id"),
                        businessId = obj.getString("business_id"),
                        customerId = cid,
                        customerName = name,
                        customerEmail = email,
                        status = obj.optString("status", "pending"),
                        createdAt = obj.optString("created_at", ""),
                    )
                )
            }
        }
    }

    suspend fun approveStreakRequest(requestId: String): Int = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().put("p_request_id", requestId)
        val resp = client.request(
            "POST",
            "/rest/v1/rpc/approve_streak_request",
            body.toString(),
            session.accessToken,
        )
        JSONObject(resp).optInt("current_streak", 1)
    }

    suspend fun rejectStreakRequest(requestId: String) = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().put("p_request_id", requestId)
        client.request(
            "POST",
            "/rest/v1/rpc/reject_streak_request",
            body.toString(),
            session.accessToken,
        )
        Unit
    }

    // ---- Shop Offers & Festival Specials ----

    suspend fun getPublicOffers(): List<ShopOfferRow> = withContext(Dispatchers.IO) {
        client.ensureConfigured()
        val token = client.getCurrentSession()?.accessToken
        val json = client.request(
            "GET",
            "/rest/v1/shop_offers?is_active=eq.true&select=id,business_id,offer_type,title,badge_text,description,valid_until,is_active,created_at,businesses(name)&order=created_at.desc&limit=60",
            null,
            token,
        )
        parseOffers(JSONArray(json))
    }

    suspend fun getBusinessOffers(businessId: String): List<ShopOfferRow> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val bid = client.encodeParam(businessId)
        val json = client.request(
            "GET",
            "/rest/v1/shop_offers?business_id=eq.$bid&select=id,business_id,offer_type,title,badge_text,description,valid_until,is_active,created_at,businesses(name)&order=created_at.desc",
            null,
            session.accessToken,
        )
        parseOffers(JSONArray(json))
    }

    suspend fun createShopOffer(
        businessId: String,
        offerType: String,
        title: String,
        badgeText: String?,
        description: String?,
        validUntil: String?,
    ): ShopOfferRow = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val safeType = if (offerType == "festival") "festival" else "offer"
        val cleanTitle = title.trim().take(80)
        require(cleanTitle.isNotEmpty()) { "Enter an offer title." }
        val body = JSONObject().apply {
            put("business_id", businessId)
            put("offer_type", safeType)
            put("title", cleanTitle)
            if (!badgeText.isNullOrBlank()) put("badge_text", badgeText.trim().take(28))
            if (!description.isNullOrBlank()) put("description", description.trim().take(220))
            if (!validUntil.isNullOrBlank()) put("valid_until", validUntil.trim().take(32))
            put("is_active", true)
        }
        val resp = client.request(
            "POST",
            "/rest/v1/shop_offers?select=id,business_id,offer_type,title,badge_text,description,valid_until,is_active,created_at,businesses(name)",
            body.toString(),
            session.accessToken,
            extraHeaders = mapOf("Prefer" to "return=representation"),
        )
        parseOffers(JSONArray(resp)).first()
    }

    suspend fun toggleShopOfferActive(offerId: String, active: Boolean) = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val oid = client.encodeParam(offerId)
        val body = JSONObject().put("is_active", active)
        client.request(
            "PATCH",
            "/rest/v1/shop_offers?id=eq.$oid",
            body.toString(),
            session.accessToken,
        )
        Unit
    }

    suspend fun deleteShopOffer(offerId: String) = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val oid = client.encodeParam(offerId)
        client.request(
            "DELETE",
            "/rest/v1/shop_offers?id=eq.$oid",
            null,
            session.accessToken,
        )
        Unit
    }

    private fun parseOffers(arr: JSONArray): List<ShopOfferRow> = buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val bizName = obj.optJSONObject("businesses")?.optString("name").orEmpty().ifBlank { "Shop" }
            add(
                ShopOfferRow(
                    id = obj.getString("id"),
                    businessId = obj.getString("business_id"),
                    businessName = bizName,
                    offerType = obj.optString("offer_type", "offer"),
                    title = obj.optString("title", "Special offer"),
                    badgeText = obj.optNullableString("badge_text"),
                    description = obj.optNullableString("description"),
                    validUntil = obj.optNullableString("valid_until"),
                    isActive = obj.optBoolean("is_active", true),
                    createdAt = obj.optString("created_at", ""),
                )
            )
        }
    }

    private fun fetchProfileNames(ids: List<String>, accessToken: String): Map<String, Pair<String, String>> {
        if (ids.isEmpty()) return emptyMap()
        return try {
            val inList = ids.joinToString(",") { client.encodeParam(it) }
            val json = client.request(
                "GET",
                "/rest/v1/profiles?id=in.($inList)&select=id,full_name,email",
                null,
                accessToken,
            )
            val arr = JSONArray(json)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    val name = obj.optNullableString("full_name")?.takeIf { it.isNotBlank() }
                        ?: obj.optNullableString("email")?.substringBefore("@")
                        ?: "Customer"
                    val email = obj.optNullableString("email").orEmpty()
                    put(id, name to email)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
