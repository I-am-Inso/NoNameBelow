package com.nonamebelow.bot.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkDigestValidatorTest {
    private val validDigest = "a".repeat(64)

    @Test
    fun acceptsExactSha256Digest() {
        assertTrue(ApkDigestValidator.matches("sha256:$validDigest", validDigest))
    }

    @Test
    fun rejectsMismatchedDigest() {
        assertFalse(ApkDigestValidator.matches("sha256:$validDigest", "b".repeat(64)))
    }

    @Test
    fun rejectsMissingOrMalformedDigest() {
        assertFalse(ApkDigestValidator.matches(null, validDigest))
        assertFalse(ApkDigestValidator.matches("md5:$validDigest", validDigest))
        assertFalse(ApkDigestValidator.matches("sha256:xyz", validDigest))
    }

    @Test
    fun acceptsOnlyPositiveApkSizesWithinLimit() {
        assertTrue(ApkDigestValidator.isAllowedSize(1L))
        assertTrue(ApkDigestValidator.isAllowedSize(100L * 1024L * 1024L))
        assertFalse(ApkDigestValidator.isAllowedSize(0L))
        assertFalse(ApkDigestValidator.isAllowedSize(-1L))
        assertFalse(ApkDigestValidator.isAllowedSize(100L * 1024L * 1024L + 1L))
    }
}
