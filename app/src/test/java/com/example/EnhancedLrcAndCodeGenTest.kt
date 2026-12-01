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
}
