package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FloorHudOcrInterpreterTest {
    @Test
    fun readsVariableDescriptorRomanLayerAndTotalFromBadgeLayout() {
        val result = FloorHudOcrInterpreter.interpret(
            listOf(
                HudOcrLine("T2", 8, 24),
                HudOcrLine("I", 72, 118),
                HudOcrLine("/10", 142, 164),
            ),
        )
        assertEquals(DungeonFloorIdentity("T2", 1, 10), result?.identity)
    }

    @Test
    fun readsArabicLayerAndVariableTotal() {
        val result = FloorHudOcrInterpreter.interpret(
            listOf(
                HudOcrLine("ABYSS ZONE", 4, 22),
                HudOcrLine("12", 65, 100),
                HudOcrLine("/24", 130, 154),
            ),
        )
        assertEquals(DungeonFloorIdentity("ABYSS ZONE", 12, 24), result?.identity)
    }

    @Test
    fun rejectsMissingOrAmbiguousBadgeParts() {
        assertNull(FloorHudOcrInterpreter.interpret(listOf(HudOcrLine("T2", 5, 20), HudOcrLine("/10", 130, 150))))
        assertNull(FloorHudOcrInterpreter.interpret(listOf(
            HudOcrLine("T2", 5, 20),
            HudOcrLine("IIV", 65, 100),
            HudOcrLine("/10", 130, 150),
        )))
    }

    @Test
    fun preservesCyrillicDescriptorAndPropagatesLowestLineConfidence() {
        val result = FloorHudOcrInterpreter.interpret(
            listOf(
                HudOcrLine("КРЫСИНЫЕ ТУННЕЛИ", 8, 24, 0.98f),
                HudOcrLine("I", 72, 118, 0.84f),
                HudOcrLine("/10", 142, 164, 0.96f),
            ),
        )

        assertEquals(DungeonFloorIdentity("КРЫСИНЫЕ ТУННЕЛИ", 1, 10), result?.identity)
        assertEquals(0.84f, result?.confidence)
    }

}
