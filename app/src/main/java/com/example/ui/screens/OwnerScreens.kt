package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.UserSession
import com.example.domain.formatShortTimestamp
import com.example.ui.OwnerUiState
import com.example.ui.components.ActivityBarChartCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RetentionBreakdownCard
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateField
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateTitle

@Composable
fun OwnerDashboardScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(session?.userId) {
        if (session != null) onRefresh()
    }

    val stats = ownerState.stats
    val hasLiveStats = session != null && ownerState.business != null
    val tiles = listOf(
        "Registered customers" to if (hasLiveStats) stats.registeredCustomers.toString() else "—",
        "Active customers" to if (hasLiveStats) stats.activeCustomers.toString() else "—",
        "Repeat customers" to if (hasLiveStats) stats.repeatCustomers.toString() else "—",
        "Inactive customers" to if (hasLiveStats) stats.inactiveCustomers.toString() else "—",
        "Approved stamps" to if (hasLiveStats) stats.approvedStamps.toString() else "—",
        "Pending requests" to if (hasLiveStats) stats.pendingRequests.toString() else "—",
        "Rewards unlocked" to if (hasLiveStats) stats.rewardsUnlocked.toString() else "—",
        "Rewards redeemed" to if (hasLiveStats) stats.rewardsRedeemed.toString() else "—",
    )

    StampMateScreen(modifier = modifier) {
        val intro = when {
            session == null -> "Preview mode: sign in to see your shop's real records. Nothing is estimated."
            ownerState.business == null -> "Register your business in the Profile tab to start tracking records."
            else -> "Live figures for ${ownerState.business.name} from your shop's actual records."
        }
        StampMateBody(text = intro, muted = true)

        if (ownerState.loading && session != null) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        if (ownerState.error != null) {
            StampMateCard { StampMateBody(text = ownerState.error) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            tiles.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { (label, value) ->
                        StampMateCard(modifier = Modifier.weight(1f)) {
                            Text(
                                text = value,
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics {
                                    contentDescription = if (value == "—") "$label: no data yet" else "$label: $value"
                                },
                            )
                            StampMateBody(text = label, muted = true)
                        }
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        if (hasLiveStats) {
            ActivityBarChartCard(series = stats.dailyActivity)
            RetentionBreakdownCard(
                registered = stats.registeredCustomers,
                active = stats.activeCustomers,
                repeat = stats.repeatCustomers,
                inactive = stats.inactiveCustomers,
                inactiveDays = stats.inactiveThresholdDays,
            )
        }

        if (session != null) {
            StampMateButton(
                label = "Refresh dashboard",
                secondary = true,
                onClick = onRefresh,
                testTag = "refresh_dashboard_button",
            )
        }
    }
}

@Composable
fun OwnerRequestsScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    onApprove: (String, Double?) -> Unit,
    onReject: (String, String?) -> Unit,
    onRedeem: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(session?.userId) {
        if (session != null) onRefresh()
    }

    StampMateScreen(modifier = modifier) {
        if (session == null) {
            EmptyStateCard(
                icon = Icons.Filled.Notifications,
                title = stringResource(R.string.requests_empty_title),
                message = "Sign in as a business owner to approve or reject customer stamp requests.",
            )
            return@StampMateScreen
        }
        if (ownerState.business == null) {
            StampMateCard {
                StampMateBody(text = stringResource(R.string.program_register_first))
            }
            return@StampMateScreen
        }
        if (ownerState.loading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        if (ownerState.error != null) {
            StampMateCard { StampMateBody(text = ownerState.error) }
        }
        if (ownerState.message != null) {
            StatusBadge(text = ownerState.message, positive = true)
        }

        StampMateTitle(text = "Pending stamp requests")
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
                StampMateCard {
                    StampMateBody(text = req.customerName)
                    if (req.customerEmail.isNotBlank()) {
                        StampMateBody(text = req.customerEmail, muted = true)
                    }
                    StampMateBody(
                        text = "Requested: ${formatShortTimestamp(req.createdAt)}",
                        muted = true,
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StampMateButton(
                            label = if (busy) "..." else "Approve (+1)",
                            enabled = !busy,
                            onClick = {
                                val spend = spendInput.toDoubleOrNull()
                                onApprove(req.id, if (req.ruleType == "spend") spend else null)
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

        if (ownerState.unlockedRewards.isNotEmpty()) {
            StampMateTitle(text = "Rewards ready to redeem")
            ownerState.unlockedRewards.forEach { reward ->
                val busy = ownerState.processingId == reward.id
                StampMateCard {
                    StatusBadge(text = "Unlocked", positive = true)
                    StampMateBody(text = "${reward.customerName} — ${reward.rewardTitle}")
                    StampMateButton(
                        label = if (busy) "Redeeming..." else "Confirm redemption",
                        enabled = !busy,
                        onClick = { onRedeem(reward.id) },
                        testTag = "redeem_reward_${reward.id}",
                    )
                }
            }
        }

        StampMateButton(
            label = "Refresh requests",
            secondary = true,
            onClick = onRefresh,
            testTag = "refresh_requests_button",
        )
    }
}

@Composable
fun OwnerCustomersScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    onSendInactiveReminders: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(session?.userId) {
        if (session != null) onRefresh()
    }

    StampMateScreen(modifier = modifier) {
        if (session == null) {
            EmptyStateCard(
                icon = Icons.Filled.People,
                title = stringResource(R.string.customers_empty_title),
                message = "Sign in to view customers participating in your loyalty programme.",
            )
            return@StampMateScreen
        }
        if (ownerState.loading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        if (ownerState.error != null) {
            StampMateCard { StampMateBody(text = ownerState.error) }
        }
        if (ownerState.message != null) {
            StatusBadge(text = ownerState.message, positive = true)
        }
        if (ownerState.business != null && ownerState.customers.isNotEmpty()) {
            val days = ownerState.business.inactiveReminderDays
            StampMateCard {
                StampMateTitle(text = "Inactive-customer reminders")
                StampMateBody(
                    text = "${ownerState.stats.inactiveCustomers} customer(s) inactive for $days+ days. Customers who opted out or were reminded within 7 days are automatically skipped.",
                    muted = true,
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
            ownerState.customers.forEach { customer ->
                StampMateCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        StatusBadge(
                            text = "${customer.activeStamps}/${customer.activeThreshold} stamps",
                            positive = customer.unlockedRewards > 0,
                        )
                    }
                    if (customer.email.isNotBlank()) {
                        StampMateBody(text = customer.email, muted = true)
                    }
                    StampMateBody(
                        text = "Total approved: ${customer.totalApprovedStamps} · Completed cycles: ${customer.completedCycles}",
                        muted = true,
                    )
                    if (customer.unlockedRewards > 0) {
                        StatusBadge(
                            text = "${customer.unlockedRewards} reward(s) waiting to redeem",
                            positive = true,
                        )
                    }
                }
            }
        }
        StampMateButton(
            label = "Refresh customers",
            secondary = true,
            onClick = onRefresh,
            testTag = "refresh_customers_button",
        )
    }
}
