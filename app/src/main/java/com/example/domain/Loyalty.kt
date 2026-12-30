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
