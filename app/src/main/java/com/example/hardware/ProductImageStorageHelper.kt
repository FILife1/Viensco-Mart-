package com.example.hardware

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

@Singleton
class ProductImageStorageHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val MAX_IMAGE_EDGE_PX = 800
        private const val JPEG_QUALITY = 85
        private const val IMAGES_DIR_NAME = "product_images"
    }

    private fun ensureImagesDir(): File {
        val dir = File(context.filesDir, IMAGES_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    suspend fun saveFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            } ?: throw IllegalStateException("Unable to read selected image.")

            val sampleSize = computeInSampleSize(boundsOptions.outWidth, boundsOptions.outHeight)
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: throw IllegalStateException("Unable to decode selected image.")

            val oriented = context.contentResolver.openInputStream(uri)?.use { stream ->
                applyExifOrientation(decoded, ExifInterface(stream))
            } ?: decoded

            compressAndSaveBitmap(oriented)
        }
    }

    suspend fun saveJpegBytes(jpegBytes: ByteArray): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, boundsOptions)

            val sampleSize = computeInSampleSize(boundsOptions.outWidth, boundsOptions.outHeight)
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, decodeOptions)
                ?: throw IllegalStateException("Captured image could not be decoded.")

            val oriented = ByteArrayInputStream(jpegBytes).use { stream ->
                applyExifOrientation(decoded, ExifInterface(stream))
            }
            compressAndSaveBitmap(oriented)
        }
    }

    suspend fun saveBitmap(bitmap: Bitmap): Result<String> = withContext(Dispatchers.IO) {
        runCatching { compressAndSaveBitmap(bitmap) }
    }

    private fun compressAndSaveBitmap(source: Bitmap): String {
        val scaled = scaleDownIfNeeded(source)
        val outFile = File(ensureImagesDir(), "prod_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { out ->
            val ok = scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            if (!ok) {
                throw IllegalStateException("Failed to compress product photo.")
            }
        }
        if (scaled !== source) {
            scaled.recycle()
        }
        return outFile.absolutePath
    }

    private fun computeInSampleSize(width: Int, height: Int): Int {
        var sampleSize = 1
        val maxEdge = max(width, height)
        if (maxEdge > MAX_IMAGE_EDGE_PX) {
            while (maxEdge / sampleSize > MAX_IMAGE_EDGE_PX * 2) {
                sampleSize *= 2
            }
        }
        return sampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val maxEdge = max(width, height)
        if (maxEdge <= MAX_IMAGE_EDGE_PX || maxEdge <= 0) return bitmap

        val ratio = MAX_IMAGE_EDGE_PX.toFloat() / maxEdge.toFloat()
        val targetW = (width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, exif: ExifInterface): Bitmap {
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }
}
