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

enum class IdeTheme(
    val displayName: String,
    val bgHex: String,
    val surfaceHex: String,
    val kwHex: String,
    val fnHex: String,
    val strHex: String,
    val numHex: String,
    val commentHex: String,
    val accentHex: String
) {
    ONE_DARK("One Dark Pro", "#090b10", "#111622", "#c678dd", "#61afef", "#98c379", "#d19a66", "#5c6370", "#61afef"),
    DRACULA("Dracula", "#13111c", "#21222c", "#ff79c6", "#50fa7b", "#f1fa8c", "#bd93f9", "#6272a4", "#bd93f9"),
    TOKYO_NIGHT("Tokyo Night", "#0f1018", "#1a1b26", "#bb9af7", "#7aa2f7", "#9ece6a", "#ff9e64", "#565f89", "#7aa2f7"),
    CATPPUCCIN("Catppuccin", "#11111b", "#1e1e2e", "#cba6f7", "#89b4fa", "#a6e3a1", "#fab387", "#6c7086", "#cba6f7"),
    GRUVBOX("Gruvbox", "#141210", "#282828", "#fb4934", "#83a598", "#b8bb26", "#d3869b", "#928374", "#fe8019"),
    MONOKAI_PRO("Monokai Pro", "#121114", "#2d2a2e", "#ff6188", "#a9dc76", "#ffd866", "#ab9df2", "#727072", "#78dce8"),
    GITHUB_DARK("GitHub Dark", "#090c10", "#0d1117", "#ff7b72", "#d2a8ff", "#a5d6ff", "#79c0ff", "#8b949e", "#58a6ff")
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
    val ideTheme: IdeTheme = IdeTheme.ONE_DARK,
    val blurAmount: Float = 1.4f,
    val monitorFx: Float = 1.0f,
    val darkFx: Float = 1.0f,
    val fps: Int = 120,
    val preferFast720p: Boolean = false,
    val makeTiktokHd: Boolean = true,
    val scrollKeepRow: Int = 14,
    val highlightWord: String = "",
    val outroEnabled: Boolean = true,
    val outroMessage: String = "",
    val bassShakeEnabled: Boolean = true,
    val bassShakeIntensity: Float = 1.0f,
    val dualLangEnabled: Boolean = false,
    val customStartCommand: String = "",
    val customExitCode: String = ""
)

data class DeviceBenchmarkResult(
    val score: Int,
    val tierLabel: String,
    val recommendedFps: Int,
    val recommended720p: Boolean,
    val hardwareEncoderName: String,
    val supports1080p120: Boolean,
    val summary: String
)

data class ExportSummaryInfo(
    val fileName: String,
    val savedUriString: String?,
    val fallbackPath: String?,
    val resolutionLabel: String,
    val fps: Int,
    val durationSec: Double,
    val fileSizeBytes: Long,
    val ideThemeName: String,
    val cameraPresetName: String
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
