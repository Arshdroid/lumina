package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import com.example.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ImageStorageUtils {
    private const val TAG = "ImageStorageUtils"

    fun drawableResForKey(key: String): Int? = when (key) {
        "img_event_wedding" -> R.drawable.img_event_wedding
        "img_event_concert" -> R.drawable.img_event_concert
        "img_event_gala" -> R.drawable.img_event_gala
        "img_scan_illustration" -> R.drawable.img_scan_illustration
        else -> null
    }

    suspend fun loadBitmapFromSource(
        context: Context,
        drawableKey: String = "",
        thumbnailBase64: String = "",
        localFileName: String = ""
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            if (localFileName.isNotBlank()) {
                val file = File(File(context.filesDir, "event_photos"), localFileName)
                if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath)?.let { return@withContext it }
                }
            }
            if (thumbnailBase64.isNotBlank()) {
                val bytes = Base64.decode(thumbnailBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { return@withContext it }
            }
            val resId = drawableResForKey(drawableKey)
            if (resId != null) {
                return@withContext BitmapFactory.decodeResource(context.resources, resId)
            }
            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load bitmap", e)
            null
        }
    }

    suspend fun decodeAndCompressUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 640
    ): Pair<Bitmap, String>? = withContext(Dispatchers.IO) {
        try {
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null

            val scaled = scaleBitmap(rawBitmap, maxDimension)
            val fileName = "lumina_${UUID.randomUUID()}.jpg"
            val dir = File(context.filesDir, "event_photos").apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { fos ->
                scaleBitmap(rawBitmap, 1440).compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }

            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 76, baos)
            val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            scaled to base64.take(240000)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode URI", e)
            null
        }
    }

    suspend fun saveLocalAndCompressUri(
        context: Context,
        uri: Uri
    ): Triple<Bitmap, String, String>? = withContext(Dispatchers.IO) {
        try {
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null

            val fileName = "lumina_${UUID.randomUUID()}.jpg"
            val dir = File(context.filesDir, "event_photos").apply { mkdirs() }
            val outFile = File(dir, fileName)
            val fullScaled = scaleBitmap(rawBitmap, 1440)
            FileOutputStream(outFile).use { fos ->
                fullScaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }

            val thumb = scaleBitmap(rawBitmap, 512)
            val baos = ByteArrayOutputStream()
            thumb.compress(Bitmap.CompressFormat.JPEG, 74, baos)
            val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP).take(240000)
            Triple(thumb, base64, fileName)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to store photo locally", e)
            null
        }
    }

    fun scaleBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap
        val ratio = minOf(maxDimension.toFloat() / width, maxDimension.toFloat() / height)
        val newWidth = (width * ratio).toInt().coerceAtLeast(1)
        val newHeight = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    fun rotateAndMirrorBitmap(bitmap: Bitmap, rotationDegrees: Int, mirrorHorizontally: Boolean): Bitmap {
        val matrix = Matrix().apply {
            if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
            if (mirrorHorizontally) postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    suspend fun savePhotoToDeviceGallery(
        context: Context,
        bitmap: Bitmap,
        displayName: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val safeName = "${displayName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}_${System.currentTimeMillis()}.jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Lumina")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Unable to create MediaStore entry"))
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success(uri)
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "Lumina"
                ).apply { mkdirs() }
                val file = File(dir, safeName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/jpeg"), null)
                Result.success(Uri.fromFile(file))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save photo to gallery", e)
            Result.failure(e)
        }
    }

    suspend fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        shareTitle: String,
        caption: String = ""
    ) {
        val uri = withContext(Dispatchers.IO) {
            val cacheDir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            val file = File(cacheDir, "lumina_share_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, shareTitle))
    }

    fun deleteLocalCachedFiles(context: Context) {
        try {
            File(context.cacheDir, "shared_images").deleteRecursively()
            File(context.cacheDir, "selfie_temp").deleteRecursively()
        } catch (e: Exception) {
            Log.w(TAG, "Failed cleaning cache files: ${e.message}")
        }
    }
}
