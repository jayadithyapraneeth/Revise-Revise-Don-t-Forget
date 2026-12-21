package com.example.reviserevise_dontforget;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

public class MainActivity1 extends AppCompatActivity {

    HashMap<String, Integer> todaystopics = new HashMap<>();
    int topicsaddedtoday = 0;

    private List<byte[]> newTopicImagesList = new ArrayList<>();
    private LinearLayout newTopicThumbnailsLayout;
    private AlertDialog currentSummaryDialog;
    private AlertDialog modelPromptDialog;

    private final BroadcastReceiver modelReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String status = intent.getStringExtra(GgufService.EXTRA_STATUS);
            String type = intent.getStringExtra(GgufService.EXTRA_TYPE);
            Log.d("MainActivity1", "Broadcast received: status=" + status + ", type=" + type);

            if ("STATUS_SUCCESS".equals(status)) {
                String summary = intent.getStringExtra(GgufService.EXTRA_OUTPUT_SUMMARY);
                if ("individual".equals(type)) {
                    if (currentSummaryDialog != null && currentSummaryDialog.isShowing()) {
                        TextView title = currentSummaryDialog.findViewById(R.id.cardTitle);
                        if (title != null) {
                            String titleText = title.getText().toString();
                            if (titleText.contains("New Topics")) showTodaySummary(true);
                            else if (titleText.contains("Revisions")) showTodaySummary(false);
                        }
                    }
                } else {
                    if (currentSummaryDialog != null && currentSummaryDialog.isShowing()) {
                        View dialogView = currentSummaryDialog.findViewById(R.id.ai_summary_card_root);
                        if (dialogView != null) {
                            updateSummaryCardUI(dialogView, summary, type);
                        }
                    }
                }
            } else if ("STATUS_THINKING".equals(status)) {
                if (currentSummaryDialog != null && currentSummaryDialog.isShowing()) {
                    TextView content = currentSummaryDialog.findViewById(R.id.summaryContent);
                    if (content != null) content.setText("AI is thinking...");
                }
            } else if ("ERROR_FILE_MISSING".equals(status)) {
                String topicId = intent.getStringExtra(GgufService.EXTRA_TOPIC_ID);
                if (topicId != null) {
                    new AddAndRetrieveTopic(MainActivity1.this).updateSummaryStatus(topicId, 3);
                }

                boolean isManual = intent.getBooleanExtra(GgufService.EXTRA_IS_MANUAL, true);
                if (isManual) {
                    if (modelPromptDialog == null || !modelPromptDialog.isShowing()) {
                        promptModelDownload();
                    }
                } else {
                    SharedPreferences prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
                    if (!prefs.getBoolean("has_seen_qwen_prompt_on_save", false)) {
                        promptModelDownload();
                        prefs.edit().putBoolean("has_seen_qwen_prompt_on_save", true).apply();
                    }
                }
            } else if (GgufService.ERROR_INFERENCE_TIMEOUT.equals(status)) {
                String topicId = intent.getStringExtra(GgufService.EXTRA_TOPIC_ID);
                if (topicId != null) {
                    new AddAndRetrieveTopic(MainActivity1.this).updateSummaryStatus(topicId, 3);
                }
                Toast.makeText(MainActivity1.this, "Summary generation timed out.", Toast.LENGTH_SHORT).show();
            } else if (status != null && status.startsWith("ERROR")) {
                String errorMsg = intent.getStringExtra(GgufService.EXTRA_ERROR_MESSAGE);
                Toast.makeText(MainActivity1.this, errorMsg != null ? status + ": " + errorMsg : status, Toast.LENGTH_SHORT).show();
            }
        }
    };

    private final ActivityResultLauncher<Intent> modelFilePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                    handleModelFilePick(result.getData().getData());
                }
            }
    );

    private final ActivityResultLauncher<Intent> imagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                    Uri imageUri = result.getData().getData();
                    try {
                        InputStream inputStream = getContentResolver().openInputStream(imageUri);
                        Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
                        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream);
                        byte[] newImgData = outputStream.toByteArray();
                        newTopicImagesList.add(newImgData);
                        refreshNewTopicThumbnails();
                    } catch (Exception e) {
                        Log.e("MainActivity1", "Error selecting image", e);
                    }
                }
            }
    );

    @Override
    public void onCreate(Bundle currentActivityInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(currentActivityInstanceState);
        
        try {
            setContentView(R.layout.homescreen);
            
            ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                // Add top padding for status bar to the first child
                View dashboard = findViewById(R.id.dashboardCard);
                if (dashboard != null) {
                    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) dashboard.getLayoutParams();
                    lp.topMargin = systemBars.top + (int) (4 * getResources().getDisplayMetrics().density); // Decreased space
                    dashboard.setLayoutParams(lp);
                }
                
                // Add bottom padding for navigation bar to the bottom card
                View manageCard = findViewById(R.id.manageTopicsCard);
                if (manageCard != null) {
                    manageCard.setPadding(
                        manageCard.getPaddingLeft(),
                        manageCard.getPaddingTop(),
                        manageCard.getPaddingRight(),
                        systemBars.bottom + (int) (12 * getResources().getDisplayMetrics().density)
                    );
                }
                return insets;
            });

            AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
            newTopicThumbnailsLayout = findViewById(R.id.newTopicThumbnails);
            MaterialButton addImageBtn = findViewById(R.id.addImageBtn);
            if (addImageBtn != null) {
                addImageBtn.setOnClickListener(v -> {
                    Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
                    imagePickerLauncher.launch(intent);
                });
            }

            MaterialSwitch insertionToggle = findViewById(R.id.newtopicinsertiontoggle);
            if (insertionToggle != null) {
                insertionToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    updateAddTopicSectionState(isChecked);
                });
                updateAddTopicSectionState(insertionToggle.isChecked());
            }

            FloatingActionButton fabAddedToday = findViewById(R.id.fab_ai_added_today);
            if (fabAddedToday != null) {
                fabAddedToday.setOnClickListener(v -> showTodaySummary(true));
            }

            FloatingActionButton fabRevisionToday = findViewById(R.id.fab_ai_revision_today);
            if (fabRevisionToday != null) {
                fabRevisionToday.setOnClickListener(v -> showTodaySummary(false));
            }

            NotificationHelper.createNotificationChannel(this);
            AlarmScheduler.scheduleDailyAlarm(this);

            if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU){
                if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED){
                    ActivityCompat.requestPermissions(this,new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
                }
            }

            DatabaseReference fireDBKey = FirebaseDatabase.getInstance("https://reviserevise-default-rtdb.asia-southeast1.firebasedatabase.app/").getReference("todayquote");
            TextView todayquoteDB = findViewById(R.id.d1);

            fireDBKey.addValueEventListener(new ValueEventListener() {
                @Override
                public void onDataChange(DataSnapshot dataSnapshot) {
                    String quote = dataSnapshot.getValue(String.class);
                    if (todayquoteDB != null) {
                        todayquoteDB.setText(quote != null ? quote : "Stay focused and revise!");
                    }
                }
                @Override
                public void onCancelled(DatabaseError error) {
                    Log.w("Firebase", "Failed to read quote.", error.toException());
                }
            });

            if (currentActivityInstanceState != null) {
                topicsaddedtoday = currentActivityInstanceState.getInt("topicsaddedtoday");
            }

            setupDashboard();
            loadRevisionList();
            cleanupLegacyModels();
            db.resetStaleGeneratingStatuses();

            SharedPreferences prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
            if (!prefs.getBoolean("summaries_cleared_v10", false)) {
                db.clearAllSummaries();
                File qwen = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf");
                if (qwen.exists()) qwen.delete();
                prefs.edit().putBoolean("summaries_cleared_v10", true).apply();
            }

        } catch (Exception e) {
            Log.e("MainActivity1", "Crash in onCreate", e);
            Toast.makeText(this, "Error starting app: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void cleanupLegacyModels() {
        String[] models = {"Llama-3.2-1B-Instruct-Q4_K_M.gguf", "Llama-3.2-3B-Instruct-Q4_K_M.gguf", "youlearn-1b-q4_k_m.gguf", "gemma-2-2b-it-q4_k_m.gguf"};
        for (String m : models) {
            File legacyModel = new File(getFilesDir(), m);
            if (legacyModel.exists()) legacyModel.delete();
        }
    }

    private void refreshNewTopicThumbnails() {
        if (newTopicThumbnailsLayout == null) return;
        newTopicThumbnailsLayout.removeAllViews();
        for (int i = 0; i < newTopicImagesList.size(); i++) {
            final int thumbnailIndex = i;
            View v = LayoutInflater.from(this).inflate(R.layout.item_image_thumbnail, newTopicThumbnailsLayout, false);
            ImageView iv = v.findViewById(R.id.thumbnailImage);
            ImageButton removeBtn = v.findViewById(R.id.removeImageButton);
            Bitmap bitmap = BitmapFactory.decodeByteArray(newTopicImagesList.get(i), 0, newTopicImagesList.get(i).length);
            if (bitmap != null) iv.setImageBitmap(bitmap);
            removeBtn.setOnClickListener(v1 -> {
                newTopicImagesList.remove(thumbnailIndex);
                refreshNewTopicThumbnails();
            });
            newTopicThumbnailsLayout.addView(v);
        }
    }

    private void setupDashboard() {
        AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
        topicsaddedtoday = db.topicsAddedToday();
        TextView tv = findViewById(R.id.d7);
        if (tv != null) tv.setText(String.valueOf(topicsaddedtoday));
        Cursor cursor = db.getDashboardContent();
        int todaystopicscount = 0;
        int pendingtopicscount = 0;
        todaystopics.clear();
        if (cursor != null) {
            int idIdx = cursor.getColumnIndex("topicID");
            int s1Idx = cursor.getColumnIndex("status1");
            int s2Idx = cursor.getColumnIndex("status2");
            int s3Idx = cursor.getColumnIndex("status3");
            int r1Idx = cursor.getColumnIndex("firstrevision");
            int r2Idx = cursor.getColumnIndex("secondrevision");
            int r3Idx = cursor.getColumnIndex("thirdrevision");
            String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Calendar.getInstance().getTime());
            while (cursor.moveToNext()) {
                String id = cursor.getString(idIdx);
                int s1 = cursor.getInt(s1Idx), s2 = cursor.getInt(s2Idx), s3 = cursor.getInt(s3Idx);
                boolean isDueToday = false;
                if (todayDate.equals(cursor.getString(r1Idx)) && s1 != 1) isDueToday = true;
                else if (todayDate.equals(cursor.getString(r2Idx)) && s2 != 1) isDueToday = true;
                else if (todayDate.equals(cursor.getString(r3Idx)) && s3 != 1) isDueToday = true;
                if (isDueToday) {
                    todaystopicscount++;
                    todaystopics.put(id, 0);
                } else if (s1 >= 2 || s2 >= 2 || s3 >= 2) {
                    pendingtopicscount++;
                    todaystopics.put(id, 2);
                }
            }
            cursor.close();
        }
        tv = findViewById(R.id.d5);
        if (tv != null) tv.setText(String.valueOf(todaystopicscount + pendingtopicscount));
        tv = findViewById(R.id.d6);
        if (tv != null) tv.setText(String.valueOf(pendingtopicscount));
    }

    private void loadRevisionList() {
        LinearLayout targetlayout = findViewById(R.id.currentrevisiontopics);
        TextView header = findViewById(R.id.e6);
        if (targetlayout == null) return;
        targetlayout.removeAllViews();
        AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
        ArrayList<String> topicIDs = new ArrayList<>(todaystopics.keySet());
        boolean allDone = !topicIDs.isEmpty();
        for (String id : topicIDs) {
            Integer status = todaystopics.get(id);
            if (status != null && status != 1) { allDone = false; break; }
        }
        db.setRevisionDoneStatus(allDone);
        if (header != null) {
            header.setText(allDone ? "Today's Revisions \u2705" : "Today's Revisions");
        }
        if (!topicIDs.isEmpty()) {
            Cursor todaystitles = db.retrieveTopicTitle(topicIDs);
            if (todaystitles != null) {
                LayoutInflater li = LayoutInflater.from(this);
                while (todaystitles.moveToNext()) {
                    final String id = todaystitles.getString(0);
                    final String titleStr = todaystitles.getString(1);
                    View cv = li.inflate(R.layout.revisiontopiclistcard, targetlayout, false);
                    TextView title = cv.findViewById(R.id.card2);
                    title.setText(titleStr);
                    CheckBox checkbox = cv.findViewById(R.id.card3);
                    Integer statusObj = todaystopics.get(id);
                    int status = (statusObj != null) ? statusObj : 0;
                    checkbox.setChecked(status == 1);
                    checkbox.setEnabled(status != 1);
                    checkbox.setOnClickListener(v -> {
                        if (markasread(id) == 1) {
                            checkbox.setChecked(true);
                            checkbox.setEnabled(false);
                            setupDashboard();
                            loadRevisionList();
                            AppWidgetProvider.refreshWidget(this);
                        }
                    });
                    cv.setOnClickListener(v -> readTopic(id, titleStr));
                    targetlayout.addView(cv);
                }
                todaystitles.close();
            }
        }
    }

    public void saveNewTopicContent(View view) {
        EditText titleInput = findViewById(R.id.titleinput);
        EditText bulletInput = findViewById(R.id.bulletpoints);
        String title = titleInput.getText().toString().trim();
        String bullets = bulletInput.getText().toString().trim();
        if (title.isEmpty() || bullets.isEmpty()) {
            Toast.makeText(this, "Title and points required", Toast.LENGTH_SHORT).show();
            return;
        }
        AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
        String topicId = db.insertNewTopic(title, bullets, newTopicImagesList);
        if (topicId != null) {
            titleInput.setText(""); bulletInput.setText("");
            newTopicImagesList.clear(); refreshNewTopicThumbnails();
            setupDashboard(); AppWidgetProvider.refreshWidget(this);
            Toast.makeText(this, "Topic saved", Toast.LENGTH_SHORT).show();
            MaterialSwitch insertionToggle = findViewById(R.id.newtopicinsertiontoggle);
            if (insertionToggle != null) { insertionToggle.setChecked(false); updateAddTopicSectionState(false); }
            SharedPreferences prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
            File qwen = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf");
            if (!qwen.exists() && !prefs.getBoolean("has_seen_qwen_prompt_on_save", false)) {
                promptModelDownload();
                prefs.edit().putBoolean("has_seen_qwen_prompt_on_save", true).apply();
            }
            triggerIndividualSummary(topicId, title, bullets);
        }
    }

    private void triggerIndividualSummary(String topicId, String title, String content) {
        new AddAndRetrieveTopic(this).updateSummaryStatus(topicId, 1);
        String prompt = "You are a summariser. Rewrite into:\n1. Summary (2-3 sentences)\n2. Assignments\n3. Pending Tasks\n4. Subjects\n\nNotes: " + title + ": " + content + "\n\nFormat:\n### Summary\n\n### Assignments\n\n### Pending Tasks\n\n### Subjects";
        Intent intent = new Intent(this, GgufService.class);
        intent.setAction(GgufService.ACTION_SUMMARIZE);
        intent.putExtra(GgufService.EXTRA_INPUT_TEXT, prompt);
        intent.putExtra(GgufService.EXTRA_TYPE, "individual");
        intent.putExtra(GgufService.EXTRA_TOPIC_ID, topicId);
        intent.putExtra(GgufService.EXTRA_IS_MANUAL, false);
        startService(intent);
    }

    private void updateAddTopicSectionState(boolean isEnabled) {
        View layout = findViewById(R.id.NewTopic);
        if (layout != null) {
            layout.setEnabled(isEnabled);
            layout.setAlpha(isEnabled ? 1.0f : 0.2f);
            View titleInput = findViewById(R.id.titleinput);
            if (titleInput != null) titleInput.setEnabled(isEnabled);
            View bulletPoints = findViewById(R.id.bulletpoints);
            if (bulletPoints != null) bulletPoints.setEnabled(isEnabled);
            View saveBtn = findViewById(R.id.savenewtopiccontent);
            if (saveBtn != null) { saveBtn.setEnabled(isEnabled); saveBtn.setAlpha(isEnabled ? 1.0f : 0.0f); }
            View addImageBtn = findViewById(R.id.addImageBtn);
            if (addImageBtn != null) addImageBtn.setEnabled(isEnabled);
        }
    }

    public void toggleInputPermission(View view) {
        if (view instanceof MaterialSwitch) updateAddTopicSectionState(((MaterialSwitch) view).isChecked());
    }

    private void showSummaryCard(String type, String providedSummary, String providedKey) {
        if (currentSummaryDialog != null && currentSummaryDialog.isShowing()) {
            View root = currentSummaryDialog.findViewById(R.id.ai_summary_card_root);
            if (root != null) { updateSummaryCardUI(root, providedSummary, type); return; }
        }
        String summaryText = (providedSummary != null) ? providedSummary : "No summary generated yet.";
        View dialogView = LayoutInflater.from(this).inflate(R.layout.card_ai_summary, null);
        AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.TransparentDialog);
        builder.setView(dialogView);
        currentSummaryDialog = builder.create();
        TextView title = dialogView.findViewById(R.id.cardTitle);
        title.setText("added_today".equals(type) ? "Today's New Topics" : "Today's Revisions");
        updateSummaryCardUI(dialogView, summaryText, type);
        currentSummaryDialog.show();
        if (currentSummaryDialog.getWindow() != null) {
            currentSummaryDialog.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.95), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void updateSummaryCardUI(View dialogView, String summary, String type) {
        TextView content = dialogView.findViewById(R.id.summaryContent);
        ImageButton generateBtn = dialogView.findViewById(R.id.generateButton);
        ImageButton copyBtn = dialogView.findViewById(R.id.copyButton);
        View dot = dialogView.findViewById(R.id.statusDot);
        TextView statusTxt = dialogView.findViewById(R.id.statusText);
        
        if (content != null) {
            content.setText(summary);
            // Use colorOnSurface for high contrast in dark mode
            AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
            content.setTextColor(db.getThemeColor(this, com.google.android.material.R.attr.colorOnSurface));
        }
        if (type != null && type.contains("_today")) {
            if (generateBtn != null) {
                generateBtn.setVisibility(View.VISIBLE);
                generateBtn.setEnabled(true);
                generateBtn.setAlpha(1.0f);
                generateBtn.setOnClickListener(v -> {
                    generateBtn.setEnabled(false);
                    generateBtn.setAlpha(0.3f);
                    AddAndRetrieveTopic db = new AddAndRetrieveTopic(MainActivity1.this);
                    db.deleteCachedSummary(type);
                    showTodaySummary(type.contains("added"));
                });
            }
            if (dot != null) dot.setVisibility(View.GONE);
            if (statusTxt != null) statusTxt.setVisibility(View.GONE);
        }
        if (copyBtn != null) {
            copyBtn.setOnClickListener(v -> {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("AI Summary", summary);
                clipboard.setPrimaryClip(clip);
                Toast.makeText(this, "Summary copied to clipboard", Toast.LENGTH_SHORT).show();
            });
        }
    }

    private void showTodaySummary(boolean isAddedToday) {
        try {
            AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
            ArrayList<String> topicIds;
            String titleStr;
            String typeKey;
            
            if (isAddedToday) {
                topicIds = db.getTopicsAddedTodayIds();
                titleStr = "Today's New Topics";
                typeKey = "added_today";
            } else {
                topicIds = db.getRevisionTodayTopicIds();
                titleStr = "Today's Revisions";
                typeKey = "revision_today";
            }
            
            Log.d("Aggregation", "Starting aggregation for " + titleStr + ". Count: " + topicIds.size());
            
            if (topicIds.isEmpty()) {
                Toast.makeText(this, isAddedToday ? "No new topics added today" : "No revision topics for today", Toast.LENGTH_SHORT).show();
                return;
            }

            String currentStateKey = db.getDataStateKey(isAddedToday);
            AddAndRetrieveTopic.SummaryData saved = db.getSavedSummary(typeKey);
            String combinedText;

            if (saved != null && saved.lastTopicId.equals(currentStateKey)) {
                combinedText = saved.text;
            } else {
                List<AddAndRetrieveTopic.StructuredSummary> structSummaries = db.getStructuredSummaries(topicIds);
                Log.d("Aggregation", "Retrieved " + structSummaries.size() + " structured summaries.");
                StringBuilder combined = new StringBuilder();
                
                // 1. Overviews
                combined.append("### \ud83d\udccc Overview\n\n");
                for (AddAndRetrieveTopic.StructuredSummary s : structSummaries) {
                    if (s.summary != null && !s.summary.isEmpty()) {
                        combined.append("\u2022 ").append(s.title).append(": ").append(s.summary).append("\n\n");
                    }
                }
                
                // 2. Assignments
                boolean hasAssignments = false;
                StringBuilder assignmentsList = new StringBuilder("\n### \ud83d\udcdd Upcoming Assignments\n\n");
                for (AddAndRetrieveTopic.StructuredSummary s : structSummaries) {
                    if (s.assignments != null && !s.assignments.isEmpty() && !s.assignments.equalsIgnoreCase("None") && !s.assignments.equalsIgnoreCase("None.")) {
                        assignmentsList.append("\u2022 ").append(s.title).append(": ").append(s.assignments).append("\n");
                        hasAssignments = true;
                    }
                }
                if (hasAssignments) combined.append(assignmentsList);
                
                // 3. Pending Tasks
                boolean hasTasks = false;
                StringBuilder tasksList = new StringBuilder("\n### \u231b Pending Tasks\n\n");
                for (AddAndRetrieveTopic.StructuredSummary s : structSummaries) {
                    if (s.pendingTasks != null && !s.pendingTasks.isEmpty() && !s.pendingTasks.equalsIgnoreCase("None") && !s.pendingTasks.equalsIgnoreCase("None.")) {
                        tasksList.append("\u2022 ").append(s.title).append(": ").append(s.pendingTasks).append("\n");
                        hasTasks = true;
                    }
                }
                if (hasTasks) combined.append(tasksList);
                
                // 4. Subjects
                combined.append("\n### \ud83d\udcda Subjects Covered\n\n");
                for (AddAndRetrieveTopic.StructuredSummary s : structSummaries) {
                    if (s.subjects != null && !s.subjects.isEmpty() && !s.subjects.equalsIgnoreCase("None") && !s.subjects.equalsIgnoreCase("None.")) {
                        combined.append("\u2022 ").append(s.subjects).append("\n");
                    }
                }

                int total = topicIds.size();
                int readyCount = 0;
                for (AddAndRetrieveTopic.StructuredSummary s : structSummaries) {
                    if (s.status == 2) readyCount++;
                }
                
                if (readyCount < total) {
                    combined.append("\n\n\u26a0\ufe0f ").append(total - readyCount)
                            .append(" topic(s) are still generating or missing AI summaries. Status will update automatically.");
                }
                
                combinedText = combined.toString();
                db.saveSummary(typeKey, combinedText, currentStateKey);
            }
            
            showSummaryCard(typeKey, combinedText, "");
            if (currentSummaryDialog != null && currentSummaryDialog.isShowing()) {
                TextView titleView = currentSummaryDialog.findViewById(R.id.cardTitle);
                if (titleView != null) titleView.setText(titleStr);
            }
            checkModelAndPromptManual();
        } catch (Exception e) {
            Log.e("MainActivity1", "Error showing today summary", e);
            Toast.makeText(this, "Failed to load summaries", Toast.LENGTH_SHORT).show();
        }
    }

    private void checkModelAndPromptManual() {
        File preferredModel = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf");
        if (preferredModel.exists()) return;
        promptModelDownload();
    }

    private void promptModelDownload() {
        File preferredModel = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf");
        File fallbackModel = new File(getFilesDir(), "gemma-2-2b-it-q4_k_m.gguf");
        boolean hasAsset = false;
        try {
            String[] assets = getAssets().list("");
            if (assets != null) for (String s : assets) if ("Qwen2.5-1.5B-Instruct-Q4_K_M.gguf".equals(s) || "gemma-2-2b-it-q4_k_m.gguf".equals(s)) { hasAsset = true; break; }
        } catch (IOException ignored) {}
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this).setTitle("AI Model Required").setMessage("To use offline AI features, a model is required. Preferred: Qwen 2.5 1.5B (~1GB).").setNegativeButton("Later", null);
        if (hasAsset) builder.setPositiveButton("Use Bundled Model", (dialog, which) -> { if (modelPromptDialog != null) modelPromptDialog.dismiss(); copyModelFromAssets(); });
        builder.setNeutralButton("Select Local File", (dialog, which) -> { if (modelPromptDialog != null) modelPromptDialog.dismiss(); Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT); intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("*/*"); modelFilePickerLauncher.launch(intent); });
        if (!hasAsset) builder.setPositiveButton("Download", (dialog, which) -> { if (modelPromptDialog != null) modelPromptDialog.dismiss(); startModelDownload(); });
        if (preferredModel.exists() || fallbackModel.exists()) builder.setNeutralButton("Force Re-download", (dialog, which) -> { if (modelPromptDialog != null) modelPromptDialog.dismiss(); stopService(new Intent(this, GgufService.class)); if (preferredModel.exists()) preferredModel.delete(); if (fallbackModel.exists()) fallbackModel.delete(); promptModelDownload(); });
        modelPromptDialog = builder.show();
    }

    private void handleModelFilePick(Uri uri) {
        new Thread(() -> {
            try {
                InputStream is = getContentResolver().openInputStream(uri);
                if (is == null) throw new IOException("Cannot open file");
                File outFile = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf.tmp");
                FileOutputStream os = new FileOutputStream(outFile);
                byte[] buffer = new byte[1024 * 64];
                int read;
                while ((read = is.read(buffer)) != -1) os.write(buffer, 0, read);
                os.flush(); os.close(); is.close();
                File finalFile = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf");
                if (outFile.renameTo(finalFile)) {
                    runOnUiThread(() -> {
                        if (isGGUF(finalFile)) {
                            if (modelPromptDialog != null) {
                                modelPromptDialog.setTitle("Model Installed Successfully");
                                modelPromptDialog.setMessage("Qwen 2.5 1.5B is ready to use.");
                                modelPromptDialog.setButton(AlertDialog.BUTTON_POSITIVE, "OK", (dialog, which) -> dialog.dismiss());
                                modelPromptDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setVisibility(View.GONE);
                                modelPromptDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
                            }
                            startService(new Intent(MainActivity1.this, GgufService.class).setAction(GgufService.ACTION_INITIALIZE));
                        } else { if (modelPromptDialog != null) modelPromptDialog.setMessage("Error: Selected file is not a valid GGUF format."); finalFile.delete(); }
                    });
                }
            } catch (IOException e) {
                Log.e("MainActivity1", "Error picking file", e);
                runOnUiThread(() -> { if (modelPromptDialog != null) modelPromptDialog.setMessage("Installation failed: " + e.getMessage()); });
            }
        }).start();
    }

    private void copyModelFromAssets() {
        new Thread(() -> {
            try {
                InputStream is = getAssets().open("Qwen2.5-1.5B-Instruct-Q4_K_M.gguf");
                File outFile = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf.tmp");
                FileOutputStream os = new FileOutputStream(outFile);
                byte[] buffer = new byte[1024 * 64];
                int read;
                while ((read = is.read(buffer)) != -1) os.write(buffer, 0, read);
                os.flush(); os.close(); is.close();
                File finalFile = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf");
                if (outFile.renameTo(finalFile)) {
                    runOnUiThread(() -> {
                        if (modelPromptDialog != null) {
                            modelPromptDialog.setTitle("Model Installed Successfully");
                            modelPromptDialog.setMessage("Qwen 2.5 1.5B is ready to use.");
                            modelPromptDialog.setButton(AlertDialog.BUTTON_POSITIVE, "OK", (dialog, which) -> dialog.dismiss());
                            modelPromptDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setVisibility(View.GONE);
                            modelPromptDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
                        }
                        startService(new Intent(MainActivity1.this, GgufService.class).setAction(GgufService.ACTION_INITIALIZE));
                    });
                }
            } catch (IOException e) { Log.e("MainActivity1", "Error copying asset", e); }
        }).start();
    }

    private void startModelDownload() {
        String modelUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf"; 
        ModelDownloader.downloadModel(this, modelUrl, "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf", new ModelDownloader.DownloadListener() {
            @Override public void onProgress(int progress) {}
            @Override public void onComplete(boolean success) {
                if (success) startService(new Intent(MainActivity1.this, GgufService.class).setAction(GgufService.ACTION_INITIALIZE));
                else Toast.makeText(MainActivity1.this, "Download failed", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private boolean isGGUF(File file) {
        if (!file.exists() || file.length() < 4) return false;
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] magic = new byte[4];
            if (fis.read(magic) == 4) {
                String magicStr = new String(magic);
                return "GGUF".equals(magicStr);
            }
        } catch (Exception e) { Log.e("MainActivity1", "Error checking GGUF magic", e); }
        return false;
    }

    public void readTopic(String ID, String title) {
        Intent intent = new Intent(this, ReadTopic.class);
        intent.putExtra("topicID", ID);
        intent.putExtra("topictitle", title);
        startActivity(intent);
    }

    public int markasread(String ID) {
        AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
        return db.markAsRead(ID);
    }

    public void manageTopics(View view) { startActivity(new Intent(this, ManageTopics.class)); }

    @Override protected void onResume() { super.onResume(); LocalBroadcastManager.getInstance(this).registerReceiver(modelReceiver, new IntentFilter(GgufService.ACTION_RESULT)); }
    @Override protected void onPause() { super.onPause(); LocalBroadcastManager.getInstance(this).unregisterReceiver(modelReceiver); }
    @Override protected void onSaveInstanceState(Bundle outState) { super.onSaveInstanceState(outState); outState.putInt("topicsaddedtoday", topicsaddedtoday); }
}

