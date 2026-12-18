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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Addchart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AlertEventEntity
import com.example.data.TelemetryRecordEntity
import com.example.telemetry.AlertSeverity
import com.example.telemetry.TemperatureUnit
import com.example.telemetry.formatCurrent
import com.example.telemetry.formatTemperature
import com.example.telemetry.formatVoltage
import com.example.ui.VoltThermUiState
import com.example.ui.theme.LocalThermalColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    uiState: VoltThermUiState,
    onRecordSampleNow: () -> Unit,
    onClearRecords: () -> Unit,
    onClearAlerts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val settings = uiState.settings
    val thermalColors = LocalThermalColors.current
    val timeFormatter = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            if (selectedTab == 0) onClearRecords() else onClearAlerts()
                        },
                        modifier = Modifier.testTag("history_clear_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = stringResource(R.string.history_clear_action))
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.weight(1f),
                    ) {
                        SegmentedButton(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("history_tab_readings"),
                        ) {
                            Text(stringResource(R.string.history_tab_readings))
                        }
                        SegmentedButton(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("history_tab_alerts"),
                        ) {
                            Text("${stringResource(R.string.history_tab_alerts)} (${uiState.savedAlertEvents.size})")
                        }
                    }

                    if (selectedTab == 0) {
                        FilledTonalButton(
                            onClick = onRecordSampleNow,
                            modifier = Modifier.testTag("sample_now_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Addchart,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.history_record_now))
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                if (uiState.savedRecords.isEmpty()) {
                    item {
                        EmptyHistoryState(
                            icon = Icons.Rounded.Timeline,
                            message = stringResource(R.string.history_empty_readings),
                            actionLabel = stringResource(R.string.history_record_now),
                            onAction = onRecordSampleNow,
                        )
                    }
                } else {
                    item {
                        val temps = uiState.savedRecords.map { it.tempCelsius }
                        val avgC = temps.average().toFloat()
                        val minC = temps.minOrNull() ?: avgC
                        val maxC = temps.maxOrNull() ?: avgC

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, thermalColors.cardBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                SummaryStat("SAMPLES", "${uiState.savedRecords.size}")
                                SummaryStat("AVERAGE", formatTemperature(avgC, settings.unit))
                                SummaryStat("MIN", formatTemperature(minC, settings.unit))
                                SummaryStat("PEAK", formatTemperature(maxC, settings.unit))
                            }
                        }
                    }

                    items(uiState.savedRecords, key = { it.id }) { record ->
                        TelemetryRecordRow(
                            record = record,
                            unit = settings.unit,
                            warningThresholdC = settings.highTempThresholdCelsius,
                            formattedTime = timeFormatter.format(Date(record.timestampMillis)),
                        )
                    }
                }
            } else {
                if (uiState.savedAlertEvents.isEmpty()) {
                    item {
                        EmptyHistoryState(
                            icon = Icons.Rounded.NotificationsNone,
                            message = stringResource(R.string.history_empty_alerts),
                            actionLabel = null,
                            onAction = null,
                        )
                    }
                } else {
                    items(uiState.savedAlertEvents, key = { it.id }) { event ->
                        AlertEventRow(
                            event = event,
                            formattedTime = timeFormatter.format(Date(event.timestampMillis)),
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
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
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun TelemetryRecordRow(
    record: TelemetryRecordEntity,
    unit: TemperatureUnit,
    warningThresholdC: Float,
    formattedTime: String,
) {
    val thermalColors = LocalThermalColors.current
    val tempColor = when {
        record.tempCelsius >= warningThresholdC + 4f -> thermalColors.critical
        record.tempCelsius >= warningThresholdC -> thermalColors.hot
        record.tempCelsius >= 35.5f -> thermalColors.warm
        else -> thermalColors.optimal
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, thermalColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${record.batteryPercent}% • ${formatVoltage(record.voltageMilliVolts)} • ${
                        formatCurrent(record.currentMilliAmps)
                    }",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = tempColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, tempColor.copy(alpha = 0.4f)),
            ) {
                Text(
                    text = formatTemperature(record.tempCelsius, unit),
                    style = MaterialTheme.typography.labelLarge,
                    color = tempColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun AlertEventRow(
    event: AlertEventEntity,
    formattedTime: String,
) {
    val thermalColors = LocalThermalColors.current
    val severity = runCatching { AlertSeverity.valueOf(event.severityName) }
        .getOrDefault(AlertSeverity.WARNING)
    val accent = when (severity) {
        AlertSeverity.CRITICAL -> thermalColors.critical
        AlertSeverity.WARNING -> thermalColors.warm
        AlertSeverity.INFO -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = accent.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = event.valueSnapshot,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = event.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyHistoryState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
) {
    val thermalColors = LocalThermalColors.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, thermalColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}
