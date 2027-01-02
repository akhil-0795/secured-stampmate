package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.Surface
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
import com.example.domain.isOneStampAway
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.components.CustomerQrDialog
import com.example.ui.components.FloatingStreakOverlay
import com.example.ui.components.HeaderStreakPill
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.PremiumNavItem
import com.example.ui.components.PremiumTabScrollSpec
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateFloatingBottomBar
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StatusPill
import com.example.ui.components.StreakDetailsDialog
import com.example.ui.components.TopBarGlassAction
import com.example.ui.components.premiumPagerTransition
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CustomerCardsScreen
import com.example.ui.screens.CustomerDiscoverScreen
import com.example.ui.screens.CustomerHistoryScreen
import com.example.ui.screens.CustomerNotificationsScreen
import com.example.ui.screens.CustomerProfileScreen
import com.example.ui.screens.CustomerScanScreen
import com.example.ui.screens.HelpRole
import com.example.ui.screens.HelpScreen
import com.example.ui.screens.OwnerCustomersScreen
import com.example.ui.screens.OwnerDashboardScreen
import com.example.ui.screens.OwnerProfileScreen
import com.example.ui.screens.OwnerProgramScreen
import com.example.ui.screens.OwnerQrScanScreen
import com.example.ui.screens.OwnerRequestsScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.BottomNavLabelStyle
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
fun StampMateApp(
    viewModel: AppViewModel,
    darkTheme: Boolean = true,
    onToggleTheme: (Boolean) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    AnimatedContent(
        targetState = state.activeRole,
        transitionSpec = {
            (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 16 })
                .togetherWith(
                    fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                        slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 24 },
                )
        },
        label = "role_mode_transition",
    ) { activeRole ->
        when (activeRole) {
            null -> AuthFlow(
            state = state,
            onEnterPreview = viewModel::enterPreview,
            onSubmitAuth = viewModel::submitAuth,
            onClearFeedback = viewModel::clearAuthFeedback,
            onResetAuthState = viewModel::resetAuthState,
        )
        Role.CUSTOMER -> CustomerTabsScaffold(
            state = state,
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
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
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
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
        enterTransition = {
            fadeIn(animationSpec = tween(280, easing = FastOutSlowInEasing)) +
                slideInHorizontally(animationSpec = tween(280, easing = FastOutSlowInEasing)) { it / 4 }
        },
        exitTransition = {
            fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { -it / 6 }
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                slideInHorizontally(animationSpec = tween(260, easing = FastOutSlowInEasing)) { -it / 6 }
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(240, easing = FastOutSlowInEasing)) +
                slideOutHorizontally(animationSpec = tween(240, easing = FastOutSlowInEasing)) { it / 4 }
        },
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
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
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
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showStreakDialog by rememberSaveable { mutableStateOf(false) }
    var showQrModal by rememberSaveable { mutableStateOf(false) }
    var qrModalCardId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(currentTab, state.session?.userId) {
        if (state.session != null && currentTab == CustomerTab.CARDS && !showNotifications && !showHelp) {
            onRefreshCards()
            onRefreshStreaks()
        }
    }

    AnimatedContent(
        targetState = showHelp,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 })
                    .togetherWith(fadeOut(tween(180, easing = FastOutSlowInEasing)))
            } else {
                fadeIn(tween(220, easing = FastOutSlowInEasing))
                    .togetherWith(
                        fadeOut(tween(200, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 },
                    )
            }
        },
        label = "customer_help_transition",
    ) { helpVisible ->
        if (helpVisible) {
            HelpScreen(
                role = HelpRole.CUSTOMER,
                onBack = { showHelp = false },
            )
            return@AnimatedContent
        }

    BackHandler(enabled = showNotifications || currentTab != CustomerTab.CARDS) {
        if (showNotifications) {
            showNotifications = false
        } else {
            coroutineScope.launch {
                pagerState.animateScrollToPage(
                    CustomerTab.CARDS.ordinal,
                    animationSpec = PremiumTabScrollSpec,
                )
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
                        AnimatedContent(
                            targetState = if (showNotifications) "NOTIFICATIONS" else currentTab.name,
                            transitionSpec = {
                                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                    slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 3 })
                                    .togetherWith(
                                        fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                            slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 4 },
                                    )
                            },
                            label = "customer_topbar_title",
                        ) { key ->
                            if (key == "NOTIFICATIONS") {
                                Text(
                                    text = stringResource(R.string.notifications_title),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            } else if (key == CustomerTab.CARDS.name) {
                                val firstName = state.session?.email
                                    ?.substringBefore('@')
                                    ?.replace(Regex("[._\\-0-9]+"), " ")
                                    ?.trim()
                                    ?.split(Regex("\\s+"))
                                    ?.firstOrNull()
                                    ?.takeIf { it.isNotBlank() }
                                    ?.replaceFirstChar { it.uppercase() }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MonogramAvatar(
                                        name = firstName ?: "S",
                                        size = 38.dp,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.primary,
                                    )
                                    Column {
                                        Text(
                                            text = if (firstName != null) "Hello, $firstName" else "Hello there",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "StampMate Rewards",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.extraColors.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else {
                                val tab = CustomerTab.valueOf(key)
                                Text(
                                    text = stringResource(tab.labelRes),
                                    style = MaterialTheme.typography.headlineMedium,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        AnimatedVisibility(
                            visible = showNotifications,
                            enter = fadeIn(tween(180)) + slideInHorizontally(tween(220)) { -it / 2 },
                            exit = fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { -it / 2 },
                        ) {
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
                            HeaderStreakPill(
                                streakCount = if (state.session != null) state.customer.activeStreakCount else 0,
                                onClick = {
                                    onClearStreakFeedback()
                                    showStreakDialog = true
                                },
                                modifier = Modifier.padding(end = 2.dp),
                            )
                            TopBarGlassAction(
                                icon = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "How it works",
                                onClick = { showHelp = true },
                                testTag = "customer_help_button",
                            )
                            TopBarGlassAction(
                                icon = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                                onClick = { onToggleTheme(!darkTheme) },
                                testTag = "customer_theme_toggle_button",
                            )
                            TopBarGlassAction(
                                icon = Icons.Filled.Notifications,
                                contentDescription = stringResource(R.string.cd_notifications),
                                onClick = { showNotifications = true },
                                badgeCount = state.customer.unreadNotificationsCount,
                                testTag = "customer_notifications_button",
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = !showNotifications && currentTab != CustomerTab.SCAN,
                    enter = fadeIn(tween(200)) +
                        scaleIn(
                            initialScale = 0.82f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                        ),
                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f, animationSpec = tween(140)),
                ) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            qrModalCardId = null
                            showQrModal = true
                        },
                        shape = RoundedCornerShape(50),
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = null,
                            )
                        },
                        text = { Text(text = if (state.session != null) "Show QR" else "Preview QR") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("customer_fab_show_qr"),
                    )
                }
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = !useRail && !showNotifications,
                    enter = fadeIn(tween(220)) + slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 2 },
                    exit = fadeOut(tween(160)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 2 },
                ) {
                    val navItems = CustomerTab.entries.map { tab ->
                        PremiumNavItem(
                            label = stringResource(tab.labelRes),
                            icon = tab.icon,
                            testTag = tab.testTag,
                            isHeroCenter = tab == CustomerTab.SCAN,
                        )
                    }
                    StampMateFloatingBottomBar(
                        items = navItems,
                        pagerState = pagerState,
                        onSelect = { targetPage ->
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(
                                    targetPage,
                                    animationSpec = PremiumTabScrollSpec,
                                )
                            }
                        },
                    )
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
                                        pagerState.animateScrollToPage(
                                            tab.ordinal,
                                            animationSpec = PremiumTabScrollSpec,
                                        )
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
                    AnimatedContent(
                        targetState = showNotifications,
                        transitionSpec = {
                            if (targetState) {
                                (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 })
                                    .togetherWith(
                                        fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                            slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 8 },
                                    )
                            } else {
                                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 8 })
                                    .togetherWith(
                                        fadeOut(tween(190, easing = FastOutSlowInEasing)) +
                                            slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 },
                                    )
                            }
                        },
                        label = "customer_notifications_transition",
                    ) { notificationsVisible ->
                        if (notificationsVisible) {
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
                                beyondViewportPageCount = 1,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("customer_tabs_pager"),
                            ) { page ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .premiumPagerTransition(pagerState, page),
                                ) {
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
                                            onOpenQrModal = { cardId ->
                                                qrModalCardId = cardId
                                                showQrModal = true
                                            },
                                            onOpenHelp = { showHelp = true },
                                            onOpenShops = {
                                                coroutineScope.launch {
                                                    pagerState.animateScrollToPage(
                                                        CustomerTab.DISCOVER.ordinal,
                                                        animationSpec = PremiumTabScrollSpec,
                                                    )
                                                }
                                            },
                                            onOpenHistory = {
                                                coroutineScope.launch {
                                                    pagerState.animateScrollToPage(
                                                        CustomerTab.HISTORY.ordinal,
                                                        animationSpec = PremiumTabScrollSpec,
                                                    )
                                                }
                                            },
                                            onOpenScan = {
                                                coroutineScope.launch {
                                                    pagerState.animateScrollToPage(
                                                        CustomerTab.SCAN.ordinal,
                                                        animationSpec = PremiumTabScrollSpec,
                                                    )
                                                }
                                            },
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
                                            onOpenHelp = { showHelp = true },
                                            onSelectReferralShop = onSelectReferralShop,
                                            onApplyReferralCode = onApplyReferralCode,
                                            onClearReferralFeedback = onClearReferralFeedback,
                                            onLeavePreview = onLeavePreview,
                                            onSignOut = onSignOut,
                                            darkTheme = darkTheme,
                                            onToggleTheme = onToggleTheme,
                                        )
                                    }
                                }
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

    if (showQrModal) {
        val activeCards = state.customer.cards.filter { it.status != "completed" }
        val oneAwayCard = activeCards.firstOrNull { card ->
            val unlocked = card.unlockedRewardId != null || card.status == "reward_unlocked"
            isOneStampAway(card.stampCount, card.threshold, unlocked)
        }
        val isPreviewQr = state.session == null
        val focusedCard = qrModalCardId?.let { id -> activeCards.firstOrNull { it.id == id } } ?: oneAwayCard
        val focusedIsOneAway = focusedCard != null && isOneStampAway(
            focusedCard.stampCount,
            focusedCard.threshold,
            focusedCard.unlockedRewardId != null || focusedCard.status == "reward_unlocked",
        )
        CustomerQrDialog(
            userId = state.session?.userId ?: "00000000-0000-0000-0000-000000000000",
            qrState = state.customer.qrToken,
            highlightedRewardTitle = if (!isPreviewQr && focusedIsOneAway) focusedCard?.rewardTitle else null,
            highlightedShopName = if (isPreviewQr) null else focusedCard?.businessName,
            isPreview = isPreviewQr,
            onRequestFreshToken = onRequestQrToken,
            onDismiss = {
                showQrModal = false
                onClearQrToken()
                if (!isPreviewQr) {
                    onRefreshCards()
                    onRefreshStreaks()
                }
            },
        )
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OwnerTabsScaffold(
    state: AppUiState,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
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
    var showOwnerHelp by rememberSaveable { mutableStateOf(false) }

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
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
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

    AnimatedContent(
        targetState = showOwnerHelp,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 })
                    .togetherWith(fadeOut(tween(180, easing = FastOutSlowInEasing)))
            } else {
                fadeIn(tween(220, easing = FastOutSlowInEasing))
                    .togetherWith(
                        fadeOut(tween(200, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 },
                    )
            }
        },
        label = "owner_help_transition",
    ) { helpVisible ->
        if (helpVisible) {
            HelpScreen(
                role = HelpRole.OWNER,
                onBack = { showOwnerHelp = false },
            )
            return@AnimatedContent
        }
    val pendingBadgeCount = state.owner.pendingRequests.size +
        state.owner.streakRequests.size +
        state.owner.unlockedRewards.size

    BackHandler(enabled = currentTab != OwnerTab.DASHBOARD) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(
                OwnerTab.DASHBOARD.ordinal,
                animationSpec = PremiumTabScrollSpec,
            )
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
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                    slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 3 })
                                    .togetherWith(
                                        fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                            slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 4 },
                                    )
                            },
                            label = "owner_topbar_title",
                        ) { tab ->
                            Column {
                                Text(
                                    text = stringResource(tab.labelRes),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                val bizName = state.owner.business?.name
                                if (!bizName.isNullOrBlank() && tab == OwnerTab.DASHBOARD) {
                                    Text(
                                        text = bizName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.extraColors.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        TopBarGlassAction(
                            icon = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "How it works",
                            onClick = { showOwnerHelp = true },
                            testTag = "owner_help_button",
                        )
                        TopBarGlassAction(
                            icon = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                            onClick = { onToggleTheme(!darkTheme) },
                            testTag = "owner_theme_toggle_button",
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = state.session != null,
                    enter = fadeIn(tween(200)) +
                        scaleIn(
                            initialScale = 0.82f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                        ),
                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f, animationSpec = tween(140)),
                ) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            onResetQrScan()
                            showQrScanner = true
                        },
                        shape = RoundedCornerShape(50),
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = null,
                            )
                        },
                        text = { Text(text = "Scan QR") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("owner_fab_scan_qr"),
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    val navItems = OwnerTab.entries.map { tab ->
                        PremiumNavItem(
                            label = stringResource(tab.labelRes),
                            icon = tab.icon,
                            testTag = tab.testTag,
                            badgeCount = if (tab == OwnerTab.REQUESTS) pendingBadgeCount else 0,
                        )
                    }
                    StampMateFloatingBottomBar(
                        items = navItems,
                        pagerState = pagerState,
                        onSelect = { targetPage ->
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(
                                    targetPage,
                                    animationSpec = PremiumTabScrollSpec,
                                )
                            }
                        },
                    )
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
                                        pagerState.animateScrollToPage(
                                            tab.ordinal,
                                            animationSpec = PremiumTabScrollSpec,
                                        )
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
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("owner_tabs_pager"),
                    ) { page ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .premiumPagerTransition(pagerState, page),
                        ) {
                            when (OwnerTab.entries[page]) {
                                OwnerTab.DASHBOARD -> OwnerDashboardScreen(
                                    session = state.session,
                                    ownerState = state.owner,
                                    onRefresh = onRefresh,
                                    onOpenRequests = {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(
                                                OwnerTab.REQUESTS.ordinal,
                                                animationSpec = PremiumTabScrollSpec,
                                            )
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
                                    onOpenHelp = { showOwnerHelp = true },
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
                                    onOpenHelp = { showOwnerHelp = true },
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
                                    onOpenHelp = { showOwnerHelp = true },
                                    darkTheme = darkTheme,
                                    onToggleTheme = onToggleTheme,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CashierModeScaffold(
    state: AppUiState,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onApproveRequest: (String, Double?, Int) -> Unit,
    onRejectRequest: (String, String?) -> Unit,
    onApproveStreakRequest: (String) -> Unit,
    onRejectStreakRequest: (String) -> Unit,
    onOpenQrScanner: () -> Unit,
    onSignOut: () -> Unit,
) {
    var showCashierHelp by rememberSaveable { mutableStateOf(false) }

    AnimatedContent(
        targetState = showCashierHelp,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 })
                    .togetherWith(fadeOut(tween(180, easing = FastOutSlowInEasing)))
            } else {
                fadeIn(tween(220, easing = FastOutSlowInEasing))
                    .togetherWith(
                        fadeOut(tween(200, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 },
                    )
            }
        },
        label = "cashier_help_transition",
    ) { helpVisible ->
        if (helpVisible) {
            HelpScreen(
                role = HelpRole.CASHIER,
                onBack = { showCashierHelp = false },
            )
            return@AnimatedContent
        }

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
                        TopBarGlassAction(
                            icon = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "Cashier help",
                            onClick = { showCashierHelp = true },
                            testTag = "cashier_help_button",
                        )
                        TopBarGlassAction(
                            icon = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                            onClick = { onToggleTheme(!darkTheme) },
                            testTag = "cashier_theme_toggle_button",
                        )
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
        floatingActionButton = {
            if (!state.owner.cashierAccessRevoked) {
                ExtendedFloatingActionButton(
                    onClick = onOpenQrScanner,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = null,
                        )
                    },
                    text = { Text(text = "Scan QR") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("cashier_fab_scan_qr"),
                )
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
}
