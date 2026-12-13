package com.nonamebelow.bot.automation

import kotlin.math.hypot

/**
 * Requires two spatially consistent detections before exposing a stable player position.
 * A missing or implausibly displaced candidate resets the confirmation window.
 */
class PlayerTracker(
    private val minimumConfidence: Float = 0.55f,
    private val maximumNormalizedDistance: Float = 0.075f,
    private val requiredConsistentFrames: Int = 2,
) {
    private var previous: PlayerCandidate? = null
    private var consistentFrames: Int = 0

    init {
        require(minimumConfidence in 0f..1f)
        require(maximumNormalizedDistance > 0f)
        require(requiredConsistentFrames >= 2)
    }

    fun update(candidate: PlayerCandidate?): PlayerCandidate? {
        if (candidate == null || candidate.confidence < minimumConfidence) {
            reset()
            return null
        }

        val prior = previous
        if (prior == null || distance(prior, candidate) > maximumNormalizedDistance) {
            previous = candidate
            consistentFrames = 1
            return null
        }

        consistentFrames++
        previous = candidate
        return if (consistentFrames >= requiredConsistentFrames) candidate else null
    }

    fun reset() {
        previous = null
        consistentFrames = 0
    }

    private fun distance(a: PlayerCandidate, b: PlayerCandidate): Float =
        hypot(b.center.x - a.center.x, b.center.y - a.center.y)
}
