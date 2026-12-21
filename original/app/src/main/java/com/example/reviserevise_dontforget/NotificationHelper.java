package com.example.reviserevise_dontforget;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.os.Build;
import androidx.core.app.NotificationCompat;

import java.util.ArrayList;

public class NotificationHelper {
    private static final String CHANNEL_ID = "revision_channel";
    private static final String CHANNEL_NAME = "Revision Reminders";
    private static final int NOTIFICATION_ID = 1001;

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Reminders for daily revisions");
            channel.enableVibration(true);
            channel.enableLights(true);
            
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    public static void showRevisionNotification(Context context, String title, String content, ArrayList<String> topicIds) {
        Intent intent = new Intent(context, MainActivity1.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title != null ? title : "Time to Revise!")
                .setContentText(content != null ? content : "Review your topics today")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        // Fetch titles for the bullet list
        if (topicIds != null && !topicIds.isEmpty()) {
            AddAndRetrieveTopic db = new AddAndRetrieveTopic(context);
            Cursor cursor = db.retrieveTopicTitle(topicIds);
            StringBuilder bulletList = new StringBuilder();
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    bulletList.append("â€¢ ").append(cursor.getString(1)).append("\n");
                }
                cursor.close();
            }
            if (bulletList.length() > 0) {
                builder.setStyle(new NotificationCompat.BigTextStyle()
                        .setBigContentTitle(title)
                        .bigText("Topics to review:\n" + bulletList.toString()));
            }
        }

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, builder.build());
        }
    }

    public static void clearNotifications(Context context) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancelAll();
        }
    }
}
