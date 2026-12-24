package com.reviserevise.enhanced.data.ai

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Log
import com.reviserevise.enhanced.domain.ai.LocalModelCatalog
import com.reviserevise.enhanced.domain.ai.LocalModelSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

data class InstalledModelInfo(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val isValidGgufHeader: Boolean
)

sealed class ImportModelResult {
    data class Success(val model: InstalledModelInfo, val sha256Hex: String) : ImportModelResult()
    data class Error(val reason: String) : ImportModelResult()
}

/**
 * Manages app-private GGUF model files inside filesDir/models/.
 * Provides offline SAF import with streaming SHA-256 hashing, GGUF magic-byte validation,
 * free-space checks, ABI compatibility inspection, and path-safe deletion.
 */
class LocalModelManager(private val context: Context) {

    val modelsDir: File
        get() = File(context.filesDir, LocalModelCatalog.MODELS_DIR_NAME)

    fun isAbiSupported(): Boolean {
        return LocalModelCatalog.isAbiSupported(Build.SUPPORTED_ABIS.toList())
    }

    fun availableStorageBytes(): Long {
        return runCatching {
            val target = modelsDir.apply { mkdirs() }
            val stat = StatFs(target.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getActiveModelFileName(): String? {
        val installed = getInstalledModels()
        if (installed.isEmpty()) return null
        val saved = prefs.getString(KEY_ACTIVE_MODEL, null)
        return installed.firstOrNull { it.fileName == saved }?.fileName ?: installed.first().fileName
    }

    fun setActiveModelFileName(fileName: String) {
        prefs.edit().putString(KEY_ACTIVE_MODEL, fileName).apply()
    }

    fun getSnapshot(): LocalModelSnapshot {
        val installedList = getInstalledModels()
        val preferred = prefs.getString(KEY_ACTIVE_MODEL, null)
        val installed = installedList.firstOrNull { it.fileName == preferred } ?: installedList.firstOrNull()
        return LocalModelSnapshot(
            abiSupported = isAbiSupported(),
            installedModelName = installed?.fileName,
            installedModelSizeBytes = installed?.sizeBytes ?: 0L,
            isValidGgufHeader = installed?.isValidGgufHeader == true
        )
    }

    fun getInstalledModels(): List<InstalledModelInfo> {
        val dir = modelsDir
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("gguf", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                InstalledModelInfo(
                    fileName = file.name,
                    absolutePath = file.absolutePath,
                    sizeBytes = file.length(),
                    isValidGgufHeader = verifyGgufHeader(file)
                )
            }
            .orEmpty()
    }

    suspend fun importFromUri(
        uri: Uri,
        onProgress: (Int) -> Unit = {}
    ): ImportModelResult = withContext(Dispatchers.IO) {
        val dir = modelsDir
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext ImportModelResult.Error("Could not create local models folder.")
        }

        val (rawName, reportedSize) = queryDisplayNameAndSize(uri)
        val safeName = LocalModelCatalog.sanitizeFileName(rawName ?: "imported_model.gguf")
        if (reportedSize > 0L && !LocalModelCatalog.hasSufficientStorage(availableStorageBytes(), reportedSize)) {
            return@withContext ImportModelResult.Error(
                "Not enough free storage. Need at least ${LocalModelCatalog.formatBytes(reportedSize + LocalModelCatalog.SAFETY_BUFFER_BYTES)} free."
            )
        }

        val tempFile = File(dir, "$safeName.import.tmp")
        val finalFile = File(dir, safeName)

        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return@withContext ImportModelResult.Error("Could not open the selected model file.")

            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            var lastPercent = -1

            input.use { src ->
                FileOutputStream(tempFile).use { dst ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = src.read(buffer)
                        if (read == -1) break
                        dst.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        totalBytes += read
                        if (reportedSize > 0L) {
                            val percent = ((totalBytes * 100L) / reportedSize).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                    dst.flush()
                }
            }

            if (totalBytes < LocalModelCatalog.MIN_VALID_GGUF_BYTES) {
                tempFile.delete()
                return@withContext ImportModelResult.Error(
                    "Selected file is too small (${LocalModelCatalog.formatBytes(totalBytes)}) to be a valid GGUF model."
                )
            }
            if (!verifyGgufHeader(tempFile)) {
                tempFile.delete()
                return@withContext ImportModelResult.Error(
                    "Selected file does not have a valid GGUF header."
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            ImportModelResult.Success(
                model = InstalledModelInfo(
                    fileName = finalFile.name,
                    absolutePath = finalFile.absolutePath,
                    sizeBytes = finalFile.length(),
                    isValidGgufHeader = true
                ),
                sha256Hex = sha256
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed importing GGUF model from $uri", e)
            tempFile.delete()
            ImportModelResult.Error("Import failed (${e.message ?: e.javaClass.simpleName}).")
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    suspend fun deleteModel(fileName: String): Boolean = withContext(Dispatchers.IO) {
        val safeTarget = safeModelFile(fileName) ?: return@withContext false
        if (!safeTarget.exists()) return@withContext false
        val deleted = safeTarget.delete()
        if (deleted && prefs.getString(KEY_ACTIVE_MODEL, null) == fileName) {
            prefs.edit().remove(KEY_ACTIVE_MODEL).apply()
        }
        deleted
    }

    /**
     * Sweeps leftover partial model import/download temp files if killed mid-transfer.
     */
    fun cleanupOrphanedTempFiles() {
        runCatching {
            val cutoffMs = System.currentTimeMillis() - TEMP_STALE_MS
            modelsDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".tmp") && it.lastModified() < cutoffMs }
                ?.forEach { it.delete() }
        }
    }

    fun verifyGgufHeader(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 4L) return false
        return runCatching {
            val header = ByteArray(4)
            FileInputStream(file).use { input ->
                val read = input.read(header)
                read == 4 && LocalModelCatalog.hasGgufMagicBytes(header)
            }
        }.getOrDefault(false)
    }

    private fun safeModelFile(fileName: String): File? {
        return runCatching {
            val base = modelsDir.canonicalFile
            val candidate = File(modelsDir, LocalModelCatalog.sanitizeFileName(fileName)).canonicalFile
            if (candidate.path.startsWith(base.path + File.separator)) candidate else null
        }.getOrNull()
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String?, Long> {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null to -1L
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else -1L
                name to size
            } ?: (null to -1L)
        }.getOrDefault(null to -1L)
    }

    companion object {
        private const val TAG = "LocalModelManager"
        private const val PREFS_NAME = "revise_enhanced_prefs"
        private const val KEY_ACTIVE_MODEL = "active_gguf_model"
        private const val TEMP_STALE_MS = 2L * 60L * 60L * 1000L // 2 hours
    }
}
