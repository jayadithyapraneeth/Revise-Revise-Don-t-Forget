package com.reviserevise.enhanced.background

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.reviserevise.enhanced.data.ai.LocalModelManager
import com.reviserevise.enhanced.domain.ai.GgufModelSpec
import com.reviserevise.enhanced.domain.ai.LocalModelCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Lifecycle-safe WorkManager worker for downloading an optional on-device GGUF model.
 * Replaces the original MVP's deprecated AsyncTask + cookie-scraping HttpURLConnection ModelDownloader.
 *
 * Guarantees:
 * - HTTPS-only URLs
 * - Pre-flight 64-bit ABI & free storage headroom checks
 * - Streaming progress via WorkManager data + foreground dataSync notification
 * - Cooperative cancellation (deletes partial .tmp file cleanly)
 * - GGUF 4-byte magic header + optional SHA-256 checksum verification before atomic rename
 */
class ModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val modelManager = LocalModelManager(appContext)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = inputData.getString(KEY_URL).orEmpty().trim()
        val rawName = inputData.getString(KEY_FILE_NAME).orEmpty()
        val expectedBytes = inputData.getLong(KEY_EXPECTED_BYTES, 0L)
        val expectedSha256 = inputData.getString(KEY_EXPECTED_SHA256)

        if (!modelManager.isAbiSupported()) {
            return@withContext fail("Device CPU architecture is 32-bit; local GGUF models require 64-bit arm64-v8a or x86_64.")
        }
        if (!LocalModelCatalog.isValidHttpsUrl(url)) {
            return@withContext fail("Only HTTPS download URLs are permitted.")
        }

        val safeName = LocalModelCatalog.sanitizeFileName(rawName)
        val requiredBytes = expectedBytes.coerceAtLeast(LocalModelCatalog.MIN_VALID_GGUF_BYTES)
        if (!LocalModelCatalog.hasSufficientStorage(modelManager.availableStorageBytes(), requiredBytes)) {
            return@withContext fail(
                "Not enough free space. Keep at least ${LocalModelCatalog.formatBytes(requiredBytes + LocalModelCatalog.SAFETY_BUFFER_BYTES)} free."
            )
        }

        val dir = modelManager.modelsDir
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext fail("Could not create local models folder.")
        }

        val tempFile = File(dir, "$safeName.download.tmp")
        val finalFile = File(dir, safeName)

        runCatching { setForeground(createForegroundInfo("Downloading $safeName", 0, indeterminate = true)) }

        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/octet-stream")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext fail("Download failed (HTTP ${response.code}).")
                }
                val body = response.body ?: return@withContext fail("Server returned an empty response.")
                val totalLength = body.contentLength().takeIf { it > 0L } ?: expectedBytes

                if (totalLength > 0L && !LocalModelCatalog.hasSufficientStorage(modelManager.availableStorageBytes(), totalLength)) {
                    return@withContext fail("Not enough free storage for ${LocalModelCatalog.formatBytes(totalLength)} model.")
                }

                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastReportedPercent = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (isStopped) {
                                tempFile.delete()
                                return@withContext Result.failure(workDataOf(KEY_ERROR to "Download cancelled."))
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read

                            if (totalLength > 0L) {
                                val percent = ((downloaded * 100L) / totalLength).toInt().coerceIn(0, 100)
                                if (percent != lastReportedPercent) {
                                    lastReportedPercent = percent
                                    setProgress(
                                        workDataOf(
                                            KEY_PROGRESS to percent,
                                            KEY_DOWNLOADED_BYTES to downloaded,
                                            KEY_TOTAL_BYTES to totalLength
                                        )
                                    )
                                    runCatching {
                                        setForeground(createForegroundInfo("Downloading $safeName", percent))
                                    }
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (downloaded < LocalModelCatalog.MIN_VALID_GGUF_BYTES) {
                    tempFile.delete()
                    return@withContext fail("Downloaded file is unexpectedly small (${LocalModelCatalog.formatBytes(downloaded)}).")
                }
                if (!modelManager.verifyGgufHeader(tempFile)) {
                    tempFile.delete()
                    return@withContext fail("Downloaded file failed GGUF header check.")
                }

                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                if (!LocalModelCatalog.matchesSha256(actualSha256, expectedSha256)) {
                    tempFile.delete()
                    return@withContext fail("Downloaded file failed SHA-256 checksum verification.")
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }

                Result.success(
                    workDataOf(
                        KEY_FILE_NAME to finalFile.name,
                        KEY_SHA256 to actualSha256,
                        KEY_TOTAL_BYTES to finalFile.length()
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Model download failed for $safeName", e)
            tempFile.delete()
            if (isStopped) {
                Result.failure(workDataOf(KEY_ERROR to "Download cancelled."))
            } else {
                fail("Download failed: ${e.message ?: e.javaClass.simpleName}")
            }
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private fun fail(message: String): Result {
        return Result.failure(workDataOf(KEY_ERROR to message))
    }

    private fun createForegroundInfo(title: String, percent: Int, indeterminate: Boolean = false): ForegroundInfo {
        val notification = NotificationHelper.buildModelDownloadNotification(
            context = applicationContext,
            title = title,
            progressPercent = percent,
            indeterminate = indeterminate
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val TAG = "ModelDownloadWorker"
        private const val NOTIFICATION_ID = 2002
        const val UNIQUE_WORK_NAME = "gguf_model_download"

        const val KEY_URL = "url"
        const val KEY_FILE_NAME = "file_name"
        const val KEY_EXPECTED_BYTES = "expected_bytes"
        const val KEY_EXPECTED_SHA256 = "expected_sha256"
        const val KEY_PROGRESS = "progress"
        const val KEY_DOWNLOADED_BYTES = "downloaded_bytes"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_SHA256 = "sha256"
        const val KEY_ERROR = "error"

        fun enqueue(context: Context, spec: GgufModelSpec) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setConstraints(constraints)
                .setInputData(
                    workDataOf(
                        KEY_URL to spec.downloadUrl,
                        KEY_FILE_NAME to spec.fileName,
                        KEY_EXPECTED_BYTES to spec.approximateSizeBytes,
                        KEY_EXPECTED_SHA256 to (spec.expectedSha256 ?: "")
                    )
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
