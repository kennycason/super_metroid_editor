package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.SpcData
import java.util.Base64
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Optional, lossy copy. Keep the original attack and loop as separate, whole BRR blocks. */
internal object CompactSoundPreset {
    data class Size(val blocks: Int, val intro: Int, val pitch: Int) {
        val bytes get() = blocks * 9
    }

    fun size(preset: SoundPreset, gap: Int, preferredGap: Int): Size? {
        val source = preset.byteCount / 9
        if (source == 0 || preset.byteCount <= gap) return null
        // Leave some room for later note edits where possible. Avoid extreme decimation.
        val available = gap / 9
        val minimum = maxOf(8, (source + 7) / 8)
        if (available < minimum) return null
        val budget = (preferredGap / 9).takeIf { it >= minimum } ?: available
        val blocks = maxOf(minimum, budget * 4 / 5)
        val loop = preset.loopByteOffset?.div(9) ?: 0
        val intro = if (loop == 0) 0 else (blocks.toDouble() * loop / source).roundToInt().coerceIn(1, blocks - 1)
        val ratio = (blocks - intro).toDouble() / (source - loop)
        val pitch = (preset.instrument(0).nativePitch * ratio).roundToInt()
        if (pitch < 1) return null
        return Size(blocks, intro, pitch)
    }

    fun resample(preset: SoundPreset, size: Size): SoundPreset {
        val data = requireNotNull(SoundPresets.bytes(preset))
        val input = SpcData.decodeBrr(data, 0, data.size / 9 * 16)
        val loop = preset.loopByteOffset?.let { it / 9 * 16 } ?: 0
        val output = ShortArray(size.blocks * 16)
        val join = size.intro * 16

        // Windowed sinc low-pass before decimation. Wrap filter taps at the sustain loop
        // so a transient from the attack never repeats at the join.
        fun region(start: Int, end: Int, dest: Int, stop: Int, wrap: Boolean) {
            if (dest == stop) return
            val step = (end - start).toDouble() / (stop - dest)
            val radius = 6 * step
            for (at in dest until stop) {
                val center = start + (at - dest) * step
                var total = 0.0
                var weights = 0.0
                for (src in floor(center - radius).toInt()..(center + radius).toInt()) {
                    val x = (src - center) / step
                    if (abs(x) >= 6.0) continue
                    val sinc = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)
                    val weight = sinc * (1.0 + cos(PI * x / 6))
                    val pos = if (wrap) start + Math.floorMod(src - start, end - start) else src.coerceIn(start, end - 1)
                    total += input[pos] * weight
                    weights += weight
                }
                output[at] = (total / weights).roundToInt().coerceIn(-16384, 16383).toShort()
            }
        }
        region(0, loop, 0, join, false)
        region(loop, input.size, join, output.size, preset.loopByteOffset != null)
        val loopBlock = preset.loopByteOffset?.let { size.intro }
        val bytes = SpcData.encodeBrr(output, loopBlock ?: -1, setOf(0, loopBlock ?: 0))
        require(SpcData.decodeBrr(bytes, 0, output.size).any { it.toInt() != 0 }) { "Compact recording would be silent." }
        return preset.copy(
            brrBase64 = Base64.getEncoder().encodeToString(bytes),
            loopByteOffset = loopBlock?.times(9),
            pitchAdj = SoundPresets.packPitch(size.pitch),
        ).also { SoundPresets.bytes(it) }
    }
}
