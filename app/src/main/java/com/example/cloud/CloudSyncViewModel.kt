package com.example.cloud

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.telemetry.ActiveAlert
import com.example.telemetry.AlertSettings
import com.example.telemetry.TelemetrySnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

class CloudSyncViewModel(
    private val repository: CloudTelemetryRepository,
    private val currentUserId: String,
    userDisplayName: String,
    userEmail: String?,
) : ViewModel() {

    val cloudSnapshots: StateFlow<CloudUiState<List<CloudTelemetrySnapshot>>> =
        repository.observeCloudSnapshots(currentUserId)
            .map<List<CloudTelemetrySnapshot>, CloudUiState<List<CloudTelemetrySnapshot>>> {
                CloudUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud snapshots", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to sync cloud snapshots"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudUiState.Loading,
            )

    val cloudAlertEvents: StateFlow<CloudUiState<List<CloudAlertEvent>>> =
        repository.observeCloudAlertEvents(currentUserId)
            .map<List<CloudAlertEvent>, CloudUiState<List<CloudAlertEvent>>> {
                CloudUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud alerts", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to sync cloud alerts"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudUiState.Loading,
            )

    val cloudPreferences: StateFlow<CloudUiState<CloudAlertPreferences?>> =
        repository.observeCloudPreferences(currentUserId)
            .map<CloudAlertPreferences?, CloudUiState<CloudAlertPreferences?>> {
                CloudUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud preferences", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to sync alert preferences"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudUiState.Loading,
            )

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    init {
        viewModelScope.launch {
            repository.syncUserProfile(userDisplayName, userEmail)
        }
    }

    fun saveSnapshotToCloud(snapshot: TelemetrySnapshot, note: String = "") {
        viewModelScope.launch {
            _isSyncing.value = true
            val result = repository.saveSnapshotToCloud(snapshot, note)
            _isSyncing.value = false
            _syncMessage.value = result.fold(
                onSuccess = { "Snapshot backed up to Firestore." },
                onFailure = { it.localizedMessage ?: "Cloud backup failed." },
            )
        }
    }

    fun updateSnapshotNote(snapshotId: String, note: String) {
        viewModelScope.launch {
            val result = repository.updateSnapshotNote(snapshotId, note)
            if (result.isFailure) {
                _syncMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to update note."
            }
        }
    }

    fun deleteCloudSnapshot(snapshotId: String) {
        viewModelScope.launch {
            val result = repository.deleteCloudSnapshot(snapshotId)
            if (result.isFailure) {
                _syncMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to delete snapshot."
            }
        }
    }

    fun syncAlertEvent(alert: ActiveAlert) {
        viewModelScope.launch {
            repository.saveAlertEventToCloud(alert)
        }
    }

    fun acknowledgeCloudAlert(eventId: String) {
        viewModelScope.launch {
            val result = repository.acknowledgeCloudAlert(eventId)
            if (result.isFailure) {
                _syncMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to acknowledge alert."
            }
        }
    }

    fun syncPreferences(settings: AlertSettings) {
        viewModelScope.launch {
            val result = repository.savePreferencesToCloud(settings)
            _syncMessage.value = result.fold(
                onSuccess = { "Alert rules synced to cloud." },
                onFailure = { it.localizedMessage ?: "Failed to sync alert rules." },
            )
        }
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }

    private companion object {
        const val TAG = "CloudSyncVM"
    }
}
