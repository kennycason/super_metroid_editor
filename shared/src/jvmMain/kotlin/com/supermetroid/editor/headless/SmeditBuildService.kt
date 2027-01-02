package com.supermetroid.editor.headless

import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.NewGameStart
import com.supermetroid.editor.rom.PatchPickups
import com.supermetroid.editor.rom.BeamInventoryPatch
import com.supermetroid.editor.rom.AutoChargePatch
import com.supermetroid.editor.rom.SteadyShotPatch
import com.supermetroid.editor.rom.ChargeUpgradesPatch
import com.supermetroid.editor.rom.GtCodePatch
import com.supermetroid.editor.rom.LongBeamPatch

import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.RoomRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.TilesetGfxData
import com.supermetroid.editor.data.declaresSharedRomWrite
import com.supermetroid.editor.data.enabledPatchVariantConflicts
import com.supermetroid.editor.data.enabledPatchIncompatibilities
import com.supermetroid.editor.rom.EnvironmentalDamagePatch
import com.supermetroid.editor.rom.EnvironmentalTemperatureMenuPatch
import com.supermetroid.editor.rom.BabyMetroidPatch
import com.supermetroid.editor.rom.SaveLoadHeatProtectionPatch
import com.supermetroid.editor.rom.SuitPatches
import com.supermetroid.editor.rom.LZ5Compressor
import com.supermetroid.editor.rom.PaletteEffects
import com.supermetroid.editor.rom.ProjectRoomExportException
import com.supermetroid.editor.rom.MapExplorationSave
import com.supermetroid.editor.rom.ProjectRoomExporter
import com.supermetroid.editor.rom.RomFreeSpaceAllocator
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomValidator
import com.supermetroid.editor.rom.RomWriteKind
import com.supermetroid.editor.rom.RomOverlapPolicy
import com.supermetroid.editor.rom.RomWritePlan
import com.supermetroid.editor.rom.RomWritePlanReport as CoreRomWritePlanReport
import com.supermetroid.editor.rom.RomResourceAccess
import com.supermetroid.editor.rom.RomResourceClaim
import com.supermetroid.editor.rom.RomSegmentKind
import com.supermetroid.editor.rom.RomVerifiedFreeRange
import com.supermetroid.editor.rom.RoomNamePauseMapPatch
import com.supermetroid.editor.rom.SmEditGreyDoors
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.readU16
import com.supermetroid.editor.rom.readU24
import com.supermetroid.editor.rom.readU8
import java.util.Base64
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class SmeditBuildService(
    catalogPatches: List<SmPatch> = SmeditPatchCatalog.defaultPatches(),
) {
    private val catalog = catalogPatches.map { PatchEntry(it.deepCopy(), "catalog") }
    private val itemDefinitions = buildItemDefinitions(catalogPatches)
    private val itemPlmIds = itemDefinitions.flatMap { it.plmIds() }.toSet()

    fun build(
        inputRom: ByteArray,
        request: SmeditBuildRequest,
        project: SmEditProject? = null,
    ): SmeditBuildResult {
        val hash = inputRom.headerlessRomBytes().sha256()
        project?.baseRom?.let { it.verifyIdentity(hash, inputRom.size - inputRom.smcHeaderOffset()) }
        val writePlan = RomWritePlan(inputRom, inputRom.smcHeaderOffset())
        val outputRom = writePlan.romData
        val context = ApplyContext(
            outputRom = outputRom,
            parser = RomParser(outputRom),
            warnings = mutableListOf(),
            strictConfigValidation = request.strictConfigValidation,
            writePlan = writePlan,
            inputRomHash = hash,
            bank84FreeRange = SmEditGreyDoors.verifiedVanillaFreeRange(RomParser(inputRom)),
        )
        val inventory = RomValidator.captureRoomInventory(context.parser!!, project)
        val validationRoomIds = inventory.roomIds
        val baselineIssues = RomValidator.validate(
            parser = context.parser,
            roomIds = validationRoomIds,
        ).toSet()
        if (project != null) {
            val projectErrors = RomValidator.validate(
                parser = context.parser,
                roomIds = validationRoomIds,
                project = project,
            ).filter { issue ->
                issue.severity == RomValidator.Severity.ERROR && issue !in baselineIssues && issue.category != "Custom Items"
            }
            if (projectErrors.isNotEmpty()) {
                throw IllegalArgumentException(
                    "Headless ROM build blocked by ${projectErrors.size} project preflight error(s): " +
                        projectErrors.first().message
                )
            }
        }
        val applied = applyRequest(request, project, context)
        context.freeSpaceAllocator?.requireTypedReservations()
        val postflightParser = RomParser(outputRom)
        val postflightIssues = inventory.verify(postflightParser, context.newRoomIds) + RomValidator.validate(
            parser = postflightParser,
            roomIds = (validationRoomIds + context.newRoomIds).distinct(),
        )
        for (issue in postflightIssues.filter { it.severity == RomValidator.Severity.WARNING && it !in baselineIssues }) {
            context.warnings.add("${issue.category}: ${issue.roomName}: ${issue.message}")
        }
        val postflightErrors = postflightIssues.filter { issue ->
            issue.severity == RomValidator.Severity.ERROR && issue !in baselineIssues
        }
        if (postflightErrors.isNotEmpty()) {
            throw IllegalStateException(
                "Headless ROM build failed safely with ${postflightErrors.size} new structural error(s): " +
                    postflightErrors.first().message
            )
        }
        val planReport = writePlan.report()
        if (planReport.unverifiedFixedWrites.isNotEmpty()) {
            context.warnings.add(
                "${planReport.unverifiedFixedWrites.size} fixed ROM write(s) lack expected-before bytes; " +
                    "address conflicts were checked, but base-ROM compatibility is not fully proven."
            )
        }
        val changedBytes = outputRom.changedByteCountFrom(inputRom)

        return SmeditBuildResult(
            romBytes = outputRom,
            ipsPatchBytes = IpsPatch.encodeDiff(inputRom.headerlessRomBytes(), outputRom.headerlessRomBytes()),
            report = SmeditBuildReport(
                mode = "rom",
                inputRomBytes = inputRom.size,
                outputRomBytes = outputRom.size,
                changedBytes = changedBytes,
                patchBytes = context.patchWrites.totalByteCount(),
                applied = applied,
                warnings = context.warnings.distinct(),
                writePlan = planReport.toHeadlessReport(),
            ),
        )
    }

    fun buildPatch(
        request: SmeditBuildRequest,
        project: SmEditProject? = null,
    ): SmeditPatchBuildResult {
        val projectPatchIdentityErrors = project?.let(RomValidator::checkProjectPatchOwnerIdentities).orEmpty()
        if (projectPatchIdentityErrors.isNotEmpty()) {
            throw IllegalArgumentException(
                "Headless patch build blocked by ${projectPatchIdentityErrors.size} project identity error(s): " +
                    projectPatchIdentityErrors.first().message
            )
        }
        val writePlan = RomWritePlan(ByteArray(IPS_ADDRESS_SPACE_SIZE), verifyPreconditions = false)
        val context = ApplyContext(
            outputRom = null,
            parser = null,
            warnings = mutableListOf(),
            strictConfigValidation = request.strictConfigValidation,
            writePlan = writePlan,
            inputRomHash = null,
        )
        val applied = applyRequest(request, project, context)
        val planReport = writePlan.report()
        if (planReport.unverifiedFixedWrites.isNotEmpty()) {
            context.warnings.add(
                "${planReport.unverifiedFixedWrites.size} fixed ROM write(s) lack expected-before bytes; " +
                    "address conflicts were checked, but patch-only mode cannot prove base-ROM compatibility."
            )
        }
        val patchBytes = context.patchWrites.totalByteCount()

        return SmeditPatchBuildResult(
            ipsPatchBytes = IpsPatch.encodeWrites(context.patchWrites),
            report = SmeditBuildReport(
                mode = "patch",
                inputRomBytes = 0,
                outputRomBytes = 0,
                changedBytes = patchBytes,
                patchBytes = patchBytes,
                applied = applied,
                warnings = context.warnings.distinct(),
                writePlan = planReport.toHeadlessReport(),
            ),
        )
    }

    private fun applyRequest(
        request: SmeditBuildRequest,
        project: SmEditProject?,
        context: ApplyContext,
    ): List<SmeditAppliedPatchReport> {
        if (project != null) {
            val asm = project.asmWorkspace
            require(asm.buildMode != com.supermetroid.editor.data.ProjectRomBuildMode.ASM_SOURCE &&
                asm.creditsSourceVersion == 0 && asm.plmSourceBindings.isEmpty()) {
                "ASM_SOURCE and authored ASM resources require the desktop source build."
            }
            require(!asm.expandRomTo4MiB) { "expandRomTo4MiB requires the desktop ROM exporter." }
            require(project.customGfx.visualPalettes.isEmpty() && project.customGfx.visualTileBlocks.isEmpty()) {
                "Native visualPalettes and visualTileBlocks require the desktop ROM exporter."
            }
            if (context.outputRom == null && project.baseRom != null) {
                context.warnings.add("Patch-only mode cannot verify the project's base ROM identity without --rom.")
            }
        }
        require(project == null || project.asmWorkspace.beamDamageSourceKeys.isEmpty() && project.asmWorkspace.enemyTuningSourceKeys.isEmpty() &&
            project.asmWorkspace.bossStatsSourceKeys.isEmpty() && project.asmWorkspace.patchSourceKeys.isEmpty() &&
            project.asmWorkspace.disabledPatchValues.isEmpty()) {
            "Authored tuning or patch data requires its validated desktop ASM source build; headless ROM/IPS builds cannot omit it."
        }
        require(request.schemaVersion == 1) {
            "Unsupported build schemaVersion ${request.schemaVersion}; expected 1"
        }

        val applied = mutableListOf<SmeditAppliedPatchReport>()
        val patchEntries = resolvedPatchEntries(project, request, context.warnings)
        // Room switch targets must see the same hydrated and overridden pickups as validation.
        val effectiveProject = project?.copy(patches = patchEntries.map { it.patch }.toMutableList())
        if (effectiveProject != null) {
            val dependency = RomValidator.checkProjectCustomItemDependencies(effectiveProject).firstOrNull()
            require(dependency == null) { dependency?.message.orEmpty() }
        }
        require(project == null || patchEntries.any { it.patch.id == BeamAmmoPatch.PATCH_ID && it.patch.enabled } ||
            !BeamAmmoPatch.hasPlacements(project)) { BeamAmmoPatch.PLACEMENT_DEPENDENCY }
        val requestedKeys = request.patches.keys
        val roomNamePatchEntry = patchEntries.firstOrNull {
            it.patch.enabled && it.patch.configType == ROOM_NAME_PAUSE_MAP_CONFIG_TYPE
        }

        val beamInventory = BeamInventoryPatch.build(patchEntries.map { it.patch })
        for (entry in patchEntries + listOfNotNull(beamInventory?.let { PatchEntry(it, "generated") })) {
            val patch = entry.patch
            if (!patch.enabled) continue

            claimPatchResources(context, patch)
            if (patch.writes.isNotEmpty() && patch.compatibleRomHashes.isNotEmpty()) {
                val inputHash = context.inputRomHash
                if (inputHash == null) {
                    context.warnings.add(
                        "Patch '${patch.name}' declares input-ROM compatibility hashes, but patch-only mode " +
                            "cannot verify them."
                    )
                } else if (patch.compatibleRomHashes.none { it.equals(inputHash, ignoreCase = true) }) {
                    throw IllegalArgumentException(
                        "Patch '${patch.name}' is not compatible with input ROM SHA-256 $inputHash; " +
                            "supported hashes: ${patch.compatibleRomHashes.joinToString()}."
                    )
                }
            }

            val beforePatchBytes = context.patchWrites.totalByteCount()
            val beforeWrites = context.appliedWriteCount
            val (handledConfig, writeCount) = context.withOwner("patch:${patch.id}") {
                validateConfigPatch(patch, context)
                val handled = if (patch.configType.isDeferredGeneratedConfigType()) {
                    patch.configType
                } else {
                    applyConfigPatch(patch, context)
                }
                handled to applyRawPatchWrites(patch, context)
            }
            val wroteConfig = handledConfig != null

            if (patch.configType != null && !wroteConfig && writeCount == 0) {
                val message = "Config patch '${patch.configType}' is not supported by headless build v1."
                if (entry.source == "request" || patch.id in requestedKeys || patch.configType in requestedKeys) {
                    throw IllegalArgumentException(message)
                }
                context.warnings.add(message)
            }

            val bytes = max(0, context.patchWrites.totalByteCount() - beforePatchBytes)
            val writes = context.appliedWriteCount - beforeWrites
            if (bytes > 0 || writes > 0 || (wroteConfig && !patch.configType.isDeferredGeneratedConfigType())) {
                applied.add(
                    SmeditAppliedPatchReport(
                        identifier = SmeditPatchCatalog.publicPatchId(patch),
                        name = patch.name,
                        source = entry.source,
                        configType = patch.configType,
                        writes = writes,
                        bytes = bytes,
                    )
                )
            }
        }

        for (write in request.rawWrites) {
            val offset = resolveRawWriteOffset(write, context)
            val bytes = write.bytes.toList()
            val rawLabel = write.label.ifBlank { "raw write" }
            val rawOwner = "request:$rawLabel"
            claimResources(context, rawOwner, rawLabel, write.resources)
            if (write.compatibleRomHashes.isNotEmpty()) {
                val inputHash = context.inputRomHash
                if (inputHash == null) {
                    context.warnings.add(
                        "Raw write '$rawLabel' declares input-ROM compatibility hashes, but patch-only mode " +
                            "cannot verify them."
                    )
                } else if (write.compatibleRomHashes.none { it.equals(inputHash, ignoreCase = true) }) {
                    throw IllegalArgumentException(
                        "Raw write '$rawLabel' is not compatible with input ROM SHA-256 $inputHash; " +
                            "supported hashes: ${write.compatibleRomHashes.joinToString()}."
                    )
                }
            }
            if (context.withOwner(rawOwner) {
                    writeBytes(
                        context,
                        offset,
                        bytes,
                        rawLabel,
                        kind = RomWriteKind.RAW,
                        expectedBefore = write.expectedBytes,
                        preconditionRecommended = write.compatibleRomHashes.isEmpty(),
                    )
                }
            ) {
                applied.add(
                    SmeditAppliedPatchReport(
                        identifier = write.label.ifBlank { "raw_write_${offset.toString(16)}" },
                        name = write.label.ifBlank { "Raw Write" },
                        source = "request",
                        writes = 1,
                        bytes = bytes.size,
                    )
                )
            }
        }

        if (project != null) {
            applied.addAll(applyProjectCustomGraphics(project.customGfx, context))
        }
        request.colorize?.let { colorize ->
            context.withOwner("request:colorize") {
                applyColorizeRequest(colorize, context)
            }?.let(applied::add)
        }
        if (effectiveProject != null) {
            applied.addAll(applyProjectRoomEdits(effectiveProject, context))
            applied.addAll(applyProjectMinimapEdits(effectiveProject, context))
        }
        createItemPlacementProject(request.items, patchEntries, context)?.let { itemProject ->
            applied.addAll(
                applyProjectRoomEdits(
                    project = itemProject,
                    context = context,
                    identifier = "request_item_placements",
                    name = "Request Item Placements",
                    source = "request",
                )
            )
        }
        for ((patch, _) in patchEntries.filter { it.patch.enabled && it.patch.startStation != null }) {
            val parser = RomParser(requireNotNull(context.outputRom) { "A new game station requires the project ROM." })
            val operands = NewGameStart.operands(patch, parser, context.projectRoomIds)
            context.withOwner("patch:${patch.id}") {
                for (write in operands) {
                    if (writeBytes(context, write.offset.toInt(), write.bytes, "New game station", kind = RomWriteKind.FIXED_PATCH)) {
                        context.appliedWriteCount++
                    }
                }
            }
            val index = applied.indexOfFirst { it.identifier == SmeditPatchCatalog.publicPatchId(patch) }
            if (index >= 0) {
                val report = applied[index]
                applied[index] = report.copy(writes = report.writes + operands.size, bytes = report.bytes + operands.sumOf { it.bytes.size })
            }
        }
        roomNamePatchEntry?.let {
            applied.addAll(applyRoomNamePauseMapPatch(it, project, context))
        }
        applyCombinedPerFrameHook(patchEntries, context)?.let(applied::add)

        if (project != null) {
            addUnsupportedProjectWarnings(
                project = project,
                context = context,
                roomNameOverridesHandled = roomNamePatchEntry != null && context.outputRom != null,
            )
        }

        return applied
    }

    private fun resolvedPatchEntries(
        project: SmEditProject?,
        request: SmeditBuildRequest,
        warnings: MutableList<String>,
    ): List<PatchEntry> {
        val entries = linkedMapOf<String, PatchEntry>()
        for (entry in catalog) {
            entries[entry.patch.id] = entry.copy(patch = entry.patch.deepCopy())
        }

        if (project != null) {
            for (patch in project.patches) {
                val hydrated = patch.deepCopy()
                val catalogPatch = entries[patch.id]?.patch
                if (catalogPatch != null) hydrateSafetyMetadata(hydrated, catalogPatch)
                entries[patch.id] = PatchEntry(hydrated, "project")
            }
        }

        for ((key, patchRequest) in request.patches) {
            val entry = findEntry(entries, key)
                ?: createRequestPatch(key, patchRequest).also { entries[it.patch.id] = it }
            val patch = entry.patch
            patch.enabled = patchRequest.enabled
            if (patchRequest.configType != null) patch.configType = patchRequest.configType
            if (patchRequest.pickupAppearance.isNotEmpty()) {
                patch.pickupAppearance += patchRequest.pickupAppearance.mapValues { (id, requested) ->
                    val existing = patch.pickupAppearance[id]
                    requested.copy(fanfareText = requested.fanfareText ?: existing?.fanfareText,
                        inventoryName = requested.inventoryName ?: existing?.inventoryName,
                        graphics = requested.graphics ?: existing?.graphics)
                }
                PatchPickups.validate(patch)
            }
            if (patchRequest.longBeamNames.isNotEmpty()) {
                require(patch.id == LongBeamPatch.PATCH_ID) { "Patch '$key' does not support longBeamNames." }
                patch.longBeamNames += patchRequest.longBeamNames
            }
            patchRequest.temperatureMenuLabel?.let { label ->
                require(patch.configType == EnvironmentalDamagePatch.CONFIG_TYPE) {
                    "Patch '$key' does not support temperatureMenuLabel."
                }
                patch.temperatureMenuLabel = label
            }
            patchRequest.temperaturePresets?.let { presets ->
                require(patch.configType == EnvironmentalDamagePatch.CONFIG_TYPE) {
                    "Patch '$key' does not support temperaturePresets."
                }
                patch.temperaturePresets = presets.toMap()
            }
            patchRequest.temperaturePresetOrder?.let { order ->
                require(patch.configType == EnvironmentalDamagePatch.CONFIG_TYPE) {
                    "Patch '$key' does not support temperaturePresetOrder."
                }
                patch.temperaturePresetOrder = order.toList()
            }
            patchRequest.temperatureDefaultPreset?.let { preset ->
                require(patch.configType == EnvironmentalDamagePatch.CONFIG_TYPE) {
                    "Patch '$key' does not support temperatureDefaultPreset."
                }
                patch.temperatureDefaultPreset = preset
            }
            val config = patchRequest.configData + patchRequest.config
            if (patch.configType == SHORT_CHARGE_CONFIG_TYPE && (patchRequest.configValue != null || config.isNotEmpty())) {
                val model = com.supermetroid.editor.rom.ShortChargePatch
                val stages = requireNotNull(model.requestedStages(patchRequest.configValue, config))
                patch.configValue = null
                patch.configData = (patch.configData.orEmpty().filterKeys { it !in model.keys } + mapOf(model.STAGES_KEY to stages)).toMutableMap()
            } else {
                if (patchRequest.configValue != null) patch.configValue = patchRequest.configValue
                if (config.isNotEmpty()) {
                    val data = patch.configData ?: mutableMapOf()
                    data.putAll(config)
                    patch.configData = data
                }
            }

            if (patch.writes.isEmpty() &&
                patch.configType == null &&
                patchRequest.configType == null &&
                SmeditPatchCatalog.resolvePatchKey(key) !in SmeditPatchCatalog.supportedConfigTypes()
            ) {
                val message = "Patch '$key' was created from request but has no writes or configType."
                if (request.strictConfigValidation) {
                    throw IllegalArgumentException(message)
                }
                warnings.add(message)
            }
        }

        val resolved = entries.values.toList()
        val variantConflicts = resolved.map { it.patch }.enabledPatchVariantConflicts()
        if (variantConflicts.isNotEmpty()) {
            val (group, patches) = variantConflicts.entries.first()
            throw IllegalArgumentException(
                "Patch variants '${patches.joinToString { it.name }}' are mutually exclusive " +
                    "(group '$group'). Enable only one variant."
            )
        }
        resolved.map { it.patch }.enabledPatchIncompatibilities().firstOrNull()?.let { (first, second) ->
            throw IllegalArgumentException(
                "Patches '${first.name}' and '${second.name}' are incompatible. Enable only one."
            )
        }
        return resolved
    }

    private fun hydrateSafetyMetadata(target: SmPatch, catalogPatch: SmPatch) {
        LongBeamPatch.upgradeLegacyBundle(target, catalogPatch)
        AutoChargePatch.refreshBundleResources(target, catalogPatch)
        ChargeUpgradesPatch.refreshBundleMetadata(target, catalogPatch)
        SteadyShotPatch.refreshBundleMetadata(target, catalogPatch)
        if (target.id == BeamAmmoPatch.PATCH_ID || target.id == BeamAmmoPatch.HUD_PATCH_ID) {
            target.name = catalogPatch.name
            target.description = catalogPatch.description
            target.configType = catalogPatch.configType
            target.writes.clear()
            target.writes.addAll(catalogPatch.writes)
            target.resources.clear()
            target.resources.addAll(catalogPatch.resources.map { it.copy() })
        }
        SuitPatches.upgradeLegacyWrites(target, catalogPatch)
        SaveLoadHeatProtectionPatch.upgradeLegacyWrites(target, catalogPatch)
        if (target.compatibleRomHashes.isEmpty()) {
            target.compatibleRomHashes.addAll(catalogPatch.compatibleRomHashes)
        }
        if (target.resources.isEmpty()) {
            target.resources.addAll(catalogPatch.resources.map { it.copy() })
        }
        if (target.customItems.isEmpty()) {
            target.customItems.addAll(catalogPatch.customItems.map { it.copy() })
        }
        if (target.exclusiveGroup == null) {
            target.exclusiveGroup = catalogPatch.exclusiveGroup
        }
        if (target.incompatiblePatchIds.isEmpty()) {
            target.incompatiblePatchIds.addAll(catalogPatch.incompatiblePatchIds)
        }
        val catalogWrites = catalogPatch.writes.associateBy { it.offset to it.bytes }
        for (index in target.writes.indices) {
            val current = target.writes[index]
            if (current.expectedBytes != null) continue
            val expected = catalogWrites[current.offset to current.bytes]?.expectedBytes ?: continue
            target.writes[index] = current.copy(expectedBytes = expected.toList())
        }
    }

    private fun addUnsupportedProjectWarnings(
        project: SmEditProject,
        context: ApplyContext,
        roomNameOverridesHandled: Boolean,
    ) {
        if (context.outputRom != null) {
            val unsupportedRomEdits = mutableListOf<String>()
            if (project.customGfx.varGfx.isNotEmpty()) unsupportedRomEdits.add("tileset graphics")
            if (project.customGfx.creGfx != null) unsupportedRomEdits.add("CRE graphics")
            if (project.customGfx.tileTables.isNotEmpty()) unsupportedRomEdits.add("tileset metatile tables")
            if (project.customGfx.creTileTable != null) unsupportedRomEdits.add("CRE metatile table")
            if (project.customGfx.enemyGfx.isNotEmpty()) unsupportedRomEdits.add("enemy graphics")
            if (project.customGfx.spriteTileBlocks.isNotEmpty()) unsupportedRomEdits.add("sprite tile blocks")
            if (project.customGfx.samusCommunitySource != null) unsupportedRomEdits.add("community Samus source")
            if (project.textEdits.isNotEmpty()) unsupportedRomEdits.add("text edits")
            if (project.creditsGroups.isNotEmpty()) unsupportedRomEdits.add("end-credit groups")
            if (!roomNameOverridesHandled && project.roomNameOverrides.isNotEmpty()) {
                unsupportedRomEdits.add("room name overrides")
            }
            if (project.customAsm.isNotEmpty()) unsupportedRomEdits.add("custom ASM")
            if (project.musicEdits.isNotEmpty() || project.musicTracks.isNotEmpty() || project.musicBanks.isNotEmpty() || project.archivedMusicTracks.isNotEmpty()) unsupportedRomEdits.add("music edits and authored tracks/banks")
            if (project.soundEffectEdits.isNotEmpty() || project.soundEffectPrograms.isNotEmpty()) unsupportedRomEdits.add("sound effect edits")
            if (project.musicInstrumentBanks.values.any { it.instruments.isNotEmpty() || it.samples.isNotEmpty() }) unsupportedRomEdits.add("sound settings and custom samples")
            if (unsupportedRomEdits.isNotEmpty()) {
                throw IllegalArgumentException(
                    "Headless ROM build cannot safely export ${unsupportedRomEdits.distinct().joinToString()}; " +
                        "use the desktop ROM exporter, which currently supports these edits transactionally."
                )
            }
        }

        val ignored = mutableListOf<String>()
        val romRequiredRoomEdits = if (context.outputRom == null) {
            project.rooms.values.count { it.hasEdits }
        } else {
            0
        }
        if (romRequiredRoomEdits > 0) ignored.add("room edits requiring --rom: $romRequiredRoomEdits")
        if (project.tileDefaults.isNotEmpty()) ignored.add("tile defaults: ${project.tileDefaults.size}")
        ignored.addAll(project.customGfx.unsupportedDescriptions(hasRom = context.outputRom != null))
        if (project.patterns.isNotEmpty()) ignored.add("patterns: ${project.patterns.size}")
        if (context.outputRom == null && project.minimapEdits.isNotEmpty()) {
            ignored.add("minimap edits requiring --rom: ${project.minimapEdits.size}")
        }
        if (context.outputRom == null && project.mapStationEdits.isNotEmpty()) {
            ignored.add("map-station edits requiring --rom: ${project.mapStationEdits.size}")
        }
        if (project.textEdits.isNotEmpty()) ignored.add("text edits: ${project.textEdits.size}")
        if (!roomNameOverridesHandled && project.roomNameOverrides.isNotEmpty()) {
            ignored.add("room name overrides: ${project.roomNameOverrides.size}")
        }
        if (project.customAsm.isNotEmpty()) ignored.add("custom ASM entries: ${project.customAsm.size}")
        if (project.musicEdits.isNotEmpty() || project.musicTracks.isNotEmpty() || project.musicBanks.isNotEmpty()) ignored.add("music edits/tracks/banks: ${project.musicEdits.size}/${project.musicTracks.size}/${project.musicBanks.size}")
        if (project.archivedMusicTracks.isNotEmpty()) ignored.add("music track removals: ${project.archivedMusicTracks.size}")
        if (project.soundEffectEdits.isNotEmpty() || project.soundEffectPrograms.isNotEmpty()) ignored.add("sound effect edits: ${project.soundEffectEdits.size} operands, ${project.soundEffectPrograms.size} programs")
        if (project.musicInstrumentBanks.values.any { it.instruments.isNotEmpty() || it.samples.isNotEmpty() }) ignored.add("sound settings/custom samples: ${project.musicInstrumentBanks.size} bank(s)")

        if (ignored.isNotEmpty()) {
            context.warnings.add("Headless build v1 ignored unsupported project data: ${ignored.joinToString()}.")
        }
    }

    private fun findEntry(entries: Map<String, PatchEntry>, key: String): PatchEntry? =
        SmeditPatchCatalog.resolvePatchKey(key).let { resolvedKey ->
            entries[key]
                ?: entries[resolvedKey]
                ?: entries.values.firstOrNull { it.patch.configType == key || it.patch.configType == resolvedKey }
        }

    private fun buildItemDefinitions(patches: List<SmPatch>): List<HeadlessItemDefinition> {
        val definitions = buildList {
            for (item in RomParser.ITEM_DEFS) {
                add(
                    HeadlessItemDefinition(
                        id = itemApiId(item.name),
                        name = item.name,
                        shortLabel = item.shortLabel,
                        visiblePlmId = item.visibleId,
                        chozoPlmId = item.chozoId,
                        hiddenPlmId = item.hiddenId,
                    )
                )
            }
            for (patch in patches) {
                for (item in patch.customItems) {
                    add(
                        HeadlessItemDefinition(
                            id = item.id,
                            name = item.name,
                            shortLabel = item.shortLabel,
                            visiblePlmId = item.visiblePlmId,
                            chozoPlmId = item.chozoPlmId,
                            hiddenPlmId = item.hiddenPlmId,
                            sourcePatchIds = setOf(SmeditPatchCatalog.publicPatchId(patch)),
                        )
                    )
                }
            }
        }
        return definitions
            .groupBy { lookupKey(it.id) }
            .map { (_, variants) ->
                val first = variants.first()
                require(variants.all { it.samePlacementDefinition(first) }) {
                    "Custom item '${first.id}' has conflicting PLM definitions across patch variants."
                }
                first.copy(sourcePatchIds = variants.flatMap { it.sourcePatchIds }.toSet())
            }
    }

    private fun itemApiId(name: String): String =
        name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')

    private fun createItemPlacementProject(
        items: List<SmeditItemPlacementRequest>,
        patchEntries: List<PatchEntry>,
        context: ApplyContext,
    ): SmEditProject? {
        if (items.isEmpty()) return null
        val parser = context.parser
        if (context.outputRom == null || parser == null) {
            context.warnings.add(
                "Request item placements require --rom because PLM data is compressed and pointer-based."
            )
            return null
        }

        val roomInfos = RoomRepository().getAllRooms()
        val roomsById = roomInfos.associateBy { it.getRoomIdAsInt() }
        val usedParams = collectUsedItemParams(parser, roomInfos.map { it.getRoomIdAsInt() })
        val itemProject = SmEditProject(romPath = "")
        val longBeam = patchEntries.firstOrNull { it.patch.id == LongBeamPatch.PATCH_ID }?.patch

        for (placement in items) {
            val item = resolveItemDefinition(placement.item, longBeam)
            requireCustomItemPatchEnabled(item, patchEntries, context)
            val roomId = resolvePlacementRoomId(placement, roomsById)
            val plmId = item.plmIdFor(placement.kind)
                ?: throw IllegalArgumentException(
                    "Item '${placement.item}' does not support placement kind '${placement.kind}'."
                )
            if (LongBeamPatch.CONFIG_TYPE in item.sourcePatchIds) {
                val placementProblem = LongBeamPatch.placementProblem(longBeam, plmId)
                require(placementProblem == null) { placementProblem.orEmpty() }
            }
            require(placement.x in 0..0xFF) {
                "Item '${placement.item}' x coordinate must be from 0 to 255."
            }
            require(placement.y in 0..0xFF) {
                "Item '${placement.item}' y coordinate must be from 0 to 255."
            }
            val param = placement.param?.also {
                require(it in 0..0xFFFF) {
                    "Item '${placement.item}' param must be from 0 to 65535."
                }
                if (it > 0) usedParams.add(it)
            } ?: nextItemParam(usedParams)

            val room = itemProject.getOrCreateRoom(roomId)
            room.plmChanges.removeAll {
                it.action == "add" && it.x == placement.x && it.y == placement.y && it.plmId in itemPlmIds
            }
            room.plmChanges.add(
                PlmChange(
                    action = "add",
                    plmId = plmId,
                    x = placement.x,
                    y = placement.y,
                    param = param,
                )
            )
        }

        return itemProject
    }

    private fun collectUsedItemParams(parser: RomParser, roomIds: List<Int>): MutableSet<Int> {
        val used = mutableSetOf<Int>()
        for (roomId in roomIds) {
            for (plm in parser.getAllPlmEntriesForRoom(roomId)) {
                if (plm.id in itemPlmIds && plm.param > 0) {
                    used.add(plm.param)
                }
            }
        }
        return used
    }

    private fun resolveItemDefinition(item: String, longBeam: SmPatch?): HeadlessItemDefinition {
        val key = lookupKey(item)
        val customId = longBeam?.let(LongBeamPatch::settings)?.upgrades?.singleOrNull { lookupKey(it.name) == key }?.slot?.id
        return itemDefinitions.firstOrNull { definition ->
            key == lookupKey(definition.id) ||
                key == lookupKey(definition.name) ||
                key == lookupKey(definition.shortLabel)
        } ?: itemDefinitions.firstOrNull { it.id == customId } ?: throw IllegalArgumentException("Unknown item '$item'.")
    }

    private fun requireCustomItemPatchEnabled(
        item: HeadlessItemDefinition,
        patchEntries: List<PatchEntry>,
        context: ApplyContext,
    ) {
        val sourcePatchIds = item.sourcePatchIds
        if (sourcePatchIds.isEmpty()) return
        val enabled = patchEntries.any {
            it.patch.enabled && SmeditPatchCatalog.publicPatchId(it.patch) in sourcePatchIds
        }
        if (enabled) return

        val alternatives = sourcePatchIds.sorted().joinToString("' or '", prefix = "'", postfix = "'")
        val message = "Item '${item.id}' requires patch $alternatives to be enabled."
        if (context.strictConfigValidation) {
            throw IllegalArgumentException(message)
        }
        context.warnings.add(message)
    }

    private fun resolvePlacementRoomId(
        placement: SmeditItemPlacementRequest,
        roomsById: Map<Int, RoomInfo>,
    ): Int {
        placement.roomId?.let { roomId ->
            require(roomsById.containsKey(roomId)) {
                "Unknown roomId 0x${roomId.toString(16).uppercase()} for item '${placement.item}'."
            }
            return roomId
        }

        val roomRef = placement.room?.trim().orEmpty()
        require(roomRef.isNotEmpty()) {
            "Item '${placement.item}' requires roomId or room."
        }

        val roomIdCandidates = parseRoomReferences(roomRef)
        roomIdCandidates.firstOrNull(roomsById::containsKey)?.let { roomId ->
            return roomId
        }
        if (roomIdCandidates.isNotEmpty()) {
            throw IllegalArgumentException(
                "Unknown room '$roomRef' for item '${placement.item}'."
            )
        }

        val key = lookupKey(roomRef)
        val room = roomsById.values.firstOrNull {
            key == lookupKey(it.handle) || key == lookupKey(it.name)
        } ?: throw IllegalArgumentException("Unknown room '$roomRef' for item '${placement.item}'.")
        return room.getRoomIdAsInt()
    }

    private fun parseRoomReferences(roomRef: String): List<Int> {
        val trimmed = roomRef.trim()
        val hex = trimmed.removePrefix("0x").removePrefix("0X")
        if (trimmed.startsWith("0x", ignoreCase = true)) {
            return listOfNotNull(hex.toIntOrNull(16))
        }
        return buildList {
            hex.takeIf { it.all { char -> char.isDigitOrHexLetter() } }
                ?.toIntOrNull(16)
                ?.let(::add)
            trimmed.toIntOrNull()?.let(::add)
        }.distinct()
    }

    private fun nextItemParam(usedParams: MutableSet<Int>): Int {
        var candidate = 0x51
        while (candidate in usedParams && candidate <= 0xFFFF) candidate++
        require(candidate <= 0xFFFF) {
            "No free item collection parameters remain."
        }
        usedParams.add(candidate)
        return candidate
    }

    private fun Char.isDigitOrHexLetter(): Boolean =
        this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    private fun lookupKey(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }

    private fun applyProjectCustomGraphics(
        gfx: TilesetGfxData,
        context: ApplyContext,
    ): List<SmeditAppliedPatchReport> {
        val applied = mutableListOf<SmeditAppliedPatchReport>()

        val beforeTilesetRecords = context.patchWrites.size
        val beforeTilesetBytes = context.patchWrites.totalByteCount()
        context.withOwner("project:tileset-palettes") {
            applyTilesetPaletteOverrides(gfx, context)
        }
        val tilesetRecords = context.patchWrites.size - beforeTilesetRecords
        val tilesetBytes = context.patchWrites.totalByteCount() - beforeTilesetBytes
        if (tilesetRecords > 0) {
            applied.add(
                SmeditAppliedPatchReport(
                    identifier = "project_tileset_palettes",
                    name = "Project Tileset Palettes",
                    source = "project",
                    writes = tilesetRecords,
                    bytes = tilesetBytes,
                )
            )
        }

        val beforeSpriteRecords = context.patchWrites.size
        val beforeSpriteBytes = context.patchWrites.totalByteCount()
        context.withOwner("project:sprite-palettes") {
            applySpritePaletteOverrides(gfx, context)
        }
        val spriteRecords = context.patchWrites.size - beforeSpriteRecords
        val spriteBytes = context.patchWrites.totalByteCount() - beforeSpriteBytes
        if (spriteRecords > 0) {
            applied.add(
                SmeditAppliedPatchReport(
                    identifier = "project_sprite_palettes",
                    name = "Project Sprite Palettes",
                    source = "project",
                    writes = spriteRecords,
                    bytes = spriteBytes,
                )
            )
        }

        return applied
    }

    private fun applyTilesetPaletteOverrides(
        gfx: TilesetGfxData,
        context: ApplyContext,
    ) {
        if (gfx.palettes.isEmpty()) return

        val writer = createTilesetPaletteWriter(
            context = context,
            missingRomMessage = "Tileset palette overrides require --rom because compressed palette pointers and free space are ROM-dependent.",
        ) ?: throw IllegalArgumentException(
            "Tileset palette overrides require --rom because compressed palette pointers and free space are ROM-dependent."
        )

        for ((tilesetKey, paletteBase64) in gfx.palettes) {
            val tilesetId = tilesetKey.toIntOrNull()
            if (tilesetId == null || tilesetId !in 0 until TileGraphics.NUM_TILESETS) {
                throw IllegalArgumentException("Tileset palette '$tilesetKey' is not a valid tileset id.")
            }

            val rawPalette = try {
                Base64.getDecoder().decode(paletteBase64)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("Tileset $tilesetId palette is not valid base64: ${e.message}", e)
            }
            if (rawPalette.size != TILESET_PALETTE_BYTES) {
                throw IllegalArgumentException(
                    "Tileset $tilesetId palette has ${rawPalette.size} bytes; expected $TILESET_PALETTE_BYTES."
                )
            }

            val warningCount = context.warnings.size
            val target = resolveTilesetPaletteTarget(writer, tilesetId, context)
            if (target == null) {
                val detail = context.warnings.drop(warningCount).lastOrNull()
                    ?: "Tileset $tilesetId palette target could not be resolved."
                throw IllegalArgumentException(detail)
            }
            writeTilesetPalette(writer, target, rawPalette, context)
        }
    }

    private fun applyColorizeRequest(
        colorize: SmeditColorizeRequest,
        context: ApplyContext,
    ): SmeditAppliedPatchReport? {
        val effectId = colorize.effect.trim()
        if (effectId.isBlank()) {
            reportValidationIssue(context, "colorize.effect must not be blank.")
            return null
        }
        val effect = PaletteEffects.findEffect(effectId)
        if (effect == null) {
            reportValidationIssue(
                context,
                "Unknown colorize effect '$effectId'. Valid effects: ${PaletteEffects.EFFECTS.joinToString { it.id }}.",
            )
            return null
        }
        if (!colorize.includeTilesets && !colorize.includeSprites) {
            reportValidationIssue(context, "colorize must include tilesets, sprites, or both.")
            return null
        }
        if (context.outputRom == null || context.parser == null) {
            reportValidationIssue(context, "colorize requires --rom because palette effects must read base ROM palette data.")
            return null
        }

        val random = colorize.seed?.let(::Random)
        val beforeRecords = context.patchWrites.size
        val beforeBytes = context.patchWrites.totalByteCount()
        if (colorize.includeTilesets) {
            applyTilesetPaletteColorize(effect, colorize, context, random)
        }
        if (colorize.includeSprites) {
            applySpritePaletteColorize(effect, colorize, context, random)
        }

        val writes = context.patchWrites.size - beforeRecords
        if (writes == 0) return null

        return SmeditAppliedPatchReport(
            identifier = "colorize",
            name = "Colorize Palettes (${effect.name}${colorize.seed?.let { ", seed $it" } ?: ""})",
            source = "request",
            configType = "colorize",
            writes = writes,
            bytes = context.patchWrites.totalByteCount() - beforeBytes,
        )
    }

    private fun applyProjectRoomEdits(
        project: SmEditProject,
        context: ApplyContext,
        identifier: String = "project_room_edits",
        name: String = "Project Room Edits",
        source: String = "project",
    ): List<SmeditAppliedPatchReport> {
        val rom = context.outputRom
        val parser = context.parser
        if (!ProjectRoomExporter.hasRoomEdits(project)) {
            return emptyList()
        }
        if (rom == null || parser == null) {
            context.warnings.add(
                "Project room edits require --rom because room data is compressed and pointer-based."
            )
            return emptyList()
        }

        val beforeRecords = context.patchWrites.size
        val beforeBytes = context.patchWrites.totalByteCount()
        val beforeRom = rom.copyOf()
        val roomsPatched = linkedSetOf<String>()
        try {
            val beforeRooms = rom.copyOf()
            val plannedRooms = beforeRooms.copyOf()
            val owner = "room-graph:$identifier"
            val rootAllocator = requireNotNull(context.freeSpaceAllocator) {
                "ROM free-space allocator is unavailable"
            }
            val planningAllocator = rootAllocator.forkForPlanning(plannedRooms)
            val roomExportResult = ProjectRoomExporter(
                    project = project,
                    romParser = RomParser(plannedRooms),
                    romData = plannedRooms,
                    roomAreaOverrides = project.rooms.mapNotNull { (key, edits) ->
                        val roomId = key.toIntOrNull(16) ?: return@mapNotNull null
                        edits.roomHeaderChange?.area?.let { roomId to it }
                    }.toMap(),
                    extraItemPlmIds = itemPlmIds,
                    freeSpaceAllocator = planningAllocator.scoped(
                        owner = owner,
                        kind = RomSegmentKind.ROOM_DATA,
                        idPrefix = owner,
                        constraint = "Each native room pointer retains its bank-specific width and bank",
                    ),
                    onLog = { message ->
                        if (message.startsWith("WARN") || message.startsWith("ERROR")) {
                            context.warnings.add(message)
                        }
                    },
            ).exportRooms()
            context.writePlan.addPlannedImage(
                before = beforeRooms,
                planned = plannedRooms,
                allocations = roomExportResult.allocations,
                owner = owner,
                label = "$name project room graph",
                kind = RomWriteKind.ROOM,
                overlapPolicy = RomOverlapPolicy.ALLOW_SAME_OWNER,
            )
            rootAllocator.adoptPlanning(planningAllocator, roomExportResult.allocations)
            MapExplorationSave.install(RomParser(beforeRooms), project.rooms.values.map { it.roomId },
                roomExportResult.newRoomIds.values, context.writePlan, rootAllocator)
            context.newRoomIds.addAll(roomExportResult.newRoomIds.values)
            context.projectRoomIds.putAll(roomExportResult.newRoomIds)
            roomsPatched.addAll(roomExportResult.roomsPatched)
        } catch (e: ProjectRoomExportException) {
            throw IllegalStateException("Project room edits could not be written safely: ${e.message}", e)
        }
        val roomWrites = diffPatchWrites(beforeRom, rom, context.romHeaderOffset)
        context.patchWrites.addAll(roomWrites)
        context.appliedWriteCount += roomWrites.size

        val writes = context.patchWrites.size - beforeRecords
        if (writes == 0) return emptyList()

        return listOf(
            SmeditAppliedPatchReport(
                identifier = identifier,
                name = name,
                source = source,
                writes = writes,
                bytes = context.patchWrites.totalByteCount() - beforeBytes,
            )
        ).also {
            if (roomsPatched.isEmpty()) {
                context.warnings.add("Project room edits were present but no room data could be written.")
            }
        }
    }

    private fun applyProjectMinimapEdits(
        project: SmEditProject,
        context: ApplyContext,
    ): List<SmeditAppliedPatchReport> {
        if (project.minimapEdits.isEmpty() && project.mapStationEdits.isEmpty()) return emptyList()
        val rom = context.outputRom
        val parser = context.parser
        if (rom == null || parser == null) {
            context.warnings.add("Project minimap and map-station edits require --rom.")
            return emptyList()
        }

        val beforeRecords = context.patchWrites.size
        val beforeBytes = context.patchWrites.totalByteCount()
        for ((areaKey, edits) in project.minimapEdits.toSortedMap()) {
            val area = areaKey.toIntOrNull()
                ?: throw IllegalArgumentException("Invalid minimap area key '$areaKey'.")
            require(area in 0 until com.supermetroid.editor.rom.MinimapData.NUM_AREAS) {
                "Invalid minimap area $area; expected 0-6."
            }
            var data = parser.readMinimapTiles(area)
            for (edit in edits) {
                require(edit.x in 0 until com.supermetroid.editor.rom.MinimapData.MAP_WIDTH &&
                    edit.y in 0 until com.supermetroid.editor.rom.MinimapData.MAP_HEIGHT
                ) { "Minimap edit ($area:${edit.x},${edit.y}) is outside the 64x32 map." }
                require(edit.tileWord in 0..0xFFFF) {
                    "Minimap tile word ${edit.tileWord} at ($area:${edit.x},${edit.y}) is outside 0x0000-0xFFFF."
                }
                data = data.withTile(edit.x, edit.y, edit.tileWord)
            }
            for ((offset, byte) in parser.writeMinimapTiles(data)) {
                if (rom[offset] != byte) context.withOwner("minimap:project") {
                    writeBytes(
                        context,
                        context.fileToPcOffset(offset),
                        listOf(byte.toInt() and 0xFF),
                        "Minimap area $area",
                        kind = RomWriteKind.MINIMAP,
                    )
                }
            }
        }

        for ((areaKey, edits) in project.mapStationEdits.toSortedMap()) {
            val area = areaKey.toIntOrNull()
                ?: throw IllegalArgumentException("Invalid map-station area key '$areaKey'.")
            require(area in 0 until com.supermetroid.editor.rom.MinimapData.NUM_AREAS) {
                "Invalid map-station area $area; expected 0-6."
            }
            var data = parser.readMapStationData(area)
            for (edit in edits) {
                require(edit.x in 0 until com.supermetroid.editor.rom.MinimapData.MAP_WIDTH &&
                    edit.y in 0 until com.supermetroid.editor.rom.MinimapData.MAP_HEIGHT
                ) { "Map-station edit ($area:${edit.x},${edit.y}) is outside the 64x32 map." }
                if (data.isRevealed(edit.x, edit.y) != edit.revealed) {
                    data = data.withToggle(edit.x, edit.y)
                }
            }
            for ((offset, byte) in parser.writeMapStationData(data)) {
                if (rom[offset] != byte) context.withOwner("minimap:project") {
                    writeBytes(
                        context,
                        context.fileToPcOffset(offset),
                        listOf(byte.toInt() and 0xFF),
                        "Map-station area $area",
                        kind = RomWriteKind.MINIMAP,
                    )
                }
            }
        }

        val recordCount = context.patchWrites.size - beforeRecords
        if (recordCount == 0) return emptyList()
        context.appliedWriteCount += recordCount
        return listOf(
            SmeditAppliedPatchReport(
                identifier = "project_minimap_edits",
                name = "Project Minimap Edits",
                source = "project",
                writes = recordCount,
                bytes = context.patchWrites.totalByteCount() - beforeBytes,
            )
        )
    }

    private fun applyTilesetPaletteColorize(
        effect: PaletteEffects.EffectDef,
        colorize: SmeditColorizeRequest,
        context: ApplyContext,
        random: Random?,
    ) {
        val writer = createTilesetPaletteWriter(
            context = context,
            missingRomMessage = "colorize tilesets requires --rom because tileset palettes are compressed and pointer-based.",
        ) ?: return
        val tilesets = resolveColorizeTilesets(colorize, context) ?: return
        val snapshots = tilesets.mapNotNull { tilesetId ->
            val target = resolveTilesetPaletteTarget(writer, tilesetId, context) ?: return@mapNotNull null
            val decompressed = runCatching { writer.parser.decompressLZ2WithSize(target.paletteSnes).first }.getOrNull()
            if (decompressed == null || decompressed.size < TILESET_PALETTE_BYTES) {
                context.warnings.add("Tileset $tilesetId palette could not be decompressed for colorize.")
                return@mapNotNull null
            }
            TilesetPaletteSnapshot(
                target = target,
                rawPalette = decompressed.copyOfRange(0, TILESET_PALETTE_BYTES),
            )
        }

        for (snapshot in snapshots) {
            val colors = SpritePalettes.bytesToColors(snapshot.rawPalette)
            PaletteEffects.applyEffect(effect, colors, random)
            writeTilesetPalette(
                writer = writer,
                target = snapshot.target,
                rawPalette = SpritePalettes.colorsToBytes(colors),
                context = context,
            )
        }
    }

    private fun applySpritePaletteColorize(
        effect: PaletteEffects.EffectDef,
        colorize: SmeditColorizeRequest,
        context: ApplyContext,
        random: Random?,
    ) {
        val rom = context.outputRom ?: return
        val regions = resolveColorizeSpriteRegions(colorize, context) ?: return
        for (region in regions) {
            val fileOffset = context.pcToFileOffset(region.offset)
            if (fileOffset < 0 || fileOffset + region.byteSize > rom.size) {
                context.warnings.add("Sprite palette '${region.id}' is out of ROM range.")
                continue
            }
            val colors = readSpritePaletteColors(rom, fileOffset, region)
            if (colors == null) {
                context.warnings.add("Sprite palette '${region.id}' could not be read for colorize.")
                continue
            }
            PaletteEffects.applyEffect(effect, colors, random)
            writeBytes(context, region.offset, SpritePalettes.colorsToBytes(colors).toIntList(), "colorize ${region.name}")
        }
    }

    private fun resolveColorizeTilesets(
        colorize: SmeditColorizeRequest,
        context: ApplyContext,
    ): List<Int>? {
        if (colorize.tilesets.isEmpty()) return (0 until TileGraphics.NUM_TILESETS).toList()

        val invalid = colorize.tilesets.filter { it !in 0 until TileGraphics.NUM_TILESETS }.distinct()
        if (invalid.isNotEmpty()) {
            reportValidationIssue(context, "colorize.tilesets contains invalid tileset id(s): ${invalid.joinToString()}.")
            return null
        }
        return colorize.tilesets.distinct()
    }

    private fun resolveColorizeSpriteRegions(
        colorize: SmeditColorizeRequest,
        context: ApplyContext,
    ): List<SpritePalettes.PaletteRegion>? {
        if (colorize.spriteRegions.isEmpty()) return SpritePalettes.REGIONS

        val regions = mutableListOf<SpritePalettes.PaletteRegion>()
        val invalid = mutableListOf<String>()
        for (regionId in colorize.spriteRegions.distinct()) {
            val region = SpritePalettes.findRegion(regionId)
            if (region == null) invalid.add(regionId) else regions.add(region)
        }
        if (invalid.isNotEmpty()) {
            reportValidationIssue(context, "colorize.spriteRegions contains unknown region id(s): ${invalid.joinToString()}.")
            return null
        }
        return regions
    }

    private fun readSpritePaletteColors(
        rom: ByteArray,
        fileOffset: Int,
        region: SpritePalettes.PaletteRegion,
    ): IntArray? {
        if (fileOffset < 0 || fileOffset + region.byteSize > rom.size) return null
        val colors = IntArray(region.colorCount)
        for (i in 0 until region.colorCount) {
            val addr = fileOffset + i * 2
            colors[i] = (rom[addr].toInt() and 0xFF) or ((rom[addr + 1].toInt() and 0xFF) shl 8)
        }
        return colors
    }

    private fun createTilesetPaletteWriter(
        context: ApplyContext,
        missingRomMessage: String,
    ): TilesetPaletteWriter? {
        val rom = context.outputRom
        val parser = context.parser
        if (rom == null || parser == null) {
            context.warnings.add(missingRomMessage)
            return null
        }

        return TilesetPaletteWriter(
            rom = rom,
            parser = parser,
            tableFileOffset = parser.snesToPc(TileGraphics.TILESET_TABLE_SNES),
            allocator = requireNotNull(context.freeSpaceAllocator) {
                "ROM free-space allocator is unavailable"
            }.scoped(
                owner = "graphics:${context.currentOwner}",
                kind = RomSegmentKind.GRAPHICS,
                idPrefix = "graphics:${context.currentOwner}",
                constraint = "Tileset palette consumers require a complete LoROM pointer",
            ),
        )
    }

    private fun resolveTilesetPaletteTarget(
        writer: TilesetPaletteWriter,
        tilesetId: Int,
        context: ApplyContext,
    ): TilesetPaletteTarget? {
        val entryFileOffset = writer.tableFileOffset + tilesetId * TILESET_TABLE_ENTRY_BYTES
        if (entryFileOffset < 0 || entryFileOffset + TILESET_TABLE_ENTRY_BYTES > writer.rom.size) {
            context.warnings.add("Tileset $tilesetId table entry is out of ROM range.")
            return null
        }

        val paletteSnes = readU24(writer.rom, entryFileOffset + TILESET_PALETTE_PTR_OFFSET)
        val paletteFileOffset = runCatching { writer.parser.snesToPc(paletteSnes) }.getOrNull()
        if (paletteFileOffset == null || paletteFileOffset !in writer.rom.indices) {
            context.warnings.add("Tileset $tilesetId palette pointer is out of ROM range.")
            return null
        }

        val originalSize = runCatching { writer.parser.decompressLZ2WithSize(paletteSnes).second }.getOrNull()
        if (originalSize == null || paletteFileOffset + originalSize > writer.rom.size) {
            context.warnings.add("Tileset $tilesetId original palette could not be decompressed safely.")
            return null
        }

        return TilesetPaletteTarget(
            tilesetId = tilesetId,
            entryPc = context.fileToPcOffset(entryFileOffset),
            paletteSnes = paletteSnes,
            palettePc = context.fileToPcOffset(paletteFileOffset),
            originalSize = originalSize,
        )
    }

    private fun writeTilesetPalette(
        writer: TilesetPaletteWriter,
        target: TilesetPaletteTarget,
        rawPalette: ByteArray,
        context: ApplyContext,
    ) {
        val compressed = LZ5Compressor.compress(rawPalette)
        val sharedPointer = (0 until TileGraphics.NUM_TILESETS).sumOf { tilesetId ->
            listOf(0, 3, 6).count { fieldOffset ->
                val pointerOffset = writer.tableFileOffset + tilesetId * TILESET_TABLE_ENTRY_BYTES + fieldOffset
                pointerOffset + 2 < writer.rom.size && readU24(writer.rom, pointerOffset) == target.paletteSnes
            }
        } > 1
        if (compressed.size <= target.originalSize && !sharedPointer) {
            writeBytes(
                context = context,
                offset = target.palettePc,
                bytes = (compressed + ByteArray(target.originalSize - compressed.size) { 0xFF.toByte() }).toIntList(),
                label = "tileset ${target.tilesetId} palette",
                overlapPolicy = RomOverlapPolicy.ALLOW_IDENTICAL,
            )
            return
        }

        val allocation = writer.allocator.allocatePalette(
            parser = writer.parser,
            romSize = writer.rom.size,
            originalSnesAddress = target.paletteSnes,
            compressed = compressed,
            tilesetId = target.tilesetId,
        )
        if (allocation == null) {
            throw IllegalArgumentException(
                "Tileset ${target.tilesetId} palette needs a private ${compressed.size}-byte allocation " +
                    (if (sharedPointer) "because its source pointer is shared" else "because it exceeds ${target.originalSize} bytes") +
                    ", and no free space was found."
            )
        }

        writeBytes(
            context,
            context.fileToPcOffset(allocation.pcOffset),
            compressed.toIntList(),
            "tileset ${target.tilesetId} relocated palette",
            overlapPolicy = RomOverlapPolicy.ALLOW_IDENTICAL,
        )
        writeBytes(
            context,
            target.entryPc + TILESET_PALETTE_PTR_OFFSET,
            u24Bytes(allocation.snesAddress),
            "tileset ${target.tilesetId} palette pointer",
            overlapPolicy = RomOverlapPolicy.ALLOW_IDENTICAL,
        )
    }

    private fun applySpritePaletteOverrides(
        gfx: TilesetGfxData,
        context: ApplyContext,
    ) {
        if (gfx.spritePalettes.isEmpty()) return

        val fixedWrites = SpritePalettes.projectOverrideIds(gfx.spritePalettes).mapNotNull { regionId ->
            if (regionId.startsWith(ENEMY_PALETTE_PREFIX)) return@mapNotNull null
            val region = requireNotNull(SpritePalettes.findRegion(regionId)) {
                "Sprite palette '$regionId' is not a known fixed palette region."
            }
            SpritePalettes.projectOverrideBytes(context.outputRom, gfx.spritePalettes, region)?.let { region to it }
        }
        for ((region, bytes) in fixedWrites) {
            writeBytes(context, region.offset, bytes.toIntList(), region.name)
        }
        for ((regionId, paletteBase64) in gfx.spritePalettes) {
            if (regionId.startsWith(ENEMY_PALETTE_PREFIX)) {
                applyEnemyPaletteOverride(regionId, paletteBase64, context)
            }
        }
    }

    private fun applyEnemyPaletteOverride(
        regionId: String,
        paletteBase64: String,
        context: ApplyContext,
    ) {
        val rom = context.outputRom
        if (rom == null) {
            throw IllegalArgumentException(
                "Enemy palette '$regionId' requires --rom because the palette pointer is species-dependent."
            )
        }

        val speciesHex = regionId.removePrefix(ENEMY_PALETTE_PREFIX)
        val speciesId = speciesHex.toIntOrNull(16)
        if (speciesId == null) {
            throw IllegalArgumentException("Enemy palette '$regionId' has an invalid species id.")
        }

        val rawBytes = try {
            Base64.getDecoder().decode(paletteBase64)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Enemy palette $speciesHex is not valid base64: ${e.message}", e)
        }
        if (rawBytes.size != ENEMY_PALETTE_BYTES) {
            throw IllegalArgumentException(
                "Enemy palette $speciesHex has ${rawBytes.size} bytes; expected $ENEMY_PALETTE_BYTES."
            )
        }

        val headerPc = context.snesToPc(RomConstants.BANK_ENEMY_AI or speciesId)
        val headerFileOffset = context.pcToFileOffset(headerPc)
        if (headerFileOffset < 0 || headerFileOffset + ENEMY_HEADER_AI_BANK_OFFSET >= rom.size) {
            throw IllegalArgumentException("Enemy palette $speciesHex has an invalid species header.")
        }

        val palettePtr = readU16(rom, headerFileOffset + ENEMY_HEADER_PALETTE_PTR_OFFSET)
        val aiBank = readU8(rom, headerFileOffset + ENEMY_HEADER_AI_BANK_OFFSET)
        val paletteSnes = (aiBank shl 16) or (palettePtr and 0xFFFF)
        val palettePc = context.snesToPc(paletteSnes)
        val paletteFileOffset = context.pcToFileOffset(palettePc)
        if (paletteFileOffset < 0 || paletteFileOffset + ENEMY_PALETTE_BYTES > rom.size) {
            throw IllegalArgumentException("Enemy palette $speciesHex resolved outside ROM bounds.")
        }

        writeBytes(context, palettePc, rawBytes.toIntList(), "enemy palette $speciesHex")
    }

    private fun createRequestPatch(key: String, request: SmeditPatchRequest): PatchEntry {
        val resolvedKey = SmeditPatchCatalog.resolvePatchKey(key)
        val configType = request.configType ?: resolvedKey.takeIf { it in SmeditPatchCatalog.supportedConfigTypes() }
        return PatchEntry(
            SmPatch(
                id = if (configType != null) "config_$configType" else resolvedKey,
                name = resolvedKey.replace('_', ' ').replaceFirstChar { it.uppercase() },
                enabled = request.enabled,
                configType = configType,
            ),
            "request",
        )
    }

    private fun applyConfigPatch(
        patch: SmPatch,
        context: ApplyContext,
    ): String? =
        if (patch.configType in setOf(CERES_ESCAPE_CONFIG_TYPE, ZEBES_ESCAPE_CONFIG_TYPE, BOMB_CONFIG_TYPE, FANFARE_CONFIG_TYPE, CONTROLLER_CONFIG_TYPE) &&
            patch.configValue == null && patch.configData.isNullOrEmpty()) patch.configType else when (patch.configType) {
            BeamAmmoPatch.CONFIG_TYPE -> BeamAmmoPatch.CONFIG_TYPE // Encoded with the bundled writes.
            LongBeamPatch.CONFIG_TYPE -> LongBeamPatch.CONFIG_TYPE
            AutoChargePatch.CONFIG_TYPE -> AutoChargePatch.CONFIG_TYPE
            SteadyShotPatch.CONFIG_TYPE -> SteadyShotPatch.CONFIG_TYPE
            in ChargeUpgradesPatch.configTypes -> patch.configType
            GtCodePatch.CONFIG_TYPE -> GtCodePatch.CONFIG_TYPE
            CERES_ESCAPE_CONFIG_TYPE -> {
                val data = patch.configData
                val totalSecs = (
                    patch.configValue
                        ?: data?.get("seconds")
                        ?: data?.get("total_seconds")
                        ?: data?.get("totalSeconds")
                        ?: 60
                    ).coerceIn(15, 600)
                val mins = totalSecs / 60
                val secs = totalSecs % 60
                val minsBcd = ((mins / 10) shl 4) or (mins % 10)
                val secsBcd = ((secs / 10) shl 4) or (secs % 10)
                val value = (minsBcd shl 8) or secsBcd
                writeWord(context, context.snesToPc(CERES_TIMER_OPERAND_SNES), value, "Ceres escape timer")
                CERES_ESCAPE_CONFIG_TYPE
            }
            ZEBES_ESCAPE_CONFIG_TYPE -> {
                val data = patch.configData
                val totalSecs = (
                    patch.configValue
                        ?: data?.get("seconds")
                        ?: data?.get("total_seconds")
                        ?: data?.get("totalSeconds")
                        ?: ZEBES_ESCAPE_DEFAULT_SECONDS
                    ).coerceIn(ZEBES_ESCAPE_MIN_SECONDS, ZEBES_ESCAPE_MAX_SECONDS)
                val mins = totalSecs / 60
                val secs = totalSecs % 60
                val minsBcd = ((mins / 10) shl 4) or (mins % 10)
                val secsBcd = ((secs / 10) shl 4) or (secs % 10)
                val value = (minsBcd shl 8) or secsBcd
                writeWord(context, context.snesToPc(ZEBES_TIMER_OPERAND_SNES), value, "Zebes escape timer")
                ZEBES_ESCAPE_CONFIG_TYPE
            }
            SHORT_CHARGE_CONFIG_TYPE -> {
                val model = com.supermetroid.editor.rom.ShortChargePatch
                model.requestedStages(patch.configValue, patch.configData)?.let { stages ->
                    val words = model.encode(stages, context.outputRom?.let(model::read) ?: model.defaults)
                    words.forEachIndexed { index, value -> writeWord(context, model.pc(model.TABLE_SNES) + index * 2,
                        value, "Short Charge native counter/timer table") }
                }
                SHORT_CHARGE_CONFIG_TYPE
            }
            BOMB_CONFIG_TYPE -> {
                val data = patch.configData
                val defaults = if (context.outputRom != null) bombDefaults(context) else BombDefaults.vanilla()
                val maxActive = (data?.get(BOMB_MAX_ACTIVE_KEY) ?: defaults.hardCap)
                    .coerceIn(1, BOMB_MAX_PROJECTILE_SLOTS)
                val fuseFrames = (data?.get(BOMB_FUSE_FRAMES_KEY) ?: defaults.fuseFrames)
                    .coerceIn(1, 9999)
                val cooldownFrames = (
                    data?.get(BOMB_COOLDOWN_FRAMES_KEY)
                        ?: calculateBombCooldownForConfig(maxActive, fuseFrames, defaults.cooldownFrames)
                    ).coerceIn(0, 255)
                val explosionDelay = (data?.get(BOMB_EXPLOSION_FRAME_DELAY_KEY) ?: defaults.explosionFrameDelay)
                    .coerceIn(1, 255)

                if (data?.containsKey(BOMB_MAX_ACTIVE_KEY) == true) writeWord(context, BOMB_ACTIVE_HARD_CAP_OPERAND_PC, maxActive, "Bomb hard cap")
                if (data?.containsKey(BOMB_COOLDOWN_FRAMES_KEY) == true || data?.containsKey(BOMB_MAX_ACTIVE_KEY) == true) writeByte(context, BOMB_COOLDOWN_PC, cooldownFrames, "Bomb cooldown")
                if (data?.containsKey(BOMB_FUSE_FRAMES_KEY) == true) writeWord(context, BOMB_FUSE_TIMER_PC, fuseFrames, "Bomb fuse")
                if (data?.containsKey(BOMB_EXPLOSION_FRAME_DELAY_KEY) == true) writeWord(context, BOMB_EXPLOSION_FRAME_DELAY_OPERAND_PC, explosionDelay, "Bomb explosion delay")
                BOMB_CONFIG_TYPE
            }
            FANFARE_CONFIG_TYPE -> {
                val data = patch.configData
                val defaultFrames = context.readWordOrNull(FANFARE_MESSAGE_BOX_WAIT_PC)
                    ?: FANFARE_DEFAULT_FRAMES
                val frames = (data?.get(FANFARE_FRAMES_KEY) ?: defaultFrames)
                    .coerceIn(FANFARE_MIN_FRAMES, FANFARE_MAX_FRAMES)
                writeWord(context, FANFARE_MESSAGE_BOX_WAIT_PC, frames, "Fanfare message wait")
                for (offset in FANFARE_MUSIC_RESUME_DELAY_PCS) {
                    writeWord(context, offset, frames, "Fanfare music resume")
                }
                FANFARE_CONFIG_TYPE
            }
            BEAM_DAMAGE_CONFIG_TYPE -> {
                applyBeamDamagePatch(patch, context)
                BEAM_DAMAGE_CONFIG_TYPE
            }
            ENEMY_STATS_CONFIG_TYPE -> {
                applyEnemyStatsPatch(patch, context)
                ENEMY_STATS_CONFIG_TYPE
            }
            ENEMY_DROPS_CONFIG_TYPE -> {
                applyEnemyDropsPatch(patch, context)
                ENEMY_DROPS_CONFIG_TYPE
            }
            ENEMY_VULN_CONFIG_TYPE -> {
                applyEnemyVulnerabilityPatch(patch, context)
                ENEMY_VULN_CONFIG_TYPE
            }
            BabyMetroidPatch.CONFIG_TYPE -> {
                applyBabyMetroidPatch(patch, context)
                BabyMetroidPatch.CONFIG_TYPE
            }
            BOSS_STATS_CONFIG_TYPE -> {
                applyBossStatsPatch(patch, context)
                BOSS_STATS_CONFIG_TYPE
            }
            SAMUS_PHYSICS_CONFIG_TYPE -> {
                applySamusPhysicsPatch(patch, context)
                SAMUS_PHYSICS_CONFIG_TYPE
            }
            CONTROLLER_CONFIG_TYPE -> {
                applyControllerConfigPatch(patch, context)
                CONTROLLER_CONFIG_TYPE
            }
            EnvironmentalDamagePatch.CONFIG_TYPE -> {
                applyEnvironmentalDamagePatch(patch, context)
                EnvironmentalDamagePatch.CONFIG_TYPE
            }
            else -> {
                val configType = patch.configType
                if (configType != null && configType in HEADLESS_BOSS_BEHAVIOR_BY_CONFIG_TYPE) {
                    applyBossBehaviorPatch(configType, patch, context)
                    configType
                } else {
                    null
                }
            }
        }

    private fun validateConfigPatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val configType = patch.configType ?: return
        if (configType in ChargeUpgradesPatch.configTypes || configType in setOf(
                BeamAmmoPatch.CONFIG_TYPE, LongBeamPatch.CONFIG_TYPE, AutoChargePatch.CONFIG_TYPE,
                SteadyShotPatch.CONFIG_TYPE, GtCodePatch.CONFIG_TYPE,
            )) return // Validated while encoding bundled writes.
        val data = patch.configData ?: return
        if (data.isEmpty()) return

        val schema = SmeditPatchCatalog.configSchema(configType) ?: return
        val fieldsByKey = schema.fields.associateBy { it.key }
        val ignoredLegacyKeys = if (configType == EnvironmentalDamagePatch.CONFIG_TYPE) {
            setOf(EnvironmentalDamagePatch.LEGACY_ALL_ROOMS_HEATED_KEY)
        } else {
            emptySet()
        }
        val unknownKeys = data.keys.filter { it !in fieldsByKey && it !in ignoredLegacyKeys }.sorted()
        if (unknownKeys.isNotEmpty()) {
            reportConfigValidationIssue(
                context,
                "Config patch '$configType' has unknown config key(s): ${unknownKeys.joinToString()}."
            )
        }

        for ((key, value) in data) {
            val field = fieldsByKey[key] ?: continue
            if (value < field.min || value > field.max) {
                reportConfigValidationIssue(
                    context,
                    "Config patch '$configType' key '$key' value $value is outside ${field.min}..${field.max}; " +
                        "headless build will clamp it."
                )
            }
            val choiceValues = field.choices.map { it.value }.toSet()
            if (choiceValues.isNotEmpty() && value !in choiceValues) {
                val choices = field.choices.joinToString { "${it.label}=0x${it.value.toString(16)}" }
                reportConfigValidationIssue(
                    context,
                    "Config patch '$configType' key '$key' value 0x${value.toString(16)} is not one of: $choices."
                )
            }
        }
    }

    private fun reportConfigValidationIssue(
        context: ApplyContext,
        message: String,
    ) {
        reportValidationIssue(context, message)
    }

    private fun reportValidationIssue(
        context: ApplyContext,
        message: String,
    ) {
        if (context.strictConfigValidation) {
            throw IllegalArgumentException(message)
        }
        context.warnings.add(message)
    }

    private fun applyBeamDamagePatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        for (beam in HEADLESS_BEAMS) {
            val damage = data[beam.key]?.coerceIn(0, 0xFFFF)
            val charged = data["${beam.key}_charged"] ?: damage?.let { it * 3 }
            if (charged != null && charged !in 0..0xFFFF) reportConfigValidationIssue(context,
                "${beam.key}: charged damage exceeds a 16-bit word; specify ${beam.key}_charged explicitly. Lenient builds clamp it.")
            if (damage != null) writeWord(context, context.snesToPc(beam.snesAddress), damage, "Beam damage ${beam.key}")
            if (charged != null) writeWord(context, context.snesToPc(beam.chargedSnesAddress), charged.coerceIn(0, 0xFFFF), "Charged beam damage ${beam.key}")
        }
    }

    private fun applyEnemyStatsPatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        for (enemy in HEADLESS_ENEMY_DEFS) {
            val enemyHeaderPc = context.snesToPc(RomConstants.BANK_ENEMY_AI or enemy.speciesId)
            val hp = data["${enemy.key}_hp"]
            if (hp != null) {
                writeWord(context, enemyHeaderPc + ENEMY_HEADER_HP_OFFSET, hp.coerceIn(0, 0xFFFF), "Enemy HP ${enemy.key}")
            }

            val damage = data["${enemy.key}_dmg"]
            if (damage != null) {
                writeWord(
                    context,
                    enemyHeaderPc + ENEMY_HEADER_CONTACT_DAMAGE_OFFSET,
                    damage.coerceIn(0, 0xFFFF),
                    "Enemy contact damage ${enemy.key}",
                )
            }

            for (field in ENEMY_HEADER_POINTER_FIELDS) {
                val value = data["${enemy.key}${field.suffix}"] ?: continue
                writeWord(
                    context,
                    enemyHeaderPc + field.offset,
                    value.coerceIn(0, 0xFFFF),
                    "Enemy field ${enemy.key}${field.suffix}",
                )
            }
        }
    }

    private fun applyBossStatsPatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        for (field in HEADLESS_BOSS_STAT_FIELDS) {
            val value = data[field.key]?.coerceIn(0, 0xFFFF) ?: continue
            for (speciesId in field.writeSpeciesIds) {
                val enemyHeaderPc = context.snesToPc(RomConstants.BANK_ENEMY_AI or speciesId)
                writeWord(context, enemyHeaderPc + field.offset, value, "Boss stat ${field.key}")
            }
        }
    }

    private fun applySamusPhysicsPatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        for (field in HEADLESS_PHYSICS_FIELDS) {
            val value = data[field.key]?.coerceIn(0, 255) ?: continue
            writeByte(context, field.pcOffset, value, "Samus physics ${field.key}")
        }
    }

    private fun applyControllerConfigPatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        for (write in com.supermetroid.editor.rom.ControllerBindings.writes(context.outputRom, data)) {
            writeWord(context, write.pc, write.value, "Controller new-save/options-reset default")
        }
    }

    private fun applyEnvironmentalDamagePatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        val perAreaRates = data[EnvironmentalDamagePatch.PER_AREA_RATES_KEY]
            ?.coerceIn(0, 1) == 1
        val temperatureMenu = data[EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY]
            ?.coerceIn(0, 1) == 1
        require(!temperatureMenu || perAreaRates) {
            "The in-game temperature menu requires per-area environmental rates."
        }
        require(!temperatureMenu || context.outputRom != null) {
            "The in-game temperature menu requires --rom so its checked options-menu hooks can be verified."
        }
        if (perAreaRates) {
            val normalizedData = data.toMutableMap().apply {
                this[EnvironmentalDamagePatch.PER_AREA_RATES_KEY] = 1
                EnvironmentalDamagePatch.FIELDS.map { it.key }
                    .plus(EnvironmentalDamagePatch.AREA_RATE_FIELDS.map { it.key })
                    .forEach { key ->
                        val value = this[key] ?: return@forEach
                        this[key] = value.coerceIn(
                            EnvironmentalDamagePatch.MIN_ENERGY_PER_SECOND,
                            EnvironmentalDamagePatch.MAX_ENERGY_PER_SECOND,
                        )
                    }
                EnvironmentalDamagePatch.TEMPERATURE_RATE_FIELDS.forEach { field ->
                    this[field.key]?.let { value ->
                        this[field.key] = value.coerceIn(
                            0,
                            EnvironmentalDamagePatch.MAX_SCALED_ENERGY_PER_SECOND,
                        )
                    }
                }
                (EnvironmentalDamagePatch.TOURIAN_HEAT_OPTION_KEYS + EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY)
                    .forEach { key -> this[key]?.let { this[key] = it.coerceIn(0, 1) } }
            }
            val fallbackFixedRates = EnvironmentalDamagePatch.FIELDS.associate { field ->
                val low = context.readWordOrNull(field.lowWordPc)
                val high = context.readWordOrNull(field.highWordPc)
                field.key to if (low != null && high != null) {
                    EnvironmentalDamagePatch.FixedRate(low, high)
                } else {
                    EnvironmentalDamagePatch.encodeEnergyPerSecond(field.defaultEnergyPerSecond)
                }
            }
            val fallbackRates = fallbackFixedRates.mapValues { (_, fixed) ->
                EnvironmentalDamagePatch.decodeEnergyPerSecond(fixed.lowWord, fixed.highWord)
            }
            val temperatureInstallation = if (temperatureMenu) {
                EnvironmentalTemperatureMenuPatch.build(
                    normalizedData, fallbackFixedRates, patch.temperatureMenuLabel, patch.temperaturePresets,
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
            val hooks = if (context.outputRom == null) {
                context.warnings += "Per-area environmental rates use checked native damage hooks; patch-only mode cannot verify the target ROM bytes."
                EnvironmentalDamagePatch.NATIVE_DAMAGE_HOOKS
            } else {
                EnvironmentalDamagePatch.NATIVE_DAMAGE_HOOKS.map { native ->
                    val actual = List(native.expectedBytes.size) { index ->
                        requireNotNull(context.readByteOrNull(native.pcOffset + index)) {
                            "Environmental damage ${native.key} hook is outside the ROM."
                        }
                    }
                    require(EnvironmentalDamagePatch.isNativeDamageHookCompatible(native.key, actual)) {
                        "Environmental damage ${native.key} hook does not match the supported native instruction shape."
                    }
                    native.copy(expectedBytes = actual)
                }
            }
            for (write in EnvironmentalDamagePatch.perAreaCheckedWrites(
                    config = normalizedData,
                    fallbackRates = fallbackRates,
                    hooks = hooks,
                    fallbackFixedRates = fallbackFixedRates,
                    temperatureRuntime = temperatureRuntime,
                )) {
                if (writeBytes(
                        context = context,
                        offset = write.pcOffset,
                        bytes = write.bytes,
                        label = "Environmental damage per-area rates",
                        expectedBefore = write.expectedBytes,
                    )) {
                    context.appliedWriteCount++
                }
            }
            temperatureInstallation?.let { installation ->
                context.writePlan.claimResource(
                    RomResourceClaim(
                        owner = context.currentOwner,
                        namespace = "wram",
                        start = EnvironmentalTemperatureMenuPatch.TEMPERATURE_WORD,
                        endInclusive = EnvironmentalTemperatureMenuPatch.MAGIC_WORD + 1,
                        label = "Per-save environmental temperature and version",
                    )
                )
                for (write in installation.writes) {
                    if (writeBytes(
                            context = context,
                            offset = write.pcOffset,
                            bytes = write.bytes,
                            label = "Environmental damage in-game temperature menu",
                            expectedBefore = write.expectedBytes,
                            overlapPolicy = RomOverlapPolicy.ALLOW_SAME_OWNER,
                        )) {
                        context.appliedWriteCount++
                    }
                }
            }
            val heatedRegionIndexes = EnvironmentalDamagePatch.heatedRateRegionIndexes(
                config = normalizedData,
                fallbackRates = fallbackRates,
            )
            if (heatedRegionIndexes.isNotEmpty() || temperatureRuntime != null) {
                if (context.outputRom == null) {
                    context.warnings += "Positive per-area heat uses checked vanilla room-load hooks; patch-only mode cannot verify the target ROM bytes."
                }
                for (write in EnvironmentalDamagePatch.perAreaHeatCheckedWrites(
                    heatedRegionIndexes = heatedRegionIndexes,
                    noHeatBabyToMotherBrain = EnvironmentalDamagePatch.tourianNoHeatBabyToMotherBrain(normalizedData),
                    noHeatDuringEscape = EnvironmentalDamagePatch.tourianNoHeatDuringEscape(normalizedData),
                    temperatureRuntime = temperatureRuntime,
                    babyMetroidHeat = EnvironmentalDamagePatch.tourianBabyMetroidHeat(normalizedData),
                )) {
                    if (writeBytes(
                            context = context,
                            offset = write.pcOffset,
                            bytes = write.bytes,
                            label = "Environmental damage per-area heat scope",
                            expectedBefore = write.expectedBytes,
                        )) {
                        context.appliedWriteCount++
                    }
                }
            }
        } else {
            for (field in EnvironmentalDamagePatch.FIELDS) {
                val energyPerSecond = data[field.key]?.coerceIn(
                    EnvironmentalDamagePatch.MIN_ENERGY_PER_SECOND,
                    EnvironmentalDamagePatch.MAX_ENERGY_PER_SECOND,
                ) ?: continue
                val fixedRate = EnvironmentalDamagePatch.encodeEnergyPerSecond(energyPerSecond)
                writeWord(
                    context,
                    field.lowWordPc,
                    fixedRate.lowWord,
                    "Environmental damage ${field.key} fraction",
                )
                writeWord(
                    context,
                    field.highWordPc,
                    fixedRate.highWord,
                    "Environmental damage ${field.key} whole",
                )
            }
        }
    }

    private fun applyBossBehaviorPatch(
        configType: String,
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        val definition = HEADLESS_BOSS_BEHAVIOR_BY_CONFIG_TYPE.getValue(configType)
        for (field in definition.fields) {
            val value = data[field.key] ?: continue
            val coerced = coerceHeadlessBossBehaviorValue(field, value)
            for (snesAddress in field.writeSnesAddresses) {
                writeWord(
                    context,
                    context.snesToPc(snesAddress),
                    coerced,
                    "Boss behavior ${definition.configType}.${field.key}",
                )
            }
        }
    }

    private fun applyBabyMetroidPatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        if (data.isEmpty()) return
        val rom = requireNotNull(context.outputRom) {
            "Baby Metroid uses checked free-space allocations and requires --rom; patch-only output is not supported."
        }
        val parser = requireNotNull(context.parser)
        val allocator = requireNotNull(context.freeSpaceAllocator)
        val before = rom.copyOf()
        BabyMetroidPatch.install(
            config = data,
            parser = parser,
            writePlan = context.writePlan,
            freeSpaceAllocator = allocator,
            owner = context.currentOwner,
            label = patch.name,
        )

        // The managed installer writes through RomWritePlan directly. Mirror
        // its contiguous diff into the headless patch-byte report without
        // replaying or weakening those checked writes.
        var index = context.romHeaderOffset
        while (index < rom.size) {
            if (before[index] == rom[index]) {
                index++
                continue
            }
            val start = index
            while (index < rom.size && before[index] != rom[index]) index++
            context.patchWrites += PatchWrite(
                offset = (start - context.romHeaderOffset).toLong(),
                bytes = (start until index).map { rom[it].toInt() and 0xFF },
                expectedBytes = (start until index).map { before[it].toInt() and 0xFF },
            )
            context.appliedWriteCount++
        }
    }

    private fun applyRoomNamePauseMapPatch(
        entry: PatchEntry,
        project: SmEditProject?,
        context: ApplyContext,
    ): List<SmeditAppliedPatchReport> {
        val rom = context.outputRom
        val parser = context.parser
        if (rom == null || parser == null) {
            context.warnings.add("Room-name pause-map patch requires --rom because it allocates ROM free space.")
            return emptyList()
        }

        val patch = entry.patch
        val result = try {
            RoomNamePauseMapPatch.plan(
                romData = rom,
                snesToPc = parser::snesToPc,
                pcToSnes = parser::pcToSnes,
                rooms = RoomRepository().getAllRooms(),
                overrides = project?.roomNameOverrides ?: emptyMap(),
                alignment = RoomNamePauseMapPatch.RoomNameAlignment.fromConfig(
                    patch.configData?.get(RoomNamePauseMapPatch.CONFIG_ALIGNMENT_KEY)
                ),
                freeSpaceAllocator = context.freeSpaceAllocator?.scoped(
                    owner = "patch:${patch.id}",
                    kind = RomSegmentKind.GENERATED_PATCH,
                    idPrefix = "patch:${patch.id}",
                    constraint = "Pause-map name payload must remain reachable from its checked native hook",
                ),
            )
        } catch (e: Exception) {
            throw IllegalArgumentException("Room-name pause-map patch could not be written safely: ${e.message}", e)
        }
        val logicalWrites = result.writes.map { write ->
            PatchWrite(
                context.fileToPcOffset(write.offset.toInt()).toLong(),
                write.bytes,
                write.expectedBytes,
            )
        }
        logicalWrites.forEachIndexed { index, write ->
            context.writePlan.add(
                    owner = "patch:${patch.id}",
                    label = if (index == 0) "${patch.name} payload" else "${patch.name} hook $index",
                    offset = write.offset.toInt(),
                    bytes = write.bytes,
                    kind = if (index == 0) RomWriteKind.ALLOCATION else RomWriteKind.HOOK,
                    expectedBefore = write.expectedBytes,
            )
        }
        context.patchWrites.addAll(logicalWrites)
        context.appliedWriteCount += result.writes.size
        return listOf(
            SmeditAppliedPatchReport(
                identifier = SmeditPatchCatalog.publicPatchId(patch),
                name = patch.name,
                source = entry.source,
                configType = patch.configType,
                writes = result.writes.size,
                bytes = logicalWrites.totalByteCount(),
            )
        )
    }

    private fun claimPatchResources(context: ApplyContext, patch: SmPatch) {
        val owner = "patch:${patch.id}"
        claimResources(context, owner, patch.name, BeamInventoryPatch.resourcesFor(patch))
        if (patch.configType == ROOM_NAME_PAUSE_MAP_CONFIG_TYPE) {
            context.writePlan.claimResource(
                RomResourceClaim(owner, "rom_hook", 0x10D25, 0x10D28, "Pause-map load hook")
            )
            context.writePlan.claimResource(
                RomResourceClaim(owner, "rom_hook", 0x111DD, 0x111E0, "Pause-map load hook")
            )
            context.writePlan.claimResource(
                RomResourceClaim(owner, "vram", 0x38C0, 0x38EF, "Pause-map room-name row")
            )
        }
    }

    private fun claimResources(
        context: ApplyContext,
        owner: String,
        fallbackLabel: String,
        resources: List<com.supermetroid.editor.data.PatchResourceClaim>,
    ) {
        for (resource in resources) {
            context.writePlan.claimResource(
                RomResourceClaim(
                    owner = owner,
                    namespace = resource.namespace,
                    start = resource.start,
                    endInclusive = resource.endInclusive,
                    label = resource.label.ifBlank { fallbackLabel },
                    access = if (resource.access.equals("shared", ignoreCase = true)) {
                        RomResourceAccess.SHARED
                    } else {
                        RomResourceAccess.EXCLUSIVE
                    },
                    sharedGroup = resource.sharedGroup,
                )
            )
        }
    }

    private fun applyCombinedPerFrameHook(
        patchEntries: List<PatchEntry>,
        context: ApplyContext,
    ): SmeditAppliedPatchReport? {
        val bossPatch = patchEntries.firstOrNull {
            it.patch.enabled && it.patch.configType == BOSS_DEFEATED_CONFIG_TYPE
        }?.patch
        val enabledBosses = bossPatch?.configData
            ?.filterValues { it != 0 }
            ?.keys
            ?.toSet()
            ?: emptySet()
        val hyperBeam = patchEntries.any { it.patch.enabled && it.patch.configType == HYPER_BEAM_CONFIG_TYPE }
        val infiniteBlueSuit = patchEntries.any { it.patch.enabled && it.patch.id == INFINITE_BLUE_SUIT_PATCH_ID }
        val code = buildHeadlessPerFrameHook(enabledBosses, hyperBeam, infiniteBlueSuit)
        if (code.isEmpty()) return null

        for (entry in patchEntries.filter {
            it.patch.enabled && (
                it.patch.configType == BOSS_DEFEATED_CONFIG_TYPE ||
                    it.patch.configType == HYPER_BEAM_CONFIG_TYPE ||
                    it.patch.id == INFINITE_BLUE_SUIT_PATCH_ID
                )
        }) {
            val owner = "patch:${entry.patch.id}"
            context.writePlan.claimResource(
                RomResourceClaim(
                    owner = owner,
                    namespace = "rom_hook",
                    start = PER_FRAME_HOOK_PATCH_PC,
                    endInclusive = PER_FRAME_HOOK_PATCH_PC + PER_FRAME_HOOK_JSL.lastIndex,
                    label = "Combined per-frame hook",
                    access = RomResourceAccess.SHARED,
                    sharedGroup = "combined-per-frame-hook",
                )
            )
            when {
                entry.patch.configType == BOSS_DEFEATED_CONFIG_TYPE -> {
                    val addresses = HEADLESS_BOSS_FLAGS
                        .filter { it.key in enabledBosses }
                        .map { it.wramAddr }
                        .toMutableList()
                    if (enabledBosses.any { it in setOf("phantoon", "ridley") }) addresses += 0xD820
                    if (enabledBosses.any { it in setOf("draygon", "kraid") }) addresses += 0xD821
                    for (address in addresses.distinct()) {
                        context.writePlan.claimResource(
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
                entry.patch.configType == HYPER_BEAM_CONFIG_TYPE -> context.writePlan.claimResource(
                    RomResourceClaim(owner, "wram", 0x0A76, 0x0A77, "Hyper Beam equipment word")
                )
                entry.patch.id == INFINITE_BLUE_SUIT_PATCH_ID -> context.writePlan.claimResource(
                    RomResourceClaim(owner, "wram", 0x0B3E, 0x0B3F, "Blue-suit dash counter")
                )
            }
        }

        val beforePatchBytes = context.patchWrites.totalByteCount()
        val beforeWrites = context.appliedWriteCount
        context.withOwner("generated:per-frame-hook") {
            if (writeBytes(
                    context,
                    PER_FRAME_HOOK_PAYLOAD_PC,
                    code,
                    "combined per-frame hook payload",
                    kind = RomWriteKind.HOOK,
                    expectedBefore = List(code.size) { 0xFF },
                )
            ) {
                context.appliedWriteCount++
            }
            if (writeBytes(
                    context,
                    PER_FRAME_HOOK_PATCH_PC,
                    PER_FRAME_HOOK_JSL,
                    "combined per-frame hook JSL",
                    kind = RomWriteKind.HOOK,
                    expectedBefore = PER_FRAME_ORIGINAL_JSL,
                )
            ) {
                context.appliedWriteCount++
            }
        }
        val writes = context.appliedWriteCount - beforeWrites
        val bytes = context.patchWrites.totalByteCount() - beforePatchBytes
        if (writes == 0 && bytes == 0) return null

        val parts = mutableListOf<String>()
        if (enabledBosses.isNotEmpty()) parts.add("boss_defeated")
        if (hyperBeam) parts.add("hyper_beam")
        if (infiniteBlueSuit) parts.add(INFINITE_BLUE_SUIT_PATCH_ID)
        return SmeditAppliedPatchReport(
            identifier = "combined_per_frame_hook",
            name = "Combined Per-frame Hook (${parts.joinToString()})",
            source = "generated",
            configType = "per_frame_hook",
            writes = writes,
            bytes = bytes,
        )
    }

    private fun applyEnemyDropsPatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        for (enemy in HEADLESS_DROP_ENEMIES) {
            val requested = (0 until ENEMY_DROP_TABLE_BYTES).mapNotNull { index ->
                data["${enemy.key}_drop$index"]?.let { index to it }
            }
            if (requested.isEmpty()) continue
            val dropTablePc = resolveEnemyBankB4TablePc(
                context = context,
                enemy = enemy,
                pointerOffset = ENEMY_HEADER_DROP_TABLE_PTR_OFFSET,
                tableSize = ENEMY_DROP_TABLE_BYTES,
                tableLabel = "drop table",
            ) ?: continue

            for ((index, value) in requested) {
                writeByte(context, dropTablePc + index, value.coerceIn(0, 255), "Enemy drop ${enemy.key}[$index]")
            }
        }
    }

    private fun applyEnemyVulnerabilityPatch(
        patch: SmPatch,
        context: ApplyContext,
    ) {
        val data = patch.configData ?: return
        require(data.keys.none { it.startsWith("metroid_vuln") }) {
            "Baby Metroid vulnerabilities must use the dedicated baby_metroid config; " +
                "its vanilla table is shared with corpse enemies."
        }
        for (enemy in HEADLESS_ENEMY_DEFS.filterNot { it.speciesId == BabyMetroidPatch.SPECIES_ID }) {
            val vulnerabilityTablePc = resolveEnemyBankB4TablePc(
                context = context,
                enemy = enemy,
                pointerOffset = ENEMY_HEADER_VULNERABILITY_TABLE_PTR_OFFSET,
                tableSize = ENEMY_VULNERABILITY_TABLE_BYTES,
                tableLabel = "vulnerability table",
            ) ?: continue

            for (index in 0 until ENEMY_VULNERABILITY_TABLE_BYTES) {
                val value = data["${enemy.key}_vuln$index"] ?: continue
                writeByte(
                    context,
                    vulnerabilityTablePc + index,
                    value.coerceIn(0, 255),
                    "Enemy vulnerability ${enemy.key}[$index]",
                )
            }
        }
    }

    private fun resolveEnemyBankB4TablePc(
        context: ApplyContext,
        enemy: HeadlessEnemyDef,
        pointerOffset: Int,
        tableSize: Int,
        tableLabel: String,
    ): Int? {
        val rom = context.outputRom
        if (rom == null) {
            context.warnings.add("Enemy $tableLabel patch requires --rom because enemy table pointers are ROM-dependent.")
            return null
        }

        val headerPc = context.snesToPc(RomConstants.BANK_ENEMY_AI or enemy.speciesId)
        val headerFileOffset = context.pcToFileOffset(headerPc)
        if (headerFileOffset < 0 || headerFileOffset + pointerOffset + 1 >= rom.size) {
            context.warnings.add("Enemy ${enemy.key} $tableLabel pointer is out of ROM range.")
            return null
        }

        val pointer = readU16(rom, headerFileOffset + pointerOffset)
        if (pointer == 0 || pointer == 0xFFFF) return null

        val tablePc = context.snesToPc(ENEMY_DATA_BANK_SNES or pointer)
        val tableFileOffset = context.pcToFileOffset(tablePc)
        if (tableFileOffset < 0 || tableFileOffset + tableSize > rom.size) {
            context.warnings.add("Enemy ${enemy.key} $tableLabel resolved outside ROM bounds.")
            return null
        }

        return tablePc
    }

    private fun applyRawPatchWrites(
        patch: SmPatch,
        context: ApplyContext,
    ): Int {
        if (patch.id == INFINITE_BLUE_SUIT_PATCH_ID) return 0
        var writes = 0
        val effectiveWrites = when {
            patch.startStation != null -> NewGameStart.fixedWrites(patch)
            patch.id == GtCodePatch.PATCH_ID -> GtCodePatch.writes(patch)
            else -> PatchPickups.writes(patch)
        }
        for (write in effectiveWrites) {
            val offset = write.offset.toInt()
            if (writeBytes(
                    context = context,
                    offset = offset,
                    bytes = write.bytes,
                    label = patch.name,
                    kind = RomWriteKind.FIXED_PATCH,
                    expectedBefore = write.expectedBytes,
                    preconditionRecommended = patch.compatibleRomHashes.isEmpty(),
                    overlapPolicy = if (patch.declaresSharedRomWrite(write)) {
                        RomOverlapPolicy.ALLOW_IDENTICAL
                    } else {
                        RomOverlapPolicy.DENY
                    },
                )
            ) {
                writes++
                context.appliedWriteCount++
            }
        }
        return writes
    }

    private fun resolveRawWriteOffset(write: SmeditRawWriteRequest, context: ApplyContext): Int {
        val explicitCount = listOf(write.pcOffset, write.snesAddress, write.address).count { it != null }
        require(explicitCount == 1) {
            "Raw write '${write.label}' must specify exactly one of pcOffset, snesAddress, or address"
        }
        require(write.bytes.isNotEmpty()) { "Raw write '${write.label}' has no bytes" }

        return when {
            write.pcOffset != null -> write.pcOffset
            write.snesAddress != null -> context.snesToPc(write.snesAddress)
            else -> parseAddress(write.address ?: error("address missing"), context)
        }
    }

    private fun parseAddress(address: String, context: ApplyContext): Int {
        val trimmed = address.trim()
        return when {
            trimmed.startsWith("pc:", ignoreCase = true) ->
                parseNumber(trimmed.substringAfter(':'))
            trimmed.startsWith("snes:", ignoreCase = true) ->
                context.snesToPc(parseSnesAddress(trimmed.substringAfter(':')))
            ':' in trimmed ->
                context.snesToPc(parseSnesAddress(trimmed))
            else -> parseNumber(trimmed)
        }
    }

    private fun parseSnesAddress(address: String): Int {
        val cleaned = address.trim().removePrefix("$")
        val parts = cleaned.split(':')
        require(parts.size == 2) { "SNES address must look like \$80:9E0E: $address" }
        val bank = parseHexComponent(parts[0])
        val offset = parseHexComponent(parts[1])
        return ((bank and 0xFF) shl 16) or (offset and 0xFFFF)
    }

    private fun parseHexComponent(value: String): Int {
        val trimmed = value.trim()
        val normalized = when {
            trimmed.startsWith("0x", ignoreCase = true) -> trimmed.drop(2)
            trimmed.startsWith("$") -> trimmed.drop(1)
            else -> trimmed
        }
        return normalized.toInt(16)
    }

    private fun parseNumber(value: String): Int {
        val trimmed = value.trim()
        val normalized = when {
            trimmed.startsWith("0x", ignoreCase = true) -> trimmed.drop(2)
            trimmed.startsWith("$") -> trimmed.drop(1)
            else -> return trimmed.toInt()
        }
        return normalized.toInt(16)
    }

    private fun writeBytes(
        context: ApplyContext,
        offset: Int,
        bytes: List<Int>,
        label: String,
        kind: RomWriteKind = RomWriteKind.CONFIG,
        expectedBefore: List<Int>? = null,
        preconditionRecommended: Boolean = false,
        overlapPolicy: RomOverlapPolicy = RomOverlapPolicy.DENY,
    ): Boolean {
        if (bytes.isEmpty()) return false
        context.writePlan.add(
            owner = context.currentOwner,
            label = label,
            offset = offset,
            bytes = bytes,
            kind = kind,
            expectedBefore = expectedBefore,
            preconditionRecommended = preconditionRecommended,
            overlapPolicy = overlapPolicy,
        )
        context.patchWrites.add(PatchWrite(offset.toLong(), bytes.toList(), expectedBefore?.toList()))
        return true
    }

    private fun writeByte(
        context: ApplyContext,
        offset: Int,
        value: Int,
        label: String,
    ) {
        if (writeBytes(context, offset, listOf(value), label)) {
            context.appliedWriteCount++
        }
    }

    private fun writeWord(
        context: ApplyContext,
        offset: Int,
        value: Int,
        label: String,
    ) {
        if (writeBytes(context, offset, listOf(value and 0xFF, (value ushr 8) and 0xFF), label)) {
            context.appliedWriteCount++
        }
    }

    private fun RomFreeSpaceAllocator.allocatePalette(
        parser: RomParser,
        romSize: Int,
        originalSnesAddress: Int,
        compressed: ByteArray,
        tilesetId: Int,
    ) = reserve(
        size = compressed.size,
        banks = paletteRelocationBanks(parser, romSize, originalSnesAddress),
        label = "tileset $tilesetId palette",
    )

    private data class ApplyContext(
        val outputRom: ByteArray?,
        val parser: RomParser?,
        val warnings: MutableList<String>,
        val strictConfigValidation: Boolean,
        val writePlan: RomWritePlan,
        val inputRomHash: String?,
        val newRoomIds: MutableSet<Int> = mutableSetOf(),
        val projectRoomIds: MutableMap<String, Int> = mutableMapOf(),
        val bank84FreeRange: RomVerifiedFreeRange? = null,
        val patchWrites: MutableList<PatchWrite> = mutableListOf(),
        var appliedWriteCount: Int = 0,
        var currentOwner: String = "headless",
    ) {
        val romHeaderOffset: Int = outputRom?.smcHeaderOffset() ?: 0
        val freeSpaceAllocator: RomFreeSpaceAllocator? =
            if (outputRom != null && parser != null) {
                RomFreeSpaceAllocator(
                    romData = outputRom,
                    snesToPc = parser::snesToPc,
                    pcToSnes = parser::pcToSnes,
                    guardBytes = 2,
                    pcAlignmentOrigin = romHeaderOffset,
                    verifiedFreeRanges = listOfNotNull(bank84FreeRange),
                    restrictToVerifiedRanges = false,
                    isByteClaimed = writePlan::isFileOffsetClaimed,
                )
            } else {
                null
            }

        fun snesToPc(snesAddress: Int): Int =
            snesToPcLoRom(snesAddress)

        fun pcToFileOffset(pcOffset: Int): Int =
            pcOffset + romHeaderOffset

        fun fileToPcOffset(fileOffset: Int): Int =
            fileOffset - romHeaderOffset

        fun readByteOrNull(pcOffset: Int): Int? =
            outputRom?.readByteOrNull(pcToFileOffset(pcOffset))

        fun <T> withOwner(owner: String, block: () -> T): T {
            val previous = currentOwner
            currentOwner = owner
            return try {
                block()
            } finally {
                currentOwner = previous
            }
        }

        fun readWordOrNull(pcOffset: Int): Int? =
            outputRom?.readWordOrNull(pcToFileOffset(pcOffset))
    }

    private data class TilesetPaletteWriter(
        val rom: ByteArray,
        val parser: RomParser,
        val tableFileOffset: Int,
        val allocator: RomFreeSpaceAllocator,
    )

    private data class TilesetPaletteTarget(
        val tilesetId: Int,
        val entryPc: Int,
        val paletteSnes: Int,
        val palettePc: Int,
        val originalSize: Int,
    )

    private data class TilesetPaletteSnapshot(
        val target: TilesetPaletteTarget,
        val rawPalette: ByteArray,
    )

    private data class HeadlessItemDefinition(
        val id: String,
        val name: String,
        val shortLabel: String,
        val visiblePlmId: Int?,
        val chozoPlmId: Int?,
        val hiddenPlmId: Int?,
        val sourcePatchIds: Set<String> = emptySet(),
    ) {
        fun samePlacementDefinition(other: HeadlessItemDefinition): Boolean =
            visiblePlmId == other.visiblePlmId &&
                chozoPlmId == other.chozoPlmId &&
                hiddenPlmId == other.hiddenPlmId

        fun plmIds(): List<Int> =
            listOfNotNull(visiblePlmId, chozoPlmId, hiddenPlmId)

        fun plmIdFor(kind: String): Int? =
            when (kind.lowercase().filter { it.isLetterOrDigit() }) {
                "visible" -> visiblePlmId
                "chozo", "chozostatue" -> chozoPlmId
                "hidden" -> hiddenPlmId
                else -> null
            }
    }

    private data class PatchEntry(
        val patch: SmPatch,
        val source: String,
    )

    private data class BombDefaults(
        val maxActiveBombs: Int,
        val fuseFrames: Int,
        val cooldownFrames: Int,
        val explosionFrameDelay: Int,
        val hardCap: Int,
    ) {
        companion object {
            fun vanilla(): BombDefaults =
                BombDefaults(
                    maxActiveBombs = BOMB_DEFAULT_MAX_ACTIVE,
                    fuseFrames = BOMB_DEFAULT_FUSE_FRAMES,
                    cooldownFrames = BOMB_DEFAULT_COOLDOWN_FRAMES,
                    explosionFrameDelay = BOMB_DEFAULT_EXPLOSION_FRAME_DELAY,
                    hardCap = BOMB_DEFAULT_HARD_CAP,
                )
        }
    }

    private fun bombDefaults(context: ApplyContext): BombDefaults {
        val fuse = context.readWordOrNull(BOMB_FUSE_TIMER_PC) ?: BOMB_DEFAULT_FUSE_FRAMES
        val hardCap = context.readWordOrNull(BOMB_ACTIVE_HARD_CAP_OPERAND_PC) ?: BOMB_DEFAULT_HARD_CAP
        val cooldown = context.readByteOrNull(BOMB_COOLDOWN_PC) ?: BOMB_DEFAULT_COOLDOWN_FRAMES
        val explosionDelay = context.readWordOrNull(BOMB_EXPLOSION_FRAME_DELAY_OPERAND_PC)
            ?: BOMB_DEFAULT_EXPLOSION_FRAME_DELAY
        return BombDefaults(
            maxActiveBombs = derivePracticalBombCap(fuse, cooldown, hardCap),
            fuseFrames = fuse,
            cooldownFrames = cooldown,
            explosionFrameDelay = explosionDelay,
            hardCap = hardCap,
        )
    }
}

private fun calculateBombCooldownForConfig(
    maxActiveBombs: Int,
    fuseFrames: Int,
    baseCooldownFrames: Int = BOMB_DEFAULT_COOLDOWN_FRAMES,
): Int {
    val cap = maxActiveBombs.coerceIn(1, BOMB_MAX_PROJECTILE_SLOTS)
    val base = baseCooldownFrames.coerceIn(0, 255)
    if (cap <= BOMB_DEFAULT_MAX_ACTIVE) return base

    val fuse = fuseFrames.coerceIn(1, 65535)
    val neededToReachCap = max(0, (fuse - 1) / cap)
    return min(base, neededToReachCap).coerceIn(0, 255)
}

private fun derivePracticalBombCap(fuseFrames: Int, cooldownFrames: Int, hardCap: Int): Int {
    val cap = hardCap.coerceIn(1, BOMB_MAX_PROJECTILE_SLOTS)
    val interval = (cooldownFrames + 1).coerceIn(1, 256)
    return (fuseFrames / interval).coerceAtLeast(1).coerceAtMost(cap)
}

private fun snesToPcLoRom(snesAddress: Int): Int {
    val bank = (snesAddress shr 16) and 0xFF
    val address = snesAddress and 0xFFFF
    return ((bank and 0x7F) * 0x8000) + (address and 0x7FFF)
}

private fun paletteRelocationBanks(parser: RomParser, romSize: Int, originalSnesAddress: Int): List<Int> {
    val originalBank = (originalSnesAddress shr 16) and 0xFF
    return (listOf(originalBank) + (0xCE downTo 0xC0) + (0xBF downTo 0xB0))
        .distinct()
        .filter { bank ->
            val bankStart = runCatching { parser.snesToPc((bank shl 16) or 0x8000) }.getOrNull()
            val bankEnd = runCatching { parser.snesToPc((bank shl 16) or 0xFFFF) + 1 }.getOrNull()
            bankStart != null && bankEnd != null && bankStart >= 0 && bankEnd <= romSize
        }
}

private fun String?.isDeferredGeneratedConfigType(): Boolean =
    this == ROOM_NAME_PAUSE_MAP_CONFIG_TYPE || this == BOSS_DEFEATED_CONFIG_TYPE || this == HYPER_BEAM_CONFIG_TYPE

private fun decodeBase64(value: String, label: String, warnings: MutableList<String>): ByteArray? =
    try {
        Base64.getDecoder().decode(value)
    } catch (e: IllegalArgumentException) {
        warnings.add("$label is not valid base64: ${e.message}")
        null
    }

private fun u24Bytes(value: Int): List<Int> =
    listOf(value and 0xFF, (value ushr 8) and 0xFF, (value ushr 16) and 0xFF)

private fun u16Bytes(value: Int): List<Int> =
    listOf(value and 0xFF, (value ushr 8) and 0xFF)

private fun diffPatchWrites(before: ByteArray, after: ByteArray, headerOffset: Int): List<PatchWrite> {
    val writes = mutableListOf<PatchWrite>()
    val startOffset = headerOffset.coerceAtLeast(0)
    val limit = minOf(before.size, after.size)
    var index = startOffset
    while (index < limit) {
        if (before[index] == after[index]) {
            index++
            continue
        }
        val start = index
        while (index < limit && before[index] != after[index] && index - start < 0xFFFF) {
            index++
        }
        val bytes = (start until index).map { after[it].toInt() and 0xFF }
        writes.add(PatchWrite((start - headerOffset).toLong(), bytes))
    }
    return writes
}

private fun ByteArray.toIntList(): List<Int> =
    map { it.toInt() and 0xFF }

private fun ByteArray.smcHeaderOffset(): Int =
    if (size % 0x8000 == RomConstants.SMC_HEADER_SIZE) RomConstants.SMC_HEADER_SIZE else 0

private fun ByteArray.headerlessRomBytes(): ByteArray =
    if (smcHeaderOffset() == 0) this else copyOfRange(RomConstants.SMC_HEADER_SIZE, size)

private fun ByteArray.sha256(): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest(this)
    return digest.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
}

private fun ByteArray.readByteOrNull(offset: Int): Int? =
    if (offset in indices) this[offset].toInt() and 0xFF else null

private fun ByteArray.readWordOrNull(offset: Int): Int? =
    if (offset >= 0 && offset + 1 < size) {
        (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)
    } else {
        null
    }

private fun ByteArray.changedByteCountFrom(original: ByteArray): Int {
    val limit = minOf(size, original.size)
    var changed = kotlin.math.abs(size - original.size)
    for (i in 0 until limit) {
        if (this[i] != original[i]) changed++
    }
    return changed
}

private fun List<PatchWrite>.totalByteCount(): Int =
    sumOf { it.bytes.size }

private fun TilesetGfxData.unsupportedDescriptions(hasRom: Boolean): List<String> {
    val ignored = mutableListOf<String>()
    if (varGfx.isNotEmpty()) ignored.add("tileset graphics: ${varGfx.size}")
    if (creGfx != null) ignored.add("CRE graphics")
    if (tileTables.isNotEmpty()) ignored.add("tileset metatile tables: ${tileTables.size}")
    if (creTileTable != null) ignored.add("CRE metatile table")
    if (enemyGfx.isNotEmpty()) ignored.add("enemy graphics: ${enemyGfx.size}")
    if (spriteTileBlocks.isNotEmpty()) ignored.add("sprite tile blocks: ${spriteTileBlocks.size}")
    if (samusCommunitySource != null) ignored.add("community Samus source")
    if (paletteEffects.isNotEmpty()) ignored.add("palette effect metadata: ${paletteEffects.size}")
    if (!hasRom && palettes.isNotEmpty()) ignored.add("tileset palettes require --rom: ${palettes.size}")

    val dynamicEnemyPalettes = spritePalettes.keys.count { it.startsWith(ENEMY_PALETTE_PREFIX) }
    if (!hasRom && dynamicEnemyPalettes > 0) {
        ignored.add("enemy palettes require --rom: $dynamicEnemyPalettes")
    }
    return ignored
}

private const val TILESET_TABLE_ENTRY_BYTES = 9
private const val TILESET_PALETTE_PTR_OFFSET = 6
private const val TILESET_PALETTE_BYTES = 256
private const val ENEMY_PALETTE_PREFIX = "enemy_pal:"
private const val ENEMY_PALETTE_BYTES = 32
private const val ENEMY_HEADER_PALETTE_PTR_OFFSET = 2
private const val ENEMY_HEADER_AI_BANK_OFFSET = 0x0C
private const val INFINITE_BLUE_SUIT_PATCH_ID = "bundled_infinite_blue_suit"
private const val IPS_ADDRESS_SPACE_SIZE = 0x1000000

private fun CoreRomWritePlanReport.toHeadlessReport(): SmeditWritePlanReport =
    SmeditWritePlanReport(
        writes = totalWrites,
        bytes = totalBytes,
        owners = owners.map {
            SmeditWriteOwnerReport(it.owner, it.writes, it.bytes, it.startOffset, it.endInclusive)
        },
        resourceClaims = resources.size,
        resources = resources.map {
            SmeditResourceClaimReport(
                owner = it.owner,
                namespace = it.namespace,
                start = it.start,
                endInclusive = it.endInclusive,
                label = it.label,
                access = it.access.name.lowercase(),
                sharedGroup = it.sharedGroup,
            )
        },
        unverifiedFixedWrites = unverifiedFixedWrites.size,
    )

private fun SmPatch.deepCopy(): SmPatch =
    SmPatch(
        id = id,
        name = name,
        description = description,
        enabled = enabled,
        writes = writes.map {
            PatchWrite(it.offset, it.bytes.toList(), it.expectedBytes?.toList())
        }.toMutableList(),
        configType = configType,
        configValue = configValue,
        configData = configData?.toMutableMap(),
        customItems = customItems.map { it.copy() }.toMutableList(),
        compatibleRomHashes = compatibleRomHashes.toMutableList(),
        resources = resources.map { it.copy() }.toMutableList(),
        exclusiveGroup = exclusiveGroup,
        incompatiblePatchIds = incompatiblePatchIds.toMutableList(),
        temperatureMenuLabel = temperatureMenuLabel,
        temperaturePresets = temperaturePresets.toMap(),
        temperaturePresetOrder = temperaturePresetOrder.toList(),
        temperatureDefaultPreset = temperatureDefaultPreset,
        longBeamNames = longBeamNames.toMap(),
        pickupAppearance = pickupAppearance.toMap(),
        startStation = startStation,
    )
