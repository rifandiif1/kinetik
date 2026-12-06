package com.example

import com.example.data.model.LanguageSkin
import com.example.data.model.LookConfig
import com.example.domain.ChoreographyCompiler
import com.example.domain.LyricTimestampParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancedLrcAndCodeGenTest {

    private val sampleEnhancedLrc = """
[02:15.44]'Cause <02:15.70>with <02:15.96>all <02:16.57>these <02:16.93>things <02:17.33>we <02:17.72>do
[02:18.58]It <02:18.83>don't <02:19.11>matter <02:19.79>when <02:20.15>I'm <02:20.53>coming <02:21.32>home <02:21.65>to <02:21.98>you
[02:23.00]
[02:23.14]And <02:23.36>I've <02:23.58>always <02:24.26>been <02:24.66>true
[02:26.01]I've <02:26.46>waited <02:26.99>so <02:27.56>long <02:28.26>just <02:28.67>to <02:29.03>come <02:29.61>hold <02:30.46>you
[02:31.76]I'm <02:32.33>making <02:32.89>it <02:33.41>through
[02:34.75]It's <02:35.16>been <02:35.59>far <02:35.95>too <02:36.37>long
[02:37.72]We've <02:38.13>proven <02:38.84>our <02:39.22>love <02:39.99>over <02:40.69>time
[02:41.22]So <02:42.04>strong <02:43.48>in <02:43.99>all <02:44.38>that <02:44.74>we <02:45.15>do
[02:46.50]The <02:46.87>stars <02:47.30>in <02:47.67>the <02:48.04>night
[02:49.44]They <02:49.86>lend <02:50.22>me <02:50.59>their <02:50.97>light
[02:52.08]To <02:52.41>bring <02:53.16>me <02:53.78>closer <02:55.03>to <02:55.36>Heaven <02:56.50>with <02:56.89>you
    """.trimIndent()

    @Test
    fun parsesEnhancedLrcWordTimingsAndRebasesCleanly() {
        val parsed = LyricTimestampParser.parseAndAutoSync(
            raw = sampleEnhancedLrc,
            clipDurationSec = 44.0,
            hasUploadedMedia = true,
            userNudgeSec = 0.0
        )

        assertTrue("Should detect Enhanced LRC", parsed.isEnhancedLrc)
        assertEquals(11, parsed.lines.count { !it.isPauseComment })

        val line1 = parsed.lines.first()
        assertEquals("'Cause with all these things we do", line1.text)
        assertEquals(7, line1.words.size)
        // Rebased from 02:15.44 (135.44s) -> 0.00s!
        assertEquals(0.0, line1.words[0].startSec, 0.02)
        // `with` at 02:15.70 -> 0.26s!
        assertEquals(0.26, line1.words[1].startSec, 0.02)
        // `do` at 02:17.72 -> 2.28s!
        assertEquals(2.28, line1.words[6].startSec, 0.02)

        // Ensure zero raw `<mm:ss.xx>` tags leaked into text or words
        parsed.lines.forEach { line ->
            assertFalse("Raw angle tag leaked: ${line.text}", line.text.contains("<"))
            line.words.forEach { w ->
                assertFalse("Raw angle tag leaked in word: ${w.text}", w.text.contains("<"))
            }
        }

        val input = ChoreographyCompiler.CompileInput(
            songTitle = "Heaven With You",
            artistName = "Avenged Sevenfold",
            fileName = "heavenWithYou.ts",
            fnName = "avengedSevenfold",
            languageSkin = LanguageSkin.TYPESCRIPT,
            durationSec = 44.0,
            lyrics = parsed.lines,
            lookConfig = LookConfig()
        )
        val preview = ChoreographyCompiler.buildPreviewLines(input)
        val renderedCode = preview.joinToString("\n") { l ->
            val body = " ".repeat(l.indent) + l.tokens.joinToString("") { it.text }
            val badge = l.badgeText?.let { "   [$it]" }.orEmpty()
            "${l.num}  $body$badge"
        }
        println("=== GENERATED SCREENSHOT-STYLE CODE ===\n$renderedCode\n=======================================")

        assertTrue(renderedCode.contains("async function avengedSevenfold(HeavenWithYou) {"))
        assertFalse("Should NOT contain arrow syntax =>", renderedCode.contains("=>"))
        assertTrue("Should contain inline watermark // ig:@rifandifp", renderedCode.contains("// ig:@rifandifp"))
        assertTrue(renderedCode.contains("return "))
        assertTrue(preview.any { !it.badgeText.isNullOrBlank() && it.squiggleStartCol != null })

        val compiledJs = ChoreographyCompiler.compile(input)
        assertTrue(compiledJs.contains("export const LINES = ["))
        assertTrue(compiledJs.contains("// ig:@rifandifp"))
        val linesSection = compiledJs.substringAfter("export const LINES = [")
        assertFalse(linesSection.contains("=>"))
        assertTrue(compiledJs.contains("badge:"))
        assertTrue(compiledJs.contains("squiggle:"))
    }

    @Test
    fun alignsFullSongEnhancedLrcWithCustomTrimStartSec() {
        val trimmed = LyricTimestampParser.parseAndAutoSync(
            raw = sampleEnhancedLrc,
            clipDurationSec = 45.0,
            hasUploadedMedia = true,
            userNudgeSec = 0.0,
            trimStartSec = 135.0 // 02:15.00
        )
        assertTrue(trimmed.isEnhancedLrc)
        assertEquals(135.0, trimmed.autoShiftSec, 0.01)
        // [02:15.44] (135.44s) minus trimStartSec (135.00s) -> 0.44s!
        assertEquals(0.44, trimmed.lines.first().startSec, 0.02)
        assertEquals(0.70, trimmed.lines.first().words[1].startSec, 0.02)
    }

    @Test
    fun closingPunctuationFinishesBrisklyBeforeNextLine() {
        val parsed = LyricTimestampParser.parseAndAutoSync(
            raw = sampleEnhancedLrc,
            clipDurationSec = 44.0,
            hasUploadedMedia = true,
            userNudgeSec = 0.0
        )
        val compiledJs = ChoreographyCompiler.compile(
            ChoreographyCompiler.CompileInput(
                songTitle = "Heaven With You",
                artistName = "Avenged Sevenfold",
                fileName = "heavenWithYou.ts",
                fnName = "avengedSevenfold",
                languageSkin = LanguageSkin.TYPESCRIPT,
                durationSec = 44.0,
                lyrics = parsed.lines,
                lookConfig = LookConfig()
            )
        )
        // Inspect the `you` + `"` + `));` tokens on `ive.waited.soLong.justTo(come.hold("you"));`
        val youMatch = Regex("""tok\('you', 'strGold', ([0-9.]+), ([0-9.]+)""").find(compiledJs)
        val closeQuoteMatch = Regex("""tok\('you', 'strGold', [0-9.]+, [0-9.]+[^\n]*\n\s*tok\('\\"', 'strGold', ([0-9.]+), ([0-9.]+)\)""").find(compiledJs)
        val closeParenMatch = Regex("""tok\('you', 'strGold', [0-9.]+, [0-9.]+[^\n]*\n\s*tok\('\\"', 'strGold', [0-9.]+, [0-9.]+\),\n\s*tok\('\)\);', 'punct', ([0-9.]+), ([0-9.]+)\)""").find(compiledJs)

        assertTrue("Expected 'you' token", youMatch != null)
        assertTrue("Expected closing quote after 'you'", closeQuoteMatch != null)
        assertTrue("Expected closing )); after 'you'", closeParenMatch != null)

        val youT0 = youMatch!!.groupValues[1].toDouble()
        val youT1 = youMatch.groupValues[2].toDouble()
        val closeT1 = closeParenMatch!!.groupValues[2].toDouble()

        // "you" (3 chars) should type briskly (<= 0.30s), NOT stretch across the entire 1.3s gap!
        assertTrue("Expected 'you' to type briskly, got ${youT1 - youT0}s", (youT1 - youT0) <= 0.30)
        // `"` + `));` should finish within 0.12s right after 'you' finishes!
        assertTrue("Expected )); to finish right after 'you', gap=${closeT1 - youT1}s", (closeT1 - youT1) <= 0.12)
    }

    @Test
    fun customCodeAndNotifEditingAndWhiteCursorWorkEndToEnd() {
        val parsed = LyricTimestampParser.parseAndAutoSync(
            raw = sampleEnhancedLrc,
            clipDurationSec = 44.0,
            hasUploadedMedia = true,
            userNudgeSec = 0.0
        )
        val editedLyrics = parsed.lines.mapIndexed { idx, line ->
            if (idx == 0) {
                line.copy(
                    customCode = """return myHeart.keeps("holding on");""",
                    badgeText = "! CustomWarn: stay",
                    badgeColor = "#e5c07b",
                    useSquiggle = true
                )
            } else {
                line
            }
        }

        val input = ChoreographyCompiler.CompileInput(
            songTitle = "Heaven With You",
            artistName = "Avenged Sevenfold",
            fileName = "heavenWithYou.ts",
            fnName = "avengedSevenfold",
            languageSkin = LanguageSkin.TYPESCRIPT,
            durationSec = 44.0,
            lyrics = editedLyrics,
            lookConfig = LookConfig()
        )

        val preview = ChoreographyCompiler.buildPreviewLines(input)
        val editedPreview = preview.firstOrNull { it.lyricId == editedLyrics[0].id }
        assertTrue("Edited preview line should exist", editedPreview != null)
        assertTrue("Edited preview line should be marked customized", editedPreview!!.isCustomized)
        assertEquals("""return myHeart.keeps("holding on");""", editedPreview.rawCodeText)
        assertEquals("! CustomWarn: stay", editedPreview.badgeText)
        assertEquals("#e5c07b", editedPreview.badgeColor)
        assertTrue("Squiggle span should cover quoted string", editedPreview.squiggleStartCol != null && editedPreview.squiggleEndCol != null)
        assertTrue("Keyword 'return' should be syntax-colored as kw", editedPreview.tokens.any { it.text == "return" && it.colorKey == "kw" })
        assertTrue("Method 'keeps' should be syntax-colored as fn", editedPreview.tokens.any { it.text == "keeps" && it.colorKey == "fn" })
        assertTrue("Quoted string should be syntax-colored as strGold", editedPreview.tokens.any { it.text == "\"holding on\"" && it.colorKey == "strGold" })

        val compiledJs = ChoreographyCompiler.compile(input)
        assertTrue("Compiled JS should include custom badge", compiledJs.contains("! CustomWarn: stay"))
        assertTrue("Compiled JS should include custom code token", compiledJs.contains("tok('keeps', 'fn'"))
        assertTrue("Cursor color should be white #ffffff", compiledJs.contains("cursorColor: '#ffffff'"))
        assertFalse("Should not emit colored cursorColor", compiledJs.contains("cursorColor: '#61afef'"))
        assertFalse("Should not emit red cursorColor", compiledJs.contains("cursorColor: '#ff5370'"))
    }

    @Test
    fun compilesOutroTerminalWithCustomPoeticMessageAndToggle() {
        val parsed = LyricTimestampParser.parseAndAutoSync(
            raw = sampleEnhancedLrc,
            clipDurationSec = 44.0,
            hasUploadedMedia = true,
            userNudgeSec = 0.0
        )

        val enabledJs = ChoreographyCompiler.compile(
            ChoreographyCompiler.CompileInput(
                songTitle = "Heaven With You",
                artistName = "Avenged Sevenfold",
                fileName = "heavenWithYou.ts",
                fnName = "avengedSevenfold",
                languageSkin = LanguageSkin.TYPESCRIPT,
                durationSec = 44.0,
                lyrics = parsed.lines,
                lookConfig = LookConfig(
                    outroEnabled = true,
                    outroMessage = "Still waiting for you..."
                )
            )
        )
        assertTrue("Should export OUTRO_TERMINAL", enabledJs.contains("export const OUTRO_TERMINAL = {"))
        assertTrue("Outro should be enabled", enabledJs.contains("enabled: true"))
        assertTrue("Should contain custom poetic message", enabledJs.contains("Still waiting for you..."))
        assertTrue("Should contain watermark credits in terminal", enabledJs.contains("ig:@rifandifp"))

        val disabledJs = ChoreographyCompiler.compile(
            ChoreographyCompiler.CompileInput(
                songTitle = "Heaven With You",
                artistName = "Avenged Sevenfold",
                fileName = "heavenWithYou.ts",
                fnName = "avengedSevenfold",
                languageSkin = LanguageSkin.TYPESCRIPT,
                durationSec = 44.0,
                lyrics = parsed.lines,
                lookConfig = LookConfig(outroEnabled = false)
            )
        )
        assertTrue("Outro should be disabled when toggled off", disabledJs.contains("enabled: false"))

        val stripped = com.example.ui.components.stripLrcTimestampsToPlainLines(sampleEnhancedLrc)
        assertFalse("Stripped text must not contain [mm:ss] tags", stripped.contains("[02:"))
        assertFalse("Stripped text must not contain <mm:ss> tags", stripped.contains("<02:"))
        assertTrue("Stripped text should keep lyrics", stripped.contains("'Cause with all these things we do"))
    }

    @Test
    fun formatsAiWordSyncJsonIntoMonotonicEnhancedLrc() {
        val sampleJson = """
            {
              "lines": [
                {
                  "words": [
                    {"word": "'Cause", "startSec": 0.44},
                    {"word": "with", "startSec": 0.70},
                    {"word": "all", "startSec": 0.96}
                  ]
                },
                {
                  "words": [
                    {"word": "these", "startSec": 1.57},
                    {"word": "things", "startSec": 1.93}
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = com.example.data.remote.GeminiLyricSyncRepository.formatSyncedJsonToEnhancedLrc(
            jsonString = sampleJson,
            trimStartSec = 135.0,
            clipDurationSec = 10.0
        )

        assertEquals(2, result.lineCount)
        assertEquals(5, result.wordCount)
        assertTrue(result.enhancedLrc.contains("[02:15.44]'Cause <02:15.70>with <02:15.96>all"))
        assertTrue(result.enhancedLrc.contains("[02:16.57]these <02:16.93>things"))

        val parsed = LyricTimestampParser.parseAndAutoSync(
            raw = result.enhancedLrc,
            clipDurationSec = 10.0,
            hasUploadedMedia = true,
            userNudgeSec = 0.0,
            trimStartSec = 135.0
        )
        assertTrue("AI output must parse cleanly as Enhanced LRC", parsed.isEnhancedLrc)
        assertEquals(0.44, parsed.lines.first().words[0].startSec, 0.02)
        assertEquals(0.70, parsed.lines.first().words[1].startSec, 0.02)
    }
}
