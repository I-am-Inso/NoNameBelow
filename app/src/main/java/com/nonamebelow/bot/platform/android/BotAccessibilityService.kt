package com.nonamebelow.bot.platform.android

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Point
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.nonamebelow.bot.platform.DisplayCoordinateMapper
import com.nonamebelow.bot.platform.ForegroundAppRuntime
import com.nonamebelow.bot.platform.FramePixelPoint
import com.nonamebelow.bot.platform.InputController
import com.nonamebelow.bot.platform.InputResult
import com.nonamebelow.bot.platform.NormalizedPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/** User-enabled adapter for one explicitly requested tap. No macros or retries. */
class BotAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        ForegroundAppRuntime.onWindowPackageChanged(event.packageName?.toString())
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (activeService === this) {
            activeService = null
            ForegroundAppRuntime.resetObservation()
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeService === this) {
            activeService = null
            ForegroundAppRuntime.resetObservation()
        }
        super.onDestroy()
    }

    private fun displaySize(): Point {
        val size = Point()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealSize(size)
        return size
    }

    internal suspend fun dispatchTapForController(point: NormalizedPoint): InputResult =
        withContext(Dispatchers.Main.immediate) {
            val size = try {
                displaySize()
            } catch (error: Exception) {
                return@withContext InputResult.Failed("Unable to read display dimensions: ${error.message}")
            }
            val pixel = try {
                DisplayCoordinateMapper.toPixels(point, size.x, size.y)
            } catch (error: IllegalArgumentException) {
                return@withContext InputResult.Failed(error.message ?: "Invalid display dimensions")
            }
            dispatchPixelTap(pixel)
        }

    internal suspend fun dispatchTapForController(point: FramePixelPoint): InputResult =
        withContext(Dispatchers.Main.immediate) {
            val size = try {
                displaySize()
            } catch (error: Exception) {
                return@withContext InputResult.Failed("Unable to read display dimensions: ${error.message}")
            }
            val pixel = try {
                DisplayCoordinateMapper.toDisplayPixels(point, size.x, size.y)
            } catch (error: IllegalArgumentException) {
                return@withContext InputResult.Failed(error.message ?: "Invalid captured-frame geometry")
            }
            dispatchPixelTap(pixel)
        }

    internal suspend fun dispatchHoldForController(
        point: FramePixelPoint,
        durationMillis: Long,
    ): InputResult = withContext(Dispatchers.Main.immediate) {
        if (durationMillis !in MIN_HOLD_DURATION_MS..MAX_HOLD_DURATION_MS) {
            return@withContext InputResult.Failed("Длительность удержания вне безопасного диапазона")
        }
        val size = try {
            displaySize()
        } catch (error: Exception) {
            return@withContext InputResult.Failed("Unable to read display dimensions: ${error.message}")
        }
        val pixel = try {
            DisplayCoordinateMapper.toDisplayPixels(point, size.x, size.y)
        } catch (error: IllegalArgumentException) {
            return@withContext InputResult.Failed(error.message ?: "Invalid captured-frame geometry")
        }
        dispatchPixelGesture(pixel, durationMillis, "direction hold")
    }

    private suspend fun dispatchPixelTap(pixel: com.nonamebelow.bot.platform.PixelPoint): InputResult {
        val duration = ViewConfiguration.getTapTimeout().toLong().coerceAtLeast(1L)
        return dispatchPixelGesture(pixel, duration, "tap")
    }

    private suspend fun dispatchPixelGesture(
        pixel: com.nonamebelow.bot.platform.PixelPoint,
        durationMillis: Long,
        label: String,
    ): InputResult {
        val path = Path().apply { moveTo(pixel.x.toFloat(), pixel.y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMillis))
            .build()

        // AccessibilityService completes the stroke with ACTION_UP even when the
        // coroutine is cancelled; the hold is capped below one second to bound input.
        val result = withTimeoutOrNull((durationMillis + GESTURE_CALLBACK_GRACE_MS).coerceAtMost(GESTURE_TIMEOUT_MS)) {
            suspendCancellableCoroutine { continuation ->
                val accepted = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) continuation.resume(InputResult.Dispatched)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) {
                                continuation.resume(InputResult.Failed("Android cancelled the $label gesture"))
                            }
                        }
                    },
                    null,
                )
                if (!accepted && continuation.isActive) {
                    continuation.resume(InputResult.Failed("Android rejected the $label gesture"))
                }
            }
        }
        return result ?: InputResult.Failed("Timed out waiting for Android $label result")
    }

    companion object {
        private const val GESTURE_TIMEOUT_MS = 2_000L
        private const val GESTURE_CALLBACK_GRACE_MS = 1_000L
        private const val MIN_HOLD_DURATION_MS = 150L
        private const val MAX_HOLD_DURATION_MS = 900L

        @Volatile
        private var activeService: BotAccessibilityService? = null

        val isEnabled: Boolean
            get() = activeService != null

        internal fun current(): BotAccessibilityService? = activeService
    }
}

class AccessibilityInputController : InputController {
    private val emergencyStopped = AtomicBoolean(false)

    override suspend fun tap(normalizedX: Float, normalizedY: Float): InputResult {
        if (emergencyStopped.get()) return InputResult.Failed("Emergency stop is active")
        val point = try {
            NormalizedPoint(normalizedX, normalizedY)
        } catch (error: IllegalArgumentException) {
            return InputResult.Failed(error.message ?: "Invalid normalized coordinates")
        }
        val service = BotAccessibilityService.current() ?: return InputResult.NotEnabled
        return service.dispatchTapForController(point)
    }

    override suspend fun tapFramePixel(point: FramePixelPoint): InputResult {
        if (emergencyStopped.get()) return InputResult.Failed("Emergency stop is active")
        val service = BotAccessibilityService.current() ?: return InputResult.NotEnabled
        return service.dispatchTapForController(point)
    }

    override suspend fun holdFramePixel(point: FramePixelPoint, durationMillis: Long): InputResult {
        if (emergencyStopped.get()) return InputResult.Failed("Emergency stop is active")
        if (durationMillis !in 150L..900L) {
            return InputResult.Failed("Длительность удержания должна быть от 150 до 900 мс")
        }
        val service = BotAccessibilityService.current() ?: return InputResult.NotEnabled
        return service.dispatchHoldForController(point, durationMillis)
    }

    override suspend fun stop() {
        emergencyStopped.set(true)
    }

    fun resetEmergencyStop() {
        emergencyStopped.set(false)
    }
}
