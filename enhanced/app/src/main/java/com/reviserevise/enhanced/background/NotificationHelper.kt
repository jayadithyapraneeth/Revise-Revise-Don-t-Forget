package com.reviserevise.enhanced.background

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.reviserevise.enhanced.MainActivity
import com.reviserevise.enhanced.R

/**
 * Uses dedicated, consistent notification channels:
 * - "revision_reminders" for daily spaced-repetition digests
 * - "model_downloads" for foreground on-device GGUF model downloads
 */
object NotificationHelper {
    const val CHANNEL_ID = "revision_reminders"
    const val MODEL_CHANNEL_ID = "model_downloads"
    private const val NOTIFICATION_ID = 2001

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val reminderChannel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_description)
            }
            val downloadChannel = NotificationChannel(
                MODEL_CHANNEL_ID,
                "Model Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress while downloading an optional local AI model."
            }
            manager.createNotificationChannel(reminderChannel)
            manager.createNotificationChannel(downloadChannel)
        }
    }

    fun buildModelDownloadNotification(
        context: Context,
        title: String,
        progressPercent: Int,
        indeterminate: Boolean = false
    ): Notification {
        val builder = NotificationCompat.Builder(context, MODEL_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(if (indeterminate) "Preparing download..." else "$progressPercent% downloaded")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPercent.coerceIn(0, 100), indeterminate)
        return builder.build()
    }

    fun showDailyDigest(context: Context, dueCount: Int, overdueCount: Int, titles: List<String>): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val summary = buildString {
            val overdueLabel = if (overdueCount == 1) "1 overdue revision" else "$overdueCount overdue revisions"
            val dueLabel = if (dueCount == 1) "1 topic due today" else "$dueCount topics due today"
            if (overdueCount > 0 && dueCount > 0) append("$overdueLabel and $dueLabel")
            else if (overdueCount > 0) append(overdueLabel)
            else append(dueLabel)
        }

        val bullets = titles.take(6).joinToString("\n") { "• $it" }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_revise)
            .setContentTitle("Time to revise")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (bullets.isNotEmpty()) "$summary\n\n$bullets" else summary))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }.isSuccess
    }
}
