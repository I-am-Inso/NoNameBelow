package com.nonamebelow.bot.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import android.graphics.PixelFormat
import androidx.core.app.NotificationCompat
import com.nonamebelow.bot.platform.android.BotAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Lifecycle-safe screen capture service. It never issues game input. */
class MediaProjectionCaptureService : Service() {
    private val policy = CaptureLifecyclePolicy()
    @Volatile private var projection: MediaProjection? = null
    @Volatile private var virtualDisplay: VirtualDisplay? = null
    @Volatile private var imageReader: ImageReader? = null
    private var imageThread: HandlerThread? = null
    private var imageHandler: Handler? = null
    @Volatile private var stopRequested = false
    private var lastPublishedFrameMillis = 0L
    @Volatile private var captureWidth = 0
    @Volatile private var captureHeight = 0
    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    @Volatile private var pendingCaptureResize: Pair<Int, Int>? = null
    private val resourceLock = Any()
    private val notificationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        imageThread = HandlerThread("NoNameBelowScreenCapture").also { it.start() }
        imageHandler = Handler(imageThread!!.looper)
        registerDisplayListener()
        notificationScope.launch {
            BotControlRuntime.state.collect { refreshNotification() }
        }
        notificationScope.launch {
            ForegroundAppRuntime.isTargetForeground.collect { refreshNotification() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_BOT -> {
                if (BotControlRuntime.state.value == BotRunState.RUNNING) BotControlRuntime.pause()
                refreshNotification()
                return START_NOT_STICKY
            }
            ACTION_RESUME_BOT -> {
                val canResume = policy.state == CaptureLifecycleState.CAPTURING &&
                    BotControlRuntime.state.value == BotRunState.PAUSED &&
                    BotAccessibilityService.isEnabled &&
                    ForegroundAppRuntime.isTargetForeground.value
                if (canResume) {
                    BotControlRuntime.resume()
                } else {
                    BotControlRuntime.publishDiagnostic(
                        "Продолжение из уведомления заблокировано: проверь захват, Accessibility и фокус игры",
                    )
                }
                refreshNotification()
                return START_NOT_STICKY
            }
            ACTION_STOP_ALL -> {
                BotControlRuntime.stop()
                ForegroundAppRuntime.clearSession()
                stopCapture()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopCapture()
                return START_NOT_STICKY
            }
        }

        if (policy.state == CaptureLifecycleState.STARTING || policy.state == CaptureLifecycleState.CAPTURING) {
            return START_NOT_STICKY
        }

        // Android 14+: the mediaProjection foreground service must be foregrounded
        // before getMediaProjection() is called.
        try {
            startAsForeground()
        } catch (error: Exception) {
            failCapture("Unable to start foreground service: ${error.message}")
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val resultData = intent?.parcelableIntent(EXTRA_RESULT_DATA)
        if (resultCode == Int.MIN_VALUE || resultData == null) {
            failCapture("Missing user-approved screen-capture result")
            return START_NOT_STICKY
        }

        val startResult = policy.requestStart(permissionGranted = true)
        if (startResult is CaptureStartResult.Failed) {
            failCapture(startResult.reason)
            return START_NOT_STICKY
        }
        stopRequested = false
        pendingCaptureResize = null
        CaptureServiceRuntime.updateState(policy.state)

        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val newProjection = manager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("Android did not provide a MediaProjection session")
            projection = newProjection

            // Register before createVirtualDisplay; onStop is the authoritative cleanup signal.
            newProjection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    when {
                        policy.state == CaptureLifecycleState.FAILED -> Unit
                        stopRequested -> policy.onCaptureStopped()
                        else -> policy.onUnexpectedProjectionStop()
                    }
                    CaptureServiceRuntime.updateFailureReason(policy.failureReason)
                    CaptureServiceRuntime.updateState(policy.state)
                    releaseCaptureResources(stopProjection = false)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }

                override fun onCapturedContentResize(width: Int, height: Int) {
                    if (Build.VERSION.SDK_INT >= 34 && width > 0 && height > 0) {
                        pendingCaptureResize = width to height
                        imageHandler?.post { applyPendingCaptureResize() }
                    }
                }
            }, imageHandler)

            val metrics = currentDisplayMetrics()
            createImageReader(metrics.widthPixels, metrics.heightPixels)
            virtualDisplay = newProjection.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                metrics.widthPixels,
                metrics.heightPixels,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader!!.surface,
                null,
                imageHandler,
            ) ?: throw IllegalStateException("Android could not create a virtual display")
            imageHandler?.post { applyPendingCaptureResize() }

            policy.onCaptureStarted()
            CaptureServiceRuntime.updateState(policy.state)
        } catch (error: Exception) {
            failCapture(error.message ?: error.javaClass.simpleName)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopRequested = true
        releaseCaptureResources(stopProjection = true)
        unregisterDisplayListener()
        imageThread?.quitSafely()
        imageThread = null
        imageHandler = null
        notificationScope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Screen capture",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Visible status while the user-authorized screen capture is active" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val state = BotControlRuntime.state.value
        val focused = ForegroundAppRuntime.isTargetForeground.value
        val status = when (state) {
            BotRunState.RUNNING -> "Бот работает · экран захватывается"
            BotRunState.PAUSED -> if (focused) {
                "Бот на паузе · можно продолжить"
            } else {
                "Пауза · вернись в игру для продолжения"
            }
            BotRunState.STOPPED -> "Захват экрана активен · бот не запущен"
        }
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("No Name Below Bot")
            .setContentText(status)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .apply {
                when (state) {
                    BotRunState.RUNNING -> addAction(
                        android.R.drawable.ic_media_pause,
                        "Пауза",
                        serviceAction(ACTION_PAUSE_BOT, REQUEST_PAUSE),
                    )
                    BotRunState.PAUSED -> if (focused && BotAccessibilityService.isEnabled) {
                        addAction(
                            android.R.drawable.ic_media_play,
                            "Продолжить",
                            serviceAction(ACTION_RESUME_BOT, REQUEST_RESUME),
                        )
                    }
                    BotRunState.STOPPED -> Unit
                }
                addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Остановить всё",
                    serviceAction(ACTION_STOP_ALL, REQUEST_STOP_ALL),
                )
            }
            .build()
    }

    private fun serviceAction(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, MediaProjectionCaptureService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun refreshNotification() {
        if (policy.state != CaptureLifecycleState.CAPTURING &&
            policy.state != CaptureLifecycleState.STARTING
        ) return
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification())
    }

    private fun registerDisplayListener() {
        val manager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit

            override fun onDisplayChanged(displayId: Int) {
                if (Build.VERSION.SDK_INT >= 34 || displayId != Display.DEFAULT_DISPLAY || projection == null) return
                try {
                    val metrics = currentDisplayMetrics()
                    if (metrics.widthPixels != captureWidth || metrics.heightPixels != captureHeight) {
                        pendingCaptureResize = metrics.widthPixels to metrics.heightPixels
                        imageHandler?.post { applyPendingCaptureResize() }
                    }
                } catch (_: Exception) {
                    // A transient metrics failure must not trigger a speculative resize.
                }
            }
        }
        displayManager = manager
        displayListener = listener
        manager.registerDisplayListener(listener, imageHandler)
    }

    private fun unregisterDisplayListener() {
        val manager = displayManager
        val listener = displayListener
        if (manager != null && listener != null) {
            try { manager.unregisterDisplayListener(listener) } catch (_: Exception) { }
        }
        displayListener = null
        displayManager = null
    }

    private fun currentDisplayMetrics(): DisplayMetrics {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        require(metrics.widthPixels > 0 && metrics.heightPixels > 0 && metrics.densityDpi > 0) {
            "Invalid display metrics"
        }
        return metrics
    }

    private fun newImageReader(width: Int, height: Int): ImageReader {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ source ->
            val image = try {
                source.acquireLatestImage()
            } catch (_: IllegalStateException) {
                null
            } ?: return@setOnImageAvailableListener

            image.use { captured ->
                val now = SystemClock.elapsedRealtime()
                if (now - lastPublishedFrameMillis < MIN_FRAME_INTERVAL_MS) return@use
                lastPublishedFrameMillis = now
                // While paused, release the acquired Image without copying its full RGBA buffer.
                if (BotControlRuntime.state.value != BotRunState.RUNNING) return@use
                try {
                    CaptureServiceRuntime.publish(captured.toScreenFrame())
                } catch (error: Exception) {
                    failCapture("Unable to read captured frame: ${error.message}")
                }
            }
        }, imageHandler)
        return reader
    }

    private fun createImageReader(width: Int, height: Int) {
        val reader = newImageReader(width, height)
        synchronized(resourceLock) {
            val old = imageReader
            imageReader = reader
            captureWidth = width
            captureHeight = height
            old?.close()
        }
    }

    private fun Image.toScreenFrame(): ScreenFrame {
        val plane = planes.firstOrNull() ?: throw IllegalStateException("Captured image has no pixel plane")
        require(plane.pixelStride == ScreenFrame.BYTES_PER_PIXEL) {
            "Unexpected RGBA pixel stride: ${plane.pixelStride}"
        }
        val byteCount = width.toLong() * height.toLong() * ScreenFrame.BYTES_PER_PIXEL
        require(byteCount <= Int.MAX_VALUE) { "Captured frame is too large" }
        val packed = ByteArray(byteCount.toInt())
        val buffer = plane.buffer
        val bytesPerRow = width * ScreenFrame.BYTES_PER_PIXEL
        require(plane.rowStride >= bytesPerRow) { "Captured row stride is smaller than the visible row" }
        for (row in 0 until height) {
            buffer.position(row * plane.rowStride)
            buffer.get(packed, row * bytesPerRow, bytesPerRow)
        }
        return ScreenFrame(width, height, SystemClock.elapsedRealtime(), packed)
    }

    private fun applyPendingCaptureResize() {
        if (virtualDisplay == null) return
        val pending = pendingCaptureResize ?: return
        pendingCaptureResize = null
        resizeCapture(pending.first, pending.second)
    }

    private fun resizeCapture(width: Int, height: Int) {
        synchronized(resourceLock) {
            var replacement: ImageReader? = null
            try {
                val densityDpi = currentDisplayMetrics().densityDpi
                replacement = newImageReader(width, height)
                val previous = imageReader
                virtualDisplay?.resize(width, height, densityDpi)
                virtualDisplay?.setSurface(replacement.surface)
                imageReader = replacement
                captureWidth = width
                captureHeight = height
                previous?.close()
            } catch (error: Exception) {
                try { replacement?.close() } catch (_: Exception) { }
                failCapture("Unable to resize capture surface: ${error.message}")
            }
        }
    }

    private fun stopCapture() {
        if (policy.state == CaptureLifecycleState.STOPPED) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        stopRequested = true
        policy.requestStop()
        CaptureServiceRuntime.updateState(policy.state)
        val activeProjection = projection
        if (activeProjection != null) {
            activeProjection.stop() // Callback performs final state transition and cleanup.
        } else {
            policy.onCaptureStopped()
            CaptureServiceRuntime.updateState(policy.state)
            releaseCaptureResources(stopProjection = false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun failCapture(reason: String) {
        stopRequested = true
        policy.onFailure(reason)
        CaptureServiceRuntime.updateFailureReason(policy.failureReason)
        CaptureServiceRuntime.updateState(policy.state)
        releaseCaptureResources(stopProjection = true)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseCaptureResources(stopProjection: Boolean) {
        synchronized(resourceLock) {
            try { virtualDisplay?.release() } catch (_: Exception) { }
            virtualDisplay = null
            try { imageReader?.setOnImageAvailableListener(null, null) } catch (_: Exception) { }
            try { imageReader?.close() } catch (_: Exception) { }
            imageReader = null
            captureWidth = 0
            captureHeight = 0
            pendingCaptureResize = null
            val activeProjection = projection
            projection = null
            if (stopProjection) {
                try { activeProjection?.stop() } catch (_: Exception) { }
            }
        }
    }

    private fun Intent.parcelableIntent(key: String): Intent? = if (Build.VERSION.SDK_INT >= 33) {
        getParcelableExtra(key, Intent::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(key)
    }

    companion object {
        const val ACTION_STOP = "com.nonamebelow.bot.action.STOP_CAPTURE"
        const val ACTION_PAUSE_BOT = "com.nonamebelow.bot.action.PAUSE_BOT"
        const val ACTION_RESUME_BOT = "com.nonamebelow.bot.action.RESUME_BOT"
        const val ACTION_STOP_ALL = "com.nonamebelow.bot.action.STOP_ALL"
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        private const val NOTIFICATION_ID = 4201
        private const val NOTIFICATION_CHANNEL_ID = "screen_capture"
        private const val REQUEST_PAUSE = 4202
        private const val REQUEST_RESUME = 4203
        private const val REQUEST_STOP_ALL = 4204
        private const val VIRTUAL_DISPLAY_NAME = "NoNameBelowCapture"
        private const val MIN_FRAME_INTERVAL_MS = 100L
    }
}
