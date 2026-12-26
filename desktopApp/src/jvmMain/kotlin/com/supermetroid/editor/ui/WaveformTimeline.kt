package com.supermetroid.editor.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Microseconds keep even a single BRR block visible at the native preview rate. */
internal fun waveformDurationUs(samples: Int, rate: Int): Long =
    (samples * 1_000_000L + rate / 2) / rate

internal fun waveformTimeLabel(timeUs: Long, durationUs: Long, precise: Boolean = false): String {
    val short = durationUs < 1_000_000L
    val value = if (short) timeUs else (timeUs + 500) / 1000
    val whole = value / 1000
    val fraction = (value % 1000).toString().padStart(3, '0')
    val decimals = if (precise) fraction else fraction.trimEnd('0')
    val suffix = if (decimals.isEmpty()) "" else ".$decimals"
    if (short) return "$whole$suffix ms"
    return "${whole / 60}:${(whole % 60).toString().padStart(2, '0')}$suffix"
}

/** Use round subdivisions for samples, then familiar second and minute intervals for songs. */
private fun waveformTickStepUs(minimum: Long): Long {
    if (minimum in 1_000_000L..60_000_000L) {
        return listOf(1, 2, 5, 10, 15, 30, 60).first { it * 1_000_000L >= minimum } * 1_000_000L
    }
    var unit = if (minimum > 60_000_000L) 60_000_000L else 1L
    while (unit * 10 < minimum) unit *= 10
    return listOf(1, 2, 5, 10).first { it * unit >= minimum } * unit
}

@Composable
internal fun WaveformTimeline(
    bitmap: ImageBitmap,
    durationUs: Long,
    state: SoundEditorState,
    modifier: Modifier = Modifier,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val spacing = with(LocalDensity.current) { maxOf(56.dp.toPx(), font.detail.toPx() * 6.5f) }
        val step = waveformTickStepUs((durationUs * spacing.toDouble() / width.coerceAtLeast(1)).roundToLong())
        val subdivisions = when (step) {
            15_000_000L -> 3
            30_000_000L -> 6
            60_000_000L -> 4
            else -> 5
        }
        val ticks = remember(step, durationUs) { (0L until durationUs step step).toList() + durationUs }
        Column(Modifier.fillMaxSize().pointerInput(bitmap) {
            detectTapGestures { state.seekTo(it.x / size.width) }
        }) {
            Image(
                bitmap, contentDescription = "Waveform", contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxWidth().weight(1f).testTag("sound-waveform").drawWithContent {
                    drawContent()
                    for (tick in ticks) {
                        val x = size.width * tick / durationUs
                        drawLine(Color(0x26FFFFFF), Offset(x, 0f), Offset(x, size.height))
                    }
                    val fraction = state.playbackPosition
                    if (state.isPlaying || fraction > 0f) {
                        val x = fraction * size.width
                        drawLine(Color(0xDDFF2222), Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                    }
                },
            )
            Box(
                modifier = Modifier.fillMaxWidth().testTag("sound-waveform-ruler")
                    .background(colors.surfaceVariant).drawBehind {
                        for (tick in ticks) {
                            val x = size.width * tick / durationUs
                            drawLine(colors.onSurfaceVariant, Offset(x, 0f), Offset(x, 6.dp.toPx()), 1.dp.toPx())
                            for (i in 1 until subdivisions) {
                                val minor = x + size.width * step / durationUs * i / subdivisions
                                if (minor >= size.width) break
                                drawLine(colors.outline, Offset(minor, 0f), Offset(minor, 3.dp.toPx()))
                            }
                        }
                    }.padding(top = 7.dp, bottom = 3.dp),
            ) {
                val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = font.detail, lineHeight = font.body,
                    color = colors.onSurfaceVariant)
                val measurer = rememberTextMeasurer()
                val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
                val labels = remember(measurer, style, ticks, width, gap) {
                    // Reserve the endpoint first, even when it falls just after a regular tick.
                    val end = waveformTimeLabel(durationUs, durationUs)
                    val right = (width - measurer.measure(end, style).size.width).coerceAtLeast(0)
                    var left = 0
                    buildList {
                        for (tick in ticks.dropLast(1)) {
                            val label = waveformTimeLabel(tick, durationUs)
                            val w = measurer.measure(label, style).size.width
                            val x = (width.toDouble() * tick / durationUs - w / 2.0).roundToInt().coerceAtLeast(0)
                            if (x >= left && x + w + gap <= right) {
                                add(x to label)
                                left = x + w + gap
                            }
                        }
                        add(right to end)
                    }
                }
                for ((x, label) in labels) Text(label, modifier = Modifier.offset { IntOffset(x, 0) },
                    maxLines = 1, style = style)
            }
        }
    }
}

@Composable
internal fun WaveformClock(state: SoundEditorState, durationUs: Long) {
    val current = (durationUs * state.playbackPosition.toDouble()).roundToLong()
    Text(
        "${waveformTimeLabel(current, durationUs, precise = true)} / ${waveformTimeLabel(durationUs, durationUs, precise = true)}",
        modifier = Modifier.testTag("sound-waveform-clock"),
        fontFamily = FontFamily.Monospace, fontSize = LocalEditorTheme.current.fontSize.value.detail,
        color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
    )
}
