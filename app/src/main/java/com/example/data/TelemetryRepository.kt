package com.example.data

import com.example.telemetry.ActiveAlert
import com.example.telemetry.AlertCategory
import com.example.telemetry.AlertEvaluator
import com.example.telemetry.BatteryAndThermalDataSource
import com.example.telemetry.TelemetrySnapshot
import com.example.telemetry.ThermalNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class LiveSamplePoint(
    val timestampMillis: Long,
    val tempCelsius: Float,
    val batteryPercent: Int,
)

class TelemetryRepository(
    private val dataSource: BatteryAndThermalDataSource,
    private val dao: TelemetryDao,
    private val settingsRepository: AlertSettingsRepository,
    private val notificationManager: ThermalNotificationManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val liveSnapshot: StateFlow<TelemetrySnapshot> = dataSource.snapshot
    val isMonitoring: StateFlow<Boolean> = dataSource.isMonitoring

    private val _liveSeries = MutableStateFlow<List<LiveSamplePoint>>(emptyList())
    val liveSeries: StateFlow<List<LiveSamplePoint>> = _liveSeries.asStateFlow()

    private val _activeAlerts = MutableStateFlow<List<ActiveAlert>>(emptyList())
    val activeAlerts: StateFlow<List<ActiveAlert>> = _activeAlerts.asStateFlow()

    private val _dismissedAlertIds = MutableStateFlow<Set<String>>(emptySet())
    val dismissedAlertIds: StateFlow<Set<String>> = _dismissedAlertIds.asStateFlow()

    private val _sessionMinTempC = MutableStateFlow<Float?>(null)
    val sessionMinTempC: StateFlow<Float?> = _sessionMinTempC.asStateFlow()

    private val _sessionMaxTempC = MutableStateFlow<Float?>(null)
    val sessionMaxTempC: StateFlow<Float?> = _sessionMaxTempC.asStateFlow()

    val savedRecords: Flow<List<TelemetryRecordEntity>> = dao.observeRecentRecords()
    val savedAlertEvents: Flow<List<AlertEventEntity>> = dao.observeAlertEvents()

    private var lastPersistedRecordTime = 0L
    private val lastLoggedAlertTime = mutableMapOf<AlertCategory, Long>()
    private var pipelineStarted = false

    @Synchronized
    fun ensureMonitoringStarted() {
        dataSource.startMonitoring()
        if (pipelineStarted) return
        pipelineStarted = true

        scope.launch {
            combine(
                dataSource.snapshot,
                settingsRepository.settings,
            ) { snapshot, settings ->
                snapshot to settings
            }.collect { (snapshot, settings) ->
                if (!snapshot.hasValidReading) return@collect

                updateRollingSeries(snapshot)
                updateSessionExtrema(snapshot.batteryTempCelsius)

                val evaluated = AlertEvaluator.evaluate(snapshot, settings)
                _activeAlerts.value = evaluated

                // Clear dismissal if an alert category disappears and later re-triggers
                val activeIds = evaluated.map { it.id }.toSet()
                if (_dismissedAlertIds.value.any { it !in activeIds }) {
                    _dismissedAlertIds.value = _dismissedAlertIds.value.intersect(activeIds)
                }

                // Log alert events & dispatch system notifications with cooldown
                val now = snapshot.timestampMillis
                for (alert in evaluated) {
                    notificationManager.notifyAlertIfNeeded(alert, settings)
                    val lastLogged = lastLoggedAlertTime[alert.category] ?: 0L
                    if (now - lastLogged >= 60_000L) {
                        lastLoggedAlertTime[alert.category] = now
                        dao.insertAlertEvent(
                            AlertEventEntity(
                                timestampMillis = alert.triggeredAtMillis,
                                categoryName = alert.category.name,
                                severityName = alert.severity.name,
                                title = alert.title,
                                message = alert.message,
                                valueSnapshot = alert.valueSnapshot,
                            )
                        )
                        dao.trimOldAlertEvents()
                    }
                }

                // Persist periodic telemetry record every 30s
                if (now - lastPersistedRecordTime >= 30_000L) {
                    lastPersistedRecordTime = now
                    persistSnapshot(snapshot)
                }
            }
        }
    }

    fun toggleMonitoring() {
        if (dataSource.isMonitoring.value) {
            dataSource.stopMonitoring()
        } else {
            ensureMonitoringStarted()
        }
    }

    fun refreshNow() {
        dataSource.refreshNow()
    }

    fun dismissAlertBanner(alertId: String) {
        _dismissedAlertIds.value = _dismissedAlertIds.value + alertId
    }

    suspend fun recordSampleNow() {
        val current = dataSource.snapshot.value
        if (current.hasValidReading) {
            lastPersistedRecordTime = System.currentTimeMillis()
            persistSnapshot(current)
        }
    }

    suspend fun clearHistoryRecords() {
        dao.clearAllRecords()
    }

    suspend fun clearAlertEvents() {
        dao.clearAllAlertEvents()
    }

    private suspend fun persistSnapshot(snapshot: TelemetrySnapshot) {
        dao.insertRecord(
            TelemetryRecordEntity(
                timestampMillis = snapshot.timestampMillis,
                tempCelsius = snapshot.batteryTempCelsius,
                batteryPercent = snapshot.batteryLevelPercent,
                voltageMilliVolts = snapshot.voltageMilliVolts,
                currentMilliAmps = snapshot.currentNowMilliAmps,
                healthName = snapshot.health.name,
                chargingStatusName = snapshot.chargingStatus.name,
            )
        )
        dao.trimOldRecords()
    }

    private fun updateRollingSeries(snapshot: TelemetrySnapshot) {
        val current = _liveSeries.value
        val last = current.lastOrNull()
        if (last != null && snapshot.timestampMillis - last.timestampMillis < 1_500L) {
            return
        }
        val next = (current + LiveSamplePoint(
            timestampMillis = snapshot.timestampMillis,
            tempCelsius = snapshot.batteryTempCelsius,
            batteryPercent = snapshot.batteryLevelPercent,
        )).takeLast(45)
        _liveSeries.value = next
    }

    private fun updateSessionExtrema(tempC: Float) {
        val min = _sessionMinTempC.value
        if (min == null || tempC < min) {
            _sessionMinTempC.value = tempC
        }
        val max = _sessionMaxTempC.value
        if (max == null || tempC > max) {
            _sessionMaxTempC.value = tempC
        }
    }
}
