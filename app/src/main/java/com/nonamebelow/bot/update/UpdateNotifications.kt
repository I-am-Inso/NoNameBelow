package com.nonamebelow.bot.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.nonamebelow.bot.MainActivity

object UpdateNotifications {
    private const val CHANNEL_ID = "app_updates"
    private const val NOTIFICATION_ID = 7301

    fun showUpdateReady(context: Context) {
        ensureChannel(context)
        val openApp = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        notifySafely(
            context,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Доступно обновление No Name Below Bot")
                .setContentText("Новая версия скачана. Открой приложение, чтобы установить её.")
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build(),
        )
    }

    fun showInstallConfirmation(context: Context, confirmationIntent: Intent) {
        ensureChannel(context)
        val pending = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID + 1,
            confirmationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        notifySafely(
            context,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Подтверди установку обновления")
                .setContentText("Android ожидает твоего подтверждения.")
                .setContentIntent(pending)
                .addAction(android.R.drawable.stat_sys_download_done, "Продолжить", pending)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun showInstalling(context: Context) {
        ensureChannel(context)
        notifySafely(
            context,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Устанавливаю обновление No Name Below Bot")
                .setContentText("Android выполняет обновление приложения.")
                .setAutoCancel(true)
                .build(),
        )
    }

    fun showInstalled(context: Context) {
        ensureChannel(context)
        notifySafely(
            context,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("No Name Below Bot обновлён")
                .setContentText("Установка новой версии завершена.")
                .setAutoCancel(true)
                .build(),
        )
    }

    fun showInstallFailure(context: Context, message: String) {
        ensureChannel(context)
        notifySafely(
            context,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Не удалось установить обновление")
                .setContentText(message.take(160))
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Обновления приложения",
                NotificationManager.IMPORTANCE_DEFAULT,
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notifySafely(context: Context, notification: android.app.Notification) {
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }
}
