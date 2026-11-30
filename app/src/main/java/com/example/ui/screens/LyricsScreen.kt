package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LyricLine
import com.example.domain.LyricTimestampParser
import com.example.ui.StudioUiState
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceCardHigh
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SyntaxAmber
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxCrimson
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.SyntaxGold
import com.example.ui.theme.SyntaxViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LyricsScreen(
    state: StudioUiState,
    onTogglePlay: () -> Unit,
    onTapSync: () -> Unit,
    onResetTapSync: () -> Unit,
    onAddLyric: (String, Double, Double, Boolean, Boolean, Boolean, String, String) -> Unit,
    onUpdateLyric: (LyricLine) -> Unit,
    onDeleteLyric: (String) -> Unit,
    onBulkImport: (String, Boolean) -> Unit,
    onPickLrcFile: () -> Unit
) {
    var showBulkDialog by remember { mutableStateOf(false) }
    var editingLine by remember { mutableStateOf<LyricLine?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TIMELINE & LIRIK",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = SyntaxViolet,
                        letterSpacing = 1.4.sp
                    )
                    Text(
                        text = "Lyric Timestamp Editor",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                }
                Text(
                    text = "${state.lyrics.size} baris",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    color = SyntaxGold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceCard)
                        .border(1.dp, BorderHairline, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            // Live Audio Tap-to-Sync Bar
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier
                            .testTag("lyrics_play_audio_button")
                            .clip(CircleShape)
                            .background(SurfaceCardHigh)
                    ) {
                        Icon(
                            imageVector = if (state.isPlayingAudio) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "Putar/Jeda audio",
                            tint = SyntaxGold
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = LyricTimestampParser.formatTimestamp(state.audioPositionSec),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = SyntaxBlue
                        )
                        Text(
                            text = if (state.lyrics.isEmpty()) {
                                "Upload media & tambah lirik untuk Tap Sync"
                            } else {
                                "Target baris #${(state.tapSyncIndex + 1).coerceAtMost(state.lyrics.size)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    IconButton(
                        onClick = onResetTapSync,
                        modifier = Modifier.testTag("reset_tap_sync_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reset Tap Sync", tint = TextMuted)
                    }

                    Button(
                        onClick = onTapSync,
                        enabled = state.lyrics.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SyntaxCrimson,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("tap_sync_button")
                    ) {
                        Icon(Icons.Filled.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("TAP SYNC", fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                    }
                }
            }

            // Action Strip: Add, Paste LRC/SRT, Import File
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_lyric_line_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = SyntaxBlue, contentColor = OledBlack),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah", fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = { showBulkDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("paste_lrc_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = SyntaxGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paste LRC", color = SyntaxGold, fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = onPickLrcFile,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("import_lrc_file_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.FileOpen, contentDescription = "Import file LRC atau SRT", tint = SyntaxViolet, modifier = Modifier.size(18.dp))
                }
            }

            // Lyrics List or Empty State
            if (state.lyrics.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderHairline, RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = SyntaxViolet,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Belum ada lirik ber-timestamp",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Tempel format LRC ([00:12.40] lirik), SRT, rentang waktu (1.2 - 4.5 | lirik), atau tambah manual lalu sinkronkan dengan Tap Sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(state.lyrics, key = { _, item -> item.id }) { idx, line ->
                        val isPlayingHere = state.isPlayingAudio &&
                            state.audioPositionSec >= line.startSec &&
                            state.audioPositionSec <= line.endSec
                        val isTapTarget = idx == state.tapSyncIndex
                        LyricLineCard(
                            index = idx,
                            line = line,
                            isPlayingHere = isPlayingHere,
                            isTapTarget = isTapTarget,
                            onToggleHero = { onUpdateLyric(line.copy(isHero = !line.isHero)) },
                            onToggleAutocomplete = { onUpdateLyric(line.copy(useAutocomplete = !line.useAutocomplete)) },
                            onToggleSquiggle = { onUpdateLyric(line.copy(useSquiggle = !line.useSquiggle)) },
                            onEdit = { editingLine = line },
                            onDelete = { onDeleteLyric(line.id) }
                        )
                    }
                }
            }
        }
    }

    if (showBulkDialog) {
        BulkPasteLyricsDialog(
            onDismiss = { showBulkDialog = false },
            onConfirm = { raw, replace ->
                onBulkImport(raw, replace)
                showBulkDialog = false
            }
        )
    }

    if (showAddDialog) {
        val suggestedStart = (state.lyrics.lastOrNull()?.endSec?.plus(0.20) ?: 0.60)
        LyricEditorDialog(
            title = "Tambah Baris Lirik",
            initial = LyricLine(
                startSec = suggestedStart,
                endSec = suggestedStart + 2.8,
                text = ""
            ),
            onDismiss = { showAddDialog = false },
            onSave = { updated ->
                onAddLyric(
                    updated.text,
                    updated.startSec,
                    updated.endSec,
                    updated.isHero,
                    updated.useAutocomplete,
                    updated.useSquiggle,
                    updated.liveReplaceOld,
                    updated.badgeText
                )
                showAddDialog = false
            }
        )
    }

    editingLine?.let { current ->
        LyricEditorDialog(
            title = "Edit Baris Lirik",
            initial = current,
            onDismiss = { editingLine = null },
            onSave = { updated ->
                onUpdateLyric(updated)
                editingLine = null
            }
        )
    }
}

@Composable
private fun LyricLineCard(
    index: Int,
    line: LyricLine,
    isPlayingHere: Boolean,
    isTapTarget: Boolean,
    onToggleHero: () -> Unit,
    onToggleAutocomplete: () -> Unit,
    onToggleSquiggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val borderColor = when {
        isPlayingHere -> SyntaxEmerald
        line.isHero -> SyntaxCrimson.copy(alpha = 0.7f)
        isTapTarget -> SyntaxBlue.copy(alpha = 0.6f)
        else -> BorderHairline
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isPlayingHere) Color(0xFF10201A) else SurfaceElevated
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = String.format("#%02d", index + 1),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = SyntaxViolet
                    )
                    Text(
                        text = "${LyricTimestampParser.formatTimestamp(line.startSec)} → ${LyricTimestampParser.formatTimestamp(line.endSec)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = SyntaxBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(OledBlack)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit baris", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Hapus baris", tint = SyntaxCrimson, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Text(
                text = "\"${line.text}\"",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 14.sp,
                color = if (line.isHero) SyntaxGold else TextPrimary
            )

            if (line.liveReplaceOld.isNotBlank()) {
                Text(
                    text = "Live Replace: \"${line.liveReplaceOld}\" → \"${line.text}\"",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = SyntaxAmber
                )
            }

            // Quick effect toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniEffectPill(
                    label = "HERO · Zolly",
                    active = line.isHero,
                    activeColor = SyntaxCrimson,
                    onClick = onToggleHero
                )
                MiniEffectPill(
                    label = "IntelliSense",
                    active = line.useAutocomplete,
                    activeColor = SyntaxBlue,
                    onClick = onToggleAutocomplete
                )
                MiniEffectPill(
                    label = "Squiggle",
                    active = line.useSquiggle,
                    activeColor = SyntaxAmber,
                    onClick = onToggleSquiggle
                )
            }
        }
    }
}

@Composable
private fun MiniEffectPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeColor.copy(alpha = 0.22f) else SurfaceCard)
            .border(1.dp, if (active) activeColor else BorderHairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            color = if (active) activeColor else TextMuted
        )
    }
}

@Composable
private fun BulkPasteLyricsDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, Boolean) -> Unit
) {
    var rawText by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = { Text("Paste Lirik & Timestamp", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Mendukung format LRC ([00:12.40] teks), SRT, rentang (1.2 - 4.0 | teks), atau lirik biasa per baris.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    placeholder = {
                        Text(
                            "[00:01.20] Do you think I have forgotten\n[00:04.50] About you",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp
                        )
                    },
                    minLines = 6,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulk_lyrics_input")
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = replaceExisting, onCheckedChange = { replaceExisting = it })
                    Text("Ganti seluruh daftar lirik saat ini", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(rawText, replaceExisting) },
                enabled = rawText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = SyntaxBlue, contentColor = OledBlack),
                modifier = Modifier.testTag("confirm_bulk_import_button")
            ) {
                Text("Parse & Impor")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun LyricEditorDialog(
    title: String,
    initial: LyricLine,
    onDismiss: () -> Unit,
    onSave: (LyricLine) -> Unit
) {
    var text by remember { mutableStateOf(initial.text) }
    var startStr by remember { mutableStateOf(LyricTimestampParser.formatTimestamp(initial.startSec)) }
    var endStr by remember { mutableStateOf(LyricTimestampParser.formatTimestamp(initial.endSec)) }
    var isHero by remember { mutableStateOf(initial.isHero) }
    var useAc by remember { mutableStateOf(initial.useAutocomplete) }
    var useSq by remember { mutableStateOf(initial.useSquiggle) }
    var replaceOld by remember { mutableStateOf(initial.liveReplaceOld) }
    var badgeText by remember { mutableStateOf(initial.badgeText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Teks Lirik") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lyric_text_field")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startStr,
                        onValueChange = { startStr = it },
                        label = { Text("Mulai (mm:ss.xx)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endStr,
                        onValueChange = { endStr = it },
                        label = { Text("Selesai") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = replaceOld,
                    onValueChange = { replaceOld = it },
                    label = { Text("Live Replace kata lama (opsional)") },
                    placeholder = { Text("mis. forget you") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = badgeText,
                    onValueChange = { badgeText = it },
                    label = { Text("Badge diagnostik (opsional)") },
                    placeholder = { Text("mis. ERR_MEMORY_DRIFT") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniEffectPill("HERO", isHero, SyntaxCrimson) { isHero = !isHero }
                    MiniEffectPill("IntelliSense", useAc, SyntaxBlue) { useAc = !useAc }
                    MiniEffectPill("Squiggle", useSq, SyntaxAmber) { useSq = !useSq }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val t0 = LyricTimestampParser.parseTimeToken(startStr) ?: initial.startSec
                    val t1 = LyricTimestampParser.parseTimeToken(endStr) ?: (t0 + 2.5)
                    onSave(
                        initial.copy(
                            text = text.trim(),
                            startSec = t0,
                            endSec = t1.coerceAtLeast(t0 + 0.4),
                            isHero = isHero,
                            useAutocomplete = useAc,
                            useSquiggle = useSq,
                            liveReplaceOld = replaceOld.trim(),
                            badgeText = badgeText.trim()
                        )
                    )
                },
                enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = SyntaxBlue, contentColor = OledBlack),
                modifier = Modifier.testTag("save_lyric_dialog_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
