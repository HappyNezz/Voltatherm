package com.example

import com.example.telemetry.AlertCategory
import com.example.telemetry.AlertEvaluator
import com.example.telemetry.AlertSettings
import com.example.telemetry.BatteryHealthState
import com.example.telemetry.ChargingStatus
import com.example.telemetry.SystemThermalStatus
import com.example.telemetry.TelemetrySnapshot
import com.example.telemetry.TemperatureUnit
import com.example.telemetry.ThermalSeverity
import com.example.telemetry.celsiusToDisplay
import com.example.telemetry.displayToCelsius
import com.example.telemetry.formatChargeEta
import com.example.telemetry.formatTemperature
import com.example.telemetry.formatVoltage
import com.example.ui.components.AiBlock
import com.example.ui.components.parseAiResponseBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoltThermUnitTest {

    @Test
    fun alertEvaluatorTriggersCriticalOverheatAndHealthFault() {
        val snapshot = TelemetrySnapshot(
            batteryTempCelsius = 46.5f,
            batteryLevelPercent = 55,
            voltageMilliVolts = 4210,
            health = BatteryHealthState.OVERHEAT,
            chargingStatus = ChargingStatus.CHARGING,
            systemThermalStatus = SystemThermalStatus.SEVERE,
            hasValidReading = true,
        )
        val settings = AlertSettings(
            highTempEnabled = true,
            highTempThresholdCelsius = 40f,
            criticalTempEnabled = true,
            criticalTempThresholdCelsius = 45f,
            healthFaultAlertEnabled = true,
            thermalThrottleAlertEnabled = true,
        )

        val alerts = AlertEvaluator.evaluate(snapshot, settings)
        val categories = alerts.map { it.category }.toSet()

        assertTrue(AlertCategory.CRITICAL_TEMPERATURE in categories)
        assertTrue(AlertCategory.BATTERY_HEALTH_FAULT in categories)
        assertTrue(AlertCategory.THERMAL_THROTTLING in categories)
    }

    @Test
    fun alertEvaluatorTriggersChargeTargetAndLowBatteryAccurately() {
        val settings = AlertSettings(
            lowBatteryEnabled = true,
            lowBatteryThresholdPercent = 20,
            chargeLimitEnabled = true,
            chargeLimitPercent = 80,
        )

        val dischargingLow = TelemetrySnapshot(
            batteryTempCelsius = 30f,
            batteryLevelPercent = 18,
            chargingStatus = ChargingStatus.DISCHARGING,
            health = BatteryHealthState.GOOD,
            hasValidReading = true,
        )
        val lowAlerts = AlertEvaluator.evaluate(dischargingLow, settings)
        assertEquals(listOf(AlertCategory.LOW_BATTERY), lowAlerts.map { it.category })

        val chargingLimit = TelemetrySnapshot(
            batteryTempCelsius = 32f,
            batteryLevelPercent = 82,
            chargingStatus = ChargingStatus.CHARGING,
            health = BatteryHealthState.GOOD,
            hasValidReading = true,
        )
        val chargeAlerts = AlertEvaluator.evaluate(chargingLimit, settings)
        assertEquals(listOf(AlertCategory.CHARGE_TARGET_REACHED), chargeAlerts.map { it.category })
    }

    @Test
    fun temperatureConversionsAndDiagnosticScoringAreConsistent() {
        assertEquals(104.0f, celsiusToDisplay(40f, TemperatureUnit.FAHRENHEIT), 0.01f)
        assertEquals(40.0f, displayToCelsius(104f, TemperatureUnit.FAHRENHEIT), 0.01f)
        assertEquals("35.5°C", formatTemperature(35.5f, TemperatureUnit.CELSIUS))
        assertEquals("95.9°F", formatTemperature(35.5f, TemperatureUnit.FAHRENHEIT))
        assertEquals("4.21 V", formatVoltage(4210))
        assertEquals("1h 15m", formatChargeEta(75 * 60_000L))

        val healthy = TelemetrySnapshot(
            batteryTempCelsius = 31f,
            voltageMilliVolts = 4150,
            health = BatteryHealthState.GOOD,
            systemThermalStatus = SystemThermalStatus.NONE,
            hasValidReading = true,
        )
        assertEquals(ThermalSeverity.OPTIMAL, healthy.thermalSeverity())
        assertTrue(healthy.diagnosticScore() >= 90)
    }

    @Test
    fun aiResponseParserArrangesHeadingsBulletsAndRemovesBlankSpacing() {
        val raw = """
            ### Summary:

            - Battery temperature is optimal at 31.0°C.


            **Key Readings:**
            * Current draw is steady.

            1. Unplug once charged.

            2. Keep airflow clear.
        """.trimIndent()

        val blocks = parseAiResponseBlocks(raw)
        assertEquals(6, blocks.size)
        assertTrue(blocks[0] is AiBlock.Heading)
        assertEquals("Summary:", (blocks[0] as AiBlock.Heading).text)
        assertTrue(blocks[1] is AiBlock.Bullet)
        assertTrue(blocks[2] is AiBlock.Heading)
        assertEquals("Key Readings:", (blocks[2] as AiBlock.Heading).text)
        assertTrue(blocks[3] is AiBlock.Bullet)
        assertTrue(blocks[4] is AiBlock.Numbered)
        assertEquals("1", (blocks[4] as AiBlock.Numbered).indexLabel)
        assertTrue(blocks[5] is AiBlock.Numbered)
        assertEquals("2", (blocks[5] as AiBlock.Numbered).indexLabel)
    }
}
