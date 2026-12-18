package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.cloud.CloudAlertPreferences
import com.example.cloud.CloudUiState
import com.example.telemetry.TemperatureUnit
import com.example.telemetry.formatTemperature
import com.example.ui.VoltThermUiState
import com.example.ui.shareVoltThermApp
import com.example.ui.theme.LocalThermalColors
import kotlin.math.roundToInt

@Composable
fun AlertsScreen(
    uiState: VoltThermUiState,
    isSignedIn: Boolean,
    userDisplayName: String,
    userEmail: String?,
    cloudPreferences: CloudUiState<CloudAlertPreferences?>,
    hasNotificationPermission: () -> Boolean,
    onSetUnit: (TemperatureUnit) -> Unit,
    onSetHighTempRule: (Boolean, Float) -> Unit,
    onSetCriticalTempRule: (Boolean, Float) -> Unit,
    onSetLowBatteryRule: (Boolean, Int) -> Unit,
    onSetChargeLimitRule: (Boolean, Int) -> Unit,
    onSetHealthFaultAlert: (Boolean) -> Unit,
    onSetThermalThrottleAlert: (Boolean) -> Unit,
    onSetSystemNotifications: (Boolean) -> Unit,
    onSetHapticPulse: (Boolean) -> Unit,
    onSetBackgroundGuard: (Boolean) -> Unit,
    onSendTestNotification: () -> Boolean,
    onSyncRulesToCloud: () -> Unit,
    onApplyCloudRules: (CloudAlertPreferences) -> Unit,
    onSignedOut: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val thermalColors = LocalThermalColors.current
    var permissionGranted by remember { mutableStateOf(hasNotificationPermission()) }
    var pendingActionAfterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionGranted = granted || hasNotificationPermission()
        if (permissionGranted) {
            pendingActionAfterPermission?.invoke()
            onShowMessage("System alert notifications enabled.")
        } else {
            onShowMessage("Notifications denied. In-app alert banners remain active.")
        }
        pendingActionAfterPermission = null
    }

    fun requestPermissionOrRun(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
            pendingActionAfterPermission = action
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.alerts_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.alerts_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { shareVoltThermApp(context) },
                        modifier = Modifier.testTag("alerts_share_app_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.share_app_cd),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissionGranted) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.alert_notification_permission_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.alert_notification_permission_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                modifier = Modifier.testTag("request_notifications_button"),
                            ) {
                                Text(stringResource(R.string.alert_notification_permission_cta))
                            }
                        }
                    }
                }
            }

            // Thermal Threshold Rules Card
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
                                imageVector = Icons.Rounded.Thermostat,
                                contentDescription = null,
                                tint = thermalColors.warm,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Thermal Thresholds",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        ThresholdRuleItem(
                            title = stringResource(R.string.alert_rule_high_temp),
                            valueLabel = formatTemperature(settings.highTempThresholdCelsius, settings.unit),
                            checked = settings.highTempEnabled,
                            onCheckedChange = { enabled ->
                                onSetHighTempRule(enabled, settings.highTempThresholdCelsius)
                            },
                            sliderValue = settings.highTempThresholdCelsius,
                            valueRange = 30f..55f,
                            onValueChange = { raw ->
                                val rounded = (raw * 2f).roundToInt() / 2f
                                onSetHighTempRule(settings.highTempEnabled, rounded)
                            },
                            testTagPrefix = "high_temp",
                        )

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )

                        val minCrit = (settings.highTempThresholdCelsius + 1f).coerceAtMost(64f)
                        ThresholdRuleItem(
                            title = stringResource(R.string.alert_rule_critical_temp),
                            valueLabel = formatTemperature(settings.criticalTempThresholdCelsius, settings.unit),
                            checked = settings.criticalTempEnabled,
                            onCheckedChange = { enabled ->
                                onSetCriticalTempRule(enabled, settings.criticalTempThresholdCelsius)
                            },
                            sliderValue = settings.criticalTempThresholdCelsius.coerceIn(minCrit, 65f),
                            valueRange = minCrit..65f,
                            onValueChange = { raw ->
                                val rounded = (raw * 2f).roundToInt() / 2f
                                onSetCriticalTempRule(settings.criticalTempEnabled, rounded)
                            },
                            testTagPrefix = "critical_temp",
                        )
                    }
                }
            }

            // Battery & Health Alert Rules Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, thermalColors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Battery & Health Protection",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        ThresholdRuleItem(
                            title = stringResource(R.string.alert_rule_low_battery),
                            valueLabel = "${settings.lowBatteryThresholdPercent}%",
                            checked = settings.lowBatteryEnabled,
                            onCheckedChange = { enabled ->
                                onSetLowBatteryRule(enabled, settings.lowBatteryThresholdPercent)
                            },
                            sliderValue = settings.lowBatteryThresholdPercent.toFloat(),
                            valueRange = 5f..50f,
                            onValueChange = { raw ->
                                onSetLowBatteryRule(settings.lowBatteryEnabled, raw.roundToInt())
                            },
                            testTagPrefix = "low_battery",
                        )

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )

                        ThresholdRuleItem(
                            title = stringResource(R.string.alert_rule_charge_limit),
                            valueLabel = "${settings.chargeLimitPercent}%",
                            checked = settings.chargeLimitEnabled,
                            onCheckedChange = { enabled ->
                                onSetChargeLimitRule(enabled, settings.chargeLimitPercent)
                            },
                            sliderValue = settings.chargeLimitPercent.toFloat(),
                            valueRange = 60f..100f,
                            onValueChange = { raw ->
                                onSetChargeLimitRule(settings.chargeLimitEnabled, raw.roundToInt())
                            },
                            testTagPrefix = "charge_limit",
                        )

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )

                        ToggleRuleRow(
                            title = stringResource(R.string.alert_rule_health_fault),
                            subtitle = "Over-voltage, dead cell, or overheat fault",
                            checked = settings.healthFaultAlertEnabled,
                            onCheckedChange = onSetHealthFaultAlert,
                            testTag = "health_fault_switch",
                        )

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )

                        ToggleRuleRow(
                            title = stringResource(R.string.alert_rule_thermal_throttle),
                            subtitle = "Severe CPU/GPU thermal throttling events",
                            checked = settings.thermalThrottleAlertEnabled,
                            onCheckedChange = onSetThermalThrottleAlert,
                            testTag = "thermal_throttle_switch",
                        )
                    }
                }
            }

            // Delivery & Background Monitoring Card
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
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.alert_delivery_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        ToggleRuleRow(
                            title = stringResource(R.string.alert_system_notifications),
                            subtitle = "Post high-priority system alerts with cooldown",
                            checked = settings.systemNotificationsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    requestPermissionOrRun { onSetSystemNotifications(true) }
                                } else {
                                    onSetSystemNotifications(false)
                                }
                            },
                            testTag = "system_notifications_switch",
                        )

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )

                        ToggleRuleRow(
                            title = stringResource(R.string.alert_haptic_feedback),
                            subtitle = "Subtle tactile pulse when an alert triggers",
                            checked = settings.hapticPulseEnabled,
                            onCheckedChange = onSetHapticPulse,
                            testTag = "haptic_pulse_switch",
                        )

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )

                        ToggleRuleRow(
                            title = stringResource(R.string.alert_background_guard),
                            subtitle = stringResource(R.string.alert_background_guard_desc),
                            checked = settings.backgroundGuardEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    requestPermissionOrRun { onSetBackgroundGuard(true) }
                                } else {
                                    onSetBackgroundGuard(false)
                                }
                            },
                            testTag = "background_guard_switch",
                        )

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.alert_unit_preference),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            SingleChoiceSegmentedButtonRow {
                                SegmentedButton(
                                    selected = settings.unit == TemperatureUnit.CELSIUS,
                                    onClick = { onSetUnit(TemperatureUnit.CELSIUS) },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    modifier = Modifier.testTag("unit_celsius_button"),
                                ) {
                                    Text("°C")
                                }
                                SegmentedButton(
                                    selected = settings.unit == TemperatureUnit.FAHRENHEIT,
                                    onClick = { onSetUnit(TemperatureUnit.FAHRENHEIT) },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    modifier = Modifier.testTag("unit_fahrenheit_button"),
                                ) {
                                    Text("°F")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        FilledTonalButton(
                            onClick = {
                                requestPermissionOrRun {
                                    val sent = onSendTestNotification()
                                    if (sent) {
                                        onShowMessage("Test alert notification dispatched.")
                                    } else {
                                        onShowMessage("Grant notification permission to test system alerts.")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_alert_notification_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.alert_test_button))
                        }
                    }
                }
            }

            item {
                AccountCloudSyncCard(
                    isSignedIn = isSignedIn,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    cloudPreferences = cloudPreferences,
                    onSyncRulesToCloud = onSyncRulesToCloud,
                    onApplyCloudRules = { prefs ->
                        onApplyCloudRules(prefs)
                        onShowMessage("Cloud alert rules applied.")
                    },
                    onSignedOut = onSignedOut,
                    onAuthError = onShowMessage,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ThresholdRuleItem(
    title: String,
    valueLabel: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    sliderValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTagPrefix: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (checked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag("${testTagPrefix}_switch"),
            )
        }
        Slider(
            value = sliderValue,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = checked,
            modifier = Modifier.testTag("${testTagPrefix}_slider"),
        )
    }
}

@Composable
private fun ToggleRuleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
