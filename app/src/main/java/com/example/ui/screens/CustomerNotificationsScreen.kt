package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CustomerPreferences
import com.example.data.UserSession
import com.example.domain.formatShortTimestamp
import com.example.ui.CustomerUiState
import com.example.ui.LocalNotificationHelper
import com.example.ui.SimpleCoordinates
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateTitle
import com.example.ui.hasCoarseLocationPermission
import com.example.ui.readApproximateLocation

@Composable
fun CustomerNotificationsScreen(
    session: UserSession?,
    state: CustomerUiState,
    onRefresh: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }

    LaunchedEffect(session?.userId) {
        if (session != null) onRefresh()
    }

    StampMateScreen(modifier = modifier) {
        if (session == null) {
            EmptyStateCard(
                icon = Icons.Filled.NotificationsNone,
                title = "No notifications yet",
                message = "Sign in to receive stamp approval alerts, unlocked rewards, and shop reminders.",
            )
            return@StampMateScreen
        }

        if (state.unreadNotificationsCount > 0) {
            StampMateButton(
                label = "Mark all read (${state.unreadNotificationsCount})",
                secondary = true,
                onClick = onMarkAllRead,
                testTag = "mark_all_notifications_read_button",
            )
        }

        if (state.loadingNotifications) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }

        if (state.notifications.isEmpty() && !state.loadingNotifications) {
            EmptyStateCard(
                icon = Icons.Filled.Notifications,
                title = "All caught up",
                message = "Stamp approvals, reward alerts, and shop reminders will appear here.",
            )
        } else {
            state.notifications.forEach { item ->
                StampMateCard(
                    modifier = Modifier
                        .clickable(enabled = item.isUnread) { onMarkRead(item.id) }
                        .testTag("notification_item_${item.id}"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (item.isUnread) {
                            StatusBadge(text = "New", positive = true)
                        }
                    }
                    if (!item.businessName.isNullOrBlank()) {
                        StampMateBody(text = item.businessName, muted = true)
                    }
                    StampMateBody(text = item.body)
                    if (item.createdAt.isNotBlank()) {
                        StampMateBody(text = formatShortTimestamp(item.createdAt), muted = true)
                    }
                }
            }
        }

        StampMateButton(
            label = "Refresh notifications",
            secondary = true,
            onClick = onRefresh,
            testTag = "refresh_notifications_button",
        )
    }
}

@Composable
fun CustomerPreferencesSection(
    session: UserSession?,
    preferences: CustomerPreferences,
    saving: Boolean,
    onUpdatePreferences: (CustomerPreferences) -> Unit,
    onLocationGranted: (SimpleCoordinates?) -> Unit,
) {
    val context = LocalContext.current
    val notifHelper = remember { LocalNotificationHelper(context) }
    var hasNotifPerm by remember { mutableStateOf(notifHelper.hasNotificationPermission()) }
    var hasLocPerm by remember { mutableStateOf(hasCoarseLocationPermission(context)) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPerm = granted
        permissionMessage = if (granted) {
            "Notifications allowed on this device."
        } else {
            "Notification permission denied. You can still view alerts inside the app."
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasLocPerm = granted
        if (granted) {
            val coords = readApproximateLocation(context)
            onLocationGranted(coords)
            onUpdatePreferences(preferences.copy(nearbyRemindersEnabled = true))
            permissionMessage = if (coords != null) {
                "Approximate location enabled for nearby shops."
            } else {
                "Location allowed. Turn on device GPS/location if nearby sorting has no fix yet."
            }
        } else {
            onUpdatePreferences(preferences.copy(nearbyRemindersEnabled = false))
            permissionMessage = "Location permission denied. You can still search shops manually."
        }
    }

    StampMateTitle(text = "Notifications & permissions")
    StampMateCard {
        PreferenceToggleRow(
            title = "Stamp & reward alerts",
            subtitle = "Show device notifications when stamps are approved or rewards unlock.",
            checked = preferences.pushEnabled,
            enabled = !saving,
            testTag = "pref_push_toggle",
            onCheckedChange = { enabled ->
                onUpdatePreferences(preferences.copy(pushEnabled = enabled))
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
        )
        PreferenceToggleRow(
            title = "Nearby shop discovery",
            subtitle = "Use approximate foreground location only while you search for nearby shops.",
            checked = preferences.nearbyRemindersEnabled,
            enabled = !saving,
            testTag = "pref_nearby_toggle",
            onCheckedChange = { enabled ->
                if (enabled && !hasLocPerm) {
                    locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                } else {
                    onUpdatePreferences(preferences.copy(nearbyRemindersEnabled = enabled))
                    if (enabled && hasLocPerm) {
                        onLocationGranted(readApproximateLocation(context))
                    }
                }
            },
        )
        PreferenceToggleRow(
            title = "Inactive-visit reminders",
            subtitle = "Allow shops you visit to send occasional reminders (max once per 7 days).",
            checked = preferences.inactiveRemindersEnabled,
            enabled = !saving,
            testTag = "pref_inactive_toggle",
            onCheckedChange = { enabled ->
                onUpdatePreferences(preferences.copy(inactiveRemindersEnabled = enabled))
            },
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StampMateBody(
                text = "Device status: Notifications ${if (hasNotifPerm) "allowed" else "off"} · Location ${if (hasLocPerm) "allowed" else "off"}",
                muted = true,
            )
            if (session == null) {
                StampMateBody(
                    text = "Preview mode: sign in to save these preferences to your account.",
                    muted = true,
                )
            }
            if (permissionMessage != null) {
                StatusBadge(text = permissionMessage!!, positive = hasNotifPerm || hasLocPerm)
            }
            StampMateButton(
                label = "Open app permission settings",
                secondary = true,
                onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                },
                testTag = "open_permission_settings_button",
            )
        }
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            StampMateBody(text = subtitle, muted = true)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}
