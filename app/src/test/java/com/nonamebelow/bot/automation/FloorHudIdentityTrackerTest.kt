package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FloorHudIdentityTrackerTest {
    private val first = DungeonFloorIdentity("T2", 1, 10)
    private val second = DungeonFloorIdentity("T2", 2, 10)

    @Test
    fun initializesOnlyAfterTwoStableReadings() {
        val tracker = FloorHudIdentityTracker()
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(first, 0.99f)))
        assertNull(tracker.currentIdentity)
        assertEquals(FloorIdentityUpdate.INITIALIZED, tracker.observe(FloorHudReading(first, 0.99f)))
        assertEquals(first, tracker.currentIdentity)
    }

    @Test
    fun oneNoisyReadingNeverConfirmsFloorTransition() {
        val tracker = FloorHudIdentityTracker()
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.observe(FloorHudReading(first, 0.99f))

        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.99f)))
        assertEquals(first, tracker.currentIdentity)
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(null))
        assertEquals(first, tracker.currentIdentity)
    }

    @Test
    fun stableNewLayerConfirmsTransition() {
        val tracker = FloorHudIdentityTracker()
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.observe(FloorHudReading(first, 0.99f))

        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.99f)))
        assertEquals(FloorIdentityUpdate.TRANSITION_CONFIRMED, tracker.observe(FloorHudReading(second, 0.99f)))
        assertEquals(second, tracker.currentIdentity)
    }

    @Test
    fun lowConfidenceAndUnknownFramesDoNotAdvanceCandidate() {
        val tracker = FloorHudIdentityTracker()
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.observe(FloorHudReading(first, 0.99f))

        tracker.observe(FloorHudReading(second, 0.99f))
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.50f)))
        assertEquals(first, tracker.currentIdentity)
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.99f)))
        assertEquals(first, tracker.currentIdentity)
    }


    @Test
    fun textParserAcceptsExpectedHudShapeAndRomanLayer() {
        val reading = FloorHudTextParser.parse(" T2 ", " II ", "/10", 0.97f)
        assertEquals(DungeonFloorIdentity("T2", 2, 10), reading?.identity)
        assertEquals(0.97f, reading?.confidence)
    }

    @Test
    fun textParserRejectsMalformedOrImpossibleHudValues() {
        assertNull(FloorHudTextParser.parse("T2", "0", "/10", 0.99f))
        assertNull(FloorHudTextParser.parse("T2", "XI", "/10", 0.99f))
        assertNull(FloorHudTextParser.parse("T2", "II", "/1", 0.99f))
        assertNull(FloorHudTextParser.parse("T?", "I", "/10", 0.99f))
    }


    @Test
    fun parserAcceptsChangingDungeonNamesArabicLayersAndLargerTotals() {
        val reading = FloorHudTextParser.parse("  Abyss   Zone 7 ", "12", "/20", 0.96f)
        assertEquals(DungeonFloorIdentity("ABYSS ZONE 7", 12, 20), reading?.identity)

        val changedLabel = FloorHudTextParser.parse("D3", "XIV", "/25", 0.95f)
        assertEquals(DungeonFloorIdentity("D3", 14, 25), changedLabel?.identity)
    }

    @Test
    fun parserRejectsNonCanonicalRomanNumeralsAndInvalidDescriptors() {
        assertNull(FloorHudTextParser.parse("Dungeon", "IIV", "/10", 0.99f))
        assertNull(FloorHudTextParser.parse("?", "II", "/10", 0.99f))
        assertNull(FloorHudTextParser.parse("Dungeon", "101", "/120", 0.99f))
        assertNull(FloorHudTextParser.parse("Dungeon", "II", "/1", 0.99f))
    }


    @Test
    fun descriptorOrTotalChangeRequiresStableConfirmationToo() {
        val tracker = FloorHudIdentityTracker()
        val original = DungeonFloorIdentity("ABYSS", 3, 10)
        val changedDescriptor = DungeonFloorIdentity("CRYPT", 3, 10)
        tracker.observe(FloorHudReading(original, 0.99f))
        assertEquals(FloorIdentityUpdate.INITIALIZED, tracker.observe(FloorHudReading(original, 0.99f)))

        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(changedDescriptor, 0.99f)))
        assertEquals(original, tracker.currentIdentity)
        assertEquals(FloorIdentityUpdate.TRANSITION_CONFIRMED, tracker.observe(FloorHudReading(changedDescriptor, 0.99f)))
        assertEquals(changedDescriptor, tracker.currentIdentity)
    }

    @Test
    fun resetForNewRunClearsIdentity() {
        val tracker = FloorHudIdentityTracker()
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.reset()
        assertNull(tracker.currentIdentity)
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.99f)))
    }
 
    @Test
    fun repeatedCachedReadingFromSameFrameDoesNotCountAsSecondConfirmation() {
        val tracker = FloorHudIdentityTracker()
        val firstFrame = FloorHudReading(first, 0.99f, sourceFrameTimestampMillis = 1_000L)

        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(firstFrame))
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(firstFrame))
        assertNull(tracker.currentIdentity)

        val nextFrame = firstFrame.copy(sourceFrameTimestampMillis = 1_450L)
        assertEquals(FloorIdentityUpdate.INITIALIZED, tracker.observe(nextFrame))
        assertEquals(first, tracker.currentIdentity)
    }

}
