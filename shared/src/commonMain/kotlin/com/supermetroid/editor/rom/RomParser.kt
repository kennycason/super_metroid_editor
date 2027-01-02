package com.supermetroid.editor.rom

import com.supermetroid.editor.data.Room
import com.supermetroid.editor.rom.RomConstants.BANK_ENEMY_AI
import com.supermetroid.editor.rom.RomConstants.BANK_ENEMY_GFX
import com.supermetroid.editor.rom.RomConstants.BANK_ENEMY_SET
import com.supermetroid.editor.rom.RomConstants.BANK_FX
import com.supermetroid.editor.rom.RomConstants.BANK_ROOM_DATA
import com.supermetroid.editor.rom.RomConstants.ROM_SIZE
import com.supermetroid.editor.rom.RomConstants.ROM_SIZE_WITH_HEADER
import com.supermetroid.editor.rom.RomConstants.SMC_HEADER_SIZE
import com.supermetroid.editor.rom.RomConstants.STATE_DATA_SIZE
import com.supermetroid.editor.util.EditorLog

fun com.supermetroid.editor.data.PlmChange.toRomPlmEntry(): RomParser.PlmEntry =
    RomParser.PlmEntry(plmId, x, y, param, greyDoorUnlock, switchOptions)

/**
 * Parser for Super Metroid ROM files (.smc format)
 * 
 * Super Metroid ROM structure:
 * - Optional SMC header: 0x200 bytes (512 bytes) 
 * - ROM data: 3MB (0x300000 bytes)
 * - LoROM mapping (mode byte 0x30 at internal header offset $7FD5)
 * 
 * Room IDs (e.g., 0x91F8 for Landing Site) are 16-bit pointers within
 * SNES bank $8F. Each room header lives at SNES address $8F:<roomId>.
 */
class RomParser(
    internal val romData: ByteArray,
    private val roomCatalogOverride: RomRoomCatalog? = null,
) {
    private val tileDecoder = TileDecoder()

    /** Isolated copy used to build a project-room workspace without mutating the input ROM. */
    fun copyRomData(): ByteArray = romData.copyOf()
    private val hasHeader: Boolean
        get() = romData.size % 0x8000 == SMC_HEADER_SIZE

    private val romStartOffset: Int
        get() = if (hasHeader) SMC_HEADER_SIZE else 0x0

    val compatibilityReport: RomCompatibility.Report by lazy {
        RomCompatibility.analyze(romData)
    }

    val roomCatalog: RomRoomCatalog by lazy {
        roomCatalogOverride ?: RomRoomCatalogDetector.detect(this, compatibilityReport)
    }

    val graphicsCatalog: RomGraphicsCatalog by lazy {
        RomGraphicsCatalogDetector.detect(this)
    }

    internal fun romStartOffsetForLayout(): Int = romStartOffset
    
    /**
     * Convert SNES address to PC offset using LoROM mapping.
     * PC offset = ((bank & 0x7F) * 0x8000) + (address & 0x7FFF)
     */
    fun snesToPc(snesAddress: Int): Int {
        val bank = (snesAddress shr 16) and 0xFF
        val address = snesAddress and 0xFFFF
        val pcAddress = ((bank and 0x7F) * 0x8000) + (address and 0x7FFF)
        return romStartOffset + pcAddress
    }
    
    /**
     * Convert a 16-bit room ID to PC offset.
     * Room IDs are pointers within SNES bank $8F.
     */
    fun roomIdToPc(roomId: Int): Int {
        return snesToPc(BANK_ROOM_DATA or (roomId and 0xFFFF))
    }
    
    /**
     * Read a room header directly from ROM using the room ID.
     */
    fun readRoomHeader(roomId: Int): Room? {
        val pcOffset = roomIdToPc(roomId)
        
        if (pcOffset < 0 || pcOffset + 11 > romData.size) {
            return null
        }
        
        return try {
            val index = romData[pcOffset].toInt() and 0xFF
            val area = romData[pcOffset + 1].toInt() and 0xFF
            val mapX = romData[pcOffset + 2].toInt() and 0xFF
            val mapY = romData[pcOffset + 3].toInt() and 0xFF
            val width = romData[pcOffset + 4].toInt() and 0xFF
            val height = romData[pcOffset + 5].toInt() and 0xFF
            val upScroller = romData[pcOffset + 6].toInt() and 0xFF
            val downScroller = romData[pcOffset + 7].toInt() and 0xFF
            val creBitflag = romData[pcOffset + 8].toInt() and 0xFF
            val doorOut = readUInt16At(pcOffset + 9)
            
            if (width == 0 || height == 0 || width > 16 || height > 16) return null
            // Area 7 is the engine's debug/unused slot. It has load-station
            // data but no normal pause-map area. Expanded projects can use it.
            if (area > 7) return null
            
            val stateDataOffset = findInitialStateData(roomId)
            
            var levelDataPtr = 0
            var tileset = 0
            var musicData = 0
            var musicTrack = 0
            var fxPtr = 0
            var enemySetPtr = 0
            var enemyGfxPtr = 0
            var bgScrolling = 0
            var roomScrollsPtr = 0
            var xraySpecialCasingPtr = 0
            var mainAsmPtr = 0
            var plmSetPtr = 0
            var bgDataPtr = 0
            var setupAsmPtr = 0
            
            if (stateDataOffset != null && stateDataOffset + STATE_DATA_SIZE <= romData.size) {
                levelDataPtr = readUInt24At(stateDataOffset)
                tileset = romData[stateDataOffset + 3].toInt() and 0xFF
                musicData = romData[stateDataOffset + 4].toInt() and 0xFF
                musicTrack = romData[stateDataOffset + 5].toInt() and 0xFF
                fxPtr = readUInt16At(stateDataOffset + 6)
                enemySetPtr = readUInt16At(stateDataOffset + 8)
                enemyGfxPtr = readUInt16At(stateDataOffset + 10)
                bgScrolling = readUInt16At(stateDataOffset + 12)
                roomScrollsPtr = readUInt16At(stateDataOffset + 14)
                xraySpecialCasingPtr = readUInt16At(stateDataOffset + 16)
                mainAsmPtr = readUInt16At(stateDataOffset + 18)
                plmSetPtr = readUInt16At(stateDataOffset + 20)
                bgDataPtr = readUInt16At(stateDataOffset + 22)
                setupAsmPtr = readUInt16At(stateDataOffset + 24)
            }
            
            Room(
                roomId = roomId,
                name = "Room 0x${roomId.toString(16)}",
                handle = "room_${roomId.toString(16)}",
                index = index,
                area = area,
                mapX = mapX,
                mapY = mapY,
                width = width,
                height = height,
                upScroller = upScroller,
                downScroller = downScroller,
                creBitflag = creBitflag,
                doorOut = doorOut,
                levelDataPtr = levelDataPtr,
                tileset = tileset,
                musicData = musicData,
                musicTrack = musicTrack,
                fxPtr = fxPtr,
                enemySetPtr = enemySetPtr,
                enemyGfxPtr = enemyGfxPtr,
                bgScrolling = bgScrolling,
                roomScrollsPtr = roomScrollsPtr,
                xraySpecialCasingPtr = xraySpecialCasingPtr,
                mainAsmPtr = mainAsmPtr,
                plmSetPtr = plmSetPtr,
                bgDataPtr = bgDataPtr,
                setupAsmPtr = setupAsmPtr
            )
        } catch (e: Exception) {
            EditorLog.warn(e, "Room 0x${roomId.toString(16)} parse failed: ${e.message}")
            null
        }
    }
    
    private fun findInitialStateData(roomId: Int): Int? {
        val states = parseRoomStates(roomId)
        if (!usesStandardSizedRoomLayout()) {
            return states.firstOrNull { state -> isReadableStateDataOffset(state.stateDataPcOffset) }
                ?.stateDataPcOffset
        }

        // Preserve the legacy editable-ROM preview policy, but select from the
        // exact decoded chain instead of byte-scanning for a marker.
        val first = states.firstOrNull()
        if (first?.conditionCode == 0xE629) return first.stateDataPcOffset
        return states.lastOrNull { it.conditionCode == 0xE5E6 }?.stateDataPcOffset
    }

    /**
     * State index represented by [readRoomHeader]'s state-owned fields.
     * This keeps the editor's initial selection aligned with the exact state
     * it loaded, including the legacy boss-defeated preview policy and the
     * first-readable-state fallback for expanded read-only ROMs.
     */
    fun preferredPreviewStateIndex(roomId: Int): Int {
        val roomPc = roomIdToPc(roomId)
        if (roomPc < 0 || roomPc + 11 > romData.size) return -1
        val selectedOffset = findInitialStateData(roomId) ?: return -1
        return parseRoomStates(roomId).indexOfFirst { it.stateDataPcOffset == selectedOffset }
    }

    private fun usesStandardSizedRoomLayout(): Boolean =
        romData.size - romStartOffset == ROM_SIZE

    private fun isReadableStateDataOffset(stateDataOffset: Int): Boolean {
        if (stateDataOffset < 0 || stateDataOffset + STATE_DATA_SIZE > romData.size) return false
        val levelDataPtr = readUInt24At(stateDataOffset)
        val tileset = romData[stateDataOffset + 3].toInt() and 0xFF
        if (tileset !in 0 until TileGraphics.NUM_TILESETS) return false
        return runCatching { decompressLZ2(levelDataPtr).size >= 2 }.getOrDefault(false)
    }

    // ─── LZ5 Decompression ──────────────────────────────────────────────
    //
    // The shared strict codec follows Decompression_VariableDestination at $80:B119.
    
    fun decompressLZ2(snesAddress: Int): ByteArray {
        val startPc = snesToPc(snesAddress)
        return decompressLZ5AtPc(startPc)
    }
    
    /**
     * Decompress and return both the data and the number of ROM bytes consumed.
     * Used by the export system to know how much space is available for recompression.
     */
    fun decompressLZ2WithSize(snesAddress: Int): Pair<ByteArray, Int> {
        val startPc = snesToPc(snesAddress)
        return decompressLZ5AtPcWithSize(startPc)
    }
    
    /** Decompress LZ5 and return (decompressed data, ROM bytes consumed). */
    fun decompressLZ5AtPcWithSize(startPc: Int): Pair<ByteArray, Int> {
        val result = LZ5Codec.decompress(romData, startPc)
        return result.data to result.consumed
    }
    
    /**
     * Decompress LZ5 data starting at the given PC offset.
     * Malformed, unterminated, or bank-overflowing streams are rejected.
     */
    fun decompressLZ5AtPc(startPc: Int): ByteArray =
        LZ5Codec.decompress(romData, startPc).data
    
    // ─── FX data parsing ──────────────────────────────────────────────

    /**
     * 16-byte FX entry in bank $83.
     * See SMILE documentation for full field descriptions.
     */
    data class FxEntry(
        val doorSelect: Int,       // +0: door address for door-specific FX (0x0000 = default)
        val liquidSurfaceStart: Int,// +2: starting liquid height (0xFFFF = none)
        val liquidSurfaceNew: Int,  // +4: target liquid height for rising/lowering
        val liquidSpeed: Int,       // +6: vertical speed of liquid
        val liquidDelay: Int,       // +8: delay before liquid moves (1 byte)
        val fxType: Int,            // +9: effect type (1 byte)
        val fxBitA: Int,            // +10: lighting/transparency (1 byte)
        val fxBitB: Int,            // +11: layer 3 draw priority (1 byte)
        val fxBitC: Int,            // +12: liquid options bitfield (1 byte)
        val paletteFxBitflags: Int, // +13: palette glow toggles (1 byte)
        val tileAnimBitflags: Int,  // +14: animated tile toggles (1 byte)
        val paletteBlend: Int,      // +15: palette blend index (1 byte)
        /** Authored source only. Zero is a placeholder, never a compiled/default selector. */
        val sourceDoor: com.supermetroid.editor.data.ProjectSourceDoorReference? = null,
    ) {
        val isDefault: Boolean get() = doorSelect == 0 && sourceDoor == null
        val fxTypeName: String get() = FX_TYPE_NAMES[fxType] ?: "Unknown (0x${fxType.toString(16).uppercase().padStart(2, '0')})"
        val hasLiquid: Boolean get() = liquidSurfaceStart != 0xFFFF

        companion object {
            val FX_TYPE_NAMES = NativeFxTypes.names

            val LIQUID_OPTION_NAMES = NativeLiquidOptions.labels
        }
    }

    /**
     * Parse FX data for a room. fxPtr is a 16-bit pointer in bank $83.
     * Returns the default FX entry (door select = 0x0000) plus any door-specific entries.
     */
    fun parseFxEntries(fxPtr: Int): List<FxEntry> {
        if (fxPtr == 0 || fxPtr == 0xFFFF) return emptyList()
        val snesAddr = BANK_FX or fxPtr
        var pc = snesToPc(snesAddr)
        val entries = mutableListOf<FxEntry>()
        var safety = 0
        while (pc + 15 < romData.size && safety < 16) {
            // Vanilla uses a two-byte $FFFF record for rooms with no FX data.
            // It is a terminator, not the door selector of a 16-byte entry.
            // Treating it as an entry walks into the next bank-$83 structure.
            if (readUInt16At(pc) == 0xFFFF) break
            val entry = FxEntry(
                doorSelect = readUInt16At(pc),
                liquidSurfaceStart = readUInt16At(pc + 2),
                liquidSurfaceNew = readUInt16At(pc + 4),
                liquidSpeed = readUInt16At(pc + 6),
                liquidDelay = romData[pc + 8].toInt() and 0xFF,
                fxType = romData[pc + 9].toInt() and 0xFF,
                fxBitA = romData[pc + 10].toInt() and 0xFF,
                fxBitB = romData[pc + 11].toInt() and 0xFF,
                fxBitC = romData[pc + 12].toInt() and 0xFF,
                paletteFxBitflags = romData[pc + 13].toInt() and 0xFF,
                tileAnimBitflags = romData[pc + 14].toInt() and 0xFF,
                paletteBlend = romData[pc + 15].toInt() and 0xFF
            )
            entries.add(entry)
            if (entry.doorSelect == 0) break
            pc += 16
            safety++
        }
        return entries
    }

    // ─── Scroll data parsing ──────────────────────────────────────────

    /**
     * Parse per-screen scroll data for a room.
     * Each byte = scroll color: 0x00=Red, 0x01=Blue, 0x02=Green.
     * $82:EB3D presets: 0x0000 = green upper rows / blue bottom row, 0x0001 = all green.
     */
    fun parseScrollData(scrollsPtr: Int, width: Int, height: Int): IntArray {
        val totalScreens = width * height
        if (totalScreens <= 0) return IntArray(0)

        when (scrollsPtr) {
            0x0000 -> return IntArray(totalScreens) { if (it / width == height - 1) 1 else 2 }
            0x0001 -> return IntArray(totalScreens) { 0x02 }
        }

        val snesAddr = BANK_ROOM_DATA or scrollsPtr
        val pc = snesToPc(snesAddr)
        if (pc + totalScreens > romData.size) return IntArray(totalScreens) { 0x01 }

        return IntArray(totalScreens) { i ->
            // The camera code distinguishes red (0), blue (1), and every other
            // byte as green. Vanilla Double Chamber deliberately reads past its
            // four declared bytes, so exposing the adjacent header bytes here
            // creates bogus UI values even though the engine treats them as green.
            when (romData[pc + i].toInt() and 0xFF) {
                0 -> 0
                1 -> 1
                else -> 2
            }
        }
    }

    // ─── Room state info ──────────────────────────────────────────────

    /**
     * Parsed info about a room state condition.
     */
    data class RoomStateInfo(
        val conditionCode: Int,    // E5E6=default, E612=event, E629=boss, etc.
        val conditionArg: Int,     // event/boss flag byte (0 for no-arg conditions)
        val stateDataPcOffset: Int,
        val conditionName: String
    )

    /**
     * Inspect the complete ordered state-selector list for a room.
     *
     * Unlike the legacy list reader, this reports unknown selectors, malformed
     * pointers, and missing defaults. A selector routine controls its own
     * argument width, so parsing must stop at an unknown routine instead of
     * guessing where the next entry begins.
     */
    fun inspectRoomStates(roomId: Int): RoomStateInspection {
        val pcOffset = roomIdToPc(roomId)
        if (pcOffset < 0 || pcOffset + 11 > romData.size) {
            return RoomStateInspection(
                roomId = roomId,
                area = null,
                states = emptyList(),
                issues = listOf(RoomStateParseIssue(pcOffset, "Room header is outside the ROM")),
                hasDefault = false,
            )
        }

        val area = romData[pcOffset + 1].toInt() and 0xFF
        val stateListOffset = pcOffset + 11
        val states = mutableListOf<InspectedRoomState>()
        val issues = mutableListOf<RoomStateParseIssue>()
        var pos = stateListOffset
        val bankEndExclusive = minOf(snesToPc(BANK_ROOM_DATA or 0xFFFF) + 1, romData.size)

        var stateIndex = 0
        var followedSmEditRedirect = false
        while (stateIndex < 64) {
            if (pos + 1 >= bankEndExclusive) {
                issues.add(RoomStateParseIssue(pos, "State selector list ended before a default state"))
                return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
            }
            val code = readUInt16At(pos)
            if (stateIndex == 0 && !followedSmEditRedirect && isSmEditStateGraphRedirectRoutine(code)) {
                if (pos + 4 > bankEndExclusive) {
                    issues.add(RoomStateParseIssue(pos, "SMEDIT state-graph redirect is truncated"))
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                }
                val graphPtr = readUInt16At(pos + 2)
                if (graphPtr !in 0x8000..0xFFFF) {
                    issues.add(
                        RoomStateParseIssue(
                            pos + 2,
                            "SMEDIT state-graph pointer \$${graphPtr.toString(16).uppercase().padStart(4, '0')} " +
                                "is outside bank \$8F",
                        )
                    )
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                }
                val graphPc = snesToPc(BANK_ROOM_DATA or graphPtr)
                if (graphPc !in 0 until bankEndExclusive || graphPc == pos) {
                    issues.add(RoomStateParseIssue(pos + 2, "SMEDIT state-graph redirect target is invalid"))
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                }
                pos = graphPc
                followedSmEditRedirect = true
                continue
            }
            val condition: RoomStateCondition
            val statePtrOffset: Int
            val generatedRoutinePc = if (code in 0x8000..0xFFFF) {
                snesToPc(BANK_ROOM_DATA or code)
            } else {
                -1
            }
            val asmPredicate = if (generatedRoutinePc + SmEditAsmRoomPredicateFormat.ADAPTER_SIZE_BYTES <= bankEndExclusive)
                SmEditAsmRoomPredicateFormat.targetAt(romData, generatedRoutinePc) else null
            if (asmPredicate != null) {
                if (pos + SmEditAsmRoomPredicateFormat.ENTRY_SIZE_BYTES > bankEndExclusive || snesToPc(asmPredicate) !in romData.indices) {
                    issues.add(RoomStateParseIssue(pos, "ASM-only predicate entry/target is truncated"))
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                }
                condition = RoomStateCondition(code, RoomStateConditionKind.ASM_ONLY, RoomStateConditionArgumentKind.NONE,
                    entrySizeBytes = SmEditAsmRoomPredicateFormat.ENTRY_SIZE_BYTES, asmPredicateAddress = asmPredicate)
                statePtrOffset = pos + 2
            } else if (SmEditCompiledRoomStateConditionFormat.interpreterMatchesAt(romData, generatedRoutinePc)) {
                if (pos + SmEditCompiledRoomStateConditionFormat.ENTRY_SIZE_BYTES > bankEndExclusive) {
                    issues.add(RoomStateParseIssue(pos, "SMEDIT compound state predicate is truncated"))
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                }
                val expressionPtr = readUInt16At(pos + 2)
                val expressionPc = if (expressionPtr in 0x8000..0xFFFF) {
                    snesToPc(BANK_ROOM_DATA or expressionPtr)
                } else {
                    -1
                }
                val decoded = SmEditCompiledRoomStateConditionFormat.decodeExpression(romData, expressionPc, area)
                if (decoded == null) {
                    issues.add(RoomStateParseIssue(pos + 2, "SMEDIT compound state expression is invalid"))
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                }
                fun runtimeCondition(
                    project: com.supermetroid.editor.data.ProjectRoomStateCondition,
                    runtimeCode: Int = 0,
                    runtimeSize: Int = 0,
                ): RoomStateCondition = RoomStateCondition(
                    code = runtimeCode,
                    kind = RoomStateConditionKind.valueOf(project.kind.name),
                    argumentKind = RoomStateConditionArgumentKind.valueOf(project.argumentKind.name),
                    argument = project.argument,
                    entrySizeBytes = runtimeSize,
                    negated = project.negated,
                    children = project.children.map { runtimeCondition(it) },
                )
                condition = runtimeCondition(
                    decoded.condition,
                    runtimeCode = code,
                    runtimeSize = SmEditCompiledRoomStateConditionFormat.ENTRY_SIZE_BYTES,
                )
                statePtrOffset = pos + 4
            } else if (SmEditRoomStatePredicateFormat.matchesAt(romData, generatedRoutinePc)) {
                if (pos + SmEditRoomStatePredicateFormat.ENTRY_SIZE_BYTES > bankEndExclusive) {
                    issues.add(RoomStateParseIssue(pos, "SMEDIT typed state predicate is truncated"))
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                }
                val predicateType = romData[pos + 2].toInt() and 0xFF
                val flags = romData[pos + 3].toInt() and 0xFF
                val decoded = when (predicateType) {
                    SmEditRoomStatePredicateFormat.TYPE_EQUIPMENT ->
                        RoomStateConditionKind.EQUIPMENT_COLLECTED to RoomStateConditionArgumentKind.EQUIPMENT_MASK
                    SmEditRoomStatePredicateFormat.TYPE_BEAM ->
                        RoomStateConditionKind.BEAM_COLLECTED to RoomStateConditionArgumentKind.BEAM_MASK
                    SmEditRoomStatePredicateFormat.TYPE_MAX_MISSILES ->
                        RoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST to RoomStateConditionArgumentKind.CAPACITY
                    SmEditRoomStatePredicateFormat.TYPE_MAX_SUPER_MISSILES ->
                        RoomStateConditionKind.SUPER_MISSILE_CAPACITY_AT_LEAST to RoomStateConditionArgumentKind.CAPACITY
                    SmEditRoomStatePredicateFormat.TYPE_MAX_POWER_BOMBS ->
                        RoomStateConditionKind.POWER_BOMB_CAPACITY_AT_LEAST to RoomStateConditionArgumentKind.CAPACITY
                    SmEditRoomStatePredicateFormat.TYPE_MAX_ENERGY ->
                        RoomStateConditionKind.ENERGY_CAPACITY_AT_LEAST to RoomStateConditionArgumentKind.CAPACITY
                    SmEditRoomStatePredicateFormat.TYPE_MAX_RESERVE_ENERGY ->
                        RoomStateConditionKind.RESERVE_CAPACITY_AT_LEAST to RoomStateConditionArgumentKind.CAPACITY
                    SmEditRoomStatePredicateFormat.TYPE_ITEM_PICKUP ->
                        RoomStateConditionKind.ITEM_PICKUP_COLLECTED to RoomStateConditionArgumentKind.ITEM_BIT_INDEX
                    SmEditRoomStatePredicateFormat.TYPE_BOSS ->
                        RoomStateConditionKind.BOSS_DEFEATED to RoomStateConditionArgumentKind.AREA_AND_BOSS_MASK
                    else -> null
                }
                if (decoded == null || flags and SmEditRoomStatePredicateFormat.FLAG_INVERTED.inv() != 0) {
                    issues.add(
                        RoomStateParseIssue(
                            pos,
                            "Unknown SMEDIT typed state predicate type/flags \$${predicateType.toString(16)}" +
                                "/\$${flags.toString(16)}",
                        )
                    )
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                }
                condition = RoomStateCondition(
                    code = code,
                    kind = decoded.first,
                    argumentKind = decoded.second,
                    argument = readUInt16At(pos + 4),
                    entrySizeBytes = SmEditRoomStatePredicateFormat.ENTRY_SIZE_BYTES,
                    negated = flags and SmEditRoomStatePredicateFormat.FLAG_INVERTED != 0,
                )
                statePtrOffset = pos + 6
            } else when (code) {
                0xE5E6 -> {
                    val statePc = pos + 2
                    condition = RoomStateCondition(
                        code = code,
                        kind = RoomStateConditionKind.DEFAULT,
                        argumentKind = RoomStateConditionArgumentKind.NONE,
                        entrySizeBytes = 2,
                    )
                    val validStatePc = statePc.takeIf { it + STATE_DATA_SIZE <= bankEndExclusive }
                    if (validStatePc == null) {
                        issues.add(RoomStateParseIssue(statePc, "Inline default state data is truncated"))
                    }
                    states.add(
                        InspectedRoomState(
                            index = stateIndex,
                            selectorPcOffset = pos,
                            stateDataPcOffset = validStatePc,
                            stateDataPointer = null,
                            condition = condition,
                        )
                    )
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = true)
                }
                0xE5EB -> {
                    if (pos + 6 > bankEndExclusive) {
                        issues.add(RoomStateParseIssue(pos, "Incoming-door selector is truncated"))
                        return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                    }
                    condition = RoomStateCondition(
                        code = code,
                        kind = RoomStateConditionKind.INCOMING_DOOR,
                        argumentKind = RoomStateConditionArgumentKind.DOOR_POINTER,
                        argument = readUInt16At(pos + 2),
                        entrySizeBytes = 6,
                    )
                    statePtrOffset = pos + 4
                }
                0xE612, 0xE629 -> {
                    if (pos + 5 > bankEndExclusive) {
                        issues.add(RoomStateParseIssue(pos, "State selector \$${code.toString(16).uppercase()} is truncated"))
                        return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                    }
                    val isEvent = code == 0xE612
                    condition = RoomStateCondition(
                        code = code,
                        kind = if (isEvent) RoomStateConditionKind.EVENT_SET else RoomStateConditionKind.AREA_BOSS_BIT_SET,
                        argumentKind = if (isEvent) RoomStateConditionArgumentKind.EVENT_ID else RoomStateConditionArgumentKind.BOSS_BIT_MASK,
                        argument = romData[pos + 2].toInt() and 0xFF,
                        entrySizeBytes = 5,
                    )
                    statePtrOffset = pos + 3
                }
                0xE5FF, 0xE60F, 0xE640, 0xE652, 0xE669, 0xE678 -> {
                    if (pos + 4 > bankEndExclusive) {
                        issues.add(RoomStateParseIssue(pos, "State selector \$${code.toString(16).uppercase()} is truncated"))
                        return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                    }
                    val kind = when (code) {
                        0xE5FF -> RoomStateConditionKind.AREA_MAIN_BOSS_DEAD
                        0xE60F -> RoomStateConditionKind.NEVER
                        0xE640 -> RoomStateConditionKind.MORPH_BALL_COLLECTED
                        0xE652 -> RoomStateConditionKind.MORPH_BALL_AND_MISSILES
                        0xE669 -> RoomStateConditionKind.POWER_BOMBS_COLLECTED
                        else -> RoomStateConditionKind.SPEED_BOOSTER_COLLECTED
                    }
                    condition = RoomStateCondition(
                        code = code,
                        kind = kind,
                        argumentKind = RoomStateConditionArgumentKind.NONE,
                        entrySizeBytes = 4,
                    )
                    statePtrOffset = pos + 2
                }
                else -> {
                    issues.add(
                        RoomStateParseIssue(
                            pos,
                            "Unknown state selector routine \$${code.toString(16).uppercase().padStart(4, '0')}; " +
                                "its argument size cannot be inferred safely",
                        )
                    )
                    return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
                }
            }

            val statePtr = readUInt16At(statePtrOffset)
            val statePc = if (statePtr in 0x8000..0xFFFF) {
                snesToPc(BANK_ROOM_DATA or statePtr).takeIf { it + STATE_DATA_SIZE <= bankEndExclusive }
            } else {
                null
            }
            if (statePc == null) {
                issues.add(
                    RoomStateParseIssue(
                        statePtrOffset,
                        "State pointer \$${statePtr.toString(16).uppercase().padStart(4, '0')} is outside bank \$8F",
                    )
                )
            }
            states.add(
                InspectedRoomState(
                    index = stateIndex,
                    selectorPcOffset = pos,
                    stateDataPcOffset = statePc,
                    stateDataPointer = statePtr,
                    condition = condition,
                )
            )
            pos += condition.entrySizeBytes
            stateIndex++
        }
        issues.add(RoomStateParseIssue(pos, "State selector list exceeds the 64-entry safety limit"))
        return RoomStateInspection(roomId, area, states, issues, hasDefault = false)
    }

    private fun isSmEditStateGraphRedirectRoutine(routinePtr: Int): Boolean {
        if (routinePtr !in 0x8000..0xFFFF) return false
        val routinePc = runCatching { snesToPc(BANK_ROOM_DATA or routinePtr) }.getOrNull() ?: return false
        val signature = SmEditRoomStateGraphFormat.redirectRoutineBytes
        if (routinePc < 0 || routinePc + signature.size > romData.size) return false
        return signature.indices.all { romData[routinePc + it] == signature[it] }
    }

    /** Parse all valid room states with the compatibility shape used by existing callers. */
    fun parseRoomStates(roomId: Int): List<RoomStateInfo> {
        val inspection = inspectRoomStates(roomId)
        val area = inspection.area ?: 0
        return inspection.states.mapNotNull { state ->
            val statePc = state.stateDataPcOffset ?: return@mapNotNull null
            val condition = state.condition
            RoomStateInfo(
                conditionCode = condition.code,
                conditionArg = condition.argument ?: 0,
                stateDataPcOffset = statePc,
                conditionName = if (condition.isDefault) {
                    "Standard (default)"
                } else {
                    condition.summary(area)
                },
            )
        }
    }

    /**
     * Read a 26-byte state data block from a given PC offset.
     * Returns a map of field names to values for display/editing.
     */
    fun readStateData(stateDataPcOffset: Int): Map<String, Int> {
        if (stateDataPcOffset + 26 > romData.size) return emptyMap()
        return mapOf(
            "levelDataPtr" to readUInt24At(stateDataPcOffset),
            "tileset" to (romData[stateDataPcOffset + 3].toInt() and 0xFF),
            "musicData" to (romData[stateDataPcOffset + 4].toInt() and 0xFF),
            "musicTrack" to (romData[stateDataPcOffset + 5].toInt() and 0xFF),
            "fxPtr" to readUInt16At(stateDataPcOffset + 6),
            "enemySetPtr" to readUInt16At(stateDataPcOffset + 8),
            "enemyGfxPtr" to readUInt16At(stateDataPcOffset + 10),
            "bgScrolling" to readUInt16At(stateDataPcOffset + 12),
            "roomScrollsPtr" to readUInt16At(stateDataPcOffset + 14),
            "xraySpecialCasingPtr" to readUInt16At(stateDataPcOffset + 16),
            "mainAsmPtr" to readUInt16At(stateDataPcOffset + 18),
            "plmSetPtr" to readUInt16At(stateDataPcOffset + 20),
            "bgDataPtr" to readUInt16At(stateDataPcOffset + 22),
            "setupAsmPtr" to readUInt16At(stateDataPcOffset + 24),
        )
    }

    // ─── Utility ──────────────────────────────────────────────────────

    fun readUInt16At(offset: Int): Int = readU16(romData, offset)
    fun readByteAt(offset: Int): Int = romData[offset].toInt() and 0xFF

    private fun readUInt24At(offset: Int): Int = readU24(romData, offset)
    
    fun getRomData(): ByteArray = romData

    /** Convert PC offset back to SNES address (LoROM). */
    fun pcToSnes(pcOffset: Int): Int {
        val adjusted = pcOffset - romStartOffset
        val bank = (adjusted / 0x8000) or 0x80
        val offset = (adjusted % 0x8000) + 0x8000
        return (bank shl 16) or offset
    }

    /** Get the PC offset of the state data block used for the initial editor preview.
     *  The PLM set pointer is at stateDataPcOffset + 20. */
    fun getStateDataPcOffset(roomId: Int): Int? {
        val pcOffset = roomIdToPc(roomId)
        if (pcOffset < 0 || pcOffset + 11 > romData.size) return null
        return findInitialStateData(roomId)
    }

    /**
     * Find ALL state data PC offsets for a room by parsing the state condition list.
     * Each room can have multiple state conditions (E629 boss check, E612 event, etc.)
     * plus the E5E6 default. Returns PC offsets of every 26-byte state data block.
     *
     * State condition entry sizes (verified against snesrev/sm $8F functions):
     *   E5E6: default (terminates list), 26-byte state data follows inline
     *   E5EB: code(2)+doorPtr(2)+statePtr(2) = 6 bytes  (RoomDefStateSelect_Door)
     *   E5FF: code(2)+statePtr(2)            = 4 bytes  (TourianBoss01: hardcoded boss check)
     *   E60F: code(2)+statePtr(2)            = 4 bytes  (always false; skips the state pointer)
     *   E612: code(2)+eventFlag(1)+statePtr(2) = 5 bytes (IsEventSet)
     *   E629: code(2)+bossFlag(1)+statePtr(2)  = 5 bytes (IsBossDead)
     *   E640/E652/E669/E678: code(2)+statePtr(2) = 4 bytes
     */
    fun findAllStateDataOffsets(roomId: Int): List<Int> {
        return inspectRoomStates(roomId).states.mapNotNull { it.stateDataPcOffset }
    }
    
    /**
     * Full state data fields read from a 26-byte state data block.
     * Used for multi-state room editing — each state has its own set of pointers.
     */
    data class StateData(
        val stateInfo: RoomStateInfo,
        val levelDataPtr: Int,
        val tileset: Int,
        val musicData: Int,
        val musicTrack: Int,
        val fxPtr: Int,
        val enemySetPtr: Int,
        val enemyGfxPtr: Int,
        val bgScrolling: Int,
        val scrollPtr: Int,
        val xraySpecialCasingPtr: Int,
        val mainAsmPtr: Int,
        val plmSetPtr: Int,
        val bgDataPtr: Int,
        val setupAsmPtr: Int,
    )

    /** Read full state data fields from a RoomStateInfo. */
    fun readStateData(info: RoomStateInfo): StateData {
        val pc = info.stateDataPcOffset
        return StateData(
            stateInfo = info,
            levelDataPtr = readUInt24At(pc),
            tileset = romData[pc + 3].toInt() and 0xFF,
            musicData = romData[pc + 4].toInt() and 0xFF,
            musicTrack = romData[pc + 5].toInt() and 0xFF,
            fxPtr = readUInt16At(pc + 6),
            enemySetPtr = readUInt16At(pc + 8),
            enemyGfxPtr = readUInt16At(pc + 10),
            bgScrolling = readUInt16At(pc + 12),
            scrollPtr = readUInt16At(pc + 14),
            xraySpecialCasingPtr = readUInt16At(pc + 16),
            mainAsmPtr = readUInt16At(pc + 18),
            plmSetPtr = readUInt16At(pc + 20),
            bgDataPtr = readUInt16At(pc + 22),
            setupAsmPtr = readUInt16At(pc + 24),
        )
    }

    /** Parse all room states with full data for multi-state editing. */
    fun parseRoomStatesWithData(roomId: Int): List<StateData> {
        return parseRoomStates(roomId).map { readStateData(it) }
    }

    // ─── PLM (Post Load Modification) parsing ───────────────────────
    
    data class PlmEntry(
        val id: Int,
        val x: Int,
        val y: Int,
        val param: Int,
        val greyDoorUnlock: com.supermetroid.editor.data.GreyDoorUnlock? = null,
        val switchOptions: com.supermetroid.editor.data.SwitchOptions = com.supermetroid.editor.data.SwitchOptions.DEFAULT,
    ) {
        fun change(action: String) = com.supermetroid.editor.data.PlmChange(action, id, x, y, param, greyDoorUnlock, switchOptions)
    }
    data class RoomItemInfo(val roomId: Int, val area: Int, val plm: PlmEntry)

    /**
     * Scan all rooms for item PLMs and return a list with room/area metadata.
     * Useful for finding used collection bit parameters per area.
     */
    fun scanAllItemPlms(roomIds: List<Int>): List<RoomItemInfo> {
        val result = mutableListOf<RoomItemInfo>()
        for (rid in roomIds) {
            val room = readRoomHeader(rid) ?: continue
            val plms = getAllPlmEntriesForRoom(rid)
            for (plm in plms) {
                if (isItemPlm(plm.id)) {
                    result.add(RoomItemInfo(rid, room.area, plm))
                }
            }
        }
        return result
    }
    
    /**
     * Parse the PLM set for a room. plmSetPtr is a 16-bit pointer in bank $8F.
     * Each PLM entry is 6 bytes: 2-byte ID, 1-byte X, 1-byte Y, 2-byte param.
     * Terminated by ID == 0x0000. Pass decodeGreyDoors = false for raw physical
     * IDs of all generated headers (grey doors, switches and dormant items).
     */
    fun parsePlmSet(plmSetPtr: Int, decodeGreyDoors: Boolean = true): List<PlmEntry> {
        if (plmSetPtr == 0 || plmSetPtr == 0xFFFF) return emptyList()
        val snesAddr = BANK_ROOM_DATA or plmSetPtr
        var pc = snesToPc(snesAddr)
        val entries = mutableListOf<PlmEntry>()
        var safety = 0
        while (pc + 5 < romData.size && safety < 256) {
            val id = readUInt16At(pc)
            if (id == 0) break
            val x = romData[pc + 2].toInt() and 0xFF
            val y = romData[pc + 3].toInt() and 0xFF
            val param = readUInt16At(pc + 4)
            val raw = PlmEntry(id, x, y, param)
            entries.add(if (decodeGreyDoors) ShotSwitch.decode(this, SmEditGreyDoors.decode(this, raw)) else raw)
            pc += 6
            safety++
        }
        return entries
    }

    /**
     * Return all PLM entries for a room from every state (E629, E612, E5E6, etc.).
     * Merged and deduplicated by (id, x, y) so the editor shows every PLM that exists
     * in any state, including rogue door caps that only appear in non-default states.
     */
    fun getAllPlmEntriesForRoom(roomId: Int): List<PlmEntry> {
        val stateOffsets = findAllStateDataOffsets(roomId)
        val distinctPtrs = mutableSetOf<Int>()
        for (off in stateOffsets) {
            if (off + 21 < romData.size) {
                val ptr = readUInt16At(off + 20)
                if (ptr != 0 && ptr != 0xFFFF) distinctPtrs.add(ptr)
            }
        }
        val result = mutableListOf<PlmEntry>()
        val seen = mutableSetOf<Triple<Int, Int, Int>>()
        for (ptr in distinctPtrs) {
            for (plm in parsePlmSet(ptr)) {
                val key = Triple(plm.id, plm.x, plm.y)
                if (key !in seen) {
                    seen.add(key)
                    result.add(plm)
                }
            }
        }
        return result
    }
    
    // ─── Enemy population parsing ─────────────────────────────────────

    /**
     * Full 16-byte enemy population entry matching SMILE's "Type Enemy".
     * Fields: Species(2), X(2), Y(2), Orientation(2), Special/PropX(2),
     *         GfxExtra(2), Speed(2), Speed2(2).
     * The last 3 words (extra1/extra2/extra3) are enemy-specific and MUST be
     * preserved during round-tripping — zeroing them can crash the game.
     */
    data class EnemyEntry(
        val id: Int, val x: Int, val y: Int,
        val initParam: Int, val properties: Int,
        val extra1: Int = 0, val extra2: Int = 0, val extra3: Int = 0
    )

    /**
     * Parse enemy population data. enemySetPtr is a 16-bit pointer in bank $A1.
     * Each entry is 16 bytes. Terminated by ID=0xFFFF.
     */
    fun parseEnemyPopulation(enemySetPtr: Int): List<EnemyEntry> {
        if (enemySetPtr == 0 || enemySetPtr == 0xFFFF) return emptyList()
        val snesAddr = BANK_ENEMY_SET or enemySetPtr
        var pc = snesToPc(snesAddr)
        val entries = mutableListOf<EnemyEntry>()
        var safety = 0
        while (pc + 15 < romData.size && safety < 64) {
            val id = readUInt16At(pc)
            if (id == 0xFFFF || id == 0) break
            entries.add(EnemyEntry(
                id = id,
                x = readUInt16At(pc + 2),
                y = readUInt16At(pc + 4),
                initParam = readUInt16At(pc + 6),
                properties = readUInt16At(pc + 8),
                extra1 = readUInt16At(pc + 10),
                extra2 = readUInt16At(pc + 12),
                extra3 = readUInt16At(pc + 14)
            ))
            pc += 16
            safety++
        }
        return entries
    }

    // ─── Enemy GFX set parsing (bank $B4) ───────────────────────────

    data class EnemyGfxEntry(val speciesId: Int, val paletteIndex: Int)

    /**
     * Parse the enemy GFX set. The enemyGfxPtr (from state data offset +10)
     * points directly to the first entry (past the 7-byte debug name).
     * Each entry is 4 bytes: species ID (2) + palette index (2).
     * Terminated by species ID = 0xFFFF.
     */
    fun parseEnemyGfxSet(enemyGfxPtr: Int): List<EnemyGfxEntry> {
        if (enemyGfxPtr == 0 || enemyGfxPtr == 0xFFFF) return emptyList()
        val snesAddr = BANK_ENEMY_GFX or enemyGfxPtr
        var pc = snesToPc(snesAddr)
        val entries = mutableListOf<EnemyGfxEntry>()
        var safety = 0
        while (pc + 3 < romData.size && safety < 16) {
            val id = readUInt16At(pc)
            if (id == 0xFFFF) break
            entries.add(EnemyGfxEntry(id, readUInt16At(pc + 2)))
            pc += 4
            safety++
        }
        return entries
    }

    // ─── Door entry parsing ──────────────────────────────────────────

    /**
     * 12-byte door entry in bank $83. Format (LE):
     *   +0  destRoomPtr  (2) destination room ID within bank $8F
     *   +2  bitflag      (2) direction (high byte) + flags (low byte: bit7=elevator)
     *   +4  doorCapCode  (2) closing-door cap tile X (low byte), Y (high byte); not an ASM pointer
     *   +6  screenX      (1) spawn screen X
     *   +7  screenY      (1) spawn screen Y
     *   +8  distFromDoor (2) Samus distance from door edge (0x8000 = default)
     *   +10 entryCode    (2) ASM pointer ($8F) to run on arrival
     */
    enum class DoorEntryKind {
        CONNECTION,
        /** Native door-list slot whose target is only `dw $0000`, not a 12-byte DoorDef. */
        ELEVATOR_PLACEHOLDER,
    }

    data class DoorEntry(
        val destRoomPtr: Int,
        val bitflag: Int,
        val doorCapCode: Int,
        val screenX: Int,
        val screenY: Int,
        val distFromDoor: Int,
        val entryCode: Int,
        /** Raw 16-bit pointer into bank $83 — this is the DoorDef address for WRAM 0x078D. */
        val doorDefPtr: Int = 0,
        val kind: DoorEntryKind = DoorEntryKind.CONNECTION,
    ) {
        val isConnection: Boolean get() = kind == DoorEntryKind.CONNECTION
        val isElevatorPlaceholder: Boolean get() = kind == DoorEntryKind.ELEVATOR_PLACEHOLDER
        val direction: Int get() = (bitflag shr 8) and 0xFF
        val directionName: String get() = if (isElevatorPlaceholder) "Elevator routing" else when (direction and 0x03) {
            0 -> "Right"
            1 -> "Left"
            2 -> "Down"
            3 -> "Up"
            else -> "?"
        }
        val isElevator: Boolean get() = isConnection && (bitflag and 0x80) != 0
    }

    /**
     * Read a single door entry by index from the room's door-out list.
     * doorOutPtr is within bank $8F; each list slot is a 2-byte pointer into bank $83.
     */
    fun parseDoorEntry(doorOutPtr: Int, doorIndex: Int): DoorEntry? {
        if (doorOutPtr == 0 || doorOutPtr == 0xFFFF) return null
        val listPc = snesToPc(BANK_ROOM_DATA or doorOutPtr)
        val ptrOff = listPc + doorIndex * 2
        if (ptrOff + 1 >= romData.size) return null
        val entryPtr = readUInt16At(ptrOff)
        if (entryPtr < 0x8000) return null
        if (entryPtr == ELEVATOR_DOOR_LIST_PLACEHOLDER_PTR) {
            return nativeElevatorPlaceholder(entryPtr)
        }
        val entryPc = snesToPc(BANK_FX or entryPtr)
        if (entryPc + 11 >= romData.size) return null
        val destRoom = readUInt16At(entryPc)
        // Vanilla has a second shared elevator sentinel at $83:A18A. Recognize the
        // record shape so relocated source builds preserve the slot as well.
        if (destRoom == 0) return nativeElevatorPlaceholder(entryPtr)
        if (destRoom < 0x8000 || destRoom == 0xFFFF) return null
        return DoorEntry(
            destRoomPtr = destRoom,
            bitflag = readUInt16At(entryPc + 2),
            doorCapCode = readUInt16At(entryPc + 4),
            screenX = romData[entryPc + 6].toInt() and 0xFF,
            screenY = romData[entryPc + 7].toInt() and 0xFF,
            distFromDoor = readUInt16At(entryPc + 8),
            entryCode = readUInt16At(entryPc + 10),
            doorDefPtr = entryPtr
        )
    }

    private fun nativeElevatorPlaceholder(entryPtr: Int) = DoorEntry(
        destRoomPtr = 0,
        bitflag = 0,
        doorCapCode = 0,
        screenX = 0,
        screenY = 0,
        distFromDoor = 0,
        entryCode = 0,
        doorDefPtr = entryPtr,
        kind = DoorEntryKind.ELEVATOR_PLACEHOLDER,
    )

    /**
     * Parse all door-list slots for a room. Reads until an invalid pointer,
     * retaining native special slots so list indices remain doorway BTS values.
     */
    // ─── Space utilization ───────────────────────────────────────
    data class RoomSpaceUsage(
        val levelDataCompressed: Int,  // compressed bytes in ROM
        val levelDataDecompressed: Int, // decompressed size
        val plmCount: Int,             // number of PLM entries
        val plmBytes: Int,             // plmCount * 6 + 2 (terminator)
        val enemyCount: Int,
        val enemyBytes: Int,           // enemyCount * 16 + 2
        val scrollBytes: Int,          // width * height
        val doorCount: Int,
        val doorBytes: Int,            // doorCount * 12
    )

    fun readRoomSpaceUsage(roomId: Int, stateDataPcOffset: Int? = null): RoomSpaceUsage? {
        val room = readRoomHeader(roomId) ?: return null
        val stateData = stateDataPcOffset?.let(::readStateData).orEmpty()
        val levelDataPtr = stateData["levelDataPtr"] ?: room.levelDataPtr
        val plmSetPtr = stateData["plmSetPtr"] ?: room.plmSetPtr
        val enemySetPtr = stateData["enemySetPtr"] ?: room.enemySetPtr
        val (decompData, compSize) = decompressLZ2WithSize(levelDataPtr)
        val plms = parsePlmSet(plmSetPtr)
        val enemies = parseEnemyPopulation(enemySetPtr)
        val scrollSize = room.width * room.height
        val doors = parseDoorList(room.doorOut).filter { it.isConnection }
        return RoomSpaceUsage(
            levelDataCompressed = compSize,
            levelDataDecompressed = decompData.size,
            plmCount = plms.size,
            plmBytes = plms.size * 6 + 2,
            enemyCount = enemies.size,
            enemyBytes = enemies.size * 16 + 2,
            scrollBytes = scrollSize,
            doorCount = doors.size,
            doorBytes = doors.size * 12,
        )
    }

    private fun areaSavePointer(area: Int): Int? {
        if (area !in 0..7) return null
        val ptrOff = romStartOffset + SAVE_TABLE_PTR_PC + area * 2
        if (ptrOff + 1 >= romData.size) return null
        return (romData[ptrOff].toInt() and 0xFF) or ((romData[ptrOff + 1].toInt() and 0xFF) shl 8)
    }

    /** Resolve one of the engine's eight bank-$80 load-station lists. */
    fun readLoadStationListAddress(area: Int): Int? =
        areaSavePointer(area)?.let { 0x80_0000 or it }

    fun saveEntryCount(area: Int): Int {
        val areaPtr = areaSavePointer(area) ?: return 0
        val nextPtr = ((0..7)
            .mapNotNull { areaSavePointer(it) }
            + LOAD_STATION_DATA_END)
            .filter { it > areaPtr }
            .minOrNull() ?: return 0
        val bytes = nextPtr - areaPtr
        return if (bytes > 0 && bytes % SAVE_ENTRY_SIZE == 0) bytes / SAVE_ENTRY_SIZE else 0
    }

    /**
     * Number of load-station entries that a save-station PLM can address.
     * The game masks the PLM argument with `AND #$0007`, so elevators and
     * debug load points at indices 8+ are not additional save capacity.
     */
    fun saveStationSlotCount(area: Int): Int =
        minOf(saveEntryCount(area), SAVE_STATION_SLOT_COUNT)

    /** Read a save entry for a given area and save index. */
    fun readSaveEntry(area: Int, saveIndex: Int): SaveEntry? {
        if (saveIndex < 0 || saveIndex >= saveEntryCount(area)) return null
        val areaPtr = areaSavePointer(area) ?: return null
        val areaBase = snesToPc(0x800000 or areaPtr)
        val entryOff = areaBase + saveIndex * SAVE_ENTRY_SIZE
        if (entryOff + SAVE_ENTRY_SIZE > romData.size) return null
        return SaveEntry(
            roomId = readU16(romData, entryOff),
            doorPtr = readU16(romData, entryOff + 2),
            doorBts = readU16(romData, entryOff + 4),
            scrollX = readU16(romData, entryOff + 6),
            scrollY = readU16(romData, entryOff + 8),
            samusY = readU16(romData, entryOff + 10),
            samusX = readU16(romData, entryOff + 12),
            pcOffset = entryOff,
        )
    }

    fun parseDoorList(doorOutPtr: Int, maxDoors: Int = 16): List<DoorEntry> {
        val entries = mutableListOf<DoorEntry>()
        for (i in 0 until maxDoors) {
            entries.add(parseDoorEntry(doorOutPtr, i) ?: break)
        }
        return entries
    }

    /**
     * Find all door entries across all rooms that lead to [targetRoomId].
     * Scans every room's door list for entries whose destRoomPtr matches.
     */
    fun findDoorsLeadingTo(targetRoomId: Int): List<DoorEntry> {
        val result = mutableListOf<DoorEntry>()
        for (info in roomCatalog.rooms) {
            val srcId = info.getRoomIdAsInt()
            val srcRoom = readRoomHeader(srcId) ?: continue
            if (srcRoom.doorOut == 0) continue
            val doors = parseDoorList(srcRoom.doorOut)
            for (door in doors) {
                if (!door.isConnection) continue
                if (door.destRoomPtr == targetRoomId) {
                    result.add(door)
                }
            }
        }
        return result
    }

    /**
     * Return the block type (0–15) at (bx, by) in decompressed level data.
     * Level data layout: bytes 0–1 = layer1 size, then 2-byte words per block (type in high nibble of word).
     * Returns null if out of bounds or level data too short.
     */
    fun blockTypeAt(levelData: ByteArray, blocksWide: Int, blocksTall: Int, bx: Int, by: Int): Int? {
        if (levelData.size < 2 || bx < 0 || bx >= blocksWide || by < 0 || by >= blocksTall) return null
        val tileDataStart = 2
        val offset = tileDataStart + (by * blocksWide + bx) * 2
        if (offset + 1 >= levelData.size) return null
        val word = (levelData[offset].toInt() and 0xFF) or ((levelData[offset + 1].toInt() and 0xFF) shl 8)
        return (word shr 12) and 0x0F
    }

    /**
     * Return the BTS byte at (bx, by) in decompressed level data.
     * BTS data starts immediately after the layer1 tile words.
     */
    fun btsAt(levelData: ByteArray, blocksWide: Int, blocksTall: Int, bx: Int, by: Int): Int? {
        if (levelData.size < 2 || bx < 0 || bx >= blocksWide || by < 0 || by >= blocksTall) return null
        val layer1Size = (levelData[0].toInt() and 0xFF) or ((levelData[1].toInt() and 0xFF) shl 8)
        val btsStart = 2 + layer1Size
        val idx = by * blocksWide + bx
        val offset = btsStart + idx
        if (offset >= levelData.size) return null
        return levelData[offset].toInt() and 0xFF
    }

    /**
     * Auto-derive the closing door cap position for a door entering [destRoomId]
     * from direction [direction] (0=Right,1=Left,2=Down,3=Up) at entry screen
     * ([screenX],[screenY]).
     *
     * Scans the destination room's level data for type-9 (door) blocks on the
     * selected screen's entry edge, then picks the topmost/leftmost block.
     * Horizontal cap positions are 1 tile inward; vertical cap positions are
     * 2 tiles inward (the game's
     * SpawnDoorClosingPLM places the cap adjacent to the door opening, not on it).
     * Returns (capY shl 8) or capX as a doorCapCode, or null if no door blocks found.
     */
    fun deriveDoorCapPosition(destRoomId: Int, direction: Int, screenX: Int, screenY: Int): Int? {
        val room = readRoomHeader(destRoomId) ?: return null
        if (room.levelDataPtr == 0) return null
        if (screenX !in 0 until room.width || screenY !in 0 until room.height) return null
        val levelData = try { decompressLZ2(room.levelDataPtr) } catch (_: Exception) { return null }

        val blocksWide = room.width * 16
        val blocksTall = room.height * 16
        val dir = direction and 0x03

        data class DoorBlock(val bx: Int, val by: Int)
        val doorBlocks = mutableListOf<DoorBlock>()

        when (dir) {
            0 -> { // Right: entering from the selected screen's left edge
                val edgeX = screenX * 16
                val screenStartY = screenY * 16
                val screenEndY = screenStartY + 16
                for (by in screenStartY until minOf(screenEndY, blocksTall)) {
                    if (blockTypeAt(levelData, blocksWide, blocksTall, edgeX, by) == 0x9)
                        doorBlocks.add(DoorBlock(edgeX, by))
                }
            }
            1 -> { // Left: entering from the selected screen's right edge
                val edgeX = minOf((screenX + 1) * 16 - 1, blocksWide - 1)
                val screenStartY = screenY * 16
                val screenEndY = screenStartY + 16
                for (by in screenStartY until minOf(screenEndY, blocksTall)) {
                    if (blockTypeAt(levelData, blocksWide, blocksTall, edgeX, by) == 0x9)
                        doorBlocks.add(DoorBlock(edgeX, by))
                }
            }
            2 -> { // Down: entering from the selected screen's top edge
                val edgeY = screenY * 16
                val screenStartX = screenX * 16
                val screenEndX = screenStartX + 16
                for (bx in screenStartX until minOf(screenEndX, blocksWide)) {
                    if (blockTypeAt(levelData, blocksWide, blocksTall, bx, edgeY) == 0x9)
                        doorBlocks.add(DoorBlock(bx, edgeY))
                }
            }
            3 -> { // Up: entering from the selected screen's bottom edge
                val edgeY = minOf((screenY + 1) * 16 - 1, blocksTall - 1)
                val screenStartX = screenX * 16
                val screenEndX = screenStartX + 16
                for (bx in screenStartX until minOf(screenEndX, blocksWide)) {
                    if (blockTypeAt(levelData, blocksWide, blocksTall, bx, edgeY) == 0x9)
                        doorBlocks.add(DoorBlock(bx, edgeY))
                }
            }
        }

        if (doorBlocks.isEmpty()) return null
        val best = doorBlocks.first()
        val capX: Int
        val capY: Int
        when (dir) {
            0 -> { capX = (best.bx + 1).coerceAtMost(blocksWide - 1); capY = best.by }
            1 -> { capX = (best.bx - 1).coerceAtLeast(0);             capY = best.by }
            2 -> { capX = best.bx; capY = (best.by + 2).coerceAtMost(blocksTall - 1) }
            3 -> { capX = best.bx; capY = (best.by - 2).coerceAtLeast(0) }
            else -> { capX = best.bx; capY = best.by }
        }
        return (capY shl 8) or capX
    }

    /**
     * Return the PC offset of a door entry in bank $83, for use when patching.
     * Returns null if the door index is invalid.
     */
    fun doorEntryPcOffset(doorOutPtr: Int, doorIndex: Int): Int? {
        val entry = parseDoorEntry(doorOutPtr, doorIndex)?.takeIf(DoorEntry::isConnection) ?: return null
        val entryPc = snesToPc(BANK_FX or entry.doorDefPtr)
        if (entryPc + 11 >= romData.size) return null
        return entryPc
    }

    data class VanillaDoorMatch(val entryCode: Int, val doorCapCode: Int, val orientation: Int)

    /**
     * Search all vanilla doors across all rooms to find the best match
     * for entering [destRoomId] from direction [direction] (0=R,1=L,2=D,3=U).
     * Optionally prefer a match near ([screenX],[screenY]).
     * Returns entryCode, doorCapCode, and orientation from the best matching vanilla door.
     */
    fun findVanillaDoorMatch(destRoomId: Int, direction: Int, screenX: Int = -1, screenY: Int = -1): VanillaDoorMatch? {
        data class Candidate(val door: DoorEntry, val srcRoom: Int)
        val candidates = mutableListOf<Candidate>()

        // Scan all SM room banks: $8F (Crateria/Brinstar), $A1 (Norfair/WS/Maridia), $CE (Tourian/Ceres)
        val roomRanges = listOf(0x91F8..0x9FFF, 0xA011..0xAFFF, 0xC98E..0xCFFF, 0xD95A..0xDFFF)
        for (range in roomRanges) {
            for (roomId in range) {
                val room = readRoomHeader(roomId) ?: continue
                if (room.width !in 1..16 || room.height !in 1..16) continue
                val doors = parseDoorList(room.doorOut)
                for (door in doors) {
                    if (!door.isConnection) continue
                    if (door.destRoomPtr == destRoomId && (door.direction and 0x03) == (direction and 0x03)) {
                        candidates.add(Candidate(door, roomId))
                    }
                }
            }
        }

        if (candidates.isEmpty()) return null

        val best = if (screenX < 0 || screenY < 0) candidates.first()
        else candidates.sortedBy {
            kotlin.math.abs(it.door.screenX - screenX) + kotlin.math.abs(it.door.screenY - screenY)
        }.first()

        return VanillaDoorMatch(best.door.entryCode, best.door.doorCapCode, best.door.direction)
    }

    fun findVanillaEntryCode(destRoomId: Int, direction: Int, screenX: Int = -1, screenY: Int = -1): Int {
        return findVanillaDoorMatch(destRoomId, direction, screenX, screenY)?.entryCode ?: 0x0000
    }

    /**
     * Door cap colors from PLM type IDs.
     * Door caps in SM are PLMs placed at door positions. The PLM ID determines color:
     *   $C842/$C848 = Blue (beam)
     *   $C85A/$C860 = Red/Pink (5 missiles)
     *   $C866/$C86C = Green (super missile)
     *   $C872/$C878 = Yellow (power bomb)
     * Returns ARGB color or null if not a door cap PLM.
     */

    // ─── Minimap / Pause Screen Map ──────────────────────────────────

    /**
     * Read the minimap tile data for a given area (0-6).
     *
     * Vanilla ROM layout: each area has 0x1000 bytes stored as two 32×32 halves.
     * Left half (x=0..31) at offset base, right half (x=32..63) at base+0x800.
     * Each tile is a 16-bit LE word at: halfBase + ((y+1) * 32 + (x % 32)) * 2
     *
     * Some expanded ROMs relocate the pause-map data near the end of the ROM.
     * The detected layout keeps the SNES BG-map ordering there: left 32×32
     * half followed by right 32×32 half.
     */
    fun readMinimapTiles(area: Int): MinimapData {
        require(area in 0 until MinimapData.NUM_AREAS) { "Invalid area: $area" }
        expandedMinimapPc(area)?.let { basePc ->
            val tiles = IntArray(MinimapData.TILE_COUNT)
            for (y in 0 until MinimapData.MAP_HEIGHT) {
                for (x in 0 until MinimapData.MAP_WIDTH) {
                    val offset = expandedMinimapTilePc(basePc, x, y)
                    if (offset + 1 < romData.size) {
                        tiles[y * MinimapData.MAP_WIDTH + x] = readU16(romData, offset)
                    }
                }
            }
            return MinimapData(area, tiles)
        }

        val basePc = snesToPc(readMinimapTilemapAddress(area))
        val tiles = IntArray(MinimapData.TILE_COUNT)

        for (y in 0 until MinimapData.MAP_HEIGHT) {
            for (x in 0 until MinimapData.MAP_WIDTH) {
                val offset = basePc + MinimapData.storageWordIndex(x, y) * 2
                if (offset + 1 < romData.size) {
                    tiles[y * MinimapData.MAP_WIDTH + x] = readU16(romData, offset)
                }
            }
        }
        return MinimapData(area, tiles)
    }

    /**
     * Read the 256 minimap 4bpp tile graphics from the pause-map graphics sheet.
     * Returns a 256-element array where each element is an IntArray of 64 pixel values (0-15).
     * Pixel layout is row-major: pixels[row * 8 + col].
     */
    fun readMinimapTileGraphics(): Array<IntArray> {
        val base = romStartOffset + PAUSE_MAP_GFX_PC
        return Array(256) { tileIdx ->
            val offset = base + tileIdx * RomConstants.BYTES_PER_4BPP_TILE
            val pixels = IntArray(64)
            for (row in 0 until 8) {
                val bp0 = if (offset + row * 2 < romData.size) romData[offset + row * 2].toInt() and 0xFF else 0
                val bp1 = if (offset + row * 2 + 1 < romData.size) romData[offset + row * 2 + 1].toInt() and 0xFF else 0
                val bp2 = if (offset + 16 + row * 2 < romData.size) romData[offset + 16 + row * 2].toInt() and 0xFF else 0
                val bp3 = if (offset + 16 + row * 2 + 1 < romData.size) romData[offset + 16 + row * 2 + 1].toInt() and 0xFF else 0
                for (col in 0 until 8) {
                    val bit = 7 - col
                    pixels[row * 8 + col] = ((bp0 shr bit) and 1) or
                        (((bp1 shr bit) and 1) shl 1) or
                        (((bp2 shr bit) and 1) shl 2) or
                        (((bp3 shr bit) and 1) shl 3)
                }
            }
            pixels
        }
    }

    /** SNES address of the pause-map 4bpp tile sheet consumed by [readMinimapTileGraphics]. */
    fun readMinimapTileGraphicsAddress(): Int = pcToSnes(romStartOffset + PAUSE_MAP_GFX_PC)

    // ─── Layer 2 / BG Data ─────────────────────────────────────────────

    /**
     * Execute the room's library-background commands far enough to reconstruct
     * its static BG2 nametable.
     *
     * The engine stores 32×32 screen blocks consecutively in VRAM. Normal rooms
     * use two blocks (64×32); Kraid uses four (64×64). Door-dependent programs
     * select one transfer by incoming DDB. When no DDB is supplied, the first
     * variant is used as a deterministic editor preview. Runtime-generated boss
     * tilemaps whose source WRAM was not populated by the program fail closed.
     */
    fun readBgTilemapLayout(
        bgDataPtr: Int,
        incomingDoorDefPtr: Int? = null,
    ): BackgroundTilemap? = parseLibraryBackground(bgDataPtr)?.let { readBgTilemapLayout(it, incomingDoorDefPtr) }

    internal fun readBgTilemapLayout(
        program: LibraryBackgroundProgram,
        incomingDoorDefPtr: Int?,
    ): BackgroundTilemap? {
        val wram = ByteArray(0x10000)
        val wramKnown = BooleanArray(0x10000)
        // Four 32×32 screen blocks, spanning VRAM word addresses $4000..$4FFF.
        val vram = ByteArray(0x2000)
        val vramKnown = BooleanArray(0x2000)
        val unknownTransfers = BooleanArray(0x2000)
        val selectedDoor = incomingDoorDefPtr ?: program.commands.firstNotNullOfOrNull { command ->
            command.doorDefPtr.takeIf { command.type == LibraryBackgroundCommandType.DOOR_DEPENDENT_TRANSFER }
        }

        fun sourceBytes(address: Int, size: Int): ByteArray? {
            if (size <= 0) return null
            val bank = (address ushr 16) and 0xFF
            val offset = address and 0xFFFF
            if (bank == 0x7E || bank == 0x7F) {
                if (bank != 0x7E || offset + size > wram.size) return null
                if ((offset until offset + size).any { !wramKnown[it] }) return null
                return wram.copyOfRange(offset, offset + size)
            }
            if (bank < 0x80 || offset < 0x8000) return null
            val pc = runCatching { snesToPc(address) }.getOrNull() ?: return null
            if (pc < 0 || pc + size > romData.size) return null
            return romData.copyOfRange(pc, pc + size)
        }

        fun transfer(sourceAddress: Int, destination: Int, size: Int) {
            val transferStart = destination
            val transferEnd = destination + (size / 2)
            val overlapStart = maxOf(transferStart, 0x4000)
            val overlapEnd = minOf(transferEnd, 0x5000)
            if (overlapStart >= overlapEnd) return
            val sourceStart = (overlapStart - transferStart) * 2
            val destinationStart = (overlapStart - 0x4000) * 2
            val byteCount = (overlapEnd - overlapStart) * 2
            val source = sourceBytes(sourceAddress, size)
            unknownTransfers.fill(source == null, destinationStart, destinationStart + byteCount)
            if (source == null) return
            source.copyInto(vram, destinationStart, sourceStart, sourceStart + byteCount)
            for (index in destinationStart until destinationStart + byteCount) vramKnown[index] = true
        }

        fun clearBlocks(firstBlock: Int, blockCount: Int) {
            val start = firstBlock * 0x800
            val end = start + blockCount * 0x800
            unknownTransfers.fill(false, start, end)
            for (offset in start until end step 2) {
                vram[offset] = 0x38
                vram[offset + 1] = 0x03
                vramKnown[offset] = true
                vramKnown[offset + 1] = true
            }
        }

        for (command in program.commands) {
            when (command.type) {
                LibraryBackgroundCommandType.DECOMPRESS -> {
                    val source = command.sourceAddress ?: continue
                    val destination = command.wramDestination ?: continue
                    val decoded = runCatching { decompressLZ2(source) }.getOrNull() ?: continue
                    if (destination + decoded.size > wram.size) continue
                    decoded.copyInto(wram, destination)
                    for (index in destination until destination + decoded.size) wramKnown[index] = true
                }

                LibraryBackgroundCommandType.TRANSFER,
                LibraryBackgroundCommandType.TRANSFER_AND_SET_BG3_BASE,
                -> transfer(
                    command.sourceAddress ?: continue,
                    command.vramDestination ?: continue,
                    command.size ?: continue,
                )

                LibraryBackgroundCommandType.DOOR_DEPENDENT_TRANSFER -> {
                    if (command.doorDefPtr == selectedDoor) {
                        transfer(
                            command.sourceAddress ?: continue,
                            command.vramDestination ?: continue,
                            command.size ?: continue,
                        )
                    }
                }

                LibraryBackgroundCommandType.CLEAR_BG2_TILEMAP -> clearBlocks(firstBlock = 2, blockCount = 2)
                LibraryBackgroundCommandType.CLEAR_KRAID_LAYER2 -> clearBlocks(firstBlock = 0, blockCount = 4)
                else -> Unit
            }
        }

        val knownBlocks = (0 until 4).filter { block ->
            val start = block * 0x800
            (start until start + 0x800).all { vramKnown[it] }
        }
        if (knownBlocks.isEmpty()) return null
        val fourScreen = knownBlocks.any { it < 2 }
        val widthTiles = if (knownBlocks.size == 1) 32 else 64
        val heightTiles = if (fourScreen) 64 else 32
        val baseBlock = when {
            fourScreen -> 0
            widthTiles == 32 -> knownBlocks.first()
            else -> 2
        }
        val words = IntArray(widthTiles * heightTiles)
        val horizontalBlocks = widthTiles / 32
        val verticalBlocks = heightTiles / 32
        val nativeBlocks = mutableListOf<Int>()
        for (blockY in 0 until verticalBlocks) {
            for (blockX in 0 until horizontalBlocks) {
                val block = baseBlock + blockY * 2 + blockX
                nativeBlocks += block
                val sourceStart = block * 0x800
                for (localY in 0 until 32) {
                    for (localX in 0 until 32) {
                        val sourceOffset = sourceStart + (localY * 32 + localX) * 2
                        if (!vramKnown[sourceOffset] || !vramKnown[sourceOffset + 1]) continue
                        val destinationIndex = (blockY * 32 + localY) * widthTiles + blockX * 32 + localX
                        words[destinationIndex] =
                            (vram[sourceOffset].toInt() and 0xFF) or
                                ((vram[sourceOffset + 1].toInt() and 0xFF) shl 8)
                    }
                }
            }
        }
        val editableBlocks = nativeBlocks.takeIf { blocks ->
            blocks.all { block ->
                block in knownBlocks && (block * 0x800 until (block + 1) * 0x800).none { unknownTransfers[it] }
            }
        }.orEmpty()
        return BackgroundTilemap(words, widthTiles, heightTiles, editableBlocks)
    }

    /** Backwards-compatible word-only view; prefer [readBgTilemapLayout] for dimensions. */
    fun readBgTilemap(bgDataPtr: Int): IntArray? = readBgTilemapLayout(bgDataPtr)?.words

    /**
     * Read embedded Layer 2 tile data from decompressed level data.
     * Embedded Layer 2 data, when present, is stored after Layer 1 and BTS in the
     * same metatile word format. The state scroll-factor bytes control motion; they
     * do not determine whether this payload exists.
     */
    fun readEmbeddedLayer2(levelData: ByteArray, blocksWide: Int, blocksTall: Int): IntArray? {
        if (blocksWide <= 0 || blocksTall <= 0) return null
        val totalBlocks = blocksWide * blocksTall
        val layer2Start = embeddedLayer2StartOffset(levelData, totalBlocks) ?: return null

        val words = IntArray(totalBlocks)
        for (i in 0 until totalBlocks) {
            val offset = layer2Start + i * 2
            val lo = levelData[offset].toInt() and 0xFF
            val hi = levelData[offset + 1].toInt() and 0xFF
            words[i] = (hi shl 8) or lo
        }
        return words
    }

    // ─── Layer 3 FX ──────────────────────────────────────────────────

    /**
     * Layer 3 tilemap entry: tile index (0-255) + draw method (flip/palette).
     */
    data class L3TilemapEntry(val tile: Int, val hFlip: Boolean, val vFlip: Boolean, val palette: Int)

    /**
     * Read the Layer 3 tilemap for a given fxType.
     * The pointer table at ROM PC 0x1ABF0, indexed by fxType, gives a 16-bit
     * pointer in bank $8A to the tilemap data. Each entry is 2 bytes:
     * [tile_index, draw_method] where draw_method bit 6=hFlip, bit 7=vFlip,
     * bits 2-4=palette.
     */
    fun readLayer3Tilemap(fxType: Int): List<L3TilemapEntry>? {
        if (fxType < 0 || fxType >= 0x30) return null
        val tableBase = RomConstants.L3_POINTER_TABLE_PC
        if (tableBase + fxType + 1 >= romData.size) return null
        val lo = romData[romStartOffset + tableBase + fxType].toInt() and 0xFF
        val hi = romData[romStartOffset + tableBase + fxType + 1].toInt() and 0xFF
        val snesAddr = 0x8A0000 or (hi shl 8) or lo
        val pc = snesToPc(snesAddr)
        val dataSize = RomConstants.L3_TILEMAP_SIZE * 2
        if (pc + dataSize > romData.size) return null

        return List(RomConstants.L3_TILEMAP_SIZE) { i ->
            val tile = romData[pc + i * 2].toInt() and 0xFF
            val dm = romData[pc + i * 2 + 1].toInt() and 0xFF
            L3TilemapEntry(
                tile = tile,
                hFlip = (dm and 0x40) != 0,
                vFlip = (dm and 0x80) != 0,
                palette = (dm shr 2) and 0x07
            )
        }
    }

    /**
     * Render a Layer 3 image for a given fxType.
     * Returns an ARGB pixel array (width × height) where width=256, height=264
     * (32 tiles × 8px = 256, 33 tiles × 8px = 264).
     * Color 0 is transparent; colors 1-3 use the provided 3-color palette.
     * If palette is null, a default white gradient is used.
     */
    fun renderLayer3Image(fxType: Int, palette: IntArray? = null): IntArray? {
        val tilemap = readLayer3Tilemap(fxType) ?: return null
        val width = RomConstants.L3_TILEMAP_COLS * 8   // 256
        val height = RomConstants.L3_TILEMAP_ROWS * 8  // 264

        // Load base 2bpp tiles (256 tiles at D3200)
        val baseTiles = Array(256) {
            tileDecoder.decode2bppTileIndices(
                romData,
                romStartOffset + RomConstants.L3_BASE_GFX_PC + it * 16,
            )
        }

        // Apply the first native animated-FX frame at its actual BG3 VRAM tile range.
        val replacement = RomConstants.L3_REPLACEMENT_GFX[fxType]
        if (replacement != null) {
            for (t in 0 until replacement.tileCount) {
                baseTiles[replacement.firstTile + t] = tileDecoder.decode2bppTileIndices(
                    romData,
                    romStartOffset + replacement.firstFramePc + t * 16,
                )
            }
        }

        // Default palette: transparent + 3 levels of white
        val pal = palette ?: intArrayOf(0x00000000, 0x40FFFFFF.toInt(), 0x60FFFFFF, 0x80FFFFFF.toInt())

        val pixels = IntArray(width * height)
        for (i in tilemap.indices) {
            val entry = tilemap[i]
            val tileX = (i % RomConstants.L3_TILEMAP_COLS) * 8
            val tileY = (i / RomConstants.L3_TILEMAP_COLS) * 8
            val tilePixels = baseTiles[entry.tile]

            for (py in 0 until 8) {
                for (px in 0 until 8) {
                    val srcX = if (entry.hFlip) 7 - px else px
                    val srcY = if (entry.vFlip) 7 - py else py
                    val colorIdx = tilePixels[srcY * 8 + srcX]
                    val color = pal[colorIdx]
                    if (color != 0) {
                        val destX = tileX + px
                        val destY = tileY + py
                        if (destX < width && destY < height) {
                            pixels[destY * width + destX] = color
                        }
                    }
                }
            }
        }
        return pixels
    }

    /**
     * Read the map station reveal data for a given area.
     * 256 bytes arranged as two 32×32 pages, four bytes per row, MSB first.
     */
    fun readMapStationData(area: Int): MapStationData {
        require(area in 0 until MinimapData.NUM_AREAS) { "Invalid area: $area" }
        val basePc = snesToPc(readMapStationDataAddress(area))
        val revealed = BooleanArray(MinimapData.TILE_COUNT)

        for (y in 0 until MinimapData.MAP_HEIGHT) {
            for (x in 0 until MinimapData.MAP_WIDTH) {
                val (byteOffset, mask) = MinimapData.mapDataByteAndMask(x, y)
                val offset = basePc + byteOffset
                if (offset < romData.size) {
                    revealed[y * MinimapData.MAP_WIDTH + x] =
                        (romData[offset].toInt() and mask) != 0
                }
            }
        }
        return MapStationData(area, revealed)
    }

    /** Resolve the bank-$B5 tilemap through the engine's 24-bit area pointer table. */
    fun readMinimapTilemapAddress(area: Int): Int {
        require(area in 0 until MinimapData.NUM_AREAS) { "Invalid area: $area" }
        val tablePc = snesToPc(MinimapData.AREA_MAP_POINTER_TABLE)
        return readUInt24At(tablePc + area * 3)
    }

    /** Resolve the bank-$82 map-station reveal mask through MapData.pointers. */
    fun readMapStationDataAddress(area: Int): Int {
        require(area in 0 until MinimapData.NUM_AREAS) { "Invalid area: $area" }
        val tablePc = snesToPc(MinimapData.MAP_DATA_POINTER_TABLE)
        return 0x82_0000 or readUInt16At(tablePc + area * 2)
    }

    /**
     * Write minimap tile data back into ROM bytes.
     * Returns a list of (pcOffset, byte) pairs for the changed bytes.
     */
    fun writeMinimapTiles(data: MinimapData): List<Pair<Int, Byte>> {
        require(compatibilityReport.supportedForEditing) {
            "Minimap writes require SMEDIT's supported standard ROM layout"
        }

        require(data.area in 0 until MinimapData.NUM_AREAS) { "Invalid area: ${data.area}" }
        require(data.tiles.size == MinimapData.TILE_COUNT) {
            "Minimap area ${data.area} must contain ${MinimapData.TILE_COUNT} tiles"
        }
        val basePc = snesToPc(readMinimapTilemapAddress(data.area))
        val patches = mutableListOf<Pair<Int, Byte>>()

        for (y in 0 until MinimapData.MAP_HEIGHT) {
            for (x in 0 until MinimapData.MAP_WIDTH) {
                val offset = basePc + MinimapData.storageWordIndex(x, y) * 2
                val word = data.getTile(x, y)
                patches.add(offset to (word and 0xFF).toByte())
                patches.add((offset + 1) to ((word shr 8) and 0xFF).toByte())
            }
        }
        return patches
    }

    private fun expandedMinimapPc(area: Int): Int? {
        if (area !in 0 until MinimapData.NUM_AREAS) return null
        val base = romStartOffset + EXPANDED_MINIMAP_BASE_PC
        val end = base + MinimapData.NUM_AREAS * EXPANDED_MINIMAP_AREA_BYTES
        if (end > romData.size) return null
        if (!hasExpandedMinimapLayout(base)) return null
        return base + (MinimapData.NUM_AREAS - 1 - area) * EXPANDED_MINIMAP_AREA_BYTES
    }

    private fun expandedMinimapTilePc(basePc: Int, x: Int, y: Int): Int {
        val halfBase = if (x < 32) basePc else basePc + 0x800
        return halfBase + (y * 32 + (x % 32)) * 2
    }

    private fun hasExpandedMinimapLayout(basePc: Int): Boolean {
        for (area in 0 until MinimapData.NUM_AREAS) {
            val areaPc = basePc + area * EXPANDED_MINIMAP_AREA_BYTES
            if (!looksLikeExpandedMinimapBlock(areaPc)) return false
        }
        return true
    }

    private fun looksLikeExpandedMinimapBlock(pc: Int): Boolean {
        if (pc < 0 || pc + EXPANDED_MINIMAP_AREA_BYTES > romData.size) return false
        var emptyTiles = 0
        var knownTiles = 0
        var nonZero = 0
        for (i in 0 until MinimapData.TILE_COUNT) {
            val word = readU16(romData, pc + i * 2)
            val tile = MinimapData.tileIndex(word)
            if (tile == MinimapTiles.EMPTY) emptyTiles++
            if (tile in EXPANDED_MINIMAP_COMMON_TILES) knownTiles++
            if (word != 0) nonZero++
        }
        return nonZero > 0 &&
            emptyTiles >= MinimapData.TILE_COUNT / 4 &&
            knownTiles >= MinimapData.TILE_COUNT / 3
    }

    /**
     * Write map station reveal data back into ROM bytes.
     */
    fun writeMapStationData(data: MapStationData): List<Pair<Int, Byte>> {
        require(compatibilityReport.supportedForEditing) {
            "Map-station writes require SMEDIT's supported standard ROM layout"
        }
        require(data.area in 0 until MinimapData.NUM_AREAS) { "Invalid area: ${data.area}" }
        require(data.revealed.size == MinimapData.TILE_COUNT) {
            "Map-station area ${data.area} must contain ${MinimapData.TILE_COUNT} flags"
        }
        val basePc = snesToPc(readMapStationDataAddress(data.area))
        val patches = mutableListOf<Pair<Int, Byte>>()

        val packed = ByteArray(MinimapData.MAP_STATION_DATA_SIZE)
        for (y in 0 until MinimapData.MAP_HEIGHT) {
            for (x in 0 until MinimapData.MAP_WIDTH) {
                if (data.isRevealed(x, y)) {
                    val (byteOffset, mask) = MinimapData.mapDataByteAndMask(x, y)
                    packed[byteOffset] = (packed[byteOffset].toInt() or mask).toByte()
                }
            }
        }
        packed.forEachIndexed { index, byte -> patches.add((basePc + index) to byte) }
        return patches
    }

    companion object {
        /** Shared native sentinel used inside door lists; its target contains only `dw $0000`. */
        const val ELEVATOR_DOOR_LIST_PLACEHOLDER_PTR = 0x88FC
        private const val PAUSE_MAP_GFX_PC = 0x1B0000
        // Structurally detected read-only layout observed in expanded ROMs.
        private const val EXPANDED_MINIMAP_BASE_PC = 0x3F9000
        private const val EXPANDED_MINIMAP_AREA_BYTES = MinimapData.TILE_COUNT * 2
        private val EXPANDED_MINIMAP_COMMON_TILES = setOf(
            MinimapTiles.EMPTY,
            MinimapTiles.ROOM_OPEN,
            MinimapTiles.WALLS_TBLR,
            MinimapTiles.WALLS_TBL,
            MinimapTiles.WALLS_TB,
            MinimapTiles.WALLS_LR,
            MinimapTiles.WALLS_TLR,
            MinimapTiles.WALLS_TL,
            MinimapTiles.WALL_TOP,
            MinimapTiles.WALL_RIGHT,
            MinimapTiles.WALL_BOTTOM,
            MinimapTiles.DIAG_BL,
            MinimapTiles.DIAG_TL,
            MinimapTiles.DIAG_BR,
            MinimapTiles.DIAG_TR,
            MinimapTiles.WALLS_TBLR_B,
            MinimapTiles.WALLS_TLR_B,
            MinimapTiles.WALLS_TLR_C,
            MinimapTiles.WALLS_TBLR_C,
            MinimapTiles.ITEM_OPEN,
            MinimapTiles.ITEM_WALL_TOP,
            MinimapTiles.ITEM_WALL_BOTTOM,
            MinimapTiles.ITEM_WALL_LEFT,
            MinimapTiles.ITEM_WALL_RIGHT,
            MinimapTiles.ELEVATOR_SHAFT,
            MinimapTiles.ELEVATOR,
        )

        // ─── Item PLM catalog ──────────────────────────────────────
        data class ItemDef(val name: String, val shortLabel: String, val chozoId: Int, val visibleId: Int, val hiddenId: Int)

        val ITEM_DEFS = listOf(
            //                               chozoId  visibleId hiddenId
            ItemDef("Energy Tank",   "ET", 0xEF2B, 0xEED7, 0xEF7F),
            ItemDef("Missile",       "Mi", 0xEF2F, 0xEEDB, 0xEF83),
            ItemDef("Super Missile", "Su", 0xEF33, 0xEEDF, 0xEF87),
            ItemDef("Power Bomb",    "PB", 0xEF37, 0xEEE3, 0xEF8B),
            ItemDef("Bomb",          "Bo", 0xEF3B, 0xEEE7, 0xEF8F),
            ItemDef("Charge Beam",   "Ch", 0xEF3F, 0xEEEB, 0xEF93),
            ItemDef("Ice Beam",      "Ic", 0xEF43, 0xEEEF, 0xEF97),
            ItemDef("Hi-Jump Boots", "HJ", 0xEF47, 0xEEF3, 0xEF9B),
            ItemDef("Speed Booster", "Sp", 0xEF4B, 0xEEF7, 0xEF9F),
            ItemDef("Wave Beam",     "Wa", 0xEF4F, 0xEEFB, 0xEFA3),
            ItemDef("Spazer",        "Sz", 0xEF53, 0xEEFF, 0xEFA7),
            ItemDef("Spring Ball",   "SB", 0xEF57, 0xEF03, 0xEFAB),
            ItemDef("Varia Suit",    "Va", 0xEF5B, 0xEF07, 0xEFAF),
            ItemDef("Gravity Suit",  "Gr", 0xEF5F, 0xEF0B, 0xEFB3),
            ItemDef("X-Ray Scope",   "XR", 0xEF63, 0xEF0F, 0xEFB7),
            ItemDef("Plasma Beam",   "Pl", 0xEF67, 0xEF13, 0xEFBB),
            ItemDef("Grapple Beam",  "Gp", 0xEF6B, 0xEF17, 0xEFBF),
            ItemDef("Space Jump",    "SJ", 0xEF6F, 0xEF1B, 0xEFC3),
            ItemDef("Screw Attack",  "SA", 0xEF73, 0xEF1F, 0xEFC7),
            ItemDef("Morph Ball",    "MB", 0xEF77, 0xEF23, 0xEFCB),
            ItemDef("Reserve Tank",  "RT", 0xEF7B, 0xEF27, 0xEFCF),
        )

        private val plmToItemName: Map<Int, String> = buildMap {
            for (item in ITEM_DEFS) {
                put(item.chozoId,  "${item.name} (Chozo)")
                put(item.visibleId, "${item.name} (Visible)")
                put(item.hiddenId, "${item.name} (Hidden)")
            }
        }

        fun itemNameForPlm(plmId: Int): String? = plmToItemName[plmId]
        fun isItemPlm(plmId: Int): Boolean = plmId in plmToItemName

        /**
         * Serialize a PLM entry list to a flat byte list (id-lo, id-hi, x, y, param-lo, param-hi per
         * entry, terminated by 0x0000). This is the inverse of [RomParser.parsePlmSet].
         */
        fun serializePlmSet(plms: List<PlmEntry>): List<Int> = buildList {
            for (plm in plms) {
                add(plm.id and 0xFF)
                add((plm.id ushr 8) and 0xFF)
                add(plm.x and 0xFF)
                add(plm.y and 0xFF)
                add(plm.param and 0xFF)
                add((plm.param ushr 8) and 0xFF)
            }
            add(0)
            add(0)
        }

        private val EXPANSION_ITEM_NAMES = setOf("Energy Tank", "Missile", "Super Missile", "Power Bomb")

        private val upgradeItemPlmIds: Set<Int> = buildSet {
            for (item in ITEM_DEFS) {
                if (item.name !in EXPANSION_ITEM_NAMES) {
                    add(item.chozoId); add(item.visibleId); add(item.hiddenId)
                }
            }
        }

        /**
         * Upgrade items (Bombs through Reserve Tank) use instruction $8764 to dynamically
         * load graphics into one of 4 CRE VRAM slots (metatiles 0x8E-0x95). The slot
         * counter at $7E:1C2D cycles 0→2→4→6 via AND #$0006, so only 4 unique upgrade
         * item graphics can coexist per room. The 5th overwrites the 1st.
         *
         * Expansion items (ETank, Missile, Super, PBomb) use hardcoded CRE metatiles
         * (0x4A-0x51) and do NOT consume these slots.
         */
        fun isUpgradeItemPlm(plmId: Int): Boolean = plmId in upgradeItemPlmIds

        // ─── Station / special PLM catalog ──────────────────────────
        data class StationPlmDef(val name: String, val shortLabel: String, val plmId: Int, val defaultParam: Int)

        val STATION_PLMS = listOf(
            StationPlmDef("Save Point",            "Sv", 0xB76F, 0x8000),
            StationPlmDef("Energy Refill",          "ER", 0xB6DF, 0x0000),
            StationPlmDef("Missile Refill",         "MR", 0xB6EB, 0x0000),
            StationPlmDef("Mapping Station",        "Mp", 0xB6D3, 0x0000),
            StationPlmDef("Elevator Base",          "El", 0xB70B, 0x0000),
        )
        val BEAM_REFILL_STATION = StationPlmDef("Beam Ammo Refill", "BR", BeamAmmoPatch.STATION_PLM, 0)

        // ─── Save station spawn data ──────────────────────────────────
        // Load-station table (often called AreaSave by tools): pointer table at PC $44B5,
        // 8 area pointers. Each area has N 14-byte entries:
        //   +$00: Room ID (2B)     +$02: Door Ptr (2B)     +$04: Door BTS (2B)
        //   +$06: Scroll X (2B)   +$08: Scroll Y (2B)
        //   +$0A: Samus Y (2B)   +$0C: Samus X (2B)
        const val SAVE_TABLE_PTR_PC = 0x0044B5
        const val SAVE_ENTRY_SIZE = 14
        const val SAVE_STATION_SLOT_COUNT = 8
        /** Bank-$80 address immediately after the final retail debug load-station entry. */
        const val LOAD_STATION_DATA_END = 0xCD07

        data class SaveEntry(
            val roomId: Int, val doorPtr: Int, val doorBts: Int,
            val scrollX: Int, val scrollY: Int,
            val samusY: Int, val samusX: Int,
            val pcOffset: Int,
        )

        // ─── Gate PLM catalog ───────────────────────────────────────
        data class GatePlmDef(val name: String, val plmId: Int, val param: Int)

        val GATE_PLMS = listOf(
            GatePlmDef("Gate: Blue (left)",    0xC836, 0x00),
            GatePlmDef("Gate: Blue (right)",   0xC836, 0x02),
            GatePlmDef("Gate: Red (left)",     0xC836, 0x04),
            GatePlmDef("Gate: Red (right)",    0xC836, 0x06),
            GatePlmDef("Gate: Green (left)",   0xC836, 0x08),
            GatePlmDef("Gate: Green (right)",  0xC836, 0x0A),
            GatePlmDef("Gate: Yellow (left)",  0xC836, 0x0C),
            GatePlmDef("Gate: Yellow (right)", 0xC836, 0x0E),
            GatePlmDef("Gate Body (closed)",   0xC82A, 0x8000),
        )

        fun stationNameForPlm(plmId: Int): String? =
            if (plmId == BEAM_REFILL_STATION.plmId) BEAM_REFILL_STATION.name
            else STATION_PLMS.find { it.plmId == plmId }?.name

        fun gateNameForPlm(plmId: Int, param: Int): String? {
            if (plmId == 0xC836 || plmId == 0xC83A) {
                val name = GATE_PLMS.find { it.plmId == 0xC836 && it.param == (param and 0xFF) }?.name ?: return null
                return if (plmId == 0xC83A) "$name · Upward" else name
            }
            if (plmId == 0xC82A) return "Gate Body (closed)"
            if (plmId == 0xC826) return "Gate Body (open)"
            if (plmId == 0xC832) return "Gate Body (up, closed)"
            if (plmId == 0xC82E) return "Gate Body (up, open)"
            return null
        }

        fun isStationPlm(plmId: Int): Boolean = stationNameForPlm(plmId) != null
        fun isRefillStationPlm(plmId: Int): Boolean =
            plmId == 0xB6DF || plmId == 0xB6EB || plmId == BeamAmmoPatch.STATION_PLM
        fun isGatePlm(plmId: Int): Boolean = plmId in listOf(0xC826, 0xC82A, 0xC82E, 0xC832, 0xC836, 0xC83A)
        fun isDoorCapPlm(plmId: Int): Boolean = doorCapColor(plmId) != null
        fun isScrollPlm(plmId: Int): Boolean =
            plmId == 0xB703 || plmId == 0xB63B || plmId == 0xB647 ||
            plmId == 0xB63F || plmId == 0xB643

        // ─── Door Cap PLM catalog ─────────────────────────────────
        data class DoorCapDef(val name: String, val color: String, val direction: String, val plmId: Int)

        val DOOR_CAP_PLMS = listOf(
            DoorCapDef("Blue Left",    "Blue",   "Left",  0xC8A2),
            DoorCapDef("Blue Right",   "Blue",   "Right", 0xC8A8),
            DoorCapDef("Blue Up",      "Blue",   "Up",    0xC8AE),
            DoorCapDef("Blue Down",    "Blue",   "Down",  0xC8B4),
            DoorCapDef("Red Left",     "Red",    "Left",  0xC88A),
            DoorCapDef("Red Right",    "Red",    "Right", 0xC890),
            DoorCapDef("Red Up",       "Red",    "Up",    0xC896),
            DoorCapDef("Red Down",     "Red",    "Down",  0xC89C),
            DoorCapDef("Green Left",   "Green",  "Left",  0xC872),
            DoorCapDef("Green Right",  "Green",  "Right", 0xC878),
            DoorCapDef("Green Up",     "Green",  "Up",    0xC87E),
            DoorCapDef("Green Down",   "Green",  "Down",  0xC884),
            DoorCapDef("Yellow Left",  "Yellow", "Left",  0xC85A),
            DoorCapDef("Yellow Right", "Yellow", "Right", 0xC860),
            DoorCapDef("Yellow Up",    "Yellow", "Up",    0xC866),
            DoorCapDef("Yellow Down",  "Yellow", "Down",  0xC86C),
            DoorCapDef("Grey Left",    "Grey",   "Left",  0xC842),
            DoorCapDef("Grey Right",   "Grey",   "Right", 0xC848),
            DoorCapDef("Grey Up",      "Grey",   "Up",    0xC84E),
            DoorCapDef("Grey Down",    "Grey",   "Down",  0xC854),
        )

        fun doorCapDefFor(plmId: Int): DoorCapDef? =
            if (plmId == SmEditGreyDoors.BOMB_TORIZO_CAP) DoorCapDef("Bomb Torizo Grey", "Grey", "Right", plmId)
            else DOOR_CAP_PLMS.find { it.plmId == plmId }

        fun doorCapNameForPlm(plmId: Int): String? = doorCapDefFor(plmId)?.let { "Door Cap: ${it.name}" }

        fun plmDisplayName(plmId: Int, param: Int = 0): String {
            if (ShotSwitch.isSwitch(plmId)) return "${ShotSwitch.trigger(plmId).label} switch"
            itemNameForPlm(plmId)?.let { return it }
            stationNameForPlm(plmId)?.let { return it }
            gateNameForPlm(plmId, param)?.let { return it }
            doorCapNameForPlm(plmId)?.let { return it }
            scrollPlmName(plmId)?.let { return it }
            return "PLM 0x${plmId.toString(16).uppercase().padStart(4, '0')}"
        }

        fun scrollPlmName(plmId: Int): String? = when (plmId) {
            0xB703 -> "Scroll trigger"
            0xB63B -> "Scroll ext →"
            0xB647 -> "Scroll ext ↑"
            0xB63F -> "Scroll ext ←"
            0xB643 -> "Scroll ext ↓"
            else -> null
        }

        fun decodeScrollCommands(parser: RomParser, paramPtr: Int, roomWidth: Int): List<Triple<Int, Int, Int>> {
            val snesAddr = BANK_ROOM_DATA or paramPtr
            val pc = parser.snesToPc(snesAddr)
            val commands = mutableListOf<Triple<Int, Int, Int>>()
            var offset = 0
            while (offset < 256 && pc + offset + 1 < parser.romData.size) {
                val screenIdx = parser.romData[pc + offset].toInt() and 0xFF
                if (screenIdx >= 0x80) break
                val scrollVal = parser.romData[pc + offset + 1].toInt() and 0xFF
                commands.add(Triple(screenIdx, screenIdx % roomWidth, scrollVal))
                offset += 2
            }
            return commands
        }

        fun scrollValueLabel(v: Int): String = when (v) {
            0x00 -> "Red (blocks camera)"
            0x01 -> "Blue (normal)"
            0x02 -> "Green (open + lower view)"
            else -> "?$v"
        }

        fun formatScrollCommand(screenIdx: Int, scrollVal: Int, roomWidth: Int): String {
            if (roomWidth <= 0) return "Screen ? → ${scrollValueLabel(scrollVal)}"
            val col = screenIdx % roomWidth + 1
            val row = screenIdx / roomWidth + 1
            return "Screen ($col, $row) → ${scrollValueLabel(scrollVal)}"
        }

        // Door cap colors matching the in-game door shield appearance
        val DOOR_CAP_BLUE   = 0xFF3880D0.toInt()   // Blue: opens with any weapon
        val DOOR_CAP_RED    = 0xFFD05050.toInt()    // Red/Pink: 5 missiles or 1 super
        val DOOR_CAP_GREEN  = 0xFF40C048.toInt()    // Green: super missile
        val DOOR_CAP_YELLOW = 0xFFD8C830.toInt()    // Yellow/Orange: power bomb
        val DOOR_CAP_GREY   = 0xFF808088.toInt()    // Grey: boss/event dependent
        
        /**
         * Returns ARGB door cap color for a PLM type ID, or null if not a door cap.
         * Based on Kejardon's PLM documentation:
         *   $C842-$C855 = Grey (boss/event)   facing L/R/U/D
         *   $C85A-$C86D = Orange/Yellow (PB)   facing L/R/U/D
         *   $C872-$C885 = Green (super)        facing L/R/U/D
         *   $C88A-$C89D = Red (missile)        facing L/R/U/D
         *   $C8A2-$C8B5 = Blue (beam) opening  facing L/R/U/D
         *   $C8BA-$C8CD = Blue (beam) closing   facing L/R/U/D
         */
        // Only the 4 actual PLM IDs per color (left/right/up/down at stride 6) are door caps.
        // Previous broad ranges incorrectly matched unrelated PLMs in between.
        private val YELLOW_CAP_IDS = setOf(0xC85A, 0xC860, 0xC866, 0xC86C)
        private val GREEN_CAP_IDS  = setOf(0xC872, 0xC878, 0xC87E, 0xC884)
        private val RED_CAP_IDS    = setOf(0xC88A, 0xC890, 0xC896, 0xC89C)
        private val BLUE_CAP_IDS   = setOf(0xC8A2, 0xC8A8, 0xC8AE, 0xC8B4)

        fun doorCapColor(plmId: Int): Int? = when (plmId) {
            in 0xC842..0xC854, SmEditGreyDoors.BOMB_TORIZO_CAP ->
                DOOR_CAP_GREY.takeIf { SmEditGreyDoors.isGreyCap(plmId) }
            in YELLOW_CAP_IDS -> DOOR_CAP_YELLOW
            in GREEN_CAP_IDS  -> DOOR_CAP_GREEN
            in RED_CAP_IDS    -> DOOR_CAP_RED
            in BLUE_CAP_IDS   -> DOOR_CAP_BLUE
            else -> null
        }

        enum class DoorCapDir { LEFT, RIGHT, DOWN, UP }

        /**
         * Each color group spans 24 bytes with 4 directions in order:
         * left (+0), right (+6), up (+12, floor), down (+18, ceiling).
         */
        fun doorCapDirection(plmId: Int): DoorCapDir? {
            if (plmId == SmEditGreyDoors.BOMB_TORIZO_CAP) return DoorCapDir.RIGHT
            val bases = intArrayOf(0xC842, 0xC85A, 0xC872, 0xC88A, 0xC8A2)
            for (base in bases) {
                val off = plmId - base
                if (off in 0..23) return when (off / 6) {
                    0 -> DoorCapDir.LEFT
                    1 -> DoorCapDir.RIGHT
                    2 -> DoorCapDir.UP
                    3 -> DoorCapDir.DOWN
                    else -> null
                }
            }
            return null
        }

        fun doorCapIsHorizontal(plmId: Int): Boolean {
            val dir = doorCapDirection(plmId) ?: return false
            return dir == DoorCapDir.DOWN || dir == DoorCapDir.UP
        }

        fun doorCapDisplayName(plmId: Int): String? {
            val color = when {
                plmId in 0xC842..0xC859 || plmId == SmEditGreyDoors.BOMB_TORIZO_CAP -> "Grey"
                plmId in 0xC85A..0xC871 -> "Yellow"
                plmId in 0xC872..0xC889 -> "Green"
                plmId in 0xC88A..0xC8A1 -> "Red"
                plmId in 0xC8A2..0xC8B9 -> "Blue"
                else -> return null
            }
            val dir = when (doorCapDirection(plmId)) {
                DoorCapDir.LEFT -> "Left"
                DoorCapDir.RIGHT -> "Right"
                DoorCapDir.DOWN -> "Down"
                DoorCapDir.UP -> "Up"
                else -> "?"
            }
            return "$color $dir Door"
        }
        
        /**
         * Comprehensive enemy name map by species ID (bank $A0 pointer).
         * Sourced from SMILE editor data + community English names.
         */
        private val ENEMY_NAMES = mapOf(
            // ── Projectiles / Effects ──
            0xCEBF to "Boyon",
            0xCEFF to "Stoke",
            0xCF3F to "Kame",
            0xCF7F to "Tatori",
            0xCFBF to "Puyo",
            0xCFFF to "Cacatac",
            0xD03F to "Owtch",
            0xD07F to "Samus' Ship",
            0xD0BF to "Samus' Ship Bottom / Entrance Pad",
            // ── Chozo / Statues ──
            0xD0FF to "Mellow",
            0xD13F to "Mella",
            0xD17F to "Menu",
            0xD1BF to "Multiviola",
            0xD1FF to "Polyp",
            // ── Rinka / Norfair fire enemies ──
            0xD23F to "Rinka",
            0xD27F to "Reo",
            0xD2BF to "Squeept",
            0xD2FF to "Geruta",
            0xD33F to "Holtz",
            0xD37F to "Oum",
            0xD3BF to "Choot",
            // ── Rippers ──
            0xD3FF to "Gripper (Grapple Ripper)",
            0xD43F to "Ripper II",
            0xD47F to "Ripper",
            // ── Dragons / Shutters ──
            0xD4BF to "Dragon",
            0xD4FF to "Growing Shutter",
            0xD53F to "Vertical Shutter",
            0xD57F to "Horizontal Shutter",
            0xD5BF to "Breakable Shutter",
            0xD5FF to "Kamer (Moving Platform)",
            // ── Common enemies ──
            0xD63F to "Waver",
            0xD67F to "Metaree",
            0xD6BF to "Fireflea",
            0xD6FF to "Skultera",
            0xD73F to "Elevator",
            0xD77F to "Sciser",
            0xD7BF to "Zero",
            0xD7FF to "Tripper",
            0xD83F to "Suspensor Platform",
            0xD87F to "Sbug (roach)",
            0xD8BF to "Sbug (roach, alternate VRAM)",
            0xD93F to "Sidehopper",
            0xD8FF to "Mochtroid",
            0xD97F to "Dessgeega",
            0xD9BF to "Sidehopper (big)",
            0xD9FF to "Sidehopper (large, Tourian)",
            // ── Flyers / Misc ──
            0xDA3F to "Dessgeega (large)",
            0xDA7F to "Zoa",
            0xDABF to "Viola",
            0xDB3F to "Bang",
            0xDB7F to "Skree",
            0xDBBF to "Yard",
            0xDBFF to "Reflec",
            // ── Wall-crawlers ──
            0xDC3F to "Geemer (Wrecked Ship)",
            0xDC7F to "Zeela",
            0xDCBF to "Sova",
            0xDCFF to "Zoomer",
            0xDD3F to "Stone Zoomer",
            0xDD7F to "Metroid",
            // ── Bosses ──
            0xDDBF to "Crocomire",
            0xDE3F to "Draygon",
            0xDE7F to "Draygon (eye)",
            0xDEBF to "Draygon (tail)",
            0xDEFF to "Draygon (arms)",
            0xDF3F to "Spore Spawn",
            // ── Boulder / Kzan ──
            0xDFBF to "Boulder",
            0xDFFF to "Kzan",
            0xE03F to "Kzan (bottom collision helper)",
            0xE07F to "Hibashi",
            0xE0BF to "Puromi",
            0xE0FF to "Mini Kraid",
            // ── Ridley ──
            0xE13F to "Ceres Ridley",
            0xE17F to "Ridley",
            0xE1BF to "Ridley Explosion (internal helper)",
            0xE27F to "Zebetite",
            // ── Kraid (species verified from room $A1:9EB5) ──
            0xE2BF to "Kraid",
            0xE2FF to "Kraid Arm",
            0xE33F to "Kraid Lint (top)",
            0xE37F to "Kraid Lint (middle)",
            0xE3BF to "Kraid Lint (bottom)",
            0xE3FF to "Kraid Foot",
            0xE43F to "Kraid Nail",
            0xE47F to "Kraid Nail (bad trajectory)",
            // ── Phantoon ──
            0xE4BF to "Phantoon",
            0xE4FF to "Phantoon Eye",
            0xE53F to "Phantoon Tentacles",
            0xE57F to "Phantoon Mouth",
            // ── Friendly / Misc ──
            0xE5BF to "Etecoon",
            0xE5FF to "Dachora",
            0xE63F to "Evir",
            0xE67F to "Evir Projectile (internal helper)",
            0xE6BF to "Eye",
            0xE6FF to "Fune",
            0xE73F to "Namihe",
            0xE7BF to "Yapping Maw",
            0xE7FF to "Kago",
            // ── Norfair / Maridia ──
            0xE83F to "Lavaman (Magdollite)",
            0xE87F to "Beetom",
            0xE8BF to "Puu",
            0xE8FF to "Work Robot",
            0xE93F to "Work Robot (deactivated)",
            0xE97F to "Bull",
            0xE9BF to "Alcoon",
            0xE9FF to "Atomic",
            0xEA3F to "Wrecked Ship spark",
            0xEA7F to "Koma",
            // ── Kihunter variants (SMILE: HACHI = bee) ──
            0xEABF to "Kihunter (green)",
            0xEAFF to "Kihunter (green, wings)",
            0xEB3F to "Kihunter (gold)",
            0xEB7F to "Kihunter (gold, wings)",
            0xEBBF to "Kihunter (red)",
            0xEBFF to "Kihunter (red, wings)",
            // ── Mother Brain ──
            0xEC3F to "Mother Brain",
            0xEC7F to "Mother Brain (phase 2)",
            // ── Special / Remains ──
            0xED3F to "Torizo Corpse",
            0xED7F to "Sidehopper Corpse",
            0xEEBF to "Baby Metroid (end-game)",
            0xEEFF to "Torizo",
            0xEF3F to "Torizo (orbs)",
            0xEF7F to "Torizo (gold)",
            0xEFBF to "Torizo (gold orbs)",
            // ── Spawners / Misc ──
            0xF07F to "Shaktool",
            0xF0BF to "Shattered Glass",
            0xF193 to "Zeb",
            0xF1D3 to "Zebbo",
            0xF213 to "Gamet",
            0xF253 to "Geega",
            0xF293 to "Botwoon",
            // ── Space Pirates (BATTA variants by area) ──
            0xF353 to "Space Pirate",
            0xF413 to "Space Pirate (Norfair)",
            0xF453 to "Space Pirate (Maridia)",
            0xF493 to "Space Pirate (Tourian)",
            0xF593 to "Space Pirate Mk.II (Norfair)",
            0xF613 to "Space Pirate Mk.II (Tourian)",
            0xF653 to "Space Pirate Mk.III",
            0xF693 to "Space Pirate Mk.III (Brinstar)",
            0xF6D3 to "Space Pirate Mk.III (Norfair)",
            0xF713 to "Space Pirate Mk.III (Norfair alt)",
            0xF753 to "Space Pirate Mk.III (Maridia)",
            0xF793 to "Space Pirate Mk.III (Tourian)",

            // ── Torizo sub-parts / Wrecked Ship / Misc ──
            0xEDBF to "Sidehopper Corpse (large graphics variant)",
            0xEDFF to "Zoomer Corpse",
            0xEE3F to "Ripper Corpse",
            0xEE7F to "Skree Corpse",
            0xEFFF to "Tourian Statue",
            0xF03F to "Tourian Statue Soul (graphics helper)",
            0xF0FF to "Chozo",
            0xF2D3 to "Etecoon (escape)",
            0xF313 to "Dachora (escape)",

            // Ceres-only species (shared IDs like E0BF/E0FF/E17F/E27F
            // are already mapped above as their main-game names)
            0xE1FF to "Ceres Smoke/Steam",
            0xE23F to "Ceres Door FX",
        )

        fun enemyName(id: Int): String = ENEMY_NAMES[id] ?: "${id.toString(16).uppercase().padStart(4, '0')}"

        private val MAP_META_ENEMY_IDS = setOf(
            0xD07F, // Samus' Ship
            0xD0BF, // Samus' Ship (firing)
            0xD4FF, 0xD53F, 0xD57F, 0xD5BF, // Shutters
            0xD5FF, // Kamer
            0xD73F, // Elevator
            0xD83F, // Suspensor Platform
            0xF0BF, // Shattered Glass
            0xE1FF, // Ceres Smoke/Steam
            0xE23F, // Ceres Door FX
        )

        fun isMapMetaEnemy(id: Int): Boolean = id in MAP_META_ENEMY_IDS

        val ENEMY_CATALOG: List<Pair<Int, String>> by lazy {
            ENEMY_NAMES.entries
                .filter { it.key !in NON_PLACEABLE_ENEMY_IDS }
                .sortedBy { it.value }
                .map { it.key to it.value }
        }

        /** Headers that own runtime data but perform no useful room-enemy behavior. */
        private val NON_PLACEABLE_ENEMY_IDS = setOf(
            0xF03F, // Tourian statue soul GRAPHADR owner; visible object is an enemy projectile
        )

        fun loadRom(filePath: String): RomParser {
            val file = java.io.File(filePath)
            if (!file.exists()) {
                throw IllegalArgumentException("ROM file not found: $filePath")
            }
            val romData = file.readBytes()
            val parser = RomParser(romData)
            if (!parser.roomCatalog.readable) {
                throw IllegalArgumentException(parser.compatibilityReport.userMessage(file.name))
            }
            return parser
        }
    }
}
