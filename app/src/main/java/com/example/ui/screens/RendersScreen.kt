package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.RenderProjectEntity
import com.example.data.local.RenderedVideoItem
import com.example.data.model.ArtifactItem
import com.example.data.model.ExtractedArtifactEntry
import com.example.data.model.WorkflowRunItem
import com.example.ui.StudioUiState
import java.io.File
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
import java.util.Locale

@Composable
fun RendersScreen(
    state: StudioUiState,
    savedProjects: List<RenderProjectEntity>,
    onRefreshGallery: () -> Unit,
    onRefreshRuns: () -> Unit,
    onQuickDownloadRun: (WorkflowRunItem) -> Unit,
    onInspectArtifacts: (WorkflowRunItem) -> Unit,
    onDismissArtifacts: () -> Unit,
    onExtractArtifactVideos: (ArtifactItem) -> Unit,
    onSaveExtractedFile: (ExtractedArtifactEntry) -> Unit,
    onDownloadArtifact: (ArtifactItem) -> Unit,
    onPlaySavedVideo: (String) -> Unit,
    onShareSavedVideo: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onLoadDraft: (RenderProjectEntity) -> Unit,
    onDeleteDraft: (Long) -> Unit,
    onOpenGitHubTab: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val galleryColumns = if (maxWidth >= 560.dp) 3 else 2
        val videoRows = remember(state.renderedVideos, galleryColumns) {
            state.renderedVideos.chunked(galleryColumns)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ── RENDER QUEUE & PROGRESS DASHBOARD ──
            item {
                val activeRuns = state.workflowRuns.count { it.status == "in_progress" || it.status == "queued" }
                val completedRuns = state.workflowRuns.count { it.status == "completed" && it.conclusion == "success" }
                val rt = remember { Runtime.getRuntime() }
                val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(1L)
                val maxMb = (rt.maxMemory() / (1024L * 1024L)).coerceAtLeast(1L)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = SyntaxEmerald, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Render Queue & Dashboard",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "RAM: ${usedMb}/${maxMb} MB",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            color = SyntaxBlue
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceCard)
                                .padding(10.dp)
                        ) {
                            Text("Antrean Aktif", fontSize = 10.sp, color = TextMuted)
                            Text(
                                text = if (activeRuns > 0) "$activeRuns berjalan" else "Siap (Idle)",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeRuns > 0) SyntaxAmber else SyntaxEmerald
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceCard)
                                .padding(10.dp)
                        ) {
                            Text("Target Render", fontSize = 10.sp, color = TextMuted)
                            Text(
                                text = "${state.lookConfig.fps} FPS · ${if (state.lookConfig.preferFast720p) "720p" else "1080p"}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SyntaxBlue
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceCard)
                                .padding(10.dp)
                        ) {
                            Text("Cloud Selesai", fontSize = 10.sp, color = TextMuted)
                            Text(
                                text = "$completedRuns video",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // ── 9:16 RENDERED VIDEO GALLERY GRID ──
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "GALERI 9:16 · MOVIES/KINETICODE",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = SyntaxBlue,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = "Hasil Render (${state.renderedVideos.size})",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                    }
                    IconButton(
                        onClick = {
                            onRefreshGallery()
                            if (state.githubConfig.isComplete) onRefreshRuns()
                        },
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .testTag("refresh_runs_button")
                            .clip(CircleShape)
                            .background(SurfaceCard)
                            .border(1.dp, BorderHairline, CircleShape)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh galeri dan status", tint = SyntaxBlue)
                    }
                }
            }

            if (state.isLoadingRenderedVideos && state.renderedVideos.isEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceElevated)
                            .border(1.dp, BorderHairline, RoundedCornerShape(14.dp))
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = SyntaxBlue, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        Text("Memuat galeri video 9:16...", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            } else if (state.renderedVideos.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.Movie, contentDescription = null, tint = SyntaxBlue, modifier = Modifier.size(30.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Belum ada video di Galeri KinetiCode", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    "Video yang selesai dirender di HP atau diunduh dari GitHub akan tampil otomatis di sini sebagai kartu 9:16.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            } else {
                items(videoRows, key = { row -> row.joinToString("_") { it.id } }) { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { video ->
                            RenderedVideo916Card(
                                item = video,
                                onPlay = { onPlaySavedVideo(video.contentUri) },
                                onShare = { onShareSavedVideo(video.contentUri, video.displayName) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(galleryColumns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // ── GITHUB ACTIONS CLOUD RENDER QUEUE HEADER ──
            item {
                Spacer(Modifier.height(4.dp))
                Column {
                    Text(
                        text = "GITHUB ACTIONS QUEUE",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = SyntaxEmerald,
                        letterSpacing = 1.4.sp
                    )
                    Text(
                        text = "Cloud Render & Artifact",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }
            }

            // Multi-Thread Turbo Transfer & Direct Download Info Banner
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceCard)
                        .border(1.dp, SyntaxBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = null, tint = SyntaxBlue, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Multi-Thread Aktif: Upload 4x paralel & Download 6x paralel langsung ke Galeri (Movies/KinetiCode).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Recently Downloaded Video Quick-Play Banner
            if (!state.lastSavedVideoUri.isNullOrBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, SyntaxEmerald.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.Movie, contentDescription = null, tint = SyntaxEmerald, modifier = Modifier.size(26.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hasil Render Tersimpan di HP",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SyntaxEmerald
                                )
                                Text(
                                    text = state.lastSavedVideoName ?: "Video MP4",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onPlaySavedVideo(state.lastSavedVideoUri) },
                                colors = ButtonDefaults.buttonColors(containerColor = SyntaxEmerald, contentColor = OledBlack),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("play_downloaded_video_button")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Putar", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (!state.githubConfig.isComplete) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("GitHub Belum Terhubung", style = MaterialTheme.typography.titleMedium, color = SyntaxGold)
                            Text(
                                "Hubungkan repository & PAT di tab GitHub untuk memantau progres render video dan mengunduh MP4 TikTok HD langsung dari sini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Button(
                                onClick = onOpenGitHubTab,
                                colors = ButtonDefaults.buttonColors(containerColor = SyntaxBlue, contentColor = OledBlack),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Setup GitHub Sekarang")
                            }
                        }
                    }
                }
            } else if (state.workflowRuns.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CloudDone, contentDescription = null, tint = SyntaxBlue, modifier = Modifier.size(38.dp))
                            Text("Belum ada render run terdeteksi", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                "Ketuk tombol refresh di kanan atas atau mulai render baru dari tab Studio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(state.workflowRuns, key = { it.id }) { run ->
                    WorkflowRunCard(
                        run = run,
                        isBusy = state.isBusy,
                        onQuickDownload = { onQuickDownloadRun(run) },
                        onInspectArtifacts = { onInspectArtifacts(run) },
                        onOpenBrowser = { onOpenUrl(run.htmlUrl) }
                    )
                }
            }

            // Local Room Drafts & Job History Section
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Draft & Riwayat Lokal (${savedProjects.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }

            if (savedProjects.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.VideoLibrary, contentDescription = null, tint = SyntaxViolet)
                            Text(
                                text = "Simpan draft di tab Studio agar mudah dibuka ulang atau revisi lirik tanpa mengetik dari awal.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(savedProjects, key = { it.id }) { project ->
                    LocalProjectCard(
                        project = project,
                        onLoad = { onLoadDraft(project) },
                        onDelete = { onDeleteDraft(project.id) }
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // Artifacts Inspector Dialog
    state.selectedRunForArtifacts?.let { run ->
        AlertDialog(
            onDismissRequest = onDismissArtifacts,
            containerColor = SurfaceElevated,
            title = {
                Text(
                    text = "Artifact Render #${run.runNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.selectedRunArtifacts.isEmpty()) {
                        Text(
                            text = if (state.isBusy) "Memuat artifact..." else "Belum ada artifact MP4 (tunggu hingga status 'completed / success').",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        state.selectedRunArtifacts.forEach { art ->
                            val mb = art.sizeInBytes / (1024.0 * 1024.0)
                            val extractedFiles = state.extractedEntriesByArtifactId[art.id].orEmpty()
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = art.name,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 12.sp,
                                        color = SyntaxGold
                                    )
                                    Text(
                                        text = "${String.format(Locale.US, "%.2f", mb)} MB · ${
                                            when {
                                                art.expired -> "Kedaluwarsa"
                                                art.isDirectAsset -> "GitHub Release (Bebas Kuota Artifact)"
                                                else -> "Hasil render di GitHub Actions"
                                            }
                                        }",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )

                                    if (extractedFiles.isEmpty()) {
                                        Button(
                                            onClick = { onExtractArtifactVideos(art) },
                                            enabled = !art.expired && !state.isBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = SyntaxEmerald, contentColor = OledBlack),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("extract_artifact_mp4_button")
                                        ) {
                                            Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (art.isDirectAsset) "Unduh File Langsung" else "Ekstrak & Pilih Video MP4")
                                        }
                                        if (!art.isDirectAsset) {
                                            OutlinedButton(
                                                onClick = { onDownloadArtifact(art) },
                                                enabled = !art.expired && !state.isBusy,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Filled.FolderZip, contentDescription = null, tint = SyntaxGold, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Download Semua (.ZIP)", color = SyntaxGold, fontSize = 12.sp)
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "Pilih file hasil render untuk disimpan:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SyntaxEmerald
                                        )
                                        extractedFiles.forEach { fileEntry ->
                                            val fileMb = fileEntry.sizeBytes / (1024.0 * 1024.0)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(OledBlack)
                                                    .border(1.dp, BorderHairline, RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (fileEntry.isVideo) Icons.Filled.Movie else Icons.Filled.Image,
                                                    contentDescription = null,
                                                    tint = if (fileEntry.isVideo) SyntaxBlue else SyntaxViolet,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = fileEntry.fileName,
                                                        fontFamily = JetBrainsMonoFamily,
                                                        fontSize = 11.sp,
                                                        color = TextPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = String.format(Locale.US, "%.2f MB", fileMb),
                                                        fontFamily = JetBrainsMonoFamily,
                                                        fontSize = 10.sp,
                                                        color = TextMuted
                                                    )
                                                }
                                                Button(
                                                    onClick = { onSaveExtractedFile(fileEntry) },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = if (fileEntry.isVideo) SyntaxEmerald else SyntaxBlue,
                                                        contentColor = OledBlack
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text(if (fileEntry.isVideo) "Simpan MP4" else "Simpan", fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissArtifacts) {
                    Text("Tutup", color = SyntaxBlue)
                }
            }
        )
    }
}

@Composable
private fun WorkflowRunCard(
    run: WorkflowRunItem,
    isBusy: Boolean,
    onQuickDownload: () -> Unit,
    onInspectArtifacts: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    val isSuccess = run.status == "completed" && run.conclusion == "success"
    val (statusLabel, statusColor) = when {
        isSuccess -> "SELESAI · SUKSES" to SyntaxEmerald
        run.status == "completed" && run.conclusion != null -> "GAGAL (${run.conclusion})" to SyntaxCrimson
        run.status == "in_progress" -> "SEDANG RENDER..." to SyntaxGold
        else -> "ANTRIAN (${run.status})" to SyntaxBlue
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Run #${run.runNumber}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = SyntaxViolet
                )
                Text(
                    text = statusLabel,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusColor.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Text(
                text = run.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = run.createdAt.replace("T", " ").replace("Z", " UTC"),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                color = TextMuted
            )

            if (isSuccess) {
                Button(
                    onClick = onQuickDownload,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("direct_download_run_${run.runNumber}"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SyntaxEmerald,
                        contentColor = OledBlack
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download MP4 Langsung (6x Turbo)", fontSize = 13.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onInspectArtifacts,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.FolderZip, contentDescription = null, tint = SyntaxGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Detail Artifact", color = SyntaxGold, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onOpenBrowser,
                    modifier = Modifier.height(44.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Buka log di GitHub", tint = SyntaxBlue, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun LocalProjectCard(
    project: RenderProjectEntity,
    onLoad: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeColor = when (project.status) {
        "DISPATCHED" -> SyntaxEmerald
        "EXPORTED_ZIP" -> SyntaxGold
        else -> SyntaxAmber
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderHairline, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = project.songTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = project.status,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        color = badgeColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "${project.fileName} · ${project.fps}fps · ${String.format(Locale.US, "%.1f", project.durationSec)}s",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onLoad) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = "Muat ke Studio", tint = SyntaxBlue)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Hapus draft", tint = SyntaxCrimson)
                }
            }
        }
    }
}

@Composable
private fun RenderedVideo916Card(
    item: RenderedVideoItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbBitmap = remember(item.thumbnailPath) {
        item.thumbnailPath?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
            }.getOrNull()
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceCard)
            .border(1.dp, SyntaxBlue.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clickable { onPlay() }
            .testTag("gallery_video_card_${item.id}")
    ) {
        if (thumbBitmap != null) {
            Image(
                bitmap = thumbBitmap,
                contentDescription = "Thumbnail ${item.displayName}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(OledBlack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Movie, contentDescription = null, tint = SyntaxBlue.copy(alpha = 0.45f), modifier = Modifier.size(38.dp))
            }
        }

        // Top & bottom scrim gradients for high contrast overlays
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(OledBlack.copy(alpha = 0.80f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, OledBlack.copy(alpha = 0.92f))))
        )

        // Top-left FPS + Resolution pills
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${item.fps}FPS",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (item.fps >= 120) SyntaxEmerald else SyntaxBlue,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(OledBlack.copy(alpha = 0.78f))
                    .border(
                        1.dp,
                        (if (item.fps >= 120) SyntaxEmerald else SyntaxBlue).copy(alpha = 0.55f),
                        RoundedCornerShape(5.dp)
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
            Text(
                text = item.resolutionLabel,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = SyntaxGold,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(OledBlack.copy(alpha = 0.78f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }

        // Top-right Duration pill
        Text(
            text = item.durationFormatted,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(OledBlack.copy(alpha = 0.78f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )

        // Center translucent Play indicator
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(44.dp)
                .clip(CircleShape)
                .background(OledBlack.copy(alpha = 0.52f))
                .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Putar video",
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }

        // Bottom info + quick Share & Play row
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = item.displayName.substringBeforeLast('.').replace('_', ' '),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.sizeFormatted,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.sp,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(SyntaxBlue.copy(alpha = 0.24f))
                            .border(1.dp, SyntaxBlue.copy(alpha = 0.6f), CircleShape)
                            .testTag("share_gallery_video_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Bagikan video",
                            tint = SyntaxBlue,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

