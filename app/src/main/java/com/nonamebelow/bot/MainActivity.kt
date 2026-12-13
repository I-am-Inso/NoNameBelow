package com.nonamebelow.bot

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.graphics.Point
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nonamebelow.bot.update.ApkUpdateInstaller
import com.nonamebelow.bot.update.InstallRequestResult
import com.nonamebelow.bot.update.UpdateRepository
import com.nonamebelow.bot.update.UpdateScheduler
import com.nonamebelow.bot.platform.BotControlRuntime
import com.nonamebelow.bot.platform.BotRunState
import com.nonamebelow.bot.platform.FloatingBotOverlayService
import com.nonamebelow.bot.platform.CaptureLifecycleState
import com.nonamebelow.bot.platform.CaptureServiceRuntime
import com.nonamebelow.bot.platform.MediaProjectionScreenCapture
import com.nonamebelow.bot.platform.android.AccessibilityInputController
import com.nonamebelow.bot.platform.android.BotAccessibilityService
import com.nonamebelow.bot.validation.PlatformValidationViewModel
import com.nonamebelow.bot.validation.ValidationUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Live game diagnostics over the existing user-authorized capture/input layer. */
class MainActivity : ComponentActivity() {
    private val viewModel: PlatformValidationViewModel by viewModels()
    private lateinit var screenCapture: MediaProjectionScreenCapture
    private lateinit var inputController: AccessibilityInputController

    private lateinit var captureStatus: TextView
    private lateinit var inputStatus: TextView
    private lateinit var frameStatus: TextView
    private lateinit var lastActionStatus: TextView
    private lateinit var inputResultStatus: TextView
    private lateinit var preview: ImageView
    private lateinit var testTapButton: Button
    private lateinit var delayedGameTapButton: Button
    private var delayedTapJob: Job? = null
    private lateinit var emergencyStopButton: Button
    private lateinit var touchDiagnosticsStatus: TextView
    private lateinit var diagnosticStatus: TextView
    private lateinit var updateStatus: TextView
    private lateinit var checkUpdateButton: Button
    private lateinit var installUpdateButton: Button
    private val updateRepository by lazy(LazyThreadSafetyMode.NONE) { UpdateRepository(applicationContext) }
    private lateinit var coordinateTestButton: Button
    private var emergencyButtonDownSeen = false
    private var emergencyButtonUpSeen = false
    private var emergencyButtonClickSeen = false
    private var lastPreviewUpdateMillis = 0L
    private var lastBitmap: android.graphics.Bitmap? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted && ::updateStatus.isInitialized) {
            updateStatus.text = "Обновления: уведомления отключены — новые версии будут видны при открытии приложения."
        }
    }

    private val capturePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK || result.data == null) {
            viewModel.onCaptureState(CaptureLifecycleState.STOPPED)
            lastActionStatus.text = "Разрешение на захват не предоставлено"
            return@registerForActivityResult
        }

        screenCapture.providePermissionResult(result.resultCode, result.data)
        inputController.resetEmergencyStop()
        viewModel.resumeAfterExplicitUserStart()
        lifecycleScope.launch {
            val startResult = screenCapture.start()
            when (startResult) {
                com.nonamebelow.bot.platform.CaptureStartResult.Started -> {
                    viewModel.onCaptureState(CaptureServiceRuntime.state.value)
                    BotControlRuntime.start()
                    if (Settings.canDrawOverlays(this@MainActivity)) {
                        startFloatingOverlay(FloatingBotOverlayService.ACTION_START)
                        lastActionStatus.text = "Захват и плавающее управление запущены"
                    } else {
                        lastActionStatus.text = "Захват запущен. Разреши отображение поверх окон для плавающего управления."
                    }
                }
                com.nonamebelow.bot.platform.CaptureStartResult.PermissionRequired -> {
                    lastActionStatus.text = "Требуется разрешение Android на захват экрана"
                }
                is com.nonamebelow.bot.platform.CaptureStartResult.Failed -> {
                    viewModel.onCaptureState(CaptureLifecycleState.FAILED)
                    lastActionStatus.text = "Ошибка запуска: ${startResult.reason}"
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screenCapture = MediaProjectionScreenCapture(this)
        inputController = AccessibilityInputController()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val content = createContent()
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(content)
        ViewCompat.requestApplyInsets(content)
        UpdateScheduler.schedule(this)
        if (updateRepository.isConfigured()) {
            updateStatus.text = "GitHub подключён. Фоновая проверка выполняется примерно раз в 24 часа."
            UpdateScheduler.checkNow(this)
        }
        observeRuntime()
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        if (::installUpdateButton.isInitialized) {
            val pending = updateRepository.pendingUpdateFile().isFile
            installUpdateButton.isEnabled = pending
            if (pending) updateStatus.text = "Обновление скачано и проверено. Можно установить."
        }
        viewModel.setInputReady(BotAccessibilityService.isEnabled)
        if (CaptureServiceRuntime.state.value == CaptureLifecycleState.CAPTURING &&
            Settings.canDrawOverlays(this)
        ) startFloatingOverlay(FloatingBotOverlayService.ACTION_SHOW)
    }

    override fun onDestroy() {
        lastBitmap?.recycle()
        lastBitmap = null
        super.onDestroy()
    }

    private fun createContent(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(24))
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 24f
        })
        root.addView(TextView(this).apply {
            text = "Захват экрана + анализ игрового поля"
            textSize = 15f
            setPadding(0, dp(6), 0, dp(12))
        })

        captureStatus = statusText("Захват: не запущен")
        inputStatus = statusText("Управление: служба не проверена")
        frameStatus = statusText("Кадр: нет данных")
        lastActionStatus = statusText("Ожидание действия пользователя")
        inputResultStatus = statusText("Последнее касание: ещё не выполнялось")
        touchDiagnosticsStatus = statusText("Диагностика касаний: готова")
        diagnosticStatus = statusText("Игра: ожидаю первый кадр")
        root.addView(captureStatus)
        root.addView(inputStatus)
        root.addView(frameStatus)
        root.addView(lastActionStatus)
        root.addView(inputResultStatus)
        root.addView(touchDiagnosticsStatus)
        root.addView(diagnosticStatus)

        updateStatus = statusText("Обновления: проверка GitHub ещё не настроена")
        root.addView(updateStatus)
        root.addView(Button(this).apply {
            text = "Настроить доступ к GitHub"
            setOnClickListener { showGitHubTokenDialog() }
        }, matchWidth())
        checkUpdateButton = Button(this).apply {
            text = "Проверить и скачать обновление"
            setOnClickListener { checkAndDownloadUpdate() }
        }
        root.addView(checkUpdateButton, matchWidth())
        installUpdateButton = Button(this).apply {
            text = "Установить скачанное обновление"
            isEnabled = false
            setOnClickListener { installPendingUpdate() }
        }
        root.addView(installUpdateButton, matchWidth())

        root.addView(Button(this).apply {
            text = "1. Разрешить захват экрана"
            setOnClickListener {
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                capturePermissionLauncher.launch(manager.createScreenCaptureIntent())
            }
        }, matchWidth())

        root.addView(Button(this).apply {
            text = "Разрешить / показать плавающее окно"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    startActivity(intent)
                } else if (CaptureServiceRuntime.state.value == CaptureLifecycleState.CAPTURING) {
                    startFloatingOverlay(FloatingBotOverlayService.ACTION_START)
                } else {
                    lastActionStatus.text = "Сначала запусти захват экрана — затем появится плавающее окно."
                }
            }
        }, matchWidth())

        root.addView(Button(this).apply {
            text = "2. Включить службу касаний"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }, matchWidth())

        testTapButton = Button(this).apply {
            text = "3. Выполнить одно тестовое касание"
            isEnabled = false
            setOnClickListener { showTestTapDialog() }
        }
        root.addView(testTapButton, matchWidth())

        delayedGameTapButton = Button(this).apply {
            text = "4. Отправить касание в игру (через 5 секунд)"
            isEnabled = false
            setOnClickListener { showDelayedGameTapDialog() }
        }
        root.addView(delayedGameTapButton, matchWidth())

        emergencyStopButton = Button(this).apply {
            text = "АВАРИЙНАЯ ОСТАНОВКА"
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        emergencyButtonDownSeen = true
                        touchDiagnosticsStatus.text = "Диагностика: ACTION_DOWN получен кнопкой"
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        emergencyButtonUpSeen = true
                        touchDiagnosticsStatus.text = "Диагностика: ACTION_UP получен кнопкой"
                    }
                    android.view.MotionEvent.ACTION_CANCEL ->
                        touchDiagnosticsStatus.text = "Диагностика: ACTION_CANCEL"
                }
                false
            }
            setOnClickListener {
                emergencyButtonClickSeen = true
                touchDiagnosticsStatus.text = "УСПЕХ: обработчик onClick аварийной кнопки вызван"
                emergencyStop()
            }
        }
        root.addView(emergencyStopButton, matchWidth())

        coordinateTestButton = Button(this).apply {
            text = "4. Проверить касание аварийной кнопки автоматически"
            isEnabled = false
            setOnClickListener { runEmergencyButtonCoordinateTest() }
        }
        root.addView(coordinateTestButton, matchWidth())

        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Предпросмотр захваченного экрана"
            setBackgroundColor(0xFFEAEAEA.toInt())
        }
        root.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(380),
        ).apply { topMargin = dp(12) })

        root.addView(TextView(this).apply {
            text = "Анализ выполняется отдельным сервисом и продолжает работать при сворачивании приложения. Для плавающего окна разреши отображение поверх других приложений. Навигация пока только наблюдает и строит диагностический маршрут; игровые движения отключены."
            textSize = 13f
            setPadding(0, dp(12), 0, 0)
        })

        return ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
    }

    private fun observeRuntime() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    CaptureServiceRuntime.state.collect { state ->
                        viewModel.onCaptureState(state)
                    }
                }
                launch {
                    screenCapture.frames().collect { frame ->
                        viewModel.onFrame(frame)
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastPreviewUpdateMillis >= PREVIEW_INTERVAL_MS) {
                            lastPreviewUpdateMillis = now
                            showFrame(frame.width, frame.height, frame.pixels)
                        }
                    }
                }
                launch {
                    BotControlRuntime.diagnostic.collect { diagnosticStatus.text = it }
                }
                launch {
                    BotControlRuntime.state.collect { state ->
                        if (state == BotRunState.STOPPED) diagnosticStatus.text = BotControlRuntime.diagnostic.value
                    }
                }
            }
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::renderState)
            }
        }
    }

    private fun startFloatingOverlay(action: String) {
        val intent = Intent(this, FloatingBotOverlayService::class.java).setAction(action)
        startService(intent)
    }

    private fun renderState(state: ValidationUiState) {
        captureStatus.text = "Захват: ${state.captureState.name}"
        inputStatus.text = if (state.inputReady) {
            "Управление: служба касаний включена"
        } else {
            "Управление: служба касаний не включена"
        }
        val frameAge = state.lastFrameAtMillis?.let { (SystemClock.elapsedRealtime() - it).coerceAtLeast(0L) }
        frameStatus.text = if (state.frameWidth != null && state.frameHeight != null) {
            "Кадр: ${state.frameWidth}×${state.frameHeight}, возраст ${frameAge ?: 0} мс"
        } else {
            "Кадр: нет данных"
        }
        inputResultStatus.text = "Последнее касание: ${state.lastInputMessage}"
        if (state.captureState == CaptureLifecycleState.STOPPED && lastBitmap != null) {
            preview.setImageDrawable(null)
            lastBitmap?.recycle()
            lastBitmap = null
        }
        testTapButton.isEnabled = state.captureState == CaptureLifecycleState.CAPTURING &&
            state.inputReady && !state.emergencyStopped
        coordinateTestButton.isEnabled = state.captureState == CaptureLifecycleState.CAPTURING &&
            state.inputReady && !state.emergencyStopped
        delayedGameTapButton.isEnabled = state.captureState == CaptureLifecycleState.CAPTURING &&
            state.inputReady && !state.emergencyStopped && delayedTapJob?.isActive != true
        emergencyStopButton.text = if (state.emergencyStopped) "АВАРИЙНАЯ ОСТАНОВКА АКТИВНА" else "АВАРИЙНАЯ ОСТАНОВКА"
    }

    private fun showFrame(width: Int, height: Int, rgba: ByteArray) {
        val scale = minOf(1f, PREVIEW_MAX_EDGE.toFloat() / maxOf(width, height).toFloat())
        val previewWidth = (width * scale).toInt().coerceAtLeast(1)
        val previewHeight = (height * scale).toInt().coerceAtLeast(1)
        val pixels = IntArray(previewWidth * previewHeight)
        for (y in 0 until previewHeight) {
            val sourceY = (y.toLong() * height / previewHeight).toInt()
            for (x in 0 until previewWidth) {
                val sourceX = (x.toLong() * width / previewWidth).toInt()
                val source = (sourceY * width + sourceX) * 4
                val red = rgba[source].toInt() and 0xFF
                val green = rgba[source + 1].toInt() and 0xFF
                val blue = rgba[source + 2].toInt() and 0xFF
                val alpha = rgba[source + 3].toInt() and 0xFF
                pixels[y * previewWidth + x] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
            }
        }
        val bitmap = android.graphics.Bitmap.createBitmap(
            previewWidth,
            previewHeight,
            android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.setPixels(pixels, 0, previewWidth, 0, 0, previewWidth, previewHeight)
        val old = lastBitmap
        lastBitmap = bitmap
        preview.setImageBitmap(bitmap)
        if (old != null && old !== bitmap && !old.isRecycled) old.recycle()
    }

    private fun showGitHubTokenDialog() {
        val tokenInput = EditText(this).apply {
            hint = "github_pat_…"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(TextView(this@MainActivity).apply {
                text = "Создай Fine-grained token только для I-am-Inso/NoNameBelowBot с правом Contents: Read-only. Токен останется на телефоне и будет зашифрован Android Keystore."
                textSize = 14f
            })
            addView(tokenInput)
        }
        AlertDialog.Builder(this)
            .setTitle("Доступ к приватному GitHub")
            .setView(fields)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Проверить и сохранить", null)
            .create()
            .also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val token = tokenInput.text.toString().trim()
                        if (!token.startsWith("github_pat_")) {
                            updateStatus.text = "Нужен Fine-grained token, начинающийся с github_pat_"
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        updateStatus.text = "Проверяю доступ к приватному репозиторию…"
                        lifecycleScope.launch {
                            try {
                                updateRepository.validateAndSaveToken(token)
                                UpdateScheduler.schedule(this@MainActivity)
                                UpdateScheduler.checkNow(this@MainActivity)
                                updateStatus.text = "GitHub подключён. Фоновая проверка обновлений включена."
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } catch (error: Exception) {
                                updateStatus.text = "Не удалось подключить GitHub: ${error.message ?: "проверь token и право Contents: Read-only"}"
                            }
                        }
                    }
                }
                dialog.show()
            }
    }

    private fun checkAndDownloadUpdate() {
        if (!updateRepository.isConfigured()) {
            showGitHubTokenDialog()
            return
        }
        checkUpdateButton.isEnabled = false
        updateStatus.text = "Проверяю GitHub Releases…"
        lifecycleScope.launch {
            try {
                val file = updateRepository.checkAndDownload()
                if (file == null) {
                    installUpdateButton.isEnabled = false
                    updateStatus.text = "Установлена последняя доступная версия."
                } else {
                    installUpdateButton.isEnabled = true
                    updateStatus.text = "Обновление скачано и проверено (${file.length() / 1024} КБ)."
                }
            } catch (error: Exception) {
                installUpdateButton.isEnabled = false
                updateStatus.text = "Проверка обновлений: ${error.message ?: "неизвестная ошибка"}"
            } finally {
                checkUpdateButton.isEnabled = true
            }
        }
    }

    private fun installPendingUpdate() {
        if (BotControlRuntime.state.value != BotRunState.STOPPED ||
            CaptureServiceRuntime.state.value != CaptureLifecycleState.STOPPED
        ) {
            updateStatus.text = "Установка отложена: сначала останови бота и захват экрана."
            return
        }

        val file = updateRepository.pendingUpdateFile()
        when (val result = ApkUpdateInstaller(this).install(file)) {
            InstallRequestResult.Started -> {
                updateStatus.text = "APK передан установщику Android. Если система запросит подтверждение — подтверди обновление."
            }
            InstallRequestResult.PermissionRequired -> {
                updateStatus.text = "Разреши этому приложению устанавливать APK, затем нажми «Установить» ещё раз."
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName"),
                    ),
                )
            }
            is InstallRequestResult.Failed -> updateStatus.text = "Установка не запущена: ${result.reason}"
        }
    }

    private fun showTestTapDialog() {
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val xInput = coordinateInput("")
        val yInput = coordinateInput("")
        fields.addView(TextView(this).apply { text = "X (0–1)" })
        fields.addView(xInput)
        fields.addView(TextView(this).apply { text = "Y (0–1)" })
        fields.addView(yInput)

        AlertDialog.Builder(this)
            .setTitle("Тестовое касание")
            .setMessage("Укажи безопасную точку экрана. После подтверждения будет отправлено ровно одно касание.")
            .setView(fields)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Подтвердить касание", null)
            .create()
            .also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val x = xInput.text.toString().replace(',', '.').toFloatOrNull()
                        val y = yInput.text.toString().replace(',', '.').toFloatOrNull()
                        if (x == null || y == null || !x.isFinite() || !y.isFinite() || x !in 0f..1f || y !in 0f..1f) {
                            lastActionStatus.text = "Координаты должны быть числами от 0 до 1"
                            return@setOnClickListener
                        }
                        if (CaptureServiceRuntime.state.value != CaptureLifecycleState.CAPTURING ||
                            viewModel.state.value.emergencyStopped
                        ) {
                            lastActionStatus.text = "Касание отменено: захват остановлен или включена аварийная остановка"
                            dialog.dismiss()
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        lastActionStatus.text = "Отправка одного касания: X=$x, Y=$y"
                        lifecycleScope.launch {
                            val result = inputController.tap(x, y)
                            viewModel.onInputResult(result)
                        }
                    }
                }
                dialog.show()
            }
    }


    /** Schedule one supervised tap after a short delay so the user can switch to the game. */
    private fun showDelayedGameTapDialog() {
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val xInput = coordinateInput("0.5")
        val yInput = coordinateInput("0.5")
        fields.addView(TextView(this).apply { text = "X (0–1)" })
        fields.addView(xInput)
        fields.addView(TextView(this).apply { text = "Y (0–1)" })
        fields.addView(yInput)

        AlertDialog.Builder(this)
            .setTitle("Касание в игре")
            .setMessage("После подтверждения будет отсчёт 5 секунд. Сразу переключись в No Name Below. Будет отправлено ровно одно касание.")
            .setView(fields)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Запустить отсчёт", null)
            .create()
            .also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val x = xInput.text.toString().replace(',', '.').toFloatOrNull()
                        val y = yInput.text.toString().replace(',', '.').toFloatOrNull()
                        if (x == null || y == null || !x.isFinite() || x !in 0f..1f || y == null || !y.isFinite() || y !in 0f..1f) {
                            lastActionStatus.text = "Координаты должны быть числами от 0 до 1"
                            return@setOnClickListener
                        }
                        if (CaptureServiceRuntime.state.value != CaptureLifecycleState.CAPTURING || viewModel.state.value.emergencyStopped) {
                            lastActionStatus.text = "Тест отменён: захват не активен или включена аварийная остановка"
                            dialog.dismiss()
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        delayedGameTapButton.isEnabled = false
                        lastActionStatus.text = "Переключись в игру: касание X=$x, Y=$y через 5 секунд"
                        delayedTapJob = lifecycleScope.launch {
                            for (remaining in 5 downTo 1) {
                                if (viewModel.state.value.emergencyStopped || CaptureServiceRuntime.state.value != CaptureLifecycleState.CAPTURING) {
                                    lastActionStatus.text = "Отложенное касание отменено: захват остановлен"
                                    delayedTapJob = null
                                    return@launch
                                }
                                lastActionStatus.text = "Касание в игру через $remaining… Переключись в игру"
                                delay(1_000L)
                            }
                            if (!viewModel.state.value.emergencyStopped && CaptureServiceRuntime.state.value == CaptureLifecycleState.CAPTURING) {
                                lastActionStatus.text = "Отправляю одно касание в игру: X=$x, Y=$y"
                                val result = inputController.tap(x, y)
                                viewModel.onInputResult(result)
                                lastActionStatus.text = when (result) {
                                    com.nonamebelow.bot.platform.InputResult.Dispatched -> "Android завершил отправку касания X=$x, Y=$y. Проверь реакцию игры."
                                    com.nonamebelow.bot.platform.InputResult.NotEnabled -> "Касание не отправлено: служба Accessibility отключена"
                                    is com.nonamebelow.bot.platform.InputResult.Failed -> "Ошибка касания: " + result.reason
                                }
                            } else {
                                lastActionStatus.text = "Касание отменено защитой"
                            }
                            delayedTapJob = null
                            renderState(viewModel.state.value)
                        }
                    }
                }
                dialog.show()
            }
    }

    /**
     * Uses the emergency button's measured on-screen bounds instead of guessed preview coordinates.
     * This is a single tap and can stop capture if the click handler fires.
     */
    private fun runEmergencyButtonCoordinateTest() {
        if (CaptureServiceRuntime.state.value != CaptureLifecycleState.CAPTURING ||
            viewModel.state.value.emergencyStopped
        ) {
            touchDiagnosticsStatus.text = "Тест отменён: захват не активен или уже остановлен"
            return
        }

        emergencyStopButton.post {
            val location = IntArray(2)
            emergencyStopButton.getLocationOnScreen(location)
            val buttonWidth = emergencyStopButton.width
            val buttonHeight = emergencyStopButton.height
            val display = Point()
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealSize(display)

            if (buttonWidth <= 0 || buttonHeight <= 0 || display.x <= 0 || display.y <= 0) {
                touchDiagnosticsStatus.text = "Ошибка: не удалось измерить кнопку или экран"
                return@post
            }

            val centerX = location[0] + buttonWidth / 2f
            val centerY = location[1] + buttonHeight / 2f
            val normalizedX = (centerX / (display.x - 1f)).coerceIn(0f, 1f)
            val normalizedY = (centerY / (display.y - 1f)).coerceIn(0f, 1f)

            emergencyButtonDownSeen = false
            emergencyButtonUpSeen = false
            emergencyButtonClickSeen = false
            touchDiagnosticsStatus.text =
                "Тест: кнопка ${buttonWidth}×${buttonHeight}px, экран ${display.x}×${display.y}px; " +
                    "центр (${centerX.toInt()}, ${centerY.toInt()}), норм. (${normalizedX}, ${normalizedY}). Отправляю один жест."

            lifecycleScope.launch {
                val result = inputController.tap(normalizedX, normalizedY)
                viewModel.onInputResult(result)
                if (result is com.nonamebelow.bot.platform.InputResult.Failed) {
                    touchDiagnosticsStatus.text = "Android не выполнил жест: ${result.reason}"
                } else if (result == com.nonamebelow.bot.platform.InputResult.Dispatched) {
                    touchDiagnosticsStatus.text = when {
                        emergencyButtonClickSeen ->
                            "УСПЕХ: ACTION_DOWN=${emergencyButtonDownSeen}, ACTION_UP=${emergencyButtonUpSeen}, onClick вызван. Аварийная остановка запущена."
                        emergencyButtonDownSeen || emergencyButtonUpSeen ->
                            "Частичный результат: DOWN=${emergencyButtonDownSeen}, UP=${emergencyButtonUpSeen}, onClick=false."
                        else ->
                            "Android завершил жест, но кнопка не получила DOWN/UP. Проблема до обработчика кнопки."
                    }
                }
            }
        }
    }

    private fun emergencyStop() {
        BotControlRuntime.stop()
        stopService(Intent(this, FloatingBotOverlayService::class.java))
        delayedTapJob?.cancel()
        delayedTapJob = null
        viewModel.emergencyStop()
        lifecycleScope.launch {
            inputController.stop()
            screenCapture.stop()
            val finalState = CaptureServiceRuntime.state.value
            viewModel.onCaptureState(finalState)
            lastActionStatus.text = if (finalState == CaptureLifecycleState.STOPPED) {
                "Аварийная остановка выполнена"
            } else {
                "Ввод заблокирован; состояние захвата: ${finalState.name}"
            }
        }
    }

    private fun coordinateInput(initial: String): EditText = EditText(this).apply {
        setText(initial)
        hint = "0.0–1.0, например 0.25"
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        setSingleLine(true)
    }

    private fun statusText(initial: String) = TextView(this).apply {
        text = initial
        textSize = 14f
        setPadding(0, dp(3), 0, dp(3))
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val PREVIEW_INTERVAL_MS = 250L
        private const val PREVIEW_MAX_EDGE = 1280
    }
}
