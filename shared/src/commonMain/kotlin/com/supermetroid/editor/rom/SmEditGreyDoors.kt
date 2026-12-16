package com.supermetroid.editor.rom

import com.supermetroid.editor.data.GreyDoorUnlock
import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.*

object SmEditGreyDoors {
    private const val BANK = 0x84
    const val BOMB_TORIZO_CAP = 0xBAF4
    const val NEW_CAP_PARAMETER = 0x9000
    const val MAX_EVENT_ID = 0x17
    private const val SETUP = 0xC794
    private const val TEST_SAVED_DOOR = 0x8A72
    private const val INSTALL_PRE_INSTRUCTION = 0x86C1
    private const val INSTALL_NATIVE_GREY_TEST = 0xBE3F
    private const val SLEEP = 0x86B4
    private const val GOTO_LINK = 0xBDB2
    private const val DUD_IF_SHOT = 0xBDC4
    private val tag = byteArrayOf(0x53, 0x4D, 0x47, 0x44, 1) // SMGD v1
    private const val HEADER_SIZE = 16

    private data class NativeCap(val open: Int, val close: Int, val flash: Int, val openFromLink: Int)

    private val nativeCaps = mapOf(
        0xC842 to NativeCap(0xBE70, 0xBE59, 0xBE84, 0xBEA8),
        0xC848 to NativeCap(0xBED9, 0xBEC2, 0xBEED, 0xBF11),
        0xC84E to NativeCap(0xBF42, 0xBF2B, 0xBF56, 0xBF7A),
        0xC854 to NativeCap(0xBFAB, 0xBF94, 0xBFBF, 0xBFE3),
        BOMB_TORIZO_CAP to NativeCap(0xBA7F, 0xBA4C, 0xBA93, 0xBAB7),
    )

    val conditionKinds: Set<ProjectRoomStateConditionKind> =
        setOf(BOSS_DEFEATED, EVENT_SET, ITEM_PICKUP_COLLECTED, EQUIPMENT_COLLECTED, BEAM_COLLECTED,
            MORPH_BALL_COLLECTED, POWER_BOMBS_COLLECTED, SPEED_BOOSTER_COLLECTED,
            ROOM_ENEMY_QUOTA_MET, WRAM_EQUALS, ESCAPE_ACTIVE, NEVER, ALL_OF, ANY_OF)

    /** Vanilla PLM padding. Check the unpatched input before using it as an allocation envelope. */
    fun verifiedVanillaFreeRange(source: RomParser): RomVerifiedFreeRange? {
        val start = source.snesToPc(0x84EFD3)
        val end = source.snesToPc(0x84FFFF) + 1
        if (start !in 0 until end || end > source.romData.size ||
            (start until end).any { source.romData[it] != 0xFF.toByte() }) return null
        return RomVerifiedFreeRange(BANK, start, end, 0xFF, "Vanilla bank \$84 padding")
    }

    fun isGreyCap(id: Int): Boolean = id in nativeCaps

    private fun headerPc(parser: RomParser, id: Int): Int? {
        if (id !in 0x8000..(0x10000 - HEADER_SIZE) || isGreyCap(id)) return null
        val pc = parser.snesToPc((BANK shl 16) or id)
        val bytes = parser.romData
        return pc.takeIf {
            pc >= 0 && pc + HEADER_SIZE <= bytes.size && wordAt(bytes, pc) == SETUP &&
                (0..3).all { bytes[pc + 11 + it] == tag[it] }
        }
    }

    fun isCompiledCap(parser: RomParser, id: Int): Boolean = headerPc(parser, id) != null

    fun validateCondition(condition: ProjectRoomStateCondition) {
        require(SmEditCompiledRoomStateConditionFormat.conditionTreeIsValid(condition, forGreyDoor = true)) {
            "Invalid grey door condition tree."
        }
        for (node in condition.flattened()) {
            require(node.kind in conditionKinds && node.sourceDoor == null) { "Unsupported grey door condition: ${node.kind}." }
            val argument = node.argument
            val canonical = projectRoomStateCondition(node.kind, argument, node.negated, node.children, wramComparison = node.wramComparison)
            require(canonical.argument == argument && canonical.argumentKind == node.argumentKind) {
                "Invalid argument for grey door condition ${node.kind}."
            }
            require(when (node.kind) {
                ProjectRoomStateConditionKind.BOSS_DEFEATED ->
                    argument != null && (argument ushr 8) in 0..7 && (argument and 0xFF) != 0
                ProjectRoomStateConditionKind.EVENT_SET -> argument != null && argument in 0..MAX_EVENT_ID
                ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED -> argument != null && argument in 0..0x1FF
                ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED,
                ProjectRoomStateConditionKind.BEAM_COLLECTED -> argument != null && argument in 1..0xFFFF
                else -> true
            }) { "Grey door condition argument is out of range for ${node.kind}." }
        }
        SmEditCompiledRoomStateConditionFormat.expressionBytes(condition, area = 0, forGreyDoor = true)
    }

    internal fun decode(parser: RomParser, raw: RomParser.PlmEntry): RomParser.PlmEntry {
        val pc = headerPc(parser, raw.id) ?: return raw
        val bytes = parser.romData
        if (bytes[pc + 15] != tag.last()) return raw
        val nativeId = wordAt(bytes, pc + 8)
        val mode = bytes[pc + 10].toInt()
        val expressionPtr = wordAt(bytes, pc + 6)
        if (!isGreyCap(nativeId) || mode !in 0..1 || expressionPtr < 0x8000) return raw
        val expression = SmEditCompiledRoomStateConditionFormat.decodeExpression(
            bytes, parser.snesToPc((BANK shl 16) or expressionPtr), area = 0, forGreyDoor = true,
        ) ?: return raw
        if (runCatching { validateCondition(expression.condition) }.isFailure) return raw
        return raw.copy(id = nativeId, greyDoorUnlock = GreyDoorUnlock(expression.condition, mode == 1))
    }

    internal class Compiler(
        private val parser: RomParser,
        private val allocator: RomFreeSpaceAllocator,
        private val asmSymbols: Map<String, Int> = emptyMap(),
    ) {
        private data class ScriptKey(val id: Int, val automatic: Boolean, val preInstruction: Int)
        private val scripts = mutableMapOf<ScriptKey, Pair<Int, Int>>()
        private val expressions = mutableMapOf<ProjectRoomStateCondition, Int>()
        private val headers = mutableMapOf<Pair<Int, GreyDoorUnlock>, Int>()
        private val asmPreInstructions = mutableMapOf<Int, Int>()
        private val preInstruction by lazy {
            val interpreter = allocate(SmEditCompiledRoomStateConditionFormat.greyDoorInterpreterBytes, "grey door condition evaluator")
            allocate(byteArrayOf(
                0xDA.toByte(), // PHX: preserve the live PLM slot.
                0xBD.toByte(), 0x37, 0x1C, // LDA PLM_IDs,X
                0xAA.toByte(), // TAX
                0xBD.toByte(), 0x06, 0x00, // LDA expression pointer in extended PLM header
                0xAA.toByte(), // TAX
                0x20, interpreter.toByte(), (interpreter ushr 8).toByte(),
                0xFA.toByte(), // PLX changes N/Z, so test the accumulator explicitly.
                0xC9.toByte(), 0, 0,
                0xF0.toByte(), 3,
                0x4C, GOTO_LINK.toByte(), (GOTO_LINK ushr 8).toByte(),
                0x4C, DUD_IF_SHOT.toByte(), (DUD_IF_SHOT ushr 8).toByte(),
            ), "grey door PLM pre-instruction")
        }

        fun materialize(entry: RomParser.PlmEntry): RomParser.PlmEntry {
            val unlock = entry.greyDoorUnlock ?: return entry
            val native = requireNotNull(nativeCaps[entry.id]) { "Unlock logic requires a grey door cap." }
            val condition = unlock.condition
            if (condition != null) validateCondition(condition)
            require((entry.param and 0x8000) != 0 || (entry.param and 0x03FF) <= 0x1FF) {
                "Grey door save flag must fit the engine's 512-bit door table."
            }
            val id = headers.getOrPut(entry.id to unlock) {
                val check = if (condition != null) preInstruction else {
                    val label = requireNotNull(unlock.asmPredicate)
                    val address = requireNotNull(asmSymbols[label]) { "Missing assembled grey door predicate $label." }
                    require(address in 0x8F8000..0x8FFFFF) { "Grey door predicate $label must be in bank $8F." }
                    asmPreInstructions.getOrPut(address) { compileAsmCaller(address) }
                }
                val (open, close) = scripts.getOrPut(ScriptKey(entry.id, unlock.openAutomatically, check)) {
                    compileScripts(entry.id, native, unlock.openAutomatically, check)
                }
                val expression = if (condition == null) 0 else expressions.getOrPut(condition) {
                    allocate(SmEditCompiledRoomStateConditionFormat.expressionBytes(
                        condition, area = 0, forGreyDoor = true,
                    ), "grey door expression")
                }
                allocate(ByteArray(HEADER_SIZE).also { bytes ->
                    putWord(bytes, 0, SETUP)
                    putWord(bytes, 2, open)
                    putWord(bytes, 4, close)
                    putWord(bytes, 6, expression)
                    putWord(bytes, 8, entry.id)
                    bytes[10] = if (unlock.openAutomatically) 1 else 0
                    tag.copyInto(bytes, 11)
                    if (condition == null) bytes[15] = 2 // Opaque executable condition.
                }, "grey door PLM header")
            }
            return entry.copy(id = id, greyDoorUnlock = null)
        }

        private fun compileAsmCaller(address: Int): Int = allocate(byteArrayOf(
            0x08, 0x8B.toByte(), 0x0B, 0x5A, 0xDA.toByte(), // PHP, PHB, PHD, PHY, PHX
            0x22, address.toByte(), (address ushr 8).toByte(), (address ushr 16).toByte(),
            0xC2.toByte(), 0x30, // REP #$30 restores stack widths without changing the return carry.
            0xFA.toByte(), 0x7A, 0x2B, 0xAB.toByte(), // PLX, PLY, PLD, PLB
            0x90.toByte(), 4, // BCC .locked
            0x28, 0x4C, GOTO_LINK.toByte(), (GOTO_LINK ushr 8).toByte(),
            0x28, 0x4C, DUD_IF_SHOT.toByte(), (DUD_IF_SHOT ushr 8).toByte(),
        ), "grey door ASM predicate caller")

        private fun compileScripts(id: Int, cap: NativeCap, automatic: Boolean, check: Int): Pair<Int, Int> {
            fun pc(offset: Int) = parser.snesToPc((BANK shl 16) or offset)
            val rom = parser.romData
            val special = id == BOMB_TORIZO_CAP
            val nativeOpen = pc(cap.open)
            require(wordAt(rom, pc(id)) == SETUP && wordAt(rom, pc(id) + 2) == cap.open &&
                wordAt(rom, pc(id) + 4) == cap.close && wordAt(rom, nativeOpen) == TEST_SAVED_DOOR &&
                wordAt(rom, nativeOpen + 8) == INSTALL_NATIVE_GREY_TEST) {
                "Grey door ${id.toString(16)} requires the native setup and instruction-list format."
            }
            val closeSize = if (special) 0x23 else cap.open - cap.close
            val scripts = ByteArray(closeSize + 18)
            rom.copyInto(scripts, 0, pc(cap.close), pc(cap.close) + closeSize)
            rom.copyInto(scripts, closeSize, nativeOpen, nativeOpen + 6)
            putWord(scripts, closeSize + 6, if (automatic) cap.openFromLink else cap.flash)
            putWord(scripts, closeSize + 8, INSTALL_PRE_INSTRUCTION)
            putWord(scripts, closeSize + 10, check)
            rom.copyInto(scripts, closeSize + 12, nativeOpen + 10, nativeOpen + 14)
            putWord(scripts, closeSize + 16, SLEEP)
            val reservation = allocator.reserve(scripts.size, listOf(BANK), "grey door PLM instructions")
                ?: error("Bank $84 has no space for grey door PLM instructions.")
            val close = reservation.snesAddress and 0xFFFF
            val open = close + closeSize
            if (special) {
                // The native Bomb Torizo close list waits for Bombs and ends in an explicit jump.
                require(wordAt(scripts, 6) == cap.close && wordAt(scripts, 0x21) == cap.open) {
                    "Bomb Torizo's grey door close list has an unsupported layout."
                }
                putWord(scripts, 6, close)
                putWord(scripts, 0x21, open)
            }
            allocator.write(reservation, scripts)
            return open to close
        }

        private fun allocate(bytes: ByteArray, label: String): Int =
            allocator.allocate(bytes, listOf(BANK), label)?.snesAddress?.and(0xFFFF)
                ?: error("Bank $84 has no space for $label.")
    }

    private fun wordAt(bytes: ByteArray, at: Int): Int =
        (bytes[at].toInt() and 255) or ((bytes[at + 1].toInt() and 255) shl 8)

    private fun putWord(bytes: ByteArray, at: Int, value: Int) {
        bytes[at] = value.toByte()
        bytes[at + 1] = (value ushr 8).toByte()
    }
}
