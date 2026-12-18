package com.example.telemetry

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class TemperatureUnit {
    CELSIUS,
    FAHRENHEIT,
}

enum class ThermalSeverity {
    COOL,
    OPTIMAL,
    WARM,
    HOT,
    CRITICAL,
}

enum class BatteryHealthState {
    GOOD,
    OVERHEAT,
    DEAD,
    OVER_VOLTAGE,
    COLD,
    UNSPECIFIED_FAILURE,
    UNKNOWN,
}

enum class ChargingStatus {
    CHARGING,
    DISCHARGING,
    FULL,
    NOT_CHARGING,
    UNKNOWN,
}

enum class PowerSource {
    BATTERY,
    AC,
    USB,
    WIRELESS,
    DOCK,
    UNKNOWN,
}

enum class SystemThermalStatus {
    NONE,
    LIGHT,
    MODERATE,
    SEVERE,
    CRITICAL,
    EMERGENCY,
    SHUTDOWN,
    UNSUPPORTED,
}

data class ThermalZoneReading(
    val name: String,
    val celsius: Float,
)

data class TelemetrySnapshot(
    val timestampMillis: Long = System.currentTimeMillis(),
    val batteryTempCelsius: Float = 0f,
    val batteryLevelPercent: Int = 0,
    val voltageMilliVolts: Int = 0,
    val currentNowMilliAmps: Int? = null,
    val currentAvgMilliAmps: Int? = null,
    val chargeCounterMicroAh: Long? = null,
    val energyCounterNwh: Long? = null,
    val chargeTimeRemainingMillis: Long? = null,
    val health: BatteryHealthState = BatteryHealthState.UNKNOWN,
    val chargingStatus: ChargingStatus = ChargingStatus.UNKNOWN,
    val powerSource: PowerSource = PowerSource.UNKNOWN,
    val technology: String = "",
    val cycleCount: Int? = null,
    val systemThermalStatus: SystemThermalStatus = SystemThermalStatus.UNSUPPORTED,
    val thermalHeadroom: Float? = null,
    val thermalZones: List<ThermalZoneReading> = emptyList(),
    val hasValidReading: Boolean = false,
) {
    val voltageVolts: Float
        get() = voltageMilliVolts / 1000f

    val powerWatts: Float?
        get() {
            val ma = currentNowMilliAmps ?: return null
            if (voltageMilliVolts <= 0) return null
            return (voltageMilliVolts / 1000f) * (abs(ma) / 1000f)
        }

    fun thermalSeverity(
        warningThresholdCelsius: Float = 40f,
        criticalThresholdCelsius: Float = 45f,
    ): ThermalSeverity {
        return when {
            batteryTempCelsius >= criticalThresholdCelsius -> ThermalSeverity.CRITICAL
            batteryTempCelsius >= warningThresholdCelsius -> ThermalSeverity.HOT
            batteryTempCelsius >= 35.5f -> ThermalSeverity.WARM
            batteryTempCelsius >= 20f -> ThermalSeverity.OPTIMAL
            else -> ThermalSeverity.COOL
        }
    }

    fun diagnosticScore(): Int {
        var score = when (health) {
            BatteryHealthState.GOOD -> 96
            BatteryHealthState.COLD -> 74
            BatteryHealthState.OVERHEAT -> 45
            BatteryHealthState.OVER_VOLTAGE -> 40
            BatteryHealthState.UNSPECIFIED_FAILURE -> 32
            BatteryHealthState.DEAD -> 15
            BatteryHealthState.UNKNOWN -> 70
        }
        if (batteryTempCelsius >= 45f) score -= 22
        else if (batteryTempCelsius >= 40f) score -= 12
        else if (batteryTempCelsius >= 37f) score -= 5

        if (voltageMilliVolts > 4550 || (voltageMilliVolts in 1..3100)) {
            score -= 10
        }

        when (systemThermalStatus) {
            SystemThermalStatus.SEVERE -> score -= 10
            SystemThermalStatus.CRITICAL,
            SystemThermalStatus.EMERGENCY,
            SystemThermalStatus.SHUTDOWN -> score -= 20
            else -> Unit
        }

        cycleCount?.let { cycles ->
            if (cycles > 800) score -= 15
            else if (cycles > 500) score -= 8
            else if (cycles > 300) score -= 3
        }

        return score.coerceIn(0, 100)
    }
}

fun celsiusToDisplay(celsius: Float, unit: TemperatureUnit): Float {
    return when (unit) {
        TemperatureUnit.CELSIUS -> celsius
        TemperatureUnit.FAHRENHEIT -> celsius * 9f / 5f + 32f
    }
}

fun displayToCelsius(value: Float, unit: TemperatureUnit): Float {
    return when (unit) {
        TemperatureUnit.CELSIUS -> value
        TemperatureUnit.FAHRENHEIT -> (value - 32f) * 5f / 9f
    }
}

fun formatTemperature(celsius: Float, unit: TemperatureUnit, includeUnit: Boolean = true): String {
    val converted = celsiusToDisplay(celsius, unit)
    val valueStr = String.format(Locale.US, "%.1f", converted)
    return if (includeUnit) {
        val suffix = if (unit == TemperatureUnit.CELSIUS) "°C" else "°F"
        "$valueStr$suffix"
    } else {
        valueStr
    }
}

fun formatChargeEta(millis: Long?): String? {
    if (millis == null || millis <= 0L) return null
    val totalMinutes = (millis / 60_000L).toInt().coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

fun formatVoltage(milliVolts: Int): String {
    if (milliVolts <= 0) return "--"
    return String.format(Locale.US, "%.2f V", milliVolts / 1000f)
}

fun formatCurrent(milliAmps: Int?): String {
    if (milliAmps == null) return "--"
    val sign = if (milliAmps > 0) "+" else ""
    return "$sign$milliAmps mA"
}

fun formatPowerWatts(watts: Float?): String {
    if (watts == null) return "--"
    return String.format(Locale.US, "%.1f W", watts)
}

fun formatMah(microAh: Long?): String {
    if (microAh == null || microAh <= 0L) return "--"
    val mah = (microAh / 1000.0).roundToInt()
    return "$mah mAh"
}
