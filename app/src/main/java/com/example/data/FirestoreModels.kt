package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "AuraVoice User",
    val photoUrl: String? = null,
    val targetOverlayApp: String = "Discord",
    val calibratedVocalTone: String = "Belum Dikalibrasi",
    val calibratedPitchHz: Long = 0L,
    val calibratedResonance: String = "Default",
    val calibratedNoiseDb: Long = -50L,
    val autoAdaptationEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPreset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val iconName: String = "custom",
    val pitch: Double = 1.0,
    val formant: Double = 0.0,
    val echoDelay: Long = 0L,
    val reverbDecay: Double = 0.0,
    val distortion: Double = 0.0,
    val customCreated: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudUsageStat(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dayOfWeek: String = "",
    val durationSeconds: Long = 0L,
    val presetName: String = "",
    val appsOverlaid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudDspPlugin(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val developer: String = "AuraBrain Gemini AI",
    val algorithmType: String = "SOFT_OVERDRIVE",
    val param1: Double = 0.5,
    val param2: Double = 0.5,
    val pluginEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
