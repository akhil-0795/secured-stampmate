package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CustomerPreferences
import com.example.data.UserSession
import com.example.domain.formatDistance
import com.example.domain.formatShortTimestamp
import com.example.domain.haversineDistanceKm
import com.example.ui.CustomerUiState
import com.example.ui.SimpleCoordinates
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StampCard
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateField
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateTitle
import com.example.ui.hasCoarseLocationPermission
import com.example.ui.readApproximateLocation
import com.example.ui.theme.extraColors

@Composable
fun CustomerCardsScreen(
    session: UserSession?,
    state: CustomerUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDemo by rememberSaveable { mutableStateOf(false) }
    var stamps by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(session?.userId) {
        if (session != null) onRefresh()
    }

    val activeCards = state.cards.filter { it.status != "completed" }
    val completedCards = state.cards.filter { it.status == "completed" }

    StampMateScreen(modifier = modifier) {
        if (session != null) {
            if (state.loadingCards) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            if (state.error != null) {
                StampMateCard { StampMateBody(text = state.error) }
            }
            if (activeCards.isEmpty() && !state.loadingCards) {
                EmptyStateCard(
                    icon = Icons.Filled.CardMembership,
                    title = stringResource(R.string.cards_empty_title),
                    message = "Scan a participating shop's QR code to start collecting stamps.",
                )
            } else {
                activeCards.forEach { card ->
                    StampCard(
                        shopName = "${card.businessName} · Cycle #${card.cycleNumber}",
                        rewardName = card.rewardTitle,
                        stamps = card.stampCount,
                        threshold = card.threshold,
                    )
                    if (card.unlockedRewardId != null || card.status == "reward_unlocked") {
                        StatusBadge(
                            text = "Reward unlocked — show this card to the owner to redeem",
                            positive = true,
                        )
                    } else if (card.hasPendingRequest) {
                        StatusBadge(
                            text = "Stamp request pending owner approval",
                            positive = false,
                        )
                    }
                }
            }
            if (completedCards.isNotEmpty()) {
                StampMateTitle(text = "Completed cycles (${completedCards.size})")
                completedCards.forEach { card ->
                    StampMateCard {
                        StampMateBody(text = "${card.businessName} · Cycle #${card.cycleNumber}")
                        StampMateBody(
                            text = "${card.stampCount}/${card.threshold} stamps · Redeemed: ${card.rewardTitle}",
                            muted = true,
                        )
                    }
                }
            }
            StampMateButton(
                label = "Refresh cards",
                secondary = true,
                onClick = onRefresh,
                testTag = "refresh_cards_button",
            )
        } else {
            EmptyStateCard(
                icon = Icons.Filled.CardMembership,
                title = stringResource(R.string.cards_empty_title),
                message = "Sign in and scan a shop's QR code to start a real loyalty card.",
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
                    shopName = stringResource(R.string.cards_example_shop),
                    rewardName = stringResource(R.string.cards_example_reward),
                    stamps = stamps,
                    threshold = 4,
                )
                StampMateButton(
                    label = stringResource(
                        if (stamps == 4) R.string.cards_reset_example else R.string.cards_add_example_stamp
                    ),
                    onClick = { stamps = if (stamps == 4) 0 else stamps + 1 },
                    testTag = "add_example_stamp_button",
                )
            }
        }
    }
}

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
                locationNote = "Sorted by approximate distance from your location."
            } else {
                sortByNearby = false
                locationNote = "No location fix yet. Turn on device location or browse by search."
            }
        } else {
            sortByNearby = false
            locationNote = "Location permission denied. Showing all shops alphabetically."
        }
    }

    LaunchedEffect(Unit) {
        onRefresh()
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

    StampMateScreen(modifier = modifier) {
        StampMateField(
            label = "Search shops",
            value = query,
            onValueChange = { query = it },
            testTag = "discover_search_input",
        )
        StampMateButton(
            label = if (sortByNearby && userCoords != null) "Showing nearest first" else "Sort by nearby",
            secondary = true,
            onClick = {
                if (sortByNearby) {
                    sortByNearby = false
                    locationNote = null
                } else if (hasCoarseLocationPermission(context)) {
                    val coords = readApproximateLocation(context)
                    onLocationUpdated(coords)
                    if (coords != null) {
                        sortByNearby = true
                        locationNote = "Sorted by approximate distance from your location."
                    } else {
                        locationNote = "No location fix yet. Turn on device location or browse by search."
                    }
                } else {
                    locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            },
            testTag = "discover_nearby_button",
        )
        if (locationNote != null) {
            StampMateBody(text = locationNote!!, muted = true)
        }
        if (state.loadingShops) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        if (state.error != null) {
            StampMateCard { StampMateBody(text = state.error) }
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = shop.business.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        StatusBadge(text = shop.business.category, positive = false)
                    }
                    if (distanceKm != null) {
                        StatusBadge(text = formatDistance(distanceKm), positive = true)
                    }
                    if (!shop.business.description.isNullOrBlank()) {
                        StampMateBody(text = shop.business.description)
                    }
                    if (!shop.business.address.isNullOrBlank()) {
                        StampMateBody(text = "Address: ${shop.business.address}", muted = true)
                    }
                    if (!shop.business.operatingHours.isNullOrBlank()) {
                        StampMateBody(text = "Hours: ${shop.business.operatingHours}", muted = true)
                    }
                    if (!shop.business.phone.isNullOrBlank()) {
                        StampMateBody(text = "Contact: ${shop.business.phone}", muted = true)
                    }
                    if (shop.activeOffer != null) {
                        StatusBadge(text = shop.activeOffer.title, positive = true)
                    } else {
                        StampMateBody(text = "No active offer yet", muted = true)
                    }
                }
            }
        }
        StampMateButton(
            label = "Refresh shops",
            secondary = true,
            onClick = onRefresh,
            testTag = "refresh_shops_button",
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
    LaunchedEffect(session?.userId) {
        if (session != null) onRefresh()
    }

    StampMateScreen(modifier = modifier) {
        if (session == null) {
            EmptyStateCard(
                icon = Icons.Filled.Schedule,
                title = stringResource(R.string.history_empty_title),
                message = "Sign in to view your stamp requests, approvals, and redeemed rewards.",
            )
            return@StampMateScreen
        }
        if (state.loadingHistory) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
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
            state.history.forEach { event ->
                StampMateCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = event.businessName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        StatusBadge(
                            text = event.status.replaceFirstChar { it.uppercase() },
                            positive = event.status in setOf("approved", "unlocked", "redeemed"),
                        )
                    }
                    StampMateBody(text = event.title)
                    StampMateBody(text = event.subtitle, muted = true)
                    if (event.timestamp.isNotBlank()) {
                        StampMateBody(text = formatShortTimestamp(event.timestamp), muted = true)
                    }
                }
            }
        }
        StampMateButton(
            label = "Refresh history",
            secondary = true,
            onClick = onRefresh,
            testTag = "refresh_history_button",
        )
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
    onLeavePreview: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(session?.userId) {
        if (session != null) onRefreshPreferences()
    }

    StampMateScreen(modifier = modifier) {
        if (session == null) {
            StampMateCard {
                StampMateBody(text = stringResource(R.string.customer_preview_note))
            }
        } else {
            StampMateTitle(text = stringResource(R.string.tab_profile))
            StampMateCard {
                StampMateBody(text = stringResource(R.string.signed_in_as), muted = true)
                StampMateBody(text = session.email)
            }
            val unread = state.unreadNotificationsCount
            StampMateButton(
                label = if (unread > 0) "Notifications ($unread new)" else "Notifications",
                secondary = true,
                onClick = onOpenNotifications,
                testTag = "profile_open_notifications_button",
            )
        }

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
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
        )
    }
}
