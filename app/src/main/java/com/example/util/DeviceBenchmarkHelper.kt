package com.example.util

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import com.example.data.model.DeviceBenchmarkResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DeviceBenchmarkHelper {

    suspend fun runBenchmark(context: Context): DeviceBenchmarkResult = withContext(Dispatchers.Default) {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = (memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)).coerceAtLeast(1.0)

        var hwEncoder = "Software / Default"
        var maxHeight = 1280
        var maxFrameRate1080 = 60

        runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            for (info in list.codecInfos) {
                if (!info.isEncoder) continue
                if (!info.supportedTypes.any { it.equals("video/avc", ignoreCase = true) }) continue
                val isHardware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.contains("OMX.google", ignoreCase = true) &&
                        !info.name.contains("c2.android", ignoreCase = true)
                }
                if (isHardware) {
                    hwEncoder = info.name
                    val caps = info.getCapabilitiesForType("video/avc")?.videoCapabilities
                    if (caps != null) {
                        maxHeight = caps.supportedHeights.upper
                        val fr = runCatching { caps.getSupportedFrameRatesFor(1080, 1920).upper }.getOrNull()
                            ?: runCatching { caps.getSupportedFrameRatesFor(1920, 1080).upper }.getOrNull()
                            ?: 60.0
                        maxFrameRate1080 = fr.toInt()
                    }
                    break
                }
            }
        }

        // Quick 50ms CPU/math micro-benchmark
        val t0 = System.nanoTime()
        var acc = 0.0
        for (i in 1..250_000) {
            acc += kotlin.math.sin(i * 0.001) * kotlin.math.cos(i * 0.002)
        }
        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000.0).coerceAtLeast(1.0)
        if (acc == Double.NaN) acc = 0.0

        val cpuScore = ((40.0 / elapsedMs) * 35.0).toInt().coerceIn(10, 40)
        val ramScore = ((totalRamGb / 8.0) * 25.0).toInt().coerceIn(5, 25)
        val codecScore = when {
            maxFrameRate1080 >= 120 && maxHeight >= 1920 -> 35
            maxHeight >= 1920 -> 25
            else -> 12
        }
        val score = (cpuScore + ramScore + codecScore).coerceIn(20, 100)
        val supports1080p120 = score >= 75 && maxFrameRate1080 >= 90 && totalRamGb >= 5.5

        val (tier, recFps, rec720p) = when {
            supports1080p120 -> Triple("Flagship 120 FPS", 120, false)
            score >= 52 -> Triple("Mid-Range 60 FPS HD", 60, false)
            else -> Triple("Hemat Daya 720p 60 FPS", 60, true)
        }

        val summary = buildString {
            append("Skor $score/100 ($tier) · $cores Core · ")
            append(String.format(java.util.Locale.US, "%.1f GB RAM", totalRamGb))
            append(" · Encoder: ${hwEncoder.take(26)}")
        }

        DeviceBenchmarkResult(
            score = score,
            tierLabel = tier,
            recommendedFps = recFps,
            recommended720p = rec720p,
            hardwareEncoderName = hwEncoder,
            supports1080p120 = supports1080p120,
            summary = summary
        )
    }
}
