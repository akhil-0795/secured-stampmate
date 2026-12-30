package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class DailyActivityPoint(
    val isoDate: String,
    val label: String,
    val stampsIssued: Int,
    val rewardsRedeemed: Int,
)

/**
 * Aggregates real stamp & reward redemption ISO timestamps into an ordered N-day series.
 * Dates are evaluated in UTC so results match PostgreSQL timestamptz strings deterministically.
 */
fun buildDailyActivitySeries(
    stampTimestamps: List<String>,
    redeemedTimestamps: List<String>,
    days: Int = 7,
    todayIsoDate: String? = null,
): List<DailyActivityPoint> {
    val safeDays = days.coerceIn(1, 30)
    val utc = TimeZone.getTimeZone("UTC")
    val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = utc }
    val labelFormat = SimpleDateFormat("EEE", Locale.US).apply { timeZone = utc }

    val endCal = Calendar.getInstance(utc).apply {
        if (!todayIsoDate.isNullOrBlank()) {
            val parsed = isoFormat.parse(todayIsoDate.take(10))
            if (parsed != null) time = parsed
        }
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    val stampCounts = stampTimestamps
        .mapNotNull { it.take(10).takeIf { d -> d.length == 10 && d[4] == '-' && d[7] == '-' } }
        .groupingBy { it }
        .eachCount()

    val redeemedCounts = redeemedTimestamps
        .mapNotNull { it.take(10).takeIf { d -> d.length == 10 && d[4] == '-' && d[7] == '-' } }
        .groupingBy { it }
        .eachCount()

    return (safeDays - 1 downTo 0).map { offset ->
        val dayCal = (endCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -offset)
        }
        val key = isoFormat.format(dayCal.time)
        DailyActivityPoint(
            isoDate = key,
            label = labelFormat.format(dayCal.time),
            stampsIssued = stampCounts[key] ?: 0,
            rewardsRedeemed = redeemedCounts[key] ?: 0,
        )
    }
}

/** Great-circle distance in kilometers using the Haversine formula. */
fun haversineDistanceKm(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double,
): Double {
    val earthRadiusKm = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2).pow(2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return earthRadiusKm * c
}

fun formatDistance(km: Double): String =
    if (km < 1.0) {
        val meters = ((km * 1000.0) / 50.0).roundToInt() * 50
        "${maxOf(50, meters)} m away"
    } else {
        "${"%.1f".format(Locale.US, km)} km away"
    }

/** Checks whether an ISO timestamp is older than [inactiveDays] relative to [nowEpochMs]. */
fun isInactiveSince(
    lastActivityIso: String,
    inactiveDays: Int,
    nowEpochMs: Long = System.currentTimeMillis(),
): Boolean {
    if (lastActivityIso.isBlank()) return true
    val datePart = lastActivityIso.take(10)
    if (datePart.length != 10 || datePart[4] != '-' || datePart[7] != '-') return false
    val utc = TimeZone.getTimeZone("UTC")
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = utc }
    val parsed = try {
        fmt.parse(datePart)
    } catch (_: Exception) {
        null
    } ?: return false
    val thresholdMs = inactiveDays.coerceIn(1, 180).toLong() * 24L * 60L * 60L * 1000L
    return (nowEpochMs - parsed.time) >= thresholdMs
}
