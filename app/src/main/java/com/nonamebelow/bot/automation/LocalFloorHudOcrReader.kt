package com.nonamebelow.bot.automation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import com.googlecode.tesseract.android.TessBaseAPI
import com.nonamebelow.bot.platform.ScreenFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** Small OCR input line used by the pure Kotlin layout interpreter and its tests. */
data class HudOcrLine(
    val text: String,
    val top: Int,
    val bottom: Int,
    val confidence: Float = 1f,
) {
    init {
        require(top >= 0 && bottom >= top)
        require(confidence.isFinite() && confidence in 0f..1f)
    }
}

/** Converts OCR lines from the upper-left badge into a variable floor identity tuple. */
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
            center <= height * DESCRIPTOR_MAX_CENTER_RATIO && line.text.any { it.isLetter() }
        } ?: return null

        val totalLine = normalized.lastOrNull { line ->
            val center = (line.top + line.bottom) / 2f
            center >= height * TOTAL_MIN_CENTER_RATIO && TOTAL_TOKEN.matches(line.text.replace(" ", ""))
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

        val descriptor = descriptorLine.text.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim()
        val layer = layerLine.text.replace(Regex("[^A-Z0-9]"), "")
        val total = totalLine.text.replace(Regex("[^0-9]"), "")
        if (descriptor.isBlank() || layer.isBlank() || total.isBlank()) return null
        val effectiveConfidence = minOf(
            confidence,
            descriptorLine.confidence,
            layerLine.confidence,
            totalLine.confidence,
        )
        return FloorHudTextParser.parse(descriptor, layer, "/$total", effectiveConfidence)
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

/** Injectable boundary so JVM tests never initialize Android or native OCR classes. */
fun interface FloorHudFrameReader {
    suspend fun read(frame: ScreenFrame): FloorHudReading?
}

/**
 * Reusable on-device Tesseract OCR. The Russian model is generated as an app asset at build
 * time, copied once to app-private storage, and never downloaded by the running application.
 */
class LocalFloorHudOcrReader(
    context: Context,
    private val minimumIntervalMillis: Long = 450L,
) : FloorHudFrameReader, DungeonEntryTextFrameReader, AutoCloseable {
    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private val closed = AtomicBoolean(false)
    private val closeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tessBaseApi: TessBaseAPI? = null
    private var unavailable = false
    private var lastFloorProcessedAt = Long.MIN_VALUE
    private var cachedFloorReading: FloorHudReading? = null
    private var lastEntryProcessedAt = Long.MIN_VALUE
    private var cachedEntryEvidence: DungeonEntryOcrEvidence? = null

    init { require(minimumIntervalMillis >= 0L) }

    override suspend fun read(frame: ScreenFrame): FloorHudReading? = mutex.withLock {
        if (closed.get()) return@withLock null
        if (lastFloorProcessedAt != Long.MIN_VALUE && frame.capturedAtMillis < lastFloorProcessedAt) {
            lastFloorProcessedAt = Long.MIN_VALUE
            cachedFloorReading = null
        }
        if (lastFloorProcessedAt != Long.MIN_VALUE &&
            frame.capturedAtMillis - lastFloorProcessedAt < minimumIntervalMillis
        ) return@withLock cachedFloorReading

        lastFloorProcessedAt = frame.capturedAtMillis
        val api = obtainApi() ?: run {
            cachedFloorReading = null
            return@withLock null
        }
        val reading = try {
            withContext(Dispatchers.Default) { readFloorBadge(api, frame) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            unavailable = true
            null
        }
        cachedFloorReading = reading?.copy(sourceFrameTimestampMillis = frame.capturedAtMillis)
        cachedFloorReading
    }

    override suspend fun readEntryMenu(frame: ScreenFrame): DungeonEntryOcrEvidence? = mutex.withLock {
        if (closed.get()) return@withLock null
        if (lastEntryProcessedAt != Long.MIN_VALUE && frame.capturedAtMillis < lastEntryProcessedAt) {
            lastEntryProcessedAt = Long.MIN_VALUE
            cachedEntryEvidence = null
        }
        if (lastEntryProcessedAt != Long.MIN_VALUE &&
            frame.capturedAtMillis - lastEntryProcessedAt < minimumIntervalMillis
        ) return@withLock cachedEntryEvidence

        lastEntryProcessedAt = frame.capturedAtMillis
        val api = obtainApi() ?: run {
            cachedEntryEvidence = null
            return@withLock null
        }
        val evidence = try {
            withContext(Dispatchers.Default) {
                val descend = readSingleLine(api, frame, DESCEND_ROI)
                val back = readSingleLine(api, frame, BACK_ROI)
                DungeonEntryOcrInterpreter.interpret(
                    descend.text, descend.confidence, back.text, back.confidence,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            unavailable = true
            null
        }
        cachedEntryEvidence = evidence?.copy(sourceFrameTimestampMillis = frame.capturedAtMillis)
        cachedEntryEvidence
    }

    private suspend fun obtainApi(): TessBaseAPI? {
        if (unavailable || closed.get()) return null
        tessBaseApi?.let { return it }
        return try {
            withContext(Dispatchers.IO) {
                if (closed.get()) return@withContext null
                tessBaseApi?.let { return@withContext it }
                val dataRoot = File(appContext.filesDir, "tesseract")
                val tessdata = File(dataRoot, "tessdata")
                val model = File(tessdata, RUSSIAN_MODEL_FILE)
                if (!model.isFile || model.length() == 0L) {
                    check(tessdata.mkdirs() || tessdata.isDirectory) {
                        "Cannot create private Tesseract model directory"
                    }
                    appContext.assets.open(RUSSIAN_MODEL_ASSET).use { input ->
                        model.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                val api = TessBaseAPI()
                if (!api.init(dataRoot.absolutePath, "rus", TessBaseAPI.OEM_LSTM_ONLY)) {
                    api.recycle()
                    unavailable = true
                    return@withContext null
                }
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
                tessBaseApi = api
                api
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            unavailable = true
            null
        } catch (_: LinkageError) {
            unavailable = true
            null
        }
    }

    private fun readFloorBadge(api: TessBaseAPI, frame: ScreenFrame): FloorHudReading? {
        val bitmap = regionBitmap(frame, BADGE_ROI) ?: return null
        try {
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            api.setImage(bitmap)
            if (api.getUTF8Text().isNullOrBlank()) return null
            val iterator = api.getResultIterator() ?: return null
            try {
                val level = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
                val lines = mutableListOf<HudOcrLine>()
                iterator.begin()
                do {
                    val text = iterator.getUTF8Text(level)?.trim().orEmpty()
                    if (text.isNotBlank()) {
                        val bounds: Rect = iterator.getBoundingRect(level)
                        val confidence = (iterator.confidence(level) / 100f).coerceIn(0f, 1f)
                        lines += HudOcrLine(text, bounds.top, bounds.bottom, confidence)
                    }
                } while (iterator.next(level))
                return FloorHudOcrInterpreter.interpret(lines)
            } finally {
                iterator.delete()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun readSingleLine(api: TessBaseAPI, frame: ScreenFrame, roi: NormalizedRoi): OcrLineResult {
        val bitmap = regionBitmap(frame, roi) ?: return OcrLineResult("", 0f)
        try {
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_LINE)
            api.setImage(bitmap)
            val text = api.getUTF8Text().orEmpty()
            val confidence = (api.meanConfidence() / 100f).coerceIn(0f, 1f)
            return OcrLineResult(text, confidence)
        } finally {
            bitmap.recycle()
        }
    }

    private fun regionBitmap(frame: ScreenFrame, roi: NormalizedRoi): Bitmap? {
        val left = (frame.width * roi.left).toInt().coerceIn(0, frame.width - 1)
        val top = (frame.height * roi.top).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width * roi.right).toInt().coerceIn(left + 1, frame.width)
        val bottom = (frame.height * roi.bottom).toInt().coerceIn(top + 1, frame.height)
        val width = right - left
        val height = bottom - top
        if (width < 12 || height < 12) return null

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
        if (!closed.compareAndSet(false, true)) return
        closeScope.launch {
            mutex.withLock {
                runCatching { tessBaseApi?.recycle() }
                tessBaseApi = null
                cachedFloorReading = null
                cachedEntryEvidence = null
            }
            closeScope.cancel()
        }
    }

    private data class OcrLineResult(val text: String, val confidence: Float)
    private data class NormalizedRoi(val left: Float, val top: Float, val right: Float, val bottom: Float)

    private companion object {
        const val RUSSIAN_MODEL_ASSET = "tessdata/rus.traineddata"
        const val RUSSIAN_MODEL_FILE = "rus.traineddata"
        const val OCR_SCALE = 3
        val BADGE_ROI = NormalizedRoi(0.012f, 0.012f, 0.205f, 0.145f)
        // Same normalized button regions as DungeonEntryTemplateMatcher.
        val DESCEND_ROI = NormalizedRoi(78f / 691f, 1400f / 1536f, 616f / 691f, 1458f / 1536f)
        val BACK_ROI = NormalizedRoi(78f / 691f, 1460f / 1536f, 616f / 691f, 1515f / 1536f)
    }
}
