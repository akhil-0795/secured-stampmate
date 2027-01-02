package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CounterActivityEntry
import com.example.domain.OwnerAnalyticsSummary
import com.example.domain.SevenDayStampPoint
import com.example.domain.formatActiveStreaksText
import com.example.domain.formatActivityBadge
import com.example.domain.formatActorRoleLabel
import com.example.domain.formatOneStampAwayText
import com.example.domain.formatReferralWinsText
import com.example.domain.formatShortTimestamp
import com.example.ui.theme.extraColors

@Composable
fun TodayAtAGlanceRow(
    analytics: OwnerAnalyticsSummary,
    hasLiveStats: Boolean,
    modifier: Modifier = Modifier,
) {
    val tertiaryAccent = MaterialTheme.extraColors.warning
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TodayMetricCard(
            label = "Stamps\nToday",
            value = if (hasLiveStats) analytics.stampsToday.toString() else "—",
            active = hasLiveStats && analytics.stampsToday > 0,
            icon = Icons.Filled.Verified,
            accentColor = MaterialTheme.colorScheme.primary,
            testTag = "today_stamps_card",
            modifier = Modifier.weight(1f),
        )
        TodayMetricCard(
            label = "Rewards\nToday",
            value = if (hasLiveStats) analytics.rewardsRedeemedToday.toString() else "—",
            active = hasLiveStats && analytics.rewardsRedeemedToday > 0,
            icon = Icons.Filled.CardGiftcard,
            accentColor = MaterialTheme.extraColors.success,
            testTag = "today_rewards_card",
            modifier = Modifier.weight(1f),
        )
        TodayMetricCard(
            label = "New\nToday",
            value = if (hasLiveStats) analytics.newCustomersToday.toString() else "—",
            active = hasLiveStats && analytics.newCustomersToday > 0,
            icon = Icons.Filled.PersonAdd,
            accentColor = tertiaryAccent,
            testTag = "today_new_customers_card",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TodayMetricCard(
    label: String,
    value: String,
    active: Boolean,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = if (active) accentColor.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) accentColor.copy(alpha = 0.40f) else MaterialTheme.extraColors.border,
        ),
        tonalElevation = if (active) 2.dp else 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp)
                .semantics {
                    val flatLabel = label.replace('\n', ' ')
                    contentDescription = if (value == "—") "$flatLabel: no data yet" else "$flatLabel: $value"
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = if (active) 0.20f else 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(17.dp),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                ),
                color = if (active) accentColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.extraColors.muted,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

@Composable
fun OwnerInsightsGrid(
    analytics: OwnerAnalyticsSummary,
    hasLiveStats: Boolean,
    modifier: Modifier = Modifier,
) {
    val streakColor = MaterialTheme.extraColors.warning
    val nudgeColor = MaterialTheme.extraColors.warning
    val referralColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            InsightTile(
                icon = Icons.Filled.Star,
                accentColor = nudgeColor,
                value = if (hasLiveStats) analytics.oneStampAwayCount.toString() else "—",
                headline = if (hasLiveStats) {
                    formatOneStampAwayText(analytics.oneStampAwayCount)
                } else {
                    "Regulars 1 stamp away"
                },
                highlighted = hasLiveStats && analytics.oneStampAwayCount > 0,
                testTag = "insight_one_stamp_away",
                modifier = Modifier.weight(1f),
            )
            InsightTile(
                icon = Icons.Filled.LocalFireDepartment,
                accentColor = streakColor,
                value = if (hasLiveStats) analytics.activeStreaksCount.toString() else "—",
                headline = if (hasLiveStats) {
                    formatActiveStreaksText(analytics.activeStreaksCount)
                } else {
                    "Active streaks \uD83D\uDD25"
                },
                highlighted = hasLiveStats && analytics.activeStreaksCount > 0,
                testTag = "insight_active_streaks",
                modifier = Modifier.weight(1f),
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("insight_referrals_month"),
            shape = RoundedCornerShape(16.dp),
            color = if (hasLiveStats && analytics.referralsRewardedThisMonth > 0) {
                referralColor.copy(alpha = 0.10f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                1.dp,
                if (hasLiveStats && analytics.referralsRewardedThisMonth > 0) {
                    referralColor.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.extraColors.border
                },
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(referralColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.GroupAdd,
                        contentDescription = null,
                        tint = referralColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasLiveStats) {
                            formatReferralWinsText(analytics.referralsRewardedThisMonth)
                        } else {
                            "Referral wins this month"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Rewarded referrals bringing new regulars (cap 4/referrer)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.extraColors.muted,
                    )
                }
                Text(
                    text = if (hasLiveStats) analytics.referralsRewardedThisMonth.toString() else "—",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (hasLiveStats && analytics.referralsRewardedThisMonth > 0) {
                        referralColor
                    } else {
                        MaterialTheme.extraColors.muted
                    },
                )
            }
        }
    }
}

@Composable
private fun InsightTile(
    icon: ImageVector,
    accentColor: Color,
    value: String,
    headline: String,
    highlighted: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) accentColor.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) accentColor.copy(alpha = 0.38f) else MaterialTheme.extraColors.border,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = if (highlighted) 0.22f else 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (highlighted) accentColor else MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = headline,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SevenDayStampsBarChartCard(
    points: List<SevenDayStampPoint>,
    modifier: Modifier = Modifier,
) {
    val totalStamps = points.sumOf { it.stamps }
    val maxVal = maxOf(1, points.maxOfOrNull { it.stamps } ?: 1)

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryBarColor = primaryColor.copy(alpha = 0.55f)
    val trackColor = MaterialTheme.extraColors.border
    val mutedColor = MaterialTheme.extraColors.muted

    StampMateCard(
        modifier = modifier.testTag("seven_day_stamps_chart_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(primaryColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.TrendingUp,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column {
                    Text(
                        text = "7-day stamps",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Includes batch stamps & QR scans",
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor,
                    )
                }
            }
            StatusPill(
                text = "$totalStamps total",
                containerColor = primaryColor.copy(alpha = 0.12f),
                contentColor = primaryColor,
            )
        }

        if (points.isEmpty() || totalStamps == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.extraColors.subtleSurface),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = null,
                        tint = mutedColor,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "No activity yet today—scan a customer's QR to get started!",
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            val summaryDesc = points.joinToString(", ") { "${it.fullLabel}: ${it.stamps}" }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "7-day stamps chart. $summaryDesc" },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Count labels aligned cleanly above each bar for full font-scale accessibility
                Row(modifier = Modifier.fillMaxWidth()) {
                    points.forEachIndexed { index, point ->
                        val isToday = index == points.lastIndex
                        Text(
                            text = if (point.stamps > 0) point.stamps.toString() else "",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (isToday) primaryColor else mutedColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp),
                ) {
                    val baselineY = size.height - 4f
                    val midY = baselineY * 0.5f
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    // Subtle mid-level guide line
                    drawLine(
                        color = trackColor.copy(alpha = 0.65f),
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1.5f,
                        pathEffect = dashEffect,
                    )
                    // Baseline
                    drawLine(
                        color = trackColor,
                        start = Offset(0f, baselineY),
                        end = Offset(size.width, baselineY),
                        strokeWidth = 2f,
                    )

                    val slotWidth = size.width / points.size.toFloat()
                    val barWidth = (slotWidth * 0.46f).coerceIn(10f, 38f)
                    val maxBarHeight = (baselineY - 10f).coerceAtLeast(12f)
                    val radius = CornerRadius(10f, 10f)

                    points.forEachIndexed { index, point ->
                        val isToday = index == points.lastIndex
                        val startX = index * slotWidth + (slotWidth - barWidth) / 2f

                        if (point.stamps > 0) {
                            val heightRatio = point.stamps.toFloat() / maxVal.toFloat()
                            val barHeight = (heightRatio * maxBarHeight).coerceAtLeast(10f)
                            val topY = baselineY - barHeight
                            val barBrush = Brush.verticalGradient(
                                colors = if (isToday) {
                                    listOf(primaryColor, primaryColor.copy(alpha = 0.78f))
                                } else {
                                    listOf(secondaryBarColor, secondaryBarColor.copy(alpha = 0.45f))
                                },
                                startY = topY,
                                endY = baselineY,
                            )
                            drawRoundRect(
                                brush = barBrush,
                                topLeft = Offset(startX, topY),
                                size = Size(barWidth, barHeight),
                                cornerRadius = radius,
                            )
                        } else {
                            drawRoundRect(
                                color = trackColor.copy(alpha = 0.55f),
                                topLeft = Offset(startX, baselineY - 6f),
                                size = Size(barWidth, 6f),
                                cornerRadius = CornerRadius(4f, 4f),
                            )
                        }
                    }
                }

                // Single-letter day labels (M, T, W, etc.) with Today indicator dot
                Row(modifier = Modifier.fillMaxWidth()) {
                    points.forEachIndexed { index, point ->
                        val isToday = index == points.lastIndex
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = point.dayLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium,
                                ),
                                color = if (isToday) primaryColor else mutedColor,
                                textAlign = TextAlign.Center,
                            )
                            if (isToday) {
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(primaryColor),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecentCounterActivityCard(
    entries: List<CounterActivityEntry>,
    modifier: Modifier = Modifier,
) {
    val mutedColor = MaterialTheme.extraColors.muted

    StampMateCard(
        modifier = modifier.testTag("recent_counter_activity_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.extraColors.subtleSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Recent counter activity",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Latest 5 events from your shop audit log",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor,
                )
            }
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.extraColors.subtleSurface)
                    .padding(vertical = 20.dp, horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No activity yet today—scan a customer's QR to get started!",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedColor,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                entries.forEachIndexed { index, entry ->
                    val badgeLabel = formatActivityBadge(entry.eventType)
                    val roleLabel = formatActorRoleLabel(entry.actorRole)
                    val (badgeBg, badgeFg) = activityBadgeColors(entry.eventType)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatusPill(
                            text = badgeLabel,
                            containerColor = badgeBg,
                            contentColor = badgeFg,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = entry.note,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (roleLabel == "Cashier") {
                                        MaterialTheme.extraColors.info.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.extraColors.subtleSurface
                                    },
                                ) {
                                    Text(
                                        text = roleLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (roleLabel == "Cashier") MaterialTheme.extraColors.info else mutedColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = formatShortTimestamp(entry.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = mutedColor,
                                )
                            }
                        }
                    }
                    if (index < entries.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.extraColors.border.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

@Composable
private fun activityBadgeColors(eventType: String): Pair<Color, Color> = when (eventType.lowercase()) {
    "grant_stamp_by_qr", "approve_stamp_request" ->
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) to MaterialTheme.colorScheme.primary
    "redeem_reward" ->
        MaterialTheme.extraColors.success.copy(alpha = 0.16f) to MaterialTheme.extraColors.success
    "reverse_stamp_transaction", "reject_stamp_request" ->
        MaterialTheme.colorScheme.error.copy(alpha = 0.14f) to MaterialTheme.colorScheme.error
    "referral_bonus_awarded" ->
        MaterialTheme.extraColors.accentViolet.copy(alpha = 0.15f) to MaterialTheme.extraColors.accentViolet
    "referral_bonus_capped" ->
        MaterialTheme.extraColors.warning.copy(alpha = 0.16f) to MaterialTheme.extraColors.warning
    else ->
        MaterialTheme.extraColors.subtleSurface to MaterialTheme.extraColors.muted
}
