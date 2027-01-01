package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class SevenDayStampPoint(
    val isoDate: String,
    val dayLabel: String,
    val fullLabel: String,
    val stamps: Int,
)

data class CounterActivityEntry(
    val id: String,
    val eventType: String,
    val note: String,
    val actorRole: String,
    val actorName: String,
    val createdAt: String,
)

data class OwnerAnalyticsSummary(
    val stampsToday: Int = 0,
    val rewardsRedeemedToday: Int = 0,
    val newCustomersToday: Int = 0,
    val oneStampAwayCount: Int = 0,
    val activeStreaksCount: Int = 0,
    val referralsRewardedThisMonth: Int = 0,
    val last7DaysStamps: List<SevenDayStampPoint> = emptyList(),
    val recentActivity: List<CounterActivityEntry> = emptyList(),
    val generatedAt: String = "",
) {
    val total7DayStamps: Int get() = last7DaysStamps.sumOf { it.stamps }
    val hasAnyActivityToday: Boolean
        get() = stampsToday > 0 || rewardsRedeemedToday > 0 || newCustomersToday > 0
    val hasAny7DayActivity: Boolean get() = total7DayStamps > 0
}

/**
 * Normalizes a server-returned list of daily stamp points into an exact ordered
 * [days]-day window ending on [todayIsoDate] (UTC when unspecified), padding
 * any missing day with 0 stamps and clamping negative counts safely to 0.
 */
fun padLastSevenDaysStamps(
    raw: List<SevenDayStampPoint>,
    days: Int = 7,
    todayIsoDate: String? = null,
): List<SevenDayStampPoint> {
    val safeDays = days.coerceIn(1, 30)
    val utc = TimeZone.getTimeZone("UTC")
    val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = utc }
    val fullDayFormat = SimpleDateFormat("EEE", Locale.US).apply { timeZone = utc }

    val endCal = Calendar.getInstance(utc).apply {
        val anchorDate = todayIsoDate
            ?.take(10)
            ?.takeIf { isIsoDatePrefix(it) }
            ?: raw.map { it.isoDate.take(10) }
                .filter { isIsoDatePrefix(it) }
                .maxOrNull()

        if (anchorDate != null) {
            val parsed = isoFormat.parse(anchorDate)
            if (parsed != null) time = parsed
        }
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    val countsByDate = mutableMapOf<String, Int>()
    for (point in raw) {
        val key = point.isoDate.take(10)
        if (!isIsoDatePrefix(key)) continue
        countsByDate[key] = (countsByDate[key] ?: 0) + point.stamps.coerceAtLeast(0)
    }

    return (safeDays - 1 downTo 0).map { offset ->
        val dayCal = (endCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -offset)
        }
        val key = isoFormat.format(dayCal.time)
        val fullLabel = fullDayFormat.format(dayCal.time)
        SevenDayStampPoint(
            isoDate = key,
            dayLabel = fullLabel.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
            fullLabel = fullLabel,
            stamps = countsByDate[key] ?: 0,
        )
    }
}

private fun isIsoDatePrefix(value: String): Boolean =
    value.length == 10 && value[4] == '-' && value[7] == '-' &&
        value.substring(0, 4).all { it.isDigit() } &&
        value.substring(5, 7).all { it.isDigit() } &&
        value.substring(8, 10).all { it.isDigit() }

fun formatActivityBadge(eventType: String): String = when (eventType.lowercase(Locale.US)) {
    "grant_stamp_by_qr" -> "QR Scan"
    "approve_stamp_request" -> "Approved"
    "reject_stamp_request" -> "Rejected"
    "reverse_stamp_transaction" -> "Reversed"
    "redeem_reward" -> "Redeemed"
    "referral_bonus_awarded" -> "Referral"
    "referral_bonus_capped" -> "Cap Hit"
    "add_shop_cashier", "set_shop_cashier_active", "remove_shop_cashier" -> "Staff"
    "send_inactive_customer_reminders" -> "Reminder"
    else -> "Activity"
}

fun formatActorRoleLabel(role: String): String = when (role.lowercase(Locale.US)) {
    "cashier", "staff" -> "Cashier"
    "system" -> "System"
    else -> "Owner"
}

fun formatOneStampAwayText(count: Int): String {
    val safe = count.coerceAtLeast(0)
    return if (safe == 1) "1 regular 1 stamp away" else "$safe regulars 1 stamp away"
}

fun formatActiveStreaksText(count: Int): String {
    val safe = count.coerceAtLeast(0)
    return if (safe == 1) "1 active streak \uD83D\uDD25" else "$safe active streaks \uD83D\uDD25"
}

fun formatReferralWinsText(count: Int): String {
    val safe = count.coerceAtLeast(0)
    return if (safe == 1) "1 referral win this month" else "$safe referral wins this month"
}

/**
 * Pure parser helper so mapping logic from raw map/JSON structures can be unit-tested
 * without Android's `org.json` runtime stubs.
 */
fun buildOwnerAnalyticsSummary(
    stampsToday: Int,
    rewardsRedeemedToday: Int,
    newCustomersToday: Int,
    oneStampAwayCount: Int,
    activeStreaksCount: Int,
    referralsRewardedThisMonth: Int,
    rawLast7Days: List<SevenDayStampPoint>,
    rawRecentActivity: List<CounterActivityEntry>,
    generatedAt: String = "",
    todayIsoDate: String? = null,
): OwnerAnalyticsSummary = OwnerAnalyticsSummary(
    stampsToday = stampsToday.coerceAtLeast(0),
    rewardsRedeemedToday = rewardsRedeemedToday.coerceAtLeast(0),
    newCustomersToday = newCustomersToday.coerceAtLeast(0),
    oneStampAwayCount = oneStampAwayCount.coerceAtLeast(0),
    activeStreaksCount = activeStreaksCount.coerceAtLeast(0),
    referralsRewardedThisMonth = referralsRewardedThisMonth.coerceAtLeast(0),
    last7DaysStamps = padLastSevenDaysStamps(rawLast7Days, days = 7, todayIsoDate = todayIsoDate),
    recentActivity = rawRecentActivity
        .sortedByDescending { it.createdAt }
        .take(5),
    generatedAt = generatedAt,
)
