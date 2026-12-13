package com.example.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.ai.AnalysisValidator
import com.example.ai.ChartVisionAnalyzer
import com.example.ai.LogoPositionPreset
import com.example.capture.CapturedScreenFrame
import com.example.capture.ProjectionPromptActivity
import com.example.capture.ScreenCaptureController
import com.example.data.AnalysisRepository
import com.example.data.AppDatabase
import com.example.data.SettingsRepository
import com.example.data.UserSettings
import com.example.ui.theme.SmartChartAgentTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "FloatingAssistantSvc"
private const val NOTIFICATION_CHANNEL_ID = "smart_chart_agent_fgs"
private const val NOTIFICATION_ID = 4102

class FloatingAssistantService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var analysisRepository: AnalysisRepository
    private val analyzer by lazy { ChartVisionAnalyzer() }

    private var overlayView: ComposeView? = null
    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var overlayLayoutParams: WindowManager.LayoutParams? = null

    private var screenCaptureController: ScreenCaptureController? = null
    private var analysisJob: Job? = null
    private var currentSettings = UserSettings()
    private var demoChartIndex = 0
    private var lastProcessedFrameTimestampNs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        settingsRepository = SettingsRepository(applicationContext)
        analysisRepository = AnalysisRepository(
            AppDatabase.getInstance(applicationContext).analysisHistoryDao()
        )
        createNotificationChannel()

        serviceScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                val presetChanged = settings.logoPositionPreset != currentSettings.logoPositionPreset
                currentSettings = settings
                if (presetChanged && overlayView != null &&
                    AgentRuntimeState.snapshot.value.overlayState == OverlayUiState.Collapsed
                ) {
                    applyPositionFromSettings(settings)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopEverything()
                return START_NOT_STICKY
            }

            ACTION_CLOSE_RESULT -> {
                AgentRuntimeState.setOverlayState(OverlayUiState.Collapsed)
            }

            ACTION_TRIGGER_ANALYSIS -> {
                triggerAnalysis()
            }

            ACTION_UPDATE_POSITION -> {
                serviceScope.launch {
                    val latest = settingsRepository.settingsFlow.first()
                    currentSettings = latest
                    applyPositionFromSettings(latest)
                }
            }

            ACTION_START_DEMO_ONLY -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat(useMediaProjectionType = false)
                AgentRuntimeState.setServiceRunning(running = true, demoOnly = true)
                AgentRuntimeState.setProjectionActive(false)
                ensureOverlayAttached()
            }

            ACTION_START_WITH_PROJECTION -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Int.MIN_VALUE)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != android.app.Activity.RESULT_OK || resultData == null) {
                    Log.w(TAG, "Missing MediaProjection grant data.")
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundCompat(useMediaProjectionType = true)
                initializeMediaProjection(resultCode, resultData)
                AgentRuntimeState.setServiceRunning(running = true, demoOnly = false)
                ensureOverlayAttached()

                if (intent.getBooleanExtra(EXTRA_ANALYZE_NOW, false)) {
                    serviceScope.launch {
                        delay(350)
                        triggerAnalysis()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(useMediaProjectionType: Boolean) {
        val notification = buildNotification(projectionActive = useMediaProjectionType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val fgsType = if (useMediaProjectionType) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            startForeground(NOTIFICATION_ID, notification, fgsType)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && useMediaProjectionType) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun initializeMediaProjection(resultCode: Int, data: Intent) {
        screenCaptureController?.release()
        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection = projectionManager.getMediaProjection(resultCode, data)
        if (projection == null) {
            AgentRuntimeState.setProjectionActive(false)
            return
        }
        screenCaptureController = ScreenCaptureController(
            context = applicationContext,
            mediaProjection = projection,
            onSessionStopped = {
                AgentRuntimeState.setProjectionActive(false)
                updateNotification(projectionActive = false)
            }
        )
        AgentRuntimeState.setProjectionActive(true)
        updateNotification(projectionActive = true)
    }

    private fun ensureOverlayAttached() {
        if (overlayView != null) return

        val lifecycleOwner = OverlayLifecycleOwner().also {
            it.onCreate()
            it.onStart()
        }
        overlayLifecycleOwner = lifecycleOwner

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        overlayLayoutParams = params

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                val runtime by AgentRuntimeState.snapshot.collectAsState()
                val settings by settingsRepository.settingsFlow.collectAsState(initial = currentSettings)
                SmartChartAgentTheme(darkTheme = true, dynamicColor = false) {
                    FloatingOverlayContent(
                        overlayState = runtime.overlayState,
                        hasProjection = runtime.hasActiveProjection,
                        isDemoMode = !runtime.hasActiveProjection &&
                            (settings.demoModeEnabled || runtime.isDemoFloatingMode),
                        logoScale = settings.logoSizeScale,
                        onLogoClick = { triggerAnalysis() },
                        onCloseResult = {
                            AgentRuntimeState.setOverlayState(OverlayUiState.Collapsed)
                        },
                        onRetry = { triggerAnalysis() },
                        onCancelAnalysis = {
                            analysisJob?.cancel()
                            AgentRuntimeState.setOverlayState(OverlayUiState.Collapsed)
                        },
                        onDragDelta = { dx, dy ->
                            moveOverlayBy(dx, dy)
                        },
                        onDragEnd = {
                            persistCurrentOverlayPosition()
                        }
                    )
                }
            }
        }
        overlayView = view

        serviceScope.launch {
            val latest = settingsRepository.settingsFlow.first()
            currentSettings = latest
            applyPositionFromSettings(latest)
            if (overlayView != null && overlayView?.parent == null) {
                windowManager.addView(overlayView, overlayLayoutParams)
            }
        }
    }

    private fun triggerAnalysis() {
        val runtime = AgentRuntimeState.snapshot.value
        if (runtime.overlayState is OverlayUiState.Capturing ||
            runtime.overlayState is OverlayUiState.Analyzing
        ) {
            return
        }

        val controller = screenCaptureController
        val useDemo = controller == null && (currentSettings.demoModeEnabled || runtime.isDemoFloatingMode)

        if (!useDemo) {
            if (controller == null) {
                // Re-prompt explicit MediaProjection consent if user has not granted it yet.
                startActivity(ProjectionPromptActivity.createIntent(this, analyzeAfterGrant = true))
                return
            }
            if (!controller.isSessionActive()) {
                AgentRuntimeState.setProjectionActive(false)
                AgentRuntimeState.setOverlayState(
                    OverlayUiState.Error(
                        "Screen capture session is inactive or expired. Please restart screen capture from the app."
                    )
                )
                return
            }
            // Never capture or analyze this app's own dashboard UI.
            if (runtime.isMainAppForeground) {
                AgentRuntimeState.setOverlayState(
                    OverlayUiState.Result(
                        AnalysisValidator.buildBlockedResult(
                            headline = AnalysisValidator.NO_CHART_HEADLINE,
                            message = AnalysisValidator.NO_CHART_MESSAGE,
                            engineUsed = "Screen Context Guard",
                            isDemo = false,
                            languageName = currentSettings.language.displayName,
                            frameTimestampNs = 0L
                        )
                    )
                )
                return
            }
        }

        analysisJob?.cancel()
        analysisJob = serviceScope.launch {
            var capturedBitmap: Bitmap? = null
            try {
                AgentRuntimeState.setOverlayState(OverlayUiState.Capturing)

                val capturedFrame: CapturedScreenFrame?
                if (useDemo) {
                    capturedFrame = null
                    capturedBitmap = loadNextDemoChartBitmap()
                } else {
                    // Always hide floating result window or orb (when auto-hide enabled) so overlay never contaminates screenshot.
                    val mustHideOverlay = runtime.overlayState !is OverlayUiState.Collapsed ||
                        currentSettings.autoHideLogoOnCapture
                    if (mustHideOverlay) {
                        setOverlayHiddenForCapture(true)
                        delay(220)
                    }
                    capturedFrame = try {
                        controller!!.captureSingleFrame()
                    } finally {
                        if (mustHideOverlay) {
                            setOverlayHiddenForCapture(false)
                        }
                    }
                    capturedBitmap = capturedFrame.bitmap
                }

                AgentRuntimeState.setOverlayState(OverlayUiState.Analyzing)

                val frameTs = capturedFrame?.imageTimestampNs ?: System.nanoTime()
                val result = analyzer.analyzeChartBitmap(
                    bitmap = capturedBitmap,
                    language = currentSettings.language,
                    isDemo = useDemo,
                    engineMode = currentSettings.aiEngineMode,
                    frameTimestampNs = frameTs,
                    previousFrameTimestampNs = if (useDemo) 0L else lastProcessedFrameTimestampNs,
                    isLiveCapture = !useDemo
                )

                if (!useDemo && capturedFrame != null && result.frameTimestampNs > 0L) {
                    lastProcessedFrameTimestampNs = capturedFrame.imageTimestampNs
                    AgentRuntimeState.recordCaptureTimestamp(capturedFrame.capturedEpochMs)
                }

                if (currentSettings.saveHistoryLocally && result.realChartDetected) {
                    analysisRepository.saveResult(result)
                }

                AgentRuntimeState.setOverlayState(OverlayUiState.Result(result))
            } catch (e: CancellationException) {
                setOverlayHiddenForCapture(false)
                throw e
            } catch (e: Exception) {
                setOverlayHiddenForCapture(false)
                Log.e(TAG, "Overlay chart analysis failed", e)
                AgentRuntimeState.setOverlayState(
                    OverlayUiState.Error(
                        "Screen capture failed, expired, or returned an invalid frame. Please ensure a trading chart is visible and try again."
                    )
                )
            } finally {
                // Immediately release captured screen bitmap from RAM for strict privacy.
                capturedBitmap?.let {
                    if (!it.isRecycled) it.recycle()
                }
            }
        }
    }

    private fun setOverlayHiddenForCapture(hidden: Boolean) {
        val view = overlayView ?: return
        val params = overlayLayoutParams
        params?.alpha = if (hidden) 0f else 1f
        view.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        if (view.parent != null && params != null) {
            try {
                windowManager.updateViewLayout(view, params)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to update overlay visibility alpha", e)
            }
        }
    }

    private fun loadNextDemoChartBitmap(): Bitmap {
        val demoResIds = listOf(
            R.drawable.img_demo_chart_bullish_1797160431793,
            R.drawable.img_demo_chart_bearish_1797160431205,
            R.drawable.img_demo_chart_unclear_1797160461774
        )
        val resId = demoResIds[demoChartIndex % demoResIds.size]
        demoChartIndex++
        return BitmapFactory.decodeResource(resources, resId)
    }

    private fun moveOverlayBy(dx: Int, dy: Int) {
        val params = overlayLayoutParams ?: return
        val view = overlayView ?: return
        val (screenW, screenH) = getScreenSizePx()
        params.x = (params.x + dx).coerceIn(0, (screenW - 80).coerceAtLeast(0))
        params.y = (params.y + dy).coerceIn(0, (screenH - 80).coerceAtLeast(0))
        if (view.parent != null) {
            windowManager.updateViewLayout(view, params)
        }
    }

    private fun persistCurrentOverlayPosition() {
        val params = overlayLayoutParams ?: return
        if (AgentRuntimeState.snapshot.value.overlayState == OverlayUiState.Collapsed) {
            serviceScope.launch {
                settingsRepository.setCustomLogoCoordinates(params.x, params.y)
            }
        }
    }

    private fun applyPositionFromSettings(settings: UserSettings) {
        val params = overlayLayoutParams ?: return
        val (screenW, screenH) = getScreenSizePx()
        val margin = (18 * resources.displayMetrics.density).toInt()
        val bubblePx = (64 * resources.displayMetrics.density).toInt()

        val (targetX, targetY) = when (settings.logoPositionPreset) {
            LogoPositionPreset.TOP_LEFT -> margin to (margin * 4)
            LogoPositionPreset.TOP_RIGHT -> (screenW - bubblePx - margin) to (margin * 4)
            LogoPositionPreset.MID_RIGHT -> (screenW - bubblePx - margin) to (screenH / 2 - bubblePx)
            LogoPositionPreset.BOTTOM_RIGHT -> (screenW - bubblePx - margin) to (screenH - bubblePx * 3)
            LogoPositionPreset.CUSTOM -> {
                if (settings.customLogoX >= 0 && settings.customLogoY >= 0) {
                    settings.customLogoX to settings.customLogoY
                } else {
                    (screenW - bubblePx - margin) to (screenH / 2 - bubblePx)
                }
            }
        }

        params.x = targetX.coerceIn(0, (screenW - bubblePx).coerceAtLeast(0))
        params.y = targetY.coerceIn(0, (screenH - bubblePx).coerceAtLeast(0))
        overlayView?.let {
            if (it.parent != null) {
                windowManager.updateViewLayout(it, params)
            }
        }
    }

    private fun getScreenSizePx(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Smart Chart AI Screen Session",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible indicator whenever Smart Chart AI Agent floating assistant or screen capture is active."
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(projectionActive: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingAssistantService::class.java).apply { action = ACTION_STOP_SERVICE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val contentText = if (projectionActive) {
            "Screen capture authorized & ready • Tap the floating AI logo to analyze a chart"
        } else {
            "Demo floating assistant active • No live screen capture running"
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Smart Chart AI Agent Active")
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Assistant", stopIntent)
            .build()
    }

    private fun updateNotification(projectionActive: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(projectionActive))
    }

    private fun stopEverything() {
        analysisJob?.cancel()
        screenCaptureController?.release()
        screenCaptureController = null

        overlayView?.let { view ->
            if (view.parent != null) {
                try {
                    windowManager.removeView(view)
                } catch (e: Exception) {
                    Log.w(TAG, "Error removing overlay view", e)
                }
            }
        }
        overlayView = null
        overlayLifecycleOwner?.onDestroy()
        overlayLifecycleOwner = null

        AgentRuntimeState.setProjectionActive(false)
        AgentRuntimeState.setServiceRunning(running = false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        analysisJob?.cancel()
        screenCaptureController?.release()
        overlayView?.let {
            if (it.parent != null) {
                try {
                    windowManager.removeView(it)
                } catch (_: Exception) {
                }
            }
        }
        overlayLifecycleOwner?.onDestroy()
        AgentRuntimeState.setProjectionActive(false)
        AgentRuntimeState.setServiceRunning(running = false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_WITH_PROJECTION = "com.example.action.START_WITH_PROJECTION"
        const val ACTION_START_DEMO_ONLY = "com.example.action.START_DEMO_ONLY"
        const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
        const val ACTION_TRIGGER_ANALYSIS = "com.example.action.TRIGGER_ANALYSIS"
        const val ACTION_CLOSE_RESULT = "com.example.action.CLOSE_RESULT"
        const val ACTION_UPDATE_POSITION = "com.example.action.UPDATE_POSITION"

        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val EXTRA_ANALYZE_NOW = "extra_analyze_now"

        fun createStartWithProjectionIntent(
            context: Context,
            resultCode: Int,
            resultData: Intent,
            triggerAnalysisImmediately: Boolean = false
        ): Intent = Intent(context, FloatingAssistantService::class.java).apply {
            action = ACTION_START_WITH_PROJECTION
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_RESULT_DATA, resultData)
            putExtra(EXTRA_ANALYZE_NOW, triggerAnalysisImmediately)
        }

        fun createStartDemoIntent(context: Context): Intent =
            Intent(context, FloatingAssistantService::class.java).apply {
                action = ACTION_START_DEMO_ONLY
            }

        fun createStopIntent(context: Context): Intent =
            Intent(context, FloatingAssistantService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }

        fun createUpdatePositionIntent(context: Context): Intent =
            Intent(context, FloatingAssistantService::class.java).apply {
                action = ACTION_UPDATE_POSITION
            }
    }
}
