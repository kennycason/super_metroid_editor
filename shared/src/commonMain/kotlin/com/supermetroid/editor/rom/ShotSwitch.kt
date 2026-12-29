package com.supermetroid.editor.rom

import com.supermetroid.editor.rom.RomParser.PlmEntry
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.SwitchOptions

/**
 * Project-only PLM IDs in the unmapped half of bank $84. The high nibble selects
 * the switch kind, the other 12 bits are the room metatile and flips. The parameter
 * addresses an anchor (X low, Y high), independent of PLM order and room width.
 * Only allocated bank-$84 headers may reach a native population.
 */
object ShotSwitch {
    enum class Trigger(val label: String) {
        SHOT("Shot"), PRESSURE("Pressure"), COLLISION("Collision")
    }

    private const val COLLISION_OPEN = 0x1000
    private const val COLLISION_ITEM = 0x2000
    private const val PRESSURE_OPEN = 0x3000
    private const val PRESSURE_ITEM = 0x4000
    private const val SHOT_ITEM = 0x5000
    // Keep existing shot IDs and their strict gate/door distinction.
    private const val GATE = 0x6000
    private const val DOOR = 0x7000
    const val DEFAULT_ART = 0x0DB
    fun isSwitch(id: Int) = id in COLLISION_OPEN..0x7FFF
    fun trigger(id: Int) = when (id and 0xF000) {
        PRESSURE_OPEN, PRESSURE_ITEM -> Trigger.PRESSURE
        COLLISION_OPEN, COLLISION_ITEM -> Trigger.COLLISION
        else -> Trigger.SHOT
    }
    fun revealsItem(id: Int) = when (id and 0xF000) {
        SHOT_ITEM, PRESSURE_ITEM, COLLISION_ITEM -> true
        else -> false
    }
    /** Only the project's enabled Visible variants can extend the built-in reward list. */
    fun customPickups(patches: List<SmPatch>): Map<Int, String> = buildMap {
        for (item in PatchPickups.enabledItems(patches)) {
            val id = item.visiblePlmId ?: continue
            if (id in 0x8000..0xFFFC && !RomParser.isItemPlm(id) && !RomParser.isDoorCapPlm(id) &&
                !RomParser.isGatePlm(id) && id != item.chozoPlmId && id != item.hiddenPlmId) put(id, item.name)
        }
    }
    fun pickupName(id: Int, custom: Map<Int, String> = emptyMap()): String? =
        if (id in 0xEED7..0xEF27) RomParser.ITEM_DEFS.firstOrNull { it.visibleId == id }?.name else custom[id]
    fun isPickup(id: Int, custom: Map<Int, String> = emptyMap()) = pickupName(id, custom) != null
    fun art(id: Int) = id and 0xFFF
    /** The four coloured buttons go dark. Other tiles blink, then retain their original art. */
    fun pressedArt(id: Int) = if ((id and 0x3FF) in 0xD8..0xDB) (id and 0xC00) or 0xD6 else art(id)
    fun blockWord(id: Int) = art(id) or when (trigger(id)) {
        Trigger.SHOT -> 0xC000
        Trigger.PRESSURE -> 0x8000
        Trigger.COLLISION -> 0
    }
    fun targetX(button: PlmEntry) = button.param and 255
    fun targetY(button: PlmEntry) = button.param ushr 8

    // Blue doors are transient collision PLMs. Grey caps with story conditions
    // or authored predicates must never be unlocked by generic shot events.
    fun isTarget(entry: PlmEntry, custom: Map<Int, String> = emptyMap()): Boolean = when {
        entry.greyDoorUnlock != null -> false
        ShotGate.isClosedBody(entry.id) -> true
        isPickup(entry.id, custom) -> entry.param in 0..0x1FF
        entry.id in 0xC842..0xC854 && SmEditGreyDoors.isGreyCap(entry.id) ->
            entry.param == SmEditGreyDoors.NEW_CAP_PARAMETER
        entry.id in 0xC85A..0xC89C && RomParser.doorCapDefFor(entry.id) != null ->
            entry.param in 0..0x1FF || entry.param in 0x8000..0xFFFF
        else -> false
    }

    fun create(x: Int, y: Int, target: PlmEntry, art: Int = DEFAULT_ART, trigger: Trigger = Trigger.SHOT,
               options: SwitchOptions = SwitchOptions.DEFAULT, custom: Map<Int, String> = emptyMap()): PlmEntry {
        require(isTarget(target, custom) && target.x in 0..255 && target.y in 0..255)
        require(art in 0..0xFFF)
        val item = isPickup(target.id, custom)
        val action = when (trigger) {
            Trigger.SHOT -> if (item) SHOT_ITEM else if (ShotGate.isClosedBody(target.id)) GATE else DOOR
            Trigger.PRESSURE -> if (item) PRESSURE_ITEM else PRESSURE_OPEN
            Trigger.COLLISION -> if (item) COLLISION_ITEM else COLLISION_OPEN
        }
        return PlmEntry(action or art, x, y, target.x or (target.y shl 8), switchOptions = options).also(::validateOptions)
    }

    fun validateOptions(entry: PlmEntry) {
        val options = entry.switchOptions
        if (options == SwitchOptions.DEFAULT) return
        require(isSwitch(entry.id)) { "Switch settings require a switch." }
        require(!options.toggle || !revealsItem(entry.id)) { "Only gates and doors can toggle open and closed." }
        require(!options.halfHeight || trigger(entry.id) == Trigger.PRESSURE) { "Only a pressure plate can sink." }
    }

    fun pointsTo(button: PlmEntry, target: PlmEntry, custom: Map<Int, String> = emptyMap()) = isSwitch(button.id) &&
        targetX(button) == target.x && targetY(button) == target.y &&
        isTarget(target, custom) && when (button.id and 0xF000) {
            GATE -> ShotGate.isClosedBody(target.id)
            DOOR -> RomParser.isDoorCapPlm(target.id)
            PRESSURE_OPEN, COLLISION_OPEN -> !isPickup(target.id, custom)
            else -> isPickup(target.id, custom)
        }

    /** Inclusive end of the linked object, measured from its PLM anchor. */
    fun targetEnd(target: PlmEntry): Pair<Int, Int> {
        val step = ShotGate.bodyStepY(target.id)
        return when {
            step != null -> target.x to target.y + step * ShotGate.BODY_LENGTH
            !RomParser.isDoorCapPlm(target.id) -> target.x to target.y
            RomParser.doorCapIsHorizontal(target.id) -> target.x + 3 to target.y
            else -> target.x to target.y + 3
        }
    }

    fun tileProblem(tileset: Int, blockType: Int, bts: Int): String? = when {
        tileset in TileGraphics.MODE7_CERES_TILESETS -> "Switches need a room with ordinary metatiles."
        blockType == 9 || blockType == 12 && bts in 0x40..0x43 -> "Choose a tile outside the doorway."
        else -> null
    }

    fun pickupTileProblem(x: Int, y: Int, blockType: Int, bts: Int): String? =
        if (blockType == 0 && bts == 0) null else
            "The reward at (${x + 1}, ${y + 1}) needs an air tile with BTS 0. Found type $blockType and BTS $bts."

    /** Occupied blocks for placement checks, including the body beyond an object's anchor. */
    fun covers(entry: PlmEntry, x: Int, y: Int): Boolean = when {
        x == entry.x && y == entry.y -> true
        RomParser.isDoorCapPlm(entry.id) -> if (RomParser.doorCapIsHorizontal(entry.id))
            y == entry.y && x - entry.x in 0..3 else x == entry.x && y - entry.y in 0..3
        entry.id == 0xB76F -> x - entry.x in 0..1 && entry.y - y in 0..5
        RomParser.isRefillStationPlm(entry.id) -> x - entry.x in -1..1 && y - entry.y in -1..1
        else -> ShotGate.coversBeyondAnchor(entry, x, y)
    }

    /** Check the effective list, including companion PLMs and any state-local overrides. */
    fun validate(entries: List<PlmEntry>, width: Int, height: Int, context: String,
                 custom: Map<Int, String> = emptyMap()) {
        for (button in entries) {
            validateOptions(button)
            if (!isSwitch(button.id)) continue
            val here = "$context · ${trigger(button.id).label} switch (${button.x + 1}, ${button.y + 1})"
            require(entries.size < 40) { "$here needs a free PLM slot for reactions (39 placed objects maximum)." }
            require(button.x in 0 until width && button.y in 0 until height && width in 1..255) {
                "$here is outside the supported room grid."
            }
            require(entries.count { covers(it, button.x, button.y) } == 1) {
                "$here overlaps another object. Choose a clear tile."
            }
            val target = entries.singleOrNull { it.x == targetX(button) && it.y == targetY(button) &&
                (ShotGate.bodyStepY(it.id) != null || RomParser.isDoorCapPlm(it.id) || RomParser.isItemPlm(it.id) || it.id in custom) }
            require(target != null && pointsTo(button, target, custom)) {
                val expected = when (button.id and 0xF000) {
                    GATE -> "closed gate"
                    DOOR -> "compatible door cap"
                    PRESSURE_OPEN, COLLISION_OPEN -> "closed gate or compatible door cap"
                    else -> "Visible item with a valid pickup ID"
                }
                "$here needs one $expected " +
                    "at (${targetX(button) + 1}, ${targetY(button) + 1}). Edit or remove the switch."
            }
            if (isPickup(target.id, custom)) require(entries.count { covers(it, target.x, target.y) } == 1) {
                "$here needs an item on its own tile."
            }
            val (endX, endY) = targetEnd(target)
            require(target.x in 0 until width && target.y in 0 until height && endX in 0 until width && endY in 0 until height) {
                "$here points to a target that extends outside the room."
            }
        }
    }

    private const val HEADER = 13 // setup, initial and closing lists, logical ID, tag
    private val legacyTag = byteArrayOf(0x53, 0x4D, 0x53, 0x57, 1) // SMSW v1
    private val tag = byteArrayOf(0x53, 0x4D, 0x53, 0x57, 2) // SMSW v2
    private val itemTag = byteArrayOf(0x53, 0x4D, 0x49, 0x54, 1) // SMIT v1
    private val capTag = byteArrayOf(0x53, 0x4D, 0x54, 0x44, 1) // SMTD v1

    private fun SwitchOptions.packed() = (if (toggle) 0x8000 else 0) or
        (if (halfHeight) 0x4000 else 0) or (pressedArt?.let { 0x2000 or it } ?: 0)

    private fun pressedBlock(id: Int, options: SwitchOptions) =
        (if (options.halfHeight) 0x1000 else blockWord(id) and 0xF000) or (options.pressedArt ?: pressedArt(id))

    fun isCompiled(parser: RomParser, id: Int) = compiledHeader(parser, id) != null

    // Custom visible items use the native setup, graphics load, collected-bit check
    // and contact loop. The final grant routine and graphics belong to the patch.
    // This also identifies the original item when parsing a built ROM without a project.
    private fun hasVisiblePickupScript(parser: RomParser, id: Int): Boolean {
        if (id !in 0x8000..0xFFFC || RomParser.isItemPlm(id)) return false
        val bank = parser.snesToPc(0x848000)
        if (bank < 0 || bank + 0x8000 > parser.romData.size) return false
        fun word(address: Int) = parser.readUInt16At(bank + address - 0x8000)
        if (word(id) != 0xEE64) return false
        val script = word(id + 2)
        return script in 0x8000..0xFFE4 && word(script) == 0x8764 &&
            word(script + 12) == 0x887C && word(script + 16) == 0x8A24 &&
            word(script + 20) == 0x86C1 && word(script + 22) == 0xDF89 &&
            word(script + 24) == 0xE04F && word(script + 26) == 0xE067
    }

    private fun compiledHeader(parser: RomParser, id: Int): Pair<Int, SwitchOptions>? {
        if (id !in 0x8000..(0x10000 - HEADER)) return null
        val pc = parser.snesToPc(0x840000 or id)
        fun fits(size: Int) = pc >= 0 && id + size <= 0x10000 && pc + size <= parser.romData.size
        if (!fits(HEADER)) return null
        fun word(offset: Int) = parser.readUInt16At(pc + offset)
        fun tagged(bytes: ByteArray) = bytes.indices.all { parser.romData[pc + 8 + it] == bytes[it] }
        val logical = word(6)
        var options = SwitchOptions.DEFAULT
        when {
            tagged(itemTag) -> if (word(0) != 0x84E6 || word(2) != word(4) ||
                (!isPickup(logical) && !hasVisiblePickupScript(parser, logical))) return null
            tagged(capTag) -> if (!fits(SwitchRuntime.CAP_SIZE) || logical !in 0xC842..0xC89C ||
                !RomParser.isDoorCapPlm(logical) || word(2) != id + SwitchRuntime.CLOSED - 4 ||
                word(4) != id + SwitchRuntime.CLOSING || word(SwitchRuntime.CLOSED) != 0x86B4 ||
                word(SwitchRuntime.OPEN) != 0x86B4) return null
            !isSwitch(logical) -> return null
            tagged(legacyTag) -> if (!fits(HEADER + 16) || word(2) != id + HEADER ||
                word(HEADER + 12) != blockWord(logical)) return null
            tagged(tag) -> {
                if (!fits(SwitchRuntime.SIZE) || word(2) != id + SwitchRuntime.SCRIPT || word(4) != word(2)) return null
                val bits = word(HEADER)
                options = SwitchOptions((bits and 0xFFF).takeIf { bits and 0x2000 != 0 },
                    toggle = bits and 0x8000 != 0, halfHeight = bits and 0x4000 != 0)
                if (bits != options.packed() || options.toggle && revealsItem(logical) ||
                    options.halfHeight && trigger(logical) != Trigger.PRESSURE) return null
                val draw = SwitchRuntime.DRAW
                if (word(SwitchRuntime.REST + 2) != id + draw || word(draw + 2) != blockWord(logical) ||
                    word(SwitchRuntime.PRESS + 6) != id + draw + 12 || word(draw + 14) != pressedBlock(logical, options)) return null
            }
            else -> return null
        }
        return logical to options
    }

    internal fun decode(parser: RomParser, raw: PlmEntry): PlmEntry =
        compiledHeader(parser, raw.id)?.let { (id, options) -> raw.copy(id = id, switchOptions = options) } ?: raw

    internal class Compiler(
        private val parser: RomParser, private val allocator: RomFreeSpaceAllocator,
        private val custom: Map<Int, String>,
    ) {
        private enum class Action { GATE, DOOR, ITEM }
        private data class Behaviour(val action: Action, val shape: SwitchRuntime.Shape?, val toggle: Boolean)
        private val headers = mutableMapOf<Triple<Int, SwitchOptions, Behaviour>, Int>()
        private val pickups = mutableMapOf<Int, Int>()
        private val caps = mutableMapOf<Int, Int>()
        private val setups = mutableMapOf<Trigger, Int>()
        private val handlers = mutableMapOf<Triple<Trigger, Boolean, Behaviour>, Int>()
        private val actions = mutableMapOf<Behaviour, Int>()
        private fun allocate(bytes: ByteArray, label: String) =
            allocator.allocate(bytes, listOf(0x84), "Switch $label")?.snesAddress?.and(0xFFFF)
                ?: error("Bank $84 has no space for the switch $label.")

        private fun nativeWord(address: Int, bank: Int = 0x84) =
            parser.readUInt16At(parser.snesToPc((bank shl 16) or address))

        private val plateLift by lazy {
            require(nativeWord(0xA8F0, bank = 0xA0) == 0x8B08 && nativeWord(0x96AB, bank = 0x94) == 0x12A5) {
                "Rising pressure plates require native solid enemy and block clearance checks."
            }
            allocate(SwitchRuntime.raisePlate(), "pressure plate lift")
        }

        private val targetSetup by lazy {
            require(nativeWord(0x84E6) and 255 == 0x60 && nativeWord(0x86B4) == 0x8888) {
                "Switches require the native bank $84 PLM loader and sleep instruction."
            }
            allocate(AsmBuilder().apply {
                // Y = switch slot. Match $84:8482's Y * width + X calculation.
                add(0xE2, 0x20, 0xB9, 0xC8, 0x1D, 0x8D, 0x02, 0x42) // SEP, Y coordinate to WRMPYA
                add(0xAD, 0xA5, 0x07, 0x8D, 0x03, 0x42)             // RoomWidthBlocks to WRMPYB
                add(0xB9, 0xC7, 0x1D, 0xC2, 0x20, 0x29, 0xFF, 0x00) // X coordinate, REP, mask
                add(0x18, 0x6D, 0x16, 0x42, 0x0A)                   // CLC, ADC RDMPY, ASL
                add(0x09, 0x00, 0x80, 0x99, 0xC7, 0x1D)             // mark nonpersistent, store in own room argument
                add(0xA9, 0, 0, 0x99, 0x17, 0x1E, 0x60) // clear contact latch in PLM_Vars,Y
            }.toByteArray(), "target setup")
        }

        // A contact switch keeps its left/top pixel positions in its own unused
        // variable and link slots. It never installs a shot or collision reaction.
        private fun setup(kind: Trigger) = setups.getOrPut(kind) {
            val target = targetSetup
            allocate(AsmBuilder().apply {
                add(0x20); word(target)
                if (kind == Trigger.SHOT) {
                    require(nativeWord(0xC83E) == 0xC7E2 && nativeWord(0xC7B1) == 0x87BE &&
                        nativeWord(0xC7B4) == 0x44A9 && nativeWord(0xC7B6) == 0x20C0 && nativeWord(0xC7B8) == 0x82B4) {
                        "Shot switches require the native bank $84 shot reaction."
                    }
                    add(0x4C, 0xB1, 0xC7) // JMP setup for type C / BTS $44
                } else {
                    require(nativeWord(0x8290) == 0x87BD && nativeWord(0x82B4) == 0x85DA) {
                        "Contact switches require native PLM coordinates and block setup."
                    }
                    add(0xBB, 0x22, 0x90, 0x82, 0x84) // TYX / JSL Calculate_PLM_Block_Coordinates
                    add(0xAD, 0x29, 0x1C, 0x0A, 0x0A, 0x0A, 0x0A, 0x9F, 0x0C, 0xDF, 0x7E)
                    add(0xAD, 0x2B, 0x1C, 0x0A, 0x0A, 0x0A, 0x0A, 0x9F, 0xBC, 0xDE, 0x7E)
                    add(0xBE, 0x87, 0x1C, 0xA9); word(if (kind == Trigger.PRESSURE) 0x8000 else 0)
                    add(0x4C, 0xB4, 0x82) // JMP Write_Level_Data_Block_Type_and_BTS
                }
            }.toByteArray(), "${kind.label} setup")
        }

        // Run the native collected-bit check on room entry. Until released there
        // is no draw, item setup or BTS $45. The original pickup flag stays put.
        private val waitList by lazy {
            require(nativeWord(0x887C) == 0xBDDA && nativeWord(0x86BC) == 0x379E && nativeWord(0xEE64) == 0x87BE) {
                "Switch rewards require native item setup and collection scripts."
            }
            val reservation = allocator.reserve(8, listOf(0x84), "Switch pickup wait list")
                ?: error("Bank $84 has no space for the pickup wait list.")
            val address = reservation.snesAddress and 0xFFFF
            allocator.write(reservation, AsmBuilder().apply {
                word(0x887C); word(address + 6) // if collected, delete
                word(0x86B4); word(0x86BC) // sleep / delete
            }.toByteArray())
            address
        }

        private fun dormantItem(id: Int) = pickups.getOrPut(id) {
            if (id in custom) {
                require(hasVisiblePickupScript(parser, id)) {
                    "Cannot reveal ${custom[id]}. Its patch must install the standard Visible pickup script."
                }
            } else {
                val expectedSetup = if (id < 0xEEE7) 0xEE4D + (id - 0xEED7) / 4 * 5 else 0xEE64
                require(nativeWord(id) == expectedSetup && nativeWord(id + 2) >= 0x8000) {
                    "Switch rewards require the native ${RomParser.plmDisplayName(id)} header."
                }
            }
            allocate(AsmBuilder().apply {
                word(0x84E6) // native RTS, skip setup until release
                word(waitList); word(waitList); word(id)
                itemTag.forEach { add(it.toInt()) }
            }.toByteArray(), "dormant pickup")
        }

        // An ordinary door deletes its PLM when opened. A toggle door keeps
        // the slot and sleeps at either end of the native animation instead.
        private val capSetup by lazy {
            require(nativeWord(0xC7B1) == 0x87BE && nativeWord(0xC7B4) == 0x44A9 && nativeWord(0x8C19) == 0x00B9) {
                "Toggle doors require native coloured door setup and sound instructions."
            }
            allocate(AsmBuilder().apply {
                add(0xA9, 0, 0x80, 0x99, 0xC7, 0x1D) // set nonpersistent room argument
                add(0x4C, 0xB1, 0xC7) // JMP native coloured door setup
            }.toByteArray(), "room-local door setup")
        }

        private fun reversibleCap(id: Int) = caps.getOrPut(id) {
            val closing = nativeWord(id + 4)
            require(closing in 0x8000..0xFFE8 && nativeWord(id + 2) == closing + 23 &&
                listOf(0, 4, 11, 15).all { nativeWord(closing + it) == 2 } &&
                nativeWord(closing + 8) == 0x8C19 && nativeWord(closing + 10) and 255 == 8 &&
                nativeWord(closing + 19) == 1 && listOf(2, 6, 13, 17, 21).all { nativeWord(closing + it) >= 0x8000 }) {
                "Toggle doors require the native closing animation for ${RomParser.plmDisplayName(id)}."
            }
            val setup = capSetup
            val reservation = allocator.reserve(SwitchRuntime.CAP_SIZE, listOf(0x84), "Switch reversible door")
                ?: error("Bank $84 has no space for the toggle door.")
            val header = reservation.snesAddress and 0xFFFF
            val bytes = AsmBuilder().apply {
                word(setup)
                word(header + SwitchRuntime.CLOSED - 4) // enter closed, except on arrival through this door
                word(header + SwitchRuntime.CLOSING)
                word(id)
                capTag.forEach { add(it.toInt()) }
                repeat(23) { add(nativeWord(closing + it) and 255) }
                word(0x86B4) // sleep closed
                word(0x8C19); add(7)
                for (offset in listOf(17, 13, 6, 2)) {
                    word(2); word(nativeWord(closing + offset))
                }
                word(0x86B4) // sleep open
            }.toByteArray()
            check(bytes.size == SwitchRuntime.CAP_SIZE)
            allocator.write(reservation, bytes)
            header
        }

        // Compile a complete population. A common cap or pickup can be controlled
        // in one state and ordinary in another, regardless of row order.
        fun materialize(entries: List<PlmEntry>): List<PlmEntry> {
            entries.forEach(::validateOptions)
            val switches = entries.filter { isSwitch(it.id) }
            if (switches.isEmpty()) return entries
            val reversible = entries.filter { cap -> RomParser.isDoorCapPlm(cap.id) &&
                switches.any { it.switchOptions.toggle && pointsTo(it, cap) } }
            return entries.map { entry ->
                when {
                    isSwitch(entry.id) -> {
                        val target = entries.firstOrNull { pointsTo(entry, it, custom) }
                        val toggle = entry.switchOptions.toggle
                        val step = target?.let { ShotGate.bodyStepY(it.id) }
                        val action = when {
                            revealsItem(entry.id) -> Action.ITEM
                            step != null -> Action.GATE
                            else -> Action.DOOR
                        }
                        val shape = when {
                            target == null || !toggle && target !in reversible -> null
                            step == 1 -> SwitchRuntime.Shape.DOWN
                            step == -1 -> SwitchRuntime.Shape.UP
                            RomParser.doorCapIsHorizontal(target.id) -> SwitchRuntime.Shape.HORIZONTAL_CAP
                            else -> SwitchRuntime.Shape.VERTICAL_CAP
                        }
                        // Intermediate populations can still lack a target until state
                        // edits have been applied. Final link validation rejects orphans.
                        compileSwitch(entry, Behaviour(action, shape, toggle && target != null))
                    }
                    entry in reversible -> entry.copy(id = reversibleCap(entry.id))
                    isPickup(entry.id, custom) && switches.any { pointsTo(it, entry, custom) } -> entry.copy(id = dormantItem(entry.id))
                    else -> entry
                }
            }
        }

        private fun actionBytes(behaviour: Behaviour): ByteArray {
            val shape = behaviour.shape ?: return actionRoutine(behaviour.action)
            require(nativeWord(0x8290) == 0x87BD) { "Toggle switches require native PLM coordinates." }
            if (behaviour.action == Action.GATE) {
                require(nativeWord(0xBC42) == 0xBB6B && nativeWord(0xBC90) == 0xBBA4 &&
                    nativeWord(0xBC1B) == 0xBB52 && nativeWord(0xBC69) == 0xBB52) {
                    "Toggle gates require native bank $84 opening and closing scripts."
                }
            }
            return SwitchRuntime.toggle(shape, openOnly = !behaviour.toggle)
        }

        private fun compileSwitch(entry: PlmEntry, behaviour: Behaviour): PlmEntry {
            require(entry.greyDoorUnlock == null) { "A switch cannot contain a door predicate." }
            val options = entry.switchOptions
            val id = headers.getOrPut(Triple(entry.id, options, behaviour)) {
                val kind = trigger(entry.id)
                val setupAddress = setup(kind)
                val handler = handlers.getOrPut(Triple(kind, options.halfHeight, behaviour)) {
                    val address = actions.getOrPut(behaviour) { allocate(actionBytes(behaviour), "${behaviour.action} action") }
                    val lift = if (options.halfHeight && behaviour.toggle) plateLift else null
                    allocate(SwitchRuntime.activation(kind, options.halfHeight, behaviour.toggle, address, lift), "${kind.label} handler")
                }
                val reservation = allocator.reserve(SwitchRuntime.SIZE, listOf(0x84), "Switch PLM and art")
                    ?: error("Bank $84 has no space for the switch PLM.")
                val header = reservation.snesAddress and 0xFFFF
                val script = header + SwitchRuntime.SCRIPT
                val draw = header + SwitchRuntime.DRAW
                val bytes = AsmBuilder().apply {
                    word(setupAddress); word(script); word(script); word(entry.id)
                    tag.forEach { add(it.toInt()) }
                    word(options.packed())
                    word(0x86C1); word(handler)
                    word(1); word(draw); word(0x86B4)
                    word(3); word(draw + 6)
                    word(1); word(draw + 12); word(0x86B4)
                    val block = blockWord(entry.id)
                    for (tile in listOf(block, (block and 0xF000) or 0xFF, pressedBlock(entry.id, options))) {
                        word(1); word(tile); word(0)
                    }
                }.toByteArray()
                check(bytes.size == SwitchRuntime.SIZE)
                allocator.write(reservation, bytes)
                header
            }
            return entry.copy(id = id)
        }

        // The PLM handler reloads X after this call ($84:85DD). Match active IDs
        // and block indices: a gate can share a tile with a native shotblock.
        private fun actionRoutine(action: Action) = AsmBuilder().apply {
            add(0xA0, 0x4E, 0x00) // LDY #$004E
            label("scan")
            add(0xBD, 0xC7, 0x1D, 0x29, 0xFF, 0x7F, 0xD9, 0x87, 0x1C)
            branch(0xD0, "next")
            add(0xB9, 0x37, 0x1C) // LDA PLM_IDs,Y
            if (action == Action.ITEM) {
                // Only the dormant list can be woken. Restore the original header,
                // script and timer in the same slot, then run native setup with Y
                // = slot, X = header just as the room loader does at $84:84DD.
                branch(0xF0, "next")
                add(0xB9, 0x27, 0x1D, 0xC9); word(waitList + 4)
                branch(0xD0, "next")
                add(0xB9, 0x37, 0x1C, 0xAA, 0xBD, 6, 0, 0x99, 0x37, 0x1C, 0xAA)
                add(0xBD, 2, 0, 0x99, 0x27, 0x1D)
                add(0xBB, 0xA9, 1, 0, 0x9F, 0x1C, 0xDE, 0x7E)
                add(0xBE, 0x37, 0x1C, 0xFC, 0, 0, 0x60)
            } else if (action == Action.GATE) {
                require(nativeWord(0xBC42) == 0xBB6B && nativeWord(0xBC90) == 0xBBA4) {
                    "Switch-controlled gates require native bank $84 gate scripts."
                }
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
                require(nativeWord(0xBE53) == 0xBE1C && nativeWord(0xBDB2) == 0x779E &&
                    listOf(0xBE84, 0xBEED, 0xBF56, 0xBFBF).all {
                        nativeWord(it) == 0x8A24 && nativeWord(it + 2) == it + 0x24 && nativeWord(it + 0x24) == 0x8A91
                    }) { "Switch-controlled doors require native bank $84 door scripts." }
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
