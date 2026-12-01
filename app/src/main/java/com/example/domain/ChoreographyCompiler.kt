package com.example.domain

import com.example.data.model.CameraPreset
import com.example.data.model.LanguageSkin
import com.example.data.model.LookConfig
import com.example.data.model.LyricLine
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PreviewToken(
    val text: String,
    val colorKey: String
)

data class PreviewCodeLine(
    val num: String,
    val indent: Int,
    val tokens: List<PreviewToken>,
    val isHero: Boolean = false,
    val exceedsMinimapLimit: Boolean = false
)

object ChoreographyCompiler {

    private const val MAX_SAFE_COLUMNS = 41

    data class CompileInput(
        val songTitle: String,
        val artistName: String,
        val fileName: String,
        val fnName: String,
        val languageSkin: LanguageSkin,
        val durationSec: Double,
        val lyrics: List<LyricLine>,
        val lookConfig: LookConfig
    )

    private data class CodeTokenSpec(
        val text: String,
        val color: String,
        val t0: Double,
        val t1: Double,
        val hero: Double = 0.0,
        val snapIn: Boolean = false,
        val italic: Boolean = false
    )

    private data class CodeLineSpec(
        val num: String,
        val indent: Int,
        val tokens: List<CodeTokenSpec>,
        val reflection: Boolean = false,
        val cursorColor: String = "#61afef",
        val isHeroLine: Boolean = false,
        val autocompleteAnchorChar: Int? = null,
        val autocompleteLabel: String? = null,
        val autocompleteSig: String? = null,
        val autocompleteOpenT: Double? = null,
        val autocompleteSelectT: Double? = null,
        val autocompleteAcceptT: Double? = null,
        val squiggleStartChar: Int? = null,
        val squiggleEndChar: Int? = null,
        val squiggleT: Double? = null,
        val liveReplaceOld: String? = null,
        val liveReplaceColStart: Int? = null,
        val liveReplaceOldStart: Double? = null,
        val liveReplaceOldEnd: Double? = null,
        val liveReplaceSelectStart: Double? = null,
        val liveReplaceAt: Double? = null,
        val badgeText: String? = null,
        val badgeT: Double? = null,
        val startT: Double,
        val endT: Double
    )

    fun sanitizeSlug(input: String): String {
        return input.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "kineticode_track" }
    }

    fun defaultFileName(songTitle: String, skin: LanguageSkin): String {
        val camel = songTitle
            .split(Regex("[^a-zA-Z0-9]+"))
            .filter { it.isNotBlank() }
            .mapIndexed { index, part ->
                val lower = part.lowercase(Locale.US)
                if (index == 0) lower else lower.replaceFirstChar { it.uppercaseChar() }
            }
            .joinToString("")
            .ifBlank { "midnight" }
            .take(18)
        return "$camel.${skin.extension}"
    }

    fun buildPreviewLines(input: CompileInput): List<PreviewCodeLine> {
        val specs = buildCodeLineSpecs(input)
        return specs.map { spec ->
            val totalLen = spec.indent + spec.tokens.sumOf { it.text.length }
            PreviewCodeLine(
                num = spec.num,
                indent = spec.indent,
                tokens = spec.tokens.map { PreviewToken(it.text, it.color) },
                isHero = spec.isHeroLine,
                exceedsMinimapLimit = totalLen > MAX_SAFE_COLUMNS
            )
        }
    }

    fun compile(input: CompileInput): String {
        val sortedLyrics = input.lyrics.sortedBy { it.startSec }
        val maxLyricEnd = sortedLyrics.maxOfOrNull { it.endSec } ?: 12.0
        val duration = if (input.durationSec >= 5.0) {
            input.durationSec
        } else {
            max(input.durationSec, maxLyricEnd + 1.2).coerceAtLeast(6.0)
        }
        val totalFrames = (duration * 120.0).roundToInt()

        val brand = input.songTitle.trim().uppercase(Locale.US).ifBlank { "UNTITLED" }
        val slug = sanitizeSlug(input.songTitle)
        val fileTitle = input.fileName.trim().ifBlank { defaultFileName(input.songTitle, input.languageSkin) }
        val brandTab = "${slug.take(14)}.${input.languageSkin.extension}"
        val fnName = input.fnName.trim()
            .replace(Regex("[^a-zA-Z0-9_]"), "")
            .ifBlank { "remember" }
        val artist = input.artistName.trim().ifBlank { brand }
        val skin = input.languageSkin
        val look = input.lookConfig

        val specs = buildCodeLineSpecs(input.copy(durationSec = duration, fileName = fileTitle, fnName = fnName))

        val errorTimes = specs.mapNotNull { it.squiggleT }
        val gitBumpAt = specs.firstOrNull { it.liveReplaceAt != null }?.liveReplaceAt ?: 9999.0
        val clearErrorAt = if (errorTimes.isNotEmpty()) (duration - 2.2).coerceAtLeast(errorTimes.last() + 0.8) else 9999.0

        val climaxLine = specs.filter { it.isHeroLine }.lastOrNull() ?: specs.getOrNull(specs.size / 2)
        val moodStart = (duration * 0.68).coerceIn(4.0, max(4.5, duration - 3.5))
        val moodEnd = (moodStart + 1.8).coerceAtMost(duration - 0.8)
        val flareIn0 = climaxLine?.startT ?: 9996.0
        val flareIn1 = flareIn0 + 0.35
        val flareOut0 = (climaxLine?.endT ?: 9998.0)
        val flareOut1 = flareOut0 + 0.55

        val impacts = buildImpactTimes(specs, duration)
        val glitchWindows = buildGlitchWindows(specs)
        val rackFocusWindows = buildRackFocusWindows(duration, specs)
        val cameraShots = buildCameraShots(specs, duration, look)

        val sb = StringBuilder()
        sb.appendLine("// ============================================================================")
        sb.appendLine("// GENERATED BY KINETICODE STUDIO — VS CODE 3D KINETIC TYPOGRAPHY ENGINE v10")
        sb.appendLine("// Song: ${jsEscape(brand)} | Skin: ${skin.langLabel} | Duration: ${fmt(duration)}s")
        sb.appendLine("// ============================================================================")
        sb.appendLine()
        sb.appendLine("export const META = {")
        sb.appendLine("  title: '${jsEscape(fileTitle)}',")
        sb.appendLine("  artist: '${jsEscape(artist)}',")
        sb.appendLine("  author: '${jsEscape(brand)}',")
        sb.appendLine("  brandTab: '${jsEscape(brandTab)}',")
        sb.appendLine("  fnName: '${jsEscape(fnName)}',")
        sb.appendLine("  width: 1080,")
        sb.appendLine("  height: 1920,")
        sb.appendLine("  fps: 120,")
        sb.appendLine("  duration: ${fmt(duration)},")
        sb.appendLine("  totalFrames: $totalFrames,")
        sb.appendLine("  bpm: 112.0,")
        sb.appendLine("  beatPhase: 0.025,")
        sb.appendLine("  gitBumpAt: ${fmt(gitBumpAt)},")
        sb.appendLine("  errorTimes: [${errorTimes.joinToString(", ") { fmt(it) }}],")
        sb.appendLine("  clearErrorAt: ${fmt(clearErrorAt)},")
        sb.appendLine("  fileIcon: '${skin.fileIcon}',")
        sb.appendLine("  langLabel: '${skin.langLabel}',")
        sb.appendLine("  tabIconCol: '${skin.tabIconCol}',")
        sb.appendLine("  tab2IconCol: '${skin.tab2IconCol}',")
        sb.appendLine("  accentCol: '${skin.accentCol}',")
        sb.appendLine("  moodShift: [${fmt(moodStart)}, ${fmt(moodEnd)}],")
        sb.appendLine("  flareWindow: [${fmt(flareIn0)}, ${fmt(flareIn1)}, ${fmt(flareOut0)}, ${fmt(flareOut1)}],")
        sb.appendLine("  highlightWord: '${jsEscape(look.highlightWord.trim())}',")
        sb.appendLine("  highlightAt: ${if (look.highlightWord.isNotBlank()) fmt(duration * 0.55) else "9999"},")
        sb.appendLine("  blurAmount: ${fmt(look.blurAmount.toDouble())},")
        sb.appendLine("  monitorFx: ${fmt(look.monitorFx.toDouble())},")
        sb.appendLine("  darkFx: ${fmt(look.darkFx.toDouble())},")
        sb.appendLine("  darkDesat: 0.0,")
        sb.appendLine("  camBold: ${fmt(look.cameraPreset.camBold.toDouble())},")
        sb.appendLine("  scrollKeepRow: ${look.scrollKeepRow},")
        sb.appendLine("  seed: 2026,")
        sb.appendLine("};")
        sb.appendLine()

        // Full-color One Dark Pro flat syntax palette (ZERO gradients!)
        sb.appendLine("export const PALETTE = {")
        sb.appendLine("  kw: '#c678dd',")
        sb.appendLine("  fn: '#61afef',")
        sb.appendLine("  obj: '#e06c75',")
        sb.appendLine("  strGold: '#e5c07b',")
        sb.appendLine("  strGreen: '#98c379',")
        sb.appendLine("  teal: '#56b6c2',")
        sb.appendLine("  orange: '#d19a66',")
        sb.appendLine("  danger: '#ff5370',")
        sb.appendLine("  white: '#e6edf3',")
        sb.appendLine("  punct: '#8b949e',")
        sb.appendLine("  brGold: '#e5c07b',")
        sb.appendLine("  brViolet: '#c678dd',")
        sb.appendLine("  brCyan: '#56b6c2',")
        sb.appendLine("  comment: '#5c6370',")
        sb.appendLine("  backing: '#f472b6',")
        sb.appendLine("  gutter: '#2f3644',")
        sb.appendLine("  gutterAct: '#7d8590',")
        sb.appendLine("};")
        sb.appendLine()

        // Explorer files branded strictly to song title
        val configFile = when (skin) {
            LanguageSkin.RUST -> "Cargo.toml"
            LanguageSkin.PYTHON -> "pyproject.toml"
            LanguageSkin.KOTLIN -> "build.gradle.kts"
            else -> "package.json"
        }
        sb.appendLine("export const EXPLORER_FILES = [")
        sb.appendLine("  { indent: 1, icon: '▾', iconCol: '#9ca3af', name: 'src', col: '#cbd5e1' },")
        sb.appendLine("  { indent: 2, icon: '${skin.fileIcon}', iconCol: '${skin.tabIconCol}', name: META.title, col: '#f0f6fc', active: true, git: 'M' },")
        sb.appendLine("  { indent: 2, icon: '${skin.fileIcon}', iconCol: '#56b6c2', name: META.brandTab, col: '#9ca3af' },")
        sb.appendLine("  { indent: 2, icon: '${skin.fileIcon}', iconCol: '${skin.accentCol}', name: 'echoes.${skin.extension}', col: '#8b949e' },")
        sb.appendLine("  { indent: 1, icon: '{}', iconCol: '#e5c07b', name: '$configFile', col: '#8b949e' },")
        sb.appendLine("  { indent: 1, icon: 'M↓', iconCol: '#61afef', name: 'README.md', col: '#8b949e' },")
        sb.appendLine("];")
        sb.appendLine()

        // Terminal logs (4 concise lines so they never overflow Status Bar)
        val midLogT = (duration * 0.42).coerceIn(2.5, max(3.0, duration - 4.0))
        val climaxLogT = (duration * 0.72).coerceIn(midLogT + 1.0, max(midLogT + 1.5, duration - 2.5))
        val endLogT = (duration - 1.9).coerceAtLeast(climaxLogT + 0.6)
        val promptSlug = slug.take(14)
        sb.appendLine("export const TERMINAL_LOGS = [")
        sb.appendLine("  { t0: 0.15, t1: 0.55, prefix: '$promptSlug@dev ', pCol: '#98c379', text: '~/$promptSlug (main*) $ ${skin.runCommandPrefix} ${jsEscape(fileTitle)}', col: '#d1d5db' },")
        sb.appendLine("  { t0: ${fmt(midLogT)}, t1: ${fmt(midLogT + 0.5)}, prefix: 'warn ', pCol: '#e5c07b', text: 'signal drift at ${jsEscape(fnName)}()', col: '#9ca3af' },")
        sb.appendLine("  { t0: ${fmt(climaxLogT)}, t1: ${fmt(climaxLogT + 0.5)}, prefix: 'info ', pCol: '#61afef', text: 'chorus hook locked cleanly', col: '#e5c07b' },")
        sb.appendLine("  { t0: ${fmt(endLogT)}, t1: ${fmt(endLogT + 0.55)}, prefix: '✓ ', pCol: '#98c379', text: 'compiled ${jsEscape(brand)} · 0 errors', col: '#98c379' },")
        sb.appendLine("];")
        sb.appendLine()

        sb.appendLine("export const IMPACT_TIMES = [")
        for ((t, s) in impacts) {
            sb.appendLine("  { t: ${fmt(t)}, s: ${fmt(s)} },")
        }
        sb.appendLine("];")
        sb.appendLine()

        sb.appendLine("export const ERROR_GLITCH_WINDOWS = [")
        for ((t0, t1, s) in glitchWindows) {
            sb.appendLine("  { t0: ${fmt(t0)}, t1: ${fmt(t1)}, strength: ${fmt(s)} },")
        }
        sb.appendLine("];")
        sb.appendLine()

        sb.appendLine("export const RACK_FOCUS_WINDOWS = [")
        for (rf in rackFocusWindows) {
            sb.appendLine("  $rf,")
        }
        sb.appendLine("];")
        sb.appendLine()

        sb.appendLine("const tok = (text, color, t0, t1, opts = {}) => ({ text, color, t0, t1, ...opts });")
        sb.appendLine()
        sb.appendLine("export const LINES = [")
        for (spec in specs) {
            sb.appendLine("  {")
            sb.appendLine("    num: '${spec.num}',")
            sb.appendLine("    indent: ${spec.indent},")
            if (spec.reflection) sb.appendLine("    reflection: true,")
            sb.appendLine("    cursorColor: '${spec.cursorColor}',")
            if (spec.autocompleteAnchorChar != null && spec.autocompleteLabel != null) {
                val tOpen = spec.autocompleteOpenT ?: spec.startT
                val tSel = spec.autocompleteSelectT ?: (tOpen + 0.24)
                val tAcc = spec.autocompleteAcceptT ?: (tOpen + 0.44)
                sb.appendLine("    autocomplete: {")
                sb.appendLine("      tOpen: ${fmt(tOpen)},")
                sb.appendLine("      tSelect: ${fmt(tSel)},")
                sb.appendLine("      tAccept: ${fmt(tAcc)},")
                sb.appendLine("      anchorChar: ${spec.autocompleteAnchorChar.coerceAtMost(24)},")
                sb.appendLine("      items: [")
                sb.appendLine("        { kind: 'm', label: '${jsEscape(spec.autocompleteLabel)}', sig: '${jsEscape(spec.autocompleteSig ?: "(always: true)")}', color: '#e5c07b' },")
                sb.appendLine("        { kind: 'm', label: 'forget', sig: 'never', color: '#ff5370' },")
                sb.appendLine("      ],")
                sb.appendLine("    },")
            }
            if (spec.liveReplaceOld != null && spec.liveReplaceColStart != null) {
                sb.appendLine("    liveReplace: {")
                sb.appendLine("      colStart: ${spec.liveReplaceColStart},")
                sb.appendLine("      oldText: '${jsEscape(spec.liveReplaceOld)}',")
                sb.appendLine("      oldColor: 'orange',")
                sb.appendLine("      tOldStart: ${fmt(spec.liveReplaceOldStart ?: spec.startT)},")
                sb.appendLine("      tOldEnd: ${fmt(spec.liveReplaceOldEnd ?: (spec.startT + 0.45))},")
                sb.appendLine("      tSelectStart: ${fmt(spec.liveReplaceSelectStart ?: (spec.startT + 0.55))},")
                sb.appendLine("      tReplaceAt: ${fmt(spec.liveReplaceAt ?: (spec.startT + 0.85))},")
                sb.appendLine("    },")
            }
            if (spec.squiggleStartChar != null && spec.squiggleEndChar != null && spec.squiggleT != null) {
                sb.appendLine("    squiggle: { startChar: ${spec.squiggleStartChar}, endChar: ${spec.squiggleEndChar}, tStart: ${fmt(spec.squiggleT)}, color: '#ff5370' },")
            }
            if (!spec.badgeText.isNullOrBlank() && spec.badgeT != null) {
                sb.appendLine("    badge: { text: '${jsEscape(spec.badgeText)}', tStart: ${fmt(spec.badgeT)}, color: '#ff5370' },")
            }
            sb.appendLine("    tokens: [")
            for (tk in spec.tokens) {
                val opts = buildList {
                    if (tk.hero > 0.0) add("hero: ${fmt(tk.hero)}")
                    if (tk.snapIn) add("snapIn: true")
                    if (tk.italic) add("italic: true")
                }
                val optStr = if (opts.isEmpty()) "" else ", { ${opts.joinToString(", ")} }"
                sb.appendLine("      tok('${jsEscape(tk.text)}', '${tk.color}', ${fmt(tk.t0)}, ${fmt(tk.t1)}$optStr),")
            }
            sb.appendLine("    ],")
            sb.appendLine("  },")
        }
        sb.appendLine("];")
        sb.appendLine()
        sb.appendLine("// After Effects Graph-Editor 3D Camera Choreography (snapOut / whip / zolly / float)")
        sb.appendLine("export const CAMERA_SHOTS = [")
        for (shot in cameraShots) {
            sb.appendLine("  $shot,")
        }
        sb.appendLine("];")
        return sb.toString()
    }

    private fun buildCodeLineSpecs(input: CompileInput): List<CodeLineSpec> {
        val skin = input.languageSkin
        val fnName = input.fnName.trim().replace(Regex("[^a-zA-Z0-9_]"), "").ifBlank { "remember" }
        val sortedLyrics = input.lyrics.sortedBy { it.startSec }.ifEmpty {
            listOf(
                LyricLine(startSec = 0.60, endSec = 3.80, text = "do you think I have forgotten", isHero = true, useAutocomplete = true),
                LyricLine(startSec = 4.10, endSec = 7.40, text = "about you", isHero = true)
            )
        }
        val firstT = sortedLyrics.first().startSec
        val headerEnd = if (firstT >= 0.45) {
            0.36
        } else {
            min(0.18, max(0.06, firstT - 0.02))
        }
        val specs = mutableListOf<CodeLineSpec>()

        // Line 01: Function signature
        val headerTokens = when (skin) {
            LanguageSkin.RUST -> listOf(
                CodeTokenSpec("pub ", "kw", 0.00, headerEnd * 0.18),
                CodeTokenSpec("async ", "kw", headerEnd * 0.18, headerEnd * 0.36),
                CodeTokenSpec("fn ", "kw", headerEnd * 0.36, headerEnd * 0.50),
                CodeTokenSpec(fnName, "fn", headerEnd * 0.50, headerEnd * 0.72),
                CodeTokenSpec("(", "brGold", headerEnd * 0.72, headerEnd * 0.76),
                CodeTokenSpec("you", "obj", headerEnd * 0.76, headerEnd * 0.88),
                CodeTokenSpec(") ", "brGold", headerEnd * 0.88, headerEnd * 0.93),
                CodeTokenSpec("{", "brViolet", headerEnd * 0.93, headerEnd)
            )
            LanguageSkin.PYTHON -> listOf(
                CodeTokenSpec("async ", "kw", 0.00, headerEnd * 0.25),
                CodeTokenSpec("def ", "kw", headerEnd * 0.25, headerEnd * 0.45),
                CodeTokenSpec(fnName, "fn", headerEnd * 0.45, headerEnd * 0.72),
                CodeTokenSpec("(", "brGold", headerEnd * 0.72, headerEnd * 0.76),
                CodeTokenSpec("you", "obj", headerEnd * 0.76, headerEnd * 0.88),
                CodeTokenSpec("):", "brGold", headerEnd * 0.88, headerEnd)
            )
            LanguageSkin.KOTLIN -> listOf(
                CodeTokenSpec("suspend ", "kw", 0.00, headerEnd * 0.25),
                CodeTokenSpec("fun ", "kw", headerEnd * 0.25, headerEnd * 0.45),
                CodeTokenSpec(fnName, "fn", headerEnd * 0.45, headerEnd * 0.72),
                CodeTokenSpec("(", "brGold", headerEnd * 0.72, headerEnd * 0.76),
                CodeTokenSpec("you", "obj", headerEnd * 0.76, headerEnd * 0.88),
                CodeTokenSpec(") ", "brGold", headerEnd * 0.88, headerEnd * 0.93),
                CodeTokenSpec("{", "brViolet", headerEnd * 0.93, headerEnd)
            )
            else -> listOf(
                CodeTokenSpec("export ", "kw", 0.00, headerEnd * 0.20),
                CodeTokenSpec("async ", "kw", headerEnd * 0.20, headerEnd * 0.38),
                CodeTokenSpec("function ", "kw", headerEnd * 0.38, headerEnd * 0.56),
                CodeTokenSpec(fnName, "fn", headerEnd * 0.56, headerEnd * 0.74),
                CodeTokenSpec("(", "brGold", headerEnd * 0.74, headerEnd * 0.78),
                CodeTokenSpec("you", "obj", headerEnd * 0.78, headerEnd * 0.88),
                CodeTokenSpec(") ", "brGold", headerEnd * 0.88, headerEnd * 0.93),
                CodeTokenSpec("{", "brViolet", headerEnd * 0.93, headerEnd)
            )
        }
        specs.add(
            CodeLineSpec(
                num = "01",
                indent = 0,
                tokens = headerTokens,
                cursorColor = skin.accentCol,
                startT = 0.0,
                endT = headerEnd
            )
        )

        val methodVerbs = listOf("sing", "echo", "hold", "whisper", "replay", "feel", "trace", "remember")
        var lineCounter = 2

        sortedLyrics.forEachIndexed { idx, lyric ->
            val rawText = lyric.text.trim()
            if (rawText.isBlank()) return@forEachIndexed

            // Enforce Production Lesson #4: keep total line <= 41 columns incl. indent (2) + wrapper (~12)
            // so string chunk max ~25 chars. Split long lyrics gracefully into multiple timed lines!
            val chunks = splitLyricForMinimap(rawText, maxChunkLen = 24)
            val totalChars = chunks.sumOf { it.length }.coerceAtLeast(1)
            val totalDur = max(0.55, lyric.endSec - lyric.startSec)
            var cursorT = lyric.startSec

            chunks.forEachIndexed { chunkIdx, chunk ->
                val frac = chunk.length.toDouble() / totalChars.toDouble()
                val segDur = max(0.40, totalDur * frac)
                val segT0 = cursorT
                val segT1 = min(lyric.endSec, segT0 + segDur).coerceAtLeast(segT0 + 0.35)
                cursorT = segT1

                val isFirstChunk = chunkIdx == 0
                val isLastChunk = chunkIdx == chunks.lastIndex
                val verb = methodVerbs[(idx + chunkIdx) % methodVerbs.size]
                val stringColor = when {
                    lyric.isHero && isLastChunk -> "danger"
                    lyric.isHero -> "strGold"
                    (idx + chunkIdx) % 3 == 0 -> "strGold"
                    (idx + chunkIdx) % 3 == 1 -> "strGreen"
                    else -> "teal"
                }
                val cursorHex = when {
                    lyric.isHero -> "#ff5370"
                    (idx + chunkIdx) % 2 == 0 -> "#61afef"
                    else -> "#e5c07b"
                }

                // Anticipate the code prefix (e.g. `await sing(`) slightly BEFORE segT0 so the
                // actual quoted lyric text begins typing at the exact vocal timestamp `segT0`!
                val prevEnd = specs.lastOrNull()?.endT ?: headerEnd
                val idealPrefixDur = if (isFirstChunk) 0.22 else 0.12
                val prefixStart = max(prevEnd + 0.01, segT0 - idealPrefixDur)
                val bodyT0 = max(segT0, prefixStart + 0.05)
                val closeDur = min(0.12, max(0.05, (segT1 - bodyT0) * 0.10))
                val bodyT1 = (segT1 - closeDur).coerceAtLeast(bodyT0 + 0.18)
                val prefixSpan = max(0.04, bodyT0 - prefixStart)

                val lineTokens = mutableListOf<CodeTokenSpec>()
                var colBeforeString = 0

                if (isFirstChunk) {
                    when (skin) {
                        LanguageSkin.RUST -> {
                            lineTokens += CodeTokenSpec("let ", "kw", prefixStart, prefixStart + prefixSpan * 0.35)
                            lineTokens += CodeTokenSpec(verb, "fn", prefixStart + prefixSpan * 0.35, prefixStart + prefixSpan * 0.72)
                            lineTokens += CodeTokenSpec(" = ", "punct", prefixStart + prefixSpan * 0.72, bodyT0)
                            colBeforeString = 4 + verb.length + 3
                        }
                        LanguageSkin.PYTHON -> {
                            lineTokens += CodeTokenSpec("await ", "kw", prefixStart, prefixStart + prefixSpan * 0.45)
                            lineTokens += CodeTokenSpec(verb, "fn", prefixStart + prefixSpan * 0.45, prefixStart + prefixSpan * 0.85)
                            lineTokens += CodeTokenSpec("(", "brGold", prefixStart + prefixSpan * 0.85, bodyT0)
                            colBeforeString = 6 + verb.length + 1
                        }
                        LanguageSkin.KOTLIN -> {
                            lineTokens += CodeTokenSpec("emit", "fn", prefixStart, prefixStart + prefixSpan * 0.65)
                            lineTokens += CodeTokenSpec("(", "brGold", prefixStart + prefixSpan * 0.65, bodyT0)
                            colBeforeString = 5
                        }
                        else -> {
                            lineTokens += CodeTokenSpec("await ", "kw", prefixStart, prefixStart + prefixSpan * 0.45)
                            lineTokens += CodeTokenSpec(verb, "fn", prefixStart + prefixSpan * 0.45, prefixStart + prefixSpan * 0.85)
                            lineTokens += CodeTokenSpec("(", "brGold", prefixStart + prefixSpan * 0.85, bodyT0)
                            colBeforeString = 6 + verb.length + 1
                        }
                    }
                } else {
                    lineTokens += CodeTokenSpec("  + ", "punct", prefixStart, bodyT0)
                    colBeforeString = 4
                }

                // Quoted string payload (supports Live Replace on first chunk)
                val quoted = "\"$chunk\""
                val hasReplace = isFirstChunk && lyric.liveReplaceOld.isNotBlank()
                val replaceAt = if (hasReplace) (bodyT0 + (bodyT1 - bodyT0) * 0.42) else null
                val strT0 = replaceAt ?: bodyT0

                lineTokens += CodeTokenSpec(
                    text = quoted,
                    color = stringColor,
                    t0 = strT0,
                    t1 = bodyT1,
                    hero = if (lyric.isHero) 1.32 else 0.90,
                    snapIn = hasReplace || (isFirstChunk && lyric.useAutocomplete)
                )

                val closer = when {
                    skin == LanguageSkin.RUST && isFirstChunk -> ";"
                    skin == LanguageSkin.PYTHON && isFirstChunk -> ")"
                    skin == LanguageSkin.KOTLIN && isFirstChunk -> ")"
                    isFirstChunk -> ");"
                    skin == LanguageSkin.PYTHON -> ""
                    else -> ";"
                }
                if (closer.isNotEmpty()) {
                    lineTokens += CodeTokenSpec(closer, "brGold", bodyT1, segT1)
                }

                val useAc = isFirstChunk && lyric.useAutocomplete && colBeforeString <= 24
                val acOpen = if (useAc) (bodyT0 - 0.34).coerceAtLeast(segT0 + 0.05) else null
                val acSelect = if (useAc && acOpen != null) acOpen + 0.16 else null
                val acAccept = if (useAc) bodyT0 else null

                val useSq = isFirstChunk && lyric.useSquiggle
                val badgeTxt = if (isLastChunk) lyric.badgeText.trim().ifBlank { null } else null

                specs.add(
                    CodeLineSpec(
                        num = String.format(Locale.US, "%02d", lineCounter++),
                        indent = 2,
                        tokens = lineTokens,
                        reflection = lyric.isHero || idx % 3 == 0,
                        cursorColor = cursorHex,
                        isHeroLine = lyric.isHero,
                        autocompleteAnchorChar = if (useAc) colBeforeString else null,
                        autocompleteLabel = if (useAc) chunk.split(' ').firstOrNull()?.take(14) ?: verb else null,
                        autocompleteSig = if (useAc) "(feel: true)" else null,
                        autocompleteOpenT = acOpen,
                        autocompleteSelectT = acSelect,
                        autocompleteAcceptT = acAccept,
                        squiggleStartChar = if (useSq) colBeforeString else null,
                        squiggleEndChar = if (useSq) colBeforeString + quoted.length else null,
                        squiggleT = if (useSq) bodyT1 else null,
                        liveReplaceOld = if (hasReplace) "\"${lyric.liveReplaceOld.trim().take(20)}\"" else null,
                        liveReplaceColStart = if (hasReplace) colBeforeString else null,
                        liveReplaceOldStart = if (hasReplace) bodyT0 else null,
                        liveReplaceOldEnd = if (hasReplace && replaceAt != null) bodyT0 + (replaceAt - bodyT0) * 0.55 else null,
                        liveReplaceSelectStart = if (hasReplace && replaceAt != null) bodyT0 + (replaceAt - bodyT0) * 0.65 else null,
                        liveReplaceAt = replaceAt,
                        badgeText = badgeTxt,
                        badgeT = if (badgeTxt != null) segT1 else null,
                        startT = segT0,
                        endT = segT1
                    )
                )
            }
        }

        // Closing brace line (for non-Python skins) or poetic comment outro
        val closeT0 = (input.durationSec - 1.75).coerceAtLeast((specs.lastOrNull()?.endT ?: 4.0) + 0.25)
        val closeT1 = (closeT0 + 0.35).coerceAtMost(input.durationSec - 0.35)
        val closeToken = if (skin == LanguageSkin.PYTHON) {
            CodeTokenSpec("# end ${fnName}", "comment", closeT0, closeT1, italic = true)
        } else {
            CodeTokenSpec("}", "brViolet", closeT0, closeT1)
        }
        specs.add(
            CodeLineSpec(
                num = String.format(Locale.US, "%02d", lineCounter),
                indent = 0,
                tokens = listOf(closeToken),
                cursorColor = skin.accentCol,
                startT = closeT0,
                endT = closeT1
            )
        )

        return specs
    }

    private fun splitLyricForMinimap(text: String, maxChunkLen: Int): List<String> {
        if (text.length <= maxChunkLen) return listOf(text)
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        val result = mutableListOf<String>()
        val current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (candidate.length <= maxChunkLen) {
                if (current.isNotEmpty()) current.append(' ')
                current.append(word)
            } else {
                if (current.isNotEmpty()) {
                    result.add(current.toString())
                    current.clear()
                }
                if (word.length > maxChunkLen) {
                    result.add(word.take(maxChunkLen))
                } else {
                    current.append(word)
                }
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result.ifEmpty { listOf(text.take(maxChunkLen)) }
    }

    private fun buildImpactTimes(specs: List<CodeLineSpec>, duration: Double): List<Pair<Double, Double>> {
        val list = mutableListOf(0.25 to 0.85)
        specs.drop(1).dropLast(1).forEachIndexed { i, spec ->
            if (spec.isHeroLine) {
                list.add(spec.startT to 1.28)
            } else if (i % 3 == 0) {
                list.add(spec.startT to 1.05)
            }
        }
        return list.filter { it.first < duration - 0.5 }.distinctBy { (it.first * 4).roundToInt() }.take(16)
    }

    private fun buildGlitchWindows(specs: List<CodeLineSpec>): List<Triple<Double, Double, Double>> {
        val out = mutableListOf<Triple<Double, Double, Double>>()
        for (s in specs) {
            if (s.squiggleT != null) {
                out.add(Triple(s.squiggleT, s.squiggleT + 0.22, 0.88))
            }
            if (s.liveReplaceAt != null) {
                out.add(Triple(s.liveReplaceAt - 0.05, s.liveReplaceAt + 0.14, 0.72))
            }
        }
        return out
    }

    private fun buildRackFocusWindows(duration: Double, specs: List<CodeLineSpec>): List<String> {
        val mid = (duration * 0.50).coerceIn(3.5, max(4.0, duration - 3.5))
        val outroStart = (duration - 1.55).coerceAtLeast(mid + 1.2)
        return listOf(
            "{ t0: 0.00, t1: 0.48, shift: 56.0, mode: 'intro' }",
            "{ t0: ${fmt(mid)}, t1: ${fmt(mid + 0.78)}, shift: 68.0 }",
            "{ t0: ${fmt(outroStart)}, t1: ${fmt(duration)}, shift: 66.0, mode: 'outro' }"
        )
    }

    private fun buildCameraShots(
        specs: List<CodeLineSpec>,
        duration: Double,
        look: LookConfig
    ): List<String> {
        val pull = look.cameraPreset.camPull.toDouble()
        val bold = look.cameraPreset == CameraPreset.BOLDER_BERANI
        val d = { base: Double -> (base * pull).roundToInt() }

        val shots = mutableListOf<Pair<Double, String>>()
        // Act I: Dramatic high-tilt wide monitor opening -> snapOut dive
        shots.add(
            0.00 to "{ t: 0.00, dist: ${d(790.0)}, yaw: 0.50, pitch: -0.22, roll: 0.14, fov: 46, trackX: 0.25, panBiasX: -24, panBiasY: 22, curve: 'snapOut' }"
        )

        val bodyLines = specs.drop(1).dropLast(1)
        var lastT = 0.0
        var sign = -1.0

        bodyLines.forEachIndexed { idx, spec ->
            val t = spec.startT.coerceAtLeast(lastT + 0.42)
            if (t >= duration - 2.2) return@forEachIndexed

            // Midpoint wide flyover slam-out at ~50% through the song
            if (idx == bodyLines.size / 2 && bodyLines.size >= 4) {
                val flyDist = if (bold) d(560.0) else d(610.0)
                shots.add(
                    t to "{ t: ${fmt(t)}, dist: $flyDist, yaw: ${fmt(0.38 * sign)}, pitch: 0.24, roll: ${fmt(0.11 * sign)}, fov: 45, trackX: 0.35, panBiasX: -12, panBiasY: 8, curve: 'snapOut' }"
                )
                lastT = t
                sign = -sign
                return@forEachIndexed
            }

            if (spec.isHeroLine) {
                // Hitchcock Vertigo Dolly-Zoom ('zolly') setup + macro peak!
                val baseDist = if (bold) 232.0 else 268.0
                val yaw = (if (bold) 0.44 else 0.32) * sign
                val roll = (if (bold) 0.12 else 0.08) * sign
                shots.add(
                    t to "{ t: ${fmt(t)}, dist: ${d(baseDist + 85.0)}, yaw: ${fmt(yaw)}, pitch: -0.13, roll: ${fmt(roll)}, fov: 36, trackX: 0.92, panBiasX: -6, panBiasY: 0, curve: 'zolly' }"
                )
                val peakT = min(spec.endT, t + max(0.55, (spec.endT - t) * 0.68))
                if (peakT - t >= 0.40 && peakT < duration - 1.9) {
                    shots.add(
                        peakT to "{ t: ${fmt(peakT)}, dist: ${d(baseDist)}, yaw: ${fmt(yaw * 0.78)}, pitch: 0.09, roll: ${fmt(roll * 0.85)}, fov: 49, trackX: 0.96, panBiasX: 8, panBiasY: 0, curve: 'whip' }"
                    )
                    lastT = peakT
                } else {
                    lastT = t
                }
            } else if (spec.autocompleteAnchorChar != null) {
                // Slightly wider context so 3D IntelliSense popup is 100% unclipped
                shots.add(
                    t to "{ t: ${fmt(t)}, dist: ${d(415.0)}, yaw: ${fmt(0.30 * sign)}, pitch: 0.11, roll: ${fmt(0.08 * sign)}, fov: 41, trackX: 0.82, panBiasX: 12, panBiasY: -8, curve: 'float' }"
                )
                lastT = t
            } else {
                val baseDist = if (bold) (255.0 + (idx % 3) * 24.0) else (295.0 + (idx % 3) * 28.0)
                val yaw = (if (bold) 0.46 else 0.30) * sign
                val pitch = if (idx % 2 == 0) 0.14 else -0.14
                val roll = (if (bold) 0.12 else 0.07) * sign
                val curve = if (bold || idx % 2 == 0) "whip" else "float"
                shots.add(
                    t to "{ t: ${fmt(t)}, dist: ${d(baseDist)}, yaw: ${fmt(yaw)}, pitch: ${fmt(pitch)}, roll: ${fmt(roll)}, fov: 40, trackX: 0.90, panBiasX: 6, panBiasY: 0, curve: '$curve' }"
                )
                lastT = t
            }
            sign = -sign
        }

        // Poetic wide pull-back outro (ensuring >= 0.45s gap from last shot)
        val outroT = max(lastT + 0.55, duration - 1.65).coerceAtMost(duration - 0.30)
        if (outroT > lastT + 0.32) {
            shots.add(
                outroT to "{ t: ${fmt(outroT)}, dist: ${d(680.0)}, yaw: -0.26, pitch: 0.19, roll: -0.08, fov: 45, trackX: 0.30, panBiasX: -8, panBiasY: -8, curve: 'float' }"
            )
        }
        shots.add(
            duration to "{ t: ${fmt(duration)}, dist: ${d(820.0)}, yaw: -0.32, pitch: 0.23, roll: -0.09, fov: 46, trackX: 0.25, panBiasX: -8, panBiasY: -12, curve: 'float' }"
        )

        return shots.map { it.second }
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun jsEscape(s: String): String {
        return s.replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\"", "\\\"")
            .replace("\n", " ")
            .replace("\r", "")
    }
}
