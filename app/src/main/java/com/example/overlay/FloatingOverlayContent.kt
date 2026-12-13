package com.example.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.ChartAnalysisResult
import com.example.ai.TrendClassification
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.SurfaceObsidian
import com.example.ui.theme.UnclearAmber
import kotlin.math.roundToInt

@Composable
fun FloatingOverlayContent(
    overlayState: OverlayUiState,
    hasProjection: Boolean,
    isDemoMode: Boolean,
    logoScale: Float,
    onLogoClick: () -> Unit,
    onCloseResult: () -> Unit,
    onRetry: () -> Unit,
    onCancelAnalysis: () -> Unit,
    onDragDelta: (dx: Int, dy: Int) -> Unit,
    onDragEnd: () -> Unit
) {
    AnimatedContent(
        targetState = overlayState,
        transitionSpec = {
            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
        },
        label = "FloatingOverlayTransition"
    ) { state ->
        when (state) {
            OverlayUiState.Collapsed -> {
                FloatingAiOrb(
                    hasProjection = hasProjection,
                    isDemoMode = isDemoMode,
                    scale = logoScale,
                    onClick = onLogoClick,
                    onDragDelta = onDragDelta,
                    onDragEnd = onDragEnd
                )
            }

            OverlayUiState.Capturing,
            OverlayUiState.Analyzing -> {
                FloatingAnalyzingPill(
                    isCapturing = state is OverlayUiState.Capturing,
                    onCancel = onCancelAnalysis,
                    onDragDelta = onDragDelta,
                    onDragEnd = onDragEnd
                )
            }

            is OverlayUiState.Result -> {
                FloatingResultCard(
                    result = state.analysis,
                    onClose = onCloseResult,
                    onAnalyzeAgain = onLogoClick,
                    onDragDelta = onDragDelta,
                    onDragEnd = onDragEnd
                )
            }

            is OverlayUiState.Error -> {
                FloatingErrorCard(
                    message = state.message,
                    onRetry = onRetry,
                    onClose = onCloseResult,
                    onDragDelta = onDragDelta,
                    onDragEnd = onDragEnd
                )
            }
        }
    }
}

@Composable
private fun FloatingAiOrb(
    hasProjection: Boolean,
    isDemoMode: Boolean,
    scale: Float,
    onClick: () -> Unit,
    onDragDelta: (Int, Int) -> Unit,
    onDragEnd: () -> Unit
) {
    val sizeDp = (58f * scale).dp
    val infiniteTransition = rememberInfiniteTransition(label = "OrbPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseAlpha"
    )

    val statusColor = when {
        hasProjection -> BullishEmerald
        isDemoMode -> UnclearAmber
        else -> CyanAccent
    }

    Box(
        modifier = Modifier
            .size(sizeDp)
            .minimumInteractiveComponentSize()
            .testTag("floating_ai_logo")
            .semantics { contentDescription = "Smart Chart AI floating analysis button" }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                ) { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                }
            }
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0E1B33), Color(0xFF060B16))
                ),
                radius = radius - 2.dp.toPx()
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        CyanAccent.copy(alpha = pulseAlpha),
                        BullishEmerald.copy(alpha = pulseAlpha)
                    )
                ),
                radius = radius - 2.5.dp.toPx(),
                style = Stroke(width = 2.4.dp.toPx())
            )

            // Futuristic ascending candlestick emblem inside the orb
            val cx = size.width / 2f
            val cy = size.height / 2f
            val barW = size.width * 0.08f
            val gap = size.width * 0.14f

            // Left candle
            drawLine(
                color = CyanAccent,
                start = Offset(cx - gap, cy - size.height * 0.13f),
                end = Offset(cx - gap, cy + size.height * 0.18f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawRect(
                color = CyanAccent,
                topLeft = Offset(cx - gap - barW / 2f, cy - size.height * 0.05f),
                size = androidx.compose.ui.geometry.Size(barW, size.height * 0.17f)
            )

            // Center candle
            drawLine(
                color = BullishEmerald,
                start = Offset(cx, cy - size.height * 0.21f),
                end = Offset(cx, cy + size.height * 0.12f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawRect(
                color = BullishEmerald,
                topLeft = Offset(cx - barW / 2f, cy - size.height * 0.14f),
                size = androidx.compose.ui.geometry.Size(barW, size.height * 0.19f)
            )

            // Right candle
            drawLine(
                color = Color(0xFF67E8F9),
                start = Offset(cx + gap, cy - size.height * 0.25f),
                end = Offset(cx + gap, cy + size.height * 0.06f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawRect(
                color = Color(0xFF67E8F9),
                topLeft = Offset(cx + gap - barW / 2f, cy - size.height * 0.19f),
                size = androidx.compose.ui.geometry.Size(barW, size.height * 0.18f)
            )
        }

        // Small status dot in top-right quadrant
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(statusColor)
                .border(1.5.dp, DeepObsidian, CircleShape)
        )
    }
}

@Composable
private fun FloatingAnalyzingPill(
    isCapturing: Boolean,
    onCancel: () -> Unit,
    onDragDelta: (Int, Int) -> Unit,
    onDragEnd: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ScanningSpin")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing)
        ),
        label = "SweepAngle"
    )

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = SurfaceObsidian.copy(alpha = 0.96f),
        border = BorderStroke(1.2.dp, CyanAccent.copy(alpha = 0.7f)),
        shadowElevation = 12.dp,
        modifier = Modifier
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                ) { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                }
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = CyanAccent,
                        startAngle = sweepAngle,
                        sweepAngle = 250f,
                        useCenter = false,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(13.dp)
                )
            }
            Column {
                Text(
                    text = if (isCapturing) "Capturing Chart..." else "Analyzing Chart...",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "AI Vision inspecting candles",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8)
                )
            }
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancel analysis",
                tint = Color(0xFF94A3B8),
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel)
                    .padding(4.dp)
            )
        }
    }
}

@Composable
private fun FloatingResultCard(
    result: ChartAnalysisResult,
    onClose: () -> Unit,
    onAnalyzeAgain: () -> Unit,
    onDragDelta: (Int, Int) -> Unit,
    onDragEnd: () -> Unit
) {
    var showDetails by remember { mutableStateOf(false) }

    val (trendColor, trendBg, trendIcon) = when (result.trend) {
        TrendClassification.UPWARD_TREND -> Triple(
            BullishEmerald,
            BullishEmerald.copy(alpha = 0.16f),
            Icons.AutoMirrored.Rounded.TrendingUp
        )
        TrendClassification.DOWNWARD_TREND -> Triple(
            BearishCrimson,
            BearishCrimson.copy(alpha = 0.16f),
            Icons.AutoMirrored.Rounded.TrendingDown
        )
        TrendClassification.INSUFFICIENT_DATA -> Triple(
            UnclearAmber,
            UnclearAmber.copy(alpha = 0.16f),
            Icons.AutoMirrored.Rounded.HelpOutline
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SurfaceObsidian.copy(alpha = 0.97f),
        border = BorderStroke(1.2.dp, trendColor.copy(alpha = 0.55f)),
        shadowElevation = 18.dp,
        modifier = Modifier
            .width(316.dp)
            .testTag("floating_result_card")
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Drag handle + platform metadata
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() }
                        ) { change, dragAmount ->
                            change.consume()
                            onDragDelta(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Drag floating window",
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${result.platform} • ${result.chartType}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (result.isDemoAnalysis) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(CyanAccent.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "DEMO",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Large, unmistakable Trend Classification banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(trendBg)
                    .border(1.dp, trendColor.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(trendColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = trendIcon,
                            contentDescription = result.trend.label,
                            tint = trendColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (result.statusHeadline.isNotBlank()) {
                            Text(
                                text = result.statusHeadline,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                ),
                                color = trendColor,
                                modifier = Modifier.testTag("overlay_status_headline")
                            )
                        }
                        Text(
                            text = result.trend.label,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp
                            ),
                            color = trendColor,
                            modifier = Modifier.testTag("overlay_trend_label")
                        )
                    }
                }
            }

            // Compact high-signal observation text
            Text(
                text = result.compactSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFE2E8F0),
                lineHeight = 19.sp
            )

            // Expandable technical details toggle (keeps default UI minimal)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showDetails = !showDetails }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (showDetails) "Hide Technical Breakdown" else "Show Technical Breakdown",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanAccent,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = if (showDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(
                visible = showDetails,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ElevatedSlate)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailLine("Visible Prices", result.visiblePriceLevels)
                    DetailLine("Candles", result.candlestickSummary)
                    DetailLine("Structure & Zones", result.structureAndZones)
                    DetailLine("Indicators", result.indicatorsObserved)
                    DetailLine("Volatility", result.volatilityAndMomentum)
                    DetailLine("Cautions", result.conflictsAndUncertainty)
                }
            }

            Text(
                text = "${result.engineUsed} • Educational & paper trading only",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B)
            )

            // Action bar with clearly visible CLOSE button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onAnalyzeAgain,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("overlay_reanalyze_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "SCAN AGAIN",
                        color = CyanAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("overlay_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "CLOSE",
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingErrorCard(
    message: String,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onDragDelta: (Int, Int) -> Unit,
    onDragEnd: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SurfaceObsidian.copy(alpha = 0.97f),
        border = BorderStroke(1.2.dp, BearishCrimson.copy(alpha = 0.6f)),
        shadowElevation = 16.dp,
        modifier = Modifier
            .width(300.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                ) { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                }
            }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Analysis error",
                    tint = UnclearAmber
                )
                Text(
                    text = "Screen Scan Interrupted",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFCBD5E1)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Retry", color = CyanAccent)
                }
                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("overlay_close_button")
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF94A3B8),
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFE2E8F0)
        )
    }
}
