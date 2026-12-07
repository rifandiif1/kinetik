package com.example.data.remote

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

/**
 * Multi-connection segmented HTTP downloader (Range requests) + MediaStore direct video saver.
 * Uses up to [threadCount] parallel HTTP connections when the storage server supports Accept-Ranges
 * (e.g., GitHub Actions Azure Blob signed artifact URLs).
 */
object MultiConnectionTransfer {

    private const val MIN_PARALLEL_BYTES = 1024L * 1024L // 1 MB threshold for segmented download
    private const val IO_BUFFER_SIZE = 64 * 1024 // 64 KB buffer per stream

    suspend fun downloadFileParallel(
        baseClient: OkHttpClient,
        url: String,
        authHeader: String?,
        destFile: File,
        threadCount: Int = 6,
        acceptHeader: String? = null,
        onProgress: (percent: Int, speedMbps: Double, modeLabel: String) -> Unit
    ) = downloadFileParallelDetailed(
        baseClient = baseClient,
        url = url,
        authHeader = authHeader,
        destFile = destFile,
        threadCount = threadCount,
        acceptHeader = acceptHeader
    ) { percent, speedMbps, modeLabel, _, _ ->
        onProgress(percent, speedMbps, modeLabel)
    }

    suspend fun downloadFileParallelDetailed(
        baseClient: OkHttpClient,
        url: String,
        authHeader: String?,
        destFile: File,
        threadCount: Int = 6,
        acceptHeader: String? = null,
        onProgress: (percent: Int, speedMbps: Double, modeLabel: String, downloadedBytes: Long, totalBytes: Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        // 1. Resolve up to 5 redirects cleanly so GitHub's Bearer token is NOT forwarded to signed CDN/Azure Blob URLs
        val noRedirectClient = baseClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        var targetUrl = url
        var useAuthOnTarget = !authHeader.isNullOrBlank()

        for (hop in 0 until 5) {
            val probeRedirectReq = Request.Builder()
                .url(targetUrl)
                .apply {
                    if (useAuthOnTarget && !authHeader.isNullOrBlank()) header("Authorization", authHeader)
                    if (useAuthOnTarget && !acceptHeader.isNullOrBlank()) header("Accept", acceptHeader)
                }
                .get()
                .build()

            var nextUrl: String? = null
            noRedirectClient.newCall(probeRedirectReq).execute().use { resp ->
                if (resp.code in 300..399) {
                    val loc = resp.header("Location")
                    if (!loc.isNullOrBlank()) {
                        nextUrl = loc
                    }
                } else if (!resp.isSuccessful) {
                    error("Gagal mengakses file (HTTP ${resp.code}).")
                }
            }
            if (nextUrl != null) {
                targetUrl = nextUrl!!
                useAuthOnTarget = false // Pre-signed CDN/Azure URL carries its own SAS token
            } else {
                break
            }
        }

        // 2. Probe Content-Length & Range support with a 1-byte Range request (more reliable than HEAD on signed URLs)
        var totalLength = -1L
        var supportsRanges = false
        val rangeProbeReq = Request.Builder()
            .url(targetUrl)
            .apply {
                if (useAuthOnTarget && !authHeader.isNullOrBlank()) header("Authorization", authHeader)
                if (useAuthOnTarget && !acceptHeader.isNullOrBlank()) header("Accept", acceptHeader)
            }
            .header("Range", "bytes=0-0")
            .get()
            .build()

        baseClient.newCall(rangeProbeReq).execute().use { resp ->
            if (resp.code == 206) {
                supportsRanges = true
                val contentRange = resp.header("Content-Range") // e.g. "bytes 0-0/12345678"
                totalLength = contentRange?.substringAfter('/')?.toLongOrNull() ?: -1L
            } else if (resp.isSuccessful) {
                totalLength = resp.body?.contentLength() ?: -1L
            } else {
                error("Gagal membaca ukuran artifact (HTTP ${resp.code}).")
            }
        }

        val startTimeNs = System.nanoTime()
        val downloadedBytes = AtomicLong(0L)
        val lastReportNs = AtomicLong(0L)

        fun reportProgress(modeLabel: String, force: Boolean = false) {
            val now = System.nanoTime()
            val prev = lastReportNs.get()
            if (!force && now - prev < 120_000_000L) return
            if (!force && !lastReportNs.compareAndSet(prev, now)) return
            val done = downloadedBytes.get()
            val elapsedSec = ((now - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            val speedMBs = (done / (1024.0 * 1024.0)) / elapsedSec
            val pct = if (totalLength > 0) ((done * 100L) / totalLength).toInt().coerceIn(0, 100) else 0
            onProgress(pct, speedMBs, modeLabel, done, totalLength)
        }

        destFile.parentFile?.mkdirs()
        if (destFile.exists()) destFile.delete()

        // 3. Execute parallel segmented download if Range supported and file >= 1 MB
        if (supportsRanges && totalLength >= MIN_PARALLEL_BYTES) {
            val workers = threadCount.coerceIn(2, 8)
            val chunkSize = (totalLength + workers - 1) / workers
            RandomAccessFile(destFile, "rw").use { raf ->
                raf.setLength(totalLength)
            }

            val modeLabel = "${workers}x Multi-Thread"
            val semaphore = Semaphore(workers)

            coroutineScope {
                val ranges = (0 until workers).mapNotNull { idx ->
                    val start = idx * chunkSize
                    if (start >= totalLength) null
                    else start to min(totalLength - 1, start + chunkSize - 1)
                }

                ranges.map { (rangeStart, rangeEnd) ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val req = Request.Builder()
                                .url(targetUrl)
                                .apply { if (useAuthOnTarget && !authHeader.isNullOrBlank()) header("Authorization", authHeader) }
                                .header("Range", "bytes=$rangeStart-$rangeEnd")
                                .get()
                                .build()

                            baseClient.newCall(req).execute().use { resp ->
                                if (resp.code != 206 && !resp.isSuccessful) {
                                    error("Chunk download gagal (HTTP ${resp.code}).")
                                }
                                val stream = resp.body?.byteStream() ?: error("Stream chunk kosong.")
                                RandomAccessFile(destFile, "rw").use { raf ->
                                    raf.seek(rangeStart)
                                    val buf = ByteArray(IO_BUFFER_SIZE)
                                    while (true) {
                                        val read = stream.read(buf)
                                        if (read == -1) break
                                        raf.write(buf, 0, read)
                                        downloadedBytes.addAndGet(read.toLong())
                                        reportProgress(modeLabel)
                                    }
                                }
                            }
                        }
                    }
                }.awaitAll()
            }
            reportProgress(modeLabel, force = true)
        } else {
            // Single-stream fallback with large 64 KB buffer
            val modeLabel = "Direct Stream"
            val req = Request.Builder()
                .url(targetUrl)
                .apply { if (useAuthOnTarget && !authHeader.isNullOrBlank()) header("Authorization", authHeader) }
                .get()
                .build()

            baseClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download gagal (HTTP ${resp.code}).")
                val body = resp.body ?: error("Body download kosong.")
                if (totalLength <= 0) totalLength = body.contentLength()
                destFile.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(IO_BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            out.write(buf, 0, read)
                            downloadedBytes.addAndGet(read.toLong())
                            reportProgress(modeLabel)
                        }
                    }
                }
            }
            reportProgress(modeLabel, force = true)
        }
    }

    /**
     * Saves an MP4 video directly to Movies/KinetiCode/ via MediaStore (zero storage permissions on API 29+).
     * Returns the saved content Uri, or null if API < 29 (caller should fall back to SAF CreateDocument).
     */
    suspend fun saveVideoToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String
    ): Uri? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/KinetiCode")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Gagal membuat entri MediaStore untuk $displayName.")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, IO_BUFFER_SIZE)
                }
            } ?: error("Gagal menulis video ke Galeri.")
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    fun formatSpeed(speedMBs: Double): String {
        return String.format(Locale.US, "%.1f MB/s", speedMBs.coerceAtLeast(0.0))
    }
}
