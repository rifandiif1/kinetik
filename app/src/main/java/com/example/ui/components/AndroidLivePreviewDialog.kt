package com.example.ui.components

import android.annotation.SuppressLint
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.SyntaxGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin

data class LivePreviewRequest(
    val songTitle: String,
    val mediaUriString: String?,
    val startSec: Double = 0.0,
    val durationSec: Double,
    val choreographyJs: String,
    val targetFps: Int = 120
)

/**
 * Real-time interactive 3D OLED WebGL2 preview modal synced with the user's trimmed audio/video.
 * Features:
 * - Fullscreen Immersive Preview mode (100% pure borderless Reels view on toggle or press-and-hold)
 * - CapCut-style Fine-Scrubbing Ruler Timeline (0.05s precision steps with haptic tick feedback)
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AndroidLivePreviewDialog(
    request: LivePreviewRequest,
    onDismiss: () -> Unit,
    onStartRenderNow: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val safeDuration = request.durationSec.coerceAtLeast(3.0)

    var engineReady by remember { mutableStateOf(false) }
    var engineError by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var isHoldingCleanView by remember { mutableStateOf(false) }
    var currentTimeSec by remember { mutableDoubleStateOf(0.0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    val chromeAlpha by animateFloatAsState(
        targetValue = if (isHoldingCleanView) 0f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "immersive_chrome_alpha"
    )

    val previewEnvelopesJson = remember(safeDuration) {
        buildFastPreviewEnvelopes(safeDuration)
    }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val jsBridge = remember {
        object {
            @JavascriptInterface
            fun onPreviewReady() {
                mainHandler.post {
                    engineReady = true
                }
            }

            @JavascriptInterface
            fun onPreviewError(msg: String) {
                mainHandler.post {
                    engineError = msg.ifBlank { "Gagal memuat preview 3D WebGL2." }
                }
            }
        }
    }

    // Prepare optional MediaPlayer synced to user's trimmed segment
    DisposableEffect(request.mediaUriString, request.startSec) {
        var player: MediaPlayer? = null
        if (!request.mediaUriString.isNullOrBlank()) {
            runCatching {
                player = MediaPlayer().apply {
                    setDataSource(context, Uri.parse(request.mediaUriString))
                    prepare()
                    if (request.startSec > 0.01) {
                        seekTo((request.startSec * 1000.0).toInt())
                    }
                    setOnCompletionListener {
                        isPlaying = false
                        currentTimeSec = 0.0
                        runCatching { seekTo((request.startSec * 1000.0).toInt()) }
                    }
                }
                mediaPlayerRef = player
            }
        }
        onDispose {
            runCatching {
                player?.stop()
                player?.release()
            }
            mediaPlayerRef = null
        }
    }

    // Clean up WebView on dismiss
    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.removeJavascriptInterface("AndroidPreviewBridge")
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    // Sync MediaPlayer volume when mute toggles
    LaunchedEffect(isMuted, mediaPlayerRef) {
        val vol = if (isMuted) 0f else 1f
        runCatching { mediaPlayerRef?.setVolume(vol, vol) }
    }

    val timelineMarkers = remember(request.choreographyJs, safeDuration) {
        parseTimelineMarkers(request.choreographyJs, safeDuration)
    }

    fun seekPreviewExact(targetSec: Double, syncMediaPlayer: Boolean) {
        val clamped = targetSec.coerceIn(0.0, safeDuration)
        currentTimeSec = clamped
        webViewRef?.evaluateJavascript(
            String.format(Locale.US, "window.__previewSeek && window.__previewSeek(%.4f, true)", clamped),
            null
        )
        if (syncMediaPlayer) {
            val targetMs = ((request.startSec + clamped) * 1000.0).toInt()
            runCatching { mediaPlayerRef?.seekTo(targetMs) }
        }
    }

    // Drive native requestAnimationFrame WebGL2 playback loop synced to MediaPlayer
    LaunchedEffect(engineReady, isPlaying, isScrubbing) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!engineReady) return@LaunchedEffect

        val mp = mediaPlayerRef
        if (isPlaying && !isScrubbing) {
            if (mp != null) {
                val targetAudioMs = ((request.startSec + currentTimeSec) * 1000.0).toInt()
                if (abs(mp.currentPosition - targetAudioMs) > 120) {
                    runCatching { mp.seekTo(targetAudioMs) }
                }
                runCatching { if (!mp.isPlaying) mp.start() }
            }
            wv.evaluateJavascript(
                String.format(Locale.US, "window.__previewSetPlaying && window.__previewSetPlaying(true, %.4f)", currentTimeSec),
                null
            )
            var lastWallNs = System.nanoTime()
            while (isActive && isPlaying && !isScrubbing) {
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastWallNs) / 1_000_000_000.0).coerceIn(0.0, 0.12)
                lastWallNs = nowNs

                val nextT = if (mp != null && mp.isPlaying) {
                    ((mp.currentPosition / 1000.0) - request.startSec).coerceAtLeast(0.0)
                } else {
                    currentTimeSec + dt
                }

                if (nextT >= safeDuration - 0.03) {
                    currentTimeSec = 0.0
                    runCatching { mp?.seekTo((request.startSec * 1000.0).toInt()) }
                    wv.evaluateJavascript("window.__previewSeek && window.__previewSeek(0.0, true)", null)
                    wv.evaluateJavascript("window.__previewSetPlaying && window.__previewSetPlaying(true, 0.0)", null)
                } else {
                    currentTimeSec = nextT
                    wv.evaluateJavascript(
                        String.format(Locale.US, "window.__previewSyncClock && window.__previewSyncClock(%.4f)", nextT),
                        null
                    )
                }
                delay(50L)
            }
        } else {
            runCatching { if (mp != null && mp.isPlaying) mp.pause() }
            wv.evaluateJavascript(
                String.format(Locale.US, "window.__previewSetPlaying && window.__previewSetPlaying(false, %.4f)", currentTimeSec),
                null
            )
        }
    }

    // Keep single persistent WebView instance across compact <-> fullscreen transitions
    val webViewContent: @Composable (Modifier) -> Unit = remember {
        movableContentOf { mod ->
            AndroidView(
                modifier = mod,
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        // Keep default LAYER_TYPE_NONE so Chromium presents WebGL2 directly without a black offscreen copy
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        addJavascriptInterface(jsBridge, "AndroidPreviewBridge")
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                                if (msg != null) {
                                    Log.d("KinetiCodePreview", "[${msg.messageLevel()}] ${msg.message()} (${msg.lineNumber()})")
                                    if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR && !engineReady) {
                                        mainHandler.post {
                                            engineError = msg.message()
                                        }
                                    }
                                }
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                req: WebResourceRequest?
                            ): WebResourceResponse? {
                                val url = req?.url ?: return null
                                if (url.host != "preview.kineticode.local") return null
                                val path = url.path.orEmpty()
                                val headers = mapOf(
                                    "Access-Control-Allow-Origin" to "*",
                                    "Cache-Control" to "no-store"
                                )
                                return when (path) {
                                    "", "/", "/index.html" -> WebResourceResponse(
                                        "text/html",
                                        "utf-8",
                                        200,
                                        "OK",
                                        headers,
                                        ByteArrayInputStream(
                                            buildLivePreviewHtml(540, 960, safeDuration).toByteArray(Charsets.UTF_8)
                                        )
                                    )
                                    "/engine.js" -> WebResourceResponse(
                                        "application/javascript",
                                        "utf-8",
                                        200,
                                        "OK",
                                        headers,
                                        ctx.assets.open("skill_kit/engine.js")
                                    )
                                    "/choreography.js" -> WebResourceResponse(
                                        "application/javascript",
                                        "utf-8",
                                        200,
                                        "OK",
                                        headers,
                                        ByteArrayInputStream(request.choreographyJs.toByteArray(Charsets.UTF_8))
                                    )
                                    "/assets/edit_envelopes.json" -> WebResourceResponse(
                                        "application/json",
                                        "utf-8",
                                        200,
                                        "OK",
                                        headers,
                                        ByteArrayInputStream(previewEnvelopesJson.toByteArray(Charsets.UTF_8))
                                    )
                                    "/assets/CascadiaCode.ttf" -> WebResourceResponse(
                                        "font/ttf",
                                        null,
                                        200,
                                        "OK",
                                        headers,
                                        ctx.resources.openRawResource(R.font.jetbrains_mono)
                                    )
                                    else -> null
                                }
                            }
                        }
                        webViewRef = this
                        onResume()
                        loadUrl("https://preview.kineticode.local/index.html")
                    }
                }
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isFullscreen) OledBlack else OledBlack.copy(alpha = 0.86f)),
            contentAlignment = Alignment.Center
        ) {
            if (isFullscreen) {
                // ── FULLSCREEN IMMERSIVE REELS MODE ──
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OledBlack),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("fullscreen_immersive_stage"),
                        contentAlignment = Alignment.Center
                    ) {
                        webViewContent(
                            Modifier
                                .fillMaxSize()
                                .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            isHoldingCleanView = true
                                            tryAwaitRelease()
                                            isHoldingCleanView = false
                                        }
                                    )
                                }
                        )
                    }

                    // Floating translucent top bar (fades out completely while holding screen)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .alpha(chromeAlpha)
                            .background(
                                Brush.verticalGradient(
                                    listOf(OledBlack.copy(alpha = 0.72f), Color.Transparent)
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "IMMERSIVE PREVIEW · TAHAN LAYAR = BERSIH",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = SyntaxEmerald,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = request.songTitle.ifBlank { "KinetiCode Preview" },
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = { isFullscreen = false },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceCard.copy(alpha = 0.82f))
                                    .testTag("exit_fullscreen_preview_button")
                            ) {
                                Icon(Icons.Filled.FullscreenExit, contentDescription = "Keluar layar penuh", tint = SyntaxBlue, modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceCard.copy(alpha = 0.82f))
                                    .testTag("close_live_preview_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Tutup preview", tint = TextPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Floating translucent bottom Fine-Scrubbing Ruler + controls
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .alpha(chromeAlpha)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, OledBlack.copy(alpha = 0.88f))
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InteractiveTimelineMarkerBar(
                            currentSec = currentTimeSec,
                            durationSec = safeDuration,
                            markers = timelineMarkers,
                            onSeekTo = { sec ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                seekPreviewExact(sec, syncMediaPlayer = true)
                            }
                        )
                        FineScrubbingRuler(
                            currentSec = currentTimeSec,
                            durationSec = safeDuration,
                            onScrubStart = { isScrubbing = true },
                            onScrubChange = { sec -> seekPreviewExact(sec, syncMediaPlayer = false) },
                            onScrubEnd = { sec ->
                                seekPreviewExact(sec, syncMediaPlayer = true)
                                isScrubbing = false
                            },
                            onNudgeFrame = { delta ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isPlaying = false
                                seekPreviewExact(currentTimeSec + delta, syncMediaPlayer = true)
                            }
                        )
                        PreviewControlsRow(
                            isPlaying = isPlaying,
                            isMuted = isMuted,
                            hasMedia = !request.mediaUriString.isNullOrBlank(),
                            targetFps = request.targetFps,
                            onTogglePlay = { isPlaying = !isPlaying },
                            onReplay = {
                                seekPreviewExact(0.0, syncMediaPlayer = true)
                                isPlaying = true
                            },
                            onToggleMute = { isMuted = !isMuted },
                            onStartRenderNow = {
                                isPlaying = false
                                onStartRenderNow()
                            }
                        )
                    }
                }
            } else {
                // ── COMPACT MODAL PREVIEW WITH PRESS-HOLD IMMERSIVE & FINE SCRUBBING ──
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, SyntaxBlue.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LIVE PREVIEW 3D OLED",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = SyntaxBlue,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                text = request.songTitle.ifBlank { "KinetiCode Preview" },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(
                                onClick = { isFullscreen = true },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceCard)
                                    .testTag("enter_fullscreen_preview_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fullscreen,
                                    contentDescription = "Mode layar penuh",
                                    tint = SyntaxBlue,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceCard)
                                    .testTag("close_live_preview_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Tutup preview",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // 9:16 Live WebGL2 Viewport (press & hold on overlay for clean borderless view)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .aspectRatio(9f / 16f)
                            .background(OledBlack)
                            .border(
                                width = if (isHoldingCleanView) 0.dp else 1.dp,
                                color = if (isHoldingCleanView) Color.Transparent else BorderHairline
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        webViewContent(Modifier.fillMaxSize())

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            isHoldingCleanView = true
                                            tryAwaitRelease()
                                            isHoldingCleanView = false
                                        }
                                    )
                                }
                        )

                        if (!engineReady && engineError == null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = SyntaxBlue,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = "Memuat 3D Preview...",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        if (engineError != null) {
                            Text(
                                text = engineError.orEmpty(),
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = SyntaxGold,
                                modifier = Modifier.padding(14.dp)
                            )
                        }

                        // Subtle hint pill at bottom of viewport
                        if (engineReady && !isHoldingCleanView) {
                            Text(
                                text = "Tahan layar = tampilan bersih · ⛶ layar penuh",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.sp,
                                color = TextSecondary.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(OledBlack.copy(alpha = 0.62f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Fine-Scrubbing Ruler + Controls
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceCard)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InteractiveTimelineMarkerBar(
                            currentSec = currentTimeSec,
                            durationSec = safeDuration,
                            markers = timelineMarkers,
                            onSeekTo = { sec ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                seekPreviewExact(sec, syncMediaPlayer = true)
                            }
                        )
                        FineScrubbingRuler(
                            currentSec = currentTimeSec,
                            durationSec = safeDuration,
                            onScrubStart = { isScrubbing = true },
                            onScrubChange = { sec -> seekPreviewExact(sec, syncMediaPlayer = false) },
                            onScrubEnd = { sec ->
                                seekPreviewExact(sec, syncMediaPlayer = true)
                                isScrubbing = false
                            },
                            onNudgeFrame = { delta ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isPlaying = false
                                seekPreviewExact(currentTimeSec + delta, syncMediaPlayer = true)
                            }
                        )

                        PreviewControlsRow(
                            isPlaying = isPlaying,
                            isMuted = isMuted,
                            hasMedia = !request.mediaUriString.isNullOrBlank(),
                            targetFps = request.targetFps,
                            onTogglePlay = { isPlaying = !isPlaying },
                            onReplay = {
                                seekPreviewExact(0.0, syncMediaPlayer = true)
                                isPlaying = true
                            },
                            onToggleMute = { isMuted = !isMuted },
                            onStartRenderNow = {
                                isPlaying = false
                                onStartRenderNow()
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * CapCut/VN-style Fine-Scrubbing Ruler Timeline:
 * Horizontal draggable millimeter ruler with 0.05s precision ticks, haptic tick feedback,
 * glowing center playhead needle, and +/-0.05s micro-step buttons.
 */
private data class TimelineMarker(
    val timeSec: Double,
    val color: Color,
    val label: String
)

private fun parseTimelineMarkers(choreoJs: String, durationSec: Double): List<TimelineMarker> {
    val markers = mutableListOf<TimelineMarker>()
    // Lyric/code lines (startT)
    Regex("""startT:\s*([0-9.]+)""").findAll(choreoJs).forEach { m ->
        val t = m.groupValues[1].toDoubleOrNull() ?: return@forEach
        if (t in 0.1..durationSec) {
            markers.add(TimelineMarker(t, Color(0xFF61AFEF), "Lirik"))
        }
    }
    // Impacts / Hero
    Regex("""IMPACT_TIMES\s*=\s*\[(.*?)\]""", RegexOption.DOT_MATCHES_ALL)
        .find(choreoJs)?.groupValues?.getOrNull(1)?.let { block ->
            Regex("""t:\s*([0-9.]+)""").findAll(block).forEach { m ->
                val t = m.groupValues[1].toDoubleOrNull() ?: return@forEach
                markers.add(TimelineMarker(t, Color(0xFFE5C07B), "Beat"))
            }
        }
    // Glitch windows
    Regex("""ERROR_GLITCH_WINDOWS\s*=\s*\[(.*?)\]""", RegexOption.DOT_MATCHES_ALL)
        .find(choreoJs)?.groupValues?.getOrNull(1)?.let { block ->
            Regex("""t0:\s*([0-9.]+)""").findAll(block).forEach { m ->
                val t = m.groupValues[1].toDoubleOrNull() ?: return@forEach
                markers.add(TimelineMarker(t, Color(0xFFFF5370), "Glitch"))
            }
        }
    // Outro start
    Regex("""OUTRO_TERMINAL\s*=\s*\{[^}]*startT:\s*([0-9.]+)""", RegexOption.DOT_MATCHES_ALL)
        .find(choreoJs)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { t ->
            markers.add(TimelineMarker(t, Color(0xFF98C379), "Outro"))
        }
    return markers
}

@Composable
private fun InteractiveTimelineMarkerBar(
    currentSec: Double,
    durationSec: Double,
    markers: List<TimelineMarker>,
    onSeekTo: (Double) -> Unit
) {
    val dur = durationSec.coerceAtLeast(1.0)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TIMELINE 3D",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextMuted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("● Lirik", fontSize = 9.sp, color = Color(0xFF61AFEF))
                Text("● Beat", fontSize = 9.sp, color = Color(0xFFE5C07B))
                Text("● Glitch", fontSize = 9.sp, color = Color(0xFFFF5370))
                Text("● Outro", fontSize = 9.sp, color = Color(0xFF98C379))
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(OledBlack)
                .border(1.dp, BorderHairline, RoundedCornerShape(8.dp))
                .pointerInput(dur) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeekTo(frac * dur)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val progX = ((currentSec / dur).toFloat().coerceIn(0f, 1f)) * w
                drawRect(
                    color = SyntaxBlue.copy(alpha = 0.22f),
                    topLeft = Offset.Zero,
                    size = androidx.compose.ui.geometry.Size(progX, h)
                )
                markers.forEach { mk ->
                    val x = ((mk.timeSec / dur).toFloat().coerceIn(0f, 1f)) * w
                    drawLine(
                        color = mk.color,
                        start = Offset(x, 3f),
                        end = Offset(x, h - 3f),
                        strokeWidth = 3f
                    )
                }
                drawLine(
                    color = Color.White,
                    start = Offset(progX, 0f),
                    end = Offset(progX, h),
                    strokeWidth = 3.5f
                )
            }
        }
    }
}

@Composable
private fun FineScrubbingRuler(
    currentSec: Double,
    durationSec: Double,
    onScrubStart: () -> Unit,
    onScrubChange: (Double) -> Unit,
    onScrubEnd: (Double) -> Unit,
    onNudgeFrame: (Double) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestTime by rememberUpdatedState(currentSec)
    val latestDur by rememberUpdatedState(durationSec)
    val latestOnStart by rememberUpdatedState(onScrubStart)
    val latestOnChange by rememberUpdatedState(onScrubChange)
    val latestOnEnd by rememberUpdatedState(onScrubEnd)

    var lastTickIndex by remember { mutableIntStateOf(-1) }
    var dragAccumTime by remember { mutableDoubleStateOf(currentSec) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Precise centisecond readout + +/-0.05s step nudges
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = { onNudgeFrame(-0.05) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.testTag("preview_step_back_005")
            ) {
                Text("-0.05s", fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = SyntaxBlue)
            }

            Text(
                text = "${formatCentisec(currentSec)} / ${formatCentisec(durationSec)}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = SyntaxGold
            )

            TextButton(
                onClick = { onNudgeFrame(0.05) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.testTag("preview_step_fwd_005")
            ) {
                Text("+0.05s", fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = SyntaxBlue)
            }
        }

        // Scrollable Fine-Scrubbing Ruler Canvas (center playhead fixed, ticks slide smoothly)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(OledBlack)
                .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                .pointerInput(durationSec) {
                    val pxPerSec = 92.dp.toPx()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragAccumTime = latestTime
                            lastTickIndex = (latestTime / 0.05).roundToInt()
                            latestOnStart()
                        },
                        onDragEnd = {
                            val snapped = round(dragAccumTime * 20.0) / 20.0
                            latestOnEnd(snapped.coerceIn(0.0, latestDur))
                        },
                        onDragCancel = {
                            val snapped = round(dragAccumTime * 20.0) / 20.0
                            latestOnEnd(snapped.coerceIn(0.0, latestDur))
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            // Dragging ruler left moves forward in time (natural video editor feel)
                            dragAccumTime = (dragAccumTime - (dragAmount / pxPerSec)).coerceIn(0.0, latestDur)
                            val snapped = (round(dragAccumTime * 20.0) / 20.0).coerceIn(0.0, latestDur)
                            val tickIdx = (snapped / 0.05).roundToInt()
                            if (tickIdx != lastTickIndex) {
                                lastTickIndex = tickIdx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnChange(snapped)
                            }
                        }
                    )
                }
                .testTag("live_preview_fine_ruler")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val centerX = w * 0.5f
                val pxPerSec = 92.dp.toPx()
                val visibleHalfSec = (w * 0.5f) / pxPerSec

                val minTick = max(0, floor((currentSec - visibleHalfSec) / 0.05).toInt())
                val maxTick = ceil((currentSec + visibleHalfSec) / 0.05).toInt()
                    .coerceAtMost((durationSec / 0.05).roundToInt())

                // Progress glow bar to left of playhead inside track bounds
                val startX = centerX + ((0.0 - currentSec) * pxPerSec).toFloat()
                val endX = centerX + ((durationSec - currentSec) * pxPerSec).toFloat()
                drawRect(
                    color = SyntaxBlue.copy(alpha = 0.10f),
                    topLeft = Offset(startX.coerceIn(0f, w), 0f),
                    size = androidx.compose.ui.geometry.Size(
                        (centerX - startX.coerceIn(0f, centerX)).coerceAtLeast(0f),
                        h
                    )
                )

                // Draw tick marks every 0.05s
                for (tick in minTick..maxTick) {
                    val tSec = tick * 0.05
                    val x = centerX + ((tSec - currentSec) * pxPerSec).toFloat()
                    if (x < -4f || x > w + 4f) continue

                    val isMajor1s = tick % 20 == 0
                    val isHalfSec = tick % 10 == 0
                    val isQuarter = tick % 5 == 0

                    val tickH = when {
                        isMajor1s -> h * 0.58f
                        isHalfSec -> h * 0.40f
                        isQuarter -> h * 0.28f
                        else -> h * 0.18f
                    }
                    val tickColor = when {
                        isMajor1s -> SyntaxBlue
                        isHalfSec -> TextSecondary.copy(alpha = 0.75f)
                        else -> TextMuted.copy(alpha = 0.45f)
                    }
                    val strokeW = if (isMajor1s) 2.4f else if (isHalfSec) 1.6f else 1.1f

                    drawLine(
                        color = tickColor,
                        start = Offset(x, h - tickH),
                        end = Offset(x, h),
                        strokeWidth = strokeW
                    )
                }

                // Start & End track boundary markers
                if (startX in 0f..w) {
                    drawLine(
                        color = SyntaxEmerald,
                        start = Offset(startX, 0f),
                        end = Offset(startX, h),
                        strokeWidth = 2.6f
                    )
                }
                if (endX in 0f..w) {
                    drawLine(
                        color = SyntaxGold,
                        start = Offset(endX, 0f),
                        end = Offset(endX, h),
                        strokeWidth = 2.6f
                    )
                }

                // Center fixed glowing white playhead needle
                drawLine(
                    color = Color.White,
                    start = Offset(centerX, 0f),
                    end = Offset(centerX, h),
                    strokeWidth = 3f
                )
                drawCircle(
                    color = SyntaxGold,
                    radius = 5f,
                    center = Offset(centerX, 6f)
                )
            }
        }
    }
}

@Composable
private fun PreviewControlsRow(
    isPlaying: Boolean,
    isMuted: Boolean,
    hasMedia: Boolean,
    targetFps: Int,
    onTogglePlay: () -> Unit,
    onReplay: () -> Unit,
    onToggleMute: () -> Unit,
    onStartRenderNow: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(SyntaxBlue)
                    .testTag("live_preview_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda" else "Putar",
                    tint = OledBlack
                )
            }

            IconButton(
                onClick = onReplay,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(OledBlack)
                    .testTag("live_preview_replay_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay,
                    contentDescription = "Ulang dari awal",
                    tint = SyntaxGold,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (hasMedia) {
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(OledBlack)
                        .testTag("live_preview_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Bunyikan" else "Bisukan",
                        tint = if (isMuted) TextMuted else SyntaxEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (hasMedia) {
            Button(
                onClick = onStartRenderNow,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SyntaxEmerald,
                    contentColor = OledBlack
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("live_preview_render_now_button")
            ) {
                Icon(Icons.Filled.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Render ${targetFps}fps", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

private fun formatCentisec(sec: Double): String {
    val safe = sec.coerceAtLeast(0.0)
    val mins = (safe / 60.0).toInt()
    val rem = safe - mins * 60.0
    return String.format(Locale.US, "%02d:%05.2f", mins, rem)
}

private fun buildFastPreviewEnvelopes(durationSec: Double): String {
    val frames = max(120, (durationSec * 120.0).roundToInt() + 120)
    val kickSb = StringBuilder(frames * 5)
    val vocalSb = StringBuilder(frames * 5)
    val bpm = 112.0
    val beatSec = 60.0 / bpm
    for (i in 0 until frames) {
        val t = i / 120.0
        val phase = (t % beatSec) / beatSec
        val kick = (1.0 - phase).pow(4.0) * 0.65
        val vocal = 0.28 + 0.22 * (0.5 + 0.5 * sin(t * 2.0 * PI * 0.85))
        if (i > 0) {
            kickSb.append(',')
            vocalSb.append(',')
        }
        kickSb.append(String.format(Locale.US, "%.2f", kick))
        vocalSb.append(String.format(Locale.US, "%.2f", vocal))
    }
    return """{"bpm":112.0,"beatPhase":0.02,"kick_120hz":[$kickSb],"vocal_120hz":[$vocalSb]}"""
}

private fun buildLivePreviewHtml(width: Int, height: Int, durationSec: Double): String = """
<!DOCTYPE html>
<html>
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <style>
    * { margin: 0; padding: 0; box-sizing: border-box; }
    html, body { width: 100%; height: 100%; background: #000000; overflow: hidden; }
    #stage { width: 100%; height: 100%; display: block; object-fit: contain; background: #000000; }
  </style>
</head>
<body>
  <canvas id="stage" width="$width" height="$height"></canvas>
  <script type="module">
    import { createTypographyEngine } from './engine.js';

    const canvas = document.getElementById('stage');
    const maxDur = ${String.format(Locale.US, "%.3f", durationSec)};
    let engine = null;
    let isPlaying = true;
    let curT = 0.0;
    let lastRenderedT = -1.0;
    let lastRafMs = 0;
    let needsDraw = true;
    let needsReset = false;

    const reportError = (msg) => {
      if (window.AndroidPreviewBridge) {
        window.AndroidPreviewBridge.onPreviewError(String(msg || 'WebGL2 Preview Error'));
      }
    };

    window.addEventListener('error', (ev) => reportError(ev.message || 'JS Error'));
    window.addEventListener('unhandledrejection', (ev) => reportError(ev.reason?.message || ev.reason || 'Promise Error'));
    canvas.addEventListener('webglcontextlost', (ev) => {
      ev.preventDefault();
      reportError('WebGL2 context terputus di GPU perangkat.');
    });

    function tick(nowMs) {
      requestAnimationFrame(tick);
      if (!engine) return;
      if (lastRafMs === 0) lastRafMs = nowMs;
      const dt = Math.min(0.1, Math.max(0.0, (nowMs - lastRafMs) / 1000.0));
      lastRafMs = nowMs;

      if (isPlaying) {
        curT += dt;
        if (curT >= maxDur - 0.02) {
          curT = 0.0;
          needsReset = true;
        }
        needsDraw = true;
      }

      if (needsDraw) {
        if (needsReset || curT < lastRenderedT - 0.05) {
          engine.resetState();
          needsReset = false;
        }
        // Avoid pitch-black fadeIn frame when paused right at 0.00s
        const drawT = (!isPlaying && curT < 0.02) ? Math.min(0.40, maxDur * 0.15) : curT;
        lastRenderedT = drawT;
        engine.renderAtTime(drawT);
        needsDraw = false;
      }
    }

    try {
      canvas.width = $width;
      canvas.height = $height;
      engine = await createTypographyEngine(canvas);
      engine.resetState();
      // Render initial visible frame immediately inside rAF
      engine.renderAtTime(Math.min(0.35, maxDur * 0.12));

      window.__previewSeek = (timeSec, forceReset) => {
        curT = Math.max(0.0, Math.min(maxDur, Number(timeSec) || 0.0));
        if (forceReset) needsReset = true;
        needsDraw = true;
      };

      window.__previewSetPlaying = (playing, timeSec) => {
        isPlaying = !!playing;
        if (typeof timeSec === 'number' && Number.isFinite(timeSec)) {
          if (Math.abs(timeSec - curT) > 0.14 || !isPlaying) {
            if (timeSec < curT - 0.05) needsReset = true;
            curT = Math.max(0.0, Math.min(maxDur, timeSec));
          }
        }
        lastRafMs = performance.now();
        needsDraw = true;
      };

      window.__previewSyncClock = (timeSec) => {
        const target = Math.max(0.0, Math.min(maxDur, Number(timeSec) || 0.0));
        if (Math.abs(target - curT) > 0.12) {
          if (target < curT - 0.05) needsReset = true;
          curT = target;
          needsDraw = true;
        }
      };

      requestAnimationFrame(tick);
      if (window.AndroidPreviewBridge) {
        window.AndroidPreviewBridge.onPreviewReady();
      }
    } catch (err) {
      reportError(err?.message || err);
    }
  </script>
</body>
</html>
""".trimIndent()
