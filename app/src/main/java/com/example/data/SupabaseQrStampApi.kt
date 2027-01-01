package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Supabase RPC client for Option 1 QR stamping (Owner / Cashier scans customer QR).
 * Backed by migration 010_qr_stamping.sql.
 */
class SupabaseQrStampApi(private val client: SupabaseClient) {

    suspend fun lookupCustomerQr(
        businessId: String,
        customerId: String,
    ): QrCustomerPreview = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_customer_id", customerId)
        }
        val resp = client.request(
            "POST",
            "/rest/v1/rpc/lookup_customer_qr",
            body.toString(),
            session.accessToken,
        )
        val obj = JSONObject(resp)
        QrCustomerPreview(
            customerId = obj.getString("customer_id"),
            customerName = obj.optString("customer_name", "Customer").ifBlank { "Customer" },
            maskedEmail = obj.optString("masked_email", ""),
            businessId = obj.getString("business_id"),
            businessName = obj.optString("business_name", "Shop"),
            hasActiveProgram = obj.optBoolean("has_active_program", true),
            ruleType = obj.optString("rule_type", "stamps"),
            minSpendAmount = obj.optNullableDouble("min_spend_amount"),
            stampCount = obj.optInt("stamp_count", 0),
            threshold = obj.optInt("threshold", 1).coerceAtLeast(1),
            rewardTitle = obj.optString("reward_title", ""),
            cardStatus = obj.optString("card_status", "new"),
            rewardUnlocked = obj.optBoolean("reward_unlocked", false),
            cooldownMinutes = obj.optInt("cooldown_minutes", 15),
            cooldownRemainingSeconds = obj.optInt("cooldown_remaining_seconds", 0),
            inCooldown = obj.optBoolean("in_cooldown", false),
            callerIsOwner = obj.optBoolean("caller_is_owner", false),
        )
    }

    suspend fun grantStampByQr(
        businessId: String,
        customerId: String,
        stampCount: Int,
        confirmedSpend: Double? = null,
        idempotencyKey: String,
        overrideCooldown: Boolean = false,
    ): QrStampResult = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val safeCount = stampCount.coerceIn(1, 10)
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_customer_id", customerId)
            put("p_stamp_count", safeCount)
            put("p_confirmed_spend", confirmedSpend ?: JSONObject.NULL)
            put("p_idempotency_key", idempotencyKey)
            put("p_override_cooldown", overrideCooldown)
        }
        val resp = client.request(
            "POST",
            "/rest/v1/rpc/grant_stamp_by_qr",
            body.toString(),
            session.accessToken,
        )
        val obj = JSONObject(resp)
        QrStampResult(
            requestId = obj.optString("request_id", ""),
            transactionId = obj.optString("transaction_id", ""),
            stampsGranted = obj.optInt("stamps_granted", safeCount),
            stampCount = obj.optInt("stamp_count", 0),
            threshold = obj.optInt("threshold", 1).coerceAtLeast(1),
            rewardUnlocked = obj.optBoolean("reward_unlocked", false),
            rewardTitle = obj.optString("reward_title", ""),
            currentStreak = obj.optInt("current_streak", 1),
            oneStampAway = obj.optBoolean("one_stamp_away", false),
            cooldownOverridden = obj.optBoolean("cooldown_overridden", false),
            referralBonusAwarded = obj.optBoolean("referral_bonus_awarded", false),
            referralStatus = obj.optString("referral_status", if (obj.optBoolean("referral_bonus_awarded", false)) "rewarded" else "none"),
            duplicate = obj.optBoolean("duplicate", false),
        )
    }
}
