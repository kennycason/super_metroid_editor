package com.supermetroid.editor.rom

import com.supermetroid.editor.data.LibraryBackgroundEdits

/** The complete bank-$8F library-background command set dispatched by $82:E5C7. */
enum class LibraryBackgroundCommandType(val opcode: Int, val byteCount: Int) {
    TERMINATE(0x0000, 2),
    TRANSFER(0x0002, 9),
    DECOMPRESS(0x0004, 7),
    CLEAR_FX_TILEMAP(0x0006, 2),
    TRANSFER_AND_SET_BG3_BASE(0x0008, 9),
    CLEAR_BG2_TILEMAP(0x000A, 2),
    CLEAR_KRAID_LAYER2(0x000C, 2),
    DOOR_DEPENDENT_TRANSFER(0x000E, 11),
    ;

    companion object {
        fun fromOpcode(opcode: Int): LibraryBackgroundCommandType? =
            entries.firstOrNull { it.opcode == opcode }
    }
}

data class LibraryBackgroundCommand(
    val type: LibraryBackgroundCommandType,
    val offset: Int,
    val sourceAddress: Int? = null,
    val vramDestination: Int? = null,
    val size: Int? = null,
    val wramDestination: Int? = null,
    val doorDefPtr: Int? = null,
)

data class LibraryBackgroundProgram(
    val pointer: Int,
    val commands: List<LibraryBackgroundCommand>,
    val byteCount: Int,
) {
    val isComplete: Boolean get() = commands.lastOrNull()?.type == LibraryBackgroundCommandType.TERMINATE
}

data class BackgroundTilemap(
    /** Row-major SNES tilemap words, normalized from the engine's 32×32 screen blocks. */
    val words: IntArray,
    val widthTiles: Int,
    val heightTiles: Int,
    internal val editableScreenBlocks: List<Int> = emptyList(),
)

class EditableLibraryBackground internal constructor(
    internal val program: LibraryBackgroundProgram,
    val tilemap: BackgroundTilemap,
) {
    val pointer: Int get() = program.pointer

    fun applyEdits(edits: LibraryBackgroundEdits): BackgroundTilemap? {
        if (edits.sourcePointer != pointer || edits.widthTiles != tilemap.widthTiles ||
            edits.heightTiles != tilemap.heightTiles ||
            edits.words.any { (index, word) -> index !in tilemap.words.indices || word !in 0..0xFFFF }
        ) return null
        val words = tilemap.words.copyOf()
        edits.words.forEach { (index, word) -> words[index] = word }
        return tilemap.copy(words = words)
    }

    /** VRAM destinations and native 32×32 screen-block data for the screens containing changes. */
    internal fun changedScreenTransfers(edited: BackgroundTilemap): List<Pair<Int, ByteArray>> {
        val screensPerRow = tilemap.widthTiles / 32
        return tilemap.editableScreenBlocks.mapIndexedNotNull { screen, block ->
            val left = (screen % screensPerRow) * 32
            val top = (screen / screensPerRow) * 32
            val bytes = ByteArray(0x800)
            var changed = false
            for (y in 0 until 32) for (x in 0 until 32) {
                val index = (top + y) * tilemap.widthTiles + left + x
                val word = edited.words[index]
                changed = changed || word != tilemap.words[index]
                val offset = (y * 32 + x) * 2
                bytes[offset] = word.toByte()
                bytes[offset + 1] = (word ushr 8).toByte()
            }
            (0x4000 + block * 0x400 to bytes).takeIf { changed }
        }
    }
}

/** Only expose a writable tilemap when the load program supplies one complete, door-independent layout. */
fun RomParser.readEditableLibraryBackground(pointer: Int): EditableLibraryBackground? {
    val program = parseLibraryBackground(pointer) ?: return null
    if (program.commands.any { it.type == LibraryBackgroundCommandType.DOOR_DEPENDENT_TRANSFER }) return null
    val tilemap = readBgTilemapLayout(program, incomingDoorDefPtr = null) ?: return null
    return EditableLibraryBackground(program, tilemap).takeIf { tilemap.editableScreenBlocks.isNotEmpty() }
}

/**
 * Decode one library-background program without executing it.
 *
 * Unknown commands, bank overflow, missing terminators, and out-of-ROM reads fail closed.
 */
fun RomParser.parseLibraryBackground(
    bgDataPtr: Int,
    maxCommands: Int = 128,
): LibraryBackgroundProgram? {
    if (bgDataPtr !in 0x8000..0xFFFF) return null
    val start = runCatching { snesToPc(RomConstants.BANK_ROOM_DATA or bgDataPtr) }.getOrNull()
        ?: return null
    val bankEnd = runCatching { snesToPc(RomConstants.BANK_ROOM_DATA or 0xFFFF) + 1 }.getOrNull()
        ?: return null
    var offset = start
    val commands = mutableListOf<LibraryBackgroundCommand>()
    repeat(maxCommands) {
        if (offset < start || offset + 2 > bankEnd || offset + 2 > romData.size) return null
        val commandOffset = offset - start
        val type = LibraryBackgroundCommandType.fromOpcode(readUInt16At(offset)) ?: return null
        if (offset + type.byteCount > bankEnd || offset + type.byteCount > romData.size) return null
        val command = when (type) {
            LibraryBackgroundCommandType.TRANSFER,
            LibraryBackgroundCommandType.TRANSFER_AND_SET_BG3_BASE,
            -> LibraryBackgroundCommand(
                type = type,
                offset = commandOffset,
                sourceAddress = readU24(romData, offset + 2),
                vramDestination = readUInt16At(offset + 5),
                size = readUInt16At(offset + 7),
            )

            LibraryBackgroundCommandType.DECOMPRESS -> LibraryBackgroundCommand(
                type = type,
                offset = commandOffset,
                sourceAddress = readU24(romData, offset + 2),
                wramDestination = readUInt16At(offset + 5),
            )

            LibraryBackgroundCommandType.DOOR_DEPENDENT_TRANSFER -> LibraryBackgroundCommand(
                type = type,
                offset = commandOffset,
                doorDefPtr = readUInt16At(offset + 2),
                sourceAddress = readU24(romData, offset + 4),
                vramDestination = readUInt16At(offset + 7),
                size = readUInt16At(offset + 9),
            )

            else -> LibraryBackgroundCommand(type = type, offset = commandOffset)
        }
        commands += command
        offset += type.byteCount
        if (type == LibraryBackgroundCommandType.TERMINATE) {
            return LibraryBackgroundProgram(bgDataPtr, commands, offset - start)
        }
    }
    return null
}

