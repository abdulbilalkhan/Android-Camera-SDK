package com.appic.cameralib

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/** Decode, orient, resize and encode images without broad storage permissions. */
object CameraImageProcessor {
    fun decode(context: Context, uri: Uri, maxDimension: Int = 2400): Bitmap {
        require(maxDimension > 0)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Unable to open image URI" }
            BitmapFactory.decodeStream(input, null, bounds)
        }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported or invalid image" }
        var sample = 1
        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > maxDimension) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Unable to reopen image URI" }
            BitmapFactory.decodeStream(input, null, options)
        } ?: throw IllegalArgumentException("Unable to decode image")
        val orientation = context.contentResolver.openInputStream(uri).use { input ->
            input?.let { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
                ?: ExifInterface.ORIENTATION_NORMAL
        }
        return orient(bitmap, orientation)
    }

    /** Crop a rectangular region after validating all bounds. */
    fun crop(source: Bitmap, left: Int, top: Int, width: Int, height: Int): Bitmap {
        require(left >= 0 && top >= 0 && width > 0 && height > 0)
        require(left + width <= source.width && top + height <= source.height) { "Crop bounds exceed image dimensions" }
        return Bitmap.createBitmap(source, left, top, width, height)
    }

    fun resize(source: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        require(maxWidth > 0 && maxHeight > 0)
        val scale = min(1f, min(maxWidth.toFloat() / source.width, maxHeight.toFloat() / source.height))
        if (scale >= 1f) return source
        return Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1), true)
    }

    fun toBase64Jpeg(bitmap: Bitmap, quality: Int = 85, maxWidth: Int = 1600, maxHeight: Int = 1600): String {
        require(quality in 0..100)
        val scaled = resize(bitmap, maxWidth, maxHeight)
        return try {
            ByteArrayOutputStream().use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
                Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun orient(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = android.graphics.Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.preScale(-1f, 1f); matrix.postRotate(90f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.preScale(-1f, 1f); matrix.postRotate(270f) }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }
}
