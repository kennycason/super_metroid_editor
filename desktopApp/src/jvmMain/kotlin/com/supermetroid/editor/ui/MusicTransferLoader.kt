package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SpcTransferStream
import com.supermetroid.editor.rom.SpcData
import java.io.ByteArrayOutputStream

/**
 * Verified resource continuation writes for the atomic music ROM export plan.
 * A verified loader reads $FFFF + a ROM u24 as a continuation, without ending the APU
 * receive session. All ROM consumers use the same strict physical stream reader.
 */
internal object MusicTransferLoader {
    const val PATCH_SNES = 0x8080B1
    private const val LOADER_START = 0x808024
    private const val LOADER_END = 0x808111

    // Independently assembled by the runtime fixture from transfer-continuation.asm.
    // Entry: M=0, X=0, DB:Y=next size, 8-bit kick already on the caller's stack.
    // Return: A=size, Y advanced as native IncYTwice, DB/$02 track ROM crossings.
    val code: ByteArray get() = SpcTransferStream.loaderCode

    fun requireOriginal(parser: RomParser) = SpcTransferStream.requireOriginalLoader(parser)

    /** Concrete writes only. The caller must reserve code/prefixes before applying any bytes. */
    fun patchWrites(parser: RomParser, codePointer: Int): Map<Int, ByteArray> {
        requireOriginal(parser)
        requireRomPointer(codePointer)
        val body = code
        val offset = codePointer and 0xFFFF
        val pc = parser.snesToPc(codePointer)
        require(offset <= 0x10000 - body.size && pc <= parser.getRomData().size - body.size) {
            "Music continuation code must fit in one ROM bank"
        }
        val protectedStart = parser.snesToPc(LOADER_START)
        val protectedEnd = parser.snesToPc(LOADER_END)
        require(pc >= protectedEnd || pc + body.size <= protectedStart) { "Music continuation code overlaps its loader" }
        return linkedMapOf(pc to body, parser.snesToPc(PATCH_SNES) to byteArrayOf(
            0x22, codePointer.toByte(), (codePointer ushr 8).toByte(), (codePointer ushr 16).toByte(), 0xEA.toByte(), 0xEA.toByte()))
    }

    /** Instrument-only scope: no engine, DIR, BRR, scratch-RAM or inferred unused-slot writes. */
    fun instrumentPrefix(entries: Map<Int, ByteArray>, continuationPointer: Int): ByteArray {
        require(entries.isNotEmpty()) { "An instrument prefix needs at least one entry" }
        requireRomPointer(continuationPointer)
        require((continuationPointer and 0xFFFF) != 0xFFFF) { "Music continuation size word cannot straddle a ROM bank" }
        for ((at, data) in entries) require(at in 0x6C00 until 0x6CFC && (at - 0x6C00) % 6 == 0 && data.size == 6) {
            "A music restoration prefix can contain only complete native instrument entries"
        }
        return encodePrefix(entries, continuationPointer)
    }

    /** Owned BRR allocations and reserved directory cells; never engine or common sample bytes. */
    fun samplePrefix(entries: Map<Int, ByteArray>, continuationPointer: Int): ByteArray {
        return uploadPrefix(entries, emptyMap(), continuationPointer)
    }

    /** Sequence spans come only from the checked encoder and exclude every byte loaded by the retained stream. */
    fun uploadPrefix(entries: Map<Int, ByteArray>, sequences: Map<Int, ByteArray>, continuationPointer: Int): ByteArray {
        require(entries.isNotEmpty() || sequences.isNotEmpty()) { "A music prefix needs data" }
        requireRomPointer(continuationPointer)
        require((continuationPointer and 0xFFFF) != 0xFFFF) { "Music continuation size word cannot straddle a ROM bank" }
        for ((at, data) in entries) require(data.isNotEmpty() && when {
            at in MusicSamplePlacement.START until MusicSamplePlacement.END -> data.size % 9 == 0 && data.size <= MusicSamplePlacement.END - at
            at in 0x6C00 until 0x6CFC -> (at - 0x6C00) % 6 == 0 && data.size == 6
            at in SpcData.SAMPLE_DIRECTORY + SpcData.STOCK_SAMPLE_COUNT * 4 until SpcData.SAMPLE_DIRECTORY_END ->
                (at - SpcData.SAMPLE_DIRECTORY) % 4 == 0 && data.size == 4
            else -> false
        }) { "A sample prefix must contain owned BRR data, complete instruments or reserved sample directory cells" }
        var next = MusicSequenceBudget.SEQUENCE_ALLOC_MIN
        for ((at, data) in sequences.toSortedMap()) {
            require(data.isNotEmpty() && at >= next && data.size <= MusicSequenceBudget.LOW_SEQUENCE_MAX - at &&
                entries.none { (start, resource) -> at < start + resource.size && start < at + data.size }
            ) { "A sequence prefix must use separate spans in song RAM outside sound resources" }
            next = at + data.size
        }
        return encodePrefix(entries + sequences, continuationPointer)
    }

    private fun encodePrefix(entries: Map<Int, ByteArray>, continuationPointer: Int): ByteArray {
        val blocks = MusicTransferChainBudget.mergeBlocks(emptyList(), entries)
        val out = ByteArrayOutputStream()
        fun word(value: Int) { out.write(value and 255); out.write((value ushr 8) and 255) }
        for (block in blocks) { word(block.data.size); word(block.destAddr); out.write(block.data) }
        word(0xFFFF)
        out.write(continuationPointer and 255)
        out.write((continuationPointer ushr 8) and 255)
        out.write((continuationPointer ushr 16) and 255)
        return out.toByteArray()
    }

    private fun requireRomPointer(pointer: Int) {
        require((pointer ushr 16) in 0x80..0xFF && (pointer and 0xFFFF) >= 0x8000) { "Invalid music continuation ROM pointer" }
    }
}
