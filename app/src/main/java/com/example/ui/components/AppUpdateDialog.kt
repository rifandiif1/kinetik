package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppUpdateUiState
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SyntaxAmber
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun AppUpdateDialog(
    updateState: AppUpdateUiState,
    onCheckAgain: () -> Unit,
    onStartDownload: () -> Unit,
    onInstallApk: () -> Unit,
    onDismiss: () -> Unit
) {
    val info = updateState.updateInfo
    val hasDownloaded = !updateState.downloadedApkPath.isNullOrBlank()

    AlertDialog(
        onDismissRequest = { if (!updateState.isDownloading) onDismiss() },
        containerColor = SurfaceElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        icon = {
            Icon(
                imageVector = if (info?.hasUpdate == true) Icons.Filled.SystemUpdate else Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (info?.hasUpdate == true) SyntaxBlue else SyntaxEmerald,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = when {
                    info == null -> "Cek Update Aplikasi"
                    info.hasUpdate -> "Update Tersedia!"
                    else -> "Aplikasi Sudah Terbaru"
                },
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (info != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceCard)
                            .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Terpasang: v${info.currentVersionName} (code ${info.currentVersionCode} · ${info.currentCommitSha})",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                        Text(
                            text = "GitHub:    v${info.latestVersionName} (code ${info.latestVersionCode} · ${info.latestCommitSha.ifBlank { "latest" }})",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = if (info.hasUpdate) SyntaxEmerald else TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (info.apkSizeBytes > 0L) {
                            val sizeMb = String.format(Locale.US, "%.1f MB", info.apkSizeBytes / (1024.0 * 1024.0))
                            Text(
                                text = "Paket: ${info.apkName} ($sizeMb)",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }

                if (info?.hasUpdate == true && !updateState.isDownloading && !hasDownloaded) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.Speed,
                            contentDescription = null,
                            tint = SyntaxBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Menggunakan 8x Multi-Thread Downloader agar unduhan maksimal & cepat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SyntaxBlue
                        )
                    }
                }

                if (updateState.isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { (updateState.downloadPercent.coerceIn(0, 100)) / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = SyntaxBlue,
                            trackColor = SurfaceCard
                        )
                        Text(
                            text = "${updateState.downloadPercent}% · ${updateState.downloadProgressLabel}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = SyntaxBlue
                        )
                    }
                }

                if (hasDownloaded && !updateState.isDownloading) {
                    Text(
                        text = "APK berhasil diunduh dan terverifikasi (package cocok, bebas bentrok). Ketuk Install untuk memperbarui.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SyntaxEmerald
                    )
                }

                if (!updateState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = updateState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = SyntaxAmber
                    )
                }
            }
        },
        confirmButton = {
            when {
                updateState.isDownloading -> {
                    OutlinedButton(onClick = {}, enabled = false) {
                        Text("Mengunduh ${updateState.downloadPercent}%...")
                    }
                }
                hasDownloaded -> {
                    Button(
                        onClick = onInstallApk,
                        colors = ButtonDefaults.buttonColors(containerColor = SyntaxEmerald, contentColor = OledBlack)
                    ) {
                        Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Install APK Sekarang", fontWeight = FontWeight.Bold)
                    }
                }
                info?.hasUpdate == true -> {
                    Button(
                        onClick = onStartDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = SyntaxBlue, contentColor = OledBlack)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download & Update", fontWeight = FontWeight.Bold)
                    }
                }
                else -> {
                    OutlinedButton(
                        onClick = onCheckAgain,
                        enabled = !updateState.isChecking
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cek Ulang")
                    }
                }
            }
        },
        dismissButton = {
            if (!updateState.isDownloading) {
                TextButton(onClick = onDismiss) {
                    Text("Tutup", color = TextMuted)
                }
            }
        }
    )
}
