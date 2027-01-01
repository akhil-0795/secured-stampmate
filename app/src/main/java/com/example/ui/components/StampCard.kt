package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.cardProgress
import com.example.domain.isOneStampAway
import com.example.ui.theme.extraColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StampCard(
    shopName: String,
    rewardName: String,
    stamps: Int,
    threshold: Int,
    modifier: Modifier = Modifier,
    cycleLabel: String? = null,
    isPending: Boolean = false,
    isRewardUnlocked: Boolean = false,
    onShowQr: (() -> Unit)? = null,
) {
    val progress = cardProgress(stamps, threshold)
    val rewardReady = isRewardUnlocked || progress.rewardReady
    val oneStampAway = isOneStampAway(progress.filled, progress.total, rewardReady)
    val status = if (rewardReady) {
        "Reward unlocked: $rewardName"
    } else {
        val unit = if (progress.remaining == 1) "stamp" else "stamps"
        "${progress.remaining} more $unit to unlock $rewardName"
    }

    val headerColors = if (rewardReady) {
        listOf(MaterialTheme.extraColors.rewardStart, MaterialTheme.extraColors.rewardEnd)
    } else {
        listOf(MaterialTheme.extraColors.heroStart, MaterialTheme.extraColors.heroEnd)
    }
    val progressFraction by animateFloatAsState(
        targetValue = if (progress.total > 0) (progress.filled.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 380),
        label = "stamp_progress_bar",
    )
    val outerBg = MaterialTheme.colorScheme.background
    val dashColor = MaterialTheme.extraColors.border

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (rewardReady) 1.5.dp else 1.dp,
            color = if (rewardReady) {
                MaterialTheme.extraColors.success.copy(alpha = 0.55f)
            } else {
                MaterialTheme.extraColors.border
            },
        ),
        shadowElevation = 3.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Hero wallet header strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(headerColors))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MonogramAvatar(
                        name = shopName,
                        size = 44.dp,
                        containerColor = Color.White.copy(alpha = 0.2f),
                        contentColor = Color.White,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = shopName,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = rewardName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (!cycleLabel.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = cycleLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }

                    // Crisp numeric progress badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "${progress.filled}/${progress.total}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color.White,
                        )
                    }
                }
            }

            // Perforated ticket tear line with side cutout notches
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
            ) {
                val midY = size.height / 2f
                val notchRadius = 9.dp.toPx()
                drawLine(
                    color = dashColor,
                    start = Offset(notchRadius + 6.dp.toPx(), midY),
                    end = Offset(size.width - notchRadius - 6.dp.toPx(), midY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                )
                drawCircle(
                    color = outerBg,
                    radius = notchRadius,
                    center = Offset(0f, midY),
                )
                drawCircle(
                    color = outerBg,
                    radius = notchRadius,
                    center = Offset(size.width, midY),
                )
            }

            // Animated stamp punch grid + footer status
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${progress.filled} of ${progress.total} stamps. $status"
                        },
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(progress.total) { index ->
                        val filled = index < progress.filled
                        val isFinal = index == progress.total - 1
                        val pulseFinal = oneStampAway && isFinal && !filled
                        val baseScale by animateFloatAsState(
                            targetValue = if (filled) 1f else 0.94f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "stamp_scale_$index",
                        )
                        val stampBg by animateColorAsState(
                            targetValue = when {
                                filled && rewardReady -> MaterialTheme.extraColors.success
                                filled -> MaterialTheme.colorScheme.primary
                                pulseFinal -> Color(0x33FF9E44)
                                isFinal -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else -> MaterialTheme.extraColors.subtleSurface.copy(alpha = 0.65f)
                            },
                            animationSpec = tween(durationMillis = 250),
                            label = "stamp_bg_$index",
                        )
                        val stampBorder by animateColorAsState(
                            targetValue = when {
                                filled && rewardReady -> MaterialTheme.extraColors.success
                                filled -> MaterialTheme.colorScheme.primary
                                pulseFinal -> Color(0xFFFFB74D)
                                isFinal -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else -> MaterialTheme.extraColors.border
                            },
                            animationSpec = tween(durationMillis = 250),
                            label = "stamp_border_$index",
                        )

                        if (pulseFinal) {
                            PulsingFinalStampSlot(
                                borderColor = stampBorder,
                                backgroundColor = stampBg,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .scale(baseScale)
                                    .clip(CircleShape)
                                    .background(stampBg)
                                    .border(width = 1.5.dp, color = stampBorder, shape = CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                            when {
                                filled && isFinal -> Icon(
                                    imageVector = Icons.Filled.CardGiftcard,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                                filled -> Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                                isFinal -> Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(20.dp),
                                )
                                else -> Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.extraColors.muted,
                                )
                            }
                        }
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = if (rewardReady) MaterialTheme.extraColors.success else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.extraColors.subtleSurface,
                    strokeCap = StrokeCap.Round,
                )

                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extraColors.muted,
                )

                if (oneStampAway) {
                    OneStampAwayBanner(rewardTitle = rewardName)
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
                            text = "Reward ready — show this card to the owner to redeem",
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
                    OutlinedButton(
                        onClick = onShowQr,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (oneStampAway) Color(0xFFFFB74D) else MaterialTheme.extraColors.border,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCode2,
                            contentDescription = null,
                            tint = if (oneStampAway) Color(0xFFFFD166) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (oneStampAway) "  Show QR to unlock reward" else "  Show QR for stamp",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (oneStampAway) Color(0xFFFFD166) else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PulsingFinalStampSlot(
    borderColor: Color,
    backgroundColor: Color,
) {
    val transition = rememberInfiniteTransition(label = "final_stamp_pulse")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "final_stamp_scale",
    )
    val glowAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "final_stamp_glow",
    )

    Box(
        modifier = Modifier
            .size(46.dp)
            .scale(pulseScale)
            .clip(CircleShape)
            .background(backgroundColor.copy(alpha = (0.18f + 0.14f * glowAlpha)))
            .border(width = 2.dp, color = borderColor.copy(alpha = glowAlpha), shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = "Final stamp to unlock reward",
            tint = borderColor.copy(alpha = glowAlpha),
            modifier = Modifier.size(22.dp),
        )
    }
}

