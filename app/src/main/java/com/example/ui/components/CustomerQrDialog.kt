package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.QR_TOKEN_TTL_SECONDS
import com.example.domain.buildCustomerQrUri
import com.example.domain.formatQrCountdownText
import com.example.domain.oneStampAwayMessage
import com.example.domain.shouldRefreshQrToken
import com.example.ui.CustomerQrUiState
import com.example.ui.theme.extraColors
import kotlinx.coroutines.delay

/**
 * Standout "1 Stamp Away" reward nudge banner with a lightweight pulsing sparkle.
 * Only animates while actually mounted for a card that is exactly 1 stamp away.
 */
@Composable
fun OneStampAwayBanner(
    rewardTitle: String,
    modifier: Modifier = Modifier,
    lightSurface: Boolean = false,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "one_stamp_away_banner")
    val sparkleScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sparkle_scale",
    )

    val bgColor = MaterialTheme.extraColors.warningContainer
    val accentColor = MaterialTheme.extraColors.warning
    val borderColor = MaterialTheme.extraColors.warning.copy(alpha = if (lightSurface) 0.45f else 0.55f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("one_stamp_away_banner"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier
                    .size(20.dp)
                    .scale(sparkleScale),
            )
            Text(
                text = oneStampAwayMessage(rewardTitle),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = accentColor,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Bright, high-contrast modal displaying the customer's single universal
 * rotating QR token (stampmate://qr/<token>). Works across all shops,
 * auto-rotates every 60 seconds using server-issued TTL, pauses when the
 * app is backgrounded, and contains zero personal info or keys.
 */
@Composable
fun CustomerQrDialog(
    userId: String,
    qrState: CustomerQrUiState = CustomerQrUiState(),
    highlightedRewardTitle: String? = null,
    highlightedShopName: String? = null,
    isPreview: Boolean = false,
    onRequestFreshToken: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleActive by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    // Track foreground/background cleanly so auto-refresh pauses when backgrounded
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleActive = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleActive = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val totalTtl = (qrState.token?.ttlSeconds ?: QR_TOKEN_TTL_SECONDS).coerceAtLeast(15)
    var remainingSeconds by remember(qrState.generationId) {
        mutableIntStateOf(totalTtl)
    }

    // Fetch a fresh server token whenever the modal opens (or resumes without an active token)
    LaunchedEffect(isPreview, isLifecycleActive) {
        if (shouldRefreshQrToken(
                isScreenActive = isLifecycleActive,
                isPreview = isPreview,
                isLoading = qrState.loading,
                hasToken = qrState.token != null,
                remainingSeconds = remainingSeconds,
            )
        ) {
            onRequestFreshToken()
        }
    }

    // Relative 1s ticker driven by server TTL (never trusts local phone wall clock)
    LaunchedEffect(qrState.generationId, qrState.token?.token, isLifecycleActive, isPreview) {
        if (isPreview || !isLifecycleActive || qrState.token == null) return@LaunchedEffect
        remainingSeconds = totalTtl
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds -= 1
        }
        if (isLifecycleActive && !isPreview) {
            onRequestFreshToken()
        }
    }

    val qrPayload = if (isPreview) {
        buildCustomerQrUri(userId)
    } else {
        qrState.token?.qrPayload
    }
    val shortMemberCode = userId.replace("-", "").takeLast(6).uppercase()
    val targetFraction = (remainingSeconds.toFloat() / totalTtl.toFloat()).coerceIn(0f, 1f)
    val countdownFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 880, easing = LinearEasing),
        label = "qr_countdown_ring",
    )
    val countdownText = formatQrCountdownText(remainingSeconds)
    val countdownColor = when {
        remainingSeconds <= 10 -> Color(0xFFB45309)
        else -> MaterialTheme.colorScheme.primary
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .testTag("customer_qr_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = Color.White,
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPreview) "Preview StampMate QR" else "Your StampMate QR",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF1A1412),
                        )
                        if (isPreview) {
                            Text(
                                text = "Sample only \u2014 sign in for live rotating QR",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB45309),
                            )
                        } else {
                            Text(
                                text = highlightedShopName?.takeIf { it.isNotBlank() }
                                    ?.let { "Works at any shop \u2022 1 away at $it" }
                                    ?: "One live QR for every StampMate shop",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF6B5E58),
                            )
                        }
                    }
                    if (!isPreview) {
                        IconButton(
                            onClick = onRequestFreshToken,
                            enabled = !qrState.loading,
                            modifier = Modifier.testTag("refresh_customer_qr_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh QR code",
                                tint = if (qrState.loading) Color(0xFFAAA09A) else Color(0xFF1A1412),
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_customer_qr_dialog"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close QR code",
                            tint = Color(0xFF1A1412),
                        )
                    }
                }

                if (!highlightedRewardTitle.isNullOrBlank()) {
                    OneStampAwayBanner(
                        rewardTitle = highlightedRewardTitle,
                        lightSurface = true,
                    )
                }

                when {
                    !isPreview && qrState.error != null && qrPayload == null -> {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("customer_qr_error_state"),
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFFFFF5F5),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 26.dp, horizontal = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    tint = Color(0xFFB91C1C),
                                    modifier = Modifier.size(34.dp),
                                )
                                Text(
                                    text = "Couldn't generate live QR",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF7F1D1D),
                                )
                                Text(
                                    text = qrState.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF991B1B),
                                    textAlign = TextAlign.Center,
                                )
                                StampMateButton(
                                    label = "Retry",
                                    leadingIcon = Icons.Filled.Refresh,
                                    onClick = onRequestFreshToken,
                                    testTag = "retry_customer_qr_button",
                                )
                            }
                        }
                    }

                    !isPreview && qrPayload == null -> {
                        Box(
                            modifier = Modifier
                                .size(230.dp)
                                .background(Color(0xFFF7F4F2), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp),
                                )
                                Text(
                                    text = "Generating live QR...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF6B5E58),
                                )
                            }
                        }
                    }

                    else -> {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(
                                targetState = qrPayload.orEmpty(),
                                transitionSpec = {
                                    (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.94f, animationSpec = tween(240)))
                                        .togetherWith(fadeOut(tween(150)))
                                },
                                label = "qr_token_crossfade",
                            ) { payload ->
                                QrCodeImage(
                                    content = payload,
                                    contentDescription = if (isPreview) {
                                        "Preview StampMate QR code. Sign in to generate your rotating code."
                                    } else {
                                        "Your live rotating StampMate QR code. $countdownText"
                                    },
                                    size = 230.dp,
                                )
                            }
                            if (!isPreview && qrState.loading) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White.copy(alpha = 0.86f),
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(14.dp)
                                            .size(28.dp),
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = !isPreview) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BrightnessHigh,
                                    contentDescription = null,
                                    tint = Color(0xFF9A6B2F),
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Bright screen makes scanning instant",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF6B5E58),
                                )
                            }
                        }

                        if (!isPreview) {
                            // Subtle countdown ring + anti-screenshot caption
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = countdownText }
                                    .testTag("customer_qr_countdown"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(
                                    progress = { countdownFraction },
                                    modifier = Modifier.size(18.dp),
                                    color = countdownColor,
                                    trackColor = Color(0xFFE7E0DC),
                                    strokeWidth = 2.5.dp,
                                    strokeCap = StrokeCap.Round,
                                )
                                Text(
                                    text = "  $countdownText",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = countdownColor,
                                )
                            }
                            if (qrState.error != null) {
                                Text(
                                    text = "${qrState.error} Tap Refresh to retry.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB91C1C),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isPreview) Color(0xFFFEF3C7) else Color(0xFFF3ECE8),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!isPreview) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = Color(0xFF4A3D37),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = if (isPreview) "PREVIEW ONLY \u2022 $shortMemberCode" else "MEMBER ID \u2022 $shortMemberCode",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (isPreview) Color(0xFF92400E) else Color(0xFF4A3D37),
                        )
                    }
                }

                Text(
                    text = if (isPreview) {
                        "Sign in to get a live single-use QR that rotates every 60 seconds so screenshots can't be reused."
                    } else {
                        "Single-use code verified by the server. Automatically refreshes after every scan or every 60 seconds."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF6B5E58),
                    textAlign = TextAlign.Center,
                )

                StampMateButton(
                    label = "Done",
                    onClick = onDismiss,
                    testTag = "done_customer_qr_dialog",
                )
            }
        }
    }
}
