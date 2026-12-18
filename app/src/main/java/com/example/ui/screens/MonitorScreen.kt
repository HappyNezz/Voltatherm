package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.telemetry.PowerSource
import com.example.telemetry.SystemThermalStatus
import com.example.telemetry.TemperatureUnit
import com.example.telemetry.formatChargeEta
import com.example.telemetry.formatCurrent
import com.example.telemetry.formatPowerWatts
import com.example.telemetry.formatTemperature
import com.example.telemetry.formatVoltage
import com.example.ui.VoltThermUiState
import com.example.ui.components.ActiveAlertBannerCard
import com.example.ui.components.LiveThermalSparklineChart
import com.example.ui.components.ThermalArcGauge
import com.example.ui.shareVoltThermApp
import com.example.ui.theme.LocalThermalColors
import java.util.Locale

@Composable
fun MonitorScreen(
    uiState: VoltThermUiState,
    onToggleMonitoring: () -> Unit,
    onRefreshNow: () -> Unit,
    onToggleUnit: () -> Unit,
    onDismissAlert: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snapshot = uiState.snapshot
    val settings = uiState.settings
    val thermalColors = LocalThermalColors.current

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
                MonitorHeaderBar(
                    isMonitoring = uiState.isMonitoring,
                    unit = settings.unit,
                    guardActive = settings.backgroundGuardEnabled,
                    onToggleMonitoring = onToggleMonitoring,
                    onRefreshNow = onRefreshNow,
                    onToggleUnit = onToggleUnit,
                )
            }

            if (uiState.visibleAlerts.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.visibleAlerts.forEach { alert ->
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically(),
                            ) {
                                ActiveAlertBannerCard(
                                    alert = alert,
                                    onDismiss = { onDismissAlert(alert.id) },
                                )
                            }
                        }
                    }
                }
            }

            // Hero Thermal Gauge Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, thermalColors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.battery_temperature_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            SystemThermalChip(
                                status = snapshot.systemThermalStatus,
                                headroom = snapshot.thermalHeadroom,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        ThermalArcGauge(
                            tempCelsius = snapshot.batteryTempCelsius,
                            hasValidReading = snapshot.hasValidReading,
                            unit = settings.unit,
                            warningThresholdC = settings.highTempThresholdCelsius,
                            criticalThresholdC = settings.criticalTempThresholdCelsius,
                            batteryPercent = snapshot.batteryLevelPercent,
                            chargingStatus = snapshot.chargingStatus,
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            val minC = uiState.sessionMinTempC
                            val maxC = uiState.sessionMaxTempC
                            MiniThermalExtrema(
                                label = "SESSION MIN",
                                value = if (minC != null) formatTemperature(minC, settings.unit) else "--",
                                accent = thermalColors.cool,
                            )
                            MiniThermalExtrema(
                                label = "WARN AT",
                                value = formatTemperature(settings.highTempThresholdCelsius, settings.unit),
                                accent = thermalColors.warm,
                            )
                            MiniThermalExtrema(
                                label = "SESSION PEAK",
                                value = if (maxC != null) formatTemperature(maxC, settings.unit) else "--",
                                accent = if (maxC != null && maxC >= settings.highTempThresholdCelsius) {
                                    thermalColors.hot
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                }
            }

            // Live Electrical Telemetry Grid
            item {
                Text(
                    text = stringResource(R.string.live_telemetry_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TelemetryTile(
                            icon = Icons.Rounded.ElectricMeter,
                            label = stringResource(R.string.metric_voltage),
                            value = formatVoltage(snapshot.voltageMilliVolts),
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryTile(
                            icon = Icons.Rounded.Bolt,
                            label = stringResource(R.string.metric_current),
                            value = formatCurrent(snapshot.currentNowMilliAmps),
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryTile(
                            icon = Icons.Rounded.Speed,
                            label = stringResource(R.string.metric_power),
                            value = formatPowerWatts(snapshot.powerWatts),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TelemetryTile(
                            icon = Icons.Rounded.BatteryChargingFull,
                            label = stringResource(R.string.metric_level),
                            value = "${snapshot.batteryLevelPercent}%",
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryTile(
                            icon = Icons.Rounded.Power,
                            label = stringResource(R.string.metric_power_source),
                            value = when (snapshot.powerSource) {
                                PowerSource.BATTERY -> "Battery"
                                PowerSource.AC -> "AC Fast"
                                PowerSource.USB -> "USB"
                                PowerSource.WIRELESS -> "Wireless"
                                PowerSource.DOCK -> "Dock"
                                PowerSource.UNKNOWN -> "--"
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryTile(
                            icon = Icons.Rounded.Schedule,
                            label = stringResource(R.string.metric_charge_eta),
                            value = formatChargeEta(snapshot.chargeTimeRemainingMillis) ?: "--",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Live Sparkline Trend Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, thermalColors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.live_sparkline_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LiveThermalSparklineChart(
                            samples = uiState.liveSeries,
                            unit = settings.unit,
                            warningThresholdCelsius = settings.highTempThresholdCelsius,
                        )
                    }
                }
            }

            // Device Thermal Sensors (Real sysfs nodes if readable)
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
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.thermal_zones_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        if (snapshot.thermalZones.isEmpty()) {
                            Text(
                                text = stringResource(R.string.thermal_zones_unavailable),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                snapshot.thermalZones.forEach { zone ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = zone.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = formatTemperature(zone.celsius, settings.unit),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Share App Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, thermalColors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.share_app_cta),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.share_app_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = { shareVoltThermApp(context) },
                            modifier = Modifier.testTag("monitor_share_app_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MonitorHeaderBar(
    isMonitoring: Boolean,
    unit: TemperatureUnit,
    guardActive: Boolean,
    onToggleMonitoring: () -> Unit,
    onRefreshNow: () -> Unit,
    onToggleUnit: () -> Unit,
) {
    val thermalColors = LocalThermalColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(
                    if (guardActive) R.string.guard_active else R.string.guard_inactive
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (guardActive) thermalColors.optimal else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                onClick = onToggleUnit,
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, thermalColors.cardBorder),
                modifier = Modifier.testTag("unit_toggle_button"),
            ) {
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (unit == TemperatureUnit.CELSIUS) "°C" else "°F",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Surface(
                onClick = onToggleMonitoring,
                shape = MaterialTheme.shapes.small,
                color = if (isMonitoring) {
                    thermalColors.optimal.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    1.dp,
                    if (isMonitoring) thermalColors.optimal.copy(alpha = 0.5f) else thermalColors.cardBorder,
                ),
                modifier = Modifier.testTag("monitoring_toggle_button"),
            ) {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (isMonitoring) thermalColors.optimal else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isMonitoring) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (isMonitoring) thermalColors.optimal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            if (isMonitoring) R.string.live_monitoring_badge else R.string.paused_monitoring_badge
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isMonitoring) thermalColors.optimal else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            IconButton(
                onClick = onRefreshNow,
                modifier = Modifier.testTag("refresh_telemetry_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh sensors",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SystemThermalChip(
    status: SystemThermalStatus,
    headroom: Float?,
) {
    val thermalColors = LocalThermalColors.current
    val (label, color) = when (status) {
        SystemThermalStatus.NONE -> "Nominal" to thermalColors.optimal
        SystemThermalStatus.LIGHT -> "Light Load" to thermalColors.cool
        SystemThermalStatus.MODERATE -> "Moderate" to thermalColors.warm
        SystemThermalStatus.SEVERE -> "Throttling" to thermalColors.hot
        SystemThermalStatus.CRITICAL,
        SystemThermalStatus.EMERGENCY,
        SystemThermalStatus.SHUTDOWN -> "Critical" to thermalColors.critical
        SystemThermalStatus.UNSUPPORTED -> "Battery Sensor" to MaterialTheme.colorScheme.onSurfaceVariant
    }

    val suffix = headroom?.let {
        String.format(Locale.US, " • %.0f%%", (it * 100f).coerceIn(0f, 150f))
    }.orEmpty()

    Surface(
        shape = MaterialTheme.shapes.small,
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
    ) {
        Text(
            text = "$label$suffix",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun MiniThermalExtrema(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = accent,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun TelemetryTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val thermalColors = LocalThermalColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, thermalColors.cardBorder),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
