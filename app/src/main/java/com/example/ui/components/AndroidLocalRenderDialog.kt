package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.view.View
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.remote.MultiConnectionTransfer
import com.example.domain.AndroidAudioProcessor
import com.example.domain.AndroidVideoEncoder
import com.example.service.RenderForegroundService
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxCrimson
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.SyntaxGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

data class LocalRenderRequest(
    val slug: String,
    val songTitle: String,
    val mediaUriString: String,
    val startSec: Double = 0.0,
    val durationSec: Double,
    val choreographyJs: String,
    val fps: Int = 120,
    val preferFast720p: Boolean = false
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AndroidLocalRenderDialog(
    request: LocalRenderRequest,
    onDismissCancelled: () -> Unit,
    onCompleted: (savedGalleryUri: String?, fileName: String, fallbackCachePath: String?) -> Unit,
    onFailed: (String) -> Unit
) {
    val context = LocalContext.current
    var phaseText by remember { mutableStateOf("Menyiapkan audio & encoder GPU HP...") }
    var progress by remember { mutableFloatStateOf(0f) }

    // Live Render Telemetry state
    var liveFps by remember { mutableFloatStateOf(0f) }
    var peakFps by remember { mutableFloatStateOf(0f) }
    var etaSec by remember { mutableIntStateOf(-1) }
    var encodedFrameCount by remember { mutableIntStateOf(0) }
    var totalFrameCount by remember { mutableIntStateOf(0) }
    var fpsHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var liveFrameThumb by remember { mutableStateOf<ImageBitmap?>(null) }

    // Keep screen awake & run Foreground Service notification during on-device GPU render
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        RenderForegroundService.start(context, "Render: ${request.songTitle}")
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            RenderForegroundService.stop(context)
        }
    }

    LaunchedEffect((progress * 100).roundToInt(), phaseText) {
        val pct = (progress * 100f).roundToInt().coerceIn(0, 100)
        val fpsLabel = if (liveFps > 0.1f) String.format(Locale.US, " · %.1f fps", liveFps) else ""
        RenderForegroundService.update(context, "Render: ${request.songTitle}", pct, "$phaseText$fpsLabel")
    }

    val engineReadyDeferred = remember { CompletableDeferred<Double>() }
    val frameChannel = remember { Channel<ByteArray>(capacity = 4) }
    val cancelledFlag = remember { AtomicBoolean(false) }

    var syncedChoreography by remember { mutableStateOf(request.choreographyJs) }
    var envelopesJson by remember { mutableStateOf("{}") }
    var renderWidth by remember { mutableIntStateOf(if (request.preferFast720p) 720 else 1080) }
    var renderHeight by remember { mutableIntStateOf(if (request.preferFast720p) 1280 else 1920) }
    var actualOutputFps by remember { mutableIntStateOf(request.fps) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var readyToLoadWebView by remember { mutableStateOf(false) }

    val jsBridge = remember {
        object {
            @JavascriptInterface
            fun onEngineReady(durationSec: Double) {
                engineReadyDeferred.complete(durationSec)
            }

            @JavascriptInterface
            fun onEngineError(message: String) {
                val err = IllegalStateException(message.ifBlank { "WebGL2 engine gagal dimulai di HP." })
                if (!engineReadyDeferred.isCompleted) {
                    engineReadyDeferred.completeExceptionally(err)
                }
                frameChannel.close(err)
            }

            @JavascriptInterface
            fun onFrameData(frameIdx: Int, base64Jpeg: String): Boolean {
                if (cancelledFlag.get()) return false
                return try {
                    val bytes = Base64.decode(base64Jpeg, Base64.DEFAULT)
                    runBlocking { frameChannel.send(bytes) }
                    !cancelledFlag.get()
                } catch (_: Throwable) {
                    false
                }
            }

            @JavascriptInterface
            fun onAllFramesSent() {
                frameChannel.close()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cancelledFlag.set(true)
            frameChannel.close(CancellationException("Dialog ditutup."))
            webViewRef?.let { wv ->
                runCatching {
                    wv.evaluateJavascript("window.__cancelRender = true;", null)
                    wv.stopLoading()
                    wv.removeJavascriptInterface("AndroidRenderBridge")
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    LaunchedEffect(request) {
        val workDir = File(context.cacheDir, "android_local_render").apply { mkdirs() }
        val videoOnlyFile = File(workDir, "video_only.mp4")
        val finalMp4File = File(workDir, "${request.slug}_kineticode_${request.fps}fps.mp4")
        var encoder: AndroidVideoEncoder? = null

        try {
            // 1. Analyze audio beats & prepare AAC stream
            phaseText = "Analisa audio & beat..."
            val audioResult = AndroidAudioProcessor.prepareAudioAndEnvelopes(
                context = context,
                mediaUri = Uri.parse(request.mediaUriString),
                durationSec = request.durationSec,
                cacheDir = workDir,
                startSec = request.startSec,
                onProgress = { msg -> phaseText = msg }
            )
            envelopesJson = audioResult.envelopesJson
            syncedChoreography = request.choreographyJs
                .replace(Regex("""bpm:\s*[0-9.]+"""), "bpm: ${String.format(Locale.US, "%.2f", audioResult.bpm)}")
                .replace(Regex("""beatPhase:\s*[0-9.]+"""), "beatPhase: ${String.format(Locale.US, "%.4f", audioResult.beatPhase)}")

            // 2. Start Turbo Hardware H.264 MediaCodec encoder
            phaseText = "Menyiapkan encoder H.264 (${request.fps}fps)..."
            val enc = AndroidVideoEncoder(
                outputVideoOnlyFile = videoOnlyFile,
                fps = request.fps,
                preferredFast720p = request.preferFast720p
            )
            withContext(Dispatchers.IO) { enc.start() }
            encoder = enc
            renderWidth = enc.actualWidth
            renderHeight = enc.actualHeight
            val actualFps = enc.actualFps
            actualOutputFps = actualFps

            // 3. Load WebGL2 3D VS Code engine in live WebView
            phaseText = "Memuat engine 3D OLED WebGL2..."
            readyToLoadWebView = true

            var waitTries = 0
            while (webViewRef == null && waitTries < 80) {
                kotlinx.coroutines.delay(50)
                waitTries++
            }
            val wv = webViewRef ?: error("WebView preview gagal dimuat.")
            withContext(Dispatchers.Main) {
                wv.loadUrl("https://studio.kineticode.local/index.html")
            }

            withTimeout(30_000L) {
                engineReadyDeferred.await()
            }

            // 4. Pipelined Turbo Render + Live Telemetry Sampling
            val totalFrames = (request.durationSec * actualFps).roundToInt().coerceAtLeast(actualFps * 3)
            totalFrameCount = totalFrames
            val startWallMs = System.currentTimeMillis()
            var lastSampleWallMs = startWallMs
            var lastSampleCount = 0
            var emaFps = 0.0
            val historyBuf = ArrayDeque<Float>(36)
            phaseText = "Render Turbo GPU ${actualFps}fps..."

            withContext(Dispatchers.Main) {
                wv.evaluateJavascript(
                    "window.__startFastRender($totalFrames, $actualFps)",
                    null
                )
            }

            var encodedCount = 0
            val thumbOpts = BitmapFactory.Options().apply { inSampleSize = 4 }
            withContext(Dispatchers.Default) {
                for (jpegBytes in frameChannel) {
                    if (!isActive || cancelledFlag.get()) {
                        throw CancellationException("Render dibatalkan.")
                    }
                    enc.encodeJpegFrame(jpegBytes)
                    encodedCount++

                    if (encodedCount == 1 || encodedCount % 8 == 0 || encodedCount == totalFrames) {
                        val nowMs = System.currentTimeMillis()
                        val deltaFrames = encodedCount - lastSampleCount
                        val deltaSec = max(0.05, (nowMs - lastSampleWallMs) / 1000.0)
                        val instantFps = deltaFrames / deltaSec
                        val avgFps = encodedCount / max(0.1, (nowMs - startWallMs) / 1000.0)
                        emaFps = if (emaFps <= 0.01) instantFps else (emaFps * 0.65 + instantFps * 0.35)
                        lastSampleWallMs = nowMs
                        lastSampleCount = encodedCount

                        val effectiveFps = (emaFps * 0.55 + avgFps * 0.45).coerceAtLeast(0.5)
                        val remainSec = ((totalFrames - encodedCount) / effectiveFps).roundToInt().coerceAtLeast(0)
                        val p = encodedCount.toFloat() / totalFrames.toFloat()
                        val pct = (p * 100f).roundToInt().coerceIn(0, 100)

                        historyBuf.addLast(emaFps.toFloat())
                        while (historyBuf.size > 32) historyBuf.removeFirst()
                        val historySnapshot = historyBuf.toList()

                        // Decode lightweight 1/4-res live mini thumbnail every ~16 frames
                        val newThumb = if (encodedCount == 1 || encodedCount % 16 == 0 || encodedCount == totalFrames) {
                            runCatching {
                                BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, thumbOpts)?.asImageBitmap()
                            }.getOrNull()
                        } else null

                        withContext(Dispatchers.Main) {
                            progress = p
                            encodedFrameCount = encodedCount
                            liveFps = emaFps.toFloat()
                            if (emaFps.toFloat() > peakFps) peakFps = emaFps.toFloat()
                            etaSec = remainSec
                            fpsHistory = historySnapshot
                            if (newThumb != null) liveFrameThumb = newThumb
                            phaseText = "Render Turbo ${actualFps}fps · $pct%"
                        }
                    }
                }
            }

            if (cancelledFlag.get()) throw CancellationException("Render dibatalkan.")
            if (encodedCount < totalFrames) {
                error("Render terhenti di frame $encodedCount/$totalFrames.")
            }

            // 5. Finalize H.264 & mux with original AAC audio
            phaseText = "Menggabungkan video & audio..."
            withContext(Dispatchers.IO) {
                enc.finish()
                encoder = null
                AndroidVideoEncoder.muxVideoAndAudio(
                    context = context,
                    videoOnlyFile = videoOnlyFile,
                    audioResult = audioResult,
                    outputFinalMp4 = finalMp4File,
                    durationSec = request.durationSec,
                    startSec = request.startSec
                )
                videoOnlyFile.delete()
                audioResult.aacFile?.delete()
            }

            // 6. Save directly to Gallery (Movies/KinetiCode/)
            phaseText = "Menyimpan ke Galeri (Movies/KinetiCode)..."
            val outName = "${request.slug}_kineticode_${actualFps}fps.mp4"
            val galleryUri = withContext(Dispatchers.IO) {
                MultiConnectionTransfer.saveVideoToMediaStore(context, finalMp4File, outName)
            }

            if (galleryUri != null) {
                runCatching { finalMp4File.delete() }
                onCompleted(galleryUri.toString(), outName, null)
            } else {
                onCompleted(null, outName, finalMp4File.absolutePath)
            }
        } catch (ce: CancellationException) {
            cancelledFlag.set(true)
            frameChannel.close(ce)
            encoder?.release()
            runCatching { videoOnlyFile.delete() }
            onDismissCancelled()
        } catch (e: Throwable) {
            cancelledFlag.set(true)
            frameChannel.close(e)
            encoder?.release()
            runCatching { videoOnlyFile.delete() }
            onFailed(e.message ?: "Gagal merender video di HP.")
        }
    }

    Dialog(
        onDismissRequest = { /* Keep modal locked until finished or user explicitly taps Cancel */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Memory, contentDescription = null, tint = SyntaxEmerald, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE RENDER TELEMETRY (${actualOutputFps} FPS)",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = SyntaxEmerald,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = request.songTitle.ifBlank { "KinetiCode Video" },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1
                    )
                }
                Text(
                    text = "${renderWidth}×${renderHeight}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = SyntaxGold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SyntaxGold.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }

            // Hidden/compact offscreen WebGL2 renderer host (1dp visible to keep GPU surface active)
            Box(modifier = Modifier.size(1.dp)) {
                if (readyToLoadWebView) {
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
                                addJavascriptInterface(jsBridge, "AndroidRenderBridge")
                                webChromeClient = object : WebChromeClient() {
                                    override fun onConsoleMessage(msg: ConsoleMessage?): Boolean = true
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        req: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        val url = req?.url ?: return null
                                        if (url.host != "studio.kineticode.local") return null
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
                                                    buildAndroidRenderHtml(renderWidth, renderHeight).toByteArray(Charsets.UTF_8)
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
                                                ByteArrayInputStream(syncedChoreography.toByteArray(Charsets.UTF_8))
                                            )
                                            "/assets/edit_envelopes.json" -> WebResourceResponse(
                                                "application/json",
                                                "utf-8",
                                                200,
                                                "OK",
                                                headers,
                                                ByteArrayInputStream(envelopesJson.toByteArray(Charsets.UTF_8))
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
                            }
                        }
                    )
                }
            }

            // ── LIVE RENDER TELEMETRY CARD (Mini Frame Preview + FPS Sparkline + ETA Stats) ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(OledBlack)
                    .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Live Mini 9:16 Rendered Frame Thumbnail
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceCard)
                        .border(1.dp, SyntaxEmerald.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .testTag("telemetry_live_frame_thumb"),
                    contentAlignment = Alignment.Center
                ) {
                    val thumb = liveFrameThumb
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = "Pratinjau frame yang sedang dirender",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = "GPU\nINIT",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = TextMuted
                        )
                    }
                    // LIVE indicator pill
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(OledBlack.copy(alpha = 0.78f))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(SyntaxEmerald)
                        )
                        Text(
                            text = "LIVE",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = SyntaxEmerald
                        )
                    }
                }

                // Right Telemetry Column: Stats Grid + Real-Time FPS Sparkline Graph
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TelemetryStatChip(
                            label = "KECEPATAN",
                            value = if (liveFps > 0f) String.format(Locale.US, "%.1f fps", liveFps) else "-- fps",
                            accent = SyntaxEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryStatChip(
                            label = "EST. SISA",
                            value = formatEta(etaSec),
                            accent = SyntaxGold,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TelemetryStatChip(
                            label = "FRAME",
                            value = if (totalFrameCount > 0) "$encodedFrameCount/$totalFrameCount" else "0/0",
                            accent = SyntaxBlue,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryStatChip(
                            label = "PUNCAK",
                            value = if (peakFps > 0f) String.format(Locale.US, "%.1f fps", peakFps) else "--",
                            accent = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Mini Real-Time FPS Sparkline Chart
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceCard)
                            .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "GRAFIK KECEPATAN RENDER",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 8.5.sp,
                                color = TextMuted,
                                letterSpacing = 0.6.sp
                            )
                            Text(
                                text = "${(progress * 100f).roundToInt().coerceIn(0, 100)}%",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = SyntaxEmerald
                            )
                        }
                        FpsSparklineChart(
                            samples = fpsHistory,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("telemetry_fps_sparkline")
                        )
                    }
                }
            }

            // Progress Bar & Phase Status
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceCard)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = phaseText,
                    style = MaterialTheme.typography.titleSmall,
                    color = SyntaxGold
                )
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = SyntaxEmerald,
                    trackColor = BorderHairline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Text(
                    text = "Layar tetap menyala otomatis selama render berjalan.",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = TextMuted
                )
            }

            OutlinedButton(
                onClick = {
                    cancelledFlag.set(true)
                    webViewRef?.evaluateJavascript("window.__cancelRender = true;", null)
                    frameChannel.close(CancellationException("Dibatalkan oleh pengguna."))
                    onDismissCancelled()
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SyntaxCrimson),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cancel_local_render_button")
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Batalkan Render", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TelemetryStatChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(SurfaceCard)
            .border(1.dp, BorderHairline, RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.sp,
            color = TextMuted,
            letterSpacing = 0.5.sp
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun FpsSparklineChart(
    samples: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Subtle horizontal guide lines
        drawLine(
            color = BorderHairline.copy(alpha = 0.6f),
            start = Offset(0f, h * 0.5f),
            end = Offset(w, h * 0.5f),
            strokeWidth = 1f
        )

        if (samples.size < 2) return@Canvas

        val maxVal = (samples.maxOrNull() ?: 10f).coerceAtLeast(10f) * 1.15f
        val stepX = w / (samples.size - 1).coerceAtLeast(1).toFloat()

        val linePath = Path()
        val fillPath = Path()
        samples.forEachIndexed { idx, v ->
            val x = idx * stepX
            val norm = (v / maxVal).coerceIn(0f, 1f)
            val y = h - (norm * (h - 6f)) - 3f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(SyntaxEmerald.copy(alpha = 0.34f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = SyntaxEmerald,
            style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Glowing dot on newest point
        val lastNorm = (samples.last() / maxVal).coerceIn(0f, 1f)
        val lastY = h - (lastNorm * (h - 6f)) - 3f
        drawCircle(
            color = SyntaxEmerald.copy(alpha = 0.35f),
            radius = 7f,
            center = Offset(w, lastY)
        )
        drawCircle(
            color = Color.White,
            radius = 3.2f,
            center = Offset(w, lastY)
        )
    }
}

private fun formatEta(seconds: Int): String {
    if (seconds < 0) return "--:--"
    val m = seconds / 60
    val s = seconds % 60
    return if (m > 0) String.format(Locale.US, "%dm %02ds", m, s)
    else "${s}s"
}

private fun buildAndroidRenderHtml(width: Int, height: Int): String = """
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
    window.__cancelRender = false;

    window.addEventListener('error', (ev) => {
      if (window.AndroidRenderBridge) {
        window.AndroidRenderBridge.onEngineError(ev.message || 'JS Error');
      }
    });

    try {
      engine = await createTypographyEngine(canvas);
      canvas.width = $width;
      canvas.height = $height;
      engine.resetState();
      engine.renderAtTime(0);

      // Zero-IPC pipelined render loop: yields every 3 frames so UI stays responsive while GPU + MediaCodec run in parallel
      window.__startFastRender = (totalFrames, fps) => {
        let frame = 0;
        const invFps = 1.0 / fps;
        const stepBatch = () => {
          try {
            const batchEnd = Math.min(totalFrames, frame + 3);
            while (frame < batchEnd) {
              if (window.__cancelRender) return;
              engine.renderAtTime(frame * invFps);
              const url = canvas.toDataURL('image/jpeg', 0.88);
              const b64 = url.slice(url.indexOf(',') + 1);
              const keepGoing = window.AndroidRenderBridge.onFrameData(frame, b64);
              if (!keepGoing) return;
              frame++;
            }
            if (frame < totalFrames && !window.__cancelRender) {
              setTimeout(stepBatch, 0);
            } else if (!window.__cancelRender) {
              window.AndroidRenderBridge.onAllFramesSent();
            }
          } catch (err) {
            window.AndroidRenderBridge.onEngineError(String(err?.message || err));
          }
        };
        setTimeout(stepBatch, 0);
      };

      window.AndroidRenderBridge.onEngineReady(Number(engine.meta?.duration || 30));
    } catch (err) {
      if (window.AndroidRenderBridge) {
        window.AndroidRenderBridge.onEngineError(String(err?.message || err));
      }
    }
  </script>
</body>
</html>
""".trimIndent()

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
