package com.supermetroid.editor.ui

import com.supermetroid.editor.asm.AsmCompiledBuildBase
import com.supermetroid.editor.data.ProjectPaths
import com.supermetroid.editor.util.StagedOutputs
import com.supermetroid.editor.data.RoomRepository
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.declaresSharedRomWrite
import com.supermetroid.editor.data.enabledPatchVariantConflicts
import com.supermetroid.editor.data.enabledPatchIncompatibilities
import com.supermetroid.editor.data.withVanillaHexPatchPreconditions
import com.supermetroid.editor.rom.RomSegmentAllocationException
import com.supermetroid.editor.rom.RomSegmentFailure
import com.supermetroid.editor.rom.BossSpriteExportSafety
import com.supermetroid.editor.rom.BabyMetroidPatch
import com.supermetroid.editor.rom.CommunitySamusSourceCodec
import com.supermetroid.editor.rom.EnvironmentalDamagePatch
import com.supermetroid.editor.rom.EnvironmentalTemperatureMenuPatch
import com.supermetroid.editor.rom.SaveLoadHeatProtectionPatch
import com.supermetroid.editor.rom.SuitPatches
import com.supermetroid.editor.rom.LZ5Compressor
import com.supermetroid.editor.rom.ProjectRoomExportException
import com.supermetroid.editor.rom.MapExplorationSave
import com.supermetroid.editor.rom.ProjectRoomExporter
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomAllocation
import com.supermetroid.editor.rom.RomFreeSpaceAllocator
import com.supermetroid.editor.rom.RomFreeSpaceSnapshot
import com.supermetroid.editor.rom.RomSegmentKind
import com.supermetroid.editor.rom.RomSegmentAllocationRegistry
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.PatchPickups
import com.supermetroid.editor.rom.BeamInventoryPatch
import com.supermetroid.editor.rom.AutoChargePatch
import com.supermetroid.editor.rom.SteadyShotPatch
import com.supermetroid.editor.rom.ChargeUpgradesPatch
import com.supermetroid.editor.rom.GtCodePatch
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.RomOverlapPolicy
import com.supermetroid.editor.rom.RomWriteKind
import com.supermetroid.editor.rom.RomWritePlan
import com.supermetroid.editor.rom.RomWritePlanException
import com.supermetroid.editor.rom.RomWritePlanReport
import com.supermetroid.editor.rom.CreditsData
import com.supermetroid.editor.rom.RomResourceAccess
import com.supermetroid.editor.rom.RomResourceClaim
import com.supermetroid.editor.rom.RomValidator
import com.supermetroid.editor.rom.RoomNamePauseMapPatch
import com.supermetroid.editor.rom.TextCategory
import com.supermetroid.editor.rom.NewGameStart
import com.supermetroid.editor.rom.TextData
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.readU24
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Preserve an existing build if the final disk write fails. A same-directory
 * temporary file keeps the move on one filesystem; platforms without atomic
 * replacement still get a completed temp file before replacement is attempted.
 */
internal fun writeBytesAtomically(target: File, bytes: ByteArray) {
    val parent = target.absoluteFile.parentFile
        ?: throw IllegalArgumentException("Output '${target.absolutePath}' has no parent directory")
    require(parent.isDirectory) { "Output directory '${parent.absolutePath}' does not exist" }
    val temp = File.createTempFile(".${target.name}.", ".tmp", parent)
    try {
        FileOutputStream(temp).use { stream ->
            stream.write(bytes)
            stream.fd.sync()
        }
        try {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } finally {
        if (temp.exists()) temp.delete()
    }
}

/** Create erased LoROM banks without mutating or replacing the loaded 3 MiB base. */
internal fun managedExpandedRomBase(baseRom: ByteArray, headerSize: Int): ByteArray {
    val bodySize = baseRom.size - headerSize
    require(bodySize in setOf(RomConstants.ROM_SIZE, RomConstants.EXPANDED_ROM_SIZE)) {
        "Managed ROM expansion requires a 3 MiB or 4 MiB LoROM body; found $bodySize bytes"
    }
    if (bodySize == RomConstants.EXPANDED_ROM_SIZE) return baseRom.copyOf()
    return baseRom.copyOf(headerSize + RomConstants.EXPANDED_ROM_SIZE).also { expanded ->
        expanded.fill(0xFF.toByte(), baseRom.size, expanded.size)
    }
}

private fun ByteArray.hexAt(offset: Int, count: Int): String {
    if (offset < 0 || offset >= size) return "<out-of-range>"
    val end = (offset + count).coerceAtMost(size)
    return (offset until end).joinToString(" ") { (this[it].toInt() and 0xFF).toString(16).padStart(2, '0') }
}

/**
 * Spider Ball's optional active-state tint installs vanilla-derived morph-ball
 * DMA definitions and graphics in Samus-owned banks. A catalog injection owns
 * those same banks and already supplies its character's morph-ball art, so the
 * safe combined behavior is to retain that art while applying Spider Ball's
 * movement, item, menu, and persistence records.
 */
private val SPIDER_BALL_COMMUNITY_OMITTED_WRITE_OFFSETS = setOf(
    0x080647L, // Draw hook 1.
    0x0809F9L, // Draw hook 2.
    0x080A45L, // Draw hook 3.
    0x096DF4L, // Active-state DMA wrapper.
    0x097100L, // Vanilla-derived morph-ball DMA definitions.
    0x0FF740L, // Vanilla-derived morph-ball tile graphics.
    0x08801CL, // Vanilla pose-handler dispatch hook 1.
    0x088024L, // Vanilla pose-handler dispatch hook 2.
    0x088036L, // Vanilla pose-handler dispatch hook 3.
    0x088038L, // Vanilla pose-handler dispatch hook 4.
    0x08803AL, // Vanilla pose-handler dispatch hook 5.
    0x0880BEL, // Vanilla-only pose guard.
)

private const val COMMUNITY_SPIDER_POSE_TRAMPOLINE_PC = 0x087680L
private const val COMMUNITY_SPIDER_POSE_HOOK_PC = 0x0881A9L

private fun communitySpiderPoseCompatibilityWrites(): List<PatchWrite> {
    // The catalog injector's shared pose routine starts with:
    //   LDA $8B / BEQ $81DB
    // Redirect it through bank $90 while Spider Ball is active, then jump back
    // to the exact original branch destinations when it is not.
    val trampoline = listOf(
        0xAD, 0x1C, 0x0A,       // LDA $0A1C (Spider Ball active word)
        0xC9, 0x5A, 0x5A,       // CMP #$5A5A
        0xF0, 0x0C,             // BEQ SpiderActive
        0xA5, 0x8B,             // Original LDA $8B
        0xF0, 0x04,             // BEQ OriginalZeroBranch
        0x5C, 0xAD, 0x81, 0x91, // JML $91:81AD
        0x5C, 0xDB, 0x81, 0x91, // JML $91:81DB
        0x5C, 0x86, 0x80, 0x91, // JML $91:8086 (RTS back to pose wrapper)
    )
    return listOf(
        PatchWrite(
            offset = COMMUNITY_SPIDER_POSE_TRAMPOLINE_PC,
            bytes = trampoline,
            expectedBytes = List(trampoline.size) { 0xFF },
        ),
        PatchWrite(
            offset = COMMUNITY_SPIDER_POSE_HOOK_PC,
            bytes = listOf(0x5C, 0x80, 0xF6, 0x90), // JML $90:F680
            expectedBytes = listOf(0xA5, 0x8B, 0xF0, 0x2E),
        ),
    )
}

internal fun buildIpsPatch(original: ByteArray, patched: ByteArray): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    out.write("PATCH".toByteArray(Charsets.US_ASCII))

    var i = 0
    val len = maxOf(original.size, patched.size)
    fun originalByte(index: Int): Byte = if (index < original.size) original[index] else 0
    fun patchedByte(index: Int): Byte = if (index < patched.size) patched[index] else 0
    while (i < len) {
        if (originalByte(i) != patchedByte(i)) {
            val start = i
            while (i < len && originalByte(i) != patchedByte(i) && (i - start) < 0xFFFF) i++
            val size = i - start

            // IPS record: 3-byte offset, 2-byte size, data
            out.write((start shr 16) and 0xFF)
            out.write((start shr 8) and 0xFF)
            out.write(start and 0xFF)
            out.write((size shr 8) and 0xFF)
            out.write(size and 0xFF)
            for (offset in start until start + size) out.write(patchedByte(offset).toInt() and 0xFF)
        } else {
            i++
        }
    }

    out.write("EOF".toByteArray(Charsets.US_ASCII))
    if (original.size != patched.size) {
        require(patched.size <= 0xFFFFFF) { "IPS target is larger than the 24-bit format limit" }
        out.write((patched.size shr 16) and 0xFF)
        out.write((patched.size shr 8) and 0xFF)
        out.write(patched.size and 0xFF)
    }
    return out.toByteArray()
}

/**
 * Fully validated, in-memory output of the exact ROM export transaction.
 *
 * Keeping this result independent from disk I/O lets the ASM workspace inspect
 * the same bytes and ownership report that Export ROM will use. Neither array
 * aliases the parser or write planner.
 */
internal data class RomBuildResult(
    val loadedRom: ByteArray,
    val baselineRom: ByteArray,
    val resultRom: ByteArray,
    val headerSize: Int,
    val writeReport: RomWritePlanReport,
    val roomsPatched: Int,
    val patchesApplied: Int,
    val musicPatched: Int,
    val graphicsPatched: Int,
    val samusPatched: Int,
    val minimapPatched: Int,
    val textPatched: Int,
    val asmPatched: Int,
    val sourcePatched: Int = 0,
    val sourceAssetPatched: Int = 0,
    val sourceRoomPatched: Int = 0,
    val sourcePatchPatched: Int = 0,
    /** Exact shared-allocator state before and after this successful transaction. */
    val romSpaceBefore: RomFreeSpaceSnapshot = RomFreeSpaceSnapshot(emptyList(), emptyList()),
    val romSpaceAfter: RomFreeSpaceSnapshot = RomFreeSpaceSnapshot(emptyList(), emptyList()),
    /** Actual build placements keyed by durable project room ID. Disposable, never written into project data. */
    val newRoomIds: Map<String, Int> = emptyMap(),
    val sourceStateOrder: Map<Int, List<String>> = emptyMap(),
) {
    val hasSemanticEdits: Boolean
        get() = roomsPatched > 0 || patchesApplied > 0 || musicPatched > 0 ||
            graphicsPatched > 0 || samusPatched > 0 || minimapPatched > 0 ||
            textPatched > 0 || asmPatched > 0 || sourcePatched > 0 || sourceAssetPatched > 0 ||
            sourceRoomPatched > 0 || sourcePatchPatched > 0
}

internal data class RomSpaceBuildSnapshot(
    val headerSize: Int,
    val romBodySize: Int,
    val before: RomFreeSpaceSnapshot,
    val current: RomFreeSpaceSnapshot,
    val allocationFailure: RomSegmentFailure?,
    val writeReport: RomWritePlanReport,
)

/**
 * Handles all ROM patching and export logic for a given [project] snapshot.
 *
 * Callers are responsible for any pre-export setup (e.g. seeding default patches,
 * saving project state) before constructing this class. [onLog] receives diagnostic
 * log lines; [onStatus] receives user-visible status messages.
 */
internal class RomExporter(
    private val project: SmEditProject,
    private val romParser: RomParser,
    private val onLog: (String) -> Unit = {},
    private val onStatus: (String) -> Unit = {},
    private val logWritePlanDetails: Boolean = true,
    private val compiledAsmBase: AsmCompiledBuildBase? = null,
    private val sourcePlmSets: Map<Int, Map<String, com.supermetroid.editor.rom.SourcePlmResource>> = emptyMap(),
    private val sourceInitialScrolls: Map<Int, Map<String, com.supermetroid.editor.rom.SourceInitialScrollResource>> = emptyMap(),
    private val sourceFx: Map<Int, Map<String, com.supermetroid.editor.rom.SourceFxResource>> = emptyMap(),
    private val sourceEnemies: Map<Int, Map<String, com.supermetroid.editor.rom.SourceEnemyResources>> = emptyMap(),
    private val sourceLayouts: Map<Int, Map<String, com.supermetroid.editor.rom.SourceRoomLayoutResource>> = emptyMap(),
    private val sourceRoomProperties: Map<Int, com.supermetroid.editor.rom.SourceRoomProperties> = emptyMap(),
    private val sourceSelectors: Map<Int, com.supermetroid.editor.rom.SourceRoomSelectors> = emptyMap(),
    private val sourceDoors: Map<Int, com.supermetroid.editor.rom.SourceRoomDoors> = emptyMap(),
    private val projectFilePath: String = "",
    private val onRomSpaceSnapshot: (RomSpaceBuildSnapshot) -> Unit = {},
) {

    fun build(): RomBuildResult? {
        var retry = false
        val initial = buildAttempt(packUploads = false) { retry = true }
        // Start a new transaction. No reservations, claims or partial bytes from the first pass survive.
        return if (retry) buildAttempt(packUploads = true) {} else initial
    }

    private fun buildAttempt(packUploads: Boolean, retry: () -> Unit): RomBuildResult? {
        val longBeam = project.patches.firstOrNull { it.id == LongBeamPatch.PATCH_ID }
        val unavailableLongBeam = sourcePlmSets.values.asSequence().flatMap { it.values.asSequence() }
            .flatMap { it.entries.asSequence() }.firstNotNullOfOrNull { LongBeamPatch.placementProblem(longBeam, it.id) }
        if (unavailableLongBeam != null) {
            onStatus(unavailableLongBeam)
            onLog("ERROR: $unavailableLongBeam")
            return null
        }
        if (BeamAmmoPatch.enabled(project.patches) == null &&
            (BeamAmmoPatch.hasPlacements(project) || sourcePlmSets.values.any { room ->
                room.values.any { set -> set.entries.any { BeamAmmoPatch.ownsPlacement(it.id) } }
            })
        ) {
            onStatus(BeamAmmoPatch.PLACEMENT_DEPENDENCY)
            onLog("ERROR: ${BeamAmmoPatch.PLACEMENT_DEPENDENCY}")
            return null
        }
        if ((project.asmWorkspace.enemyTuningSourceKeys.isNotEmpty() || project.asmWorkspace.beamDamageSourceKeys.isNotEmpty() ||
                project.asmWorkspace.bossStatsSourceKeys.isNotEmpty() || project.asmWorkspace.patchSourceKeys.isNotEmpty() ||
                project.asmWorkspace.disabledPatchValues.isNotEmpty()) && compiledAsmBase == null) {
            onStatus("Authored tuning or patch data requires its validated ASM build.")
            onLog("ERROR: Authored tuning or patch data requires its validated ASM build.")
            return null
        }
        if (project.asmWorkspace.creditsSourceVersion != 0 && compiledAsmBase == null) {
            onStatus("Source-authored credits require their validated ASM build.")
            onLog("ERROR: Source-authored credits require their validated ASM build.")
            return null
        }
        fun compiledRoomId(id: Int) = project.newRoomForPreviewId(id)?.let { compiledAsmBase?.generatedNewRoomIds?.get(it.id) } ?: id
        val romPath = project.romPath
        if (romPath.isEmpty()) return null
        if (project.rooms.values.any { it.asmDoorSourceVersion != 0 && it.roomId !in sourceDoors && project.roomKey(compiledRoomId(it.roomId)) !in compiledAsmBase?.generatedRoomIds.orEmpty() }) {
            onLog("ERROR: Authored doors require validated ASM build inputs.")
            onStatus("Authored doors require validated ASM build inputs.")
            return null
        }
        if (project.rooms.values.any { it.asmStateSelectorsSourceVersion != 0 && it.roomId !in sourceSelectors && project.roomKey(compiledRoomId(it.roomId)) !in compiledAsmBase?.generatedRoomIds.orEmpty() }) {
            onLog("ERROR: Authored selectors require validated ASM build inputs.")
            onStatus("Authored selectors require validated ASM build inputs.")
            return null
        }
        if (project.rooms.values.any { it.asmRoomPropertiesSourceVersion != 0 && it.roomId !in sourceRoomProperties && project.roomKey(compiledRoomId(it.roomId)) !in compiledAsmBase?.generatedRoomIds.orEmpty() }) {
            onLog("ERROR: Authored room header/state properties require validated ASM build inputs.")
            onStatus("Authored room header/state properties require validated ASM build inputs.")
            return null
        }
        if (project.rooms.values.any { it.asmLayoutSourceVersion != 0 && it.roomId !in sourceLayouts && project.roomKey(compiledRoomId(it.roomId)) !in compiledAsmBase?.generatedRoomIds.orEmpty() }) {
            onLog("ERROR: Authored room layouts require validated ASM build inputs.")
            onStatus("Authored room layouts require validated ASM build inputs.")
            return null
        }
        if (project.rooms.values.any { it.asmEnemySourceVersion != 0 && it.roomId !in sourceEnemies && project.roomKey(compiledRoomId(it.roomId)) !in compiledAsmBase?.generatedRoomIds.orEmpty() }) {
            onLog("ERROR: Authored enemy populations/GFX require validated ASM build inputs.")
            onStatus("Authored enemy populations/GFX require validated ASM build inputs.")
            return null
        }
        if (project.rooms.values.any { it.asmFxSourceVersion != 0 && it.roomId !in sourceFx && project.roomKey(compiledRoomId(it.roomId)) !in compiledAsmBase?.generatedRoomIds.orEmpty() }) {
            onLog("ERROR: Authored room effects require their validated ASM build inputs.")
            onStatus("Authored room effects require their validated ASM build inputs.")
            return null
        }
        if (project.rooms.values.any { it.asmInitialScrollSourceVersion != 0 && it.roomId !in sourceInitialScrolls &&
                project.roomKey(compiledRoomId(it.roomId)) !in compiledAsmBase?.generatedRoomIds.orEmpty() }) {
            onLog("ERROR: Authored initial scrolls require their validated ASM build inputs.")
            onStatus("Authored initial scrolls require their validated ASM build inputs.")
            return null
        }
        val missingObjects = project.rooms.values.filter { it.asmPlmSourceVersion != 0 && it.roomId !in sourcePlmSets &&
            project.roomKey(compiledRoomId(it.roomId)) !in compiledAsmBase?.generatedRoomIds.orEmpty() }
        if (missingObjects.isNotEmpty()) {
            val message = "Authored room objects require their validated ASM build inputs."
            onLog("ERROR: $message")
            onStatus(message)
            return null
        }
        for (binding in project.asmWorkspace.plmSourceBindings) {
            val start = 0x70000 + binding.pointer
            val end = start + binding.entryCount * 6 + 2
            if (compiledAsmBase == null || (start until end).any { pc ->
                    compiledAsmBase.sourceOwnedRanges.none { pc >= it.pcOffset && pc < it.pcOffset + it.length }
                }) {
                val message = "Source-linked objects (${binding.label}) require the validated ASM build path."
                onLog("ERROR: $message")
                onStatus(message)
                return null
            }
        }
        hydratePatchSafetyMetadata()
        onLog("[EXPORT] Starting export — romPath=$romPath, romSize=${romParser.getRomData().size}")
        onLog("[EXPORT] Project spriteTileBlocks keys: ${project.customGfx.spriteTileBlocks.keys}")
        val originalRom = romParser.copyRomData()
        val buildBase = compiledAsmBase?.romBytes ?: originalRom
        val headerSize = if (buildBase.size % 0x8000 == RomConstants.SMC_HEADER_SIZE) {
            RomConstants.SMC_HEADER_SIZE
        } else {
            0
        }
        val baselineRom = compiledAsmBase?.let { compiled ->
            originalRom.copyOfRange(0, headerSize) + compiled.referenceRomBody
        } ?: originalRom
        val inputRomHash = compiledAsmBase?.referenceRomSha256
            ?: bytesSha256(buildBase.copyOfRange(headerSize, buildBase.size))
        if (compiledAsmBase != null) {
            val managedCodeSegments = compiledAsmBase.segmentPlacements.count {
                it.request.kind == RomSegmentKind.MANAGED_CODE || it.request.kind == RomSegmentKind.HOOK_HELPER
            }
            onLog(
                "[ASM-BUILD] ${compiledAsmBase.assemblerVersion} compiled project source; " +
                    "${compiledAsmBase.sourceOwnedRanges.size} authored range(s), " +
                    "$managedCodeSegments managed code segment(s), " +
                    "${compiledAsmBase.generatedAssetClaims.size} generated asset range(s), " +
                    "${compiledAsmBase.generatedRoomClaims.size} generated room range(s), " +
                    "${compiledAsmBase.generatedPatchClaims.size} ASM patch range(s)"
            )
        }
        val communitySamusArtifact = try {
            project.customGfx.samusCommunitySource
                ?.let(CommunitySamusSourceCodec::load)
                ?.injectionArtifact
        } catch (problem: Exception) {
            val message = "Export failed safely: ${problem.message ?: problem::class.simpleName}"
            onLog("ERROR: $message")
            onStatus(message)
            return null
        }
        val exportBase = try {
            communitySamusArtifact?.let {
                CommunitySamusRomInjector.expandedBase(buildBase, headerSize, inputRomHash, it)
            } ?: if (project.asmWorkspace.expandRomTo4MiB || project.patches.any {
                    it.enabled && it.configType == INTRO_SEQUENCE_CONFIG_TYPE
                }) {
                managedExpandedRomBase(buildBase, headerSize)
            } else {
                buildBase
            }
        } catch (problem: RomWritePlanException) {
            val message = "Export failed safely: ${problem.message}"
            onLog("ERROR: $message")
            onStatus(message)
            return null
        }
        if (exportBase.size > buildBase.size) {
            val source = when {
                communitySamusArtifact != null -> "community Samus output"
                project.patches.any { it.enabled && it.configType == INTRO_SEQUENCE_CONFIG_TYPE } -> "managed intro scenes"
                else -> "managed project capacity"
            }
            onLog("[ROM-SPACE] Expanded build to 4 MiB for $source; banks \$E0–\$FF are allocator-managed")
        }
        val writePlan = RomWritePlan(
            exportBase,
            headerSize,
            preassembledWrites = compiledAsmBase?.preassembledAssetWrites.orEmpty(),
        )
        compiledAsmBase?.sourceOwnedRanges?.forEachIndexed { index, range ->
            writePlan.claimCurrentRange(
                owner = range.owner,
                label = "${range.label} ${index + 1}/${compiledAsmBase.sourceOwnedRanges.size}",
                offset = range.pcOffset,
                size = range.length,
                kind = RomWriteKind.ASM_SOURCE,
            )
        }
        compiledAsmBase?.generatedAssetClaims?.forEach { claim ->
            writePlan.claimCurrentRange(
                owner = claim.owner,
                label = claim.label,
                offset = claim.pcOffset,
                size = claim.length,
                kind = RomWriteKind.ASM_ASSET,
            )
        }
        compiledAsmBase?.generatedRoomClaims?.forEach { claim ->
            writePlan.claimCurrentRange(
                owner = claim.owner,
                label = claim.label,
                offset = claim.pcOffset,
                size = claim.length,
                kind = RomWriteKind.ASM_ROOM,
            )
        }
        compiledAsmBase?.generatedPatchClaims?.forEach { claim ->
            writePlan.claimCurrentRange(
                owner = claim.owner,
                label = "ASM backend · ${claim.label}",
                offset = claim.pcOffset,
                size = claim.length,
                kind = RomWriteKind.ASM_PATCH,
            )
        }
        val compiledClaimedRanges = compiledAsmBase?.let { base ->
            base.sourceOwnedRanges.map { it.pcOffset until it.pcOffset + it.length } +
                base.generatedAssetClaims.map { it.pcOffset until it.endExclusive } +
                base.generatedRoomClaims.map { it.pcOffset until it.endExclusive } +
                base.generatedPatchClaims.map { it.pcOffset until it.endExclusive }
        }.orEmpty()
        val compiledSourceSegmentBytes = compiledAsmBase?.segmentPlacements.orEmpty()
            .filter { it.request.kind == RomSegmentKind.MANAGED_CODE || it.request.kind == RomSegmentKind.HOOK_HELPER }
            .sumOf { it.allocation.size }
        compiledAsmBase?.segmentPlacements.orEmpty().forEach { placement ->
            val allocation = placement.allocation
            val range = allocation.pcOffset until allocation.pcOffset + allocation.size
            var uncovered = listOf(range)
            compiledClaimedRanges.forEach { claimed ->
                uncovered = uncovered.flatMap { piece ->
                    val start = maxOf(piece.first, claimed.first)
                    val endExclusive = minOf(piece.last + 1, claimed.last + 1)
                    if (start >= endExclusive) listOf(piece) else listOfNotNull(
                        (piece.first until start).takeIf { !it.isEmpty() },
                        (endExclusive until piece.last + 1).takeIf { !it.isEmpty() },
                    )
                }
            }
            uncovered.forEachIndexed { index, piece ->
                writePlan.claimCurrentRange(
                    owner = placement.request.owner,
                    label = placement.request.label + if (uncovered.size == 1) "" else " · ${index + 1}/${uncovered.size}",
                    offset = piece.first,
                    size = piece.count(),
                    kind = RomWriteKind.ASM_SOURCE,
                )
            }
        }
        val romData = writePlan.romData
        // The generated room backend has already applied GUI conditions/pointers.
        // Validate the authored manifest against the same source input used by
        // planning, retaining real source mismatches instead of comparing an edit
        // with its own output. Final bytes still undergo parity/postflight checks.
        val validationBase = if (compiledAsmBase?.generatedRoomClaims.orEmpty().isNotEmpty()) {
            requireNotNull(compiledAsmBase?.roomValidationRomBytes) {
                "Generated room source is missing its pre-materialization validation input"
            }
        } else buildBase
        val buildBaseParser = RomParser(validationBase)
        val allocationParser = RomParser(romData)
        val asmFreeRanges = compiledAsmBase?.verifiedFreeRanges.orEmpty().map { range ->
            range.copy(pcStart = headerSize + range.pcStart, pcEndExclusive = headerSize + range.pcEndExclusive)
        }
        val freeSpaceAllocator = RomFreeSpaceAllocator(
            romData = romData,
            snesToPc = allocationParser::snesToPc,
            pcToSnes = allocationParser::pcToSnes,
            guardBytes = 2,
            freeFillByteForBank = { bank ->
                if (communitySamusArtifact != null && bank in 0xE0..0xFF) 0x00 else 0xFF
            },
            pcAlignmentOrigin = headerSize,
            excludedRanges = compiledAsmBase?.sourceOwnedRanges.orEmpty().map {
                (headerSize + it.pcOffset) until (headerSize + it.pcOffset + it.length)
            },
            verifiedFreeRanges = asmFreeRanges.ifEmpty {
                listOfNotNull(com.supermetroid.editor.rom.SmEditGreyDoors.verifiedVanillaFreeRange(buildBaseParser))
            },
            restrictToVerifiedRanges = asmFreeRanges.isNotEmpty(),
            isByteClaimed = writePlan::isFileOffsetClaimed,
        )
        val segmentRegistry = RomSegmentAllocationRegistry(freeSpaceAllocator)
        compiledAsmBase?.segmentPlacements.orEmpty().forEach { placement ->
            segmentRegistry.adopt(placement, pcOffsetDelta = headerSize)
        }
        val allocatorBanks = List((exportBase.size - headerSize) / 0x8000) { 0x80 + it }
        val romSpaceBefore = segmentRegistry.baselineSnapshot(allocatorBanks)
        var allocationFailure: RomSegmentFailure? = null
        var retrying = false
        var musicSpace = ""
        try {
        val roomsPatched = mutableSetOf<String>()
        var newRoomIds = compiledAsmBase?.generatedNewRoomIds.orEmpty()

        val inventory = RomValidator.captureRoomInventory(buildBaseParser, project)
        val validationRoomIds = inventory.roomIds
        val baselineIssues = RomValidator.validate(
            parser = buildBaseParser,
            roomIds = validationRoomIds,
        ).toSet()
        val preflightIssues = RomValidator.validate(
            parser = buildBaseParser,
            roomIds = validationRoomIds,
            project = project,
        )
        for (issue in preflightIssues) {
            val origin = if (issue in baselineIssues) "BASE-ROM " else "PROJECT "
            onLog("[PREFLIGHT] $origin${issue.severity}: ${issue.category}: ${issue.roomContext()}${issue.message}")
        }
        // A known issue already present in the input ROM is useful diagnostic
        // context, but cannot make every unrelated project export impossible.
        // Only errors introduced by project data block this transaction.
        val preflightErrors = preflightIssues.filter {
            it.severity == RomValidator.Severity.ERROR && it !in baselineIssues
        }
        if (preflightErrors.isNotEmpty()) {
            val first = preflightErrors.first()
            val message = "Export blocked by ${preflightErrors.size} preflight error(s): ${first.roomContext()}${first.message}"
            onLog("ERROR: $message")
            onStatus(message)
            return null
        }

        val patchesApplied: Int
        val musicPatched: Int
        val gfxPatched: Int
        val samusPatched: Int
        val minimapPatched: Int
        val textPatched: Int
        val asmPatched: Int
        try {
            samusPatched = if (communitySamusArtifact != null) {
                val recordCount = CommunitySamusRomInjector.apply(writePlan, communitySamusArtifact, originalRom)
                onLog(
                    "[EXPORT] Applied project Samus '${project.customGfx.samusCommunitySource?.displayName}' " +
                        "($recordCount IPS records, ${communitySamusArtifact.metadata.providerRevision.take(12)})"
                )
                1
            } else {
                0
            }
            // Apply patches FIRST so free-space scanners see code/data already
            // claimed by fixed patches before generated allocators run.
            patchesApplied = applyPatches(
                writePlan,
                inputRomHash,
                freeSpaceAllocator,
                communitySamusActive = communitySamusArtifact != null,
            ) ?: return null

            val musicOwner = "music:project"
            val musicPlan = MusicRomExporter(project, onLog).planMusicEdits(
                writePlan.romData,
                freeSpaceAllocator.scoped(
                    owner = musicOwner,
                    kind = RomSegmentKind.MUSIC,
                    idPrefix = musicOwner,
                    constraint = "SPC upload data and loader pointers must remain LoROM-addressable",
                ),
                packUploads = packUploads,
            )
            if (musicPlan.reservedBytes > 0) {
                val largest = musicPlan.bankCosts.values.filter { it.reservedBytes > 0 }
                    .sortedByDescending { it.reservedBytes }.take(3)
                musicSpace = "Music reserved ${musicPlan.reservedBytes} B across the ROM." +
                    largest.joinToString("") { "\n  ${it.summary()}" }
                onLog("[ROM-SPACE] $musicSpace")
            }
            val musicBytes = musicPlan.writes.flatMap { (offset, bytes) ->
                bytes.indices.map { index -> offset + index to bytes[index] }
            }.toMap()
            for (allocation in musicPlan.allocations) {
                val bytes = ByteArray(allocation.size) { index ->
                    requireNotNull(musicBytes[allocation.pcOffset + index]) {
                        "Music allocation '${allocation.label}' has no serialized byte at +$index"
                    }
                }
                writePlan.addAllocation(allocation, bytes, RomWriteKind.MUSIC)
            }
            val allocationRanges = musicPlan.allocations.map { it.pcOffset until it.pcOffset + it.size }
            for ((offset, bytes) in musicPlan.writes) {
                var index = 0
                while (index < bytes.size) {
                    while (index < bytes.size && allocationRanges.any { offset + index in it }) index++
                    if (index >= bytes.size) break
                    val start = index
                    while (index < bytes.size && allocationRanges.none { offset + index in it }) index++
                    val chunk = bytes.copyOfRange(start, index)
                    val fileOffset = offset + start
                    writePlan.add(
                        owner = musicOwner,
                        label = "Project music edits",
                        offset = fileOffset - writePlan.headerSize,
                        bytes = chunk.map { it.toInt() and 0xFF },
                        kind = RomWriteKind.MUSIC,
                        expectedBefore = (fileOffset until fileOffset + chunk.size)
                            .map { writePlan.romData[it].toInt() and 0xFF },
                    )
                }
            }
            musicPatched = musicPlan.patchedCount
            if (musicPatched > 0) onLog("[EXPORT] Patched $musicPatched music track edit(s)")

            claimPerFrameHookResources(writePlan)
            applyPerFrameHook(writePlan)

            try {
                if (ProjectRoomExporter.hasRoomEdits(project)) {
                    val compiledRoomIds = compiledAsmBase?.generatedRoomIds.orEmpty()
                    if (compiledAsmBase?.generatedRoomClaims.orEmpty().isNotEmpty()) {
                        require(compiledRoomIds.isNotEmpty()) {
                            "Compiled room source has byte claims but no room identities"
                        }
                        roomsPatched.addAll(compiledRoomIds)
                        onLog(
                            "[EXPORT] ASM backend supplied the complete room graph for " +
                                "${compiledRoomIds.size} room(s)"
                        )
                    } else {
                        val owner = "room-graph:project"
                        val beforeRooms = writePlan.romData.copyOf()
                        val plannedRooms = beforeRooms.copyOf()
                        val planningAllocator = freeSpaceAllocator.forkForPlanning(plannedRooms)
                        val roomExportResult = ProjectRoomExporter(
                            project = project,
                            romParser = RomParser(plannedRooms),
                            romData = plannedRooms,
                            roomAreaOverrides = project.rooms.mapNotNull { (key, edits) ->
                                val roomId = key.toIntOrNull(16) ?: return@mapNotNull null
                                edits.effectiveHeaderChange?.area?.let { roomId to it }
                            }.toMap(),
                            freeSpaceAllocator = planningAllocator.scoped(
                                owner = owner,
                                kind = RomSegmentKind.ROOM_DATA,
                                idPrefix = owner,
                                constraint = "Each native room pointer retains its bank-specific width and bank",
                            ),
                            onLog = onLog,
                            sourcePlmSets = sourcePlmSets,
                            sourceInitialScrolls = sourceInitialScrolls,
                            sourceFx = sourceFx,
                            sourceEnemies = sourceEnemies,
                            sourceLayouts = sourceLayouts,
                            sourceRoomProperties = sourceRoomProperties,
                            sourceSelectors = sourceSelectors,
                            sourceDoors = sourceDoors,
                            projectArrivalSymbols = compiledAsmBase?.let {
                                com.supermetroid.editor.asm.resolveProjectDoorArrivals(project, it)
                            }.orEmpty(),
                            greyDoorAsmSymbols = com.supermetroid.editor.asm.resolveGreyDoorPredicates(sourcePlmSets, compiledAsmBase),
                        ).exportRooms()
                        writePlan.addPlannedImage(
                            before = beforeRooms,
                            planned = plannedRooms,
                            allocations = roomExportResult.allocations,
                            owner = owner,
                            label = "Project room graph",
                            kind = RomWriteKind.ROOM,
                            overlapPolicy = RomOverlapPolicy.ALLOW_SAME_OWNER,
                        )
                        freeSpaceAllocator.adoptPlanning(planningAllocator, roomExportResult.allocations)
                        roomsPatched.addAll(roomExportResult.roomsPatched)
                        newRoomIds = roomExportResult.newRoomIds
                        for ((pcOffset, label) in roomExportResult.sourceSaveClaims) {
                            writePlan.claimCurrentRange(owner, "Source save $label", pcOffset - writePlan.headerSize, 14, RomWriteKind.ROOM)
                        }
                        for ((pcOffset, size) in roomExportResult.sourceDoorClaims) {
                            writePlan.claimCurrentRange(owner, "Authored DoorDef / connection identity", pcOffset - writePlan.headerSize, size, RomWriteKind.ROOM)
                        }
                        for ((pcOffset, size) in roomExportResult.sourceRoomPropertyClaims) {
                            writePlan.claimCurrentRange(owner, "Authored room header/state scalars", pcOffset - writePlan.headerSize, size, RomWriteKind.ROOM)
                        }
                    }
                }
            } catch (e: ProjectRoomExportException) {
                val message = "Export failed: ${e.message ?: "room edits could not be written safely"}"
                onLog("ERROR: $message")
                onStatus(message)
                return null
            }

            gfxPatched = applyCustomGfxPatches(
                writePlan,
                freeSpaceAllocator.scoped(
                    owner = "graphics:project",
                    kind = RomSegmentKind.GRAPHICS,
                    idPrefix = "graphics:project",
                    constraint = "Tileset and sprite pointer consumers must resolve to one LoROM bank",
                ),
                expandedBanksAvailable = exportBase.size - headerSize >= RomConstants.EXPANDED_ROM_SIZE,
            )
            minimapPatched = applyMinimapEdits(writePlan)
            textPatched = applyTextEdits(writePlan)
            if (project.asmWorkspace.creditsSourceVersion == 0) {
                applyCreditsEdits(
                    writePlan,
                    freeSpaceAllocator.scoped(
                        owner = "credits:instlist",
                        kind = RomSegmentKind.TEXT,
                        idPrefix = "credits:instlist",
                        constraint = "Credits instructions use a 16-bit bank-\$8C pointer",
                    ),
                )
            }
            asmPatched = applyCustomAsm(
                writePlan,
                freeSpaceAllocator.scoped(
                    owner = "custom-asm:project",
                    kind = RomSegmentKind.CUSTOM_ASM,
                    idPrefix = "custom-asm:project",
                    constraint = "Custom ASM pointers are 16-bit bank-local operands",
                ),
            )
            val extraMapGroups = MapExplorationSave.install(buildBaseParser, validationRoomIds, newRoomIds.values,
                writePlan, freeSpaceAllocator)
            if (extraMapGroups > 0) onLog("[EXPORT] Extended exploration saves for $extraMapGroups additional map bytes")
            for (patch in project.patches.filter { it.enabled && it.startStation != null }) {
                for (write in NewGameStart.operands(patch, RomParser(writePlan.romData), newRoomIds)) {
                    if (!isCompiledAsmPatchWrite("patch:${patch.id}", write)) {
                        writePlan.add(owner = "patch:${patch.id}", label = "New game station", offset = write.offset.toInt(),
                            bytes = write.bytes, kind = RomWriteKind.FIXED_PATCH)
                    }
                }
            }
            freeSpaceAllocator.requireTypedReservations()
            writePlan.requirePreassembledWritesConsumed()
        } catch (e: Exception) {
            allocationFailure = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<RomSegmentAllocationException>().firstOrNull()?.failure
            val failure = allocationFailure
            if (!packUploads && failure != null && !failure.exceedsBank &&
                failure.request.kind in setOf(RomSegmentKind.GRAPHICS, RomSegmentKind.MUSIC) &&
                "music:project" in failure.blockingOwners
            ) {
                onLog("[ROM-SPACE] ${failure.request.label} needs ${failure.request.size} contiguous bytes. " +
                    "Largest available block ${failure.largestCompatibleBytes} B. Retrying with smaller gaps for music uploads.")
                retrying = true
                retry()
                return null
            }
            val context = if (failure != null && "music:project" in failure.blockingOwners) {
                val music = failure.banks.flatMap { it.reservations }.filter { it.request?.owner == "music:project" }
                val details = musicSpace.ifEmpty {
                    "Largest sound reservations so far" + music.sortedByDescending { it.size }.take(3)
                        .joinToString("") { "\n  ${it.label} · ${it.size} B" }
                }
                "\nMusic occupies ${music.sumOf { it.size }} B in the allowed banks. $details\n" +
                    "Open ROM Space Planner → Music to see individual reservations."
            } else ""
            val hint = if (failure != null && failure.request.kind in setOf(RomSegmentKind.GRAPHICS, RomSegmentKind.MUSIC) &&
                !failure.exceedsBank && exportBase.size - headerSize == RomConstants.ROM_SIZE
            ) {
                val asset = if (failure.request.kind == RomSegmentKind.MUSIC) "music uploads" else "graphics"
                "\nTo give these $asset more space, open ASM, expand the project section and " +
                    "choose ROM capacity → 4 MiB expanded. Then retry the export."
            } else ""
            val message = "Export failed safely: ${e.message ?: e::class.simpleName}$context$hint"
            onLog("ERROR: $message")
            onStatus(message)
            return null
        }

        val writeReport = writePlan.report()
        if (logWritePlanDetails) {
            for (line in writeReport.logLines()) onLog(line)
        } else {
            onLog(
                "[ROM-PLAN] Validated ${writeReport.totalWrites} writes / ${writeReport.totalBytes} bytes " +
                    "across ${writeReport.owners.size} owners and ${writeReport.resources.size} resource claims",
            )
        }
        val finalRom = writePlan.finalRom()
        if (project.archivedMusicTracks.isNotEmpty()) {
            // Check the actual state headers, including newly placed rooms and ASM edits.
            val built = RomParser(finalRom)
            val ids = validationRoomIds + newRoomIds.values + project.rooms.values.map { it.roomId }
                .filter { project.newRoomForPreviewId(it) == null }
            for (roomId in ids.distinct()) {
                val inspection = built.inspectRoomStates(roomId)
                val problem = if (!inspection.isComplete) "Cannot verify room music in ${project.roomKey(roomId)}." else
                    inspection.states.withIndex().firstNotNullOfOrNull { (index, state) ->
                        val fields = state.stateDataPcOffset?.let(built::readStateData)
                            ?: return@firstNotNullOfOrNull "Cannot read room ${project.roomKey(roomId)} state ${index + 1}."
                        val set = fields.getValue("musicData")
                        val play = fields.getValue("musicTrack")
                        if (MusicCatalog.removed(project, set, play))
                            "Room ${project.roomKey(roomId)} state ${index + 1} uses removed music ${com.supermetroid.editor.data.MusicTrackEdit.key(set, play)}. Choose another track."
                        else null
                    }
                if (problem != null) {
                    onLog("ERROR: $problem")
                    onStatus(problem)
                    return null
                }
            }
        }
        val romSpaceAfter = freeSpaceAllocator.snapshot(allocatorBanks)
        compiledAsmBase?.expectedFinalParitySha256?.let { expected ->
            val actual = asmGeneratedParitySha256(finalRom)
            if (actual != expected) {
                val expectedBytes = compiledAsmBase.expectedFinalRomBytes
                val differingBytes = if (expectedBytes != null && expectedBytes.size == finalRom.size) {
                    expectedBytes.indices
                        .asSequence()
                        .filter {
                            !isSnesInternalChecksumOffset(finalRom, it) && expectedBytes[it] != finalRom[it]
                        }
                        .take(8)
                        .map { offset ->
                            val expectedByte = expectedBytes[offset].toInt() and 0xFF
                            val actualByte = finalRom[offset].toInt() and 0xFF
                            "0x${offset.toString(16).uppercase().padStart(6, '0')} " +
                                "${expectedByte.toString(16).uppercase().padStart(2, '0')}→" +
                                actualByte.toString(16).uppercase().padStart(2, '0')
                        }
                        .toList()
                } else {
                    emptyList()
                }
                val detail = if (differingBytes.isEmpty()) "" else "; first differences: ${differingBytes.joinToString()}"
                val message =
                    "Export failed safely: generated ASM inputs changed the planned ROM result " +
                        "(expected ${expected.take(12)}, got ${actual.take(12)}$detail)"
                onLog("ERROR: $message")
                onStatus(message)
                return null
            }
        }

        if (
            roomsPatched.isEmpty() && patchesApplied == 0 && musicPatched == 0 && gfxPatched == 0 &&
            samusPatched == 0 && minimapPatched == 0 && textPatched == 0 && asmPatched == 0 &&
            compiledAsmBase?.sourceOwnedRanges.orEmpty().isEmpty() &&
            compiledAsmBase?.generatedAssetClaims.orEmpty().isEmpty() &&
            compiledAsmBase?.generatedRoomClaims.orEmpty().isEmpty() &&
            compiledAsmBase?.generatedPatchClaims.orEmpty().isEmpty()
        ) {
            return RomBuildResult(
                loadedRom = originalRom,
                baselineRom = baselineRom,
                resultRom = finalRom,
                headerSize = headerSize,
                writeReport = writeReport,
                roomsPatched = 0,
                patchesApplied = patchesApplied,
                musicPatched = musicPatched,
                graphicsPatched = gfxPatched,
                samusPatched = samusPatched,
                minimapPatched = minimapPatched,
                textPatched = textPatched,
                asmPatched = asmPatched,
                sourcePatched = (compiledAsmBase?.sourceOwnedRanges?.sumOf { it.length } ?: 0) +
                    compiledSourceSegmentBytes,
                sourceAssetPatched = compiledAsmBase?.generatedAssetClaims?.sumOf { it.length } ?: 0,
                sourceRoomPatched = compiledAsmBase?.generatedRoomClaims?.sumOf { it.length } ?: 0,
                sourcePatchPatched = compiledAsmBase?.generatedPatchClaims?.sumOf { it.length } ?: 0,
                romSpaceBefore = romSpaceBefore,
                romSpaceAfter = romSpaceAfter,
                newRoomIds = newRoomIds,
                sourceStateOrder = compiledAsmBase?.generatedStateOrder.orEmpty(),
            )
        }

        val verificationErrors = try {
            verifyExportedRom(romData, roomsPatched)
        } catch (e: Exception) {
            val message = "Export failed safely during verification: ${e.message ?: e::class.simpleName}"
            onLog("ERROR: $message")
            onStatus(message)
            return null
        }
        if (verificationErrors > 0) {
            val message = "Export failed safely: post-export verification found $verificationErrors error(s)"
            onLog("ERROR: $message")
            onStatus(message)
            return null
        }

        val postflightParser = RomParser(romData)
        val postflightIssues = inventory.verify(postflightParser, newRoomIds.values) + RomValidator.validate(
            parser = postflightParser,
            roomIds = (validationRoomIds + newRoomIds.values).distinct(),
        )
        for (issue in postflightIssues.filter { it.severity == RomValidator.Severity.WARNING && it !in baselineIssues }) {
            val roomName = project.newRooms.firstOrNull { newRoomIds[it.id] == issue.roomId }?.name ?: issue.roomName
            onLog("[POSTFLIGHT] WARNING: ${issue.category}: $roomName: ${issue.message}")
        }
        val postflightErrors = postflightIssues.filter { issue ->
            issue.severity == RomValidator.Severity.ERROR && issue !in baselineIssues
        }
        for (issue in postflightErrors) {
            onLog("[POSTFLIGHT] ERROR: ${issue.category}: ${issue.roomContext()}${issue.message}")
        }
        if (postflightErrors.isNotEmpty()) {
            val first = postflightErrors.first()
            val message =
                "Export failed safely: ${postflightErrors.size} new structural error(s); ${first.message}"
            onLog("ERROR: $message")
            onStatus(message)
            return null
        }

        return RomBuildResult(
            loadedRom = originalRom,
            baselineRom = baselineRom,
            resultRom = finalRom,
            headerSize = headerSize,
            writeReport = writeReport,
            roomsPatched = roomsPatched.size,
            patchesApplied = patchesApplied,
            musicPatched = musicPatched,
            graphicsPatched = gfxPatched,
            samusPatched = samusPatched,
            minimapPatched = minimapPatched,
            textPatched = textPatched,
            asmPatched = asmPatched,
            sourcePatched = (compiledAsmBase?.sourceOwnedRanges?.sumOf { it.length } ?: 0) +
                compiledSourceSegmentBytes,
            sourceAssetPatched = compiledAsmBase?.generatedAssetClaims?.sumOf { it.length } ?: 0,
            sourceRoomPatched = compiledAsmBase?.generatedRoomClaims?.sumOf { it.length } ?: 0,
            sourcePatchPatched = compiledAsmBase?.generatedPatchClaims?.sumOf { it.length } ?: 0,
            romSpaceBefore = romSpaceBefore,
            romSpaceAfter = romSpaceAfter,
            newRoomIds = newRoomIds,
            sourceStateOrder = compiledAsmBase?.generatedStateOrder.orEmpty(),
        )
        } finally {
            if (!retrying) onRomSpaceSnapshot(
                RomSpaceBuildSnapshot(
                    headerSize = headerSize,
                    romBodySize = exportBase.size - headerSize,
                    before = romSpaceBefore,
                    current = freeSpaceAllocator.snapshot(allocatorBanks),
                    allocationFailure = allocationFailure,
                    writeReport = writePlan.report(),
                ),
            )
        }
    }

    private fun RomValidator.Issue.roomContext(): String =
        roomId?.let { "$roomName [\$${it.toString(16).uppercase()}]: " }.orEmpty()

    /** IPS is derived from the same verified bytes as the ROM. Never read
     * back an intermediate output that another export could have replaced. */
    fun export(preparedBuild: RomBuildResult? = build(), includeIps: Boolean = false): String? {
        val build = preparedBuild ?: return null
        val path = projectFilePath.ifBlank { File(project.romPath).resolveSibling("${File(project.romPath).nameWithoutExtension}.smedit").path }
        val paths = ProjectPaths.forProject(path)
        val out = paths.romOutput(project)
        val ips = if (includeIps) File(out.parentFile, "${out.nameWithoutExtension}.ips") else null
        try {
            val outputs = StagedOutputs(
                inputs = listOf(paths.projectFile, paths.resolveBaseRom(project.romPath)),
                destinations = listOfNotNull(out, ips),
            )
            val patch = ips?.let { buildIpsPatch(build.loadedRom, build.resultRom) }
            outputs.publish { target, temp ->
                FileOutputStream(temp).use { stream ->
                    stream.write(if (target == out) build.resultRom else checkNotNull(patch))
                    stream.fd.sync()
                }
            }
            if (ips != null) {
                val message = "Exported IPS: ${ips.absolutePath} (${checkNotNull(patch).size} bytes)"
                onLog(message)
                onStatus(message)
                return ips.absolutePath
            }
        } catch (e: Exception) {
            val message = "Export failed safely while writing output: ${e.message ?: e::class.simpleName}"
            onLog("ERROR: $message")
            onStatus(message)
            return null
        }
        if (!build.hasSemanticEdits) {
            onLog("Exported (vanilla copy, no edits): ${out.absolutePath}")
            return out.absolutePath
        }
        val sourceSummary = if (build.sourcePatched > 0) ", ${build.sourcePatched} ASM bytes" else ""
        val sourceAssetSummary = if (build.sourceAssetPatched > 0) {
            ", ${build.sourceAssetPatched} generated ASM asset bytes"
        } else {
            ""
        }
        val sourcePatchSummary = if (build.sourcePatchPatched > 0) {
            ", ${build.sourcePatchPatched} ASM patch bytes"
        } else {
            ""
        }
        val sourceRoomSummary = if (build.sourceRoomPatched > 0) {
            ", ${build.sourceRoomPatched} generated ASM room bytes"
        } else {
            ""
        }
        val msg = "Exported ROM: ${out.absolutePath} (${build.roomsPatched} rooms, ${build.patchesApplied} patches, ${build.musicPatched} music, ${build.graphicsPatched} gfx, ${build.samusPatched} Samus$sourceSummary$sourceAssetSummary$sourceRoomSummary$sourcePatchSummary)"
        onLog(msg)
        onStatus(msg)
        return out.absolutePath
    }

    private fun hydratePatchSafetyMetadata() {
        val catalog = (
            withVanillaHexPatchPreconditions(HARDCODED_PATCHES) +
                runCatching { PatchRepository.loadBundledPatches() }.getOrDefault(emptyList())
            ).associateBy { it.id }
        for (target in project.patches) {
            val source = catalog[target.id] ?: continue
            LongBeamPatch.upgradeLegacyBundle(target, source)
            AutoChargePatch.refreshBundleResources(target, source)
            ChargeUpgradesPatch.refreshBundleMetadata(target, source)
            SteadyShotPatch.refreshBundleMetadata(target, source)
            SuitPatches.upgradeLegacyWrites(target, source)
            SaveLoadHeatProtectionPatch.upgradeLegacyWrites(target, source)
            if (target.compatibleRomHashes.isEmpty()) {
                target.compatibleRomHashes.addAll(source.compatibleRomHashes)
            }
            if (target.resources.isEmpty()) {
                target.resources.addAll(source.resources.map { it.copy() })
            }
            if (target.customItems.isEmpty()) {
                target.customItems.addAll(source.customItems.map { it.copy() })
            }
            if (target.exclusiveGroup == null) {
                target.exclusiveGroup = source.exclusiveGroup
            }
            if (target.incompatiblePatchIds.isEmpty()) {
                target.incompatiblePatchIds.addAll(source.incompatiblePatchIds)
            }
            val sourceWrites = source.writes.associateBy { it.offset to it.bytes }
            for (index in target.writes.indices) {
                val current = target.writes[index]
                if (current.expectedBytes != null) continue
                val expected = sourceWrites[current.offset to current.bytes]?.expectedBytes ?: continue
                target.writes[index] = current.copy(expectedBytes = expected.toList())
            }
        }
    }

    /**
     * Applies all enabled patches to romData (configType-specific handlers + raw hex writes),
     * then applies any deferred generated patches (e.g. room name pause map).
     * Returns total patches applied, or null if a deferred patch fails.
     */
    private fun applyPatches(
        writePlan: RomWritePlan,
        inputRomHash: String,
        freeSpaceAllocator: RomFreeSpaceAllocator,
        communitySamusActive: Boolean,
    ): Int? {
        val romData = writePlan.romData
        var patchesApplied = 0
        val variantConflicts = project.patches.enabledPatchVariantConflicts()
        if (variantConflicts.isNotEmpty()) {
            val (group, patches) = variantConflicts.entries.first()
            throw RomWritePlanException(
                "Patch variants '${patches.joinToString { it.name }}' are mutually exclusive " +
                    "(group '$group'). Enable only one variant."
            )
        }
        project.patches.enabledPatchIncompatibilities().firstOrNull()?.let { (first, second) ->
            throw RomWritePlanException(
                "Patches '${first.name}' and '${second.name}' are incompatible. Disable one before building."
            )
        }
        val patches = project.patches + listOfNotNull(BeamInventoryPatch.build(project.patches))
        val enabledCount = patches.count { it.enabled }
        val disabledCount = patches.size - enabledCount
        val deferredGeneratedPatches = mutableListOf<SmPatch>()
        fun validateConfigKeys(data: Map<String, Int>?, allowed: Set<String>, patch: SmPatch) {
            if (data == null) return
            val unknown = data.keys - allowed
            if (unknown.isNotEmpty()) {
                throw RomWritePlanException(
                    "Configured patch '${patch.name}' contains unsupported field(s): " +
                        unknown.sorted().joinToString() +
                        ". Reopen the patch editor and save its supported settings."
                )
            }
        }
        fun requireConfigRange(patch: SmPatch, field: String, value: Int, range: IntRange): Int {
            if (value !in range) {
                throw RomWritePlanException(
                    "Configured patch '${patch.name}' field '$field' is $value; expected " +
                        "${range.first}..${range.last}."
                )
            }
            return value
        }
        onLog("[EXPORT] Patches: $enabledCount enabled, $disabledCount disabled (${patches.size} total)")
        for (patch in patches) {
            if (!patch.enabled) continue
            onLog("[EXPORT] Applying patch: '${patch.name}' [${patch.id}] configType=${patch.configType ?: "hex"}")
            claimPatchResources(writePlan, patch)
            if (compiledAsmBase != null && patch.id == com.supermetroid.editor.asm.AsmFastDoorsModule.PATCH_ID) {
                require(patch.id in compiledAsmBase.curatedPatchIds) { "Fast Doors has no checked ASM module; no fixed-offset fallback was applied." }
                onLog("[EXPORT]   Authored Fast Doors ASM module supplied its checked symbolic hooks and helpers")
                patchesApplied++
                continue
            }
            val compiledPatchRanges = compiledAsmBase?.generatedPatchClaims.orEmpty()
                .count { it.owner == "patch:${patch.id}" }
            if (patch.configType != null && compiledPatchRanges > 0) {
                onLog("[EXPORT]   ASM backend supplied $compiledPatchRanges compiled range(s)")
                patchesApplied++
                continue
            }
            val chargeUpgrade = ChargeUpgradesPatch.forPatch(patch.id)
            if (patch.configType == null || chargeUpgrade != null || patch.id in setOf(
                    BeamAmmoPatch.PATCH_ID, LongBeamPatch.PATCH_ID, AutoChargePatch.PATCH_ID,
                    SteadyShotPatch.PATCH_ID, GtCodePatch.PATCH_ID,
                )) {
                if (patch.id == "bundled_infinite_blue_suit") {
                    onLog("[EXPORT]   (deferred to combined per-frame hook; legacy standalone hook suppressed)")
                    patchesApplied++
                    continue
                }
                if (patch.compatibleRomHashes.isNotEmpty() &&
                    patch.compatibleRomHashes.none { it.equals(inputRomHash, ignoreCase = true) }
                ) {
                    error(
                        "'${patch.name}' is not compatible with input ROM SHA-256 $inputRomHash; " +
                            "supported hashes: ${patch.compatibleRomHashes.joinToString()}"
                    )
                }
                val writesToApply = if (patch.startStation != null) {
                    NewGameStart.fixedWrites(patch)
                } else if (patch.id == GtCodePatch.PATCH_ID) {
                    GtCodePatch.writes(patch)
                } else if (communitySamusActive && patch.id.startsWith("bundled_spider_ball")) {
                    PatchPickups.writes(patch)
                        .filterNot { it.offset in SPIDER_BALL_COMMUNITY_OMITTED_WRITE_OFFSETS }
                        .plus(communitySpiderPoseCompatibilityWrites())
                        .also { compatibleWrites ->
                            val omitted = patch.writes.size + 2 - compatibleWrites.size
                            onLog(
                                "[EXPORT]   Community Samus compatibility: retained catalog morph-ball art; " +
                                    "replaced $omitted vanilla-specific Spider Ball records with an adaptive pose hook"
                            )
                        }
                } else {
                    PatchPickups.writes(patch)
                }
                val totalBytes = writesToApply.sumOf { it.bytes.size }
                var compiledWrites = 0
                for ((index, write) in writesToApply.withIndex()) {
                    if (isCompiledAsmPatchWrite("patch:${patch.id}", write)) {
                        compiledWrites++
                        continue
                    }
                    writePlan.add(
                        owner = "patch:${patch.id}",
                        label = "${patch.name} record ${index + 1}",
                        offset = write.offset.toInt(),
                        bytes = write.bytes,
                        kind = RomWriteKind.FIXED_PATCH,
                        expectedBefore = write.expectedBytes,
                        preconditionRecommended = patch.compatibleRomHashes.isEmpty(),
                        overlapPolicy = if (patch.declaresSharedRomWrite(write)) {
                            RomOverlapPolicy.ALLOW_IDENTICAL
                        } else {
                            RomOverlapPolicy.DENY
                        },
                    )
                }
                onLog("[EXPORT]   Hex writes: ${writesToApply.size} records, $totalBytes bytes")
                if (compiledWrites > 0) {
                    onLog("[EXPORT]   ASM backend supplied $compiledWrites/${writesToApply.size} records")
                }
                if (patch.id.startsWith("bundled_spider_ball")) {
                    val flatHash = bytesSha256(writesToApply.flatMap { it.bytes })
                    val header = writePlan.headerSize
                    val movementCode = patch.writes.firstOrNull {
                        it.offset in 0x87700L..0x87FFFL && it.bytes.size > 1_000
                    }
                    val movementCodeProof = movementCode?.let {
                        "code@0x${it.offset.toString(16).uppercase()}=" +
                            romData.hexAt(header + it.offset.toInt(), 12)
                    } ?: "code=missing"
                    onLog(
                        "[EXPORT]   Spider Ball proof: records=${writesToApply.size}, bytes=$totalBytes, sha256=$flatHash, " +
                            "movePtr@0x82353=${romData.hexAt(header + 0x82353, 2)}, " +
                            "posePtr@0x8801C=${romData.hexAt(header + 0x8801C, 2)}, " +
                            "$movementCodeProof, " +
                            "guard@0x880BE=${romData.hexAt(header + 0x880BE, 12)}, " +
                            "plm@0x27200=${romData.hexAt(header + 0x27200, 12)}"
                    )
                }
                patchesApplied++
                continue
            }

            val beforePatch = romData.copyOf()
            fun patchByte(fileOffset: Int, value: Int, label: String = patch.name) {
                require(value in 0..0xFF) { "$label byte value $value is outside 0-255" }
                writePlan.add(
                    owner = "patch:${patch.id}",
                    label = label,
                    offset = fileOffset - writePlan.headerSize,
                    bytes = listOf(value),
                    kind = RomWriteKind.CONFIG,
                    expectedBefore = listOf(romData[fileOffset].toInt() and 0xFF),
                    overlapPolicy = RomOverlapPolicy.ALLOW_SAME_OWNER,
                )
            }
            fun patchWord(fileOffset: Int, value: Int, label: String = patch.name) {
                require(value in 0..0xFFFF) { "$label word value $value is outside 0-65535" }
                writePlan.add(
                    owner = "patch:${patch.id}",
                    label = label,
                    offset = fileOffset - writePlan.headerSize,
                    bytes = listOf(value and 0xFF, value ushr 8 and 0xFF),
                    kind = RomWriteKind.CONFIG,
                    expectedBefore = (fileOffset until fileOffset + 2).map { romData[it].toInt() and 0xFF },
                    overlapPolicy = RomOverlapPolicy.ALLOW_SAME_OWNER,
                )
            }
            if (compiledAsmBase != null && patch.configType in com.supermetroid.editor.asm.DATA_PATCH_TYPES) {
                val writes = requireNotNull(compiledAsmBase.nativePatchWrites[patch.id]) { "${patch.name}: no checked ASM patch data; no fixed-offset fallback was applied." }
                for (write in writes) {
                    writePlan.add(owner = "patch:${patch.id}", label = patch.name, offset = write.pc,
                        bytes = List(write.size) { index -> write.value ushr (index * 8) and 255 }, kind = RomWriteKind.CONFIG,
                        expectedBefore = List(write.size) { index -> beforePatch[writePlan.headerSize + write.pc + index].toInt() and 255 })
                }
                patchesApplied++
                continue // Planned writes own complete words, including unchanged bytes; never reduce them to a diff.
            } else if (patch.configType == "ceres_escape_seconds") {
                validateConfigKeys(patch.configData, setOf("seconds"), patch)
                require(patch.configValue == null || patch.configData?.get("seconds") == null || patch.configValue == patch.configData?.get("seconds")) { "Conflicting Ceres timer overrides." }
                val totalSecs = requireConfigRange(patch, "seconds", patch.configValue ?: patch.configData?.get("seconds") ?: continue, 15..600)
                val mins = totalSecs / 60
                val secs = totalSecs % 60
                val secsBcd = ((secs / 10) shl 4) or (secs % 10)
                val minsBcd = ((mins / 10) shl 4) or (mins % 10)
                val off = romParser.snesToPc(CERES_TIMER_OPERAND_SNES)
                patchWord(off, (minsBcd shl 8) or secsBcd, "Ceres escape timer")
                onLog("[EXPORT]   Ceres timer: ${mins}m${secs}s")
            } else if (patch.configType == ZEBES_ESCAPE_CONFIG_TYPE) {
                validateConfigKeys(patch.configData, setOf("seconds"), patch)
                require(patch.configValue == null || patch.configData?.get("seconds") == null || patch.configValue == patch.configData?.get("seconds")) { "Conflicting Zebes timer overrides." }
                val totalSecs = requireConfigRange(
                    patch,
                    "seconds",
                    patch.configValue ?: patch.configData?.get("seconds") ?: continue,
                    ZEBES_ESCAPE_MIN_SECONDS..ZEBES_ESCAPE_MAX_SECONDS,
                )
                val mins = totalSecs / 60
                val secs = totalSecs % 60
                val secsBcd = ((secs / 10) shl 4) or (secs % 10)
                val minsBcd = ((mins / 10) shl 4) or (mins % 10)
                patchWord(romParser.snesToPc(ZEBES_TIMER_OPERAND_SNES), (minsBcd shl 8) or secsBcd, "Zebes escape timer")
                onLog("[EXPORT]   Zebes escape timer: ${mins}m${secs}s")
            } else if (patch.configType == SHORT_CHARGE_CONFIG_TYPE) {
                val model = com.supermetroid.editor.rom.ShortChargePatch
                val stages = model.requestedStages(patch.configValue, patch.configData) ?: continue
                val words = model.encode(stages, model.read(beforePatch))
                val pc = model.pc(model.TABLE_SNES)
                val bytes = words.flatMap { listOf(it and 255, it ushr 8) }
                writePlan.add(owner = "patch:${patch.id}", label = patch.name, offset = pc, bytes = bytes,
                    kind = RomWriteKind.CONFIG, expectedBefore = List(bytes.size) { beforePatch[writePlan.headerSize + pc + it].toInt() and 255 })
                onLog("[EXPORT]   Short charge: $stages stage(s), native timing preserved")
                patchesApplied++
                continue
            } else if (patch.configType == "beam_damage") {
                val data = patch.configData ?: continue
                validateConfigKeys(
                    data,
                    PROJECTILE_DAMAGE_KEYS,
                    patch,
                )
                val values = beamDamageConfigValues(data)
                for ((key, damage) in values) {
                    val beam = ALL_BEAMS.firstOrNull { it.key == key.removeSuffix("_charged") }
                    val projectile = OTHER_PROJECTILE_DAMAGE.firstOrNull { it.key == key }
                    val native = projectile?.snesAddress ?: if (key.endsWith("_charged")) requireNotNull(beam).chargedSnesAddress else requireNotNull(beam).snesAddress
                    val pc = if (compiledAsmBase == null) romParser.snesToPc(native)
                        else writePlan.headerSize + requireNotNull(compiledAsmBase.beamDamageLocations[key]) { "$key has no validated ASM damage destination; no fixed-address patch was applied." }
                    patchWord(pc, damage, "${patch.name} · $key")
                }
                onLog("[EXPORT]   Projectile damage: ${values.size} damage words modified")
            } else if (patch.configType == "boss_stats") {
                val data = patch.configData ?: continue
                validateConfigKeys(data, ALL_BOSS_FIELDS.mapTo(mutableSetOf()) { it.key }, patch)
                require(data.values.all { it in 0..65535 }) { "Boss stats must fit a 16-bit word (0–65535)." }
                var fieldCount = 0
                for (field in ALL_BOSS_FIELDS) {
                    val value = data[field.key] ?: continue
                    for (speciesId in field.writeSpeciesIds) {
                        val snesAddress = RomConstants.BANK_ENEMY_AI or speciesId
                        val pc = romParser.snesToPc(snesAddress) + field.offset
                        patchWord(pc, value, "${patch.name} · ${field.key}")
                        fieldCount++
                    }
                }
                onLog("[EXPORT]   Boss stats: $fieldCount fields modified")
            } else if (patch.configType == "phantoon") {
                val data = patch.configData ?: continue
                validateConfigKeys(data, ALL_PHANTOON_FIELDS.mapTo(mutableSetOf()) { it.key }, patch)
                var fieldCount = 0
                for (field in ALL_PHANTOON_FIELDS) {
                    val value = requireBossTuningValue(field, data[field.key] ?: continue)
                    patchWord(romParser.snesToPc(field.snesAddress), value, "${patch.name} · ${field.key}")
                    fieldCount++
                }
                onLog("[EXPORT]   Phantoon behavior: $fieldCount fields modified")
            } else if (patch.configType == KRAID_CONFIG_TYPE) {
                val data = patch.configData ?: continue
                validateConfigKeys(data, ALL_KRAID_FIELDS.mapTo(mutableSetOf()) { it.key }, patch)
                var fieldCount = 0
                for (field in ALL_KRAID_FIELDS) {
                    val value = requireBossTuningValue(field, data[field.key] ?: continue)
                    for (snesAddress in field.writeSnesAddresses) {
                        val pc = romParser.snesToPc(snesAddress)
                        patchWord(pc, value, "${patch.name} · ${field.key}")
                        fieldCount++
                    }
                }
                onLog("[EXPORT]   Kraid behavior: $fieldCount fields modified")
            } else if (patch.configType in BOSS_BEHAVIOR_FIELDS_BY_CONFIG_TYPE) {
                val data = patch.configData ?: continue
                val configType = patch.configType ?: continue
                val definition = BOSS_BEHAVIOR_BY_CONFIG_TYPE[configType]
                val fields = BOSS_BEHAVIOR_FIELDS_BY_CONFIG_TYPE.getValue(configType)
                validateConfigKeys(data, fields.mapTo(mutableSetOf()) { it.key }, patch)
                var fieldCount = 0
                for (field in fields) {
                    val value = requireBossTuningValue(field, data[field.key] ?: continue)
                    for (snesAddress in field.writeSnesAddresses) {
                        val pc = romParser.snesToPc(snesAddress)
                        patchWord(pc, value, "${patch.name} · ${field.key}")
                        fieldCount++
                    }
                }
                onLog("[EXPORT]   ${definition?.title ?: "Boss"} behavior: $fieldCount fields modified")
            } else if (patch.configType == "enemy_stats") {
                val data = patch.configData ?: continue
                val aiFields = listOf(
                    "_initAi" to 0x12, "_mainAi" to 0x16, "_touchAi" to 0x30,
                    "_shotAi" to 0x32, "_hurtAi" to 0x1C, "_frozenAi" to 0x1E,
                    "_grappleAi" to 0x1A, "_deathAnim" to 0x22,
                    "_extraGfx" to 0x18, "_pbVuln" to 0x28,
                )
                validateConfigKeys(
                    data,
                    buildSet {
                        for (enemy in ENEMY_DEFS) {
                            add("${enemy.key}_hp")
                            add("${enemy.key}_dmg")
                            for ((suffix, _) in aiFields) add("${enemy.key}$suffix")
                        }
                    },
                    patch,
                )
                var modCount = 0
                for (e in ENEMY_DEFS) {
                    val snesAddr = RomConstants.BANK_ENEMY_AI or e.speciesId
                    val basePc = romParser.snesToPc(snesAddr)
                    data["${e.key}_hp"]?.let { patchWord(basePc + 4, it, "${patch.name} · ${e.key} HP"); modCount++ }
                    data["${e.key}_dmg"]?.let { patchWord(basePc + 6, it, "${patch.name} · ${e.key} damage"); modCount++ }
                }
                for (e in ENEMY_DEFS) {
                    val snesAddr = RomConstants.BANK_ENEMY_AI or e.speciesId
                    for ((suffix, offset) in aiFields) {
                        val value = data["${e.key}$suffix"] ?: continue
                        val pc = romParser.snesToPc(snesAddr) + offset
                        patchWord(pc, value, "${patch.name} · ${e.key}$suffix")
                        modCount++
                    }
                }
                onLog("[EXPORT]   Enemy stats: $modCount values modified (HP/DMG + AI/GFX)")
            } else if (patch.configType == "enemy_drops") {
                val data = patch.configData ?: continue
                validateConfigKeys(
                    data,
                    ENEMY_DROP_KEYS.values.flatMapTo(mutableSetOf()) { key ->
                        (0..5).map { index -> "${key}_drop$index" }
                    },
                    patch,
                )
                var modCount = 0
                for ((speciesId, key) in ENEMY_DROP_KEYS) {
                    val requested = (0..5).mapNotNull { index ->
                        data["${key}_drop$index"]?.let { index to it }
                    }
                    if (requested.isEmpty()) continue
                    val snesAddr = RomConstants.BANK_ENEMY_AI or speciesId
                    val headerPc = romParser.snesToPc(snesAddr)
                    if (headerPc < 0 || headerPc + 0x3C > romData.size) {
                        throw RomWritePlanException("Enemy drop edit for $key has an invalid species header")
                    }
                    val ptr = (romData[headerPc + 0x3A].toInt() and 0xFF) or
                            ((romData[headerPc + 0x3B].toInt() and 0xFF) shl 8)
                    if (ptr == 0 || ptr == 0xFFFF) {
                        throw RomWritePlanException("Enemy drop edit for $key has no writable drop-table pointer")
                    }
                    val dropPc = romParser.snesToPc(0xB40000 or ptr)
                    if (dropPc < 0 || dropPc + 6 > romData.size) {
                        throw RomWritePlanException("Enemy drop edit for $key resolves outside ROM bounds")
                    }
                    for ((index, value) in requested) {
                        patchByte(dropPc + index, value, "${patch.name} · $key drop $index")
                        modCount++
                    }
                }
                onLog("[EXPORT]   Enemy drop rates: $modCount values modified")
            } else if (patch.configType == "enemy_vuln") {
                val data = patch.configData ?: continue
                require(data.keys.none { it.startsWith("metroid_vuln") }) {
                    "${patch.name}: Baby Metroid vulnerabilities must use the dedicated Baby Metroid editor; " +
                        "its vanilla table is shared with corpse enemies."
                }
                validateConfigKeys(
                    data,
                    ENEMY_DEFS.filterNot { it.speciesId == BabyMetroidPatch.SPECIES_ID }
                        .flatMapTo(mutableSetOf()) { enemy ->
                            (0..21).map { index -> "${enemy.key}_vuln$index" }
                        },
                    patch,
                )
                var modCount = 0
                for (e in ENEMY_DEFS.filterNot { it.speciesId == BabyMetroidPatch.SPECIES_ID }) {
                    val requested = (0..21).mapNotNull { index ->
                        data["${e.key}_vuln$index"]?.let { index to it }
                    }
                    if (requested.isEmpty()) continue
                    val snesAddr = RomConstants.BANK_ENEMY_AI or e.speciesId
                    val headerPc = romParser.snesToPc(snesAddr)
                    if (headerPc < 0 || headerPc + 0x3E > romData.size) {
                        throw RomWritePlanException("Enemy vulnerability edit for ${e.key} has an invalid species header")
                    }
                    val ptr = (romData[headerPc + 0x3C].toInt() and 0xFF) or
                            ((romData[headerPc + 0x3D].toInt() and 0xFF) shl 8)
                    if (ptr == 0 || ptr == 0xFFFF) {
                        throw RomWritePlanException(
                            "Enemy vulnerability edit for ${e.key} has no writable resistance-table pointer"
                        )
                    }
                    val resPc = romParser.snesToPc(0xB40000 or ptr)
                    if (resPc < 0 || resPc + 22 > romData.size) {
                        throw RomWritePlanException("Enemy vulnerability edit for ${e.key} resolves outside ROM bounds")
                    }
                    for ((index, value) in requested) {
                        patchByte(resPc + index, value, "${patch.name} · ${e.key} vulnerability $index")
                        modCount++
                    }
                }
                onLog("[EXPORT]   Enemy vulnerabilities: $modCount values modified")
            } else if (patch.configType == BabyMetroidPatch.CONFIG_TYPE) {
                val data = patch.configData
                if (data.isNullOrEmpty()) continue
                validateConfigKeys(data, BabyMetroidPatch.CONFIG_KEYS, patch)
                val result = BabyMetroidPatch.install(
                    config = data,
                    parser = RomParser(writePlan.romData),
                    writePlan = writePlan,
                    freeSpaceAllocator = freeSpaceAllocator,
                    owner = "patch:${patch.id}",
                    label = patch.name,
                )
                onLog(
                    "[EXPORT]   Baby Metroid: mortal=${result.mortalInstalled}, " +
                        "no rescue if dead=${result.noRescueIfDeadInstalled}, " +
                        "movement operands=${result.movementWordsWritten}" +
                        (result.shotShimSnes?.let { ", guarded shot AI at \$${it.toString(16).uppercase()}" } ?: "")
                )
            } else if (patch.configType == "samus_physics") {
                val data = patch.configData ?: continue
                validateConfigKeys(data, ALL_PHYSICS_FIELDS.mapTo(mutableSetOf()) { it.key }, patch)
                var modCount = 0
                for (field in ALL_PHYSICS_FIELDS) {
                    val value = data[field.key] ?: continue
                    val header = if (romData.size % 0x8000 == 512) 512 else 0
                    patchByte(header + field.pcOffset, value, "${patch.name} · ${field.key}")
                    modCount++
                }
                onLog("[EXPORT]   Samus physics: $modCount values modified")
            } else if (patch.configType == EnvironmentalDamagePatch.CONFIG_TYPE) {
                val data = patch.configData ?: continue
                validateConfigKeys(
                    data,
                    EnvironmentalDamagePatch.ACCEPTED_CONFIG_KEYS,
                    patch,
                )
                val perAreaRates = requireConfigRange(
                    patch,
                    EnvironmentalDamagePatch.PER_AREA_RATES_KEY,
                    data[EnvironmentalDamagePatch.PER_AREA_RATES_KEY] ?: 0,
                    0..1,
                ) == 1
                val temperatureMenu = requireConfigRange(
                    patch,
                    EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY,
                    data[EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY] ?: 0,
                    0..1,
                ) == 1
                require(!temperatureMenu || perAreaRates) {
                    "${patch.name}: the in-game temperature menu requires Per-Area Rates."
                }
                require(!temperatureMenu || compiledAsmBase == null) {
                    "${patch.name}: the in-game temperature menu is currently supported in managed patched-ROM mode, not ASM workspace mode."
                }
                for ((key, value) in data) {
                    if (key in EnvironmentalDamagePatch.FIELDS.map { it.key } ||
                        key in EnvironmentalDamagePatch.AREA_RATE_FIELDS.map { it.key }) {
                        requireConfigRange(
                            patch,
                            key,
                            value,
                            EnvironmentalDamagePatch.MIN_ENERGY_PER_SECOND..EnvironmentalDamagePatch.MAX_ENERGY_PER_SECOND,
                        )
                    } else if (key in EnvironmentalDamagePatch.TEMPERATURE_RATE_FIELDS.map { it.key }) {
                        requireConfigRange(
                            patch,
                            key,
                            value,
                            0..EnvironmentalDamagePatch.MAX_SCALED_ENERGY_PER_SECOND,
                        )
                    } else if (key == EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY ||
                        key in EnvironmentalDamagePatch.TOURIAN_HEAT_OPTION_KEYS) {
                        requireConfigRange(patch, key, value, 0..1)
                    }
                }
                var modCount = 0
                if (perAreaRates) {
                    fun wordAt(pc: Int): Int {
                        val fileOffset = writePlan.headerSize + pc
                        require(fileOffset >= 0 && fileOffset + 1 < romData.size) {
                            "Environmental damage word at PC 0x${pc.toString(16)} is outside the ROM."
                        }
                        return (romData[fileOffset].toInt() and 0xFF) or
                            ((romData[fileOffset + 1].toInt() and 0xFF) shl 8)
                    }
                    val fallbackFixedRates = EnvironmentalDamagePatch.FIELDS.associate { field ->
                        val locations = if (compiledAsmBase == null) {
                            com.supermetroid.editor.asm.AsmPatchWordLocations(field.lowWordPc, field.highWordPc)
                        } else {
                            requireNotNull(compiledAsmBase.patchDataLocations[com.supermetroid.editor.asm.environmentalSourceKey(field.key)]) {
                                "${field.key}: no checked ASM damage words; no fixed-address fallback was used."
                            }
                        }
                        field.key to EnvironmentalDamagePatch.FixedRate(
                            lowWord = wordAt(locations.lowPc),
                            highWord = wordAt(locations.highPc),
                        )
                    }
                    val fallbackRates = fallbackFixedRates.mapValues { (_, fixed) ->
                        EnvironmentalDamagePatch.decodeEnergyPerSecond(fixed.lowWord, fixed.highWord)
                    }
                    val temperatureInstallation = if (temperatureMenu) {
                        EnvironmentalTemperatureMenuPatch.build(
                            data, fallbackFixedRates, patch.temperatureMenuLabel, patch.temperaturePresets,
                            presetOrder = patch.temperaturePresetOrder,
                            defaultPreset = patch.temperatureDefaultPreset,
                        )
                    } else {
                        null
                    }
                    val temperatureRuntime = temperatureInstallation?.let { installation ->
                        EnvironmentalDamagePatch.temperatureRuntime(
                            tableSnesByHazard = installation.tableSnesByHazard,
                            temperatureIndexRoutineSnes = installation.temperatureIndexRoutineSnes,
                        )
                    }
                    val hooks = EnvironmentalDamagePatch.NATIVE_DAMAGE_HOOKS.map { native ->
                        val pc = if (compiledAsmBase == null) {
                            native.pcOffset
                        } else {
                            requireNotNull(compiledAsmBase.patchDataLocations[
                                com.supermetroid.editor.asm.environmentalHookSourceKey(native.key)
                            ]) { "${native.key}: no checked ASM damage hook; no fixed-address fallback was used." }.lowPc
                        }
                        val fileOffset = writePlan.headerSize + pc
                        require(fileOffset >= 0 && fileOffset + native.expectedBytes.size <= romData.size) {
                            "Environmental damage ${native.key} hook is outside the ROM."
                        }
                        val actual = (fileOffset until fileOffset + native.expectedBytes.size).map {
                            romData[it].toInt() and 0xFF
                        }
                        if (compiledAsmBase == null) {
                            require(EnvironmentalDamagePatch.isNativeDamageHookCompatible(native.key, actual)) {
                                "Environmental damage ${native.key} hook does not match the supported native instruction shape."
                            }
                        }
                        EnvironmentalDamagePatch.DamageHook(native.key, pc, actual)
                    }
                    for (write in EnvironmentalDamagePatch.perAreaCheckedWrites(
                            config = data,
                            fallbackRates = fallbackRates,
                            hooks = hooks,
                            fallbackFixedRates = fallbackFixedRates,
                            temperatureRuntime = temperatureRuntime,
                        )) {
                        writePlan.add(
                            owner = "patch:${patch.id}",
                            label = "${patch.name} · per-area rates",
                            offset = write.pcOffset,
                            bytes = write.bytes,
                            kind = RomWriteKind.CONFIG,
                            expectedBefore = write.expectedBytes,
                            overlapPolicy = RomOverlapPolicy.ALLOW_SAME_OWNER,
                        )
                    }
                    temperatureInstallation?.let { installation ->
                        writePlan.claimResource(
                            RomResourceClaim(
                                owner = "patch:${patch.id}",
                                namespace = "wram",
                                start = EnvironmentalTemperatureMenuPatch.TEMPERATURE_WORD,
                                endInclusive = EnvironmentalTemperatureMenuPatch.MAGIC_WORD + 1,
                                label = "Per-save environmental temperature and version",
                            )
                        )
                        for (write in installation.writes) {
                            writePlan.add(
                                owner = "patch:${patch.id}",
                                label = "${patch.name} · in-game temperature menu",
                                offset = write.pcOffset,
                                bytes = write.bytes,
                                kind = RomWriteKind.CONFIG,
                                expectedBefore = write.expectedBytes,
                                overlapPolicy = RomOverlapPolicy.ALLOW_SAME_OWNER,
                            )
                        }
                    }
                    val heatedRegionIndexes = EnvironmentalDamagePatch.heatedRateRegionIndexes(
                        config = data,
                        fallbackRates = fallbackRates,
                    )
                    if (heatedRegionIndexes.isNotEmpty() || temperatureRuntime != null) {
                        val runtimeParser = RomParser(romData)
                        fun compiledRuntimePc(key: String): Int = requireNotNull(
                            compiledAsmBase?.patchDataLocations?.get(
                                com.supermetroid.editor.asm.environmentalHeatRuntimeSourceKey(key)
                            )
                        ) { "Per-area heat: no checked ASM runtime location for $key." }.lowPc
                        fun compiledRuntimeSnes(key: String): Int =
                            runtimeParser.pcToSnes(writePlan.headerSize + compiledRuntimePc(key))

                        val fxLoaderSnes = if (compiledAsmBase == null) {
                            EnvironmentalDamagePatch.NATIVE_FX_LOADER_SNES
                        } else compiledRuntimeSnes("fx_loader")
                        val paletteFxSpawnerSnes = if (compiledAsmBase == null) {
                            EnvironmentalDamagePatch.NATIVE_PALETTE_FX_SPAWNER_SNES
                        } else compiledRuntimeSnes("palette_fx_spawner")
                        val heatObjectId = if (compiledAsmBase == null) {
                            EnvironmentalDamagePatch.NATIVE_HEAT_OBJECT_ID
                        } else compiledRuntimeSnes("heat_object").also {
                            require(it ushr 16 == paletteFxSpawnerSnes ushr 16) {
                                "Per-area heat object and palette-FX spawner must remain in the same bank."
                            }
                        } and 0xFFFF
                        val roomLoadHooks = if (compiledAsmBase == null) {
                            EnvironmentalDamagePatch.NATIVE_ROOM_LOAD_HOOKS
                        } else {
                            List(2) { index ->
                                val pc = compiledRuntimePc("room_load_$index")
                                val fileOffset = writePlan.headerSize + pc
                                require(fileOffset >= 0 && fileOffset + 4 <= romData.size) {
                                    "Per-area heat room-load hook $index is outside the ROM."
                                }
                                val actual = (fileOffset until fileOffset + 4).map { romData[it].toInt() and 0xFF }
                                val expected = listOf(
                                    0x22,
                                    fxLoaderSnes and 0xFF,
                                    fxLoaderSnes ushr 8 and 0xFF,
                                    fxLoaderSnes ushr 16 and 0xFF,
                                )
                                require(actual == expected) {
                                    "Per-area heat room-load hook $index no longer calls the checked FX loader."
                                }
                                EnvironmentalDamagePatch.RoomLoadHook(pc, actual)
                            }
                        }
                        for (write in EnvironmentalDamagePatch.perAreaHeatCheckedWrites(
                            heatedRegionIndexes = heatedRegionIndexes,
                            noHeatBabyToMotherBrain = EnvironmentalDamagePatch.tourianNoHeatBabyToMotherBrain(data),
                            noHeatDuringEscape = EnvironmentalDamagePatch.tourianNoHeatDuringEscape(data),
                            babyMetroidHeat = EnvironmentalDamagePatch.tourianBabyMetroidHeat(data),
                            hooks = roomLoadHooks,
                            nativeFxLoaderSnes = fxLoaderSnes,
                            paletteFxSpawnerSnes = paletteFxSpawnerSnes,
                            heatObjectId = heatObjectId,
                            temperatureRuntime = temperatureRuntime,
                        )) {
                            writePlan.add(
                                owner = "patch:${patch.id}",
                                label = "${patch.name} · per-area heat scope",
                                offset = write.pcOffset,
                                bytes = write.bytes,
                                kind = RomWriteKind.CONFIG,
                                expectedBefore = write.expectedBytes,
                                overlapPolicy = RomOverlapPolicy.ALLOW_SAME_OWNER,
                            )
                        }
                        if (temperatureRuntime != null) {
                            onLog("[EXPORT]   Environmental damage: preset menu installed; WARM through HELL heat all regions")
                        } else {
                            val heatedLabels = EnvironmentalDamagePatch.RATE_REGIONS
                                .filter { it.index in heatedRegionIndexes }
                                .joinToString { it.label }
                            onLog("[EXPORT]   Environmental damage: room-wide heat enabled in $heatedLabels")
                        }
                    }
                    modCount = EnvironmentalDamagePatch.AREA_RATE_FIELDS.size
                } else {
                    for (field in EnvironmentalDamagePatch.FIELDS) {
                        val energyPerSecond = data[field.key] ?: continue
                        val fixedRate = EnvironmentalDamagePatch.encodeEnergyPerSecond(energyPerSecond)
                        val locations = if (compiledAsmBase == null) com.supermetroid.editor.asm.AsmPatchWordLocations(field.lowWordPc, field.highWordPc)
                            else requireNotNull(compiledAsmBase.patchDataLocations[com.supermetroid.editor.asm.environmentalSourceKey(field.key)]) { "${field.key}: no checked ASM destination; no fixed-address patch was applied." }
                        patchWord(writePlan.headerSize + locations.lowPc, fixedRate.lowWord, "${patch.name} · ${field.key} fraction")
                        patchWord(writePlan.headerSize + locations.highPc, fixedRate.highWord, "${patch.name} · ${field.key} whole")
                        modCount++
                    }
                }
                onLog("[EXPORT]   Environmental damage: $modCount ${if (perAreaRates) "area rates generated" else "rates modified"}")
            } else if (patch.configType == BOMB_CONFIG_TYPE) {
                val data = patch.configData
                if (data.isNullOrEmpty()) continue
                validateConfigKeys(
                    data,
                    setOf(
                        BOMB_MAX_ACTIVE_KEY,
                        BOMB_FUSE_FRAMES_KEY,
                        BOMB_COOLDOWN_FRAMES_KEY,
                        BOMB_EXPLOSION_FRAME_DELAY_KEY,
                    ),
                    patch,
                )
                val defaults = readBombsRomDefaults(romParser)
                val maxActive = requireConfigRange(
                    patch,
                    BOMB_MAX_ACTIVE_KEY,
                    data[BOMB_MAX_ACTIVE_KEY] ?: defaults.hardCap,
                    1..BOMB_MAX_PROJECTILE_SLOTS,
                )
                val fuseFrames = requireConfigRange(
                    patch,
                    BOMB_FUSE_FRAMES_KEY,
                    data[BOMB_FUSE_FRAMES_KEY] ?: defaults.fuseFrames,
                    1..9999,
                )
                val cooldownFrames = requireConfigRange(
                    patch,
                    BOMB_COOLDOWN_FRAMES_KEY,
                    data[BOMB_COOLDOWN_FRAMES_KEY]
                        ?: calculateBombCooldownForConfig(
                            maxActiveBombs = maxActive,
                            fuseFrames = fuseFrames,
                            baseCooldownFrames = defaults.cooldownFrames,
                        ),
                    0..255,
                )
                val explosionDelay = requireConfigRange(
                    patch,
                    BOMB_EXPLOSION_FRAME_DELAY_KEY,
                    data[BOMB_EXPLOSION_FRAME_DELAY_KEY] ?: defaults.explosionFrameDelay,
                    1..255,
                )
                val header = writePlan.headerSize
                if (BOMB_MAX_ACTIVE_KEY in data) patchWord(header + BOMB_ACTIVE_HARD_CAP_OPERAND_PC, maxActive, "Bomb active cap")
                if (BOMB_COOLDOWN_FRAMES_KEY in data || BOMB_MAX_ACTIVE_KEY in data) patchByte(header + BOMB_COOLDOWN_PC, cooldownFrames, "Bomb cooldown")
                if (BOMB_FUSE_FRAMES_KEY in data) patchWord(header + BOMB_FUSE_TIMER_PC, fuseFrames, "Bomb fuse")
                if (BOMB_EXPLOSION_FRAME_DELAY_KEY in data) patchWord(header + BOMB_EXPLOSION_FRAME_DELAY_OPERAND_PC, explosionDelay, "Bomb explosion delay")
                onLog(
                    "[EXPORT]   Bombs: maxActive=$maxActive, fuse=$fuseFrames frames, " +
                        "cooldown=$cooldownFrames frames, explosionDelay=$explosionDelay"
                )
            } else if (patch.configType == FANFARE_CONFIG_TYPE) {
                val data = patch.configData
                validateConfigKeys(data, setOf(FANFARE_FRAMES_KEY), patch)
                val frames = requireConfigRange(
                    patch,
                    FANFARE_FRAMES_KEY,
                    data?.get(FANFARE_FRAMES_KEY) ?: continue,
                    FANFARE_MIN_FRAMES..FANFARE_MAX_FRAMES,
                )
                patchWord(writePlan.headerSize + FANFARE_MESSAGE_BOX_WAIT_PC, frames, "Fanfare message wait")
                for (offset in FANFARE_MUSIC_RESUME_DELAY_PCS) {
                    patchWord(writePlan.headerSize + offset, frames, "Fanfare music resume delay")
                }
                onLog(
                    "[EXPORT]   Fanfares: item box/music resume delay=$frames frames, " +
                        "${FANFARE_MUSIC_RESUME_DELAY_PCS.size + 1} values modified"
                )
            } else if (patch.configType == "controller_config") {
                val data = patch.configData ?: continue
                validateConfigKeys(data, CONTROLLER_SLOTS.mapTo(mutableSetOf()) { it.key }, patch)
                val writes = com.supermetroid.editor.rom.ControllerBindings.writes(romData, data)
                for (write in writes) {
                    patchWord(
                        writePlan.headerSize + write.pc,
                        write.value,
                        "Controller default at PC 0x${write.pc.toString(16).uppercase()}",
                    )
                }
                onLog("[EXPORT]   Controller defaults: ${writes.size} new-save/options-reset operands updated; button decoder unchanged")
            } else if (patch.configType == INTRO_SEQUENCE_CONFIG_TYPE) {
                validateConfigKeys(patch.configData, emptySet(), patch)
                val introSourceParser = NativeSpriteEditorState(
                    customGfx = {
                        if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
                            com.supermetroid.editor.data.TilesetGfxData(
                                spriteTileBlocks = project.customGfx.spriteTileBlocks
                                    .filterKeys { it != "enemy:D07F" }.toMutableMap(),
                                spritePalettes = project.customGfx.spritePalettes
                                    .filterKeys { it != "enemy_pal:D07F" }.toMutableMap(),
                            )
                        } else project.customGfx
                    },
                    onDirty = {},
                ).previewParser(RomParser(writePlan.romData))
                val result = IntroSequenceRomPatch.install(
                    scenes = project.introSequence.scenes,
                    writePlan = writePlan,
                    freeSpaceAllocator = freeSpaceAllocator.scoped(
                        owner = "patch:${patch.id}",
                        kind = RomSegmentKind.GENERATED_PATCH,
                        idPrefix = "patch:${patch.id}",
                        constraint = "Managed intro payloads and runtime must remain within one expanded LoROM bank",
                    ),
                    snesToPc = romParser::snesToPc,
                    sourceParser = introSourceParser,
                )
                onLog(
                    "[EXPORT]   Managed intro: ${result.sceneCount} narration/image phase(s), ${result.tileCount} unique tiles, " +
                        "${result.payloadBytes} bytes, runtime at SNES \$" +
                        result.runtimeAddress.toString(16).uppercase().padStart(6, '0')
                )
                patchesApplied++
                continue
            } else if (patch.configType == RoomNamePauseMapPatch.CONFIG_TYPE) {
                validateConfigKeys(
                    patch.configData,
                    setOf(RoomNamePauseMapPatch.CONFIG_ALIGNMENT_KEY),
                    patch,
                )
                deferredGeneratedPatches.add(patch)
                onLog("[EXPORT]   (deferred until fixed patch writes are applied)")
            } else if (patch.configType == "boss_defeated" || patch.configType == "hyper_beam") {
                val allowed = if (patch.configType == "boss_defeated") {
                    BOSS_FLAG_DEFS.mapTo(mutableSetOf()) { it.key }
                } else {
                    emptySet()
                }
                validateConfigKeys(patch.configData, allowed, patch)
                onLog("[EXPORT]   (deferred to combined per-frame hook)")
            } else {
                error("Unsupported configured patch type '${patch.configType}' for '${patch.name}'")
            }
            patchesApplied++
        }

        for (patch in deferredGeneratedPatches) {
            try {
                val result = RoomNamePauseMapPatch.plan(
                    romData = romData,
                    snesToPc = romParser::snesToPc,
                    pcToSnes = romParser::pcToSnes,
                    rooms = RoomRepository().getAllRooms(),
                    overrides = project.roomNameOverrides,
                    alignment = RoomNamePauseMapPatch.RoomNameAlignment.fromConfig(
                        patch.configData?.get(RoomNamePauseMapPatch.CONFIG_ALIGNMENT_KEY)
                    ),
                    freeSpaceAllocator = freeSpaceAllocator.scoped(
                        owner = "patch:${patch.id}",
                        kind = RomSegmentKind.GENERATED_PATCH,
                        idPrefix = "patch:${patch.id}",
                        constraint = "Pause-map name payload must remain reachable from its checked native hook",
                    ),
                )
                result.writes.forEachIndexed { index, write ->
                    writePlan.add(
                            owner = "patch:${patch.id}",
                            label = if (index == 0) "${patch.name} payload" else "${patch.name} hook $index",
                            offset = write.offset.toInt() - writePlan.headerSize,
                            bytes = write.bytes,
                            kind = if (index == 0) RomWriteKind.ALLOCATION else RomWriteKind.HOOK,
                            expectedBefore = write.expectedBytes,
                    )
                }
                onLog(
                    "[EXPORT]   Generated '${patch.name}': ${result.roomCount} room names, " +
                        "${result.payloadSize} bytes at SNES $" +
                        result.allocation.snesAddress.toString(16).uppercase().padStart(6, '0')
                )
            } catch (e: Exception) {
                val message = "Export failed: ${patch.name} could not be written safely (${e.message})"
                onLog("ERROR: $message")
                onStatus(message)
                return null
            }
        }

        return patchesApplied
    }

    private fun claimPatchResources(writePlan: RomWritePlan, patch: SmPatch) {
        val owner = "patch:${patch.id}"
        for (resource in BeamInventoryPatch.resourcesFor(patch)) {
            writePlan.claimResource(
                RomResourceClaim(
                    owner = owner,
                    namespace = resource.namespace,
                    start = resource.start,
                    endInclusive = resource.endInclusive,
                    label = resource.label.ifBlank { patch.name },
                    access = if (resource.access.equals("shared", ignoreCase = true)) {
                        RomResourceAccess.SHARED
                    } else {
                        RomResourceAccess.EXCLUSIVE
                    },
                    sharedGroup = resource.sharedGroup,
                )
            )
        }
        if (patch.configType == RoomNamePauseMapPatch.CONFIG_TYPE) {
            for (hookSnes in listOf(0x828D25, 0x8291DD)) {
                val hookPc = romParser.snesToPc(hookSnes) - writePlan.headerSize
                writePlan.claimResource(
                    RomResourceClaim(owner, "rom_hook", hookPc, hookPc + 3, "Pause-map load hook")
                )
            }
            writePlan.claimResource(
                RomResourceClaim(owner, "vram", 0x38C0, 0x38EF, "Pause-map room-name row")
            )
        }
    }

    private fun isCompiledAsmPatchWrite(owner: String, write: PatchWrite): Boolean =
        compiledAsmBase?.generatedPatchClaims?.any { claim ->
            claim.owner == owner &&
                claim.pcOffset == write.offset.toInt() &&
                claim.bytes.size == write.bytes.size &&
                claim.bytes.indices.all { index ->
                    (claim.bytes[index].toInt() and 0xFF) == write.bytes[index]
                }
        } == true

    private fun claimPerFrameHookResources(writePlan: RomWritePlan) {
        val participants = project.patches.filter { patch ->
            patch.enabled && (
                (patch.configType == "boss_defeated" &&
                    patch.configData?.any { (key, value) ->
                        value != 0 && BOSS_FLAG_DEFS.any { it.key == key }
                    } == true) ||
                    patch.configType == "hyper_beam" ||
                    patch.id == "bundled_infinite_blue_suit"
                )
        }
        for (patch in participants) {
            val owner = "patch:${patch.id}"
            writePlan.claimResource(
                RomResourceClaim(
                    owner = owner,
                    namespace = "rom_hook",
                    start = 0x1096E,
                    endInclusive = 0x10971,
                    label = "Combined per-frame hook",
                    access = RomResourceAccess.SHARED,
                    sharedGroup = "combined-per-frame-hook",
                )
            )
            when {
                patch.configType == "boss_defeated" -> {
                    val enabled = patch.configData.orEmpty().filterValues { it != 0 }.keys
                    val bossAddresses = BOSS_FLAG_DEFS.filter { it.key in enabled }.map { it.wramAddr }
                    val statueAddresses = buildList {
                        if (enabled.any { it in setOf("phantoon", "ridley") }) add(0xD820)
                        if (enabled.any { it in setOf("draygon", "kraid") }) add(0xD821)
                    }
                    for (address in (bossAddresses + statueAddresses).distinct()) {
                        writePlan.claimResource(
                            RomResourceClaim(
                                owner = owner,
                                namespace = "wram",
                                start = address,
                                endInclusive = address + 1,
                                label = "Per-frame boss/event flag word at \$7E:${address.toString(16).uppercase()}",
                            )
                        )
                    }
                }
                patch.configType == "hyper_beam" -> writePlan.claimResource(
                    RomResourceClaim(owner, "wram", 0x0A76, 0x0A77, "Hyper Beam equipment word")
                )
                patch.id == "bundled_infinite_blue_suit" -> writePlan.claimResource(
                    RomResourceClaim(owner, "wram", 0x0B3E, 0x0B3F, "Blue-suit dash counter")
                )
            }
        }
    }

    /** Applies all custom GFX edits (tileset gfx/tables/palettes, sprite tiles, enemy palettes). Returns count of items patched. */
    private fun applyCustomGfxPatches(
        writePlan: RomWritePlan,
        freeSpaceAllocator: RomFreeSpaceAllocator,
        expandedBanksAvailable: Boolean,
    ): Int {
        val romData = writePlan.romData
        var gfxPatched = 0
        val gfxData = project.customGfx
        val sourceBackedNativeAssets = project.asmWorkspace.enabled &&
            project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE
        val sourceBackedNativePalettePcs = if (sourceBackedNativeAssets) {
            val compiledParser = RomParser(romData)
            com.supermetroid.editor.rom.NativeSpriteAssets.paletteRows(compiledParser)
                .mapTo(hashSetOf(), compiledParser::snesToPc)
        } else emptySet()
        val nativeWrites = com.supermetroid.editor.rom.NativeSpriteAssets.planEdits(
            romParser,
            if (sourceBackedNativeAssets) com.supermetroid.editor.data.TilesetGfxData() else gfxData,
        )
        nativeWrites.forEach { write ->
            writePlan.add(write)
            gfxPatched++
            onLog("[EXPORT] Patched native sprite source '${write.label}' (${write.bytes.size} bytes)")
        }
        for (key in gfxData.spriteTileBlocks.keys) {
            val blockedReason = BossSpriteExportSafety.blockedReason(key) ?: continue
            throw RomWritePlanException("Sprite tile edit '$key' cannot export. $blockedReason")
        }
        if (gfxData.enemyGfx.isNotEmpty()) {
            throw RomWritePlanException(
                "Legacy PNG enemy graphics cannot be exported safely. Reopen each affected enemy in the sprite " +
                    "editor and save it as raw sprite tile blocks before exporting; no graphics were written."
            )
        }
        val tablePC = romParser.snesToPc(TileGraphics.TILESET_TABLE_SNES)

        fun validAllocationBanks(originalSnesAddress: Int): List<Int> {
            val originalBank = (originalSnesAddress shr 16) and 0xFF
            val expandedBanks = if (expandedBanksAvailable) 0xFF downTo 0xE0 else emptyList()
            return (listOf(originalBank) + expandedBanks + (0xCE downTo 0xC0) + (0xBF downTo 0xB0))
                .distinct()
                .filter { bank ->
                    val bankStart = runCatching { romParser.snesToPc((bank shl 16) or 0x8000) }.getOrNull()
                    val bankEnd = runCatching { romParser.snesToPc((bank shl 16) or 0xFFFF) + 1 }.getOrNull()
                    bankStart != null && bankEnd != null && bankStart >= 0 && bankEnd <= romData.size
                }
        }

        /** Compress, validate, and either replace or safely relocate pointer-based data. */
        fun writeLZ5(
            rawData: ByteArray,
            snesPtr: Int,
            label: String,
            pointerPc: Int? = null,
            maxRawSize: Int? = null,
            maxRawSizeReason: String = "the engine destination",
            limitToOriginalRawSize: Boolean = false,
        ) {
            require(rawData.isNotEmpty()) { "$label is empty" }
            val currentParser = RomParser(romData)
            val pcOffset = currentParser.snesToPc(snesPtr)
            val (originalRaw, origSize) = currentParser.decompressLZ2WithSize(snesPtr)
            require(maxRawSize == null || rawData.size <= maxRawSize) {
                "$label has ${rawData.size} decompressed bytes; $maxRawSizeReason can hold at most $maxRawSize bytes"
            }
            require(!limitToOriginalRawSize || rawData.size <= originalRaw.size) {
                "$label has ${rawData.size} decompressed bytes; its fixed sprite DMA region can hold at most " +
                    "${originalRaw.size} bytes"
            }
            val compressed = LZ5Compressor.compress(rawData)
            val roundTrip = LZ5Compressor.decompress(compressed)
            require(roundTrip.contentEquals(rawData)) { "$label failed LZ5 round-trip validation" }
            val sharedPointer = pointerPc?.let { pointerOffset ->
                val fieldOffset = (pointerOffset - tablePC) % 9
                fieldOffset in listOf(0, 3, 6) &&
                    (0 until TileGraphics.NUM_TILESETS).sumOf { tilesetId ->
                        listOf(0, 3, 6).count { candidateField ->
                            readU24(romData, tablePC + tilesetId * 9 + candidateField) == snesPtr
                        }
                    } > 1
            } == true
            if (compressed.size <= origSize && !sharedPointer) {
                val envelope = compressed + ByteArray(origSize - compressed.size) { 0xFF.toByte() }
                writePlan.add(
                    owner = "graphics:$label",
                    label = label,
                    offset = pcOffset - writePlan.headerSize,
                    bytes = envelope.map { it.toInt() and 0xFF },
                    kind = RomWriteKind.GRAPHICS,
                    expectedBefore = (pcOffset until pcOffset + origSize).map { romData[it].toInt() and 0xFF },
                )
                onLog("Patched $label in-place (${compressed.size}/$origSize bytes)")
                return
            }

            require(pointerPc != null) {
                "$label compressed to ${compressed.size} bytes, exceeds its fixed $origSize-byte allocation, " +
                    "and this engine pointer is not safely relocatable yet"
            }
            val allocation = freeSpaceAllocator.reserveOrThrow(
                size = compressed.size,
                banks = validAllocationBanks(snesPtr),
                label = label,
            )
            writePlan.addAllocation(allocation, compressed, RomWriteKind.GRAPHICS)
            writePlan.add(
                owner = "graphics:$label",
                label = "$label pointer",
                offset = pointerPc - writePlan.headerSize,
                bytes = listOf(
                    allocation.snesAddress and 0xFF,
                    allocation.snesAddress ushr 8 and 0xFF,
                    allocation.snesAddress ushr 16 and 0xFF,
                ),
                kind = RomWriteKind.GRAPHICS,
                expectedBefore = (pointerPc until pointerPc + 3).map { romData[it].toInt() and 0xFF },
            )
            onLog(
                "Relocated $label \$${snesPtr.toString(16).uppercase()} -> " +
                    "\$${allocation.snesAddress.toString(16).uppercase()} (${compressed.size}/$origSize bytes" +
                    if (sharedPointer) ", copy-on-write for shared pointer)" else ")"
            )
        }

        fun decode(payload: String, label: String): ByteArray = try {
            java.util.Base64.getDecoder().decode(payload)
        } catch (e: IllegalArgumentException) {
            throw RomWritePlanException("$label contains invalid base64: ${e.message}")
        }

        fun validateTilesetId(value: String, label: String): Int {
            val id = value.toIntOrNull()
                ?: throw RomWritePlanException("$label key '$value' is not a decimal tileset ID")
            if (id !in 0 until TileGraphics.NUM_TILESETS) {
                throw RomWritePlanException("$label tileset ID $id is outside 0-${TileGraphics.NUM_TILESETS - 1}")
            }
            return id
        }

        // Custom CRE graphics (shared, always at $B9:8000)
        val creB64 = gfxData.creGfx
        if (creB64 != null) {
            val rawCre = decode(creB64, "CRE graphics")
            require(rawCre.size % RomConstants.BYTES_PER_4BPP_TILE == 0) {
                "CRE graphics has ${rawCre.size} bytes; expected a non-empty multiple of ${RomConstants.BYTES_PER_4BPP_TILE}"
            }
            writeLZ5(
                rawCre,
                romParser.graphicsCatalog.creGfxPtr,
                "CRE graphics",
                maxRawSize = TileGraphics.CRE_GFX_MAX_BYTES,
                maxRawSizeReason = "the engine's 12 KiB CRE graphics destination",
            )
            gfxPatched++
        }

        // Custom variable (URE) graphics per tileset
        for ((tsIdStr, varB64) in gfxData.varGfx) {
            val tsId = validateTilesetId(tsIdStr, "Variable graphics")
            val rawVar = decode(varB64, "Tileset $tsId variable graphics")
            require(rawVar.isNotEmpty() && rawVar.size % RomConstants.BYTES_PER_4BPP_TILE == 0) {
                "Tileset $tsId variable graphics has ${rawVar.size} bytes; expected a non-empty multiple " +
                    "of ${RomConstants.BYTES_PER_4BPP_TILE}"
            }
            val entryOffset = tablePC + tsId * 9
            val gfxSnes = readU24(romData, entryOffset + 3)
            val layoutCapacity = RomValidator.variableGraphicsMaxBytes(romParser, tsId)
            writeLZ5(
                rawVar,
                gfxSnes,
                "tileset $tsId variable graphics",
                pointerPc = entryOffset + 3,
                maxRawSize = layoutCapacity,
                maxRawSizeReason = if (layoutCapacity == TileGraphics.ROOM_GFX_MAX_BYTES) {
                    "the engine's 32 KiB full room-graphics destination"
                } else {
                    "the tileset's 20 KiB area-graphics region (the remaining 12 KiB is reserved for CRE)"
                },
            )
            gfxPatched++
        }

        // Custom shared CRE metatile table (raw 4-word metatile entries -> LZ5 compress -> write in-place)
        val creTableB64 = gfxData.creTileTable
        if (creTableB64 != null) {
            val rawCreTable = decode(creTableB64, "CRE metatile table")
            require(rawCreTable.isNotEmpty() && rawCreTable.size % 8 == 0) {
                "CRE metatile table has ${rawCreTable.size} bytes; expected a non-empty multiple of 8"
            }
            writeLZ5(
                rawCreTable,
                romParser.graphicsCatalog.creTileTablePtr,
                "CRE metatile table",
                maxRawSize = TileGraphics.CRE_TILE_TABLE_MAX_BYTES,
                maxRawSizeReason = "the engine's 2 KiB CRE metatile-table destination",
            )
            gfxPatched++
        }

        // Custom variable (URE) metatile tables per tileset
        for ((tsIdStr, tableB64) in gfxData.tileTables) {
            val tsId = validateTilesetId(tsIdStr, "Metatile table")
            val rawTable = decode(tableB64, "Tileset $tsId metatile table")
            require(rawTable.isNotEmpty() && rawTable.size % 8 == 0) {
                "Tileset $tsId metatile table has ${rawTable.size} bytes; expected a non-empty multiple of 8"
            }
            val entryOffset = tablePC + tsId * 9
            val tableSnes = readU24(romData, entryOffset)
            writeLZ5(
                rawTable,
                tableSnes,
                "tileset $tsId metatile table",
                pointerPc = entryOffset,
                maxRawSize = RomValidator.variableTileTableMaxBytes(romParser, project, tsId),
                maxRawSizeReason = "the engine's metatile-table work buffer for rooms using this tileset",
            )
            gfxPatched++
        }

        // Custom palette overrides per tileset (raw BGR555 -> LZ5 compress).
        // Randomized palettes often compress larger than vanilla, so relocate
        // them and update the tileset table when an in-place write will not fit.
        for ((tsIdStr, palB64) in gfxData.palettes) {
            val tsId = validateTilesetId(tsIdStr, "Palette")
            val rawPal = decode(palB64, "Tileset $tsId palette")
            require(rawPal.size == 256) { "Tileset $tsId palette has ${rawPal.size} bytes; expected 256" }
            val entryOffset = tablePC + tsId * 9
            val palSnes = readU24(romData, entryOffset + 6)
            writeLZ5(rawPal, palSnes, "tileset $tsId palette", entryOffset + 6)
            gfxPatched++
        }

        // Apply sprite palette overrides (Samus, beams, bosses, enemies — raw BGR555, no compression)
        val spritePalettes = com.supermetroid.editor.rom.SpritePalettes
        for (regionId in spritePalettes.projectOverrideIds(gfxData.spritePalettes)) {
            if (regionId.startsWith("enemy_pal:")) continue
            val region = spritePalettes.findRegion(regionId)
                ?: throw RomWritePlanException("Sprite palette '$regionId' is not a known palette region")
            val rawBytes = spritePalettes.projectOverrideBytes(romParser.getRomData(), gfxData.spritePalettes, region)
                ?: continue
            if (sourceBackedNativeAssets) {
                var rowsPatched = 0
                repeat(rawBytes.size / region.rowByteSize) { row ->
                    val start = row * region.rowByteSize
                    val offset = region.offset + start
                    if (offset + writePlan.headerSize in sourceBackedNativePalettePcs) return@repeat
                    val bytes = rawBytes.copyOfRange(start, start + region.rowByteSize)
                    writePlan.add(com.supermetroid.editor.rom.RomWriteIntent(
                        owner = "graphics:sprite-palette-$regionId-row-$row",
                        label = "Sprite palette ${region.name} · row ${row + 1}",
                        offset = offset,
                        bytes = bytes.map { it.toInt() and 0xFF },
                        kind = RomWriteKind.GRAPHICS,
                    ))
                    rowsPatched++
                }
                if (rowsPatched == 0) continue
            } else {
                writePlan.add(
                    owner = "graphics:sprite-palette-$regionId",
                    label = "Sprite palette ${region.name}",
                    offset = region.offset,
                    bytes = rawBytes.map { it.toInt() and 0xFF },
                    kind = RomWriteKind.GRAPHICS,
                    expectedBefore = (region.offset until region.offset + rawBytes.size)
                        .map { romData[writePlan.headerSize + it].toInt() and 0xFF },
                )
            }
            gfxPatched++
            onLog("Patched sprite palette '${region.name}' (${rawBytes.size} bytes at 0x${region.offset.toString(16)})")
        }

        for (key in gfxData.spriteTileBlocks.keys) {
            val valid = when {
                key.startsWith("enemy:") -> key.removePrefix("enemy:").toIntOrNull(16) != null
                else -> false
            }
            if (!valid) throw RomWritePlanException("Unknown sprite tile block key '$key'")
        }

        // Apply generic enemy sprite tile patches (raw 4bpp, uncompressed, write in-place)
        for ((key, b64) in gfxData.spriteTileBlocks) {
            if (!key.startsWith("enemy:")) continue
            val speciesHex = key.removePrefix("enemy:")
            val speciesId = speciesHex.toIntOrNull(16)
                ?: throw RomWritePlanException("Enemy sprite key '$key' has an invalid species ID")
            if (sourceBackedNativeAssets && speciesId == 0xD07F) continue
            val rawBytes = decode(b64, "Enemy $speciesHex sprite tiles")
            val validation = com.supermetroid.editor.rom.EnemySpriteGraphics.validateEnemyTileEdit(
                romParser = RomParser(romData),
                speciesId = speciesId,
                rawBytes = rawBytes
            )
            if (!validation.isExportable) {
                throw RomWritePlanException(
                    "Enemy $speciesHex sprite tiles cannot export: ${validation.errors.joinToString()}"
                )
            }
            validation.warnings.forEach { reason -> onLog("[EXPORT] INFO: Enemy $speciesHex: $reason") }
            val pcAddress = validation.pcAddress
                ?: throw RomWritePlanException("Enemy $speciesHex sprite validation returned no ROM address")
            val snesAddress = validation.snesAddress
                ?: throw RomWritePlanException("Enemy $speciesHex sprite validation returned no SNES address")
            writePlan.add(
                owner = "graphics:enemy-$speciesHex",
                label = "Enemy $speciesHex sprite tiles",
                offset = pcAddress - writePlan.headerSize,
                bytes = rawBytes.map { it.toInt() and 0xFF },
                kind = RomWriteKind.GRAPHICS,
                expectedBefore = (pcAddress until pcAddress + rawBytes.size).map { romData[it].toInt() and 0xFF },
            )
            gfxPatched++
            onLog("[EXPORT] Patched enemy $speciesHex sprite tiles: ${rawBytes.size} bytes at PC=0x${pcAddress.toString(16)} (SNES \$${snesAddress.toString(16).uppercase()})")
        }

        // Apply enemy palette patches (32 bytes BGR555 at palPtr address)
        for ((key, b64) in gfxData.spritePalettes) {
            if (!key.startsWith("enemy_pal:")) continue
            val speciesHex = key.removePrefix("enemy_pal:")
            val speciesId = speciesHex.toIntOrNull(16)
                ?: throw RomWritePlanException("Enemy palette key '$key' has an invalid species ID")
            val rawBytes = decode(b64, "Enemy palette $speciesHex")
            require(rawBytes.size == 32) {
                "Enemy palette $speciesHex has ${rawBytes.size} bytes; expected 32"
            }
            val headerPc = romParser.snesToPc(RomConstants.BANK_ENEMY_AI or speciesId)
            if (headerPc < 0 || headerPc + 0x0D > romData.size) {
                throw RomWritePlanException("Enemy palette $speciesHex has an invalid species header")
            }
            val palPtr = com.supermetroid.editor.rom.readU16(romData, headerPc + 2)
            val aiBank = com.supermetroid.editor.rom.readU8(romData, headerPc + 0x0C)
            val palSnes = (aiBank shl 16) or (palPtr and 0xFFFF)
            val palPc = romParser.snesToPc(palSnes)
            if (palPc < 0 || palPc + 32 > romData.size) {
                throw RomWritePlanException("Enemy palette $speciesHex address \$${palSnes.toString(16)} is outside ROM bounds")
            }
            if (sourceBackedNativeAssets && palPc in sourceBackedNativePalettePcs) continue
            writePlan.add(
                owner = "graphics:enemy-palette-$speciesHex",
                label = "Enemy $speciesHex palette",
                offset = palPc - writePlan.headerSize,
                bytes = rawBytes.map { it.toInt() and 0xFF },
                kind = RomWriteKind.GRAPHICS,
                expectedBefore = (palPc until palPc + rawBytes.size).map { romData[it].toInt() and 0xFF },
            )
            gfxPatched++
            onLog("[EXPORT] Patched enemy $speciesHex palette: 32 bytes at PC=0x${palPc.toString(16)} (SNES \$${palSnes.toString(16).uppercase()})")
        }

        return gfxPatched
    }

    private fun applyMinimapEdits(writePlan: RomWritePlan): Int {
        val romData = writePlan.romData
        var patched = 0
        fun addSparseWrites(owner: String, label: String, writes: List<Pair<Int, Byte>>) {
            val sorted = writes.toMap().toSortedMap()
            if (sorted.isEmpty()) return
            var start = -1
            var previous = -2
            var bytes = mutableListOf<Int>()
            fun flush() {
                if (start < 0) return
                writePlan.add(
                    owner = owner,
                    label = label,
                    offset = start - writePlan.headerSize,
                    bytes = bytes,
                    kind = RomWriteKind.MINIMAP,
                    expectedBefore = (start until start + bytes.size).map { romData[it].toInt() and 0xFF },
                )
            }
            for ((offset, byte) in sorted) {
                if (offset != previous + 1) {
                    flush()
                    start = offset
                    bytes = mutableListOf()
                }
                bytes += byte.toInt() and 0xFF
                previous = offset
            }
            flush()
        }
        for ((areaKey, edits) in project.minimapEdits) {
            val area = areaKey.toIntOrNull()
                ?: throw RomWritePlanException("Invalid minimap area key '$areaKey'; expected 0-6")
            if (area !in 0 until com.supermetroid.editor.rom.MinimapData.NUM_AREAS) {
                throw RomWritePlanException("Invalid minimap area $area; expected 0-6")
            }
            val baseline = romParser.readMinimapTiles(area)
            var tiles = baseline
            for (edit in edits) {
                if (edit.x !in 0 until com.supermetroid.editor.rom.MinimapData.MAP_WIDTH ||
                    edit.y !in 0 until com.supermetroid.editor.rom.MinimapData.MAP_HEIGHT
                ) {
                    throw RomWritePlanException("Minimap edit ($area:${edit.x},${edit.y}) is outside the 64x32 map")
                }
                if (edit.tileWord !in 0..0xFFFF) {
                    throw RomWritePlanException(
                        "Minimap tile word ${edit.tileWord} at ($area:${edit.x},${edit.y}) is outside 0x0000-0xFFFF"
                    )
                }
                tiles = tiles.withTile(edit.x, edit.y, edit.tileWord)
            }
            addSparseWrites("minimap:area-$area", "Minimap area $area", romParser.writeMinimapTiles(tiles))
            patched += edits.size
            onLog("Minimap area $area: patched ${edits.size} tiles")
        }
        for ((areaKey, edits) in project.mapStationEdits) {
            val area = areaKey.toIntOrNull()
                ?: throw RomWritePlanException("Invalid map-station area key '$areaKey'; expected 0-6")
            if (area !in 0 until com.supermetroid.editor.rom.MinimapData.NUM_AREAS) {
                throw RomWritePlanException("Invalid map-station area $area; expected 0-6")
            }
            var station = romParser.readMapStationData(area)
            for (edit in edits) {
                if (edit.x !in 0 until com.supermetroid.editor.rom.MinimapData.MAP_WIDTH ||
                    edit.y !in 0 until com.supermetroid.editor.rom.MinimapData.MAP_HEIGHT
                ) {
                    throw RomWritePlanException("Map-station edit ($area:${edit.x},${edit.y}) is outside the 64x32 map")
                }
                station = station.withValue(edit.x, edit.y, edit.revealed)
            }
            addSparseWrites(
                "minimap:station-area-$area",
                "Map-station reveal area $area",
                romParser.writeMapStationData(station),
            )
            patched += edits.size
            onLog("Map-station area $area: patched ${edits.size} reveal cells")
        }
        return patched
    }

    private fun applyTextEdits(writePlan: RomWritePlan): Int {
        val romData = writePlan.romData
        var patched = 0
        val allText = if (project.textEdits.isNotEmpty()) TextData.readAllText(romParser.getRomData()) else emptyList()
        for ((id, newText) in project.textEdits) {
            val entry = allText.find { it.id == id }
                ?: throw RomWritePlanException("Text edit '$id' does not match a known ROM text entry")
            if (!entry.writable || entry.pcOffset < 0) {
                throw RomWritePlanException("Text entry '${entry.label}' is not safely writable")
            }
            if (project.asmWorkspace.enabled &&
                project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE &&
                (TextData.isFixedTilemapEntry(entry) || TextData.isTypewriterEntry(entry) ||
                    entry.category == com.supermetroid.editor.rom.TextCategory.INTRO_STORY)
            ) {
                onLog("[EXPORT] Ignored stale project text override '${entry.label}'; project ASM owns this field")
                continue
            }
            val encoded = TextData.encodeEntry(entry, newText)
            if (entry.pcOffset + encoded.size > romData.size) {
                throw RomWritePlanException("Text entry '${entry.label}' extends outside ROM bounds")
            }
            writePlan.add(
                owner = "text:$id",
                label = entry.label,
                offset = entry.pcOffset - writePlan.headerSize,
                bytes = encoded.map { it.toInt() and 0xFF },
                kind = RomWriteKind.TEXT,
                expectedBefore = (entry.pcOffset until entry.pcOffset + encoded.size)
                    .map { romData[it].toInt() and 0xFF },
            )
            patched++
        }
        if (patched > 0) onLog("[EXPORT] Patched $patched text entries")
        return patched
    }

    private fun applyCreditsEdits(
        writePlan: RomWritePlan,
        freeSpaceAllocator: RomFreeSpaceAllocator,
    ) {
        if (project.creditsGroups.isEmpty()) return

        val groups = project.creditsGroups.map { group ->
            CreditsData.CreditGroup(
                header = group.header,
                names = group.names.toList(),
            )
        }

        // Credits must be derived from the current transaction image, which may
        // already contain a compiled ASM build and other checked source writes.
        val currentParser = RomParser(writePlan.romData)
        val parsed = CreditsData.parseCredits(currentParser)
            ?: throw RomWritePlanException("Credits export failed: the live credits pointer, tilemap, or instruction list is unsupported")
        CreditsData.validateGroups(groups, parsed.availableCustomRows).takeIf(List<String>::isNotEmpty)?.let { errors ->
            throw RomWritePlanException("Credits export failed: ${errors.joinToString("; ")}")
        }
        val preview = CreditsData.buildCreditsExport(currentParser, groups, parsed.instListSnesAddr)
            ?: throw RomWritePlanException(
                "Credits export failed: the compressed tilemap exceeds its ${CreditsData.CREDITS_TILEMAP_CAPACITY}-byte source envelope"
            )
        val allocation = freeSpaceAllocator.reserveOrThrow(
            size = preview.instListBytes.size,
            banks = listOf(CreditsData.INST_LIST_BANK),
            label = "Credits instruction list",
            alignment = 2,
        )
        val export = CreditsData.buildCreditsExport(currentParser, groups, allocation.snesAddress)
            ?: throw RomWritePlanException("Credits export failed after allocating its instruction list")
        require(export.instListBytes.size == allocation.size) {
            "Credits instruction-list size changed during allocation"
        }

        val romData = writePlan.romData
        val headerSize = writePlan.headerSize

        // 1. Write recompressed tilemap (overwrite in-place at original location)
        val tilemapPc = currentParser.snesToPc(CreditsData.CREDITS_TILEMAP_SNES)
        writePlan.add(
            owner = "credits:tilemap",
            label = "Credits tilemap (recompressed)",
            offset = tilemapPc - headerSize,
            bytes = export.tilemapBytes.map { it.toInt() and 0xFF },
            kind = RomWriteKind.TEXT,
            expectedBefore = (tilemapPc until tilemapPc + export.tilemapBytes.size)
                .map { romData[it].toInt() and 0xFF },
        )

        // 2. Publish the allocator-owned bank-$8C instruction list.
        writePlan.addAllocation(allocation, export.instListBytes, RomWriteKind.TEXT)

        // 3. Patch the credits object definition pointer to point to new instruction list
        val objDefPc = currentParser.snesToPc(CreditsData.CREDITS_OBJ_DEF_INSTLIST_SNES)
        val newInstListLow = export.instListSnesAddr and 0xFFFF
        writePlan.add(
            owner = "credits:instlist-ptr",
            label = "Credits instruction list pointer",
            offset = objDefPc - headerSize,
            bytes = listOf(newInstListLow and 0xFF, (newInstListLow shr 8) and 0xFF),
            kind = RomWriteKind.TEXT,
            expectedBefore = listOf(
                romData[objDefPc].toInt() and 0xFF,
                romData[objDefPc + 1].toInt() and 0xFF,
            ),
        )

        onLog("[EXPORT] Applied ${groups.size} custom credit group(s)")
    }

    /**
     * Embeds custom ASM hex bytes into free space in bank $A0 and updates
     * the species header pointer field to point at the new routine.
     */
    private fun applyCustomAsm(
        writePlan: RomWritePlan,
        freeSpaceAllocator: RomFreeSpaceAllocator,
    ): Int {
        val romData = writePlan.romData
        var patched = 0
        for ((key, entry) in project.customAsm) {
            val parts = key.split(":")
            if (parts.size != 2) {
                throw RomWritePlanException("Custom ASM key '$key' must use speciesHex:fieldName")
            }
            val speciesId = parts[0].toIntOrNull(16)
                ?: throw RomWritePlanException("Custom ASM key '$key' has an invalid hexadecimal species ID")
            val fieldName = parts[1]
            val headerOffset = when (fieldName) {
                "initAi" -> 0x12; "mainAi" -> 0x16; "touchAi" -> 0x30
                "shotAi" -> 0x32; "hurtAi" -> 0x1C; "frozenAi" -> 0x1E
                "grappleAi" -> 0x1A; "deathAnim" -> 0x22
                else -> throw RomWritePlanException("Custom ASM key '$key' uses unknown field '$fieldName'")
            }
            val tokens = entry.hexBytes.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) throw RomWritePlanException("Custom ASM '$key' contains no code bytes")
            val codeBytes = tokens.mapIndexed { index, token ->
                val value = token.toIntOrNull(16)
                    ?: throw RomWritePlanException("Custom ASM '$key' has invalid hex byte '$token' at index $index")
                if (value !in 0..0xFF) {
                    throw RomWritePlanException("Custom ASM '$key' byte '$token' at index $index is outside 00-FF")
                }
                value.toByte()
            }.toByteArray()

            val headerPc = romParser.snesToPc(RomConstants.BANK_ENEMY_AI or speciesId)
            if (headerPc < 0 || headerPc + headerOffset + 1 >= romData.size) {
                throw RomWritePlanException("Custom ASM '$key' species header field is outside ROM bounds")
            }
            val allocation = freeSpaceAllocator.reserveOrThrow(
                size = codeBytes.size,
                banks = listOf(0xA0),
                label = "custom ASM $key",
            )
            writePlan.addAllocation(allocation, codeBytes, RomWriteKind.CUSTOM_ASM)
            val pointerPc = headerPc + headerOffset
            writePlan.add(
                owner = "asm:$key",
                label = "${entry.label.ifEmpty { fieldName }} pointer",
                offset = pointerPc - writePlan.headerSize,
                bytes = listOf(allocation.snesAddress and 0xFF, allocation.snesAddress ushr 8 and 0xFF),
                kind = RomWriteKind.CUSTOM_ASM,
                expectedBefore = (pointerPc until pointerPc + 2).map { romData[it].toInt() and 0xFF },
            )
            patched++
            val label = entry.label.ifEmpty { fieldName }
            val newSnesPtr = allocation.snesAddress and 0xFFFF
            onLog("[EXPORT] Custom ASM: $label → \$A0:${newSnesPtr.toString(16).uppercase()} (${codeBytes.size} bytes) for species \$${parts[0]}")
        }
        if (patched > 0) onLog("[EXPORT] Embedded $patched custom ASM routine(s)")
        return patched
    }

    /**
     * Combined per-frame hook: boss-defeated + hyper beam + infinite blue suit.
     * Writes a single routine at $DF:F040 (PC $2FF040) and hooks $82:896E.
     */
    private fun applyPerFrameHook(writePlan: RomWritePlan) {
        val enabledBosses = mutableSetOf<String>()
        var hyperBeam = false
        var infiniteBlueSuit = false
        for (patch in project.patches) {
            if (!patch.enabled) continue
            if (patch.configType == "boss_defeated") {
                val data = patch.configData ?: continue
                val knownKeys = BOSS_FLAG_DEFS.mapTo(mutableSetOf()) { it.key }
                val unknownKeys = data.keys - knownKeys
                if (unknownKeys.isNotEmpty()) {
                    throw RomWritePlanException(
                        "Boss Defeated Flags contains unknown option(s): ${unknownKeys.sorted().joinToString()}"
                    )
                }
                enabledBosses.addAll(data.filter { it.value != 0 }.keys)
            }
            if (patch.configType == "hyper_beam") hyperBeam = true
            if (patch.id == "bundled_infinite_blue_suit") infiniteBlueSuit = true
        }
        if (enabledBosses.isNotEmpty() || hyperBeam || infiniteBlueSuit) {
            onLog("[EXPORT] Per-frame hook active: bosses=${enabledBosses.ifEmpty { "none" }}, hyperBeam=$hyperBeam, infiniteBlueSuit=$infiniteBlueSuit")
            val code = mutableListOf<Int>()
            // Chain to original: JSL $8289EF
            code.addAll(listOf(0x22, 0xEF, 0x89, 0x82))
            code.add(0x08) // PHP
            code.addAll(listOf(0xC2, 0x20)) // REP #$20

            // Skip flag-setting in Mother Brain's room ($8F:DD58).
            // MB's AI uses event flags at $D820-$D821 for its multi-phase
            // state machine (MB1→MB2→Baby Metroid→escape). Force-ORing
            // boss/Tourian event bits every frame prevents these transitions.
            // Flags are already in WRAM from prior rooms, so skipping here is safe.
            code.addAll(listOf(0xAD, 0x9B, 0x07))         // LDA $079B (room_ptr)
            code.addAll(listOf(0xC9, 0x58, 0xDD))         // CMP #$DD58
            // BEQ to the PLP;RTL at the end — offset will be patched below
            val beqPos = code.size
            code.addAll(listOf(0xF0, 0x00))                // BEQ .done (placeholder)

            // Boss flags + associated event flags (long addressing for WRAM from bank $DF)
            if (enabledBosses.isNotEmpty()) {
                val byAddr = mutableMapOf<Int, Int>()
                for (flag in BOSS_FLAG_DEFS) {
                    if (flag.key in enabledBosses) {
                        byAddr[flag.wramAddr] = (byAddr[flag.wramAddr] ?: 0) or flag.bit
                    }
                }

                // Per-boss golden-statue events ($7E:D820-D821 event bitfield)
                val bossStatueEvents = mapOf(
                    "phantoon" to (0xD820 to 0x40), // Event 0x06
                    "ridley"   to (0xD820 to 0x80), // Event 0x07
                    "draygon"  to (0xD821 to 0x01), // Event 0x08
                    "kraid"    to (0xD821 to 0x02), // Event 0x09
                )
                for ((boss, addrBit) in bossStatueEvents) {
                    if (boss in enabledBosses) {
                        byAddr[addrBit.first] = (byAddr[addrBit.first] ?: 0) or addrBit.second
                    }
                }
                val mainBosses = setOf("kraid", "phantoon", "ridley", "draygon")
                if (mainBosses.all { it in enabledBosses }) {
                    byAddr[0xD821] = (byAddr[0xD821] ?: 0) or 0x04 // Event 0x0A: Path to Tourian open
                }

                for ((addr, bits) in byAddr) {
                    code.addAll(listOf(0xAF, addr and 0xFF, (addr shr 8) and 0xFF, 0x7E))
                    code.addAll(listOf(0x09, bits and 0xFF, 0x00))
                    code.addAll(listOf(0x8F, addr and 0xFF, (addr shr 8) and 0xFF, 0x7E))
                }
            }

            // Hyper beam (long addressing: STA $7E:0A76)
            if (hyperBeam) {
                code.addAll(listOf(0xA9, 0x00, 0x80))             // LDA #$8000
                code.addAll(listOf(0x8F, 0x76, 0x0A, 0x7E))      // STA $7E0A76
            }

            // Infinite blue suit: force dash counter to $0400 every frame
            if (infiniteBlueSuit) {
                code.addAll(listOf(0xA9, 0x00, 0x04))             // LDA #$0400
                code.addAll(listOf(0x8F, 0x3E, 0x0B, 0x7E))      // STA $7E0B3E
            }

            code.add(0x28) // PLP
            code.add(0x6B) // RTL

            // Patch the BEQ offset to jump to PLP (skip the flag-setting body)
            val plpPos = code.size - 2  // position of PLP
            val branchOffset = plpPos - (beqPos + 2)  // +2 for the BEQ instruction size
            if (branchOffset in 0..127) {
                code[beqPos + 1] = branchOffset
            }

            val originalHook = listOf(0x22, 0xEF, 0x89, 0x82)
            val hook = listOf(0x22, 0x40, 0xF0, 0xDF)
            writePlan.add(
                owner = "generated:per-frame-hook",
                label = "Combined per-frame hook payload",
                offset = 0x2FF040,
                bytes = code,
                kind = RomWriteKind.HOOK,
                expectedBefore = List(code.size) { 0xFF },
            )
            writePlan.add(
                owner = "generated:per-frame-hook",
                label = "Combined per-frame hook JSL",
                offset = 0x1096E,
                bytes = hook,
                kind = RomWriteKind.HOOK,
                expectedBefore = originalHook,
            )
            onLog("[EXPORT]   Per-frame hook: ${code.size} bytes at \$DF:F040, hook at \$82:896E")
        } else {
            onLog("[EXPORT] Per-frame hook: not needed (no boss flags, hyper beam, or blue suit)")
        }
    }

    /** Re-reads all modified data from the patched ROM and logs any integrity errors. */
    private fun verifyExportedRom(romData: ByteArray, roomsPatched: Set<String>): Int {
        onLog("\n=== Export Verification ===")
        var verifyErrors = 0
        val exportParser = RomParser(romData)
        for (roomKey in roomsPatched) {
            val roomId = roomKey.toIntOrNull(16) ?: continue
            val room = exportParser.readRoomHeader(roomId)
            if (room == null) {
                onLog("  ERROR: exported room 0x$roomKey no longer has a readable room header")
                verifyErrors++
                continue
            }
            val allStateOffsets = exportParser.findAllStateDataOffsets(roomId)
            if (allStateOffsets.isEmpty()) {
                onLog("  ERROR: exported room 0x$roomKey has no readable room-state data")
                verifyErrors++
                continue
            }

            // Collect per-state data from the export copy
            val stateInfos = mutableListOf<String>()
            val distinctLevelPtrs = mutableSetOf<Int>()
            val distinctPlmPtrs = mutableSetOf<Int>()
            for ((si, stateOffset) in allStateOffsets.withIndex()) {
                val lvlPtr = (romData[stateOffset].toInt() and 0xFF) or
                        ((romData[stateOffset + 1].toInt() and 0xFF) shl 8) or
                        ((romData[stateOffset + 2].toInt() and 0xFF) shl 16)
                val plmPtr = (romData[stateOffset + 20].toInt() and 0xFF) or
                        ((romData[stateOffset + 21].toInt() and 0xFF) shl 8)
                distinctLevelPtrs.add(lvlPtr)
                distinctPlmPtrs.add(plmPtr)
                stateInfos.add("  state[$si] levelData=\$${lvlPtr.toString(16)} plmSet=\$${plmPtr.toString(16)}")
            }

            if (allStateOffsets.size > 1 || distinctLevelPtrs.size > 1 || distinctPlmPtrs.size > 1) {
                onLog("Room 0x$roomKey: ${allStateOffsets.size} states, ${distinctLevelPtrs.size} distinct level ptrs, ${distinctPlmPtrs.size} distinct PLM ptrs")
                for (info in stateInfos) onLog(info)
            }

            // Verify each distinct level data pointer decompresses correctly
            for (lvlPtr in distinctLevelPtrs) {
                if (lvlPtr == 0) continue
                try {
                    val decompressed = exportParser.decompressLZ2(lvlPtr)
                    if (decompressed.isEmpty()) {
                        onLog("  ERROR: level data at \$${lvlPtr.toString(16)} decompressed to 0 bytes!")
                        verifyErrors++
                    }
                    // Check for door blocks (type 9) and report them
                    val blockCount = room.width * 16 * room.height * 16
                    val l1size = if (decompressed.size >= 2) (decompressed[0].toInt() and 0xFF) or ((decompressed[1].toInt() and 0xFF) shl 8) else 0
                    var doorBlockCount = 0
                    for (bi in 0 until minOf(blockCount, l1size / 2)) {
                        val off = 2 + bi * 2
                        if (off + 1 >= decompressed.size) break
                        val word = (decompressed[off].toInt() and 0xFF) or ((decompressed[off + 1].toInt() and 0xFF) shl 8)
                        if ((word shr 12) and 0xF == 9) doorBlockCount++
                    }
                    if (doorBlockCount > 0) {
                        onLog("  level data \$${lvlPtr.toString(16)}: $doorBlockCount door blocks (type 9)")
                    }
                } catch (e: Exception) {
                    onLog("  ERROR: failed to decompress level data at \$${lvlPtr.toString(16)}: ${e.message}")
                    verifyErrors++
                }
            }

            // Verify each distinct PLM set is properly terminated
            for (plmPtr in distinctPlmPtrs) {
                if (plmPtr == 0 || plmPtr == 0xFFFF) continue
                val plms = exportParser.parsePlmSet(plmPtr)
                val doorCaps = plms.filter { RomParser.doorCapColor(it.id) != null }
                if (doorCaps.isNotEmpty()) {
                    onLog("  PLM set \$${plmPtr.toString(16)}: ${plms.size} entries, ${doorCaps.size} door cap(s):")
                    for (dc in doorCaps) {
                        val name = RomParser.doorCapDisplayName(dc.id) ?: "Unknown"
                        onLog("    $name at (${dc.x},${dc.y}) param=0x${dc.param.toString(16)}")
                    }
                }
            }
        }
        if (verifyErrors > 0) {
            onLog("EXPORT VERIFICATION: $verifyErrors error(s) found!")
        } else {
            onLog("EXPORT VERIFICATION: all checks passed")
        }
        onLog("=== End Verification ===\n")
        return verifyErrors
    }
}
