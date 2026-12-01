package com.example.ui.components

import android.annotation.SuppressLint
import android.media.MediaPlayer
import android.net.Uri
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.LyricTimestampParser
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
import kotlin.math.max
import kotlin.math.pow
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
 * Renders at crisp 540x960 for silky real-time playback on mobile GPUs before committing to MP4 render.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AndroidLivePreviewDialog(
    request: LivePreviewRequest,
    onDismiss: () -> Unit,
    onStartRenderNow: () -> Unit
) {
    val context = LocalContext.current
    val safeDuration = request.durationSec.coerceAtLeast(3.0)

    var engineReady by remember { mutableStateOf(false) }
    var engineError by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var currentTimeSec by remember { mutableDoubleStateOf(0.0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    // Build instant synthetic beat envelopes so preview opens in < 1 second without blocking on PCM decode!
    val previewEnvelopesJson = remember(safeDuration) {
        buildFastPreviewEnvelopes(safeDuration)
    }

    val jsBridge = remember {
        object {
            @JavascriptInterface
            fun onPreviewReady() {
                engineReady = true
            }

            @JavascriptInterface
            fun onPreviewError(msg: String) {
                engineError = msg.ifBlank { "Gagal memuat preview 3D WebGL2." }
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

    // Start/pause MediaPlayer + drive WebGL2 animation loop smoothly at native display refresh rate!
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
            var lastWallNs = System.nanoTime()
            while (isActive && isPlaying && !isScrubbing) {
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastWallNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                lastWallNs = nowNs

                val nextT = if (mp != null && mp.isPlaying) {
                    ((mp.currentPosition / 1000.0) - request.startSec).coerceAtLeast(0.0)
                } else {
                    currentTimeSec + dt
                }

                if (nextT >= safeDuration - 0.03) {
                    currentTimeSec = 0.0
                    runCatching {
                        mp?.seekTo((request.startSec * 1000.0).toInt())
                    }
                    wv.evaluateJavascript("window.__previewSeek(0.0, true)", null)
                } else {
                    currentTimeSec = nextT
                    wv.evaluateJavascript(
                        String.format(Locale.US, "window.__previewSeek(%.4f, false)", nextT),
                        null
                    )
                }
                delay(16L)
            }
        } else {
            runCatching { if (mp != null && mp.isPlaying) mp.pause() }
            wv.evaluateJavascript(
                String.format(Locale.US, "window.__previewSeek(%.4f, false)", currentTimeSec),
                null
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(22.dp))
                .background(SurfaceElevated)
                .border(1.dp, SyntaxBlue.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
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

            // 9:16 Live WebGL2 Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(OledBlack)
                    .border(1.dp, BorderHairline, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            setBackgroundColor(android.graphics.Color.BLACK)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.mediaPlaybackRequiresUserGesture = false
                            addJavascriptInterface(jsBridge, "AndroidPreviewBridge")
                            webChromeClient = object : WebChromeClient() {
                                override fun onConsoleMessage(msg: ConsoleMessage?): Boolean = true
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    req: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val url = req?.url ?: return null
                                    if (url.host != "preview.kineticode.local") return null
                                    val path = url.path.orEmpty()
                                    val headers = mapOf("Access-Control-Allow-Origin" to "*")
                                    return when (path) {
                                        "", "/", "/index.html" -> WebResourceResponse(
                                            "text/html",
                                            "utf-8",
                                            200,
                                            "OK",
                                            headers,
                                            ByteArrayInputStream(
                                                buildLivePreviewHtml(540, 960).toByteArray(Charsets.UTF_8)
                                            )
                                        )
                                        "/engine.js" -> WebResourceResponse(
                                            "text/javascript",
                                            "utf-8",
                                            200,
                                            "OK",
                                            headers,
                                            ctx.assets.open("skill_kit/engine.js")
                                        )
                                        "/choreography.js" -> WebResourceResponse(
                                            "text/javascript",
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
                            loadUrl("https://preview.kineticode.local/index.html")
                        }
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
            }

            // Playback Timeline & Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceCard)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = LyricTimestampParser.formatTimestamp(currentTimeSec),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = SyntaxBlue
                    )
                    Text(
                        text = LyricTimestampParser.formatTimestamp(safeDuration),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }

                Slider(
                    value = currentTimeSec.toFloat().coerceIn(0f, safeDuration.toFloat()),
                    onValueChange = { v ->
                        isScrubbing = true
                        currentTimeSec = v.toDouble()
                        webViewRef?.evaluateJavascript(
                            String.format(Locale.US, "window.__previewSeek(%.4f, true)", v.toDouble()),
                            null
                        )
                    },
                    onValueChangeFinished = {
                        val targetMs = ((request.startSec + currentTimeSec) * 1000.0).toInt()
                        runCatching { mediaPlayerRef?.seekTo(targetMs) }
                        isScrubbing = false
                    },
                    valueRange = 0f..safeDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = SyntaxBlue,
                        activeTrackColor = SyntaxBlue,
                        inactiveTrackColor = BorderHairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .testTag("live_preview_seekbar")
                )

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
                            onClick = { isPlaying = !isPlaying },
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
                            onClick = {
                                currentTimeSec = 0.0
                                runCatching { mediaPlayerRef?.seekTo((request.startSec * 1000.0).toInt()) }
                                webViewRef?.evaluateJavascript("window.__previewSeek(0.0, true)", null)
                                isPlaying = true
                            },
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

                        if (!request.mediaUriString.isNullOrBlank()) {
                            IconButton(
                                onClick = { isMuted = !isMuted },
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

                    if (!request.mediaUriString.isNullOrBlank()) {
                        Button(
                            onClick = {
                                isPlaying = false
                                onStartRenderNow()
                            },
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
                            Text("Render ${request.targetFps}fps", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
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

private fun buildLivePreviewHtml(width: Int, height: Int): String = """
<!DOCTYPE html>
<html>
<head>
  <meta charset="UTF-8" />
  <style>
    * { margin: 0; padding: 0; box-sizing: border-box; }
    html, body { width: 100%; height: 100%; background: #000000; overflow: hidden; }
    #stage { width: 100vw; height: 100vh; display: block; object-fit: contain; background: #000000; }
  </style>
</head>
<body>
  <canvas id="stage" width="$width" height="$height"></canvas>
  <script type="module">
    import { createTypographyEngine } from './engine.js';

    const canvas = document.getElementById('stage');
    let engine = null;
    let lastT = -1;

    window.addEventListener('error', (ev) => {
      if (window.AndroidPreviewBridge) {
        window.AndroidPreviewBridge.onPreviewError(ev.message || 'JS Error');
      }
    });

    try {
      engine = await createTypographyEngine(canvas);
      canvas.width = $width;
      canvas.height = $height;
      engine.resetState();
      engine.renderAtTime(0);

      window.__previewSeek = (timeSec, forceReset) => {
        if (!engine) return;
        if (forceReset || timeSec < lastT - 0.05) {
          engine.resetState();
        }
        lastT = timeSec;
        engine.renderAtTime(timeSec);
      };

      window.AndroidPreviewBridge.onPreviewReady();
    } catch (err) {
      if (window.AndroidPreviewBridge) {
        window.AndroidPreviewBridge.onPreviewError(String(err?.message || err));
      }
    }
  </script>
</body>
</html>
""".trimIndent()
