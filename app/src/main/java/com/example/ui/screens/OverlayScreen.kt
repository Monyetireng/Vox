package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AuraCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AlertCrimson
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlayScreen(
    viewModel: VoiceChangerViewModel,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit
) {
    val isOverlayEnabled by viewModel.isOverlayEnabled.collectAsStateWithLifecycle()
    val overlayAlpha by viewModel.overlayAlpha.collectAsStateWithLifecycle()
    val targetApp by viewModel.targetOverlayApp.collectAsStateWithLifecycle()
    val targetAppsList by viewModel.targetAppsList.collectAsStateWithLifecycle()

    val isAutoAdaptationActive by viewModel.isAutoAdaptationActive.collectAsStateWithLifecycle()
    val isCalibrating by viewModel.isCalibrating.collectAsStateWithLifecycle()
    val calibrationProgress by viewModel.calibrationProgress.collectAsStateWithLifecycle()
    val calibrationStatus by viewModel.calibrationStatus.collectAsStateWithLifecycle()
    val calibrationError by viewModel.calibrationError.collectAsStateWithLifecycle()

    val calibratedVocalTone by viewModel.calibratedVocalTone.collectAsStateWithLifecycle()
    val calibratedPitchHz by viewModel.calibratedPitchHz.collectAsStateWithLifecycle()
    val calibratedResonance by viewModel.calibratedResonance.collectAsStateWithLifecycle()
    val calibratedNoiseDb by viewModel.calibratedNoiseDb.collectAsStateWithLifecycle()
    val calibrationSummary by viewModel.calibrationSummary.collectAsStateWithLifecycle()

    var customAppInput by remember { mutableStateOf("") }
    var selectedBrand by remember { mutableStateOf("Xiaomi") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Gemini AI Calibration & Acoustic Adaptation
        item {
            AuraCard(borderColor = CyberCyan.copy(alpha = 0.45f)) {
                SectionHeader(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Kalibrasi & Adaptasi Vokal Gemini AI",
                    subtitle = "Mengukur frekuensi F0 & kebisingan ruangan dari mikrofon nyata lalu menyelaraskan DSP secara cerdas via Gemini AI.",
                    accentColor = CyberCyan,
                    badgeText = "GEMINI AI"
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Adaptasi Akustik Otomatis", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Otomatis selaraskan profil saat mengganti target aplikasi", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = isAutoAdaptationActive,
                        onCheckedChange = { viewModel.setAutoAdaptationActive(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CyberCyan),
                        modifier = Modifier.testTag("auto_adapt_switch")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isCalibrating) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardSlateHigh)
                            .padding(12.dp)
                    ) {
                        Text("Kalibrasi Akustik Berjalan...", style = MaterialTheme.typography.labelLarge, color = CyberCyan)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(calibrationStatus, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { calibrationProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = AuraNeonLime,
                            trackColor = BorderGrey
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (!hasMicPermission) onRequestMicPermission()
                                else viewModel.startVoiceCalibration()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraNeonLime),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 52.dp)
                                .testTag("calibrate_voice_button")
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kalibrasi AI", color = ObsidianBg, fontWeight = FontWeight.Bold)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardSlateHigh)
                                .border(1.dp, BorderGrey, RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            Text("PROFIL VOKAL", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(calibratedVocalTone, style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                            Text(
                                text = if (calibratedPitchHz > 0) "F0: ${calibratedPitchHz}Hz • ${calibratedNoiseDb}dB" else "Noise: ${calibratedNoiseDb}dB",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                if (!calibrationError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = calibrationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertCrimson
                    )
                }

                if (calibrationSummary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CyberCyan.copy(alpha = 0.08f))
                            .border(1.dp, CyberCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Column {
                            Text(
                                text = "Diagnosis Gemini AI ($calibratedResonance • $targetApp)",
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraNeonLime
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = calibrationSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // 2. Floating Widget & Target App Selection
        item {
            AuraCard {
                SectionHeader(
                    icon = Icons.Rounded.Layers,
                    title = "Widget Overlay & Target Aplikasi",
                    subtitle = "Panel kontrol suara melayang di atas game atau aplikasi voice chat.",
                    accentColor = AuraNeonLime
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Aktifkan Widget Melayang", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Memerlukan izin 'Tampil di atas aplikasi lain'", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = isOverlayEnabled,
                        onCheckedChange = { viewModel.toggleOverlay(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = AuraNeonLime),
                        modifier = Modifier.testTag("overlay_toggle_switch")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Transparansi Overlay: ${(overlayAlpha * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )
                Slider(
                    value = overlayAlpha,
                    onValueChange = { viewModel.setOverlayAlpha(it) },
                    valueRange = 0.2f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = CyberCyan,
                        activeTrackColor = CyberCyan,
                        inactiveTrackColor = BorderGrey
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("Pilih Target Aplikasi:", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    targetAppsList.forEach { appName ->
                        val isSelected = targetApp == appName
                        Box(
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) AuraLime.copy(alpha = 0.22f) else CardSlateHigh)
                                .border(1.dp, if (isSelected) AuraNeonLime else BorderGrey, RoundedCornerShape(10.dp))
                                .clickable { viewModel.setTargetOverlayApp(appName) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = appName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) AuraNeonLime else TextPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customAppInput,
                        onValueChange = { customAppInput = it },
                        placeholder = { Text("Tambah app (cth. TikTok, CoD)", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = BorderGrey
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_app_input")
                    )
                    Button(
                        onClick = {
                            if (customAppInput.isNotBlank()) {
                                viewModel.addCustomTargetApp(customAppInput)
                                customAppInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("add_custom_app_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah Aplikasi", tint = ObsidianBg)
                    }
                }
            }
        }

        // 3. Live Preview of Floating Panel
        item {
            AuraCard(borderColor = CyberCyan.copy(alpha = 0.3f)) {
                Text(
                    text = "PRATINJAU OVERLAY AKTIF",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianBg)
                        .border(1.dp, BorderGrey, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Sesi Aktif: $targetApp",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .alpha(overlayAlpha)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardSlateHigh)
                            .border(1.dp, CyberCyan, RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = AuraNeonLime, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("AuraVoice HUD", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                Text(
                                    text = if (isAutoAdaptationActive) "AI: $calibratedVocalTone" else "Target: $targetApp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberCyan
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Device Compatibility Guide
        item {
            AuraCard {
                SectionHeader(
                    icon = Icons.Rounded.PhoneAndroid,
                    title = "Panduan Stabilitas Perangkat",
                    subtitle = "Pengaturan background & izin overlay untuk ROM Android modern.",
                    accentColor = AuraNeonLime
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Xiaomi", "Samsung", "OPPO", "Vivo", "A15+").forEach { brand ->
                        val sel = selectedBrand == brand
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) CyberCyan.copy(alpha = 0.16f) else CardSlateHigh)
                                .border(1.dp, if (sel) CyberCyan else BorderGrey, RoundedCornerShape(8.dp))
                                .clickable { selectedBrand = brand },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(brand, style = MaterialTheme.typography.labelSmall, color = if (sel) CyberCyan else TextPrimary)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                val steps = when (selectedBrand) {
                    "Xiaomi" -> listOf(
                        "Info Aplikasi -> Izin Lainnya -> aktifkan 'Tampilkan jendela pop-up di latar belakang'.",
                        "Setel Penghemat Baterai ke 'Tidak Ada Pembatasan' dan aktifkan Autostart."
                    )
                    "Samsung" -> listOf(
                        "Pengaturan -> Aplikasi -> AuraVoice -> Baterai -> pilih 'Tidak Dibatasi'.",
                        "Aktifkan 'Muncul di Atas' (Appear on top) dan kunci aplikasi di Recent Apps."
                    )
                    "OPPO" -> listOf(
                        "Info Aplikasi -> Konsumsi Baterai -> Izinkan aktivitas latar belakang.",
                        "Aktifkan izin Floating Window di 'Tampilkan di Atas Aplikasi Lain'."
                    )
                    "Vivo" -> listOf(
                        "iManager -> Manajemen Izin -> aktifkan Autostart untuk AuraVoice.",
                        "Izinkan konsumsi daya tinggi latar belakang & jendela melayang."
                    )
                    else -> listOf(
                        "Pada Android 15+, pastikan izin Mikrofon & Notifikasi aktif agar Foreground Service audio berjalan stabil.",
                        "Matikan pembatasan aplikasi latar belakang jika koneksi suara terputus saat berpindah game."
                    )
                }
                steps.forEachIndexed { idx, tip ->
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(AuraLime),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = ObsidianBg)
                        }
                        Text(tip, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
    }
}
