package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiEngineMode
import com.example.ai.AppLanguage
import com.example.ai.ChartAnalysisResult
import com.example.ai.ChartVisionAnalyzer
import com.example.ai.CloudCheckStatus
import com.example.ai.LogoPositionPreset
import com.example.data.AnalysisRepository
import com.example.data.AppDatabase
import com.example.data.SettingsRepository
import com.example.data.UserSettings
import com.example.overlay.AgentRuntimeSnapshot
import com.example.overlay.AgentRuntimeState
import com.example.overlay.FloatingAssistantService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "MainViewModel"

data class PermissionSnapshot(
    val canDrawOverlays: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isInternetConnected: Boolean = false
)

sealed interface AiConnectionStatus {
    data object Unknown : AiConnectionStatus
    data object Checking : AiConnectionStatus
    data class Connected(val modelLabel: String) : AiConnectionStatus
    data class FallbackReady(val message: String) : AiConnectionStatus
}

sealed interface DemoAnalysisUiState {
    data object Idle : DemoAnalysisUiState
    data class Loading(val label: String) : DemoAnalysisUiState
    data class Success(val result: ChartAnalysisResult, val sourceLabel: String) : DemoAnalysisUiState
    data class Error(val message: String) : DemoAnalysisUiState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application)
    private val analysisRepository = AnalysisRepository(
        AppDatabase.getInstance(application).analysisHistoryDao()
    )
    private val analyzer by lazy { ChartVisionAnalyzer() }

    val runtimeState: StateFlow<AgentRuntimeSnapshot> = AgentRuntimeState.snapshot

    val settings: StateFlow<UserSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserSettings()
        )

    val history: StateFlow<List<ChartAnalysisResult>> = analysisRepository.historyFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _permissions = MutableStateFlow(PermissionSnapshot())
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _aiConnectionStatus = MutableStateFlow<AiConnectionStatus>(AiConnectionStatus.Unknown)
    val aiConnectionStatus: StateFlow<AiConnectionStatus> = _aiConnectionStatus.asStateFlow()

    private val _demoState = MutableStateFlow<DemoAnalysisUiState>(DemoAnalysisUiState.Idle)
    val demoState: StateFlow<DemoAnalysisUiState> = _demoState.asStateFlow()

    init {
        refreshSystemStatus()
    }

    fun refreshSystemStatus() {
        val ctx = getApplication<Application>()
        val overlayGranted = Settings.canDrawOverlays(ctx)
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val netConnected = isNetworkAvailable(ctx)
        _permissions.value = PermissionSnapshot(
            canDrawOverlays = overlayGranted,
            hasNotificationPermission = notifGranted,
            isInternetConnected = netConnected
        )
    }

    fun verifyAiConnection() {
        refreshSystemStatus()
        if (settings.value.aiEngineMode == AiEngineMode.ON_DEVICE_ONLY) {
            _aiConnectionStatus.value = AiConnectionStatus.FallbackReady(
                "On-Device Free Vision active (ML Kit + Candle Scanner • Offline ready)"
            )
            return
        }
        if (!_permissions.value.isInternetConnected) {
            _aiConnectionStatus.value = AiConnectionStatus.FallbackReady(
                "Offline • On-Device Free Vision (ML Kit + Candle Scanner) is ready."
            )
            return
        }
        viewModelScope.launch {
            _aiConnectionStatus.value = AiConnectionStatus.Checking
            try {
                when (val status = analyzer.checkConnection(forceResetCache = true)) {
                    is CloudCheckStatus.CloudFreeReady -> {
                        _aiConnectionStatus.value = AiConnectionStatus.Connected(status.modelName)
                    }
                    is CloudCheckStatus.OnDeviceFallbackReady -> {
                        _aiConnectionStatus.value = AiConnectionStatus.FallbackReady(status.reason)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI connection check error", e)
                _aiConnectionStatus.value = AiConnectionStatus.FallbackReady(
                    "Cloud check skipped — On-Device Free Vision (ML Kit + Candle Scanner) is ready."
                )
            }
        }
    }

    fun analyzeDemoResource(@DrawableRes drawableRes: Int, label: String) {
        viewModelScope.launch {
            _demoState.value = DemoAnalysisUiState.Loading(label)
            var bitmap: Bitmap? = null
            try {
                val ctx = getApplication<Application>()
                bitmap = withContext(Dispatchers.IO) {
                    BitmapFactory.decodeResource(ctx.resources, drawableRes)
                }
                if (bitmap == null) {
                    _demoState.value = DemoAnalysisUiState.Error("Failed to load demo chart image.")
                    return@launch
                }
                val currentSettings = settings.value
                val result = analyzer.analyzeChartBitmap(
                    bitmap = bitmap,
                    language = currentSettings.language,
                    isDemo = true,
                    engineMode = currentSettings.aiEngineMode,
                    frameTimestampNs = System.nanoTime(),
                    previousFrameTimestampNs = 0L,
                    isLiveCapture = false
                )
                if (currentSettings.saveHistoryLocally && result.realChartDetected) {
                    analysisRepository.saveResult(result)
                }
                _aiConnectionStatus.value = if (result.engineUsed.contains("Gemini")) {
                    AiConnectionStatus.Connected(result.engineUsed)
                } else {
                    AiConnectionStatus.FallbackReady("On-Device Free Vision (ML Kit + Candle Scanner) active")
                }
                _demoState.value = DemoAnalysisUiState.Success(result, label)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Demo chart analysis failed", e)
                _demoState.value = DemoAnalysisUiState.Error(
                    "Could not process this chart image. Please try another sample."
                )
            } finally {
                bitmap?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun analyzePickedImage(uri: Uri) {
        viewModelScope.launch {
            _demoState.value = DemoAnalysisUiState.Loading("Selected Chart Screenshot")
            var bitmap: Bitmap? = null
            try {
                val ctx = getApplication<Application>()
                bitmap = withContext(Dispatchers.IO) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val source = ImageDecoder.createSource(ctx.contentResolver, uri)
                        ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(ctx.contentResolver, uri)
                    }
                }
                if (bitmap == null) {
                    _demoState.value = DemoAnalysisUiState.Error("Unable to decode selected image.")
                    return@launch
                }
                val currentSettings = settings.value
                val result = analyzer.analyzeChartBitmap(
                    bitmap = bitmap,
                    language = currentSettings.language,
                    isDemo = currentSettings.demoModeEnabled,
                    engineMode = currentSettings.aiEngineMode,
                    frameTimestampNs = System.nanoTime(),
                    previousFrameTimestampNs = 0L,
                    isLiveCapture = false
                )
                if (currentSettings.saveHistoryLocally && result.realChartDetected) {
                    analysisRepository.saveResult(result)
                }
                _aiConnectionStatus.value = if (result.engineUsed.contains("Gemini")) {
                    AiConnectionStatus.Connected(result.engineUsed)
                } else {
                    AiConnectionStatus.FallbackReady("On-Device Free Vision (ML Kit + Candle Scanner) active")
                }
                _demoState.value = DemoAnalysisUiState.Success(result, "Uploaded Screenshot")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Picked image analysis failed", e)
                _demoState.value = DemoAnalysisUiState.Error(
                    "Could not process the selected screenshot. Please select a clear chart image."
                )
            } finally {
                bitmap?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun startFloatingDemoOnly() {
        val ctx = getApplication<Application>()
        if (!Settings.canDrawOverlays(ctx)) return
        ContextCompat.startForegroundService(ctx, FloatingAssistantService.createStartDemoIntent(ctx))
    }

    fun stopAllServices() {
        val ctx = getApplication<Application>()
        ctx.startService(FloatingAssistantService.createStopIntent(ctx))
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDemoMode(enabled) }
    }

    fun setSaveHistoryLocally(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSaveHistoryLocally(enabled) }
    }

    fun setAutoHideLogoOnCapture(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoHideLogoOnCapture(enabled) }
    }

    fun setStrictPrivacyMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setStrictPrivacyMode(enabled) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepository.setLanguage(language) }
    }

    fun setAiEngineMode(mode: AiEngineMode) {
        viewModelScope.launch { settingsRepository.setAiEngineMode(mode) }
    }

    fun setLogoPositionPreset(preset: LogoPositionPreset) {
        viewModelScope.launch {
            settingsRepository.setLogoPositionPreset(preset)
            if (runtimeState.value.isServiceRunning) {
                val ctx = getApplication<Application>()
                ctx.startService(FloatingAssistantService.createUpdatePositionIntent(ctx))
            }
        }
    }

    fun setLogoSizeScale(scale: Float) {
        viewModelScope.launch { settingsRepository.setLogoSizeScale(scale) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { analysisRepository.deleteById(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { analysisRepository.clearAll() }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
