package com.example.reviserevise_dontforget;

import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import android.graphics.drawable.GradientDrawable;

public class EditTopic extends AppCompatActivity {
    private static final String TAG = "EditTopic";
    
    private EditText topicTitle;
    private EditText bulletPoints;
    private MaterialButton editContentBtn;
    private MaterialButton saveChangesBtn;
    private MaterialButton deleteTopicBtn;
    private TextView uploadDateDisplay;
    private ImageView topicImage;
    private FloatingActionButton addNewImagesFab;
    private LinearLayout actualImagesLayout;
    private TextView aiSummaryView;
    private FloatingActionButton generateSummaryFab;
    private View statusDot;
    private ImageButton copySummaryBtn;
    
    private String topicId;
    private List<byte[]> imagesList = new ArrayList<>();
    private AddAndRetrieveTopic dbHelper;
    private String savedSummary;
    private int savedTopicHash = 0;
    private int lastSummarizedHash = 0;
    private BottomSheetBehavior<View> bottomSheetBehavior;
    private ProgressBar summaryProgress;
    private TextView summaryStatusText;
    private TextView revisionStatusBadge;
    private AlertDialog modelPromptDialog;

    private final BroadcastReceiver aiReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String status = intent.getStringExtra(GgufService.EXTRA_STATUS);
            String receivedTopicId = intent.getStringExtra(GgufService.EXTRA_TOPIC_ID);
            
            if (topicId.equals(receivedTopicId)) {
                if ("STATUS_SUCCESS".equals(status)) {
                    String summary = intent.getStringExtra(GgufService.EXTRA_OUTPUT_SUMMARY);
                    
                    // Parse the summary into sections
                    String summaryPara = "", assignments = "", pendingTasks = "", subjects = "";
                    if (summary != null) {
                        String[] parts = summary.split("###");
                        for (String part : parts) {
                            String p = part.trim();
                            String lowerP = p.toLowerCase();
                            if (lowerP.startsWith("summary")) {
                                summaryPara = p.substring(7).trim();
                            } else if (lowerP.startsWith("assignments")) {
                                assignments = p.substring(11).trim();
                            } else if (lowerP.startsWith("pending tasks")) {
                                pendingTasks = p.substring(13).trim();
                            } else if (lowerP.startsWith("subjects")) {
                                subjects = p.substring(8).trim();
                            }
                        }
                    }

                    // If no explicit summary header found, use whole text as fallback summary
                    if (summaryPara.isEmpty() && summary != null && !summary.contains("###")) {
                        summaryPara = summary;
                    }

                    dbHelper.updateTopicSummaryStructured(topicId, summaryPara, assignments, pendingTasks, subjects, String.valueOf(savedTopicHash));
                    
                    Toast.makeText(EditTopic.this, "Summary updated", Toast.LENGTH_SHORT).show();
                    loadTopicData(); // Refreshes UI, will show only summaryPara (the paragraph)
                    updateRevisionStatusBadge();
                } else if ("STATUS_THINKING".equals(status)) {
                    updateSummaryUI(1, "AI is thinking...");
                } else if ("STATUS_CANCELLED".equals(status)) {
                    loadTopicData();
                    Toast.makeText(EditTopic.this, "Generation cancelled", Toast.LENGTH_SHORT).show();
                } else if ("ERROR_FILE_MISSING".equals(status)) {
                    boolean isManual = intent.getBooleanExtra(GgufService.EXTRA_IS_MANUAL, true);
                    dbHelper.updateSummaryStatus(topicId, 3);
                    loadTopicData();
                    if (isManual) promptModelDownload();
                } else if (GgufService.ERROR_INFERENCE_TIMEOUT.equals(status)) {
                    dbHelper.updateSummaryStatus(topicId, 3);
                    loadTopicData();
                    Toast.makeText(EditTopic.this, "Summary generation timed out. Please try again.", Toast.LENGTH_SHORT).show();
                } else if (status != null && status.startsWith("ERROR")) {
                    dbHelper.updateSummaryStatus(topicId, 3);
                    loadTopicData();
                    String errorMsg = intent.getStringExtra(GgufService.EXTRA_ERROR_MESSAGE);
                    Toast.makeText(EditTopic.this, errorMsg != null ? status + ": " + errorMsg : status, Toast.LENGTH_SHORT).show();
                    File modelFile = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf");

                    boolean isFormatError = status.contains("GGUF") || status.contains("format") || status.contains("Engine") || status.contains("engine");
                    boolean isInvalidFile = modelFile.exists() && !isGGUF(modelFile);

                    if (isFormatError || isInvalidFile) {
                        Log.d("EditTopic", "AI Error detected. Status: " + status);
                        stopService(new Intent(EditTopic.this, GgufService.class));
                        if (modelFile.exists()) modelFile.delete();
                        promptModelDownload();
                    }
                }
            }
        }
    };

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
            if (assets != null) {
                for (String s : assets) {
                    if ("Qwen2.5-1.5B-Instruct-Q4_K_M.gguf".equals(s) || "gemma-2-2b-it-q4_k_m.gguf".equals(s)) {
                        hasAsset = true;
                        break;
                    }
                }
            }
        } catch (IOException ignored) {}

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle("AI Model Required")
                .setMessage("To use offline AI features, a model is required. Preferred: Qwen 2.5 1.5B (~1GB).")
                .setNegativeButton("Later", null);

        if (hasAsset) {
            builder.setPositiveButton("Use Bundled Model", (dialog, which) -> {
                if (modelPromptDialog != null) modelPromptDialog.dismiss();
                copyModelFromAssets();
            });
        }

        builder.setNeutralButton("Select Local File", (dialog, which) -> {
            if (modelPromptDialog != null) modelPromptDialog.dismiss();
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            modelFilePickerLauncher.launch(intent);
        });

        if (!hasAsset) {
            builder.setPositiveButton("Download", (dialog, which) -> {
                if (modelPromptDialog != null) modelPromptDialog.dismiss();
                startModelDownload();
            });
        }

        if (preferredModel.exists() || fallbackModel.exists()) {
            builder.setNeutralButton("Force Re-download", (dialog, which) -> {
                if (modelPromptDialog != null) modelPromptDialog.dismiss();
                stopService(new Intent(this, GgufService.class));
                if (preferredModel.exists()) preferredModel.delete();
                if (fallbackModel.exists()) fallbackModel.delete();
                promptModelDownload();
            });
        }
        modelPromptDialog = builder.show();
    }

    private void copyModelFromAssets() {
        new Thread(() -> {
            try {
                String modelName = "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf";
                InputStream is;
                try {
                    is = getAssets().open(modelName);
                } catch (IOException e) {
                    modelName = "gemma-2-2b-it-q4_k_m.gguf";
                    is = getAssets().open(modelName);
                }
                
                File outFile = new File(getFilesDir(), modelName + ".tmp");
                FileOutputStream os = new FileOutputStream(outFile);
                byte[] buffer = new byte[1024 * 64];
                int read;
                while ((read = is.read(buffer)) != -1) os.write(buffer, 0, read);
                os.flush(); os.close(); is.close();

                File finalFile = new File(getFilesDir(), modelName);
                if (outFile.renameTo(finalFile)) {
                    runOnUiThread(() -> {
                        if (modelPromptDialog != null) {
                            modelPromptDialog.setTitle("Model Installed Successfully");
                            modelPromptDialog.setMessage("Qwen 2.5 1.5B is ready.");
                            modelPromptDialog.setButton(AlertDialog.BUTTON_POSITIVE, "OK", (dialog, which) -> dialog.dismiss());
                            modelPromptDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setVisibility(View.GONE);
                            modelPromptDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
                        }
                        startService(new Intent(EditTopic.this, GgufService.class).setAction(GgufService.ACTION_INITIALIZE));
                    });
                }
            } catch (IOException e) {
                Log.e(TAG, "Error copying asset", e);
            }
        }).start();
    }

    private final ActivityResultLauncher<Intent> modelFilePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                    handleModelFilePick(result.getData().getData());
                }
            }
    );

    private void handleModelFilePick(Uri uri) {
        new Thread(() -> {
            try {
                InputStream is = getContentResolver().openInputStream(uri);
                if (is == null) return;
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
                                modelPromptDialog.setMessage("Qwen 2.5 1.5B is ready.");
                                modelPromptDialog.setButton(AlertDialog.BUTTON_POSITIVE, "OK", (dialog, which) -> dialog.dismiss());
                                modelPromptDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setVisibility(View.GONE);
                                modelPromptDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
                            }
                            startService(new Intent(EditTopic.this, GgufService.class).setAction(GgufService.ACTION_INITIALIZE));
                        } else {
                            if (modelPromptDialog != null) {
                                modelPromptDialog.setMessage("Error: Invalid GGUF format.");
                            }
                            finalFile.delete();
                        }
                    });
                }
            } catch (IOException e) {
                Log.e(TAG, "Error picking file", e);
            }
        }).start();
    }

    private boolean isGGUF(File file) {
        if (!file.exists() || file.length() < 4) return false;
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] magic = new byte[4];
            if (fis.read(magic) == 4) return "GGUF".equals(new String(magic));
        } catch (Exception ignored) {}
        return false;
    }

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
                        imagesList.add(newImgData);
                        addThumbnail(newImgData, imagesList.size() - 1);
                    } catch (Exception e) {
                        Log.e(TAG, "Error selecting image", e);
                    }
                }
            }
    );

    private void startModelDownload() {
        String modelUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf"; 
        ModelDownloader.downloadModel(this, modelUrl, "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf", new ModelDownloader.DownloadListener() {
            @Override public void onProgress(int progress) {}
            @Override public void onComplete(boolean success) {
                if (success) startService(new Intent(EditTopic.this, GgufService.class).setAction(GgufService.ACTION_INITIALIZE));
                else Toast.makeText(EditTopic.this, "Download failed", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        
        setContentView(R.layout.activity_edit_topic);
        
        dbHelper = new AddAndRetrieveTopic(this);
        topicTitle = findViewById(R.id.titleEdit);
        bulletPoints = findViewById(R.id.contentEdit);
        editContentBtn = findViewById(R.id.editContent);
        saveChangesBtn = findViewById(R.id.saveChanges);
        deleteTopicBtn = findViewById(R.id.deleteTopic);
        uploadDateDisplay = findViewById(R.id.uploadDateDisplay);
        topicImage = findViewById(R.id.topicImage);
        addNewImagesFab = findViewById(R.id.addNewImages);
        actualImagesLayout = findViewById(R.id.actualImages);
        aiSummaryView = findViewById(R.id.aISummary);
        generateSummaryFab = findViewById(R.id.generateAndUpdateAISummary);
        statusDot = findViewById(R.id.statusDot);
        copySummaryBtn = findViewById(R.id.copySummary);
        summaryProgress = findViewById(R.id.summaryProgress);
        summaryStatusText = findViewById(R.id.summaryStatusText);
        revisionStatusBadge = findViewById(R.id.revisionStatusBadge);
        
        if (summaryStatusText != null) {
            summaryStatusText.setOnClickListener(v -> cancelCurrentGeneration());
        }
        if (statusDot != null) {
            statusDot.setOnClickListener(v -> cancelCurrentGeneration());
        }
        
        setupBottomSheet();
        
        View root = findViewById(R.id.editTopicRoot);
        View headerLayout = findViewById(R.id.headerLayout);
        View contentScroll = findViewById(R.id.contentScroll);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            
            if (headerLayout != null) {
                headerLayout.setPadding(
                    headerLayout.getPaddingLeft(),
                    systemBars.top + (int) (4 * getResources().getDisplayMetrics().density),
                    headerLayout.getPaddingRight(),
                    headerLayout.getPaddingBottom()
                );
            }
            
            if (contentScroll != null) {
                contentScroll.setPadding(
                    contentScroll.getPaddingLeft(),
                    contentScroll.getPaddingTop(),
                    contentScroll.getPaddingRight(),
                    systemBars.bottom + (int) (12 * getResources().getDisplayMetrics().density)
                );
            }
            return insets;
        });

        topicId = getIntent().getStringExtra("topicID");
        if (topicId == null) { finish(); return; }
        loadTopicData();
        disableEditing();
        if (editContentBtn != null) editContentBtn.setOnClickListener(v -> enableEditing());
        if (saveChangesBtn != null) saveChangesBtn.setOnClickListener(v -> saveTopic());
        if (deleteTopicBtn != null) deleteTopicBtn.setOnClickListener(v -> performDeleteTopic());
        if (addNewImagesFab != null) addNewImagesFab.setOnClickListener(v -> openImagePicker());
        if (generateSummaryFab != null) {
            generateSummaryFab.setOnClickListener(v -> {
                generateAISummary();
                checkModelAndPromptManual();
            });
        }
        if (copySummaryBtn != null) copySummaryBtn.setOnClickListener(v -> {
            if (aiSummaryView != null) {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("Topic Summary", aiSummaryView.getText().toString());
                clipboard.setPrimaryClip(clip);
                Toast.makeText(this, "Summary copied!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setupBottomSheet() {
        View bottomSheet = findViewById(R.id.bottomSheetContainer);
        if (bottomSheet == null) return;
        bottomSheetBehavior = BottomSheetBehavior.from(bottomSheet);
        bottomSheetBehavior.setFitToContents(false);
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        bottomSheetBehavior.setExpandedOffset((int) (screenHeight * 0.20f));
        bottomSheetBehavior.setHalfExpandedRatio(0.45f);
        
        // Increased peek height to ensure controls are above navigation bar (approx 120dp)
        bottomSheetBehavior.setPeekHeight((int) (120 * getResources().getDisplayMetrics().density));
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
    }

    private void generateAISummary() {
        String title = topicTitle.getText().toString().trim();
        String content = bulletPoints.getText().toString().trim();
        int currentHash = dbHelper.calculateHash(title, content);
        if (savedSummary != null && !savedSummary.isEmpty() && currentHash == lastSummarizedHash) return;

        // Check if Qwen exists, prompt if missing
        File qwen = new File(getFilesDir(), "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf");
        if (!qwen.exists()) {
            promptModelDownload();
            return;
        }

        dbHelper.updateSummaryStatus(topicId, 1);
        updateSummaryUI(1, null);
        if (bottomSheetBehavior != null) bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        
        String prompt = "You are a summariser. Rewrite the following notes into:\n" +
                "1. A short paragraph (2-3 sentences) summarising the key facts.\n" +
                "2. A factual list of any upcoming assignments or deadlines found in the notes. Write 'None' if not found.\n" +
                "3. A factual list of pending tasks or incomplete items found in the notes. Write 'None' if not found.\n" +
                "4. The main subjects or topics covered.\n\n" +
                "Notes: " + title + ": " + content + "\n\n" +
                "Output format:\n" +
                "### Summary\n\n" +
                "### Assignments\n\n" +
                "### Pending Tasks\n\n" +
                "### Subjects";

        Intent intent = new Intent(this, GgufService.class);
        intent.setAction(GgufService.ACTION_SUMMARIZE);
        intent.putExtra(GgufService.EXTRA_INPUT_TEXT, prompt);
        intent.putExtra(GgufService.EXTRA_TYPE, "individual");
        intent.putExtra(GgufService.EXTRA_TOPIC_ID, topicId);
        intent.putExtra(GgufService.EXTRA_IS_MANUAL, true);
        startService(intent);
    }

    private void loadTopicData() {
        Cursor cursor = dbHelper.retrieveTopic(topicId);
        if (cursor != null) {
            try {
                if (cursor.moveToFirst()) {
                    String date = cursor.getString(cursor.getColumnIndexOrThrow("date"));
                    String title = cursor.getString(cursor.getColumnIndexOrThrow("TopicTitle"));
                    String bullets = cursor.getString(cursor.getColumnIndexOrThrow("BulletPoints"));
                    if (uploadDateDisplay != null) uploadDateDisplay.setText(dbHelper.getDisplayDate(date));
                    if (topicTitle != null) topicTitle.setText(title);
                    if (bulletPoints != null) bulletPoints.setText(bullets);
                    savedSummary = cursor.getString(cursor.getColumnIndexOrThrow("summary_text"));
                    String hashStr = cursor.getString(cursor.getColumnIndexOrThrow("TopicHash"));
                    try { lastSummarizedHash = (hashStr != null && !hashStr.isEmpty()) ? Integer.parseInt(hashStr) : 0; } catch (Exception e) { lastSummarizedHash = 0; }
                    savedTopicHash = dbHelper.calculateHash(title, bullets);
                    updateSummaryUI(cursor.getInt(cursor.getColumnIndexOrThrow("summary_status")), savedSummary);
                }
            } catch (Exception e) { Log.e(TAG, "DB error", e); } finally { cursor.close(); }
        }
        imagesList = dbHelper.getTopicImages(topicId);
        refreshThumbnails();
        updateRevisionStatusBadge();
    }

    private void updateRevisionStatusBadge() {
        if (revisionStatusBadge == null) return;
        String status = dbHelper.getTopicRevisionStatusText(topicId);
        revisionStatusBadge.setText(status);

        int color;
        if (status.contains("pending")) {//revision pending from more than 3 days
            color = 0xFFF44336; // red
        } else if (status.contains("done")) {//todays revision completed
            color = 0xFF4CAF50; // green
        } else if (status.contains("today")) {//todays revision not completed
            color = 0xFFFF9800; // orange
        } else {//revision not needed todaay
            color = 0xFF9E9E9E; // gray
        }
        
        if (revisionStatusBadge.getBackground() instanceof GradientDrawable) {
            GradientDrawable bg = (GradientDrawable) revisionStatusBadge.getBackground().mutate();
            bg.setColor(color);
        }
    }

    private void updateSummaryUI(int status, String summaryText) {
        boolean isReady = (status == 2), isGenerating = (status == 1), isError = (status == 3), isNone = (status == 0);
        if (statusDot != null) statusDot.setBackgroundColor(isReady ? 0xFF4CAF50 : (isGenerating ? 0xFFFF9800 : (isError ? 0xFFF44336 : 0xFF9E9E9E)));
        if (summaryProgress != null) summaryProgress.setVisibility(isGenerating ? View.VISIBLE : View.GONE);
        if (summaryStatusText != null) {
            summaryStatusText.setVisibility((isGenerating || isError || isNone) ? View.VISIBLE : View.GONE);
            summaryStatusText.setText(isGenerating ? "Generating..." : (isError ? "Failed. Retry." : "No summary."));
        }
        if (aiSummaryView != null) aiSummaryView.setText(isReady ? summaryText : (isGenerating ? "â³ Summary on the way..." : "Tap to generate summary..."));
        if (generateSummaryFab != null) {
            boolean enabled = !isGenerating && !isReady;
            generateSummaryFab.setEnabled(enabled);
            generateSummaryFab.setAlpha(enabled ? 1.0f : 0.3f);
        }
    }

    private void refreshThumbnails() {
        if (actualImagesLayout == null) return;
        actualImagesLayout.removeAllViews();
        for (int i = 0; i < imagesList.size(); i++) addThumbnail(imagesList.get(i), i);
    }

    private void addThumbnail(byte[] data, int index) {
        if (actualImagesLayout == null) return;
        View v = LayoutInflater.from(this).inflate(R.layout.item_image_thumbnail, actualImagesLayout, false);
        ImageView iv = v.findViewById(R.id.thumbnailImage);
        ImageButton rm = v.findViewById(R.id.removeImageButton);
        Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length);
        if (b != null) iv.setImageBitmap(b);
        iv.setOnClickListener(v1 -> ImageDialogHelper.showImageDialog(this, imagesList, index, topicTitle.getText().toString()));
        boolean isEditing = topicTitle != null && topicTitle.isEnabled();
        rm.setEnabled(isEditing); rm.setVisibility(isEditing ? View.VISIBLE : View.GONE);
        rm.setOnClickListener(v1 -> { imagesList.remove(index); refreshThumbnails(); });
        actualImagesLayout.addView(v);
    }

    private void enableEditing() {
        if (topicTitle != null) topicTitle.setEnabled(true);
        if (bulletPoints != null) bulletPoints.setEnabled(true);
        if (saveChangesBtn != null) { saveChangesBtn.setEnabled(true); saveChangesBtn.setAlpha(1.0f); }
        if (editContentBtn != null) { editContentBtn.setEnabled(false); editContentBtn.setAlpha(0.5f); }
        if (addNewImagesFab != null) { addNewImagesFab.setEnabled(true); addNewImagesFab.setAlpha(1.0f); }
        refreshThumbnails();
    }

    private void disableEditing() {
        if (topicTitle != null) topicTitle.setEnabled(false);
        if (bulletPoints != null) bulletPoints.setEnabled(false);
        if (saveChangesBtn != null) { saveChangesBtn.setEnabled(false); saveChangesBtn.setAlpha(0.5f); }
        if (editContentBtn != null) { editContentBtn.setEnabled(true); editContentBtn.setAlpha(1.0f); }
        if (addNewImagesFab != null) { addNewImagesFab.setEnabled(false); addNewImagesFab.setAlpha(0.5f); }
        refreshThumbnails();
    }

    private void saveTopic() {
        String t = topicTitle.getText().toString().trim(), b = bulletPoints.getText().toString().trim();
        if (t.isEmpty() || b.isEmpty()) { Toast.makeText(this, "Required", Toast.LENGTH_SHORT).show(); return; }
        
        int newHash = dbHelper.calculateHash(t, b);
        if (dbHelper.updateTopic(topicId, t, b, imagesList) > 0) {
            Toast.makeText(this, "Updated", Toast.LENGTH_SHORT).show();
            if (newHash != lastSummarizedHash) {
                generateAISummary(); // Trigger background update
            }
            disableEditing(); 
            loadTopicData();
        }
    }

    private void performDeleteTopic() { dbHelper.deleteTopic(topicId); finish(); }

    private void cancelCurrentGeneration() {
        int currentStatus = dbHelper.getSummaryStatus(topicId);
        if (currentStatus != 1) return;
        
        Intent intent = new Intent(this, GgufService.class);
        intent.setAction(GgufService.ACTION_CANCEL);
        intent.putExtra(GgufService.EXTRA_TOPIC_ID, topicId);
        startService(intent);
        
        dbHelper.updateSummaryStatus(topicId, 3);
        loadTopicData();
    }

    private void openImagePicker() { imagePickerLauncher.launch(new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)); }

    @Override protected void onStart() { super.onStart(); LocalBroadcastManager.getInstance(this).registerReceiver(aiReceiver, new IntentFilter(GgufService.ACTION_RESULT)); }
    @Override protected void onStop() { super.onStop(); LocalBroadcastManager.getInstance(this).unregisterReceiver(aiReceiver); }
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putBoolean("isEditing", topicTitle != null && topicTitle.isEnabled()); }
}
