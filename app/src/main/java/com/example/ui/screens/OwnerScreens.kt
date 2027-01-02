package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RecentApprovalRow
import com.example.data.UserSession
import com.example.domain.formatShortTimestamp
import com.example.ui.OwnerUiState
import com.example.ui.components.ActivityBarChartCard
import com.example.ui.components.AnimatedFireLogo
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.OwnerInsightsGrid
import com.example.ui.components.RecentCounterActivityCard
import com.example.ui.components.RetentionBreakdownCard
import com.example.ui.components.SevenDayStampsBarChartCard
import com.example.ui.components.ShimmerCardSkeleton
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateField
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateSectionLabel
import com.example.ui.components.StatusPill
import com.example.ui.components.TodayAtAGlanceRow
import com.example.ui.theme.extraColors

@Composable
fun OwnerDashboardScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    onOpenRequests: () -> Unit = {},
    onOpenQrScanner: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val stats = ownerState.stats
    val hasLiveStats = session != null && ownerState.business != null

    val secondaryTiles = listOf(
        Triple("Customers", if (hasLiveStats) stats.registeredCustomers.toString() else "—", Icons.Filled.Groups),
        Triple("Active", if (hasLiveStats) stats.activeCustomers.toString() else "—", Icons.Filled.CheckCircle),
        Triple("Repeat", if (hasLiveStats) stats.repeatCustomers.toString() else "—", Icons.Filled.Repeat),
        Triple("Inactive", if (hasLiveStats) stats.inactiveCustomers.toString() else "—", Icons.Filled.Schedule),
        Triple("Stamps", if (hasLiveStats) stats.approvedStamps.toString() else "—", Icons.Filled.Verified),
        Triple("Redeemed", if (hasLiveStats) stats.rewardsRedeemed.toString() else "—", Icons.Filled.CardGiftcard),
    )

    StampMateScreen(
        modifier = modifier,
        isRefreshing = session != null && ownerState.loading && ownerState.business != null,
        onRefresh = if (session != null) onRefresh else null,
    ) {
        if (ownerState.business != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MonogramAvatar(name = ownerState.business.name, size = 46.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ownerState.business.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Live figures from your shop's records",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.extraColors.muted,
                    )
                }
                if (session != null) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !ownerState.loading,
                        modifier = Modifier.testTag("owner_dashboard_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh dashboard stats",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        } else {
            val intro = if (session == null) {
                "Preview mode: sign in to see your shop's real records. Nothing is estimated."
            } else {
                "Register your business in the Profile tab to start tracking records."
            }
            StampMateBody(text = intro, muted = true)
        }

        if (ownerState.loading && session != null && ownerState.business == null) {
            ShimmerCardSkeleton(count = 2)
        }
        if (ownerState.error != null) {
            StampMateCard(
                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
            ) {
                Text(
                    text = ownerState.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        if (hasLiveStats) {
            StampMateButton(
                label = "Scan customer QR to stamp",
                leadingIcon = Icons.Filled.QrCodeScanner,
                onClick = onOpenQrScanner,
                testTag = "owner_dashboard_scan_qr_button",
            )
        } else {
            StampMateCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
            ) {
                StampMateButton(
                    label = "Scan customer QR to stamp",
                    leadingIcon = Icons.Filled.QrCodeScanner,
                    enabled = false,
                    onClick = {},
                    testTag = "owner_dashboard_scan_qr_preview",
                )
                Text(
                    text = "Sign in as a shop owner or cashier to scan customer QR codes and grant instant stamps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extraColors.muted,
                )
            }
        }

        if (hasLiveStats && ownerState.analyticsError != null) {
            StampMateCard(
                containerColor = MaterialTheme.extraColors.warning.copy(alpha = 0.08f),
                borderColor = MaterialTheme.extraColors.warning.copy(alpha = 0.35f),
            ) {
                Text(
                    text = ownerState.analyticsError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extraColors.warning,
                )
            }
        }

        // Today at a Glance (3-card row)
        StampMateSectionLabel(text = "Today at a glance")
        TodayAtAGlanceRow(
            analytics = ownerState.analytics,
            hasLiveStats = hasLiveStats && ownerState.analyticsLoaded,
        )

        // Hero Action KPI row — tappable straight into Requests tab
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ActionKpiCard(
                label = if (hasLiveStats && ownerState.streakRequests.isNotEmpty()) {
                    "Pending (${ownerState.streakRequests.size} streak)"
                } else {
                    "Pending requests"
                },
                value = if (hasLiveStats) (stats.pendingRequests + ownerState.streakRequests.size).toString() else "—",
                icon = Icons.Filled.NotificationsActive,
                accentColor = MaterialTheme.colorScheme.primary,
                highlighted = hasLiveStats && (stats.pendingRequests + ownerState.streakRequests.size) > 0,
                onClick = onOpenRequests,
                testTag = "kpi_pending_requests_card",
                modifier = Modifier.weight(1f),
            )
            ActionKpiCard(
                label = "Rewards to redeem",
                value = if (hasLiveStats) stats.rewardsUnlocked.toString() else "—",
                icon = Icons.Filled.CardGiftcard,
                accentColor = MaterialTheme.extraColors.success,
                highlighted = hasLiveStats && stats.rewardsUnlocked > 0,
                onClick = onOpenRequests,
                testTag = "kpi_rewards_unlocked_card",
                modifier = Modifier.weight(1f),
            )
        }

        // Motivating Insights Grid
        StampMateSectionLabel(text = "Shop insights")
        OwnerInsightsGrid(
            analytics = ownerState.analytics,
            hasLiveStats = hasLiveStats && ownerState.analyticsLoaded,
        )

        if (hasLiveStats) {
            SevenDayStampsBarChartCard(points = ownerState.analytics.last7DaysStamps)
            RecentCounterActivityCard(entries = ownerState.analytics.recentActivity)
        }

        // Compact 2x3 overview metrics
        StampMateSectionLabel(text = "Shop overview")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            secondaryTiles.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { (label, value, icon) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.extraColors.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.extraColors.subtleSurface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.semantics {
                                            contentDescription = if (value == "—") "$label: no data yet" else "$label: $value"
                                        },
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.extraColors.muted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (hasLiveStats) {
            if (!ownerState.analyticsLoaded) {
                ActivityBarChartCard(series = stats.dailyActivity)
            }
            RetentionBreakdownCard(
                registered = stats.registeredCustomers,
                active = stats.activeCustomers,
                repeat = stats.repeatCustomers,
                inactive = stats.inactiveCustomers,
                inactiveDays = stats.inactiveThresholdDays,
            )
        }
    }
}

@Composable
private fun ActionKpiCard(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (highlighted) accentColor.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) accentColor.copy(alpha = 0.5f) else MaterialTheme.extraColors.border,
        ),
        shadowElevation = if (highlighted) 2.dp else 1.dp,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accentColor.copy(alpha = if (highlighted) 0.2f else 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (highlighted) {
                    StatusPill(
                        text = "Action",
                        containerColor = accentColor,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.displaySmall,
                color = if (highlighted) accentColor else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics {
                    contentDescription = if (value == "—") "$label: no data yet" else "$label: $value"
                },
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) accentColor else MaterialTheme.extraColors.muted,
            )
        }
    }
}

@Composable
fun OwnerRequestsScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    onApprove: (String, Double?, Int) -> Unit,
    onReject: (String, String?) -> Unit,
    onRedeem: (String) -> Unit,
    onReverseApproval: (String, String) -> Unit = { _, _ -> },
    onApproveStreak: (String) -> Unit = {},
    onRejectStreak: (String) -> Unit = {},
    onOpenQrScanner: () -> Unit = {},
    isCashierMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var undoTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var undoReason by rememberSaveable { mutableStateOf("") }
    val selectedUndoRow: RecentApprovalRow? = undoTarget?.let { id ->
        ownerState.recentApprovals.firstOrNull { it.transactionId == id }
    }

    StampMateScreen(
        modifier = modifier,
        isRefreshing = session != null && ownerState.business != null && ownerState.loading,
        onRefresh = if (session != null && ownerState.business != null) onRefresh else null,
    ) {
        if (session == null) {
            StampMateCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
            ) {
                StampMateButton(
                    label = "Scan customer QR to stamp",
                    leadingIcon = Icons.Filled.QrCodeScanner,
                    enabled = false,
                    onClick = {},
                    testTag = "owner_requests_scan_qr_preview",
                )
                Text(
                    text = "Sign in as a shop owner or cashier to scan a customer's unique QR code and stamp their card.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extraColors.muted,
                )
            }
            EmptyStateCard(
                icon = Icons.Filled.Notifications,
                title = stringResource(R.string.requests_empty_title),
                message = "Sign in as a business owner to approve or reject customer stamp requests.",
            )
            return@StampMateScreen
        }
        if (ownerState.business == null) {
            if (ownerState.loading) {
                ShimmerCardSkeleton(count = 2)
            } else {
                StampMateCard {
                    StampMateBody(text = stringResource(R.string.program_register_first))
                }
            }
            return@StampMateScreen
        }
        if (ownerState.loading && ownerState.pendingRequests.isEmpty() && ownerState.unlockedRewards.isEmpty()) {
            ShimmerCardSkeleton(count = 2)
        }
        if (ownerState.error != null) {
            StampMateCard(
                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
            ) {
                Text(
                    text = ownerState.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (ownerState.message != null) {
            StatusPill(
                text = ownerState.message,
                icon = Icons.Filled.CheckCircle,
                containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.14f),
                contentColor = MaterialTheme.extraColors.success,
            )
        }

        StampMateButton(
            label = "Scan customer QR to stamp",
            leadingIcon = Icons.Filled.QrCodeScanner,
            onClick = onOpenQrScanner,
            testTag = "owner_requests_scan_qr_button",
        )

        StampMateSectionLabel(text = "Pending stamp requests (${ownerState.pendingRequests.size})")
        if (ownerState.pendingRequests.isEmpty() && !ownerState.loading) {
            EmptyStateCard(
                icon = Icons.Filled.Notifications,
                title = stringResource(R.string.requests_empty_title),
                message = "Customer stamp requests will appear here for you to verify and approve.",
            )
        } else {
            ownerState.pendingRequests.forEach { req ->
                val busy = ownerState.processingId == req.id
                var spendInput by rememberSaveable(req.id) { mutableStateOf("") }
                var batchStamps by rememberSaveable(req.id) { mutableIntStateOf(1) }
                StampMateCard(
                    borderColor = MaterialTheme.extraColors.warning.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MonogramAvatar(name = req.customerName, size = 44.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = req.customerName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (req.customerEmail.isNotBlank()) {
                                Text(
                                    text = req.customerEmail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.extraColors.muted,
                                )
                            }
                        }
                        StatusPill(
                            text = "Pending",
                            icon = Icons.Filled.Schedule,
                            containerColor = MaterialTheme.extraColors.warning.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.extraColors.warning,
                        )
                    }
                    Text(
                        text = "Requested ${formatShortTimestamp(req.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.extraColors.muted,
                    )
                    if (req.ruleType == "spend") {
                        StampMateField(
                            label = if (req.minSpendAmount != null) {
                                "Confirm purchase amount (min ₹${req.minSpendAmount})"
                            } else {
                                "Confirm purchase amount (₹)"
                            },
                            value = spendInput,
                            onValueChange = { spendInput = it },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            testTag = "spend_confirm_input_${req.id}",
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Stamps to grant (max 10):",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.extraColors.muted,
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.extraColors.subtleSurface,
                                border = BorderStroke(1.dp, MaterialTheme.extraColors.border),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { if (batchStamps > 1) batchStamps -= 1 },
                                        enabled = !busy && batchStamps > 1,
                                        modifier = Modifier.testTag("batch_stamp_minus_${req.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Remove,
                                            contentDescription = "Decrease stamps",
                                        )
                                    }
                                    Text(
                                        text = "+$batchStamps",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                    )
                                    IconButton(
                                        onClick = { if (batchStamps < 10) batchStamps += 1 },
                                        enabled = !busy && batchStamps < 10,
                                        modifier = Modifier.testTag("batch_stamp_plus_${req.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Increase stamps",
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(1, 2, 3, 5).forEach { countOption ->
                                FilterChip(
                                    selected = batchStamps == countOption,
                                    onClick = { batchStamps = countOption },
                                    enabled = !busy,
                                    label = { Text("+$countOption") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("batch_stamp_${countOption}_${req.id}"),
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StampMateButton(
                            label = if (busy) "Approving..." else "Approve (+$batchStamps)",
                            enabled = !busy,
                            loading = busy,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val spend = spendInput.toDoubleOrNull()
                                onApprove(req.id, if (req.ruleType == "spend") spend else null, batchStamps)
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "approve_request_${req.id}",
                        )
                        StampMateButton(
                            label = "Reject",
                            secondary = true,
                            enabled = !busy,
                            onClick = { onReject(req.id, null) },
                            modifier = Modifier.weight(1f),
                            testTag = "reject_request_${req.id}",
                        )
                    }
                }
            }
        }

        if (ownerState.streakRequests.isNotEmpty()) {
            StampMateSectionLabel(text = "Streak check-in requests (${ownerState.streakRequests.size})")
            ownerState.streakRequests.forEach { sreq ->
                val busy = ownerState.processingId == sreq.id
                StampMateCard(
                    borderColor = MaterialTheme.extraColors.warning.copy(alpha = 0.55f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AnimatedFireLogo(size = 38.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sreq.customerName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (sreq.customerEmail.isNotBlank()) {
                                Text(
                                    text = sreq.customerEmail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.extraColors.muted,
                                )
                            }
                        }
                        StatusPill(
                            text = "Streak",
                            containerColor = MaterialTheme.extraColors.warningContainer,
                            contentColor = MaterialTheme.extraColors.warning,
                        )
                    }
                    Text(
                        text = "Requested ${formatShortTimestamp(sreq.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.extraColors.muted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StampMateButton(
                            label = if (busy) "Approving..." else "Approve streak (+1)",
                            enabled = !busy,
                            loading = busy,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onApproveStreak(sreq.id)
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "approve_streak_${sreq.id}",
                        )
                        StampMateButton(
                            label = "Reject",
                            secondary = true,
                            enabled = !busy,
                            onClick = { onRejectStreak(sreq.id) },
                            modifier = Modifier.weight(1f),
                            testTag = "reject_streak_${sreq.id}",
                        )
                    }
                }
            }
        }

        if (!isCashierMode && ownerState.unlockedRewards.isNotEmpty()) {
            StampMateSectionLabel(text = "Rewards ready to redeem (${ownerState.unlockedRewards.size})")
            ownerState.unlockedRewards.forEach { reward ->
                val busy = ownerState.processingId == reward.id
                StampMateCard(
                    containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.06f),
                    borderColor = MaterialTheme.extraColors.success.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MonogramAvatar(
                            name = reward.customerName,
                            size = 44.dp,
                            containerColor = MaterialTheme.extraColors.success,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = reward.customerName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = reward.rewardTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.extraColors.success,
                            )
                        }
                        StatusPill(
                            text = "Unlocked",
                            icon = Icons.Filled.CardGiftcard,
                            containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.16f),
                            contentColor = MaterialTheme.extraColors.success,
                        )
                    }
                    StampMateButton(
                        label = if (busy) "Redeeming..." else "Confirm redemption",
                        enabled = !busy,
                        loading = busy,
                        leadingIcon = Icons.Filled.CheckCircle,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRedeem(reward.id)
                        },
                        testTag = "redeem_reward_${reward.id}",
                    )
                }
            }
        }

        if (!isCashierMode && ownerState.recentApprovals.isNotEmpty()) {
            StampMateSectionLabel(text = "Recent approved stamps")
            ownerState.recentApprovals.forEach { approval ->
                val busy = ownerState.processingId == approval.transactionId
                StampMateCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MonogramAvatar(name = approval.customerName, size = 40.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = approval.customerName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "+${approval.stampsGranted} stamp${if (approval.stampsGranted == 1) "" else "s"} · ${formatShortTimestamp(approval.createdAt)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.extraColors.muted,
                            )
                        }
                        when {
                            approval.isReversed -> StatusPill(
                                text = "Reversed",
                                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                            approval.cardCompleted -> StatusPill(
                                text = "Redeemed",
                                containerColor = MaterialTheme.extraColors.subtleSurface,
                                contentColor = MaterialTheme.extraColors.muted,
                            )
                            else -> OutlinedButton(
                                onClick = {
                                    undoReason = "Approved by mistake"
                                    undoTarget = approval.transactionId
                                },
                                enabled = !busy,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("undo_approval_${approval.transactionId}"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (busy) "..." else " Undo",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (!isCashierMode && selectedUndoRow != null) {
        val reasonTrimmed = undoReason.trim()
        val reasonValid = reasonTrimmed.length >= 3
        AlertDialog(
            onDismissRequest = { undoTarget = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Undo +${selectedUndoRow.stampsGranted} stamp${if (selectedUndoRow.stampsGranted == 1) "" else "s"}?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "This reverses +${selectedUndoRow.stampsGranted} stamp(s) for ${selectedUndoRow.customerName}, keeps an audit record, and notifies the customer. If an unredeemed reward was unlocked solely by this approval, it will be reverted.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.extraColors.muted,
                    )
                    StampMateField(
                        label = "Reason for reversal (required)",
                        value = undoReason,
                        onValueChange = { undoReason = it },
                        placeholder = "e.g. Approved by mistake",
                        maxLength = 160,
                        error = if (reasonValid) null else "Enter at least 3 characters.",
                        testTag = "undo_reason_input",
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = reasonValid,
                    onClick = {
                        val id = selectedUndoRow.transactionId
                        undoTarget = null
                        onReverseApproval(id, reasonTrimmed)
                    },
                    modifier = Modifier.testTag("confirm_undo_approval_button"),
                ) {
                    Text(
                        text = "Reverse stamp",
                        color = if (reasonValid) MaterialTheme.colorScheme.error else MaterialTheme.extraColors.muted,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { undoTarget = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.primary)
                }
            },
        )
    }
}

@Composable
fun OwnerCustomersScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    onSendInactiveReminders: (Int) -> Unit,
    onOpenHelp: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    StampMateScreen(
        modifier = modifier,
        isRefreshing = session != null && ownerState.business != null && ownerState.loading,
        onRefresh = if (session != null && ownerState.business != null) onRefresh else null,
    ) {
        if (session == null) {
            EmptyStateCard(
                icon = Icons.Filled.People,
                title = stringResource(R.string.customers_empty_title),
                message = "Sign in to view customers participating in your loyalty programme.",
            )
            return@StampMateScreen
        }
        if (ownerState.loading && ownerState.customers.isEmpty()) {
            ShimmerCardSkeleton(count = 3)
        }
        if (ownerState.error != null) {
            StampMateCard { StampMateBody(text = ownerState.error) }
        }
        if (ownerState.message != null) {
            StatusBadge(text = ownerState.message, positive = true)
        }
        if (ownerState.business != null && ownerState.customers.isNotEmpty()) {
            val days = ownerState.business.inactiveReminderDays
            StampMateCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Inactive-customer reminders",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (onOpenHelp != null) {
                        TextButton(
                            onClick = onOpenHelp,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = "Rules",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Text(
                    text = "${ownerState.stats.inactiveCustomers} customer(s) inactive for $days+ days.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extraColors.muted,
                )
                StampMateButton(
                    label = if (ownerState.sendingReminders) "Sending reminders..." else "Send reminder to inactive customers",
                    enabled = !ownerState.sendingReminders,
                    onClick = { onSendInactiveReminders(days) },
                    testTag = "send_inactive_reminders_button",
                )
            }
        }
        if (ownerState.customers.isEmpty() && !ownerState.loading) {
            EmptyStateCard(
                icon = Icons.Filled.People,
                title = stringResource(R.string.customers_empty_title),
                message = "Customers who scan your shop QR code will appear here.",
            )
        } else {
            StampMateSectionLabel(text = "Members (${ownerState.customers.size})")
            ownerState.customers.forEach { customer ->
                val fraction = if (customer.activeThreshold > 0) {
                    (customer.activeStamps.toFloat() / customer.activeThreshold.toFloat()).coerceIn(0f, 1f)
                } else 0f
                StampMateCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonogramAvatar(name = customer.name, size = 44.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = customer.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (customer.email.isNotBlank()) {
                                Text(
                                    text = customer.email,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.extraColors.muted,
                                )
                            }
                        }
                        StatusBadge(
                            text = "${customer.activeStamps}/${customer.activeThreshold}",
                            positive = customer.unlockedRewards > 0,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(50)),
                        color = if (customer.unlockedRewards > 0) {
                            MaterialTheme.extraColors.success
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.extraColors.subtleSurface,
                        strokeCap = StrokeCap.Round,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Total stamps: ${customer.totalApprovedStamps} · Cycles: ${customer.completedCycles}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.extraColors.muted,
                        )
                        if (customer.unlockedRewards > 0) {
                            StatusPill(
                                text = "${customer.unlockedRewards} ready",
                                icon = Icons.Filled.CardGiftcard,
                                containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.14f),
                                contentColor = MaterialTheme.extraColors.success,
                            )
                        }
                    }
                }
            }
        }
    }
}
