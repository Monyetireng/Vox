package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AuraAiRepository"
private const val DEFAULT_MODEL = "gemini-3.8-flash"
private const val AI_TIMEOUT_MS = 60_000L

data class AiGeneratedPreset(
    val name: String,
    val description: String,
    val iconName: String,
    val pitch: Float,
    val formant: Float,
    val echoDelay: Int,
    val reverbDecay: Float,
    val distortion: Float,
    val recommendedBufferFactor: Int,
    val enableAec: Boolean,
    val enableNoiseSuppression: Boolean,
    val voiceBoostGain: Float,
    val acousticReasoning: String
)

data class AiCalibrationAdvice(
    val vocalTone: String,
    val resonanceProfile: String,
    val recommendedPitch: Float,
    val recommendedFormant: Float,
    val recommendedEchoDelay: Int,
    val recommendedReverb: Float,
    val recommendedDistortion: Float,
    val recommendedBufferFactor: Int,
    val noiseGateThreshold: Int,
    val voiceBoostGain: Float,
    val diagnosticSummary: String
)

data class AiPluginBlueprint(
    val pluginName: String,
    val description: String,
    val algorithmType: Int, // 0=LFO Phaser, 1=Tube Overdrive, 2=Bitcrusher, 3=Tactical Megaphone
    val param1: Float,
    val param2: Float,
    val kotlinSnippet: String,
    val rationale: String
)

data class AiChatTurn(
    val isUser: Boolean,
    val text: String,
    val suggestedPreset: AiGeneratedPreset? = null
)

sealed interface AiUiState<out T> {
    data object Idle : AiUiState<Nothing>
    data object Loading : AiUiState<Nothing>
    data class Streaming(val text: String) : AiUiState<Nothing>
    data class Success<T>(val data: T) : AiUiState<T>
    data class Error(val message: String) : AiUiState<Nothing>
}

class AuraAiRepository {

    // 1. Structured Preset & DSP Architect Model
    private val presetSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Short, memorable Indonesian/English voice preset name (max 28 chars)"),
            "description" to Schema.string(description = "Concise 1-sentence description of the vocal texture"),
            "iconName" to Schema.enumeration(
                values = listOf("robot", "helium", "demon", "radio", "reverb", "anime", "plugin", "custom"),
                description = "Icon category matching the vocal style"
            ),
            "pitch" to Schema.double(description = "Pitch multiplier from 0.5 (deep monster) to 2.0 (very high). Normal = 1.0"),
            "formant" to Schema.double(description = "Formant shift from -10.0 (heavy chest) to 10.0 (bright/thin). Normal = 0.0"),
            "echoDelay" to Schema.integer(description = "Echo delay in milliseconds from 0 to 1000"),
            "reverbDecay" to Schema.double(description = "Reverb room decay from 0.0 to 1.0"),
            "distortion" to Schema.double(description = "Soft-clipping distortion intensity from 0.0 to 1.0"),
            "recommendedBufferFactor" to Schema.integer(description = "Buffer stability factor: 1 (ultra low latency), 2 (balanced), or 4 (poor wifi/high load)"),
            "enableAec" to Schema.boolean(description = "Whether hardware acoustic echo cancellation should be active"),
            "enableNoiseSuppression" to Schema.boolean(description = "Whether software noise gate should be active"),
            "voiceBoostGain" to Schema.double(description = "Microphone input gain boost from 1.0 to 3.0"),
            "acousticReasoning" to Schema.string(description = "Clear Indonesian explanation (2-3 sentences) of how these DSP settings produce the requested voice")
        )
    )

    private val presetModel by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = presetSchema
                temperature = 0.6f
            },
            systemInstruction = content {
                text(
                    "Kamu adalah otak rekayasa suara (AI Acoustic Brain) di aplikasi Android NVIDIA AuraVoice. " +
                    "Tugasmu menerjemahkan deskripsi suara pengguna menjadi parameter DSP real-time yang akurat dan musikal/realistis. " +
                    "Selalu patuhi rentang angka: pitch (0.5..2.0), formant (-10.0..10.0), echoDelay (0..1000), reverbDecay (0.0..1.0), distortion (0.0..1.0), voiceBoostGain (1.0..3.0), recommendedBufferFactor (1, 2, atau 4)."
                )
            }
        )
    }

    // 2. Structured Acoustic Calibration & Target App Adaptation Model
    private val calibrationSchema = Schema.obj(
        properties = mapOf(
            "vocalTone" to Schema.string(description = "Classified vocal register, e.g., Deep Bass, Baritone, Warm Tenor, Clear Alto, Crisp Soprano"),
            "resonanceProfile" to Schema.string(description = "Short resonance profile label, e.g., Velvet Core, Metallic Presence, Warm Depth"),
            "recommendedPitch" to Schema.double(description = "Optimal pitch multiplier 0.5..2.0"),
            "recommendedFormant" to Schema.double(description = "Optimal formant shift -10.0..10.0"),
            "recommendedEchoDelay" to Schema.integer(description = "Optimal echo delay ms 0..1000"),
            "recommendedReverb" to Schema.double(description = "Optimal reverb decay 0.0..1.0"),
            "recommendedDistortion" to Schema.double(description = "Optimal distortion 0.0..1.0"),
            "recommendedBufferFactor" to Schema.integer(description = "Recommended buffer factor: 1, 2, or 4"),
            "noiseGateThreshold" to Schema.integer(description = "PCM 16-bit noise gate threshold from 100 to 600"),
            "voiceBoostGain" to Schema.double(description = "Recommended mic gain multiplier 1.0..3.0"),
            "diagnosticSummary" to Schema.string(description = "Concise Indonesian acoustic diagnosis explaining the calibration and target app tuning")
        )
    )

    private val calibrationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = calibrationSchema
                temperature = 0.4f
            },
            systemInstruction = content {
                text(
                    "Kamu adalah AI Acoustic Engineer untuk NVIDIA AuraVoice. Analisis metrik mikrofon nyata (F0 Hz, Noise Floor dB, RMS), " +
                    "perangkat keras Android, dan aplikasi target (Discord, Valorant, WhatsApp, PUBG Mobile, dll.) untuk menghasilkan profil kalibrasi & adaptasi DSP optimal dalam bahasa Indonesia."
                )
            }
        )
    }

    // 3. Structured Custom DSP Plugin Architect Model
    private val pluginSchema = Schema.obj(
        properties = mapOf(
            "pluginName" to Schema.string(description = "Catchy plugin name (max 30 chars)"),
            "description" to Schema.string(description = "Short Indonesian description of the audio effect"),
            "algorithmType" to Schema.integer(description = "Must be 0 (LFO Phaser), 1 (Tube Overdrive), 2 (Lo-Fi Bitcrusher), or 3 (Tactical Megaphone)"),
            "param1" to Schema.double(description = "Primary normalized parameter from 0.0 to 1.0"),
            "param2" to Schema.double(description = "Secondary normalized parameter from 0.0 to 1.0"),
            "kotlinSnippet" to Schema.string(description = "Clean illustrative Kotlin DSP process(input: ShortArray) function showing the math"),
            "rationale" to Schema.string(description = "Concise Indonesian explanation of how this DSP algorithm shapes the signal")
        )
    )

    private val pluginModel by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = pluginSchema
                temperature = 0.5f
            },
            systemInstruction = content {
                text(
                    "Kamu adalah AI DSP Plugin Architect di NVIDIA AuraVoice SDK. Petakan permintaan efek suara menjadi salah satu dari 4 algoritma DSP native: " +
                    "0 = LFO Phaser, 1 = Tube Overdrive, 2 = Lo-Fi Bitcrusher, 3 = Tactical Bandpass Megaphone. Berikan parameter ternormalisasi 0.0..1.0."
                )
            }
        )
    }

    // 4. Streaming Co-Pilot & Acoustic Insights Model
    private val assistantModel by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_MODEL,
            generationConfig = generationConfig {
                temperature = 0.7f
            },
            systemInstruction = content {
                text(
                    "Kamu adalah AuraBrain, otak kecerdasan buatan (Gemini AI) di dalam aplikasi pengubah suara real-time NVIDIA AuraVoice. " +
                    "Jawab dengan ringkas, teknis namun mudah dipahami dalam Bahasa Indonesia. Kamu memahami DSP audio (pitch, formant, echo, reverb, distortion, noise gate, buffer latency, AAudio, OpenSL ES), " +
                    "routing game & Discord, serta cara mengoptimalkan suara untuk kebutuhan streaming, gaming, atau privasi. " +
                    "Jika menyarankan setelan suara tertentu, sebutkan angka Pitch, Formant, Echo, Reverb, dan Distortion secara spesifik."
                )
            }
        )
    }

    suspend fun generateVoicePreset(userPrompt: String, currentContext: String): AiGeneratedPreset {
        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                presetModel.generateContent(
                    "Konteks mesin audio saat ini: $currentContext\n\n" +
                    "Permintaan pengguna: \"$userPrompt\"\n" +
                    "Hasilkan preset DSP yang paling sesuai."
                )
            }
            val jsonText = response.text ?: throw IllegalStateException("Gemini AI mengembalikan respons kosong.")
            val json = JSONObject(jsonText)

            val rawBuffer = json.optInt("recommendedBufferFactor", 1)
            val normalizedBuffer = when {
                rawBuffer >= 3 -> 4
                rawBuffer == 2 -> 2
                else -> 1
            }

            AiGeneratedPreset(
                name = json.getString("name").take(32),
                description = json.getString("description"),
                iconName = json.optString("iconName", "custom"),
                pitch = json.getDouble("pitch").toFloat().coerceIn(0.5f, 2.0f),
                formant = json.getDouble("formant").toFloat().coerceIn(-10.0f, 10.0f),
                echoDelay = json.getInt("echoDelay").coerceIn(0, 1000),
                reverbDecay = json.getDouble("reverbDecay").toFloat().coerceIn(0.0f, 1.0f),
                distortion = json.getDouble("distortion").toFloat().coerceIn(0.0f, 1.0f),
                recommendedBufferFactor = normalizedBuffer,
                enableAec = json.optBoolean("enableAec", true),
                enableNoiseSuppression = json.optBoolean("enableNoiseSuppression", true),
                voiceBoostGain = json.optDouble("voiceBoostGain", 1.0).toFloat().coerceIn(1.0f, 3.0f),
                acousticReasoning = json.optString("acousticReasoning", "Parameter DSP dioptimalkan oleh Gemini AI.")
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "generateVoicePreset timed out", e)
            throw IllegalStateException("Permintaan ke Gemini AI melebihi batas waktu 60 detik. Silakan coba lagi.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "generateVoicePreset failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Gagal menghasilkan preset dari Gemini AI.", e)
        }
    }

    suspend fun analyzeCalibrationAndAdapt(
        measuredF0Hz: Int,
        noiseFloorDb: Int,
        rmsNormalized: Float,
        micCaptured: Boolean,
        deviceInfo: String,
        targetApp: String
    ): AiCalibrationAdvice {
        return try {
            val prompt = buildString {
                appendLine("Data Pengukuran Mikrofon Nyata:")
                appendLine("- Sinyal Mikrofon Terdeteksi: $micCaptured")
                appendLine("- Estimasi Fundamental Frequency (F0): ${if (measuredF0Hz > 0) "$measuredF0Hz Hz" else "Suara hening / belum terdeteksi"}")
                appendLine("- Noise Floor Ruangan: $noiseFloorDb dB")
                appendLine("- RMS Amplitudo: ${String.format("%.3f", rmsNormalized)}")
                appendLine("- Perangkat: $deviceInfo")
                appendLine("- Aplikasi Target: $targetApp")
                appendLine()
                appendLine("Klasifikasikan karakter vokal (jika F0=0 atau hening, berikan profil baseline netral yang aman untuk perangkat & target app tersebut) dan rekomendasikan tuning DSP + noise gate + buffer factor terbaik.")
            }

            val response = withTimeout(AI_TIMEOUT_MS) {
                calibrationModel.generateContent(prompt)
            }
            val jsonText = response.text ?: throw IllegalStateException("Gemini AI mengembalikan respons kosong.")
            val json = JSONObject(jsonText)

            val rawBuf = json.optInt("recommendedBufferFactor", 1)
            val normBuf = when {
                rawBuf >= 3 -> 4
                rawBuf == 2 -> 2
                else -> 1
            }

            AiCalibrationAdvice(
                vocalTone = json.getString("vocalTone"),
                resonanceProfile = json.getString("resonanceProfile"),
                recommendedPitch = json.getDouble("recommendedPitch").toFloat().coerceIn(0.5f, 2.0f),
                recommendedFormant = json.getDouble("recommendedFormant").toFloat().coerceIn(-10.0f, 10.0f),
                recommendedEchoDelay = json.getInt("recommendedEchoDelay").coerceIn(0, 1000),
                recommendedReverb = json.getDouble("recommendedReverb").toFloat().coerceIn(0.0f, 1.0f),
                recommendedDistortion = json.getDouble("recommendedDistortion").toFloat().coerceIn(0.0f, 1.0f),
                recommendedBufferFactor = normBuf,
                noiseGateThreshold = json.optInt("noiseGateThreshold", 220).coerceIn(100, 600),
                voiceBoostGain = json.optDouble("voiceBoostGain", 1.0).toFloat().coerceIn(1.0f, 3.0f),
                diagnosticSummary = json.getString("diagnosticSummary")
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "analyzeCalibrationAndAdapt timed out", e)
            throw IllegalStateException("Analisis kalibrasi Gemini AI timeout (60 detik).", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "analyzeCalibrationAndAdapt failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Gagal menganalisis kalibrasi via Gemini AI.", e)
        }
    }

    suspend fun architectCustomDspPlugin(prompt: String): AiPluginBlueprint {
        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                pluginModel.generateContent(
                    "Rancang plugin DSP real-time berdasarkan permintaan: \"$prompt\""
                )
            }
            val jsonText = response.text ?: throw IllegalStateException("Gemini AI mengembalikan respons kosong.")
            val json = JSONObject(jsonText)

            AiPluginBlueprint(
                pluginName = json.getString("pluginName").take(32),
                description = json.getString("description"),
                algorithmType = json.getInt("algorithmType").coerceIn(0, 3),
                param1 = json.getDouble("param1").toFloat().coerceIn(0f, 1f),
                param2 = json.getDouble("param2").toFloat().coerceIn(0f, 1f),
                kotlinSnippet = json.getString("kotlinSnippet"),
                rationale = json.getString("rationale")
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "architectCustomDspPlugin timed out", e)
            throw IllegalStateException("Perancangan plugin Gemini AI timeout (60 detik).", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "architectCustomDspPlugin failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Gagal merancang plugin DSP via Gemini AI.", e)
        }
    }

    fun streamBrainAssistant(
        userMessage: String,
        appContextSummary: String,
        history: List<AiChatTurn>
    ): Flow<String> = flow {
        val chatHistory = history.takeLast(8).map { turn ->
            content(if (turn.isUser) "user" else "model") {
                text(turn.text)
            }
        }
        val chat = assistantModel.startChat(history = chatHistory)
        val enrichedPrompt = """
            [Status Mesin AuraVoice Saat Ini]
            $appContextSummary

            [Pertanyaan / Perintah Pengguna]
            $userMessage
        """.trimIndent()

        val accumulated = StringBuilder()
        withTimeout(AI_TIMEOUT_MS) {
            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val part = chunk.text.orEmpty()
                if (part.isNotEmpty()) {
                    accumulated.append(part)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("Gemini AI tidak mengembalikan teks jawaban.")
        }
    }

    suspend fun generateTelemetryInsights(
        statsSummary: String,
        telemetryLogsSummary: String,
        currentConfig: String
    ): String {
        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                assistantModel.generateContent(
                    """
                    Analisis kondisi sistem & riwayat penggunaan AuraVoice berikut, lalu berikan ringkasan cerdas 3 poin singkat (maksimal 90 kata total) dalam Bahasa Indonesia berisi evaluasi latensi/stabilitas dan saran preset/tuning terbaik:

                    Konfigurasi Aktif: $currentConfig
                    Statistik Penggunaan: $statsSummary
                    Log Telemetri Terbaru: $telemetryLogsSummary
                    """.trimIndent()
                )
            }
            response.text?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gemini AI mengembalikan ringkasan kosong.")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "generateTelemetryInsights timed out", e)
            throw IllegalStateException("Analisis telemetri Gemini AI timeout (60 detik).", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "generateTelemetryInsights failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Gagal menghasilkan wawasan AI.", e)
        }
    }
}
