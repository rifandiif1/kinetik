package com.example.domain

import com.example.data.model.LyricLine
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max

object LyricTimestampParser {

    private val lrcRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.,](\d{1,3}))?\]\s*(.*)""")
    private val rangeRegex = Regex("""^(\d{1,2}:\d{2}(?:[.,]\d{1,3})?|\d+(?:[.,]\d{1,3})?)\s*[-–>→]+\s*(\d{1,2}:\d{2}(?:[.,]\d{1,3})?|\d+(?:[.,]\d{1,3})?)\s*[|:\t ]+\s*(.+)$""")
    private val singleTimeRegex = Regex("""^(\d{1,2}:\d{2}(?:[.,]\d{1,3})?|\d+(?:[.,]\d{1,3})?)\s*[|\t]+\s*(.+)$""")
    private val srtTimeRegex = Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")

    fun parseBulk(raw: String, fallbackDurationSec: Double = 36.0): List<LyricLine> {
        val text = raw.replace("\r\n", "\n").trim()
        if (text.isBlank()) return emptyList()

        // 1. Check SRT format
        if (srtTimeRegex.containsMatchIn(text)) {
            val srtResult = parseSrt(text)
            if (srtResult.isNotEmpty()) return srtResult
        }

        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }

        // 2. Check LRC format ([mm:ss.xx] text)
        val lrcMatches = lines.mapNotNull { line ->
            val m = lrcRegex.matchEntire(line) ?: return@mapNotNull null
            val min = m.groupValues[1].toIntOrNull() ?: 0
            val sec = m.groupValues[2].toIntOrNull() ?: 0
            val fracStr = m.groupValues[3]
            val frac = when (fracStr.length) {
                0 -> 0.0
                1 -> (fracStr.toIntOrNull() ?: 0) / 10.0
                2 -> (fracStr.toIntOrNull() ?: 0) / 100.0
                else -> (fracStr.toIntOrNull() ?: 0) / 1000.0
            }
            val lyric = m.groupValues[4].trim()
            if (lyric.isBlank()) null else (min * 60.0 + sec + frac) to lyric
        }
        if (lrcMatches.isNotEmpty()) {
            val sorted = lrcMatches.sortedBy { it.first }
            val maxDur = max(fallbackDurationSec, (sorted.last().first + 3.2))
            return sorted.mapIndexed { idx, (start, lyric) ->
                val nextStart = sorted.getOrNull(idx + 1)?.first ?: maxDur
                val end = (nextStart - 0.12).coerceIn(start + 0.6, start + 4.8)
                LyricLine(
                    startSec = round2(start),
                    endSec = round2(end),
                    text = lyric,
                    isHero = idx == sorted.lastIndex / 2 || lyric.endsWith("!")
                )
            }
        }

        // 3. Check explicit range format (00:01.20 - 00:04.10 | text) or single timestamp (1.20 | text)
        val explicit = mutableListOf<LyricLine>()
        val singleTimed = mutableListOf<Pair<Double, String>>()
        for (line in lines) {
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
            val maxDur = max(fallbackDurationSec, sorted.last().first + 3.0)
            return sorted.mapIndexed { idx, (start, lyric) ->
                val nextStart = sorted.getOrNull(idx + 1)?.first ?: maxDur
                val end = (nextStart - 0.12).coerceIn(start + 0.6, start + 4.8)
                LyricLine(startSec = round2(start), endSec = round2(end), text = lyric)
            }
        }

        // 4. Plain multiline lyrics: evenly pace across clip duration
        val usableDur = max(lines.size * 1.8, fallbackDurationSec - 2.0)
        val step = usableDur / lines.size.coerceAtLeast(1)
        return lines.mapIndexed { idx, lyric ->
            val t0 = 0.60 + idx * step
            val t1 = (t0 + step * 0.85).coerceAtLeast(t0 + 0.8)
            LyricLine(
                startSec = round2(t0),
                endSec = round2(t1),
                text = lyric,
                isHero = idx == lines.size / 2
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
