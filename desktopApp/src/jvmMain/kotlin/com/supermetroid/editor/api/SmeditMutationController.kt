package com.supermetroid.editor.api

import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.ProjectNewRoom
import com.supermetroid.editor.data.ProjectNewRoomOrigin
import com.supermetroid.editor.data.ProjectNewRoomState
import com.supermetroid.editor.data.ProjectEnemyEntry
import com.supermetroid.editor.data.ProjectEnemyGfxEntry
import com.supermetroid.editor.data.ProjectFxEntry
import com.supermetroid.editor.data.ProjectPlmEntry
import com.supermetroid.editor.data.ProjectDoorDefinition
import com.supermetroid.editor.data.FxChange
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.EnemyChange
import com.supermetroid.editor.data.DoorChange
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectSourceDoorReference
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.ScrollChange
import com.supermetroid.editor.data.ScrollCommand
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.data.MusicInstrumentBankEdit
import com.supermetroid.editor.data.MusicInstrumentEdit
import com.supermetroid.editor.data.MusicTrackEdit
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.StateDataChange
import com.supermetroid.editor.data.TILE_EDIT_LAYER_1
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.headless.BOMB_CONFIG_TYPE
import com.supermetroid.editor.headless.BOMB_COOLDOWN_FRAMES_KEY
import com.supermetroid.editor.headless.BOMB_MAX_ACTIVE_KEY
import com.supermetroid.editor.headless.CERES_ESCAPE_CONFIG_TYPE
import com.supermetroid.editor.headless.CONTROLLER_CONFIG_TYPE
import com.supermetroid.editor.headless.INTRO_SEQUENCE_CONFIG_TYPE
import com.supermetroid.editor.headless.SHORT_CHARGE_CONFIG_TYPE
import com.supermetroid.editor.headless.SHORT_CHARGE_STAGES_KEY
import com.supermetroid.editor.headless.SHORT_CHARGE_TAPS_KEY
import com.supermetroid.editor.headless.SmeditPatchCatalog
import com.supermetroid.editor.headless.ZEBES_ESCAPE_CONFIG_TYPE
import com.supermetroid.editor.rom.RomValidator
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.NativeLiquidOptions
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.NspcRenderer
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.displaySummary
import com.supermetroid.editor.rom.emptyDefaultFxEntry
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.withFxChange
import com.supermetroid.editor.rom.applyEnemyChanges
import com.supermetroid.editor.rom.completeEnemyGraphics
import com.supermetroid.editor.rom.readSourceEnemyGraphics
import com.supermetroid.editor.rom.readSourceEnemyPopulation
import com.supermetroid.editor.rom.SourceEnemyPopulation
import com.supermetroid.editor.rom.SourceRoomDoor
import com.supermetroid.editor.rom.validateScrollCommands
import com.supermetroid.editor.rom.SourceRoomSelectors
import com.supermetroid.editor.rom.encodedSizeBytes
import com.supermetroid.editor.rom.flattened
import com.supermetroid.editor.rom.projectRoomStateCondition
import com.supermetroid.editor.asm.snapshotRoomForResize
import com.supermetroid.editor.asm.AsmRoomStatePlan
import com.supermetroid.editor.asm.ASM_PROJECT_MODULE_PREFIX
import com.supermetroid.editor.asm.SAVED_ASM_MODULE_PREFIX
import com.supermetroid.editor.asm.AsmModuleSource
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.asm.normalizeProjectModuleName
import com.supermetroid.editor.ui.suggestRoomPosition
import com.supermetroid.editor.ui.resolveRoomDoors
import com.supermetroid.editor.ui.AiRoomDraft
import com.supermetroid.editor.ui.DraftLayout
import com.supermetroid.editor.ui.draftLayout
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.NewRoomCreationRequest
import com.supermetroid.editor.ui.AiPaletteMutation
import com.supermetroid.editor.ui.CompactSoundPreset
import com.supermetroid.editor.ui.MusicSamplePlacement
import com.supermetroid.editor.ui.SoundPreset
import com.supermetroid.editor.ui.SoundPresets
import com.supermetroid.editor.ui.SoundPresetLibrary
import com.supermetroid.editor.ui.MusicAiSupport
import com.supermetroid.editor.ui.MusicBankTransitions
import com.supermetroid.editor.ui.MusicCatalog
import com.supermetroid.editor.ui.MusicCreation
import com.supermetroid.editor.ui.MusicEditConversion
import com.supermetroid.editor.ui.MusicExpression
import com.supermetroid.editor.ui.InstrumentDescriptions
import com.supermetroid.editor.ui.MusicBankResolver
import com.supermetroid.editor.ui.MusicInstrumentBanks
import com.supermetroid.editor.ui.MusicSampleCatalog
import com.supermetroid.editor.ui.NativeInstrumentSound
import com.supermetroid.editor.ui.MusicRomExporter
import com.supermetroid.editor.ui.MusicTrackRenaming
import com.supermetroid.editor.ui.resizeScrollGrid
import com.supermetroid.editor.ui.extractRoomTiles
import com.supermetroid.editor.ui.hasVisibleMinimapTile
import com.supermetroid.editor.ui.placeRoomTilesNonEmpty
import com.supermetroid.editor.ui.persistMinimapData
import com.supermetroid.editor.ui.roomMapOwnershipMask
import java.util.Base64
import java.util.UUID
import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

enum class SmeditMutationPlanKind { ROOM_MUSIC, ROOM_STATE_FIELDS, STATE_GRAPH, ROOM_CREATION, PATCH, ROOM_FX, PALETTE, ITEM, OBJECT, ENEMY, ROOM_SCROLLS, DOOR, ROOM_TILES, ROOM_RESTORE, MUSIC, ASM_MODULE }

@kotlinx.serialization.Serializable
data class SmeditAsmModuleMutationPreview(
    val targetId: String,
    val sourceId: String? = null,
    val sourceRevision: String? = null,
    val beforeText: String? = null,
    val afterText: String? = null,
)

data class SmeditRoomStateFieldChange(
    val field: String,
    val label: String,
    val before: Int,
    val after: Int,
)

data class SmeditRoomStateFieldsMutationPlan(
    val roomId: String,
    val roomName: String,
    val stateId: String,
    val stateCondition: String,
    val sourceManaged: Boolean,
    val changes: List<SmeditRoomStateFieldChange>,
)

data class SmeditRoomStateGraphMutationPlan(
    val operation: String,
    val roomId: String,
    val roomName: String,
    val stateId: String? = null,
    val templateStateId: String? = null,
    val sourceManaged: Boolean,
    val beforeOrder: List<String> = emptyList(),
    val afterOrder: List<String> = emptyList(),
    val beforeCondition: ProjectRoomStateCondition? = null,
    val afterCondition: ProjectRoomStateCondition? = null,
    val resourceBehavior: List<String> = emptyList(),
)

data class SmeditRoomCreationMutationPlan(
    val operation: String,
    val projectRoomId: String,
    val roomName: String,
    val areaIndex: Int,
    val areaName: String,
    val mapX: Int,
    val mapY: Int,
    val widthScreens: Int,
    val heightScreens: Int,
    val tileset: Int,
    val sourceRoomId: String? = null,
    val sourceRoomName: String? = null,
    val sourceStateId: String? = null,
    val sourceStateCondition: String? = null,
    val copyDoors: Boolean = false,
    val copiedDoorCount: Int = 0,
    val resourceBehavior: List<String> = emptyList(),
)

data class SmeditPatchValueChange(
    val key: String,
    val label: String,
    val before: Int?,
    val after: Int?,
)

data class SmeditPatchMutationPlan(
    val patchId: String,
    val patchName: String,
    val configType: String?,
    val beforeEnabled: Boolean,
    val afterEnabled: Boolean,
    val valueChanges: List<SmeditPatchValueChange>,
    val automaticallyDisabledPatches: List<String>,
)

data class SmeditRoomFxMutationPlan(
    val requestedChanges: List<String>,
    val affectedStatePreview: List<String>,
)

data class SmeditPaletteColorChange(
    val index: Int,
    val row: Int,
    val column: Int,
    val beforeRgb: String,
    val afterRgb: String,
)

data class SmeditPaletteTargetMutationPlan(
    val paletteId: String,
    val paletteName: String,
    val paletteKind: String,
    val sourceManaged: Boolean,
    val affectedPaletteIds: List<String>,
    val colorChanges: List<SmeditPaletteColorChange>,
)

data class SmeditPaletteMutationPlan(
    val paletteId: String,
    val paletteName: String,
    val paletteKind: String,
    val sourceManaged: Boolean,
    val affectedPaletteIds: List<String>,
    val colorChanges: List<SmeditPaletteColorChange>,
    val additionalTargets: List<SmeditPaletteTargetMutationPlan> = emptyList(),
)

data class SmeditItemMutationPlan(
    val roomId: String,
    val roomName: String,
    val itemName: String,
    val plmIdHex: String,
    val x: Int,
    val y: Int,
    val parameterHex: String,
    val stateScope: String,
    val stateIds: List<String>,
    val sourceManaged: Boolean,
)

data class SmeditRoomObjectMutationPlan(
    val operation: String,
    val roomId: String,
    val roomName: String,
    val stateId: String,
    val stateCondition: String,
    val sourceManaged: Boolean,
    val before: SmeditRoomObject? = null,
    val after: SmeditRoomObject? = null,
)

data class SmeditEnemyMutationPlan(
    val operation: String,
    val roomId: String,
    val roomName: String,
    val stateId: String,
    val stateCondition: String,
    val enemyIndex: Int,
    val before: SmeditPlacedEnemy? = null,
    val after: SmeditPlacedEnemy? = null,
    val sourceManaged: Boolean,
)

data class SmeditRoomScrollChangePlan(
    val stateId: String,
    val stateCondition: String,
    val x: Int,
    val y: Int,
    val beforeValue: Int,
    val beforeName: String,
    val afterValue: Int,
    val afterName: String,
)

data class SmeditRoomScrollsMutationPlan(
    val roomId: String,
    val roomName: String,
    val widthScreens: Int,
    val heightScreens: Int,
    val sourceManaged: Boolean,
    val changes: List<SmeditRoomScrollChangePlan>,
)

data class SmeditDoorMutationPlan(
    val roomId: String,
    val roomName: String,
    val sourceManaged: Boolean,
    val before: SmeditRoomDoor,
    val after: SmeditRoomDoor,
)

data class SmeditRoomTileChangePlan(
    val stateId: String,
    val layoutResourceId: String,
    val x: Int,
    val y: Int,
    val layer: Int,
    val beforeWordHex: String,
    val afterWordHex: String,
    val beforeBtsHex: String? = null,
    val afterBtsHex: String? = null,
)

data class SmeditRoomTilesMutationPlan(
    val roomId: String,
    val roomName: String,
    val stateScope: String,
    val stateIds: List<String>,
    val forkedStateIds: List<String>,
    val changes: List<SmeditRoomTileChangePlan>,
)

@Serializable
data class SmeditRoomRestoreState(
    val stateId: String,
    val condition: String,
    val changedBlocks: Int,
    val itemsRemoved: List<SmeditPlacedItem>,
    val itemsRestored: List<SmeditPlacedItem>,
)

@Serializable
data class SmeditRoomRestoreMutationPlan(
    val roomId: String,
    val roomName: String,
    val content: String,
    val states: List<SmeditRoomRestoreState>,
)

data class SmeditMusicMutationPlan(
    val operation: String,
    val sourceTrackId: String? = null,
    val sourceTrackName: String? = null,
    val targetTrackId: String,
    val targetTrackName: String,
    val bankName: String,
    val beforeTempo: Int? = null,
    val afterTempo: Int,
    val addedNotes: Int = 0,
    val updatedNotes: Int = 0,
    val deletedNotes: Int = 0,
    val totalNotesAfter: Int,
    val projectTrackCreated: Boolean = false,
    val independentBankCreated: Boolean = false,
    val instrumentChanges: List<SmeditMusicInstrumentMutationChange> = emptyList(),
    val affectedTrackNames: List<String> = emptyList(),
    val beforeMasterVolumeLevels: List<Int> = emptyList(),
    val afterMasterVolume: Int? = null,
    val voiceChanges: List<String> = emptyList(),
)

data class SmeditMusicInstrumentMutationChange(
    val index: Int,
    val beforeName: String? = null,
    val afterName: String? = null,
    val beforeDescription: String,
    val afterDescription: String,
    val changes: List<String>,
)

data class SmeditMutationPlan(
    val id: String,
    val toolName: String,
    val title: String,
    val musicData: Int,
    val musicTrack: Int,
    val affectedRoomCount: Int,
    val affectedStateCount: Int,
    val affectedRoomPreview: List<String>,
    val excludedRoomIds: List<String>,
    val excludedAreas: List<String>,
    val warnings: List<String>,
    val protectedRoomIds: List<String> = emptyList(),
    val protectedRoomPreview: List<String> = emptyList(),
    val kind: SmeditMutationPlanKind = SmeditMutationPlanKind.ROOM_MUSIC,
    val roomStateFields: SmeditRoomStateFieldsMutationPlan? = null,
    val stateGraph: SmeditRoomStateGraphMutationPlan? = null,
    val roomCreation: SmeditRoomCreationMutationPlan? = null,
    val patch: SmeditPatchMutationPlan? = null,
    val fx: SmeditRoomFxMutationPlan? = null,
    val palette: SmeditPaletteMutationPlan? = null,
    val item: SmeditItemMutationPlan? = null,
    val objectMutation: SmeditRoomObjectMutationPlan? = null,
    val enemy: SmeditEnemyMutationPlan? = null,
    val roomScrolls: SmeditRoomScrollsMutationPlan? = null,
    val door: SmeditDoorMutationPlan? = null,
    val roomTiles: SmeditRoomTilesMutationPlan? = null,
    val roomRestore: SmeditRoomRestoreMutationPlan? = null,
    val music: SmeditMusicMutationPlan? = null,
    val asmModule: SmeditAsmModuleMutationPreview? = null,
)

data class SmeditMutationPlanningResult(
    val result: SmeditToolResult,
    val plan: SmeditMutationPlan? = null,
)

data class SmeditMutationTransition(
    val planId: String,
    val summary: String,
)

interface SmeditMutationController {
    fun plan(toolName: String, arguments: JsonObject): SmeditMutationPlanningResult
    fun approve(planId: String): SmeditMutationTransition
    fun reject(planId: String)
    fun undo(): SmeditMutationTransition
    fun redo(): SmeditMutationTransition
    val canUndo: Boolean
    val canRedo: Boolean
}

/**
 * Desktop mutation boundary for approval-backed AI edits. Plans contain only
 * optimistic snapshots; no project state changes until [approve].
 */
internal class DesktopSmeditMutationController(
    private val editorState: EditorState,
    private val workspace: SmeditWorkspaceAccess,
    private val musicProjectValidator: ((RomParser, SmEditProject) -> Unit)? = null,
    private val workspaceRebuilt: (RomParser) -> Unit = {},
    private val asmWorkspaceState: AsmWorkspaceState? = null,
    private val parser: () -> RomParser? = { editorState.roomSourceParser },
) : SmeditMutationController, RoomDraftAccess, MusicPreviewAccess {
    private sealed interface PendingPlan {
        val presentation: SmeditMutationPlan
        val projectId: String
    }

    private sealed interface AppliedAction {
        val presentation: SmeditMutationPlan
        val projectId: String
    }

    private data class ModulePlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val targetId: String,
        val before: String?,
        val after: String,
        val donor: AsmModuleSource?,
    ) : PendingPlan

    private data class AppliedModuleAction(val plan: ModulePlan) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class MusicFields(val data: Int?, val track: Int?)
    private data class StateMusicFields(val id: String, val music: MusicFields)
    private data class RoomMusicSnapshot(
        val roomId: Int,
        val wasPresent: Boolean,
        val common: MusicFields,
        val states: List<StateMusicFields>,
    )
    private data class RoomMusicPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val roomIds: List<Int>,
        val before: List<RoomMusicSnapshot>,
    ) : PendingPlan
    private data class AppliedRoomMusicAction(
        val plan: RoomMusicPlan,
        val after: List<RoomMusicSnapshot>,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class RoomStateFieldsPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val roomId: Int,
        val before: RoomModelSnapshot?,
        val after: RoomModelSnapshot?,
        val sourceBefore: String?,
        val sourceAfter: String?,
    ) : PendingPlan

    private data class AppliedRoomStateFieldsAction(
        val plan: RoomStateFieldsPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class StateGraphPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val roomId: Int,
        val before: RoomModelSnapshot?,
        val after: RoomModelSnapshot?,
        val sourceBefore: String?,
        val sourceAfter: String?,
    ) : PendingPlan

    private data class AppliedStateGraphAction(
        val plan: StateGraphPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class StateLifecyclePlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val roomId: Int,
        val before: RoomModelSnapshot?,
        val after: RoomModelSnapshot?,
        val sourcePlan: AsmRoomStatePlan?,
    ) : PendingPlan

    private data class AppliedStateLifecycleAction(
        val plan: StateLifecyclePlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class RoomCreationPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val before: SmEditProject,
        val after: SmEditProject,
        val sourceRomDigest: String,
        val workspaceRevisionDigest: String?,
        val donors: List<RegionStamp>,
    ) : PendingPlan

    private data class AppliedRoomCreationAction(
        val plan: RoomCreationPlan,
        var applied: SmEditProject,
        var appliedRomDigest: String,
        var appliedWorkspaceRevisionDigest: String?,
        var undone: SmEditProject? = null,
        var undoneRomDigest: String? = null,
        var undoneWorkspaceRevisionDigest: String? = null,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class PatchFields(
        val enabled: Boolean,
        val configValue: Int?,
        val configData: Map<String, Int>,
    )

    private data class PatchSnapshot(
        val patchId: String,
        val target: PatchFields,
        val exclusivePeerEnabled: Map<String, Boolean>,
    )

    private data class PatchPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val patchId: String,
        val before: PatchSnapshot,
        val after: PatchSnapshot,
    ) : PendingPlan

    private data class AppliedPatchAction(
        val plan: PatchPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class RoomModelSnapshot(
        val roomId: Int,
        val room: RoomEdits?,
    )

    private data class RoomFxPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val before: List<RoomModelSnapshot>,
        val after: List<RoomModelSnapshot>,
    ) : PendingPlan

    private data class AppliedRoomFxAction(
        val plan: RoomFxPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class PalettePlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val mutations: List<AiPaletteMutation>,
        val readDependencies: Map<String, String?>,
    ) : PendingPlan

    private data class AppliedPaletteAction(
        val plan: PalettePlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class ItemPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val roomId: Int,
        val before: RoomModelSnapshot?,
        val after: RoomModelSnapshot?,
        val sourceBefore: String?,
        val sourceAfter: String?,
    ) : PendingPlan

    private data class AppliedItemAction(
        val plan: ItemPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class EnemyPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val roomId: Int,
        val before: RoomModelSnapshot?,
        val after: RoomModelSnapshot?,
        val sourceBefore: String?,
        val sourceAfter: String?,
    ) : PendingPlan

    private data class AppliedEnemyAction(
        val plan: EnemyPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class InitialScrollPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val roomId: Int,
        val before: RoomModelSnapshot?,
        val after: RoomModelSnapshot?,
        val sourceBefore: String?,
        val sourceAfter: String?,
    ) : PendingPlan

    private data class AppliedInitialScrollAction(
        val plan: InitialScrollPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class DoorPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val roomId: Int,
        val before: RoomModelSnapshot?,
        val after: RoomModelSnapshot?,
        val sourceBefore: String?,
        val sourceAfter: String?,
    ) : PendingPlan

    private data class AppliedDoorAction(
        val plan: DoorPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class RoomContentPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val before: RoomModelSnapshot,
        val after: RoomModelSnapshot,
        val sourceRomDigest: String,
        val donors: List<RegionStamp> = emptyList(),
        val background: RegionBackground? = null,
    ) : PendingPlan

    private data class AppliedRoomContentAction(
        val plan: RoomContentPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private data class MusicCatalogPlan(
        override val presentation: SmeditMutationPlan,
        override val projectId: String,
        val before: SmEditProject,
        val after: SmEditProject,
        val romRevision: String?,
        val preset: SoundPreset?,
        val reviewedProject: String?,
    ) : PendingPlan

    private data class AppliedMusicCatalogAction(
        val plan: MusicCatalogPlan,
    ) : AppliedAction {
        override val presentation: SmeditMutationPlan get() = plan.presentation
        override val projectId: String get() = plan.projectId
    }

    private var pending: PendingPlan? = null
    private val undoStack = mutableListOf<AppliedAction>()
    private val redoStack = mutableListOf<AppliedAction>()

    override val canUndo: Boolean get() = undoStack.isNotEmpty()
    override val canRedo: Boolean get() = redoStack.isNotEmpty()

    override fun plan(toolName: String, arguments: JsonObject): SmeditMutationPlanningResult {
        if (pending != null) return failure("pending_approval_exists", "Approve or reject the existing AI plan before staging another write.")
        return when (toolName) {
            SET_ROOM_MUSIC -> planRoomMusic(arguments)
            SET_ROOM_STATE_FIELDS -> planRoomStateFields(arguments)
            SET_ROOM_STATE_CONDITION -> planRoomStateCondition(arguments)
            ADD_ROOM_STATE -> planAddRoomState("add", arguments)
            DUPLICATE_ROOM_STATE -> planAddRoomState("duplicate", arguments)
            DELETE_ROOM_STATE -> planDeleteRoomState(arguments)
            REORDER_ROOM_STATES -> planRoomStateOrder(arguments)
            CREATE_ROOM -> planRoomCreation("blank", arguments)
            CLONE_ROOM -> planRoomCreation("clone", arguments)
            CONFIGURE_PATCH -> planPatch(arguments)
            SET_ROOM_FX -> planRoomFx(arguments)
            SET_PALETTE_COLORS -> planPalette(arguments)
            PLACE_ITEM -> planItem(arguments)
            EDIT_ROOM_ITEM -> planEditItem(arguments)
            ADD_ROOM_OBJECT -> planRoomObject("add", arguments)
            EDIT_ROOM_OBJECT -> planRoomObject(arguments.string("operation").orEmpty(), arguments)
            SET_ROOM_SCROLL_TRIGGER_COMMANDS -> planScrollTriggerCommands(arguments)
            ADD_ROOM_ENEMY -> planEnemy("add", arguments)
            EDIT_ROOM_ENEMY -> planEnemy(arguments.string("operation").orEmpty(), arguments)
            SET_ROOM_SCROLLS -> planRoomScrolls(arguments)
            EDIT_ROOM_DOOR -> planDoor(arguments)
            SET_ROOM_TILES -> planRoomTiles(arguments)
            RESTORE_ROOM_DEFAULTS -> planRoomRestore(arguments)
            CLONE_MUSIC_TRACK -> planCloneMusicTrack(arguments)
            RENAME_MUSIC_TRACK -> planRenameMusicTrack(arguments)
            REPLACE_MUSIC_TRACK -> planReplaceMusicTrack(arguments)
            EDIT_MUSIC_TRACK -> planEditMusicTrack(arguments)
            EDIT_MUSIC_INSTRUMENTS -> planEditMusicInstruments(arguments)
            CREATE_MUSIC_SAMPLE, APPLY_SOUND_PRESET -> planSound(toolName, arguments)
            "write_asm_module", "copy_asm_module" -> planAsmModule(toolName, arguments)
            else -> failure("unknown_mutation", "SMEDIT does not expose a mutation named '$toolName'.")
        }
    }

    private fun planAsmModule(toolName: String, arguments: JsonObject): SmeditMutationPlanningResult = try {
        val asm = requireNotNull(asmWorkspaceState) { "The ASM Module Library is unavailable." }
        val target = requireNotNull(arguments.string("module_id")) { "module_id is required." }
        val projectTarget = target.startsWith(ASM_PROJECT_MODULE_PREFIX)
        require(projectTarget || target.startsWith(SAVED_ASM_MODULE_PREFIX)) { "Choose a library/ or project/ module id." }
        val name = target.substringAfter('/')
        require(normalizeProjectModuleName(name) == name) { "Use a valid .asm filename in module_id." }
        if (projectTarget) {
            require(asm.hasProjectWorkspace && !workspace.workspaceSummary().readOnly) { "Open an editable Project ASM workspace first." }
        } else {
            check(!asm.hasUnsavedSourceChanges(target)) { "Save or discard the open library draft for $target before editing it." }
        }
        val before = asm.moduleSource(target)
        val revision = arguments.string("expected_revision")
        val donor = if (toolName == "copy_asm_module") {
            check(before == null) { "$target already exists." }
            val id = requireNotNull(arguments.string("source_id")) { "source_id is required." }
            requireNotNull(asm.moduleSource(id)) { "No ASM module exists at $id." }.also {
                check(it.revision == revision) { "Read $id again before copying its current revision." }
            }
        } else null

        val preview: SmeditAsmModuleMutationPreview
        val after: String
        when {
            donor != null -> {
                after = donor.text
                preview = SmeditAsmModuleMutationPreview(target, donor.id, donor.revision)
            }
            before == null -> {
                require(revision == null && "find" !in arguments && "replacement" !in arguments) {
                    "$target does not exist. Supply source to create a module."
                }
                after = requireNotNull(arguments.string("source")) { "source is required for a new module." }
                preview = SmeditAsmModuleMutationPreview(target, afterText = after)
            }
            else -> {
                check(before.revision == revision) { "Read $target again before editing its current revision." }
                require("source" !in arguments) { "Use find and replacement to edit an existing module." }
                fun nativeNewlines(value: String) = if ("\r\n" in before.text) {
                    value.replace("\r\n", "\n").replace("\n", "\r\n")
                } else value
                val find = requireNotNull(arguments.string("find")?.takeIf(String::isNotEmpty)) { "find must not be empty." }
                val replacement = requireNotNull(arguments.string("replacement")) { "replacement is required." }
                val needle = nativeNewlines(find)
                val first = before.text.indexOf(needle)
                require(first >= 0 && before.text.indexOf(needle, first + 1) < 0) {
                    "find must match exactly once in $target."
                }
                after = before.text.replaceRange(first, first + needle.length, nativeNewlines(replacement))
                preview = SmeditAsmModuleMutationPreview(target, beforeText = find, afterText = replacement)
            }
        }
        require(after.isNotBlank() && after != before?.text) { "Supply a non-empty module change." }
        AsmModuleSource(target, after).soundEffects()
        val status = when {
            projectTarget && before == null -> "The module will be added disabled."
            projectTarget -> "The edit will be an unsaved Project ASM draft. Save it before building."
            else -> "The source will be saved in the local Module Library."
        }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(), toolName = toolName,
            title = when {
                donor != null -> "Copy ${donor.title} to $target"
                before == null -> "Create $target"
                else -> "Edit $target"
            },
            musicData = 0, musicTrack = 0, affectedRoomCount = 0, affectedStateCount = 0,
            affectedRoomPreview = emptyList(), excludedRoomIds = emptyList(), excludedAreas = emptyList(),
            warnings = listOf(status), kind = SmeditMutationPlanKind.ASM_MODULE, asmModule = preview,
        )
        pending = ModulePlan(presentation, editorState.project.projectId, target, before?.text, after, donor)
        SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("module_id", target)
                put("message", status)
            }, isError = false),
            plan = presentation,
        )
    } catch (problem: Exception) {
        failure("asm_module_plan_failed", problem.message ?: "Could not plan the ASM module change.")
    }

    private fun planRoomMusic(arguments: JsonObject): SmeditMutationPlanningResult {
        val toolName = SET_ROOM_MUSIC
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before changing room music.")
        if (summary.readOnly) return failure("workspace_read_only", "The current room catalog is read-only.")
        val project = editorState.project
        if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
            return failure(
                "asm_source_unsupported",
                "ASM-source room music writes are not yet supported. No project data was changed.",
            )
        }
        val musicData = arguments.byte("music_data")
            ?: return failure("invalid_arguments", "music_data must be an integer from 0 through 255.")
        val musicTrack = arguments.byte("music_track")
            ?: return failure("invalid_arguments", "music_track must be an integer from 0 through 255.")
        if (MusicCatalog.removed(project, musicData, musicTrack)) {
            return failure("music_track_removed", "Choose an active track from the music catalog.")
        }
        val requestedIds = arguments.stringList("room_ids")
            ?: return failure("invalid_arguments", "room_ids must be an array of hexadecimal room ids.")
        val excludedIds = arguments.stringList("exclude_room_ids")
            ?: return failure("invalid_arguments", "exclude_room_ids must be an array of hexadecimal room ids.")
        val excludedAreas = arguments.stringList("exclude_areas")
            ?: return failure("invalid_arguments", "exclude_areas must be an array of area names.")
        val overwriteSpecialStateMusic = arguments.optionalBoolean("overwrite_special_state_music")
            ?: if ("overwrite_special_state_music" in arguments) {
                return failure("invalid_arguments", "overwrite_special_state_music must be true or false.")
            } else false
        val overwriteAudioSensitiveMusic = arguments.optionalBoolean("overwrite_audio_sensitive_music")
            ?: if ("overwrite_audio_sensitive_music" in arguments) {
                return failure("invalid_arguments", "overwrite_audio_sensitive_music must be true or false.")
            } else false

        val catalog = workspace.rooms().distinctBy { parseRoomId(it.id) }.mapNotNull { room ->
            parseRoomId(room.id)?.let { it to room }
        }
        val catalogById = catalog.toMap()
        if (catalogById.isEmpty()) return failure("no_rooms", "The current workspace has no writable rooms.")
        val selected = parseIds(requestedIds) ?: return invalidRoomIds("room_ids")
        val excluded = parseIds(excludedIds) ?: return invalidRoomIds("exclude_room_ids")
        val unknown = (selected + excluded).filterNot(catalogById::containsKey).distinct()
        if (unknown.isNotEmpty()) {
            return failure("room_not_found", "Unknown room id(s): ${unknown.joinToString { formatRoomId(it) }}.")
        }
        val normalizedAreas = excludedAreas.map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase)
        val unmatchedAreas = normalizedAreas.filter { requested ->
            catalog.none { (_, room) -> room.area?.equals(requested, ignoreCase = true) == true }
        }
        val candidateIds = (selected.takeIf(List<Int>::isNotEmpty) ?: catalog.map(Pair<Int, SmeditRoomSummary>::first)).toSet()
        val candidateRooms = catalog.filter { (id, room) ->
            id in candidateIds && id !in excluded && normalizedAreas.none { area -> room.area?.equals(area, ignoreCase = true) == true }
        }
        if (candidateRooms.isEmpty()) return failure("empty_scope", "The requested filters leave no rooms to change.")

        val roomDetails = candidateRooms.associate { (roomId, _) -> roomId to workspace.room(roomId) }
        val stateSensitiveRooms = candidateRooms.filter { (roomId, _) ->
            roomDetails[roomId]?.let { it.hasDistinctSourceMusic || it.hasStateMusicEdits } == true
        }
        // Tourian's Metroid, Baby Metroid, Mother Brain, and escape sounds depend on
        // the native Tourian song's instruments. Protect the whole area because many
        // room headers use 00:00 to inherit music from the preceding room; protecting
        // only the enemy room would still allow an unsafe song to flow into it.
        val audioSensitiveRooms = candidateRooms.filter { (_, room) ->
            room.area?.equals(TOURIAN_AREA, ignoreCase = true) == true
        }
        val uninspectableRooms = candidateRooms.filter { (roomId, _) -> roomDetails[roomId] == null }
        val protectedRooms = (
            uninspectableRooms +
                (if (overwriteSpecialStateMusic) emptyList() else stateSensitiveRooms) +
                (if (overwriteAudioSensitiveMusic) emptyList() else audioSensitiveRooms)
            )
            .distinctBy(Pair<Int, SmeditRoomSummary>::first)
        val protectedIds = protectedRooms.map(Pair<Int, SmeditRoomSummary>::first).toSet()
        val targetRooms = candidateRooms.filterNot { (roomId, _) -> roomId in protectedIds }
        if (targetRooms.isEmpty()) {
            val protected = protectedRooms.joinToString { (roomId, room) -> "${room.name} (${formatRoomId(roomId)})" }
            return failure(
                "protected_music",
                "Every requested room was protected from an unsafe music write: $protected. " +
                    "Distinct state music requires overwrite_special_state_music=true; Tourian's song-dependent audio " +
                    "requires the separate overwrite_audio_sensitive_music=true opt-in.",
            )
        }
        val managed = targetRooms.map(Pair<Int, SmeditRoomSummary>::first).filter { roomId ->
            (project.rooms[project.roomKey(roomId)]?.asmRoomPropertiesSourceVersion ?: 0) != 0
        }
        if (managed.isNotEmpty()) {
            return failure(
                "source_managed_rooms",
                "Room music is source-managed for ${managed.joinToString { formatRoomId(it) }}; no project data was changed.",
            )
        }

        val roomIds = targetRooms.map(Pair<Int, SmeditRoomSummary>::first)
        val stateCount = roomIds.sumOf { roomId ->
            maxOf(1, roomDetails[roomId]?.stateCount ?: 0, project.rooms[project.roomKey(roomId)]?.effectiveStates?.size ?: 0)
        }
        val warnings = buildList {
            if (unmatchedAreas.isNotEmpty()) add("No rooms matched excluded area(s): ${unmatchedAreas.joinToString()}.")
            if (uninspectableRooms.isNotEmpty()) {
                add("SMEDIT could not inspect ${uninspectableRooms.size} room(s), so they were protected from this bulk write.")
            }
            if (overwriteSpecialStateMusic && stateSensitiveRooms.isNotEmpty()) {
                add(
                    "Explicit override will flatten distinct boss/event/state music in ${stateSensitiveRooms.size} room(s): " +
                        stateSensitiveRooms.take(8).joinToString { (id, room) -> "${room.name} (${formatRoomId(id)})" } +
                        if (stateSensitiveRooms.size > 8) " …" else "",
                )
            }
            if (overwriteAudioSensitiveMusic && audioSensitiveRooms.isNotEmpty()) {
                add(
                    "Explicit override will replace native Tourian music in ${audioSensitiveRooms.size} room(s). " +
                        "Metroid, Baby Metroid, Mother Brain, and escape sounds depend on Tourian's song instruments " +
                        "and may glitch or deadlock door transitions.",
                )
            }
        }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = toolName,
            title = "Set room music to ${formatByte(musicData)}:${formatByte(musicTrack)}",
            musicData = musicData,
            musicTrack = musicTrack,
            affectedRoomCount = roomIds.size,
            affectedStateCount = stateCount,
            affectedRoomPreview = targetRooms.take(12).map { (id, room) -> "${room.name} (${formatRoomId(id)})" },
            excludedRoomIds = excluded.distinct().map(::formatRoomId),
            excludedAreas = normalizedAreas,
            warnings = warnings,
            protectedRoomIds = protectedRooms.map { (id, _) -> formatRoomId(id) },
            protectedRoomPreview = protectedRooms.take(12).map { (id, room) -> "${room.name} (${formatRoomId(id)})" },
        )
        val plan = RoomMusicPlan(
            presentation = presentation,
            projectId = project.projectId,
            roomIds = roomIds,
            before = roomIds.map(::snapshot),
        )
        pending = plan
        return SmeditMutationPlanningResult(
            plan = presentation,
            result = SmeditToolResult(
                output = buildJsonObject {
                    put("ok", true)
                    put("status", "approval_required")
                    put("plan_id", presentation.id)
                    put("tool", toolName)
                    put("music_data", musicData)
                    put("music_track", musicTrack)
                    put("affected_room_count", roomIds.size)
                    put("affected_state_count", stateCount)
                    put("affected_room_ids_preview", JsonArray(roomIds.take(25).map { JsonPrimitive(formatRoomId(it)) }))
                    put("excluded_room_ids", JsonArray(presentation.excludedRoomIds.map(::JsonPrimitive)))
                    put("excluded_areas", JsonArray(normalizedAreas.map(::JsonPrimitive)))
                    put("protected_room_ids", JsonArray(presentation.protectedRoomIds.map(::JsonPrimitive)))
                    put("protected_room_preview", JsonArray(presentation.protectedRoomPreview.map(::JsonPrimitive)))
                    put("warnings", JsonArray(warnings.map(::JsonPrimitive)))
                    put("message", "The exact SMEDIT plan is waiting for user approval. No project data has changed.")
                },
                isError = false,
            ),
        )
    }

    private fun planRoomStateFields(arguments: JsonObject): SmeditMutationPlanningResult = try {
        planRoomStateFieldsChecked(arguments)
    } catch (problem: Exception) {
        failure("state_fields_plan_failed", problem.message ?: "The room-state field plan could not be created.")
    }

    private fun planRoomStateFieldsChecked(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before changing room-state fields.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_arguments", "room_id must be a 16-bit hexadecimal room id.")
        val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
            ?: return failure("invalid_arguments", "state_id is required.")
        val room = workspace.room(roomId)
            ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
        val state = room.states.singleOrNull { it.id == stateId }
            ?: return failure("state_not_found", "No state '$stateId' exists in ${room.name}.")
        if (!state.readable) {
            return failure("state_unreadable", "State '$stateId' in ${room.name} does not expose safely readable scalar fields.")
        }

        val updateFields = arguments.stringList("update_fields")
            ?: return failure("invalid_arguments", "update_fields must be an array of canonical state-field names.")
        if (updateFields.isEmpty()) {
            return failure("invalid_arguments", "update_fields must name at least one state field to change.")
        }
        if (updateFields.distinct().size != updateFields.size) {
            return failure("invalid_arguments", "update_fields must not contain duplicate field names.")
        }
        val ranges = linkedMapOf(
            "tileset" to 0..28,
            "music_data" to 0..0xFF,
            "music_track" to 0..0xFF,
            "bg_scrolling" to 0..0xFFFF,
        )
        val unknownFields = updateFields.toSet() - ranges.keys
        if (unknownFields.isNotEmpty()) {
            return failure("invalid_arguments", "Unknown update_fields value(s): ${unknownFields.sorted().joinToString()}.")
        }
        val requested = linkedMapOf<String, Int>()
        for (field in updateFields) {
            val range = ranges.getValue(field)
            val value = (arguments[field] as? JsonPrimitive)?.intOrNull
                ?: return failure("invalid_arguments", "$field must be an integer from ${range.first} through ${range.last}.")
            if (value !in range) {
                return failure("invalid_arguments", "$field must be an integer from ${range.first} through ${range.last}.")
            }
            requested[field] = value
        }
        val overwriteAudioSensitiveMusic = arguments.optionalBoolean("overwrite_audio_sensitive_music")
            ?: if ("overwrite_audio_sensitive_music" in arguments) {
                return failure("invalid_arguments", "overwrite_audio_sensitive_music must be true or false.")
            } else false

        fun currentValue(field: String): Int? = when (field) {
            "tileset" -> state.tileset
            "music_data" -> state.musicData
            "music_track" -> state.musicTrack
            "bg_scrolling" -> state.bgScrolling
            else -> null
        }
        val labels = mapOf(
            "tileset" to "Tileset",
            "music_data" to "Music data",
            "music_track" to "Music track",
            "bg_scrolling" to "Layer 2 scrolling",
        )
        val changes = updateFields.mapNotNull { field ->
            val before = currentValue(field)
                ?: return failure("state_unreadable", "${labels.getValue(field)} is unavailable for state '$stateId'.")
            val after = requested.getValue(field)
            SmeditRoomStateFieldChange(field, labels.getValue(field), before, after).takeIf { before != after }
        }
        if (changes.isEmpty()) return failure("no_changes", "The target state already has every requested value.")

        val changesMusic = changes.any { it.field == "music_data" || it.field == "music_track" }
        if (changesMusic && MusicCatalog.removed(editorState.project, requested["music_data"] ?: state.musicData ?: 0,
                requested["music_track"] ?: state.musicTrack ?: 0)) {
            return failure("music_track_removed", "Choose an active track from the music catalog.")
        }
        val audioSensitive = room.area.equals(TOURIAN_AREA, ignoreCase = true)
        if (changesMusic && audioSensitive && !overwriteAudioSensitiveMusic) {
            return failure(
                "protected_music",
                "Tourian music is protected because Metroid, boss, and cutscene sounds depend on its native song instruments. " +
                    "Set overwrite_audio_sensitive_music=true only after reviewing the exact state change.",
            )
        }

        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The current ROM parser is unavailable. Reopen the project and try again.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        val liveRoom = project.rooms[key]
        val sourceManaged = (liveRoom?.asmRoomPropertiesSourceVersion ?: 0) != 0
        val before: RoomModelSnapshot?
        val after: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        if (sourceManaged) {
            val authoredRoom = liveRoom
                ?: return failure("source_unavailable", "The source-managed room model is unavailable.")
            val bridge = editorState.asmPlmSourceBridge
                ?: return failure("source_unavailable", "Wait for the project ASM workspace, then try again.")
            val properties = bridge.properties
            val view = properties.view(roomId)
            if (view.problem != null) return failure("source_invalid", view.problem)
            val desired = StateDataChange(
                tileset = requested["tileset"] ?: state.tileset,
                musicData = requested["music_data"] ?: state.musicData,
                musicTrack = requested["music_track"] ?: state.musicTrack,
                bgScrolling = requested["bg_scrolling"] ?: state.bgScrolling,
            )
            if (listOf(desired.tileset, desired.musicData, desired.musicTrack, desired.bgScrolling).any { it == null }) {
                return failure("state_unreadable", "The complete source-owned state fields are unavailable.")
            }
            sourceBefore = properties.sourceText()
            sourceAfter = properties.planStateEdit(roomId, stateId, desired)
            if (sourceBefore == sourceAfter) return failure("no_changes", "The target ASM state already has every requested value.")
            before = null
            after = null
            check(authoredRoom.asmRoomPropertiesSourceVersion != 0)
        } else {
            if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
                return failure(
                    "source_adoption_required",
                    "Adopt ${room.name}'s room properties into project ASM before staging AI state-field changes.",
                )
            }
            val staged = snapshotRoomForResize(liveRoom ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            val target = staged.effectiveStates.singleOrNull { it.id == stateId }
                ?: return failure("state_not_found", "The target state changed while planning.")
            val changedValues = changes.associate { it.field to it.after }
            val existing = target.stateDataChange ?: StateDataChange()
            target.stateDataChange = existing.copy(
                tileset = changedValues["tileset"] ?: existing.tileset,
                musicData = changedValues["music_data"] ?: existing.musicData,
                musicTrack = changedValues["music_track"] ?: existing.musicTrack,
                bgScrolling = changedValues["bg_scrolling"] ?: existing.bgScrolling,
            ).takeIf { it != StateDataChange() }
            before = RoomModelSnapshot(roomId, liveRoom?.let(::snapshotRoomForResize))
            after = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }

        val warnings = buildList {
            if (!state.defaultState) add("This exact target is a conditional state: ${state.condition}.")
            if (changesMusic && audioSensitive) {
                add("Explicit override changes Tourian music; song-dependent sounds may glitch or deadlock door transitions.")
            }
        }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = SET_ROOM_STATE_FIELDS,
            title = "Edit ${room.name} · $stateId",
            musicData = requested["music_data"] ?: state.musicData ?: 0,
            musicTrack = requested["music_track"] ?: state.musicTrack ?: 0,
            affectedRoomCount = 1,
            affectedStateCount = 1,
            affectedRoomPreview = listOf("${room.name} (${formatRoomId(roomId)}) · $stateId"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = warnings,
            kind = SmeditMutationPlanKind.ROOM_STATE_FIELDS,
            roomStateFields = SmeditRoomStateFieldsMutationPlan(
                roomId = formatRoomId(roomId),
                roomName = room.name,
                stateId = stateId,
                stateCondition = state.condition,
                sourceManaged = sourceManaged,
                changes = changes,
            ),
        )
        pending = RoomStateFieldsPlan(
            presentation,
            project.projectId,
            roomId,
            before,
            after,
            sourceBefore,
            sourceAfter,
        )
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", SET_ROOM_STATE_FIELDS)
                put("room_id", formatRoomId(roomId))
                put("state_id", stateId)
                put("changed_field_count", changes.size)
                put("message", "The exact room-state field changes are waiting for user approval. No project or ASM source data has changed.")
            }, isError = false),
            plan = presentation,
        )
    }

    private fun planRoomStateCondition(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before changing a room-state condition.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_room_id", "'$rawRoomId' is not a 16-bit hexadecimal room id.")
        val graph = workspace.roomStateGraph(roomId)
            ?: return failure("room_state_graph_unavailable", "The state graph for ${formatRoomId(roomId)} is not safely readable.")
        val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
            ?: return failure("invalid_arguments", "state_id is required.")
        val state = graph.states.singleOrNull { it.id == stateId }
            ?: return failure("state_not_found", "No state '$stateId' exists in ${graph.roomName}.")
        val current = state.condition?.let { condition ->
            runCatching { condition.toProjectRoomStateCondition() }.getOrElse {
                return failure("room_state_graph_unavailable", "State '$stateId' has an invalid typed condition projection.")
            }
        } ?: return failure("asm_predicate_immutable", "State '$stateId' uses executable ASM predicate '${state.executablePredicate}'; edit that predicate in ASM.")
        if (state.defaultState) return failure("default_state_immutable", "The mandatory default fallthrough condition cannot be changed.")
        val expected = parseStateCondition(arguments["expected_condition"])
            .getOrElse { return failure("invalid_arguments", "expected_condition: ${it.message}") }
        val replacement = parseStateCondition(arguments["condition"])
            .getOrElse { return failure("invalid_arguments", "condition: ${it.message}") }
        if (expected != current) {
            return failure("stale_state_condition", "State '$stateId' changed after inspection. Re-run get_room_state_graph and copy the complete expected condition tree.")
        }
        if (replacement.kind == ProjectRoomStateConditionKind.DEFAULT) {
            return failure("invalid_state_condition", "A conditional state cannot become the mandatory default fallthrough.")
        }
        if (replacement == current) return failure("no_changes", "The replacement condition is identical to the current condition.")
        try {
            validateStandaloneStateCondition(replacement)
        } catch (problem: IllegalArgumentException) {
            return failure("invalid_state_condition", problem.message ?: "The replacement condition is invalid.")
        }

        val project = editorState.project
        val key = project.roomKey(roomId)
        val before: RoomModelSnapshot?
        val after: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        if (graph.selectorSourceManaged) {
            val selectors = editorState.asmPlmSourceBridge?.selectors
                ?: return failure("source_unavailable", "Wait for the project ASM selector workspace, then try again.")
            sourceBefore = selectors.sourceText()
            sourceAfter = try {
                selectors.planCondition(roomId, stateId, replacement)
            } catch (problem: Exception) {
                return failure("state_condition_plan_blocked", problem.message ?: "The selector source change could not be planned.")
            }
            if (sourceBefore == sourceAfter) return failure("no_changes", "The selector source already has this condition.")
            before = null
            after = null
        } else {
            if (graph.structuralSourceManaged || project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
                return failure("source_adoption_required", "Adopt this room's state selectors into project ASM before AI condition editing.")
            }
            val currentParser = parser()
                ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
            val staged = snapshotRoomForResize(project.rooms[key] ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            val target = staged.states.singleOrNull { it.id == stateId }
                ?: return failure("state_not_found", "The target state changed while planning.")
            val sourceCondition = target.sourceCondition ?: target.condition
            if (target.sourceStateIndex == null || current.encodedSizeBytes() != replacement.encodedSizeBytes()) {
                staged.stateGraphChanged = true
            }
            target.condition = replacement
            target.conditionChanged = target.sourceCondition?.let { replacement != it } ?: replacement != sourceCondition
            before = RoomModelSnapshot(roomId, project.rooms[key]?.let(::snapshotRoomForResize))
            after = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }
        val order = graph.states.map { it.id }
        val presentation = stateGraphPresentation(
            toolName = SET_ROOM_STATE_CONDITION,
            title = "Edit state condition in ${graph.roomName}",
            roomId = roomId,
            roomName = graph.roomName,
            sourceManaged = graph.selectorSourceManaged,
            operation = "condition",
            stateId = stateId,
            beforeOrder = order,
            afterOrder = order,
            beforeCondition = current,
            afterCondition = replacement,
        )
        pending = StateGraphPlan(presentation, project.projectId, roomId, before, after, sourceBefore, sourceAfter)
        return SmeditMutationPlanningResult(
            SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", presentation.toolName)
                put("room_id", formatRoomId(roomId))
                put("state_id", stateId)
                put("message", "The complete typed condition replacement is waiting for user approval. No project or ASM source data has changed.")
            }, false),
            presentation,
        )
    }

    private fun planAddRoomState(operation: String, arguments: JsonObject): SmeditMutationPlanningResult {
        require(operation == "add" || operation == "duplicate")
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before adding a room state.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_room_id", "'$rawRoomId' is not a 16-bit hexadecimal room id.")
        val graph = workspace.roomStateGraph(roomId)
            ?: return failure("room_state_graph_unavailable", "The state graph for ${formatRoomId(roomId)} is not safely readable.")
        if (graph.states.any { it.condition == null }) {
            return failure("asm_predicate_immutable", "This graph contains executable ASM predicates. Keep its state membership ASM-authored.")
        }
        if (graph.states.size >= 64) {
            return failure("state_limit_reached", "${graph.roomName} already has the supported maximum of 64 states.")
        }
        val templateField = if (operation == "duplicate") "source_state_id" else "template_state_id"
        val expectedField = if (operation == "duplicate") "expected_source_condition" else "expected_template_condition"
        val templateId = arguments.string(templateField)?.trim()?.takeIf(String::isNotEmpty)
            ?: return failure("invalid_arguments", "$templateField is required.")
        val template = graph.states.singleOrNull { it.id == templateId }
            ?: return failure("state_not_found", "No template state '$templateId' exists in ${graph.roomName}.")
        val expectedOrder = arguments.stringList("expected_state_ids")
            ?: return failure("invalid_arguments", "expected_state_ids must be a complete array of state ids.")
        val currentOrder = graph.states.map { it.id }
        if (expectedOrder != currentOrder) {
            return failure("stale_state_order", "The state order changed after inspection. Re-run get_room_state_graph and copy the complete ordered id list.")
        }
        val currentTemplateCondition = template.condition?.let {
            runCatching { it.toProjectRoomStateCondition() }.getOrElse {
                return failure("room_state_graph_unavailable", "State '$templateId' has an invalid typed condition projection.")
            }
        } ?: return failure("asm_predicate_immutable", "State '$templateId' uses an executable ASM predicate.")
        val expectedTemplateCondition = parseStateCondition(arguments[expectedField])
            .getOrElse { return failure("invalid_arguments", "$expectedField: ${it.message}") }
        if (expectedTemplateCondition != currentTemplateCondition) {
            return failure("stale_state_condition", "Template state '$templateId' changed after inspection. Re-run get_room_state_graph and copy its complete condition tree.")
        }
        val condition = parseStateCondition(arguments["condition"])
            .getOrElse { return failure("invalid_arguments", "condition: ${it.message}") }
        if (condition.kind == ProjectRoomStateConditionKind.DEFAULT) {
            return failure("invalid_state_condition", "A new state must be conditional; the room already has its mandatory default fallthrough.")
        }
        try {
            validateStandaloneStateCondition(condition)
        } catch (problem: IllegalArgumentException) {
            return failure("invalid_state_condition", problem.message ?: "The new condition is invalid.")
        }
        val existingConditions = graph.states.mapNotNull { state ->
            state.condition?.let { runCatching { it.toProjectRoomStateCondition() }.getOrNull() }
        }.filter { it.kind != ProjectRoomStateConditionKind.DEFAULT && it.kind != ProjectRoomStateConditionKind.NEVER }
        if (condition.kind != ProjectRoomStateConditionKind.NEVER && condition in existingConditions) {
            return failure("duplicate_state_condition", "That condition already exists in the room; a later duplicate branch could never be selected.")
        }

        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        val live = project.rooms[key]
        val sourceManaged = graph.structuralSourceManaged
        val before: RoomModelSnapshot?
        val after: RoomModelSnapshot?
        val sourcePlan: AsmRoomStatePlan?
        val newStateId: String
        val afterOrder: List<String>
        if (sourceManaged) {
            val room = live?.takeIf { it.states.isNotEmpty() }
                ?: return failure("source_unavailable", "Load ${graph.roomName}'s source-owned state manifest before adding a state.")
            val bridge = editorState.asmPlmSourceBridge
                ?: return failure("source_unavailable", "Wait for the project ASM room workspace, then try again.")
            newStateId = bridge.stateLifecycle.nextId(room)
            sourcePlan = try {
                bridge.stateLifecycle.plan(roomId, graph.roomName, templateId to newStateId, condition) { staged ->
                    val source = requireNotNull(staged.states.firstOrNull { it.id == templateId }) {
                        "The template state is no longer available."
                    }
                    val clone = cloneRoomState(source, newStateId, condition)
                    val index = staged.states.indexOf(source)
                    staged.states.add(if (index == staged.states.lastIndex) index else index + 1, clone)
                }
            } catch (problem: Exception) {
                return failure("state_lifecycle_plan_blocked", problem.message ?: "The source-owned state addition could not be planned.")
            }
            before = null
            after = null
            afterOrder = requireNotNull(sourcePlan).after.states.map { it.id }
        } else {
            if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE ||
                condition.flattened().any { it.sourceDoor != null }
            ) {
                return failure("source_adoption_required", "Adopt this room's state graph into project ASM before adding states in ASM source mode or using symbolic door conditions.")
            }
            val staged = snapshotRoomForResize(live ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            val source = staged.states.singleOrNull { it.id == templateId }
                ?: return failure("state_not_found", "The template state changed while planning.")
            newStateId = nextModelStateId(staged)
            val clone = cloneRoomState(source, newStateId, condition)
            val index = staged.states.indexOf(source)
            staged.states.add(if (index == staged.states.lastIndex) index else index + 1, clone)
            staged.stateGraphChanged = true
            before = RoomModelSnapshot(roomId, live?.let(::snapshotRoomForResize))
            after = RoomModelSnapshot(roomId, staged)
            sourcePlan = null
            afterOrder = staged.states.map { it.id }
        }

        val behavior = listOf(
            "Clones the template's effective scalar fields and state-local edits/command streams.",
            "Retains the template's layout, FX, enemy/GFX, scroll, PLM, background, and X-ray resource identities; later visual edits follow the existing copy-on-write rules.",
        )
        val presentation = stateGraphPresentation(
            toolName = if (operation == "duplicate") DUPLICATE_ROOM_STATE else ADD_ROOM_STATE,
            title = if (operation == "duplicate") "Duplicate state in ${graph.roomName}" else "Add state to ${graph.roomName}",
            roomId = roomId,
            roomName = graph.roomName,
            sourceManaged = sourceManaged,
            operation = operation,
            stateId = newStateId,
            templateStateId = templateId,
            beforeOrder = currentOrder,
            afterOrder = afterOrder,
            afterCondition = condition,
            resourceBehavior = behavior,
        )
        pending = StateLifecyclePlan(presentation, project.projectId, roomId, before, after, sourcePlan)
        return SmeditMutationPlanningResult(
            SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", presentation.toolName)
                put("room_id", formatRoomId(roomId))
                put("template_state_id", templateId)
                put("new_state_id", newStateId)
                put("message", "The complete room-state clone is waiting for user approval. No project model or ASM source has changed.")
            }, false),
            presentation,
        )
    }

    private fun planDeleteRoomState(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before deleting a room state.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_room_id", "'$rawRoomId' is not a 16-bit hexadecimal room id.")
        val graph = workspace.roomStateGraph(roomId)
            ?: return failure("room_state_graph_unavailable", "The state graph for ${formatRoomId(roomId)} is not safely readable.")
        if (graph.states.any { it.condition == null }) {
            return failure("asm_predicate_immutable", "This graph contains executable ASM predicates. Keep its state membership ASM-authored.")
        }
        val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
            ?: return failure("invalid_arguments", "state_id is required.")
        val target = graph.states.singleOrNull { it.id == stateId }
            ?: return failure("state_not_found", "No state '$stateId' exists in ${graph.roomName}.")
        if (target.defaultState) return failure("default_state_immutable", "The mandatory default state cannot be deleted.")
        val expectedOrder = arguments.stringList("expected_state_ids")
            ?: return failure("invalid_arguments", "expected_state_ids must be a complete array of state ids.")
        val currentOrder = graph.states.map { it.id }
        if (expectedOrder != currentOrder) {
            return failure("stale_state_order", "The state order changed after inspection. Re-run get_room_state_graph and copy the complete ordered id list.")
        }
        val currentCondition = target.condition?.let {
            runCatching { it.toProjectRoomStateCondition() }.getOrElse {
                return failure("room_state_graph_unavailable", "State '$stateId' has an invalid typed condition projection.")
            }
        } ?: return failure("asm_predicate_immutable", "State '$stateId' uses an executable ASM predicate.")
        val expectedCondition = parseStateCondition(arguments["expected_condition"])
            .getOrElse { return failure("invalid_arguments", "expected_condition: ${it.message}") }
        if (expectedCondition != currentCondition) {
            return failure("stale_state_condition", "State '$stateId' changed after inspection. Re-run get_room_state_graph and copy its complete condition tree.")
        }
        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
        val roomDetails = workspace.room(roomId)
            ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        val live = project.rooms[key]
        val sourceManaged = graph.structuralSourceManaged
        val before: RoomModelSnapshot?
        val after: RoomModelSnapshot?
        val sourcePlan: AsmRoomStatePlan?
        val afterOrder: List<String>
        if (sourceManaged) {
            if (live?.states.isNullOrEmpty()) {
                return failure("source_unavailable", "Load ${graph.roomName}'s source-owned state manifest before deleting a state.")
            }
            val bridge = editorState.asmPlmSourceBridge
                ?: return failure("source_unavailable", "Wait for the project ASM room workspace, then try again.")
            sourcePlan = try {
                bridge.stateLifecycle.plan(roomId, graph.roomName) { staged ->
                    editorState.deleteRoomStateModelForAi(
                        staged,
                        stateId,
                        currentParser,
                        roomDetails.widthScreens * 16,
                        roomDetails.heightScreens * 16,
                    )
                }
            } catch (problem: Exception) {
                return failure("state_lifecycle_plan_blocked", problem.message ?: "The source-owned state deletion could not be planned.")
            }
            before = null
            after = null
            afterOrder = requireNotNull(sourcePlan).after.states.map { it.id }
        } else {
            if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
                return failure("source_adoption_required", "Adopt this room's state graph into project ASM before deleting states in ASM source mode.")
            }
            val staged = snapshotRoomForResize(live ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            editorState.deleteRoomStateModelForAi(
                staged,
                stateId,
                currentParser,
                roomDetails.widthScreens * 16,
                roomDetails.heightScreens * 16,
            )
            before = RoomModelSnapshot(roomId, live?.let(::snapshotRoomForResize))
            after = RoomModelSnapshot(roomId, staged)
            sourcePlan = null
            afterOrder = staged.states.map { it.id }
        }

        val resourceConsumers = graph.states.flatMap { state -> state.resources.entries().map { it.first to (it.second to state.id) } }
            .groupBy({ it.first to it.second.first }, { it.second.second })
        val shared = target.resources.entries().mapNotNull { (kind, id) ->
            resourceConsumers[kind to id].orEmpty().filter { it != stateId }.takeIf { it.isNotEmpty() }?.let { kind to it }
        }
        val sharedKinds = shared.map { it.first }.toSet()
        val uniqueKinds = target.resources.entries().map { it.first }.filter { it !in sharedKinds }
        val behavior = buildList {
            if (shared.isNotEmpty()) add("Preserves shared ${shared.joinToString { (kind, consumers) -> "$kind (${consumers.joinToString()})" }} resources for surviving states.")
            if (uniqueKinds.isNotEmpty()) add("The deleted state's unique ${uniqueKinds.joinToString()} resources become unreferenced and are cleaned by the lifecycle transaction.")
            add("Removes only state '$stateId'; the mandatory default state remains last.")
        }
        val presentation = stateGraphPresentation(
            toolName = DELETE_ROOM_STATE,
            title = "Delete state from ${graph.roomName}",
            roomId = roomId,
            roomName = graph.roomName,
            sourceManaged = sourceManaged,
            operation = "delete",
            stateId = stateId,
            beforeOrder = currentOrder,
            afterOrder = afterOrder,
            beforeCondition = currentCondition,
            resourceBehavior = behavior,
        )
        pending = StateLifecyclePlan(presentation, project.projectId, roomId, before, after, sourcePlan)
        return SmeditMutationPlanningResult(
            SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", DELETE_ROOM_STATE)
                put("room_id", formatRoomId(roomId))
                put("state_id", stateId)
                put("message", "The complete room-state deletion is waiting for user approval. No project model or ASM source has changed.")
            }, false),
            presentation,
        )
    }

    private fun planRoomStateOrder(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before reordering room states.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_room_id", "'$rawRoomId' is not a 16-bit hexadecimal room id.")
        val graph = workspace.roomStateGraph(roomId)
            ?: return failure("room_state_graph_unavailable", "The state graph for ${formatRoomId(roomId)} is not safely readable.")
        if (graph.states.any { it.condition == null }) {
            return failure("asm_predicate_immutable", "This graph contains executable ASM predicates; reorder it in ASM so predicate authority remains explicit.")
        }
        if ("expected_state_ids" !in arguments || "state_ids" !in arguments) {
            return failure("invalid_arguments", "expected_state_ids and state_ids must both contain complete ordered state-id arrays.")
        }
        val expected = arguments.stringList("expected_state_ids")
            ?: return failure("invalid_arguments", "expected_state_ids must be a complete array of state ids.")
        val replacement = arguments.stringList("state_ids")
            ?: return failure("invalid_arguments", "state_ids must be a complete array of state ids.")
        val current = graph.states.map { it.id }
        if (expected != current) {
            return failure("stale_state_order", "The state order changed after inspection. Re-run get_room_state_graph and copy the complete ordered id list.")
        }
        if (replacement.size != current.size || replacement.distinct().size != replacement.size || replacement.toSet() != current.toSet()) {
            return failure("invalid_state_order", "state_ids must contain every current state identity exactly once.")
        }
        val defaults = graph.states.filter(SmeditRoomStateGraphState::defaultState)
        if (defaults.size != 1 || graph.states.lastOrNull()?.defaultState != true) {
            return failure("room_state_graph_unavailable", "The graph does not have exactly one mandatory default state in last position.")
        }
        val defaultId = defaults.single().id
        if (replacement.lastOrNull() != defaultId) {
            return failure("invalid_state_order", "The mandatory default state '$defaultId' must remain last.")
        }
        if (replacement == current) return failure("no_changes", "The replacement order is identical to the current selector order.")

        val project = editorState.project
        val key = project.roomKey(roomId)
        val before: RoomModelSnapshot?
        val after: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        if (graph.selectorSourceManaged) {
            val selectors = editorState.asmPlmSourceBridge?.selectors
                ?: return failure("source_unavailable", "Wait for the project ASM selector workspace, then try again.")
            sourceBefore = selectors.sourceText()
            sourceAfter = try {
                selectors.planOrder(roomId, replacement)
            } catch (problem: Exception) {
                return failure("state_order_plan_blocked", problem.message ?: "The selector-order source change could not be planned.")
            }
            before = null
            after = null
        } else {
            if (graph.structuralSourceManaged || project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
                return failure("source_adoption_required", "Adopt this room's state selectors into project ASM before AI reordering.")
            }
            val currentParser = parser()
                ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
            val staged = snapshotRoomForResize(project.rooms[key] ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            val byId = staged.states.associateBy { it.id }
            if (byId.keys != current.toSet()) {
                return failure("stale_state_order", "The project state identities changed while the order was being planned. Re-run get_room_state_graph.")
            }
            staged.states.clear()
            staged.states.addAll(replacement.map(byId::getValue))
            staged.stateGraphChanged = true
            before = RoomModelSnapshot(roomId, project.rooms[key]?.let(::snapshotRoomForResize))
            after = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }
        val presentation = stateGraphPresentation(
            toolName = REORDER_ROOM_STATES,
            title = "Reorder states in ${graph.roomName}",
            roomId = roomId,
            roomName = graph.roomName,
            sourceManaged = graph.selectorSourceManaged,
            operation = "reorder",
            beforeOrder = current,
            afterOrder = replacement,
        )
        pending = StateGraphPlan(presentation, project.projectId, roomId, before, after, sourceBefore, sourceAfter)
        return SmeditMutationPlanningResult(
            SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", presentation.toolName)
                put("room_id", formatRoomId(roomId))
                put("message", "The complete selector-order replacement is waiting for user approval. No project or ASM source data has changed.")
            }, false),
            presentation,
        )
    }

    private fun stateGraphPresentation(
        toolName: String,
        title: String,
        roomId: Int,
        roomName: String,
        sourceManaged: Boolean,
        operation: String,
        stateId: String? = null,
        templateStateId: String? = null,
        beforeOrder: List<String>,
        afterOrder: List<String>,
        beforeCondition: ProjectRoomStateCondition? = null,
        afterCondition: ProjectRoomStateCondition? = null,
        resourceBehavior: List<String> = emptyList(),
    ) = SmeditMutationPlan(
        id = UUID.randomUUID().toString(),
        toolName = toolName,
        title = title,
        musicData = 0,
        musicTrack = 0,
        affectedRoomCount = 1,
        affectedStateCount = if (operation == "reorder") afterOrder.size else 1,
        affectedRoomPreview = listOf("$roomName (${formatRoomId(roomId)})"),
        excludedRoomIds = emptyList(),
        excludedAreas = emptyList(),
        warnings = if (operation in setOf("reorder", "add", "duplicate")) listOf("Room-state selectors are priority ordered: the first true condition wins and the default remains last.") else emptyList(),
        kind = SmeditMutationPlanKind.STATE_GRAPH,
        stateGraph = SmeditRoomStateGraphMutationPlan(
            operation = operation,
            roomId = formatRoomId(roomId),
            roomName = roomName,
            stateId = stateId,
            templateStateId = templateStateId,
            sourceManaged = sourceManaged,
            beforeOrder = beforeOrder,
            afterOrder = afterOrder,
            beforeCondition = beforeCondition,
            afterCondition = afterCondition,
            resourceBehavior = resourceBehavior,
        ),
    )

    private fun nextModelStateId(room: RoomEdits): String {
        var ordinal = 1
        while (room.states.any { it.id == "state-new-$ordinal" }) ordinal++
        return "state-new-$ordinal"
    }

    private fun cloneRoomState(
        template: RoomStateEdits,
        id: String,
        condition: ProjectRoomStateCondition,
    ) = RoomStateEdits(
        id = id,
        templateSourceStateIndex = requireNotNull(template.baseSourceStateIndex()) {
            "Template state '${template.id}' has no ROM source/template state."
        },
        condition = condition,
        resources = template.resources.copy(),
        conditionChanged = true,
        operations = template.operations.toMutableList(),
        plmChanges = template.plmChanges.toMutableList(),
        enemyChanges = template.enemyChanges.toMutableList(),
        scrollChanges = template.scrollChanges.toMutableList(),
        fxChange = template.fxChange?.copy(),
        doorFxChanges = template.doorFxChanges.mapValuesTo(linkedMapOf()) { it.value.copy() },
        stateDataChange = template.stateDataChange?.copy(),
        customScrollCommands = template.customScrollCommands.mapValuesTo(linkedMapOf()) { it.value.toMutableList() },
    )

    private fun SmeditRoomStateResourceLinks.entries() = listOf(
        "layout" to level,
        "FX" to effects,
        "enemy population" to enemies,
        "enemy GFX" to enemyGraphics,
        "initial scroll" to scrolling,
        "PLM/object" to placedObjects,
        "background" to background,
        "special X-ray" to specialXray,
    )

    private fun parseStateCondition(element: kotlinx.serialization.json.JsonElement?): Result<ProjectRoomStateCondition> = runCatching {
        var nodes = 0
        fun parse(value: kotlinx.serialization.json.JsonElement?, depth: Int): ProjectRoomStateCondition {
            require(depth <= 8 && ++nodes <= 64) { "Condition tree exceeds 8 levels or 64 nodes." }
            val objectValue = value as? JsonObject ?: error("must be an object")
            require(objectValue.keys.all { it in setOf("kind", "argument", "negated", "children", "source_door") }) {
                "contains an unsupported field"
            }
            val kindName = (objectValue["kind"] as? JsonPrimitive)?.contentOrNull ?: error("kind is required")
            val kind = ProjectRoomStateConditionKind.entries.singleOrNull { it.isRoomSelectorKind && it.name == kindName }
                ?: error("unknown kind '$kindName'")
            val argument = if ("argument" in objectValue) {
                (objectValue["argument"] as? JsonPrimitive)?.intOrNull ?: error("argument must be a 16-bit integer")
            } else null
            require(argument == null || argument in 0..0xFFFF) { "argument must be a 16-bit integer" }
            val negated = if ("negated" in objectValue) {
                (objectValue["negated"] as? JsonPrimitive)?.booleanOrNull ?: error("negated must be boolean")
            } else false
            val children = when (val raw = objectValue["children"]) {
                null -> emptyList()
                is JsonArray -> raw.map { parse(it, depth + 1) }
                else -> error("children must be an array")
            }
            val sourceDoor = (objectValue["source_door"] as? JsonObject)?.let { door ->
                require(door.keys.all { it in setOf("room_id", "project_room_id", "identity") }) { "source_door contains an unsupported field" }
                val identity = (door["identity"] as? JsonPrimitive)?.intOrNull
                    ?.takeIf { it in 0..0xFFFF } ?: error("source_door.identity is required")
                val projectRoomId = (door["project_room_id"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)
                val sourceRoomId = (door["room_id"] as? JsonPrimitive)?.contentOrNull?.let(::parseRoomId)
                require((projectRoomId == null) != (sourceRoomId == null)) {
                    "source_door requires exactly one of room_id or project_room_id"
                }
                ProjectSourceDoorReference(sourceRoomId ?: 0, identity, projectRoomId)
            }
            return projectRoomStateCondition(kind, argument, negated, children, sourceDoor)
        }
        parse(element, 0)
    }

    private fun validateStandaloneStateCondition(condition: ProjectRoomStateCondition) {
        val fallback = projectRoomStateCondition(ProjectRoomStateConditionKind.DEFAULT)
        SourceRoomSelectors(
            order = listOf("candidate", "default"),
            conditions = mapOf("candidate" to condition, "default" to fallback),
        )
    }

    private fun planRoomCreation(
        operation: String,
        arguments: JsonObject,
        stage: (PendingPlan) -> Unit = { pending = it },
    ): SmeditMutationPlanningResult {
        require(operation == "blank" || operation == "clone")
        val toolName = if (operation == "clone") CLONE_ROOM else CREATE_ROOM
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before creating a room.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
        val sourceWorkspaceRevision = workspace.mutationRevision()
        val name = arguments.string("name")?.trim()?.takeIf(String::isNotEmpty)
            ?: return failure("invalid_arguments", "name is required and cannot be blank.")
        val area = arguments.intIn("area", 0, 6)
            ?: return failure("invalid_arguments", "area must be an integer from 0 (Crateria) through 6 (Ceres).")
        val automatic = operation == "blank" && "map_x" !in arguments && "map_y" !in arguments
        val position = if (!automatic) null else runCatching {
            editorState.suggestRoomPosition(currentParser, area, requireNotNull(arguments.intIn("width", 1, 16)),
                requireNotNull(arguments.intIn("height", 1, 16)))
        }.getOrNull() ?: return failure("placement_unavailable", "No empty footprint found. Check the dimensions and area.")
        val mapX = position?.first ?: arguments.intIn("map_x", 0, MinimapData.MAP_WIDTH - 1)
            ?: return failure("invalid_arguments", "map_x must be an integer from 0 through ${MinimapData.MAP_WIDTH - 1}.")
        val mapY = position?.second ?: arguments.intIn("map_y", 0, MinimapData.ROOM_MAP_HEIGHT - 1)
            ?: return failure("invalid_arguments", "map_y must be an integer from 0 through ${MinimapData.ROOM_MAP_HEIGHT - 1}.")
        val copyDoors = if (operation == "clone") {
            arguments.optionalBoolean("copy_doors")
                ?: if ("copy_doors" in arguments) {
                    return failure("invalid_arguments", "copy_doors must be true or false.")
                } else true
        } else false
        val width = if (operation == "blank") arguments.intIn("width", 1, 16)
            ?: return failure("invalid_arguments", "width must be an integer from 1 through 16.") else 1
        val height = if (operation == "blank") arguments.intIn("height", 1, 16)
            ?: return failure("invalid_arguments", "height must be an integer from 1 through 16.") else 1
        val tileset = if (operation == "blank") arguments.intIn("tileset", 0, 28)
            ?: return failure("invalid_arguments", "tileset must be an integer from 0 through 28.") else 0

        var sourceRoomId: Int? = null
        var sourceRoomName: String? = null
        var sourceStateId: String? = null
        var sourceStateCondition: String? = null
        if (operation == "clone") {
            val rawSourceRoomId = arguments.string("source_room_id")
                ?: return failure("invalid_arguments", "source_room_id is required.")
            sourceRoomId = parseRoomId(rawSourceRoomId)
                ?: return failure("invalid_room_id", "'$rawSourceRoomId' is not a 16-bit hexadecimal room id.")
            val graph = workspace.roomStateGraph(sourceRoomId)
                ?: return failure("room_state_graph_unavailable", "The state graph for ${formatRoomId(sourceRoomId)} is not safely readable.")
            sourceRoomName = graph.roomName
            sourceStateId = arguments.string("source_state_id")?.trim()?.takeIf(String::isNotEmpty)
                ?: return failure("invalid_arguments", "source_state_id is required.")
            val sourceState = graph.states.singleOrNull { it.id == sourceStateId }
                ?: return failure("state_not_found", "No state '$sourceStateId' exists in ${graph.roomName}.")
            val expectedOrder = arguments.stringList("expected_state_ids")
                ?: return failure("invalid_arguments", "expected_state_ids must be a complete array of state ids.")
            if (expectedOrder != graph.states.map { it.id }) {
                return failure("stale_state_order", "The source state order changed after inspection. Re-run get_room_state_graph and copy the complete ordered id list.")
            }
            val currentCondition = sourceState.condition?.let {
                runCatching { it.toProjectRoomStateCondition() }.getOrElse {
                    return failure("room_state_graph_unavailable", "State '$sourceStateId' has an invalid typed condition projection.")
                }
            } ?: return failure(
                "asm_predicate_unsupported",
                "State '$sourceStateId' uses executable ASM predicate '${sourceState.executablePredicate}'. Clone a typed state, or materialize that predicate as a typed condition first.",
            )
            val expectedCondition = parseStateCondition(arguments["expected_source_condition"])
                .getOrElse { return failure("invalid_arguments", "expected_source_condition: ${it.message}") }
            if (expectedCondition != currentCondition) {
                return failure("stale_state_condition", "Source state '$sourceStateId' changed after inspection. Re-run get_room_state_graph and copy its complete condition tree.")
            }
            sourceStateCondition = sourceState.summary
        }

        val project = editorState.project
        val before = try {
            snapshotProject(project)
        } catch (problem: Exception) {
            return failure("room_creation_plan_failed", problem.message ?: "The project could not be snapshotted for room creation.")
        }
        val detached = EditorState().also { it.installDetachedAiPlanningProject(snapshotProject(before)) }
        val created: ProjectNewRoom
        val regions: RoomTileRegions?
        try {
            regions = arguments["regions"]?.let {
                require(operation == "blank") { "Only create_room accepts layout regions." }
                RoomTileRegions(editorState, currentParser, it, width * 16, height * 16)
            }
            if (sourceRoomId != null) {
                val runtime = workspace.roomRuntime(sourceRoomId)
                created = if (runtime != null) {
                    stageRuntimeRoomClone(
                        detached = detached,
                        parser = currentParser,
                        runtime = runtime,
                        sourceRoomId = sourceRoomId,
                        sourceStateId = requireNotNull(sourceStateId),
                        name = name,
                        area = area,
                        mapX = mapX,
                        mapY = mapY,
                        copyDoors = copyDoors,
                    )
                } else {
                    val header = currentParser.readRoomHeader(sourceRoomId)
                        ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(sourceRoomId)}.")
                    detached.loadRoom(sourceRoomId, currentParser, header)
                    detached.switchRoomState(requireNotNull(sourceStateId), currentParser)
                    require(detached.currentStateId == sourceStateId) {
                        "The exact source state '$sourceStateId' could not be loaded. Reinspect the room before cloning."
                    }
                    detached.createNewRoom(
                        NewRoomCreationRequest(name, true, copyDoors, area, mapX, mapY, width, height, tileset),
                        currentParser,
                    )
                }
            } else {
                val bg = arguments["library_background"]?.let { editorState.regionBackground(currentParser, it) }
                require(bg == null || bg.tileset == tileset) { "Match the donor tileset ${bg?.tileset} for this library background." }
                val blank = detached.createNewRoom(
                    NewRoomCreationRequest(name, false, false, area, mapX, mapY, width, height, tileset,
                        includeEmbeddedLayer2 = bg == null, libraryBackgroundPointer = bg?.pointer, libraryBackgroundMotion = bg?.motion),
                    currentParser,
                )
                created = if (regions == null) blank else {
                    val data = regions.render(Base64.getDecoder().decode(blank.initialState.levelDataBase64))
                    val seed = blank.initialState.copy(levelDataBase64 = Base64.getEncoder().encodeToString(data))
                    blank.copy(initialState = seed).also { detached.project.newRooms[detached.project.newRooms.lastIndex] = it }
                }
            }
        } catch (problem: Exception) {
            return failure("room_creation_plan_failed", problem.message ?: "The room could not be safely staged.")
        }
        val after = snapshotProject(detached.project)
        val behavior = if (operation == "blank") {
            buildList {
                add(if (regions == null) "Starts with an empty editable room layout."
                    else "Creates an editable layout from these regions in order. Block indices use the destination tileset.")
                if (automatic) add("Suggested empty position ($mapX, $mapY).")
                arguments["library_background"]?.let { add("Uses the library background and motion from $it.") }
                if (regions != null) addAll(regions.summary)
                add("Blue initial scroll cells, default None FX, and no objects, enemies, doors, or save station.")
                add("Adds automatic vanilla pause-map outline tiles inside the requested empty footprint.")
            }
        } else {
            buildList {
                add("Copies only source state '$sourceStateId' into the new room's single default state; it does not copy the source room's state graph.")
                add("Copies the effective layout, scalar fields, default FX, objects, scroll-trigger commands, enemies/GFX, initial scrolls, background, and X-ray/setup/main ASM pointers.")
                if (copyDoors) add("Copies ${created.doors.size} outgoing connection(s) as independent DoorDefs; incoming and reciprocal connections are not created.")
                else add("Does not copy outgoing, incoming, or reciprocal connections.")
                add("Does not copy save stations. Door-selected FX records are excluded; only the selected state's default FX record is copied.")
            }
        }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = toolName,
            title = if (operation == "clone") "Clone ${sourceRoomName ?: "room"} as $name" else "Create room $name",
            musicData = created.initialState.musicData,
            musicTrack = created.initialState.musicTrack,
            affectedRoomCount = 1,
            affectedStateCount = 1,
            affectedRoomPreview = listOf("$name (${created.id})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = emptyList(),
            kind = SmeditMutationPlanKind.ROOM_CREATION,
            roomCreation = SmeditRoomCreationMutationPlan(
                operation = operation,
                projectRoomId = created.id,
                roomName = created.name,
                areaIndex = created.header.area,
                areaName = MinimapData.AREA_NAMES[created.header.area],
                mapX = created.header.mapX,
                mapY = created.header.mapY,
                widthScreens = created.header.width,
                heightScreens = created.header.height,
                tileset = created.initialState.tileset,
                sourceRoomId = sourceRoomId?.let(::formatRoomId),
                sourceRoomName = sourceRoomName,
                sourceStateId = sourceStateId,
                sourceStateCondition = sourceStateCondition,
                copyDoors = copyDoors,
                copiedDoorCount = created.doors.size,
                resourceBehavior = behavior,
            ),
        )
        if (workspace.mutationRevision() != sourceWorkspaceRevision) {
            return failure(
                "room_creation_plan_stale",
                "Live ASM source changed while the room plan was being staged. Reinspect the source room and try again.",
            )
        }
        stage(RoomCreationPlan(
            presentation = presentation,
            projectId = project.projectId,
            before = before,
            after = after,
            sourceRomDigest = romDigest(currentParser),
            workspaceRevisionDigest = sourceWorkspaceRevision,
            donors = regions?.sources.orEmpty(),
        ))
        return SmeditMutationPlanningResult(
            SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", toolName)
                put("project_room_id", created.id)
                put("room_name", created.name)
                put("area", created.header.area)
                put("map_x", created.header.mapX)
                put("map_y", created.header.mapY)
                put("width", created.header.width)
                put("height", created.header.height)
                put("copied_door_count", created.doors.size)
                put("message", "The detached room snapshot is waiting for user approval. No project, ROM, minimap, or ASM source data has changed.")
            }, false),
            presentation,
        )
    }

    /** Snapshot one explicit effective runtime state without changing the live editor selection. */
    private fun stageRuntimeRoomClone(
        detached: EditorState,
        parser: RomParser,
        runtime: SmeditRoomRuntimeDetails,
        sourceRoomId: Int,
        sourceStateId: String,
        name: String,
        area: Int,
        mapX: Int,
        mapY: Int,
        copyDoors: Boolean,
    ): ProjectNewRoom {
        require(!copyDoors || runtime.doors.none { it.camera?.setup?.mode?.let { mode -> mode != com.supermetroid.editor.data.CameraMode.PRESERVE } == true }) {
            "Camera-managed outgoing connections depend on their destination project. Choose Keep existing camera behavior before copying those doors, or clone with copy_doors=false."
        }
        val errors = runtime.problems.filter { it.severity.equals("error", ignoreCase = true) }
        require(errors.isEmpty()) {
            "Clone blocked by ${errors.first().category}: ${errors.first().message}"
        }
        val sourceRuntime = requireNotNull(runtime.states.singleOrNull { it.id == sourceStateId }) {
            "The exact source state '$sourceStateId' is no longer available."
        }
        val details = sourceRuntime.details
        require(details.readable) { "Source state '$sourceStateId' is not completely readable." }
        val stateModel = editorState.roomSourceSnapshot(sourceRoomId, parser).let { room ->
            room to requireNotNull(room.states.singleOrNull { it.id == sourceStateId }) {
                "The source state manifest changed while the clone was being planned."
            }
        }
        val levelData = requireNotNull(editorState.effectiveLevelDataForAi(stateModel.first, stateModel.second, parser)) {
            "The source state's effective layout is unavailable."
        }
        val tileset = requireNotNull(details.tileset) { "The source state's tileset is unavailable." }
        val baseHeader = requireNotNull(parser.readRoomHeader(sourceRoomId)) { "The source room header is unavailable." }
        val sourceHeader = editorState.applyHeaderChanges(baseHeader)
        require(runtime.widthScreens == sourceHeader.width && runtime.heightScreens == sourceHeader.height) {
            "The source room dimensions changed while the clone was being planned."
        }

        val destinationMap = detached.effectiveProjectMinimapData(parser, area).first
        val blank = detached.createNewRoom(
            NewRoomCreationRequest(
                name = name,
                cloneCurrentRoom = false,
                copyDoors = false,
                area = area,
                mapX = mapX,
                mapY = mapY,
                width = runtime.widthScreens,
                height = runtime.heightScreens,
                tileset = tileset,
            ),
            parser,
        )

        val objects = sourceRuntime.objects.sortedBy(SmeditRoomObject::index).filterNot { it.plmId == 0xB76F }
        require(objects.none { it.greyDoorUnlock?.asmPredicate != null }) {
            "Replace executable grey door conditions with guided conditions before using this state as a room seed."
        }
        val scrollCommands = linkedMapOf<Int, List<ScrollCommand>>()
        val plms = objects.mapIndexed { index, objectEntry ->
            if (objectEntry.plmId == 0xB703) {
                val commands = requireNotNull(objectEntry.scrollCommands) {
                    "Clone needs a readable command stream for scroll trigger ${objectEntry.index}."
                }.map { ScrollCommand(it.screenIndex, it.value) }
                validateScrollCommands(commands, runtime.widthScreens * runtime.heightScreens)
                scrollCommands[index] = commands
            }
            ProjectPlmEntry(
                id = objectEntry.plmId,
                x = objectEntry.x,
                y = objectEntry.y,
                param = when {
                    index in scrollCommands -> 0
                    objectEntry.greyDoorUnlock != null -> objectEntry.parameter or 0x8000
                    else -> objectEntry.parameter
                },
                greyDoorUnlock = objectEntry.greyDoorUnlock,
                switchOptions = objectEntry.switchOptions,
            )
        }.toMutableList()
        val camera = detached.project.rooms[detached.project.roomKey(sourceRoomId)]
        val occupied = plms.mapTo(mutableSetOf()) { it.x to it.y }
        camera?.cameraTriggers.orEmpty().filter { it.stateId == "*" || it.stateId == sourceStateId }.forEach { trigger ->
            val preset = requireNotNull(camera?.cameraPresets?.singleOrNull { it.id == trigger.presetId }) { "Repair the camera trigger's preset before cloning this state." }
            val entries = com.supermetroid.editor.rom.cameraTriggerEntries(trigger, preset, runtime.widthScreens, runtime.heightScreens, 0)
            require(entries.all { occupied.add(it.x to it.y) }) { "The camera trigger overlaps another object. Move its activation area before cloning this state." }
            scrollCommands[plms.size] = preset.values.mapIndexed { index, value -> ScrollCommand(index, value) }
            plms.addAll(entries.map { ProjectPlmEntry(it.id, it.x, it.y, it.param, it.greyDoorUnlock, it.switchOptions) })
        }
        val enemies = sourceRuntime.enemies.sortedBy(SmeditPlacedEnemy::index).map { enemy ->
            ProjectEnemyEntry(
                enemy.enemyId,
                enemy.x,
                enemy.y,
                enemy.initParam,
                enemy.properties,
                enemy.extra1,
                enemy.extra2,
                enemy.extra3,
            )
        }
        // The runtime view has already resolved GFX transfers, including actors using shared or global tiles.
        val enemyGfx = sourceRuntime.enemyGraphics.map { gfx ->
            ProjectEnemyGfxEntry(gfx.enemyId, gfx.vramDestination)
        }
        val scrolls = MutableList(runtime.widthScreens * runtime.heightScreens) { 1 }
        sourceRuntime.initialScrollCells.forEach { cell ->
            require(cell.x in 0 until runtime.widthScreens && cell.y in 0 until runtime.heightScreens && cell.value in 0..2) {
                "The source state's initial scroll grid is invalid."
            }
            scrolls[cell.y * runtime.widthScreens + cell.x] = cell.value
        }
        require(sourceRuntime.initialScrollCells.size == scrolls.size) {
            "The source state's complete initial scroll grid is unavailable."
        }
        val fxEntries = editorState.effectiveFxEntries(sourceRoomId, parser, sourceStateId)
            .filter(RomParser.FxEntry::isDefault)
            .map { fx ->
                ProjectFxEntry(
                    fx.doorSelect,
                    fx.liquidSurfaceStart,
                    fx.liquidSurfaceNew,
                    fx.liquidSpeed,
                    fx.liquidDelay,
                    fx.fxType,
                    fx.fxBitA,
                    fx.fxBitB,
                    fx.fxBitC,
                    fx.paletteFxBitflags,
                    fx.tileAnimBitflags,
                    fx.paletteBlend,
                )
            }.ifEmpty { listOf(ProjectFxEntry()) }
        val doors = if (copyDoors) runtime.doors.map { door ->
            val destinationId = when (door.kind) {
                "connection" -> requireNotNull(door.destinationRoomId?.let(::parseRoomId)) {
                    "Door ${door.index + 1} has no readable destination."
                }
                "elevator_placeholder" -> 0
                else -> error("Door ${door.index + 1} has unsupported kind '${door.kind}'.")
            }
            val projectDestination = detached.project.newRoomForPreviewId(destinationId)
            ProjectDoorDefinition(
                destination = projectDestination?.let { detached.project.newRoomDestination(it.id) }
                    ?: detached.project.romRoomDestination(destinationId),
                bitflag = door.bitflag,
                doorCapCode = door.doorCapCode,
                screenX = door.screenX,
                screenY = door.screenY,
                distFromDoor = door.distanceFromDoor,
                entryCode = door.entryCode,
                sourceDoorDefPtr = door.doorDefPointer,
                arrivalAsmLabel = door.arrivalLabel,
            )
        } else emptyList()
        val initialState = ProjectNewRoomState(
            levelDataBase64 = Base64.getEncoder().encodeToString(levelData),
            tileset = tileset,
            musicData = details.musicData ?: 0,
            musicTrack = details.musicTrack ?: 0,
            fxEntries = fxEntries.toMutableList(),
            enemies = enemies.toMutableList(),
            enemyGfx = enemyGfx.toMutableList(),
            bgScrolling = details.bgScrolling ?: 0,
            scrollData = scrolls,
            xraySpecialCasingPtr = details.xraySpecialCasingPointer ?: 0,
            mainAsmPtr = details.mainAsmPointer ?: 0,
            plms = plms.toMutableList(),
            bgDataPtr = details.backgroundPointer ?: 0,
            setupAsmPtr = details.setupAsmPointer ?: 0,
            enemyKillCount = sourceRuntime.killCount ?: 0,
            scrollCommands = scrollCommands,
        )
        val sourceAreaRooms = parser.roomCatalog.rooms.mapNotNull { info ->
            parser.readRoomHeader(info.getRoomIdAsInt())?.let(editorState::applyHeaderChanges)
        }.filter { it.area == sourceHeader.area }
        val sourceTiles = extractRoomTiles(
            editorState.effectiveProjectMinimapData(parser, sourceHeader.area).first,
            sourceHeader.mapX,
            sourceHeader.mapY,
            sourceHeader.width,
            sourceHeader.height,
            roomMapOwnershipMask(sourceHeader, sourceAreaRooms),
        )
        if (sourceTiles.hasVisibleMinimapTile()) {
            persistMinimapData(
                parser,
                detached.project,
                placeRoomTilesNonEmpty(destinationMap, mapX, mapY, runtime.widthScreens, runtime.heightScreens, sourceTiles),
            )
        }
        val clone = blank.copy(
            origin = ProjectNewRoomOrigin.CLONED,
            sourceProjectRoomId = detached.project.newRoomForPreviewId(sourceRoomId)?.id,
            sourceRoomId = sourceRoomId,
            header = blank.header.copy(
                upScroller = sourceHeader.upScroller,
                downScroller = sourceHeader.downScroller,
                creBitflag = sourceHeader.creBitflag,
            ),
            initialState = initialState,
            doors = doors.toMutableList(),
        )
        detached.project.newRooms[detached.project.newRooms.indexOfFirst { it.id == blank.id }] = clone
        return clone
    }

    private fun planPatch(arguments: JsonObject) = try {
        planPatchChecked(arguments)
    } catch (problem: Exception) {
        failure("patch_plan_failed", problem.message ?: "The patch plan could not be created.")
    }

    private fun planPatchChecked(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before changing patches.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val project = editorState.project
        if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
            return failure(
                "asm_source_unsupported",
                "Approval-backed patch writes in ASM-source mode are not yet supported. No project data was changed.",
            )
        }
        val identifier = arguments.string("patch")?.trim()?.takeIf(String::isNotEmpty)
            ?: return failure("invalid_arguments", "patch is required.")
        val patch = resolveProjectPatch(project, identifier)
            ?: return failure("patch_not_found", "No patch uniquely matches '$identifier'.")
        if (patch.configType == INTRO_SEQUENCE_CONFIG_TYPE) {
            return failure(
                "patch_unsupported",
                "The Intro Sequence Manager has additional project-owned data and is not yet safe for AI patch mutation.",
            )
        }
        val requestedEnabled = arguments.optionalBoolean("enabled")
            ?: if ("enabled" in arguments) return failure("invalid_arguments", "enabled must be true or false.") else null
        val requestedValues = arguments.integerMap("values")
            ?: return failure("invalid_arguments", "values must be an object whose values are integers.")
        if (requestedEnabled == null && requestedValues.isEmpty()) {
            return failure("invalid_arguments", "Provide enabled, one or more configuration values, or both.")
        }
        val schema = SmeditPatchCatalog.configSchema(patch.configType ?: patch.id)
        if (requestedValues.isNotEmpty() && schema == null) {
            return failure("patch_not_configurable", "'${patch.name}' does not expose typed configuration fields.")
        }
        val fields = schema?.fields.orEmpty().associateBy { it.key }
        val unknownKeys = requestedValues.keys - fields.keys
        if (unknownKeys.isNotEmpty()) {
            return failure(
                "unknown_config_field",
                "Unknown ${patch.name} configuration field(s): ${unknownKeys.sorted().joinToString()}. Use get_patch for canonical keys.",
            )
        }
        requestedValues.forEach { (key, value) ->
            val field = fields.getValue(key)
            val minimum = field.logicalMin ?: field.min
            val maximum = field.logicalMax ?: field.max
            if (value !in minimum..maximum) {
                return failure("config_out_of_range", "${field.label} must be from $minimum through $maximum.")
            }
            if (field.choices.isNotEmpty() && field.choices.none { it.value == value }) {
                return failure(
                    "invalid_config_choice",
                    "${field.label} must be one of ${field.choices.joinToString { "${it.label}=${it.value}" }}.",
                )
            }
        }
        if (patch.configType == CONTROLLER_CONFIG_TYPE && requestedValues.isNotEmpty()) {
            return failure(
                "configuration_unsupported",
                "Controller bindings require collision-aware action swaps and are not enabled for AI mutation yet.",
            )
        }
        if (patch.configType == BOMB_CONFIG_TYPE && BOMB_MAX_ACTIVE_KEY in requestedValues &&
            BOMB_COOLDOWN_FRAMES_KEY !in requestedValues
        ) {
            return failure(
                "configuration_requires_companion_field",
                "Changing the bomb slot limit also derives cooldown. Include cooldown_frames explicitly so the approval plan is exact.",
            )
        }

        var afterConfigValue = patch.configValue
        val afterConfigData = patch.configData.orEmpty().toMutableMap()
        val normalizedValues = linkedMapOf<String, Int>()
        when (patch.configType) {
            CERES_ESCAPE_CONFIG_TYPE, ZEBES_ESCAPE_CONFIG_TYPE -> {
                val aliases = requestedValues.filterKeys { it in CONFIG_VALUE_ALIASES }
                if (aliases.values.distinct().size > 1) {
                    return failure("conflicting_config_aliases", "Escape timer aliases must specify the same value.")
                }
                aliases.values.singleOrNull()?.let { seconds ->
                    afterConfigValue = seconds
                    normalizedValues["seconds"] = seconds
                }
            }
            SHORT_CHARGE_CONFIG_TYPE -> {
                val aliases = requestedValues.filterKeys { it == SHORT_CHARGE_STAGES_KEY || it == SHORT_CHARGE_TAPS_KEY }
                if (aliases.values.distinct().size > 1) {
                    return failure("conflicting_config_aliases", "Short Charge stages and taps must specify the same value.")
                }
                aliases.values.singleOrNull()?.let { stages ->
                    afterConfigValue = null
                    afterConfigData.keys.removeAll { it == SHORT_CHARGE_STAGES_KEY || it == SHORT_CHARGE_TAPS_KEY }
                    afterConfigData[SHORT_CHARGE_STAGES_KEY] = stages
                    normalizedValues[SHORT_CHARGE_STAGES_KEY] = stages
                }
            }
            else -> {
                afterConfigData.putAll(requestedValues)
                normalizedValues.putAll(requestedValues)
            }
        }
        val afterEnabled = requestedEnabled ?: if (requestedValues.isNotEmpty()) true else patch.enabled
        validatePatchTransition(patch, afterEnabled)
        val before = patchSnapshot(patch)
        val peerEnabled = before.exclusivePeerEnabled.mapValues { (_, enabled) ->
            if (afterEnabled) false else enabled
        }
        val after = PatchSnapshot(
            patchId = patch.id,
            target = PatchFields(afterEnabled, afterConfigValue, afterConfigData.toMap()),
            exclusivePeerEnabled = peerEnabled,
        )
        if (before == after) return failure("no_changes", "${patch.name} already has the requested state and values.")
        val valueChanges = normalizedValues.map { (key, value) ->
            val field = fields[key] ?: fields["seconds"]
            val beforeValue = when {
                key == "seconds" -> patch.configValue ?: field?.defaultValue
                else -> patch.configData.orEmpty()[key] ?: field?.defaultValue
            }
            SmeditPatchValueChange(key, field?.label ?: key, beforeValue, value)
        }
        val automaticallyDisabled = before.exclusivePeerEnabled.filterValues { it }
            .filterKeys { after.exclusivePeerEnabled[it] == false }
            .keys.mapNotNull { id -> project.patches.firstOrNull { it.id == id }?.name }
        val warnings = if (automaticallyDisabled.isEmpty()) emptyList() else listOf(
            "Enabling ${patch.name} also disables exclusive variant(s): ${automaticallyDisabled.joinToString()}.",
        )
        val title = when {
            requestedValues.isNotEmpty() -> "Configure ${patch.name}"
            afterEnabled -> "Enable ${patch.name}"
            else -> "Disable ${patch.name}"
        }
        val patchPresentation = SmeditPatchMutationPlan(
            patchId = patch.id,
            patchName = patch.name,
            configType = patch.configType,
            beforeEnabled = patch.enabled,
            afterEnabled = afterEnabled,
            valueChanges = valueChanges,
            automaticallyDisabledPatches = automaticallyDisabled,
        )
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = CONFIGURE_PATCH,
            title = title,
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 0,
            affectedStateCount = 0,
            affectedRoomPreview = emptyList(),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = warnings,
            kind = SmeditMutationPlanKind.PATCH,
            patch = patchPresentation,
        )
        pending = PatchPlan(presentation, project.projectId, patch.id, before, after)
        return SmeditMutationPlanningResult(
            plan = presentation,
            result = SmeditToolResult(
                output = buildJsonObject {
                    put("ok", true)
                    put("status", "approval_required")
                    put("plan_id", presentation.id)
                    put("tool", CONFIGURE_PATCH)
                    put("patch_id", patch.id)
                    put("patch_name", patch.name)
                    patch.configType?.let { put("config_type", it) }
                    put("before_enabled", patch.enabled)
                    put("after_enabled", afterEnabled)
                    put("value_changes", JsonArray(valueChanges.map { change ->
                        buildJsonObject {
                            put("key", change.key)
                            put("label", change.label)
                            change.before?.let { put("before", it) }
                            change.after?.let { put("after", it) }
                        }
                    }))
                    put("automatically_disabled_patches", JsonArray(automaticallyDisabled.map(::JsonPrimitive)))
                    put("warnings", JsonArray(warnings.map(::JsonPrimitive)))
                    put("message", "The exact SMEDIT patch plan is waiting for user approval. No project data has changed.")
                },
                isError = false,
            ),
        )
    }

    private fun planRoomFx(arguments: JsonObject): SmeditMutationPlanningResult = try {
        planRoomFxChecked(arguments)
    } catch (problem: Exception) {
        failure("fx_plan_failed", problem.message ?: "The room FX plan could not be created.")
    }

    private fun planRoomFxChecked(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before changing room FX.")
        if (summary.readOnly) return failure("workspace_read_only", "The current room catalog is read-only.")
        val project = editorState.project
        if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
            return failure(
                "asm_source_unsupported",
                "Approval-backed room FX writes in ASM-source mode are not yet supported. No project data was changed.",
            )
        }
        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The current ROM parser is unavailable. Reopen the project before changing room FX.")

        val numericRanges = linkedMapOf(
            "fx_type" to 0..0x2C,
            "liquid_surface_start" to 0..0xFFFF,
            "liquid_surface_new" to 0..0xFFFF,
            "liquid_speed" to 0..0xFFFF,
            "liquid_delay" to 0..0xFF,
            "fx_bit_a" to 0..0xFF,
            "fx_bit_b" to 0..0xFF,
            "fx_bit_c" to 0..0xFF,
            "palette_fx_bitflags" to 0..0xFF,
            "tile_anim_bitflags" to 0..0xFF,
            "palette_blend" to 0..0xFF,
        )
        val numeric = linkedMapOf<String, Int>()
        numericRanges.forEach { (name, range) ->
            val element = arguments[name] ?: return@forEach
            val value = (element as? JsonPrimitive)?.intOrNull
                ?: return failure("invalid_arguments", "$name must be an integer from ${range.first} through ${range.last}.")
            if (value !in range) return failure("invalid_arguments", "$name must be an integer from ${range.first} through ${range.last}.")
            numeric[name] = value
        }
        numeric["fx_type"]?.let { type ->
            if (type % 2 != 0) return failure("invalid_arguments", "fx_type must be an even native dispatch offset from 0 through 44.")
        }
        val requestedUpdateFields = arguments.stringList("update_fields")
            ?: return failure("invalid_arguments", "update_fields must be an array of canonical FX field names.")
        val updateFieldsProvided = "update_fields" in arguments
        val allowedUpdateFields = numericRanges.keys + "liquid_options"
        val updateFields = if (updateFieldsProvided) {
            requestedUpdateFields.toSet()
        } else {
            buildSet {
                addAll(numeric.keys)
                if ("liquid_options" in arguments) add("liquid_options")
            }
        }
        if (updateFields.isEmpty()) {
            return failure("invalid_arguments", "update_fields must name at least one FX field to change.")
        }
        val unknownUpdateFields = updateFields - allowedUpdateFields
        if (unknownUpdateFields.isNotEmpty()) {
            return failure(
                "invalid_arguments",
                "Unknown update_fields value(s): ${unknownUpdateFields.sorted().joinToString()}.",
            )
        }
        val missingUpdateValues = updateFields.filter { field ->
            field !in arguments
        }
        if (missingUpdateValues.isNotEmpty()) {
            return failure(
                "invalid_arguments",
                "update_fields requires a value for: ${missingUpdateValues.sorted().joinToString()}.",
            )
        }
        val liquidOptions = arguments.stringListOrNull("liquid_options")
            ?: return failure("invalid_arguments", "liquid_options must be an array of canonical option names.")
        val semanticOptionsProvided = "liquid_options" in updateFields
        val unknownOptions = liquidOptions - NativeLiquidOptions.semanticNames.keys
        if (unknownOptions.isNotEmpty()) {
            return failure(
                "invalid_liquid_option",
                "Unknown liquid option(s): ${unknownOptions.joinToString()}. Use ${NativeLiquidOptions.semanticNames.keys.joinToString()}.",
            )
        }
        val semanticBitC = liquidOptions.distinct().fold(0) { value, name ->
            value or NativeLiquidOptions.semanticNames.getValue(name)
        }
        val requested = FxChange(
            fxType = numeric["fx_type"].takeIf { "fx_type" in updateFields },
            liquidSurfaceStart = numeric["liquid_surface_start"].takeIf { "liquid_surface_start" in updateFields },
            liquidSurfaceNew = numeric["liquid_surface_new"].takeIf { "liquid_surface_new" in updateFields },
            liquidSpeed = numeric["liquid_speed"].takeIf { "liquid_speed" in updateFields },
            liquidDelay = numeric["liquid_delay"].takeIf { "liquid_delay" in updateFields },
            fxBitA = numeric["fx_bit_a"].takeIf { "fx_bit_a" in updateFields },
            fxBitB = numeric["fx_bit_b"].takeIf { "fx_bit_b" in updateFields },
            fxBitC = when {
                semanticOptionsProvided -> semanticBitC
                "fx_bit_c" in updateFields -> numeric["fx_bit_c"]
                else -> null
            },
            paletteFxBitflags = numeric["palette_fx_bitflags"].takeIf { "palette_fx_bitflags" in updateFields },
            tileAnimBitflags = numeric["tile_anim_bitflags"].takeIf { "tile_anim_bitflags" in updateFields },
            paletteBlend = numeric["palette_blend"].takeIf { "palette_blend" in updateFields },
        )
        if (requested == FxChange()) {
            return failure("invalid_arguments", "Provide at least one FX field or liquid_options value to change.")
        }
        val requestedBitC = requested.fxBitC
        if (requestedBitC != null && requestedBitC and NativeLiquidOptions.LARGE_TIDE != 0 &&
            requestedBitC and NativeLiquidOptions.SMALL_TIDE != 0
        ) {
            return failure("conflicting_tides", "Choose Large Tide or Small Tide, not both. Native Small Tide silently wins when both bits are set.")
        }

        val requestedIds = arguments.stringList("room_ids")
            ?: return failure("invalid_arguments", "room_ids must be an array of hexadecimal room ids.")
        val includedAreas = arguments.stringList("areas")
            ?: return failure("invalid_arguments", "areas must be an array of area names.")
        val excludedIds = arguments.stringList("exclude_room_ids")
            ?: return failure("invalid_arguments", "exclude_room_ids must be an array of hexadecimal room ids.")
        val excludedAreas = arguments.stringList("exclude_areas")
            ?: return failure("invalid_arguments", "exclude_areas must be an array of area names.")
        val requestedStateIds = arguments.stringList("state_ids")
            ?: return failure("invalid_arguments", "state_ids must be an array of stable state ids.")
        val rawStateTargets = arguments.stringList("state_targets")
            ?: return failure("invalid_arguments", "state_targets must be an array of room-id:state-id values.")
        if (requestedStateIds.isNotEmpty() && rawStateTargets.isNotEmpty()) {
            return failure("invalid_arguments", "Use state_ids or state_targets, not both.")
        }
        val stateTargets = rawStateTargets.map { raw ->
            val parts = raw.split(':', limit = 2)
            val roomId = parts.getOrNull(0)?.let(::parseRoomId)
            val stateId = parts.getOrNull(1)?.trim()?.takeIf(String::isNotEmpty)
            if (roomId == null || stateId == null) {
                return failure("invalid_arguments", "state_targets contains '$raw'; expected a value such as 0x91F8:state-2.")
            }
            roomId to stateId
        }.toSet()
        val onlyIfTypes = arguments.intList("only_if_fx_types")
            ?: return failure("invalid_arguments", "only_if_fx_types must contain even native FX types from 0 through 44.")
        if (onlyIfTypes.any { it !in 0..0x2C || it % 2 != 0 }) {
            return failure("invalid_arguments", "only_if_fx_types must contain even native FX types from 0 through 44.")
        }
        val includeConditional = arguments.optionalBoolean("include_conditional_states")
            ?: if ("include_conditional_states" in arguments) {
                return failure("invalid_arguments", "include_conditional_states must be true or false.")
            } else false

        val catalog = workspace.rooms().distinctBy { parseRoomId(it.id) }.mapNotNull { room ->
            parseRoomId(room.id)?.let { it to room }
        }
        val catalogById = catalog.toMap()
        if (catalogById.isEmpty()) return failure("no_rooms", "The current workspace has no writable rooms.")
        val selected = parseIds(requestedIds) ?: return invalidRoomIds("room_ids")
        val excluded = parseIds(excludedIds) ?: return invalidRoomIds("exclude_room_ids")
        val unknown = (selected + excluded + stateTargets.map(Pair<Int, String>::first)).filterNot(catalogById::containsKey).distinct()
        if (unknown.isNotEmpty()) {
            return failure("room_not_found", "Unknown room id(s): ${unknown.joinToString { formatRoomId(it) }}.")
        }
        val normalizedIncludedAreas = includedAreas.map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase)
        val normalizedExcludedAreas = excludedAreas.map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase)
        val unmatchedAreas = (normalizedIncludedAreas + normalizedExcludedAreas).filter { requestedArea ->
            catalog.none { (_, room) -> room.area?.equals(requestedArea, ignoreCase = true) == true }
        }.distinctBy(String::lowercase)
        val candidateIds = when {
            selected.isNotEmpty() -> selected.toSet()
            stateTargets.isNotEmpty() -> stateTargets.map(Pair<Int, String>::first).toSet()
            else -> catalog.map(Pair<Int, SmeditRoomSummary>::first).toSet()
        }
        val candidates = catalog.filter { (roomId, room) ->
            roomId in candidateIds && roomId !in excluded &&
                (normalizedIncludedAreas.isEmpty() || normalizedIncludedAreas.any { it.equals(room.area, ignoreCase = true) }) &&
                normalizedExcludedAreas.none { it.equals(room.area, ignoreCase = true) }
        }
        if (candidates.isEmpty()) return failure("empty_scope", "The requested room and area filters leave no rooms to change.")
        if (requestedStateIds.isNotEmpty() || stateTargets.isNotEmpty()) {
            val knownTargets = candidates.flatMap { (roomId, _) ->
                workspace.room(roomId)?.states.orEmpty().map { state -> roomId to state.id }
            }.toSet()
            val missingStateIds = requestedStateIds.toSet() - knownTargets.map(Pair<Int, String>::second).toSet()
            if (missingStateIds.isNotEmpty()) {
                return failure("state_not_found", "No selected room contains state id(s): ${missingStateIds.sorted().joinToString()}.")
            }
            val missing = stateTargets - knownTargets
            if (missing.isNotEmpty()) {
                return failure(
                    "state_not_found",
                    "No selected room contains state target(s): ${missing.sortedWith(compareBy({ it.first }, { it.second })).joinToString { (id, state) -> "${formatRoomId(id)}:$state" }}.",
                )
            }
        }

        val before = mutableListOf<RoomModelSnapshot>()
        val after = mutableListOf<RoomModelSnapshot>()
        val affectedStatePreview = mutableListOf<String>()
        val protectedRooms = mutableListOf<Pair<Int, SmeditRoomSummary>>()
        var protectedConditionalStateCount = 0
        for ((roomId, summaryRoom) in candidates) {
            val live = project.rooms[project.roomKey(roomId)]
            val inspection = currentParser.inspectRoomStates(roomId)
            if ((live?.asmFxSourceVersion ?: 0) != 0 || !inspection.isComplete) {
                protectedRooms += roomId to summaryRoom
                continue
            }
            val staged = snapshotRoomForResize(live ?: RoomEdits(roomId))
            staged.ensureStateManifest(currentParser)
            if (staged.states.any { state -> sourceFxPointer(staged, state, currentParser) == MOTHER_BRAIN_RUNTIME_FX_POINTER }) {
                protectedRooms += roomId to summaryRoom
                continue
            }
            var changedStates = 0
            for (state in staged.effectiveStates) {
                if (requestedStateIds.isNotEmpty() && state.id !in requestedStateIds) continue
                if (stateTargets.isNotEmpty() && (roomId to state.id) !in stateTargets) continue
                if (!includeConditional && state.effectiveCondition.kind != ProjectRoomStateConditionKind.DEFAULT) {
                    protectedConditionalStateCount++
                    continue
                }
                val current = effectiveDefaultFx(staged, state, currentParser) ?: continue
                if (onlyIfTypes.isNotEmpty() && current.fxType !in onlyIfTypes) continue
                val originalChange = state.fxChange
                state.fxChange = originalChange.merge(requested)
                val updated = effectiveDefaultFx(staged, state, currentParser) ?: current
                val tideMask = NativeLiquidOptions.LARGE_TIDE or NativeLiquidOptions.SMALL_TIDE
                if (updated.fxBitC and NativeLiquidOptions.LARGE_TIDE != 0 &&
                    updated.fxBitC and NativeLiquidOptions.SMALL_TIDE != 0
                ) {
                    return failure(
                        "conflicting_tides",
                        "${summaryRoom.name} (${formatRoomId(roomId)}) state ${state.id} would enable both tide modes. Choose one.",
                    )
                }
                if (updated.fxBitC and tideMask != 0 && updated.liquidSurfaceStart == 0xFFFF && updated.liquidSurfaceNew == 0xFFFF) {
                    return failure(
                        "unsafe_hidden_liquid_tide",
                        "${summaryRoom.name} (${formatRoomId(roomId)}) state ${state.id} would combine a tide with \$FFFF/\$FFFF liquid heights, which can wrap liquid across the room. Set explicit heights or disable tides.",
                    )
                }
                if (updated == current) {
                    state.fxChange = originalChange
                    continue
                }
                changedStates++
                affectedStatePreview += "${summaryRoom.name} (${formatRoomId(roomId)}) · ${state.id} · ${state.effectiveCondition.kind.name.lowercase()}"
            }
            if (changedStates > 0) {
                before += modelSnapshot(roomId)
                after += RoomModelSnapshot(roomId, staged)
            }
        }
        if (after.isEmpty()) {
            val reason = if (protectedRooms.isNotEmpty()) {
                "All matching states are protected, filtered out, or already have the requested values."
            } else "All matching states already have the requested values or were excluded by the state/FX-type filters."
            return failure("no_changes", reason)
        }

        val changedRoomIds = after.map(RoomModelSnapshot::roomId)
        val requestedChanges = describeFxChange(requested, liquidOptions.takeIf { semanticOptionsProvided })
        val warnings = buildList {
            if (unmatchedAreas.isNotEmpty()) add("No rooms matched area filter(s): ${unmatchedAreas.joinToString()}.")
            if (protectedRooms.isNotEmpty()) {
                add("Protected ${protectedRooms.size} room(s) with ASM-managed FX, unreadable state graphs, or runtime-indexed Mother Brain FX.")
            }
            if (protectedConditionalStateCount > 0) {
                add("Protected $protectedConditionalStateCount conditional boss/event/door state(s). Set include_conditional_states=true only after reviewing them with list_room_fx.")
            }
            if (includeConditional) add("Explicit override includes conditional boss/event/door states.")
        }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = SET_ROOM_FX,
            title = "Configure room FX",
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = changedRoomIds.size,
            affectedStateCount = affectedStatePreview.size,
            affectedRoomPreview = affectedStatePreview.take(12),
            excludedRoomIds = excluded.distinct().map(::formatRoomId),
            excludedAreas = normalizedExcludedAreas,
            warnings = warnings,
            protectedRoomIds = protectedRooms.map { (id, _) -> formatRoomId(id) },
            protectedRoomPreview = protectedRooms.take(12).map { (id, room) -> "${room.name} (${formatRoomId(id)})" },
            kind = SmeditMutationPlanKind.ROOM_FX,
            fx = SmeditRoomFxMutationPlan(requestedChanges, affectedStatePreview.take(20)),
        )
        val plan = RoomFxPlan(presentation, project.projectId, before, after)
        pending = plan
        return SmeditMutationPlanningResult(
            plan = presentation,
            result = SmeditToolResult(
                output = buildJsonObject {
                    put("ok", true)
                    put("status", "approval_required")
                    put("plan_id", presentation.id)
                    put("tool", SET_ROOM_FX)
                    put("affected_room_count", presentation.affectedRoomCount)
                    put("affected_state_count", presentation.affectedStateCount)
                    put("requested_changes", JsonArray(requestedChanges.map(::JsonPrimitive)))
                    put("affected_state_preview", JsonArray(affectedStatePreview.take(25).map(::JsonPrimitive)))
                    put("protected_room_ids", JsonArray(presentation.protectedRoomIds.map(::JsonPrimitive)))
                    put("warnings", JsonArray(warnings.map(::JsonPrimitive)))
                    put("message", "The exact SMEDIT FX plan is waiting for user approval. No project data has changed.")
                },
                isError = false,
            ),
        )
    }

    private fun planPalette(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before changing palettes.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val paletteEdits = arguments["palette_edits"]
        val batch = paletteEdits as? JsonArray
        if (paletteEdits != null && batch == null) {
            return failure("invalid_arguments", "palette_edits must be an array.")
        }
        val requestedEdits: List<Pair<String, JsonArray>> = if (!batch.isNullOrEmpty()) {
            batch.map { element ->
                val edit = element as? JsonObject
                    ?: return failure("invalid_arguments", "Every palette_edits entry must be an object.")
                val identifier = edit.string("palette")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return failure("invalid_arguments", "Every palette_edits entry requires palette.")
                val changes = edit["changes"] as? JsonArray
                    ?: return failure("invalid_arguments", "Every palette_edits entry requires a changes array.")
                identifier to changes
            }
        } else {
            val identifier = arguments.string("palette")?.trim()?.takeIf(String::isNotEmpty)
                ?: return failure("invalid_arguments", "Provide palette + changes, or palette_edits.")
            val changes = arguments["changes"] as? JsonArray
                ?: return failure("invalid_arguments", "changes must be a non-empty array.")
            listOf(identifier to changes)
        }

        data class RequestedColor(val index: Int, val rgb: String, val bgr555: Int)
        data class ResolvedPaletteRequest(
            val details: SmeditPaletteDetails,
            val changes: LinkedHashMap<Int, RequestedColor> = linkedMapOf(),
        )
        data class PlannedPalette(
            val details: SmeditPaletteDetails,
            val mutation: AiPaletteMutation,
            val target: SmeditPaletteTargetMutationPlan,
        )
        val planned = mutableListOf<PlannedPalette>()
        val requestedDetails = mutableListOf<SmeditPaletteDetails>()
        val requestedTargetIds = linkedSetOf<String>()
        val alreadyMatching = mutableListOf<SmeditPaletteDetails>()
        val resolvedRequests = linkedMapOf<String, ResolvedPaletteRequest>()
        for ((identifier, requested) in requestedEdits) {
            val details = workspace.palette(identifier)
                ?: return failure("palette_not_found", "No palette uniquely matches '$identifier'.")
            val resolved = resolvedRequests.getOrPut(details.id) {
                requestedTargetIds += details.id
                requestedDetails += details
                ResolvedPaletteRequest(details)
            }
            if (!details.editable) return failure("palette_read_only", details.message ?: "${details.name} is not editable.")
            if (requested.isEmpty()) return failure("invalid_arguments", "Changes for ${details.name} must not be empty.")
            requested.forEach { element ->
                val value = element as? JsonObject
                    ?: return failure("invalid_arguments", "Every palette change must be an object.")
                val index = (value["index"] as? JsonPrimitive)?.intOrNull
                    ?.takeIf { it in 0 until details.colorCount }
                    ?: return failure(
                        "invalid_arguments",
                        "${details.name} color indices must be from 0 through ${details.colorCount - 1}.",
                    )
                val rgb = (value["color"] as? JsonPrimitive)?.contentOrNull
                    ?.uppercase()?.takeIf { it.matches(Regex("#[0-9A-F]{6}")) }
                    ?: return failure("invalid_arguments", "Palette colors must use #RRGGBB.")
                val change = RequestedColor(index, rgb, rgbHexToBgr555(rgb))
                val previous = resolved.changes[index]
                if (previous != null && previous.bgr555 != change.bgr555) {
                    return failure(
                        "conflicting_palette_index",
                        "${details.name} palette index $index was assigned conflicting colors " +
                            "${previous.rgb} and ${change.rgb}.",
                    )
                }
                if (previous == null) resolved.changes[index] = change
            }
        }

        val ridleyBaseTarget = "sprite:${SpritePalettes.RIDLEY_BASE_ID}"
        val changedRidleyHeaderColumns = resolvedRequests[ridleyBaseTarget]?.let { base ->
            base.changes.values.filter { base.details.colorsBgr555.getOrNull(it.index) != it.bgr555 }.map { it.index }
        }.orEmpty()
        val savedSpritePalettes = editorState.project.customGfx.spritePalettes
        for (resolved in resolvedRequests.values) {
            val details = resolved.details
            val changes = resolved.changes.values.toList()
            if (details.colorsBgr555.size != details.colorCount) {
                return failure("palette_unreadable", "${details.name} did not return its complete current color table.")
            }
            val afterColors = details.colorsBgr555.toIntArray()
            changes.forEach { afterColors[it.index] = it.bgr555 }
            val effectiveChanges = changes.filter { details.colorsBgr555[it.index] != it.bgr555 }
            val regionId = details.id.removePrefix("sprite:")
            val pinsInheritedFade = SpritePalettes.ridleyEntranceColumns(regionId)?.let { columns ->
                regionId !in savedSpritePalettes && changes.any {
                    columns.first + it.index % details.colorsPerRow in changedRidleyHeaderColumns
                }
            } == true
            if (effectiveChanges.isEmpty() && !pinsInheritedFade) {
                if (resolvedRequests.size == 1) {
                    return failure("no_changes", "${details.name} already has the requested colors.")
                }
                alreadyMatching += details
                continue
            }
            val mutation = try {
                editorState.planAiPaletteMutation(details.id, afterColors)
            } catch (problem: Exception) {
                return failure("palette_plan_blocked", problem.message ?: "The ${details.name} change could not be planned.")
            }
            val preview = effectiveChanges.map { change ->
                SmeditPaletteColorChange(
                    index = change.index,
                    row = change.index / details.colorsPerRow,
                    column = change.index % details.colorsPerRow,
                    beforeRgb = details.colorsRgbHex.getOrNull(change.index)
                        ?: bgr555ToRgbHex(details.colorsBgr555[change.index]),
                    afterRgb = change.rgb,
                )
            }
            planned += PlannedPalette(
                details,
                mutation,
                SmeditPaletteTargetMutationPlan(
                    paletteId = details.id,
                    paletteName = details.name,
                    paletteKind = details.kind,
                    sourceManaged = details.sourceManaged,
                    affectedPaletteIds = details.affectedPaletteIds,
                    colorChanges = preview,
                ),
            )
        }

        if (planned.isEmpty()) {
            return failure("no_changes", "Every requested palette already has the requested colors.")
        }
        requestedDetails.indices.forEach { left ->
            val leftSources = setOf(requestedDetails[left].id) + requestedDetails[left].affectedPaletteIds
            for (right in left + 1 until requestedDetails.size) {
                val rightSources = setOf(requestedDetails[right].id) + requestedDetails[right].affectedPaletteIds
                if ((leftSources intersect rightSources).isNotEmpty()) {
                    return failure(
                        "overlapping_palette_sources",
                        "${requestedDetails[left].name} and ${requestedDetails[right].name} share one palette source; stage only one.",
                    )
                }
            }
        }

        val targetIds = requestedTargetIds
        val warnings = buildList {
            planned.forEach { edit ->
                if (edit.details.affectedPaletteIds.isNotEmpty()) {
                    add("${edit.details.name} shares its source and also updates ${edit.details.affectedPaletteIds.joinToString()}.")
                }
                edit.details.usage?.let { add("${edit.details.name}: $it") }
                if (edit.target.colorChanges.isEmpty()) {
                    add("${edit.details.name} will save its current colors as an explicit override to preserve the requested colors.")
                }
            }
            alreadyMatching.forEach { palette ->
                add("${palette.name} already matches the requested colors; no write is needed for that target.")
            }
            val kraidRuntimeSet = setOf(
                "sprite:boss_kraid",
                "sprite:boss_kraid_health_bg",
                "sprite:boss_kraid_health_oam",
                "tileset:${com.supermetroid.editor.rom.TileGraphics.KRAID_TILESET}",
            )
            if ((targetIds intersect kraidRuntimeSet).isNotEmpty() && !targetIds.containsAll(kraidRuntimeSet)) {
                add(
                    "A complete Kraid-wide recolor normally includes ${
                        (kraidRuntimeSet - targetIds).sorted().joinToString()
                    }; tileset row 7 is the spawn-state BG row and the related runtime palettes are not changed by this plan.",
                )
            }
            val draygonRuntimeSet = setOf(
                "sprite:boss_draygon",
                "sprite:boss_draygon_health",
                "tileset:${com.supermetroid.editor.rom.DraygonSpritemap.TILESET_ID}",
            )
            if ((targetIds intersect draygonRuntimeSet).isNotEmpty() && !targetIds.containsAll(draygonRuntimeSet)) {
                add(
                    "A complete Draygon-wide recolor normally includes ${
                        (draygonRuntimeSet - targetIds).sorted().joinToString()
                    }; tileset row 5 is the spawn-state BG row and the bank-A5 rows drive post-hit states.",
                )
            }
            if ("sprite:boss_phantoon" in targetIds && "sprite:boss_phantoon_health" !in targetIds) {
                add("Phantoon's visible BG2 fade-in and combat use sprite:boss_phantoon_health. Inspect its eight rows for a whole-fight recolor.")
            }
            if (targetIds.any { it.removePrefix("sprite:") in SpritePalettes.RIDLEY_PALETTE_IDS } &&
                !targetIds.containsAll(listOf(ridleyBaseTarget, "sprite:${SpritePalettes.RIDLEY_HEALTH_ID}"))
            ) {
                add("For a whole-fight Ridley recolor, check the entrance colors and all three health rows.")
            }
            for (id in SpritePalettes.RIDLEY_ENTRANCE_IDS) {
                val columns = requireNotNull(SpritePalettes.ridleyEntranceColumns(id))
                if (changedRidleyHeaderColumns.none { it in columns } || planned.any { it.details.id == "sprite:$id" }) continue
                if (id in savedSpritePalettes) {
                    add("Ridley's existing sprite:$id override supplies the entrance colors for header columns ${columns.first}–${columns.last}.")
                } else {
                    add("Preview and export regenerate sprite:$id for the changed header colors.")
                }
            }
        }
        val primary = planned.first().target
        val totalColors = planned.sumOf { it.target.colorChanges.size }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = SET_PALETTE_COLORS,
            title = if (planned.size == 1) {
                "Change $totalColors color(s) in ${primary.paletteName}"
            } else {
                "Change $totalColors color(s) across ${planned.size} palettes"
            },
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 0,
            affectedStateCount = 0,
            affectedRoomPreview = emptyList(),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = warnings,
            kind = SmeditMutationPlanKind.PALETTE,
            palette = SmeditPaletteMutationPlan(
                paletteId = primary.paletteId,
                paletteName = primary.paletteName,
                paletteKind = primary.paletteKind,
                sourceManaged = primary.sourceManaged,
                affectedPaletteIds = primary.affectedPaletteIds,
                colorChanges = primary.colorChanges,
                additionalTargets = planned.drop(1).map(PlannedPalette::target),
            ),
        )
        val linkedEntranceIds = listOf(SpritePalettes.RIDLEY_BASE_ID) + SpritePalettes.RIDLEY_ENTRANCE_IDS
        val readDependencies = if (linkedEntranceIds.any { "sprite:$it" in targetIds }) {
            linkedEntranceIds.associateWith { savedSpritePalettes[it] }
        } else emptyMap()
        pending = PalettePlan(presentation, editorState.project.projectId, planned.map(PlannedPalette::mutation), readDependencies)
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", SET_PALETTE_COLORS)
                put("palette_ids", JsonArray(planned.map { JsonPrimitive(it.details.id) }))
                put("already_matching_palette_ids", JsonArray(alreadyMatching.map { JsonPrimitive(it.id) }))
                put("changed_color_count", totalColors)
                put("message", "The exact atomic palette diff is waiting for user approval. No project or ASM source data has changed.")
            }, isError = false),
            plan = presentation,
        )
    }

    private fun planItem(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before placing items.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_arguments", "room_id must be a 16-bit hexadecimal room id.")
        val room = workspace.room(roomId)
            ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
        val items = workspace.roomItems(roomId)
            ?: return failure("items_unreadable", "SMEDIT could not inspect every item state in ${room.name}.")
        if (items.states.isEmpty()) return failure("items_unreadable", "${room.name} has no safely readable item states.")
        val plmId = (arguments["plm_id"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..0xFFFF }
            ?: return failure("invalid_arguments", "plm_id must be an item PLM id from list_item_types.")
        val itemType = workspace.itemTypes().singleOrNull { it.plmId == plmId }
            ?: return failure("unknown_item", "${formatWord(plmId)} is not a currently placeable item PLM.")
        val x = (arguments["x"] as? JsonPrimitive)?.intOrNull
            ?.takeIf { it in 0 until items.widthBlocks && it <= 255 }
            ?: return failure("invalid_coordinates", "x must be inside this room (0 through ${items.widthBlocks - 1}).")
        val y = (arguments["y"] as? JsonPrimitive)?.intOrNull
            ?.takeIf { it in 0 until items.heightBlocks && it <= 255 }
            ?: return failure("invalid_coordinates", "y must be inside this room (0 through ${items.heightBlocks - 1}).")
        val scope = arguments.string("state_scope")
            ?: return failure("invalid_arguments", "state_scope is required.")
        if (scope !in setOf("all_states", "single_state")) {
            return failure("invalid_arguments", "state_scope must be all_states or single_state.")
        }
        val requestedState = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
        val targetStates = if (scope == "all_states") {
            items.states
        } else {
            if (requestedState == null) return failure("invalid_arguments", "state_id is required for single_state.")
            listOfNotNull(items.states.singleOrNull { it.id == requestedState }).takeIf { it.isNotEmpty() }
                ?: return failure("state_not_found", "No state '$requestedState' exists in ${room.name}.")
        }
        val conflicts = targetStates.flatMap { state ->
            state.items.filter { it.x == x && it.y == y }.map { "${state.id}: ${it.name}" }
        }
        if (conflicts.isNotEmpty()) {
            return failure("item_position_occupied", "An item already occupies ($x,$y): ${conflicts.joinToString()}.")
        }
        val itemCatalogs = workspace.rooms().mapNotNull { roomSummary ->
            parseRoomId(roomSummary.id)?.let { roomId -> roomId to workspace.roomItems(roomId) }
        }
        val unreadableCatalogs = itemCatalogs.filter { (_, catalog) -> catalog == null }.map(Pair<Int, SmeditRoomItemsDetails?>::first)
        if (unreadableCatalogs.isNotEmpty()) {
            return failure(
                "item_catalog_incomplete",
                "SMEDIT could not verify item collection parameters in ${unreadableCatalogs.size} room(s), including " +
                    unreadableCatalogs.take(8).joinToString { formatRoomId(it) } + ". No item was staged.",
            )
        }
        val usedParameters = itemCatalogs.asSequence().map { (_, catalog) -> requireNotNull(catalog) }
            .flatMap { it.states.asSequence() }
            .flatMap { it.items.asSequence() }.map(SmeditPlacedItem::parameter).filter { it > 0 }.toSet()
        val explicitParameter = (arguments["item_parameter"] as? JsonPrimitive)?.intOrNull
        if ("item_parameter" in arguments && explicitParameter !in 1..0x1FF) {
            return failure("invalid_arguments", "item_parameter must be from 1 through 511.")
        }
        val parameter = explicitParameter ?: (0x51..0x1FF).firstOrNull { it !in usedParameters }
            ?: return failure("item_parameters_exhausted", "All safe custom item collection-bit parameters are in use.")
        if (explicitParameter != null && parameter in usedParameters) {
            return failure("item_parameter_in_use", "Item parameter ${formatWord(parameter)} is already in use.")
        }
        val entry = RomParser.PlmEntry(plmId, x, y, parameter)
        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        val sourceManaged = items.sourceManaged
        val before: RoomModelSnapshot?
        val after: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        if (sourceManaged) {
            val authoredRoom = project.rooms[key]
                ?: return failure("source_unavailable", "The source-managed room model is unavailable.")
            val bridge = editorState.asmPlmSourceBridge
                ?: return failure("source_unavailable", "Wait for the project ASM object workspace, then try again.")
            val stateId = targetStates.first().id
            val view = bridge.managedView(roomId, stateId)
            if (view.problem != null) return failure("source_invalid", view.problem)
            sourceBefore = bridge.sourceText()
            sourceAfter = try {
                bridge.planManagedEdit(roomId, stateId, scope == "all_states", { false }, entry)
            } catch (problem: Exception) {
                return failure("item_plan_blocked", problem.message ?: "The item source change could not be planned.")
            }
            if (sourceBefore == sourceAfter) return failure("no_changes", "The requested item already exists.")
            before = null
            after = null
            check(authoredRoom.asmPlmSourceVersion != 0)
        } else {
            val linkedPointers = currentParser.parseRoomStatesWithData(roomId).map { it.plmSetPtr }
                .filter { pointer -> editorState.asmPlmSourceBridge?.isLinked(pointer) == true }
            if (linkedPointers.isNotEmpty()) {
                return failure("source_managed", "One or more room states use linked ASM object source. Adopt the room's objects before AI placement.")
            }
            val staged = snapshotRoomForResize(project.rooms[key] ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            if (scope == "all_states") {
                staged.plmChanges += PlmChange("add", plmId, x, y, parameter)
            } else {
                val state = staged.states.singleOrNull { it.id == targetStates.single().id }
                    ?: return failure("state_not_found", "The target state changed while planning.")
                state.plmChanges += PlmChange("add", plmId, x, y, parameter)
            }
            before = RoomModelSnapshot(roomId, project.rooms[key]?.let(::snapshotRoomForResize))
            after = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }
        val itemName = "${itemType.name} (${itemType.variant})"
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = PLACE_ITEM,
            title = "Place $itemName in ${room.name}",
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 1,
            affectedStateCount = targetStates.size,
            affectedRoomPreview = listOf("${room.name} (${formatRoomId(roomId)})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = emptyList(),
            kind = SmeditMutationPlanKind.ITEM,
            item = SmeditItemMutationPlan(
                roomId = formatRoomId(roomId),
                roomName = room.name,
                itemName = itemName,
                plmIdHex = formatWord(plmId),
                x = x,
                y = y,
                parameterHex = formatWord(parameter),
                stateScope = scope,
                stateIds = targetStates.map(SmeditRoomItemState::id),
                sourceManaged = sourceManaged,
            ),
        )
        pending = ItemPlan(presentation, project.projectId, roomId, before, after, sourceBefore, sourceAfter)
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", PLACE_ITEM)
                put("room_id", formatRoomId(roomId))
                put("affected_state_count", targetStates.size)
                put("item_parameter", parameter)
                put("message", "The exact item placement is waiting for user approval. No project or ASM source data has changed.")
            }, isError = false),
            plan = presentation,
        )
    }

    private fun planEditItem(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before editing items.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val operation = arguments.string("operation")?.takeIf { it in setOf("update", "remove") }
            ?: return failure("invalid_arguments", "operation must be update or remove.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_arguments", "room_id must be a 16-bit hexadecimal room id.")
        val room = workspace.room(roomId)
            ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
        val items = workspace.roomItems(roomId)
            ?: return failure("items_unreadable", "SMEDIT could not inspect every item state in ${room.name}.")
        if (items.states.isEmpty()) return failure("items_unreadable", "${room.name} has no safely readable item states.")
        val scope = arguments.string("state_scope")
            ?: return failure("invalid_arguments", "state_scope is required.")
        if (scope !in setOf("all_states", "single_state")) {
            return failure("invalid_arguments", "state_scope must be all_states or single_state.")
        }
        val requestedState = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
        if (scope == "all_states" && requestedState != null) {
            return failure("invalid_arguments", "state_id must be omitted for all_states.")
        }
        val targetStates = if (scope == "all_states") {
            items.states
        } else {
            if (requestedState == null) return failure("invalid_arguments", "state_id is required for single_state.")
            listOfNotNull(items.states.singleOrNull { it.id == requestedState }).takeIf { it.isNotEmpty() }
                ?: return failure("state_not_found", "No state '$requestedState' exists in ${room.name}.")
        }
        val expectedPlmId = (arguments["expected_plm_id"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..0xFFFF }
            ?: return failure("invalid_arguments", "expected_plm_id must be an exact item PLM id from list_room_items.")
        val expectedX = (arguments["expected_x"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 0..255 }
            ?: return failure("invalid_arguments", "expected_x must be from 0 through 255.")
        val expectedY = (arguments["expected_y"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 0..255 }
            ?: return failure("invalid_arguments", "expected_y must be from 0 through 255.")
        val expectedParameter = (arguments["expected_item_parameter"] as? JsonPrimitive)?.intOrNull
            ?.takeIf { it in 0..0xFFFF }
            ?: return failure("invalid_arguments", "expected_item_parameter must be from 0 through 65535.")
        val expectedMatches = targetStates.map { state ->
            state to state.items.filter {
                it.plmId == expectedPlmId && it.x == expectedX && it.y == expectedY && it.parameter == expectedParameter
            }
        }
        if (expectedMatches.any { it.second.size != 1 }) {
            return failure(
                "stale_item",
                "The exact inspected item no longer exists once in every target state. Re-run list_room_items before editing.",
            )
        }
        val expectedItem = expectedMatches.first().second.single()
        val replacement = if (operation == "update") {
            val plmId = (arguments["plm_id"] as? JsonPrimitive)?.intOrNull ?: expectedPlmId
            if (plmId !in 1..0xFFFF) return failure("invalid_arguments", "plm_id must be from 1 through 65535.")
            val itemType = workspace.itemTypes().singleOrNull { it.plmId == plmId }
            if (plmId != expectedPlmId && itemType == null) {
                return failure("unknown_item", "${formatWord(plmId)} is not a currently placeable item PLM.")
            }
            val x = (arguments["x"] as? JsonPrimitive)?.intOrNull ?: expectedX
            val y = (arguments["y"] as? JsonPrimitive)?.intOrNull ?: expectedY
            if (x !in 0 until items.widthBlocks || x > 255) {
                return failure("invalid_coordinates", "x must be inside this room (0 through ${items.widthBlocks - 1}).")
            }
            if (y !in 0 until items.heightBlocks || y > 255) {
                return failure("invalid_coordinates", "y must be inside this room (0 through ${items.heightBlocks - 1}).")
            }
            val parameter = (arguments["item_parameter"] as? JsonPrimitive)?.intOrNull ?: expectedParameter
            if (parameter !in 1..0x1FF) return failure("invalid_arguments", "item_parameter must be from 1 through 511.")
            val entry = RomParser.PlmEntry(plmId, x, y, parameter)
            if (entry == RomParser.PlmEntry(expectedPlmId, expectedX, expectedY, expectedParameter)) {
                return failure("no_changes", "The item already has every requested value.")
            }
            val conflicts = targetStates.flatMap { state ->
                state.items.filter { candidate ->
                    candidate.x == x && candidate.y == y && !(
                        candidate.plmId == expectedPlmId && candidate.x == expectedX && candidate.y == expectedY &&
                            candidate.parameter == expectedParameter
                        )
                }.map { "${state.id}: ${it.name}" }
            }
            if (conflicts.isNotEmpty()) {
                return failure("item_position_occupied", "Another item occupies ($x,$y): ${conflicts.joinToString()}.")
            }
            if (parameter != expectedParameter) {
                val conflict = workspace.rooms().asSequence().mapNotNull { summaryRoom ->
                    parseRoomId(summaryRoom.id)?.let(workspace::roomItems)
                }.flatMap { it.states.asSequence() }.flatMap { it.items.asSequence() }
                    .firstOrNull { it.parameter == parameter }
                if (conflict != null) {
                    return failure("item_parameter_in_use", "Item parameter ${formatWord(parameter)} is already in use.")
                }
            }
            entry
        } else {
            val identity = mapOf("plm_id" to expectedPlmId, "x" to expectedX, "y" to expectedY, "item_parameter" to expectedParameter)
            val conflicts = identity.filter { (field, expected) ->
                val argument = arguments[field]
                argument != null && argument != JsonNull && (argument as? JsonPrimitive)?.intOrNull != expected
            }.keys
            if (conflicts.isNotEmpty()) {
                return failure("invalid_arguments", "Omit ${conflicts.joinToString()} for remove. Those values conflict with the expected_* identity.")
            }
            null
        }
        val oldEntry = RomParser.PlmEntry(expectedPlmId, expectedX, expectedY, expectedParameter)
        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        val sourceManaged = items.sourceManaged
        val before: RoomModelSnapshot?
        val after: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        if (sourceManaged) {
            val authoredRoom = project.rooms[key]
                ?: return failure("source_unavailable", "The source-managed room model is unavailable.")
            val bridge = editorState.asmPlmSourceBridge
                ?: return failure("source_unavailable", "Wait for the project ASM object workspace, then try again.")
            sourceBefore = bridge.sourceText()
            sourceAfter = try {
                bridge.planManagedEdit(
                    roomId,
                    targetStates.first().id,
                    scope == "all_states",
                    { it == oldEntry },
                    replacement,
                )
            } catch (problem: Exception) {
                return failure("item_plan_blocked", problem.message ?: "The item source change could not be planned.")
            }
            if (sourceBefore == sourceAfter) return failure("no_changes", "The requested item edit produced no source change.")
            before = null
            after = null
            check(authoredRoom.asmPlmSourceVersion != 0)
        } else {
            val linkedPointers = currentParser.parseRoomStatesWithData(roomId).map { it.plmSetPtr }
                .filter { pointer -> editorState.asmPlmSourceBridge?.isLinked(pointer) == true }
            if (linkedPointers.isNotEmpty()) {
                return failure("source_managed", "One or more room states use linked ASM object source. Adopt the room's objects before AI editing.")
            }
            val staged = snapshotRoomForResize(project.rooms[key] ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            val changes = buildList {
                add(PlmChange("remove", expectedPlmId, expectedX, expectedY, expectedParameter))
                replacement?.let { add(PlmChange("add", it.id, it.x, it.y, it.param)) }
            }
            if (scope == "all_states") {
                staged.plmChanges += changes
            } else {
                val state = staged.states.singleOrNull { it.id == targetStates.single().id }
                    ?: return failure("state_not_found", "The target state changed while planning.")
                state.plmChanges += changes
            }
            before = RoomModelSnapshot(roomId, project.rooms[key]?.let(::snapshotRoomForResize))
            after = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }
        val shown = replacement ?: oldEntry
        val replacementType = replacement?.let { entry -> workspace.itemTypes().singleOrNull { it.plmId == entry.id } }
        val itemName = replacementType?.let { "${it.name} (${it.variant})" } ?: expectedItem.name
        val actionLabel = if (operation == "remove") "Remove" else "Update"
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = EDIT_ROOM_ITEM,
            title = "$actionLabel ${expectedItem.name} in ${room.name}",
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 1,
            affectedStateCount = targetStates.size,
            affectedRoomPreview = listOf("${room.name} (${formatRoomId(roomId)})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = emptyList(),
            kind = SmeditMutationPlanKind.ITEM,
            item = SmeditItemMutationPlan(
                roomId = formatRoomId(roomId),
                roomName = room.name,
                itemName = itemName,
                plmIdHex = formatWord(shown.id),
                x = shown.x,
                y = shown.y,
                parameterHex = formatWord(shown.param),
                stateScope = scope,
                stateIds = targetStates.map(SmeditRoomItemState::id),
                sourceManaged = sourceManaged,
            ),
        )
        pending = ItemPlan(presentation, project.projectId, roomId, before, after, sourceBefore, sourceAfter)
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", EDIT_ROOM_ITEM)
                put("operation", operation)
                put("room_id", formatRoomId(roomId))
                put("affected_state_count", targetStates.size)
                put("message", "The exact item $operation is waiting for user approval. No project or ASM source data has changed.")
            }, isError = false),
            plan = presentation,
        )
    }

    private fun planRoomObject(operation: String, arguments: JsonObject): SmeditMutationPlanningResult {
        if (operation !in setOf("add", "update", "remove")) {
            return failure("invalid_arguments", "operation must be add, update, or remove.")
        }
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before editing room objects.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_room_id", "'$rawRoomId' is not a 16-bit hexadecimal room id.")
        val objects = workspace.roomObjects(roomId)
            ?: return failure("room_objects_unavailable", "Room objects for ${formatRoomId(roomId)} are not safely readable.")
        val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
            ?: return failure("invalid_arguments", "state_id is required.")
        val state = objects.states.singleOrNull { it.id == stateId }
            ?: return failure("state_not_found", "No object state '$stateId' exists in ${objects.roomName}.")

        fun dedicatedWorkflow(plmId: Int): String? = when {
            editorState.isEditorItemPlm(plmId) -> "Use place_item or edit_room_item so collection-bit ownership remains valid."
            plmId == 0xB76F -> "Save stations require their paired spawn-slot workflow in the room editor."
            plmId == 0xB703 -> "Use set_room_scroll_trigger_commands for an existing trigger; adding a trigger requires the room editor's typed scroll workflow."
            else -> null
        }

        val current: SmeditRoomObject?
        val replacement: RomParser.PlmEntry?
        val oldEntry: RomParser.PlmEntry?
        if (operation == "add") {
            if (arguments.keys.any { it.startsWith("expected_") || it == "object_index" }) {
                return failure("invalid_arguments", "Expected-object fields must be omitted for add_room_object.")
            }
            val plmId = arguments.intIn("plm_id", 1, 0xFFFF)
                ?: return failure("invalid_arguments", "plm_id must be from 1 through 65535.")
            dedicatedWorkflow(plmId)?.let { return failure("dedicated_object_workflow", it) }
            val x = arguments.intIn("x", 0, 255)
                ?: return failure("invalid_arguments", "x must be a byte-sized room-block coordinate.")
            val y = arguments.intIn("y", 0, 255)
                ?: return failure("invalid_arguments", "y must be a byte-sized room-block coordinate.")
            val parameter = arguments.intIn("parameter", 0, 0xFFFF)
                ?: return failure("invalid_arguments", "parameter must be a 16-bit integer.")
            if (x !in 0 until objects.widthBlocks || y !in 0 until objects.heightBlocks) {
                return failure("invalid_coordinates", "Object coordinate ($x,$y) is outside ${objects.widthBlocks}x${objects.heightBlocks} room blocks.")
            }
            if (state.objects.any { it.plmId == plmId && it.x == x && it.y == y }) {
                return failure("object_position_conflict", "A ${formatWord(plmId)} object already occupies ($x,$y) in state $stateId.")
            }
            current = null
            oldEntry = null
            replacement = RomParser.PlmEntry(plmId, x, y, parameter)
        } else {
            val objectIndex = arguments.intIn("object_index", 0, 255)
                ?: return failure("invalid_arguments", "object_index must be the state-local index from list_room_objects.")
            val expectedPlmId = arguments.intIn("expected_plm_id", 1, 0xFFFF)
                ?: return failure("invalid_arguments", "expected_plm_id must be from 1 through 65535.")
            val expectedX = arguments.intIn("expected_x", 0, 255)
                ?: return failure("invalid_arguments", "expected_x must be a byte-sized coordinate.")
            val expectedY = arguments.intIn("expected_y", 0, 255)
                ?: return failure("invalid_arguments", "expected_y must be a byte-sized coordinate.")
            val expectedParameter = arguments.intIn("expected_parameter", 0, 0xFFFF)
                ?: return failure("invalid_arguments", "expected_parameter must be a 16-bit integer.")
            current = state.objects.getOrNull(objectIndex)
            if (current == null || current.plmId != expectedPlmId || current.x != expectedX ||
                current.y != expectedY || current.parameter != expectedParameter) {
                return failure("stale_room_object", "Object [$objectIndex] changed after inspection. Re-run list_room_objects and copy every exact expected field.")
            }
            if (!current.genericEditable) {
                return failure("dedicated_object_workflow", dedicatedWorkflow(current.plmId) ?: "This object requires its dedicated editor workflow.")
            }
            if (state.objects.count {
                    it.plmId == current.plmId && it.x == current.x && it.y == current.y && it.parameter == current.parameter
                } != 1) {
                return failure("ambiguous_room_object", "This state contains exact duplicate objects. Resolve them in the room/ASM editor before AI mutation.")
            }
            oldEntry = RomParser.PlmEntry(current.plmId, current.x, current.y, current.parameter, current.greyDoorUnlock, current.switchOptions)
            replacement = if (operation == "update") {
                val mutationFields = setOf("plm_id", "x", "y", "parameter")
                if (arguments.keys.none { it in mutationFields }) {
                    return failure("invalid_arguments", "Supply at least one replacement object field for update.")
                }
                val plmId = if ("plm_id" in arguments) arguments.intIn("plm_id", 1, 0xFFFF)
                    ?: return failure("invalid_arguments", "plm_id must be from 1 through 65535.") else current.plmId
                dedicatedWorkflow(plmId)?.let { return failure("dedicated_object_workflow", it) }
                val x = if ("x" in arguments) arguments.intIn("x", 0, 255)
                    ?: return failure("invalid_arguments", "x must be a byte-sized coordinate.") else current.x
                val y = if ("y" in arguments) arguments.intIn("y", 0, 255)
                    ?: return failure("invalid_arguments", "y must be a byte-sized coordinate.") else current.y
                val parameter = if ("parameter" in arguments) arguments.intIn("parameter", 0, 0xFFFF)
                    ?: return failure("invalid_arguments", "parameter must be a 16-bit integer.") else current.parameter
                if (x !in 0 until objects.widthBlocks || y !in 0 until objects.heightBlocks) {
                    return failure("invalid_coordinates", "Object coordinate ($x,$y) is outside ${objects.widthBlocks}x${objects.heightBlocks} room blocks.")
                }
                val unlock = current.greyDoorUnlock.takeIf { com.supermetroid.editor.rom.SmEditGreyDoors.isGreyCap(plmId) }
                val entry = RomParser.PlmEntry(plmId, x, y, parameter, unlock,
                    if (ShotSwitch.isSwitch(plmId)) current.switchOptions else SwitchOptions.DEFAULT)
                try {
                    ShotSwitch.validateOptions(entry)
                } catch (problem: IllegalArgumentException) {
                    return failure("room_object_plan_blocked", problem.message ?: "Invalid switch settings.")
                }
                if (entry == oldEntry) return failure("no_changes", "The object already has every requested value.")
                if (state.objects.withIndex().any { (index, other) ->
                        index != objectIndex && other.plmId == plmId && other.x == x && other.y == y
                    }) {
                    return failure("object_position_conflict", "Another ${formatWord(plmId)} object already occupies ($x,$y) in state $stateId.")
                }
                entry
            } else {
                if (listOf("plm_id", "x", "y", "parameter").any(arguments::containsKey)) {
                    return failure("invalid_arguments", "Replacement fields must be omitted for remove.")
                }
                null
            }
        }

        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        val before: RoomModelSnapshot?
        val after: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        if (objects.sourceManaged) {
            val authoredRoom = project.rooms[key]
                ?: return failure("source_unavailable", "The source-managed room model is unavailable.")
            val bridge = editorState.asmPlmSourceBridge
                ?: return failure("source_unavailable", "Wait for the project ASM object workspace, then try again.")
            sourceBefore = bridge.sourceText()
            sourceAfter = try {
                bridge.planManagedEdit(
                    roomId,
                    stateId,
                    false,
                    if (oldEntry == null) ({ false }) else ({ it == oldEntry }),
                    replacement,
                )
            } catch (problem: Exception) {
                return failure("room_object_plan_blocked", problem.message ?: "The room-object source change could not be planned.")
            }
            if (sourceBefore == sourceAfter) return failure("no_changes", "The requested object edit produced no source change.")
            before = null
            after = null
            check(authoredRoom.asmPlmSourceVersion != 0)
        } else {
            val linkedPointers = currentParser.parseRoomStatesWithData(roomId).map { it.plmSetPtr }
                .filter { pointer -> editorState.asmPlmSourceBridge?.isLinked(pointer) == true }
            if (linkedPointers.isNotEmpty()) {
                return failure("source_managed", "One or more room states use linked ASM object source. Adopt the room's objects before AI editing.")
            }
            if (oldEntry != null && state.objects.count {
                    it.plmId == oldEntry.id && it.x == oldEntry.x && it.y == oldEntry.y
                } != 1) {
                return failure("ambiguous_room_object", "Project object removals cannot distinguish multiple ${formatWord(oldEntry.id)} rows at the same coordinate. Resolve them in the room editor first.")
            }
            val staged = snapshotRoomForResize(project.rooms[key] ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            val target = staged.states.singleOrNull { it.id == stateId }
                ?: return failure("state_not_found", "The target state changed while planning.")
            oldEntry?.let { target.plmChanges += it.change("remove") }
            replacement?.let { target.plmChanges += it.change("add") }
            before = RoomModelSnapshot(roomId, project.rooms[key]?.let(::snapshotRoomForResize))
            after = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }

        val beforeObject = current
        val afterObject = replacement?.let { entry ->
            roomObjectSummary(entry, current?.index ?: state.objects.size)
        }
        val actionLabel = operation.replaceFirstChar { it.uppercase() }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = if (operation == "add") ADD_ROOM_OBJECT else EDIT_ROOM_OBJECT,
            title = "$actionLabel room object in ${objects.roomName}",
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 1,
            affectedStateCount = 1,
            affectedRoomPreview = listOf("${objects.roomName} (${formatRoomId(roomId)})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = emptyList(),
            kind = SmeditMutationPlanKind.OBJECT,
            objectMutation = SmeditRoomObjectMutationPlan(
                operation = operation,
                roomId = formatRoomId(roomId),
                roomName = objects.roomName,
                stateId = stateId,
                stateCondition = state.condition,
                sourceManaged = objects.sourceManaged,
                before = beforeObject,
                after = afterObject,
            ),
        )
        pending = ItemPlan(presentation, project.projectId, roomId, before, after, sourceBefore, sourceAfter)
        return approvalResult(presentation, operation, roomId, "room object")
    }

    private fun planScrollTriggerCommands(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before editing scroll-trigger commands.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_room_id", "'$rawRoomId' is not a 16-bit hexadecimal room id.")
        val objects = workspace.roomObjects(roomId)
            ?: return failure("room_objects_unavailable", "Room objects for ${formatRoomId(roomId)} are not safely readable.")
        val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
            ?: return failure("invalid_arguments", "state_id is required.")
        val state = objects.states.singleOrNull { it.id == stateId }
            ?: return failure("state_not_found", "No object state '$stateId' exists in ${objects.roomName}.")
        val objectIndex = arguments.intIn("object_index", 0, 255)
            ?: return failure("invalid_arguments", "object_index must be the state-local index from list_room_objects.")
        val expectedPlmId = arguments.intIn("expected_plm_id", 1, 0xFFFF)
            ?: return failure("invalid_arguments", "expected_plm_id must be a 16-bit PLM id.")
        val expectedX = arguments.intIn("expected_x", 0, 255)
            ?: return failure("invalid_arguments", "expected_x must be a byte-sized coordinate.")
        val expectedY = arguments.intIn("expected_y", 0, 255)
            ?: return failure("invalid_arguments", "expected_y must be a byte-sized coordinate.")
        val expectedParameter = arguments.intIn("expected_parameter", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "expected_parameter must be a 16-bit integer.")
        val current = state.objects.getOrNull(objectIndex)
        if (current == null || current.plmId != expectedPlmId || current.x != expectedX ||
            current.y != expectedY || current.parameter != expectedParameter) {
            return failure("stale_room_object", "Scroll trigger [$objectIndex] changed after inspection. Re-run list_room_objects.")
        }
        if (current.plmId != 0xB703) {
            return failure("not_scroll_trigger", "Object [$objectIndex] is ${current.plmIdHex}, not a B703 scroll trigger.")
        }
        val currentCommands = current.scrollCommands
            ?: return failure("scroll_commands_unavailable", "This trigger's command stream is not safely readable.")

        fun parseCommands(key: String): List<ScrollCommand>? {
            val array = arguments[key] as? JsonArray ?: return null
            if (array.size > 128) return null
            return array.map { element ->
                val command = element as? JsonObject ?: return null
                val screenIndex = (command["screen_index"] as? JsonPrimitive)?.intOrNull ?: return null
                val value = (command["value"] as? JsonPrimitive)?.intOrNull ?: return null
                if (screenIndex !in 0..255 || value !in 0..2) return null
                if (command.keys.any { it !in setOf("screen_index", "value") }) return null
                ScrollCommand(screenIndex, value)
            }
        }
        val expectedCommands = parseCommands("expected_commands")
            ?: return failure("invalid_arguments", "expected_commands must be a complete array of screen_index/value objects.")
        val commands = parseCommands("commands")
            ?: return failure("invalid_arguments", "commands must be a complete array of screen_index/value objects.")
        try {
            validateScrollCommands(expectedCommands, objects.widthScreens * objects.heightScreens)
            validateScrollCommands(commands, objects.widthScreens * objects.heightScreens)
        } catch (problem: IllegalArgumentException) {
            return failure("invalid_scroll_commands", problem.message ?: "The command stream is invalid.")
        }
        val inspectedCommands = currentCommands.map { ScrollCommand(it.screenIndex, it.value) }
        if (expectedCommands != inspectedCommands) {
            return failure("stale_scroll_commands", "The trigger command stream changed after inspection. Re-run list_room_objects and copy the complete list in order.")
        }
        if (commands == inspectedCommands) return failure("no_changes", "The replacement command stream is identical to the current stream.")
        if (state.objects.count { it.plmId == 0xB703 && it.x == current.x && it.y == current.y } != 1) {
            return failure("ambiguous_room_object", "Multiple scroll triggers occupy this tile; resolve them before typed command editing.")
        }

        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        val oldEntry = RomParser.PlmEntry(current.plmId, current.x, current.y, current.parameter)
        val before: RoomModelSnapshot?
        val after: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        var shownParameter = current.parameter
        if (objects.sourceManaged) {
            val bridge = editorState.asmPlmSourceBridge
                ?: return failure("source_unavailable", "Wait for the project ASM object workspace, then try again.")
            sourceBefore = bridge.sourceText()
            sourceAfter = try {
                bridge.planScrollEdit(roomId, stateId, objectIndex, oldEntry, commands)
            } catch (problem: Exception) {
                return failure("scroll_command_plan_blocked", problem.message ?: "The typed scroll-command source change could not be planned.")
            }
            if (sourceBefore == sourceAfter) return failure("no_changes", "The command edit produced no source change.")
            before = null
            after = null
        } else {
            val linkedPointers = currentParser.parseRoomStatesWithData(roomId).map { it.plmSetPtr }
                .filter { pointer -> editorState.asmPlmSourceBridge?.isLinked(pointer) == true }
            if (linkedPointers.isNotEmpty()) {
                return failure("source_managed", "One or more room states use linked ASM object source. Adopt the room's objects before AI editing.")
            }
            val staged = snapshotRoomForResize(project.rooms[key] ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            val target = staged.states.singleOrNull { it.id == stateId }
                ?: return failure("state_not_found", "The target state changed while planning.")
            val usedIds = staged.customScrollCommands.keys + staged.states.flatMap { it.customScrollCommands.keys }
            val commandIndex = (0..255).firstOrNull { "cmd_$it" !in usedIds }
                ?: return failure("scroll_command_ids_exhausted", "No free custom scroll-command identifier remains in this room.")
            val commandId = "cmd_$commandIndex"
            target.customScrollCommands[commandId] = commands.toMutableList()
            shownParameter = 0xCC00 or commandIndex
            target.plmChanges += PlmChange("remove", oldEntry.id, oldEntry.x, oldEntry.y, oldEntry.param)
            target.plmChanges += PlmChange("add", oldEntry.id, oldEntry.x, oldEntry.y, shownParameter)
            before = RoomModelSnapshot(roomId, project.rooms[key]?.let(::snapshotRoomForResize))
            after = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }

        val afterObject = current.copy(
            parameter = shownParameter,
            parameterHex = formatWord(shownParameter),
            scrollCommands = commands.map { command ->
                SmeditScrollTriggerCommand(
                    screenIndex = command.screenIndex,
                    screenX = command.screenIndex % objects.widthScreens,
                    screenY = command.screenIndex / objects.widthScreens,
                    value = command.scrollValue,
                    valueName = SCROLL_VALUE_NAMES[command.scrollValue],
                )
            },
        )
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = SET_ROOM_SCROLL_TRIGGER_COMMANDS,
            title = "Edit scroll-trigger commands in ${objects.roomName}",
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 1,
            affectedStateCount = 1,
            affectedRoomPreview = listOf("${objects.roomName} (${formatRoomId(roomId)})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = listOf("This replaces only the selected B703 trigger stream; the room-entry Red/Blue/Green grid is unchanged."),
            kind = SmeditMutationPlanKind.OBJECT,
            objectMutation = SmeditRoomObjectMutationPlan(
                operation = "scroll_commands",
                roomId = formatRoomId(roomId),
                roomName = objects.roomName,
                stateId = stateId,
                stateCondition = state.condition,
                sourceManaged = objects.sourceManaged,
                before = current,
                after = afterObject,
            ),
        )
        pending = ItemPlan(presentation, project.projectId, roomId, before, after, sourceBefore, sourceAfter)
        return approvalResult(presentation, "update", roomId, "scroll-trigger command stream")
    }

    private fun roomObjectSummary(entry: RomParser.PlmEntry, index: Int): SmeditRoomObject {
        val item = editorState.isEditorItemPlm(entry.id)
        val saveStation = entry.id == 0xB76F
        val scrollTrigger = entry.id == 0xB703
        val category = when {
            item -> "item"
            saveStation -> "save_station"
            scrollTrigger -> "scroll_trigger"
            RomParser.isStationPlm(entry.id) -> "station"
            RomParser.isGatePlm(entry.id) -> "gate"
            RomParser.isDoorCapPlm(entry.id) -> "door_cap"
            RomParser.isScrollPlm(entry.id) -> "scroll_control"
            else -> "generic"
        }
        return SmeditRoomObject(
            index = index,
            plmId = entry.id,
            plmIdHex = formatWord(entry.id),
            name = editorState.customItemNameForPlm(entry.id) ?: RomParser.plmDisplayName(entry.id, entry.param),
            category = category,
            x = entry.x,
            y = entry.y,
            parameter = entry.param,
            parameterHex = formatWord(entry.param),
            genericEditable = !item && !saveStation && !scrollTrigger,
            greyDoorUnlock = entry.greyDoorUnlock,
            switchOptions = entry.switchOptions,
            mutationTool = when {
                item -> EDIT_ROOM_ITEM
                saveStation -> "room_editor_save_station"
                scrollTrigger -> SET_ROOM_SCROLL_TRIGGER_COMMANDS
                else -> EDIT_ROOM_OBJECT
            },
        )
    }

    private fun approvalResult(
        presentation: SmeditMutationPlan,
        operation: String,
        roomId: Int,
        target: String,
    ) = SmeditMutationPlanningResult(
        result = SmeditToolResult(buildJsonObject {
            put("ok", true)
            put("status", "approval_required")
            put("plan_id", presentation.id)
            put("tool", presentation.toolName)
            put("operation", operation)
            put("room_id", formatRoomId(roomId))
            put("state_id", presentation.objectMutation?.stateId ?: "")
            put("message", "The exact $target change is waiting for user approval. No project or ASM source data has changed.")
        }, isError = false),
        plan = presentation,
    )

    private fun planEnemy(operation: String, arguments: JsonObject): SmeditMutationPlanningResult {
        if (operation !in setOf("add", "update", "remove")) {
            return failure("invalid_arguments", "operation must be add, update, or remove.")
        }
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before editing enemies.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_arguments", "room_id must be a 16-bit hexadecimal room id.")
        val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
            ?: return failure("invalid_arguments", "state_id is required.")
        val room = workspace.room(roomId)
            ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
        val enemies = workspace.roomEnemies(roomId)
            ?: return failure("enemies_unreadable", "SMEDIT could not safely read paired enemy/GFX resources in ${room.name}.")
        val state = enemies.states.singleOrNull { it.id == stateId }
            ?: return failure("state_not_found", "No enemy state '$stateId' exists in ${room.name}.")

        fun requiredWord(name: String): Int? = arguments.intIn(name, 0, 0xFFFF)
        val before: SmeditPlacedEnemy?
        val afterEntry: RomParser.EnemyEntry?
        val enemyIndex: Int
        if (operation == "add") {
            val enemyId = arguments.intIn("enemy_id", 0x8000, 0xFFC0)
                ?: return failure("invalid_arguments", "enemy_id must be a bank-\$A0 species pointer from 0x8000 through 0xFFC0.")
            val x = requiredWord("x") ?: return failure("invalid_arguments", "x must be from 0 through 65535.")
            val y = requiredWord("y") ?: return failure("invalid_arguments", "y must be from 0 through 65535.")
            fun optional(name: String, default: Int): Int = arguments.intIn(name, 0, 0xFFFF) ?: default
            if (listOf("init_param", "properties", "extra1", "extra2", "extra3").any { name ->
                    name in arguments && arguments.intIn(name, 0, 0xFFFF) == null
                }) {
                return failure("invalid_arguments", "Enemy words must be integers from 0 through 65535.")
            }
            before = null
            afterEntry = RomParser.EnemyEntry(
                enemyId,
                x,
                y,
                optional("init_param", 0),
                optional("properties", 0x2800),
                optional("extra1", 0),
                optional("extra2", 0),
                optional("extra3", 0),
            )
            enemyIndex = state.enemies.size
        } else {
            enemyIndex = arguments.intIn("enemy_index", 0, 31)
                ?: return failure("invalid_arguments", "enemy_index must be from 0 through 31.")
            val expected = RomParser.EnemyEntry(
                arguments.intIn("expected_enemy_id", 0x8000, 0xFFC0)
                    ?: return failure("invalid_arguments", "expected_enemy_id must be from 0x8000 through 0xFFC0."),
                requiredWord("expected_x") ?: return failure("invalid_arguments", "expected_x must be from 0 through 65535."),
                requiredWord("expected_y") ?: return failure("invalid_arguments", "expected_y must be from 0 through 65535."),
                requiredWord("expected_init_param")
                    ?: return failure("invalid_arguments", "expected_init_param must be from 0 through 65535."),
                requiredWord("expected_properties")
                    ?: return failure("invalid_arguments", "expected_properties must be from 0 through 65535."),
                requiredWord("expected_extra1") ?: return failure("invalid_arguments", "expected_extra1 must be from 0 through 65535."),
                requiredWord("expected_extra2") ?: return failure("invalid_arguments", "expected_extra2 must be from 0 through 65535."),
                requiredWord("expected_extra3") ?: return failure("invalid_arguments", "expected_extra3 must be from 0 through 65535."),
            )
            val current = state.enemies.getOrNull(enemyIndex)
            if (current == null || current.toEnemyEntry() != expected) {
                return failure(
                    "stale_enemy",
                    "Enemy index $enemyIndex no longer has all eight inspected values. Re-run list_room_enemies before editing.",
                )
            }
            before = current
            if (operation == "remove") {
                if (listOf("x", "y", "init_param", "properties", "extra1", "extra2", "extra3").any(arguments::containsKey)) {
                    return failure("invalid_arguments", "Replacement fields must be omitted for remove.")
                }
                afterEntry = null
            } else {
                val optionalFields = listOf("x", "y", "init_param", "properties", "extra1", "extra2", "extra3")
                if (optionalFields.any { it in arguments && arguments.intIn(it, 0, 0xFFFF) == null }) {
                    return failure("invalid_arguments", "Replacement enemy words must be integers from 0 through 65535.")
                }
                afterEntry = expected.copy(
                    x = arguments.intIn("x", 0, 0xFFFF) ?: expected.x,
                    y = arguments.intIn("y", 0, 0xFFFF) ?: expected.y,
                    initParam = arguments.intIn("init_param", 0, 0xFFFF) ?: expected.initParam,
                    properties = arguments.intIn("properties", 0, 0xFFFF) ?: expected.properties,
                    extra1 = arguments.intIn("extra1", 0, 0xFFFF) ?: expected.extra1,
                    extra2 = arguments.intIn("extra2", 0, 0xFFFF) ?: expected.extra2,
                    extra3 = arguments.intIn("extra3", 0, 0xFFFF) ?: expected.extra3,
                )
                if (afterEntry == expected) return failure("no_changes", "The enemy already has every requested value.")
            }
        }

        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        if (!enemies.sourceManaged && project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
            return failure(
                "source_adoption_required",
                "Adopt this room's enemy resources into project ASM before AI editing; JSON overrides must not compete with ASM ownership.",
            )
        }
        val modelBefore: RoomModelSnapshot?
        val modelAfter: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        if (enemies.sourceManaged) {
            val authoredRoom = project.rooms[key]
                ?: return failure("source_unavailable", "The source-managed room model is unavailable.")
            val bridge = editorState.asmPlmSourceBridge?.enemies
                ?: return failure("source_unavailable", "Wait for the project ASM enemy workspace, then try again.")
            sourceBefore = bridge.sourceText()
            sourceAfter = try {
                bridge.planEdit(roomId, stateId) { entries ->
                    val result = entries.toMutableList()
                    when (operation) {
                        "add" -> result += requireNotNull(afterEntry)
                        "update" -> {
                            require(result.getOrNull(enemyIndex) == requireNotNull(before).toEnemyEntry()) {
                                "The enemy changed while planning."
                            }
                            result[enemyIndex] = requireNotNull(afterEntry)
                        }
                        else -> {
                            require(result.getOrNull(enemyIndex) == requireNotNull(before).toEnemyEntry()) {
                                "The enemy changed while planning."
                            }
                            result.removeAt(enemyIndex)
                        }
                    }
                    result
                }
            } catch (problem: Exception) {
                return failure("enemy_plan_blocked", problem.message ?: "The paired enemy/GFX source change could not be planned.")
            }
            if (sourceBefore == sourceAfter) return failure("no_changes", "The requested enemy edit produced no source change.")
            modelBefore = null
            modelAfter = null
            check(authoredRoom.asmEnemySourceVersion != 0)
        } else {
            val staged = snapshotRoomForResize(project.rooms[key] ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            val target = staged.states.singleOrNull { it.id == stateId }
                ?: return failure("state_not_found", "The target state changed while planning.")
            when (operation) {
                "add" -> requireNotNull(afterEntry).let { enemy ->
                    target.enemyChanges += EnemyChange(
                        "add", enemy.id, enemy.x, enemy.y, enemy.initParam, enemy.properties,
                        enemy.extra1, enemy.extra2, enemy.extra3,
                    )
                }
                "update" -> {
                    val old = requireNotNull(before).toEnemyEntry()
                    val enemy = requireNotNull(afterEntry)
                    target.enemyChanges += EnemyChange(
                        "update", enemy.id, enemy.x, enemy.y, enemy.initParam, enemy.properties,
                        enemy.extra1, enemy.extra2, enemy.extra3, origX = old.x, origY = old.y,
                        origIndex = enemyIndex,
                    )
                }
                else -> {
                    val old = requireNotNull(before).toEnemyEntry()
                    target.enemyChanges += EnemyChange(
                        "remove", old.id, old.x, old.y, old.initParam, old.properties,
                        old.extra1, old.extra2, old.extra3, origX = old.x, origY = old.y,
                        origIndex = enemyIndex,
                    )
                }
            }
            val sourceIndex = target.baseSourceStateIndex()
                ?: return failure("state_unreadable", "The target state has no source/template enemy resources.")
            val runtime = currentParser.parseRoomStatesWithData(roomId).getOrNull(sourceIndex)
                ?: return failure("state_unreadable", "The target state's enemy pointers are unavailable.")
            try {
                val originalPopulation = readSourceEnemyPopulation(currentParser, runtime.enemySetPtr, "$stateId population")
                val originalGraphics = readSourceEnemyGraphics(currentParser, runtime.enemyGfxPtr, "$stateId graphics")
                val effectiveEntries = applyEnemyChanges(originalPopulation.entries, staged.enemyChanges + target.enemyChanges)
                SourceEnemyPopulation(originalPopulation.identity, effectiveEntries, originalPopulation.killCount)
                completeEnemyGraphics(
                    currentParser,
                    effectiveEntries,
                    originalPopulation.entries,
                    originalGraphics,
                    originalGraphics,
                )
            } catch (problem: Exception) {
                return failure("enemy_plan_blocked", problem.message ?: "The paired enemy/GFX resources are not export-safe.")
            }
            modelBefore = RoomModelSnapshot(roomId, project.rooms[key]?.let(::snapshotRoomForResize))
            modelAfter = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }

        val shownAfter = afterEntry?.toSmeditEnemy(enemyIndex)
        val title = when (operation) {
            "add" -> "Add ${shownAfter?.name ?: "enemy"} to ${room.name}"
            "update" -> "Update ${before?.name ?: "enemy"} in ${room.name}"
            else -> "Remove ${before?.name ?: "enemy"} from ${room.name}"
        }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = if (operation == "add") ADD_ROOM_ENEMY else EDIT_ROOM_ENEMY,
            title = title,
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 1,
            affectedStateCount = 1,
            affectedRoomPreview = listOf("${room.name} (${formatRoomId(roomId)})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = listOf("Enemy population and paired GFX/VRAM resources were validated together."),
            kind = SmeditMutationPlanKind.ENEMY,
            enemy = SmeditEnemyMutationPlan(
                operation = operation,
                roomId = formatRoomId(roomId),
                roomName = room.name,
                stateId = state.id,
                stateCondition = state.condition,
                enemyIndex = enemyIndex,
                before = before,
                after = shownAfter,
                sourceManaged = enemies.sourceManaged,
            ),
        )
        pending = EnemyPlan(
            presentation,
            project.projectId,
            roomId,
            modelBefore,
            modelAfter,
            sourceBefore,
            sourceAfter,
        )
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", presentation.toolName)
                put("operation", operation)
                put("room_id", formatRoomId(roomId))
                put("state_id", stateId)
                put("enemy_index", enemyIndex)
                put("message", "The validated paired enemy/GFX change is waiting for user approval. No project or ASM source data has changed.")
            }, isError = false),
            plan = presentation,
        )
    }

    private data class RequestedRoomScrollEdit(
        val stateId: String,
        val x: Int,
        val y: Int,
        val expectedValue: Int,
        val value: Int,
    )

    private fun planRoomScrolls(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before changing initial scrolls.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_room_id", "'$rawRoomId' is not a 16-bit hexadecimal room id.")
        val details = workspace.roomScrolls(roomId)
            ?: return failure("room_scrolls_unavailable", "Initial scroll grids for ${formatRoomId(roomId)} are not safely readable.")
        val rawEdits = arguments["scroll_edits"] as? JsonArray
            ?: return failure("invalid_arguments", "scroll_edits must be an array with 1 through 256 exact cell edits.")
        if (rawEdits.size !in 1..256) {
            return failure("invalid_arguments", "scroll_edits must contain 1 through 256 entries.")
        }
        val requested = rawEdits.mapIndexed { index, element ->
            val edit = element as? JsonObject
                ?: return failure("invalid_arguments", "scroll_edits[$index] must be an object.")
            val stateId = (edit["state_id"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)
                ?: return failure("invalid_arguments", "scroll_edits[$index].state_id is required.")
            val x = (edit["x"] as? JsonPrimitive)?.intOrNull
                ?: return failure("invalid_arguments", "scroll_edits[$index].x must be an integer.")
            val y = (edit["y"] as? JsonPrimitive)?.intOrNull
                ?: return failure("invalid_arguments", "scroll_edits[$index].y must be an integer.")
            val expected = (edit["expected_value"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 0..2 }
                ?: return failure("invalid_arguments", "scroll_edits[$index].expected_value must be 0, 1, or 2.")
            val value = (edit["value"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 0..2 }
                ?: return failure("invalid_arguments", "scroll_edits[$index].value must be 0, 1, or 2.")
            RequestedRoomScrollEdit(stateId, x, y, expected, value)
        }
        val duplicate = requested.groupBy { Triple(it.stateId, it.x, it.y) }.entries.firstOrNull { it.value.size > 1 }
        if (duplicate != null) {
            val (stateId, x, y) = duplicate.key
            return failure("invalid_arguments", "scroll_edits contains duplicate target $stateId ($x, $y).")
        }
        val stateById = details.states.associateBy(SmeditRoomScrollState::id)
        val changes = requested.map { edit ->
            val state = stateById[edit.stateId]
                ?: return failure("state_not_found", "No initial-scroll state '${edit.stateId}' exists in ${details.roomName}.")
            if (edit.x !in 0 until details.widthScreens || edit.y !in 0 until details.heightScreens) {
                return failure(
                    "invalid_arguments",
                    "Initial-scroll coordinate (${edit.x}, ${edit.y}) is outside ${details.widthScreens}x${details.heightScreens} ${details.roomName}.",
                )
            }
            val cell = state.cells.singleOrNull { it.x == edit.x && it.y == edit.y }
                ?: return failure("room_scrolls_unavailable", "Initial-scroll cell ${edit.stateId} (${edit.x}, ${edit.y}) is unavailable.")
            if (cell.value != edit.expectedValue) {
                return failure(
                    "stale_room_scroll",
                    "Initial-scroll cell ${edit.stateId} (${edit.x}, ${edit.y}) is ${cell.value}, not ${edit.expectedValue}. Re-run list_room_scrolls.",
                )
            }
            edit to SmeditRoomScrollChangePlan(
                stateId = state.id,
                stateCondition = state.condition,
                x = edit.x,
                y = edit.y,
                beforeValue = cell.value,
                beforeName = cell.valueName,
                afterValue = edit.value,
                afterName = SCROLL_VALUE_NAMES[edit.value],
            )
        }.filter { (edit, _) -> edit.value != edit.expectedValue }
        if (changes.isEmpty()) return failure("no_changes", "Every requested initial-scroll cell already has the requested value.")

        val currentParser = parser()
            ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        if (!details.sourceManaged && project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
            return failure(
                "source_adoption_required",
                "Adopt this room's Initial grid into project ASM before AI editing; JSON overrides must not compete with ASM ownership.",
            )
        }
        val modelBefore: RoomModelSnapshot?
        val modelAfter: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        if (details.sourceManaged) {
            project.rooms[key] ?: return failure("source_unavailable", "The source-managed room model is unavailable.")
            val bridge = editorState.asmPlmSourceBridge?.initialScrolls
                ?: return failure("source_unavailable", "Wait for the project ASM initial-scroll workspace, then try again.")
            sourceBefore = bridge.sourceText()
            sourceAfter = try {
                bridge.planEdits(
                    roomId,
                    changes.map { (edit, _) ->
                        Triple(edit.stateId, edit.y * details.widthScreens + edit.x, edit.value)
                    },
                )
            } catch (problem: Exception) {
                return failure("room_scroll_plan_blocked", problem.message ?: "The initial-scroll source change could not be planned.")
            }
            if (sourceBefore == sourceAfter) return failure("no_changes", "The requested initial-scroll edit produced no source change.")
            modelBefore = null
            modelAfter = null
        } else {
            val nativeHeader = currentParser.readRoomHeader(roomId)
                ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
            val staged = snapshotRoomForResize(project.rooms[key] ?: RoomEdits(roomId))
            if (staged.states.isEmpty()) staged.ensureStateManifest(currentParser)
            val runtimeStates = currentParser.parseRoomStatesWithData(roomId)
            fun baseValues(state: RoomStateEdits): IntArray {
                val sourceIndex = state.baseSourceStateIndex()
                    ?: error("State '${state.id}' has no source initial-scroll grid.")
                val runtime = runtimeStates.getOrNull(sourceIndex)
                    ?: error("State '${state.id}' has no runtime initial-scroll pointer.")
                val native = currentParser.parseScrollData(runtime.scrollPtr, nativeHeader.width, nativeHeader.height)
                val values = if (details.widthScreens != nativeHeader.width || details.heightScreens != nativeHeader.height) {
                    resizeScrollGrid(
                        native,
                        nativeHeader.width,
                        nativeHeader.height,
                        details.widthScreens,
                        details.heightScreens,
                    )
                } else native.copyOf()
                staged.scrollChanges.forEach { change ->
                    if (change.screenX in 0 until details.widthScreens && change.screenY in 0 until details.heightScreens) {
                        values[change.screenY * details.widthScreens + change.screenX] = change.newValue
                    }
                }
                return values
            }
            try {
                changes.groupBy { it.first.stateId }.forEach { (stateId, stateChanges) ->
                    val target = staged.states.singleOrNull { it.id == stateId }
                        ?: error("State '$stateId' changed while planning.")
                    val base = baseValues(target)
                    stateChanges.forEach { (edit, _) ->
                        target.scrollChanges.removeAll { it.screenX == edit.x && it.screenY == edit.y }
                        val original = base[edit.y * details.widthScreens + edit.x]
                        if (edit.value != original) {
                            target.scrollChanges += ScrollChange(edit.x, edit.y, original, edit.value)
                        }
                    }
                }
            } catch (problem: Exception) {
                return failure("room_scroll_plan_blocked", problem.message ?: "The initial-scroll project change could not be planned.")
            }
            modelBefore = RoomModelSnapshot(roomId, project.rooms[key]?.let(::snapshotRoomForResize))
            modelAfter = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }

        val plannedChanges = changes.map { it.second }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = SET_ROOM_SCROLLS,
            title = "Edit initial scrolls in ${details.roomName}",
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 1,
            affectedStateCount = plannedChanges.map(SmeditRoomScrollChangePlan::stateId).distinct().size,
            affectedRoomPreview = listOf("${details.roomName} (${formatRoomId(roomId)})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = listOf("These are initial Red/Blue/Green screen-scroll cells; scroll-trigger PLM command streams are unchanged."),
            kind = SmeditMutationPlanKind.ROOM_SCROLLS,
            roomScrolls = SmeditRoomScrollsMutationPlan(
                roomId = formatRoomId(roomId),
                roomName = details.roomName,
                widthScreens = details.widthScreens,
                heightScreens = details.heightScreens,
                sourceManaged = details.sourceManaged,
                changes = plannedChanges,
            ),
        )
        pending = InitialScrollPlan(
            presentation,
            project.projectId,
            roomId,
            modelBefore,
            modelAfter,
            sourceBefore,
            sourceAfter,
        )
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", SET_ROOM_SCROLLS)
                put("room_id", formatRoomId(roomId))
                put("affected_state_count", presentation.affectedStateCount)
                put("cell_change_count", plannedChanges.size)
                put("message", "The exact initial-scroll changes are waiting for user approval. No project or ASM source data has changed.")
            }, isError = false),
            plan = presentation,
        )
    }

    private fun planDoor(arguments: JsonObject): SmeditMutationPlanningResult {
        val summary = workspace.workspaceSummary()
        if (!summary.projectLoaded) return failure("workspace_unavailable", "Open a project or editable ROM before changing a door connection.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_room_id", "'$rawRoomId' is not a 16-bit hexadecimal room id.")
        if (editorState.project.newRoomForPreviewId(roomId) != null) {
            return failure("project_room_door_unsupported", "AI field edits for newly created room doors are not available yet.")
        }
        val details = workspace.roomDoors(roomId)
            ?: return failure("room_doors_unavailable", "Door connections for ${formatRoomId(roomId)} are not safely readable.")
        val doorIndex = arguments.intIn("door_index", 0, 15)
            ?: return failure("invalid_arguments", "door_index must be an integer from 0 through 15.")
        val identity = arguments.intIn("door_identity", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "door_identity must be a 16-bit integer.")
        val current = details.doors.getOrNull(doorIndex)
            ?: return failure("door_not_found", "Door index $doorIndex does not exist in ${details.roomName}.")
        if (current.kind != "connection") {
            return failure("unsupported_door_slot", "Door index $doorIndex is a native elevator-routing placeholder and cannot be edited as a connection.")
        }
        if (current.shared) {
            return failure(
                "shared_door_requires_independent",
                "Door ${doorIndex + 1} uses a native DoorDef shared by ${current.sharedConsumers.size} room connection(s). Make it independent in the door editor before AI field edits.",
            )
        }
        val expectedPointer = arguments.intIn("expected_door_def_pointer", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "expected_door_def_pointer must be a 16-bit integer.")
        val expectedDestinationRaw = arguments.string("expected_destination_room_id")
            ?: return failure("invalid_arguments", "expected_destination_room_id is required.")
        val expectedDestination = parseRoomId(expectedDestinationRaw)
            ?: return failure("invalid_arguments", "expected_destination_room_id must be a hexadecimal room id.")
        val expectedBitflag = arguments.intIn("expected_bitflag", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "expected_bitflag must be a 16-bit integer.")
        val expectedCap = arguments.intIn("expected_door_cap_code", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "expected_door_cap_code must be a 16-bit integer.")
        val expectedScreenX = arguments.intIn("expected_screen_x", 0, 255)
            ?: return failure("invalid_arguments", "expected_screen_x must be a byte.")
        val expectedScreenY = arguments.intIn("expected_screen_y", 0, 255)
            ?: return failure("invalid_arguments", "expected_screen_y must be a byte.")
        val expectedDistance = arguments.intIn("expected_distance_from_door", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "expected_distance_from_door must be a 16-bit integer.")
        val expectedEntry = arguments.intIn("expected_entry_code", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "expected_entry_code must be a 16-bit integer.")
        val currentDestination = current.destinationRoomId?.let(::parseRoomId)
            ?: return failure("room_doors_unavailable", "Door ${doorIndex + 1} has no readable destination identity.")
        if (identity != current.identity || expectedPointer != current.doorDefPointer ||
            expectedDestination != currentDestination || expectedBitflag != current.bitflag ||
            expectedCap != current.doorCapCode || expectedScreenX != current.screenX ||
            expectedScreenY != current.screenY || expectedDistance != current.distanceFromDoor ||
            expectedEntry != current.entryCode) {
            return failure("stale_room_door", "Door ${doorIndex + 1} changed after inspection. Re-run list_room_doors and copy every exact expected field.")
        }

        val mutationFields = setOf(
            "destination_room_id", "bitflag", "door_cap_code", "screen_x", "screen_y",
            "distance_from_door", "entry_code",
        )
        if (arguments.keys.none { it in mutationFields }) {
            return failure("invalid_arguments", "Supply at least one replacement door field.")
        }
        val destinationId = if ("destination_room_id" in arguments) {
            val raw = arguments.string("destination_room_id")
                ?: return failure("invalid_arguments", "destination_room_id must be a hexadecimal room id.")
            parseRoomId(raw)
                ?: return failure("invalid_arguments", "destination_room_id must be a hexadecimal room id.")
        } else currentDestination
        val bitflag = if ("bitflag" in arguments) arguments.intIn("bitflag", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "bitflag must be a 16-bit integer.") else current.bitflag
        val cap = if ("door_cap_code" in arguments) arguments.intIn("door_cap_code", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "door_cap_code must be a 16-bit integer.") else current.doorCapCode
        val screenX = if ("screen_x" in arguments) arguments.intIn("screen_x", 0, 255)
            ?: return failure("invalid_arguments", "screen_x must be a byte.") else current.screenX
        val screenY = if ("screen_y" in arguments) arguments.intIn("screen_y", 0, 255)
            ?: return failure("invalid_arguments", "screen_y must be a byte.") else current.screenY
        val distance = if ("distance_from_door" in arguments) arguments.intIn("distance_from_door", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "distance_from_door must be a 16-bit integer.") else current.distanceFromDoor
        val entryCode = if ("entry_code" in arguments) arguments.intIn("entry_code", 0, 0xFFFF)
            ?: return failure("invalid_arguments", "entry_code must be a 16-bit integer.") else current.entryCode
        if (entryCode != 0 && entryCode !in 0x8000..0xFFFE) {
            return failure("invalid_arguments", "entry_code must be zero or a bank-8F pointer from 0x8000 through 0xFFFE.")
        }
        if (current.arrivalLabel != null && entryCode != current.entryCode) {
            return failure("managed_arrival_immutable", "Door ${doorIndex + 1} uses symbolic arrival '${current.arrivalLabel}'. Edit that ASM binding instead of replacing its numeric entry code.")
        }
        if (entryCode != current.entryCode && current.camera?.setup?.mode?.let { it != com.supermetroid.editor.data.CameraMode.PRESERVE } == true) {
            return failure("camera_owned_arrival", "This connection generates its arrival camera at build time. Choose Keep existing behavior in the editor before assigning custom arrival ASM.")
        }
        val sourceRoom = workspace.room(roomId)
            ?: return failure("room_not_found", "No readable source room exists at ${formatRoomId(roomId)}.")
        val destinationRoom = workspace.room(destinationId)
            ?: return failure("destination_room_not_found", "No readable destination room exists at ${formatRoomId(destinationId)}.")
        if (!details.sourceManaged && editorState.project.newRoomForPreviewId(destinationId) != null) {
            return failure("source_adoption_required", "A ROM-owned DoorDef cannot persist a project-room preview address. Adopt the source room's doors into ASM first.")
        }
        if (("destination_room_id" in arguments || "bitflag" in arguments) &&
            ((bitflag and 0x40) != 0) != (sourceRoom.area != destinationRoom.area)) {
            return failure(
                "invalid_door_cross_area_flag",
                "bitflag 0x40 must be ${if (sourceRoom.area != destinationRoom.area) "set" else "clear"} for a ${sourceRoom.area} → ${destinationRoom.area} connection.",
            )
        }
        val change = DoorChange(doorIndex, destinationId, bitflag, cap, screenX, screenY, distance, entryCode)
        try {
            SourceRoomDoor(current.doorDefPointer, change, identity = current.identity)
        } catch (problem: IllegalArgumentException) {
            return failure("invalid_arguments", problem.message ?: "The requested DoorDef fields are invalid.")
        }
        val geometryChanged = destinationId != currentDestination || bitflag ushr 8 != current.bitflag ushr 8 ||
            cap != current.doorCapCode || screenX != current.screenX || screenY != current.screenY
        if (geometryChanged) {
            if (screenX !in 0 until destinationRoom.widthScreens || screenY !in 0 until destinationRoom.heightScreens) {
                return failure("invalid_door_geometry", "Destination screen ($screenX, $screenY) is outside ${destinationRoom.name}'s ${destinationRoom.widthScreens}x${destinationRoom.heightScreens} screen bounds.")
            }
            if (bitflag ushr 8 >= 4 && ((cap and 0xFF) !in 0 until destinationRoom.widthScreens * 16 ||
                    (cap ushr 8) !in 0 until destinationRoom.heightScreens * 16)) {
                return failure("invalid_door_geometry", "Closing-door cap (${cap and 0xFF}, ${cap ushr 8}) is outside ${destinationRoom.name}'s room-block bounds.")
            }
        }
        val afterEntry = RomParser.DoorEntry(destinationId, bitflag, cap, screenX, screenY, distance, entryCode, current.doorDefPointer)
        val closure = (bitflag ushr 8) ushr 2
        val afterDetails = current.copy(
            destinationRoomId = formatRoomId(destinationId),
            destinationRoomName = destinationRoom.name,
            bitflag = bitflag,
            bitflagHex = formatWord(bitflag),
            direction = (bitflag ushr 8) and 3,
            directionName = listOf("Right", "Left", "Down", "Up")[(bitflag ushr 8) and 3],
            closure = closure,
            closureName = DOOR_CLOSURE_NAMES.getOrElse(closure) { "Custom" },
            elevator = bitflag and 0x80 != 0,
            crossArea = bitflag and 0x40 != 0,
            doorCapCode = cap,
            doorCapCodeHex = formatWord(cap),
            doorCapX = cap and 0xFF,
            doorCapY = cap ushr 8,
            screenX = screenX,
            screenY = screenY,
            distanceFromDoor = distance,
            distanceFromDoorHex = formatWord(distance),
            entryCode = entryCode,
            entryCodeHex = formatWord(entryCode),
        )
        if (afterDetails == current) return failure("no_changes", "The requested door fields already match the current connection.")

        val project = editorState.project
        val key = project.roomKey(roomId)
        val modelBefore: RoomModelSnapshot?
        val modelAfter: RoomModelSnapshot?
        val sourceBefore: String?
        val sourceAfter: String?
        if (details.sourceManaged) {
            val bridge = editorState.asmPlmSourceBridge?.doors
                ?: return failure("source_unavailable", "Wait for the project ASM door workspace, then try again.")
            sourceBefore = bridge.sourceText()
            sourceAfter = try {
                bridge.planEdit(roomId, doorIndex, afterEntry)
            } catch (problem: Exception) {
                return failure("room_door_plan_blocked", problem.message ?: "The DoorDef source change could not be planned.")
            }
            if (sourceBefore == sourceAfter) return failure("no_changes", "The requested door edit produced no source change.")
            modelBefore = null
            modelAfter = null
        } else {
            if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
                return failure("source_adoption_required", "Adopt this room's doors into project ASM before AI editing; JSON overrides must not compete with ASM ownership.")
            }
            val currentParser = parser()
                ?: return failure("workspace_unavailable", "The room source ROM is unavailable.")
            val nativeHeader = currentParser.readRoomHeader(roomId)
                ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
            val native = currentParser.parseDoorList(nativeHeader.doorOut).getOrNull(doorIndex)
            val staged = snapshotRoomForResize(project.rooms[key] ?: RoomEdits(roomId))
            val appended = staged.doorChanges.singleOrNull { it.doorIndex == doorIndex && it.added }
            if (native == null && (appended == null || current.doorDefPointer != 0)) {
                return failure("door_not_found", "Door index $doorIndex is no longer present in the room.")
            }
            staged.doorChanges.removeAll { it.doorIndex == doorIndex }
            if (native == null) staged.doorChanges += change.copy(added = true)
            else if (afterEntry.copy(doorDefPtr = native.doorDefPtr) != native) staged.doorChanges += change
            modelBefore = RoomModelSnapshot(roomId, project.rooms[key]?.let(::snapshotRoomForResize))
            modelAfter = RoomModelSnapshot(roomId, staged)
            sourceBefore = null
            sourceAfter = null
        }

        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = EDIT_ROOM_DOOR,
            title = "Edit door ${doorIndex + 1} in ${details.roomName}",
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 1,
            affectedStateCount = 0,
            affectedRoomPreview = listOf("${details.roomName} (${formatRoomId(roomId)})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = listOf("This edits one existing DoorDef. Reciprocal connections, doorway BTS tiles, scroll-trigger commands, and arrival ASM bodies are unchanged."),
            kind = SmeditMutationPlanKind.DOOR,
            door = SmeditDoorMutationPlan(
                roomId = formatRoomId(roomId),
                roomName = details.roomName,
                sourceManaged = details.sourceManaged,
                before = current,
                after = afterDetails,
            ),
        )
        pending = DoorPlan(
            presentation = presentation,
            projectId = project.projectId,
            roomId = roomId,
            before = modelBefore,
            after = modelAfter,
            sourceBefore = sourceBefore,
            sourceAfter = sourceAfter,
        )
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", EDIT_ROOM_DOOR)
                put("room_id", formatRoomId(roomId))
                put("door_index", doorIndex)
                put("message", "The exact DoorDef field change is waiting for user approval. No project or ASM source data has changed.")
            }, isError = false),
            plan = presentation,
        )
    }

    private fun planRoomTiles(
        arguments: JsonObject,
        prior: RoomContentPlan? = null,
        selected: SelectedBlocks? = null,
        stage: (PendingPlan) -> Unit = { pending = it },
    ): SmeditMutationPlanningResult {
        val rawRoomId = arguments.string("room_id")
            ?: return failure("invalid_arguments", "room_id is required.")
        val roomId = parseRoomId(rawRoomId)
            ?: return failure("invalid_room_id", "'$rawRoomId' is not a 16-bit hexadecimal room id.")
        val scope = arguments.string("state_scope")
            ?: return failure("invalid_arguments", "state_scope is required.")
        if (scope !in setOf("all_states", "single_state")) {
            return failure("invalid_arguments", "state_scope must be all_states or single_state.")
        }
        val requestedStateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
        if (scope == "single_state" && requestedStateId == null) {
            return failure("invalid_arguments", "state_id is required for single_state.")
        }
        if (scope == "all_states" && requestedStateId != null) {
            return failure("invalid_arguments", "state_id must be omitted for all_states.")
        }
        if ((arguments.keys - setOf("room_id", "state_scope", "state_id", "tile_edits", "regions", "library_background")).isNotEmpty())
            return failure("invalid_arguments", "Unexpected room tile fields. Put region arguments inside regions.")
        val library = arguments["library_background"]
        if (listOf("regions", "tile_edits", "library_background").count { it in arguments } != 1)
            return failure("invalid_arguments", "Choose one of regions, tile_edits or library_background.")
        val parsedEdits = if ("tile_edits" in arguments) parseRoomTileEdits(arguments) else ParsedRoomTileEdits()
        parsedEdits.error?.let { return failure("invalid_arguments", it) }
        val currentParser = parser()
            ?: return failure("workspace_unavailable", "Open a project or editable ROM before changing room tiles.")
        val summary = workspace.workspaceSummary()
        if (summary.readOnly) return failure("workspace_read_only", "The current room catalog is read-only.")
        val roomDetails = workspace.room(roomId)
            ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
        val project = editorState.project
        val key = project.roomKey(roomId)
        val live = project.rooms[key]
        if ((live?.asmLayoutSourceVersion ?: 0) != 0) {
            return failure(
                "asm_source_unsupported",
                "This room's layout is owned by ASM source. AI source-backed tile writes are not available yet, so no layout was staged.",
            )
        }
        val staged = snapshotRoomForResize(live ?: RoomEdits(roomId))
        if (staged.states.isEmpty()) {
            try {
                staged.ensureStateManifest(currentParser)
            } catch (problem: Exception) {
                return failure("state_graph_unreadable", problem.message ?: "The room state graph is not editable.")
            }
        }
        val targets = if (scope == "all_states") {
            staged.states.toList()
        } else {
            listOfNotNull(staged.states.singleOrNull { it.id == requestedStateId })
        }
        if (targets.isEmpty()) return failure("state_not_found", "State '$requestedStateId' does not exist in ${formatRoomId(roomId)}.")

        val background = try {
            library?.let {
                editorState.requireIdleRoomCanvas(roomId)
                editorState.regionBackground(currentParser, it)
            }
        } catch (problem: Exception) {
            return failure("invalid_background", problem.message ?: "Could not read the background.")
        }
        val forkedStateIds = mutableListOf<String>()
        var undoFork: (() -> Unit)? = null
        if (scope == "single_state" && background == null) {
            val state = targets.single()
            val oldResource = state.resources.level
            if (staged.states.count { it.resources.level == oldResource } > 1) {
                val newResource = nextAiLevelResourceId(staged)
                staged.levelResourceOperations[oldResource]?.let { operations ->
                    staged.levelResourceOperations[newResource] = operations.toMutableList()
                }
                staged.embeddedLayer2Overrides[oldResource]?.let { staged.embeddedLayer2Overrides[newResource] = it }
                val previousLinks = state.resources
                val wasLinked = state.levelResourceChanged
                state.resources = state.resources.copy(level = newResource)
                state.levelResourceChanged = false
                forkedStateIds += state.id
                undoFork = {
                    state.resources = previousLinks
                    state.levelResourceChanged = wasLinked
                    staged.levelResourceOperations.remove(newResource)
                    staged.embeddedLayer2Overrides.remove(newResource)
                    forkedStateIds.clear()
                }
            }
        }

        val widthBlocks = roomDetails.widthScreens * 16
        val heightBlocks = roomDetails.heightScreens * 16
        val affectedStates = mutableSetOf<String>()
        val regions = try {
            arguments["regions"]?.let {
                editorState.requireIdleRoomCanvas(roomId)
                RoomTileRegions(editorState, currentParser, it, widthBlocks, heightBlocks, selected)
            }
        } catch (error: Exception) {
            return failure("invalid_region", error.message ?: "Invalid tile region.")
        }
        val changePreview = mutableListOf<SmeditRoomTileChangePlan>()
        var changedBlockCount = 0
        val backgroundChanges = mutableListOf<String>()
        val previous = prior?.let { requireNotNull(it.after.room) }
        var changedDraft = false
        if (prior?.background != null) {
            // The original library choice is independent of any embedded-plane writes.
            for (state in targets) {
                val pointer = requireNotNull(previous).states.single { it.id == state.id }.libraryBackgroundPointer
                if (state.libraryBackgroundPointer != pointer) {
                    state.libraryBackgroundPointer = pointer
                    state.reskinBackgroundPointer = null
                    affectedStates += state.id
                }
            }
        }
        if (background != null) {
            for (state in targets) {
                val details = roomDetails.states.singleOrNull { it.id == state.id }
                    ?: return failure("state_unreadable", "Inspect the selected state again.")
                if (state.libraryBackgroundEdits != null)
                    return failure("custom_background", "Use the background editor to review the existing custom edits.")
                if (details.tileset != background.tileset)
                    return failure("tileset_mismatch", "Match donor tileset ${background.tileset} before reusing its background.")
                val old = details.backgroundPointer ?: return failure("state_unreadable", "Missing background pointer.")
                if (old == background.pointer) continue
                state.libraryBackgroundPointer = background.pointer
                state.reskinBackgroundPointer = null
                affectedStates += state.id
                backgroundChanges += "${state.id} · ${formatWord(old)} → ${formatWord(background.pointer)}"
            }
        }
        // Legacy per-state operations replay last. Edit those states independently to keep that order.
        val individual = if (regions == null) emptySet() else targets.filter { state ->
            state.operations.any { it.edits.isNotEmpty() }
        }.mapTo(hashSetOf()) { it.resources.level }
        val layouts = if (background != null) emptyList() else targets.groupBy { state ->
            state.resources.level to state.id.takeIf { state.resources.level in individual }
        }.values
        if (regions != null && regions.writes * layouts.size > 65536)
            return failure("invalid_region", "Split the request. This exceeds 65,536 block-layer writes across the selected layouts.")
        val doorCount = if (regions != null) editorState.resolveRoomDoors(roomId, currentParser).size else 0
        for (resourceStates in layouts) {
            val representative = resourceStates.first()
            val resourceId = representative.resources.level
            val data = runCatching {
                editorState.effectiveLevelDataForAi(staged, representative, currentParser)
            }.getOrNull() ?: return failure(
                "layout_unreadable",
                "Could not read layout resource '$resourceId' for state ${representative.id}.",
            )
            val hasLayer2 = embeddedLayer2StartOffset(data, widthBlocks * heightBlocks) != null
            val edits = mutableListOf<TileEdit>()
            val requestedEdits = if (regions == null) parsedEdits.edits else try {
                // Apply a follow-up to the proposed state. Record only the net delta from the live project,
                // so ten revisions still produce one operation per affected layout.
                val input = if (previous == null) data else requireNotNull(editorState.effectiveLevelDataForAi(
                    previous, previous.states.single { it.id == representative.id }, currentParser,
                ))
                val output = regions.render(input, doorCount)
                if (!input.contentEquals(output)) changedDraft = true
                editorState.buildLevelDataDiff(data, output, widthBlocks, heightBlocks).map { edit ->
                    RequestedRoomTileEdit(edit.blockX, edit.blockY, edit.layer, edit.newBlockWord,
                        null, null, edit.newBts, null, null)
                }
            } catch (error: Exception) {
                return failure("invalid_region", error.message ?: "Could not apply the region.")
            }
            for (request in requestedEdits) {
                if (request.x !in 0 until widthBlocks || request.y !in 0 until heightBlocks) {
                    return failure(
                        "tile_out_of_bounds",
                        "Tile (${request.x},${request.y}) is outside ${roomDetails.name}'s ${widthBlocks}x${heightBlocks} block bounds.",
                    )
                }
                if (request.layer == TILE_EDIT_LAYER_2 && !hasLayer2) {
                    return failure("layer2_unavailable", "${roomDetails.name} state ${representative.id} has no embedded Layer 2 layout.")
                }
                val oldWord = levelWord(data, request.x, request.y, request.layer, widthBlocks, heightBlocks)
                    ?: return failure("layout_unreadable", "Could not read tile (${request.x},${request.y}) on layer ${request.layer}.")
                val oldBts = if (request.layer == TILE_EDIT_LAYER_1) {
                    levelBts(data, request.x, request.y, widthBlocks) ?: return failure("layout_unreadable", "Could not read BTS at (${request.x},${request.y}).")
                } else 0
                var newWord = request.blockWord ?: oldWord
                if (request.blockWord == null) {
                    request.metatileId?.let { newWord = (newWord and 0xFC00) or it }
                    request.hFlip?.let { newWord = if (it) newWord or 0x0400 else newWord and 0x0400.inv() }
                    request.vFlip?.let { newWord = if (it) newWord or 0x0800 else newWord and 0x0800.inv() }
                    request.blockType?.let { newWord = (newWord and 0x0FFF) or (it shl 12) }
                }
                val newBts = request.bts ?: oldBts
                if (newWord == oldWord && newBts == oldBts) continue
                edits += TileEdit(request.x, request.y, oldWord, newWord, oldBts, newBts, request.layer)
                changedBlockCount++
                resourceStates.forEach { state ->
                    affectedStates += state.id
                    if (changePreview.size < 40) {
                        changePreview += SmeditRoomTileChangePlan(
                            stateId = state.id,
                            layoutResourceId = resourceId,
                            x = request.x,
                            y = request.y,
                            layer = request.layer,
                            beforeWordHex = formatWord(oldWord),
                            afterWordHex = formatWord(newWord),
                            beforeBtsHex = oldBts.takeIf { request.layer == TILE_EDIT_LAYER_1 }?.let(::formatByte),
                            afterBtsHex = newBts.takeIf { request.layer == TILE_EDIT_LAYER_1 }?.let(::formatByte),
                        )
                    }
                }
            }
            if (edits.isNotEmpty()) {
                val operation = EditOperation("AI edit ${edits.size} room tile(s)", edits)
                if (resourceId in individual)
                    representative.operations.add(operation)
                else staged.levelResourceOperations.getOrPut(resourceId, ::mutableListOf).add(operation)
            }
        }
        if (prior != null && !changedDraft) return failure("no_changes", "The draft already contains these tiles.")
        if (changedBlockCount > 65536) return failure("invalid_region", "The combined draft exceeds 65,536 block-layer edits.")
        if (affectedStates.isEmpty()) return failure("no_changes", "The selected states already have the requested values.")
        // A revision can revert the last tile edit but keep the proposed library background.
        if (changedBlockCount == 0) undoFork?.invoke()

        val before = RoomModelSnapshot(roomId, live?.let(::snapshotRoomForResize))
        val after = RoomModelSnapshot(roomId, staged)
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = SET_ROOM_TILES,
            title = if (background == null) "Edit room tiles in ${roomDetails.name}" else "Reuse library background in ${roomDetails.name}",
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 1,
            affectedStateCount = affectedStates.size,
            affectedRoomPreview = listOf("${roomDetails.name} (${formatRoomId(roomId)})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = buildList {
                if (forkedStateIds.isNotEmpty()) {
                    add("Forks the shared layout for ${forkedStateIds.joinToString()} so other states remain unchanged.")
                }
                if (background != null) {
                    add("Reuse the library background from $library. Preserve existing motion and embedded Layer 2.")
                    addAll(backgroundChanges)
                }
                prior?.background?.source?.let { source ->
                    add("Retains the library background from ${source.state} in ${formatRoomId(source.room)}.")
                }
                if (prior != null) add("Counts include earlier edits. Regions describe the latest revision.")
                if (regions != null) {
                    add("$changedBlockCount block-layer changes across distinct layouts. Coordinates count from zero.")
                    addAll(regions.summary)
                    if (regions.sources.isNotEmpty()) add("Copies block indices. Different tilesets can render differently. Doors and objects are separate.")
                }
                if (changePreview.size < changedBlockCount) add("The text list samples the first changes.")
            },
            kind = SmeditMutationPlanKind.ROOM_TILES,
            roomTiles = SmeditRoomTilesMutationPlan(
                roomId = formatRoomId(roomId),
                roomName = roomDetails.name,
                stateScope = scope,
                stateIds = affectedStates.toList(),
                forkedStateIds = forkedStateIds,
                changes = changePreview,
            ),
        )
        stage(RoomContentPlan(presentation, project.projectId, before, after,
            romDigest(currentParser), (prior?.donors.orEmpty() + regions?.sources.orEmpty()).distinct(), background ?: prior?.background))
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", if (prior == null) SET_ROOM_TILES else SmeditToolRegistry.EDIT_DRAFT_REGIONS)
                put("room_id", formatRoomId(roomId))
                put("affected_state_count", affectedStates.size)
                put("changed_block_count", changedBlockCount)
                put("message", "The exact room-tile changes are waiting for user approval. No project data has changed.")
            }, isError = false),
            plan = presentation,
        )
    }

    private fun planRoomRestore(arguments: JsonObject): SmeditMutationPlanningResult {
        if (arguments.keys.any { it != "room_id" && it != "content" }) {
            return failure("invalid_arguments", "Room reset takes only room_id and content, and targets every state.")
        }
        val roomId = arguments.string("room_id")?.let(::parseRoomId)
            ?: return failure("invalid_room_id", "room_id must be a 16-bit hexadecimal room id.")
        val content = arguments.string("content")?.takeIf { it in setOf("tiles", "items", "tiles_and_items") }
            ?: return failure("invalid_arguments", "content must be tiles, items, or tiles_and_items.")
        val description = if (content == "tiles_and_items") "tiles and items" else content
        val restoreTiles = content != "items"
        val restoreItems = content != "tiles"
        val summary = workspace.workspaceSummary()
        val source = parser()?.takeIf { summary.projectLoaded }
            ?: return failure("workspace_unavailable", "Open a project or editable ROM before restoring a room.")
        if (summary.readOnly) return failure("workspace_read_only", "The current workspace is read-only.")
        val details = workspace.room(roomId)
            ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
        val project = editorState.project
        val before = modelSnapshot(roomId)
        val saved = before.room
        val sourceStates = source.parseRoomStatesWithData(roomId)
        val sourceOwnsLayout = (saved?.asmLayoutSourceVersion ?: 0) != 0
        val sourceOwnsItems = (saved?.asmPlmSourceVersion ?: 0) != 0 ||
            sourceStates.any { editorState.asmPlmSourceBridge?.isLinked(it.plmSetPtr) == true }
        if ((restoreTiles && sourceOwnsLayout) || (restoreItems && sourceOwnsItems)) {
            return failure("asm_source_unsupported", "The requested room data is owned by ASM source. Use the room's source editor to restore it.")
        }
        if (saved == null) return failure("no_changes", "${details.name} has no saved room overrides to restore.")
        val originalStates = try {
            RoomEdits(roomId).ensureStateManifest(source)
        } catch (problem: Exception) {
            return failure("state_graph_unreadable", problem.message ?: "Could not read the room's original states.")
        }
        val current = if (saved.states.isEmpty()) saved.copy(states = originalStates.toMutableList()) else saved
        val restored = snapshotRoomForResize(current)

        // Stored edits can still reference a pickup from a disabled patch.
        val customPickupNames = project.patches.flatMap { it.customItems }.flatMap { item ->
            listOfNotNull(item.visiblePlmId, item.chozoPlmId, item.hiddenPlmId).map { it to item.name }
        }.toMap()
        val hasLongBeamPatch = project.patches.any { it.id == LongBeamPatch.PATCH_ID }
        fun isPickup(plmId: Int): Boolean = RomParser.isItemPlm(plmId) || plmId in customPickupNames ||
            (hasLongBeamPatch && LongBeamPatch.slotForPlm(plmId) != null)

        editorState.stripRoomContentEdits(restored, restoreTiles, if (restoreItems) ::isPickup else null)
        for (state in restored.states) {
            val sourceState = state.baseSourceStateIndex()?.let(originalStates::getOrNull)
                ?: return failure("state_graph_unreadable", "State ${state.id} has no readable original room state.")
            if (restoreTiles) {
                state.resources = state.resources.copy(level = sourceState.resources.level)
                state.levelResourceChanged = false
            }
        }
        if (current == restored) return failure("no_changes", "${details.name} already has its original $description.")

        val width = details.widthScreens * 16
        val height = details.heightScreens * 16
        val preview = try {
            current.effectiveStates.map { state ->
                val after = restored.states.single { it.id == state.id }
                val changedBlocks = if (restoreTiles) {
                    val oldData = requireNotNull(editorState.effectiveLevelDataForAi(current, state, source))
                    val newData = requireNotNull(editorState.effectiveLevelDataForAi(restored, after, source))
                    fun hasLayer2(data: ByteArray) = embeddedLayer2StartOffset(data, width * height) != null
                    val addedOrRemovedLayer = if (hasLayer2(oldData) != hasLayer2(newData)) width * height else 0
                    editorState.buildLevelDataDiff(oldData, newData, width, height).size + addedOrRemovedLayer
                } else 0
                val originalItems = if (restoreItems) {
                    val sourceState = sourceStates[requireNotNull(state.baseSourceStateIndex())]
                    source.parsePlmSet(sourceState.plmSetPtr).filter { isPickup(it.id) }
                } else emptyList()
                val changedItems = if (restoreItems) {
                    val changes = (current.plmChanges + state.plmChanges).filter { isPickup(it.plmId) }
                    editorState.applyPlmChanges(originalItems, changes)
                } else emptyList()
                fun changesBetween(from: List<RomParser.PlmEntry>, to: List<RomParser.PlmEntry>): List<SmeditPlacedItem> {
                    val remaining = to.toMutableList()
                    return from.filterNot(remaining::remove).map { entry ->
                        SmeditPlacedItem(
                            name = editorState.customItemNameForPlm(entry.id) ?: customPickupNames[entry.id]
                                ?: LongBeamPatch.slotForPlm(entry.id)?.title ?: RomParser.plmDisplayName(entry.id, entry.param),
                            plmId = entry.id, plmIdHex = formatWord(entry.id), x = entry.x, y = entry.y,
                            parameter = entry.param, parameterHex = formatWord(entry.param),
                        )
                    }
                }
                SmeditRoomRestoreState(
                    stateId = state.id,
                    condition = state.effectiveCondition.displaySummary(details.areaIndex),
                    changedBlocks = changedBlocks,
                    itemsRemoved = changesBetween(changedItems, originalItems),
                    itemsRestored = changesBetween(originalItems, changedItems),
                )
            }
        } catch (problem: Exception) {
            return failure("room_restore_unreadable", "Could not compare ${details.name} with the source ROM. ${problem.message.orEmpty()}")
        }
        val presentation = SmeditMutationPlan(
            id = UUID.randomUUID().toString(),
            toolName = RESTORE_ROOM_DEFAULTS,
            title = "Restore original $description in ${details.name}",
            musicData = 0,
            musicTrack = 0,
            affectedRoomCount = 1,
            affectedStateCount = preview.size,
            affectedRoomPreview = listOf("${details.name} (${formatRoomId(roomId)})"),
            excludedRoomIds = emptyList(),
            excludedAreas = emptyList(),
            warnings = emptyList(),
            kind = SmeditMutationPlanKind.ROOM_RESTORE,
            roomRestore = SmeditRoomRestoreMutationPlan(formatRoomId(roomId), details.name, content, preview),
        )
        pending = RoomContentPlan(presentation, project.projectId, before, RoomModelSnapshot(roomId, restored), romDigest(source))
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", RESTORE_ROOM_DEFAULTS)
                put("room_id", formatRoomId(roomId))
                put("content", content)
                put("affected_state_count", preview.size)
                put("states", Json.encodeToJsonElement(preview))
                put("message", "The reset to the project's source ROM is waiting for user approval.")
            }, isError = false),
            plan = presentation,
        )
    }

    private fun nextAiLevelResourceId(room: RoomEdits): String {
        var ordinal = 1
        while (true) {
            val candidate = "level-ai-$ordinal"
            if (room.states.none { it.resources.level == candidate } && candidate !in room.levelResourceOperations) return candidate
            ordinal++
        }
    }

    private fun levelWord(data: ByteArray, x: Int, y: Int, layer: Int, width: Int, height: Int): Int? {
        if (x !in 0 until width || y !in 0 until height || data.size < 2) return null
        val index = y * width + x
        val offset = if (layer == TILE_EDIT_LAYER_1) 2 + index * 2
        else (embeddedLayer2StartOffset(data, width * height) ?: return null) + index * 2
        if (offset + 1 !in data.indices) return null
        return (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun levelBts(data: ByteArray, x: Int, y: Int, width: Int): Int? {
        if (x < 0 || y < 0 || x >= width || data.size < 2) return null
        val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        return data.getOrNull(2 + layer1Size + y * width + x)?.toInt()?.and(0xFF)
    }

    private fun planCloneMusicTrack(arguments: JsonObject): SmeditMutationPlanningResult {
        return try {
            val currentParser = musicParser()
                ?: return failure("workspace_unavailable", "Open a project or editable ROM before changing music.")
            val project = editorState.project
            val sourceId = arguments.string("source_track")?.trim()?.takeIf(String::isNotEmpty)
                ?: return failure("invalid_arguments", "source_track is required.")
            val source = MusicAiSupport.track(currentParser, project, sourceId)
                ?: return failure("music_track_not_found", "No music track uniquely matches '$sourceId'.")
            val name = arguments.string("name")?.trim()?.takeIf { it.length in 1..80 }
                ?: return failure("invalid_arguments", "name must contain 1 through 80 characters.")
            val bankMode = arguments.string("bank_mode")
                ?: return failure("invalid_arguments", "bank_mode is required.")
            if (bankMode !in setOf("same_bank", "independent_bank")) {
                return failure("invalid_arguments", "bank_mode must be same_bank or independent_bank.")
            }
            val requestedBankName = arguments.string("new_bank_name")?.trim()?.takeIf(String::isNotEmpty)
            if (bankMode == "same_bank" && requestedBankName != null) {
                return failure("invalid_arguments", "new_bank_name is only valid with independent_bank.")
            }
            if (requestedBankName != null && requestedBankName.length > 80) {
                return failure("invalid_arguments", "new_bank_name may contain at most 80 characters.")
            }
            val newBankName = if (bankMode == "independent_bank") {
                requestedBankName ?: "$name Bank".take(80)
            } else null
            val creation = MusicCreation.plan(
                parser = currentParser,
                input = project,
                name = name,
                palette = source.info.songSet,
                newBankName = newBankName,
                duplicate = source.info,
            )
            val targetId = MusicAiSupport.trackId(creation.track.songSet, creation.track.playIndex)
            val presentation = musicPresentation(
                toolName = CLONE_MUSIC_TRACK,
                title = "Clone ${source.info.name} as ${creation.track.name}",
                details = SmeditMusicMutationPlan(
                    operation = "clone",
                    sourceTrackId = MusicAiSupport.trackId(source.info.songSet, source.info.playIndex),
                    sourceTrackName = source.info.name,
                    targetTrackId = targetId,
                    targetTrackName = creation.track.name,
                    bankName = MusicCatalog.bankName(creation.after, creation.track.songSet),
                    beforeTempo = null,
                    afterTempo = source.song.tempo,
                    totalNotesAfter = source.song.channels.sumOf { it.notes.size },
                    projectTrackCreated = true,
                    independentBankCreated = creation.bankCreated,
                ),
                warnings = listOf(
                    if (creation.bankCreated) {
                        "The new track owns an independent copied sound bank. Later source-bank instrument/sample edits will not follow it."
                    } else {
                        "The new arrangement shares instruments and samples with bank ${MusicCatalog.bankName(project, source.info.songSet)}."
                    },
                ),
            )
            stageMusicPlan(presentation, creation.before, creation.after, footprint = creation.footprint)
        } catch (problem: Exception) {
            failure("music_plan_failed", problem.message ?: "The music clone could not be staged.")
        }
    }

    private fun planRenameMusicTrack(arguments: JsonObject): SmeditMutationPlanningResult {
        return try {
            if (!workspace.workspaceSummary().projectLoaded) {
                return failure("workspace_unavailable", "Open a project before renaming music.")
            }
            val project = editorState.project
            val requestedId = arguments.string("track")?.trim()?.takeIf(String::isNotEmpty)
                ?: return failure("invalid_arguments", "track is required.")
            val target = MusicAiSupport.resolveTrackInfo(project, requestedId)
                ?: return failure("music_track_not_found", "No music track uniquely matches '$requestedId'.")
            val targetKey = MusicAiSupport.trackId(target.songSet, target.playIndex)
            if (targetKey !in project.musicTracks) {
                return failure(
                    "music_track_not_project_owned",
                    "${target.name} is a native ROM track. Clone it into a project track before renaming it.",
                )
            }
            val requestedName = arguments.string("name")?.trim()
                ?: return failure("invalid_arguments", "name is required.")
            if (requestedName.isEmpty() || requestedName.length > 80) {
                return failure("invalid_arguments", "name must contain 1 through 80 characters.")
            }
            if (requestedName == target.name) {
                return failure("no_changes", "The track is already named $requestedName.")
            }

            val rename = MusicTrackRenaming.plan(project, target, requestedName)
            val currentArrangement = project.musicEdits[targetKey]
            val baseline = project.musicTracks.getValue(targetKey).baseline
            val presentation = musicPresentation(
                toolName = RENAME_MUSIC_TRACK,
                title = "Rename ${rename.previousName} to ${rename.track.name}",
                details = SmeditMusicMutationPlan(
                    operation = "rename",
                    sourceTrackName = rename.previousName,
                    targetTrackId = targetKey,
                    targetTrackName = rename.track.name,
                    bankName = MusicCatalog.bankName(rename.after, target.songSet),
                    afterTempo = currentArrangement?.tempo ?: baseline.tempo,
                    totalNotesAfter = (currentArrangement?.channels ?: baseline.channels).sumOf { it.notes.size },
                ),
                warnings = emptyList(),
            )
            stageMusicPlan(presentation, rename.before, rename.after)
        } catch (problem: IllegalArgumentException) {
            failure("invalid_arguments", problem.message ?: "The track name is invalid.")
        } catch (problem: Exception) {
            failure("music_plan_failed", problem.message ?: "The music rename could not be staged.")
        }
    }

    private fun planReplaceMusicTrack(arguments: JsonObject): SmeditMutationPlanningResult {
        return try {
            val currentParser = musicParser()
                ?: return failure("workspace_unavailable", "Open a project or editable ROM before changing music.")
            val project = editorState.project
            val sourceId = arguments.string("source_track")?.trim()?.takeIf(String::isNotEmpty)
                ?: return failure("invalid_arguments", "source_track is required.")
            val targetId = arguments.string("target_track")?.trim()?.takeIf(String::isNotEmpty)
                ?: return failure("invalid_arguments", "target_track is required.")
            val source = MusicAiSupport.track(currentParser, project, sourceId)
                ?: return failure("music_track_not_found", "No music track uniquely matches '$sourceId'.")
            val target = MusicAiSupport.track(currentParser, project, targetId)
                ?: return failure("music_track_not_found", "No music track uniquely matches '$targetId'.")
            val sourceKey = MusicAiSupport.trackId(source.info.songSet, source.info.playIndex)
            val targetKey = MusicAiSupport.trackId(target.info.songSet, target.info.playIndex)
            if (sourceKey == targetKey) return failure("no_changes", "Source and target are the same track.")
            if (source.info.songSet != target.info.songSet) {
                return failure(
                    "incompatible_sound_banks",
                    "Arrangement replacement currently requires the same song set. ${source.info.name} uses " +
                        "${MusicCatalog.bankName(project, source.info.songSet)}, while ${target.info.name} uses " +
                        "${MusicCatalog.bankName(project, target.info.songSet)}.",
                )
            }
            if (source.song == target.song) return failure("no_changes", "The target already has the source arrangement and tempo.")
            val before = MusicBankTransitions.snapshot(project)
            val after = MusicBankTransitions.snapshot(project)
            val copiedSong = MusicAiSupport.copySong(source.song).apply { title = target.info.name; isModified = true }
            val targetPayload = MusicEditConversion.copyNativePayload(project.musicEdits[targetKey]?.nativePayload)
            after.musicEdits[targetKey] = MusicEditConversion.toProjectEdit(target.info, copiedSong, targetPayload)
            val presentation = musicPresentation(
                toolName = REPLACE_MUSIC_TRACK,
                title = "Replace ${target.info.name} with ${source.info.name}",
                details = SmeditMusicMutationPlan(
                    operation = "replace",
                    sourceTrackId = sourceKey,
                    sourceTrackName = source.info.name,
                    targetTrackId = targetKey,
                    targetTrackName = target.info.name,
                    bankName = MusicCatalog.bankName(after, target.info.songSet),
                    beforeTempo = target.song.tempo,
                    afterTempo = copiedSong.tempo,
                    totalNotesAfter = copiedSong.channels.sumOf { it.notes.size },
                ),
                warnings = listOf("The target keeps its id and sound bank; its complete arrangement and control-command timeline are replaced."),
            )
            stageMusicPlan(presentation, before, after)
        } catch (problem: Exception) {
            failure("music_plan_failed", problem.message ?: "The music replacement could not be staged.")
        }
    }

    private data class PendingNoteAdd(val channel: Int, val note: NspcSequence.Note)

    private fun planEditMusicTrack(arguments: JsonObject): SmeditMutationPlanningResult {
        return try {
            val currentParser = musicParser()
                ?: return failure("workspace_unavailable", "Open a project or editable ROM before changing music.")
            val project = editorState.project
            val requestedId = arguments.string("track")?.trim()?.takeIf(String::isNotEmpty)
                ?: return failure("invalid_arguments", "track is required.")
            val target = MusicAiSupport.track(currentParser, project, requestedId)
                ?: return failure("music_track_not_found", "No music track uniquely matches '$requestedId'.")
            val targetKey = MusicAiSupport.trackId(target.info.songSet, target.info.playIndex)
            val expectedTempo = arguments.intIn("expected_tempo", 1, 255)
            if ("expected_tempo" in arguments && expectedTempo == null) {
                return failure("invalid_arguments", "expected_tempo must be an integer from 1 through 255.")
            }
            if (expectedTempo != null && expectedTempo != target.song.tempo) {
                return failure("stale_music_track", "The track tempo changed after inspection; inspect $targetKey again.")
            }
            val requestedTempo = arguments.intIn("tempo", 1, 255)
            if ("tempo" in arguments && requestedTempo == null) {
                return failure("invalid_arguments", "tempo must be an integer from 1 through 255.")
            }
            val requestedMasterVolume = arguments.intIn("master_volume", 0, 255)
            if ("master_volume" in arguments && requestedMasterVolume == null) {
                return failure("invalid_arguments", "master_volume must be an integer from 0 through 255.")
            }
            val rawOperations = arguments["note_operations"] ?: JsonArray(emptyList())
            val operations = rawOperations as? JsonArray
                ?: return failure("invalid_arguments", "note_operations must be an array.")
            if (operations.size > MAX_MUSIC_NOTE_OPERATIONS) {
                return failure("invalid_arguments", "note_operations may contain at most $MAX_MUSIC_NOTE_OPERATIONS entries. For whole voices use voice_edits with expected_track_revision.")
            }
            val voiceEdits = arguments["voice_edits"]
            if (voiceEdits != null) {
                val allowed = setOf("track", "expected_track_revision", "expected_tempo", "tempo", "master_volume", "voice_edits", "note_operations")
                require(operations.isEmpty() && arguments.keys.all { it in allowed }) {
                    "voice_edits always affect whole voices. Omit note operations, ranges and other filters."
                }
            }
            if ((voiceEdits != null || "expected_track_revision" in arguments) &&
                arguments.string("expected_track_revision") != target.revision(project)) {
                return failure("stale_music_track", "Read get_music_track for $targetKey again and copy its revision into expected_track_revision.")
            }
            if (requestedTempo == null && requestedMasterVolume == null && operations.isEmpty() && voiceEdits == null) {
                return failure("invalid_arguments", "Supply master_volume, tempo, voice_edits or note_operations.")
            }

            val updates = linkedMapOf<Pair<Int, Int>, NspcSequence.Note>()
            val deletes = linkedSetOf<Pair<Int, Int>>()
            val touchedNotes = linkedSetOf<Pair<Int, Int>>()
            val additions = mutableListOf<PendingNoteAdd>()
            var updatedCount = 0
            operations.forEachIndexed { operationIndex, element ->
                val operation = element as? JsonObject
                    ?: return failure("invalid_arguments", "note_operations[$operationIndex] must be an object.")
                val action = operation.string("operation")
                    ?: return failure("invalid_arguments", "note_operations[$operationIndex].operation is required.")
                val channel = operation.intIn("channel", 0, 7)
                    ?: return failure("invalid_arguments", "note_operations[$operationIndex].channel must be from 0 through 7.")
                if (action == "add") {
                    val tick = operation.intIn("tick", 0, MAX_MUSIC_TICK)
                        ?: return failure("invalid_arguments", "note_operations[$operationIndex].tick must be from 0 through $MAX_MUSIC_TICK.")
                    val duration = operation.intIn("duration", 1, MAX_MUSIC_TICK)
                        ?: return failure("invalid_arguments", "note_operations[$operationIndex].duration must be from 1 through $MAX_MUSIC_TICK.")
                    val noteValue = operation.intIn("note_value", NspcSequence.NOTE_MIN, NspcSequence.NOTE_MAX)
                        ?: return failure("invalid_arguments", "note_operations[$operationIndex].note_value must be from 128 through 199.")
                    if (tick + duration > MAX_MUSIC_TICK) {
                        return failure("invalid_arguments", "note_operations[$operationIndex] ends after tick $MAX_MUSIC_TICK.")
                    }
                    val velocity = operation.optionalMusicInt("velocity", 0, 15, 15)
                        ?: return failure("invalid_arguments", "note_operations[$operationIndex].velocity must be from 0 through 15.")
                    val quantize = operation.optionalMusicInt("quantize", 0, 7, 7)
                        ?: return failure("invalid_arguments", "note_operations[$operationIndex].quantize must be from 0 through 7.")
                    val instrument = operation.optionalMusicInt("instrument", 0, 41, 0)
                        ?: return failure("invalid_arguments", "note_operations[$operationIndex].instrument must be from 0 through 41.")
                    additions += PendingNoteAdd(channel, NspcSequence.Note(tick, duration, noteValue, velocity, quantize, instrument))
                    return@forEachIndexed
                }
                if (action !in setOf("update", "delete")) {
                    return failure("invalid_arguments", "note_operations[$operationIndex].operation must be add, update, or delete.")
                }
                val noteIndex = operation.intIn("note_index", 0, 9999)
                    ?: return failure("invalid_arguments", "note_operations[$operationIndex].note_index is required for $action.")
                val expectedTick = operation.intIn("expected_tick", 0, MAX_MUSIC_TICK)
                    ?: return failure("invalid_arguments", "note_operations[$operationIndex].expected_tick is required for $action.")
                val expectedPitch = operation.intIn("expected_note_value", NspcSequence.NOTE_MIN, NspcSequence.NOTE_MAX)
                    ?: return failure("invalid_arguments", "note_operations[$operationIndex].expected_note_value is required for $action.")
                val sourceNote = target.song.channels[channel].notes.getOrNull(noteIndex)
                    ?: return failure("stale_music_note", "Channel $channel note $noteIndex no longer exists; inspect $targetKey again.")
                if (sourceNote.tick != expectedTick || sourceNote.noteValue != expectedPitch) {
                    return failure("stale_music_note", "Channel $channel note $noteIndex changed after inspection; inspect $targetKey again.")
                }
                val ref = channel to noteIndex
                if (!touchedNotes.add(ref)) {
                    return failure("invalid_arguments", "Channel $channel note $noteIndex is targeted more than once.")
                }
                if (action == "delete") {
                    deletes += ref
                    return@forEachIndexed
                }
                val changedFields = listOf("tick", "duration", "note_value", "velocity", "quantize", "instrument")
                    .filter(operation::containsKey)
                if (changedFields.isEmpty()) {
                    return failure("invalid_arguments", "note_operations[$operationIndex] update has no fields to change.")
                }
                fun requested(name: String, current: Int, minimum: Int, maximum: Int): Int {
                    if (name !in operation) return current
                    return operation.intIn(name, minimum, maximum)
                        ?: throw IllegalArgumentException("note_operations[$operationIndex].$name must be from $minimum through $maximum.")
                }
                val replacement = NspcSequence.Note(
                    tick = requested("tick", sourceNote.tick, 0, MAX_MUSIC_TICK),
                    duration = requested("duration", sourceNote.duration, 1, MAX_MUSIC_TICK),
                    noteValue = requested("note_value", sourceNote.noteValue, NspcSequence.NOTE_MIN, NspcSequence.NOTE_MAX),
                    velocity = requested("velocity", sourceNote.velocity, 0, 15),
                    quantize = requested("quantize", sourceNote.quantize, 0, 7),
                    instrument = requested("instrument", sourceNote.instrument, 0, 41),
                )
                if (replacement.tick + replacement.duration > MAX_MUSIC_TICK) {
                    return failure("invalid_arguments", "note_operations[$operationIndex] ends after tick $MAX_MUSIC_TICK.")
                }
                if (replacement != sourceNote) {
                    updates[ref] = replacement
                    updatedCount++
                }
            }

            val editedSong = MusicAiSupport.copySong(target.song).apply {
                tempo = requestedTempo ?: tempo
                title = target.info.name
                isModified = true
            }
            val voices = if (voiceEdits == null) VoiceEditResult() else {
                val instruments by lazy {
                    NspcRenderer.readInstrumentTable(MusicBankResolver.sourceRam(currentParser, project, target.info.songSet))
                }
                editMusicVoices(editedSong, voiceEdits) { index ->
                    instruments.any { it.index == index && InstrumentDescriptions.playable(it) }
                }
            }
            if (requestedTempo != null) {
                editedSong.channels.forEach { channel ->
                    channel.commands.filter { it.command == 0xE7 && it.tick == 0 }.forEach { command ->
                        command.params = intArrayOf(requestedTempo)
                    }
                }
            }
            if (operations.isNotEmpty()) {
                editedSong.channels.indices.forEach { channel ->
                    val notes = editedSong.channels[channel].notes
                    val updatedNotes = notes.mapIndexedNotNull { noteIndex, note ->
                        val ref = channel to noteIndex
                        if (ref in deletes) null else updates[ref] ?: note
                    }
                    notes.clear()
                    notes += updatedNotes
                    notes += additions.filter { it.channel == channel }.map(PendingNoteAdd::note)
                    notes.sortWith(compareBy<NspcSequence.Note> { it.tick }.thenBy { it.noteValue })
                }
            }
            val beforeMasterVolume = requestedMasterVolume?.let { MusicExpression.startingMasterVolumeLevels(target.song) }.orEmpty()
            val newMasterVolume = requestedMasterVolume?.takeUnless { beforeMasterVolume == listOf(it) }
            if (newMasterVolume != null) MusicExpression.setStartingMasterVolume(editedSong, newMasterVolume)
            if (editedSong == target.song) return failure("no_changes", "The requested edits already match the track.")
            val before = MusicBankTransitions.snapshot(project)
            val after = MusicBankTransitions.snapshot(project)
            val payload = MusicEditConversion.copyNativePayload(project.musicEdits[targetKey]?.nativePayload)
            after.musicEdits[targetKey] = MusicEditConversion.toProjectEdit(target.info, editedSong, payload)
            val presentation = musicPresentation(
                toolName = EDIT_MUSIC_TRACK,
                title = "Edit ${target.info.name}",
                details = SmeditMusicMutationPlan(
                    operation = "edit",
                    targetTrackId = targetKey,
                    targetTrackName = target.info.name,
                    bankName = MusicCatalog.bankName(after, target.info.songSet),
                    beforeTempo = target.song.tempo,
                    afterTempo = editedSong.tempo,
                    addedNotes = additions.size,
                    updatedNotes = updatedCount + voices.updated,
                    deletedNotes = deletes.size + voices.deleted,
                    voiceChanges = voices.descriptions,
                    totalNotesAfter = editedSong.channels.sumOf { it.notes.size },
                    beforeMasterVolumeLevels = beforeMasterVolume,
                    afterMasterVolume = newMasterVolume,
                ),
                warnings = if (newMasterVolume != null && MusicExpression.hasMasterVolumeAutomation(editedSong)) {
                    listOf("Existing master-volume fades or later events can change the level during playback.")
                } else emptyList(),
            )
            stageMusicPlan(presentation, before, after)
        } catch (problem: IllegalArgumentException) {
            failure("invalid_arguments", problem.message ?: "The track edit arguments are invalid.")
        } catch (problem: Exception) {
            failure("music_plan_failed", problem.message ?: "The music edit could not be staged.")
        }
    }

    private val presetLibrary = (workspace as? DesktopSmeditWorkspaceAccess)?.presetLibrary ?: SoundPresetLibrary()

    private fun planSound(tool: String, args: JsonObject): SmeditMutationPlanningResult {
        return try {
            val rom = musicParser() ?: return failure("workspace_unavailable", "Open an editable ROM or project first.")
            val project = editorState.project
            val track = args.string("track")?.let { MusicAiSupport.track(rom, project, it) }
                ?: return failure("music_track_not_found", "Choose a track from list_music_tracks.")
            val index = args.intIn("instrument", 0, 41) ?: return failure("invalid_arguments", "Choose instrument 0–41.")
            val bank = AiSoundBank(rom, project, track)
            val details = bank.details
            if (args.string("expected_bank_revision") != details.revision) {
                return failure("stale_music_bank", "Run inspect_music_bank again and copy its revision.")
            }
            if (details.sharedBank && args.optionalBoolean("acknowledge_shared_bank") != true) {
                return failure("shared_bank_acknowledgement_required",
                    "This affects ${details.tracks.values.joinToString()}. Acknowledge the shared bank or clone with independent_bank first.")
            }
            val current = bank.overview.instruments.singleOrNull { it.index == index }
                ?: return failure("instrument_not_found", "Instrument #$index is unavailable.")
            if (InstrumentDescriptions.empty(current) && index !in details.emptyInstruments) {
                return failure("reserved_instrument", "Sound #$index is reserved or its usage cannot be verified. Choose a verified empty slot.")
            }
            val generated = tool == CREATE_MUSIC_SAMPLE
            val source = if (generated) bank.generate(args, index) else {
                val preset = presetLibrary.load().presets.singleOrNull { it.id == args.string("preset_id") }
                if (preset == null || preset.revision() != args.string("expected_preset_revision")) {
                    return failure("stale_sound_preset", "The preset is missing or changed. Refresh list_sound_presets.")
                }
                preset
            }
            val replace = if ("replace_sample" in args) args.intIn("replace_sample", 40, 63)
                ?: return failure("invalid_arguments", "Choose a project sample number from 40 through 63.") else null
            val destination = if (replace == null) bank else bank.replacing(replace, index)
            val capacity = destination.overview
            val fit = destination.fit(source)
            val compact = if (fit == "too_large" && !generated) CompactSoundPreset.size(source, capacity.largestGap, capacity.preferredGap) else null
            val releaseHint = if (replace == null && details.projectSamples.any { it.instruments == listOf(index) })
                " To replace this sound's private project sample, check list_sound_presets with replace_sample=${current.srcn}." else ""
            if (fit == "no_sample_slot") {
                return failure("sample_directory_full", "No free sample directory entry. Reuse a recording or remove an unused project sample in Sound bank.$releaseHint")
            }
            if (fit == "too_large" && (compact == null || args.optionalBoolean("compact") != true)) {
                val hint = if (compact != null) "An optional lossy copy needs ${compact.bytes} B. Use compact=true to preview it."
                    else "Reuse a bank sample or generate a shorter waveform."
                return failure("sample_too_large", "${source.name} needs ${source.byteCount} B. Largest gap ${capacity.largestGap} B of ${capacity.freeBytes} B free. $hint$releaseHint")
            }
            val preset = compact?.let { CompactSoundPreset.resample(source, it) } ?: source
            val application = SoundPresets.plan(rom, destination.target(index), preset)
            val before = MusicBankTransitions.snapshot(project)
            val after = MusicBankTransitions.snapshot(project)
            val updated = application.bank
            if (updated.samples.isEmpty() && updated.instruments.isEmpty()) after.musicInstrumentBanks.remove(bank.key)
            else after.musicInstrumentBanks[bank.key] = updated
            val nameKey = MusicTrackEdit.key(bank.set, index)
            val oldName = before.musicInstrumentNames[nameKey]
            if (generated) after.musicInstrumentNames[nameKey] = preset.name
            val newName = after.musicInstrumentNames[nameKey]
            if (MusicCreation.sameMusic(before, after)) return failure("no_changes", "Sound #$index already matches.")
            val nextRam = MusicBankResolver.sourceRam(rom, after, bank.set)
            val next = NspcRenderer.readInstrumentTable(nextRam).single { it.index == index }
            val count = details.noteCounts[index] ?: 0
            val changes = buildList {
                add(if (generated) "Generated ${args.string("waveform")} · ${preset.name}" else "Preset · ${source.name}")
                if (replace != null) {
                    val removed = details.projectSamples.single { it.source == replace }
                    add("Removes project sample #$replace · ${removed.name} · −${removed.bytes} B")
                }
                add(when {
                    preset.noiseSource != null -> "DSP noise · no recording required"
                    application.reused -> "Reuses sample #${next.srcn} · no extra memory"
                    else -> "Sample #${next.srcn} · +${application.addedBytes} B · ${application.remainingBytes} B free · largest gap ${application.largestGapBytes} B"
                })
                add("Used by $count notes in ${track.info.name}")
                addAll(describeInstrumentChanges(current, next, oldName, newName))
            }
            val warning = buildList {
                if (compact != null) add("Lossy copy · ${source.byteCount} → ${preset.byteCount} B. Resampling can change tone. The library original stays intact.")
                bank.pitchWarning(index, preset)?.let { add(it) }
                if (application.usesEffectSpace) add(MusicSamplePlacement.EFFECT_WARNING)
                if (details.sharedBank) add("Every track in this bank uses the same sound table.")
                if (count == 0) add("This track has no notes assigned to #$index. Preview the sound separately, then assign notes after approval.")
                add("Bank sound changes can affect game sound effects.")
            }
            val presentation = musicPresentation(tool, "Use ${preset.name} on sound #$index",
                SmeditMusicMutationPlan("instrument_edit", targetTrackId = bank.id, targetTrackName = track.info.name,
                    bankName = details.bankName, afterTempo = track.song.tempo, totalNotesAfter = track.song.channels.sumOf { it.notes.size },
                    affectedTrackNames = details.tracks.values.toList(),
                    instrumentChanges = listOf(SmeditMusicInstrumentMutationChange(index, oldName, newName,
                        InstrumentDescriptions.detail(current, emptyMap()), InstrumentDescriptions.detail(next, emptyMap()), changes))),
                warning)
            stageMusicPlan(presentation, before, after, source.takeUnless { generated })
        } catch (problem: IllegalArgumentException) {
            failure("invalid_arguments", problem.message ?: "Invalid sample settings.")
        } catch (problem: Exception) {
            failure("music_plan_failed", problem.message ?: "The sound could not be staged.")
        }
    }

    private fun planEditMusicInstruments(arguments: JsonObject): SmeditMutationPlanningResult {
        return try {
            val currentParser = musicParser()
                ?: return failure("workspace_unavailable", "Open a project or editable ROM before changing instruments.")
            val project = editorState.project
            val requestedId = arguments.string("track")?.trim()?.takeIf(String::isNotEmpty)
                ?: return failure("invalid_arguments", "track is required.")
            val target = MusicAiSupport.track(currentParser, project, requestedId)
                ?: return failure("music_track_not_found", "No music track uniquely matches '$requestedId'.")
            val targetKey = MusicAiSupport.trackId(target.info.songSet, target.info.playIndex)
            val songSet = target.info.songSet
            val bankKey = MusicInstrumentBanks.key(songSet)
            val rawEdits = arguments["instrument_edits"] as? JsonArray
                ?: return failure("invalid_arguments", "instrument_edits must be an array.")
            if (rawEdits.isEmpty() || rawEdits.size > 42) {
                return failure("invalid_arguments", "instrument_edits must contain 1 through 42 entries.")
            }
            val parsedEdits = rawEdits.mapIndexed { editIndex, value ->
                value as? JsonObject
                    ?: return failure("invalid_arguments", "instrument_edits[$editIndex] must be an object.")
            }
            val indices = parsedEdits.mapIndexed { editIndex, edit ->
                edit.intIn("index", 0, 41)
                    ?: return failure("invalid_arguments", "instrument_edits[$editIndex].index must be from 0 through 41.")
            }
            if (indices.distinct().size != indices.size) {
                return failure("invalid_arguments", "instrument_edits must target unique instrument indices.")
            }

            val bankTracks = MusicAiSupport.tracks(currentParser, project).filter { it.info.songSet == songSet }
            val sharedBank = bankTracks.size > 1
            val acknowledged = arguments.optionalBoolean("acknowledge_shared_bank")
                ?: if ("acknowledge_shared_bank" in arguments) {
                    return failure("invalid_arguments", "acknowledge_shared_bank must be true or false.")
                } else false
            if (sharedBank && !acknowledged) {
                return failure(
                    "shared_bank_acknowledgement_required",
                    "Bank $bankKey is shared by ${bankTracks.size} tracks (${bankTracks.joinToString { it.info.name }}). " +
                        "Inspect get_music_instruments and set acknowledge_shared_bank=true to stage a bank-wide edit.",
                )
            }

            val sourceRam = MusicBankResolver.sourceRam(currentParser, project, songSet, includeOverrides = false)
            val effectiveRam = MusicBankResolver.sourceRam(currentParser, project, songSet)
            val baselineEntries = NspcRenderer.readInstrumentTable(sourceRam)
            val effectiveEntries = NspcRenderer.readInstrumentTable(effectiveRam)
            val availableSamples = MusicSampleCatalog.read(effectiveRam)
            val availableSampleIds = availableSamples.filterNot { it.isNoise }.mapTo(mutableSetOf()) { it.srcn }
            val sampleNames = availableSamples.associate { it.srcn to it.title }
            val before = MusicBankTransitions.snapshot(project)
            val after = MusicBankTransitions.snapshot(project)
            val originalBank = after.musicInstrumentBanks[bankKey]
            val instrumentOverrides = originalBank?.instruments?.toMutableMap() ?: mutableMapOf()
            val presentationChanges = mutableListOf<SmeditMusicInstrumentMutationChange>()
            val normalizationWarnings = mutableListOf<String>()

            parsedEdits.forEachIndexed { editIndex, edit ->
                val index = indices[editIndex]
                val current = effectiveEntries.getOrNull(index)
                    ?: return failure("instrument_not_found", "Instrument slot $index is unavailable in bank $bankKey.")
                val baseline = baselineEntries.getOrNull(index)
                    ?: return failure("instrument_not_found", "Native instrument slot $index is unavailable in bank $bankKey.")
                fun expected(name: String, maximum: Int): Int = edit.intIn(name, 0, maximum)
                    ?: throw IllegalArgumentException("instrument_edits[$editIndex].$name is required and must be from 0 through $maximum.")
                val expectedSrcn = expected("expected_srcn", 255)
                val expectedAdsr1 = expected("expected_adsr1", 255)
                val expectedAdsr2 = expected("expected_adsr2", 255)
                val expectedGain = expected("expected_gain", 255)
                val expectedPitch = expected("expected_native_pitch", 65535)
                val expectedName = edit.string("expected_name")
                    ?: return failure("invalid_arguments", "instrument_edits[$editIndex].expected_name is required; use an empty string for no custom name.")
                val currentName = project.musicInstrumentNames[MusicTrackEdit.key(songSet, index)]
                if (current.srcn != expectedSrcn || current.adsr1 != expectedAdsr1 ||
                    current.adsr2 != expectedAdsr2 || current.gain != expectedGain ||
                    current.nativePitch != expectedPitch || currentName.orEmpty() != expectedName
                ) {
                    return failure(
                        "stale_music_instrument",
                        "Instrument $index in bank $bankKey changed after inspection; call get_music_instruments again.",
                    )
                }

                val mutableFields = setOf(
                    "name", "source_type", "sample_source", "noise_rate", "envelope_mode", "attack_rate", "decay_rate",
                    "sustain_level", "sustain_rate", "gain_mode", "gain_value", "tuning_mode", "native_pitch",
                    "transpose_semitones", "fine_tune_cents",
                )
                if (edit.keys.none { it in mutableFields }) {
                    return failure("invalid_arguments", "instrument_edits[$editIndex] has no fields to change.")
                }

                var updated = current
                val sampleSource = edit.intIn("sample_source", 0, 63)
                if ("sample_source" in edit && sampleSource == null) {
                    return failure("invalid_arguments", "instrument_edits[$editIndex].sample_source must be from 0 through 63.")
                }
                val noiseRate = edit.intIn("noise_rate", 0, 31)
                if ("noise_rate" in edit && noiseRate == null) {
                    return failure("invalid_arguments", "instrument_edits[$editIndex].noise_rate must be from 0 through 31.")
                }
                val explicitSourceType = edit.string("source_type")
                if ("source_type" in edit && explicitSourceType !in setOf("sample", "noise")) {
                    return failure("invalid_arguments", "instrument_edits[$editIndex].source_type must be sample or noise.")
                }
                val hasSampleSource = "sample_source" in edit
                val hasNoiseRate = "noise_rate" in edit
                val selectedSourceType = explicitSourceType ?: when {
                    hasSampleSource && hasNoiseRate -> if (current.srcn >= 0x80) "noise" else "sample"
                    hasSampleSource -> "sample"
                    hasNoiseRate -> "noise"
                    else -> null
                }
                if (hasSampleSource && hasNoiseRate && explicitSourceType == null) {
                    normalizationWarnings +=
                        "Sound #$index supplied both source values without source_type; SMEDIT preserved its current " +
                            "${if (current.srcn >= 0x80) "noise" else "sample"} mode and ignored the other value."
                } else if (hasSampleSource && hasNoiseRate) {
                    normalizationWarnings +=
                        "Sound #$index supplied both source values; source_type=$explicitSourceType selected the " +
                            "$explicitSourceType value and SMEDIT ignored the other value."
                }
                when (selectedSourceType) {
                    "sample" -> {
                        val selected = sampleSource ?: current.srcn.takeIf { it < 0x80 }
                            ?: return failure(
                                "invalid_arguments",
                                "instrument_edits[$editIndex] must provide sample_source when switching a noise sound to source_type=sample.",
                            )
                        if (selected !in availableSampleIds) {
                            return failure("sample_source_unavailable", "Sample source $selected is not available in bank $bankKey.")
                        }
                        updated = updated.copy(srcn = selected)
                    }
                    "noise" -> {
                        val selected = noiseRate ?: current.srcn.takeIf { it >= 0x80 }?.and(31)
                            ?: return failure(
                                "invalid_arguments",
                                "instrument_edits[$editIndex] must provide noise_rate when switching a sample sound to source_type=noise.",
                            )
                        updated = updated.copy(srcn = 0x80 or selected)
                    }
                }

                edit.string("envelope_mode")?.let { mode ->
                    if (mode !in setOf("adsr", "gain")) {
                        return failure("invalid_arguments", "instrument_edits[$editIndex].envelope_mode must be adsr or gain.")
                    }
                    updated = NativeInstrumentSound.envelope(updated, mode == "adsr")
                }
                fun optionalValue(name: String, minimum: Int, maximum: Int): Int? {
                    if (name !in edit) return null
                    return edit.intIn(name, minimum, maximum)
                        ?: throw IllegalArgumentException("instrument_edits[$editIndex].$name must be from $minimum through $maximum.")
                }
                optionalValue("attack_rate", 0, 15)?.let { updated = NativeInstrumentSound.attack(updated, it) }
                optionalValue("decay_rate", 0, 7)?.let { updated = NativeInstrumentSound.decay(updated, it) }
                optionalValue("sustain_level", 0, 7)?.let { updated = NativeInstrumentSound.sustain(updated, it) }
                optionalValue("sustain_rate", 0, 31)?.let { updated = NativeInstrumentSound.fade(updated, it) }

                edit.string("gain_mode")?.let { rawMode ->
                    val mode = when (rawMode) {
                        "fixed" -> NativeInstrumentSound.GainMode.FIXED
                        "linear_fall" -> NativeInstrumentSound.GainMode.FALL
                        "exponential_fall" -> NativeInstrumentSound.GainMode.EXPONENTIAL_FALL
                        "linear_rise" -> NativeInstrumentSound.GainMode.RISE
                        "bent_rise" -> NativeInstrumentSound.GainMode.BENT_RISE
                        else -> return failure(
                            "invalid_arguments",
                            "instrument_edits[$editIndex].gain_mode is not a supported Gain mode.",
                        )
                    }
                    updated = NativeInstrumentSound.gainMode(updated, mode)
                }
                optionalValue("gain_value", 0, 127)?.let { value ->
                    val maximum = if (NativeInstrumentSound.gainMode(updated) == NativeInstrumentSound.GainMode.FIXED) 127 else 31
                    if (value > maximum) {
                        return failure(
                            "invalid_arguments",
                            "instrument_edits[$editIndex].gain_value must be from 0 through $maximum for the selected Gain mode.",
                        )
                    }
                    updated = NativeInstrumentSound.gainValue(updated, value)
                }

                val requestedNativePitch = optionalValue("native_pitch", 0, 65535)
                val requestedTranspose = optionalValue("transpose_semitones", -24, 24)
                val requestedFine = optionalValue("fine_tune_cents", -50, 50)
                val hasNativePitch = "native_pitch" in edit
                val hasRelativeTuning = "transpose_semitones" in edit || "fine_tune_cents" in edit
                val explicitTuningMode = edit.string("tuning_mode")
                if ("tuning_mode" in edit && explicitTuningMode !in setOf("source_relative", "native")) {
                    return failure(
                        "invalid_arguments",
                        "instrument_edits[$editIndex].tuning_mode must be source_relative or native.",
                    )
                }
                val selectedTuningMode = explicitTuningMode ?: when {
                    hasRelativeTuning -> "source_relative"
                    hasNativePitch -> "native"
                    else -> null
                }
                if (hasNativePitch && hasRelativeTuning) {
                    normalizationWarnings +=
                        "Sound #$index supplied both tuning representations; " +
                            "${if (explicitTuningMode == null) "source-relative tuning took precedence" else "tuning_mode=$explicitTuningMode selected $explicitTuningMode tuning"} " +
                            "and SMEDIT ignored the other representation."
                } else if (selectedTuningMode == "source_relative" && hasNativePitch) {
                    normalizationWarnings +=
                        "Sound #$index used source-relative tuning; SMEDIT ignored the redundant native_pitch value."
                } else if (selectedTuningMode == "native" && hasRelativeTuning) {
                    normalizationWarnings +=
                        "Sound #$index used native tuning; SMEDIT ignored the source-relative values."
                }
                when (selectedTuningMode) {
                    "native" -> requestedNativePitch?.let { nativePitch ->
                        updated = updated.copy(pitchAdj = packNativePitch(nativePitch))
                    }
                    "source_relative" -> if (hasRelativeTuning) {
                        if (updated.srcn >= 0x80) {
                            return failure("invalid_arguments", "Source-relative tuning is unavailable for noise instrument $index; set noise_rate instead.")
                        }
                        if (baseline.nativePitch == 0) {
                            return failure("tuning_reference_unavailable", "Instrument $index has no nonzero native tuning reference; set native_pitch directly.")
                        }
                        val currentCents = NativeInstrumentSound.tuningCents(current, baseline.nativePitch) ?: 0.0
                        val currentSemitones = (currentCents / 100.0).roundToInt()
                        val currentFine = (currentCents - currentSemitones * 100).roundToInt()
                        val semitones = requestedTranspose ?: currentSemitones
                        val fine = requestedFine ?: currentFine
                        updated = NativeInstrumentSound.tuning(updated, baseline.nativePitch, semitones * 100.0 + fine)
                    }
                }

                val newName = if ("name" in edit) {
                    val supplied = edit.string("name")
                        ?: return failure("invalid_arguments", "instrument_edits[$editIndex].name must be a string.")
                    val normalized = supplied.trim()
                    if (normalized.length > 64) {
                        return failure("invalid_arguments", "instrument_edits[$editIndex].name may contain at most 64 characters.")
                    }
                    normalized.takeIf(String::isNotEmpty)
                } else currentName

                if (sameInstrumentBytes(updated, baseline)) instrumentOverrides.remove(index)
                else instrumentOverrides[index] = MusicInstrumentEdit(
                    index = index,
                    tableAddr = baseline.tableAddr,
                    srcn = updated.srcn,
                    adsr1 = updated.adsr1,
                    adsr2 = updated.adsr2,
                    gain = updated.gain,
                    pitchAdj = updated.pitchAdj,
                )
                val nameKey = MusicTrackEdit.key(songSet, index)
                if (newName == null) after.musicInstrumentNames.remove(nameKey)
                else after.musicInstrumentNames[nameKey] = newName

                val changeLabels = describeInstrumentChanges(current, updated, currentName, newName)
                if (changeLabels.isNotEmpty()) {
                    presentationChanges += SmeditMusicInstrumentMutationChange(
                        index = index,
                        beforeName = currentName,
                        afterName = newName,
                        beforeDescription = InstrumentDescriptions.detail(current, sampleNames),
                        afterDescription = InstrumentDescriptions.detail(updated, sampleNames),
                        changes = changeLabels,
                    )
                }
            }
            val updatedBank = (originalBank ?: MusicInstrumentBankEdit()).copy(instruments = instrumentOverrides)
            if (updatedBank.instruments.isEmpty() && updatedBank.samples.isEmpty()) {
                after.musicInstrumentBanks.remove(bankKey)
            } else {
                after.musicInstrumentBanks[bankKey] = updatedBank
            }
            if (presentationChanges.isEmpty()) {
                return failure("no_changes", "The requested instrument values and names already match bank $bankKey.")
            }
            val warnings = buildList {
                addAll(normalizationWarnings)
                if (sharedBank) {
                    add(
                        "Bank $bankKey is shared by ${bankTracks.size} tracks: ${bankTracks.joinToString { it.info.name }}. " +
                            "The approved sound changes apply to every one of them.",
                    )
                }
                val common = presentationChanges.map { it.index }.filter { it < 24 }
                if (common.isNotEmpty()) {
                    add("Common instrument slot(s) ${common.joinToString()} may also be used by sound effects loaded with this bank.")
                }
                add("This plan edits the existing bank in place; it does not clone or isolate the bank.")
            }
            val presentation = musicPresentation(
                toolName = EDIT_MUSIC_INSTRUMENTS,
                title = "Edit ${target.info.name} sound bank",
                details = SmeditMusicMutationPlan(
                    operation = "instrument_edit",
                    targetTrackId = targetKey,
                    targetTrackName = target.info.name,
                    bankName = MusicCatalog.bankName(after, songSet),
                    afterTempo = target.song.tempo,
                    totalNotesAfter = target.song.channels.sumOf { it.notes.size },
                    instrumentChanges = presentationChanges,
                    affectedTrackNames = bankTracks.map { it.info.name },
                ),
                warnings = warnings,
            )
            stageMusicPlan(presentation, before, after)
        } catch (problem: IllegalArgumentException) {
            failure("invalid_arguments", problem.message ?: "The instrument edit arguments are invalid.")
        } catch (problem: Exception) {
            failure("music_plan_failed", problem.message ?: "The instrument edit could not be staged.")
        }
    }

    private fun packNativePitch(value: Int): Int = ((value and 0xFF) shl 8) or ((value ushr 8) and 0xFF)

    private fun sameInstrumentBytes(a: NspcRenderer.InstrumentEntry, b: NspcRenderer.InstrumentEntry): Boolean =
        a.srcn == b.srcn && a.adsr1 == b.adsr1 && a.adsr2 == b.adsr2 && a.gain == b.gain && a.pitchAdj == b.pitchAdj

    private fun describeInstrumentChanges(
        before: NspcRenderer.InstrumentEntry,
        after: NspcRenderer.InstrumentEntry,
        beforeName: String?,
        afterName: String?,
    ): List<String> = buildList {
        if (beforeName != afterName) add("Name: ${beforeName ?: "unnamed"} → ${afterName ?: "unnamed"}")
        if (before.srcn != after.srcn) add("Source: ${instrumentSource(before.srcn)} → ${instrumentSource(after.srcn)}")
        val beforeMode = if (NativeInstrumentSound.usesEnvelope(before)) "ADSR" else "Gain"
        val afterMode = if (NativeInstrumentSound.usesEnvelope(after)) "ADSR" else "Gain"
        if (beforeMode != afterMode) add("Envelope: $beforeMode → $afterMode")
        if (NativeInstrumentSound.attack(before) != NativeInstrumentSound.attack(after)) {
            add("Attack: ${NativeInstrumentSound.attack(before)} → ${NativeInstrumentSound.attack(after)}")
        }
        if (NativeInstrumentSound.decay(before) != NativeInstrumentSound.decay(after)) {
            add("Decay: ${NativeInstrumentSound.decay(before)} → ${NativeInstrumentSound.decay(after)}")
        }
        if (NativeInstrumentSound.sustain(before) != NativeInstrumentSound.sustain(after)) {
            add("Sustain level: ${NativeInstrumentSound.sustain(before)} → ${NativeInstrumentSound.sustain(after)}")
        }
        if (NativeInstrumentSound.fade(before) != NativeInstrumentSound.fade(after)) {
            add("Held fade: ${NativeInstrumentSound.fade(before)} → ${NativeInstrumentSound.fade(after)}")
        }
        if (NativeInstrumentSound.gainMode(before) != NativeInstrumentSound.gainMode(after)) {
            add("Gain mode: ${NativeInstrumentSound.gainMode(before).label} → ${NativeInstrumentSound.gainMode(after).label}")
        }
        if (NativeInstrumentSound.gainValue(before) != NativeInstrumentSound.gainValue(after)) {
            add("Gain value: ${NativeInstrumentSound.gainValue(before)} → ${NativeInstrumentSound.gainValue(after)}")
        }
        if (before.nativePitch != after.nativePitch) add("Native pitch: ${before.nativePitch} → ${after.nativePitch}")
    }

    private fun instrumentSource(srcn: Int): String =
        if (srcn >= 0x80) "Noise rate ${srcn and 31}" else "Sample $srcn"

    private fun musicParser(): RomParser? {
        if (!workspace.workspaceSummary().projectLoaded) return null
        return parser()
    }

    private fun musicPresentation(
        toolName: String,
        title: String,
        details: SmeditMusicMutationPlan,
        warnings: List<String>,
    ) = SmeditMutationPlan(
        id = UUID.randomUUID().toString(),
        toolName = toolName,
        title = title,
        musicData = details.targetTrackId.substringBefore(':').toIntOrNull(16) ?: 0,
        musicTrack = details.targetTrackId.substringAfter(':').toIntOrNull(16) ?: 0,
        affectedRoomCount = 0,
        affectedStateCount = 0,
        affectedRoomPreview = emptyList(),
        excludedRoomIds = emptyList(),
        excludedAreas = emptyList(),
        warnings = warnings,
        kind = SmeditMutationPlanKind.MUSIC,
        music = details,
    )

    private fun stageMusicPlan(
        draft: SmeditMutationPlan,
        before: SmEditProject,
        after: SmEditProject,
        preset: SoundPreset? = null,
        footprint: MusicRomExporter.Footprint? = null,
    ): SmeditMutationPlanningResult {
        val current = if (draft.music?.operation == "rename") null else requireNotNull(parser()) { "The music ROM is unavailable." }
        val revision = current?.let(::romDigest)
        val reviewedProject = if (current != null && musicProjectValidator == null) projectFingerprint(before.musicTrialInput()) else null
        val review = when {
            current == null -> null
            musicProjectValidator != null -> {
                musicProjectValidator.invoke(current, after)
                null
            }
            else -> reviewMusicRom(editorState.buildSourceParser(current), before, after, draft.musicData, footprint)
        }
        val presentation = if (review == null) draft else draft.copy(warnings = draft.warnings + review.summary())
        pending = MusicCatalogPlan(presentation, editorState.project.projectId, before, after, revision, preset, reviewedProject)
        return SmeditMutationPlanningResult(
            result = SmeditToolResult(buildJsonObject {
                put("ok", true)
                put("status", "approval_required")
                put("plan_id", presentation.id)
                put("tool", presentation.toolName)
                put("track_id", presentation.music?.targetTrackId ?: "")
                if (revision != null) put("preview_available", true)
                if (review != null) put("sound_rom", review.json())
                if (presentation.warnings.isNotEmpty()) put("warnings", JsonArray(presentation.warnings.map(::JsonPrimitive)))
                presentation.music?.instrumentChanges?.singleOrNull()?.let { change ->
                    put("instrument", change.index)
                    put("changes", JsonArray(change.changes.map(::JsonPrimitive)))
                }
                presentation.music?.afterMasterVolume?.let { put("master_volume", it) }
                presentation.music?.takeIf { it.operation == "edit" }?.let { edit ->
                    put("notes_added", edit.addedNotes)
                    put("notes_updated", edit.updatedNotes)
                    put("notes_deleted", edit.deletedNotes)
                    put("total_notes_after", edit.totalNotesAfter)
                    if (edit.voiceChanges.isNotEmpty()) put("voice_changes", JsonArray(edit.voiceChanges.map(::JsonPrimitive)))
                }
                put("message", "The validated music change is waiting for user approval. No project data has changed.")
            }, isError = false),
            plan = presentation,
        )
    }

    private fun checkMusic(plan: MusicCatalogPlan, pendingReview: Boolean, redo: Boolean = false): RomParser? {
        requireProject(plan.projectId)
        val current = parser()
        if (plan.romRevision != null) require(current != null && romDigest(current) == plan.romRevision) {
            "The ROM changed. Inspect the music again."
        }
        if (pendingReview) {
            require(MusicCreation.sameMusic(editorState.project, plan.before)) { "Music changed after the AI plan was created. Nothing was changed." }
            plan.preset?.let { preset ->
                require(presetLibrary.load().presets.singleOrNull { it.id == preset.id } == preset) {
                    "The preset changed or was removed. Reject this plan and inspect the library again."
                }
            }
        }
        if ((pendingReview || redo) && plan.reviewedProject != null) {
            require(projectFingerprint(editorState.project.musicTrialInput()) == plan.reviewedProject) {
                "The project changed after the ROM space check. Stage the music change again."
            }
        }
        return current
    }

    override fun musicPreview(planId: String): AiMusicPreview {
        val plan = (pending as? MusicCatalogPlan)?.takeIf { it.presentation.id == planId && it.romRevision != null }
            ?: error("Choose a pending music change with audio.")
        val current = requireNotNull(checkMusic(plan, pendingReview = true))
        return AiMusicPreview(current, requireNotNull(plan.presentation.music), plan.before, plan.after)
    }

    /** Check the same inputs before preview, replacement and publication. Never materialize a live room here. */
    private fun checkRoomDraft(plan: PendingPlan, operation: String): RomParser {
        requireProject(plan.projectId)
        val current = requireNotNull(parser()) { "The room source ROM is unavailable." }
        when (plan) {
            is RoomCreationPlan -> {
                requireProjectSnapshot(plan.before, operation)
                editorState.checkRegionSources(current, plan.donors, null)
                require(romDigest(current) == plan.sourceRomDigest) {
                    "AI $operation was blocked because the room workspace changed after this clone/create plan was staged. Nothing was changed."
                }
                require(workspace.mutationRevision() == plan.workspaceRevisionDigest) {
                    "AI $operation was blocked because live ASM source changed after this clone/create plan was staged. Nothing was changed."
                }
            }
            is RoomContentPlan -> {
                require(romDigest(current) == plan.sourceRomDigest) { "The source ROM changed. Stage the room edit again." }
                editorState.checkRegionSources(current, plan.donors, plan.background)
                requireRoomModels(listOf(plan.before), operation)
                editorState.requireIdleRoomCanvas(plan.before.roomId)
            }
            else -> error("This plan has no room layout.")
        }
        return current
    }

    override fun roomDraft(planId: String, stateId: String): AiRoomDraft {
        val plan = checkNotNull(pending?.takeIf { it.presentation.id == planId }) { "This plan has expired." }
        require(stateId in plan.presentation.previewStates) { "This state is outside the proposed layout." }
        val current = checkRoomDraft(plan, "preview")
        val before = if (plan is RoomContentPlan) draftLayout(plan.before, current, stateId) else null
        return AiRoomDraft(editorState, current, before, proposedLayout(plan, current, stateId))
    }

    private fun draftLayout(snapshot: RoomModelSnapshot, parser: RomParser, stateId: String) =
        editorState.draftLayout(parser, snapshot.room?.let(::snapshotRoomForResize) ?: RoomEdits(snapshot.roomId), stateId)

    private fun proposedLayout(plan: PendingPlan, parser: RomParser, stateId: String): DraftLayout = when (plan) {
        is RoomCreationPlan -> plan.after.newRooms.single { it.id == plan.presentation.roomCreation?.projectRoomId }.draftLayout()
        is RoomContentPlan -> draftLayout(plan.after, parser, stateId)
        else -> error("This plan has no room layout.")
    }

    private fun reviseDraftRegions(
        original: PendingPlan,
        parser: RomParser,
        arguments: JsonObject,
        selection: DraftSelection?,
        stage: (PendingPlan) -> Unit,
    ): SmeditMutationPlanningResult {
        val plan = original.presentation
        require(plan.roomTiles != null || plan.roomCreation != null) { "Choose a pending room creation or tile edit." }
        require(arguments.keys == setOf("regions")) { "Provide only regions. The pending draft fixes the room and state scope." }
        val selected = selection?.let {
            require(it.planId == plan.id && it.stateId in plan.previewStates) { "The attached selection has expired." }
            val layout = if (it.before) {
                require(original is RoomContentPlan) { "A new room has no before layout." }
                draftLayout(original.before, parser, it.stateId)
            } else proposedLayout(original, parser, it.stateId)
            it.resolve(layout)
        }
        val input = arguments.getValue("regions")
        if (original is RoomContentPlan) {
            val target = requireNotNull(plan.roomTiles)
            val request = buildJsonObject {
                put("room_id", target.roomId)
                put("state_scope", target.stateScope)
                if (target.stateScope == "single_state") put("state_id", target.stateIds.single())
                put("regions", input)
            }
            return planRoomTiles(request, original, selected, stage)
        }
        require(original is RoomCreationPlan)
        val creation = requireNotNull(plan.roomCreation)
        val after = snapshotProject(original.after)
        val index = after.newRooms.indexOfFirst { it.id == creation.projectRoomId }
        val room = after.newRooms[index]
        val layout = room.draftLayout()
        val regions = RoomTileRegions(editorState, parser, input, layout.width, layout.height, selected)
        val result = regions.render(layout.data, room.doors.size)
        if (result.contentEquals(layout.data)) return failure("no_changes", "The draft already contains these tiles.")
        val seed = room.initialState.copy(levelDataBase64 = Base64.getEncoder().encodeToString(result))
        after.newRooms[index] = room.copy(initialState = seed)
        val revised = plan.copy(
            id = UUID.randomUUID().toString(),
            warnings = listOf("Latest edits to the proposed layout") + regions.summary,
        )
        stage(original.copy(presentation = revised, after = after, donors = (original.donors + regions.sources).distinct()))
        return SmeditMutationPlanningResult(SmeditToolResult(buildJsonObject {
            put("ok", true)
            put("status", "approval_required")
            put("plan_id", revised.id)
            put("tool", SmeditToolRegistry.EDIT_DRAFT_REGIONS)
            put("message", "Revised the pending room layout. Approval is required. No project data changed.")
        }, false), revised)
    }

    override fun reviseRoom(
        planId: String,
        tool: String,
        arguments: JsonObject,
        selection: DraftSelection?,
    ): RoomRevision {
        val original = pending?.takeIf { it.presentation.id == planId }
            ?: return RoomRevision(failure("expired_plan", "This proposal is no longer pending."))
        val plan = original.presentation
        val sameTarget = when {
            plan.roomTiles != null -> with(plan.roomTiles) {
                arguments.string("room_id")?.let(::parseRoomId) == parseRoomId(roomId) &&
                    arguments.string("state_scope") == stateScope &&
                    (stateScope == "all_states" || arguments.string("state_id")?.trim() == stateIds.singleOrNull())
            }
            plan.roomCreation != null -> with(plan.roomCreation) {
                operation == "blank" || (arguments.string("source_room_id")?.let(::parseRoomId) == sourceRoomId?.let(::parseRoomId) &&
                    arguments.string("source_state_id")?.trim() == sourceStateId)
            }
            else -> false
        }
        val incremental = tool == SmeditToolRegistry.EDIT_DRAFT_REGIONS
        if (!incremental && (selection != null || tool != plan.toolName || !sameTarget)) {
            return RoomRevision(failure("revision_target", "Revise only ${plan.toolName} with the same room and state scope."))
        }
        return try {
            val current = checkRoomDraft(original, "revision")
            var replacement: PendingPlan? = null
            val result = when (tool) {
                SmeditToolRegistry.EDIT_DRAFT_REGIONS -> reviseDraftRegions(original, current, arguments, selection) { replacement = it }
                SET_ROOM_TILES -> planRoomTiles(arguments) { replacement = it }
                CREATE_ROOM -> planRoomCreation("blank", arguments) { replacement = it }
                CLONE_ROOM -> planRoomCreation("clone", arguments) { replacement = it }
                else -> error("This proposal cannot be revised.")
            }
            val candidate = replacement ?: return RoomRevision(result)
            RoomRevision(result) {
                check(pending === original) { "The proposal changed while the revision was being prepared." }
                checkRoomDraft(original, "revision")
                checkRoomDraft(candidate, "revision")
                pending = candidate
            }
        } catch (problem: Exception) {
            RoomRevision(failure("room_revision_failed", problem.message ?: "Could not revise the proposed layout."))
        }
    }

    override fun approve(planId: String): SmeditMutationTransition {
        val plan = pending?.takeIf { it.presentation.id == planId }
            ?: error("The pending AI plan is no longer available.")
        return when (plan) {
            is ModulePlan -> {
                requireProject(plan.projectId)
                val asm = checkNotNull(asmWorkspaceState)
                plan.donor?.let { check(asm.moduleSource(it.id) == it) { "${it.id} changed after review." } }
                asm.writeModule(plan.targetId, plan.before, plan.after)
                undoStack += AppliedModuleAction(plan)
                redoStack.clear()
                pending = null
                transition(plan.presentation, "Applied")
            }
            is RoomMusicPlan -> {
                requireProject(plan.projectId)
                requireAvailableMusic(plan.presentation)
                requireSnapshots(plan.before, "approval")
                val rollback = plan.roomIds.map(::snapshot)
                try {
                    plan.roomIds.forEach { roomId -> setMusic(roomId, plan.presentation.musicData, plan.presentation.musicTrack) }
                } catch (problem: Throwable) {
                    rollback.forEach(::restore)
                    throw problem
                }
                undoStack += AppliedRoomMusicAction(plan, plan.roomIds.map(::snapshot))
                redoStack.clear()
                pending = null
                editorState.recordExternalRoomMutation(plan.roomIds)
                transition(plan.presentation, "Applied")
            }
            is RoomStateFieldsPlan -> {
                requireProject(plan.projectId)
                requireAvailableMusic(plan.presentation)
                if (plan.sourceBefore != null) {
                    val properties = requireNotNull(editorState.asmPlmSourceBridge) {
                        "The ASM room-property workspace is unavailable."
                    }.properties
                    properties.applyPlannedStateEdit(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    val before = requireNotNull(plan.before)
                    val after = requireNotNull(plan.after)
                    requireRoomModels(listOf(before), "approval")
                    val rollback = modelSnapshot(plan.roomId)
                    try {
                        restoreRoomModels(listOf(after))
                    } catch (problem: Throwable) {
                        restoreRoomModels(listOf(rollback))
                        throw problem
                    }
                }
                undoStack += AppliedRoomStateFieldsAction(plan)
                redoStack.clear()
                pending = null
                editorState.recordExternalRoomMutation(listOf(plan.roomId))
                transition(plan.presentation, "Applied")
            }
            is StateGraphPlan -> {
                requireProject(plan.projectId)
                if (plan.sourceBefore != null) {
                    val selectors = requireNotNull(editorState.asmPlmSourceBridge?.selectors) {
                        "The ASM room-selector workspace is unavailable."
                    }
                    selectors.replaceSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    val before = requireNotNull(plan.before)
                    val after = requireNotNull(plan.after)
                    requireRoomModels(listOf(before), "approval")
                    restoreRoomModels(listOf(after))
                }
                undoStack += AppliedStateGraphAction(plan)
                redoStack.clear()
                pending = null
                editorState.recordExternalRoomMutation(listOf(plan.roomId))
                transition(plan.presentation, "Applied")
            }
            is StateLifecyclePlan -> {
                requireProject(plan.projectId)
                if (plan.sourcePlan != null) {
                    val lifecycle = requireNotNull(editorState.asmPlmSourceBridge) {
                        "The ASM room workspace is unavailable."
                    }.stateLifecycle
                    lifecycle.applyAi(plan.sourcePlan, forward = true, requirePlannedRevision = true)
                } else {
                    val before = requireNotNull(plan.before)
                    val after = requireNotNull(plan.after)
                    requireRoomModels(listOf(before), "approval")
                    restoreRoomModels(listOf(after))
                }
                undoStack += AppliedStateLifecycleAction(plan)
                redoStack.clear()
                pending = null
                editorState.recordExternalRoomMutation(listOf(plan.roomId))
                transition(plan.presentation, "Applied")
            }
            is RoomCreationPlan -> {
                val currentParser = checkRoomDraft(plan, "approval")
                val rollback = snapshotProject(editorState.project)
                val rebuilt = try {
                    restoreRoomCreationFields(plan.after)
                    editorState.rebuildAfterExternalRoomGraphMutation(currentParser)
                } catch (problem: Throwable) {
                    restoreRoomCreationFields(rollback)
                    runCatching { editorState.rebuildAfterExternalRoomGraphMutation(currentParser) }
                    throw problem
                }
                workspaceRebuilt(rebuilt)
                undoStack += AppliedRoomCreationAction(
                    plan = plan,
                    applied = snapshotProject(editorState.project),
                    appliedRomDigest = romDigest(rebuilt),
                    appliedWorkspaceRevisionDigest = workspace.mutationRevision(),
                )
                redoStack.clear()
                pending = null
                transition(plan.presentation, "Applied")
            }
            is PatchPlan -> {
                requireProject(plan.projectId)
                requirePatchSnapshot(plan.before, "approval")
                val target = requirePatch(plan.patchId)
                validatePatchTransition(target, plan.after.target.enabled)
                val rollback = patchSnapshot(target)
                try {
                    restorePatchSnapshot(plan.after)
                    check(patchSnapshot(requirePatch(plan.patchId)) == plan.after) {
                        "Patch application did not produce the approved state."
                    }
                } catch (problem: Throwable) {
                    restorePatchSnapshot(rollback)
                    throw problem
                }
                undoStack += AppliedPatchAction(plan)
                redoStack.clear()
                pending = null
                editorState.recordExternalPatchMutation()
                transition(plan.presentation, "Applied")
            }
            is RoomFxPlan -> {
                requireProject(plan.projectId)
                requireRoomModels(plan.before, "approval")
                val rollback = plan.before.map { modelSnapshot(it.roomId) }
                try {
                    restoreRoomModels(plan.after)
                } catch (problem: Throwable) {
                    restoreRoomModels(rollback)
                    throw problem
                }
                undoStack += AppliedRoomFxAction(plan)
                redoStack.clear()
                pending = null
                editorState.recordExternalRoomMutation(plan.after.map(RoomModelSnapshot::roomId))
                transition(plan.presentation, "Applied")
            }
            is PalettePlan -> {
                requireProject(plan.projectId)
                require(plan.readDependencies.all { (id, value) -> editorState.project.customGfx.spritePalettes[id] == value }) {
                    "Ridley's linked palettes changed after the AI plan was created. Nothing was changed."
                }
                applyPaletteMutations(plan.mutations, forward = true, operation = "approval")
                undoStack += AppliedPaletteAction(plan)
                redoStack.clear()
                pending = null
                transition(plan.presentation, "Applied")
            }
            is ItemPlan -> {
                requireProject(plan.projectId)
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge) { "The ASM object workspace is unavailable." }
                    require(bridge.sourceText() == plan.sourceBefore) {
                        "Room-object source changed after the AI plan was created. Nothing was changed."
                    }
                    bridge.replaceManagedSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.before)), "approval")
                    restoreRoomModels(listOf(requireNotNull(plan.after)))
                }
                undoStack += AppliedItemAction(plan)
                redoStack.clear()
                pending = null
                editorState.recordExternalItemMutation(plan.roomId)
                transition(plan.presentation, "Applied")
            }
            is EnemyPlan -> {
                requireProject(plan.projectId)
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge?.enemies) {
                        "The ASM enemy workspace is unavailable."
                    }
                    require(bridge.sourceText() == plan.sourceBefore) {
                        "Enemy source changed after the AI plan was created. Nothing was changed."
                    }
                    bridge.replaceManagedSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.before)), "approval")
                    restoreRoomModels(listOf(requireNotNull(plan.after)))
                }
                undoStack += AppliedEnemyAction(plan)
                redoStack.clear()
                pending = null
                editorState.recordExternalEnemyMutation(plan.roomId)
                transition(plan.presentation, "Applied")
            }
            is InitialScrollPlan -> {
                requireProject(plan.projectId)
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge?.initialScrolls) {
                        "The ASM initial-scroll workspace is unavailable."
                    }
                    bridge.replaceManagedSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.before)), "approval")
                    restoreRoomModels(listOf(requireNotNull(plan.after)))
                }
                undoStack += AppliedInitialScrollAction(plan)
                redoStack.clear()
                pending = null
                editorState.recordExternalInitialScrollMutation(plan.roomId)
                transition(plan.presentation, "Applied")
            }
            is DoorPlan -> {
                requireProject(plan.projectId)
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge?.doors) {
                        "The ASM door workspace is unavailable."
                    }
                    bridge.replaceManagedSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.before)), "approval")
                    restoreRoomModels(listOf(requireNotNull(plan.after)))
                }
                undoStack += AppliedDoorAction(plan)
                redoStack.clear()
                pending = null
                editorState.recordExternalDoorMutation(plan.roomId)
                transition(plan.presentation, "Applied")
            }
            is RoomContentPlan -> {
                checkRoomDraft(plan, "approval")
                replaceRoomContent(plan.before, plan.after)
                undoStack += AppliedRoomContentAction(plan)
                redoStack.clear()
                pending = null
                transition(plan.presentation, "Applied")
            }
            is MusicCatalogPlan -> {
                checkMusic(plan, pendingReview = true)
                editorState.replaceMusicCatalog(plan.before, plan.after)
                undoStack += AppliedMusicCatalogAction(plan)
                redoStack.clear()
                pending = null
                transition(plan.presentation, "Applied")
            }
        }
    }

    override fun reject(planId: String) {
        val plan = pending?.takeIf { it.presentation.id == planId }
            ?: error("The pending AI plan is no longer available.")
        pending = null
        check(plan.presentation.id == planId)
    }

    override fun undo(): SmeditMutationTransition {
        val action = undoStack.lastOrNull() ?: error("There is no applied AI action to undo.")
        when (action) {
            is AppliedModuleAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                checkNotNull(asmWorkspaceState).writeModule(plan.targetId, plan.after, plan.before)
            }
            is AppliedRoomMusicAction -> {
                requireProject(action.plan.projectId)
                requireSnapshots(action.after, "undo")
                val rollback = action.plan.roomIds.map(::snapshot)
                try {
                    action.plan.before.forEach(::restore)
                } catch (problem: Throwable) {
                    rollback.forEach(::restore)
                    throw problem
                }
                editorState.recordExternalRoomMutation(action.plan.roomIds)
            }
            is AppliedRoomStateFieldsAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val properties = requireNotNull(editorState.asmPlmSourceBridge) {
                        "The ASM room-property workspace is unavailable."
                    }.properties
                    properties.applyPlannedStateEdit(requireNotNull(plan.sourceAfter), plan.sourceBefore)
                } else {
                    val before = requireNotNull(plan.before)
                    val after = requireNotNull(plan.after)
                    requireRoomModels(listOf(after), "undo")
                    val rollback = modelSnapshot(plan.roomId)
                    try {
                        restoreRoomModels(listOf(before))
                    } catch (problem: Throwable) {
                        restoreRoomModels(listOf(rollback))
                        throw problem
                    }
                }
                editorState.recordExternalRoomMutation(listOf(plan.roomId))
            }
            is AppliedStateGraphAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val selectors = requireNotNull(editorState.asmPlmSourceBridge?.selectors) {
                        "The ASM room-selector workspace is unavailable."
                    }
                    selectors.replaceSource(requireNotNull(plan.sourceAfter), plan.sourceBefore)
                } else {
                    val before = requireNotNull(plan.before)
                    val after = requireNotNull(plan.after)
                    requireRoomModels(listOf(after), "undo")
                    restoreRoomModels(listOf(before))
                }
                editorState.recordExternalRoomMutation(listOf(plan.roomId))
            }
            is AppliedStateLifecycleAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourcePlan != null) {
                    val lifecycle = requireNotNull(editorState.asmPlmSourceBridge) {
                        "The ASM room workspace is unavailable."
                    }.stateLifecycle
                    lifecycle.applyAi(plan.sourcePlan, forward = false)
                } else {
                    val before = requireNotNull(plan.before)
                    val after = requireNotNull(plan.after)
                    requireRoomModels(listOf(after), "undo")
                    restoreRoomModels(listOf(before))
                }
                editorState.recordExternalRoomMutation(listOf(plan.roomId))
            }
            is AppliedRoomCreationAction -> {
                requireProject(action.projectId)
                val currentParser = parser() ?: error("The room source ROM is unavailable.")
                requireProjectSnapshot(action.applied, "undo")
                require(romDigest(currentParser) == action.appliedRomDigest) {
                    "AI undo was blocked because the room workspace changed after room creation. Nothing was changed."
                }
                require(workspace.mutationRevision() == action.appliedWorkspaceRevisionDigest) {
                    "AI undo was blocked because live ASM source changed after room creation. Nothing was changed."
                }
                val rollback = snapshotProject(editorState.project)
                val rebuilt = try {
                    restoreRoomCreationFields(action.plan.before)
                    editorState.rebuildAfterExternalRoomGraphMutation(currentParser)
                } catch (problem: Throwable) {
                    restoreRoomCreationFields(rollback)
                    runCatching { editorState.rebuildAfterExternalRoomGraphMutation(currentParser) }
                    throw problem
                }
                workspaceRebuilt(rebuilt)
                action.undone = snapshotProject(editorState.project)
                action.undoneRomDigest = romDigest(rebuilt)
                action.undoneWorkspaceRevisionDigest = workspace.mutationRevision()
            }
            is AppliedPatchAction -> {
                requireProject(action.projectId)
                requirePatchSnapshot(action.plan.after, "undo")
                val target = requirePatch(action.plan.patchId)
                validatePatchTransition(target, action.plan.before.target.enabled)
                val rollback = patchSnapshot(target)
                try {
                    restorePatchSnapshot(action.plan.before)
                } catch (problem: Throwable) {
                    restorePatchSnapshot(rollback)
                    throw problem
                }
                editorState.recordExternalPatchMutation()
            }
            is AppliedRoomFxAction -> {
                requireProject(action.projectId)
                requireRoomModels(action.plan.after, "undo")
                val rollback = action.plan.after.map { modelSnapshot(it.roomId) }
                try {
                    restoreRoomModels(action.plan.before)
                } catch (problem: Throwable) {
                    restoreRoomModels(rollback)
                    throw problem
                }
                editorState.recordExternalRoomMutation(action.plan.before.map(RoomModelSnapshot::roomId))
            }
            is AppliedPaletteAction -> {
                requireProject(action.projectId)
                applyPaletteMutations(action.plan.mutations, forward = false, operation = "undo")
            }
            is AppliedItemAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge) { "The ASM object workspace is unavailable." }
                    bridge.replaceManagedSource(requireNotNull(plan.sourceAfter), plan.sourceBefore)
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.after)), "undo")
                    restoreRoomModels(listOf(requireNotNull(plan.before)))
                }
                editorState.recordExternalItemMutation(plan.roomId)
            }
            is AppliedEnemyAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge?.enemies) {
                        "The ASM enemy workspace is unavailable."
                    }
                    bridge.replaceManagedSource(requireNotNull(plan.sourceAfter), plan.sourceBefore)
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.after)), "undo")
                    restoreRoomModels(listOf(requireNotNull(plan.before)))
                }
                editorState.recordExternalEnemyMutation(plan.roomId)
            }
            is AppliedInitialScrollAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge?.initialScrolls) {
                        "The ASM initial-scroll workspace is unavailable."
                    }
                    bridge.replaceManagedSource(requireNotNull(plan.sourceAfter), plan.sourceBefore)
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.after)), "undo")
                    restoreRoomModels(listOf(requireNotNull(plan.before)))
                }
                editorState.recordExternalInitialScrollMutation(plan.roomId)
            }
            is AppliedDoorAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge?.doors) {
                        "The ASM door workspace is unavailable."
                    }
                    bridge.replaceManagedSource(requireNotNull(plan.sourceAfter), plan.sourceBefore)
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.after)), "undo")
                    restoreRoomModels(listOf(requireNotNull(plan.before)))
                }
                editorState.recordExternalDoorMutation(plan.roomId)
            }
            is AppliedRoomContentAction -> {
                requireProject(action.projectId)
                applyRoomContent(action.plan.after, action.plan.before, "undo")
            }
            is AppliedMusicCatalogAction -> {
                checkMusic(action.plan, pendingReview = false)
                MusicCreation.requireUnusedByRooms(
                    editorState.project,
                    action.plan.after.musicTracks.keys - action.plan.before.musicTracks.keys,
                )
                editorState.replaceMusicCatalog(action.plan.after, action.plan.before)
            }
        }
        undoStack.removeAt(undoStack.lastIndex)
        redoStack += action
        return transition(action.presentation, "Undid")
    }

    override fun redo(): SmeditMutationTransition {
        val action = redoStack.lastOrNull() ?: error("There is no AI action to redo.")
        when (action) {
            is AppliedModuleAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                checkNotNull(asmWorkspaceState).writeModule(plan.targetId, plan.before, plan.after)
            }
            is AppliedRoomMusicAction -> {
                requireProject(action.plan.projectId)
                requireAvailableMusic(action.presentation)
                requireSnapshots(action.plan.before, "redo")
                val rollback = action.plan.roomIds.map(::snapshot)
                try {
                    action.after.forEach(::restore)
                } catch (problem: Throwable) {
                    rollback.forEach(::restore)
                    throw problem
                }
                editorState.recordExternalRoomMutation(action.plan.roomIds)
            }
            is AppliedRoomStateFieldsAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                requireAvailableMusic(plan.presentation)
                if (plan.sourceBefore != null) {
                    val properties = requireNotNull(editorState.asmPlmSourceBridge) {
                        "The ASM room-property workspace is unavailable."
                    }.properties
                    properties.applyPlannedStateEdit(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    val before = requireNotNull(plan.before)
                    val after = requireNotNull(plan.after)
                    requireRoomModels(listOf(before), "redo")
                    val rollback = modelSnapshot(plan.roomId)
                    try {
                        restoreRoomModels(listOf(after))
                    } catch (problem: Throwable) {
                        restoreRoomModels(listOf(rollback))
                        throw problem
                    }
                }
                editorState.recordExternalRoomMutation(listOf(plan.roomId))
            }
            is AppliedStateGraphAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val selectors = requireNotNull(editorState.asmPlmSourceBridge?.selectors) {
                        "The ASM room-selector workspace is unavailable."
                    }
                    selectors.replaceSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    val before = requireNotNull(plan.before)
                    val after = requireNotNull(plan.after)
                    requireRoomModels(listOf(before), "redo")
                    restoreRoomModels(listOf(after))
                }
                editorState.recordExternalRoomMutation(listOf(plan.roomId))
            }
            is AppliedStateLifecycleAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourcePlan != null) {
                    val lifecycle = requireNotNull(editorState.asmPlmSourceBridge) {
                        "The ASM room workspace is unavailable."
                    }.stateLifecycle
                    lifecycle.applyAi(plan.sourcePlan, forward = true)
                } else {
                    val before = requireNotNull(plan.before)
                    val after = requireNotNull(plan.after)
                    requireRoomModels(listOf(before), "redo")
                    restoreRoomModels(listOf(after))
                }
                editorState.recordExternalRoomMutation(listOf(plan.roomId))
            }
            is AppliedRoomCreationAction -> {
                requireProject(action.projectId)
                val currentParser = parser() ?: error("The room source ROM is unavailable.")
                val undone = requireNotNull(action.undone) { "The room-creation action has not been undone." }
                requireProjectSnapshot(undone, "redo")
                editorState.checkRegionSources(currentParser, action.plan.donors, null)
                require(romDigest(currentParser) == action.undoneRomDigest) {
                    "AI redo was blocked because the room workspace changed after undo. Nothing was changed."
                }
                require(workspace.mutationRevision() == action.undoneWorkspaceRevisionDigest) {
                    "AI redo was blocked because live ASM source changed after undo. Nothing was changed."
                }
                val rollback = snapshotProject(editorState.project)
                val rebuilt = try {
                    restoreRoomCreationFields(action.plan.after)
                    editorState.rebuildAfterExternalRoomGraphMutation(currentParser)
                } catch (problem: Throwable) {
                    restoreRoomCreationFields(rollback)
                    runCatching { editorState.rebuildAfterExternalRoomGraphMutation(currentParser) }
                    throw problem
                }
                workspaceRebuilt(rebuilt)
                action.applied = snapshotProject(editorState.project)
                action.appliedRomDigest = romDigest(rebuilt)
                action.appliedWorkspaceRevisionDigest = workspace.mutationRevision()
            }
            is AppliedPatchAction -> {
                requireProject(action.projectId)
                requirePatchSnapshot(action.plan.before, "redo")
                val target = requirePatch(action.plan.patchId)
                validatePatchTransition(target, action.plan.after.target.enabled)
                val rollback = patchSnapshot(target)
                try {
                    restorePatchSnapshot(action.plan.after)
                } catch (problem: Throwable) {
                    restorePatchSnapshot(rollback)
                    throw problem
                }
                editorState.recordExternalPatchMutation()
            }
            is AppliedRoomFxAction -> {
                requireProject(action.projectId)
                requireRoomModels(action.plan.before, "redo")
                val rollback = action.plan.before.map { modelSnapshot(it.roomId) }
                try {
                    restoreRoomModels(action.plan.after)
                } catch (problem: Throwable) {
                    restoreRoomModels(rollback)
                    throw problem
                }
                editorState.recordExternalRoomMutation(action.plan.after.map(RoomModelSnapshot::roomId))
            }
            is AppliedPaletteAction -> {
                requireProject(action.projectId)
                applyPaletteMutations(action.plan.mutations, forward = true, operation = "redo")
            }
            is AppliedItemAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge) { "The ASM object workspace is unavailable." }
                    bridge.replaceManagedSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.before)), "redo")
                    restoreRoomModels(listOf(requireNotNull(plan.after)))
                }
                editorState.recordExternalItemMutation(plan.roomId)
            }
            is AppliedEnemyAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge?.enemies) {
                        "The ASM enemy workspace is unavailable."
                    }
                    bridge.replaceManagedSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.before)), "redo")
                    restoreRoomModels(listOf(requireNotNull(plan.after)))
                }
                editorState.recordExternalEnemyMutation(plan.roomId)
            }
            is AppliedInitialScrollAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge?.initialScrolls) {
                        "The ASM initial-scroll workspace is unavailable."
                    }
                    bridge.replaceManagedSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.before)), "redo")
                    restoreRoomModels(listOf(requireNotNull(plan.after)))
                }
                editorState.recordExternalInitialScrollMutation(plan.roomId)
            }
            is AppliedDoorAction -> {
                requireProject(action.projectId)
                val plan = action.plan
                if (plan.sourceBefore != null) {
                    val bridge = requireNotNull(editorState.asmPlmSourceBridge?.doors) {
                        "The ASM door workspace is unavailable."
                    }
                    bridge.replaceManagedSource(plan.sourceBefore, requireNotNull(plan.sourceAfter))
                } else {
                    requireRoomModels(listOf(requireNotNull(plan.before)), "redo")
                    restoreRoomModels(listOf(requireNotNull(plan.after)))
                }
                editorState.recordExternalDoorMutation(plan.roomId)
            }
            is AppliedRoomContentAction -> {
                checkRoomDraft(action.plan, "redo")
                replaceRoomContent(action.plan.before, action.plan.after)
            }
            is AppliedMusicCatalogAction -> {
                checkMusic(action.plan, pendingReview = false, redo = true)
                editorState.replaceMusicCatalog(action.plan.before, action.plan.after)
            }
        }
        redoStack.removeAt(redoStack.lastIndex)
        undoStack += action
        return transition(action.presentation, "Redid")
    }

    private fun requireProject(expectedId: String) {
        check(editorState.project.projectId == expectedId) {
            "The project changed after this AI action was planned. Nothing was changed."
        }
    }

    private fun snapshotProject(project: SmEditProject): SmEditProject =
        SmEditProjectFormat.decode(SmEditProjectFormat.encode(project))

    private fun projectFingerprint(project: SmEditProject): String =
        digest(SmEditProjectFormat.encode(project).encodeToByteArray())

    private fun romDigest(parser: RomParser): String = digest(parser.copyRomData())

    private fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }

    private fun requireProjectSnapshot(expected: SmEditProject, operation: String) {
        check(projectFingerprint(editorState.project) == projectFingerprint(expected)) {
            "AI $operation was blocked because the project changed after the room plan was staged. Nothing was changed."
        }
    }

    /** Room creation owns only the stable room definitions and pause-map overlay. */
    private fun restoreRoomCreationFields(snapshot: SmEditProject) {
        val detached = snapshotProject(snapshot)
        editorState.project.newRooms.clear()
        editorState.project.newRooms.addAll(detached.newRooms)
        editorState.project.minimapEdits.clear()
        editorState.project.minimapEdits.putAll(detached.minimapEdits)
    }

    private fun requireSnapshots(expected: List<RoomMusicSnapshot>, operation: String) {
        val stale = expected.filterNot { it.relevantEquals(snapshot(it.roomId)) }
        check(stale.isEmpty()) {
            "AI $operation was blocked because newer room-music edits affect ${stale.joinToString { formatRoomId(it.roomId) }}. Nothing was changed."
        }
    }

    private fun RoomMusicSnapshot.relevantEquals(other: RoomMusicSnapshot): Boolean =
        roomId == other.roomId && common == other.common && states == other.states

    private fun modelSnapshot(roomId: Int): RoomModelSnapshot = RoomModelSnapshot(
        roomId,
        editorState.project.rooms[editorState.project.roomKey(roomId)]?.let(::snapshotRoomForResize),
    )

    private fun applyRoomContent(expected: RoomModelSnapshot, target: RoomModelSnapshot, operation: String) {
        requireRoomModels(listOf(expected), operation)
        editorState.requireIdleRoomCanvas(target.roomId)
        replaceRoomContent(expected, target)
    }

    private fun replaceRoomContent(expected: RoomModelSnapshot, target: RoomModelSnapshot) {
        try {
            restoreRoomModels(listOf(target))
        } catch (problem: Throwable) {
            restoreRoomModels(listOf(expected))
            throw problem
        }
        editorState.recordExternalRoomLayoutMutation(target.roomId)
    }

    private fun requireRoomModels(expected: List<RoomModelSnapshot>, operation: String) {
        val stale = expected.filter { it != modelSnapshot(it.roomId) }
        check(stale.isEmpty()) {
            "AI $operation was blocked because newer room edits affect ${stale.joinToString { formatRoomId(it.roomId) }}. Nothing was changed."
        }
    }

    private fun restoreRoomModels(snapshots: List<RoomModelSnapshot>) {
        val project = editorState.project
        snapshots.forEach { snapshot ->
            val key = project.roomKey(snapshot.roomId)
            if (snapshot.room == null) project.rooms.remove(key)
            else project.rooms[key] = snapshotRoomForResize(snapshot.room)
        }
    }

    private fun snapshot(roomId: Int): RoomMusicSnapshot {
        val room = editorState.project.rooms[editorState.project.roomKey(roomId)]
        return RoomMusicSnapshot(
            roomId = roomId,
            wasPresent = room != null,
            common = room?.stateDataChange.musicFields(),
            states = room?.states.orEmpty().map { state -> StateMusicFields(state.id, state.stateDataChange.musicFields()) },
        )
    }

    private fun requireAvailableMusic(plan: SmeditMutationPlan) {
        if (plan.roomStateFields?.changes?.none { it.field == "music_data" || it.field == "music_track" } == true) return
        check(!MusicCatalog.removed(editorState.project, plan.musicData, plan.musicTrack)) {
            "The selected track was removed. Choose an active track before assigning room music."
        }
    }

    private fun setMusic(roomId: Int, data: Int, track: Int) {
        val room = editorState.project.getOrCreateRoom(roomId)
        room.stateDataChange = room.stateDataChange.withMusic(data, track)
        room.states.forEach { state -> state.stateDataChange = state.stateDataChange.withMusic(null, null) }
    }

    private fun restore(target: RoomMusicSnapshot) {
        val project = editorState.project
        val key = project.roomKey(target.roomId)
        val room = project.rooms[key] ?: RoomEdits(target.roomId).also { project.rooms[key] = it }
        room.stateDataChange = room.stateDataChange.withMusic(target.common.data, target.common.track)
        val targetStates = target.states.associateBy(StateMusicFields::id)
        room.states.forEach { state ->
            val music = targetStates.getValue(state.id).music
            state.stateDataChange = state.stateDataChange.withMusic(music.data, music.track)
        }
        if (!target.wasPresent && !room.hasEdits) project.rooms.remove(key)
    }

    private fun StateDataChange?.musicFields() = MusicFields(this?.musicData, this?.musicTrack)

    private fun StateDataChange?.withMusic(data: Int?, track: Int?): StateDataChange? {
        val updated = StateDataChange(
            tileset = this?.tileset,
            musicData = data,
            musicTrack = track,
            bgScrolling = this?.bgScrolling,
        )
        return updated.takeUnless { it == StateDataChange() }
    }

    private fun requirePatch(patchId: String): SmPatch =
        editorState.project.patches.singleOrNull { it.id == patchId }
            ?: error("The target patch changed or was removed. Nothing was changed.")

    private fun patchSnapshot(patch: SmPatch): PatchSnapshot {
        val peers = patch.exclusiveGroup?.let { group ->
            editorState.project.patches.filter { it.id != patch.id && it.exclusiveGroup == group }
                .associate { it.id to it.enabled }
        }.orEmpty()
        return PatchSnapshot(
            patchId = patch.id,
            target = PatchFields(patch.enabled, patch.configValue, patch.configData.orEmpty().toMap()),
            exclusivePeerEnabled = peers,
        )
    }

    private fun requirePatchSnapshot(expected: PatchSnapshot, operation: String) {
        val current = patchSnapshot(requirePatch(expected.patchId))
        check(current == expected) {
            "AI $operation was blocked because newer edits affect the patch or its exclusive variants. Nothing was changed."
        }
    }

    private fun restorePatchSnapshot(snapshot: PatchSnapshot) {
        val patch = requirePatch(snapshot.patchId)
        val currentPeers = patch.exclusiveGroup?.let { group ->
            editorState.project.patches.filter { it.id != patch.id && it.exclusiveGroup == group }.associateBy { it.id }
        }.orEmpty()
        check(currentPeers.keys == snapshot.exclusivePeerEnabled.keys) {
            "The patch's exclusive variants changed. Nothing was changed."
        }
        patch.configValue = snapshot.target.configValue
        patch.configData = snapshot.target.configData.toMutableMap().takeIf { it.isNotEmpty() }
        patch.enabled = snapshot.target.enabled
        snapshot.exclusivePeerEnabled.forEach { (id, enabled) -> currentPeers.getValue(id).enabled = enabled }
    }

    private fun validatePatchTransition(patch: SmPatch, enabled: Boolean) {
        if (!enabled && patch.enabled) {
            patch.enabled = false
            val dependency = try {
                RomValidator.checkProjectCustomItemDependencies(editorState.project)
                    .firstOrNull { it.severity == RomValidator.Severity.ERROR }
            } finally {
                patch.enabled = true
            }
            require(dependency == null) { "Cannot disable '${patch.name}': ${dependency?.message}" }
        }
        if (enabled) {
            val incompatible = editorState.enabledPatchIncompatibilities(patch)
            require(incompatible.isEmpty()) {
                "'${patch.name}' cannot be enabled with ${incompatible.joinToString { "'${it.name}'" }}."
            }
        }
    }

    private fun transition(plan: SmeditMutationPlan, verb: String) = SmeditMutationTransition(
        planId = plan.id,
        summary = when (plan.kind) {
            SmeditMutationPlanKind.ROOM_MUSIC ->
                "$verb ${plan.title.lowercase()} for ${plan.affectedRoomCount} room(s) and ${plan.affectedStateCount} state(s)."
            SmeditMutationPlanKind.ROOM_STATE_FIELDS ->
                "$verb ${plan.title.lowercase()} with ${plan.roomStateFields?.changes?.size ?: 0} field change(s)."
            SmeditMutationPlanKind.STATE_GRAPH -> "$verb ${plan.title.lowercase()}."
            SmeditMutationPlanKind.ROOM_CREATION -> "$verb ${plan.title.lowercase()}."
            SmeditMutationPlanKind.PATCH -> "$verb ${plan.title.lowercase()}."
            SmeditMutationPlanKind.ROOM_FX ->
                "$verb room FX for ${plan.affectedRoomCount} room(s) and ${plan.affectedStateCount} state(s)."
            SmeditMutationPlanKind.PALETTE -> "$verb ${plan.title.lowercase()}."
            SmeditMutationPlanKind.ITEM ->
                "$verb ${plan.title.lowercase()} for ${plan.affectedStateCount} state(s)."
            SmeditMutationPlanKind.OBJECT -> "$verb ${plan.title.lowercase()}."
            SmeditMutationPlanKind.ENEMY -> "$verb ${plan.title.lowercase()}."
            SmeditMutationPlanKind.ROOM_SCROLLS ->
                "$verb initial scroll edits for ${plan.affectedStateCount} state(s)."
            SmeditMutationPlanKind.DOOR -> "$verb ${plan.title.lowercase()}."
            SmeditMutationPlanKind.ROOM_TILES ->
                "$verb room tile edits for ${plan.affectedStateCount} state(s)."
            SmeditMutationPlanKind.ROOM_RESTORE ->
                "$verb the room reset for ${plan.roomRestore?.roomName} across ${plan.affectedStateCount} state(s)."
            SmeditMutationPlanKind.MUSIC -> "$verb ${plan.title.lowercase()}."
            SmeditMutationPlanKind.ASM_MODULE -> "$verb module change to ${plan.asmModule?.targetId}."
        },
    )

    private fun applyPaletteMutations(
        mutations: List<AiPaletteMutation>,
        forward: Boolean,
        operation: String,
    ) {
        val ordered = if (forward) mutations else mutations.asReversed()
        val transitions = ordered.map { mutation ->
            if (forward) mutation.before to mutation.after else mutation.after to mutation.before
        }
        transitions.forEach { (expected, _) -> editorState.requireAiPaletteState(expected, operation) }
        val applied = mutableListOf<Pair<com.supermetroid.editor.ui.AiPaletteMutationState, com.supermetroid.editor.ui.AiPaletteMutationState>>()
        val currentParser = parser()
        try {
            transitions.forEach { (expected, target) ->
                editorState.applyAiPaletteState(expected, target, currentParser)
                applied += expected to target
            }
        } catch (problem: Throwable) {
            applied.asReversed().forEach { (expected, target) ->
                runCatching { editorState.applyAiPaletteState(target, expected, currentParser) }
                    .onFailure(problem::addSuppressed)
            }
            throw problem
        }
    }

    private fun rgbHexToBgr555(rgb: String): Int {
        val red = rgb.substring(1, 3).toInt(16)
        val green = rgb.substring(3, 5).toInt(16)
        val blue = rgb.substring(5, 7).toInt(16)
        fun shrink(value: Int) = (value * 31 + 127) / 255
        return (shrink(blue) shl 10) or (shrink(green) shl 5) or shrink(red)
    }

    private fun bgr555ToRgbHex(color: Int): String {
        fun expand(value: Int) = (value * 255 + 15) / 31
        return "#%02X%02X%02X".format(
            expand(color and 0x1F),
            expand((color ushr 5) and 0x1F),
            expand((color ushr 10) and 0x1F),
        )
    }

    private fun JsonObject.byte(name: String): Int? = (get(name) as? JsonPrimitive)?.intOrNull?.takeIf { it in 0..255 }

    private fun JsonObject.string(name: String): String? =
        (get(name) as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.stringList(name: String): List<String>? {
        val value = get(name) ?: return emptyList()
        return (value as? JsonArray)?.map { element ->
            (element as? JsonPrimitive)?.contentOrNull ?: return null
        }
    }

    private fun JsonObject.stringListOrNull(name: String): List<String>? = stringList(name)

    private fun JsonObject.intList(name: String): List<Int>? {
        val value = get(name) ?: return emptyList()
        return (value as? JsonArray)?.map { element ->
            (element as? JsonPrimitive)?.intOrNull ?: return null
        }
    }

    private fun JsonObject.optionalBoolean(name: String): Boolean? =
        (get(name) as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.intIn(name: String, minimum: Int, maximum: Int): Int? =
        (get(name) as? JsonPrimitive)?.intOrNull?.takeIf { it in minimum..maximum }

    private fun JsonObject.optionalMusicInt(name: String, minimum: Int, maximum: Int, default: Int): Int? {
        if (name !in this) return default
        return intIn(name, minimum, maximum)
    }

    private fun JsonObject.integerMap(name: String): Map<String, Int>? {
        val value = get(name) ?: return emptyMap()
        val objectValue = value as? JsonObject ?: return null
        return objectValue.mapValues { (_, element) ->
            (element as? JsonPrimitive)?.intOrNull ?: return null
        }
    }

    private fun parseIds(values: List<String>): List<Int>? = values.map { raw ->
        parseRoomId(raw) ?: return null
    }.distinct()

    private fun parseRoomId(value: String): Int? {
        val normalized = value.trim().removePrefix("0x").removePrefix("0X").removePrefix("\$")
        return normalized.toIntOrNull(16)?.takeIf { it in 0..0xFFFF }
    }

    private fun invalidRoomIds(field: String) = failure("invalid_arguments", "$field contains a value that is not a 16-bit hexadecimal room id.")

    private fun failure(code: String, message: String) = SmeditMutationPlanningResult(
        SmeditToolResult(
            output = buildJsonObject {
                put("ok", false)
                put("error", buildJsonObject {
                    put("code", code)
                    put("message", message)
                })
            },
            isError = true,
        ),
    )

    private fun formatRoomId(roomId: Int): String = "0x" + roomId.toString(16).uppercase().padStart(4, '0')
    private fun formatByte(value: Int): String = "0x" + value.toString(16).uppercase().padStart(2, '0')

    private fun SmeditPlacedEnemy.toEnemyEntry() = RomParser.EnemyEntry(
        enemyId, x, y, initParam, properties, extra1, extra2, extra3,
    )

    private fun RomParser.EnemyEntry.toSmeditEnemy(index: Int) = SmeditPlacedEnemy(
        index = index,
        enemyId = id,
        enemyIdHex = formatWord(id),
        name = RomParser.enemyName(id),
        x = x,
        y = y,
        initParam = initParam,
        initParamHex = formatWord(initParam),
        properties = properties,
        propertiesHex = formatWord(properties),
        extra1 = extra1,
        extra1Hex = formatWord(extra1),
        extra2 = extra2,
        extra2Hex = formatWord(extra2),
        extra3 = extra3,
        extra3Hex = formatWord(extra3),
    )

    private fun sourceFxPointer(room: RoomEdits, state: RoomStateEdits, parser: RomParser): Int? {
        val sourceIndex = state.baseSourceStateIndex() ?: return null
        val inspected = parser.inspectRoomStates(room.roomId).states.getOrNull(sourceIndex) ?: return null
        return inspected.stateDataPcOffset?.let(parser::readStateData)?.get("fxPtr")
    }

    private fun effectiveDefaultFx(room: RoomEdits, state: RoomStateEdits, parser: RomParser): RomParser.FxEntry? {
        val sourceIndex = state.baseSourceStateIndex() ?: return null
        val inspected = parser.inspectRoomStates(room.roomId).states.getOrNull(sourceIndex) ?: return null
        val fields = inspected.stateDataPcOffset?.let(parser::readStateData).orEmpty()
        val pointer = fields["fxPtr"] ?: return null
        val base = parser.parseFxEntries(pointer).lastOrNull(RomParser.FxEntry::isDefault) ?: emptyDefaultFxEntry()
        return base.withFxChange(room.fxChange).withFxChange(state.fxChange)
    }

    private fun FxChange?.merge(requested: FxChange): FxChange = FxChange(
        fxType = requested.fxType ?: this?.fxType,
        liquidSurfaceStart = requested.liquidSurfaceStart ?: this?.liquidSurfaceStart,
        liquidSurfaceNew = requested.liquidSurfaceNew ?: this?.liquidSurfaceNew,
        liquidSpeed = requested.liquidSpeed ?: this?.liquidSpeed,
        liquidDelay = requested.liquidDelay ?: this?.liquidDelay,
        fxBitA = requested.fxBitA ?: this?.fxBitA,
        fxBitB = requested.fxBitB ?: this?.fxBitB,
        fxBitC = requested.fxBitC ?: this?.fxBitC,
        paletteFxBitflags = requested.paletteFxBitflags ?: this?.paletteFxBitflags,
        tileAnimBitflags = requested.tileAnimBitflags ?: this?.tileAnimBitflags,
        paletteBlend = requested.paletteBlend ?: this?.paletteBlend,
    )

    private fun describeFxChange(change: FxChange, semanticOptions: List<String>?): List<String> = buildList {
        change.fxType?.let { add("FX type = $it") }
        change.liquidSurfaceStart?.let { add("Liquid start = ${formatWord(it)}") }
        change.liquidSurfaceNew?.let { add("Liquid target = ${formatWord(it)}") }
        change.liquidSpeed?.let { add("Liquid speed = ${formatWord(it)}") }
        change.liquidDelay?.let { add("Liquid delay = $it") }
        change.fxBitA?.let { add("FX bit A = ${formatByte(it)}") }
        change.fxBitB?.let { add("FX bit B = ${formatByte(it)}") }
        change.fxBitC?.let {
            add("Liquid options = ${semanticOptions?.joinToString()?.ifBlank { "none" } ?: formatByte(it)}")
        }
        change.paletteFxBitflags?.let { add("Palette FX flags = ${formatByte(it)}") }
        change.tileAnimBitflags?.let { add("Tile animation flags = ${formatByte(it)}") }
        change.paletteBlend?.let { add("Palette blend = ${formatByte(it)}") }
    }

    private fun formatWord(value: Int): String = "0x" + value.toString(16).uppercase().padStart(4, '0')

    private companion object {
        const val SET_ROOM_MUSIC = "set_room_music"
        const val SET_ROOM_STATE_FIELDS = "set_room_state_fields"
        const val SET_ROOM_STATE_CONDITION = "set_room_state_condition"
        const val ADD_ROOM_STATE = "add_room_state"
        const val DUPLICATE_ROOM_STATE = "duplicate_room_state"
        const val DELETE_ROOM_STATE = "delete_room_state"
        const val REORDER_ROOM_STATES = "reorder_room_states"
        const val CREATE_ROOM = "create_room"
        const val CLONE_ROOM = "clone_room"
        const val CONFIGURE_PATCH = "configure_patch"
        const val SET_ROOM_FX = "set_room_fx"
        const val SET_PALETTE_COLORS = "set_palette_colors"
        const val PLACE_ITEM = "place_item"
        const val EDIT_ROOM_ITEM = "edit_room_item"
        const val ADD_ROOM_OBJECT = "add_room_object"
        const val EDIT_ROOM_OBJECT = "edit_room_object"
        const val SET_ROOM_SCROLL_TRIGGER_COMMANDS = "set_room_scroll_trigger_commands"
        const val ADD_ROOM_ENEMY = "add_room_enemy"
        const val EDIT_ROOM_ENEMY = "edit_room_enemy"
        const val SET_ROOM_SCROLLS = "set_room_scrolls"
        const val EDIT_ROOM_DOOR = "edit_room_door"
        const val SET_ROOM_TILES = "set_room_tiles"
        const val RESTORE_ROOM_DEFAULTS = "restore_room_defaults"
        const val CLONE_MUSIC_TRACK = "clone_music_track"
        const val RENAME_MUSIC_TRACK = "rename_music_track"
        const val REPLACE_MUSIC_TRACK = "replace_music_track"
        const val EDIT_MUSIC_TRACK = "edit_music_track"
        const val EDIT_MUSIC_INSTRUMENTS = "edit_music_instruments"
        const val CREATE_MUSIC_SAMPLE = "create_music_sample"
        const val APPLY_SOUND_PRESET = "apply_sound_preset"
        const val TOURIAN_AREA = "Tourian"
        const val MOTHER_BRAIN_RUNTIME_FX_POINTER = 0xA0A4
        const val MAX_MUSIC_NOTE_OPERATIONS = 128
        const val MAX_MUSIC_TICK = 80000
        val SCROLL_VALUE_NAMES = listOf("Red", "Blue", "Green")
        val DOOR_CLOSURE_NAMES = listOf("None", "Blue door", "Escape gate")
        val CONFIG_VALUE_ALIASES = setOf("seconds", "total_seconds", "totalSeconds")
    }
}
