package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.StudioViewModel
import com.example.ui.components.AndroidLivePreviewDialog
import com.example.ui.components.AndroidLocalRenderDialog
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.ExportSummaryDialog
import com.example.ui.screens.GitHubScreen
import com.example.ui.screens.RendersScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KinetiCodeTheme
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceObsidian
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.util.configureAppCheck

const val ROUTE_STUDIO = "studio"
const val ROUTE_RENDERS = "renders"
const val ROUTE_GITHUB = "github"

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            KinetiCodeTheme {
                KinetiCodeApp()
            }
        }
    }
}

@Composable
private fun KinetiCodeApp(
    vm: StudioViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val savedProjects by vm.savedProjects.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_STUDIO
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val workflowYaml = remember { vm.readBundledWorkflowYaml() }

    val destinations = remember {
        listOf(
            NavDestination(ROUTE_STUDIO, "Buat", Icons.Filled.MovieCreation, Icons.Outlined.MovieCreation),
            NavDestination(ROUTE_RENDERS, "Hasil", Icons.Filled.CloudQueue, Icons.Outlined.CloudQueue),
            NavDestination(ROUTE_GITHUB, "GitHub", Icons.Filled.SettingsEthernet, Icons.Outlined.SettingsEthernet)
        )
    }

    // Zero-permission Android Photo Picker (Video) & SAF Launchers
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) vm.onMediaPicked(uri)
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.onMediaPicked(uri)
    }

    val lrcPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importLyricsFromUri(uri)
    }

    val artifactDownloadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) vm.downloadPendingArtifactTo(uri)
    }

    val saveMp4Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        if (uri != null) vm.savePendingExtractedFileTo(uri)
    }

    val saveImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri ->
        if (uri != null) vm.savePendingExtractedFileTo(uri)
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearMessages()
        }
    }

    LaunchedEffect(currentRoute, state.githubConfig.isComplete) {
        if (currentRoute == ROUTE_RENDERS) {
            vm.refreshRenderedVideos()
            if (state.githubConfig.isComplete) {
                vm.refreshWorkflowRuns()
            }
        }
    }

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            containerColor = OledBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = SurfaceCard,
                        contentColor = TextPrimary,
                        actionColor = SyntaxBlue
                    )
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = SurfaceObsidian,
                        tonalElevation = 0.dp
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SyntaxBlue,
                                    selectedTextColor = SyntaxBlue,
                                    indicatorColor = SyntaxBlue.copy(alpha = 0.18f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = SurfaceObsidian
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, fontSize = 11.sp) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SyntaxBlue,
                                    selectedTextColor = SyntaxBlue,
                                    indicatorColor = SyntaxBlue.copy(alpha = 0.18f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_STUDIO
                    ) {
                        composable(ROUTE_STUDIO) {
                            StudioScreen(
                                state = state,
                                onPickVideo = {
                                    videoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                onPickAudio = {
                                    audioPickerLauncher.launch(arrayOf("audio/*", "video/*"))
                                },
                                onTogglePlay = vm::toggleAudioPlayback,
                                onSeekAudio = vm::seekAudioTo,
                                onArtistNameChanged = vm::updateArtistName,
                                onSongTitleChanged = vm::updateSongTitle,
                                onTrimRangeChanged = vm::updateTrimRange,
                                onSetTrimStartHere = vm::setTrimStartAtCurrentPosition,
                                onSetTrimEndHere = vm::setTrimEndAtCurrentPosition,
                                onResetTrim = vm::resetTrimRange,
                                onRawLrcChanged = vm::onRawLrcChanged,
                                onClearRawLrc = vm::clearRawLrc,
                                onPickLrcFile = {
                                    lrcPickerLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                                },
                                onApplyTapSyncedLrc = vm::applyTapSyncedLrc,
                                onAiAutoSyncWords = vm::autoSyncLyricsWithAi,
                                onSearchLrclib = { q, preferPlain -> vm.searchLrclibLyrics(q, preferPlain) },
                                onSelectLrclibTrack = vm::selectLrclibTrack,
                                onNudgeSync = vm::nudgeSyncOffset,
                                onResetSync = vm::resetSyncOffset,
                                onUpdateLyricCodeAndBadge = vm::updateLyricCodeAndBadge,
                                onUpdateWatermarkText = vm::updateWatermarkText,
                                onUpdateOutroEnabled = vm::updateOutroEnabled,
                                onUpdateOutroMessage = vm::updateOutroMessage,
                                onUpdateIdeTheme = vm::updateIdeTheme,
                                onUpdateBassShake = { enabled -> vm.updateBassShake(enabled) },
                                onUpdateDualLangEnabled = vm::updateDualLangEnabled,
                                onUpdateTranslationText = vm::updateTranslationText,
                                onUpdateCustomStartCommand = vm::updateCustomStartCommand,
                                onUpdateCustomExitCode = vm::updateCustomExitCode,
                                onRunBenchmark = vm::runDeviceBenchmark,
                                onApplyBenchmark = vm::applyBenchmarkRecommendation,
                                onOpenLivePreview = vm::openLivePreview,
                                onSelectFps = vm::updateRenderFps,
                                onSelectFast720p = vm::updatePreferFast720p,
                                onRenderOnAndroid = vm::startLocalAndroidRender,
                                onDispatchGitHub = {
                                    if (!state.githubConfig.isComplete) {
                                        navigateTab(ROUTE_GITHUB)
                                    } else {
                                        vm.dispatchRenderToGitHubActions(
                                            onDispatched = { navigateTab(ROUTE_RENDERS) }
                                        )
                                    }
                                },
                                onPlaySavedVideo = { uriStr ->
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(uriStr), "video/mp4")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(intent)
                                    }
                                },
                                onOpenGitHubTab = { navigateTab(ROUTE_GITHUB) }
                            )
                        }

                        composable(ROUTE_RENDERS) {
                            RendersScreen(
                                state = state,
                                savedProjects = savedProjects,
                                onRefreshGallery = vm::refreshRenderedVideos,
                                onRefreshRuns = vm::refreshWorkflowRuns,
                                onQuickDownloadRun = vm::quickDownloadRunVideos,
                                onInspectArtifacts = vm::inspectRunArtifacts,
                                onDismissArtifacts = vm::dismissArtifactsSheet,
                                onExtractArtifactVideos = vm::extractArtifactVideos,
                                onSaveExtractedFile = { entry ->
                                    if (entry.isVideo) {
                                        vm.saveVideoDirectToGalleryOrFallback(entry) { fallback ->
                                            vm.prepareExtractedFileSave(fallback)
                                            saveMp4Launcher.launch(fallback.fileName)
                                        }
                                    } else {
                                        vm.prepareExtractedFileSave(entry)
                                        saveImageLauncher.launch(entry.fileName)
                                    }
                                },
                                onDownloadArtifact = { art ->
                                    vm.prepareArtifactDownload(art)
                                    artifactDownloadLauncher.launch("${art.name}.zip")
                                },
                                onPlaySavedVideo = { uriStr ->
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(uriStr), "video/mp4")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(intent)
                                    }
                                },
                                onShareSavedVideo = { uriStr, fileName ->
                                    runCatching {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "video/mp4"
                                            putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr))
                                            putExtra(Intent.EXTRA_SUBJECT, fileName)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Bagikan video KinetiCode"))
                                    }
                                },
                                onOpenUrl = { url ->
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                },
                                onLoadDraft = { entity ->
                                    vm.loadDraft(entity)
                                    navigateTab(ROUTE_STUDIO)
                                },
                                onDeleteDraft = vm::deleteDraft,
                                onOpenGitHubTab = { navigateTab(ROUTE_GITHUB) }
                            )
                        }

                        composable(ROUTE_GITHUB) {
                            GitHubScreen(
                                state = state,
                                workflowYaml = workflowYaml,
                                onSaveConfig = vm::updateGitHubConfig,
                                onTestConnection = vm::testGitHubConnection,
                                onInstallSkillKit = vm::installSkillKitToRepo,
                                onCheckAppUpdate = { vm.checkForAppUpdate(manual = true) },
                                onOpenUpdateDialog = vm::openUpdateDialog
                            )
                        }
                    }

                    // Non-intrusive progress banner while uploading/installing/downloading
                    if (state.isBusy) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(16.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SurfaceElevated.copy(alpha = 0.96f))
                                .border(1.dp, SyntaxBlue.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = SyntaxBlue,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = state.busyMessage.ifBlank { "Memproses..." },
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                    if (state.appUpdate.showDialog) {
                        AppUpdateDialog(
                            updateState = state.appUpdate,
                            onCheckAgain = { vm.checkForAppUpdate(manual = true) },
                            onStartDownload = vm::startAppUpdateDownload,
                            onInstallApk = vm::installDownloadedUpdate,
                            onDismiss = vm::dismissUpdateDialog
                        )
                    }
                    state.exportSummary?.let { summary ->
                        ExportSummaryDialog(
                            summary = summary,
                            onPlay = {
                                val uriStr = summary.savedUriString ?: return@ExportSummaryDialog
                                vm.dismissExportSummary()
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(Uri.parse(uriStr), "video/mp4")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                }
                            },
                            onShare = {
                                val uriStr = summary.savedUriString ?: return@ExportSummaryDialog
                                vm.dismissExportSummary()
                                runCatching {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr))
                                        putExtra(Intent.EXTRA_SUBJECT, summary.fileName)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Bagikan video KinetiCode"))
                                }
                            },
                            onDismiss = vm::dismissExportSummary
                        )
                    }
                    // Real-Time Interactive 3D OLED Live Preview Dialog
                    state.activeLivePreview?.let { previewReq ->
                        AndroidLivePreviewDialog(
                            request = previewReq,
                            onDismiss = vm::closeLivePreview,
                            onStartRenderNow = vm::startLocalAndroidRender
                        )
                    }
                    // Live On-Device Android GPU Render Dialog
                    state.activeLocalRender?.let { localReq ->
                        AndroidLocalRenderDialog(
                            request = localReq,
                            onDismissCancelled = vm::cancelLocalAndroidRender,
                            onCompleted = { savedUri, fileName, fallbackPath ->
                                vm.onLocalAndroidRenderCompleted(
                                    savedGalleryUri = savedUri,
                                    fileName = fileName,
                                    fallbackCachePath = fallbackPath,
                                    onFallbackSaf = { entry ->
                                        vm.prepareExtractedFileSave(entry)
                                        saveMp4Launcher.launch(entry.fileName)
                                    }
                                )
                            },
                            onFailed = vm::onLocalAndroidRenderFailed
                        )
                    }
                }
            }
        }
    }
}
