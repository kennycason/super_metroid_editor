package com.supermetroid.editor.rom

import com.supermetroid.editor.rom.RomParser.PlmEntry

/**
 * Project-only PLM IDs in the unmapped half of bank $84. The high nibble pins
 * the action, the other 12 bits are the room metatile and flips. The parameter
 * addresses an anchor (X low, Y high), independent of PLM order and room width.
 * Only allocated bank-$84 headers may reach a native population.
 */
object ShotSwitch {
    private const val GATE = 0x6000
    private const val DOOR = 0x7000
    const val DEFAULT_ART = 0x0DB
    fun isSwitch(id: Int) = id in GATE..0x7FFF
    fun opensGate(id: Int) = id in GATE until DOOR
    fun art(id: Int) = id and 0xFFF
    fun targetX(button: PlmEntry) = button.param and 255
    fun targetY(button: PlmEntry) = button.param ushr 8

    // Blue doors are transient collision PLMs. Grey caps with story conditions
    // or authored predicates must never be unlocked by generic shot events.
    fun isTarget(entry: PlmEntry): Boolean = when {
        ShotGate.isClosedBody(entry.id) -> true
        entry.greyDoorUnlock != null -> false
        entry.id in 0xC842..0xC854 && SmEditGreyDoors.isGreyCap(entry.id) ->
            entry.param == SmEditGreyDoors.NEW_CAP_PARAMETER
        entry.id in 0xC85A..0xC89C && RomParser.doorCapDefFor(entry.id) != null ->
            entry.param in 0..0x1FF || entry.param in 0x8000..0xFFFF
        else -> false
    }

    fun create(x: Int, y: Int, target: PlmEntry, art: Int = DEFAULT_ART): PlmEntry {
        require(isTarget(target) && target.x in 0..255 && target.y in 0..255)
        require(art in 0..0xFFF)
        val action = if (ShotGate.isClosedBody(target.id)) GATE else DOOR
        return PlmEntry(action or art, x, y, target.x or (target.y shl 8))
    }

    fun pointsTo(button: PlmEntry, target: PlmEntry) = isSwitch(button.id) &&
        targetX(button) == target.x && targetY(button) == target.y &&
        isTarget(target) && opensGate(button.id) == ShotGate.isClosedBody(target.id)

    /** Inclusive end of the linked cap or gate, measured from its PLM anchor. */
    fun targetEnd(target: PlmEntry): Pair<Int, Int> {
        val step = ShotGate.bodyStepY(target.id)
        return when {
            step != null -> target.x to target.y + step * ShotGate.BODY_LENGTH
            RomParser.doorCapIsHorizontal(target.id) -> target.x + 3 to target.y
            else -> target.x to target.y + 3
        }
    }

    fun tileProblem(tileset: Int, blockType: Int, bts: Int): String? = when {
        tileset in TileGraphics.MODE7_CERES_TILESETS -> "Shot switches need a room with ordinary metatiles."
        blockType == 9 || blockType == 12 && bts in 0x40..0x43 -> "Choose a tile outside the doorway."
        else -> null
    }

    private fun covers(entry: PlmEntry, x: Int, y: Int): Boolean = when {
        x == entry.x && y == entry.y -> true
        RomParser.isDoorCapPlm(entry.id) -> if (RomParser.doorCapIsHorizontal(entry.id))
            y == entry.y && x - entry.x in 0..3 else x == entry.x && y - entry.y in 0..3
        entry.id == 0xB76F -> x - entry.x in 0..1 && entry.y - y in 0..5
        RomParser.isRefillStationPlm(entry.id) -> x - entry.x in -1..1 && y - entry.y in -1..1
        else -> ShotGate.coversBeyondAnchor(entry, x, y)
    }

    /** Check the effective list, including companion PLMs and any state-local overrides. */
    fun validate(entries: List<PlmEntry>, width: Int, height: Int, context: String) {
        for (button in entries) {
            if (!isSwitch(button.id)) continue
            val here = "$context · Shot switch (${button.x + 1}, ${button.y + 1})"
            require(entries.size < 40) { "$here needs a free PLM slot for the shot reaction (39 placed objects maximum)." }
            require(button.x in 0 until width && button.y in 0 until height && width in 1..255) {
                "$here is outside the supported room grid."
            }
            require(entries.count { covers(it, button.x, button.y) } == 1) {
                "$here overlaps another object. Choose a clear tile."
            }
            val target = entries.singleOrNull { it.x == targetX(button) && it.y == targetY(button) &&
                (ShotGate.bodyStepY(it.id) != null || RomParser.isDoorCapPlm(it.id)) }
            require(target != null && pointsTo(button, target)) {
                "$here needs one ${if (opensGate(button.id)) "closed gate" else "compatible door cap"} " +
                    "at (${targetX(button) + 1}, ${targetY(button) + 1}). Edit or remove the switch."
            }
            val (endX, endY) = targetEnd(target)
            require(target.x in 0 until width && target.y in 0 until height && endX in 0 until width && endY in 0 until height) {
                "$here points to a target that extends outside the room."
            }
        }
    }

    private val tag = byteArrayOf(0x53, 0x4D, 0x53, 0x57, 1) // SMSW v1
    private const val HEADER = 13 // setup, initial and closing lists, logical ID, tag
    private const val SCRIPT = 10 // install pre-instruction, draw for one frame, sleep
    private const val SIZE = HEADER + SCRIPT + 6

    fun isCompiled(parser: RomParser, id: Int): Boolean {
        if (id !in 0x8000..(0x10000 - SIZE)) return false
        val pc = parser.snesToPc(0x840000 or id)
        if (pc < 0 || pc + SIZE > parser.romData.size || parser.readUInt16At(pc + 2) != id + HEADER) return false
        val logical = parser.readUInt16At(pc + 6)
        return isSwitch(logical) && tag.indices.all { parser.romData[pc + 8 + it] == tag[it] } &&
            parser.readUInt16At(pc + HEADER + SCRIPT + 2) == (0xC000 or art(logical))
    }

    internal fun decode(parser: RomParser, raw: PlmEntry): PlmEntry =
        if (isCompiled(parser, raw.id)) raw.copy(id = parser.readUInt16At(parser.snesToPc(0x840000 or raw.id) + 6))
        else raw

    internal class Compiler(private val parser: RomParser, private val allocator: RomFreeSpaceAllocator) {
        private val headers = mutableMapOf<Int, Int>()
        private val routines = mutableMapOf<Boolean, Int>()
        private fun allocate(bytes: ByteArray, label: String) =
            allocator.allocate(bytes, listOf(0x84), "Shot switch $label")?.snesAddress?.and(0xFFFF)
                ?: error("Bank $84 has no space for the shot switch $label.")

        private val setup by lazy {
            fun word(address: Int) = parser.readUInt16At(parser.snesToPc(0x840000 or address))
            require(word(0xC83E) == 0xC7E2 && word(0xC7B1) == 0x87BE && word(0xC7B4) == 0x44A9 && word(0xC7B6) == 0x20C0 &&
                word(0xC7B8) == 0x82B4 && word(0xBC42) == 0xBB6B && word(0xBC90) == 0xBBA4 &&
                word(0xBE53) == 0xBE1C && word(0xBDB2) == 0x779E &&
                listOf(0xBE84, 0xBEED, 0xBF56, 0xBFBF).all { word(it) == 0x8A24 && word(it + 2) == it + 0x24 && word(it + 0x24) == 0x8A91 }) {
                "Shot switches require the native bank $84 shot, door and gate routines."
            }
            allocate(AsmBuilder().apply {
                // Y = switch slot. Match $84:8482's Y * width + X calculation.
                add(0xE2, 0x20, 0xB9, 0xC8, 0x1D, 0x8D, 0x02, 0x42) // SEP, Y coordinate to WRMPYA
                add(0xAD, 0xA5, 0x07, 0x8D, 0x03, 0x42)             // RoomWidthBlocks to WRMPYB
                add(0xB9, 0xC7, 0x1D, 0xC2, 0x20, 0x29, 0xFF, 0x00) // X coordinate, REP, mask
                add(0x18, 0x6D, 0x16, 0x42, 0x0A)                   // CLC, ADC RDMPY, ASL
                add(0x09, 0x00, 0x80, 0x99, 0xC7, 0x1D)             // mark nonpersistent, store in own room argument
                add(0x4C, 0xB1, 0xC7)                               // JMP setup for type C / BTS $44
            }.toByteArray(), "setup")
        }

        fun materialize(entry: PlmEntry): PlmEntry {
            if (!isSwitch(entry.id)) return entry
            require(entry.greyDoorUnlock == null) { "A shot switch cannot contain a door predicate." }
            val id = headers.getOrPut(entry.id) {
                val setupAddress = setup
                val handler = routines.getOrPut(opensGate(entry.id)) {
                    allocate(handler(opensGate(entry.id)), "shot handler")
                }
                val reservation = allocator.reserve(SIZE, listOf(0x84), "Shot switch PLM and art")
                    ?: error("Bank $84 has no space for the shot switch PLM.")
                val header = reservation.snesAddress and 0xFFFF
                val script = header + HEADER
                val bytes = AsmBuilder().apply {
                    word(setupAddress)
                    word(script)
                    word(script)
                    word(entry.id)
                    tag.forEach { add(it.toInt()) }
                    word(0x86C1)
                    word(handler)
                    word(1)
                    word(script + SCRIPT)
                    word(0x86B4)
                    word(1)
                    word(0xC000 or art(entry.id))
                    word(0)
                }.toByteArray()
                allocator.write(reservation, bytes)
                header
            }
            return entry.copy(id = id)
        }

        // Pre-instruction. The PLM handler reloads X after this call ($84:85DD).
        // Only scan on a real hit. Match active IDs as well as block indices:
        // a gate may share its position with a second, native shotblock PLM.
        private fun handler(gate: Boolean) = AsmBuilder().apply {
            add(0xBD, 0x77, 0x1D) // LDA PLM_Timers,X
            branch(0x10, "done") // BPL: no generic shot
            add(0x9E, 0x77, 0x1D, 0x29, 0x00, 0x0F, 0xC9, 0x00, 0x03)
            branch(0xB0, "done") // consume bombs, power bombs and non-shot reactions
            add(0xA0, 0x4E, 0x00) // LDY #$004E
            label("scan")
            add(0xBD, 0xC7, 0x1D, 0x29, 0xFF, 0x7F, 0xD9, 0x87, 0x1C)
            branch(0xD0, "next")
            add(0xB9, 0x37, 0x1C) // LDA PLM_IDs,Y
            if (gate) {
                add(0xC9, 0x2A, 0xC8)
                branch(0xF0, "body")
                add(0xC9, 0x32, 0xC8)
                branch(0xD0, "next")
                label("body")
                add(0xB9, 0xD7, 0x1C, 0xC9, 0x6B, 0xBB) // waiting for opening, down
                branch(0xF0, "open")
                add(0xC9, 0xA4, 0xBB) // up
                branch(0xD0, "done") // already moving or open, never re-close it
                label("open")
                add(0xA9, 1, 0, 0x99, 0x77, 0x1D, 0x60) // STA PLM_Timers,Y / RTS
            } else {
                add(0xC9, 0x42, 0xC8)
                branch(0x90, "next")
                add(0xC9, 0x9D, 0xC8)
                branch(0xB0, "next")
                add(0xB9, 0xD7, 0x1C) // LDA PLM_PreInstructions,Y
                add(0xC9, 0x50, 0xBD) // red
                branch(0xF0, "super")
                add(0xC9, 0x88, 0xBD) // green
                branch(0xF0, "super")
                add(0xC9, 0x26, 0xBD) // yellow
                branch(0xD0, "grey")
                add(0xA9, 0, 0x83) // native power bomb hit
                branch(0x80, "hit")
                label("super")
                add(0xA9, 0, 0x82) // native super missile hit
                label("hit")
                add(0x99, 0x77, 0x1D, 0x60)
                label("grey")
                add(0xC9, 0x1C, 0xBE) // plain locked grey cap only
                branch(0xD0, "done")
                // Its native link starts with "set link to opening list".
                // Follow that operand to open immediately, bypassing the flash loop.
                add(0xBB, 0xBF, 0xBC, 0xDE, 0x7E, 0xA8) // TYX / LDA.l link,X / TAY
                add(0x20, 0xB2, 0xBD) // JSR Goto_Link_Instruction, wake the cap
                add(0xB9, 2, 0, 0x9D, 0x27, 0x1D, 0x60) // LDA 2,Y / STA instruction pointer,X / RTS
            }
            label("next")
            add(0x88, 0x88)
            branch(0x10, "scan")
            label("done")
            add(0x60)
        }.toByteArray()
    }
}
