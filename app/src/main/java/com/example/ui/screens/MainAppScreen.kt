package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.AuraNeonLime
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CardSlateHigh
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.VoiceChangerViewModel
import com.google.firebase.auth.FirebaseUser

private data class NavDestination(
    val index: Int,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScreen(viewModel: VoiceChangerViewModel, currentUser: FirebaseUser) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var aiBrainSubTab by remember { mutableIntStateOf(0) }
    var hubSubTab by remember { mutableIntStateOf(0) }

    val presets by viewModel.allPresets.collectAsStateWithLifecycle()
    val stats by viewModel.allStats.collectAsStateWithLifecycle()
    val plugins by viewModel.allPlugins.collectAsStateWithLifecycle()
    val isLiveEnabled by viewModel.isLiveEnabled.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasMicPermission = result[Manifest.permission.RECORD_AUDIO] == true
    }

    val requestNeededPermissions: () -> Unit = {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    val destinations = remember {
        listOf(
            NavDestination(0, "Studio", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_studio"),
            NavDestination(1, "AI Brain", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai_brain"),
            NavDestination(2, "Presets", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_presets"),
            NavDestination(3, "Overlay", Icons.Rounded.Layers, Icons.Outlined.Layers, "nav_overlay"),
            NavDestination(4, "Hub", Icons.Rounded.Hub, Icons.Outlined.Hub, "nav_hub")
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        val useNavigationRail = maxWidth >= 720.dp

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (isLiveEnabled) AuraNeonLime else CyberCyan)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "AURAVOICE",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.6.sp
                                ),
                                color = TextPrimary
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.testTag("topbar_ai_brain_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Buka Gemini AI Brain",
                                tint = CyberCyan
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                selectedTab = 4
                                hubSubTab = 1
                                viewModel.generateAiSystemInsights()
                            },
                            modifier = Modifier.testTag("topbar_ai_insights_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Analytics,
                                contentDescription = "Buka Dasbor & Wawasan AI",
                                tint = AuraNeonLime
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = SurfaceElevated
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = SurfaceElevated,
                        tonalElevation = 6.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        destinations.forEach { dest ->
                            val selected = selectedTab == dest.index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = dest.index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AuraNeonLime,
                                    selectedTextColor = AuraNeonLime,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                    indicatorColor = CardSlateHigh
                                )
                            )
                        }
                    }
                }
            },
            containerColor = ObsidianBg
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = SurfaceElevated,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        destinations.forEach { dest ->
                            val selected = selectedTab == dest.index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = dest.index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AuraNeonLime,
                                    selectedTextColor = AuraNeonLime,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                    indicatorColor = CardSlateHigh
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        when (selectedTab) {
                            0 -> StudioScreen(
                                viewModel = viewModel,
                                presets = presets,
                                hasMicPermission = hasMicPermission,
                                onRequestMicPermission = requestNeededPermissions,
                                onOpenAiBrainTab = {
                                    aiBrainSubTab = 0
                                    selectedTab = 1
                                },
                                onOpenLiveVoiceTab = {
                                    aiBrainSubTab = 2
                                    selectedTab = 1
                                }
                            )
                            1 -> AiBrainScreen(
                                viewModel = viewModel,
                                activeMode = aiBrainSubTab,
                                onModeChange = { aiBrainSubTab = it }
                            )
                            2 -> PresetsScreen(
                                viewModel = viewModel,
                                presets = presets,
                                onOpenAiBrainTab = { selectedTab = 1 }
                            )
                            3 -> OverlayScreen(
                                viewModel = viewModel,
                                hasMicPermission = hasMicPermission,
                                onRequestMicPermission = requestNeededPermissions
                            )
                            4 -> HubSystemScreen(
                                viewModel = viewModel,
                                currentUser = currentUser,
                                plugins = plugins,
                                stats = stats,
                                selectedSubTab = hubSubTab,
                                onSelectSubTab = { hubSubTab = it }
                            )
                        }
                    }
                }
            }
        }
    }
}
