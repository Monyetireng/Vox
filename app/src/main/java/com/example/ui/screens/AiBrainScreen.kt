package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.AiUiState
import com.example.ui.components.AuraCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuraLime
import com.example.ui.theme.AuraNeonLime
import com.example.ui.theme.BorderGrey
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CardSlateHigh
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.VoiceChangerViewModel
import java.util.Locale

@Composable
fun AiBrainScreen(viewModel: VoiceChangerViewModel) {
    var activeMode by remember { mutableIntStateOf(0) } // 0 = Voice Architect, 1 = Streaming Co-Pilot

    val aiPresetState by viewModel.aiPresetState.collectAsStateWithLifecycle()
    val chatHistory by viewModel.chatHistory.collectAsStateWithLifecycle()
    val chatStreamState by viewModel.chatStreamState.collectAsStateWithLifecycle()

    var architectPrompt by remember { mutableStateOf("") }
    var chatInput by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        // Hero Banner + Segmented Mode Switcher
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, CyberCyan.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_ai_brain_hero),
                contentDescription = "AuraBrain Gemini AI visual",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianBg.copy(alpha = 0.35f),
                                ObsidianBg.copy(alpha = 0.92f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = AuraNeonLime,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "AURABRAIN • GEMINI AI CORE",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraNeonLime,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Otak Rekayasa Suara & Co-Pilot DSP",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
        }

        // Mode Switcher Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CardSlate)
                .border(1.dp, BorderGrey, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                0 to "Arsitek DSP",
                1 to "Co-Pilot Chat",
                2 to "Live Voice"
            ).forEach { (idx, label) ->
                val selected = activeMode == idx
                val activeColor = if (idx == 2) AuraNeonLime else CyberCyan
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) activeColor.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { activeMode = idx }
                        .testTag("ai_mode_tab_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) activeColor else TextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (activeMode) {
            0 -> {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    AuraCard(borderColor = CyberCyan.copy(alpha = 0.4f)) {
                        SectionHeader(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Sintesis Parameter DSP Otomatis",
                            subtitle = "Jelaskan karakter suara atau skenario game/streaming. Gemini AI menghitung Pitch, Formant, Echo, Reverb, Distortion, dan Noise Gate.",
                            accentColor = CyberCyan
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        val suggestions = listOf(
                            "Penyiar radio malam hangat & berwibawa",
                            "Komandan mecha alien dengan distorsi berat",
                            "Karakter anime ceria tapi jernih untuk Discord",
                            "Komunikasi taktis walkie-talkie PUBG"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            suggestions.forEach { idea ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(CardSlateHigh)
                                        .border(1.dp, BorderGrey, RoundedCornerShape(20.dp))
                                        .clickable { architectPrompt = idea }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = idea,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CyberCyan
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = architectPrompt,
                            onValueChange = { architectPrompt = it },
                            label = { Text("Deskripsi Suara Target") },
                            placeholder = { Text("Contoh: Suara narator film trailer yang dalam dan bergema") },
                            minLines = 2,
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = CyberCyan,
                                unfocusedBorderColor = BorderGrey
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_architect_prompt_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = { viewModel.generateAiVoicePreset(architectPrompt, autoApply = true) },
                            enabled = aiPresetState !is AiUiState.Loading,
                            colors = ButtonDefaults.buttonColors(containerColor = AuraNeonLime),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ai_architect_generate_button")
                        ) {
                            if (aiPresetState is AiUiState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = ObsidianBg,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Gemini AI sedang meracik DSP...", color = ObsidianBg, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ObsidianBg)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Rancang & Terapkan dengan Gemini AI", color = ObsidianBg, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Result or Error Card
                item {
                    when (val state = aiPresetState) {
                        is AiUiState.Error -> {
                            AuraCard(borderColor = AlertCrimson) {
                                Text("Gagal Memproses Gemini AI", style = MaterialTheme.typography.titleSmall, color = AlertCrimson)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(state.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { viewModel.generateAiVoicePreset(architectPrompt, autoApply = true) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = CyberCyan)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Coba Lagi", color = CyberCyan)
                                }
                            }
                        }
                        is AiUiState.Success -> {
                            val preset = state.data
                            AuraCard(borderColor = AuraNeonLime.copy(alpha = 0.7f)) {
                                SectionHeader(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = preset.name,
                                    subtitle = preset.description,
                                    accentColor = AuraNeonLime,
                                    badgeText = "READY"
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                // Metric grid
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MetricChip("PITCH", String.format(Locale.US, "%.2fx", preset.pitch), Modifier.weight(1f))
                                    MetricChip("FORMANT", String.format(Locale.US, "%.1f", preset.formant), Modifier.weight(1f))
                                    MetricChip("ECHO", "${preset.echoDelay}ms", Modifier.weight(1f))
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MetricChip("REVERB", "${(preset.reverbDecay * 100).toInt()}%", Modifier.weight(1f))
                                    MetricChip("DISTORT", "${(preset.distortion * 100).toInt()}%", Modifier.weight(1f))
                                    MetricChip("BUFFER", "${preset.recommendedBufferFactor}x", Modifier.weight(1f))
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CardSlateHigh)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = preset.acousticReasoning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.applyAiPresetToLiveEngine(preset, saveToLibrary = false) },
                                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("ai_preset_apply_only_button")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ObsidianBg)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Terapkan", color = ObsidianBg, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = { viewModel.applyAiPresetToLiveEngine(preset, saveToLibrary = true) },
                                        colors = ButtonDefaults.buttonColors(containerColor = AuraLime),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("ai_preset_save_library_button")
                                    ) {
                                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = ObsidianBg)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Simpan Preset", color = ObsidianBg, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
            }
            1 -> {
                // Mode 1: Streaming AuraBrain Co-Pilot Chat
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sesi Streaming Real-Time",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    IconButton(
                        onClick = { viewModel.clearChatHistory() },
                        modifier = Modifier.testTag("clear_ai_chat_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Bersihkan Riwayat Chat", tint = TextSecondary)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(chatHistory) { turn ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (turn.isUser) Arrangement.End else Arrangement.Start
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (turn.isUser) ElectricViolet.copy(alpha = 0.25f) else CardSlate
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (turn.isUser) ElectricViolet.copy(alpha = 0.6f) else BorderGrey
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(0.9f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = if (turn.isUser) "Anda" else "AuraBrain (Gemini AI)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (turn.isUser) ElectricViolet else CyberCyan
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = turn.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Active streaming or loading / error bubble
                    when (val stream = chatStreamState) {
                        is AiUiState.Loading -> {
                            item {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = CyberCyan, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("AuraBrain sedang berpikir...", style = MaterialTheme.typography.bodySmall, color = CyberCyan)
                                }
                            }
                        }
                        is AiUiState.Streaming -> {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = CardSlate),
                                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(0.9f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("AuraBrain (Streaming...)", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(stream.text, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    }
                                }
                            }
                        }
                        is AiUiState.Error -> {
                            item {
                                Text(
                                    text = stream.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AlertCrimson,
                                    modifier = Modifier.padding(6.dp)
                                )
                            }
                        }
                        else -> Unit
                    }
                }

                // Input row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = chatInput,
                        onValueChange = { chatInput = it },
                        placeholder = { Text("Tanya AuraBrain seputar DSP, mic, game...", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = BorderGrey
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_chat_input")
                    )
                    Button(
                        onClick = {
                            if (chatInput.isNotBlank()) {
                                viewModel.sendAuraBrainMessage(chatInput)
                                chatInput = ""
                            }
                        },
                        enabled = chatStreamState !is AiUiState.Loading && chatStreamState !is AiUiState.Streaming,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("ai_chat_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim Pesan", tint = ObsidianBg)
                    }
                }
            }
            }
            else -> {
                // Mode 2: Gemini Live API Real-Time Voice Conversation
                LiveVoicePanel(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CardSlateHigh)
            .border(1.dp, BorderGrey, RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = CyberCyan)
    }
}
