package com.example.domain

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

const val STREAK_WINDOW_MS: Long = 24L * 60L * 60L * 1000L
const val FREE_STREAK_RESTORES_TOTAL: Int = 3
const val PAID_RESTORE_PRICE_LABEL: String = "₹49"

data class EffectiveStreak(
    val activeStreak: Int,
    val restorableStreak: Int,
    val isExpired: Boolean,
    val remainingMillis: Long,
)

/**
 * Computes the effective live streak state enforcing the exact 24-hour expiry rule.
 * If more than 24 hours have passed since [lastApprovedAtIso], [activeStreak] becomes 0
 * while [restorableStreak] preserves the lost count so the user can restore it.
 */
fun computeEffectiveStreak(
    rawStreak: Int,
    rawRestorable: Int,
    lastApprovedAtIso: String?,
    nowMillis: Long = System.currentTimeMillis(),
): EffectiveStreak {
    if (rawStreak <= 0 && rawRestorable <= 0) {
        return EffectiveStreak(
            activeStreak = 0,
            restorableStreak = 0,
            isExpired = false,
            remainingMillis = 0L,
        )
    }

    val lastMs = parseIsoMillis(lastApprovedAtIso)
    if (lastMs == null || rawStreak <= 0) {
        val saved = maxOf(rawStreak, rawRestorable)
        return EffectiveStreak(
            activeStreak = 0,
            restorableStreak = saved,
            isExpired = saved > 0,
            remainingMillis = 0L,
        )
    }

    val elapsed = nowMillis - lastMs
    return if (elapsed > STREAK_WINDOW_MS) {
        EffectiveStreak(
            activeStreak = 0,
            restorableStreak = maxOf(rawStreak, rawRestorable),
            isExpired = true,
            remainingMillis = 0L,
        )
    } else {
        EffectiveStreak(
            activeStreak = rawStreak,
            restorableStreak = rawRestorable,
            isExpired = false,
            remainingMillis = (STREAK_WINDOW_MS - elapsed).coerceAtLeast(0L),
        )
    }
}

fun formatStreakCountdown(remainingMillis: Long): String {
    if (remainingMillis <= 0L) return "Expired"
    val totalMinutes = remainingMillis / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours >= 1L -> "${hours}h ${minutes}m left"
        minutes >= 1L -> "${minutes}m left"
        else -> "<1m left"
    }
}

internal fun parseIsoMillis(iso: String?): Long? {
    if (iso.isNullOrBlank()) return null
    val normalized = iso.trim().replace(" ", "T")
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
        "yyyy-MM-dd'T'HH:mm:ssZ",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )
    for (pattern in patterns) {
        try {
            val parser = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = true
            }
            val parsed = parser.parse(normalized)
            if (parsed != null) return parsed.time
        } catch (_: Exception) {
            // Try next format
        }
    }
    return null
}

/**
 * Shop-level cooldown presets (minutes) between approved stamp/streak requests.
 * 0 = No cooldown | 15 = 15 minutes (default) | 1440 = Max 1 per day
 */
val COOLDOWN_OPTIONS: List<Pair<Int, String>> = listOf(
    0 to "No cooldown",
    15 to "15 minutes",
    1440 to "Max 1 per day",
)

fun formatCooldownLabel(minutes: Int): String = when {
    minutes <= 0 -> "No cooldown"
    minutes >= 1440 -> "Max 1 per day"
    else -> "$minutes minutes"
}

/**
 * Prefers server-authoritative values computed against Postgres `now()` inside
 * `get_customer_streaks()`. Any local elapsed countdown is clamped >= 0 so
 * rolling the phone clock backward can never extend or revive an expired streak.
 */
fun resolveEffectiveStreak(
    rawStreak: Int,
    rawRestorable: Int,
    lastApprovedAtIso: String?,
    serverActiveStreak: Int? = null,
    serverRestorableStreak: Int? = null,
    serverIsExpired: Boolean? = null,
    serverRemainingSeconds: Int? = null,
    fetchedAtMillis: Long? = null,
    nowMillis: Long = System.currentTimeMillis(),
): EffectiveStreak {
    if (serverIsExpired != null && serverActiveStreak != null && serverRestorableStreak != null) {
        if (serverIsExpired || serverActiveStreak <= 0) {
            return EffectiveStreak(
                activeStreak = 0,
                restorableStreak = serverRestorableStreak,
                isExpired = serverRestorableStreak > 0,
                remainingMillis = 0L,
            )
        }
        val baseRemainingMs = (serverRemainingSeconds ?: 0).coerceAtLeast(0) * 1000L
        // Clamp elapsed >= 0 so rolling device clock backward never adds time!
        val elapsedSinceFetchMs = if (fetchedAtMillis != null) {
            (nowMillis - fetchedAtMillis).coerceAtLeast(0L)
        } else 0L
        val remainingMs = (baseRemainingMs - elapsedSinceFetchMs).coerceAtLeast(0L)
        return if (remainingMs <= 0L) {
            EffectiveStreak(
                activeStreak = 0,
                restorableStreak = maxOf(serverActiveStreak, serverRestorableStreak),
                isExpired = true,
                remainingMillis = 0L,
            )
        } else {
            EffectiveStreak(
                activeStreak = serverActiveStreak,
                restorableStreak = serverRestorableStreak,
                isExpired = false,
                remainingMillis = remainingMs,
            )
        }
    }

    return computeEffectiveStreak(
        rawStreak = rawStreak,
        rawRestorable = rawRestorable,
        lastApprovedAtIso = lastApprovedAtIso,
        nowMillis = nowMillis,
    )
}

