package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.LyricTimestampParser
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.SyntaxGold
import com.example.ui.theme.SyntaxViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.max

private enum class TapSyncMode {
    PER_LINE,
    PER_WORD
}

private data class TapItem(
    val lineIndex: Int,
    val wordIndex: Int,
    val text: String,
    val isLineStart: Boolean
)

/**
 * Interactive Tap-to-Sync Studio modal:
 * Lets users paste plain lyrics (without timestamps) or re-sync existing lyrics by tapping along
 * to the trimmed audio track in either Per-Line LRC or Per-Word Enhanced LRC mode.
 */
@Composable
fun TapToSyncDialog(
    initialPlainOrLrcText: String,
    hasMedia: Boolean,
    isPlayingAudio: Boolean,
    clipPosSec: Double,
    trimStartSec: Double,
    clipDurationSec: Double,
    onTogglePlay: () -> Unit,
    onSeekAudio: (Double) -> Unit,
    onDismiss: () -> Unit,
    onApplySyncedLrc: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val initialCleanLines = remember(initialPlainOrLrcText) {
        stripLrcTimestampsToPlainLines(initialPlainOrLrcText)
    }

    var mode by remember { mutableStateOf(TapSyncMode.PER_LINE) }
    var editingSource by remember { mutableStateOf(initialCleanLines.isEmpty()) }
    var plainDraft by remember { mutableStateOf(initialCleanLines.joinToString("\n")) }

    val cleanLines = remember(plainDraft) {
        plainDraft.lines().map { it.trim() }.filter { it.isNotBlank() }
    }

    val tapItems = remember(cleanLines, mode) {
        if (mode == TapSyncMode.PER_LINE) {
            cleanLines.mapIndexed { i, line ->
                TapItem(lineIndex = i, wordIndex = 0, text = line, isLineStart = true)
            }
        } else {
            buildList {
                cleanLines.forEachIndexed { li, line ->
                    val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }
                    words.forEachIndexed { wi, w ->
                        add(TapItem(lineIndex = li, wordIndex = wi, text = w, isLineStart = wi == 0))
                    }
                }
            }
        }
    }

    val stampedTimes = remember(tapItems) { mutableStateListOf<Double>() }
    var tapPulseCount by remember { mutableIntStateOf(0) }
    val pulseScale by animateFloatAsState(
        targetValue = if (tapPulseCount % 2 == 0) 1f else 0.96f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 700f),
        label = "tap_pad_pulse"
    )
    val listState = rememberLazyListState()

    val nextIdx = stampedTimes.size
    val isFinished = tapItems.isNotEmpty() && nextIdx >= tapItems.size

    LaunchedEffect(nextIdx) {
        if (nextIdx in tapItems.indices) {
            listState.animateScrollToItem((nextIdx - 1).coerceAtLeast(0))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(22.dp))
                .background(SurfaceElevated)
                .border(1.dp, SyntaxViolet.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.TouchApp, contentDescription = null, tint = SyntaxViolet, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "TAP-TO-SYNC STUDIO",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = SyntaxViolet,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = "Ketuk Irama Buat Timestamp",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .testTag("close_tap_sync_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Tutup Tap-to-Sync", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }

            if (editingSource) {
                Text(
                    text = "Tempel teks lirik polos (1 baris per kalimat), lalu ketuk Mulai Sync:",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = plainDraft,
                    onValueChange = { plainDraft = it },
                    placeholder = {
                        Text(
                            text = "Cause with all these things we do\nIt don't matter when I'm coming home to you\nAnd I've always been true",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = TextPrimary
                    ),
                    minLines = 6,
                    maxLines = 10,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SyntaxViolet,
                        unfocusedBorderColor = BorderHairline,
                        focusedContainerColor = OledBlack,
                        unfocusedContainerColor = OledBlack,
                        cursorColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tap_sync_plain_lyrics_input")
                )
                Button(
                    onClick = {
                        stampedTimes.clear()
                        editingSource = false
                    },
                    enabled = cleanLines.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = SyntaxViolet, contentColor = OledBlack),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tap_sync_start_session_button")
                ) {
                    Text("Mulai Tap-to-Sync (${cleanLines.size} baris)", fontWeight = FontWeight.Bold)
                }
            } else {
                // Mode Selector: Per Baris vs Per Kata (Enhanced LRC)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OledBlack)
                            .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val isLine = mode == TapSyncMode.PER_LINE
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isLine) SyntaxViolet.copy(alpha = 0.24f) else Color.Transparent)
                                .clickable {
                                    mode = TapSyncMode.PER_LINE
                                    stampedTimes.clear()
                                }
                                .testTag("tap_sync_mode_line"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Per Baris",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = if (isLine) FontWeight.Bold else FontWeight.Normal,
                                color = if (isLine) SyntaxViolet else TextMuted
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (!isLine) SyntaxGold.copy(alpha = 0.22f) else Color.Transparent)
                                .clickable {
                                    mode = TapSyncMode.PER_WORD
                                    stampedTimes.clear()
                                }
                                .testTag("tap_sync_mode_word"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Per Kata (LRC+)",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                fontWeight = if (!isLine) FontWeight.Bold else FontWeight.Normal,
                                color = if (!isLine) SyntaxGold else TextMuted
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { editingSource = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Edit Teks", fontSize = 11.sp, color = TextSecondary)
                    }
                }

                // Live Audio Control Strip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(OledBlack)
                        .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onTogglePlay,
                                enabled = hasMedia,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (hasMedia) SyntaxBlue else SurfaceCard)
                                    .testTag("tap_sync_play_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlayingAudio) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlayingAudio) "Jeda" else "Putar",
                                    tint = if (hasMedia) OledBlack else TextMuted
                                )
                            }
                            Column {
                                Text(
                                    text = formatPreciseTime(clipPosSec),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SyntaxEmerald
                                )
                                Text(
                                    text = if (hasMedia) "dari ${LyricTimestampParser.formatTimestamp(clipDurationSec)}" else "Pilih lagu di Langkah 1 dulu",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    color = TextMuted
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    if (stampedTimes.isNotEmpty()) {
                                        val prevTime = stampedTimes.removeAt(stampedTimes.lastIndex)
                                        onSeekAudio(trimStartSec + max(0.0, prevTime - 1.2))
                                    }
                                },
                                enabled = stampedTimes.isNotEmpty(),
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceCard)
                                    .testTag("tap_sync_undo_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = "Undo ketukan terakhir",
                                    tint = if (stampedTimes.isNotEmpty()) SyntaxGold else TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    stampedTimes.clear()
                                    onSeekAudio(trimStartSec)
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceCard)
                                    .testTag("tap_sync_reset_button")
                            ) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = "Ulang dari awal",
                                    tint = SyntaxBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = {
                            if (tapItems.isEmpty()) 0f
                            else (stampedTimes.size.toFloat() / tapItems.size.toFloat()).coerceIn(0f, 1f)
                        },
                        color = SyntaxViolet,
                        trackColor = SurfaceCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }

                // Scrollable Lyric Sync Queue
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 130.dp, max = 210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(OledBlack)
                        .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    itemsIndexed(tapItems) { idx, item ->
                        val stamped = stampedTimes.getOrNull(idx)
                        val isTarget = idx == nextIdx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        isTarget -> SyntaxGold.copy(alpha = 0.16f)
                                        stamped != null -> SyntaxEmerald.copy(alpha = 0.08f)
                                        else -> Color.Transparent
                                    }
                                )
                                .border(
                                    width = if (isTarget) 1.dp else 0.dp,
                                    color = if (isTarget) SyntaxGold.copy(alpha = 0.65f) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stamped?.let { "[${formatPreciseTime(it)}]" }
                                    ?: if (isTarget) "▶ NEXT" else "  --:-- ",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                fontWeight = if (isTarget || stamped != null) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    isTarget -> SyntaxGold
                                    stamped != null -> SyntaxEmerald
                                    else -> TextMuted
                                }
                            )
                            Text(
                                text = if (mode == TapSyncMode.PER_WORD && item.isLineStart) "↵ ${item.text}" else item.text,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isTarget) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    isTarget -> TextPrimary
                                    stamped != null -> TextSecondary
                                    else -> TextMuted
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Huge Tactile TAP Pad
                val nextItem = tapItems.getOrNull(nextIdx)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .scale(pulseScale)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isFinished) SyntaxEmerald.copy(alpha = 0.18f)
                            else SyntaxViolet
                        )
                        .border(
                            width = 1.5.dp,
                            color = if (isFinished) SyntaxEmerald else SyntaxGold.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable(enabled = !isFinished && hasMedia) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            tapPulseCount++
                            if (!isPlayingAudio) {
                                onTogglePlay()
                            }
                            val prev = stampedTimes.lastOrNull() ?: -0.05
                            val stamp = max(prev + 0.05, clipPosSec)
                            stampedTimes.add(stamp)
                        }
                        .testTag("tap_sync_stamp_pad"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = when {
                                !hasMedia -> "PILIH LAGU DULU DI LANGKAH 1"
                                isFinished -> "SEMUA BARIS SELESAI DI-SYNC!"
                                else -> "KETUK SAAT MASUK (${stampedTimes.size + 1}/${tapItems.size})"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isFinished || !hasMedia) SyntaxEmerald else OledBlack
                        )
                        if (nextItem != null && hasMedia) {
                            Text(
                                text = "\"${nextItem.text}\"",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = OledBlack.copy(alpha = 0.90f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Apply to LRC Button
                Button(
                    onClick = {
                        val generated = buildLrcFromTapStamps(
                            cleanLines = cleanLines,
                            items = tapItems,
                            stamps = stampedTimes.toList(),
                            mode = mode
                        )
                        onApplySyncedLrc(generated)
                    },
                    enabled = stampedTimes.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SyntaxEmerald,
                        contentColor = OledBlack,
                        disabledContainerColor = SurfaceCard,
                        disabledContentColor = TextMuted
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tap_sync_apply_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isFinished) "Simpan Hasil Tap-Sync ke LRC" else "Pakai ${stampedTimes.size} Timestamp Sekarang",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

internal fun stripLrcTimestampsToPlainLines(raw: String): List<String> {
    val bracketRegex = Regex("""\[[^\]]*]""")
    val angleRegex = Regex("""<\d{1,2}:\d{2}(?:[.:]\d{1,3})?>""")
    return raw.lines()
        .map { line ->
            line.replace(bracketRegex, "")
                .replace(angleRegex, " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
        .filter { it.isNotBlank() }
}

private fun formatPreciseTime(sec: Double): String {
    val safe = sec.coerceAtLeast(0.0)
    val mins = (safe / 60.0).toInt()
    val rem = safe - mins * 60.0
    return String.format(Locale.US, "%02d:%05.2f", mins, rem)
}

private fun buildLrcFromTapStamps(
    cleanLines: List<String>,
    items: List<TapItem>,
    stamps: List<Double>,
    mode: TapSyncMode
): String {
    if (stamps.isEmpty()) return cleanLines.joinToString("\n")
    return if (mode == TapSyncMode.PER_LINE) {
        buildString {
            for (i in stamps.indices) {
                val item = items.getOrNull(i) ?: break
                append("[")
                append(formatPreciseTime(stamps[i]))
                append("]")
                appendLine(item.text)
            }
        }.trim()
    } else {
        // Group stamped words back into Enhanced LRC lines: `[mm:ss.xx]Word1 <mm:ss.xx>Word2 ...`
        val byLine = linkedMapOf<Int, MutableList<Pair<Double, String>>>()
        for (i in stamps.indices) {
            val item = items.getOrNull(i) ?: break
            byLine.getOrPut(item.lineIndex) { mutableListOf() }.add(stamps[i] to item.text)
        }
        buildString {
            byLine.values.forEach { words ->
                if (words.isEmpty()) return@forEach
                val first = words.first()
                append("[")
                append(formatPreciseTime(first.first))
                append("]")
                append(first.second)
                for (wIdx in 1 until words.size) {
                    val (wt, wText) = words[wIdx]
                    append(" <")
                    append(formatPreciseTime(wt))
                    append(">")
                    append(wText)
                }
                appendLine()
            }
        }.trim()
    }
}
