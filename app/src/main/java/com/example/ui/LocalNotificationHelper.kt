package com.example.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.NotificationItem

/**
 * Posts local Android notifications for newly arrived unread StampMate alerts
 * when the user has enabled notifications and granted POST_NOTIFICATIONS.
 */
class LocalNotificationHelper(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "StampMate Loyalty Updates",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Stamp approvals, unlocked rewards, and shop reminders"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun notifyNewUnread(items: List<NotificationItem>, pushEnabled: Boolean) {
        if (!pushEnabled || !hasNotificationPermission()) return
        ensureChannel()

        val seen = prefs.getStringSet(KEY_SEEN_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val manager = NotificationManagerCompat.from(context)
        var updated = false

        items.filter { it.isUnread && it.id !in seen }.take(3).forEach { item ->
            try {
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(item.title)
                    .setContentText(item.body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()
                manager.notify(item.id.hashCode(), notification)
                seen.add(item.id)
                updated = true
            } catch (_: SecurityException) {
                return
            }
        }

        if (updated) {
            val trimmed = seen.toList().takeLast(100).toSet()
            prefs.edit().putStringSet(KEY_SEEN_IDS, trimmed).apply()
        }
    }

    fun clearSeen() {
        prefs.edit().remove(KEY_SEEN_IDS).apply()
    }

    private companion object {
        const val PREFS_NAME = "stampmate_local_notifications"
        const val KEY_SEEN_IDS = "seen_notification_ids"
        const val CHANNEL_ID = "stampmate_updates"
    }
}
