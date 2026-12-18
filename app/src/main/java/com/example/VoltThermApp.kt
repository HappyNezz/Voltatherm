package com.example

import android.app.Application
import com.example.data.AlertSettingsRepository
import com.example.data.TelemetryRepository
import com.example.data.VoltThermDatabase
import com.example.telemetry.BatteryAndThermalDataSource
import com.example.telemetry.ThermalGuardService
import com.example.telemetry.ThermalNotificationManager

class VoltThermApp : Application() {
    lateinit var settingsRepository: AlertSettingsRepository
        private set

    lateinit var notificationManager: ThermalNotificationManager
        private set

    lateinit var telemetryRepository: TelemetryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = AlertSettingsRepository(this)
        notificationManager = ThermalNotificationManager(this)
        notificationManager.ensureChannels()

        val database = VoltThermDatabase.getInstance(this)
        val dataSource = BatteryAndThermalDataSource(this)
        telemetryRepository = TelemetryRepository(
            dataSource = dataSource,
            dao = database.telemetryDao(),
            settingsRepository = settingsRepository,
            notificationManager = notificationManager,
        )
        telemetryRepository.ensureMonitoringStarted()

        if (settingsRepository.settings.value.backgroundGuardEnabled) {
            ThermalGuardService.start(this)
        }
    }
}
