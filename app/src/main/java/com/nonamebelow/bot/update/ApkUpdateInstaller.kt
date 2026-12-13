package com.nonamebelow.bot.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.io.IOException

class ApkUpdateInstaller(private val context: Context) {
    fun install(file: File): InstallRequestResult {
        if (!file.isFile || file.length() <= 0L) {
            return InstallRequestResult.Failed("Файл обновления не найден")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return InstallRequestResult.PermissionRequired
        }

        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

        val sessionId = try {
            installer.createSession(params)
        } catch (error: Exception) {
            return InstallRequestResult.Failed(error.message ?: "Не удалось создать установочную сессию")
        }

        try {
            installer.openSession(sessionId).use { session ->
                FileInputStream(file).use { input ->
                    session.openWrite("base.apk", 0L, file.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                val statusIntent = Intent(context, InstallStatusReceiver::class.java)
                    .setAction(InstallStatusReceiver.ACTION_INSTALL_STATUS)
                    .putExtra(InstallStatusReceiver.EXTRA_SESSION_ID, sessionId)
                val pendingFlags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) android.app.PendingIntent.FLAG_MUTABLE else 0
                val statusPendingIntent = android.app.PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    statusIntent,
                    pendingFlags,
                )
                session.commit(statusPendingIntent.intentSender)
            }
            return InstallRequestResult.Started
        } catch (error: Exception) {
            runCatching { installer.abandonSession(sessionId) }
            return InstallRequestResult.Failed(error.message ?: "Не удалось передать APK установщику Android")
        }
    }
}

sealed interface InstallRequestResult {
    data object Started : InstallRequestResult
    data object PermissionRequired : InstallRequestResult
    data class Failed(val reason: String) : InstallRequestResult
}
