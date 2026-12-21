package com.reviserevise.enhanced.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Stores topic images as downscaled, EXIF-rotated JPEGs inside app-private filesDir/topic_images/.
 * Replaces raw SQLite BLOBs and avoids CursorWindow (~2 MB) and TransactionTooLargeException crashes.
 */
class TopicImageStore(private val context: Context) {

    private val imagesDir: File
        get() = File(context.filesDir, IMAGES_DIR_NAME).apply { mkdirs() }

    /**
     * Imports an image from a content [Uri], downsamples it to at most [MAX_EDGE_PX],
     * applies EXIF rotation, writes atomically to app-private storage, and returns the file path.
     */
    suspend fun importFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return@withContext null

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE_PX)
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return@withContext null

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotated = rotateIfNeeded(decoded, orientation)
        val fileName = "${UUID.randomUUID()}.jpg"
        val tempFile = File(imagesDir, "$fileName.tmp")
        val finalFile = File(imagesDir, fileName)

        return@withContext try {
            FileOutputStream(tempFile).use { out ->
                if (!rotated.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    return@withContext null
                }
                out.flush()
            }
            if (tempFile.renameTo(finalFile)) {
                finalFile.absolutePath
            } else {
                tempFile.delete()
                null
            }
        } catch (_: Exception) {
            tempFile.delete()
            null
        } finally {
            if (rotated !== decoded) rotated.recycle()
            decoded.recycle()
        }
    }

    suspend fun decodeDownsampled(filePath: String, maxEdgePx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val file = safeImageFile(filePath) ?: return@withContext null
        if (!file.exists() || !file.isFile) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    suspend fun deleteFiles(paths: Collection<String>) = withContext(Dispatchers.IO) {
        for (path in paths) {
            safeImageFile(path)?.let { file ->
                if (file.exists()) file.delete()
            }
        }
    }

    private fun safeImageFile(path: String): File? {
        return runCatching {
            val base = imagesDir.canonicalFile
            val candidate = File(path).canonicalFile
            if (candidate.path.startsWith(base.path + File.separator)) candidate else null
        }.getOrNull()
    }

    private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    companion object {
        const val IMAGES_DIR_NAME = "topic_images"
        private const val MAX_EDGE_PX = 1600
        private const val JPEG_QUALITY = 82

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
