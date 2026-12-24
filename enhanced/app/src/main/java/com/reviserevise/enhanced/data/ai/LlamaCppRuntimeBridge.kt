package com.reviserevise.enhanced.data.ai

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.reviserevise.enhanced.domain.ai.AiInferenceOutcome
import com.reviserevise.enhanced.domain.ai.GgufRuntimeBridge
import com.reviserevise.enhanced.domain.ai.LocalModelCatalog
import com.reviserevise.enhanced.domain.ai.StructuredSummaryResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.nehuatl.llamacpp.LlamaAndroid
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Live on-device GGUF runtime adapter backed by `io.github.ljcamargo:llamacpp-kotlin:0.4.0`
 * (`org.nehuatl.llamacpp.LlamaAndroid`) — the exact proven library from the original MVP.
 *
 * Key safety upgrades over the original `GgufService.java`:
 * - Serializes ALL native engine calls onto ONE daemon thread behind a coroutine [Mutex],
 *   preventing `releaseContext()` from racing with an active `launchCompletion()` (`SIGSEGV`).
 * - No `LocalBroadcastManager`, no `START_STICKY` zombie Service, no foreground service hacks.
 * - Closes detached file descriptors if `startEngine()` fails before returning a `contextId`.
 * - Strictly non-destructive: returns read-only text that never modifies saved user notes.
 */
class LlamaCppRuntimeBridge(
    private val context: Context,
    private val modelManager: LocalModelManager
) : GgufRuntimeBridge {

    override val isRuntimeLinked: Boolean = true

    private val engineDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "llama-engine").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val engineMutex = Mutex()
    private val generatedBuffer = StringBuilder()
    private val cancelRequested = AtomicBoolean(false)

    @Volatile
    private var lastTokenTimeMs: Long = 0L

    // All three fields below are mutated/read strictly under engineMutex on engineDispatcher.
    private var llamaAndroid: LlamaAndroid? = null
    private var loadedContextId: Int? = null
    private var loadedModelName: String? = null

    override suspend fun generateSummary(
        modelFileName: String,
        prompt: String,
        stopToken: String
    ): AiInferenceOutcome = engineMutex.withLock {
        withContext(engineDispatcher) {
            val modelFile = File(modelManager.modelsDir, modelFileName)
            if (!modelFile.exists() || !modelFile.isFile) {
                return@withContext AiInferenceOutcome.Unavailable(
                    "Model file \"$modelFileName\" was not found on device."
                )
            }
            if (!modelManager.verifyGgufHeader(modelFile)) {
                return@withContext AiInferenceOutcome.Unavailable(
                    "Model file \"$modelFileName\" failed GGUF header verification."
                )
            }

            if (!ensureModelLoaded(modelFile)) {
                return@withContext AiInferenceOutcome.Error(
                    "Failed to load \"$modelFileName\" into the on-device engine. Try a smaller quantized model or restart the app."
                )
            }

            val ctxId = loadedContextId
                ?: return@withContext AiInferenceOutcome.Error("Engine context was not initialized.")
            val engine = llamaAndroid
                ?: return@withContext AiInferenceOutcome.Error("Native engine instance unavailable.")

            synchronized(generatedBuffer) {
                generatedBuffer.setLength(0)
            }
            cancelRequested.set(false)
            lastTokenTimeMs = System.currentTimeMillis()

            val completionParams = hashMapOf<String, Any>(
                "prompt" to prompt,
                "n_predict" to MAX_PREDICT_TOKENS,
                "temperature" to 0.5,
                "top_p" to 0.9,
                "frequency_penalty" to 0.4,
                "stop" to arrayOf(stopToken),
                "emit_partial_completion" to true
            )

            return@withContext try {
                val result = engine.launchCompletion(ctxId, completionParams)
                if (cancelRequested.getAndSet(false)) {
                    return@withContext AiInferenceOutcome.Unavailable("Summary generation cancelled.")
                }
                val streamed = synchronized(generatedBuffer) { generatedBuffer.toString() }
                val fallbackText = (result?.get("text") as? String).orEmpty()
                val rawText = streamed.ifBlank { fallbackText }
                val cleaned = LocalModelCatalog.cleanGeneratedSummary(rawText, stopToken)

                if (cleaned.isEmpty()) {
                    AiInferenceOutcome.Error("On-device model returned an empty summary.")
                } else {
                    AiInferenceOutcome.Success(
                        StructuredSummaryResult(
                            summary = cleaned,
                            assignments = "",
                            pendingTasks = "",
                            subjects = "",
                            source = "On-device GGUF ($modelFileName)"
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "OutOfMemoryError during GGUF inference", e)
                releaseLoadedLocked()
                AiInferenceOutcome.Error("Not enough RAM to run \"$modelFileName\" on this device.")
            } catch (e: Exception) {
                Log.e(TAG, "GGUF inference failed for $modelFileName", e)
                AiInferenceOutcome.Error("On-device inference failed (${e.message ?: e.javaClass.simpleName}).")
            }
        }
    }

    /**
     * Signals the active inference run to stop and discard its result safely.
     * Note: `llamacpp-kotlin:0.4.0` completes the current native call before releasing the mutex.
     */
    fun requestCancel() {
        cancelRequested.set(true)
    }

    /**
     * Safely releases the loaded native context when the user deletes that model in Settings.
     * Waits for any active inference behind [engineMutex] so native memory is never freed mid-run.
     */
    suspend fun releaseModel(fileName: String) = engineMutex.withLock {
        withContext(engineDispatcher) {
            if (loadedModelName == fileName) {
                releaseLoadedLocked()
            }
        }
    }

    /**
     * Unloads any resident GGUF model from RAM (called on system low-memory warnings).
     * Non-blocking if inference is already running under [engineMutex].
     */
    suspend fun releaseAllIfIdle() {
        if (!engineMutex.tryLock()) return
        try {
            withContext(engineDispatcher) {
                if (loadedContextId != null) {
                    Log.i(TAG, "Releasing GGUF model \"$loadedModelName\" under memory pressure.")
                    releaseLoadedLocked()
                }
            }
        } finally {
            engineMutex.unlock()
        }
    }

    private fun ensureModelLoaded(modelFile: File): Boolean {
        if (loadedContextId != null && loadedModelName == modelFile.name) {
            return true
        }
        releaseLoadedLocked()

        val engine = llamaAndroid ?: LlamaAndroid(context.contentResolver).also { llamaAndroid = it }
        var detachedFd = -1
        return try {
            val modelUri = Uri.fromFile(modelFile)
            ParcelFileDescriptor.open(modelFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                detachedFd = pfd.detachFd()
            }

            val config = hashMapOf<String, Any>(
                "model" to modelUri.toString(),
                "model_fd" to detachedFd,
                "n_ctx" to CONTEXT_SIZE,
                "n_batch" to BATCH_SIZE,
                "n_threads" to maxOf(1, Runtime.getRuntime().availableProcessors() - 1),
                "use_mmap" to true,
                "use_mlock" to false,
                "embedding" to false
            )

            val result = engine.startEngine(config) { token ->
                synchronized(generatedBuffer) {
                    generatedBuffer.append(token)
                    lastTokenTimeMs = System.currentTimeMillis()
                }
            }

            val rawContextId = result?.get("contextId")
            val parsedContextId = when (rawContextId) {
                is Number -> rawContextId.toInt()
                is String -> rawContextId.toIntOrNull()
                else -> null
            }

            if (parsedContextId != null) {
                loadedContextId = parsedContextId
                loadedModelName = modelFile.name
                detachedFd = -1 // Ownership transferred to native engine
                true
            } else {
                closeDetachedFdQuietly(detachedFd)
                detachedFd = -1
                Log.e(TAG, "startEngine returned no contextId for ${modelFile.name}: $result")
                false
            }
        } catch (e: OutOfMemoryError) {
            closeDetachedFdQuietly(detachedFd)
            Log.e(TAG, "OutOfMemoryError loading ${modelFile.name}", e)
            false
        } catch (e: Exception) {
            closeDetachedFdQuietly(detachedFd)
            Log.e(TAG, "Failed to start llama engine for ${modelFile.name}", e)
            false
        }
    }

    private fun releaseLoadedLocked() {
        val ctxId = loadedContextId
        val engine = llamaAndroid
        if (ctxId != null && engine != null) {
            runCatching { engine.releaseContext(ctxId) }
                .onFailure { e -> Log.w(TAG, "Failed releasing llama context $ctxId", e) }
        }
        loadedContextId = null
        loadedModelName = null
    }

    private fun closeDetachedFdQuietly(fd: Int) {
        if (fd != -1) {
            runCatching { ParcelFileDescriptor.adoptFd(fd).close() }
        }
    }

    companion object {
        private const val TAG = "LlamaCppRuntimeBridge"
        private const val CONTEXT_SIZE = 1024
        private const val BATCH_SIZE = 512
        private const val MAX_PREDICT_TOKENS = 260
    }
}
