package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.ui.StudioUiState
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SyntaxAmber
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.SyntaxGold
import com.example.ui.theme.SyntaxViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GitHubScreen(
    state: StudioUiState,
    workflowYaml: String,
    onSaveConfig: (String, String, String, String) -> Unit,
    onTestConnection: () -> Unit,
    onInstallSkillKit: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    var owner by remember { mutableStateOf(state.githubConfig.owner) }
    var repo by remember { mutableStateOf(state.githubConfig.repo) }
    var branch by remember { mutableStateOf(state.githubConfig.branch) }
    var token by remember { mutableStateOf(state.githubConfig.token) }
    var showToken by remember { mutableStateOf(false) }
    var showManualRepoFields by remember { mutableStateOf(state.githubConfig.owner.isBlank() || state.githubConfig.repo.isBlank()) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(state.githubConfig) {
        if (owner.isBlank() && state.githubConfig.owner.isNotBlank()) owner = state.githubConfig.owner
        if (repo.isBlank() && state.githubConfig.repo.isNotBlank()) repo = state.githubConfig.repo
        if (state.githubConfig.branch.isNotBlank()) branch = state.githubConfig.branch
        if (token.isBlank() && state.githubConfig.token.isNotBlank()) token = state.githubConfig.token
        if (state.githubConfig.owner.isNotBlank() && state.githubConfig.repo.isNotBlank()) {
            showManualRepoFields = false
        }
    }

    val hasAutoRepo = owner.isNotBlank() && repo.isNotBlank()
    val isFullyReady = state.githubConfig.isComplete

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
            Column {
                Text(
                    text = "REPO PRIBADI OTOMATIS",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = SyntaxEmerald,
                    letterSpacing = 1.4.sp
                )
                Text(
                    text = "Koneksi GitHub",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }

            // ── Status Banner: Already Auto-Bound & Ready! ──
            if (isFullyReady) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SyntaxEmerald.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = SyntaxEmerald,
                                modifier = Modifier.size(30.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$owner/$repo",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                val wfStatus = when {
                                    state.repoConnection == null -> "Repo & Token aktif · Siap render"
                                    state.repoConnection.workflowInstalled -> "Terhubung · Workflow render aktif"
                                    else -> "Terhubung · Ketuk Update Workflow di bawah"
                                }
                                Text(
                                    text = "branch: ${branch.ifBlank { "main" }} · $wfStatus",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = SyntaxEmerald
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onTestConnection,
                                enabled = !state.isBusy,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("test_github_connection_button")
                            ) {
                                Icon(Icons.Filled.Link, contentDescription = null, tint = SyntaxBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cek Koneksi", color = SyntaxBlue, fontSize = 12.sp)
                            }

                            if (state.repoConnection?.workflowInstalled != true) {
                                Button(
                                    onClick = onInstallSkillKit,
                                    enabled = !state.isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = SyntaxViolet, contentColor = OledBlack),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("install_workflow_button")
                                ) {
                                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Install Skill", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onInstallSkillKit,
                                    enabled = !state.isBusy,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("install_workflow_button")
                                ) {
                                    Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = SyntaxViolet, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Update Skill", color = SyntaxViolet, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // ── Main Config Card (Super Minimal when Repo is Auto-Filled!) ──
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasAutoRepo) "Repo Sama Otomatis" else "Hubungkan Repo Pribadi",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        if (hasAutoRepo) {
                            TextButton(
                                onClick = { showManualRepoFields = !showManualRepoFields },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, tint = SyntaxBlue, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (showManualRepoFields) "Sembunyikan" else "Ubah Repo",
                                    color = SyntaxBlue,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    if (hasAutoRepo && !showManualRepoFields) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceCard)
                                .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SyntaxEmerald, modifier = Modifier.size(16.dp))
                            Text(
                                text = "$owner/$repo (${branch.ifBlank { "main" }})",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                color = TextPrimary
                            )
                        }
                    }

                    if (showManualRepoFields) {
                        OutlinedTextField(
                            value = owner,
                            onValueChange = {
                                owner = it
                                onSaveConfig(it, repo, branch, token)
                            },
                            label = { Text("GitHub Username") },
                            placeholder = { Text("username-anda") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("github_owner_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = repo,
                                onValueChange = {
                                    repo = it
                                    onSaveConfig(owner, it, branch, token)
                                },
                                label = { Text("Nama Repo") },
                                placeholder = { Text("nama-repo-anda") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("github_repo_input")
                            )
                            OutlinedTextField(
                                value = branch,
                                onValueChange = {
                                    branch = it
                                    onSaveConfig(owner, repo, it, token)
                                },
                                label = { Text("Branch") },
                                singleLine = true,
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                    }

                    // Token Input + 1-Tap Paste
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, tint = SyntaxGold, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (token.isBlank()) "Tempel Token GitHub (PAT)" else "Token GitHub (PAT)",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }
                        TextButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim()
                                if (!pasted.isNullOrBlank()) {
                                    token = pasted
                                    onSaveConfig(owner, repo, branch, pasted)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("paste_token_button")
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = SyntaxViolet, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tempel", color = SyntaxViolet, fontSize = 12.sp)
                        }
                    }

                    OutlinedTextField(
                        value = token,
                        onValueChange = {
                            token = it
                            onSaveConfig(owner, repo, branch, it)
                        },
                        placeholder = { Text("ghp_... atau github_pat_...") },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Tampilkan atau sembunyikan token"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_token_input")
                    )

                    if (!isFullyReady) {
                        Button(
                            onClick = onTestConnection,
                            enabled = !state.isBusy && owner.isNotBlank() && repo.isNotBlank() && token.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = SyntaxEmerald, contentColor = OledBlack),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("test_github_connection_button")
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Hubungkan Sekarang", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // ── In-App GitHub Updater Card (8x Multi-Thread) ──
            val updateState = state.appUpdate
            val updateInfo = updateState.updateInfo
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (updateInfo?.hasUpdate == true) SyntaxBlue.copy(alpha = 0.65f) else BorderHairline,
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = if (updateInfo?.hasUpdate == true) SyntaxBlue else SyntaxEmerald,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Updater Aplikasi Bawaan",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Versi terpasang: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE} · ${BuildConfig.APP_GIT_SHA})",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                        }
                    }

                    if (!updateState.statusText.isNullOrBlank()) {
                        Text(
                            text = updateState.statusText,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = if (updateInfo?.hasUpdate == true) SyntaxBlue else SyntaxEmerald
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCheckAppUpdate,
                            enabled = !updateState.isChecking && !updateState.isDownloading,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = SyntaxBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (updateState.isChecking) "Memeriksa..." else "Cek Update",
                                color = SyntaxBlue,
                                fontSize = 12.sp
                            )
                        }

                        if (updateInfo?.hasUpdate == true || !updateState.downloadedApkPath.isNullOrBlank()) {
                            Button(
                                onClick = onOpenUpdateDialog,
                                colors = ButtonDefaults.buttonColors(containerColor = SyntaxBlue, contentColor = OledBlack),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Update (8x)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // ── Zero-Setup Tip for Personal Builds ──
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SyntaxAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Cara 100% Tanpa Login di APK (Khusus Pribadi)",
                        style = MaterialTheme.typography.titleSmall,
                        color = SyntaxGold
                    )
                    Text(
                        text = "1. Repo & workflow render sudah otomatis satu paket di repository yang sama.\n2. Tambahkan 1 GitHub Secret bernama KINETICODE_PAT (isi PAT scope repo + workflow) di Settings → Secrets and variables → Actions repo Anda.\n3. Jalankan Build Android APK → APK yang terpasang otomatis langsung terhubung tanpa perlu ketik apa pun!",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
