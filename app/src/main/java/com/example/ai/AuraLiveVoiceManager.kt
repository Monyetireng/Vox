package com.example.ai

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Transcription
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

private const val TAG = "AuraLiveVoiceManager"
const val GEMINI_LIVE_MODEL = "gemini-3.8-live"

enum class LiveVoiceOption(val voiceId: String, val label: String, val toneHint: String) {
    FENRIR("FENRIR", "Fenrir", "Dalam & Tegas"),
    PUCK("PUCK", "Puck", "Cepat & Energik"),
    KORE("KORE", "Kore", "Jernih & Netral"),
    CHARON("CHARON", "Charon", "Tenang & Informatif"),
    AOEDE("AOEDE", "Aoede", "Hangat & Ekspresif")
}

sealed interface LiveVoiceState {
    data object Idle : LiveVoiceState
    data object Connecting : LiveVoiceState
    data class Active(val voice: LiveVoiceOption) : LiveVoiceState
    data class Error(val message: String) : LiveVoiceState
}

data class LiveTranscriptItem(
    val id: Long,
    val role: Role,
    val text: String
) {
    enum class Role {
        USER,
        MODEL,
        TOOL
    }
}

interface LiveVoiceEngineBridge {
    fun getStatusSummary(): String
    fun applyDspFromLiveTool(
        pitch: Float?,
        formant: Float?,
        echoDelay: Int?,
        reverbDecay: Float?,
        distortion: Float?,
        presetLabel: String?
    ): String
    fun setTargetAppFromLiveTool(appName: String): String
}

@OptIn(PublicPreviewAPI::class)
class AuraLiveVoiceManager(
    private val context: Context,
    private val bridge: LiveVoiceEngineBridge
) {
    private val _state = MutableStateFlow<LiveVoiceState>(LiveVoiceState.Idle)
    val state: StateFlow<LiveVoiceState> = _state.asStateFlow()

    private val _selectedVoice = MutableStateFlow(LiveVoiceOption.FENRIR)
    val selectedVoice: StateFlow<LiveVoiceOption> = _selectedVoice.asStateFlow()

    private val _transcripts = MutableStateFlow<List<LiveTranscriptItem>>(emptyList())
    val transcripts: StateFlow<List<LiveTranscriptItem>> = _transcripts.asStateFlow()

    private var activeSession: LiveSession? = null
    private var conversationJob: Job? = null
    private var nextId = 1L

    fun selectVoice(option: LiveVoiceOption) {
        _selectedVoice.value = option
    }

    fun clearTranscripts() {
        _transcripts.value = emptyList()
    }

    fun startConversation(scope: CoroutineScope) {
        if (_state.value is LiveVoiceState.Connecting || _state.value is LiveVoiceState.Active) {
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            _state.value = LiveVoiceState.Error("Izin mikrofon (RECORD_AUDIO) dibutuhkan untuk percakapan Live AI.")
            return
        }

        val voiceOption = _selectedVoice.value
        conversationJob?.cancel()
        conversationJob = scope.launch(Dispatchers.IO) {
            _state.value = LiveVoiceState.Connecting
            try {
                val liveModel = buildLiveModel(voiceOption)
                val session = withTimeout(30_000L) {
                    liveModel.connect()
                }
                activeSession = session
                _state.value = LiveVoiceState.Active(voiceOption)
                appendTranscript(
                    LiveTranscriptItem.Role.TOOL,
                    "Terhubung ke $GEMINI_LIVE_MODEL (Suara: ${voiceOption.label}). Silakan berbicara..."
                )

                session.startAudioConversation(
                    functionCallHandler = ::handleToolCall,
                    transcriptHandler = ::handleTranscription
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Live API connect timed out", e)
                cleanupSessionQuietly()
                _state.value = LiveVoiceState.Error("Koneksi ke Gemini Live API timeout setelah 30 detik. Periksa jaringan dan coba lagi.")
            } catch (e: CancellationException) {
                cleanupSessionQuietly()
                if (_state.value !is LiveVoiceState.Error) {
                    _state.value = LiveVoiceState.Idle
                }
                throw e
            } catch (e: SecurityException) {
                Log.e(TAG, "Microphone permission denied during Live API", e)
                cleanupSessionQuietly()
                _state.value = LiveVoiceState.Error("Akses mikrofon ditolak oleh sistem.")
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Live API conversation error", e)
                cleanupSessionQuietly()
                _state.value = LiveVoiceState.Error(
                    e.localizedMessage ?: "Gagal menjalankan sesi suara real-time Gemini Live."
                )
            }
        }
    }

    fun sendTextPrompt(text: String, scope: CoroutineScope) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val session = activeSession ?: return
        appendTranscript(LiveTranscriptItem.Role.USER, clean)
        scope.launch(Dispatchers.IO) {
            try {
                session.send(content("user") { text(clean) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed sending text to LiveSession", e)
                _state.value = LiveVoiceState.Error(e.localizedMessage ?: "Gagal mengirim pesan teks ke sesi Live.")
            }
        }
    }

    fun stopConversation(scope: CoroutineScope) {
        conversationJob?.cancel()
        conversationJob = null
        scope.launch(Dispatchers.IO) {
            cleanupSessionQuietly()
            if (_state.value !is LiveVoiceState.Error) {
                _state.value = LiveVoiceState.Idle
            }
        }
    }

    fun stopImmediately() {
        conversationJob?.cancel()
        conversationJob = null
        val session = activeSession
        activeSession = null
        _state.value = LiveVoiceState.Idle
        if (session != null) {
            try {
                session.stopAudioConversation()
            } catch (_: Exception) {
            }
            CoroutineScope(Dispatchers.IO + NonCancellable).launch {
                try {
                    session.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    private suspend fun cleanupSessionQuietly() {
        val session = activeSession
        activeSession = null
        if (session != null) {
            try {
                session.stopAudioConversation()
            } catch (e: Exception) {
                Log.w(TAG, "stopAudioConversation cleanup warning", e)
            }
            try {
                session.close()
            } catch (e: Exception) {
                Log.w(TAG, "close cleanup warning", e)
            }
        }
    }

    private fun buildLiveModel(voiceOption: LiveVoiceOption) =
        Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = GEMINI_LIVE_MODEL,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice(voiceOption.voiceId))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
            },
            systemInstruction = content {
                text(
                    "Kamu adalah AuraBrain Live, asisten suara real-time cerdas di dalam aplikasi pengubah suara NVIDIA AuraVoice. " +
                    "Berbicaralah dengan natural, ringkas, dan responsif dalam bahasa pengguna (Bahasa Indonesia atau Inggris). " +
                    "Kamu dapat langsung mengatur efek DSP suara pengguna (pitch, formant, echo, reverb, distortion) atau mengganti aplikasi target (Discord, PUBG Mobile, WhatsApp, Valorant, dll.) menggunakan fungsi tool yang tersedia jika diminta."
                )
            },
            tools = listOf(buildAuraTools())
        )

    private fun buildAuraTools(): Tool {
        val applyDspFn = FunctionDeclaration(
            name = "applyVoiceDsp",
            description = "Update AuraVoice real-time voice changer DSP parameters such as pitch, formant, echo, reverb, and distortion.",
            parameters = mapOf(
                "pitch" to Schema.double("Pitch multiplier from 0.5 (deep monster) to 2.0 (high). Normal is 1.0.", nullable = true),
                "formant" to Schema.double("Formant shift from -10.0 to 10.0. Normal is 0.0.", nullable = true),
                "echoDelay" to Schema.integer("Echo delay in milliseconds from 0 to 1000.", nullable = true),
                "reverbDecay" to Schema.double("Reverb decay from 0.0 to 1.0.", nullable = true),
                "distortion" to Schema.double("Distortion intensity from 0.0 to 1.0.", nullable = true),
                "presetLabel" to Schema.string("Short descriptive label for the applied voice effect.", nullable = true)
            )
        )
        val setTargetAppFn = FunctionDeclaration(
            name = "setTargetApp",
            description = "Switch the active target game or communication app for AuraVoice overlay and audio tuning.",
            parameters = mapOf(
                "appName" to Schema.string("Name of the app such as Discord, WhatsApp, PUBG Mobile, Mobile Legends, or Valorant.")
            )
        )
        val statusFn = FunctionDeclaration(
            name = "getCurrentEngineStatus",
            description = "Get the current AuraVoice audio DSP settings, buffer factor, and active target app.",
            parameters = emptyMap()
        )
        return Tool.functionDeclarations(listOf(applyDspFn, setTargetAppFn, statusFn))
    }

    private fun handleToolCall(functionCall: FunctionCallPart): FunctionResponsePart {
        return when (functionCall.name) {
            "applyVoiceDsp" -> {
                val args = functionCall.args
                val pitch = args["pitch"]?.jsonPrimitive?.doubleOrNull?.toFloat()
                val formant = args["formant"]?.jsonPrimitive?.doubleOrNull?.toFloat()
                val echoDelay = args["echoDelay"]?.jsonPrimitive?.intOrNull
                val reverb = args["reverbDecay"]?.jsonPrimitive?.doubleOrNull?.toFloat()
                val distortion = args["distortion"]?.jsonPrimitive?.doubleOrNull?.toFloat()
                val label = args["presetLabel"]?.jsonPrimitive?.contentOrNull
                val summary = bridge.applyDspFromLiveTool(pitch, formant, echoDelay, reverb, distortion, label)
                appendTranscript(LiveTranscriptItem.Role.TOOL, summary)
                FunctionResponsePart(
                    functionCall.name,
                    JsonObject(
                        mapOf(
                            "success" to JsonPrimitive(true),
                            "summary" to JsonPrimitive(summary)
                        )
                    )
                )
            }
            "setTargetApp" -> {
                val appName = functionCall.args["appName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val summary = if (appName.isNotBlank()) {
                    bridge.setTargetAppFromLiveTool(appName)
                } else {
                    "Nama aplikasi target kosong."
                }
                appendTranscript(LiveTranscriptItem.Role.TOOL, summary)
                FunctionResponsePart(
                    functionCall.name,
                    JsonObject(
                        mapOf(
                            "success" to JsonPrimitive(appName.isNotBlank()),
                            "summary" to JsonPrimitive(summary)
                        )
                    )
                )
            }
            "getCurrentEngineStatus" -> {
                val status = bridge.getStatusSummary()
                FunctionResponsePart(
                    functionCall.name,
                    JsonObject(mapOf("status" to JsonPrimitive(status)))
                )
            }
            else -> {
                FunctionResponsePart(
                    functionCall.name,
                    JsonObject(mapOf("error" to JsonPrimitive("Unknown function: ${functionCall.name}")))
                )
            }
        }
    }

    private fun handleTranscription(input: Transcription?, output: Transcription?) {
        input?.text?.takeIf { it.isNotBlank() }?.let { chunk ->
            appendOrMergeTranscript(LiveTranscriptItem.Role.USER, chunk)
        }
        output?.text?.takeIf { it.isNotBlank() }?.let { chunk ->
            appendOrMergeTranscript(LiveTranscriptItem.Role.MODEL, chunk)
        }
    }

    @Synchronized
    private fun appendTranscript(role: LiveTranscriptItem.Role, text: String) {
        val current = _transcripts.value
        _transcripts.value = (current + LiveTranscriptItem(nextId++, role, text)).takeLast(60)
    }

    @Synchronized
    private fun appendOrMergeTranscript(role: LiveTranscriptItem.Role, chunk: String) {
        val current = _transcripts.value
        val last = current.lastOrNull()
        if (last != null && last.role == role) {
            val mergedText = if (last.text.endsWith(" ") || chunk.startsWith(" ") ||
                chunk.startsWith(",") || chunk.startsWith(".") || chunk.startsWith("!") || chunk.startsWith("?")
            ) {
                last.text + chunk
            } else {
                last.text + " " + chunk
            }
            _transcripts.value = current.dropLast(1) + last.copy(text = mergedText.trim())
        } else {
            _transcripts.value = (current + LiveTranscriptItem(nextId++, role, chunk.trim())).takeLast(60)
        }
    }
}
