package com.supermetroid.editor.asm

import com.supermetroid.editor.data.ProjectPaths
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomFreeSpaceAllocator
import com.supermetroid.editor.rom.RomSegmentAllocationRegistry
import com.supermetroid.editor.rom.RomSegmentKind
import com.supermetroid.editor.rom.RomSegmentPlacement
import com.supermetroid.editor.rom.RomSegmentRequest
import com.supermetroid.editor.rom.RomVerifiedFreeRange
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.DosFileAttributeView
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Replaces the directory entry before writing so a hard-linked staging file
 * can never mutate the project workspace that supplied it. */
private fun replaceFileText(file: File, text: String) {
    Files.createDirectories(file.toPath().parent)
    Files.deleteIfExists(file.toPath())
    file.writeText(text)
}

internal data class AsmSourceOwnedRange(
    val pcOffset: Int,
    val length: Int,
    val sourceFileId: String? = null,
) {
    val owner: String
        get() = if (sourceFileId?.startsWith(ASM_PROJECT_MODULE_PREFIX) == true) {
            "asm-module:${sourceFileId.removePrefix(ASM_PROJECT_MODULE_PREFIX).removeSuffix(".asm")}"
        } else {
            "asm-source:project"
        }

    val label: String
        get() = if (sourceFileId?.startsWith(ASM_PROJECT_MODULE_PREFIX) == true) {
            "Project module ${sourceFileId.removePrefix(ASM_PROJECT_MODULE_PREFIX)}"
        } else {
            sourceFileId?.let { "Compiled project source ($it)" } ?: "Compiled project source"
        }
}

/**
 * An immutable source-built base for the normal SMEDIT export transaction.
 * [referenceRomSha256] identifies the unedited project snapshot against which
 * source changes were measured; [sourceOwnedRanges] makes those changes visible
 * to the shared ROM ownership/conflict planner. [generatedAssetClaims] keeps
 * staged editor data separate from source the user authored directly,
 * [generatedRoomClaims] identifies the atomic room-graph source backend, and
 * [generatedPatchClaims] identifies patches selected for the ASM backend.
 */
internal data class AsmCompiledBuildBase(
    val romBytes: ByteArray,
    /** Headerless immutable snapshot output, reusable by later passes in the same build. */
    val referenceRomBody: ByteArray,
    val referenceRomSha256: String,
    val sourceOwnedRanges: List<AsmSourceOwnedRange>,
    val generatedAssetClaims: List<AsmGeneratedAssetClaim> = emptyList(),
    val generatedRoomClaims: List<AsmGeneratedRoomClaim> = emptyList(),
    val generatedRoomIds: Set<String> = emptySet(),
    val generatedNewRoomIds: Map<String, Int> = emptyMap(),
    /** Stable state identities in the actual selector order, keyed by project preview or native ID. */
    val generatedStateOrder: Map<Int, List<String>> = emptyMap(),
    val generatedRoomSource: String = "",
    val generatedPatchClaims: List<AsmGeneratedPatchClaim> = emptyList(),
    /** Exact visual/export writes already compiled through generated source. */
    val preassembledAssetWrites: List<com.supermetroid.editor.rom.RomWriteIntent> = emptyList(),
    /** Exact typed placements used by generated source and managed assets.
     * Addresses are build output, never durable project intent. */
    val segmentPlacements: List<RomSegmentPlacement> = emptyList(),
    val assemblerVersion: String,
    val compilerOutput: List<String>,
    val compilerSymbols: ByteArray = ByteArray(0),
    val expectedFinalParitySha256: String? = null,
    /** Retained only for generated-input parity diagnostics in the prepared build cache. */
    val expectedFinalRomBytes: ByteArray? = null,
    /** Source-built input before GUI room materialization. State source identities
     * must be validated here, never against the already-rewritten selector graph. */
    val roomValidationRomBytes: ByteArray? = null,
    /** Shared predicate/arrival code pool, pinned across this build's generated-input passes. */
    val managedBank8FStart: Int? = null,
    /** Checked headerless compiler-resolved damage-word PCs, never guessed native addresses. */
    val beamDamageLocations: Map<String, Int> = emptyMap(),
    /** Checked headerless word pairs for pending numerical overrides in source builds. */
    val patchDataLocations: Map<String, AsmPatchWordLocations> = emptyMap(),
    /** Checked typed native-data operands for this exact source/project build. */
    val nativePatchLocations: Map<String, List<AsmDataPatchLocation>> = emptyMap(),
    val nativePatchWrites: Map<String, List<AsmDataPatchWrite>> = emptyMap(),
    /** Checked authored code modules replace the entire bundled ROM implementation, even after relocation. */
    val curatedPatchIds: Set<String> = emptySet(),
    /** Same authored build with the curated module gated off; proves hooks/free space were not occupied by other ASM. */
    val curatedBaselineRomBody: ByteArray? = null,
    /** Same authored build with the checked tutorial hook gated off. */
    val checkedHookDemoBaselineRomBody: ByteArray? = null,
    /** Audited disassembly declarations plus managed expanded banks. */
    val verifiedFreeRanges: List<RomVerifiedFreeRange> = emptyList(),
)

internal fun AsmCompiledBuildBase.copyForReuse(): AsmCompiledBuildBase = copy(
    romBytes = romBytes.copyOf(),
    referenceRomBody = referenceRomBody.copyOf(),
    sourceOwnedRanges = sourceOwnedRanges.toList(),
    generatedAssetClaims = generatedAssetClaims.map { it.copy(bytes = it.bytes.copyOf()) },
    generatedRoomClaims = generatedRoomClaims.map { it.copy(bytes = it.bytes.copyOf()) },
    generatedRoomIds = generatedRoomIds.toSet(),
    generatedNewRoomIds = generatedNewRoomIds.toMap(),
    generatedStateOrder = generatedStateOrder.mapValues { it.value.toList() },
    generatedPatchClaims = generatedPatchClaims.map { it.copy(bytes = it.bytes.copyOf()) },
    preassembledAssetWrites = preassembledAssetWrites.map { intent ->
        intent.copy(bytes = intent.bytes.toList(), expectedBefore = intent.expectedBefore?.toList())
    },
    segmentPlacements = segmentPlacements.map { placement ->
        val allocationRequest = placement.allocation.request
        placement.copy(
            request = placement.request.copy(allowedBanks = placement.request.allowedBanks.toList()),
            allocation = placement.allocation.copy(
                request = allocationRequest?.copy(
                    allowedBanks = allocationRequest.allowedBanks.toList(),
                ),
            ),
        )
    },
    compilerOutput = compilerOutput.toList(),
    compilerSymbols = compilerSymbols.copyOf(),
    beamDamageLocations = beamDamageLocations.toMap(),
    patchDataLocations = patchDataLocations.toMap(),
    nativePatchLocations = nativePatchLocations.mapValues { it.value.toList() },
    nativePatchWrites = nativePatchWrites.mapValues { it.value.toList() },
    curatedPatchIds = curatedPatchIds.toSet(),
    curatedBaselineRomBody = curatedBaselineRomBody?.copyOf(),
    checkedHookDemoBaselineRomBody = checkedHookDemoBaselineRomBody?.copyOf(),
    verifiedFreeRanges = verifiedFreeRanges.toList(),
    expectedFinalRomBytes = expectedFinalRomBytes?.copyOf(),
    roomValidationRomBytes = roomValidationRomBytes?.copyOf(),
)

internal class AsmCompilationException(
    message: String,
    val compilerOutput: List<String> = emptyList(),
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

/** Materializes the single reserved include boundary used by project-authored
 * modules. The authored files and their order remain outside main.asm, so a
 * refreshed pinned disassembly never has to merge a generated include edit. */
internal object AsmProjectModuleGateway {
    private const val GENERATED_FILE = "__smedit_project_modules.asm"

    fun enabledModules(sourceRoot: File): List<String> {
        val projectDirectory = File(sourceRoot, "project")
        if (!projectDirectory.isDirectory) return emptyList()
        val orderFile = File(projectDirectory, ASM_PROJECT_MODULE_ORDER_FILE)
        if (!orderFile.isFile) return emptyList()
        val moduleNames = orderFile.readLines().map(String::trim).filter(String::isNotEmpty)
        if (moduleNames.isEmpty()) return emptyList()
        require(moduleNames.distinct().size == moduleNames.size) { "Project ASM module order contains duplicates" }
        moduleNames.forEach { fileName ->
            require(fileName.matches(Regex("[A-Za-z0-9_-]+\\.asm", RegexOption.IGNORE_CASE))) {
                "Unsafe project ASM module name: $fileName"
            }
            require(File(projectDirectory, fileName).isFile) {
                "Project ASM module order references missing $fileName"
            }
        }
        val discovered = projectDirectory.listFiles().orEmpty()
            .filter { it.isFile && it.extension.equals("asm", ignoreCase = true) }
            .map(File::getName)
            .toSet()
        require(discovered == moduleNames.toSet()) { "Project ASM module order does not match the module files" }
        val disabledNames = File(projectDirectory, ASM_PROJECT_MODULE_DISABLED_FILE)
            .takeIf(File::isFile)
            ?.readLines()
            ?.map(String::trim)
            ?.filter(String::isNotEmpty)
            .orEmpty()
        require(disabledNames.distinct().size == disabledNames.size) {
            "Disabled project ASM modules contain duplicates"
        }
        require(disabledNames.all(moduleNames::contains)) {
            "Disabled project ASM modules reference an unknown module"
        }
        return moduleNames.filterNot(disabledNames.toSet()::contains).map { ASM_PROJECT_MODULE_PREFIX + it }
    }

    fun apply(sourceRoot: File, onlyModules: Set<String>? = null): List<String> {
        val projectDirectory = File(sourceRoot, "project")
        if (!projectDirectory.isDirectory) return emptyList()
        val moduleNames = enabledModules(sourceRoot).map { it.removePrefix(ASM_PROJECT_MODULE_PREFIX) }
        val requestedNames = onlyModules?.mapTo(linkedSetOf()) { it.removePrefix(ASM_PROJECT_MODULE_PREFIX) }
        require(requestedNames == null || requestedNames.all(moduleNames::contains)) {
            "Project module audit requested an inactive or unknown module"
        }
        val enabledNames = if (requestedNames == null) moduleNames else moduleNames.filter(requestedNames::contains)
        if (enabledNames.isEmpty()) return emptyList()
        val gateway = File(sourceRoot, GENERATED_FILE)
        require(!gateway.exists()) { "Project source uses reserved SMEDIT file name $GENERATED_FILE" }
        replaceFileText(
            gateway,
            buildString {
                append("; SMEDIT project modules — explicit order\n")
                enabledNames.forEach { append("incsrc \"project/").append(it).append("\"\n") }
            },
        )
        val main = File(sourceRoot, "main.asm")
        val include = "; SMEDIT project module gateway\nincsrc \"$GENERATED_FILE\"\n\n"
        val original = main.readText()
        val marker = "print \"Assembly complete. Total bytes written: \", bytes"
        replaceFileText(
            main,
            if (marker in original) original.replaceFirst(marker, include + marker)
            else original + "\n" + include,
        )
        return enabledNames.map { ASM_PROJECT_MODULE_PREFIX + it }
    }
}

/** Small session-local LRU. Entries are copied at the boundary so no exporter
 * can mutate a cached ROM or generated claim. */
private object AsmCompiledBuildCache {
    private const val MAX_ENTRIES = 6
    private val entries = object : LinkedHashMap<String, AsmCompiledBuildBase>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, AsmCompiledBuildBase>?,
        ): Boolean = size > MAX_ENTRIES
    }

    @Synchronized
    fun get(key: String): AsmCompiledBuildBase? = entries[key]?.copyForReuse()

    @Synchronized
    fun put(key: String, value: AsmCompiledBuildBase) {
        entries[key] = value.copyForReuse()
    }

    @Synchronized
    fun clear() = entries.clear()
}

/** Source analysis is substantially more expensive than Asar for this large
 * disassembly. Cache it for the app session by exact source/data contents; an
 * app update naturally starts with an empty cache and re-runs current rules. */
private object AsmSourceLintCache {
    private const val MAX_ENTRIES = 8
    private val entries = object : LinkedHashMap<String, List<AsmBuildDiagnostic>>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<AsmBuildDiagnostic>>?,
        ): Boolean = size > MAX_ENTRIES
    }

    @Synchronized
    fun get(key: String): List<AsmBuildDiagnostic>? = entries[key]?.toList()

    @Synchronized
    fun put(key: String, value: List<AsmBuildDiagnostic>) {
        entries[key] = value.toList()
    }

    @Synchronized
    fun clear() = entries.clear()
}

private data class AsmCompileTreeTiming(
    val purpose: String,
    val totalNanos: Long,
    val cacheHit: Boolean,
    val cacheNanos: Long,
    val stagingNanos: Long,
    val asarNanos: Long,
    val outputNanos: Long,
    val cleanupNanos: Long,
)

/** Per-build measurements are intentionally emitted with the compiler output:
 * users can copy them from Build Output when a real project is unexpectedly
 * slow. The synchronized boundary also keeps the measurements valid when
 * independent safety audits run concurrently. */
private class AsmBuildTimings {
    private val compileTrees = mutableListOf<AsmCompileTreeTiming>()
    private val phases = mutableListOf<Pair<String, Long>>()

    @Synchronized
    fun record(timing: AsmCompileTreeTiming) {
        compileTrees += timing
    }

    @Synchronized
    fun recordPhase(name: String, nanos: Long) {
        phases += name to nanos
    }

    @Synchronized
    fun report(totalNanos: Long): List<String> {
        val snapshot = compileTrees.toList()
        val cacheHits = snapshot.count(AsmCompileTreeTiming::cacheHit)
        val cache = snapshot.sumOf(AsmCompileTreeTiming::cacheNanos)
        val staging = snapshot.sumOf(AsmCompileTreeTiming::stagingNanos)
        val asar = snapshot.sumOf(AsmCompileTreeTiming::asarNanos)
        val output = snapshot.sumOf(AsmCompileTreeTiming::outputNanos)
        val cleanup = snapshot.sumOf(AsmCompileTreeTiming::cleanupNanos)
        val slowest = snapshot.sortedByDescending(AsmCompileTreeTiming::totalNanos).take(3)
        val phaseSnapshot = phases.toList().sortedByDescending { it.second }
        return listOf(
            "SMEDIT ASM timing: ${formatNanos(totalNanos)} wall; ${snapshot.size} compile variant" +
                "${if (snapshot.size == 1) "" else "s"} ($cacheHits cached, ${snapshot.size - cacheHits} Asar); " +
                "cache ${formatNanos(cache)}; staging ${formatNanos(staging)}; Asar ${formatNanos(asar)}; " +
                "output ${formatNanos(output)}; cleanup ${formatNanos(cleanup)}.",
            "SMEDIT ASM slowest: " + slowest.joinToString("; ") {
                "${it.purpose} ${formatNanos(it.totalNanos)}"
            },
            "SMEDIT ASM phases: " + phaseSnapshot.joinToString("; ") { (name, nanos) ->
                "$name ${formatNanos(nanos)}"
            },
        )
    }

    private fun formatNanos(nanos: Long): String = when {
        nanos < 1_000_000L -> "${nanos / 1_000}us"
        nanos < 1_000_000_000L -> "${nanos / 1_000_000}ms"
        else -> String.format(Locale.ROOT, "%.2fs", nanos / 1_000_000_000.0)
    }
}

/** Builds exact keys from the inputs a compile variant can observe. Project
 * modules are keyed separately from the shared disassembly/data tree so an
 * edit to one module does not invalidate unrelated isolated-module audits. */
private class AsmCompileTreeCacheContext(
    val directory: File,
    private val toolchainIdentity: String,
) {
    private data class CommonTreeInput(val identity: String, val projectDependencies: Set<String>)
    private val commonTreeInputs = ConcurrentHashMap<String, CommonTreeInput>()

    fun key(
        sourceTree: File,
        assetOverrides: Map<String, ByteArray>,
        generatedRoomSource: String,
        generatedPatchSource: String,
        generatedBank8FSource: String,
        generatedManagedAssetSource: String,
        managedHookHelperOverrides: Map<String, Map<String, AsmManagedHookHelperOverride>>,
        muteFastDoors: Boolean,
        muteCheckedHookDemo: Boolean,
        onlyProjectModules: Set<String>?,
        romSize: Int,
        fillByte: Int,
    ): String {
        val canonical = sourceTree.canonicalFile
        val sourceRoot = File(canonical, "src")
        val projectModules = File(sourceRoot, "project").listFiles().orEmpty()
            .filter { it.isFile && it.extension.equals("asm", ignoreCase = true) }
            .associateBy { ASM_PROJECT_MODULE_PREFIX + it.name }
        val common = commonTreeInputs.computeIfAbsent(canonical.path) {
            val excluded = projectModules.keys
            val identity = BuildFingerprint().apply {
                addText(COMPILE_TREE_CACHE_FORMAT)
                addTree("src", sourceRoot, excluded)
                addTree("data", File(canonical, "data"))
            }.finish()
            CommonTreeInput(identity, externalProjectDependencies(sourceRoot, projectModules))
        }
        val requested = onlyProjectModules
            ?: AsmProjectModuleGateway.enabledModules(sourceRoot).toSet()
        val effectiveModules = projectModuleDependencies(
            sourceRoot,
            requested + common.projectDependencies,
            projectModules,
        )
        return BuildFingerprint().apply {
            addText(COMPILE_TREE_CACHE_FORMAT)
            addText(toolchainIdentity)
            addText(common.identity)
            addText("module-mode:${onlyProjectModules?.sorted()?.joinToString() ?: "all"}")
            effectiveModules.forEach { fileId -> addFile(fileId, projectModules.getValue(fileId)) }
            assetOverrides.toSortedMap().forEach { (path, bytes) -> addBytes("asset:$path", bytes) }
            addText("rooms:$generatedRoomSource")
            addText("patches:$generatedPatchSource")
            addText("bank8f:$generatedBank8FSource")
            addText("managed-assets:$generatedManagedAssetSource")
            managedHookHelperOverrides.toSortedMap().forEach { (fileId, overrides) ->
                overrides.toSortedMap().forEach { (label, override) ->
                    addText("hook:$fileId:$label:${override.address}:${override.limitAddress}")
                }
            }
            addText("mute:$muteFastDoors:$muteCheckedHookDemo")
            addText("rom:$romSize:$fillByte")
        }.finish()
    }

    private fun projectModuleDependencies(
        sourceRoot: File,
        requested: Set<String>,
        available: Map<String, File>,
    ): List<String> {
        val included = linkedSetOf<String>()
        val pending = ArrayDeque(requested.sorted())
        while (pending.isNotEmpty()) {
            val fileId = pending.removeFirst()
            if (!included.add(fileId)) continue
            val file = available[fileId] ?: continue
            var uncertainInclude = false
            file.readLines().forEach { line ->
                val code = asmCodeBeforeComment(line)
                if (!Regex("(?i)\\bincsrc\\b").containsMatchIn(code)) return@forEach
                val include = asmSourceInclude(line)
                if (include == null) {
                    uncertainInclude = true
                    return@forEach
                }
                val dependency = resolveProjectDependency(sourceRoot, file, include.path, available)
                if (dependency != null && dependency !in included) pending.addLast(dependency)
            }
            // Dynamic include expressions cannot be dependency-traced safely.
            if (uncertainInclude) available.keys.sorted().filterNot(included::contains).forEach(pending::addLast)
        }
        return included.toList()
    }

    private fun externalProjectDependencies(
        sourceRoot: File,
        available: Map<String, File>,
    ): Set<String> {
        if (available.isEmpty()) return emptySet()
        val moduleFiles = available.values.mapTo(hashSetOf()) { it.canonicalFile }
        val dependencies = linkedSetOf<String>()
        var uncertainInclude = false
        sourceRoot.walkTopDown().filter { file ->
            file.isFile && file.extension.equals("asm", ignoreCase = true) && file.canonicalFile !in moduleFiles
        }.forEach { file ->
            file.useLines { lines -> lines.forEach lineLoop@ { line ->
                val code = asmCodeBeforeComment(line)
                if (!Regex("(?i)\\bincsrc\\b").containsMatchIn(code)) return@lineLoop
                val include = asmSourceInclude(line)
                if (include == null) uncertainInclude = true
                else resolveProjectDependency(sourceRoot, file, include.path, available)?.let(dependencies::add)
            } }
        }
        return if (uncertainInclude) available.keys else dependencies
    }

    private fun resolveProjectDependency(
        sourceRoot: File,
        includingFile: File,
        path: String,
        available: Map<String, File>,
    ): String? {
        val candidates = listOf(File(includingFile.parentFile, path), File(sourceRoot, path))
            .mapNotNull { runCatching { it.canonicalFile }.getOrNull() }
            .toSet()
        return available.entries.firstOrNull { (_, candidate) -> candidate.canonicalFile in candidates }?.key
    }

    companion object {
        private const val COMPILE_TREE_CACHE_FORMAT = "smedit-compile-tree-v1"
    }
}

/** Clean, out-of-tree Asar compiler for a project-owned ASM workspace. */
internal class AsmProjectCompiler(
    private val workspaceRepository: AsmProjectWorkspaceRepository = AsmProjectWorkspaceRepository(),
    private val toolchain: AsmToolchain = AsmToolchain(),
    private val buildArtifacts: AsmBuildArtifactRepository = AsmBuildArtifactRepository(workspaceRepository),
) {
    private data class ResolvedToolchain(
        val executable: File,
        val length: Long,
        val lastModified: Long,
        val version: String,
        val cacheIdentity: String,
    )

    @Volatile
    private var resolvedToolchain: ResolvedToolchain? = null

    fun compile(
        projectFilePath: String,
        loadedRom: ByteArray,
        materialization: AsmAssetMaterialization = AsmAssetMaterialization.EMPTY,
        patchMaterialization: AsmPatchMaterialization = AsmPatchMaterialization.EMPTY,
        roomMaterialization: AsmRoomMaterialization = AsmRoomMaterialization.EMPTY,
        preplannedSegments: List<RomSegmentPlacement> = emptyList(),
        referenceRomBody: ByteArray? = null,
        managedBank8FStart: Int? = null,
        outputRomSize: Int = loadedRom.size - if (loadedRom.size % 0x8000 == 0x200) 0x200 else 0,
        expandedFillByte: Int = 0xFF,
        onProgress: (String) -> Unit = {},
    ): AsmCompiledBuildBase = workspaceRepository.withBaselineUpdateLock(projectFilePath) {
        compileLocked(projectFilePath, loadedRom, materialization, patchMaterialization, roomMaterialization,
            preplannedSegments, referenceRomBody, managedBank8FStart, outputRomSize, expandedFillByte, onProgress)
    }

    private fun compileLocked(
        projectFilePath: String,
        loadedRom: ByteArray,
        materialization: AsmAssetMaterialization,
        patchMaterialization: AsmPatchMaterialization,
        roomMaterialization: AsmRoomMaterialization,
        preplannedSegments: List<RomSegmentPlacement>,
        referenceRomBody: ByteArray?,
        managedBank8FStart: Int?,
        outputRomSize: Int,
        expandedFillByte: Int,
        onProgress: (String) -> Unit,
    ): AsmCompiledBuildBase {
        val buildStarted = System.nanoTime()
        val timings = AsmBuildTimings()
        val loadedHeaderSize = if (loadedRom.size % 0x8000 == 0x200) 0x200 else 0
        val loadedBodySize = loadedRom.size - loadedHeaderSize
        require(outputRomSize in loadedBodySize..RomConstants.EXPANDED_ROM_SIZE && outputRomSize % 0x8000 == 0) {
            "ASM output size must be a bank-aligned ROM body between $loadedBodySize and ${RomConstants.EXPANDED_ROM_SIZE} bytes"
        }
        require(expandedFillByte in 0..0xFF) { "Expanded ROM fill byte must be 0..255" }
        val workspaceStarted = System.nanoTime()
        val workspace = workspaceRepository.loadForBuild(projectFilePath)
            ?: throw AsmCompilationException("Project ASM is enabled, but its local workspace is missing or incomplete")
        timings.recordPhase("workspace synchronization", System.nanoTime() - workspaceStarted)
        val toolchainStarted = System.nanoTime()
        val resolved = resolveToolchain(workspace.workingDirectory, onProgress)
        val asar = resolved.executable
        val version = resolved.version
        val compileCache = AsmCompileTreeCacheContext(
            directory = File(ProjectPaths.asmCacheIn(workspace.root.parentFile), "build/compile-trees"),
            toolchainIdentity = resolved.cacheIdentity,
        )
        timings.recordPhase("toolchain", System.nanoTime() - toolchainStarted)
        val fingerprintStarted = System.nanoTime()
        val cacheKey = buildCacheKey(
            workspace = workspace,
            asar = asar,
            assemblerVersion = version,
            loadedRom = loadedRom,
            materialization = materialization,
            patchMaterialization = patchMaterialization,
            roomMaterialization = roomMaterialization,
            preplannedSegments = preplannedSegments,
            referenceRomBody = referenceRomBody,
            managedBank8FStart = managedBank8FStart,
            outputRomSize = outputRomSize,
            expandedFillByte = expandedFillByte,
        )
        timings.recordPhase("build fingerprint", System.nanoTime() - fingerprintStarted)
        AsmCompiledBuildCache.get(cacheKey)?.let { cached ->
            val cacheTiming = "SMEDIT ASM timing: ${(System.nanoTime() - buildStarted) / 1_000_000}ms wall; " +
                "compiled-base cache hit (0 Asar)."
            val reused = cached.copy(
                compilerOutput = cached.compilerOutput.filterNot { line ->
                    line.startsWith("SMEDIT ASM timing:") || line.startsWith("SMEDIT ASM slowest:") ||
                        line.startsWith("SMEDIT ASM phases:")
                } + cacheTiming,
            )
            val label = if (materialization.isEmpty && patchMaterialization.isEmpty && roomMaterialization.isEmpty) {
                "ASM source unchanged — reusing compiled base…"
            } else {
                "Generated ASM inputs unchanged — reusing compiled base…"
            }
            onProgress(label)
            runCatching {
                buildArtifacts.publishSuccess(
                    projectFilePath = projectFilePath,
                    symbols = reused.compilerSymbols,
                    output = reused.compilerOutput,
                    assemblerVersion = reused.assemblerVersion,
                    generatedRoomSource = roomMaterialization.source,
                )
            }
            return reused
        }
        val lintStarted = System.nanoTime()
        val lintKey = sourceLintCacheKey(workspace)
        val cachedDiagnostics = AsmSourceLintCache.get(lintKey)
        val sourceDiagnostics = cachedDiagnostics ?: AsmSourceLinter.lintTree(
            sourceRoot = File(workspace.workingDirectory, "src"),
            excludedFileIds = workspace.disabledProjectModuleFileIds,
        ).also { AsmSourceLintCache.put(lintKey, it) }
        timings.recordPhase(
            if (cachedDiagnostics == null) "source lint" else "source lint (cached)",
            System.nanoTime() - lintStarted,
        )
        val sourceDiagnosticOutput = sourceDiagnostics.map(AsmSourceLinter::format)
        val sourceErrors = sourceDiagnostics.filter { it.severity == AsmDiagnosticSeverity.ERROR }
        if (sourceErrors.isNotEmpty()) {
            val output = sourceErrors.map(AsmSourceLinter::format)
            runCatching { buildArtifacts.publishFailure(projectFilePath, output, version) }
            throw AsmCompilationException(
                "SMEDIT source validation found ${sourceErrors.size} source error(s)",
                compilerOutput = output,
            )
        }

        val reference: CompiledTree
        val project: CompiledTree
        var predicateStart: Int? = null
        var predicateClaims: List<AsmSourceOwnedRange> = emptyList()
        var predicatePlacement: RomSegmentPlacement? = null
        var curatedBaseline: ByteArray? = null
        var checkedHookDemoBaseline: ByteArray? = null
        var auditedModuleClaims: List<AsmSourceOwnedRange> = emptyList()
        var auditedModuleSegments: List<RomSegmentPlacement> = emptyList()
        var managedAssetPlacements: List<AsmManagedAssetPlacement> = emptyList()
        var managedAssetSource = ""
        var managedHookPlacements: List<RomSegmentPlacement> = emptyList()
        var managedHookOverrides: Map<String, Map<String, AsmManagedHookHelperOverride>> = emptyMap()
        var generatedSourcesForDiagnostics = generatedSourceArtifacts(
            roomMaterialization.source,
            patchMaterialization.source,
            "",
            "",
        )
        val verifiedFreeRanges: List<RomVerifiedFreeRange>
        try {
            val referenceStarted = System.nanoTime()
            reference = if (referenceRomBody == null) {
                onProgress("Compiling immutable ASM snapshot…")
                compileTree(workspace.originalDirectory, asar, purpose = "immutable snapshot", timings = timings,
                    compileCache = compileCache,
                    romSize = outputRomSize, fillByte = expandedFillByte)
            } else {
                require(referenceRomBody.size == outputRomSize) {
                    "Reusable immutable ASM snapshot has ${referenceRomBody.size} bytes; expected $outputRomSize"
                }
                onProgress("Reusing immutable ASM snapshot…")
                CompiledTree(referenceRomBody.copyOf(), emptyList(), ByteArray(0))
            }
            verifiedFreeRanges = AsmVerifiedFreeSpaceCatalog.load(
                originalDirectory = workspace.originalDirectory,
                immutableRomBody = reference.rom,
                originalRomBodySize = loadedBodySize,
                expandedFillByte = expandedFillByte,
            )
            timings.recordPhase("immutable snapshot", System.nanoTime() - referenceStarted)
            val sourcePlanningStarted = System.nanoTime()
            val managedManifest = AsmManagedAssets.validateWorkspace(
                workspace.root,
                workspace.workingDirectory,
            )
            val managedRecords = managedManifest.assets
            val mutedManagedAssets = AsmManagedAssets.mutedSource(managedRecords)
            val enabledModules = AsmProjectModuleGateway.enabledModules(File(workspace.workingDirectory, "src"))
            val managedHookContractsByFile = enabledModules.mapNotNull { fileId ->
                val contracts = try {
                    AsmCheckedHookContract.parseAll(File(workspace.workingDirectory, "src/$fileId").readText())
                        .filter(AsmCheckedHookContract::managed)
                } catch (problem: Exception) {
                    throw AsmCompilationException("$fileId: ${problem.message}")
                }
                contracts.takeIf { it.isNotEmpty() }?.let { fileId to it }
            }.toMap()
            val hasManagedHooks = managedHookContractsByFile.isNotEmpty()
            val sourceText = File(workspace.workingDirectory, "src/$PLM_SOURCE_FILE").takeIf(File::isFile)?.readText().orEmpty()
            val predicates = try {
                (AsmRoomSelectorsSource(sourceText).managedPredicates() + AsmDoorArrivalsSource(sourceText).routines() +
                    AsmGreyDoorPredicates(sourceText).routines()).sortedBy { it.label }
            }
            catch (error: Exception) {
                throw AsmCompilationException("$PLM_SOURCE_FILE: ${error.message}")
            }
            generatedSourcesForDiagnostics = generatedSourceArtifacts(
                roomMaterialization.source,
                patchMaterialization.source,
                AsmManagedBank8FCode.render(predicates, predicateStart),
                mutedManagedAssets,
            )
            if (predicates.isNotEmpty()) {
                predicateStart = managedBank8FStart ?: run {
                    onProgress("Finding verified space for managed bank-8F code…")
                    // Predicate discovery must retain every module's fixed writes,
                    // but a managed helper's authored seed is not placement
                    // authority. Keep those helpers in independent non-$8F probe
                    // banks until the shared registry resolves final placements.
                    val discoveryHookOverrides = managedHookProbeOverrides(
                        managedHookContractsByFile,
                        outputRomSize,
                        excludedBanks = setOf(0x8F),
                    )
                    val authored = compileTree(workspace.workingDirectory, asar,
                        purpose = "bank-8F discovery", timings = timings,
                        compileCache = compileCache,
                        generatedBank8FSource = AsmManagedBank8FCode.render(predicates, null),
                        generatedManagedAssetSource = mutedManagedAssets,
                        managedHookHelperOverrides = discoveryHookOverrides,
                        romSize = outputRomSize, fillByte = expandedFillByte)
                    val sizeProbe = compileTree(
                        sourceTree = workspace.workingDirectory,
                        asar = asar,
                        purpose = "bank-8F size probe",
                        timings = timings,
                        compileCache = compileCache,
                        generatedBank8FSource = AsmManagedBank8FCode.render(predicates, 0x8F8000),
                        generatedManagedAssetSource = mutedManagedAssets,
                        managedHookHelperOverrides = discoveryHookOverrides,
                        romSize = outputRomSize,
                        fillByte = expandedFillByte,
                    )
                    val requiredSize = AsmManagedBank8FCode.measuredSize(predicates, sizeProbe.symbols)
                    AsmManagedBank8FCode.choosePlacement(
                        reference.rom,
                        authored.rom,
                        authored.symbols,
                        predicates,
                        requiredSize,
                        verifiedFreeRanges,
                    ).also { predicatePlacement = it }.allocation.snesAddress
                }
            }
            timings.recordPhase("source planning", System.nanoTime() - sourcePlanningStarted)
            val allocationStarted = System.nanoTime()
            if (managedRecords.isNotEmpty() || hasManagedHooks) {
                val planningKinds = listOfNotNull(
                    managedRecords.takeIf { it.isNotEmpty() }?.let { "${it.size} source asset${if (it.size == 1) "" else "s"}" },
                    "managed checked-hook helpers".takeIf { hasManagedHooks },
                ).joinToString(" and ")
                onProgress("Planning $planningKinds…")
                val allocationBase = compileTree(
                    sourceTree = workspace.workingDirectory,
                    asar = asar,
                    purpose = "allocation baseline",
                    timings = timings,
                    compileCache = compileCache,
                    assetOverrides = materialization.assetOverrides,
                    generatedRoomSource = roomMaterialization.source,
                    generatedPatchSource = patchMaterialization.source,
                    generatedBank8FSource = AsmManagedBank8FCode.render(predicates, predicateStart),
                    generatedManagedAssetSource = mutedManagedAssets,
                    onlyProjectModules = emptySet(),
                    romSize = outputRomSize,
                    fillByte = expandedFillByte,
                )
                val occupied = changedRanges(
                    reference.rom,
                    allocationBase.rom,
                    listOf(SNES_CHECKSUM_RANGE),
                ).map { it.pcOffset until it.pcOffset + it.length }.toMutableList()
                if (predicates.isNotEmpty()) {
                    val labels = AsmWlaSymbolParser.parse(allocationBase.symbols.toString(Charsets.UTF_8)).labels
                    predicates.forEach { routine ->
                        val start = requireNotNull(labels[routine.label]) { "Missing managed code label ${routine.label}" }
                        val end = requireNotNull(labels[routine.label + "_End"]) { "Missing managed code boundary ${routine.label}_End" }
                        val pc = requireNotNull(snesLoRomToPc(start))
                        occupied += pc until pc + end - start
                    }
                }
                val hookInspection = inspectManagedHookHelpers(
                    sourceTree = workspace.workingDirectory,
                    asar = asar,
                    enabledModules = enabledModules,
                    moduleFree = allocationBase,
                    assetOverrides = materialization.assetOverrides,
                    generatedRoomSource = roomMaterialization.source,
                    generatedPatchSource = patchMaterialization.source,
                    generatedBank8FSource = AsmManagedBank8FCode.render(predicates, predicateStart),
                    generatedManagedAssetSource = mutedManagedAssets,
                    romSize = outputRomSize,
                    fillByte = expandedFillByte,
                    timings = timings,
                    compileCache = compileCache,
                )
                occupied += hookInspection.fixedClaims.map { it.pcOffset until it.pcOffset + it.length }
                occupied += materialization.claims.map { it.pcOffset until it.endExclusive }
                occupied += roomMaterialization.claims.map { it.pcOffset until it.endExclusive }
                occupied += patchMaterialization.claims.map { it.pcOffset until it.endExclusive }
                predicatePlacement?.allocation?.let { occupied += it.pcOffset until it.pcOffset + it.size }
                val byBank = verifiedFreeRanges.groupBy(RomVerifiedFreeRange::bank)
                val bankOrder = byBank.keys.sortedWith(
                    compareByDescending<Int> { it >= 0xE0 }
                        .thenByDescending { byBank.getValue(it).maxOf(RomVerifiedFreeRange::length) }
                        .thenBy { it },
                )
                val registry = RomSegmentAllocationRegistry(
                    RomFreeSpaceAllocator(
                        romData = allocationBase.rom.copyOf(),
                        snesToPc = { snesLoRomToPc(it) ?: -1 },
                        pcToSnes = { pcToSnesLoRom(it) ?: -1 },
                        guardBytes = 1,
                        freeFillByteForBank = { bank ->
                            byBank[bank]?.firstOrNull()?.fillByte ?: expandedFillByte
                        },
                        excludedRanges = occupied,
                        verifiedFreeRanges = verifiedFreeRanges,
                    ),
                )
                managedHookPlacements = hookInspection.requests.map { inspected ->
                    val allowed = if (bankOrder.isEmpty()) inspected.request.allowedBanks
                    else bankOrder.filter(inspected.request.allowedBanks::contains)
                    require(allowed.isNotEmpty()) {
                        "${inspected.request.label} has no verified bank permitted by its helper_banks contract"
                    }
                    try {
                        registry.reserve(inspected.request.copy(allowedBanks = allowed))
                    } catch (problem: Exception) {
                        throw AsmCompilationException(problem.message ?: "Managed checked-hook helper could not be placed", cause = problem)
                    }
                }
                managedHookOverrides = managedHookPlacements.groupBy { placement ->
                    hookInspection.requests.single { it.request.id == placement.request.id }.fileId
                }.mapValues { (_, placements) -> placements.associate { placement ->
                    val inspected = hookInspection.requests.single { it.request.id == placement.request.id }
                    inspected.helperLabel to AsmManagedHookHelperOverride(
                        placement.allocation.snesAddress,
                        placement.allocation.snesAddress + placement.allocation.size,
                    )
                } }
                managedAssetPlacements = try {
                    AsmManagedAssets.planWithRegistry(managedRecords, workspace.root, registry, bankOrder)
                } catch (problem: Exception) {
                    throw AsmCompilationException(problem.message ?: "Managed ASM assets could not be placed", cause = problem)
                }
                managedAssetSource = AsmManagedAssets.source(managedAssetPlacements)
                generatedSourcesForDiagnostics = generatedSourceArtifacts(
                    roomMaterialization.source,
                    patchMaterialization.source,
                    AsmManagedBank8FCode.render(predicates, predicateStart),
                    managedAssetSource,
                )
            }
            timings.recordPhase("asset and hook allocation", System.nanoTime() - allocationStarted)
            val projectCompileStarted = System.nanoTime()
            onProgress("Compiling project ASM source…")
            project = compileTree(
                sourceTree = workspace.workingDirectory,
                asar = asar,
                purpose = "project source",
                timings = timings,
                compileCache = compileCache,
                assetOverrides = materialization.assetOverrides,
                generatedRoomSource = roomMaterialization.source,
                generatedPatchSource = patchMaterialization.source,
                generatedBank8FSource = AsmManagedBank8FCode.render(predicates, predicateStart),
                generatedManagedAssetSource = managedAssetSource,
                managedHookHelperOverrides = managedHookOverrides,
                romSize = outputRomSize,
                fillByte = expandedFillByte,
            )
            if (predicateStart != null) {
                predicateClaims = AsmManagedBank8FCode.claims(
                    predicates, predicateStart, reference.rom, project.rom, project.symbols,
                )
                val totalSize = predicateClaims.sumOf(AsmSourceOwnedRange::length)
                val placement = predicatePlacement
                if (placement == null) {
                    val request = com.supermetroid.editor.rom.RomSegmentRequest(
                        id = "asm-managed-code:room-bank8f",
                        owner = "asm-managed-code:room-bank8f",
                        kind = com.supermetroid.editor.rom.RomSegmentKind.MANAGED_CODE,
                        label = "Managed room predicates and door arrivals",
                        size = totalSize,
                        allowedBanks = listOf(0x8F),
                        constraint = "Native room-state and door pointers are 16-bit bank-\$8F addresses",
                    )
                    val pc = requireNotNull(snesLoRomToPc(predicateStart))
                    val range = verifiedFreeRanges.singleOrNull { verified ->
                        verified.bank == 0x8F && pc >= verified.pcStart && pc + totalSize <= verified.pcEndExclusive
                    }
                    require(verifiedFreeRanges.isEmpty() || range != null) {
                        "Managed bank-8F code is outside verified free space"
                    }
                    val allocation = com.supermetroid.editor.rom.RomAllocation(
                        bank = 0x8F,
                        pcOffset = pc,
                        snesAddress = predicateStart,
                        size = totalSize,
                        label = request.label,
                        fillByte = range?.fillByte ?: (reference.rom[pc].toInt() and 0xFF),
                        request = request,
                    )
                    predicatePlacement = RomSegmentPlacement(request, allocation)
                } else {
                    require(placement.allocation.size == totalSize) {
                        "Managed bank-8F code size changed between its size probe and final compile"
                    }
                }
                val generatedClaims = materialization.claims.map { it.pcOffset until it.endExclusive } +
                    roomMaterialization.claims.map { it.pcOffset until it.endExclusive } +
                    patchMaterialization.claims.map { it.pcOffset until it.endExclusive } +
                    managedAssetPlacements.map { it.allocation.pcOffset until it.allocation.pcOffset + it.allocation.size }
                if (predicateClaims.any { claim -> generatedClaims.any { range ->
                    claim.pcOffset <= range.last && range.first < claim.pcOffset + claim.length
                } }) throw AsmCompilationException(
                    "Generated room/assets/patches overlap managed bank-8F code; no ROM was produced.",
                )
            }
            timings.recordPhase("project compile", System.nanoTime() - projectCompileStarted)
            val moduleAuditStarted = System.nanoTime()
            if (enabledModules.isNotEmpty()) {
                onProgress("Auditing ${enabledModules.size} Project Module${if (enabledModules.size == 1) "" else "s"} for ROM collisions…")
                val audit = auditProjectModules(
                    sourceTree = workspace.workingDirectory,
                    asar = asar,
                    enabledModules = enabledModules,
                    assetOverrides = materialization.assetOverrides,
                    generatedRoomSource = roomMaterialization.source,
                    generatedPatchSource = patchMaterialization.source,
                    generatedBank8FSource = AsmManagedBank8FCode.render(predicates, predicateStart),
                    generatedManagedAssetSource = managedAssetSource,
                    managedHookHelperOverrides = managedHookOverrides,
                    immutableRom = reference.rom,
                    verifiedFreeRanges = verifiedFreeRanges,
                    romSize = outputRomSize,
                    fillByte = expandedFillByte,
                    timings = timings,
                    compileCache = compileCache,
                )
                val moduleFree = audit.moduleFree
                val auditedModules = audit.modules
                auditedModuleClaims = auditedModules.flatMap(AsmAuditedModuleOutput::claims)
                auditedModuleSegments = auditedModules.flatMap(AsmAuditedModuleOutput::segmentPlacements)
                AsmProjectModuleAuditor.requireNoCollisions(auditedModuleClaims)
                val generated = materialization.claims.map { (it.pcOffset until it.endExclusive) to "asset ${it.label}" } +
                    roomMaterialization.claims.map { (it.pcOffset until it.endExclusive) to "room data ${it.label}" } +
                    patchMaterialization.claims.map { (it.pcOffset until it.endExclusive) to "patch ${it.label}" } +
                    managedAssetPlacements.map { (it.allocation.pcOffset until it.allocation.pcOffset + it.allocation.size) to
                        "managed asset ${it.record.sourceLabel}" } +
                    predicateClaims.map { (it.pcOffset until it.pcOffset + it.length) to "managed bank-8F code" }
                AsmProjectModuleAuditor.requireNoGeneratedCollisions(auditedModuleClaims, generated)
                AsmProjectModuleAuditor.requireNoProjectSourceCollisions(
                    auditedModuleClaims.filterNot { claim ->
                        claim.sourceFileId == AsmFastDoorsModule.FILE &&
                            File(workspace.workingDirectory, "src/${AsmFastDoorsModule.FILE}").let { file ->
                                file.isFile && AsmFastDoorsModule.hasGate(file.readText()) &&
                                    AsmFastDoorsModule.enabled(file.readText())
                            }
                    },
                    reference.rom,
                    moduleFree.rom,
                )
                AsmProjectModuleAuditor.requireDeterministicComposition(moduleFree.rom, project.rom, auditedModules)
            }
            timings.recordPhase("module audits", System.nanoTime() - moduleAuditStarted)
            val specialBaselinesStarted = System.nanoTime()
            val fastDoors = File(workspace.workingDirectory, "src/${AsmFastDoorsModule.FILE}")
            if (fastDoors.isFile && AsmFastDoorsModule.hasGate(fastDoors.readText()) && AsmFastDoorsModule.enabled(fastDoors.readText()) &&
                AsmFastDoorsModule.FILE !in workspace.disabledProjectModuleFileIds) {
                onProgress("Checking Fast Doors hooks and free space against the rest of the authored source…")
                curatedBaseline = compileTree(workspace.workingDirectory, asar,
                    purpose = "Fast Doors baseline", timings = timings,
                    compileCache = compileCache,
                    assetOverrides = materialization.assetOverrides, generatedRoomSource = roomMaterialization.source,
                    generatedPatchSource = patchMaterialization.source,
                    generatedBank8FSource = AsmManagedBank8FCode.render(predicates, predicateStart),
                    generatedManagedAssetSource = managedAssetSource,
                    managedHookHelperOverrides = managedHookOverrides,
                    muteFastDoors = true, romSize = outputRomSize, fillByte = expandedFillByte).rom
            }
            if (AsmCheckedHookDemo.active(workspace)) {
                onProgress("Checking the hook demo against native code and other authored modules…")
                checkedHookDemoBaseline = compileTree(
                    sourceTree = workspace.workingDirectory,
                    asar = asar,
                    purpose = "checked-hook demo baseline",
                    timings = timings,
                    compileCache = compileCache,
                    assetOverrides = materialization.assetOverrides,
                    generatedRoomSource = roomMaterialization.source,
                    generatedPatchSource = patchMaterialization.source,
                    generatedBank8FSource = AsmManagedBank8FCode.render(predicates, predicateStart),
                    generatedManagedAssetSource = managedAssetSource,
                    managedHookHelperOverrides = managedHookOverrides,
                    muteCheckedHookDemo = true,
                    romSize = outputRomSize,
                    fillByte = expandedFillByte,
                ).rom
            }
            timings.recordPhase("special baselines", System.nanoTime() - specialBaselinesStarted)
        } catch (problem: AsmCompilationException) {
            val timingReport = timings.report(System.nanoTime() - buildStarted)
            val timedOutput = (problem.compilerOutput.ifEmpty { listOfNotNull(problem.message) } + timingReport).distinct()
            onProgress(timingReport.first())
            runCatching {
                buildArtifacts.publishFailure(
                    projectFilePath = projectFilePath,
                    output = timedOutput,
                    assemblerVersion = version,
                    generatedSources = generatedSourcesForDiagnostics,
                )
            }
            throw AsmCompilationException(problem.message ?: "ASM compilation failed", timedOutput, problem)
        }
        val outputValidationStarted = System.nanoTime()
        if (reference.rom.size != project.rom.size) {
            throw AsmCompilationException(
                "Project ASM produced ${project.rom.size} bytes; the immutable snapshot produced ${reference.rom.size}"
            )
        }

        val headerSize = loadedHeaderSize
        val expectedBodySize = outputRomSize
        if (project.rom.size != expectedBodySize) {
            throw AsmCompilationException(
                "ASM produced ${project.rom.size} bytes, but the loaded ROM body is $expectedBodySize bytes"
            )
        }
        materialization.claims.forEach { claim ->
            validateCompiledClaim(project.rom, claim.pcOffset, claim.bytes, "source asset ${claim.assetPath}")
        }
        val managedAssetClaims = managedAssetPlacements.map(AsmManagedAssetPlacement::claim)
        managedAssetClaims.forEach { claim ->
            validateCompiledClaim(project.rom, claim.pcOffset, claim.bytes, "managed source asset ${claim.assetPath}")
        }
        if (managedAssetPlacements.isNotEmpty()) {
            val compiledSymbols = AsmWlaSymbolParser.parse(project.symbols.toString(Charsets.UTF_8))
            val labels = compiledSymbols.labels
            managedAssetPlacements.forEach { placement ->
                val record = placement.record
                val start = labels[record.sourceLabel]
                val end = labels[record.endLabel]
                require(start == placement.allocation.snesAddress &&
                    end == placement.allocation.snesAddress + placement.allocation.size) {
                    "Managed ASM asset ${record.sourceLabel} moved outside its checked allocation"
                }
            }
            AsmManagedAssets.validatePointerBindings(
                placements = managedAssetPlacements,
                workingDirectory = workspace.workingDirectory,
                compiledRom = project.rom,
                symbols = compiledSymbols,
            )
        }
        patchMaterialization.claims.forEach { claim ->
            validateCompiledClaim(project.rom, claim.pcOffset, claim.bytes, "patch ${claim.owner}/${claim.label}")
        }
        roomMaterialization.claims.forEach { claim ->
            validateCompiledClaim(project.rom, claim.pcOffset, claim.bytes, "room graph ${claim.label}")
        }
        val generatedSegmentClaims = roomMaterialization.claims.map {
            Triple(it.owner, it.pcOffset, it.endExclusive)
        } + patchMaterialization.claims.map {
            Triple(it.owner, it.pcOffset, it.endExclusive)
        }
        preplannedSegments.forEach { placement ->
            val request = placement.request
            val allocation = placement.allocation
            require(pcToSnesLoRom(allocation.pcOffset) == allocation.snesAddress) {
                "${request.id} has inconsistent PC/SNES placement"
            }
            require(verifiedFreeRanges.isEmpty() || verifiedFreeRanges.any { range ->
                range.bank == allocation.bank && allocation.pcOffset >= range.pcStart &&
                    allocation.pcOffset + allocation.size <= range.pcEndExclusive
            }) { "${request.id} is outside the compiler's verified free-space catalog" }
            require((allocation.pcOffset until allocation.pcOffset + allocation.size).all { pc ->
                generatedSegmentClaims.any { (owner, start, endExclusive) ->
                    owner == request.owner && pc in start until endExclusive
                }
            }) { "${request.id} is not completely owned by its generated ASM transaction" }
        }
        val output = if (headerSize == 0) {
            project.rom
        } else {
            loadedRom.copyOfRange(0, headerSize) + project.rom
        }
        timings.recordPhase("output validation", System.nanoTime() - outputValidationStarted)
        val timingReport = timings.report(System.nanoTime() - buildStarted)
        onProgress(timingReport.first())
        val compiled = AsmCompiledBuildBase(
            romBytes = output,
            referenceRomBody = reference.rom,
            // Expansion changes Asar's derived internal checksum inside the
            // first 3 MiB. Artifact compatibility identifies the immutable
            // loaded ROM, not that generated checksum-bearing build product.
            referenceRomSha256 = sha256(loadedRom.copyOfRange(loadedHeaderSize, loadedRom.size)),
            // The internal-header checksum/complement are Asar build metadata,
            // not authored source. Downstream SMEDIT writes may legitimately
            // replace them (community sprite IPS files commonly do), so keep
            // them out of source ownership.
            sourceOwnedRanges = AsmProjectModuleAuditor.mergeOwnership(attributeSourceFiles(
                ranges = changedRanges(
                    reference.rom,
                    project.rom,
                    listOf(SNES_CHECKSUM_RANGE) +
                        predicateClaims.map { it.pcOffset until it.pcOffset + it.length } +
                        materialization.claims.map { it.pcOffset until it.endExclusive } +
                        managedAssetClaims.map { it.pcOffset until it.endExclusive } +
                        roomMaterialization.claims.map { it.pcOffset until it.endExclusive } +
                        patchMaterialization.claims.map { it.pcOffset until it.endExclusive } +
                        (managedHookPlacements + auditedModuleSegments).map { placement ->
                            placement.allocation.pcOffset until
                                placement.allocation.pcOffset + placement.allocation.size
                        },
                ),
                symbols = project.symbols,
            ), auditedModuleClaims.filterNot { claim -> auditedModuleSegments.any { placement ->
                claim.pcOffset >= placement.allocation.pcOffset &&
                    claim.pcOffset + claim.length <= placement.allocation.pcOffset + placement.allocation.size
            } }),
            generatedAssetClaims = materialization.claims + managedAssetClaims,
            generatedRoomClaims = roomMaterialization.claims,
            generatedRoomIds = roomMaterialization.roomIds,
            generatedNewRoomIds = roomMaterialization.newRoomIds,
            generatedRoomSource = roomMaterialization.source,
            generatedPatchClaims = patchMaterialization.claims,
            preassembledAssetWrites = materialization.preassembledWrites,
            segmentPlacements = (preplannedSegments + managedAssetPlacements.map {
                RomSegmentPlacement(requireNotNull(it.allocation.request), it.allocation)
            } + listOfNotNull(predicatePlacement) + managedHookPlacements + auditedModuleSegments.filter { audited ->
                managedHookPlacements.none { it.request.id == audited.request.id }
            }).also { placements ->
                require(placements.map { it.request.id }.distinct().size == placements.size) {
                    "Compiled ROM segment IDs must be unique"
                }
                require(placements.indices.all { first -> placements.indices.drop(first + 1).none { second ->
                    val a = placements[first].allocation
                    val b = placements[second].allocation
                    a.pcOffset < b.pcOffset + b.size && b.pcOffset < a.pcOffset + a.size
                } }) { "Compiled ROM segment placements overlap" }
            },
            assemblerVersion = version.lineSequence().firstOrNull().orEmpty(),
            compilerOutput = (sourceDiagnosticOutput + reference.output + project.output + timingReport).distinct(),
            compilerSymbols = project.symbols,
            managedBank8FStart = predicateStart,
            curatedBaselineRomBody = curatedBaseline,
            checkedHookDemoBaselineRomBody = checkedHookDemoBaseline,
            verifiedFreeRanges = verifiedFreeRanges,
        )
        val protected = if (checkedHookDemoBaseline != null) {
            AsmCheckedHookDemo.protect(workspace, compiled)
        } else {
            compiled
        }
        runCatching {
            buildArtifacts.publishSuccess(
                projectFilePath = projectFilePath,
                symbols = protected.compilerSymbols,
                output = protected.compilerOutput,
                assemblerVersion = version,
                generatedRoomSource = roomMaterialization.source,
                generatedSources = generatedSourcesForDiagnostics,
            )
        }
        AsmCompiledBuildCache.put(cacheKey, protected)
        return protected
    }

    /** Exact fingerprint used by the higher-level prepared-base cache. */
    fun sourceInputsFingerprint(
        projectFilePath: String,
        loadedRom: ByteArray,
        outputRomSize: Int = loadedRom.size - if (loadedRom.size % 0x8000 == 0x200) 0x200 else 0,
        expandedFillByte: Int = 0xFF,
        onProgress: (String) -> Unit = {},
    ): String {
        val workspace = workspaceRepository.loadForBuild(projectFilePath)
            ?: throw AsmCompilationException("Project ASM is enabled, but its local workspace is missing or incomplete")
        val resolved = resolveToolchain(workspace.workingDirectory, onProgress)
        return buildCacheKey(
            workspace = workspace,
            asar = resolved.executable,
            assemblerVersion = resolved.version,
            loadedRom = loadedRom,
            materialization = AsmAssetMaterialization.EMPTY,
            patchMaterialization = AsmPatchMaterialization.EMPTY,
            roomMaterialization = AsmRoomMaterialization.EMPTY,
            preplannedSegments = emptyList(),
            referenceRomBody = null,
            managedBank8FStart = null,
            outputRomSize = outputRomSize,
            expandedFillByte = expandedFillByte,
        )
    }

    @Synchronized
    private fun resolveToolchain(referenceRoot: File, onProgress: (String) -> Unit): ResolvedToolchain {
        resolvedToolchain?.takeIf { cached ->
            cached.executable.isFile &&
                cached.executable.length() == cached.length &&
                cached.executable.lastModified() == cached.lastModified
        }?.let { return it }
        val executable = toolchain.resolve(referenceRoot, onProgress)
        return ResolvedToolchain(
            executable = executable,
            length = executable.length(),
            lastModified = executable.lastModified(),
            version = toolchain.version(executable),
            cacheIdentity = sha256(executable.readBytes()),
        ).also { resolvedToolchain = it }
    }

    private fun buildCacheKey(
        workspace: AsmProjectBuildWorkspace,
        asar: File,
        assemblerVersion: String,
        loadedRom: ByteArray,
        materialization: AsmAssetMaterialization,
        patchMaterialization: AsmPatchMaterialization,
        roomMaterialization: AsmRoomMaterialization,
        preplannedSegments: List<RomSegmentPlacement>,
        referenceRomBody: ByteArray?,
        managedBank8FStart: Int?,
        outputRomSize: Int,
        expandedFillByte: Int,
    ): String {
        val fingerprint = BuildFingerprint()
        fingerprint.addText(CACHE_FORMAT_VERSION)
        fingerprint.addText("source-baseline:${workspace.baselineId}")
        fingerprint.addText("managed-bank8f-start:$managedBank8FStart")
        fingerprint.addText("output-rom:$outputRomSize:$expandedFillByte")
        fingerprint.addText(assemblerVersion)
        fingerprint.addFile("asar", asar)
        fingerprint.addBytes("loaded-rom", loadedRom)
        if (referenceRomBody == null) {
            fingerprint.addTree("reference-src", File(workspace.originalDirectory, "src"))
            fingerprint.addTree("reference-data", File(workspace.originalDirectory, "data"))
        } else {
            fingerprint.addBytes("reference-rom", referenceRomBody)
        }
        fingerprint.addTree(
            label = "project-src",
            root = File(workspace.workingDirectory, "src"),
            excludedRelativePaths = workspace.disabledProjectModuleFileIds,
        )
        fingerprint.addTree("project-data", File(workspace.workingDirectory, "data"))
        fingerprint.addText("managed-assets:${AsmManagedAssets.encode(AsmManagedAssets.load(workspace.root))}")
        preplannedSegments.sortedBy { it.request.id }.forEach { placement ->
            val request = placement.request
            val allocation = placement.allocation
            fingerprint.addText(
                "segment:${request.id}:${request.owner}:${request.kind}:${request.size}:${request.alignment}:" +
                    "${request.allowedBanks.joinToString()}:${request.constraint}:${allocation.pcOffset}:${allocation.snesAddress}",
            )
        }
        materialization.assetOverrides.toSortedMap().forEach { (path, bytes) ->
            fingerprint.addBytes("asset:$path", bytes)
        }
        materialization.claims
            .sortedWith(compareBy({ it.pcOffset }, { it.assetPath }, { it.owner }, { it.label }))
            .forEach { claim ->
                fingerprint.addText("asset-claim:${claim.owner}:${claim.label}:${claim.assetPath}:${claim.pcOffset}")
                fingerprint.addBytes("asset-claim-bytes", claim.bytes)
            }
        fingerprint.addText("generated-room-source:${roomMaterialization.source}")
        roomMaterialization.claims
            .sortedWith(compareBy({ it.pcOffset }, { it.owner }, { it.label }))
            .forEach { claim ->
                fingerprint.addText("room-claim:${claim.owner}:${claim.label}:${claim.pcOffset}")
                fingerprint.addBytes("room-claim-bytes", claim.bytes)
            }
        roomMaterialization.roomIds.sorted().forEach { fingerprint.addText("room-id:$it") }
        fingerprint.addText("generated-patch-source:${patchMaterialization.source}")
        patchMaterialization.claims
            .sortedWith(compareBy({ it.pcOffset }, { it.owner }, { it.label }))
            .forEach { claim ->
                fingerprint.addText("patch-claim:${claim.owner}:${claim.label}:${claim.pcOffset}")
                fingerprint.addBytes("patch-claim-bytes", claim.bytes)
            }
        return fingerprint.finish()
    }

    private fun sourceLintCacheKey(workspace: AsmProjectBuildWorkspace): String = BuildFingerprint().apply {
        addText("smedit-source-lint-session-v1")
        workspace.disabledProjectModuleFileIds.sorted().forEach { addText("excluded:$it") }
        addTree("source", File(workspace.workingDirectory, "src"))
        addTree("data", File(workspace.workingDirectory, "data"))
    }.finish()

    private data class ProjectModuleAudit(
        val moduleFree: CompiledTree,
        val modules: List<AsmAuditedModuleOutput>,
    )

    private data class ManagedHookRequest(
        val fileId: String,
        val helperLabel: String,
        val request: RomSegmentRequest,
    )

    private data class ManagedHookInspection(
        val requests: List<ManagedHookRequest>,
        val fixedClaims: List<AsmSourceOwnedRange>,
    )

    private fun <T, R> parallelMapOrdered(
        values: List<T>,
        threadName: String,
        transform: (T) -> R,
    ): List<R> {
        val workerCount = minOf(values.size, 4, maxOf(1, Runtime.getRuntime().availableProcessors() - 1))
        if (workerCount <= 1) return values.map(transform)
        val executor = Executors.newFixedThreadPool(workerCount) { runnable ->
            Thread(runnable, threadName).apply { isDaemon = true }
        }
        return try {
            val futures = values.map { value -> executor.submit<R> { transform(value) } }
            futures.map { future ->
                try {
                    future.get()
                } catch (problem: ExecutionException) {
                    when (val cause = problem.cause ?: problem) {
                        is RuntimeException -> throw cause
                        is Error -> throw cause
                        else -> throw AsmCompilationException(cause.message ?: "Parallel ASM validation failed")
                    }
                }
            }
        } finally {
            executor.shutdownNow()
        }
    }

    /** Temporary compile-only locations used only to measure semantic helper
     * bodies. Each helper gets a whole independent LoROM bank envelope so one
     * helper's growth cannot move or overwrite another during discovery. */
    private fun managedHookProbeOverrides(
        contractsByFile: Map<String, List<AsmCheckedHookContract>>,
        romSize: Int,
        excludedBanks: Set<Int> = emptySet(),
    ): Map<String, Map<String, AsmManagedHookHelperOverride>> {
        if (contractsByFile.isEmpty()) return emptyMap()
        val contracts = contractsByFile.values.flatten()
        val unavailableBanks = excludedBanks + contracts.map { it.hookAddress ushr 16 and 0xFF }
        val probeBanks = (0 until romSize / 0x8000)
            .map { 0x80 + it }
            .asReversed()
            .filterNot(unavailableBanks::contains)
        require(contracts.size <= probeBanks.size) {
            "${contracts.size} managed checked-hook helpers need independent size probes, but only " +
                "${probeBanks.size} LoROM banks are available"
        }
        var bankIndex = 0
        return contractsByFile.mapValues { (_, fileContracts) ->
            fileContracts.associate { contract ->
                val address = probeBanks[bankIndex++] shl 16 or 0x8000
                contract.helperLabel to AsmManagedHookHelperOverride(address, address + 0x7FFF)
            }
        }
    }

    private fun inspectManagedHookHelpers(
        sourceTree: File,
        asar: File,
        enabledModules: List<String>,
        moduleFree: CompiledTree,
        assetOverrides: Map<String, ByteArray>,
        generatedRoomSource: String,
        generatedPatchSource: String,
        generatedBank8FSource: String,
        generatedManagedAssetSource: String,
        romSize: Int,
        fillByte: Int,
        timings: AsmBuildTimings,
        compileCache: AsmCompileTreeCacheContext,
    ): ManagedHookInspection {
        fun inspect(fileId: String): ManagedHookInspection {
            val requests = mutableListOf<ManagedHookRequest>()
            val fixedClaims = mutableListOf<AsmSourceOwnedRange>()
            val text = File(sourceTree, "src/$fileId").readText()
            val contracts = try {
                AsmCheckedHookContract.parseAll(text)
            } catch (problem: Exception) {
                throw AsmCompilationException("$fileId: ${problem.message}")
            }
            val managed = contracts.filter(AsmCheckedHookContract::managed)
            val probeOverrides = managedHookProbeOverrides(mapOf(fileId to managed), romSize)[fileId].orEmpty()
            val isolated = try {
                compileTree(
                    sourceTree = sourceTree,
                    asar = asar,
                    purpose = "managed-hook probe $fileId",
                    timings = timings,
                    compileCache = compileCache,
                    assetOverrides = assetOverrides,
                    generatedRoomSource = generatedRoomSource,
                    generatedPatchSource = generatedPatchSource,
                    generatedBank8FSource = generatedBank8FSource,
                    generatedManagedAssetSource = generatedManagedAssetSource,
                    managedHookHelperOverrides = if (probeOverrides.isEmpty()) emptyMap()
                        else mapOf(fileId to probeOverrides),
                    onlyProjectModules = setOf(fileId),
                    romSize = romSize,
                    fillByte = fillByte,
                )
            } catch (problem: AsmCompilationException) {
                throw AsmCompilationException(
                    "$fileId cannot be size-probed independently. ${problem.message}",
                    problem.compilerOutput,
                )
            }
            val labels = AsmWlaSymbolParser.parse(isolated.symbols.toString(Charsets.UTF_8)).labels
            val helperRanges = managed.map { contract ->
                val start = requireNotNull(labels[contract.helperLabel]) { "$fileId: missing ${contract.helperLabel}" }
                val end = requireNotNull(labels[contract.helperEndLabel]) { "$fileId: missing ${contract.helperEndLabel}" }
                require(end > start && end - start <= 0x7FFF) {
                    "$fileId: ${contract.helperLabel} exceeds the single-bank managed-helper limit"
                }
                val pc = requireNotNull(snesLoRomToPc(start))
                val owner = "asm-module:${fileId.removePrefix(ASM_PROJECT_MODULE_PREFIX).removeSuffix(".asm")}"
                val request = RomSegmentRequest(
                    id = "checked-hook-helper:$fileId:${contract.helperLabel}",
                    owner = owner,
                    kind = RomSegmentKind.HOOK_HELPER,
                    label = "Checked-hook helper · ${contract.helperLabel}",
                    size = end - start,
                    alignment = contract.helperAlignment,
                    allowedBanks = contract.managedBanks,
                    constraint = "The native JML detour and exact continuation bind this helper symbolically",
                )
                requests += ManagedHookRequest(fileId, contract.helperLabel, request)
                pc until pc + request.size
            }
            AsmProjectModuleAuditor.claims(fileId, moduleFree.rom, isolated.rom).forEach { claim ->
                var pieces = listOf(claim.pcOffset until claim.pcOffset + claim.length)
                helperRanges.forEach { helper ->
                    pieces = pieces.flatMap { piece ->
                        val start = maxOf(piece.first, helper.first)
                        val end = minOf(piece.last + 1, helper.last + 1)
                        if (start >= end) listOf(piece) else listOfNotNull(
                            (piece.first until start).takeIf { !it.isEmpty() },
                            (end until piece.last + 1).takeIf { !it.isEmpty() },
                        )
                    }
                }
                fixedClaims += pieces.map { piece -> AsmSourceOwnedRange(piece.first, piece.count(), fileId) }
            }
            return ManagedHookInspection(requests, fixedClaims)
        }
        val inspections = parallelMapOrdered(enabledModules, "smedit-asm-hook-probe", ::inspect)
        val requests = inspections.flatMap(ManagedHookInspection::requests)
        val fixedClaims = inspections.flatMap(ManagedHookInspection::fixedClaims)
        require(requests.map { it.request.id }.distinct().size == requests.size) {
            "Managed checked-hook helper identities must be unique"
        }
        return ManagedHookInspection(requests, fixedClaims)
    }

    private fun auditProjectModules(
        sourceTree: File,
        asar: File,
        enabledModules: List<String>,
        assetOverrides: Map<String, ByteArray>,
        generatedRoomSource: String,
        generatedPatchSource: String,
        generatedBank8FSource: String,
        generatedManagedAssetSource: String,
        managedHookHelperOverrides: Map<String, Map<String, AsmManagedHookHelperOverride>>,
        immutableRom: ByteArray,
        verifiedFreeRanges: List<RomVerifiedFreeRange>,
        romSize: Int,
        fillByte: Int,
        timings: AsmBuildTimings,
        compileCache: AsmCompileTreeCacheContext,
    ): ProjectModuleAudit {
        val moduleFree = compileTree(
            sourceTree = sourceTree,
            asar = asar,
            purpose = "module-free audit",
            timings = timings,
            compileCache = compileCache,
            assetOverrides = assetOverrides,
            generatedRoomSource = generatedRoomSource,
            generatedPatchSource = generatedPatchSource,
            generatedBank8FSource = generatedBank8FSource,
            generatedManagedAssetSource = generatedManagedAssetSource,
            managedHookHelperOverrides = managedHookHelperOverrides,
            onlyProjectModules = emptySet(),
            romSize = romSize,
            fillByte = fillByte,
        )
        fun audit(fileId: String): AsmAuditedModuleOutput {
            val isolated = try {
                compileTree(
                    sourceTree = sourceTree,
                    asar = asar,
                    purpose = "module audit $fileId",
                    timings = timings,
                    compileCache = compileCache,
                    assetOverrides = assetOverrides,
                    generatedRoomSource = generatedRoomSource,
                    generatedPatchSource = generatedPatchSource,
                    generatedBank8FSource = generatedBank8FSource,
                    generatedManagedAssetSource = generatedManagedAssetSource,
                    managedHookHelperOverrides = managedHookHelperOverrides,
                    onlyProjectModules = setOf(fileId),
                    romSize = romSize,
                    fillByte = fillByte,
                )
            } catch (problem: AsmCompilationException) {
                throw AsmCompilationException(
                    "$fileId cannot be audited independently. Keep shared code in an incsrc file or make dependencies explicit inside the module. ${problem.message}",
                    problem.compilerOutput,
                )
            }
            val changedClaims = AsmProjectModuleAuditor.claims(fileId, moduleFree.rom, isolated.rom)
            val moduleSource = File(sourceTree, "src/$fileId").readText()
            val contracts = try {
                AsmCheckedHookContract.parseAll(moduleSource)
            } catch (problem: Exception) {
                throw AsmCompilationException("$fileId: ${problem.message}")
            }
            val validatedClaims = try {
                AsmCheckedHookValidator.validate(
                    fileId = fileId,
                    contracts = contracts,
                    immutable = immutableRom,
                    moduleFree = moduleFree.rom,
                    isolated = isolated.rom,
                    symbolsBytes = isolated.symbols,
                    verifiedFreeRanges = verifiedFreeRanges,
                    changedClaims = changedClaims,
                )
            } catch (problem: Exception) {
                throw AsmCompilationException(problem.message ?: "$fileId failed checked-hook validation")
            }
            val segmentPlacements = try {
                AsmCheckedHookValidator.segmentPlacements(fileId, contracts, isolated.symbols, verifiedFreeRanges)
            } catch (problem: Exception) {
                throw AsmCompilationException(problem.message ?: "$fileId failed checked-hook segment planning")
            }
            return AsmProjectModuleAuditor.capture(fileId, validatedClaims, isolated.rom, segmentPlacements)
        }
        val modules = parallelMapOrdered(enabledModules, "smedit-asm-audit", ::audit)
        return ProjectModuleAudit(moduleFree, modules)
    }

    private fun compileTree(
        sourceTree: File,
        asar: File,
        purpose: String = "ASM source",
        timings: AsmBuildTimings? = null,
        compileCache: AsmCompileTreeCacheContext? = null,
        assetOverrides: Map<String, ByteArray> = emptyMap(),
        generatedRoomSource: String = "",
        generatedPatchSource: String = "",
        generatedBank8FSource: String = "",
        generatedManagedAssetSource: String = "",
        managedHookHelperOverrides: Map<String, Map<String, AsmManagedHookHelperOverride>> = emptyMap(),
        muteFastDoors: Boolean = false,
        muteCheckedHookDemo: Boolean = false,
        onlyProjectModules: Set<String>? = null,
        romSize: Int = ASM_ROM_SIZE,
        fillByte: Int = 0xFF,
    ): CompiledTree {
        val totalStarted = System.nanoTime()
        var cacheNanos: Long
        var stagingNanos = 0L
        var asarNanos = 0L
        var outputNanos = 0L
        require(File(sourceTree, "src/main.asm").isFile) { "ASM source tree has no src/main.asm: $sourceTree" }
        require(File(sourceTree, "data").isDirectory) { "ASM source tree has no extracted data: $sourceTree" }
        val cacheStarted = System.nanoTime()
        val cacheKey = compileCache?.let { cache ->
            runCatching {
                cache.key(
                    sourceTree = sourceTree,
                    assetOverrides = assetOverrides,
                    generatedRoomSource = generatedRoomSource,
                    generatedPatchSource = generatedPatchSource,
                    generatedBank8FSource = generatedBank8FSource,
                    generatedManagedAssetSource = generatedManagedAssetSource,
                    managedHookHelperOverrides = managedHookHelperOverrides,
                    muteFastDoors = muteFastDoors,
                    muteCheckedHookDemo = muteCheckedHookDemo,
                    onlyProjectModules = onlyProjectModules,
                    romSize = romSize,
                    fillByte = fillByte,
                )
            }.getOrNull()
        }
        val cached = if (compileCache != null && cacheKey != null) {
            AsmCompileTreeDiskCache.load(compileCache.directory, cacheKey, romSize)
        } else null
        cacheNanos = System.nanoTime() - cacheStarted
        if (cached != null) {
            timings?.record(
                AsmCompileTreeTiming(
                    purpose = purpose,
                    totalNanos = System.nanoTime() - totalStarted,
                    cacheHit = true,
                    cacheNanos = cacheNanos,
                    stagingNanos = 0,
                    asarNanos = 0,
                    outputNanos = 0,
                    cleanupNanos = 0,
                ),
            )
            return CompiledTree(cached.rom, cached.output, cached.symbols)
        }
        val staging = Files.createTempDirectory("smedit-asm-build-").toFile()
        try {
            val stagingStarted = System.nanoTime()
            stageTree(File(sourceTree, "src"), File(staging, "src"))
            stageTree(File(sourceTree, "data"), File(staging, "data"))
            if (muteFastDoors) {
                val module = File(staging, "src/${AsmFastDoorsModule.FILE}")
                replaceFileText(module, AsmFastDoorsModule.withEnabled(module.readText(), false))
            }
            if (muteCheckedHookDemo) {
                val module = File(staging, "src/${AsmCheckedHookDemo.FILE}")
                replaceFileText(module, AsmCheckedHookDemo.withEnabled(module.readText(), false))
            }
            applyAssetOverrides(File(staging, "data"), assetOverrides)
            managedHookHelperOverrides.forEach { (fileId, overrides) ->
                val module = File(staging, "src/$fileId")
                require(module.isFile && fileId.startsWith(ASM_PROJECT_MODULE_PREFIX)) {
                    "Managed checked-hook override references invalid module $fileId"
                }
                replaceFileText(module, applyManagedHookHelperOverrides(module.readText(), overrides))
            }
            AsmProjectModuleGateway.apply(File(staging, "src"), onlyProjectModules)
            applyGeneratedBank8FSource(File(staging, "src"), generatedBank8FSource)
            applyGeneratedManagedAssetSource(File(staging, "src"), generatedManagedAssetSource)
            applyGeneratedRoomSource(File(staging, "src"), generatedRoomSource)
            applyGeneratedPatchSource(File(staging, "src"), generatedPatchSource)
            val rom = File(staging, "SM.sfc")
            rom.writeBytes(ByteArray(romSize) { 0xFF.toByte() }.also { bytes ->
                if (romSize > ASM_ROM_SIZE) bytes.fill(fillByte.toByte(), ASM_ROM_SIZE, romSize)
            })
            val symbols = File(staging, "symbols.sym")
            stagingNanos = System.nanoTime() - stagingStarted
            val asarStarted = System.nanoTime()
            val result = runProcess(
                command = listOf(
                    asar.absolutePath,
                    "--no-title-check",
                    "--symbols=wla",
                    "--symbols-path=${symbols.name}",
                    "src/main.asm",
                    rom.name,
                ),
                workingDirectory = staging,
                timeoutMinutes = 5,
            )
            asarNanos = System.nanoTime() - asarStarted
            if (result.exitCode != 0) {
                throw AsmCompilationException(
                    buildString {
                        append("Asar failed with exit code ${result.exitCode}")
                        result.output.takeLast(40).forEach { append("\n").append(it) }
                    },
                    compilerOutput = result.output,
                )
            }
            if (!rom.isFile || rom.length() != romSize.toLong()) {
                throw AsmCompilationException("Asar did not produce the expected $romSize-byte SM.sfc")
            }
            if (!symbols.isFile || symbols.length() == 0L) {
                throw AsmCompilationException("Asar completed without a symbol map")
            }
            val outputStarted = System.nanoTime()
            val compiled = CompiledTree(rom.readBytes(), result.output, symbols.readBytes())
            outputNanos = System.nanoTime() - outputStarted
            if (compileCache != null && cacheKey != null) {
                val cacheStoreStarted = System.nanoTime()
                AsmCompileTreeDiskCache.store(
                    compileCache.directory,
                    cacheKey,
                    AsmCompileTreeCacheEntry(compiled.rom, compiled.output, compiled.symbols),
                )
                cacheNanos += System.nanoTime() - cacheStoreStarted
            }
            return compiled
        } finally {
            val cleanupStarted = System.nanoTime()
            deleteTree(staging)
            val cleanupNanos = System.nanoTime() - cleanupStarted
            timings?.record(
                AsmCompileTreeTiming(
                    purpose = purpose,
                    totalNanos = System.nanoTime() - totalStarted,
                    cacheHit = false,
                    cacheNanos = cacheNanos,
                    stagingNanos = stagingNanos,
                    asarNanos = asarNanos,
                    outputNanos = outputNanos,
                    cleanupNanos = cleanupNanos,
                ),
            )
        }
    }

    private fun validateCompiledClaim(
        rom: ByteArray,
        pcOffset: Int,
        bytes: ByteArray,
        description: String,
    ) {
        val endExclusive = pcOffset + bytes.size
        require(pcOffset >= 0 && endExclusive <= rom.size) {
            "Generated ASM $description claim is outside the compiled ROM"
        }
        if (!rom.copyOfRange(pcOffset, endExclusive).contentEquals(bytes)) {
            throw AsmCompilationException(
                "Generated ASM $description was not assembled at PC 0x${pcOffset.toString(16).uppercase()}"
            )
        }
    }

    private fun applyGeneratedBank8FSource(sourceRoot: File, source: String) {
        if (source.isBlank()) return
        val generated = File(sourceRoot, GENERATED_BANK8F_FILE)
        require(!generated.exists()) { "Project source uses reserved SMEDIT file name $GENERATED_BANK8F_FILE" }
        replaceFileText(generated, source)
        val main = File(sourceRoot, "main.asm")
        val original = main.readText()
        val include = "; SMEDIT managed bank-8F code\nincsrc \"$GENERATED_BANK8F_FILE\"\n\n"
        val marker = "print \"Assembly complete. Total bytes written: \", bytes"
        replaceFileText(main, if (marker in original) original.replaceFirst(marker, include + marker) else original + "\n" + include)
    }

    private fun applyGeneratedManagedAssetSource(sourceRoot: File, source: String) {
        if (source.isBlank()) return
        val generated = File(sourceRoot, GENERATED_MANAGED_ASSET_FILE)
        require(!generated.exists()) { "Project source uses reserved SMEDIT file name $GENERATED_MANAGED_ASSET_FILE" }
        replaceFileText(generated, source)
        val main = File(sourceRoot, "main.asm")
        val original = main.readText()
        val include = "; SMEDIT managed source assets\nincsrc \"$GENERATED_MANAGED_ASSET_FILE\"\n\n"
        val marker = "print \"Assembly complete. Total bytes written: \", bytes"
        replaceFileText(main, if (marker in original) original.replaceFirst(marker, include + marker) else original + "\n" + include)
    }

    private fun applyGeneratedPatchSource(sourceRoot: File, source: String) {
        if (source.isBlank()) return
        val generated = File(sourceRoot, GENERATED_PATCH_FILE)
        require(!generated.exists()) { "Project source uses reserved SMEDIT file name $GENERATED_PATCH_FILE" }
        replaceFileText(generated, source)
        val main = File(sourceRoot, "main.asm")
        val include = "; SMEDIT generated patch backend\nincsrc \"$GENERATED_PATCH_FILE\"\n\n"
        val original = main.readText()
        val marker = "print \"Assembly complete. Total bytes written: \", bytes"
        replaceFileText(
            main,
            if (marker in original) original.replaceFirst(marker, include + marker)
            else original + "\n" + include
        )
    }

    private fun applyGeneratedRoomSource(sourceRoot: File, source: String) {
        if (source.isBlank()) return
        val generated = File(sourceRoot, GENERATED_ROOM_FILE)
        require(!generated.exists()) { "Project source uses reserved SMEDIT file name $GENERATED_ROOM_FILE" }
        replaceFileText(generated, source)
        val main = File(sourceRoot, "main.asm")
        val include = "; SMEDIT generated room backend\nincsrc \"$GENERATED_ROOM_FILE\"\n\n"
        val original = main.readText()
        val marker = "print \"Assembly complete. Total bytes written: \", bytes"
        replaceFileText(
            main,
            if (marker in original) original.replaceFirst(marker, include + marker)
            else original + "\n" + include
        )
    }

    private fun applyAssetOverrides(dataRoot: File, overrides: Map<String, ByteArray>) {
        val rootPath = dataRoot.canonicalFile.toPath()
        overrides.forEach { (relativePath, bytes) ->
            val target = rootPath.resolve(relativePath).normalize()
            require(target.startsWith(rootPath)) { "Unsafe generated ASM asset path: $relativePath" }
            require(Files.isRegularFile(target)) { "Generated ASM asset does not exist: $relativePath" }
            require(Files.size(target) == bytes.size.toLong()) {
                "Generated ASM asset $relativePath has ${bytes.size} bytes; expected ${Files.size(target)}"
            }
            Files.delete(target)
            Files.write(target, bytes)
        }
    }

    /** Asar treats source/data as read-only. Hard links make clean staging
     * inexpensive; files SMEDIT changes are replaced before writing. */
    private fun stageTree(source: File, destination: File) {
        val sourcePath = source.canonicalFile.toPath()
        val destinationPath = destination.toPath().normalize()
        Files.walk(sourcePath).use { paths ->
            paths.forEach { input ->
                val output = destinationPath.resolve(sourcePath.relativize(input).toString()).normalize()
                require(output.startsWith(destinationPath)) { "Unsafe ASM build path: $output" }
                if (Files.isDirectory(input)) Files.createDirectories(output)
                else {
                    Files.createDirectories(output.parent)
                    try {
                        Files.createLink(output, input)
                    } catch (_: UnsupportedOperationException) {
                        Files.copy(input, output, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
                    } catch (_: IOException) {
                        Files.copy(input, output, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
                    } catch (_: SecurityException) {
                        Files.copy(input, output, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
                    }
                }
            }
        }
    }

    private fun deleteTree(root: File) {
        if (!root.exists()) return
        val temporaryRoot = File(System.getProperty("java.io.tmpdir")).canonicalFile.toPath()
        val rootPath = root.canonicalFile.toPath()
        require(rootPath.startsWith(temporaryRoot) && root.name.startsWith("smedit-asm-build-")) {
            "Refusing to remove unmanaged ASM build directory: $root"
        }
        Files.walk(rootPath).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
        }
    }

    private data class CompiledTree(
        val rom: ByteArray,
        val output: List<String>,
        val symbols: ByteArray,
    )

    companion object {
        const val ASM_ROM_SIZE = 3 * 1024 * 1024
        private const val GENERATED_ROOM_FILE = "__smedit_generated_rooms.asm"
        private const val GENERATED_PATCH_FILE = "__smedit_generated_patches.asm"
        private const val GENERATED_BANK8F_FILE = "__smedit_managed_bank8f.asm"
        private const val GENERATED_MANAGED_ASSET_FILE = "__smedit_managed_assets.asm"
        private const val CACHE_FORMAT_VERSION = "smedit-asm-build-cache-v12-managed-assets"

        internal fun clearBuildCacheForTests() {
            AsmCompiledBuildCache.clear()
            AsmSourceLintCache.clear()
            AsmCompileTreeDiskCache.clearForTests()
        }

        private fun generatedSourceArtifacts(
            roomSource: String,
            patchSource: String,
            bank8fSource: String,
            managedAssetSource: String,
        ): Map<String, String> = buildMap {
            if (roomSource.isNotBlank()) put(GENERATED_ROOM_FILE, roomSource)
            if (patchSource.isNotBlank()) put(GENERATED_PATCH_FILE, patchSource)
            if (bank8fSource.isNotBlank()) put(GENERATED_BANK8F_FILE, bank8fSource)
            if (managedAssetSource.isNotBlank()) put(GENERATED_MANAGED_ASSET_FILE, managedAssetSource)
        }

        internal fun changedRanges(
            reference: ByteArray,
            project: ByteArray,
            excludedOffsets: List<IntRange> = emptyList(),
        ): List<AsmSourceOwnedRange> {
            require(reference.size == project.size) { "ASM build products must have equal sizes" }
            val excluded = BooleanArray(reference.size)
            excludedOffsets.forEach { range ->
                require(range.first >= 0 && range.last < reference.size) {
                    "ASM ownership exclusion is outside the compiled ROM: $range"
                }
                for (index in range) excluded[index] = true
            }
            val ranges = mutableListOf<AsmSourceOwnedRange>()
            var offset = 0
            while (offset < reference.size) {
                if (excluded[offset] || reference[offset] == project[offset]) {
                    offset++
                    continue
                }
                val start = offset
                do {
                    offset++
                } while (
                    offset < reference.size &&
                    !excluded[offset] &&
                    reference[offset] != project[offset]
                )
                ranges += AsmSourceOwnedRange(start, offset - start)
            }
            return ranges
        }

        internal fun attributeSourceFiles(
            ranges: List<AsmSourceOwnedRange>,
            symbols: ByteArray,
        ): List<AsmSourceOwnedRange> {
            if (ranges.isEmpty() || symbols.isEmpty()) return ranges
            val parsed = AsmWlaSymbolParser.parse(symbols.toString(Charsets.UTF_8))
            val anchors = parsed.lineAddressesByFile.flatMap { (fileId, entries) ->
                buildList {
                    var index = 0
                    while (index + 1 < entries.size) {
                        snesLoRomToPc(entries[index])?.let { add(SourceAnchor(it, fileId)) }
                        index += 2
                    }
                }
            }.sortedWith(
                compareBy<SourceAnchor>({ it.pcOffset }, { !it.fileId.startsWith(ASM_PROJECT_MODULE_PREFIX) }),
            ).distinctBy(SourceAnchor::pcOffset)
            if (anchors.isEmpty()) return ranges
            return ranges.map { range ->
                val start = range.pcOffset
                val endExclusive = start + range.length
                val previousIndex = anchors.binarySearchBy(start) { it.pcOffset }.let { result ->
                    if (result >= 0) result else -result - 2
                }
                val previous = anchors.getOrNull(previousIndex)
                val next = anchors.getOrNull(previousIndex + 1)
                val sourceFile = previous?.takeIf {
                    it.pcOffset <= start && (next == null || endExclusive <= next.pcOffset)
                }?.fileId
                range.copy(sourceFileId = sourceFile)
            }
        }

        private data class SourceAnchor(val pcOffset: Int, val fileId: String)

        private val SNES_CHECKSUM_RANGE = 0x007FDC..0x007FDF
    }
}

private class BuildFingerprint {
    private val digest = MessageDigest.getInstance("SHA-256")

    fun addText(value: String) = addBytes("text", value.toByteArray(Charsets.UTF_8))

    fun addFile(label: String, file: File) {
        require(file.isFile) { "ASM build input is missing: $file" }
        addBytes(label, file.readBytes())
    }

    fun addTree(
        label: String,
        root: File,
        excludedRelativePaths: Set<String> = emptySet(),
    ) {
        require(root.isDirectory) { "ASM build input tree is missing: $root" }
        addText("tree:$label")
        root.walkTopDown()
            .filter(File::isFile)
            .filterNot { it.relativeTo(root).invariantSeparatorsPath in excludedRelativePaths }
            .sortedBy { it.relativeTo(root).invariantSeparatorsPath }
            .forEach { file ->
                addBytes(file.relativeTo(root).invariantSeparatorsPath, file.readBytes())
            }
    }

    fun addBytes(label: String, bytes: ByteArray) {
        val labelBytes = label.toByteArray(Charsets.UTF_8)
        addInt(labelBytes.size)
        digest.update(labelBytes)
        addInt(bytes.size)
        digest.update(bytes)
    }

    fun finish(): String = digest.digest().joinToString("") {
        (it.toInt() and 0xFF).toString(16).padStart(2, '0')
    }

    private fun addInt(value: Int) {
        digest.update((value ushr 24).toByte())
        digest.update((value ushr 16).toByte())
        digest.update((value ushr 8).toByte())
        digest.update(value.toByte())
    }
}

/** Resolves an exact Asar 1.81 executable without trusting an arbitrary version. */
internal class AsmToolchain(
    private val homeDirectory: File = File(System.getProperty("user.home")),
    private val environment: Map<String, String> = System.getenv(),
    private val systemProperties: Map<String, String> = System.getProperties()
        .stringPropertyNames()
        .associateWith(System::getProperty),
) {
    fun resolve(referenceRoot: File, onProgress: (String) -> Unit = {}): File {
        val explicitCandidates = buildList {
            environment["SMEDIT_ASAR"]?.takeIf(String::isNotBlank)?.let { add(File(it)) }
            systemProperties["smedit.asar"]?.takeIf(String::isNotBlank)?.let { add(File(it)) }
        }.distinctBy { it.absolutePath }
        explicitCandidates.firstOrNull(::isExpectedAsar)?.let { return it }

        bundledAsarSource()?.let { source ->
            installBundledAsar(source).takeIf(::isExpectedAsar)?.let { return it }
        }

        val fallbackCandidates = buildList {
            add(managedSourceBuildExecutable())
            add(File(referenceRoot, "tools/${executableName()}"))
            if (isWindows()) add(File(referenceRoot, "tools/asar.exe"))
            val installedReference = File(homeDirectory, ".smedit/asm/sm_disassembly/tools")
            add(File(installedReference, executableName()))
            if (isWindows()) add(File(installedReference, "asar.exe"))
            workspaceAncestors().forEach { root ->
                add(File(root, "parity/work/asar/build/asar/${executableName()}"))
            }
        }.distinctBy { it.absolutePath }
        fallbackCandidates.firstOrNull { candidate ->
            makeManagedExecutable(candidate)
            isExpectedAsar(candidate)
        }?.let { return it }
        return buildManagedAsar(onProgress)
    }

    fun version(executable: File): String {
        val result = runCatching {
            runProcess(listOf(executable.absolutePath, "--version"), executable.parentFile, timeoutMinutes = 1)
        }.getOrElse { throw AsmCompilationException("Could not run Asar at ${executable.absolutePath}: ${it.message}") }
        // Asar 1.81 prints the correct version banner for --version but exits
        // non-zero after also showing its usage text on some platforms.
        if (result.output.none { it.contains("Asar $ASAR_VERSION") }) {
            throw AsmCompilationException("SMEDIT requires Asar $ASAR_VERSION: ${executable.absolutePath}")
        }
        return result.output.joinToString("\n")
    }

    private fun isExpectedAsar(candidate: File): Boolean = candidate.isFile && runCatching {
        version(candidate)
        true
    }.getOrDefault(false)

    private fun buildManagedAsar(onProgress: (String) -> Unit): File {
        val managed = File(homeDirectory, ".smedit/asm/asar")
        val expected = managedSourceBuildExecutable()
        if (isExpectedAsar(expected)) return expected
        val parent = managed.parentFile.also(File::mkdirs)
        val staging = File(parent, "asar.installing-${UUID.randomUUID()}")
        val stagedExecutable = File(staging, "build/asar/${executableName()}")
        var backup: File? = null
        try {
            onProgress("Downloading pinned Asar $ASAR_VERSION source…")
            requireSuccessful(
                runProcess(
                    listOf("git", "clone", "--filter=blob:none", "--no-checkout", ASAR_REPOSITORY_URL, staging.absolutePath),
                    parent,
                    5,
                ),
                "Could not download Asar; install Git/CMake or set SMEDIT_ASAR",
            )
            requireSuccessful(
                runProcess(listOf("git", "checkout", "--detach", ASAR_COMMIT), staging, 2),
                "Could not select SMEDIT's pinned Asar revision",
            )
            onProgress("Building pinned Asar $ASAR_VERSION…")
            requireSuccessful(
                runProcess(
                    listOf(
                        "cmake", "-S", "src", "-B", "build",
                        "-DCMAKE_BUILD_TYPE=Release",
                        "-DASAR_GEN_EXE=ON",
                        "-DASAR_GEN_DLL=OFF",
                        "-DCMAKE_RUNTIME_OUTPUT_DIRECTORY=${stagedExecutable.parentFile.absolutePath}",
                        "-DCMAKE_RUNTIME_OUTPUT_DIRECTORY_RELEASE=${stagedExecutable.parentFile.absolutePath}",
                    ),
                    staging,
                    5,
                ),
                "Could not configure Asar; install CMake or set SMEDIT_ASAR",
            )
            requireSuccessful(
                runProcess(
                    listOf("cmake", "--build", "build", "--target", "asar-standalone", "--config", "Release", "--parallel"),
                    staging,
                    10,
                ),
                "Could not build Asar",
            )
            makeManagedExecutable(stagedExecutable)
            if (!isExpectedAsar(stagedExecutable)) {
                throw AsmCompilationException("Managed Asar build did not produce Asar $ASAR_VERSION")
            }
            if (managed.exists()) {
                backup = File(parent, "asar.backup-${UUID.randomUUID()}")
                moveDirectory(managed, checkNotNull(backup))
            }
            try {
                moveDirectory(staging, managed)
            } catch (problem: Exception) {
                if (!managed.exists() && backup?.exists() == true) runCatching {
                    moveDirectory(checkNotNull(backup), managed)
                    backup = null
                }
                throw problem
            }
            return expected
        } catch (problem: AsmCompilationException) {
            throw problem
        } catch (problem: Exception) {
            throw AsmCompilationException("Could not prepare Asar $ASAR_VERSION: ${problem.message}")
        } finally {
            deleteManagedTree(parent, staging)
            backup?.let { deleteManagedTree(parent, it) }
        }
    }

    private fun moveDirectory(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath())
        }
    }

    internal fun deleteManagedTree(parent: File, target: File) {
        if (!target.exists()) return
        val parentPath = parent.canonicalFile.toPath()
        val targetPath = target.canonicalFile.toPath()
        require(targetPath.startsWith(parentPath) && targetPath != parentPath) {
            "Refusing to remove unmanaged Asar path: $target"
        }
        Files.walk(targetPath).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { path ->
                try {
                    Files.deleteIfExists(path)
                } catch (problem: AccessDeniedException) {
                    // Git pack files are read-only on Windows, which prevents deletion.
                    val attributes = Files.getFileAttributeView(path, DosFileAttributeView::class.java, LinkOption.NOFOLLOW_LINKS)
                    if (attributes == null || !attributes.readAttributes().isReadOnly) throw problem
                    attributes.setReadOnly(false)
                    Files.deleteIfExists(path)
                }
            }
        }
    }

    private fun requireSuccessful(result: ProcessResult, message: String) {
        if (result.exitCode == 0) return
        throw AsmCompilationException(
            "$message (exit ${result.exitCode})" + result.output.takeLast(20).joinToString("\n", prefix = "\n")
        )
    }

    private fun workspaceAncestors(): List<File> {
        val roots = mutableListOf<File>()
        var cursor: File? = File(systemProperties["user.dir"] ?: ".").absoluteFile
        repeat(5) {
            cursor?.let(roots::add)
            cursor = cursor?.parentFile
        }
        return roots
    }

    private fun bundledAsarSource(): File? {
        val resources = systemProperties["compose.application.resources.dir"]
            ?.takeIf(String::isNotBlank)
            ?.let(::File)
            ?: return null
        return File(resources, "tools/asar/$ASAR_VERSION/${executableName()}").takeIf(File::isFile)
    }

    /**
     * App resources can be read-only and archive extraction does not reliably
     * preserve POSIX execute bits. Copy the bundled compiler into SMEDIT's
     * managed toolchain directory before invoking it.
     */
    private fun installBundledAsar(source: File): File {
        verifyBundledChecksum(source)
        val destination = File(
            homeDirectory,
            ".smedit/asm/toolchains/asar/$ASAR_VERSION/${platformKey()}/${executableName()}",
        )
        destination.parentFile.mkdirs()
        val needsCopy = !destination.isFile || runCatching {
            Files.mismatch(source.toPath(), destination.toPath()) != -1L
        }.getOrDefault(true)
        if (needsCopy) {
            val staged = File(destination.parentFile, ".${destination.name}.${UUID.randomUUID()}.installing")
            try {
                Files.copy(source.toPath(), staged.toPath(), StandardCopyOption.REPLACE_EXISTING)
                if (!isWindows()) require(staged.setExecutable(true, false) || staged.canExecute()) {
                    "Could not make bundled Asar executable: ${staged.absolutePath}"
                }
                try {
                    Files.move(
                        staged.toPath(),
                        destination.toPath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(staged.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                Files.deleteIfExists(staged.toPath())
            }
        }
        makeManagedExecutable(destination)
        return destination
    }

    private fun verifyBundledChecksum(source: File) {
        val manifest = File(source.parentFile, "SHA256")
        if (!manifest.isFile) {
            throw AsmCompilationException("Bundled Asar checksum is missing: ${manifest.absolutePath}")
        }
        val expected = manifest.readText().trim().substringBefore(' ').lowercase()
        if (!expected.matches(Regex("[0-9a-f]{64}"))) {
            throw AsmCompilationException("Bundled Asar checksum is invalid: ${manifest.absolutePath}")
        }
        val digest = MessageDigest.getInstance("SHA-256")
        source.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val actual = digest.digest().joinToString("") {
            (it.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
        if (actual != expected) {
            throw AsmCompilationException("Bundled Asar failed its SHA-256 integrity check")
        }
    }

    private fun managedSourceBuildExecutable() =
        File(homeDirectory, ".smedit/asm/asar/build/asar/${executableName()}")

    private fun makeManagedExecutable(candidate: File) {
        if (isWindows() || !candidate.isFile) return
        val managedRoot = File(homeDirectory, ".smedit").absoluteFile.toPath().normalize()
        val candidatePath = candidate.absoluteFile.toPath().normalize()
        if (candidatePath.startsWith(managedRoot) && !candidate.canExecute()) {
            candidate.setExecutable(true, false)
        }
    }

    private fun executableName() = "asar-standalone" + if (isWindows()) ".exe" else ""

    private fun platformKey(): String {
        val os = systemProperties["os.name"].orEmpty().lowercase()
        val arch = systemProperties["os.arch"].orEmpty().lowercase()
        val arm64 = arch == "aarch64" || arch == "arm64"
        return when {
            os.contains("mac") && arm64 -> "macos-arm64"
            os.contains("mac") -> "macos-x64"
            os.contains("win") && arm64 -> "windows-arm64"
            os.contains("win") -> "windows-x64"
            arm64 -> "linux-arm64"
            else -> "linux-x64"
        }
    }

    private fun isWindows(): Boolean =
        systemProperties["os.name"].orEmpty().contains("Windows", ignoreCase = true)

    private companion object {
        const val ASAR_REPOSITORY_URL = "https://github.com/RPGHacker/asar.git"
        const val ASAR_COMMIT = "a8538ca8582cdc81de6941223b358aa851e3b7b1"
        const val ASAR_VERSION = "1.81"
    }
}

internal data class ProcessResult(val exitCode: Int, val output: List<String>)

internal fun runProcess(command: List<String>, workingDirectory: File, timeoutMinutes: Long): ProcessResult {
    val log = Files.createTempFile("smedit-process-", ".log").toFile()
    try {
        val process = ProcessBuilder(command)
            .directory(workingDirectory)
            .redirectErrorStream(true)
            .redirectOutput(log)
            .start()
        if (!process.waitFor(timeoutMinutes, TimeUnit.MINUTES)) {
            process.destroyForcibly()
            throw AsmCompilationException("Command timed out: ${command.firstOrNull()}")
        }
        return ProcessResult(process.exitValue(), log.takeIf(File::isFile)?.readLines().orEmpty())
    } catch (problem: AsmCompilationException) {
        throw problem
    } catch (problem: Exception) {
        throw AsmCompilationException("Could not run ${command.firstOrNull()}: ${problem.message}")
    } finally {
        Files.deleteIfExists(log.toPath())
    }
}
