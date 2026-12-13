package com.example.capture

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "ScreenCaptureCtrl"
private const val CAPTURE_TIMEOUT_MS = 3_000L

data class CapturedScreenFrame(
    val bitmap: Bitmap,
    val imageTimestampNs: Long,
    val capturedEpochMs: Long,
    val frameSignature: Long
)

class ScreenCaptureController(
    private val context: Context,
    private val mediaProjection: MediaProjection,
    private val onSessionStopped: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var virtualDisplay: VirtualDisplay? = null
    private var captureWidth: Int = 720
    private var captureHeight: Int = 1280
    private var captureDensity: Int = DisplayMetrics.DENSITY_HIGH

    @Volatile
    private var isReleased = false

    @Volatile
    private var lastFrameTimestampNs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by user or system.")
            release()
            onSessionStopped()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (isReleased || width <= 0 || height <= 0) return
            updateDimensions(width, height)
            virtualDisplay?.resize(captureWidth, captureHeight, captureDensity)
        }
    }

    init {
        initDisplayMetrics()
        mediaProjection.registerCallback(projectionCallback, mainHandler)
        virtualDisplay = mediaProjection.createVirtualDisplay(
            "SmartChartCaptureDisplay",
            captureWidth,
            captureHeight,
            captureDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            null,
            null,
            mainHandler
        )
    }

    fun isSessionActive(): Boolean = !isReleased && virtualDisplay != null

    private fun initDisplayMetrics() {
        val windowManager = context.getSystemService(WindowManager::class.java)
        captureDensity = context.resources.displayMetrics.densityDpi

        val (rawWidth, rawHeight) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val metrics = DisplayMetrics().also {
                windowManager.defaultDisplay.getRealMetrics(it)
            }
            metrics.widthPixels to metrics.heightPixels
        }
        updateDimensions(rawWidth, rawHeight)
    }

    private fun updateDimensions(rawWidth: Int, rawHeight: Int) {
        val maxSide = 1280
        val scale = minOf(1f, maxSide.toFloat() / maxOf(rawWidth, rawHeight).coerceAtLeast(1))
        captureWidth = (rawWidth * scale).toInt().coerceAtLeast(320)
        captureHeight = (rawHeight * scale).toInt().coerceAtLeast(320)
    }

    @SuppressLint("WrongConstant")
    suspend fun captureSingleFrame(): CapturedScreenFrame {
        if (!isSessionActive()) {
            throw IllegalStateException("Screen capture session is inactive or expired.")
        }

        initDisplayMetrics()
        virtualDisplay?.resize(captureWidth, captureHeight, captureDensity)

        return withContext(Dispatchers.Main.immediate) {
            withTimeout(CAPTURE_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val reader = ImageReader.newInstance(
                        captureWidth,
                        captureHeight,
                        PixelFormat.RGBA_8888,
                        3
                    )
                    val completed = AtomicBoolean(false)
                    val previousTimestampNs = lastFrameTimestampNs
                    val startNs = System.nanoTime()

                    fun finishWithCleanup(action: () -> Unit) {
                        if (completed.compareAndSet(false, true)) {
                            try {
                                virtualDisplay?.setSurface(null)
                            } catch (e: Exception) {
                                Log.w(TAG, "Error detaching virtual display surface", e)
                            }
                            try {
                                reader.setOnImageAvailableListener(null, null)
                                reader.close()
                            } catch (e: Exception) {
                                Log.w(TAG, "Error closing ImageReader", e)
                            }
                            action()
                        }
                    }

                    continuation.invokeOnCancellation {
                        finishWithCleanup { }
                    }

                    reader.setOnImageAvailableListener({ imgReader ->
                        try {
                            val image = imgReader.acquireLatestImage() ?: return@setOnImageAvailableListener
                            val imageTs = image.timestamp
                            // Reject stale cached frames from before this capture request if possible.
                            if (previousTimestampNs > 0L && imageTs <= previousTimestampNs &&
                                (System.nanoTime() - startNs) < 600_000_000L
                            ) {
                                image.close()
                                return@setOnImageAvailableListener
                            }

                            val bitmap = try {
                                copyImageToBitmap(image)
                            } finally {
                                image.close()
                            }

                            lastFrameTimestampNs = imageTs
                            val signature = computeFrameSignature(bitmap)
                            val frame = CapturedScreenFrame(
                                bitmap = bitmap,
                                imageTimestampNs = imageTs,
                                capturedEpochMs = System.currentTimeMillis(),
                                frameSignature = signature
                            )

                            finishWithCleanup {
                                resumeIfActive(continuation, frame)
                            }
                        } catch (e: Exception) {
                            finishWithCleanup {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(e)
                                }
                            }
                        }
                    }, mainHandler)

                    try {
                        virtualDisplay?.setSurface(reader.surface)
                    } catch (e: Exception) {
                        finishWithCleanup {
                            if (continuation.isActive) {
                                continuation.resumeWithException(e)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun copyImageToBitmap(image: Image): Bitmap {
        val planes = image.planes
        val buffer = planes[0].buffer
        val pixelStride = planes[0].pixelStride
        val rowStride = planes[0].rowStride
        val rowPadding = rowStride - pixelStride * image.width

        val paddedBitmap = Bitmap.createBitmap(
            image.width + rowPadding / pixelStride,
            image.height,
            Bitmap.Config.ARGB_8888
        )
        paddedBitmap.copyPixelsFromBuffer(buffer)
        return if (rowPadding == 0) {
            paddedBitmap
        } else {
            Bitmap.createBitmap(paddedBitmap, 0, 0, image.width, image.height).also {
                paddedBitmap.recycle()
            }
        }
    }

    private fun computeFrameSignature(bitmap: Bitmap): Long {
        var hash = 1125899906842597L
        val stepX = (bitmap.width / 8).coerceAtLeast(1)
        val stepY = (bitmap.height / 8).coerceAtLeast(1)
        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                hash = 31L * hash + bitmap.getPixel(x, y).toLong()
                x += stepX
            }
            y += stepY
        }
        return hash
    }

    private fun resumeIfActive(
        continuation: CancellableContinuation<CapturedScreenFrame>,
        frame: CapturedScreenFrame
    ) {
        if (continuation.isActive) {
            continuation.resume(frame)
        } else if (!frame.bitmap.isRecycled) {
            frame.bitmap.recycle()
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        try {
            virtualDisplay?.setSurface(null)
            virtualDisplay?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing VirtualDisplay", e)
        } finally {
            virtualDisplay = null
        }
        try {
            mediaProjection.unregisterCallback(projectionCallback)
            mediaProjection.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping MediaProjection", e)
        }
    }
}
