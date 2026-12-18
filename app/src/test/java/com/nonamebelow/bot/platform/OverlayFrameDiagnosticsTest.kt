package com.nonamebelow.bot.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OverlayFrameDiagnosticsTest {
    @Test
    fun receivedAndAnalyzedFrameCountsAreSeparateAndAgeUsesCapturedFrameTime() {
        val diagnostics = OverlayFrameDiagnostics()
            .onFrameReceived()
            .onFrameReceived()
            .onAnalysisCompleted(frameCapturedAtMillis = 1_000L, screenState = "DUNGEON_ENTRY_MENU")

        assertEquals(2L, diagnostics.receivedFrameCount)
        assertEquals(1L, diagnostics.analyzedFrameCount)
        assertEquals(
            "кадры: получено 2 · обработано 1\nанализ: DUNGEON_ENTRY_MENU · кадр 250 мс назад",
            diagnostics.summary(nowMillis = 1_250L),
        )
    }

    @Test
    fun nullObservationReplacesPreviousScreenWithUnknown() {
        val diagnostics = OverlayFrameDiagnostics()
            .onFrameReceived()
            .onAnalysisCompleted(frameCapturedAtMillis = 1_000L, screenState = "HOME")
            .onFrameReceived()
            .onAnalysisCompleted(frameCapturedAtMillis = 1_250L, screenState = null)

        assertEquals(2L, diagnostics.analyzedFrameCount)
        assertEquals("UNKNOWN", diagnostics.lastScreenState)
        assertTrue(diagnostics.summary(nowMillis = 1_300L).contains("анализ: UNKNOWN"))
    }

    @Test
    fun noCompletedAnalysisIsReportedExplicitly() {
        assertEquals(
            "кадры: получено 0 · обработано 0\nанализ: ещё не выполнялся",
            OverlayFrameDiagnostics().summary(nowMillis = 10L),
        )
    }
}
