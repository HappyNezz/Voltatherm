package com.example.telemetry

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class BatteryAndThermalDataSource(context: Context) {
    private val appContext = context.applicationContext
    private val batteryManager =
        appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val powerManager =
        appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _snapshot = MutableStateFlow(TelemetrySnapshot())
    val snapshot: StateFlow<TelemetrySnapshot> = _snapshot.asStateFlow()

    private val _isMonitoring = MutableStateFlow(false)
    val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

    private var lastBatteryIntent: Intent? = null
    private var pollingJob: Job? = null
    private var receiverRegistered = false
    private var thermalListenerRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                lastBatteryIntent = intent
                scope.launch {
                    emitUpdatedSnapshot(intent)
                }
            }
        }
    }

    private val thermalStatusListener: PowerManager.OnThermalStatusChangedListener? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            PowerManager.OnThermalStatusChangedListener {
                scope.launch {
                    emitUpdatedSnapshot(lastBatteryIntent)
                }
            }
        } else {
            null
        }

    @Synchronized
    fun startMonitoring() {
        if (_isMonitoring.value) return
        _isMonitoring.value = true

        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = ContextCompat.registerReceiver(
            appContext,
            batteryReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
        if (sticky != null) {
            lastBatteryIntent = sticky
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !thermalListenerRegistered) {
            thermalStatusListener?.let { listener ->
                runCatching {
                    powerManager?.addThermalStatusListener(appContext.mainExecutor, listener)
                    thermalListenerRegistered = true
                }
            }
        }

        pollingJob?.cancel()
        pollingJob = scope.launch {
            while (isActive && _isMonitoring.value) {
                val intent = lastBatteryIntent ?: runCatching {
                    ContextCompat.registerReceiver(
                        appContext,
                        null,
                        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                        ContextCompat.RECEIVER_NOT_EXPORTED,
                    )
                }.getOrNull()
                if (intent != null) {
                    lastBatteryIntent = intent
                }
                emitUpdatedSnapshot(intent)
                delay(2_000L)
            }
        }
    }

    @Synchronized
    fun stopMonitoring() {
        if (!_isMonitoring.value) return
        _isMonitoring.value = false
        pollingJob?.cancel()
        pollingJob = null

        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(batteryReceiver) }
            receiverRegistered = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListenerRegistered) {
            thermalStatusListener?.let { listener ->
                runCatching { powerManager?.removeThermalStatusListener(listener) }
            }
            thermalListenerRegistered = false
        }
    }

    fun refreshNow() {
        scope.launch {
            val sticky = runCatching {
                ContextCompat.registerReceiver(
                    appContext,
                    null,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }.getOrNull()
            if (sticky != null) {
                lastBatteryIntent = sticky
            }
            emitUpdatedSnapshot(lastBatteryIntent)
        }
    }

    private fun emitUpdatedSnapshot(intent: Intent?) {
        val parsed = buildSnapshot(intent)
        _snapshot.value = parsed
    }

    private fun buildSnapshot(intent: Intent?): TelemetrySnapshot {
        val now = System.currentTimeMillis()
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..100 } ?: 0
        }

        val batteryTempCelsius = if (tempTenths != null && tempTenths != Int.MIN_VALUE) {
            tempTenths / 10f
        } else {
            0f
        }

        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() }
            ?: "Li-ion"

        val health = mapHealth(intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN))
        val status = mapChargingStatus(intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN))
        val powerSource = mapPowerSource(intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0))

        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
        } else {
            null
        }

        val currentNowMa = batteryManager
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Int.MIN_VALUE }
            ?.let { raw -> normalizeMicroAmpsToMilliAmps(raw) }

        val currentAvgMa = batteryManager
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
            ?.takeIf { it != Int.MIN_VALUE }
            ?.let { raw -> normalizeMicroAmpsToMilliAmps(raw) }

        val chargeCounter = batteryManager
            ?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?.takeIf { it > 0L && it != Long.MIN_VALUE }

        val energyCounter = batteryManager
            ?.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
            ?.takeIf { it > 0L && it != Long.MIN_VALUE }

        val chargeTimeRemaining = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            status == ChargingStatus.CHARGING
        ) {
            runCatching { batteryManager?.computeChargeTimeRemaining() }
                .getOrNull()
                ?.takeIf { it > 0L }
        } else {
            null
        }

        val systemThermal = readSystemThermalStatus()
        val thermalHeadroom = readThermalHeadroom()
        val zones = readThermalZones()

        return TelemetrySnapshot(
            timestampMillis = now,
            batteryTempCelsius = batteryTempCelsius,
            batteryLevelPercent = percent,
            voltageMilliVolts = voltage,
            currentNowMilliAmps = currentNowMa,
            currentAvgMilliAmps = currentAvgMa,
            chargeCounterMicroAh = chargeCounter,
            energyCounterNwh = energyCounter,
            chargeTimeRemainingMillis = chargeTimeRemaining,
            health = health,
            chargingStatus = status,
            powerSource = powerSource,
            technology = technology,
            cycleCount = cycleCount,
            systemThermalStatus = systemThermal,
            thermalHeadroom = thermalHeadroom,
            thermalZones = zones,
            hasValidReading = intent != null && tempTenths != Int.MIN_VALUE,
        )
    }

    private fun normalizeMicroAmpsToMilliAmps(raw: Int): Int {
        // Android BatteryManager documents microamperes, though rare devices report milliamperes.
        return if (kotlin.math.abs(raw) >= 10_000) raw / 1000 else raw
    }

    private fun readSystemThermalStatus(): SystemThermalStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return SystemThermalStatus.UNSUPPORTED
        }
        return runCatching {
            when (powerManager?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> SystemThermalStatus.NONE
                PowerManager.THERMAL_STATUS_LIGHT -> SystemThermalStatus.LIGHT
                PowerManager.THERMAL_STATUS_MODERATE -> SystemThermalStatus.MODERATE
                PowerManager.THERMAL_STATUS_SEVERE -> SystemThermalStatus.SEVERE
                PowerManager.THERMAL_STATUS_CRITICAL -> SystemThermalStatus.CRITICAL
                PowerManager.THERMAL_STATUS_EMERGENCY -> SystemThermalStatus.EMERGENCY
                PowerManager.THERMAL_STATUS_SHUTDOWN -> SystemThermalStatus.SHUTDOWN
                else -> SystemThermalStatus.UNSUPPORTED
            }
        }.getOrDefault(SystemThermalStatus.UNSUPPORTED)
    }

    private fun readThermalHeadroom(): Float? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val headroom = powerManager?.getThermalHeadroom(10)
            if (headroom == null || headroom.isNaN() || headroom.isInfinite() || headroom < 0f) {
                null
            } else {
                headroom
            }
        }.getOrNull()
    }

    private fun readThermalZones(): List<ThermalZoneReading> {
        val result = mutableListOf<ThermalZoneReading>()
        val thermalDir = File("/sys/class/thermal")
        val zones = runCatching {
            thermalDir.listFiles { file -> file.name.startsWith("thermal_zone") }
        }.getOrNull() ?: return emptyList()

        for (zoneDir in zones.sortedBy { it.name }) {
            if (result.size >= 8) break
            val tempRaw = runCatching {
                File(zoneDir, "temp").readText().trim().toFloatOrNull()
            }.getOrNull() ?: continue

            val celsius = if (kotlin.math.abs(tempRaw) > 1000f) tempRaw / 1000f else tempRaw
            if (celsius !in -20f..125f) continue

            val rawType = runCatching {
                File(zoneDir, "type").readText().trim()
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: zoneDir.name

            result += ThermalZoneReading(
                name = formatZoneLabel(rawType),
                celsius = celsius,
            )
        }
        return result
    }

    private fun formatZoneLabel(raw: String): String {
        return raw
            .replace('_', ' ')
            .replace('-', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.replaceFirstChar { c -> c.uppercaseChar() }
            }
    }

    private fun mapHealth(code: Int?): BatteryHealthState = when (code) {
        BatteryManager.BATTERY_HEALTH_GOOD -> BatteryHealthState.GOOD
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> BatteryHealthState.OVERHEAT
        BatteryManager.BATTERY_HEALTH_DEAD -> BatteryHealthState.DEAD
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> BatteryHealthState.OVER_VOLTAGE
        BatteryManager.BATTERY_HEALTH_COLD -> BatteryHealthState.COLD
        BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> BatteryHealthState.UNSPECIFIED_FAILURE
        else -> BatteryHealthState.UNKNOWN
    }

    private fun mapChargingStatus(code: Int?): ChargingStatus = when (code) {
        BatteryManager.BATTERY_STATUS_CHARGING -> ChargingStatus.CHARGING
        BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargingStatus.DISCHARGING
        BatteryManager.BATTERY_STATUS_FULL -> ChargingStatus.FULL
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargingStatus.NOT_CHARGING
        else -> ChargingStatus.UNKNOWN
    }

    private fun mapPowerSource(code: Int?): PowerSource = when (code) {
        BatteryManager.BATTERY_PLUGGED_AC -> PowerSource.AC
        BatteryManager.BATTERY_PLUGGED_USB -> PowerSource.USB
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> PowerSource.WIRELESS
        BatteryManager.BATTERY_PLUGGED_DOCK -> PowerSource.DOCK
        0 -> PowerSource.BATTERY
        else -> PowerSource.UNKNOWN
    }
}
