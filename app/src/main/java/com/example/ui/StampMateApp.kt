package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.CustomerPreferences
import com.example.domain.AuthMode
import com.example.domain.Role
import com.example.ui.components.FloatingStreakOverlay
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StatusPill
import com.example.ui.components.StreakDetailsDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CustomerCardsScreen
import com.example.ui.screens.CustomerDiscoverScreen
import com.example.ui.screens.CustomerHistoryScreen
import com.example.ui.screens.CustomerNotificationsScreen
import com.example.ui.screens.CustomerProfileScreen
import com.example.ui.screens.CustomerScanScreen
import com.example.ui.screens.OwnerCustomersScreen
import com.example.ui.screens.OwnerDashboardScreen
import com.example.ui.screens.OwnerProfileScreen
import com.example.ui.screens.OwnerProgramScreen
import com.example.ui.screens.OwnerQrScanScreen
import com.example.ui.screens.OwnerRequestsScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.extraColors
import kotlinx.serialization.Serializable

@Serializable
private object WelcomeRoute

@Serializable
private data class AuthRoute(val role: Role, val mode: AuthMode)

private enum class CustomerTab(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val testTag: String,
) {
    CARDS(R.string.tab_my_cards, Icons.Filled.CardMembership, "tab_customer_cards"),
    DISCOVER(R.string.tab_shops, Icons.Filled.Storefront, "tab_customer_shops"),
    SCAN(R.string.tab_scan, Icons.Filled.QrCode2, "tab_customer_scan"),
    HISTORY(R.string.tab_history, Icons.Filled.Schedule, "tab_customer_history"),
    PROFILE(R.string.tab_profile, Icons.Filled.Person, "tab_customer_profile"),
}

private enum class OwnerTab(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val testTag: String,
) {
    DASHBOARD(R.string.tab_dashboard, Icons.Filled.BarChart, "tab_owner_dashboard"),
    REQUESTS(R.string.tab_requests, Icons.Filled.Notifications, "tab_owner_requests"),
    CUSTOMERS(R.string.tab_customers, Icons.Filled.People, "tab_owner_customers"),
    PROGRAM(R.string.tab_loyalty, Icons.Filled.WorkspacePremium, "tab_owner_loyalty"),
    PROFILE(R.string.tab_profile, Icons.Filled.Person, "tab_owner_profile"),
}

@Composable
fun StampMateApp(viewModel: AppViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    when (state.activeRole) {
        null -> AuthFlow(
            state = state,
            onEnterPreview = viewModel::enterPreview,
            onSubmitAuth = viewModel::submitAuth,
            onClearFeedback = viewModel::clearAuthFeedback,
            onResetAuthState = viewModel::resetAuthState,
        )
        Role.CUSTOMER -> CustomerTabsScaffold(
            state = state,
            onRefreshShops = viewModel::refreshShops,
            onRefreshCards = viewModel::refreshCustomerCards,
            onRefreshHistory = viewModel::refreshCustomerHistory,
            onRefreshNotifications = viewModel::refreshNotifications,
            onMarkNotificationRead = viewModel::markNotificationRead,
            onMarkAllNotificationsRead = viewModel::markAllNotificationsRead,
            onRefreshPreferences = viewModel::refreshCustomerPreferences,
            onUpdatePreferences = viewModel::updateCustomerPreferences,
            onLocationUpdated = viewModel::updateUserLocation,
            onValidShopScanned = viewModel::submitStampRequest,
            onClearScanFeedback = viewModel::clearScanFeedback,
            onRequestStreak = viewModel::requestStreakCheckin,
            onRestoreStreak = viewModel::restoreStreak,
            onClearStreakFeedback = viewModel::clearStreakFeedback,
            onRefreshStreaks = viewModel::refreshCustomerStreaks,
            onRefreshOffers = viewModel::refreshPublicOffers,
            onSelectReferralShop = viewModel::selectReferralShop,
            onApplyReferralCode = viewModel::applyReferralCode,
            onClearReferralFeedback = viewModel::clearReferralFeedback,
            onDismissReferralBanner = viewModel::dismissReferralBonusBanner,
            onRefreshReferral = viewModel::refreshReferralSummary,
            onRequestQrToken = viewModel::requestFreshCustomerQrToken,
            onClearQrToken = viewModel::clearCustomerQrToken,
            onLeavePreview = viewModel::leaveRole,
            onSignOut = viewModel::signOut,
        )
        Role.OWNER -> OwnerTabsScaffold(
            state = state,
            onRefresh = viewModel::refreshOwnerData,
            onRegisterBusiness = viewModel::registerBusiness,
            onUpdateBusiness = viewModel::updateBusinessProfile,
            onUpdateBusinessSettings = viewModel::updateBusinessSettings,
            onSendInactiveReminders = viewModel::sendInactiveReminders,
            onSaveProgram = viewModel::saveLoyaltyProgram,
            onUpdateCooldown = viewModel::updateBusinessCooldown,
            onUpdateReferralBonusEnabled = viewModel::updateReferralBonusEnabled,
            onApproveRequest = viewModel::approveRequest,
            onRejectRequest = viewModel::rejectRequest,
            onReverseApproval = viewModel::reverseStampTransaction,
            onApproveStreakRequest = viewModel::approveStreakRequest,
            onRejectStreakRequest = viewModel::rejectStreakRequest,
            onCreateOffer = viewModel::createShopOffer,
            onToggleOffer = viewModel::toggleShopOffer,
            onDeleteOffer = viewModel::deleteShopOffer,
            onAddCashier = viewModel::addShopCashier,
            onToggleCashier = viewModel::toggleShopCashier,
            onRemoveCashier = viewModel::removeShopCashier,
            onLookupCustomerQr = viewModel::lookupCustomerByQr,
            onGrantStampByQr = viewModel::grantStampByQr,
            onResetQrScan = viewModel::resetQrScan,
            onRedeemReward = viewModel::redeemReward,
            onClearMessages = viewModel::clearOwnerMessages,
            onLeavePreview = viewModel::leaveRole,
            onSignOut = viewModel::signOut,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthFlow(
    state: AppUiState,
    onEnterPreview: (Role) -> Unit,
    onSubmitAuth: (Role, AuthMode, com.example.domain.AuthFields) -> Unit,
    onClearFeedback: () -> Unit,
    onResetAuthState: () -> Unit,
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = WelcomeRoute,
    ) {
        composable<WelcomeRoute> {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
            ) { innerPadding ->
                WelcomeScreen(
                    onOpenAuth = { role, mode ->
                        onResetAuthState()
                        navController.navigate(AuthRoute(role = role, mode = mode))
                    },
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
        composable<AuthRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<AuthRoute>()
            val headerTitle = stringResource(
                if (route.role == Role.OWNER) R.string.auth_role_owner else R.string.auth_role_customer
            )
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    TopAppBar(
                        title = { Text(text = headerTitle) },
                        navigationIcon = {
                            IconButton(
                                onClick = { navController.popBackStack() },
                                modifier = Modifier.testTag("auth_back_button"),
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
                },
            ) { innerPadding ->
                AuthScreen(
                    role = route.role,
                    mode = route.mode,
                    state = state.auth,
                    onSubmit = { fields -> onSubmitAuth(route.role, route.mode, fields) },
                    onClearFeedback = onClearFeedback,
                    onPreview = { onEnterPreview(route.role) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerTabsScaffold(
    state: AppUiState,
    onRefreshShops: () -> Unit,
    onRefreshCards: () -> Unit,
    onRefreshHistory: () -> Unit,
    onRefreshNotifications: () -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onMarkAllNotificationsRead: () -> Unit,
    onRefreshPreferences: () -> Unit,
    onUpdatePreferences: (CustomerPreferences) -> Unit,
    onLocationUpdated: (SimpleCoordinates?) -> Unit,
    onValidShopScanned: (String) -> Unit,
    onClearScanFeedback: () -> Unit,
    onRequestStreak: (String) -> Unit,
    onRestoreStreak: (String) -> Unit,
    onClearStreakFeedback: () -> Unit,
    onRefreshStreaks: () -> Unit,
    onRefreshOffers: () -> Unit,
    onSelectReferralShop: (String) -> Unit,
    onApplyReferralCode: (String, String?) -> Unit,
    onClearReferralFeedback: () -> Unit,
    onDismissReferralBanner: () -> Unit,
    onRefreshReferral: () -> Unit,
    onRequestQrToken: () -> Unit,
    onClearQrToken: () -> Unit,
    onLeavePreview: () -> Unit,
    onSignOut: () -> Unit,
) {
    val pagerState = rememberPagerState(
        initialPage = CustomerTab.CARDS.ordinal,
        pageCount = { CustomerTab.entries.size },
    )
    val coroutineScope = rememberCoroutineScope()
    val currentTab = CustomerTab.entries[pagerState.currentPage]
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var showStreakDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(currentTab, state.session?.userId) {
        if (state.session != null && currentTab == CustomerTab.CARDS && !showNotifications) {
            onRefreshCards()
        }
    }

    BackHandler(enabled = showNotifications || currentTab != CustomerTab.CARDS) {
        if (showNotifications) {
            showNotifications = false
        } else {
            coroutineScope.launch {
                pagerState.animateScrollToPage(CustomerTab.CARDS.ordinal)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (showNotifications) {
                                stringResource(R.string.notifications_title)
                            } else {
                                stringResource(currentTab.labelRes)
                            }
                        )
                    },
                    navigationIcon = {
                        if (showNotifications) {
                            IconButton(
                                onClick = { showNotifications = false },
                                modifier = Modifier.testTag("notifications_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                )
                            }
                        }
                    },
                    actions = {
                        if (!showNotifications) {
                            val unread = state.customer.unreadNotificationsCount
                            IconButton(
                                onClick = { showNotifications = true },
                                modifier = Modifier.testTag("customer_notifications_button"),
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unread > 0) {
                                            Badge { Text(text = if (unread > 9) "9+" else unread.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Notifications,
                                        contentDescription = stringResource(R.string.cd_notifications),
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            bottomBar = {
                if (!useRail && !showNotifications) {
                    androidx.compose.foundation.layout.Column {
                        HorizontalDivider(color = MaterialTheme.extraColors.border)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            CustomerTab.entries.forEach { tab ->
                                val selected = tab == currentTab
                                val label = stringResource(tab.labelRes)
                                if (tab == CustomerTab.SCAN) {
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(tab.ordinal)
                                            }
                                        },
                                        icon = {
                                            androidx.compose.material3.Surface(
                                                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                                shadowElevation = if (selected) 4.dp else 2.dp,
                                                modifier = Modifier.padding(vertical = 2.dp),
                                            ) {
                                                Icon(
                                                    imageVector = tab.icon,
                                                    contentDescription = label,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                                )
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            unselectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                            unselectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                        ),
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                } else {
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(tab.ordinal)
                                            }
                                        },
                                        icon = { Icon(tab.icon, contentDescription = label) },
                                        label = {
                                            Text(
                                                text = label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            unselectedIconColor = MaterialTheme.extraColors.muted,
                                            unselectedTextColor = MaterialTheme.extraColors.muted,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        ),
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && !showNotifications) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        CustomerTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            val label = stringResource(tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(tab.ordinal)
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = label) },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.extraColors.muted,
                                    unselectedTextColor = MaterialTheme.extraColors.muted,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.extraColors.border)
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (showNotifications) {
                        CustomerNotificationsScreen(
                            session = state.session,
                            state = state.customer,
                            onRefresh = onRefreshNotifications,
                            onMarkRead = onMarkNotificationRead,
                            onMarkAllRead = onMarkAllNotificationsRead,
                            onBack = { showNotifications = false },
                        )
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("customer_tabs_pager"),
                        ) { page ->
                            when (CustomerTab.entries[page]) {
                                CustomerTab.CARDS -> CustomerCardsScreen(
                                    session = state.session,
                                    state = state.customer,
                                    onRefresh = {
                                        onRefreshCards()
                                        onRefreshStreaks()
                                        onRefreshOffers()
                                        onRefreshReferral()
                                    },
                                    onRequestStreak = onRequestStreak,
                                    onRestoreStreak = onRestoreStreak,
                                    onDismissReferralBanner = onDismissReferralBanner,
                                    onRequestQrToken = onRequestQrToken,
                                    onClearQrToken = onClearQrToken,
                                )
                                CustomerTab.DISCOVER -> CustomerDiscoverScreen(
                                    state = state.customer,
                                    onRefresh = {
                                        onRefreshShops()
                                        onRefreshOffers()
                                    },
                                    onLocationUpdated = onLocationUpdated,
                                )
                                CustomerTab.SCAN -> {
                                    if (pagerState.currentPage == CustomerTab.SCAN.ordinal) {
                                        CustomerScanScreen(
                                            state = state.customer,
                                            onValidShopScanned = onValidShopScanned,
                                            onClearScanFeedback = onClearScanFeedback,
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.QrCode2,
                                                contentDescription = null,
                                                tint = MaterialTheme.extraColors.muted,
                                            )
                                        }
                                    }
                                }
                                CustomerTab.HISTORY -> CustomerHistoryScreen(
                                    session = state.session,
                                    state = state.customer,
                                    onRefresh = onRefreshHistory,
                                )
                                CustomerTab.PROFILE -> CustomerProfileScreen(
                                    session = state.session,
                                    state = state.customer,
                                    onRefreshPreferences = onRefreshPreferences,
                                    onUpdatePreferences = onUpdatePreferences,
                                    onLocationGranted = onLocationUpdated,
                                    onOpenNotifications = { showNotifications = true },
                                    onSelectReferralShop = onSelectReferralShop,
                                    onApplyReferralCode = onApplyReferralCode,
                                    onClearReferralFeedback = onClearReferralFeedback,
                                    onLeavePreview = onLeavePreview,
                                    onSignOut = onSignOut,
                                )
                            }
                        }
                    }

                    // Draggable burning fire streak badge shown on every customer tab when activeStreak > 0
                    if (state.session != null && state.customer.activeStreakCount > 0) {
                        FloatingStreakOverlay(
                            streakCount = state.customer.activeStreakCount,
                            onClick = {
                                onClearStreakFeedback()
                                showStreakDialog = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (showStreakDialog) {
        StreakDetailsDialog(
            streaks = state.customer.streaks,
            shops = state.customer.shops,
            pendingShopIds = state.customer.pendingStreakShopIds,
            busy = state.customer.streakBusy,
            message = state.customer.streakMessage,
            error = state.customer.streakError,
            onRequestStreak = onRequestStreak,
            onRestoreStreak = onRestoreStreak,
            onDismiss = { showStreakDialog = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OwnerTabsScaffold(
    state: AppUiState,
    onRefresh: () -> Unit,
    onRegisterBusiness: (String, String, String, String, String, String) -> Unit,
    onUpdateBusiness: (String, String, String, String, String, String) -> Unit,
    onUpdateBusinessSettings: (Int, Double?, Double?) -> Unit,
    onSendInactiveReminders: (Int) -> Unit,
    onSaveProgram: (String, Int, String, Double?) -> Unit,
    onUpdateCooldown: (Int) -> Unit,
    onUpdateReferralBonusEnabled: (Boolean) -> Unit,
    onApproveRequest: (String, Double?, Int) -> Unit,
    onRejectRequest: (String, String?) -> Unit,
    onReverseApproval: (String, String) -> Unit,
    onApproveStreakRequest: (String) -> Unit,
    onRejectStreakRequest: (String) -> Unit,
    onCreateOffer: (String, String, String?, String?, String?) -> Unit,
    onToggleOffer: (String, Boolean) -> Unit,
    onDeleteOffer: (String) -> Unit,
    onAddCashier: (String, String?) -> Unit,
    onToggleCashier: (String, Boolean) -> Unit,
    onRemoveCashier: (String) -> Unit,
    onLookupCustomerQr: (String) -> Unit,
    onGrantStampByQr: (String, Int, Double?, Boolean) -> Unit,
    onResetQrScan: () -> Unit,
    onRedeemReward: (String) -> Unit,
    onClearMessages: () -> Unit,
    onLeavePreview: () -> Unit,
    onSignOut: () -> Unit,
) {
    var showQrScanner by rememberSaveable { mutableStateOf(false) }

    if (showQrScanner) {
        val shopName = state.owner.assignedShopName.ifBlank {
            state.owner.business?.name.orEmpty()
        }
        OwnerQrScanScreen(
            shopName = shopName,
            scanState = state.owner.qrScan,
            onCustomerScanned = onLookupCustomerQr,
            onConfirmGrant = onGrantStampByQr,
            onResetScan = onResetQrScan,
            onBack = {
                onResetQrScan()
                showQrScanner = false
            },
        )
        return
    }

    if (state.owner.isCashierMode) {
        CashierModeScaffold(
            state = state,
            onRefresh = onRefresh,
            onApproveRequest = onApproveRequest,
            onRejectRequest = onRejectRequest,
            onApproveStreakRequest = onApproveStreakRequest,
            onRejectStreakRequest = onRejectStreakRequest,
            onOpenQrScanner = {
                onResetQrScan()
                showQrScanner = true
            },
            onSignOut = onSignOut,
        )
        return
    }

    val pagerState = rememberPagerState(
        initialPage = OwnerTab.DASHBOARD.ordinal,
        pageCount = { OwnerTab.entries.size },
    )
    val coroutineScope = rememberCoroutineScope()
    val currentTab = OwnerTab.entries[pagerState.currentPage]
    val pendingBadgeCount = state.owner.pendingRequests.size +
        state.owner.streakRequests.size +
        state.owner.unlockedRewards.size

    BackHandler(enabled = currentTab != OwnerTab.DASHBOARD) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(OwnerTab.DASHBOARD.ordinal)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = { Text(text = stringResource(currentTab.labelRes)) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    androidx.compose.foundation.layout.Column {
                        HorizontalDivider(color = MaterialTheme.extraColors.border)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            OwnerTab.entries.forEach { tab ->
                                val selected = tab == currentTab
                                val label = stringResource(tab.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(tab.ordinal)
                                        }
                                    },
                                    icon = {
                                        if (tab == OwnerTab.REQUESTS && pendingBadgeCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge {
                                                        Text(
                                                            text = if (pendingBadgeCount > 9) "9+" else pendingBadgeCount.toString(),
                                                        )
                                                    }
                                                },
                                            ) {
                                                Icon(tab.icon, contentDescription = label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = label)
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = MaterialTheme.extraColors.muted,
                                        unselectedTextColor = MaterialTheme.extraColors.muted,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    ),
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        OwnerTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            val label = stringResource(tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(tab.ordinal)
                                    }
                                },
                                icon = {
                                    if (tab == OwnerTab.REQUESTS && pendingBadgeCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(
                                                        text = if (pendingBadgeCount > 9) "9+" else pendingBadgeCount.toString(),
                                                    )
                                                }
                                            },
                                        ) {
                                            Icon(tab.icon, contentDescription = label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = label)
                                    }
                                },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.extraColors.muted,
                                    unselectedTextColor = MaterialTheme.extraColors.muted,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.extraColors.border)
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("owner_tabs_pager"),
                    ) { page ->
                        when (OwnerTab.entries[page]) {
                            OwnerTab.DASHBOARD -> OwnerDashboardScreen(
                                session = state.session,
                                ownerState = state.owner,
                                onRefresh = onRefresh,
                                onOpenRequests = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(OwnerTab.REQUESTS.ordinal)
                                    }
                                },
                                onOpenQrScanner = {
                                    onResetQrScan()
                                    showQrScanner = true
                                },
                            )
                            OwnerTab.REQUESTS -> OwnerRequestsScreen(
                                session = state.session,
                                ownerState = state.owner,
                                onRefresh = onRefresh,
                                onApprove = onApproveRequest,
                                onReject = onRejectRequest,
                                onReverseApproval = onReverseApproval,
                                onApproveStreak = onApproveStreakRequest,
                                onRejectStreak = onRejectStreakRequest,
                                onRedeem = onRedeemReward,
                                onOpenQrScanner = {
                                    onResetQrScan()
                                    showQrScanner = true
                                },
                            )
                            OwnerTab.CUSTOMERS -> OwnerCustomersScreen(
                                session = state.session,
                                ownerState = state.owner,
                                onRefresh = onRefresh,
                                onSendInactiveReminders = onSendInactiveReminders,
                            )
                            OwnerTab.PROGRAM -> OwnerProgramScreen(
                                session = state.session,
                                ownerState = state.owner,
                                onRefresh = onRefresh,
                                onSaveProgram = onSaveProgram,
                                onUpdateCooldown = onUpdateCooldown,
                                onUpdateReferralBonusEnabled = onUpdateReferralBonusEnabled,
                                onCreateOffer = onCreateOffer,
                                onToggleOffer = onToggleOffer,
                                onDeleteOffer = onDeleteOffer,
                                onClearMessages = onClearMessages,
                            )
                            OwnerTab.PROFILE -> OwnerProfileScreen(
                                session = state.session,
                                ownerState = state.owner,
                                onRefresh = onRefresh,
                                onRegisterBusiness = onRegisterBusiness,
                                onUpdateBusiness = onUpdateBusiness,
                                onUpdateBusinessSettings = onUpdateBusinessSettings,
                                onAddCashier = onAddCashier,
                                onToggleCashier = onToggleCashier,
                                onRemoveCashier = onRemoveCashier,
                                onLeavePreview = onLeavePreview,
                                onSignOut = onSignOut,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CashierModeScaffold(
    state: AppUiState,
    onRefresh: () -> Unit,
    onApproveRequest: (String, Double?, Int) -> Unit,
    onRejectRequest: (String, String?) -> Unit,
    onApproveStreakRequest: (String) -> Unit,
    onRejectStreakRequest: (String) -> Unit,
    onOpenQrScanner: () -> Unit,
    onSignOut: () -> Unit,
) {
    val shopName = state.owner.assignedShopName.ifBlank {
        state.owner.business?.name.orEmpty()
    }.ifBlank { "Shop" }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            androidx.compose.foundation.layout.Column {
                TopAppBar(
                    title = {
                        StatusPill(
                            text = "Cashier Mode • $shopName",
                            icon = Icons.Filled.Badge,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("cashier_mode_badge"),
                        )
                    },
                    actions = {
                        TextButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("cashier_sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(R.string.sign_out),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                            Text(
                                text = stringResource(R.string.sign_out),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                HorizontalDivider(color = MaterialTheme.extraColors.border)
            }
        },
    ) { innerPadding ->
        if (state.owner.cashierAccessRevoked) {
            StampMateScreen(modifier = Modifier.padding(innerPadding)) {
                StampMateCard {
                    StampMateBody(
                        text = "Your cashier access for $shopName has been paused or removed by the shop owner.",
                    )
                    StampMateButton(
                        label = "Refresh status",
                        secondary = true,
                        onClick = onRefresh,
                        testTag = "cashier_refresh_access_button",
                    )
                    StampMateButton(
                        label = stringResource(R.string.sign_out),
                        onClick = onSignOut,
                        testTag = "cashier_revoked_sign_out_button",
                    )
                }
            }
        } else {
            OwnerRequestsScreen(
                session = state.session,
                ownerState = state.owner,
                onRefresh = onRefresh,
                onApprove = onApproveRequest,
                onReject = onRejectRequest,
                onRedeem = {},
                onApproveStreak = onApproveStreakRequest,
                onRejectStreak = onRejectStreakRequest,
                onOpenQrScanner = onOpenQrScanner,
                isCashierMode = true,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}
