package com.example.data.local

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class RenderedVideoItem(
    val id: String,
    val contentUri: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val dateAddedSec: Long,
    val thumbnailPath: String?
) {
    val durationFormatted: String
        get() {
            val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
            val m = totalSec / 60L
            val s = totalSec % 60L
            return String.format(Locale.US, "%d:%02d", m, s)
        }

    val resolutionLabel: String
        get() = when {
            width >= 1080 || height >= 1920 -> "1080p"
            width >= 720 || height >= 1280 -> "720p"
            width > 0 && height > 0 -> "${width}×${height}"
            else -> "HD"
        }

    val sizeFormatted: String
        get() {
            if (sizeBytes <= 0L) return "-"
            val mb = sizeBytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
            else String.format(Locale.US, "%.0f KB", sizeBytes / 1024.0)
        }
}

/**
 * Loads rendered KinetiCode MP4 videos saved in `Movies/KinetiCode` via scoped MediaStore
 * (zero storage permissions required on Android 10+ for app-owned media) and caches crisp
 * vertical 9:16 thumbnails via MediaMetadataRetriever.
 */
object RenderedVideoGallery {

    suspend fun loadRenderedVideos(
        context: Context,
        extraRecentUri: String? = null,
        extraRecentName: String? = null
    ): List<RenderedVideoItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<RenderedVideoItem>()
        val seenUris = mutableSetOf<String>()
        val thumbDir = File(context.cacheDir, "render_gallery_thumbs").apply { mkdirs() }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val projection = arrayOf(
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.DURATION,
                    MediaStore.Video.Media.SIZE,
                    MediaStore.Video.Media.WIDTH,
                    MediaStore.Video.Media.HEIGHT,
                    MediaStore.Video.Media.DATE_ADDED,
                    MediaStore.Video.Media.RELATIVE_PATH
                )
                val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
                val selectionArgs = arrayOf("%KinetiCode%")
                val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                    val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

                    var count = 0
                    while (cursor.moveToNext() && count < 36) {
                        val id = cursor.getLong(idCol)
                        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                        val uriStr = uri.toString()
                        val name = cursor.getString(nameCol) ?: "kineticode_$id.mp4"
                        var durationMs = cursor.getLong(durCol)
                        val sizeBytes = cursor.getLong(sizeCol)
                        var width = cursor.getInt(wCol)
                        var height = cursor.getInt(hCol)
                        val dateAdded = cursor.getLong(dateCol)

                        val thumbFile = File(thumbDir, "ms_${id}.jpg")
                        var fps = inferFpsFromName(name)
                        if (!thumbFile.exists() || width <= 0 || durationMs <= 0L || fps <= 0) {
                            val probed = probeVideoAndSaveThumb(context, uri, thumbFile)
                            if (width <= 0 && probed.width > 0) width = probed.width
                            if (height <= 0 && probed.height > 0) height = probed.height
                            if (durationMs <= 0L && probed.durationMs > 0L) durationMs = probed.durationMs
                            if (probed.fps > 0) fps = probed.fps
                        }
                        if (fps <= 0) fps = 60

                        seenUris.add(uriStr)
                        items.add(
                            RenderedVideoItem(
                                id = "ms_$id",
                                contentUri = uriStr,
                                displayName = name,
                                durationMs = durationMs,
                                sizeBytes = sizeBytes,
                                width = width,
                                height = height,
                                fps = fps,
                                dateAddedSec = dateAdded,
                                thumbnailPath = thumbFile.takeIf { it.exists() }?.absolutePath
                            )
                        )
                        count++
                    }
                }
            }
        }

        // Also include the most recent SAF/saved video URI if not already present in MediaStore results
        if (!extraRecentUri.isNullOrBlank() && extraRecentUri !in seenUris) {
            runCatching {
                val uri = Uri.parse(extraRecentUri)
                val safeKey = extraRecentUri.hashCode().toUInt().toString(16)
                val thumbFile = File(thumbDir, "recent_$safeKey.jpg")
                val probed = probeVideoAndSaveThumb(context, uri, thumbFile)
                val name = extraRecentName?.ifBlank { "KinetiCode_Video.mp4" } ?: "KinetiCode_Video.mp4"
                items.add(
                    0,
                    RenderedVideoItem(
                        id = "recent_$safeKey",
                        contentUri = extraRecentUri,
                        displayName = name,
                        durationMs = probed.durationMs,
                        sizeBytes = probed.sizeBytes,
                        width = probed.width,
                        height = probed.height,
                        fps = probed.fps.takeIf { it > 0 } ?: inferFpsFromName(name).takeIf { it > 0 } ?: 120,
                        dateAddedSec = System.currentTimeMillis() / 1000L,
                        thumbnailPath = thumbFile.takeIf { it.exists() }?.absolutePath
                    )
                )
            }
        }

        items
    }

    private data class ProbedVideo(
        val width: Int = 0,
        val height: Int = 0,
        val durationMs: Long = 0L,
        val fps: Int = 0,
        val sizeBytes: Long = 0L
    )

    private fun probeVideoAndSaveThumb(context: Context, uri: Uri, thumbFile: File): ProbedVideo {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val width = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val captureFps = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()
                ?.toInt() ?: 0

            if (!thumbFile.exists()) {
                // Grab a visually rich frame ~35% into the video so the curved VS Code screen is clearly visible
                val targetUs = if (durMs > 1500L) (durMs * 350L) else 500_000L
                val frame = mmr.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: mmr.getFrameAtTime(0L)
                if (frame != null) {
                    val scaled = scaleBitmapForThumb(frame, maxW = 360)
                    thumbFile.outputStream().use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    if (scaled !== frame) scaled.recycle()
                    frame.recycle()
                }
            }
            ProbedVideo(width = width, height = height, durationMs = durMs, fps = captureFps)
        } catch (_: Throwable) {
            ProbedVideo()
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun scaleBitmapForThumb(src: Bitmap, maxW: Int): Bitmap {
        if (src.width <= maxW) return src
        val ratio = maxW.toFloat() / src.width.toFloat()
        val newH = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxW, newH, true)
    }

    private fun inferFpsFromName(name: String): Int {
        val low = name.lowercase(Locale.US)
        return when {
            "120fps" in low || "120_fps" in low -> 120
            "60fps" in low || "60_fps" in low -> 60
            else -> 0
        }
    }
}
