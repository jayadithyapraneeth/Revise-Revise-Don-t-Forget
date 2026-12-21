package com.example.reviserevise_dontforget;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.ArrayList;

public class UpdateWorker extends Worker {
    public UpdateWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
        Context thiscontext = context;
    }

    @NonNull
    @Override
    public Result doWork() {

        Context thiscontext = getApplicationContext();
        AddAndRetrieveTopic db = new AddAndRetrieveTopic(thiscontext);
        
        // 1. Identify topics due today BEFORE updating schedule
        Cursor todaystopicsCursor = db.getTodayTopics();
        int nooftodaystopics = todaystopicsCursor != null ? todaystopicsCursor.getCount() : 0;
        if (todaystopicsCursor != null) todaystopicsCursor.close();

        // 2. Update schedule for missed topics and get them
        ArrayList<String> pendingtopics = db.updateScheduleIfNotCovered();
        int noofpendingtopics = pendingtopics != null ? pendingtopics.size() : 0;

        String notificationtitle = "";
        String notificationtext = "";

        Intent maptotopics = null;

        if(nooftodaystopics > 0 || noofpendingtopics > 0){

            notificationtitle = "You need to REVISE today";

            if(noofpendingtopics > 0){
                notificationtext = "You have " + noofpendingtopics + " pending topics";
                if(nooftodaystopics > 0){
                    notificationtext += " and " + nooftodaystopics + " regular topics today";
                }
            }else if(nooftodaystopics > 0){
                notificationtext = "You have " + nooftodaystopics + " topics today";
            }

            maptotopics = new Intent(thiscontext,MainActivity1.class);

        }else{
            notificationtitle = "You are free today";//"You don't have any topics to revise today";
            notificationtext = "You can still revise your previous topics\n Click here";

            maptotopics = new Intent(thiscontext, ManageTopics.class);
        }

        PendingIntent topicsintent = PendingIntent.getActivity(thiscontext, 0, maptotopics, PendingIntent.FLAG_IMMUTABLE);




        NotificationManager manager = (NotificationManager) getApplicationContext().getSystemService(NotificationManager.class);
        String notificationchannelId = "REVISION-REMAINDER";

        System.out.println("Notification sent successfully 1");

        Notification notification = new NotificationCompat.Builder(getApplicationContext(), notificationchannelId)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(notificationtitle)
                .setContentText(notificationtext)
                .setContentIntent(topicsintent)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setAutoCancel(false)
                .setOngoing(true) // THIS can make it undismissable
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build();

        manager.notify(1, notification);
        System.out.println("Notification sent successfully 2");


        Intent intent = new Intent(getApplicationContext(), AppWidgetProvider.class);
        intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);//this action triggers the onUpdate() method, which will take care of updating the widget with current scheduled topics

        //fetching all the active instances of the widgets(there will be a single instance in most cases)
        int[] ids = AppWidgetManager.getInstance(getApplicationContext())
                .getAppWidgetIds(new ComponentName(getApplicationContext(), AppWidgetProvider.class));

        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);

        getApplicationContext().sendBroadcast(intent);//if there are no active widgets(ids = null), then the onUpdate() method won't be executed


        return Result.success();

       }
}
