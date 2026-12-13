package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiEngineMode
import com.example.ai.AppLanguage
import com.example.data.UserSettings
import com.example.overlay.AgentRuntimeSnapshot
import com.example.ui.AiConnectionStatus
import com.example.ui.PermissionSnapshot
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.CardOutline
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.SurfaceObsidian
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UnclearAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    runtime: AgentRuntimeSnapshot,
    permissions: PermissionSnapshot,
    settings: UserSettings,
    aiStatus: AiConnectionStatus,
    onStartLiveAssistant: () -> Unit,
    onStopAllServices: () -> Unit,
    onVerifyAiConnection: () -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onSelectAiEngineMode: (AiEngineMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleAutoHideLogo: (Boolean) -> Unit,
    onToggleStrictPrivacy: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    var showBuildGuide by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = SurfaceObsidian,
            title = { Text("Clear Analysis History?", color = TextPrimary) },
            text = {
                Text(
                    "All locally saved chart analysis entries will be permanently removed.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearHistory()
                        showClearConfirm = false
                    }
                ) {
                    Text("Clear History", color = BearishCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showBuildGuide) {
        AlertDialog(
            onDismissRequest = { showBuildGuide = false },
            containerColor = SurfaceObsidian,
            title = { Text("APK Build & Safety Guide", color = TextPrimary) },
            text = {
                Text(
                    "• Build Debug APK: ./gradlew :app:assembleDebug\n" +
                        "• Build Release AAB: ./gradlew :app:bundleRelease\n" +
                        "• Free AI Stack: Free-tier Gemini Vision (3.5 Flash-Lite / 4 Hydrogen / 3.8 Flash) + Automatic Free On-Device Fallback (Google ML Kit OCR & Candlestick Geometry). Zero billing required.\n" +
                        "• Safety Policy: Educational & simulated paper trading only. Never interacts with Buy/Sell/Deposit controls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showBuildGuide = false }) {
                    Text("Close", color = CyanAccent)
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "CONFIGURATION & PRIVACY",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent
                )
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }

            // Assistant & Permission Status
            SettingsSection(title = "Assistant & Free AI Connection") {
                StatusDetailRow(
                    icon = Icons.Rounded.ScreenShare,
                    label = "Screen Capture Permission",
                    value = if (runtime.hasActiveProjection) "Authorized & Active" else "Not Active (Tap Authorize)",
                    valueColor = if (runtime.hasActiveProjection) BullishEmerald else UnclearAmber,
                    onClick = onStartLiveAssistant
                )
                StatusDetailRow(
                    icon = Icons.Rounded.CloudDone,
                    label = "Free AI Vision Engine",
                    value = when (aiStatus) {
                        AiConnectionStatus.Unknown -> if (permissions.isInternetConnected) {
                            "Free Cloud + On-Device Fallback Ready • Tap to test"
                        } else {
                            "Offline • On-Device Free Vision Ready"
                        }
                        AiConnectionStatus.Checking -> "Checking free-tier Gemini models..."
                        is AiConnectionStatus.Connected -> "Connected (${aiStatus.modelLabel})"
                        is AiConnectionStatus.FallbackReady -> aiStatus.message
                    },
                    valueColor = when (aiStatus) {
                        is AiConnectionStatus.Connected -> BullishEmerald
                        is AiConnectionStatus.FallbackReady -> CyanAccent
                        else -> CyanAccent
                    },
                    onClick = onVerifyAiConnection
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onStartLiveAssistant,
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_start_assistant_button")
                    ) {
                        Text(
                            text = if (runtime.isServiceRunning) "Re-authorize Capture" else "Start Assistant",
                            color = CyanAccent
                        )
                    }
                    OutlinedButton(
                        onClick = onVerifyAiConnection,
                        border = BorderStroke(1.dp, CardOutline),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_test_ai_button")
                    ) {
                        Text("Test Free AI", color = TextPrimary)
                    }
                }
            }

            // Free Engine & Demo Analysis Mode
            SettingsSection(title = "Free Analysis Engine & Demo Mode") {
                Text(
                    text = "Engine Mode (100% Free, Zero Billing)",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiEngineMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.aiEngineMode == mode,
                            onClick = { onSelectAiEngineMode(mode) },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanAccent.copy(alpha = 0.16f),
                                selectedLabelColor = CyanAccent
                            )
                        )
                    }
                }
                Text(
                    text = settings.aiEngineMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                ToggleRow(
                    icon = Icons.Rounded.Science,
                    title = "Demo Analysis Mode",
                    subtitle = "Use bundled reference charts when tapping the floating logo without live screen capture",
                    checked = settings.demoModeEnabled,
                    onCheckedChange = onToggleDemoMode,
                    tag = "settings_demo_mode_switch"
                )
            }

            // Language Settings
            SettingsSection(title = "Language Settings") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "AI Analysis Output Language",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanAccent.copy(alpha = 0.16f),
                                selectedLabelColor = CyanAccent
                            )
                        )
                    }
                }
            }

            // Privacy Settings
            SettingsSection(title = "Privacy Settings") {
                ToggleRow(
                    icon = Icons.Rounded.Lock,
                    title = "Strict Privacy Mode",
                    subtitle = "Discard screen frames from RAM immediately after analysis; never write screenshots to disk",
                    checked = settings.strictPrivacyMode,
                    onCheckedChange = onToggleStrictPrivacy,
                    tag = "settings_strict_privacy_switch"
                )
                ToggleRow(
                    icon = Icons.Rounded.Lock,
                    title = "Save Analysis History Locally",
                    subtitle = "Store text summaries on-device in Room database",
                    checked = settings.saveHistoryLocally,
                    onCheckedChange = onToggleSaveHistory,
                    tag = "settings_save_history_switch"
                )
                ToggleRow(
                    icon = Icons.Rounded.Lock,
                    title = "Auto-Hide Floating Logo on Capture",
                    subtitle = "Temporarily hides the orb for ~110ms so it never blocks chart candles",
                    checked = settings.autoHideLogoOnCapture,
                    onCheckedChange = onToggleAutoHideLogo,
                    tag = "settings_autohide_switch"
                )
            }

            // Maintenance & Service Kill Switch
            SettingsSection(title = "Data & Background Services") {
                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    border = BorderStroke(1.dp, CardOutline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_clear_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = UnclearAmber
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Clear Analysis History", color = UnclearAmber)
                }

                Button(
                    onClick = onStopAllServices,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BearishCrimson,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("settings_stop_all_services_button")
                ) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Stop All Background Services",
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = { showBuildGuide = true },
                    border = BorderStroke(1.dp, CardOutline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Build,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("APK Build & Safety Guide", color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SurfaceObsidian,
        border = BorderStroke(1.dp, CardOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            content()
        }
    }
}

@Composable
private fun StatusDetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ElevatedSlate,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = valueColor)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(value, style = MaterialTheme.typography.bodySmall, color = valueColor)
            }
        }
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CyanAccent,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CyanAccent,
                checkedTrackColor = CyanAccent.copy(alpha = 0.25f)
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
