package com.glintschedule.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

data class EncodedImageAttachment(
    val base64Jpeg: String,
    val jpegBytes: ByteArray,
    val width: Int,
    val height: Int
)

/**
 * Downscales selected gallery images to <=1440px JPEG (quality 82) for fast,
 * OOM-safe multimodal uploads to OpenAI (o/) and Anthropic (a/) vision models.
 */
object ImageAttachmentEncoder {
    private const val MAX_EDGE_PX = 1440
    private const val JPEG_QUALITY = 82

    suspend fun encodeFromUri(context: Context, uri: Uri): Result<EncodedImageAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                val srcW = bounds.outWidth
                val srcH = bounds.outHeight
                if (srcW <= 0 || srcH <= 0) {
                    throw IllegalArgumentException("无法读取图片尺寸，请换一张图片")
                }

                var sample = 1
                while (max(srcW, srcH) / sample > MAX_EDGE_PX * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: throw IllegalArgumentException("图片解码失败")

                val rotated = applyExifOrientation(context, uri, decoded)
                val scaled = scaleDownIfNeeded(rotated, MAX_EDGE_PX)
                if (scaled !== rotated && rotated !== decoded) rotated.recycle()
                if (rotated !== decoded) decoded.recycle()

                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                val bytes = out.toByteArray()
                val w = scaled.width
                val h = scaled.height
                scaled.recycle()

                EncodedImageAttachment(
                    base64Jpeg = Base64.encodeToString(bytes, Base64.NO_WRAP),
                    jpegBytes = bytes,
                    width = w,
                    height = h
                )
            }
        }

    suspend fun encodeFile(file: File): Result<EncodedImageAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists() || file.length() <= 0L) {
                    throw IllegalArgumentException("照片文件不存在或为空")
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val srcW = bounds.outWidth
                val srcH = bounds.outHeight
                if (srcW <= 0 || srcH <= 0) {
                    throw IllegalArgumentException("无法读取照片尺寸")
                }
                var sample = 1
                while (max(srcW, srcH) / sample > MAX_EDGE_PX * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
                    ?: throw IllegalArgumentException("照片解码失败")
                val orientation = runCatching {
                    ExifInterface(file.absolutePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                val matrix = Matrix()
                val rotated = when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> { matrix.postRotate(90f); Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true) }
                    ExifInterface.ORIENTATION_ROTATE_180 -> { matrix.postRotate(180f); Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true) }
                    ExifInterface.ORIENTATION_ROTATE_270 -> { matrix.postRotate(270f); Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true) }
                    else -> decoded
                }
                val scaled = scaleDownIfNeeded(rotated, MAX_EDGE_PX)
                if (scaled !== rotated && rotated !== decoded) rotated.recycle()
                if (rotated !== decoded) decoded.recycle()

                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                val bytes = out.toByteArray()
                val w = scaled.width
                val h = scaled.height
                scaled.recycle()

                EncodedImageAttachment(
                    base64Jpeg = Base64.encodeToString(bytes, Base64.NO_WRAP),
                    jpegBytes = bytes,
                    width = w,
                    height = h
                )
            }
        }

    private fun applyExifOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxEdge: Int): Bitmap {
        val largest = max(src.width, src.height)
        if (largest <= maxEdge) return src
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val dstW = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val dstH = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, dstW, dstH, true)
    }
}
