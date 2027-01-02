package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Verified
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.QR_TOKEN_TTL_SECONDS
import kotlinx.coroutines.delay
import com.example.R
import com.example.data.CustomerPreferences
import com.example.data.UserSession
import com.example.domain.formatDistance
import com.example.domain.formatShortTimestamp
import com.example.domain.haversineDistanceKm
import com.example.domain.isOneStampAway
import com.example.ui.CustomerUiState
import com.example.ui.SimpleCoordinates
import com.example.domain.WalletCardInput
import com.example.domain.buildCustomerWalletSummary
import com.example.ui.components.AppearanceCard
import com.example.ui.components.CustomerQrDialog
import com.example.ui.components.CustomerStreakCard
import com.example.ui.components.CustomerWalletCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FirstStampGuideCard
import com.example.ui.components.GmailInviteCard
import com.example.ui.components.HistoryRowSkeleton
import com.example.ui.components.InviteFriendCard
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.ReferralBonusBanner
import com.example.ui.components.ShimmerCardSkeleton
import com.example.ui.components.ShopOffersCarousel
import com.example.ui.components.StampCard
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateField
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateSectionLabel
import com.example.ui.components.StatusPill
import com.example.ui.components.pressScaleFeedback
import com.example.ui.hasCoarseLocationPermission
import com.example.ui.readApproximateLocation
import com.example.ui.theme.extraColors

@Composable
fun CustomerCardsScreen(
    session: UserSession?,
    state: CustomerUiState,
    onRefresh: () -> Unit,
    onRequestStreak: (String) -> Unit = {},
    onRestoreStreak: (String) -> Unit = {},
    onDismissReferralBanner: () -> Unit = {},
    onRequestQrToken: () -> Unit = {},
    onClearQrToken: () -> Unit = {},
    onOpenQrModal: ((String?) -> Unit)? = null,
    onOpenHelp: (() -> Unit)? = null,
    onOpenShops: (() -> Unit)? = null,
    onOpenHistory: (() -> Unit)? = null,
    onOpenScan: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var showDemo by rememberSaveable { mutableStateOf(false) }
    var stamps by rememberSaveable { mutableIntStateOf(0) }
    var qrModalCardId by rememberSaveable { mutableStateOf<String?>(null) }
    var showQrModal by rememberSaveable { mutableStateOf(false) }

    val activeCards = state.cards.filter { it.status != "completed" }
    val completedCards = state.cards.filter { it.status == "completed" }
    val readyCount = activeCards.count { it.unlockedRewardId != null || it.status == "reward_unlocked" }
    val oneAwayCard = activeCards.firstOrNull { card ->
        val unlocked = card.unlockedRewardId != null || card.status == "reward_unlocked"
        isOneStampAway(card.stampCount, card.threshold, unlocked)
    }

    val walletSummary = buildCustomerWalletSummary(
        if (session == null) {
            emptyList()
        } else {
            state.cards.map { card ->
                WalletCardInput(
                    id = card.id,
                    shopName = card.businessName,
                    stampCount = card.stampCount,
                    threshold = card.threshold,
                    rewardTitle = card.rewardTitle,
                    status = card.status,
                    hasUnlockedReward = card.unlockedRewardId != null,
                )
            }
        },
    )

    StampMateScreen(
        modifier = modifier,
        isRefreshing = session != null && state.loadingCards && state.cards.isNotEmpty(),
        onRefresh = if (session != null) onRefresh else null,
    ) {
        if (session != null) {
            val referralBanner = state.referralBonusBanner
            if (referralBanner != null) {
                ReferralBonusBanner(
                    text = referralBanner,
                    modifier = Modifier.clickable(onClick = onDismissReferralBanner),
                )
            }
        }

        // Always-visible Stamp Wallet showing exact stamps, cards, rewards, streak & what the customer owns (even at 0)
        CustomerWalletCard(
            wallet = walletSummary,
            isSignedIn = session != null,
            activeStreakCount = if (session != null) state.activeStreakCount else 0,
            onCardClick = if (session != null) { cardId ->
                if (onOpenQrModal != null) {
                    onOpenQrModal(cardId)
                } else {
                    qrModalCardId = cardId
                    showQrModal = true
                }
            } else {
                null
            },
        )

        // Airy white QR action bar with deep forest green pill CTA & 60s countdown ring
        TapToScanQrQuickBar(
            subtitle = when {
                session == null -> "Preview live counter code"
                oneAwayCard != null -> "1 stamp away at ${oneAwayCard.businessName}"
                else -> "Show live code at counter"
            },
            pillLabel = if (session != null) "Show QR" else "Preview",
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (onOpenQrModal != null) {
                    onOpenQrModal(oneAwayCard?.id)
                } else {
                    qrModalCardId = oneAwayCard?.id
                    showQrModal = true
                }
            },
            testTag = "show_customer_qr_button",
        )

        // Minimal neutral-gray quick-action icon row
        QuickActionGrid(
            onScan = {
                if (onOpenScan != null) {
                    onOpenScan()
                } else if (onOpenQrModal != null) {
                    onOpenQrModal(oneAwayCard?.id)
                } else {
                    qrModalCardId = oneAwayCard?.id
                    showQrModal = true
                }
            },
            onShops = onOpenShops,
            onHistory = onOpenHistory,
            onHelp = onOpenHelp,
        )

        if (session != null) {
            CustomerStreakCard(
                streaks = state.streaks,
                shops = state.shops,
                pendingShopIds = state.pendingStreakShopIds,
                busy = state.streakBusy,
                message = state.streakMessage,
                error = state.streakError,
                onRequestStreak = onRequestStreak,
                onRestoreStreak = onRestoreStreak,
            )

            if (state.offers.isNotEmpty()) {
                ShopOffersCarousel(offers = state.offers)
            }
            if (activeCards.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(
                        text = "${activeCards.size} active",
                        icon = Icons.Filled.CardMembership,
                        containerColor = MaterialTheme.extraColors.subtleSurface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                    if (readyCount > 0) {
                        StatusPill(
                            text = "$readyCount reward${if (readyCount == 1) "" else "s"} ready",
                            icon = Icons.Filled.CardGiftcard,
                            containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.extraColors.success,
                        )
                    }
                }
            }

            if (state.loadingCards && state.cards.isEmpty()) {
                ShimmerCardSkeleton(count = 2)
            }
            if (state.error != null) {
                StampMateCard(
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (activeCards.isEmpty() && !state.loadingCards) {
                FirstStampGuideCard(
                    onOpenQr = {
                        if (onOpenQrModal != null) {
                            onOpenQrModal(null)
                        } else {
                            qrModalCardId = null
                            showQrModal = true
                        }
                    },
                    onOpenHelp = onOpenHelp,
                    isPreview = false,
                )
            } else {
                activeCards.forEach { card ->
                    val unlocked = card.unlockedRewardId != null || card.status == "reward_unlocked"
                    StampCard(
                        cardKey = card.id,
                        shopName = card.businessName,
                        rewardName = card.rewardTitle,
                        stamps = card.stampCount,
                        threshold = card.threshold,
                        cycleLabel = "Cycle #${card.cycleNumber}",
                        isPending = card.hasPendingRequest && !unlocked,
                        isRewardUnlocked = unlocked,
                        onShowQr = {
                            if (onOpenQrModal != null) {
                                onOpenQrModal(card.id)
                            } else {
                                qrModalCardId = card.id
                                showQrModal = true
                            }
                        },
                    )
                }
            }
            if (completedCards.isNotEmpty()) {
                StampMateSectionLabel(text = "Completed cycles (${completedCards.size})")
                completedCards.forEach { card ->
                    StampMateCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MonogramAvatar(name = card.businessName, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = card.businessName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Cycle #${card.cycleNumber} · ${card.rewardTitle}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.extraColors.muted,
                                )
                            }
                            StatusPill(
                                text = "Redeemed",
                                icon = Icons.Filled.CheckCircle,
                                containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.14f),
                                contentColor = MaterialTheme.extraColors.success,
                            )
                        }
                    }
                }
            }
        } else {
            CustomerStreakCard(
                streaks = emptyList(),
                shops = state.shops,
                pendingShopIds = emptySet(),
                busy = false,
                message = null,
                error = null,
                onRequestStreak = {},
                onRestoreStreak = {},
            )
            FirstStampGuideCard(
                onOpenQr = {
                    if (onOpenQrModal != null) {
                        onOpenQrModal(null)
                    } else {
                        qrModalCardId = null
                        showQrModal = true
                    }
                },
                onOpenHelp = onOpenHelp,
                isPreview = true,
            )
            StampMateButton(
                label = stringResource(
                    if (showDemo) R.string.cards_hide_example else R.string.cards_show_example
                ),
                secondary = true,
                onClick = { showDemo = !showDemo },
                testTag = "toggle_example_card_button",
            )
            if (showDemo) {
                StampMateBody(text = stringResource(R.string.cards_example_note), muted = true)
                StampCard(
                    cardKey = "demo_preview_card",
                    shopName = stringResource(R.string.cards_example_shop),
                    rewardName = stringResource(R.string.cards_example_reward),
                    stamps = stamps,
                    threshold = 10,
                    cycleLabel = "Demo",
                )
                StampMateButton(
                    label = stringResource(
                        if (stamps == 10) R.string.cards_reset_example else R.string.cards_add_example_stamp
                    ),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        stamps = if (stamps == 10) 0 else stamps + 1
                    },
                    testTag = "add_example_stamp_button",
                )
            }
        }
    }

    if (showQrModal) {
        val isPreviewQr = session == null
        val focusedCard = qrModalCardId?.let { id -> activeCards.firstOrNull { it.id == id } } ?: oneAwayCard
        val focusedIsOneAway = focusedCard != null && isOneStampAway(
            focusedCard.stampCount,
            focusedCard.threshold,
            focusedCard.unlockedRewardId != null || focusedCard.status == "reward_unlocked",
        )
        CustomerQrDialog(
            userId = session?.userId ?: "00000000-0000-0000-0000-000000000000",
            qrState = state.qrToken,
            highlightedRewardTitle = if (!isPreviewQr && focusedIsOneAway) focusedCard?.rewardTitle else null,
            highlightedShopName = if (isPreviewQr) null else focusedCard?.businessName,
            isPreview = isPreviewQr,
            onRequestFreshToken = onRequestQrToken,
            onDismiss = {
                showQrModal = false
                if (!isPreviewQr) {
                    onClearQrToken()
                    onRefresh()
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerDiscoverScreen(
    state: CustomerUiState,
    onRefresh: () -> Unit,
    onLocationUpdated: (SimpleCoordinates?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var sortByNearby by rememberSaveable { mutableStateOf(false) }
    var locationNote by rememberSaveable { mutableStateOf<String?>(null) }

    val locLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val coords = readApproximateLocation(context)
            onLocationUpdated(coords)
            if (coords != null) {
                sortByNearby = true
                locationNote = "Sorted by approximate distance."
            } else {
                sortByNearby = false
                locationNote = "No location fix yet. Turn on device location or search by name."
            }
        } else {
            sortByNearby = false
            locationNote = "Location permission denied. Showing shops alphabetically."
        }
    }

    LaunchedEffect(Unit) {
        if (state.userLocation == null && hasCoarseLocationPermission(context)) {
            onLocationUpdated(readApproximateLocation(context))
        }
    }

    val matching = if (query.isBlank()) {
        state.shops
    } else {
        val q = query.trim().lowercase()
        state.shops.filter { shop ->
            shop.business.name.lowercase().contains(q) ||
                shop.business.category.lowercase().contains(q) ||
                (shop.business.address?.lowercase()?.contains(q) == true)
        }
    }

    val userCoords = state.userLocation
    val withDistance = matching.map { shop ->
        val lat = shop.business.latitude
        val lon = shop.business.longitude
        val km = if (userCoords != null && lat != null && lon != null) {
            haversineDistanceKm(userCoords.latitude, userCoords.longitude, lat, lon)
        } else null
        shop to km
    }

    val filtered = if (sortByNearby && userCoords != null) {
        withDistance.sortedBy { it.second ?: Double.MAX_VALUE }
    } else {
        withDistance
    }

    StampMateScreen(
        modifier = modifier,
        isRefreshing = state.loadingShops && state.shops.isNotEmpty(),
        onRefresh = onRefresh,
    ) {
        if (state.offers.isNotEmpty()) {
            ShopOffersCarousel(offers = state.offers)
        }

        StampMateField(
            label = "Search shops",
            value = query,
            placeholder = "Coffee, bakery, salon...",
            onValueChange = { query = it },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.extraColors.muted,
                )
            },
            testTag = "discover_search_input",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = sortByNearby && userCoords != null,
                onClick = {
                    if (sortByNearby) {
                        sortByNearby = false
                        locationNote = null
                    } else if (hasCoarseLocationPermission(context)) {
                        val coords = readApproximateLocation(context)
                        onLocationUpdated(coords)
                        if (coords != null) {
                            sortByNearby = true
                            locationNote = "Sorted by approximate distance."
                        } else {
                            locationNote = "No location fix yet. Turn on device location or search by name."
                        }
                    } else {
                        locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                },
                label = {
                    Text(
                        text = if (sortByNearby && userCoords != null) "Nearest first" else "Sort by nearby",
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.testTag("discover_nearby_button"),
            )
            Text(
                text = "${filtered.size} shop${if (filtered.size == 1) "" else "s"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extraColors.muted,
            )
        }

        if (locationNote != null) {
            Text(
                text = locationNote!!,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extraColors.muted,
            )
        }
        if (state.loadingShops && state.shops.isEmpty()) {
            ShimmerCardSkeleton(count = 3)
        }
        if (state.error != null) {
            StampMateCard(
                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = state.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (filtered.isEmpty() && !state.loadingShops) {
            EmptyStateCard(
                icon = Icons.Filled.Storefront,
                title = stringResource(R.string.shops_empty_title),
                message = if (query.isBlank()) {
                    "Participating shops will appear here as owners register their businesses."
                } else {
                    "No shops match \"$query\"."
                },
            )
        } else {
            filtered.forEach { (shop, distanceKm) ->
                StampMateCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MonogramAvatar(name = shop.business.name, size = 48.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = shop.business.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                StatusBadge(text = shop.business.category, positive = false)
                                if (distanceKm != null) {
                                    StatusPill(
                                        text = formatDistance(distanceKm),
                                        icon = Icons.Filled.LocationOn,
                                        containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.14f),
                                        contentColor = MaterialTheme.extraColors.success,
                                    )
                                }
                            }
                        }
                    }

                    if (!shop.business.description.isNullOrBlank()) {
                        StampMateBody(text = shop.business.description)
                    }

                    if (shop.activeOffer != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = shop.activeOffer.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${shop.activeOffer.threshold} stamps",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        Text(
                            text = "No active reward offer yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.extraColors.muted,
                        )
                    }

                    if (!shop.business.address.isNullOrBlank()) {
                        ShopDetailRow(Icons.Filled.LocationOn, shop.business.address)
                    }
                    if (!shop.business.operatingHours.isNullOrBlank()) {
                        ShopDetailRow(Icons.Filled.Schedule, shop.business.operatingHours)
                    }
                    if (!shop.business.phone.isNullOrBlank()) {
                        ShopDetailRow(Icons.Filled.Phone, shop.business.phone)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopDetailRow(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.extraColors.muted,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.extraColors.muted,
        )
    }
}

@Composable
fun CustomerHistoryScreen(
    session: UserSession?,
    state: CustomerUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StampMateScreen(
        modifier = modifier,
        isRefreshing = session != null && state.loadingHistory && state.history.isNotEmpty(),
        onRefresh = if (session != null) onRefresh else null,
    ) {
        if (session == null) {
            EmptyStateCard(
                icon = Icons.Filled.Schedule,
                title = stringResource(R.string.history_empty_title),
                message = "Sign in to view your stamp requests, approvals, and redeemed rewards.",
            )
            return@StampMateScreen
        }
        if (state.loadingHistory && state.history.isEmpty()) {
            HistoryRowSkeleton(count = 4)
        }
        if (state.error != null) {
            StampMateCard { StampMateBody(text = state.error) }
        }
        if (state.history.isEmpty() && !state.loadingHistory) {
            EmptyStateCard(
                icon = Icons.Filled.Schedule,
                title = stringResource(R.string.history_empty_title),
                message = "Your stamp requests, approvals, unlocked rewards, and redemptions will appear here.",
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                state.history.forEachIndexed { index, event ->
                    val isPositive = event.status in setOf("approved", "unlocked", "redeemed")
                    val isPending = event.status == "pending"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonogramAvatar(name = event.businessName, size = 40.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = event.businessName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = event.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            StatusPill(
                                text = event.status.replaceFirstChar { it.uppercase() },
                                icon = when {
                                    isPositive -> Icons.Filled.Verified
                                    isPending -> Icons.Filled.Schedule
                                    else -> Icons.Filled.ErrorOutline
                                },
                                containerColor = when {
                                    isPositive -> MaterialTheme.extraColors.success.copy(alpha = 0.14f)
                                    isPending -> MaterialTheme.extraColors.warning.copy(alpha = 0.14f)
                                    else -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                                },
                                contentColor = when {
                                    isPositive -> MaterialTheme.extraColors.success
                                    isPending -> MaterialTheme.extraColors.warning
                                    else -> MaterialTheme.colorScheme.error
                                },
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 52.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = event.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.extraColors.muted,
                                modifier = Modifier.weight(1f),
                            )
                            if (event.timestamp.isNotBlank()) {
                                Text(
                                    text = formatShortTimestamp(event.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.extraColors.muted,
                                )
                            }
                        }
                    }
                    if (index < state.history.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.extraColors.border)
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerProfileScreen(
    session: UserSession?,
    state: CustomerUiState,
    onRefreshPreferences: () -> Unit,
    onUpdatePreferences: (CustomerPreferences) -> Unit,
    onLocationGranted: (SimpleCoordinates?) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenHelp: (() -> Unit)? = null,
    onSelectReferralShop: (String) -> Unit = {},
    onApplyReferralCode: (String, String?) -> Unit = { _, _ -> },
    onClearReferralFeedback: () -> Unit = {},
    onLeavePreview: () -> Unit,
    onSignOut: () -> Unit,
    darkTheme: Boolean = true,
    onToggleTheme: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    StampMateScreen(modifier = modifier) {
        if (session == null) {
            StampMateCard {
                StampMateBody(text = stringResource(R.string.customer_preview_note))
            }
        } else {
            StampMateCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MonogramAvatar(name = session.email, size = 54.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.signed_in_as),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.extraColors.muted,
                        )
                        Text(
                            text = session.email,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            val unread = state.unreadNotificationsCount
            StampMateCard(
                modifier = Modifier
                    .clickable(onClick = onOpenNotifications)
                    .testTag("profile_open_notifications_button"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notifications",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (unread > 0) "$unread unread alert${if (unread == 1) "" else "s"}" else "Stamp & reward alerts",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.extraColors.muted,
                        )
                    }
                    if (unread > 0) {
                        StatusPill(
                            text = "$unread new",
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.extraColors.muted,
                    )
                }
            }
            InviteFriendCard(
                summary = state.referral,
                shops = state.shops,
                selectedBusinessId = state.selectedReferralBusinessId,
                onSelectShop = onSelectReferralShop,
                loading = state.loadingReferral,
                applying = state.applyingReferral,
                message = state.referralMessage,
                error = state.referralError,
                onApplyCode = onApplyReferralCode,
                onClearMessages = onClearReferralFeedback,
            )
        }

        AppearanceCard(
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
        )

        if (onOpenHelp != null) {
            HelpEntryCard(
                subtitle = "Live QR, streaks, rewards & referral rules",
                onClick = onOpenHelp,
                testTag = "customer_profile_help_button",
            )
        }

        GmailInviteCard(
            referralCode = if (session != null) state.referral.referralCode.takeIf { it.isNotBlank() } else null,
        )

        CustomerPreferencesSection(
            session = session,
            preferences = state.preferences,
            saving = state.savingPreferences,
            onUpdatePreferences = onUpdatePreferences,
            onLocationGranted = onLocationGranted,
        )

        if (session == null) {
            StampMateButton(
                label = stringResource(R.string.leave_preview),
                secondary = true,
                onClick = onLeavePreview,
                testTag = "customer_leave_preview_button",
            )
        } else {
            StampMateButton(
                label = stringResource(R.string.sign_out),
                secondary = true,
                onClick = onSignOut,
                testTag = "customer_sign_out_button",
            )
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    positive: Boolean,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (positive) {
        MaterialTheme.extraColors.success.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val textColor = if (positive) {
        MaterialTheme.extraColors.success
    } else {
        MaterialTheme.colorScheme.primary
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
        )
    }
}

@Composable
private fun QuickActionGrid(
    onScan: () -> Unit,
    onShops: (() -> Unit)?,
    onHistory: (() -> Unit)?,
    onHelp: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        QuickActionTile(
            icon = Icons.Filled.QrCodeScanner,
            label = "Scan",
            onClick = onScan,
            testTag = "quick_action_scan",
            modifier = Modifier.weight(1f),
        )
        if (onShops != null) {
            QuickActionTile(
                icon = Icons.Filled.Storefront,
                label = "Shops",
                onClick = onShops,
                testTag = "quick_action_shops",
                modifier = Modifier.weight(1f),
            )
        }
        if (onHistory != null) {
            QuickActionTile(
                icon = Icons.Filled.Schedule,
                label = "History",
                onClick = onHistory,
                testTag = "quick_action_history",
                modifier = Modifier.weight(1f),
            )
        }
        if (onHelp != null) {
            QuickActionTile(
                icon = Icons.AutoMirrored.Filled.HelpOutline,
                label = "Help",
                onClick = onHelp,
                testTag = "quick_action_help",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.extraColors.subtleSurface,
            modifier = Modifier.size(52.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(23.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TapToScanQrQuickBar(
    subtitle: String,
    pillLabel: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val totalTtl = QR_TOKEN_TTL_SECONDS.coerceAtLeast(15)
    var remainingSeconds by remember { mutableIntStateOf(totalTtl) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            remainingSeconds = if (remainingSeconds <= 1) totalTtl else remainingSeconds - 1
        }
    }

    val targetFraction = (remainingSeconds.toFloat() / totalTtl.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 880, easing = LinearEasing),
        label = "quick_qr_ring",
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.extraColors.border),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .pressScaleFeedback(interactionSource, pressedScale = 0.98f)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Subtle 60s refresh ring + QR icon inside a neutral-gray circle
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.size(44.dp),
                    color = if (remainingSeconds <= 10) MaterialTheme.extraColors.warning else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.extraColors.subtleSurface,
                    strokeWidth = 3.dp,
                    strokeCap = StrokeCap.Round,
                )
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = "Show QR code",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Refreshes in ${remainingSeconds}s",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (remainingSeconds <= 10) MaterialTheme.extraColors.warning else MaterialTheme.extraColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Compact deep forest green pill button (34.dp height, 14.dp horizontal padding; parent row is >= 66.dp tap target)
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(34.dp)
                        .padding(horizontal = 14.dp),
                ) {
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
