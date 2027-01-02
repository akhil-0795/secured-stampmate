package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.cardProgress
import com.example.domain.isOneStampAway
import com.example.ui.theme.extraColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StampCard(
    shopName: String,
    rewardName: String,
    stamps: Int,
    threshold: Int,
    modifier: Modifier = Modifier,
    cardKey: String = "$shopName::$rewardName",
    cycleLabel: String? = null,
    isPending: Boolean = false,
    isRewardUnlocked: Boolean = false,
    onShowQr: (() -> Unit)? = null,
) {
    val progress = cardProgress(stamps, threshold)
    val rewardReady = isRewardUnlocked || progress.rewardReady
    val oneStampAway = isOneStampAway(progress.filled, progress.total, rewardReady)
    val isDark = MaterialTheme.extraColors.isDark

    val statusText = if (rewardReady) {
        "FREE REWARD unlocked: $rewardName \uD83C\uDF89"
    } else {
        val unit = if (progress.remaining == 1) "stamp" else "stamps"
        "${progress.remaining} more $unit to your FREE REWARD! \u2615"
    }

    val progressFraction by animateFloatAsState(
        targetValue = if (progress.total > 0) {
            (progress.filled.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        },
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "stamp_progress_bar",
    )

    // Safeguard: only trigger the physical rubber-stamp punch when stamps strictly INCREASE
    // after the card is already rendered (never replays on initial load, recomposition, or reload).
    val haptic = LocalHapticFeedback.current
    var previousStamps by remember(cardKey) { mutableIntStateOf(progress.filled) }
    var animatingSlotIndex by remember(cardKey) { mutableIntStateOf(-1) }
    var burstToken by remember(cardKey) { mutableIntStateOf(0) }

    val cardShakeY = remember(cardKey) { Animatable(0f) }
    val stampScale = remember(cardKey) { Animatable(1f) }
    val stampRotation = remember(cardKey) { Animatable(0f) }
    val stampAlpha = remember(cardKey) { Animatable(1f) }
    val rippleProgress = remember(cardKey) { Animatable(0f) }
    val completionBurst = remember(cardKey) { Animatable(0f) }

    LaunchedEffect(progress.filled, cardKey) {
        val prev = previousStamps
        val next = progress.filled
        previousStamps = next

        if (next > prev && next > 0) {
            animatingSlotIndex = (next - 1).coerceAtMost((progress.total - 1).coerceAtLeast(0))
            val completedNow = next >= progress.total

            // Initial raised stamp pose before slam
            stampScale.snapTo(2.2f)
            stampRotation.snapTo(-15f)
            stampAlpha.snapTo(0f)
            rippleProgress.snapTo(0f)

            // Phase 1: Fast ease-in rubber-stamp drop (180ms)
            launch {
                stampAlpha.animateTo(1f, tween(durationMillis = 90, easing = LinearEasing))
            }
            launch {
                stampScale.animateTo(0.94f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
            }
            launch {
                stampRotation.animateTo(-2f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
            }

            delay(180L)

            // Impact frame at 180ms: crisp haptic thump + card vertical nudge + expanding ink ripple
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)

            launch {
                cardShakeY.snapTo(6f)
                cardShakeY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessHigh,
                    ),
                )
            }
            launch {
                rippleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
                )
            }

            // Phase 2: Crisp spring settle into embossed slot
            launch {
                stampScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessHigh,
                    ),
                )
            }
            launch {
                stampRotation.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessHigh,
                    ),
                )
            }

            // Reward completion burst if this stamp completed the card
            if (completedNow) {
                burstToken += 1
                completionBurst.snapTo(0f)
                completionBurst.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                )
            }
        }
    }

    val cardGradient = when {
        rewardReady -> Brush.linearGradient(
            listOf(MaterialTheme.extraColors.rewardCardStart, MaterialTheme.extraColors.rewardCardEnd),
        )
        isDark -> Brush.linearGradient(
            listOf(MaterialTheme.extraColors.heroCardStart, MaterialTheme.extraColors.heroCardEnd),
        )
        else -> Brush.linearGradient(
            listOf(
                MaterialTheme.extraColors.heroCardStart,
                MaterialTheme.extraColors.heroCardMid,
                MaterialTheme.extraColors.heroCardEnd,
            ),
        )
    }

    val borderColor = when {
        rewardReady -> MaterialTheme.extraColors.success.copy(alpha = 0.65f)
        oneStampAway -> MaterialTheme.extraColors.warning.copy(alpha = 0.68f)
        else -> MaterialTheme.extraColors.border
    }

    val primaryText = MaterialTheme.colorScheme.onSurface
    val mutedText = MaterialTheme.extraColors.muted

    Box(
        modifier = modifier
            .fillMaxWidth()
            .offset { IntOffset(0, cardShakeY.value.roundToInt()) },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            border = BorderStroke(
                width = if (rewardReady || oneStampAway) 1.5.dp else 1.dp,
                color = borderColor,
            ),
            shadowElevation = 0.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardGradient),
            ) {
                // Subtle diagonal mint sheen across the card
                val sheenStart = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.14f else 0.24f)
                val sheenEnd = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.04f else 0.03f)
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                sheenStart,
                                Color.Transparent,
                                sheenEnd,
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        ),
                    )
                }

                if (rewardReady || oneStampAway) {
                    CelebratorySparkleOverlay(
                        accentColor = if (rewardReady) MaterialTheme.extraColors.success else MaterialTheme.extraColors.warning,
                        modifier = Modifier.matchParentSize(),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Header row: "STAMPMATE REWARDS" + shop pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "STAMPMATE REWARDS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.6.sp,
                                ),
                                color = if (rewardReady) MaterialTheme.extraColors.success else MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = shopName,
                                style = MaterialTheme.typography.titleLarge,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!cycleLabel.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (rewardReady) {
                                    MaterialTheme.extraColors.success.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (rewardReady) {
                                        MaterialTheme.extraColors.success.copy(alpha = 0.4f)
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    },
                                ),
                            ) {
                                Text(
                                    text = cycleLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (rewardReady) MaterialTheme.extraColors.success else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }

                    // Main bold tabular counter: e.g. "7 / 10 STAMPS"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val countSize = MaterialTheme.typography.displaySmall.fontSize
                        val unitSize = MaterialTheme.typography.labelSmall.fontSize
                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = countSize,
                                        color = primaryText,
                                        fontFeatureSettings = "tnum",
                                    ),
                                ) {
                                    append("${progress.filled} / ${progress.total}")
                                }
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = unitSize,
                                        letterSpacing = 0.8.sp,
                                        color = mutedText,
                                    ),
                                ) {
                                    append("  STAMPS")
                                }
                            },
                            style = MaterialTheme.typography.displaySmall,
                        )
                        Text(
                            text = rewardName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                    }

                    // Smooth rounded gradient progress indicator (Amber -> Orange)
                    GradientProgressBar(
                        progress = progressFraction,
                        isRewardReady = rewardReady,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp),
                    )

                    // 2 rows x 5 circular tactile stamp slots (gracefully wraps any threshold)
                    val rows = (0 until progress.total).chunked(5)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {
                                contentDescription = "${progress.filled} of ${progress.total} stamps. $statusText"
                            },
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rows.forEach { rowIndices ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowIndices.forEach { index ->
                                    val filled = index < progress.filled
                                    val isFinal = index == progress.total - 1
                                    val pulseFinal = oneStampAway && isFinal && !filled
                                    val isPunching = filled && index == animatingSlotIndex &&
                                        (stampScale.isRunning || rippleProgress.value in 0.001f..0.999f || stampAlpha.value < 1f)

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (pulseFinal) {
                                            PulsingFinalStampSlot()
                                        } else if (filled) {
                                            // Expanding deep forest green ink ripple ring radiating on impact
                                            if (isPunching && rippleProgress.value > 0f && rippleProgress.value < 1f) {
                                                val p = rippleProgress.value
                                                val rippleColor = MaterialTheme.colorScheme.primary
                                                Canvas(modifier = Modifier.matchParentSize()) {
                                                    val maxR = size.minDimension * 0.92f
                                                    val r = (size.minDimension * 0.42f) + (maxR - size.minDimension * 0.42f) * p
                                                    drawCircle(
                                                        color = rippleColor.copy(alpha = (1f - p) * 0.5f),
                                                        radius = r,
                                                        style = Stroke(width = 3.5.dp.toPx() * (1f - p * 0.5f)),
                                                    )
                                                }
                                            }
                                            EarnedStampSlot(
                                                isFinal = isFinal,
                                                rewardReady = rewardReady,
                                                modifier = if (index == animatingSlotIndex) {
                                                    Modifier.graphicsLayer {
                                                        scaleX = stampScale.value
                                                        scaleY = stampScale.value
                                                        rotationZ = stampRotation.value
                                                        alpha = stampAlpha.value
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                        } else {
                                            EmptyDashedStampSlot(
                                                isFinal = isFinal,
                                                isDark = isDark,
                                            )
                                        }
                                    }
                                }
                                // Keep grid aligned cleanly to 5 columns when last row has fewer than 5 slots
                                repeat((5 - rowIndices.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Status copy
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (rewardReady) MaterialTheme.extraColors.success else primaryText,
                    )

                    if (oneStampAway) {
                        OneStampAwayBanner(
                            rewardTitle = rewardName,
                            lightSurface = !isDark,
                        )
                    }

                    if (rewardReady) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.extraColors.success.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = null,
                                tint = MaterialTheme.extraColors.success,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Show this card at the counter to redeem your reward",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.extraColors.success,
                            )
                        }
                    } else if (isPending) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.extraColors.warning.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.extraColors.warning,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Stamp request pending owner approval",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.extraColors.warning,
                            )
                        }
                    }

                    if (!rewardReady && onShowQr != null) {
                        val qrInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = onShowQr,
                            interactionSource = qrInteraction,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(
                                1.dp,
                                if (oneStampAway) MaterialTheme.extraColors.warning else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .pressScaleFeedback(qrInteraction),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (oneStampAway) "Show QR to unlock reward" else "Show QR for stamp",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Lightweight golden confetti / sparkle burst on card completion
        if (burstToken > 0 && completionBurst.value > 0f && completionBurst.value < 1f) {
            RewardConfettiBurst(
                progress = completionBurst.value,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

@Composable
private fun GradientProgressBar(
    progress: Float,
    isRewardReady: Boolean,
    modifier: Modifier = Modifier,
) {
    val trackColor = MaterialTheme.extraColors.stampTrack
    val fillColors = if (isRewardReady) {
        listOf(MaterialTheme.extraColors.rewardStart, MaterialTheme.extraColors.success)
    } else {
        listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary,
        )
    }
    Canvas(modifier = modifier.clip(RoundedCornerShape(50))) {
        val r = size.height / 2f
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = CornerRadius(r, r),
        )
        val fillW = (size.width * progress.coerceIn(0f, 1f))
        if (fillW > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(fillColors),
                size = Size(fillW.coerceAtLeast(size.height).coerceAtMost(size.width), size.height),
                cornerRadius = CornerRadius(r, r),
            )
        }
    }
}

@Composable
private fun EarnedStampSlot(
    isFinal: Boolean,
    rewardReady: Boolean,
    modifier: Modifier = Modifier,
) {
    val fillBrush = if (rewardReady) {
        Brush.radialGradient(
            listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.extraColors.rewardStart),
        )
    } else {
        Brush.radialGradient(
            listOf(
                MaterialTheme.colorScheme.secondary,
                MaterialTheme.colorScheme.primary,
                MaterialTheme.extraColors.burntOrange,
            ),
        )
    }
    val borderColor = if (rewardReady) MaterialTheme.extraColors.rewardBorder else MaterialTheme.extraColors.goldBorder

    Box(
        modifier = modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(fillBrush)
            .border(width = 2.dp, color = borderColor, shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // Inner embossed ring highlight
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.28f),
                radius = size.minDimension * 0.39f,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        Icon(
            imageVector = if (isFinal) Icons.Filled.CardGiftcard else Icons.Filled.LocalCafe,
            contentDescription = if (isFinal) "Reward unlocked stamp" else "Earned stamp",
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun EmptyDashedStampSlot(
    isFinal: Boolean,
    isDark: Boolean,
) {
    val bgColor = MaterialTheme.extraColors.stampEmptyBg
    val dashColor = if (isFinal) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.extraColors.stampEmptyDash
    }
    val iconTint = if (isFinal) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.70f)
    } else {
        MaterialTheme.extraColors.stampEmptyIcon
    }

    Box(
        modifier = Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokeWidth = 1.5.dp.toPx()
            drawCircle(
                color = dashColor,
                radius = (size.minDimension - strokeWidth) / 2f,
                style = Stroke(
                    width = strokeWidth,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f),
                ),
            )
        }
        Icon(
            imageVector = if (isFinal) Icons.Filled.Star else Icons.Filled.LocalCafe,
            contentDescription = if (isFinal) "Reward stamp slot" else "Empty stamp slot",
            tint = iconTint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun PulsingFinalStampSlot() {
    val transition = rememberInfiniteTransition(label = "final_stamp_pulse")
    val pulseScale by transition.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 880, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "final_stamp_scale",
    )
    val glowAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 880, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "final_stamp_glow",
    )

    Box(
        modifier = Modifier
            .size(50.dp)
            .scale(pulseScale)
            .clip(CircleShape)
            .background(MaterialTheme.extraColors.warningContainer.copy(alpha = 0.72f + 0.28f * glowAlpha))
            .border(
                width = 2.dp,
                color = MaterialTheme.extraColors.warning.copy(alpha = glowAlpha),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = "Final stamp to unlock free reward",
            tint = MaterialTheme.extraColors.warning,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun CelebratorySparkleOverlay(
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "celebratory_sparkles")
    val shimmer by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sparkle_drift",
    )
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val dots = listOf(
            Triple(0.12f, 0.16f, 3.2.dp.toPx()),
            Triple(0.32f, 0.08f, 2.3.dp.toPx()),
            Triple(0.68f, 0.14f, 3.0.dp.toPx()),
            Triple(0.88f, 0.22f, 3.5.dp.toPx()),
            Triple(0.92f, 0.78f, 2.6.dp.toPx()),
        )
        dots.forEachIndexed { idx, (fx, fy, radius) ->
            val phase = if (idx % 2 == 0) shimmer else 1f - shimmer
            val dy = (phase - 0.5f) * 6.dp.toPx()
            drawCircle(
                color = accentColor.copy(alpha = 0.22f + 0.36f * phase),
                radius = radius * (0.85f + 0.25f * phase),
                center = Offset(w * fx, h * fy + dy),
            )
        }
    }
}

@Composable
private fun RewardConfettiBurst(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val confettiPalette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.extraColors.success,
        MaterialTheme.extraColors.warning,
    )
    val particles = remember(confettiPalette) {
        List(18) { i ->
            val angle = (i.toFloat() / 18f) * 2f * PI.toFloat()
            val speed = 0.45f + ((i * 37) % 10) / 14f
            Triple(angle, speed, confettiPalette[i % confettiPalette.size])
        }
    }
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.52f
        val maxDist = size.minDimension * 0.62f
        val fade = (1f - progress).coerceIn(0f, 1f)
        particles.forEach { (angle, speed, color) ->
            val dist = maxDist * speed * progress
            val x = cx + cos(angle) * dist
            val y = cy + sin(angle) * dist + (progress * progress * 24.dp.toPx())
            drawCircle(
                color = color.copy(alpha = fade * 0.92f),
                radius = (4.5.dp.toPx() * (0.7f + 0.3f * fade)),
                center = Offset(x, y),
            )
        }
    }
}
