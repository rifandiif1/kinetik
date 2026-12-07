package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.GitHubSettingsStore
import com.example.data.local.RenderProjectEntity
import com.example.data.local.RenderedVideoGallery
import com.example.data.local.RenderedVideoItem
import com.example.data.model.AppUpdateUiState
import com.example.data.model.ArtifactItem
import com.example.data.model.CameraPreset
import com.example.data.model.DeviceBenchmarkResult
import com.example.data.model.ExportSummaryInfo
import com.example.data.model.ExtractedArtifactEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.IdeTheme
import com.example.data.model.LanguageSkin
import com.example.data.model.LookConfig
import com.example.data.model.LyricLine
import com.example.data.model.MediaFileInfo
import com.example.data.model.RepoConnectionResult
import com.example.data.model.WorkflowRunItem
import com.example.data.remote.GeminiLyricSyncRepository
import com.example.data.remote.GitHubRepository
import com.example.data.remote.LrclibRepository
import com.example.data.remote.LrclibTrack
import com.example.domain.AudioWaveformExtractor
import com.example.domain.ChoreographyCompiler
import com.example.domain.LocalZipExporter
import com.example.domain.LyricTimestampParser
import com.example.domain.PreviewCodeLine
import com.example.ui.components.LivePreviewRequest
import com.example.ui.components.LocalRenderRequest
import com.example.util.AppUpdateInstaller
import com.example.util.DeviceBenchmarkHelper
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.round

data class StudioUiState(
    val songTitle: String = "",
    val artistName: String = "",
    val fileName: String = "midnight.ts",
    val fnName: String = "remember",
    val languageSkin: LanguageSkin = LanguageSkin.TYPESCRIPT,
    val startSec: Double = 0.0,
    val durationSec: Double = 36.0,
    val media: MediaFileInfo? = null,
    val isPlayingAudio: Boolean = false,
    val audioPositionSec: Double = 0.0,
    val rawLrcText: String = "",
    val lyrics: List<LyricLine> = emptyList(),
    val syncModeLabel: String = "",
    val autoShiftSec: Double = 0.0,
    val userNudgeSec: Double = 0.0,
    val tapSyncIndex: Int = 0,
    val lookConfig: LookConfig = LookConfig(),
    val githubConfig: GitHubConfig = GitHubConfig(),
    val repoConnection: RepoConnectionResult? = null,
    val workflowRuns: List<WorkflowRunItem> = emptyList(),
    val selectedRunForArtifacts: WorkflowRunItem? = null,
    val selectedRunArtifacts: List<ArtifactItem> = emptyList(),
    val extractedEntriesByArtifactId: Map<Long, List<ExtractedArtifactEntry>> = emptyMap(),
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val pendingArtifactDownload: ArtifactItem? = null,
    val pendingExtractedFileSave: ExtractedArtifactEntry? = null,
    val lastSavedVideoUri: String? = null,
    val lastSavedVideoName: String? = null,
    val activeLocalRender: LocalRenderRequest? = null,
    val activeLivePreview: LivePreviewRequest? = null,
    val watermarkText: String = "// ig:@rifandifp",
    val waveformPeaks: List<Float> = emptyList(),
    val isLoadingWaveform: Boolean = false,
    val isSearchingLrclib: Boolean = false,
    val lrclibResults: List<LrclibTrack> = emptyList(),
    val lrclibError: String? = null,
    val renderedVideos: List<RenderedVideoItem> = emptyList(),
    val isLoadingRenderedVideos: Boolean = false,
    val isAiSyncing: Boolean = false,
    val aiSyncProgressText: String = "",
    val appUpdate: AppUpdateUiState = AppUpdateUiState(),
    val detectedBpm: Int = 112,
    val detectedTempoLabel: String = "",
    val translationText: String = "",
    val benchmarkResult: DeviceBenchmarkResult? = null,
    val isRunningBenchmark: Boolean = false,
    val exportSummary: ExportSummaryInfo? = null
) {
    val mediaTotalDurationSec: Double
        get() = media?.durationSec?.takeIf { it > 1.0 } ?: durationSec

    val trimEndSec: Double
        get() = (startSec + durationSec).coerceAtMost(mediaTotalDurationSec)

    val previewCodeLines: List<PreviewCodeLine>
        get() = ChoreographyCompiler.buildPreviewLines(
            ChoreographyCompiler.CompileInput(
                songTitle = songTitle.ifBlank { "UNTITLED" },
                artistName = artistName,
                fileName = fileName,
                fnName = fnName,
                languageSkin = languageSkin,
                durationSec = durationSec,
                lyrics = lyrics,
                lookConfig = lookConfig,
                watermarkText = watermarkText,
                translationText = translationText,
                detectedBpm = detectedBpm
            )
        )
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = AppDatabase.getInstance(appContext)
    private val dao = db.renderProjectDao()
    private val settingsStore = GitHubSettingsStore(appContext)
    private val githubRepo = GitHubRepository()
    private val lrclibRepo = LrclibRepository()
    private val geminiSyncRepo = GeminiLyricSyncRepository()
    private var aiSyncJob: Job? = null

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val savedProjects: StateFlow<List<RenderProjectEntity>> = dao.observeAllProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var mediaPlayer: MediaPlayer? = null
    private var tickerJob: Job? = null
    private var waveformJob: Job? = null
    private var lrclibJob: Job? = null

    private var autoCheckedRepoKey: String = ""
    private var autoCheckedUpdate: Boolean = false
    private var appUpdateDownloadJob: Job? = null
    private var userEditedTitle: Boolean = false
    private var userEditedArtist: Boolean = false

    private data class LineEditOverride(
        val customCode: String,
        val badgeText: String,
        val badgeColor: String,
        val useSquiggle: Boolean
    )

    private val lineEditOverrides = mutableMapOf<String, LineEditOverride>()

    private fun overrideKey(line: LyricLine): String =
        line.text.trim().lowercase(Locale.US)

    init {
        viewModelScope.launch {
            settingsStore.configFlow.collect { cfg ->
                _uiState.update { it.copy(githubConfig = cfg) }
                val key = "${cfg.owner}/${cfg.repo}/${cfg.token.take(8)}"
                if (cfg.isComplete && autoCheckedRepoKey != key) {
                    autoCheckedRepoKey = key
                    launch {
                        githubRepo.testConnection(cfg).onSuccess { info ->
                            _uiState.update { it.copy(repoConnection = info) }
                        }
                    }
                }
                if (!autoCheckedUpdate) {
                    autoCheckedUpdate = true
                    checkForAppUpdate(manual = false)
                }
            }
        }
        viewModelScope.launch {
            settingsStore.watermarkFlow.collect { savedWm ->
                if (savedWm != null) {
                    _uiState.update { it.copy(watermarkText = savedWm) }
                }
            }
        }
        refreshRenderedVideos()
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun updateSongTitle(title: String) {
        userEditedTitle = title.isNotBlank()
        _uiState.update { state ->
            val autoFile = ChoreographyCompiler.defaultFileName(title, state.languageSkin)
            val fallbackFn = if (state.artistName.isNotBlank()) {
                ChoreographyCompiler.toCamelIdentifier(state.artistName, fallback = "artist")
            } else {
                ChoreographyCompiler.toCamelIdentifier(title, fallback = "artist")
            }
            state.copy(songTitle = title, fileName = autoFile, fnName = fallbackFn)
        }
    }

    fun updateArtistName(artist: String) {
        userEditedArtist = artist.isNotBlank()
        _uiState.update { state ->
            val nextFn = ChoreographyCompiler.toCamelIdentifier(
                raw = artist.ifBlank { state.songTitle },
                fallback = "artist"
            )
            state.copy(artistName = artist, fnName = nextFn)
        }
    }

    fun updateFileName(fileName: String) {
        _uiState.update { it.copy(fileName = fileName) }
    }

    fun updateFnName(fnName: String) {
        _uiState.update { it.copy(fnName = fnName) }
    }

    fun selectLanguageSkin(skin: LanguageSkin) {
        _uiState.update { state ->
            val updatedFile = ChoreographyCompiler.defaultFileName(
                state.songTitle.ifBlank { state.fileName.substringBeforeLast('.') },
                skin
            )
            state.copy(languageSkin = skin, fileName = updatedFile)
        }
    }

    fun updateClipTiming(startSec: Double, durationSec: Double) {
        _uiState.update {
            it.copy(
                startSec = max(0.0, startSec),
                durationSec = durationSec.coerceIn(3.0, 240.0)
            )
        }
    }

    fun updateTrimRange(newStartSec: Double, newEndSec: Double) {
        val state = _uiState.value
        val total = state.mediaTotalDurationSec.coerceAtLeast(3.0)
        val minLen = kotlin.math.min(3.0, total)
        var s = newStartSec.coerceIn(0.0, max(0.0, total - minLen))
        var e = newEndSec.coerceIn(s + minLen, total)
        s = round2(s)
        e = round2(e)
        val clipDur = round2((e - s).coerceAtLeast(minLen))

        val curPos = state.audioPositionSec
        val nextPos = if (curPos < s || curPos > e) s else curPos
        if (nextPos != curPos) {
            runCatching { mediaPlayer?.seekTo((nextPos * 1000.0).toInt()) }
        }

        _uiState.update { cur ->
            val trimmed = cur.copy(
                startSec = s,
                durationSec = clipDur,
                audioPositionSec = nextPos
            )
            if (trimmed.rawLrcText.isNotBlank()) {
                applyAutoSyncState(trimmed, trimmed.rawLrcText, userNudgeSec = trimmed.userNudgeSec)
            } else {
                trimmed
            }
        }
    }

    fun setTrimStartAtCurrentPosition() {
        val s = _uiState.value
        val pos = s.audioPositionSec
        val end = s.trimEndSec
        val safeStart = pos.coerceIn(0.0, max(0.0, end - 3.0))
        updateTrimRange(safeStart, end)
    }

    fun setTrimEndAtCurrentPosition() {
        val s = _uiState.value
        val pos = s.audioPositionSec
        val start = s.startSec
        val total = s.mediaTotalDurationSec
        val safeEnd = pos.coerceIn((start + 3.0).coerceAtMost(total), total)
        updateTrimRange(start, safeEnd)
    }

    fun resetTrimRange() {
        val total = _uiState.value.mediaTotalDurationSec
        updateTrimRange(0.0, total)
    }

    fun updateLookConfig(transform: (LookConfig) -> LookConfig) {
        _uiState.update { it.copy(lookConfig = transform(it.lookConfig)) }
    }

    fun onMediaPicked(uri: Uri) {
        stopAudioPlayback()
        viewModelScope.launch {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val info = withContext(Dispatchers.IO) { readMediaFileInfo(uri) }
            if (info == null) {
                _uiState.update { it.copy(errorMessage = "Gagal membaca metadata file media.") }
                return@launch
            }
            _uiState.update { state ->
                val cleanedMediaTitle = cleanTitleFromFileName(info.displayName)
                val nextDuration = if (info.durationSec > 1.0) round2(info.durationSec) else state.durationSec
                val base = state.copy(
                    media = info,
                    songTitle = state.songTitle.ifBlank { cleanedMediaTitle },
                    startSec = 0.0,
                    durationSec = nextDuration,
                    audioPositionSec = 0.0,
                    userNudgeSec = 0.0,
                    waveformPeaks = emptyList(),
                    isLoadingWaveform = true,
                    statusMessage = "Backsound dimuat (${LyricTimestampParser.formatTimestamp(nextDuration)})",
                    errorMessage = null
                )
                applyAutoSyncState(base, base.rawLrcText, userNudgeSec = 0.0)
            }
            extractWaveformForCurrentMedia(uri, info.durationSec)
        }
    }

    private fun extractWaveformForCurrentMedia(uri: Uri, durationSec: Double) {
        waveformJob?.cancel()
        waveformJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingWaveform = true) }
            val peaks = AudioWaveformExtractor.extractPeaks(
                context = appContext,
                mediaUri = uri,
                durationSec = durationSec,
                barCount = 96
            )
            val (bpm, tempoLabel) = estimateBpmFromPeaks(peaks, _uiState.value.mediaTotalDurationSec)
            _uiState.update {
                it.copy(
                    waveformPeaks = peaks,
                    isLoadingWaveform = false,
                    detectedBpm = bpm,
                    detectedTempoLabel = tempoLabel
                )
            }
        }
    }

    private fun cleanTitleFromFileName(displayName: String): String {
        return displayName.substringBeforeLast('.')
            .replace(Regex("[_-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(32)
            .ifBlank { "Midnight" }
    }

    private fun inferFnName(title: String): String {
        val parts = title.split(Regex("[^a-zA-Z0-9]+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return "remember"
        val camel = parts.mapIndexed { i, p ->
            val low = p.lowercase(Locale.US)
            if (i == 0) low else low.replaceFirstChar { it.uppercaseChar() }
        }.joinToString("").take(18)
        return if (camel.firstOrNull()?.isLetter() == true) camel else "play$camel"
    }

    private fun applyAutoSyncState(
        state: StudioUiState,
        rawText: String,
        userNudgeSec: Double
    ): StudioUiState {
        val hasMedia = state.media != null
        val clipDur = if (hasMedia) state.durationSec else max(state.durationSec, 36.0)
        val parsed = LyricTimestampParser.parseAndAutoSync(
            raw = rawText,
            clipDurationSec = clipDur,
            hasUploadedMedia = hasMedia,
            userNudgeSec = userNudgeSec,
            trimStartSec = state.startSec
        )

        val resolvedTitle = when {
            userEditedTitle && state.songTitle.isNotBlank() -> state.songTitle
            !parsed.detectedTitle.isNullOrBlank() -> parsed.detectedTitle.take(32)
            state.songTitle.isNotBlank() -> state.songTitle
            state.media != null -> cleanTitleFromFileName(state.media.displayName)
            else -> ""
        }
        val resolvedArtist = when {
            userEditedArtist && state.artistName.isNotBlank() -> state.artistName
            !parsed.detectedArtist.isNullOrBlank() -> parsed.detectedArtist.take(32)
            else -> state.artistName
        }
        val autoSkin = LanguageSkin.TYPESCRIPT
        val autoFile = ChoreographyCompiler.defaultFileName(resolvedTitle.ifBlank { "midnight" }, autoSkin)
        val autoFn = ChoreographyCompiler.toCamelIdentifier(
            raw = resolvedArtist.ifBlank { resolvedTitle },
            fallback = "artist"
        )

        // Default to ultra-smooth cinema float camera for silky movement & typing
        val autoCamera = CameraPreset.CALM_ABOUT_YOU

        val resolvedDuration = when {
            hasMedia -> state.durationSec
            parsed.lines.isNotEmpty() -> round2(max(12.0, parsed.lines.last().endSec + 1.5))
            else -> state.durationSec
        }

        val mergedLines = parsed.lines.map { line ->
            val ov = lineEditOverrides[overrideKey(line)]
            if (ov != null) {
                line.copy(
                    customCode = ov.customCode,
                    badgeText = ov.badgeText,
                    badgeColor = ov.badgeColor,
                    useSquiggle = ov.useSquiggle
                )
            } else {
                line
            }
        }

        return state.copy(
            rawLrcText = rawText,
            lyrics = mergedLines,
            syncModeLabel = parsed.syncModeLabel,
            autoShiftSec = parsed.autoShiftSec,
            userNudgeSec = round2(userNudgeSec),
            songTitle = resolvedTitle,
            artistName = resolvedArtist,
            languageSkin = autoSkin,
            fileName = autoFile,
            fnName = autoFn,
            durationSec = resolvedDuration,
            lookConfig = state.lookConfig.copy(
                cameraPreset = autoCamera,
                fps = state.lookConfig.fps.takeIf { it == 60 || it == 120 } ?: 120,
                makeTiktokHd = true,
                darkFx = 1.0f,
                monitorFx = 1.0f,
                blurAmount = 1.4f
            )
        )
    }

    fun onRawLrcChanged(raw: String) {
        _uiState.update { state ->
            applyAutoSyncState(state.copy(errorMessage = null), raw, userNudgeSec = 0.0)
        }
    }

    fun clearRawLrc() {
        lineEditOverrides.clear()
        _uiState.update { state ->
            state.copy(
                rawLrcText = "",
                lyrics = emptyList(),
                syncModeLabel = "",
                autoShiftSec = 0.0,
                userNudgeSec = 0.0
            )
        }
    }

    fun updateLyricCodeAndBadge(
        lyricId: String,
        customCode: String,
        badgeText: String,
        badgeColor: String,
        useSquiggle: Boolean
    ) {
        val cleanCode = customCode.trim()
        val cleanBadge = badgeText.trim()
        val cleanColor = badgeColor.ifBlank { "#ff5370" }
        _uiState.update { state ->
            val updated = state.lyrics.map { line ->
                if (line.id == lyricId) {
                    lineEditOverrides[overrideKey(line)] = LineEditOverride(
                        customCode = cleanCode,
                        badgeText = cleanBadge,
                        badgeColor = cleanColor,
                        useSquiggle = useSquiggle
                    )
                    line.copy(
                        customCode = cleanCode,
                        badgeText = cleanBadge,
                        badgeColor = cleanColor,
                        useSquiggle = useSquiggle
                    )
                } else {
                    line
                }
            }
            state.copy(
                lyrics = updated,
                statusMessage = "Baris kode & notif diperbarui."
            )
        }
    }

    fun updateWatermarkText(text: String) {
        val cleaned = text.trim()
        _uiState.update {
            it.copy(watermarkText = cleaned)
        }
        viewModelScope.launch {
            settingsStore.saveWatermark(cleaned)
        }
    }

    fun nudgeSyncOffset(deltaSec: Double) {
        _uiState.update { state ->
            val next = round2((state.userNudgeSec + deltaSec).coerceIn(-15.0, 15.0))
            applyAutoSyncState(state, state.rawLrcText, userNudgeSec = next)
        }
    }

    fun resetSyncOffset() {
        _uiState.update { state ->
            applyAutoSyncState(state, state.rawLrcText, userNudgeSec = 0.0)
        }
    }

    fun applyTapSyncedLrc(generatedLrc: String) {
        if (generatedLrc.isBlank()) return
        stopAudioPlayback()
        _uiState.update { state ->
            val synced = applyAutoSyncState(state.copy(errorMessage = null), generatedLrc, userNudgeSec = 0.0)
            synced.copy(
                statusMessage = "Tap-to-Sync selesai! ${synced.lyrics.size} baris diterapkan."
            )
        }
    }

    /**
     * AI Auto Word-by-Word Sync via Firebase AI Logic (Gemini multimodal audio forced alignment).
     * Works with plain lyrics, line-only LRC, or even empty lyrics (auto-transcribes & aligns!).
     */
    fun autoSyncLyricsWithAi() {
        val snapshot = _uiState.value
        val media = snapshot.media
        if (media == null) {
            _uiState.update {
                it.copy(errorMessage = "Upload audio/video di Step 1 terlebih dahulu agar AI bisa mendengar lagunya.")
            }
            return
        }
        if (snapshot.isAiSyncing) return

        stopAudioPlayback()
        aiSyncJob?.cancel()
        aiSyncJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAiSyncing = true,
                    aiSyncProgressText = "Menyiapkan audio klip untuk AI Gemini...",
                    errorMessage = null,
                    statusMessage = null
                )
            }
            try {
                val result = geminiSyncRepo.syncLyricsWordByWord(
                    context = appContext,
                    mediaUri = Uri.parse(media.uriString),
                    trimStartSec = snapshot.startSec,
                    clipDurationSec = snapshot.durationSec.coerceAtLeast(3.0),
                    existingLyricsText = snapshot.rawLrcText,
                    songTitle = snapshot.songTitle,
                    artistName = snapshot.artistName,
                    onProgress = { msg ->
                        _uiState.update { it.copy(aiSyncProgressText = msg) }
                    }
                )
                _uiState.update { state ->
                    val synced = applyAutoSyncState(
                        state = state.copy(
                            isAiSyncing = false,
                            aiSyncProgressText = "",
                            errorMessage = null
                        ),
                        rawText = result.enhancedLrc,
                        userNudgeSec = 0.0
                    )
                    synced.copy(
                        statusMessage = "AI Sinkron Per-Kata berhasil! ${result.lineCount} baris · ${result.wordCount} kata disinkronkan otomatis."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("StudioViewModel", "AI word-by-word sync timed out", e)
                _uiState.update {
                    it.copy(
                        isAiSyncing = false,
                        aiSyncProgressText = "",
                        errorMessage = "Waktu sinkronisasi AI habis. Coba potong klip lebih pendek di Trimmer atau coba lagi."
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isAiSyncing = false, aiSyncProgressText = "") }
                throw e
            } catch (e: Exception) {
                Log.e("StudioViewModel", "AI word-by-word sync failed", e)
                _uiState.update {
                    it.copy(
                        isAiSyncing = false,
                        aiSyncProgressText = "",
                        errorMessage = e.localizedMessage ?: "Gagal menjalankan AI Sinkron Per-Kata."
                    )
                }
            }
        }
    }

    fun searchLrclibLyrics(query: String, preferPlainOvh: Boolean = false) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        lrclibJob?.cancel()
        lrclibJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingLrclib = true, lrclibError = null) }
            val res = if (preferPlainOvh) {
                lrclibRepo.searchPlainLyricsOvh(trimmed)
            } else {
                val lrcRes = lrclibRepo.searchLyrics(query = trimmed)
                val lrcList = lrcRes.getOrNull().orEmpty()
                if (lrcList.isNotEmpty()) {
                    lrcRes
                } else {
                    // Fallback automatically to Lyrics.ovh plain lyrics if LRCLIB has no matches
                    lrclibRepo.searchPlainLyricsOvh(trimmed)
                }
            }
            res.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        isSearchingLrclib = false,
                        lrclibResults = list,
                        lrclibError = if (list.isEmpty()) "Tidak ditemukan lirik untuk \"$trimmed\"." else null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearchingLrclib = false,
                        lrclibError = err.message ?: "Gagal menghubungi server lirik. Periksa koneksi internet."
                    )
                }
            }
        }
    }

    fun selectLrclibTrack(track: LrclibTrack) {
        val chosenLyrics = track.syncedLyrics?.takeIf { it.isNotBlank() }
            ?: track.plainLyrics?.takeIf { it.isNotBlank() }
            ?: return
        _uiState.update { state ->
            val nextArtist = if (state.artistName.isBlank()) track.artistName else state.artistName
            val nextTitle = if (state.songTitle.isBlank() || state.songTitle.equals("UNTITLED", true)) track.trackName else state.songTitle
            val prepared = state.copy(
                artistName = nextArtist,
                songTitle = nextTitle,
                errorMessage = null
            )
            val synced = applyAutoSyncState(prepared, chosenLyrics, userNudgeSec = 0.0)
            synced.copy(
                statusMessage = if (track.hasSyncedLyrics) {
                    "Lirik .LRC '${track.trackName}' diimpor otomatis!"
                } else {
                    "Teks lirik polos diimpor. Gunakan Tap-to-Sync untuk atur irama."
                }
            )
        }
    }

    fun updateOutroEnabled(enabled: Boolean) {
        _uiState.update { it.copy(lookConfig = it.lookConfig.copy(outroEnabled = enabled)) }
    }

    fun updateOutroMessage(message: String) {
        _uiState.update { it.copy(lookConfig = it.lookConfig.copy(outroMessage = message)) }
    }

    fun updateIdeTheme(theme: IdeTheme) {
        _uiState.update { it.copy(lookConfig = it.lookConfig.copy(ideTheme = theme)) }
    }

    fun updateBassShake(enabled: Boolean, intensity: Float = _uiState.value.lookConfig.bassShakeIntensity) {
        _uiState.update {
            it.copy(
                lookConfig = it.lookConfig.copy(
                    bassShakeEnabled = enabled,
                    bassShakeIntensity = intensity.coerceIn(0.3f, 2.0f)
                )
            )
        }
    }

    fun updateDualLangEnabled(enabled: Boolean) {
        _uiState.update { it.copy(lookConfig = it.lookConfig.copy(dualLangEnabled = enabled)) }
    }

    fun updateTranslationText(text: String) {
        _uiState.update { it.copy(translationText = text) }
    }

    fun updateCustomStartCommand(cmd: String) {
        _uiState.update { it.copy(lookConfig = it.lookConfig.copy(customStartCommand = cmd)) }
    }

    fun updateCustomExitCode(code: String) {
        _uiState.update { it.copy(lookConfig = it.lookConfig.copy(customExitCode = code)) }
    }

    fun runDeviceBenchmark() {
        if (_uiState.value.isRunningBenchmark) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningBenchmark = true) }
            val result = DeviceBenchmarkHelper.runBenchmark(appContext)
            _uiState.update {
                it.copy(
                    isRunningBenchmark = false,
                    benchmarkResult = result,
                    statusMessage = "Benchmark selesai: Skor ${result.score}/100 (${result.tierLabel})"
                )
            }
        }
    }

    fun applyBenchmarkRecommendation() {
        val res = _uiState.value.benchmarkResult ?: return
        _uiState.update {
            it.copy(
                lookConfig = it.lookConfig.copy(
                    fps = res.recommendedFps,
                    preferFast720p = res.recommended720p
                ),
                statusMessage = "Rekomendasi diterapkan: ${res.recommendedFps} FPS · ${if (res.recommended720p) "720p" else "1080p"}"
            )
        }
    }

    fun dismissExportSummary() {
        _uiState.update { it.copy(exportSummary = null) }
    }

    fun refreshRenderedVideos() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRenderedVideos = true) }
            val cur = _uiState.value
            val list = RenderedVideoGallery.loadRenderedVideos(
                context = appContext,
                extraRecentUri = cur.lastSavedVideoUri,
                extraRecentName = cur.lastSavedVideoName
            )
            _uiState.update { it.copy(renderedVideos = list, isLoadingRenderedVideos = false) }
        }
    }

    private fun readMediaFileInfo(uri: Uri): MediaFileInfo? {
        return runCatching {
            val cr = appContext.contentResolver
            var displayName = "track.mp3"
            var sizeBytes = 0L
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = c.getLong(sizeIdx)
                }
            }
            val mime = cr.getType(uri) ?: if (displayName.endsWith(".mp4", true)) "video/mp4" else "audio/mpeg"
            val isVideo = mime.startsWith("video/") ||
                displayName.endsWith(".mp4", true) ||
                displayName.endsWith(".mov", true) ||
                displayName.endsWith(".mkv", true)
            var durationSec = 36.0
            var thumbPath: String? = null
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(appContext, uri)
                val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                if (durMs != null && durMs > 0) durationSec = durMs / 1000.0
                if (isVideo) {
                    val frame = mmr.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: mmr.getFrameAtTime(0L)
                    if (frame != null) {
                        val thumbFile = java.io.File(appContext.cacheDir, "picked_video_thumb.jpg")
                        thumbFile.outputStream().use { out ->
                            frame.compress(Bitmap.CompressFormat.JPEG, 82, out)
                        }
                        frame.recycle()
                        thumbPath = thumbFile.absolutePath
                    }
                }
            } finally {
                runCatching { mmr.release() }
            }
            MediaFileInfo(
                uriString = uri.toString(),
                displayName = displayName,
                mimeType = mime,
                sizeBytes = sizeBytes,
                durationSec = durationSec,
                isVideo = isVideo,
                videoThumbnailPath = thumbPath
            )
        }.getOrNull()
    }

    fun toggleAudioPlayback() {
        val state = _uiState.value
        val media = state.media
        if (media == null) {
            _uiState.update { it.copy(errorMessage = "Upload audio atau video dulu untuk preview & tap-sync.") }
            return
        }
        val trimStart = state.startSec
        val trimEnd = state.trimEndSec
        val mp = mediaPlayer
        if (mp != null && mp.isPlaying) {
            mp.pause()
            tickerJob?.cancel()
            _uiState.update { it.copy(isPlayingAudio = false) }
            return
        }
        if (mp != null) {
            val curSec = mp.currentPosition / 1000.0
            if (curSec < trimStart - 0.05 || curSec >= trimEnd - 0.10) {
                runCatching { mp.seekTo((trimStart * 1000.0).toInt()) }
                _uiState.update { it.copy(audioPositionSec = trimStart) }
            }
            mp.start()
            _uiState.update { it.copy(isPlayingAudio = true) }
            startAudioTicker()
            return
        }
        runCatching {
            val startAt = if (state.audioPositionSec in trimStart..(trimEnd - 0.15)) state.audioPositionSec else trimStart
            val player = MediaPlayer().apply {
                setDataSource(appContext, Uri.parse(media.uriString))
                prepare()
                if (startAt > 0.01) {
                    seekTo((startAt * 1000.0).toInt())
                }
                setOnCompletionListener {
                    tickerJob?.cancel()
                    val resetPos = _uiState.value.startSec
                    _uiState.update { it.copy(isPlayingAudio = false, audioPositionSec = resetPos) }
                }
                start()
            }
            mediaPlayer = player
            _uiState.update { it.copy(isPlayingAudio = true, audioPositionSec = startAt) }
            startAudioTicker()
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = "Tidak bisa memutar media: ${err.message}") }
        }
    }

    fun seekAudioTo(seconds: Double) {
        val maxDur = _uiState.value.mediaTotalDurationSec
        val clamped = seconds.coerceIn(0.0, maxDur)
        runCatching {
            mediaPlayer?.seekTo((clamped * 1000.0).toInt())
        }
        _uiState.update { it.copy(audioPositionSec = clamped) }
    }

    private fun startAudioTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && mp.isPlaying) {
                    val posSec = mp.currentPosition / 1000.0
                    val curState = _uiState.value
                    val trimEnd = curState.trimEndSec
                    if (posSec >= trimEnd - 0.04) {
                        runCatching {
                            mp.pause()
                            mp.seekTo((curState.startSec * 1000.0).toInt())
                        }
                        _uiState.update {
                            it.copy(isPlayingAudio = false, audioPositionSec = curState.startSec)
                        }
                        break
                    }
                    _uiState.update { it.copy(audioPositionSec = posSec) }
                }
                delay(50)
            }
        }
    }

    private fun stopAudioPlayback() {
        tickerJob?.cancel()
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _uiState.update { it.copy(isPlayingAudio = false, audioPositionSec = 0.0) }
    }

    // ── Lyrics Management ──

    fun addLyricLine(
        text: String,
        startSec: Double,
        endSec: Double,
        isHero: Boolean = false,
        useAutocomplete: Boolean = false,
        useSquiggle: Boolean = false,
        liveReplaceOld: String = "",
        badgeText: String = ""
    ) {
        if (text.isBlank()) return
        val newLine = LyricLine(
            startSec = round2(max(0.0, startSec)),
            endSec = round2(max(startSec + 0.5, endSec)),
            text = text.trim(),
            isHero = isHero,
            useAutocomplete = useAutocomplete,
            useSquiggle = useSquiggle,
            liveReplaceOld = liveReplaceOld.trim(),
            badgeText = badgeText.trim()
        )
        _uiState.update { state ->
            state.copy(lyrics = (state.lyrics + newLine).sortedBy { it.startSec })
        }
    }

    fun updateLyricLine(updated: LyricLine) {
        _uiState.update { state ->
            val list = state.lyrics.map { if (it.id == updated.id) updated else it }
                .sortedBy { it.startSec }
            state.copy(lyrics = list)
        }
    }

    fun deleteLyricLine(id: String) {
        _uiState.update { state ->
            state.copy(lyrics = state.lyrics.filterNot { it.id == id })
        }
    }

    fun importBulkLyrics(rawText: String, replaceExisting: Boolean) {
        val parsed = LyricTimestampParser.parseBulk(rawText, _uiState.value.durationSec)
        if (parsed.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Tidak ada baris lirik yang terbaca.") }
            return
        }
        _uiState.update { state ->
            val combined = if (replaceExisting) parsed else (state.lyrics + parsed).sortedBy { it.startSec }
            state.copy(
                lyrics = combined,
                tapSyncIndex = 0,
                statusMessage = "${parsed.size} baris lirik dengan timestamp berhasil diimpor.",
                errorMessage = null
            )
        }
    }

    fun importLyricsFromUri(uri: Uri) {
        viewModelScope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (raw.isNullOrBlank()) {
                _uiState.update { it.copy(errorMessage = "File LRC/SRT kosong atau tidak bisa dibaca.") }
            } else {
                _uiState.update { state ->
                    val synced = applyAutoSyncState(state, raw, userNudgeSec = 0.0)
                    synced.copy(
                        statusMessage = if (synced.lyrics.isNotEmpty()) {
                            "LRC dimuat otomatis (${synced.syncModeLabel})"
                        } else {
                            "File tidak berisi baris lirik."
                        },
                        errorMessage = null
                    )
                }
            }
        }
    }

    fun tapSyncStampCurrentLine() {
        val state = _uiState.value
        if (state.lyrics.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Tambahkan lirik dulu sebelum Tap Sync.") }
            return
        }
        val idx = state.tapSyncIndex.coerceIn(0, state.lyrics.lastIndex)
        val now = round2(state.audioPositionSec)
        val updated = state.lyrics.toMutableList()
        if (idx > 0) {
            val prev = updated[idx - 1]
            updated[idx - 1] = prev.copy(endSec = round2(max(prev.startSec + 0.45, now - 0.10)))
        }
        val cur = updated[idx]
        val nextEnd = round2((now + 3.0).coerceAtMost(max(now + 1.0, state.durationSec - 0.5)))
        updated[idx] = cur.copy(startSec = now, endSec = nextEnd)
        val nextIdx = if (idx + 1 < updated.size) idx + 1 else 0
        _uiState.update {
            it.copy(
                lyrics = updated,
                tapSyncIndex = nextIdx,
                statusMessage = "Stamped baris #${idx + 1} di ${LyricTimestampParser.formatTimestamp(now)}"
            )
        }
    }

    fun resetTapSync() {
        _uiState.update { it.copy(tapSyncIndex = 0) }
    }

    fun computeEffectiveDurationSec(): Double {
        val s = _uiState.value
        return ChoreographyCompiler.computeEffectiveDurationSec(
            ChoreographyCompiler.CompileInput(
                songTitle = s.songTitle.ifBlank { "UNTITLED" },
                artistName = s.artistName,
                fileName = s.fileName,
                fnName = s.fnName,
                languageSkin = s.languageSkin,
                durationSec = s.durationSec,
                lyrics = s.lyrics,
                lookConfig = s.lookConfig,
                watermarkText = s.watermarkText,
                translationText = s.translationText,
                detectedBpm = s.detectedBpm
            )
        )
    }

    fun compileCurrentChoreography(): String {
        val s = _uiState.value
        return ChoreographyCompiler.compile(
            ChoreographyCompiler.CompileInput(
                songTitle = s.songTitle.ifBlank { "UNTITLED" },
                artistName = s.artistName,
                fileName = s.fileName,
                fnName = s.fnName,
                languageSkin = s.languageSkin,
                durationSec = s.durationSec,
                lyrics = s.lyrics,
                lookConfig = s.lookConfig,
                watermarkText = s.watermarkText,
                translationText = s.translationText,
                detectedBpm = s.detectedBpm
            )
        )
    }

    // ── Draft Persistence (Room) ──

    fun saveCurrentDraft(status: String = "DRAFT", jobIdOverride: String? = null) {
        val s = _uiState.value
        val jobId = jobIdOverride ?: generateJobId(s.songTitle)
        viewModelScope.launch {
            dao.upsertProject(
                RenderProjectEntity(
                    jobId = jobId,
                    songTitle = s.songTitle.ifBlank { "Untitled Track" },
                    artistName = s.artistName,
                    fileName = s.fileName,
                    fnName = s.fnName,
                    languageSkin = s.languageSkin.name,
                    mediaName = s.media?.displayName.orEmpty(),
                    mediaUri = s.media?.uriString.orEmpty(),
                    durationSec = s.durationSec,
                    startSec = s.startSec,
                    lyricsJson = LyricTimestampParser.toJson(s.lyrics),
                    cameraPreset = s.lookConfig.cameraPreset.name,
                    darkFx = s.lookConfig.darkFx,
                    monitorFx = s.lookConfig.monitorFx,
                    blurAmount = s.lookConfig.blurAmount,
                    fps = s.lookConfig.fps,
                    status = status,
                    repoFullName = if (s.githubConfig.isComplete) "${s.githubConfig.owner}/${s.githubConfig.repo}" else ""
                )
            )
            if (status == "DRAFT") {
                _uiState.update { it.copy(statusMessage = "Draft '${s.songTitle.ifBlank { "Untitled" }}' tersimpan lokal.") }
            }
        }
    }

    fun loadDraft(entity: RenderProjectEntity) {
        stopAudioPlayback()
        val skin = runCatching { LanguageSkin.valueOf(entity.languageSkin) }.getOrDefault(LanguageSkin.TYPESCRIPT)
        val preset = runCatching { CameraPreset.valueOf(entity.cameraPreset) }.getOrDefault(CameraPreset.BOLDER_BERANI)
        val restoredLyrics = LyricTimestampParser.fromJson(entity.lyricsJson)
        lineEditOverrides.clear()
        restoredLyrics.forEach { line ->
            if (line.customCode.isNotBlank() || line.badgeText.isNotBlank() || line.useSquiggle) {
                lineEditOverrides[overrideKey(line)] = LineEditOverride(
                    customCode = line.customCode,
                    badgeText = line.badgeText,
                    badgeColor = line.badgeColor,
                    useSquiggle = line.useSquiggle
                )
            }
        }
        val restoredMedia = if (entity.mediaUri.isNotBlank()) {
            MediaFileInfo(
                uriString = entity.mediaUri,
                displayName = entity.mediaName.ifBlank { "media" },
                mimeType = if (entity.mediaName.endsWith(".mp4", true)) "video/mp4" else "audio/mpeg",
                sizeBytes = 0L,
                durationSec = entity.durationSec,
                isVideo = entity.mediaName.endsWith(".mp4", true) || entity.mediaName.endsWith(".mov", true)
            )
        } else null

        val restoredLrc = LyricTimestampParser.formatToLrc(restoredLyrics)
        _uiState.update {
            val base = it.copy(
                songTitle = entity.songTitle,
                artistName = entity.artistName,
                fileName = entity.fileName,
                fnName = entity.fnName,
                languageSkin = skin,
                startSec = entity.startSec,
                durationSec = entity.durationSec,
                media = restoredMedia,
                rawLrcText = restoredLrc,
                lyrics = restoredLyrics,
                userNudgeSec = 0.0,
                lookConfig = it.lookConfig.copy(
                    cameraPreset = preset,
                    darkFx = entity.darkFx,
                    monitorFx = entity.monitorFx,
                    blurAmount = entity.blurAmount,
                    fps = entity.fps
                ),
                statusMessage = "Project '${entity.songTitle}' dimuat."
            )
            applyAutoSyncState(base, restoredLrc, userNudgeSec = 0.0)
        }
        if (restoredMedia != null) {
            extractWaveformForCurrentMedia(Uri.parse(restoredMedia.uriString), restoredMedia.durationSec)
        }
    }

    fun deleteDraft(id: Long) {
        viewModelScope.launch { dao.deleteById(id) }
    }

    // ── GitHub Actions & Export ──

    fun updateGitHubConfig(owner: String, repo: String, branch: String, token: String) {
        val cfg = GitHubConfig(owner = owner, repo = repo, branch = branch.ifBlank { "main" }, token = token)
        _uiState.update { it.copy(githubConfig = cfg) }
        viewModelScope.launch {
            settingsStore.save(cfg)
        }
    }

    fun testGitHubConnection() {
        val cfg = _uiState.value.githubConfig
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Menghubungkan ke GitHub...", errorMessage = null, statusMessage = null) }
            val result = githubRepo.testConnection(cfg)
            result.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        repoConnection = info,
                        statusMessage = "Terhubung ke ${info.fullName} (${if (info.workflowInstalled) "Workflow aktif" else "Workflow belum terpasang"})"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        repoConnection = null,
                        errorMessage = err.message ?: "Gagal terhubung ke GitHub."
                    )
                }
            }
        }
    }

    fun installSkillKitToRepo() {
        val cfg = _uiState.value.githubConfig
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Memasang skill & workflow...", errorMessage = null, statusMessage = null) }
            val res = githubRepo.installSkillKit(appContext, cfg) { step ->
                _uiState.update { it.copy(busyMessage = step) }
            }
            res.onSuccess { msg ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        statusMessage = msg,
                        repoConnection = it.repoConnection?.copy(workflowInstalled = true)
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        errorMessage = err.message ?: "Gagal memasang workflow ke repo."
                    )
                }
            }
        }
    }

    fun updateRenderFps(fps: Int) {
        val safeFps = if (fps >= 120) 120 else 60
        _uiState.update { it.copy(lookConfig = it.lookConfig.copy(fps = safeFps)) }
    }

    fun updatePreferFast720p(fast720p: Boolean) {
        _uiState.update { it.copy(lookConfig = it.lookConfig.copy(preferFast720p = fast720p)) }
    }

    fun openLivePreview() {
        val s = _uiState.value
        if (s.lyrics.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Tempel lirik LRC dulu untuk melihat preview animasi 3D.") }
            return
        }
        stopAudioPlayback()
        val choreographyJs = compileCurrentChoreography()
        _uiState.update {
            it.copy(
                activeLivePreview = LivePreviewRequest(
                    songTitle = s.songTitle.ifBlank { s.media?.displayName?.substringBeforeLast('.') ?: "KinetiCode Preview" },
                    mediaUriString = s.media?.uriString,
                    startSec = s.startSec,
                    durationSec = s.durationSec.coerceAtLeast(3.0),
                    choreographyJs = choreographyJs,
                    targetFps = s.lookConfig.fps
                ),
                errorMessage = null
            )
        }
    }

    fun closeLivePreview() {
        _uiState.update { it.copy(activeLivePreview = null) }
    }

    fun startLocalAndroidRender() {
        val s = _uiState.value
        val media = s.media
        if (media == null) {
            _uiState.update { it.copy(errorMessage = "Pilih lagu atau video backsound terlebih dahulu.") }
            return
        }
        if (s.lyrics.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Tempel lirik LRC terlebih dahulu.") }
            return
        }
        stopAudioPlayback()
        val slug = ChoreographyCompiler.sanitizeSlug(
            s.songTitle.ifBlank { media.displayName.substringBeforeLast('.') }
        )
        val choreographyJs = compileCurrentChoreography()
        val effectiveDuration = computeEffectiveDurationSec()
        _uiState.update {
            it.copy(
                activeLivePreview = null,
                activeLocalRender = LocalRenderRequest(
                    slug = slug,
                    songTitle = s.songTitle.ifBlank { "KinetiCode" },
                    mediaUriString = media.uriString,
                    startSec = s.startSec,
                    durationSec = effectiveDuration.coerceAtLeast(3.0),
                    choreographyJs = choreographyJs,
                    fps = s.lookConfig.fps,
                    preferFast720p = s.lookConfig.preferFast720p
                ),
                errorMessage = null,
                statusMessage = null
            )
        }
    }

    fun cancelLocalAndroidRender() {
        _uiState.update {
            it.copy(
                activeLocalRender = null,
                statusMessage = "Render di HP dibatalkan."
            )
        }
    }

    fun onLocalAndroidRenderCompleted(
        savedGalleryUri: String?,
        fileName: String,
        fallbackCachePath: String?,
        onFallbackSaf: (ExtractedArtifactEntry) -> Unit
    ) {
        saveCurrentDraft(status = "RENDERED_ANDROID")
        if (savedGalleryUri != null) {
            val s = _uiState.value
            val summary = ExportSummaryInfo(
                fileName = fileName,
                savedUriString = savedGalleryUri,
                fallbackPath = fallbackCachePath,
                resolutionLabel = if (s.lookConfig.preferFast720p) "720x1280" else "1080x1920",
                fps = s.lookConfig.fps,
                durationSec = computeEffectiveDurationSec(),
                fileSizeBytes = fallbackCachePath?.let { java.io.File(it).takeIf { f -> f.exists() }?.length() } ?: 0L,
                ideThemeName = s.lookConfig.ideTheme.displayName,
                cameraPresetName = s.lookConfig.cameraPreset.label
            )
            _uiState.update {
                it.copy(
                    activeLocalRender = null,
                    lastSavedVideoUri = savedGalleryUri,
                    lastSavedVideoName = fileName,
                    exportSummary = summary,
                    statusMessage = "Selesai! Video tersimpan di Galeri (Movies/KinetiCode/$fileName)."
                )
            }
            refreshRenderedVideos()
        } else if (fallbackCachePath != null) {
            val entry = ExtractedArtifactEntry(
                fileName = fileName,
                sizeBytes = java.io.File(fallbackCachePath).length(),
                cachePath = fallbackCachePath,
                isVideo = true
            )
            _uiState.update {
                it.copy(
                    activeLocalRender = null,
                    statusMessage = "Render HP selesai! Pilih lokasi simpan MP4."
                )
            }
            onFallbackSaf(entry)
        } else {
            _uiState.update { it.copy(activeLocalRender = null) }
        }
    }

    fun onLocalAndroidRenderFailed(message: String) {
        _uiState.update {
            it.copy(
                activeLocalRender = null,
                errorMessage = "Render di HP gagal: $message"
            )
        }
    }

    fun dispatchRenderToGitHubActions(onDispatched: () -> Unit = {}) {
        val s = _uiState.value
        val media = s.media
        if (media == null) {
            _uiState.update { it.copy(errorMessage = "Pilih lagu atau video backsound terlebih dahulu.") }
            return
        }
        if (s.lyrics.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Tempel lirik LRC terlebih dahulu.") }
            return
        }
        if (!s.githubConfig.isComplete) {
            _uiState.update { it.copy(errorMessage = "Hubungkan repository & GitHub PAT Anda dulu di tab GitHub.") }
            return
        }

        val jobId = generateJobId(s.songTitle)
        val slug = ChoreographyCompiler.sanitizeSlug(s.songTitle.ifBlank { media.displayName.substringBeforeLast('.') })
        val choreographyJs = compileCurrentChoreography()
        val effectiveDuration = computeEffectiveDurationSec()
        val jobJson = buildJobMetadataJson(jobId, slug, s)

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Menyiapkan render otomatis...", errorMessage = null, statusMessage = null) }
            val res = githubRepo.dispatchRenderJob(
                context = appContext,
                config = s.githubConfig,
                jobId = jobId,
                slug = slug,
                mediaUri = Uri.parse(media.uriString),
                mediaFileName = media.displayName,
                choreographyJs = choreographyJs,
                jobJson = jobJson,
                startSec = s.startSec,
                durationSec = effectiveDuration,
                fps = s.lookConfig.fps,
                makeTiktokHd = true,
                onProgress = { msg -> _uiState.update { it.copy(busyMessage = msg) } }
            )
            res.onSuccess { msg ->
                saveCurrentDraft(status = "DISPATCHED", jobIdOverride = jobId)
                _uiState.update { it.copy(isBusy = false, busyMessage = "", statusMessage = msg) }
                refreshWorkflowRuns()
                onDispatched()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        errorMessage = err.message ?: "Gagal mengirim render ke GitHub Actions."
                    )
                }
            }
        }
    }

    fun exportLocalZipBundle(targetUri: Uri) {
        val s = _uiState.value
        val jobId = generateJobId(s.songTitle)
        val slug = ChoreographyCompiler.sanitizeSlug(s.songTitle.ifBlank { "kineticode" })
        val choreographyJs = compileCurrentChoreography()
        val jobJson = buildJobMetadataJson(jobId, slug, s)
        val mediaUri = s.media?.uriString?.let { Uri.parse(it) }
        val mediaName = (s.media?.displayName ?: "track.mp3").replace(Regex("[^a-zA-Z0-9._-]"), "_")

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Mengekspor bundle ZIP GitHub Actions...", errorMessage = null) }
            val res = LocalZipExporter.exportBundle(
                context = appContext,
                targetZipUri = targetUri,
                jobId = jobId,
                slug = slug,
                choreographyJs = choreographyJs,
                jobJson = jobJson,
                mediaUri = mediaUri,
                mediaFileName = mediaName
            )
            res.onSuccess { msg ->
                saveCurrentDraft(status = "EXPORTED_ZIP", jobIdOverride = jobId)
                _uiState.update { it.copy(isBusy = false, busyMessage = "", statusMessage = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", errorMessage = err.message ?: "Gagal mengekspor ZIP.") }
            }
        }
    }

    fun refreshWorkflowRuns() {
        val cfg = _uiState.value.githubConfig
        if (!cfg.isComplete) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Memuat status GitHub Actions...", errorMessage = null) }
            val res = githubRepo.fetchWorkflowRuns(cfg)
            res.onSuccess { runs ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", workflowRuns = runs) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", errorMessage = err.message) }
            }
        }
    }

    fun inspectRunArtifacts(run: WorkflowRunItem) {
        val cfg = _uiState.value.githubConfig
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedRunForArtifacts = run,
                    selectedRunArtifacts = emptyList(),
                    isBusy = true,
                    busyMessage = "Memuat artifact render #${run.runNumber}..."
                )
            }
            val res = githubRepo.fetchRunArtifacts(cfg, run.id)
            res.onSuccess { list ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", selectedRunArtifacts = list) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", errorMessage = err.message) }
            }
        }
    }

    fun dismissArtifactsSheet() {
        _uiState.update {
            it.copy(
                selectedRunForArtifacts = null,
                selectedRunArtifacts = emptyList(),
                extractedEntriesByArtifactId = emptyMap()
            )
        }
    }

    fun prepareArtifactDownload(artifact: ArtifactItem) {
        _uiState.update { it.copy(pendingArtifactDownload = artifact) }
    }

    fun downloadPendingArtifactTo(targetUri: Uri) {
        val artifact = _uiState.value.pendingArtifactDownload ?: return
        val cfg = _uiState.value.githubConfig
        _uiState.update { it.copy(pendingArtifactDownload = null) }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Mengunduh ${artifact.name}...") }
            val res = githubRepo.downloadArtifactToUri(
                context = appContext,
                config = cfg,
                archiveDownloadUrl = artifact.archiveDownloadUrl,
                targetUri = targetUri,
                isDirectAsset = artifact.isDirectAsset
            ) { progress ->
                _uiState.update { it.copy(busyMessage = progress) }
            }
            res.onSuccess { msg ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", statusMessage = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", errorMessage = err.message) }
            }
        }
    }

    fun extractArtifactVideos(artifact: ArtifactItem) {
        val cfg = _uiState.value.githubConfig
        viewModelScope.launch {
            val actionLabel = if (artifact.isDirectAsset) "Mengunduh ${artifact.name}..." else "Mengunduh artifact ${artifact.name}..."
            _uiState.update { it.copy(isBusy = true, busyMessage = actionLabel, errorMessage = null) }
            val res = githubRepo.downloadAndExtractArtifact(
                context = appContext,
                config = cfg,
                artifactId = artifact.id,
                archiveDownloadUrl = artifact.archiveDownloadUrl,
                isDirectAsset = artifact.isDirectAsset,
                assetFileName = artifact.name,
                onProgress = { msg -> _uiState.update { it.copy(busyMessage = msg) } }
            )
            res.onSuccess { entries ->
                _uiState.update { state ->
                    state.copy(
                        isBusy = false,
                        busyMessage = "",
                        extractedEntriesByArtifactId = state.extractedEntriesByArtifactId + (artifact.id to entries),
                        statusMessage = if (entries.isEmpty()) {
                            "File hasil render kosong."
                        } else {
                            "${entries.size} file hasil render siap disimpan!"
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", errorMessage = err.message) }
            }
        }
    }

    fun prepareExtractedFileSave(entry: ExtractedArtifactEntry) {
        _uiState.update { it.copy(pendingExtractedFileSave = entry) }
    }

    fun savePendingExtractedFileTo(targetUri: Uri) {
        val entry = _uiState.value.pendingExtractedFileSave ?: return
        _uiState.update { it.copy(pendingExtractedFileSave = null) }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Menyimpan ${entry.fileName}...") }
            val res = githubRepo.copyCachedFileToUri(appContext, entry.cachePath, targetUri)
            res.onSuccess { msg ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        statusMessage = msg,
                        lastSavedVideoUri = if (entry.isVideo) targetUri.toString() else it.lastSavedVideoUri,
                        lastSavedVideoName = if (entry.isVideo) entry.fileName else it.lastSavedVideoName
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", errorMessage = err.message) }
            }
        }
    }

    /**
     * 1-Tap Direct Download from GitHub Actions:
     * Fetches GitHub Release MP4 assets (zero Artifact quota) or legacy ZIP artifacts
     * -> 6-thread parallel Range download -> saves straight to Movies/KinetiCode!
     */
    fun quickDownloadRunVideos(run: WorkflowRunItem) {
        val cfg = _uiState.value.githubConfig
        if (!cfg.isComplete) {
            _uiState.update { it.copy(errorMessage = "Hubungkan GitHub dulu di tab GitHub.") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyMessage = "Mengambil file render #${run.runNumber}...",
                    errorMessage = null
                )
            }
            val artRes = githubRepo.fetchRunArtifacts(cfg, run.id)
            val artifacts = artRes.getOrElse { err ->
                _uiState.update { it.copy(isBusy = false, busyMessage = "", errorMessage = err.message) }
                return@launch
            }
            val directVideoAssets = artifacts.filter { it.isDirectAsset && !it.expired && it.name.endsWith(".mp4", ignoreCase = true) }
            val validArt = artifacts.firstOrNull { !it.expired }
            if (validArt == null) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        errorMessage = "File hasil render belum tersedia atau sudah kedaluwarsa."
                    )
                }
                return@launch
            }

            val entries = mutableListOf<ExtractedArtifactEntry>()
            val extractedMapAdditions = mutableMapOf<Long, List<ExtractedArtifactEntry>>()

            if (directVideoAssets.isNotEmpty()) {
                for (asset in directVideoAssets) {
                    val extRes = githubRepo.downloadAndExtractArtifact(
                        context = appContext,
                        config = cfg,
                        artifactId = asset.id,
                        archiveDownloadUrl = asset.archiveDownloadUrl,
                        isDirectAsset = true,
                        assetFileName = asset.name,
                        onProgress = { msg -> _uiState.update { it.copy(busyMessage = "${asset.name}: $msg") } }
                    )
                    val downloaded = extRes.getOrElse { err ->
                        _uiState.update { it.copy(isBusy = false, busyMessage = "", errorMessage = err.message) }
                        return@launch
                    }
                    entries.addAll(downloaded)
                    extractedMapAdditions[asset.id] = downloaded
                }
            } else {
                val extRes = githubRepo.downloadAndExtractArtifact(
                    context = appContext,
                    config = cfg,
                    artifactId = validArt.id,
                    archiveDownloadUrl = validArt.archiveDownloadUrl,
                    isDirectAsset = validArt.isDirectAsset,
                    assetFileName = validArt.name,
                    onProgress = { msg -> _uiState.update { it.copy(busyMessage = msg) } }
                )
                val downloaded = extRes.getOrElse { err ->
                    _uiState.update { it.copy(isBusy = false, busyMessage = "", errorMessage = err.message) }
                    return@launch
                }
                entries.addAll(downloaded)
                extractedMapAdditions[validArt.id] = downloaded
            }

            val videos = entries.filter { it.isVideo }
            if (videos.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        selectedRunForArtifacts = run,
                        selectedRunArtifacts = artifacts,
                        extractedEntriesByArtifactId = it.extractedEntriesByArtifactId + extractedMapAdditions,
                        statusMessage = "File diekstrak (${entries.size} file), pilih file untuk disimpan."
                    )
                }
                return@launch
            }

            // Try zero-permission MediaStore direct save into Movies/KinetiCode (Android 10+)
            var savedCount = 0
            var primaryUri: Uri? = null
            var primaryName: String? = null
            var fallbackNeeded = false

            for (video in videos) {
                _uiState.update { it.copy(busyMessage = "Menyimpan ${video.fileName} ke Galeri...") }
                val saveRes = githubRepo.saveCachedVideoDirectlyToGallery(appContext, video)
                val uri = saveRes.getOrNull()
                if (uri != null) {
                    savedCount++
                    if (primaryUri == null) {
                        primaryUri = uri
                        primaryName = video.fileName
                    }
                } else {
                    fallbackNeeded = true
                    break
                }
            }

            if (savedCount > 0 && !fallbackNeeded) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        extractedEntriesByArtifactId = it.extractedEntriesByArtifactId + extractedMapAdditions,
                        lastSavedVideoUri = primaryUri?.toString(),
                        lastSavedVideoName = primaryName,
                        statusMessage = "$savedCount video MP4 berhasil diunduh ke Galeri (Movies/KinetiCode)!"
                    )
                }
                viewModelScope.launch {
            settingsStore.watermarkFlow.collect { savedWm ->
                if (savedWm != null) {
                    _uiState.update { it.copy(watermarkText = savedWm) }
                }
            }
        }
        refreshRenderedVideos()
            } else {
                // Android 7-9 fallback: open artifact modal with extracted MP4 buttons ready for SAF CreateDocument
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        selectedRunForArtifacts = run,
                        selectedRunArtifacts = artifacts,
                        extractedEntriesByArtifactId = it.extractedEntriesByArtifactId + extractedMapAdditions,
                        statusMessage = "Video selesai diunduh (6x Turbo)! Ketuk 'Simpan MP4' untuk memilih folder."
                    )
                }
            }
        }
    }

    fun saveVideoDirectToGalleryOrFallback(entry: ExtractedArtifactEntry, onFallbackSaf: (ExtractedArtifactEntry) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Menyimpan ${entry.fileName} ke Galeri...") }
            val res = githubRepo.saveCachedVideoDirectlyToGallery(appContext, entry)
            val uri = res.getOrNull()
            if (uri != null) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        lastSavedVideoUri = uri.toString(),
                        lastSavedVideoName = entry.fileName,
                        statusMessage = "Tersimpan di Galeri: Movies/KinetiCode/${entry.fileName}"
                    )
                }
                viewModelScope.launch {
            settingsStore.watermarkFlow.collect { savedWm ->
                if (savedWm != null) {
                    _uiState.update { it.copy(watermarkText = savedWm) }
                }
            }
        }
        refreshRenderedVideos()
            } else {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
                onFallbackSaf(entry)
            }
        }
    }

    fun checkForAppUpdate(manual: Boolean = true) {
        if (_uiState.value.appUpdate.isChecking || _uiState.value.appUpdate.isDownloading) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    appUpdate = it.appUpdate.copy(
                        isChecking = true,
                        errorMessage = null,
                        statusText = if (manual) "Memeriksa versi terbaru di GitHub..." else it.appUpdate.statusText
                    )
                )
            }
            val cfg = _uiState.value.githubConfig
            githubRepo.checkForAppUpdate(cfg)
                .onSuccess { info ->
                    _uiState.update { state ->
                        val prevPath = state.appUpdate.downloadedApkPath
                        val keepApk = prevPath?.takeIf { File(it).exists() && !info.hasUpdate }
                        state.copy(
                            appUpdate = state.appUpdate.copy(
                                isChecking = false,
                                updateInfo = info,
                                showDialog = info.hasUpdate || manual,
                                downloadedApkPath = if (info.hasUpdate) state.appUpdate.downloadedApkPath?.takeIf { File(it).exists() } else keepApk,
                                errorMessage = null,
                                statusText = if (info.hasUpdate) {
                                    "Tersedia versi baru v${info.latestVersionName} (${info.latestCommitSha.ifBlank { "latest" }})"
                                } else {
                                    "Sudah menggunakan versi terbaru (v${info.currentVersionName})"
                                }
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { state ->
                        state.copy(
                            appUpdate = state.appUpdate.copy(
                                isChecking = false,
                                showDialog = if (manual) true else state.appUpdate.showDialog,
                                errorMessage = if (manual) (err.message ?: "Gagal memeriksa update.") else null,
                                statusText = if (manual) (err.message ?: "Gagal memeriksa update") else state.appUpdate.statusText
                            ),
                            errorMessage = if (manual) (err.message ?: "Gagal memeriksa update.") else state.errorMessage
                        )
                    }
                }
        }
    }

    fun openUpdateDialog() {
        _uiState.update {
            it.copy(appUpdate = it.appUpdate.copy(showDialog = true, errorMessage = null))
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update {
            it.copy(appUpdate = it.appUpdate.copy(showDialog = false))
        }
    }

    fun startAppUpdateDownload() {
        val info = _uiState.value.appUpdate.updateInfo ?: return
        if (_uiState.value.appUpdate.isDownloading) return
        appUpdateDownloadJob?.cancel()
        appUpdateDownloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    appUpdate = it.appUpdate.copy(
                        isDownloading = true,
                        downloadPercent = 0,
                        downloadSpeedText = "",
                        downloadProgressLabel = "Menghubungkan 8x Multi-Thread...",
                        downloadedApkPath = null,
                        errorMessage = null
                    )
                )
            }
            val cfg = _uiState.value.githubConfig
            githubRepo.downloadAppUpdateApk(appContext, cfg, info) { pct, speed, label ->
                _uiState.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            downloadPercent = pct,
                            downloadSpeedText = speed,
                            downloadProgressLabel = label
                        )
                    )
                }
            }.onSuccess { apkFile ->
                _uiState.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            isDownloading = false,
                            downloadPercent = 100,
                            downloadedApkPath = apkFile.absolutePath,
                            downloadProgressLabel = "Siap diinstall (${apkFile.name})",
                            errorMessage = null
                        )
                    )
                }
                installDownloadedUpdate()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            isDownloading = false,
                            errorMessage = err.message ?: "Download update gagal."
                        )
                    )
                }
            }
        }
    }

    fun installDownloadedUpdate() {
        val path = _uiState.value.appUpdate.downloadedApkPath ?: return
        val file = File(path)
        AppUpdateInstaller.installApk(appContext, file)
            .onSuccess { result ->
                if (result == AppUpdateInstaller.InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION) {
                    _uiState.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                errorMessage = "Izinkan 'Install unknown apps' untuk KinetiCode di Pengaturan, lalu ketuk Install APK lagi."
                            )
                        )
                    }
                }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            errorMessage = err.message ?: "Gagal membuka installer APK."
                        )
                    )
                }
            }
    }

    fun readBundledWorkflowYaml(): String {
        return runCatching {
            appContext.assets.open("skill_kit/render-video.yml").bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }

    private fun generateJobId(songTitle: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val slug = ChoreographyCompiler.sanitizeSlug(songTitle).take(16)
        return "${stamp}_$slug"
    }

    private fun buildJobMetadataJson(jobId: String, slug: String, s: StudioUiState): String {
        return JSONObject().apply {
            put("jobId", jobId)
            put("slug", slug)
            put("songTitle", s.songTitle)
            put("artist", s.artistName)
            put("languageSkin", s.languageSkin.name)
            put("fileName", s.fileName)
            put("fnName", s.fnName)
            put("startSec", s.startSec)
            put("durationSec", s.durationSec)
            put("fps", s.lookConfig.fps)
            put("makeTiktokHd", s.lookConfig.makeTiktokHd)
            put("cameraPreset", s.lookConfig.cameraPreset.name)
            put("lyricCount", s.lyrics.size)
        }.toString(2)
    }

    private fun estimateBpmFromPeaks(peaks: List<Float>, totalDurationSec: Double): Pair<Int, String> {
        if (peaks.size < 16 || totalDurationSec <= 3.0) return 112 to "112 BPM · Medium"
        val avg = peaks.average().toFloat()
        val threshold = (avg * 1.18f).coerceAtLeast(0.25f)
        val localMaxIndices = mutableListOf<Int>()
        for (i in 1 until peaks.lastIndex) {
            if (peaks[i] > threshold && peaks[i] >= peaks[i - 1] && peaks[i] >= peaks[i + 1]) {
                if (localMaxIndices.isEmpty() || i - localMaxIndices.last() >= 2) {
                    localMaxIndices.add(i)
                }
            }
        }
        val secPerBar = totalDurationSec / peaks.size.toDouble()
        val rawBpm = if (localMaxIndices.size >= 3) {
            val diffs = localMaxIndices.zipWithNext { a, b -> (b - a) * secPerBar }
            val medianBeatSec = diffs.sorted()[diffs.size / 2].coerceIn(0.28, 1.2)
            var bpm = (60.0 / medianBeatSec).toInt()
            while (bpm < 72) bpm *= 2
            while (bpm > 168) bpm /= 2
            bpm.coerceIn(72, 168)
        } else 112

        val label = when {
            rawBpm < 90 -> "$rawBpm BPM · Slow Chill"
            rawBpm < 118 -> "$rawBpm BPM · Groovy"
            rawBpm < 138 -> "$rawBpm BPM · Upbeat"
            else -> "$rawBpm BPM · Energetic"
        }
        return rawBpm to label
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0

    override fun onCleared() {
        super.onCleared()
        stopAudioPlayback()
    }
}
