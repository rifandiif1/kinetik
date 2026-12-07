package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.LrclibTrack
import com.example.domain.LyricTimestampParser
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SyntaxAmber
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxCrimson
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Online Synced Lyrics Search Dialog powered by LRCLIB (https://lrclib.net).
 * Pre-fills with the current Artist + Song Title and imports synced `.lrc` with one tap.
 */
@Composable
fun LrclibSearchDialog(
    initialArtist: String,
    initialTitle: String,
    isSearching: Boolean,
    results: List<LrclibTrack>,
    errorMessage: String?,
    onSearch: (query: String, preferPlainOvh: Boolean) -> Unit,
    onSelectTrack: (LrclibTrack) -> Unit,
    onImportPlainText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultQuery = remember(initialArtist, initialTitle) {
        listOf(initialArtist.trim(), initialTitle.trim())
            .filter { it.isNotBlank() && !it.equals("UNTITLED", ignoreCase = true) }
            .joinToString(" ")
    }
    var query by remember { mutableStateOf(defaultQuery) }
    var selectedSource by remember { mutableStateOf(0) } // 0 = LRCLIB+Auto, 1 = Lirik Polos (Ovh), 2 = Genius
    var hasTriggeredAutoSearch by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(defaultQuery) {
        if (!hasTriggeredAutoSearch && defaultQuery.isNotBlank() && results.isEmpty()) {
            hasTriggeredAutoSearch = true
            onSearch(defaultQuery, selectedSource == 1)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(22.dp))
                .background(SurfaceElevated)
                .border(1.dp, SyntaxBlue.copy(alpha = 0.50f), RoundedCornerShape(22.dp))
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
                    Icon(Icons.Filled.Lyrics, contentDescription = null, tint = SyntaxBlue, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "ONLINE LYRICS · LRCLIB / POLOS / GENIUS",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = SyntaxBlue,
                            letterSpacing = 1.1.sp
                        )
                        Text(
                            text = "Cari Lirik Lagu",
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
                        .testTag("close_lrclib_dialog_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Tutup pencarian lirik", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }

            // Source Selector Chips (LRCLIB | Lirik Polos | Genius)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("LRCLIB", "Lirik Polos", "Genius").forEachIndexed { idx, label ->
                    val active = selectedSource == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) SyntaxBlue.copy(alpha = 0.18f) else SurfaceCard)
                            .border(1.dp, if (active) SyntaxBlue else BorderHairline, RoundedCornerShape(10.dp))
                            .clickable {
                                selectedSource = idx
                                if (idx != 2 && query.isNotBlank() && !isSearching) {
                                    onSearch(query, idx == 1)
                                }
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) SyntaxBlue else TextSecondary
                        )
                    }
                }
            }

            // Search Input + Go button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text("Penyanyi + Judul (mis. The 1975 About You)", fontSize = 12.sp, color = TextMuted)
                    },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (query.isNotBlank() && !isSearching) {
                            if (selectedSource == 2) {
                                val url = "https://genius.com/search?q=${Uri.encode(query.trim())}"
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            } else {
                                onSearch(query, selectedSource == 1)
                            }
                        }
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SyntaxBlue,
                        unfocusedBorderColor = BorderHairline,
                        focusedContainerColor = OledBlack,
                        unfocusedContainerColor = OledBlack,
                        cursorColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lrclib_search_input")
                )

                Button(
                    onClick = {
                        if (selectedSource == 2) {
                            val url = "https://genius.com/search?q=${Uri.encode(query.trim())}"
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        } else {
                            onSearch(query, selectedSource == 1)
                        }
                    },
                    enabled = query.isNotBlank() && !isSearching,
                    colors = ButtonDefaults.buttonColors(containerColor = SyntaxBlue, contentColor = OledBlack),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.testTag("lrclib_search_submit_button")
                ) {
                    Icon(
                        imageVector = if (selectedSource == 2) Icons.Filled.OpenInNew else Icons.Filled.Search,
                        contentDescription = "Cari",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (selectedSource == 2) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(OledBlack)
                        .border(1.dp, BorderHairline, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Cari di Genius & Tempel Lirik Polos",
                        style = MaterialTheme.typography.titleSmall,
                        color = SyntaxAmber
                    )
                    Text(
                        text = "1. Ketuk tombol Buka Genius di bawah untuk mencari lagu di browser.\n2. Salin (Copy) teks liriknya dari halaman Genius.\n3. Kembali ke sini lalu ketuk Tempel dari Clipboard — siap langsung di-AI Sinkron!",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val url = "https://genius.com/search?q=${Uri.encode(query.trim())}"
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            enabled = query.isNotBlank(),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = SyntaxAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buka Genius", color = SyntaxAmber, fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotBlank()) {
                                    // Strip Genius section headers like [Verse 1], [Chorus]
                                    val cleaned = pasted.lines()
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() && !(it.startsWith("[") && it.endsWith("]")) }
                                        .joinToString("\n")
                                    onImportPlainText(cleaned.ifBlank { pasted })
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SyntaxEmerald, contentColor = OledBlack),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tempel Lirik", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            } else {

            // Results Body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 360.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(OledBlack)
                    .border(1.dp, BorderHairline, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isSearching -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = SyntaxBlue, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                            Text(
                                text = "Mencari lirik di LRCLIB...",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    !errorMessage.isNullOrBlank() -> {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = SyntaxCrimson,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    results.isEmpty() -> {
                        Text(
                            text = "Ketik nama penyanyi & judul lagu lalu tekan tombol Cari untuk mengambil lirik .LRC bertimestamp otomatis.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(results, key = { "${it.id}_${it.trackName}" }) { track ->
                                LrclibResultRow(
                                    track = track,
                                    onSelect = { onSelectTrack(track) }
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun LrclibResultRow(
    track: LrclibTrack,
    onSelect: () -> Unit
) {
    val badgeColor = if (track.hasSyncedLyrics) SyntaxEmerald else SyntaxAmber
    val badgeLabel = if (track.hasSyncedLyrics) "SYNCED .LRC" else "TEKS POLOS"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceCard)
            .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = badgeLabel,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(badgeColor.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                if (track.durationSec > 1.0) {
                    Text(
                        text = LyricTimestampParser.formatTimestamp(track.durationSec),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                }
            }
            Text(
                text = track.trackName,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOf(track.artistName, track.albumName).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Button(
            onClick = onSelect,
            colors = ButtonDefaults.buttonColors(containerColor = badgeColor, contentColor = OledBlack),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.testTag("lrclib_import_track_${track.id}")
        ) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("Pakai", fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
    }
}
