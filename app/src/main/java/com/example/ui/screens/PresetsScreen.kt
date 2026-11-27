package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CloudUiState
import com.example.data.Preset
import com.example.ui.components.AuraCard
import com.example.ui.components.DspSliderRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.getPresetIcon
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
fun PresetsScreen(
    viewModel: VoiceChangerViewModel,
    presets: List<Preset>,
    onOpenAiBrainTab: () -> Unit
) {
    val pitchVal by viewModel.pitchState.collectAsStateWithLifecycle()
    val formantVal by viewModel.formantState.collectAsStateWithLifecycle()
    val echoVal by viewModel.echoDelayState.collectAsStateWithLifecycle()
    val reverbVal by viewModel.reverbDecayState.collectAsStateWithLifecycle()
    val distortionVal by viewModel.distortionState.collectAsStateWithLifecycle()
    val activePresetId by viewModel.activePresetId.collectAsStateWithLifecycle()
    val cloudPresetsState by viewModel.cloudPresetsState.collectAsStateWithLifecycle()
    val activeCloudPresetId by viewModel.activeCloudPresetId.collectAsStateWithLifecycle()

    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    var presetDesc by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pustaka Preset Suara",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Pilih karakter instan atau rancang suara kustom",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                OutlinedButton(
                    onClick = onOpenAiBrainTab,
                    border = BorderStroke(1.dp, CyberCyan),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("presets_ai_builder_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buat AI", color = CyberCyan)
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                presets.chunked(2).forEach { chunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        chunk.forEach { preset ->
                            val isSelected = preset.id == activePresetId
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSelected) AuraLime.copy(alpha = 0.16f) else CardSlate)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) AuraNeonLime else BorderGrey,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable { viewModel.selectPreset(preset) }
                                    .padding(14.dp)
                                    .testTag("preset_card_${preset.id}")
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSelected) AuraNeonLime.copy(alpha = 0.2f) else CardSlateHigh),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = getPresetIcon(preset.iconName),
                                                contentDescription = preset.name,
                                                tint = if (isSelected) AuraNeonLime else CyberCyan,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        if (preset.isCustom) {
                                            IconButton(
                                                onClick = { viewModel.deletePreset(preset.id) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("delete_preset_${preset.id}")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Delete,
                                                    contentDescription = "Hapus Preset ${preset.name}",
                                                    tint = TextSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = preset.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (chunk.size < 2) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Cloud Synced Presets (Firestore)
        item {
            AuraCard(borderColor = CyberCyan.copy(alpha = 0.4f)) {
                SectionHeader(
                    icon = Icons.Rounded.CloudDone,
                    title = "Preset Cloud Tersinkronisasi",
                    subtitle = "Preset kustom Anda tersimpan di Firebase Firestore dan tersedia di semua perangkat.",
                    accentColor = CyberCyan,
                    badgeText = "CLOUD"
                )
                Spacer(modifier = Modifier.height(12.dp))
                when (val state = cloudPresetsState) {
                    is CloudUiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = CyberCyan, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Menyinkronkan preset cloud...", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    is CloudUiState.Error -> {
                        Text(state.message, style = MaterialTheme.typography.bodySmall, color = AlertCrimson)
                    }
                    is CloudUiState.Success -> {
                        val cloudList = state.data
                        if (cloudList.isEmpty()) {
                            Text(
                                text = "Belum ada preset cloud. Ketuk 'Simpan' di Rak DSP atau simpan hasil Gemini AI untuk menyinkronkan ke cloud.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                cloudList.forEach { cp ->
                                    val selected = cp.id == activeCloudPresetId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) CyberCyan.copy(alpha = 0.14f) else CardSlateHigh)
                                            .border(
                                                1.dp,
                                                if (selected) CyberCyan else BorderGrey,
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable { viewModel.selectCloudPreset(cp) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                            .testTag("cloud_preset_${cp.id}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = getPresetIcon(cp.iconName),
                                            contentDescription = cp.name,
                                            tint = if (selected) CyberCyan else AuraNeonLime,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cp.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${cp.description} • Pitch ${String.format(Locale.US, "%.2fx", cp.pitch)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteCloudPreset(cp.id) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("delete_cloud_preset_${cp.id}")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = "Hapus Preset Cloud ${cp.name}",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // DSP Fine-Tuning Sliders Rack
        item {
            AuraCard(borderColor = BorderGrey) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionHeader(
                            icon = Icons.Rounded.Tune,
                            title = "Rak Efek DSP Real-Time",
                            subtitle = "Geser parameter untuk membentuk tekstur suara secara presisi.",
                            accentColor = CyberCyan
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { showSaveDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = AuraNeonLime),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_save_preset_dialog")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Simpan", color = ObsidianBg, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                DspSliderRow(
                    label = "PITCH SCALE",
                    valueText = String.format(Locale.US, "%.2fx", pitchVal),
                    value = pitchVal,
                    valueRange = 0.5f..2.0f,
                    onValueChange = { viewModel.setPitch(it) },
                    accentColor = AuraNeonLime,
                    testTag = "slider_pitch"
                )
                Spacer(modifier = Modifier.height(8.dp))
                DspSliderRow(
                    label = "FORMANT RESONANCE",
                    valueText = String.format(Locale.US, "%.1f", formantVal),
                    value = formantVal,
                    valueRange = -10.0f..10.0f,
                    onValueChange = { viewModel.setFormant(it) },
                    accentColor = CyberCyan,
                    testTag = "slider_formant"
                )
                Spacer(modifier = Modifier.height(8.dp))
                DspSliderRow(
                    label = "ECHO DELAY",
                    valueText = "${echoVal} ms",
                    value = echoVal.toFloat(),
                    valueRange = 0.0f..1000.0f,
                    onValueChange = { viewModel.setEchoDelay(it.toInt()) },
                    accentColor = ElectricViolet,
                    testTag = "slider_echo"
                )
                Spacer(modifier = Modifier.height(8.dp))
                DspSliderRow(
                    label = "REVERB ROOM DECAY",
                    valueText = "${(reverbVal * 100).toInt()}%",
                    value = reverbVal,
                    valueRange = 0.0f..1.0f,
                    onValueChange = { viewModel.setReverbDecay(it) },
                    accentColor = AuraLime,
                    testTag = "slider_reverb"
                )
                Spacer(modifier = Modifier.height(8.dp))
                DspSliderRow(
                    label = "SOFT CLIP DISTORTION",
                    valueText = "${(distortionVal * 100).toInt()}%",
                    value = distortionVal,
                    valueRange = 0.0f..1.0f,
                    onValueChange = { viewModel.setDistortion(it) },
                    accentColor = AlertCrimson,
                    testTag = "slider_distortion"
                )
            }
        }
    }

    if (showSaveDialog) {
        Dialog(onDismissRequest = { showSaveDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSlate),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CyberCyan)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Simpan Preset Kustom", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("Nama Preset") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = BorderGrey
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_preset_name_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = presetDesc,
                        onValueChange = { presetDesc = it },
                        label = { Text("Deskripsi") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = BorderGrey
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_preset_desc_input")
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showSaveDialog = false },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Batal", color = TextSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                viewModel.createCustomPreset(presetName, presetDesc, "custom")
                                presetName = ""
                                presetDesc = ""
                                showSaveDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraNeonLime),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("confirm_save_preset_button")
                        ) {
                            Text("Simpan", color = ObsidianBg, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
