package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.telemetry.BatteryHealthState
import com.example.telemetry.ChargingStatus
import com.example.telemetry.TelemetrySnapshot
import com.example.telemetry.TemperatureUnit
import com.example.telemetry.formatCurrent
import com.example.telemetry.formatMah
import com.example.telemetry.formatTemperature
import com.example.telemetry.formatVoltage
import com.example.ui.VoltThermUiState
import com.example.ui.components.DiagnosticScoreRing
import com.example.ui.theme.LocalThermalColors

@Composable
fun HealthScreen(
    uiState: VoltThermUiState,
    modifier: Modifier = Modifier,
) {
    val snapshot = uiState.snapshot
    val settings = uiState.settings
    val thermalColors = LocalThermalColors.current
    val score = snapshot.diagnosticScore()
    val isGood = snapshot.health == BatteryHealthState.GOOD

    val healthStatusText = when (snapshot.health) {
        BatteryHealthState.GOOD -> "Good"
        BatteryHealthState.OVERHEAT -> "Overheat"
        BatteryHealthState.DEAD -> "Dead"
        BatteryHealthState.OVER_VOLTAGE -> "Over-Voltage"
        BatteryHealthState.COLD -> "Cold"
        BatteryHealthState.UNSPECIFIED_FAILURE -> "Hardware Fault"
        BatteryHealthState.UNKNOWN -> "Reading..."
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.battery_health_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Diagnostic Condition Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, thermalColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("battery_health_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DiagnosticScoreRing(
                            score = score,
                            statusLabel = healthStatusText.uppercase(),
                            isHealthy = isGood,
                        )
                        Spacer(modifier = Modifier.width(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.health_score_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isGood) {
                                    "Cell voltage & thermal profile look healthy."
                                } else {
                                    "Android BatteryManager flagged: $healthStatusText."
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Live temp ${
                                    if (snapshot.hasValidReading) {
                                        formatTemperature(snapshot.batteryTempCelsius, settings.unit)
                                    } else {
                                        "--"
                                    }
                                } • ${formatVoltage(snapshot.voltageMilliVolts)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Cell & Hardware Specs
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, thermalColors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.HealthAndSafety,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.hardware_specs_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        SpecRow(
                            label = stringResource(R.string.spec_health_status),
                            value = healthStatusText,
                            valueColor = if (isGood) thermalColors.optimal else thermalColors.hot,
                        )
                        SpecDivider()
                        SpecRow(
                            label = stringResource(R.string.spec_technology),
                            value = snapshot.technology.ifBlank { stringResource(R.string.not_reported) },
                        )
                        SpecDivider()
                        SpecRow(
                            label = stringResource(R.string.spec_charge_counter),
                            value = formatMah(snapshot.chargeCounterMicroAh),
                        )
                        SpecDivider()
                        SpecRow(
                            label = stringResource(R.string.spec_avg_current),
                            value = formatCurrent(snapshot.currentAvgMilliAmps),
                        )
                        SpecDivider()
                        SpecRow(
                            label = stringResource(R.string.spec_cycle_count),
                            value = snapshot.cycleCount?.toString() ?: stringResource(R.string.not_reported),
                        )
                        SpecDivider()
                        SpecRow(
                            label = stringResource(R.string.spec_charging_status),
                            value = snapshot.chargingStatus.name
                                .lowercase()
                                .replace('_', ' ')
                                .replaceFirstChar { it.uppercase() },
                        )
                        SpecDivider()
                        SpecRow(
                            label = stringResource(R.string.spec_peak_temp_today),
                            value = uiState.sessionMaxTempC?.let {
                                formatTemperature(it, settings.unit)
                            } ?: "--",
                        )
                        SpecDivider()
                        SpecRow(
                            label = stringResource(R.string.spec_min_temp_today),
                            value = uiState.sessionMinTempC?.let {
                                formatTemperature(it, settings.unit)
                            } ?: "--",
                        )
                    }
                }
            }

            // Thermal & Longevity Guidance
            item {
                Text(
                    text = stringResource(R.string.care_recommendations_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            item {
                val advice = buildGuidanceItems(snapshot, settings.unit, settings.highTempThresholdCelsius)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    advice.forEach { tip ->
                        GuidanceCard(
                            icon = tip.icon,
                            title = tip.title,
                            body = tip.body,
                            accent = tip.accent,
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SpecRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SpecDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        thickness = 1.dp,
    )
}

private data class GuidanceTip(
    val icon: ImageVector,
    val title: String,
    val body: String,
    val accent: Color,
)

@Composable
private fun buildGuidanceItems(
    snapshot: TelemetrySnapshot,
    unit: TemperatureUnit,
    warnThresholdC: Float,
): List<GuidanceTip> {
    val thermalColors = LocalThermalColors.current
    val list = mutableListOf<GuidanceTip>()

    if (snapshot.hasValidReading && snapshot.batteryTempCelsius >= warnThresholdC) {
        list += GuidanceTip(
            icon = Icons.Rounded.Thermostat,
            title = "Elevated Heat Detected (${formatTemperature(snapshot.batteryTempCelsius, unit)})",
            body = "Sustained temperatures above ${formatTemperature(warnThresholdC, unit)} accelerate lithium-ion wear. Pause fast charging or remove thick cases until cooled.",
            accent = thermalColors.hot,
        )
    } else if (snapshot.hasValidReading && snapshot.batteryTempCelsius < 10f) {
        list += GuidanceTip(
            icon = Icons.Rounded.AcUnit,
            title = "Cold Cell Condition",
            body = "Charging a lithium-ion battery below 10°C increases internal impedance. Let the phone warm naturally before fast charging.",
            accent = thermalColors.cool,
        )
    } else {
        list += GuidanceTip(
            icon = Icons.Rounded.CheckCircleOutline,
            title = "Healthy Thermal Envelope",
            body = "Your battery is operating inside the ideal 20°C–35°C range where chemical degradation stays minimal.",
            accent = thermalColors.optimal,
        )
    }

    if (snapshot.chargingStatus == ChargingStatus.CHARGING && snapshot.batteryLevelPercent >= 80) {
        list += GuidanceTip(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Approaching Full Voltage",
            body = "Unplugging around 80%–85% during daily top-ups reduces high-voltage cathode stress and extends total cycle lifespan.",
            accent = MaterialTheme.colorScheme.primary,
        )
    } else if (snapshot.health != BatteryHealthState.GOOD && snapshot.health != BatteryHealthState.UNKNOWN) {
        list += GuidanceTip(
            icon = Icons.Rounded.BatteryAlert,
            title = "Inspect Charger & Cable",
            body = "BatteryManager reported ${snapshot.health.name.lowercase().replace('_', ' ')}. Try a certified USB-PD adapter and monitor voltage stability.",
            accent = thermalColors.critical,
        )
    } else {
        list += GuidanceTip(
            icon = Icons.Rounded.Shield,
            title = "Enable Charge Limit Alerts",
            body = "Turn on the 80% charge reminder and Background Live Guard in the Alerts tab for automated thermal protection.",
            accent = MaterialTheme.colorScheme.primary,
        )
    }

    return list
}

@Composable
private fun GuidanceCard(
    icon: ImageVector,
    title: String,
    body: String,
    accent: Color,
) {
    val thermalColors = LocalThermalColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, thermalColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = accent.copy(alpha = 0.14f),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
