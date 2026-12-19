package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.RomParser
import java.util.Locale

internal object BullCharge {
    data class Speed(val steps: Int, val subpixelsPerFrame: Int) {
        val label get() = String.format(Locale.ROOT, "≈ %.2f px/frame", subpixelsPerFrame / 65536.0)
    }

    data class Pace(val accelerateEvery: Int, val brakeEvery: Int) {
        fun buildupLabel(speed: Speed?) = if (speed == null) "Every $accelerateEvery frames"
            else "${speed.steps * accelerateEvery} frames to full speed"
    }

    // The native timers decrement before testing for zero.
    fun paces(parser: RomParser): Map<Int, Pace> {
        val acceleration = parser.placementWords(0xA8D895, 13, stride = 4)
        val braking = parser.placementWords(0xA8D897, 13, stride = 4)
        return braking.mapValues { (i, brake) ->
            val accel = acceleration.getValue(i)
            Pace(if (accel == 0) 65536 else accel, if (brake == 0) 65536 else brake)
        }
    }

    fun speeds(parser: RomParser): Map<Int, Speed> {
        // $A8:D95C loads the step. Straight rightward flight uses the high byte of cos(0).
        val loadStep = parser.snesToPc(0xA8D95C)
        if (loadStep + 3 > parser.getRomData().size || parser.readByteAt(loadStep) != 0xA9) return emptyMap()
        val step = parser.readUInt16At(loadStep + 1)
        val cosine = parser.readUInt16At(parser.snesToPc(0xA0B243))
        if (step !in 1..0x7FFF || cosine !in 1..0x7FFF) return emptyMap()

        // Each step adds to acceleration, then adds that acceleration to speed. The first
        // speed at or above the threshold sticks. Two native thresholds reach the same speed.
        return buildMap {
            for ((index, threshold) in parser.placementWords(0xA8D885, 8)) {
                if (threshold !in 1..0x7FFF) continue
                var speed = 0
                var steps = 0
                while (speed < threshold) {
                    steps++
                    speed += steps * step
                }
                if (speed <= 0x7FFF) put(index, Speed(steps, speed * (cosine ushr 8)))
            }
        }
    }
}
