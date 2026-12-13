package com.nonamebelow.bot.update

object ApkDigestValidator {
    const val MAX_APK_SIZE_BYTES: Long = 100L * 1024L * 1024L
    private val digestPattern = Regex("^[0-9a-fA-F]{64}$")

    fun isValidExpectedDigest(expected: String?): Boolean {
        val value = expected?.removePrefix("sha256:") ?: return false
        return digestPattern.matches(value)
    }

    fun matches(expected: String?, actualHex: String): Boolean {
        if (!isValidExpectedDigest(expected) || !digestPattern.matches(actualHex)) return false
        val normalized = expected!!.removePrefix("sha256:")
        return normalized.equals(actualHex, ignoreCase = true)
    }

    fun isAllowedSize(sizeBytes: Long): Boolean =
        sizeBytes in 1L..MAX_APK_SIZE_BYTES
}
