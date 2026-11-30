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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CameraPreset
import com.example.data.model.LanguageSkin
import com.example.domain.LyricTimestampParser
import com.example.ui.StudioUiState
import com.example.ui.components.VsCodePreviewCard
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceCardHigh
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxCrimson
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.SyntaxGold
import com.example.ui.theme.SyntaxViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun StudioScreen(
    state: StudioUiState,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekAudio: (Double) -> Unit,
    onSongTitleChange: (String) -> Unit,
    onArtistChange: (String) -> Unit,
    onFileNameChange: (String) -> Unit,
    onFnNameChange: (String) -> Unit,
    onSelectSkin: (LanguageSkin) -> Unit,
    onUpdateClipTiming: (Double, Double) -> Unit,
    onSelectCameraPreset: (CameraPreset) -> Unit,
    onUpdateDarkFx: (Float) -> Unit,
    onUpdateMonitorFx: (Float) -> Unit,
    onUpdateBlur: (Float) -> Unit,
    onUpdateFps: (Int) -> Unit,
    onUpdateTiktokHd: (Boolean) -> Unit,
    onUpdateHighlightWord: (String) -> Unit,
    onCompileCodeForDialog: () -> String,
    onSaveDraft: () -> Unit,
    onExportZip: () -> Unit,
    onDispatchGitHub: () -> Unit,
    onOpenLyricsTab: () -> Unit,
    onOpenGitHubTab: () -> Unit
) {
    var showCompiledCode by remember { mutableStateOf(false) }
    var compiledSnapshot by remember { mutableStateOf("") }
    var showGuideDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Studio Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "KINETICODE STUDIO",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = SyntaxBlue,
                        letterSpacing = 1.4.sp
                    )
                    Text(
                        text = "VS Code 3D Lyric Renderer",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { showGuideDialog = true },
                        modifier = Modifier
                            .testTag("open_guide_button")
                            .clip(CircleShape)
                            .background(SurfaceCard)
                            .border(1.dp, BorderHairline, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "Panduan cara penggunaan",
                            tint = SyntaxBlue
                        )
                    }
                    IconButton(
                        onClick = onSaveDraft,
                        modifier = Modifier
                            .testTag("save_draft_button")
                            .clip(CircleShape)
                            .background(SurfaceCard)
                            .border(1.dp, BorderHairline, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = "Simpan draft lokal",
                            tint = SyntaxGold
                        )
                    }
                }
            }

            // 1. Media Upload & Audio Preview Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(listOf(SyntaxBlue.copy(alpha = 0.45f), SyntaxViolet.copy(alpha = 0.35f))),
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val thumbBitmap = remember(state.media?.videoThumbnailPath) {
                                state.media?.videoThumbnailPath?.let { path ->
                                    runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
                                }
                            }
                            if (thumbBitmap != null) {
                                Image(
                                    bitmap = thumbBitmap,
                                    contentDescription = "Preview video terpilih",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, SyntaxEmerald.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SurfaceCardHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (state.media?.isVideo == true) Icons.Filled.VideoFile else Icons.Filled.AudioFile,
                                        contentDescription = "Media sumber",
                                        tint = if (state.media != null) SyntaxEmerald else SyntaxBlue
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "1. Pilih Video atau Musik",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = state.media?.displayName ?: "Pilih video galeri (.MP4) atau audio (.MP3/.WAV) — hasil render video ada di GitHub Actions",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (state.media != null) SyntaxEmerald else TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (state.media != null) {
                        val sizeMb = state.media.sizeBytes / (1024.0 * 1024.0)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(OledBlack)
                                .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onTogglePlay,
                                modifier = Modifier.testTag("preview_audio_play_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isPlayingAudio) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (state.isPlayingAudio) "Jeda audio" else "Putar audio",
                                    tint = SyntaxGold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Slider(
                                    value = state.audioPositionSec.toFloat().coerceIn(0f, state.media.durationSec.toFloat().coerceAtLeast(1f)),
                                    onValueChange = { onSeekAudio(it.toDouble()) },
                                    valueRange = 0f..state.media.durationSec.toFloat().coerceAtLeast(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = SyntaxBlue,
                                        activeTrackColor = SyntaxBlue,
                                        inactiveTrackColor = SurfaceCardHigh
                                    ),
                                    modifier = Modifier.height(26.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = LyricTimestampParser.formatTimestamp(state.audioPositionSec),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = SyntaxBlue
                                    )
                                    Text(
                                        text = "${LyricTimestampParser.formatTimestamp(state.media.durationSec)} · ${String.format(Locale.US, "%.1f", sizeMb)} MB",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickVideo,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_video_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SyntaxBlue,
                                contentColor = OledBlack
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pilih Video", fontSize = 13.sp)
                        }

                        Button(
                            onClick = onPickAudio,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("upload_media_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SyntaxViolet,
                                contentColor = OledBlack
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pilih Musik", fontSize = 13.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenLyricsTab,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("goto_lyrics_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Lanjut ke Lirik & Timestamp (${state.lyrics.size} baris)",
                            color = if (state.lyrics.isEmpty()) SyntaxGold else SyntaxEmerald,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            // 2. Track & IDE Skin Identity
            SectionCard(title = "2. Identitas Lagu & Skin IDE") {
                OutlinedTextField(
                    value = state.songTitle,
                    onValueChange = onSongTitleChange,
                    label = { Text("Judul Lagu (Brand Native di VS Code)") },
                    placeholder = { Text("mis. About You / Lonely December") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("song_title_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.fileName,
                        onValueChange = onFileNameChange,
                        label = { Text("Nama File Tab") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.fnName,
                        onValueChange = onFnNameChange,
                        label = { Text("Nama Fungsi") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.artistName,
                        onValueChange = onArtistChange,
                        label = { Text("Artis (opsional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = String.format(Locale.US, "%.1f", state.durationSec),
                        onValueChange = { raw ->
                            raw.toDoubleOrNull()?.let { onUpdateClipTiming(state.startSec, it) }
                        },
                        label = { Text("Durasi (detik)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                Text(
                    text = "Bahasa Pemrograman (Full-Color One Dark Pro)",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LanguageSkin.entries.forEach { skin ->
                        val selected = state.languageSkin == skin
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSkin(skin) },
                            label = {
                                Text(
                                    text = "${skin.fileIcon} ${skin.displayName}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SyntaxBlue.copy(alpha = 0.22f),
                                selectedLabelColor = SyntaxBlue
                            ),
                            modifier = Modifier.testTag("skin_chip_${skin.extension}")
                        )
                    }
                }
            }

            // 3. Look & 3D Camera Choreography Knobs (Production Lessons #5, #6, #7)
            SectionCard(title = "3. Kamera 3D & Grade Cinema OLED") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CameraPreset.entries.forEach { preset ->
                        val selected = state.lookConfig.cameraPreset == preset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) SyntaxViolet.copy(alpha = 0.16f) else SurfaceCard)
                                .border(
                                    1.dp,
                                    if (selected) SyntaxViolet else BorderHairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectCameraPreset(preset) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("camera_preset_${preset.name.lowercase()}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Text(
                                text = "bold ${preset.camBold}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = if (selected) SyntaxViolet else TextMuted
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                KnobRow(
                    label = "Dark Cinema Grade (Teks tetap Full Color)",
                    checked = state.lookConfig.darkFx > 0.5f,
                    onCheckedChange = { onUpdateDarkFx(if (it) 1.0f else 0.0f) }
                )
                KnobRow(
                    label = "Filmed Monitor FX (Scanline + Refresh Band)",
                    checked = state.lookConfig.monitorFx > 0.5f,
                    onCheckedChange = { onUpdateMonitorFx(if (it) 1.0f else 0.0f) }
                )
                KnobRow(
                    label = "TikTok HD 60fps Anti-Burik (Rec.709, AQ-3)",
                    checked = state.lookConfig.makeTiktokHd,
                    onCheckedChange = onUpdateTiktokHd
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Optical Blur / Pro-Mist", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        Text(
                            text = String.format(Locale.US, "%.2f", state.lookConfig.blurAmount),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = SyntaxBlue
                        )
                    }
                    Slider(
                        value = state.lookConfig.blurAmount,
                        onValueChange = onUpdateBlur,
                        valueRange = 1.0f..1.65f,
                        colors = SliderDefaults.colors(
                            thumbColor = SyntaxBlue,
                            activeTrackColor = SyntaxBlue
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Master FPS:", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    FilterChip(
                        selected = state.lookConfig.fps == 60,
                        onClick = { onUpdateFps(60) },
                        label = { Text("60 FPS (Cepat di CI)", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = state.lookConfig.fps == 120,
                        onClick = { onUpdateFps(120) },
                        label = { Text("120 FPS (Master)", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp) }
                    )
                }

                OutlinedTextField(
                    value = state.lookConfig.highlightWord,
                    onValueChange = onUpdateHighlightWord,
                    label = { Text("Highlight Word Climax (opsional)") },
                    placeholder = { Text("mis. remember / kamu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 4. Live VS Code Preview Card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Preview Kode OLED (${state.previewCodeLines.size} baris)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    TextButton(
                        onClick = {
                            compiledSnapshot = onCompileCodeForDialog()
                            showCompiledCode = true
                        },
                        modifier = Modifier.testTag("inspect_choreography_button")
                    ) {
                        Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp), tint = SyntaxGold)
                        Spacer(Modifier.width(4.dp))
                        Text("Lihat choreography.js", color = SyntaxGold, fontSize = 12.sp)
                    }
                }

                VsCodePreviewCard(
                    songTitle = state.songTitle,
                    fileName = state.fileName,
                    fnName = state.fnName,
                    skin = state.languageSkin,
                    lines = state.previewCodeLines
                )
            }

            // 5. Render Action Bar (GitHub Actions Dispatch + Local ZIP Export)
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderHairline, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Siap Render di GitHub Actions", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        val connected = state.githubConfig.isComplete
                        Text(
                            text = if (connected) "${state.githubConfig.owner}/${state.githubConfig.repo}" else "Belum terhubung",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = if (connected) SyntaxEmerald else SyntaxCrimson,
                            modifier = Modifier.clickable { onOpenGitHubTab() }
                        )
                    }

                    Button(
                        onClick = onDispatchGitHub,
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("dispatch_render_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SyntaxEmerald,
                            contentColor = OledBlack
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Upload & Render di GitHub Actions",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onExportZip,
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_zip_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.FolderZip, contentDescription = null, tint = SyntaxGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Export Kit Lengkap (.ZIP) ke Perangkat", color = SyntaxGold)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showCompiledCode) {
        AlertDialog(
            onDismissRequest = { showCompiledCode = false },
            containerColor = SurfaceElevated,
            title = {
                Text("choreography.js (Engine v10)", fontFamily = JetBrainsMonoFamily, fontSize = 15.sp, color = SyntaxGold)
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(OledBlack)
                        .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = compiledSnapshot,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = TextPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showCompiledCode = false }) {
                    Text("Tutup", color = SyntaxBlue)
                }
            }
        )
    }

    if (showGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGuideDialog = false },
            containerColor = SurfaceElevated,
            title = {
                Text("Panduan Pakai KinetiCode", style = MaterialTheme.typography.titleLarge, color = SyntaxGold)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GuideStep("1. Setup GitHub (Sekali Saja)", "Buka tab GitHub → masukkan Username, Nama Repo (harus sudah ada README/branch main), dan Personal Access Token (PAT scope repo + workflow) → ketuk Test Koneksi → ketuk Install Skill.")
                    GuideStep("2. Pilih Video atau Musik", "Di tab Studio, ketuk Pilih Video (.MP4 dari galeri) atau Pilih Musik (.MP3/.WAV). Audio akan diekstrak otomatis saat render di GitHub Actions.")
                    GuideStep("3. Isi Lirik & Timestamp", "Di tab Lyrics, tempel LRC/SRT, import file .lrc/.srt, atau tambah manual lalu putar lagu dan ketuk TAP SYNC di tiap baris.")
                    GuideStep("4. Upload 4x Paralel & Render", "Kembali ke tab Studio → pilih bahasa kode & gaya kamera → ketuk Upload & Render di GitHub Actions. File media besar otomatis dipecah per 2 MB dan diupload 4 koneksi paralel.")
                    GuideStep("5. Download MP4 Langsung (6x Turbo)", "Buka tab Renders → ketuk Refresh → setelah status SELESAI · SUKSES, ketuk Download MP4 Langsung (6x Turbo) untuk unduh paralel 6 koneksi dan simpan otomatis ke Galeri (Movies/KinetiCode), lalu ketuk Putar.")
                }
            },
            confirmButton = {
                TextButton(onClick = { showGuideDialog = false }) {
                    Text("Mengerti", color = SyntaxBlue)
                }
            }
        )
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
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderHairline, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            content()
        }
    }
}

@Composable
private fun KnobRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
