package com.example.domain

/** Pure loyalty rules used to draw cards and format offers. */
const val MIN_THRESHOLD = 1
const val MAX_THRESHOLD = 30

data class CardProgress(
    val filled: Int,
    val total: Int,
    val remaining: Int,
    val rewardReady: Boolean,
)

fun isValidThreshold(value: Int): Boolean =
    value in MIN_THRESHOLD..MAX_THRESHOLD

fun cardProgress(approvedStamps: Int, threshold: Int): CardProgress {
    if (!isValidThreshold(threshold)) {
        throw IllegalArgumentException(
            "Threshold must be a whole number from $MIN_THRESHOLD to $MAX_THRESHOLD"
        )
    }
    if (approvedStamps < 0) {
        throw IllegalArgumentException("Stamp count must be a whole number, 0 or more")
    }
    val filled = minOf(approvedStamps, threshold)
    return CardProgress(
        filled = filled,
        total = threshold,
        remaining = threshold - filled,
        rewardReady = filled == threshold,
    )
}

fun formatOfferTitle(
    ruleType: String,
    threshold: Int,
    rewardTitle: String,
    minSpendAmount: Double? = null,
): String {
    val cleanReward = rewardTitle.trim()
    return if (ruleType == "spend" && minSpendAmount != null && minSpendAmount > 0) {
        val spendLabel = if (minSpendAmount % 1.0 == 0.0) {
            minSpendAmount.toInt().toString()
        } else {
            "%.2f".format(minSpendAmount)
        }
        "Spend ₹$spendLabel per stamp × $threshold → $cleanReward"
    } else {
        "Buy $threshold, get $cleanReward"
    }
}

fun buildShopQrUri(businessId: String): String =
    "stampmate://shop/${businessId.trim().lowercase()}"

fun formatShortTimestamp(isoTimestamp: String): String {
    if (isoTimestamp.isBlank()) return ""
    return isoTimestamp
        .replace('T', ' ')
        .substringBefore('.')
        .substringBefore('+')
        .trimEnd('Z')
        .take(16)
}

fun isOneStampAway(
    approvedStamps: Int,
    threshold: Int,
    isRewardUnlocked: Boolean = false,
): Boolean {
    if (isRewardUnlocked || !isValidThreshold(threshold) || approvedStamps < 0) return false
    return (threshold - approvedStamps) == 1
}

fun oneStampAwayMessage(rewardTitle: String): String {
    val cleanReward = rewardTitle.trim().ifBlank { "your reward" }
    return "Just 1 stamp away! Your next visit unlocks $cleanReward \uD83C\uDF89"
}

/**
 * Computes remaining cooldown seconds strictly guarding against negative elapsed
 * deltas (e.g., if a device clock is rolled back after a stamp).
 */
fun evaluateCooldownRemainingSeconds(
    lastApprovedEpochMs: Long?,
    cooldownMinutes: Int,
    nowEpochMs: Long,
): Int {
    if (lastApprovedEpochMs == null || cooldownMinutes <= 0) return 0
    val windowMs = cooldownMinutes.coerceAtMost(1440) * 60_000L
    val elapsedMs = (nowEpochMs - lastApprovedEpochMs).coerceAtLeast(0L)
    val remainingMs = windowMs - elapsedMs
    if (remainingMs <= 0L) return 0
    return ((remainingMs + 999L) / 1000L).toInt()
}

fun formatCooldownWait(remainingSeconds: Int): String {
    if (remainingSeconds <= 0) return "Ready"
    val totalMinutes = (remainingSeconds + 59) / 60
    return if (totalMinutes >= 60) {
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        if (mins == 0) "${hours}h left" else "${hours}h ${mins}m left"
    } else {
        "${totalMinutes} min left"
    }
}

