package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.DemoAnalysisUiState
import com.example.ui.components.AnalysisResultCard
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.CardOutline
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.SurfaceObsidian
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class DemoSampleChart(
    val title: String,
    val subtitle: String,
    @DrawableRes val resId: Int
)

private val demoSamples = listOf(
    DemoSampleChart(
        title = "EUR/USD • 1m",
        subtitle = "Candlesticks + MA20 + RSI(14)",
        resId = R.drawable.img_demo_chart_bullish_1797160431793
    ),
    DemoSampleChart(
        title = "BTC/USD • 5m",
        subtitle = "Bollinger Bands + MACD + Support",
        resId = R.drawable.img_demo_chart_bearish_1797160431205
    ),
    DemoSampleChart(
        title = "GBP/JPY • 1m",
        subtitle = "Sideways Range + Doji Wicks",
        resId = R.drawable.img_demo_chart_unclear_1797160461774
    )
)

@Composable
fun DemoLabScreen(
    demoState: DemoAnalysisUiState,
    onAnalyzeDemoSample: (Int, String) -> Unit,
    onAnalyzePickedUri: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPreviewRes by remember { mutableStateOf<Int?>(demoSamples.first().resId) }
    var selectedPickedUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPickedUri = uri
            selectedPreviewRes = null
            onAnalyzePickedUri(uri)
        }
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
                    text = "DEMO ANALYSIS MODE",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent
                )
                Text(
                    text = "AI Vision Chart Lab",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Test Gemini multimodal chart vision on sample charts or upload a screenshot via Android Photo Picker.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            // Pick Chart Screenshot via zero-permission Android Photo Picker
            Button(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanAccent,
                    contentColor = DeepObsidian
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("pick_chart_screenshot_button")
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Analyze Screenshot from Gallery",
                    fontWeight = FontWeight.Bold
                )
            }

            // Demo Samples Grid
            Text(
                text = "Bundled Reference Charts",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                demoSamples.forEach { sample ->
                    val isSelected = selectedPreviewRes == sample.resId
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceObsidian,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) CyanAccent else CardOutline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedPreviewRes = sample.resId
                                selectedPickedUri = null
                                onAnalyzeDemoSample(sample.resId, sample.title)
                            }
                            .testTag("demo_sample_${sample.title}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = sample.resId),
                                contentDescription = sample.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 88.dp, height = 54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sample.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = sample.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Run AI analysis",
                                tint = CyanAccent
                            )
                        }
                    }
                }
            }

            // Active Image Preview
            if (selectedPickedUri != null || selectedPreviewRes != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceObsidian,
                    border = BorderStroke(1.dp, CardOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (selectedPickedUri != null) {
                        AsyncImage(
                            model = selectedPickedUri,
                            contentDescription = "Selected chart screenshot",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        )
                    } else if (selectedPreviewRes != null) {
                        Image(
                            painter = painterResource(id = selectedPreviewRes!!),
                            contentDescription = "Preview chart",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        )
                    }
                }
            }

            // Output Section
            when (demoState) {
                DemoAnalysisUiState.Idle -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceObsidian,
                        border = BorderStroke(1.dp, CardOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Tap any chart above to run a live multimodal technical analysis.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                is DemoAnalysisUiState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SurfaceObsidian,
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = CyanAccent,
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 2.5.dp
                            )
                            Column {
                                Text(
                                    text = "Analyzing ${demoState.label}...",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Reading candles, wicks, S/R levels, and visible indicators",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                is DemoAnalysisUiState.Success -> {
                    AnalysisResultCard(
                        result = demoState.result,
                        initiallyExpanded = true,
                        modifier = Modifier.testTag("demo_analysis_result_card")
                    )
                }

                is DemoAnalysisUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = BearishCrimson.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, BearishCrimson.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = demoState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = BearishCrimson,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}
