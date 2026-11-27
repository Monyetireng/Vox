package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "presets")
data class Preset(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val description: String,
    val iconName: String,    // e.g. "robot", "helium", "reverb", "demon", "radio", "custom", "anime"
    val pitch: Float,        // multiplier, e.g. 0.5f to 2.0f
    val formant: Float,      // -10f to 10f
    val echoDelay: Int,      // delay in millisecond (0 to 1000)
    val reverbDecay: Float,  // 0.0f to 1.0f
    val distortion: Float,   // 0.0f to 1.0f
    val isCustom: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "stats")
data class UsageStats(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val dayOfWeek: String,       // "Senin", "Selasa", dll.
    val durationSeconds: Int,    // usage duration
    val presetName: String,      // Preset used
    val appsOverlaid: String     // Joined apps e.g. "Discord, WhatsApp"
)

@Entity(tableName = "plugins")
data class VoicePlugin(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val category: String,
    val fileSize: String,
    val isDownloaded: Boolean = false,
    val rating: Float = 4.5f
)
