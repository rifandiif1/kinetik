package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.LyricTimestampParser
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.SyntaxGold
import com.example.ui.theme.TextMuted
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private enum class DragTarget {
    NONE, START_HANDLE, END_HANDLE, PLAYHEAD
}

/**
 * Interactive Audio Waveform Trimmer with real decoded amplitude bars,
 * draggable gold left/right trim handles, and tap/drag playhead scrubbing with haptic feedback.
 */
@Composable
fun WaveformTrimmer(
    peaks: List<Float>,
    isLoadingWaveform: Boolean,
    totalDurationSec: Double,
    startSec: Double,
    endSec: Double,
    playheadSec: Double,
    onTrimRangeChanged: (Double, Double) -> Unit,
    onSeekAudio: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeTotal = totalDurationSec.coerceAtLeast(3.0)
    val minLen = min(3.0, safeTotal)
    val haptic = LocalHapticFeedback.current

    val latestStart by rememberUpdatedState(startSec)
    val latestEnd by rememberUpdatedState(endSec)
    val latestTotal by rememberUpdatedState(safeTotal)
    val latestOnTrim by rememberUpdatedState(onTrimRangeChanged)
    val latestOnSeek by rememberUpdatedState(onSeekAudio)

    var widthPx by remember { mutableIntStateOf(1) }
    var activeTarget by remember { mutableStateOf(DragTarget.NONE) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val displayPeaks = remember(peaks) {
        if (peaks.isNotEmpty()) peaks else List(72) { 0.22f }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceCard)
                .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .pointerInput(safeTotal) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        val tappedSec = frac * latestTotal
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnSeek(tappedSec)
                    }
                }
                .pointerInput(safeTotal) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val w = widthPx.toFloat().coerceAtLeast(1f)
                            val startX = ((latestStart / latestTotal) * w).toFloat()
                            val endX = ((latestEnd / latestTotal) * w).toFloat()
                            val touchSlopPx = 42.dp.toPx()
                            val distStart = abs(offset.x - startX)
                            val distEnd = abs(offset.x - endX)
                            activeTarget = when {
                                distStart <= touchSlopPx && distStart <= distEnd -> DragTarget.START_HANDLE
                                distEnd <= touchSlopPx -> DragTarget.END_HANDLE
                                else -> DragTarget.PLAYHEAD
                            }
                            lastHapticBucket = -1
                        },
                        onDragEnd = { activeTarget = DragTarget.NONE },
                        onDragCancel = { activeTarget = DragTarget.NONE },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val w = widthPx.toFloat().coerceAtLeast(1f)
                            val frac = (change.position.x / w).coerceIn(0f, 1f)
                            val targetSec = frac * latestTotal
                            val bucket = (targetSec * 2.0).toInt()
                            if (bucket != lastHapticBucket) {
                                lastHapticBucket = bucket
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            when (activeTarget) {
                                DragTarget.START_HANDLE -> {
                                    val newStart = targetSec.coerceIn(0.0, max(0.0, latestEnd - minLen))
                                    latestOnTrim(newStart, latestEnd)
                                }
                                DragTarget.END_HANDLE -> {
                                    val newEnd = targetSec.coerceIn(min(latestTotal, latestStart + minLen), latestTotal)
                                    latestOnTrim(latestStart, newEnd)
                                }
                                DragTarget.PLAYHEAD, DragTarget.NONE -> {
                                    latestOnSeek(targetSec)
                                }
                            }
                        }
                    )
                }
                .testTag("waveform_trimmer_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
                val canvasW = size.width
                val canvasH = size.height
                val centerY = canvasH * 0.5f

                val startFrac = (startSec / safeTotal).toFloat().coerceIn(0f, 1f)
                val endFrac = (endSec / safeTotal).toFloat().coerceIn(startFrac, 1f)
                val playFrac = (playheadSec / safeTotal).toFloat().coerceIn(0f, 1f)

                val selStartX = startFrac * canvasW
                val selEndX = endFrac * canvasW
                val playX = playFrac * canvasW

                // Subtle highlighted backdrop inside selected trim window
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            SyntaxGold.copy(alpha = 0.14f),
                            SyntaxBlue.copy(alpha = 0.08f),
                            SyntaxGold.copy(alpha = 0.14f)
                        )
                    ),
                    topLeft = Offset(selStartX, 0f),
                    size = Size((selEndX - selStartX).coerceAtLeast(2f), canvasH),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                // Dimmed masks outside selected window
                if (selStartX > 1f) {
                    drawRect(
                        color = OledBlack.copy(alpha = 0.55f),
                        topLeft = Offset(0f, 0f),
                        size = Size(selStartX, canvasH)
                    )
                }
                if (selEndX < canvasW - 1f) {
                    drawRect(
                        color = OledBlack.copy(alpha = 0.55f),
                        topLeft = Offset(selEndX, 0f),
                        size = Size(canvasW - selEndX, canvasH)
                    )
                }

                // Draw real audio amplitude waveform bars
                val barCount = displayPeaks.size
                val slotW = canvasW / barCount.toFloat()
                val barW = (slotW * 0.62f).coerceIn(2f, 6f)
                for (i in 0 until barCount) {
                    val peak = displayPeaks[i].coerceIn(0.10f, 1f)
                    val bx = i * slotW + (slotW - barW) * 0.5f
                    val barMidFrac = (i + 0.5f) / barCount.toFloat()
                    val inSelection = barMidFrac in startFrac..endFrac
                    val isPlayed = inSelection && barMidFrac <= playFrac

                    val barH = (canvasH * 0.84f * peak).coerceAtLeast(4f)
                    val topY = centerY - barH * 0.5f

                    val barColor = when {
                        isPlayed -> SyntaxEmerald
                        inSelection && peak > 0.72f -> SyntaxGold
                        inSelection -> SyntaxBlue.copy(alpha = 0.88f)
                        else -> TextMuted.copy(alpha = 0.32f)
                    }

                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(bx, topY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f)
                    )
                }

                // Top & bottom trim window rails
                drawLine(
                    color = SyntaxGold.copy(alpha = 0.85f),
                    start = Offset(selStartX, 1.5f),
                    end = Offset(selEndX, 1.5f),
                    strokeWidth = 3f
                )
                drawLine(
                    color = SyntaxGold.copy(alpha = 0.85f),
                    start = Offset(selStartX, canvasH - 1.5f),
                    end = Offset(selEndX, canvasH - 1.5f),
                    strokeWidth = 3f
                )

                // Left & Right draggable gold trim handles
                val handleW = 10f
                val handleH = canvasH
                drawRoundRect(
                    color = SyntaxGold,
                    topLeft = Offset((selStartX - handleW * 0.5f).coerceAtLeast(0f), 0f),
                    size = Size(handleW, handleH),
                    cornerRadius = CornerRadius(5f, 5f)
                )
                // Inner grip notch on left handle
                drawLine(
                    color = OledBlack,
                    start = Offset(selStartX.coerceIn(handleW * 0.5f, canvasW - handleW * 0.5f), centerY - 10f),
                    end = Offset(selStartX.coerceIn(handleW * 0.5f, canvasW - handleW * 0.5f), centerY + 10f),
                    strokeWidth = 2.4f
                )

                drawRoundRect(
                    color = SyntaxGold,
                    topLeft = Offset((selEndX - handleW * 0.5f).coerceAtMost(canvasW - handleW), 0f),
                    size = Size(handleW, handleH),
                    cornerRadius = CornerRadius(5f, 5f)
                )
                drawLine(
                    color = OledBlack,
                    start = Offset(selEndX.coerceIn(handleW * 0.5f, canvasW - handleW * 0.5f), centerY - 10f),
                    end = Offset(selEndX.coerceIn(handleW * 0.5f, canvasW - handleW * 0.5f), centerY + 10f),
                    strokeWidth = 2.4f
                )

                // Crisp live playback needle
                drawLine(
                    color = Color.White,
                    start = Offset(playX, 0f),
                    end = Offset(playX, canvasH),
                    strokeWidth = 2.6f
                )
                drawCircle(
                    color = SyntaxEmerald,
                    radius = 5.5f,
                    center = Offset(playX, 6f)
                )
            }

            if (isLoadingWaveform) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(8.dp))
                        .background(OledBlack.copy(alpha = 0.80f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        color = SyntaxGold,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Membaca gelombang audio...",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = SyntaxGold
                    )
                }
            }
        }

        // Compact waveform time ruler legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "00:00",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                color = TextMuted
            )
            Text(
                text = "Geser batas kuning untuk potong · Ketuk gelombang untuk geser putar",
                fontSize = 9.5.sp,
                color = TextMuted
            )
            Text(
                text = LyricTimestampParser.formatTimestamp(safeTotal),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                color = TextMuted
            )
        }
    }
}
