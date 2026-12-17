package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DungeonEntryOcrInterpreterTest {
    @Test
    fun acceptsExpectedRussianActionAndBackLabels() {
        assertNotNull(
            DungeonEntryOcrInterpreter.interpret("СПУСТИТЬСЯ", 0.93f, "НАЗАД", 0.91f),
        )
    }

    @Test
    fun toleratesPunctuationButRejectsUnrelatedText() {
        assertNotNull(
            DungeonEntryOcrInterpreter.interpret("СПУСТИТЬСЯ.", 0.93f, "НАЗАД!", 0.91f),
        )
        assertNull(
            DungeonEntryOcrInterpreter.interpret("ВХОД", 0.99f, "НАЗАД", 0.99f),
        )
    }

    @Test
    fun rejectsLowConfidenceLabels() {
        assertNull(
            DungeonEntryOcrInterpreter.interpret("СПУСТИТЬСЯ", 0.69f, "НАЗАД", 0.96f),
        )
        assertNull(
            DungeonEntryOcrInterpreter.interpret("СПУСТИТЬСЯ", 0.96f, "НАЗАД", 0.69f),
        )
    }
}
