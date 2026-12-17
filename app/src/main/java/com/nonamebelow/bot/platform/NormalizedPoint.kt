package com.nonamebelow.bot.platform

/** Display-independent point. Both axes are inclusive in the [0, 1] range. */
data class NormalizedPoint(val x: Float, val y: Float) {
    init {
        require(x.isFinite() && x in 0f..1f) { "normalized x must be finite and in [0, 1]" }
        require(y.isFinite() && y in 0f..1f) { "normalized y must be finite and in [0, 1]" }
    }
}
