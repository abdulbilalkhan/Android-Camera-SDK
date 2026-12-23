package com.appic.cameralib

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

/** Shared-gallery saving using MediaStore and scoped storage. */
object CameraMediaStore {
    @Throws(IOException::class)
    fun saveImage(context: Context, bitmap: Bitmap, displayName: String, quality: Int = 92): Uri {
        require(quality in 0..100)
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Shared-gallery saving through this helper requires Android 10+. On older Android versions use appSpecificImageFile or implement a host-app permission flow."
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, ensureExtension(displayName, ".jpg"))
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/CameraLib")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore could not create an image entry")
        try {
            resolver.openOutputStream(uri, "w").use { output ->
                if (output == null || !bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                    throw IOException("Unable to encode image")
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            }
            return uri
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
    }

    /** Private app-specific destination; does not need storage permission. */
    fun appSpecificImageFile(context: Context, fileName: String): File {
        val directory = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?: context.filesDir.resolve("Pictures")
        if (!directory.exists() && !directory.mkdirs()) throw IOException("Unable to create image directory")
        return File(directory, ensureExtension(fileName, ".jpg"))
    }

    private fun ensureExtension(name: String, extension: String): String =
        if (name.endsWith(extension, ignoreCase = true)) name else name + extension
}
