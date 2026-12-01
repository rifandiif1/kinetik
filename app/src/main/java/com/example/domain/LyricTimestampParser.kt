package com.example.domain

import com.example.data.model.LyricLine
import com.example.data.model.LyricWord
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ParsedLrcResult(
    val lines: List<LyricLine>,
    val detectedTitle: String? = null,
    val detectedArtist: String? = null,
    val autoShiftSec: Double = 0.0,
    val syncModeLabel: String = "",
    val isEnhancedLrc: Boolean = false
)

object LyricTimestampParser {

    private val lrcTagRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.,](\d{1,3}))?\]""")
    private val metaTagRegex = Regex("""^\[(ti|ar|al|by|offset)\s*:\s*([^\]]+)\]$""", RegexOption.IGNORE_CASE)
    private val inlineWordTagRegex = Regex("""<(\d{1,2}):(\d{2})(?:[.,](\d{1,3}))?>""")
    private val rangeRegex = Regex("""^(\d{1,2}:\d{2}(?:[.,]\d{1,3})?|\d+(?:[.,]\d{1,3})?)\s*[-–>→]+\s*(\d{1,2}:\d{2}(?:[.,]\d{1,3})?|\d+(?:[.,]\d{1,3})?)\s*[|:\t ]+\s*(.+)$""")
    private val singleTimeRegex = Regex("""^(\d{1,2}:\d{2}(?:[.,]\d{1,3})?|\d+(?:[.,]\d{1,3})?)\s*[|\t]+\s*(.+)$""")
    private val srtTimeRegex = Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")

    private val negativeEmotionKeywords = listOf(
        "never", "not", "enough", "poison", "doubt", "forget", "forgotten", "lost", "gone",
        "hurt", "sorry", "alone", "cry", "broken", "anymore", "far too long", "too long",
        "don't", "dont", "can't", "cant", "pain", "void", "cure", "toxins",
        "salah", "pergi", "hilang", "lupa", "sakit", "rindu", "sendiri", "luka", "lelah", "kecewa"
    )

    private val warmEmotionKeywords = listOf(
        "love", "heaven", "stars", "light", "true", "heart", "strong", "home", "hold", "forever",
        "cinta", "hati", "cahaya", "bintang", "selamanya", "pulang", "peluk"
    )

    private data class RawLrcItem(
        val startSec: Double,
        val explicitEndSec: Double? = null,
        val text: String,
        val words: List<LyricWord> = emptyList(),
        val isBlankMarker: Boolean = false
    )

    fun parseBulk(raw: String, fallbackDurationSec: Double = 36.0): List<LyricLine> {
        return parseAndAutoSync(
            raw = raw,
            clipDurationSec = fallbackDurationSec,
            hasUploadedMedia = false,
            userNudgeSec = 0.0
        ).lines
    }

    /**
     * Parses Enhanced LRC (`[mm:ss.xx]word <mm:ss.xx>word`), standard LRC, SRT, timed, or plain
     * lyrics and automatically aligns both line and per-word timestamps to the audio/video clip:
     * - Recognizes `<mm:ss.xx>` per-word Enhanced LRC tags and preserves exact millisecond start/end per word.
     * - Recognizes empty timestamp markers like `[02:23.00]` as exact line terminators and breath pauses.
     * - Keeps timestamps anchored to 00:00 when they already fit inside the uploaded clip.
     * - Automatically rebases mid-song LRC snippets (e.g. `[02:15.44]..[02:56.89]`) to `00:00`
     *   when pasted onto a trimmed clip (or when previewed before picking media).
     */
    fun parseAndAutoSync(
        raw: String,
        clipDurationSec: Double,
        hasUploadedMedia: Boolean,
        userNudgeSec: Double = 0.0,
        trimStartSec: Double = 0.0
    ): ParsedLrcResult {
        val text = raw.replace("\r\n", "\n").trim()
        if (text.isBlank()) return ParsedLrcResult(emptyList())

        var detectedTitle: String? = null
        var detectedArtist: String? = null
        var lrcOffsetMs = 0.0

        for (rawLine in text.lines()) {
            val trimmed = rawLine.trim()
            val meta = metaTagRegex.matchEntire(trimmed) ?: continue
            val key = meta.groupValues[1].lowercase(Locale.US)
            val value = meta.groupValues[2].trim()
            when (key) {
                "ti" -> if (value.isNotBlank()) detectedTitle = value
                "ar" -> if (value.isNotBlank()) detectedArtist = value
                "offset" -> lrcOffsetMs = value.toDoubleOrNull() ?: 0.0
            }
        }

        val parsedRaw: List<LyricLine> = when {
            srtTimeRegex.containsMatchIn(text) -> parseSrt(text)
            else -> parseLrcOrTimedOrPlain(text, clipDurationSec, lrcOffsetMs)
        }

        if (parsedRaw.isEmpty()) {
            return ParsedLrcResult(
                lines = emptyList(),
                detectedTitle = detectedTitle,
                detectedArtist = detectedArtist
            )
        }

        val isEnhanced = parsedRaw.any { it.words.isNotEmpty() }
        val sorted = parsedRaw.sortedBy { it.startSec }
        val nonPauseLines = sorted.filterNot { it.isPauseComment }
        if (nonPauseLines.isEmpty()) {
            return ParsedLrcResult(emptyList(), detectedTitle, detectedArtist)
        }

        val firstT0 = nonPauseLines.first().startSec
        val lastT0 = nonPauseLines.last().startSec

        // If the user trimmed the audio/video starting at `trimStartSec` and the LRC contains
        // lines inside `[trimStartSec - 1.5 .. trimStartSec + clipDurationSec + 1.5]`, align directly to `trimStartSec`!
        val hasLinesInTrimWindow = hasUploadedMedia && trimStartSec > 0.05 && nonPauseLines.any { line ->
            line.startSec >= (trimStartSec - 1.5) && line.startSec <= (trimStartSec + clipDurationSec + 1.5)
        }

        // Otherwise, determine if timestamps already fit from 00:00 of the uploaded clip,
        // or if the user pasted a mid-song LRC snippet onto an already-trimmed clip.
        val needsMidSongRebase = !hasLinesInTrimWindow && when {
            hasUploadedMedia && clipDurationSec > 2.0 ->
                lastT0 >= (clipDurationSec - 0.15) && firstT0 > 1.0
            !hasUploadedMedia ->
                firstT0 >= 15.0
            else -> false
        }

        val autoShiftSec = when {
            hasLinesInTrimWindow -> trimStartSec
            needsMidSongRebase -> firstT0
            else -> 0.0
        }
        val totalShift = autoShiftSec - userNudgeSec

        val aligned = sorted.mapNotNull { line ->
            val shiftedStart = round2(line.startSec - totalShift)
            val shiftedEnd = round2(line.endSec - totalShift)
            if (hasLinesInTrimWindow && shiftedEnd < 0.15) {
                return@mapNotNull null
            }
            if (hasUploadedMedia && clipDurationSec > 2.0 && shiftedStart >= clipDurationSec - 0.15) {
                return@mapNotNull null
            }
            val safeStart = max(0.0, shiftedStart)
            val maxEnd = if (hasUploadedMedia && clipDurationSec > 2.0) {
                max(safeStart + 0.35, clipDurationSec - 0.10)
            } else {
                shiftedEnd
            }
            val safeEnd = min(maxEnd, max(safeStart + 0.35, shiftedEnd))

            val shiftedWords = line.words.map { w ->
                val ws = max(safeStart, round2(w.startSec - totalShift)).coerceAtMost(safeEnd - 0.04)
                val we = max(ws + 0.05, round2(w.endSec - totalShift)).coerceAtMost(safeEnd)
                w.copy(startSec = round2(ws), endSec = round2(we))
            }

            line.copy(
                startSec = round2(safeStart),
                endSec = round2(safeEnd),
                words = shiftedWords
            )
        }.ifEmpty {
            nonPauseLines.take(1).map {
                it.copy(
                    startSec = 0.20,
                    endSec = max(1.5, min(3.5, clipDurationSec - 0.2)),
                    words = emptyList()
                )
            }
        }

        // Tighten each line's endSec so consecutive lines never overlap each other
        val nonOverlapping = aligned.mapIndexed { idx, line ->
            val nextStart = aligned.getOrNull(idx + 1)?.startSec
            val clampedEnd = if (nextStart != null && line.endSec > nextStart - 0.06) {
                max(line.startSec + 0.28, nextStart - 0.06)
            } else {
                line.endSec
            }
            val fixedWords = line.words.mapIndexed { wIdx, w ->
                val nextWStart = line.words.getOrNull(wIdx + 1)?.startSec ?: clampedEnd
                val we = min(clampedEnd, max(w.startSec + 0.05, min(w.endSec, nextWStart)))
                w.copy(
                    startSec = round2(min(w.startSec, clampedEnd - 0.05).coerceAtLeast(line.startSec)),
                    endSec = round2(we)
                )
            }
            line.copy(endSec = round2(clampedEnd), words = fixedWords)
        }

        val directed = applyAutoDirection(nonOverlapping)
        val spokenCount = directed.count { !it.isPauseComment }
        val totalWordTags = directed.sumOf { it.words.size }

        val syncLabel = buildString {
            if (isEnhanced) {
                append("Enhanced LRC ($totalWordTags kata) · ")
            }
            when {
                hasLinesInTrimWindow -> append("Potongan ${formatTimestamp(trimStartSec)} → 00:00")
                needsMidSongRebase -> append("Auto-geser ${formatTimestamp(firstT0)} → 00:00")
                else -> append("Pas dari 00:00")
            }
            if (abs(userNudgeSec) >= 0.05) {
                val sign = if (userNudgeSec > 0) "+" else ""
                append(" · Koreksi ${sign}${String.format(Locale.US, "%.1f", userNudgeSec)}s")
            }
            append(" · $spokenCount baris")
        }

        return ParsedLrcResult(
            lines = directed,
            detectedTitle = detectedTitle,
            detectedArtist = detectedArtist,
            autoShiftSec = autoShiftSec,
            syncModeLabel = syncLabel,
            isEnhancedLrc = isEnhanced
        )
    }

    private fun parseLrcOrTimedOrPlain(
        text: String,
        clipDurationSec: Double,
        lrcOffsetMs: Double
    ): List<LyricLine> {
        val rawLines = text.lines().map { it.trim() }.filter { it.isNotBlank() }

        // 1. Standard / Multi-timestamp / Enhanced LRC ([mm:ss.xx] text with optional <mm:ss.xx> word tags)
        val rawItems = mutableListOf<RawLrcItem>()
        for (line in rawLines) {
            if (metaTagRegex.matches(line)) continue
            val matches = lrcTagRegex.findAll(line).toList()
            if (matches.isEmpty()) continue

            val lastBracketEnd = matches.last().range.last + 1
            val payload = line.substring(lastBracketEnd).trim()

            // Blank timestamp marker like `[02:23.00]` — marks end of previous line / breath pause
            if (payload.isBlank() || payload.replace(inlineWordTagRegex, "").isBlank()) {
                for (m in matches) {
                    val sec = matchToSeconds(m, lrcOffsetMs)
                    rawItems.add(RawLrcItem(startSec = sec, text = "", isBlankMarker = true))
                }
                continue
            }

            val hasInlineTags = inlineWordTagRegex.containsMatchIn(payload)
            for (m in matches) {
                val lineStart = matchToSeconds(m, lrcOffsetMs)
                if (hasInlineTags) {
                    val (words, explicitEnd, cleanText) = parseEnhancedLinePayload(
                        payload = payload,
                        lineStartSec = lineStart,
                        lrcOffsetMs = lrcOffsetMs
                    )
                    if (cleanText.isNotBlank()) {
                        rawItems.add(
                            RawLrcItem(
                                startSec = lineStart,
                                explicitEndSec = explicitEnd,
                                text = cleanText,
                                words = words
                            )
                        )
                    }
                } else {
                    val cleanLyric = payload.replace(Regex("\\s+"), " ").trim()
                    if (cleanLyric.isNotBlank()) {
                        rawItems.add(RawLrcItem(startSec = lineStart, text = cleanLyric))
                    }
                }
            }
        }

        if (rawItems.any { !it.isBlankMarker }) {
            val sorted = rawItems.sortedBy { it.startSec }
            val result = mutableListOf<LyricLine>()

            for (idx in sorted.indices) {
                val item = sorted[idx]
                if (item.isBlankMarker) {
                    // Insert a subtle `// ...` comment line ONLY when there is a meaningful pause (>= 0.85s)
                    // before the next lyric line.
                    val nextSpoken = sorted.drop(idx + 1).firstOrNull { !it.isBlankMarker }
                    if (result.isNotEmpty() && nextSpoken != null && (nextSpoken.startSec - item.startSec) >= 0.85) {
                        val pauseEnd = min(nextSpoken.startSec - 0.12, item.startSec + 0.55)
                        if (pauseEnd > item.startSec + 0.18) {
                            result.add(
                                LyricLine(
                                    startSec = round2(item.startSec),
                                    endSec = round2(pauseEnd),
                                    text = "...",
                                    isPauseComment = true
                                )
                            )
                        }
                    }
                    continue
                }

                // Look ahead to the immediate next timestamp (blank marker OR next lyric line!)
                val nextItem = sorted.getOrNull(idx + 1)
                val lastWordStart = item.words.lastOrNull()?.startSec ?: item.startSec
                val defaultTailEnd = if (item.words.isNotEmpty()) {
                    lastWordStart + 0.85
                } else {
                    max(clipDurationSec, item.startSec + 3.2)
                }

                val nextBoundary = when {
                    item.explicitEndSec != null -> item.explicitEndSec
                    nextItem != null && nextItem.isBlankMarker -> nextItem.startSec
                    nextItem != null -> nextItem.startSec - 0.08
                    else -> defaultTailEnd
                }

                val lineEnd = max(
                    lastWordStart + 0.25,
                    min(nextBoundary, max(lastWordStart + 1.45, item.startSec + 6.5))
                )

                val finalizedWords = if (item.words.isNotEmpty()) {
                    item.words.mapIndexed { wIdx, w ->
                        val nextWStart = item.words.getOrNull(wIdx + 1)?.startSec ?: lineEnd
                        val wEnd = max(w.startSec + 0.06, min(nextWStart, lineEnd))
                        w.copy(startSec = round2(w.startSec), endSec = round2(wEnd))
                    }
                } else {
                    emptyList()
                }

                result.add(
                    LyricLine(
                        startSec = round2(item.startSec),
                        endSec = round2(lineEnd),
                        text = item.text,
                        words = finalizedWords
                    )
                )

                // If there's a big natural instrumental break (>= 1.8s) to the next lyric line (without an explicit blank marker),
                // add a subtle `// ...` breath comment just like line 08 in the screenshot!
                if (nextItem != null && !nextItem.isBlankMarker) {
                    val gap = nextItem.startSec - lineEnd
                    if (gap >= 1.80) {
                        val cStart = lineEnd + 0.35
                        val cEnd = min(nextItem.startSec - 0.20, cStart + 0.55)
                        if (cEnd > cStart + 0.18) {
                            result.add(
                                LyricLine(
                                    startSec = round2(cStart),
                                    endSec = round2(cEnd),
                                    text = "...",
                                    isPauseComment = true
                                )
                            )
                        }
                    }
                }
            }
            return result
        }

        // 2. Explicit range (00:01.20 - 00:04.10 | text) or single timestamp (1.20 | text)
        val explicit = mutableListOf<LyricLine>()
        val singleTimed = mutableListOf<Pair<Double, String>>()
        for (line in rawLines) {
            if (metaTagRegex.matches(line)) continue
            val rm = rangeRegex.matchEntire(line)
            if (rm != null) {
                val t0 = parseTimeToken(rm.groupValues[1]) ?: continue
                val t1 = parseTimeToken(rm.groupValues[2]) ?: (t0 + 2.6)
                val lyric = rm.groupValues[3].replace(inlineWordTagRegex, "").trim()
                if (lyric.isNotBlank()) {
                    explicit.add(
                        LyricLine(
                            startSec = round2(t0),
                            endSec = round2(max(t0 + 0.5, t1)),
                            text = lyric
                        )
                    )
                }
                continue
            }
            val sm = singleTimeRegex.matchEntire(line)
            if (sm != null) {
                val t0 = parseTimeToken(sm.groupValues[1]) ?: continue
                val lyric = sm.groupValues[2].replace(inlineWordTagRegex, "").trim()
                if (lyric.isNotBlank()) singleTimed.add(t0 to lyric)
            }
        }
        if (explicit.isNotEmpty()) return explicit.sortedBy { it.startSec }
        if (singleTimed.isNotEmpty()) {
            val sorted = singleTimed.sortedBy { it.first }
            val maxDur = max(clipDurationSec, sorted.last().first + 3.0)
            return sorted.mapIndexed { idx, (start, lyric) ->
                val nextStart = sorted.getOrNull(idx + 1)?.first ?: maxDur
                val end = (nextStart - 0.10).coerceIn(start + 0.55, start + 5.0)
                LyricLine(startSec = round2(start), endSec = round2(end), text = lyric)
            }
        }

        // 3. Plain multiline lyrics: proportionally paced by character weight across clip duration
        val cleanPlain = rawLines.filterNot { metaTagRegex.matches(it) }
        if (cleanPlain.isEmpty()) return emptyList()
        val usableStart = 0.35
        val usableDur = max(cleanPlain.size * 1.4, clipDurationSec - 0.90)
        val weights = cleanPlain.map { max(8, it.length).toDouble() }
        val totalWeight = weights.sum().coerceAtLeast(1.0)
        var cursor = usableStart
        return cleanPlain.mapIndexed { idx, lyric ->
            val slice = usableDur * (weights[idx] / totalWeight)
            val t0 = cursor
            val t1 = (t0 + slice * 0.88).coerceAtLeast(t0 + 0.65)
            cursor += slice
            LyricLine(
                startSec = round2(t0),
                endSec = round2(t1),
                text = lyric
            )
        }
    }

    /**
     * Parses Enhanced LRC payload such as:
     * `'Cause <02:15.70>with <02:15.96>all <02:16.57>these <02:16.93>things <02:17.33>we <02:17.72>do`
     * Returns (list of timed words, optional trailing explicit end timestamp, clean text).
     */
    private fun parseEnhancedLinePayload(
        payload: String,
        lineStartSec: Double,
        lrcOffsetMs: Double
    ): Triple<List<LyricWord>, Double?, String> {
        val tagMatches = inlineWordTagRegex.findAll(payload).toList()
        val rawSegments = mutableListOf<Pair<Double, String>>()
        var explicitEndSec: Double? = null

        var cursor = 0
        var currentTime = lineStartSec

        for (tag in tagMatches) {
            val chunk = payload.substring(cursor, tag.range.first).trim()
            if (chunk.isNotEmpty()) {
                rawSegments.add(currentTime to chunk)
            }
            currentTime = matchToSeconds(tag, lrcOffsetMs)
            cursor = tag.range.last + 1
        }

        val tail = payload.substring(cursor).trim()
        if (tail.isNotEmpty()) {
            rawSegments.add(currentTime to tail)
        } else if (tagMatches.isNotEmpty()) {
            // Trailing `<mm:ss.xx>` with no text after it acts as the exact end time of the line!
            explicitEndSec = currentTime
        }

        // Expand any multi-word chunk between two tags proportionally by character weight
        val words = mutableListOf<LyricWord>()
        for (i in rawSegments.indices) {
            val (segStart, segText) = rawSegments[i]
            val segEnd = rawSegments.getOrNull(i + 1)?.first
                ?: explicitEndSec
                ?: (segStart + max(0.35, segText.length * 0.065))

            val subWords = segText.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (subWords.size <= 1) {
                val single = subWords.firstOrNull() ?: continue
                words.add(
                    LyricWord(
                        text = single,
                        startSec = round2(segStart),
                        endSec = round2(max(segStart + 0.06, segEnd))
                    )
                )
            } else {
                val totalChars = subWords.sumOf { max(1, it.length) }.toDouble()
                val span = max(0.12 * subWords.size, segEnd - segStart)
                var wCursor = segStart
                for (sw in subWords) {
                    val wDur = span * (max(1, sw.length).toDouble() / totalChars)
                    val wEnd = wCursor + wDur
                    words.add(
                        LyricWord(
                            text = sw,
                            startSec = round2(wCursor),
                            endSec = round2(max(wCursor + 0.06, wEnd))
                        )
                    )
                    wCursor = wEnd
                }
            }
        }

        val cleanText = words.joinToString(" ") { it.text }
        return Triple(words, explicitEndSec, cleanText)
    }

    private fun matchToSeconds(m: MatchResult, lrcOffsetMs: Double): Double {
        val minVal = m.groupValues[1].toIntOrNull() ?: 0
        val secVal = m.groupValues[2].toIntOrNull() ?: 0
        val fracStr = m.groupValues[3]
        val frac = when (fracStr.length) {
            0 -> 0.0
            1 -> (fracStr.toIntOrNull() ?: 0) / 10.0
            2 -> (fracStr.toIntOrNull() ?: 0) / 100.0
            else -> (fracStr.toIntOrNull() ?: 0) / 1000.0
        }
        return max(0.0, (minVal * 60.0 + secVal + frac) - (lrcOffsetMs / 1000.0))
    }

    /**
     * Automatically assigns tasteful, screenshot-authentic VS Code kinetic effects:
     * - 1–2 HERO Zolly climax lines
     * - 1 subtle IntelliSense autocomplete line
     * - 2–3 contextual squiggle + diagnostic pills (red `! Error:` / `! fatal:` and amber `! signal: high`)
     */
    private fun applyAutoDirection(lines: List<LyricLine>): List<LyricLine> {
        val spokenIndices = lines.indices.filter { !lines[it].isPauseComment }
        if (spokenIndices.isEmpty()) return lines
        val n = spokenIndices.size

        // 1. Primary HERO climax: last spoken line (the `return` climax!) + optional mid-chorus hero
        val lastSpokenIdx = spokenIndices.last()
        val midHeroPos = (n * 0.55).toInt().coerceIn(0, max(0, n - 2))
        val midHeroIdx = if (n >= 5) spokenIndices[midHeroPos] else -1

        // 2. Choose 2–3 diagnostic squiggle + badge lines (short enough so badge fits cleanly!)
        val badgeMap = mutableMapOf<Int, Pair<String, String>>() // idx -> (badgeText, hexColor)

        // (a) Early/mid red Error pill on first emotional/short-medium line
        val earlyErrorIdx = spokenIndices
            .drop(1)
            .dropLast(1)
            .firstOrNull { idx ->
                val txt = lines[idx].text
                txt.length <= 34 && negativeEmotionKeywords.any { kw -> txt.lowercase(Locale.US).contains(kw) }
            } ?: spokenIndices.getOrNull((n * 0.30).toInt().coerceIn(0, n - 1))
            ?.takeIf { it != lastSpokenIdx && lines[it].text.length <= 32 }

        if (earlyErrorIdx != null) {
            val snippet = extractDiagnosticPhrase(lines[earlyErrorIdx].text)
            val prefix = if (lines[earlyErrorIdx].text.contains("not", true) || lines[earlyErrorIdx].text.contains("void", true)) {
                "! TypeError: "
            } else {
                "! Error: "
            }
            badgeMap[earlyErrorIdx] = (prefix + snippet).take(24) to "#ff5370"
        }

        // (b) Mid/late amber warning pill (like `! toxicity: high` in the screenshot!)
        val amberIdx = spokenIndices
            .filter { it !in badgeMap && it != lastSpokenIdx && lines[it].text.length <= 34 }
            .firstOrNull { idx ->
                val pos = spokenIndices.indexOf(idx)
                pos >= (n * 0.50).toInt() && (
                    warmEmotionKeywords.any { kw -> lines[idx].text.lowercase(Locale.US).contains(kw) } ||
                        negativeEmotionKeywords.any { kw -> lines[idx].text.lowercase(Locale.US).contains(kw) }
                    )
            } ?: spokenIndices
            .filter { it !in badgeMap && it != lastSpokenIdx && lines[it].text.length <= 32 }
            .getOrNull(max(0, (n * 0.65).toInt().coerceAtMost(n - 2)))

        if (amberIdx != null && n >= 5) {
            val lower = lines[amberIdx].text.lowercase(Locale.US)
            val amberLabel = when {
                lower.contains("poison") || lower.contains("toxic") -> "! toxicity: high"
                lower.contains("love") || lower.contains("heart") -> "! devotion: max"
                lower.contains("light") || lower.contains("star") -> "! radiance: high"
                lower.contains("strong") || lower.contains("true") -> "! signal: locked"
                else -> "! intensity: high"
            }
            badgeMap[amberIdx] = amberLabel to "#e5c07b"
        }

        // (c) Final `return` climax line gets signature red/crimson diagnostic badge (like `! fatal: never the cure`)
        if (n >= 3) {
            val lastText = lines[lastSpokenIdx].text
            val snippet = extractDiagnosticPhrase(lastText)
            val isNegative = negativeEmotionKeywords.any { kw -> lastText.lowercase(Locale.US).contains(kw) }
            val label = if (isNegative) "! fatal: $snippet" else "! resolved: $snippet"
            badgeMap[lastSpokenIdx] = label.take(26) to "#ff5370"
        }

        // 3. Choose 1 clean IntelliSense autocomplete line (not badged, >= 2.0s)
        val acIdx = spokenIndices.firstOrNull { idx ->
            idx !in badgeMap && idx != lastSpokenIdx && (lines[idx].endSec - lines[idx].startSec) >= 2.0
        } ?: -1

        return lines.mapIndexed { idx, line ->
            if (line.isPauseComment) return@mapIndexed line
            val badge = badgeMap[idx]
            val isHero = idx == lastSpokenIdx || idx == midHeroIdx
            val useSq = badge != null
            line.copy(
                isHero = isHero,
                useAutocomplete = idx == acIdx,
                useSquiggle = useSq,
                badgeText = badge?.first.orEmpty(),
                badgeColor = badge?.second ?: "#ff5370"
            )
        }
    }

    private fun extractDiagnosticPhrase(text: String): String {
        val clean = text.replace(Regex("""[^\w\s'?-]"""), "").trim()
        val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return "unresolved"
        val tail = if (words.size >= 2) words.takeLast(2).joinToString(" ") else words.last()
        return tail.lowercase(Locale.US).take(15).trim()
    }

    private fun parseSrt(text: String): List<LyricLine> {
        val blocks = text.split(Regex("""\n\s*\n"""))
        val out = mutableListOf<LyricLine>()
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotBlank() }
            val timeIdx = lines.indexOfFirst { srtTimeRegex.containsMatchIn(it) }
            if (timeIdx == -1) continue
            val m = srtTimeRegex.find(lines[timeIdx]) ?: continue
            val t0 = m.groupValues[1].toInt() * 3600.0 +
                m.groupValues[2].toInt() * 60.0 +
                m.groupValues[3].toInt() +
                m.groupValues[4].toInt() / 1000.0
            val t1 = m.groupValues[5].toInt() * 3600.0 +
                m.groupValues[6].toInt() * 60.0 +
                m.groupValues[7].toInt() +
                m.groupValues[8].toInt() / 1000.0
            val lyric = lines.drop(timeIdx + 1).joinToString(" ").trim()
            if (lyric.isNotBlank()) {
                out.add(LyricLine(startSec = round2(t0), endSec = round2(max(t0 + 0.5, t1)), text = lyric))
            }
        }
        return out.sortedBy { it.startSec }
    }

    fun formatToLrc(lines: List<LyricLine>): String {
        return lines.sortedBy { it.startSec }
            .joinToString("\n") { line ->
                if (line.isPauseComment) {
                    "[${formatTimestamp(line.startSec)}]"
                } else if (line.words.isNotEmpty()) {
                    val first = line.words.first()
                    val rest = line.words.drop(1).joinToString(" ") { w ->
                        "<${formatTimestamp(w.startSec)}>${w.text}"
                    }
                    if (rest.isNotEmpty()) {
                        "[${formatTimestamp(line.startSec)}]${first.text} $rest"
                    } else {
                        "[${formatTimestamp(line.startSec)}]${first.text}"
                    }
                } else {
                    "[${formatTimestamp(line.startSec)}] ${line.text}"
                }
            }
    }

    fun parseTimeToken(token: String): Double? {
        val clean = token.trim().replace(',', '.')
        if (clean.contains(':')) {
            val parts = clean.split(':')
            if (parts.size == 2) {
                val min = parts[0].toIntOrNull() ?: return null
                val sec = parts[1].toDoubleOrNull() ?: return null
                return min * 60.0 + sec
            }
            if (parts.size == 3) {
                val hr = parts[0].toIntOrNull() ?: return null
                val min = parts[1].toIntOrNull() ?: return null
                val sec = parts[2].toDoubleOrNull() ?: return null
                return hr * 3600.0 + min * 60.0 + sec
            }
        }
        return clean.toDoubleOrNull()
    }

    fun formatTimestamp(sec: Double): String {
        val safe = max(0.0, sec)
        val mins = (safe / 60.0).toInt()
        val rem = safe - mins * 60.0
        return String.format(Locale.US, "%02d:%05.2f", mins, rem)
    }

    fun toJson(lines: List<LyricLine>): String {
        val arr = JSONArray()
        for (l in lines) {
            arr.put(
                JSONObject().apply {
                    put("id", l.id)
                    put("startSec", l.startSec)
                    put("endSec", l.endSec)
                    put("text", l.text)
                    put("isHero", l.isHero)
                    put("useAutocomplete", l.useAutocomplete)
                    put("useSquiggle", l.useSquiggle)
                    put("liveReplaceOld", l.liveReplaceOld)
                    put("badgeText", l.badgeText)
                    put("badgeColor", l.badgeColor)
                    put("isPauseComment", l.isPauseComment)
                    if (l.customCode.isNotBlank()) put("customCode", l.customCode)
                    if (l.words.isNotEmpty()) {
                        val wArr = JSONArray()
                        for (w in l.words) {
                            wArr.put(
                                JSONObject().apply {
                                    put("text", w.text)
                                    put("startSec", w.startSec)
                                    put("endSec", w.endSec)
                                }
                            )
                        }
                        put("words", wArr)
                    }
                }
            )
        }
        return arr.toString()
    }

    fun fromJson(json: String): List<LyricLine> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val wArr = obj.optJSONArray("words")
                val words = if (wArr != null) {
                    (0 until wArr.length()).map { j ->
                        val wo = wArr.getJSONObject(j)
                        LyricWord(
                            text = wo.optString("text", ""),
                            startSec = wo.optDouble("startSec", 0.0),
                            endSec = wo.optDouble("endSec", 0.5)
                        )
                    }.filter { it.text.isNotBlank() }
                } else emptyList()

                LyricLine(
                    id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                    startSec = obj.optDouble("startSec", 0.0),
                    endSec = obj.optDouble("endSec", 2.0),
                    text = obj.optString("text", ""),
                    words = words,
                    isHero = obj.optBoolean("isHero", false),
                    useAutocomplete = obj.optBoolean("useAutocomplete", false),
                    useSquiggle = obj.optBoolean("useSquiggle", false),
                    liveReplaceOld = obj.optString("liveReplaceOld", ""),
                    badgeText = obj.optString("badgeText", ""),
                    badgeColor = obj.optString("badgeColor", "#ff5370").ifBlank { "#ff5370" },
                    isPauseComment = obj.optBoolean("isPauseComment", false),
                    customCode = obj.optString("customCode", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
}
