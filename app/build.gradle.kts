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
val generatedDungeonEntrySourceDir = layout.buildDirectory.dir("generated/source/dungeonEntryTemplates/main")
val generatedDungeonEntrySourceFile = generatedDungeonEntrySourceDir.map {
    it.file("com/nonamebelow/bot/automation/DungeonEntryTemplateBank.kt")
}
val generatedDungeonEntryTestResourcesDir = layout.buildDirectory.dir("generated/testResources/dungeonEntryReferences")

val generateDungeonEntryTemplates = tasks.register("generateDungeonEntryTemplates") {
    inputs.files(dungeonEntryReferenceFiles + dungeonMinimapReferenceFiles)
    outputs.file(generatedDungeonEntrySourceFile)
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
            ?.filter { it.name.startsWith("minimap-reference-") || it.name.startsWith("reward-reference-") }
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

    }
}

android.sourceSets.getByName("main").java.srcDir(generatedDungeonEntrySourceDir)
android.sourceSets.getByName("test").resources.srcDir(generatedDungeonEntryTestResourcesDir)
tasks.named("preBuild").configure {
    dependsOn(generateDungeonEntryTemplates, downloadRussianTesseractModel)
}
