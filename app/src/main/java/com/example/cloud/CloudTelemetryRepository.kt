package com.example.cloud

import android.content.Context
import android.os.Build
import com.example.R
import com.example.telemetry.ActiveAlert
import com.example.telemetry.AlertSettings
import com.example.telemetry.TelemetrySnapshot
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudTelemetryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun deviceLabel(): String {
        val model = listOfNotNull(Build.MANUFACTURER?.trim(), Build.MODEL?.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "Android Device" }
        return model.take(100)
    }

    fun observeCloudSnapshots(userId: String): Flow<List<CloudTelemetrySnapshot>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/telemetry_snapshots"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("telemetry_snapshots")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudTelemetrySnapshot::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudAlertEvents(userId: String): Flow<List<CloudAlertEvent>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/alert_events"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("alert_events")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudAlertEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudPreferences(userId: String): Flow<CloudAlertPreferences?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/alert_preferences/default"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("alert_preferences")
                .document("default")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            CloudAlertPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncUserProfile(displayName: String, email: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profile/info"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().ifBlank { "VoltTherm User" }.take(120)
            val safeEmail = email?.trim()?.takeIf { it.isNotBlank() }?.take(200)
            val docRef = db.collection("users").document(uid).collection("profile").document("info")
            docPath = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (safeEmail != null) {
                    updates["email"] = safeEmail
                }
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSnapshotToCloud(snapshot: TelemetrySnapshot, note: String = ""): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/telemetry_snapshots"
        return try {
            val uid = requireUserId()
            require(snapshot.hasValidReading) { "No valid sensor reading available yet." }

            val clampedTemp = snapshot.batteryTempCelsius.toDouble().coerceIn(-40.0, 125.0)
            val clampedPct = snapshot.batteryLevelPercent.toLong().coerceIn(0L, 100L)
            val clampedMv = snapshot.voltageMilliVolts.toLong().coerceIn(0L, 20000L)
            val clampedMa = snapshot.currentNowMilliAmps?.toLong()?.coerceIn(-30000L, 30000L)
            val trimmedNote = note.trim().take(140).takeIf { it.isNotEmpty() }

            val docRef = db.collection("users").document(uid)
                .collection("telemetry_snapshots").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "deviceName" to deviceLabel(),
                "tempCelsius" to clampedTemp,
                "batteryPercent" to clampedPct,
                "voltageMilliVolts" to clampedMv,
                "currentMilliAmps" to clampedMa,
                "healthStatus" to snapshot.health.name,
                "chargingStatus" to snapshot.chargingStatus.name,
                "note" to trimmedNote,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSnapshotNote(snapshotId: String, note: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/telemetry_snapshots/$snapshotId"
        return try {
            val uid = requireUserId()
            require(snapshotId.isNotBlank()) { "Snapshot ID must not be blank" }
            val trimmed = note.trim().take(140)
            val docRef = db.collection("users").document(uid)
                .collection("telemetry_snapshots").document(snapshotId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "note" to trimmed,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudSnapshot(snapshotId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/telemetry_snapshots/$snapshotId"
        return try {
            val uid = requireUserId()
            require(snapshotId.isNotBlank()) { "Snapshot ID must not be blank" }
            val docRef = db.collection("users").document(uid)
                .collection("telemetry_snapshots").document(snapshotId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAlertEventToCloud(alert: ActiveAlert): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alert_events"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("alert_events").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "deviceName" to deviceLabel(),
                "category" to alert.category.name,
                "severity" to alert.severity.name,
                "title" to alert.title.take(120).ifBlank { "Alert" },
                "message" to alert.message.take(400).ifBlank { "Threshold triggered" },
                "valueSnapshot" to alert.valueSnapshot.take(40).ifBlank { "--" },
                "acknowledged" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeCloudAlert(eventId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alert_events/$eventId"
        return try {
            val uid = requireUserId()
            require(eventId.isNotBlank()) { "Event ID must not be blank" }
            val docRef = db.collection("users").document(uid)
                .collection("alert_events").document(eventId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "acknowledged" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePreferencesToCloud(settings: AlertSettings): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alert_preferences/default"
        return try {
            val uid = requireUserId()
            val highC = settings.highTempThresholdCelsius.toDouble().coerceIn(30.0, 55.0)
            val critC = settings.criticalTempThresholdCelsius.toDouble().coerceIn(highC + 1.0, 65.0)
            val lowPct = settings.lowBatteryThresholdPercent.toLong().coerceIn(5L, 50L)
            val limitPct = settings.chargeLimitPercent.toLong().coerceIn(60L, 100L)

            val docRef = db.collection("users").document(uid)
                .collection("alert_preferences").document("default")
            docPath = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "unit" to settings.unit.name,
                        "highTempEnabled" to settings.highTempEnabled,
                        "highTempThresholdCelsius" to highC,
                        "criticalTempEnabled" to settings.criticalTempEnabled,
                        "criticalTempThresholdCelsius" to critC,
                        "lowBatteryEnabled" to settings.lowBatteryEnabled,
                        "lowBatteryThresholdPercent" to lowPct,
                        "chargeLimitEnabled" to settings.chargeLimitEnabled,
                        "chargeLimitPercent" to limitPct,
                        "healthFaultAlertEnabled" to settings.healthFaultAlertEnabled,
                        "thermalThrottleAlertEnabled" to settings.thermalThrottleAlertEnabled,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "unit" to settings.unit.name,
                        "highTempEnabled" to settings.highTempEnabled,
                        "highTempThresholdCelsius" to highC,
                        "criticalTempEnabled" to settings.criticalTempEnabled,
                        "criticalTempThresholdCelsius" to critC,
                        "lowBatteryEnabled" to settings.lowBatteryEnabled,
                        "lowBatteryThresholdPercent" to lowPct,
                        "chargeLimitEnabled" to settings.chargeLimitEnabled,
                        "chargeLimitPercent" to limitPct,
                        "healthFaultAlertEnabled" to settings.healthFaultAlertEnabled,
                        "thermalThrottleAlertEnabled" to settings.thermalThrottleAlertEnabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
