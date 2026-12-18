package com.nonamebelow.bot.platform

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.io.File
import java.util.concurrent.TimeUnit

object GitHubDiagnosticsUploadScheduler {
    private const val UNIQUE_WORK_PREFIX = "github-diagnostics-run-"

    fun enqueue(context: Context, runId: String) {
        if (!runId.matches(RUN_ID_PATTERN) || !GitHubTokenStore(context).hasToken()) return
        val request = OneTimeWorkRequestBuilder<GitHubDiagnosticsUploadWorker>()
            .setInputData(workDataOf(GitHubDiagnosticsUploadWorker.KEY_RUN_ID to runId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_PREFIX + runId, ExistingWorkPolicy.KEEP, request)
    }

    fun enqueuePending(context: Context) {
        if (!GitHubTokenStore(context).hasToken()) return
        val pendingDirectory = File(context.applicationContext.filesDir, PENDING_DIRECTORY)
        pendingDirectory.listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".jsonl") }
            .forEach { file ->
                val runId = file.name.removeSuffix(".jsonl")
                if (runId.matches(RUN_ID_PATTERN) && !GitHubUploadStatusStore(context).isUploaded(runId)) {
                    enqueue(context, runId)
                }
            }
    }

    private const val PENDING_DIRECTORY = "diagnostics/pending"
    private const val INITIAL_BACKOFF_SECONDS = 30L
    private val RUN_ID_PATTERN = Regex("[A-Za-z0-9-]{1,64}")
}
