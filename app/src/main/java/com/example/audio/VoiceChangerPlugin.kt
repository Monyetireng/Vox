package com.example.audio

import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.tanh

interface VoiceChangerPlugin {
    val id: String
    val name: String
    val description: String
    val developer: String
    var isEnabled: Boolean

    fun process(input: ShortArray, sampleRate: Int): ShortArray
}

object ThirdPartyPluginRegistry {
    private val registeredPlugins = mutableListOf<VoiceChangerPlugin>()

    init {
        register(SciFiRingModulatorPlugin())
        register(CyberChorusPlugin())
        register(DynamicExpressiveFormulaPlugin())
    }

    @Synchronized
    fun register(plugin: VoiceChangerPlugin) {
        if (registeredPlugins.none { it.id == plugin.id }) {
            registeredPlugins.add(plugin)
        }
    }

    @Synchronized
    fun unregister(id: String) {
        registeredPlugins.removeAll { it.id == id }
    }

    @Synchronized
    fun getAllPlugins(): List<VoiceChangerPlugin> = registeredPlugins.toList()

    @Synchronized
    fun getActivePlugins(): List<VoiceChangerPlugin> = registeredPlugins.filter { it.isEnabled }

    @Synchronized
    fun findById(id: String): VoiceChangerPlugin? = registeredPlugins.find { it.id == id }
}

class SciFiRingModulatorPlugin : VoiceChangerPlugin {
    override val id: String = "ext_ring_modulator"
    override val name: String = "Sci-Fi Ring Modulator"
    override val description: String = "Modulasi gelombang pembawa 440Hz untuk efek sibernetik & alien luar angkasa."
    override val developer: String = "Xenon Labs LLC"
    override var isEnabled: Boolean = false

    private var phase = 0.0

    override fun process(input: ShortArray, sampleRate: Int): ShortArray {
        val out = ShortArray(input.size)
        val carrierFreq = 440.0
        val increment = 2.0 * Math.PI * carrierFreq / sampleRate

        for (i in input.indices) {
            val carrier = sin(phase)
            out[i] = (input[i] * carrier).toInt().toShort()
            phase += increment
            if (phase > 2.0 * Math.PI) {
                phase -= 2.0 * Math.PI
            }
        }
        return out
    }
}

class CyberChorusPlugin : VoiceChangerPlugin {
    override val id: String = "ext_cyber_chorus"
    override val name: String = "Cyber Comb Chorus"
    override val description: String = "Gema tumpuk paduan suara sibernetik mikro-delay 8ms dengan phase offset."
    override val developer: String = "WaveCraft Acoustics"
    override var isEnabled: Boolean = false

    private val delayBufferSize = 256
    private val delayBuffer = FloatArray(delayBufferSize)
    private var writeIndex = 0

    override fun process(input: ShortArray, sampleRate: Int): ShortArray {
        val out = ShortArray(input.size)
        val depth = 0.65f
        val feedback = 0.45f

        for (i in input.indices) {
            val sample = input[i].toFloat()
            val readIndex = (writeIndex - 128 + delayBufferSize) % delayBufferSize
            val delayedSample = delayBuffer[readIndex]

            delayBuffer[writeIndex] = sample + delayedSample * feedback
            writeIndex = (writeIndex + 1) % delayBufferSize

            val combined = sample + delayedSample * depth
            out[i] = combined.coerceIn(-32768f, 32767f).toInt().toShort()
        }
        return out
    }
}

class DynamicExpressiveFormulaPlugin : VoiceChangerPlugin {
    override val id: String = "ext_expressive_formula"
    override val name: String = "Custom Multi-FX Script Plugin"
    override val description: String = "Plugin DSP fleksibel dengan bitcrusher, wave-folding, dan feedback gain real-time."
    override val developer: String = "AuraVoice SDK"
    override var isEnabled: Boolean = false

    @Volatile var bitCrushBits: Int = 16
    @Volatile var waveFolderThreshold: Float = 32000f
    @Volatile var feedbackGainMultiplier: Float = 0.0f

    private var lastSample = 0f

    override fun process(input: ShortArray, sampleRate: Int): ShortArray {
        val out = ShortArray(input.size)
        val shiftBits = 16 - bitCrushBits.coerceIn(1, 16)

        for (i in input.indices) {
            var sample = input[i].toFloat()

            if (shiftBits > 0) {
                val sInt = sample.toInt()
                val crushed = (sInt shr shiftBits) shl shiftBits
                sample = crushed.toFloat()
            }

            if (sample > waveFolderThreshold) {
                sample = waveFolderThreshold - (sample - waveFolderThreshold)
            } else if (sample < -waveFolderThreshold) {
                sample = -waveFolderThreshold - (sample + waveFolderThreshold)
            }

            if (feedbackGainMultiplier > 0.01f) {
                sample += lastSample * feedbackGainMultiplier
                lastSample = sample
            }

            out[i] = sample.coerceIn(-32768f, 32767f).toInt().toShort()
        }
        return out
    }
}

/**
 * User- or Gemini-AI-compiled dynamic DSP filter plugin.
 * algorithmType: 0 = LFO Phaser, 1 = Tube Overdrive, 2 = Lo-Fi Bitcrusher, 3 = Tactical Megaphone
 */
class CustomCreatedSdkPlugin(
    override val id: String,
    override val name: String,
    override val description: String,
    override val developer: String,
    val algorithmType: Int,
    @Volatile var param1: Float = 0.5f,
    @Volatile var param2: Float = 0.5f
) : VoiceChangerPlugin {
    override var isEnabled: Boolean = true
    private var phase = 0.0
    private var prevIn = 0f
    private var prevHp = 0f
    private var prevLp = 0f

    override fun process(input: ShortArray, sampleRate: Int): ShortArray {
        val out = ShortArray(input.size)
        when (algorithmType) {
            0 -> {
                val speedHz = 0.5 + (param1 * 25.0)
                val depth = param2
                val increment = 2.0 * Math.PI * speedHz / sampleRate
                for (i in input.indices) {
                    val modulation = 1.0 - (depth * 0.5) + (depth * 0.5 * sin(phase))
                    out[i] = (input[i] * modulation).coerceIn(-32768.0, 32767.0).toInt().toShort()
                    phase += increment
                }
            }
            1 -> {
                val drive = 1f + (param1 * 14f)
                val wetMix = param2
                for (i in input.indices) {
                    val sample = input[i].toFloat() / 32768f
                    val amplified = sample * drive
                    val saturated = tanh(amplified.toDouble()).toFloat()
                    val wet = saturated * 32768f
                    val dry = input[i].toFloat()
                    out[i] = (dry * (1f - wetMix) + wet * wetMix).coerceIn(-32768f, 32767f).toInt().toShort()
                }
            }
            2 -> {
                val bits = 1 + (param1 * 15f).toInt()
                val holdSamples = (1 + (param2 * 12f).toInt()).coerceAtLeast(1)
                val shiftBits = 16 - bits.coerceIn(1, 16)
                var lastVal = 0.toShort()
                for (i in input.indices) {
                    if (i % holdSamples == 0) {
                        val original = input[i].toInt()
                        val crushed = if (shiftBits > 0) (original shr shiftBits) shl shiftBits else original
                        lastVal = crushed.coerceIn(-32768, 32767).toShort()
                    }
                    out[i] = lastVal
                }
            }
            3 -> {
                // Tactical Bandpass Megaphone / Radio Comms
                val drive = 1.5f + param1 * 5.0f
                val cutoffAlpha = 0.18f + param2 * 0.45f
                for (i in input.indices) {
                    val x = input[i].toFloat()
                    val hp = 0.88f * (prevHp + x - prevIn)
                    prevIn = x
                    prevHp = hp
                    val lp = prevLp + cutoffAlpha * (hp - prevLp)
                    prevLp = lp
                    val norm = (lp / 32768f) * drive
                    val clipped = norm / (1f + abs(norm))
                    out[i] = (clipped * 32768f).coerceIn(-32768f, 32767f).toInt().toShort()
                }
            }
            else -> {
                System.arraycopy(input, 0, out, 0, input.size)
            }
        }
        return out
    }
}
