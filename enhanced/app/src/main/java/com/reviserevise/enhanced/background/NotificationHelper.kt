package com.reviserevise.enhanced.background

import android.Manifest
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
 * Uses ONE consistent notification channel ("revision_reminders"), fixing the original MVP's
 * mismatched "revision_channel" vs "REVISION-REMAINDER" bug.
 */
object NotificationHelper {
    const val CHANNEL_ID = "revision_reminders"
    private const val NOTIFICATION_ID = 2001

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_description)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun showDailyDigest(context: Context, dueCount: Int, overdueCount: Int, titles: List<String>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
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
            if (overdueCount > 0 && dueCount > 0) append("$overdueCount overdue and $dueCount due today")
            else if (overdueCount > 0) append("$overdueCount overdue revision(s)")
            else append("$dueCount topic(s) due today")
        }

        val bullets = titles.take(6).joinToString("\n") { "• $it" }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle("Time to revise")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (bullets.isNotEmpty()) "$summary\n\n$bullets" else summary))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
