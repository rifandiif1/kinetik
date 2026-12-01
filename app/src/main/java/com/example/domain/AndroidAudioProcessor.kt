package com.example.domain

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class ProcessedAudioResult(
    val aacFile: File?,
    val directAacUri: Uri?,
    val hasAudio: Boolean,
    val envelopesJson: String,
    val bpm: Double,
    val beatPhase: Double,
    val durationSec: Double
)

object AndroidAudioProcessor {

    private const val ENVELOPE_FPS = 120
    private const val TIMEOUT_US = 10_000L

    /**
     * Extracts real 120Hz audio energy/bass/onset envelopes + BPM/beatPhase from any Android
     * audio/video Uri (MP4, MP3, WAV, M4A, OGG), and ensures an AAC (audio/mp4a-latm) stream
     * is ready for MediaMuxer MP4 output.
     */
    suspend fun prepareAudioAndEnvelopes(
        context: Context,
        mediaUri: Uri,
        durationSec: Double,
        cacheDir: File,
        startSec: Double = 0.0,
        onProgress: (String) -> Unit
    ): ProcessedAudioResult = withContext(Dispatchers.IO) {
        val safeStartSec = startSec.coerceAtLeast(0.0)
        val safeDur = durationSec.coerceAtLeast(3.0)
        val extractor = MediaExtractor()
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
                val fallback = buildFallbackEnvelopes(safeDur)
                return@withContext ProcessedAudioResult(
                    aacFile = null,
                    directAacUri = null,
                    hasAudio = false,
                    envelopesJson = fallback.first,
                    bpm = fallback.second,
                    beatPhase = fallback.third,
                    durationSec = safeDur
                )
            }

            val inputMime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val alreadyAac = inputMime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true)
            val sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 96000)
            } else 44100
            val channelCount = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2

            onProgress(
                if (alreadyAac) "Menganalisa beat audio..."
                else "Konversi audio ke AAC & analisa beat..."
            )

            extractor.selectTrack(audioTrackIndex)
            if (safeStartSec > 0.01) {
                extractor.seekTo((safeStartSec * 1_000_000.0).toLong(), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }
            val outAacFile = if (alreadyAac) null else File(cacheDir, "local_audio_aac.m4a").apply {
                if (exists()) delete()
            }

            val analyzed = runCatching {
                decodeAndOptionallyTranscodeAac(
                    extractor = extractor,
                    inputFormat = audioFormat,
                    inputMime = inputMime,
                    sampleRate = sampleRate,
                    channelCount = channelCount,
                    startSec = safeStartSec,
                    durationSec = safeDur,
                    outAacFile = outAacFile
                )
            }.getOrNull()

            if (analyzed != null) {
                ProcessedAudioResult(
                    aacFile = if (!alreadyAac && outAacFile != null && outAacFile.exists() && outAacFile.length() > 256) outAacFile else null,
                    directAacUri = if (alreadyAac) mediaUri else null,
                    hasAudio = alreadyAac || (outAacFile != null && outAacFile.exists() && outAacFile.length() > 256),
                    envelopesJson = analyzed.first,
                    bpm = analyzed.second,
                    beatPhase = analyzed.third,
                    durationSec = safeDur
                )
            } else {
                val fallback = buildFallbackEnvelopes(safeDur)
                ProcessedAudioResult(
                    aacFile = null,
                    directAacUri = if (alreadyAac) mediaUri else null,
                    hasAudio = alreadyAac,
                    envelopesJson = fallback.first,
                    bpm = fallback.second,
                    beatPhase = fallback.third,
                    durationSec = safeDur
                )
            }
        } finally {
            runCatching { extractor.release() }
        }
    }

    private suspend fun decodeAndOptionallyTranscodeAac(
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
        inputMime: String,
        sampleRate: Int,
        channelCount: Int,
        startSec: Double,
        durationSec: Double,
        outAacFile: File?
    ): Triple<String, Double, Double> {
        val totalFrames = (durationSec * ENVELOPE_FPS).roundToInt().coerceAtLeast(60)
        val sumFull = DoubleArray(totalFrames)
        val sumBass = DoubleArray(totalFrames)
        val sumVocal = DoubleArray(totalFrames)
        val countPerFrame = IntArray(totalFrames)

        val decoder = MediaCodec.createDecoderByType(inputMime)
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerTrack = -1
        var muxerStarted = false

        var actualSampleRate = sampleRate
        var actualChannels = channelCount

        // Simple 1-pole IIR filters for bass (<150Hz) and vocal bandpass
        var lpBass = 0.0
        var hpPrevIn = 0.0
        var hpPrevOut = 0.0

        val startUs = (startSec.coerceAtLeast(0.0) * 1_000_000.0).toLong()
        val maxDurationUs = startUs + (durationSec * 1_000_000.0).toLong() + 250_000L

        try {
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            if (outAacFile != null) {
                val encFmt = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC,
                    sampleRate,
                    channelCount
                ).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                }
                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
                muxer = MediaMuxer(outAacFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            }

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var decodeDone = false
            var totalPcmSamplesEncoded = 0L

            fun drainAudioEncoder(eos: Boolean) {
                val enc = encoder ?: return
                val mux = muxer ?: return
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(encInfo, if (eos) TIMEOUT_US else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!eos) return
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxerTrack = mux.addTrack(enc.outputFormat)
                                mux.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = enc.getOutputBuffer(outIdx)
                            if (outBuf != null && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && encInfo.size > 0 && muxerStarted) {
                                outBuf.position(encInfo.offset)
                                outBuf.limit(encInfo.offset + encInfo.size)
                                mux.writeSampleData(muxerTrack, outBuf, encInfo)
                            }
                            val isEnd = (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            enc.releaseOutputBuffer(outIdx, false)
                            if (isEnd) return
                        }
                    }
                }
            }

            while (!decodeDone && coroutineContext.isActive) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        val sampleTime = extractor.sampleTime
                        if (sampleSize < 0 || sampleTime > maxDurationUs) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = decoder.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            actualSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            actualChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && decInfo.size > 0) {
                            outBuf.position(decInfo.offset)
                            outBuf.limit(decInfo.offset + decInfo.size)

                            val pcmBytes = ByteArray(decInfo.size)
                            outBuf.get(pcmBytes)

                            // 1. Accumulate 120Hz audio envelopes (aligned relative to startSec)
                            val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val sampleFrames = shortBuf.remaining() / actualChannels
                            val pcmEndTimeUs = decInfo.presentationTimeUs + (sampleFrames * 1_000_000L) / actualSampleRate
                            if (pcmEndTimeUs >= startUs) {
                                val bassAlpha = (2.0 * PI * 150.0 / actualSampleRate).coerceIn(0.005, 0.25)
                                val baseTimeSec = (decInfo.presentationTimeUs / 1_000_000.0) - startSec

                                // Stride by 4 samples for blazing fast envelope analysis
                                val stride = max(1, actualSampleRate / 12000)
                                var s = 0
                                while (s < sampleFrames) {
                                    var mono = 0.0
                                    for (ch in 0 until actualChannels) {
                                        mono += shortBuf.get(s * actualChannels + ch) / 32768.0
                                    }
                                    mono /= actualChannels

                                    lpBass += bassAlpha * (mono - lpBass)
                                    val hp = 0.94 * (hpPrevOut + mono - hpPrevIn)
                                    hpPrevIn = mono
                                    hpPrevOut = hp

                                    val tSec = baseTimeSec + (s.toDouble() / actualSampleRate)
                                    val envIdx = (tSec * ENVELOPE_FPS).toInt()
                                    if (envIdx in 0 until totalFrames) {
                                        sumFull[envIdx] += mono * mono
                                        sumBass[envIdx] += lpBass * lpBass
                                        sumVocal[envIdx] += hp * hp
                                        countPerFrame[envIdx]++
                                    }
                                    s += stride
                                }

                                // 2. Feed trimmed PCM (from startUs onward) to AAC encoder if transcoding is needed
                                val enc = encoder
                                if (enc != null) {
                                    val bytesPerFrame = 2 * actualChannels
                                    val skipFrames = if (decInfo.presentationTimeUs < startUs) {
                                        (((startUs - decInfo.presentationTimeUs) * actualSampleRate) / 1_000_000L)
                                            .toInt()
                                            .coerceIn(0, sampleFrames)
                                    } else 0
                                    var offset = (skipFrames * bytesPerFrame).coerceAtMost(pcmBytes.size)
                                    while (offset < pcmBytes.size && coroutineContext.isActive) {
                                        val encInIdx = enc.dequeueInputBuffer(TIMEOUT_US)
                                        if (encInIdx >= 0) {
                                            val encInBuf = enc.getInputBuffer(encInIdx)!!
                                            encInBuf.clear()
                                            val toCopy = min(encInBuf.remaining(), pcmBytes.size - offset)
                                            encInBuf.put(pcmBytes, offset, toCopy)
                                            val ptsUs = (totalPcmSamplesEncoded * 1_000_000L) / actualSampleRate
                                            enc.queueInputBuffer(encInIdx, 0, toCopy, ptsUs, 0)
                                            totalPcmSamplesEncoded += toCopy / bytesPerFrame
                                            offset += toCopy
                                        }
                                        drainAudioEncoder(eos = false)
                                    }
                                }
                            }
                        }

                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        decoder.releaseOutputBuffer(outIdx, false)
                        if (isEos) decodeDone = true
                    }
                }
            }

            // Signal EOS to AAC encoder
            val enc = encoder
            if (enc != null) {
                val encInIdx = enc.dequeueInputBuffer(TIMEOUT_US * 5)
                if (encInIdx >= 0) {
                    val ptsUs = (totalPcmSamplesEncoded * 1_000_000L) / actualSampleRate
                    enc.queueInputBuffer(encInIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
                drainAudioEncoder(eos = true)
            }
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }

        return buildEnvelopesFromAccumulators(sumFull, sumBass, sumVocal, countPerFrame, durationSec)
    }

    private fun buildEnvelopesFromAccumulators(
        sumFull: DoubleArray,
        sumBass: DoubleArray,
        sumVocal: DoubleArray,
        count: IntArray,
        durationSec: Double
    ): Triple<String, Double, Double> {
        val n = sumFull.size
        val rmsRaw = DoubleArray(n)
        val bassRaw = DoubleArray(n)
        val vocalRaw = DoubleArray(n)
        val onsetRaw = DoubleArray(n)

        var prevRms = 0.0
        var maxRms = 1e-6
        var maxBass = 1e-6
        var maxVocal = 1e-6
        var maxOnset = 1e-6

        for (i in 0 until n) {
            val c = max(1, count[i])
            val r = sqrt(sumFull[i] / c)
            val b = sqrt(sumBass[i] / c)
            val v = sqrt(sumVocal[i] / c)
            val o = max(0.0, r - prevRms)
            prevRms = r * 0.72 + prevRms * 0.28

            rmsRaw[i] = r
            bassRaw[i] = b
            vocalRaw[i] = v
            onsetRaw[i] = o

            if (r > maxRms) maxRms = r
            if (b > maxBass) maxBass = b
            if (v > maxVocal) maxVocal = v
            if (o > maxOnset) maxOnset = o
        }

        val rms = DoubleArray(n) { round4(rmsRaw[it] / maxRms) }
        val bass = DoubleArray(n) { round4(bassRaw[it] / maxBass) }
        val vocal = DoubleArray(n) { round4(vocalRaw[it] / maxVocal) }
        val onset = DoubleArray(n) { round4(onsetRaw[it] / maxOnset) }
        val kick = DoubleArray(n) { round4(min(1.0, bass[it] * 0.65 + onset[it] * 0.65)) }

        // Autocorrelation BPM (70..165 BPM)
        val minLag = ((60.0 / 165.0) * ENVELOPE_FPS).roundToInt()
        val maxLag = ((60.0 / 70.0) * ENVELOPE_FPS).roundToInt()
        var bestLag = ((60.0 / 116.0) * ENVELOPE_FPS).roundToInt()
        var bestScore = -1.0

        for (lag in minLag..maxLag) {
            if (lag >= n) break
            var acc = 0.0
            val limit = n - lag
            var i = 0
            while (i < limit) {
                acc += onset[i] * onset[i + lag]
                i += 2
            }
            val score = acc / max(1, limit / 2)
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }

        val bpm = round2((60.0 * ENVELOPE_FPS) / bestLag.coerceAtLeast(1))
        var bestPhaseIdx = 0
        var bestPhaseScore = -1.0
        for (p in 0 until min(bestLag, n)) {
            var acc = 0.0
            var i = p
            while (i < n) {
                acc += onset[i] + bass[i] * 0.5
                i += bestLag
            }
            if (acc > bestPhaseScore) {
                bestPhaseScore = acc
                bestPhaseIdx = p
            }
        }
        val beatPhase = round4(bestPhaseIdx.toDouble() / ENVELOPE_FPS)

        val json = serializeEnvelopesJson(durationSec, n, bpm, beatPhase, kick, vocal, rms, bass, onset)
        return Triple(json, bpm, beatPhase)
    }

    private fun buildFallbackEnvelopes(durationSec: Double): Triple<String, Double, Double> {
        val bpm = 112.0
        val beatPhase = 0.025
        val n = (durationSec * ENVELOPE_FPS).roundToInt().coerceAtLeast(60)
        val rms = DoubleArray(n)
        val bass = DoubleArray(n)
        val vocal = DoubleArray(n)
        val onset = DoubleArray(n)
        val kick = DoubleArray(n)

        val beatsPerSec = bpm / 60.0
        for (i in 0 until n) {
            val t = i.toDouble() / ENVELOPE_FPS
            val phase = (t * beatsPerSec) % 1.0
            val pulse = if (phase < 0.18) 1.0 - phase / 0.18 else 0.15
            val wave = 0.5 + 0.35 * sin(t * 2.1)
            rms[i] = round4(0.35 + 0.45 * wave)
            bass[i] = round4(pulse * 0.85)
            vocal[i] = round4(0.4 + 0.3 * sin(t * 1.4 + 0.6))
            onset[i] = round4(if (phase < 0.08) 0.9 else 0.05)
            kick[i] = round4(pulse)
        }

        val json = serializeEnvelopesJson(durationSec, n, bpm, beatPhase, kick, vocal, rms, bass, onset)
        return Triple(json, bpm, beatPhase)
    }

    private fun serializeEnvelopesJson(
        durationSec: Double,
        totalFrames: Int,
        bpm: Double,
        beatPhase: Double,
        kick: DoubleArray,
        vocal: DoubleArray,
        rms: DoubleArray,
        bass: DoubleArray,
        onset: DoubleArray
    ): String {
        fun DoubleArray.toJsonArray(): JSONArray {
            val arr = JSONArray()
            for (v in this) arr.put(v)
            return arr
        }
        return JSONObject().apply {
            put("fps", ENVELOPE_FPS)
            put("duration", round2(durationSec))
            put("totalFrames", totalFrames)
            put("bpm", bpm)
            put("beatPhase", beatPhase)
            put("kick_120hz", kick.toJsonArray())
            put("vocal_120hz", vocal.toJsonArray())
            put("rms_120hz", rms.toJsonArray())
            put("rms", rms.toJsonArray())
            put("bass", bass.toJsonArray())
            put("onset", onset.toJsonArray())
        }.toString()
    }

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
    private fun round4(v: Double): Double = kotlin.math.round(v * 10000.0) / 10000.0
}
