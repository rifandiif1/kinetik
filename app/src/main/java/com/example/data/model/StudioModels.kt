package com.example.data.model

import java.util.UUID

enum class LanguageSkin(
    val displayName: String,
    val extension: String,
    val fileIcon: String,
    val langLabel: String,
    val tabIconCol: String,
    val tab2IconCol: String,
    val accentCol: String,
    val runCommandPrefix: String
) {
    TYPESCRIPT(
        displayName = "TypeScript",
        extension = "ts",
        fileIcon = "TS",
        langLabel = "TypeScript",
        tabIconCol = "#3178c6",
        tab2IconCol = "#9d174d",
        accentCol = "#61afef",
        runCommandPrefix = "bun run"
    ),
    RUST(
        displayName = "Rust",
        extension = "rs",
        fileIcon = "RS",
        langLabel = "Rust",
        tabIconCol = "#c2410c",
        tab2IconCol = "#5b21b6",
        accentCol = "#f97316",
        runCommandPrefix = "cargo run --"
    ),
    PYTHON(
        displayName = "Python",
        extension = "py",
        fileIcon = "PY",
        langLabel = "Python",
        tabIconCol = "#3776ab",
        tab2IconCol = "#ca8a04",
        accentCol = "#e5c07b",
        runCommandPrefix = "python"
    ),
    KOTLIN(
        displayName = "Kotlin",
        extension = "kt",
        fileIcon = "KT",
        langLabel = "Kotlin",
        tabIconCol = "#7f52ff",
        tab2IconCol = "#db2777",
        accentCol = "#c678dd",
        runCommandPrefix = "kotlinc -script"
    ),
    JAVASCRIPT(
        displayName = "JavaScript",
        extension = "js",
        fileIcon = "JS",
        langLabel = "JavaScript",
        tabIconCol = "#d97706",
        tab2IconCol = "#0891b2",
        accentCol = "#e5c07b",
        runCommandPrefix = "node"
    )
}

enum class CameraPreset(
    val label: String,
    val subtitle: String,
    val camBold: Float,
    val camPull: Float
) {
    CALM_ABOUT_YOU(
        label = "Calm (About You)",
        subtitle = "Halus, float & snapOut lembut",
        camBold = 1.0f,
        camPull = 1.0f
    ),
    BOLDER_BERANI(
        label = "Bolder (Berani)",
        subtitle = "Whip cepat, zolly & handheld punch",
        camBold = 1.7f,
        camPull = 0.94f
    ),
    FARTHER_PULL(
        label = "Sedikit Menjauh",
        subtitle = "+12% jarak kamera, frame lebih lega",
        camBold = 1.35f,
        camPull = 1.12f
    )
}

data class LyricWord(
    val text: String,
    val startSec: Double,
    val endSec: Double
)

data class LyricLine(
    val id: String = UUID.randomUUID().toString(),
    val startSec: Double,
    val endSec: Double,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val isHero: Boolean = false,
    val useAutocomplete: Boolean = false,
    val useSquiggle: Boolean = false,
    val liveReplaceOld: String = "",
    val badgeText: String = "",
    val badgeColor: String = "#ff5370",
    val isPauseComment: Boolean = false,
    val customCode: String = ""
)

data class MediaFileInfo(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationSec: Double,
    val isVideo: Boolean,
    val videoThumbnailPath: String? = null
)

data class LookConfig(
    val cameraPreset: CameraPreset = CameraPreset.BOLDER_BERANI,
    val blurAmount: Float = 1.4f,
    val monitorFx: Float = 1.0f,
    val darkFx: Float = 1.0f,
    val fps: Int = 120,
    val preferFast720p: Boolean = false,
    val makeTiktokHd: Boolean = true,
    val scrollKeepRow: Int = 14,
    val highlightWord: String = "",
    val outroEnabled: Boolean = true,
    val outroMessage: String = ""
)

data class GitHubConfig(
    val owner: String = "",
    val repo: String = "",
    val branch: String = "main",
    val token: String = ""
) {
    val isComplete: Boolean
        get() = owner.isNotBlank() && repo.isNotBlank() && token.isNotBlank()
}

data class WorkflowRunItem(
    val id: Long,
    val name: String,
    val displayTitle: String,
    val status: String,
    val conclusion: String?,
    val createdAt: String,
    val htmlUrl: String,
    val runNumber: Int
)

data class ArtifactItem(
    val id: Long,
    val name: String,
    val sizeInBytes: Long,
    val archiveDownloadUrl: String,
    val expired: Boolean,
    val createdAt: String,
    val isDirectAsset: Boolean = false
)

data class ExtractedArtifactEntry(
    val fileName: String,
    val sizeBytes: Long,
    val cachePath: String,
    val isVideo: Boolean
)

data class RepoConnectionResult(
    val fullName: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val workflowInstalled: Boolean
)

data class AppUpdateInfo(
    val hasUpdate: Boolean,
    val currentVersionName: String,
    val currentVersionCode: Int,
    val currentCommitSha: String,
    val latestVersionName: String,
    val latestVersionCode: Int,
    val latestCommitSha: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val downloadUrl: String,
    val isApiAssetUrl: Boolean,
    val releaseNotes: String,
    val htmlUrl: String
)

data class AppUpdateUiState(
    val isChecking: Boolean = false,
    val updateInfo: AppUpdateInfo? = null,
    val showDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadPercent: Int = 0,
    val downloadSpeedText: String = "",
    val downloadProgressLabel: String = "",
    val downloadedApkPath: String? = null,
    val errorMessage: String? = null,
    val statusText: String? = null
)
