package com.nonamebelow.bot.automation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.nonamebelow.bot.platform.ScreenFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Small OCR input line used by the pure Kotlin layout interpreter and its tests. */
data class HudOcrLine(val text: String, val top: Int, val bottom: Int) {
    init { require(top >= 0 && bottom >= top) }
}

/**
 * Converts OCR lines from the upper-left badge into the variable identity tuple.
 * The layout is relative to the badge, not to a particular dungeon name or floor number.
 */
object FloorHudOcrInterpreter {
    fun interpret(lines: List<HudOcrLine>, confidence: Float = STRUCTURAL_CONFIDENCE): FloorHudReading? {
        if (lines.size < 3 || !confidence.isFinite() || confidence !in 0f..1f) return null
        val height = lines.maxOfOrNull { it.bottom }?.takeIf { it > 0 } ?: return null
        val normalized = lines.mapNotNull { line ->
            val text = line.text.trim().uppercase().replace(Regex("\\s+"), " ")
            if (text.isBlank()) null else line.copy(text = text)
        }.sortedBy { (it.top + it.bottom) / 2f }
        if (normalized.size < 3) return null

        val descriptorLine = normalized.firstOrNull { line ->
            val center = (line.top + line.bottom) / 2f
            center <= height * DESCRIPTOR_MAX_CENTER_RATIO &&
                line.text.any { it.isLetter() }
        } ?: return null

        val totalLine = normalized.lastOrNull { line ->
            val center = (line.top + line.bottom) / 2f
            center >= height * TOTAL_MIN_CENTER_RATIO &&
                TOTAL_TOKEN.matches(line.text.replace(" ", ""))
        } ?: return null

        val layerLine = normalized.asSequence()
            .filter { it !== descriptorLine && it !== totalLine }
            .filter { line ->
                val center = (line.top + line.bottom) / 2f
                center in (height * LAYER_MIN_CENTER_RATIO)..(height * LAYER_MAX_CENTER_RATIO) &&
                    NUMBER_TOKEN.matches(line.text.replace(" ", ""))
            }
            .minByOrNull { kotlin.math.abs((it.top + it.bottom) / 2f - height * LAYER_TARGET_CENTER_RATIO) }
            ?: return null

        val descriptor = descriptorLine.text
            .replace(Regex("[^\\p{L}\\p{N} _.-]"), "")
            .trim()
        val layer = layerLine.text.replace(Regex("[^A-Z0-9]"), "")
        val total = totalLine.text.replace(Regex("[^0-9]"), "")
        if (descriptor.isBlank() || layer.isBlank() || total.isBlank()) return null
        return FloorHudTextParser.parse(descriptor, layer, "/$total", confidence)
    }

    private val NUMBER_TOKEN = Regex("(?:[IVXLCDM]{1,7}|[0-9]{1,3})")
    private val TOTAL_TOKEN = Regex("/?[0-9]{1,3}")
    private const val DESCRIPTOR_MAX_CENTER_RATIO = 0.42f
    private const val LAYER_MIN_CENTER_RATIO = 0.28f
    private const val LAYER_MAX_CENTER_RATIO = 0.78f
    private const val LAYER_TARGET_CENTER_RATIO = 0.53f
    private const val TOTAL_MIN_CENTER_RATIO = 0.62f
    private const val STRUCTURAL_CONFIDENCE = 0.90f
}

/** Injectable boundary so JVM tests never initialize Android or ML Kit classes. */
fun interface FloorHudFrameReader {
    suspend fun read(frame: ScreenFrame): FloorHudReading?
}

/**
 * On-device bundled ML Kit OCR for the compact upper-left floor badge.
 * Processing is local to the phone; only the cropped badge is passed to the OCR engine.
 */
class LocalFloorHudOcrReader(
    private val minimumIntervalMillis: Long = 450L,
) : FloorHudFrameReader, AutoCloseable {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var lastProcessedAt = Long.MIN_VALUE
    private var cachedReading: FloorHudReading? = null

    init { require(minimumIntervalMillis >= 0L) }

    override suspend fun read(frame: ScreenFrame): FloorHudReading? {
        if (lastProcessedAt != Long.MIN_VALUE &&
            frame.capturedAtMillis >= lastProcessedAt &&
            frame.capturedAtMillis - lastProcessedAt < minimumIntervalMillis
        ) return cachedReading
        if (lastProcessedAt != Long.MIN_VALUE && frame.capturedAtMillis < lastProcessedAt) {
            cachedReading = null
            lastProcessedAt = Long.MIN_VALUE
        }

        val bitmap = badgeBitmap(frame) ?: return null
        lastProcessedAt = frame.capturedAtMillis
        return try {
            val task = recognizer.process(InputImage.fromBitmap(bitmap, 0))
            // A cancelled coroutine must not recycle a bitmap while ML Kit is still reading it.
            task.addOnCompleteListener {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            val text = suspendCancellableCoroutine { continuation ->
                task.addOnSuccessListener { result ->
                    if (continuation.isActive) continuation.resume(result)
                }.addOnFailureListener {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
            val lines = text?.textBlocks.orEmpty().flatMap { block ->
                block.lines.mapNotNull { line ->
                    val bounds: Rect = line.boundingBox ?: return@mapNotNull null
                    HudOcrLine(line.text, bounds.top, bounds.bottom)
                }
            }
            FloorHudOcrInterpreter.interpret(lines).also { cachedReading = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (!bitmap.isRecycled) bitmap.recycle()
            cachedReading = null
            null
        }
    }

    private fun badgeBitmap(frame: ScreenFrame): Bitmap? {
        val left = (frame.width * BADGE_LEFT).toInt().coerceIn(0, frame.width - 1)
        val top = (frame.height * BADGE_TOP).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width * BADGE_RIGHT).toInt().coerceIn(left + 1, frame.width)
        val bottom = (frame.height * BADGE_BOTTOM).toInt().coerceIn(top + 1, frame.height)
        val width = right - left
        val height = bottom - top
        if (width < 16 || height < 24) return null

        val pixels = IntArray(width * height)
        for (y in 0 until height) for (x in 0 until width) {
            val offset = ((top + y) * frame.width + left + x) * ScreenFrame.BYTES_PER_PIXEL
            val red = frame.pixels[offset].toInt() and 0xFF
            val green = frame.pixels[offset + 1].toInt() and 0xFF
            val blue = frame.pixels[offset + 2].toInt() and 0xFF
            val alpha = frame.pixels[offset + 3].toInt() and 0xFF
            pixels[y * width + x] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
        }
        val source = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        val scaled = Bitmap.createBitmap(width * OCR_SCALE, height * OCR_SCALE, Bitmap.Config.ARGB_8888)
        Canvas(scaled).drawBitmap(source, null, Rect(0, 0, scaled.width, scaled.height), null)
        source.recycle()
        return scaled
    }

    override fun close() {
        recognizer.close()
        cachedReading = null
    }

    private companion object {
        const val BADGE_LEFT = 0.012f
        const val BADGE_TOP = 0.012f
        const val BADGE_RIGHT = 0.205f
        const val BADGE_BOTTOM = 0.145f
        const val OCR_SCALE = 3
    }
}
