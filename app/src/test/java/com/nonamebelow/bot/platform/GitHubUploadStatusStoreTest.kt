package com.nonamebelow.bot.platform

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUploadStatusStoreTest {
    @Test
    fun oldRunUploadCannotTurnTheNewCurrentRunGreen() {
        assertFalse(GitHubUploadStatusStore.isCurrentRunUploaded("new-run", setOf("old-run")))
    }

    @Test
    fun currentRunTurnsGreenOnlyWhenItsOwnIdIsConfirmedUploaded() {
        assertTrue(GitHubUploadStatusStore.isCurrentRunUploaded("current-run", setOf("current-run")))
        assertFalse(GitHubUploadStatusStore.isCurrentRunUploaded(null, setOf("current-run")))
    }
}
