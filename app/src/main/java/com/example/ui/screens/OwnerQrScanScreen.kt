package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.formatCooldownWait
import com.example.domain.isLegacyStaticCustomerQr
import com.example.domain.isOneStampAway
import com.example.domain.parseRotatingCustomerQr
import com.example.ui.QrScanUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.OneStampAwayBanner
import com.example.ui.components.ScanFeedback
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateField
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StatusPill
import com.example.ui.theme.extraColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerQrScanScreen(
    shopName: String,
    scanState: QrScanUiState,
    onCustomerScanned: (String) -> Unit,
    onConfirmGrant: (customerId: String, stampCount: Int, confirmedSpend: Double?, overrideCooldown: Boolean) -> Unit,
    onResetScan: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    BackHandler(onBack = onBack)

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var canAskAgain by remember { mutableStateOf(true) }
    var invalidQr by remember { mutableStateOf(false) }
    var invalidQrMessage by remember { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var scannerSession by remember { mutableIntStateOf(0) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        permissionRequested = true
        if (!granted) {
            val activity = context.findActivity()
            canAskAgain = if (activity != null) {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            } else {
                false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Scan customer QR",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (shopName.isNotBlank()) {
                                Text(
                                    text = shopName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.extraColors.muted,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("owner_qr_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                HorizontalDivider(color = MaterialTheme.extraColors.border)
            }
        },
    ) { innerPadding ->
        if (!hasPermission) {
            StampMateScreen(modifier = Modifier.padding(innerPadding)) {
                EmptyStateCard(
                    icon = Icons.Filled.PhotoCamera,
                    title = "Camera access needed",
                    message = "Allow camera access to scan a customer's StampMate QR code and award verified stamps instantly. No photos are saved.",
                )
                if (!permissionRequested || canAskAgain) {
                    StampMateButton(
                        label = stringResource(R.string.scan_allow_camera),
                        onClick = { launcher.launch(Manifest.permission.CAMERA) },
                        testTag = "owner_qr_allow_camera_button",
                    )
                } else {
                    StampMateButton(
                        label = stringResource(R.string.scan_open_settings),
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            context.startActivity(intent)
                        },
                        testTag = "owner_qr_open_settings_button",
                    )
                }
            }
            return@Scaffold
        }

        val preview = scanState.preview
        val result = scanState.lastResult

        LaunchedEffect(result) {
            if (result != null) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (result.rewardUnlocked) {
                    ScanFeedback.playRewardChime()
                } else {
                    ScanFeedback.playSuccessChime()
                }
            }
        }

        LaunchedEffect(scanState.error, invalidQr) {
            if (scanState.error != null || invalidQr) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ScanFeedback.playErrorTone()
            }
        }

        StampMateScreen(modifier = Modifier.padding(innerPadding)) {
            when {
                result != null -> {
                    var popStarted by remember(result) { mutableStateOf(false) }
                    LaunchedEffect(result) { popStarted = true }
                    val checkScale by animateFloatAsState(
                        targetValue = if (popStarted) 1f else 0.55f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "scan_success_check_pop",
                    )

                    StampMateCard(
                        containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.08f),
                        borderColor = MaterialTheme.extraColors.success.copy(alpha = 0.55f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .scale(checkScale)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.extraColors.success.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (result.rewardUnlocked) Icons.Filled.CardGiftcard else Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.extraColors.success,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = if (result.rewardUnlocked) {
                                        "Reward unlocked!"
                                    } else {
                                        "+${result.stampsGranted} stamp${if (result.stampsGranted == 1) "" else "s"} granted!"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.extraColors.success,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    StatusPill(
                                        text = "${result.stampCount}/${result.threshold} stamps",
                                        containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.18f),
                                        contentColor = MaterialTheme.extraColors.success,
                                    )
                                    StatusPill(
                                        text = "Streak ${result.currentStreak} \uD83D\uDD25",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        if (result.oneStampAway && result.rewardTitle.isNotBlank()) {
                            OneStampAwayBanner(rewardTitle = result.rewardTitle)
                        }
                        if (result.referralStatus == "rewarded" || result.referralBonusAwarded) {
                            StampMateCard(
                                containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.14f),
                                borderColor = MaterialTheme.extraColors.success.copy(alpha = 0.45f),
                            ) {
                                StampMateBody(
                                    text = "Referral Bonus awarded! The referrer earned +1 bonus stamp.",
                                )
                            }
                        } else if (result.referralStatus == "capped") {
                            StampMateCard(
                                containerColor = MaterialTheme.extraColors.subtleSurface,
                                borderColor = MaterialTheme.extraColors.border,
                            ) {
                                StampMateBody(
                                    text = "Referral recorded as capped — the referrer already reached the 4/month bonus limit.",
                                    muted = true,
                                )
                            }
                        }
                        if (result.rewardUnlocked && result.rewardTitle.isNotBlank()) {
                            StampMateBody(
                                text = "Customer unlocked: ${result.rewardTitle}. The owner can confirm redemption in the Requests tab.",
                                muted = true,
                            )
                        }
                        StampMateButton(
                            label = "Scan next customer",
                            leadingIcon = Icons.Filled.QrCodeScanner,
                            onClick = {
                                invalidQr = false
                                cameraError = null
                                onResetScan()
                                scannerSession += 1
                            },
                            testTag = "owner_qr_scan_next_button",
                        )
                        StampMateButton(
                            label = "Back to shop",
                            secondary = true,
                            onClick = onBack,
                            testTag = "owner_qr_done_button",
                        )
                    }
                }

                preview != null -> {
                    var selectedStamps by rememberSaveable(preview.customerId) { mutableIntStateOf(1) }
                    var spendInput by rememberSaveable(preview.customerId) { mutableStateOf("") }
                    var overrideCooldown by rememberSaveable(preview.customerId) { mutableStateOf(false) }

                    val fraction = (preview.stampCount.toFloat() / preview.threshold.coerceAtLeast(1).toFloat())
                        .coerceIn(0f, 1f)
                    val currentlyOneAway = isOneStampAway(
                        preview.stampCount,
                        preview.threshold,
                        preview.rewardUnlocked,
                    )
                    val spendValid = preview.ruleType != "spend" ||
                        preview.minSpendAmount == null ||
                        (spendInput.toDoubleOrNull()?.let { it >= preview.minSpendAmount } == true)
                    val blockedByCooldown = preview.inCooldown && !(preview.callerIsOwner && overrideCooldown)
                    val canGrant = !scanState.granting &&
                        preview.hasActiveProgram &&
                        !preview.rewardUnlocked &&
                        !blockedByCooldown &&
                        spendValid

                    StampMateCard(
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MonogramAvatar(name = preview.customerName, size = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preview.customerName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (preview.maskedEmail.isNotBlank()) {
                                    Text(
                                        text = preview.maskedEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.extraColors.muted,
                                    )
                                }
                            }
                            StatusPill(
                                text = "${preview.stampCount}/${preview.threshold}",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary,
                            )
                        }

                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = if (preview.rewardUnlocked) MaterialTheme.extraColors.success else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.extraColors.subtleSurface,
                            strokeCap = StrokeCap.Round,
                        )

                        if (preview.rewardTitle.isNotBlank()) {
                            StampMateBody(
                                text = "Reward: ${preview.rewardTitle}",
                                muted = true,
                            )
                        }

                        if (currentlyOneAway && preview.rewardTitle.isNotBlank()) {
                            OneStampAwayBanner(rewardTitle = preview.rewardTitle)
                        }

                        if (!preview.hasActiveProgram) {
                            StampMateBody(
                                text = "Set up an active loyalty offer in the Loyalty tab before granting stamps.",
                            )
                        } else if (preview.rewardUnlocked) {
                            StampMateCard(
                                containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.1f),
                                borderColor = MaterialTheme.extraColors.success.copy(alpha = 0.45f),
                            ) {
                                StampMateBody(
                                    text = "This customer's reward is already unlocked! Redeem it first in the Requests tab before starting a new cycle.",
                                )
                            }
                        } else {
                            if (preview.inCooldown) {
                                val waitLabel = formatCooldownWait(preview.cooldownRemainingSeconds)
                                StampMateCard(
                                    containerColor = MaterialTheme.extraColors.warning.copy(alpha = 0.12f),
                                    borderColor = MaterialTheme.extraColors.warning.copy(alpha = 0.5f),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.extraColors.warning,
                                        )
                                        Text(
                                            text = "Cooldown active ($waitLabel)",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.extraColors.warning,
                                        )
                                    }
                                    StampMateBody(
                                        text = if (preview.callerIsOwner) {
                                            "This customer recently received a stamp. Cashiers cannot override cooldowns, or you can override below for a separate verified purchase."
                                        } else {
                                            "This customer recently received a stamp. Please wait until the cooldown ends."
                                        },
                                        muted = true,
                                    )
                                    if (preview.callerIsOwner) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Checkbox(
                                                checked = overrideCooldown,
                                                onCheckedChange = { overrideCooldown = it },
                                                modifier = Modifier.testTag("qr_override_cooldown_checkbox"),
                                            )
                                            Text(
                                                text = "Override cooldown (owner only, audited)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }

                            if (preview.ruleType == "spend") {
                                StampMateField(
                                    label = if (preview.minSpendAmount != null) {
                                        "Confirm purchase amount (min ₹${preview.minSpendAmount})"
                                    } else {
                                        "Confirm purchase amount (₹)"
                                    },
                                    value = spendInput,
                                    onValueChange = { spendInput = it },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    error = if (spendInput.isEmpty() || spendValid) null else "Enter at least ₹${preview.minSpendAmount}.",
                                    testTag = "qr_spend_input",
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Stamps to grant:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.extraColors.muted,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    listOf(1, 2, 3).forEach { countOption ->
                                        FilterChip(
                                            selected = selectedStamps == countOption,
                                            onClick = { selectedStamps = countOption },
                                            enabled = !scanState.granting,
                                            label = { Text("+$countOption") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("qr_batch_chip_$countOption"),
                                        )
                                    }
                                }
                            }
                        }

                        if (scanState.error != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = scanState.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }

                        StampMateButton(
                            label = when {
                                scanState.granting -> "Granting..."
                                blockedByCooldown -> "Cooldown active (${formatCooldownWait(preview.cooldownRemainingSeconds)})"
                                else -> "Grant +$selectedStamps Stamp${if (selectedStamps == 1) "" else "s"}"
                            },
                            enabled = canGrant,
                            loading = scanState.granting,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val tokenToRedeem = preview.qrToken ?: return@StampMateButton
                                onConfirmGrant(
                                    tokenToRedeem,
                                    selectedStamps,
                                    if (preview.ruleType == "spend") spendInput.toDoubleOrNull() else null,
                                    preview.callerIsOwner && overrideCooldown,
                                )
                            },
                            testTag = "qr_grant_stamp_button",
                        )

                        StampMateButton(
                            label = "Cancel & scan another",
                            secondary = true,
                            enabled = !scanState.granting,
                            onClick = {
                                invalidQr = false
                                cameraError = null
                                onResetScan()
                                scannerSession += 1
                            },
                            testTag = "qr_cancel_scan_button",
                        )
                    }
                }

                scanState.lookingUp -> {
                    StampMateCard {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                        StampMateBody(text = "Looking up customer card...", center = true, muted = true)
                    }
                }

                invalidQr -> {
                    StampMateCard {
                        StampMateBody(
                            text = invalidQrMessage
                                ?: "That isn't a live StampMate QR code. Ask the customer to tap \"Show QR for Stamp\" in their app.",
                        )
                        StampMateButton(
                            label = stringResource(R.string.scan_again),
                            onClick = {
                                invalidQr = false
                                invalidQrMessage = null
                                onResetScan()
                                scannerSession += 1
                            },
                            testTag = "owner_qr_retry_button",
                        )
                    }
                }

                scanState.error != null -> {
                    StampMateCard(
                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = scanState.error,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        StampMateButton(
                            label = stringResource(R.string.scan_again),
                            onClick = {
                                invalidQr = false
                                invalidQrMessage = null
                                onResetScan()
                                scannerSession += 1
                            },
                            testTag = "owner_qr_error_retry_button",
                        )
                    }
                }

                cameraError != null -> {
                    StampMateCard {
                        StampMateBody(text = "The camera could not start: $cameraError")
                    }
                }

                else -> {
                    StampMateBody(
                        text = "Point at the customer's live StampMate QR code to verify their card and award stamps instantly.",
                        muted = true,
                        center = true,
                    )
                    androidx.compose.runtime.key(scannerSession) {
                        QrCameraPreview(
                            onQrScanned = { raw ->
                                val rotatingToken = parseRotatingCustomerQr(raw)
                                when {
                                    rotatingToken != null -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCustomerScanned(rotatingToken)
                                    }
                                    isLegacyStaticCustomerQr(raw) -> {
                                        invalidQrMessage = "Old static QR — ask customer to update and tap \"Show QR for Stamp\" for a live rotating code."
                                        invalidQr = true
                                    }
                                    else -> {
                                        invalidQrMessage = "That isn't a live StampMate QR code. Ask the customer to tap \"Show QR for Stamp\" in their app."
                                        invalidQr = true
                                    }
                                }
                            },
                            onError = { msg -> cameraError = msg },
                        )
                    }
                }
            }
        }
    }
}
