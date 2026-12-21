package com.example.reviserevise_dontforget;

import static android.view.View.TEXT_ALIGNMENT_TEXT_START;

import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

import android.view.LayoutInflater;
import android.util.TypedValue;

public class ManageTopics extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        
        setContentView(R.layout.manage_topics);
        
        View root = findViewById(R.id.manageTopicsRoot);
        View manageHeader = findViewById(R.id.manageHeaderTitle);
        View contentScroll = findViewById(R.id.contentScroll);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            
            if (manageHeader != null) {
                manageHeader.setPadding(
                    manageHeader.getPaddingLeft(),
                    systemBars.top + (int) (4 * getResources().getDisplayMetrics().density),
                    manageHeader.getPaddingRight(),
                    manageHeader.getPaddingBottom()
                );
            }

            if (contentScroll != null) {
                contentScroll.setPadding(
                    contentScroll.getPaddingLeft(),
                    0,
                    contentScroll.getPaddingRight(),
                    systemBars.bottom
                );
            }
            return insets;
        });

        loadAllTopics();
    }

    private void loadAllTopics() {
        AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
        Cursor cursor = db.fetchAllTopics();
        
        LinearLayout addedTodayLL = findViewById(R.id.addedtoday_LL);
        LinearLayout addedYesterdayLL = findViewById(R.id.addedyesterday_LL);
        LinearLayout lastAddedLL = findViewById(R.id.lastadded_LL);

        if (addedTodayLL == null || addedYesterdayLL == null || lastAddedLL == null) return;

        addedTodayLL.removeAllViews();
        addedYesterdayLL.removeAllViews();
        lastAddedLL.removeAllViews();

        if (cursor != null) {
            try {
                int dateIdx = cursor.getColumnIndexOrThrow("date");
                int titleIdx = cursor.getColumnIndexOrThrow("TopicTitle");
                int idIdx = cursor.getColumnIndexOrThrow("topicID");

                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
                String todayStr = sdf.format(new Date());
                
                Calendar cal = Calendar.getInstance();
                cal.add(Calendar.DATE, -1);
                String yesterdayStr = sdf.format(cal.getTime());

                String lastDateHeader = "";
                boolean hasToday = false, hasYesterday = false;
                LayoutInflater inflater = LayoutInflater.from(this);

                while (cursor.moveToNext()) {
                    String date = cursor.getString(dateIdx);
                    String title = cursor.getString(titleIdx);
                    String id = cursor.getString(idIdx);

                    View itemView;
                    if (todayStr.equals(date)) {
                        itemView = inflater.inflate(R.layout.topic, addedTodayLL, false);
                        addedTodayLL.addView(itemView);
                        hasToday = true;
                    } else if (yesterdayStr.equals(date)) {
                        itemView = inflater.inflate(R.layout.topic, addedYesterdayLL, false);
                        addedYesterdayLL.addView(itemView);
                        hasYesterday = true;
                    } else {
                        // Older than 2 days: group by date header
                        if (!date.equals(lastDateHeader)) {
                            lastDateHeader = date;
                            TextView header = new TextView(this);
                            header.setText(db.getDisplayDate(date));
                            header.setPadding(20, 32, 32, 16);
                            header.setTextSize(14);
                            header.setAllCaps(true);
                            header.setTextAlignment(TEXT_ALIGNMENT_TEXT_START);
                            header.setTypeface(null, Typeface.BOLD);
                            header.setTextColor(db.getThemeColor(this, com.google.android.material.R.attr.colorOnSurface));
                            //header.setAlpha();
                            lastAddedLL.addView(header);
                        }
                        itemView = inflater.inflate(R.layout.topic, lastAddedLL, false);
                        lastAddedLL.addView(itemView);
                    }

                    TextView titleTv = itemView.findViewById(R.id.topicTitle);
                    if (titleTv != null) {
                        titleTv.setText(title);
                    }
                    itemView.setOnClickListener(v -> {
                        Intent intent = new Intent(ManageTopics.this, EditTopic.class);
                        intent.putExtra("topicID", id);
                        startActivity(intent);
                    });
                }
                
                // Set visibility of headers and cards
                findViewById(R.id.addedtoday_label).setVisibility(hasToday ? View.VISIBLE : View.GONE);
                findViewById(R.id.addedtoday_card).setVisibility(hasToday ? View.VISIBLE : View.GONE);
                findViewById(R.id.addedyesterday_label).setVisibility(hasYesterday ? View.VISIBLE : View.GONE);
                findViewById(R.id.addedyesterday_card).setVisibility(hasYesterday ? View.VISIBLE : View.GONE);
                
                findViewById(R.id.lastadded_label).setVisibility(View.GONE);
                findViewById(R.id.lastadded_card).setElevation(0); 
                findViewById(R.id.lastadded_card).setBackgroundColor(Color.TRANSPARENT);

            } finally {
                cursor.close();
            }
        }
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        loadAllTopics();
    }
}
