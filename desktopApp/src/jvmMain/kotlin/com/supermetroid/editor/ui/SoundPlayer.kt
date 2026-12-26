package com.supermetroid.editor.ui

import io.github.oshai.kotlinlogging.KotlinLogging
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.LineEvent

private val soundPlayerLog = KotlinLogging.logger {}

class SoundPlayer(private val createClip: () -> Clip = { AudioSystem.getClip() }) {
    enum class PlaybackStart { STARTED, EMPTY, OUTPUT_UNAVAILABLE }
    @Volatile private var clip: Clip? = null
    private var totalFrames: Long = 0
    private var currentSampleRate: Int = 32000
    @Volatile private var looping: Boolean = false
    var onComplete: (() -> Unit)? = null

    fun play(pcmSamples: ShortArray, sampleRate: Int = 32000, loop: Boolean = false, startFrame: Long = 0): PlaybackStart {
        stop()
        if (pcmSamples.isEmpty()) return PlaybackStart.EMPTY

        currentSampleRate = sampleRate
        val format = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
        val byteData = pcmToBytes(pcmSamples)

        var openedClip: Clip? = null
        return try {
            val newClip = createClip().also { openedClip = it }
            newClip.open(format, byteData, 0, byteData.size)
            totalFrames = newClip.frameLength.toLong()
            looping = loop
            if (startFrame > 0) {
                newClip.framePosition = startFrame.toInt().coerceIn(0, newClip.frameLength - 1)
            }
            newClip.addLineListener { event ->
                if (
                    event.type == LineEvent.Type.STOP &&
                    !looping &&
                    clip === newClip &&
                    newClip.framePosition >= newClip.frameLength - 1
                ) {
                    onComplete?.invoke()
                }
            }
            clip = newClip
            if (loop) newClip.loop(Clip.LOOP_CONTINUOUSLY) else newClip.start()
            // Java Sound can start asynchronously. isRunning immediately after start()
            // is not evidence that opening the audio output failed.
            PlaybackStart.STARTED
        } catch (e: Exception) {
            clip = null
            totalFrames = 0
            looping = false
            runCatching { openedClip?.close() }
            soundPlayerLog.error(e) { "Audio playback error: ${e.message}" }
            PlaybackStart.OUTPUT_UNAVAILABLE
        }
    }

    fun stop() {
        val current = clip
        clip = null
        totalFrames = 0
        looping = false
        current?.let {
            try { if (it.isRunning) it.stop(); it.close() } catch (_: Exception) {}
        }
    }

    fun isActive(): Boolean = clip?.isRunning == true

    fun setLooping(enabled: Boolean) {
        val c = clip ?: return
        if (enabled == looping) return
        // When leaving a loop, keep the cursor in this pass even on mixers
        // that report a cumulative frame position.
        if (!enabled && c.longFramePosition >= totalFrames) c.framePosition = mediaFrame().toInt()
        looping = enabled
        c.loop(if (enabled) Clip.LOOP_CONTINUOUSLY else 0)
    }

    private fun mediaFrame(): Long {
        val c = clip ?: return 0L
        if (totalFrames <= 0) return 0L
        // DataLine positions count every rendered frame and therefore continue
        // past the media length during Clip.LOOP_CONTINUOUSLY. Convert that
        // monotonic counter back to the current pass through the waveform.
        val renderedFrames = c.longFramePosition
        return if (looping) {
            Math.floorMod(renderedFrames, totalFrames)
        } else {
            renderedFrames.coerceIn(0L, totalFrames)
        }
    }

    fun positionFraction(): Float = if (totalFrames > 0) mediaFrame().toFloat() / totalFrames else 0f

    fun seekFraction(fraction: Float) {
        val c = clip ?: return
        val frame = (fraction * totalFrames).toInt().coerceIn(0, c.frameLength - 1)
        c.framePosition = frame
    }

    fun positionMillis(): Long {
        if (currentSampleRate <= 0) return 0L
        return mediaFrame() * 1000L / currentSampleRate
    }

    fun seekMillis(milliseconds: Long) {
        val c = clip ?: return
        if (currentSampleRate <= 0 || c.frameLength <= 0) return
        val frame = (milliseconds * currentSampleRate / 1000L)
            .coerceIn(0L, c.frameLength.toLong() - 1L)
        c.framePosition = frame.toInt()
    }
}

fun pcmToBytes(pcm: ShortArray): ByteArray {
    val bytes = ByteArray(pcm.size * 2)
    for (i in pcm.indices) {
        val s = pcm[i].toInt()
        bytes[i * 2] = (s and 0xFF).toByte()
        bytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
    }
    return bytes
}

fun exportWav(pcm: ShortArray, sampleRate: Int, file: File, channels: Int = 1) {
    require(channels in 1..2 && pcm.isNotEmpty() && pcm.size % channels == 0 && sampleRate > 0)
    val format = AudioFormat(sampleRate.toFloat(), 16, channels, true, false)
    val target = file.absoluteFile.toPath()
    val temp = Files.createTempFile(target.parent, ".smedit-", ".wav")
    try {
        AudioInputStream(ByteArrayInputStream(pcmToBytes(pcm)), format, pcm.size.toLong() / channels).use {
            AudioSystem.write(it, AudioFileFormat.Type.WAVE, temp.toFile())
        }
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
        }
    } finally {
        Files.deleteIfExists(temp)
    }
}
