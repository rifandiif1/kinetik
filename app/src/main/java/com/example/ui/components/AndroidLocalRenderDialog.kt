package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    var detailText by remember { mutableStateOf("Mohon jangan tutup layar saat render berjalan.") }
    var progress by remember { mutableFloatStateOf(0f) }

    // Keep screen awake during on-device GPU render
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val engineReadyDeferred = remember { CompletableDeferred<Double>() }
    val frameChannel = remember { Channel<ByteArray>(capacity = 4) }
    val cancelledFlag = remember { AtomicBoolean(false) }

    var syncedChoreography by remember { mutableStateOf(request.choreographyJs) }
    var envelopesJson by remember { mutableStateOf("{}") }
    var renderWidth by remember { mutableStateOf(if (request.preferFast720p) 720 else 1080) }
    var renderHeight by remember { mutableStateOf(if (request.preferFast720p) 1280 else 1920) }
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

            // 2. Start Turbo Hardware H.264 MediaCodec encoder (120fps / 60fps + GPU lockHardwareCanvas)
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

            // 3. Load WebGL2 3D VS Code engine in live WebView
            phaseText = "Memuat engine 3D OLED WebGL2..."
            detailText = "${renderWidth}×${renderHeight} @ ${actualFps}fps · BPM ${audioResult.bpm.roundToInt()}"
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

            // 4. Pipelined Turbo Render: JS WebGL2 GPU produces frames continuously while MediaCodec encodes in parallel!
            val totalFrames = (request.durationSec * actualFps).roundToInt().coerceAtLeast(actualFps * 3)
            val startWallMs = System.currentTimeMillis()
            phaseText = "Render Turbo GPU ${actualFps}fps..."

            withContext(Dispatchers.Main) {
                wv.evaluateJavascript(
                    "window.__startFastRender($totalFrames, $actualFps)",
                    null
                )
            }

            var encodedCount = 0
            withContext(Dispatchers.Default) {
                for (jpegBytes in frameChannel) {
                    if (!isActive || cancelledFlag.get()) {
                        throw CancellationException("Render dibatalkan.")
                    }
                    enc.encodeJpegFrame(jpegBytes)
                    encodedCount++

                    if (encodedCount == 1 || encodedCount % 8 == 0 || encodedCount == totalFrames) {
                        val elapsedSec = max(0.1, (System.currentTimeMillis() - startWallMs) / 1000.0)
                        val renderFps = encodedCount / elapsedSec
                        val remainSec = ((totalFrames - encodedCount) / max(0.5, renderFps)).roundToInt()
                        val p = encodedCount.toFloat() / totalFrames.toFloat()
                        val pct = (p * 100f).roundToInt().coerceIn(0, 100)
                        withContext(Dispatchers.Main) {
                            progress = p
                            phaseText = "Render Turbo ${actualFps}fps: $pct% ($encodedCount/$totalFrames)"
                            detailText = String.format(
                                Locale.US,
                                "%.1f fps · sisa ~%ds · %dx%d",
                                renderFps,
                                remainSec,
                                renderWidth,
                                renderHeight
                            )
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
            detailText = "Menyusun MP4 ${actualFps}fps dengan sinkronisasi audio penuh"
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

            // 6. Save directly to Gallery (Movies/KinetiCode/) on Android 10+, or pass cache path for SAF fallback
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
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(22.dp))
                .background(SurfaceElevated)
                .border(1.dp, SyntaxBlue.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Memory, contentDescription = null, tint = SyntaxEmerald, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "RENDER TURBO GPU (${request.fps} FPS)",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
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
            }

            // Live 9:16 WebGL2 GPU Preview Viewport
            Box(
                modifier = Modifier
                    .width(176.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(OledBlack)
                    .border(1.dp, BorderHairline, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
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
                } else {
                    Text(
                        text = "Menyiapkan GPU...",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
            }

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
                    text = detailText,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = TextSecondary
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
