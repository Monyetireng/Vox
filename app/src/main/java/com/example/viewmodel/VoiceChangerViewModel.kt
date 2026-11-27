package com.example.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.FloatingOverlayService
import com.example.ai.AiCalibrationAdvice
import com.example.ai.AiChatTurn
import com.example.ai.AiGeneratedPreset
import com.example.ai.AiPluginBlueprint
import com.example.ai.AiUiState
import com.example.ai.AuraAiRepository
import com.example.ai.AuraLiveVoiceManager
import com.example.ai.LiveTranscriptItem
import com.example.ai.LiveVoiceEngineBridge
import com.example.ai.LiveVoiceOption
import com.example.ai.LiveVoiceState
import com.example.audio.AudioProcessor
import com.example.audio.CustomCreatedSdkPlugin
import com.example.audio.ThirdPartyPluginRegistry
import com.example.audio.VoiceSelfAdaptationEngine
import com.example.data.AppDatabase
import com.example.data.CloudDspPlugin
import com.example.data.CloudPreset
import com.example.data.CloudUiState
import com.example.data.CloudUsageStat
import com.example.data.FirestoreVoiceRepository
import com.example.data.Preset
import com.example.data.UsageStats
import com.example.data.UserProfile
import com.example.data.VoicePlugin
import com.example.data.VoiceRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileWriter
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val TAG = "VoiceChangerViewModel"

class VoiceChangerViewModel(
    application: Application,
    private val firestoreRepository: FirestoreVoiceRepository,
    val currentUserId: String
) : ViewModel() {

    companion object {
        @Volatile
        var activeInstance: VoiceChangerViewModel? = null
    }

    private val context = application.applicationContext
    private val database = AppDatabase.getDatabase(context)
    private val repository = VoiceRepository(database)
    private val aiRepository = AuraAiRepository()

    val audioProcessor = AudioProcessor()

    private val liveVoiceManager = AuraLiveVoiceManager(
        context = context,
        bridge = object : LiveVoiceEngineBridge {
            override fun getStatusSummary(): String = buildEngineContextSummary()

            override fun applyDspFromLiveTool(
                pitch: Float?,
                formant: Float?,
                echoDelay: Int?,
                reverbDecay: Float?,
                distortion: Float?,
                presetLabel: String?
            ): String {
                val appliedPitch = (pitch ?: _pitchState.value).coerceIn(0.5f, 2.0f)
                val appliedFormant = (formant ?: _formantState.value).coerceIn(-10f, 10f)
                val appliedEcho = (echoDelay ?: _echoDelayState.value).coerceIn(0, 1000)
                val appliedReverb = (reverbDecay ?: _reverbDecayState.value).coerceIn(0f, 1f)
                val appliedDistort = (distortion ?: _distortionState.value).coerceIn(0f, 1f)

                _pitchState.value = appliedPitch
                audioProcessor.currentPitch = appliedPitch
                _formantState.value = appliedFormant
                audioProcessor.currentFormant = appliedFormant
                _echoDelayState.value = appliedEcho
                audioProcessor.currentEchoDelay = appliedEcho
                _reverbDecayState.value = appliedReverb
                audioProcessor.currentReverbDecay = appliedReverb
                _distortionState.value = appliedDistort
                audioProcessor.currentDistortion = appliedDistort
                _activePresetId.value = null
                _activeCloudPresetId.value = null

                viewModelScope.launch {
                    pushOverlayState()
                }
                val label = presetLabel?.takeIf { it.isNotBlank() } ?: "Live AI Tuning"
                VoiceSelfAdaptationEngine.logEvent("GEMINI_LIVE_TOOL: $label (Pitch=$appliedPitch, Formant=$appliedFormant, Echo=${appliedEcho}ms)")
                return "DSP '$label' diterapkan: Pitch=${String.format(Locale.US, "%.2f", appliedPitch)}x, Formant=${String.format(Locale.US, "%.1f", appliedFormant)}, Echo=${appliedEcho}ms, Reverb=${(appliedReverb * 100).toInt()}%, Distorsi=${(appliedDistort * 100).toInt()}%"
            }

            override fun setTargetAppFromLiveTool(appName: String): String {
                val trimmed = appName.trim()
                if (trimmed.isNotEmpty()) {
                    viewModelScope.launch {
                        if (!_targetAppsList.value.contains(trimmed)) {
                            addCustomTargetApp(trimmed)
                        } else {
                            setTargetOverlayApp(trimmed)
                        }
                    }
                }
                return "Aplikasi target diarahkan ke $trimmed."
            }
        }
    )

    val liveVoiceState: StateFlow<LiveVoiceState> = liveVoiceManager.state
    val liveSelectedVoice: StateFlow<LiveVoiceOption> = liveVoiceManager.selectedVoice
    val liveTranscripts: StateFlow<List<LiveTranscriptItem>> = liveVoiceManager.transcripts
    private val prefs = application.getSharedPreferences(
        "auravoice_prefs_${currentUserId.take(12)}",
        Context.MODE_PRIVATE
    )

    // Local Room Database Flows
    val allPresets: StateFlow<List<Preset>> = repository.allPresets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allStats: StateFlow<List<UsageStats>> = repository.allStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPlugins: StateFlow<List<VoicePlugin>> = repository.allPlugins
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Cloud Firestore Real-time Flows (Two-tier Flow unwrapping)
    val cloudProfileState: StateFlow<CloudUiState<UserProfile?>> =
        firestoreRepository.observeUserProfile(currentUserId).toCloudUiState("profil pengguna")

    val cloudPresetsState: StateFlow<CloudUiState<List<CloudPreset>>> =
        firestoreRepository.observeCloudPresets(currentUserId).toCloudUiState("preset cloud")

    val cloudStatsState: StateFlow<CloudUiState<List<CloudUsageStat>>> =
        firestoreRepository.observeCloudUsageStats(currentUserId).toCloudUiState("statistik cloud")

    val cloudPluginsState: StateFlow<CloudUiState<List<CloudDspPlugin>>> =
        firestoreRepository.observeCloudDspPlugins(currentUserId).toCloudUiState("plugin DSP cloud")

    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

    // DSP Filter States
    private val _pitchState = MutableStateFlow(1.0f)
    val pitchState = _pitchState.asStateFlow()

    private val _formantState = MutableStateFlow(0.0f)
    val formantState = _formantState.asStateFlow()

    private val _echoDelayState = MutableStateFlow(0)
    val echoDelayState = _echoDelayState.asStateFlow()

    private val _reverbDecayState = MutableStateFlow(0.0f)
    val reverbDecayState = _reverbDecayState.asStateFlow()

    private val _distortionState = MutableStateFlow(0.0f)
    val distortionState = _distortionState.asStateFlow()

    // Hardware & Audio Engine States
    private val _selectedEngine = MutableStateFlow("AAudio Engine")
    val selectedEngine = _selectedEngine.asStateFlow()

    private val _bufferFactor = MutableStateFlow(1)
    val bufferFactor = _bufferFactor.asStateFlow()

    private val _isAecEnabled = MutableStateFlow(true)
    val isAecEnabled = _isAecEnabled.asStateFlow()

    private val _isNsEnabled = MutableStateFlow(true)
    val isNsEnabled = _isNsEnabled.asStateFlow()

    private val _voiceBoostGain = MutableStateFlow(1.0f)
    val voiceBoostGain = _voiceBoostGain.asStateFlow()

    // Live Audio Loopback & Recorder
    private val _isLiveEnabled = MutableStateFlow(false)
    val isLiveEnabled = _isLiveEnabled.asStateFlow()

    val liveVolumePercent: StateFlow<Float> = audioProcessor.liveVolumePercent
    val recordingProgress: StateFlow<AudioProcessor.RecorderState> = audioProcessor.recorderState
    val isPlayingRecorded: StateFlow<Boolean> = audioProcessor.isPlayingRecorded

    private val _activePresetId = MutableStateFlow<Int?>(null)
    val activePresetId = _activePresetId.asStateFlow()

    private val _activeCloudPresetId = MutableStateFlow<String?>(null)
    val activeCloudPresetId = _activeCloudPresetId.asStateFlow()

    // Target Apps & Overlay States
    private val _targetAppsList = MutableStateFlow<List<String>>(emptyList())
    val targetAppsList = _targetAppsList.asStateFlow()

    private val _isOverlayEnabled = MutableStateFlow(false)
    val isOverlayEnabled = _isOverlayEnabled.asStateFlow()

    private val _overlayAlpha = MutableStateFlow(0.8f)
    val overlayAlpha = _overlayAlpha.asStateFlow()

    private val _targetOverlayApp = MutableStateFlow(prefs.getString("target_overlay_app", "Discord") ?: "Discord")
    val targetOverlayApp = _targetOverlayApp.asStateFlow()

    // Calibration States (Powered by Real Mic Metrics + Gemini AI + Firestore Sync)
    private val _calibratedVocalTone = MutableStateFlow(prefs.getString("vocal_tone", "Belum Dikalibrasi") ?: "Belum Dikalibrasi")
    val calibratedVocalTone = _calibratedVocalTone.asStateFlow()

    private val _calibratedPitchHz = MutableStateFlow(prefs.getInt("vocal_pitch_hz", 0))
    val calibratedPitchHz = _calibratedPitchHz.asStateFlow()

    private val _calibratedResonance = MutableStateFlow(prefs.getString("vocal_resonance", "Default") ?: "Default")
    val calibratedResonance = _calibratedResonance.asStateFlow()

    private val _calibratedNoiseDb = MutableStateFlow(prefs.getInt("vocal_noise_db", -50))
    val calibratedNoiseDb = _calibratedNoiseDb.asStateFlow()

    private val _calibrationSummary = MutableStateFlow(prefs.getString("vocal_ai_summary", "") ?: "")
    val calibrationSummary = _calibrationSummary.asStateFlow()

    private val _isCalibrating = MutableStateFlow(false)
    val isCalibrating = _isCalibrating.asStateFlow()

    private val _calibrationProgress = MutableStateFlow(0f)
    val calibrationProgress = _calibrationProgress.asStateFlow()

    private val _calibrationStatus = MutableStateFlow("")
    val calibrationStatus = _calibrationStatus.asStateFlow()

    private val _calibrationError = MutableStateFlow<String?>(null)
    val calibrationError = _calibrationError.asStateFlow()

    private val _isAutoAdaptationActive = MutableStateFlow(prefs.getBoolean("auto_adaptation_active", false))
    val isAutoAdaptationActive = _isAutoAdaptationActive.asStateFlow()

    // Gemini AI Brain States
    private val _aiPresetState = MutableStateFlow<AiUiState<AiGeneratedPreset>>(AiUiState.Idle)
    val aiPresetState: StateFlow<AiUiState<AiGeneratedPreset>> = _aiPresetState.asStateFlow()

    private val _aiPluginState = MutableStateFlow<AiUiState<AiPluginBlueprint>>(AiUiState.Idle)
    val aiPluginState: StateFlow<AiUiState<AiPluginBlueprint>> = _aiPluginState.asStateFlow()

    private val _aiInsightsState = MutableStateFlow<AiUiState<String>>(AiUiState.Idle)
    val aiInsightsState: StateFlow<AiUiState<String>> = _aiInsightsState.asStateFlow()

    private val _chatHistory = MutableStateFlow<List<AiChatTurn>>(
        listOf(
            AiChatTurn(
                isUser = false,
                text = "Halo! Saya AuraBrain (Gemini AI), otak cerdas NVIDIA AuraVoice. Ceritakan karakter suara yang ingin Anda buat, atau tanyakan cara tuning audio untuk Discord & game favorit Anda."
            )
        )
    )
    val chatHistory: StateFlow<List<AiChatTurn>> = _chatHistory.asStateFlow()

    private val _chatStreamState = MutableStateFlow<AiUiState<String>>(AiUiState.Idle)
    val chatStreamState: StateFlow<AiUiState<String>> = _chatStreamState.asStateFlow()

    // Backup & Integrity States
    private val _isExportingBackup = MutableStateFlow(false)
    val isExportingBackup = _isExportingBackup.asStateFlow()

    private val _autoBackupEnabled = MutableStateFlow(prefs.getBoolean("auto_backup", true))
    val autoBackupEnabled = _autoBackupEnabled.asStateFlow()

    private val _lastBackupTime = MutableStateFlow(prefs.getString("last_backup", "Belum dibuat") ?: "Belum dibuat")
    val lastBackupTime = _lastBackupTime.asStateFlow()

    private val _lastBackupChecksum = MutableStateFlow(prefs.getString("last_backup_sha", "") ?: "")
    val lastBackupChecksum = _lastBackupChecksum.asStateFlow()

    private val _pluginRefreshCounter = MutableStateFlow(0)
    val pluginRefreshCounter = _pluginRefreshCounter.asStateFlow()

    private val overlayReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                "com.example.CYCLE_EFFECT" -> {
                    val presetsList = allPresets.value
                    if (presetsList.isNotEmpty()) {
                        val currentId = _activePresetId.value
                        val currentIndex = presetsList.indexOfFirst { it.id == currentId }
                        val nextIndex = (currentIndex + 1) % presetsList.size
                        selectPreset(presetsList[nextIndex])
                    }
                }
                "com.example.TOGGLE_LIVE_SPEECH" -> toggleLiveLoopback()
            }
        }
    }

    init {
        activeInstance = this
        viewModelScope.launch {
            repository.initializeDefaultDataIfEmpty()
        }
        initializeCloudSync()

        val savedApps = prefs.getStringSet("target_apps_list", null)
        if (savedApps != null && savedApps.isNotEmpty()) {
            _targetAppsList.value = savedApps.toList().sorted()
        } else {
            val defaults = listOf("Discord", "WhatsApp", "PUBG Mobile", "Mobile Legends", "Valorant", "Telegram", "Zoom", "Line")
            _targetAppsList.value = defaults
            prefs.edit().putStringSet("target_apps_list", defaults.toSet()).apply()
        }

        val filter = IntentFilter().apply {
            addAction("com.example.CYCLE_EFFECT")
            addAction("com.example.TOGGLE_LIVE_SPEECH")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(overlayReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(overlayReceiver, filter)
        }
    }

    private fun initializeCloudSync() {
        val user = Firebase.auth.currentUser
        viewModelScope.launch {
            val result = firestoreRepository.ensureUserProfile(
                displayName = user?.displayName ?: "AuraVoice User",
                photoUrl = user?.photoUrl?.toString(),
                targetOverlayApp = _targetOverlayApp.value,
                calibratedVocalTone = _calibratedVocalTone.value,
                calibratedPitchHz = _calibratedPitchHz.value,
                calibratedResonance = _calibratedResonance.value,
                calibratedNoiseDb = _calibratedNoiseDb.value,
                autoAdaptationEnabled = _isAutoAdaptationActive.value
            )
            result.onFailure { _cloudSyncError.value = it.localizedMessage }
        }

        // Hydrate cloud profile preferences & cloud DSP plugins into local state
        viewModelScope.launch {
            cloudProfileState.collect { state ->
                if (state is CloudUiState.Success && state.data != null) {
                    val profile = state.data
                    if (_calibratedVocalTone.value == "Belum Dikalibrasi" &&
                        profile.calibratedVocalTone != "Belum Dikalibrasi"
                    ) {
                        _calibratedVocalTone.value = profile.calibratedVocalTone
                        _calibratedPitchHz.value = profile.calibratedPitchHz.toInt()
                        _calibratedResonance.value = profile.calibratedResonance
                        _calibratedNoiseDb.value = profile.calibratedNoiseDb.toInt()
                        _targetOverlayApp.value = profile.targetOverlayApp
                        _isAutoAdaptationActive.value = profile.autoAdaptationEnabled
                    }
                }
            }
        }

        viewModelScope.launch {
            cloudPluginsState.collect { state ->
                if (state is CloudUiState.Success) {
                    var hydratedAny = false
                    state.data.forEach { cloudPlugin ->
                        if (ThirdPartyPluginRegistry.findById(cloudPlugin.id) == null) {
                            val algoInt = when (cloudPlugin.algorithmType) {
                                "PHASER_SWEEP" -> 0
                                "SOFT_OVERDRIVE" -> 1
                                "BITCRUSHER" -> 2
                                "MEGAPHONE_BANDPASS" -> 3
                                else -> 1
                            }
                            val plugin = CustomCreatedSdkPlugin(
                                id = cloudPlugin.id,
                                name = cloudPlugin.name,
                                description = cloudPlugin.description,
                                developer = cloudPlugin.developer,
                                algorithmType = algoInt,
                                param1 = cloudPlugin.param1.toFloat(),
                                param2 = cloudPlugin.param2.toFloat()
                            ).apply {
                                isEnabled = cloudPlugin.pluginEnabled
                            }
                            ThirdPartyPluginRegistry.register(plugin)
                            hydratedAny = true
                        }
                    }
                    if (hydratedAny) {
                        _pluginRefreshCounter.value += 1
                    }
                }
            }
        }
    }

    private fun <T> Flow<T>.toCloudUiState(label: String): StateFlow<CloudUiState<T>> =
        this.map<T, CloudUiState<T>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Gagal memuat $label dari Cloud."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading
            )

    fun stopEngineAndOverlayForSignOut() {
        liveVoiceManager.stopImmediately()
        audioProcessor.stopLiveLoopback()
        _isLiveEnabled.value = false
        if (_isOverlayEnabled.value) {
            _isOverlayEnabled.value = false
            try {
                context.stopService(Intent(context, FloatingOverlayService::class.java))
            } catch (_: Exception) {}
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeInstance = null
        liveVoiceManager.stopImmediately()
        try {
            context.unregisterReceiver(overlayReceiver)
        } catch (_: Exception) {}
        if (_isOverlayEnabled.value) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
        audioProcessor.stopLiveLoopback()
    }

    // ---------------- DSP PARAMETER CONTROLS ----------------
    fun setPitch(value: Float) {
        val clamped = value.coerceIn(0.5f, 2.0f)
        _pitchState.value = clamped
        audioProcessor.currentPitch = clamped
        _activePresetId.value = null
        _activeCloudPresetId.value = null
    }

    fun setFormant(value: Float) {
        val clamped = value.coerceIn(-10f, 10f)
        _formantState.value = clamped
        audioProcessor.currentFormant = clamped
        _activePresetId.value = null
        _activeCloudPresetId.value = null
    }

    fun setEchoDelay(value: Int) {
        val clamped = value.coerceIn(0, 1000)
        _echoDelayState.value = clamped
        audioProcessor.currentEchoDelay = clamped
        _activePresetId.value = null
        _activeCloudPresetId.value = null
    }

    fun setReverbDecay(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _reverbDecayState.value = clamped
        audioProcessor.currentReverbDecay = clamped
        _activePresetId.value = null
        _activeCloudPresetId.value = null
    }

    fun setDistortion(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _distortionState.value = clamped
        audioProcessor.currentDistortion = clamped
        _activePresetId.value = null
        _activeCloudPresetId.value = null
    }

    fun setBufferTuning(factor: Int) {
        val norm = when {
            factor >= 3 -> 4
            factor == 2 -> 2
            else -> 1
        }
        _bufferFactor.value = norm
        audioProcessor.selectedBufferSizeFactor = norm
    }

    fun setAudioEngine(name: String) {
        _selectedEngine.value = name
        audioProcessor.selectedEngineName = name
    }

    fun setAecEnabled(enabled: Boolean) {
        _isAecEnabled.value = enabled
        audioProcessor.isEchoCancellationEnabled = enabled
    }

    fun setNoiseSuppressionEnabled(enabled: Boolean) {
        _isNsEnabled.value = enabled
        audioProcessor.isNoiseSuppressionEnabled = enabled
        VoiceSelfAdaptationEngine.logEvent(
            "AI Noise Suppression: ${if (enabled) "AKTIF (Gate ${audioProcessor.noiseGateThreshold})" else "NONAKTIF"}"
        )
    }

    fun setVoiceBoostGain(gain: Float) {
        val clamped = gain.coerceIn(1.0f, 3.0f)
        _voiceBoostGain.value = clamped
        audioProcessor.voiceBoosterGain = clamped
    }

    fun selectPreset(preset: Preset) {
        _pitchState.value = preset.pitch
        audioProcessor.currentPitch = preset.pitch
        _formantState.value = preset.formant
        audioProcessor.currentFormant = preset.formant
        _echoDelayState.value = preset.echoDelay
        audioProcessor.currentEchoDelay = preset.echoDelay
        _reverbDecayState.value = preset.reverbDecay
        audioProcessor.currentReverbDecay = preset.reverbDecay
        _distortionState.value = preset.distortion
        audioProcessor.currentDistortion = preset.distortion
        _activePresetId.value = preset.id
        _activeCloudPresetId.value = null
        pushOverlayState()
    }

    fun selectCloudPreset(cloudPreset: CloudPreset) {
        val p = cloudPreset.pitch.toFloat().coerceIn(0.5f, 2.0f)
        val f = cloudPreset.formant.toFloat().coerceIn(-10f, 10f)
        val e = cloudPreset.echoDelay.toInt().coerceIn(0, 1000)
        val r = cloudPreset.reverbDecay.toFloat().coerceIn(0f, 1f)
        val d = cloudPreset.distortion.toFloat().coerceIn(0f, 1f)

        _pitchState.value = p
        audioProcessor.currentPitch = p
        _formantState.value = f
        audioProcessor.currentFormant = f
        _echoDelayState.value = e
        audioProcessor.currentEchoDelay = e
        _reverbDecayState.value = r
        audioProcessor.currentReverbDecay = r
        _distortionState.value = d
        audioProcessor.currentDistortion = d
        _activePresetId.value = null
        _activeCloudPresetId.value = cloudPreset.id
        pushOverlayState()
        Toast.makeText(context, "Preset Cloud '${cloudPreset.name}' aktif!", Toast.LENGTH_SHORT).show()
    }

    fun applyAiPresetToLiveEngine(aiPreset: AiGeneratedPreset, saveToLibrary: Boolean = false) {
        _pitchState.value = aiPreset.pitch
        audioProcessor.currentPitch = aiPreset.pitch
        _formantState.value = aiPreset.formant
        audioProcessor.currentFormant = aiPreset.formant
        _echoDelayState.value = aiPreset.echoDelay
        audioProcessor.currentEchoDelay = aiPreset.echoDelay
        _reverbDecayState.value = aiPreset.reverbDecay
        audioProcessor.currentReverbDecay = aiPreset.reverbDecay
        _distortionState.value = aiPreset.distortion
        audioProcessor.currentDistortion = aiPreset.distortion

        setBufferTuning(aiPreset.recommendedBufferFactor)
        setAecEnabled(aiPreset.enableAec)
        setNoiseSuppressionEnabled(aiPreset.enableNoiseSuppression)
        setVoiceBoostGain(aiPreset.voiceBoostGain)
        _activePresetId.value = null
        _activeCloudPresetId.value = null
        pushOverlayState()

        VoiceSelfAdaptationEngine.logEvent("GEMINI_BRAIN: Menerapkan profil '${aiPreset.name}' ke DSP live.")

        if (saveToLibrary) {
            createCustomPreset(aiPreset.name, aiPreset.description, aiPreset.iconName)
        } else {
            Toast.makeText(context, "Profil AI '${aiPreset.name}' diterapkan ke DSP!", Toast.LENGTH_SHORT).show()
        }
    }

    fun createCustomPreset(name: String, description: String, icon: String) {
        if (name.isBlank()) {
            Toast.makeText(context, "Nama preset tidak boleh kosong", Toast.LENGTH_SHORT).show()
            return
        }
        viewModelScope.launch {
            val cleanName = name.trim()
            val cleanDesc = description.ifBlank { "Preset suara kustom" }.trim()
            val p = Preset(
                name = cleanName,
                description = cleanDesc,
                iconName = icon,
                pitch = _pitchState.value,
                formant = _formantState.value,
                echoDelay = _echoDelayState.value,
                reverbDecay = _reverbDecayState.value,
                distortion = _distortionState.value,
                isCustom = true
            )
            val newId = repository.insertPreset(p).toInt()
            _activePresetId.value = newId

            val cloudResult = firestoreRepository.saveCloudPreset(
                name = cleanName,
                description = cleanDesc,
                iconName = icon,
                pitch = _pitchState.value,
                formant = _formantState.value,
                echoDelay = _echoDelayState.value,
                reverbDecay = _reverbDecayState.value,
                distortion = _distortionState.value
            )
            cloudResult.onSuccess {
                _cloudSyncError.value = null
                Toast.makeText(context, "Preset '$cleanName' disimpan & disinkronkan ke Cloud!", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                _cloudSyncError.value = err.localizedMessage
                Toast.makeText(context, "Preset tersimpan lokal (Cloud sync tertunda)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun deletePreset(id: Int) {
        viewModelScope.launch {
            repository.deletePreset(id)
            if (_activePresetId.value == id) {
                _activePresetId.value = null
            }
            Toast.makeText(context, "Preset lokal dihapus", Toast.LENGTH_SHORT).show()
        }
    }

    fun deleteCloudPreset(cloudPresetId: String) {
        viewModelScope.launch {
            val result = firestoreRepository.deleteCloudPreset(cloudPresetId)
            result.onSuccess {
                _cloudSyncError.value = null
                if (_activeCloudPresetId.value == cloudPresetId) {
                    _activeCloudPresetId.value = null
                }
                Toast.makeText(context, "Preset cloud dihapus", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                _cloudSyncError.value = err.localizedMessage
                Toast.makeText(context, "Gagal menghapus preset cloud: ${err.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---------------- GEMINI AI BRAIN ACTIONS ----------------
    fun generateAiVoicePreset(prompt: String, autoApply: Boolean = true) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            _aiPresetState.value = AiUiState.Error("Masukkan deskripsi karakter suara terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            _aiPresetState.value = AiUiState.Loading
            try {
                val contextInfo = buildEngineContextSummary()
                val generated = aiRepository.generateVoicePreset(clean, contextInfo)
                _aiPresetState.value = AiUiState.Success(generated)
                if (autoApply) {
                    applyAiPresetToLiveEngine(generated, saveToLibrary = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI preset synthesis failed", e)
                _aiPresetState.value = AiUiState.Error(e.localizedMessage ?: "Gagal memanggil Gemini AI.")
            }
        }
    }

    fun resetAiPresetState() {
        _aiPresetState.value = AiUiState.Idle
    }

    fun sendAuraBrainMessage(message: String) {
        val clean = message.trim()
        if (clean.isEmpty()) return

        val previousHistory = _chatHistory.value
        val updatedHistory = previousHistory + AiChatTurn(isUser = true, text = clean)
        _chatHistory.value = updatedHistory
        _chatStreamState.value = AiUiState.Loading

        viewModelScope.launch {
            try {
                val contextSummary = buildEngineContextSummary()
                var finalResponse = ""
                aiRepository.streamBrainAssistant(clean, contextSummary, previousHistory).collect { partial ->
                    finalResponse = partial
                    _chatStreamState.value = AiUiState.Streaming(partial)
                }
                if (finalResponse.isNotBlank()) {
                    _chatHistory.value = _chatHistory.value + AiChatTurn(isUser = false, text = finalResponse)
                    _chatStreamState.value = AiUiState.Success(finalResponse)
                } else {
                    _chatStreamState.value = AiUiState.Error("Gemini AI mengembalikan respons kosong.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AuraBrain chat failed", e)
                _chatStreamState.value = AiUiState.Error(e.localizedMessage ?: "Gagal terhubung ke AuraBrain.")
            }
        }
    }

    fun clearChatHistory() {
        _chatHistory.value = listOf(
            AiChatTurn(
                isUser = false,
                text = "Sesi AuraBrain direset. Siap membantu merancang suara, troubleshooting latensi, atau membuat plugin DSP baru!"
            )
        )
        _chatStreamState.value = AiUiState.Idle
    }

    // ---------------- GEMINI LIVE API (REAL-TIME VOICE CONVERSATION) ----------------
    fun selectLiveVoiceOption(option: LiveVoiceOption) {
        liveVoiceManager.selectVoice(option)
    }

    fun startGeminiLiveConversation() {
        if (_isLiveEnabled.value) {
            audioProcessor.stopLiveLoopback()
            _isLiveEnabled.value = false
            pushOverlayState()
        }
        liveVoiceManager.startConversation(viewModelScope)
    }

    fun stopGeminiLiveConversation() {
        liveVoiceManager.stopConversation(viewModelScope)
    }

    fun sendGeminiLiveText(text: String) {
        liveVoiceManager.sendTextPrompt(text, viewModelScope)
    }

    fun clearLiveTranscripts() {
        liveVoiceManager.clearTranscripts()
    }

    fun generateAiDspPlugin(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            _aiPluginState.value = AiUiState.Error("Tuliskan deskripsi efek plugin DSP yang ingin dirancang.")
            return
        }
        viewModelScope.launch {
            _aiPluginState.value = AiUiState.Loading
            try {
                val blueprint = aiRepository.architectCustomDspPlugin(clean)
                _aiPluginState.value = AiUiState.Success(blueprint)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI DSP plugin blueprint failed", e)
                _aiPluginState.value = AiUiState.Error(e.localizedMessage ?: "Gagal merancang plugin DSP.")
            }
        }
    }

    fun installAiPluginBlueprint(blueprint: AiPluginBlueprint, author: String = "AuraBrain Gemini AI") {
        val newPlugin = CustomCreatedSdkPlugin(
            id = "ai_sdk_${System.currentTimeMillis()}",
            name = blueprint.pluginName,
            description = blueprint.description,
            developer = author.ifBlank { "AuraBrain Gemini AI" },
            algorithmType = blueprint.algorithmType,
            param1 = blueprint.param1,
            param2 = blueprint.param2
        )
        ThirdPartyPluginRegistry.register(newPlugin)
        _pluginRefreshCounter.value += 1
        VoiceSelfAdaptationEngine.logEvent("GEMINI_SDK: Plugin '${blueprint.pluginName}' dikompilasi & dipasang ke pipeline DSP.")

        viewModelScope.launch {
            firestoreRepository.saveCloudDspPlugin(newPlugin)
                .onSuccess { _cloudSyncError.value = null }
                .onFailure { _cloudSyncError.value = it.localizedMessage }
        }
        Toast.makeText(context, "Plugin '${blueprint.pluginName}' aktif & disinkronkan!", Toast.LENGTH_SHORT).show()
    }

    fun toggleThirdPartyPlugin(pluginId: String, enabled: Boolean) {
        val plugin = ThirdPartyPluginRegistry.findById(pluginId) ?: return
        plugin.isEnabled = enabled
        _pluginRefreshCounter.value += 1
        VoiceSelfAdaptationEngine.logEvent("PLUGIN_HUB: '${plugin.name}' ${if (enabled) "DIAKTIFKAN" else "DIMATIKAN"}.")

        if (plugin is CustomCreatedSdkPlugin) {
            viewModelScope.launch {
                firestoreRepository.updateCloudDspPlugin(
                    pluginId = plugin.id,
                    pluginEnabled = enabled,
                    param1 = plugin.param1,
                    param2 = plugin.param2
                ).onFailure { _cloudSyncError.value = it.localizedMessage }
            }
        }
    }

    fun syncCustomPluginParamsToCloud(plugin: CustomCreatedSdkPlugin) {
        viewModelScope.launch {
            firestoreRepository.updateCloudDspPlugin(
                pluginId = plugin.id,
                pluginEnabled = plugin.isEnabled,
                param1 = plugin.param1,
                param2 = plugin.param2
            ).onFailure { _cloudSyncError.value = it.localizedMessage }
        }
    }

    fun deleteCustomCloudPlugin(pluginId: String) {
        ThirdPartyPluginRegistry.unregister(pluginId)
        _pluginRefreshCounter.value += 1
        viewModelScope.launch {
            firestoreRepository.deleteCloudDspPlugin(pluginId)
                .onSuccess {
                    _cloudSyncError.value = null
                    Toast.makeText(context, "Plugin cloud dihapus", Toast.LENGTH_SHORT).show()
                }
                .onFailure { _cloudSyncError.value = it.localizedMessage }
        }
    }

    fun generateAiSystemInsights() {
        viewModelScope.launch {
            _aiInsightsState.value = AiUiState.Loading
            try {
                val statsList = allStats.value
                val statsSummary = if (statsList.isEmpty()) {
                    "Belum ada sesi live tercatat."
                } else {
                    statsList.takeLast(7).joinToString("; ") {
                        "${it.dayOfWeek}: ${it.durationSeconds}s (${it.presetName} @ ${it.appsOverlaid})"
                    }
                }
                val logs = VoiceSelfAdaptationEngine.adaptationLogs.value
                val logsSummary = if (logs.isEmpty()) {
                    "Tidak ada anomali buffer atau fokus audio."
                } else {
                    logs.takeLast(6).joinToString(" | ")
                }
                val insights = aiRepository.generateTelemetryInsights(
                    statsSummary = statsSummary,
                    telemetryLogsSummary = logsSummary,
                    currentConfig = buildEngineContextSummary()
                )
                _aiInsightsState.value = AiUiState.Success(insights)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI telemetry insights failed", e)
                _aiInsightsState.value = AiUiState.Error(e.localizedMessage ?: "Gagal menganalisis telemetri sistem.")
            }
        }
    }

    private fun buildEngineContextSummary(): String {
        val activePresetName = allPresets.value.find { it.id == _activePresetId.value }?.name ?: "Kustom"
        return "Preset=$activePresetName, Pitch=${String.format(Locale.US, "%.2f", _pitchState.value)}x, " +
            "Formant=${String.format(Locale.US, "%.1f", _formantState.value)}, Echo=${_echoDelayState.value}ms, " +
            "Reverb=${(_reverbDecayState.value * 100).toInt()}%, Distortion=${(_distortionState.value * 100).toInt()}%, " +
            "Engine=${_selectedEngine.value}, Buffer=${_bufferFactor.value}x, AEC=${_isAecEnabled.value}, " +
            "NS=${_isNsEnabled.value}, Boost=${String.format(Locale.US, "%.1f", _voiceBoostGain.value)}x, " +
            "TargetApp=${_targetOverlayApp.value}, CalibratedTone=${_calibratedVocalTone.value} (${_calibratedPitchHz.value}Hz)"
    }

    // ---------------- LIVE MIC & RECORDING ----------------
    fun toggleLiveLoopback() {
        if (_isLiveEnabled.value) {
            audioProcessor.stopLiveLoopback()
            _isLiveEnabled.value = false
            Toast.makeText(context, "Live Voice Changer dimatikan", Toast.LENGTH_SHORT).show()
            pushOverlayState()
        } else {
            val success = audioProcessor.startLiveLoopback()
            if (success) {
                _isLiveEnabled.value = true
                Toast.makeText(context, "Live Voice Changer Aktif!", Toast.LENGTH_SHORT).show()
                pushOverlayState()

                viewModelScope.launch {
                    val activePresetStr = allPresets.value.find { it.id == _activePresetId.value }?.name ?: "Kustom AI"
                    val days = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
                    val dayIndex = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1
                    val currentDay = days.getOrElse(dayIndex) { "Hari Ini" }
                    repository.insertStats(
                        UsageStats(
                            dayOfWeek = currentDay,
                            durationSeconds = 45,
                            presetName = activePresetStr,
                            appsOverlaid = _targetOverlayApp.value
                        )
                    )
                    firestoreRepository.recordCloudUsageStat(
                        dayOfWeek = currentDay,
                        durationSeconds = 45,
                        presetName = activePresetStr,
                        appsOverlaid = _targetOverlayApp.value
                    ).onFailure { _cloudSyncError.value = it.localizedMessage }
                }
            } else {
                Toast.makeText(context, "Gagal memulai mikrofon. Pastikan izin RECORD_AUDIO diizinkan.", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun startStudioRecording(): Boolean {
        val started = audioProcessor.startRecordingStudio()
        if (!started) {
            Toast.makeText(context, "Izin mikrofon diperlukan untuk merekam suara.", Toast.LENGTH_SHORT).show()
        }
        return started
    }

    fun stopStudioRecording() = audioProcessor.stopRecordingStudio()
    fun deleteStudioRecording() = audioProcessor.deleteRecording()
    fun playStudioRecordedAltered() = audioProcessor.playAlteredRecording {}

    // ---------------- PLUGIN CATALOG ----------------
    fun toggleDownloadPlugin(plugin: VoicePlugin) {
        viewModelScope.launch {
            val nextState = !plugin.isDownloaded
            repository.updatePluginDownload(plugin.id, nextState)
            if (nextState) {
                Toast.makeText(context, "${plugin.name} dipasang ke pustaka preset!", Toast.LENGTH_SHORT).show()

                data class VoiceConfig(val p: Float, val f: Float, val e: Int, val r: Float, val d: Float)
                val config = when (plugin.id) {
                    "rvc_miku" -> VoiceConfig(1.5f, 4.0f, 0, 0.3f, 0.0f)
                    "rvc_goku" -> VoiceConfig(1.15f, -1.0f, 80, 0.2f, 0.1f)
                    "rvc_spongebob" -> VoiceConfig(1.45f, 3.5f, 0, 0.1f, 0.0f)
                    "rvc_plankton" -> VoiceConfig(1.05f, -2.0f, 100, 0.3f, 0.25f)
                    "rvc_squidward" -> VoiceConfig(0.9f, 1.5f, 0, 0.1f, 0.0f)
                    "rvc_arthur" -> VoiceConfig(0.82f, -4.5f, 0, 0.2f, 0.0f)
                    "rvc_duke" -> VoiceConfig(0.75f, -6.0f, 90, 0.25f, 0.35f)
                    "rvc_shadow" -> VoiceConfig(0.88f, -3.0f, 110, 0.4f, 0.1f)
                    "rvc_kanye" -> VoiceConfig(0.95f, -0.5f, 0, 0.4f, 0.0f)
                    "rvc_mj" -> VoiceConfig(1.35f, 2.0f, 0, 0.45f, 0.0f)
                    "rvc_ariana" -> VoiceConfig(1.4f, 2.5f, 0, 0.5f, 0.0f)
                    "rvc_drake" -> VoiceConfig(1.0f, 0.0f, 150, 0.35f, 0.0f)
                    "rvc_taylor" -> VoiceConfig(1.25f, 1.0f, 0, 0.4f, 0.0f)
                    "rvc_mrbeast" -> VoiceConfig(1.1f, 1.2f, 0, 0.2f, 0.0f)
                    "rvc_obama" -> VoiceConfig(0.9f, -2.5f, 0, 0.15f, 0.0f)
                    else -> VoiceConfig(1.1f, 1.0f, 120, 0.3f, 0.05f)
                }

                repository.insertPreset(
                    Preset(
                        name = plugin.name,
                        description = "Profil model: ${plugin.description}",
                        iconName = "plugin",
                        pitch = config.p,
                        formant = config.f,
                        echoDelay = config.e,
                        reverbDecay = config.r,
                        distortion = config.d,
                        isCustom = true
                    )
                )
            } else {
                Toast.makeText(context, "Model dihapus dari aktif", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---------------- OVERLAY SERVICE ----------------
    private fun pushOverlayState() {
        if (_isOverlayEnabled.value) {
            val activeName = allPresets.value.find { it.id == _activePresetId.value }?.name ?: "Kustom AI"
            if (FloatingOverlayService.isRunning()) {
                FloatingOverlayService.updateState(activeName, _isLiveEnabled.value, _overlayAlpha.value)
            } else {
                val intent = Intent(context, FloatingOverlayService::class.java).apply {
                    action = FloatingOverlayService.ACTION_UPDATE
                    putExtra(FloatingOverlayService.EXTRA_PRESET_NAME, activeName)
                    putExtra(FloatingOverlayService.EXTRA_IS_LIVE, _isLiveEnabled.value)
                    putExtra(FloatingOverlayService.EXTRA_ALPHA, _overlayAlpha.value)
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed starting overlay service", e)
                }
            }
        }
    }

    fun toggleOverlay(enabled: Boolean) {
        if (enabled) {
            if (!Settings.canDrawOverlays(context)) {
                _isOverlayEnabled.value = false
                Toast.makeText(context, "Aktifkan izin 'Tampilkan di Atas Aplikasi Lain' untuk AuraVoice!", Toast.LENGTH_LONG).show()
                try {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            } else {
                _isOverlayEnabled.value = true
                Toast.makeText(context, "Overlay aktif untuk ${_targetOverlayApp.value}!", Toast.LENGTH_SHORT).show()
                pushOverlayState()
            }
        } else {
            _isOverlayEnabled.value = false
            context.stopService(Intent(context, FloatingOverlayService::class.java))
            Toast.makeText(context, "Overlay dimatikan", Toast.LENGTH_SHORT).show()
        }
    }

    fun setOverlayAlpha(alpha: Float) {
        _overlayAlpha.value = alpha.coerceIn(0.2f, 1.0f)
        pushOverlayState()
    }

    fun setTargetOverlayApp(appName: String) {
        _targetOverlayApp.value = appName
        prefs.edit().putString("target_overlay_app", appName).apply()
        pushOverlayState()
        syncProfileToCloud()
        if (_isAutoAdaptationActive.value) {
            runAiTargetAdaptationOnly()
        }
    }

    fun addCustomTargetApp(appName: String) {
        val trimmed = appName.trim()
        if (trimmed.isNotEmpty() && !_targetAppsList.value.contains(trimmed)) {
            val newList = (_targetAppsList.value + trimmed).sorted()
            _targetAppsList.value = newList
            prefs.edit().putStringSet("target_apps_list", newList.toSet()).apply()
            setTargetOverlayApp(trimmed)
            Toast.makeText(context, "$trimmed ditambahkan ke target aplikasi!", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------------- GEMINI AI CALIBRATION & ADAPTATION ----------------
    fun startVoiceCalibration() {
        if (_isCalibrating.value) return
        _isCalibrating.value = true
        _calibrationError.value = null
        _calibrationProgress.value = 0.05f

        viewModelScope.launch {
            try {
                _calibrationStatus.value = "Mengukur noise floor & frekuensi fundamental (F0) mikrofon..."
                _calibrationProgress.value = 0.25f

                val measurement = audioProcessor.captureVocalSampleMetrics(durationMs = 1700L)
                _calibrationProgress.value = 0.6f
                _calibrationStatus.value = "Mengirim profil akustik ke Gemini AI untuk analisis cerdas..."

                val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.HARDWARE})"
                val advice = aiRepository.analyzeCalibrationAndAdapt(
                    measuredF0Hz = measurement.estimatedF0Hz,
                    noiseFloorDb = measurement.noiseFloorDb,
                    rmsNormalized = measurement.rmsNormalized,
                    micCaptured = measurement.capturedFromMic,
                    deviceInfo = deviceInfo,
                    targetApp = _targetOverlayApp.value
                )

                _calibrationProgress.value = 0.9f
                _calibrationStatus.value = "Menerapkan profil kalibrasi Gemini AI..."

                _calibratedVocalTone.value = advice.vocalTone
                _calibratedPitchHz.value = measurement.estimatedF0Hz
                _calibratedResonance.value = advice.resonanceProfile
                _calibratedNoiseDb.value = measurement.noiseFloorDb
                _calibrationSummary.value = advice.diagnosticSummary

                prefs.edit().apply {
                    putString("vocal_tone", advice.vocalTone)
                    putInt("vocal_pitch_hz", measurement.estimatedF0Hz)
                    putString("vocal_resonance", advice.resonanceProfile)
                    putInt("vocal_noise_db", measurement.noiseFloorDb)
                    putString("vocal_ai_summary", advice.diagnosticSummary)
                }.apply()

                syncProfileToCloud()

                if (_isAutoAdaptationActive.value) {
                    applyCalibrationAdviceToDsp(advice)
                }

                VoiceSelfAdaptationEngine.logEvent(
                    "GEMINI_CALIBRATION: Tone=${advice.vocalTone}, F0=${measurement.estimatedF0Hz}Hz, Noise=${measurement.noiseFloorDb}dB"
                )
                _calibrationProgress.value = 1.0f
                _calibrationStatus.value = "Kalibrasi Gemini AI Selesai!"
                Toast.makeText(context, "Kalibrasi AI selesai: ${advice.vocalTone}", Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Calibration failed", e)
                _calibrationError.value = e.localizedMessage ?: "Gagal menyelesaikan kalibrasi Gemini AI."
            } finally {
                _isCalibrating.value = false
            }
        }
    }

    fun setAutoAdaptationActive(active: Boolean) {
        _isAutoAdaptationActive.value = active
        prefs.edit().putBoolean("auto_adaptation_active", active).apply()
        syncProfileToCloud()
        if (active) {
            runAiTargetAdaptationOnly()
        } else {
            Toast.makeText(context, "Adaptasi Otomatis Gemini AI dimatikan.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun syncProfileToCloud() {
        viewModelScope.launch {
            firestoreRepository.updateProfilePreferences(
                targetOverlayApp = _targetOverlayApp.value,
                calibratedVocalTone = _calibratedVocalTone.value,
                calibratedPitchHz = _calibratedPitchHz.value,
                calibratedResonance = _calibratedResonance.value,
                calibratedNoiseDb = _calibratedNoiseDb.value,
                autoAdaptationEnabled = _isAutoAdaptationActive.value
            ).onFailure { _cloudSyncError.value = it.localizedMessage }
        }
    }

    private fun runAiTargetAdaptationOnly() {
        if (_isCalibrating.value) return
        viewModelScope.launch {
            _calibrationError.value = null
            try {
                val advice = aiRepository.analyzeCalibrationAndAdapt(
                    measuredF0Hz = _calibratedPitchHz.value,
                    noiseFloorDb = _calibratedNoiseDb.value,
                    rmsNormalized = 0.25f,
                    micCaptured = _calibratedPitchHz.value > 0,
                    deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL}",
                    targetApp = _targetOverlayApp.value
                )
                _calibrationSummary.value = advice.diagnosticSummary
                prefs.edit().putString("vocal_ai_summary", advice.diagnosticSummary).apply()
                applyCalibrationAdviceToDsp(advice)
                VoiceSelfAdaptationEngine.logEvent("GEMINI_ADAPT: Profil diselaraskan untuk '${_targetOverlayApp.value}'.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Target adaptation failed", e)
                _calibrationError.value = e.localizedMessage ?: "Gagal menyelaraskan target aplikasi via Gemini AI."
            }
        }
    }

    private fun applyCalibrationAdviceToDsp(advice: AiCalibrationAdvice) {
        _pitchState.value = advice.recommendedPitch
        audioProcessor.currentPitch = advice.recommendedPitch
        _formantState.value = advice.recommendedFormant
        audioProcessor.currentFormant = advice.recommendedFormant
        _echoDelayState.value = advice.recommendedEchoDelay
        audioProcessor.currentEchoDelay = advice.recommendedEchoDelay
        _reverbDecayState.value = advice.recommendedReverb
        audioProcessor.currentReverbDecay = advice.recommendedReverb
        _distortionState.value = advice.recommendedDistortion
        audioProcessor.currentDistortion = advice.recommendedDistortion

        setBufferTuning(advice.recommendedBufferFactor)
        audioProcessor.noiseGateThreshold = advice.noiseGateThreshold
        setVoiceBoostGain(advice.voiceBoostGain)
        pushOverlayState()
    }

    // ---------------- LOCAL BACKUP & REPORT EXPORT ----------------
    fun toggleAutoBackup(enabled: Boolean) {
        _autoBackupEnabled.value = enabled
        prefs.edit().putBoolean("auto_backup", enabled).apply()
    }

    fun exportIntegrityBackup() {
        if (_isExportingBackup.value) return
        _isExportingBackup.value = true
        viewModelScope.launch {
            try {
                val presetsSnapshot = allPresets.value
                val statsSnapshot = allStats.value

                val checksum = withContext(Dispatchers.IO) {
                    val root = JSONObject().apply {
                        put("app", "NVIDIA AuraVoice")
                        put("userId", currentUserId)
                        put("exportedAt", System.currentTimeMillis())
                        put("targetApp", _targetOverlayApp.value)
                        put("calibratedTone", _calibratedVocalTone.value)
                        put("presets", JSONArray().apply {
                            presetsSnapshot.forEach { p ->
                                put(JSONObject().apply {
                                    put("name", p.name)
                                    put("pitch", p.pitch)
                                    put("formant", p.formant)
                                    put("echoDelay", p.echoDelay)
                                    put("reverbDecay", p.reverbDecay)
                                    put("distortion", p.distortion)
                                    put("isCustom", p.isCustom)
                                })
                            }
                        })
                        put("statsCount", statsSnapshot.size)
                    }
                    val jsonString = root.toString(2)
                    val digest = MessageDigest.getInstance("SHA-256")
                        .digest(jsonString.toByteArray())
                        .joinToString("") { "%02x".format(it) }
                        .take(16)
                        .uppercase(Locale.US)

                    val backupFile = File(context.filesDir, "auravoice_backup.json")
                    FileWriter(backupFile).use { it.write(jsonString) }
                    digest
                }

                val nowText = SimpleDateFormat("HH:mm, dd MMM", Locale.getDefault()).format(Date())
                _lastBackupTime.value = nowText
                _lastBackupChecksum.value = checksum
                prefs.edit()
                    .putString("last_backup", nowText)
                    .putString("last_backup_sha", checksum)
                    .apply()
                Toast.makeText(context, "Cadangan lokal tersimpan (SHA-256: $checksum)", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e(TAG, "Backup export failed", e)
                Toast.makeText(context, "Gagal membuat cadangan: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                _isExportingBackup.value = false
            }
        }
    }

    fun exportStatsReport() {
        viewModelScope.launch {
            val statsList = allStats.value
            val timeString = SimpleDateFormat("dd-MM-yyyy_HH-mm", Locale.getDefault()).format(Date())
            val filename = "Laporan_AuraVoice_$timeString.txt"

            withContext(Dispatchers.IO) {
                try {
                    val outFile = File(context.filesDir, filename)
                    FileWriter(outFile).use { writer ->
                        writer.write("====================================================\n")
                        writer.write("       LAPORAN ANALISIS PENGGUNAAN AURAVOICE        \n")
                        writer.write("====================================================\n")
                        writer.write("Waktu Ekspor : ${SimpleDateFormat("dd MMMM yyyy HH:mm:ss", Locale.getDefault()).format(Date())}\n")
                        writer.write("Mesin AI     : Firebase AI Logic (Gemini 3.8 Flash)\n")
                        writer.write("Cloud Sync   : Firebase Firestore (UID: $currentUserId)\n")
                        writer.write("Kalibrasi    : ${_calibratedVocalTone.value} (${_calibratedPitchHz.value} Hz)\n\n")
                        writer.write("IKHTISAR AKTIVITAS:\n")
                        writer.write("----------------------------------------------------\n")
                        statsList.forEach {
                            writer.write("- ${it.dayOfWeek} | ${it.durationSeconds} dtk | Preset: ${it.presetName} | App: ${it.appsOverlaid}\n")
                        }
                    }

                    val fileUri: Uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        outFile
                    )

                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Laporan AuraVoice")
                        putExtra(Intent.EXTRA_TEXT, "Berikut laporan statistik & konfigurasi NVIDIA AuraVoice.")
                        putExtra(Intent.EXTRA_STREAM, fileUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(
                        Intent.createChooser(shareIntent, "Bagikan Laporan").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Gagal mengekspor laporan: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }
}
