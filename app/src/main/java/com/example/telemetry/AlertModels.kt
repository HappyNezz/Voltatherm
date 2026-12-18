package com.example.telemetry

enum class AlertCategory {
    HIGH_TEMPERATURE,
    CRITICAL_TEMPERATURE,
    BATTERY_HEALTH_FAULT,
    THERMAL_THROTTLING,
    LOW_BATTERY,
    CHARGE_TARGET_REACHED,
}

enum class AlertSeverity {
    INFO,
    WARNING,
    CRITICAL,
}

data class ActiveAlert(
    val id: String,
    val category: AlertCategory,
    val severity: AlertSeverity,
    val title: String,
    val message: String,
    val triggeredAtMillis: Long,
    val valueSnapshot: String,
)

data class AlertSettings(
    val unit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val highTempEnabled: Boolean = true,
    val highTempThresholdCelsius: Float = 40.0f,
    val criticalTempEnabled: Boolean = true,
    val criticalTempThresholdCelsius: Float = 45.0f,
    val lowBatteryEnabled: Boolean = true,
    val lowBatteryThresholdPercent: Int = 20,
    val chargeLimitEnabled: Boolean = false,
    val chargeLimitPercent: Int = 80,
    val healthFaultAlertEnabled: Boolean = true,
    val thermalThrottleAlertEnabled: Boolean = true,
    val systemNotificationsEnabled: Boolean = true,
    val hapticPulseEnabled: Boolean = true,
    val backgroundGuardEnabled: Boolean = false,
    val guestModeEnabled: Boolean = false,
)

object AlertEvaluator {
    fun evaluate(snapshot: TelemetrySnapshot, settings: AlertSettings): List<ActiveAlert> {
        if (!snapshot.hasValidReading) return emptyList()

        val alerts = mutableListOf<ActiveAlert>()
        val formattedTemp = formatTemperature(snapshot.batteryTempCelsius, settings.unit)
        val now = snapshot.timestampMillis

        if (settings.criticalTempEnabled &&
            snapshot.batteryTempCelsius >= settings.criticalTempThresholdCelsius
        ) {
            alerts += ActiveAlert(
                id = AlertCategory.CRITICAL_TEMPERATURE.name,
                category = AlertCategory.CRITICAL_TEMPERATURE,
                severity = AlertSeverity.CRITICAL,
                title = "Critical Overheat Detected",
                message = "Battery temperature reached $formattedTemp (limit ${formatTemperature(settings.criticalTempThresholdCelsius, settings.unit)}). Unplug charger and close heavy apps.",
                triggeredAtMillis = now,
                valueSnapshot = formattedTemp,
            )
        } else if (settings.highTempEnabled &&
            snapshot.batteryTempCelsius >= settings.highTempThresholdCelsius
        ) {
            alerts += ActiveAlert(
                id = AlertCategory.HIGH_TEMPERATURE.name,
                category = AlertCategory.HIGH_TEMPERATURE,
                severity = AlertSeverity.WARNING,
                title = "High Battery Temperature",
                message = "Battery warmed to $formattedTemp (warning set at ${formatTemperature(settings.highTempThresholdCelsius, settings.unit)}).",
                triggeredAtMillis = now,
                valueSnapshot = formattedTemp,
            )
        }

        if (settings.healthFaultAlertEnabled &&
            snapshot.health != BatteryHealthState.GOOD &&
            snapshot.health != BatteryHealthState.UNKNOWN
        ) {
            val faultLabel = when (snapshot.health) {
                BatteryHealthState.OVERHEAT -> "Battery Overheat Fault"
                BatteryHealthState.OVER_VOLTAGE -> "Over-Voltage Detected"
                BatteryHealthState.DEAD -> "Battery Cell Degraded / Dead"
                BatteryHealthState.COLD -> "Battery Temperature Too Cold"
                BatteryHealthState.UNSPECIFIED_FAILURE -> "Battery Hardware Failure"
                else -> "Battery Health Issue"
            }
            alerts += ActiveAlert(
                id = AlertCategory.BATTERY_HEALTH_FAULT.name,
                category = AlertCategory.BATTERY_HEALTH_FAULT,
                severity = AlertSeverity.CRITICAL,
                title = faultLabel,
                message = "Android BatteryManager reported ${snapshot.health.name.lowercase().replace('_', ' ')} at ${formatVoltage(snapshot.voltageMilliVolts)}.",
                triggeredAtMillis = now,
                valueSnapshot = formatVoltage(snapshot.voltageMilliVolts),
            )
        }

        if (settings.thermalThrottleAlertEnabled &&
            snapshot.systemThermalStatus in setOf(
                SystemThermalStatus.SEVERE,
                SystemThermalStatus.CRITICAL,
                SystemThermalStatus.EMERGENCY,
                SystemThermalStatus.SHUTDOWN,
            )
        ) {
            alerts += ActiveAlert(
                id = AlertCategory.THERMAL_THROTTLING.name,
                category = AlertCategory.THERMAL_THROTTLING,
                severity = if (snapshot.systemThermalStatus == SystemThermalStatus.SEVERE) {
                    AlertSeverity.WARNING
                } else {
                    AlertSeverity.CRITICAL
                },
                title = "Thermal Throttling Active",
                message = "System thermal status is ${snapshot.systemThermalStatus.name.lowercase()}. Performance may be reduced to cool down.",
                triggeredAtMillis = now,
                valueSnapshot = snapshot.systemThermalStatus.name,
            )
        }

        if (settings.lowBatteryEnabled &&
            snapshot.batteryLevelPercent in 1..settings.lowBatteryThresholdPercent &&
            snapshot.chargingStatus != ChargingStatus.CHARGING &&
            snapshot.chargingStatus != ChargingStatus.FULL
        ) {
            alerts += ActiveAlert(
                id = AlertCategory.LOW_BATTERY.name,
                category = AlertCategory.LOW_BATTERY,
                severity = AlertSeverity.WARNING,
                title = "Low Battery Level",
                message = "Battery is at ${snapshot.batteryLevelPercent}% (below ${settings.lowBatteryThresholdPercent}% threshold).",
                triggeredAtMillis = now,
                valueSnapshot = "${snapshot.batteryLevelPercent}%",
            )
        }

        if (settings.chargeLimitEnabled &&
            snapshot.chargingStatus == ChargingStatus.CHARGING &&
            snapshot.batteryLevelPercent >= settings.chargeLimitPercent
        ) {
            alerts += ActiveAlert(
                id = AlertCategory.CHARGE_TARGET_REACHED.name,
                category = AlertCategory.CHARGE_TARGET_REACHED,
                severity = AlertSeverity.INFO,
                title = "Charge Target Reached",
                message = "Battery reached ${snapshot.batteryLevelPercent}% (target ${settings.chargeLimitPercent}%). Unplugging early helps preserve cell longevity.",
                triggeredAtMillis = now,
                valueSnapshot = "${snapshot.batteryLevelPercent}%",
            )
        }

        return alerts
    }
}
