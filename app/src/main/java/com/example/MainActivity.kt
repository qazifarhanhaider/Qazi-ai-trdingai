package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.overlay.AgentRuntimeState
import com.example.overlay.FloatingAssistantService
import com.example.ui.MainViewModel
import com.example.ui.screens.AgentDashboardScreen
import com.example.ui.screens.DemoLabScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.SmartChartAgentTheme
import com.example.ui.theme.SurfaceObsidian
import com.example.ui.theme.TextMuted

private enum class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    AGENT("agent", "Agent", Icons.Rounded.Radar, Icons.Outlined.Radar),
    DEMO("demo", "Demo Lab", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    HISTORY("history", "History", Icons.Rounded.History, Icons.Outlined.History),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check before Compose UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            SmartChartAgentTheme(darkTheme = true, dynamicColor = false) {
                SmartChartApp()
            }
        }
    }
}

@Composable
private fun SmartChartApp(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppDestination.AGENT.route

    val runtime by viewModel.runtimeState.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val aiStatus by viewModel.aiConnectionStatus.collectAsStateWithLifecycle()
    val demoState by viewModel.demoState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        AgentRuntimeState.setMainAppForeground(true)
        viewModel.refreshSystemStatus()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        AgentRuntimeState.setMainAppForeground(false)
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSystemStatus()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = FloatingAssistantService.createStartWithProjectionIntent(
                context = context,
                resultCode = result.resultCode,
                resultData = result.data!!
            )
            ContextCompat.startForegroundService(context, intent)
        } else {
            Toast.makeText(
                context,
                "Screen capture permission is required for live chart analysis.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun requestOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        overlayPermissionLauncher.launch(intent)
    }

    fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun startLiveAssistantFlow() {
        viewModel.refreshSystemStatus()
        if (!Settings.canDrawOverlays(context)) {
            Toast.makeText(
                context,
                "Please enable 'Display over other apps' first.",
                Toast.LENGTH_SHORT
            ).show()
            requestOverlaySettings()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !viewModel.permissions.value.hasNotificationPermission
        ) {
            requestNotificationsIfNeeded()
        }
        val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    fun startDemoFloatingFlow() {
        if (!Settings.canDrawOverlays(context)) {
            Toast.makeText(
                context,
                "Please enable 'Display over other apps' first.",
                Toast.LENGTH_SHORT
            ).show()
            requestOverlaySettings()
            return
        }
        viewModel.startFloatingDemoOnly()
    }

    fun navigateTo(destination: AppDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = DeepObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = SurfaceObsidian) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanAccent,
                                    selectedTextColor = CyanAccent,
                                    indicatorColor = CyanAccent.copy(alpha = 0.14f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = SurfaceObsidian) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanAccent,
                                    selectedTextColor = CyanAccent,
                                    indicatorColor = CyanAccent.copy(alpha = 0.14f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppDestination.AGENT.route,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AppDestination.AGENT.route) {
                        AgentDashboardScreen(
                            runtime = runtime,
                            permissions = permissions,
                            settings = settings,
                            aiStatus = aiStatus,
                            onRequestOverlayPermission = { requestOverlaySettings() },
                            onRequestNotificationPermission = { requestNotificationsIfNeeded() },
                            onStartLiveAssistant = { startLiveAssistantFlow() },
                            onStartDemoAssistant = { startDemoFloatingFlow() },
                            onStopAssistant = { viewModel.stopAllServices() },
                            onVerifyAiConnection = { viewModel.verifyAiConnection() },
                            onSelectLogoPreset = { viewModel.setLogoPositionPreset(it) },
                            onChangeLogoScale = { viewModel.setLogoSizeScale(it) },
                            onOpenDemoLab = { navigateTo(AppDestination.DEMO) }
                        )
                    }

                    composable(AppDestination.DEMO.route) {
                        DemoLabScreen(
                            demoState = demoState,
                            onAnalyzeDemoSample = { resId, label ->
                                viewModel.analyzeDemoResource(resId, label)
                            },
                            onAnalyzePickedUri = { uri ->
                                viewModel.analyzePickedImage(uri)
                            }
                        )
                    }

                    composable(AppDestination.HISTORY.route) {
                        HistoryScreen(
                            history = history,
                            onDeleteItem = { viewModel.deleteHistoryItem(it) },
                            onClearAll = { viewModel.clearHistory() }
                        )
                    }

                    composable(AppDestination.SETTINGS.route) {
                        SettingsScreen(
                            runtime = runtime,
                            permissions = permissions,
                            settings = settings,
                            aiStatus = aiStatus,
                            onStartLiveAssistant = { startLiveAssistantFlow() },
                            onStopAllServices = { viewModel.stopAllServices() },
                            onVerifyAiConnection = { viewModel.verifyAiConnection() },
                            onToggleDemoMode = { viewModel.setDemoMode(it) },
                            onSelectAiEngineMode = { viewModel.setAiEngineMode(it) },
                            onSelectLanguage = { viewModel.setLanguage(it) },
                            onToggleSaveHistory = { viewModel.setSaveHistoryLocally(it) },
                            onToggleAutoHideLogo = { viewModel.setAutoHideLogoOnCapture(it) },
                            onToggleStrictPrivacy = { viewModel.setStrictPrivacyMode(it) },
                            onClearHistory = { viewModel.clearHistory() }
                        )
                    }
                }
            }
        }
    }
}
