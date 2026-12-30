package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

private const val TAG = "ImageStorageHelper"
private const val MAX_IMAGE_DIMENSION = 1400
private const val JPEG_QUALITY = 88

class ImageStorageHelper(private val context: Context) {
    private val savedScansDir: File
        get() = File(context.filesDir, "saved_scans").apply { if (!exists()) mkdirs() }

    private val captureCacheDir: File
        get() = File(context.cacheDir, "scans").apply { if (!exists()) mkdirs() }

    fun createCameraCaptureUri(): Uri {
        val file = File(captureCacheDir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun loadAndPersistFromUri(uri: Uri): Pair<Bitmap, String> = withContext(Dispatchers.IO) {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Unable to open image stream from selected URI.")
        val bitmap = decodeSampledBitmap(rawBytes)
            ?: throw IllegalStateException("Selected file is not a valid image.")
        val savedPath = persistBitmap(bitmap)
        bitmap to savedPath
    }

    suspend fun loadAndPersistFromDrawable(@DrawableRes drawableRes: Int, tag: String): Pair<Bitmap, String> =
        withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, drawableRes, opts)
            opts.inSampleSize = calculateInSampleSize(opts.outWidth, opts.outHeight, MAX_IMAGE_DIMENSION)
            opts.inJustDecodeBounds = false
            val decoded = BitmapFactory.decodeResource(context.resources, drawableRes, opts)
                ?: throw IllegalStateException("Could not load bundled reference study.")
            val scaled = scaleDownIfNeeded(decoded, MAX_IMAGE_DIMENSION)
            val file = File(savedScansDir, "sample_${tag}_${UUID.randomUUID().toString().take(6)}.jpg")
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            scaled to file.absolutePath
        }

    suspend fun loadBitmapFromPath(path: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            if (!file.exists()) return@withContext null
            val bytes = file.readBytes()
            decodeSampledBitmap(bytes)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load bitmap from path=$path", e)
            null
        }
    }

    suspend fun deleteLocalImage(path: String) = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            if (file.exists() && file.canonicalPath.startsWith(savedScansDir.canonicalPath)) {
                file.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete local image $path", e)
        }
    }

    private fun persistBitmap(bitmap: Bitmap): String {
        val file = File(savedScansDir, "scan_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        return file.absolutePath
    }

    private fun decodeSampledBitmap(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIMENSION)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return scaleDownIfNeeded(decoded, MAX_IMAGE_DIMENSION)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        val largest = max(width, height)
        if (largest > maxDim) {
            while ((largest / sample) > maxDim * 1.5f) {
                sample *= 2
            }
        }
        return sample
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val matrix = Matrix().apply { postScale(ratio, ratio) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
