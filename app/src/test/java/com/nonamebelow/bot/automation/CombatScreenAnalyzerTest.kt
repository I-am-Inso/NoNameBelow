package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import com.nonamebelow.bot.platform.NormalizedPoint
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.Base64
import java.util.zip.InflaterInputStream

class CombatScreenAnalyzerTest {
    private val analyzer = CombatScreenAnalyzer()

    @Test
    fun generatedTemplateBankUsesAllThreeHighResolutionReferences() {
        assertEquals(1220, DungeonEntryTemplateBank.SOURCE_WIDTH)
        assertEquals(2712, DungeonEntryTemplateBank.SOURCE_HEIGHT)
        assertEquals(3, DungeonEntryTemplateBank.SOURCE_IMAGE_COUNT)
        assertEquals(2, DungeonEntryTemplateBank.openPanel.size)
        assertEquals(2, DungeonEntryTemplateBank.openDescend.size)
        assertEquals(1, DungeonEntryTemplateBank.lockedPanel.size)
        assertEquals(1, DungeonEntryTemplateBank.lockedDescend.size)
        assertEquals(3, DungeonEntryTemplateBank.backButtons.size)
        assertTrue(
            (DungeonEntryTemplateBank.openPanel + DungeonEntryTemplateBank.lockedPanel +
                DungeonEntryTemplateBank.openDescend + DungeonEntryTemplateBank.lockedDescend +
                DungeonEntryTemplateBank.backButtons).all { it.size == 512 },
        )
    }

    @Test
    fun activeCombatRequiresEnemyHealthBarsAndBattleLogPanel() {
        val frame = syntheticFrame(
            Paint(0.015f, 0.015f, 0.19f, 0.13f, 230, 230, 230),
            Paint(0.70f, 0.08f, 0.85f, 0.21f, 210, 150, 55),
            Paint(0.85f, 0.08f, 0.99f, 0.21f, 210, 150, 55),
            Paint(0.58f, 0.48f, 0.72f, 0.53f, 220, 25, 25),
            Paint(0.72f, 0.48f, 0.86f, 0.53f, 35, 190, 45),
            Paint(0.02f, 0.82f, 0.98f, 0.995f, 18, 18, 18),
        )

        assertEquals(CombatVisualState.COMBAT, analyzer.classify(frame))
        assertEquals(GameState.COMBAT, runBlocking { DungeonScreenRecognizer().recognize(frame) }.state)
    }

    @Test
    fun battleLayoutRemainsRecognizedDuringBriefHealthBarTransition() {
        val frame = syntheticFrame(
            Paint(0.015f, 0.015f, 0.19f, 0.13f, 230, 230, 230),
            Paint(0.70f, 0.08f, 0.85f, 0.21f, 210, 150, 55),
            Paint(0.85f, 0.08f, 0.99f, 0.21f, 210, 150, 55),
            Paint(0.02f, 0.82f, 0.98f, 0.995f, 18, 18, 18),
        )

        assertEquals(CombatVisualState.COMBAT, analyzer.classify(frame))
    }

    @Test
    fun victoryResultRequiresCenteredBannerAndLightBattlePanel() {
        val frame = syntheticFrame(
            Paint(0.015f, 0.015f, 0.19f, 0.13f, 230, 230, 230),
            Paint(0.70f, 0.08f, 0.85f, 0.21f, 210, 150, 55),
            Paint(0.85f, 0.08f, 0.99f, 0.21f, 210, 150, 55),
            Paint(0.30f, 0.20f, 0.70f, 0.30f, 235, 225, 205),
            Paint(0.02f, 0.82f, 0.98f, 0.995f, 190, 190, 190),
        )

        assertEquals(CombatVisualState.COMBAT_RESULT, analyzer.classify(frame))
        assertEquals(GameState.COMBAT_RESULT, runBlocking { DungeonScreenRecognizer().recognize(frame) }.state)
    }

    @Test
    fun dungeonEntryLoadingScreenIsRecognizedWithoutMovementEvidence() {
        val frame = syntheticFrame(
            Paint(0.30f, 0.05f, 0.70f, 0.13f, 230, 230, 230),
            Paint(0.30f, 0.10f, 0.70f, 0.18f, 210, 180, 145),
        )

        assertEquals(CombatVisualState.DUNGEON_ENTRY, analyzer.classify(frame))
        assertEquals(GameState.DUNGEON_ENTRY, runBlocking { DungeonScreenRecognizer().recognize(frame) }.state)
    }

    @Test
    fun roomNamedBattleRoomIsNotMistakenForActiveCombat() {
        val frame = syntheticFrame(
            Paint(0.015f, 0.015f, 0.19f, 0.13f, 230, 230, 230),
            Paint(0.20f, 0.015f, 0.80f, 0.11f, 210, 150, 65),
            Paint(0.02f, 0.70f, 0.28f, 0.90f, 185, 130, 60),
            Paint(0.00f, 0.88f, 1.00f, 0.999f, 180, 130, 55),
        )

        assertEquals(CombatVisualState.NONE, analyzer.classify(frame))
    }

    private data class Paint(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val red: Int,
        val green: Int,
        val blue: Int,
    )

    private fun syntheticFrame(vararg paints: Paint): ScreenFrame {
        val width = 400
        val height = 800
        val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
        for (index in 0 until width * height) pixels[index * 4 + 3] = 0xFF.toByte()

        for (paint in paints) {
            val left = (paint.left * width).toInt().coerceIn(0, width - 1)
            val top = (paint.top * height).toInt().coerceIn(0, height - 1)
            val right = (paint.right * width).toInt().coerceIn(left + 1, width)
            val bottom = (paint.bottom * height).toInt().coerceIn(top + 1, height)
            for (y in top until bottom) for (x in left until right) {
                val offset = (y * width + x) * ScreenFrame.BYTES_PER_PIXEL
                pixels[offset] = paint.red.toByte()
                pixels[offset + 1] = paint.green.toByte()
                pixels[offset + 2] = paint.blue.toByte()
            }
        }
        return ScreenFrame(width, height, 1_000L, pixels)
    }

    @Test
    fun dungeonEntryMenuRequiresDescendAndBackControlsWithoutMinimap() {
        val frame = syntheticFrame(
            Paint(0.15f, 0.05f, 0.85f, 0.13f, 230, 220, 205),
            Paint(0.015f, 0.015f, 0.19f, 0.13f, 230, 230, 230),
            Paint(0.05f, 0.895f, 0.95f, 0.935f, 210, 150, 55),
            Paint(0.05f, 0.94f, 0.95f, 0.98f, 210, 150, 55),
        )
        applyEntryTemplateSamples(frame, DungeonEntryTemplateBank.openPanel[0], DungeonEntryTemplateBank.openDescend[0])
        assertEquals(CombatVisualState.DUNGEON_ENTRY_MENU, analyzer.classify(frame))
        val observation = runBlocking { DungeonScreenRecognizer().recognize(frame) }
        assertEquals(GameState.DUNGEON_ENTRY_MENU, observation.state)
        assertEquals(NormalizedPoint(0.50f, 0.928f), observation.target(GameTarget.DESCEND_DUNGEON, 0.95f)?.point)
    }

    @Test
    fun loadingTransitionUsesTopTitleAndLayerAndDoesNotRequireMissingFloorBadge() {
        val frame = syntheticFrame(
            Paint(0.30f, 0.05f, 0.70f, 0.13f, 230, 230, 230),
            Paint(0.30f, 0.10f, 0.70f, 0.18f, 210, 180, 145),
        )
        assertEquals(CombatVisualState.DUNGEON_ENTRY, analyzer.classify(frame))
        assertEquals(GameState.DUNGEON_ENTRY, runBlocking { DungeonScreenRecognizer().recognize(frame) }.state)
    }

    @Test
    fun realDungeonEntryMenuScreenshotIsRecognizedAndOnlyExposesDescendTarget() = runBlocking {
        val frame = screenshotMenuFixtureFrame()

        assertEquals(CombatVisualState.DUNGEON_ENTRY_MENU, analyzer.classify(frame))
        val observation = DungeonScreenRecognizer().recognize(frame)
        assertEquals(GameState.DUNGEON_ENTRY_MENU, observation.state)
        assertEquals(listOf(GameTarget.DESCEND_DUNGEON), observation.targets.map { it.kind })
        assertEquals(
            NormalizedPoint(0.50f, 0.928f),
            observation.target(GameTarget.DESCEND_DUNGEON, 0.95f)?.point,
        )
        val command = assertIs<BotCommand.Tap>(GameAutomationPolicy().decide(observation))
        assertEquals(GameTarget.DESCEND_DUNGEON, command.target)
        assertEquals(NormalizedPoint(0.50f, 0.928f), command.point)
    }

    @Test
    fun secondOpenScreenshotTemplateRecognizesDifferentDungeonPresentation() = runBlocking {
        val frame = templateEntryFrame(DungeonEntryTemplateBank.openPanel[1], DungeonEntryTemplateBank.openDescend[1])
        assertEquals(CombatVisualState.DUNGEON_ENTRY_MENU, analyzer.classify(frame))
        val observation = DungeonScreenRecognizer().recognize(frame)
        assertEquals(GameState.DUNGEON_ENTRY_MENU, observation.state)
        assertEquals(listOf(GameTarget.DESCEND_DUNGEON), observation.targets.map { it.kind })
    }

    @Test
    fun lockedScreenshotIsRecognizedWithoutAnyDescendTarget() = runBlocking {
        val frame = templateEntryFrame(DungeonEntryTemplateBank.lockedPanel[0], DungeonEntryTemplateBank.lockedDescend[0])
        assertEquals(CombatVisualState.DUNGEON_ENTRY_MENU_CLOSED, analyzer.classify(frame))
        val observation = DungeonScreenRecognizer().recognize(frame)
        assertEquals(GameState.DUNGEON_ENTRY_LOCKED, observation.state)
        assertTrue(observation.targets.isEmpty())
        assertTrue(GameAutomationPolicy().decide(observation) is BotCommand.Wait)
    }

    @Test
    fun goldOnlyRectanglesWithoutMatchingTemplatesAreRejected() {
        val frame = syntheticFrame(
            Paint(0.15f, 0.05f, 0.25f, 0.13f, 230, 220, 205),
            Paint(0.05f, 0.895f, 0.95f, 0.935f, 210, 150, 55),
            Paint(0.05f, 0.94f, 0.95f, 0.98f, 210, 150, 55),
        )
        assertEquals(CombatVisualState.NONE, analyzer.classify(frame))
    }

    private fun templateEntryFrame(panel: ByteArray, descend: ByteArray): ScreenFrame {
        val frame = syntheticFrame(
            Paint(0.15f, 0.05f, 0.85f, 0.13f, 230, 220, 205),
            Paint(0.05f, 0.94f, 0.95f, 0.98f, 210, 150, 55),
        )
        applyEntryTemplateSamples(frame, panel, descend)
        return frame
    }

    private fun applyEntryTemplateSamples(frame: ScreenFrame, panel: ByteArray, descend: ByteArray) {
        paintTemplate(frame, 15f/691f, 250f/1536f, 676f/691f, 315f/1536f, panel)
        paintTemplate(frame, 78f/691f, 1400f/1536f, 616f/691f, 1458f/1536f, descend)
        paintTemplate(frame, 78f/691f, 1460f/1536f, 616f/691f, 1515f/1536f, DungeonEntryTemplateBank.backButtons[0])
    }

    private fun paintTemplate(frame: ScreenFrame, l: Float, t: Float, r: Float, b: Float, samples: ByteArray) {
        val left=(frame.width*l).toInt(); val top=(frame.height*t).toInt()
        val right=(frame.width*r).toInt(); val bottom=(frame.height*b).toInt()
        for(row in 0 until 8) for(column in 0 until 64) {
            val x=(left+(column+0.5f)*(right-left)/64).toInt()
            val y=(top+(row+0.5f)*(bottom-top)/8).toInt()
            val value=samples[row*64+column]
            val offset=(y*frame.width+x)*4
            frame.pixels[offset]=value; frame.pixels[offset+1]=value; frame.pixels[offset+2]=value; frame.pixels[offset+3]=0xFF.toByte()
        }
    }

    private data class FixtureRoi(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val lightNeutral: Boolean,
    )

    /**
     * Reconstructs the detector's exact per-sample match mask from the supplied 691x1536
     * screenshot. The fixture stores only predicate results for the four menu ROIs.
     */
    private fun screenshotMenuFixtureFrame(): ScreenFrame {
        val encoded = requireNotNull(
            javaClass.getResourceAsStream("/fixtures/dungeon-entry-menu-2026-12-14.samples.gz.b64"),
        ).bufferedReader(Charsets.US_ASCII).use { it.readText().trim() }
        val compressed = Base64.getDecoder().decode(encoded)
        val input = DataInputStream(InflaterInputStream(ByteArrayInputStream(compressed)))
        val width = input.readUnsignedShort()
        val height = input.readUnsignedShort()
        val expectedSampleCount = input.readInt()
        val rois = listOf(
            FixtureRoi(0.15f, 0.05f, 0.85f, 0.13f, lightNeutral = true),
            FixtureRoi(0.05f, 0.895f, 0.95f, 0.935f, lightNeutral = false),
            FixtureRoi(0.05f, 0.94f, 0.95f, 0.98f, lightNeutral = false),
            FixtureRoi(0.049f, 0.734f, 0.246f, 0.830f, lightNeutral = false),
        )
        val sampleKinds = sortedMapOf<Pair<Int, Int>, Boolean>(
            compareBy({ it.second }, { it.first }),
        )
        rois.forEach { roi ->
            val left = (width * roi.left).toInt().coerceIn(0, width - 1)
            val top = (height * roi.top).toInt().coerceIn(0, height - 1)
            val right = (width * roi.right).toInt().coerceIn(left + 1, width)
            val bottom = (height * roi.bottom).toInt().coerceIn(top + 1, height)
            var y = top
            while (y < bottom) {
                var x = left
                while (x < right) {
                    check(sampleKinds.put(x to y, roi.lightNeutral) == null) {
                        "Menu fixture ROIs must not overlap"
                    }
                    x += 4
                }
                y += 4
            }
        }
        assertEquals(expectedSampleCount, sampleKinds.size)
        val mask = ByteArray((expectedSampleCount + 7) / 8)
        input.readFully(mask)
        assertEquals(-1, input.read())

        val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
        sampleKinds.entries.forEachIndexed { index, entry ->
            val matches = (mask[index / 8].toInt() and (1 shl (7 - index % 8))) != 0
            val (red, green, blue) = when {
                !matches -> Triple(0, 0, 0)
                entry.value -> Triple(200, 200, 200)
                else -> Triple(210, 150, 55)
            }
            val (x, y) = entry.key
            val offset = (y * width + x) * ScreenFrame.BYTES_PER_PIXEL
            pixels[offset] = red.toByte()
            pixels[offset + 1] = green.toByte()
            pixels[offset + 2] = blue.toByte()
            pixels[offset + 3] = 0xFF.toByte()
        }
        input.close()
        val frame = ScreenFrame(width, height, 1_000L, pixels)
        applyEntryTemplateSamples(frame, DungeonEntryTemplateBank.openPanel[0], DungeonEntryTemplateBank.openDescend[0])
        return frame
    }
}
