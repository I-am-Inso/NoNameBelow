package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TreasureRewardAnalyzerTest {
    private val analyzer = TreasureRewardAnalyzer()

    @Test
    fun allThreeRealChestLootLayoutsExposeTheirOwnContinueButtonGeometry() {
        val expectedButtonCenterY = listOf(0.728f, 0.758f, 0.789f)
        val detections = (0..2).map { index ->
            val frame = loadFrame("reward-reference-$index")
            val detection = assertNotNullAndReturn(analyzer.analyze(frame))
            assertTrue("layout $index confidence=${detection.confidence}", detection.confidence >= 0.80f)
            assertTrue("layout $index x=${detection.continuePoint.x}", detection.continuePoint.x in 0.45f..0.55f)
            assertTrue("layout $index y=${detection.continuePoint.y}", abs(detection.continuePoint.y - expectedButtonCenterY[index]) <= 0.015f)
            detection
        }
        assertTrue(detections.map { (it.continuePoint.y * 1_000f).toInt() }.distinct().size == 3)
    }

    @Test
    fun minimapDoorAndWorldChestFramesAreHardNegativesForChestLootModal() {
        val negatives = buildList {
            addAll((0..12).map { "minimap-reference-$it" })
            addAll((0..6).map { "door-reference-$it" })
            addAll((0..2).map { "chest-reference-$it" })
        }
        for (stem in negatives) {
            assertNull("$stem must not be recognized as a chest-loot modal", analyzer.analyze(loadFrame(stem)))
        }
    }

    @Test
    fun chestLootModalFlowsThroughExistingRecognizerAndPolicyAsContinueOnly() = kotlinx.coroutines.runBlocking {
        val observation = DungeonScreenRecognizer().recognize(loadFrame("reward-reference-1"))
        assertTrue(observation.state == GameState.CHEST_REWARD)
        assertTrue(observation.navigationProposal == null)
        assertTrue(observation.targets.size == 1)
        assertTrue(observation.targets.single().kind == GameTarget.REWARD_CONTINUE)
        val command = GameAutomationPolicy().decide(observation)
        assertTrue("reward target confidence=${observation.targets.single().confidence}; policy command=$command", command is BotCommand.Tap)
        command as BotCommand.Tap
        assertTrue(command.target == GameTarget.REWARD_CONTINUE)
        assertTrue(command.expectedState == GameState.FLOOR_MAP)
        assertTrue(command.point == observation.targets.single().point)
    }

    private fun assertNotNullAndReturn(detection: TreasureRewardDetection?): TreasureRewardDetection {
        assertNotNull("expected a reward modal detection", detection)
        return detection!!
    }

    private fun loadFrame(stem: String): ScreenFrame {
        val encoded = requireNotNull(javaClass.getResourceAsStream("/$stem.rgba.gz.b64")) {
            "Missing generated fixture $stem"
        }.bufferedReader().use { it.readText() }
        return DataInputStream(GZIPInputStream(ByteArrayInputStream(Base64.getDecoder().decode(encoded)))).use { data ->
            val width = data.readInt()
            val height = data.readInt()
            val left = data.readInt()
            val top = data.readInt()
            val cropWidth = data.readInt()
            val cropHeight = data.readInt()
            val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
            for (offset in 3 until pixels.size step ScreenFrame.BYTES_PER_PIXEL) pixels[offset] = 0xFF.toByte()
            for (y in 0 until cropHeight) for (x in 0 until cropWidth) {
                val offset = ((top + y) * width + left + x) * ScreenFrame.BYTES_PER_PIXEL
                pixels[offset] = data.readUnsignedByte().toByte()
                pixels[offset + 1] = data.readUnsignedByte().toByte()
                pixels[offset + 2] = data.readUnsignedByte().toByte()
                pixels[offset + 3] = data.readUnsignedByte().toByte()
            }
            ScreenFrame(width, height, 10_000L, pixels)
        }
    }
}
