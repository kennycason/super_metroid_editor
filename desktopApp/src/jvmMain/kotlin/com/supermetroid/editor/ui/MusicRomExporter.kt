package com.supermetroid.editor.ui

import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomAllocation
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomFreeSpaceAllocator
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomSegmentAllocationException
import com.supermetroid.editor.rom.SpcData
import com.supermetroid.editor.rom.SpcTransferStream
import com.supermetroid.editor.rom.SpcMusicBankTable

internal fun SmEditProject.expandedSoundPreview() = asmWorkspace.expandRomTo4MiB ||
    customGfx.samusCommunitySource?.injectionArtifact != null ||
    patches.any { it.enabled && it.configType == INTRO_SEQUENCE_CONFIG_TYPE }

/** Reserve, serialize and validate the complete transaction before changing the caller's ROM. */
internal class MusicRomExporter(private val project: SmEditProject, private val onLog: (String) -> Unit) {
    internal data class BankCost(
        val name: String, val uploadBytes: Int, val prefixBytes: Int, val sequenceBytes: Int, val patchedBytes: Int,
        val sharedWith: Int? = null,
    ) {
        val reservedBytes get() = uploadBytes + prefixBytes
        fun summary() = buildString {
            append("$name · $reservedBytes B reserved")
            if (sharedWith != null) append(" · shares identical upload with ${MusicInstrumentBanks.key(sharedWith)}")
            if (uploadBytes > 0) append(" · full bank upload $uploadBytes B")
            if (prefixBytes > 0) append(" · prefix $prefixBytes B")
            if (sequenceBytes > 0) append(" ($sequenceBytes B extra sequence data)")
            if (patchedBytes > 0) append(" · $patchedBytes B patched in place")
        }
    }

    internal data class Plan(
        val patchedCount: Int,
        val writes: Map<Int, ByteArray>,
        val allocations: List<RomAllocation>,
        /** Pointer cells intentionally replaced after the bank-table setup snapshot was written. */
        val managedPointerCells: List<IntRange> = emptyList(),
        val bankCosts: Map<Int, BankCost> = emptyMap(),
    ) {
        val reservedBytes get() = allocations.sumOf { it.size }
    }

    /** Keep only the costs in long-lived UI and AI state, never the generated ROM writes. */
    internal data class Footprint(val reservedBytes: Int, val bankCosts: Map<Int, BankCost>)

    /** Sound-only validation. The complete build also accounts for other consumers of the same banks. */
    fun preview(parser: RomParser): Footprint {
        val base = parser.copyRomData()
        val header = if (base.size % 0x8000 == RomConstants.SMC_HEADER_SIZE) RomConstants.SMC_HEADER_SIZE else 0
        val rom = if (project.expandedSoundPreview()) managedExpandedRomBase(base, header) else base
        val plan = try {
            planMusicEdits(rom)
        } catch (error: RomSegmentAllocationException) {
            if (error.failure.exceedsBank || "music:project" !in error.failure.blockingOwners) throw error
            planMusicEdits(rom, packUploads = true)
        }
        return Footprint(plan.reservedBytes, plan.bankCosts)
    }

    private data class BankPlan(
        val songSet: Int,
        val pointerEntry: Int,
        val originalPointer: Int,
        val patches: List<Pair<Int, ByteArray>>,
        val relocated: MusicTransferChainLayout.Layout?,
        val prefix: Map<Int, ByteArray>,
        val sequencePrefix: Map<Int, ByteArray>,
        val name: String,
    ) {
        val needsPrefix get() = prefix.isNotEmpty() || sequencePrefix.isNotEmpty()
        fun encodePrefix(pointer: Int) = MusicTransferLoader.uploadPrefix(prefix, sequencePrefix, pointer)
    }

    private data class WriteGroup(
        val label: String,
        val writes: Map<Int, ByteArray>,
        val overridableRanges: List<IntRange> = emptyList(),
    )

    internal fun applyMusicEditsToRom(romData: ByteArray, freeSpaceAllocator: RomFreeSpaceAllocator? = null): Int {
        val plan = planMusicEdits(romData, freeSpaceAllocator)
        for ((offset, bytes) in plan.writes) bytes.copyInto(romData, offset)
        return plan.patchedCount
    }

    internal fun planMusicEdits(
        romData: ByteArray,
        freeSpaceAllocator: RomFreeSpaceAllocator? = null,
        packUploads: Boolean = false,
    ): Plan {
        MusicCatalog.validate(project)
        if (project.soundEffectEdits.isEmpty() && project.soundEffectPrograms.isEmpty() && project.musicBanks.isEmpty()) {
            return planMusicOnly(romData, freeSpaceAllocator, packUploads = packUploads)
        }
        val original = RomParser(romData)
        val allocator = (freeSpaceAllocator ?: RomFreeSpaceAllocator(
            romData, original::snesToPc, original::pcToSnes, guardBytes = 2,
        )).scoped(
            owner = "music:project",
            kind = com.supermetroid.editor.rom.RomSegmentKind.MUSIC,
            idPrefix = "music:project",
            constraint = "SPC upload data and loader pointers must remain LoROM-addressable",
        )
        val patches = SoundEffects.exportWrites(RomParser(romData), project)
        val staged = romData.copyOf()
        patches.forEach { (at, value) -> staged[at] = value }
        val effects = SoundEffectRomSetup.prepare(RomParser(staged), project, allocator)
        effects.writes.forEach { (at, value) -> value.copyInto(staged, at) }
        val setup = MusicBankRomSetup.prepare(RomParser(staged), project, allocator, effects.allocations)
        setup.writes.forEach { (at, value) -> value.copyInto(staged, at) }
        val boot = SpcData.buildInitialSpcRam(RomParser(staged))
        check(boot.contentEquals(SoundEffects.bootRam(original, project))) { "Effect boot upload differs from the preview" }
        val music = MusicRomExporter(project.copy(soundEffectEdits = mutableMapOf()), onLog)
            .planMusicOnly(staged, allocator, setup.allocation, effects.allocations, packUploads)
        val allWrites = mergeWrites(
            listOf(
                WriteGroup("sound-effect edits", SpcData.packSpcBytesToWrites(patches.mapValues { it.value.toInt() and 0xFF })),
                WriteGroup("sound-effect setup", effects.writes),
                WriteGroup("music-bank table setup", setup.writes),
                // Table setup first clones each new bank's source pointer. A relocated upload then
                // replaces precisely the three-byte cells the upload planner actually relocated,
                // including transition-restoration banks that are not authored project banks.
                WriteGroup("music uploads", music.writes, music.managedPointerCells),
            ),
        )
        return Plan(
            patchedCount = music.patchedCount + project.soundEffectEdits.size + project.soundEffectPrograms.size,
            writes = allWrites,
            allocations = (effects.allocations + listOfNotNull(setup.allocation) + music.allocations)
                .distinctBy { it.pcOffset to it.size },
            managedPointerCells = music.managedPointerCells,
            bankCosts = music.bankCosts,
        )
    }

    private fun planMusicOnly(
        romData: ByteArray,
        freeSpaceAllocator: RomFreeSpaceAllocator? = null,
        ownedTable: RomAllocation? = null,
        ownedEffects: List<RomAllocation> = emptyList(),
        packUploads: Boolean = false,
    ): Plan {
        val parser = RomParser(romData)
        val songSets = MusicBankTransitions.editedSongSets(project)
        val installed = SpcTransferStream.installedCodePointer(parser)
        val expandedTable = runCatching { SpcMusicBankTable.read(parser).expanded }.getOrDefault(false)
        if (songSets.isEmpty() && installed == null && !expandedTable) return Plan(0, emptyMap(), emptyList())
        require(songSets.all { it in 3..255 && it % 3 == 0 }) { "Music edits require a non-setup native song set" }
        // Inventory every native bank, including setup and unused $48, before reserving space.
        val pointers = (SpcData.TRANSFER_SONG_SETS + SpcMusicBankTable.songSets(parser) + songSets).distinct().associateWith {
            SpcData.readSongSetPointer(parser, it).also { pointer ->
                require(pointer > 0) { "No music transfer pointer for bank ${MusicInstrumentBanks.key(it)}" }
            }
        }
        val sources = (pointers.values + 0xCF8000).distinct().associateWith { SpcTransferStream.read(parser, it) }
        val sourceRanges = sources.values.flatMap { it.romRanges }
        val tableCells = pointers.keys.associateWith {
            SpcData.findSongSetPointerEntryPc(parser, it).also { pc -> require(pc >= 0) { "No writable music pointer entry" } }
        }
        val table = runCatching { SpcMusicBankTable.read(parser) }.getOrNull()
        val tableRanges = if (table?.expanded == true && ownedTable == null) listOf(table.pc - SpcMusicBankTable.HEADER_BYTES until table.pc + SpcMusicBankTable.TABLE_BYTES) else emptyList()
        val metadata = tableRanges + tableCells.values.filter { ownedTable == null || it !in ownedTable.pcOffset until ownedTable.pcOffset + ownedTable.size }.map { it until it + 3 } + listOf(parser.snesToPc(0x808024) until parser.snesToPc(0x808111), parser.snesToPc(0x808F72) until parser.snesToPc(0x808F7E)) +
            listOfNotNull(installed?.let { parser.snesToPc(it) until parser.snesToPc(it) + MusicTransferLoader.code.size })
        val allocator = (freeSpaceAllocator ?: RomFreeSpaceAllocator(
            romData, parser::snesToPc, parser::pcToSnes, guardBytes = 2,
        )).scoped(
            owner = "music:project",
            kind = com.supermetroid.editor.rom.RomSegmentKind.MUSIC,
            idPrefix = "music:project",
            constraint = "SPC upload data and loader pointers must remain LoROM-addressable",
        )
        allocator.protectRanges(SoundEffectRomSetup.excludeOwned(sourceRanges + metadata, ownedEffects + listOfNotNull(ownedTable)))
        if (songSets.isEmpty()) return Plan(0, emptyMap(), emptyList()) // Preserve installed source/code ownership for later exporters too.

        // Restorations are derived uploads, never saved overrides or authored track edits.
        val banks = songSets.associateWith { MusicBankResolver.resolve(parser, project, it) }.toMutableMap()
        val transitions = MusicBankTransitions.inspect(parser, project, banks)
        transitions.requireSafe()
        for (songSet in transitions.instrumentRestorations.keys + transitions.sampleDirectoryRestorations.keys) {
            val resets = transitions.instrumentRestorations[songSet].orEmpty() + transitions.sampleDirectoryRestorations[songSet].orEmpty()
            val bank = banks[songSet] ?: MusicBankResolver.resolve(parser, project, songSet)
            banks[songSet] = bank.copy(writes = MusicTransferChainBudget.mergeBlocks(bank.blocks, resets).associate { it.destAddr to it.data })
        }
        val proposed = MusicBankTransitions.inspect(parser, project, banks)
        proposed.requireSafe()
        check(proposed.instrumentRestorations.isEmpty()) { "Instrument restoration plan is incomplete" }
        check(proposed.sampleDirectoryRestorations.isEmpty()) { "Sample directory restoration plan is incomplete" }
        // An empty project bank can survive track deletion. Preserve its ID and palette, but let
        // it follow the source's final pointer only when every upload (including resets) matches.
        // Equal cold RAM alone is insufficient: another song may have left stale bytes behind.
        val shared = project.musicBanks.values.mapNotNull { definition ->
            val set = definition.songSet
            val root = definition.sourceSongSet
            val copy = banks[set] ?: return@mapNotNull null
            val source = banks[root] ?: return@mapNotNull null
            if (pointers[set] != pointers[root] || project.musicTracks.values.any { it.songSet == set } ||
                project.musicEdits.values.any { it.songSet == set } || !copy.ram.contentEquals(source.ram) ||
                copy.writes.keys != source.writes.keys ||
                copy.writes.any { (at, bytes) -> !bytes.contentEquals(source.writes[at]) }
            ) return@mapNotNull null
            set to root
        }.toMap()
        // A new project bank starts with its source's pointer. Plan clones first. Once
        // a clone has a complete independent stream, its old alias no longer forces
        // the source to relocate too. Prefix-only uploads still read their source.
        val detached = mutableSetOf<Int>()
        val canContinue by lazy { runCatching { SpcTransferStream.requireSupportedLoader(parser) }.isSuccess }
        val plans = banks.filter { (set, bank) -> set !in shared && bank.writes.isNotEmpty() }.entries
            .sortedByDescending { MusicInstrumentBanks.key(it.key) in project.musicBanks }.map { (songSet, bank) ->
            val pointer = pointers.getValue(songSet)
            val source = sources.getValue(pointer)
            val loaded = BooleanArray(65536)
            for (block in source.sourceBlocks) loaded.fill(true, block.destAddr, block.destAddr + block.data.size)
            val missing = bank.writes.flatMap { (at, data) -> data.indices.map { at + it }.filter { !loaded[it] } }
            val samples = project.musicInstrumentBanks[MusicInstrumentBanks.key(songSet)]?.samples.orEmpty().values
                .map { it.startAddr until it.startAddr + MusicSampleBanks.decode(it).size }
            fun unit(at: Int): IntRange? = when (at) {
                in 0x6C00 until 0x6CFC -> (0x6C00 + (at - 0x6C00) / 6 * 6).let { it until it + 6 }
                in SpcData.SAMPLE_DIRECTORY + SpcData.STOCK_SAMPLE_COUNT * 4 until SpcData.SAMPLE_DIRECTORY_END ->
                    (SpcData.SAMPLE_DIRECTORY + (at - SpcData.SAMPLE_DIRECTORY) / 4 * 4).let { it until it + 4 }
                else -> samples.firstOrNull { at in it }
            }
            // Only add bytes the native stream never uploads. Pointer cells, imported payloads and
            // unknown gaps still require a complete relocation. Keep the original alias checks below.
            val extra = missing.filter { unit(it) == null }
            val canPrefix = extra.isEmpty() || (canContinue && extra.all { at ->
                at in MusicSequenceBudget.SEQUENCE_ALLOC_MIN until MusicSequenceBudget.LOW_SEQUENCE_MAX &&
                    bank.sequenceRanges.any { at >= it.start && at < it.endExclusive }
            })
            val sequencePrefix = if (canPrefix && extra.isNotEmpty())
                SpcData.packSpcBytesToWrites(extra.associateWith { bank.ram[it].toInt() and 255 })
            else emptyMap()
            val prefix = if (canPrefix) missing.mapNotNull(::unit).distinct().associate {
                it.first to bank.ram.copyOfRange(it.first, it.last + 1)
            } else emptyMap()
            val covered = if (canPrefix) {
                val bytes = sortedMapOf<Int, Int>()
                // A retained partial entry must not overwrite its complete prefix.
                // Keep both entries when a larger authored write starts at the same address.
                for ((at, data) in bank.writes.entries + prefix.entries) data.forEachIndexed { i, value ->
                    if (loaded[at + i]) bytes[at + i] = value.toInt() and 255
                }
                SpcData.packSpcBytesToWrites(bytes)
            } else bank.writes
            val aliases = pointers.filterKeys { it != songSet && shared[it] != songSet && it !in detached }.values.flatMap { sources.getValue(it).romRanges } +
                sources.getValue(0xCF8000).romRanges + metadata
            val patches = if (source.covers(covered)) SpcData.buildRomWritesForSpcRamWrites(parser, songSet, covered)
                .flatMap { (at, data) -> data.indices.mapNotNull { i ->
                    (at + i to data[i]).takeIf { romData[at + i] != data[i] }
                } }
                .takeIf { writes -> writes.none { (at, _) -> aliases.any { at in it } } }
                ?.associate { it.first to (it.second.toInt() and 255) }?.let { SpcData.packSpcBytesToWrites(it).toList() }
            else null
            val relocated = if (patches == null) {
                detached += songSet
                // An isolated copy can carry the sequence itself. Do not install another loader
                // or reserve a separate prefix solely for its extra sequence bytes.
                MusicTransferChainLayout.plan(MusicTransferChainBudget.mergeBlocks(source.blocks, covered + sequencePrefix), source.entryAddress)
            } else null
            val key = MusicInstrumentBanks.key(songSet)
            val titles = project.musicEdits.values.filter { it.songSet == songSet }.map { it.trackName }
            val name = titles.ifEmpty { listOf(MusicCatalog.bankName(project, songSet)) }
                .distinct().joinToString(", ").replace('\n', ' ').replace('\r', ' ').take(100)
            BankPlan(songSet, tableCells.getValue(songSet), pointer, patches.orEmpty(), relocated, prefix,
                if (relocated == null) sequencePrefix else emptyMap(), "$key · $name")
        }.sortedBy { it.songSet }
        val needsContinuation = plans.any { it.needsPrefix || it.relocated?.continued == true }
        if (needsContinuation) SpcTransferStream.requireSupportedLoader(parser)
        // Reserve the complete transaction; none of these allocations have been written yet.
        val allowedBanks = musicTransferBanks(parser, romData)
        fun reserve(size: Int, label: String, alignment: Int, upload: Boolean = false): RomAllocation {
            val order = if (packUploads && upload) packedMusicBanks(allocator, allowedBanks, alignment) else allowedBanks
            return allocator.reserveOrThrow(size, order, label, alignment)
        }
        val hook = if (needsContinuation && installed == null) reserve(MusicTransferLoader.code.size, "music continuation code", 16) else null
        val relocated = plans.filter { it.relocated != null }.associateWith { plan ->
            requireNotNull(plan.relocated).segments.mapIndexed { index, segment ->
                reserve(segment.size, "music upload ${plan.name} · segment ${index + 1}", 16, upload = true)
            }
        }
        val prefixes = plans.filter { it.needsPrefix }.associateWith {
            reserve(it.encodePrefix(it.originalPointer).size, "music prefix ${it.name}", 2, upload = true)
        }
        val allocated = mutableListOf<Pair<RomAllocation, ByteArray>>()
        val writes = mutableListOf<Pair<Int, ByteArray>>()
        val managedPointerCells = mutableListOf<IntRange>()
        for (plan in plans) {
            writes += plan.patches
            var pointer = plan.originalPointer
            relocated[plan]?.let { segments ->
                val layout = requireNotNull(plan.relocated)
                segments.forEachIndexed { index, allocation ->
                    allocated += allocation to layout.encode(index, segments.getOrNull(index + 1)?.snesAddress)
                }
                pointer = segments.first().snesAddress
            }
            prefixes[plan]?.let { allocation ->
                allocated += allocation to plan.encodePrefix(pointer)
                pointer = allocation.snesAddress
            }
            if (pointer != plan.originalPointer) {
                val followers = shared.filterValues { it == plan.songSet }.keys.map { tableCells.getValue(it) }
                for (entry in listOf(plan.pointerEntry) + followers) {
                    require(sourceRanges.none { entry <= it.last && entry + 3 > it.first }) { "Music pointer overlaps live transfer data" }
                    writes += entry to byteArrayOf(pointer.toByte(), (pointer ushr 8).toByte(), (pointer ushr 16).toByte())
                    managedPointerCells += entry until entry + 3
                }
            }
        }
        if (hook != null) {
            val hookWrites = MusicTransferLoader.patchWrites(parser, hook.snesAddress)
            allocated += hook to hookWrites.getValue(hook.pcOffset)
            val patch = parser.snesToPc(MusicTransferLoader.PATCH_SNES)
            require(sourceRanges.none { patch <= it.last && patch + 6 > it.first }) { "Music loader patch overlaps live transfer data" }
            writes += patch to hookWrites.getValue(patch)
        }
        for ((allocation, _) in allocated) require((sourceRanges + metadata).none {
            allocation.pcOffset <= it.last && allocation.pcOffset + allocation.size > it.first
        }) { "Music allocation overlaps live source or loader data" }
        // Read precisely the serialized result before touching any input bytes.
        val staged = romData.copyOf()
        val physical = sortedMapOf<Int, Byte>()
        for ((at, data) in writes + allocated.map { it.first.pcOffset to it.second }) data.forEachIndexed { i, byte ->
            require(at + i in staged.indices) { "Music write exceeds ROM bounds" }
            require(physical[at + i]?.let { it == byte } != false) { "Music write plan overlaps incompatibly" }
            physical[at + i] = byte
            staged[at + i] = byte
        }
        val exported = RomParser(staged)
        val initial = SpcData.buildInitialSpcRam(parser)
        val concrete = pointers.keys.filter { it > 0 }.associateWith { songSet ->
            val stream = SpcTransferStream.read(exported, SpcData.readSongSetPointer(exported, songSet))
            val ram = initial.copyOf().also { SpcData.applyTransferBlocks(it, stream.blocks) }
            val expected = banks[songSet]?.ram ?: MusicBankResolver.sourceRam(parser, project, songSet)
            check(ram.contentEquals(expected)) { "Music prefix/export disagrees with bank ${MusicInstrumentBanks.key(songSet)}" }
            val bytes = sortedMapOf<Int, Int>()
            for (block in stream.blocks) block.data.forEachIndexed { i, value -> bytes[block.destAddr + i] = value.toInt() and 255 }
            MusicBankResolver.Resolved(ram, SpcData.packSpcBytesToWrites(bytes), 0, false)
        }
        val checked = MusicBankTransitions.inspect(parser, project, concrete)
        checked.requireSafe()
        check(checked.instrumentRestorations.isEmpty()) { "Serialized instrument restorations are incomplete" }
        check(checked.sampleDirectoryRestorations.isEmpty()) { "Serialized sample directory restorations are incomplete" }
        // Publish only after every stream, bank, transition and allocation has passed.
        for ((allocation, data) in allocated) allocator.validateWrite(allocation, data)
        val costs = plans.associate { plan ->
            val cost = BankCost(plan.name, plan.relocated?.size ?: 0, prefixes[plan]?.size ?: 0,
                plan.sequencePrefix.values.sumOf { it.size }, plan.patches.sumOf { it.second.size })
            plan.songSet to cost
        } + shared.mapValues { (set, root) ->
            BankCost("${MusicInstrumentBanks.key(set)} · ${MusicCatalog.bankName(project, set)}", 0, 0, 0, 0, root)
        }
        for (cost in costs.values) onLog("[EXPORT] Bank ${cost.summary()}")
        return Plan(
            patchedCount = songSets.sumOf { banks.getValue(it).patchedTracks },
            writes = SpcData.packSpcBytesToWrites(physical.mapValues { it.value.toInt() and 0xFF }),
            allocations = allocated.map { it.first },
            managedPointerCells = managedPointerCells.distinct(),
            bankCosts = costs,
        )
    }

    private fun mergeWrites(groups: List<WriteGroup>): Map<Int, ByteArray> {
        val bytes = sortedMapOf<Int, Int>()
        val sources = mutableMapOf<Int, String>()
        for (group in groups) for ((offset, data) in group.writes) data.forEachIndexed { index, value ->
            val pc = offset + index
            val byte = value.toInt() and 0xFF
            val previous = bytes[pc]
            require(previous == null || previous == byte || group.overridableRanges.any { pc in it }) {
                "Music write plan overlaps incompatibly at PC 0x${pc.toString(16)}: " +
                    "${sources.getValue(pc)} writes 0x${checkNotNull(previous).toString(16).padStart(2, '0')}, " +
                    "${group.label} writes 0x${byte.toString(16).padStart(2, '0')}"
            }
            bytes[pc] = byte
            sources[pc] = group.label
        }
        return SpcData.packSpcBytesToWrites(bytes)
    }

    private fun musicTransferBanks(parser: RomParser, rom: ByteArray): List<Int> {
        return musicTransferBankPriority().filter {
            val start = parser.snesToPc((it shl 16) or 0x8000)
            val end = parser.snesToPc((it shl 16) or 0xFFFF) + 1
            start >= 0 && end <= rom.size && start < end
        }
    }
}

/** Flexible SPC uploads must leave native level-data relocation banks until last. */
internal fun musicTransferBankPriority(): List<Int> {
    val preferred = listOf(0xB8, 0x85, 0x83, 0x89)
    val levelDataFallback = (0xC0..0xCE) + (0xE0..0xFF)
    val general = (0x80..0xFF).filterNot { it in preferred || it in levelDataFallback }
    return preferred + general + levelDataFallback
}

/** Retry only. Prefer the tightest aligned hole, keeping scarce door/PLM, room and level
 * banks as fallbacks. The typed allocator still decides whether each address is usable. */
internal fun packedMusicBanks(allocator: RomFreeSpaceAllocator, allowed: List<Int>, alignment: Int): List<Int> {
    val capacities = allocator.snapshot(allowed).banks.associate { bank ->
        bank.bank to (bank.ranges.maxOfOrNull { range ->
            range.length - (alignment - range.pcStart % alignment) % alignment
        } ?: 0)
    }
    return allowed.sortedWith(compareBy<Int> {
        when (it) {
            in 0xC0..0xCE, in 0xE0..0xFF -> 2
            0x83, 0x84, 0x8C, 0x8F, 0xA1, 0xB4 -> 1
            else -> 0
        }
    }.thenBy { capacities[it] ?: 0 })
}
