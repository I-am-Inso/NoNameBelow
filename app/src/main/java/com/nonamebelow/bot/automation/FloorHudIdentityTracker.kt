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
) {
    init { require(confidence.isFinite() && confidence in 0f..1f) }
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

    init {
        require(minimumConfidence.isFinite() && minimumConfidence in 0f..1f)
        require(requiredStableFrames >= 2)
    }

    val currentIdentity: DungeonFloorIdentity?
        get() = current

    fun observe(reading: FloorHudReading?): FloorIdentityUpdate {
        if (reading == null || reading.confidence < minimumConfidence) {
            candidate = null
            candidateFrames = 0
            return FloorIdentityUpdate.UNKNOWN
        }

        val identity = reading.identity
        if (identity == current) {
            candidate = null
            candidateFrames = 0
            return FloorIdentityUpdate.UNCHANGED
        }

        if (identity == candidate) {
            candidateFrames++
        } else {
            candidate = identity
            candidateFrames = 1
        }

        if (candidateFrames < requiredStableFrames) return FloorIdentityUpdate.UNKNOWN

        val wasInitialized = current == null
        current = identity
        candidate = null
        candidateFrames = 0
        return if (wasInitialized) FloorIdentityUpdate.INITIALIZED
        else FloorIdentityUpdate.TRANSITION_CONFIRMED
    }

    /** Called only at a positively recognized HOME/new-run boundary. */
    fun reset() {
        current = null
        candidate = null
        candidateFrames = 0
    }
}


/** Validates OCR text before it is allowed to influence floor-session state. */
object FloorHudTextParser {
    private val romanLayers = mapOf(
        "I" to 1, "II" to 2, "III" to 3, "IV" to 4, "V" to 5,
        "VI" to 6, "VII" to 7, "VIII" to 8, "IX" to 9, "X" to 10,
    )

    fun parse(
        descriptorText: String?,
        layerText: String?,
        totalText: String?,
        confidence: Float,
    ): FloorHudReading? {
        if (!confidence.isFinite() || confidence !in 0f..1f) return null
        val descriptor = descriptorText?.trim()?.uppercase() ?: return null
        if (!Regex("T[0-9]+").matches(descriptor)) return null
        val layer = romanLayers[layerText?.trim()?.uppercase()] ?: return null
        val total = totalText?.trim()?.removePrefix("/")?.toIntOrNull() ?: return null
        if (total !in 1..10 || layer !in 1..total) return null
        return FloorHudReading(
            identity = DungeonFloorIdentity(descriptor, layer, total),
            confidence = confidence,
        )
    }
}
