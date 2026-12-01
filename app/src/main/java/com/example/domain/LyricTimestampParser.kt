package com.example.domain

import com.example.data.model.LyricLine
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
    val syncModeLabel: String = ""
)

object LyricTimestampParser {

    private val lrcTagRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.,](\d{1,3}))?\]""")
    private val metaTagRegex = Regex("""^\[(ti|ar|al|by|offset)\s*:\s*([^\]]+)\]$""", RegexOption.IGNORE_CASE)
    private val inlineWordTagRegex = Regex("""<\d{1,2}:\d{2}(?:[.,]\d{1,3})?>""")
    private val rangeRegex = Regex("""^(\d{1,2}:\d{2}(?:[.,]\d{1,3})?|\d+(?:[.,]\d{1,3})?)\s*[-–>→]+\s*(\d{1,2}:\d{2}(?:[.,]\d{1,3})?|\d+(?:[.,]\d{1,3})?)\s*[|:\t ]+\s*(.+)$""")
    private val singleTimeRegex = Regex("""^(\d{1,2}:\d{2}(?:[.,]\d{1,3})?|\d+(?:[.,]\d{1,3})?)\s*[|\t]+\s*(.+)$""")
    private val srtTimeRegex = Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")

    private val emotionalSquiggleKeywords = listOf(
        "forget", "forgotten", "lost", "gone", "never", "hurt", "sorry", "alone", "cry", "broken",
        "salah", "pergi", "hilang", "lupa", "sakit", "rindu", "sendiri", "luka", "lelah", "kecewa"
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
     * Parses LRC / SRT / timed / plain lyrics and automatically aligns them to the uploaded
     * audio/video clip:
     * - If the pasted LRC timestamps already fit inside [0 .. clipDurationSec], keeps exact
     *   timestamps from 00:00 (song start stays anchored at 00:00.00!).
     * - If the user cut a clip from the middle of a song (e.g. 30s chorus clip) and pasted
     *   mid-song LRC timestamps (e.g. [01:42.50]..[02:10.00]), automatically rebases to 00:00
     *   while preserving exact inter-line cadence.
     * - Automatically assigns tasteful cinematic effects (Hero Zolly, IntelliSense, Squiggle).
     */
    fun parseAndAutoSync(
        raw: String,
        clipDurationSec: Double,
        hasUploadedMedia: Boolean,
        userNudgeSec: Double = 0.0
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

        val sorted = parsedRaw.sortedBy { it.startSec }
        val firstT0 = sorted.first().startSec
        val lastT0 = sorted.last().startSec

        // Determine if timestamps already fit from 00:00 of the uploaded clip,
        // or if the user pasted a mid-song LRC snippet onto a trimmed clip.
        val needsMidSongRebase = hasUploadedMedia &&
            clipDurationSec > 2.0 &&
            lastT0 >= (clipDurationSec - 0.15) &&
            firstT0 > 1.0

        val autoShiftSec = if (needsMidSongRebase) firstT0 else 0.0
        val totalShift = autoShiftSec - userNudgeSec

        val aligned = sorted.mapNotNull { line ->
            val shiftedStart = round2(line.startSec - totalShift)
            val shiftedEnd = round2(line.endSec - totalShift)
            if (hasUploadedMedia && clipDurationSec > 2.0 && shiftedStart >= clipDurationSec - 0.18) {
                return@mapNotNull null
            }
            val safeStart = max(0.0, shiftedStart)
            val maxEnd = if (hasUploadedMedia && clipDurationSec > 2.0) {
                max(safeStart + 0.40, clipDurationSec - 0.12)
            } else {
                shiftedEnd
            }
            val safeEnd = min(maxEnd, max(safeStart + 0.45, shiftedEnd))
            line.copy(startSec = round2(safeStart), endSec = round2(safeEnd))
        }.ifEmpty {
            // Safety fallback if user nudge pushed everything out
            sorted.take(1).map { it.copy(startSec = 0.20, endSec = max(1.5, min(3.5, clipDurationSec - 0.2))) }
        }

        // Tighten each line's endSec so consecutive lines never overlap each other
        val nonOverlapping = aligned.mapIndexed { idx, line ->
            val nextStart = aligned.getOrNull(idx + 1)?.startSec
            val clampedEnd = if (nextStart != null && line.endSec > nextStart - 0.08) {
                max(line.startSec + 0.35, nextStart - 0.08)
            } else {
                line.endSec
            }
            line.copy(endSec = round2(clampedEnd))
        }

        val directed = applyAutoDirection(nonOverlapping)

        val syncLabel = buildString {
            if (needsMidSongRebase) {
                append("Auto-geser dari ${formatTimestamp(firstT0)} → 00:00")
            } else {
                append("Pas dari 00:00 (awal lagu)")
            }
            if (abs(userNudgeSec) >= 0.05) {
                val sign = if (userNudgeSec > 0) "+" else ""
                append(" · Koreksi ${sign}${String.format(Locale.US, "%.1f", userNudgeSec)}s")
            }
            append(" · ${directed.size} baris")
        }

        return ParsedLrcResult(
            lines = directed,
            detectedTitle = detectedTitle,
            detectedArtist = detectedArtist,
            autoShiftSec = autoShiftSec,
            syncModeLabel = syncLabel
        )
    }

    private fun parseLrcOrTimedOrPlain(
        text: String,
        clipDurationSec: Double,
        lrcOffsetMs: Double
    ): List<LyricLine> {
        val rawLines = text.lines().map { it.trim() }.filter { it.isNotBlank() }

        // 1. Standard / Multi-timestamp / Enhanced LRC ([mm:ss.xx] text)
        val lrcEntries = mutableListOf<Pair<Double, String>>()
        for (line in rawLines) {
            if (metaTagRegex.matches(line)) continue
            val matches = lrcTagRegex.findAll(line).toList()
            if (matches.isEmpty()) continue
            val cleanLyric = line
                .replace(lrcTagRegex, "")
                .replace(inlineWordTagRegex, "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleanLyric.isBlank()) continue
            for (m in matches) {
                val minVal = m.groupValues[1].toIntOrNull() ?: 0
                val secVal = m.groupValues[2].toIntOrNull() ?: 0
                val fracStr = m.groupValues[3]
                val frac = when (fracStr.length) {
                    0 -> 0.0
                    1 -> (fracStr.toIntOrNull() ?: 0) / 10.0
                    2 -> (fracStr.toIntOrNull() ?: 0) / 100.0
                    else -> (fracStr.toIntOrNull() ?: 0) / 1000.0
                }
                // LRC spec: positive offset shifts lyrics earlier
                val sec = max(0.0, (minVal * 60.0 + secVal + frac) - (lrcOffsetMs / 1000.0))
                lrcEntries.add(sec to cleanLyric)
            }
        }
        if (lrcEntries.isNotEmpty()) {
            val sorted = lrcEntries.sortedBy { it.first }
            val fallbackEnd = max(clipDurationSec, sorted.last().first + 3.2)
            return sorted.mapIndexed { idx, (start, lyric) ->
                val nextStart = sorted.getOrNull(idx + 1)?.first ?: fallbackEnd
                val end = (nextStart - 0.10).coerceIn(start + 0.55, start + 5.2)
                LyricLine(
                    startSec = round2(start),
                    endSec = round2(end),
                    text = lyric
                )
            }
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
                val lyric = rm.groupValues[3].trim()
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
                val lyric = sm.groupValues[2].trim()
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
     * Automatically assigns tasteful, anti-slop kinetic effects (HERO Zolly, IntelliSense popup,
     * and Red Squiggle + Diagnostic Badge) without requiring manual per-line toggles.
     */
    private fun applyAutoDirection(lines: List<LyricLine>): List<LyricLine> {
        if (lines.isEmpty()) return lines
        val n = lines.size

        // 1. Choose 1–2 HERO Zolly climax lines (strongest line around 55%–85% of song)
        val climaxWindowStart = (n * 0.50).toInt().coerceIn(0, n - 1)
        val climaxWindowEnd = (n * 0.88).toInt().coerceIn(climaxWindowStart, n - 1)
        val primaryHeroIdx = (climaxWindowStart..climaxWindowEnd)
            .maxByOrNull { idx ->
                val l = lines[idx]
                val durScore = (l.endSec - l.startSec) * 10.0
                val punctBonus = if (l.text.endsWith("!") || l.text.endsWith("?")) 8.0 else 0.0
                durScore + punctBonus + min(18.0, l.text.length * 0.4)
            } ?: (n / 2)

        val secondaryHeroIdx = if (n >= 7) {
            val earlyIdx = (n * 0.25).toInt().coerceIn(1, primaryHeroIdx - 1)
            if (primaryHeroIdx - earlyIdx >= 3) earlyIdx else -1
        } else -1

        // 2. Choose 1–2 IntelliSense autocomplete lines (lines with >= 2.0s duration, not hero)
        val acIndices = lines.indices
            .filter { it != primaryHeroIdx && it != secondaryHeroIdx && (lines[it].endSec - lines[it].startSec) >= 2.0 }
            .filterIndexed { order, _ -> order == 0 || (n >= 8 && order == 2) }
            .take(2)
            .toSet()

        // 3. Choose 1 emotional Red Squiggle + Diagnostic Badge line
        val squiggleIdx = lines.indices.firstOrNull { idx ->
            idx != primaryHeroIdx &&
                idx !in acIndices &&
                emotionalSquiggleKeywords.any { kw -> lines[idx].text.lowercase(Locale.US).contains(kw) }
        } ?: if (n >= 5) {
            (n * 0.40).toInt().coerceIn(1, n - 2).takeIf { it != primaryHeroIdx && it !in acIndices } ?: -1
        } else -1

        return lines.mapIndexed { idx, line ->
            val isHero = idx == primaryHeroIdx || idx == secondaryHeroIdx
            val useAc = idx in acIndices
            val useSq = idx == squiggleIdx
            line.copy(
                isHero = isHero,
                useAutocomplete = useAc,
                useSquiggle = useSq,
                badgeText = if (useSq) "WARN: feeling unresolved" else ""
            )
        }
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
            .joinToString("\n") { "[${formatTimestamp(it.startSec)}] ${it.text}" }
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
                LyricLine(
                    id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                    startSec = obj.optDouble("startSec", 0.0),
                    endSec = obj.optDouble("endSec", 2.0),
                    text = obj.optString("text", ""),
                    isHero = obj.optBoolean("isHero", false),
                    useAutocomplete = obj.optBoolean("useAutocomplete", false),
                    useSquiggle = obj.optBoolean("useSquiggle", false),
                    liveReplaceOld = obj.optString("liveReplaceOld", ""),
                    badgeText = obj.optString("badgeText", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
}
