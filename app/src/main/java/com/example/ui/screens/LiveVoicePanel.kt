package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.GEMINI_LIVE_MODEL
import com.example.ai.LiveTranscriptItem
import com.example.ai.LiveVoiceOption
import com.example.ai.LiveVoiceState
import com.example.ui.components.AuraCard
import com.example.ui.theme.AlertCrimson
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

@Composable
fun LiveVoicePanel(viewModel: VoiceChangerViewModel) {
    val context = LocalContext.current
    val liveState by viewModel.liveVoiceState.collectAsStateWithLifecycle()
    val selectedVoice by viewModel.liveSelectedVoice.collectAsStateWithLifecycle()
    val transcripts by viewModel.liveTranscripts.collectAsStateWithLifecycle()

    var liveTextPrompt by remember { mutableStateOf("") }
    var permissionDeniedWarning by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedWarning = false
            viewModel.startGeminiLiveConversation()
        } else {
            permissionDeniedWarning = true
        }
    }

    val startOrStopLive: () -> Unit = {
        when (liveState) {
            is LiveVoiceState.Active, is LiveVoiceState.Connecting -> {
                viewModel.stopGeminiLiveConversation()
            }
            is LiveVoiceState.Idle, is LiveVoiceState.Error -> {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    permissionDeniedWarning = false
                    viewModel.startGeminiLiveConversation()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(transcripts.size) {
        if (transcripts.isNotEmpty()) {
            listState.animateScrollToItem(transcripts.size - 1)
        }
    }

    val isLiveActive = liveState is LiveVoiceState.Active
    val isConnecting = liveState is LiveVoiceState.Connecting

    val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        AuraCard(
            borderColor = when (liveState) {
                is LiveVoiceState.Active -> AuraNeonLime.copy(alpha = 0.75f)
                is LiveVoiceState.Connecting -> CyberCyan.copy(alpha = 0.75f)
                is LiveVoiceState.Error -> AlertCrimson.copy(alpha = 0.75f)
                is LiveVoiceState.Idle -> BorderGrey
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .scale(if (isLiveActive) pulseScale else 1f)
                            .clip(CircleShape)
                            .background(
                                when (liveState) {
                                    is LiveVoiceState.Active -> AuraNeonLime.copy(alpha = 0.18f)
                                    is LiveVoiceState.Connecting -> CyberCyan.copy(alpha = 0.18f)
                                    is LiveVoiceState.Error -> AlertCrimson.copy(alpha = 0.18f)
                                    is LiveVoiceState.Idle -> CardSlateHigh
                                }
                            )
                            .border(
                                1.5.dp,
                                when (liveState) {
                                    is LiveVoiceState.Active -> AuraNeonLime
                                    is LiveVoiceState.Connecting -> CyberCyan
                                    is LiveVoiceState.Error -> AlertCrimson
                                    is LiveVoiceState.Idle -> BorderGrey
                                },
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = CyberCyan,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = if (isLiveActive) Icons.Rounded.GraphicEq else Icons.Rounded.RecordVoiceOver,
                                contentDescription = "Status Percakapan Live Gemini",
                                tint = when (liveState) {
                                    is LiveVoiceState.Active -> AuraNeonLime
                                    is LiveVoiceState.Error -> AlertCrimson
                                    else -> CyberCyan
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = when (val st = liveState) {
                                is LiveVoiceState.Active -> "LIVE • ${st.voice.label} Aktif"
                                is LiveVoiceState.Connecting -> "Menghubungkan ke Live API..."
                                is LiveVoiceState.Error -> "Koneksi Live Terputus"
                                is LiveVoiceState.Idle -> "Gemini Live Voice ($GEMINI_LIVE_MODEL)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = when (liveState) {
                                is LiveVoiceState.Active -> AuraNeonLime
                                is LiveVoiceState.Connecting -> CyberCyan
                                is LiveVoiceState.Error -> AlertCrimson
                                is LiveVoiceState.Idle -> TextPrimary
                            },
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Bicara langsung real-time untuk ngobrol atau perintahkan pengaturan DSP & game target.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            if (liveState is LiveVoiceState.Error) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = (liveState as LiveVoiceState.Error).message,
                    style = MaterialTheme.typography.bodySmall,
                    color = AlertCrimson
                )
            }

            if (permissionDeniedWarning) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Izin mikrofon diperlukan agar Gemini Live API dapat mendengar suara Anda secara real-time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AlertCrimson
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Voice selector (editable while disconnected)
            Text(
                text = "Karakter Suara Gemini Live",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveVoiceOption.entries.forEach { option ->
                    val isSelected = selectedVoice == option
                    val canChange = !isLiveActive && !isConnecting
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) CyberCyan.copy(alpha = 0.16f) else CardSlateHigh)
                            .border(
                                1.dp,
                                if (isSelected) CyberCyan else BorderGrey,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = canChange) {
                                viewModel.selectLiveVoiceOption(option)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("live_voice_persona_${option.voiceId.lowercase()}")
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) CyberCyan else TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = option.toneHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = startOrStopLive,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLiveActive || isConnecting) AlertCrimson else AuraNeonLime
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("live_voice_toggle_button")
            ) {
                Icon(
                    imageVector = if (isLiveActive || isConnecting) Icons.Rounded.CallEnd else Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = if (isLiveActive || isConnecting) TextPrimary else ObsidianBg
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when (liveState) {
                        is LiveVoiceState.Active -> "Akhiri Percakapan Live"
                        is LiveVoiceState.Connecting -> "Batalkan Koneksi"
                        else -> "Mulai Percakapan Suara Live"
                    },
                    color = if (isLiveActive || isConnecting) TextPrimary else ObsidianBg,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Transkrip Real-Time & Aksi DSP",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            IconButton(
                onClick = { viewModel.clearLiveTranscripts() },
                modifier = Modifier.testTag("clear_live_transcripts_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = "Bersihkan Transkrip Live",
                    tint = TextSecondary
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            if (transcripts.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardSlate)
                            .border(1.dp, BorderGrey, RoundedCornerShape(14.dp))
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Siap Mengobrol dengan Gemini 3.8 Live",
                                style = MaterialTheme.typography.titleSmall,
                                color = CyberCyan
                            )
                            Text(
                                text = "Tekan 'Mulai Percakapan Suara Live', lalu ucapkan misalnya:\n• \"Ubah suaraku jadi komandan mecha dengan gema ringan\"\n• \"Arahkan target overlay ke Discord\"\n• \"Bagaimana cara mengurangi delay audio?\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(transcripts, key = { it.id }) { item ->
                    when (item.role) {
                        LiveTranscriptItem.Role.TOOL -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AuraNeonLime.copy(alpha = 0.12f))
                                    .border(1.dp, AuraNeonLime.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = AuraNeonLime,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AuraNeonLime
                                )
                            }
                        }
                        LiveTranscriptItem.Role.USER, LiveTranscriptItem.Role.MODEL -> {
                            val isUser = item.role == LiveTranscriptItem.Role.USER
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                            ) {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isUser) ElectricViolet.copy(alpha = 0.24f) else CardSlate
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isUser) ElectricViolet.copy(alpha = 0.55f) else CyberCyan.copy(alpha = 0.4f)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(0.9f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = if (isUser) "Anda (Suara)" else "Gemini 3.8 Live",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isUser) ElectricViolet else CyberCyan
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = item.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isLiveActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = liveTextPrompt,
                    onValueChange = { liveTextPrompt = it },
                    placeholder = { Text("Kirim teks ke sesi Live...", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = AuraNeonLime,
                        unfocusedBorderColor = BorderGrey
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("live_voice_text_input")
                )
                Button(
                    onClick = {
                        if (liveTextPrompt.isNotBlank()) {
                            viewModel.sendGeminiLiveText(liveTextPrompt)
                            liveTextPrompt = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuraNeonLime),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("live_voice_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Kirim Teks ke Live API",
                        tint = ObsidianBg
                    )
                }
            }
        }
    }
}
