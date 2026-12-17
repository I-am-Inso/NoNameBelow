package com.nonamebelow.bot.platform

/** Dependency-free executable contract tests; JUnit tests mirror these cases for Gradle. */
object PlatformContractTest {
    @JvmStatic
    fun main(args: Array<String>) {
        val valid = ScreenFrame(width = 2, height = 1, capturedAtMillis = 10L, pixels = ByteArray(8))
        check(valid.width == 2 && valid.height == 1)

        expectFailure<IllegalArgumentException> {
            ScreenFrame(width = 0, height = 1, capturedAtMillis = 10L, pixels = ByteArray(0))
        }
        expectFailure<IllegalArgumentException> {
            ScreenFrame(width = 2, height = 1, capturedAtMillis = 10L, pixels = ByteArray(7))
        }
        expectFailure<IllegalArgumentException> {
            ScreenFrame(width = 1, height = 0, capturedAtMillis = 10L, pixels = ByteArray(0))
        }
        expectFailure<IllegalArgumentException> {
            ScreenFrame(width = 50_000, height = 50_000, capturedAtMillis = 10L, pixels = ByteArray(0))
        }
        expectFailure<IllegalArgumentException> {
            ScreenFrame(width = 1, height = 1, capturedAtMillis = -1L, pixels = ByteArray(4))
        }

        check(NormalizedPoint(0f, 0f) == NormalizedPoint(0f, 0f))
        check(NormalizedPoint(0.5f, 0.5f).x == 0.5f)
        check(NormalizedPoint(1f, 1f).y == 1f)
        expectFailure<IllegalArgumentException> { NormalizedPoint(-0.001f, 0.5f) }
        expectFailure<IllegalArgumentException> { NormalizedPoint(0.5f, 1.001f) }
        expectFailure<IllegalArgumentException> { NormalizedPoint(Float.NaN, 0.5f) }
        expectFailure<IllegalArgumentException> { NormalizedPoint(Float.POSITIVE_INFINITY, 0.5f) }

        println("PlatformContractTest: 13 checks passed")
    }

    private inline fun <reified T : Throwable> expectFailure(block: () -> Unit) {
        try {
            block()
        } catch (error: Throwable) {
            check(error is T) { "Expected ${T::class.simpleName}, got ${error::class.simpleName}" }
            return
        }
        error("Expected ${T::class.simpleName}, but no exception was thrown")
    }
}
