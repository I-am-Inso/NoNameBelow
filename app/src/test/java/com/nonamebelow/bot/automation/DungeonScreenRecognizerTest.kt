package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import com.nonamebelow.bot.platform.ScreenFrame
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DungeonScreenRecognizerTest {
    private val recognizer = DungeonScreenRecognizer()

    @Test
    fun darkFrameIsNotMistakenForDungeonOrHome() = runBlocking {
        val result = recognizer.recognize(frameWith { _, _ -> Triple(0, 0, 0) })
        assertEquals(GameState.UNKNOWN, result.state)
        assertTrue(result.targets.isEmpty())
    }

    @Test
    fun homeHallAndEnterDungeonButtonAreRecognizedAtConfirmedCoordinate() = runBlocking {
        val frame = frameWith { x, y ->
            when {
                inRoi(x, y, 0.22f, 0.24f, 0.75f, 0.30f) -> Triple(200, 140, 50)
                inRoi(x, y, 0.76f, 0.27f, 0.95f, 0.37f) -> Triple(200, 140, 50)
                else -> Triple(0, 0, 0)
            }
        }
        val result = recognizer.recognize(frame)
        assertEquals(GameState.HOME, result.state)
        val target = result.target(GameTarget.ENTER_DUNGEON, 0.95f)
        assertEquals(NormalizedPoint(0.847f, 0.319f), target?.point)
    }

    @Test
    fun frameWithAllDungeonAnchorsIncludingFloorBadgeIsRecognized() = runBlocking {
        val frame = dungeonAnchorFrame(includeFloorBadge = true)
        val result = recognizer.recognize(frame)
        assertEquals(GameState.FLOOR_MAP, result.state)
        assertTrue(result.stateConfidence >= 0.90f)
        assertTrue(result.targets.isEmpty())
    }

    @Test
    fun dungeonScreenRemainsRecognizedWhenTransientRoomTitleIsAbsent() = runBlocking {
        val result = recognizer.recognize(dungeonAnchorFrame(includeFloorBadge = true, includeTitle = false))
        assertEquals(GameState.FLOOR_MAP, result.state)
        assertTrue(result.stateConfidence >= 0.90f)
    }

    @Test
    fun dungeonLikeFrameWithoutUpperLeftFloorBadgeIsNotAcceptedAsDungeon() = runBlocking {
        val result = recognizer.recognize(dungeonAnchorFrame(includeFloorBadge = false))
        assertEquals(GameState.UNKNOWN, result.state)
        assertTrue(result.targets.isEmpty())
    }

    @Test
    fun injectedHudReaderIsPassedIntoDungeonObservation() = runBlocking {
        val expected = requireNotNull(FloorHudTextParser.parse("T2", "I", "/10", 0.95f))
        val reader = FloorHudFrameReader { expected }
        val result = DungeonScreenRecognizer(floorHudReader = reader)
            .recognize(dungeonAnchorFrame(includeFloorBadge = true))
        assertEquals(expected, result.floorHudReading)
    }

    @Test
    fun liveDungeonRecognizerDoesNotRunOrdinaryDoorInteractionDetection() = runBlocking {
        val result = DungeonScreenRecognizer().recognize(dungeonAnchorFrame(includeFloorBadge = true))
        assertTrue(result.semanticObservations.none { it.kind == SemanticNodeKind.DOOR })
    }


    @Test
    fun homeColoredDecorationsCannotOverrideRecognizedDungeonAnchors() = runBlocking {
        val frame = dungeonAnchorFrame(includeFloorBadge = true)
        paintRegion(frame, 0.22f, 0.24f, 0.75f, 0.30f, 200, 140, 50)
        paintRegion(frame, 0.76f, 0.27f, 0.95f, 0.37f, 200, 140, 50)

        val result = DungeonScreenRecognizer().recognize(frame)

        assertEquals(GameState.FLOOR_MAP, result.state)
        assertTrue(result.targets.isEmpty())
    }

    private fun paintRegion(
        frame: ScreenFrame,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        red: Int,
        green: Int,
        blue: Int,
    ) {
        val x0 = (frame.width * left).toInt().coerceIn(0, frame.width - 1)
        val y0 = (frame.height * top).toInt().coerceIn(0, frame.height - 1)
        val x1 = (frame.width * right).toInt().coerceIn(x0 + 1, frame.width)
        val y1 = (frame.height * bottom).toInt().coerceIn(y0 + 1, frame.height)
        for (y in y0 until y1) for (x in x0 until x1) {
            val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
            frame.pixels[offset] = red.toByte()
            frame.pixels[offset + 1] = green.toByte()
            frame.pixels[offset + 2] = blue.toByte()
            frame.pixels[offset + 3] = 0xFF.toByte()
        }
    }

    private fun dungeonAnchorFrame(includeFloorBadge: Boolean, includeTitle: Boolean = true) = frameWith { x, y ->
        when {
            includeFloorBadge && inRoi(x, y, 0.015f, 0.015f, 0.19f, 0.13f) -> Triple(220, 220, 220)
            includeTitle && inRoi(x, y, 0.20f, 0.015f, 0.80f, 0.11f) -> Triple(220, 220, 220)
            inRoi(x, y, 0.00f, 0.70f, 0.28f, 0.91f) -> Triple(180, 130, 55)
            inRoi(x, y, 0.00f, 0.88f, 1.00f, 0.999f) -> Triple(180, 130, 55)
            inRoi(x, y, 0.15f, 0.15f, 0.85f, 0.75f) -> Triple(50, 50, 50)
            else -> Triple(0, 0, 0)
        }
    }

    private fun frameWith(colorAt: (Float, Float) -> Triple<Int, Int, Int>): ScreenFrame {
        val width = 400
        val height = 800
        val pixels = ByteArray(width * height * 4)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val (red, green, blue) = colorAt(x.toFloat() / width, y.toFloat() / height)
                val offset = (y * width + x) * 4
                pixels[offset] = red.toByte()
                pixels[offset + 1] = green.toByte()
                pixels[offset + 2] = blue.toByte()
                pixels[offset + 3] = 0xFF.toByte()
            }
        }
        return ScreenFrame(width, height, 1_000L, pixels)
    }

    private fun inRoi(x: Float, y: Float, left: Float, top: Float, right: Float, bottom: Float): Boolean =
        x >= left && x < right && y >= top && y < bottom
}
