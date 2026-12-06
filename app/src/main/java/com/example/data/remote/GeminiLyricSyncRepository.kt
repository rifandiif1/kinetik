package com.example.data.remote

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import com.example.util.ensureFirebaseAppInitialized
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private const val TAG = "GeminiLyricSync"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val TARGET_SAMPLE_RATE = 16_000
private const val MAX_INLINE_AUDIO_BYTES = 14 * 1024 * 1024 // Safely below Gemini 20MB inline limit

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiWordSyncResult(
    val enhancedLrc: String,
    val lineCount: Int,
    val wordCount: Int
)

@JsonClass(generateAdapter = true)
internal data class AiWordSyncPayload(
    val lines: List<AiSyncedLinePayload>? = null
)

@JsonClass(generateAdapter = true)
internal data class AiSyncedLinePayload(
    val words: List<AiSyncedWordPayload>? = null
)

@JsonClass(generateAdapter = true)
internal data class AiSyncedWordPayload(
    val word: String? = null,
    val startSec: Double? = null
)

/**
 * Gemini multimodal word-level lyric alignment repository via Firebase AI Logic.
 * Extracts the user's exact trimmed audio clip as compact 16kHz mono WAV and asks Gemini
 * to align (or transcribe + align) every sung word to centisecond Enhanced LRC timestamps.
 */
class GeminiLyricSyncRepository {

    private val wordSyncSchema = Schema.obj(
        properties = mapOf(
            "lines" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "words" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "word" to Schema.string(description = "Exact single sung word"),
                                    "startSec" to Schema.double(
                                        description = "Exact timestamp in seconds (0.00 to clip duration) when this word begins being sung"
                                    )
                                )
                            ),
                            description = "Ordered list of sung words on this line with exact startSec"
                        )
                    )
                ),
                description = "Ordered lyric lines aligned to the audio clip"
            )
        )
    )

    private val systemPrompt = content {
        text(
            "You are a precision audio-to-lyric forced-alignment engineer. " +
                "Listen carefully to the provided audio clip starting at 0.00 seconds and output exact " +
                "word-level start timestamps (startSec in seconds with 2 decimal places) for every sung word. " +
                "Every startSec must be strictly non-decreasing and within the clip duration. " +
                "Never skip words that are sung in the clip and never invent timestamps past the clip end."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = wordSyncSchema
        maxOutputTokens = 8192
        temperature = 0.1f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun syncLyricsWordByWord(
        context: Context,
        mediaUri: Uri,
        trimStartSec: Double,
        clipDurationSec: Double,
        existingLyricsText: String,
        songTitle: String,
        artistName: String,
        onProgress: (String) -> Unit
    ): AiWordSyncResult = withContext(Dispatchers.IO) {
        if (!ensureFirebaseAppInitialized(context)) {
            throw IllegalStateException(
                "Firebase belum terinisialisasi karena file app/google-services.json tidak ikut terpasang saat APK ini dibuild. " +
                    "Install APK langsung dari AI Studio, atau tambahkan secret GOOGLE_SERVICES_JSON_BASE64 di GitHub Actions lalu rebuild APK."
            )
        }
        val safeDur = clipDurationSec.coerceIn(1.0, 210.0)
        onProgress("Mengekstrak audio klip (${String.format(Locale.US, "%.1f", safeDur)}s)...")
        val wavBytes = extractTrimmedMonoWav(
            context = context,
            mediaUri = mediaUri,
            startSec = trimStartSec.coerceAtLeast(0.0),
            durationSec = safeDur
        )
        require(wavBytes.size > 44) { "Track audio kosong atau tidak dapat dibaca dari file ini." }
        require(wavBytes.size <= MAX_INLINE_AUDIO_BYTES) {
            "Durasi klip terlalu panjang untuk AI sync. Potong klip di Trimmer maksimal ~3 menit."
        }

        val cleanedPlainLyrics = stripTimestampsToPlainText(existingLyricsText)
        val promptText = buildString {
            appendLine("Audio clip duration: ${String.format(Locale.US, "%.2f", safeDur)} seconds (audio starts at 0.00s).")
            if (songTitle.isNotBlank() || artistName.isNotBlank()) {
                appendLine("Song metadata: ${artistName.ifBlank { "Unknown Artist" }} - ${songTitle.ifBlank { "Untitled" }}.")
            }
            if (cleanedPlainLyrics.isNotBlank()) {
                appendLine("Align EVERY word of these lyrics strictly to the exact moment each word is sung in the audio (0.00 to ${String.format(Locale.US, "%.2f", safeDur)}s). Preserve the original line breaks and spelling:")
                appendLine(cleanedPlainLyrics)
            } else {
                appendLine("No lyrics text was provided. Transcribe the vocals heard in this audio clip accurately line by line, and provide the exact startSec (0.00 to ${String.format(Locale.US, "%.2f", safeDur)}s) for every single sung word.")
            }
        }

        onProgress("AI Gemini sedang menyinkronkan setiap kata ke vokal...")
        val multimodalPrompt = content {
            inlineData(bytes = wavBytes, mimeType = "audio/wav")
            text(promptText)
        }

        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(multimodalPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI Gemini mengembalikan respons kosong. Silakan coba lagi.")
        }

        formatSyncedJsonToEnhancedLrc(
            jsonString = rawJson,
            trimStartSec = trimStartSec.coerceAtLeast(0.0),
            clipDurationSec = safeDur
        )
    }

    /**
     * Decodes only the trimmed range [startSec, startSec + durationSec] from any Android-supported
     * audio/video Uri into a compact 16kHz 16-bit mono PCM WAV byte array for fast Gemini upload.
     */
    private fun extractTrimmedMonoWav(
        context: Context,
        mediaUri: Uri,
        startSec: Double,
        durationSec: Double
    ): ByteArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, mediaUri, null)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            require(audioTrackIndex >= 0 && trackFormat != null) {
                "Tidak ditemukan track audio pada file yang dipilih."
            }

            extractor.selectTrack(audioTrackIndex)
            val startUs = (startSec * 1_000_000.0).toLong().coerceAtLeast(0L)
            val endUs = ((startSec + durationSec) * 1_000_000.0).toLong()
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            var srcSampleRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(trackFormat, null, null, 0)
                start()
            }

            val pcmOut = ByteArrayOutputStream(min(MAX_INLINE_AUDIO_BYTES, (durationSec * TARGET_SAMPLE_RATE * 2).toInt() + 4096))
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var resamplePhase = 0.0

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        val ptsUs = extractor.sampleTime
                        if (sampleSize < 0 || ptsUs > endUs + 250_000L) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            val ptsUs = info.presentationTimeUs
                            if (ptsUs >= startUs - 50_000L && ptsUs <= endUs + 100_000L) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val shortCount = info.size / 2
                                val frameCount = shortCount / srcChannels
                                val littleBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN)
                                val step = srcSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
                                var pos = resamplePhase
                                while (pos < frameCount && pcmOut.size() < MAX_INLINE_AUDIO_BYTES - 64) {
                                    val fIdx = pos.toInt()
                                    var sum = 0
                                    for (ch in 0 until srcChannels) {
                                        val byteOffset = (fIdx * srcChannels + ch) * 2
                                        if (byteOffset + 1 < littleBuf.limit()) {
                                            sum += littleBuf.getShort(byteOffset).toInt()
                                        }
                                    }
                                    val monoSample = (sum / srcChannels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                    pcmOut.write(monoSample and 0xFF)
                                    pcmOut.write((monoSample ushr 8) and 0xFF)
                                    pos += step
                                }
                                resamplePhase = pos - frameCount
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 || info.presentationTimeUs > endUs) {
                            outputDone = true
                        }
                    }
                }
            }

            return wrapPcmAsWav(pcmOut.toByteArray(), TARGET_SAMPLE_RATE, 1, 16)
        } finally {
            runCatching {
                codec?.stop()
                codec?.release()
            }
            runCatching { extractor.release() }
        }
    }

    private fun wrapPcmAsWav(pcmData: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()

        return ByteArray(44 + pcmData.size).also { out ->
            System.arraycopy(header, 0, out, 0, 44)
            System.arraycopy(pcmData, 0, out, 44, pcmData.size)
        }
    }

    companion object {
        private val TAG_BRACKET_REGEX = Regex("""\[[0-9]{1,2}:[0-9]{2}(?:\.[0-9]{1,3})?]""")
        private val TAG_ANGLE_REGEX = Regex("""<[0-9]{1,2}:[0-9]{2}(?:\.[0-9]{1,3})?>""")

        fun stripTimestampsToPlainText(raw: String): String {
            return raw.lines()
                .map { line ->
                    line.replace(TAG_BRACKET_REGEX, "")
                        .replace(TAG_ANGLE_REGEX, " ")
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                }
                .filter { it.isNotBlank() }
                .joinToString("\n")
        }

        fun formatLrcTimestamp(sec: Double): String {
            val safe = sec.coerceAtLeast(0.0)
            val mins = (safe / 60.0).toInt()
            val rem = safe - mins * 60.0
            return String.format(Locale.US, "%02d:%05.2f", mins, rem)
        }

        private val moshiAdapter by lazy {
            Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
                .adapter(AiWordSyncPayload::class.java)
        }

        /**
         * Parses Gemini's raw structured JSON response directly (no markdown fence stripping)
         * and formats monotonic Enhanced LRC (`[mm:ss.xx]word <mm:ss.xx>word ...`).
         */
        fun formatSyncedJsonToEnhancedLrc(
            jsonString: String,
            trimStartSec: Double,
            clipDurationSec: Double
        ): AiWordSyncResult {
            val payload = moshiAdapter.fromJson(jsonString)
            val linesArray = payload?.lines
                ?: throw IllegalStateException("Format JSON dari AI tidak memiliki daftar baris lirik.")

            val outLines = mutableListOf<String>()
            var totalWords = 0
            var prevRelSec = -0.05

            for (lineObj in linesArray) {
                val wordsArray = lineObj.words ?: continue
                if (wordsArray.isEmpty()) continue

                val sb = StringBuilder()
                var wordsOnLine = 0

                for (wObj in wordsArray) {
                    val wordText = wObj.word.orEmpty().trim()
                    if (wordText.isBlank()) continue

                    val rawSec = wObj.startSec?.takeIf { !it.isNaN() && !it.isInfinite() }
                        ?: (prevRelSec + 0.25)
                    val clampedRel = rawSec
                        .coerceIn(0.0, max(0.2, clipDurationSec - 0.05))
                    val monotonicRel = max(prevRelSec + 0.04, clampedRel)
                        .coerceAtMost(max(0.2, clipDurationSec - 0.02))
                    prevRelSec = monotonicRel

                    val absSec = trimStartSec + monotonicRel
                    val ts = formatLrcTimestamp(absSec)
                    if (wordsOnLine == 0) {
                        sb.append('[').append(ts).append(']').append(wordText)
                    } else {
                        sb.append(' ').append('<').append(ts).append('>').append(wordText)
                    }
                    wordsOnLine++
                    totalWords++
                }

                if (wordsOnLine > 0) {
                    outLines.add(sb.toString())
                }
            }

            if (outLines.isEmpty() || totalWords == 0) {
                throw IllegalStateException("AI tidak menemukan kata vokal yang bisa disinkronkan pada klip ini.")
            }

            return AiWordSyncResult(
                enhancedLrc = outLines.joinToString("\n"),
                lineCount = outLines.size,
                wordCount = totalWords
            )
        }
    }
}
