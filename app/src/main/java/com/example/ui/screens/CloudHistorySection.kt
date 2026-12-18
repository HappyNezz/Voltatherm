package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.GoogleSignInButton
import com.example.cloud.CloudAlertEvent
import com.example.cloud.CloudTelemetrySnapshot
import com.example.cloud.CloudUiState
import com.example.telemetry.AlertSeverity
import com.example.telemetry.TemperatureUnit
import com.example.telemetry.formatCurrent
import com.example.telemetry.formatTemperature
import com.example.telemetry.formatVoltage
import com.example.ui.theme.LocalThermalColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun LazyListScope.cloudGuestTabItems(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
) {
    item(key = "cloud_guest_prompt_card") {
        val thermalColors = LocalThermalColors.current
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, thermalColors.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.cloud_guest_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.cloud_guest_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                GoogleSignInButton(
                    onAuthSuccess = onAuthSuccess,
                    onAuthError = onAuthError,
                )
            }
        }
    }
}

internal fun LazyListScope.cloudHistoryTabItems(
    hasValidSnapshot: Boolean,
    isSyncing: Boolean,
    unit: TemperatureUnit,
    warningThresholdC: Float,
    cloudSnapshots: CloudUiState<List<CloudTelemetrySnapshot>>,
    cloudAlertEvents: CloudUiState<List<CloudAlertEvent>>,
    timeFormatter: SimpleDateFormat,
    onBackupNow: (String) -> Unit,
    onRequestEditNote: (CloudTelemetrySnapshot) -> Unit,
    onDeleteCloudSnapshot: (String) -> Unit,
    onAcknowledgeCloudAlert: (String) -> Unit,
) {
    item(key = "cloud_backup_card") {
        CloudBackupCard(
            hasValidSnapshot = hasValidSnapshot,
            isSyncing = isSyncing,
            onBackupNow = onBackupNow,
        )
    }

    item(key = "cloud_snapshots_header") {
        Text(
            text = stringResource(R.string.cloud_snapshots_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 4.dp),
        )
    }

    when (cloudSnapshots) {
        CloudUiState.Loading -> {
            item(key = "cloud_snapshots_loading") {
                CloudLoadingCard(label = "Loading cloud snapshots…")
            }
        }
        is CloudUiState.Error -> {
            item(key = "cloud_snapshots_error") {
                CloudErrorCard(message = cloudSnapshots.message)
            }
        }
        is CloudUiState.Success -> {
            val snapshots = cloudSnapshots.data
            if (snapshots.isEmpty()) {
                item(key = "cloud_snapshots_empty") {
                    CloudEmptyCard(
                        icon = Icons.Rounded.CloudDone,
                        message = stringResource(R.string.cloud_empty_snapshots),
                    )
                }
            } else {
                items(snapshots, key = { "snap_${it.id}" }) { snapshot ->
                    CloudSnapshotRow(
                        snapshot = snapshot,
                        unit = unit,
                        warningThresholdC = warningThresholdC,
                        formattedTime = snapshot.createdAt?.toDate()?.let { timeFormatter.format(it) } ?: "Syncing…",
                        onEditNote = { onRequestEditNote(snapshot) },
                        onDelete = { onDeleteCloudSnapshot(snapshot.id) },
                    )
                }
            }
        }
    }

    item(key = "cloud_alerts_header") {
        Text(
            text = stringResource(R.string.cloud_alerts_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 8.dp),
        )
    }

    when (cloudAlertEvents) {
        CloudUiState.Loading -> {
            item(key = "cloud_alerts_loading") {
                CloudLoadingCard(label = "Loading cloud alerts…")
            }
        }
        is CloudUiState.Error -> {
            item(key = "cloud_alerts_error") {
                CloudErrorCard(message = cloudAlertEvents.message)
            }
        }
        is CloudUiState.Success -> {
            val events = cloudAlertEvents.data
            if (events.isEmpty()) {
                item(key = "cloud_alerts_empty") {
                    CloudEmptyCard(
                        icon = Icons.Rounded.NotificationsNone,
                        message = stringResource(R.string.cloud_empty_alerts),
                    )
                }
            } else {
                items(events, key = { "alert_${it.id}" }) { event ->
                    CloudAlertRow(
                        event = event,
                        formattedTime = event.createdAt?.toDate()?.let { timeFormatter.format(it) } ?: "Syncing…",
                        onAcknowledge = { onAcknowledgeCloudAlert(event.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudBackupCard(
    hasValidSnapshot: Boolean,
    isSyncing: Boolean,
    onBackupNow: (String) -> Unit,
) {
    val thermalColors = LocalThermalColors.current
    var noteText by rememberSaveable { mutableStateOf("") }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, thermalColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.cloud_backup_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= 140) noteText = it },
                label = { Text(stringResource(R.string.cloud_backup_note_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloud_backup_note_input"),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    onBackupNow(noteText)
                    noteText = ""
                },
                enabled = hasValidSnapshot && !isSyncing,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloud_backup_button"),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(stringResource(R.string.cloud_backup_button))
            }
        }
    }
}

@Composable
private fun CloudSnapshotRow(
    snapshot: CloudTelemetrySnapshot,
    unit: TemperatureUnit,
    warningThresholdC: Float,
    formattedTime: String,
    onEditNote: () -> Unit,
    onDelete: () -> Unit,
) {
    val thermalColors = LocalThermalColors.current
    val tempF = snapshot.tempCelsius.toFloat()
    val tempColor = when {
        tempF >= warningThresholdC + 4f -> thermalColors.critical
        tempF >= warningThresholdC -> thermalColors.hot
        tempF >= 35.5f -> thermalColors.warm
        else -> thermalColors.optimal
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, thermalColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = snapshot.deviceName.ifBlank { "Android Device" },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = tempColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, tempColor.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = formatTemperature(tempF, unit),
                        style = MaterialTheme.typography.labelLarge,
                        color = tempColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                IconButton(
                    onClick = onEditNote,
                    modifier = Modifier.testTag("cloud_snapshot_edit_button_${snapshot.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.cloud_edit_note_cd),
                        modifier = Modifier.size(18.dp),
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("cloud_snapshot_delete_button_${snapshot.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cloud_delete_snapshot_cd),
                        tint = thermalColors.critical,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${snapshot.batteryPercent}% • ${formatVoltage(snapshot.voltageMilliVolts.toInt())} • ${
                    formatCurrent(snapshot.currentMilliAmps?.toInt())
                } • ${snapshot.chargingStatus}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp),
            )

            if (snapshot.note.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = snapshot.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun CloudAlertRow(
    event: CloudAlertEvent,
    formattedTime: String,
    onAcknowledge: () -> Unit,
) {
    val thermalColors = LocalThermalColors.current
    val severity = runCatching { AlertSeverity.valueOf(event.severity) }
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${event.deviceName} • $formattedTime",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
            Spacer(modifier = Modifier.height(8.dp))
            if (event.acknowledged) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircleOutline,
                        contentDescription = null,
                        tint = thermalColors.optimal,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cloud_acknowledged_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = thermalColors.optimal,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onAcknowledge,
                    modifier = Modifier.testTag("cloud_alert_ack_button_${event.id}"),
                ) {
                    Text(stringResource(R.string.active_alert_dismiss))
                }
            }
        }
    }
}

@Composable
private fun CloudLoadingCard(label: String) {
    val thermalColors = LocalThermalColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, thermalColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CloudErrorCard(message: String) {
    val thermalColors = LocalThermalColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = thermalColors.critical.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, thermalColors.critical.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = thermalColors.critical,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun CloudEmptyCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
) {
    val thermalColors = LocalThermalColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, thermalColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun EditSnapshotNoteDialog(
    initialNote: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var editedNote by remember(initialNote) { mutableStateOf(initialNote) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cloud_edit_note_title)) },
        text = {
            OutlinedTextField(
                value = editedNote,
                onValueChange = { if (it.length <= 140) editedNote = it },
                label = { Text(stringResource(R.string.cloud_backup_note_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloud_edit_note_input"),
            )
        },
        confirmButton = {
            FilledTonalButton(
                onClick = { onSave(editedNote) },
                modifier = Modifier.testTag("cloud_edit_note_save_button"),
            ) {
                Text(stringResource(R.string.cloud_save_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cloud_cancel_action))
            }
        },
    )
}
