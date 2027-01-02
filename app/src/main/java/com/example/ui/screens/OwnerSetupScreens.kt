package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BUSINESS_CATEGORIES
import com.example.data.UserSession
import com.example.domain.COOLDOWN_OPTIONS
import com.example.domain.MAX_THRESHOLD
import com.example.domain.MIN_THRESHOLD
import com.example.domain.buildShopQrUri
import com.example.domain.formatCooldownLabel
import com.example.domain.isValidThreshold
import com.example.ui.OwnerUiState
import com.example.ui.components.AppearanceCard
import com.example.ui.components.GmailInviteCard
import com.example.ui.components.OwnerOffersManagerSection
import com.example.ui.components.QrCodeImage
import com.example.ui.components.StampCard
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateField
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateTitle
import com.example.ui.components.StaffManagementSection
import com.example.ui.hasCoarseLocationPermission
import com.example.ui.readApproximateLocation

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerProgramScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    onSaveProgram: (String, Int, String, Double?) -> Unit,
    onUpdateCooldown: (Int) -> Unit = {},
    onUpdateReferralBonusEnabled: (Boolean) -> Unit = {},
    onCreateOffer: (String, String, String?, String?, String?) -> Unit = { _, _, _, _, _ -> },
    onToggleOffer: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteOffer: (String) -> Unit = {},
    onOpenHelp: (() -> Unit)? = null,
    onClearMessages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var ruleType by rememberSaveable { mutableStateOf("stamps") }
    var thresholdText by rememberSaveable { mutableStateOf("4") }
    var minSpendText by rememberSaveable { mutableStateOf("100") }
    var reward by rememberSaveable { mutableStateOf("1 free tea") }

    val count = if (thresholdText.all { it.isDigit() } && thresholdText.isNotEmpty()) {
        thresholdText.toIntOrNull()
    } else null
    val thresholdValid = count != null && isValidThreshold(count)
    val spendAmount = minSpendText.toDoubleOrNull()
    val spendValid = ruleType != "spend" || (spendAmount != null && spendAmount > 0.0)
    val rewardValid = reward.trim().isNotEmpty()
    val business = ownerState.business

    StampMateScreen(modifier = modifier) {
        StampMateTitle(text = stringResource(R.string.program_title))

        when {
            ownerState.loading && business == null -> StampMateBody(text = stringResource(R.string.program_loading), muted = true)
            session == null -> StampMateBody(text = stringResource(R.string.program_preview_note), muted = true)
            business == null -> StampMateCard { StampMateBody(text = stringResource(R.string.program_register_first)) }
            else -> StampMateBody(text = "Creating an offer for ${business.name}.", muted = true)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilterChip(
                selected = ruleType == "stamps",
                onClick = { ruleType = "stamps"; onClearMessages() },
                label = { Text("Per purchase") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = ruleType == "spend",
                onClick = { ruleType = "spend"; onClearMessages() },
                label = { Text("Spend-based (₹)") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }

        if (ruleType == "spend") {
            StampMateField(
                label = "Minimum spend per stamp (₹)",
                value = minSpendText,
                onValueChange = { minSpendText = it; onClearMessages() },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                error = if (spendValid) null else "Enter an amount greater than 0.",
                testTag = "program_min_spend_input",
            )
        }

        StampMateField(
            label = if (ruleType == "spend") "Stamps needed for reward" else stringResource(R.string.program_threshold_label),
            value = thresholdText,
            onValueChange = { thresholdText = it; onClearMessages() },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            error = if (thresholdValid) null else "Enter a whole number from $MIN_THRESHOLD to $MAX_THRESHOLD.",
            testTag = "program_threshold_input",
        )

        StampMateField(
            label = stringResource(R.string.program_reward_label),
            value = reward,
            onValueChange = { reward = it; onClearMessages() },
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
                label = stringResource(if (ownerState.saving) R.string.program_saving else R.string.program_save),
                enabled = !ownerState.saving && thresholdValid && rewardValid && spendValid,
                loading = ownerState.saving,
                onClick = {
                    if (count != null && thresholdValid && rewardValid && spendValid) {
                        onSaveProgram(ruleType, count, reward, if (ruleType == "spend") spendAmount else null)
                    }
                },
                testTag = "program_save_button",
            )
        }

        if (ownerState.error != null) StampMateCard { StampMateBody(text = ownerState.error) }
        if (ownerState.message != null) StatusBadge(text = ownerState.message, positive = true)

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

        if (session != null && business != null) {
            var selectedCooldown by rememberSaveable(business.id, business.requestCooldownMinutes) {
                mutableIntStateOf(business.requestCooldownMinutes)
            }
            StampMateTitle(text = "Request cooldown")
            StampMateCard {
                StampMateBody(
                    text = "Minimum wait between approved requests from the same customer.",
                    muted = true,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    COOLDOWN_OPTIONS.forEach { (minutes, label) ->
                        FilterChip(
                            selected = selectedCooldown == minutes,
                            onClick = { selectedCooldown = minutes; onClearMessages() },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cooldown_option_$minutes"),
                        )
                    }
                }
                StampMateBody(
                    text = "Current setting: ${formatCooldownLabel(business.requestCooldownMinutes)}",
                    muted = true,
                )
                StampMateButton(
                    label = if (ownerState.saving) stringResource(R.string.program_saving) else "Save cooldown",
                    enabled = !ownerState.saving && selectedCooldown != business.requestCooldownMinutes,
                    loading = ownerState.saving,
                    onClick = { onUpdateCooldown(selectedCooldown) },
                    testTag = "save_cooldown_button",
                )
            }

            StampMateTitle(text = "Referral Bonus")
            StampMateCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Referral Bonus (+1 to referrer, max 4/month)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        StampMateBody(
                            text = "Awards +1 to the referrer after a friend's first approved stamp (max 4/month).",
                            muted = true,
                        )
                    }
                    Switch(
                        checked = business.referralBonusEnabled,
                        enabled = !ownerState.saving,
                        onCheckedChange = { enabled ->
                            onClearMessages()
                            onUpdateReferralBonusEnabled(enabled)
                        },
                        modifier = Modifier.testTag("owner_referral_bonus_toggle"),
                    )
                }
            }

            OwnerOffersManagerSection(
                offers = ownerState.shopOffers,
                saving = ownerState.savingOffer,
                onCreateOffer = onCreateOffer,
                onToggleOffer = onToggleOffer,
                onDeleteOffer = onDeleteOffer,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerProfileScreen(
    session: UserSession?,
    ownerState: OwnerUiState,
    onRefresh: () -> Unit,
    onRegisterBusiness: (String, String, String, String, String, String) -> Unit,
    onUpdateBusiness: (String, String, String, String, String, String) -> Unit,
    onUpdateBusinessSettings: (Int, Double?, Double?) -> Unit,
    onAddCashier: (String, String?) -> Unit = { _, _ -> },
    onToggleCashier: (String, Boolean) -> Unit = { _, _ -> },
    onRemoveCashier: (String) -> Unit = {},
    onLeavePreview: () -> Unit,
    onSignOut: () -> Unit,
    onOpenHelp: (() -> Unit)? = null,
    darkTheme: Boolean = true,
    onToggleTheme: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val business = ownerState.business
    var editing by rememberSaveable { mutableStateOf(false) }

    var name by rememberSaveable(business?.id) { mutableStateOf(business?.name.orEmpty()) }
    var description by rememberSaveable(business?.id) { mutableStateOf(business?.description.orEmpty()) }
    var address by rememberSaveable(business?.id) { mutableStateOf(business?.address.orEmpty()) }
    var category by rememberSaveable(business?.id) { mutableStateOf(business?.category ?: "Tea stall") }
    var phone by rememberSaveable(business?.id) { mutableStateOf(business?.phone.orEmpty()) }
    var operatingHours by rememberSaveable(business?.id) { mutableStateOf(business?.operatingHours.orEmpty()) }
    var inactiveDaysText by rememberSaveable(business?.id, business?.inactiveReminderDays) {
        mutableStateOf((business?.inactiveReminderDays ?: 15).toString())
    }
    var locationStatus by rememberSaveable { mutableStateOf<String?>(null) }

    val shopLocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val coords = readApproximateLocation(context)
            val days = inactiveDaysText.toIntOrNull()?.coerceIn(1, 180) ?: 15
            if (coords != null) {
                onUpdateBusinessSettings(days, coords.latitude, coords.longitude)
                locationStatus = null
            } else {
                locationStatus = "Turn on device location to detect your shop coordinates."
            }
        } else {
            locationStatus = "Location permission denied. Your shop can still be found by search."
        }
    }

    LaunchedEffect(ownerState.message) {
        if (ownerState.message == "Business registered!" || ownerState.message == "Business profile updated!") {
            editing = false
        }
    }

    if (ownerState.loading && session != null && business == null) {
        StampMateScreen(modifier = modifier) {
            StampMateCard { StampMateBody(text = stringResource(R.string.owner_profile_loading)) }
        }
        return
    }

    if (session == null) {
        StampMateScreen(modifier = modifier) {
            StampMateCard { StampMateBody(text = stringResource(R.string.owner_preview_note)) }
            AppearanceCard(
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme,
            )
            if (onOpenHelp != null) {
                HelpEntryCard(
                    subtitle = "QR scanning, offers, cooldowns & staff rules",
                    onClick = onOpenHelp,
                    testTag = "owner_profile_help_button_preview",
                )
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

    StampMateScreen(modifier = modifier) {
        StampMateTitle(text = stringResource(R.string.owner_profile_title))
        StampMateCard {
            StampMateBody(text = stringResource(R.string.signed_in_as), muted = true)
            StampMateBody(text = session.email)
        }

        if (business != null && !editing) {
            StampMateCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StampMateTitle(text = business.name, modifier = Modifier.weight(1f))
                    StatusBadge(text = business.category, positive = false)
                }
                if (!business.description.isNullOrBlank()) StampMateBody(text = business.description)
                if (!business.address.isNullOrBlank()) StampMateBody(text = "Address: ${business.address}", muted = true)
                if (!business.operatingHours.isNullOrBlank()) StampMateBody(text = "Hours: ${business.operatingHours}", muted = true)
                if (!business.phone.isNullOrBlank()) StampMateBody(text = "Contact: ${business.phone}", muted = true)
                StampMateButton(
                    label = "Edit business details",
                    secondary = true,
                    onClick = { editing = true },
                    testTag = "edit_business_button",
                )
            }

            // Real scannable Shop QR Code generator
            val qrPayload = buildShopQrUri(business.id)
            StampMateCard {
                StampMateTitle(text = "Shop QR Code")
                StampMateBody(
                    text = "Display at the counter so customers can request stamps.",
                    muted = true,
                )
                QrCodeImage(
                    content = qrPayload,
                    contentDescription = "QR code for ${business.name}",
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                StampMateBody(text = qrPayload, muted = true, center = true)
            }

            // Phase 5: Inactive reminder settings & optional shop location for nearby discovery
            val parsedDays = if (inactiveDaysText.all { it.isDigit() } && inactiveDaysText.isNotEmpty()) {
                inactiveDaysText.toIntOrNull()
            } else null
            val daysValid = parsedDays != null && parsedDays in 1..180
            val hasCoords = business.latitude != null && business.longitude != null

            StampMateCard {
                StampMateTitle(text = "Location & reminder settings")
                StampMateBody(
                    text = if (hasCoords) {
                        "Shop location saved (${"%.3f".format(business.latitude)}, ${"%.3f".format(business.longitude)}) so nearby customers can find you."
                    } else {
                        "Save your approximate shop location so nearby customers can sort by distance."
                    },
                    muted = true,
                )
                StampMateButton(
                    label = if (hasCoords) "Update shop location" else "Use current shop location",
                    secondary = true,
                    enabled = !ownerState.saving,
                    onClick = {
                        if (hasCoarseLocationPermission(context)) {
                            val coords = readApproximateLocation(context)
                            if (coords != null) {
                                onUpdateBusinessSettings(parsedDays?.coerceIn(1, 180) ?: 15, coords.latitude, coords.longitude)
                                locationStatus = null
                            } else {
                                locationStatus = "Turn on device location to detect your shop coordinates."
                            }
                        } else {
                            shopLocLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                    },
                    testTag = "owner_save_location_button",
                )
                if (locationStatus != null) {
                    StampMateBody(text = locationStatus!!, muted = true)
                }
                StampMateField(
                    label = "Mark customer inactive after (days, 1–180)",
                    value = inactiveDaysText,
                    onValueChange = { inactiveDaysText = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    error = if (daysValid) null else "Enter a number from 1 to 180.",
                    testTag = "owner_inactive_days_input",
                )
                StampMateButton(
                    label = if (ownerState.saving) stringResource(R.string.program_saving) else "Save reminder threshold",
                    enabled = !ownerState.saving && daysValid,
                    loading = ownerState.saving,
                    onClick = {
                        if (parsedDays != null && daysValid) {
                            onUpdateBusinessSettings(parsedDays, null, null)
                        }
                    },
                    testTag = "owner_save_reminder_days_button",
                )
            }

            if (!ownerState.isCashierMode) {
                StaffManagementSection(
                    staffMembers = ownerState.staffMembers,
                    saving = ownerState.savingStaff,
                    onAddCashier = onAddCashier,
                    onToggleCashier = onToggleCashier,
                    onRemoveCashier = onRemoveCashier,
                    onOpenHelp = onOpenHelp,
                )
            }
        } else {
            StampMateTitle(
                text = if (business == null) stringResource(R.string.register_business_title) else "Edit business details"
            )
            StampMateField(
                label = stringResource(R.string.business_name_label),
                value = name,
                onValueChange = { name = it },
                maxLength = 80,
                testTag = "business_name_input",
            )
            StampMateBody(text = "Business category")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BUSINESS_CATEGORIES.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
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
            StampMateField(
                label = "Contact phone (optional)",
                value = phone,
                onValueChange = { phone = it },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                testTag = "business_phone_input",
            )
            StampMateField(
                label = "Operating hours (e.g., 7 AM – 9 PM)",
                value = operatingHours,
                onValueChange = { operatingHours = it },
                testTag = "business_hours_input",
            )
            StampMateButton(
                label = when {
                    ownerState.saving -> stringResource(R.string.program_saving)
                    business == null -> stringResource(R.string.register_business_button)
                    else -> "Save changes"
                },
                enabled = !ownerState.saving,
                loading = ownerState.saving,
                onClick = {
                    if (business == null) {
                        onRegisterBusiness(name, description, address, category, phone, operatingHours)
                    } else {
                        onUpdateBusiness(name, description, address, category, phone, operatingHours)
                    }
                },
                testTag = "register_business_button",
            )
            if (business != null) {
                StampMateButton(
                    label = "Cancel",
                    secondary = true,
                    onClick = { editing = false },
                )
            }
        }

        if (ownerState.error != null) StampMateCard { StampMateBody(text = ownerState.error) }
        if (ownerState.message != null) StatusBadge(text = ownerState.message, positive = true)

        AppearanceCard(
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
        )

        if (onOpenHelp != null) {
            HelpEntryCard(
                subtitle = "QR scanning, offers, cooldowns & staff rules",
                onClick = onOpenHelp,
                testTag = "owner_profile_help_button",
            )
        }

        GmailInviteCard(
            shopName = business?.name?.takeIf { it.isNotBlank() },
        )

        StampMateButton(
            label = stringResource(R.string.sign_out),
            secondary = true,
            onClick = onSignOut,
            testTag = "owner_sign_out_button",
        )
    }
}
