package com.example

import com.example.domain.AuthFields
import com.example.domain.AuthMode
import com.example.domain.CardProgress
import com.example.domain.CounterActivityEntry
import com.example.domain.SevenDayStampPoint
import com.example.domain.buildCustomerQrUri
import com.example.domain.buildDailyActivitySeries
import com.example.domain.buildOwnerAnalyticsSummary
import com.example.domain.buildShopQrUri
import com.example.domain.cardProgress
import com.example.domain.computeEffectiveStreak
import com.example.domain.evaluateCooldownRemainingSeconds
import com.example.domain.formatActiveStreaksText
import com.example.domain.formatActivityBadge
import com.example.domain.formatActorRoleLabel
import com.example.domain.formatCooldownLabel
import com.example.domain.formatCooldownWait
import com.example.domain.formatDistance
import com.example.domain.formatOfferTitle
import com.example.domain.formatOneStampAwayText
import com.example.domain.formatReferralWinsText
import com.example.domain.formatShortTimestamp
import com.example.domain.formatStreakCountdown
import com.example.domain.haversineDistanceKm
import com.example.domain.isInactiveSince
import com.example.domain.isOneStampAway
import com.example.domain.padLastSevenDaysStamps
import com.example.domain.ReferralBonusTransition
import com.example.domain.StaffAccessMode
import com.example.domain.StaffMembershipCandidate
import com.example.domain.buildReferralShareMessage
import com.example.domain.evaluateReferralTransition
import com.example.domain.formatMonthlyReferralProgress
import com.example.domain.formatReferralSummaryLine
import com.example.domain.isValidCashierEmail
import com.example.domain.isValidReferralCode
import com.example.domain.normalizeReferralCode
import com.example.domain.oneStampAwayMessage
import com.example.domain.buildRotatingCustomerQrUri
import com.example.domain.formatQrCountdownText
import com.example.domain.isLegacyStaticCustomerQr
import com.example.domain.mapQrScanErrorMessage
import com.example.domain.parseCustomerQr
import com.example.domain.parseRotatingCustomerQr
import com.example.domain.parseShopQr
import com.example.domain.resolveEffectiveStreak
import com.example.domain.resolveStaffAccess
import com.example.domain.WalletCardInput
import com.example.domain.buildCustomerWalletSummary
import com.example.domain.shouldRefreshQrToken
import com.example.domain.validateAuth
import com.example.domain.validateReferralApply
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

    @Test
    fun streakExpiresAfterExactly24HoursAndPreservesRestorableCount() {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val nowMs = fmt.parse("2026-12-30T12:00:00Z")!!.time

        // Within 24h window: active
        val active = computeEffectiveStreak(
            rawStreak = 5,
            rawRestorable = 0,
            lastApprovedAtIso = "2026-12-30T00:00:00Z",
            nowMillis = nowMs,
        )
        assertEquals(5, active.activeStreak)
        assertFalse(active.isExpired)
        assertEquals("12h 0m left", formatStreakCountdown(active.remainingMillis))

        // Past 24h window: expires to 0, fire hides, restorable preserved
        val expired = computeEffectiveStreak(
            rawStreak = 7,
            rawRestorable = 0,
            lastApprovedAtIso = "2026-12-29T11:59:00Z",
            nowMillis = nowMs,
        )
        assertEquals(0, expired.activeStreak)
        assertEquals(7, expired.restorableStreak)
        assertTrue(expired.isExpired)
        assertEquals("Expired", formatStreakCountdown(expired.remainingMillis))
    }

    @Test
    fun serverAuthoritativeStreakIgnoresDeviceClockRollback() {
        val fetchedAt = 1_000_000_000L

        // Server says expired: even if device clock is rolled back 1 year, streak stays 0
        val expiredFromServer = resolveEffectiveStreak(
            rawStreak = 9,
            rawRestorable = 0,
            lastApprovedAtIso = "2026-12-30T12:00:00Z",
            serverActiveStreak = 0,
            serverRestorableStreak = 9,
            serverIsExpired = true,
            serverRemainingSeconds = 0,
            fetchedAtMillis = fetchedAt,
            nowMillis = fetchedAt - 365L * 24L * 60L * 60L * 1000L,
        )
        assertEquals(0, expiredFromServer.activeStreak)
        assertEquals(9, expiredFromServer.restorableStreak)
        assertTrue(expiredFromServer.isExpired)
        assertEquals(0L, expiredFromServer.remainingMillis)

        // Server says 3600s left: rolling phone clock back 5h cannot add extra time
        val rolledBack = resolveEffectiveStreak(
            rawStreak = 4,
            rawRestorable = 0,
            lastApprovedAtIso = "2026-12-30T12:00:00Z",
            serverActiveStreak = 4,
            serverRestorableStreak = 0,
            serverIsExpired = false,
            serverRemainingSeconds = 3600,
            fetchedAtMillis = fetchedAt,
            nowMillis = fetchedAt - 5L * 60L * 60L * 1000L,
        )
        assertEquals(4, rolledBack.activeStreak)
        assertEquals(3_600_000L, rolledBack.remainingMillis)

        // Normal forward elapsed time decreases remaining accurately and expires at 0
        val advancedExpired = resolveEffectiveStreak(
            rawStreak = 4,
            rawRestorable = 0,
            lastApprovedAtIso = "2026-12-30T12:00:00Z",
            serverActiveStreak = 4,
            serverRestorableStreak = 0,
            serverIsExpired = false,
            serverRemainingSeconds = 3600,
            fetchedAtMillis = fetchedAt,
            nowMillis = fetchedAt + 3_601_000L,
        )
        assertEquals(0, advancedExpired.activeStreak)
        assertEquals(4, advancedExpired.restorableStreak)
        assertTrue(advancedExpired.isExpired)
    }

    @Test
    fun cooldownLabelsMatchConfiguredPresets() {
        assertEquals("No cooldown", formatCooldownLabel(0))
        assertEquals("15 minutes", formatCooldownLabel(15))
        assertEquals("Max 1 per day", formatCooldownLabel(1440))
        assertEquals("30 minutes", formatCooldownLabel(30))
    }

    @Test
    fun staffAccessResolutionPrioritizesActiveOwnerAndBlocksInactiveCashier() {
        val ownerAndCashier = resolveStaffAccess(
            listOf(
                StaffMembershipCandidate("b1", "Corner Chai", "cashier", isActive = true),
                StaffMembershipCandidate("b2", "Own Bakery", "owner", isActive = true),
            )
        )
        assertEquals(StaffAccessMode.OWNER, ownerAndCashier.mode)
        assertEquals("b2", ownerAndCashier.membership?.businessId)

        val activeCashier = resolveStaffAccess(
            listOf(
                StaffMembershipCandidate("b1", "Corner Chai", "cashier", isActive = true),
            )
        )
        assertEquals(StaffAccessMode.CASHIER, activeCashier.mode)
        assertEquals("Corner Chai", activeCashier.membership?.businessName)

        val activeLegacyStaff = resolveStaffAccess(
            listOf(
                StaffMembershipCandidate("b3", "Fresh Juice", "staff", isActive = true),
            )
        )
        assertEquals(StaffAccessMode.CASHIER, activeLegacyStaff.mode)

        val pausedCashier = resolveStaffAccess(
            listOf(
                StaffMembershipCandidate("b1", "Corner Chai", "cashier", isActive = false),
            )
        )
        assertEquals(StaffAccessMode.NONE, pausedCashier.mode)
        assertNull(pausedCashier.membership)

        assertTrue(isValidCashierEmail("helper@shop.com"))
        assertFalse(isValidCashierEmail("not-an-email"))
        assertFalse(isValidCashierEmail("  "))
    }

    @Test
    fun customerQrParserAndBuilderStrictlyValidateUuidPayload() {
        val id = "7A1C4E92-3B8D-4F0A-9C1E-5D2B6A8F0E31"
        val built = buildCustomerQrUri("  $id  ")
        assertEquals("stampmate://customer/${id.lowercase()}", built)
        assertEquals(id.lowercase(), parseCustomerQr(built))
        assertEquals(id.lowercase(), parseCustomerQr("  STAMPMATE://CUSTOMER/$id  "))

        // Rejects shop QRs, web links, query params, emails, and malformed UUIDs
        assertNull(parseCustomerQr("stampmate://shop/${id.lowercase()}"))
        assertNull(parseCustomerQr("https://example.com/customer/${id.lowercase()}"))
        assertNull(parseCustomerQr("stampmate://customer/${id.lowercase()}?bonus=2"))
        assertNull(parseCustomerQr("stampmate://customer/user@example.com"))
        assertNull(parseCustomerQr("stampmate://customer/12345"))
        assertNull(parseCustomerQr(""))
    }

    @Test
    fun oneStampAwayStateAndMessageFollowExactThresholdRules() {
        assertFalse(isOneStampAway(approvedStamps = 0, threshold = 4))
        assertFalse(isOneStampAway(approvedStamps = 2, threshold = 4))
        assertTrue(isOneStampAway(approvedStamps = 3, threshold = 4))
        assertFalse(isOneStampAway(approvedStamps = 4, threshold = 4))
        assertFalse(isOneStampAway(approvedStamps = 3, threshold = 4, isRewardUnlocked = true))
        assertTrue(isOneStampAway(approvedStamps = 0, threshold = 1))
        assertFalse(isOneStampAway(approvedStamps = 1, threshold = 1))
        assertFalse(isOneStampAway(approvedStamps = -1, threshold = 1))

        assertEquals(
            "Just 1 stamp away! Your next visit unlocks Free Cappuccino \uD83C\uDF89",
            oneStampAwayMessage("  Free Cappuccino  "),
        )
        assertEquals(
            "Just 1 stamp away! Your next visit unlocks your reward \uD83C\uDF89",
            oneStampAwayMessage("   "),
        )
    }

    @Test
    fun cooldownValidationHandlesActiveExpiredAndClockRollback() {
        val lastMs = 1_700_000_000_000L

        // No cooldown configured or no prior stamp
        assertEquals(0, evaluateCooldownRemainingSeconds(null, cooldownMinutes = 30, nowEpochMs = lastMs))
        assertEquals(0, evaluateCooldownRemainingSeconds(lastMs, cooldownMinutes = 0, nowEpochMs = lastMs))
        assertEquals("Ready", formatCooldownWait(0))

        // Active 30-minute cooldown, 10m30s elapsed -> 19m30s remaining (1170s)
        val remaining = evaluateCooldownRemainingSeconds(
            lastApprovedEpochMs = lastMs,
            cooldownMinutes = 30,
            nowEpochMs = lastMs + 630_000L,
        )
        assertEquals(1170, remaining)
        assertEquals("20 min left", formatCooldownWait(remaining))

        // Expired after full window
        assertEquals(
            0,
            evaluateCooldownRemainingSeconds(lastMs, cooldownMinutes = 30, nowEpochMs = lastMs + 1_800_000L),
        )

        // Clock rollback cannot extend cooldown past window duration
        val rolledBack = evaluateCooldownRemainingSeconds(
            lastApprovedEpochMs = lastMs,
            cooldownMinutes = 15,
            nowEpochMs = lastMs - 3_600_000L,
        )
        assertEquals(900, rolledBack)
        assertEquals("15 min left", formatCooldownWait(rolledBack))

        // Hour+ formatting
        assertEquals("2h left", formatCooldownWait(7200))
        assertEquals("1h 30m left", formatCooldownWait(5400))
    }

    @Test
    fun referralCodeFormattingAndShareCopyAreNormalized() {
        assertEquals("AB23CD45", normalizeReferralCode("  ab23cd45  "))
        assertTrue(isValidReferralCode("AB23CD45"))
        assertTrue(isValidReferralCode("xyz789"))
        assertFalse(isValidReferralCode("AB12")) // too short
        assertFalse(isValidReferralCode("AB1234567")) // too long
        assertFalse(isValidReferralCode("AB-1234")) // non-alphanumeric

        assertEquals(
            "Use my code AB23CD45 at Corner Chai on StampMate!",
            buildReferralShareMessage(" ab23cd45 ", "Corner Chai"),
        )
        assertEquals(
            "Use my code AB23CD45 on StampMate!",
            buildReferralShareMessage("ab23cd45"),
        )
        assertEquals(
            "2 / 4 referral bonus stamps earned this month",
            formatMonthlyReferralProgress(monthlyRewardedCount = 2, monthlyCap = 4),
        )
        assertEquals(
            "4 / 4 referral bonus stamps earned this month",
            formatMonthlyReferralProgress(monthlyRewardedCount = 9, monthlyCap = 4),
        )
        assertEquals("2 friends joined • 1 bonus stamp earned", formatReferralSummaryLine(pendingCount = 1, rewardedCount = 1))
        assertEquals("3 friends joined • 1 bonus stamp earned (1 capped)", formatReferralSummaryLine(pendingCount = 1, rewardedCount = 1, cappedCount = 1))
    }

    @Test
    fun referralApplyRejectsSelfReferralDuplicatePausedAndPostFirstStamp() {
        // Paused shop blocked
        assertEquals(
            "Referrals paused for this shop.",
            validateReferralApply(
                codeInput = "FRIEND99",
                ownReferralCode = "MYCODE12",
                hasAlreadyApplied = false,
                hasCompletedFirstStamp = false,
                shopReferralsEnabled = false,
            ),
        )
        // Self-referral blocked
        assertEquals(
            "You cannot use your own referral code.",
            validateReferralApply(
                codeInput = "mycode12",
                ownReferralCode = "MYCODE12",
                hasAlreadyApplied = false,
                hasCompletedFirstStamp = false,
            ),
        )
        // Already applied blocked
        assertNotNull(
            validateReferralApply(
                codeInput = "FRIEND99",
                ownReferralCode = "MYCODE12",
                hasAlreadyApplied = true,
                hasCompletedFirstStamp = false,
            ),
        )
        // Post first approved stamp blocked
        assertNotNull(
            validateReferralApply(
                codeInput = "FRIEND99",
                ownReferralCode = "MYCODE12",
                hasAlreadyApplied = false,
                hasCompletedFirstStamp = true,
            ),
        )
        // Valid new customer applying friend's code
        assertNull(
            validateReferralApply(
                codeInput = "friend99",
                ownReferralCode = "MYCODE12",
                hasAlreadyApplied = false,
                hasCompletedFirstStamp = false,
            ),
        )
    }

    @Test
    fun referralTransitionEnforcesReferrerOnlyAndFourPerMonthCap() {
        // Signup / 0 stamps does NOT reward
        assertEquals(
            ReferralBonusTransition.KEEP_PENDING,
            evaluateReferralTransition("pending", "u1", "u2", activeApprovedStampCount = 0, monthlyRewardedCount = 0, shopReferralEnabled = true),
        )
        // Under cap (0..3 rewarded this month): awards referrer ONLY
        assertEquals(
            ReferralBonusTransition.AWARD_REFERRER_ONLY,
            evaluateReferralTransition("pending", "u1", "u2", activeApprovedStampCount = 1, monthlyRewardedCount = 0, shopReferralEnabled = true),
        )
        assertEquals(
            ReferralBonusTransition.AWARD_REFERRER_ONLY,
            evaluateReferralTransition("pending", "u1", "u2", activeApprovedStampCount = 1, monthlyRewardedCount = 3, shopReferralEnabled = true),
        )
        // Boundary: 4th already rewarded this month -> capped (no bonus stamp)
        assertEquals(
            ReferralBonusTransition.CAPPED_MONTHLY_LIMIT,
            evaluateReferralTransition("pending", "u1", "u2", activeApprovedStampCount = 1, monthlyRewardedCount = 4, shopReferralEnabled = true),
        )
        assertEquals(
            ReferralBonusTransition.CAPPED_MONTHLY_LIMIT,
            evaluateReferralTransition("pending", "u1", "u2", activeApprovedStampCount = 1, monthlyRewardedCount = 5, shopReferralEnabled = true),
        )
        // Disabled shop leaves referral pending
        assertEquals(
            ReferralBonusTransition.KEEP_PENDING,
            evaluateReferralTransition("pending", "u1", "u2", activeApprovedStampCount = 1, monthlyRewardedCount = 1, shopReferralEnabled = false),
        )
        // Self-referral always rejected
        assertEquals(
            ReferralBonusTransition.REJECTED_SELF_REFERRAL,
            evaluateReferralTransition("pending", "u1", "u1", activeApprovedStampCount = 1, monthlyRewardedCount = 0, shopReferralEnabled = true),
        )
        // Already rewarded / already capped never re-trigger
        assertEquals(
            ReferralBonusTransition.ALREADY_REWARDED,
            evaluateReferralTransition("rewarded", "u1", "u2", activeApprovedStampCount = 1, monthlyRewardedCount = 1, shopReferralEnabled = true),
        )
        assertEquals(
            ReferralBonusTransition.ALREADY_CAPPED,
            evaluateReferralTransition("capped", "u1", "u2", activeApprovedStampCount = 1, monthlyRewardedCount = 4, shopReferralEnabled = true),
        )
        // Subsequent stamps do not retroactively trigger referral
        assertEquals(
            ReferralBonusTransition.NOT_ELIGIBLE,
            evaluateReferralTransition("pending", "u1", "u2", activeApprovedStampCount = 2, monthlyRewardedCount = 0, shopReferralEnabled = true),
        )
    }

    @Test
    fun ownerAnalyticsSummaryMapsClampsAndSortsRecentActivity() {
        val rawActivity = (1..7).map { i ->
            CounterActivityEntry(
                id = "a$i",
                eventType = if (i % 2 == 0) "grant_stamp_by_qr" else "redeem_reward",
                note = "Event $i",
                actorRole = if (i % 2 == 0) "cashier" else "owner",
                actorName = "Actor $i",
                createdAt = "2027-01-0${i}T10:00:00Z",
            )
        }
        val summary = buildOwnerAnalyticsSummary(
            stampsToday = 14,
            rewardsRedeemedToday = -2,
            newCustomersToday = 3,
            oneStampAwayCount = 5,
            activeStreaksCount = 4,
            referralsRewardedThisMonth = 2,
            rawLast7Days = listOf(
                SevenDayStampPoint("2027-01-01", "F", "Fri", 6),
                SevenDayStampPoint("2027-01-01", "F", "Fri", 4),
            ),
            rawRecentActivity = rawActivity,
            generatedAt = "2027-01-01T12:00:00Z",
            todayIsoDate = "2027-01-01",
        )
        assertEquals(14, summary.stampsToday)
        assertEquals(0, summary.rewardsRedeemedToday)
        assertEquals(3, summary.newCustomersToday)
        assertEquals(5, summary.oneStampAwayCount)
        assertEquals(4, summary.activeStreaksCount)
        assertEquals(2, summary.referralsRewardedThisMonth)
        assertTrue(summary.hasAnyActivityToday)
        assertTrue(summary.hasAny7DayActivity)
        assertEquals(10, summary.total7DayStamps)
        assertEquals(7, summary.last7DaysStamps.size)
        // Only latest 5 activity entries kept in descending timestamp order
        assertEquals(5, summary.recentActivity.size)
        assertEquals("a7", summary.recentActivity.first().id)
        assertEquals("a3", summary.recentActivity.last().id)
    }

    @Test
    fun sevenDayChartPadsMissingDaysAndClampsNegatives() {
        val padded = padLastSevenDaysStamps(
            raw = listOf(
                SevenDayStampPoint("2026-12-28", "M", "Mon", 3),
                SevenDayStampPoint("2026-12-30", "W", "Wed", -5),
                SevenDayStampPoint("2027-01-01", "F", "Fri", 8),
                SevenDayStampPoint("bad-date", "?", "?", 99),
            ),
            days = 7,
            todayIsoDate = "2027-01-01",
        )
        assertEquals(7, padded.size)
        assertEquals("2026-12-26", padded.first().isoDate)
        assertEquals("2027-01-01", padded.last().isoDate)
        assertEquals(listOf(0, 0, 3, 0, 0, 0, 8), padded.map { it.stamps })
        assertEquals("F", padded.last().dayLabel)
        assertEquals("Fri", padded.last().fullLabel)
    }

    @Test
    fun ownerAnalyticsZeroStateAndInsightLabelsFormatCleanly() {
        val empty = buildOwnerAnalyticsSummary(
            stampsToday = 0,
            rewardsRedeemedToday = 0,
            newCustomersToday = 0,
            oneStampAwayCount = 0,
            activeStreaksCount = 0,
            referralsRewardedThisMonth = 0,
            rawLast7Days = emptyList(),
            rawRecentActivity = emptyList(),
            todayIsoDate = "2027-01-01",
        )
        assertFalse(empty.hasAnyActivityToday)
        assertFalse(empty.hasAny7DayActivity)
        assertEquals(7, empty.last7DaysStamps.size)
        assertEquals(0, empty.total7DayStamps)
        assertTrue(empty.recentActivity.isEmpty())

        assertEquals("1 regular 1 stamp away", formatOneStampAwayText(1))
        assertEquals("4 regulars 1 stamp away", formatOneStampAwayText(4))
        assertEquals("1 active streak \uD83D\uDD25", formatActiveStreaksText(1))
        assertEquals("3 active streaks \uD83D\uDD25", formatActiveStreaksText(3))
        assertEquals("1 referral win this month", formatReferralWinsText(1))
        assertEquals("6 referral wins this month", formatReferralWinsText(6))
        assertEquals("QR Scan", formatActivityBadge("grant_stamp_by_qr"))
        assertEquals("Reversed", formatActivityBadge("reverse_stamp_transaction"))
        assertEquals("Cashier", formatActorRoleLabel("cashier"))
        assertEquals("Owner", formatActorRoleLabel("owner"))
    }

    @Test
    fun rotatingQrParserAndBuilderValidateHexTokensAndDetectLegacyStaticQr() {
        val token = "9F8E7D6C5B4A3210FEDCBA9876543210"
        val built = buildRotatingCustomerQrUri("  $token  ")
        assertEquals("stampmate://qr/${token.lowercase()}", built)
        assertEquals(token.lowercase(), parseRotatingCustomerQr(built))
        assertEquals(token.lowercase(), parseRotatingCustomerQr("  STAMPMATE://QR/$token  "))

        // Rejects too short, non-hex, query params, shop QRs, legacy static QRs, and emails
        assertNull(parseRotatingCustomerQr("stampmate://qr/abcdef123456"))
        assertNull(parseRotatingCustomerQr("stampmate://qr/${token}z"))
        assertNull(parseRotatingCustomerQr("stampmate://qr/${token.lowercase()}?bonus=1"))
        assertNull(parseRotatingCustomerQr("stampmate://shop/7a1c4e92-3b8d-4f0a-9c1e-5d2b6a8f0e31"))
        assertNull(parseRotatingCustomerQr("stampmate://customer/7a1c4e92-3b8d-4f0a-9c1e-5d2b6a8f0e31"))
        assertNull(parseRotatingCustomerQr("stampmate://qr/user@example.com"))
        assertNull(parseRotatingCustomerQr(""))

        // Legacy static detection
        assertTrue(isLegacyStaticCustomerQr("stampmate://customer/7a1c4e92-3b8d-4f0a-9c1e-5d2b6a8f0e31"))
        assertFalse(isLegacyStaticCustomerQr(built))
        assertFalse(isLegacyStaticCustomerQr("stampmate://shop/7a1c4e92-3b8d-4f0a-9c1e-5d2b6a8f0e31"))
    }

    @Test
    fun qrCountdownFormattingMatchesLiveAndRefreshingStates() {
        assertEquals("Refreshes in 60s \u2022 Screenshots won't work", formatQrCountdownText(60))
        assertEquals("Refreshes in 42s \u2022 Screenshots won't work", formatQrCountdownText(42))
        assertEquals("Refreshes in 1s \u2022 Screenshots won't work", formatQrCountdownText(1))
        assertEquals("Refreshing QR...", formatQrCountdownText(0))
        assertEquals("Refreshing QR...", formatQrCountdownText(-5))
    }

    @Test
    fun qrTokenRefreshLogicPausesInBackgroundPreviewAndWhileLoading() {
        // Paused/backgrounded screen never refreshes
        assertFalse(
            shouldRefreshQrToken(
                isScreenActive = false,
                isPreview = false,
                isLoading = false,
                hasToken = false,
                remainingSeconds = 0,
            ),
        )
        // Preview mode never calls server RPC
        assertFalse(
            shouldRefreshQrToken(
                isScreenActive = true,
                isPreview = true,
                isLoading = false,
                hasToken = false,
                remainingSeconds = 0,
            ),
        )
        // Already loading avoids duplicate requests
        assertFalse(
            shouldRefreshQrToken(
                isScreenActive = true,
                isPreview = false,
                isLoading = true,
                hasToken = false,
                remainingSeconds = 0,
            ),
        )
        // Active with no token or expired countdown triggers refresh
        assertTrue(
            shouldRefreshQrToken(
                isScreenActive = true,
                isPreview = false,
                isLoading = false,
                hasToken = false,
                remainingSeconds = 60,
            ),
        )
        assertTrue(
            shouldRefreshQrToken(
                isScreenActive = true,
                isPreview = false,
                isLoading = false,
                hasToken = true,
                remainingSeconds = 0,
            ),
        )
        // Active with valid live token does not refresh
        assertFalse(
            shouldRefreshQrToken(
                isScreenActive = true,
                isPreview = false,
                isLoading = false,
                hasToken = true,
                remainingSeconds = 42,
            ),
        )
    }

    @Test
    fun qrScanErrorMappingProducesFriendlyCounterMessages() {
        assertEquals(
            "QR expired \u2014 ask customer to refresh.",
            mapQrScanErrorMessage("QR token expired at server time"),
        )
        assertEquals(
            "QR already used \u2014 ask customer to refresh.",
            mapQrScanErrorMessage("This QR token was already used"),
        )
        assertEquals(
            "Old static QR \u2014 ask customer to open their live StampMate QR.",
            mapQrScanErrorMessage("Legacy static QR codes are disabled"),
        )
        assertEquals(
            "Invalid QR code \u2014 ask customer to refresh.",
            mapQrScanErrorMessage("Token not found"),
        )
        assertEquals(
            "You cannot scan your own QR code to grant stamps.",
            mapQrScanErrorMessage("Cannot grant stamps to yourself"),
        )
        assertEquals(
            "Cooldown active: max 1 stamp per 30 min",
            mapQrScanErrorMessage("Cooldown active: max 1 stamp per 30 min"),
        )
        assertEquals(
            "Rotating QR requires SQL migration 014 in Supabase.",
            mapQrScanErrorMessage("Could not find the function public.generate_customer_qr_token in the schema cache"),
        )
        assertEquals(
            "Could not verify QR code \u2014 ask customer to refresh.",
            mapQrScanErrorMessage("   "),
        )
    }

    @Test
    fun customerWalletSummaryShowsExactZerosAndRanksOwnedCards() {
        val empty = buildCustomerWalletSummary(emptyList())
        assertEquals(0, empty.totalStamps)
        assertEquals(0, empty.activeCardsCount)
        assertEquals(0, empty.rewardsReadyCount)
        assertEquals(0, empty.redeemedCount)
        assertTrue(empty.items.isEmpty())

        val summary = buildCustomerWalletSummary(
            listOf(
                WalletCardInput("c1", "Corner Chai", stampCount = 2, threshold = 5, rewardTitle = "Free chai", status = "active", hasUnlockedReward = false),
                WalletCardInput("c2", "Bakery Hub", stampCount = 4, threshold = 4, rewardTitle = "Free puff", status = "reward_unlocked", hasUnlockedReward = true),
                WalletCardInput("c3", "Juice Bar", stampCount = -1, threshold = 0, rewardTitle = "Free juice", status = "active", hasUnlockedReward = false),
                WalletCardInput("c4", "Old Cafe", stampCount = 6, threshold = 6, rewardTitle = "Free coffee", status = "completed", hasUnlockedReward = false),
            ),
        )
        assertEquals(12, summary.totalStamps) // 2 + 4 + 0 + 6
        assertEquals(3, summary.activeCardsCount)
        assertEquals(1, summary.rewardsReadyCount)
        assertEquals(1, summary.redeemedCount)
        assertEquals(listOf("c2", "c1", "c3"), summary.items.map { it.id })
        assertTrue(summary.items.first().isRewardReady)
        assertEquals(1, summary.items.last().threshold) // clamped from 0
        assertEquals(0, summary.items.last().stampCount) // clamped from -1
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
