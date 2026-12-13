package com.nonamebelow.bot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectBaselineJUnitTest {
    @Test
    fun applicationIdentityAndSafetyDefaultsRemainStable() {
        assertEquals("com.nonamebelow.bot", AppConfiguration.applicationId)
        assertEquals(26, AppConfiguration.minimumSdk)
        assertTrue(AppConfiguration.featureFlags.isNotEmpty())
        assertTrue(AppConfiguration.featureFlags.values.none { it })
    }
}
