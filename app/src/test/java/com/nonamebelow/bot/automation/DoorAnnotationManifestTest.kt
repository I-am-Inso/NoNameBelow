package com.nonamebelow.bot.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DoorAnnotationManifestTest {
    @Test
    fun manifestCoversEveryDoorAndHardNegativeReferenceWithValidSourceCoordinates() {
        val resource = requireNotNull(javaClass.getResourceAsStream("/door-annotations-v1.tsv")) {
            "door-annotations-v1.tsv must be available on the JVM test classpath"
        }
        val lines = resource.bufferedReader().use { it.readLines() }.filter { it.isNotBlank() }
        assertTrue("manifest must contain a header and annotation rows", lines.size > 1)
        assertEquals(
            "frame_id\tsource_file\timage_index\twidth\theight\trole\tannotation_id\tlabel\tleft\ttop\tright\tbottom\tconfidence\tnotes",
            lines.first(),
        )

        val rows = lines.drop(1).mapIndexed { index, line ->
            val columns = line.split('\t')
            assertEquals("row ${index + 2} must have 14 columns", 14, columns.size)
            Annotation(
                frameId = columns[0],
                sourceFile = columns[1],
                imageIndex = columns[2].toInt(),
                width = columns[3].toInt(),
                height = columns[4].toInt(),
                role = columns[5],
                id = columns[6],
                label = columns[7],
                left = columns[8].toInt(),
                top = columns[9].toInt(),
                right = columns[10].toInt(),
                bottom = columns[11].toInt(),
                confidence = columns[12],
                notes = columns[13],
            )
        }

        assertEquals("all 14 original game screenshots must be represented", 14, rows.map { it.frameId }.distinct().size)
        assertEquals("source files must map one-to-one to frame IDs", 14, rows.map { it.sourceFile }.distinct().size)
        rows.forEach { row ->
            assertTrue("${row.id}: image index must be in the source list", row.imageIndex in 0..12)
            assertEquals(1220, row.width)
            assertEquals(2712, row.height)
            assertTrue("${row.id}: left/top must be non-negative", row.left >= 0 && row.top >= 0)
            assertTrue("${row.id}: box must have positive area", row.right > row.left && row.bottom > row.top)
            assertTrue("${row.id}: box must fit its source image", row.right <= row.width && row.bottom <= row.height)
            assertTrue("${row.id}: confidence provenance must be explicit", row.confidence in setOf("high", "medium", "coarse"))
        }

        val positives = rows.filter { it.label in setOf("CLOSED_DOOR", "KEY_LOCKED_DOOR", "OPEN_PASSAGE") }
        val negatives = rows.filter { it.label.endsWith("_NEGATIVE") || it.label == "LOCK_EMBLEM" }
        assertEquals("eight ordinary-door instances are expected, including two side doors and the bright variant", 8,
            positives.count { it.label == "CLOSED_DOOR" })
        assertEquals(1, positives.count { it.label == "KEY_LOCKED_DOOR" })
        assertEquals(1, positives.count { it.label == "OPEN_PASSAGE" })
        assertTrue("hard negatives must include chest and reward UI examples", negatives.count { it.label.endsWith("_NEGATIVE") } >= 6)

        val manifestTemplateIds = positives.map { it.id }.toSet()
        val generatedTemplateIds = DoorPassageTemplateBank.templates
            .map { it.id }.toSet()
        assertEquals("build-time templates must be generated from the reviewed annotations", manifestTemplateIds, generatedTemplateIds)
    }

    private data class Annotation(
        val frameId: String,
        val sourceFile: String,
        val imageIndex: Int,
        val width: Int,
        val height: Int,
        val role: String,
        val id: String,
        val label: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val confidence: String,
        val notes: String,
    )
}
