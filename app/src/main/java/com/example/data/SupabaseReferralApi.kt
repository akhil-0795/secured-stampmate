package com.example.data

import com.example.domain.MONTHLY_REFERRAL_CAP
import com.example.domain.normalizeReferralCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Supabase APIs for the profitable Referral Bonus ("Bring a Friend") feature.
 * Referrer-only (+1 stamp), 4/month cap, self-referral blocking, duplicate blocks,
 * and shop ON/OFF checks execute strictly inside Supabase SECURITY DEFINER RPCs
 * (migrations 011 & 012).
 */
class SupabaseReferralApi(private val client: SupabaseClient) {

    suspend fun getMyReferralSummary(businessId: String? = null): ReferralSummary =
        withContext(Dispatchers.IO) {
            val session = client.requireSession()
            val body = JSONObject().apply {
                put("p_business_id", businessId ?: JSONObject.NULL)
            }
            val resp = client.request(
                "POST",
                "/rest/v1/rpc/get_my_referral_summary",
                body.toString(),
                session.accessToken,
            )
            val obj = JSONObject(resp)
            ReferralSummary(
                referralCode = obj.optString("referral_code", ""),
                businessId = obj.optNullableString("business_id"),
                businessName = obj.optString("business_name", ""),
                shopReferralsEnabled = obj.optBoolean("shop_referrals_enabled", true),
                monthlyCap = obj.optInt("monthly_cap", MONTHLY_REFERRAL_CAP).coerceAtLeast(1),
                monthlyRewardedCount = obj.optInt("monthly_rewarded_count", 0),
                pendingCount = obj.optInt("pending_count", 0),
                rewardedCount = obj.optInt("rewarded_count", 0),
                cappedCount = obj.optInt("capped_count", 0),
                bonusStampsEarned = obj.optInt("bonus_stamps_earned", 0),
                hasAppliedCode = obj.optBoolean("has_applied_code", false),
                appliedCode = obj.optNullableString("applied_code"),
                appliedStatus = obj.optNullableString("applied_status"),
                appliedRewardedAt = obj.optNullableString("applied_rewarded_at"),
                hasCompletedFirstStamp = obj.optBoolean("has_completed_first_stamp", false),
                canApplyCode = obj.optBoolean("can_apply_code", false),
            )
        }

    suspend fun applyReferralCode(
        code: String,
        businessId: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().apply {
            put("p_code", normalizeReferralCode(code))
            put("p_business_id", businessId ?: JSONObject.NULL)
        }
        val resp = client.request(
            "POST",
            "/rest/v1/rpc/apply_referral_code",
            body.toString(),
            session.accessToken,
        )
        JSONObject(resp).optString("applied_code", normalizeReferralCode(code))
    }

    /**
     * Reads businesses.referral_bonus_enabled safely without failing if migration 011/012
     * hasn't been executed on the database yet.
     */
    suspend fun getBusinessReferralEnabled(businessId: String): Boolean = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val encodedId = client.encodeParam(businessId)
        try {
            val resp = client.request(
                "GET",
                "/rest/v1/businesses?id=eq.$encodedId&select=referral_bonus_enabled",
                null,
                session.accessToken,
            )
            val arr = JSONArray(resp)
            if (arr.length() > 0) {
                arr.getJSONObject(0).optBoolean("referral_bonus_enabled", true)
            } else {
                true
            }
        } catch (_: Exception) {
            true
        }
    }

    suspend fun updateBusinessReferralEnabled(
        businessId: String,
        enabled: Boolean,
    ) = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().put("referral_bonus_enabled", enabled)
        val encodedId = client.encodeParam(businessId)
        client.request(
            "PATCH",
            "/rest/v1/businesses?id=eq.$encodedId",
            body.toString(),
            session.accessToken,
        )
    }
}
