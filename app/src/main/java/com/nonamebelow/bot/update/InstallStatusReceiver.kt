package com.nonamebelow.bot.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmationIntent = getConfirmationIntent(intent)
                if (confirmationIntent != null) {
                    confirmationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmationIntent) }
                        .onFailure {
                            UpdateNotifications.showInstallConfirmation(context, confirmationIntent)
                        }
                } else {
                    UpdateNotifications.showInstallFailure(context, "Android запросил подтверждение установки")
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                UpdateRepository(context).pendingUpdateFile().delete()
                UpdateNotifications.showInstalled(context)
            }
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?: "Android отклонил установку обновления"
                UpdateNotifications.showInstallFailure(context, message)
            }
        }
    }

    private fun getConfirmationIntent(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.nonamebelow.bot.action.INSTALL_STATUS"
        const val EXTRA_SESSION_ID = "install_session_id"
    }
}
