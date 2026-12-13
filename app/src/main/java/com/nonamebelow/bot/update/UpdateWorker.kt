package com.nonamebelow.bot.update

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nonamebelow.bot.platform.BotControlRuntime
import com.nonamebelow.bot.platform.BotRunState
import com.nonamebelow.bot.platform.CaptureLifecycleState
import com.nonamebelow.bot.platform.CaptureServiceRuntime

class UpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val repository = UpdateRepository(applicationContext)
        if (!repository.isConfigured()) return Result.success()
        return try {
            val downloaded = repository.checkAndDownload()
            if (downloaded != null) {
                val appIsForeground = ProcessLifecycleOwner.get().lifecycle.currentState
                    .isAtLeast(Lifecycle.State.STARTED)
                val botIsIdle = BotControlRuntime.state.value == BotRunState.STOPPED &&
                    CaptureServiceRuntime.state.value != CaptureLifecycleState.CAPTURING

                if (!appIsForeground && botIsIdle) {
                    when (val install = ApkUpdateInstaller(applicationContext).install(downloaded)) {
                        InstallRequestResult.Started -> UpdateNotifications.showInstalling(applicationContext)
                        InstallRequestResult.PermissionRequired -> UpdateNotifications.showUpdateReady(applicationContext)
                        is InstallRequestResult.Failed -> UpdateNotifications.showInstallFailure(
                            applicationContext,
                            install.reason,
                        )
                    }
                } else {
                    UpdateNotifications.showUpdateReady(applicationContext)
                }
            }
            Result.success()
        } catch (error: UpdateRepository.SigningMismatchException) {
            UpdateNotifications.showInstallFailure(applicationContext, error.message ?: "Не совпадает подпись APK")
            Result.success()
        } catch (_: SecurityException) {
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        }
    }

    private companion object {
        const val MAX_RETRIES = 3
    }
}
