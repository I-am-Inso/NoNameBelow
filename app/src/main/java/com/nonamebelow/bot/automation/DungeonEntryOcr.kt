package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame

/** OCR evidence is deliberately limited to the two expected button labels. */
data class DungeonEntryOcrEvidence(
    val descendLabelConfidence: Float,
    val backLabelConfidence: Float,
    val sourceFrameTimestampMillis: Long? = null,
) {
    init {
        require(descendLabelConfidence.isFinite() && descendLabelConfidence in 0f..1f)
        require(backLabelConfidence.isFinite() && backLabelConfidence in 0f..1f)
        require(sourceFrameTimestampMillis == null || sourceFrameTimestampMillis >= 0L)
    }

    val confirmsOpenMenu: Boolean
        get() = descendLabelConfidence >= MIN_LABEL_CONFIDENCE &&
            backLabelConfidence >= MIN_LABEL_CONFIDENCE

    private companion object {
        const val MIN_LABEL_CONFIDENCE = 0.75f
    }
}

/** Invoked only after structural analysis marks a dungeon-entry menu ambiguous. */
fun interface DungeonEntryTextFrameReader {
    suspend fun readEntryMenu(frame: ScreenFrame): DungeonEntryOcrEvidence?
}

object DungeonEntryOcrInterpreter {
    private const val MIN_LABEL_CONFIDENCE = 0.75f
    private const val DESCEND_LABEL = "СПУСТИТЬСЯ"
    private const val BACK_LABEL = "НАЗАД"

    fun interpret(
        descendText: String?,
        descendConfidence: Float,
        backText: String?,
        backConfidence: Float,
    ): DungeonEntryOcrEvidence? {
        if (!validConfidence(descendConfidence) || !validConfidence(backConfidence)) return null
        if (descendConfidence < MIN_LABEL_CONFIDENCE || backConfidence < MIN_LABEL_CONFIDENCE) return null
        if (!matchesLabel(descendText, DESCEND_LABEL) || !matchesLabel(backText, BACK_LABEL)) return null
        return DungeonEntryOcrEvidence(descendConfidence, backConfidence)
    }

    private fun validConfidence(value: Float) = value.isFinite() && value in 0f..1f

    private fun matchesLabel(text: String?, expected: String): Boolean {
        val normalized = text.orEmpty().uppercase().filter { it.isLetterOrDigit() }
        if (normalized.isEmpty()) return false
        if (normalized.contains(expected)) return true
        val maximumDistance = if (expected.length >= 8) 2 else 1
        if (normalized.length !in (expected.length - maximumDistance)..(expected.length + maximumDistance)) {
            return false
        }
        return editDistance(normalized, expected) <= maximumDistance
    }

    private fun editDistance(left: String, right: String): Int {
        var previous = IntArray(right.length + 1) { it }
        for (leftIndex in left.indices) {
            val current = IntArray(right.length + 1)
            current[0] = leftIndex + 1
            for (rightIndex in right.indices) {
                val substitution = if (left[leftIndex] == right[rightIndex]) 0 else 1
                current[rightIndex + 1] = minOf(
                    current[rightIndex] + 1,
                    previous[rightIndex + 1] + 1,
                    previous[rightIndex] + substitution,
                )
            }
            previous = current
        }
        return previous[right.length]
    }
}
