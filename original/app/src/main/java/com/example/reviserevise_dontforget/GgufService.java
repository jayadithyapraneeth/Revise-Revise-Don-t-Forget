package com.example.reviserevise_dontforget;

import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import org.nehuatl.llamacpp.LlamaAndroid;
import java.io.File;
import java.io.FileInputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import kotlin.Unit;

public class GgufService extends Service {
    private static final String TAG = "GgufService";

    public static final String ACTION_INITIALIZE = "com.example.reviserevise_dontforget.ACTION_INITIALIZE";
    public static final String ACTION_SUMMARIZE = "com.example.reviserevise_dontforget.ACTION_SUMMARIZE";
    public static final String ACTION_CANCEL = "com.example.reviserevise_dontforget.ACTION_CANCEL";
    public static final String ACTION_RESULT = "com.example.reviserevise_dontforget.ACTION_RESULT";
    
    public static final String EXTRA_INPUT_TEXT = "extra_input_text";
    public static final String EXTRA_OUTPUT_SUMMARY = "extra_output_summary";
    public static final String EXTRA_STATUS = "extra_status";
    public static final String EXTRA_TYPE = "extra_type";
    public static final String EXTRA_TOPIC_ID = "extra_topic_id";
    public static final String EXTRA_IS_MANUAL = "extra_is_manual";
    public static final String EXTRA_ERROR_MESSAGE = "extra_error_message";
    
    public static final String ERROR_INFERENCE_TIMEOUT = "ERROR_INFERENCE_TIMEOUT";

    private LlamaAndroid llamaAndroid;
    private Integer contextId = null;
    private String loadedModelName = null;
    private ExecutorService backgroundExecutor;
    private ExecutorService inferenceExecutor;
    private Future<?> currentInference = null;
    private String currentTopicId = null;
    private ScheduledExecutorService watchdogExecutor;
    private volatile long lastTokenTime = 0;
    private volatile boolean inferenceCompleted = false;
    private final Object inferenceLock = new Object();
    private static final long WATCHDOG_TIMEOUT_MS = 12000; // 12 seconds
    private final StringBuilder currentGeneratedText = new StringBuilder();

    @Override
    public void onCreate() {
        super.onCreate();
        backgroundExecutor = Executors.newSingleThreadExecutor();
        inferenceExecutor = Executors.newSingleThreadExecutor();
        llamaAndroid = new LlamaAndroid(getContentResolver());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            String action = intent.getAction();
            if (action.equals(ACTION_INITIALIZE)) {
                loadGgufInBackground();
            } else if (action.equals(ACTION_SUMMARIZE)) {
                String rawText = intent.getStringExtra(EXTRA_INPUT_TEXT);
                String type = intent.getStringExtra(EXTRA_TYPE);
                String topicId = intent.getStringExtra(EXTRA_TOPIC_ID);
                boolean isManual = intent.getBooleanExtra(EXTRA_IS_MANUAL, true);
                generateGgufSummary(rawText, type, topicId, isManual);
            } else if (action.equals(ACTION_CANCEL)) {
                String topicId = intent.getStringExtra(EXTRA_TOPIC_ID);
                cancelInference(topicId);
            }
        }
        return START_STICKY;
    }

    private synchronized void loadGgufInBackground() {
        backgroundExecutor.execute(() -> {
            if (contextId != null) {
                sendUiUpdate("STATUS_READY", null, null, null, null, false);
                return;
            }
            initializeModel(null, null, false);
        });
    }

    private boolean initializeModel(String type, String topicId, boolean isManual) {
        String[] modelCandidates = {
                "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf",
                "gemma-2-2b-it-q4_k_m.gguf"
        };
        for (String modelName : modelCandidates) {
            File file = new File(getFilesDir(), modelName);
            if (file.exists()) {
                if (isGGUF(file)) {
                    // Check if already loaded
                    if (contextId != null && modelName.equals(loadedModelName)) {
                        Log.d(TAG, "Model " + modelName + " already loaded with context " + contextId);
                        sendUiUpdate("STATUS_READY", null, type, null, topicId, isManual);
                        return true;
                    }
                    
                    // If a DIFFERENT model was loaded, release it first
                    if (contextId != null) {
                        Log.d(TAG, "Releasing old model: " + loadedModelName);
                        try {
                            llamaAndroid.releaseContext(contextId);
                            contextId = null;
                            loadedModelName = null;
                        } catch (Exception e) {
                            Log.e(TAG, "Error releasing context", e);
                        }
                    }

                    if (loadEngine(file, type, topicId, isManual)) {
                        return true;
                    }
                } else {
                    Log.e(TAG, "Corrupt model detected: " + modelName + ". Deleting.");
                    file.delete();
                }
            }
        }
        sendUiUpdate("ERROR_FILE_MISSING", null, type, "No compatible model found", topicId, isManual);
        return false;
    }

    private boolean loadEngine(File file, String type, String topicId, boolean isManual) {
        if (file.length() < 1024 * 1024 * 100) { // less than 100MB â€“ probably corrupt
            Log.e(TAG, "Model file too small: " + file.length());
            file.delete();
            return false;
        }

        int modelFd = -1;
        try {
            sendUiUpdate("STATUS_LOADING", null, type, null, topicId, isManual);
            
            // Log first 16 bytes for debugging
            try (FileInputStream fis = new FileInputStream(file)) {
                byte[] header = new byte[16];
                int read = fis.read(header);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < read; i++) {
                    sb.append(String.format("%02X ", header[i]));
                }
                Log.d(TAG, "Model: " + file.getName() + " - First 16 bytes: " + sb.toString());
            }

            Uri modelUri = Uri.fromFile(file);
            Log.d(TAG, "Model file size: " + file.length() + " bytes. Path: " + file.getAbsolutePath());
            try (ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(modelUri, "r")) {
                if (pfd == null) return false;
                modelFd = pfd.detachFd();

                Map<String, Object> config = new HashMap<>();
                config.put("model", modelUri.toString());
                config.put("model_fd", modelFd);
                config.put("n_ctx", 1024);
                config.put("n_batch", 1024);
                config.put("n_threads", Math.max(1, Runtime.getRuntime().availableProcessors() - 1));
                config.put("use_mmap", true);
                config.put("use_mlock", false);
                config.put("embedding", false);

                Log.d(TAG, "Calling startEngine...");
                Map<String, Object> result = llamaAndroid.startEngine(config, token -> {
                    synchronized (currentGeneratedText) {
                        currentGeneratedText.append(token);
                        lastTokenTime = System.currentTimeMillis();
                    }
                    return Unit.INSTANCE;
                });
                Log.d(TAG, "startEngine returned: " + result);

                if (result != null && result.containsKey("contextId")) {
                    Object cid = result.get("contextId");
                    if (cid instanceof Number) {
                        contextId = ((Number) cid).intValue();
                    } else if (cid != null) {
                        contextId = Integer.parseInt(cid.toString());
                    }
                    loadedModelName = file.getName();
                    sendUiUpdate("STATUS_READY", null, type, null, topicId, isManual);
                    return true;
                } else {
                    if (modelFd != -1) {
                        try { ParcelFileDescriptor.adoptFd(modelFd).close(); } catch (Exception ignored) {}
                        modelFd = -1;
                    }
                    return false;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Engine load failed for " + file.getName(), e);
            if (modelFd != -1) {
                try { ParcelFileDescriptor.adoptFd(modelFd).close(); } catch (Exception ignored) {}
            }
            return false;
        }
    }

    private void generateGgufSummary(String userPrompt, String type, String topicId, boolean isManual) {
        backgroundExecutor.execute(() -> {
            synchronized (inferenceLock) {
                // Cancel any ongoing inference future (this won't stop native code immediately but stops Java from waiting)
                if (currentInference != null && !currentInference.isDone()) {
                    Log.d(TAG, "New request received. Attempting to cancel previous inference.");
                    currentInference.cancel(true);
                }

                // If context exists, we should only release it if NO inference is active
                // To be safe, we reuse the context if it's already loaded for the SAME model
                if (contextId != null) {
                    // If we want a truly clean slate every time, we MUST wait for previous inference to die
                    // Since native SIGSEGV is happening, it's likely launchCompletion is still using the context
                    // For now, let's try REUSING the context to avoid the release-while-active crash
                    Log.d(TAG, "Reusing existing context: " + contextId);
                }

                Log.d(TAG, "Initializing model for " + type + " topicId: " + topicId);
                if (!initializeModel(type, topicId, isManual)) return;

                try {
                    sendUiUpdate("STATUS_THINKING", null, type, null, topicId, isManual);
                    
                    synchronized (currentGeneratedText) {
                        currentGeneratedText.setLength(0);
                    }

                    // ---- Choose prompt format based on loaded model ----
                    boolean isGemma = loadedModelName != null && loadedModelName.contains("gemma");

                    String fullPrompt;
                    String stopToken;

                    if (isGemma) {
                        String systemPrompt = "You are a precise study assistant. Summarize notes into clear, factual sections.";
                        fullPrompt = "<start_of_turn>system\n" + systemPrompt + "<end_of_turn>\n" +
                                "<start_of_turn>user\n" + userPrompt + "<end_of_turn>\n" +
                                "<start_of_turn>model\n";
                        stopToken = "<end_of_turn>";
                    } else {
                        String systemPrompt = "You are a precise study assistant. Summarize notes into clear, factual sections.";
                        fullPrompt = "<|im_start|>system\n" + systemPrompt + "\n<|im_end|>\n" +
                                "<|im_start|>user\n" + userPrompt + "\n<|im_end|>\n" +
                                "<|im_start|>assistant\n";
                        stopToken = "<|im_end|>";
                    }

                    Map<String, Object> completionParams = new HashMap<>();
                    completionParams.put("prompt", fullPrompt);
                    completionParams.put("n_predict", "individual".equals(type) ? 180 : 300);
                    completionParams.put("temperature", 0.5);
                    completionParams.put("top_p", 0.9);
                    completionParams.put("frequency_penalty", 0.4);
                    completionParams.put("stop", new String[]{stopToken});
                    completionParams.put("emit_partial_completion", true);

                    if (fullPrompt.length() > 8000) {
                        Log.w(TAG, "Prompt length may exceed context window: " + fullPrompt.length());
                    }

                    Log.d(TAG, "Starting inference with " + loadedModelName);
                    
                    currentTopicId = topicId;
                    inferenceCompleted = false;
                    lastTokenTime = System.currentTimeMillis();
                    
                    currentInference = inferenceExecutor.submit(() -> {
                        return llamaAndroid.launchCompletion(contextId, completionParams);
                    });

                    // Start watchdog
                    watchdogExecutor = Executors.newSingleThreadScheduledExecutor();
                    watchdogExecutor.scheduleWithFixedDelay(() -> {
                        if (inferenceCompleted) return;
                        long elapsed = System.currentTimeMillis() - lastTokenTime;
                        if (elapsed > WATCHDOG_TIMEOUT_MS) {
                            Log.e(TAG, "Watchdog: No progress for " + elapsed + "ms. Cancelling.");
                            if (currentInference != null) currentInference.cancel(true);
                            sendUiUpdate("ERROR_INFERENCE_TIMEOUT", null, type, "Inference hang detected", topicId, isManual);
                            new AddAndRetrieveTopic(this).updateSummaryStatus(topicId, 3);
                            inferenceCompleted = true;
                        }
                    }, 1, 1, TimeUnit.SECONDS);

                    Map<String, Object> result = null;
                    int timeout = "individual".equals(type) ? 40 : 80;
                    try {
                        result = (Map<String, Object>) currentInference.get(timeout, TimeUnit.SECONDS);
                    } catch (TimeoutException e) {
                        Log.e(TAG, "Inference timed out after " + timeout + " seconds");
                        currentInference.cancel(true);
                        sendUiUpdate("ERROR_INFERENCE_TIMEOUT", null, type, "Total timeout exceeded", topicId, isManual);
                        new AddAndRetrieveTopic(this).updateSummaryStatus(topicId, 3);
                        return;
                    } catch (Exception e) {
                        Log.e(TAG, "Inference execution failed", e);
                        sendUiUpdate("ERROR_INFERENCE_FAILED", null, type, e.getMessage(), topicId, isManual);
                        new AddAndRetrieveTopic(this).updateSummaryStatus(topicId, 3);
                        return;
                    }

                    String summary;
                    synchronized (currentGeneratedText) {
                        summary = currentGeneratedText.toString().trim();
                    }

                    if (summary.isEmpty() && result != null && result.containsKey("text")) {
                        summary = (String) result.get("text");
                    }

                    if (summary != null) {
                        summary = summary.replace("\\n", "\n")
                                .replace("\\r", "\r")
                                .replaceAll("(?i)^(Summary|Result|Here is the summary|Report):\\s*", "")
                                .replace("<end_of_turn>", "")
                                .trim();
                    }

                    if (summary != null && !summary.isEmpty()) {
                        Log.d(TAG, "Inference successful");
                        sendUiUpdate("STATUS_SUCCESS", summary, type, null, topicId, isManual);
                    } else {
                        Log.w(TAG, "Inference returned empty summary");
                        sendUiUpdate("ERROR_INFERENCE_FAILED", null, type, "Empty summary", topicId, isManual);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Inference failed with unexpected error", e);
                    sendUiUpdate("ERROR_INFERENCE_FAILED", null, type, e.getMessage(), topicId, isManual);
                } finally {
                    inferenceCompleted = true;
                    if (watchdogExecutor != null) {
                        watchdogExecutor.shutdownNow();
                        watchdogExecutor = null;
                    }
                    currentInference = null;
                    currentTopicId = null;
                }
            }
        });
    }

    private void cancelInference(String topicId) {
        if (currentInference != null && topicId.equals(currentTopicId)) {
            Log.d(TAG, "Manually canceling inference for topicId: " + topicId);
            currentInference.cancel(true);
            currentInference = null;
            currentTopicId = null;
            inferenceCompleted = true;
            if (watchdogExecutor != null) {
                watchdogExecutor.shutdownNow();
                watchdogExecutor = null;
            }
            sendUiUpdate("STATUS_CANCELLED", null, "individual", null, topicId, true);
            new AddAndRetrieveTopic(this).updateSummaryStatus(topicId, 3);
        }
    }

    private void sendUiUpdate(String status, String data, String type, String errorMessage, String topicId, boolean isManual) {
        Intent intent = new Intent(ACTION_RESULT);
        intent.putExtra(EXTRA_STATUS, status);
        if (data != null) {
            intent.putExtra(EXTRA_OUTPUT_SUMMARY, data);
        }
        if (type != null) {
            intent.putExtra(EXTRA_TYPE, type);
        }
        if (topicId != null) {
            intent.putExtra(EXTRA_TOPIC_ID, topicId);
        }
        if (errorMessage != null) {
            intent.putExtra(EXTRA_ERROR_MESSAGE, errorMessage);
        }
        intent.putExtra(EXTRA_IS_MANUAL, isManual);
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    private boolean isGGUF(File file) {
        if (!file.exists() || file.length() < 4) return false;
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] magic = new byte[4];
            if (fis.read(magic) == 4) {
                String magicStr = new String(magic);
                return "GGUF".equals(magicStr);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking GGUF magic", e);
        }
        return false;
    }

    @Override
    public void onDestroy() {
        if (contextId != null) {
            try {
                llamaAndroid.releaseContext(contextId);
            } catch (Exception e) {
                Log.e(TAG, "Error releasing context", e);
            }
        }
        backgroundExecutor.shutdown();
        if (inferenceExecutor != null) {
            inferenceExecutor.shutdownNow();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
