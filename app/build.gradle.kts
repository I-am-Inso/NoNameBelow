import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.GZIPOutputStream
import javax.imageio.ImageIO

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.nonamebelow.bot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nonamebelow.bot"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-spike"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.tesseract4android)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
}


val RUSSIAN_MODEL_URL =
    "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/923915d4ced2a7235221788285785a29c4a42d4a/rus.traineddata"
val RUSSIAN_MODEL_GIT_BLOB_SHA1 = "b146cb2263acbc6383f8e92ea0ce759537687bb8"

val generatedTesseractAssetsDir = layout.buildDirectory.dir("generated/assets/tesseract")
val russianTesseractModel = generatedTesseractAssetsDir.map { it.file("tessdata/rus.traineddata") }
val downloadRussianTesseractModel = tasks.register("downloadRussianTesseractModel") {
    inputs.property("modelUrl", RUSSIAN_MODEL_URL)
    inputs.property("modelGitBlobSha1", RUSSIAN_MODEL_GIT_BLOB_SHA1)
    outputs.file(russianTesseractModel)

    doLast {
        val target = russianTesseractModel.get().asFile

        fun gitBlobSha1(file: File): String {
            val digest = MessageDigest.getInstance("SHA-1")
            digest.update("blob ${file.length()}\u0000".toByteArray(Charsets.UTF_8))
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }
        }

        if (target.isFile && gitBlobSha1(target) == RUSSIAN_MODEL_GIT_BLOB_SHA1) return@doLast

        target.parentFile.mkdirs()
        val temporary = File(target.parentFile, "rus.traineddata.part")
        val connection = URL(RUSSIAN_MODEL_URL).openConnection().apply {
            connectTimeout = 15_000
            readTimeout = 60_000
        }
        connection.getInputStream().use { input ->
            temporary.outputStream().use { output -> input.copyTo(output) }
        }
        val actualSha = gitBlobSha1(temporary)
        check(actualSha == RUSSIAN_MODEL_GIT_BLOB_SHA1) {
            "Russian Tesseract model checksum mismatch: expected $RUSSIAN_MODEL_GIT_BLOB_SHA1, got $actualSha"
        }
        if (target.exists()) check(target.delete()) { "Cannot replace old Russian Tesseract model" }
        check(temporary.renameTo(target)) { "Cannot install verified Russian Tesseract model" }
    }
}

android.sourceSets.getByName("main").assets.srcDir(generatedTesseractAssetsDir)

// Generate compact runtime templates from the original high-resolution references.
// Full JPEGs stay in docs/ and are never packaged into the APK.
val dungeonEntryReferenceFiles = listOf(
    rootProject.file("docs/assets/reference/Вход в подземелье.jpg"),
    rootProject.file("docs/assets/reference/Вход в подземелье 2.jpg"),
    rootProject.file("docs/assets/reference/Вход в подземелье 3 (закрыто).jpg"),
)

val dungeonMinimapReferenceFiles = listOf(
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, закрытая дверь (ключ не нужен) сверху.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, закрытая дверь (ключ не нужен) сверху 2.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, закрытая дверь (ключ не нужен) сверху 3.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, закрытая дверь (ключ не нужен) снизу.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, закрытая дверь (ключ не нужен) снизу 2.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, закрытые двери (ключ не нужен) справа и слева.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, закрытая дверь (нужен ключ) снизу.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, сундук сверху.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, сундук слева.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, сундук справа.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/Окно сундука (сокровище) с 1 вещью.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/окно сундука (сокровище) с 2 вещами.jpg"),
    rootProject.file("docs/research/dungeon-screenshots/Окно сундука (сокровище) с 3 вещами.jpg"),
)
val doorAppearanceReferenceFiles = listOf(
    rootProject.file("docs/research/dungeon-screenshots/в подземелье, закрытая дверь (ключ не нужен) справа ярко.jpg"),
)
val generatedDungeonEntrySourceDir = layout.buildDirectory.dir("generated/source/dungeonEntryTemplates/main")
val generatedDungeonEntrySourceFile = generatedDungeonEntrySourceDir.map {
    it.file("com/nonamebelow/bot/automation/DungeonEntryTemplateBank.kt")
}
val generatedDoorPassageSourceFile = generatedDungeonEntrySourceDir.map {
    it.file("com/nonamebelow/bot/automation/DoorPassageTemplateBank.kt")
}
val generatedChestSourceFile = generatedDungeonEntrySourceDir.map {
    it.file("com/nonamebelow/bot/automation/ChestTemplateBank.kt")
}
val generatedTreasureRewardSourceFile = generatedDungeonEntrySourceDir.map {
    it.file("com/nonamebelow/bot/automation/TreasureRewardTemplateBank.kt")
}
val generatedDungeonEntryTestResourcesDir = layout.buildDirectory.dir("generated/testResources/dungeonEntryReferences")

val generateDungeonEntryTemplates = tasks.register("generateDungeonEntryTemplates") {
    val doorAnnotationManifestFile = rootProject.file("docs/research/dungeon-screenshots/door-annotations-v1.tsv")
    inputs.files(dungeonEntryReferenceFiles + dungeonMinimapReferenceFiles + doorAppearanceReferenceFiles + doorAnnotationManifestFile)
    outputs.file(generatedDungeonEntrySourceFile)
    outputs.file(generatedDoorPassageSourceFile)
    outputs.file(generatedChestSourceFile)
    outputs.file(generatedTreasureRewardSourceFile)
    outputs.dir(generatedDungeonEntryTestResourcesDir)

    doLast {
        val images = dungeonEntryReferenceFiles.map { file ->
            check(file.isFile) { "Missing dungeon-entry reference screenshot: ${file.path}" }
            val image = ImageIO.read(file)
                ?: error("Unsupported or unreadable dungeon-entry reference: ${file.path}")
            require(image.width == 1220 && image.height == 2712) {
                "Unexpected reference dimensions for ${file.name}: ${image.width}x${image.height}"
            }
            image
        }

        // Normalized ROIs; no phone model, display density or physical screen size is assumed.
        val panelRoi = floatArrayOf(15f / 691f, 250f / 1536f, 676f / 691f, 315f / 1536f)
        val descendRoi = floatArrayOf(78f / 691f, 1400f / 1536f, 616f / 691f, 1458f / 1536f)
        val backRoi = floatArrayOf(78f / 691f, 1460f / 1536f, 616f / 691f, 1515f / 1536f)

        fun sample(image: java.awt.image.BufferedImage, roi: FloatArray): ByteArray {
            val left = (image.width * roi[0]).toInt().coerceIn(0, image.width - 1)
            val top = (image.height * roi[1]).toInt().coerceIn(0, image.height - 1)
            val right = (image.width * roi[2]).toInt().coerceIn(left + 1, image.width)
            val bottom = (image.height * roi[3]).toInt().coerceIn(top + 1, image.height)
            return ByteArray(512) { index ->
                val row = index / 64
                val column = index % 64
                val y = (top + (row + 0.5f) * (bottom - top) / 8).toInt().coerceIn(top, bottom - 1)
                val x = (left + (column + 0.5f) * (right - left) / 64).toInt().coerceIn(left, right - 1)
                val rgb = image.getRGB(x, y)
                val red = (rgb ushr 16) and 0xFF
                val green = (rgb ushr 8) and 0xFF
                val blue = rgb and 0xFF
                ((red * 299 + green * 587 + blue * 114) / 1000).toByte()
            }
        }

        val openPanel = listOf(sample(images[0], panelRoi), sample(images[1], panelRoi))
        val lockedPanel = listOf(sample(images[2], panelRoi))
        val openDescend = listOf(sample(images[0], descendRoi), sample(images[1], descendRoi))
        val lockedDescend = listOf(sample(images[2], descendRoi))
        val backButtons = images.map { sample(it, backRoi) }

        fun appendTemplates(source: StringBuilder, name: String, values: List<ByteArray>) {
            source.appendLine("    val $name: List<ByteArray> = listOf(")
            values.forEach { value ->
                source.appendLine("        decode(\"${Base64.getEncoder().encodeToString(value)}\"),")
            }
            source.appendLine("    )")
        }

        val source = StringBuilder()
        source.appendLine("package com.nonamebelow.bot.automation")
        source.appendLine()
        source.appendLine("import java.util.Base64")
        source.appendLine()
        source.appendLine("/** Generated from docs/assets/reference; do not edit by hand. */")
        source.appendLine("internal object DungeonEntryTemplateBank {")
        source.appendLine("    const val SOURCE_WIDTH = 1220")
        source.appendLine("    const val SOURCE_HEIGHT = 2712")
        source.appendLine("    const val SOURCE_IMAGE_COUNT = 3")
        source.appendLine("    private fun decode(value: String): ByteArray = Base64.getDecoder().decode(value)")
        source.appendLine()
        appendTemplates(source, "openPanel", openPanel)
        source.appendLine()
        appendTemplates(source, "lockedPanel", lockedPanel)
        source.appendLine()
        appendTemplates(source, "openDescend", openDescend)
        source.appendLine()
        appendTemplates(source, "lockedDescend", lockedDescend)
        source.appendLine()
        appendTemplates(source, "backButtons", backButtons)
        source.appendLine("}")

        val output = generatedDungeonEntrySourceFile.get().asFile
        output.parentFile.mkdirs()
        output.writeText(source.toString())

        // Test-only fixtures are generated from the exact original JPEG pixels.
        // They are placed on the JVM unit-test classpath, never in the APK.
        val testResourcesDir = generatedDungeonEntryTestResourcesDir.get().asFile
        testResourcesDir.mkdirs()
        File(testResourcesDir, "door-annotations-v1.tsv").writeText(doorAnnotationManifestFile.readText())
        images.forEachIndexed { index, image ->
            val compressed = ByteArrayOutputStream()
            DataOutputStream(GZIPOutputStream(compressed)).use { data ->
                data.writeInt(image.width)
                data.writeInt(image.height)
                for (y in 0 until image.height) for (x in 0 until image.width) {
                    val argb = image.getRGB(x, y)
                    data.writeByte((argb ushr 16) and 0xFF)
                    data.writeByte((argb ushr 8) and 0xFF)
                    data.writeByte(argb and 0xFF)
                    data.writeByte((argb ushr 24) and 0xFF)
                }
            }
            File(testResourcesDir, "entry-reference-$index.rgba.gz.b64")
                .writeText(Base64.getEncoder().encodeToString(compressed.toByteArray()))
        }


        // Real minimap screenshots are reduced to their exact analyzer ROI and generated
        // as JVM test resources. Full-screen originals stay in docs/ and never enter the APK.
        val minimapImages = dungeonMinimapReferenceFiles.map { file ->
            check(file.isFile) { "Missing minimap reference screenshot: ${file.path}" }
            val image = ImageIO.read(file)
                ?: error("Unsupported or unreadable minimap reference: ${file.path}")
            require(image.width == 1220 && image.height == 2712) {
                "Unexpected minimap reference dimensions for ${file.name}: ${image.width}x${image.height}"
            }
            image
        }

        // Door/passage templates use the seven original door views plus separate
        // appearance variants. The door-only additions do not shift minimap/chest/reward indices.
        val doorAppearanceImages = doorAppearanceReferenceFiles.map { file ->
            check(file.isFile) { "Missing door appearance reference screenshot: ${file.path}" }
            val image = ImageIO.read(file)
                ?: error("Unsupported or unreadable door appearance reference: ${file.path}")
            require(image.width == 1220 && image.height == 2712) {
                "Unexpected door appearance reference dimensions for ${file.name}: ${image.width}x${image.height}"
            }
            image
        }
        val doorImages = minimapImages.take(7) + doorAppearanceImages

        // Coordinates are source-image pixels (1220x2712); originals remain in docs/.
        data class DoorTemplateSpec(
            val id: String,
            val imageIndex: Int,
            val state: String,
            val left: Int,
            val top: Int,
            val right: Int,
            val bottom: Int,
        )
        val annotationRows = doorAnnotationManifestFile.readLines().drop(1)
            .filter { it.isNotBlank() }
            .mapIndexed { index, line ->
                val columns = line.split('\t')
                require(columns.size == 14) {
                    "Door annotation row ${index + 2} must have 14 columns, got ${columns.size}"
                }
                columns
            }
        val doorTemplateSpecs = annotationRows
            .filter { it[5] == "template" && it[7] in setOf("CLOSED_DOOR", "KEY_LOCKED_DOOR", "OPEN_PASSAGE") }
            .map { columns ->
                DoorTemplateSpec(
                    id = columns[6],
                    imageIndex = columns[2].toInt(),
                    state = columns[7],
                    left = columns[8].toInt(),
                    top = columns[9].toInt(),
                    right = columns[10].toInt(),
                    bottom = columns[11].toInt(),
                )
            }
        require(doorTemplateSpecs.isNotEmpty()) { "Door annotation manifest has no template rows" }
        val descriptorWidth = 12
        val descriptorHeight = 18
        fun sampleDoorTemplate(image: java.awt.image.BufferedImage, spec: DoorTemplateSpec): Pair<ByteArray, Pair<Int, Int>> {
            require(spec.left >= 0 && spec.top >= 0 && spec.right <= image.width && spec.bottom <= image.height)
            require(spec.right > spec.left && spec.bottom > spec.top)
            // The key emblem is a small but safety-critical feature. Preserve twice as
            // many samples on each axis for the locked-door template only.
            val sampleWidth = if (spec.state == "KEY_LOCKED_DOOR") descriptorWidth * 2 else descriptorWidth
            val sampleHeight = if (spec.state == "KEY_LOCKED_DOOR") descriptorHeight * 2 else descriptorHeight
            val pixels = ByteArray(sampleWidth * sampleHeight) { index ->
                val row = index / sampleWidth
                val column = index % sampleWidth
                val x = (spec.left + (column + 0.5f) * (spec.right - spec.left) / sampleWidth)
                    .toInt().coerceIn(spec.left, spec.right - 1)
                val y = (spec.top + (row + 0.5f) * (spec.bottom - spec.top) / sampleHeight)
                    .toInt().coerceIn(spec.top, spec.bottom - 1)
                val rgb = image.getRGB(x, y)
                val red = (rgb ushr 16) and 0xFF
                val green = (rgb ushr 8) and 0xFF
                val blue = rgb and 0xFF
                ((red * 299 + green * 587 + blue * 114) / 1000).toByte()
            }
            return pixels to (sampleWidth to sampleHeight)
        }
        val doorSource = StringBuilder()
        doorSource.appendLine("package com.nonamebelow.bot.automation")
        doorSource.appendLine()
        doorSource.appendLine("import java.util.Base64")
        doorSource.appendLine()
        doorSource.appendLine("/** Generated from the real door/passage screenshots; do not edit by hand. */")
        doorSource.appendLine("internal object DoorPassageTemplateBank {")
        doorSource.appendLine("    val templates: List<DoorPassageTemplate> = listOf(")
        doorTemplateSpecs.forEach { spec ->
            val image = doorImages[spec.imageIndex]
            val (pixels, sampleSize) = sampleDoorTemplate(image, spec)
            val encoded = Base64.getEncoder().encodeToString(pixels)
            doorSource.appendLine(
                "        DoorPassageTemplate(\"" + spec.id + "\", DoorPassageState." + spec.state + ", " +
                    (spec.right - spec.left) + ", " + (spec.bottom - spec.top) +
                    ", decode(\"" + encoded + "\"), " + sampleSize.first + ", " + sampleSize.second + "),"
            )
        }
        doorSource.appendLine("    )")
        doorSource.appendLine("    private fun decode(value: String): ByteArray = Base64.getDecoder().decode(value)")
        doorSource.appendLine("}")
        val doorSourceFile = generatedDoorPassageSourceFile.get().asFile
        doorSourceFile.parentFile.mkdirs()
        doorSourceFile.writeText(doorSource.toString())

        // Three real world-chest references, each with its own manually reviewed object ROI.
        // ROIs include a small margin but exclude the player/minimap/HUD.
        data class ChestTemplateSpec(
            val id: String,
            val imageIndex: Int,
            val left: Int,
            val top: Int,
            val right: Int,
            val bottom: Int,
        )
        val chestTemplateSpecs = listOf(
            ChestTemplateSpec("chest-top", 7, 568, 982, 664, 1062),
            ChestTemplateSpec("chest-left", 8, 328, 1350, 416, 1430),
            ChestTemplateSpec("chest-right", 9, 824, 1350, 912, 1430),
        )
        val chestSource = StringBuilder()
        chestSource.appendLine("package com.nonamebelow.bot.automation")
        chestSource.appendLine()
        chestSource.appendLine("import java.util.Base64")
        chestSource.appendLine()
        chestSource.appendLine("/** Generated from the three real world-chest screenshots; do not edit by hand. */")
        chestSource.appendLine("internal object ChestTemplateBank {")
        chestSource.appendLine("    val templates: List<ChestTemplate> = listOf(")
        chestTemplateSpecs.forEach { spec ->
            val image = minimapImages[spec.imageIndex]
            require(spec.left >= 0 && spec.top >= 0 && spec.right <= image.width && spec.bottom <= image.height)
            val pixels = ByteArray(8 * 12) { index ->
                val row = index / 8
                val column = index % 8
                val x = (spec.left + (column + 0.5f) * (spec.right - spec.left) / 8)
                    .toInt().coerceIn(spec.left, spec.right - 1)
                val y = (spec.top + (row + 0.5f) * (spec.bottom - spec.top) / 12)
                    .toInt().coerceIn(spec.top, spec.bottom - 1)
                val rgb = image.getRGB(x, y)
                val red = (rgb ushr 16) and 0xFF
                val green = (rgb ushr 8) and 0xFF
                val blue = rgb and 0xFF
                ((red * 299 + green * 587 + blue * 114) / 1000).toByte()
            }
            val encoded = Base64.getEncoder().encodeToString(pixels)
            chestSource.appendLine(
                "        ChestTemplate(\"" + spec.id + "\", " +
                    (spec.right - spec.left) + ", " + (spec.bottom - spec.top) +
                    ", decode(\"" + encoded + "\")),"
            )
        }
        chestSource.appendLine("    )")
        chestSource.appendLine("    private fun decode(value: String): ByteArray = Base64.getDecoder().decode(value)")
        chestSource.appendLine("}")
        val chestSourceFile = generatedChestSourceFile.get().asFile
        chestSourceFile.parentFile.mkdirs()
        chestSourceFile.writeText(chestSource.toString())

        // Reward modal anchors are sampled from each original 1/2/3-item screenshot.
        // The title and button are independent descriptors; runtime matching searches
        // around their layout-specific normalized bands and never taps a fixed coordinate.
        data class RewardTemplateSpec(
            val id: String,
            val imageIndex: Int,
            val titleCenterY: Float,
            val continueCenterY: Float,
        )
        val rewardSpecs = listOf(
            RewardTemplateSpec("one-item", 10, 0.307f, 0.728f),
            RewardTemplateSpec("two-items", 11, 0.278f, 0.758f),
            RewardTemplateSpec("three-items", 12, 0.249f, 0.789f),
        )
        fun sampleRewardAnchor(
            image: java.awt.image.BufferedImage,
            centerY: Float,
            widthFraction: Float,
            heightFraction: Float,
        ): ByteArray {
            val centerX = 0.5f
            val left = (image.width * (centerX - widthFraction / 2f)).toInt().coerceIn(0, image.width - 1)
            val top = (image.height * (centerY - heightFraction / 2f)).toInt().coerceIn(0, image.height - 1)
            val right = (image.width * (centerX + widthFraction / 2f)).toInt().coerceIn(left + 1, image.width)
            val bottom = (image.height * (centerY + heightFraction / 2f)).toInt().coerceIn(top + 1, image.height)
            return ByteArray(64 * 10) { index ->
                val row = index / 64
                val column = index % 64
                val x = (left + (column + 0.5f) * (right - left) / 64f).toInt().coerceIn(left, right - 1)
                val y = (top + (row + 0.5f) * (bottom - top) / 10f).toInt().coerceIn(top, bottom - 1)
                val rgb = image.getRGB(x, y)
                val red = (rgb ushr 16) and 0xFF
                val green = (rgb ushr 8) and 0xFF
                val blue = rgb and 0xFF
                ((red * 299 + green * 587 + blue * 114) / 1000).toByte()
            }
        }
        val rewardSource = StringBuilder()
        rewardSource.appendLine("package com.nonamebelow.bot.automation")
        rewardSource.appendLine()
        rewardSource.appendLine("import java.util.Base64")
        rewardSource.appendLine()
        rewardSource.appendLine("/** Generated from the three original reward screenshots; do not edit by hand. */")
        rewardSource.appendLine("internal object TreasureRewardTemplateBank {")
        rewardSource.appendLine("    val templates: List<TreasureRewardTemplate> = listOf(")
        rewardSpecs.forEach { spec ->
            val image = minimapImages[spec.imageIndex]
            val title = Base64.getEncoder().encodeToString(sampleRewardAnchor(image, spec.titleCenterY, 0.40f, 0.055f))
            val button = Base64.getEncoder().encodeToString(sampleRewardAnchor(image, spec.continueCenterY, 0.80f, 0.050f))
            rewardSource.appendLine(
                "        TreasureRewardTemplate(\"" + spec.id + "\", " + spec.titleCenterY + "f, " +
                    spec.continueCenterY + "f, decode(\"" + title + "\"), decode(\"" + button + "\")),"
            )
        }
        rewardSource.appendLine("    )")
        rewardSource.appendLine("    private fun decode(value: String): ByteArray = Base64.getDecoder().decode(value)")
        rewardSource.appendLine("}")
        val rewardSourceFile = generatedTreasureRewardSourceFile.get().asFile
        rewardSourceFile.parentFile.mkdirs()
        rewardSourceFile.writeText(rewardSource.toString())

        fun writeRgbaFixture(
            target: File,
            image: java.awt.image.BufferedImage,
            left: Int,
            top: Int,
            cropWidth: Int,
            cropHeight: Int,
        ) {
            val compressed = ByteArrayOutputStream()
            DataOutputStream(GZIPOutputStream(compressed)).use { data ->
                data.writeInt(image.width)
                data.writeInt(image.height)
                data.writeInt(left)
                data.writeInt(top)
                data.writeInt(cropWidth)
                data.writeInt(cropHeight)
                for (y in top until top + cropHeight) for (x in left until left + cropWidth) {
                    val argb = image.getRGB(x, y)
                    data.writeByte((argb ushr 16) and 0xFF)
                    data.writeByte((argb ushr 8) and 0xFF)
                    data.writeByte(argb and 0xFF)
                    data.writeByte((argb ushr 24) and 0xFF)
                }
            }
            target.writeText(Base64.getEncoder().encodeToString(compressed.toByteArray()))
        }

        testResourcesDir.listFiles()
            ?.filter {
                it.name.startsWith("minimap-reference-") ||
                    it.name.startsWith("reward-reference-") ||
                    it.name.startsWith("door-reference-") ||
                    it.name.startsWith("door-full-reference-") ||
                    it.name.startsWith("chest-reference-")
            }
            ?.forEach { check(it.delete()) { "Cannot replace stale test fixture: ${it.path}" } }

        minimapImages.forEachIndexed { index, image ->
            val left = (image.width * 0.049f).toInt().coerceIn(0, image.width - 1)
            val top = (image.height * 0.734f).toInt().coerceIn(0, image.height - 1)
            val right = (image.width * 0.246f).toInt().coerceIn(left + 1, image.width)
            val bottom = (image.height * 0.830f).toInt().coerceIn(top + 1, image.height)
            writeRgbaFixture(
                File(testResourcesDir, "minimap-reference-$index.rgba.gz.b64"),
                image,
                left,
                top,
                right - left,
                bottom - top,
            )
        }
        minimapImages.takeLast(3).forEachIndexed { index, image ->
            writeRgbaFixture(
                File(testResourcesDir, "reward-reference-$index.rgba.gz.b64"),
                image,
                0,
                0,
                image.width,
                image.height,
            )
        }

        // Door analyzer fixtures retain only the game-field ROI. The frame dimensions
        // and original offsets are preserved; the rest of the screen stays opaque black.
        doorImages.forEachIndexed { index, image ->
            val left = (image.width * 0.02f).toInt()
            val top = (image.height * 0.15f).toInt()
            val right = (image.width * 0.98f).toInt()
            val bottom = (image.height * 0.80f).toInt()
            writeRgbaFixture(
                File(testResourcesDir, "door-reference-$index.rgba.gz.b64"),
                image,
                left,
                top,
                right - left,
                bottom - top,
            )
        }
        // Three real chest frames are test-only game-field crops.
        minimapImages.subList(7, 10).forEachIndexed { index, image ->
            val left = (image.width * 0.02f).toInt()
            val top = (image.height * 0.15f).toInt()
            val right = (image.width * 0.98f).toInt()
            val bottom = (image.height * 0.80f).toInt()
            writeRgbaFixture(
                File(testResourcesDir, "chest-reference-$index.rgba.gz.b64"),
                image,
                left,
                top,
                right - left,
                bottom - top,
            )
        }

        // One full frame verifies recognizer handoff and absence of tap targets.
        writeRgbaFixture(
            File(testResourcesDir, "door-full-reference-0.rgba.gz.b64"),
            minimapImages[0],
            0,
            0,
            minimapImages[0].width,
            minimapImages[0].height,
        )

    }
}

android.sourceSets.getByName("main").java.srcDir(generatedDungeonEntrySourceDir)
android.sourceSets.getByName("test").resources.srcDir(generatedDungeonEntryTestResourcesDir)
tasks.named("preBuild").configure {
    dependsOn(generateDungeonEntryTemplates, downloadRussianTesseractModel)
}
