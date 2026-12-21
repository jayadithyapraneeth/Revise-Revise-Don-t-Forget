package com.example.reviserevise_dontforget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.util.Log;

import java.util.ArrayList;

public class DailyUpdateReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        Log.d("DailyUpdateReceiver", "Received action: " + action);

        AddAndRetrieveTopic db = new AddAndRetrieveTopic(context);
        
        // Get today's regular topics first
        ArrayList<String> allDueIds = db.getRevisionTodayTopicIds();
        
        // Then handle missed topics from yesterday
        ArrayList<String> pendingTopics = db.updateScheduleIfNotCovered();
        if (pendingTopics != null) {
            for (String id : pendingTopics) {
                if (!allDueIds.contains(id)) allDueIds.add(id);
            }
        }

        if (!allDueIds.isEmpty()) {
            StringBuilder pendingText = new StringBuilder();
            Cursor cursor = db.retrieveTopicTitle(allDueIds);
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    pendingText.append("â€¢ ").append(cursor.getString(1)).append("\n");
                }
                cursor.close();
            }
            
            String content = pendingText.length() > 0 ? "You have topics to revise:\n" + pendingText.toString() : "Time to review your topics!";
            NotificationHelper.createNotificationChannel(context);
            NotificationHelper.showRevisionNotification(context, "Time to Revise!", content, allDueIds);
        }

        AlarmScheduler.scheduleDailyAlarm(context);
        AppWidgetProvider.refreshWidget(context);
    }
}

