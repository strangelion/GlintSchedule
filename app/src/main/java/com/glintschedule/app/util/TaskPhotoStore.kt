package com.glintschedule.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Private photo storage helper for quick homework / blackboard captures.
 * All files strictly live inside `context.filesDir/task_photos/`.
 */
object TaskPhotoStore {
    private const val DIR_NAME = "task_photos"

    fun photosDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    fun createCaptureTarget(context: Context): Pair<File, Uri> {
        val file = File(photosDir(context), "hw_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    /**
     * Downsamples, EXIF-rotates upright, and compresses the captured JPEG in place.
     * Deletes the file and returns false if missing or empty (e.g., user cancelled camera).
     */
    fun compressCapturedFile(file: File, maxDim: Int = 1600): Boolean {
        if (!file.exists() || file.length() <= 0L) {
            runCatching { file.delete() }
            return false
        }
        return runCatching {
            val orientation = runCatching {
                ExifInterface(file.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val bitmap = decodeDownsampled(file.absolutePath, maxDim) ?: run {
                file.delete()
                return false
            }
            val rotated = rotateBitmap(bitmap, orientation)
            FileOutputStream(file).use { out ->
                rotated.compress(Bitmap.CompressFormat.JPEG, 84, out)
            }
            if (rotated !== bitmap) bitmap.recycle()
            rotated.recycle()
            true
        }.getOrElse {
            runCatching { file.delete() }
            false
        }
    }

    fun copyFromGalleryUri(context: Context, uri: Uri, maxDim: Int = 1600): String? {
        val target = File(photosDir(context), "hw_${System.currentTimeMillis()}.jpg")
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null

            FileOutputStream(target).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 84, out)
            }
            decoded.recycle()
            target.absolutePath
        }.getOrElse {
            runCatching { target.delete() }
            null
        }
    }

    fun decodeThumbnail(path: String, reqSizePx: Int = 320): Bitmap? =
        decodeDownsampled(path, reqSizePx)

    fun decodeFull(path: String, maxDim: Int = 1800): Bitmap? =
        decodeDownsampled(path, maxDim)

    fun deletePhoto(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path).canonicalFile
            val dir = photosDir(context).canonicalFile
            if (file.path.startsWith(dir.path) && file.exists()) {
                file.delete()
            }
        }
    }

    private fun decodeDownsampled(path: String, maxDim: Int): Bitmap? {
        val f = File(path)
        if (!f.exists() || f.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            }
            BitmapFactory.decodeFile(path, opts)
        }.getOrNull()
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        while (width / sample > maxDim * 2 || height / sample > maxDim * 2) {
            sample *= 2
        }
        return sample
    }

    private fun rotateBitmap(src: Bitmap, exifOrientation: Int): Bitmap {
        val degrees = when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return src
        }
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }
}
