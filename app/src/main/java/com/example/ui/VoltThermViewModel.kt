package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.VoltThermApp
import com.example.cloud.CloudAlertPreferences
import com.example.data.AlertEventEntity
import com.example.data.AlertSettingsRepository
import com.example.data.LiveSamplePoint
import com.example.data.TelemetryRecordEntity
import com.example.data.TelemetryRepository
import com.example.telemetry.ActiveAlert
import com.example.telemetry.AlertSettings
import com.example.telemetry.TelemetrySnapshot
import com.example.telemetry.TemperatureUnit
import com.example.telemetry.ThermalGuardService
import com.example.telemetry.ThermalNotificationManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VoltThermUiState(
    val snapshot: TelemetrySnapshot = TelemetrySnapshot(),
    val isMonitoring: Boolean = true,
    val liveSeries: List<LiveSamplePoint> = emptyList(),
    val visibleAlerts: List<ActiveAlert> = emptyList(),
    val activeAlertCount: Int = 0,
    val settings: AlertSettings = AlertSettings(),
    val sessionMinTempC: Float? = null,
    val sessionMaxTempC: Float? = null,
    val savedRecords: List<TelemetryRecordEntity> = emptyList(),
    val savedAlertEvents: List<AlertEventEntity> = emptyList(),
)

private data class CoreTelemetryFlows(
    val snapshot: TelemetrySnapshot,
    val isMonitoring: Boolean,
    val liveSeries: List<LiveSamplePoint>,
    val activeAlerts: List<ActiveAlert>,
    val dismissedAlertIds: Set<String>,
)

private data class HistoryAndSettingsFlows(
    val settings: AlertSettings,
    val sessionMinTempC: Float?,
    val sessionMaxTempC: Float?,
    val savedRecords: List<TelemetryRecordEntity>,
    val savedAlertEvents: List<AlertEventEntity>,
)

class VoltThermViewModel(
    application: Application,
    private val telemetryRepository: TelemetryRepository,
    private val settingsRepository: AlertSettingsRepository,
    private val notificationManager: ThermalNotificationManager,
) : AndroidViewModel(application) {

    private val coreFlow = combine(
        telemetryRepository.liveSnapshot,
        telemetryRepository.isMonitoring,
        telemetryRepository.liveSeries,
        telemetryRepository.activeAlerts,
        telemetryRepository.dismissedAlertIds,
    ) { snapshot, monitoring, series, alerts, dismissed ->
        CoreTelemetryFlows(snapshot, monitoring, series, alerts, dismissed)
    }

    private val historyAndSettingsFlow = combine(
        settingsRepository.settings,
        telemetryRepository.sessionMinTempC,
        telemetryRepository.sessionMaxTempC,
        telemetryRepository.savedRecords,
        telemetryRepository.savedAlertEvents,
    ) { settings, minTemp, maxTemp, records, events ->
        HistoryAndSettingsFlows(settings, minTemp, maxTemp, records, events)
    }

    val uiState: StateFlow<VoltThermUiState> = combine(
        coreFlow,
        historyAndSettingsFlow,
    ) { core, extra ->
        val visible = core.activeAlerts.filterNot { it.id in core.dismissedAlertIds }
        VoltThermUiState(
            snapshot = core.snapshot,
            isMonitoring = core.isMonitoring,
            liveSeries = core.liveSeries,
            visibleAlerts = visible,
            activeAlertCount = core.activeAlerts.size,
            settings = extra.settings,
            sessionMinTempC = extra.sessionMinTempC,
            sessionMaxTempC = extra.sessionMaxTempC,
            savedRecords = extra.savedRecords,
            savedAlertEvents = extra.savedAlertEvents,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VoltThermUiState(),
    )

    val settingsLoaded: StateFlow<Boolean> = settingsRepository.settingsLoaded

    init {
        telemetryRepository.ensureMonitoringStarted()
    }

    fun toggleMonitoring() {
        telemetryRepository.toggleMonitoring()
    }

    fun refreshNow() {
        telemetryRepository.refreshNow()
    }

    fun dismissAlert(alertId: String) {
        telemetryRepository.dismissAlertBanner(alertId)
    }

    fun setUnit(unit: TemperatureUnit) {
        viewModelScope.launch {
            settingsRepository.setUnit(unit)
        }
    }

    fun toggleUnit() {
        val next = if (uiState.value.settings.unit == TemperatureUnit.CELSIUS) {
            TemperatureUnit.FAHRENHEIT
        } else {
            TemperatureUnit.CELSIUS
        }
        setUnit(next)
    }

    fun setHighTempRule(enabled: Boolean, thresholdCelsius: Float) {
        viewModelScope.launch {
            settingsRepository.setHighTempRule(enabled, thresholdCelsius)
        }
    }

    fun setCriticalTempRule(enabled: Boolean, thresholdCelsius: Float) {
        viewModelScope.launch {
            settingsRepository.setCriticalTempRule(enabled, thresholdCelsius)
        }
    }

    fun setLowBatteryRule(enabled: Boolean, thresholdPercent: Int) {
        viewModelScope.launch {
            settingsRepository.setLowBatteryRule(enabled, thresholdPercent)
        }
    }

    fun setChargeLimitRule(enabled: Boolean, thresholdPercent: Int) {
        viewModelScope.launch {
            settingsRepository.setChargeLimitRule(enabled, thresholdPercent)
        }
    }

    fun setHealthFaultAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHealthFaultAlertEnabled(enabled)
        }
    }

    fun setThermalThrottleAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setThermalThrottleAlertEnabled(enabled)
        }
    }

    fun setSystemNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSystemNotificationsEnabled(enabled)
        }
    }

    fun setHapticPulseEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHapticPulseEnabled(enabled)
        }
    }

    fun setBackgroundGuardEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBackgroundGuardEnabled(enabled)
            val context = getApplication<Application>()
            if (enabled) {
                ThermalGuardService.start(context)
            } else {
                ThermalGuardService.stop(context)
            }
        }
    }

    fun hasNotificationPermission(): Boolean = notificationManager.hasNotificationPermission()

    fun sendTestAlertNotification(): Boolean {
        return notificationManager.sendTestNotification(
            snapshot = uiState.value.snapshot,
            settings = uiState.value.settings,
        )
    }

    fun recordSampleNow() {
        viewModelScope.launch {
            telemetryRepository.recordSampleNow()
        }
    }

    fun clearHistoryRecords() {
        viewModelScope.launch {
            telemetryRepository.clearHistoryRecords()
        }
    }

    fun clearAlertEvents() {
        viewModelScope.launch {
            telemetryRepository.clearAlertEvents()
        }
    }

    fun setGuestModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setGuestModeEnabled(enabled)
        }
    }

    fun applyCloudPreferences(prefs: CloudAlertPreferences) {
        viewModelScope.launch {
            val unit = runCatching { TemperatureUnit.valueOf(prefs.unit) }
                .getOrDefault(TemperatureUnit.CELSIUS)
            val highC = prefs.highTempThresholdCelsius.toFloat().coerceIn(30f, 55f)
            val critC = prefs.criticalTempThresholdCelsius.toFloat().coerceIn(highC + 1f, 65f)
            val lowPct = prefs.lowBatteryThresholdPercent.toInt().coerceIn(5, 50)
            val chargePct = prefs.chargeLimitPercent.toInt().coerceIn(60, 100)

            settingsRepository.setUnit(unit)
            settingsRepository.setHighTempRule(prefs.highTempEnabled, highC)
            settingsRepository.setCriticalTempRule(prefs.criticalTempEnabled, critC)
            settingsRepository.setLowBatteryRule(prefs.lowBatteryEnabled, lowPct)
            settingsRepository.setChargeLimitRule(prefs.chargeLimitEnabled, chargePct)
            settingsRepository.setHealthFaultAlertEnabled(prefs.healthFaultAlertEnabled)
            settingsRepository.setThermalThrottleAlertEnabled(prefs.thermalThrottleAlertEnabled)
        }
    }

    class Factory(private val app: VoltThermApp) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VoltThermViewModel(
                application = app,
                telemetryRepository = app.telemetryRepository,
                settingsRepository = app.settingsRepository,
                notificationManager = app.notificationManager,
            ) as T
        }
    }
}
