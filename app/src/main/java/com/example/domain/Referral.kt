package com.example.domain

/** Pure referral bonus rules and formatting helpers (server enforces all rewards and caps). */

const val MONTHLY_REFERRAL_CAP = 4

private val REFERRAL_CODE_REGEX = Regex("^[A-Z0-9]{6,8}$")

fun normalizeReferralCode(raw: String): String =
    raw.trim().uppercase()

fun isValidReferralCode(raw: String): Boolean =
    REFERRAL_CODE_REGEX.matches(normalizeReferralCode(raw))

fun validateReferralApply(
    codeInput: String,
    ownReferralCode: String?,
    hasAlreadyApplied: Boolean,
    hasCompletedFirstStamp: Boolean,
    shopReferralsEnabled: Boolean = true,
): String? {
    if (!shopReferralsEnabled) return "Referrals paused for this shop."
    if (hasAlreadyApplied) return "You have already applied a referral code."
    if (hasCompletedFirstStamp) return "Referral codes can only be applied before your first approved stamp."
    val clean = normalizeReferralCode(codeInput)
    if (clean.isEmpty()) return "Enter a friend's referral code."
    if (!REFERRAL_CODE_REGEX.matches(clean)) return "Referral codes are 6 to 8 letters or numbers."
    val own = ownReferralCode?.let(::normalizeReferralCode).orEmpty()
    if (own.isNotEmpty() && clean == own) return "You cannot use your own referral code."
    return null
}

fun buildReferralShareMessage(referralCode: String, shopName: String? = null): String {
    val clean = normalizeReferralCode(referralCode)
    val cleanShop = shopName?.trim().orEmpty()
    return if (cleanShop.isNotEmpty()) {
        "Use my code $clean at $cleanShop on StampMate!"
    } else {
        "Use my code $clean on StampMate!"
    }
}

fun formatMonthlyReferralProgress(
    monthlyRewardedCount: Int,
    monthlyCap: Int = MONTHLY_REFERRAL_CAP,
): String {
    val safeCap = monthlyCap.coerceAtLeast(1)
    val safeCount = monthlyRewardedCount.coerceIn(0, safeCap)
    return "$safeCount / $safeCap referral bonus stamps earned this month"
}

fun formatReferralSummaryLine(
    pendingCount: Int,
    rewardedCount: Int,
    cappedCount: Int = 0,
): String {
    val totalJoined = pendingCount + rewardedCount + cappedCount
    val friendsLabel = if (totalJoined == 1) "friend joined" else "friends joined"
    val bonusLabel = if (rewardedCount == 1) "bonus stamp earned" else "bonus stamps earned"
    return if (cappedCount > 0) {
        "$totalJoined $friendsLabel • $rewardedCount $bonusLabel ($cappedCount capped)"
    } else {
        "$totalJoined $friendsLabel • $rewardedCount $bonusLabel"
    }
}

enum class ReferralBonusTransition {
    AWARD_REFERRER_ONLY,
    CAPPED_MONTHLY_LIMIT,
    KEEP_PENDING,
    ALREADY_REWARDED,
    ALREADY_CAPPED,
    REJECTED_SELF_REFERRAL,
    NOT_ELIGIBLE,
}

/**
 * Pure mirror of the server-side referral transition rule used in unit tests and UI copy.
 * Actual bonus stamps and the 4/month cap are ALWAYS enforced exclusively by Supabase RPCs.
 */
fun evaluateReferralTransition(
    currentStatus: String,
    referrerId: String,
    referredUserId: String,
    activeApprovedStampCount: Int,
    monthlyRewardedCount: Int,
    shopReferralEnabled: Boolean,
    monthlyCap: Int = MONTHLY_REFERRAL_CAP,
): ReferralBonusTransition {
    if (referrerId == referredUserId) return ReferralBonusTransition.REJECTED_SELF_REFERRAL
    return when (currentStatus.lowercase()) {
        "rewarded" -> ReferralBonusTransition.ALREADY_REWARDED
        "capped" -> ReferralBonusTransition.ALREADY_CAPPED
        "rejected" -> ReferralBonusTransition.NOT_ELIGIBLE
        "pending" -> when {
            !shopReferralEnabled -> ReferralBonusTransition.KEEP_PENDING
            activeApprovedStampCount == 0 -> ReferralBonusTransition.KEEP_PENDING
            activeApprovedStampCount > 1 -> ReferralBonusTransition.NOT_ELIGIBLE
            monthlyRewardedCount >= monthlyCap -> ReferralBonusTransition.CAPPED_MONTHLY_LIMIT
            else -> ReferralBonusTransition.AWARD_REFERRER_ONLY
        }
        else -> ReferralBonusTransition.NOT_ELIGIBLE
    }
}
