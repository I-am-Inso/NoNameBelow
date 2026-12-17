package com.nonamebelow.bot.platform

import android.app.Service
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
    private val runSessionLogManager by lazy { RunSessionLogManager { RunEventLogger(File(filesDir, "diagnostics/runs")) } }
    private val uploadStatusStore by lazy { GitHubUploadStatusStore(this) }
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
            recordEventAsync(event)
        },
        clockMillis = { SystemClock.elapsedRealtime() },
    )
    private var engineStarted = false
    private var lastObservedRunState: BotRunState? = null
    private var windowManager: WindowManager? = null
    private var overlay: View? = null
    private var analysisJob: Job? = null
    private var stopJob: Job? = null
    private var lastAnalysisAt = 0L
    private var frameDiagnostics = OverlayFrameDiagnostics()
    private var panelState = OverlayPanelState()
    private var screenStatusText: TextView? = null
    private var detailsText: TextView? = null
    private var toggleRunButton: OverlayIconButton? = null
    private var uploadStatusDot: View? = null
    private val pendingLogWrites = mutableListOf<Job>()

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
        GitHubDiagnosticsUploadScheduler.enqueuePending(this)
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
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = roundedBackground(Color.argb(155, 24, 27, 33), 10)
            elevation = dp(8).toFloat()
        }
        overlay = root
        renderOverlayPresentation()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(12); y = dp(110) }
        try { windowManager?.addView(root, params) } catch (_: SecurityException) { overlay = null; stopSelf() } catch (_: WindowManager.BadTokenException) { overlay = null; stopSelf() }
    }

    private fun renderOverlayPresentation() {
        val root = overlay as? LinearLayout ?: return
        root.removeAllViews()
        screenStatusText = null; detailsText = null; toggleRunButton = null; uploadStatusDot = null
        if (panelState.isCollapsed) {
            val launcher = TextView(this).apply {
                text = "●"; textSize = 24f; gravity = Gravity.CENTER
                setTextColor(Color.rgb(95, 235, 145)); contentDescription = "Открыть управление ботом"
                minWidth = dp(48); minHeight = dp(48); background = roundedBackground(Color.argb(210, 35, 42, 58), 12)
                setOnTouchListener(DragTouchListener { panelState = panelState.toggleCollapsed(); renderOverlayPresentation() })
            }
            root.addView(launcher, LinearLayout.LayoutParams(dp(48), dp(48))); return
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setOnTouchListener(DragTouchListener()) }
        screenStatusText = TextView(this).apply {
            text = OverlayScreenLabel.fromStateName(frameDiagnostics.lastScreenState); textSize = 10f; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            minWidth = dp(68); maxWidth = dp(68)
            setTextColor(Color.WHITE); setPadding(dp(4), dp(2), dp(4), dp(2)); contentDescription = "Текущий экран; показать подробности"
            setOnTouchListener(DragTouchListener {
                panelState = panelState.toggleDetails()
                renderOverlayPresentation()
            })
        }
        header.addView(screenStatusText, LinearLayout.LayoutParams(dp(68), dp(40)))
        header.addView(iconButton(OverlayIcon.COLLAPSE, "Свернуть окно") { panelState = panelState.toggleCollapsed(); renderOverlayPresentation() }, LinearLayout.LayoutParams(dp(40), dp(40)))
        root.addView(header)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        toggleRunButton = iconButton(OverlayIcon.PLAY, "Запустить или продолжить бота") {
            when (BotControlRuntime.state.value) { BotRunState.RUNNING -> BotControlRuntime.pause(); BotRunState.PAUSED, BotRunState.STOPPED -> startOrResumeFromUser() }
        }
        controls.addView(toggleRunButton, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(2) })
        controls.addView(iconButton(OverlayIcon.STOP, "Остановить текущий забег; окно останется открытым") { stopBot() }, LinearLayout.LayoutParams(dp(48), dp(48)))
        controls.addView(TextView(this).apply {
            text = "Лог"; textSize = 9f; gravity = Gravity.CENTER_VERTICAL
            setTextColor(Color.WHITE); setPadding(dp(5), 0, dp(3), 0)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)))
        val logDot = View(this).apply {
            background = uploadStatusBackground(false)
            contentDescription = "Лог ещё не отправлен на GitHub"
        }
        uploadStatusDot = logDot
        controls.addView(logDot, LinearLayout.LayoutParams(dp(10), dp(10)).apply {
            marginStart = dp(2); marginEnd = dp(6)
        })
        root.addView(controls)
        if (panelState.areDetailsExpanded) {
            detailsText = TextView(this).apply { textSize = 9f; maxLines = 8; setTextColor(Color.LTGRAY); setPadding(dp(4), dp(3), dp(4), dp(3)) }
            root.addView(detailsText)
        }
        refreshControls()
    }

    private fun uploadStatusBackground(uploaded: Boolean) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(if (uploaded) Color.rgb(50, 190, 85) else Color.rgb(220, 55, 55))
    }

    private fun roundedBackground(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radiusDp).toFloat(); setStroke(dp(1), Color.argb(65, 255, 255, 255))
    }

    private enum class OverlayIcon { PLAY, PAUSE, STOP, COLLAPSE }

    private fun iconButton(icon: OverlayIcon, description: String, action: () -> Unit) =
        OverlayIconButton(this, icon, description, action)

    /**
     * Main controls retain 48dp touch targets; visible button bodies are 26dp.
     * The expanded panel is approximately 112x92dp, with a narrow ellipsized screen label.
     */
    private inner class OverlayIconButton(
        context: Context,
        initialIcon: OverlayIcon,
        description: String,
        action: () -> Unit,
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var icon: OverlayIcon = initialIcon
            set(value) { field = value; invalidate() }

        init {
            contentDescription = description
            isClickable = true
            isFocusable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setOnClickListener { action() }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerX = width / 2f
            val centerY = height / 2f
            val buttonHalf = dp(13).toFloat()
            paint.style = Paint.Style.FILL
            paint.color = if (isEnabled) Color.argb(235, 48, 59, 82) else Color.argb(150, 70, 70, 70)
            canvas.drawRoundRect(
                centerX - buttonHalf, centerY - buttonHalf,
                centerX + buttonHalf, centerY + buttonHalf,
                dp(7).toFloat(), dp(7).toFloat(), paint,
            )
            paint.color = if (isEnabled) Color.WHITE else Color.LTGRAY
            when (icon) {
                OverlayIcon.PLAY -> {
                    val path = Path().apply {
                        moveTo(centerX - dp(4), centerY - dp(6))
                        lineTo(centerX + dp(6), centerY)
                        lineTo(centerX - dp(4), centerY + dp(6))
                        close()
                    }
                    canvas.drawPath(path, paint)
                }
                OverlayIcon.PAUSE -> {
                    val halfHeight = dp(6).toFloat()
                    canvas.drawRoundRect(centerX - dp(5), centerY - halfHeight, centerX - dp(2), centerY + halfHeight, dp(1).toFloat(), dp(1).toFloat(), paint)
                    canvas.drawRoundRect(centerX + dp(2), centerY - halfHeight, centerX + dp(5), centerY + halfHeight, dp(1).toFloat(), dp(1).toFloat(), paint)
                }
                OverlayIcon.STOP -> {
                    val half = dp(5).toFloat()
                    canvas.drawRoundRect(centerX - half, centerY - half, centerX + half, centerY + half, dp(1).toFloat(), dp(1).toFloat(), paint)
                }
                OverlayIcon.COLLAPSE -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = dp(2).toFloat()
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeJoin = Paint.Join.ROUND
                    val path = Path().apply {
                        moveTo(centerX - dp(5), centerY - dp(2))
                        lineTo(centerX, centerY + dp(3))
                        lineTo(centerX + dp(5), centerY - dp(2))
                    }
                    canvas.drawPath(path, paint)
                }
            }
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
                            val newRunLogger = runSessionLogManager.startNewRun()
                            uploadStatusStore.startRun(newRunLogger.runId)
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
        recordEventAsync(event)
    }

    private fun startOrResumeFromUser() {
        if (stopJob?.isActive == true) {
            BotControlRuntime.publishDiagnostic("Завершаю предыдущий забег и сохраняю лог; подожди немного")
            refreshControls()
            return
        }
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
        val stateLabel = when {
            state == BotRunState.RUNNING -> "Работает"
            state == BotRunState.PAUSED && !focusReady -> "Пауза · вернись в игру"
            state == BotRunState.PAUSED -> "Пауза"
            !captureReady -> "Ожидает захвата"
            !inputReady -> "Нет Accessibility"
            !hasForegroundPackage -> "Открой игру"
            else -> "Готов к запуску"
        }
        screenStatusText?.text = "${OverlayScreenLabel.fromStateName(frameDiagnostics.lastScreenState)} · $stateLabel"
        toggleRunButton?.apply {
            icon = if (state == BotRunState.RUNNING) OverlayIcon.PAUSE else OverlayIcon.PLAY
            contentDescription = if (state == BotRunState.RUNNING) "Приостановить бота" else "Запустить или продолжить бота"
            isEnabled = when (state) {
                BotRunState.RUNNING -> true
                BotRunState.PAUSED -> captureReady && inputReady && focusReady
                BotRunState.STOPPED -> captureReady && inputReady && hasForegroundPackage && stopJob?.isActive != true
            }
        }
        val logUploaded = uploadStatusStore.isCurrentRunUploaded()
        uploadStatusDot?.apply {
            background = uploadStatusBackground(logUploaded)
            contentDescription = if (logUploaded) "Лог отправлен на GitHub" else "Лог ещё не отправлен на GitHub"
        }
        detailsText?.text = frameDiagnostics.summary(SystemClock.elapsedRealtime()) + "\n" + BotControlRuntime.diagnostic.value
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

    private fun recordEventAsync(event: AutomationEvent) {
        val logger = runSessionLogManager.currentLogger() ?: return
        val job = scope.launch(Dispatchers.IO) { runCatching { logger.record(event) } }
        synchronized(pendingLogWrites) { pendingLogWrites.removeAll { it.isCompleted }; pendingLogWrites.add(job) }
    }

    private suspend fun flushPendingLogWrites() {
        synchronized(pendingLogWrites) { pendingLogWrites.toList() }.forEach { it.join() }
    }

    private fun saveStoppedRunLog(logger: RunEventLogger): File? {
        val directory = File(filesDir, "diagnostics/pending")
        if (!directory.exists() && !directory.mkdirs()) return null
        val exportFile = File(directory, logger.runId + ".jsonl")
        return try {
            logger.record(AutomationEvent("BOT_STOPPED", "Забег остановлен пользователем", SystemClock.elapsedRealtime()))
            val exported = exportFile.outputStream().buffered().use(logger::exportTo)
            if (exported && exportFile.isFile && exportFile.length() > 0L) exportFile else {
                exportFile.delete()
                null
            }
        } catch (_: Exception) {
            exportFile.delete()
            null
        }
    }

    private fun stopBot() {
        if (stopJob?.isActive == true) return
        val currentLogger = runSessionLogManager.currentLogger()
        if (currentLogger == null && !engineStarted) {
            BotControlRuntime.publishDiagnostic("Бот уже остановлен. Плавающее окно остаётся открытым.")
            refreshControls()
            return
        }
        val shouldStopEngine = engineStarted
        analysisJob?.cancel()
        engineStarted = false
        ForegroundAppRuntime.clearSession()
        BotControlRuntime.stop()
        stopJob = scope.launch {
            if (shouldStopEngine) runCatching { automationEngine.stop("Остановлен пользователем") }
            flushPendingLogWrites()
            val finishedLogger = runSessionLogManager.finishCurrentRun() ?: currentLogger
            val savedLog = withContext(Dispatchers.IO) { finishedLogger?.let { saveStoppedRunLog(it) } }
            if (savedLog != null && finishedLogger != null) {
                if (GitHubTokenStore(this@FloatingBotOverlayService).hasToken()) {
                    GitHubDiagnosticsUploadScheduler.enqueue(this@FloatingBotOverlayService, finishedLogger.runId)
                    BotControlRuntime.publishDiagnostic("Забег остановлен. Лог поставлен в очередь GitHub; окно управления остаётся открытым.")
                } else {
                    BotControlRuntime.publishDiagnostic("Забег остановлен. Лог сохранён локально; настрой GitHub для автоматической отправки.")
                }
            } else {
                BotControlRuntime.publishDiagnostic("Забег остановлен, но не удалось подготовить файл журнала.")
            }
            stopJob = null
            refreshControls()
        }
    }

    private fun removeOverlay() {
        val view = overlay ?: return
        try { windowManager?.removeView(view) } catch (_: Exception) { }
        overlay = null
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private inner class DragTouchListener(private val onClick: (() -> Unit)? = null) : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var moved = false
        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val params = overlay?.layoutParams as? WindowManager.LayoutParams ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startX = params.x; startY = params.y; touchX = event.rawX; touchY = event.rawY; moved = false; return true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX; val dy = event.rawY - touchY
                    if (kotlin.math.abs(dx) > dp(6) || kotlin.math.abs(dy) > dp(6)) moved = true
                    if (moved) { params.x = startX + dx.toInt(); params.y = startY + dy.toInt(); try { windowManager?.updateViewLayout(overlay, params) } catch (_: Exception) { } }
                    return true
                }
                MotionEvent.ACTION_UP -> { if (!moved) onClick?.invoke(); return true }
                MotionEvent.ACTION_CANCEL -> return true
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
