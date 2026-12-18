package com.nonamebelow.bot.platform

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GitHubDiagnosticsUploadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val runId = inputData.getString(KEY_RUN_ID)
            ?.takeIf { it.matches(RUN_ID_PATTERN) } ?: return Result.failure()
        val pendingDirectory = File(applicationContext.filesDir, PENDING_DIRECTORY)
        val file = File(pendingDirectory, runId + ".jsonl")
        val canonicalDirectory = runCatching { pendingDirectory.canonicalFile }.getOrNull() ?: return Result.failure()
        val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: return Result.failure()
        if (!canonicalFile.path.startsWith(canonicalDirectory.path + File.separator) ||
            !canonicalFile.isFile || canonicalFile.length() !in 1..MAXIMUM_UPLOAD_BYTES
        ) return Result.failure()

        val token = GitHubTokenStore(applicationContext).readToken() ?: return Result.failure()
        return try {
            withContext(Dispatchers.IO) {
                GitHubDiagnosticsUploader().upload(canonicalFile, runId, token)
            }
            GitHubUploadStatusStore(applicationContext).markUploaded(runId)
            canonicalFile.delete()
            Result.success()
        } catch (failure: GitHubUploadException) {
            if (failure.retryable) Result.retry() else Result.failure()
        } catch (_: IOException) {
            Result.retry()
        } catch (_: Exception) {
            Result.failure()
        }
    }

    companion object {
        const val KEY_RUN_ID = "run_id"
        private const val PENDING_DIRECTORY = "diagnostics/pending"
        private const val MAXIMUM_UPLOAD_BYTES = 1024L * 1024L
        private val RUN_ID_PATTERN = Regex("[A-Za-z0-9-]{1,64}")
    }
}
