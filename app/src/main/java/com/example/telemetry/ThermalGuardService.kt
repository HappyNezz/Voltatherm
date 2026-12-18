package com.example.telemetry

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.example.VoltThermApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ThermalGuardService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as VoltThermApp
        if (intent?.action == ThermalNotificationManager.ACTION_STOP_GUARD) {
            serviceScope.launch {
                app.settingsRepository.setBackgroundGuardEnabled(false)
            }
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        app.telemetryRepository.ensureMonitoringStarted()
        val initialNotif = app.notificationManager.buildGuardNotification(
            snapshot = app.telemetryRepository.liveSnapshot.value,
            unit = app.settingsRepository.settings.value.unit,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                ThermalNotificationManager.GUARD_NOTIFICATION_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(ThermalNotificationManager.GUARD_NOTIFICATION_ID, initialNotif)
        }

        collectorJob?.cancel()
        collectorJob = serviceScope.launch {
            combine(
                app.telemetryRepository.liveSnapshot,
                app.settingsRepository.settings,
            ) { snapshot, settings ->
                snapshot to settings
            }.collect { (snapshot, settings) ->
                if (!settings.backgroundGuardEnabled) {
                    stopForegroundCompat()
                    stopSelf()
                    return@collect
                }
                val updated = app.notificationManager.buildGuardNotification(snapshot, settings.unit)
                if (app.notificationManager.hasNotificationPermission()) {
                    runCatching {
                        NotificationManagerCompat.from(this@ThermalGuardService)
                            .notify(ThermalNotificationManager.GUARD_NOTIFICATION_ID, updated)
                    }
                }
            }
        }

        return START_STICKY
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        collectorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, ThermalGuardService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ThermalGuardService::class.java))
        }
    }
}
