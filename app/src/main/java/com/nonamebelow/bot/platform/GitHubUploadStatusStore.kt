package com.nonamebelow.bot.platform

import android.content.Context

class GitHubUploadStatusStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun startRun(runId: String) {
        require(runId.matches(RUN_ID_PATTERN))
        preferences.edit().putString(KEY_CURRENT_RUN_ID, runId).apply()
    }

    fun markUploaded(runId: String) {
        require(runId.matches(RUN_ID_PATTERN))
        val uploaded = preferences.getStringSet(KEY_UPLOADED_RUN_IDS, emptySet()).orEmpty().toMutableSet()
        uploaded.add(runId)
        preferences.edit().putStringSet(KEY_UPLOADED_RUN_IDS, uploaded).apply()
    }

    fun isUploaded(runId: String): Boolean =
        runId in preferences.getStringSet(KEY_UPLOADED_RUN_IDS, emptySet()).orEmpty()

    fun isCurrentRunUploaded(): Boolean = isCurrentRunUploaded(
        preferences.getString(KEY_CURRENT_RUN_ID, null),
        preferences.getStringSet(KEY_UPLOADED_RUN_IDS, emptySet()).orEmpty(),
    )

    companion object {
        private const val PREFERENCES_NAME = "github_diagnostics_status"
        private const val KEY_CURRENT_RUN_ID = "current_run_id"
        private const val KEY_UPLOADED_RUN_IDS = "uploaded_run_ids"
        private val RUN_ID_PATTERN = Regex("[A-Za-z0-9-]{1,64}")
        fun isCurrentRunUploaded(currentRunId: String?, uploadedRunIds: Set<String>): Boolean =
            currentRunId != null && currentRunId in uploadedRunIds
    }
}
