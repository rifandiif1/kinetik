package com.example.domain

import com.example.data.model.LyricLine
import com.example.data.model.LyricWord
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Transforms any lyric line (Enhanced LRC word-timed OR standard LRC) into natural,
 * poetic chained TypeScript expressions matching the viral VS Code kinetic coding aesthetic:
 *
 * - `whyCant.it.everBe("enough?");`
 * - `allBecause.myHead.isFullOf("poison");`
 * - `i.got("toxins").in(my.bloodstream);`
 * - `you.tried.soHard(to => suckOut());`
 * - `butIt.dontMatter(how => your.love.feels("anymore"));`
 * - `return toBring.me.closerTo("Heaven with you");`
 * - `// ...`
 *
 * Crucially, EVERY word keeps its exact Enhanced LRC millisecond start/end timestamp even when
 * joined inside a camelCase identifier (`cause` + `With` -> `causeWith`) or inside a multi-word
 * quoted string (`"Heaven "` + `"with "` + `"you"`).
 */
internal object PoeticCodeSynthesizer {

    data class SynthesizedToken(
        val text: String,
        val color: String,
        val t0: Double,
        val t1: Double,
        val hero: Double = 0.0,
        val snapIn: Boolean = false,
        val italic: Boolean = false
    )

    data class SynthesizedLine(
        val tokens: List<SynthesizedToken>,
        val stringStartCol: Int? = null,
        val stringEndCol: Int? = null,
        val methodEndCol: Int? = null,
        val methodLabel: String? = null,
        val startT: Double,
        val endT: Double
    )

    private val primaryClauseConnectors = setOf(
        "when", "how", "while", "where", "before", "until", "if",
        "saat", "ketika", "bila", "kalau", "sebelum", "hingga", "sampai"
    )

    private val secondaryClauseConnectors = setOf(
        "that", "to", "in", "just", "yang", "agar", "untuk"
    )

    private val chainPrepositions = setOf(
        "in", "on", "with", "over", "into", "for", "from", "of",
        "di", "ke", "dari", "dengan", "untuk"
    )

    private val shortLeadingConnectors = setOf(
        "and", "but", "or", "so", "cause", "why", "all", "to", "it", "its", "im", "ive",
        "weve", "you", "my", "your", "our", "the", "this", "that", "they", "i", "we",
        "dan", "tapi", "atau", "karna", "aku", "kamu", "kita", "yang", "di", "ke"
    )

    private val callEndingVerbs = setOf(
        "do", "go", "be", "out", "up", "in", "on", "off", "away", "back", "down"
    )

    fun synthesize(
        lyric: LyricLine,
        lineIndex: Int,
        isFinalLine: Boolean,
        prevLineEndT: Double
    ): List<SynthesizedLine> {
        if (lyric.customCode.isNotBlank()) {
            return synthesizeCustomCode(
                rawCode = lyric.customCode,
                lyric = lyric,
                prevLineEndT = prevLineEndT
            )
        }

        if (lyric.isPauseComment) {
            val t0 = max(prevLineEndT + 0.03, lyric.startSec)
            val t1 = max(t0 + 0.22, lyric.endSec)
            return listOf(
                SynthesizedLine(
                    tokens = listOf(
                        SynthesizedToken(
                            text = "// ...",
                            color = "comment",
                            t0 = t0,
                            t1 = t1,
                            italic = true
                        )
                    ),
                    startT = t0,
                    endT = t1
                )
            )
        }

        val words = resolveTimedWords(lyric)
        if (words.isEmpty()) return emptyList()

        val hasBadge = lyric.badgeText.isNotBlank()
        val maxCols = if (hasBadge) 40 else 52

        // Try single-line synthesis first (covers 95%+ of lyrics cleanly like the screenshot)
        val single = buildSingleLine(
            words = words,
            lineIndex = lineIndex,
            isFinalLine = isFinalLine,
            isHero = lyric.isHero,
            hasBadge = hasBadge,
            prevLineEndT = prevLineEndT
        )
        val singleLen = 2 + single.tokens.sumOf { it.text.length }
        if (singleLen <= maxCols || words.size <= 4) {
            return listOf(single)
        }

        // If a line is exceptionally long (> maxCols), gracefully split into 2 synced lines
        val splitIdx = findNaturalSplitIndex(words)
        val firstHalf = words.subList(0, splitIdx)
        val secondHalf = words.subList(splitIdx, words.size)

        val lineA = buildSingleLine(
            words = firstHalf,
            lineIndex = lineIndex,
            isFinalLine = false,
            isHero = lyric.isHero,
            hasBadge = false,
            prevLineEndT = prevLineEndT
        )
        val lineB = buildSingleLine(
            words = secondHalf,
            lineIndex = lineIndex + 1,
            isFinalLine = isFinalLine,
            isHero = lyric.isHero,
            hasBadge = hasBadge,
            prevLineEndT = lineA.endT
        )
        return listOf(lineA, lineB)
    }

    private val syntaxKeywords = setOf(
        "return", "const", "let", "var", "await", "async", "function", "if", "else",
        "for", "while", "true", "false", "null", "undefined", "new", "try", "catch",
        "throw", "pub", "fn", "def", "fun", "val", "suspend", "class", "import", "export"
    )

    private data class RawSyntaxToken(
        val text: String,
        val color: String,
        val italic: Boolean = false,
        val isQuoted: Boolean = false,
        val isIdent: Boolean = false,
        val isMethod: Boolean = false
    )

    private fun synthesizeCustomCode(
        rawCode: String,
        lyric: LyricLine,
        prevLineEndT: Double
    ): List<SynthesizedLine> {
        val subLines = rawCode.replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (subLines.isEmpty()) return emptyList()

        val baseStart = max(prevLineEndT + 0.02, lyric.startSec)
        val totalSpan = max(0.35, lyric.endSec - baseStart)
        val totalChars = subLines.sumOf { max(1, it.length) }.toDouble()
        var cursorT = baseStart

        return subLines.mapIndexed { idx, lineText ->
            val slice = if (subLines.size == 1) totalSpan else totalSpan * (max(1, lineText.length) / totalChars)
            val subStart = cursorT
            val subEnd = if (idx == subLines.lastIndex) max(subStart + 0.25, lyric.endSec) else (subStart + slice)
            cursorT = subEnd
            buildTimedCustomLine(
                code = lineText,
                startSec = subStart,
                endSec = subEnd,
                isHero = lyric.isHero
            )
        }
    }

    private fun buildTimedCustomLine(
        code: String,
        startSec: Double,
        endSec: Double,
        isHero: Boolean
    ): SynthesizedLine {
        val rawTokens = tokenizeCustomCode(code)
        if (rawTokens.isEmpty()) {
            return SynthesizedLine(
                tokens = listOf(SynthesizedToken(code, "white", startSec, max(startSec + 0.2, endSec))),
                startT = startSec,
                endT = max(startSec + 0.2, endSec)
            )
        }

        // Split off trailing closing punctuation (e.g. `);`, `));`, `;`) so it types briskly right after the last word/quote
        val lastTok = rawTokens.last()
        val hasBriskClose = rawTokens.size > 1 &&
            lastTok.color == "punct" &&
            lastTok.text.all { it in ");]} " }
        val bodyTokens = if (hasBriskClose) rawTokens.dropLast(1) else rawTokens
        val closeToken = if (hasBriskClose) lastTok else null

        val bodyChars = bodyTokens.sumOf { max(1, it.text.length) }
        val availSpan = max(0.24, endSec - startSec)
        val closeReserve = if (closeToken != null) (closeToken.text.length * 0.022).coerceIn(0.035, 0.075) else 0.0
        val naturalBodyDur = (bodyChars * 0.062).coerceIn(0.22, max(0.32, availSpan - closeReserve))
        val bodyDur = min(max(0.18, availSpan - closeReserve), naturalBodyDur)

        val timed = mutableListOf<SynthesizedToken>()
        var col = 0
        var lastQuotedStart: Int? = null
        var lastQuotedEnd: Int? = null
        var lastIdentStart: Int? = null
        var lastIdentEnd: Int? = null
        var methodEndCol: Int? = null
        var methodLabel: String? = null

        var tCursor = startSec
        val denom = bodyChars.coerceAtLeast(1).toDouble()
        for (rt in bodyTokens) {
            val wDur = max(0.02, bodyDur * (max(1, rt.text.length) / denom))
            val t0 = tCursor
            val t1 = t0 + wDur
            tCursor = t1

            if (rt.isQuoted) {
                lastQuotedStart = col
                lastQuotedEnd = col + rt.text.length
            } else if (rt.isIdent) {
                lastIdentStart = col
                lastIdentEnd = col + rt.text.length
                if (rt.isMethod && methodEndCol == null) {
                    methodEndCol = col + rt.text.length
                    methodLabel = rt.text.take(16)
                }
            }
            col += rt.text.length

            timed.add(
                SynthesizedToken(
                    text = rt.text,
                    color = rt.color,
                    t0 = t0,
                    t1 = t1,
                    hero = when {
                        rt.isQuoted -> if (isHero) 1.32 else 0.92
                        rt.isMethod && isHero -> 0.85
                        else -> 0.0
                    },
                    italic = rt.italic
                )
            )
        }

        if (closeToken != null) {
            val cT0 = tCursor
            val cT1 = min(max(cT0 + 0.03, endSec), cT0 + closeReserve)
            timed.add(
                SynthesizedToken(
                    text = closeToken.text,
                    color = "punct",
                    t0 = cT0,
                    t1 = cT1
                )
            )
            tCursor = cT1
        }

        val sqStart = lastQuotedStart ?: lastIdentStart
        val sqEnd = lastQuotedEnd ?: lastIdentEnd
        return SynthesizedLine(
            tokens = timed,
            stringStartCol = sqStart,
            stringEndCol = sqEnd,
            methodEndCol = methodEndCol,
            methodLabel = methodLabel,
            startT = timed.minOfOrNull { it.t0 } ?: startSec,
            endT = timed.maxOfOrNull { it.t1 } ?: tCursor
        )
    }

    private fun tokenizeCustomCode(code: String): List<RawSyntaxToken> {
        val out = mutableListOf<RawSyntaxToken>()
        val n = code.length
        var i = 0
        while (i < n) {
            val ch = code[i]
            // Line comment `//...` or `#...`
            if ((ch == '/' && i + 1 < n && code[i + 1] == '/') || ch == '#') {
                out.add(RawSyntaxToken(code.substring(i), color = "comment", italic = true))
                break
            }
            // Quoted string `"..."` or `'...'` or `` `...` ``
            if (ch == '"' || ch == '\'' || ch == '`') {
                val quote = ch
                var j = i + 1
                while (j < n) {
                    if (code[j] == '\\' && j + 1 < n) {
                        j += 2
                        continue
                    }
                    if (code[j] == quote) {
                        j++
                        break
                    }
                    j++
                }
                out.add(RawSyntaxToken(code.substring(i, j), color = "strGold", isQuoted = true))
                i = j
                continue
            }
            // Identifier or keyword
            if (ch.isLetter() || ch == '_' || ch == '$') {
                var j = i + 1
                while (j < n && (code[j].isLetterOrDigit() || code[j] == '_' || code[j] == '$')) {
                    j++
                }
                val word = code.substring(i, j)
                var k = j
                while (k < n && code[k] == ' ') k++
                val followedByParen = k < n && code[k] == '('
                val color = when {
                    word in syntaxKeywords -> "kw"
                    followedByParen -> "fn"
                    else -> "obj"
                }
                out.add(
                    RawSyntaxToken(
                        text = word,
                        color = color,
                        isIdent = word !in syntaxKeywords,
                        isMethod = followedByParen && word !in syntaxKeywords
                    )
                )
                i = j
                continue
            }
            // Numeric literal
            if (ch.isDigit()) {
                var j = i + 1
                while (j < n && (code[j].isDigit() || code[j] == '.')) j++
                out.add(RawSyntaxToken(code.substring(i, j), color = "orange"))
                i = j
                continue
            }
            // Punctuation / spaces grouped cleanly
            var j = i + 1
            while (j < n &&
                !code[j].isLetterOrDigit() &&
                code[j] != '_' &&
                code[j] != '$' &&
                code[j] != '"' &&
                code[j] != '\'' &&
                code[j] != '`' &&
                code[j] != '#' &&
                !(code[j] == '/' && j + 1 < n && code[j + 1] == '/')
            ) {
                j++
            }
            out.add(RawSyntaxToken(code.substring(i, j), color = "punct"))
            i = j
        }
        return out
    }

    private fun buildSingleLine(
        words: List<LyricWord>,
        lineIndex: Int,
        isFinalLine: Boolean,
        isHero: Boolean,
        hasBadge: Boolean,
        prevLineEndT: Double
    ): SynthesizedLine {
        val builder = TokenStreamBuilder(prevLineEndT = prevLineEndT, isHero = isHero)

        // Climax / final line begins with `return ` (just like `return itWill.neverBe("the cure");`)
        if (isFinalLine) {
            val firstStart = words.first().startSec
            val retT0 = max(prevLineEndT + 0.01, firstStart - 0.16)
            val retT1 = max(retT0 + 0.05, firstStart)
            builder.emitRaw("return ", "kw", retT0, retT1)
        }

        val n = words.size

        // Pattern 1: 1–2 words -> `word("word");` or `feel("word");`
        if (n == 1) {
            val w = words[0]
            if (!isFinalLine) {
                val p0 = max(prevLineEndT + 0.01, w.startSec - 0.14)
                builder.emitRaw("feel", "fn", p0, max(p0 + 0.04, w.startSec - 0.02))
                builder.emitGlue("(", "punct", w.startSec)
                builder.emitQuotedWords(listOf(w), reserveCloseSec = 0.07)
                builder.emitClose(");", w.endSec)
            } else {
                builder.emitQuotedWords(listOf(w), reserveCloseSec = 0.05)
                builder.emitClose(";", w.endSec)
            }
            return builder.build(words.first().startSec, words.last().endSec)
        }

        if (n == 2) {
            builder.emitCamelSegment(listOf(words[0]), color = "fn", isMethod = true)
            builder.emitGlue("(", "punct", words[1].startSec)
            builder.emitQuotedWords(listOf(words[1]), reserveCloseSec = 0.07)
            builder.emitClose(");", words.last().endSec)
            return builder.build(words.first().startSec, words.last().endSec)
        }

        // Pattern 2: Clean chained clause call without arrow `=>` (e.g. `it.dontMatter.when(im.coming("home to you"));`)
        val nestedClause = if (n >= 6 && !isFinalLine && !hasBadge) findClauseSplit(words) else null
        if (nestedClause != null) {
            val (connectorIdx, connectorCount) = nestedClause
            val leftWords = words.subList(0, connectorIdx)
            val connectorWords = words.subList(connectorIdx, connectorIdx + connectorCount)
            val rightWords = words.subList(connectorIdx + connectorCount, n)

            emitDotChain(builder, leftWords, endsWithMethod = false)
            builder.emitGlue(".", "punct", connectorWords.first().startSec)
            builder.emitCamelSegment(connectorWords, color = "fn", isMethod = true)
            builder.emitGlue("(", "punct", rightWords.first().startSec)

            if (rightWords.size <= 2) {
                builder.emitCamelSegment(rightWords, color = "fn", isMethod = false, reserveTailSec = 0.09)
                builder.emitClose("());", rightWords.last().endSec)
            } else if (rightWords.size == 3 && cleanIdent(rightWords.last().text) in callEndingVerbs) {
                emitDotChain(builder, rightWords, endsWithMethod = true, reserveTailSec = 0.09)
                builder.emitClose("());", rightWords.last().endSec)
            } else {
                val tailCount = pickQuotedTailCount(rightWords, maxTail = 3)
                val rPrefix = rightWords.dropLast(tailCount)
                val rQuoted = rightWords.takeLast(tailCount)
                emitDotChain(builder, rPrefix, endsWithMethod = true)
                builder.emitGlue("(", "punct", rQuoted.first().startSec)
                builder.emitQuotedWords(rQuoted, reserveCloseSec = 0.09)
                builder.emitClose("));", rightWords.last().endSec)
            }
            return builder.build(words.first().startSec, words.last().endSec)
        }

        // Pattern 3: Mid-chain `.in(my.bloodstream);` / `.over(time);` (matches `i.got("toxins").in(my.bloodstream);`)
        if (n in 5..7 && !isFinalLine && !hasBadge && lineIndex % 3 == 2) {
            val prepIdx = (3..(n - 2)).firstOrNull { idx ->
                cleanIdent(words[idx].text) in chainPrepositions
            }
            if (prepIdx != null && (n - prepIdx) in 2..3) {
                val headWords = words.subList(0, prepIdx)
                val prepWord = words[prepIdx]
                val objTail = words.subList(prepIdx + 1, n)

                val quotedStart = max(2, headWords.size - 1)
                val headPrefix = headWords.subList(0, quotedStart)
                val headQuoted = headWords.subList(quotedStart, headWords.size)

                if (headPrefix.size >= 2 && headQuoted.isNotEmpty()) {
                    emitDotChain(builder, headPrefix, endsWithMethod = true)
                    builder.emitGlue("(", "punct", headQuoted.first().startSec)
                    builder.emitQuotedWords(headQuoted, reserveCloseSec = 0.03)
                    builder.emitGlue(").", "punct", prepWord.startSec)
                    builder.emitCamelSegment(listOf(prepWord), color = "fn", isMethod = false)
                    builder.emitGlue("(", "punct", objTail.first().startSec)
                    emitDotChain(builder, objTail, endsWithMethod = false, reserveTailSec = 0.07)
                    builder.emitClose(");", words.last().endSec)
                    return builder.build(words.first().startSec, words.last().endSec)
                }
            }
        }

        // Pattern 4 (Signature Default): `allBecause.myHead.isFullOf("poison");` / `andMy.heart.isFullOf("doubt");`
        val maxTail = if (hasBadge && n >= 5) 3 else if (hasBadge) 2 else 3
        val tailCount = pickQuotedTailCount(words, maxTail = maxTail)
        val prefixWords = words.dropLast(tailCount)
        val quotedWords = words.takeLast(tailCount)

        emitDotChain(builder, prefixWords, endsWithMethod = true)
        builder.emitGlue("(", "punct", quotedWords.first().startSec)
        builder.emitQuotedWords(quotedWords, reserveCloseSec = 0.07)
        builder.emitClose(");", words.last().endSec)

        return builder.build(words.first().startSec, words.last().endSec)
    }

    /**
     * Groups prefix words into 1–3 natural camelCase dot-segments:
     * - Last segment (when `endsWithMethod == true`) is colored `fn` (sky blue `#61afef`)
     * - Preceding segments are colored `obj` (coral red/pink `#e06c75`)
     */
    private fun emitDotChain(
        builder: TokenStreamBuilder,
        words: List<LyricWord>,
        endsWithMethod: Boolean,
        reserveTailSec: Double = 0.0
    ) {
        if (words.isEmpty()) return
        val groups = groupIntoChainSegments(words)
        groups.forEachIndexed { idx, group ->
            if (idx > 0) {
                builder.emitGlue(".", "punct", group.first().startSec)
            }
            val isLast = idx == groups.lastIndex
            val color = if (isLast && endsWithMethod) "fn" else "obj"
            builder.emitCamelSegment(
                words = group,
                color = color,
                isMethod = isLast && endsWithMethod,
                reserveTailSec = if (isLast) reserveTailSec else 0.0
            )
        }
    }

    private val methodSecondLeadWords = setOf(
        "dont", "cant", "wont", "isnt", "arent", "wasnt", "never", "ever", "so", "too",
        "feels", "good", "lend", "bring", "closer", "full", "is", "are", "been", "making"
    )

    private val subjectPronouns = setOf(
        "i", "im", "ive", "it", "its", "you", "youre", "they", "we", "weve", "he", "she"
    )

    private fun groupIntoChainSegments(words: List<LyricWord>): List<List<LyricWord>> {
        val n = words.size
        return when (n) {
            0 -> emptyList()
            1 -> listOf(words)
            2 -> listOf(listOf(words[0]), listOf(words[1]))
            3 -> {
                val w0 = cleanIdent(words[0].text)
                val w1 = cleanIdent(words[1].text)
                when {
                    // e.g. `it.dontMatter`, `they.lendMe`, `im.makingIt`, `you.neverKnow`
                    w0 in subjectPronouns && (w1 in methodSecondLeadWords || words[2].text.length <= 3) ->
                        listOf(listOf(words[0]), listOf(words[1], words[2]))
                    // e.g. `andIt.feelsLike`, `butIt.dontMatter`, `whyCant.come`
                    w0 in shortLeadingConnectors && words[0].text.length + words[1].text.length <= 9 ->
                        listOf(listOf(words[0], words[1]), listOf(words[2]))
                    else ->
                        listOf(listOf(words[0]), listOf(words[1]), listOf(words[2]))
                }
            }
            4 -> {
                val w0 = cleanIdent(words[0].text)
                val w2 = cleanIdent(words[2].text)
                when {
                    // e.g. `ive.waited.soLong`, `you.tried.soHard`
                    w0 in subjectPronouns || w2 in methodSecondLeadWords ->
                        listOf(listOf(words[0]), listOf(words[1]), listOf(words[2], words[3]))
                    // e.g. `andIve.always.been`, `whyCant.it.everBe`
                    w0 in shortLeadingConnectors ->
                        listOf(listOf(words[0], words[1]), listOf(words[2]), listOf(words[3]))
                    else ->
                        listOf(listOf(words[0]), listOf(words[1]), listOf(words[2], words[3]))
                }
            }
            5 -> {
                // e.g. `causeWith.allThese.things` or `toBring.me.closerTo`
                listOf(
                    listOf(words[0], words[1]),
                    listOf(words[2]),
                    listOf(words[3], words[4])
                )
            }
            else -> {
                // 6+ prefix words: 3 balanced camelCase segments (`allBecause.myHead.isFullOf`)
                val s1 = 2
                val s2 = (n - s1) / 2
                listOf(
                    words.subList(0, s1),
                    words.subList(s1, s1 + s2),
                    words.subList(s1 + s2, n)
                )
            }
        }
    }

    private fun findClauseSplit(words: List<LyricWord>): Pair<Int, Int>? {
        val n = words.size
        val minIdx = 2
        val maxIdx = n - 2
        if (minIdx > maxIdx) return null

        // 1. Prefer strong clause connectors (`when`, `how`, `while`, `where`, `if`, `saat`, `ketika`)
        for (i in minIdx..maxIdx) {
            if (cleanIdent(words[i].text) in primaryClauseConnectors) {
                return i to 1
            }
        }
        // 2. Check two-word connector `just to` -> `.justTo(...)`
        for (i in minIdx..(maxIdx - 1)) {
            if (cleanIdent(words[i].text) == "just" && cleanIdent(words[i + 1].text) == "to") {
                return i to 2
            }
        }
        // 3. Secondary connectors (`to`, `in`, `that`, `yang`, `untuk`) when balanced
        for (i in minIdx..maxIdx) {
            if (cleanIdent(words[i].text) in secondaryClauseConnectors && (n - i) >= 3) {
                return i to 1
            }
        }
        return null
    }

    private fun pickQuotedTailCount(words: List<LyricWord>, maxTail: Int): Int {
        val n = words.size
        if (n <= 2) return 1
        val cap = min(maxTail, n - 2).coerceAtLeast(1)
        val last = words.last().text
        val lastClean = cleanIdent(last)
        val prevClean = cleanIdent(words[n - 2].text)

        // 3-word poetic tails like "far too long", "home to you", "Heaven with you"
        if (cap >= 3) {
            val prev2Clean = cleanIdent(words[n - 3].text)
            val tail3Len = words.takeLast(3).sumOf { it.text.length } + 2
            if (tail3Len <= 16 && (prevClean in setOf("to", "with", "too", "the", "my", "our", "in", "of") || prev2Clean in setOf("far", "all", "so"))) {
                return 3
            }
        }

        // 2-word poetic tails like "the cure", "the night", "their light", "we do", "over time"
        if (cap >= 2) {
            val tail2Len = words.takeLast(2).sumOf { it.text.length } + 1
            if (tail2Len <= 14 && (
                    lastClean.length <= 4 ||
                        prevClean in setOf("the", "a", "my", "your", "our", "their", "so", "too", "over", "we", "you", "im", "to", "with")
                    )
            ) {
                return 2
            }
        }

        return 1
    }

    private fun findNaturalSplitIndex(words: List<LyricWord>): Int {
        val mid = words.size / 2
        val clause = findClauseSplit(words)
        if (clause != null && clause.first in 3..(words.size - 3)) {
            return clause.first
        }
        return mid.coerceIn(2, words.size - 2)
    }

    private fun resolveTimedWords(lyric: LyricLine): List<LyricWord> {
        if (lyric.words.isNotEmpty()) {
            return lyric.words.filter { it.text.isNotBlank() }
        }
        val rawWords = lyric.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (rawWords.isEmpty()) return emptyList()

        val totalChars = rawWords.sumOf { max(1, it.length) }.toDouble()
        val span = max(0.35, lyric.endSec - lyric.startSec)
        var cursor = lyric.startSec
        return rawWords.map { w ->
            val dur = span * (max(1, w.length).toDouble() / totalChars)
            val end = cursor + dur
            LyricWord(text = w, startSec = cursor, endSec = max(cursor + 0.05, end)).also {
                cursor = end
            }
        }
    }

    private fun cleanIdent(raw: String): String {
        return raw.lowercase(Locale.US)
            .replace("'", "")
            .replace("’", "")
            .replace(Regex("[^a-z0-9]"), "")
    }

    private fun toCamelPiece(raw: String, capitalizeFirst: Boolean): String {
        val cleaned = cleanIdent(raw)
        if (cleaned.isEmpty()) return if (capitalizeFirst) "It" else "it"
        val safe = if (cleaned.first().isDigit()) "_$cleaned" else cleaned
        return if (capitalizeFirst) {
            safe.replaceFirstChar { it.uppercaseChar() }
        } else {
            safe
        }
    }

    private class TokenStreamBuilder(
        private val prevLineEndT: Double,
        private val isHero: Boolean
    ) {
        private val tokens = mutableListOf<SynthesizedToken>()
        private var currentCol = 0
        private var lastT = prevLineEndT
        private var stringStartCol: Int? = null
        private var stringEndCol: Int? = null
        private var methodEndCol: Int? = null
        private var methodLabel: String? = null

        /**
         * Caps artificially long vocal sustains/pauses so short words like "you" or "do" type at
         * natural human coding cadence (~65–80ms/char) instead of crawling until the next line starts,
         * while always respecting tighter fast-paced Enhanced LRC timings.
         */
        private fun naturalWordEnd(w: LyricWord, pieceLen: Int, reserveAfterSec: Double): Double {
            val t0 = max(0.0, w.startSec)
            val naturalMaxDur = (pieceLen * 0.072).coerceIn(0.14, 0.48)
            val hardCeiling = max(t0 + 0.08, w.endSec - reserveAfterSec)
            return min(hardCeiling, t0 + naturalMaxDur).coerceAtLeast(t0 + 0.07)
        }

        fun emitRaw(text: String, color: String, t0: Double, t1: Double, hero: Double = 0.0, snapIn: Boolean = false) {
            if (text.isEmpty()) return
            val safeT0 = max(0.0, t0)
            val safeT1 = max(safeT0 + 0.02, t1)
            tokens.add(SynthesizedToken(text = text, color = color, t0 = safeT0, t1 = safeT1, hero = hero, snapIn = snapIn))
            currentCol += text.length
            lastT = max(lastT, safeT1)
        }

        fun emitGlue(text: String, color: String, beforeT: Double) {
            val t1 = max(lastT + 0.015, beforeT)
            val t0 = max(lastT - 0.01, t1 - 0.04).coerceAtLeast(0.0)
            emitRaw(text, color, t0, t1)
        }

        fun emitCamelSegment(
            words: List<LyricWord>,
            color: String,
            isMethod: Boolean,
            reserveTailSec: Double = 0.0
        ) {
            val labelBuilder = StringBuilder()
            words.forEachIndexed { idx, w ->
                val piece = toCamelPiece(w.text, capitalizeFirst = idx > 0)
                labelBuilder.append(piece)
                val t0 = max(0.0, w.startSec)
                val reserve = if (idx == words.lastIndex) reserveTailSec else 0.0
                val t1 = naturalWordEnd(w, piece.length, reserveAfterSec = reserve)
                emitRaw(
                    text = piece,
                    color = color,
                    t0 = t0,
                    t1 = t1,
                    hero = if (isHero && isMethod) 0.85 else 0.0
                )
            }
            if (isMethod) {
                methodEndCol = currentCol
                methodLabel = labelBuilder.toString().take(16)
            }
        }

        fun emitQuotedWords(words: List<LyricWord>, reserveCloseSec: Double = 0.07) {
            if (words.isEmpty()) return
            stringStartCol = currentCol
            val firstStart = words.first().startSec
            val openT1 = max(lastT + 0.01, firstStart)
            val openT0 = max(0.0, openT1 - 0.035)
            emitRaw("\"", "strGold", openT0, openT1)

            val heroBoost = if (isHero) 1.32 else 0.92
            words.forEachIndexed { idx, w ->
                val cleanWord = w.text.replace("\"", "").trim()
                val isLastWord = idx == words.lastIndex
                val piece = if (!isLastWord) "$cleanWord " else cleanWord
                val t0 = max(0.0, w.startSec)
                val reserve = if (isLastWord) reserveCloseSec + 0.025 else 0.0
                val t1 = naturalWordEnd(w, cleanWord.length, reserveAfterSec = reserve)
                emitRaw(
                    text = piece,
                    color = "strGold",
                    t0 = t0,
                    t1 = t1,
                    hero = heroBoost
                )
            }

            // Immediately close the string quote right after the final word finishes typing!
            val closeQuoteT0 = lastT
            val closeQuoteT1 = closeQuoteT0 + 0.022
            emitRaw("\"", "strGold", closeQuoteT0, closeQuoteT1)
            stringEndCol = currentCol
        }

        fun emitClose(text: String, endSec: Double) {
            // Brisk, natural closing keystrokes `);` / `));` immediately following the last word/quote
            val t0 = lastT
            val dur = (text.length * 0.022).coerceIn(0.035, 0.075)
            val maxAllowedEnd = max(t0 + 0.03, endSec)
            val t1 = min(maxAllowedEnd, t0 + dur)
            emitRaw(text, "punct", t0, t1)
        }

        fun build(fallbackStart: Double, fallbackEnd: Double): SynthesizedLine {
            val startT = tokens.minOfOrNull { it.t0 } ?: fallbackStart
            val endT = tokens.maxOfOrNull { it.t1 } ?: fallbackEnd
            return SynthesizedLine(
                tokens = tokens.toList(),
                stringStartCol = stringStartCol,
                stringEndCol = stringEndCol,
                methodEndCol = methodEndCol,
                methodLabel = methodLabel,
                startT = startT,
                endT = endT
            )
        }
    }
}
