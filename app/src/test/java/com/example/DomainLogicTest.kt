package com.example

import com.example.domain.AuthFields
import com.example.domain.AuthMode
import com.example.domain.CardProgress
import com.example.domain.buildDailyActivitySeries
import com.example.domain.buildShopQrUri
import com.example.domain.cardProgress
import com.example.domain.formatDistance
import com.example.domain.formatOfferTitle
import com.example.domain.formatShortTimestamp
import com.example.domain.haversineDistanceKm
import com.example.domain.isInactiveSince
import com.example.domain.parseShopQr
import com.example.domain.validateAuth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class DomainLogicTest {

    @Test
    fun progressFollowsShopThresholdNotFixedFour() {
        assertEquals(
            CardProgress(filled = 3, total = 4, remaining = 1, rewardReady = false),
            cardProgress(3, 4),
        )
        assertTrue(cardProgress(5, 5).rewardReady)
        assertEquals(4, cardProgress(4, 8).remaining)
    }

    @Test
    fun progressNeverOverfillsAndRejectsBadInput() {
        assertEquals(4, cardProgress(9, 4).filled)

        assertThrowsIllegalArg { cardProgress(-1, 4) }
        assertThrowsIllegalArg { cardProgress(0, 0) }
        assertThrowsIllegalArg { cardProgress(0, 31) }
    }

    @Test
    fun onlyStampMateShopCodesAreAccepted() {
        val id = "3f2b8c1a-9d4e-4f6a-b2c7-1a2b3c4d5e6f"
        assertEquals(id, parseShopQr("stampmate://shop/$id"))
        assertEquals(id, parseShopQr("  STAMPMATE://SHOP/${id.uppercase()}  "))
        assertNull(parseShopQr("https://example.com/shop/$id"))
        assertNull(parseShopQr("stampmate://shop/123"))
        assertNull(parseShopQr("stampmate://shop/$id?stamps=4"))
    }

    @Test
    fun qrUriBuilderRoundTripsThroughParser() {
        val id = "3F2B8C1A-9D4E-4F6A-B2C7-1A2B3C4D5E6F"
        val uri = buildShopQrUri(id)
        assertEquals("stampmate://shop/${id.lowercase()}", uri)
        assertEquals(id.lowercase(), parseShopQr(uri))
    }

    @Test
    fun offerTitleFormattingSupportsStampsAndSpend() {
        assertEquals(
            "Buy 5, get 1 free coffee",
            formatOfferTitle("stamps", 5, " 1 free coffee "),
        )
        assertEquals(
            "Spend ₹150 per stamp × 6 → 1 free meal",
            formatOfferTitle("spend", 6, "1 free meal", 150.0),
        )
    }

    @Test
    fun shortTimestampFormattingCleansIsoStrings() {
        assertEquals("2026-12-30 07:15", formatShortTimestamp("2026-12-30T07:15:42.123456+00:00"))
        assertEquals("", formatShortTimestamp(""))
    }

    @Test
    fun formValidationMatchesRules() {
        val validLogin = validateAuth(
            AuthMode.LOGIN,
            AuthFields(name = "", email = "a@b.co", password = "x"),
        )
        assertTrue(validLogin.isEmpty)

        val badRegister = validateAuth(
            AuthMode.REGISTER,
            AuthFields(name = " ", email = "nope", password = "short"),
        )
        assertNotNull(badRegister.name)
        assertNotNull(badRegister.email)
        assertNotNull(badRegister.password)
    }

    @Test
    fun dailyActivitySeriesAggregatesRealTimestampsInOrder() {
        val series = buildDailyActivitySeries(
            stampTimestamps = listOf(
                "2026-12-30T08:00:00Z",
                "2026-12-30T14:30:00Z",
                "2026-12-28T09:15:00Z",
            ),
            redeemedTimestamps = listOf("2026-12-28T18:00:00Z"),
            days = 7,
            todayIsoDate = "2026-12-30",
        )
        assertEquals(7, series.size)
        assertEquals("2026-12-24", series.first().isoDate)
        assertEquals("2026-12-30", series.last().isoDate)
        assertEquals(2, series.last().stampsIssued)
        assertEquals(0, series.last().rewardsRedeemed)
        val dec28 = series.first { it.isoDate == "2026-12-28" }
        assertEquals(1, dec28.stampsIssued)
        assertEquals(1, dec28.rewardsRedeemed)
    }

    @Test
    fun haversineAndDistanceFormattingHandleNearAndFarShops() {
        val same = haversineDistanceKm(17.385, 78.4867, 17.385, 78.4867)
        assertTrue(same < 0.01)
        assertEquals("50 m away", formatDistance(0.02))
        assertEquals("250 m away", formatDistance(0.24))

        val apart = haversineDistanceKm(17.385, 78.4867, 17.400, 78.4867)
        assertTrue(apart in 1.5..1.8)
        assertTrue(formatDistance(apart).endsWith("km away"))
    }

    @Test
    fun inactiveCustomerDetectionRespectsThresholdDays() {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val nowMs = fmt.parse("2026-12-30T12:00:00Z")!!.time
        assertTrue(isInactiveSince("2026-12-10T10:00:00Z", inactiveDays = 15, nowEpochMs = nowMs))
        assertFalse(isInactiveSince("2026-12-25T10:00:00Z", inactiveDays = 15, nowEpochMs = nowMs))
        assertTrue(isInactiveSince("", inactiveDays = 15, nowEpochMs = nowMs))
    }

    private fun assertThrowsIllegalArg(block: () -> Unit) {
        var threw = false
        try {
            block()
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected IllegalArgumentException", threw)
    }
}
