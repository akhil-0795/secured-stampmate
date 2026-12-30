package com.example.domain

/** Pure loyalty rules used to draw cards. The server (Phase 3) will be the only thing that changes balances. */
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
