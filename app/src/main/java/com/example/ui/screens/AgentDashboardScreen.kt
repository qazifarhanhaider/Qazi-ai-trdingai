package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.LogoPositionPreset
import com.example.data.UserSettings
import com.example.overlay.AgentRuntimeSnapshot
import com.example.ui.AiConnectionStatus
import com.example.ui.PermissionSnapshot
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.CardOutline
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.SurfaceObsidian
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UnclearAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentDashboardScreen(
    runtime: AgentRuntimeSnapshot,
    permissions: PermissionSnapshot,
    settings: UserSettings,
    aiStatus: AiConnectionStatus,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onStartLiveAssistant: () -> Unit,
    onStartDemoAssistant: () -> Unit,
    onStopAssistant: () -> Unit,
    onVerifyAiConnection: () -> Unit,
    onSelectLogoPreset: (LogoPositionPreset) -> Unit,
    onChangeLogoScale: (Float) -> Unit,
    onOpenDemoLab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "DashboardGlow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "HeroGlow"
    )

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
            // Header Branding Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "SMART CHART AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanAccent
                    )
                    Text(
                        text = "Floating Vision Agent",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                }
                StatusBadge(
                    label = when {
                        runtime.isServiceRunning && runtime.hasActiveProjection -> "LIVE OVERLAY"
                        runtime.isServiceRunning -> "DEMO OVERLAY"
                        else -> "STANDBY"
                    },
                    color = when {
                        runtime.isServiceRunning && runtime.hasActiveProjection -> BullishEmerald
                        runtime.isServiceRunning -> UnclearAmber
                        else -> TextMuted
                    }
                )
            }

            // Hero Floating Agent Control Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SurfaceObsidian,
                border = BorderStroke(
                    1.dp,
                    if (runtime.isServiceRunning) CyanAccent.copy(alpha = glowAlpha) else CardOutline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    CyanAccent.copy(alpha = if (runtime.isServiceRunning) 0.12f else 0.05f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, CyanAccent.copy(alpha = glowAlpha), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_art_1797160416853),
                                    contentDescription = "Smart Chart AI Agent Emblem",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (runtime.isServiceRunning) {
                                        "Assistant Floating Above Apps"
                                    } else {
                                        "Ready to Analyze Charts"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (runtime.isServiceRunning) {
                                        "Switch to Chrome, Quotex, or any trading chart and tap the floating AI orb."
                                    } else {
                                        "Authorize overlay and screen capture to analyze live charts in any app."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        if (runtime.isServiceRunning) {
                            Button(
                                onClick = onStopAssistant,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BearishCrimson.copy(alpha = 0.18f),
                                    contentColor = BearishCrimson
                                ),
                                border = BorderStroke(1.dp, BearishCrimson.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("stop_floating_assistant_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Stop Floating Assistant",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onStartLiveAssistant,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanAccent,
                                        contentColor = DeepObsidian
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("start_floating_assistant_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Start Floating AI Assistant",
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onStartDemoAssistant,
                                        border = BorderStroke(1.dp, CardOutline),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("start_demo_floating_button")
                                    ) {
                                        Text(
                                            text = "Demo Floating",
                                            color = TextPrimary,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onOpenDemoLab,
                                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("open_demo_lab_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = CyanAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Test Chart AI",
                                            color = CyanAccent,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Permissions & Connectivity Readiness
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
                        text = "Permissions & System Readiness",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )

                    PermissionRow(
                        icon = Icons.Rounded.Layers,
                        title = "Display Over Other Apps",
                        subtitle = "Required to float the AI logo above Chrome & trading apps",
                        isGranted = permissions.canDrawOverlays,
                        actionLabel = if (permissions.canDrawOverlays) "Granted" else "Grant",
                        onAction = onRequestOverlayPermission,
                        tag = "overlay_permission_row"
                    )

                    PermissionRow(
                        icon = Icons.Rounded.ScreenShare,
                        title = "Screen Capture Session",
                        subtitle = "User-authorized single-frame capture via Android MediaProjection",
                        isGranted = runtime.hasActiveProjection,
                        actionLabel = if (runtime.hasActiveProjection) "Active" else "Authorize",
                        onAction = onStartLiveAssistant,
                        tag = "projection_permission_row"
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PermissionRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Foreground Session Notice",
                            subtitle = "Keeps screen capture visible in your notification shade",
                            isGranted = permissions.hasNotificationPermission,
                            actionLabel = if (permissions.hasNotificationPermission) "Granted" else "Allow",
                            onAction = onRequestNotificationPermission,
                            tag = "notification_permission_row"
                        )
                    }

                    PermissionRow(
                        icon = Icons.Rounded.CloudDone,
                        title = "Free AI Vision Engine",
                        subtitle = when (aiStatus) {
                            AiConnectionStatus.Unknown -> if (permissions.isInternetConnected) {
                                "Free Cloud + On-Device Fallback Ready • Tap Verify"
                            } else {
                                "Offline • On-Device Free Vision (ML Kit + Candle Scanner) ready"
                            }
                            AiConnectionStatus.Checking -> "Checking free-tier Gemini models..."
                            is AiConnectionStatus.Connected -> "Connected • ${aiStatus.modelLabel}"
                            is AiConnectionStatus.FallbackReady -> aiStatus.message
                        },
                        isGranted = true,
                        actionLabel = if (aiStatus is AiConnectionStatus.Checking) "..." else "Verify",
                        onAction = onVerifyAiConnection,
                        tag = "ai_connection_row"
                    )
                }
            }

            // Floating Logo Position & Size Quick Controls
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Floating Logo Position & Size",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LogoPositionPreset.entries.forEach { preset ->
                            val selected = settings.logoPositionPreset == preset
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectLogoPreset(preset) },
                                label = { Text(preset.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanAccent.copy(alpha = 0.16f),
                                    selectedLabelColor = CyanAccent
                                )
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Logo Size",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "${(settings.logoSizeScale * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent
                            )
                        }
                        Slider(
                            value = settings.logoSizeScale,
                            onValueChange = onChangeLogoScale,
                            valueRange = 0.85f..1.25f,
                            colors = SliderDefaults.colors(
                                thumbColor = CyanAccent,
                                activeTrackColor = CyanAccent
                            )
                        )
                    }
                }
            }

            // Safety & Educational Guarantee Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ElevatedSlate,
                border = BorderStroke(1.dp, BullishEmerald.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = BullishEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Educational Paper Trading & Privacy First",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Never places trades, never taps Buy/Sell/Deposit, never reads credentials, and captures a single frame only when you tap the floating AI logo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(label: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(99.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.RadioButtonChecked,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isGranted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ElevatedSlate)
            .clickable(onClick = onAction)
            .padding(12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isGranted) BullishEmerald else UnclearAmber,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        TextButton(onClick = onAction) {
            if (isGranted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = BullishEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
            } else {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = UnclearAmber,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = actionLabel,
                color = if (isGranted) BullishEmerald else CyanAccent
            )
        }
    }
}
