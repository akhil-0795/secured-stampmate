package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CustomerWalletSummary
import com.example.ui.theme.extraColors

@Composable
fun CustomerWalletCard(
    wallet: CustomerWalletSummary,
    isSignedIn: Boolean,
    activeStreakCount: Int = 0,
    onCardClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.extraColors.isDark
    val onHero = MaterialTheme.colorScheme.onPrimaryContainer
    val onHeroMuted = onHero.copy(alpha = if (isDark) 0.78f else 0.72f)
    val accent = MaterialTheme.colorScheme.primary
    val innerSurface = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.72f)
    val heroDivider = onHero.copy(alpha = 0.14f)

    val heroGradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.extraColors.heroStart,
            MaterialTheme.extraColors.heroEnd,
        ),
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (isDark) accent.copy(alpha = 0.34f) else accent.copy(alpha = 0.22f),
        ),
        shadowElevation = if (isDark) 0.dp else 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("customer_wallet_card"),
    ) {
        Box(
            modifier = Modifier.background(heroGradient),
        ) {
            // Subtle diagonal specular light sheen across the hero card
            Canvas(modifier = Modifier.matchParentSize()) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.08f else 0.42f),
                            Color.Transparent,
                            accent.copy(alpha = if (isDark) 0.12f else 0.06f),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width * 0.9f, size.height),
                    ),
                )
            }
            Column(
                modifier = Modifier
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "My Stamp Wallet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = onHero,
                    )
                    Text(
                        text = if (isSignedIn) "Everything you own across shops" else "Sign in to save your real stamps",
                        style = MaterialTheme.typography.bodySmall,
                        color = onHeroMuted,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (isSignedIn) "Wallet" else "Preview",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }

            // Main total stamps balance (always visible, including 0)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = wallet.totalStamps.toString(),
                    style = MaterialTheme.typography.displaySmall,
                    color = onHero,
                    modifier = Modifier.testTag("wallet_total_stamps_text"),
                )
                Text(
                    text = if (wallet.totalStamps == 1) "stamp owned" else "stamps owned",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = onHeroMuted,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }

            // 4-stat strip (always visible, even at 0)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(innerSurface)
                    .border(
                        width = 1.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .padding(vertical = 11.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WalletMiniStat(
                    value = wallet.activeCardsCount.toString(),
                    label = if (wallet.activeCardsCount == 1) "Card" else "Cards",
                    valueColor = onHero,
                    labelColor = onHeroMuted,
                    testTag = "wallet_cards_count_text",
                )
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .background(heroDivider)
                        .size(width = 1.dp, height = 28.dp),
                )
                WalletMiniStat(
                    value = wallet.rewardsReadyCount.toString(),
                    label = if (wallet.rewardsReadyCount == 1) "Reward" else "Rewards",
                    valueColor = if (wallet.rewardsReadyCount > 0) accent else onHero,
                    labelColor = onHeroMuted,
                    testTag = "wallet_rewards_count_text",
                )
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .background(heroDivider)
                        .size(width = 1.dp, height = 28.dp),
                )
                WalletMiniStat(
                    value = "${activeStreakCount}\uD83D\uDD25",
                    label = "Streak",
                    valueColor = if (activeStreakCount > 0) MaterialTheme.extraColors.warning else onHero,
                    labelColor = onHeroMuted,
                    testTag = "wallet_streak_count_text",
                )
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .background(heroDivider)
                        .size(width = 1.dp, height = 28.dp),
                )
                WalletMiniStat(
                    value = wallet.redeemedCount.toString(),
                    label = "Redeemed",
                    valueColor = onHero,
                    labelColor = onHeroMuted,
                    testTag = "wallet_redeemed_count_text",
                )
            }

            // "What you own" breakdown
            HorizontalDivider(color = heroDivider)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "What you own",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = onHero,
                )

                if (wallet.items.isEmpty() && wallet.redeemedCount == 0) {
                    Text(
                        text = if (isSignedIn) {
                            "0 stamps and 0 rewards yet. Show your QR code at any shop to start collecting."
                        } else {
                            "0 stamps and 0 rewards in preview. Sign in to track your real wallet."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = onHeroMuted,
                        modifier = Modifier.testTag("wallet_empty_ownership_text"),
                    )
                } else {
                    wallet.items.take(4).forEach { item ->
                        val fraction = (item.stampCount.toFloat() / item.threshold.toFloat()).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(innerSurface)
                                .then(
                                    if (onCardClick != null) {
                                        Modifier.clickable { onCardClick(item.id) }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = item.shopName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = onHero,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (item.isRewardReady) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(accent)
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CardGiftcard,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "Reward ready",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "${item.stampCount} / ${item.threshold} stamps",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = accent,
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { fraction },
                                color = accent,
                                trackColor = onHero.copy(alpha = 0.14f),
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50)),
                            )
                            Text(
                                text = "Goal: ${item.rewardTitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = onHeroMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (wallet.items.size > 4) {
                        Text(
                            text = "+${wallet.items.size - 4} more shop card${if (wallet.items.size - 4 == 1) "" else "s"} below",
                            style = MaterialTheme.typography.labelSmall,
                            color = onHeroMuted,
                        )
                    }

                    if (wallet.redeemedCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "${wallet.redeemedCount} reward${if (wallet.redeemedCount == 1) "" else "s"} already redeemed",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = onHero,
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun WalletMiniStat(
    value: String,
    label: String,
    valueColor: Color,
    labelColor: Color,
    testTag: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = valueColor,
            maxLines = 1,
            modifier = Modifier.testTag(testTag),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
        )
    }
}
