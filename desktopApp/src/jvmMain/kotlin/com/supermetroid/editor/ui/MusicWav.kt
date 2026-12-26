package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.NativeSpcEmulator
import java.io.File
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** One native pass. Monitor volume, solo selections and the transport cursor never enter the file. */
internal object MusicWav {
    enum class Mode { LISTENING, ORIGINAL, WAVEFORM }
    const val RATE = NativeSpcEmulator.SAMPLE_RATE
    const val TARGET_LUFS = -16
    private const val CEILING = 27570.0 // -1.5 dBFS sample peak, leaving headroom for encoding.
    private const val BLOCK = RATE / 200 // 5 ms

    data class Render(val stereo: ShortArray, val inputLufs: Double?, val outputLufs: Double?) {
        fun save(file: File) = exportWav(stereo, RATE, file, channels = 2)
    }

    fun render(ram: ByteArray, playIndex: Int, frames: Int, mode: Mode): Render {
        require(mode != Mode.WAVEFORM)
        require(frames > 0) { "The track has no playable timeline." }
        check(NativeSpcEmulator.isAvailable()) { "Native SPC playback is unavailable. Export the mono waveform instead." }
        val stereo = NativeSpcEmulator().use { emulator ->
            emulator.loadFromRam(ram, emptyList(), playIndex, playbackWarmupSeconds = 0)
            emulator.renderStereoFrames(frames)
        }
        check(stereo.size / 2 == frames) { "SPC playback stopped early. No partial WAV was saved." }
        return prepare(stereo, mode)
    }

    /** Takes ownership of a fresh interleaved 32 kHz render. Never pass the preview buffer. */
    internal fun prepare(stereo: ShortArray, mode: Mode): Render {
        require(stereo.isNotEmpty() && stereo.size % 2 == 0 && mode != Mode.WAVEFORM)
        val input = integratedLufs(stereo)
        if (mode == Mode.ORIGINAL || input == null) return Render(stereo, input, input)
        // Avoid turning a nearly silent track into amplified background noise.
        val gain = 10.0.pow((TARGET_LUFS - input).coerceAtMost(18.0) / 20)
        limitStereo(stereo, gain)
        return Render(stereo, input, integratedLufs(stereo))
    }

    /** Look ahead one block. Both ends of every gain ramp are safe for its entire block. */
    private fun limitStereo(pcm: ShortArray, gain: Double) {
        val size = BLOCK * 2
        fun safeGain(start: Int): Double {
            var peak = 0
            for (i in start until minOf(start + size, pcm.size)) peak = maxOf(peak, abs(pcm[i].toInt()))
            return if (peak == 0) gain else minOf(gain, CEILING / peak)
        }
        var current = safeGain(0)
        var level = current
        for (start in pcm.indices step size) {
            val next = safeGain(start + size)
            val end = minOf(current, next, level + (gain - level) / 16) // ~80 ms release
            val stop = minOf(start + size, pcm.size)
            val step = 2 * (end - level) / (stop - start)
            for (i in start until stop step 2) {
                pcm[i] = (pcm[i] * level).roundToInt().toShort()
                pcm[i + 1] = (pcm[i + 1] * level).roundToInt().toShort()
                level += step
            }
            level = end
            current = next
        }
    }

    // BS.1770 K-weighting biquads at the native 32 kHz rate. Each channel has its own state.
    private class KWeight {
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0
        fun filter(sample: Short): Double {
            val x = sample / 32768.0
            val y = 1.511177899568236 * x - 2.4648894133591743 * x1 + 1.0416332735218572 * x2 +
                1.5390450962506403 * y1 - 0.626966855981559 * y2
            val z = y - 2 * y1 + y2 + 1.9850896689886883 * z1 - 0.9851453206695515 * z2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            z2 = z1
            z1 = z
            return z
        }
    }

    /** 400 ms blocks with 75% overlap, absolute -70 LUFS gate and relative -10 LU gate. */
    private fun integratedLufs(pcm: ShortArray): Double? {
        val left = KWeight()
        val right = KWeight()
        val hop = RATE / 10
        val frames = pcm.size / 2
        val blocks = DoubleArray(maxOf(1, frames / hop - 3))
        val window = DoubleArray(4)
        for (part in 0 until blocks.size + 3) {
            var energy = 0.0
            for (frame in part * hop until minOf(frames, (part + 1) * hop)) {
                val l = left.filter(pcm[2 * frame])
                val r = right.filter(pcm[2 * frame + 1])
                energy += l * l + r * r
            }
            window[part % 4] = energy
            if (part >= 3) blocks[part - 3] = window.sum() / minOf(frames, 4 * hop)
        }
        val absolute = 10.0.pow((-70.0 + 0.691) / 10)
        val audible = blocks.filter { it > absolute }
        if (audible.isEmpty()) return null
        val relative = audible.average() / 10
        return -0.691 + 10 * log10(audible.filter { it > relative }.average())
    }
}
