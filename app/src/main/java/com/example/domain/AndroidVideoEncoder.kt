package com.example.domain

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer

/**
 * Hardware-accelerated H.264 video encoder backed by Android MediaCodec + Surface input
 * with deterministic CFR presentation timestamps and lossless AAC MediaMuxer assembly.
 */
class AndroidVideoEncoder(
    private val outputVideoOnlyFile: File,
    val fps: Int = 30
) {
    var actualWidth: Int = 1080
        private set
    var actualHeight: Int = 1920
        private set

    private var encoder: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var muxer: MediaMuxer? = null
    private var videoTrackIndex: Int = -1
    private var muxerStarted: Boolean = false
    private var encodedFrameCount: Long = 0L
    private val bufferInfo = MediaCodec.BufferInfo()
    private val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    fun start() {
        if (outputVideoOnlyFile.exists()) outputVideoOnlyFile.delete()

        val candidates = listOf(
            Triple(1080, 1920, 12_000_000),
            Triple(720, 1280, 8_000_000)
        )

        var lastErr: Throwable? = null
        for ((w, h, bitrate) in candidates) {
            try {
                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                    setInteger(
                        MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                }
                val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                val surf = codec.createInputSurface()
                codec.start()

                actualWidth = w
                actualHeight = h
                encoder = codec
                inputSurface = surf
                muxer = MediaMuxer(
                    outputVideoOnlyFile.absolutePath,
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                )
                return
            } catch (e: Throwable) {
                lastErr = e
                release()
            }
        }
        throw IllegalStateException(
            "Encoder video H.264 perangkat tidak mendukung konfigurasi ini: ${lastErr?.message}",
            lastErr
        )
    }

    fun encodeJpegFrame(jpegBytes: ByteArray) {
        val surface = inputSurface ?: error("Encoder belum dimulai.")
        val bitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
            ?: error("Gagal decode frame render.")
        try {
            val canvas = surface.lockCanvas(null)
            try {
                canvas.drawColor(Color.BLACK)
                val dst = Rect(0, 0, canvas.width, canvas.height)
                canvas.drawBitmap(bitmap, null, dst, drawPaint)
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
        } finally {
            bitmap.recycle()
        }
        drainEncoder(endOfStream = false)
    }

    fun finish() {
        val codec = encoder ?: return
        runCatching { codec.signalEndOfInputStream() }
        drainEncoder(endOfStream = true)
        release()
    }

    private fun drainEncoder(endOfStream: Boolean) {
        val codec = encoder ?: return
        val mux = muxer ?: return
        val timeoutUs = if (endOfStream) 10_000L else 0L

        while (true) {
            val outIdx = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) return
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        videoTrackIndex = mux.addTrack(codec.outputFormat)
                        mux.start()
                        muxerStarted = true
                    }
                }
                outIdx >= 0 -> {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0) {
                        if (!muxerStarted) {
                            videoTrackIndex = mux.addTrack(codec.outputFormat)
                            mux.start()
                            muxerStarted = true
                        }
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        // Enforce deterministic CFR presentation timestamp locked to exact fps
                        bufferInfo.presentationTimeUs = (encodedFrameCount * 1_000_000L) / fps
                        mux.writeSampleData(videoTrackIndex, outBuf, bufferInfo)
                        encodedFrameCount++
                    }
                    val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    codec.releaseOutputBuffer(outIdx, false)
                    if (isEos) return
                }
            }
        }
    }

    fun release() {
        runCatching { encoder?.stop() }
        runCatching { encoder?.release() }
        encoder = null
        runCatching { inputSurface?.release() }
        inputSurface = null
        if (muxerStarted) {
            runCatching { muxer?.stop() }
        }
        runCatching { muxer?.release() }
        muxer = null
        muxerStarted = false
        videoTrackIndex = -1
    }

    companion object {
        /**
         * Combines the encoded video-only MP4 with an AAC audio source (File or Uri) into the
         * final MP4 cleanly trimmed to durationSec.
         */
        fun muxVideoAndAudio(
            context: Context,
            videoOnlyFile: File,
            audioResult: ProcessedAudioResult,
            outputFinalMp4: File,
            durationSec: Double,
            startSec: Double = 0.0
        ) {
            if (outputFinalMp4.exists()) outputFinalMp4.delete()

            if (!audioResult.hasAudio || (audioResult.aacFile == null && audioResult.directAacUri == null)) {
                videoOnlyFile.copyTo(outputFinalMp4, overwrite = true)
                return
            }

            val videoExtractor = MediaExtractor()
            val audioExtractor = MediaExtractor()
            var muxer: MediaMuxer? = null
            var muxerStarted = false

            try {
                videoExtractor.setDataSource(videoOnlyFile.absolutePath)
                var srcVideoTrack = -1
                var videoFormat: MediaFormat? = null
                for (i in 0 until videoExtractor.trackCount) {
                    val fmt = videoExtractor.getTrackFormat(i)
                    if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")) {
                        srcVideoTrack = i
                        videoFormat = fmt
                        break
                    }
                }
                require(srcVideoTrack >= 0 && videoFormat != null) { "Track video hasil render tidak ditemukan." }

                if (audioResult.aacFile != null) {
                    audioExtractor.setDataSource(audioResult.aacFile.absolutePath)
                } else {
                    audioExtractor.setDataSource(context, audioResult.directAacUri!!, null)
                }

                var srcAudioTrack = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until audioExtractor.trackCount) {
                    val fmt = audioExtractor.getTrackFormat(i)
                    if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                        srcAudioTrack = i
                        audioFormat = fmt
                        break
                    }
                }

                muxer = MediaMuxer(outputFinalMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val outVideoTrack = muxer.addTrack(videoFormat)
                val outAudioTrack = if (srcAudioTrack >= 0 && audioFormat != null) {
                    muxer.addTrack(audioFormat)
                } else -1

                muxer.start()
                muxerStarted = true

                val buffer = ByteBuffer.allocateDirect(1024 * 1024)
                val info = MediaCodec.BufferInfo()

                // 1. Copy all video frames
                videoExtractor.selectTrack(srcVideoTrack)
                var maxVideoPtsUs = (durationSec * 1_000_000.0).toLong()
                while (true) {
                    buffer.clear()
                    val size = videoExtractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = videoExtractor.sampleTime
                    info.flags = mapExtractorFlags(videoExtractor.sampleFlags)
                    if (info.presentationTimeUs > maxVideoPtsUs) maxVideoPtsUs = info.presentationTimeUs
                    muxer.writeSampleData(outVideoTrack, buffer, info)
                    videoExtractor.advance()
                }

                // 2. Copy AAC audio frames cleanly aligned from startSec (or 0 if pre-transcoded) up to video end
                if (outAudioTrack >= 0) {
                    audioExtractor.selectTrack(srcAudioTrack)
                    val trimDirectAac = audioResult.aacFile == null && startSec > 0.01
                    val startUs = (startSec.coerceAtLeast(0.0) * 1_000_000.0).toLong()
                    if (trimDirectAac) {
                        audioExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    }
                    var firstAudioPts = -1L
                    while (true) {
                        buffer.clear()
                        val size = audioExtractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        val rawPts = audioExtractor.sampleTime
                        if (trimDirectAac && rawPts < startUs - 25_000L) {
                            audioExtractor.advance()
                            continue
                        }
                        if (firstAudioPts < 0) firstAudioPts = rawPts
                        val relPts = (rawPts - firstAudioPts).coerceAtLeast(0L)
                        if (relPts > maxVideoPtsUs + 50_000L) break
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = relPts
                        info.flags = mapExtractorFlags(audioExtractor.sampleFlags)
                        muxer.writeSampleData(outAudioTrack, buffer, info)
                        audioExtractor.advance()
                    }
                }
            } finally {
                runCatching { videoExtractor.release() }
                runCatching { audioExtractor.release() }
                if (muxerStarted) {
                    runCatching { muxer?.stop() }
                }
                runCatching { muxer?.release() }
            }
        }

        private fun mapExtractorFlags(extractorFlags: Int): Int {
            var codecFlags = 0
            if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
            }
            return codecFlags
        }
    }
}
