package com.example.reviserevise_dontforget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.view.View;
import android.widget.RemoteViews;

import java.util.ArrayList;

public class AppWidgetProvider extends android.appwidget.AppWidgetProvider {
    private static final String ACTION_READ = "com.example.reviserevise.ACTION_READ";
    private static final String ACTION_NEXT = "com.example.reviserevise.ACTION_NEXT";
    private static final String ACTION_PREVIOUS = "com.example.reviserevise.ACTION_PREVIOUS";
    private static final String EXTRA_WIDGET_ID = "widget_id";
    private static final String EXTRA_TOPIC_INDEX = "topic_index";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int widgetId : appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        
        String action = intent.getAction();
        if (action == null) return;
        
        int widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1);
        int currentIndex = intent.getIntExtra(EXTRA_TOPIC_INDEX, -1);
        
        if (widgetId == -1) {
            // Fallback: update all widgets
            AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
            int[] widgetIds = appWidgetManager.getAppWidgetIds(new ComponentName(context, AppWidgetProvider.class));
            for (int id : widgetIds) {
                updateWidget(context, appWidgetManager, id);
            }
            return;
        }
        
        SharedPreferences prefs = context.getSharedPreferences("AppPrefs_" + widgetId, Context.MODE_PRIVATE);
        
        switch (action) {
            case ACTION_READ:
                // Open topic detail
                String topicId = prefs.getString("topic_" + currentIndex, null);
                if (topicId != null) {
                    Intent readIntent = new Intent(context, ReadTopic.class);
                    readIntent.putExtra("topicID", topicId);
                    readIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(readIntent);
                }
                break;
                
            case ACTION_NEXT:
                int maxIndex = prefs.getInt("max_index", 0);
                if (maxIndex > 0) {
                    int nextIndex = (currentIndex + 1) % maxIndex;
                    prefs.edit().putInt("current_index", nextIndex).apply();
                    updateWidget(context, AppWidgetManager.getInstance(context), widgetId);
                }
                break;
                
            case ACTION_PREVIOUS:
                int prevIndex = currentIndex - 1;
                int count = prefs.getInt("max_index", 0);
                if (count > 0) {
                    if (prevIndex < 0) {
                        prevIndex = count - 1;
                    }
                    prefs.edit().putInt("current_index", prevIndex).apply();
                    updateWidget(context, AppWidgetManager.getInstance(context), widgetId);
                }
                break;
        }
    }

    private static void updateWidget(Context context, AppWidgetManager appWidgetManager, int widgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.new_app_widget);
        SharedPreferences prefs = context.getSharedPreferences("AppPrefs_" + widgetId, Context.MODE_PRIVATE);
        
        // Get today's topics
        AddAndRetrieveTopic dbHelper = new AddAndRetrieveTopic(context);
        Cursor cursor = dbHelper.getTodayTopics();
        
        try {
            if (cursor != null && cursor.getCount() > 0) {
                // Store topic IDs for this widget
                SharedPreferences.Editor editor = prefs.edit();
                int count = 0;
                while (cursor.moveToNext()) {
                    editor.putString("topic_" + count, cursor.getString(0));
                    count++;
                }
                editor.putInt("max_index", count);
                
                // Get current index
                int currentIndex = prefs.getInt("current_index", 0);
                if (currentIndex >= count) {
                    currentIndex = 0;
                    editor.putInt("current_index", currentIndex);
                }
                editor.apply();
                
                // Get topic details
                String topicId = prefs.getString("topic_" + currentIndex, null);
                if (topicId != null) {
                    Cursor topicCursor = dbHelper.retrieveTopic(topicId);
                    if (topicCursor != null && topicCursor.moveToFirst()) {
                        views.setTextViewText(R.id.titleView, topicCursor.getString(1)); // Title
                        views.setTextViewText(R.id.bulletPointsView, topicCursor.getString(2)); // Bullet points
                        topicCursor.close();
                    }
                }
                
                // Add navigation buttons
                addClickIntent(context, views, R.id.nextTopic, ACTION_NEXT, widgetId, currentIndex);
                addClickIntent(context, views, R.id.previousTopic, ACTION_PREVIOUS, widgetId, currentIndex);
                addClickIntent(context, views, R.id.readButton, ACTION_READ, widgetId, currentIndex);
                
                // Update counter text
                views.setTextViewText(R.id.counterText, (currentIndex + 1) + "/" + count);
                views.setViewVisibility(R.id.counterText, View.VISIBLE);
                
            } else {
                // No topics for today
                views.setTextViewText(R.id.titleView, "No revisions today");
                views.setTextViewText(R.id.bulletPointsView, "Add new topics to revise");
                views.setViewVisibility(R.id.counterText, View.GONE);
            }
            
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (cursor != null) cursor.close();
        }
        
        // Update widget
        appWidgetManager.updateAppWidget(widgetId, views);
    }

    private static void addClickIntent(Context context, RemoteViews views, int viewId, String action, int widgetId, int currentIndex) {
        Intent intent = new Intent(context, AppWidgetProvider.class);
        intent.setAction(action);
        intent.putExtra(EXTRA_WIDGET_ID, widgetId);
        intent.putExtra(EXTRA_TOPIC_INDEX, currentIndex);
        
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, 
                widgetId + viewId, 
                intent, 
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );
        
        views.setOnClickPendingIntent(viewId, pendingIntent);
    }

    public static void refreshWidget(Context context) {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        ComponentName componentName = new ComponentName(context, AppWidgetProvider.class);
        int[] widgetIds = appWidgetManager.getAppWidgetIds(componentName);
        for (int widgetId : widgetIds) {
            updateWidget(context, appWidgetManager, widgetId);
        }
    }
}
