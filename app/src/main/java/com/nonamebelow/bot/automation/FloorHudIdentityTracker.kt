package com.nonamebelow.bot.automation

/** Parsed, local-only reading of the small dungeon badge in the upper-left HUD. */
data class DungeonFloorIdentity(
    val descriptor: String,
    val layer: Int,
    val totalLayers: Int,
) {
    init {
        require(descriptor.isNotBlank())
        require(layer in 1..totalLayers)
        require(totalLayers in 1..100)
    }
}

data class FloorHudReading(
    val identity: DungeonFloorIdentity,
    val confidence: Float,
    val sourceFrameTimestampMillis: Long? = null,
) {
    init {
        require(confidence.isFinite() && confidence in 0f..1f)
        require(sourceFrameTimestampMillis == null || sourceFrameTimestampMillis >= 0L)
    }
}

enum class FloorIdentityUpdate {
    UNKNOWN,
    UNCHANGED,
    INITIALIZED,
    TRANSITION_CONFIRMED,
}

/**
 * Debounces HUD floor identity. A single noisy OCR/template match can never reset
 * per-floor navigation or coverage memory; two consecutive high-confidence readings
 * of the same new identity are required.
 */
class FloorHudIdentityTracker(
    private val minimumConfidence: Float = 0.90f,
    private val requiredStableFrames: Int = 2,
) {
    private var current: DungeonFloorIdentity? = null
    private var candidate: DungeonFloorIdentity? = null
    private var candidateFrames = 0
    private var candidateSourceFrameTimestampMillis: Long? = null

    init {
        require(minimumConfidence.isFinite() && minimumConfidence in 0f..1f)
        require(requiredStableFrames >= 2)
    }

    val currentIdentity: DungeonFloorIdentity?
        get() = current

    fun observe(reading: FloorHudReading?): FloorIdentityUpdate {
        if (reading == null || reading.confidence < minimumConfidence) {
            resetCandidate()
            return FloorIdentityUpdate.UNKNOWN
        }

        val identity = reading.identity
        if (identity == current) {
            resetCandidate()
            return FloorIdentityUpdate.UNCHANGED
        }

        val sourceTimestamp = reading.sourceFrameTimestampMillis
        val previousTimestamp = candidateSourceFrameTimestampMillis
        if (sourceTimestamp != null && previousTimestamp != null) {
            if (sourceTimestamp < previousTimestamp) {
                resetCandidate()
                return FloorIdentityUpdate.UNKNOWN
            }
            if (sourceTimestamp == previousTimestamp) {
                if (identity != candidate) resetCandidate()
                // A throttled cached OCR result is not a second independent observation.
                return FloorIdentityUpdate.UNKNOWN
            }
        }

        if (identity == candidate) {
            candidateFrames++
        } else {
            candidate = identity
            candidateFrames = 1
        }
        candidateSourceFrameTimestampMillis = sourceTimestamp

        if (candidateFrames < requiredStableFrames) return FloorIdentityUpdate.UNKNOWN

        val wasInitialized = current == null
        current = identity
        resetCandidate()
        return if (wasInitialized) FloorIdentityUpdate.INITIALIZED
        else FloorIdentityUpdate.TRANSITION_CONFIRMED
    }

    private fun resetCandidate() {
        candidate = null
        candidateFrames = 0
        candidateSourceFrameTimestampMillis = null
    }

    /** Called only at a positively recognized HOME/new-run boundary. */
    fun reset() {
        current = null
        resetCandidate()
    }
}


/** Parses variable HUD text; no dungeon name, prefix, or numeral style is hard-coded. */
object FloorHudTextParser {
    private val descriptorPattern = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N} _.-]{0,31}")
    private val totalPattern = Regex("/?\\s*(\\d{1,3})")
    private val arabicPattern = Regex("\\d{1,3}")

    fun parse(
        descriptorText: String?,
        layerText: String?,
        totalText: String?,
        confidence: Float,
    ): FloorHudReading? {
        if (!confidence.isFinite() || confidence !in 0f..1f) return null

        val descriptor = descriptorText
            ?.trim()
            ?.replace(Regex("\\s+"), " ")
            ?.uppercase()
            ?.takeIf { it.isNotEmpty() && descriptorPattern.matches(it) }
            ?: return null

        val layer = parseNumber(layerText) ?: return null
        val totalMatch = totalPattern.matchEntire(totalText?.trim() ?: "") ?: return null
        val total = totalMatch.groupValues[1].toIntOrNull() ?: return null
        if (total !in 1..100 || layer !in 1..total) return null

        return FloorHudReading(
            identity = DungeonFloorIdentity(descriptor, layer, total),
            confidence = confidence,
        )
    }

    private fun parseNumber(raw: String?): Int? {
        val value = raw?.trim()?.uppercase() ?: return null
        if (arabicPattern.matches(value)) {
            return value.toIntOrNull()?.takeIf { it in 1..100 }
        }
        return parseRoman(value)
    }

    /** Strict canonical Roman numerals from I through C; rejects OCR garbage such as IIV. */
    private fun parseRoman(value: String): Int? {
        if (value.isEmpty() || value.length > 7 || !value.all { it in "IVXLCDM" }) return null
        val values = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        var result = 0
        for (index in value.indices) {
            val current = values.getValue(value[index])
            val next = value.getOrNull(index + 1)?.let { values[it] ?: 0 } ?: 0
            result += if (current < next) -current else current
        }
        if (result !in 1..100 || toRoman(result) != value) return null
        return result
    }

    private fun toRoman(number: Int): String {
        var remaining = number
        val symbols = listOf(
            100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
            10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
        )
        return buildString {
            for ((value, symbol) in symbols) {
                while (remaining >= value) {
                    append(symbol)
                    remaining -= value
                }
            }
        }
    }
}
