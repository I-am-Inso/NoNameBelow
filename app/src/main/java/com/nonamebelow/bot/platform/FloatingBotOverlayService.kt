package com.nonamebelow.bot.platform

import android.app.Service
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import java.io.File
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import com.nonamebelow.bot.automation.AutomationEvent
import com.nonamebelow.bot.automation.AutomationEventSink
import com.nonamebelow.bot.automation.DungeonScreenRecognizer
import com.nonamebelow.bot.automation.LocalFloorHudOcrReader
import com.nonamebelow.bot.automation.GameAutomationEngine
import com.nonamebelow.bot.automation.GameAutomationPolicy
import com.nonamebelow.bot.automation.BotCommand
import com.nonamebelow.bot.platform.android.AccessibilityInputController
import com.nonamebelow.bot.platform.android.BotAccessibilityService
import com.nonamebelow.bot.platform.InputController
import com.nonamebelow.bot.platform.InputResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Draggable always-on-top controls and bounded observe-decide-act game loop. */
class FloatingBotOverlayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val rawInputController = AccessibilityInputController()
    private lateinit var floorHudOcrReader: LocalFloorHudOcrReader
    private val runEventLogger by lazy { RunEventLogger(File(filesDir, "diagnostics")) }
    @Volatile private var latestEngineEvent: String? = null
    private val inputController = GuardedInputController(
        delegate = rawInputController,
        isReady = {
            BotControlRuntime.state.value == BotRunState.RUNNING &&
                ForegroundAppRuntime.isTargetForeground.value
        },
        withTapAccess = { dispatch ->
            val view = overlay
            val manager = windowManager
            val params = view?.layoutParams as? WindowManager.LayoutParams
            if (view == null || manager == null || params == null) {
                dispatch()
            } else {
                val originalFlags = params.flags
                val originalAlpha = params.alpha
                val prepared = withContext(Dispatchers.Main.immediate) {
                    try {
                        params.flags = originalFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        params.alpha = 0f
                        manager.updateViewLayout(view, params)
                        true
                    } catch (_: Exception) {
                        params.flags = originalFlags
                        params.alpha = originalAlpha
                        false
                    }
                }
                if (!prepared) {
                    InputResult.Failed("Не удалось пропустить касание через плавающее окно; действие отменено")
                } else {
                    try {
                        dispatch()
                    } finally {
                        withContext(Dispatchers.Main.immediate) {
                            params.flags = originalFlags
                            params.alpha = originalAlpha
                            runCatching { manager.updateViewLayout(view, params) }
                        }
                    }
                }
            }
        },
        unavailableReason = "Нет подтверждения, что целевое приложение находится на переднем плане",
    )
    private lateinit var automationEngine: GameAutomationEngine

    private fun createAutomationEngine() = GameAutomationEngine(
        recognizer = DungeonScreenRecognizer(
            floorHudReader = floorHudOcrReader,
            entryMenuTextReader = floorHudOcrReader,
        ),
        policy = GameAutomationPolicy(),
        input = inputController,
        events = AutomationEventSink { event ->
            latestEngineEvent = "${event.name}: ${event.detail}"
            BotControlRuntime.publishDiagnostic(latestEngineEvent ?: event.name)
            scope.launch(Dispatchers.IO) { runCatching { runEventLogger.record(event) } }
        },
        clockMillis = { SystemClock.elapsedRealtime() },
    )
    private var engineStarted = false
    private var lastObservedRunState: BotRunState? = null
    private var windowManager: WindowManager? = null
    private var overlay: View? = null
    private var statusText: TextView? = null
    private var pauseButton: Button? = null
    private var resumeButton: Button? = null
    private var analysisJob: Job? = null
    private var lastAnalysisAt = 0L
    private var frameDiagnostics = OverlayFrameDiagnostics()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        floorHudOcrReader = LocalFloorHudOcrReader(applicationContext)
        automationEngine = createAutomationEngine()
        createOverlay()
        observeState()
        observeFrames()
        scope.launch {
            while (isActive) {
                refreshControls()
                delay(250L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopBot()
            ACTION_SHOW, null -> Unit
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        analysisJob?.cancel()
        if (BotControlRuntime.state.value == BotRunState.RUNNING) BotControlRuntime.pause()
        ForegroundAppRuntime.clearSession()
        if (::floorHudOcrReader.isInitialized) floorHudOcrReader.close()
        if (engineStarted && ::automationEngine.isInitialized) scope.launch { automationEngine.stop("Служба управления закрыта") }
        scope.cancel()
        removeOverlay()
        super.onDestroy()
    }

    private fun createOverlay() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.argb(140, 24, 27, 33))
                cornerRadius = dp(11).toFloat()
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
            elevation = dp(8).toFloat()
        }
        val header = TextView(this).apply {
            text = "NO NAME BELOW  •  БОТ"
            maxLines = 1
            setTextColor(Color.WHITE)
            textSize = 9f
            minHeight = dp(24)
            setPadding(dp(3), dp(2), dp(3), dp(3))
            setOnTouchListener(DragTouchListener())
        }
        root.addView(header)
        statusText = TextView(this).apply {
            text = "ОЖИДАНИЕ…"
            setTextColor(Color.WHITE)
            textSize = 8.5f
            maxLines = 8
            minWidth = dp(210)
            maxWidth = dp(220)
            setPadding(dp(3), 0, dp(3), dp(4))
        }
        root.addView(statusText)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pauseButton = smallButton("Пауза") { BotControlRuntime.pause() }
        controls.addView(pauseButton, buttonParams())
        resumeButton = smallButton("Старт") { startOrResumeFromUser() }
        controls.addView(resumeButton, buttonParams())
        controls.addView(smallButton("Стоп") { stopBot() }, buttonParams())
        controls.addView(smallButton("Лог") { shareRunLog() }, buttonParams())
        root.addView(controls)

        overlay = root
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(110)
        }
        try {
            windowManager?.addView(root, params)
        } catch (_: SecurityException) {
            overlay = null
            stopSelf()
        } catch (_: WindowManager.BadTokenException) {
            overlay = null
            stopSelf()
        }
    }

    private fun observeState() {
        scope.launch {
            BotControlRuntime.state.collect { state ->
                refreshControls()
                when (state) {
                    BotRunState.RUNNING -> {
                        if (!engineStarted) {
                            latestEngineEvent = null
                            frameDiagnostics = OverlayFrameDiagnostics()
                            lastAnalysisAt = 0L
                            rawInputController.resetEmergencyStop()
                            automationEngine.start()
                            engineStarted = true
                        } else if (lastObservedRunState == BotRunState.PAUSED) {
                            automationEngine.resume()
                        }
                    }
                    BotRunState.STOPPED -> if (engineStarted) {
                        engineStarted = false
                        automationEngine.stop("Остановлен пользователем")
                    }
                    BotRunState.PAUSED -> Unit
                }
                lastObservedRunState = state
            }
        }
        scope.launch {
            ForegroundAppRuntime.isTargetForeground.collect { focused ->
                if (!focused && BotControlRuntime.state.value == BotRunState.RUNNING) {
                    recordFocusEvent(
                        "FOCUS_LOST",
                        "Целевое приложение больше не на переднем плане; бот приостановлен",
                    )
                    BotControlRuntime.pause()
                } else if (focused && BotControlRuntime.state.value == BotRunState.PAUSED) {
                    BotControlRuntime.publishDiagnostic(
                        "Целевое приложение снова на переднем плане. Для продолжения нажми «Продолжить»",
                    )
                }
                refreshControls()
            }
        }
        scope.launch {
            CaptureServiceRuntime.state.collect { captureState ->
                if (captureState != CaptureLifecycleState.CAPTURING &&
                    BotControlRuntime.state.value == BotRunState.RUNNING
                ) {
                    BotControlRuntime.pause()
                }
                refreshControls()
            }
        }
        scope.launch {
            BotControlRuntime.diagnostic.collect { refreshControls() }
        }
        scope.launch {
            ForegroundAppRuntime.latestExternalPackage.collect { refreshControls() }
        }
    }

    private fun recordFocusEvent(name: String, detail: String) {
        latestEngineEvent = "$name: $detail"
        BotControlRuntime.publishDiagnostic(detail)
        val event = AutomationEvent(name, detail, SystemClock.elapsedRealtime())
        scope.launch(Dispatchers.IO) { runCatching { runEventLogger.record(event) } }
    }

    private fun startOrResumeFromUser() {
        if (CaptureServiceRuntime.state.value != CaptureLifecycleState.CAPTURING) {
            BotControlRuntime.publishDiagnostic("Сначала подготовь захват экрана")
            refreshControls()
            return
        }
        if (!BotAccessibilityService.isEnabled) {
            BotControlRuntime.publishDiagnostic("Включи службу Accessibility в настройках Android")
            refreshControls()
            return
        }
        when (BotControlRuntime.state.value) {
            BotRunState.STOPPED -> {
                if (!ForegroundAppRuntime.pinCurrentAsTarget()) {
                    BotControlRuntime.publishDiagnostic(
                        "Не вижу активное внешнее приложение. Открой игру и повтори Старт",
                    )
                    refreshControls()
                    return
                }
                val target = ForegroundAppRuntime.targetPackage.value ?: "неизвестно"
                BotControlRuntime.publishDiagnostic("Целевое приложение: $target. Запуск по команде пользователя")
                BotControlRuntime.start()
            }
            BotRunState.PAUSED -> {
                if (!ForegroundAppRuntime.isTargetForeground.value) {
                    BotControlRuntime.publishDiagnostic(
                        "Продолжение заблокировано: вернись в целевое приложение",
                    )
                    refreshControls()
                    return
                }
                BotControlRuntime.resume()
            }
            BotRunState.RUNNING -> Unit
        }
    }

    private fun refreshControls() {
        val captureReady = CaptureServiceRuntime.state.value == CaptureLifecycleState.CAPTURING
        val inputReady = BotAccessibilityService.isEnabled
        val focusReady = ForegroundAppRuntime.isTargetForeground.value
        val hasForegroundPackage = ForegroundAppRuntime.latestExternalPackage.value != null
        val state = BotControlRuntime.state.value
        val label = when {
            state == BotRunState.RUNNING -> "● РАБОТАЕТ"
            state == BotRunState.PAUSED && !focusReady -> "Ⅱ ПАУЗА — вернись в игру"
            state == BotRunState.PAUSED -> "Ⅱ ПАУЗА"
            !captureReady -> "■ ОЖИДАЕТ ЗАХВАТА"
            !inputReady -> "⚠ НЕТ ACCESSIBILITY"
            !hasForegroundPackage -> "⚠ ОТКРОЙ ИГРУ ДЛЯ СТАРТА"
            else -> "○ ГОТОВ К ЗАПУСКУ"
        }
        val renderedStatus = "$label\n${frameDiagnostics.summary(SystemClock.elapsedRealtime())}\n${BotControlRuntime.diagnostic.value}"
        if (statusText?.text?.toString() != renderedStatus) statusText?.text = renderedStatus
        pauseButton?.isEnabled = captureReady && state == BotRunState.RUNNING
        resumeButton?.text = if (state == BotRunState.PAUSED) "Продолжить" else "Старт"
        val canStart = state == BotRunState.STOPPED && hasForegroundPackage
        val canResume = state == BotRunState.PAUSED && focusReady
        resumeButton?.isEnabled = captureReady && inputReady && (canStart || canResume)
    }

    private fun observeFrames() {
        scope.launch {
            CaptureServiceRuntime.frames.collect { frame ->
                frameDiagnostics = frameDiagnostics.onFrameReceived()
                if (BotControlRuntime.state.value != BotRunState.RUNNING || !engineStarted) return@collect
                if (frame.capturedAtMillis - lastAnalysisAt < ANALYSIS_INTERVAL_MS) return@collect
                // Keep exactly one analysis in flight. The capture flow drops its oldest buffered
                // frame, so skipped frames cannot accumulate into a stale decision queue.
                if (analysisJob?.isActive == true) return@collect
                lastAnalysisAt = frame.capturedAtMillis
                analysisJob = scope.launch {
                    var analysisRecorded = false
                    try {
                        val result = withContext(Dispatchers.Default) { automationEngine.process(frame) }
                        val observation = result.observation
                        frameDiagnostics = frameDiagnostics.onAnalysisCompleted(
                            frameCapturedAtMillis = frame.capturedAtMillis,
                            screenState = observation?.state?.name,
                        )
                        analysisRecorded = true

                        val stateLine = observation?.let {
                            "уверенность: ${(it.stateConfidence * 100).toInt()}%"
                        } ?: "наблюдение: нет свежего результата"
                        val proposal = observation?.navigationProposal
                        val mapLine = proposal?.let {
                            "игрок ${it.start} · шаг ${it.nextStep ?: "—"} · цель ${it.goal}"
                        } ?: "карта: игрок/маршрут пока не подтверждены"
                        val routeLine = proposal?.let {
                            "путь ${it.routeLength} · карта ${(it.mapConfidence * 100).toInt()}% · игрок ${(it.playerConfidence * 100).toInt()}%"
                        }
                        val actionLine = when (val command = result.command) {
                            is BotCommand.Tap -> "решение: ${command.target} · ${command.point}"
                            is BotCommand.Wait -> "ожидание: ${command.reason}"
                            is BotCommand.Pause -> "защита: ${command.reason}"
                        }
                        val inputLine = when {
                            result.inputResult == InputResult.Dispatched -> "ввод: касание отправлено"
                            result.inputResult != null -> "ввод: ${result.inputResult}"
                            else -> null
                        }
                        val eventLine = latestEngineEvent?.let { "событие: $it" }
                        val details = listOfNotNull(
                            stateLine,
                            mapLine,
                            routeLine,
                            actionLine,
                            inputLine,
                            eventLine,
                        ).takeLast(5).joinToString("\n")
                        BotControlRuntime.publishDiagnostic(details)
                        if (result.command is BotCommand.Pause && BotControlRuntime.state.value == BotRunState.RUNNING) {
                            BotControlRuntime.pause()
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        if (!analysisRecorded) {
                            frameDiagnostics = frameDiagnostics.onAnalysisCompleted(
                                frameCapturedAtMillis = frame.capturedAtMillis,
                                screenState = null,
                            )
                            analysisRecorded = true
                        }
                        BotControlRuntime.publishDiagnostic(
                            "экран: UNKNOWN · ошибка анализа: ${error.message ?: error.javaClass.simpleName}",
                        )
                        BotControlRuntime.pause()
                    } finally {
                        refreshControls()
                    }
                }
            }
        }
    }

    private fun shareRunLog() {
        try {
            val exportDirectory = File(cacheDir, "diagnostics")
            if (!exportDirectory.exists() && !exportDirectory.mkdirs()) {
                error("Не удалось создать каталог экспорта")
            }
            val exportFile = File(exportDirectory, "run-events-export.jsonl")
            val exported = exportFile.outputStream().buffered().use(runEventLogger::exportTo)
            if (!exported) {
                BotControlRuntime.publishDiagnostic("Журнал пока пуст — сначала запусти бота")
                refreshControls()
                return
            }
            val uri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                exportFile,
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(contentResolver, "Журнал No Name Below Bot", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(
                Intent.createChooser(sendIntent, "Отправить журнал бота")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            BotControlRuntime.publishDiagnostic("Журнал JSONL подготовлен для отправки")
        } catch (error: Exception) {
            BotControlRuntime.publishDiagnostic(
                "Не удалось экспортировать журнал: ${error.message ?: error.javaClass.simpleName}",
            )
        }
        refreshControls()
    }

    private fun stopBot() {
        analysisJob?.cancel()
        engineStarted = false
        ForegroundAppRuntime.clearSession()
        BotControlRuntime.stop()
        scope.launch {
            automationEngine.stop("Остановлен пользователем")
            BotControlRuntime.publishDiagnostic("захват и управление остановлены")
            startService(Intent(this@FloatingBotOverlayService, MediaProjectionCaptureService::class.java).setAction(MediaProjectionCaptureService.ACTION_STOP))
            stopSelf()
        }
    }

    private fun removeOverlay() {
        val view = overlay ?: return
        try { windowManager?.removeView(view) } catch (_: Exception) { }
        overlay = null
    }

    private fun smallButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 9f
            minHeight = dp(40)
            minimumHeight = dp(40)
            minWidth = 0
            setPadding(dp(3), 0, dp(3), 0)
            setOnClickListener { action() }
        }

    private fun buttonParams() = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(2) }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private inner class DragTouchListener : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val params = overlay?.layoutParams as? WindowManager.LayoutParams ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    try { windowManager?.updateViewLayout(overlay, params) } catch (_: Exception) { }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
            }
            return false
        }
    }

    companion object {
        const val ACTION_SHOW = "com.nonamebelow.bot.action.SHOW_FLOATING_CONTROLS"
        const val ACTION_STOP = "com.nonamebelow.bot.action.STOP_BOT"
        private const val ANALYSIS_INTERVAL_MS = 250L
    }
}
