package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BottomNavLabelStyle
import com.example.ui.theme.extraColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared spring specification for premium tab paging (smooth settle, crisp deceleration, zero jarring snap).
 */
val PremiumTabScrollSpec = spring<Float>(
    dampingRatio = 0.86f,
    stiffness = 380f,
)

/**
 * Descriptor for a tab inside [StampMateFloatingBottomBar].
 */
data class PremiumNavItem(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val badgeCount: Int = 0,
    val isHeroCenter: Boolean = false,
)

/**
 * Depth-parallax transition modifier for pages inside a [HorizontalPager].
 * Smoothly interpolates scale, alpha, and horizontal parallax as the user drags or taps between tabs.
 */
fun Modifier.premiumPagerTransition(
    pagerState: PagerState,
    page: Int,
): Modifier = graphicsLayer {
    val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
    val clamped = pageOffset.coerceIn(-1f, 1f)
    val absOffset = abs(clamped)

    // Subtle zoom-out on leaving/entering pages for depth without making text hard to read
    val scale = 1f - (absOffset * 0.045f)
    scaleX = scale
    scaleY = scale

    // Smooth crossfade while swiping
    alpha = (1f - (absOffset * 0.42f)).coerceIn(0.45f, 1f)

    // Gentle parallax offset (gives layered card feel)
    translationX = clamped * size.width * 0.06f
}

/**
 * Circular pill-framed icon button used in both Customer and Owner top bars for cohesive premium chrome.
 */
@Composable
fun TopBarGlassAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    testTag: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isDark = MaterialTheme.extraColors.isDark
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.92f else 0.96f),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.extraColors.border.copy(alpha = if (isDark) 0.9f else 0.85f),
        ),
        shadowElevation = if (isDark) 0.dp else 1.dp,
        modifier = modifier
            .padding(horizontal = 3.dp)
            .size(38.dp)
            .pressScaleFeedback(interactionSource, pressedScale = 0.92f)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (badgeCount > 0) {
                BadgedBox(
                    badge = {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                        ) {
                            Text(text = if (badgeCount > 9) "9+" else badgeCount.toString())
                        }
                    },
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

/**
 * Floating frosted-surface capsule bottom navigation bar with a live sliding indicator pill
 * continuously synced to [pagerState].
 */
@Composable
fun StampMateFloatingBottomBar(
    items: List<PremiumNavItem>,
    pagerState: PagerState,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val isDark = MaterialTheme.extraColors.isDark
    val density = LocalDensity.current
    val currentPage = pagerState.currentPage
    val pageCount = items.size.coerceAtLeast(1)

    val dockContainer = if (isDark) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
    }
    val dockBorder = if (isDark) {
        Color.White.copy(alpha = 0.10f)
    } else {
        MaterialTheme.extraColors.border.copy(alpha = 0.95f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = dockContainer,
            border = BorderStroke(1.dp, dockBorder),
            shadowElevation = if (isDark) 10.dp else 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                val slotWidth = maxWidth / pageCount
                val rawPosition = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, (pageCount - 1).toFloat())
                val indicatorOffsetPx = with(density) { (slotWidth * rawPosition).toPx() }
                val activeItemIsHero = items.getOrNull(rawPosition.roundToInt())?.isHeroCenter == true

                val pillAlpha by animateFloatAsState(
                    targetValue = if (activeItemIsHero) 0f else 1f,
                    animationSpec = tween(180),
                    label = "indicator_pill_alpha",
                )

                // Continuously gliding spring-synced pill indicator behind the active tab
                Box(
                    modifier = Modifier
                        .offset { IntOffset(indicatorOffsetPx.roundToInt(), 0) }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .graphicsLayer { alpha = pillAlpha }
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = if (isDark) {
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    )
                                } else {
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f),
                                    )
                                },
                            ),
                        ),
                )

                // Tab buttons row
                Row(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        val isSelected = currentPage == index
                        val interactionSource = remember { MutableInteractionSource() }

                        val iconScale by animateFloatAsState(
                            targetValue = when {
                                item.isHeroCenter && isSelected -> 1.12f
                                item.isHeroCenter -> 1.0f
                                isSelected -> 1.10f
                                else -> 0.96f
                            },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "nav_icon_scale_$index",
                        )

                        val tintColor by animateColorAsState(
                            targetValue = when {
                                item.isHeroCenter -> MaterialTheme.colorScheme.onPrimary
                                isSelected -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.extraColors.muted
                            },
                            animationSpec = tween(180),
                            label = "nav_tint_$index",
                        )

                        val labelColor by animateColorAsState(
                            targetValue = when {
                                item.isHeroCenter -> MaterialTheme.colorScheme.primary
                                isSelected -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.extraColors.muted
                            },
                            animationSpec = tween(180),
                            label = "nav_label_$index",
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(22.dp))
                                .semantics {
                                    selected = isSelected
                                }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = {
                                        if (!isSelected) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelect(index)
                                    },
                                )
                                .testTag(item.testTag),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (item.isHeroCenter) {
                                Box(
                                    modifier = Modifier
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                        .shadow(
                                            elevation = if (isSelected) 8.dp else 4.dp,
                                            shape = RoundedCornerShape(18.dp),
                                            ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                            spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                        )
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.primary,
                                                    MaterialTheme.colorScheme.secondary,
                                                ),
                                            ),
                                        )
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                        tint = tintColor,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        },
                                    ) {
                                        if (item.badgeCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(
                                                        containerColor = MaterialTheme.colorScheme.error,
                                                        contentColor = Color.White,
                                                    ) {
                                                        Text(
                                                            text = if (item.badgeCount > 9) "9+" else item.badgeCount.toString(),
                                                        )
                                                    }
                                                },
                                            ) {
                                                Icon(
                                                    imageVector = item.icon,
                                                    contentDescription = item.label,
                                                    tint = tintColor,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = item.label,
                                                tint = tintColor,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = item.label,
                                        style = BottomNavLabelStyle.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = labelColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
