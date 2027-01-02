package com.supermetroid.editor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import com.supermetroid.editor.asm.AsmPlmSourceBridge
import com.supermetroid.editor.asm.AsmPlmAuthority
import com.supermetroid.editor.asm.AsmPlmStamp
import com.supermetroid.editor.asm.AsmSourceTextChange
import com.supermetroid.editor.asm.AsmCreditsVisualEdit
import com.supermetroid.editor.asm.PLM_SOURCE_FILE
import com.supermetroid.editor.asm.FX_SOURCE_FILE
import com.supermetroid.editor.asm.ENEMY_SOURCE_FILE
import com.supermetroid.editor.asm.DOOR_SOURCE_FILE
import com.supermetroid.editor.asm.RoomAsmSourceRequest
import com.supermetroid.editor.asm.RoomAsmSourceKind
import com.supermetroid.editor.asm.AsmPlmSourceCatalog
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.asm.AsmProjectWorkspaceRepository
import com.supermetroid.editor.asm.AsmTilesetPaletteAccess
import com.supermetroid.editor.asm.AsmTilesetPaletteBridge
import com.supermetroid.editor.asm.AsmTilesetGraphicsAccess
import com.supermetroid.editor.asm.AsmTilesetGraphicsBridge
import com.supermetroid.editor.asm.AsmTilesetGraphicsKey
import com.supermetroid.editor.asm.AsmTilesetGraphicsKind
import com.supermetroid.editor.asm.AsmNativeSpriteAssetAccess
import com.supermetroid.editor.asm.AsmNativeSpriteAssetBridge
import com.supermetroid.editor.asm.AsmNativeSpriteAssetSnapshot
import com.supermetroid.editor.asm.AsmNativeSpritePaletteAccess
import com.supermetroid.editor.asm.AsmNativeSpritePaletteBridge
import com.supermetroid.editor.asm.AsmNativeSpritePaletteSnapshot
import com.supermetroid.editor.asm.AsmCinematicMapAssetAccess
import com.supermetroid.editor.asm.AsmCinematicMapAssetBridge
import com.supermetroid.editor.asm.AsmCinematicMapAssetSnapshot
import com.supermetroid.editor.asm.AsmTextSourceAccess
import com.supermetroid.editor.asm.AsmTextSourceBridge
import com.supermetroid.editor.asm.AsmTextSourceSnapshot
import com.supermetroid.editor.asm.AsmTypewriterTextAccess
import com.supermetroid.editor.asm.AsmTypewriterTextBridge
import com.supermetroid.editor.asm.AsmTypewriterTextSnapshot
import com.supermetroid.editor.asm.AsmIntroStoryTextAccess
import com.supermetroid.editor.asm.AsmIntroStoryTextBridge
import com.supermetroid.editor.asm.AsmIntroStoryTextSnapshot
import com.supermetroid.editor.asm.snapshot
import com.supermetroid.editor.asm.AsmAssetRelocationRequiredException
import com.supermetroid.editor.data.LibraryBackgroundChange
import com.supermetroid.editor.data.LibraryBackgroundEdits
import com.supermetroid.editor.data.LibraryBackgroundState
import com.supermetroid.editor.data.EmbeddedLayer2Change
import com.supermetroid.editor.rom.EditableLibraryBackground
import com.supermetroid.editor.rom.emptyDefaultFxEntry
import com.supermetroid.editor.rom.CinematicMapAssets
import com.supermetroid.editor.rom.CreditsData
import com.supermetroid.editor.rom.EnvironmentalTemperatureMenuPatch
import com.supermetroid.editor.data.PickupAppearance
import com.supermetroid.editor.data.CustomItemDef
import com.supermetroid.editor.data.CommunitySamusSpriteSource
import com.supermetroid.editor.data.DoorChange
import com.supermetroid.editor.data.DoorConnectionHistory
import com.supermetroid.editor.data.RoomCameraSnapshot
import com.supermetroid.editor.data.RoomCameraChange
import com.supermetroid.editor.data.cameraSnapshot
import com.supermetroid.editor.data.restoreCamera
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.EnemyChange
import com.supermetroid.editor.data.FxChange
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.RoomHeaderChange
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.PatchSortOrder
import com.supermetroid.editor.data.withVanillaHexPatchPreconditions
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.SaveStationSpawnChange
import com.supermetroid.editor.data.ScrollChange
import com.supermetroid.editor.data.ScrollCommand
import com.supermetroid.editor.rom.SourceSaveResource
import com.supermetroid.editor.rom.SourceEnemyPopulation
import com.supermetroid.editor.rom.indexOfEnemyChangeOriginal
import com.supermetroid.editor.rom.words
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.TemperaturePresetSetting
import com.supermetroid.editor.data.isDeclaredIncompatibleWith
import com.supermetroid.editor.data.StateDataChange
import com.supermetroid.editor.data.TILE_EDIT_LAYER_1
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.data.TilePattern
import com.supermetroid.editor.data.PatternCell
import com.supermetroid.editor.data.PatternLibrary
import com.supermetroid.editor.data.MusicTrackEdit
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.RoomPlmHistory
import com.supermetroid.editor.data.RoomPlmHistorySnapshot
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.ProjectSourceDoorReference
import com.supermetroid.editor.data.ProjectNewRoom
import com.supermetroid.editor.data.ProjectCreditsGroup
import com.supermetroid.editor.data.IntroScene
import com.supermetroid.editor.data.IntroSceneLayout
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.RoomRepository
import com.supermetroid.editor.procgen.BiomeGenerator
import com.supermetroid.editor.procgen.BiomeGenerationOptions
import com.supermetroid.editor.procgen.BiomeGenerationRect
import com.supermetroid.editor.procgen.BiomeRules
import com.supermetroid.editor.procgen.BiomeSafetyMask
import com.supermetroid.editor.procgen.BiomeTheme
import com.supermetroid.editor.procgen.LevelGrid
import com.supermetroid.editor.procgen.LearnedRoomProposal
import com.supermetroid.editor.procgen.LearnedRoomProposalProcessor
import com.supermetroid.editor.procgen.PreparedLearnedRoomCandidate
import com.supermetroid.editor.procgen.TilesetProfile
import com.supermetroid.editor.procgen.TilesetProfileCache
import com.supermetroid.editor.rom.NativeSpriteAssets
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.MapStationData
import com.supermetroid.editor.rom.PaletteEffects
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.roomSizeProblem
import com.supermetroid.editor.rom.EnemyGraphicsSlots
import com.supermetroid.editor.rom.EnemySpritemap
import com.supermetroid.editor.rom.applyEnemyChanges
import com.supermetroid.editor.rom.enemyGraphicsSizeWord
import com.supermetroid.editor.rom.inheritedEnemyGraphicsSpecies
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.LZ5Compressor
import com.supermetroid.editor.rom.PatchPickups
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.ShotGate
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.SCROLL_EXTENSION_DIRECTIONS
import com.supermetroid.editor.rom.scrollExtensionConnectsToTrigger
import com.supermetroid.editor.rom.flattened
import com.supermetroid.editor.rom.SmEditGreyDoors
import com.supermetroid.editor.rom.toRomPlmEntry
import com.supermetroid.editor.data.GreyDoorUnlock
import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.rom.RomRoomCatalog
import com.supermetroid.editor.rom.RomValidator
import com.supermetroid.editor.rom.ProjectNewRoomMaterializer
import com.supermetroid.editor.rom.RoomNamePauseMapPatch
import com.supermetroid.editor.rom.SaveLoadHeatProtectionPatch
import com.supermetroid.editor.rom.SuitPatches
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.readEditableLibraryBackground
import com.supermetroid.editor.rom.withEmbeddedLayer2
import com.supermetroid.editor.rom.displaySummary
import com.supermetroid.editor.rom.encodedSizeBytes
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.stateEditsForId
import com.supermetroid.editor.rom.stateEditsForSourceIndex
import com.supermetroid.editor.rom.SpcData
import com.supermetroid.editor.rom.TextData
import com.supermetroid.editor.rom.TextEntry
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.toSigned16
import com.supermetroid.editor.rom.toUnsigned16
import io.github.oshai.kotlinlogging.KotlinLogging
import java.io.File

private val editorStateLog = KotlinLogging.logger {}

internal fun EditorLogHistory.log(text: String) {
    record(text)
    when {
        text.startsWith("ERROR") || text.contains(" ERROR:") -> editorStateLog.error { text }
        text.startsWith("WARN") || text.contains(" WARN:") -> editorStateLog.warn { text }
        else -> editorStateLog.info { text }
    }
}

internal fun writePng(filePath: String, pixels: IntArray, w: Int, h: Int): Boolean {
    return try {
        val img = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        img.setRGB(0, 0, w, h, pixels, 0, w)
        javax.imageio.ImageIO.write(img, "png", java.io.File(filePath))
    } catch (_: Exception) { false }
}

data class FloatingMapSelection(val x: Int, val y: Int)

internal data class TilesetPaletteEditingStatus(
    val editable: Boolean,
    val sourceManaged: Boolean,
    val message: String? = null,
    val affectedTilesetIds: List<Int> = emptyList(),
)

internal data class AiPaletteMutationState(
    val paletteId: String,
    val overrideKey: String,
    val overrideValue: String?,
    val effectKey: String,
    val effectValue: String?,
    val sourceTilesetId: Int? = null,
    val sourceAssetPath: String? = null,
    val sourceBytes: ByteArray? = null,
    val affectedTilesetIds: List<Int> = emptyList(),
) {
    fun sameAs(other: AiPaletteMutationState): Boolean =
        paletteId == other.paletteId && overrideKey == other.overrideKey && overrideValue == other.overrideValue &&
            effectKey == other.effectKey && effectValue == other.effectValue &&
            sourceTilesetId == other.sourceTilesetId && sourceAssetPath == other.sourceAssetPath &&
            affectedTilesetIds == other.affectedTilesetIds && when {
                sourceBytes == null -> other.sourceBytes == null
                other.sourceBytes == null -> false
                else -> sourceBytes.contentEquals(other.sourceBytes)
            }
}

internal data class AiPaletteMutation(
    val before: AiPaletteMutationState,
    val after: AiPaletteMutationState,
)

internal data class TilesetGraphicsEditingStatus(
    val editable: Boolean,
    val sourceManaged: Boolean,
    val message: String? = null,
    val affectedTilesetIds: List<Int> = emptyList(),
)

internal data class NativeSpriteEditingStatus(
    val editable: Boolean,
    val sourceManaged: Boolean,
    val modified: Boolean = false,
    val message: String? = null,
)

internal sealed interface TilesetAssetRelocationProposal {
    val projectFilePath: String
    val assetPath: String
    val requiredBytes: Int
    val inPlaceCapacity: Int
    val affectedTilesetIds: List<Int>
    val sourceFileId: String

    data class Graphics(
        override val projectFilePath: String,
        override val assetPath: String,
        override val requiredBytes: Int,
        override val inPlaceCapacity: Int,
        override val affectedTilesetIds: List<Int>,
        override val sourceFileId: String,
        val kind: AsmTilesetGraphicsKind,
        val tilesetId: Int?,
        val rawData: ByteArray,
        val expectedSourceBytes: ByteArray,
    ) : TilesetAssetRelocationProposal

    data class Palette(
        override val projectFilePath: String,
        override val assetPath: String,
        override val requiredBytes: Int,
        override val inPlaceCapacity: Int,
        override val affectedTilesetIds: List<Int>,
        override val sourceFileId: String,
        val tilesetId: Int,
        val rawData: ByteArray,
        val expectedSourceBytes: ByteArray,
    ) : TilesetAssetRelocationProposal

    data class NativeSpriteGraphics(
        override val projectFilePath: String,
        override val assetPath: String,
        override val requiredBytes: Int,
        override val inPlaceCapacity: Int,
        override val sourceFileId: String,
        val sourceKey: String,
        val rawData: ByteArray,
        val expectedSourceBytes: ByteArray,
        override val affectedTilesetIds: List<Int> = emptyList(),
    ) : TilesetAssetRelocationProposal

    data class CinematicMap(
        override val projectFilePath: String,
        override val assetPath: String,
        override val requiredBytes: Int,
        override val inPlaceCapacity: Int,
        override val sourceFileId: String,
        val sourceKey: String,
        val rawData: ByteArray,
        val expectedSourceBytes: ByteArray,
        override val affectedTilesetIds: List<Int> = emptyList(),
    ) : TilesetAssetRelocationProposal

    data class TypewriterText(
        override val projectFilePath: String,
        override val assetPath: String,
        override val requiredBytes: Int,
        override val inPlaceCapacity: Int,
        override val sourceFileId: String,
        val entry: TextEntry,
        val rawData: ByteArray,
        val expected: AsmTypewriterTextSnapshot,
        override val affectedTilesetIds: List<Int> = emptyList(),
    ) : TilesetAssetRelocationProposal
}

data class EffectiveSaveStationSpawn(
    val area: Int,
    val saveIndex: Int,
    val roomId: Int,
    val doorPtr: Int,
    val scrollX: Int,
    val scrollY: Int,
    val samusY: Int,
    val samusX: Int,
    val pcOffset: Int?,
    val source: String,
    val sourceDoor: ProjectSourceDoorReference? = null,
) {
    val samusXSigned: Int get() = samusX.toSigned16()
    val samusYSigned: Int get() = samusY.toSigned16()
}

data class RoomAreaReassignmentResult(
    val success: Boolean,
    val message: String,
    val sourceArea: Int,
    val targetArea: Int,
    val updatedDoorCount: Int = 0,
    val destinationMapX: Int? = null,
    val destinationMapY: Int? = null,
) {
    internal var sourceHistory: com.supermetroid.editor.asm.AsmRoomAreaMoveHistory? = null
}

data class ProjectRoomDeletionReference(
    val kind: String,
    val description: String,
)

data class ProjectRoomDeletionPreview(
    val roomId: Int,
    val roomName: String,
    val removalSummary: List<String>,
    val blockers: List<ProjectRoomDeletionReference>,
) {
    val canDelete: Boolean get() = blockers.isEmpty()
}

internal data class AreaSaveMigrationPlan(
    val plmReplacements: List<Pair<RomParser.PlmEntry, Int>> = emptyList(),
    val spawnOverrides: List<SaveStationSpawnChange> = emptyList(),
    val migratedSlotCount: Int = 0,
    val reconstructedSlotCount: Int = 0,
    val sourceRecords: List<SourceSaveResource> = emptyList(),
)

private data class AreaSaveMigrationPlanning(
    val plan: AreaSaveMigrationPlan? = null,
    val error: String? = null,
)

private data class MapSelectionBounds(
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
)

internal data class MapSelectionProperties(
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
    val tileCount: Int,
    val metatile: Int,
    val blockType: Int?,
    val bts: Int?,
)

internal data class DoorCapPlacement(
    val anchorX: Int,
    val anchorY: Int,
    val direction: String,
    val doorwayX: Int,
    val doorwayY: Int,
    val snappedToDoorway: Boolean,
)

// ─── Editor State ───────────────────────────────────────────────

private data class ItemScopeSnapshot(
    val commonChanges: List<PlmChange>,
    val stateChanges: Map<String, List<PlmChange>>,
    val workingPlms: List<RomParser.PlmEntry>,
    val saveSpawns: List<SaveStationSpawnChange>,
    val commonScrollCommands: Map<String, List<ScrollCommand>>,
    val stateScrollCommands: Map<String, Map<String, List<ScrollCommand>>>,
)

private data class ItemScopeUndo(
    val before: List<RomParser.PlmEntry>,
    val after: List<RomParser.PlmEntry>,
)

class EditorState(
    private val patchFavoriteStore: PatchFavoriteStore = PatchFavoriteStore(),
) {
    internal var testMode = false

    /** One-shot paint buffer. A connection is local to one room and must never become a freehand brush. */
    internal var doorStamp by mutableStateOf<DoorPaint?>(null)
        private set
    private var ordinaryBrush by mutableStateOf<TileBrush?>(null)
    var brush: TileBrush?
        get() = ordinaryBrush
        internal set(value) {
            doorStamp = null
            ordinaryBrush = value
        }

    private var selectedTool by mutableStateOf(EditorTool.SELECT)
    var activeTool: EditorTool
        get() = selectedTool
        set(value) {
            if (value != EditorTool.PAINT) doorStamp = null
            selectedTool = value
        }
    var activeRoomLayer by mutableStateOf(RoomEditLayer.LAYER1)

    /** Map selection rectangle in block coordinates (inclusive). */
    var mapSelStart by mutableStateOf<Pair<Int, Int>?>(null)
    var mapSelEnd by mutableStateOf<Pair<Int, Int>?>(null)
    var floatingSelection by mutableStateOf<FloatingMapSelection?>(null)
        private set

    /** Selection rectangle in tileset: (startCol, startRow, endCol, endRow). */
    var tilesetSelStart by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    var tilesetSelEnd by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    /** Last sampled palette row (set by sample tool). Palette editor reads this. */
    var sampledPaletteRow by mutableStateOf(-1)
    var sampledPaletteCol by mutableStateOf(-1)
    internal var roomPaletteSamplePending by mutableStateOf(false)
        private set

    internal fun consumeRoomPaletteSample() {
        roomPaletteSamplePending = false
    }

    /** Incremented when palette colors change — triggers reactive re-read in pixel editor and tileset grid. */
    var paletteVersion by mutableStateOf(0)

    /** Incremented when the project-owned community Samus source changes. */
    var samusSourceVersion by mutableStateOf(0)
        private set

    val undoStack = mutableListOf<EditOperation>()
    val redoStack = mutableListOf<EditOperation>()
    private var roomHistoryOrder = 0L
    var undoVersion by mutableStateOf(0)
        private set
    private sealed interface NativeSpriteSourceUndo {
        val projectFilePath: String

        data class Pixels(
            override val projectFilePath: String,
            val before: AsmNativeSpriteAssetSnapshot,
            val after: AsmNativeSpriteAssetSnapshot,
        ) : NativeSpriteSourceUndo

        data class Palette(
            override val projectFilePath: String,
            val before: AsmNativeSpritePaletteSnapshot,
            val after: AsmNativeSpritePaletteSnapshot,
        ) : NativeSpriteSourceUndo

        data class CinematicMap(
            override val projectFilePath: String,
            val before: AsmCinematicMapAssetSnapshot,
            val after: AsmCinematicMapAssetSnapshot,
        ) : NativeSpriteSourceUndo

        data class Text(
            override val projectFilePath: String,
            val entry: TextEntry,
            val before: AsmTextSourceSnapshot,
            val after: AsmTextSourceSnapshot,
        ) : NativeSpriteSourceUndo

        data class TypewriterText(
            override val projectFilePath: String,
            val entry: TextEntry,
            val before: AsmTypewriterTextSnapshot,
            val after: AsmTypewriterTextSnapshot,
        ) : NativeSpriteSourceUndo

        data class IntroStoryText(
            override val projectFilePath: String,
            val entry: TextEntry,
            val before: AsmIntroStoryTextSnapshot,
            val after: AsmIntroStoryTextSnapshot,
        ) : NativeSpriteSourceUndo
    }
    private val nativeSpriteSourceUndo = java.util.IdentityHashMap<EditOperation, NativeSpriteSourceUndo>()

    private val pendingEdits = mutableListOf<TileEdit>()
    private val pendingPositions = mutableSetOf<Long>()
    private val pendingPlmAdds = mutableListOf<PlmChange>()
    private val pendingPlmRemoves = mutableListOf<PlmChange>()
    private var pendingItemBefore: ItemScopeSnapshot? = null
    private var pendingItemScope: ItemStateScope? = null
    private var pendingPlmGeometry: ByteArray? = null
    private data class SourcePatternStroke(
        val owner: SmEditProject,
        val room: RoomEdits,
        val stateId: String,
        val levelId: String,
        val width: Int,
        val height: Int,
        val before: String,
        val plmsBefore: List<RomParser.PlmEntry>,
        val stamps: MutableList<AsmPlmStamp> = mutableListOf(),
    )
    private var pendingSourcePattern: SourcePatternStroke? = null
    private val itemScopeSnapshots = java.util.IdentityHashMap<EditOperation, ItemScopeUndo>()
    private val layouts = RoomLayoutEditSession()
    val pendingLayoutEditScope get() = layouts.pending

    var project by mutableStateOf(SmEditProject(romPath = ""))
        private set
    private var projectBuildSettingsRevision by mutableStateOf(0)
    val projectBuildVersionMajor: Int
        get() {
            projectBuildSettingsRevision
            return project.versionMajor
        }
    val projectBuildVersionMinor: Int
        get() {
            projectBuildSettingsRevision
            return project.versionMinor
        }
    val projectBuildName: String
        get() {
            projectBuildSettingsRevision
            return project.buildName
        }
    var projectFilePath: String = ""
        private set
    private var sourceRomData: ByteArray? = null
    private var sourceRoomCatalog: RomRoomCatalog? = null
    private var projectRoomWorkspaceParser: RomParser? = null
    // Only the workspace owns editable display names. Keep each parser's list separate.
    private var workspaceRooms: MutableList<RoomInfo>? = null
    internal fun matchesRoomSourceContext(base: RomParser): Boolean = currentRomParser === base ||
        currentRomParser != null && currentRomParser === projectRoomWorkspaceParser && sourceRomData?.contentEquals(base.getRomData()) == true

    var workingLevelData: ByteArray? = null
        private set
    var originalLevelData: ByteArray? = null
        private set
    var workingBlocksWide: Int = 0
        private set
    var workingBlocksTall: Int = 0
        private set
    var currentRoomId by mutableStateOf(0)
        private set
    var currentTilesetId by mutableStateOf(0)
        private set
    /** The loaded room's tileset as stored in the ROM (before project overrides). */
    private var romTilesetId: Int = 0
    private var currentBgScrolling: Int = 0
    private var currentArea: Int = 0
    private var currentIncomingDoorPtrs: List<Int> = emptyList()
    private var currentAreaRomSaveEntries: Map<Int, RomParser.Companion.SaveEntry> = emptyMap()
    private var currentAreaSaveEntryCount: Int = 0
    private var vanillaSaveIndicesByArea: Map<Int, Set<Int>> = emptyMap()
    /** Currently active room state index (0 = first conditional, last = default). */
    var currentStateIndex: Int = -1
        private set
    /** Stable project state identity; new/reordered states do not have a unique ROM source index. */
    var currentStateId by mutableStateOf<String?>(null)
        private set
    /** Placement preference only. Existing objects keep their observed membership. */
    var itemEditScope by mutableStateOf(ItemStateScope.ALL_STATES)
        private set
    private val plmEditScopeOverrides = mutableStateMapOf<String, ItemStateScope>()
    private var currentRomParser: RomParser? = null
    internal val roomSourceParser: RomParser? get() = currentRomParser
    internal val musicRoomParser: RomParser? get() = projectRoomWorkspaceParser ?: currentRomParser
    private val saves = ProjectSaveCoordinator(this)
    internal val sourceWorkspace get() = asmSourceWorkspace
    internal val lastRoomBuild get() = saves.lastBuild
    internal val currentBuildStamp get() = saves.buildStamp
    /** Capture the current base by reference. Copy it off the UI thread only if a saved workspace is needed. */
    internal fun captureWorkspaceBase(): Lazy<ByteArray>? = sourceRomData?.let { base -> lazy { base.copyOf() } }

    internal fun buildSourceParser(fallback: RomParser): RomParser =
        sourceRomData?.let { RomParser(it.copyOf(), sourceRoomCatalog) } ?: fallback
    var dirty: Boolean
        get() = saves.dirty
        private set(value) = saves.recordDirty(value)
    val projectSaveInProgress get() = saves.projectSaveInProgress

    /** Monotonic counter incremented each time any room is edited. */
    private var _editCounter = 0L

    /** Maps roomId → last-edit counter value. Higher = more recently edited. */
    private val _roomEditOrder = mutableMapOf<Int, Long>()
    val roomEditOrder: Map<Int, Long> get() = _roomEditOrder

    fun markDirty() {
        dirty = true
        _roomEditOrder[currentRoomId] = ++_editCounter
    }

    /** Notify Compose and save-race tracking after an approved external semantic edit. */
    internal fun recordExternalRoomMutation(roomIds: Collection<Int>) {
        dirty = true
        editVersion++
        roomIds.forEach { roomId -> _roomEditOrder[roomId] = ++_editCounter }
    }

    /** Rebuild project-owned room pointers after an approval-backed room graph transition. */
    internal fun rebuildAfterExternalRoomGraphMutation(fallbackParser: RomParser): RomParser {
        dirty = true
        editVersion++
        return if (sourceRomData == null) prepareWorkspaceParser(fallbackParser) else prepareWorkspaceParser()
    }

    /** Install an isolated project snapshot before a detached AI planning editor loads any room. */
    internal fun installDetachedAiPlanningProject(snapshot: SmEditProject) {
        check(currentRoomId == 0 && currentRomParser == null) { "Detached AI planning must start from an unused editor state." }
        project = snapshot
    }

    /** Notify patch UI and save-race tracking after an approved external semantic edit. */
    internal fun recordExternalPatchMutation() {
        dirty = true
        patchVersion++
    }

    /** Refresh item overlays after an approved external PLM/source transition. */
    internal fun recordExternalItemMutation(roomId: Int) {
        dirty = true
        editVersion++
        _roomEditOrder[roomId] = ++_editCounter
        if (currentRoomId != roomId) return
        if (hasManagedPlms()) {
            refreshLinkedPlms()
        } else {
            currentRomParser?.let { parser ->
                _workingPlms.clear()
                _workingPlms.addAll(effectiveCurrentStatePlms(parser))
                _editVersionState.value++
            }
        }
    }

    /** Refresh enemy overlays after an approved population/GFX or source transition. */
    internal fun recordExternalEnemyMutation(roomId: Int) {
        dirty = true
        editVersion++
        _roomEditOrder[roomId] = ++_editCounter
        if (currentRoomId == roomId) refreshEnemies()
    }

    /** Refresh the initial camera grid after an approved project/source transition. */
    internal fun recordExternalInitialScrollMutation(roomId: Int) {
        dirty = true
        editVersion++
        _roomEditOrder[roomId] = ++_editCounter
        if (currentRoomId == roomId) refreshInitialScrolls()
    }

    /** Refresh connection and incoming-door state semantics after an approved DoorDef transition. */
    internal fun recordExternalDoorMutation(roomId: Int) {
        dirty = true
        editVersion++
        _roomEditOrder[roomId] = ++_editCounter
        if (currentRoomId != roomId) return
        if (hasManagedDoors(roomId)) refreshDoorSource()
        else currentRomParser?.let { doorEntries = effectiveDoorsForRoom(roomId, it) }
        refreshSelectors()
    }

    internal fun requireIdleRoomCanvas(roomId: Int) {
        if (currentRoomId != roomId) return
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
            pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) {
            "Finish the active room edit before continuing."
        }
    }

    /** Refresh the active canvas after an approved external room-layout transition. */
    internal fun recordExternalRoomLayoutMutation(roomId: Int) {
        recordExternalRoomMutation(listOf(roomId))
        if (currentRoomId != roomId) return
        val parser = currentRomParser ?: return
        val key = project.roomKey(roomId)
        val room = project.rooms[key]
        val hadLegacyManifest = room?.states?.isEmpty() == true
        val stateId = currentStateId
            ?: room?.stateEditsForSourceIndex(currentStateIndex)?.id
            ?: return
        switchRoomState(stateId, parser)
        // Switching states can materialize a manifest for viewing legacy edits.
        // Keep the models used by AI undo and redo identical to their snapshots.
        if (hadLegacyManifest) room?.states?.clear()
        if (room == null && project.rooms[key]?.hasEdits == false) {
            project.rooms.remove(key)
        }
    }

    private val roomReskinUndo = mutableMapOf<Int, ArrayDeque<RoomReskinHistory>>()
    private val roomReskinRedo = mutableMapOf<Int, ArrayDeque<RoomReskinHistory>>()

    internal fun canRestoreRoomReskin(undo: Boolean): Boolean {
        val history = (if (undo) roomReskinUndo else roomReskinRedo)[currentRoomId]?.lastOrNull() ?: return false
        return history.project === project && history.parser === currentRomParser
    }

    internal fun applyRoomReskin(history: RoomReskinHistory, previewVersion: Int): Boolean = runCatching {
        require(previewVersion == editVersion) { "The project changed. Refresh the preview first." }
        replaceRoomReskin(history, applying = true)
        roomReskinUndo.getOrPut(currentRoomId, ::ArrayDeque).addLast(history)
        roomReskinRedo.remove(currentRoomId)
        postStatus("Reskinned room ${hex16(currentRoomId)}.")
        true
    }.getOrElse { postStatus(it.message ?: "Could not reskin this room."); false }

    internal fun restoreRoomReskin(undo: Boolean): Boolean = runCatching {
        require(canRestoreRoomReskin(undo)) { "No matching reskin for this room." }
        val from = (if (undo) roomReskinUndo else roomReskinRedo).getValue(currentRoomId)
        val to = if (undo) roomReskinRedo else roomReskinUndo
        val history = from.last()
        replaceRoomReskin(history, applying = !undo)
        from.removeLast()
        to.getOrPut(currentRoomId, ::ArrayDeque).addLast(history)
        postStatus("${if (undo) "Undid" else "Redid"} the room reskin.")
        true
    }.getOrElse { postStatus(it.message ?: "Could not restore this room reskin."); false }

    private fun replaceRoomReskin(history: RoomReskinHistory, applying: Boolean) {
        val change = history.change
        require(history.project === project && history.parser === currentRomParser && change.roomId == currentRoomId) {
            "The active room changed. Reopen the preview."
        }
        requireIdleRoomCanvas(currentRoomId)
        val key = project.roomKey(currentRoomId)
        val expected = if (applying) change.before else change.after
        val live = project.rooms[key]
        require(live == expected || expected == null && live?.hasEdits == false) {
            "This room has newer edits. Review them before changing its reskin."
        }
        val replacement = if (applying) change.after else change.before
        if (replacement == null) project.rooms.remove(key)
        else project.rooms[key] = com.supermetroid.editor.asm.snapshotRoomForResize(replacement)
        recordExternalRoomLayoutMutation(currentRoomId)
    }

    internal fun updateAsmDebugWatches(watches: List<com.supermetroid.editor.data.ProjectAsmDebugWatch>): Boolean {
        if (project.asmWorkspace.debugWatches == watches) return false
        project.asmWorkspace.debugWatches.clear()
        project.asmWorkspace.debugWatches.addAll(watches)
        // Watches must participate in save-race detection without making ROM
        // previews, symbols, or source builds stale: they cannot affect bytes.
        saves.recordDirty(true, affectsBuild = false)
        return true
    }

    private var asmModeRevision by mutableStateOf(0)
    private val asmVisualWorkspaceRepository = AsmProjectWorkspaceRepository()
    private val asmTilesetPaletteBridge = AsmTilesetPaletteBridge(asmVisualWorkspaceRepository)
    private var asmTilesetPaletteAccesses: Map<Int, AsmTilesetPaletteAccess> = emptyMap()
    private var asmTilesetPaletteAccessRevision = Long.MIN_VALUE
    private val asmTilesetGraphicsBridge = AsmTilesetGraphicsBridge(asmVisualWorkspaceRepository)
    private var asmTilesetGraphicsAccesses: Map<AsmTilesetGraphicsKey, AsmTilesetGraphicsAccess> = emptyMap()
    private var asmTilesetGraphicsAccessRevision = Long.MIN_VALUE
    private val asmNativeSpriteAssetBridge = AsmNativeSpriteAssetBridge(asmVisualWorkspaceRepository)
    private var asmNativeSpriteAccesses: Map<String, AsmNativeSpriteAssetAccess> = emptyMap()
    private var asmNativeSpriteAccessRevision = Long.MIN_VALUE
    private val asmNativeSpritePaletteBridge = AsmNativeSpritePaletteBridge(asmVisualWorkspaceRepository)
    private var asmNativeSpritePaletteAccesses: Map<Int, AsmNativeSpritePaletteAccess> = emptyMap()
    private var asmNativeSpritePaletteAccessRevision = Long.MIN_VALUE
    private val asmCinematicMapAssetBridge = AsmCinematicMapAssetBridge(asmVisualWorkspaceRepository)
    private var asmCinematicMapAccesses: Map<String, AsmCinematicMapAssetAccess> = emptyMap()
    private var asmCinematicMapAccessRevision = Long.MIN_VALUE
    private val asmTextSourceBridge = AsmTextSourceBridge(asmVisualWorkspaceRepository)
    private var asmTextSourceAccesses: Map<String, AsmTextSourceAccess> = emptyMap()
    private var asmTextSourceAccessRevision = Long.MIN_VALUE
    private val asmTypewriterTextBridge = AsmTypewriterTextBridge(asmVisualWorkspaceRepository)
    private var asmTypewriterTextAccesses: Map<String, AsmTypewriterTextAccess> = emptyMap()
    private var asmTypewriterTextAccessRevision = Long.MIN_VALUE
    private val asmIntroStoryTextBridge = AsmIntroStoryTextBridge(asmVisualWorkspaceRepository)
    private var asmIntroStoryTextAccesses: Map<String, AsmIntroStoryTextAccess> = emptyMap()
    private var asmIntroStoryTextAccessRevision = Long.MIN_VALUE
    private var asmRoomTilesetVisualRevision = Long.MIN_VALUE
    private var asmEditorTilesetVisualRevision = Long.MIN_VALUE
    private var asmSourceWorkspace by mutableStateOf<AsmWorkspaceState?>(null)
    internal var pendingTilesetAssetRelocation by mutableStateOf<TilesetAssetRelocationProposal?>(null)
        private set

    /** Live source revision shared by ASM-backed visual resources. */
    internal val asmTilesetSourceRevision: Long
        get() = asmSourceWorkspace?.takeIf(AsmWorkspaceState::hasProjectWorkspace)?.sourceBufferRevision ?: -1L

    internal val asmVisualSourceRevision: Long get() = asmTilesetSourceRevision

    internal fun attachAsmWorkspaceState(workspace: AsmWorkspaceState) {
        if (asmSourceWorkspace === workspace) return
        asmSourceWorkspace = workspace
        workspace.observeProjectRevision(saves.revisionNumber)
        invalidateAsmTilesetState()
    }

    private fun invalidateAsmTilesetState() {
        asmTilesetPaletteAccesses = emptyMap()
        asmTilesetGraphicsAccesses = emptyMap()
        asmNativeSpriteAccesses = emptyMap()
        asmNativeSpritePaletteAccesses = emptyMap()
        asmCinematicMapAccesses = emptyMap()
        asmTextSourceAccesses = emptyMap()
        asmTypewriterTextAccesses = emptyMap()
        asmIntroStoryTextAccesses = emptyMap()
        asmTilesetPaletteAccessRevision = Long.MIN_VALUE
        asmTilesetGraphicsAccessRevision = Long.MIN_VALUE
        asmNativeSpriteAccessRevision = Long.MIN_VALUE
        asmNativeSpritePaletteAccessRevision = Long.MIN_VALUE
        asmCinematicMapAccessRevision = Long.MIN_VALUE
        asmTextSourceAccessRevision = Long.MIN_VALUE
        asmTypewriterTextAccessRevision = Long.MIN_VALUE
        asmIntroStoryTextAccessRevision = Long.MIN_VALUE
        asmRoomTilesetVisualRevision = Long.MIN_VALUE
        asmEditorTilesetVisualRevision = Long.MIN_VALUE
        pendingTilesetAssetRelocation = null
    }
    internal val asmNavigationEnabled: Boolean get() {
        asmModeRevision // Nested project flags are not Compose state; mode changes must invalidate links.
        return projectAsmNavigationEnabled(project)
    }
    /** Structured room resources use the same source workflow for native and project rooms. */
    private val usesRoomAsmAuthoring: Boolean get() = project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE

    /**
     * Persist the opt-in ASM workspace contract without treating it as a room edit.
     * Enabling the editable workspace also makes it the build source: otherwise a
     * user can successfully edit ASM while exports silently continue from the ROM.
     */
    fun enableProjectAsmWorkspace(sourceRevision: String) {
        if (
            project.asmWorkspace.enabled &&
            project.asmWorkspace.sourceRevision == sourceRevision &&
            project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE
        ) return
        project.asmWorkspace.enabled = true
        project.asmWorkspace.sourceRevision = sourceRevision
        project.asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        invalidateAsmTilesetState()
        asmModeRevision++
        dirty = true
    }

    fun setProjectRomBuildMode(mode: ProjectRomBuildMode) {
        if (mode == ProjectRomBuildMode.PATCHED_ROM && (project.asmWorkspace.plmSourceBindings.isNotEmpty() ||
                project.rooms.values.any { it.asmDoorSourceVersion != 0 || it.asmStateSelectorsSourceVersion != 0 || it.asmRoomPropertiesSourceVersion != 0 || it.asmLayoutSourceVersion != 0 || it.asmPlmSourceVersion != 0 || it.asmInitialScrollSourceVersion != 0 || it.asmFxSourceVersion != 0 || it.asmEnemySourceVersion != 0 })) {
            postStatus("Source-authored room data requires ASM mode.")
            return
        }
        if (project.asmWorkspace.buildMode == mode) return
        project.asmWorkspace.buildMode = mode
        invalidateAsmTilesetState()
        asmModeRevision++
        dirty = true
    }

    fun setProjectRomExpansion(enabled: Boolean) {
        if (project.asmWorkspace.expandRomTo4MiB == enabled) return
        project.asmWorkspace.expandRomTo4MiB = enabled
        asmModeRevision++
        dirty = true
    }

    fun setProjectBuildVersion(major: Int, minor: Int) {
        require(major in 0..255 && minor in 0..255) { "ROM build version components must be between 0 and 255." }
        if (project.versionMajor == major && project.versionMinor == minor) return
        project.versionMajor = major
        project.versionMinor = minor
        projectBuildSettingsRevision++
        dirty = true
    }

    fun setProjectBuildName(name: String) {
        if (project.buildName == name) return
        project.buildName = name
        projectBuildSettingsRevision++
        dirty = true
    }

    fun setCommunitySamusSource(source: CommunitySamusSpriteSource): Boolean {
        if (project.customGfx.samusCommunitySource == source) return false
        project.customGfx.samusCommunitySource = source
        runCatching {
            ProjectSourceImageArchive.store(
                projectFilePath,
                "samus:community",
                source.sourceName,
                java.util.Base64.getDecoder().decode(source.pngBase64),
            )
        }.onSuccess { it?.let { reference -> project.sourceImages["samus:community"] = reference } }
            .onFailure {
                postStatus("Samus was imported, but its source image could not be archived: ${it.message}")
                logHistory.log("WARN: Could not archive Samus source ${source.sourceName}. ${it.message.orEmpty()}")
            }
        dirty = true
        samusSourceVersion++
        syncAutomaticCredits()
        val status = if (source.injectionArtifact != null) "ROM ready" else "preview source"
        logHistory.log("Selected community Samus ${source.displayName} for the project ($status)")
        return true
    }

    internal fun recordProjectSourceImage(assetKey: String, reference: com.supermetroid.editor.data.ProjectSourceImageReference?) {
        if (reference != null && project.sourceImages.put(assetKey, reference) != reference) dirty = true
    }

    fun restoreBaseRomSamus(): Boolean {
        if (project.customGfx.samusCommunitySource == null) return false
        project.customGfx.samusCommunitySource = null
        dirty = true
        samusSourceVersion++
        syncAutomaticCredits()
        logHistory.log("Restored Samus from the project's base ROM")
        return true
    }

    internal fun notifyProjectMutation(romParser: RomParser? = null) {
        dirty = true
        if (romParser != null && currentRoomId != 0) {
            val baseRoom = romParser.readRoomHeader(currentRoomId)
            if (baseRoom != null) {
                currentArea = project.rooms[project.roomKey(currentRoomId)]?.effectiveHeaderChange?.area ?: baseRoom.area
                refreshVanillaSaveIndices(romParser)
                currentAreaSaveEntryCount = romParser.saveEntryCount(currentArea)
                currentAreaRomSaveEntries = (0 until currentAreaSaveEntryCount.coerceAtMost(RomParser.SAVE_STATION_SLOT_COUNT))
                    .mapNotNull { index -> romParser.readSaveEntry(currentArea, index)?.let { index to it } }
                    .toMap()

                val effectiveDoors = effectiveDoorsForRoom(currentRoomId, romParser)
                _workingDoors.clear()
                _workingDoors.addAll(effectiveDoors)
                _workingPlms.clear()
                _workingPlms.addAll(effectiveCurrentStatePlms(romParser))
            }
        }
        editVersion++
    }

    // ── Sprite editor state objects ───────────────────────────────────────

    var spriteVersion by mutableStateOf(0)
        private set

    internal val nativeSprites = NativeSpriteEditorState(
        customGfx = { project.customGfx },
        asmAccess = ::asmNativeSpriteAccess,
        saveAsmPixels = ::saveNativeSpritePixels,
        restoreAsmPixels = ::restoreNativeSpritePixels,
        asmPaletteAccess = ::asmNativeSpritePaletteAccess,
        asmPaletteAccessAll = ::asmNativeSpritePaletteAccessAll,
        saveAsmPalette = ::saveNativeSpritePalette,
        restoreAsmPalette = ::restoreNativeSpritePalette,
        asmCinematicMapAccessAll = ::asmCinematicMapAccessAll,
        onBlocked = ::postStatus,
        onDirty = {
            invalidateSpriteEditorCaches()
            dirty = true
            spriteVersion++
            editVersion++
            paletteVersion++
        },
    )

    internal val cinematicMaps = CinematicMapEditorState(
        asmAccess = ::asmCinematicMapAccess,
        saveAsm = ::saveCinematicMap,
        restoreAsm = ::restoreCinematicMap,
        onDirty = { dirty = true; spriteVersion++; editVersion++ },
    )

    val enemySprite = EnemySpriteEditorState(
        customGfx = { project.customGfx },
        onDirty = {
            invalidateSpriteEditorCaches()
            dirty = true
            spriteVersion++
            editVersion++
            paletteVersion++
        },
    )

    val phantoonSprite = PhantoonSpriteEditorState(
        customGfx = { project.customGfx },
        applyCustomGfx = ::applyCustomGfxToTileGraphics,
        onDirty = {
            invalidateSpriteEditorCaches()
            dirty = true
            spriteVersion++
            editVersion++
        },
    )

    val draygonSprite = DraygonSpriteEditorState(
        customGfx = { project.customGfx },
        loadEnemyTileData = { parser, speciesId -> enemySprite.loadEnemyTileData(parser, speciesId) },
        applyCustomGfx = ::applyCustomGfxToTileGraphics,
    )

    val crocomireSprite = CrocomireSpriteEditorState(
        loadEnemyTileData = { parser, speciesId -> enemySprite.loadEnemyTileData(parser, speciesId) },
        loadEnemyPalette = { parser, speciesId -> enemySprite.loadEnemyPalette(parser, speciesId) },
        applyCustomGfx = ::applyCustomGfxToTileGraphics,
    )

    val sporeSpawnSprite = SporeSpawnSpriteEditorState(
        loadEnemyTileData = { parser, speciesId -> enemySprite.loadEnemyTileData(parser, speciesId) },
    )

    val metroidSprite = MetroidSpriteEditorState(
        loadEnemyTileData = { parser, speciesId -> enemySprite.loadEnemyTileData(parser, speciesId) },
    )

    val botwoonSprite = BotwoonSpriteEditorState(
        loadEnemyTileData = { parser, speciesId -> enemySprite.loadEnemyTileData(parser, speciesId) },
    )

    val torizoSprite = TorizoSpriteEditorState(
        loadEnemyTileData = { parser, speciesId -> enemySprite.loadEnemyTileData(parser, speciesId) },
    )

    val motherBrainSprite = MotherBrainSpriteEditorState(
        loadEnemyTileData = { parser, speciesId -> enemySprite.loadEnemyTileData(parser, speciesId) },
    )

    val ridleySprite = RidleySpriteEditorState(
        loadEnemyTileData = { parser, speciesId -> enemySprite.loadEnemyTileData(parser, speciesId) },
    )

    val kraidSprite = KraidSpriteEditorState(
        customGfx = { project.customGfx },
        loadEnemyTileData = { parser, speciesId -> enemySprite.loadEnemyTileData(parser, speciesId) },
        applyCustomGfx = ::applyCustomGfxToTileGraphics,
        onDirty = {
            invalidateSpriteEditorCaches()
            dirty = true
            spriteVersion++
            editVersion++
        },
    )

    private fun invalidateSpriteEditorCaches() {
        phantoonSprite.invalidate()
        draygonSprite.invalidate()
        crocomireSprite.invalidate()
        sporeSpawnSprite.invalidate()
        metroidSprite.invalidate()
        botwoonSprite.invalidate()
        torizoSprite.invalidate()
        motherBrainSprite.invalidate()
        ridleySprite.invalidate()
        kraidSprite.invalidate()
    }

    /** Incremented on every edit to trigger map re-render + update room edit order. */
    private val _editVersionState = mutableStateOf(0)
    var editVersion: Int
        get() = _editVersionState.value
        private set(value) {
            _editVersionState.value = value
            if (currentRoomId != 0) {
                _roomEditOrder[currentRoomId] = ++_editCounter
            }
        }

    /** Incremented when a new ROM is loaded to force full UI refresh. */
    var romVersion by mutableStateOf(0)
        private set

    /** Mouse position on the map in block coordinates (for cursor preview). -1 = off map. */
    var hoverBlockX by mutableStateOf(-1)
    var hoverBlockY by mutableStateOf(-1)

    /** Target block coordinates to scroll to (set by item click, consumed by MapCanvas). */
    var scrollTargetBlockX by mutableStateOf(-1)
    var scrollTargetBlockY by mutableStateOf(-1)

    /** Tile info at hover position (metatile index, block type). */
    var hoverTileWord by mutableStateOf(0)
        private set

    internal var logHistory by mutableStateOf(EditorLogHistory())
        private set

    private fun resetProjectHistory() {
        saves.resetBuildHistory()
        logHistory = EditorLogHistory()
        statusMessage = ""
        statusMessageTimestamp = 0L
        statusIsError = false
    }

    /** Transient status message shown in the bottom bar (auto-clears). */
    var statusMessage by mutableStateOf("")
        private set
    var statusMessageTimestamp by mutableStateOf(0L)
        private set
    var statusIsError by mutableStateOf(false)
        private set

    /** Long-running ROM build state stays visible instead of expiring like a transient status. */
    val romBuildInProgress get() = saves.romBuildInProgress
    val romBuildStatus get() = saves.romBuildStatus

    fun postStatus(msg: String) {
        statusIsError = logHistory.record(msg, isStatus = true)
        statusMessage = msg
        statusMessageTimestamp = System.currentTimeMillis()
    }

    /** TileGraphics for rendering brush preview. Set when room loads. */
    var tileGraphics: TileGraphics? = null
        private set

    private val learnedTileDefaults = mutableMapOf<Int, Map<Int, TileDefault>>()

    /** Type-only view for existing room consumers. Collision defaults are scoped to their tileset. */
    val metatileBlockTypePresets: Map<Int, Int>
        get() = learnedTileDefaults[currentTilesetId].orEmpty().mapValues { it.value.blockType }

    private fun rememberTileProperties(word: Int, bts: Int) {
        if (word ushr 12 == 0) return
        learnedTileDefaults[currentTilesetId] = learnedTileDefaults[currentTilesetId].orEmpty() +
            ((word and 0x3FF) to tileDefaultFromWord(word, bts))
    }

    /** Working PLMs for the current room (includes edits). */
    private val _workingPlms = mutableListOf<RomParser.PlmEntry>()
    val workingPlms: List<RomParser.PlmEntry> get() = _workingPlms
    internal var asmPlmSourceBridge by mutableStateOf<AsmPlmSourceBridge?>(null)
    internal var creditsSourceProblem by mutableStateOf<String?>(null)
        private set
    private data class ManagedSourceUndo(val fileId: String, val before: String, val after: String,
                                         val change: AsmSourceTextChange? = null)
    private val managedPlmUndo = java.util.IdentityHashMap<EditOperation, ManagedSourceUndo>()
    private var linkedObjectPreviewRevision: Triple<Int, String?, String>? = null
    internal var plmSourceMigrationProblem: String? = null
        private set
    internal var objectPreviewLoading by mutableStateOf(false)
    internal var objectPreviewProblem by mutableStateOf<String?>(null)
        private set
    internal var initialScrollPreviewProblem by mutableStateOf<String?>(null)
        private set
    internal var fxPreviewProblem by mutableStateOf<String?>(null)
        private set
    private var linkedFxPreview: Pair<String, List<RomParser.FxEntry>>? = null

    internal fun hasManagedFx(): Boolean = (project.rooms[project.roomKey(currentRoomId)]?.asmFxSourceVersion ?: 0) != 0

    internal fun ensureFxSource(roomName: String): Boolean = runCatching {
        requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }.fx.migrate(currentRoomId, roomName)
        currentStateId = currentPlmStateId()
        refreshFx()
        true
    }.getOrElse { postStatus("FX edit blocked: ${it.message}"); false }

    /** One preview route for native overrides and authored FX. No compilation or IDE-index dependency. */
    internal fun effectiveFxEntries(roomId: Int, parser: RomParser, stateId: String? = if (roomId == currentRoomId) currentPlmStateId() else null): List<RomParser.FxEntry> {
        val room = project.rooms[project.roomKey(roomId)]
        val index = if (roomId == currentRoomId) currentStateIndex else parser.preferredPreviewStateIndex(roomId)
        val state = room?.stateEditsForId(stateId) ?: room?.stateEditsForSourceIndex(index) ?: room?.states?.lastOrNull()
        if ((room?.asmFxSourceVersion ?: 0) != 0) return state?.let { asmPlmSourceBridge?.fx?.view(roomId, it.id)?.resource?.entries }.orEmpty()
        val native = parser.parseRoomStatesWithData(roomId).getOrNull(state?.baseSourceStateIndex() ?: index)
        val pointer = native?.fxPtr ?: parser.readRoomHeader(roomId)?.fxPtr ?: return emptyList()
        return visualFxEntries(parser, pointer, room, state)
    }

    private fun refreshFx() {
        if (!hasManagedFx()) { fxPreviewProblem = null; linkedFxPreview = null; return }
        val bridge = asmPlmSourceBridge?.fx
        val stateId = currentPlmStateId()
        if (bridge == null || stateId == null) { fxPreviewProblem = "FX source is loading…"; return }
        val view = bridge.view(currentRoomId, stateId)
        fxPreviewProblem = view.problem
        val preview = "$currentRoomId:$stateId" to view.resource?.entries.orEmpty()
        if (preview != linkedFxPreview) { linkedFxPreview = preview; _editVersionState.value++ }
    }

    internal var enemyPreviewProblem by mutableStateOf<String?>(null)
        private set
    internal var workingEnemyGraphics by mutableStateOf<List<RomParser.EnemyGfxEntry>>(emptyList())
        private set
    internal fun hasManagedEnemies() = (project.rooms[project.roomKey(currentRoomId)]?.asmEnemySourceVersion ?: 0) != 0
    internal fun hasManagedLayouts() = (project.rooms[project.roomKey(currentRoomId)]?.asmLayoutSourceVersion ?: 0) != 0
    internal fun hasManagedRoomProperties(roomId: Int = currentRoomId) = (project.rooms[project.roomKey(roomId)]?.asmRoomPropertiesSourceVersion ?: 0) != 0
    internal fun hasManagedSelectors(roomId: Int = currentRoomId) = (project.rooms[project.roomKey(roomId)]?.asmStateSelectorsSourceVersion ?: 0) != 0
    internal fun hasManagedDoors(roomId: Int = currentRoomId) = (project.rooms[project.roomKey(roomId)]?.asmDoorSourceVersion ?: 0) != 0
    internal fun hasStructuralDoors(roomId: Int = currentRoomId) =
        if (hasManagedDoors(roomId)) asmPlmSourceBridge?.doors?.view(roomId)?.resource?.structural == true
        else project.rooms[project.roomKey(roomId)]?.doorChanges?.any { it.added } == true
    internal var doorPreviewProblem by mutableStateOf<String?>(null)
        private set
    internal var doorArrivalBindings by mutableStateOf<Map<Int, com.supermetroid.editor.rom.SourceDoorArrival>>(emptyMap())
        private set
    internal var doorSourceIdentities by mutableStateOf<Map<Int, Int>>(emptyMap())
        private set
    private val armedSharedDoors = mutableStateMapOf<Int, Boolean>()
    internal fun sharedDoorRooms(pointer: Int): List<String> = asmPlmSourceBridge?.doors?.sharedConsumers(pointer).orEmpty()
        .map { it.first }.distinct().map { id -> "${currentRomParser?.readRoomHeader(id)?.name ?: "Room"} ($${id.toString(16).uppercase()})" }
    internal fun canEditSharedDoor(pointer: Int) = armedSharedDoors[pointer] == true
    internal fun enableSharedDoorEditing(pointer: Int) { armedSharedDoors[pointer] = true }

    internal fun makeDoorIndependent(index: Int, expectedIdentity: Int? = null): Boolean = runCatching {
        require(asmNavigationEnabled) { "Enable the project ASM source workspace first." }
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the ASM workspace." }
        val parser = requireNotNull(currentRomParser)
        val roomId = currentRoomId
        fun idle() {
            require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null && pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty()) {
                "Finish the current stroke or selection before making a connection independent."
            }
            require(currentRomParser === parser && asmPlmSourceBridge === bridge) { "The room ROM or ASM workspace changed." }
        }
        idle(); refreshLinkedPlms()
        if (expectedIdentity != null) require((if (bridge.doors.isManaged(roomId)) bridge.doors.view(roomId).resource?.entries?.getOrNull(index)?.identity else index) == expectedIdentity) {
            "Door order changed; review the current connection."
        }
        val plan = bridge.doorIndependence.plan(roomId, index)
        val recordMap = prepareSourceMapTransaction?.invoke(parser)
        var history: com.supermetroid.editor.asm.AsmRoomAreaMoveHistory? = null
        recordRoomSourceOperation(roomId, "Make connection independent", fileId = PLM_SOURCE_FILE) { _, undo, redo ->
            history = bridge.areaMoves.apply(plan, ::idle) { restoring ->
                if (currentRoomId == roomId) doorEntries = effectiveDoorsForRoom(roomId, parser)
                if (restoring) undo() else redo()
                dirty = true; editVersion++
            }
        }
        recordMap?.invoke(requireNotNull(history))
        postStatus("Connection ${index + 1} is independent. Other rooms keep their shared record; state/FX behavior and existing checkpoints are preserved.")
        true
    }.getOrElse { postStatus("Private connection blocked: ${it.message}"); false }

    internal fun createManagedDoorArrival(index: Int, expectedIdentity: Int? = null): Boolean = runCatching {
        val pointer = doorEntries.getOrNull(index)?.doorDefPtr ?: 0
        require(sharedDoorRooms(pointer).size < 2 || canEditSharedDoor(pointer)) { "Review the affected rooms and choose Edit shared record first." }
        if (expectedIdentity != null) require(asmPlmSourceBridge?.doors?.view(currentRoomId)?.resource?.entries?.getOrNull(index)?.identity == expectedIdentity) {
            "Door order changed in ASM; review the current connection before creating arrival code."
        }
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null) {
            "Finish the current tile stroke or selection before creating arrival ASM."
        }
        val name = requireNotNull(currentRomParser?.readRoomHeader(currentRoomId)) { "Select a current room first." }.name
        val door = requireNotNull(doorEntries.getOrNull(index))
        val cameraWrites = if (doorCameraSetup(currentRoomId, index, door, requireNotNull(currentRomParser)).mode == com.supermetroid.editor.data.CameraMode.PRESERVE) null else {
            require(hasManagedDoors()) { "Choose Keep existing camera behavior before adopting a custom arrival, or adopt the connection's source first." }
            val plan = previewDoorCamera(currentRoomId, index, door, requireNotNull(currentRomParser))
            require(plan.problem == null) { "Resolve the starting camera before handing it to ASM: ${plan.problem}" }
            plan.writes.map { com.supermetroid.editor.rom.DoorScrollWrite(it.scrollValue, 0x20 + it.screenIndex) }
        }
        recordRoomSourceOperation(currentRoomId, "Create managed arrival ASM") { bridge, undo, redo ->
            bridge.doors.createManagedArrival(currentRoomId, index, name, undo, redo, cameraWrites)
        }
        true
    }.getOrElse { postStatus("Arrival ASM blocked: ${it.message}"); false }

    internal fun ensureDoorSource(name: String): Boolean = runCatching {
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val key = project.roomKey(currentRoomId)
        val existing = project.rooms[key]
        val oldStates = existing?.states?.toList().orEmpty()
        val head = bridge.sourceUndoHead(FX_SOURCE_FILE)
        val room = project.getOrCreateRoom(currentRoomId)
        room.ensureStateManifest(requireNotNull(currentRomParser))
        if (!hasManagedDoors()) {
            val before = bridge.doors.sourceText()
            try { bridge.doors.migrate(currentRoomId, name) }
            catch (error: Exception) {
                if (bridge.sourceUndoHead(FX_SOURCE_FILE) === head) {
                    if (existing == null) project.rooms.remove(key)
                    else { existing.states.clear(); existing.states.addAll(oldStates) }
                }
                throw error
            }
            recordManagedRoomOperation(EditOperation("Adopt door source"), before, bridge, FX_SOURCE_FILE)
        }
        refreshDoorSource()
        true
    }.getOrElse { postStatus("Door source blocked: ${it.message}"); false }

    internal fun editInspectedDoorSource(roomId: Int, name: String, expected: String, replacement: String,
                                         afterUndo: () -> Unit, afterRedo: () -> Unit): Boolean = runCatching {
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null) {
            "Finish the current tile stroke or selection before editing door source."
        }
        recordRoomSourceOperation(roomId, "Edit door source", afterUndo, afterRedo) { bridge, undo, redo ->
            bridge.doors.editUnmanaged(roomId, name, expected, replacement, undo, redo)
        }
        true
    }.getOrElse { postStatus("Door source edit blocked: ${it.message}"); false }

    internal fun editInspectedRoomPropertiesSource(roomId: Int, name: String, expected: String, replacement: String,
                                                   afterUndo: () -> Unit, afterRedo: () -> Unit): Boolean = runCatching {
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
            pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) {
            "Finish the current tile stroke, selection or scope choice before editing room-property source."
        }
        recordRoomSourceOperation(roomId, "Edit room header/state source", afterUndo, afterRedo, PLM_SOURCE_FILE) { bridge, undo, redo ->
            bridge.properties.editUnmanaged(roomId, name, expected, replacement, undo, redo)
        }
        true
    }.getOrElse { postStatus("Room-property source edit blocked: ${it.message}"); false }

    internal fun roomLayoutSourceLevels(room: RoomEdits): Map<String, ByteArray> {
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        require(currentRomParser == null || matchesRoomSourceContext(bridge.catalog.parser)) { "The room ROM changed; wait for the source workspace." }
        val parser = if (project.newRoomForPreviewId(room.roomId) == null) bridge.catalog.parser else bridge.context.parser
        return room.states.associate { it.id to requireNotNull(effectiveLevelDataForState(room, it, parser)) { "Read every room state before editing its layout source." } }
    }

    internal fun editInspectedLayoutSource(roomId: Int, name: String, expected: String, replacement: String,
                                           afterUndo: () -> Unit, afterRedo: () -> Unit): Boolean = runCatching {
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
            pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) {
            "Finish the current tile stroke, selection or scope choice before editing layout source."
        }
        val owner = project
        val projectId = owner.newRoomForPreviewId(roomId)?.id
        val levels = roomLayoutSourceLevels(roomSourceSnapshot(roomId))
        recordRoomSourceOperation(roomId, "Edit room layout source", afterUndo = {
            val liveId = if (projectId == null) roomId else owner.newRooms.singleOrNull { it.id == projectId }?.previewRoomId
            if (project === owner && currentRoomId == liveId && !hasManagedLayouts() &&
                asmPlmSourceBridge?.catalog?.parser?.let(::matchesRoomSourceContext) == true) {
                val snapshot = roomSourceSnapshot(currentRoomId)
                val selected = currentPlmStateId() ?: snapshot.stateEditsForSourceIndex(currentStateIndex)?.id
                levels[selected]?.let { workingLevelData = it.copyOf(); layoutPreviewProblem = null; _editVersionState.value++ }
            }
            afterUndo()
        }, afterRedo = afterRedo, fileId = PLM_SOURCE_FILE) { bridge, undo, redo ->
            bridge.layouts.editUnmanaged(roomId, name, levels, expected, replacement, undo, redo)
        }
        true
    }.getOrElse { postStatus("Layout source edit blocked: ${it.message}"); false }

    internal fun editInspectedProjectResource(roomId: Int, name: String, kind: RoomAsmSourceKind, expected: String, replacement: String,
                                              afterUndo: () -> Unit, afterRedo: () -> Unit): Boolean = runCatching {
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
            pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) { "Finish the current stroke or selection before editing source." }
        recordRoomSourceOperation(roomId, "Edit ${kind.title}", afterUndo, afterRedo, kind.fileId) { bridge, undo, redo ->
            bridge.editAutomaticProjectResource(roomId, name, kind, expected, replacement, undo, redo)
        }
        true
    }.getOrElse { postStatus("Source edit blocked: ${it.message}"); false }

    /** Keep the visible GUI and source histories aligned for one action, including automatic ownership. */
    private fun recordRoomSourceOperation(roomId: Int, description: String, afterUndo: () -> Unit = {}, afterRedo: () -> Unit = {},
                                          fileId: String = DOOR_SOURCE_FILE,
                                          action: (AsmPlmSourceBridge, () -> Unit, () -> Unit) -> Unit) {
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val before = when (fileId) { DOOR_SOURCE_FILE -> bridge.doors.sourceText(); ENEMY_SOURCE_FILE -> bridge.enemies.sourceText(); else -> bridge.sourceText() }
        val owner = project
        val projectId = owner.newRoomForPreviewId(roomId)?.id
        fun liveRoomId() = if (projectId == null) roomId else owner.newRooms.singleOrNull { it.id == projectId }?.previewRoomId
        val operation = EditOperation(description)
        var recorded = false
        fun moveHistory(undo: Boolean) {
            if (recorded && project === owner && currentRoomId == liveRoomId() &&
                (undoStack.any { it === operation } || redoStack.any { it === operation })) {
                undoStack.removeAll { it === operation }; redoStack.removeAll { it === operation }
                if (undo) redoStack.add(operation) else undoStack.add(operation)
                undoVersion++
            }
        }
        action(bridge, {
                moveHistory(true)
                if (fileId == DOOR_SOURCE_FILE && roomId == currentRoomId) currentRomParser?.let { doorEntries = effectiveDoorsForRoom(roomId, it) }
                refreshLinkedPlms(); afterUndo()
            }, { moveHistory(false); refreshLinkedPlms(); afterRedo() })
        if (roomId == currentRoomId) {
            recordManagedRoomOperation(operation, before, bridge, fileId)
            recorded = true
        }
        refreshLinkedPlms()
    }

    private fun refreshDoorSource() {
        val sharedView = asmPlmSourceBridge?.doors?.sharedView()
        asmPlmSourceBridge?.doors?.refreshAll()
        if (!hasManagedDoors()) {
            doorSourceIdentities = emptyMap()
            runCatching { currentRomParser?.let { effectiveDoorsForRoom(currentRoomId, it) } }.onSuccess { entries ->
                doorPreviewProblem = sharedView?.problem?.takeIf {
                    entries.orEmpty().any { door -> asmPlmSourceBridge?.doors?.sharedConsumers(door.doorDefPtr)?.isNotEmpty() == true }
                }
                doorArrivalBindings = entries.orEmpty().mapIndexedNotNull { index, door ->
                    (project.newRoomForPreviewId(currentRoomId)?.doors?.getOrNull(index)?.arrivalAsmLabel
                        ?.let { com.supermetroid.editor.rom.SourceDoorArrival(it) }
                        ?: sharedView?.entries?.get(door.doorDefPtr)?.arrival)?.let { index to it }
                }.toMap()
                if (entries != null && entries != _workingDoors) { _workingDoors.clear(); _workingDoors.addAll(entries); _editVersionState.value++ }
            }.onFailure { doorPreviewProblem = it.message }
            return
        }
        val view = asmPlmSourceBridge?.doors?.view(currentRoomId)
        doorPreviewProblem = view?.problem ?: if (view == null) "Wait for the door source." else null
        val entries = view?.resource?.entries?.map { it.entry() }.orEmpty()
        val bindings = view?.resource?.entries.orEmpty().mapNotNull { door -> door.arrival?.let { door.change.doorIndex to it } }.toMap()
        val identities = view?.resource?.entries.orEmpty().associate { it.change.doorIndex to it.identity }
        if (_workingDoors != entries || doorArrivalBindings != bindings || doorSourceIdentities != identities) {
            _workingDoors.clear(); _workingDoors.addAll(entries); doorArrivalBindings = bindings; doorSourceIdentities = identities; _editVersionState.value++
        }
    }
    internal fun roomPropertiesPreviewAvailable() = (!hasManagedRoomProperties() ||
        project.rooms[project.roomKey(currentRoomId)]?.asmHeaderPropertiesProjection != null) &&
        (!hasManagedSelectors() || project.rooms[project.roomKey(currentRoomId)]?.asmSelectorOrderProjection != null)
    internal var selectorPreviewProblem by mutableStateOf<String?>(null)
        private set
    internal var selectorProjectionStatus by mutableStateOf(com.supermetroid.editor.asm.AsmSelectorProjectionStatus.CURRENT)
        private set
    internal var selectorConversionPreview by mutableStateOf<com.supermetroid.editor.asm.AsmSelectorConversionPreview?>(null)
        private set
    internal var selectorAsmOnlyLabels by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    private var romHasOpaqueSelectors by mutableStateOf(false)
    internal fun selectorEditingAvailable() = !romHasOpaqueSelectors && (!hasManagedSelectors() ||
        asmPlmSourceBridge != null && selectorPreviewProblem == null && selectorProjectionStatus == com.supermetroid.editor.asm.AsmSelectorProjectionStatus.CURRENT)
    internal fun convertRecognizedSelectors(preview: com.supermetroid.editor.asm.AsmSelectorConversionPreview): Boolean = runCatching {
        val owner = project
        val roomId = currentRoomId
        require(hasManagedSelectors()) { "The room no longer owns its selector source." }
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val operation = EditOperation("Convert recognized selector predicates")
        lateinit var managed: ManagedSourceUndo
        bridge.selectors.convert(roomId, preview) { undo ->
            if (project === owner && currentRoomId == roomId) {
                undoStack.removeAll { it === operation }; redoStack.removeAll { it === operation }
                managedPlmUndo[operation] = managed
                if (undo) redoStack.add(operation) else undoStack.add(operation)
                refreshLinkedPlms()
            }
            dirty = true; undoVersion++; editVersion++
        }
        recordManagedRoomOperation(operation, preview.sourceText, bridge)
        managed = managedPlmUndo.getValue(operation)
        refreshLinkedPlms()
        true
    }.getOrElse { postStatus("Selector conversion blocked: ${it.message}"); false }
    private var selectorPreviewRevision = emptyMap<Int, Pair<List<String>?, List<com.supermetroid.editor.data.ProjectRoomStateCondition?>>>()

    internal fun ensureSelectorSource(name: String): Boolean = runCatching {
        val parser = requireNotNull(currentRomParser)
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        project.getOrCreateRoom(currentRoomId).ensureStateManifest(parser)
        if (!hasManagedSelectors()) {
            val before = bridge.sourceText()
            bridge.selectors.migrate(currentRoomId, name)
            recordManagedRoomOperation(EditOperation("Adopt state selector source"), before, bridge)
        }
        refreshSelectors()
        true
    }.getOrElse { postStatus("Selectors blocked: ${it.message}"); false }

    private fun refreshSelectors() {
        asmPlmSourceBridge?.selectors?.refreshAll()
        val projections = project.rooms.values.filter { it.asmStateSelectorsSourceVersion != 0 }.associate {
            it.roomId to (it.asmSelectorOrderProjection to it.states.map { state -> state.asmConditionProjection })
        }
        if (selectorPreviewRevision != projections) { selectorPreviewRevision = projections; _editVersionState.value++ }
        val view = if (!hasManagedSelectors()) null else asmPlmSourceBridge?.selectors?.view(currentRoomId)
        selectorConversionPreview = view?.conversion
        selectorAsmOnlyLabels = view?.resource?.routines.orEmpty().mapValues { it.value.label }
        selectorPreviewProblem = if (!hasManagedSelectors()) null else view?.problem
            ?: if (asmPlmSourceBridge == null) "Wait for the state selector source." else null
        selectorProjectionStatus = if (!hasManagedSelectors()) com.supermetroid.editor.asm.AsmSelectorProjectionStatus.CURRENT
            else view?.status ?: com.supermetroid.editor.asm.AsmSelectorProjectionStatus.UNAVAILABLE
    }

    private fun editSourceSelectors(description: String, action: (AsmPlmSourceBridge) -> Unit): Boolean = runCatching {
        if (!ensureSelectorSource(currentRomParser?.readRoomHeader(currentRoomId)?.name ?: "Room")) return false
        val bridge = requireNotNull(asmPlmSourceBridge)
        val before = bridge.sourceText()
        action(bridge)
        if (before == bridge.sourceText()) return false
        recordManagedRoomOperation(EditOperation(description), before, bridge)
        refreshLinkedPlms()
        dirty = true; editVersion++
        true
    }.getOrElse { postStatus("Selectors blocked: ${it.message}"); false }
    var roomPropertiesPreviewProblem by mutableStateOf<String?>(null)
        private set
    private var roomPropertiesPreviewRevision = emptyMap<Int, Pair<RoomHeaderChange?, List<StateDataChange?>>>()

    internal fun ensureRoomPropertiesSource(name: String): Boolean = runCatching {
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val parser = requireNotNull(currentRomParser)
        project.getOrCreateRoom(currentRoomId).ensureStateManifest(parser)
        if (!hasManagedRoomProperties()) {
            val before = bridge.sourceText()
            bridge.properties.migrate(currentRoomId, name)
            recordManagedRoomOperation(EditOperation("Adopt room header/state properties"), before, bridge)
        }
        refreshRoomProperties()
        true
    }.getOrElse { postStatus("Room properties blocked: ${it.message}"); false }

    private fun refreshRoomProperties() {
        val wasManaged = currentRoomId in roomPropertiesPreviewRevision
        asmPlmSourceBridge?.properties?.refreshAll()
        val projections = project.rooms.values.filter { it.asmRoomPropertiesSourceVersion != 0 }.associate {
            it.roomId to (it.asmHeaderPropertiesProjection to it.states.map { state -> state.asmStatePropertiesProjection })
        }
        if (roomPropertiesPreviewRevision != projections) {
            roomPropertiesPreviewRevision = projections
            _editVersionState.value++ // Plain transient projections must still invalidate Compose consumers.
        }
        if (!hasManagedRoomProperties()) {
            roomPropertiesPreviewProblem = null
            // Ownership Undo must also restore the legacy state/graphics preview, without reloading the canvas/history.
            if (wasManaged) currentRomParser?.let { parser -> parser.readRoomHeader(currentRoomId)?.let { native ->
                val state = applyCurrentStateData(native, parser)
                applyRoomPropertiesPreview(applyHeaderChanges(native).area, state.bgScrolling, state.tileset)
            } }
            return
        }
        val view = asmPlmSourceBridge?.properties?.view(currentRoomId)
        roomPropertiesPreviewProblem = view?.problem ?: if (view == null) "Room properties are loading…" else null
        val resource = view?.resource ?: return
        val state = currentPlmStateId()?.let { resource.states[it] } ?: return
        applyRoomPropertiesPreview(requireNotNull(resource.header.area), requireNotNull(state.bgScrolling), requireNotNull(state.tileset))
    }

    private fun applyRoomPropertiesPreview(area: Int, bgScrolling: Int, tileset: Int) {
        if (currentArea != area) {
            currentArea = area
            currentRomParser?.let { parser ->
                refreshVanillaSaveIndices(parser)
                currentAreaSaveEntryCount = parser.saveEntryCount(area)
                currentAreaRomSaveEntries = (0 until currentAreaSaveEntryCount.coerceAtMost(RomParser.SAVE_STATION_SLOT_COUNT))
                    .mapNotNull { index -> parser.readSaveEntry(area, index)?.let { index to it } }.toMap()
            }
        }
        currentBgScrolling = bgScrolling
        if (!canEditEmbeddedLayer2()) activeRoomLayer = RoomEditLayer.LAYER1
        if (currentTilesetId != tileset) {
            currentTilesetId = tileset
            currentRomParser?.let(::reloadCurrentRoomTileGraphics)
        }
    }

    private fun editSourceRoomProperties(description: String, roomId: Int = currentRoomId, action: (AsmPlmSourceBridge) -> Unit): Boolean = runCatching {
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        require(currentRomParser == null || matchesRoomSourceContext(bridge.catalog.parser)) { "The room ROM changed; wait for the source workspace." }
        if (roomId == currentRoomId && !ensureRoomPropertiesSource(currentRomParser?.readRoomHeader(roomId)?.name ?: "Room")) return false
        val before = bridge.sourceText()
        action(bridge)
        if (before != bridge.sourceText() && roomId == currentRoomId) recordManagedRoomOperation(EditOperation(description), before, bridge)
        refreshLinkedPlms()
        dirty = true; editVersion++
        true
    }.getOrElse { postStatus("Room properties blocked: ${it.message}"); false }
    var layoutPreviewProblem by mutableStateOf<String?>(null)
        private set
    private data class LayoutNavigation(val roomId: Int, val stateId: String, val target: Pair<Int, Int>? = null)
    private var pendingLayoutNavigation: LayoutNavigation? = null
    private var loadedLayoutRomVersion = -1

    internal fun requestLayoutNavigation(roomId: Int, layoutId: String?, stateId: String?) {
        val room = project.rooms[project.roomKey(roomId)] ?: return
        val state = room.states.firstOrNull { it.id == stateId } ?: room.states.firstOrNull {
            it.resources.level == layoutId && it.id == currentPlmStateId() && currentRoomId == roomId
        } ?: room.states.firstOrNull { it.resources.level == layoutId } ?: return
        pendingLayoutNavigation = LayoutNavigation(roomId, state.id)
        if (currentRoomId == roomId && currentPlmStateId() != state.id) currentRomParser?.let { switchRoomState(state.id, it) }
    }

    internal fun ensureLayoutSource(roomName: String): Boolean = runCatching {
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null) { "Finish the current tile stroke or selection before opening layout source." }
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val parser = requireNotNull(currentRomParser)
        require(matchesRoomSourceContext(bridge.catalog.parser)) { "The room ROM changed; wait for the source workspace." }
        val room = project.getOrCreateRoom(currentRoomId)
        room.ensureStateManifest(parser)
        if (!hasManagedLayouts()) {
            val levels = room.states.associate { it.id to requireNotNull(effectiveLevelDataForState(room, it, parser)) }
            require(levels.getValue(requireNotNull(currentPlmStateId())).contentEquals(workingLevelData)) { "Wait for the current layout preview before adopting it." }
            val before = bridge.sourceText()
            bridge.layouts.migrate(currentRoomId, roomName, levels)
            val operation = EditOperation("Adopt room layout source")
            recordManagedRoomOperation(operation, before, bridge)
        }
        refreshLayoutSource()
        true
    }.getOrElse { postStatus("Layout source blocked: ${it.message}"); false }

    internal fun inspectRoomSource(name: String, properties: Boolean = false, selectors: Boolean = false): String {
        return inspectRoomSource(name, RoomAsmSourceRequest(when {
            selectors -> RoomAsmSourceKind.SELECTORS
            properties -> RoomAsmSourceKind.PROPERTIES
            else -> RoomAsmSourceKind.LAYOUT
        }))
    }

    internal fun roomSourceSnapshot(
        roomId: Int = currentRoomId,
        parser: RomParser = requireNotNull(
            if (project.newRoomForPreviewId(roomId) != null) asmPlmSourceBridge?.context?.parser ?: currentRomParser
            else asmPlmSourceBridge?.catalog?.parser ?: currentRomParser,
        ),
    ): RoomEdits {
        val room = project.rooms[project.roomKey(roomId)]?.let { com.supermetroid.editor.asm.snapshotRoomForResize(it) } ?: RoomEdits(roomId)
        room.ensureStateManifest(parser) // Snapshot only: inspection must not even add a project manifest.
        return room
    }

    internal fun inspectRoomSource(name: String, request: RoomAsmSourceRequest, roomId: Int = currentRoomId): String {
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val parser = if (project.newRoomForPreviewId(roomId) == null) bridge.catalog.parser else {
            require(matchesRoomSourceContext(bridge.catalog.parser)) { "The room ROM changed; wait for the source workspace." }
            bridge.context.parser
        }
        val room = roomSourceSnapshot(roomId)
        return when (request.kind) {
            RoomAsmSourceKind.SELECTORS -> bridge.selectors.preview(room, name)
            RoomAsmSourceKind.DOORS -> bridge.doors.preview(room, name)
            RoomAsmSourceKind.PROPERTIES -> bridge.properties.preview(room, name)
            RoomAsmSourceKind.LAYOUT -> bridge.layouts.preview(room, name,
                room.states.associate { it.id to requireNotNull(effectiveLevelDataForState(room, it, parser)) })
            RoomAsmSourceKind.INITIAL_SCROLLS -> bridge.initialScrolls.preview(room, name)
            RoomAsmSourceKind.FX -> bridge.fx.preview(room, name)
            RoomAsmSourceKind.ENEMIES, RoomAsmSourceKind.ENEMY_GRAPHICS -> bridge.enemies.preview(room, name)
            RoomAsmSourceKind.PLMS -> bridge.previewObjects(room, name, ::isEditorItemPlm)
            RoomAsmSourceKind.SAVE_SPAWN -> com.supermetroid.editor.asm.AsmSaveStationSource.render(saveSpawnSourceResource(requireNotNull(request.plm)))
        }
    }

    /** Production wiring is shared with the workflow tests, including late-bound metadata notifications. */
    internal var enemyTuningBridge by mutableStateOf<com.supermetroid.editor.asm.AsmEnemyTuningBridge?>(null)
        private set
    internal var beamDamageBridge by mutableStateOf<com.supermetroid.editor.asm.AsmBeamDamageBridge?>(null)
        private set
    internal var bossStatsBridge by mutableStateOf<com.supermetroid.editor.asm.AsmBossStatsBridge?>(null)
        private set
    internal var environmentalDamageBridge by mutableStateOf<com.supermetroid.editor.asm.AsmEnvironmentalDamageBridge?>(null)
        private set
    internal var dataPatchBridge by mutableStateOf<com.supermetroid.editor.asm.AsmDataPatchBridge?>(null)
        private set
    internal var patchToggleController: com.supermetroid.editor.asm.AsmPatchToggleController? = null
        private set
    internal var fastDoorsBridge by mutableStateOf<com.supermetroid.editor.asm.AsmFastDoorsBridge?>(null)
        private set
    internal var pendingPatchDisable by mutableStateOf<SmPatch?>(null)
        private set

    fun requestTogglePatch(id: String) {
        val patch = project.patches.find { it.id == id } ?: return
        selectedPatchId = id
        if (patch.enabled && patchHasCustomSettings(patch)) pendingPatchDisable = patch
        else togglePatch(id)
    }

    fun enabledPatchIncompatibilities(patch: SmPatch): List<SmPatch> =
        project.patches.filter { other ->
            other.id != patch.id && other.enabled && patch.isDeclaredIncompatibleWith(other)
        }

    internal fun patchHasCustomSettings(patch: SmPatch): Boolean =
        (patch.configType == com.supermetroid.editor.rom.RoomNamePauseMapPatch.CONFIG_TYPE && project.roomNameOverrides.isNotEmpty()) ||
        (patch.configType == INTRO_SEQUENCE_CONFIG_TYPE && project.introSequence.scenes.any {
            it.imagePngBase64.isNotBlank() || it.text.isNotBlank() || project.introSequence.scenes.size > 1
        }) ||
        (asmNavigationEnabled && patch.configType in com.supermetroid.editor.asm.NATIVE_PATCH_CONFIG_TYPES &&
            runCatching { requireNotNull(patchToggleController).customized(requireNotNull(patch.configType)) }.getOrDefault(true)) ||
            runCatching { patchSettingsDifferFromBaseline(patch, currentRomParser) }.getOrDefault(true)

    internal fun dismissPatchDisable() { pendingPatchDisable = null }

    internal fun confirmPatchDisable() {
        val patch = pendingPatchDisable ?: return
        pendingPatchDisable = null
        if (project.patches.any { it === patch } && patch.enabled) togglePatch(patch.id)
    }

    internal fun detachRoomSourceBridges() {
        asmPlmSourceBridge = null
        enemyTuningBridge = null
        beamDamageBridge = null
        bossStatsBridge = null
        environmentalDamageBridge = null
        dataPatchBridge = null
        patchToggleController = null
        fastDoorsBridge = null
        pendingPatchDisable = null
    }

    internal fun openEnemyTuningSource(key: String): Boolean = runCatching {
        require(asmNavigationEnabled) { "Enable the project ASM source workspace first." }
        val bridge = requireNotNull(enemyTuningBridge) { "Wait for enemy source indexing." }
        val (file, line) = bridge.line(key)
        bridge.workspace.showProjectWorkspace()
        bridge.workspace.openSource(file, line)
        true
    }.getOrElse { postStatus("Enemy source unavailable: ${it.message}"); false }

    internal fun openBeamDamageSource(key: String? = null): Boolean = runCatching {
        require(asmNavigationEnabled) { "Enable the project ASM source workspace first." }
        val bridge = requireNotNull(beamDamageBridge) { "Wait for projectile source indexing." }
        val line = bridge.line(key)
        bridge.workspace.showProjectWorkspace()
        bridge.workspace.openSource(com.supermetroid.editor.asm.BEAM_DAMAGE_SOURCE_FILE, line)
        true
    }.getOrElse { postStatus("Projectile source unavailable: ${it.message}"); false }

    internal fun openBossStatsSource(key: String? = null): Boolean = runCatching {
        require(asmNavigationEnabled) { "Enable the project ASM source workspace first." }
        val bridge = requireNotNull(bossStatsBridge) { "Wait for boss stats source indexing." }
        val line = bridge.line(key)
        bridge.workspace.showProjectWorkspace()
        bridge.workspace.openSource(com.supermetroid.editor.asm.ENEMY_HEADER_SOURCE_FILE, line)
        true
    }.getOrElse { postStatus("Boss stats source unavailable: ${it.message}"); false }

    internal fun openEnvironmentalDamageSource(key: String? = null): Boolean = runCatching {
        require(asmNavigationEnabled) { "Enable the project ASM source workspace first." }
        val bridge = requireNotNull(environmentalDamageBridge) { "Wait for environmental source indexing." }
        val (file, line) = bridge.line(key)
        bridge.workspace.showProjectWorkspace(); bridge.workspace.openSource(file, line)
        true
    }.getOrElse { postStatus("Environmental source unavailable: ${it.message}"); false }

    internal fun bindRoomSources(catalog: AsmPlmSourceCatalog,
                                 workspace: AsmWorkspaceState): AsmPlmSourceBridge {
        val owner = project
        val root = workspace.projectWorkspace?.root
        val bridge = AsmPlmSourceBridge(catalog, workspace, registerSaveParticipant = false) {
            check(project === owner && workspace.projectWorkspace?.root == root) { "The ASM project changed; reopen the room source." }
            owner
        }
        bridge.onMetadataChanged = { if (project === owner) notifyPlmSourceLinked() }
        bridge.onCreditsProblem = { problem ->
            if (project === owner) creditsSourceProblem = problem
        }
        bridge.describePlm = { entry -> customItemNameForPlm(entry.id) ?: RomParser.plmDisplayName(entry.id, entry.param) }
        bridge.properties.projectRoomParser = {
            require(currentRomParser == null || matchesRoomSourceContext(catalog.parser)) { "The room ROM changed; wait for the source workspace." }
            bridge.context.parser
        }
        bridge.layouts.projectRoomParser = bridge.properties.projectRoomParser
        bridge.context.workspaceParser = {
            require(currentRomParser == null || matchesRoomSourceContext(catalog.parser)) {
                "The room ROM changed; wait for the project room workspace."
            }
            val parser = projectRoomWorkspaceParser ?: currentRomParser
            require(parser != null && (parser === projectRoomWorkspaceParser || parser === catalog.parser)) {
                "The room ROM changed; wait for the project room workspace."
            }
            parser
        }
        asmPlmSourceBridge = bridge
        workspace.sourceSaveParticipant = bridge
        workspace.sourceTextObserver = { fileId, text ->
            if (project === owner && workspace.projectWorkspace?.root == root) {
                bridge.credits.sourceChanged(fileId, text)
            }
        }
        enemyTuningBridge = root?.let { com.supermetroid.editor.asm.AsmEnemyTuningSource.load(workspace.projectWorkspace!!.originalDirectory) }?.let { tuning ->
            com.supermetroid.editor.asm.AsmEnemyTuningBridge(tuning, workspace, {
                check(project === owner && workspace.projectWorkspace?.root == root &&
                    (currentRomParser == null || matchesRoomSourceContext(catalog.parser))) { "The enemy ROM or ASM workspace changed." }
                owner
            }) { dirty = true; patchVersion++ }
        }
        beamDamageBridge = root?.let { com.supermetroid.editor.asm.AsmBeamDamageSource.load(workspace.projectWorkspace!!.originalDirectory) }?.let { damage ->
            com.supermetroid.editor.asm.AsmBeamDamageBridge(damage, workspace, {
                check(project === owner && workspace.projectWorkspace?.root == root &&
                    (currentRomParser == null || matchesRoomSourceContext(catalog.parser))) { "The beam ROM or ASM workspace changed." }
                owner
            }) { dirty = true; patchVersion++ }
        }
        bossStatsBridge = root?.let { com.supermetroid.editor.asm.AsmBossStatsSource.load(workspace.projectWorkspace!!.originalDirectory) }?.let { stats ->
            com.supermetroid.editor.asm.AsmBossStatsBridge(stats, workspace, {
                check(project === owner && workspace.projectWorkspace?.root == root &&
                    (currentRomParser == null || matchesRoomSourceContext(catalog.parser))) { "The boss stats ROM or ASM workspace changed." }
                owner
            }) { dirty = true; patchVersion++ }
        }
        environmentalDamageBridge = root?.let { com.supermetroid.editor.asm.AsmEnvironmentalDamageSource.load(workspace.projectWorkspace!!.originalDirectory) }?.let { source ->
            com.supermetroid.editor.asm.AsmEnvironmentalDamageBridge(source, workspace, {
                check(project === owner && workspace.projectWorkspace?.root == root &&
                    (currentRomParser == null || matchesRoomSourceContext(catalog.parser))) { "The environmental ROM or ASM workspace changed." }
                owner
            }) { dirty = true; patchVersion++ }
        }
        dataPatchBridge = root?.let { com.supermetroid.editor.asm.AsmDataPatchSource.load(workspace.projectWorkspace!!.originalDirectory) }?.let { source ->
            com.supermetroid.editor.asm.AsmDataPatchBridge(source, workspace, {
                check(project === owner && workspace.projectWorkspace?.root == root &&
                    (currentRomParser == null || matchesRoomSourceContext(catalog.parser))) { "The patch ROM or ASM workspace changed." }
                owner
            }) { dirty = true; patchVersion++ }
        }
        val toggleController = com.supermetroid.editor.asm.AsmPatchToggleController(workspace, {
            check(project === owner && workspace.projectWorkspace?.root == root &&
                (currentRomParser == null || matchesRoomSourceContext(catalog.parser))) { "The patch ROM or ASM workspace changed." }
            owner
        }, com.supermetroid.editor.asm.patchToggleFamilies(beamDamageBridge?.catalog, bossStatsBridge?.catalog, environmentalDamageBridge?.catalog, dataPatchBridge?.catalog)) {
            dirty = true; patchVersion++
        }
        patchToggleController = toggleController
        val codePatchBridge = com.supermetroid.editor.asm.AsmFastDoorsBridge(workspace, {
            check(project === owner && workspace.projectWorkspace?.root == root) { "The ASM project changed." }
            owner
        }) { dirty = true; patchVersion++ }
        fastDoorsBridge = codePatchBridge
        workspace.codePatchModuleToggle = { file, enabled ->
            require(asmNavigationEnabled && file == com.supermetroid.editor.asm.AsmFastDoorsModule.FILE) { "Use ASM source mode to toggle Fast Doors." }
            codePatchBridge.setEnabled(enabled)
        }
        beamDamageBridge?.publisher = toggleController::publish
        bossStatsBridge?.publisher = toggleController::publish
        environmentalDamageBridge?.publisher = toggleController::publish
        dataPatchBridge?.publisher = toggleController::publish
        workspace.sourceEditorInterceptor = { file, before, after ->
            if (!asmNavigationEnabled) null else runCatching {
                codePatchBridge.intercept(file, before, after)?.let { return@runCatching it }
                val changes = listOfNotNull(enemyTuningBridge?.prepareIntercept(file, before, after),
                    bossStatsBridge?.prepareIntercept(file, before, after), environmentalDamageBridge?.prepareIntercept(file, before, after)) +
                    dataPatchBridge?.prepareIntercept(file, before, after).orEmpty()
                val sources = mapOf(file to (before to after))
                val touches = toggleController.touches(sources).filterKeys { it != "beam_damage" }
                if (changes.isNotEmpty() || touches.keys.any(toggleController::needsActivation)) {
                    toggleController.publishEdits(touches, sources, changes)
                    true
                } else beamDamageBridge?.intercept(file, before, after)
            }.getOrElse { postStatus("Source edit blocked: ${it.message}"); false }
        }
        workspace.sourceEditorLinks = { file, line ->
            (if (file == com.supermetroid.editor.asm.AsmFastDoorsModule.FILE && com.supermetroid.editor.asm.AsmFastDoorsModule.hasGate(workspace.sourceEditText(file))) listOf(com.supermetroid.editor.asm.AsmEditorLink(
                "Edit Fast Doors", "Code patch", com.supermetroid.editor.asm.AsmEditorTarget.CodePatch(com.supermetroid.editor.asm.AsmFastDoorsModule.PATCH_ID))) else emptyList()) +
            enemyTuningBridge?.editorLinks(file, line).orEmpty() +
                bossStatsBridge?.editorLinks(file, line).orEmpty() +
                beamDamageBridge?.editorLinks(file, line).orEmpty() + environmentalDamageBridge?.editorLinks(file, line).orEmpty() +
                dataPatchBridge?.editorLinks(file, line).orEmpty()
        }
        runCatching { toggleController.reconcileSourceFlags() }
            .onFailure { postStatus("Patch synchronization blocked: ${it.message}") }
        if (project.patches.any { it.id == com.supermetroid.editor.asm.AsmFastDoorsModule.PATCH_ID }) {
            runCatching { codePatchBridge.reconcile() }.onFailure { postStatus("Fast Doors synchronization blocked: ${it.message}") }
        }
        runCatching { bridge.credits.reconcile() }
            .onFailure {
                creditsSourceProblem = it.message ?: "Credits source synchronization failed"
                postStatus("Credits synchronization blocked: ${creditsSourceProblem}")
            }
        return bridge
    }

    /** Explicit navigation adoption has one GUI undo boundary, even for banks other than $8F. */
    internal fun adoptInspectedRoomSource(request: RoomAsmSourceRequest, name: String, roomId: Int = currentRoomId): Boolean {
        if (roomId != currentRoomId || currentRomParser == null) return adoptUnloadedRoomSource(request, name, roomId)
        val bridge = requireNotNull(asmPlmSourceBridge)
        val before = when (request.kind.fileId) {
            FX_SOURCE_FILE -> bridge.fx.sourceText()
            ENEMY_SOURCE_FILE -> bridge.enemies.sourceText()
            else -> bridge.sourceText()
        }
        val historySize = undoStack.size
        val adopted = when (request.kind) {
            RoomAsmSourceKind.LAYOUT -> ensureLayoutSource(name)
            RoomAsmSourceKind.PROPERTIES -> ensureRoomPropertiesSource(name)
            RoomAsmSourceKind.SELECTORS -> ensureSelectorSource(name)
            RoomAsmSourceKind.DOORS -> ensureDoorSource(name)
            RoomAsmSourceKind.INITIAL_SCROLLS -> ensureInitialScrollSource(name)
            RoomAsmSourceKind.FX -> ensureFxSource(name)
            RoomAsmSourceKind.ENEMIES, RoomAsmSourceKind.ENEMY_GRAPHICS -> ensureEnemySource(name)
            RoomAsmSourceKind.PLMS -> ensureCurrentPlmSource(name)
            RoomAsmSourceKind.SAVE_SPAWN -> ensureSaveSpawnSource(requireNotNull(request.plm))
        }
        if (adopted && undoStack.size == historySize) recordManagedRoomOperation(EditOperation("Adopt ${request.kind.title}"), before, bridge, request.kind.fileId)
        return adopted
    }

    /** ASM-first adoption must not load a different canvas or discard its selected state/history. */
    private fun adoptUnloadedRoomSource(request: RoomAsmSourceRequest, name: String, roomId: Int): Boolean = runCatching {
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null) { "Finish the current tile stroke or selection before adopting room source." }
        val bridge = requireNotNull(asmPlmSourceBridge)
        val parser = if (project.newRoomForPreviewId(roomId) == null) bridge.catalog.parser else {
            require(matchesRoomSourceContext(bridge.catalog.parser)) { "The room ROM changed; wait for the source workspace." }
            bridge.context.parser
        }
        val staged = roomSourceSnapshot(roomId)
        // Validate/compute geometry before attaching even identity metadata to the project.
        val levels = if (request.kind == RoomAsmSourceKind.LAYOUT) staged.states.associate {
            it.id to requireNotNull(effectiveLevelDataForState(staged, it, parser))
        } else emptyMap()
        val key = project.roomKey(roomId)
        val existing = project.rooms[key]
        val oldStates = existing?.states?.toList().orEmpty()
        val revision = bridge.sourceUndoHead(request.kind.fileId)
        try {
            if (request.kind in setOf(RoomAsmSourceKind.LAYOUT, RoomAsmSourceKind.PROPERTIES, RoomAsmSourceKind.SELECTORS, RoomAsmSourceKind.DOORS)) {
                val room = existing ?: staged.also { project.rooms[key] = it }
                if (room.states.isEmpty()) room.states.addAll(staged.states)
            }
            when (request.kind) {
                RoomAsmSourceKind.LAYOUT -> bridge.layouts.migrate(roomId, name, levels)
                RoomAsmSourceKind.PROPERTIES -> bridge.properties.migrate(roomId, name)
                RoomAsmSourceKind.SELECTORS -> bridge.selectors.migrate(roomId, name)
                RoomAsmSourceKind.DOORS -> bridge.doors.migrate(roomId, name)
                RoomAsmSourceKind.INITIAL_SCROLLS -> bridge.initialScrolls.migrate(roomId, name)
                RoomAsmSourceKind.FX -> bridge.fx.migrate(roomId, name)
                RoomAsmSourceKind.ENEMIES, RoomAsmSourceKind.ENEMY_GRAPHICS -> bridge.enemies.migrate(roomId, name)
                RoomAsmSourceKind.PLMS -> bridge.migrateRoom(roomId, name, ::isEditorItemPlm)
                RoomAsmSourceKind.SAVE_SPAWN -> error("Select a save station in the room editor first.")
            }
        } catch (problem: Exception) {
            if (bridge.sourceUndoHead(request.kind.fileId) === revision) {
                if (existing == null) project.rooms.remove(key)
                else { existing.states.clear(); existing.states.addAll(oldStates) }
            }
            throw problem
        }
        true // The source document owns this undo step; the unrelated room's GUI stack is untouched.
    }.getOrElse { postStatus("Room source blocked: ${it.message}"); false }

    private fun refreshLayoutSource() {
        if (!hasManagedLayouts()) { layoutPreviewProblem = null; return }
        if (pendingEdits.isNotEmpty()) return // Never replace an in-progress canvas stroke with a source projection.
        val id = currentPlmStateId()
        val view = id?.let { asmPlmSourceBridge?.layouts?.view(currentRoomId, it) }
        layoutPreviewProblem = view?.problem ?: if (view == null) "Room layout source is loading…" else null
        val data = view?.resource?.bytes()
        if (data == null) {
            if (workingLevelData != null) { workingLevelData = null; _editVersionState.value++ }
        } else if (workingLevelData?.contentEquals(data) != true) {
            workingLevelData = data
            if (!canEditEmbeddedLayer2()) activeRoomLayer = RoomEditLayer.LAYER1
            _editVersionState.value++
        }
    }
    internal fun ensureEnemySource(roomName: String): Boolean = runCatching {
        requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }.enemies.migrate(currentRoomId, roomName)
        currentStateId = currentPlmStateId()
        refreshEnemies()
        true
    }.getOrElse { postStatus("Enemy edit blocked: ${it.message}"); false }

    private fun refreshEnemies() {
        if (!hasManagedEnemies()) {
            enemyPreviewProblem = null; workingEnemyGraphics = emptyList()
            if (project.newRoomForPreviewId(currentRoomId) != null) currentRomParser?.let { parser ->
                val room = project.rooms[project.roomKey(currentRoomId)]
                val state = selectedStateEdits(room)
                parser.parseRoomStatesWithData(currentRoomId).getOrNull(state?.baseSourceStateIndex() ?: currentStateIndex)?.let { runtime ->
                    val entries = com.supermetroid.editor.rom.applyEnemyChanges(parser.parseEnemyPopulation(runtime.enemySetPtr), room?.enemyChanges.orEmpty() + state?.enemyChanges.orEmpty())
                    if (_workingEnemies != entries) { _workingEnemies.clear(); _workingEnemies.addAll(entries); _editVersionState.value++ }
                }
            }
            return
        }
        val stateId = currentPlmStateId()
        val bridge = asmPlmSourceBridge?.enemies
        if (stateId == null || bridge == null) { enemyPreviewProblem = "Enemy source is loading…"; return }
        val view = bridge.view(currentRoomId, stateId)
        enemyPreviewProblem = view.problem
        val resource = view.resource ?: return
        if (_workingEnemies != resource.population.entries || workingEnemyGraphics != resource.graphics.entries) {
            _workingEnemies.clear(); _workingEnemies.addAll(resource.population.entries)
            workingEnemyGraphics = resource.graphics.entries
            _editVersionState.value++
        }
    }

    private fun editSourceEnemies(name: String, transform: (List<RomParser.EnemyEntry>) -> List<RomParser.EnemyEntry>) {
        if (!ensureEnemySource(currentRomParser?.readRoomHeader(currentRoomId)?.name ?: "Room")) return
        runCatching {
            val bridge = requireNotNull(asmPlmSourceBridge).enemies
            val before = bridge.sourceText()
            bridge.edit(currentRoomId, requireNotNull(currentPlmStateId()), transform)
            val after = bridge.sourceText()
            if (before != after) {
                val op = EditOperation(name)
                managedPlmUndo[op] = ManagedSourceUndo(ENEMY_SOURCE_FILE, before, after,
                    requireNotNull(asmPlmSourceBridge).sourceUndoHead(ENEMY_SOURCE_FILE))
                undoStack.add(op); redoStack.clear(); undoVersion++
                refreshEnemies(); editVersion++
            }
        }.onFailure { postStatus("Enemy edit blocked: ${it.message}") }
    }

    private fun editSourceFx(stateId: String, door: Int, change: FxChange?, allStates: Boolean = false, sourceDoor: ProjectSourceDoorReference? = null) {
        if (change == null) return // Source-mode GUI edits are scalar updates, not clearing a parallel override.
        // A stale picker must not adopt/dirty a previously untouched FX resource.
        if (!runCatching {
            requireNotNull(asmPlmSourceBridge).fx.validate(currentRoomId,
                com.supermetroid.editor.rom.SourceFxResource("Incoming FX edit", listOf(emptyDefaultFxEntry().copy(doorSelect = door, sourceDoor = sourceDoor))))
        }.onFailure { postStatus("FX edit blocked: ${it.message}") }.isSuccess) return
        if (!ensureFxSource(currentRomParser?.readRoomHeader(currentRoomId)?.name ?: "Room ${currentRoomId.toString(16).uppercase()}")) return
        runCatching {
            val bridge = requireNotNull(asmPlmSourceBridge)
            val before = bridge.fx.sourceText()
            bridge.fx.edit(currentRoomId, stateId, door, change, allStates, sourceDoor)
            val after = bridge.fx.sourceText()
            if (before != after) {
                val op = EditOperation(if (door == 0 && sourceDoor == null) "Edit Default FX · ASM" else "Edit door FX · ASM")
                managedPlmUndo[op] = ManagedSourceUndo(FX_SOURCE_FILE, before, after, bridge.sourceUndoHead(FX_SOURCE_FILE))
                undoStack.add(op); redoStack.clear(); undoVersion++
                refreshFx()
                editVersion++
            }
        }.onFailure { postStatus("FX edit blocked: ${it.message}") }
    }

    internal fun removeSourceDoorFx(stateId: String, entry: RomParser.FxEntry): Boolean = runCatching {
        val bridge = requireNotNull(asmPlmSourceBridge)
        val before = bridge.fx.sourceText()
        bridge.fx.remove(currentRoomId, stateId, entry.doorSelect, entry.sourceDoor)
        val after = bridge.fx.sourceText()
        if (before != after) {
            val op = EditOperation("Remove entrance FX · ASM")
            managedPlmUndo[op] = ManagedSourceUndo(FX_SOURCE_FILE, before, after, bridge.sourceUndoHead(FX_SOURCE_FILE))
            undoStack.add(op); redoStack.clear(); undoVersion++
            refreshFx(); editVersion++
        }
        true
    }.getOrElse { postStatus("FX removal blocked: ${it.message}"); false }

    internal fun ensureInitialScrollSource(roomName: String): Boolean = runCatching {
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        bridge.initialScrolls.migrate(currentRoomId, roomName)
        currentStateId = currentPlmStateId()
        refreshInitialScrolls()
        true
    }.getOrElse { postStatus("Initial scroll edit blocked: ${it.message}"); false }

    private fun refreshInitialScrolls() {
        if ((project.rooms[project.roomKey(currentRoomId)]?.asmInitialScrollSourceVersion ?: 0) == 0) {
            initialScrollPreviewProblem = null
            if (project.newRoomForPreviewId(currentRoomId) != null) currentRomParser?.let { parser ->
                val room = project.rooms[project.roomKey(currentRoomId)]
                val state = selectedStateEdits(room)
                val header = parser.readRoomHeader(currentRoomId)
                val runtime = parser.parseRoomStatesWithData(currentRoomId).getOrNull(state?.baseSourceStateIndex() ?: currentStateIndex)
                if (header != null && runtime != null) {
                    val w = workingBlocksWide / 16; val h = workingBlocksTall / 16
                    val values = resizeScrollGrid(parser.parseScrollData(runtime.scrollPtr, header.width, header.height), header.width, header.height, w, h)
                    (room?.scrollChanges.orEmpty() + state?.scrollChanges.orEmpty()).forEach { edit ->
                        if (edit.screenX in 0 until w && edit.screenY in 0 until h) values[edit.screenY * w + edit.screenX] = edit.newValue
                    }
                    if (!_workingScrolls.contentEquals(values)) { _workingScrolls = values; scrollVersion++; _editVersionState.value++ }
                }
            }
            return
        }
        val bridge = asmPlmSourceBridge?.initialScrolls
        val stateId = currentPlmStateId()
        if (bridge == null || stateId == null) {
            initialScrollPreviewProblem = "Initial scroll source is loading…"
            return
        }
        val view = bridge.view(currentRoomId, stateId)
        initialScrollPreviewProblem = view.problem
        val values = view.resource?.values?.toIntArray() ?: return
        if (!_workingScrolls.contentEquals(values)) {
            _workingScrolls = values
            scrollVersion++
            _editVersionState.value++
        }
    }

    internal fun hasManagedPlms(): Boolean = (project.rooms[project.roomKey(currentRoomId)]?.asmPlmSourceVersion ?: 0) != 0
    internal fun hasManagedInitialScrolls(): Boolean = (project.rooms[project.roomKey(currentRoomId)]?.asmInitialScrollSourceVersion ?: 0) != 0
    internal fun currentPlmStateId(): String? = selectedStateEdits(project.rooms[project.roomKey(currentRoomId)])?.id

    internal fun ensureCurrentPlmSource(roomName: String): Boolean {
        plmSourceMigrationProblem = null
        val bridge = asmPlmSourceBridge ?: run {
            plmSourceMigrationProblem = "The project ASM workspace is not ready yet."
            return false
        }
        if (hasManagedPlms()) return true
        return runCatching {
            bridge.migrateRoom(currentRoomId, roomName, ::isEditorItemPlm)
            currentStateId = currentPlmStateId()
            refreshLinkedPlms()
            postStatus("Room objects now use editable ASM. Project Save keeps the source and room-state identities together.")
            true
        }.getOrElse {
            plmSourceMigrationProblem = it.message ?: "Object source migration failed safely."
            postStatus(plmSourceMigrationProblem!!)
            false
        }
    }

    private fun editManagedPlms(name: String, action: (AsmPlmSourceBridge, String) -> Unit): Boolean {
        val bridge = asmPlmSourceBridge ?: run {
            postStatus("Object edit blocked: wait for the ASM workspace before editing these objects.")
            return false
        }
        val stateId = currentPlmStateId() ?: run {
            postStatus("Object edit blocked: select a room state before editing these objects.")
            return false
        }
        return runCatching {
            val view = bridge.managedView(currentRoomId, stateId)
            require(view.problem == null) { view.problem ?: "Invalid room source; resolve it in ASM before visual editing." }
            val before = bridge.sourceText()
            action(bridge, stateId)
            val after = bridge.sourceText()
            if (before != after) {
                val op = EditOperation(name, emptyList())
                managedPlmUndo[op] = ManagedSourceUndo(PLM_SOURCE_FILE, before, after, bridge.sourceUndoHead())
                undoStack.add(op)
                redoStack.clear()
                undoVersion++
                refreshLinkedPlms()
                editVersion++
                postStatus("$name applied.")
            }
            true
        }.getOrElse {
            postStatus("Object edit blocked: ${it.message ?: "invalid object source; no edit applied."}")
            false
        }
    }

    internal fun notifyPlmSourceLinked() {
        markDirty()
        editVersion++
    }

    internal fun currentPlmSourcePointer(): Int? {
        val parser = currentRomParser ?: return null
        val state = parser.findAllStateDataOffsets(currentRoomId).getOrNull(currentStateIndex) ?: return null
        return parser.readStateData(state)["plmSetPtr"]
    }

    private fun stateDisplayName(state: RoomStateEdits): String = selectorAsmOnlyLabels[state.id]?.let {
        "Managed in ASM · ${selectorRoutineCaption(currentRoomId, state.id, it)}"
    }
        ?: if (hasManagedSelectors() && selectorProjectionStatus == com.supermetroid.editor.asm.AsmSelectorProjectionStatus.UNAVAILABLE)
            "${state.id} · selector unavailable" else state.effectiveCondition.displaySummary(currentArea)

    internal fun currentPlmStateName(): String =
        selectedStateEdits(project.rooms[project.roomKey(currentRoomId)])?.let(::stateDisplayName)
            ?: currentRomParser?.parseRoomStates(currentRoomId)?.getOrNull(currentStateIndex)?.conditionName
            ?: "Selected state"

    internal fun refreshLinkedPlms() {
        refreshDoorSource()
        refreshSelectors()
        refreshRoomProperties()
        refreshLayoutSource()
        refreshInitialScrolls()
        refreshFx()
        refreshEnemies()
        if (hasManagedPlms()) {
            val stateId = currentPlmStateId()
            val view = stateId?.let { asmPlmSourceBridge?.managedView(currentRoomId, it) }
            if (view == null) {
                objectPreviewProblem = if (stateId == null) "Missing source-owned room state" else null
                if (_workingPlms.isNotEmpty()) {
                    _workingPlms.clear()
                    _editVersionState.value++
                }
                return
            }
            objectPreviewProblem = view.problem
            val entries = view.document?.entries.orEmpty()
            val revision = Triple(currentRoomId, stateId, requireNotNull(asmPlmSourceBridge).sourceText())
            val sourceChanged = linkedObjectPreviewRevision != revision
            linkedObjectPreviewRevision = revision
            if (_workingPlms != entries || sourceChanged) {
                _workingPlms.clear()
                _workingPlms.addAll(entries)
                _editVersionState.value++ // Referenced command values can change without changing a PLM row.
            }
            return
        }
        linkedObjectPreviewRevision = null
        objectPreviewProblem = null
        if (project.newRoomForPreviewId(currentRoomId) != null) {
            val parser = currentRomParser ?: return
            val room = project.rooms[project.roomKey(currentRoomId)]
            val state = selectedStateEdits(room)
            val runtime = parser.parseRoomStatesWithData(currentRoomId).getOrNull(state?.baseSourceStateIndex() ?: currentStateIndex) ?: return
            val entries = applyPlmChanges(parser.parsePlmSet(runtime.plmSetPtr), room?.plmChanges.orEmpty() + state?.plmChanges.orEmpty())
            if (_workingPlms != entries) { _workingPlms.clear(); _workingPlms.addAll(entries); _editVersionState.value++ }
            return
        }
        val pointer = currentPlmSourcePointer() ?: return
        val bridge = asmPlmSourceBridge ?: return
        val entries = bridge.view(pointer).document?.entries ?: return
        if (_workingPlms != entries) {
            _workingPlms.clear()
            _workingPlms.addAll(entries)
            _editVersionState.value++ // Source projections are not independent project edits.
        }
    }

    private fun blockLinkedPlmMutation(allStates: Boolean = false): Boolean {
        if (hasManagedPlms()) {
            postStatus("These objects use project ASM. Use item/PLM add/remove or source fields; this combined room operation is not source-aware yet.")
            return true
        }
        val pointers = if (allStates) currentRomParser?.let { parser ->
            parser.findAllStateDataOffsets(currentRoomId).mapNotNull { parser.readStateData(it)["plmSetPtr"] }
        }.orEmpty() else listOfNotNull(currentPlmSourcePointer())
        if (pointers.none { pointer -> asmPlmSourceBridge?.isLinked(pointer) == true ||
                project.asmWorkspace.plmSourceBindings.any { it.pointer == pointer } }) return false
        postStatus("These objects have ASM source edits. Use Room Info → Edit objects, or restore the list in ASM before adding room-editor changes. Source-list resizing and detachment are not supported yet.")
        return true
    }
    private var originalPlmCount = 0

    /**
     * PLMs for any room with project-level PLM additions/removals applied.
     * For the active room, return the live working list so unsaved edits are visible immediately.
     */
    fun effectivePlmsForRoom(roomId: Int, romParser: RomParser, allStates: Boolean = false): List<RomParser.PlmEntry> {
        if (allStates) {
            val edits = project.rooms[project.roomKey(roomId)]
            if ((edits?.asmPlmSourceVersion ?: 0) != 0) return effectiveRoomPlms(roomId, romParser)
            project.newRoomForPreviewId(roomId)?.let { room ->
                val seed = room.initialState.plms.map { RomParser.PlmEntry(it.id, it.x, it.y, it.param, it.greyDoorUnlock, it.switchOptions) }
                val common = applyPlmChanges(seed, edits?.plmChanges.orEmpty())
                val states = edits?.effectiveStates.orEmpty()
                return if (states.isEmpty()) common else states.flatMap { applyPlmChanges(common, it.plmChanges) }.distinct()
            }
            if (!usesRoomAsmAuthoring) return if (edits == null) romParser.getAllPlmEntriesForRoom(roomId) else effectiveRoomPlms(roomId, romParser)
            fun readPopulation(pointer: Int): List<RomParser.PlmEntry> {
                val source = asmPlmSourceBridge?.authority(pointer)
                require(source?.authority != AsmPlmAuthority.CONFLICT) { source?.explanation.orEmpty() }
                if (source?.authority == AsmPlmAuthority.SOURCE) return requireNotNull(source.document).entries
                check(source != null || project.asmWorkspace.plmSourceBindings.none { it.pointer == pointer }) {
                    "Wait for the linked object source."
                }
                return romParser.parsePlmSet(pointer)
            }
            if (edits == null) return romParser.parseRoomStatesWithData(roomId).map { it.plmSetPtr }.distinct()
                .flatMap(::readPopulation).distinct()
            return effectiveRoomPlms(roomId, romParser, ::readPopulation)
        }
        if (roomId == currentRoomId && workingLevelData != null) {
            return _workingPlms.toList()
        }

        val plms = romParser.getAllPlmEntriesForRoom(roomId).toMutableList()
        val roomEdits = project.rooms[project.roomKey(roomId)] ?: return plms
        if (roomEdits.asmPlmSourceVersion != 0) return roomEdits.states.flatMap { state ->
            asmPlmSourceBridge?.managedView(roomId, state.id)?.document?.entries.orEmpty()
        }.distinct()

        for (change in roomEdits.plmChanges) {
            when (change.action) {
                "add" -> plms.add(change.toRomPlmEntry())
                "remove" -> plms.removeAll { it.id == change.plmId && it.x == change.x && it.y == change.y }
            }
        }
        for (state in roomEdits.states) {
            for (change in state.plmChanges) {
                when (change.action) {
                    "add" -> plms.add(change.toRomPlmEntry())
                    "remove" -> plms.removeAll {
                        it.id == change.plmId && it.x == change.x && it.y == change.y && it.param == change.param
                    }
                }
            }
        }

        return plms
    }

    /** Door entries for the current room (mutable for editing). */
    private val _workingDoors = mutableListOf<RomParser.DoorEntry>()
    var doorEntries: List<RomParser.DoorEntry>
        get() = _workingDoors
        private set(value) { _workingDoors.clear(); _workingDoors.addAll(value) }

    internal fun effectiveDoorsForRoom(roomId: Int, romParser: RomParser) =
        resolveRoomDoors(roomId, romParser)

    /** Working enemy population for the current room (includes edits). */
    private val _workingEnemies = mutableListOf<RomParser.EnemyEntry>()
    val workingEnemies: List<RomParser.EnemyEntry> get() = _workingEnemies

    /** Working scroll data for the current room. One byte per screen (R/B/G). */
    private var _workingScrolls = IntArray(0)
    val workingScrolls: IntArray get() = _workingScrolls
    private var _originalScrolls = IntArray(0)
    var scrollVersion by mutableStateOf(0)
        private set

    // ─── Tileset editor ─────────────────────────────────────────

    /** The currently-viewed tileset in the tileset editor (independent of loaded room). */
    var editorTilesetId by mutableStateOf(0)
        private set

    /** TileGraphics for the tileset editor view (may differ from room's tileGraphics). */
    var editorTileGraphics by mutableStateOf<TileGraphics?>(null)
        private set
    private var editorTilesetParser: RomParser? = null
    private var editorBasePlaceholders: Set<Int> = emptySet()

    /** Slots filled by project art, including switch frames retained after undoing their room placement. */
    internal fun addedEditorMetatiles(): List<Int> {
        val graphics = editorTileGraphics ?: return emptyList()
        return editorBasePlaceholders.filterNot(graphics::isPlaceholderMetatile).asReversed()
    }

    /** Currently selected metatile index in the tileset editor (-1 = none). */
    var editorSelectedMetatile by mutableStateOf(-1)
        private set

    /** Shared by the room and Tiles pixel windows, separate from tile and room copies. */
    internal var tilePixelClipboard by mutableStateOf<TilePixelClipboard?>(null)

    internal fun refreshAsmTilesetPaletteAccesses() {
        asmTilesetPaletteAccesses = if (
            project.asmWorkspace.enabled &&
            project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE &&
            projectFilePath.isNotBlank()
        ) {
            runCatching { asmTilesetPaletteBridge.accessAll(projectFilePath) }.getOrElse { problem ->
                (0 until TileGraphics.NUM_TILESETS).associateWith { tilesetId ->
                    AsmTilesetPaletteAccess.AsmOnly(
                        tilesetId,
                        "Palette source could not be resolved: ${problem.message ?: problem::class.simpleName}",
                    )
                }
            }
        } else emptyMap()
        asmTilesetPaletteAccessRevision = asmTilesetSourceRevision
    }

    private fun asmTilesetPaletteAccess(tilesetId: Int): AsmTilesetPaletteAccess? {
        if (!project.asmWorkspace.enabled || project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE ||
            projectFilePath.isBlank()
        ) return null
        if (
            asmTilesetPaletteAccesses.isEmpty() ||
            asmTilesetPaletteAccessRevision != asmTilesetSourceRevision
        ) refreshAsmTilesetPaletteAccesses()
        return asmTilesetPaletteAccesses[tilesetId]
    }

    internal fun refreshAsmTilesetGraphicsAccesses() {
        asmTilesetGraphicsAccesses = if (
            project.asmWorkspace.enabled &&
            project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE &&
            projectFilePath.isNotBlank()
        ) {
            runCatching { asmTilesetGraphicsBridge.accessAll(projectFilePath) }.getOrElse { problem ->
                buildMap {
                    for (tilesetId in 0 until TileGraphics.NUM_TILESETS) {
                        for (kind in listOf(AsmTilesetGraphicsKind.AREA_TILES, AsmTilesetGraphicsKind.AREA_METATILES)) {
                            val key = AsmTilesetGraphicsKey(kind, tilesetId)
                            put(key, AsmTilesetGraphicsAccess.AsmOnly(
                                key,
                                "Source asset could not be resolved: ${problem.message ?: problem::class.simpleName}",
                            ))
                        }
                    }
                    for (kind in listOf(AsmTilesetGraphicsKind.COMMON_TILES, AsmTilesetGraphicsKind.COMMON_METATILES)) {
                        val key = AsmTilesetGraphicsKey(kind)
                        put(key, AsmTilesetGraphicsAccess.AsmOnly(
                            key,
                            "Source asset could not be resolved: ${problem.message ?: problem::class.simpleName}",
                        ))
                    }
                }
            }
        } else emptyMap()
        asmTilesetGraphicsAccessRevision = asmTilesetSourceRevision
    }

    private fun asmTilesetGraphicsAccess(
        kind: AsmTilesetGraphicsKind,
        tilesetId: Int = editorTilesetId,
    ): AsmTilesetGraphicsAccess? {
        if (!project.asmWorkspace.enabled || project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE ||
            projectFilePath.isBlank()
        ) return null
        if (
            asmTilesetGraphicsAccesses.isEmpty() ||
            asmTilesetGraphicsAccessRevision != asmTilesetSourceRevision
        ) refreshAsmTilesetGraphicsAccesses()
        val key = AsmTilesetGraphicsKey(
            kind,
            tilesetId.takeIf { kind == AsmTilesetGraphicsKind.AREA_TILES || kind == AsmTilesetGraphicsKind.AREA_METATILES },
        )
        return asmTilesetGraphicsAccesses[key]
    }

    internal fun refreshAsmNativeSpriteAccesses() {
        asmNativeSpriteAccesses = if (
            project.asmWorkspace.enabled &&
            project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE &&
            projectFilePath.isNotBlank()
        ) {
            runCatching { asmNativeSpriteAssetBridge.accessAll(projectFilePath) }.getOrElse { problem ->
                NativeSpriteAssets.SOURCES.associate { source ->
                    source.key to AsmNativeSpriteAssetAccess.AsmOnly(
                        source.key,
                        "Sprite source could not be resolved: ${problem.message ?: problem::class.simpleName}",
                    )
                }
            }
        } else emptyMap()
        asmNativeSpriteAccessRevision = asmVisualSourceRevision
    }

    private fun asmNativeSpriteAccess(sourceKey: String): AsmNativeSpriteAssetAccess? {
        if (!project.asmWorkspace.enabled || project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE ||
            projectFilePath.isBlank()
        ) return null
        if (asmNativeSpriteAccesses.isEmpty() || asmNativeSpriteAccessRevision != asmVisualSourceRevision) {
            refreshAsmNativeSpriteAccesses()
        }
        return asmNativeSpriteAccesses[sourceKey]
            ?: AsmNativeSpriteAssetAccess.AsmOnly(sourceKey, "This sprite source is not in the supported ASM asset catalog.")
    }

    internal fun nativeSpriteEditingStatus(sourceKey: String): NativeSpriteEditingStatus =
        when (val access = asmNativeSpriteAccess(sourceKey)) {
            null -> NativeSpriteEditingStatus(editable = true, sourceManaged = false)
            is AsmNativeSpriteAssetAccess.AsmOnly -> NativeSpriteEditingStatus(
                editable = false,
                sourceManaged = true,
                message = access.reason,
            )
            is AsmNativeSpriteAssetAccess.Editable -> NativeSpriteEditingStatus(
                editable = true,
                sourceManaged = true,
                modified = access.modified,
                message = if (access.managedAssetId != null) {
                    "ASM data · ${access.assetPath} · ${access.encodedSize} B in checked project space"
                } else {
                    "ASM data · ${access.assetPath} · ${access.encodedSize} / ${access.capacity} B native envelope"
                },
            )
        }

    private fun asmNativeSpritePaletteAccessAll(addresses: Set<Int>): Map<Int, AsmNativeSpritePaletteAccess> {
        if (!project.asmWorkspace.enabled || project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE ||
            projectFilePath.isBlank()
        ) return emptyMap()
        if (asmNativeSpritePaletteAccessRevision != asmVisualSourceRevision) {
            asmNativeSpritePaletteAccesses = emptyMap()
            asmNativeSpritePaletteAccessRevision = asmVisualSourceRevision
        }
        val missing = addresses - asmNativeSpritePaletteAccesses.keys
        if (missing.isNotEmpty()) {
            val resolved = runCatching {
                asmNativeSpritePaletteBridge.accessAll(projectFilePath, missing)
            }.getOrElse { problem ->
                missing.associateWith { address ->
                    AsmNativeSpritePaletteAccess.AsmOnly(
                        address,
                        "Palette source could not be resolved: ${problem.message ?: problem::class.simpleName}",
                    )
                }
            }
            asmNativeSpritePaletteAccesses = asmNativeSpritePaletteAccesses + resolved
        }
        return addresses.associateWith { address -> asmNativeSpritePaletteAccesses.getValue(address) }
    }

    private fun asmNativeSpritePaletteAccess(address: Int): AsmNativeSpritePaletteAccess? =
        asmNativeSpritePaletteAccessAll(setOf(address))[address]

    internal fun nativeSpritePaletteEditingStatus(address: Int): NativeSpriteEditingStatus =
        when (val access = asmNativeSpritePaletteAccess(address)) {
            null -> NativeSpriteEditingStatus(editable = true, sourceManaged = false)
            is AsmNativeSpritePaletteAccess.AsmOnly -> NativeSpriteEditingStatus(
                editable = false,
                sourceManaged = true,
                message = access.reason,
            )
            is AsmNativeSpritePaletteAccess.Editable -> NativeSpriteEditingStatus(
                editable = true,
                sourceManaged = true,
                modified = access.modified,
                message = "ASM data · ${access.sourceFileId} · ${access.address.toString(16).uppercase().padStart(6, '0')}",
            )
        }

    internal fun refreshAsmCinematicMapAccesses() {
        asmCinematicMapAccesses = if (
            project.asmWorkspace.enabled &&
            project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE &&
            projectFilePath.isNotBlank()
        ) {
            runCatching { asmCinematicMapAssetBridge.accessAll(projectFilePath) }.getOrElse { problem ->
                CinematicMapAssets.SUPPORTED.associate { asset ->
                    asset.key to AsmCinematicMapAssetAccess.AsmOnly(
                        asset.key,
                        "Scene-map source could not be resolved: ${problem.message ?: problem::class.simpleName}",
                    )
                }
            }
        } else emptyMap()
        asmCinematicMapAccessRevision = asmVisualSourceRevision
    }

    private fun asmCinematicMapAccessAll(): Map<String, AsmCinematicMapAssetAccess> {
        if (!project.asmWorkspace.enabled || project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE ||
            projectFilePath.isBlank()
        ) return emptyMap()
        if (asmCinematicMapAccesses.isEmpty() || asmCinematicMapAccessRevision != asmVisualSourceRevision) {
            refreshAsmCinematicMapAccesses()
        }
        return asmCinematicMapAccesses
    }

    private fun asmCinematicMapAccess(sourceKey: String): AsmCinematicMapAssetAccess? =
        asmCinematicMapAccessAll()[sourceKey]

    internal fun cinematicMapEditingStatus(sourceKey: String): NativeSpriteEditingStatus =
        when (val access = asmCinematicMapAccess(sourceKey)) {
            null -> NativeSpriteEditingStatus(
                editable = false,
                sourceManaged = false,
                message = "Scene-layout editing is available in ASM source mode.",
            )
            is AsmCinematicMapAssetAccess.AsmOnly -> NativeSpriteEditingStatus(
                editable = false,
                sourceManaged = true,
                message = access.reason,
            )
            is AsmCinematicMapAssetAccess.Editable -> NativeSpriteEditingStatus(
                editable = true,
                sourceManaged = true,
                modified = access.modified,
                message = if (access.managedAssetId != null) {
                    "ASM map · ${access.assetPath} · ${access.encodedSize} B in checked project space"
                } else {
                    "ASM map · ${access.assetPath} · ${access.encodedSize} / ${access.capacity} B native envelope"
                },
            )
        }

    private fun saveCinematicMap(
        sourceKey: String,
        rawData: ByteArray,
        expectedSourceBytes: ByteArray,
    ): Boolean {
        val access = asmCinematicMapAccess(sourceKey)
        if (access !is AsmCinematicMapAssetAccess.Editable) {
            postStatus("Scene-map edit blocked: ${(access as? AsmCinematicMapAssetAccess.AsmOnly)?.reason ?: "ASM source is unavailable."}")
            return false
        }
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Scene-map edit blocked: save or discard the ASM declaration draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val saved = asmCinematicMapAssetBridge.save(
                projectFilePath,
                sourceKey,
                rawData,
                expectedSourceBytes,
            )
            val after = saved.snapshot()
            if (!before.sourceBytes.contentEquals(after.sourceBytes) || before.managedAssetId != after.managedAssetId) {
                recordNativeSpriteSourceUndo(
                    "Edit cinematic map layout",
                    NativeSpriteSourceUndo.CinematicMap(projectFilePath, before, after),
                )
            }
            refreshAsmCinematicMapAccesses()
            postStatus("Updated ASM scene map ${saved.assetPath}")
            !before.sourceBytes.contentEquals(after.sourceBytes)
        } catch (relocation: AsmAssetRelocationRequiredException) {
            pendingTilesetAssetRelocation = TilesetAssetRelocationProposal.CinematicMap(
                projectFilePath,
                relocation.assetPath,
                relocation.requiredBytes,
                relocation.inPlaceCapacity,
                access.sourceFileId,
                sourceKey,
                rawData.copyOf(),
                expectedSourceBytes.copyOf(),
            )
            postStatus(
                "Scene map needs ${relocation.requiredBytes} bytes; its native envelope has " +
                    "${relocation.inPlaceCapacity}. Choose whether to move it to project space.",
            )
            false
        } catch (problem: Exception) {
            postStatus("Scene-map edit blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun restoreCinematicMap(sourceKey: String): Boolean {
        val access = asmCinematicMapAccess(sourceKey)
        if (access !is AsmCinematicMapAssetAccess.Editable || !access.modified) return false
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Scene-map restore blocked: save or discard the ASM declaration draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val restored = asmCinematicMapAssetBridge.restore(
                projectFilePath,
                sourceKey,
                access.sourceBytes,
            )
            val after = restored.snapshot()
            recordNativeSpriteSourceUndo(
                "Restore cinematic map layout",
                NativeSpriteSourceUndo.CinematicMap(projectFilePath, before, after),
            )
            if (access.managedAssetId != null) {
                asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(access.sourceFileId))
            }
            refreshAsmCinematicMapAccesses()
            postStatus("Restored ASM scene map ${restored.assetPath}")
            true
        } catch (problem: Exception) {
            postStatus("Scene-map restore blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun asmTextAccessAll(entries: Collection<TextEntry>): Map<String, AsmTextSourceAccess> {
        if (!project.asmWorkspace.enabled || project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE ||
            projectFilePath.isBlank()
        ) return emptyMap()
        if (asmTextSourceAccessRevision != asmVisualSourceRevision) {
            asmTextSourceAccesses = emptyMap()
            asmTextSourceAccessRevision = asmVisualSourceRevision
        }
        val missing = entries.filter { TextData.isFixedTilemapEntry(it) && it.id !in asmTextSourceAccesses }
        if (missing.isNotEmpty()) {
            val resolved = runCatching {
                asmTextSourceBridge.accessAll(projectFilePath, missing)
            }.getOrElse { problem ->
                missing.associate { entry ->
                    entry.id to AsmTextSourceAccess.AsmOnly(
                        entry.id,
                        "Text source could not be resolved: ${problem.message ?: problem::class.simpleName}",
                    )
                }
            }
            asmTextSourceAccesses = asmTextSourceAccesses + resolved
        }
        return entries.mapNotNull { entry -> asmTextSourceAccesses[entry.id]?.let { entry.id to it } }.toMap()
    }

    private fun asmTextAccess(entry: TextEntry): AsmTextSourceAccess? =
        asmTextAccessAll(listOf(entry))[entry.id]

    private fun asmTypewriterTextAccessAll(entries: Collection<TextEntry>): Map<String, AsmTypewriterTextAccess> {
        if (!project.asmWorkspace.enabled || project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE ||
            projectFilePath.isBlank()
        ) return emptyMap()
        if (asmTypewriterTextAccessRevision != asmVisualSourceRevision) {
            asmTypewriterTextAccesses = emptyMap()
            asmTypewriterTextAccessRevision = asmVisualSourceRevision
        }
        val missing = entries.filter { TextData.isTypewriterEntry(it) && it.id !in asmTypewriterTextAccesses }
        if (missing.isNotEmpty()) {
            val resolved = runCatching {
                asmTypewriterTextBridge.accessAll(projectFilePath, missing)
            }.getOrElse { problem ->
                missing.associate { entry ->
                    entry.id to AsmTypewriterTextAccess.AsmOnly(
                        entry.id,
                        "Typewriter source could not be resolved: ${problem.message ?: problem::class.simpleName}",
                    )
                }
            }
            asmTypewriterTextAccesses = asmTypewriterTextAccesses + resolved
        }
        return entries.mapNotNull { entry -> asmTypewriterTextAccesses[entry.id]?.let { entry.id to it } }.toMap()
    }

    private fun asmTypewriterTextAccess(entry: TextEntry): AsmTypewriterTextAccess? =
        asmTypewriterTextAccessAll(listOf(entry))[entry.id]

    private fun asmIntroStoryTextAccessAll(entries: Collection<TextEntry>): Map<String, AsmIntroStoryTextAccess> {
        if (!project.asmWorkspace.enabled || project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE ||
            projectFilePath.isBlank()
        ) return emptyMap()
        if (asmIntroStoryTextAccessRevision != asmVisualSourceRevision) {
            asmIntroStoryTextAccesses = emptyMap()
            asmIntroStoryTextAccessRevision = asmVisualSourceRevision
        }
        val missing = entries.filter {
            it.category == com.supermetroid.editor.rom.TextCategory.INTRO_STORY && it.id !in asmIntroStoryTextAccesses
        }
        if (missing.isNotEmpty()) {
            val resolved = runCatching {
                asmIntroStoryTextBridge.accessAll(projectFilePath, missing)
            }.getOrElse { problem ->
                missing.associate { entry ->
                    entry.id to AsmIntroStoryTextAccess.AsmOnly(
                        entry.id,
                        "Intro-story source could not be resolved: ${problem.message ?: problem::class.simpleName}",
                    )
                }
            }
            asmIntroStoryTextAccesses = asmIntroStoryTextAccesses + resolved
        }
        return entries.mapNotNull { entry -> asmIntroStoryTextAccesses[entry.id]?.let { entry.id to it } }.toMap()
    }

    private fun asmIntroStoryTextAccess(entry: TextEntry): AsmIntroStoryTextAccess? =
        asmIntroStoryTextAccessAll(listOf(entry))[entry.id]

    private var areaTextParser: RomParser? = null
    private var nativeAreaText = emptyList<TextEntry>()

    internal fun areaNameEntries(parser: RomParser): List<TextEntry> {
        if (areaTextParser !== parser) {
            nativeAreaText = TextData.readAreaNameEntries(parser.getRomData())
            areaTextParser = parser
        }
        val accesses = asmTextAccessAll(nativeAreaText)
        return nativeAreaText.map { entry ->
            val source = accesses[entry.id] as? AsmTextSourceAccess.Editable
            if (source == null) entry else entry.copy(text = source.text, rawBytes = source.rawData.copyOf())
        }
    }

    internal fun effectiveText(entry: TextEntry): String =
        if (textEntryEditingStatus(entry).sourceManaged) entry.text else project.textEdits[entry.id] ?: entry.text

    internal fun areaDisplayNames(parser: RomParser): List<String> {
        editVersion
        asmVisualSourceRevision
        return areaNameEntries(parser).mapIndexed { area, entry ->
            val raw = effectiveText(entry).trim()
            val canonical = MinimapData.AREA_NAMES[area]
            if (raw.isEmpty() || raw.equals(canonical, true) || area == 6 && raw == "COLONY") canonical else raw
        }
    }

    /** World layout changes affect project saves and image exports only. */
    internal fun updateWorldMapLayout(layout: WorldMapEdits) {
        project.worldMapOffsets.clear()
        project.worldMapOffsets.putAll(layout.offsets)
        project.worldMapScreenEdits.clear()
        project.worldMapScreenEdits.putAll(layout.screens)
        saves.recordDirty(true, affectsBuild = false)
    }

    internal fun textEntries(parser: RomParser): List<TextEntry> {
        val native = TextData.readAllText(parser.getRomData())
        val accesses = asmTextAccessAll(native)
        val typewriterAccesses = asmTypewriterTextAccessAll(native)
        val introAccesses = asmIntroStoryTextAccessAll(native)
        return native.map { entry ->
            when (val intro = introAccesses[entry.id]) {
                is AsmIntroStoryTextAccess.Editable -> entry.copy(
                    text = intro.text,
                    rawBytes = intro.rawData.copyOf(),
                    maxLength = intro.lineCapacities.sum(),
                )
                else -> when (val access = typewriterAccesses[entry.id]) {
                is AsmTypewriterTextAccess.Editable -> entry.copy(
                    text = access.text,
                    rawBytes = access.rawData.copyOf(),
                    maxLength = TextData.decodeTypewriterStream(access.rawData)?.lines?.sumOf { it.text.length }
                        ?: entry.maxLength,
                )
                    else -> when (val fixed = accesses[entry.id]) {
                    is AsmTextSourceAccess.Editable -> entry.copy(
                        text = fixed.text,
                        rawBytes = fixed.rawData.copyOf(),
                    )
                    else -> entry
                    }
                }
            }
        }
    }

    internal fun textEntryEditingStatus(entry: TextEntry): NativeSpriteEditingStatus {
        if (entry.category == com.supermetroid.editor.rom.TextCategory.INTRO_STORY) {
            return when (val access = asmIntroStoryTextAccess(entry)) {
                null -> NativeSpriteEditingStatus(editable = entry.writable, sourceManaged = false)
                is AsmIntroStoryTextAccess.AsmOnly -> NativeSpriteEditingStatus(
                    editable = false,
                    sourceManaged = true,
                    message = access.reason,
                )
                is AsmIntroStoryTextAccess.Editable -> NativeSpriteEditingStatus(
                    editable = true,
                    sourceManaged = true,
                    modified = access.modified,
                    message = "ASM intro page · ${access.sourceFileId} · ${access.lineCapacities.sum()} fixed glyph slots",
                )
            }
        }
        if (TextData.isTypewriterEntry(entry)) return when (val access = asmTypewriterTextAccess(entry)) {
            null -> NativeSpriteEditingStatus(editable = entry.writable, sourceManaged = false)
            is AsmTypewriterTextAccess.AsmOnly -> NativeSpriteEditingStatus(
                editable = false,
                sourceManaged = true,
                message = access.reason,
            )
            is AsmTypewriterTextAccess.Editable -> NativeSpriteEditingStatus(
                editable = true,
                sourceManaged = true,
                modified = access.modified,
                message = if (access.managedAssetId == null) {
                    "ASM typewriter · ${access.sourceFileId} · ${access.rawData.size} / ${access.capacity} B native"
                } else {
                    "ASM typewriter · ${access.rawData.size} B · checked bank \$A6 space"
                },
            )
        }
        return when (val access = asmTextAccess(entry)) {
            null -> NativeSpriteEditingStatus(editable = entry.writable, sourceManaged = false)
            is AsmTextSourceAccess.AsmOnly -> NativeSpriteEditingStatus(
                editable = false,
                sourceManaged = true,
                message = access.reason,
            )
            is AsmTextSourceAccess.Editable -> NativeSpriteEditingStatus(
                editable = true,
                sourceManaged = true,
                modified = access.modified,
                message = "ASM text · ${access.sourceFileId} · ${access.address.toString(16).uppercase().padStart(6, '0')}",
            )
        }
    }

    internal fun updateTextEntry(entry: TextEntry, newText: String): Boolean {
        if (entry.category == com.supermetroid.editor.rom.TextCategory.INTRO_STORY) {
            return updateIntroStoryTextEntry(entry, newText)
        }
        if (TextData.isTypewriterEntry(entry)) return updateTypewriterTextEntry(entry, newText)
        val access = asmTextAccess(entry)
        if (access == null) {
            if (newText == entry.text) project.textEdits.remove(entry.id) else project.textEdits[entry.id] = newText
            markDirty()
            editVersion++
            return true
        }
        if (access !is AsmTextSourceAccess.Editable) {
            postStatus("Text edit blocked: ${(access as AsmTextSourceAccess.AsmOnly).reason}")
            return false
        }
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Text edit blocked: save or discard the ASM text draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val saved = asmTextSourceBridge.save(projectFilePath, entry, newText, access.sourceText)
            val legacyRemoved = project.textEdits.remove(entry.id) != null
            val after = saved.snapshot()
            if (before.sourceText != after.sourceText) {
                recordNativeSpriteSourceUndo(
                    "Edit ${entry.label}",
                    NativeSpriteSourceUndo.Text(projectFilePath, entry, before, after),
                )
            }
            asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(saved.sourceFileId))
            asmTextSourceAccesses = emptyMap()
            asmTextSourceAccessRevision = Long.MIN_VALUE
            dirty = true
            editVersion++
            postStatus("Updated ASM text ${entry.label}")
            legacyRemoved || before.sourceText != after.sourceText
        } catch (problem: Exception) {
            postStatus("Text edit blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun updateTypewriterTextEntry(entry: TextEntry, newText: String): Boolean {
        val access = asmTypewriterTextAccess(entry)
        if (access == null) {
            if (newText == entry.text) project.textEdits.remove(entry.id) else project.textEdits[entry.id] = newText
            markDirty()
            editVersion++
            return true
        }
        if (access !is AsmTypewriterTextAccess.Editable) {
            postStatus("Text edit blocked: ${(access as AsmTypewriterTextAccess.AsmOnly).reason}")
            return false
        }
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Text edit blocked: save or discard the ASM typewriter draft first.")
            return false
        }
        val before = access.snapshot()
        return try {
            val saved = asmTypewriterTextBridge.save(projectFilePath, entry, newText, before)
            val legacyRemoved = project.textEdits.remove(entry.id) != null
            val after = saved.snapshot()
            if (!before.rawData.contentEquals(after.rawData) || before.sourceText != after.sourceText ||
                before.managedAssetId != after.managedAssetId
            ) {
                recordNativeSpriteSourceUndo(
                    "Edit ${entry.label}",
                    NativeSpriteSourceUndo.TypewriterText(projectFilePath, entry, before, after),
                )
            }
            asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(saved.sourceFileId))
            refreshAsmTypewriterTextAccesses()
            dirty = true
            editVersion++
            postStatus("Updated ASM typewriter ${entry.label}")
            legacyRemoved || !before.rawData.contentEquals(after.rawData)
        } catch (relocation: AsmAssetRelocationRequiredException) {
            val rawData = runCatching {
                TextData.encodeTypewriterText(newText, access.rawData, preserveLineSlots = false)
            }.getOrElse { problem ->
                postStatus("Text edit blocked: ${problem.message ?: problem::class.simpleName}")
                return false
            }
            pendingTilesetAssetRelocation = TilesetAssetRelocationProposal.TypewriterText(
                projectFilePath = projectFilePath,
                assetPath = relocation.assetPath,
                requiredBytes = relocation.requiredBytes,
                inPlaceCapacity = relocation.inPlaceCapacity,
                sourceFileId = access.sourceFileId,
                entry = entry,
                rawData = rawData,
                expected = before,
            )
            postStatus(
                "Typewriter text needs ${relocation.requiredBytes} bytes; its native slots have " +
                    "${relocation.inPlaceCapacity}. Choose whether to move it within bank \$A6.",
            )
            false
        } catch (problem: Exception) {
            postStatus("Text edit blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun refreshAsmTypewriterTextAccesses() {
        asmTypewriterTextAccesses = emptyMap()
        asmTypewriterTextAccessRevision = Long.MIN_VALUE
    }

    private fun updateIntroStoryTextEntry(entry: TextEntry, newText: String): Boolean {
        val access = asmIntroStoryTextAccess(entry)
        if (access == null) {
            if (newText == entry.text) project.textEdits.remove(entry.id) else project.textEdits[entry.id] = newText
            markDirty()
            editVersion++
            return true
        }
        if (access !is AsmIntroStoryTextAccess.Editable) {
            postStatus("Text edit blocked: ${(access as AsmIntroStoryTextAccess.AsmOnly).reason}")
            return false
        }
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Text edit blocked: save or discard the ASM intro-page draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val saved = asmIntroStoryTextBridge.save(projectFilePath, entry, newText, before)
            val legacyRemoved = project.textEdits.remove(entry.id) != null
            val after = saved.snapshot()
            if (before.sourceText != after.sourceText) {
                recordNativeSpriteSourceUndo(
                    "Edit ${entry.label}",
                    NativeSpriteSourceUndo.IntroStoryText(projectFilePath, entry, before, after),
                )
            }
            asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(saved.sourceFileId))
            refreshAsmIntroStoryTextAccesses()
            dirty = true
            editVersion++
            postStatus("Updated ASM intro page ${entry.label}")
            legacyRemoved || before.sourceText != after.sourceText
        } catch (problem: Exception) {
            postStatus("Text edit blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun refreshAsmIntroStoryTextAccesses() {
        asmIntroStoryTextAccesses = emptyMap()
        asmIntroStoryTextAccessRevision = Long.MIN_VALUE
    }

    internal fun resetTextEntry(entry: TextEntry): Boolean {
        if (entry.category == com.supermetroid.editor.rom.TextCategory.INTRO_STORY) {
            return resetIntroStoryTextEntry(entry)
        }
        if (TextData.isTypewriterEntry(entry)) return resetTypewriterTextEntry(entry)
        val access = asmTextAccess(entry)
        if (access == null) {
            val changed = project.textEdits.remove(entry.id) != null
            if (changed) {
                markDirty()
                editVersion++
            }
            return changed
        }
        if (access !is AsmTextSourceAccess.Editable || !access.modified) {
            return project.textEdits.remove(entry.id) != null
        }
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Text restore blocked: save or discard the ASM text draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val restored = asmTextSourceBridge.restore(projectFilePath, entry, access.sourceText)
            project.textEdits.remove(entry.id)
            val after = restored.snapshot()
            recordNativeSpriteSourceUndo(
                "Restore ${entry.label}",
                NativeSpriteSourceUndo.Text(projectFilePath, entry, before, after),
            )
            asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(restored.sourceFileId))
            asmTextSourceAccesses = emptyMap()
            asmTextSourceAccessRevision = Long.MIN_VALUE
            dirty = true
            editVersion++
            postStatus("Restored ASM text ${entry.label}")
            true
        } catch (problem: Exception) {
            postStatus("Text restore blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun resetTypewriterTextEntry(entry: TextEntry): Boolean {
        val access = asmTypewriterTextAccess(entry)
        if (access == null) {
            val changed = project.textEdits.remove(entry.id) != null
            if (changed) { markDirty(); editVersion++ }
            return changed
        }
        if (access !is AsmTypewriterTextAccess.Editable || !access.modified) return false
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Text restore blocked: save or discard the ASM typewriter draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val restored = asmTypewriterTextBridge.restore(projectFilePath, entry, before)
            project.textEdits.remove(entry.id)
            val after = restored.snapshot()
            recordNativeSpriteSourceUndo(
                "Restore ${entry.label}",
                NativeSpriteSourceUndo.TypewriterText(projectFilePath, entry, before, after),
            )
            asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(restored.sourceFileId))
            refreshAsmTypewriterTextAccesses()
            dirty = true
            editVersion++
            postStatus("Restored ASM typewriter ${entry.label}")
            true
        } catch (problem: Exception) {
            postStatus("Text restore blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun resetIntroStoryTextEntry(entry: TextEntry): Boolean {
        val access = asmIntroStoryTextAccess(entry)
        if (access == null) {
            val changed = project.textEdits.remove(entry.id) != null
            if (changed) { markDirty(); editVersion++ }
            return changed
        }
        if (access !is AsmIntroStoryTextAccess.Editable || !access.modified) return false
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Text restore blocked: save or discard the ASM intro-page draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val restored = asmIntroStoryTextBridge.restore(projectFilePath, entry, before)
            project.textEdits.remove(entry.id)
            val after = restored.snapshot()
            recordNativeSpriteSourceUndo(
                "Restore ${entry.label}",
                NativeSpriteSourceUndo.IntroStoryText(projectFilePath, entry, before, after),
            )
            asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(restored.sourceFileId))
            refreshAsmIntroStoryTextAccesses()
            dirty = true
            editVersion++
            postStatus("Restored ASM intro page ${entry.label}")
            true
        } catch (problem: Exception) {
            postStatus("Text restore blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    // ─── Credits group management ──────────────────────────────

    internal var autoCreditsProblem by mutableStateOf<String?>(null)
        private set

    internal fun setAutoCreditsEnabled(enabled: Boolean) {
        if (project.generalSettings.autoCreditsEnabled == enabled) return
        project.generalSettings.autoCreditsEnabled = enabled
        dirty = true
        editVersion++
        if (enabled) syncAutomaticCredits() else autoCreditsProblem = null
    }

    internal fun syncAutomaticCredits(): Boolean {
        if (!project.generalSettings.autoCreditsEnabled) return true
        val attribution = project.customGfx.samusCommunitySource?.creditAttribution()
        val after = reconcileAutomaticCredits(creditsSnapshot(), "samus", attribution)
        if (after == project.creditsGroups) {
            autoCreditsProblem = null
            return true
        }
        val parser = asmPlmSourceBridge?.catalog?.parser ?: currentRomParser ?: sourceRomData?.let(::RomParser)
        val parsed = parser?.let { runCatching { CreditsData.parseCredits(it) }.getOrNull() }
        if (parser != null && parsed == null) {
            autoCreditsProblem = "Auto Credits needs a supported end-credit roll. Review End Credits before adding attribution."
            return false
        }
        val rows = parsed?.availableCustomRows
        val changed = editCreditsGroups("Update community asset credits", rows) { groups ->
            groups.clear()
            groups.addAll(after)
            true
        }
        autoCreditsProblem = if (changed) null else "Auto Credits needs attention in End Credits. $statusMessage"
        return changed
    }

    private data class CreditsHistory(
        val before: List<ProjectCreditsGroup>,
        val after: List<ProjectCreditsGroup>,
        val source: AsmCreditsVisualEdit? = null,
    )

    private val creditsHistory = java.util.IdentityHashMap<EditOperation, CreditsHistory>()

    private fun creditsSnapshot(): List<ProjectCreditsGroup> = project.creditsGroups.map { group ->
        group.copy(names = group.names.toMutableList())
    }

    private fun restoreCreditsSnapshot(snapshot: List<ProjectCreditsGroup>) {
        project.creditsGroups.clear()
        project.creditsGroups.addAll(snapshot.map { it.copy(names = it.names.toMutableList()) })
        dirty = true
        editVersion++
    }

    private fun editCreditsGroups(
        description: String,
        availableRows: Int? = null,
        edit: (MutableList<ProjectCreditsGroup>) -> Boolean,
    ): Boolean {
        val before = creditsSnapshot()
        val after = before.map { it.copy(names = it.names.toMutableList()) }.toMutableList()
        if (!edit(after) || before == after) return false
        if (after.size > CreditsData.MAX_CUSTOM_GROUPS || after.any { it.names.size !in 1..CreditsData.MAX_NAMES_PER_GROUP }) {
            postStatus("Credits edit exceeds the supported group or name limits")
            return false
        }
        val rowsNeeded = after.sumOf { 1 + it.names.size * 2 }
        if (availableRows != null && rowsNeeded > availableRows) {
            postStatus("Credits need $rowsNeeded tilemap rows, but only $availableRows are available")
            return false
        }
        val sourceEdit = if (
            project.asmWorkspace.enabled &&
            project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE
        ) {
            val bridge = asmPlmSourceBridge?.credits
            if (bridge == null) {
                postStatus("Credits edit blocked: wait for the Project ASM workspace.")
                return false
            }
            runCatching { bridge.applyVisualEdit(before, after) }.getOrElse { problem ->
                postStatus("Credits edit blocked: ${problem.message ?: "invalid credits source"}")
                return false
            }
        } else null
        project.creditsGroups.clear()
        project.creditsGroups.addAll(after.map { it.copy(names = it.names.toMutableList()) })
        val operation = EditOperation(description)
        creditsHistory.keys.retainAll(undoStack + redoStack)
        creditsHistory[operation] = CreditsHistory(before, creditsSnapshot(), sourceEdit)
        undoStack.add(operation)
        redoStack.clear()
        undoVersion++
        markDirty()
        editVersion++
        return true
    }

    private fun restoreCredits(operation: EditOperation, undo: Boolean): Boolean {
        val history = creditsHistory.getValue(operation)
        return runCatching {
            require(creditsSnapshot() == if (undo) history.after else history.before) {
                "Credits changed. Restore the newer edit first."
            }
            history.source?.let { source ->
                val bridge = requireNotNull(asmPlmSourceBridge?.credits) {
                    "Wait for the Project ASM workspace before restoring source-authored credits."
                }
                if (undo) bridge.undo(source.afterSource, source.sourceChange)
                else bridge.redo(source.beforeSource, source.sourceChange)
            }
            restoreCreditsSnapshot(if (undo) history.before else history.after)
            if (undo) {
                check(undoStack.lastOrNull() === operation)
                undoStack.removeAt(undoStack.lastIndex)
                redoStack.add(operation)
            } else {
                check(redoStack.lastOrNull() === operation)
                redoStack.removeAt(redoStack.lastIndex)
                undoStack.add(operation)
            }
            undoVersion++
            true
        }.getOrElse { problem ->
            postStatus("Credits Undo/Redo blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    internal fun addCreditsGroup(availableRows: Int? = null): Boolean {
        if (project.creditsGroups.size >= CreditsData.MAX_CUSTOM_GROUPS) {
            postStatus("Maximum of ${CreditsData.MAX_CUSTOM_GROUPS} custom credit groups reached")
            return false
        }
        return editCreditsGroups("Add credit group", availableRows) { groups ->
            val automaticTail = groups.takeLastWhile { it.attribution != null }.size
            groups.add(groups.size - automaticTail, ProjectCreditsGroup(header = "NEW SECTION", names = mutableListOf("NAME HERE")))
            true
        }
    }

    internal fun removeCreditsGroup(index: Int): Boolean = editCreditsGroups("Remove credit group") { groups ->
        if (index !in groups.indices) false else groups.removeAt(index).let { true }
    }

    internal fun moveCreditsGroup(from: Int, to: Int): Boolean = editCreditsGroups("Reorder credit sections") { groups ->
        if (from !in groups.indices || to !in groups.indices || from == to) false
        else { groups.add(to, groups.removeAt(from)); true }
    }

    internal fun moveCreditsName(groupIndex: Int, from: Int, to: Int): Boolean = editCreditsGroups("Reorder credit names") { groups ->
        val names = groups.getOrNull(groupIndex)?.names ?: return@editCreditsGroups false
        if (from !in names.indices || to !in names.indices || from == to) false
        else { names.add(to, names.removeAt(from)); true }
    }

    internal fun updateCreditsGroupHeader(index: Int, header: String): Boolean {
        val cleaned = header.uppercase().filter { it in CreditsData.ALLOWED_CHARS }.take(CreditsData.MAX_HEADER_LENGTH)
        return editCreditsGroups("Edit credit group header") { groups ->
            groups.getOrNull(index)?.let { it.header = cleaned; true } ?: false
        }
    }

    internal fun updateCreditsGroupName(groupIndex: Int, nameIndex: Int, name: String): Boolean {
        val cleaned = name.uppercase().filter { it in CreditsData.ALLOWED_CHARS }.take(CreditsData.MAX_NAME_LENGTH)
        return editCreditsGroups("Edit credit name") { groups ->
            val group = groups.getOrNull(groupIndex) ?: return@editCreditsGroups false
            if (nameIndex !in group.names.indices) false else {
                group.names[nameIndex] = cleaned
                true
            }
        }
    }

    internal fun addCreditsName(groupIndex: Int, availableRows: Int? = null): Boolean {
        val group = project.creditsGroups.getOrNull(groupIndex) ?: return false
        if (group.names.size >= CreditsData.MAX_NAMES_PER_GROUP) {
            postStatus("Maximum of ${CreditsData.MAX_NAMES_PER_GROUP} names per group reached")
            return false
        }
        return editCreditsGroups("Add credit name", availableRows) { groups ->
            groups.getOrNull(groupIndex)?.names?.add("NAME HERE") ?: false
        }
    }

    internal fun removeCreditsName(groupIndex: Int, nameIndex: Int): Boolean {
        val group = project.creditsGroups.getOrNull(groupIndex) ?: return false
        if (nameIndex !in group.names.indices) return false
        if (group.names.size <= 1) {
            postStatus("A credit group must have at least one name")
            return false
        }
        return editCreditsGroups("Remove credit name") { groups ->
            groups[groupIndex].names.removeAt(nameIndex)
            true
        }
    }

    private fun saveNativeSpritePalette(
        address: Int,
        rawPalette: ByteArray,
        expectedSourceText: String,
    ): Boolean {
        val access = asmNativeSpritePaletteAccess(address)
        if (access !is AsmNativeSpritePaletteAccess.Editable) {
            postStatus("Palette edit blocked: ${(access as? AsmNativeSpritePaletteAccess.AsmOnly)?.reason ?: "ASM source is unavailable."}")
            return false
        }
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Palette edit blocked: save or discard the ASM palette draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val saved = asmNativeSpritePaletteBridge.save(
                projectFilePath,
                address,
                rawPalette,
                expectedSourceText,
            )
            val after = saved.snapshot()
            if (before.sourceText != after.sourceText) {
                recordNativeSpriteSourceUndo(
                    "Edit native sprite palette",
                    NativeSpriteSourceUndo.Palette(projectFilePath, before, after),
                )
            }
            asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(saved.sourceFileId))
            asmNativeSpritePaletteAccesses = emptyMap()
            asmNativeSpritePaletteAccessRevision = Long.MIN_VALUE
            postStatus("Updated ASM palette row ${address.toString(16).uppercase().padStart(6, '0')}")
            before.sourceText != after.sourceText
        } catch (problem: Exception) {
            postStatus("Palette edit blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun restoreNativeSpritePalette(address: Int): Boolean {
        val access = asmNativeSpritePaletteAccess(address) ?: return false
        if (access !is AsmNativeSpritePaletteAccess.Editable || !access.modified) return false
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Palette restore blocked: save or discard the ASM palette draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val restored = asmNativeSpritePaletteBridge.restore(
                projectFilePath,
                address,
                access.sourceText,
            )
            val after = restored.snapshot()
            recordNativeSpriteSourceUndo(
                "Restore native sprite palette",
                NativeSpriteSourceUndo.Palette(projectFilePath, before, after),
            )
            asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(restored.sourceFileId))
            asmNativeSpritePaletteAccesses = emptyMap()
            asmNativeSpritePaletteAccessRevision = Long.MIN_VALUE
            postStatus("Restored ASM palette row ${address.toString(16).uppercase().padStart(6, '0')}")
            true
        } catch (problem: Exception) {
            postStatus("Palette restore blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun retireNativeSpriteJson(sourceKey: String): Boolean =
        if (sourceKey == "ADB600") project.customGfx.spriteTileBlocks.remove("enemy:D07F") != null
        else project.customGfx.visualTileBlocks.remove(sourceKey) != null

    private fun recordNativeSpriteSourceUndo(description: String, history: NativeSpriteSourceUndo) {
        nativeSpriteSourceUndo.keys.retainAll(undoStack + redoStack)
        val operation = EditOperation(description)
        nativeSpriteSourceUndo[operation] = history
        undoStack.add(operation)
        redoStack.clear()
        undoVersion++
    }

    private fun saveNativeSpritePixels(
        sourceKey: String,
        rawData: ByteArray,
        expectedSourceBytes: ByteArray,
    ): Boolean {
        val access = asmNativeSpriteAccess(sourceKey)
        if (access !is AsmNativeSpriteAssetAccess.Editable) {
            postStatus("Sprite edit blocked: ${(access as? AsmNativeSpriteAssetAccess.AsmOnly)?.reason ?: "ASM source is unavailable."}")
            return false
        }
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(access.sourceFileId) == true) {
            postStatus("Sprite edit blocked: save or discard the ASM declaration draft first.")
            return false
        }
        return try {
            val before = access.snapshot()
            val saved = asmNativeSpriteAssetBridge.save(projectFilePath, sourceKey, rawData, expectedSourceBytes)
            val legacyRemoved = retireNativeSpriteJson(sourceKey)
            val after = saved.snapshot()
            if (!before.sourceBytes.contentEquals(after.sourceBytes) || before.managedAssetId != after.managedAssetId) {
                recordNativeSpriteSourceUndo(
                    "Edit native sprite pixels",
                    NativeSpriteSourceUndo.Pixels(projectFilePath, before, after),
                )
            }
            refreshAsmNativeSpriteAccesses()
            postStatus("Updated ASM sprite asset ${saved.assetPath}")
            legacyRemoved || !before.sourceBytes.contentEquals(after.sourceBytes)
        } catch (relocation: AsmAssetRelocationRequiredException) {
            pendingTilesetAssetRelocation = TilesetAssetRelocationProposal.NativeSpriteGraphics(
                projectFilePath = projectFilePath,
                assetPath = relocation.assetPath,
                requiredBytes = relocation.requiredBytes,
                inPlaceCapacity = relocation.inPlaceCapacity,
                sourceFileId = requireNotNull(access.relocation).sourceFileId,
                sourceKey = sourceKey,
                rawData = rawData.copyOf(),
                expectedSourceBytes = expectedSourceBytes.copyOf(),
            )
            postStatus(
                "Sprite data needs ${relocation.requiredBytes} bytes; its native envelope has " +
                    "${relocation.inPlaceCapacity}. Choose whether to move it to project space.",
            )
            false
        } catch (problem: Exception) {
            postStatus("Sprite edit blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun restoreNativeSpritePixels(sourceKey: String): Boolean {
        val access = asmNativeSpriteAccess(sourceKey)
        if (access !is AsmNativeSpriteAssetAccess.Editable) return retireNativeSpriteJson(sourceKey)
        if (access.sourceFileId.let { asmSourceWorkspace?.hasUnsavedSourceChanges(it) } == true) {
            postStatus("Sprite restore blocked: save or discard the ASM declaration draft first.")
            return false
        }
        if (!access.modified) return retireNativeSpriteJson(sourceKey)
        return try {
            val before = access.snapshot()
            val restored = asmNativeSpriteAssetBridge.restore(projectFilePath, sourceKey, access.sourceBytes)
            retireNativeSpriteJson(sourceKey)
            val after = restored.snapshot()
            recordNativeSpriteSourceUndo(
                "Restore native sprite pixels",
                NativeSpriteSourceUndo.Pixels(projectFilePath, before, after),
            )
            if (access.managedAssetId != null) {
                asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(access.sourceFileId))
            }
            refreshAsmNativeSpriteAccesses()
            postStatus("Restored ASM sprite asset ${restored.assetPath}")
            true
        } catch (problem: Exception) {
            postStatus("Sprite restore blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    internal fun tilesetGraphicsEditingStatus(
        kind: AsmTilesetGraphicsKind,
        tilesetId: Int = editorTilesetId,
    ): TilesetGraphicsEditingStatus = when (val access = asmTilesetGraphicsAccess(kind, tilesetId)) {
        null -> TilesetGraphicsEditingStatus(editable = true, sourceManaged = false)
        is AsmTilesetGraphicsAccess.AsmOnly -> TilesetGraphicsEditingStatus(
            editable = false,
            sourceManaged = true,
            message = access.reason,
        )
        is AsmTilesetGraphicsAccess.Editable -> {
            val aliases = access.affectedTilesetIds.filterNot { it == tilesetId }
            val storage = if (access.managedAssetId != null) {
                "${access.encodedSize} B · managed address planned at build"
            } else {
                "${access.encodedSize} / ${access.capacity} B native envelope"
            }
            TilesetGraphicsEditingStatus(
                editable = true,
                sourceManaged = true,
                message = when {
                    kind == AsmTilesetGraphicsKind.COMMON_TILES || kind == AsmTilesetGraphicsKind.COMMON_METATILES ->
                        "ASM data · ${access.assetPath} · $storage · shared common resource"
                    aliases.isEmpty() -> "ASM data · ${access.assetPath} · $storage"
                    else -> "ASM data · ${access.assetPath} · $storage · shared with ${aliases.joinToString()}"
                },
                affectedTilesetIds = access.affectedTilesetIds,
            )
        }
    }

    internal fun tilesetPaletteEditingStatus(tilesetId: Int): TilesetPaletteEditingStatus =
        when (val access = asmTilesetPaletteAccess(tilesetId)) {
            null -> TilesetPaletteEditingStatus(editable = true, sourceManaged = false)
            is AsmTilesetPaletteAccess.AsmOnly -> TilesetPaletteEditingStatus(
                editable = false,
                sourceManaged = true,
                message = access.reason,
            )
            is AsmTilesetPaletteAccess.Editable -> {
                val aliases = access.affectedTilesetIds.filterNot { it == tilesetId }
                val storage = if (access.managedAssetId != null) {
                    "${access.encodedSize} B · managed address planned at build"
                } else {
                    "${access.encodedSize} / ${access.capacity} B native envelope"
                }
                TilesetPaletteEditingStatus(
                    editable = true,
                    sourceManaged = true,
                    message = if (aliases.isEmpty()) {
                        "ASM data · ${access.assetPath} · $storage"
                    } else {
                        "ASM data · ${access.assetPath} · $storage · shared with ${aliases.joinToString() }"
                    },
                    affectedTilesetIds = access.affectedTilesetIds,
                )
            }
        }

    fun loadEditorTileset(tilesetId: Int, romParser: RomParser): Boolean {
        pendingTilesetAssetRelocation = null
        refreshAsmTilesetPaletteAccesses()
        refreshAsmTilesetGraphicsAccesses()
        editorTilesetId = tilesetId
        editorSelectedMetatile = -1
        val tg = TileGraphics(romParser)
        editorTilesetParser = romParser
        if (!tg.loadTileset(tilesetId)) { editorTileGraphics = null; return false }
        editorBasePlaceholders = tg.placeholderMetatileIndices()
        applyCustomGfxToTileGraphics(tg, tilesetId)
        editorTileGraphics = tg
        asmEditorTilesetVisualRevision = asmTilesetSourceRevision
        return true
    }

    /** Apply any project-stored custom graphics, metatile tables, and palette to a TileGraphics instance. */
    internal fun applyCustomGfxToTileGraphics(tg: TileGraphics, tilesetId: Int) {
        val gfxData = project.customGfx
        fun decoded(value: String?): ByteArray? = value?.let {
            runCatching { java.util.Base64.getDecoder().decode(it) }.getOrNull()
        }
        fun source(kind: AsmTilesetGraphicsKind): ByteArray? =
            (asmTilesetGraphicsAccess(kind, tilesetId) as? AsmTilesetGraphicsAccess.Editable)?.rawData
        (decoded(gfxData.varGfx[tilesetId.toString()]) ?: source(AsmTilesetGraphicsKind.AREA_TILES))
            ?.let(tg::applyCustomVarGfx)
        (decoded(gfxData.creGfx) ?: source(AsmTilesetGraphicsKind.COMMON_TILES))
            ?.let(tg::applyCustomCreGfx)
        (decoded(gfxData.tileTables[tilesetId.toString()]) ?: source(AsmTilesetGraphicsKind.AREA_METATILES))
            ?.let(tg::applyCustomVarTileTable)
        (decoded(gfxData.creTileTable) ?: source(AsmTilesetGraphicsKind.COMMON_METATILES))
            ?.let(tg::applyCustomCreTileTable)
        applyCustomPaletteToTileGraphics(tg, tilesetId)
    }

    // ─── Palette editing ──────────────────────────────────────────────

    /** Apply any project-stored custom palette to a TileGraphics instance. */
    internal fun applyCustomPaletteToTileGraphics(tg: TileGraphics, tilesetId: Int) {
        val sourceRaw = (asmTilesetPaletteAccess(tilesetId) as? AsmTilesetPaletteAccess.Editable)?.rawPalette
        val storedRaw = project.customGfx.palettes[tilesetId.toString()]?.let { encoded ->
            runCatching { java.util.Base64.getDecoder().decode(encoded) }.getOrNull()
        }
        val rawBgr = storedRaw?.takeIf { it.size == 256 } ?: sourceRaw ?: return
        try {
            for (row in 0..7) for (col in 0..15) {
                val offset = (row * 16 + col) * 2
                val bgr555 = (rawBgr[offset].toInt() and 0xFF) or
                        ((rawBgr[offset + 1].toInt() and 0xFF) shl 8)
                tg.setPaletteEntry(row, col, bgr555)
            }
        } catch (_: Exception) { }
    }

    private fun saveTilesetPaletteBytes(tilesetId: Int, rawBgr: ByteArray): Boolean {
        val access = asmTilesetPaletteAccess(tilesetId)
        if (access == null) {
            project.customGfx.palettes[tilesetId.toString()] =
                java.util.Base64.getEncoder().encodeToString(rawBgr)
            return true
        }
        if (access is AsmTilesetPaletteAccess.AsmOnly) {
            postStatus("Palette edit blocked: ${access.reason}")
            return false
        }
        access as AsmTilesetPaletteAccess.Editable
        val conflictingAliases = access.affectedTilesetIds.filter { alias ->
            alias != tilesetId && project.customGfx.palettes.containsKey(alias.toString())
        }
        if (conflictingAliases.isNotEmpty()) {
            postStatus(
                "Palette edit blocked: ${access.assetPath} is shared with tileset(s) " +
                    conflictingAliases.joinToString() + " that still have project palette overrides. Reset or migrate those first.",
            )
            return false
        }
        return try {
            val saved = asmTilesetPaletteBridge.save(
                projectFilePath,
                tilesetId,
                rawBgr,
                access.sourceBytes,
            )
            project.customGfx.palettes.remove(tilesetId.toString())
            refreshAsmTilesetPaletteAccesses()
            val aliases = saved.affectedTilesetIds.filterNot { it == tilesetId }
            postStatus(
                if (aliases.isEmpty()) "Updated ASM palette asset ${saved.assetPath}"
                else "Updated shared ASM palette asset ${saved.assetPath} (tilesets ${saved.affectedTilesetIds.joinToString()})",
            )
            true
        } catch (relocation: AsmAssetRelocationRequiredException) {
            pendingTilesetAssetRelocation = TilesetAssetRelocationProposal.Palette(
                projectFilePath = projectFilePath,
                assetPath = relocation.assetPath,
                requiredBytes = relocation.requiredBytes,
                inPlaceCapacity = relocation.inPlaceCapacity,
                affectedTilesetIds = access.affectedTilesetIds,
                sourceFileId = requireNotNull(access.relocation).sourceFileId,
                tilesetId = tilesetId,
                rawData = rawBgr.copyOf(),
                expectedSourceBytes = access.sourceBytes.copyOf(),
            )
            postStatus(
                "Palette needs ${relocation.requiredBytes} bytes; its native envelope has " +
                    "${relocation.inPlaceCapacity}. Choose whether to move it to project space.",
            )
            false
        } catch (problem: Exception) {
            postStatus("Palette edit blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun tilesetPaletteEffectKey(tilesetId: Int) = "tileset:$tilesetId"

    /** Remove the custom palette override, restoring the ROM default. */
    fun resetPaletteOverride(tilesetId: Int): Boolean {
        var restoredSource = false
        var restoredSourceIds = listOf(tilesetId)
        val access = asmTilesetPaletteAccess(tilesetId)
        if (access is AsmTilesetPaletteAccess.Editable && access.modified) {
            if (access.managedSourceFileId?.let { asmSourceWorkspace?.hasUnsavedSourceChanges(it) } == true) {
                postStatus("Palette restore blocked: save or discard the ASM declaration draft first.")
                return false
            }
            restoredSourceIds = access.affectedTilesetIds.ifEmpty { listOf(tilesetId) }
            restoredSource = try {
                val restored = asmTilesetPaletteBridge.restore(
                    projectFilePath,
                    tilesetId,
                    access.sourceBytes,
                )
                access.managedSourceFileId?.let { asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(it)) }
                refreshAsmTilesetPaletteAccesses()
                val aliases = restored.affectedTilesetIds.filterNot { it == tilesetId }
                postStatus(
                    if (aliases.isEmpty()) "Restored ASM palette asset ${restored.assetPath}"
                    else "Restored shared ASM palette asset ${restored.assetPath} (tilesets ${restored.affectedTilesetIds.joinToString()})",
                )
                true
            } catch (problem: Exception) {
                postStatus("Palette edit blocked: ${problem.message ?: problem::class.simpleName}")
                return false
            }
        }
        val removedPalette = project.customGfx.palettes.remove(tilesetId.toString()) != null
        var removedEffect = false
        restoredSourceIds.forEach { affected ->
            removedEffect = project.customGfx.paletteEffects.remove(tilesetPaletteEffectKey(affected)) != null || removedEffect
        }
        if (restoredSource || removedPalette || removedEffect) {
            dirty = true
            paletteVersion++
            return true
        }
        return false
    }

    /** Check if the project has a custom palette for the given tileset. */
    fun hasCustomPalette(tilesetId: Int): Boolean =
        project.customGfx.palettes.containsKey(tilesetId.toString()) ||
                project.customGfx.paletteEffects.containsKey(tilesetPaletteEffectKey(tilesetId)) ||
                (asmTilesetPaletteAccess(tilesetId) as? AsmTilesetPaletteAccess.Editable)?.modified == true

    fun hasCurrentTilesetOverrides(): Boolean =
        hasCustomVarGfx() ||
                hasCustomCreGfx() ||
                hasCustomVarTileTable() ||
                hasCustomCreTileTable() ||
                hasCustomPalette(editorTilesetId)

    fun resetCurrentTilesetOverrides(
        areaTiles: Boolean,
        commonTiles: Boolean,
        palette: Boolean,
        areaMetatiles: Boolean = false,
        commonMetatiles: Boolean = false,
    ): Boolean {
        var changed = false
        if (areaTiles) changed = resetTilesetGraphicsOverride(AsmTilesetGraphicsKind.AREA_TILES) || changed
        if (commonTiles) changed = resetTilesetGraphicsOverride(AsmTilesetGraphicsKind.COMMON_TILES) || changed
        if (areaMetatiles) changed = resetTilesetGraphicsOverride(AsmTilesetGraphicsKind.AREA_METATILES) || changed
        if (commonMetatiles) changed = resetTilesetGraphicsOverride(AsmTilesetGraphicsKind.COMMON_METATILES) || changed
        if (palette) {
            changed = resetPaletteOverride(editorTilesetId) || changed
        }
        if (changed) dirty = true
        return changed
    }

    // ─── Sprite palette editing (Samus, beams, bosses, enemies) ─────

    /**
     * Read a sprite palette region from ROM, applying any project overrides.
     * Returns BGR555 color array, or null if ROM not loaded.
     */
    fun readSpritePalette(regionId: String, romParser: RomParser): IntArray? {
        val palettes = com.supermetroid.editor.rom.SpritePalettes
        val region = palettes.findRegion(regionId) ?: return null
        return palettes.readProjectColors(romParser.getRomData(), project.customGfx.spritePalettes, region)
    }

    /** Save a sprite palette override to the project. */
    fun saveSpritePaletteOverride(regionId: String, colors: IntArray) {
        val region = com.supermetroid.editor.rom.SpritePalettes.findRegion(regionId) ?: return
        require(colors.size == region.colorCount)
        val bytes = com.supermetroid.editor.rom.SpritePalettes.colorsToBytes(colors)
        project.customGfx.spritePalettes[regionId] = java.util.Base64.getEncoder().encodeToString(bytes)
        invalidateSpriteEditorCaches()
        dirty = true
        paletteVersion++
    }

    /** Remove sprite palette override, restoring ROM default. */
    fun resetSpritePaletteOverride(regionId: String): Boolean {
        val removedPalette = project.customGfx.spritePalettes.remove(regionId) != null
        val removedEffect = project.customGfx.paletteEffects.remove(regionId) != null
        if (removedPalette || removedEffect) {
            invalidateSpriteEditorCaches()
            dirty = true
            paletteVersion++
            return true
        }
        return false
    }

    /** Check if a sprite palette has a project override. */
    fun hasSpritePaletteOverride(regionId: String): Boolean =
        project.customGfx.spritePalettes.containsKey(regionId) ||
                project.customGfx.paletteEffects.containsKey(regionId)

    // ─── Palette effect tracking ───────────────────────────────────

    /** Get the applied effect ID for a palette key, or null if none/custom. */
    fun getPaletteEffect(key: String): String? = project.customGfx.paletteEffects[key]

    /** Set the applied effect ID for a palette key. */
    fun setPaletteEffect(key: String, effectId: String) {
        project.customGfx.paletteEffects[key] = effectId
        dirty = true
    }

    /** Clear the effect tracking for a palette key (e.g. on reset or manual edit). */
    fun clearPaletteEffect(key: String): Boolean {
        val changed = project.customGfx.paletteEffects.remove(key) != null
        if (changed) {
            dirty = true
            paletteVersion++
        }
        return changed
    }

    /**
     * Read the palette for any tileset as BGR555 colors (128 = 8 rows × 16).
     * Applies project override if present unless [includeOverride] is false.
     */
    fun readTilesetPalette(tilesetId: Int, romParser: RomParser, includeOverride: Boolean = true): IntArray? {
        try {
            val sourcePalette = asmTilesetPaletteAccess(tilesetId) as? AsmTilesetPaletteAccess.Editable
            val raw = sourcePalette?.let { if (includeOverride) it.rawPalette else it.baselineRawPalette }
                ?: run {
                    val romData = romParser.getRomData()
                    val tablePC = romParser.snesToPc(0x8FE6A2)
                    val entryOffset = tablePC + tilesetId * 9
                    if (entryOffset + 9 > romData.size) return null
                    val palettePtr = (romData[entryOffset + 6].toInt() and 0xFF) or
                        ((romData[entryOffset + 7].toInt() and 0xFF) shl 8) or
                        ((romData[entryOffset + 8].toInt() and 0xFF) shl 16)
                    romParser.decompressLZ2(palettePtr)
                }
            if (raw.size < 256) return null
            val colors = IntArray(128)
            for (i in 0 until 128) {
                colors[i] = (raw[i * 2].toInt() and 0xFF) or
                        ((raw[i * 2 + 1].toInt() and 0xFF) shl 8)
            }
            val b64 = if (includeOverride) project.customGfx.palettes[tilesetId.toString()] else null
            if (b64 != null) {
                try {
                    val overrideBytes = java.util.Base64.getDecoder().decode(b64)
                    if (overrideBytes.size == 256) {
                        for (i in 0 until 128) {
                            colors[i] = (overrideBytes[i * 2].toInt() and 0xFF) or
                                    ((overrideBytes[i * 2 + 1].toInt() and 0xFF) shl 8)
                        }
                    }
                } catch (_: Exception) {}
            }
            return colors
        } catch (_: Exception) { return null }
    }

    /** Save a tileset palette from BGR555 color array (128 colors). */
    fun saveTilesetPaletteFromColors(tilesetId: Int, colors: IntArray): Boolean {
        if (colors.size != 128) return false
        val raw = ByteArray(256)
        for (i in 0 until 128) {
            raw[i * 2] = (colors[i] and 0xFF).toByte()
            raw[i * 2 + 1] = ((colors[i] shr 8) and 0xFF).toByte()
        }
        if (!saveTilesetPaletteBytes(tilesetId, raw)) return false
        dirty = true
        paletteVersion++
        val affected = tilesetPaletteEditingStatus(tilesetId).affectedTilesetIds.ifEmpty { listOf(tilesetId) }
        if (editorTilesetId in affected) {
            editorTileGraphics?.let { applyCustomPaletteToTileGraphics(it, editorTilesetId) }
        }
        if (currentTilesetId in affected) {
            tileGraphics?.let {
                applyCustomPaletteToTileGraphics(it, currentTilesetId)
                _editVersionState.value++
            }
        }
        return true
    }

    /** Freeze a provider-neutral palette write without changing project or ASM source state. */
    internal fun planAiPaletteMutation(
        paletteId: String,
        colors: IntArray,
    ): AiPaletteMutation {
        fun encoded(values: IntArray) = java.util.Base64.getEncoder()
            .encodeToString(com.supermetroid.editor.rom.SpritePalettes.colorsToBytes(values))
        return when {
            paletteId.startsWith("tileset:") -> {
                val tilesetId = paletteId.substringAfter(':').toIntOrNull()
                    ?.takeIf { it in 0 until TileGraphics.NUM_TILESETS }
                    ?: error("Unknown tileset palette '$paletteId'.")
                require(colors.size == 128) { "Tileset palettes require exactly 128 colors." }
                require(colors.all { it in 0..0x7FFF }) { "Palette colors must fit SNES BGR555." }
                val key = tilesetId.toString()
                val effectKey = "tileset:$tilesetId"
                val access = asmTilesetPaletteAccess(tilesetId)
                if (access is AsmTilesetPaletteAccess.AsmOnly) error(access.reason)
                if (access is AsmTilesetPaletteAccess.Editable) {
                    val declarationSourceId = access.managedSourceFileId ?: access.relocation?.sourceFileId
                    require(declarationSourceId?.let { asmSourceWorkspace?.hasUnsavedSourceChanges(it) } != true) {
                        "Palette planning is blocked while its ASM declaration has an unsaved draft. Save or discard the draft first."
                    }
                }
                val affected = (access as? AsmTilesetPaletteAccess.Editable)?.affectedTilesetIds
                    .orEmpty().ifEmpty { listOf(tilesetId) }
                val before = AiPaletteMutationState(
                    paletteId = paletteId,
                    overrideKey = key,
                    overrideValue = project.customGfx.palettes[key],
                    effectKey = effectKey,
                    effectValue = project.customGfx.paletteEffects[effectKey],
                    sourceTilesetId = (access as? AsmTilesetPaletteAccess.Editable)?.let { tilesetId },
                    sourceAssetPath = (access as? AsmTilesetPaletteAccess.Editable)?.assetPath,
                    sourceBytes = (access as? AsmTilesetPaletteAccess.Editable)?.sourceBytes?.copyOf(),
                    affectedTilesetIds = affected,
                )
                val after = if (access is AsmTilesetPaletteAccess.Editable) {
                    val conflictingAliases = access.affectedTilesetIds.filter { alias ->
                        alias != tilesetId && project.customGfx.palettes.containsKey(alias.toString())
                    }
                    require(conflictingAliases.isEmpty()) {
                        "${access.assetPath} is shared with tileset(s) ${conflictingAliases.joinToString()} that still " +
                            "have project palette overrides. Reset or migrate those first."
                    }
                    val raw = com.supermetroid.editor.rom.SpritePalettes.colorsToBytes(colors)
                    before.copy(
                        overrideValue = null,
                        effectValue = null,
                        sourceBytes = asmTilesetPaletteBridge.encode(access, raw),
                    )
                } else {
                    before.copy(overrideValue = encoded(colors), effectValue = null)
                }
                AiPaletteMutation(before, after)
            }
            paletteId.startsWith("sprite:") -> {
                val regionId = paletteId.substringAfter(':')
                val region = requireNotNull(com.supermetroid.editor.rom.SpritePalettes.findRegion(regionId)) {
                    "Unknown sprite palette '$paletteId'."
                }
                require(colors.size == region.colorCount) {
                    "${region.name} requires exactly ${region.colorCount} colors."
                }
                require(colors.all { it in 0..0x7FFF }) { "Palette colors must fit SNES BGR555." }
                val before = AiPaletteMutationState(
                    paletteId = paletteId,
                    overrideKey = regionId,
                    overrideValue = project.customGfx.spritePalettes[regionId],
                    effectKey = regionId,
                    effectValue = project.customGfx.paletteEffects[regionId],
                )
                AiPaletteMutation(before, before.copy(overrideValue = encoded(colors), effectValue = null))
            }
            else -> error("Palette ids must start with tileset: or sprite:.")
        }
    }

    internal fun requireAiPaletteState(expected: AiPaletteMutationState, operation: String) {
        val current = if (expected.paletteId.startsWith("tileset:")) {
            val tilesetId = requireNotNull(expected.sourceTilesetId ?: expected.paletteId.substringAfter(':').toIntOrNull())
            val access = asmTilesetPaletteAccess(tilesetId)
            expected.copy(
                overrideValue = project.customGfx.palettes[expected.overrideKey],
                effectValue = project.customGfx.paletteEffects[expected.effectKey],
                sourceAssetPath = (access as? AsmTilesetPaletteAccess.Editable)?.assetPath,
                sourceBytes = (access as? AsmTilesetPaletteAccess.Editable)?.sourceBytes?.copyOf(),
                affectedTilesetIds = (access as? AsmTilesetPaletteAccess.Editable)?.affectedTilesetIds
                    .orEmpty().ifEmpty { listOf(tilesetId) },
            )
        } else {
            expected.copy(
                overrideValue = project.customGfx.spritePalettes[expected.overrideKey],
                effectValue = project.customGfx.paletteEffects[expected.effectKey],
            )
        }
        require(expected.sameAs(current)) {
            "AI $operation was blocked because the palette or its shared ASM source changed. Nothing was changed."
        }
    }

    internal fun applyAiPaletteState(
        expected: AiPaletteMutationState,
        target: AiPaletteMutationState,
        parser: RomParser?,
    ) {
        requireAiPaletteState(expected, "palette transition")
        if (expected.sourceTilesetId != null) {
            asmTilesetPaletteBridge.replaceSourceBytes(
                projectFilePath = projectFilePath,
                tilesetId = expected.sourceTilesetId,
                sourceBytes = requireNotNull(target.sourceBytes),
                expectedSourceBytes = requireNotNull(expected.sourceBytes),
            )
            refreshAsmTilesetPaletteAccesses()
        }
        val palettes = if (target.paletteId.startsWith("tileset:")) project.customGfx.palettes
            else project.customGfx.spritePalettes
        if (target.overrideValue == null) palettes.remove(target.overrideKey)
        else palettes[target.overrideKey] = target.overrideValue
        if (target.effectValue == null) project.customGfx.paletteEffects.remove(target.effectKey)
        else project.customGfx.paletteEffects[target.effectKey] = target.effectValue
        invalidateSpriteEditorCaches()
        target.affectedTilesetIds.takeIf { it.isNotEmpty() }?.let { affected ->
            if (parser != null && currentTilesetId in affected) reloadCurrentRoomTileGraphics(parser)
            if (parser != null && editorTilesetId in affected) loadEditorTileset(editorTilesetId, parser)
        }
        dirty = true
        paletteVersion++
        editVersion++
    }

    fun reloadCurrentRoomTileGraphics(romParser: RomParser): Boolean {
        refreshAsmTilesetPaletteAccesses()
        refreshAsmTilesetGraphicsAccesses()
        val tg = TileGraphics(romParser)
        tileGraphics = if (tg.loadTileset(currentTilesetId)) {
            applyCustomGfxToTileGraphics(tg, currentTilesetId)
            tg
        } else {
            null
        }
        asmRoomTilesetVisualRevision = asmTilesetSourceRevision
        _editVersionState.value++
        return tileGraphics != null
    }

    /**
     * Rebuild already-loaded visual graphics after durable ASM source is saved.
     * The caller waits until no source buffers are dirty, so an in-progress ASM
     * draft cannot unexpectedly replace visual editor state.
     */
    internal fun refreshTilesetVisualsAfterAsmSave(romParser: RomParser): Boolean {
        val revision = asmTilesetSourceRevision
        if (revision < 0) return false
        var refreshed = false
        if (asmRoomTilesetVisualRevision != revision) {
            reloadCurrentRoomTileGraphics(romParser)
            refreshed = true
        }
        if (asmEditorTilesetVisualRevision != revision) {
            loadEditorTileset(editorTilesetId, romParser)
            refreshed = true
        }
        return refreshed
    }

    // ─── Tileset graphics export / import ────────────────────────────

    /** Both room rendering and the tileset picker must see committed pixel/composition edits. */
    private fun refreshSavedTilesetGraphics(affectedTilesets: Collection<Int>) {
        // Tileset thumbnail caches also use this redraw key for graphics changes.
        paletteVersion++
        val parser = currentRomParser
        if (parser != null && currentTilesetId in affectedTilesets) reloadCurrentRoomTileGraphics(parser)
        else editVersion++
    }

    /** Persist one visual tileset resource into ASM data, or project JSON outside ASM source mode. */
    internal fun saveTilesetGraphicsOverride(
        kind: AsmTilesetGraphicsKind,
        rawData: ByteArray,
        tilesetId: Int = editorTilesetId,
    ): Boolean {
        val targetId = tilesetId.takeIf {
            kind == AsmTilesetGraphicsKind.AREA_TILES || kind == AsmTilesetGraphicsKind.AREA_METATILES
        }
        val access = asmTilesetGraphicsAccess(kind, tilesetId)
        if (access == null) {
            val encoded = java.util.Base64.getEncoder().encodeToString(rawData)
            when (kind) {
                AsmTilesetGraphicsKind.AREA_TILES -> project.customGfx.varGfx[tilesetId.toString()] = encoded
                AsmTilesetGraphicsKind.AREA_METATILES -> project.customGfx.tileTables[tilesetId.toString()] = encoded
                AsmTilesetGraphicsKind.COMMON_TILES -> project.customGfx.creGfx = encoded
                AsmTilesetGraphicsKind.COMMON_METATILES -> project.customGfx.creTileTable = encoded
            }
            dirty = true
            refreshSavedTilesetGraphics(if (targetId == null) listOf(currentTilesetId, editorTilesetId) else listOf(tilesetId))
            return true
        }
        if (access is AsmTilesetGraphicsAccess.AsmOnly) {
            postStatus("Graphics edit blocked: ${access.reason}")
            return false
        }
        access as AsmTilesetGraphicsAccess.Editable
        val conflicts = targetId?.let { target ->
            access.affectedTilesetIds.filter { alias ->
                alias != target && when (kind) {
                    AsmTilesetGraphicsKind.AREA_TILES -> project.customGfx.varGfx.containsKey(alias.toString())
                    AsmTilesetGraphicsKind.AREA_METATILES -> project.customGfx.tileTables.containsKey(alias.toString())
                    else -> false
                }
            }
        }.orEmpty()
        if (conflicts.isNotEmpty()) {
            postStatus(
                "Graphics edit blocked: ${access.assetPath} is shared with tileset(s) ${conflicts.joinToString()} " +
                    "that still have project overrides. Reset or migrate those first.",
            )
            return false
        }
        return try {
            val saved = asmTilesetGraphicsBridge.save(
                projectFilePath,
                kind,
                targetId,
                rawData,
                access.sourceBytes,
            )
            when (kind) {
                AsmTilesetGraphicsKind.AREA_TILES -> project.customGfx.varGfx.remove(tilesetId.toString())
                AsmTilesetGraphicsKind.AREA_METATILES -> project.customGfx.tileTables.remove(tilesetId.toString())
                AsmTilesetGraphicsKind.COMMON_TILES -> project.customGfx.creGfx = null
                AsmTilesetGraphicsKind.COMMON_METATILES -> project.customGfx.creTileTable = null
            }
            refreshAsmTilesetGraphicsAccesses()
            dirty = true
            val aliases = saved.affectedTilesetIds.filterNot { it == tilesetId }
            postStatus(
                when {
                    targetId == null -> "Updated shared ASM data asset ${saved.assetPath}"
                    aliases.isEmpty() -> "Updated ASM data asset ${saved.assetPath}"
                    else -> "Updated shared ASM data asset ${saved.assetPath} (tilesets ${saved.affectedTilesetIds.joinToString()})"
                },
            )
            refreshSavedTilesetGraphics(saved.affectedTilesetIds)
            true
        } catch (relocation: AsmAssetRelocationRequiredException) {
            pendingTilesetAssetRelocation = TilesetAssetRelocationProposal.Graphics(
                projectFilePath = projectFilePath,
                assetPath = relocation.assetPath,
                requiredBytes = relocation.requiredBytes,
                inPlaceCapacity = relocation.inPlaceCapacity,
                affectedTilesetIds = access.affectedTilesetIds,
                sourceFileId = requireNotNull(access.relocation).sourceFileId,
                kind = kind,
                tilesetId = targetId,
                rawData = rawData.copyOf(),
                expectedSourceBytes = access.sourceBytes.copyOf(),
            )
            postStatus(
                "Graphics data needs ${relocation.requiredBytes} bytes; its native envelope has " +
                    "${relocation.inPlaceCapacity}. Choose whether to move it to project space.",
            )
            false
        } catch (problem: Exception) {
            postStatus("Graphics edit blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    internal fun dismissTilesetAssetRelocation() {
        pendingTilesetAssetRelocation = null
    }

    internal fun confirmTilesetAssetRelocation(): Boolean {
        val proposal = pendingTilesetAssetRelocation ?: return false
        pendingTilesetAssetRelocation = null
        if (proposal.projectFilePath != projectFilePath) {
            postStatus("Relocation cancelled: the project changed. Reopen the resource and try again.")
            return false
        }
        val unsavedSources = asmSourceWorkspace?.unsavedSourceFileIds.orEmpty()
        if (unsavedSources.isNotEmpty()) {
            postStatus(
                "Relocation cancelled: save or discard the open ASM draft${if (unsavedSources.size == 1) "" else "s"} first " +
                    "(${unsavedSources.sorted().joinToString()}).",
            )
            return false
        }
        return try {
            val affected = when (proposal) {
                is TilesetAssetRelocationProposal.Graphics -> {
                    val saved = asmTilesetGraphicsBridge.relocate(
                        projectFilePath = projectFilePath,
                        kind = proposal.kind,
                        tilesetId = proposal.tilesetId,
                        rawData = proposal.rawData,
                        expectedSourceBytes = proposal.expectedSourceBytes,
                    )
                    when (proposal.kind) {
                        AsmTilesetGraphicsKind.AREA_TILES -> proposal.tilesetId?.let {
                            project.customGfx.varGfx.remove(it.toString())
                        }
                        AsmTilesetGraphicsKind.AREA_METATILES -> proposal.tilesetId?.let {
                            project.customGfx.tileTables.remove(it.toString())
                        }
                        AsmTilesetGraphicsKind.COMMON_TILES -> project.customGfx.creGfx = null
                        AsmTilesetGraphicsKind.COMMON_METATILES -> project.customGfx.creTileTable = null
                    }
                    refreshAsmTilesetGraphicsAccesses()
                    saved.affectedTilesetIds
                }
                is TilesetAssetRelocationProposal.Palette -> {
                    val saved = asmTilesetPaletteBridge.relocate(
                        projectFilePath = projectFilePath,
                        tilesetId = proposal.tilesetId,
                        rawPalette = proposal.rawData,
                        expectedSourceBytes = proposal.expectedSourceBytes,
                    )
                    saved.affectedTilesetIds.forEach { project.customGfx.palettes.remove(it.toString()) }
                    refreshAsmTilesetPaletteAccesses()
                    paletteVersion++
                    saved.affectedTilesetIds
                }
                is TilesetAssetRelocationProposal.NativeSpriteGraphics -> {
                    val before = (asmNativeSpriteAccess(proposal.sourceKey) as? AsmNativeSpriteAssetAccess.Editable)
                        ?.snapshot() ?: error("Sprite source changed before relocation")
                    val saved = asmNativeSpriteAssetBridge.relocate(
                        projectFilePath = projectFilePath,
                        sourceKey = proposal.sourceKey,
                        rawData = proposal.rawData,
                        expectedSourceBytes = proposal.expectedSourceBytes,
                    )
                    recordNativeSpriteSourceUndo(
                        "Move native sprite pixels to project space",
                        NativeSpriteSourceUndo.Pixels(projectFilePath, before, saved.snapshot()),
                    )
                    retireNativeSpriteJson(proposal.sourceKey)
                    refreshAsmNativeSpriteAccesses()
                    spriteVersion++
                    editVersion++
                    emptyList()
                }
                is TilesetAssetRelocationProposal.CinematicMap -> {
                    val before = (asmCinematicMapAccess(proposal.sourceKey) as? AsmCinematicMapAssetAccess.Editable)
                        ?.snapshot() ?: error("Scene-map source changed before relocation")
                    val saved = asmCinematicMapAssetBridge.relocate(
                        projectFilePath = projectFilePath,
                        sourceKey = proposal.sourceKey,
                        rawData = proposal.rawData,
                        expectedSourceBytes = proposal.expectedSourceBytes,
                    )
                    recordNativeSpriteSourceUndo(
                        "Move cinematic map to project space",
                        NativeSpriteSourceUndo.CinematicMap(projectFilePath, before, saved.snapshot()),
                    )
                    refreshAsmCinematicMapAccesses()
                    spriteVersion++
                    editVersion++
                    emptyList()
                }
                is TilesetAssetRelocationProposal.TypewriterText -> {
                    val beforeAccess = asmTypewriterTextAccess(proposal.entry)
                    require(beforeAccess is AsmTypewriterTextAccess.Editable) {
                        "Typewriter source changed before relocation"
                    }
                    val before = beforeAccess.snapshot()
                    val saved = asmTypewriterTextBridge.relocate(
                        projectFilePath,
                        proposal.entry,
                        proposal.rawData,
                        proposal.expected,
                    )
                    project.textEdits.remove(proposal.entry.id)
                    recordNativeSpriteSourceUndo(
                        "Move ${proposal.entry.label} to checked bank-A6 space",
                        NativeSpriteSourceUndo.TypewriterText(projectFilePath, proposal.entry, before, saved.snapshot()),
                    )
                    refreshAsmTypewriterTextAccesses()
                    editVersion++
                    emptyList()
                }
            }
            dirty = true
            asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(proposal.sourceFileId))
            currentRomParser?.let { parser ->
                if (currentTilesetId in affected) reloadCurrentRoomTileGraphics(parser)
                if (editorTilesetId in affected) loadEditorTileset(editorTilesetId, parser)
            }
            postStatus(
                "Moved ${proposal.assetPath} to checked project space" +
                    if (affected.size > 1) " (shared by tilesets ${affected.joinToString()})" else "",
            )
            true
        } catch (problem: Exception) {
            postStatus("Relocation blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    private fun resetTilesetGraphicsOverride(
        kind: AsmTilesetGraphicsKind,
        tilesetId: Int = editorTilesetId,
    ): Boolean {
        val access = asmTilesetGraphicsAccess(kind, tilesetId)
        var restored = false
        if (access is AsmTilesetGraphicsAccess.Editable && access.modified) {
            if (access.managedSourceFileId?.let { asmSourceWorkspace?.hasUnsavedSourceChanges(it) } == true) {
                postStatus("Graphics restore blocked: save or discard the ASM declaration draft first.")
                return false
            }
            restored = try {
                val sourceId = tilesetId.takeIf {
                    kind == AsmTilesetGraphicsKind.AREA_TILES || kind == AsmTilesetGraphicsKind.AREA_METATILES
                }
                val result = asmTilesetGraphicsBridge.restore(
                    projectFilePath,
                    kind,
                    sourceId,
                    access.sourceBytes,
                )
                access.managedSourceFileId?.let { asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(it)) }
                refreshAsmTilesetGraphicsAccesses()
                postStatus("Restored ASM data asset ${result.assetPath}")
                true
            } catch (problem: Exception) {
                postStatus("Graphics edit blocked: ${problem.message ?: problem::class.simpleName}")
                return false
            }
        }
        val removed = when (kind) {
            AsmTilesetGraphicsKind.AREA_TILES -> project.customGfx.varGfx.remove(tilesetId.toString()) != null
            AsmTilesetGraphicsKind.AREA_METATILES -> project.customGfx.tileTables.remove(tilesetId.toString()) != null
            AsmTilesetGraphicsKind.COMMON_TILES -> (project.customGfx.creGfx != null).also { project.customGfx.creGfx = null }
            AsmTilesetGraphicsKind.COMMON_METATILES -> (project.customGfx.creTileTable != null).also { project.customGfx.creTileTable = null }
        }
        if (restored || removed) dirty = true
        return restored || removed
    }

    /**
     * Export an 8x8 tile sheet as a PNG file.
     * @param isCre true = CRE (common), false = URE (area-specific)
     */
    fun exportTileSheet(filePath: String, isCre: Boolean): Boolean {
        val tg = editorTileGraphics ?: return false
        val startTile = if (isCre) tg.getCreOffset() else 0
        val numTiles = if (isCre) tg.getCreTileCount() else tg.getVarTileCount()
        val result = tg.renderTileSheet(startTile, numTiles) ?: return false
        val (pixels, w, h) = result
        return writePng(filePath, pixels, w, h)
    }

    /** Export the palette as a PNG reference image. */
    fun exportPalette(filePath: String): Boolean {
        val tg = editorTileGraphics ?: return false
        val result = tg.renderPaletteImage(16) ?: return false
        val (pixels, w, h) = result
        return writePng(filePath, pixels, w, h)
    }

    /**
     * Import an edited tile sheet PNG and store in the project.
     * @param isCre true = CRE (common), false = URE (area-specific)
     */
    fun importTileSheet(filePath: String, isCre: Boolean): Boolean {
        val tg = editorTileGraphics ?: return false
        val file = java.io.File(filePath)
        val sourceBytes = try { file.readBytes() } catch (_: Exception) { return false }
        val img = try {
            javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(sourceBytes))
        } catch (_: Exception) { return false }
            ?: return false
        val w = img.width; val h = img.height
        val pixels = img.getRGB(0, 0, w, h, null, 0, w)

        val startTile = if (isCre) tg.getCreOffset() else 0
        val numTiles = if (isCre) tg.getCreTileCount() else tg.getVarTileCount()
        val raw4bpp = tg.importTileSheet(pixels, w, startTile, numTiles)

        val kind = if (isCre) AsmTilesetGraphicsKind.COMMON_TILES else AsmTilesetGraphicsKind.AREA_TILES
        if (!saveTilesetGraphicsOverride(kind, raw4bpp)) return false
        if (isCre) tg.applyCustomCreGfx(raw4bpp) else tg.applyCustomVarGfx(raw4bpp)
        val assetKey = if (isCre) "tileset:cre" else "tileset:ure:$editorTilesetId"
        runCatching { ProjectSourceImageArchive.store(projectFilePath, assetKey, file.name, sourceBytes) }
            .onSuccess { recordProjectSourceImage(assetKey, it) }
            .onFailure { postStatus("Tiles were imported, but their source image could not be archived: ${it.message}") }
        return true
    }

    /** Check whether custom graphics exist for the current tileset. */
    fun hasCustomVarGfx(): Boolean = project.customGfx.varGfx.containsKey(editorTilesetId.toString()) ||
        (asmTilesetGraphicsAccess(AsmTilesetGraphicsKind.AREA_TILES) as? AsmTilesetGraphicsAccess.Editable)?.modified == true
    fun hasCustomCreGfx(): Boolean = project.customGfx.creGfx != null ||
        (asmTilesetGraphicsAccess(AsmTilesetGraphicsKind.COMMON_TILES) as? AsmTilesetGraphicsAccess.Editable)?.modified == true
    fun hasCustomVarTileTable(): Boolean = project.customGfx.tileTables.containsKey(editorTilesetId.toString()) ||
        (asmTilesetGraphicsAccess(AsmTilesetGraphicsKind.AREA_METATILES) as? AsmTilesetGraphicsAccess.Editable)?.modified == true
    fun hasCustomCreTileTable(): Boolean = project.customGfx.creTileTable != null ||
        (asmTilesetGraphicsAccess(AsmTilesetGraphicsKind.COMMON_METATILES) as? AsmTilesetGraphicsAccess.Editable)?.modified == true

    fun saveCurrentMetatileTableOverride(): Boolean {
        val tg = editorTileGraphics ?: return false
        val selected = editorSelectedMetatile
        if (selected !in 0 until TileGraphics.METATILE_COUNT) return false
        if (!tg.isCreMetatileIndex(selected) && !tg.isVariableMetatileIndex(selected)) return false

        val raw = if (tg.isCreMetatileIndex(selected)) {
            tg.getRawCreTileTable() ?: return false
        } else {
            tg.getRawVarTileTable() ?: return false
        }
        val kind = if (tg.isCreMetatileIndex(selected)) {
            AsmTilesetGraphicsKind.COMMON_METATILES
        } else {
            AsmTilesetGraphicsKind.AREA_METATILES
        }
        return saveTilesetGraphicsOverride(kind, raw)
    }

    fun setCurrentMetatileWords(words: IntArray): Boolean {
        val tg = editorTileGraphics ?: return false
        val selected = editorSelectedMetatile
        if (!tg.isCreMetatileIndex(selected) && !tg.isVariableMetatileIndex(selected)) return false
        val kind = if (tg.isCreMetatileIndex(selected)) {
            AsmTilesetGraphicsKind.COMMON_METATILES
        } else {
            AsmTilesetGraphicsKind.AREA_METATILES
        }
        val status = tilesetGraphicsEditingStatus(kind)
        if (!status.editable) {
            postStatus("Metatile edit blocked: ${status.message ?: "Edit this resource in ASM."}")
            return false
        }
        val before = tg.getMetatileWords(selected) ?: return false
        if (!tg.setMetatileWords(selected, words)) return false
        if (saveCurrentMetatileTableOverride()) return true
        tg.setMetatileWords(selected, before)
        return false
    }

    /** A piece unused in the open grid can still be referenced by another area's table. */
    internal fun crePasteConflict(undo: Boolean = false, source: RomParser? = editorTilesetParser,
                                 slots: Set<Int> = BeamAmmoPatch.stationGraphicsSlots.toSet()): String? {
        if (!undo && BeamAmmoPatch.enabled(project.patches) != null) return "Beam Ammo uses the spare CRE graphics for refill stations."
        val parser = source ?: return "Reopen the tileset to check CRE graphics."
        val checked = mutableSetOf<Int>()
        for ((id, entry) in parser.graphicsCatalog.entries.withIndex()) {
            if (!entry.valid || id == TileGraphics.KRAID_TILESET || id in TileGraphics.MODE7_CERES_TILESETS) continue
            val override = project.customGfx.tileTables[id.toString()]
            val table = if (override != null) java.util.Base64.getDecoder().decode(override) else {
                when (val access = asmTilesetGraphicsAccess(AsmTilesetGraphicsKind.AREA_METATILES, id)) {
                    is AsmTilesetGraphicsAccess.AsmOnly -> return "SMEDIT can't verify the table for tileset $id."
                    is AsmTilesetGraphicsAccess.Editable -> access.rawData
                    null -> {
                        if (!checked.add(entry.tileTablePtr)) continue
                        parser.decompressLZ2(entry.tileTablePtr)
                    }
                }
            }
            if (table.size % 8 != 0 || usesCreSparePixels(table, slots)) return "Tileset $id needs the spare CRE graphics."
        }
        return null
    }

    private fun validateCrePaste(paste: MetatilePaste, undo: Boolean, graphics: TileGraphics) {
        val beam = BeamAmmoPatch.enabled(project.patches) != null
        if (!paste.linked) crePasteConflict(undo)?.let { error(it) }
        if (!undo) {
            creSlotProblem(graphics, paste.index, beam)?.let { error(it) }
            if (beam && paste.linked) {
                val words = paste.after.table.copyOfRange(paste.index * 8, paste.index * 8 + 8)
                require(!usesCreSparePixels(words)) { "Beam Ammo has taken over these pixels. Copy a different tile." }
            }
        }
        // A room pixel edit or an ASM reload may have changed the saved tiles since the offer.
        val current = TileGraphics(requireNotNull(editorTilesetParser))
        require(current.loadTileset(paste.tileset)) { "Reopen the tileset before pasting." }
        applyCustomGfxToTileGraphics(current, paste.tileset)
        val expected = if (undo) paste.after else paste.before
        require(current.getRawCreGfx().contentEquals(expected.graphics) &&
            current.getRawCreTileTable().contentEquals(expected.table)) { "CRE artwork changed. Reopen the tileset and try again." }
    }

    internal fun metatilePasteMatches(paste: MetatilePaste, undo: Boolean): Boolean {
        val graphics = editorTileGraphics ?: return false
        if (editorTilesetId != paste.tileset || graphics.isCreMetatileIndex(paste.index) != paste.common) return false
        val expected = if (undo) paste.after else paste.before
        val pixels = if (paste.common) graphics.getRawCreGfx() else graphics.getRawVarGfx()
        val table = if (paste.common) graphics.getRawCreTileTable() else graphics.getRawVarTileTable()
        return pixels.contentEquals(expected.graphics) && table.contentEquals(expected.table) &&
            project.getTileDefault(paste.tileset, paste.index) == expected.properties
    }

    private fun validateTileResources(
        resources: Map<AsmTilesetGraphicsKind, ByteArray>, tileset: Int, common: Boolean, parser: RomParser?,
        capacityHelp: String = "",
    ) {
        for ((kind, bytes) in resources) {
            when (val access = asmTilesetGraphicsAccess(kind, tileset)) {
                null -> if (common) {
                    val catalog = requireNotNull(parser).graphicsCatalog
                    val pixels = kind == AsmTilesetGraphicsKind.COMMON_TILES
                    val ptr = if (pixels) catalog.creGfxPtr else catalog.creTileTablePtr
                    val capacity = parser.decompressLZ2WithSize(ptr).second
                    val size = LZ5Compressor.compress(bytes).size
                    require(size <= capacity) {
                        "The CRE ${if (pixels) "graphics" else "table"} needs $size compressed bytes. Only $capacity fit.$capacityHelp"
                    }
                }
                is AsmTilesetGraphicsAccess.AsmOnly -> error(access.reason)
                is AsmTilesetGraphicsAccess.Editable -> {
                    val conflicts = access.affectedTilesetIds.filter { alias -> !common && alias != tileset &&
                        (if (kind == AsmTilesetGraphicsKind.AREA_TILES) project.customGfx.varGfx else project.customGfx.tileTables).containsKey(alias.toString()) }
                    require(conflicts.isEmpty()) { "The shared asset has conflicting tileset overrides: ${conflicts.joinToString()}." }
                    asmTilesetGraphicsBridge.validateWrite(access, bytes)
                }
            }
        }
    }

    private fun switchEditorGraphics(plan: SwitchPlacement, id: Int) = editorTileGraphics?.takeIf {
        if (plan.storage.common) it.getCreTileCount() > 0 else editorTilesetId == id
    }

    internal fun validateSwitchResources(placement: SwitchPlacement) {
        val storage = placement.storage
        for ((id, change) in placement.resources) {
            switchEditorGraphics(placement, id)?.let { open ->
                val current = open.snapshot(storage.common, null)
                require(current.graphics.contentEquals(change.before.graphics) &&
                    current.table.contentEquals(change.before.table)) {
                    "Artwork differs in Tiles. Finish pixel edits or reload that tileset before installing artwork."
                }
            }
            if (placement.reuse) continue
            val resources = mapOf(storage.pixels to change.after.graphics, storage.table to change.after.table)
            if (!storage.common) for (kind in resources.keys) {
                val status = tilesetGraphicsEditingStatus(kind, id)
                require(status.affectedTilesetIds.none { it != id }) {
                    "This ASM asset is shared with other tilesets. Use Shared CRE or separate the area assets."
                }
            }
            validateTileResources(resources, id, storage.common, currentRomParser)
        }
    }

    /** Artwork becomes a shared project asset when the switch is placed. Room undo retains that asset. */
    internal fun placeTemplateSwitch(draft: RomParser.PlmEntry, plan: SwitchPlacement) {
        require(ShotSwitch.isSwitch(draft.id) && draft !in workingPlms && currentTilesetId == plan.tileset &&
            ShotSwitch.art(draft.id) == plan.artIds.first() && draft.switchOptions.pressedArt == plan.artIds.getOrNull(1)) {
            "Switch artwork changed. Choose the template again."
        }
        val scope = plmPlacementScope(draft.id, draft.x, draft.y, null)
        require(validatePlmPlacement(draft.id, draft.x, draft.y, draft.param, scope, switchOptions = draft.switchOptions)) { statusMessage }
        val fresh = switchTemplateSpaces(scope).forPlan(plan).plan(plan.template, plan.destinations)
        require(fresh.reuse == plan.reuse && fresh.packedTile == plan.packedTile &&
            fresh.resources.keys == plan.resources.keys && fresh.resources.all { (id, change) ->
                change.matches(plan.resources.getValue(id))
            }) { "Switch artwork or room states changed. Choose the template again." }
        fun place() {
            addPlm(draft.id, draft.x, draft.y, draft.param, switchOptions = draft.switchOptions)
            check(draft in workingPlms) { statusMessage }
        }
        validateSwitchResources(fresh)
        if (plan.reuse) return place()
        val storage = fresh.storage
        val gfx = project.customGfx
        val oldCreGfx = gfx.creGfx
        val oldCreTable = gfx.creTileTable
        val oldGfx = gfx.varGfx.toMap()
        val oldTables = gfx.tileTables.toMap()
        val wasDirty = dirty
        val rollback = mutableListOf<() -> Boolean>()
        fun write(kind: AsmTilesetGraphicsKind, id: Int, after: ByteArray, before: ByteArray) {
            check(saveTilesetGraphicsOverride(kind, after, id)) { statusMessage }
            rollback += { saveTilesetGraphicsOverride(kind, before, id) }
        }
        try {
            for ((id, change) in fresh.resources) {
                write(storage.pixels, id, change.after.graphics, change.before.graphics)
                write(storage.table, id, change.after.table, change.before.table)
            }
            place()
        } catch (problem: Exception) {
            val restored = rollback.asReversed().map { it() }.all { it }
            gfx.creGfx = oldCreGfx
            gfx.creTileTable = oldCreTable
            gfx.varGfx.apply { clear(); putAll(oldGfx) }
            gfx.tileTables.apply { clear(); putAll(oldTables) }
            dirty = wasDirty
            currentRomParser?.let(::reloadCurrentRoomTileGraphics)
            check(restored) { "Could not restore switch assets after a failed edit. Review graphics before saving." }
            throw problem
        }
        val type = ShotSwitch.blockWord(draft.id) ushr 12
        for ((id, change) in fresh.resources) {
            switchEditorGraphics(fresh, id)?.let { change.after.install(it, storage.common) }
            setTileDefault(id, plan.destinations.first(), type, 0)
            plan.destinations.getOrNull(1)?.let { setTileDefault(id, it, if (draft.switchOptions.halfHeight) 1 else type, 0) }
        }
    }

    /** Graphics, composition and painting defaults are validated together; a failed write keeps the old tile. */
    internal fun applyMetatilePaste(paste: MetatilePaste, undo: Boolean = false): Boolean {
        if (!metatilePasteMatches(paste, undo)) { postStatus("The tileset changed. Copy and paste the tile again."); return false }
        val graphics = requireNotNull(editorTileGraphics)
        val expected = if (undo) paste.after else paste.before
        val replacement = if (undo) paste.before else paste.after
        val pixels = if (paste.common) AsmTilesetGraphicsKind.COMMON_TILES else AsmTilesetGraphicsKind.AREA_TILES
        val table = if (paste.common) AsmTilesetGraphicsKind.COMMON_METATILES else AsmTilesetGraphicsKind.AREA_METATILES
        val resources = buildMap {
            if (!paste.linked) put(pixels, replacement.graphics)
            put(table, replacement.table)
        }
        try {
            if (paste.common) validateCrePaste(paste, undo, graphics)
            validateTileResources(resources, paste.tileset, paste.common, editorTilesetParser, " Paste into an area tile instead.")
        } catch (problem: Exception) { postStatus("Paste blocked: ${problem.message}"); return false }
        val key = paste.tileset.toString()
        val gfx = project.customGfx
        val oldGfx = if (paste.common) gfx.creGfx else gfx.varGfx[key]
        val oldTable = if (paste.common) gfx.creTileTable else gfx.tileTables[key]
        val wasDirty = dirty
        if (!paste.linked && !saveTilesetGraphicsOverride(pixels, replacement.graphics, paste.tileset)) return false
        if (!saveTilesetGraphicsOverride(table, replacement.table, paste.tileset)) {
            if (!paste.linked) saveTilesetGraphicsOverride(pixels, expected.graphics, paste.tileset)
            if (paste.common) {
                gfx.creGfx = oldGfx
                gfx.creTileTable = oldTable
            } else {
                if (oldGfx == null) gfx.varGfx.remove(key) else gfx.varGfx[key] = oldGfx
                if (oldTable == null) gfx.tileTables.remove(key) else gfx.tileTables[key] = oldTable
            }
            dirty = wasDirty
            currentRomParser?.let(::reloadCurrentRoomTileGraphics)
            return false
        }
        // Undoing the first paste should leave no spurious full-size CRE overrides.
        if (undo && paste.createdCreGraphics) gfx.creGfx = null
        if (undo && paste.createdCreTable) gfx.creTileTable = null
        replacement.install(graphics, paste.common)
        replacement.properties?.let { setTileDefault(paste.tileset, paste.index, it.blockType, it.bts) }
            ?: clearTileDefault(paste.tileset, paste.index)
        paletteVersion++
        editVersion++
        currentRomParser?.let(::reloadCurrentRoomTileGraphics)
        return true
    }

    // ── Enemy / Boss sprite graphics ──────────────────────────────────────────

    fun loadEnemyTileData(romParser: RomParser, speciesId: Int) = enemySprite.loadEnemyTileData(romParser, speciesId)
    fun applyEnemyTileSheetEdits(romParser: RomParser, speciesId: Int, pixels: IntArray, w: Int, h: Int) = enemySprite.applyEnemyTileSheetEdits(romParser, speciesId, pixels, w, h)
    fun hasCustomEnemyTiles(speciesId: Int) = enemySprite.hasCustomEnemyTiles(speciesId)
    fun resetEnemyTiles(speciesId: Int) = enemySprite.resetEnemyTiles(speciesId)
    fun loadEnemyPalette(romParser: RomParser, speciesId: Int) = enemySprite.loadEnemyPalette(romParser, speciesId)
    fun applyEnemyPalette(romParser: RomParser, speciesId: Int, palette: IntArray) =
        enemySprite.applyEnemyPalette(romParser, speciesId, palette)
    fun hasCustomEnemyPalette(romParser: RomParser, speciesId: Int) =
        enemySprite.hasCustomEnemyPalette(romParser, speciesId)
    fun resetEnemyPalette(romParser: RomParser, speciesId: Int) =
        enemySprite.resetEnemyPalette(romParser, speciesId)

    // ── Phantoon sprite delegates ─────────────────────────────────────────

    fun getPhantoonSpritemap(romParser: RomParser) = phantoonSprite.getSpritemap(romParser)
    fun renderPhantoonComponent(
        romParser: RomParser,
        def: com.supermetroid.editor.rom.PhantoonSpritemap.ComponentDef,
        paletteStage: com.supermetroid.editor.rom.PhantoonSpritemap.PaletteStageDef =
            com.supermetroid.editor.rom.PhantoonSpritemap.PALETTE_STAGES.last(),
    ) = phantoonSprite.renderComponent(romParser, def, paletteStage)
    fun renderPhantoonFullBody(
        romParser: RomParser,
        paletteStage: com.supermetroid.editor.rom.PhantoonSpritemap.PaletteStageDef =
            com.supermetroid.editor.rom.PhantoonSpritemap.PALETTE_STAGES.last(),
        eyeball: com.supermetroid.editor.rom.PhantoonSpritemap.ComponentDef? = null,
    ) = phantoonSprite.renderFullBody(romParser, paletteStage, eyeball)
    fun renderPhantoonAnimation(
        romParser: RomParser,
        def: com.supermetroid.editor.rom.PhantoonSpritemap.AnimationDef,
        paletteStage: com.supermetroid.editor.rom.PhantoonSpritemap.PaletteStageDef =
            com.supermetroid.editor.rom.PhantoonSpritemap.PALETTE_STAGES.last(),
    ) = phantoonSprite.renderAnimation(romParser, def, paletteStage)
    fun applyPhantoonComponentEdits(romParser: RomParser, sprite: com.supermetroid.editor.rom.PhantoonSpritemap.AssembledSprite, editedPixels: IntArray) = phantoonSprite.applyComponentEdits(romParser, sprite, editedPixels)
    fun getPhantoonPalette(romParser: RomParser) = phantoonSprite.getPalette(romParser)
    fun hasCustomPhantoonComponents() = phantoonSprite.hasCustomComponents()
    fun hasCustomPhantoonTileSheet() = phantoonSprite.hasCustomTileSheet()
    fun resetPhantoonTileSheet() = phantoonSprite.resetTileSheet()

    // ── Draygon sprite delegates ──────────────────────────────────────────

    fun renderDraygonComposition(
        romParser: RomParser,
        def: com.supermetroid.editor.rom.DraygonSpritemap.CompositionDef,
        palette: com.supermetroid.editor.rom.DraygonSpritemap.PaletteStageDef,
        paletteMode: com.supermetroid.editor.rom.DraygonSpritemap.PreviewPaletteMode =
            com.supermetroid.editor.rom.DraygonSpritemap.PreviewPaletteMode.RUNTIME,
    ) = draygonSprite.renderComposition(romParser, def, palette, paletteMode)
    fun renderDraygonComponent(
        romParser: RomParser,
        def: com.supermetroid.editor.rom.DraygonSpritemap.ComponentDef,
        side: com.supermetroid.editor.rom.DraygonSpritemap.Side,
        palette: com.supermetroid.editor.rom.DraygonSpritemap.PaletteStageDef,
        paletteMode: com.supermetroid.editor.rom.DraygonSpritemap.PreviewPaletteMode =
            com.supermetroid.editor.rom.DraygonSpritemap.PreviewPaletteMode.RUNTIME,
    ) = draygonSprite.renderComponent(romParser, def, side, palette, paletteMode)
    fun renderDraygonAnimation(
        romParser: RomParser,
        def: com.supermetroid.editor.rom.DraygonSpritemap.AnimationDef,
        palette: com.supermetroid.editor.rom.DraygonSpritemap.PaletteStageDef,
        paletteMode: com.supermetroid.editor.rom.DraygonSpritemap.PreviewPaletteMode =
            com.supermetroid.editor.rom.DraygonSpritemap.PreviewPaletteMode.RUNTIME,
    ) = draygonSprite.renderAnimation(romParser, def, palette, paletteMode)
    fun loadDraygonObjSheet(romParser: RomParser) = draygonSprite.loadObjSheet(romParser)
    fun renderEditedDraygonObjCompositions(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: com.supermetroid.editor.rom.DraygonSpritemap.PaletteStageDef,
        paletteMode: com.supermetroid.editor.rom.DraygonSpritemap.PreviewPaletteMode =
            com.supermetroid.editor.rom.DraygonSpritemap.PreviewPaletteMode.RUNTIME,
    ) = draygonSprite.renderEditedObjCompositions(romParser, pixels, width, height, palette, paletteMode)
    fun applyDraygonObjSheetEdits(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        val colors = draygonSprite.getPalette(
            romParser,
            com.supermetroid.editor.rom.DraygonSpritemap.PALETTE_STAGES.first(),
        ) ?: return
        enemySprite.applyEnemyTileSheetEdits(
            romParser,
            com.supermetroid.editor.rom.DraygonSpritemap.BODY_SPECIES_ID,
            pixels,
            width,
            height,
            paletteOverride = colors,
        )
        draygonSprite.invalidate()
    }
    fun hasCustomDraygonObjSheet() =
        enemySprite.hasCustomEnemyTiles(com.supermetroid.editor.rom.DraygonSpritemap.BODY_SPECIES_ID)
    fun resetDraygonObjSheet() {
        enemySprite.resetEnemyTiles(com.supermetroid.editor.rom.DraygonSpritemap.BODY_SPECIES_ID)
        draygonSprite.invalidate()
    }

    // ── Crocomire sprite delegates ───────────────────────────────────────

    fun renderCrocomireComposition(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.CrocomireSpritemap.CompositionDef,
    ) = crocomireSprite.renderComposition(romParser, definition)
    fun renderCrocomireComponent(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.CrocomireSpritemap.ComponentDef,
    ) = crocomireSprite.renderComponent(romParser, definition)
    fun renderCrocomireAnimation(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.CrocomireSpritemap.InstructionListDef,
    ) = crocomireSprite.renderAnimation(romParser, definition)
    fun loadCrocomireSource(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.CrocomireSpritemap.PixelSourceDef,
    ) = crocomireSprite.loadSourceSheet(romParser, definition)
    fun renderEditedCrocomireCompositions(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
    ) = crocomireSprite.renderEditedCompositions(romParser, pixels, width, height)
    fun applyCrocomireObjSheetEdits(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        val colors = crocomireSprite.getEditingPalette(romParser) ?: return
        enemySprite.applyEnemyTileSheetEdits(
            romParser,
            com.supermetroid.editor.rom.CrocomireSpritemap.SPECIES_ID,
            pixels,
            width,
            height,
            paletteOverride = colors,
        )
        crocomireSprite.invalidate()
    }
    fun hasCustomCrocomireObjSheet() =
        enemySprite.hasCustomEnemyTiles(com.supermetroid.editor.rom.CrocomireSpritemap.SPECIES_ID)
    fun resetCrocomireObjSheet() {
        enemySprite.resetEnemyTiles(com.supermetroid.editor.rom.CrocomireSpritemap.SPECIES_ID)
        crocomireSprite.invalidate()
    }

    // ── Spore Spawn sprite delegates ────────────────────────────────────

    fun renderSporeSpawnComposition(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.SporeSpawnSpritemap.CompositionDef,
        palette: com.supermetroid.editor.rom.SporeSpawnSpritemap.PaletteStageDef,
    ) = sporeSpawnSprite.renderComposition(romParser, definition, palette)
    fun renderSporeSpawnComponent(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.SporeSpawnSpritemap.ComponentDef,
        palette: com.supermetroid.editor.rom.SporeSpawnSpritemap.PaletteStageDef,
    ) = sporeSpawnSprite.renderComponent(romParser, definition, palette)
    fun renderSporeSpawnAnimation(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.SporeSpawnSpritemap.InstructionListDef,
        palette: com.supermetroid.editor.rom.SporeSpawnSpritemap.PaletteStageDef,
    ) = sporeSpawnSprite.renderAnimation(romParser, definition, palette)
    fun renderSporeSpawnSpawnerAnimation(
        romParser: RomParser,
        palette: com.supermetroid.editor.rom.SporeSpawnSpritemap.PaletteStageDef,
    ) = sporeSpawnSprite.renderSpawnerAnimation(romParser, palette)
    fun renderSporeSpawnSporeAnimation(romParser: RomParser) =
        sporeSpawnSprite.renderSporeAnimation(romParser)
    fun loadSporeSpawnSource(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.SporeSpawnSpritemap.PixelSourceDef,
        palette: com.supermetroid.editor.rom.SporeSpawnSpritemap.PaletteStageDef,
    ) = sporeSpawnSprite.loadSourceSheet(romParser, definition, palette)
    fun renderEditedSporeSpawnCompositions(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: com.supermetroid.editor.rom.SporeSpawnSpritemap.PaletteStageDef,
    ) = sporeSpawnSprite.renderEditedCompositions(romParser, pixels, width, height, palette)
    fun applySporeSpawnObjSheetEdits(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: com.supermetroid.editor.rom.SporeSpawnSpritemap.PaletteStageDef,
    ) {
        val colors = sporeSpawnSprite.getEditingPalette(romParser, palette) ?: return
        enemySprite.applyEnemyTileSheetEdits(
            romParser,
            com.supermetroid.editor.rom.SporeSpawnSpritemap.SPECIES_ID,
            pixels,
            width,
            height,
            paletteOverride = colors,
        )
        sporeSpawnSprite.invalidate()
    }
    fun hasCustomSporeSpawnObjSheet() =
        enemySprite.hasCustomEnemyTiles(com.supermetroid.editor.rom.SporeSpawnSpritemap.SPECIES_ID)
    fun resetSporeSpawnObjSheet() {
        enemySprite.resetEnemyTiles(com.supermetroid.editor.rom.SporeSpawnSpritemap.SPECIES_ID)
        sporeSpawnSprite.invalidate()
    }

    // ── Metroid sprite delegates ───────────────────────────────────────

    fun renderMetroidComposition(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.MetroidSpritemap.CompositionDef,
    ) = metroidSprite.renderComposition(romParser, definition)
    fun renderMetroidComponent(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.MetroidSpritemap.ComponentDef,
    ) = metroidSprite.renderComponent(romParser, definition)
    fun renderMetroidAnimation(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.MetroidSpritemap.AnimationDef,
    ) = metroidSprite.renderAnimation(romParser, definition)
    fun loadMetroidSource(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.MetroidSpritemap.PixelSourceDef,
    ) = metroidSprite.loadSourceSheet(romParser, definition)
    fun renderEditedMetroidCompositions(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
    ) = metroidSprite.renderEditedCompositions(romParser, pixels, width, height)
    fun applyMetroidObjSheetEdits(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        val colors = metroidSprite.getEditingPalette(romParser) ?: return
        enemySprite.applyEnemyTileSheetEdits(
            romParser,
            com.supermetroid.editor.rom.MetroidSpritemap.SPECIES_ID,
            pixels,
            width,
            height,
            paletteOverride = colors,
        )
        metroidSprite.invalidate()
    }
    fun hasCustomMetroidObjSheet() =
        enemySprite.hasCustomEnemyTiles(com.supermetroid.editor.rom.MetroidSpritemap.SPECIES_ID)
    fun resetMetroidObjSheet() {
        enemySprite.resetEnemyTiles(com.supermetroid.editor.rom.MetroidSpritemap.SPECIES_ID)
        metroidSprite.invalidate()
    }

    // ── Botwoon sprite delegates ────────────────────────────────────────

    fun renderBotwoonComposition(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.BotwoonSpritemap.CompositionDef,
        palette: com.supermetroid.editor.rom.BotwoonSpritemap.PaletteStageDef,
        mouthOpen: Boolean,
    ) = botwoonSprite.renderComposition(romParser, definition, palette, mouthOpen)
    fun renderBotwoonComponent(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.BotwoonSpritemap.ComponentDef,
        palette: com.supermetroid.editor.rom.BotwoonSpritemap.PaletteStageDef,
    ) = botwoonSprite.renderComponent(romParser, definition, palette)
    fun renderBotwoonSwimAnimation(
        romParser: RomParser,
        direction: com.supermetroid.editor.rom.BotwoonSpritemap.DirectionDef,
        palette: com.supermetroid.editor.rom.BotwoonSpritemap.PaletteStageDef,
    ) = botwoonSprite.renderSwimAnimation(romParser, direction, palette)
    fun renderBotwoonSpitAnimation(
        romParser: RomParser,
        direction: com.supermetroid.editor.rom.BotwoonSpritemap.DirectionDef,
        palette: com.supermetroid.editor.rom.BotwoonSpritemap.PaletteStageDef,
    ) = botwoonSprite.renderSpitAnimation(romParser, direction, palette)
    fun renderBotwoonSpitProjectileAnimation(
        romParser: RomParser,
        palette: com.supermetroid.editor.rom.BotwoonSpritemap.PaletteStageDef,
    ) = botwoonSprite.renderSpitProjectileAnimation(romParser, palette)
    fun loadBotwoonSource(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.BotwoonSpritemap.PixelSourceDef,
        palette: com.supermetroid.editor.rom.BotwoonSpritemap.PaletteStageDef,
    ) = botwoonSprite.loadSourceSheet(romParser, definition, palette)
    fun renderEditedBotwoonCompositions(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: com.supermetroid.editor.rom.BotwoonSpritemap.PaletteStageDef,
    ) = botwoonSprite.renderEditedCompositions(romParser, pixels, width, height, palette)
    fun applyBotwoonObjSheetEdits(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: com.supermetroid.editor.rom.BotwoonSpritemap.PaletteStageDef,
    ) {
        val colors = botwoonSprite.getEditingPalette(romParser, palette) ?: return
        enemySprite.applyEnemyTileSheetEdits(
            romParser,
            com.supermetroid.editor.rom.BotwoonSpritemap.SPECIES_ID,
            pixels,
            width,
            height,
            paletteOverride = colors,
        )
        botwoonSprite.invalidate()
    }
    fun hasCustomBotwoonObjSheet() =
        enemySprite.hasCustomEnemyTiles(com.supermetroid.editor.rom.BotwoonSpritemap.SPECIES_ID)
    fun resetBotwoonObjSheet() {
        enemySprite.resetEnemyTiles(com.supermetroid.editor.rom.BotwoonSpritemap.SPECIES_ID)
        botwoonSprite.invalidate()
    }

    // ── Torizo sprite delegates ────────────────────────────────────────

    fun renderTorizoComposition(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.TorizoSpritemap.CompositionDef,
        palette: com.supermetroid.editor.rom.TorizoSpritemap.PaletteStageDef,
    ) = torizoSprite.renderComposition(romParser, definition, palette)
    fun renderTorizoComponent(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.TorizoSpritemap.ComponentDef,
        palette: com.supermetroid.editor.rom.TorizoSpritemap.PaletteStageDef,
    ) = torizoSprite.renderComponent(romParser, definition, palette)
    fun renderTorizoAnimation(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.TorizoSpritemap.AnimationDef,
        palette: com.supermetroid.editor.rom.TorizoSpritemap.PaletteStageDef,
    ) = torizoSprite.renderAnimation(romParser, definition, palette)
    fun renderTorizoProjectileAnimation(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.TorizoSpritemap.ProjectileAnimationDef,
        palette: com.supermetroid.editor.rom.TorizoSpritemap.PaletteStageDef,
    ) = torizoSprite.renderProjectileAnimation(romParser, definition, palette)
    fun loadTorizoSource(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.TorizoSpritemap.PixelSourceDef,
        palette: com.supermetroid.editor.rom.TorizoSpritemap.PaletteStageDef,
    ) = torizoSprite.loadSourceSheet(romParser, definition, palette)
    fun renderEditedTorizoCompositions(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: com.supermetroid.editor.rom.TorizoSpritemap.PaletteStageDef,
    ) = torizoSprite.renderEditedCompositions(romParser, pixels, width, height, palette)
    fun applyTorizoObjSheetEdits(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: com.supermetroid.editor.rom.TorizoSpritemap.PaletteStageDef,
    ) {
        val colors = torizoSprite.getEditingPalette(romParser, palette) ?: return
        enemySprite.applyEnemyTileSheetEdits(
            romParser,
            com.supermetroid.editor.rom.TorizoSpritemap.BOMB_SPECIES_ID,
            pixels,
            width,
            height,
            paletteOverride = colors,
        )
        torizoSprite.invalidate()
    }
    fun hasCustomTorizoObjSheet() =
        enemySprite.hasCustomEnemyTiles(com.supermetroid.editor.rom.TorizoSpritemap.BOMB_SPECIES_ID)
    fun resetTorizoObjSheet() {
        enemySprite.resetEnemyTiles(com.supermetroid.editor.rom.TorizoSpritemap.BOMB_SPECIES_ID)
        torizoSprite.invalidate()
    }

    // ── Mother Brain sprite delegates ──────────────────────────────────

    fun renderMotherBrainComposition(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.MotherBrainSpritemap.CompositionDef,
        palette: com.supermetroid.editor.rom.MotherBrainSpritemap.PaletteStageDef,
    ) = motherBrainSprite.renderComposition(romParser, definition, palette)
    fun renderMotherBrainAnimation(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.MotherBrainSpritemap.AnimationDef,
        palette: com.supermetroid.editor.rom.MotherBrainSpritemap.PaletteStageDef,
    ) = motherBrainSprite.renderAnimation(romParser, definition, palette)
    fun renderMotherBrainHead(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.MotherBrainSpritemap.HeadDef,
        palette: com.supermetroid.editor.rom.MotherBrainSpritemap.PaletteStageDef,
    ) = motherBrainSprite.renderHead(romParser, definition, palette)
    fun renderMotherBrainBody(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.MotherBrainSpritemap.BodyDef,
        palette: com.supermetroid.editor.rom.MotherBrainSpritemap.PaletteStageDef,
    ) = motherBrainSprite.renderBody(romParser, definition, palette)
    fun renderMotherBrainNeck(
        romParser: RomParser,
        palette: com.supermetroid.editor.rom.MotherBrainSpritemap.PaletteStageDef,
    ) = motherBrainSprite.renderNeck(romParser, palette)
    fun loadMotherBrainHeadSource(romParser: RomParser) = motherBrainSprite.loadHeadSourceSheet(romParser)
    fun loadMotherBrainBodySource(romParser: RomParser) = motherBrainSprite.loadBodySourceSheet(romParser)
    fun renderEditedMotherBrainHeadCompositions(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: com.supermetroid.editor.rom.MotherBrainSpritemap.PaletteStageDef,
    ) = motherBrainSprite.renderEditedHeadCompositions(romParser, pixels, width, height, palette)
    fun applyMotherBrainHeadSourceEdits(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        val palette = motherBrainSprite.getSpritemap(romParser)?.readPalette() ?: return
        enemySprite.applyEnemyTileSheetEdits(
            romParser,
            com.supermetroid.editor.rom.MotherBrainSpritemap.HEAD_SPECIES_ID,
            pixels,
            width,
            height,
            paletteOverride = palette,
        )
        motherBrainSprite.invalidate()
    }
    fun hasCustomMotherBrainHeadSource() =
        enemySprite.hasCustomEnemyTiles(com.supermetroid.editor.rom.MotherBrainSpritemap.HEAD_SPECIES_ID)
    fun resetMotherBrainHeadSource() {
        enemySprite.resetEnemyTiles(com.supermetroid.editor.rom.MotherBrainSpritemap.HEAD_SPECIES_ID)
        motherBrainSprite.invalidate()
    }

    // ── Ridley sprite delegates ─────────────────────────────────────────

    fun renderRidleyComposition(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.RidleySpritemap.CompositionDef,
        palette: com.supermetroid.editor.rom.RidleySpritemap.PaletteStageDef,
    ) = ridleySprite.renderComposition(romParser, definition, palette)
    fun renderRidleyAnimation(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.RidleySpritemap.AnimationDef,
        palette: com.supermetroid.editor.rom.RidleySpritemap.PaletteStageDef,
    ) = ridleySprite.renderAnimation(romParser, definition, palette)
    fun renderRidleyBody(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.RidleySpritemap.BodyDef,
        palette: com.supermetroid.editor.rom.RidleySpritemap.PaletteStageDef,
    ) = ridleySprite.renderBody(romParser, definition, palette)
    fun renderRidleyWing(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.RidleySpritemap.WingDef,
        palette: com.supermetroid.editor.rom.RidleySpritemap.PaletteStageDef,
    ) = ridleySprite.renderWing(romParser, definition, palette)
    fun renderRidleyTail(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.RidleySpritemap.OamComponentDef,
        palette: com.supermetroid.editor.rom.RidleySpritemap.PaletteStageDef,
    ) = ridleySprite.renderTail(romParser, definition, palette)
    fun loadRidleyBaseSource(romParser: RomParser) = ridleySprite.loadBaseSource(romParser)
    fun loadRidleyRuntimeSource(
        romParser: RomParser,
        definition: com.supermetroid.editor.rom.RidleySpritemap.RuntimeSourceDef,
    ) = ridleySprite.loadRuntimeSource(romParser, definition)
    fun renderEditedRidleyCompositions(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
        palette: com.supermetroid.editor.rom.RidleySpritemap.PaletteStageDef,
    ) = ridleySprite.renderEditedCompositions(romParser, pixels, width, height, palette)
    fun applyRidleySourceEdits(
        romParser: RomParser,
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        val palette = ridleySprite.getSpritemap(romParser)?.readPalette() ?: return
        enemySprite.applyEnemyTileSheetEdits(
            romParser,
            com.supermetroid.editor.rom.RidleySpritemap.RIDLEY_SPECIES_ID,
            pixels,
            width,
            height,
            paletteOverride = palette,
        )
        ridleySprite.invalidate()
    }
    fun hasCustomRidleySource() =
        enemySprite.hasCustomEnemyTiles(com.supermetroid.editor.rom.RidleySpritemap.RIDLEY_SPECIES_ID)
    fun resetRidleySource() {
        enemySprite.resetEnemyTiles(com.supermetroid.editor.rom.RidleySpritemap.RIDLEY_SPECIES_ID)
        ridleySprite.invalidate()
    }

    // ── Kraid sprite delegates ────────────────────────────────────────────

    fun getKraidSpritemap(romParser: RomParser) = kraidSprite.getSpritemap(romParser)
    fun renderKraidFullBody(
        romParser: RomParser,
        head: com.supermetroid.editor.rom.KraidSpritemap.HeadTilemapDef =
            com.supermetroid.editor.rom.KraidSpritemap.HEAD_TILEMAPS.first(),
        paletteStage: com.supermetroid.editor.rom.KraidSpritemap.PaletteStageDef =
            com.supermetroid.editor.rom.KraidSpritemap.PALETTE_STAGES.first { it.key == "health-8" },
        paletteMode: com.supermetroid.editor.rom.KraidSpritemap.PreviewPaletteMode =
            com.supermetroid.editor.rom.KraidSpritemap.PreviewPaletteMode.RUNTIME,
    ) = kraidSprite.renderFullBody(romParser, head, paletteStage, paletteMode)
    fun renderKraidFullBodyAnimation(
        romParser: RomParser,
        def: com.supermetroid.editor.rom.KraidSpritemap.HeadSequenceDef,
        paletteStage: com.supermetroid.editor.rom.KraidSpritemap.PaletteStageDef,
        paletteMode: com.supermetroid.editor.rom.KraidSpritemap.PreviewPaletteMode =
            com.supermetroid.editor.rom.KraidSpritemap.PreviewPaletteMode.RUNTIME,
    ) = kraidSprite.renderFullBodyAnimation(romParser, def, paletteStage, paletteMode)
    fun renderKraidOamAnimation(
        romParser: RomParser,
        def: com.supermetroid.editor.rom.KraidSpritemap.OamSequenceDef,
        paletteStage: com.supermetroid.editor.rom.KraidSpritemap.PaletteStageDef,
        paletteMode: com.supermetroid.editor.rom.KraidSpritemap.PreviewPaletteMode =
            com.supermetroid.editor.rom.KraidSpritemap.PreviewPaletteMode.RUNTIME,
    ): com.supermetroid.editor.rom.SpriteAnimation? {
        val tileData = loadEnemyTileData(romParser, def.speciesId) ?: return null
        return kraidSprite.renderOamAnimation(romParser, def, tileData, paletteStage, paletteMode)
    }
    fun renderKraidHeadTilemap(romParser: RomParser, def: com.supermetroid.editor.rom.KraidSpritemap.HeadTilemapDef) = kraidSprite.renderHeadTilemap(romParser, def)
    fun applyKraidHeadEdits(romParser: RomParser, sprite: com.supermetroid.editor.rom.KraidSpritemap.AssembledSprite, editedPixels: IntArray) = kraidSprite.applyHeadEdits(romParser, sprite, editedPixels)
    fun getKraidPalette(romParser: RomParser) = kraidSprite.getPalette(romParser)
    fun hasCustomKraidComponents() = kraidSprite.hasCustomComponents()
    fun hasCustomKraidTileSheet() = kraidSprite.hasCustomTileSheet()
    fun resetKraidTileSheet() = kraidSprite.resetTileSheet()


    fun selectEditorMetatile(index: Int) {
        editorSelectedMetatile = index
        warnForTerrainTile(index, editorTileGraphics)
    }

    private fun warnForTerrainTile(index: Int, graphics: TileGraphics?) {
        if (graphics == null) return
        if (graphics.usesRuntimeItemSlots() && com.supermetroid.editor.rom.RoomTerrainDiagnostics.isRuntimeItemMetatile(index)) {
            postStatus("Warning: tile #$index is a runtime item graphics slot. Pickups can turn it into an item icon; " +
                "choose a terrain tile, or #255 for empty air.")
        } else if (index in 0 until graphics.definedMetatileCount() && graphics.isPlaceholderMetatile(index)) {
            postStatus("Warning: tile #$index uses placeholder X artwork that is visible in-game, even with Air collision. " +
                "Choose a terrain graphic, or #255 for empty air.")
        }
    }

    /** Project override, vanilla observations, built-in functional tile, room observation, then air. */
    fun getEffectiveTileDefault(tilesetId: Int, metatileIndex: Int): TileDefault {
        // Project overrides and learned observations are plain maps; keep Compose consumers current.
        _editVersionState.value
        val projectOverride = project.getTileDefault(tilesetId, metatileIndex)
        if (projectOverride != null) return TileDefault(projectOverride.blockType, projectOverride.bts)
        val vanilla = VanillaTileDefaults.get(tilesetId, metatileIndex)
        if (vanilla != null) return vanilla.properties
        val hardcoded = TilesetDefaults.get(metatileIndex)
        if (hardcoded != null) return hardcoded
        val learned = learnedTileDefaults[tilesetId]?.get(metatileIndex)
        if (learned != null) return learned
        return TileDefault(0x0) // air by default (no assumption)
    }

    /** Set a project-level tile default override. */
    fun setTileDefault(tilesetId: Int, metatileIndex: Int, blockType: Int, bts: Int) {
        if (project.getTileDefault(tilesetId, metatileIndex) == com.supermetroid.editor.data.TileDefaultOverride(blockType, bts)) return
        project.setTileDefault(tilesetId, metatileIndex, blockType, bts)
        dirty = true
        editVersion++
    }

    /** Restore the reference default after removing an explicit project override. */
    fun clearTileDefault(tilesetId: Int, metatileIndex: Int) {
        if (!hasProjectOverride(tilesetId, metatileIndex)) return
        project.removeTileDefault(tilesetId, metatileIndex)
        dirty = true
        editVersion++
    }

    /** Check if there's a project override for this metatile. */
    fun hasProjectOverride(tilesetId: Int, metatileIndex: Int): Boolean =
        project.getTileDefault(tilesetId, metatileIndex) != null

    // ─── Patch management ───────────────────────────────────────

    /** Currently selected patch in the patch editor. */
    var selectedPatchId by mutableStateOf<String?>(null)
        private set

    /** Compose-observable version counter for patch list changes. */
    var patchVersion by mutableStateOf(0)
        private set

    /** Shared invalidation key for the Patches, Text, and Sprites intro views. */
    var introSequenceVersion by mutableStateOf(0)
        private set

    private val introSequenceHistory = java.util.IdentityHashMap<EditOperation, Pair<List<IntroScene>, List<IntroScene>>>()

    private fun introSnapshot(): List<IntroScene> = project.introSequence.scenes.map(IntroScene::copy)

    private fun restoreIntroSnapshot(snapshot: List<IntroScene>) {
        project.introSequence.scenes.clear()
        project.introSequence.scenes.addAll(snapshot.map(IntroScene::copy))
        introSequenceVersion++
        patchVersion++
        dirty = true
    }

    private fun editIntroSequence(description: String, edit: (MutableList<IntroScene>) -> Unit): Boolean {
        val before = introSnapshot()
        edit(project.introSequence.scenes)
        require(project.introSequence.scenes.size in 1..6) { "An intro sequence must contain 1–6 scenes." }
        val after = introSnapshot()
        if (before == after) return false
        val operation = EditOperation(description)
        introSequenceHistory.keys.retainAll(undoStack + redoStack)
        introSequenceHistory[operation] = before to after
        undoStack.add(operation)
        redoStack.clear()
        undoVersion++
        introSequenceVersion++
        patchVersion++
        dirty = true
        return true
    }

    fun updateIntroScene(sceneId: String, description: String = "Edit intro scene", edit: (IntroScene) -> Unit): Boolean =
        editIntroSequence(description) { scenes -> edit(scenes.single { it.id == sceneId }) }

    fun addIntroScene(afterSceneId: String? = null): IntroScene? {
        if (project.introSequence.scenes.size >= 6) return null
        val scene = IntroScene(name = "Story frame ${project.introSequence.scenes.size + 1}")
        editIntroSequence("Add intro scene") { scenes ->
            val index = afterSceneId?.let { id -> scenes.indexOfFirst { it.id == id }.takeIf { it >= 0 } } ?: scenes.lastIndex
            scenes.add((index + 1).coerceIn(0, scenes.size), scene)
        }
        return scene
    }

    fun removeIntroScene(sceneId: String): Boolean {
        if (project.introSequence.scenes.size <= 1) return false
        return editIntroSequence("Remove intro scene") { scenes -> scenes.removeAll { it.id == sceneId } }
    }

    fun moveIntroScene(sceneId: String, delta: Int): Boolean = editIntroSequence("Reorder intro scene") { scenes ->
        val from = scenes.indexOfFirst { it.id == sceneId }
        val to = (from + delta).coerceIn(0, scenes.lastIndex)
        if (from >= 0 && from != to) scenes.add(to, scenes.removeAt(from))
    }

    fun setIntroSceneText(index: Int, text: String): Boolean {
        val scene = project.introSequence.scenes.getOrNull(index) ?: return false
        if (com.supermetroid.editor.rom.IntroSceneCodec.textLineCount(text) > com.supermetroid.editor.rom.IntroSceneCodec.MAX_TEXT_LINES) {
            postStatus("Intro text is too long: keep it within ${com.supermetroid.editor.rom.IntroSceneCodec.MAX_TEXT_LINES} wrapped lines.")
            return false
        }
        return updateIntroScene(scene.id, "Edit intro scene text") { it.text = text }
    }

    /** Rebuild the managed sequence from the loaded ROM's native story text; disabling the patch remains the full vanilla restore. */
    fun restoreIntroSequenceDefaults(parser: RomParser? = currentRomParser): Boolean {
        val defaults = nativeIntroTextScenes(useProjectTextEdits = false, parser = parser)
        return editIntroSequence("Restore intro sequence defaults") { scenes ->
            scenes.clear()
            scenes.addAll(defaults.map(IntroScene::copy))
        }
    }

    private fun restoreIntroSequence(operation: EditOperation, undo: Boolean): Boolean {
        val (before, after) = introSequenceHistory.getValue(operation)
        restoreIntroSnapshot(if (undo) before else after)
        if (undo) { undoStack.removeAt(undoStack.lastIndex); redoStack.add(operation) }
        else { redoStack.removeAt(redoStack.lastIndex); undoStack.add(operation) }
        undoVersion++
        return true
    }

    /** Application-wide favorites, persisted immediately rather than with a project save. */
    val favoritePatchIds: Set<String>
        get() = patchFavoriteStore.favoriteIds

    private data class MusicHistory(val before: SmEditProject, val after: SmEditProject, val removal: MusicTrackRemoval.Action?)
    private val musicCatalogHistory = java.util.IdentityHashMap<EditOperation, MusicHistory>()
    internal val canUndoMusicCatalog get() = undoVersion.let { undoStack.lastOrNull()?.let { it in musicCatalogHistory } == true }
    internal val canRedoMusicCatalog get() = undoVersion.let { redoStack.lastOrNull()?.let { it in musicCatalogHistory } == true }

    internal fun applyMusicCreation(plan: MusicCreation.Plan) {
        require(MusicCreation.sameMusic(project, plan.before)) { "Music changed while creating the track. Reopen New track." }
        applyMusicCatalogOperation("Create track ${plan.track.name}", plan.before, plan.after)
    }

    internal fun renameMusicTrack(track: SpcData.TrackInfo, name: String): SpcData.TrackInfo {
        val plan = MusicTrackRenaming.plan(project, track, name)
        applyMusicCatalogOperation(
            "Rename track ${plan.previousName} to ${plan.track.name}",
            plan.before,
            plan.after,
        )
        return plan.track
    }

    internal fun applyMusicTrackRemoval(action: MusicTrackRemoval.Action) {
        val review = action.review
        val verb = if (review.enabling) "Re-enable" else if (review.track in SpcData.KNOWN_TRACKS) "Disable" else "Delete"
        applyMusicCatalogOperation("$verb track ${review.track.name}", review.before, review.after, action)
    }

    private fun applyMusicCatalogOperation(label: String, before: SmEditProject, after: SmEditProject, removal: MusicTrackRemoval.Action? = null) {
        require(MusicCreation.sameMusic(project, before)) { "Music changed before the track operation could be applied." }
        removal?.applyRooms(this, undo = false)
        musicCatalogHistory.keys.retainAll(undoStack + redoStack)
        val operation = EditOperation(label)
        musicCatalogHistory[operation] = MusicHistory(before, after, removal)
        restoreMusicCatalog(after)
        undoStack.add(operation); redoStack.clear(); undoVersion++
    }

    private fun restoreMusicCatalog(saved: SmEditProject) {
        val copy = MusicBankTransitions.snapshot(saved)
        val oldArchive = project.archivedMusicTracks.groupBy { it.songSet }
        val newArchive = copy.archivedMusicTracks.groupBy { it.songSet }
        for (set in oldArchive.keys + newArchive.keys) {
            if (oldArchive[set] != newArchive[set]) externalMusicVersions[set] = externalMusicVersion(set) + 1
        }
        project.musicBanks.clear(); project.musicBanks.putAll(copy.musicBanks)
        project.musicTracks.clear(); project.musicTracks.putAll(copy.musicTracks)
        project.archivedMusicTracks.clear(); project.archivedMusicTracks.addAll(copy.archivedMusicTracks)
        project.musicEdits.clear(); project.musicEdits.putAll(copy.musicEdits)
        project.musicInstrumentBanks.clear(); project.musicInstrumentBanks.putAll(copy.musicInstrumentBanks)
        project.musicInstrumentNames.clear(); project.musicInstrumentNames.putAll(copy.musicInstrumentNames)
        project.musicSampleNames.clear(); project.musicSampleNames.putAll(copy.musicSampleNames)
        musicEditVersion++; musicInstrumentNameVersion++; musicSampleNameVersion++; dirty = true
    }

    // An AI transaction can run while Sounds is detached or the assistant is floating.
    private val externalMusicVersions = mutableMapOf<Int, Long>()
    internal fun externalMusicVersion(songSet: Int) = externalMusicVersions[songSet] ?: 0L

    /** Atomic semantic-music transition used by approval-backed tools and their private undo history. */
    internal fun replaceMusicCatalog(expected: SmEditProject, replacement: SmEditProject) {
        require(MusicCreation.sameMusic(project, expected)) {
            "Music changed after the AI plan was created. Nothing was changed."
        }
        val changedBanks = (MusicCatalog.banks(expected) + MusicCatalog.banks(replacement)).distinct().filter { set ->
            val key = MusicInstrumentBanks.key(set)
            expected.musicInstrumentBanks[key] != replacement.musicInstrumentBanks[key] ||
                expected.musicBanks[key] != replacement.musicBanks[key] ||
                expected.musicEdits.filterValues { it.songSet == set } != replacement.musicEdits.filterValues { it.songSet == set } ||
                expected.musicTracks.filterValues { it.songSet == set } != replacement.musicTracks.filterValues { it.songSet == set }
        }
        restoreMusicCatalog(replacement)
        changedBanks.forEach { externalMusicVersions[it] = externalMusicVersion(it) + 1 }
    }

    private fun restoreMusicCatalogHistory(operation: EditOperation, undo: Boolean): Boolean {
        val (before, after, removal) = musicCatalogHistory.getValue(operation)
        return try {
            require(MusicCreation.sameMusic(project, if (undo) after else before)) { "Undo later music edits before changing track history." }
            if (undo && removal == null) MusicCreation.requireUnusedByRooms(project, after.musicTracks.keys - before.musicTracks.keys)
            removal?.applyRooms(this, undo)
            restoreMusicCatalog(if (undo) before else after)
            if (undo) { undoStack.removeAt(undoStack.lastIndex); redoStack.add(operation) }
            else { redoStack.removeAt(redoStack.lastIndex); undoStack.add(operation) }
            undoVersion++; true
        } catch (error: Exception) { postStatus(error.message ?: "Cannot change track history"); false }
    }

    /** Compose-observable version counter for saved music edits. */
    var musicEditVersion by mutableStateOf(0)
        private set

    fun musicEditKey(songSet: Int, playIndex: Int): String = MusicTrackEdit.key(songSet, playIndex)

    fun hasMusicEdit(songSet: Int, playIndex: Int): Boolean =
        project.musicEdits.containsKey(musicEditKey(songSet, playIndex)) || project.musicTracks.containsKey(musicEditKey(songSet, playIndex)) ||
            project.musicInstrumentBanks[MusicInstrumentBanks.key(songSet)]?.let { it.instruments.isNotEmpty() || it.samples.isNotEmpty() } == true ||
            project.musicEdits.values.any { it.songSet == songSet && it.nativePayload != null }

    fun setMusicInstrumentBank(songSet: Int, bank: com.supermetroid.editor.data.MusicInstrumentBankEdit?) {
        require(songSet >= 0 && songSet % 3 == 0)
        val key = MusicInstrumentBanks.key(songSet)
        val nonEmptyBank = bank?.takeIf { it.instruments.isNotEmpty() || it.samples.isNotEmpty() }
        if (project.musicInstrumentBanks[key] == nonEmptyBank) return
        if (nonEmptyBank == null) project.musicInstrumentBanks.remove(key)
        else project.musicInstrumentBanks[key] = requireNotNull(MusicInstrumentBanks.copy(nonEmptyBank))
        dirty = true
        musicEditVersion++
    }

    fun getMusicEdit(songSet: Int, playIndex: Int): MusicTrackEdit? =
        project.musicEdits[musicEditKey(songSet, playIndex)]

    var musicInstrumentNameVersion by mutableStateOf(0)
        private set

    internal fun setSoundEffectEdits(edits: Map<String, com.supermetroid.editor.data.SoundEffectByteEdit>) {
        if (project.soundEffectEdits == edits) return
        project.soundEffectEdits.clear(); project.soundEffectEdits.putAll(edits)
        musicEditVersion++
        markDirty()
    }

    internal fun setSoundEffectState(edits: Map<String, com.supermetroid.editor.data.SoundEffectByteEdit>, programs: Map<String, com.supermetroid.editor.data.SoundEffectProgram>) {
        if (project.soundEffectEdits == edits && project.soundEffectPrograms == programs) return
        project.soundEffectEdits.clear(); project.soundEffectEdits.putAll(edits)
        project.soundEffectPrograms.clear(); project.soundEffectPrograms.putAll(SoundEffectPrograms.copyMap(programs))
        musicEditVersion++; markDirty()
    }

    fun musicInstrumentNames(songSet: Int): Map<Int, String> {
        // Read the version so Compose observes metadata updates without re-rendering song audio.
        musicInstrumentNameVersion
        return (0 until 42).mapNotNull { index ->
            project.musicInstrumentNames[MusicTrackEdit.key(songSet, index)]?.let { index to it }
        }.toMap()
    }

    fun renameMusicInstrument(songSet: Int, index: Int, name: String) {
        require(songSet >= 0 && songSet % 3 == 0 && index in 0 until 42)
        val key = MusicTrackEdit.key(songSet, index)
        val normalized = name.trim().take(64).takeIf { it.isNotEmpty() }
        if (project.musicInstrumentNames[key] == normalized) return
        if (normalized == null) project.musicInstrumentNames.remove(key)
        else project.musicInstrumentNames[key] = normalized
        musicInstrumentNameVersion++
        dirty = true
    }

    var musicSampleNameVersion by mutableStateOf(0)
        private set

    fun musicSampleNames(songSet: Int): Map<String, String> {
        musicSampleNameVersion
        musicEditVersion
        val prefix = "${MusicInstrumentBanks.key(songSet)}:"
        val authored = project.musicInstrumentBanks[MusicInstrumentBanks.key(songSet)]?.samples.orEmpty().values.mapNotNull {
            runCatching { MusicSampleBanks.resourceId(it) to it.name }.getOrNull()
        }.toMap()
        return authored + project.musicSampleNames.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
    }

    fun renameMusicSample(songSet: Int, resourceId: String, name: String) {
        val key = MusicSampleCatalog.nameKey(songSet, resourceId)
        val normalized = name.trim().take(64).takeIf { it.isNotEmpty() }
        if (project.musicSampleNames[key] == normalized) return
        if (normalized == null) project.musicSampleNames.remove(key) else project.musicSampleNames[key] = normalized
        musicSampleNameVersion++
        dirty = true
    }

    fun setMusicEdit(key: String, edit: MusicTrackEdit) {
        project.musicEdits[key] = edit
        dirty = true
        musicEditVersion++
    }

    fun removeMusicEdit(key: String): Boolean {
        val removed = project.musicEdits.remove(key) != null
        if (removed) {
            dirty = true
            musicEditVersion++
        }
        return removed
    }

    fun selectPatch(id: String?) { selectedPatchId = id }

    fun addPatch(name: String, description: String = "", enabled: Boolean = false): SmPatch {
        val id = java.util.UUID.randomUUID().toString().take(8)
        val patch = SmPatch(id = id, name = name, description = description, enabled = enabled)
        project.patches.add(patch)
        dirty = true; patchVersion++
        selectedPatchId = id
        return patch
    }

    fun removePatch(id: String) {
        if (isSystemPatch(id)) return
        project.patches.removeAll { it.id == id }
        patchFavoriteStore.remove(id, project.generalSettings.patchBrowser.favoritePatchIds)
        if (selectedPatchId == id) selectedPatchId = null
        dirty = true; patchVersion++
    }

    fun isPatchFavorite(id: String): Boolean =
        id in favoritePatchIds

    fun togglePatchFavorite(id: String) {
        if (project.patches.none { it.id == id }) return
        patchFavoriteStore.toggle(id, project.generalSettings.patchBrowser.favoritePatchIds)
        patchVersion++
    }

    fun setPatchSortOrder(sortOrder: PatchSortOrder) {
        val settings = project.generalSettings.patchBrowser
        if (settings.sortOrder == sortOrder) return
        settings.sortOrder = sortOrder
        dirty = true
        patchVersion++
    }

    fun setPatchFavoritesFirst(enabled: Boolean) {
        val settings = project.generalSettings.patchBrowser
        if (settings.favoritesFirst == enabled) return
        settings.favoritesFirst = enabled
        dirty = true
        patchVersion++
    }

    internal fun selectNewGameStation(station: RomParser.PlmEntry?) {
        val patch = project.patches.singleOrNull { it.id == com.supermetroid.editor.rom.NewGameStart.PATCH_ID }
            ?: return postStatus("Skip Ceres + Intro is unavailable in this project.")
        if (station != null) {
            if (station !in workingPlms || station.id != 0xB76F) return postStatus("Select a current save station.")
            if (project.patches.any { it.id == "bundled_skip_intro_ceres" && it.enabled }) {
                return postStatus("Disable Skip Intro (Start at Ceres) before choosing a new game station.")
            }
            try {
                setPatchEnabled(patch, true)
            } catch (e: IllegalArgumentException) {
                return postStatus(e.message ?: "Could not enable Skip Ceres + Intro.")
            }
        }
        patch.startStation = station?.let { com.supermetroid.editor.rom.NewGameStart.target(project, currentRoomId, it) }
        dirty = true
        patchVersion++
        postStatus(if (station == null) "Reset the Skip Ceres + Intro destination to Landing Site."
            else "Skip Ceres + Intro enabled. New files start at this station.")
    }

    fun togglePatch(id: String) {
        val patch = project.patches.find { it.id == id } ?: return
        runCatching {
            setPatchEnabled(patch, !patch.enabled)
            dirty = true; patchVersion++
        }.onFailure { postStatus("Patch toggle blocked: ${it.message}") }
    }

    fun updatePatch(id: String, name: String? = null, description: String? = null, enabled: Boolean? = null) {
        val patch = project.patches.find { it.id == id } ?: return
        if (name != null) patch.name = name
        if (description != null) patch.description = description
        if (enabled != null) setPatchEnabled(patch, enabled)
        dirty = true; patchVersion++
    }

    private fun setPatchEnabled(patch: SmPatch, enabled: Boolean) {
        // Preflight before either backend changes source, snapshots, or ownership.
        if (!enabled && patch.enabled) {
            patch.enabled = false
            val dependency = try {
                RomValidator.checkProjectCustomItemDependencies(project)
                    .firstOrNull { it.severity == RomValidator.Severity.ERROR }
            } finally { patch.enabled = true }
            if (dependency != null) {
                val message = "Cannot disable '${patch.name}': ${dependency.message}"
                logHistory.log("WARN: $message")
                postStatus(message)
                return
            }
        }
        if (enabled) {
            val incompatible = enabledPatchIncompatibilities(patch)
            require(incompatible.isEmpty()) {
                "'${patch.name}' cannot be enabled with ${incompatible.joinToString { "'${it.name}'" }}. " +
                    "Disable ${if (incompatible.size == 1) "that patch" else "those patches"} first."
            }
        }
        if (asmNavigationEnabled && patch.id == com.supermetroid.editor.asm.AsmFastDoorsModule.PATCH_ID) {
            requireNotNull(fastDoorsBridge) { "Wait for patch source indexing." }.setEnabled(enabled)
            return
        }
        if (asmNavigationEnabled && patch.configType in com.supermetroid.editor.asm.NATIVE_PATCH_CONFIG_TYPES) {
            if (enabled == patch.enabled && (!enabled || patch.configType !in project.asmWorkspace.disabledPatchValues)) return
            requireNotNull(patchToggleController) { "Wait for patch source indexing." }.setEnabled(patch, enabled)
            return
        }
        if (enabled) {
            if (!patch.enabled && patch.configType == INTRO_SEQUENCE_CONFIG_TYPE) initializeIntroSequenceFromRomIfPristine()
            patch.exclusiveGroup?.let { group ->
                project.patches.forEach { other ->
                    if (other.id != patch.id && other.exclusiveGroup == group) {
                        other.enabled = false
                    }
                }
            }
        }
        patch.enabled = enabled
    }

    /**
     * A pristine manager mirrors the loaded ROM before it is enabled or edited.
     * Once any scene setting changes, reopening or toggling the patch never replaces that work.
     */
    internal fun initializeIntroSequenceFromRomIfPristine(parser: RomParser? = currentRomParser): Boolean {
        val scenes = project.introSequence.scenes
        val template = com.supermetroid.editor.data.IntroSequenceData().scenes.single()
        val pristine = scenes.size == 1 && scenes.single().copy(id = template.id) == template
        if (!pristine || parser == null) return false
        val pages = nativeIntroTextScenes(useProjectTextEdits = true, parser = parser)
        if (pages.isEmpty()) return false
        scenes.clear()
        scenes.addAll(pages)
        introSequenceVersion++
        return true
    }

    private fun nativeIntroTextScenes(
        useProjectTextEdits: Boolean,
        parser: RomParser? = currentRomParser,
    ): List<IntroScene> {
        parser
            ?: return com.supermetroid.editor.data.IntroSequenceData().scenes.map(IntroScene::copy)
        return textEntries(parser)
            .filter { it.category == com.supermetroid.editor.rom.TextCategory.INTRO_STORY }
            .take(6)
            .mapIndexed { index, page ->
                val imageSource = com.supermetroid.editor.rom.IntroRomImageResolver.defaultForScene(index)
                val vignetteSource = com.supermetroid.editor.rom.IntroRomImageResolver.defaultVignetteForScene(index)
                IntroScene(
                    name = "Story frame ${index + 1}",
                    text = if (useProjectTextEdits && !textEntryEditingStatus(page).sourceManaged) {
                        project.textEdits[page.id] ?: page.text
                    } else page.text,
                    imageSource = imageSource,
                    imageFrame = com.supermetroid.editor.rom.IntroRomImageResolver.defaultFrame(imageSource),
                    layout = IntroSceneLayout.TEXT_OVER_IMAGE,
                    portraitAnimation = if (index == 5) {
                        com.supermetroid.editor.data.IntroPortraitAnimation.DEADPAN
                    } else {
                        com.supermetroid.editor.data.IntroPortraitAnimation.NATIVE_BLINK
                    },
                    textReveal = com.supermetroid.editor.data.IntroTextReveal.NATIVE_TYPEWRITER,
                    typewriterFramesPerCharacter = 5,
                    postRevealInputDelayFrames = 60,
                    fadeInFrames = 32,
                    fadeOutFrames = 32,
                    vignetteSource = vignetteSource,
                    vignetteFrame = com.supermetroid.editor.rom.IntroRomImageResolver.defaultFrame(vignetteSource),
                    vignetteAnimation = com.supermetroid.editor.data.IntroVignetteAnimation.NATIVE,
                    vignetteTiming = com.supermetroid.editor.data.IntroVignetteTiming.NATIVE,
                    vignetteFrameDelay = when (index) { 0 -> 16; else -> 10 },
                    vignetteLoopCount = when (index) { 2, 3 -> 10; else -> 1 },
                    vignetteDurationFrames = when (index) { 0 -> 480; 1 -> 720; 2, 3 -> 400; else -> 320 },
                    vignetteAdvanceMode = com.supermetroid.editor.data.IntroAdvanceMode.TIMED,
                    vignetteFadeInFrames = 128,
                    vignetteFadeOutFrames = 32,
                    vignettePanStartX = if (index == 2) 32 else 0,
                    vignettePanStartY = if (index == 3) -24 else 8,
                    vignettePanEndX = 0,
                    vignettePanEndY = 8,
                )
            }
    }

    internal fun openFastDoorsSource(): Boolean = runCatching {
        require(asmNavigationEnabled) { "Enable the project ASM source workspace first." }
        val bridge = requireNotNull(fastDoorsBridge) { "Wait for patch source indexing." }
        require(bridge.installed) { "Enable Fast Doors once to add its editable source module." }
        bridge.workspace.showProjectWorkspace()
        val text = bridge.workspace.projectSourceText(com.supermetroid.editor.asm.AsmFastDoorsModule.FILE)
        val line = text.lineSequence().indexOfFirst { it == "SMEDIT_FastDoors_ScrollTwice:" }.coerceAtLeast(0)
        bridge.workspace.openSource(com.supermetroid.editor.asm.AsmFastDoorsModule.FILE, line)
        true
    }.getOrElse { postStatus("Fast Doors source unavailable: ${it.message}"); false }

    fun enabledCustomItems(): List<CustomItemDef> = PatchPickups.enabledItems(project.patches)

    internal fun switchPickups() = ShotSwitch.customPickups(project.patches)

    fun stationPlacementCatalog(): List<RomParser.Companion.StationPlmDef> {
        @Suppress("UNUSED_VARIABLE") val version = patchVersion
        return if (BeamAmmoPatch.enabled(project.patches) != null) RomParser.STATION_PLMS + RomParser.BEAM_REFILL_STATION
        else RomParser.STATION_PLMS
    }

    internal fun stationPattern(plmId: Int): TilePattern? {
        // Crateria Map Room ($9994). The right display tile is the PLM anchor.
        // $84:B18B installs the access blocks at runtime. Only the top slopes need authored BTS.
        if (plmId == 0xB6D3) return TilePattern(
            "builtin_map_station", "Mapping Station", 4, 4, tilesetId = 0x15,
            cells = mutableListOf(
                null, PatternCell(0x107, 1, 0x01, hFlip = true), PatternCell(0x107, 1, 0x41), null,
                PatternCell(0x128, hFlip = true), PatternCell(0x10C, hFlip = true),
                PatternCell(0x10B, hFlip = true, plmId = plmId, plmParam = 0x8000), PatternCell(0x128),
                null, PatternCell(0x147, hFlip = true), PatternCell(0x14A, hFlip = true), null,
                null, PatternCell(0x10D), PatternCell(0x10D, hFlip = true), null,
            ),
            builtIn = true, noFlip = true,
        )
        val (id, upper, center) = when (plmId) {
            0xB6DF -> Triple("builtin_energy_refill", 0x0A4, 0x0C4)
            0xB6EB -> Triple("builtin_missile_refill", 0x0A7, 0x0C7)
            BeamAmmoPatch.STATION_PLM -> Triple("builtin_beam_refill", 0x0A4, 0x0C4)
            else -> return null
        }
        return TilePattern(
            id, requireNotNull(RomParser.stationNameForPlm(plmId)), 3, 3,
            cells = mutableListOf(
                PatternCell(0x0A3, blockType = 0x0),
                PatternCell(upper, blockType = 0x0),
                PatternCell(0x0A3, blockType = 0x0, hFlip = true),
                PatternCell(0x0C3),
                PatternCell(center, plmId = plmId),
                PatternCell(0x0C3, hFlip = true),
                null, PatternCell(0x0C2), null,
            ),
            builtIn = true,
        )
    }

    fun placeStation(station: RomParser.Companion.StationPlmDef, x: Int, y: Int) {
        val pattern = stationPattern(station.plmId)
        if (pattern == null) {
            addPlm(station.plmId, x, y, station.defaultParam)
            return
        }
        if (station.plmId == 0xB6D3 && currentTilesetId !in 0x15..0x16) {
            postStatus("Mapping Station requires a map-room tileset (\$15 or \$16) for its cabinet and animation.")
            return
        }
        val left = x - pattern.cols / 2
        val top = y - 1
        if (left < 0 || top < 0 || left + pattern.cols > workingBlocksWide || top + pattern.rows > workingBlocksTall) {
            postStatus("Place ${station.name} where its ${pattern.cols}×${pattern.rows} footprint fits inside the room.")
            return
        }
        if (activeRoomLayer != RoomEditLayer.LAYER1 || !allowOrQueueLayoutEdit { placeStation(station, x, y) }) return
        beginStroke()
        paintAt(left, top, patternToBrush(pattern))
        endStroke("Place ${station.name} ($x,$y)")
    }

    internal fun customEnemyCatalog(): List<Pair<Int, String>> =
        asmSourceWorkspace?.takeIf(AsmWorkspaceState::hasProjectWorkspace)
            ?.enabledCustomEnemies()
            .orEmpty()
            .map { it.speciesId to it.name }

    fun enemyPlacementCatalog(): List<Pair<Int, String>> =
        (RomParser.ENEMY_CATALOG + customEnemyCatalog())
            .distinctBy { it.first }
            .sortedBy { it.second }

    fun enemyDisplayName(speciesId: Int): String =
        customEnemyCatalog().firstOrNull { it.first == speciesId }?.second
            ?: RomParser.enemyName(speciesId)

    data class CustomItemPlmDef(
        val item: CustomItemDef,
        val variant: String,
        val plmId: Int,
    )

    fun enabledCustomItemPlms(): List<CustomItemPlmDef> =
        enabledCustomItems().flatMap { item ->
            buildList {
                item.visiblePlmId?.let { add(CustomItemPlmDef(item, "Visible", it)) }
                item.chozoPlmId?.let { add(CustomItemPlmDef(item, "Chozo", it)) }
                item.hiddenPlmId?.let { add(CustomItemPlmDef(item, "Hidden", it)) }
            }
        }

    fun customItemPlmDef(plmId: Int): CustomItemPlmDef? =
        enabledCustomItemPlms().firstOrNull { it.plmId == plmId }

    fun customItemNameForPlm(plmId: Int): String? =
        customItemPlmDef(plmId)?.let { "${it.item.name} (${it.variant})" }

    fun isCustomItemPlm(plmId: Int): Boolean = customItemPlmDef(plmId) != null

    fun isEditorItemPlm(plmId: Int): Boolean = RomParser.isItemPlm(plmId) || isCustomItemPlm(plmId)

    fun setPatchWrites(id: String, writes: List<SmPatchWrite>) {
        val patch = project.patches.find { it.id == id } ?: return
        patch.writes.clear()
        patch.writes.addAll(writes.map { PatchWrite(it.offset, it.bytes) })
        dirty = true; patchVersion++
    }

    fun setPatchConfigValue(id: String, value: Int) {
        val patch = project.patches.find { it.id == id }
        if (patch?.configType in com.supermetroid.editor.asm.DATA_PATCH_TYPES) {
            val key = if (patch?.configType == SHORT_CHARGE_CONFIG_TYPE) "stages" else "seconds"
            setNativePatchValues(id, mapOf(key to value)); return
        }
        project.patches.find { it.id == id }?.let {
            it.configValue = value
            if (it.configType != null) setPatchEnabled(it, true)
        }
        dirty = true; patchVersion++
    }

    fun setPatchConfigData(id: String, key: String, value: Int) {
        val patch = project.patches.find { it.id == id } ?: return
        if (patch.configType in com.supermetroid.editor.asm.DATA_PATCH_TYPES) {
            setNativePatchValues(id, mapOf(key to value)); return
        }
        if (usesRoomAsmAuthoring && patch.configType == com.supermetroid.editor.rom.EnvironmentalDamagePatch.CONFIG_TYPE &&
            com.supermetroid.editor.rom.EnvironmentalDamagePatch.FIELDS.any { it.key == key }) {
            runCatching { requireNotNull(environmentalDamageBridge) { "Wait for environmental source indexing." }.edit(key, value) }
                .onFailure { postStatus("Environmental edit blocked: ${it.message}") }
            return
        }
        if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE && patch.configType == "beam_damage") {
            runCatching { requireNotNull(beamDamageBridge) { "Wait for the projectile ASM workspace." }.edit(key, value) }
                .onFailure { postStatus("Projectile edit blocked: ${it.message}") }
            return
        }
        if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE &&
            patch.configType in com.supermetroid.editor.asm.ENEMY_TUNING_CONFIG_TYPES) {
            runCatching { requireNotNull(enemyTuningBridge) { "Wait for the enemy ASM workspace." }.edit(key, value) }
                .onFailure { postStatus("Enemy edit blocked: ${it.message}") }
            return
        }
        if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE && patch.configType == "boss_stats") {
            runCatching { requireNotNull(bossStatsBridge) { "Wait for the boss stats ASM workspace." }.edit(key, value) }
                .onFailure { postStatus("Boss stats edit blocked: ${it.message}") }
            return
        }
        val data = patch.configData ?: mutableMapOf()
        data[key] = value
        patch.configData = data
        if (patch.configType != null) setPatchEnabled(patch, true)
        dirty = true; patchVersion++
    }

    internal fun setLongBeamUpgradeEnabled(slot: LongBeamPatch.Slot, enabled: Boolean) {
        val patch = project.patches.find { it.id == LongBeamPatch.PATCH_ID } ?: return
        if (!enabled && patch.enabled) {
            val candidate = patch.copy(configData = (patch.configData.orEmpty() + (slot.enabledKey to 0)).toMutableMap())
            val preview = project.copy(patches = project.patches.map { if (it === patch) candidate else it }.toMutableList())
            val existingIssues = RomValidator.checkProjectCustomItemDependencies(project).toSet()
            val introduced = RomValidator.checkProjectCustomItemDependencies(preview).firstOrNull { it !in existingIssues }
            if (introduced != null) {
                postStatus(introduced.message)
                return
            }
        }
        setPatchConfigData(patch.id, slot.enabledKey, if (enabled) 1 else 0)
    }

    internal fun setPickupAppearance(patch: SmPatch, item: PatchPickups.Item, appearance: PickupAppearance) {
        val next = if (appearance == PickupAppearance()) patch.pickupAppearance - item.id
            else patch.pickupAppearance + (item.id to appearance)
        if (next == patch.pickupAppearance) return
        PatchPickups.validate(patch.copy(pickupAppearance = next))
        patch.pickupAppearance = next
        dirty = true
        patchVersion++
    }

    internal fun setLongBeamUpgradeName(slot: LongBeamPatch.Slot, name: String) {
        val patch = project.patches.find { it.id == LongBeamPatch.PATCH_ID } ?: return
        if (!LongBeamPatch.validName(name)) return
        patch.longBeamNames = patch.longBeamNames + (slot.id to name)
        dirty = true; patchVersion++
    }

    internal fun setLongBeamOrbColor(slot: LongBeamPatch.Slot, palette: LongBeamPatch.Palette, color: Int?) {
        val patch = project.patches.find { it.id == LongBeamPatch.PATCH_ID } ?: return
        val data = patch.configData ?: mutableMapOf()
        data[slot.paletteKey] = palette.ordinal
        patch.configData = data
        setPatchConfigData(patch.id, slot.colorKey, color ?: LongBeamPatch.PRESET_COLOR)
    }

    internal fun setEnvironmentalTemperatureMenuLabel(patch: SmPatch, label: String) {
        val customLabel = label.uppercase().takeUnless { it.isBlank() }
        if (patch.temperatureMenuLabel == customLabel) return
        patch.temperatureMenuLabel = customLabel
        dirty = true
        patchVersion++
    }

    internal fun setEnvironmentalTemperaturePreset(
        patch: SmPatch,
        preset: EnvironmentalTemperatureMenuPatch.Preset,
        setting: TemperaturePresetSetting,
    ): Boolean {
        val menu = EnvironmentalTemperatureMenuPatch
        if (!menu.isValidPresetLabel(setting.label.orEmpty())) return false
        if (!setting.enabled && menu.PRESETS.none { it != preset && patch.temperaturePresets[it.name]?.enabled != false }) {
            return false
        }
        val label = setting.label?.uppercase()?.takeUnless { it.isBlank() || it == preset.menuText }
        val updated = setting.copy(label = label)
        val settings = if (updated == TemperaturePresetSetting()) {
            patch.temperaturePresets - preset.name
        } else {
            patch.temperaturePresets + (preset.name to updated)
        }
        if (settings == patch.temperaturePresets) return true
        val order = menu.menuOrder(patch.temperaturePresetOrder)
        val default = menu.startingPreset(patch.temperatureDefaultPreset, order, patch.temperaturePresets)
        if (settings[default.name]?.enabled == false) {
            val replacement = menu.startingPreset(default.name, order, settings)
            patch.temperatureDefaultPreset = replacement.name.takeUnless { replacement == EnvironmentalTemperatureMenuPatch.Preset.HOT }
        }
        patch.temperaturePresets = settings
        dirty = true
        patchVersion++
        return true
    }

    internal fun setEnvironmentalTemperaturePresetOrder(patch: SmPatch, order: List<EnvironmentalTemperatureMenuPatch.Preset>) {
        val names = order.takeUnless { it == EnvironmentalTemperatureMenuPatch.DEFAULT_PRESET_ORDER }
            .orEmpty().map { it.name }
        if (patch.temperaturePresetOrder == names) return
        patch.temperaturePresetOrder = names
        dirty = true
        patchVersion++
    }

    internal fun setEnvironmentalTemperatureDefaultPreset(patch: SmPatch, preset: EnvironmentalTemperatureMenuPatch.Preset) {
        if (patch.temperaturePresets[preset.name]?.enabled == false) return
        val configuredPreset = preset.name.takeUnless { preset == EnvironmentalTemperatureMenuPatch.Preset.HOT }
        if (patch.temperatureDefaultPreset == configuredPreset) return
        patch.temperatureDefaultPreset = configuredPreset
        dirty = true
        patchVersion++
    }

    fun clearPatchConfigData(id: String, keys: Collection<String>) {
        val patch = project.patches.find { it.id == id } ?: return
        val data = patch.configData ?: return
        if (!keys.any(data::containsKey)) return
        keys.forEach(data::remove)
        patch.configData = data.takeIf { it.isNotEmpty() }
        dirty = true
        patchVersion++
    }

    internal fun setNativePatchValues(id: String, requested: Map<String, Int>) {
        val patch = project.patches.find { it.id == id } ?: return
        runCatching {
            val values = if (patch.configType == SHORT_CHARGE_CONFIG_TYPE) mapOf("stages" to requireNotNull(
                com.supermetroid.editor.rom.ShortChargePatch.requestedStages(null, requested))) else requested
            if (asmNavigationEnabled) {
                requireNotNull(dataPatchBridge) { "Wait for patch source indexing." }.editValues(requireNotNull(patch.configType), values)
            } else {
                val definitions = com.supermetroid.editor.asm.DATA_PATCH_DEFINITIONS.filter { it.type == patch.configType }.associateBy { it.key }
                val current = definitions.mapValues { nativePatchRomView(patch, it.value, currentRomParser) }
                values.forEach { (key, value) -> definitions.getValue(key).encode(value); require(current.getValue(key).problem == null) { current.getValue(key).problem.orEmpty() } }
                if (values.all { (key, value) -> current.getValue(key).value == value }) return
                val changes = values.toMutableMap()
                if (patch.configType == com.supermetroid.editor.rom.ControllerBindings.CONFIG_TYPE) {
                    changes.putAll(com.supermetroid.editor.rom.ControllerBindings.resolve(current.mapValues { requireNotNull(it.value.value) }, values))
                }
                if (patch.configType == BOMB_CONFIG_TYPE && BOMB_MAX_ACTIVE_KEY in changes && BOMB_COOLDOWN_FRAMES_KEY !in changes) {
                    changes[BOMB_COOLDOWN_FRAMES_KEY] = calculateBombCooldownForConfig(changes.getValue(BOMB_MAX_ACTIVE_KEY),
                        changes[BOMB_FUSE_FRAMES_KEY] ?: requireNotNull(current[BOMB_FUSE_FRAMES_KEY]?.value), requireNotNull(current[BOMB_COOLDOWN_FRAMES_KEY]?.value))
                }
                if (patch.configType == SHORT_CHARGE_CONFIG_TYPE) {
                    val stages = com.supermetroid.editor.rom.ShortChargePatch.requestedStages(null, changes)
                    patch.configValue = null
                    patch.configData = (patch.configData.orEmpty().filterKeys { it !in com.supermetroid.editor.rom.ShortChargePatch.keys } +
                        mapOf("stages" to requireNotNull(stages))).toMutableMap()
                } else if (patch.configType in setOf("ceres_escape_seconds", ZEBES_ESCAPE_CONFIG_TYPE)) patch.configValue = changes.getValue("seconds")
                else patch.configData = (patch.configData.orEmpty() + changes).toMutableMap()
                setPatchEnabled(patch, true); dirty = true; patchVersion++
            }
        }.onFailure { postStatus("Patch edit blocked: ${it.message}") }
    }

    internal fun openDataPatchSource(type: String, key: String? = null): Boolean = runCatching {
        require(asmNavigationEnabled) { "Enable the project ASM source workspace first." }
        val bridge = requireNotNull(dataPatchBridge) { "Wait for patch source indexing." }
        val (file, line) = bridge.line(type, key)
        bridge.workspace.showProjectWorkspace(); bridge.workspace.openSource(file, line); true
    }.getOrElse { postStatus("Patch source unavailable: ${it.message}"); false }

    internal fun resetNativePatchToOriginal(id: String) {
        val patch = project.patches.find { it.id == id } ?: return
        runCatching {
            if (asmNavigationEnabled) requireNotNull(dataPatchBridge) { "Wait for patch source indexing." }.reset(requireNotNull(patch.configType))
            else { patch.configData = null; patch.configValue = null; patch.enabled = true; dirty = true; patchVersion++ }
        }.onFailure { postStatus("Patch edit blocked: ${it.message}") }
    }

    fun normalizedRoomNameOverrideKey(roomIdText: String): String? {
        val trimmed = roomIdText.trim()
        val hex = when {
            trimmed.startsWith("0x", ignoreCase = true) -> trimmed.drop(2)
            trimmed.startsWith('$') -> trimmed.drop(1)
            else -> trimmed
        }
        val roomId = hex.toIntOrNull(16)?.takeIf { it in 0x0000..0xFFFF } ?: return null
        return roomId.toString(16).uppercase().padStart(4, '0')
    }

    fun setRoomNameOverride(roomIdText: String, roomName: String, defaultName: String? = null): Boolean {
        val key = normalizedRoomNameOverrideKey(roomIdText) ?: return false
        val cleaned = roomName.replace('\r', ' ').replace('\n', ' ')
        val matchingKeys = project.roomNameOverrides.keys
            .filter { normalizedRoomNameOverrideKey(it) == key }
        val shouldRemove = (defaultName == null && cleaned.isBlank()) ||
            (defaultName != null && cleaned == defaultName)

        var changed = false
        for (existingKey in matchingKeys) {
            if (existingKey != key || shouldRemove) {
                project.roomNameOverrides.remove(existingKey)
                changed = true
            }
        }

        if (!shouldRemove) {
            if (project.roomNameOverrides[key] != cleaned) {
                project.roomNameOverrides[key] = cleaned
                changed = true
            }
        }

        if (changed) {
            dirty = true
            patchVersion++
        }
        return true
    }

    fun removeRoomNameOverride(roomIdText: String): Boolean {
        val key = normalizedRoomNameOverrideKey(roomIdText) ?: return false
        val matchingKeys = project.roomNameOverrides.keys
            .filter { normalizedRoomNameOverrideKey(it) == key }
        if (matchingKeys.isEmpty()) return true
        for (existingKey in matchingKeys) {
            project.roomNameOverrides.remove(existingKey)
        }
        dirty = true
        patchVersion++
        return true
    }

    // ─── Pattern management ──────────────────────────────────────

    var patternVersion by mutableStateOf(0)
        private set
    var selectedPatternId by mutableStateOf<String?>(null)
        private set
    var activePattern by mutableStateOf<TilePattern?>(null)
        private set

    fun selectPattern(id: String?) {
        selectedPatternId = id
        activePattern = if (id != null) project.patterns.find { it.id == id } else null
    }

    fun addPattern(name: String, cols: Int, rows: Int, tilesetId: Int? = null): TilePattern {
        val cells = MutableList<PatternCell?>(rows * cols) { null }
        return addPattern(TilePattern("", name, cols, rows, tilesetId, cells))
    }

    private fun addPattern(template: TilePattern): TilePattern {
        val pattern = template.copy(id = "pattern_${java.util.UUID.randomUUID()}")
        project.patterns.add(pattern)
        dirty = true; patternVersion++
        if (!testMode) PatternLibrary.saveAll(project.patterns)
        return pattern
    }

    fun removePattern(id: String) {
        project.patterns.removeAll { it.id == id }
        if (selectedPatternId == id) selectPattern(null)
        dirty = true; patternVersion++
        if (!testMode) PatternLibrary.saveAll(project.patterns)
    }

    fun updatePatternCell(patternId: String, r: Int, c: Int, cell: PatternCell) {
        project.patterns.find { it.id == patternId }?.setCell(r, c, cell)
        dirty = true; patternVersion++
    }

    fun renamePattern(id: String, name: String) {
        project.patterns.find { it.id == id }?.name = name
        dirty = true; patternVersion++
    }

    /** Convert a pattern to a TileBrush for placement on the map. */
    fun patternToBrush(pattern: TilePattern, hFlip: Boolean = false, vFlip: Boolean = false): TileBrush {
        val skip = mutableSetOf<Long>()
        val tiles = List(pattern.rows) { r ->
            List(pattern.cols) { c ->
                val cell = pattern.getCell(r, c)
                if (cell == null) {
                    skip.add((r.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL))
                    0
                } else cell.metatile
            }
        }
        val btOverrides = mutableMapOf<Long, Int>()
        val btsOverrides = mutableMapOf<Long, Int>()
        val flipOverrides = mutableMapOf<Long, Int>()
        val plmOverrides = mutableMapOf<Long, Pair<Int, Int>>()
        for (r in 0 until pattern.rows) for (c in 0 until pattern.cols) {
            val key = (r.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL)
            val cell = pattern.getCell(r, c) ?: continue
            btOverrides[key] = cell.blockType
            if (cell.bts != 0) btsOverrides[key] = cell.bts
            val flipBits = (if (cell.hFlip) 1 else 0) or (if (cell.vFlip) 2 else 0)
            if (flipBits != 0) flipOverrides[key] = flipBits
            if (cell.plmId != 0) plmOverrides[key] = Pair(cell.plmId, cell.plmParam)
        }
        return TileBrush(tiles, blockType = 0x8, hFlip = hFlip, vFlip = vFlip,
            blockTypeOverrides = btOverrides, btsOverrides = btsOverrides,
            flipOverrides = flipOverrides, plmOverrides = plmOverrides,
            skipCells = skip)
    }

    fun selectAndApplyPattern(id: String) {
        val pattern = project.patterns.find { it.id == id } ?: return
        selectedPatternId = id
        activePattern = pattern
        mapSelStart = null
        mapSelEnd = null
        floatingSelection = null
        brush = patternToBrush(pattern)
        activeTool = EditorTool.PAINT
    }

    /** Patterns visible for the current tileset: CRE patterns + current tileset patterns. */
    fun patternsForTileset(tilesetId: Int): List<TilePattern> {
        return project.patterns.filter { it.tilesetId == null || it.tilesetId == tilesetId }
    }

    // ─── Pattern editing (mini room editor for patterns) ────────────

    data class PatternEdit(val r: Int, val c: Int, val old: PatternCell?, val new: PatternCell?)
    data class PatternOperation(val edits: List<PatternEdit>)

    val patternUndoStack = mutableListOf<PatternOperation>()
    val patternRedoStack = mutableListOf<PatternOperation>()
    private val pendingPatEdits = mutableListOf<PatternEdit>()
    private val pendingPatPositions = mutableSetOf<Long>()

    var patternEditVersion by mutableStateOf(0)
        private set
    var patUndoVersion by mutableStateOf(0)
        private set
    var patHoverX by mutableStateOf(-1)
    var patHoverY by mutableStateOf(-1)

    fun loadPatternForEdit(patternId: String) {
        val pat = project.patterns.find { it.id == patternId } ?: return
        selectedPatternId = patternId
        activePattern = pat
        patternUndoStack.clear()
        patternRedoStack.clear()
        patternEditVersion++; patUndoVersion++
    }

    fun resizePattern(patternId: String, newCols: Int, newRows: Int) {
        val pat = project.patterns.find { it.id == patternId } ?: return
        if (newCols == pat.cols && newRows == pat.rows) return
        val newCells = MutableList<PatternCell?>(newRows * newCols) { idx ->
            val r = idx / newCols; val c = idx % newCols
            if (r < pat.rows && c < pat.cols) pat.getCell(r, c) else null
        }
        val idx = project.patterns.indexOfFirst { it.id == patternId }
        if (idx >= 0) {
            project.patterns[idx] = pat.copy(cols = newCols, rows = newRows, cells = newCells)
            activePattern = project.patterns[idx]
        }
        patternUndoStack.clear(); patternRedoStack.clear()
        dirty = true; patternVersion++; patternEditVersion++; patUndoVersion++
    }

    fun patBeginStroke() {
        pendingPatEdits.clear(); pendingPatPositions.clear()
    }

    fun patPaintAt(bx: Int, by: Int): Boolean {
        val pat = activePattern ?: return false
        val b = brush ?: return false
        var changed = false
        for (r in 0 until b.rows) {
            for (c in 0 until b.cols) {
                val tx = bx + if (b.hFlip) (b.cols - 1 - c) else c
                val ty = by + if (b.vFlip) (b.rows - 1 - r) else r
                if (tx < 0 || ty < 0 || tx >= pat.cols || ty >= pat.rows) continue
                val key = (tx.toLong() shl 32) or (ty.toLong() and 0xFFFFFFFFL)
                if (pendingPatPositions.contains(key)) continue
                val oldCell = pat.getCell(ty, tx)
                val word = b.blockWordAt(r, c)
                val mt = word and 0x3FF
                val hf = (word shr 10) and 1 != 0
                val vf = (word shr 11) and 1 != 0
                val bt = (word shr 12) and 0xF
                val bts = b.btsAt(r, c)
                val newCell = PatternCell(mt, bt, bts, hf, vf)
                if (oldCell == newCell) continue
                pat.setCell(ty, tx, newCell)
                pendingPatEdits.add(PatternEdit(ty, tx, oldCell, newCell))
                pendingPatPositions.add(key)
                changed = true
            }
        }
        if (changed) patternEditVersion++
        return changed
    }

    fun patEraseAt(bx: Int, by: Int): Boolean {
        val pat = activePattern ?: return false
        if (bx < 0 || by < 0 || bx >= pat.cols || by >= pat.rows) return false
        val key = (bx.toLong() shl 32) or (by.toLong() and 0xFFFFFFFFL)
        if (pendingPatPositions.contains(key)) return false
        val oldCell = pat.getCell(by, bx) ?: return false
        pat.setCell(by, bx, null)
        pendingPatEdits.add(PatternEdit(by, bx, oldCell, null))
        pendingPatPositions.add(key)
        patternEditVersion++
        return true
    }

    fun patEndStroke() {
        if (pendingPatEdits.isEmpty()) return
        val op = PatternOperation(pendingPatEdits.toList())
        patternUndoStack.add(op)
        patternRedoStack.clear()
        dirty = true; patternVersion++; patUndoVersion++
        pendingPatEdits.clear(); pendingPatPositions.clear()
    }

    fun patFloodFill(bx: Int, by: Int) {
        val pat = activePattern ?: return
        val b = brush ?: return
        if (b.rows != 1 || b.cols != 1) return
        if (bx < 0 || by < 0 || bx >= pat.cols || by >= pat.rows) return
        val targetCell = pat.getCell(by, bx)
        val word = b.blockWordAt(0, 0)
        val mt = word and 0x3FF; val hf = (word shr 10) and 1 != 0
        val vf = (word shr 11) and 1 != 0; val bt = (word shr 12) and 0xF
        val bts = b.btsAt(0, 0)
        val fillCell = PatternCell(mt, bt, bts, hf, vf)
        if (targetCell == fillCell) return
        val edits = mutableListOf<PatternEdit>()
        val visited = mutableSetOf<Long>()
        val queue = ArrayDeque<Pair<Int, Int>>()
        queue.add(Pair(bx, by))
        while (queue.isNotEmpty()) {
            val (cx, cy) = queue.removeFirst()
            val k = (cx.toLong() shl 32) or (cy.toLong() and 0xFFFFFFFFL)
            if (k in visited) continue
            if (cx < 0 || cy < 0 || cx >= pat.cols || cy >= pat.rows) continue
            val cell = pat.getCell(cy, cx)
            if (cell != targetCell) continue
            visited.add(k)
            edits.add(PatternEdit(cy, cx, cell, fillCell))
            pat.setCell(cy, cx, fillCell)
            queue.add(Pair(cx - 1, cy)); queue.add(Pair(cx + 1, cy))
            queue.add(Pair(cx, cy - 1)); queue.add(Pair(cx, cy + 1))
        }
        if (edits.isNotEmpty()) {
            patternUndoStack.add(PatternOperation(edits))
            patternRedoStack.clear()
            dirty = true; patternVersion++; patternEditVersion++; patUndoVersion++
        }
    }

    fun patSampleTile(bx: Int, by: Int) {
        val pat = activePattern ?: return
        if (bx < 0 || by < 0 || bx >= pat.cols || by >= pat.rows) return
        val cell = pat.getCell(by, bx) ?: return
        val btsMap = if (cell.bts != 0) mapOf(0L to cell.bts) else emptyMap()
        val flipBits = (if (cell.hFlip) 1 else 0) or (if (cell.vFlip) 2 else 0)
        val flipMap = if (flipBits != 0) mapOf(0L to flipBits) else emptyMap()
        brush = TileBrush(
            tiles = listOf(listOf(cell.metatile)),
            blockType = cell.blockType,
            btsOverrides = btsMap,
            flipOverrides = flipMap
        )
        tilesetSelStart = Pair(cell.metatile % 32, cell.metatile / 32)
        tilesetSelEnd = tilesetSelStart
        activeTool = EditorTool.PAINT
    }

    fun patUndo() {
        if (patternUndoStack.isEmpty()) return
        val pat = activePattern ?: return
        val op = patternUndoStack.removeAt(patternUndoStack.lastIndex)
        for (edit in op.edits.reversed()) {
            pat.setCell(edit.r, edit.c, edit.old)
        }
        patternRedoStack.add(op)
        dirty = true; patternVersion++; patternEditVersion++; patUndoVersion++
    }

    fun patRedo(): Boolean {
        if (patternRedoStack.isEmpty()) return false
        val pat = activePattern ?: return false
        val op = patternRedoStack.removeAt(patternRedoStack.lastIndex)
        for (edit in op.edits) {
            pat.setCell(edit.r, edit.c, edit.new)
        }
        patternUndoStack.add(op)
        dirty = true; patternVersion++; patternEditVersion++; patUndoVersion++
        return true
    }

    fun patReadCell(bx: Int, by: Int): PatternCell? {
        val pat = activePattern ?: return null
        return pat.getCell(by, bx)
    }

    fun patCellWord(bx: Int, by: Int): Int {
        val cell = patReadCell(bx, by) ?: return 0
        var w = cell.metatile and 0x3FF
        if (cell.hFlip) w = w or (1 shl 10)
        if (cell.vFlip) w = w or (1 shl 11)
        w = w or ((cell.blockType and 0xF) shl 12)
        return w
    }

    fun patSetCellProperties(bx: Int, by: Int, blockType: Int, bts: Int) {
        val pat = activePattern ?: return
        val old = pat.getCell(by, bx) ?: PatternCell(0, blockType = 0)
        val newCell = old.copy(blockType = blockType, bts = bts)
        if (old == newCell) return
        pat.setCell(by, bx, newCell)
        val edit = PatternEdit(bx, by, old, newCell)
        val op = PatternOperation(listOf(edit))
        patternUndoStack.add(op)
        patternRedoStack.clear()
        patUndoVersion++
        dirty = true
        patternEditVersion++
    }

    fun patSetCellPlm(bx: Int, by: Int, plmId: Int, plmParam: Int) {
        val pat = activePattern ?: return
        val old = pat.getCell(by, bx) ?: PatternCell(0, blockType = 0)
        val newCell = old.copy(plmId = plmId, plmParam = plmParam)
        if (old == newCell) return
        pat.setCell(by, bx, newCell)
        val edit = PatternEdit(bx, by, old, newCell)
        val op = PatternOperation(listOf(edit))
        patternUndoStack.add(op)
        patternRedoStack.clear()
        patUndoVersion++
        dirty = true
        patternEditVersion++
    }

    fun patRemoveCellPlm(bx: Int, by: Int) {
        patSetCellPlm(bx, by, 0, 0)
    }

    private fun selectionWord(x: Int, y: Int): Int =
        if (activeRoomLayer == RoomEditLayer.LAYER2) readLayer2BlockWord(x, y) and 0xFFF
        else readBlockWord(x, y)

    /** Embedded backgrounds contain artwork only. Never borrow foreground collision or objects. */
    internal fun selectionPattern(): TilePattern? {
        val bounds = mapSelectionBounds() ?: return null
        val background = activeRoomLayer == RoomEditLayer.LAYER2
        val cols = bounds.maxX - bounds.minX + 1
        val rows = bounds.maxY - bounds.minY + 1
        val cells = MutableList<PatternCell?>(cols * rows) { index ->
            val x = bounds.minX + index % cols
            val y = bounds.minY + index / cols
            val word = selectionWord(x, y)
            val plm = if (background) null else getPlmsAt(x, y).firstOrNull()
            PatternCell(word and 0x3FF, word ushr 12, if (background) 0 else readBts(x, y),
                word and 0x400 != 0, word and 0x800 != 0, plm?.id ?: 0, plm?.param ?: 0)
        }
        val creCount = tileGraphics?.creMetatileCount() ?: TileGraphics.CRE_METATILE_COUNT
        val tileset = currentTilesetId.takeIf { cells.any { cell -> cell != null && cell.metatile >= creCount } }
        return TilePattern("", "", cols, rows, tileset, cells)
    }

    /** Save a room selection, inferring the tileset from the selected metatiles by default. */
    fun saveSelectionAsPattern(name: String, isCre: Boolean? = null): TilePattern? {
        val selected = selectionPattern() ?: return null
        val pat = addPattern(selected.copy(
            name = name.trim().ifEmpty { "Selection" },
            tilesetId = when (isCre) {
                true -> null
                false -> currentTilesetId
                null -> selected.tilesetId
            },
        ))
        mapSelStart = null
        mapSelEnd = null
        return pat
    }

    /** Move the current selection preview without touching room tiles. */
    fun shiftSelection(dx: Int, dy: Int) {
        if (floatingSelection == null && mapSelStart != null && mapSelEnd != null) {
            beginFloatingSelectionFromMapSelection()
        }
        val floating = floatingSelection ?: return
        setFloatingSelectionPosition(floating.x + dx, floating.y + dy)
    }

    /**
     * Remove project tile-default overrides for tiles we've fixed in TilesetDefaults.
     * Lets the core config take effect so users don't need to manually clear overrides.
     */
    private fun migrateTileDefaultsToCore() {
        val fixedIndices = setOf(
            69, 70, 71, 72, 73, 89, 90, 91, 92, 95, 100, 101, 102,
            122, 123, 124, 125, 126, 127,
            150, 151, 152, 153, 154, 182, 184, 185, 186,
            187, 214, 215, 216, 217, 218, 219, 220
        )
        val keysToRemove = project.tileDefaults.keys.filter { key ->
            key.split(":").getOrNull(1)?.toIntOrNull() in fixedIndices
        }
        if (keysToRemove.isNotEmpty()) {
            keysToRemove.forEach { project.tileDefaults.remove(it) }
            dirty = true
        }
    }

    /**
     * Seed built-in patterns by extracting tile data from known vanilla ROM rooms.
     * Only adds patterns whose IDs don't already exist in the project.
     */
    fun seedBuiltInPatterns(romParser: RomParser?) {
        val builtInIds = listOf(
            "builtin_door_blue_left", "builtin_door_blue_right",
            "builtin_door_red_left", "builtin_door_red_right",
            "builtin_door_green_left", "builtin_door_green_right",
            "builtin_door_yellow_left", "builtin_door_yellow_right",
            "builtin_save_station", "builtin_energy_refill",
            "builtin_missile_refill", "builtin_chozo_statue"
        )

        // Remove all gate patterns — gates are better placed via BTS directly
        val gatePatternIds = setOf(
            "builtin_left_gate", "builtin_right_gate",
            "builtin_gate_blue_left", "builtin_gate_blue_right",
            "builtin_gate_pink_left", "builtin_gate_pink_right",
            "builtin_gate_green_left", "builtin_gate_green_right",
            "builtin_gate_yellow_left", "builtin_gate_yellow_right"
        )
        project.patterns.removeAll { it.id in gatePatternIds && it.builtIn }

        // Migrate old incorrect door patterns so they get re-seeded correctly.
        val wrongDoorRightIds = setOf(
            "builtin_door_blue_right", "builtin_door_red_right",
            "builtin_door_green_right", "builtin_door_yellow_right"
        )
        val wrongPlmIds = setOf(0xC8A6, 0xC88E, 0xC876, 0xC85E)
        project.patterns.removeAll { pat ->
            pat.id in wrongDoorRightIds && pat.builtIn &&
                pat.cells.any { it != null && it.plmId in wrongPlmIds }
        }

        // Migrate old placeholder station/chozo patterns (wrong dimensions or generic tiles)
        val stationChozoIds = setOf("builtin_energy_refill", "builtin_missile_refill", "builtin_chozo_statue")
        project.patterns.removeAll { pat ->
            pat.id in stationChozoIds && pat.builtIn && (pat.rows != 3 || pat.cols != 3)
        }

        // Migrate save station: updated to use CRE tiles 89/91 instead of 0xFF placeholders
        project.patterns.removeAll { pat ->
            pat.id == "builtin_save_station" && pat.builtIn &&
                (pat.cols != 2 || pat.rows != 5 || pat.cells.firstOrNull()?.metatile != 89)
        }

        // Migrate energy/missile refill patterns: wrong PLM param, non-null bottom corners,
        // or wrong block types (middle/bottom rows must be solid 0x8 to match vanilla)
        val refillIds = setOf("builtin_energy_refill", "builtin_missile_refill")
        project.patterns.removeAll { pat ->
            pat.id in refillIds && pat.builtIn && (
                pat.cells.any { it != null && it.plmParam == 0x8000 } ||
                (pat.cells.size == 9 && pat.cells[6] != null) ||
                (pat.cells.size == 9 && pat.cells[4]?.blockType == 0x0)
            )
        }

        val existing = project.patterns.map { it.id }.toSet()
        if (builtInIds.all { it in existing }) return

        if (romParser == null) return

        fun addBuiltIn(id: String, name: String, cols: Int, rows: Int, cells: List<PatternCell?>,
                       tilesetId: Int? = null, noFlip: Boolean = false) {
            if (id in existing) return
            val pat = TilePattern(id, name, cols, rows, tilesetId, cells.toMutableList(),
                builtIn = true, noFlip = noFlip)
            project.patterns.add(pat)
        }

        // Door helper: 1x4 door transition tiles with door cap PLM on top cell.
        // CRE tiles 0x040 (top/bottom) and 0x060 (middle), block type 0x9,
        // BTS defaults to 0x00 (user must set correct door index per room).
        // Left-side doors have hFlip=true, right-side have hFlip=false.
        fun doorPatternCells(capPlmId: Int, hFlip: Boolean): List<PatternCell> = listOf(
            PatternCell(0x040, blockType = 0x9, bts = 0x00, hFlip = hFlip, plmId = capPlmId, plmParam = 0x0000),
            PatternCell(0x060, blockType = 0x9, bts = 0x00, hFlip = hFlip),
            PatternCell(0x060, blockType = 0x9, bts = 0x00, hFlip = hFlip, vFlip = true),
            PatternCell(0x040, blockType = 0x9, bts = 0x00, hFlip = hFlip, vFlip = true)
        )

        try {
            // ── Doors: all colors, left and right facing ──
            // Door PLM headers are 6 bytes (3 pointers: setup, open, close),
            // so Left→Right offset is +6, NOT +4.
            // Left (on left wall): Blue 0xC8A2, Red 0xC88A, Green 0xC872, Yellow 0xC85A
            // Right (on right wall): Blue 0xC8A8, Red 0xC890, Green 0xC878, Yellow 0xC860
            addBuiltIn("builtin_door_blue_left",   "Door: Blue (Left)",   1, 4, doorPatternCells(0xC8A2, true), noFlip = true)
            addBuiltIn("builtin_door_blue_right",  "Door: Blue (Right)",  1, 4, doorPatternCells(0xC8A8, false), noFlip = true)
            addBuiltIn("builtin_door_red_left",    "Door: Red (Left)",    1, 4, doorPatternCells(0xC88A, true), noFlip = true)
            addBuiltIn("builtin_door_red_right",   "Door: Red (Right)",   1, 4, doorPatternCells(0xC890, false), noFlip = true)
            addBuiltIn("builtin_door_green_left",  "Door: Green (Left)",  1, 4, doorPatternCells(0xC872, true), noFlip = true)
            addBuiltIn("builtin_door_green_right", "Door: Green (Right)", 1, 4, doorPatternCells(0xC878, false), noFlip = true)
            addBuiltIn("builtin_door_yellow_left", "Door: Yellow (Left)", 1, 4, doorPatternCells(0xC85A, true), noFlip = true)
            addBuiltIn("builtin_door_yellow_right","Door: Yellow (Right)", 1, 4, doorPatternCells(0xC860, false), noFlip = true)

            // ── Save Station: 2x5, CRE tiles 89 (solid top/bottom) + 91 (air BG).
            // PLM on bottom-left (row 4, col 0). PLM renders animated graphic at runtime.
            addBuiltIn("builtin_save_station", "Save Station", 2, 5, listOf(
                PatternCell(89, blockType = 0x8, bts = 4),
                PatternCell(89, blockType = 0x8, bts = 4, hFlip = true),
                PatternCell(91, blockType = 0x0),
                PatternCell(91, blockType = 0x0, hFlip = true),
                PatternCell(91, blockType = 0x0),
                PatternCell(91, blockType = 0x0, hFlip = true),
                PatternCell(91, blockType = 0x0),
                PatternCell(91, blockType = 0x0, hFlip = true),
                PatternCell(89, blockType = 0x8, bts = 4, vFlip = true, plmId = 0xB76F, plmParam = 0x8000),
                PatternCell(89, blockType = 0x8, bts = 4, hFlip = true, vFlip = true),
            ))

            for (plmId in listOf(0xB6DF, 0xB6EB)) {
                val pattern = requireNotNull(stationPattern(plmId))
                addBuiltIn(pattern.id, pattern.name, pattern.cols, pattern.rows, pattern.cells)
            }

            // ── Chozo Statue: 3x3, CRE chozo statue tiles ──
            addBuiltIn("builtin_chozo_statue", "Chozo Statue", 3, 3, listOf(
                PatternCell(0x044, blockType = 0x0),
                PatternCell(0x045),
                PatternCell(0x046),
                PatternCell(0x064),
                PatternCell(0x065),
                PatternCell(0x066),
                PatternCell(0x047),
                PatternCell(0x048),
                PatternCell(0x049),
            ))
        } catch (e: Exception) {
            logHistory.log("Failed to seed some built-in patterns: ${e.message}")
        }

        dirty = true
        patternVersion++
    }

    fun getSelectedPatch(): SmPatch? = project.patches.find { it.id == selectedPatchId }

    /** Find an existing patch by configType, or create and add one. Used by Enemy/Boss tabs. */
    fun findOrCreateConfigPatch(configType: String): SmPatch {
        seedDefaultPatches(forceRefreshBundled = true)
        val existing = project.patches.find { it.configType == configType }
        if (existing != null) return existing
        val patch = SmPatch(
            id = configType,
            name = configType.replace("_", " ").replaceFirstChar { it.uppercase() },
            configType = configType,
            enabled = true,
        )
        project.patches.add(patch)
        markDirty()
        return patch
    }

    private var patchesSeeded = false

    /** Ensure all default patches exist; loads bundled IPS + hardcoded hex demos. Idempotent. */
    fun seedDefaultPatches(forceRefreshBundled: Boolean = false) {
        if (patchesSeeded && !forceRefreshBundled) return
        patchesSeeded = true
        // Remove legacy/duplicate patches from old configs
        val removed = project.patches.removeAll { it.id in LEGACY_PATCH_IDS }
        if (removed) {
            if (selectedPatchId in LEGACY_PATCH_IDS) selectedPatchId = null
            patchVersion++
        }

        val existingIds = project.patches.map { it.id }.toSet()
        var added = 0
        var refreshed = 0

        // Collect patches in desired display order: config → hardcoded → bundled IPS
        val ordered = mutableListOf<SmPatch>()

        // 1. GUI config patches (featured at top)
        for (guiPatch in GUI_CONFIG_PATCHES) {
            if (guiPatch.id !in existingIds) {
                ordered.add(SmPatch(
                    id = guiPatch.id,
                    name = guiPatch.name,
                    description = guiPatch.description,
                    enabled = guiPatch.enabled,
                    writes = mutableListOf(),
                    configType = guiPatch.configType,
                    configValue = guiPatch.configValue
                ))
            } else {
                project.patches.find { it.id == guiPatch.id }?.let { existing ->
                    if (existing.name != guiPatch.name || existing.description != guiPatch.description) {
                        existing.name = guiPatch.name
                        existing.description = guiPatch.description
                        refreshed++
                    }
                }
            }
        }

        // 2. Hardcoded hex-tweak patches (popular ones first via list order)
        for (def in withVanillaHexPatchPreconditions(HARDCODED_PATCHES)) {
            if (def.id !in existingIds) {
                ordered.add(def.copy(writes = def.writes.toMutableList()))
            } else {
                project.patches.find { it.id == def.id }?.let { existing ->
                    existing.name = def.name
                    existing.description = def.description
                    if (SuitPatches.upgradeLegacyWrites(existing, def)) {
                        refreshed++
                    }
                    if (SaveLoadHeatProtectionPatch.upgradeLegacyWrites(existing, def)) {
                        refreshed++
                    }
                    if (existing.exclusiveGroup != def.exclusiveGroup) {
                        existing.exclusiveGroup = def.exclusiveGroup
                        refreshed++
                    }
                    if (existing.incompatiblePatchIds != def.incompatiblePatchIds) {
                        existing.incompatiblePatchIds.clear()
                        existing.incompatiblePatchIds.addAll(def.incompatiblePatchIds)
                        refreshed++
                    }
                    val expectedByWrite = def.writes.associateBy { it.offset to it.bytes }
                    var expectedChanged = false
                    for (index in existing.writes.indices) {
                        val current = existing.writes[index]
                        val expected = expectedByWrite[current.offset to current.bytes]?.expectedBytes
                        if (current.expectedBytes != expected && expected != null) {
                            existing.writes[index] = current.copy(expectedBytes = expected.toList())
                            expectedChanged = true
                        }
                    }
                    if (expectedChanged) refreshed++
                }
            }
        }

        // 3. Bundled IPS patches
        try {
            for (patch in PatchRepository.loadBundledPatches()) {
                if (patch.id !in existingIds) {
                    ordered.add(patch)
                } else {
                    // Bundled IPS patches are source-controlled resources. Refresh existing
                    // project copies so iterative bundled patch development is not trapped
                    // behind stale serialized write lists.
                    project.patches.find { it.id == patch.id }?.let {
                        it.name = patch.name
                        it.description = patch.description
                        if (it.configType != patch.configType) {
                            it.configType = patch.configType
                            refreshed++
                        }
                        if (it.exclusiveGroup != patch.exclusiveGroup) {
                            it.exclusiveGroup = patch.exclusiveGroup
                            refreshed++
                        }
                        if (it.incompatiblePatchIds != patch.incompatiblePatchIds) {
                            it.incompatiblePatchIds.clear()
                            it.incompatiblePatchIds.addAll(patch.incompatiblePatchIds)
                            refreshed++
                        }
                        if (it.customItems != patch.customItems) {
                            it.customItems.clear()
                            it.customItems.addAll(patch.customItems.map { customItem -> customItem.copy() })
                            refreshed++
                        }
                        if (it.compatibleRomHashes != patch.compatibleRomHashes) {
                            it.compatibleRomHashes.clear()
                            it.compatibleRomHashes.addAll(patch.compatibleRomHashes)
                            refreshed++
                        }
                        if (it.resources != patch.resources) {
                            it.resources.clear()
                            it.resources.addAll(patch.resources.map { resource -> resource.copy() })
                            refreshed++
                        }
                        val oldHash = bytesSha256(it.writes.flatMap { write -> write.bytes })
                        val newHash = bytesSha256(patch.writes.flatMap { write -> write.bytes })
                        if (oldHash != newHash || it.writes.size != patch.writes.size) {
                            it.writes.clear()
                            it.writes.addAll(patch.writes.map { write ->
                                PatchWrite(write.offset, write.bytes.toList(), write.expectedBytes?.toList())
                            })
                            refreshed++
                            if (patch.id.startsWith("bundled_spider_ball")) {
                                logHistory.log("[PATCH-SEED] Refreshed Spider Ball bundled writes: ${patch.writes.size} records, sha256=$newHash")
                            }
                        } else {
                            val expectedByWrite = patch.writes.associateBy { write -> write.offset to write.bytes }
                            var expectedChanged = false
                            for (index in it.writes.indices) {
                                val current = it.writes[index]
                                val expected = expectedByWrite[current.offset to current.bytes]?.expectedBytes
                                if (current.expectedBytes != expected && expected != null) {
                                    it.writes[index] = current.copy(expectedBytes = expected.toList())
                                    expectedChanged = true
                                }
                            }
                            if (expectedChanged) refreshed++
                        }
                    }
                }
            }
        } catch (e: Exception) {
            logHistory.log("Failed to load bundled patches: ${e.message}")
        }

        // Insert new patches at position 0 so they appear before any user patches
        if (ordered.isNotEmpty()) {
            project.patches.addAll(0, ordered)
            added = ordered.size
        }

        val autoEnabled = enableConfiguredDedicatedEditorPatches()

        if (added > 0 || refreshed > 0 || autoEnabled > 0) { patchVersion++ }
    }

    private fun enableConfiguredDedicatedEditorPatches(): Int {
        var count = 0
        for (patch in project.patches) {
            if (patch.enabled) continue
            if (patch.configType !in DEDICATED_EDITOR_CONFIG_TYPES) continue
            if (patch.configData.isNullOrEmpty()) continue

            setPatchEnabled(patch, true)
            count++
        }
        if (count > 0) {
            dirty = true
            logHistory.log("[PATCH-SEED] Enabled $count configured enemy/boss patch(es) for export")
        }
        return count
    }

    // ─── Tile selection ─────────────────────────────────────────

    fun selectMetatile(index: Int, gridCols: Int = 32) {
        tilesetSelStart = Pair(index % gridCols, index / gridCols)
        tilesetSelEnd = tilesetSelStart
        mapSelStart = null
        mapSelEnd = null
        floatingSelection = null
        val eff = getEffectiveTileDefault(currentTilesetId, index)
        brush = TileBrush.single(index, eff.blockType, eff.bts)
        warnForTerrainTile(index, tileGraphics)
    }

    fun beginTilesetDrag(col: Int, row: Int) {
        tilesetSelStart = Pair(col, row)
        tilesetSelEnd = Pair(col, row)
    }

    fun updateTilesetDrag(col: Int, row: Int) {
        tilesetSelEnd = Pair(col, row)
    }

    /** Finalize rectangle selection → build multi-tile brush with per-tile defaults. */
    fun endTilesetDrag(gridCols: Int) {
        val s = tilesetSelStart ?: return
        val e = tilesetSelEnd ?: return
        mapSelStart = null
        mapSelEnd = null
        floatingSelection = null
        val c0 = minOf(s.first, e.first)
        val c1 = maxOf(s.first, e.first)
        val r0 = minOf(s.second, e.second)
        val r1 = maxOf(s.second, e.second)
        val tiles = (r0..r1).map { r ->
            (c0..c1).map { c -> r * gridCols + c }
        }

        val btOverrides = mutableMapOf<Long, Int>()
        val btsOverrides = mutableMapOf<Long, Int>()
        for ((ri, row) in tiles.withIndex()) {
            for ((ci, meta) in row.withIndex()) {
                val key = (ri.toLong() shl 32) or (ci.toLong() and 0xFFFFFFFFL)
                val eff = getEffectiveTileDefault(currentTilesetId, meta)
                btOverrides[key] = eff.blockType
                if (eff.bts != 0) btsOverrides[key] = eff.bts
            }
        }
        val primaryIdx = tiles.first().first()
        val primaryEff = getEffectiveTileDefault(currentTilesetId, primaryIdx)
        val fallbackBlockType = primaryEff.blockType

        brush = TileBrush(
            tiles = tiles,
            blockType = fallbackBlockType,
            blockTypeOverrides = btOverrides,
            btsOverrides = btsOverrides
        )
        tiles.flatten().firstOrNull { com.supermetroid.editor.rom.RoomTerrainDiagnostics.isRuntimeItemMetatile(it) }
            ?.let { warnForTerrainTile(it, tileGraphics) }
    }

    fun toggleHFlip() {
        if (activePattern?.noFlip == true) return
        brush = brush?.copy(hFlip = !brush!!.hFlip)
    }
    fun toggleVFlip() {
        if (activePattern?.noFlip == true) return
        brush = brush?.copy(vFlip = !brush!!.vFlip)
    }

    fun flipOrCaptureH() {
        if (activeTool == EditorTool.SELECT && mapSelStart != null && mapSelEnd != null) beginFloatingSelectionFromMapSelection()
        toggleHFlip()
    }
    fun flipOrCaptureV() {
        if (activeTool == EditorTool.SELECT && mapSelStart != null && mapSelEnd != null) beginFloatingSelectionFromMapSelection()
        toggleVFlip()
    }
    fun rotateOrCapture() {
        if (activeTool == EditorTool.SELECT && mapSelStart != null && mapSelEnd != null) beginFloatingSelectionFromMapSelection()
        rotateClockwise()
    }

    fun rotateClockwise() {
        if (activePattern?.noFlip == true) return
        val b = brush ?: return
        val graphics = tileGraphics ?: run {
            if (testMode) {
                brush = b.rotatedClockwise()
                clampFloatingSelectionToRoom()
            } else {
                postStatus("Rotation blocked: load a room tileset before rotating tiles.")
            }
            return
        }
        val protectedMetatiles = buildSet {
            b.tiles.forEach(::addAll)
            project.patterns.asSequence()
                .filter { it.tilesetId == null || it.tilesetId == currentTilesetId }
                .flatMap { it.cells.asSequence() }
                .filterNotNull()
                .forEach { add(it.metatile and 0x03FF) }
            project.tileDefaults.keys.forEach { key ->
                val separator = key.indexOf(':')
                if (separator > 0 && key.substring(0, separator).toIntOrNull() == currentTilesetId) {
                    key.substring(separator + 1).toIntOrNull()?.let { add(it and 0x03FF) }
                }
            }
            val level = workingLevelData
            if (level != null && level.size >= 2) {
                val layer1Bytes = (level[0].toInt() and 0xFF) or
                    ((level[1].toInt() and 0xFF) shl 8)
                val blockCount = layer1Bytes / 2
                for (index in 0 until blockCount) {
                    val offset = 2 + index * 2
                    if (offset + 1 >= level.size) break
                    val word = (level[offset].toInt() and 0xFF) or
                        ((level[offset + 1].toInt() and 0xFF) shl 8)
                    add(word and 0x03FF)
                }
                val layer2Start = 2 + layer1Bytes + blockCount
                for (index in 0 until blockCount) {
                    val offset = layer2Start + index * 2
                    if (offset + 1 >= level.size) break
                    val word = (level[offset].toInt() and 0xFF) or
                        ((level[offset + 1].toInt() and 0xFF) shl 8)
                    add(word and 0x03FF)
                }
            }
        }
        val allocator = RoomTileRotationAllocator(graphics, protectedMetatiles)
        val rotated = allocator.rotateBrush(b)
        if (rotated == null) {
            allocator.restoreOriginals()
            postStatus("Rotation blocked: ${allocator.failureReason ?: "the tileset cannot represent this quarter-turn"}.")
            return
        }
        if (!persistRoomTileRotationResources(allocator)) return
        brush = rotated
        clampFloatingSelectionToRoom()
    }

    private fun persistRoomTileRotationResources(allocator: RoomTileRotationAllocator): Boolean {
        if (!allocator.changedAreaGraphics && !allocator.changedAreaMetatiles) return true

        val requiredKinds = buildList {
            if (allocator.changedAreaGraphics) add(AsmTilesetGraphicsKind.AREA_TILES)
            if (allocator.changedAreaMetatiles) add(AsmTilesetGraphicsKind.AREA_METATILES)
        }
        val blocked = requiredKinds.firstOrNull { !tilesetGraphicsEditingStatus(it, currentTilesetId).editable }
        if (blocked != null) {
            val detail = tilesetGraphicsEditingStatus(blocked, currentTilesetId).message
            allocator.restoreOriginals()
            postStatus("Rotation blocked: ${detail ?: "this tileset resource is read-only"}.")
            return false
        }

        val newGraphics = allocator.currentAreaGraphics()
        val newMetatiles = allocator.currentAreaMetatiles()
        var graphicsSaved = false
        if (allocator.changedAreaGraphics) {
            if (newGraphics == null || !saveTilesetGraphicsOverride(
                    AsmTilesetGraphicsKind.AREA_TILES,
                    newGraphics,
                    currentTilesetId,
                )
            ) {
                pendingTilesetAssetRelocation = null
                allocator.restoreOriginals()
                postStatus("Rotation blocked: the generated 8x8 tile graphics could not be saved.")
                return false
            }
            graphicsSaved = true
        }
        if (allocator.changedAreaMetatiles) {
            if (newMetatiles == null || !saveTilesetGraphicsOverride(
                    AsmTilesetGraphicsKind.AREA_METATILES,
                    newMetatiles,
                    currentTilesetId,
                )
            ) {
                pendingTilesetAssetRelocation = null
                allocator.restoreOriginals()
                if (graphicsSaved) {
                    allocator.originalAreaGraphics?.let {
                        saveTilesetGraphicsOverride(AsmTilesetGraphicsKind.AREA_TILES, it, currentTilesetId)
                    }
                }
                currentRomParser?.let(::reloadCurrentRoomTileGraphics)
                postStatus("Rotation blocked: the generated metatile definitions could not be saved.")
                return false
            }
        }

        if (editorTilesetId == currentTilesetId) {
            editorTileGraphics?.let { editorGraphics ->
                if (allocator.changedAreaGraphics) newGraphics?.let(editorGraphics::applyCustomVarGfx)
                if (allocator.changedAreaMetatiles) newMetatiles?.let(editorGraphics::applyCustomVarTileTable)
            }
        }
        return true
    }

    fun setBlockType(type: Int) { brush = brush?.copy(blockType = type) }

    /** Update hover info when mouse moves on map. */
    fun updateHover(bx: Int, by: Int) {
        hoverBlockX = bx; hoverBlockY = by
        hoverTileWord = if (bx >= 0 && by >= 0) {
            if (activeRoomLayer == RoomEditLayer.LAYER2) readLayer2BlockWord(bx, by) else readBlockWord(bx, by)
        } else 0
    }

    /** Sample (eyedropper): pick the tile at (bx, by) from the map as the current brush. */
    fun sampleTile(bx: Int, by: Int, gridCols: Int = 32) {
        if (bx < 0 || by < 0 || bx >= workingBlocksWide || by >= workingBlocksTall) return
        val word = if (activeRoomLayer == RoomEditLayer.LAYER2) readLayer2BlockWord(bx, by) else readBlockWord(bx, by)
        val metatileIdx = word and 0x3FF
        val hf = (word shr 10) and 1 != 0
        val vf = (word shr 11) and 1 != 0
        val bt = if (activeRoomLayer == RoomEditLayer.LAYER2) 0x8 else (word shr 12) and 0xF
        val sampledBts = if (activeRoomLayer == RoomEditLayer.LAYER2) 0 else readBts(bx, by)
        val btsMap = if (sampledBts != 0) mapOf(0L to sampledBts) else emptyMap()
        brush = TileBrush(tiles = listOf(listOf(metatileIdx)), blockType = bt,
            flipOverrides = mapOf(0L to ((if (hf) 1 else 0) or (if (vf) 2 else 0))), btsOverrides = btsMap)
        floatingSelection = null
        tilesetSelStart = Pair(metatileIdx % gridCols, metatileIdx / gridCols)
        tilesetSelEnd = tilesetSelStart
        // Capture palette row from the sampled metatile's first sub-tile
        val tg = editorTileGraphics
        if (tg != null) {
            val palRows = tg.getMetatilePalettes(metatileIdx)
            sampledPaletteRow = palRows.firstOrNull() ?: -1
            // Read the pixel's palette color index at the click position within the metatile
            val px = (bx * 16) % 16  // sub-pixel position defaults to top-left
            val py = (by * 16) % 16
            sampledPaletteCol = tg.readMetatilePixel(metatileIdx, px, py).coerceIn(0, 15)
            roomPaletteSamplePending = sampledPaletteRow >= 0
        }
        activeTool = EditorTool.PAINT
    }

    private fun mapSelectionBounds(): MapSelectionBounds? {
        val s = mapSelStart ?: return null
        val e = mapSelEnd ?: return null
        if (workingBlocksWide <= 0 || workingBlocksTall <= 0) return null
        return MapSelectionBounds(
            minX = minOf(s.first, e.first).coerceIn(0, workingBlocksWide - 1),
            minY = minOf(s.second, e.second).coerceIn(0, workingBlocksTall - 1),
            maxX = maxOf(s.first, e.first).coerceIn(0, workingBlocksWide - 1),
            maxY = maxOf(s.second, e.second).coerceIn(0, workingBlocksTall - 1),
        )
    }

    /**
     * Metadata shared by every tile in the current map selection. A null block
     * type or BTS means that property is heterogeneous across the selection.
     */
    internal fun mapSelectionProperties(): MapSelectionProperties? {
        val bounds = mapSelectionBounds() ?: return null
        val firstWord = readBlockWord(bounds.minX, bounds.minY)
        val firstBlockType = (firstWord ushr 12) and 0xF
        val firstBts = readBts(bounds.minX, bounds.minY)
        var blockTypeIsCommon = true
        var btsIsCommon = true

        for (by in bounds.minY..bounds.maxY) {
            for (bx in bounds.minX..bounds.maxX) {
                if (((readBlockWord(bx, by) ushr 12) and 0xF) != firstBlockType) {
                    blockTypeIsCommon = false
                }
                if (readBts(bx, by) != firstBts) btsIsCommon = false
            }
        }

        return MapSelectionProperties(
            minX = bounds.minX,
            minY = bounds.minY,
            maxX = bounds.maxX,
            maxY = bounds.maxY,
            tileCount = (bounds.maxX - bounds.minX + 1) * (bounds.maxY - bounds.minY + 1),
            metatile = firstWord and 0x3FF,
            blockType = firstBlockType.takeIf { blockTypeIsCommon },
            bts = firstBts.takeIf { btsIsCommon },
        )
    }

    private fun brushFromMapSelection(bounds: MapSelectionBounds): TileBrush {
        val rows = mutableListOf<List<Int>>()
        val btsMap = mutableMapOf<Long, Int>()
        val btMap = mutableMapOf<Long, Int>()
        val flipMap = mutableMapOf<Long, Int>()
        for (by in bounds.minY..bounds.maxY) {
            val row = mutableListOf<Int>()
            for (bx in bounds.minX..bounds.maxX) {
                val word = selectionWord(bx, by)
                row.add(word and 0x3FF)
                val r = by - bounds.minY
                val c = bx - bounds.minX
                val key = (r.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL)
                val tileH = (word shr 10) and 1
                val tileV = (word shr 11) and 1
                if (tileH != 0 || tileV != 0) {
                    flipMap[key] = tileH or (tileV shl 1)
                }
                val bt = (word shr 12) and 0xF
                if (r != 0 || c != 0) btMap[key] = bt
                val bts = if (activeRoomLayer == RoomEditLayer.LAYER2) 0 else readBts(bx, by)
                if (bts != 0) btsMap[key] = bts
            }
            rows.add(row)
        }
        val primaryBt = (selectionWord(bounds.minX, bounds.minY) shr 12) and 0xF
        return TileBrush(
            tiles = rows,
            blockType = primaryBt,
            blockTypeOverrides = btMap,
            btsOverrides = btsMap,
            flipOverrides = flipMap
        )
    }

    /** Paint, the context menu and Copy all produce a reusable brush. */
    fun captureMapSelection(): Boolean {
        val bounds = mapSelectionBounds() ?: return false
        selectPattern(null)
        if (bounds.minX == bounds.maxX && bounds.minY == bounds.maxY) {
            sampleTile(bounds.minX, bounds.minY)
        } else {
            brush = brushFromMapSelection(bounds)
        }
        mapSelStart = null
        mapSelEnd = null
        floatingSelection = null
        activeTool = EditorTool.PAINT
        return true
    }

    fun copyMapSelectionToBrush(): Boolean = captureMapSelection()

    /** Lift the current selection into a floating preview. This does not modify room tiles. */
    fun beginFloatingSelectionFromMapSelection(): Boolean {
        val bounds = mapSelectionBounds() ?: return false
        brush = brushFromMapSelection(bounds)
        mapSelStart = null
        mapSelEnd = null
        activeTool = EditorTool.SELECT
        setFloatingSelectionPosition(bounds.minX, bounds.minY)
        return true
    }

    fun beginFloatingSelectionFromBrushAt(x: Int, y: Int): Boolean {
        if (brush == null) return false
        mapSelStart = null
        mapSelEnd = null
        activeTool = EditorTool.SELECT
        setFloatingSelectionPosition(x, y)
        return true
    }

    private fun clampedFloatingPosition(x: Int, y: Int, b: TileBrush): FloatingMapSelection =
        clampTileStampPosition(x, y, workingBlocksWide, workingBlocksTall, b.cols, b.rows)

    private fun clampFloatingSelectionToRoom() {
        val floating = floatingSelection ?: return
        val b = brush ?: return
        floatingSelection = clampedFloatingPosition(floating.x, floating.y, b)
    }

    fun setFloatingSelectionPosition(x: Int, y: Int) {
        val b = brush ?: return
        floatingSelection = clampedFloatingPosition(x, y, b)
    }

    fun commitFloatingSelection(): Boolean {
        val floating = floatingSelection ?: return false
        if (brush == null) return false
        if (!allowOrQueueLayoutEdit { commitFloatingSelection() }) return false
        beginStroke()
        val changed = paintAt(floating.x, floating.y)
        val committed = endStroke()
        if (!committed) return false
        floatingSelection = null
        activeTool = EditorTool.SELECT
        return changed
    }

    fun cancelFloatingSelection(): Boolean {
        if (floatingSelection == null) return false
        floatingSelection = null
        return true
    }

    // ─── Project lifecycle ──────────────────────────────────────

    internal fun initForProject(file: File, loaded: SmEditProject) {
        autoCreditsProblem = null
        resetProjectHistory()
        layouts.reset()
        roomReskinUndo.clear()
        roomReskinRedo.clear()
        sourceRomData = null
        sourceRoomCatalog = null
        projectRoomWorkspaceParser = null
        workspaceRooms = null
        projectFilePath = file.absolutePath
        project = loaded
        invalidateAsmTilesetState()
        resetForLoadedProject(seedPatches = true)
        logHistory.log("Loaded project: ${file.absolutePath} (${project.rooms.size} rooms, ${project.patches.size} patches)")
    }

    fun initForRom(romPath: String) {
        // Programmatic/in-memory callers may not have persisted their ROM yet.
        // Desktop NEW/OPEN resolves a project explicitly via ProjectLifecycle.
        val file = File(romPath).resolveSibling("${File(romPath).nameWithoutExtension}.smedit")
        val loaded = if (file.isFile) ProjectFileService.loadProject(file).also {
            ProjectLifecycle.verify(it, File(it.romPath))
        } else SmEditProject(romPath = romPath)
        initForProject(file, loaded)
    }

    fun initForReadOnlyRom(romPath: String) {
        resetProjectHistory()
        layouts.reset()
        roomReskinUndo.clear()
        roomReskinRedo.clear()
        sourceRomData = null
        sourceRoomCatalog = null
        projectRoomWorkspaceParser = null
        workspaceRooms = null
        projectFilePath = ""
        project = SmEditProject(romPath = romPath)
        invalidateAsmTilesetState()
        resetForLoadedProject(seedPatches = true)
    }

    /**
     * Rebuild an isolated parser containing project-owned rooms. The input ROM
     * bytes remain untouched; [ProjectNewRoom.previewRoomId] is only the address
     * of this workspace representation.
     */
    fun prepareWorkspaceParser(sourceParser: RomParser? = null): RomParser {
        if (sourceParser != null) {
            sourceRomData = sourceParser.copyRomData()
            sourceRoomCatalog = sourceParser.roomCatalog
        }
        val source = sourceRomData ?: sourceParser?.copyRomData()
            ?: error("No source ROM is available for the room workspace")
        val data = source.copyOf()
        val result = ProjectNewRoomMaterializer(
            project = project,
            parser = RomParser(data),
            romData = data,
            onLog = logHistory::log,
            allowUnresolvedArrivals = true,
            previewOnly = true,
        ).materialize()

        val oldToNew = linkedMapOf<Int, Int>()
        val oldDoorToNew = linkedMapOf<Int, Int>()
        for (room in project.newRooms) {
            val allocated = result.roomIdsByProjectId.getValue(room.id)
            if (room.previewRoomId != 0 && room.previewRoomId != allocated) {
                oldToNew[room.previewRoomId] = allocated
            }
            if (room.previewRoomId != allocated) {
                room.previewRoomId = allocated
                dirty = true
            }
            val doorPointers = result.doorDefPtrsByProjectId[room.id].orEmpty()
            room.previewDoorDefPtrs.zip(doorPointers).forEach { (oldPointer, newPointer) ->
                if (oldPointer != 0 && oldPointer != newPointer) oldDoorToNew[oldPointer] = newPointer
            }
            if (room.previewDoorDefPtrs != doorPointers) {
                room.previewDoorDefPtrs.clear()
                room.previewDoorDefPtrs.addAll(doorPointers)
                dirty = true
            }
        }
        if (oldToNew.isNotEmpty() || oldDoorToNew.isNotEmpty()) {
            fun remapCondition(condition: ProjectRoomStateCondition): ProjectRoomStateCondition = condition.copy(
                argument = if (
                    condition.argumentKind == com.supermetroid.editor.data.ProjectRoomStateConditionArgumentKind.DOOR_POINTER
                ) condition.argument?.let { oldDoorToNew[it] ?: it } else condition.argument,
                children = condition.children.map(::remapCondition),
            )
            val remapped = linkedMapOf<String, RoomEdits>()
            for ((key, edits) in project.rooms) {
                val oldId = key.toIntOrNull(16)
                val newId = oldId?.let { oldToNew[it] } ?: oldId
                val mappedDoors = edits.doorChanges.mapTo(mutableListOf()) { change ->
                    change.copy(destRoomPtr = oldToNew[change.destRoomPtr] ?: change.destRoomPtr)
                }
                val mappedSpawns = edits.saveStationSpawns.mapTo(mutableListOf()) { spawn ->
                    spawn.copy(
                        roomId = oldToNew[spawn.roomId] ?: spawn.roomId,
                        doorPtr = oldDoorToNew[spawn.doorPtr] ?: spawn.doorPtr,
                    )
                }
                val mappedStates = edits.states.mapTo(mutableListOf()) { state ->
                    state.copy(
                        condition = remapCondition(state.condition),
                        doorFxChanges = state.doorFxChanges.entries.associateTo(linkedMapOf()) { (doorKey, change) ->
                            val oldPointer = doorKey.toIntOrNull(16)
                            val newPointer = oldPointer?.let { oldDoorToNew[it] ?: it }
                            (newPointer?.toString(16)?.uppercase()?.padStart(4, '0') ?: doorKey) to change
                        },
                    )
                }
                val mappedEdits = edits.copy(
                    roomId = newId ?: edits.roomId,
                    states = mappedStates,
                    doorChanges = mappedDoors,
                    saveStationSpawns = mappedSpawns,
                )
                remapped[project.roomKey(mappedEdits.roomId)] = mappedEdits
            }
            project.rooms.clear()
            project.rooms.putAll(remapped)
        }
        val workspaceCatalog = sourceRoomCatalog?.let { catalog ->
            val rooms = (catalog.rooms + projectRoomInfos()).distinctBy { it.getRoomIdAsInt() }.toMutableStateList()
            workspaceRooms = rooms
            catalog.copy(
                rooms = rooms,
                discoveredRoomCount = catalog.discoveredRoomCount + project.newRooms.size,
            )
        }
        return RomParser(data, workspaceCatalog).also { projectRoomWorkspaceParser = it }
    }

    fun projectRoomInfos(): List<RoomInfo> = project.newRooms.map { room ->
        RoomInfo(
            id = "0x${room.previewRoomId.toString(16).uppercase().padStart(4, '0')}",
            handle = room.handle,
            name = room.name,
            comment = "Project-owned ${room.origin.name.lowercase()} room",
        )
    }

    /** Update display metadata without reloading the canvas or changing door and source identities. */
    internal fun renameProjectRoom(projectRoomId: String, input: String): Boolean {
        val room = project.newRooms.firstOrNull { it.id == projectRoomId } ?: return false
        val name = input.trim()
        if (name.isEmpty() || '\n' in name || '\r' in name || name == room.name) return false
        room.name = name
        workspaceRooms?.let { rooms ->
            val index = rooms.indexOfFirst { it.handle == room.handle && it.getRoomIdAsInt() == room.previewRoomId }
            if (index >= 0) rooms[index] = rooms[index].copy(name = name)
        }
        _roomEditOrder[room.previewRoomId] = ++_editCounter
        saves.recordDirty(true, affectsBuild = false)
        return true
    }

    /** Every visual map consumer sees authored ASM first, with legacy project overlays applied until migration. */
    internal fun effectiveProjectMinimapData(parser: RomParser, area: Int): Pair<MinimapData, MapStationData> {
        val minimaps = asmPlmSourceBridge?.minimaps
        if (project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE && minimaps?.isAvailable() == true) {
            val view = minimaps.effectiveView(area, project)
            require(view.editable) { view.problem ?: "The area map source is ASM-only." }
            return requireNotNull(view.map) to requireNotNull(view.stations)
        }
        return effectiveMinimapData(parser, project, area) to effectiveMapStationData(parser, project, area)
    }

    /** Create a complete project-owned room seed. Call [prepareWorkspaceParser] afterwards. */
    fun createNewRoom(request: NewRoomCreationRequest, romParser: RomParser): ProjectNewRoom {
        if (request.cloneCurrentRoom) require(currentRomParser === romParser) {
            "The room workspace changed. Reopen the room before cloning it."
        }
        val room = createProjectRoom(request, romParser)
        dirty = true
        editVersion++
        val mode = when {
            request.imported != null -> "imported"
            request.cloneCurrentRoom -> "cloned"
            else -> "blank"
        }
        val note = if (request.cloneCurrentRoom && workingPlms.any { it.id == 0xB76F })
            ". Add a separate station after connecting this room." else ""
        postStatus("Created $mode room '${room.name}' with pause-map tiles$note")
        return room
    }

    /**
     * Describe everything that would be removed or invalidated before deleting
     * a project-owned room. Vanilla/core rooms deliberately return null: they
     * can be edited, but this workflow never deletes them.
     */
    fun previewProjectRoomDeletion(roomId: Int, romParser: RomParser): ProjectRoomDeletionPreview? {
        if (roomId == 0) return null
        val target = project.newRoomForPreviewId(roomId) ?: return null
        val effectiveTarget = romParser.readRoomHeader(roomId)?.let(::applyHeaderChanges)
        val targetKey = project.roomKey(roomId)
        val targetDoorPointers = target.previewDoorDefPtrs.toSet()
        val targetDestination = project.newRoomDestination(target.id)
        val blockers = linkedMapOf<String, ProjectRoomDeletionReference>()

        fun sourceName(sourceRoomId: Int): String =
            project.newRoomForPreviewId(sourceRoomId)?.name
                ?: romParser.roomCatalog.rooms.firstOrNull { it.getRoomIdAsInt() == sourceRoomId }?.name
                ?: "Room 0x${sourceRoomId.toString(16).uppercase().padStart(4, '0')}"

        fun addBlocker(kind: String, description: String) {
            blockers.putIfAbsent("$kind:$description", ProjectRoomDeletionReference(kind, description))
        }
        if (project.asmWorkspace.enabled && project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
            val bridge = asmPlmSourceBridge
            if (bridge == null) addBlocker("ASM", "Wait for the ASM workspace before checking source references.")
            else runCatching { bridge.projectRoomReferenceProblems(roomId) }
                .onSuccess { it.forEach { problem -> addBlocker("ASM", problem) } }
                .onFailure { addBlocker("ASM", "Source references could not be checked: ${it.message}. Repair the source before deleting this room.") }
        }

        // Stable project-room destinations are authoritative even before the
        // next workspace materialization assigns fresh preview pointers.
        project.newRooms.filter { it.id != target.id }.forEach { source ->
            source.doors.forEachIndexed { index, door ->
                if (door.destination == targetDestination) {
                    addBlocker("Door", "${source.name}, door ${index + 1}, leads to ${target.name}.")
                }
            }
        }

        // The workspace catches incoming doors from existing ROM rooms and any
        // already-materialized project edits.
        romParser.roomCatalog.rooms.forEach { info ->
            val sourceId = info.getRoomIdAsInt()
            if (sourceId == roomId) return@forEach
            val source = romParser.readRoomHeader(sourceId) ?: return@forEach
            romParser.parseDoorList(source.doorOut).forEachIndexed { index, door ->
                if (door.destRoomPtr == roomId) {
                    addBlocker("Door", "${sourceName(sourceId)}, door ${index + 1}, leads to ${target.name}.")
                }
            }
        }
        project.rooms.forEach { (roomKey, edits) ->
            if (roomKey == targetKey) return@forEach
            edits.doorChanges.forEach { door ->
                if (door.destRoomPtr == roomId) {
                    addBlocker("Door", "${sourceName(edits.roomId)}, door ${door.doorIndex + 1}, leads to ${target.name}.")
                }
            }
            edits.saveStationSpawns.filterNot { it.clearSlot }.forEach { spawn ->
                if (spawn.roomId == roomId) {
                    addBlocker("Save", "Area ${spawn.area} save slot ${spawn.saveIndex} loads ${target.name}.")
                }
                if (spawn.doorPtr in targetDoorPointers) {
                    addBlocker("Save", "Area ${spawn.area} save slot ${spawn.saveIndex} uses a door owned by ${target.name}.")
                }
            }

            fun conditionUsesTargetDoor(condition: ProjectRoomStateCondition): Boolean =
                (condition.argumentKind == com.supermetroid.editor.data.ProjectRoomStateConditionArgumentKind.DOOR_POINTER &&
                    condition.argument?.let { it in targetDoorPointers } == true) ||
                    condition.children.any(::conditionUsesTargetDoor)

            edits.states.forEach { state ->
                if (conditionUsesTargetDoor(state.effectiveCondition)) {
                    addBlocker("Room state", "${sourceName(edits.roomId)} state '${state.id}' tests a door owned by ${target.name}.")
                }
                state.doorFxChanges.keys.forEach { key ->
                    if (key.toIntOrNull(16)?.let { it in targetDoorPointers } == true) {
                        addBlocker("FX", "${sourceName(edits.roomId)} state '${state.id}' has door-specific FX for ${target.name}.")
                    }
                }
            }
        }
        project.newRooms.filter { it.id != target.id }.forEach { source ->
            source.initialState.fxEntries.forEachIndexed { index, fx ->
                if (fx.doorSelect in targetDoorPointers) {
                    addBlocker("FX", "${source.name} FX entry ${index + 1} selects a door owned by ${target.name}.")
                }
            }
        }

        val ownEdits = project.rooms[targetKey]
        val itemCount = target.initialState.plms.size + ownEdits?.plmChanges.orEmpty().count { it.action == "add" }
        val enemyCount = target.initialState.enemies.size + ownEdits?.enemyChanges.orEmpty().count { it.action == "add" }
        val saveCount = ownEdits?.saveStationSpawns.orEmpty().count { !it.clearSlot }
        val removalSummary = buildList {
            add("${effectiveTarget?.width ?: target.header.width}×${effectiveTarget?.height ?: target.header.height} room and its pause-map footprint")
            if (target.doors.isNotEmpty()) add("${target.doors.size} outgoing door${if (target.doors.size == 1) "" else "s"}")
            if (ownEdits?.states?.isNotEmpty() == true) add("${ownEdits.states.size} authored room state${if (ownEdits.states.size == 1) "" else "s"}")
            if (itemCount > 0) add("$itemCount placed object${if (itemCount == 1) "" else "s"}")
            if (enemyCount > 0) add("$enemyCount enem${if (enemyCount == 1) "y" else "ies"}")
            if (saveCount > 0) add("$saveCount save-station override${if (saveCount == 1) "" else "s"}")
        }
        return ProjectRoomDeletionPreview(roomId, target.name, removalSummary, blockers.values.toList())
    }

    /** Delete a project-owned room only after its live references have been proven safe. */
    fun deleteProjectRoom(roomId: Int, romParser: RomParser): ProjectRoomDeletionPreview {
        val preview = previewProjectRoomDeletion(roomId, romParser)
            ?: throw IllegalArgumentException("Only project-created rooms can be deleted. Core ROM rooms remain editable.")
        require(preview.canDelete) {
            "${preview.roomName} still has ${preview.blockers.size} external reference${if (preview.blockers.size == 1) "" else "s"}."
        }
        val target = requireNotNull(project.newRoomForPreviewId(roomId))
        val room = romParser.readRoomHeader(roomId)?.let(::applyHeaderChanges)
        if (room != null) {
            val areaRooms = romParser.roomCatalog.rooms.mapNotNull { info ->
                romParser.readRoomHeader(info.getRoomIdAsInt())?.let(::applyHeaderChanges)
            }.filter { it.area == room.area }
            val ownership = roomMapOwnershipMask(room, areaRooms)
            val effective = effectiveProjectMinimapData(romParser, room.area)
            persistMinimapData(
                romParser,
                project,
                clearRoomTiles(
                    effective.first,
                    room.mapX, room.mapY, room.width, room.height, ownership,
                ),
            )
            persistMapStationData(
                romParser,
                project,
                clearMapStationRect(
                    effective.second,
                    room.mapX, room.mapY, room.width, room.height, ownership,
                ),
            )
        }
        project.rooms.remove(project.roomKey(roomId))
        project.roomNameOverrides.remove(project.roomKey(roomId))
        project.newRooms.removeAll { it.id == target.id }
        _roomEditOrder.remove(roomId)
        dirty = true
        editVersion++
        postStatus("Deleted project room '${preview.roomName}'.")
        return preview
    }

    /** Create and workspace-materialize atomically from the UI's perspective. */
    fun createNewRoomWorkspace(
        request: NewRoomCreationRequest,
        romParser: RomParser,
    ): Pair<ProjectNewRoom, RomParser> {
        val wasDirty = dirty
        val previousMinimapEdits = project.minimapEdits.mapValues { (_, edits) -> edits.map { it.copy() }.toMutableList() }
        val previousMapStationEdits = project.mapStationEdits.mapValues { (_, edits) -> edits.map { it.copy() }.toMutableList() }
        val room = createNewRoom(request, romParser)
        return try {
            room to prepareWorkspaceParser()
        } catch (failure: Throwable) {
            project.newRooms.removeAll { it.id == room.id }
            if (room.previewRoomId != 0) project.rooms.remove(project.roomKey(room.previewRoomId))
            project.minimapEdits.clear()
            project.minimapEdits.putAll(previousMinimapEdits)
            project.mapStationEdits.clear()
            project.mapStationEdits.putAll(previousMapStationEdits)
            dirty = wasDirty
            editVersion++
            throw failure
        }
    }

    private fun resetForLoadedProject(seedPatches: Boolean) {
        roomHistoryOrder = project.rooms.values.asSequence().flatMap { room ->
            room.operations.asSequence() + room.states.asSequence().flatMap { it.operations.asSequence() } +
                room.levelResourceOperations.values.asSequence().flatten()
        }.mapNotNull { it.historyOrder }.maxOrNull() ?: 0L
        fastDoorsBridge = null
        armedSharedDoors.clear()
        asmPlmSourceBridge = null
        enemyTuningBridge = null
        beamDamageBridge = null
        bossStatsBridge = null
        objectPreviewLoading = false
        environmentalDamageBridge = null
        dataPatchBridge = null
        patchToggleController = null
        pendingPatchDisable = null
        objectPreviewProblem = null
        initialScrollPreviewProblem = null
        fxPreviewProblem = null
        enemyPreviewProblem = null
        roomPropertiesPreviewProblem = null
        doorPreviewProblem = null
        doorArrivalBindings = emptyMap()
        doorSourceIdentities = emptyMap()
        selectorPreviewProblem = null
        selectorPreviewRevision = emptyMap()
        layoutPreviewProblem = null
        pendingLayoutNavigation = null
        loadedLayoutRomVersion = -1
        workingEnemyGraphics = emptyList()
        linkedFxPreview = null
        dirty = false
        patchesSeeded = false
        if (seedPatches) {
            seedDefaultPatches(forceRefreshBundled = true)
        }
        patchFavoriteStore.migrateLegacyFavorites(project.generalSettings.patchBrowser.favoritePatchIds)
        brush = null
        activeTool = EditorTool.SELECT
        tileGraphics = null
        editorTileGraphics = null
        editorTilesetParser = null
        editorBasePlaceholders = emptySet()
        editorSelectedMetatile = -1
        tilePixelClipboard = null
        tilesetSelStart = null
        tilesetSelEnd = null
        sampledPaletteRow = -1
        sampledPaletteCol = -1
        roomPaletteSamplePending = false
        workingLevelData = null
        originalLevelData = null
        workingBlocksWide = 0
        workingBlocksTall = 0
        currentRoomId = 0
        currentRomParser = null
        currentTilesetId = 0
        romTilesetId = 0
        mapSelStart = null
        mapSelEnd = null
        floatingSelection = null
        activeRoomLayer = RoomEditLayer.LAYER1
        currentBgScrolling = 0
        currentArea = 0
        currentIncomingDoorPtrs = emptyList()
        currentAreaRomSaveEntries = emptyMap()
        currentAreaSaveEntryCount = 0
        vanillaSaveIndicesByArea = emptyMap()
        currentStateIndex = -1
        currentStateId = null
        hoverBlockX = -1
        hoverBlockY = -1
        hoverTileWord = 0
        scrollTargetBlockX = -1
        scrollTargetBlockY = -1
        learnedTileDefaults.clear()
        undoStack.clear()
        managedPlmUndo.clear()
        redoStack.clear()
        undoVersion++
        pendingEdits.clear()
        pendingPositions.clear()
        pendingPlmAdds.clear()
        pendingPlmRemoves.clear()
        pendingItemBefore = null
        pendingItemScope = null
        pendingPlmGeometry = null
        pendingSourcePattern = null
        itemScopeSnapshots.clear()
        itemEditScope = ItemStateScope.ALL_STATES
        plmEditScopeOverrides.clear()
        _workingPlms.clear()
        originalPlmCount = 0
        _workingDoors.clear()
        _workingEnemies.clear()
        _workingScrolls = IntArray(0)
        _originalScrolls = IntArray(0)
        scrollVersion++
        selectedPatternId = null
        activePattern = null
        patternUndoStack.clear()
        patternRedoStack.clear()
        pendingPatEdits.clear()
        pendingPatPositions.clear()
        patternEditVersion++
        patUndoVersion++

        // Clear cached sprite editor state so it reloads from the new ROM/project
        invalidateSpriteEditorCaches()

        _roomEditOrder.clear()
        _editCounter = 0L
        for ((key, edits) in project.rooms) {
            if (!edits.hasEdits) continue
            val rid = key.toIntOrNull(16) ?: continue
            _roomEditOrder[rid] = ++_editCounter
        }

        romVersion++
        paletteVersion++

        migrateTileDefaultsToCore()

        // Merge in library patterns that aren't already in the project
        val existingIds = project.patterns.map { it.id }.toSet()
        val libraryPatterns = PatternLibrary.loadAllPatterns()
        for (pat in libraryPatterns) {
            if (pat.id !in existingIds) {
                project.patterns.add(pat)
            }
        }
        patternVersion++
    }

    internal fun initTestLevel(blocksWide: Int, blocksTall: Int, includeLayer2: Boolean = false) {
        val totalTiles = blocksWide * blocksTall
        val layer1Bytes = totalTiles * 2
        val data = ByteArray(2 + layer1Bytes + totalTiles + if (includeLayer2) layer1Bytes else 0).also {
            it[0] = (layer1Bytes and 0xFF).toByte()
            it[1] = ((layer1Bytes shr 8) and 0xFF).toByte()
        }
        originalLevelData = data.copyOf()
        workingLevelData = data
        workingBlocksWide = blocksWide
        workingBlocksTall = blocksTall
        currentBgScrolling = 0
        activeRoomLayer = RoomEditLayer.LAYER1
        mapSelStart = null
        mapSelEnd = null
        floatingSelection = null
        undoStack.clear()
        managedPlmUndo.clear()
        redoStack.clear()
        undoVersion++
    }

    internal fun setBrushForTest(b: TileBrush?) { brush = b }
    internal fun setRoomTileGraphicsForTest(graphics: TileGraphics?, tilesetId: Int = currentTilesetId) {
        tileGraphics = graphics
        currentTilesetId = tilesetId
    }
    internal fun setRoomIdForTest(id: Int) { currentRoomId = id }

    // ─── Working level data ─────────────────────────────────────

    /** A tab remount is not a room/state change. Preserve history for every source family and read-only preview. */
    internal fun loadRoomForCanvas(roomId: Int, parser: RomParser, room: com.supermetroid.editor.data.Room) {
        if (currentRoomId != roomId || currentRomParser !== parser || loadedLayoutRomVersion != romVersion) {
            loadRoom(roomId, parser, room)
        } else {
            refreshLinkedPlms()
            finishLayoutNavigation(roomId, parser)
        }
    }

    internal fun followRoomState(roomId: Int, stateId: String, parser: RomParser) {
        requireIdleRoomCanvas(currentRoomId)
        pendingLayoutNavigation = LayoutNavigation(roomId, stateId)
        if (currentRoomId == roomId) finishLayoutNavigation(roomId, parser)
    }

    internal fun requestArrivalNavigation(roomId: Int, stateId: String, x: Int, y: Int, parser: RomParser) {
        pendingLayoutNavigation = LayoutNavigation(roomId, stateId, x to y)
        if (currentRoomId == roomId) finishLayoutNavigation(roomId, parser)
    }

    private fun finishLayoutNavigation(roomId: Int, parser: RomParser) {
        val pending = pendingLayoutNavigation ?: return
        pendingLayoutNavigation = null
        if (pending.roomId != roomId) return
        fun displayed() = currentStateId ?: "state-${currentStateIndex + 1}"
        if (displayed() != pending.stateId) switchRoomState(pending.stateId, parser)
        if (displayed() == pending.stateId && pending.target != null) {
            scrollTargetBlockX = pending.target.first
            scrollTargetBlockY = pending.target.second
        }
    }

    fun loadRoom(roomId: Int, romParser: RomParser, room: com.supermetroid.editor.data.Room) {
        dismissPendingLayoutEditScope()
        asmPlmSourceBridge?.selectors?.refreshAll()
        asmPlmSourceBridge?.properties?.refreshAll()
        asmPlmSourceBridge?.doors?.refreshAll()
        currentRomParser = romParser
        loadedLayoutRomVersion = romVersion
        currentRoomId = roomId
        romHasOpaqueSelectors = romParser.inspectRoomStates(roomId).states.any { it.condition.kind == com.supermetroid.editor.rom.RoomStateConditionKind.ASM_ONLY }
        currentStateIndex = romParser.preferredPreviewStateIndex(roomId)
        romTilesetId = room.tileset
        // A stored state-data change (e.g. from the biome generator or room
        // properties panel) overrides the ROM tileset for editing/rendering.
        val roomEdits = project.rooms[project.roomKey(roomId)]
        currentStateId = roomEdits?.states
            ?.firstOrNull { it.sourceStateIndex == currentStateIndex }
            ?.id
        currentArea = project.rooms[project.roomKey(roomId)]?.effectiveHeaderChange?.area ?: room.area
        refreshVanillaSaveIndices(romParser)
        currentIncomingDoorPtrs = romParser.findDoorsLeadingTo(roomId)
            .map { it.doorDefPtr }
            .filter { it != 0 }
            .distinct()
        currentAreaSaveEntryCount = romParser.saveEntryCount(currentArea)
        currentAreaRomSaveEntries = (0 until currentAreaSaveEntryCount.coerceAtMost(RomParser.SAVE_STATION_SLOT_COUNT))
            .mapNotNull { idx -> romParser.readSaveEntry(currentArea, idx)?.let { idx to it } }
            .toMap()
        doorEntries = romParser.parseDoorList(room.doorOut)
        installRoomState(room, roomEdits, romParser, entering = true)
        finishLayoutNavigation(roomId, romParser)
    }

    private fun installRoomState(room: Room, edits: RoomEdits?, parser: RomParser, entering: Boolean) {
        val loaded = RoomStateLoader.load(room, edits, selectedStateEdits(edits), currentStateIndex, parser)
        if (doorStamp != null) activeTool = EditorTool.SELECT
        mapSelStart = null
        mapSelEnd = null
        floatingSelection = null
        undoStack.clear()
        managedPlmUndo.clear()
        redoStack.clear()
        pendingEdits.clear()
        pendingPositions.clear()
        pendingPlmAdds.clear()
        pendingPlmRemoves.clear()
        pendingItemBefore = null
        pendingItemScope = null
        pendingPlmGeometry = null
        pendingSourcePattern = null
        itemScopeSnapshots.clear()
        undoVersion++

        currentTilesetId = loaded.header.tileset
        currentBgScrolling = loaded.header.bgScrolling
        tileGraphics = TileGraphics(parser).takeIf { it.loadTileset(currentTilesetId) }?.also {
            applyCustomGfxToTileGraphics(it, currentTilesetId)
        }
        originalLevelData = loaded.level.copyOf()
        workingLevelData = loaded.level.copyOf()
        workingBlocksWide = loaded.width * 16
        workingBlocksTall = loaded.height * 16
        if (!canEditEmbeddedLayer2()) activeRoomLayer = RoomEditLayer.LAYER1
        if (entering) learnedTileDefaults[currentTilesetId] = loaded.mergedTileDefaults(learnedTileDefaults[currentTilesetId].orEmpty())

        _originalScrolls = loaded.scrolls
        _workingScrolls = if (hasManagedInitialScrolls()) IntArray(0) else loaded.scrolls.copyOf()
        scrollVersion++
        _workingPlms.clear()
        if (!hasManagedPlms()) _workingPlms.addAll(loaded.plms)
        originalPlmCount = loaded.plms.size
        _workingEnemies.clear()
        if (!hasManagedEnemies()) _workingEnemies.addAll(loaded.enemies)

        if (edits != null) {
            if (entering && edits.states.isNotEmpty()) migrateLegacyStateLayoutOperations(edits, parser)
            replaySavedRoomEdits(edits, loaded.width, project.roomKey(room.roomId))
        }
        refreshLinkedPlms()
        _editVersionState.value++
    }

    /**
     * Editing through the room canvas always targets the state currently being
     * previewed. Tests and synthetic canvases without a ROM parser retain the
     * older room-wide lists so those isolated tools remain usable.
     */
    private fun currentStateEdits(): RoomStateEdits? {
        val parser = currentRomParser ?: return null
        if (currentRoomId == 0 || currentStateIndex < 0) return null
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        if (romHasOpaqueSelectors && roomEdits.states.isEmpty()) return null
        roomEdits.ensureStateManifest(parser)
        val state = selectedStateEdits(roomEdits)
            ?: return null
        return state
    }

    private fun selectedStateEdits(roomEdits: RoomEdits?): RoomStateEdits? =
        roomEdits?.stateEditsForId(currentStateId)
            ?: roomEdits?.stateEditsForSourceIndex(currentStateIndex)

    fun currentLayoutEditingContext(): LayoutEditingContext? {
        val parser = currentRomParser ?: return null
        if (currentRoomId == 0) return null
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        if (romHasOpaqueSelectors && roomEdits.states.isEmpty()) return null
        roomEdits.ensureStateManifest(parser)
        val state = selectedStateEdits(roomEdits) ?: return null
        return layouts.context(roomEdits, state, ::stateDisplayName)
    }

    fun setCurrentLayoutEditScope(scope: LayoutEditScope) {
        val context = currentLayoutEditingContext() ?: return
        if (scope == LayoutEditScope.THIS_STATE) {
            currentRomParser?.let { makeCurrentLayoutUnique(it) }
        } else {
            layouts.rememberScope(context.roomId, context.resourceId, scope)
            dismissPendingLayoutEditScope()
            editVersion++
        }
    }

    fun resolvePendingLayoutEditScope(scope: LayoutEditScope) {
        val context = currentLayoutEditingContext() ?: return dismissPendingLayoutEditScope()
        layouts.resolve(context, scope) { currentRomParser?.let(::makeCurrentLayoutUnique) == true }
        editVersion++
    }

    fun dismissPendingLayoutEditScope() = layouts.dismiss()

    /**
     * Queue the first direct edit until the user acknowledges that the complete
     * layout is shared or explicitly forks it for this state.
     */
    private fun allowOrQueueLayoutEdit(action: () -> Unit): Boolean {
        if (romHasOpaqueSelectors) {
            postStatus("Open the original source project/base ROM to edit rooms with ASM-only predicates; compiled ROM predicates cannot be imported as GUI conditions.")
            return false
        }
        if (hasManagedLayouts()) {
            val bridge = asmPlmSourceBridge
            if (bridge == null || !matchesRoomSourceContext(bridge.catalog.parser)) {
                postStatus("Layout edit blocked: the room ROM changed; wait for the source workspace.")
                return false
            }
            val view = currentPlmStateId()?.let { asmPlmSourceBridge?.layouts?.view(currentRoomId, it) }
            if (view == null || view.problem != null || view.resource == null) {
                postStatus("Layout edit blocked: ${view?.problem ?: "Wait for the layout source."}")
                return false
            }
        }
        val context = currentLayoutEditingContext() ?: return true
        if (!context.requiresScopeChoice) return true
        layouts.queue(context, action)
        return false
    }

    private fun currentOperations(): MutableList<EditOperation> {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        val state = currentStateEdits() ?: return roomEdits.operations
        return roomEdits.levelResourceOperations.getOrPut(state.resources.level) { mutableListOf() }
    }

    private fun EditOperation.tileOnly(): EditOperation = copy(
        // With a lock the state record owns the append. Blue doors have only a layout record.
        appendedDoor = appendedDoor.takeIf { plmHistory == null },
        appendedProjectDoor = appendedProjectDoor.takeIf { plmHistory == null },
        plmAdds = emptyList(),
        plmRemoves = emptyList(),
        itemScope = null,
        plmHistory = null,
        enemyAdds = emptyList(),
        enemyRemoves = emptyList(),
        enemyUpdates = emptyList(),
        scrollEdits = emptyList(),
        stateDataBefore = null,
        stateDataAfter = null,
        fxBefore = null,
        fxAfter = null,
    )

    private fun EditOperation.nonLayoutOnly(): EditOperation = copy(edits = emptyList())

    private fun historyOperations(room: RoomEdits, state: RoomStateEdits?, operation: EditOperation): MutableList<EditOperation> =
        if (operation.cameraChange != null) room.operations else
        operation.plmHistory?.let { history ->
            history.stateId?.let(room::stateEditsForId)?.operations ?: room.operations
        } ?: (state?.operations ?: room.operations)

    /** Keep resource-owned tile edits separate from state-owned objects/effects in mixed actions. */
    private fun recordOperationForCurrentScope(operation: EditOperation) {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        val state = currentStateEdits()
        if (operation.edits.isNotEmpty() && state != null) {
            roomEdits.levelResourceOperations
                .getOrPut(state.resources.level) { mutableListOf() }
                .add(operation.tileOnly())
            if (operation.hasNonLayoutChanges()) historyOperations(roomEdits, state, operation).add(operation.nonLayoutOnly())
        } else {
            historyOperations(roomEdits, state, operation).add(operation)
        }
    }

    private fun removeRecordedOperationForCurrentScope(operation: EditOperation) {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        val state = currentStateEdits()
        if (operation.edits.isNotEmpty() && state != null) {
            val resourceOperations = roomEdits.levelResourceOperations[state.resources.level]
            if (resourceOperations?.lastOrNull() == operation.tileOnly()) {
                resourceOperations.removeAt(resourceOperations.lastIndex)
                if (resourceOperations.isEmpty()) {
                    roomEdits.levelResourceOperations.remove(state.resources.level)
                }
            }
            if (operation.hasNonLayoutChanges()) {
                val operations = historyOperations(roomEdits, state, operation)
                val index = operations.indexOfLast { it == operation.nonLayoutOnly() }
                if (index >= 0) operations.removeAt(index)
            }
        } else {
            val operations = historyOperations(roomEdits, state, operation)
            val index = operations.indexOfLast { it == operation }
            if (index >= 0) operations.removeAt(index)
        }
    }

    internal fun effectiveLevelDataForAi(
        roomEdits: RoomEdits,
        state: RoomStateEdits,
        romParser: RomParser,
    ): ByteArray? = effectiveLevelDataForState(roomEdits, state, romParser)

    private fun effectiveLevelDataForState(
        roomEdits: RoomEdits,
        state: RoomStateEdits,
        romParser: RomParser,
        followLinkedResource: Boolean = true,
        includeSharedOperations: Boolean = true,
        includeStateOperations: Boolean = true,
        prospectiveLayoutEdits: List<TileEdit> = emptyList(),
        embeddedLayer2: Boolean? = roomEdits.embeddedLayer2Overrides[state.resources.level],
    ): ByteArray? {
        if (roomEdits.asmLayoutSourceVersion != 0) {
            val view = asmPlmSourceBridge?.layouts?.view(roomEdits.roomId, state.id) ?: return null
            require(view.problem == null) { view.problem ?: "Invalid room layout source." }
            val resource = view.resource ?: return null
            return if (prospectiveLayoutEdits.isEmpty()) resource.bytes() else resource.edited(prospectiveLayoutEdits).bytes()
        }
        return effectiveVisualLevelData(roomEdits, state, romParser, followLinkedResource,
            includeSharedOperations, includeStateOperations, prospectiveLayoutEdits, embeddedLayer2)
    }

    internal fun buildLevelDataDiff(
        oldData: ByteArray,
        newData: ByteArray,
        blocksWide: Int,
        blocksTall: Int,
    ): List<TileEdit> {
        val edits = mutableListOf<TileEdit>()
        for (y in 0 until blocksTall) for (x in 0 until blocksWide) {
            val oldWord = levelWordAt(oldData, x, y, TILE_EDIT_LAYER_1, blocksWide, blocksTall) ?: continue
            val newWord = levelWordAt(newData, x, y, TILE_EDIT_LAYER_1, blocksWide, blocksTall) ?: continue
            val oldBts = levelBtsAt(oldData, x, y, blocksWide) ?: continue
            val newBts = levelBtsAt(newData, x, y, blocksWide) ?: continue
            if (oldWord != newWord || oldBts != newBts) {
                edits += TileEdit(x, y, oldWord, newWord, oldBts, newBts)
            }
        }
        if (embeddedLayer2StartOffset(oldData, blocksWide * blocksTall) != null &&
            embeddedLayer2StartOffset(newData, blocksWide * blocksTall) != null
        ) {
            for (y in 0 until blocksTall) for (x in 0 until blocksWide) {
                val oldWord = levelWordAt(oldData, x, y, TILE_EDIT_LAYER_2, blocksWide, blocksTall) ?: continue
                val newWord = levelWordAt(newData, x, y, TILE_EDIT_LAYER_2, blocksWide, blocksTall) ?: continue
                if (oldWord != newWord) {
                    edits += TileEdit(x, y, oldWord, newWord, layer = TILE_EDIT_LAYER_2)
                }
            }
        }
        return edits
    }

    private fun pruneUnusedLevelResources(roomEdits: RoomEdits) {
        val activeResourceIds = roomEdits.states.mapTo(mutableSetOf()) { it.resources.level }
        roomEdits.levelResourceOperations.keys.removeAll { it !in activeResourceIds }
        roomEdits.embeddedLayer2Overrides.keys.retainAll(activeResourceIds)
    }

    private fun stripTileEdits(operations: MutableList<EditOperation>) {
        operations.replaceAll { operation -> operation.copy(edits = emptyList()) }
        operations.removeAll { operation -> !operation.hasNonLayoutChanges() }
    }

    /** Remove selected overrides from both legacy and state-scoped edit history. */
    internal fun stripRoomContentEdits(room: RoomEdits, restoreTiles: Boolean, isPickup: ((Int) -> Boolean)?) {
        val operations = listOf(room.operations) + room.states.map { it.operations } + room.levelResourceOperations.values
        for (history in operations) {
            if (restoreTiles) stripTileEdits(history)
            if (isPickup != null) {
                history.replaceAll { operation ->
                    val adds = operation.plmAdds.filterNot { isPickup(it.plmId) }
                    val removes = operation.plmRemoves.filterNot { isPickup(it.plmId) }
                    val plmHistory = operation.plmHistory?.let { recorded ->
                        fun RoomPlmHistorySnapshot.withoutPickups() = copy(
                            commonChanges = commonChanges?.filterNot { isPickup(it.plmId) },
                            stateChanges = stateChanges.mapValues { (_, changes) -> changes.filterNot { isPickup(it.plmId) } },
                        )
                        val before = recorded.before.withoutPickups()
                        val after = recorded.after.withoutPickups()
                        if (before == after) null else recorded.copy(
                            before = before.onlyChangedResources(after),
                            after = after.onlyChangedResources(before),
                        )
                    }
                    operation.copy(
                        plmAdds = adds,
                        plmRemoves = removes,
                        itemScope = operation.itemScope.takeIf { plmHistory != null || adds.isNotEmpty() || removes.isNotEmpty() },
                        plmHistory = plmHistory,
                    )
                }
                history.removeAll { it.edits.isEmpty() && !it.hasNonLayoutChanges() }
            }
        }
        room.levelResourceOperations.values.removeAll { it.isEmpty() }
        if (restoreTiles) room.embeddedLayer2Overrides.clear()
        if (isPickup != null) {
            room.plmChanges.removeAll { isPickup(it.plmId) }
            room.states.forEach { state -> state.plmChanges.removeAll { isPickup(it.plmId) } }
        }
    }

    /**
     * Room-wide tile operations predate semantic level resources. Once a room
     * has a state manifest, fold that legacy overlay into each active resource
     * so export applies every layout in one compression pass. Keeping both
     * streams would make a later resource pass mistake the first pass's padded
     * result for the layout's physical allocation size.
     */
    private fun migrateLegacyRoomLayoutOperations(roomEdits: RoomEdits) {
        val legacyLayout = roomEdits.operations
            .filter { operation -> operation.edits.isNotEmpty() }
            .map { operation -> operation.tileOnly() }
        if (legacyLayout.isEmpty()) return
        roomEdits.states.map { state -> state.resources.level }.distinct().forEach { resourceId ->
            roomEdits.levelResourceOperations
                .getOrPut(resourceId) { mutableListOf() }
                .addAll(0, legacyLayout)
        }
        stripTileEdits(roomEdits.operations)
    }

    private fun nextUniqueLevelResourceId(roomEdits: RoomEdits): String {
        var ordinal = 1
        var candidate: String
        do {
            candidate = "level-unique-$ordinal"
            ordinal++
        } while (
            roomEdits.states.any { it.resources.level == candidate } ||
            candidate in roomEdits.levelResourceOperations ||
            (roomEdits.asmLayoutSourceVersion != 0 && asmPlmSourceBridge?.layouts?.hasLayout(roomEdits.roomId, candidate) == true)
        )
        return candidate
    }

    /**
     * Give [state] one complete semantic layout resource. Any legacy private
     * tile overlay is normalized into that resource; non-layout operation
     * metadata remains state-owned.
     */
    private fun makeLayoutUniqueForState(
        roomEdits: RoomEdits,
        state: RoomStateEdits,
        romParser: RomParser,
    ): Boolean {
        val sharingCount = roomEdits.states.count { it.resources.level == state.resources.level }
        val hasLegacyOverlay = state.operations.any { it.edits.isNotEmpty() }
        if (sharingCount <= 1 && !hasLegacyOverlay) return false

        if (roomEdits.asmLayoutSourceVersion != 0) {
            val bridge = requireNotNull(asmPlmSourceBridge)
            require(matchesRoomSourceContext(bridge.catalog.parser) && currentRomParser === romParser) { "The room ROM changed; reopen its layout." }
            bridge.layouts.changeLink(roomEdits.roomId, state.id, nextUniqueLevelResourceId(roomEdits), clone = true)
            dirty = true
            return true
        }

        val embeddedOverride = roomEdits.embeddedLayer2Overrides[state.resources.level]
        // A fork should carry the background tiles even while its plane is disabled.
        val embeddedForDiff = embeddedOverride?.let { true }
        val effectiveLayout = effectiveLevelDataForState(roomEdits, state, romParser, embeddedLayer2 = embeddedForDiff) ?: return false
        val stateBaseline = effectiveLevelDataForState(
            roomEdits = roomEdits,
            state = state,
            romParser = romParser,
            followLinkedResource = false,
            includeSharedOperations = false,
            includeStateOperations = false,
            embeddedLayer2 = embeddedForDiff,
        ) ?: return false
        val resourceId = if (sharingCount > 1) {
            nextUniqueLevelResourceId(roomEdits)
        } else {
            state.resources.level
        }
        embeddedOverride?.let { roomEdits.embeddedLayer2Overrides[resourceId] = it }
        val edits = buildLevelDataDiff(
            oldData = stateBaseline,
            newData = effectiveLayout,
            blocksWide = workingBlocksWide,
            blocksTall = workingBlocksTall,
        )
        if (edits.isEmpty()) {
            roomEdits.levelResourceOperations.remove(resourceId)
        } else {
            roomEdits.levelResourceOperations[resourceId] = mutableListOf(
                EditOperation("Unique layout for ${stateDisplayName(state)}", edits)
            )
        }
        stripTileEdits(state.operations)
        state.resources = state.resources.copy(level = resourceId)
        state.levelResourceChanged = false
        pruneUnusedLevelResources(roomEdits)
        dirty = true
        return true
    }

    /** Explicitly fork the active state's whole layout resource. */
    fun makeCurrentLayoutUnique(romParser: RomParser): Boolean {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val state = selectedStateEdits(roomEdits) ?: return false
        if (!runCatching { makeLayoutUniqueForState(roomEdits, state, romParser) }.getOrElse {
                postStatus("Layout fork blocked: ${it.message}"); false
            }) return false
        layouts.rememberScope(currentRoomId, state.resources.level, LayoutEditScope.THIS_STATE)
        switchRoomState(state.id, romParser)
        editVersion++
        return true
    }

    /** Preserve old project semantics while upgrading private tile overlays to whole resources. */
    private fun migrateLegacyStateLayoutOperations(roomEdits: RoomEdits, romParser: RomParser) {
        val legacyStates = roomEdits.states.filter { state -> state.operations.any { it.edits.isNotEmpty() } }
        if (legacyStates.isEmpty()) return
        var migrated = 0
        for (state in legacyStates) {
            if (makeLayoutUniqueForState(roomEdits, state, romParser)) migrated++
        }
        if (migrated > 0) {
            logHistory.log("Migrated $migrated legacy state layout overlay(s) to complete layout resources")
            editVersion++
        }
    }

    /** Replace the active state's complete tile/BTS layout with another state's effective layout. */
    fun copyLayoutFromState(sourceStateId: String, romParser: RomParser): Int {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val sourceState = roomEdits.stateEditsForId(sourceStateId) ?: return 0
        if (sourceState.id == currentStateId) return 0
        val sourceData = runCatching { effectiveLevelDataForState(roomEdits, sourceState, romParser) }.getOrElse {
            postStatus("Layout copy blocked: ${it.message}"); return 0
        } ?: return 0
        makeCurrentLayoutUnique(romParser)
        val blocksWide = workingBlocksWide
        val blocksTall = workingBlocksTall
        val edits = mutableListOf<TileEdit>()
        for (y in 0 until blocksTall) for (x in 0 until blocksWide) {
            val oldWord = readBlockWord(x, y)
            val oldBts = readBts(x, y)
            val newWord = levelWordAt(sourceData, x, y, TILE_EDIT_LAYER_1, blocksWide, blocksTall) ?: continue
            val newBts = levelBtsAt(sourceData, x, y, blocksWide) ?: continue
            if (oldWord != newWord || oldBts != newBts) {
                edits += TileEdit(x, y, oldWord, newWord, oldBts, newBts)
            }
        }
        if (canEditEmbeddedLayer2()) {
            for (y in 0 until blocksTall) for (x in 0 until blocksWide) {
                val oldWord = readLayer2BlockWord(x, y)
                val newWord = levelWordAt(sourceData, x, y, TILE_EDIT_LAYER_2, blocksWide, blocksTall) ?: continue
                if (oldWord != newWord) {
                    edits += TileEdit(x, y, oldWord, newWord, layer = TILE_EDIT_LAYER_2)
                }
            }
        }
        val sourceName = stateDisplayName(sourceState)
        applyBulkEdits("Copy layout from $sourceName", edits)
        return edits.size
    }

    /** Apply the selected tile rectangle as independent edits in chosen states. */
    fun applySelectionToStates(targetStateIds: Set<String>, romParser: RomParser): Int {
        if (hasManagedLayouts()) { postStatus("Apply selection to other states is not source-aware yet. Use Copy another state's layout, then edit its source."); return 0 }
        val bounds = mapSelectionBounds() ?: return 0
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val sourceName = selectedStateEdits(roomEdits)?.let(::stateDisplayName) ?: "selected state"
        val layer = if (activeRoomLayer == RoomEditLayer.LAYER2) TILE_EDIT_LAYER_2 else TILE_EDIT_LAYER_1
        var editCount = 0
        for (target in roomEdits.states.filter { it.id in targetStateIds && it.id != currentStateId }) {
            val targetData = effectiveLevelDataForState(roomEdits, target, romParser) ?: continue
            val edits = mutableListOf<TileEdit>()
            for (y in bounds.minY..bounds.maxY) for (x in bounds.minX..bounds.maxX) {
                val oldWord = levelWordAt(targetData, x, y, layer, workingBlocksWide, workingBlocksTall) ?: continue
                val newWord = if (layer == TILE_EDIT_LAYER_2) readLayer2BlockWord(x, y) else readBlockWord(x, y)
                val oldBts = if (layer == TILE_EDIT_LAYER_1) {
                    levelBtsAt(targetData, x, y, workingBlocksWide) ?: continue
                } else 0
                val newBts = if (layer == TILE_EDIT_LAYER_1) readBts(x, y) else 0
                if (oldWord != newWord || oldBts != newBts) {
                    edits += TileEdit(x, y, oldWord, newWord, oldBts, newBts, layer)
                }
            }
            if (edits.isNotEmpty()) {
                makeLayoutUniqueForState(roomEdits, target, romParser)
                roomEdits.levelResourceOperations
                    .getOrPut(target.resources.level) { mutableListOf() }
                    .add(EditOperation("Apply selection from $sourceName", edits))
                editCount += edits.size
            }
        }
        if (editCount > 0) {
            dirty = true
            editVersion++
        }
        return editCount
    }

    fun revertCurrentStateLayoutEdits(romParser: RomParser): Boolean {
        if (hasManagedLayouts()) return revertSourceLayout()
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val state = selectedStateEdits(roomEdits) ?: return false
        val removed = roomEdits.levelResourceOperations.remove(state.resources.level)?.isNotEmpty() == true
        val restoredBg = roomEdits.embeddedLayer2Overrides.remove(state.resources.level) != null
        if (!removed && !restoredBg) return false
        layouts.forget(currentRoomId, state.resources.level)
        dirty = true
        switchRoomState(state.id, romParser)
        editVersion++
        return true
    }

    /** Replace this state's layout with another state's and keep their future shared edits linked. */
    fun shareCurrentLayoutWithState(sourceStateId: String, romParser: RomParser): Boolean {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val target = selectedStateEdits(roomEdits) ?: return false
        val source = roomEdits.stateEditsForId(sourceStateId) ?: return false
        if (source.id == target.id) return false

        if (hasManagedLayouts()) {
            return runCatching {
                val bridge = requireNotNull(asmPlmSourceBridge)
                require(matchesRoomSourceContext(bridge.catalog.parser) && currentRomParser === romParser) { "The room ROM changed; reopen its layout." }
                bridge.layouts.changeLink(currentRoomId, target.id, source.resources.level, clone = false)
                switchRoomState(target.id, romParser)
                layouts.rememberScope(currentRoomId, source.resources.level, LayoutEditScope.ALL_SHARING_STATES)
                dirty = true; editVersion++
                true
            }.getOrElse { postStatus("Layout sharing blocked: ${it.message}"); false }
        }

        val legacySourceTileOperations = source.operations.filter { it.edits.isNotEmpty() }
        val destinationResourceId = if (legacySourceTileOperations.isEmpty()) {
            source.resources.level
        } else {
            val sourceLayout = effectiveLevelDataForState(roomEdits, source, romParser) ?: return false
            val sourceBaseline = effectiveLevelDataForState(
                roomEdits = roomEdits,
                state = source,
                romParser = romParser,
                followLinkedResource = false,
                includeSharedOperations = false,
                includeStateOperations = false,
            ) ?: return false
            var ordinal = 1
            var candidate: String
            do {
                candidate = "level-shared-$ordinal"
                ordinal++
            } while (
                roomEdits.states.any { it.resources.level == candidate } ||
                candidate in roomEdits.levelResourceOperations
            )
            val edits = buildLevelDataDiff(
                oldData = sourceBaseline,
                newData = sourceLayout,
                blocksWide = workingBlocksWide,
                blocksTall = workingBlocksTall,
            )
            if (edits.isNotEmpty()) {
                roomEdits.levelResourceOperations[candidate] = mutableListOf(
                    EditOperation("Share layout from ${stateDisplayName(source)}", edits)
                )
            }
            stripTileEdits(source.operations)
            source.resources = source.resources.copy(level = candidate)
            source.levelResourceChanged = false
            candidate
        }

        stripTileEdits(target.operations)
        target.resources = target.resources.copy(level = destinationResourceId)
        target.levelResourceChanged = true
        pruneUnusedLevelResources(roomEdits)
        layouts.rememberScope(currentRoomId, destinationResourceId, LayoutEditScope.ALL_SHARING_STATES)
        dirty = true
        switchRoomState(target.id, romParser)
        editVersion++
        return true
    }

    fun revertSharedLayoutEdits(romParser: RomParser): Boolean {
        if (hasManagedLayouts()) return revertSourceLayout()
        val context = currentLayoutEditingContext() ?: return false
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        val removed = roomEdits.levelResourceOperations.remove(context.resourceId)?.isNotEmpty() == true
        if (!removed) return false
        layouts.forget(currentRoomId, context.resourceId)
        dirty = true
        switchRoomState(context.stateId, romParser)
        editVersion++
        return true
    }

    private fun revertSourceLayout(): Boolean {
        val parser = currentRomParser ?: return false
        val state = currentStateEdits() ?: return false
        val header = parser.readRoomHeader(currentRoomId) ?: return false
        val runtime = parser.parseRoomStatesWithData(currentRoomId).getOrNull(state.baseSourceStateIndex() ?: -1) ?: return false
        var native = parser.decompressLZ2(runtime.levelDataPtr)
        if (workingBlocksWide != header.width * 16 || workingBlocksTall != header.height * 16)
            native = resizeLevelData(native, header.width, header.height, workingBlocksWide / 16, workingBlocksTall / 16)
        val current = workingLevelData ?: return false
        val edits = buildLevelDataDiff(current, native, workingBlocksWide, workingBlocksTall)
        if (edits.isEmpty()) return false
        applyBulkEdits("Revert layout to native geometry", edits)
        return layoutPreviewProblem == null && workingLevelData?.contentEquals(native) == true
    }

    fun selectItemEditScope(scope: ItemStateScope) {
        itemEditScope = scope
    }

    private fun plmScopeKey(plm: RomParser.PlmEntry): String {
        val family = itemFamilyName(plm.id) ?: when {
            RomParser.isDoorCapPlm(plm.id) -> "door-cap"
            RomParser.isGatePlm(plm.id) -> "gate"
            ShotSwitch.isSwitch(plm.id) -> "shot-switch"
            else -> plm.id.toString()
        }
        return "$currentRoomId:${currentPlmStateId()}:${plm.x}:${plm.y}:$family"
    }

    fun plmEditScope(plm: RomParser.PlmEntry): ItemStateScope =
        plmEditScopeOverrides[plmScopeKey(plm)] ?: plmStateMembership(plm).editScope

    fun selectPlmEditScope(plm: RomParser.PlmEntry, scope: ItemStateScope) {
        if (plm in _workingPlms) plmEditScopeOverrides[plmScopeKey(plm)] = scope
    }

    private fun currentPlmChanges(): MutableList<PlmChange> {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        return currentStateEdits()?.plmChanges ?: roomEdits.plmChanges
    }

    private fun itemScopeSnapshot(): ItemScopeSnapshot {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        return ItemScopeSnapshot(
            commonChanges = roomEdits.plmChanges.toList(),
            stateChanges = roomEdits.states.associate { it.id to it.plmChanges.toList() },
            workingPlms = _workingPlms.toList(),
            saveSpawns = roomEdits.saveStationSpawns.toList(),
            commonScrollCommands = roomEdits.customScrollCommands.mapValues { it.value.toList() },
            stateScrollCommands = roomEdits.states.associate { state ->
                state.id to state.customScrollCommands.mapValues { it.value.toList() }
            },
        )
    }

    private fun restoreItemScopeSnapshot(snapshot: ItemScopeSnapshot) {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.plmChanges.clear()
        roomEdits.plmChanges.addAll(snapshot.commonChanges)
        for (state in roomEdits.states) {
            state.plmChanges.clear()
            state.plmChanges.addAll(snapshot.stateChanges[state.id].orEmpty())
        }
        _workingPlms.clear()
        _workingPlms.addAll(snapshot.workingPlms)
        roomEdits.saveStationSpawns.clear()
        roomEdits.saveStationSpawns.addAll(snapshot.saveSpawns)
        roomEdits.customScrollCommands.clear()
        snapshot.commonScrollCommands.forEach { (id, commands) -> roomEdits.customScrollCommands[id] = commands.toMutableList() }
        roomEdits.states.forEach { state ->
            state.customScrollCommands.clear()
            snapshot.stateScrollCommands[state.id].orEmpty().forEach { (id, commands) -> state.customScrollCommands[id] = commands.toMutableList() }
        }
    }

    private fun ItemScopeSnapshot.historySnapshot() = RoomPlmHistorySnapshot(
        commonChanges, stateChanges, saveSpawns, commonScrollCommands, stateScrollCommands,
    )

    private fun RoomPlmHistorySnapshot.onlyChangedResources(other: RoomPlmHistorySnapshot): RoomPlmHistorySnapshot {
        fun <T> changedStates(values: Map<String, T>, prior: Map<String, T>, empty: T): Map<String, T> =
            (values.keys + prior.keys).filter { (values[it] ?: empty) != (prior[it] ?: empty) }
                .associateWith { values[it] ?: empty }

        return RoomPlmHistorySnapshot(
            commonChanges.takeIf { it != other.commonChanges },
            changedStates(stateChanges, other.stateChanges, emptyList()),
            saveSpawns.takeIf { it != other.saveSpawns },
            commonScrollCommands.takeIf { it != other.commonScrollCommands },
            changedStates(stateScrollCommands, other.stateScrollCommands, emptyMap()),
        )
    }

    /** Release only commands whose last authored reference was removed by this edit. */
    private fun releaseUnreferencedScrollCommands(before: ItemScopeSnapshot) {
        val room = project.getOrCreateRoom(currentRoomId)
        if (room.customScrollCommands.isEmpty() && room.states.all { it.customScrollCommands.isEmpty() }) return

        // Custom IDs are authored PLM params; native scroll pointers are not part of this replay.
        fun commandIds(plms: List<RomParser.PlmEntry>): Set<String> = plms.mapNotNullTo(mutableSetOf()) {
            if (it.id == 0xB703 && (it.param and 0xFF00) == 0xCC00) "cmd_${it.param and 0xFF}" else null
        }

        val oldCommonPlms = applyPlmChanges(emptyList(), before.commonChanges)
        val newCommonPlms = applyPlmChanges(emptyList(), room.plmChanges)
        val oldCommonIds = commandIds(oldCommonPlms).toMutableSet()
        val newCommonIds = commandIds(newCommonPlms).toMutableSet()
        // Room-wide objects still apply to future states, even if every current state masks one.
        for (state in room.states) {
            val oldIds = commandIds(applyPlmChanges(oldCommonPlms, before.stateChanges[state.id].orEmpty()))
            val newIds = commandIds(applyPlmChanges(newCommonPlms, state.plmChanges))
            oldCommonIds += oldIds - before.stateScrollCommands[state.id].orEmpty().keys
            newCommonIds += newIds - state.customScrollCommands.keys
            state.customScrollCommands.keys.removeAll(oldIds - newIds)
        }
        room.customScrollCommands.keys.removeAll(oldCommonIds - newCommonIds)
    }

    private fun recordPlmOperation(operation: EditOperation, before: ItemScopeSnapshot): Boolean {
        if (operation.plmAdds.any { it.plmId == 0xB703 } || operation.plmRemoves.any { it.plmId == 0xB703 }) {
            releaseUnreferencedScrollCommands(before)
        }
        val after = itemScopeSnapshot()
        val previous = before.historySnapshot()
        val current = after.historySnapshot()
        val changed = current.onlyChangedResources(previous)
        if (changed == RoomPlmHistorySnapshot()) {
            return operation.edits.isNotEmpty() && pushEditOperation(operation.tileOnly())
        }
        val stateId = if (operation.edits.isNotEmpty() || operation.itemScope != ItemStateScope.ALL_STATES) currentStateEdits()?.id else null
        val history = RoomPlmHistory(stateId, previous.onlyChangedResources(current), changed)
        return pushEditOperation(operation.copy(plmHistory = history), ItemScopeUndo(before.workingPlms, after.workingPlms))
    }

    private fun canRestorePlmHistory(operation: EditOperation, undo: Boolean): Boolean {
        val history = operation.plmHistory ?: return true
        val expected = if (undo) history.after else history.before
        val room = project.rooms[project.roomKey(currentRoomId)] ?: return false
        val matches = (history.stateId?.let { room.stateEditsForId(it) != null } != false) &&
            (expected.commonChanges == null || expected.commonChanges == room.plmChanges) &&
            expected.stateChanges.all { (id, changes) -> room.stateEditsForId(id)?.plmChanges == changes } &&
            (expected.saveSpawns == null || expected.saveSpawns == room.saveStationSpawns) &&
            (expected.commonScrollCommands == null || expected.commonScrollCommands == room.customScrollCommands) &&
            expected.stateScrollCommands.all { (id, commands) -> room.stateEditsForId(id)?.customScrollCommands == commands }
        if (!matches) postStatus("Room objects changed after this edit. Review the newer object changes first.")
        return matches
    }

    private fun restorePlmHistory(snapshot: RoomPlmHistorySnapshot, workingPlms: List<RomParser.PlmEntry>?) {
        val room = project.getOrCreateRoom(currentRoomId)
        fun <T> replace(target: MutableList<T>, contents: List<T>) {
            target.clear()
            target.addAll(contents)
        }
        fun replaceCommands(target: MutableMap<String, MutableList<ScrollCommand>>, commands: Map<String, List<ScrollCommand>>) {
            target.clear()
            target.putAll(commands.mapValues { it.value.toMutableList() })
        }
        snapshot.commonChanges?.let { replace(room.plmChanges, it) }
        snapshot.stateChanges.forEach { (id, changes) -> replace(requireNotNull(room.stateEditsForId(id)).plmChanges, changes) }
        snapshot.saveSpawns?.let { replace(room.saveStationSpawns, it) }
        snapshot.commonScrollCommands?.let { replaceCommands(room.customScrollCommands, it) }
        snapshot.stateScrollCommands.forEach { (id, commands) ->
            replaceCommands(requireNotNull(room.stateEditsForId(id)).customScrollCommands, commands)
        }
        val visible = workingPlms ?: currentRomParser?.let(::effectiveCurrentStatePlms)
        if (visible != null) replace(_workingPlms, visible)
    }

    private fun itemFamilyName(plmId: Int): String? =
        LongBeamPatch.slotForPlm(plmId)?.id
            ?: customItemPlmDef(plmId)?.item?.id
            ?: RomParser.itemNameForPlm(plmId)?.substringBeforeLast(" (")?.lowercase()

    internal fun applyPlmChanges(
        source: List<RomParser.PlmEntry>,
        changes: List<PlmChange>,
    ): List<RomParser.PlmEntry> {
        val result = source.toMutableList()
        for (change in changes) {
            when (change.action) {
                "add" -> result.add(change.toRomPlmEntry())
                "remove" -> result.removeAll {
                    it.id == change.plmId && it.x == change.x && it.y == change.y
                }
            }
        }
        return result
    }

    private fun effectiveAuthoredStatePlms(): List<Pair<String, List<RomParser.PlmEntry>>> {
        val parser = currentRomParser ?: return listOf("This state" to _workingPlms.toList())
        val roomEdits = project.rooms[project.roomKey(currentRoomId)]
        if (hasManagedPlms()) return roomEdits!!.states.map { state ->
            val view = requireNotNull(asmPlmSourceBridge).managedView(currentRoomId, state.id)
            require(view.problem == null) { view.problem ?: "Review invalid object source before editing." }
            stateDisplayName(state) to requireNotNull(view.document).entries
        }
        val runtimeStates = parser.parseRoomStatesWithData(currentRoomId)
        if (roomEdits?.states.isNullOrEmpty()) {
            return runtimeStates.mapIndexed { index, runtimeState ->
                val base = parser.parsePlmSet(runtimeState.plmSetPtr)
                val effective = applyPlmChanges(base, roomEdits?.plmChanges.orEmpty())
                "State ${index + 1}" to effective
            }
        }
        val authoredRoom = checkNotNull(roomEdits)
        return authoredRoom.states.mapNotNull { state ->
            val sourceIndex = state.baseSourceStateIndex() ?: return@mapNotNull null
            val runtimeState = runtimeStates.getOrNull(sourceIndex) ?: return@mapNotNull null
            val base = parser.parsePlmSet(runtimeState.plmSetPtr)
            val common = applyPlmChanges(base, authoredRoom.plmChanges)
            stateDisplayName(state) to applyPlmChanges(common, state.plmChanges)
        }
    }

    private fun gateCompanions(plm: RomParser.PlmEntry, entries: List<RomParser.PlmEntry>): List<RomParser.PlmEntry> {
        val partners = gatePartnerIds(plm.id)
        return entries.filter { it.id in partners && it.x == plm.x && it.y == plm.y }
    }

    /** Equal placement AND linked behavior. Named scroll rows use param=0 until Build. */
    internal fun plmStateChoices(plm: RomParser.PlmEntry): List<PlmStateChoice> {
        val lists = effectiveAuthoredStatePlms()
        val states = project.rooms[project.roomKey(currentRoomId)]?.states.orEmpty()
        require(states.isEmpty() || states.size == lists.size) { "Load all room states before editing objects." }
        val currentCommands = if (plm.id == 0xB703) scrollCommandsFor(plm) else null
        val companions = gateCompanions(plm, _workingPlms)
        return lists.mapIndexed { index, (name, entries) ->
            val stateId = states.getOrNull(index)?.id
            val present = entries.count { it == plm } == 1 && gateCompanions(plm, entries) == companions &&
                (plm.id != 0xB703 || currentCommands != null && scrollCommandsFor(plm, stateId) == currentCommands)
            PlmStateChoice(stateId.orEmpty(), name, present)
        }
    }

    fun plmStateMembership(plm: RomParser.PlmEntry): PlmStateMembership = runCatching {
        val rows = plmStateChoices(plm)
        PlmStateMembership(rows.count { it.present }, rows.size)
    }.getOrElse { PlmStateMembership(0, 0) }

    /** Change only the listed branches. Leave the default for future states and shared layouts untouched. */
    internal fun changePlmStates(plm: RomParser.PlmEntry, expected: List<PlmStateChoice>, selected: Set<String>): Boolean = runCatching {
        val room = project.rooms.getValue(project.roomKey(currentRoomId))
        val current = requireNotNull(currentPlmStateId())
        require(plm in _workingPlms && expected == plmStateChoices(plm) && expected.any { it.id == current && it.present }) {
            "Object or room states changed. Reopen the state list."
        }
        require(selected.isNotEmpty() && selected.all { room.stateEditsForId(it) != null }) { "Choose at least one room state." }
        val was = expected.filter { it.present }.map { it.id }.toSet()
        val addTo = selected - was
        val removeFrom = was - selected
        if (addTo.isEmpty() && removeFrom.isEmpty()) return true
        val companions = gateCompanions(plm, _workingPlms)
        require(companions.size <= 1) { "Resolve duplicate gate parts before changing states." }
        val group = companions + plm
        val commands = if (plm.id == 0xB703) requireNotNull(scrollCommandsFor(plm)) else null
        val commandKey = if (commands != null && (plm.param and 0xFF00) == 0xCC00) "cmd_${plm.param and 255}" else null
        val rewards = switchPickups()
        if (addTo.isNotEmpty()) {
            validatePlmSharedGeometry(plm.id, plm.x, plm.y, true, null, addTo)
            if (ShotSwitch.isSwitch(plm.id) && ShotSwitch.revealsItem(plm.id))
                validatePlmSharedGeometry(plm.id, ShotSwitch.targetX(plm), ShotSwitch.targetY(plm), true, null, addTo)
        }
        for ((index, pair) in effectiveAuthoredStatePlms().withIndex()) {
            val (name, entries) = pair
            val state = room.states[index]
            if (state.id !in addTo && state.id !in removeFrom) continue
            val after = if (state.id in addTo) {
                require(entries.none { it.x == plm.x && it.y == plm.y && it.id != 0xDB44 }) {
                    "$name · Another object or different behavior occupies that tile."
                }
                if (plm.id in SCROLL_RUNTIME_PLM_IDS) {
                    val assessment = assessScrollPlmPlacement(plm.id, plm.x, plm.y, workingBlocksWide, workingBlocksTall, entries, commands)
                    require(assessment.error == null) { "$name · ${assessment.error}" }
                }
                if (commandKey != null && !hasManagedPlms()) {
                    val existing = state.customScrollCommands[commandKey] ?: room.customScrollCommands[commandKey]
                    require(existing == null || existing == commands) { "$name · Different scroll commands already use this ID." }
                }
                if (ShotSwitch.isSwitch(plm.id)) require(entries.any { it in _workingPlms && ShotSwitch.pointsTo(plm, it, rewards) }) {
                    "$name · Place the same switch target in this state first."
                }
                entries + group
            } else {
                require(group.all { row -> entries.count { it.x == row.x && it.y == row.y && it.id == row.id } == 1 }) {
                    "$name · Review duplicate PLMs before changing states."
                }
                entries - group.toSet()
            }
            if (entries.any { ShotSwitch.isSwitch(it.id) } || ShotSwitch.isSwitch(plm.id))
                ShotSwitch.validate(after, workingBlocksWide, workingBlocksTall, name, rewards)
            if (state.id in removeFrom && plm.id in SCROLL_RUNTIME_PLM_IDS) requireConnectedExtensions(name, entries, after)
        }
        if (!ensureProjectObjectEdit()) return false
        if (hasManagedPlms()) return editManagedPlms("Change object states · ASM") { bridge, stateId ->
            bridge.changeMembership(currentRoomId, stateId, plm, companions, addTo, removeFrom)
        }
        if (blockLinkedPlmMutation(true)) return false
        val before = itemScopeSnapshot()
        val adds = group.map { it.change("add") }
        val removes = group.map { it.change("remove") }
        for (state in room.states) {
            if (state.id in removeFrom) state.plmChanges.addAll(removes)
            if (state.id in addTo) {
                state.plmChanges.addAll(adds)
                if (commandKey != null && commands != null && commandKey !in room.customScrollCommands)
                    state.customScrollCommands[commandKey] = commands.toMutableList()
            }
        }
        if (current in removeFrom) _workingPlms.removeAll(group.toSet())
        recordPlmOperation(EditOperation("Change object states", plmAdds = adds.takeIf { addTo.isNotEmpty() }.orEmpty(),
            plmRemoves = removes.takeIf { removeFrom.isNotEmpty() }.orEmpty(), itemScope = ItemStateScope.ALL_STATES), before)
    }.getOrElse { postStatus(it.message ?: "Review the object and state list."); false }

    fun configuredItemScope(plm: RomParser.PlmEntry): ItemStateScope? =
        if (isEditorItemPlm(plm.id)) plmStateMembership(plm).editScope else null

    private fun samePlmFamily(first: Int, second: Int): Boolean = first == second ||
        (ShotSwitch.isSwitch(first) && ShotSwitch.isSwitch(second)) ||
        (RomParser.isRefillStationPlm(first) && RomParser.isRefillStationPlm(second)) ||
        (itemFamilyName(first)?.let { it == itemFamilyName(second) } == true) ||
        (RomParser.isDoorCapPlm(first) && RomParser.isDoorCapPlm(second)) ||
        (first in setOf(0xC826, 0xC82A) && second in setOf(0xC826, 0xC82A)) ||
        (first in setOf(0xC82E, 0xC832) && second in setOf(0xC82E, 0xC832))

    fun hasDoorCapRomOverride(plm: RomParser.PlmEntry): Boolean {
        if (!RomParser.isDoorCapPlm(plm.id)) return false
        val room = project.rooms[project.roomKey(currentRoomId)] ?: return false
        return (room.plmChanges.asSequence() + room.states.asSequence().flatMap { it.plmChanges.asSequence() })
            .any { it.x == plm.x && it.y == plm.y && RomParser.isDoorCapPlm(it.plmId) }
    }

    /**
     * Remove the editor's door-cap delta at this native anchor. Unlike choosing
     * the native color again, this restores each room state's own ROM PLM list.
     */
    fun restoreDoorCapRomDefault(plm: RomParser.PlmEntry): Boolean {
        if (!hasDoorCapRomOverride(plm)) return false
        if (hasManagedPlms()) {
            postStatus("This room's objects are authored in ASM; restore the door cap in its object source.")
            return false
        }
        if (blockLinkedPlmMutation(allStates = true) || !ensureProjectObjectEdit()) return false
        val parser = currentRomParser ?: return false
        val room = project.getOrCreateRoom(currentRoomId)
        val before = itemScopeSnapshot()
        fun matches(change: PlmChange): Boolean =
            change.x == plm.x && change.y == plm.y && RomParser.isDoorCapPlm(change.plmId)
        val removedChanges = (room.plmChanges.filter(::matches) + room.states.flatMap { it.plmChanges.filter(::matches) })
            .distinct()
        if (removedChanges.isEmpty()) return false
        room.plmChanges.removeAll(::matches)
        room.states.forEach { it.plmChanges.removeAll(::matches) }
        val problem = runCatching {
            for ((name, entries) in effectiveAuthoredStatePlms()) {
                ShotSwitch.validate(entries, workingBlocksWide, workingBlocksTall, name, switchPickups())
            }
        }.exceptionOrNull()
        if (problem != null) {
            restoreItemScopeSnapshot(before)
            postStatus(problem.message ?: "Review the linked switch.")
            return false
        }

        val selectedState = currentStateEdits()
        val sourceIndex = selectedState?.baseSourceStateIndex() ?: currentStateIndex
        val runtimeState = parser.parseRoomStatesWithData(currentRoomId).getOrNull(sourceIndex)
            ?: run { restoreItemScopeSnapshot(before); return false }
        val native = parser.parsePlmSet(runtimeState.plmSetPtr)
        val restored = applyPlmChanges(
            applyPlmChanges(native, room.plmChanges),
            selectedState?.plmChanges.orEmpty(),
        )
        _workingPlms.clear()
        _workingPlms.addAll(restored)

        val operation = EditOperation(
            description = "Restore ROM default door cap (${plm.x},${plm.y})",
            plmRemoves = removedChanges,
            itemScope = ItemStateScope.ALL_STATES,
        )
        recordPlmOperation(operation, before)
        postStatus("Restored the ROM's door cap for every room state at tile (${plm.x + 1}, ${plm.y + 1}).")
        return true
    }

    private fun gateBodyIds(shotId: Int): Set<Int> = when (shotId) {
        0xC836 -> setOf(0xC826, 0xC82A)
        0xC83A -> setOf(0xC82E, 0xC832)
        else -> emptySet()
    }

    private fun gatePartnerIds(plmId: Int): Set<Int> = when (plmId) {
        0xC826, 0xC82A -> setOf(0xC836)
        0xC82E, 0xC832 -> setOf(0xC83A)
        else -> gateBodyIds(plmId)
    }

    private fun plmPlacementScope(plmId: Int, x: Int, y: Int, override: ItemStateScope?): ItemStateScope {
        if (override != null) return override
        val existing = _workingPlms.singleOrNull { it.x == x && it.y == y && samePlmFamily(it.id, plmId) }
        return existing?.let { plmEditScope(it) } ?: itemEditScope
    }

    /** Never let the placement preference erase another branch's distinct object or behavior. */
    private fun validatePlmPlacement(plmId: Int, x: Int, y: Int, param: Int, scope: ItemStateScope,
                                     commands: List<ScrollCommand>? = null, geometryReference: ByteArray? = null,
                                     greyDoorUnlock: GreyDoorUnlock? = null, switchOptions: SwitchOptions = SwitchOptions.DEFAULT): Boolean = runCatching {
        require(x in 0 until workingBlocksWide && y in 0 until workingBlocksTall && x <= 255 && y <= 255) {
            "PLM placement must be inside the room and fit byte coordinates."
        }
        require(plmId in 1..0xFFFF && param in 0..0xFFFF) { "PLM types and parameters must fit a word." }
        if (plmId in setOf(0xC836, 0xC83A)) require(param in 0..14 && param % 2 == 0) { "Gate color/direction must use an even selector from 0 to 14." }
        if (plmId == 0xB76F) require((param and 255) in 0..7) { "Ordinary saves have only eight slots (0–7)." }
        if (commands != null) require(commands.all {
            it.screenIndex in 0 until (workingBlocksWide / 16) * (workingBlocksTall / 16) && it.scrollValue in 0..2
        }) { "Scroll commands must target existing room screens and valid colors." }
        if (isEditorItemPlm(plmId) && !validateItemPlacement(plmId, x, y, scope)) return false
        validatePlmSharedGeometry(plmId, x, y, scope == ItemStateScope.ALL_STATES, geometryReference)
        val lists = if (scope == ItemStateScope.ALL_STATES) {
            effectiveAuthoredStatePlms()
        } else {
            listOf("This state" to _workingPlms.toList())
        }
        val placingSwitch = ShotSwitch.isSwitch(plmId)
        val placement = RomParser.PlmEntry(plmId, x, y, param, greyDoorUnlock, switchOptions)
        ShotSwitch.validateOptions(placement)
        if (placingSwitch) {
            ShotSwitch.tileProblem(currentTilesetId, readBlockWord(x, y) ushr 12, readBts(x, y))?.let { error(it) }
            require(lists.isNotEmpty()) { "Load the room objects before placing a switch." }
            if (ShotSwitch.revealsItem(plmId)) {
                val tx = ShotSwitch.targetX(placement)
                val ty = ShotSwitch.targetY(placement)
                validatePlmSharedGeometry(plmId, tx, ty, scope == ItemStateScope.ALL_STATES, geometryReference)
                ShotSwitch.pickupTileProblem(tx, ty, readBlockWord(tx, ty) ushr 12, readBts(tx, ty))?.let { error(it) }
            }
        }
        val rewards = switchPickups()
        for ((stateName, entries) in lists) {
            if (!placingSwitch && entries.none { ShotSwitch.isSwitch(it.id) }) continue
            val after = entries.filterNot { it.x == x && it.y == y && samePlmFamily(it.id, plmId) } + placement
            ShotSwitch.validate(after, workingBlocksWide, workingBlocksTall, stateName, rewards)
            if (placingSwitch && scope == ItemStateScope.ALL_STATES) {
                val target = entries.single { ShotSwitch.pointsTo(placement, it, rewards) }
                require(target in _workingPlms) { "The target differs in $stateName. Select This state to link it here." }
            }
        }
        if (plmId in SCROLL_RUNTIME_PLM_IDS) {
            val warnings = linkedSetOf<String>()
            for ((stateName, statePlms) in lists) {
                val assessment = assessScrollPlmPlacement(
                    plmId = plmId,
                    x = x,
                    y = y,
                    roomBlocksWide = workingBlocksWide,
                    roomBlocksTall = workingBlocksTall,
                    plms = statePlms,
                    commands = commands,
                    initialScrolls = if (scope == ItemStateScope.THIS_STATE) _workingScrolls.toList() else emptyList(),
                )
                assessment.error?.let { problem ->
                    error(if (scope == ItemStateScope.ALL_STATES) "$stateName: $problem" else problem)
                }
                warnings += assessment.warnings
            }
            if (warnings.isNotEmpty()) postStatus(warnings.joinToString(" "))
        }
        if (scope == ItemStateScope.THIS_STATE) return true
        val room = project.rooms[project.roomKey(currentRoomId)]
        val selected = _workingPlms.filter { it.x == x && it.y == y && samePlmFamily(it.id, plmId) }
        for ((index, state) in lists.withIndex()) {
            val here = state.second.filter { it.x == x && it.y == y }
            require(here.count { samePlmFamily(it.id, plmId) } <= 1) {
                "Multiple matching PLMs in ${state.first}; review them before applying to all states."
            }
            for (old in here) {
                // Gate connectors and their shot blocks can legitimately share a tile.
                val gatePair = old.id in gateBodyIds(plmId) || plmId in gateBodyIds(old.id)
                // $DB44 selects an event pre-instruction and sleeps, without using X/Y
                // or drawing tiles ($84:DB1E..DB48). It is a verified script-only PLM.
                // Keep unknown helpers conservative; a name alone does not prove no footprint.
                val scriptOnly = old.id == 0xDB44 || plmId == 0xDB44
                val unrelated = plmId !in SCROLL_RUNTIME_PLM_IDS &&
                    !samePlmFamily(old.id, plmId) && !gatePair && !scriptOnly &&
                    (isEditorItemPlm(old.id) || RomParser.isStationPlm(old.id) || RomParser.isDoorCapPlm(old.id) ||
                        isEditorItemPlm(plmId) || RomParser.isStationPlm(plmId) || RomParser.isDoorCapPlm(plmId))
                require(!unrelated) { "${RomParser.plmDisplayName(old.id, old.param)} occupies this position in ${state.first}. Use This state or resolve the conflict first." }
                if (!samePlmFamily(old.id, plmId)) continue
                require(isEditorItemPlm(plmId) || old in selected ||
                    (old.id == plmId && old.param == param && old.greyDoorUnlock == greyDoorUnlock && old.switchOptions == switchOptions) ||
                    (plmId == 0xB703 && commands != null && scrollCommandsFor(old, room?.states?.getOrNull(index)?.id) == commands)) {
                    "A different ${RomParser.plmDisplayName(old.id, old.param)} exists in ${state.first}. Use This state; it was not overwritten."
                }
                if (plmId == 0xB703 && old !in selected) {
                    require(commands == null || scrollCommandsFor(old, room?.states?.getOrNull(index)?.id) == commands) {
                        "Different scroll commands exist in ${state.first}. Use This state."
                    }
                } else if (plmId == 0xB703 && commands != null && old in selected &&
                    room?.states?.getOrNull(index)?.id != currentPlmStateId()) {
                    require(scrollCommandsFor(old, room?.states?.getOrNull(index)?.id) == scrollCommandsFor(old)) {
                        "Different scroll commands exist in ${state.first}. Use This state."
                    }
                }
            }
        }
        true
    }.getOrElse { postStatus(it.message ?: "PLM scope needs review"); false }

    /** Allow cleanup of existing bad data, but never disconnect a currently valid extension. */
    private fun validateScrollPlmRemoval(plmId: Int, x: Int, y: Int, scope: ItemStateScope): Boolean = runCatching {
        if (plmId !in SCROLL_RUNTIME_PLM_IDS) return true
        val lists = if (scope == ItemStateScope.ALL_STATES) {
            effectiveAuthoredStatePlms()
        } else {
            listOf("This state" to _workingPlms.toList())
        }
        for ((stateName, statePlms) in lists) {
            val after = statePlms.filterNot { it.id == plmId && it.x == x && it.y == y }
            requireConnectedExtensions(stateName, statePlms, after)
        }
        true
    }.getOrElse { postStatus(it.message ?: "Scroll topology needs review"); false }

    private fun requireConnectedExtensions(stateName: String, statePlms: List<RomParser.PlmEntry>, after: List<RomParser.PlmEntry>) {
        val newlyDetached = after.filter { candidate ->
            candidate.id in SCROLL_EXTENSION_DIRECTIONS &&
                scrollExtensionConnectsToTrigger(candidate, statePlms) &&
                !scrollExtensionConnectsToTrigger(candidate, after)
        }
        require(newlyDetached.isEmpty()) {
            val count = newlyDetached.size
            "Removing this scroll object would detach $count extension${if (count == 1) "" else "s"} in $stateName. Remove the outer extensions first."
        }
    }

    /** The same coordinates must not silently target a different doorway/obstruction in another state. */
    private fun validatePlmSharedGeometry(plmId: Int, x: Int, y: Int, allStates: Boolean, geometryReference: ByteArray?,
                                          stateIds: Set<String>? = null) {
        val offsets = when {
            ShotSwitch.isSwitch(plmId) -> listOf(0 to 0)
            RomParser.isDoorCapPlm(plmId) -> if (RomParser.doorCapIsHorizontal(plmId))
                (0..3).map { it to 0 } else (0..3).map { 0 to it }
            plmId in setOf(0xC836, 0xC826, 0xC82A) -> (0..5).map { 0 to it }
            plmId in setOf(0xC83A, 0xC82E, 0xC832) -> (0..5).map { 0 to -it }
            else -> return
        }
        val points = offsets.map { (dx, dy) -> x + dx to y + dy }
        require(points.all { (px, py) -> px in 0 until workingBlocksWide && py in 0 until workingBlocksTall }) {
            "The complete gate/door-cap footprint must fit the room."
        }
        if (!allStates) return
        val parser = currentRomParser ?: return
        val room = project.rooms[project.roomKey(currentRoomId)] ?: return
        if (room.states.size < 2) return
        fun collision(data: ByteArray, point: Pair<Int, Int>): Pair<Int?, Int?> =
            levelWordAt(data, point.first, point.second, TILE_EDIT_LAYER_1, workingBlocksWide, workingBlocksTall)?.ushr(12) to
                levelBtsAt(data, point.first, point.second, workingBlocksWide)
        val selected = geometryReference ?: workingLevelData ?: error("Room layout is unavailable.")
        for (state in room.states.filter { it.id != currentPlmStateId() && (stateIds == null || it.id in stateIds) }) {
            val preview = if (geometryReference == null && state.resources.level == currentStateEdits()?.resources?.level)
                pendingEdits.toList() else emptyList()
            val other = effectiveLevelDataForState(room, state, parser, prospectiveLayoutEdits = preview)
                ?: error("State layout is unavailable.")
            require(points.all { collision(selected, it) == collision(other, it) }) {
                val kind = if (ShotSwitch.isSwitch(plmId)) "Switch tile" else "Gate/door-cap geometry"
                "$kind differs in ${stateDisplayName(state)}. Use This state or align the layouts first."
            }
        }
    }

    private fun itemEntriesAt(x: Int, y: Int): List<Pair<String, RomParser.PlmEntry>> =
        effectiveAuthoredStatePlms().flatMap { (stateName, plms) ->
            plms.filter { it.x == x && it.y == y && isEditorItemPlm(it.id) }
                .map { stateName to it }
        }

    private fun validateItemPlacement(plmId: Int, x: Int, y: Int, scope: ItemStateScope): Boolean {
        val family = itemFamilyName(plmId) ?: return true
        val candidates = if (scope == ItemStateScope.ALL_STATES) {
            itemEntriesAt(x, y)
        } else {
            _workingPlms.filter { it.x == x && it.y == y && isEditorItemPlm(it.id) }
                .map { "This state" to it }
        }
        val conflicts = candidates.filter { (_, entry) -> itemFamilyName(entry.id) != family }
        if (conflicts.isEmpty()) return true
        val states = conflicts.map { it.first }.distinct().joinToString()
        val existing = conflicts.mapNotNull { (_, entry) ->
            customItemNameForPlm(entry.id) ?: RomParser.itemNameForPlm(entry.id)
        }.distinct().joinToString()
        postStatus(
            "Cannot place ${customItemNameForPlm(plmId) ?: RomParser.itemNameForPlm(plmId) ?: family} at ($x,$y) for " +
                "${if (scope == ItemStateScope.ALL_STATES) "all states" else "this state"}: " +
                "$existing already occupies that item position in $states. Remove it first.",
        )
        return false
    }

    /**
     * Canonicalize one object into the room-wide PLM stream. State-local
     * overrides for the same object family are removed so no current branch can
     * mask it, while the room-wide remove/add pair also governs future states.
     */
    private fun addItemToAllStates(plmId: Int, x: Int, y: Int, param: Int, unlock: GreyDoorUnlock? = null,
                                   switchOptions: SwitchOptions = SwitchOptions.DEFAULT): List<PlmChange> {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        val familyEntries = effectiveAuthoredStatePlms().flatMap { it.second }
            .filter { it.x == x && it.y == y && samePlmFamily(it.id, plmId) }
        val ids = (familyEntries.map { it.id } + plmId).distinct()
        fun isFamilyChange(change: PlmChange): Boolean =
            change.x == x && change.y == y && samePlmFamily(change.plmId, plmId)

        roomEdits.plmChanges.removeAll(::isFamilyChange)
        for (state in roomEdits.states) state.plmChanges.removeAll(::isFamilyChange)

        val removals = ids.map { PlmChange("remove", it, x, y, param) }
        roomEdits.plmChanges.addAll(removals)
        roomEdits.plmChanges.add(PlmChange("add", plmId, x, y, param, unlock, switchOptions))
        _workingPlms.removeAll { it.x == x && it.y == y && samePlmFamily(it.id, plmId) }
        _workingPlms.add(RomParser.PlmEntry(plmId, x, y, param, unlock, switchOptions))
        return familyEntries.distinct().map { it.change("remove") }
    }

    private fun removeItemFromAllStates(plm: RomParser.PlmEntry): List<PlmChange> {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        val familyEntries = effectiveAuthoredStatePlms().flatMap { it.second }
            .filter { it.x == plm.x && it.y == plm.y && samePlmFamily(it.id, plm.id) }
        val ids = (familyEntries.map { it.id } + plm.id).distinct()
        fun isFamilyChange(change: PlmChange): Boolean =
            change.x == plm.x && change.y == plm.y && samePlmFamily(change.plmId, plm.id)

        roomEdits.plmChanges.removeAll(::isFamilyChange)
        for (state in roomEdits.states) state.plmChanges.removeAll(::isFamilyChange)
        val removals = ids.map { PlmChange("remove", it, plm.x, plm.y, plm.param) }
        roomEdits.plmChanges.addAll(removals)
        _workingPlms.removeAll {
            it.x == plm.x && it.y == plm.y && samePlmFamily(it.id, plm.id)
        }
        return removals
    }

    private fun currentEnemyChanges(): MutableList<EnemyChange> =
        currentStateEdits()?.enemyChanges ?: project.getOrCreateRoom(currentRoomId).enemyChanges

    private fun currentScrollChanges(): MutableList<ScrollChange> =
        currentStateEdits()?.scrollChanges ?: project.getOrCreateRoom(currentRoomId).scrollChanges

    private fun currentScrollCommands(): MutableMap<String, MutableList<ScrollCommand>> =
        currentStateEdits()?.customScrollCommands ?: project.getOrCreateRoom(currentRoomId).customScrollCommands

    private fun replaySavedRoomEdits(savedRoom: RoomEdits, effectiveWidth: Int, roomKey: String) {
        // Replay saved tile edits
        if (savedRoom.operations.isNotEmpty()) {
            var count = 0
            for (op in savedRoom.operations) {
                for (edit in op.edits) {
                    applyTileEdit(edit, useNew = true)
                    count++
                }
                undoStack.add(op)
            }
            undoVersion++
            logHistory.log("Replayed $count saved edits for room 0x$roomKey")
        }
        _workingPlms.replayPlmChanges(savedRoom.plmChanges)
        // Replay saved door changes (last change per index wins)
        for (dc in savedRoom.effectiveDoorChanges) {
            if (dc.doorIndex in 0 until _workingDoors.size) {
                _workingDoors[dc.doorIndex] = _workingDoors[dc.doorIndex].withDoorChange(dc)
            }
        }
        // Replay saved scroll changes (use effective width, not ROM width)
        for (sc in savedRoom.scrollChanges) {
            val idx = sc.screenY * effectiveWidth + sc.screenX
            if (idx in _workingScrolls.indices) _workingScrolls[idx] = sc.newValue
        }
        if (savedRoom.scrollChanges.isNotEmpty()) scrollVersion++
        // Replay saved enemy changes (including extra fields)
        for (ec in savedRoom.enemyChanges) {
            when (ec.action) {
                "add" -> _workingEnemies.add(
                    RomParser.EnemyEntry(ec.enemyId, ec.x, ec.y, ec.initParam, ec.properties,
                        ec.extra1, ec.extra2, ec.extra3)
                )
                "remove" -> if (ec.origIndex != null) {
                    val index = _workingEnemies.indexOfEnemyChangeOriginal(ec)
                    if (index >= 0) _workingEnemies.removeAt(index)
                } else {
                    _workingEnemies.removeAll {
                        it.id == ec.enemyId && it.x == ec.origX && it.y == ec.origY
                    }
                }
                "update" -> {
                    val idx = _workingEnemies.indexOfEnemyChangeOriginal(ec)
                    if (idx >= 0) {
                        _workingEnemies[idx] = RomParser.EnemyEntry(
                            ec.enemyId, ec.x, ec.y, ec.initParam, ec.properties,
                            ec.extra1, ec.extra2, ec.extra3
                        )
                    }
                }
            }
        }
        val selectedState = selectedStateEdits(savedRoom)
        selectedState?.let { stateEdits ->
            savedRoom.levelResourceOperations[stateEdits.resources.level]?.let { resourceOperations ->
                var resourceTileCount = 0
                for (operation in resourceOperations) {
                    for (edit in operation.edits) {
                        applyTileEdit(edit, useNew = true)
                        resourceTileCount++
                    }
                    undoStack.add(operation)
                }
                if (resourceOperations.isNotEmpty()) undoVersion++
                if (resourceTileCount > 0) {
                    logHistory.log(
                        "Replayed $resourceTileCount layout-resource edits for room 0x$roomKey " +
                            "resource ${stateEdits.resources.level}"
                    )
                }
            }
            replayStateEdits(stateEdits, effectiveWidth, roomKey)
            if (savedRoom.embeddedLayer2Overrides[stateEdits.resources.level] == false) {
                workingLevelData = workingLevelData?.let { withEmbeddedLayer2(it, workingBlocksWide * workingBlocksTall, false) }
                activeRoomLayer = RoomEditLayer.LAYER1
            }
        }
        restoreRoomHistoryOrder(savedRoom, selectedState)
    }

    private fun restoreRoomHistoryOrder(room: RoomEdits, state: RoomStateEdits?) {
        val ordered = undoStack.filter { it.historyOrder != null }
        if (ordered.isEmpty()) return
        val layoutOrders = ordered.filter { it.edits.isNotEmpty() }.mapNotNull { it.historyOrder }.toSet()
        // A shared layout can carry a station placed from a sibling state.
        val siblingObjects = room.states.asSequence().filter { it.id != state?.id }
            .flatMap { it.operations.asSequence() }
            .filter { it.plmHistory != null && it.historyOrder in layoutOrders }
        val transactions = (ordered.asSequence() + siblingObjects).groupBy { requireNotNull(it.historyOrder) }
        undoStack.removeAll { it.historyOrder != null }
        for (parts in transactions.toSortedMap().values) {
            val layout = parts.firstOrNull { it.edits.isNotEmpty() }
            val objects = parts.firstOrNull { it.hasNonLayoutChanges() }
            // After source adoption, a mixed operation still owns layout edits that cannot be undone on their own.
            if (room.asmPlmSourceVersion != 0 && objects?.plmHistory != null && layout == null) continue
            undoStack.add(if (objects != null && layout != null) objects.copy(edits = layout.edits) else parts.first())
        }
    }

    private fun replayStateEdits(stateEdits: RoomStateEdits, effectiveWidth: Int, roomKey: String) {
        var tileCount = 0
        for (op in stateEdits.operations) {
            for (edit in op.edits) {
                applyTileEdit(edit, useNew = true)
                tileCount++
            }
            undoStack.add(op)
        }
        if (stateEdits.operations.isNotEmpty()) undoVersion++
        _workingPlms.replayPlmChanges(stateEdits.plmChanges)
        for (change in stateEdits.scrollChanges) {
            val index = change.screenY * effectiveWidth + change.screenX
            if (index in _workingScrolls.indices) _workingScrolls[index] = change.newValue
        }
        if (stateEdits.scrollChanges.isNotEmpty()) scrollVersion++
        for (change in stateEdits.enemyChanges) {
            when (change.action) {
                "add" -> _workingEnemies.add(
                    RomParser.EnemyEntry(
                        change.enemyId, change.x, change.y, change.initParam, change.properties,
                        change.extra1, change.extra2, change.extra3,
                    )
                )
                "remove" -> if (change.origIndex != null) {
                    val index = _workingEnemies.indexOfEnemyChangeOriginal(change)
                    if (index >= 0) _workingEnemies.removeAt(index)
                } else {
                    _workingEnemies.removeAll {
                        it.id == change.enemyId && it.x == change.origX && it.y == change.origY
                    }
                }
                "update" -> {
                    val index = _workingEnemies.indexOfEnemyChangeOriginal(change)
                    if (index >= 0) {
                        _workingEnemies[index] = RomParser.EnemyEntry(
                            change.enemyId, change.x, change.y, change.initParam, change.properties,
                            change.extra1, change.extra2, change.extra3,
                        )
                    }
                }
            }
        }
        if (tileCount > 0) {
            logHistory.log("Replayed $tileCount state-specific edits for room 0x$roomKey state ${stateEdits.id}")
        }
    }

    /**
     * Preview a different room state from its complete set of state-owned
     * resources. Common room edits are replayed because they apply to every state;
     * selecting a preview must not make already-saved edits disappear.
     */
    fun switchRoomState(stateIndex: Int, romParser: RomParser) {
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val stateId = roomEdits.states.firstOrNull { it.sourceStateIndex == stateIndex }?.id ?: return
        switchRoomState(stateId, romParser)
    }

    fun switchRoomState(stateId: String, romParser: RomParser) {
        dismissPendingLayoutEditScope()
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val selectedState = roomEdits.stateEditsForId(stateId) ?: return
        val baseStateIndex = selectedState.baseSourceStateIndex() ?: return
        val room = romParser.readRoomHeader(currentRoomId) ?: return
        if (baseStateIndex !in romParser.parseRoomStatesWithData(currentRoomId).indices) return
        currentStateIndex = baseStateIndex
        currentStateId = selectedState.id
        installRoomState(room, roomEdits, romParser, entering = false)
        logHistory.log(
            "Switched to state '${selectedState.id}' (source $baseStateIndex): " +
                "${stateDisplayName(selectedState)} (enemies=${_workingEnemies.size}, PLMs=${_workingPlms.size})"
        )
    }

    /**
     * Overlay the selected runtime state's complete 26-byte record onto the
     * shared room header. Canvas renderers use this so FX, liquids, separate
     * backgrounds, and other state-owned resources change with the preview.
     */
    internal fun applyCurrentStateData(room: Room, romParser: RomParser): Room {
        val roomEdits = project.rooms[project.roomKey(room.roomId)]
        val selectedState = selectedStateEdits(roomEdits)
        val baseStateIndex = selectedState?.baseSourceStateIndex() ?: currentStateIndex
        return RoomStateLoader.header(room, roomEdits, selectedState, baseStateIndex, romParser)
    }

    internal fun roomHeaderForRender(room: Room, romParser: RomParser): Room =
        applyCurrentStateData(applyHeaderChanges(room), romParser)

    internal fun libraryBackgroundContext(source: EditableLibraryBackground): LibraryBackgroundEditingContext? {
        val parser = currentRomParser ?: return null
        val state = currentStateEdits() ?: return null
        val room = project.getOrCreateRoom(currentRoomId)
        val nativeStates = parser.parseRoomStatesWithData(currentRoomId)
        val sharingStates = room.effectiveStates.filter { candidate ->
            (candidate.libraryBackgroundPointer ?: candidate.baseSourceStateIndex()?.let(nativeStates::getOrNull)?.bgDataPtr) == source.pointer
        }.associate { it.id to stateDisplayName(it) }
        if (state.id !in sharingStates) return null
        val edits = state.libraryBackgroundEdits
        val tilemap = if (edits == null) source.tilemap else source.applyEdits(edits) ?: return null
        return LibraryBackgroundEditingContext(currentRoomId, state.id, sharingStates, source, tilemap)
    }

    internal fun editLibraryBackground(
        context: LibraryBackgroundEditingContext,
        changes: Map<Int, Int>,
        scope: LayoutEditScope,
    ): Boolean {
        if (context.roomId != currentRoomId || changes.isEmpty()) return false
        val live = libraryBackgroundContext(context.source) ?: return false
        if (context.stateId != live.stateId || !context.tilemap.words.contentEquals(live.tilemap.words)) return false
        val source = live.source.tilemap
        if (changes.any { (index, word) -> index !in source.words.indices || word !in 0..0xFFFF }) return false
        val targets = project.getOrCreateRoom(currentRoomId).effectiveStates.filter {
            it.id == live.stateId || scope == LayoutEditScope.ALL_SHARING_STATES && it.id in live.sharingStates
        }
        val before = targets.associate { it.id to it.libraryBackgroundState() }
        val after = targets.associate { state ->
            val previous = state.libraryBackgroundEdits
            if (previous != null && live.source.applyEdits(previous) == null) return false
            val words = previous?.words.orEmpty().toMutableMap()
            changes.forEach { (index, word) ->
                if (source.words[index] == word) words.remove(index) else words[index] = word
            }
            val edits = if (words.isEmpty()) null else LibraryBackgroundEdits(
                live.source.pointer, source.widthTiles, source.heightTiles, words.toMap(),
            )
            state.id to LibraryBackgroundState(state.libraryBackgroundPointer, edits, state.reskinBackgroundPointer)
        }
        if (before == after) return false
        recordLibraryBackgroundChange("Edit $LIBRARY_BG_LABEL", before, after)
        return true
    }

    internal fun selectLibraryBackground(pointer: Int, parser: RomParser): Boolean {
        require(currentRomParser === parser) { "Reopen the room before changing its background." }
        val state = requireNotNull(currentStateEdits()) { "Select an editable room state first." }
        val native = state.baseSourceStateIndex()?.let { parser.parseRoomStatesWithData(currentRoomId).getOrNull(it) }
        checkNotNull(native) { "The state has no readable background pointer." }
        if ((state.libraryBackgroundPointer ?: native.bgDataPtr) == pointer) return false
        require(pointer == 0 || pointer == native.bgDataPtr || parser.readEditableLibraryBackground(pointer) != null) {
            "The selected $LIBRARY_BG_LABEL is unavailable."
        }
        // A deliberate clear must remain distinguishable from an untouched state on a later reskin.
        val updated = LibraryBackgroundState(pointer.takeUnless { it != 0 && it == native.bgDataPtr }, null)
        recordLibraryBackgroundChange("Change $LIBRARY_BG_LABEL", mapOf(state.id to state.libraryBackgroundState()), mapOf(state.id to updated))
        return true
    }

    private fun RoomStateEdits.libraryBackgroundState() = LibraryBackgroundState(
        libraryBackgroundPointer, libraryBackgroundEdits, reskinBackgroundPointer,
    )

    internal fun setEmbeddedBackgroundEnabled(enabled: Boolean, parser: RomParser): Boolean {
        require(currentRomParser === parser) { "Reopen the room before changing its background." }
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null) {
            "Finish the current tile stroke or selection first."
        }
        val state = requireNotNull(currentStateEdits()) { "Select an editable room state first." }
        if (canEditEmbeddedLayer2() == enabled) return false
        if (hasManagedLayouts()) {
            val layouts = requireNotNull(asmPlmSourceBridge).layouts
            if (!layouts.setEmbeddedLayer2(currentRoomId, state.id, enabled)) return false
            refreshLayoutSource()
            markDirty()
            return true
        }
        val room = project.getOrCreateRoom(currentRoomId)
        val resource = state.resources.level
        val before = room.embeddedLayer2Overrides[resource]
        applyEmbeddedBackgroundOverride(room, state, parser, enabled)
        undoStack.add(EditOperation(
            if (enabled) "Add ${TileOverlay.LAYER2.label}" else "Remove ${TileOverlay.LAYER2.label}",
            embeddedLayer2Change = EmbeddedLayer2Change(currentRoomId, resource, before, enabled),
        ))
        redoStack.clear()
        undoVersion++
        return true
    }

    private fun applyEmbeddedBackgroundOverride(room: RoomEdits, state: RoomStateEdits, parser: RomParser, enabled: Boolean?) {
        val updated = requireNotNull(effectiveLevelDataForState(room, state, parser, embeddedLayer2 = enabled)) {
            "The current layout could not be read."
        }
        val resource = state.resources.level
        if (enabled == null) room.embeddedLayer2Overrides.remove(resource) else room.embeddedLayer2Overrides[resource] = enabled
        workingLevelData = updated
        if (!canEditEmbeddedLayer2()) activeRoomLayer = RoomEditLayer.LAYER1
        mapSelStart = null
        mapSelEnd = null
        markDirty()
        editVersion++
    }

    private fun restoreEmbeddedBackground(operation: EditOperation, undo: Boolean): Boolean {
        val change = requireNotNull(operation.embeddedLayer2Change)
        val parser = currentRomParser ?: return false
        val state = currentStateEdits() ?: return false
        if (currentRoomId != change.roomId || state.resources.level != change.layoutId || hasManagedLayouts()) return false
        val room = project.getOrCreateRoom(currentRoomId)
        if (room.embeddedLayer2Overrides[change.layoutId] != if (undo) change.after else change.before) return false
        applyEmbeddedBackgroundOverride(room, state, parser, if (undo) change.before else change.after)
        val from = if (undo) undoStack else redoStack
        val to = if (undo) redoStack else undoStack
        from.removeAt(from.lastIndex)
        to.add(operation)
        undoVersion++
        return true
    }

    private fun recordLibraryBackgroundChange(
        description: String,
        before: Map<String, LibraryBackgroundState>,
        after: Map<String, LibraryBackgroundState>,
    ) {
        val states = project.getOrCreateRoom(currentRoomId).states
        for ((id, background) in after) {
            val state = states.single { it.id == id }
            state.libraryBackgroundPointer = background.pointer
            state.reskinBackgroundPointer = background.reskinPointer
            state.libraryBackgroundEdits = background.edits
        }
        undoStack.add(EditOperation(
            description,
            libraryBackgroundChange = LibraryBackgroundChange(currentRoomId, before, after),
        ))
        redoStack.clear()
        undoVersion++
        markDirty()
        editVersion++
    }

    private fun restoreLibraryBackground(operation: EditOperation, undo: Boolean): Boolean {
        val change = requireNotNull(operation.libraryBackgroundChange)
        val edits = if (undo) change.before else change.after
        val from = if (undo) undoStack else redoStack
        val to = if (undo) redoStack else undoStack
        if (change.roomId != currentRoomId) return false
        val states = project.getOrCreateRoom(change.roomId).states.filter { it.id in edits }
        if (states.size != edits.size) return false
        states.forEach { state ->
            val background = edits.getValue(state.id)
            state.libraryBackgroundPointer = background.pointer
            state.reskinBackgroundPointer = background.reskinPointer
            state.libraryBackgroundEdits = background.edits
        }
        from.removeAt(from.lastIndex)
        to.add(operation)
        undoVersion++
        markDirty()
        editVersion++
        return true
    }

    fun readBlockWord(bx: Int, by: Int): Int {
        val data = workingLevelData ?: return 0
        val idx = by * workingBlocksWide + bx
        val offset = 2 + idx * 2
        if (offset + 1 >= data.size) return 0
        return ((data[offset + 1].toInt() and 0xFF) shl 8) or (data[offset].toInt() and 0xFF)
    }

    fun readBts(bx: Int, by: Int): Int {
        val data = workingLevelData ?: return 0
        val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        val idx = by * workingBlocksWide + bx
        val btsOffset = 2 + layer1Size + idx
        if (btsOffset >= data.size) return 0
        return data[btsOffset].toInt() and 0xFF
    }

    private fun embeddedLayer2StartOffset(data: ByteArray): Int? {
        if (workingBlocksWide <= 0 || workingBlocksTall <= 0) return null
        return embeddedLayer2StartOffset(data, workingBlocksWide * workingBlocksTall)
    }

    fun canEditEmbeddedLayer2(): Boolean =
        workingLevelData?.let { embeddedLayer2StartOffset(it) != null } == true

    fun readLayer2BlockWord(bx: Int, by: Int): Int {
        val data = workingLevelData ?: return 0
        if (bx < 0 || by < 0 || bx >= workingBlocksWide || by >= workingBlocksTall) return 0
        val start = embeddedLayer2StartOffset(data) ?: return 0
        val idx = by * workingBlocksWide + bx
        val offset = start + idx * 2
        if (offset + 1 >= data.size) return 0
        return ((data[offset + 1].toInt() and 0xFF) shl 8) or (data[offset].toInt() and 0xFF)
    }

    private fun readOriginalBlockWord(bx: Int, by: Int): Int {
        val data = originalLevelData ?: return 0
        val idx = by * workingBlocksWide + bx
        val offset = 2 + idx * 2
        if (offset + 1 >= data.size) return 0
        return ((data[offset + 1].toInt() and 0xFF) shl 8) or (data[offset].toInt() and 0xFF)
    }

    private fun readOriginalBts(bx: Int, by: Int): Int {
        val data = originalLevelData ?: return 0
        val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        val idx = by * workingBlocksWide + bx
        val btsOffset = 2 + layer1Size + idx
        if (btsOffset >= data.size) return 0
        return data[btsOffset].toInt() and 0xFF
    }

    private fun writeBts(bx: Int, by: Int, bts: Int) {
        val data = workingLevelData ?: return
        val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        val idx = by * workingBlocksWide + bx
        val btsOffset = 2 + layer1Size + idx
        if (btsOffset < data.size) data[btsOffset] = bts.toByte()
    }

    private fun writeBlockWord(bx: Int, by: Int, word: Int) {
        val data = workingLevelData ?: return
        val idx = by * workingBlocksWide + bx
        val offset = 2 + idx * 2
        if (offset + 1 >= data.size) return
        data[offset] = (word and 0xFF).toByte()
        data[offset + 1] = ((word shr 8) and 0xFF).toByte()
    }

    private fun writeLayer2BlockWord(bx: Int, by: Int, word: Int) {
        val data = workingLevelData ?: return
        if (bx < 0 || by < 0 || bx >= workingBlocksWide || by >= workingBlocksTall) return
        val start = embeddedLayer2StartOffset(data) ?: return
        val idx = by * workingBlocksWide + bx
        val offset = start + idx * 2
        if (offset + 1 >= data.size) return
        val layer2Word = word and 0x0FFF
        data[offset] = (layer2Word and 0xFF).toByte()
        data[offset + 1] = ((layer2Word shr 8) and 0xFF).toByte()
    }

    private fun applyTileEdit(edit: TileEdit, useNew: Boolean) {
        val word = if (useNew) edit.newBlockWord else edit.oldBlockWord
        val bts = if (useNew) edit.newBts else edit.oldBts
        if (edit.layer == TILE_EDIT_LAYER_2) {
            writeLayer2BlockWord(edit.blockX, edit.blockY, word)
        } else {
            writeBlockWord(edit.blockX, edit.blockY, word)
            writeBts(edit.blockX, edit.blockY, bts)
        }
    }

    // ─── Paint / Erase / Fill ───────────────────────────────────

    fun beginStroke() {
        // A lost mouse release must not strand a preview outside the undo/model history.
        if (pendingSourcePattern != null) rollbackSourcePattern()
        else if (hasManagedLayouts() && pendingEdits.isNotEmpty()) pendingEdits.asReversed().forEach { applyTileEdit(it, useNew = false) }
        pendingEdits.clear()
        pendingPositions.clear()
        pendingPlmAdds.clear()
        pendingPlmRemoves.clear()
        pendingItemBefore = null
        pendingItemScope = null
        refreshLayoutSource()
        pendingPlmGeometry = workingLevelData?.copyOf()
    }

    private fun rollbackSourcePattern() {
        val stroke = pendingSourcePattern ?: return
        if (project === stroke.owner && currentRoomId == stroke.room.roomId &&
            workingBlocksWide == stroke.width && workingBlocksTall == stroke.height) {
            pendingEdits.asReversed().forEach { applyTileEdit(it, useNew = false) }
            _workingPlms.clear()
            _workingPlms.addAll(stroke.plmsBefore)
            refreshLinkedPlms()
            editVersion++
        }
        pendingSourcePattern = null
        pendingEdits.clear()
        pendingPositions.clear()
        pendingPlmAdds.clear()
        pendingPlmRemoves.clear()
    }

    private fun prepareSourcePattern(): Boolean = runCatching {
        if (pendingSourcePattern != null) return true
        require(pendingEdits.isEmpty()) { "Finish the current tile stroke before switching to a functional pattern." }
        if (!hasManagedPlms()) require(ensureCurrentPlmSource(currentRomParser?.readRoomHeader(currentRoomId)?.name ?: "Room")) {
            plmSourceMigrationProblem ?: "Object source is unavailable."
        }
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val room = project.rooms.getValue(project.roomKey(currentRoomId))
        val state = requireNotNull(currentStateEdits()) { "Select a room state before painting objects." }
        val view = bridge.managedView(currentRoomId, state.id)
        require(view.problem == null) { view.problem ?: "Review invalid object source first." }
        pendingSourcePattern = SourcePatternStroke(project, room, state.id, state.resources.level,
            workingBlocksWide, workingBlocksTall, bridge.sourceText(), _workingPlms.toList())
        true
    }.getOrElse { postStatus("Pattern blocked: ${it.message}"); false }

    /** Paint the full brush at map position (bx, by). Returns true if anything changed. */
    fun paintAt(bx: Int, by: Int): Boolean =
        doorStamp?.let { placeDoorStamp(it, bx, by) } ?: paintAt(bx, by, brush)

    private fun paintAt(bx: Int, by: Int, stamp: TileBrush?): Boolean {
        if (!allowOrQueueLayoutEdit {
                beginStroke()
                paintAt(bx, by, stamp)
                endStroke()
            }
        ) return false
        if (activeRoomLayer == RoomEditLayer.LAYER2) return paintLayer2At(bx, by)
        val b = stamp ?: return false
        if (pendingPlmGeometry == null) pendingPlmGeometry = workingLevelData?.copyOf()
        val functional = (0 until b.rows).any { r -> (0 until b.cols).any { c -> b.plmAt(r, c)?.first?.let { it != 0 } == true } }
        if (functional) {
            if (hasManagedPlms() || usesRoomAsmAuthoring) {
                if (b.plmOverrides.values.any { it.first == 0xB703 }) {
                    postStatus("Use Add scroll trigger to place its command list; a tile pattern cannot copy that linked resource.")
                    return false
                }
                if (!prepareSourcePattern()) return false
            } else if (blockLinkedPlmMutation(allStates = itemEditScope == ItemStateScope.ALL_STATES)) return false
        }
        // A brush stamp may contain both decorative tiles and a functional PLM.
        // If the PLM cannot be represented (for example, all save slots are in
        // use), roll back this whole stamp while preserving earlier drag-stroke
        // stamps that are already pending.
        val editCheckpoint = pendingEdits.size
        val plmAddCheckpoint = pendingPlmAdds.size
        val plmRemoveCheckpoint = pendingPlmRemoves.size
        val sourceStampCheckpoint = pendingSourcePattern?.stamps?.size ?: 0
        val positionsBefore = pendingPositions.toSet()
        val pendingItemBeforeCheckpoint = pendingItemBefore
        val pendingItemScopeCheckpoint = pendingItemScope
        val workingPlmsBefore = _workingPlms.toList()
        val roomKey = project.roomKey(currentRoomId)
        val existingRoomEdits = project.rooms[roomKey]
        val plmScopeBefore = itemScopeSnapshot()
        val roomSaveSpawnsBefore = existingRoomEdits?.saveStationSpawns?.toList()
        val dirtyBefore = dirty
        val editVersionBefore = editVersion
        fun rollbackStamp() {
            val newEdits = pendingEdits.subList(editCheckpoint, pendingEdits.size).toList()
            for (edit in newEdits.asReversed()) applyTileEdit(edit, useNew = false)
            for (edit in newEdits) {
                pendingPositions.remove(
                    (edit.blockX.toLong() shl 32) or (edit.blockY.toLong() and 0xFFFFFFFFL)
                )
            }
            pendingEdits.subList(editCheckpoint, pendingEdits.size).clear()
            pendingPlmAdds.subList(plmAddCheckpoint, pendingPlmAdds.size).clear()
            pendingPlmRemoves.subList(plmRemoveCheckpoint, pendingPlmRemoves.size).clear()
            pendingSourcePattern?.stamps?.let { it.subList(sourceStampCheckpoint, it.size).clear() }
            pendingPositions.clear()
            pendingPositions.addAll(positionsBefore)
            pendingItemBefore = pendingItemBeforeCheckpoint
            pendingItemScope = pendingItemScopeCheckpoint
            _workingPlms.clear()
            _workingPlms.addAll(workingPlmsBefore)
            if (existingRoomEdits == null) {
                project.rooms.remove(roomKey)
            } else {
                restoreItemScopeSnapshot(plmScopeBefore)
                existingRoomEdits.saveStationSpawns.clear()
                existingRoomEdits.saveStationSpawns.addAll(roomSaveSpawnsBefore.orEmpty())
            }
            dirty = dirtyBefore
            editVersion = editVersionBefore
        }
        var changed = false
        for (r in 0 until b.rows) {
            for (c in 0 until b.cols) {
                val cellKey = (r.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL)
                if (cellKey in b.skipCells) continue
                val tx = bx + if (b.hFlip) (b.cols - 1 - c) else c
                val ty = by + if (b.vFlip) (b.rows - 1 - r) else r
                if (tx < 0 || ty < 0 || tx >= workingBlocksWide || ty >= workingBlocksTall) continue
                val key = (tx.toLong() shl 32) or (ty.toLong() and 0xFFFFFFFFL)
                if (pendingPositions.contains(key)) continue
                val oldWord = readBlockWord(tx, ty)
                val newWord = b.blockWordAt(r, c)
                val oldBts = readBts(tx, ty)
                val newBts = b.btsAt(r, c)
                val tileChanged = oldWord != newWord || oldBts != newBts
                val plm = b.plmAt(r, c)
                val placePlm = plm != null && plm.first != 0 && (pendingSourcePattern != null ||
                    _workingPlms.none { it.x == tx && it.y == ty && it.id == plm.first })
                if (!tileChanged && !placePlm) continue
                if (tileChanged) {
                    writeBlockWord(tx, ty, newWord)
                    writeBts(tx, ty, newBts)
                    pendingEdits.add(TileEdit(tx, ty, oldWord, newWord, oldBts, newBts))
                }
                pendingPositions.add(key)
                changed = true
                // Collect pattern PLMs for grouped undo (applied in endStroke)
                if (plm != null && plm.first != 0) {
                    val plmId = plm.first
                    val param = plm.second
                    val isItem = isEditorItemPlm(plmId)
                    val scope = plmPlacementScope(plmId, tx, ty, null)
                    if (isItem && !validateItemPlacement(plmId, tx, ty, scope)) {
                        rollbackStamp()
                        return false
                    }
                    val family = itemFamilyName(plmId)
                    val existing = _workingPlms.filter {
                        it.x == tx && it.y == ty &&
                            (it.id == plmId || (ShotSwitch.isSwitch(plmId) && ShotSwitch.isSwitch(it.id)) ||
                                (family != null && itemFamilyName(it.id) == family) ||
                                (RomParser.isRefillStationPlm(it.id) && RomParser.isRefillStationPlm(plmId)))
                    }
                    // Repainting an existing save-station pattern must retain its
                    // AreaSave index. Older builds treated the pattern's 0x8000
                    // parameter as a request for a new index, which could leave
                    // the PLM pointing at another room's save record.
                    val retainedSaveParam = existing.singleOrNull()
                        ?.takeIf { plmId == 0xB76F && param == 0x8000 }
                        ?.param
                    val retainedItemParam = existing.singleOrNull()
                        ?.takeIf { isItem && param == 0 }
                        ?.param
                    val actualParam = if (pendingSourcePattern != null && plmId == 0xB76F && retainedSaveParam == null && param == 0x8000) {
                        runCatching { requireNotNull(asmPlmSourceBridge).availableSaveSlot(currentRoomId, currentArea,
                            pendingSourcePattern!!.stamps.mapNotNull { it.save?.slot }.toSet())?.let { 0x8000 or it }
                            ?: error("No free ordinary save slot in this area (maximum eight).")
                        }.getOrElse { postStatus(it.message ?: "Save allocation failed"); null }
                    } else retainedSaveParam ?: retainedItemParam ?: autoAssignParam(plmId, param)
                    if (actualParam == null) {
                        rollbackStamp()
                        return false
                    }
                    if (!validatePlmPlacement(plmId, tx, ty, actualParam, scope, geometryReference = pendingPlmGeometry)) {
                        rollbackStamp()
                        return false
                    }
                    val bodyIds = gateBodyIds(plmId)
                    val companion = if (bodyIds.isNotEmpty()) {
                        val bodies = _workingPlms.filter { it.x == tx && it.y == ty && it.id in bodyIds }
                        if (bodies.size > 1) { rollbackStamp(); postStatus("Multiple gate bodies; review them first."); return false }
                        bodies.singleOrNull() ?: RomParser.PlmEntry(if (plmId == 0xC836) 0xC82A else 0xC832, tx, ty, 0x8000)
                    } else null
                    if (companion != null && !validatePlmPlacement(companion.id, tx, ty, companion.param, scope, geometryReference = pendingPlmGeometry)) {
                        rollbackStamp()
                        return false
                    }
                    if (pendingSourcePattern != null) {
                        val staged = runCatching {
                            val bridge = requireNotNull(asmPlmSourceBridge)
                            val replaceIds = (effectiveAuthoredStatePlms().flatMap { it.second }.filter { samePlmFamily(it.id, plmId) }
                                .map { it.id } + plmId + bodyIds).toSet()
                            val spawn = if (plmId == 0xB76F) {
                                val slot = actualParam and 255
                                val saved = bridge.saveSpawn(currentRoomId, currentArea, slot)?.takeUnless { it.cleared }
                                val derived = deriveSaveStationSpawn(tx, ty, slot)
                                val values = if (retainedSaveParam != null) saved?.words ?: currentAreaRomSaveEntries[slot]
                                    ?.takeIf { it.roomId == currentRoomId }?.words() else null
                                saved?.takeIf { retainedSaveParam != null } ?: if (values != null) roomSaveResource(currentRoomId, currentArea, slot, values) else derivedSourceSaveResource(derived, currentAreaRomSaveEntries[slot]?.doorBts ?: 0)
                            } else null
                            val entry = RomParser.PlmEntry(plmId, tx, ty, actualParam)
                            pendingSourcePattern!!.stamps += AsmPlmStamp(entry, scope == ItemStateScope.ALL_STATES,
                                listOfNotNull(companion), replaceIds, spawn)
                            _workingPlms.removeAll { it.x == tx && it.y == ty && it.id in replaceIds }
                            _workingPlms.addAll(listOfNotNull(companion))
                            _workingPlms.add(entry)
                        }
                        if (staged.isFailure) {
                            rollbackStamp()
                            postStatus("Pattern blocked: ${staged.exceptionOrNull()?.message}")
                            return false
                        }
                        continue
                    }
                    if (pendingItemBefore == null) pendingItemBefore = plmScopeBefore
                    if (pendingItemScope == null || scope == ItemStateScope.ALL_STATES) pendingItemScope = scope
                    if (scope == ItemStateScope.ALL_STATES) {
                        if (companion != null) {
                            pendingPlmRemoves.addAll(addItemToAllStates(companion.id, tx, ty, companion.param))
                            pendingPlmAdds.add(PlmChange("add", companion.id, tx, ty, companion.param))
                        }
                        val removed = addItemToAllStates(plmId, tx, ty, actualParam)
                        pendingPlmRemoves.addAll(removed)
                        pendingPlmAdds.add(PlmChange("add", plmId, tx, ty, actualParam))
                        if (plmId == 0xB76F && retainedSaveParam == null) ensureAutoSaveStationSpawn(tx, ty, actualParam and 255)
                        continue
                    }
                    val targetPlmChanges = currentPlmChanges()
                    // Remove existing PLMs at same position with same ID only
                    // after the replacement parameter has been secured.
                    for (old in (existing + _workingPlms.filter { it.x == tx && it.y == ty && it.id in bodyIds }).distinct()) {
                        _workingPlms.remove(old)
                        val rc = old.change("remove")
                        targetPlmChanges.add(rc)
                        pendingPlmRemoves.add(rc)
                    }
                    if (companion != null) {
                        _workingPlms.add(companion)
                        val bodyAdd = PlmChange("add", companion.id, tx, ty, companion.param)
                        targetPlmChanges.add(bodyAdd)
                        pendingPlmAdds.add(bodyAdd)
                    }
                    _workingPlms.add(RomParser.PlmEntry(plmId, tx, ty, actualParam))
                    val addChange = PlmChange("add", plmId, tx, ty, actualParam)
                    targetPlmChanges.add(addChange)
                    pendingPlmAdds.add(addChange)
                    if (plmId == 0xB76F && retainedSaveParam == null) {
                        ensureAutoSaveStationSpawn(tx, ty, actualParam and 0xFF)
                    }
                }
            }
        }
        if (changed) editVersion++
        return changed
    }

    private fun paintLayer2At(bx: Int, by: Int): Boolean {
        val b = brush ?: return false
        if (!canEditEmbeddedLayer2()) return false
        var changed = false
        for (r in 0 until b.rows) {
            for (c in 0 until b.cols) {
                val cellKey = (r.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL)
                if (cellKey in b.skipCells) continue
                val tx = bx + if (b.hFlip) (b.cols - 1 - c) else c
                val ty = by + if (b.vFlip) (b.rows - 1 - r) else r
                if (tx < 0 || ty < 0 || tx >= workingBlocksWide || ty >= workingBlocksTall) continue
                val key = (tx.toLong() shl 32) or (ty.toLong() and 0xFFFFFFFFL)
                if (pendingPositions.contains(key)) continue
                val oldWord = readLayer2BlockWord(tx, ty)
                val newWord = b.blockWordAt(r, c) and 0x0FFF
                if (oldWord == newWord) continue
                writeLayer2BlockWord(tx, ty, newWord)
                pendingEdits.add(
                    TileEdit(tx, ty, oldWord, newWord, layer = TILE_EDIT_LAYER_2),
                )
                pendingPositions.add(key)
                changed = true
            }
        }
        if (changed) editVersion++
        return changed
    }

    fun eraseAt(bx: Int, by: Int): Boolean {
        if (!allowOrQueueLayoutEdit {
                beginStroke()
                eraseAt(bx, by)
                endStroke()
            }
        ) return false
        if (bx < 0 || by < 0 || bx >= workingBlocksWide || by >= workingBlocksTall) return false
        val key = (bx.toLong() shl 32) or (by.toLong() and 0xFFFFFFFFL)
        if (pendingPositions.contains(key)) return false
        if (activeRoomLayer == RoomEditLayer.LAYER2) {
            if (!canEditEmbeddedLayer2()) return false
            val oldWord = readLayer2BlockWord(bx, by)
            val newWord = 0
            if (oldWord == newWord) return false
            writeLayer2BlockWord(bx, by, newWord)
            pendingEdits.add(TileEdit(bx, by, oldWord, newWord, layer = TILE_EDIT_LAYER_2))
            pendingPositions.add(key)
            editVersion++
            return true
        }
        val oldWord = readBlockWord(bx, by)
        val oldBts = readBts(bx, by)
        val newWord = RomConstants.AIR_TILE_WORD
        val newBts = 0
        if (oldWord == newWord && oldBts == newBts) return false
        writeBlockWord(bx, by, newWord)
        writeBts(bx, by, newBts)
        pendingEdits.add(TileEdit(bx, by, oldWord, newWord, oldBts, newBts))
        pendingPositions.add(key)
        editVersion++
        return true
    }

    /** Erase the selected room rectangle as one undoable edit on the active layer. */
    fun eraseMapSelection(): Boolean {
        if (!allowOrQueueLayoutEdit { eraseMapSelection() }) return false
        val bounds = mapSelectionBounds() ?: return false
        beginStroke()
        var changed = false
        for (by in bounds.minY..bounds.maxY) {
            for (bx in bounds.minX..bounds.maxX) {
                changed = eraseAt(bx, by) || changed
            }
        }
        val layerLabel = if (activeRoomLayer == RoomEditLayer.LAYER2) "Layer 2 " else ""
        endStroke("${layerLabel}Erase selection ${pendingEdits.size} tile(s)")
        return changed
    }

    /** Set block type and BTS for a single tile (used by right-click properties).
     *  Coalesces consecutive changes on the same tile into one undo entry. */
    fun setTileProperties(bx: Int, by: Int, blockType: Int, bts: Int) {
        if (!allowOrQueueLayoutEdit { setTileProperties(bx, by, blockType, bts) }) return
        if (bx < 0 || by < 0 || bx >= workingBlocksWide || by >= workingBlocksTall) return
        val oldWord = readBlockWord(bx, by)
        val oldBts = readBts(bx, by)
        val metatile = oldWord and 0x3FF
        val flips = oldWord and 0x0C00
        val newWord = metatile or flips or ((blockType and 0xF) shl 12)
        if (oldWord == newWord && oldBts == bts) return

        writeBlockWord(bx, by, newWord)
        writeBts(bx, by, bts)

        if (hasManagedLayouts()) {
            val applied = pushEditOperation(EditOperation("Properties ($bx,$by)", listOf(TileEdit(bx, by, oldWord, newWord, oldBts, bts))))
            if (applied) rememberTileProperties(newWord, bts)
            return
        }

        val roomOps = currentOperations()
        val lastOp = undoStack.lastOrNull()
        if (lastOp != null && lastOp !in managedPlmUndo && lastOp.edits.size == 1 &&
            lastOp.edits[0].blockX == bx && lastOp.edits[0].blockY == by &&
            lastOp.description.startsWith("Properties")) {
            val origEdit = lastOp.edits[0]
            val merged = lastOp.copy(edits = listOf(
                TileEdit(bx, by, origEdit.oldBlockWord, newWord, origEdit.oldBts, bts)
            ))
            undoStack[undoStack.lastIndex] = merged
            if (roomOps.isNotEmpty()) roomOps[roomOps.lastIndex] = merged
        } else {
            val op = EditOperation("Properties ($bx,$by)", listOf(
                TileEdit(bx, by, oldWord, newWord, oldBts, bts)
            ), historyOrder = ++roomHistoryOrder)
            undoStack.add(op)
            roomOps.add(op)
        }
        redoStack.clear()
        undoVersion++
        dirty = true
        editVersion++
        rememberTileProperties(newWord, bts)
    }

    /** Set block type and BTS on every tile in the map selection as one undoable edit. */
    fun setMapSelectionProperties(blockType: Int, bts: Int): Boolean {
        require(blockType in 0..0xF) { "Block type is outside the 4-bit range" }
        require(bts in 0..0xFF) { "BTS is outside the byte range" }
        if (!allowOrQueueLayoutEdit { setMapSelectionProperties(blockType, bts) }) return false
        val bounds = mapSelectionBounds() ?: return false
        val edits = mutableListOf<TileEdit>()

        for (by in bounds.minY..bounds.maxY) {
            for (bx in bounds.minX..bounds.maxX) {
                val oldWord = readBlockWord(bx, by)
                val oldBts = readBts(bx, by)
                val newWord = (oldWord and 0x0FFF) or (blockType shl 12)
                if (oldWord == newWord && oldBts == bts) continue
                edits += TileEdit(bx, by, oldWord, newWord, oldBts, bts)
            }
        }
        if (edits.isEmpty()) return false

        edits.forEach { applyTileEdit(it, useNew = true) }
        pushEditOperation(EditOperation("Properties selection ${edits.size} tile(s)", edits))
        edits.forEach { rememberTileProperties(it.newBlockWord, it.newBts) }
        return true
    }

    /**
     * Assign one connection index to the contiguous doorway containing the
     * selected tile. Door patterns are normally several adjacent type-9
     * blocks; treating them as one edit avoids a doorway whose blocks point at
     * different DoorDefs.
     */
    fun linkDoorwayTilesToConnection(startX: Int, startY: Int, doorIndex: Int, expectedIdentity: Int? = null, onLinked: (Int) -> Unit = {}): Int {
        val roomId = currentRoomId; val stateId = currentStateId
        if (!allowOrQueueLayoutEdit {
                if (currentRoomId == roomId && currentStateId == stateId) runCatching {
                    linkDoorwayTilesToConnection(startX, startY, doorIndex, expectedIdentity, onLinked)
                }.onFailure { postStatus("Doorway link blocked: ${it.message}") }
                else postStatus("The selected room/state changed; choose the doorway again.")
            }) return 0
        val doorView = if (hasManagedDoors()) asmPlmSourceBridge?.doors?.view(currentRoomId) else null
        if (hasManagedDoors() && (doorView == null || doorView.problem != null)) {
            postStatus("Doorway link blocked: ${doorView?.problem ?: "Wait for the door source."}")
            return 0
        }
        if (expectedIdentity != null && doorView?.resource?.entries?.getOrNull(doorIndex)?.identity != expectedIdentity) {
            postStatus("Door order changed in ASM; choose its current connection before linking tiles.")
            return 0
        }
        require(doorIndex in 0..0xFF) { "Door connection index is outside the BTS byte range" }
        val doorway = connectedDoorwayTiles(startX, startY)
        if (doorway.isEmpty()) return 0
        val sourceBts = readBts(startX, startY)
        val edits = mutableListOf<TileEdit>()
        for ((x, y) in doorway) {
            val word = readBlockWord(x, y)
            val newBts = (sourceBts and 0x80) or doorIndex
            if (sourceBts != newBts) {
                writeBts(x, y, newBts)
                edits += TileEdit(x, y, word, word, sourceBts, newBts)
            }
        }
        if (edits.isEmpty()) { onLinked(sourceBts); return doorway.size }
        val operation = EditOperation(
            "Link doorway to connection ${doorIndex + 1}",
            edits,
        )
        return if (pushEditOperation(operation)) { onLinked(readBts(startX, startY)); edits.size } else 0
    }

    /** Whether the same BTS connection is also used by another disconnected doorway. */
    fun isDoorConnectionSharedOutsideDoorway(startX: Int, startY: Int, doorIndex: Int): Boolean {
        val selectedDoorway = connectedDoorwayTiles(startX, startY).toSet()
        if (selectedDoorway.isEmpty()) return false
        for (y in 0 until workingBlocksTall) for (x in 0 until workingBlocksWide) {
            if (x to y in selectedDoorway) continue
            if (((readBlockWord(x, y) ushr 12) and 0xF) == 0x9 && (readBts(x, y) and 0x7F) == doorIndex) {
                return true
            }
        }
        return false
    }

    /** Infer travel direction from the selected doorway's shape and screen edge. */
    fun suggestedDoorDirection(startX: Int, startY: Int): Int {
        val doorway = connectedDoorwayTiles(startX, startY)
        if (doorway.isEmpty()) return 0
        return doorwayDirection(doorway)
    }

    private fun doorwayDirection(doorway: List<Pair<Int, Int>>): Int {
        val minX = doorway.minOf { it.first }
        val maxX = doorway.maxOf { it.first }
        val minY = doorway.minOf { it.second }
        val maxY = doorway.maxOf { it.second }
        if (doorway.size == 1 && minX % 16 in 1..14) {
            if (minY % 16 == 0) return 3
            if (minY % 16 == 15) return 2
        }
        return if (maxY - minY >= maxX - minX) {
            // A vertical strip is a left/right opening.
            if (((minX + maxX) / 2) % 16 >= 8) 0 else 1
        } else {
            // A horizontal strip is a top/bottom opening.
            if (((minY + maxY) / 2) % 16 >= 8) 2 else 3
        }
    }

    // ─── PLM editing ────────────────────────────────────────────

    fun getPlmsAt(x: Int, y: Int): List<RomParser.PlmEntry> =
        _workingPlms.filter { plm ->
            if (plm.x == x && plm.y == y) return@filter true
            if (RomParser.doorCapColor(plm.id) != null) {
                if (RomParser.doorCapIsHorizontal(plm.id)) {
                    if (plm.y == y && x in plm.x..(plm.x + 3)) return@filter true
                } else {
                    if (plm.x == x && y in plm.y..(plm.y + 3)) return@filter true
                }
            }
            false
        }

    internal fun plmsForTileInspection(x: Int, y: Int): List<RomParser.PlmEntry> {
        val local = getPlmsAt(x, y) + _workingPlms.filter { plm ->
            if (x == plm.x && y == plm.y) return@filter false
            when (plm.id) {
                0xB76F -> y in plm.y - MapRenderer.saveStationIdleRows.lastIndex..plm.y && x in plm.x..plm.x + 1
                0xB6D3 -> if (y == plm.y) x in plm.x - 2..plm.x + 1
                    else x in plm.x - 1..plm.x && y in plm.y - 1..plm.y + 2
                else -> false
            }
        }
        val gates = _workingPlms.filter { ShotGate.coversBeyondAnchor(it, x, y) }
        if (gates.isEmpty()) return local
        val partners = gates.flatMap { gate ->
            val ids = gatePartnerIds(gate.id)
            _workingPlms.filter { it.id in ids && it.x == gate.x && it.y == gate.y }
        }
        return local + (gates + partners).distinct().filterNot { it in local }
    }

    /**
     * Resolve the canonical PLM anchor for a door cap selected on or near a
     * type-9 doorway. Super Metroid stores the cap one block inward for a
     * left/right door and two blocks inward for an up/down door, so the tile a
     * user naturally clicks is not necessarily the PLM's stored coordinate.
     *
     * A result is returned only when the nearest doorway is unambiguous. An
     * existing cap remains a fallback for intentionally unusual layouts.
     */
    internal fun suggestedDoorCapPlacement(
        x: Int,
        y: Int,
        requiredDirection: String? = null,
    ): DoorCapPlacement? {
        val existing = getPlmsAt(x, y)
            .firstOrNull { RomParser.isDoorCapPlm(it.id) }
            ?.let { plm ->
                val direction = RomParser.doorCapDefFor(plm.id)?.direction ?: return@let null
                if (requiredDirection != null && direction != requiredDirection) return@let null
                DoorCapPlacement(
                    anchorX = plm.x,
                    anchorY = plm.y,
                    direction = direction,
                    doorwayX = plm.x,
                    doorwayY = plm.y,
                    snappedToDoorway = false,
                )
            }
        if (workingLevelData == null || workingBlocksWide <= 0 || workingBlocksTall <= 0) return existing

        data class Candidate(
            val placement: DoorCapPlacement,
            val doorwayTiles: List<Pair<Int, Int>>,
        )

        val candidates = mutableListOf<Candidate>()
        val visited = mutableSetOf<Pair<Int, Int>>()
        for (blockY in 0 until workingBlocksTall) {
            for (blockX in 0 until workingBlocksWide) {
                if (blockX to blockY in visited) continue
                if (((readBlockWord(blockX, blockY) ushr 12) and 0xF) != 0x9) continue
                val doorway = connectedDoorwayTiles(blockX, blockY)
                if (doorway.isEmpty()) continue
                visited += doorway
                val vertical = doorwayDirection(doorway) < 2

                if (vertical) {
                    for (edgeX in doorway.map { it.first }.distinct()) {
                        val direction = when (edgeX.mod(16)) {
                            0 -> "Right"
                            15 -> "Left"
                            else -> continue
                        }
                        if (requiredDirection != null && direction != requiredDirection) continue
                        val edgeTiles = doorway.filter { it.first == edgeX }
                        val edgeY = edgeTiles.minOf { it.second }
                        val anchorX = if (direction == "Right") edgeX + 1 else edgeX - 1
                        if (anchorX !in 0 until workingBlocksWide) continue
                        candidates += Candidate(
                            DoorCapPlacement(anchorX, edgeY, direction, edgeX, edgeY, true),
                            edgeTiles,
                        )
                    }
                } else {
                    for (edgeY in doorway.map { it.second }.distinct()) {
                        val direction = when (edgeY.mod(16)) {
                            0 -> "Down"
                            15 -> "Up"
                            else -> continue
                        }
                        if (requiredDirection != null && direction != requiredDirection) continue
                        val edgeTiles = doorway.filter { it.second == edgeY }
                        val edgeX = edgeTiles.minOf { it.first }
                        val anchorY = if (direction == "Down") edgeY + 2 else edgeY - 2
                        if (anchorY !in 0 until workingBlocksTall) continue
                        candidates += Candidate(
                            DoorCapPlacement(edgeX, anchorY, direction, edgeX, edgeY, true),
                            edgeTiles,
                        )
                    }
                }
            }
        }

        fun capTiles(placement: DoorCapPlacement): List<Pair<Int, Int>> =
            if (placement.direction == "Left" || placement.direction == "Right") {
                (0 until 4).map { placement.anchorX to placement.anchorY + it }
            } else {
                (0 until 4).map { placement.anchorX + it to placement.anchorY }
            }

        fun distance(candidate: Candidate): Int =
            (candidate.doorwayTiles + capTiles(candidate.placement)).minOf { (tileX, tileY) ->
                kotlin.math.abs(tileX - x) + kotlin.math.abs(tileY - y)
            }

        val scored = candidates.map { it to distance(it) }
        val nearestDistance = scored.minOfOrNull { it.second } ?: return existing
        if (nearestDistance > 2) return existing
        val nearest = scored
            .filter { it.second == nearestDistance }
            .map { it.first.placement }
            .distinctBy { Triple(it.anchorX, it.anchorY, it.direction) }
        return nearest.singleOrNull() ?: existing
    }

    internal fun placeDoorCap(plmId: Int, x: Int, y: Int) {
        val sameGrey = existingDoorCapForPlacement(x, y, suggestedDoorCapPlacement(x, y))
            ?.takeIf { it.id == plmId && SmEditGreyDoors.isGreyCap(it.id) }
        val defaultParam = if (SmEditGreyDoors.isGreyCap(plmId)) SmEditGreyDoors.NEW_CAP_PARAMETER else 0
        addPlm(plmId, x, y, sameGrey?.param ?: defaultParam, greyDoorUnlock = sameGrey?.greyDoorUnlock)
    }

    /** Find the cap represented by a click, including a legacy cap shifted a
     * tile or two away from an otherwise unambiguous doorway anchor. */
    internal fun existingDoorCapForPlacement(
        x: Int,
        y: Int,
        placement: DoorCapPlacement?,
        requiredDirection: String? = null,
    ): RomParser.PlmEntry? {
        getPlmsAt(x, y)
            .firstOrNull { plm ->
                RomParser.isDoorCapPlm(plm.id) &&
                    (requiredDirection == null || RomParser.doorCapDefFor(plm.id)?.direction == requiredDirection)
            }
            ?.let { return it }
        if (placement?.snappedToDoorway != true) return null
        val nearby = _workingPlms
            .filter { plm ->
                RomParser.isDoorCapPlm(plm.id) &&
                    RomParser.doorCapDefFor(plm.id)?.direction == placement.direction
            }
            .map { plm ->
                plm to kotlin.math.abs(plm.x - placement.anchorX) + kotlin.math.abs(plm.y - placement.anchorY)
            }
            .filter { it.second <= 2 }
        val nearestDistance = nearby.minOfOrNull { it.second } ?: return null
        return nearby.filter { it.second == nearestDistance }.singleOrNull()?.first
    }

    private fun refreshVanillaSaveIndices(romParser: RomParser) {
        if (vanillaSaveIndicesByArea.isNotEmpty()) return
        val byArea = mutableMapOf<Int, MutableSet<Int>>()
        val repository = RoomRepository()
        for (info in repository.getAllRooms()) {
            val room = romParser.readRoomHeader(info.getRoomIdAsInt()) ?: continue
            val plms = romParser.parsePlmSet(room.plmSetPtr)
            for (plm in plms) {
                if (plm.id == 0xB76F) {
                    byArea.getOrPut(room.area) { mutableSetOf() }.add(plm.param and 0xFF)
                }
            }
        }
        vanillaSaveIndicesByArea = byArea.mapValues { it.value.toSet() }
    }

    private fun saveSpawnOverride(area: Int, saveIndex: Int): SaveStationSpawnChange? {
        project.rooms[project.roomKey(currentRoomId)]?.saveStationSpawns
            ?.lastOrNull { it.area == area && it.saveIndex == saveIndex }
            ?.let { return it }
        return project.rooms.values
            .asSequence()
            .flatMap { it.saveStationSpawns.asSequence() }
            .lastOrNull { it.area == area && it.saveIndex == saveIndex }
    }

    fun effectiveSaveStationSpawn(area: Int, saveIndex: Int, romParser: RomParser): EffectiveSaveStationSpawn? {
        if (hasManagedPlms()) {
            val resource = try { asmPlmSourceBridge?.saveSpawn(currentRoomId, area, saveIndex) }
                catch (error: Exception) { objectPreviewProblem = error.message ?: "Invalid save spawn source"; return null }
            if (resource != null) {
                if (resource.cleared) return null
                val w = resource.words
                return EffectiveSaveStationSpawn(area, saveIndex, w[0], w[1], w[3], w[4], w[5], w[6],
                    romParser.readSaveEntry(area, saveIndex)?.pcOffset, "ASM", resource.sourceDoor)
            }
        }
        val override = saveSpawnOverride(area, saveIndex)
        if (override?.clearSlot == true) return null
        val romEntry = romParser.readSaveEntry(area, saveIndex)
        if (override != null) {
            return EffectiveSaveStationSpawn(
                area = override.area,
                saveIndex = override.saveIndex,
                roomId = override.roomId,
                doorPtr = override.doorPtr,
                scrollX = override.scrollX,
                scrollY = override.scrollY,
                samusY = override.samusY,
                samusX = override.samusX,
                pcOffset = romEntry?.pcOffset,
                source = if (override.autoDerived) "Auto" else "Override",
            )
        }
        return romEntry?.let {
            EffectiveSaveStationSpawn(
                area = area,
                saveIndex = saveIndex,
                roomId = it.roomId,
                doorPtr = it.doorPtr,
                scrollX = it.scrollX,
                scrollY = it.scrollY,
                samusY = it.samusY,
                samusX = it.samusX,
                pcOffset = it.pcOffset,
                source = "ROM",
            )
        }
    }

    private fun deriveSaveStationSpawn(x: Int, y: Int, saveIndex: Int): SaveStationSpawnChange {
        val scrollX = (x / 16) * 256
        val scrollY = (y / 16) * 256
        val existing = currentAreaRomSaveEntries[saveIndex]?.takeIf { it.roomId == currentRoomId }
        val doorPtr = existing?.doorPtr
            ?: currentIncomingDoorPtrs.firstOrNull()
            ?: doorEntries.firstOrNull { it.doorDefPtr != 0 }?.doorDefPtr
            ?: 0
        return SaveStationSpawnChange(
            area = currentArea,
            saveIndex = saveIndex,
            roomId = currentRoomId,
            doorPtr = doorPtr,
            scrollX = scrollX.toUnsigned16(),
            scrollY = scrollY.toUnsigned16(),
            samusY = (y * 16 - scrollY - 24).toUnsigned16(),
            samusX = (x * 16 - scrollX - 112).toUnsigned16(),
            autoDerived = true,
        )
    }

    private fun upsertSaveStationSpawn(change: SaveStationSpawnChange, recordHistory: Boolean = true) {
        if (hasManagedPlms()) {
            editManagedPlms("Edit save spawn · ASM") { bridge, _ ->
                val existing = bridge.saveSpawn(currentRoomId, change.area, change.saveIndex)
                val bts = existing?.words?.get(2)
                    ?: currentRomParser?.readSaveEntry(change.area, change.saveIndex)?.doorBts ?: 0
                bridge.updateSaveSpawn(roomSaveResource(currentRoomId, change.area, change.saveIndex, listOf(change.roomId, if (existing?.sourceDoor != null) 0 else change.doorPtr, bts,
                        change.scrollX, change.scrollY, change.samusY, change.samusX), existing?.sourceDoor))
            }
            return
        }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        if (roomEdits.saveStationSpawns.singleOrNull { it.area == change.area && it.saveIndex == change.saveIndex } == change) return
        val before = if (recordHistory) itemScopeSnapshot() else null
        roomEdits.saveStationSpawns.removeAll { it.area == change.area && it.saveIndex == change.saveIndex }
        roomEdits.saveStationSpawns.add(change)
        if (before != null) {
            recordPlmOperation(EditOperation("Edit save station spawn", itemScope = ItemStateScope.ALL_STATES), before)
        } else {
            dirty = true
            editVersion++
        }
    }

    private fun roomSaveResource(roomId: Int, area: Int, slot: Int, words: List<Int>,
                                 sourceDoor: com.supermetroid.editor.data.ProjectSourceDoorReference? = null): SourceSaveResource {
        val projectId = project.newRoomForPreviewId(roomId)?.id
        return SourceSaveResource(com.supermetroid.editor.asm.AsmSaveStationSource.name(roomId, area, slot, projectId),
            roomId, area, slot, words, sourceDoor, projectId)
    }

    /** New save records can use an unbuilt entrance; never fall back to an unrelated outgoing door. */
    private fun derivedSourceSaveResource(change: SaveStationSpawnChange, bts: Int): SourceSaveResource {
        val parser = requireNotNull(currentRomParser)
        val choices = incomingDoorConditionOptions(currentRoomId, parser)
        val entrance = choices.firstOrNull { it.pointer == change.doorPtr } ?: choices.firstOrNull()
            ?: error("A save station needs an incoming connection. Create one before placing its spawn.")
        return roomSaveResource(currentRoomId, change.area, change.saveIndex, listOf(currentRoomId, if (entrance.sourceDoor != null) 0 else requireNotNull(entrance.pointer), bts,
                change.scrollX, change.scrollY, change.samusY, change.samusX), entrance.sourceDoor)
    }

    private fun ensureAutoSaveStationSpawn(x: Int, y: Int, saveIndex: Int) {
        val existing = saveSpawnOverride(currentArea, saveIndex)
        if (existing != null && !existing.autoDerived) return
        upsertSaveStationSpawn(deriveSaveStationSpawn(x, y, saveIndex), recordHistory = false)
    }

    private fun cleanupSaveStationSpawnIfUnreferenced(saveIndex: Int) {
        if (effectiveAuthoredStatePlms().any { (_, entries) -> entries.any { it.id == 0xB76F && (it.param and 0xFF) == saveIndex } }) return
        val roomEdits = project.rooms[project.roomKey(currentRoomId)] ?: return
        val removed = roomEdits.saveStationSpawns.removeAll {
            it.area == currentArea && it.saveIndex == saveIndex
        }
        if (removed) {
            dirty = true
            editVersion++
        }
        // Removing the final original station must not resurrect its native checkpoint on export.
        val native = currentAreaRomSaveEntries[saveIndex]
        if (native?.roomId == currentRoomId) {
            roomEdits.saveStationSpawns.add(SaveStationSpawnChange.cleared(currentArea, saveIndex))
        }
    }

    fun resetSaveStationSpawnToAuto(plm: RomParser.PlmEntry) {
        if (plm.id != 0xB76F) return
        upsertSaveStationSpawn(deriveSaveStationSpawn(plm.x, plm.y, plm.param and 0xFF))
    }

    internal fun ensureSaveSpawnSource(plm: RomParser.PlmEntry): Boolean {
        if (!hasManagedPlms() || plm.id != 0xB76F || plm !in _workingPlms) return false
        if (currentRomParser == null) return false
        val slot = plm.param and 255
        if (runCatching { asmPlmSourceBridge?.hasSaveSource(currentRoomId, currentArea, slot) == true }.getOrDefault(false)) return true
        val resource = runCatching { saveSpawnSourceResource(plm) }.getOrElse { postStatus(it.message ?: "Save source unavailable."); return false }
        return editManagedPlms("Adopt save spawn · ASM") { bridge, _ ->
            bridge.updateSaveSpawn(resource)
        }
    }

    private fun saveSpawnSourceResource(plm: RomParser.PlmEntry): SourceSaveResource {
        require(hasManagedPlms() && plm.id == 0xB76F && plm in _workingPlms) { "Select a current save station with editable object source first." }
        val parser = requireNotNull(currentRomParser)
        val slot = plm.param and 255
        val base = requireNotNull(effectiveSaveStationSpawn(currentArea, slot, parser)) { "Save spawn unavailable." }
        val bts = parser.readSaveEntry(currentArea, slot)?.doorBts ?: 0
        return roomSaveResource(currentRoomId, currentArea, slot, listOf(base.roomId, base.doorPtr, bts, base.scrollX, base.scrollY, base.samusY, base.samusX), base.sourceDoor)
    }

    fun updateSaveStationSpawnPosition(area: Int, saveIndex: Int, samusX: Int, samusY: Int, romParser: RomParser) {
        val base = effectiveSaveStationSpawn(area, saveIndex, romParser) ?: return
        upsertSaveStationSpawn(
            SaveStationSpawnChange(
                area = area,
                saveIndex = saveIndex,
                roomId = base.roomId,
                doorPtr = base.doorPtr,
                scrollX = base.scrollX,
                scrollY = base.scrollY,
                samusY = samusY.toUnsigned16(),
                samusX = samusX.toUnsigned16(),
                autoDerived = false,
            ),
        )
    }

    /** One Apply action, one authored-source undo step, even when both position and camera change. */
    fun updateSaveStationSpawnFields(area: Int, saveIndex: Int, samusX: Int, samusY: Int, scrollX: Int, scrollY: Int, romParser: RomParser) {
        if (samusX !in -32768..65535 || samusY !in -32768..65535 || scrollX !in 0..65535 || scrollY !in 0..65535) {
            postStatus("Spawn offsets must fit a signed/unsigned 16-bit word; camera coordinates must be 0–65535. No edit applied.")
            return
        }
        val base = effectiveSaveStationSpawn(area, saveIndex, romParser) ?: return
        upsertSaveStationSpawn(SaveStationSpawnChange(area, saveIndex, base.roomId, base.doorPtr,
            scrollX.toUnsigned16(), scrollY.toUnsigned16(), samusY.toUnsigned16(), samusX.toUnsigned16()))
    }

    internal fun updateSaveStationIncomingDoor(plm: RomParser.PlmEntry, option: IncomingDoorConditionOption): Boolean {
        if (plm !in _workingPlms || plm.id != 0xB76F || !hasManagedPlms()) return false
        val parser = currentRomParser ?: return false
        val choices = incomingDoorConditionOptions(currentRoomId, parser)
        if (choices.none { it.sourceDoor == option.sourceDoor && it.pointer == option.pointer }) {
            postStatus("This entrance changed; choose a current incoming connection.")
            return false
        }
        return editManagedPlms("Change save entrance · ASM") { bridge, _ ->
            val current = bridge.saveSpawn(currentRoomId, currentArea, plm.param and 255) ?: saveSpawnSourceResource(plm)
            bridge.updateSaveSpawn(current.copy(words = current.words.toMutableList().also {
                it[1] = if (option.sourceDoor != null) 0 else requireNotNull(option.pointer)
            }, sourceDoor = option.sourceDoor))
        }
    }

    fun updateSaveStationSpawnScroll(area: Int, saveIndex: Int, scrollX: Int, scrollY: Int, romParser: RomParser) {
        val base = effectiveSaveStationSpawn(area, saveIndex, romParser) ?: return
        upsertSaveStationSpawn(
            SaveStationSpawnChange(
                area = area,
                saveIndex = saveIndex,
                roomId = base.roomId,
                doorPtr = base.doorPtr,
                scrollX = scrollX.toUnsigned16(),
                scrollY = scrollY.toUnsigned16(),
                samusY = base.samusY,
                samusX = base.samusX,
                autoDerived = false,
            ),
        )
    }

    fun activeRoomAreaForEditing(): Int = currentArea

    private fun autoAssignParam(plmId: Int, param: Int): Int? = when {
        param == 0 && isEditorItemPlm(plmId) -> {
            val usedIndices = mutableSetOf<Int>()
            // The original game resumes assigning flags at $80 after the gap
            // following $50. A reward must not disappear when a distant item is
            // collected. Include alternate states and unedited creation seeds.
            currentRomParser?.let { parser ->
                val populations = parser.roomCatalog.rooms.asSequence()
                    .flatMap { parser.parseRoomStatesWithData(it.getRoomIdAsInt()).asSequence() }
                    .map { it.plmSetPtr }.distinct()
                for (pointer in populations) {
                    for (plm in parser.parsePlmSet(pointer)) {
                        if (plm.param in 0x51..0x1FF && isEditorItemPlm(plm.id)) usedIndices.add(plm.param)
                    }
                }
            }
            for (room in project.newRooms) {
                for (plm in room.initialState.plms) if (isEditorItemPlm(plm.id)) usedIndices.add(plm.param)
            }
            // Replay add/remove history to find NET used params (not ghost entries)
            for ((_, roomEdits) in project.rooms) {
                val changeSets = listOf(roomEdits.plmChanges) + roomEdits.states.map { it.plmChanges }
                for (changes in changeSets) {
                    val netItems = mutableListOf<Triple<Int, Int, Int>>() // (plmId, xy, param)
                    for (change in changes) {
                        if (!isEditorItemPlm(change.plmId)) continue
                        val xy = (change.x shl 16) or change.y
                        if (change.action == "add") {
                            netItems.add(Triple(change.plmId, xy, change.param))
                        } else if (change.action == "remove") {
                            netItems.removeAll { it.first == change.plmId && it.second == xy }
                        }
                    }
                    for ((_, _, p) in netItems) {
                        if (p > 0) usedIndices.add(p)
                    }
                }
            }
            // Include vanilla item params from current room
            for (plm in _workingPlms) {
                if (isEditorItemPlm(plm.id) && plm.param > 0) usedIndices.add(plm.param)
            }
            // Authored ASM values are not duplicated in project.rooms. Reserve their collection bits too,
            // including source-edited rooms the user has never selected in this session.
            asmPlmSourceBridge?.sourceOwnedEntries()?.forEach { plm ->
                if (isEditorItemPlm(plm.id) && plm.param > 0) usedIndices.add(plm.param)
            }
            var idx = 0x51
            while (idx in usedIndices && idx <= 0x1FF) idx++
            if (idx > 0x1FF) {
                val message = "Cannot add item. All available collection bits (0x51–0x1FF) are in use."
                logHistory.log("ERROR: $message")
                postStatus(message)
                null
            } else {
                idx
            }
        }
        plmId == 0xB76F && param == 0x8000 -> {
            val usedSaveIndices = mutableSetOf<Int>()
            usedSaveIndices.addAll(vanillaSaveIndicesByArea[currentArea].orEmpty())
            // Not every occupied runtime save slot has a normal save-station PLM.
            // Crateria slot 0 is the gunship/landing-site load record, and Ceres
            // uses all eight addressable indices for its scripted sequence.
            currentAreaRomSaveEntries.forEach { (index, entry) ->
                if (entry.roomId != 0) usedSaveIndices.add(index)
            }
            for (roomEdits in project.rooms.values) {
                for (spawn in roomEdits.saveStationSpawns) {
                    if (spawn.area == currentArea) usedSaveIndices.add(spawn.saveIndex)
                }
            }
            for (plm in _workingPlms) {
                if (plm.id == 0xB76F) usedSaveIndices.add(plm.param and 0xFF)
            }
            for ((_, roomEdits) in project.rooms) {
                val changes = roomEdits.plmChanges + roomEdits.states.flatMap { it.plmChanges }
                for (change in changes) {
                    if (change.action == "add" && change.plmId == 0xB76F) usedSaveIndices.add(change.param and 0xFF)
                }
            }
            val slotCount = when {
                currentAreaSaveEntryCount > 0 -> minOf(currentAreaSaveEntryCount, RomParser.SAVE_STATION_SLOT_COUNT)
                testMode -> RomParser.SAVE_STATION_SLOT_COUNT
                else -> 0
            }
            var idx = 0
            while (idx in usedSaveIndices && idx < slotCount) idx++
            if (idx >= slotCount) {
                val areaName = MinimapData.AREA_NAMES.getOrNull(currentArea) ?: "area $currentArea"
                val message = "Cannot add save station in $areaName: all $slotCount runtime save slots are in use."
                logHistory.log("ERROR: $message")
                postStatus(message)
                null
            } else {
                0x8000 or idx
            }
        }
        else -> param
    }

    fun addPlm(
        plmId: Int,
        x: Int,
        y: Int,
        param: Int,
        itemScopeOverride: ItemStateScope? = null,
        greyDoorUnlock: GreyDoorUnlock? = null,
        switchOptions: SwitchOptions = SwitchOptions.DEFAULT,
    ) {
        val isItem = isEditorItemPlm(plmId)
        val isDoorCap = RomParser.isDoorCapPlm(plmId)
        val requestedDoorDirection = RomParser.doorCapDefFor(plmId)?.direction
        val doorPlacement = if (isDoorCap) {
            suggestedDoorCapPlacement(x, y, requestedDoorDirection)
        } else {
            null
        }
        // A cap occupies four visible blocks, but its PLM coordinate is the
        // engine-defined anchor beside the type-9 doorway. Prefer that derived
        // anchor; retain an existing cap when a custom layout has no clear door.
        val existingDoorCap = if (isDoorCap) {
            existingDoorCapForPlacement(x, y, doorPlacement, requestedDoorDirection)
        } else {
            null
        }
        val targetX = doorPlacement?.anchorX ?: existingDoorCap?.x ?: x
        val targetY = doorPlacement?.anchorY ?: existingDoorCap?.y ?: y
        val scope = itemScopeOverride ?: existingDoorCap?.let { plmEditScope(it) }
            ?: plmPlacementScope(plmId, targetX, targetY, null)
        if (!hasManagedPlms() && blockLinkedPlmMutation(scope == ItemStateScope.ALL_STATES)) return
        val family = itemFamilyName(plmId)
        val existing = _workingPlms.filter { plm ->
            val replacesSelectedShiftedCap = isDoorCap && plm == existingDoorCap
            val replacesAtResolvedAnchor = plm.x == targetX && plm.y == targetY &&
                (
                    plm.id == plmId ||
                        (ShotSwitch.isSwitch(plmId) && ShotSwitch.isSwitch(plm.id)) ||
                        (family != null && itemFamilyName(plm.id) == family) ||
                        (isDoorCap && RomParser.isDoorCapPlm(plm.id))
                )
            replacesSelectedShiftedCap || replacesAtResolvedAnchor
        }
        val counterparts = runCatching { effectiveAuthoredStatePlms().flatMap { it.second }
            .filter { it.x == targetX && it.y == targetY && samePlmFamily(it.id, plmId) }.distinct() }
            .getOrElse { postStatus("Object edit blocked: ${it.message ?: "Review object source first"}"); return }
        val retained = existing.singleOrNull() ?: counterparts.singleOrNull().takeIf { scope == ItemStateScope.ALL_STATES }
        val retainedSaveParam = retained
            ?.takeIf { plmId == 0xB76F && param == 0x8000 }
            ?.param
        val retainedItemParam = retained
            ?.takeIf { isItem && param == 0 }
            ?.param
        val actualParam = if (hasManagedPlms() && plmId == 0xB76F && retainedSaveParam == null && param == 0x8000) {
            runCatching { asmPlmSourceBridge?.availableSaveSlot(currentRoomId, currentArea)?.let { 0x8000 or it }
                ?: error("No free ordinary save slot in this area (maximum eight).")
            }.getOrElse { postStatus(it.message ?: "Save slot allocation failed"); null } ?: return
        } else retainedSaveParam ?: retainedItemParam ?: autoAssignParam(plmId, param) ?: return
        val placement = RomParser.PlmEntry(plmId, targetX, targetY, actualParam, greyDoorUnlock, switchOptions)
        val proposedCommands = if (plmId == 0xB703 && param != 0) {
            scrollCommandsFor(RomParser.PlmEntry(plmId, targetX, targetY, actualParam))
        } else null
        if (!validatePlmPlacement(plmId, targetX, targetY, actualParam, scope, proposedCommands, greyDoorUnlock = greyDoorUnlock, switchOptions = switchOptions)) return
        if (plmId == 0xB703 && proposedCommands == null) { postStatus("Scroll commands are unavailable; create or review the command list first."); return }
        val bodyIds = gateBodyIds(plmId)
        val companions = if (bodyIds.isNotEmpty()) {
            val current = _workingPlms.filter { it.x == targetX && it.y == targetY && it.id in bodyIds }
            if (current.size > 1) { postStatus("Multiple gate bodies occupy this tile; review them first."); return }
            val body = current.singleOrNull() ?: RomParser.PlmEntry(if (plmId == 0xC836) 0xC82A else 0xC832, targetX, targetY, 0x8000)
            if (!validatePlmPlacement(body.id, targetX, targetY, body.param, scope)) return
            listOf(body)
        } else emptyList()
        if (!ensureProjectObjectEdit()) return
        if (hasManagedPlms()) {
            editManagedPlms("Add ${RomParser.plmDisplayName(plmId)} · ASM") { bridge, stateId ->
                if (plmId == 0xB76F) {
                    val slot = actualParam and 255
                    val existingSpawn = bridge.saveSpawn(currentRoomId, currentArea, slot)?.takeUnless { it.cleared }
                    val derived = deriveSaveStationSpawn(targetX, targetY, slot)
                    val values = if (retainedSaveParam != null) existingSpawn?.words ?: currentAreaRomSaveEntries[slot]
                        ?.takeIf { it.roomId == currentRoomId }?.words() else null
                    val spawn = existingSpawn?.takeIf { retainedSaveParam != null } ?: if (values != null) roomSaveResource(currentRoomId, currentArea, slot, values) else derivedSourceSaveResource(derived, currentAreaRomSaveEntries[slot]?.doorBts ?: 0)
                    bridge.editSaveStation(currentRoomId, stateId,
                        { it.x == targetX && it.y == targetY && it.id == plmId },
                        RomParser.PlmEntry(plmId, targetX, targetY, actualParam), spawn, scope == ItemStateScope.ALL_STATES)
                    return@editManagedPlms
                }
                bridge.editManaged(currentRoomId, stateId, scope == ItemStateScope.ALL_STATES, { old ->
                    old in existing || (old.x == targetX && old.y == targetY &&
                        (samePlmFamily(old.id, plmId) || old.id in bodyIds))
                }, placement, companions)
            }
            return
        }
        val before = itemScopeSnapshot()
        if (scope == ItemStateScope.ALL_STATES) {
            existing.filter { it.x != targetX || it.y != targetY }.forEach(::removeItemFromAllStates)
            val removedChanges = companions.flatMap { addItemToAllStates(it.id, it.x, it.y, it.param) } +
                addItemToAllStates(plmId, targetX, targetY, actualParam, greyDoorUnlock, switchOptions)
            val addChange = placement.change("add")
            if (plmId == 0xB76F && retainedSaveParam == null) ensureAutoSaveStationSpawn(targetX, targetY, actualParam and 255)
            val name = customItemNameForPlm(plmId) ?: RomParser.plmDisplayName(plmId)
            val operation = EditOperation(
                "Add $name to all states ($targetX,$targetY)",
                plmAdds = companions.map { PlmChange("add", it.id, it.x, it.y, it.param) } + addChange,
                plmRemoves = removedChanges,
                itemScope = ItemStateScope.ALL_STATES,
            )
            recordPlmOperation(operation, before)
            postStatus("$name now appears in all current and future room states.")
            return
        }

        val plmChanges = currentPlmChanges()
        val removedChanges = mutableListOf<PlmChange>()
        for (old in (existing + _workingPlms.filter { it.x == targetX && it.y == targetY && it.id in bodyIds }).distinct()) {
            _workingPlms.remove(old)
            val rc = old.change("remove")
            plmChanges.add(rc)
            removedChanges.add(rc)
        }

        _workingPlms.addAll(companions)
        companions.forEach { plmChanges.add(PlmChange("add", it.id, it.x, it.y, it.param)) }
        _workingPlms.add(placement)
        val addChange = placement.change("add")
        plmChanges.add(addChange)
        if (plmId == 0xB76F && retainedSaveParam == null) {
            ensureAutoSaveStationSpawn(targetX, targetY, actualParam and 0xFF)
        }

        val name = customItemNameForPlm(plmId) ?: RomParser.plmDisplayName(plmId)
        val op = EditOperation(
            "Add $name ($targetX,$targetY)",
            plmAdds = companions.map { PlmChange("add", it.id, it.x, it.y, it.param) } + addChange,
            plmRemoves = removedChanges,
            itemScope = ItemStateScope.THIS_STATE,
        )
        recordPlmOperation(op, before)
        if (doorPlacement?.snappedToDoorway == true) {
            postStatus(
                "$name anchored to nearby ${doorPlacement.direction.lowercase()} doorway at " +
                    "tile (${targetX + 1}, ${targetY + 1}).",
            )
        }
    }

    /** Scalar object dialog for ROM projects; one scope-preserving, reversible operation. */
    internal fun updateRoomObjectFields(roomId: Int, stateId: String?, expected: List<RomParser.PlmEntry>, index: Int, entry: RomParser.PlmEntry) {
        require(project.asmWorkspace.buildMode == ProjectRomBuildMode.PATCHED_ROM && !hasManagedPlms()) { "Use the current object source in ASM mode." }
        require(currentRoomId == roomId && currentPlmStateId() == stateId && _workingPlms == expected && index in expected.indices) {
            "Room objects changed; reopen this object before applying."
        }
        com.supermetroid.editor.asm.AsmPlmDocument.validateEntry(entry)
        val original = expected[index]
        if (entry == original) return
        require(entry.x < workingBlocksWide && entry.y < workingBlocksTall) { "Object coordinates are outside the room." }
        require(expected.count { it.id == original.id && it.x == original.x && it.y == original.y } == 1) { "Duplicate placements need review before field editing." }
        require(listOf(original, entry).none { it.id == 0xB76F || it.id == 0xB703 || RomParser.isGatePlm(it.id) }) {
            "Use the map's station, scroll or gate controls to keep paired data together."
        }
        require(!blockLinkedPlmMutation()) { "Review object source before changing fields." }
        val scope = plmEditScope(original)
        val branches = if (scope == ItemStateScope.ALL_STATES) effectiveAuthoredStatePlms().map { it.second } else listOf(expected)
        require(branches.all { values -> values.count { it == original } == 1 }) { "State variants differ; choose Edit this state on the map first." }
        require(branches.all { values -> values.none { other -> other != original && other.x == entry.x && other.y == entry.y &&
            (other.id == entry.id || (isEditorItemPlm(entry.id) && isEditorItemPlm(other.id))) } }) { "Another object already occupies the destination." }
        require(!isEditorItemPlm(entry.id) || entry.param in 0..0x1FF) { "Item pickup flag IDs must fit 0x000–0x1FF." }
        for (values in branches) {
            ShotSwitch.validate(values.map { if (it == original) entry else it }, workingBlocksWide, workingBlocksTall, "Room objects", switchPickups())
        }
        val before = itemScopeSnapshot()
        val removed = original.change("remove")
        val added = entry.change("add")
        if (scope == ItemStateScope.ALL_STATES) {
            removeItemFromAllStates(original)
            addItemToAllStates(entry.id, entry.x, entry.y, entry.param, entry.greyDoorUnlock, entry.switchOptions)
        } else {
            currentPlmChanges().addAll(listOf(removed, added))
            _workingPlms[index] = entry
        }
        val operation = EditOperation("Edit ${RomParser.plmDisplayName(original.id)}", plmAdds = listOf(added), plmRemoves = listOf(removed), itemScope = scope)
        recordPlmOperation(operation, before)
    }

    internal fun updateGreyDoorUnlock(
        cap: RomParser.PlmEntry, unlock: GreyDoorUnlock?, wakeZebesAtQuota: Boolean = false,
    ): Boolean {
        fun atCap(entry: RomParser.PlmEntry) =
            entry.x == cap.x && entry.y == cap.y && RomParser.isDoorCapPlm(entry.id)
        if (!SmEditGreyDoors.isGreyCap(cap.id) || _workingPlms.singleOrNull(::atCap) != cap) {
            postStatus("Select a single current grey door cap.")
            return false
        }
        // Native grey-door mode 3 ($84:BE01) also marks global event $00. Preserve the door flag and persistence bit.
        if (wakeZebesAtQuota && (cap.id == SmEditGreyDoors.BOMB_TORIZO_CAP || unlock != null)) return false
        val param = if (wakeZebesAtQuota) (cap.param and 0x83FF) or 0x0C00 else cap.param
        val updated = cap.copy(param = param, greyDoorUnlock = unlock)
        if (cap == updated) return true
        val scope = plmEditScope(cap)
        val problem = runCatching {
            unlock?.condition?.let(SmEditGreyDoors::validateCondition)
            if ((unlock != null || wakeZebesAtQuota) && ShotSwitch.isTarget(cap)) {
                val states = if (scope == ItemStateScope.ALL_STATES) effectiveAuthoredStatePlms()
                    else listOf("This state" to _workingPlms.toList())
                require(states.none { (_, entries) -> entries.any { ShotSwitch.pointsTo(it, cap) } }) {
                    "Retarget or remove the linked switch before adding a grey door condition."
                }
            }
            if (scope == ItemStateScope.ALL_STATES) {
                val placements = effectiveAuthoredStatePlms().map { (stateName, entries) ->
                    val caps = entries.filter(::atCap)
                    require(caps.isEmpty() || caps == listOf(cap)) {
                        "A different door cap exists in $stateName. Edit this state to keep the other cap's behavior."
                    }
                    caps
                }
                if (placements.any { it.isEmpty() }) validatePlmSharedGeometry(cap.id, cap.x, cap.y, true, null)
            }
        }.exceptionOrNull()
        if (problem != null) {
            postStatus(problem.message ?: "Review the grey door condition.")
            return false
        }
        if (hasManagedPlms() || usesRoomAsmAuthoring && project.newRoomForPreviewId(currentRoomId) != null) {
            if (!ensureProjectObjectEdit()) return false
            return editManagedPlms("Edit grey door unlock logic · ASM") { bridge, stateId ->
                bridge.editManaged(currentRoomId, stateId, scope == ItemStateScope.ALL_STATES, { it == cap }, updated)
            }
        }
        if (blockLinkedPlmMutation(scope == ItemStateScope.ALL_STATES)) return false
        val before = itemScopeSnapshot()
        val removed = if (scope == ItemStateScope.ALL_STATES) {
            addItemToAllStates(cap.id, cap.x, cap.y, updated.param, unlock)
        } else {
            val old = cap.change("remove")
            currentPlmChanges().addAll(listOf(old, updated.change("add")))
            _workingPlms[_workingPlms.indexOf(cap)] = updated
            listOf(old)
        }
        val operation = EditOperation(
            "Edit grey door unlock logic",
            plmAdds = listOf(updated.change("add")),
            plmRemoves = removed,
            itemScope = scope,
        )
        recordPlmOperation(operation, before)
        return true
    }

    // ─── Custom scroll command management ─────────────────────

    /** Create a new custom scroll command set, returns the command ID. */
    fun createScrollCommand(entries: List<ScrollCommand>): String {
        val commands = currentScrollCommands()
        val id = "cmd_${commands.size}"
        commands[id] = entries.toMutableList()
        dirty = true
        return id
    }

    /** Update an existing custom scroll command set. */
    fun updateScrollCommand(cmdId: String, entries: List<ScrollCommand>) {
        if (blockLinkedPlmMutation()) return
        currentScrollCommands()[cmdId] = entries.toMutableList()
        dirty = true
        editVersion++
    }

    /** The room inspector and trigger editor use the same source-aware read path. */
    fun scrollCommandsFor(trigger: RomParser.PlmEntry, stateId: String? = currentPlmStateId()): List<ScrollCommand>? = runCatching {
        if (hasManagedPlms()) {
            return@runCatching requireNotNull(asmPlmSourceBridge).scrollCommands(currentRoomId, requireNotNull(stateId), trigger)
        }
        if ((trigger.param and 0xFF00) == 0xCC00) {
            val id = "cmd_${trigger.param and 255}"
            val room = project.rooms[project.roomKey(currentRoomId)]
            val local = stateId?.let { room?.stateEditsForId(it)?.customScrollCommands?.get(id) }
            (local ?: room?.customScrollCommands?.get(id))?.let { return@runCatching it.toList() }
        }
        val parser = requireNotNull(currentRomParser)
        RomParser.decodeScrollCommands(parser, trigger.param, workingBlocksWide / 16).map { (screen, _, value) -> ScrollCommand(screen, value) }
    }.getOrNull()

    fun updateScrollTriggerCommands(trigger: RomParser.PlmEntry, entries: List<ScrollCommand>, expectedSource: String? = null): Boolean {
        if (trigger !in _workingPlms || trigger.id != 0xB703) {
            postStatus("Scroll trigger changed; select it again before editing commands.")
            return false
        }
        val scope = plmEditScope(trigger)
        if (!validatePlmPlacement(trigger.id, trigger.x, trigger.y, trigger.param, scope, entries)) return false
        if (hasManagedPlms()) return editManagedPlms("Edit scroll commands · ASM") { bridge, stateId ->
            require(expectedSource == null || bridge.sourceText() == expectedSource) { "Source changed; reopen the command editor before applying this draft." }
            bridge.editScroll(currentRoomId, stateId, trigger.x, trigger.y, entries, scope == ItemStateScope.ALL_STATES)
        }
        addScrollTriggerWithCommands(trigger.x, trigger.y, entries, scope)
        return true
    }

    /** Get custom scroll commands for a command ID, or null if not found. */
    fun getScrollCommand(cmdId: String): List<ScrollCommand>? {
        val stateCommands = project.rooms[project.roomKey(currentRoomId)]
            ?.let(::selectedStateEdits)
            ?.customScrollCommands
        return stateCommands?.get(cmdId)
            ?: project.rooms[project.roomKey(currentRoomId)]?.customScrollCommands?.get(cmdId)
    }

    fun addScrollTriggerWithCommands(x: Int, y: Int, entries: List<ScrollCommand>, scopeOverride: ItemStateScope? = null,
                                     endX: Int = x, endY: Int = y): Boolean {
        val scope = plmPlacementScope(0xB703, x, y, scopeOverride)
        if (!validatePlmPlacement(0xB703, x, y, 0, scope, entries)) return false
        val extensions = runCatching {
            require(endX in 0 until workingBlocksWide && endY in 0 until workingBlocksTall && (x == endX || y == endY)) {
                "Drag a straight line inside the room."
            }
            val dx = endX.compareTo(x)
            val dy = endY.compareTo(y)
            val steps = maxOf(kotlin.math.abs(endX - x), kotlin.math.abs(endY - y))
            if (steps == 0) return@runCatching emptyList<RomParser.PlmEntry>()
            val id = SCROLL_EXTENSION_DIRECTIONS.entries.single { it.value == (dx to dy) }.key
            val chain = (1..steps).map { RomParser.PlmEntry(id, x + it * dx, y + it * dy, 0x8000) }
            val states = if (scope == ItemStateScope.ALL_STATES) effectiveAuthoredStatePlms()
                else listOf("This state" to _workingPlms.toList())
            for ((name, plms) in states) {
                val topology = plms.filterNot { it.id == 0xB703 && it.x == x && it.y == y }.toMutableList()
                topology.add(RomParser.PlmEntry(0xB703, x, y, 0))
                for (piece in chain) {
                    require(topology.none { it.x == piece.x && it.y == piece.y }) {
                        "$name · Another object occupies the scroll zone at ${oneBasedRoomCoordinate(piece.x, piece.y)}."
                    }
                    val check = assessScrollPlmPlacement(piece.id, piece.x, piece.y, workingBlocksWide, workingBlocksTall, topology)
                    require(check.error == null) { "$name · ${check.error}" }
                    topology.add(piece)
                }
            }
            chain
        }.getOrElse { postStatus(it.message ?: "Review the scroll zone."); return false }
        if (!ensureProjectObjectEdit()) return false
        if (hasManagedPlms()) {
            return editManagedPlms("Add scroll trigger · ASM") { bridge, stateId ->
                bridge.editScroll(currentRoomId, stateId, x, y, entries, scope == ItemStateScope.ALL_STATES, extensions)
            }
        }
        if (blockLinkedPlmMutation(scope == ItemStateScope.ALL_STATES)) return false
        val room = project.getOrCreateRoom(currentRoomId)
        val used = room.customScrollCommands.keys + room.states.flatMap { it.customScrollCommands.keys }
        val cmdIndex = (0..255).firstOrNull { "cmd_$it" !in used }
            ?: run { postStatus("No free custom scroll command identifiers"); return false }
        val cmdId = "cmd_$cmdIndex"
        val before = itemScopeSnapshot()
        val commands = if (scope == ItemStateScope.ALL_STATES) room.customScrollCommands else currentScrollCommands()
        commands[cmdId] = entries.toMutableList()
        // Use a custom param range starting from 0x0100 for custom commands
        // Format: 0xCC00 | cmdIndex (to distinguish from ROM pointers)
        val customParam = 0xCC00 or (cmdIndex and 0xFF)
        // The commands and row are one transaction; do not revalidate an unallocated pointer.
        val old = _workingPlms.filter { it.id == 0xB703 && it.x == x && it.y == y }
        val removed = if (scope == ItemStateScope.ALL_STATES) addItemToAllStates(0xB703, x, y, customParam)
            else old.map { PlmChange("remove", it.id, x, y, it.param) }.also { changes ->
                currentPlmChanges().addAll(changes)
                _workingPlms.removeAll(old.toSet())
                _workingPlms.add(RomParser.PlmEntry(0xB703, x, y, customParam))
                currentPlmChanges().add(PlmChange("add", 0xB703, x, y, customParam))
            }
        val adds = listOf(PlmChange("add", 0xB703, x, y, customParam)) + extensions.map { it.change("add") }
        val changes = if (scope == ItemStateScope.ALL_STATES) room.plmChanges else currentPlmChanges()
        changes.addAll(adds.drop(1))
        _workingPlms.addAll(extensions)
        val operation = EditOperation("Edit scroll trigger", plmAdds = adds, plmRemoves = removed, itemScope = scope)
        return recordPlmOperation(operation, before)
    }

    fun applyItemToAllStates(plm: RomParser.PlmEntry) {
        if (!isEditorItemPlm(plm.id)) return
        applyPlmToAllStates(plm)
    }

    fun applyPlmToAllStates(plm: RomParser.PlmEntry) {
        if (plm !in _workingPlms) { postStatus("Object changed; select it again."); return }
        if (plm.id == 0xB703) {
            val commands = scrollCommandsFor(plm) ?: run { postStatus("Scroll commands need source review"); return }
            addScrollTriggerWithCommands(plm.x, plm.y, commands, ItemStateScope.ALL_STATES)
            return
        }
        addPlm(plm.id, plm.x, plm.y, plm.param, ItemStateScope.ALL_STATES, plm.greyDoorUnlock, plm.switchOptions)
    }

    fun removePlm(
        x: Int,
        y: Int,
        plmId: Int,
        itemScopeOverride: ItemStateScope? = null,
    ) {
        val bodyIds = gatePartnerIds(plmId)
        val removed = _workingPlms.filter { it.x == x && it.y == y && (it.id == plmId || it.id in bodyIds) }
        if (removed.isEmpty()) return
        val scope = itemScopeOverride ?: plmEditScope(removed.first { it.id == plmId })
        if (RomParser.isGatePlm(plmId) || RomParser.isDoorCapPlm(plmId) || isEditorItemPlm(plmId)) {
            val lists = if (scope == ItemStateScope.ALL_STATES) {
                runCatching { effectiveAuthoredStatePlms() }.getOrElse { postStatus("Review the room objects before removal."); return }
            } else listOf("This state" to _workingPlms.toList())
            val rewards = switchPickups()
            for ((state, entries) in lists) {
                val targets = entries.filter { it.x == x && it.y == y && (it.id == plmId || it.id in bodyIds ||
                    (scope == ItemStateScope.ALL_STATES && isEditorItemPlm(plmId) && samePlmFamily(it.id, plmId))) }
                val linked = entries.firstOrNull { button -> targets.any { ShotSwitch.pointsTo(button, it, rewards) } } ?: continue
                postStatus("$state · Retarget or remove the ${ShotSwitch.trigger(linked.id).label.lowercase()} switch at (${linked.x + 1}, ${linked.y + 1}) first.")
                return
            }
        }
        if (!validateScrollPlmRemoval(plmId, x, y, scope)) return
        if (!ensureProjectObjectEdit()) return
        if (!hasManagedPlms() && blockLinkedPlmMutation(scope == ItemStateScope.ALL_STATES)) return
        if (hasManagedPlms()) {
            val family = itemFamilyName(plmId)
            editManagedPlms("Remove ${RomParser.plmDisplayName(plmId)} · ASM") { bridge, stateId ->
                if (plmId == 0xB76F) {
                    require(removed.size == 1) { "Multiple stations occupy this tile; resolve them in ASM first." }
                    val slot = removed.single().param and 255
                    val save = bridge.saveSpawn(currentRoomId, currentArea, slot) ?: effectiveSaveStationSpawn(currentArea, slot, requireNotNull(currentRomParser))
                        ?.let { base -> roomSaveResource(currentRoomId, currentArea, slot, listOf(base.roomId, base.doorPtr,
                                currentAreaRomSaveEntries[slot]?.doorBts ?: 0, base.scrollX, base.scrollY, base.samusY, base.samusX)) }
                        ?: error("Station has no valid spawn record; review ASM before removal.")
                    bridge.editSaveStation(currentRoomId, stateId, { it in removed }, null, save, scope == ItemStateScope.ALL_STATES)
                    return@editManagedPlms
                }
                bridge.editManaged(currentRoomId, stateId, scope == ItemStateScope.ALL_STATES, { old ->
                    old.x == x && old.y == y && (old.id == plmId || old.id in bodyIds ||
                        (scope == ItemStateScope.ALL_STATES && family != null && itemFamilyName(old.id) == family))
                }, null)
            }
            return
        }
        val before = itemScopeSnapshot()
        if (scope == ItemStateScope.ALL_STATES) {
            val changes = removed.flatMap(::removeItemFromAllStates)
            if (plmId == 0xB76F) cleanupSaveStationSpawnIfUnreferenced(removed.first().param and 255)
            val name = customItemNameForPlm(plmId) ?: RomParser.plmDisplayName(plmId)
            val operation = EditOperation(
                "Remove $name from all states ($x,$y)",
                plmRemoves = changes,
                itemScope = ItemStateScope.ALL_STATES,
            )
            recordPlmOperation(operation, before)
            postStatus("$name removed from all current and future room states.")
            return
        }
        _workingPlms.removeAll(removed.toSet())
        val changes = removed.map { it.change("remove") }
        currentPlmChanges().addAll(changes)
        for (old in removed) {
            if (old.id == 0xB76F) cleanupSaveStationSpawnIfUnreferenced(old.param and 0xFF)
        }

        val name = customItemNameForPlm(plmId) ?: RomParser.plmDisplayName(plmId)
        val op = EditOperation(
            "Remove $name ($x,$y)",
            plmRemoves = changes,
            itemScope = ItemStateScope.THIS_STATE,
        )
        recordPlmOperation(op, before)
    }

    // ─── Enemy editing ────────────────────────────────────────

    internal fun enemyPlacementsNear(pixelX: Int, pixelY: Int, radius: Int = 16): List<EnemyPlacementRow> {
        fun near(x: Int, y: Int) = kotlin.math.abs(x - pixelX) < radius && kotlin.math.abs(y - pixelY) < radius
        return enemyPlacementRows(workingEnemies).filter { placement ->
            val enemy = placement.enemy
            if (near(enemy.x, enemy.y) || placement.babies.orEmpty().any { near(it.x, it.y) }) return@filter true
            if (placement.formation == EnemyFormation.SHIP)
                return@filter kotlin.math.abs(pixelX - enemy.x) < 96 && kotlin.math.abs(pixelY - enemy.y) < 40
            val parser = currentRomParser ?: return@filter false
            when {
                placement.formation == EnemyFormation.SHAKTOOL -> EnemySpritemap(parser).shaktoolPieces()?.any {
                    near(enemy.x + it.offsetX, enemy.y + it.offsetY)
                } == true
                placement.babies != null -> placement.babies.any { baby ->
                    TurtleFamily.babyPosition(enemy, baby, parser).let { near(it.x, it.y) }
                }
                enemy.id == 0xD6BF -> FirefleaFlight.offset(enemy, parser)?.let { near(enemy.x + it.x, enemy.y + it.y) } == true
                enemy.id == PuromiArc.SPECIES -> PuromiArc.offset(enemy, parser)?.let { near(enemy.x + it.x, enemy.y + it.y) } == true
                else -> RoomActor.byId[enemy.id]?.forcedStart(enemy, parser)?.let { near(it.x, it.y) } == true
            }
        }.toList()
    }

    /** Inspect the selected state's native transfers plus the pending population, without adopting source. */
    internal fun enemyGraphicsSlots(): EnemyGraphicsSlots? {
        val parser = currentRomParser ?: return null
        if (enemyPreviewProblem != null) return null
        val state = parser.parseRoomStatesWithData(currentRoomId).getOrNull(currentStateIndex) ?: return null
        val original = parser.parseEnemyPopulation(state.enemySetPtr)
        val nativeGraphics = parser.parseEnemyGfxSet(state.enemyGfxPtr).map { it.speciesId }
        val implicit = original.map { it.id }.toSet() - nativeGraphics.toSet()
        val customSizes = if (usesRoomAsmAuthoring) {
            runCatching { asmSourceWorkspace?.enabledCustomEnemyGfxSizeWords().orEmpty() }.getOrNull() ?: return null
        } else emptyMap()
        fun hasTransfer(id: Int): Boolean = ((customSizes[id] ?: parser.enemyGraphicsSizeWord(id) ?: 0) and 0x7FFF) != 0

        val edits = project.rooms[project.roomKey(currentRoomId)]
        if (usesRoomAsmAuthoring || edits == null || edits.enemyChanges.isEmpty()) {
            val retained = if (hasManagedEnemies()) workingEnemyGraphics.map { it.speciesId } else nativeGraphics
            return EnemyGraphicsSlots(retained, implicit + parser.inheritedEnemyGraphicsSpecies(workingEnemies), workingEnemies.map { it.id }, ::hasTransfer)
        }

        // The ROM build applies legacy common edits to the room header's population and graphics
        // pointers first. Other states may share either pointer independently.
        val header = parser.readRoomHeader(currentRoomId) ?: return null
        val commonBase = parser.parseEnemyPopulation(header.enemySetPtr)
        val commonPopulation = runCatching { applyEnemyChanges(commonBase, edits.enemyChanges) }.getOrNull() ?: return null
        val retained = if (header.enemyGfxPtr == state.enemyGfxPtr) {
            nativeGraphics + EnemyGraphicsSlots(nativeGraphics, commonBase.map { it.id }.toSet() + parser.inheritedEnemyGraphicsSpecies(commonPopulation),
                commonPopulation.map { it.id }, ::hasTransfer).additions
        } else nativeGraphics
        val selectedBase = if (header.enemySetPtr == state.enemySetPtr) commonPopulation else original
        val scoped = selectedStateEdits(edits)?.enemyChanges.orEmpty()
        val selectedPopulation = runCatching { applyEnemyChanges(selectedBase, scoped) }.getOrNull() ?: return null
        return EnemyGraphicsSlots(retained, selectedBase.map { it.id }.toSet() + parser.inheritedEnemyGraphicsSpecies(selectedPopulation),
            selectedPopulation.map { it.id }, ::hasTransfer)
    }

    internal fun enemyPopulationSpaceProblem(count: Int): String? {
        val free = (SourceEnemyPopulation.LIMIT - workingEnemies.size).coerceAtLeast(0)
        return when {
            free >= count -> null
            count > 1 -> "Needs $count enemy slots · $free free"
            else -> "All ${SourceEnemyPopulation.LIMIT} enemy slots are used"
        }
    }

    internal fun enemyPlacementProblem(enemyId: Int, slots: EnemyGraphicsSlots? = null): String? {
        if (enemyId in KraidEncounter.order) return "Kraid needs eight fixed slots. Open the Kraid encounter to review the arena."
        if (enemyId == RoomActor.SHIP_BOTTOM) return "The hull and pad are included with Samus' Ship"
        if (enemyId == RoomActor.SHIP.id) {
            if (workingEnemies.isNotEmpty()) return "Samus' Ship needs the first three enemy slots · place it first"
            if (slots?.fitsTogether(enemyId, RoomActor.SHIP_BOTTOM) == false) return "Need graphics space for both the ship and its lower hull"
        }
        if (enemyId == RoomActor.DUST_STATUE.id && workingEnemies.isNotEmpty()) return "The crumbling statue needs the first enemy slot"
        if (enemyId == TurtleFamily.BABY) return "Baby turtles are included with Kame (Mother Turtle) · choose the family preset"
        if (enemyId == TurtleFamily.MOTHER && workingEnemies.isNotEmpty()) return "Turtle family needs the first five enemy slots · place it before other enemies"
        if (enemyId == EyeWatcher.SPECIES && workingEnemies.isNotEmpty()) {
            return "Eye needs the first two enemy slots · place it before other enemies"
        }
        return enemyPopulationSpaceProblem(EnemyFormation.forSpecies(enemyId)?.size ?: 1)
    }

    fun addEnemy(enemyId: Int, pixelX: Int, pixelY: Int, initParam: Int? = null, properties: Int? = null) {
        val guided = initParam == null && properties == null
        val formation = if (guided) EnemyFormation.forSpecies(enemyId) else null
        val slots = enemyGraphicsSlots()
        val placementProblem = if (guided) enemyPlacementProblem(enemyId, slots) else enemyPopulationSpaceProblem(1)
        placementProblem?.let { postStatus(it); return }
        if (slots != null && slots.blocks(enemyId)) {
            postStatus(slots.fullMessage(enemyId, ::enemyDisplayName))
            return
        }
        val entry = if (guided) newEnemyPlacement(enemyId, pixelX, pixelY, workingBlocksWide * 16, currentRoomId)
            else RomParser.EnemyEntry(enemyId, pixelX, pixelY, initParam ?: 0, properties ?: 0x2800)
        val babies = if (formation == EnemyFormation.TURTLES) formation.members(entry).drop(1).map {
            it.copy(x = it.x.coerceIn(0, (workingBlocksWide * 16 - 1).coerceAtLeast(0)))
        } else null
        val placement = EnemyPlacementRow(workingEnemies.size, entry, formation, babies = babies)
        applyEnemyPlacementEdit("Add ${placement.name(enemyDisplayName(enemyId))}",
            EnemyPlacementEdit(placement.index, emptyList(), placement.records(entry)))
    }

    private fun stillReviewingKraid(expected: KraidInspection): Boolean {
        val parser = currentRomParser ?: return false
        // Resolving a layout scope may have created the room's first state manifest.
        val live = if (currentRoomId == KraidEncounter.ROOM) KraidEncounter.inspect(this, parser) else null
        if (live != null && (expected.stateId == null || expected.stateId == live.stateId) &&
            live == expected.copy(stateId = live.stateId)) return true
        postStatus("The arena changed. Review Kraid again before restoring.")
        return false
    }

    internal fun restoreKraidParts(expected: KraidInspection) {
        if (expected.missingTail.isEmpty() || !stillReviewingKraid(expected)) return
        val name = "Restore Kraid parts"
        if (usesRoomAsmAuthoring || hasManagedEnemies()) {
            editSourceEnemies(name) { entries ->
                require(entries == expected.actors && workingEnemyGraphics == listOf(KraidEncounter.graphics)) {
                    "Kraid’s records changed. Review the arena again."
                }
                entries + expected.missingTail
            }
        } else {
            applyEnemyPlacementEdit(name, EnemyPlacementEdit(expected.actors.size, emptyList(), expected.missingTail))
        }
    }

    internal fun restoreKraidCollision(expected: KraidInspection) {
        if (expected.differences.isEmpty() || !stillReviewingKraid(expected)) return
        if (pendingEdits.isNotEmpty() || pendingSourcePattern != null || floatingSelection != null) {
            postStatus("Finish the current stroke or selection before restoring collision.")
            return
        }
        if (!allowOrQueueLayoutEdit { restoreKraidCollision(expected) }) return
        expected.differences.forEach { applyTileEdit(it, useNew = true) }
        pushEditOperation(EditOperation("Restore Kraid collision", expected.differences))
    }

    fun removeEnemy(enemy: RomParser.EnemyEntry) = editSingleEnemy(enemy, null)

    fun updateEnemy(old: RomParser.EnemyEntry, new: RomParser.EnemyEntry) = editSingleEnemy(old, new)

    private fun editSingleEnemy(old: RomParser.EnemyEntry, new: RomParser.EnemyEntry?) {
        val index = workingEnemies.indexOfFirst { it === old }.takeIf { it >= 0 } ?: workingEnemies.indexOf(old)
        editEnemyPlacement(EnemyPlacementRow(index, old), new)
    }

    internal fun editEnemyPlacement(placement: EnemyPlacementRow, replacement: RomParser.EnemyEntry?, eye: RomParser.EnemyEntry? = placement.eye,
        babies: List<RomParser.EnemyEntry>? = null) {
        val edit = EnemyPlacementEdit(placement.index, placement.records(placement.enemy),
            replacement?.let { placement.records(it, eye, babies) }.orEmpty())
        val action = if (replacement == null) "Remove" else "Update"
        applyEnemyPlacementEdit("$action ${placement.name(enemyDisplayName(placement.enemy.id))}", edit)
    }

    private fun applyEnemyPlacementEdit(name: String, edit: EnemyPlacementEdit) {
        val stale = "This actor changed; select its current placement again."
        val next = edit.applyTo(workingEnemies) ?: run { postStatus(stale); return }
        if (usesRoomAsmAuthoring || hasManagedEnemies()) {
            editSourceEnemies(name) { entries -> requireNotNull(edit.applyTo(entries)) { stale } }
            return
        }
        val op = edit.operation(name)
        _workingEnemies.clear()
        _workingEnemies.addAll(next)
        currentEnemyChanges().addAll(op.enemyPlacementChanges())
        pushEditOperation(op)
    }

    // ─── Door editing ──────────────────────────────────────────

    internal fun armDoorStamp(stamp: DoorPaint) {
        require(stamp.roomId == currentRoomId && stamp.stateId == currentPlmStateId()) { "Select the current room and state again." }
        require(activeRoomLayer == RoomEditLayer.LAYER1 && floatingSelection == null && pendingEdits.isEmpty() &&
            pendingSourcePattern == null && pendingLayoutEditScope == null) { "Finish the selection or stroke on Layer 1 first." }
        mapSelStart = null
        mapSelEnd = null
        activeTool = EditorTool.PAINT
        doorStamp = stamp
        postStatus("Click a screen to place the door. Esc cancels.")
    }

    internal fun cancelDoorStamp(): Boolean {
        if (doorStamp == null) return false
        doorStamp = null
        activeTool = EditorTool.SELECT
        postStatus("Door placement cancelled.")
        return true
    }

    internal fun placeDoorStamp(
        stamp: DoorPaint, bx: Int, by: Int, existingFrame: Boolean = false, onPlaced: (() -> Unit)? = null,
    ): Boolean = runCatching {
        val parser = requireNotNull(currentRomParser)
        val expectedTool = if (existingFrame) EditorTool.SELECT else EditorTool.PAINT
        require(activeRoomLayer == RoomEditLayer.LAYER1 && currentRoomId == stamp.roomId && stamp.stateId == currentPlmStateId() &&
            activeTool == expectedTool && pendingEdits.isEmpty() && pendingSourcePattern == null &&
            pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && floatingSelection == null) {
            "Finish the current selection or stroke and return to Layer 1."
        }
        require(doorPreviewProblem == null && layoutPreviewProblem == null && objectPreviewProblem == null) {
            "Resolve the room source errors before placing a door."
        }
        val full = requireNotNull(stamp.placement(this, bx, by)) { "The full door must fit on a screen inside the room." }
        val placement = if (existingFrame) {
            require(stamp is DoorStamp && unlinkedDoorAt(bx, by) == DoorFrame(stamp.roomId, stamp.stateId, stamp.edge, stamp.cap)) {
                "The unlinked door changed. Select it again."
            }
            // Keep any custom lock parameters. Only turn the four solid outer blocks into a transition.
            full.copy(edits = full.edits.filter { it.newBlockWord ushr 12 == 9 }, cap = null)
        } else full
        placement.conflict(workingPlms)?.let { error(it) }
        if (stamp is DoorStamp) {
            val fresh = planDoorStamp(parser, stamp.edge, stamp.cap, stamp.opening, stamp.destinationName)
            require(fresh == stamp) { "The room or connection changed. Configure the door again." }
        } else require(tileGraphics?.supportsDoorFrame() == true && canAddDoorwayConnection(currentRoomId)) {
            "The room can no longer accept a standard door."
        }
        if (!allowOrQueueLayoutEdit {
                // A private layout fork reloads the same state and clears the transient paint buffer.
                val updated = when (stamp) {
                    is DoorStamp -> stamp.copy(stateId = currentPlmStateId())
                    is DoorFrame -> stamp.copy(stateId = currentPlmStateId())
                }
                activeTool = expectedTool
                if (!existingFrame) doorStamp = updated
                placeDoorStamp(updated, bx, by, existingFrame, onPlaced)
            }) return false
        val room = project.getOrCreateRoom(currentRoomId)
        val state = requireNotNull(currentStateEdits()) { "Select a room state first." }
        val states = room.states.filter { it.resources.level == state.resources.level }
        val header = requireNotNull(parser.readRoomHeader(currentRoomId))
        val cap = placement.cap
        // A shared layout needs the same cap in precisely the states using this opening.
        for (consumer in states) {
            val runtime = RoomStateLoader.header(header, room, consumer, requireNotNull(consumer.baseSourceStateIndex()), parser)
            if (runtime.tileset != currentTilesetId) {
                val graphics = TileGraphics(parser)
                require(graphics.loadTileset(runtime.tileset) && graphics.supportsDoorFrame()) {
                    "A shared state does not use the standard door tiles. Make this layout unique first."
                }
            }
            val entries = if (hasManagedPlms()) {
                val view = requireNotNull(asmPlmSourceBridge).managedView(currentRoomId, consumer.id)
                require(view.problem == null) { view.problem.orEmpty() }
                requireNotNull(view.document).entries
            } else applyPlmChanges(parser.parsePlmSet(runtime.plmSetPtr), room.plmChanges + consumer.plmChanges)
            placement.conflict(entries)?.let { error("${stateDisplayName(consumer)} · $it") }
            require(existingFrame || entries.size < 40) { "${stateDisplayName(consumer)} has no free object slot for the door." }
            if (cap != null) ShotSwitch.validate(entries + cap, workingBlocksWide, workingBlocksTall, stateDisplayName(consumer), switchPickups())
        }
        if (usesRoomAsmAuthoring) {
            editSourceDoorStructure((stamp as? DoorStamp)?.entry, null, placement = placement)
        } else {
            require(!hasManagedLayouts() && !hasManagedDoors()) { "Reopen this room in its ASM workspace." }
            if (cap != null && blockLinkedPlmMutation(states.size > 1)) return false
            val before = cap?.let { itemScopeSnapshot() }
            val operation = if (stamp is DoorStamp) {
                val seed = project.newRoomForPreviewId(currentRoomId)
                val index = stamp.index
                if (seed != null) {
                    project.requireEditableProjectDoors(currentRoomId)
                    require(seed.doors.size == index) { "Reload the project room before adding a door." }
                }
                require(room.doorChanges.none { it.doorIndex >= index }) { "Resolve the conflicting door override first." }
                val entry = stamp.entry
                val change = DoorChange(index, entry.destRoomPtr, entry.bitflag, entry.doorCapCode,
                    entry.screenX, entry.screenY, entry.distFromDoor, entry.entryCode, added = true)
                val definition = seed?.let { project.doorDefinition(entry) }
                if (seed != null) seed.doors += requireNotNull(definition) else room.doorChanges += change
                _workingDoors += entry
                EditOperation(if (existingFrame) "Link door" else "Place ${stamp.edge.label.lowercase()} door", placement.edits,
                    appendedDoor = change, appendedProjectDoor = definition?.copy())
            } else EditOperation("Place unlinked door", placement.edits)
            placement.edits.forEach { applyTileEdit(it, useNew = true) }
            if (cap == null) pushEditOperation(operation) else {
                val add = cap.change("add")
                for (consumer in states) consumer.plmChanges += add
                _workingPlms += cap
                recordPlmOperation(operation.copy(plmAdds = listOf(add)), requireNotNull(before))
            }
        }
        doorStamp = null
        activeTool = EditorTool.SELECT
        postStatus(if (stamp is DoorStamp) "Linked door ${stamp.index + 1} · ${stamp.label}"
            else "Unlinked door placed. Click the frame with Select to link it.")
        true
    }.getOrElse { postStatus("Door placement blocked · ${it.message}"); false }
        .also { placed -> if (placed) onPlaced?.invoke() }

    private fun ensureProjectObjectEdit(): Boolean =
        !usesRoomAsmAuthoring || project.newRoomForPreviewId(currentRoomId) == null || hasManagedPlms() ||
            ensureCurrentPlmSource(currentRomParser?.readRoomHeader(currentRoomId)?.name ?: "Room")

    internal fun canEditDoorStructure(roomId: Int = currentRoomId): Boolean {
        if (project.newRoomForPreviewId(roomId) != null) return true
        if (!usesRoomAsmAuthoring) return false
        val parser = currentRomParser ?: return false
        val header = parser.readRoomHeader(roomId) ?: return false
        return parser.parseDoorList(header.doorOut).all { it.isConnection }
    }

    /** Tile picking may safely append to ordinary ROM lists without enabling removal or reordering. */
    internal fun canAddDoorwayConnection(roomId: Int): Boolean {
        if (roomId != currentRoomId || doorPreviewProblem != null || doorEntries.size >= 16) return false
        if (usesRoomAsmAuthoring || project.newRoomForPreviewId(roomId) != null) return canEditDoorStructure(roomId)
        val header = currentRomParser?.readRoomHeader(roomId) ?: return false
        val edits = project.rooms[project.roomKey(roomId)]
        return header.area in 0..6 && header.doorOut in 0x8000..0xFFFE && edits?.effectiveHeaderChange?.doorOut == null &&
            !hasManagedLayouts() && !hasManagedDoors() && doorEntries.all { it.isConnection }
    }

    /** Existing layout-scope choices still apply. Publish the connection and doorway in one step. */
    internal fun addSourceDoorwayConnection(roomId: Int, opening: DoorwayOpening, x: Int, y: Int, onCreated: (Int) -> Unit) {
        require(currentRoomId == roomId) { "Reopen the source doorway." }
        val stateId = currentStateId
        if (!allowOrQueueLayoutEdit {
                runCatching {
                    require(currentStateId == stateId) { "The room state changed. Select the doorway again." }
                    addSourceDoorwayConnection(roomId, opening, x, y, onCreated)
                }.onFailure { postStatus("Door connection blocked: ${it.message}") }
            }) return
        val parser = requireNotNull(currentRomParser)
        val sourceArea = applyHeaderChanges(requireNotNull(parser.readRoomHeader(roomId))).area
        val entry = planRoomDoor(parser, sourceArea, opening.roomId, opening.direction,
            opening.screenX, opening.screenY, opening.doorCapCode)
        require(canAddDoorwayConnection(roomId)) { "This room cannot add another door connection." }
        if (usesRoomAsmAuthoring) {
            onCreated(editSourceDoorStructure(entry, null, x to y))
            return
        }
        require(project.newRoomForPreviewId(roomId) == null)
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
            pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty()) { "Finish the current stroke or selection first." }
        val index = doorEntries.size
        val edits = doorwayLinkEdits(x, y, index)
        require(edits.isNotEmpty()) { "Select a doorway tile first." }
        val change = DoorChange(index, entry.destRoomPtr, entry.bitflag, entry.doorCapCode, entry.screenX,
            entry.screenY, entry.distFromDoor, entry.entryCode, added = true)
        val room = project.getOrCreateRoom(roomId)
        require(room.doorChanges.none { it.doorIndex >= index }) { "Resolve the conflicting door override first." }
        room.doorChanges += change
        _workingDoors += entry
        edits.forEach { applyTileEdit(it, useNew = true) }
        pushEditOperation(EditOperation("Add door connection ${index + 1}", edits, appendedDoor = change))
        onCreated(index)
    }

    private fun doorwayLinkEdits(x: Int, y: Int, index: Int): List<TileEdit> =
        connectedDoorwayTiles(x, y).map { (bx, by) ->
            val word = readBlockWord(bx, by)
            val bts = readBts(bx, by)
            TileEdit(bx, by, word, word, bts, (bts and 0x80) or index)
        }

    private fun restoreDoorAppend(change: DoorChange, undo: Boolean, operation: EditOperation): Boolean {
        val room = project.rooms[project.roomKey(currentRoomId)] ?: return false
        if (undo) {
            // A later fork or state copy may now use this slot outside the layout being undone.
            val parser = currentRomParser ?: return false
            val layout = selectedStateEdits(room)?.resources?.level
            val otherLayouts = room.states.filter { it.resources.level != layout }.distinctBy { it.resources.level }
            if (operation.edits.isEmpty() || otherLayouts.any { state ->
                    val data = effectiveLevelDataForState(room, state, parser) ?: return@any true
                    val grid = LevelGrid.parse(data, workingBlocksWide, workingBlocksTall) ?: return@any true
                    (0 until grid.height).any { y -> (0 until grid.width).any { x ->
                        grid.type(x, y) == 9 && grid.bts(x, y) and 0x7F == change.doorIndex
                    } }
                }) {
                postStatus("Review the other layouts using this connection before undoing the door.")
                return false
            }
        }
        operation.appendedProjectDoor?.let { definition ->
            val seed = project.newRoomForPreviewId(currentRoomId) ?: return false
            return runCatching {
                project.requireEditableProjectDoors(currentRoomId)
                require(!hasManagedDoors() && seed.doors.size == change.doorIndex + (if (undo) 1 else 0) &&
                    room.doorChanges.none { it.doorIndex >= change.doorIndex } &&
                    (!undo || seed.doors.last() == definition)) { "The door list changed. Review the newer edits first." }
                if (undo) {
                    project.requireUnreferencedDoor(change.doorIndex, seed.previewDoorDefPtrs.getOrNull(change.doorIndex))
                    seed.removeConnection(change.doorIndex, room)
                } else seed.doors += definition.copy()
                refreshDoorSource()
                true
            }.getOrElse { postStatus(it.message.orEmpty()); false }
        }
        val expected = if (undo) listOf(change) else emptyList()
        if (!hasManagedDoors() && !hasManagedLayouts() && doorEntries.size == change.doorIndex + expected.size &&
            room.doorChanges.filter { it.doorIndex >= change.doorIndex } == expected &&
            (undo || canAddDoorwayConnection(currentRoomId))) {
            if (undo) room.doorChanges.remove(change) else room.doorChanges.add(change)
            if (undo) room.cameraEntries.remove("added-${change.doorIndex}")
            refreshDoorSource()
            return true
        }
        postStatus("The door list changed. Review the current connections before undoing this link.")
        return false
    }

    private fun editSourceDoorStructure(addition: RomParser.DoorEntry?, removeIndex: Int?, doorway: Pair<Int, Int>? = null,
                                        placement: DoorPlacement? = null): Int {
        val parser = requireNotNull(currentRomParser)
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the ASM workspace." }
        val roomId = currentRoomId
        fun idle() {
            require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null && pendingPlmAdds.isEmpty() &&
                pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) { "Finish the active stroke, selection or layout-scope choice before changing door structure." }
            require(currentRomParser === parser && asmPlmSourceBridge === bridge) { "The room ROM or ASM link changed; reopen the workspace." }
        }
        idle()
        refreshLinkedPlms()
        val room = project.rooms[project.roomKey(roomId)] ?: RoomEdits(roomId).also { it.ensureStateManifest(parser) }
        val staged = com.supermetroid.editor.asm.snapshotRoomForResize(room).also { it.ensureStateManifest(parser) }
        val selected = requireNotNull(selectedStateEdits(staged)) { "Select a readable room state." }
        val levels = staged.states.associate { it.id to requireNotNull(effectiveLevelDataForState(staged, it, parser)) { "Read every state before changing doors." } }
        require(levels.getValue(selected.id).contentEquals(workingLevelData)) { "The layout preview changed; review it before changing doors." }
        val index = removeIndex ?: doorEntries.size
        val linkEdits = placement?.edits ?: doorway?.let { (x, y) -> doorwayLinkEdits(x, y, index) }.orEmpty()
        if (doorway != null) require(linkEdits.isNotEmpty()) { "Select a doorway tile first." }
        val structure = bridge.doorStructure.plan(room, levels, addition, removeIndex, selected.id, linkEdits)
        val plan = if (placement == null) structure else {
            require((addition == null || structure.added?.change?.doorIndex == index) && linkEdits.filter { it.newBlockWord ushr 12 == 9 }
                .all { it.newBts == index }) { "The connection list changed. Configure the door again." }
            placement.cap?.let { bridge.withDoorCap(structure, selected.id, it, ::isEditorItemPlm) } ?: structure
        }
        val native = requireNotNull(parser.readRoomHeader(roomId))
        val afterLevels = com.supermetroid.editor.asm.AsmRoomLayoutSource(plan.replacements.getValue(PLM_SOURCE_FILE).second, bridge.context.identities())
            .resources(plan.after, (plan.after.effectiveHeaderChange?.width ?: native.width) * 16, (plan.after.effectiveHeaderChange?.height ?: native.height) * 16)
        val recordMapTransaction = prepareSourceMapTransaction?.invoke(parser)
        var history: com.supermetroid.editor.asm.AsmRoomAreaMoveHistory? = null
        val action = when {
            addition != null -> "Add door connection"
            removeIndex != null -> "Remove door connection"
            else -> "Place unlinked door"
        }
        recordRoomSourceOperation(roomId, action, fileId = PLM_SOURCE_FILE) { _, undo, redo ->
            history = bridge.doorStructure.apply(plan, ::idle) { restoring ->
                if (currentRoomId == roomId) {
                    val id = currentPlmStateId() ?: selectedStateEdits(staged)?.id
                    workingLevelData = if (restoring) levels[id]?.copyOf() else afterLevels[id]?.bytes()
                    doorEntries = effectiveDoorsForRoom(roomId, parser)
                    if (placement?.cap != null && !hasManagedPlms()) {
                        val state = selectedStateEdits(project.rooms[project.roomKey(roomId)])
                        val header = RoomStateLoader.header(native, plan.live, state, currentStateIndex, parser)
                        _workingPlms.clear()
                        _workingPlms.addAll(applyPlmChanges(parser.parsePlmSet(header.plmSetPtr),
                            plan.live.plmChanges + state?.plmChanges.orEmpty()))
                    }
                }
                if (restoring) undo() else redo()
                dirty = true; editVersion++
            }
        }
        refreshLinkedPlms()
        recordMapTransaction?.invoke(requireNotNull(history))
        if (placement == null) postStatus(if (addition != null) "Added connection ${index + 1}. Door data and layout are editable in ASM and the editor." else "Removed connection ${index + 1}; doorway indices were updated in all states. Surviving DoorDefs retain their identities.")
        return index
    }

    private fun romDefaultDoor(index: Int): RomParser.DoorEntry? {
        val current = doorEntries.getOrNull(index)?.takeIf { it.isConnection } ?: return null
        val parser = currentRomParser ?: return null
        if (project.newRoomForPreviewId(currentRoomId) != null) return null
        val nativeIndex = if (hasManagedDoors()) doorSourceIdentities[index] ?: return null else index
        val header = parser.readRoomHeader(currentRoomId) ?: return null
        val native = parser.parseDoorList(header.doorOut).getOrNull(nativeIndex)?.takeIf { it.isConnection } ?: return null
        if (current.doorDefPtr != 0 && current.doorDefPtr != native.doorDefPtr) return null
        return native.copy(doorDefPtr = current.doorDefPtr)
    }

    internal fun hasDoorRomOverride(index: Int): Boolean {
        val default = romDefaultDoor(index) ?: return false
        if (hasManagedDoors()) return default != doorEntries[index] || index in doorArrivalBindings
        return project.rooms[project.roomKey(currentRoomId)]?.doorChanges?.any { it.doorIndex == index } == true
    }

    internal fun restoreDoorRomDefault(index: Int, expected: RomParser.DoorEntry, expectedIdentity: Int? = null): Boolean =
        runCatching {
            val parser = requireNotNull(currentRomParser) { "Load the room's base ROM first." }
            require(doorPreviewProblem == null) { doorPreviewProblem.orEmpty() }
            require(doorEntries.getOrNull(index) == expected && doorSourceIdentities[index] == expectedIdentity) {
                "Connection changed. Review the current connection and try again."
            }
            val default = requireNotNull(romDefaultDoor(index)) { "This connection has no original ROM record." }
            if (!hasDoorRomOverride(index)) return false
            require(!asmNavigationEnabled || sharedDoorRooms(expected.doorDefPtr).size < 2 || canEditSharedDoor(expected.doorDefPtr)) {
                "Review the affected rooms and choose Edit shared record or Make this connection independent first."
            }
            val roomId = currentRoomId
            val description = "Restore ROM default for connection ${index + 1}"
            if (hasManagedDoors()) {
                recordRoomSourceOperation(roomId, description) { bridge, undo, redo ->
                    val view = bridge.doors.view(roomId)
                    require(view.problem == null) { view.problem.orEmpty() }
                    val current = view.resource?.entries?.getOrNull(index)
                    require(current != null && current.entry() == expected && current.identity == expectedIdentity) {
                        "Door source changed. Review the current connection and try again."
                    }
                    bridge.doors.edit(roomId, index, default, restoreNativeArrival = true, afterUndo = undo, afterRedo = redo)
                }
                refreshDoorSource()
                refreshSelectors()
            } else {
                val room = project.rooms.getValue(project.roomKey(roomId))
                val changes = room.doorChanges.filter { it.doorIndex == index }
                room.doorChanges.removeAll { it.doorIndex == index }
                doorEntries = effectiveDoorsForRoom(roomId, parser)
                undoStack.add(EditOperation(description,
                    doorConnectionHistory = DoorConnectionHistory(roomId, index, expected.doorDefPtr, changes, emptyList())))
                redoStack.clear()
                undoVersion++
                dirty = true
                editVersion++
            }
            postStatus("Restored the ROM default for connection ${index + 1}.")
            true
        }.getOrElse { postStatus("Connection restore blocked: ${it.message}"); false }

    private fun restoreDoorConnectionHistory(operation: EditOperation, undo: Boolean): Boolean = runCatching {
        val history = requireNotNull(operation.doorConnectionHistory)
        val parser = requireNotNull(currentRomParser)
        val index = history.index
        val room = project.rooms[project.roomKey(history.roomId)]
        val expectedChanges = if (undo) history.after else history.before
        require(currentRoomId == history.roomId && !hasManagedDoors() &&
            doorEntries.getOrNull(index)?.doorDefPtr == history.doorDefPtr &&
            (history.after.isNotEmpty() || romDefaultDoor(index)?.doorDefPtr == history.doorDefPtr) &&
            room?.doorChanges?.filter { it.doorIndex == index } == expectedChanges) {
            "Connection changed since this edit. Review the current connection first."
        }
        val changes = requireNotNull(room).doorChanges
        changes.removeAll { it.doorIndex == index }
        changes.addAll(if (undo) history.before else history.after)
        doorEntries = effectiveDoorsForRoom(currentRoomId, parser)
        val from = if (undo) undoStack else redoStack
        val to = if (undo) redoStack else undoStack
        from.removeAt(from.lastIndex)
        to.add(operation)
        undoVersion++
        dirty = true
        editVersion++
        true
    }.getOrElse { postStatus(it.message ?: "The connection history is unavailable."); false }

    fun updateDoor(index: Int, entry: RomParser.DoorEntry, expectedIdentity: Int? = null) {
        if (index < 0 || index >= _workingDoors.size) return
        if (!_workingDoors[index].isConnection || !entry.isConnection) {
            postStatus("This BTS slot is reserved for native elevator routing and cannot be edited as a door connection.")
            return
        }
        if (_workingDoors[index] == entry) return
        if (entry.entryCode != _workingDoors[index].entryCode &&
            doorCameraSetup(currentRoomId, index, _workingDoors[index], requireNotNull(currentRomParser)).mode != com.supermetroid.editor.data.CameraMode.PRESERVE) {
            postStatus("The camera controls own this arrival. Choose Keep existing behavior before assigning custom arrival ASM.")
            return
        }
        if (asmNavigationEnabled && sharedDoorRooms(entry.doorDefPtr).size > 1 && !canEditSharedDoor(entry.doorDefPtr)) {
            postStatus("This native DoorDef is shared. Choose Edit shared record after reviewing the affected rooms.")
            return
        }
        if (hasManagedDoors() || project.asmWorkspace.enabled && usesRoomAsmAuthoring) {
            val source = asmPlmSourceBridge
            if (source == null) { postStatus("Door edit blocked: wait for the ASM workspace."); return }
            val current = if (hasManagedDoors()) source.doors.view(currentRoomId).resource?.entries?.getOrNull(index) else null
            if (hasManagedDoors() && (current?.entry() != _workingDoors[index] || current.identity != (expectedIdentity ?: doorSourceIdentities[index]))) {
                refreshDoorSource()
                postStatus("Door source changed; review the refreshed connection before applying this edit.")
                return
            }
            if (runCatching { source.doors.validateEdit(currentRoomId, index, entry) }
                    .onFailure { postStatus("Door edit blocked: ${it.message}") }.isFailure) return
            if (!ensureDoorSource(currentRomParser?.readRoomHeader(currentRoomId)?.name ?: "Room")) return
            val bridge = requireNotNull(asmPlmSourceBridge)
            runCatching {
                val before = bridge.doors.sourceText()
                bridge.doors.edit(currentRoomId, index, entry)
                if (before != bridge.doors.sourceText()) recordManagedRoomOperation(EditOperation("Edit door ${index + 1}"), before, bridge, FX_SOURCE_FILE)
                refreshDoorSource()
                refreshSelectors() // A retargeted DoorDef may invalidate an incoming-door condition.
                dirty = true; editVersion++
            }.onFailure { postStatus("Door edit blocked: ${it.message}") }
            return
        }
        val original = _workingDoors[index]
        _workingDoors[index] = entry.copy(doorDefPtr = original.doorDefPtr)
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        val before = roomEdits.doorChanges.filter { it.doorIndex == index }
        val dc = DoorChange(
            doorIndex = index,
            destRoomPtr = entry.destRoomPtr,
            bitflag = entry.bitflag,
            doorCapCode = entry.doorCapCode,
            screenX = entry.screenX,
            screenY = entry.screenY,
            distFromDoor = entry.distFromDoor,
            entryCode = entry.entryCode,
            added = before.any { it.added },
        )
        roomEdits.doorChanges.removeAll { it.doorIndex == index }
        roomEdits.doorChanges.add(dc)
        undoStack.add(EditOperation("Edit connection ${index + 1}",
            doorConnectionHistory = DoorConnectionHistory(currentRoomId, index, original.doorDefPtr, before, listOf(dc))))
        redoStack.clear()
        undoVersion++
        dirty = true
        editVersion++
    }

    fun addProjectRoomDoor(
        roomId: Int,
        destinationRoomId: Int,
        direction: Int,
        screenX: Int,
        screenY: Int,
        romParser: RomParser,
        doorCapCode: Int? = null,
    ): Int {
        val projectRoom = project.newRoomForPreviewId(roomId)
        if (projectRoom == null || usesRoomAsmAuthoring) {
            require(roomId == currentRoomId && canEditDoorStructure(roomId)) { "Load an existing room in ASM mode before adding a connection." }
            val sourceArea = applyHeaderChanges(requireNotNull(romParser.readRoomHeader(roomId))).area
            val entry = planRoomDoor(romParser, sourceArea, destinationRoomId, direction, screenX, screenY, doorCapCode)
            return editSourceDoorStructure(entry, null)
        }
        project.requireEditableProjectDoors(roomId)
        require(projectRoom.doors.size < 16) { "SMEDIT currently supports at most 16 door connections per room" }
        val entry = planRoomDoor(romParser, projectRoom.header.area, destinationRoomId, direction, screenX, screenY, doorCapCode)
        projectRoom.doors += project.doorDefinition(entry)
        _workingDoors += entry
        dirty = true
        editVersion++
        return projectRoom.doors.lastIndex
    }

    /** Undo only the most recent add when workspace materialization fails. */
    internal fun rollbackAddedProjectRoomDoor(roomId: Int, doorIndex: Int) {
        val projectRoom = project.newRoomForPreviewId(roomId)
            ?: return
        require(doorIndex == projectRoom.doors.lastIndex) {
            "Only the most recently added room connection can be rolled back"
        }
        projectRoom.removeConnection(doorIndex, project.rooms[project.roomKey(roomId)])
        if (doorIndex in _workingDoors.indices) {
            _workingDoors.removeAt(doorIndex)
        }
        dirty = true
        editVersion++
    }

    /**
     * Remove a project-room connection. Door tiles referencing the removed
     * index must be erased first; higher BTS indices are shifted with the list.
     */
    fun removeProjectRoomDoor(roomId: Int, doorIndex: Int, expectedIdentity: Int? = null) {
        val projectRoom = project.newRoomForPreviewId(roomId)
        if (projectRoom == null || usesRoomAsmAuthoring) {
            require(roomId == currentRoomId && canEditDoorStructure(roomId)) { "Load an existing room in ASM mode before removing a connection." }
            if (expectedIdentity != null) require(asmPlmSourceBridge?.doors?.view(roomId)?.resource?.entries?.getOrNull(doorIndex)?.identity == expectedIdentity) {
                "Door order changed in ASM; review the current list before removing a connection."
            }
            editSourceDoorStructure(null, doorIndex)
            return
        }
        project.requireEditableProjectDoors(roomId)
        require(doorIndex in projectRoom.doors.indices) { "Door ${doorIndex + 1} does not exist" }
        require(currentRoomId == roomId && workingLevelData != null) { "Load the room before removing a door" }
        project.requireUnreferencedDoor(doorIndex, projectRoom.previewDoorDefPtrs.getOrNull(doorIndex))
        val shifts = planDoorwayShifts(doorIndex, workingBlocksWide, workingBlocksTall, ::readBlockWord, ::readBts)
        if (shifts.isNotEmpty()) {
            require(!romHasOpaqueSelectors && currentLayoutEditingContext()?.requiresScopeChoice != true) {
                "Resolve the layout editing scope before shifting doorway tiles."
            }
            shifts.forEach { (x, y, bts) -> setTileProperties(x, y, 0x9, bts) }
        }
        projectRoom.removeConnection(doorIndex, project.rooms[project.roomKey(roomId)])
        if (doorIndex in _workingDoors.indices) _workingDoors.removeAt(doorIndex)
        dirty = true
        editVersion++
    }

    internal fun commitCameraEdit(description: String, before: RoomCameraSnapshot, after: RoomCameraSnapshot): Boolean {
        requireIdleRoomCanvas(currentRoomId)
        val live = project.rooms[project.roomKey(currentRoomId)]
        require((live?.cameraSnapshot() ?: RoomCameraSnapshot()) == before) { "Camera setup changed. Reopen its controls." }
        if (before == after) return false
        val room = project.getOrCreateRoom(currentRoomId)
        room.restoreCamera(after)
        return pushEditOperation(EditOperation(description, cameraChange = RoomCameraChange(currentRoomId, before, after)))
    }

    internal var cameraTriggerFocusId by mutableStateOf<String?>(null)

    private fun restoreCameraHistory(operation: EditOperation, undo: Boolean): Boolean = runCatching {
        val change = requireNotNull(operation.cameraChange)
        require(currentRoomId == change.roomId) { "Reopen the room that owns this camera edit." }
        requireIdleRoomCanvas(change.roomId)
        val room = requireNotNull(project.rooms[project.roomKey(change.roomId)])
        require(room.cameraSnapshot() == if (undo) change.after else change.before) {
            "Camera setup changed. Undo newer camera edits first."
        }
        room.restoreCamera(if (undo) change.before else change.after)
        if (undo) { undoStack.removeAt(undoStack.lastIndex); removeRecordedOperationForCurrentScope(operation); redoStack.add(operation) }
        else { redoStack.removeAt(redoStack.lastIndex); recordOperationForCurrentScope(operation); undoStack.add(operation) }
        undoVersion++; scrollVersion++; dirty = true; editVersion++
        true
    }.getOrElse { postStatus("Camera Undo/Redo blocked: ${it.message}"); false }

    // ─── Scroll editing ─────────────────────────────────────────

    fun setScroll(screenX: Int, screenY: Int, newValue: Int, roomWidth: Int) {
        if (newValue !in 0..2 || roomWidth != workingBlocksWide / 16 || screenX !in 0 until roomWidth ||
            screenY !in 0 until workingBlocksTall / 16) return
        val idx = screenY * roomWidth + screenX
        if (idx !in _workingScrolls.indices) return
        val oldValue = _workingScrolls[idx]
        if (oldValue == newValue) return
        if (project.asmWorkspace.buildMode == com.supermetroid.editor.data.ProjectRomBuildMode.ASM_SOURCE) {
            if (!ensureInitialScrollSource(currentRomParser?.readRoomHeader(currentRoomId)?.name ?: "Room ${currentRoomId.toString(16).uppercase()}")) return
            val bridge = requireNotNull(asmPlmSourceBridge)
            val stateId = currentPlmStateId() ?: return
            runCatching {
                val before = bridge.sourceText()
                bridge.initialScrolls.edit(currentRoomId, stateId, idx, newValue)
                val after = bridge.sourceText()
                if (before != after) {
                    val op = EditOperation("Initial Screen Scroll ${oneBasedRoomCoordinate(screenX, screenY)} → ${listOf("Red", "Blue", "Green")[newValue]}")
                    managedPlmUndo[op] = ManagedSourceUndo(PLM_SOURCE_FILE, before, after, bridge.sourceUndoHead())
                    undoStack.add(op)
                    redoStack.clear()
                    undoVersion++
                    refreshInitialScrolls()
                    editVersion++
                }
            }.onFailure { postStatus("Initial scroll edit blocked: ${it.message}") }
            return
        }
        _workingScrolls[idx] = newValue
        val scrollChanges = currentScrollChanges()
        scrollChanges.removeAll { it.screenX == screenX && it.screenY == screenY }
        if (newValue != _originalScrolls[idx]) {
            scrollChanges.add(ScrollChange(screenX, screenY, _originalScrolls[idx], newValue))
        }

        val scrollName = when (newValue) { 0 -> "Red"; 1 -> "Blue"; 2 -> "Green"; else -> "0x${newValue.toString(16)}" }
        val sc = ScrollChange(screenX, screenY, oldValue, newValue)
        val op = EditOperation(
            "Screen Scroll ${oneBasedRoomCoordinate(screenX, screenY)} → $scrollName",
            scrollEdits = listOf(sc),
        )
        undoStack.add(op)
        redoStack.clear()
        undoVersion++
        scrollVersion++
        dirty = true
    }

    // ─── Room resize ─────────────────────────────────────────────

    /**
     * Resize the current room from (oldW x oldH) to (newW x newH) screens.
     * Copies existing tile data, BTS, and L2 into the new dimensions.
     * New columns/rows are filled with empty tiles (air). Truncated areas are discarded.
     */
    fun resizeRoom(
        oldWidth: Int, oldHeight: Int,
        newWidth: Int, newHeight: Int,
    ): Boolean {
        val data = workingLevelData ?: return false
        if (newWidth == oldWidth && newHeight == oldHeight) return false
        roomSizeProblem(newWidth, newHeight)?.let {
            postStatus(it)
            return false
        }
        if (project.rooms.values.any { it.asmDoorSourceVersion != 0 && asmPlmSourceBridge?.doors?.view(it.roomId)?.let { view -> view.problem != null } != false }) {
            postStatus("Resize blocked: repair or load the authored door sources first so incoming connections can be checked.")
            return false
        }
        if (usesRoomAsmAuthoring || hasManagedPlms() || hasManagedInitialScrolls() || hasManagedLayouts() || hasManagedRoomProperties() ||
            project.rooms.values.any { it.asmDoorSourceVersion != 0 }) {
            return resizeSourceRoom(oldWidth, oldHeight, newWidth, newHeight)
        }

        val newData = resizeLevelData(data, oldWidth, oldHeight, newWidth, newHeight)

        // Update working state
        workingLevelData = newData
        originalLevelData = newData.copyOf()
        workingBlocksWide = newWidth * 16
        workingBlocksTall = newHeight * 16

        // Resize scroll data: one byte per screen, default Blue (1)
        val newScrolls = resizeScrollGrid(_workingScrolls, oldWidth, oldHeight, newWidth, newHeight)
        _originalScrolls = newScrolls.copyOf()
        _workingScrolls = newScrolls
        scrollVersion++

        // Update room header with new dimensions
        val change = (project.getOrCreateRoom(currentRoomId).effectiveHeaderChange ?: RoomHeaderChange())
            .copy(width = newWidth, height = newHeight)
        setRoomHeaderChange(change)

        // Clear tile edit history (no longer valid for new dimensions)
        currentOperations().clear()
        currentScrollChanges().clear()
        undoStack.clear()
        managedPlmUndo.clear()
        redoStack.clear()
        undoVersion++

        // Force re-render
        editVersion++
        dirty = true
        return true
    }

    private fun resizeIncomingDoors(roomId: Int, parser: RomParser): List<Pair<Int, DoorChange>> = buildList {
        val sourceRooms = parser.roomCatalog.rooms.map { it.getRoomIdAsInt() } + project.rooms.values.map { it.roomId }
        for (sourceId in sourceRooms.distinct()) {
            val header = parser.readRoomHeader(sourceId) ?: continue
            val edits = project.rooms[project.roomKey(sourceId)]
            if (edits?.asmDoorSourceVersion != 0 && edits != null) {
                val view = requireNotNull(asmPlmSourceBridge?.doors?.view(sourceId)) { "Wait for authored door sources." }
                require(view.problem == null) { view.problem ?: "Repair the door source." }
                requireNotNull(view.resource).entries.filter { it.change.destRoomPtr == roomId }.forEach { add(sourceId to it.change) }
                continue
            }
            val pointer = edits?.effectiveHeaderChange?.doorOut ?: header.doorOut
            val doors = if (pointer in 0x8000..0xFFFE) parser.parseDoorList(pointer) else emptyList()
            val changes = edits?.effectiveDoorChanges.orEmpty().associateBy { it.doorIndex }
            for (index in (doors.indices.toList() + changes.keys).distinct().sorted()) {
                val door = changes[index] ?: doors.getOrNull(index)?.let {
                    DoorChange(index, it.destRoomPtr, it.bitflag, it.doorCapCode, it.screenX, it.screenY, it.distFromDoor, it.entryCode)
                } ?: continue
                if (door.destRoomPtr == roomId) add(sourceId to door)
            }
        }
    }

    /** Dimensions belong to the room, so every layout and camera resource participates in one transaction. */
    private fun resizeSourceRoom(oldWidth: Int, oldHeight: Int, width: Int, height: Int): Boolean = runCatching {
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null) { "Finish the current tile stroke or floating selection before resizing." }
        require(workingBlocksWide == oldWidth * 16 && workingBlocksTall == oldHeight * 16) { "The room dimensions changed; reopen Resize." }
        val parser = requireNotNull(currentRomParser)
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val room = project.rooms[project.roomKey(currentRoomId)] ?: RoomEdits(currentRoomId).also { it.ensureStateManifest(parser) }
        val selected = requireNotNull(currentPlmStateId() ?: selectedStateEdits(room)?.id)
        val native = requireNotNull(parser.readRoomHeader(room.roomId))
        require((room.effectiveHeaderChange?.width ?: native.width) == oldWidth && (room.effectiveHeaderChange?.height ?: native.height) == oldHeight) {
            "The room dimensions changed; reopen Resize."
        }
        val lists = effectiveAuthoredStatePlms()
        require(lists.size == room.states.size) { "Object state coverage is incomplete." }
        val objectsBefore = room.states.mapIndexed { index, state -> state.id to lists[index].second }.toMap()
        fun newlyCropped(x: Int, y: Int, scale: Int): Boolean =
            x in 0 until oldWidth * scale && y in 0 until oldHeight * scale && (x >= width * scale || y >= height * scale)
        val runtime = parser.parseRoomStatesWithData(room.roomId)
        for (state in room.states) {
            require(objectsBefore.getValue(state.id).none { newlyCropped(it.x, it.y, 16) }) {
                "Objects in state ${state.id} would be outside the resized room. Move or remove them before shrinking."
            }
            val actors = if (hasManagedEnemies()) {
                val view = bridge.enemies.view(room.roomId, state.id)
                require(view.problem == null) { view.problem ?: "Invalid actor source." }
                requireNotNull(view.resource).population.entries
            } else {
                val base = requireNotNull(runtime.getOrNull(state.baseSourceStateIndex() ?: -1))
                com.supermetroid.editor.rom.applyEnemyChanges(parser.parseEnemyPopulation(base.enemySetPtr), room.enemyChanges + state.enemyChanges)
            }
            require(actors.none { newlyCropped(it.x, it.y, 256) }) {
                "Actors in state ${state.id} would be outside the resized room. Move or remove them before shrinking."
            }
        }
        val beforeLevels = room.states.associate { it.id to requireNotNull(effectiveLevelDataForState(room, it, parser)) }
        require(beforeLevels.getValue(selected).contentEquals(workingLevelData) && objectsBefore.getValue(selected) == _workingPlms) {
            "The room preview changed; wait for the source preview, then resize again."
        }
        val plan = bridge.planResize(room.roomId, native.name, width, height, ::isEditorItemPlm, roomSnapshot = room)
        require(plan.gridsBefore.getValue(selected) == _workingScrolls.toList()) { "The scroll grid changed; wait for the source preview, then resize again." }
        val saves = com.supermetroid.editor.asm.AsmRoomObjectSource(plan.after, bridge.catalog.symbols, bridge.context.identities()).saveResources(room.roomId)
        for (save in saves.filterNot { it.cleared }) require(!newlyCropped(save.words[3], save.words[4], 256)) {
            "A save spawn's camera would be outside the resized room. Update its spawn before shrinking."
        }
        val area = room.effectiveHeaderChange?.area ?: native.area
        for (slot in objectsBefore.values.flatten().filter { it.id == 0xB76F }.map { it.param and 255 }.distinct()) {
            if (saves.any { it.slot == slot }) continue
            parser.readSaveEntry(area, slot)?.let { save ->
                require(!newlyCropped(save.scrollX, save.scrollY, 256)) {
                    "A save spawn's camera would be outside the resized room. Update its spawn before shrinking."
                }
            }
        }
        val sharedTargets = room.states.associate { state -> state.id to resizeLevelData(
            requireNotNull(effectiveLevelDataForState(room, state, parser, includeStateOperations = false)), oldWidth, oldHeight, width, height) }
        val targets = beforeLevels.mapValues { resizeLevelData(it.value, oldWidth, oldHeight, width, height) }
        val after = plan.afterModel
        stripTileEdits(after.operations)
        after.states.forEach { stripTileEdits(it.operations) }
        after.levelResourceOperations.clear()
        val operation = EditOperation("Resize room ${oldWidth}×${oldHeight} → ${width}×${height}")
        for ((resource, states) in after.states.groupBy { it.resources.level }.filter { after.asmLayoutSourceVersion == 0 }) {
            val state = states.first()
            val baseline = requireNotNull(effectiveLevelDataForState(after, state, parser, includeSharedOperations = false, includeStateOperations = false))
            val shared = sharedTargets.getValue(state.id)
            val edits = buildLevelDataDiff(baseline, shared, width * 16, height * 16)
            if (edits.isNotEmpty()) after.levelResourceOperations[resource] = mutableListOf(operation.copy(edits = edits))
            for (member in states) {
                val privateEdits = buildLevelDataDiff(shared, targets.getValue(member.id), width * 16, height * 16)
                if (privateEdits.isNotEmpty()) member.operations.add(operation.copy(edits = privateEdits))
            }
        }
        val sourceAfterLevels = if (after.asmLayoutSourceVersion == 0) emptyMap() else
            com.supermetroid.editor.asm.AsmRoomLayoutSource(plan.after, bridge.context.identities()).resources(after, width * 16, height * 16).mapValues { it.value.bytes() }
        val afterLevels = after.states.associate { state ->
            val data = sourceAfterLevels[state.id] ?: requireNotNull(effectiveLevelDataForState(after, state, parser))
            require(buildLevelDataDiff(data, targets.getValue(state.id), width * 16, height * 16).isEmpty()) { "A shared layout could not be resized without losing state differences." }
            state.id to data
        }
        val beforeBaselines = plan.beforeModel.states.associate { state -> state.id to requireNotNull(effectiveLevelDataForState(
            plan.beforeModel.copy(operations = mutableListOf()), state, parser, includeSharedOperations = false, includeStateOperations = false)) }
        val afterBaselines = if (after.asmLayoutSourceVersion != 0) afterLevels else after.states.associate { state -> state.id to requireNotNull(effectiveLevelDataForState(
            after.copy(operations = mutableListOf()), state, parser, includeSharedOperations = false, includeStateOperations = false)) }
        fun nativeGrids(w: Int, h: Int) = room.states.associate { state ->
            val base = requireNotNull(runtime.getOrNull(state.baseSourceStateIndex() ?: -1))
            state.id to resizeScrollGrid(parser.parseScrollData(base.scrollPtr, native.width, native.height), native.width, native.height, w, h)
        }
        val beforeNativeGrids = nativeGrids(oldWidth, oldHeight)
        val afterNativeGrids = nativeGrids(width, height)
        val recordMapTransaction = prepareSourceMapTransaction?.invoke(parser)
        val history = bridge.applyResize(plan, beforeTransition = {
            require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
                pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) { "Finish the active tile edit before restoring resize." }
            require(asmPlmSourceBridge === bridge && currentRomParser === parser) { "The room ROM or ASM link changed; reopen the current workspace." }
        }, onTransition = { undo ->
            if (currentRoomId == room.roomId) {
                val id = currentPlmStateId() ?: selectedStateEdits(room)?.id
                val levels = if (undo) beforeLevels else afterLevels
                if (id != null) levels[id]?.let { data ->
                    workingLevelData = data.copyOf()
                    originalLevelData = (if (undo) beforeBaselines else afterBaselines).getValue(id).copyOf()
                    workingBlocksWide = (if (undo) oldWidth else width) * 16
                    workingBlocksTall = (if (undo) oldHeight else height) * 16
                    _workingScrolls = (if (undo) plan.gridsBefore else plan.gridsAfter).getValue(id).toIntArray()
                    _originalScrolls = (if (undo) beforeNativeGrids else afterNativeGrids).getValue(id).copyOf()
                    _workingPlms.clear(); _workingPlms.addAll((if (undo) objectsBefore else plan.objectsAfter).getValue(id))
                    mapSelStart = null; mapSelEnd = null
                    scrollVersion++
                }
                val from = if (undo) undoStack else redoStack
                val to = if (undo) redoStack else undoStack
                val index = from.indexOfFirst { it === operation }
                if (index >= 0) { from.removeAt(index); to.add(operation) }
            }
            dirty = true; undoVersion++; editVersion++
        })
        recordManagedRoomOperation(operation, plan.before, bridge)
        refreshLinkedPlms()
        recordMapTransaction?.invoke(history)
        postStatus("Resized all ${room.states.size} state(s) to ${width}×${height} screens.")
        true
    }.getOrElse { postStatus("Resize blocked: ${it.message ?: "No changes applied."}"); false }

    // ─── FX editing ─────────────────────────────────────────────

    fun setFxChange(change: FxChange) {
        if (usesRoomAsmAuthoring || hasManagedFx()) {
            currentStateEdits()?.id?.let { editSourceFx(it, 0, change, allStates = true) }
            return
        }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.fxChange = change
        dirty = true
        editVersion++
    }

    fun setRoomStateFxChange(stateId: String, change: FxChange?, romParser: RomParser) {
        if (usesRoomAsmAuthoring || hasManagedFx()) { editSourceFx(stateId, 0, change); return }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val stateEdits = roomEdits.stateEditsForId(stateId)
            ?: error("Room state '$stateId' is not available for room 0x${currentRoomId.toString(16)}")
        stateEdits.fxChange = change
        dirty = true
        editVersion++
    }

    fun setRoomStateDoorFxChange(
        stateId: String,
        doorSelect: Int,
        change: FxChange?,
        romParser: RomParser,
        sourceDoor: ProjectSourceDoorReference? = null,
    ) {
        require((sourceDoor != null && doorSelect == 0) || (sourceDoor == null && doorSelect in 0x8000..0xFFF4)) { "Door-specific FX requires an incoming DoorDef reference." }
        if (usesRoomAsmAuthoring || hasManagedFx()) { editSourceFx(stateId, doorSelect, change, sourceDoor = sourceDoor); return }
        require(sourceDoor == null) { "Symbolic door FX requires ASM source mode." }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val stateEdits = roomEdits.stateEditsForId(stateId)
            ?: error("Room state '$stateId' is not available for room 0x${currentRoomId.toString(16)}")
        val key = doorSelect.toString(16).uppercase().padStart(4, '0')
        if (change == null) {
            stateEdits.doorFxChanges.remove(key)
        } else {
            stateEdits.doorFxChanges[key] = change
        }
        dirty = true
        editVersion++
    }

    // ─── Room header editing (area, map position, scrollers, CRE) ──

    fun setRoomHeaderChange(change: RoomHeaderChange) {
        if (hasManagedRoomProperties() || asmNavigationEnabled) {
            editSourceRoomProperties("Edit room header · ASM") { it.properties.editHeader(currentRoomId, change) }
            return
        }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.roomHeaderChange = change
        dirty = true
        editVersion++
    }

    fun setRoomHeaderChangeForId(roomAddress: Int, change: RoomHeaderChange) {
        if (hasManagedRoomProperties(roomAddress)) {
            editSourceRoomProperties("Edit room header · ASM", roomAddress) { it.properties.editHeader(roomAddress, change) }
            return
        }
        val roomEdits = project.getOrCreateRoom(roomAddress)
        roomEdits.roomHeaderChange = change
        dirty = true
        editVersion++
    }

    /**
     * Move a room to another real ROM area and keep area-coupled data coherent.
     *
     * The room header has no "unassigned" area value: 0 is Crateria. This method
     * therefore accepts only the seven real areas, migrates the room's visible
     * minimap and map-station reveal rectangle, and recomputes the cross-area bit
     * for every incoming and outgoing door. Standard save-station AreaSave
     * entries are migrated into an unused preallocated destination slot.
     */
    private fun effectiveRoomPlms(
        roomId: Int, romParser: RomParser,
        readPopulation: (Int) -> List<RomParser.PlmEntry> = { romParser.parsePlmSet(it) },
    ): List<RomParser.PlmEntry> {
        val room = project.rooms[project.roomKey(roomId)]
        if ((room?.asmPlmSourceVersion ?: 0) != 0) {
            val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the authored object source." }
            return room!!.effectiveStates.flatMap { state ->
                val view = bridge.managedView(roomId, state.id)
                require(view.problem == null) { "Room ${roomId.toString(16)} objects: ${view.problem}" }
                requireNotNull(view.document).entries
            }.distinct()
        }
        val states = room?.effectiveStates?.takeIf { it.isNotEmpty() } ?: RoomEdits(roomId).ensureStateManifest(romParser)
        val commonChanges = room?.plmChanges.orEmpty()
        val runtime = romParser.parseRoomStatesWithData(roomId)
        return states.flatMap { state ->
            val source = readPopulation(runtime[requireNotNull(state.baseSourceStateIndex())].plmSetPtr)
            applyPlmChanges(source, commonChanges + state.plmChanges)
        }.distinct()
    }

    private fun effectiveCurrentStatePlms(parser: RomParser): List<RomParser.PlmEntry> {
        val edits = project.rooms[project.roomKey(currentRoomId)]
        val state = selectedStateEdits(edits)
        if (hasManagedPlms()) return state?.let { asmPlmSourceBridge?.managedView(currentRoomId, it.id)?.document?.entries }.orEmpty()
        val native = parser.parseRoomStatesWithData(currentRoomId).getOrNull(state?.baseSourceStateIndex() ?: currentStateIndex) ?: return emptyList()
        return applyPlmChanges(applyPlmChanges(parser.parsePlmSet(native.plmSetPtr), edits?.plmChanges.orEmpty()), state?.plmChanges.orEmpty())
    }

    private fun effectiveIncomingDoorPtr(roomId: Int, romParser: RomParser): Int? {
        for (info in romParser.roomCatalog.rooms) {
            val sourceRoomId = info.getRoomIdAsInt()
            for (door in effectiveDoorsForRoom(sourceRoomId, romParser)) {
                if (door.destRoomPtr == roomId && door.doorDefPtr != 0) return door.doorDefPtr
            }
        }
        return null
    }

    private fun planAreaSaveMigration(
        roomId: Int,
        sourceArea: Int,
        targetArea: Int,
        effectiveRooms: List<Room>,
        romParser: RomParser,
    ): AreaSaveMigrationPlanning {
        val authored = asmPlmSourceBridge?.let { bridge -> project.rooms.values.filter { it.asmPlmSourceVersion != 0 }
            .flatMap { bridge.saveResources(it.roomId) } }.orEmpty()
        val authoredBySlot = authored.associateBy { it.area to it.slot }
        val allOverrides = project.rooms.values.flatMap { it.saveStationSpawns } + authored.map { save ->
            SaveStationSpawnChange(save.area, save.slot, save.words[0], save.words[1], save.words[3], save.words[4], save.words[5], save.words[6], clearSlot = save.cleared)
        }
        val overridesBySlot = allOverrides.groupBy { it.area to it.saveIndex }
        val duplicateSlot = overridesBySlot.entries.firstOrNull { (_, entries) -> entries.size > 1 }
        if (duplicateSlot != null) {
            val (area, index) = duplicateSlot.key
            return AreaSaveMigrationPlanning(error = "Cannot migrate AreaSave: slot $area:$index already has conflicting project overrides.")
        }

        fun overrideAt(area: Int, index: Int): SaveStationSpawnChange? =
            overridesBySlot[area to index]?.singleOrNull()

        fun effectiveSlot(area: Int, index: Int): SaveStationSpawnChange? {
            val override = overrideAt(area, index)
            if (override != null) return override
            val rom = romParser.readSaveEntry(area, index) ?: return null
            return SaveStationSpawnChange(
                area = area,
                saveIndex = index,
                roomId = rom.roomId,
                doorPtr = rom.doorPtr,
                scrollX = rom.scrollX,
                scrollY = rom.scrollY,
                samusY = rom.samusY,
                samusX = rom.samusX,
            )
        }

        val savePlms = effectiveRoomPlms(roomId, romParser).filter { it.id == 0xB76F }
        val effectiveLoadReferences = buildList {
            for (area in 0 until MinimapData.NUM_AREAS) {
                for (index in 0 until romParser.saveEntryCount(area)) {
                    val slot = effectiveSlot(area, index) ?: continue
                    if (!slot.clearSlot && slot.roomId == roomId) add(index to slot)
                }
            }
        }
        val specialLoadReference = effectiveLoadReferences.firstOrNull {
            (index, _) -> index !in 0 until RomParser.SAVE_STATION_SLOT_COUNT
        }
        if (specialLoadReference != null) {
            val (index, slot) = specialLoadReference
            return AreaSaveMigrationPlanning(
                error = "Cannot move this room yet: AreaSave load-station entry ${slot.area}:$index is an " +
                    "elevator/start/debug record rather than a save-station slot.",
            )
        }
        val effectiveReferences = effectiveLoadReferences.map { it.second }
        val invalidProjectReference = allOverrides.firstOrNull {
            !it.clearSlot && it.roomId == roomId &&
                (it.area !in 0 until MinimapData.NUM_AREAS ||
                    it.saveIndex !in 0 until RomParser.SAVE_STATION_SLOT_COUNT ||
                    romParser.readSaveEntry(it.area, it.saveIndex) == null)
        }
        if (invalidProjectReference != null) {
            return AreaSaveMigrationPlanning(error = "Cannot migrate AreaSave: project slot ${invalidProjectReference.area}:${invalidProjectReference.saveIndex} is not writable.")
        }
        if (savePlms.isEmpty() && effectiveReferences.isEmpty()) return AreaSaveMigrationPlanning(plan = AreaSaveMigrationPlan())
        if (savePlms.isEmpty()) {
            return AreaSaveMigrationPlanning(
                error = "Cannot move this room yet: its AreaSave reference is a start/elevator entry rather than a save-station PLM.",
            )
        }

        val unrelatedReference = effectiveReferences.firstOrNull { it.area != sourceArea }
        if (unrelatedReference != null) {
            return AreaSaveMigrationPlanning(
                error = "Cannot migrate AreaSave: room reference ${unrelatedReference.area}:${unrelatedReference.saveIndex} is outside its current area $sourceArea.",
            )
        }

        // AreaSave entries are authoritative for room ownership. A few projects
        // created by older editor builds contain a save PLM whose low parameter
        // byte was reassigned while repainting the station, without a matching
        // AreaSave override. Reconcile the unique unmatched PLM/index pair here
        // so the move repairs that project instead of permanently blocking it.
        val plmsByParameterIndex = savePlms.groupBy { it.param and 0xFF }
        val sourceIndexByParameterIndex = mutableMapOf<Int, Int>()
        val sourceSlots: List<Pair<Int, SaveStationSpawnChange>>
        val sourceIndicesToClear: Set<Int>
        var reconstructedSlotCount = 0
        if (effectiveReferences.isEmpty()) {
            val legacyPlm = savePlms.singleOrNull()
            val wasAddedByProject = legacyPlm != null &&
                project.rooms[project.roomKey(roomId)]?.plmChanges.orEmpty().any { change ->
                    change.action == "add" && change.plmId == legacyPlm.id &&
                        change.x == legacyPlm.x && change.y == legacyPlm.y && change.param == legacyPlm.param
                }
            if (!wasAddedByProject || legacyPlm == null) {
                return AreaSaveMigrationPlanning(
                    error = "Cannot move this room yet: its save-station PLMs have no room-owned AreaSave reference.",
                )
            }
            val incomingDoorPtr = effectiveIncomingDoorPtr(roomId, romParser)
                ?: return AreaSaveMigrationPlanning(
                    error = "Cannot reconstruct this added save station because the room has no incoming door for its resume record.",
                )
            val parameterIndex = legacyPlm.param and 0xFF
            val scrollX = (legacyPlm.x / 16) * 256
            val scrollY = (legacyPlm.y / 16) * 256
            sourceIndexByParameterIndex[parameterIndex] = parameterIndex
            sourceSlots = listOf(
                parameterIndex to SaveStationSpawnChange(
                    area = sourceArea,
                    saveIndex = parameterIndex,
                    roomId = roomId,
                    doorPtr = incomingDoorPtr,
                    scrollX = scrollX.toUnsigned16(),
                    scrollY = scrollY.toUnsigned16(),
                    samusY = (legacyPlm.y * 16 - scrollY - 24).toUnsigned16(),
                    samusX = (legacyPlm.x * 16 - scrollX - 112).toUnsigned16(),
                    autoDerived = true,
                ),
            )
            sourceIndicesToClear = emptySet()
            reconstructedSlotCount = 1
        } else {
            val referencesByIndex = effectiveReferences.associateBy { it.saveIndex }
            val claimedReferenceIndices = mutableSetOf<Int>()
            for (parameterIndex in plmsByParameterIndex.keys.sorted()) {
                if (parameterIndex in referencesByIndex) {
                    sourceIndexByParameterIndex[parameterIndex] = parameterIndex
                    claimedReferenceIndices.add(parameterIndex)
                }
            }
            val unmatchedParameterIndices = plmsByParameterIndex.keys - sourceIndexByParameterIndex.keys
            val unmatchedReferences = effectiveReferences.filter { it.saveIndex !in claimedReferenceIndices }
            if (unmatchedParameterIndices.size == 1 && unmatchedReferences.size == 1) {
                sourceIndexByParameterIndex[unmatchedParameterIndices.single()] = unmatchedReferences.single().saveIndex
                claimedReferenceIndices.add(unmatchedReferences.single().saveIndex)
            }
            if (sourceIndexByParameterIndex.size != plmsByParameterIndex.size ||
                claimedReferenceIndices.size != effectiveReferences.size
            ) {
                return AreaSaveMigrationPlanning(
                    error = "Cannot move this room yet: its save-station PLMs and AreaSave references cannot be paired unambiguously.",
                )
            }
            sourceSlots = claimedReferenceIndices.sorted().map { index ->
                index to referencesByIndex.getValue(index)
            }
            sourceIndicesToClear = claimedReferenceIndices
        }

        val targetPlmIndices = effectiveRooms.asSequence()
            .filter { it.roomId != roomId && it.area == targetArea }
            .flatMap { room -> effectiveRoomPlms(room.roomId, romParser).asSequence() }
            .filter { it.id == 0xB76F }
            .map { it.param and 0xFF }
            .toMutableSet()
        val allocated = mutableSetOf<Int>()
        val destinationBySource = mutableMapOf<Int, Int>()
        for ((sourceIndex, _) in sourceSlots) {
            val candidates = (0 until romParser.saveStationSlotCount(targetArea)).filter { index ->
                if (index in targetPlmIndices || index in allocated) return@filter false
                if (authored.any { it.area == targetArea && it.slot == index && it.ownerRoomId != roomId }) return@filter false
                if (romParser.readSaveEntry(targetArea, index)?.roomId !in listOf(0, roomId)) return@filter false
                val slot = effectiveSlot(targetArea, index) ?: return@filter false
                slot.clearSlot || slot.roomId == 0
            }
            val destinationIndex = when {
                sourceIndex in candidates -> sourceIndex
                candidates.isNotEmpty() -> candidates.first()
                else -> return AreaSaveMigrationPlanning(
                    error = "Cannot move this save station to ${MinimapData.AREA_NAMES[targetArea]}: it has no empty preallocated AreaSave slot. Table expansion is required for this destination.",
                )
            }
            allocated.add(destinationIndex)
            destinationBySource[sourceIndex] = destinationIndex
        }

        val replacements = savePlms.map { plm ->
            val sourceIndex = sourceIndexByParameterIndex.getValue(plm.param and 0xFF)
            val destinationIndex = destinationBySource.getValue(sourceIndex)
            plm to ((plm.param and 0xFF00) or destinationIndex)
        }
        val overrides = buildList {
            for ((sourceIndex, sourceSlot) in sourceSlots) {
                if (sourceIndex in sourceIndicesToClear) {
                    add(SaveStationSpawnChange.cleared(sourceArea, sourceIndex))
                }
                add(
                    sourceSlot.copy(
                        area = targetArea,
                        saveIndex = destinationBySource.getValue(sourceIndex),
                        clearSlot = false,
                    ),
                )
            }
        }
        return AreaSaveMigrationPlanning(
            plan = AreaSaveMigrationPlan(
                plmReplacements = replacements,
                spawnOverrides = overrides,
                migratedSlotCount = sourceIndicesToClear.size,
                reconstructedSlotCount = reconstructedSlotCount,
                sourceRecords = overrides.map { spawn ->
                    val sourceIndex = destinationBySource.entries.singleOrNull { it.value == spawn.saveIndex }?.key
                    val sourceWords = sourceIndex?.let { authoredBySlot[sourceArea to it]?.words ?: romParser.readSaveEntry(sourceArea, it)?.words() }
                    val words = if (spawn.clearSlot) List(7) { 0 } else listOf(spawn.roomId, spawn.doorPtr,
                        if (reconstructedSlotCount > 0) 0 else requireNotNull(sourceWords)[2],
                        spawn.scrollX, spawn.scrollY, spawn.samusY, spawn.samusX)
                    roomSaveResource(roomId, spawn.area, spawn.saveIndex, words,
                        if (spawn.clearSlot) null else sourceIndex?.let { authoredBySlot[sourceArea to it]?.sourceDoor })
                },
            ),
        )
    }

    private fun applyAreaSaveMigration(roomId: Int, plan: AreaSaveMigrationPlan) {
        if (plan.migratedSlotCount == 0 && plan.reconstructedSlotCount == 0) return
        val roomEdits = project.getOrCreateRoom(roomId)
        for ((plm, newParam) in plan.plmReplacements) {
            roomEdits.plmChanges.add(PlmChange("remove", plm.id, plm.x, plm.y, plm.param))
            roomEdits.plmChanges.add(PlmChange("add", plm.id, plm.x, plm.y, newParam))
        }
        for (override in plan.spawnOverrides) {
            for (edits in project.rooms.values) {
                edits.saveStationSpawns.removeAll {
                    it.area == override.area && it.saveIndex == override.saveIndex
                }
            }
            roomEdits.saveStationSpawns.add(override)
        }
    }

    fun reassignRoomArea(
        roomId: Int,
        targetArea: Int,
        romParser: RomParser,
    ): RoomAreaReassignmentResult {
        val baseRoom = romParser.readRoomHeader(roomId)
            ?: return RoomAreaReassignmentResult(false, "Room 0x${roomId.toString(16).uppercase()} could not be read.", -1, targetArea)
        var sourceArea = applyHeaderChanges(baseRoom).area
        if (targetArea !in 0 until com.supermetroid.editor.rom.MinimapData.NUM_AREAS) {
            return RoomAreaReassignmentResult(false, "Area $targetArea is invalid; rooms must use Crateria through Ceres.", sourceArea, targetArea)
        }
        val sourceMove = project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE || project.rooms.values.any {
            it.asmRoomPropertiesSourceVersion != 0 || it.asmDoorSourceVersion != 0 || it.asmPlmSourceVersion != 0
        }
        if (sourceMove) runCatching {
            require(asmNavigationEnabled) { "Enable the project ASM source workspace before moving source-managed rooms." }
            val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the ASM workspace." }
            require(bridge.context.parser === romParser) { "The room ROM changed; wait for the current ASM link." }
            bridge.properties.refreshAll(); bridge.doors.refreshAll()
            for (room in project.rooms.values) {
                if (room.asmRoomPropertiesSourceVersion != 0) require(bridge.properties.view(room.roomId).problem == null) { "Repair the authored header/state fields for ${room.roomId.toString(16)} before moving areas." }
                if (room.asmDoorSourceVersion != 0) require(bridge.doors.view(room.roomId).problem == null) { "Repair the authored doors for ${room.roomId.toString(16)} before moving areas." }
            }
        }.onFailure {
            val message = "Cannot move ${baseRoom.name}: ${it.message}"
            postStatus(message)
            return RoomAreaReassignmentResult(false, message, sourceArea, targetArea)
        }
        sourceArea = applyHeaderChanges(baseRoom).area
        if (sourceArea == targetArea) {
            return RoomAreaReassignmentResult(true, "${baseRoom.name} is already in ${MinimapData.AREA_NAMES[targetArea]}.", sourceArea, targetArea)
        }

        val linkedRoomIds = project.rooms.values.filter { it.asmDoorSourceVersion != 0 }.flatMap { edits ->
            asmPlmSourceBridge?.doors?.view(edits.roomId)?.resource?.entries.orEmpty().map { it.change.destRoomPtr }
        }
        val effectiveRooms = (romParser.roomCatalog.rooms.map { it.getRoomIdAsInt() } + project.rooms.values.map { it.roomId } + linkedRoomIds + roomId).distinct().mapNotNull { id ->
            romParser.readRoomHeader(id)?.let(::applyHeaderChanges)
        }
        val areaSavePlanning = runCatching { planAreaSaveMigration(roomId, sourceArea, targetArea, effectiveRooms, romParser) }
            .getOrElse {
                val message = "Cannot move ${baseRoom.name}: ${it.message}"
                postStatus(message)
                return RoomAreaReassignmentResult(false, message, sourceArea, targetArea)
            }
        if (areaSavePlanning.error != null) {
            val message = "Cannot move ${baseRoom.name}: ${areaSavePlanning.error}"
            postStatus(message)
            return RoomAreaReassignmentResult(false, message, sourceArea, targetArea)
        }
        val areaSavePlan = areaSavePlanning.plan ?: AreaSaveMigrationPlan()
        val movingRoom = applyHeaderChanges(baseRoom)
        val sourceOwnership = roomMapOwnershipMask(
            movingRoom,
            effectiveRooms.filter { it.area == sourceArea },
        )
        fun sourceAwareMap(area: Int): Pair<MinimapData, MapStationData> {
            val minimaps = asmPlmSourceBridge?.minimaps
            if (sourceMove && minimaps?.isAvailable() == true) {
                val view = minimaps.effectiveView(area, project)
                require(view.editable) { view.problem ?: "The area map source is ASM-only." }
                return requireNotNull(view.map) to requireNotNull(view.stations)
            }
            return effectiveMinimapData(romParser, project, area) to effectiveMapStationData(romParser, project, area)
        }
        val sourceData = runCatching { sourceAwareMap(sourceArea) }.getOrElse {
            val message = "Cannot move ${baseRoom.name}: ${it.message}"
            postStatus(message)
            return RoomAreaReassignmentResult(false, message, sourceArea, targetArea)
        }
        val destinationData = runCatching { sourceAwareMap(targetArea) }.getOrElse {
            val message = "Cannot move ${baseRoom.name}: ${it.message}"
            postStatus(message)
            return RoomAreaReassignmentResult(false, message, sourceArea, targetArea)
        }
        val sourceMap = sourceData.first
        val destinationMap = destinationData.first
        val roomTiles = extractRoomTiles(
            sourceMap,
            movingRoom.mapX,
            movingRoom.mapY,
            movingRoom.width,
            movingRoom.height,
            sourceOwnership,
        )
        val sourceStation = sourceData.second
        val destinationStation = destinationData.second
        val destinationPosition = findAvailableRoomMapPosition(
            mapData = destinationMap,
            stationData = destinationStation,
            rooms = effectiveRooms.filter { it.roomId != roomId && it.area == targetArea },
            width = movingRoom.width,
            height = movingRoom.height,
            preferredX = movingRoom.mapX,
            preferredY = movingRoom.mapY,
        )
        if (destinationPosition == null) {
            val message = "Cannot move ${baseRoom.name}: ${com.supermetroid.editor.rom.MinimapData.AREA_NAMES[targetArea]} has no safe ${movingRoom.width}x${movingRoom.height} map rectangle available."
            postStatus(message)
            return RoomAreaReassignmentResult(false, message, sourceArea, targetArea)
        }
        val (destinationX, destinationY) = destinationPosition
        val stationRect = extractMapStationRect(
            sourceStation,
            movingRoom.mapX,
            movingRoom.mapY,
            movingRoom.width,
            movingRoom.height,
            sourceOwnership,
        )
        val mapPlan = project.copy(minimapEdits = project.minimapEdits.mapValuesTo(linkedMapOf()) { it.value.toMutableList() },
            mapStationEdits = project.mapStationEdits.mapValuesTo(linkedMapOf()) { it.value.toMutableList() })
        persistMinimapData(
            romParser,
            mapPlan,
            clearRoomTiles(
                sourceMap,
                movingRoom.mapX,
                movingRoom.mapY,
                movingRoom.width,
                movingRoom.height,
                sourceOwnership,
            ),
        )
        persistMinimapData(
            romParser,
            mapPlan,
            placeRoomTilesNonEmpty(
                destinationMap,
                destinationX,
                destinationY,
                movingRoom.width,
                movingRoom.height,
                roomTiles,
            ),
        )
        persistMapStationData(
            romParser,
            mapPlan,
            clearMapStationRect(
                sourceStation,
                movingRoom.mapX,
                movingRoom.mapY,
                movingRoom.width,
                movingRoom.height,
                sourceOwnership,
            ),
        )
        persistMapStationData(
            romParser,
            mapPlan,
            placeMapStationRect(destinationStation, destinationX, destinationY, stationRect),
        )

        val updatedHeader = (project.rooms[project.roomKey(roomId)]?.effectiveHeaderChange ?: RoomHeaderChange()).copy(
            area = targetArea.takeIf { it != baseRoom.area },
            mapX = destinationX.takeIf { it != baseRoom.mapX },
            mapY = destinationY.takeIf { it != baseRoom.mapY },
        )
        val doorUpdates = linkedMapOf<Int, MutableList<DoorChange>>()
        var updatedDoors = 0
        for (sourceRoom in effectiveRooms) {
            val sourceId = sourceRoom.roomId
            val effectiveSourceArea = if (sourceId == roomId) targetArea else sourceRoom.area
            val doors = effectiveDoorsForRoom(sourceId, romParser)
            for ((doorIndex, door) in doors.withIndex()) {
                val destination = effectiveRooms.firstOrNull { it.roomId == door.destRoomPtr } ?: continue
                if (sourceId != roomId && destination.roomId != roomId) continue
                val effectiveDestinationArea = if (destination.roomId == roomId) targetArea else destination.area
                val desiredBitflag = if (effectiveSourceArea != effectiveDestinationArea) {
                    door.bitflag or 0x40
                } else {
                    door.bitflag and 0x40.inv()
                }
                if (desiredBitflag == door.bitflag) continue
                val updatedDoor = DoorChange(
                    doorIndex = doorIndex,
                    destRoomPtr = door.destRoomPtr,
                    bitflag = desiredBitflag,
                    doorCapCode = door.doorCapCode,
                    screenX = door.screenX,
                    screenY = door.screenY,
                    distFromDoor = door.distFromDoor,
                    entryCode = door.entryCode,
                )
                doorUpdates.getOrPut(sourceId) { mutableListOf() }.add(updatedDoor)
                updatedDoors++
            }
        }

        val sourceHistory = if (sourceMove) runCatching {
            val bridge = requireNotNull(asmPlmSourceBridge)
            val plan = bridge.areaMoves.plan(roomId, updatedHeader.copy(area = targetArea, mapX = destinationX, mapY = destinationY),
                doorUpdates, areaSavePlan, mapPlan.minimapEdits, mapPlan.mapStationEdits, setOf(sourceArea, targetArea),
                ::isEditorItemPlm, bridge.describePlm)
            applySourceRoomMove(roomId, romParser, plan)
        }.getOrElse {
            val message = "Cannot move ${baseRoom.name}: ${it.message}"
            postStatus(message)
            return RoomAreaReassignmentResult(false, message, sourceArea, targetArea)
        } else {
            project.minimapEdits.clear(); project.minimapEdits.putAll(mapPlan.minimapEdits)
            project.mapStationEdits.clear(); project.mapStationEdits.putAll(mapPlan.mapStationEdits)
            project.getOrCreateRoom(roomId).roomHeaderChange = updatedHeader.takeUnless { it == RoomHeaderChange() }
            applyAreaSaveMigration(roomId, areaSavePlan)
            for ((id, changes) in doorUpdates) {
                val edits = project.getOrCreateRoom(id)
                val native = romParser.parseDoorList(requireNotNull(romParser.readRoomHeader(id)).doorOut)
                for (change in changes) {
                    val appended = edits.doorChanges.indexOfFirst { it.doorIndex == change.doorIndex && it.added }
                    if (appended >= 0) {
                        edits.doorChanges[appended] = change.copy(added = true)
                        continue
                    }
                    edits.doorChanges.removeAll { it.doorIndex == change.doorIndex }
                    val original = native[change.doorIndex]
                    if (change != DoorChange(change.doorIndex, original.destRoomPtr, original.bitflag, original.doorCapCode,
                            original.screenX, original.screenY, original.distFromDoor, original.entryCode)) edits.doorChanges.add(change)
                }
            }
            notifyProjectMutation(romParser)
            null
        }
        val repositioned = destinationX != movingRoom.mapX || destinationY != movingRoom.mapY
        val placementMessage = if (repositioned) {
            " and placed it at the nearest free map position ($destinationX, $destinationY)"
        } else ""
        val saveMessage = buildList {
            if (areaSavePlan.migratedSlotCount > 0) {
                add("migrated ${areaSavePlan.migratedSlotCount} AreaSave slot(s)")
            }
            if (areaSavePlan.reconstructedSlotCount > 0) {
                add("reconstructed ${areaSavePlan.reconstructedSlotCount} missing AreaSave slot(s)")
            }
        }.takeIf { it.isNotEmpty() }?.joinToString(prefix = ", ") ?: ""
        val message = "Moved ${baseRoom.name} to ${com.supermetroid.editor.rom.MinimapData.AREA_NAMES[targetArea]}$placementMessage; migrated map data$saveMessage and updated $updatedDoors door flag(s)."
        postStatus(message)
        return RoomAreaReassignmentResult(
            success = true,
            message = message,
            sourceArea = sourceArea,
            targetArea = targetArea,
            updatedDoorCount = updatedDoors,
            destinationMapX = destinationX,
            destinationMapY = destinationY,
        ).also { it.sourceHistory = sourceHistory }
    }

    private fun requireAreaMoveIdle() {
        require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
            pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) {
            "Finish the current tile stroke, selection or scope choice before moving or restoring a room."
        }
    }

    /** Read authored positions before hit testing or checking room/map ownership. This is inspection only. */
    internal fun refreshRoomMapHeaders(parser: RomParser) {
        val owned = project.rooms.values.filter { it.asmRoomPropertiesSourceVersion != 0 }
        if (owned.isEmpty()) return
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the authored room headers." }
        require(bridge.context.parser === parser) { "The room ROM changed; reopen its current ASM workspace." }
        bridge.properties.refreshAll()
        for (room in owned) require(bridge.properties.view(room.roomId).problem == null) {
            "Repair the authored header/state fields for ${room.roomId.toString(16)} before moving rooms on the map."
        }
    }

    internal fun applySourceRoomMapMove(buffer: RoomMoveBuffer, parser: RomParser, map: MinimapData,
                                      stations: MapStationData): com.supermetroid.editor.asm.AsmRoomAreaMoveHistory {
        require(asmNavigationEnabled) {
            "Enable the project ASM source workspace before moving source-managed rooms."
        }
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the ASM workspace." }
        require(bridge.context.parser === parser) { "The room ROM changed; wait for the current ASM link." }
        refreshRoomMapHeaders(parser)
        val room = applyHeaderChanges(requireNotNull(parser.readRoomHeader(buffer.roomId)))
        require(room.area == map.area && stations.area == map.area && room.mapX == buffer.origX && room.mapY == buffer.origY &&
            room.width == buffer.width && room.height == buffer.height) { "The room's map position or dimensions changed; cancel and start this move again." }
        val planned = project.copy(minimapEdits = project.minimapEdits.toMutableMap(), mapStationEdits = project.mapStationEdits.toMutableMap())
        persistMinimapData(parser, planned, map)
        persistMapStationData(parser, planned, stations)
        val plan = bridge.areaMoves.plan(buffer.roomId,
            RoomHeaderChange(area = room.area, mapX = buffer.currentX, mapY = buffer.currentY), emptyMap(), AreaSaveMigrationPlan(),
            planned.minimapEdits, planned.mapStationEdits, setOf(room.area), ::isEditorItemPlm, bridge.describePlm)
        return applySourceRoomMove(buffer.roomId, parser, plan, "Move room on map")
    }

    private fun applySourceRoomMove(roomId: Int, parser: RomParser, plan: com.supermetroid.editor.asm.AsmRoomAreaMovePlan,
                                    description: String = "Move room to another area"): com.supermetroid.editor.asm.AsmRoomAreaMoveHistory {
        val bridge = requireNotNull(asmPlmSourceBridge)
        val activeRoom = currentRoomId
        val operation = EditOperation(description)
        var recorded = false
        return bridge.areaMoves.apply(plan, beforeTransition = {
            requireAreaMoveIdle()
            require(asmPlmSourceBridge?.catalog?.parser === parser) { "The room ROM changed; reopen its current ASM workspace." }
        }, afterTransition = { undo ->
            bridge.properties.refreshAll(); bridge.doors.refreshAll()
            if (!hasManagedPlms() && currentRomParser === parser) {
                _workingPlms.clear(); _workingPlms.addAll(effectiveCurrentStatePlms(parser))
            }
            refreshLinkedPlms()
            currentRomParser?.takeIf { it === parser }?.readRoomHeader(currentRoomId)?.let { native ->
                currentArea = applyHeaderChanges(native).area
                refreshVanillaSaveIndices(parser)
                currentAreaSaveEntryCount = parser.saveEntryCount(currentArea)
                currentAreaRomSaveEntries = (0 until currentAreaSaveEntryCount.coerceAtMost(RomParser.SAVE_STATION_SLOT_COUNT))
                    .mapNotNull { index -> parser.readSaveEntry(currentArea, index)?.let { index to it } }.toMap()
                if (!hasManagedDoors()) doorEntries = effectiveDoorsForRoom(currentRoomId, parser)
            }
            if (currentRoomId == activeRoom && activeRoom == roomId) {
                if (!recorded) {
                    recordManagedRoomOperation(operation, plan.replacements.getValue(PLM_SOURCE_FILE).first, bridge)
                    recorded = true
                } else if (undoStack.any { it === operation } || redoStack.any { it === operation }) {
                    undoStack.removeAll { it === operation }; redoStack.removeAll { it === operation }
                    if (undo) redoStack.add(operation) else undoStack.add(operation)
                }
            }
            dirty = true; undoVersion++; editVersion++
        })
    }

    /**
     * Return a copy of [room] with any project header changes (width, height,
     * area, etc.) and the state-data tileset override applied.
     */
    fun applyHeaderChanges(room: com.supermetroid.editor.data.Room): com.supermetroid.editor.data.Room {
        val edits = project.rooms[project.roomKey(room.roomId)] ?: return room
        val hc = edits.effectiveHeaderChange
        val sd = selectedStateEdits(edits)?.effectiveStateDataChange
        val commonSd = edits.effectiveStateDataChange
        val tileset = sd?.tileset ?: commonSd?.tileset ?: room.tileset
        val bgScrolling = sd?.bgScrolling ?: commonSd?.bgScrolling ?: room.bgScrolling
        if (hc == null && tileset == room.tileset && bgScrolling == room.bgScrolling) return room
        return room.copy(
            width = hc?.width ?: room.width,
            height = hc?.height ?: room.height,
            area = hc?.area ?: room.area,
            mapX = hc?.mapX ?: room.mapX,
            mapY = hc?.mapY ?: room.mapY,
            index = hc?.index ?: room.index,
            upScroller = hc?.upScroller ?: room.upScroller,
            downScroller = hc?.downScroller ?: room.downScroller,
            creBitflag = hc?.creBitflag ?: room.creBitflag,
            tileset = tileset,
            bgScrolling = bgScrolling,
        )
    }

    // ─── State data editing (tileset, music, BG scrolling) ──────

    fun setStateDataChange(change: StateDataChange) {
        if (hasManagedRoomProperties()) {
            postStatus("Room properties use source. Edit the selected state's fields, or apply a theme for all sharing states.")
            return
        }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.stateDataChange = change
        change.bgScrolling?.let { currentBgScrolling = it }
        if (!canEditEmbeddedLayer2()) activeRoomLayer = RoomEditLayer.LAYER1
        dirty = true
        editVersion++
    }

    fun setRoomStateDataChange(stateId: String, change: StateDataChange?, romParser: RomParser) {
        if (hasManagedRoomProperties() || asmNavigationEnabled) {
            editSourceRoomProperties("Edit state metadata · ASM") { it.properties.editState(currentRoomId, stateId, change) }
            return
        }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val stateEdits = roomEdits.stateEditsForId(stateId)
            ?: error("Room state '$stateId' is not available for room 0x${currentRoomId.toString(16)}")
        stateEdits.stateDataChange = change
        val common = roomEdits.effectiveStateDataChange
        val state = stateEdits.baseSourceStateIndex()
            ?.let { romParser.parseRoomStatesWithData(currentRoomId).getOrNull(it) }
        currentBgScrolling = change?.bgScrolling ?: common?.bgScrolling ?: state?.bgScrolling ?: currentBgScrolling
        if (!canEditEmbeddedLayer2()) activeRoomLayer = RoomEditLayer.LAYER1
        dirty = true
        editVersion++
    }

    fun setRoomStateCondition(
        stateId: String,
        condition: ProjectRoomStateCondition,
        romParser: RomParser,
    ) {
        if (hasManagedSelectors() || usesRoomAsmAuthoring) {
            editSourceSelectors("Edit state condition · ASM") { it.selectors.editCondition(currentRoomId, stateId, condition) }
            return
        }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val stateEdits = roomEdits.stateEditsForId(stateId)
            ?: error("Room state '$stateId' is not available for room 0x${currentRoomId.toString(16)}")
        val source = stateEdits.sourceCondition ?: stateEdits.condition
        require(source.kind != com.supermetroid.editor.data.ProjectRoomStateConditionKind.DEFAULT) {
            "The mandatory default state condition cannot be changed"
        }
        if (stateEdits.sourceStateIndex == null || source.encodedSizeBytes() != condition.encodedSizeBytes()) {
            roomEdits.stateGraphChanged = true
        }
        stateEdits.condition = condition
        stateEdits.conditionChanged = stateEdits.sourceCondition?.let { condition != it } ?: true
        dirty = true
        editVersion++
    }

    /**
     * Add a conditional branch by cloning the selected state's effective
     * project deltas. Unedited source resources begin linked; copied local
     * deltas preserve the template's visible content and export privately.
     */
    fun addRoomState(
        templateStateId: String,
        condition: ProjectRoomStateCondition,
        romParser: RomParser,
    ): String {
        if (usesSourceStateLifecycle() || condition.flattened().any { it.sourceDoor != null })
            return addSourceRoomState(templateStateId, condition, romParser)
        require(condition.kind != com.supermetroid.editor.data.ProjectRoomStateConditionKind.DEFAULT) {
            "A room may contain only one mandatory default state"
        }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val template = roomEdits.stateEditsForId(templateStateId)
            ?: error("Template state '$templateStateId' is not available")
        val templateSource = template.baseSourceStateIndex()
            ?: error("Template state '$templateStateId' has no ROM source state")
        if (hasManagedInitialScrolls()) {
            val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the initial scroll source before cloning this state." }
            val view = bridge.initialScrolls.view(currentRoomId, template.id)
            require(view.problem == null) { view.problem ?: "Resolve the initial scroll draft before cloning its state." }
        }
        if (hasManagedFx()) {
            val view = requireNotNull(asmPlmSourceBridge) { "Wait for the FX source before cloning this state." }.fx.view(currentRoomId, template.id)
            require(view.problem == null) { view.problem ?: "Resolve the FX draft before cloning its state." }
        }
        if (hasManagedEnemies()) {
            val view = requireNotNull(asmPlmSourceBridge).enemies.view(currentRoomId, template.id)
            require(view.problem == null) { view.problem ?: "Resolve the enemy draft before cloning its state." }
        }
        if (hasManagedRoomProperties()) {
            val view = requireNotNull(asmPlmSourceBridge).properties.view(currentRoomId)
            require(view.problem == null) { view.problem ?: "Resolve the room-property draft before cloning its state." }
        }
        var ordinal = 1
        var id: String
        do {
            id = "state-new-$ordinal"
            ordinal++
        } while (roomEdits.states.any { it.id == id } || asmPlmSourceBridge?.hasStateSource(currentRoomId, id) == true ||
            asmPlmSourceBridge?.initialScrolls?.hasState(currentRoomId, id) == true || asmPlmSourceBridge?.fx?.hasState(currentRoomId, id) == true ||
            asmPlmSourceBridge?.enemies?.hasState(currentRoomId, id) == true || asmPlmSourceBridge?.properties?.hasState(currentRoomId, id) == true)

        val newState = RoomStateEdits(
            id = id,
            templateSourceStateIndex = templateSource,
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
            customScrollCommands = template.customScrollCommands
                .mapValuesTo(linkedMapOf()) { it.value.toMutableList() },
            libraryBackgroundEdits = template.libraryBackgroundEdits,
            libraryBackgroundPointer = template.libraryBackgroundPointer,
            reskinBackgroundPointer = template.reskinBackgroundPointer,
        )
        val templateIndex = roomEdits.states.indexOf(template)
        val defaultIndex = roomEdits.states.lastIndex
        val insertionIndex = if (templateIndex < defaultIndex) templateIndex + 1 else defaultIndex
        if (hasManagedPlms()) {
            val bridge = requireNotNull(asmPlmSourceBridge) { "ASM workspace is not ready." }
            bridge.cloneManagedState(currentRoomId, template.id, newState.id)
        }
        asmPlmSourceBridge?.initialScrolls?.cloneState(currentRoomId, template.id, newState.id)
        asmPlmSourceBridge?.fx?.cloneState(currentRoomId, template.id, newState.id)
        asmPlmSourceBridge?.enemies?.cloneState(currentRoomId, template.id, newState.id)
        asmPlmSourceBridge?.layouts?.cloneState(currentRoomId, template.id, newState.id)
        asmPlmSourceBridge?.properties?.cloneState(currentRoomId, template.id, newState.id)
        newState.asmStatePropertiesProjection = template.asmStatePropertiesProjection
        roomEdits.states.add(insertionIndex, newState)
        roomEdits.stateGraphChanged = true
        dirty = true
        editVersion++
        return id
    }

    /** Delete a conditional state and return the state that should remain selected. */
    fun deleteRoomState(stateId: String, romParser: RomParser): String {
        if (usesSourceStateLifecycle()) return changeSourceRoomStates("Delete room state", romParser) { bridge, _ ->
            var next = ""
            val selected = currentPlmStateId()
            val plan = bridge.stateLifecycle.plan(currentRoomId, romParser.readRoomHeader(currentRoomId)?.name ?: "Room") {
                val index = it.effectiveStates.indexOfFirst { state -> state.id == stateId }
                deleteRoomStateModel(it, stateId, romParser)
                next = selected?.takeIf { id -> it.states.any { state -> state.id == id } }
                    ?: (it.effectiveStates.getOrNull(index) ?: it.effectiveStates.last()).id
            }
            plan to next
        }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val oldLevel = roomEdits.states.firstOrNull { it.id == stateId }?.resources?.level
        val next = deleteRoomStateModel(roomEdits, stateId, romParser)
        if (oldLevel != null && roomEdits.states.none { it.resources.level == oldLevel }) {
            layouts.forget(currentRoomId, oldLevel)
        }
        dirty = true; editVersion++
        return next
    }

    /** Private staging helper: no GUI history, selection or live project mutation. */
    private fun deleteRoomStateModel(roomEdits: RoomEdits, stateId: String, romParser: RomParser): String =
        deleteRoomStateModelForAi(roomEdits, stateId, romParser, workingBlocksWide, workingBlocksTall)

    /** Stages the canonical state deletion against a detached room snapshot for the AI approval boundary. */
    internal fun deleteRoomStateModelForAi(
        roomEdits: RoomEdits,
        stateId: String,
        romParser: RomParser,
        blocksWide: Int,
        blocksTall: Int,
    ): String {
        require(blocksWide > 0 && blocksTall > 0) { "Room dimensions are unavailable." }
        val index = roomEdits.states.indexOfFirst { it.id == stateId }
        require(index >= 0) { "Room state '$stateId' is not available" }
        require(roomEdits.states[index].condition.kind !=
            com.supermetroid.editor.data.ProjectRoomStateConditionKind.DEFAULT
        ) { "The mandatory default state cannot be deleted" }
        val deleting = roomEdits.states[index]
        val linkedDependents = if (!deleting.levelResourceChanged) {
            roomEdits.states.filter { state ->
                state.id != deleting.id && state.resources.level == deleting.resources.level
            }
        } else {
            emptyList()
        }
        if (linkedDependents.isNotEmpty() && roomEdits.asmLayoutSourceVersion == 0) {
            // Keep a valid owner for the semantic resource. Normalize the shared
            // layout against the promoted state's own ROM source before the old
            // owner disappears from the authored graph.
            val promoted = linkedDependents.first()
            val sharedLayout = effectiveLevelDataForState(
                roomEdits = roomEdits,
                state = deleting,
                romParser = romParser,
                includeStateOperations = false,
            ) ?: error("Could not preserve the shared layout while deleting state '${deleting.id}'")
            val promotedBaseline = effectiveLevelDataForState(
                roomEdits = roomEdits,
                state = promoted,
                romParser = romParser,
                followLinkedResource = false,
                includeSharedOperations = false,
                includeStateOperations = false,
            ) ?: error("Could not prepare a replacement owner for layout '${deleting.resources.level}'")
            val edits = buildLevelDataDiff(
                oldData = promotedBaseline,
                newData = sharedLayout,
                blocksWide = blocksWide,
                blocksTall = blocksTall,
            )
            if (edits.isEmpty()) {
                roomEdits.levelResourceOperations.remove(deleting.resources.level)
            } else {
                roomEdits.levelResourceOperations[deleting.resources.level] = mutableListOf(
                    EditOperation("Preserve shared layout after deleting a state", edits)
                )
            }
            promoted.levelResourceChanged = false
        }
        roomEdits.states.removeAt(index)
        migrateLegacyRoomLayoutOperations(roomEdits)
        pruneUnusedLevelResources(roomEdits)
        roomEdits.stateGraphChanged = true
        val selected = roomEdits.states.getOrNull(index) ?: roomEdits.states.last()
        return selected.id
    }

    private fun usesSourceStateLifecycle(): Boolean = hasManagedDoors() || hasManagedSelectors() || hasManagedRoomProperties() || hasManagedLayouts() ||
        hasManagedPlms() || hasManagedInitialScrolls() || hasManagedFx() || hasManagedEnemies()

    private fun addSourceRoomState(templateId: String, condition: ProjectRoomStateCondition, parser: RomParser): String =
        changeSourceRoomStates("Add room state", parser) { bridge, room ->
            require(condition.kind != com.supermetroid.editor.data.ProjectRoomStateConditionKind.DEFAULT) { "A room may contain only one mandatory default state." }
            val id = bridge.stateLifecycle.nextId(room)
            val plan = bridge.stateLifecycle.plan(currentRoomId, parser.readRoomHeader(currentRoomId)?.name ?: "Room", templateId to id, condition) { staged ->
                val template = requireNotNull(staged.states.firstOrNull { it.id == templateId }) { "The template state is no longer available." }
                val state = template.copy(id = id, sourceStateIndex = null, sourceCondition = null,
                    templateSourceStateIndex = requireNotNull(template.baseSourceStateIndex()), condition = condition, conditionChanged = true,
                    operations = template.operations.toMutableList(), plmChanges = template.plmChanges.toMutableList(),
                    enemyChanges = template.enemyChanges.toMutableList(), scrollChanges = template.scrollChanges.toMutableList(),
                    doorFxChanges = template.doorFxChanges.toMutableMap(),
                    customScrollCommands = template.customScrollCommands.mapValuesTo(linkedMapOf()) { it.value.toMutableList() })
                val index = staged.states.indexOf(template)
                staged.states.add(if (index == staged.states.lastIndex) index else index + 1, state)
            }
            plan to id
        }

    /** The same compound source entry is undoable from any bank or the visual editor. */
    private fun changeSourceRoomStates(description: String, parser: RomParser,
        prepare: (AsmPlmSourceBridge, RoomEdits) -> Pair<com.supermetroid.editor.asm.AsmRoomStatePlan, String>): String {
        val roomId = currentRoomId
        val projectId = project.newRoomForPreviewId(roomId)?.id
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        require(matchesRoomSourceContext(bridge.catalog.parser) && currentRomParser === parser) { "The room ROM changed; reopen the room before changing states." }
        fun requireIdle() {
            require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
                pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) {
                "Finish the active stroke, selection or scope choice before changing states."
            }
        }
        requireIdle()
        val room = requireNotNull(project.rooms[project.roomKey(roomId)]) { "Load the room's state manifest before changing states." }
        require(room.states.isNotEmpty()) { "The source-owned room has no state manifest; repair its identity metadata before changing states." }
        val (plan, selectedAfter) = prepare(bridge, room)
        val selectedBefore = currentPlmStateId()
        val previousUndo = undoStack.toList()
        val previousManaged = java.util.IdentityHashMap(managedPlmUndo)
        val previousScopes = java.util.IdentityHashMap(itemScopeSnapshots)
        val operation = EditOperation(description)
        var sourceChange: AsmSourceTextChange? = null
        bridge.stateLifecycle.apply(plan, beforeTransition = { requireIdle() }, afterTransition = { undo ->
            val liveId = if (projectId == null) roomId else project.newRooms.singleOrNull { it.id == projectId }?.previewRoomId
            val viewParser = if (projectId == null) parser else currentRomParser
            if (currentRoomId == liveId && viewParser != null && (currentRomParser === parser || projectId != null && matchesRoomSourceContext(bridge.catalog.parser))) {
                val retainedRedo = if (sourceChange == null) emptyList() else redoStack.filter { it !== operation }
                val retainedManaged = java.util.IdentityHashMap(managedPlmUndo)
                val retainedScopes = java.util.IdentityHashMap(itemScopeSnapshots)
                loadRoom(currentRoomId, viewParser, requireNotNull(viewParser.readRoomHeader(currentRoomId)))
                val selected = if (undo) selectedBefore else selectedAfter
                if (selected != null && project.rooms[project.roomKey(currentRoomId)]?.states?.any { it.id == selected } == true) switchRoomState(selected, viewParser)
                undoStack.clear(); redoStack.clear(); managedPlmUndo.clear(); itemScopeSnapshots.clear()
                if (sourceChange == null) sourceChange = requireNotNull(bridge.sourceUndoHead())
                managedPlmUndo.putAll(previousManaged)
                managedPlmUndo.putAll(retainedManaged)
                managedPlmUndo[operation] = ManagedSourceUndo(PLM_SOURCE_FILE,
                    plan.replacements.getValue(PLM_SOURCE_FILE).first, plan.replacements.getValue(PLM_SOURCE_FILE).second, sourceChange)
                itemScopeSnapshots.putAll(previousScopes)
                itemScopeSnapshots.putAll(retainedScopes)
                undoStack.addAll(previousUndo)
                redoStack.addAll(retainedRedo)
                if (undo) redoStack.add(operation) else undoStack.add(operation)
            }
            dirty = true; undoVersion++; editVersion++
        })
        return selectedAfter
    }

    fun moveRoomState(stateId: String, direction: Int, romParser: RomParser): Boolean {
        require(direction == -1 || direction == 1) { "State move direction must be -1 or 1" }
        if (hasManagedSelectors() || usesRoomAsmAuthoring) {
            return editSourceSelectors("Reorder state selectors · ASM") { it.selectors.move(currentRoomId, stateId, direction) }
        }
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        roomEdits.ensureStateManifest(romParser)
        val index = roomEdits.states.indexOfFirst { it.id == stateId }
        if (index < 0) return false
        val state = roomEdits.states[index]
        if (state.condition.kind == com.supermetroid.editor.data.ProjectRoomStateConditionKind.DEFAULT) return false
        val target = index + direction
        if (target !in 0 until roomEdits.states.lastIndex) return false
        roomEdits.states[index] = roomEdits.states[target]
        roomEdits.states[target] = state
        roomEdits.stateGraphChanged = true
        dirty = true
        editVersion++
        return true
    }

    /** Flood fill: replace all connected tiles matching the one at (bx, by) with brush. */
    fun floodFill(bx: Int, by: Int): Boolean {
        if (!allowOrQueueLayoutEdit {
                beginStroke()
                floodFill(bx, by)
                endStroke()
            }
        ) return false
        val edits = previewFloodFill(bx, by)
        for (edit in edits) {
            if (edit.layer == TILE_EDIT_LAYER_2) {
                writeLayer2BlockWord(edit.blockX, edit.blockY, edit.newBlockWord)
            } else {
                writeBlockWord(edit.blockX, edit.blockY, edit.newBlockWord)
                writeBts(edit.blockX, edit.blockY, edit.newBts)
            }
        }
        pendingEdits.addAll(edits)
        return edits.isNotEmpty()
    }

    /** Read-only fill plan shared by the hover preview and the eventual click. */
    internal fun previewFloodFill(bx: Int, by: Int): List<TileEdit> {
        val b = brush ?: return emptyList()
        if (b.cols != 1 || b.rows != 1) return emptyList()
        if (bx !in 0 until workingBlocksWide || by !in 0 until workingBlocksTall) return emptyList()
        val layer2 = activeRoomLayer == RoomEditLayer.LAYER2
        if (layer2 && !canEditEmbeddedLayer2()) return emptyList()
        fun wordAt(x: Int, y: Int) = if (layer2) readLayer2BlockWord(x, y) else readBlockWord(x, y)
        val targetWord = wordAt(bx, by)
        val newWord = b.blockWordAt(0, 0) and if (layer2) 0x0FFF else 0xFFFF
        if (targetWord == newWord) return emptyList()
        val newBts = if (layer2) 0 else b.btsAt(0, 0)

        val edits = mutableListOf<TileEdit>()
        val visited = BooleanArray(workingBlocksWide * workingBlocksTall)
        val queue = ArrayDeque<Int>()
        fun enqueue(x: Int, y: Int) {
            if (x !in 0 until workingBlocksWide || y !in 0 until workingBlocksTall) return
            val index = y * workingBlocksWide + x
            if (!visited[index]) {
                visited[index] = true
                queue.add(index)
            }
        }
        enqueue(bx, by)
        while (queue.isNotEmpty()) {
            val index = queue.removeFirst()
            val cx = index % workingBlocksWide
            val cy = index / workingBlocksWide
            if (wordAt(cx, cy) != targetWord) continue
            edits.add(TileEdit(cx, cy, targetWord, newWord,
                oldBts = if (layer2) 0 else readBts(cx, cy), newBts = newBts,
                layer = if (layer2) TILE_EDIT_LAYER_2 else TILE_EDIT_LAYER_1))
            enqueue(cx - 1, cy)
            enqueue(cx + 1, cy)
            enqueue(cx, cy - 1)
            enqueue(cx, cy + 1)
        }
        return edits
    }

    fun endStroke(description: String? = null): Boolean {
        pendingPlmGeometry = null
        if (pendingEdits.isEmpty() && pendingPlmAdds.isEmpty() && pendingSourcePattern?.stamps.isNullOrEmpty()) {
            pendingSourcePattern = null
            return false
        }
        val layerLabel = if (pendingEdits.any { it.layer == TILE_EDIT_LAYER_2 }) "Layer 2 " else ""
        val desc = description ?: if (floatingSelection != null) {
            "${layerLabel}Place selection ${pendingEdits.size} tile(s)"
        } else {
            when (activeTool) {
                EditorTool.PAINT -> "${layerLabel}Paint ${pendingEdits.size} tile(s)"
                EditorTool.FILL -> "${layerLabel}Fill ${pendingEdits.size} tile(s)"
                EditorTool.ERASE -> "${layerLabel}Erase ${pendingEdits.size} tile(s)"
                EditorTool.SAMPLE -> "Sample"
                EditorTool.SELECT -> "Select"
            }
        }
        val operation = EditOperation(
            desc, pendingEdits.toList(),
            plmAdds = pendingPlmAdds.toList(),
            plmRemoves = pendingPlmRemoves.toList(),
            itemScope = pendingItemScope,
        )
        if (pendingSourcePattern?.stamps?.isNotEmpty() == true) return commitSourcePattern(operation)
        pendingSourcePattern = null
        val applied = pendingItemBefore?.let { recordPlmOperation(operation, it) } ?: pushEditOperation(operation)
        pendingEdits.clear()
        pendingPositions.clear()
        pendingPlmAdds.clear()
        pendingPlmRemoves.clear()
        pendingItemBefore = null
        pendingItemScope = null
        refreshLayoutSource()
        return applied
    }

    /** Source and layout history share a reversible boundary, not a second set of PLM deltas. */
    private fun commitSourcePattern(operation: EditOperation): Boolean {
        val stroke = requireNotNull(pendingSourcePattern)
        return runCatching {
            val bridge = requireNotNull(asmPlmSourceBridge)
            require(project === stroke.owner && currentRoomId == stroke.room.roomId &&
                currentPlmStateId() == stroke.stateId && currentStateEdits()?.resources?.level == stroke.levelId &&
                workingBlocksWide == stroke.width && workingBlocksTall == stroke.height) {
                "Room or layout changed during painting; try the stroke again."
            }
            val room = stroke.room
            val projected = effectiveLevelDataForState(room, requireNotNull(currentStateEdits()), requireNotNull(currentRomParser),
                prospectiveLayoutEdits = operation.edits)
            require(projected?.contentEquals(workingLevelData) == true) {
                "Older state-specific layout overrides conflict with this pattern. Reconcile the layout before stamping."
            }
            stroke.stamps.forEach { stamp ->
                validatePlmSharedGeometry(stamp.entry.id, stamp.entry.x, stamp.entry.y, stamp.allStates, geometryReference = null)
            }
            val layout = prepareSourceLayoutEdit(operation)
            val changed = bridge.applyStamps(room.roomId, stroke.stateId, stroke.before, stroke.stamps,
                beforeUndo = { require(room.asmPlmSourceVersion == 1); layout.undo() },
                beforeRedo = { require(room.asmPlmSourceVersion == 1); layout.redo() }, layoutEdits = operation.edits)
            // From here onward there are no fallible resource operations. Tiles are already previewed.
            if (changed) {
                layout.publish()
                recordManagedRoomOperation(operation, stroke.before, bridge)
            } else if (operation.edits.isNotEmpty()) pushEditOperation(operation)
            pendingSourcePattern = null
            pendingEdits.clear()
            pendingPositions.clear()
            pendingPlmAdds.clear()
            pendingPlmRemoves.clear()
            pendingItemBefore = null
            pendingItemScope = null
            refreshLinkedPlms()
            true
        }.getOrElse {
            rollbackSourcePattern()
            postStatus("Pattern blocked: ${it.message ?: "No changes applied."}")
            false
        }
    }

    private data class SourceLayoutEdit(val publish: () -> Unit, val undo: () -> Unit, val redo: () -> Unit)

    /** Shared reversible layout sidecar for source-owned patterns and generated-room transactions. */
    private fun prepareSourceLayoutEdit(operation: EditOperation): SourceLayoutEdit {
        val owner = project
        val room = project.getOrCreateRoom(currentRoomId)
        val levelId = requireNotNull(currentStateEdits()).resources.level
        val statesBefore = room.states.map { it.id to it.resources.level }
        val headerBefore = room.effectiveHeaderChange
        val previous = room.levelResourceOperations[levelId].orEmpty().toList()
        val next = if (operation.edits.isEmpty() || room.asmLayoutSourceVersion != 0) previous else previous + operation.tileOnly()
        fun applyModel(undo: Boolean, history: Boolean) {
            val target = if (undo) previous else next
            if (target.isEmpty()) room.levelResourceOperations.remove(levelId)
            else room.levelResourceOperations[levelId] = target.toMutableList()
            if (currentRoomId == room.roomId && currentStateEdits()?.resources?.level == levelId) {
                (if (undo) operation.edits.asReversed() else operation.edits).forEach { applyTileEdit(it, useNew = !undo) }
                if (history) {
                    val from = if (undo) undoStack else redoStack
                    val to = if (undo) redoStack else undoStack
                    val index = from.indexOfFirst { it === operation }
                    if (index >= 0) { from.removeAt(index); to.add(operation) }
                }
            }
            dirty = true; undoVersion++; editVersion++
        }
        fun transition(undo: Boolean) {
            require(project === owner && project.rooms[project.roomKey(room.roomId)] === room &&
                room.states.map { it.id to it.resources.level } == statesBefore && room.effectiveHeaderChange == headerBefore) {
                "Undo newer room/state changes before this source/layout edit."
            }
            require(room.levelResourceOperations[levelId].orEmpty() == if (undo) next else previous) {
                "Undo newer layout edits before this source/layout edit."
            }
            require(pendingEdits.isEmpty()) { "Finish the current tile stroke before undoing source." }
            applyModel(undo, history = true)
        }
        return SourceLayoutEdit({ applyModel(undo = false, history = false) }, { transition(true) }, { transition(false) })
    }

    private fun recordManagedRoomOperation(operation: EditOperation, before: String, bridge: AsmPlmSourceBridge, fileId: String = PLM_SOURCE_FILE) {
        val after = when (fileId) { FX_SOURCE_FILE -> bridge.fx.sourceText(); ENEMY_SOURCE_FILE -> bridge.enemies.sourceText(); else -> bridge.sourceText() }
        managedPlmUndo[operation] = ManagedSourceUndo(fileId, before, after, requireNotNull(bridge.sourceUndoHead(fileId)))
        undoStack.add(operation); redoStack.clear(); undoVersion++
        dirty = true; editVersion++
    }

    /**
     * Apply a batch of tile edits as a single undoable operation.
     * Used by the biome generator to replace a whole room in one step.
     */
    fun applyBulkEdits(description: String, edits: List<TileEdit>) {
        if (edits.isEmpty()) return
        if (!allowOrQueueLayoutEdit { applyBulkEdits(description, edits) }) return
        // Bulk commands edit the active whole layout resource. If that resource
        // is shared, every linked state receives the same layout change.
        for (e in edits) {
            applyTileEdit(e, useNew = true)
        }
        pushEditOperation(EditOperation(description, edits))
    }

    /**
     * Validate and repair learned proposals against the currently loaded room.
     * No editor state is changed; callers can safely render and rank the result
     * before the user chooses one candidate to apply.
     */
    fun prepareLearnedRoomProposals(
        proposals: List<LearnedRoomProposal>,
        romParser: RomParser?,
        keepLandingSiteShipClear: Boolean = true,
        tilesetProfile: TilesetProfile? = null,
    ): List<PreparedLearnedRoomCandidate> {
        val width = workingBlocksWide
        val height = workingBlocksTall
        require(currentRoomId != 0 && width > 0 && height > 0) { "Load a room first" }
        require(proposals.isNotEmpty()) { "Proposal file contains no candidates" }
        val size = width * height
        val originalWords = IntArray(size) { readBlockWord(it % width, it / width) }
        val originalBts = IntArray(size) { readBts(it % width, it / width) }
        val options = buildBiomeGenerationOptions(
            keepLandingSiteShipClear,
            romParser,
            originalWords,
            originalBts,
        )
        return proposals.map { proposal ->
            LearnedRoomProposalProcessor.prepare(
                proposal = proposal,
                expectedRoomId = currentRoomId,
                expectedTileset = currentTilesetId,
                originalWords = originalWords,
                originalBts = originalBts,
                width = width,
                height = height,
                options = options,
                tilesetProfile = tilesetProfile,
            )
        }.sortedWith(
            compareByDescending<PreparedLearnedRoomCandidate> { it.score }
                .thenBy { it.proposal.rank.takeIf { rank -> rank > 0 } ?: Int.MAX_VALUE }
                .thenBy { it.proposal.generator.seed }
        )
    }

    /**
     * Apply one reviewed learned candidate as a single undoable room edit.
     * The current layout may be the original preview base or another candidate
     * from the same still-open gallery, which makes visual A/B comparison safe.
     */
    fun applyLearnedRoomProposal(
        candidate: PreparedLearnedRoomCandidate,
        reviewedCandidates: List<PreparedLearnedRoomCandidate> = listOf(candidate),
    ): Int {
        val width = workingBlocksWide
        val height = workingBlocksTall
        require(currentRoomId == candidate.proposal.source.roomId) { "The loaded room changed; reload candidates" }
        require(currentTilesetId == candidate.proposal.tileset) { "The room tileset changed; reload candidates" }
        require(width == candidate.proposal.widthBlocks && height == candidate.proposal.heightBlocks) {
            "The room dimensions changed; reload candidates"
        }
        val size = width * height
        val currentWords = IntArray(size) { readBlockWord(it % width, it / width) }
        val currentBts = IntArray(size) { readBts(it % width, it / width) }
        val matchesPreviewBase = currentWords.contentEquals(candidate.baseWords) &&
            currentBts.contentEquals(candidate.baseBts)
        val matchesReviewedCandidate = reviewedCandidates.any { reviewed ->
            reviewed.proposal.source.roomId == candidate.proposal.source.roomId &&
                reviewed.proposal.tileset == candidate.proposal.tileset &&
                currentWords.contentEquals(reviewed.words) &&
                currentBts.contentEquals(reviewed.bts)
        }
        require(matchesPreviewBase || matchesReviewedCandidate) {
            "The room layout changed after preview and does not match a reviewed candidate; reload candidates"
        }

        val edits = ArrayList<TileEdit>()
        for (i in 0 until size) {
            if (candidate.words[i] != currentWords[i] || candidate.bts[i] != currentBts[i]) {
                edits.add(
                    TileEdit(
                        blockX = i % width,
                        blockY = i / width,
                        oldBlockWord = currentWords[i],
                        newBlockWord = candidate.words[i],
                        oldBts = currentBts[i],
                        newBts = candidate.bts[i],
                    )
                )
            }
        }
        val scrollEdits = buildGeneratedRoomScrollResetEdits()
        val scrollPlmRemoves = buildScrollPlmRemovals()
        val rank = candidate.proposal.rank.takeIf { it > 0 }?.let { " #$it" }.orEmpty()
        val applied = applyGeneratedRoomOperation(
            description = "Apply learned room$rank (seed ${candidate.proposal.generator.seed})",
            edits = edits,
            scrollEdits = scrollEdits,
            scrollPlmRemoves = scrollPlmRemoves,
        )
        return if (applied) edits.size else 0
    }

    data class BulkBiomeResult(
        val generatedRooms: Int,
        val skippedRooms: Int,
        val changedTiles: Int,
        val manualSkippedRooms: Int = 0,
    )

    /**
     * Run the biome generator on the working room and apply the result as one
     * undoable operation. Returns the number of tiles changed.
     */
    fun generateBiome(
        rules: BiomeRules,
        profile: TilesetProfile,
        seed: Long,
        keepLandingSiteShipClear: Boolean = true,
        romParser: RomParser? = null,
        theme: BiomeTheme? = null,
    ): Int {
        val w = workingBlocksWide
        val h = workingBlocksTall
        if (w <= 0 || h <= 0) return 0
        if (theme != null && (theme.tilesetId != null || theme.paletteEffectId != null || theme.fxType != null) &&
            !usesRoomAsmAuthoring && !hasManagedPlms() && !hasManagedInitialScrolls() && !hasManagedFx() && !hasManagedEnemies() && !hasManagedLayouts() && !hasManagedRoomProperties()) {
            val parser = romParser ?: currentRomParser
            if (parser == null) { postStatus("Theme blocked: load a ROM first."); return 0 }
            applyBiomeTheme(theme, parser)
        }

        val n = w * h
        val origWords = IntArray(n) { readBlockWord(it % w, it / w) }
        val origBts = IntArray(n) { readBts(it % w, it / w) }
        val stateContents = runCatching { biomeGenerationStateContents() }.getOrElse {
            postStatus("Generation blocked: ${it.message ?: "Review the room source before generating."}")
            return 0
        }
        val options = buildBiomeGenerationOptions(
            keepLandingSiteShipClear,
            romParser,
            origWords,
            origBts,
            stateContents,
        )
        val result = BiomeGenerator(rules, profile, seed, options).generate(w, h, origWords, origBts)

        val edits = ArrayList<TileEdit>()
        for (i in 0 until n) {
            if (result.words[i] != origWords[i] || result.bts[i] != origBts[i]) {
                edits.add(TileEdit(i % w, i / w, origWords[i], result.words[i], origBts[i], result.bts[i]))
            }
        }
        val scrollEdits = buildGeneratedRoomScrollResetEdits()
        val scrollPlmRemoves = buildScrollPlmRemovals()
        val applied = applyGeneratedRoomOperation(
            "Generate biome (${rules.style.displayName}, seed $seed)",
            edits,
            scrollEdits,
            scrollPlmRemoves,
            theme,
            validatePreparedInputs = { validateBiomeGenerationStateContents(stateContents) },
        )
        return if (applied) edits.size else 0
    }

    fun generateBiomeForAllRooms(
        rules: BiomeRules,
        theme: BiomeTheme,
        seed: Long,
        romParser: RomParser,
        omitSpecialRooms: Boolean = true,
    ): BulkBiomeResult {
        val repository = RoomRepository()
        val roomInfos = repository.getAllRooms()
        val headers = roomInfos
            .mapNotNull { info -> romParser.readRoomHeader(info.getRoomIdAsInt()) }
            .filter { it.levelDataPtr != 0 && it.width > 0 && it.height > 0 }
        val headersById = headers.associateBy { it.roomId }

        prepareBulkTheme(theme, romParser)
        var generated = 0
        var skipped = 0
        var manualSkipped = 0
        var changedTiles = 0

        for (roomInfo in roomInfos.sortedBy { it.getRoomIdAsInt() }) {
            val roomId = roomInfo.getRoomIdAsInt()
            val linkedPointers = project.asmWorkspace.plmSourceBindings.map { it.pointer }.toSet()
            if (romParser.findAllStateDataOffsets(roomId).any {
                    val pointer = romParser.readStateData(it)["plmSetPtr"]
                    pointer in linkedPointers || (pointer != null && asmPlmSourceBridge?.isLinked(pointer) == true)
                }) {
                skipped++
                continue
            }
            val roomKey = project.roomKey(roomId)
            val romRoom = headersById[roomId]
            if ((project.rooms[roomKey]?.asmPlmSourceVersion ?: 0) != 0 ||
                (project.rooms[roomKey]?.asmInitialScrollSourceVersion ?: 0) != 0 || (project.rooms[roomKey]?.asmFxSourceVersion ?: 0) != 0 ||
                (project.rooms[roomKey]?.asmEnemySourceVersion ?: 0) != 0 || (project.rooms[roomKey]?.asmLayoutSourceVersion ?: 0) != 0 || (project.rooms[roomKey]?.asmRoomPropertiesSourceVersion ?: 0) != 0 || (project.rooms[roomKey]?.asmStateSelectorsSourceVersion ?: 0) != 0 || (project.rooms[roomKey]?.asmDoorSourceVersion ?: 0) != 0) {
                skipped++
                manualSkipped++
                continue
            }
            if (romRoom == null) {
                skipped++
                continue
            }
            if (omitSpecialRooms && shouldSkipBulkBiomeRoom(roomInfo, romRoom)) {
                skipped++
                continue
            }
            if (hasManualBiomeBlockingEdits(project.rooms[roomKey])) {
                skipped++
                manualSkipped++
                continue
            }

            val stripped = stripGeneratedBiomeEdits(project.rooms[roomKey])
            val effectiveRoom = applyHeaderChanges(romRoom)
            val targetTileset = theme.tilesetId ?: project.rooms[roomKey]?.effectiveStateDataChange?.tileset ?: effectiveRoom.tileset
            val profile = TilesetProfileCache.getOrLearn(romParser, headers, targetTileset)
            val grids = buildEffectiveRoomGrids(romParser, romRoom, effectiveRoom)
            if (grids == null) {
                skipped++
                continue
            }
            val options = buildBiomeGenerationOptionsForRoom(
                roomId = roomId,
                width = grids.width,
                height = grids.height,
                originalWords = grids.words,
                originalBts = grids.bts,
                romParser = romParser,
            )
            val roomSeed = seed xor (roomId.toLong() * -7046029254386353131L)
            val generatedLevel = BiomeGenerator(rules, profile, roomSeed, options)
                .generate(grids.width, grids.height, grids.words, grids.bts)

            val edits = ArrayList<TileEdit>()
            for (i in generatedLevel.words.indices) {
                if (generatedLevel.words[i] != grids.words[i] || generatedLevel.bts[i] != grids.bts[i]) {
                    edits.add(
                        TileEdit(
                            i % grids.width,
                            i / grids.width,
                            grids.words[i],
                            generatedLevel.words[i],
                            grids.bts[i],
                            generatedLevel.bts[i],
                        )
                    )
                }
            }
            val scrollEdits = buildGeneratedRoomScrollResetEditsForRoom(romParser, roomId, romRoom, effectiveRoom)
            val scrollPlmRemoves = buildScrollPlmRemovalsForRoom(romParser, roomId)

            val roomEdits = project.getOrCreateRoom(roomId)
            val stateDataBefore = roomEdits.effectiveStateDataChange
            val fxBefore = roomEdits.fxChange
            applyBulkBiomeThemeToRoom(roomEdits, romRoom, effectiveRoom, theme)
            val stateDataAfter = roomEdits.effectiveStateDataChange
            val fxAfter = roomEdits.fxChange
            val hasGeneratedChanges = edits.isNotEmpty() ||
                scrollEdits.isNotEmpty() ||
                scrollPlmRemoves.isNotEmpty() ||
                stateDataBefore != stateDataAfter ||
                fxBefore != fxAfter ||
                stripped
            if (!hasGeneratedChanges) {
                if (!roomEdits.hasEdits) project.rooms.remove(project.roomKey(roomId))
                continue
            }
            recordGeneratedBiomeOperation(
                roomEdits,
                roomId,
                rules,
                seed,
                edits,
                scrollEdits,
                scrollPlmRemoves,
                stateDataBefore,
                stateDataAfter,
                fxBefore,
                fxAfter,
            )
            if (!roomEdits.hasEdits) project.rooms.remove(project.roomKey(roomId))
            generated++
            changedTiles += edits.size
        }

        val activeRoom = if (currentRoomId != 0) romParser.readRoomHeader(currentRoomId) else null
        if (activeRoom != null) loadRoom(currentRoomId, romParser, activeRoom)
        dirty = true
        editVersion++
        logHistory.log(
            "Generated biome for $generated rooms ($changedTiles tile edits), skipped $skipped rooms" +
                if (manualSkipped > 0) " ($manualSkipped with manual edits)" else ""
        )
        return BulkBiomeResult(generated, skipped, changedTiles, manualSkipped)
    }

    fun resetGeneratedBiomeRooms(romParser: RomParser): BulkBiomeResult {
        var resetRooms = 0
        var sourceSkipped = 0
        var removedTiles = 0
        val keys = project.rooms.keys.toList()
        for (key in keys) {
            val roomEdits = project.rooms[key] ?: continue
            val oldTileCount = (
                roomEdits.operations.asSequence() +
                    roomEdits.states.asSequence().flatMap { it.operations.asSequence() } +
                    roomEdits.levelResourceOperations.values.asSequence().flatMap { it.asSequence() }
                )
                .filter { isGeneratedBiomeOperation(it) }
                .sumOf { it.edits.size }
            if (roomEdits.asmPlmSourceVersion != 0 || roomEdits.asmInitialScrollSourceVersion != 0 ||
                roomEdits.asmFxSourceVersion != 0 || roomEdits.asmEnemySourceVersion != 0 || roomEdits.asmLayoutSourceVersion != 0 || roomEdits.asmRoomPropertiesSourceVersion != 0 || roomEdits.asmStateSelectorsSourceVersion != 0 || roomEdits.asmDoorSourceVersion != 0) {
                if (oldTileCount > 0) sourceSkipped++
                continue
            }
            if (!stripGeneratedBiomeEdits(roomEdits)) continue
            removedTiles += oldTileCount
            resetRooms++
            if (!roomEdits.hasEdits) project.rooms.remove(key)
        }
        val activeRoom = if (currentRoomId != 0) romParser.readRoomHeader(currentRoomId) else null
        if (activeRoom != null) loadRoom(currentRoomId, romParser, activeRoom)
        if (resetRooms > 0) {
            dirty = true
            editVersion++
        }
        logHistory.log("Reset generated biome edits in $resetRooms rooms ($removedTiles tile edits removed)")
        if (sourceSkipped > 0) postStatus("Skipped $sourceSkipped source-owned room(s). Use Undo in ASM to reverse their complete generated-room edits.")
        return BulkBiomeResult(resetRooms, sourceSkipped, removedTiles, manualSkippedRooms = sourceSkipped)
    }

    internal fun buildEffectiveRoomGrids(romParser: RomParser, romRoom: Room, effectiveRoom: Room): RoomGrids? {
        val data = runCatching { romParser.decompressLZ2(romRoom.levelDataPtr) }.getOrNull() ?: return null
        val effectiveData = if (effectiveRoom.width != romRoom.width || effectiveRoom.height != romRoom.height) {
            resizeLevelData(data, romRoom.width, romRoom.height, effectiveRoom.width, effectiveRoom.height)
        } else {
            data.copyOf()
        }
        val width = effectiveRoom.width * 16
        val height = effectiveRoom.height * 16
        val grid = LevelGrid.parse(effectiveData, width, height) ?: return null
        val words = IntArray(width * height)
        val bts = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                words[i] = grid.word(x, y)
                bts[i] = grid.bts(x, y)
            }
        }
        val roomEdits = project.rooms[project.roomKey(romRoom.roomId)]
        if (roomEdits != null) {
            val previewStateIndex = romParser.preferredPreviewStateIndex(romRoom.roomId)
            val previewState = roomEdits.stateEditsForSourceIndex(previewStateIndex)
            val effectiveOperations = roomEdits.operations +
                previewState?.let { roomEdits.levelResourceOperations[it.resources.level] }.orEmpty() +
                previewState?.operations.orEmpty()
            for (op in effectiveOperations) {
                for (edit in op.edits) {
                    if (edit.layer != TILE_EDIT_LAYER_1) continue
                    if (edit.blockX !in 0 until width || edit.blockY !in 0 until height) continue
                    val i = edit.blockY * width + edit.blockX
                    words[i] = edit.newBlockWord
                    bts[i] = edit.newBts
                }
            }
        }
        return RoomGrids(width, height, words, bts)
    }

    /** Effective level data for door picking/validation, including live unsaved edits. */
    internal fun effectiveRoomGridsForRoom(roomId: Int, romParser: RomParser): RoomGrids? {
        fun grids(data: ByteArray, width: Int, height: Int): RoomGrids? {
            val grid = LevelGrid.parse(data, width, height) ?: return null
            return RoomGrids(
                width = width,
                height = height,
                words = IntArray(width * height) { index -> grid.word(index % width, index / width) },
                bts = IntArray(width * height) { index -> grid.bts(index % width, index / width) },
            )
        }
        if (roomId == currentRoomId) workingLevelData?.let { return grids(it, workingBlocksWide, workingBlocksTall) }
        val romRoom = romParser.readRoomHeader(roomId) ?: return null
        val effective = applyHeaderChanges(romRoom)
        val edits = project.rooms[project.roomKey(roomId)]
        if (edits != null && edits.asmLayoutSourceVersion != 0) {
            val state = edits.stateEditsForSourceIndex(romParser.preferredPreviewStateIndex(roomId))
                ?: edits.states.lastOrNull() ?: return null
            val view = asmPlmSourceBridge?.layouts?.view(roomId, state.id) ?: return null
            if (view.problem != null) return null
            return grids(view.resource?.bytes() ?: return null, effective.width * 16, effective.height * 16)
        }
        return buildEffectiveRoomGrids(romParser, romRoom, effective)
    }

    internal fun effectiveDoorwayOpenings(
        roomId: Int,
        direction: Int,
        romParser: RomParser,
    ): List<DoorwayOpening> = effectiveRoomGridsForRoom(roomId, romParser)
        ?.let { doorwayOpenings(roomId, it, direction) }
        .orEmpty()

    internal fun deriveEffectiveDoorCapPosition(
        romParser: RomParser,
        roomId: Int,
        direction: Int,
        screenX: Int,
        screenY: Int,
    ): Int? = effectiveDoorwayOpenings(roomId, direction, romParser)
        .firstOrNull { it.screenX == screenX && it.screenY == screenY }
        ?.doorCapCode

    private fun recordGeneratedBiomeOperation(
        roomEdits: RoomEdits,
        roomId: Int,
        rules: BiomeRules,
        seed: Long,
        edits: List<TileEdit>,
        scrollEdits: List<ScrollChange>,
        scrollPlmRemoves: List<PlmChange>,
        stateDataBefore: StateDataChange?,
        stateDataAfter: StateDataChange?,
        fxBefore: FxChange?,
        fxAfter: FxChange?,
    ) {
        val op = EditOperation(
            "$GENERATED_BIOME_PREFIX ${rules.style.displayName}, seed $seed",
            edits,
            plmRemoves = scrollPlmRemoves,
            scrollEdits = scrollEdits,
            stateDataBefore = stateDataBefore,
            stateDataAfter = stateDataAfter,
            fxBefore = fxBefore,
            fxAfter = fxAfter,
        )
        if (
            edits.isNotEmpty() ||
            scrollEdits.isNotEmpty() ||
            scrollPlmRemoves.isNotEmpty() ||
            stateDataBefore != stateDataAfter ||
            fxBefore != fxAfter
        ) {
            roomEdits.operations.add(op)
        }
        for (sc in scrollEdits) {
            roomEdits.scrollChanges.removeAll { it.screenX == sc.screenX && it.screenY == sc.screenY }
            if (sc.newValue != sc.oldValue) roomEdits.scrollChanges.add(sc)
        }
        for (plm in scrollPlmRemoves) {
            roomEdits.plmChanges.removeAll {
                it.action == plm.action && it.plmId == plm.plmId && it.x == plm.x && it.y == plm.y && it.param == plm.param
            }
            roomEdits.plmChanges.add(plm)
        }
        _roomEditOrder[roomId] = ++_editCounter
    }

    private fun prepareBulkTheme(theme: BiomeTheme, romParser: RomParser) {
        val targetTileset = theme.tilesetId ?: return
        val effectId = theme.paletteEffectId ?: return
        val effect = PaletteEffects.findEffect(effectId) ?: return
        val colors = readTilesetPalette(targetTileset, romParser, includeOverride = false) ?: return
        effect.apply(colors)
        if (saveTilesetPaletteFromColors(targetTileset, colors)) {
            setPaletteEffect("tileset:$targetTileset", effect.id)
        }
    }

    private fun buildBiomeGenerationOptionsForRoom(
        roomId: Int,
        width: Int,
        height: Int,
        originalWords: IntArray,
        originalBts: IntArray,
        romParser: RomParser?,
    ): BiomeGenerationOptions {
        val preserveRects = ArrayList<BiomeGenerationRect>()
        val forceAirRects = ArrayList<BiomeGenerationRect>()
        val hardForceAirRects = ArrayList<BiomeGenerationRect>()
        if (roomId == 0x91F8) {
            addLandingSiteShipProtection(preserveRects, forceAirRects)
        }
        addElevatorProtectionForRoom(preserveRects, hardForceAirRects, romParser, roomId, width, height)
        val plms = effectivePlmsForBiomeRoom(roomId, romParser)
        val enemies = if (roomId == currentRoomId && workingLevelData != null) {
            _workingEnemies.toList()
        } else {
            romParser?.readRoomHeader(roomId)?.let { romParser.parseEnemyPopulation(it.enemySetPtr) }.orEmpty()
        }
        addImportantPlmProtection(preserveRects, hardForceAirRects, width, height, plms)
        preserveRects.addAll(buildDoorCapPreserveRectsForRoom(romParser, roomId, width, height, plms))
        return BiomeGenerationOptions(
            preserveRects = preserveRects,
            forceAirRects = forceAirRects,
            hardForceAirRects = hardForceAirRects,
            protectedCells = BiomeSafetyMask.protectNonPlainMetadata(
                width = width,
                height = height,
                originalWords = originalWords,
                originalBts = originalBts,
                plms = plms,
                enemies = enemies,
            ),
        )
    }

    private fun buildGeneratedRoomScrollResetEditsForRoom(
        romParser: RomParser,
        roomId: Int,
        romRoom: Room,
        effectiveRoom: Room,
    ): List<ScrollChange> {
        val roomWidthScreens = effectiveRoom.width
        val roomHeightScreens = effectiveRoom.height
        if (roomWidthScreens <= 0 || roomHeightScreens <= 0) return emptyList()
        val romScrolls = romParser.parseScrollData(romRoom.roomScrollsPtr, romRoom.width, romRoom.height)
        val original = if (effectiveRoom.width != romRoom.width || effectiveRoom.height != romRoom.height) {
            resizeScrollGrid(romScrolls, romRoom.width, romRoom.height, roomWidthScreens, roomHeightScreens)
        } else {
            romScrolls
        }
        val current = original.copyOf()
        project.rooms[project.roomKey(roomId)]?.scrollChanges.orEmpty().forEach { sc ->
            val idx = sc.screenY * roomWidthScreens + sc.screenX
            if (idx in current.indices) current[idx] = sc.newValue
        }
        val edits = ArrayList<ScrollChange>()
        for (screenY in 0 until roomHeightScreens) {
            for (screenX in 0 until roomWidthScreens) {
                val idx = screenY * roomWidthScreens + screenX
                val target = if (screenY == roomHeightScreens - 1) 0x02 else 0x01
                val old = current.getOrElse(idx) { original.getOrElse(idx) { 1 } }
                if (old != target) {
                    val originalValue = original.getOrElse(idx) { old }
                    edits.add(ScrollChange(screenX, screenY, originalValue, target))
                }
            }
        }
        return edits
    }

    private fun buildScrollPlmRemovalsForRoom(romParser: RomParser, roomId: Int): List<PlmChange> =
        effectivePlmsForBiomeRoom(roomId, romParser)
            .filter { RomParser.isScrollPlm(it.id) }
            .map { PlmChange("remove", it.id, it.x, it.y, it.param) }

    private fun effectivePlmsForBiomeRoom(roomId: Int, romParser: RomParser?): List<RomParser.PlmEntry> {
        romParser ?: return emptyList()
        if (roomId == currentRoomId && workingLevelData != null) return _workingPlms.toList()
        val plms = romParser.getAllPlmEntriesForRoom(roomId).toMutableList()
        val roomEdits = project.rooms[project.roomKey(roomId)] ?: return plms
        for (change in roomEdits.plmChanges) {
            when (change.action) {
                "add" -> plms.add(change.toRomPlmEntry())
                "remove" -> plms.removeAll { it.id == change.plmId && it.x == change.x && it.y == change.y && it.param == change.param }
            }
        }
        return plms
    }

    private data class BiomeGenerationStateContents(
        val plms: List<RomParser.PlmEntry>,
        val enemies: List<RomParser.EnemyEntry>,
    )

    /** Protect every branch using this layout, without merging its state-owned resources. */
    private fun biomeGenerationStateContents(): Map<String, BiomeGenerationStateContents> {
        if (project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE && !hasManagedPlms() && !hasManagedInitialScrolls()) {
            return mapOf("This state" to BiomeGenerationStateContents(_workingPlms.toList(), _workingEnemies.toList()))
        }
        val parser = requireNotNull(currentRomParser)
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val room = project.getOrCreateRoom(currentRoomId)
        val selected = requireNotNull(currentStateEdits())
        val lists = effectiveAuthoredStatePlms()
        require(lists.size == room.states.size) { "Room object state coverage is incomplete." }
        val objects = room.states.mapIndexed { index, state -> state.id to lists[index].second }.toMap()
        require(objects.getValue(selected.id) == _workingPlms) { "Room objects changed; wait for the source preview, then generate again." }
        val nativeStates = parser.parseRoomStatesWithData(currentRoomId)
        return room.states.filter { it.resources.level == selected.resources.level }.associate { state ->
            require(effectiveLevelDataForState(room, state, parser)?.contentEquals(workingLevelData) == true) {
                "States sharing this layout have different private geometry. Make the layout unique to this state before generating."
            }
            val actors = if (hasManagedEnemies()) {
                val view = bridge.enemies.view(currentRoomId, state.id)
                require(view.problem == null) { view.problem ?: "Invalid actor source." }
                requireNotNull(view.resource).population.entries
            } else {
                val native = requireNotNull(nativeStates.getOrNull(state.baseSourceStateIndex() ?: -1))
                com.supermetroid.editor.rom.applyEnemyChanges(parser.parseEnemyPopulation(native.enemySetPtr), room.enemyChanges + state.enemyChanges)
            }
            if (state.id == selected.id) require(actors == _workingEnemies) {
                "Actors changed; wait for the source preview, then generate again."
            }
            state.id to BiomeGenerationStateContents(objects.getValue(state.id).toList(), actors.toList())
        }
    }

    private fun validateBiomeGenerationStateContents(prepared: Map<String, BiomeGenerationStateContents>) {
        // Choosing Make unique may narrow the target set while the scope prompt is open.
        // Its already-generated maze is conservative; changed/new placements need a new run.
        require(biomeGenerationStateContents().all { (id, contents) -> prepared[id] == contents }) {
            "Room objects or actors changed since generation was prepared. Generate again."
        }
    }

    private fun buildBiomeGenerationOptions(
        keepLandingSiteShipClear: Boolean,
        romParser: RomParser?,
        originalWords: IntArray,
        originalBts: IntArray,
        stateContents: Map<String, BiomeGenerationStateContents> = biomeGenerationStateContents(),
    ): BiomeGenerationOptions {
        val plms = stateContents.values.flatMap { it.plms }.distinct()
        val enemies = stateContents.values.flatMap { it.enemies }.distinct()
        val preserveRects = ArrayList<BiomeGenerationRect>()
        val forceAirRects = ArrayList<BiomeGenerationRect>()
        val hardForceAirRects = ArrayList<BiomeGenerationRect>()
        if (keepLandingSiteShipClear && currentRoomId == 0x91F8) {
            addLandingSiteShipProtection(preserveRects, forceAirRects)
        }
        addElevatorProtectionForRoom(
            preserveRects,
            hardForceAirRects,
            romParser,
            currentRoomId,
            workingBlocksWide,
            workingBlocksTall,
        )
        addImportantPlmProtection(preserveRects, hardForceAirRects, workingBlocksWide, workingBlocksTall, plms)
        preserveRects.addAll(
            buildDoorCapPreserveRectsForRoom(
                romParser,
                currentRoomId,
                workingBlocksWide,
                workingBlocksTall,
                plms,
            )
        )
        return BiomeGenerationOptions(
            preserveRects = preserveRects,
            forceAirRects = forceAirRects,
            hardForceAirRects = hardForceAirRects,
            protectedCells = BiomeSafetyMask.protectNonPlainMetadata(
                width = workingBlocksWide,
                height = workingBlocksTall,
                originalWords = originalWords,
                originalBts = originalBts,
                plms = plms,
                enemies = enemies,
            ),
        )
    }

    private fun addImportantPlmProtection(
        preserveRects: MutableList<BiomeGenerationRect>,
        hardForceAirRects: MutableList<BiomeGenerationRect>,
        width: Int,
        height: Int,
        plms: List<RomParser.PlmEntry>,
    ) {
        if (width <= 0 || height <= 0) return
        fun addRect(list: MutableList<BiomeGenerationRect>, rect: BiomeGenerationRect) {
            if (rect.x1 >= 0 && rect.y1 >= 0 && rect.x0 < width && rect.y0 < height) {
                list.add(rect)
            }
        }
        for (plm in plms) {
            if (!isBiomeAnchorPlm(plm.id)) continue
            val x = plm.x
            val y = plm.y
            if (x !in 0 until width || y !in 0 until height) continue
            addRect(preserveRects, BiomeGenerationRect(x - 1, y - 1, x + 1, y + 1))
            addRect(hardForceAirRects, BiomeGenerationRect(x - 3, y - 4, x + 3, y + 2))
        }
    }

    private fun isBiomeAnchorPlm(plmId: Int): Boolean =
        !RomParser.isScrollPlm(plmId) &&
            !RomParser.isDoorCapPlm(plmId) &&
            (isEditorItemPlm(plmId) || RomParser.isStationPlm(plmId) || RomParser.isGatePlm(plmId) || ShotSwitch.isSwitch(plmId))

    private fun buildGeneratedRoomScrollResetEdits(): List<ScrollChange> {
        val roomWidthScreens = workingBlocksWide / 16
        val roomHeightScreens = workingBlocksTall / 16
        if (roomWidthScreens <= 0 || roomHeightScreens <= 0) return emptyList()
        val edits = ArrayList<ScrollChange>()
        for (screenY in 0 until roomHeightScreens) {
            for (screenX in 0 until roomWidthScreens) {
                val idx = screenY * roomWidthScreens + screenX
                if (idx !in _workingScrolls.indices) continue
                val target = if (screenY == roomHeightScreens - 1) 0x02 else 0x01
                val old = _workingScrolls[idx]
                if (old != target) edits.add(ScrollChange(screenX, screenY, old, target))
            }
        }
        return edits
    }

    private fun buildScrollPlmRemovals(): List<PlmChange> =
        _workingPlms
            .filter { RomParser.isScrollPlm(it.id) }
            .map { PlmChange("remove", it.id, it.x, it.y, it.param) }

    internal fun applyGeneratedRoomOperation(
        description: String,
        edits: List<TileEdit>,
        scrollEdits: List<ScrollChange>,
        scrollPlmRemoves: List<PlmChange>,
        theme: BiomeTheme? = null,
        validatePreparedInputs: (() -> Unit)? = null,
    ): Boolean {
        if (edits.isEmpty() && scrollEdits.isEmpty() && scrollPlmRemoves.isEmpty() &&
            !usesRoomAsmAuthoring && !hasManagedPlms() && !hasManagedInitialScrolls()) return false
        val roomId = currentRoomId
        val stateId = currentPlmStateId()
        if (!allowOrQueueLayoutEdit {
                if (currentRoomId == roomId && currentPlmStateId() == stateId) {
                    applyGeneratedRoomOperation(description, edits, scrollEdits, scrollPlmRemoves, theme, validatePreparedInputs)
                } else postStatus("Generation cancelled: the selected room/state changed.")
            }
        ) return false
        if (runCatching { validatePreparedInputs?.invoke() }.onFailure {
                postStatus("Generation blocked: ${it.message ?: "Room inputs changed. Generate again."}")
            }.isFailure) return false
        if (usesRoomAsmAuthoring || hasManagedPlms() || hasManagedInitialScrolls()) {
            return applySourceGeneratedRoomOperation(description, edits, scrollEdits, scrollPlmRemoves, theme)
        }
        if (scrollPlmRemoves.isNotEmpty() && blockLinkedPlmMutation()) return false
        // Generation edits the active whole layout resource. State-owned PLMs
        // and scroll metadata below remain separate even when tiles are shared.

        for (e in edits) {
            applyTileEdit(e, useNew = true)
        }

        val scrollChanges = currentScrollChanges()
        val plmChanges = currentPlmChanges()
        val roomWidthScreens = workingBlocksWide / 16
        for (sc in scrollEdits) {
            val idx = sc.screenY * roomWidthScreens + sc.screenX
            if (idx !in _workingScrolls.indices) continue
            _workingScrolls[idx] = sc.newValue
            scrollChanges.removeAll { it.screenX == sc.screenX && it.screenY == sc.screenY }
            val original = _originalScrolls.getOrElse(idx) { sc.oldValue }
            if (sc.newValue != original) {
                scrollChanges.add(ScrollChange(sc.screenX, sc.screenY, original, sc.newValue))
            }
        }
        if (scrollEdits.isNotEmpty()) scrollVersion++

        for (plm in scrollPlmRemoves) {
            _workingPlms.removeAll { it.id == plm.plmId && it.x == plm.x && it.y == plm.y && it.param == plm.param }
            plmChanges.add(plm)
        }

        pushEditOperation(
            EditOperation(
                description,
                edits,
                plmRemoves = scrollPlmRemoves,
                scrollEdits = scrollEdits,
            )
        )
        return true
    }

    private fun applySourceGeneratedRoomOperation(description: String, edits: List<TileEdit>,
                                                 scrollEdits: List<ScrollChange>, removals: List<PlmChange>, theme: BiomeTheme? = null): Boolean = runCatching {
        require(pendingEdits.isEmpty() && pendingSourcePattern == null) { "Finish the active tile stroke before generating." }
        val parser = requireNotNull(currentRomParser)
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        val room = project.getOrCreateRoom(currentRoomId)
        val selected = requireNotNull(currentStateEdits())
        val targets = room.states.filter { it.resources.level == selected.resources.level }
        require(edits.map { it.blockX to it.blockY }.distinct().size == edits.size && edits.all {
            it.layer == TILE_EDIT_LAYER_1 && it.blockX in 0 until workingBlocksWide && it.blockY in 0 until workingBlocksTall &&
                it.newBlockWord in 0..65535 && it.newBts in 0..255 && readBlockWord(it.blockX, it.blockY) == it.oldBlockWord && readBts(it.blockX, it.blockY) == it.oldBts
        }) { "The layout changed since generation was prepared. Generate again." }
        val width = workingBlocksWide / 16
        val height = workingBlocksTall / 16
        require(scrollEdits.all { it.screenX in 0 until width && it.screenY in 0 until height &&
            _workingScrolls.getOrNull(it.screenY * width + it.screenX) == it.oldValue &&
            it.newValue == if (it.screenY == height - 1) 2 else 1 }) { "The initial scroll grid changed since generation was prepared." }
        require(removals == buildScrollPlmRemovals()) { "Room objects changed since generation was prepared." }
        val lists = effectiveAuthoredStatePlms()
        require(lists.size == room.states.size) { "Room object state coverage is incomplete." }
        val objectsBefore = room.states.mapIndexed { index, state -> state.id to lists[index].second }.toMap()
        require(objectsBefore.getValue(selected.id) == _workingPlms) { "Room objects changed; wait for the source preview, then generate again." }
        biomeGenerationStateContents()
        val projected = effectiveLevelDataForState(room, selected, parser, prospectiveLayoutEdits = edits)
        val expected = requireNotNull(workingLevelData).copyOf()
        val layerBytes = (expected[0].toInt() and 255) or ((expected[1].toInt() and 255) shl 8)
        edits.forEach { edit ->
            val index = edit.blockY * workingBlocksWide + edit.blockX
            expected[2 + index * 2] = edit.newBlockWord.toByte()
            expected[3 + index * 2] = (edit.newBlockWord ushr 8).toByte()
            expected[2 + layerBytes + index] = edit.newBts.toByte()
        }
        require(projected?.contentEquals(expected) == true) { "Older state-specific overrides conflict with the generated layout. Make its layout independent first." }
        val plan = bridge.planGeneration(currentRoomId, parser.readRoomHeader(currentRoomId)?.name ?: "Room",
            targets.map { it.id }.toSet(), ::isEditorItemPlm, edits)
        require(plan.gridsBefore.getValue(selected.id) == _workingScrolls.toList()) { "Initial scrolls changed; wait for the source preview, then generate again." }
        if (theme != null && (theme.tilesetId != null || theme.paletteEffectId != null || theme.fxType != null)) {
            return@runCatching applySourceRoomTheme(theme, parser, targets.map { it.id }.toSet(), plan, edits, description)
        }
        val operation = EditOperation(description, edits)
        val layout = prepareSourceLayoutEdit(operation)
        fun preview(undo: Boolean) {
            if (currentRoomId != room.roomId) return
            val id = currentPlmStateId() ?: return
            _workingPlms.clear(); _workingPlms.addAll((if (undo) objectsBefore else plan.objectsAfter).getValue(id))
            _workingScrolls = (if (undo) plan.gridsBefore else plan.gridsAfter).getValue(id).toIntArray()
            scrollVersion++
        }
        val changed = bridge.applyGeneration(plan,
            beforeUndo = { layout.undo(); preview(true) }, beforeRedo = { layout.redo(); preview(false) })
        if (changed) {
            layout.publish()
            recordManagedRoomOperation(operation, plan.before, bridge)
        } else {
            edits.forEach { applyTileEdit(it, useNew = true) }
            if (edits.isNotEmpty()) pushEditOperation(operation)
        }
        preview(false)
        refreshLinkedPlms()
        val applied = changed || edits.isNotEmpty()
        if (applied) postStatus("Generated layout and camera data for ${targets.size} state(s).")
        applied
    }.getOrElse { postStatus("Generation blocked: ${it.message ?: "No changes applied."}"); false }

    fun resetCurrentRoomToOriginal(romParser: RomParser): Boolean {
        if (usesRoomAsmAuthoring || hasManagedDoors() || hasManagedSelectors() || hasManagedPlms() || hasManagedInitialScrolls() || hasManagedFx() || hasManagedEnemies() || hasManagedLayouts() || hasManagedRoomProperties())
            return resetSourceRoom(romParser)
        val roomId = currentRoomId
        if (roomId == 0) return false
        val room = romParser.readRoomHeader(roomId) ?: return false
        val roomKey = project.roomKey(roomId)
        val removedEdits = project.rooms.remove(roomKey) != null

        romTilesetId = room.tileset
        currentTilesetId = room.tileset
        currentStateIndex = -1
        currentStateId = null

        val tg = TileGraphics(romParser)
        tileGraphics = if (tg.loadTileset(currentTilesetId)) {
            applyCustomGfxToTileGraphics(tg, currentTilesetId)
            tg
        } else {
            null
        }

        val levelData = romParser.decompressLZ2(room.levelDataPtr)
        originalLevelData = levelData.copyOf()
        workingLevelData = levelData.copyOf()
        workingBlocksWide = room.width * 16
        workingBlocksTall = room.height * 16

        _originalScrolls = romParser.parseScrollData(room.roomScrollsPtr, room.width, room.height)
        _workingScrolls = _originalScrolls.copyOf()

        _workingPlms.clear()
        val plms = romParser.getAllPlmEntriesForRoom(roomId)
        _workingPlms.addAll(plms)
        originalPlmCount = plms.size

        doorEntries = romParser.parseDoorList(room.doorOut)

        _workingEnemies.clear()
        _workingEnemies.addAll(romParser.parseEnemyPopulation(room.enemySetPtr))

        mapSelStart = null
        mapSelEnd = null
        floatingSelection = null
        pendingEdits.clear()
        pendingPositions.clear()
        pendingPlmAdds.clear()
        pendingPlmRemoves.clear()
        undoStack.clear()
        managedPlmUndo.clear()
        redoStack.clear()

        undoVersion++
        scrollVersion++
        _editVersionState.value++
        _roomEditOrder.remove(roomId)
        if (removedEdits) dirty = true
        logHistory.log("Reset room 0x$roomKey to original ROM state")
        return true
    }

    /** An open map can preflight pending gestures and join a structural source transaction's history. */
    internal var prepareSourceMapTransaction: ((RomParser) -> ((com.supermetroid.editor.asm.AsmRoomAreaMoveHistory) -> Unit))? = null

    /** Reset this room and its relocation dependencies, never global assets or unrelated edits. */
    private fun resetSourceRoom(parser: RomParser): Boolean = runCatching {
        val roomId = currentRoomId
        val native = requireNotNull(parser.readRoomHeader(roomId)) { "Load an existing room before resetting." }
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        require(bridge.context.parser === parser) { "The room ROM changed; wait for the source workspace." }
        fun requireIdle() {
            require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
                pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) {
                "Finish the active tile stroke, selection or scope choice before resetting or restoring the room."
            }
        }
        requireIdle()
        refreshRoomMapHeaders(parser)
        bridge.doors.refreshAll()
        val room = project.rooms[project.roomKey(roomId)]
        if (room == null || !room.hasEdits) {
            postStatus("No room-editor changes to reset. Handwritten ASM is unchanged.")
            return@runCatching true
        }
        val incoming = resizeIncomingDoors(roomId, parser).filter { it.first != roomId }
        val oldWidth = room.effectiveHeaderChange?.width ?: native.width
        val oldHeight = room.effectiveHeaderChange?.height ?: native.height
        require(incoming.none { (_, door) ->
            door.screenX in 0 until oldWidth && door.screenY in 0 until oldHeight &&
                (door.screenX >= native.width || door.screenY >= native.height)
        }) { "An incoming door leads to a screen removed by reset. Move its destination before resetting." }
        val plan = bridge.planReset(roomId) ?: run {
            postStatus("Room is already reset. Required connection flags for moved neighbors are unchanged.")
            return@runCatching true
        }
        val recordMapTransaction = prepareSourceMapTransaction?.invoke(parser)
        val selectedBefore = currentPlmStateId()
        val previousUndo = undoStack.toList()
        val previousManaged = java.util.IdentityHashMap(managedPlmUndo)
        val previousItemScopes = java.util.IdentityHashMap(itemScopeSnapshots)
        val operation = EditOperation("Reset room to original")
        var sourceChange: AsmSourceTextChange? = null
        val history = bridge.applyReset(plan, beforeTransition = {
            requireIdle()
            require(asmPlmSourceBridge === bridge && currentRomParser === parser) {
                "The room ROM or ASM link changed; reopen the current workspace before restoring this reset."
            }
            fun geometry(doors: List<Pair<Int, DoorChange>>) = doors.map { (id, door) -> id to door.copy(bitflag = door.bitflag and 0x40.inv()) }
            require(geometry(resizeIncomingDoors(roomId, parser).filter { it.first != roomId }) == geometry(incoming)) {
                "Incoming doors changed; undo newer door edits before restoring this reset."
            }
        }, afterTransition = { undo ->
            bridge.properties.refreshAll(); bridge.doors.refreshAll()
            if (currentRoomId == roomId) {
                // Source and ownership are already committed, so all four lenses see one state.
                loadRoom(roomId, parser, native)
                if (undo && selectedBefore != null && plan.room.states.any { it.id == selectedBefore })
                    switchRoomState(selectedBefore, parser)
                // Reload replays persisted operations into GUI history; replace that projection
                // with the exact session history, including its source transaction identities.
                undoStack.clear(); redoStack.clear(); managedPlmUndo.clear(); itemScopeSnapshots.clear()
                if (sourceChange == null) sourceChange = requireNotNull(bridge.sourceUndoHead())
                managedPlmUndo.putAll(previousManaged)
                managedPlmUndo[operation] = ManagedSourceUndo(PLM_SOURCE_FILE,
                    plan.replacements.getValue(PLM_SOURCE_FILE).first,
                    plan.replacements.getValue(PLM_SOURCE_FILE).second, sourceChange)
                itemScopeSnapshots.putAll(previousItemScopes)
                if (undo) { undoStack.addAll(previousUndo); redoStack.add(operation) }
                else undoStack.add(operation)
            }
            dirty = true; undoVersion++; editVersion++
        })
        recordMapTransaction?.invoke(history)
        _roomEditOrder.remove(roomId)
        val dependencies = if (plan.relocation != null) " Map, save and connection dependencies were restored together." else ""
        val neighbors = if (plan.restored.asmDoorSourceVersion != 0) " Required area flags remain for moved neighbors." else ""
        postStatus("Reset room to original ROM state.$dependencies$neighbors Undo restores its authored source and edits.")
        true
    }.getOrElse { postStatus("Reset blocked: ${it.message ?: "No changes applied."}"); false }

    /**
     * Apply a [BiomeTheme] to the loaded room: switch its tileset (persisted
     * as a state-data change for ROM export), install the theme's palette
     * recolor as a tileset palette override, and set liquid/atmosphere FX.
     * Reloads the room's TileGraphics so the canvas shows the new look
     * immediately. For generation, pass the theme to [generateBiome] so source,
     * geometry and visual metadata are committed in one transaction.
     */
    fun applyBiomeTheme(theme: BiomeTheme, romParser: RomParser): Boolean {
        if (theme.tilesetId == null && theme.paletteEffectId == null && theme.fxType == null) return false
        if (usesRoomAsmAuthoring || hasManagedPlms() || hasManagedInitialScrolls() || hasManagedFx() || hasManagedEnemies() || hasManagedLayouts() || hasManagedRoomProperties()) {
            return applySourceRoomTheme(theme, romParser)
        }
        val targetTileset = theme.tilesetId ?: currentTilesetId
        val roomEdits = project.getOrCreateRoom(currentRoomId)
        val stateEdits = currentStateEdits()

        // Recolor from the vanilla palette so re-applying a theme is stable.
        val effectId = theme.paletteEffectId
        if (effectId != null) {
            val effect = PaletteEffects.findEffect(effectId)
            val colors = readTilesetPalette(targetTileset, romParser, includeOverride = false)
            if (effect != null && colors != null) {
                effect.apply(colors)
                if (saveTilesetPaletteFromColors(targetTileset, colors)) {
                    setPaletteEffect("tileset:$targetTileset", effect.id)
                }
            }
        }

        if (theme.tilesetId != null) {
            val existing = stateEdits?.effectiveStateDataChange ?: roomEdits.effectiveStateDataChange ?: StateDataChange()
            val change = existing.copy(tileset = targetTileset.takeIf { it != romTilesetId })
            if (stateEdits != null) {
                stateEdits.stateDataChange = change.takeIf { it != StateDataChange() }
            } else {
                roomEdits.stateDataChange = change.takeIf { it != StateDataChange() }
            }
            currentTilesetId = targetTileset
        }
        val tg = TileGraphics(romParser)
        if (tg.loadTileset(currentTilesetId)) {
            applyCustomGfxToTileGraphics(tg, currentTilesetId)
            tileGraphics = tg
        }

        if (theme.fxType != null) {
            val existing = stateEdits?.fxChange ?: roomEdits.fxChange ?: FxChange()
            val change = if (theme.isLiquid) {
                val heightPx = workingBlocksTall * 16
                val surface = (heightPx * theme.liquidFraction).toInt()
                    .coerceIn(0x20, maxOf(0x20, heightPx - 0x20))
                existing.copy(
                    fxType = theme.fxType,
                    liquidSurfaceStart = surface, liquidSurfaceNew = surface,
                    liquidSpeed = 0, liquidDelay = 0,
                    fxBitA = 0x02, fxBitB = 0x02, fxBitC = 0,
                )
            } else {
                existing.copy(fxType = theme.fxType, liquidSurfaceStart = 0xFFFF, liquidSurfaceNew = 0xFFFF)
            }
            if (stateEdits != null) stateEdits.fxChange = change else roomEdits.fxChange = change
        }

        dirty = true
        editVersion++
        return true
    }

    /** Theme values and optional generated geometry cross one source/model history boundary. */
    private fun applySourceRoomTheme(
        theme: BiomeTheme,
        parser: RomParser,
        targets: Set<String>? = null,
        generation: com.supermetroid.editor.asm.AsmRoomGenerationPlan? = null,
        edits: List<TileEdit> = emptyList(),
        description: String = "Apply theme (${theme.displayName})",
    ): Boolean = runCatching {
        val bridge = requireNotNull(asmPlmSourceBridge) { "Wait for the project ASM workspace." }
        require(bridge.context.parser === parser) { "The room ROM changed; wait for the source workspace." }
        fun requireIdle() {
            require(pendingEdits.isEmpty() && pendingSourcePattern == null && floatingSelection == null &&
                pendingPlmAdds.isEmpty() && pendingPlmRemoves.isEmpty() && pendingLayoutEditScope == null) {
                "Finish the active tile stroke, selection or scope choice before applying or restoring a theme."
            }
        }
        requireIdle()
        val selected = requireNotNull(currentStateEdits()) { "Select an existing room state." }
        val roomId = currentRoomId
        val native = requireNotNull(parser.readRoomHeader(roomId))
        val targetTileset = theme.tilesetId ?: currentTilesetId
        require(targetTileset in 0..28) { "Unsupported theme tileset." }
        val paletteKey = targetTileset.toString()
        val effectKey = "tileset:$targetTileset"
        val paletteBefore = project.customGfx.palettes[paletteKey]
        val effectBefore = project.customGfx.paletteEffects[effectKey]
        var paletteAfter = paletteBefore
        var effectAfter = effectBefore
        var paletteSourceBefore: AsmTilesetPaletteAccess.Editable? = null
        var paletteSourceAfter: ByteArray? = null
        val paletteEffectId = theme.paletteEffectId
        if (paletteEffectId != null) {
            val effect = requireNotNull(PaletteEffects.findEffect(paletteEffectId)) { "Unknown theme palette effect." }
            val access = requireNotNull(asmTilesetPaletteAccess(targetTileset)) {
                "The theme palette requires an initialized Project ASM data workspace."
            }
            require(access is AsmTilesetPaletteAccess.Editable) {
                (access as AsmTilesetPaletteAccess.AsmOnly).reason
            }
            val conflictingAliases = access.affectedTilesetIds.filter { alias ->
                alias != targetTileset && project.customGfx.palettes.containsKey(alias.toString())
            }
            require(conflictingAliases.isEmpty()) {
                "${access.assetPath} is shared with tileset(s) ${conflictingAliases.joinToString()} that still " +
                    "have project palette overrides. Reset or migrate those first."
            }
            val colors = requireNotNull(readTilesetPalette(targetTileset, parser, includeOverride = false)) { "The theme's native palette is unavailable." }
            effect.apply(colors)
            val bytes = ByteArray(256)
            for (i in colors.indices) { bytes[i * 2] = colors[i].toByte(); bytes[i * 2 + 1] = (colors[i] ushr 8).toByte() }
            paletteSourceBefore = access
            paletteSourceAfter = asmTilesetPaletteBridge.encode(access, bytes)
            paletteAfter = null
            effectAfter = paletteEffectId
        }
        val change = theme.fxType?.let { type ->
            require(!theme.isLiquid || theme.liquidFraction.isFinite() && theme.liquidFraction in 0.0..1.0) { "Invalid theme liquid height." }
            if (theme.isLiquid) {
                val heightPx = workingBlocksTall * 16
                val surface = (heightPx * theme.liquidFraction).toInt().coerceIn(0x20, maxOf(0x20, heightPx - 0x20))
                FxChange(fxType = type, liquidSurfaceStart = surface, liquidSurfaceNew = surface, liquidSpeed = 0, liquidDelay = 0,
                    fxBitA = 2, fxBitB = 2, fxBitC = 0)
            } else FxChange(fxType = type, liquidSurfaceStart = 0xFFFF, liquidSurfaceNew = 0xFFFF)
        }
        val plan = bridge.planTheme(roomId, native.name, targets ?: setOf(selected.id), theme.tilesetId, change, generation)
        if (edits.isEmpty() && plan.beforeModel == plan.afterModel && plan.replacements.values.all { it.first == it.second } &&
            paletteBefore == paletteAfter && effectBefore == effectAfter &&
            (paletteSourceBefore == null || paletteSourceBefore.sourceBytes.contentEquals(paletteSourceAfter))) {
            postStatus("${theme.displayName} already matches the room.")
            return@runCatching false
        }
        val operation = EditOperation(description, edits)
        if (edits.isNotEmpty() && plan.afterModel.asmLayoutSourceVersion == 0) {
            val level = selected.resources.level
            plan.afterModel.levelResourceOperations.getOrPut(level, ::mutableListOf).add(operation.tileOnly())
        }
        val previousUndo = undoStack.toList()
        val previousManaged = java.util.IdentityHashMap(managedPlmUndo)
        val previousItemScopes = java.util.IdentityHashMap(itemScopeSnapshots)
        var changeHead: AsmSourceTextChange? = null
        var applied = false
        bridge.applyTheme(plan, beforeTransition = {
            requireIdle()
            paletteSourceBefore?.let { before ->
                refreshAsmTilesetPaletteAccesses()
                val expected = if (applied) requireNotNull(paletteSourceAfter) else before.sourceBytes
                val current = asmTilesetPaletteAccess(targetTileset)
                require(current is AsmTilesetPaletteAccess.Editable && current.assetPath == before.assetPath &&
                    current.sourceBytes.contentEquals(expected)) {
                    "The shared tileset palette source changed; restore the newer palette edit before undoing this theme."
                }
            }
            require(project.customGfx.palettes[paletteKey] == (if (applied) paletteAfter else paletteBefore) &&
                project.customGfx.paletteEffects[effectKey] == (if (applied) effectAfter else effectBefore)) {
                "The shared tileset palette changed; restore the newer palette edit before undoing this theme."
            }
        }, applySidecar = { undo ->
            paletteSourceBefore?.let { before ->
                val after = requireNotNull(paletteSourceAfter)
                asmTilesetPaletteBridge.replaceSourceBytes(
                    projectFilePath = projectFilePath,
                    tilesetId = targetTileset,
                    sourceBytes = if (undo) before.sourceBytes else after,
                    expectedSourceBytes = if (undo) after else before.sourceBytes,
                )
                refreshAsmTilesetPaletteAccesses()
            }
            val palette = if (undo) paletteBefore else paletteAfter
            val effect = if (undo) effectBefore else effectAfter
            if (palette == null) project.customGfx.palettes.remove(paletteKey) else project.customGfx.palettes[paletteKey] = palette
            if (effect == null) project.customGfx.paletteEffects.remove(effectKey) else project.customGfx.paletteEffects[effectKey] = effect
            applied = !undo
        }, afterTransition = { undo ->
            if (currentRoomId == roomId) {
                val active = currentPlmStateId() ?: selected.id
                loadRoom(roomId, parser, native)
                switchRoomState(active, parser)
                undoStack.clear(); redoStack.clear(); managedPlmUndo.clear(); itemScopeSnapshots.clear()
                if (changeHead == null) changeHead = requireNotNull(bridge.sourceUndoHead())
                managedPlmUndo.putAll(previousManaged)
                managedPlmUndo[operation] = ManagedSourceUndo(PLM_SOURCE_FILE,
                    plan.replacements.getValue(PLM_SOURCE_FILE).first,
                    plan.replacements.getValue(PLM_SOURCE_FILE).second, changeHead)
                itemScopeSnapshots.putAll(previousItemScopes)
                undoStack.addAll(previousUndo)
                if (undo) redoStack.add(operation) else undoStack.add(operation)
            } else if (currentTilesetId == targetTileset) reloadCurrentRoomTileGraphics(parser)
            if (editorTilesetId == targetTileset) loadEditorTileset(targetTileset, parser)
            paletteVersion++; dirty = true; undoVersion++; editVersion++
        })
        postStatus("Applied ${theme.displayName}${if (generation != null) " with generated layout and camera data" else ""}." +
            if (theme.paletteEffectId != null) " The palette is shared by rooms using tileset $targetTileset." else "")
        true
    }.getOrElse { postStatus("Theme blocked: ${it.message ?: "No changes applied."}"); false }

    private fun pushEditOperation(op: EditOperation, itemUndo: ItemScopeUndo? = null): Boolean {
        if (hasManagedLayouts() && op.edits.isNotEmpty()) {
            return runCatching {
                require(!op.hasNonLayoutChanges()) { "This combined operation needs one source-aware transaction." }
                val bridge = requireNotNull(asmPlmSourceBridge)
                val before = bridge.sourceText()
                val roomId = currentRoomId
                val level = requireNotNull(currentStateEdits()).resources.level
                fun preview(undo: Boolean) {
                    require(pendingEdits.isEmpty()) { "Finish the current tile stroke before undoing source." }
                    if (currentRoomId == roomId && currentStateEdits()?.resources?.level == level) {
                        (if (undo) op.edits.asReversed() else op.edits).forEach { applyTileEdit(it, useNew = !undo) }
                    }
                    dirty = true; undoVersion++; editVersion++
                }
                if (bridge.layouts.edit(currentRoomId, requireNotNull(currentPlmStateId()), op.edits, { preview(true) }, { preview(false) }))
                    recordManagedRoomOperation(op, before, bridge)
                true
            }.getOrElse {
                op.edits.asReversed().forEach { edit -> applyTileEdit(edit, useNew = false) }
                if (pendingEdits.isEmpty()) refreshLayoutSource()
                postStatus("Layout edit blocked: ${it.message}")
                false
            }
        }
        val recorded = op.copy(historyOrder = ++roomHistoryOrder)
        undoStack.add(recorded)
        if (itemUndo != null) itemScopeSnapshots[recorded] = itemUndo
        redoStack.clear()
        undoVersion++
        recordOperationForCurrentScope(recorded)
        dirty = true
        editVersion++
        return true
    }

    // ─── Undo / Redo ────────────────────────────────────────────

    private fun restoreNativeSpriteSourceHistory(operation: EditOperation, undo: Boolean): Boolean {
        val history = nativeSpriteSourceUndo[operation] ?: return false
        if (history.projectFilePath != projectFilePath) {
            postStatus("Source Undo/Redo blocked: the project changed.")
            return false
        }
        val sourceFileId = when (history) {
            is NativeSpriteSourceUndo.Pixels -> if (undo) history.after.sourceFileId else history.before.sourceFileId
            is NativeSpriteSourceUndo.Palette -> if (undo) history.after.sourceFileId else history.before.sourceFileId
            is NativeSpriteSourceUndo.CinematicMap -> if (undo) history.after.sourceFileId else history.before.sourceFileId
            is NativeSpriteSourceUndo.Text -> if (undo) history.after.sourceFileId else history.before.sourceFileId
            is NativeSpriteSourceUndo.TypewriterText -> if (undo) history.after.sourceFileId else history.before.sourceFileId
            is NativeSpriteSourceUndo.IntroStoryText -> if (undo) history.after.sourceFileId else history.before.sourceFileId
        }
        if (asmSourceWorkspace?.hasUnsavedSourceChanges(sourceFileId) == true) {
            postStatus("Source Undo/Redo blocked: save or discard the newer ASM draft first.")
            return false
        }
        return runCatching {
            when (history) {
                is NativeSpriteSourceUndo.Pixels -> {
                    val target = if (undo) history.before else history.after
                    val expected = if (undo) history.after else history.before
                    asmNativeSpriteAssetBridge.applySnapshot(projectFilePath, target, expected)
                    if (target.managedAssetId != expected.managedAssetId) {
                        asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(sourceFileId))
                    }
                    retireNativeSpriteJson(target.sourceKey)
                    refreshAsmNativeSpriteAccesses()
                }
                is NativeSpriteSourceUndo.Palette -> {
                    val target = if (undo) history.before else history.after
                    val expected = if (undo) history.after else history.before
                    asmNativeSpritePaletteBridge.applySnapshot(projectFilePath, target, expected)
                    asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(sourceFileId))
                    asmNativeSpritePaletteAccesses = emptyMap()
                    asmNativeSpritePaletteAccessRevision = Long.MIN_VALUE
                }
                is NativeSpriteSourceUndo.CinematicMap -> {
                    val target = if (undo) history.before else history.after
                    val expected = if (undo) history.after else history.before
                    asmCinematicMapAssetBridge.applySnapshot(projectFilePath, target, expected)
                    if (target.managedAssetId != expected.managedAssetId) {
                        asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(sourceFileId))
                    }
                    refreshAsmCinematicMapAccesses()
                }
                is NativeSpriteSourceUndo.Text -> {
                    val target = if (undo) history.before else history.after
                    val expected = if (undo) history.after else history.before
                    asmTextSourceBridge.applySnapshot(projectFilePath, history.entry, target, expected)
                    asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(sourceFileId))
                    asmTextSourceAccesses = emptyMap()
                    asmTextSourceAccessRevision = Long.MIN_VALUE
                }
                is NativeSpriteSourceUndo.TypewriterText -> {
                    val target = if (undo) history.before else history.after
                    val expected = if (undo) history.after else history.before
                    asmTypewriterTextBridge.applySnapshot(projectFilePath, history.entry, target, expected)
                    asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(sourceFileId))
                    refreshAsmTypewriterTextAccesses()
                }
                is NativeSpriteSourceUndo.IntroStoryText -> {
                    val target = if (undo) history.before else history.after
                    val expected = if (undo) history.after else history.before
                    asmIntroStoryTextBridge.applySnapshot(projectFilePath, history.entry, target, expected)
                    asmSourceWorkspace?.refreshPersistedSourceFiles(setOf(sourceFileId))
                    refreshAsmIntroStoryTextAccesses()
                }
            }
            if (undo) {
                check(undoStack.lastOrNull() === operation)
                undoStack.removeAt(undoStack.lastIndex)
                redoStack.add(operation)
            } else {
                check(redoStack.lastOrNull() === operation)
                redoStack.removeAt(redoStack.lastIndex)
                undoStack.add(operation)
            }
            pendingTilesetAssetRelocation = null
            dirty = true
            undoVersion++
            spriteVersion++
            paletteVersion++
            editVersion++
            postStatus(if (undo) "Undid ${operation.description}" else "Redid ${operation.description}")
            true
        }.getOrElse { problem ->
            postStatus("Source Undo/Redo blocked: ${problem.message ?: problem::class.simpleName}")
            false
        }
    }

    /** Indexed inspector edits can retract their original delta and restore a removed actor in its exact slot. */
    private fun restoreIndexedEnemyEdit(op: EditOperation, undo: Boolean): Boolean? {
        val edit = EnemyPlacementEdit.fromHistory(op) ?: return null
        val deltas = op.enemyPlacementChanges()
        val changes = currentEnemyChanges()
        val next = edit.applyTo(workingEnemies, undo)
        if (next == null || (undo && changes.takeLast(deltas.size) != deltas)) {
            postStatus("This room's enemy list has changed. Reopen the placement to edit it.")
            return false
        }
        _workingEnemies.clear()
        _workingEnemies.addAll(next)
        if (undo) {
            changes.subList(changes.size - deltas.size, changes.size).clear()
            removeRecordedOperationForCurrentScope(op)
            redoStack.add(undoStack.removeAt(undoStack.lastIndex))
        } else {
            changes.addAll(deltas)
            recordOperationForCurrentScope(op)
            undoStack.add(redoStack.removeAt(redoStack.lastIndex))
        }
        dirty = true
        undoVersion++
        editVersion++
        return true
    }

    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        val pending = undoStack.last()
        if (pending.cameraChange != null) return restoreCameraHistory(pending, true)
        if (pending.roomReskin) {
            postStatus("Undo this reskin from Rooms → Generate → Reskin room in the session that applied it.")
            return false
        }
        if (pending.embeddedLayer2Change != null) return restoreEmbeddedBackground(pending, undo = true)
        if (pending.libraryBackgroundChange != null) return restoreLibraryBackground(pending, undo = true)
        if (pending in nativeSpriteSourceUndo) return restoreNativeSpriteSourceHistory(pending, true)
        if (pending in introSequenceHistory) return restoreIntroSequence(pending, true)
        if (pending in creditsHistory) return restoreCredits(pending, true)
        if (pending in musicCatalogHistory) return restoreMusicCatalogHistory(pending, true)
        if (pending.doorConnectionHistory != null) return restoreDoorConnectionHistory(pending, true)
        if (hasManagedLayouts() && pending.edits.isNotEmpty() && pending !in managedPlmUndo) {
            postStatus("Undo the layout source adoption in ASM before undoing older GUI tile edits."); return false
        }
        if (hasManagedEnemies() && (pending.enemyAdds.isNotEmpty() || pending.enemyRemoves.isNotEmpty() || pending.enemyUpdates.isNotEmpty())) {
            postStatus("Enemy edit blocked: undo the source adoption in ASM before undoing older ROM enemy edits."); return false
        }
        restoreIndexedEnemyEdit(pending, undo = true)?.let { return it }
        managedPlmUndo[pending]?.let { (fileId, _, after, change) ->
            return runCatching {
                requireNotNull(asmPlmSourceBridge).undoSource(after, fileId, change)
                if (undoStack.lastOrNull() === pending) undoStack.removeAt(undoStack.lastIndex)
                if (redoStack.none { it === pending }) redoStack.add(pending)
                undoVersion++
                refreshLinkedPlms()
                true
            }.getOrElse { postStatus(it.message ?: "ASM source changed; use Undo in ASM to follow its current history."); false }
        }
        if ((pending.plmHistory != null || pending.plmAdds.isNotEmpty() || pending.plmRemoves.isNotEmpty()) &&
            blockLinkedPlmMutation(pending.itemScope == ItemStateScope.ALL_STATES)) return false
        if (!canRestorePlmHistory(pending, undo = true)) return false
        pending.appendedDoor?.let { if (!restoreDoorAppend(it, undo = true, operation = pending)) return false }
        val op = undoStack.removeAt(undoStack.lastIndex)
        val scopedItemUndo = itemScopeSnapshots[op]
        val plmHistory = op.plmHistory
        val plmChanges = if (op.itemScope == ItemStateScope.ALL_STATES) project.getOrCreateRoom(currentRoomId).plmChanges else currentPlmChanges()
        val enemyChanges = currentEnemyChanges()
        val scrollChanges = currentScrollChanges()

        // Undo tile edits
        for (edit in op.edits.reversed()) {
            applyTileEdit(edit, useNew = false)
        }
        removeRecordedOperationForCurrentScope(op)

        if (plmHistory != null) {
            restorePlmHistory(plmHistory.before, scopedItemUndo?.before)
        } else {
            // Undo PLM adds (reverse = remove them)
            for (plm in op.plmAdds) {
                _workingPlms.removeAll { it.id == plm.plmId && it.x == plm.x && it.y == plm.y && it.param == plm.param }
                plmChanges.add(PlmChange("remove", plm.plmId, plm.x, plm.y, plm.param))
                if (plm.plmId == 0xB76F) cleanupSaveStationSpawnIfUnreferenced(plm.param and 0xFF)
            }
            // Undo PLM removes (reverse = re-add them)
            for (plm in op.plmRemoves) {
                _workingPlms.add(plm.toRomPlmEntry())
                plmChanges.add(plm.copy(action = "add"))
                if (plm.plmId == 0xB76F) ensureAutoSaveStationSpawn(plm.x, plm.y, plm.param and 0xFF)
            }
        }

        // Undo enemy adds
        for (ec in op.enemyAdds) {
            _workingEnemies.removeAll { it.id == ec.enemyId && it.x == ec.x && it.y == ec.y }
            enemyChanges.add(EnemyChange("remove", ec.enemyId, ec.x, ec.y, ec.initParam, ec.properties,
                ec.extra1, ec.extra2, ec.extra3, origX = ec.x, origY = ec.y))
        }
        // Undo enemy removes
        for (ec in op.enemyRemoves) {
            _workingEnemies.add(RomParser.EnemyEntry(ec.enemyId, ec.x, ec.y, ec.initParam, ec.properties,
                ec.extra1, ec.extra2, ec.extra3))
            enemyChanges.add(EnemyChange("add", ec.enemyId, ec.x, ec.y, ec.initParam, ec.properties,
                ec.extra1, ec.extra2, ec.extra3))
        }
        // Undo enemy updates (swap back to old)
        for (eu in op.enemyUpdates) {
            val idx = _workingEnemies.indexOfFirst { it.id == eu.new.enemyId && it.x == eu.new.x && it.y == eu.new.y }
            if (idx >= 0) {
                val o = eu.old
                _workingEnemies[idx] = RomParser.EnemyEntry(o.enemyId, o.x, o.y, o.initParam, o.properties, o.extra1, o.extra2, o.extra3)
                enemyChanges.add(EnemyChange("update", o.enemyId, o.x, o.y, o.initParam, o.properties,
                    o.extra1, o.extra2, o.extra3, origX = eu.new.x, origY = eu.new.y))
            }
        }

        // Undo scroll edits
        for (sc in op.scrollEdits) {
            val roomWidthScreens = workingBlocksWide / 16
            val scrollIdx = sc.screenY * roomWidthScreens + sc.screenX
            if (scrollIdx in _workingScrolls.indices) {
                _workingScrolls[scrollIdx] = sc.oldValue
                scrollChanges.removeAll { it.screenX == sc.screenX && it.screenY == sc.screenY }
                if (sc.oldValue != _originalScrolls.getOrElse(scrollIdx) { sc.oldValue }) {
                    scrollChanges.add(ScrollChange(sc.screenX, sc.screenY, _originalScrolls[scrollIdx], sc.oldValue))
                }
                scrollVersion++
            }
        }

        redoStack.add(op)
        undoVersion++
        dirty = true
        editVersion++
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        val pending = redoStack.last()
        if (pending.cameraChange != null) return restoreCameraHistory(pending, false)
        if (pending.embeddedLayer2Change != null) return restoreEmbeddedBackground(pending, undo = false)
        if (pending.libraryBackgroundChange != null) return restoreLibraryBackground(pending, undo = false)
        if (pending in nativeSpriteSourceUndo) return restoreNativeSpriteSourceHistory(pending, false)
        if (pending in introSequenceHistory) return restoreIntroSequence(pending, false)
        if (pending in creditsHistory) return restoreCredits(pending, false)
        if (pending in musicCatalogHistory) return restoreMusicCatalogHistory(pending, false)
        if (pending.doorConnectionHistory != null) return restoreDoorConnectionHistory(pending, false)
        if (hasManagedEnemies() && (pending.enemyAdds.isNotEmpty() || pending.enemyRemoves.isNotEmpty() || pending.enemyUpdates.isNotEmpty())) {
            postStatus("Enemy edit blocked: older ROM enemy edits cannot overwrite authored population source."); return false
        }
        restoreIndexedEnemyEdit(pending, undo = false)?.let { return it }
        managedPlmUndo[pending]?.let { (fileId, before, _, change) ->
            return runCatching {
                requireNotNull(asmPlmSourceBridge).redoSource(before, fileId, change)
                if (redoStack.lastOrNull() === pending) redoStack.removeAt(redoStack.lastIndex)
                if (undoStack.none { it === pending }) undoStack.add(pending)
                undoVersion++
                refreshLinkedPlms()
                true
            }.getOrElse { postStatus(it.message ?: "ASM source changed; use Redo in ASM to follow its current history."); false }
        }
        if ((pending.plmHistory != null || pending.plmAdds.isNotEmpty() || pending.plmRemoves.isNotEmpty()) &&
            blockLinkedPlmMutation(pending.itemScope == ItemStateScope.ALL_STATES)) return false
        if (!canRestorePlmHistory(pending, undo = false)) return false
        pending.appendedDoor?.let { if (!restoreDoorAppend(it, undo = false, operation = pending)) return false }
        val op = redoStack.removeAt(redoStack.lastIndex)
        val scopedItemUndo = itemScopeSnapshots[op]
        val plmHistory = op.plmHistory
        val plmChanges = if (op.itemScope == ItemStateScope.ALL_STATES) project.getOrCreateRoom(currentRoomId).plmChanges else currentPlmChanges()
        val enemyChanges = currentEnemyChanges()
        val scrollChanges = currentScrollChanges()

        // Redo tile edits
        for (edit in op.edits) {
            applyTileEdit(edit, useNew = true)
        }
        if (op.edits.isNotEmpty() || op.hasNonLayoutChanges()) {
            recordOperationForCurrentScope(op)
        }

        if (plmHistory != null) {
            restorePlmHistory(plmHistory.after, scopedItemUndo?.after)
        } else {
            // Redo PLM removes
            for (plm in op.plmRemoves) {
                _workingPlms.removeAll { it.id == plm.plmId && it.x == plm.x && it.y == plm.y && it.param == plm.param }
                plmChanges.add(PlmChange("remove", plm.plmId, plm.x, plm.y, plm.param))
                if (plm.plmId == 0xB76F) cleanupSaveStationSpawnIfUnreferenced(plm.param and 0xFF)
            }
            for (plm in op.plmAdds) {
                _workingPlms.add(plm.toRomPlmEntry())
                plmChanges.add(plm.copy(action = "add"))
                if (plm.plmId == 0xB76F) ensureAutoSaveStationSpawn(plm.x, plm.y, plm.param and 0xFF)
            }
        }

        // Redo enemy adds
        for (ec in op.enemyAdds) {
            _workingEnemies.add(RomParser.EnemyEntry(ec.enemyId, ec.x, ec.y, ec.initParam, ec.properties,
                ec.extra1, ec.extra2, ec.extra3))
            enemyChanges.add(EnemyChange("add", ec.enemyId, ec.x, ec.y, ec.initParam, ec.properties,
                ec.extra1, ec.extra2, ec.extra3))
        }
        // Redo enemy removes
        for (ec in op.enemyRemoves) {
            _workingEnemies.removeAll { it.id == ec.enemyId && it.x == ec.x && it.y == ec.y }
            enemyChanges.add(EnemyChange("remove", ec.enemyId, ec.x, ec.y, ec.initParam, ec.properties,
                ec.extra1, ec.extra2, ec.extra3, origX = ec.x, origY = ec.y))
        }
        // Redo enemy updates
        for (eu in op.enemyUpdates) {
            val idx = _workingEnemies.indexOfFirst { it.id == eu.old.enemyId && it.x == eu.old.x && it.y == eu.old.y }
            if (idx >= 0) {
                val n = eu.new
                _workingEnemies[idx] = RomParser.EnemyEntry(n.enemyId, n.x, n.y, n.initParam, n.properties, n.extra1, n.extra2, n.extra3)
                enemyChanges.add(EnemyChange("update", n.enemyId, n.x, n.y, n.initParam, n.properties,
                    n.extra1, n.extra2, n.extra3, origX = eu.old.x, origY = eu.old.y))
            }
        }

        // Redo scroll edits
        for (sc in op.scrollEdits) {
            val roomWidthScreens = workingBlocksWide / 16
            val scrollIdx = sc.screenY * roomWidthScreens + sc.screenX
            if (scrollIdx in _workingScrolls.indices) {
                _workingScrolls[scrollIdx] = sc.newValue
                scrollChanges.removeAll { it.screenX == sc.screenX && it.screenY == sc.screenY }
                if (sc.newValue != _originalScrolls.getOrElse(scrollIdx) { sc.newValue }) {
                    scrollChanges.add(ScrollChange(sc.screenX, sc.screenY, _originalScrolls[scrollIdx], sc.newValue))
                }
                scrollVersion++
            }
        }

        undoStack.add(op)
        undoVersion++
        dirty = true
        editVersion++
        return true
    }

    // ─── Project file I/O ───────────────────────────────────────

    // ─── Room JSON Export/Import ────────────────────────────────
    fun exportRoomToJson(roomId: Int, romParser: RomParser): String {
        if (roomId == currentRoomId) {
            require(currentRomParser === romParser) { "Reopen the room before exporting it." }
            return exportSelectedRoom(romParser)
        }
        val detached = EditorState()
        detached.installDetachedAiPlanningProject(ProjectFileService.snapshotProject(project))
        detached.loadRoom(roomId, romParser, requireNotNull(romParser.readRoomHeader(roomId)))
        return detached.exportSelectedRoom(romParser, buildSourceParser(romParser))
    }

    fun saveProject(romParser: RomParser? = null) = saves.saveProject(romParser)

    internal suspend fun saveProjectAsync(
        romParser: RomParser? = null,
        savePatternLibrary: Boolean = false,
        persist: (suspend (String, String) -> Boolean)? = null,
    ) = saves.saveProjectAsync(romParser, savePatternLibrary, persist)

    internal suspend fun saveProjectWithSources(romParser: RomParser? = null) = saves.saveProjectWithSources(romParser)
    internal suspend fun saveForExecution() = saves.saveForExecution()
    fun exportToRom(romParser: RomParser) = saves.exportProject(romParser, ips = false)
    fun exportToIps(romParser: RomParser) = saves.exportProject(romParser, ips = true)
    suspend fun exportToRomAsync(romParser: RomParser, onProgress: (String) -> Unit = {}) =
        saves.exportProjectAsync(romParser, ips = false, onProgress)
    internal suspend fun exportToIpsAsync(romParser: RomParser) = saves.exportProjectAsync(romParser, ips = true)
    internal fun buildRomPreview(romParser: RomParser, onBuildOutput: (String) -> Unit = {}) =
        saves.buildRomPreview(romParser, onBuildOutput)
}

/**
 * Copy a flat scroll-value grid from one screen dimension to another.
 * New cells default to [default] (1 = Blue/visible). Overlapping cells are preserved.
 */
internal fun resizeScrollGrid(
    source: IntArray,
    oldWidth: Int, oldHeight: Int,
    newWidth: Int, newHeight: Int,
    default: Int = 1,
): IntArray {
    val result = IntArray(newWidth * newHeight) { default }
    for (sy in 0 until minOf(oldHeight, newHeight)) {
        for (sx in 0 until minOf(oldWidth, newWidth)) {
            val oldIdx = sy * oldWidth + sx
            if (oldIdx in source.indices) result[sy * newWidth + sx] = source[oldIdx]
        }
    }
    return result
}

/**
 * Resize level data from (oldW x oldH) screens to (newW x newH) screens.
 * Layout: [2-byte L1 size header][L1 tile words][BTS bytes][L2 tile words (optional)].
 * Existing tiles are preserved where dimensions overlap; new areas are filled with 0 (air).
 */
internal fun resizeLevelData(
    data: ByteArray, oldWidthScreens: Int, oldHeightScreens: Int,
    newWidthScreens: Int, newHeightScreens: Int
): ByteArray {
    val oldBlocksW = oldWidthScreens * 16
    val oldBlocksH = oldHeightScreens * 16
    val newBlocksW = newWidthScreens * 16
    val newBlocksH = newHeightScreens * 16
    val oldTotal = oldBlocksW * oldBlocksH
    val newTotal = newBlocksW * newBlocksH

    val oldL1Size = if (data.size >= 2) (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8) else 0
    val btsStart = 2 + oldL1Size
    val oldL2Start = embeddedLayer2StartOffset(data, oldTotal)

    fun readWord(offset: Int): Int =
        if (offset + 1 < data.size) ((data[offset + 1].toInt() and 0xFF) shl 8) or (data[offset].toInt() and 0xFF) else 0
    fun readByte(offset: Int): Int =
        if (offset < data.size) data[offset].toInt() and 0xFF else 0

    val newL1Size = newTotal * 2
    val newDataSize = 2 + newL1Size + newTotal + (if (oldL2Start != null) newTotal * 2 else 0)
    val out = ByteArray(newDataSize)
    out[0] = (newL1Size and 0xFF).toByte()
    out[1] = ((newL1Size shr 8) and 0xFF).toByte()

    val copyW = minOf(oldBlocksW, newBlocksW)
    val copyH = minOf(oldBlocksH, newBlocksH)

    // L1 tiles
    for (by in 0 until newBlocksH) for (bx in 0 until newBlocksW) {
        val word = if (bx < copyW && by < copyH) readWord(2 + (by * oldBlocksW + bx) * 2) else RomConstants.AIR_TILE_WORD
        val off = 2 + (by * newBlocksW + bx) * 2
        out[off] = (word and 0xFF).toByte()
        out[off + 1] = ((word shr 8) and 0xFF).toByte()
    }
    // BTS
    val newBtsStart = 2 + newL1Size
    for (by in 0 until newBlocksH) for (bx in 0 until newBlocksW) {
        val bts = if (bx < copyW && by < copyH) readByte(btsStart + by * oldBlocksW + bx) else 0
        out[newBtsStart + by * newBlocksW + bx] = bts.toByte()
    }
    // L2
    if (oldL2Start != null) {
        val newL2Start = newBtsStart + newTotal
        for (by in 0 until newBlocksH) for (bx in 0 until newBlocksW) {
            val word = if (bx < copyW && by < copyH) readWord(oldL2Start + (by * oldBlocksW + bx) * 2) else 0
            val off = newL2Start + (by * newBlocksW + bx) * 2
            out[off] = (word and 0xFF).toByte()
            out[off + 1] = ((word shr 8) and 0xFF).toByte()
        }
    }
    return out
}
