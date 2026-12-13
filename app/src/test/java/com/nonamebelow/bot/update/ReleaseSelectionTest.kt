package com.nonamebelow.bot.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseSelectionTest {
    private fun release(
        build: Long,
        prerelease: Boolean = true,
        draft: Boolean = false,
        apk: String? = "app-debug.apk",
        digest: String? = "sha256:" + "a".repeat(64),
    ) = ReleaseAsset(
        tagName = "ci-build-$build-1",
        prerelease = prerelease,
        draft = draft,
        apkAssetName = apk,
        sha256 = digest,
        buildNumber = build,
    )

    @Test
    fun selectsNewestEligiblePrereleaseAboveInstalledVersion() {
        val selected = selectNewestRelease(
            listOf(release(126), release(128), release(127)),
            installedVersionCode = 127,
        )
        assertEquals(128L, selected?.buildNumber)
    }

    @Test
    fun ignoresDraftStableAndIncompleteReleases() {
        val selected = selectNewestRelease(
            listOf(
                release(140, draft = true),
                release(139, prerelease = false),
                release(138, apk = null),
                release(137, digest = null),
                release(136),
            ),
            installedVersionCode = 135,
        )
        assertEquals(136L, selected?.buildNumber)
    }

    @Test
    fun returnsNullWhenNoNewerBuildExists() {
        assertNull(selectNewestRelease(listOf(release(127), release(126)), installedVersionCode = 127))
    }

    @Test
    fun rejectsMalformedDigest() {
        assertNull(selectNewestRelease(listOf(release(129, digest = "sha256:xyz")), installedVersionCode = 127))
    }
}
