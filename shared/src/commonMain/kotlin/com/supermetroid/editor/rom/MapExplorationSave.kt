package com.supermetroid.editor.rom

/**
 * Native SaveMap / LoadMap transfer only selected bytes of the six explored maps.
 * Keep the original offsets intact. Append tagged (map byte offset, value) records
 * to unused space in the existing checksummed save mirror. A save made before a
 * rebuild must never put a visited cell at a different coordinate.
 */
object MapExplorationSave {
    private const val OWNER = "minimap:exploration"
    private const val EXPLORED = 0xCD52
    private const val EXTENSION = 0xDA64 // native map data ends at $DA62
    private const val END = 0xDE1B // exclusive, before PLM timers
    private const val MAGIC = 0x4D53 // SM
    private const val VERSION = 0x0158 // X, 1
    private const val RECORDS = EXTENSION + 6
    internal const val MAX_GROUPS = (END - RECORDS) / 3
    private const val LOAD_RETURN = 0x818348
    private const val SAVE_RETURN = 0x81839C

    /** Final physical room IDs and headers include any project, source or resize overrides. */
    fun install(
        base: RomParser,
        roomIds: Collection<Int>,
        newRoomIds: Collection<Int>,
        plan: RomWritePlan,
        allocator: RomFreeSpaceAllocator,
    ): Int {
        val output = RomParser(plan.romData)
        val required = mutableSetOf<Int>()
        for (id in roomIds.toSet() + newRoomIds) {
            val room = output.readRoomHeader(id) ?: continue // inventory verifies readability
            if (room.area !in 0..5) continue // scripted Ceres and Debug have no ordinary saves
            val old = if (id in newRoomIds) null else base.readRoomHeader(id)
            if (old != null && old.area == room.area && old.mapX == room.mapX && old.mapY == room.mapY &&
                old.width == room.width && old.height == room.height) continue
            require(room.mapX + room.width <= MinimapData.MAP_WIDTH && room.mapY + room.height <= MinimapData.ROOM_MAP_HEIGHT) {
                "Room ${id.toString(16).uppercase()} needs a position inside the 64×31 map to save exploration."
            }
            for (y in room.mapY until room.mapY + room.height) for (x in room.mapX until room.mapX + room.width) {
                required += room.area * 256 + MinimapData.mapDataByteAndMask(x, y).first
            }
        }
        if (required.isEmpty()) return 0
        val groups = (required - nativeGroups(output)).sorted()
        if (groups.isEmpty()) return 0
        require(groups.size <= MAX_GROUPS) {
            "Saving map exploration needs ${groups.size} extra groups of eight horizontal screens. " +
                "Only $MAX_GROUPS fit in each save slot. Move rooms closer together or into existing map rows."
        }
        // Guard the original save mirror bounds and both map routines. Other code can
        // wrap LoadMap (e.g. Beam Ammo) without changing this code or these tables.
        fun matches(address: Int, vararg bytes: Int): Boolean {
            val pc = output.snesToPc(address)
            return bytes.indices.all { plan.romData[pc + it].toInt() and 255 == bytes[it] }
        }
        require(matches(0x81803A, 0x20, 0x4B, 0x83) &&
            matches(0x818050, 0xA0, 0xC0, 0xD7) && matches(0x818063, 0xC0, 0x1C, 0xDE) &&
            matches(0x81809D, 0xA0, 0xC0, 0xD7) && matches(0x8180B0, 0xC0, 0x1C, 0xDE) &&
            plan.romData.copyOfRange(output.snesToPc(0x81812B), output.snesToPc(0x81839F)).contentHashCode() == 889886304
        ) { "New map cells need extra save data. The ROM has custom save routines or tables in bank \$81. Restore the original map save layout before exporting." }

        plan.claimResource(RomResourceClaim(OWNER, "wram", EXTENSION, END - 1, "Explored map save mirror"))
        for ((slot, start) in listOf(0x700010, 0x70066C, 0x700CC8).withIndex()) {
            val delta = start - 0xD7C0
            plan.claimResource(RomResourceClaim(OWNER, "sram", delta + EXTENSION, delta + END - 1,
                "Explored map extension in save slot ${slot + 1}"))
        }
        val space = allocator.scoped(OWNER, RomSegmentKind.HOOK_HELPER,
            constraint = "Native SaveMap and LoadMap return through bank-local jumps in bank \$81.")
        val load = loadRoutine()
        val table = AsmBuilder().apply { groups.forEach { word(it) } }.toByteArray()
        val codeSize = load.size + saveRoutine(0, groups.size).size
        val allocation = space.reserveOrThrow(codeSize, listOf(0x81), "Explored map save and load")
        // Only the hooks need bank $81. Its vanilla tail has just 160 bytes.
        val tableBanks = buildList {
            add(0x81)
            if (plan.romData.size - plan.headerSize >= RomConstants.EXPANDED_ROM_SIZE) addAll(0xE0..0xFF)
            addAll(0xCE downTo 0xC0)
        }
        val data = allocator.scoped(OWNER, RomSegmentKind.GENERATED_PATCH,
            constraint = "The long-indexed exploration table must fit in one LoROM bank.")
            .reserveOrThrow(table.size, tableBanks, "Extra explored map offsets")
        val target = allocation.snesAddress
        plan.addAllocation(allocation, load + saveRoutine(data.snesAddress, groups.size))
        plan.addAllocation(data, table)
        fun hook(address: Int, label: String, destination: Int) {
            plan.add(OWNER, label, output.snesToPc(address) - plan.headerSize,
                listOf(0x4C, destination and 255, (destination ushr 8) and 255),
                RomWriteKind.HOOK, expectedBefore = listOf(0x28, 0xAB, 0x60))
        }
        hook(LOAD_RETURN, "Load extra explored cells", target)
        hook(SAVE_RETURN, "Save extra explored cells", target + load.size)
        return groups.size
    }

    /** Offset lists live in bank $81. One byte covers eight adjacent map cells. */
    internal fun nativeGroups(parser: RomParser): Set<Int> = buildSet {
        fun byte(address: Int) = parser.romData[parser.snesToPc(0x810000 or address)].toInt() and 255
        for (area in 0..5) {
            val pointer = 0x82D6 + area * 2
            val start = byte(pointer) or (byte(pointer + 1) shl 8)
            val size = byte(0x8131 + area)
            require(size > 0 && start >= 0x8000 && start + size <= 0x10000) {
                "Cannot verify the map save table for area $area in bank \$81."
            }
            repeat(size) { add(area * 256 + byte(start + it)) }
        }
    }

    // Both hooks enter with A/X/Y 16-bit and the caller's P and DBR still stacked.
    private fun AsmBuilder.enter() {
        add(0xDA, 0x5A) // PHX / PHY
        add(0xE2, 0x20, 0xA9, 0x7E, 0x48, 0xAB, 0xC2, 0x20) // DBR = WRAM
    }

    private fun AsmBuilder.leave() {
        add(0x7A, 0xFA, 0x28, 0xAB, 0x60) // PLY / PLX / original PLP / PLB / RTS
    }

    private fun saveRoutine(table: Int, count: Int) = AsmBuilder().apply {
        enter()
        fun store(address: Int, value: Int) {
            add(0xA9); word(value); add(0x8D); word(address)
        }
        store(EXTENSION, MAGIC)
        store(EXTENSION + 2, VERSION)
        store(EXTENSION + 4, count * 3)
        add(0xA2, 0, 0, 0xA0, 0, 0) // X = ROM table cursor, Y = record cursor
        label("next")
        add(0xBF); word(table); add(table ushr 16) // LDA.l table,X
        add(0x99); word(RECORDS) // STA record,Y
        add(0xDA, 0xAA, 0xE2, 0x20) // PHX / TAX / SEP #$20
        add(0xBD); word(EXPLORED)
        add(0x99); word(RECORDS + 2)
        add(0xC2, 0x20, 0xFA, 0xC8, 0xC8, 0xC8, 0xE8, 0xE8)
        add(0xE0); word(count * 2)
        branch(0x90, "next")
        leave()
    }.toByteArray()

    private fun loadRoutine() = AsmBuilder().apply {
        enter()
        fun checkTag(address: Int, value: Int) {
            add(0xAD); word(address); add(0xC9); word(value)
            branch(0xD0, "done")
        }
        checkTag(EXTENSION, MAGIC)
        checkTag(EXTENSION + 2, VERSION)
        add(0xAD); word(EXTENSION + 4)
        add(0xC9); word(MAX_GROUPS * 3 + 1)
        branch(0xB0, "done")
        add(0xA2, 0, 0)
        label("next")
        add(0xEC); word(EXTENSION + 4) // CPX length
        branch(0xB0, "done")
        add(0xBD); word(RECORDS)
        add(0xC9); word(0x600) // never write outside the six ordinary maps
        branch(0xB0, "done")
        add(0xA8, 0xE2, 0x20) // TAY / SEP #$20
        add(0xBD); word(RECORDS + 2)
        add(0x99); word(EXPLORED)
        add(0xC2, 0x20, 0xE8, 0xE8, 0xE8)
        branch(0x80, "next")
        label("done")
        leave()
    }.toByteArray()
}
