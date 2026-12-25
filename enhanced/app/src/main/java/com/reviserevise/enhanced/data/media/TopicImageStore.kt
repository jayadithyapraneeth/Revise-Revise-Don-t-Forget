package com.reviserevise.enhanced.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

sealed class ImportImageResult {
    data class Success(val path: String) : ImportImageResult()
    data class Error(val reason: String) : ImportImageResult()
}

/**
 * Stores topic images as downscaled, EXIF-oriented JPEGs inside app-private filesDir/topic_images/.
 * Replaces raw SQLite BLOBs and avoids CursorWindow (~2 MB) and TransactionTooLargeException crashes.
 */
class TopicImageStore(private val context: Context) {

    private val imagesDir: File
        get() = File(context.filesDir, IMAGES_DIR_NAME)

    /**
     * Imports an image from a content [Uri] by copying the stream once to a local temp file,
     * decoding safely (BitmapFactory with API 28+ ImageDecoder fallback), applying EXIF orientation,
     * and saving a downscaled JPEG to app-private storage.
     */
    suspend fun importFromUri(uri: Uri): ImportImageResult = withContext(Dispatchers.IO) {
        val dir = imagesDir
        if (!dir.exists() && !dir.mkdirs()) {
            Log.e(TAG, "Failed to create image storage directory: ${dir.absolutePath}")
            return@withContext ImportImageResult.Error("Could not create local image folder.")
        }

        val token = UUID.randomUUID().toString()
        val sourceFile = File(context.cacheDir, "import_$token.src")
        val tempFile = File(dir, "$token.jpg.tmp")
        val finalFile = File(dir, "$token.jpg")

        var decoded: Bitmap? = null
        var transformed: Bitmap? = null

        try {
            // Read the picker URI stream exactly once into a local file.
            // Some Photo Picker and document-provider URIs fail if opened multiple times.
            val copiedBytes = try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(sourceFile).use { output ->
                        val count = input.copyTo(output)
                        output.flush()
                        count
                    }
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "Permission denied reading image URI: $uri", e)
                return@withContext ImportImageResult.Error("Permission denied while reading the selected image.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed copying image stream from URI: $uri", e)
                return@withContext ImportImageResult.Error(
                    "Could not read the selected image (${e.message ?: e.javaClass.simpleName})."
                )
            }

            if (copiedBytes == null) {
                Log.e(TAG, "ContentResolver returned null InputStream for URI: $uri")
                return@withContext ImportImageResult.Error("The selected image could not be opened.")
            }
            if (copiedBytes <= 0L || !sourceFile.exists() || sourceFile.length() == 0L) {
                Log.e(TAG, "Copied image file was empty for URI: $uri (bytes=$copiedBytes)")
                return@withContext ImportImageResult.Error("The selected image file is empty.")
            }

            val decodedImage = decodeLocalImage(sourceFile, MAX_EDGE_PX)
                ?: return@withContext ImportImageResult.Error(
                    "Unsupported or unreadable image format. Try a JPEG or PNG photo."
                )

            decoded = decodedImage.bitmap
            transformed = if (decodedImage.exifAlreadyApplied) {
                decoded
            } else {
                val orientation = runCatching {
                    ExifInterface(sourceFile.absolutePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                applyExifOrientation(decoded, orientation)
            }

            val compressed = FileOutputStream(tempFile).use { out ->
                val ok = transformed.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.flush()
                ok
            }
            if (!compressed || !tempFile.exists() || tempFile.length() == 0L) {
                Log.e(TAG, "JPEG compression failed for URI: $uri")
                return@withContext ImportImageResult.Error("Could not compress the selected image.")
            }

            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            if (!finalFile.exists() || finalFile.length() == 0L) {
                Log.e(TAG, "Final image file missing after write: ${finalFile.absolutePath}")
                return@withContext ImportImageResult.Error("Could not save the image to app storage.")
            }

            ImportImageResult.Success(finalFile.absolutePath)
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "OutOfMemoryError while importing image: $uri", e)
            ImportImageResult.Error("This image is too large to process on this device.")
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error while importing image: $uri", e)
            ImportImageResult.Error("Could not attach image (${e.message ?: e.javaClass.simpleName}).")
        } finally {
            if (transformed != null && transformed !== decoded && !transformed.isRecycled) {
                transformed.recycle()
            }
            if (decoded != null && !decoded.isRecycled) {
                decoded.recycle()
            }
            if (sourceFile.exists()) sourceFile.delete()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    suspend fun decodeDownsampled(filePath: String, maxEdgePx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val file = safeImageFile(filePath) ?: return@withContext null
        if (!file.exists() || !file.isFile) return@withContext null
        return@withContext try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "OutOfMemoryError decoding image: ${file.name}", e)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed decoding image: ${file.name}", e)
            null
        }
    }

    /**
     * Creates a temporary FileProvider URI for delegating photo capture to the system camera.
     */
    fun createCameraCaptureUri(): Pair<File, Uri>? = runCatching {
        val captureDir = File(context.cacheDir, CAMERA_CAPTURE_DIR_NAME)
        if (!captureDir.exists()) captureDir.mkdirs()
        val tempFile = File(captureDir, "cam_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, fileProviderAuthority(), tempFile)
        tempFile to uri
    }.onFailure { e ->
        Log.e(TAG, "Failed to create camera capture URI", e)
    }.getOrNull()

    /**
     * Returns shareable FileProvider content URIs for valid saved topic images only.
     */
    fun getShareableImageUris(paths: Collection<String>): ArrayList<Uri> {
        val uris = ArrayList<Uri>()
        for (path in paths) {
            val file = safeImageFile(path) ?: continue
            if (!file.exists() || !file.isFile) continue
            runCatching {
                FileProvider.getUriForFile(context, fileProviderAuthority(), file)
            }.onSuccess { uris.add(it) }
        }
        return uris
    }

    private fun fileProviderAuthority(): String = "${context.packageName}.fileprovider"

    /**
     * Sweeps leftover temporary import and camera-capture files if the app was killed mid-import.
     */
    fun cleanupOrphanedTempFiles() {
        runCatching {
            val cutoffMs = System.currentTimeMillis() - TEMP_STALE_MS
            context.cacheDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("import_") && it.name.endsWith(".src") && it.lastModified() < cutoffMs }
                ?.forEach { it.delete() }
            File(context.cacheDir, CAMERA_CAPTURE_DIR_NAME).listFiles()
                ?.filter { it.isFile && it.lastModified() < cutoffMs }
                ?.forEach { it.delete() }
            imagesDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".tmp") && it.lastModified() < cutoffMs }
                ?.forEach { it.delete() }
        }
    }

    fun getCaption(filePath: String): String {
        val key = captionKeyFor(filePath) ?: return ""
        return captionPrefs.getString(key, "").orEmpty()
    }

    fun saveCaption(filePath: String, rawCaption: String): String {
        val key = captionKeyFor(filePath) ?: return ""
        val normalized = normalizeCaption(rawCaption)
        val editor = captionPrefs.edit()
        if (normalized.isEmpty()) {
            editor.remove(key)
        } else {
            editor.putString(key, normalized)
        }
        editor.apply()
        return normalized
    }

    fun removeCaptions(paths: Collection<String>) {
        if (paths.isEmpty()) return
        val editor = captionPrefs.edit()
        var changed = false
        for (path in paths) {
            val key = captionKeyFor(path) ?: continue
            if (captionPrefs.contains(key)) {
                editor.remove(key)
                changed = true
            }
        }
        if (changed) editor.apply()
    }

    suspend fun deleteFiles(paths: Collection<String>) = withContext(Dispatchers.IO) {
        removeCaptions(paths)
        for (path in paths) {
            safeImageFile(path)?.let { file ->
                if (file.exists()) file.delete()
            }
        }
    }

    private data class DecodedImage(
        val bitmap: Bitmap,
        val exifAlreadyApplied: Boolean
    )

    private fun decodeLocalImage(sourceFile: File, maxEdgePx: Int): DecodedImage? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)

        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
            }
            val bitmap = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOptions)
            if (bitmap != null) {
                return DecodedImage(bitmap = bitmap, exifAlreadyApplied = false)
            }
        }

        // Fallback to ImageDecoder on API 28+ (supports HEIC/HEIF/AVIF/modern WebP reliably).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val fallback = runCatching {
                val source = ImageDecoder.createSource(sourceFile)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val sample = calculateInSampleSize(info.size.width, info.size.height, maxEdgePx)
                    if (sample > 1) {
                        decoder.setTargetSampleSize(sample)
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "ImageDecoder fallback failed for ${sourceFile.name}", e)
            }.getOrNull()

            if (fallback != null) {
                return DecodedImage(bitmap = fallback, exifAlreadyApplied = true)
            }
        }

        return null
    }

    private fun safeImageFile(path: String): File? {
        return runCatching {
            val base = imagesDir.canonicalFile
            val candidate = File(path).canonicalFile
            if (candidate.path.startsWith(base.path + File.separator)) candidate else null
        }.getOrNull()
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.postRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(-90f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private val captionPrefs by lazy {
        context.getSharedPreferences(CAPTION_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun captionKeyFor(filePath: String): String? = safeImageFile(filePath)?.name

    companion object {
        private const val TAG = "TopicImageStore"
        const val IMAGES_DIR_NAME = "topic_images"
        const val CAMERA_CAPTURE_DIR_NAME = "camera_captures"
        private const val CAPTION_PREFS_NAME = "topic_image_captions"
        const val MAX_CAPTION_LENGTH = 1000
        private const val MAX_EDGE_PX = 1600
        private const val JPEG_QUALITY = 82
        private const val TEMP_STALE_MS = 60L * 60L * 1000L // 1 hour

        fun normalizeCaption(raw: String): String {
            return raw
                .replace('\r', ' ')
                .replace('\n', ' ')
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(MAX_CAPTION_LENGTH)
        }

        internal fun calculateInSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
            var sampleSize = 1
            val longest = maxOf(width, height)
            while (longest / sampleSize > maxEdgePx) {
                sampleSize *= 2
            }
            return sampleSize
        }
    }
}
