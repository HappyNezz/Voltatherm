package com.example.telemetry

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class ThermalNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_ALERTS = "volttherm_alerts"
        const val CHANNEL_GUARD = "volttherm_guard"
        const val GUARD_NOTIFICATION_ID = 4101
        const val ACTION_STOP_GUARD = "com.example.action.STOP_GUARD"
        private const val ALERT_COOLDOWN_MS = 3 * 60 * 1000L
    }

    private val appContext = context.applicationContext
    private val notificationManager = NotificationManagerCompat.from(appContext)
    private val lastNotifiedByCategory = mutableMapOf<AlertCategory, Long>()

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sysManager =
                appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return

            val alertChannel = NotificationChannel(
                CHANNEL_ALERTS,
                appContext.getString(R.string.notif_channel_alerts_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = appContext.getString(R.string.notif_channel_alerts_desc)
                enableVibration(true)
            }

            val guardChannel = NotificationChannel(
                CHANNEL_GUARD,
                appContext.getString(R.string.notif_channel_guard_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = appContext.getString(R.string.notif_channel_guard_desc)
                setShowBadge(false)
            }

            sysManager.createNotificationChannel(alertChannel)
            sysManager.createNotificationChannel(guardChannel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyAlertIfNeeded(alert: ActiveAlert, settings: AlertSettings): Boolean {
        if (!settings.systemNotificationsEnabled || !hasNotificationPermission()) {
            return false
        }
        val now = System.currentTimeMillis()
        val lastSent = lastNotifiedByCategory[alert.category] ?: 0L
        if (now - lastSent < ALERT_COOLDOWN_MS) {
            return false
        }
        lastNotifiedByCategory[alert.category] = now
        postAlertNotification(
            notificationId = 5000 + alert.category.ordinal,
            title = alert.title,
            message = alert.message,
            isCritical = alert.severity == AlertSeverity.CRITICAL,
        )
        return true
    }

    fun sendTestNotification(snapshot: TelemetrySnapshot, settings: AlertSettings): Boolean {
        if (!hasNotificationPermission()) return false
        val tempLabel = if (snapshot.hasValidReading) {
            formatTemperature(snapshot.batteryTempCelsius, settings.unit)
        } else {
            "--"
        }
        postAlertNotification(
            notificationId = 5999,
            title = "VoltTherm Alert Check",
            message = "Real-time thermal alerts are armed. Current battery temp: $tempLabel (${snapshot.batteryLevelPercent}%).",
            isCritical = false,
        )
        return true
    }

    private fun postAlertNotification(
        notificationId: Int,
        title: String,
        message: String,
        isCritical: Boolean,
    ) {
        ensureChannels()
        if (!hasNotificationPermission()) return

        val contentIntent = PendingIntent.getActivity(
            appContext,
            0,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(appContext, CHANNEL_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(
                if (isCritical) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT
            )
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        runCatching {
            notificationManager.notify(notificationId, builder.build())
        }
    }

    fun buildGuardNotification(
        snapshot: TelemetrySnapshot,
        unit: TemperatureUnit,
    ): Notification {
        ensureChannels()
        val openIntent = PendingIntent.getActivity(
            appContext,
            1,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = PendingIntent.getService(
            appContext,
            2,
            Intent(appContext, ThermalGuardService::class.java).apply {
                action = ACTION_STOP_GUARD
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val tempText = if (snapshot.hasValidReading) {
            formatTemperature(snapshot.batteryTempCelsius, unit)
        } else {
            "Reading..."
        }

        val statusText = "$tempText • ${snapshot.batteryLevelPercent}% • ${
            snapshot.health.name.lowercase().replace('_', ' ')
        }"

        return NotificationCompat.Builder(appContext, CHANNEL_GUARD)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("VoltTherm Live Guard")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }
}
