package com.example.ui.components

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.extraColors
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Animated multi-layer burning fire flame rendered smoothly on Canvas
 * with gentle flickering Sway, warm copper-to-gold gradient, and rising ember sparks.
 */
@Composable
fun AnimatedFireLogo(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
) {
    val transition = rememberInfiniteTransition(label = "fire_flicker")
    val flicker by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "fire_phase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "fire_pulse",
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sway = sin(flicker * 2f * PI.toFloat()) * (w * 0.06f)
        val swayInner = sin((flicker + 0.35f) * 2f * PI.toFloat()) * (w * 0.045f)
        val tipY = h * (0.14f - (pulse - 1f) * 0.45f)

        // Subtle warm glow halo behind the flame
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x66FF8A2B), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.58f),
                radius = w * 0.56f,
            ),
            radius = w * 0.56f,
            center = Offset(w * 0.5f, h * 0.58f),
        )

        // Outer flame (deep fiery copper-orange -> golden orange)
        val outerPath = Path().apply {
            moveTo(w * 0.5f, h * 0.92f)
            cubicTo(
                w * 0.14f, h * 0.86f,
                w * 0.08f, h * 0.48f,
                w * 0.34f + sway * 0.4f, h * 0.36f,
            )
            cubicTo(
                w * 0.36f, h * 0.48f,
                w * 0.42f, h * 0.38f,
                w * 0.5f + sway, tipY,
            )
            cubicTo(
                w * 0.64f, h * 0.28f,
                w * 0.72f, h * 0.42f,
                w * 0.74f - sway * 0.3f, h * 0.34f,
            )
            cubicTo(
                w * 0.94f, h * 0.50f,
                w * 0.86f, h * 0.86f,
                w * 0.5f, h * 0.92f,
            )
            close()
        }
        drawPath(
            path = outerPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFB732),
                    Color(0xFFFF6D1F),
                    Color(0xFFD93F14),
                ),
                startY = tipY,
                endY = h * 0.92f,
            ),
        )

        // Inner flame (bright gold -> warm ivory core)
        val innerPath = Path().apply {
            moveTo(w * 0.5f, h * 0.88f)
            cubicTo(
                w * 0.30f, h * 0.83f,
                w * 0.29f, h * 0.60f,
                w * 0.49f + swayInner, h * (0.40f - (pulse - 1f) * 0.35f),
            )
            cubicTo(
                w * 0.70f, h * 0.58f,
                w * 0.71f, h * 0.83f,
                w * 0.5f, h * 0.88f,
            )
            close()
        }
        drawPath(
            path = innerPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFF6C7),
                    Color(0xFFFFCA3A),
                    Color(0xFFFF8C24),
                ),
                startY = h * 0.38f,
                endY = h * 0.88f,
            ),
        )

        // Rising glowing ember sparks
        val ember1Progress = flicker
        val ember2Progress = (flicker + 0.5f) % 1f
        drawCircle(
            color = Color(0xFFFFD166).copy(alpha = (1f - ember1Progress) * 0.9f),
            radius = w * 0.045f,
            center = Offset(
                x = w * (0.38f + sin(ember1Progress * 6f) * 0.07f),
                y = h * (0.28f - ember1Progress * 0.24f),
            ),
        )
        drawCircle(
            color = Color(0xFFFF8A2B).copy(alpha = (1f - ember2Progress) * 0.85f),
            radius = w * 0.036f,
            center = Offset(
                x = w * (0.63f - sin(ember2Progress * 6f) * 0.07f),
                y = h * (0.30f - ember2Progress * 0.25f),
            ),
        )
    }
}

/**
 * Compact amber/orange gradient streak pill for the top-right app header
 * with a soft glowing border and a subtle animated pulse on the flame icon.
 */
@Composable
fun HeaderStreakPill(
    streakCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = streakCount > 0
    val pulseTransition = rememberInfiniteTransition(label = "header_streak_pulse")
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "header_streak_glow",
    )
    val flameScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "header_flame_scale",
    )

    val pillBg = if (active) {
        MaterialTheme.extraColors.warningContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val pillBorder = if (active) {
        MaterialTheme.extraColors.warning.copy(alpha = glowAlpha)
    } else {
        MaterialTheme.extraColors.border
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = pillBg,
        border = BorderStroke(
            width = 1.dp,
            color = pillBorder,
        ),
        shadowElevation = 0.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics {
                contentDescription = if (active) {
                    "$streakCount day streak. Tap for details."
                } else {
                    "0 day streak. Tap to view streak rules."
                }
            }
            .testTag("header_streak_pill"),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .scale(if (active) flameScale else 1f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (active) {
                        AnimatedFireLogo(
                            size = 20.dp,
                            modifier = Modifier,
                        )
                    } else {
                        Text(
                            text = "\uD83D\uDD25",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Text(
                    text = if (active) "$streakCount" else "0",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (active) MaterialTheme.extraColors.warning else MaterialTheme.extraColors.muted,
                )
            }
        }
    }
}

/**
 * Freely draggable floating burning-fire streak pill overlaid across EVERY customer tab.
 * Completely hidden when [streakCount] <= 0 so no fire appears after a 24h expiry.
 */
@Composable
fun FloatingStreakOverlay(
    streakCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (streakCount <= 0) return

    val density = LocalDensity.current
    var badgeSize by remember { mutableStateOf(IntSize.Zero) }
    var initialized by remember { mutableStateOf(false) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val padPx = with(density) { 12.dp.toPx() }

        if (!initialized && badgeSize.width > 0 && badgeSize.height > 0 && maxW > 0f && maxH > 0f) {
            // Default position: bottom-left clear of the top greeting bar and bottom-right FAB
            offsetX = padPx
            offsetY = (maxH - badgeSize.height - padPx - with(density) { 8.dp.toPx() }).coerceAtLeast(padPx)
            initialized = true
        }

        val clampedX = offsetX.coerceIn(padPx, (maxW - badgeSize.width - padPx).coerceAtLeast(padPx))
        val clampedY = offsetY.coerceIn(padPx, (maxH - badgeSize.height - padPx).coerceAtLeast(padPx))
        val animatedX by animateFloatAsState(
            targetValue = clampedX,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "streak_snap_x",
        )
        val animatedY by animateFloatAsState(
            targetValue = clampedY,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "streak_snap_y",
        )

        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.extraColors.warningContainer.copy(alpha = 0.96f),
            border = BorderStroke(
                width = 1.25.dp,
                color = MaterialTheme.extraColors.warning.copy(alpha = 0.55f),
            ),
            shadowElevation = 2.dp,
            modifier = Modifier
                .offset { IntOffset(animatedX.roundToInt(), animatedY.roundToInt()) }
                .onSizeChanged { badgeSize = it }
                .alpha(if (initialized) 1f else 0f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .pointerInput(maxW, maxH, badgeSize) {
                    detectDragGestures(
                        onDragEnd = {
                            val upperX = (maxW - badgeSize.width - padPx).coerceAtLeast(padPx)
                            val midX = (padPx + upperX) / 2f
                            offsetX = if (offsetX >= midX) upperX else padPx
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        val upperX = (maxW - badgeSize.width - padPx).coerceAtLeast(padPx)
                        val upperY = (maxH - badgeSize.height - padPx).coerceAtLeast(padPx)
                        offsetX = (offsetX + dragAmount.x).coerceIn(padPx, upperX)
                        offsetY = (offsetY + dragAmount.y).coerceIn(padPx, upperY)
                    }
                }
                .clickable(onClick = onClick)
                .semantics {
                    contentDescription = "$streakCount day streak. Drag to move or tap for details."
                }
                .testTag("floating_fire_streak_badge"),
        ) {
            Row(
                modifier = Modifier
                    .padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                AnimatedFireLogo(size = 26.dp)
                Text(
                    text = streakCount.toString(),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.extraColors.warning,
                )
            }
        }
    }
}
