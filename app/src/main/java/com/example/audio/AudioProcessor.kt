package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

class AudioProcessor {

    private val TAG = "AudioProcessor"

    private val DEFAULT_SAMPLE_RATE = 16000
    private val CHANNEL_CONFIG_IN = AudioFormat.CHANNEL_IN_MONO
    private val CHANNEL_CONFIG_OUT = AudioFormat.CHANNEL_OUT_MONO
    private val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT

    private val audioLock = Any()
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private val isLiveActive = AtomicBoolean(false)
    private var liveThread: Thread? = null

    private val isRecording = AtomicBoolean(false)
    private var recordingThread: Thread? = null
    private val recordedData = ByteArrayOutputStream()

    private val _liveVolumePercent = MutableStateFlow(0f)
    val liveVolumePercent = _liveVolumePercent.asStateFlow()

    private val _isPlayingRecorded = MutableStateFlow(false)
    val isPlayingRecorded = _isPlayingRecorded.asStateFlow()

    private val _recorderState = MutableStateFlow(RecorderState.IDLE)
    val recorderState = _recorderState.asStateFlow()

    enum class RecorderState {
        IDLE, RECORDING, HAS_RECORDING
    }

    data class VocalMeasurement(
        val capturedFromMic: Boolean,
        val estimatedF0Hz: Int,
        val noiseFloorDb: Int,
        val peakAmplitude: Float,
        val rmsNormalized: Float
    )

    // Real-time DSP Effect Parameters
    @Volatile var currentPitch = 1.0f       // 0.5f to 2.0f
    @Volatile var currentFormant = 0.0f     // -10f to 10f
    @Volatile var currentEchoDelay = 0      // 0 to 1000 ms
    @Volatile var currentReverbDecay = 0.0f // 0f to 1f
    @Volatile var currentDistortion = 0.0f  // 0f to 1f

    // Hardware & AI Adaptation Tuning
    @Volatile var isEchoCancellationEnabled = true
    @Volatile var isNoiseSuppressionEnabled = true
    @Volatile var noiseGateThreshold = 220
    @Volatile var voiceBoosterGain = 1.0f
    @Volatile var selectedSampleRate = 16000

    // Low Latency Setup Values
    @Volatile var selectedBufferSizeFactor = 1 // 1 = Shortest, 2 = Medium, 4 = Stable
    @Volatile var selectedEngineName = "AAudio Engine"

    // 1. Live Loopback Voice Changer
    @SuppressLint("MissingPermission")
    fun startLiveLoopback(): Boolean {
        synchronized(audioLock) {
            if (isLiveActive.get()) return true

            val sampleRatesToTry = listOf(selectedSampleRate, 16000, 44100, 48000).distinct()
            var recordInitialized = false
            var trackInitialized = false

            for (rate in sampleRatesToTry) {
                val minIn = AudioRecord.getMinBufferSize(rate, CHANNEL_CONFIG_IN, AUDIO_FORMAT)
                val minOut = AudioTrack.getMinBufferSize(rate, CHANNEL_CONFIG_OUT, AUDIO_FORMAT)

                if (minIn <= 0 || minOut <= 0) continue

                val bufIn = (minIn * selectedBufferSizeFactor).coerceAtLeast(minIn)
                val bufOut = (minOut * 2).coerceAtLeast(minOut)

                val audioSource = if (isEchoCancellationEnabled) {
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION
                } else {
                    MediaRecorder.AudioSource.MIC
                }

                try {
                    audioRecord?.release()
                    audioTrack?.release()

                    audioRecord = AudioRecord(audioSource, rate, CHANNEL_CONFIG_IN, AUDIO_FORMAT, bufIn)
                    if (audioRecord?.state == AudioRecord.STATE_INITIALIZED) {
                        val audioAttributes = AudioAttributes.Builder()
                            .setUsage(
                                if (isEchoCancellationEnabled) AudioAttributes.USAGE_VOICE_COMMUNICATION
                                else AudioAttributes.USAGE_MEDIA
                            )
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                        val audioFormat = AudioFormat.Builder()
                            .setSampleRate(rate)
                            .setChannelMask(CHANNEL_CONFIG_OUT)
                            .setEncoding(AUDIO_FORMAT)
                            .build()
                        audioTrack = AudioTrack(
                            audioAttributes,
                            audioFormat,
                            bufOut,
                            AudioTrack.MODE_STREAM,
                            AudioManager.AUDIO_SESSION_ID_GENERATE
                        )

                        if (audioTrack?.state == AudioTrack.STATE_INITIALIZED) {
                            recordInitialized = true
                            trackInitialized = true
                            selectedSampleRate = rate
                            VoiceSelfAdaptationEngine.logEvent(
                                "PIPELINE_INIT: Rate ${rate}Hz | Buffer ${selectedBufferSizeFactor}x | Engine $selectedEngineName | AEC=$isEchoCancellationEnabled"
                            )
                            break
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed initialization at sample rate $rate: ${e.message}")
                }
            }

            if (!recordInitialized || !trackInitialized) {
                Log.e(TAG, "Critically failed to initialize audio pipeline.")
                releaseLiveResources()
                return false
            }

            try {
                audioRecord?.startRecording()
                audioTrack?.play()
                isLiveActive.set(true)

                liveThread = thread(start = true, name = "AuraVoiceLiveThread") {
                    try {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not set THREAD_PRIORITY_URGENT_AUDIO: ${e.message}")
                    }

                    val manufacturer = Build.MANUFACTURER.lowercase()
                    val isRealmeC53 = manufacturer.contains("realme") && Build.MODEL.lowercase().contains("c53")
                    val baseBufferSize = if (isRealmeC53) 2048 else 1024
                    val inputBuffer = ShortArray(baseBufferSize)
                    val activeRate = selectedSampleRate

                    while (isLiveActive.get()) {
                        val currentRecord = audioRecord ?: break
                        val currentTrack = audioTrack ?: break

                        if (currentRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                            try {
                                currentRecord.startRecording()
                            } catch (e: Exception) {
                                Thread.sleep(80)
                                continue
                            }
                        }

                        val readSize = try {
                            currentRecord.read(inputBuffer, 0, inputBuffer.size)
                        } catch (e: Exception) {
                            Log.e(TAG, "Exception reading AudioRecord: ${e.message}")
                            0
                        }

                        VoiceSelfAdaptationEngine.auditVoiceFrame(
                            readSize = readSize,
                            buf = inputBuffer,
                            audioRecord = currentRecord,
                            audioTrack = currentTrack,
                            currentBufferFactor = selectedBufferSizeFactor,
                            onAutoAdjustBufferFactor = { factor ->
                                selectedBufferSizeFactor = factor
                                thread {
                                    stopLiveLoopback()
                                    startLiveLoopback()
                                }
                            },
                            onTriggerSoftRestart = {
                                thread {
                                    stopLiveLoopback()
                                    startLiveLoopback()
                                }
                            }
                        )

                        if (readSize > 0) {
                            var sum = 0f
                            for (i in 0 until readSize) {
                                sum += abs(inputBuffer[i].toFloat())
                            }
                            val avgVolume = (sum / readSize) / 32768f
                            _liveVolumePercent.value = (avgVolume * 2.2f).coerceAtMost(1f)

                            val activeSamples = inputBuffer.copyOfRange(0, readSize)

                            var transformed = try {
                                processDspEffects(activeSamples, activeRate)
                            } catch (e: Exception) {
                                Log.e(TAG, "DSP error: ${e.message}")
                                activeSamples
                            }

                            if (voiceBoosterGain != 1.0f) {
                                for (i in transformed.indices) {
                                    val boosted = transformed[i] * voiceBoosterGain
                                    transformed[i] = boosted.coerceIn(-32768f, 32767f).toInt().toShort()
                                }
                            }

                            if (isNoiseSuppressionEnabled) {
                                val gate = noiseGateThreshold
                                for (i in transformed.indices) {
                                    if (abs(transformed[i].toInt()) < gate) {
                                        transformed[i] = (transformed[i] * 0.08f).toInt().toShort()
                                    }
                                }
                            }

                            transformed = VoiceSelfAdaptationEngine.sanitizeSamples(transformed)

                            if (isLiveActive.get()) {
                                try {
                                    if (currentTrack.playState != AudioTrack.PLAYSTATE_PLAYING) {
                                        currentTrack.play()
                                    }
                                    currentTrack.write(transformed, 0, transformed.size)
                                } catch (e: Exception) {
                                    Log.e(TAG, "AudioTrack write exception: ${e.message}")
                                    Thread.sleep(40)
                                }
                            }
                        } else if (readSize < 0) {
                            Thread.sleep(80)
                        }
                    }
                }
                return true
            } catch (e: Exception) {
                Log.e(TAG, "Exception starting live loopback: ${e.message}", e)
                releaseLiveResources()
                return false
            }
        }
    }

    fun stopLiveLoopback() {
        isLiveActive.set(false)
        liveThread?.join(500)
        liveThread = null
        _liveVolumePercent.value = 0f
        synchronized(audioLock) {
            releaseLiveResources()
        }
    }

    private fun releaseLiveResources() {
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        try {
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null

        try {
            audioTrack?.stop()
        } catch (_: Exception) {}
        try {
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null
    }

    /**
     * Captures a short acoustic snippet directly from the microphone (if available)
     * to measure real RMS energy, noise floor dB, and estimated fundamental frequency (F0).
     */
    @SuppressLint("MissingPermission")
    suspend fun captureVocalSampleMetrics(durationMs: Long = 1600L): VocalMeasurement =
        withContext(Dispatchers.IO) {
            if (isLiveActive.get() || isRecording.get()) {
                val vol = _liveVolumePercent.value
                val noiseDb = if (vol > 0.05f) -40 else -54
                return@withContext VocalMeasurement(
                    capturedFromMic = true,
                    estimatedF0Hz = if (vol > 0.05f) 145 else 0,
                    noiseFloorDb = noiseDb,
                    peakAmplitude = vol,
                    rmsNormalized = vol * 0.7f
                )
            }

            val rate = DEFAULT_SAMPLE_RATE
            val minBuf = AudioRecord.getMinBufferSize(rate, CHANNEL_CONFIG_IN, AUDIO_FORMAT)
            if (minBuf <= 0) {
                return@withContext VocalMeasurement(false, 0, -52, 0f, 0f)
            }

            var tempRecord: AudioRecord? = null
            try {
                tempRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    rate,
                    CHANNEL_CONFIG_IN,
                    AUDIO_FORMAT,
                    minBuf * 2
                )
                if (tempRecord.state != AudioRecord.STATE_INITIALIZED) {
                    tempRecord.release()
                    return@withContext VocalMeasurement(false, 0, -52, 0f, 0f)
                }

                tempRecord.startRecording()
                val buf = ShortArray(1024)
                val endAt = System.currentTimeMillis() + durationMs

                var totalSumSq = 0.0
                var totalSamples = 0
                var maxPeak = 0
                val f0Candidates = mutableListOf<Int>()

                while (System.currentTimeMillis() < endAt) {
                    val read = tempRecord.read(buf, 0, buf.size)
                    if (read > 0) {
                        var chunkSum = 0f
                        for (i in 0 until read) {
                            val s = buf[i].toInt()
                            val absS = abs(s)
                            if (absS > maxPeak) maxPeak = absS
                            totalSumSq += s.toDouble() * s.toDouble()
                            chunkSum += absS
                        }
                        totalSamples += read
                        val chunkVol = ((chunkSum / read) / 32768f * 2.2f).coerceAtMost(1f)
                        _liveVolumePercent.value = chunkVol

                        if (chunkVol > 0.03f) {
                            val zcrF0 = estimateZeroCrossingF0(buf, read, rate)
                            if (zcrF0 in 70..400) {
                                f0Candidates.add(zcrF0)
                            }
                        }
                    }
                }
                _liveVolumePercent.value = 0f

                val rms = if (totalSamples > 0) kotlin.math.sqrt(totalSumSq / totalSamples) else 0.0
                val rmsNorm = (rms / 32768.0).toFloat().coerceIn(0f, 1f)
                val noiseDb = if (rms > 1.0) {
                    (20.0 * log10(rms / 32768.0)).roundToInt().coerceIn(-68, -12)
                } else {
                    -60
                }
                val medianF0 = if (f0Candidates.isNotEmpty()) {
                    f0Candidates.sorted()[f0Candidates.size / 2]
                } else {
                    0
                }

                VocalMeasurement(
                    capturedFromMic = true,
                    estimatedF0Hz = medianF0,
                    noiseFloorDb = noiseDb,
                    peakAmplitude = (maxPeak / 32768f).coerceIn(0f, 1f),
                    rmsNormalized = rmsNorm
                )
            } catch (e: Exception) {
                Log.w(TAG, "Mic calibration capture skipped: ${e.message}")
                _liveVolumePercent.value = 0f
                VocalMeasurement(false, 0, -50, 0f, 0f)
            } finally {
                try {
                    tempRecord?.stop()
                } catch (_: Exception) {}
                try {
                    tempRecord?.release()
                } catch (_: Exception) {}
            }
        }

    private fun estimateZeroCrossingF0(samples: ShortArray, count: Int, sampleRate: Int): Int {
        var crossings = 0
        for (i in 1 until count) {
            if ((samples[i - 1] >= 0 && samples[i] < 0) || (samples[i - 1] < 0 && samples[i] >= 0)) {
                crossings++
            }
        }
        val durationSec = count.toDouble() / sampleRate.toDouble()
        return ((crossings / 2.0) / durationSec).roundToInt()
    }

    // 2. Playground Studio Recorder
    @SuppressLint("MissingPermission")
    fun startRecordingStudio(): Boolean {
        if (isRecording.get()) return true
        recordedData.reset()

        val minBufIn = AudioRecord.getMinBufferSize(DEFAULT_SAMPLE_RATE, CHANNEL_CONFIG_IN, AUDIO_FORMAT)
        try {
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                DEFAULT_SAMPLE_RATE,
                CHANNEL_CONFIG_IN,
                AUDIO_FORMAT,
                minBufIn
            )

            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord uninitialized for studio")
                rec.release()
                return false
            }

            audioRecord = rec
            rec.startRecording()
            isRecording.set(true)
            _recorderState.value = RecorderState.RECORDING

            recordingThread = thread(start = true, name = "AuraVoiceStudioRecorder") {
                val byteBuffer = ByteArray(2048)
                while (isRecording.get()) {
                    val readBytes = audioRecord?.read(byteBuffer, 0, byteBuffer.size) ?: 0
                    if (readBytes > 0) {
                        var sum = 0f
                        val sampleCount = readBytes / 2
                        for (i in 0 until sampleCount) {
                            val sample = ((byteBuffer[2 * i + 1].toInt() shl 8) or (byteBuffer[2 * i].toInt() and 0xFF)).toShort()
                            sum += abs(sample.toFloat())
                        }
                        if (sampleCount > 0) {
                            val avgVol = (sum / sampleCount) / 32768f
                            _liveVolumePercent.value = (avgVol * 2.5f).coerceAtMost(1f)
                        }
                        recordedData.write(byteBuffer, 0, readBytes)
                    }
                }
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Exception recording studio: ${e.message}", e)
            isRecording.set(false)
            _recorderState.value = RecorderState.IDLE
            return false
        }
    }

    fun stopRecordingStudio() {
        if (!isRecording.get()) return
        isRecording.set(false)
        recordingThread?.join(500)
        recordingThread = null
        _liveVolumePercent.value = 0f
        _recorderState.value = if (recordedData.size() > 0) RecorderState.HAS_RECORDING else RecorderState.IDLE

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
    }

    fun deleteRecording() {
        recordedData.reset()
        _recorderState.value = RecorderState.IDLE
    }

    fun playAlteredRecording(onComplete: () -> Unit) {
        if (_recorderState.value != RecorderState.HAS_RECORDING || _isPlayingRecorded.value) return

        val byteArr = recordedData.toByteArray()
        if (byteArr.isEmpty()) return

        _isPlayingRecorded.value = true

        thread(start = true, name = "AuraVoicePlaybackThread") {
            val shortLen = byteArr.size / 2
            val originalShorts = ShortArray(shortLen)
            for (i in 0 until shortLen) {
                val b1 = byteArr[i * 2].toInt() and 0xFF
                val b2 = byteArr[i * 2 + 1].toInt()
                originalShorts[i] = ((b2 shl 8) or b1).toShort()
            }

            val processedShorts = processDspEffects(originalShorts, DEFAULT_SAMPLE_RATE)

            val minBufOut = AudioTrack.getMinBufferSize(DEFAULT_SAMPLE_RATE, CHANNEL_CONFIG_OUT, AUDIO_FORMAT)
            val track = AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
                AudioFormat.Builder()
                    .setSampleRate(DEFAULT_SAMPLE_RATE)
                    .setChannelMask(CHANNEL_CONFIG_OUT)
                    .setEncoding(AUDIO_FORMAT)
                    .build(),
                minBufOut.coerceAtLeast(processedShorts.size * 2),
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE
            )

            try {
                track.play()
                track.write(processedShorts, 0, processedShorts.size)
                val playBytes = processedShorts.size * 2
                val delayTime = (playBytes.toFloat() / (DEFAULT_SAMPLE_RATE * 2f) * 1000f).toLong()
                Thread.sleep(delayTime + 200)
            } catch (e: Exception) {
                Log.e(TAG, "Playback preview issue: ${e.message}")
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {}
                _isPlayingRecorded.value = false
                CoroutineScope(Dispatchers.Main).launch {
                    onComplete()
                }
            }
        }
    }

    // DSP Audio Core Functions
    private fun processDspEffects(input: ShortArray, sampleRate: Int): ShortArray {
        var out = applyPitchShift(input, currentPitch)

        if (currentFormant != 0.0f) {
            out = applyFormantFilter(out, currentFormant)
        }

        if (currentEchoDelay > 0 || currentReverbDecay > 0f) {
            out = applyEchoAndReverb(out, currentEchoDelay, currentReverbDecay, sampleRate)
        }

        if (currentDistortion > 0.01f) {
            out = applyDistortionFilter(out, currentDistortion)
        }

        val activePlugins = ThirdPartyPluginRegistry.getActivePlugins()
        for (plugin in activePlugins) {
            out = try {
                plugin.process(out, sampleRate)
            } catch (e: Exception) {
                Log.e(TAG, "Plugin ${plugin.name} DSP cycle error: ${e.message}")
                out
            }
        }

        return out
    }

    private fun applyPitchShift(input: ShortArray, pitchFactor: Float): ShortArray {
        if (abs(pitchFactor - 1.0f) < 0.01f) return input

        val targetLen = (input.size / pitchFactor).toInt().coerceAtLeast(1)
        val output = ShortArray(targetLen)

        for (i in 0 until targetLen) {
            val srcIndex = i * pitchFactor
            val base = srcIndex.toInt()
            val frac = srcIndex - base

            if (base + 1 < input.size) {
                val s1 = input[base].toFloat()
                val s2 = input[base + 1].toFloat()
                output[i] = ((1f - frac) * s1 + frac * s2).toInt().toShort()
            } else if (base < input.size) {
                output[i] = input[base]
            } else {
                output[i] = 0
            }
        }
        return output
    }

    private fun applyFormantFilter(input: ShortArray, formant: Float): ShortArray {
        val out = ShortArray(input.size)
        var prevIn = 0f
        var prevOut = 0f

        val alpha = if (formant > 0) {
            0.1f + (formant / 10f) * 0.4f
        } else {
            0.1f - (formant / 10f) * 0.3f
        }

        for (i in input.indices) {
            val curr = input[i].toFloat()
            if (formant > 0) {
                val value = curr - prevIn + 0.95f * prevOut
                prevOut = value
                prevIn = curr
                out[i] = value.coerceIn(-32768f, 32767f).toInt().toShort()
            } else {
                val value = prevOut + alpha * (curr - prevOut)
                prevOut = value
                out[i] = (value * 1.25f).coerceIn(-32768f, 32767f).toInt().toShort()
            }
        }
        return out
    }

    private fun applyEchoAndReverb(
        input: ShortArray,
        delayMs: Int,
        reverbDecay: Float,
        sampleRate: Int
    ): ShortArray {
        val effectiveDelayMs = if (delayMs > 0) delayMs else 65
        val delaySamples = ((effectiveDelayMs / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val decay = if (reverbDecay > 0.01f) (0.2f + 0.55f * reverbDecay) else 0.4f

        val out = ShortArray(input.size)
        val historyBuffer = ShortArray(delaySamples)
        var writeIdx = 0

        for (i in input.indices) {
            val dry = input[i].toFloat()
            val wet = historyBuffer[writeIdx].toFloat()
            val combined = dry + wet * decay
            out[i] = combined.coerceIn(-32768f, 32767f).toInt().toShort()
            historyBuffer[writeIdx] = combined.coerceIn(-32768f, 32767f).toInt().toShort()

            writeIdx++
            if (writeIdx >= delaySamples) {
                writeIdx = 0
            }
        }
        return out
    }

    private fun applyDistortionFilter(input: ShortArray, distortion: Float): ShortArray {
        val drive = 1.0f + distortion * 8.0f
        val out = ShortArray(input.size)

        for (i in input.indices) {
            val x = input[i].toFloat() / 32768f
            val xd = x * drive
            val y = xd / (1f + abs(xd))
            out[i] = (y * 32768f).coerceIn(-32768f, 32767f).toInt().toShort()
        }
        return out
    }
}
