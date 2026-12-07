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
    val exceedsMinimapLimit: Boolean = false,
    val badgeText: String? = null,
    val badgeColor: String = "#ff5370",
    val squiggleStartCol: Int? = null,
    val squiggleEndCol: Int? = null,
    val lyricId: String? = null,
    val rawCodeText: String = "",
    val isCustomized: Boolean = false
)

object ChoreographyCompiler {

    private const val MAX_SAFE_COLUMNS = 52
    const val WATERMARK_LINE_ID = "__watermark__"

    data class CompileInput(
        val songTitle: String,
        val artistName: String,
        val fileName: String,
        val fnName: String,
        val languageSkin: LanguageSkin,
        val durationSec: Double,
        val lyrics: List<LyricLine>,
        val lookConfig: LookConfig,
        val watermarkText: String = "// ig:@rifandifp",
        val translationText: String = "",
        val detectedBpm: Int = 112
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
        val badgeColor: String = "#ff5370",
        val badgeT: Double? = null,
        val startT: Double,
        val endT: Double,
        val lyricId: String? = null,
        val isCustomized: Boolean = false
    )

    fun sanitizeSlug(input: String): String {
        return input.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "kineticode_track" }
    }

    fun defaultFileName(songTitle: String, skin: LanguageSkin): String {
        val camel = toCamelIdentifier(songTitle, fallback = "midnight")
        return "$camel.${skin.extension}"
    }

    fun toCamelIdentifier(raw: String, fallback: String): String {
        val parts = raw.trim()
            .split(Regex("[^a-zA-Z0-9]+"))
            .filter { it.isNotBlank() }
        if (parts.isEmpty()) return fallback
        val joined = parts.mapIndexed { index, part ->
            val lower = part.lowercase(Locale.US)
            if (index == 0) lower else lower.replaceFirstChar { it.uppercaseChar() }
        }.joinToString("").take(22)
        return when {
            joined.isBlank() -> fallback
            joined.first().isDigit() -> "_$joined"
            else -> joined
        }
    }

    fun toPascalIdentifier(raw: String, fallback: String): String {
        val parts = raw.trim()
            .split(Regex("[^a-zA-Z0-9]+"))
            .filter { it.isNotBlank() }
        if (parts.isEmpty()) return fallback
        val joined = parts.joinToString("") { part ->
            part.lowercase(Locale.US).replaceFirstChar { it.uppercaseChar() }
        }.take(22)
        return when {
            joined.isBlank() -> fallback
            joined.first().isDigit() -> "_$joined"
            else -> joined
        }
    }

    fun buildPreviewLines(input: CompileInput): List<PreviewCodeLine> {
        val specs = buildCodeLineSpecs(input)
        return specs.map { spec ->
            val rawCode = spec.tokens.joinToString("") { it.text }
            val totalLen = spec.indent + rawCode.length
            PreviewCodeLine(
                num = spec.num,
                indent = spec.indent,
                tokens = spec.tokens.map { PreviewToken(it.text, it.color) },
                isHero = spec.isHeroLine,
                exceedsMinimapLimit = totalLen > MAX_SAFE_COLUMNS,
                badgeText = spec.badgeText,
                badgeColor = spec.badgeColor,
                squiggleStartCol = spec.squiggleStartChar,
                squiggleEndCol = spec.squiggleEndChar,
                lyricId = spec.lyricId,
                rawCodeText = rawCode,
                isCustomized = spec.isCustomized
            )
        }
    }

    private fun computeTimeline(input: CompileInput): Triple<Double, Double, Double> {
        val sortedLyrics = input.lyrics.sortedBy { it.startSec }
        val maxLyricEnd = sortedLyrics.maxOfOrNull { it.endSec } ?: 12.0
        val baseDuration = max(input.durationSec, maxLyricEnd + 0.6).coerceAtLeast(5.0)
        if (!input.lookConfig.outroEnabled) {
            return Triple(baseDuration, baseDuration - 1.40, baseDuration)
        }
        val closeT0 = max(maxLyricEnd + 0.22, baseDuration - 0.30)
        val closeT1 = closeT0 + 0.30
        val outroStartT = closeT1 + 0.16
        // 4 lines: 0.14 + 0.45 + 0.10 + 0.42 + 0.12 + 0.72 + 0.10 + 0.38 = 2.43s, then 1.20s hold+fade
        val finalDuration = outroStartT + 2.43 + 1.20
        return Triple(finalDuration, closeT0, outroStartT)
    }

    fun computeEffectiveDurationSec(input: CompileInput): Double {
        return computeTimeline(input).first
    }

    fun compile(input: CompileInput): String {
        val (duration, _, computedOutroStart) = computeTimeline(input)
        val totalFrames = (duration * 120.0).roundToInt()

        val brand = input.songTitle.trim().uppercase(Locale.US).ifBlank { "UNTITLED" }
        val slug = sanitizeSlug(input.songTitle)
        val fileTitle = input.fileName.trim().ifBlank { defaultFileName(input.songTitle, input.languageSkin) }
        val brandTab = "${slug.take(14)}.${input.languageSkin.extension}"
        val fnName = toCamelIdentifier(
            raw = input.artistName.ifBlank { input.fnName },
            fallback = "artist"
        )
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
        sb.appendLine("  bpm: ${input.detectedBpm.coerceIn(60, 200)}.0,")
        sb.appendLine("  beatPhase: 0.025,")
        sb.appendLine("  bassShake: ${look.bassShakeEnabled},")
        sb.appendLine("  bassShakeIntensity: ${fmt(look.bassShakeIntensity.toDouble())},")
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

        val ideTheme = look.ideTheme
        sb.appendLine("export const IDE_THEME = {")
        sb.appendLine("  name: '${ideTheme.displayName}',")
        sb.appendLine("  bg: '${ideTheme.bgHex}',")
        sb.appendLine("  surface: '${ideTheme.surfaceHex}',")
        sb.appendLine("  accent: '${ideTheme.accentHex}',")
        sb.appendLine("};")
        sb.appendLine()
        sb.appendLine("export const PALETTE = {")
        sb.appendLine("  kw: '${ideTheme.kwHex}',")
        sb.appendLine("  fn: '${ideTheme.fnHex}',")
        sb.appendLine("  obj: '#e06c75',")
        sb.appendLine("  strGold: '#e5a96c',")
        sb.appendLine("  strGreen: '${ideTheme.strHex}',")
        sb.appendLine("  teal: '#56b6c2',")
        sb.appendLine("  orange: '${ideTheme.numHex}',")
        sb.appendLine("  danger: '#ff5370',")
        sb.appendLine("  white: '#e6edf3',")
        sb.appendLine("  punct: '#b8c0cc',")
        sb.appendLine("  brGold: '#e5c07b',")
        sb.appendLine("  brViolet: '${ideTheme.kwHex}',")
        sb.appendLine("  brCyan: '#56b6c2',")
        sb.appendLine("  comment: '${ideTheme.commentHex}',")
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
        val customCmd = look.customStartCommand.trim().ifBlank { "${skin.runCommandPrefix} ${jsEscape(fileTitle)}" }
        val customBadge = look.customExitCode.trim().ifBlank { "EXIT 0 · DONE" }
        val promptSlug = slug.take(14)
        sb.appendLine("export const TERMINAL_LOGS = [")
        sb.appendLine("  { t0: 0.15, t1: 0.55, prefix: '$promptSlug@dev ', pCol: '#98c379', text: '~/$promptSlug (main*) $ $customCmd', col: '#d1d5db' },")
        sb.appendLine("  { t0: ${fmt(midLogT)}, t1: ${fmt(midLogT + 0.5)}, prefix: 'warn ', pCol: '#e5c07b', text: 'signal drift at ${jsEscape(fnName)}()', col: '#9ca3af' },")
        sb.appendLine("  { t0: ${fmt(climaxLogT)}, t1: ${fmt(climaxLogT + 0.5)}, prefix: 'info ', pCol: '#61afef', text: 'chorus hook locked cleanly', col: '#e5c07b' },")
        sb.appendLine("  { t0: ${fmt(endLogT)}, t1: ${fmt(endLogT + 0.55)}, prefix: '✓ ', pCol: '#98c379', text: 'compiled ${jsEscape(brand)} · 0 errors', col: '#98c379' },")
        sb.appendLine("];")
        sb.appendLine()

        // Poetic Terminal Execution Outro (slides up bottom terminal at the end of the clip and finishes right before video ends)
        val outroStartT = computedOutroStart
        val outroPoeticMsg = look.outroMessage.trim().ifBlank {
            val cleanSong = input.songTitle.trim().takeIf { it.isNotBlank() && !it.equals("UNTITLED", ignoreCase = true) }
            if (cleanSong != null) "Still playing \"$cleanSong\" in my head..." else "Still thinking of you..."
        }
        val cleanCredit = input.watermarkText.trim().removePrefix("//").removePrefix("#").trim()
            .ifBlank { "KinetiCode · $artist" }
        val l1T0 = outroStartT + 0.14
        val l1T1 = l1T0 + 0.45
        val l2T0 = l1T1 + 0.10
        val l2T1 = l2T0 + 0.42
        val l3T0 = l2T1 + 0.12
        val l3T1 = l3T0 + 0.72
        val l4T0 = l3T1 + 0.10
        val l4T1 = l4T0 + 0.38
        sb.appendLine("export const OUTRO_TERMINAL = {")
        sb.appendLine("  enabled: ${look.outroEnabled},")
        sb.appendLine("  startT: ${fmt(outroStartT)},")
        sb.appendLine("  endT: ${fmt(duration)},")
        sb.appendLine("  statusBadge: '${jsEscape(customBadge)}',")
        sb.appendLine("  lines: [")
        sb.appendLine("    { t0: ${fmt(l1T0)}, t1: ${fmt(l1T1)}, prefix: '$promptSlug@dev $ ', pCol: '#61afef', text: '$customCmd', col: '#e6edf3' },")
        sb.appendLine("    { t0: ${fmt(l2T0)}, t1: ${fmt(l2T1)}, prefix: '▸ ', pCol: '#c678dd', text: 'running ${jsEscape(fnName)}(${jsEscape(toPascalIdentifier(input.songTitle.takeIf { !it.equals("UNTITLED", true) }.orEmpty(), "Love"))})...', col: '#9ca3af' },")
        sb.appendLine("    { t0: ${fmt(l3T0)}, t1: ${fmt(l3T1)}, prefix: '✓ Done: ', pCol: '#98c379', text: '${jsEscape(outroPoeticMsg)}', col: '#e5c07b', highlight: true },")
        sb.appendLine("    { t0: ${fmt(l4T0)}, t1: ${fmt(l4T1)}, prefix: '  ', pCol: '#5c6370', text: '${jsEscape(cleanCredit)}  ·  0 errors  ·  120fps', col: '#56b6c2' },")
        sb.appendLine("  ],")
        sb.appendLine("};")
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
                sb.appendLine("    badge: { text: '${jsEscape(spec.badgeText)}', tStart: ${fmt(spec.badgeT)}, color: '${spec.badgeColor}' },")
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
        val artistIdent = toCamelIdentifier(
            raw = input.artistName.ifBlank { input.fnName },
            fallback = "artist"
        )
        val songParamIdent = toPascalIdentifier(
            raw = input.songTitle.takeIf { !it.equals("UNTITLED", ignoreCase = true) }.orEmpty(),
            fallback = "Love"
        )
        val sortedLyrics = input.lyrics.sortedBy { it.startSec }.ifEmpty {
            listOf(
                LyricLine(startSec = 0.60, endSec = 3.80, text = "It don't matter when I'm coming home to you", isHero = true),
                LyricLine(startSec = 4.10, endSec = 7.40, text = "To bring me closer to Heaven with you", isHero = true, useSquiggle = true, badgeText = "! resolved: with you")
            )
        }
        val firstT = sortedLyrics.first().startSec
        val headerEnd = if (firstT >= 0.75) {
            0.68
        } else {
            min(0.34, max(0.16, firstT))
        }
        val specs = mutableListOf<CodeLineSpec>()

        // Line 01: Realistic file header comment (`// @kineticode · <fileName>`)
        val commentPrefix = if (skin == LanguageSkin.PYTHON) "# " else "// "
        val introCommentEnd = headerEnd * 0.42
        val introCommentText = "${commentPrefix}@kineticode · ${input.fileName.trim().ifBlank { "track.${skin.extension}" }}"
        specs.add(
            CodeLineSpec(
                num = "01",
                indent = 0,
                tokens = listOf(
                    CodeTokenSpec(introCommentText, "comment", 0.00, introCommentEnd, italic = true)
                ),
                cursorColor = "#ffffff",
                startT = 0.00,
                endT = introCommentEnd
            )
        )

        // Line 02: `async function <penyanyi>(<JudulLagu>) {`
        val fnStart = introCommentEnd
        val fnSpan = max(0.10, headerEnd - fnStart)
        val headerTokens = when (skin) {
            LanguageSkin.RUST -> listOf(
                CodeTokenSpec("pub ", "kw", fnStart, fnStart + fnSpan * 0.18),
                CodeTokenSpec("async ", "kw", fnStart + fnSpan * 0.18, fnStart + fnSpan * 0.36),
                CodeTokenSpec("fn ", "kw", fnStart + fnSpan * 0.36, fnStart + fnSpan * 0.50),
                CodeTokenSpec(artistIdent, "fn", fnStart + fnSpan * 0.50, fnStart + fnSpan * 0.72),
                CodeTokenSpec("(", "punct", fnStart + fnSpan * 0.72, fnStart + fnSpan * 0.76),
                CodeTokenSpec(songParamIdent, "obj", fnStart + fnSpan * 0.76, fnStart + fnSpan * 0.88),
                CodeTokenSpec(") ", "punct", fnStart + fnSpan * 0.88, fnStart + fnSpan * 0.93),
                CodeTokenSpec("{", "punct", fnStart + fnSpan * 0.93, headerEnd)
            )
            LanguageSkin.PYTHON -> listOf(
                CodeTokenSpec("async ", "kw", fnStart, fnStart + fnSpan * 0.25),
                CodeTokenSpec("def ", "kw", fnStart + fnSpan * 0.25, fnStart + fnSpan * 0.45),
                CodeTokenSpec(artistIdent, "fn", fnStart + fnSpan * 0.45, fnStart + fnSpan * 0.72),
                CodeTokenSpec("(", "punct", fnStart + fnSpan * 0.72, fnStart + fnSpan * 0.76),
                CodeTokenSpec(songParamIdent, "obj", fnStart + fnSpan * 0.76, fnStart + fnSpan * 0.88),
                CodeTokenSpec("):", "punct", fnStart + fnSpan * 0.88, headerEnd)
            )
            LanguageSkin.KOTLIN -> listOf(
                CodeTokenSpec("suspend ", "kw", fnStart, fnStart + fnSpan * 0.25),
                CodeTokenSpec("fun ", "kw", fnStart + fnSpan * 0.25, fnStart + fnSpan * 0.45),
                CodeTokenSpec(artistIdent, "fn", fnStart + fnSpan * 0.45, fnStart + fnSpan * 0.72),
                CodeTokenSpec("(", "punct", fnStart + fnSpan * 0.72, fnStart + fnSpan * 0.76),
                CodeTokenSpec(songParamIdent, "obj", fnStart + fnSpan * 0.76, fnStart + fnSpan * 0.88),
                CodeTokenSpec(") ", "punct", fnStart + fnSpan * 0.88, fnStart + fnSpan * 0.93),
                CodeTokenSpec("{", "punct", fnStart + fnSpan * 0.93, headerEnd)
            )
            else -> listOf(
                CodeTokenSpec("async ", "kw", fnStart, fnStart + fnSpan * 0.22),
                CodeTokenSpec("function ", "kw", fnStart + fnSpan * 0.22, fnStart + fnSpan * 0.46),
                CodeTokenSpec(artistIdent, "fn", fnStart + fnSpan * 0.46, fnStart + fnSpan * 0.70),
                CodeTokenSpec("(", "punct", fnStart + fnSpan * 0.70, fnStart + fnSpan * 0.75),
                CodeTokenSpec(songParamIdent, "obj", fnStart + fnSpan * 0.75, fnStart + fnSpan * 0.88),
                CodeTokenSpec(") ", "punct", fnStart + fnSpan * 0.88, fnStart + fnSpan * 0.93),
                CodeTokenSpec("{", "punct", fnStart + fnSpan * 0.93, headerEnd)
            )
        }
        specs.add(
            CodeLineSpec(
                num = "02",
                indent = 0,
                tokens = headerTokens,
                cursorColor = "#ffffff",
                startT = fnStart,
                endT = headerEnd
            )
        )

        var lineCounter = 3
        val totalSpokenCount = sortedLyrics.count { !it.isPauseComment }
        val lastSpokenIdx = sortedLyrics.indexOfLast { !it.isPauseComment }
        val watermarkAfterSpoken = when {
            totalSpokenCount >= 6 -> (totalSpokenCount * 0.35).roundToInt().coerceIn(2, 4)
            totalSpokenCount >= 2 -> 1
            else -> 1
        }
        var watermarkInserted = false
        var spokenOrder = 0
        val translationLines = input.translationText
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        sortedLyrics.forEachIndexed { idx, lyric ->
            val prevEnd = specs.lastOrNull()?.endT ?: headerEnd
            val isFinalSpoken = idx == lastSpokenIdx && !lyric.isPauseComment
            val synthLines = PoeticCodeSynthesizer.synthesize(
                lyric = lyric,
                lineIndex = spokenOrder,
                isFinalLine = isFinalSpoken,
                prevLineEndT = prevEnd
            )
            if (!lyric.isPauseComment && synthLines.isNotEmpty()) {
                spokenOrder++
            }

            synthLines.forEachIndexed { subIdx, synth ->
                val isFirstSub = subIdx == 0
                val isLastSub = subIdx == synthLines.lastIndex

                val mappedTokens = synth.tokens.map { st ->
                    CodeTokenSpec(
                        text = st.text,
                        color = st.color,
                        t0 = st.t0,
                        t1 = st.t1,
                        hero = st.hero,
                        snapIn = st.snapIn,
                        italic = st.italic
                    )
                }

                val cursorHex = "#ffffff"

                val methodCol = synth.methodEndCol
                val useAc = !lyric.isPauseComment &&
                    isFirstSub &&
                    lyric.useAutocomplete &&
                    methodCol != null &&
                    methodCol in 3..24
                val acOpen = if (useAc) (synth.startT + 0.08).coerceAtMost(synth.endT - 0.30) else null
                val acSelect = if (useAc && acOpen != null) acOpen + 0.15 else null
                val acAccept = if (useAc && acOpen != null) acOpen + 0.30 else null

                val sqStart = synth.stringStartCol
                val sqEnd = synth.stringEndCol
                val useSq = !lyric.isPauseComment && isLastSub && lyric.useSquiggle && sqStart != null && sqEnd != null
                val badgeTxt = if (!lyric.isPauseComment && isLastSub) lyric.badgeText.trim().ifBlank { null } else null

                specs.add(
                    CodeLineSpec(
                        num = String.format(Locale.US, "%02d", lineCounter++),
                        indent = 2,
                        tokens = mappedTokens,
                        reflection = !lyric.isPauseComment && (lyric.isHero || spokenOrder % 3 == 0),
                        cursorColor = cursorHex,
                        isHeroLine = !lyric.isPauseComment && lyric.isHero,
                        autocompleteAnchorChar = if (useAc) methodCol else null,
                        autocompleteLabel = if (useAc) synth.methodLabel else null,
                        autocompleteSig = if (useAc) "($songParamIdent: true)" else null,
                        autocompleteOpenT = acOpen,
                        autocompleteSelectT = acSelect,
                        autocompleteAcceptT = acAccept,
                        squiggleStartChar = if (useSq) sqStart else null,
                        squiggleEndChar = if (useSq) sqEnd else null,
                        squiggleT = if (useSq) (synth.endT - 0.14).coerceAtLeast(synth.startT + 0.12) else null,
                        badgeText = badgeTxt,
                        badgeColor = lyric.badgeColor.ifBlank { "#ff5370" },
                        badgeT = if (badgeTxt != null) (synth.endT - 0.08).coerceAtLeast(synth.startT + 0.15) else null,
                        startT = synth.startT,
                        endT = synth.endT,
                        lyricId = lyric.id,
                        isCustomized = lyric.customCode.isNotBlank()
                    )
                )
            }

            // Dual-Language Translation Comment (`// terjemahan`) below the main lyric line
            if (input.lookConfig.dualLangEnabled && !lyric.isPauseComment) {
                val trText = translationLines.getOrNull((spokenOrder - 1).coerceAtLeast(0))
                if (!trText.isNullOrBlank()) {
                    val trPrefix = if (skin == LanguageSkin.PYTHON) "# " else "// "
                    val trStart = (specs.lastOrNull()?.startT ?: lyric.startSec) + 0.10
                    val trEnd = (specs.lastOrNull()?.endT ?: lyric.endSec).coerceAtLeast(trStart + 0.20)
                    specs.add(
                        CodeLineSpec(
                            num = String.format(Locale.US, "%02d", lineCounter++),
                            indent = 2,
                            tokens = listOf(
                                CodeTokenSpec("$trPrefix$trText", "comment", trStart, trEnd, italic = true)
                            ),
                            cursorColor = "#ffffff",
                            startT = trStart,
                            endT = trEnd
                        )
                    )
                }
            }

            // Slip inline watermark comment (default `// ig:@rifandifp`) right between lyric lines
            val wmTrimmed = input.watermarkText.trim()
            if (!watermarkInserted && wmTrimmed.isNotBlank() && !lyric.isPauseComment && spokenOrder == watermarkAfterSpoken) {
                val curEnd = specs.lastOrNull()?.endT ?: lyric.endSec
                val nextStart = sortedLyrics.getOrNull(idx + 1)?.startSec ?: (curEnd + 0.55)
                val gap = nextStart - curEnd
                val wmT0 = if (gap >= 0.30) curEnd + 0.06 else max(curEnd - 0.12, lyric.startSec + 0.15)
                val wmT1 = if (gap >= 0.30) min(nextStart - 0.06, wmT0 + 0.32) else (wmT0 + 0.20)
                val wmPrefix = if (skin == LanguageSkin.PYTHON) "# " else "// "
                val wmFinalText = if (wmTrimmed.startsWith("//") || wmTrimmed.startsWith("#")) {
                    wmTrimmed
                } else {
                    "$wmPrefix$wmTrimmed"
                }
                specs.add(
                    CodeLineSpec(
                        num = String.format(Locale.US, "%02d", lineCounter++),
                        indent = 2,
                        tokens = listOf(
                            CodeTokenSpec(
                                text = wmFinalText,
                                color = "comment",
                                t0 = max(0.0, wmT0),
                                t1 = max(wmT0 + 0.16, wmT1),
                                italic = true
                            )
                        ),
                        cursorColor = "#ffffff",
                        startT = max(0.0, wmT0),
                        endT = max(wmT0 + 0.16, wmT1),
                        lyricId = WATERMARK_LINE_ID
                    )
                )
                watermarkInserted = true
            }
        }

        // Closing brace line matching screenshot (`}`)
        val lastSpecEnd = specs.lastOrNull()?.endT ?: 4.0
        val closeT0 = if (input.lookConfig.outroEnabled) {
            max(lastSpecEnd + 0.20, input.durationSec - 0.30)
        } else {
            (input.durationSec - 1.40).coerceAtLeast(lastSpecEnd + 0.18)
        }
        val closeT1 = closeT0 + 0.30
        val closeToken = if (skin == LanguageSkin.PYTHON) {
            CodeTokenSpec("# end $artistIdent", "comment", closeT0, closeT1, italic = true)
        } else {
            CodeTokenSpec("}", "punct", closeT0, closeT1)
        }
        specs.add(
            CodeLineSpec(
                num = String.format(Locale.US, "%02d", lineCounter),
                indent = 0,
                tokens = listOf(closeToken),
                cursorColor = "#ffffff",
                startT = closeT0,
                endT = closeT1
            )
        )

        return specs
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
        // Act I: Silky wide-angle curved monitor glide-in (no jarring whip)
        shots.add(
            0.00 to "{ t: 0.00, dist: ${d(720.0)}, yaw: 0.34, pitch: -0.14, roll: 0.08, fov: 44, trackX: 0.35, panBiasX: -16, panBiasY: 14, curve: 'float' }"
        )

        val bodyLines = specs.drop(1).dropLast(1)
        var lastT = 0.0

        bodyLines.forEachIndexed { idx, spec ->
            // Skip tiny comment lines from forcing sudden camera cuts
            val isCommentOnly = spec.tokens.size == 1 && spec.tokens[0].color == "comment"
            if (isCommentOnly) return@forEachIndexed

            val t = spec.startT.coerceAtLeast(lastT + 0.55)
            if (t >= duration - 2.0) return@forEachIndexed

            // Smooth sinusoidal cinema arc instead of abrupt +/- flips on every single line
            val phase = idx * 0.85
            val smoothYaw = kotlin.math.sin(phase) * (if (bold) 0.28 else 0.22)
            val smoothPitch = kotlin.math.cos(phase * 0.7) * 0.09
            val smoothRoll = kotlin.math.sin(phase) * (if (bold) 0.065 else 0.05)

            // Gentle midpoint breathing pull at ~50% through the lyrics
            if (idx == bodyLines.size / 2 && bodyLines.size >= 4) {
                val flyDist = if (bold) d(500.0) else d(540.0)
                shots.add(
                    t to "{ t: ${fmt(t)}, dist: $flyDist, yaw: ${fmt(smoothYaw)}, pitch: 0.14, roll: ${fmt(smoothRoll)}, fov: 43, trackX: 0.50, panBiasX: -8, panBiasY: 4, curve: 'float' }"
                )
                lastT = t
                return@forEachIndexed
            }

            if (spec.isHeroLine) {
                // Smooth cinematic Dolly-Zoom ('zolly') glide into climax
                val baseDist = if (bold) 258.0 else 285.0
                shots.add(
                    t to "{ t: ${fmt(t)}, dist: ${d(baseDist + 65.0)}, yaw: ${fmt(smoothYaw)}, pitch: -0.08, roll: ${fmt(smoothRoll)}, fov: 38, trackX: 0.88, panBiasX: -4, panBiasY: 0, curve: 'zolly' }"
                )
                val peakT = min(spec.endT, t + max(0.65, (spec.endT - t) * 0.68))
                if (peakT - t >= 0.45 && peakT < duration - 1.8) {
                    shots.add(
                        peakT to "{ t: ${fmt(peakT)}, dist: ${d(baseDist)}, yaw: ${fmt(smoothYaw * 0.80)}, pitch: 0.05, roll: ${fmt(smoothRoll * 0.75)}, fov: 45, trackX: 0.92, panBiasX: 4, panBiasY: 0, curve: 'float' }"
                    )
                    lastT = peakT
                } else {
                    lastT = t
                }
            } else if (spec.autocompleteAnchorChar != null) {
                shots.add(
                    t to "{ t: ${fmt(t)}, dist: ${d(400.0)}, yaw: ${fmt(smoothYaw)}, pitch: 0.08, roll: ${fmt(smoothRoll)}, fov: 41, trackX: 0.82, panBiasX: 10, panBiasY: -6, curve: 'float' }"
                )
                lastT = t
            } else {
                val baseDist = (if (bold) 288.0 else 312.0) + (idx % 3) * 18.0
                shots.add(
                    t to "{ t: ${fmt(t)}, dist: ${d(baseDist)}, yaw: ${fmt(smoothYaw)}, pitch: ${fmt(smoothPitch)}, roll: ${fmt(smoothRoll)}, fov: 40, trackX: 0.88, panBiasX: 4, panBiasY: 0, curve: 'float' }"
                )
                lastT = t
            }
        }

        // Poetic silky wide pull-back outro (tilts gently toward expanding bottom Terminal panel when enabled)
        val outroT = max(lastT + 0.55, duration - 2.45).coerceAtMost(duration - 0.50)
        if (look.outroEnabled) {
            if (outroT > lastT + 0.30) {
                shots.add(
                    outroT to "{ t: ${fmt(outroT)}, dist: ${d(540.0)}, yaw: -0.14, pitch: 0.14, roll: -0.03, fov: 44, trackX: 0.25, panBiasX: -24, panBiasY: -108, curve: 'float' }"
                )
            }
            shots.add(
                duration to "{ t: ${fmt(duration)}, dist: ${d(620.0)}, yaw: -0.18, pitch: 0.16, roll: -0.04, fov: 45, trackX: 0.20, panBiasX: -18, panBiasY: -124, curve: 'float' }"
            )
        } else {
            if (outroT > lastT + 0.35) {
                shots.add(
                    outroT to "{ t: ${fmt(outroT)}, dist: ${d(620.0)}, yaw: -0.20, pitch: 0.14, roll: -0.05, fov: 44, trackX: 0.35, panBiasX: -6, panBiasY: -6, curve: 'float' }"
                )
            }
            shots.add(
                duration to "{ t: ${fmt(duration)}, dist: ${d(760.0)}, yaw: -0.24, pitch: 0.17, roll: -0.06, fov: 45, trackX: 0.28, panBiasX: -6, panBiasY: -10, curve: 'float' }"
            )
        }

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
