package com.example.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudTelemetrySnapshot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val tempCelsius: Double = 0.0,
    val batteryPercent: Long = 0L,
    val voltageMilliVolts: Long = 0L,
    val currentMilliAmps: Long? = null,
    val healthStatus: String = "UNKNOWN",
    val chargingStatus: String = "UNKNOWN",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudAlertEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val category: String = "",
    val severity: String = "",
    val title: String = "",
    val message: String = "",
    val valueSnapshot: String = "",
    val acknowledged: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudAlertPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val unit: String = "CELSIUS",
    val highTempEnabled: Boolean = true,
    val highTempThresholdCelsius: Double = 40.0,
    val criticalTempEnabled: Boolean = true,
    val criticalTempThresholdCelsius: Double = 45.0,
    val lowBatteryEnabled: Boolean = true,
    val lowBatteryThresholdPercent: Long = 20L,
    val chargeLimitEnabled: Boolean = false,
    val chargeLimitPercent: Long = 80L,
    val healthFaultAlertEnabled: Boolean = true,
    val thermalThrottleAlertEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
