package com.example.domain

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Extracts normalized visual waveform amplitude peaks (0f..1f) from any Android audio or video Uri.
 * Uses sparse-seek sampling across the full media duration via MediaExtractor + MediaCodec so
 * even multi-minute tracks decode real visual waveform bars in well under a second.
 */
object AudioWaveformExtractor {

    private const val TIMEOUT_US = 8_000L

    suspend fun extractPeaks(
        context: Context,
        mediaUri: Uri,
        durationSec: Double,
        barCount: Int = 96
    ): List<Float> = withContext(Dispatchers.IO) {
        val count = barCount.coerceIn(24, 180)
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, mediaUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                return@withContext emptyList()
            }

            val mime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val fmtDurationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                (durationSec * 1_000_000.0).toLong()
            }
            val totalDurationUs = max(fmtDurationUs, (durationSec * 1_000_000.0).toLong()).coerceAtLeast(1_000_000L)

            extractor.selectTrack(audioTrackIndex)
            val codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }
            decoder = codec

            val peaks = FloatArray(count)
            val info = MediaCodec.BufferInfo()

            // For short clips (< 40s), decode sequentially with fast stride for ultra-accurate waveform.
            // For longer songs, seek to each bar's timestamp and sample 2-3 compressed packets (~50ms each).
            if (totalDurationUs <= 42_000_000L) {
                val sumSq = DoubleArray(count)
                val counts = IntArray(count)
                var inputDone = false
                var outputDone = false
                var actualChannels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                } else 2

                while (!outputDone && coroutineContext.isActive) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)!!
                            val size = extractor.readSampleData(buf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val newFmt = codec.outputFormat
                            if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                actualChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val totalShorts = shortBuf.remaining()
                                val barIdx = ((info.presentationTimeUs.toDouble() / totalDurationUs) * count)
                                    .toInt()
                                    .coerceIn(0, count - 1)
                                val step = max(actualChannels, actualChannels * 8)
                                var i = 0
                                while (i < totalShorts) {
                                    val s = shortBuf.get(i) / 32768.0
                                    sumSq[barIdx] += s * s
                                    counts[barIdx]++
                                    i += step
                                }
                            }
                            val eos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            codec.releaseOutputBuffer(outIdx, false)
                            if (eos) outputDone = true
                        }
                    }
                }
                for (i in 0 until count) {
                    peaks[i] = if (counts[i] > 0) sqrt(sumSq[i] / counts[i]).toFloat() else 0f
                }
            } else {
                // Sparse seek sampling across full song duration
                val stepUs = totalDurationUs / count
                for (bar in 0 until count) {
                    if (!coroutineContext.isActive) break
                    val targetUs = bar * stepUs + stepUs / 2
                    extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    codec.flush()

                    var sampleSumSq = 0.0
                    var sampleCount = 0
                    var packetsQueued = 0
                    var tries = 0
                    while (tries < 10 && sampleCount < 480 && coroutineContext.isActive) {
                        tries++
                        if (packetsQueued < 3) {
                            val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                            if (inIdx >= 0) {
                                val buf = codec.getInputBuffer(inIdx)!!
                                val size = extractor.readSampleData(buf, 0)
                                if (size >= 0) {
                                    codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                    extractor.advance()
                                    packetsQueued++
                                }
                            }
                        }
                        val outIdx = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                        if (outIdx >= 0) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val rem = shortBuf.remaining()
                                var i = 0
                                while (i < rem) {
                                    val s = abs(shortBuf.get(i) / 32768.0)
                                    sampleSumSq += s * s
                                    sampleCount++
                                    i += 12
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                        }
                    }
                    peaks[bar] = if (sampleCount > 0) sqrt(sampleSumSq / sampleCount).toFloat() else 0f
                }
            }

            // Fill any isolated zero bars by interpolating neighbors and normalize with gentle curve
            for (i in 0 until count) {
                if (peaks[i] <= 0.0001f) {
                    val left = if (i > 0) peaks[i - 1] else 0f
                    val right = if (i < count - 1) peaks[i + 1] else left
                    peaks[i] = (left + right) * 0.5f
                }
            }
            val maxPeak = peaks.maxOrNull()?.coerceAtLeast(0.02f) ?: 1f
            peaks.map { v ->
                val norm = (v / maxPeak).coerceIn(0f, 1f)
                // Lift quiet parts slightly so quiet vocal intros still read clearly
                (0.12f + 0.88f * sqrt(norm.toDouble()).toFloat()).coerceIn(0.12f, 1f)
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }
}
