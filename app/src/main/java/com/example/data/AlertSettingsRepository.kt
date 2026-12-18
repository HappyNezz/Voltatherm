package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.telemetry.AlertSettings
import com.example.telemetry.TemperatureUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

private val Context.alertSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "volttherm_alert_settings"
)

class AlertSettingsRepository(context: Context) {
    private val dataStore = context.applicationContext.alertSettingsDataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private object Keys {
        val UNIT = stringPreferencesKey("unit")
        val HIGH_TEMP_ENABLED = booleanPreferencesKey("high_temp_enabled")
        val HIGH_TEMP_C = floatPreferencesKey("high_temp_c")
        val CRITICAL_TEMP_ENABLED = booleanPreferencesKey("critical_temp_enabled")
        val CRITICAL_TEMP_C = floatPreferencesKey("critical_temp_c")
        val LOW_BATTERY_ENABLED = booleanPreferencesKey("low_battery_enabled")
        val LOW_BATTERY_PCT = intPreferencesKey("low_battery_pct")
        val CHARGE_LIMIT_ENABLED = booleanPreferencesKey("charge_limit_enabled")
        val CHARGE_LIMIT_PCT = intPreferencesKey("charge_limit_pct")
        val HEALTH_FAULT_ENABLED = booleanPreferencesKey("health_fault_enabled")
        val THERMAL_THROTTLE_ENABLED = booleanPreferencesKey("thermal_throttle_enabled")
        val SYSTEM_NOTIFICATIONS = booleanPreferencesKey("system_notifications")
        val HAPTIC_PULSE = booleanPreferencesKey("haptic_pulse")
        val BACKGROUND_GUARD = booleanPreferencesKey("background_guard")
        val GUEST_MODE_ENABLED = booleanPreferencesKey("guest_mode_enabled")
    }

    private val _settingsLoaded = MutableStateFlow(false)
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()

    val settings: StateFlow<AlertSettings> = dataStore.data
        .map { prefs ->
            val unit = runCatching {
                TemperatureUnit.valueOf(prefs[Keys.UNIT] ?: TemperatureUnit.CELSIUS.name)
            }.getOrDefault(TemperatureUnit.CELSIUS)

            val highC = (prefs[Keys.HIGH_TEMP_C] ?: 40.0f).coerceIn(30.0f, 55.0f)
            val criticalC = (prefs[Keys.CRITICAL_TEMP_C] ?: 45.0f).coerceIn(highC + 1.0f, 65.0f)

            AlertSettings(
                unit = unit,
                highTempEnabled = prefs[Keys.HIGH_TEMP_ENABLED] ?: true,
                highTempThresholdCelsius = highC,
                criticalTempEnabled = prefs[Keys.CRITICAL_TEMP_ENABLED] ?: true,
                criticalTempThresholdCelsius = criticalC,
                lowBatteryEnabled = prefs[Keys.LOW_BATTERY_ENABLED] ?: true,
                lowBatteryThresholdPercent = (prefs[Keys.LOW_BATTERY_PCT] ?: 20).coerceIn(5, 50),
                chargeLimitEnabled = prefs[Keys.CHARGE_LIMIT_ENABLED] ?: false,
                chargeLimitPercent = (prefs[Keys.CHARGE_LIMIT_PCT] ?: 80).coerceIn(60, 100),
                healthFaultAlertEnabled = prefs[Keys.HEALTH_FAULT_ENABLED] ?: true,
                thermalThrottleAlertEnabled = prefs[Keys.THERMAL_THROTTLE_ENABLED] ?: true,
                systemNotificationsEnabled = prefs[Keys.SYSTEM_NOTIFICATIONS] ?: true,
                hapticPulseEnabled = prefs[Keys.HAPTIC_PULSE] ?: true,
                backgroundGuardEnabled = prefs[Keys.BACKGROUND_GUARD] ?: false,
                guestModeEnabled = prefs[Keys.GUEST_MODE_ENABLED] ?: false,
            )
        }
        .onEach { _settingsLoaded.value = true }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = AlertSettings(),
        )

    suspend fun setUnit(unit: TemperatureUnit) {
        dataStore.edit { it[Keys.UNIT] = unit.name }
    }

    suspend fun setHighTempRule(enabled: Boolean, thresholdCelsius: Float) {
        dataStore.edit { prefs ->
            prefs[Keys.HIGH_TEMP_ENABLED] = enabled
            val clampedHigh = thresholdCelsius.coerceIn(30.0f, 55.0f)
            prefs[Keys.HIGH_TEMP_C] = clampedHigh
            val currentCrit = prefs[Keys.CRITICAL_TEMP_C] ?: 45.0f
            if (currentCrit <= clampedHigh) {
                prefs[Keys.CRITICAL_TEMP_C] = (clampedHigh + 2.0f).coerceAtMost(65.0f)
            }
        }
    }

    suspend fun setCriticalTempRule(enabled: Boolean, thresholdCelsius: Float) {
        dataStore.edit { prefs ->
            prefs[Keys.CRITICAL_TEMP_ENABLED] = enabled
            val currentHigh = prefs[Keys.HIGH_TEMP_C] ?: 40.0f
            prefs[Keys.CRITICAL_TEMP_C] = thresholdCelsius.coerceIn(currentHigh + 1.0f, 65.0f)
        }
    }

    suspend fun setLowBatteryRule(enabled: Boolean, thresholdPercent: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.LOW_BATTERY_ENABLED] = enabled
            prefs[Keys.LOW_BATTERY_PCT] = thresholdPercent.coerceIn(5, 50)
        }
    }

    suspend fun setChargeLimitRule(enabled: Boolean, thresholdPercent: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.CHARGE_LIMIT_ENABLED] = enabled
            prefs[Keys.CHARGE_LIMIT_PCT] = thresholdPercent.coerceIn(60, 100)
        }
    }

    suspend fun setHealthFaultAlertEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HEALTH_FAULT_ENABLED] = enabled }
    }

    suspend fun setThermalThrottleAlertEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.THERMAL_THROTTLE_ENABLED] = enabled }
    }

    suspend fun setSystemNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SYSTEM_NOTIFICATIONS] = enabled }
    }

    suspend fun setHapticPulseEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTIC_PULSE] = enabled }
    }

    suspend fun setBackgroundGuardEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BACKGROUND_GUARD] = enabled }
    }

    suspend fun setGuestModeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.GUEST_MODE_ENABLED] = enabled }
    }
}
