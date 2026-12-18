package com.example.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.telemetry.ActiveAlert
import com.example.telemetry.AlertSettings
import com.example.telemetry.TelemetrySnapshot
import com.example.telemetry.formatCurrent
import com.example.telemetry.formatPowerWatts
import com.example.telemetry.formatTemperature
import com.example.telemetry.formatVoltage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "ThermalAiViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val text: String) : AiStreamState
    data class Success(val text: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

data class AiChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
)

class ThermalAiViewModel : ViewModel() {

    private val systemPrompt: Content by lazy {
        content {
            text(
                "You are VoltTherm's mobile thermal and battery engineering advisor. " +
                    "Analyze real-time Android battery temperature, voltage, current, power draw, " +
                    "charging state, and system thermal throttling status concisely and accurately. " +
                    "Always write short, cleanly arranged lines—never write long paragraphs or clusters of text, " +
                    "and never put blank lines between consecutive bullet or numbered items. " +
                    "Format every answer using short section labels ending with ':' (for example 'Summary:', 'Key Findings:', 'Actions:') " +
                    "followed immediately by concise '- ' or numbered lines with one clear point per line."
            )
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt,
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _diagnosticState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val diagnosticState: StateFlow<AiStreamState> = _diagnosticState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<AiChatMessage>> = _chatMessages.asStateFlow()

    private val _chatStreamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val chatStreamState: StateFlow<AiStreamState> = _chatStreamState.asStateFlow()

    private val conversationHistory = mutableListOf<Content>()
    private var nextMessageId = 1L

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun analyzeLiveTelemetry(
        snapshot: TelemetrySnapshot,
        settings: AlertSettings,
        activeAlerts: List<ActiveAlert>,
        sessionMinTempC: Float?,
        sessionMaxTempC: Float?,
    ) {
        if (_diagnosticState.value is AiStreamState.Loading ||
            _diagnosticState.value is AiStreamState.Streaming
        ) {
            return
        }

        val telemetrySummary = buildTelemetryContext(
            snapshot = snapshot,
            settings = settings,
            activeAlerts = activeAlerts,
            sessionMinTempC = sessionMinTempC,
            sessionMaxTempC = sessionMaxTempC,
        )

        val prompt = """
            Diagnose my phone's live thermal and battery telemetry using this exact compact layout (no blank lines, 1 short sentence per line):
            Summary:
            - <overall thermal and battery status in one concise line>
            Key Readings:
            - <battery temperature & system throttling insight>
            - <charging, voltage, current, or power draw insight>
            Recommendations:
            1. <first concrete safety or optimization action>
            2. <second concrete action>
            3. <third concrete action>

            Telemetry:
            $telemetrySummary
        """.trimIndent()

        viewModelScope.launch {
            _diagnosticState.value = AiStreamState.Loading
            try {
                val fullText = runWithFallback { model ->
                    val accumulated = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            _diagnosticState.value = AiStreamState.Streaming(accumulated.toString())
                        }
                    }
                    accumulated.toString()
                }
                if (fullText.isNotBlank()) {
                    _diagnosticState.value = AiStreamState.Success(fullText)
                } else {
                    _diagnosticState.value = AiStreamState.Error("Gemini returned an empty diagnostic response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Live telemetry diagnosis timed out after fallback", e)
                _diagnosticState.value = AiStreamState.Error("Analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live telemetry diagnosis failed", e)
                _diagnosticState.value = AiStreamState.Error(
                    e.localizedMessage ?: "Unable to complete Gemini analysis."
                )
            }
        }
    }

    fun sendChatMessage(
        userText: String,
        snapshot: TelemetrySnapshot,
        settings: AlertSettings,
        activeAlerts: List<ActiveAlert>,
        sessionMinTempC: Float?,
        sessionMaxTempC: Float?,
    ) {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return
        if (_chatStreamState.value is AiStreamState.Loading ||
            _chatStreamState.value is AiStreamState.Streaming
        ) {
            return
        }

        val userMsgId = nextMessageId++
        val modelMsgId = nextMessageId++

        _chatMessages.value = _chatMessages.value +
            AiChatMessage(id = userMsgId, isUser = true, text = trimmed) +
            AiChatMessage(id = modelMsgId, isUser = false, text = "", isStreaming = true)

        val telemetryContext = buildTelemetryContext(
            snapshot = snapshot,
            settings = settings,
            activeAlerts = activeAlerts,
            sessionMinTempC = sessionMinTempC,
            sessionMaxTempC = sessionMaxTempC,
        )

        val promptWithContext = """
            [Live Device Telemetry]
            $telemetryContext

            User Question: $trimmed
        """.trimIndent()

        viewModelScope.launch {
            _chatStreamState.value = AiStreamState.Loading
            try {
                val historySnapshot = conversationHistory.toList()
                val replyText = runWithFallback { model ->
                    val chat = model.startChat(history = historySnapshot)
                    val accumulated = StringBuilder()
                    chat.sendMessageStream(promptWithContext).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            val partial = accumulated.toString()
                            _chatStreamState.value = AiStreamState.Streaming(partial)
                            updateModelMessage(modelMsgId, partial, isStreaming = true)
                        }
                    }
                    accumulated.toString()
                }

                if (replyText.isNotBlank()) {
                    conversationHistory.add(content("user") { text(promptWithContext) })
                    conversationHistory.add(content("model") { text(replyText) })
                    updateModelMessage(modelMsgId, replyText, isStreaming = false)
                    _chatStreamState.value = AiStreamState.Success(replyText)
                } else {
                    removeMessage(modelMsgId)
                    _chatStreamState.value = AiStreamState.Error("Gemini returned an empty reply.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat response timed out after fallback", e)
                removeMessage(modelMsgId)
                _chatStreamState.value = AiStreamState.Error("Response timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                removeMessage(modelMsgId)
                _chatStreamState.value = AiStreamState.Error(
                    e.localizedMessage ?: "Failed to get response from Gemini."
                )
            }
        }
    }

    fun clearChat() {
        conversationHistory.clear()
        _chatMessages.value = emptyList()
        _chatStreamState.value = AiStreamState.Idle
    }

    private fun updateModelMessage(messageId: Long, text: String, isStreaming: Boolean) {
        _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.id == messageId) msg.copy(text = text, isStreaming = isStreaming) else msg
        }
    }

    private fun removeMessage(messageId: Long) {
        _chatMessages.value = _chatMessages.value.filterNot { it.id == messageId }
    }

    private fun buildTelemetryContext(
        snapshot: TelemetrySnapshot,
        settings: AlertSettings,
        activeAlerts: List<ActiveAlert>,
        sessionMinTempC: Float?,
        sessionMaxTempC: Float?,
    ): String {
        val tempStr = if (snapshot.hasValidReading) {
            formatTemperature(snapshot.batteryTempCelsius, settings.unit)
        } else {
            "Not yet available"
        }
        val minStr = sessionMinTempC?.let { formatTemperature(it, settings.unit) } ?: "N/A"
        val maxStr = sessionMaxTempC?.let { formatTemperature(it, settings.unit) } ?: "N/A"
        val alertsText = if (activeAlerts.isEmpty()) {
            "None"
        } else {
            activeAlerts.joinToString("; ") { "${it.title} (${it.valueSnapshot})" }
        }
        val zonesText = if (snapshot.thermalZones.isEmpty()) {
            "Not exposed by OS"
        } else {
            snapshot.thermalZones.joinToString(", ") {
                "${it.name}: ${formatTemperature(it.celsius, settings.unit)}"
            }
        }

        return """
            - Battery Temperature: $tempStr (Session Min: $minStr, Session Peak: $maxStr)
            - Battery Level: ${snapshot.batteryLevelPercent}% | Status: ${snapshot.chargingStatus.name} | Source: ${snapshot.powerSource.name}
            - Health: ${snapshot.health.name} (Diagnostic Score: ${snapshot.diagnosticScore()}/100)
            - Voltage: ${formatVoltage(snapshot.voltageMilliVolts)} | Current: ${formatCurrent(snapshot.currentNowMilliAmps)} | Power: ${formatPowerWatts(snapshot.powerWatts)}
            - Cycle Count: ${snapshot.cycleCount?.toString() ?: "Not reported"}
            - System Thermal Status: ${snapshot.systemThermalStatus.name}
            - Readable Thermal Zones: $zonesText
            - Configured Thresholds: Warning=${formatTemperature(settings.highTempThresholdCelsius, settings.unit)}, Critical=${formatTemperature(settings.criticalTempThresholdCelsius, settings.unit)}, Low Battery=${settings.lowBatteryThresholdPercent}%
            - Active Alerts: $alertsText
        """.trimIndent()
    }
}
