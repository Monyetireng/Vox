package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AiUiState
import com.example.audio.AudioProcessor
import com.example.data.Preset
import com.example.ui.components.AuraCard
import com.example.ui.components.EqualizerVisualizer
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuraDeepGreen
import com.example.ui.theme.AuraLime
import com.example.ui.theme.AuraNeonLime
import com.example.ui.theme.BorderGrey
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CardSlateHigh
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.VoiceChangerViewModel
import java.util.Locale

@Composable
fun StudioScreen(
    viewModel: VoiceChangerViewModel,
    presets: List<Preset>,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onOpenAiBrainTab: () -> Unit,
    onOpenLiveVoiceTab: () -> Unit = {}
) {
    val isLiveEnabled by viewModel.isLiveEnabled.collectAsStateWithLifecycle()
    val liveVol by viewModel.liveVolumePercent.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingProgress.collectAsStateWithLifecycle()
    val isPlayingRecorded by viewModel.isPlayingRecorded.collectAsStateWithLifecycle()
    val activePresetId by viewModel.activePresetId.collectAsStateWithLifecycle()

    val selectedEngine by viewModel.selectedEngine.collectAsStateWithLifecycle()
    val bufferFactor by viewModel.bufferFactor.collectAsStateWithLifecycle()
    val isAecEnabled by viewModel.isAecEnabled.collectAsStateWithLifecycle()
    val isNsEnabled by viewModel.isNsEnabled.collectAsStateWithLifecycle()
    val voiceBoostGain by viewModel.voiceBoostGain.collectAsStateWithLifecycle()
    val targetApp by viewModel.targetOverlayApp.collectAsStateWithLifecycle()

    val aiPresetState by viewModel.aiPresetState.collectAsStateWithLifecycle()
    var quickAiPrompt by remember { mutableStateOf("") }

    val activePresetName = presets.find { it.id == activePresetId }?.name ?: "Kustom Live"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Permission banner if mic permission not yet granted
        if (!hasMicPermission) {
            item {
                AuraCard(borderColor = AlertCrimson.copy(alpha = 0.6f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Izin Mikrofon Diperlukan",
                                style = MaterialTheme.typography.titleSmall,
                                color = AlertCrimson
                            )
                            Text(
                                text = "Aktifkan akses mikrofon untuk pemrosesan suara live & perekaman studio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = onRequestMicPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("grant_mic_permission_button")
                        ) {
                            Text("Izinkan", color = Color.White)
                        }
                    }
                }
            }
        }

        // 1. Live Voice Monitor Hero Card
        item {
            AuraCard(
                borderColor = if (isLiveEnabled) AuraNeonLime.copy(alpha = 0.7f) else BorderGrey,
                containerColor = CardSlate
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (isLiveEnabled) AuraNeonLime else TextSecondary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isLiveEnabled) "LIVE VOICE ENGINE AKTIF" else "STUDIO SIAP LIVE",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isLiveEnabled) AuraNeonLime else TextSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(CardSlateHigh)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${(liveVol * 100).toInt()}% LVL • $targetApp",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                EqualizerVisualizer(
                    isActive = isLiveEnabled || recordingState == AudioProcessor.RecorderState.RECORDING,
                    volume = liveVol
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (isLiveEnabled) "Efek Aktif: $activePresetName" else "Preset Siap: $activePresetName",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(18.dp))

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
                    val pulseScale by pulseTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = if (isLiveEnabled) 1.07f else 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(900, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "micPulseVal"
                    )

                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .graphicsLayer(scaleX = pulseScale, scaleY = pulseScale)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = if (isLiveEnabled) {
                                        listOf(AuraNeonLime, AuraLime, AuraDeepGreen)
                                    } else {
                                        listOf(CardSlateHigh, BorderGrey)
                                    }
                                )
                            )
                            .border(
                                width = 2.dp,
                                color = if (isLiveEnabled) CyberCyan else BorderGrey,
                                shape = CircleShape
                            )
                            .clickable {
                                if (!hasMicPermission && !isLiveEnabled) {
                                    onRequestMicPermission()
                                } else {
                                    viewModel.toggleLiveLoopback()
                                }
                            }
                            .testTag("live_mic_toggle_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isLiveEnabled) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                            contentDescription = if (isLiveEnabled) "Matikan Live Voice Changer" else "Aktifkan Live Voice Changer",
                            tint = if (isLiveEnabled) ObsidianBg else TextPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isLiveEnabled) "Ketuk untuk mematikan pemrosesan suara live" else "Ketuk tombol mikrofon untuk mulai mengubah suara",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isLiveEnabled) AuraNeonLime else TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 2. Quick Gemini AI Voice Tuning Bar
        item {
            AuraCard(borderColor = CyberCyan.copy(alpha = 0.45f)) {
                SectionHeader(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Gemini AI Quick Voice Tune",
                    subtitle = "Ketik karakter suara yang Anda inginkan, Gemini AI langsung menyetel seluruh parameter DSP.",
                    accentColor = CyberCyan,
                    badgeText = "GEMINI 3.8"
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = quickAiPrompt,
                        onValueChange = { quickAiPrompt = it },
                        placeholder = {
                            Text(
                                "Misal: Suara penyiar radio hangat, atau robot cyber",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = BorderGrey
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("studio_ai_prompt_input")
                    )

                    Button(
                        onClick = { viewModel.generateAiVoicePreset(quickAiPrompt, autoApply = true) },
                        enabled = aiPresetState !is AiUiState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("studio_ai_apply_button")
                    ) {
                        if (aiPresetState is AiUiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = ObsidianBg,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Terapkan", color = ObsidianBg, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                AnimatedVisibility(visible = aiPresetState is AiUiState.Error || aiPresetState is AiUiState.Success) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        when (val state = aiPresetState) {
                            is AiUiState.Error -> {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AlertCrimson
                                )
                            }
                            is AiUiState.Success -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CyberCyan.copy(alpha = 0.08f))
                                        .border(1.dp, CyberCyan.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    Column {
                                        Text(
                                            text = "Aktif: ${state.data.name}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = AuraNeonLime
                                        )
                                        Text(
                                            text = state.data.acousticReasoning,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Buka AI Brain →",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberCyan,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onOpenAiBrainTab() }
                            .padding(vertical = 4.dp)
                    )
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AuraNeonLime.copy(alpha = 0.14f))
                            .border(1.dp, AuraNeonLime.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable { onOpenLiveVoiceTab() }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("studio_open_live_voice_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = "Buka Percakapan Suara Gemini Live",
                            tint = AuraNeonLime,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Live Voice AI",
                            style = MaterialTheme.typography.labelMedium,
                            color = AuraNeonLime,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 3. Audio Pipeline & Low Latency Tuning Card
        item {
            AuraCard {
                SectionHeader(
                    icon = Icons.Rounded.Speed,
                    title = "Pipeline Audio & Latensi Rendah",
                    subtitle = "Optimalkan engine native, ukuran buffer, dan peredam bising real-time.",
                    accentColor = AuraNeonLime
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("AAudio Engine", "OpenSL ES").forEach { engine ->
                        val isSel = selectedEngine == engine
                        Button(
                            onClick = { viewModel.setAudioEngine(engine) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSel) AuraLime else CardSlateHigh
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("engine_${engine.lowercase().replace(" ", "_")}")
                        ) {
                            Text(
                                text = engine,
                                color = if (isSel) ObsidianBg else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("Ukuran Buffer Audio:", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1 to "Ultra Low 1x", 2 to "Stabil 2x", 4 to "Anti-Jitter 4x").forEach { (factor, label) ->
                        val isSel = bufferFactor == factor
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) CyberCyan.copy(alpha = 0.16f) else CardSlateHigh)
                                .border(
                                    1.dp,
                                    if (isSel) CyberCyan else BorderGrey,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { viewModel.setBufferTuning(factor) }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSel) CyberCyan else TextPrimary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // AEC Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hardware Echo Cancellation (AEC)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Mengurangi pantulan suara speaker ke mikrofon", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = isAecEnabled,
                        onCheckedChange = { viewModel.setAecEnabled(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = AuraNeonLime)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Noise Gate Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AI Noise Gate & Suppression", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Merintangi desis latar saat tidak berbicara", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = isNsEnabled,
                        onCheckedChange = { viewModel.setNoiseSuppressionEnabled(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CyberCyan)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Mic Gain Booster: ${String.format(Locale.US, "%.1fx", voiceBoostGain)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1.0f to "Normal 1.0x", 1.8f to "Boost 1.8x", 2.5f to "Max 2.5x").forEach { (gain, label) ->
                        val isSel = kotlin.math.abs(voiceBoostGain - gain) < 0.15f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) AuraNeonLime.copy(alpha = 0.16f) else CardSlateHigh)
                                .border(1.dp, if (isSel) AuraNeonLime else BorderGrey, RoundedCornerShape(10.dp))
                                .clickable { viewModel.setVoiceBoostGain(gain) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSel) AuraNeonLime else TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // 4. Offline Voice Recorder Lab
        item {
            AuraCard {
                SectionHeader(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Laboratorium Uji Rekaman",
                    subtitle = "Rekam suara Anda lalu dengarkan hasil transformasi DSP secara instan.",
                    accentColor = AuraNeonLime
                )

                Spacer(modifier = Modifier.height(14.dp))

                when (recordingState) {
                    AudioProcessor.RecorderState.IDLE -> {
                        Button(
                            onClick = {
                                if (!hasMicPermission) onRequestMicPermission()
                                else viewModel.startStudioRecording()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("studio_record_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Mulai Rekam Uji Suara", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    AudioProcessor.RecorderState.RECORDING -> {
                        Button(
                            onClick = { viewModel.stopStudioRecording() },
                            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("studio_stop_record_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Berhenti Merekam (${(liveVol * 100).toInt()}%)", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    AudioProcessor.RecorderState.HAS_RECORDING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { viewModel.playStudioRecordedAltered() },
                                enabled = !isPlayingRecorded,
                                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .heightIn(min = 48.dp)
                                    .testTag("studio_play_altered_button")
                            ) {
                                if (isPlayingRecorded) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianBg, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = ObsidianBg)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Putar Efek", color = ObsidianBg, fontWeight = FontWeight.Bold)
                                }
                            }
                            Button(
                                onClick = { viewModel.deleteStudioRecording() },
                                colors = ButtonDefaults.buttonColors(containerColor = CardSlateHigh),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("studio_delete_record_button")
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = TextPrimary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Hapus", color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}
