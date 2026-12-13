package com.nonamebelow.bot.update

import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONArray

class GitHubReleaseClient {
    fun listReleases(token: String): List<ReleaseAsset> {
        require(token.isNotBlank()) { "GitHub token is missing" }
        val connection = (URL(RELEASES_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", API_VERSION)
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("GitHub API returned HTTP $status")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(8_192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (result.length + count > MAX_RELEASE_JSON_CHARS) {
                        throw IOException("GitHub release response is too large")
                    }
                    result.append(buffer, 0, count)
                }
                result.toString()
            }
            val releases = JSONArray(body)
            return buildList {
                for (index in 0 until releases.length()) {
                    val release = releases.optJSONObject(index) ?: continue
                    val tag = release.optString("tag_name", "")
                    val buildNumber = parseBuildNumber(tag)
                    val assets = release.optJSONArray("assets") ?: continue
                    val apk = (0 until assets.length())
                        .mapNotNull { assets.optJSONObject(it) }
                        .firstOrNull { it.optString("name") == APK_ASSET_NAME }
                        ?: continue
                    add(
                        ReleaseAsset(
                            tagName = tag,
                            prerelease = release.optBoolean("prerelease", false),
                            draft = release.optBoolean("draft", false),
                            apkAssetName = apk.optString("name"),
                            sha256 = apk.optString("digest").takeUnless { it.isBlank() || it == "null" },
                            buildNumber = buildNumber,
                            assetApiUrl = apk.optString("url").takeUnless { it.isBlank() || it == "null" },
                        ),
                    )
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Downloads the private GitHub release asset and verifies its API-provided SHA-256 digest. */
    fun downloadAsset(asset: ReleaseAsset, token: String, destination: File): File {
        val apiUrl = asset.assetApiUrl ?: throw IOException("Release asset URL is missing")
        val initialUrl = URL(apiUrl)
        if (initialUrl.protocol != "https" || initialUrl.host != API_HOST ||
            !initialUrl.path.startsWith(RELEASE_ASSET_PATH_PREFIX)
        ) {
            throw IOException("Unexpected GitHub release asset URL")
        }
        if (!ApkDigestValidator.isValidExpectedDigest(asset.sha256)) {
            throw IOException("GitHub release does not provide a valid SHA-256 digest")
        }

        destination.parentFile?.mkdirs()
        val temporary = File(destination.parentFile, destination.name + ".part")
        temporary.delete()
        var currentUrl = initialUrl
        var redirects = 0
        try {
            while (true) {
                val connection = (currentUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", USER_AGENT)
                    // Never forward the private-repository token to GitHub's signed asset CDN.
                    if (currentUrl.protocol == "https" && currentUrl.host == API_HOST) {
                        setRequestProperty("Authorization", "Bearer $token")
                        setRequestProperty("X-GitHub-Api-Version", API_VERSION)
                    }
                }

                val status = connection.responseCode
                if (status in 300..399) {
                    if (++redirects > MAX_REDIRECTS) {
                        connection.disconnect()
                        throw IOException("Too many redirects while downloading APK")
                    }
                    val location = connection.getHeaderField("Location")
                    connection.disconnect()
                    if (location.isNullOrBlank()) throw IOException("GitHub asset redirect has no destination")
                    val nextUrl = URL(currentUrl, location)
                    if (nextUrl.protocol != "https") throw IOException("Refusing non-HTTPS APK redirect")
                    currentUrl = nextUrl
                    continue
                }

                if (status !in 200..299) {
                    connection.disconnect()
                    throw IOException("GitHub APK download returned HTTP $status")
                }

                try {
                    val declaredSize = connection.contentLengthLong
                    if (declaredSize > 0L && !ApkDigestValidator.isAllowedSize(declaredSize)) {
                        throw IOException("APK exceeds the 100 MiB safety limit")
                    }
                    val digest = MessageDigest.getInstance("SHA-256")
                    var totalBytes = 0L
                    BufferedInputStream(connection.inputStream).use { input ->
                        FileOutputStream(temporary).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                totalBytes += read
                                if (!ApkDigestValidator.isAllowedSize(totalBytes)) {
                                    throw IOException("APK exceeds the 100 MiB safety limit")
                                }
                                digest.update(buffer, 0, read)
                                output.write(buffer, 0, read)
                            }
                            output.fd.sync()
                        }
                    }
                    if (!ApkDigestValidator.isAllowedSize(totalBytes)) {
                        throw IOException("Downloaded APK has an invalid size")
                    }
                    val actualDigest = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                    if (!ApkDigestValidator.matches(asset.sha256, actualDigest)) {
                        throw IOException("APK SHA-256 verification failed")
                    }
                    if (destination.exists() && !destination.delete()) {
                        throw IOException("Cannot replace previous update file")
                    }
                    if (!temporary.renameTo(destination)) {
                        throw IOException("Cannot finalize downloaded APK")
                    }
                    return destination
                } finally {
                    connection.disconnect()
                }
            }
        } catch (error: Exception) {
            temporary.delete()
            throw error
        }
    }

    private fun parseBuildNumber(tag: String): Long {
        val match = BUILD_TAG.matchEntire(tag) ?: return 0L
        val runNumber = match.groupValues[1].toLongOrNull() ?: return 0L
        val attempt = match.groupValues[2].toLongOrNull() ?: return 0L
        return runNumber * VERSION_CODE_MULTIPLIER + attempt
    }

    companion object {
        const val APK_ASSET_NAME = "app-debug.apk"
        private const val API_HOST = "api.github.com"
        private const val RELEASES_URL = "https://api.github.com/repos/I-am-Inso/NoNameBelowBot/releases?per_page=30"
        private const val RELEASE_ASSET_PATH_PREFIX = "/repos/I-am-Inso/NoNameBelowBot/releases/assets/"
        private const val API_VERSION = "2022-11-28"
        private const val USER_AGENT = "NoNameBelowBot-Android-Updater"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 45_000
        private const val MAX_RELEASE_JSON_CHARS = 2_000_000
        private const val MAX_REDIRECTS = 5
        private const val VERSION_CODE_MULTIPLIER = 100L
        private val BUILD_TAG = Regex("^ci-build-(\\d+)-(\\d+)$")
    }
}
