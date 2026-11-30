package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.StudioUiState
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

@Composable
fun GitHubScreen(
    state: StudioUiState,
    workflowYaml: String,
    onSaveConfig: (String, String, String, String) -> Unit,
    onTestConnection: () -> Unit,
    onInstallSkillKit: () -> Unit
) {
    var owner by remember { mutableStateOf(state.githubConfig.owner) }
    var repo by remember { mutableStateOf(state.githubConfig.repo) }
    var branch by remember { mutableStateOf(state.githubConfig.branch) }
    var token by remember { mutableStateOf(state.githubConfig.token) }
    var showToken by remember { mutableStateOf(false) }
    var showWorkflowDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.githubConfig) {
        if (owner.isBlank() && state.githubConfig.owner.isNotBlank()) owner = state.githubConfig.owner
        if (repo.isBlank() && state.githubConfig.repo.isNotBlank()) repo = state.githubConfig.repo
        if (state.githubConfig.branch.isNotBlank()) branch = state.githubConfig.branch
        if (token.isBlank() && state.githubConfig.token.isNotBlank()) token = state.githubConfig.token
    }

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
                    text = "CLOUD RUNNER SETUP",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = SyntaxGold,
                    letterSpacing = 1.4.sp
                )
                Text(
                    text = "GitHub Actions Runner",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }

            // Connection Form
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
                    Text("Repository Target Render", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

                    OutlinedTextField(
                        value = owner,
                        onValueChange = {
                            owner = it
                            onSaveConfig(it, repo, branch, token)
                        },
                        label = { Text("GitHub Username / Owner") },
                        placeholder = { Text("mis. username-anda") },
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
                            label = { Text("Nama Repository") },
                            placeholder = { Text("kineticode-renders") },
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

                    OutlinedTextField(
                        value = token,
                        onValueChange = {
                            token = it
                            onSaveConfig(owner, repo, branch, it)
                        },
                        label = { Text("Personal Access Token (PAT)") },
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

                    Text(
                        text = "Scope PAT yang dibutuhkan: Classic PAT (repo + workflow) atau Fine-Grained PAT (Contents: Read/Write, Actions: Read/Write, Workflows: Read/Write). Token hanya disimpan lokal di perangkat Anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTestConnection,
                            enabled = !state.isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("test_github_connection_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null, tint = SyntaxBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test Koneksi", color = SyntaxBlue)
                        }

                        Button(
                            onClick = onInstallSkillKit,
                            enabled = !state.isBusy && state.githubConfig.isComplete,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("install_workflow_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = SyntaxViolet, contentColor = OledBlack),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Install Skill")
                        }
                    }
                }
            }

            // Connection Status Card
            state.repoConnection?.let { conn ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SyntaxEmerald.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SyntaxEmerald, modifier = Modifier.size(28.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(conn.fullName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "${if (conn.isPrivate) "Private" else "Public"} · default: ${conn.defaultBranch} · Workflow: ${if (conn.workflowInstalled) "Terpasang" else "Belum dipasang"}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = if (conn.workflowInstalled) SyntaxEmerald else SyntaxGold
                            )
                        }
                    }
                }
            }

            // What Gets Installed & Workflow Inspector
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
                    Text("Pipeline Otomatis di GitHub Actions", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    PipelineStepRow("1", ".github/workflows/render-video.yml", "Runner Ubuntu + FFmpeg + Playwright Chromium WebGL2")
                    PipelineStepRow("2", "studio/engine.js & index.html", "Engine 3D Curved OLED Monitor VS Code v10 (Pro-Mist + DOF)")
                    PipelineStepRow("3", "studio/scripts/extract_audio_beats.mjs", "Ekstrak audio dari MP3/MP4 + ukur BPM & beat envelopes 120Hz")
                    PipelineStepRow("4", "studio/scripts/render_120fps.mjs", "Render 1080×1920 + QA Contact Sheet 6×2")
                    PipelineStepRow("5", "studio/scripts/tiktok_prep.mjs", "Output TikTok HD 60fps Anti-Burik (H.264 High L4.2, Rec.709, AQ-3)")

                    OutlinedButton(
                        onClick = { showWorkflowDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("inspect_workflow_yaml_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Code, contentDescription = null, tint = SyntaxGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Lihat Isi render-video.yml", color = SyntaxGold)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showWorkflowDialog) {
        AlertDialog(
            onDismissRequest = { showWorkflowDialog = false },
            containerColor = SurfaceElevated,
            title = {
                Text(".github/workflows/render-video.yml", fontFamily = JetBrainsMonoFamily, fontSize = 13.sp, color = SyntaxGold)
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
                        text = workflowYaml,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = TextPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showWorkflowDialog = false }) {
                    Text("Tutup", color = SyntaxBlue)
                }
            }
        )
    }
}

@Composable
private fun PipelineStepRow(step: String, path: String, desc: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceCard)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = step,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            color = OledBlack,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(SyntaxBlue)
                .padding(horizontal = 7.dp, vertical = 2.dp)
        )
        Column {
            Text(text = path, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = SyntaxGold)
            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}
