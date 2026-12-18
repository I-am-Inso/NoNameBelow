package com.nonamebelow.bot.platform

/** Immutable, UI-only counters for distinguishing received frames from completed analyses. */
internal data class OverlayFrameDiagnostics(
    val receivedFrameCount: Long = 0L,
    val analyzedFrameCount: Long = 0L,
    val lastAnalyzedFrameCapturedAtMillis: Long? = null,
    val lastScreenState: String = "UNKNOWN",
) {
    fun onFrameReceived(): OverlayFrameDiagnostics =
        copy(receivedFrameCount = receivedFrameCount + 1L)

    fun onAnalysisCompleted(
        frameCapturedAtMillis: Long,
        screenState: String?,
    ): OverlayFrameDiagnostics = copy(
        analyzedFrameCount = analyzedFrameCount + 1L,
        lastAnalyzedFrameCapturedAtMillis = frameCapturedAtMillis,
        lastScreenState = screenState?.takeIf { it.isNotBlank() } ?: "UNKNOWN",
    )

    fun summary(nowMillis: Long): String {
        val analysisLine = lastAnalyzedFrameCapturedAtMillis?.let { capturedAt ->
            val ageMillis = (nowMillis - capturedAt).coerceAtLeast(0L)
            "анализ: $lastScreenState · кадр $ageMillis мс назад"
        } ?: "анализ: ещё не выполнялся"
        return "кадры: получено $receivedFrameCount · обработано $analyzedFrameCount\n$analysisLine"
    }
}
