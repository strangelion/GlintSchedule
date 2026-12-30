package com.glintschedule.app.control

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.glintschedule.app.ai.EncodedImageAttachment
import com.glintschedule.app.ai.ImageAttachmentEncoder

data class ScreenshotMeta(
    val mediaId: Long,
    val displayName: String,
    val dateAddedSec: Long,
    val width: Int,
    val height: Int
)

/**
 * Reads only user screenshots from MediaStore (strictly filtered to Screenshots/截屏 folders).
 * Zero background scanning; runs only when explicitly invoked by the in-app AI assistant.
 */
object DeviceScreenshotReader {
    fun requiredPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, requiredPermission()) == PackageManager.PERMISSION_GRANTED

    fun listRecentScreenshots(context: Context, limit: Int = 5): List<ScreenshotMeta> {
        if (!hasPermission(context)) return emptyList()
        val safeLimit = limit.coerceIn(1, 8)
        val result = mutableListOf<ScreenshotMeta>()

        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext() && result.size < safeLimit) {
                    val name = cursor.getString(nameCol).orEmpty()
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty() else ""
                    val relPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                    if (!isScreenshotEntry(name, bucket, relPath)) continue

                    result.add(
                        ScreenshotMeta(
                            mediaId = cursor.getLong(idCol),
                            displayName = name,
                            dateAddedSec = cursor.getLong(dateCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol)
                        )
                    )
                }
            }
        }
        return result
    }

    suspend fun loadScreenshotAsAttachment(
        context: Context,
        mediaId: Long?
    ): Result<Pair<ScreenshotMeta, EncodedImageAttachment>> {
        if (!hasPermission(context)) {
            return Result.failure(SecurityException("尚未授予相册/图片读取权限，请在 AI 配置面板中开启并授权"))
        }
        val target = if (mediaId != null) {
            listRecentScreenshots(context, limit = 8).firstOrNull { it.mediaId == mediaId }
                ?: ScreenshotMeta(mediaId, "screenshot_$mediaId", 0L, 0, 0)
        } else {
            listRecentScreenshots(context, limit = 1).firstOrNull()
                ?: return Result.failure(IllegalStateException("未在「截屏 / Screenshots」相册中找到最近截图"))
        }
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, target.mediaId)
        val encoded = ImageAttachmentEncoder.encodeFromUri(context, uri)
        return encoded.map { target to it }
    }

    private fun isScreenshotEntry(name: String, bucket: String, relPath: String): Boolean {
        val combined = "$name $bucket $relPath".lowercase()
        return combined.contains("screenshot") ||
            combined.contains("screen_shot") ||
            combined.contains("截屏") ||
            combined.contains("截图")
    }
}
