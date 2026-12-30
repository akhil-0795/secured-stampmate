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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
            onApproveRequest = viewModel::approveRequest,
            onRejectRequest = viewModel::rejectRequest,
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
    onLeavePreview: () -> Unit,
    onSignOut: () -> Unit,
) {
    var currentTab by rememberSaveable { mutableStateOf(CustomerTab.CARDS) }
    var showNotifications by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showNotifications || currentTab != CustomerTab.CARDS) {
        if (showNotifications) showNotifications = false else currentTab = CustomerTab.CARDS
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
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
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
                                onClick = { currentTab = tab },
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
                        when (currentTab) {
                            CustomerTab.CARDS -> CustomerCardsScreen(
                                session = state.session,
                                state = state.customer,
                                onRefresh = onRefreshCards,
                            )
                            CustomerTab.DISCOVER -> CustomerDiscoverScreen(
                                state = state.customer,
                                onRefresh = onRefreshShops,
                                onLocationUpdated = onLocationUpdated,
                            )
                            CustomerTab.SCAN -> CustomerScanScreen(
                                state = state.customer,
                                onValidShopScanned = onValidShopScanned,
                                onClearScanFeedback = onClearScanFeedback,
                            )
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
private fun OwnerTabsScaffold(
    state: AppUiState,
    onRefresh: () -> Unit,
    onRegisterBusiness: (String, String, String, String, String, String) -> Unit,
    onUpdateBusiness: (String, String, String, String, String, String) -> Unit,
    onUpdateBusinessSettings: (Int, Double?, Double?) -> Unit,
    onSendInactiveReminders: (Int) -> Unit,
    onSaveProgram: (String, Int, String, Double?) -> Unit,
    onApproveRequest: (String, Double?) -> Unit,
    onRejectRequest: (String, String?) -> Unit,
    onRedeemReward: (String) -> Unit,
    onClearMessages: () -> Unit,
    onLeavePreview: () -> Unit,
    onSignOut: () -> Unit,
) {
    var currentTab by rememberSaveable { mutableStateOf(OwnerTab.DASHBOARD) }

    BackHandler(enabled = currentTab != OwnerTab.DASHBOARD) {
        currentTab = OwnerTab.DASHBOARD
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
                                    onClick = { currentTab = tab },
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
                                onClick = { currentTab = tab },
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
                    when (currentTab) {
                        OwnerTab.DASHBOARD -> OwnerDashboardScreen(
                            session = state.session,
                            ownerState = state.owner,
                            onRefresh = onRefresh,
                        )
                        OwnerTab.REQUESTS -> OwnerRequestsScreen(
                            session = state.session,
                            ownerState = state.owner,
                            onRefresh = onRefresh,
                            onApprove = onApproveRequest,
                            onReject = onRejectRequest,
                            onRedeem = onRedeemReward,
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
                            onClearMessages = onClearMessages,
                        )
                        OwnerTab.PROFILE -> OwnerProfileScreen(
                            session = state.session,
                            ownerState = state.owner,
                            onRefresh = onRefresh,
                            onRegisterBusiness = onRegisterBusiness,
                            onUpdateBusiness = onUpdateBusiness,
                            onUpdateBusinessSettings = onUpdateBusinessSettings,
                            onLeavePreview = onLeavePreview,
                            onSignOut = onSignOut,
                        )
                    }
                }
            }
        }
    }
}
