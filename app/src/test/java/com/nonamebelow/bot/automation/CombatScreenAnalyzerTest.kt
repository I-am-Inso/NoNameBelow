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
import java.util.zip.GZIPInputStream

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

    @Test
    fun canonicalHighResolutionReferencesAreRecognizedFromTheirActualPixels() = runBlocking {
        val cases = listOf(
            Triple("Вход в подземелье.jpg", CombatVisualState.DUNGEON_ENTRY_MENU, true),
            Triple("Вход в подземелье 2.jpg", CombatVisualState.DUNGEON_ENTRY_MENU, true),
            Triple("Вход в подземелье 3 (закрыто).jpg", CombatVisualState.DUNGEON_ENTRY_MENU_CLOSED, false),
        )

        for ((fileName, expectedVisualState, isOpen) in cases) {
            val frame = canonicalReferenceFrame(fileName)
            assertEquals(1220, frame.width, fileName)
            assertEquals(2712, frame.height, fileName)
            assertEquals(expectedVisualState, analyzer.classify(frame), fileName)

            val observation = DungeonScreenRecognizer().recognize(frame)
            if (isOpen) {
                assertEquals(GameState.DUNGEON_ENTRY_MENU, observation.state, fileName)
                assertEquals(listOf(GameTarget.DESCEND_DUNGEON), observation.targets.map { it.kind }, fileName)
                val command = assertIs<BotCommand.Tap>(GameAutomationPolicy().decide(observation), fileName)
                assertEquals(GameTarget.DESCEND_DUNGEON, command.target, fileName)
            } else {
                assertEquals(GameState.DUNGEON_ENTRY_LOCKED, observation.state, fileName)
                assertTrue(observation.targets.isEmpty(), fileName)
                assertIs<BotCommand.Wait>(GameAutomationPolicy().decide(observation), fileName)
            }
        }
    }

    private fun canonicalReferenceFrame(fileName: String): ScreenFrame {
        val fixtureIndex = when (fileName) {
            "Вход в подземелье.jpg" -> 0
            "Вход в подземелье 2.jpg" -> 1
            "Вход в подземелье 3 (закрыто).jpg" -> 2
            else -> error("Unknown canonical reference: $fileName")
        }
        val encoded = requireNotNull(
            javaClass.getResourceAsStream("/entry-reference-$fixtureIndex.rgba.gz.b64"),
        ).bufferedReader(Charsets.US_ASCII).use { it.readText().trim() }
        val input = DataInputStream(
            GZIPInputStream(ByteArrayInputStream(Base64.getDecoder().decode(encoded))),
        )
        val width = input.readInt()
        val height = input.readInt()
        val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
        input.readFully(pixels)
        check(input.read() == -1) { "Unexpected trailing bytes in reference fixture: $fileName" }
        input.close()
        return ScreenFrame(width, height, 1_000L, pixels)
    }

    @Test
    fun shiftedOpenMenuIsStillRecognizedAndTapFollowsTheButton() = runBlocking {
        val original = canonicalReferenceFrame("Вход в подземелье.jpg")
        val shifted = translateFrame(original, shiftX = 12, shiftY = 14)

        assertEquals(
            CombatVisualState.DUNGEON_ENTRY_MENU,
            analyzer.classify(shifted),
            analyzer.analyze(shifted).diagnostics ?: "No dungeon-entry diagnostics returned",
        )
        val observation = DungeonScreenRecognizer().recognize(shifted)
        assertEquals(GameState.DUNGEON_ENTRY_MENU, observation.state)
        val target = requireNotNull(observation.target(GameTarget.DESCEND_DUNGEON, 0.90f))
        val expectedX = (78f + 616f) / (2f * 691f) + 12f / original.width
        val expectedY = (1400f + 1458f) / (2f * 1536f) + 14f / original.height
        assertTrue(kotlin.math.abs(target.point.x - expectedX) < 0.001f)
        assertTrue(kotlin.math.abs(target.point.y - expectedY) < 0.001f)
    }

    private fun translateFrame(frame: ScreenFrame, shiftX: Int, shiftY: Int): ScreenFrame {
        val pixels = ByteArray(frame.pixels.size)
        for (offset in 3 until pixels.size step ScreenFrame.BYTES_PER_PIXEL) {
            pixels[offset] = 0xFF.toByte()
        }
        for (y in 0 until frame.height) for (x in 0 until frame.width) {
            val targetX = x + shiftX
            val targetY = y + shiftY
            if (targetX !in 0 until frame.width || targetY !in 0 until frame.height) continue
            val sourceOffset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
            val targetOffset = (targetY * frame.width + targetX) * ScreenFrame.BYTES_PER_PIXEL
            System.arraycopy(frame.pixels, sourceOffset, pixels, targetOffset, ScreenFrame.BYTES_PER_PIXEL)
        }
        return ScreenFrame(frame.width, frame.height, frame.capturedAtMillis + 1L, pixels)
    }

    @Test
    fun partialEntryMenuSignatureCannotBeOverriddenByHomeHeuristic() = runBlocking {
        val frame = canonicalReferenceFrame("Вход в подземелье.jpg")
        fillRegion(frame, 78f / 691f, 1400f / 1536f, 616f / 691f, 1458f / 1536f, 0, 0, 0)
        fillRegion(frame, 0.22f, 0.24f, 0.75f, 0.30f, 210, 150, 55)
        fillRegion(frame, 0.76f, 0.27f, 0.95f, 0.37f, 210, 150, 55)

        val observation = DungeonScreenRecognizer().recognize(frame)
        assertEquals(GameState.UNKNOWN, observation.state)
        assertTrue(observation.targets.isEmpty())
        assertTrue(observation.recognitionDiagnostics?.contains("entry-menu=ambiguous") == true)
        assertTrue(GameAutomationPolicy().decide(observation) is BotCommand.Wait)
    }

    private fun fillRegion(
        frame: ScreenFrame,
        leftRatio: Float,
        topRatio: Float,
        rightRatio: Float,
        bottomRatio: Float,
        red: Int,
        green: Int,
        blue: Int,
    ) {
        val left = (frame.width * leftRatio).toInt().coerceIn(0, frame.width - 1)
        val top = (frame.height * topRatio).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width * rightRatio).toInt().coerceIn(left + 1, frame.width)
        val bottom = (frame.height * bottomRatio).toInt().coerceIn(top + 1, frame.height)
        for (y in top until bottom) for (x in left until right) {
            val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
            frame.pixels[offset] = red.toByte()
            frame.pixels[offset + 1] = green.toByte()
            frame.pixels[offset + 2] = blue.toByte()
            frame.pixels[offset + 3] = 0xFF.toByte()
        }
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
        val detectedPoint = requireNotNull(observation.target(GameTarget.DESCEND_DUNGEON, 0.95f)?.point)
        val expectedPoint = NormalizedPoint(
            (78f + 616f) / (2f * 691f),
            (1400f + 1458f) / (2f * 1536f),
        )
        assertTrue(
            kotlin.math.abs(detectedPoint.x - expectedPoint.x) < 0.001f &&
                kotlin.math.abs(detectedPoint.y - expectedPoint.y) < 0.001f,
            "Expected $expectedPoint, detected $detectedPoint; ${observation.recognitionDiagnostics}",
        )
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
    fun secondOpenScreenshotTemplateRecognizesDifferentDungeonPresentation() = runBlocking {
        val frame = templateEntryFrame(DungeonEntryTemplateBank.openPanel[1], DungeonEntryTemplateBank.openDescend[1])
        assertEquals(CombatVisualState.DUNGEON_ENTRY_MENU, analyzer.classify(frame))
        val observation = DungeonScreenRecognizer().recognize(frame)
        assertEquals(GameState.DUNGEON_ENTRY_MENU, observation.state)
        assertEquals(0.96f, observation.stateConfidence)
        assertEquals(0.96f, observation.targets.single().confidence)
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


    @Test
    fun strongGeometricAnchorsConfirmEntryMenuWithoutTitleContrast() {
        val frame = canonicalReferenceFrame("Вход в подземелье.jpg")
        fillRegion(frame, 0.15f, 0.05f, 0.85f, 0.13f, 0, 0, 0)

        assertEquals(CombatVisualState.DUNGEON_ENTRY_MENU, analyzer.analyze(frame).state)
    }

    @Test
    fun alignedOpenMenuAnchorsRemainRecognizableWithModerateCaptureDegradation() = runBlocking {
        val frame = canonicalReferenceFrame("Вход в подземелье.jpg")
        // Reproduce the moderate loss seen in live capture scores while retaining
        // the independently aligned panel, action and Back anchors.
        fillRegion(frame, 15f / 691f, 250f / 1536f, 676f / 691f, 270f / 1536f, 0, 0, 0)
        fillRegion(frame, 78f / 691f, 1400f / 1536f, 616f / 691f, 1420f / 1536f, 0, 0, 0)

        val recognition = analyzer.analyze(frame)
        assertEquals(
            CombatVisualState.DUNGEON_ENTRY_MENU,
            recognition.state,
            recognition.diagnostics ?: "No entry-menu diagnostics returned",
        )
        val observation = DungeonScreenRecognizer().recognize(frame)
        assertEquals(GameState.DUNGEON_ENTRY_MENU, observation.state)
        assertTrue(observation.target(GameTarget.DESCEND_DUNGEON, 0.90f) != null)
    }

    @Test
    fun degradedOpenMenuDoesNotAuthorizeDescendWhenBackAnchorIsMissing() = runBlocking {
        val frame = canonicalReferenceFrame("Вход в подземелье.jpg")
        fillRegion(frame, 78f / 691f, 1460f / 1536f, 616f / 691f, 1485f / 1536f, 0, 0, 0)

        val recognition = analyzer.analyze(frame)
        assertEquals(
            CombatVisualState.DUNGEON_ENTRY_MENU_UNCERTAIN,
            recognition.state,
            recognition.diagnostics ?: "No entry-menu diagnostics returned",
        )
        val observation = DungeonScreenRecognizer().recognize(frame)
        assertEquals(GameState.UNKNOWN, observation.state)
        assertTrue(observation.targets.isEmpty())
        assertTrue(GameAutomationPolicy().decide(observation) is BotCommand.Wait)
    }

    @Test
    fun russianOcrResolvesAmbiguousEntryMenuOnlyWithMatchingGeometry() = runBlocking {
        val frame = canonicalReferenceFrame("Вход в подземелье.jpg")
        makeEntryMenuAmbiguous(frame)
        val evidence = requireNotNull(
            DungeonEntryOcrInterpreter.interpret("СПУСТИТЬСЯ", 0.94f, "НАЗАД", 0.92f),
        )

        assertEquals(CombatVisualState.DUNGEON_ENTRY_MENU_UNCERTAIN, analyzer.analyze(frame).state)
        assertEquals(CombatVisualState.DUNGEON_ENTRY_MENU, analyzer.analyze(frame, evidence).state)

        val observation = DungeonScreenRecognizer(
            entryMenuTextReader = DungeonEntryTextFrameReader { evidence },
        ).recognize(frame)
        assertEquals(GameState.DUNGEON_ENTRY_MENU, observation.state)
        assertEquals(0.93f, observation.stateConfidence)
        assertEquals(0.93f, observation.targets.single().confidence)
        assertEquals(listOf(GameTarget.DESCEND_DUNGEON), observation.targets.map { it.kind })
    }

    private fun makeEntryMenuAmbiguous(frame: ScreenFrame) {
        fillRegion(frame, 0.15f, 0.05f, 0.85f, 0.13f, 0, 0, 0)
        // Obscure a narrow band of the descend anchor: geometry remains partial, not decisive.
        fillRegion(frame, 78f / 691f, 1400f / 1536f, 616f / 691f, 1422f / 1536f, 0, 0, 0)
    }

    @Test
    fun russianOcrCannotCreateEntryTargetWithoutGeometricAnchors() {
        val frame = syntheticFrame()
        val evidence = requireNotNull(
            DungeonEntryOcrInterpreter.interpret("СПУСТИТЬСЯ", 0.96f, "НАЗАД", 0.96f),
        )

        assertEquals(CombatVisualState.NONE, analyzer.analyze(frame, evidence).state)
    }

    @Test
    fun russianOcrCannotUpgradeLockedEntryMenuToOpen() {
        val frame = canonicalReferenceFrame("Вход в подземелье 3 (закрыто).jpg")
        val evidence = requireNotNull(
            DungeonEntryOcrInterpreter.interpret("СПУСТИТЬСЯ", 0.96f, "НАЗАД", 0.96f),
        )

        assertEquals(CombatVisualState.DUNGEON_ENTRY_MENU_CLOSED, analyzer.analyze(frame, evidence).state)
    }


    @Test
    fun staleEntryMenuOcrEvidenceCannotAuthorizeAVisibleMenu() = runBlocking {
        val original = canonicalReferenceFrame("Вход в подземелье.jpg")
        val laterFrame = ScreenFrame(original.width, original.height, 3_000L, original.pixels)
        makeEntryMenuAmbiguous(laterFrame)
        val staleEvidence = requireNotNull(
            DungeonEntryOcrInterpreter.interpret("СПУСТИТЬСЯ", 0.94f, "НАЗАД", 0.92f),
        ).copy(sourceFrameTimestampMillis = 1_000L)

        val observation = DungeonScreenRecognizer(
            entryMenuTextReader = DungeonEntryTextFrameReader { staleEvidence },
        ).recognize(laterFrame)

        assertEquals(GameState.UNKNOWN, observation.state)
        assertTrue(observation.targets.isEmpty())
        assertTrue(observation.recognitionDiagnostics?.contains("ocr=stale") == true)
    }


    @Test
    fun openMenuWithDegradedPanelStillRecognizesDescendFromAlignedActionAndBackAnchors() = runBlocking {
        val frame = canonicalReferenceFrame("Вход в подземелье.jpg")
        // The live capture had panel≈0.788, descend≈0.808 and Back≈0.926.
        // Damage only the panel anchor while preserving the independently aligned controls.
        fillRegion(frame, 15f / 691f, 250f / 1536f, 676f / 691f, 285f / 1536f, 0, 0, 0)

        val recognition = analyzer.analyze(frame)
        val panelScore = Regex("entry panel=([0-9.]+)@")
            .find(requireNotNull(recognition.diagnostics))?.groupValues?.get(1)?.toFloat()
            ?: error("Panel score missing from diagnostics: ${recognition.diagnostics}")
        assertTrue(panelScore in 0.75f..0.82f, "Expected live-like degraded panel score, got $panelScore")
        assertEquals(
            CombatVisualState.DUNGEON_ENTRY_MENU,
            recognition.state,
            recognition.diagnostics ?: "No entry-menu diagnostics returned",
        )
        val observation = DungeonScreenRecognizer().recognize(frame)
        assertEquals(GameState.DUNGEON_ENTRY_MENU, observation.state)
        assertEquals(listOf(GameTarget.DESCEND_DUNGEON), observation.targets.map { it.kind })
    }

}
