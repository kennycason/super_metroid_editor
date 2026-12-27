package com.supermetroid.editor.rom

import com.supermetroid.editor.rom.ShotSwitch.Trigger

/** Bank $84 PLM pre-instructions. All state lives in the placed objects' own slots. */
internal object SwitchRuntime {
    // SMSW v2: six-byte PLM header, logical ID, tag and options, then
    // set-preinstruction, idle draw/sleep, blink/pressed draw/sleep, three draw lists.
    const val SCRIPT = 15
    const val REST = SCRIPT + 4
    const val PRESS = REST + 6
    const val DRAW = PRESS + 10
    const val SIZE = DRAW + 18

    // Toggle caps retain their slot while open. Both sleep addresses are relative
    // to the header, so the same handler works for every orientation and colour.
    const val CLOSING = 13
    const val CLOSED = CLOSING + 23
    const val OPEN = CLOSED + 2 + 3 + 4 * 4
    const val CAP_SIZE = OPEN + 2

    private fun AsmBuilder.drawSwitch() {
        // A = script offset. Wake the switch in this PLM processing pass.
        add(0x18, 0x7D, 0x37, 0x1C, 0x9D, 0x27, 0x1D)
        add(0xA9, 1, 0, 0x9F, 0x1C, 0xDE, 0x7E)
    }

    // Signed separation d = left/top - centre. Contact requires d < radius
    // and d + radius + size - 1 >= 0. Works at the top and left room edges.
    private fun AsmBuilder.overlap(radius: Int, size: Int, miss: String) {
        add(0xCD); word(radius)
        branch(0x10, miss)
        add(0x18, 0x6D); word(radius)
        add(0x18, 0x69); word(size - 1)
        branch(0x30, miss)
    }

    /** Called only on a successful close. X is the plate that Samus is standing on. */
    fun raisePlate() = AsmBuilder().apply {
        // A different control may have opened the target while this plate was already up.
        add(0xBD, 0x17, 0x1E, 0x89, 2, 0)
        branch(0xD0, "lowered")
        add(0x60)
        label("lowered")
        // Defer the rise until exit if Samus would cross the room top or hit an obstruction.
        add(0xA9, 7, 0, 0x9D, 0x17, 0x1E)
        add(0xAD, 0xFA, 0x0A, 0x38, 0xED, 0, 0x0B, 0xE9, 8, 0) // Y - radius - 8
        branch(0x10, "probe")
        add(0x60)
        label("probe")
        // Follow the pose-change clearance tests at $91:FDFD and $91:FE4C.
        // Preserve the current movement flags and PLM slot across collision reactions.
        val saved = listOf(0x0B02, 0x0DD0, 0x0DC4, 0x0DBA, 0x1E71, 0x0AFC)
        add(0xDA) // PHX
        for (address in saved) {
            add(0xAD); word(address); add(0x48)
        }
        add(0xA9, 2, 0, 0x8D, 2, 0x0B) // collision direction = up
        add(0xA9, 8, 0, 0x85, 0x12, 0x64, 0x14) // $12.$14 = positive distance
        add(0x22, 0xF0, 0xA8, 0xA0, 0xC9, 1, 0) // solid enemy returns $FFFF on collision
        branch(0xB0, "restore")
        add(0xA9, 0xF8, 0xFF, 0x85, 0x12, 0x64, 0x14) // signed block displacement = -8
        add(0x22, 0xAB, 0x96, 0x94) // carry set if blocked
        label("restore")
        for (address in saved.asReversed()) {
            add(0x68, 0x8D); word(address)
        }
        add(0xFA, 0x8E, 0x27, 0x1C) // PLX / STX PLM_Index
        branch(0xB0, "done")
        // Match the native pose adjustment: keep current and previous Y together.
        add(0xAD, 0xFA, 0x0A, 0x38, 0xE9, 8, 0, 0x8D, 0xFA, 0x0A, 0x8D, 0x14, 0x0B)
        add(0xA9, 1, 0, 0x9D, 0x17, 0x1E) // held, now at full height
        add(0xA9); word(REST)
        drawSwitch()
        label("done")
        add(0x60)
    }.toByteArray()

    fun activation(kind: Trigger, half: Boolean, toggle: Boolean, action: Int, lift: Int?) = AsmBuilder().apply {
        if (kind == Trigger.SHOT) {
            add(0xBD, 0x77, 0x1D) // LDA PLM_Timers,X
            branch(0x10, "done")
            add(0x9E, 0x77, 0x1D, 0x29, 0x00, 0x0F, 0xC9, 0x00, 0x03)
            branch(0xB0, "done") // consume bombs and non-shot reactions
        } else {
            // PLM_Vars bits: 1 held, 2 lowered, 4 raise on exit. Don't raise a
            // solid surface through Samus's feet or re-trigger while she sinks.
            add(0xBF, 0x0C, 0xDF, 0x7E, 0x38, 0xED, 0xF6, 0x0A)
            overlap(0x0AFE, 16, "exit")
            add(0xBF, 0xBC, 0xDE, 0x7E, 0x38, 0xED, 0xFA, 0x0A)
            if (kind == Trigger.PRESSURE) {
                add(0x38, 0xED, 0x00, 0x0B) // top - feet
                if (half) {
                    branch(0xF0, "top")
                    // Standing ↔ falling changes Y radius from 21 to 19 for a frame.
                    // Keep the contact latch across that gap without accepting a new press.
                    add(0xC9, 3, 0)
                    branch(0x90, "done")
                    add(0xC9, 0xF8, 0xFF) // eight pixels below the original surface
                    branch(0x90, "exit")
                    branch(0xD0, "done") // falling through the top half
                    add(0xBD, 0x17, 0x1E, 0x89, 2, 0)
                    branch(0xF0, "exit")
                    branch(0x80, "contact")
                    label("top")
                    add(0xBD, 0x17, 0x1E, 0x89, 2, 0)
                    branch(0xD0, "done")
                } else branch(0xD0, "exit")
            } else overlap(0x0B00, 16, "exit")
            label("contact")
            add(0xBD, 0x17, 0x1E, 0x89, 1, 0)
            branch(0xD0, "done") // held
            add(0x09, 1, 0, 0x9D, 0x17, 0x1E)
            branch(0x80, "activate")
            label("exit")
            if (half) {
                add(0xBD, 0x17, 0x1E, 0x89, 4, 0)
                branch(0xD0, "raise")
                add(0x29, 2, 0, 0x9D, 0x17, 0x1E, 0x60)
                label("raise")
                add(0xA9); word(REST)
                drawSwitch()
            }
            add(0x9E, 0x17, 0x1E, 0x60)
        }
        label("activate")
        if (toggle) {
            add(0xDA, 0x20); word(action) // PHX / JSR / PLX
            add(0xFA, 0xC9, 0, 0)
            branch(0xF0, "done") // moving, missing or obstructed
            if (half) {
                add(0xC9); word(REST)
                branch(0xD0, "lower")
                add(0x4C); word(requireNotNull(lift)) // JMP shared lift routine
                label("lower")
                add(0xA9, 3, 0, 0x9D, 0x17, 0x1E, 0xA9); word(PRESS)
            }
            drawSwitch()
        } else {
            // A one-shot contact never needs to poll again. The shot latch
            // still consumes subsequent hits without ever closing the target.
            if (kind != Trigger.SHOT) add(0xA9, 0xE6, 0x84, 0x9D, 0xD7, 0x1C)
            add(0xA9); word(PRESS)
            drawSwitch()
            add(0x4C); word(action)
        }
        label("done")
        add(0x60)
    }.toByteArray()

    enum class Shape { DOWN, UP, VERTICAL_CAP, HORIZONTAL_CAP }

    /** Y = target. Leave a clear path for Samus when a remote switch closes. */
    private fun AsmBuilder.checkClear(shape: Shape) {
        add(0xBB, 0x22, 0x90, 0x82, 0x84) // TYX / JSL Calculate_PLM_Block_Coordinates
        val horizontal = shape == Shape.HORIZONTAL_CAP
        add(0xAD, 0x29, 0x1C, 0x0A, 0x0A, 0x0A, 0x0A, 0x38, 0xED, 0xF6, 0x0A)
        overlap(0x0AFE, if (horizontal) 64 else 16, "clear")
        add(0xAD, 0x2B, 0x1C, 0x0A, 0x0A, 0x0A, 0x0A)
        if (shape == Shape.UP) add(0x38, 0xE9, 64, 0)
        if (shape == Shape.DOWN) add(0x18, 0x69, 16, 0)
        add(0x38, 0xED, 0xFA, 0x0A)
        overlap(0x0B00, if (horizontal) 16 else 64, "clear")
        add(0xA9, 0, 0, 0x60)
        label("clear")
    }

    /** Return the switch draw offset matching the actual target, even with multiple controls. */
    fun toggle(shape: Shape, openOnly: Boolean = false) = AsmBuilder().apply {
        val down = shape == Shape.DOWN
        val gate = down || shape == Shape.UP
        add(0xA0, 0x4E, 0)
        label("scan")
        add(0xBD, 0xC7, 0x1D, 0x29, 0xFF, 0x7F, 0xD9, 0x87, 0x1C)
        branch(0xD0, "next")
        add(0xB9, 0x37, 0x1C)
        if (gate) {
            add(0xC9); word(if (down) 0xC82A else 0xC832)
            branch(0xF0, "found")
        } else branch(0xD0, "found")
        label("next")
        add(0x88, 0x88)
        branch(0x10, "scan")
        label("ignore")
        add(0xA9, 0, 0, 0x60)
        label("found")
        if (gate) {
            add(0xB9, 0x77, 0x1D)
            branch(0xD0, "ignore") // another switch already signalled this frame
            add(0xB9, 0xD7, 0x1C, 0xC9); word(if (down) 0xBB6B else 0xBBA4)
            branch(0xF0, "open")
            add(0xC9, 0x52, 0xBB) // native open gate waiting for closure
        } else {
            // Only the tagged, allocated cap can be advanced. Its setup skips
            // save flags and the native delete instruction is never reached.
            add(0xAA, 0xBD, 8, 0, 0xC9, 0x53, 0x4D)
            branch(0xD0, "ignore")
            add(0xBD, 10, 0, 0xC9, 0x54, 0x44)
            branch(0xD0, "ignore")
            add(0xB9, 0x27, 0x1D, 0x38, 0xF9, 0x37, 0x1C, 0xC9); word(CLOSED)
            branch(0xF0, "open")
            add(0xC9); word(OPEN)
        }
        branch(if (openOnly) 0x80 else 0xD0, "ignore")
        if (!openOnly) {
            checkClear(shape)
            add(0xA9); word(REST)
            if (!gate) {
                add(0x48, 0xA9); word(CLOSING)
            }
            branch(0x80, "wake")
        }
        label("open")
        add(0xA9); word(PRESS)
        if (!gate) {
            add(0x48, 0xA9); word(CLOSED + 2)
        }
        label("wake")
        if (gate) {
            add(0x48, 0xA9, 1, 0, 0x99, 0x77, 0x1D, 0x68, 0x60)
        } else {
            add(0x18, 0x79, 0x37, 0x1C, 0x99, 0x27, 0x1D)
            add(0xBB, 0xA9, 1, 0, 0x9F, 0x1C, 0xDE, 0x7E, 0x68, 0x60)
        }
    }.toByteArray()
}
