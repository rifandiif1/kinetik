package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ChoreographyCompiler
import com.example.domain.LyricTimestampParser
import com.example.domain.PreviewCodeLine
import com.example.ui.StudioUiState
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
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
import java.io.File
import java.util.Locale
import kotlin.math.abs

@Composable
fun StudioScreen(
    state: StudioUiState,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekAudio: (Double) -> Unit,
    onArtistNameChanged: (String) -> Unit,
    onSongTitleChanged: (String) -> Unit,
    onTrimRangeChanged: (Double, Double) -> Unit,
    onSetTrimStartHere: () -> Unit,
    onSetTrimEndHere: () -> Unit,
    onResetTrim: () -> Unit,
    onRawLrcChanged: (String) -> Unit,
    onClearRawLrc: () -> Unit,
    onPickLrcFile: () -> Unit,
    onNudgeSync: (Double) -> Unit,
    onResetSync: () -> Unit,
    onUpdateLyricCodeAndBadge: (lyricId: String, customCode: String, badgeText: String, badgeColor: String, useSquiggle: Boolean) -> Unit,
    onUpdateWatermarkText: (String) -> Unit,
    onOpenLivePreview: () -> Unit,
    onSelectFps: (Int) -> Unit,
    onSelectFast720p: (Boolean) -> Unit,
    onRenderOnAndroid: () -> Unit,
    onDispatchGitHub: () -> Unit,
    onPlaySavedVideo: (String) -> Unit,
    onOpenGitHubTab: () -> Unit
) {
    var showGuideDialog by remember { mutableStateOf(false) }
    var editingLyricLineId by remember { mutableStateOf<String?>(null) }
    var editingLineInitialCode by remember { mutableStateOf("") }
    var editingLineNumberLabel by remember { mutableStateOf("") }
    var showEditWatermarkDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val clipPosSec = (state.audioPositionSec - state.startSec).coerceIn(0.0, state.durationSec.coerceAtLeast(1.0))

    val activeLyric = remember(state.lyrics, clipPosSec) {
        state.lyrics.lastOrNull {
            !it.isPauseComment &&
                clipPosSec >= it.startSec &&
                clipPosSec <= it.endSec + 0.15
        }
    }
    val nextLyric = remember(state.lyrics, clipPosSec) {
        state.lyrics.firstOrNull { !it.isPauseComment && it.startSec > clipPosSec }
    }

    val isReadyToRender = state.media != null && state.lyrics.isNotEmpty()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ── Compact Top Header ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "KinetiCode",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SyntaxEmerald.copy(alpha = 0.16f))
                            .border(1.dp, SyntaxEmerald.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = SyntaxEmerald,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "SERBA OTOMATIS",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = SyntaxEmerald
                        )
                    }
                }

                IconButton(
                    onClick = { showGuideDialog = true },
                    modifier = Modifier
                        .testTag("open_guide_button")
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(1.dp, BorderHairline, CircleShape)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = "Panduan cara pakai",
                        tint = SyntaxGold
                    )
                }
            }

            // ── Recently Rendered / Saved Video Quick-Play Banner ──
            val lastUri = state.lastSavedVideoUri
            if (!lastUri.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SyntaxEmerald.copy(alpha = 0.14f))
                        .border(1.dp, SyntaxEmerald.copy(alpha = 0.50f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SyntaxEmerald, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Video tersimpan di Galeri (Movies/KinetiCode)",
                            style = MaterialTheme.typography.titleSmall,
                            color = SyntaxEmerald
                        )
                        Text(
                            text = state.lastSavedVideoName.orEmpty(),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { onPlaySavedVideo(lastUri) },
                        colors = ButtonDefaults.buttonColors(containerColor = SyntaxEmerald, contentColor = OledBlack),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("studio_play_saved_video_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Putar", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            // ═══════════════════════════════════════════════════════
            // STEP 1 — UPLOAD LAGU / VIDEO BACKSOUND
            // ═══════════════════════════════════════════════════════
            StepCard(
                stepNumber = "1",
                title = "Pilih Lagu atau Video Backsound",
                done = state.media != null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPickVideo,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SyntaxBlue,
                            contentColor = OledBlack
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 13.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_video_button")
                    ) {
                        Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pilih Video", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = onPickAudio,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 13.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_audio_button")
                    ) {
                        Icon(
                            Icons.Filled.AudioFile,
                            contentDescription = null,
                            tint = SyntaxEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Pilih Musik", color = SyntaxEmerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                val media = state.media
                if (media != null) {
                    val thumbBitmap = remember(media.videoThumbnailPath) {
                        media.videoThumbnailPath?.let { path ->
                            runCatching {
                                if (File(path).exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
                            }.getOrNull()
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceCard)
                            .border(1.dp, SyntaxEmerald.copy(alpha = 0.40f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (thumbBitmap != null) {
                            Image(
                                bitmap = thumbBitmap,
                                contentDescription = "Thumbnail video",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SyntaxEmerald.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (media.isVideo) Icons.Filled.VideoFile else Icons.Filled.AudioFile,
                                    contentDescription = null,
                                    tint = SyntaxEmerald
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = media.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Durasi ${LyricTimestampParser.formatTimestamp(media.durationSec)} · ${formatSize(media.sizeBytes)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = SyntaxEmerald
                            )
                        }

                        IconButton(
                            onClick = onTogglePlay,
                            modifier = Modifier
                                .testTag("play_pause_media_button")
                                .clip(CircleShape)
                                .background(SyntaxBlue.copy(alpha = 0.2f))
                        ) {
                            Icon(
                                imageVector = if (state.isPlayingAudio) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (state.isPlayingAudio) "Jeda" else "Putar",
                                tint = SyntaxBlue
                            )
                        }
                    }

                    // ── Potong Lagu / Video (Audio/Video Trim) ──
                    val totalDur = media.durationSec.coerceAtLeast(3.0)
                    if (totalDur > 3.5) {
                        val trimStartF = state.startSec.toFloat().coerceIn(0f, (totalDur - 3.0).toFloat().coerceAtLeast(0f))
                        val trimEndF = state.trimEndSec.toFloat().coerceIn((trimStartF + 3f).coerceAtMost(totalDur.toFloat()), totalDur.toFloat())
                        val isTrimmed = state.startSec > 0.1 || state.trimEndSec < totalDur - 0.1

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(OledBlack)
                                .border(
                                    1.dp,
                                    if (isTrimmed) SyntaxGold.copy(alpha = 0.45f) else BorderHairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.ContentCut,
                                        contentDescription = null,
                                        tint = SyntaxGold,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "POTONG AUDIO / VIDEO",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SyntaxGold,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                                Text(
                                    text = "${LyricTimestampParser.formatTimestamp(state.startSec)} – ${LyricTimestampParser.formatTimestamp(state.trimEndSec)} (${String.format(Locale.US, "%.1f", state.durationSec)}s)",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.5.sp,
                                    color = SyntaxEmerald
                                )
                            }

                            RangeSlider(
                                value = trimStartF..trimEndF,
                                onValueChange = { range ->
                                    onTrimRangeChanged(range.start.toDouble(), range.endInclusive.toDouble())
                                },
                                valueRange = 0f..totalDur.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = SyntaxGold,
                                    activeTrackColor = SyntaxGold,
                                    inactiveTrackColor = BorderHairline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("media_trim_range_slider")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onSetTrimStartHere,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("set_trim_start_button")
                                ) {
                                    Text("Set Awal", fontSize = 11.sp, color = SyntaxGold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onSetTrimEndHere,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("set_trim_end_button")
                                ) {
                                    Text("Set Akhir", fontSize = 11.sp, color = SyntaxGold, maxLines = 1)
                                }
                                TextButton(
                                    onClick = onResetTrim,
                                    enabled = isTrimmed,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("reset_trim_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Refresh,
                                        contentDescription = "Reset potongan",
                                        tint = if (isTrimmed) SyntaxBlue else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        "Penuh",
                                        fontSize = 11.sp,
                                        color = if (isTrimmed) SyntaxBlue else TextMuted
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Upload lagu (.mp3/.wav) atau video (.mp4) untuk backsound. Bisa langsung dipotong sesuai durasi yang diinginkan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                // ── Form Penyanyi & Judul Lagu -> `async function penyanyi(JudulLagu) {` ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.artistName,
                        onValueChange = onArtistNameChanged,
                        label = { Text("Penyanyi", fontSize = 12.sp) },
                        placeholder = {
                            Text("Avenged Sevenfold", fontSize = 12.sp, color = TextMuted)
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SyntaxBlue,
                            unfocusedBorderColor = BorderHairline,
                            focusedContainerColor = OledBlack,
                            unfocusedContainerColor = OledBlack,
                            cursorColor = SyntaxBlue,
                            focusedLabelColor = SyntaxBlue,
                            unfocusedLabelColor = TextSecondary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("artist_name_input")
                    )

                    OutlinedTextField(
                        value = state.songTitle,
                        onValueChange = onSongTitleChanged,
                        label = { Text("Judul Lagu", fontSize = 12.sp) },
                        placeholder = {
                            Text("Dear God", fontSize = 12.sp, color = TextMuted)
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SyntaxViolet,
                            unfocusedBorderColor = BorderHairline,
                            focusedContainerColor = OledBlack,
                            unfocusedContainerColor = OledBlack,
                            cursorColor = SyntaxViolet,
                            focusedLabelColor = SyntaxViolet,
                            unfocusedLabelColor = TextSecondary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("song_title_input")
                    )
                }

                val previewArtistIdent = ChoreographyCompiler.toCamelIdentifier(
                    raw = state.artistName.ifBlank { state.fnName },
                    fallback = "artist"
                )
                val previewTitleIdent = ChoreographyCompiler.toPascalIdentifier(
                    raw = state.songTitle.takeIf { !it.equals("UNTITLED", ignoreCase = true) }.orEmpty(),
                    fallback = "Love"
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = TextMuted)) { append("Header: ") }
                        withStyle(SpanStyle(color = Color(0xFFC678DD))) { append("async function ") }
                        withStyle(SpanStyle(color = Color(0xFF61AFEF), fontWeight = FontWeight.SemiBold)) { append(previewArtistIdent) }
                        withStyle(SpanStyle(color = Color(0xFFB8C0CC))) { append("(") }
                        withStyle(SpanStyle(color = Color(0xFFE06C75), fontWeight = FontWeight.SemiBold)) { append(previewTitleIdent) }
                        withStyle(SpanStyle(color = Color(0xFFB8C0CC))) { append(") {") }
                    },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // ═══════════════════════════════════════════════════════
            // STEP 2 — TEMPEL LIRIK LRC (AUTO-SYNC KE AWAL LAGU)
            // ═══════════════════════════════════════════════════════
            StepCard(
                stepNumber = "2",
                title = "Tempel Lirik LRC",
                done = state.lyrics.isNotEmpty()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            val clip = clipboard.getText()?.text
                            if (!clip.isNullOrBlank()) {
                                onRawLrcChanged(clip)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SyntaxViolet,
                            contentColor = OledBlack
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("paste_lrc_clipboard_button")
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tempel LRC", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = onPickLrcFile,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("import_lrc_file_button")
                    ) {
                        Icon(
                            Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = SyntaxGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("File .LRC", color = SyntaxGold, fontSize = 12.sp)
                    }

                    Spacer(Modifier.weight(1f))

                    if (state.rawLrcText.isNotBlank()) {
                        IconButton(
                            onClick = onClearRawLrc,
                            modifier = Modifier.testTag("clear_lrc_button")
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Hapus lirik",
                                tint = SyntaxCrimson
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = state.rawLrcText,
                    onValueChange = onRawLrcChanged,
                    placeholder = {
                        Text(
                            text = "[02:15.44]'Cause <02:15.70>with <02:15.96>all <02:16.57>these <02:16.93>things\n[02:18.58]It <02:18.83>don't <02:19.11>matter <02:19.79>when...",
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
                    minLines = 5,
                    maxLines = 9,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SyntaxBlue,
                        unfocusedBorderColor = BorderHairline,
                        focusedContainerColor = OledBlack,
                        unfocusedContainerColor = OledBlack,
                        cursorColor = SyntaxBlue
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lrc_paste_input")
                )

                // Auto-Sync Status Pill
                if (state.lyrics.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SyntaxEmerald.copy(alpha = 0.12f))
                            .border(1.dp, SyntaxEmerald.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = SyntaxEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = state.syncModeLabel.ifBlank { "${state.lyrics.size} baris siap dirender" },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = SyntaxEmerald,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = "Mendukung Enhanced LRC (<mm:ss.xx> per-kata) maupun LRC biasa. Waktu awal otomatis dipaskan ke 00:00 lagu Anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                // Live Audio + Lyric Sync Verification Card (only when both Media & LRC are loaded)
                if (state.media != null && state.lyrics.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(OledBlack)
                            .border(1.dp, SyntaxBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "CEK SINKRONISASI LAGU",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = SyntaxBlue,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "${LyricTimestampParser.formatTimestamp(clipPosSec)} / ${LyricTimestampParser.formatTimestamp(state.durationSec)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = onTogglePlay,
                                modifier = Modifier
                                    .testTag("live_sync_play_button")
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(SyntaxBlue)
                            ) {
                                Icon(
                                    imageVector = if (state.isPlayingAudio) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (state.isPlayingAudio) "Jeda" else "Putar",
                                    tint = OledBlack
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                if (activeLyric != null && activeLyric.words.isNotEmpty()) {
                                    val pos = clipPosSec
                                    val annotated = buildAnnotatedString {
                                        activeLyric.words.forEachIndexed { idx, w ->
                                            val isCurrent = pos >= w.startSec && pos <= w.endSec + 0.08
                                            val isPast = pos > w.endSec + 0.08
                                            val style = when {
                                                isCurrent -> SpanStyle(color = SyntaxGold, fontWeight = FontWeight.ExtraBold)
                                                isPast -> SpanStyle(color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                                else -> SpanStyle(color = TextMuted, fontWeight = FontWeight.Normal)
                                            }
                                            withStyle(style) {
                                                append(w.text)
                                                if (idx < activeLyric.words.lastIndex) append(" ")
                                            }
                                        }
                                    }
                                    Text(
                                        text = annotated,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = activeLyric?.text ?: (nextLyric?.let { "Berikutnya (${LyricTimestampParser.formatTimestamp(it.startSec)}): ${it.text}" } ?: "Putar untuk cek ketepatan lirik"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (activeLyric != null) FontWeight.Bold else FontWeight.Normal,
                                        color = if (activeLyric != null) SyntaxGold else TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Slider(
                            value = clipPosSec.toFloat().coerceIn(0f, state.durationSec.toFloat().coerceAtLeast(1f)),
                            onValueChange = { onSeekAudio(state.startSec + it.toDouble()) },
                            valueRange = 0f..state.durationSec.toFloat().coerceAtLeast(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = SyntaxBlue,
                                activeTrackColor = SyntaxBlue,
                                inactiveTrackColor = BorderHairline
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Optional subtle micro-nudge row so user can fine-tune if their audio cut has a tiny offset
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Geser tipis:",
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { onNudgeSync(-0.2) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("nudge_minus_button")
                                ) {
                                    Text("-0.2s", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = SyntaxBlue)
                                }
                                TextButton(
                                    onClick = onResetSync,
                                    enabled = abs(state.userNudgeSec) >= 0.05,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("nudge_reset_button")
                                ) {
                                    val label = if (abs(state.userNudgeSec) < 0.05) {
                                        "0.0s"
                                    } else {
                                        val s = if (state.userNudgeSec > 0) "+" else ""
                                        "${s}${String.format(Locale.US, "%.1f", state.userNudgeSec)}s"
                                    }
                                    Text(label, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = SyntaxGold)
                                }
                                TextButton(
                                    onClick = { onNudgeSync(0.2) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("nudge_plus_button")
                                ) {
                                    Text("+0.2s", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = SyntaxBlue)
                                }
                            }
                        }
                    }
                }

                // Live VS Code Chained-Syntax Preview Card (tappable lines to edit code & notif!)
                if (state.lyrics.isNotEmpty()) {
                    val previewLines = remember(
                        state.lyrics,
                        state.artistName,
                        state.songTitle,
                        state.fnName,
                        state.fileName,
                        state.durationSec,
                        state.watermarkText
                    ) {
                        state.previewCodeLines
                    }
                    CodePreviewCard(
                        fileName = state.fileName,
                        lines = previewLines,
                        onEditLine = { clicked ->
                            val lid = clicked.lyricId ?: return@CodePreviewCard
                            if (lid == ChoreographyCompiler.WATERMARK_LINE_ID) {
                                showEditWatermarkDialog = true
                            } else {
                                val combinedCode = previewLines
                                    .filter { it.lyricId == lid }
                                    .joinToString("\n") { it.rawCodeText }
                                editingLyricLineId = lid
                                editingLineInitialCode = combinedCode
                                editingLineNumberLabel = clicked.num
                            }
                        }
                    )
                }
            }

            // ═══════════════════════════════════════════════════════
            // STEP 3 — LIVE PREVIEW 3D & RENDER 120 FPS CEPAT
            // ═══════════════════════════════════════════════════════
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, BorderHairline, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.Speed,
                        contentDescription = null,
                        tint = SyntaxGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Turbo GPU Pipeline · 120 FPS Smooth · VS Code 3D OLED",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                // Compact FPS (120 / 60) & Speed/Resolution (1080p HD / 720p Super Cepat) pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val is120 = state.lookConfig.fps >= 120
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OledBlack)
                            .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (is120) SyntaxBlue.copy(alpha = 0.22f) else Color.Transparent)
                                .border(
                                    width = if (is120) 1.dp else 0.dp,
                                    color = if (is120) SyntaxBlue else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectFps(120) }
                                .testTag("fps_120_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "120 FPS",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = if (is120) FontWeight.Bold else FontWeight.Normal,
                                color = if (is120) SyntaxBlue else TextMuted
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (!is120) SyntaxBlue.copy(alpha = 0.22f) else Color.Transparent)
                                .border(
                                    width = if (!is120) 1.dp else 0.dp,
                                    color = if (!is120) SyntaxBlue else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectFps(60) }
                                .testTag("fps_60_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "60 FPS",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = if (!is120) FontWeight.Bold else FontWeight.Normal,
                                color = if (!is120) SyntaxBlue else TextMuted
                            )
                        }
                    }

                    val fast720 = state.lookConfig.preferFast720p
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OledBlack)
                            .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (!fast720) SyntaxGold.copy(alpha = 0.20f) else Color.Transparent)
                                .border(
                                    width = if (!fast720) 1.dp else 0.dp,
                                    color = if (!fast720) SyntaxGold else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectFast720p(false) }
                                .testTag("res_1080p_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "1080p HD",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                fontWeight = if (!fast720) FontWeight.Bold else FontWeight.Normal,
                                color = if (!fast720) SyntaxGold else TextMuted
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (fast720) SyntaxEmerald.copy(alpha = 0.20f) else Color.Transparent)
                                .border(
                                    width = if (fast720) 1.dp else 0.dp,
                                    color = if (fast720) SyntaxEmerald else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectFast720p(true) }
                                .testTag("res_720p_fast_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "720p Cepat",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                fontWeight = if (fast720) FontWeight.Bold else FontWeight.Normal,
                                color = if (fast720) SyntaxEmerald else TextMuted
                            )
                        }
                    }
                }

                // Live Real-Time 3D WebGL2 Preview Button
                Button(
                    onClick = onOpenLivePreview,
                    enabled = !state.isBusy && state.activeLocalRender == null && state.lyrics.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SyntaxBlue,
                        contentColor = OledBlack,
                        disabledContainerColor = SurfaceCard,
                        disabledContentColor = TextMuted
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_live_preview_button")
                ) {
                    Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (state.lyrics.isEmpty()) "Tempel Lirik Untuk Preview 3D" else "Preview Animasi 3D (Real-Time)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                // Option 1: Turbo Pipelined On-Device Android GPU Render
                val selectedFps = state.lookConfig.fps
                Button(
                    onClick = onRenderOnAndroid,
                    enabled = !state.isBusy && state.activeLocalRender == null && isReadyToRender,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SyntaxEmerald,
                        contentColor = OledBlack,
                        disabledContainerColor = SurfaceCard,
                        disabledContentColor = TextMuted
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("render_android_local_button")
                ) {
                    Icon(Icons.Filled.Memory, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            state.media == null -> "Pilih Lagu / Video Dulu"
                            state.lyrics.isEmpty() -> "Tempel Lirik LRC Dulu"
                            else -> "Render Turbo di HP (${selectedFps}fps)"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                // Option 2: Cloud Render on GitHub Actions
                OutlinedButton(
                    onClick = onDispatchGitHub,
                    enabled = !state.isBusy && state.activeLocalRender == null && (if (state.githubConfig.isComplete) isReadyToRender else true),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dispatch_github_button")
                ) {
                    Icon(
                        imageVector = if (state.githubConfig.isComplete) Icons.Filled.CloudUpload else Icons.Filled.SettingsEthernet,
                        contentDescription = null,
                        tint = if (state.githubConfig.isComplete) SyntaxBlue else SyntaxAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (state.githubConfig.isComplete) {
                            "Render Cloud GitHub Actions (${selectedFps}fps)"
                        } else {
                            "Setup GitHub Actions (Opsional · Cloud ${selectedFps}fps)"
                        },
                        color = if (state.githubConfig.isComplete) SyntaxBlue else SyntaxAmber,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGuideDialog = false },
            containerColor = SurfaceElevated,
            title = {
                Text("Cara Pakai (Serba Otomatis)", style = MaterialTheme.typography.titleLarge, color = SyntaxGold)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GuideStep("1. Pilih Lagu / Video Backsound", "Pilih potongan lagu (.mp3/.wav) atau video (.mp4) di tab Buat. Durasi dan judul terdeteksi otomatis.")
                    GuideStep("2. Tempel Lirik LRC & Edit Langsung", "Ketuk Tempel LRC (mendukung Enhanced LRC <mm:ss.xx> per-kata maupun LRC biasa). Jika ada codingan atau notif yang kurang pas, ketuk langsung barisnya di kotak Preview Kode untuk mengedit.")
                    GuideStep("3. Pilih Render di HP atau GitHub", "Ketuk Render Langsung di HP (Cepat) untuk render memakai GPU HP tanpa menunggu GitHub (~30 detik, langsung tersimpan ke Galeri), atau Render Cloud GitHub Actions untuk output 60fps TikTok HD di cloud.")
                }
            },
            confirmButton = {
                TextButton(onClick = { showGuideDialog = false }) {
                    Text("Mengerti", color = SyntaxBlue)
                }
            }
        )
    }

    val editingLyric = remember(editingLyricLineId, state.lyrics) {
        editingLyricLineId?.let { id -> state.lyrics.find { it.id == id } }
    }
    if (editingLyric != null) {
        EditCodeAndNotifDialog(
            lineNumberLabel = editingLineNumberLabel,
            lyricText = editingLyric.text,
            timestampLabel = LyricTimestampParser.formatTimestamp(editingLyric.startSec),
            initialDisplayedCode = editingLineInitialCode,
            initialCustomCode = editingLyric.customCode,
            initialBadgeText = editingLyric.badgeText,
            initialBadgeColor = editingLyric.badgeColor,
            initialUseSquiggle = editingLyric.useSquiggle,
            onDismiss = { editingLyricLineId = null },
            onSave = { customCode, badgeText, badgeColor, useSquiggle ->
                onUpdateLyricCodeAndBadge(
                    editingLyric.id,
                    customCode,
                    badgeText,
                    badgeColor,
                    useSquiggle
                )
                editingLyricLineId = null
            }
        )
    }

    if (showEditWatermarkDialog) {
        EditWatermarkDialog(
            initialText = state.watermarkText,
            onDismiss = { showEditWatermarkDialog = false },
            onSave = { newWm ->
                onUpdateWatermarkText(newWm)
                showEditWatermarkDialog = false
            }
        )
    }
}

@Composable
private fun StepCard(
    stepNumber: String,
    title: String,
    done: Boolean,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (done) SyntaxEmerald.copy(alpha = 0.45f) else BorderHairline,
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (done) SyntaxEmerald else SyntaxBlue.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (done) "✓" else stepNumber,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (done) OledBlack else SyntaxBlue
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            content()
        }
    }
}

@Composable
private fun GuideStep(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceCard)
            .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = SyntaxBlue)
        Text(text = body, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}

@Composable
private fun CodePreviewCard(
    fileName: String,
    lines: List<PreviewCodeLine>,
    onEditLine: (PreviewCodeLine) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(OledBlack)
            .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(SyntaxCrimson)
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(SyntaxGold)
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(SyntaxEmerald)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = fileName,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
            Text(
                text = "PREVIEW KODE",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = SyntaxViolet,
                letterSpacing = 0.8.sp
            )
        }

        // Subtle interactive edit hint banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SyntaxBlue.copy(alpha = 0.08f))
                .border(1.dp, SyntaxBlue.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = null,
                tint = SyntaxBlue,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "Ketuk baris kode di bawah untuk edit codingan atau notif langsung",
                fontSize = 10.5.sp,
                color = SyntaxBlue
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            lines.forEach { line ->
                val isEditable = line.lyricId != null
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .then(
                            if (line.isCustomized) {
                                Modifier.background(SyntaxBlue.copy(alpha = 0.10f))
                            } else {
                                Modifier
                            }
                        )
                        .then(
                            if (isEditable) {
                                Modifier
                                    .clickable { onEditLine(line) }
                                    .testTag("preview_code_line_${line.num}")
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = line.num,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = if (line.isCustomized) SyntaxBlue else TextMuted.copy(alpha = 0.65f),
                        modifier = Modifier.width(18.dp)
                    )

                    val sq0 = line.squiggleStartCol
                    val sq1 = line.squiggleEndCol
                    val codeText = buildAnnotatedString {
                        if (line.indent > 0) append(" ".repeat(line.indent))
                        var colCursor = 0
                        line.tokens.forEach { tk ->
                            val isUnderSquiggle = sq0 != null && sq1 != null && colCursor >= sq0 && colCursor < sq1
                            withStyle(
                                SpanStyle(
                                    color = previewColorFor(tk.colorKey),
                                    fontStyle = if (tk.colorKey == "comment") FontStyle.Italic else FontStyle.Normal,
                                    textDecoration = if (isUnderSquiggle) TextDecoration.Underline else TextDecoration.None
                                )
                            ) {
                                append(tk.text)
                            }
                            colCursor += tk.text.length
                        }
                    }

                    Text(
                        text = codeText,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        softWrap = false
                    )

                    if (!line.badgeText.isNullOrBlank()) {
                        val badgeAccent = if (line.badgeColor.equals("#e5c07b", ignoreCase = true)) {
                            SyntaxGold
                        } else {
                            SyntaxCrimson
                        }
                        Text(
                            text = line.badgeText,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.5.sp,
                            color = badgeAccent,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(badgeAccent.copy(alpha = 0.14f))
                                .border(1.dp, badgeAccent.copy(alpha = 0.48f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }

                    if (isEditable) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit baris ${line.num}",
                            tint = if (line.isCustomized) SyntaxBlue else TextMuted.copy(alpha = 0.45f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditCodeAndNotifDialog(
    lineNumberLabel: String,
    lyricText: String,
    timestampLabel: String,
    initialDisplayedCode: String,
    initialCustomCode: String,
    initialBadgeText: String,
    initialBadgeColor: String,
    initialUseSquiggle: Boolean,
    onDismiss: () -> Unit,
    onSave: (customCode: String, badgeText: String, badgeColor: String, useSquiggle: Boolean) -> Unit
) {
    var codeText by remember(initialDisplayedCode, initialCustomCode) {
        mutableStateOf(initialCustomCode.ifBlank { initialDisplayedCode })
    }
    var isResetToAuto by remember { mutableStateOf(false) }
    var badgeText by remember(initialBadgeText) { mutableStateOf(initialBadgeText) }
    var badgeColor by remember(initialBadgeColor) {
        mutableStateOf(
            if (initialBadgeColor.equals("#e5c07b", ignoreCase = true)) "#e5c07b" else "#ff5370"
        )
    }
    var useSquiggle by remember(initialUseSquiggle) { mutableStateOf(initialUseSquiggle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = null,
                    tint = SyntaxBlue,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Edit Baris $lineNumberLabel",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Original lyric context
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OledBlack)
                        .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "LIRIK ASLI · $timestampLabel",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                        color = SyntaxGold,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = lyricText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Editable Code Line
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Codingan Baris",
                            style = MaterialTheme.typography.labelMedium,
                            color = SyntaxBlue
                        )
                        TextButton(
                            onClick = {
                                isResetToAuto = true
                                codeText = ""
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("reset_auto_code_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Reset otomatis",
                                tint = SyntaxGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Otomatis", fontSize = 11.sp, color = SyntaxGold)
                        }
                    }

                    OutlinedTextField(
                        value = codeText,
                        onValueChange = {
                            codeText = it
                            isResetToAuto = false
                        },
                        placeholder = {
                            Text(
                                text = if (isResetToAuto) "(Akan pakai codingan otomatis)" else "contoh: return itWill.neverBe(\"the cure\");",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                                color = TextMuted
                            )
                        },
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = TextPrimary
                        ),
                        minLines = 2,
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SyntaxBlue,
                            unfocusedBorderColor = BorderHairline,
                            focusedContainerColor = OledBlack,
                            unfocusedContainerColor = OledBlack,
                            cursorColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_line_code_input")
                    )
                }

                // Editable Diagnostic Badge / Notif
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Notif / Diagnostic Badge",
                        style = MaterialTheme.typography.labelMedium,
                        color = SyntaxCrimson
                    )
                    OutlinedTextField(
                        value = badgeText,
                        onValueChange = { next ->
                            val wasBlank = badgeText.isBlank()
                            badgeText = next
                            if (wasBlank && next.isNotBlank()) {
                                useSquiggle = true
                            } else if (next.isBlank()) {
                                useSquiggle = false
                            }
                        },
                        placeholder = {
                            Text(
                                text = "mis. ! Error: too long (kosongkan untuk hapus)",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                        },
                        trailingIcon = {
                            if (badgeText.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        badgeText = ""
                                        useSquiggle = false
                                    },
                                    modifier = Modifier.testTag("clear_badge_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Hapus notif",
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = TextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SyntaxCrimson,
                            unfocusedBorderColor = BorderHairline,
                            focusedContainerColor = OledBlack,
                            unfocusedContainerColor = OledBlack,
                            cursorColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_line_badge_input")
                    )

                    // Badge Color Selector (Red Error vs Yellow Warning)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isRed = !badgeColor.equals("#e5c07b", ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isRed) SyntaxCrimson.copy(alpha = 0.20f) else OledBlack)
                                .border(
                                    width = if (isRed) 1.5.dp else 1.dp,
                                    color = if (isRed) SyntaxCrimson else BorderHairline,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { badgeColor = "#ff5370" }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("badge_color_red_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(SyntaxCrimson)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Merah (Error)",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = if (isRed) FontWeight.Bold else FontWeight.Normal,
                                color = if (isRed) SyntaxCrimson else TextSecondary
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (!isRed) SyntaxGold.copy(alpha = 0.20f) else OledBlack)
                                .border(
                                    width = if (!isRed) 1.5.dp else 1.dp,
                                    color = if (!isRed) SyntaxGold else BorderHairline,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { badgeColor = "#e5c07b" }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("badge_color_gold_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(SyntaxGold)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Kuning (Warn)",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = if (!isRed) FontWeight.Bold else FontWeight.Normal,
                                color = if (!isRed) SyntaxGold else TextSecondary
                            )
                        }
                    }

                    // Squiggle Underline Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(OledBlack)
                            .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Garis Bawah Merah (Squiggle)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Garis bergelombang di bawah kata kunci",
                                fontSize = 10.5.sp,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = useSquiggle,
                            onCheckedChange = { useSquiggle = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OledBlack,
                                checkedTrackColor = SyntaxCrimson,
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = SurfaceCard
                            ),
                            modifier = Modifier.testTag("toggle_squiggle_switch")
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_code_edit_button")
            ) {
                Text("Batal", color = TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedCode = codeText.trim()
                    val finalCustomCode = when {
                        isResetToAuto || trimmedCode.isBlank() -> ""
                        initialCustomCode.isBlank() && trimmedCode == initialDisplayedCode.trim() -> ""
                        else -> trimmedCode
                    }
                    onSave(finalCustomCode, badgeText.trim(), badgeColor, useSquiggle)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SyntaxEmerald,
                    contentColor = OledBlack
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("save_code_edit_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun EditWatermarkDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var wmText by remember(initialText) { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Text("Edit Watermark", style = MaterialTheme.typography.titleMedium, color = SyntaxGold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = wmText,
                    onValueChange = { wmText = it },
                    placeholder = {
                        Text(
                            text = "// ig:@rifandifp (kosongkan untuk hapus)",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.5.sp,
                            color = TextMuted
                        )
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.5.sp,
                        color = TextPrimary
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SyntaxGold,
                        unfocusedBorderColor = BorderHairline,
                        focusedContainerColor = OledBlack,
                        unfocusedContainerColor = OledBlack,
                        cursorColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_watermark_input")
                )
                TextButton(
                    onClick = { wmText = "// ig:@rifandifp" },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text("Pakai Default (// ig:@rifandifp)", fontSize = 11.sp, color = SyntaxBlue)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(wmText.trim()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SyntaxEmerald,
                    contentColor = OledBlack
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("save_watermark_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    )
}

private fun previewColorFor(colorKey: String): Color = when (colorKey) {
    "kw", "brViolet" -> Color(0xFFC678DD)
    "fn" -> Color(0xFF61AFEF)
    "obj" -> Color(0xFFE06C75)
    "strGold" -> Color(0xFFE5A96C)
    "strGreen" -> Color(0xFF98C379)
    "teal", "brCyan" -> Color(0xFF56B6C2)
    "orange", "brGold" -> Color(0xFFE5C07B)
    "danger" -> Color(0xFFFF5370)
    "comment" -> Color(0xFF5C6370)
    "punct" -> Color(0xFFB8C0CC)
    else -> Color(0xFFE6EDF3)
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "-"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else String.format(Locale.US, "%.0f KB", bytes / 1024.0)
}
