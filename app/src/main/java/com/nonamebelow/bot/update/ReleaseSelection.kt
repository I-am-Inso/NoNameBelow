package com.nonamebelow.bot.update

data class ReleaseAsset(
    val tagName: String,
    val prerelease: Boolean,
    val draft: Boolean,
    val apkAssetName: String?,
    val sha256: String?,
    val buildNumber: Long,
    val assetApiUrl: String? = null,
)

fun selectNewestRelease(
    releases: List<ReleaseAsset>,
    installedVersionCode: Long,
): ReleaseAsset? = releases
    .asSequence()
    .filter { it.prerelease && !it.draft }
    .filter { it.apkAssetName == GitHubReleaseClient.APK_ASSET_NAME }
    .filter { ApkDigestValidator.isValidExpectedDigest(it.sha256) }
    .filter { it.buildNumber > installedVersionCode }
    .maxByOrNull { it.buildNumber }
