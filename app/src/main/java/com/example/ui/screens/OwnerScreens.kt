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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.UserSession
import com.example.domain.MAX_THRESHOLD
import com.example.domain.MIN_THRESHOLD
import com.example.domain.isValidThreshold
import com.example.ui.OwnerUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StampCard
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateField
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateTitle

private val DASHBOARD_STATS = listOf(
    "Registered customers",
    "Active customers",
    "Repeat customers",
    "Inactive customers",
    "Approved stamps",
    "Pending requests",
    "Rewards unlocked",
    "Rewards redeemed",
)

@Composable
fun OwnerDashboardScreen(modifier: Modifier = Modifier) {
    StampMateScreen(modifier = modifier) {
        StampMateBody(text = stringResource(R.string.dashboard_intro), muted = true)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DASHBOARD_STATS.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { label ->
                        StampMateCard(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "—",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics {
                                    contentDescription = "$label: no data yet"
                                },
                            )
                            StampMateBody(text = label, muted = true)
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun OwnerRequestsScreen(modifier: Modifier = Modifier) {
    StampMateScreen(modifier = modifier) {
        EmptyStateCard(
            icon = Icons.Filled.Notifications,
            title = stringResource(R.string.requests_empty_title),
            message = stringResource(R.string.requests_empty_message),
        )
    }
}

@Composable
fun OwnerCustomersScreen(modifier: Modifier = Modifier) {
    StampMateScreen(modifier = modifier) {
        EmptyStateCard(
            icon = Icons.Filled.People,
            title = stringResource(R.string.customers_empty_title),
            message = stringResource(R.string.customers_empty_message),
        )
    }
}

@Composable
fun OwnerProgramScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    onSaveProgram: (Int, String) -> Unit,
    onClearMessages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var thresholdText by rememberSaveable { mutableStateOf("4") }
    var reward by rememberSaveable { mutableStateOf("1 free tea") }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    val count = if (thresholdText.all { it.isDigit() } && thresholdText.isNotEmpty()) {
        thresholdText.toIntOrNull()
    } else {
        null
    }
    val thresholdValid = count != null && isValidThreshold(count)
    val rewardValid = reward.trim().isNotEmpty()
    val business = ownerState.business

    StampMateScreen(modifier = modifier) {
        StampMateTitle(text = stringResource(R.string.program_title))

        when {
            ownerState.loading -> StampMateBody(
                text = stringResource(R.string.program_loading),
                muted = true,
            )
            session == null -> StampMateBody(
                text = stringResource(R.string.program_preview_note),
                muted = true,
            )
            business == null -> StampMateCard {
                StampMateBody(text = stringResource(R.string.program_register_first))
            }
            else -> StampMateBody(
                text = "Creating an offer for ${business.name}.",
                muted = true,
            )
        }

        StampMateField(
            label = stringResource(R.string.program_threshold_label),
            value = thresholdText,
            onValueChange = {
                thresholdText = it
                onClearMessages()
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            error = if (thresholdValid) {
                null
            } else {
                "Enter a whole number from $MIN_THRESHOLD to $MAX_THRESHOLD."
            },
            testTag = "program_threshold_input",
        )

        StampMateField(
            label = stringResource(R.string.program_reward_label),
            value = reward,
            onValueChange = {
                reward = it
                onClearMessages()
            },
            maxLength = 60,
            error = if (rewardValid) null else stringResource(R.string.program_reward_error),
            testTag = "program_reward_input",
        )

        if (thresholdValid && rewardValid && count != null) {
            StampCard(
                shopName = business?.name ?: stringResource(R.string.program_preview_shop),
                rewardName = reward.trim(),
                stamps = 0,
                threshold = count,
            )
        }

        if (session != null && business != null) {
            StampMateButton(
                label = stringResource(
                    if (ownerState.saving) R.string.program_saving else R.string.program_save
                ),
                enabled = !ownerState.saving && thresholdValid && rewardValid,
                onClick = {
                    if (count != null && thresholdValid && rewardValid) {
                        onSaveProgram(count, reward)
                    }
                },
                testTag = "program_save_button",
            )
        }

        if (ownerState.error != null) {
            StampMateCard { StampMateBody(text = ownerState.error) }
        }
        if (ownerState.message != null) {
            StampMateCard { StampMateBody(text = ownerState.message) }
        }

        if (ownerState.programs.isNotEmpty()) {
            StampMateTitle(text = stringResource(R.string.program_saved_offers))
            ownerState.programs.forEach { program ->
                StampMateCard {
                    StampMateBody(text = "v${program.version}: ${program.title}")
                    StampMateBody(
                        text = "${program.threshold} ${program.ruleType} → ${program.rewardTitle}",
                        muted = true,
                    )
                }
            }
        }
    }
}

@Composable
fun OwnerProfileScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    onRegisterBusiness: (String, String, String) -> Unit,
    onLeavePreview: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    if (ownerState.loading && session != null) {
        StampMateScreen(modifier = modifier) {
            StampMateCard {
                StampMateBody(text = stringResource(R.string.owner_profile_loading))
            }
        }
        return
    }

    if (session == null) {
        StampMateScreen(modifier = modifier) {
            StampMateCard {
                StampMateBody(text = stringResource(R.string.owner_preview_note))
            }
            StampMateButton(
                label = stringResource(R.string.leave_preview),
                secondary = true,
                onClick = onLeavePreview,
                testTag = "owner_leave_preview_button",
            )
        }
        return
    }

    val business = ownerState.business

    StampMateScreen(modifier = modifier) {
        StampMateTitle(text = stringResource(R.string.owner_profile_title))
        StampMateCard {
            StampMateBody(text = stringResource(R.string.signed_in_as), muted = true)
            StampMateBody(text = session.email)
        }

        if (business != null) {
            StampMateCard {
                StampMateTitle(text = business.name)
                if (!business.description.isNullOrBlank()) {
                    StampMateBody(text = business.description)
                }
                if (!business.address.isNullOrBlank()) {
                    StampMateBody(text = business.address, muted = true)
                }
            }
        } else {
            StampMateTitle(text = stringResource(R.string.register_business_title))
            StampMateField(
                label = stringResource(R.string.business_name_label),
                value = name,
                onValueChange = { name = it },
                testTag = "business_name_input",
            )
            StampMateField(
                label = stringResource(R.string.business_desc_label),
                value = description,
                onValueChange = { description = it },
                testTag = "business_desc_input",
            )
            StampMateField(
                label = stringResource(R.string.business_address_label),
                value = address,
                onValueChange = { address = it },
                testTag = "business_address_input",
            )
            StampMateButton(
                label = stringResource(
                    if (ownerState.saving) R.string.program_saving else R.string.register_business_button
                ),
                enabled = !ownerState.saving,
                onClick = {
                    onRegisterBusiness(name, description, address)
                    if (name.trim().isNotEmpty()) {
                        name = ""
                        description = ""
                        address = ""
                    }
                },
                testTag = "register_business_button",
            )
        }

        if (ownerState.error != null) {
            StampMateCard { StampMateBody(text = ownerState.error) }
        }
        if (ownerState.message != null) {
            StampMateCard { StampMateBody(text = ownerState.message) }
        }

        StampMateButton(
            label = stringResource(R.string.sign_out),
            secondary = true,
            onClick = onSignOut,
            testTag = "owner_sign_out_button",
        )
    }
}
