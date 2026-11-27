package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AiUiState
import com.example.audio.CustomCreatedSdkPlugin
import com.example.audio.DynamicExpressiveFormulaPlugin
import com.example.audio.ThirdPartyPluginRegistry
import com.example.audio.VoiceSelfAdaptationEngine
import com.example.auth.performGoogleSignOut
import com.example.data.CloudUiState
import com.example.data.UsageStats
import com.example.data.VoicePlugin
import com.example.ui.components.AuraCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.UsageAnalyticsChart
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
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.VoiceChangerViewModel
import com.google.firebase.auth.FirebaseUser
import java.util.Locale

@Composable
fun HubSystemScreen(
    viewModel: VoiceChangerViewModel,
    currentUser: FirebaseUser,
    plugins: List<VoicePlugin>,
    stats: List<UsageStats>,
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Segmented Sub-Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CardSlate)
                .border(1.dp, BorderGrey, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0 to "Plugin & SDK AI", 1 to "Dasbor & Sistem").forEach { (idx, label) ->
                val selected = selectedSubTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) AuraNeonLime.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { onSelectSubTab(idx) }
                        .testTag("hub_subtab_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) AuraNeonLime else TextSecondary
                    )
                }
            }
        }

        if (selectedSubTab == 0) {
            PluginsAndSdkContent(viewModel = viewModel, plugins = plugins)
        } else {
            SystemDashboardContent(viewModel = viewModel, currentUser = currentUser, stats = stats)
        }
    }
}

@Composable
private fun PluginsAndSdkContent(
    viewModel: VoiceChangerViewModel,
    plugins: List<VoicePlugin>
) {
    val refreshTick by viewModel.pluginRefreshCounter.collectAsStateWithLifecycle()
    val aiPluginState by viewModel.aiPluginState.collectAsStateWithLifecycle()
    val logs by VoiceSelfAdaptationEngine.adaptationLogs.collectAsStateWithLifecycle(initialValue = emptyList())
    val isHealthy by VoiceSelfAdaptationEngine.isHealthy.collectAsStateWithLifecycle(initialValue = true)

    var aiPluginPrompt by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Semua") }
    var isLogsExpanded by remember { mutableStateOf(false) }

    val registeredThirdParty = remember(refreshTick) { ThirdPartyPluginRegistry.getAllPlugins() }
    val categories = listOf(
        "Semua", "Anime & Vocaloid", "Kartun & Meme", "Karakter Game",
        "Musisi & Artis", "Influencer & Streamer", "Tokoh Publik"
    )

    val filteredPlugins = plugins.filter {
        (selectedCategory == "Semua" || it.category == selectedCategory) &&
            (it.name.contains(searchQuery, ignoreCase = true) || it.description.contains(searchQuery, ignoreCase = true))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Gemini AI DSP Plugin Architect
        item {
            AuraCard(borderColor = CyberCyan.copy(alpha = 0.45f)) {
                SectionHeader(
                    icon = Icons.Rounded.Code,
                    title = "Arsitek Plugin DSP (Gemini AI)",
                    subtitle = "Deskripsikan efek audio kustom (Phaser, Overdrive, Bitcrusher, Megaphone). Gemini AI merancang parameter & kode DSP lalu memasangnya ke pipeline live.",
                    accentColor = CyberCyan,
                    badgeText = "SDK V3"
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = aiPluginPrompt,
                    onValueChange = { aiPluginPrompt = it },
                    label = { Text("Deskripsi Efek Plugin") },
                    placeholder = { Text("Misal: Efek radio walkie-talkie polisi taktis yang tajam") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = CyberCyan,
                        unfocusedBorderColor = BorderGrey
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_plugin_prompt_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.generateAiDspPlugin(aiPluginPrompt) },
                    enabled = aiPluginState !is AiUiState.Loading,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ai_plugin_design_button")
                ) {
                    if (aiPluginState is AiUiState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianBg, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Merancang DSP via Gemini AI...", color = ObsidianBg, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ObsidianBg)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rancang Plugin DSP via Gemini AI", color = ObsidianBg, fontWeight = FontWeight.Bold)
                    }
                }

                when (val state = aiPluginState) {
                    is AiUiState.Error -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(state.message, style = MaterialTheme.typography.bodySmall, color = AlertCrimson)
                    }
                    is AiUiState.Success -> {
                        val bp = state.data
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianBg)
                                .border(1.dp, AuraNeonLime.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Column {
                                Text(bp.pluginName, style = MaterialTheme.typography.titleSmall, color = AuraNeonLime)
                                Text(bp.rationale, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CardSlate)
                                        .padding(8.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = bp.kotlinSnippet,
                                        color = CyberCyan,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = { viewModel.installAiPluginBlueprint(bp) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AuraNeonLime),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("install_ai_plugin_button")
                                ) {
                                    Text("Pasang & Aktifkan di Pipeline", color = ObsidianBg, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }

        // 2. Active Third-Party & Custom DSP Plugins
        item {
            AuraCard {
                SectionHeader(
                    icon = Icons.Rounded.Extension,
                    title = "Pipeline Plugin DSP Aktif",
                    subtitle = "Aktifkan atau atur parameter efek modular secara real-time.",
                    accentColor = ElectricViolet
                )
                Spacer(modifier = Modifier.height(12.dp))

                registeredThirdParty.forEach { plugin ->
                    var checked by remember(refreshTick, plugin.id) { mutableStateOf(plugin.isEnabled) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardSlateHigh)
                            .border(
                                1.dp,
                                if (checked) CyberCyan.copy(alpha = 0.5f) else BorderGrey,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plugin.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text("by ${plugin.developer}", style = MaterialTheme.typography.labelSmall, color = ElectricViolet)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(plugin.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Switch(
                                checked = checked,
                                onCheckedChange = {
                                    checked = it
                                    viewModel.toggleThirdPartyPlugin(plugin.id, it)
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CyberCyan)
                            )
                        }

                        if (plugin is DynamicExpressiveFormulaPlugin && checked) {
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = BorderGrey)
                            Spacer(modifier = Modifier.height(8.dp))
                            var bits by remember { mutableStateOf(plugin.bitCrushBits.toFloat()) }
                            Text("Bitcrush Resolution: ${bits.toInt()}-bit", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                            Slider(
                                value = bits,
                                onValueChange = {
                                    bits = it
                                    plugin.bitCrushBits = it.toInt()
                                },
                                valueRange = 1f..16f,
                                colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
                            )
                        }

                        if (plugin is CustomCreatedSdkPlugin && checked) {
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = BorderGrey)
                            Spacer(modifier = Modifier.height(8.dp))
                            var p1 by remember(plugin.param1) { mutableStateOf(plugin.param1) }
                            var p2 by remember(plugin.param2) { mutableStateOf(plugin.param2) }
                            Text("Intensity (P1): ${(p1 * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                            Slider(
                                value = p1,
                                onValueChange = { p1 = it; plugin.param1 = it },
                                onValueChangeFinished = { viewModel.syncCustomPluginParamsToCloud(plugin) },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = AuraNeonLime, activeTrackColor = AuraNeonLime)
                            )
                            Text("Mix / Cutoff (P2): ${(p2 * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                            Slider(
                                value = p2,
                                onValueChange = { p2 = it; plugin.param2 = it },
                                onValueChangeFinished = { viewModel.syncCustomPluginParamsToCloud(plugin) },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    onClick = { viewModel.deleteCustomCloudPlugin(plugin.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Hapus Plugin ${plugin.name}",
                                        tint = AlertCrimson
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Self-Adaptation Telemetry HUD
        item {
            AuraCard(borderColor = if (isHealthy) AuraLime.copy(alpha = 0.5f) else AlertCrimson) {
                SectionHeader(
                    icon = Icons.Rounded.Healing,
                    title = "Self-Adaptation & Telemetry HUD",
                    subtitle = "Pemulihan otomatis fokus audio, jitter buffer, dan klip amplitudo.",
                    accentColor = if (isHealthy) AuraNeonLime else AlertCrimson,
                    badgeText = if (isHealthy) "PRIMED" else "HEALING"
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { isLogsExpanded = !isLogsExpanded },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(if (isLogsExpanded) "Tutup Log" else "Lihat Log (${logs.size})", color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = { VoiceSelfAdaptationEngine.resetDiagnostics() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", color = CyberCyan)
                    }
                }

                if (isLogsExpanded) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianBg)
                            .border(1.dp, BorderGrey, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (logs.isEmpty()) {
                            Text("Belum ada log telemetri. Aktifkan Live Voice untuk memantau.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                logs.reversed().forEach { line ->
                                    Text(
                                        text = line,
                                        color = if (line.contains("ERR") || line.contains("FAIL")) AlertCrimson else CyberCyan,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Voice Models Catalog
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Katalog Model Karakter Suara", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari model karakter...", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = CyberCyan,
                        unfocusedBorderColor = BorderGrey
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        val isSel = selectedCategory == cat
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isSel) AuraLime else CardSlate)
                                .border(1.dp, if (isSel) AuraNeonLime else BorderGrey, RoundedCornerShape(20.dp))
                                .clickable { selectedCategory = cat }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSel) ObsidianBg else TextPrimary,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        items(filteredPlugins, key = { it.id }) { plugin ->
            AuraCard(borderColor = if (plugin.isDownloaded) AuraNeonLime.copy(alpha = 0.5f) else BorderGrey) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardSlateHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Face,
                            contentDescription = null,
                            tint = if (plugin.isDownloaded) AuraNeonLime else TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(plugin.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(plugin.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Star, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("${plugin.rating}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Text("• ${plugin.fileSize}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { viewModel.toggleDownloadPlugin(plugin) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (plugin.isDownloaded) AlertCrimson else AuraLime
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = if (plugin.isDownloaded) "Hapus" else "Pasang",
                            color = if (plugin.isDownloaded) Color.White else ObsidianBg,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemDashboardContent(
    viewModel: VoiceChangerViewModel,
    currentUser: FirebaseUser,
    stats: List<UsageStats>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val cloudPresetsState by viewModel.cloudPresetsState.collectAsStateWithLifecycle()
    val cloudStatsState by viewModel.cloudStatsState.collectAsStateWithLifecycle()
    val cloudSyncError by viewModel.cloudSyncError.collectAsStateWithLifecycle()

    val aiInsightsState by viewModel.aiInsightsState.collectAsStateWithLifecycle()
    val autoBackupEnabled by viewModel.autoBackupEnabled.collectAsStateWithLifecycle()
    val isExportingBackup by viewModel.isExportingBackup.collectAsStateWithLifecycle()
    val lastBackupTime by viewModel.lastBackupTime.collectAsStateWithLifecycle()
    val lastBackupChecksum by viewModel.lastBackupChecksum.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 0. Firebase Account & Real-time Firestore Cloud Sync Card
        item {
            val syncBadge = when {
                cloudPresetsState is CloudUiState.Error || cloudStatsState is CloudUiState.Error -> "ERROR"
                cloudPresetsState is CloudUiState.Loading -> "SYNC..."
                else -> "SYNCED"
            }
            val syncedPresetCount = (cloudPresetsState as? CloudUiState.Success)?.data?.size ?: 0
            val syncedStatCount = (cloudStatsState as? CloudUiState.Success)?.data?.size ?: 0

            AuraCard(borderColor = AuraNeonLime.copy(alpha = 0.5f)) {
                SectionHeader(
                    icon = Icons.Rounded.CloudDone,
                    title = "Akun Google & Firestore Sync",
                    subtitle = "${currentUser.displayName ?: "Pengguna AuraVoice"} • ${currentUser.email ?: currentUser.uid}",
                    accentColor = AuraNeonLime,
                    badgeText = syncBadge
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Preset Cloud: $syncedPresetCount • Sesi Cloud: $syncedStatCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberCyan
                )
                if (!cloudSyncError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = cloudSyncError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertCrimson
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        performGoogleSignOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            beforeSignOut = { viewModel.stopEngineAndOverlayForSignOut() }
                        )
                    },
                    border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.Rounded.Logout, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Keluar Akun Google", color = AlertCrimson, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 1. Gemini AI System & Acoustic Insights
        item {
            AuraCard(borderColor = CyberCyan.copy(alpha = 0.45f)) {
                SectionHeader(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Evaluasi Cerdas Gemini AI",
                    subtitle = "Analisis otomatis riwayat penggunaan, telemetri latensi, dan rekomendasi tuning terbaik.",
                    accentColor = CyberCyan,
                    badgeText = "INSIGHTS"
                )
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { viewModel.generateAiSystemInsights() },
                    enabled = aiInsightsState !is AiUiState.Loading,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("generate_ai_insights_button")
                ) {
                    if (aiInsightsState is AiUiState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianBg, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Menganalisis Data...", color = ObsidianBg, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ObsidianBg)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Analisis Performa via Gemini AI", color = ObsidianBg, fontWeight = FontWeight.Bold)
                    }
                }

                when (val state = aiInsightsState) {
                    is AiUiState.Error -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(state.message, style = MaterialTheme.typography.bodySmall, color = AlertCrimson)
                    }
                    is AiUiState.Success -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardSlateHigh)
                                .border(1.dp, CyberCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = state.data,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }

        // 2. Usage Statistics & Export Report
        item {
            AuraCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionHeader(
                            icon = Icons.Rounded.Analytics,
                            title = "Statistik Aktivitas Vokal",
                            subtitle = "Total sesi tercatat: ${stats.size} sesi",
                            accentColor = AuraNeonLime
                        )
                    }
                    IconButton(
                        onClick = { viewModel.exportStatsReport() },
                        modifier = Modifier.testTag("export_stats_report_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Ekspor Laporan", tint = CyberCyan)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                UsageAnalyticsChart(stats)
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { viewModel.exportStatsReport() },
                    colors = ButtonDefaults.buttonColors(containerColor = CardSlateHigh),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ekspor & Bagikan Laporan (.txt)", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 3. Real Local JSON Backup & SHA-256 Integrity
        item {
            AuraCard {
                SectionHeader(
                    icon = Icons.Rounded.Backup,
                    title = "Cadangan Lokal & Integritas SHA-256",
                    subtitle = "Ekspor seluruh preset & konfigurasi ke berkas JSON lokal dengan verifikasi hash.",
                    accentColor = AuraNeonLime
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pencadangan Otomatis Lokal", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            text = if (lastBackupChecksum.isNotBlank()) "Terakhir: $lastBackupTime (SHA: $lastBackupChecksum)" else "Terakhir: $lastBackupTime",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = autoBackupEnabled,
                        onCheckedChange = { viewModel.toggleAutoBackup(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = AuraNeonLime)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { viewModel.exportIntegrityBackup() },
                    enabled = !isExportingBackup,
                    colors = ButtonDefaults.buttonColors(containerColor = AuraLime),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("create_integrity_backup_button")
                ) {
                    if (isExportingBackup) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianBg, strokeWidth = 2.dp)
                    } else {
                        Text("Buat Cadangan JSON + Checksum Sekarang", color = ObsidianBg, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
