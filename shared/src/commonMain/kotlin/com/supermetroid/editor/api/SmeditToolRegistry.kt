package com.supermetroid.editor.api

import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.ProjectSourceDoorReference
import com.supermetroid.editor.rom.projectRoomStateCondition
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

enum class SmeditToolEffect { READ_ONLY, MUTATION }

data class SmeditToolDefinition(
    val name: String,
    val description: String,
    val inputSchema: JsonObject,
    val effect: SmeditToolEffect,
)

data class SmeditToolResult(
    val output: JsonObject,
    val isError: Boolean,
) {
    fun outputJson(): String = output.toString()
}

@Serializable
data class SmeditWorkspaceSummary(
    val projectLoaded: Boolean,
    val projectName: String? = null,
    val romFileName: String? = null,
    val projectFilePath: String? = null,
    val readOnly: Boolean = false,
    val dirty: Boolean = false,
    val roomCount: Int = 0,
    val editedRoomCount: Int = 0,
    val patchCount: Int = 0,
    val enabledPatchCount: Int = 0,
    val asmWorkspaceEnabled: Boolean = false,
    val asmSourceAvailable: Boolean = false,
    val asmUnsavedFileCount: Int = 0,
    val selectedRoomId: String? = null,
    val selectedRoomName: String? = null,
)

@Serializable
data class SmeditRoomSummary(
    val id: String,
    val name: String,
    val handle: String? = null,
    val area: String? = null,
    val widthScreens: Int? = null,
    val heightScreens: Int? = null,
    val musicData: Int? = null,
    val musicTrack: Int? = null,
    val edited: Boolean = false,
    val projectOwned: Boolean = false,
)

@Serializable
data class SmeditRoomMusicState(
    val index: Int,
    val condition: String,
    val musicData: Int,
    val musicTrack: Int,
)

@Serializable
data class SmeditFxEntryDetails(
    val selector: String,
    /** True when no stored default record exists and this effective None record is synthesized for inspection. */
    val synthesized: Boolean = false,
    val doorSelect: Int,
    val doorSelectHex: String,
    val sourceDoor: String? = null,
    val liquidSurfaceStart: Int,
    val liquidSurfaceNew: Int,
    val liquidSpeed: Int,
    val liquidDelay: Int,
    val fxType: Int,
    val fxTypeName: String,
    val fxBitA: Int,
    val fxBitB: Int,
    val fxBitC: Int,
    val liquidOptions: List<String> = emptyList(),
    val unknownLiquidOptionMask: Int = 0,
    val paletteFxBitflags: Int,
    val tileAnimBitflags: Int,
    val paletteBlend: Int,
)

@Serializable
data class SmeditRoomStateDetails(
    val id: String,
    val index: Int,
    val sourceIndex: Int? = null,
    val condition: String,
    val conditionKind: String,
    val defaultState: Boolean,
    val readable: Boolean,
    val projectEdited: Boolean,
    val projectFxEdited: Boolean,
    val fxSourceManaged: Boolean,
    val fxReadable: Boolean = true,
    val runtimeIndexedFx: Boolean = false,
    val tileset: Int? = null,
    val musicData: Int? = null,
    val musicTrack: Int? = null,
    val bgScrolling: Int? = null,
    val levelDataPointer: Int? = null,
    val fxPointer: Int? = null,
    val enemySetPointer: Int? = null,
    val enemyGraphicsPointer: Int? = null,
    val roomScrollsPointer: Int? = null,
    val xraySpecialCasingPointer: Int? = null,
    val mainAsmPointer: Int? = null,
    val plmSetPointer: Int? = null,
    val backgroundPointer: Int? = null,
    val setupAsmPointer: Int? = null,
    val fxEntries: List<SmeditFxEntryDetails> = emptyList(),
)

@Serializable
data class SmeditRoomFxDetails(
    val id: String,
    val name: String,
    val area: String,
    val states: List<SmeditRoomStateDetails>,
)

@Serializable
data class SmeditRoomDetails(
    val id: String,
    val name: String,
    val handle: String,
    val comment: String? = null,
    val area: String,
    val areaIndex: Int,
    val mapX: Int,
    val mapY: Int,
    val widthScreens: Int,
    val heightScreens: Int,
    val tileset: Int,
    val musicData: Int,
    val musicTrack: Int,
    val stateCount: Int,
    val projectStateEditCount: Int,
    val edited: Boolean,
    val projectOwned: Boolean,
    /** Music bytes in each source ROM state, before project-level overrides are applied. */
    val sourceStateMusic: List<SmeditRoomMusicState> = emptyList(),
    /** True when the source states intentionally use more than one music pair. */
    val hasDistinctSourceMusic: Boolean = false,
    /** True when this project already owns music fields on one or more individual states. */
    val hasStateMusicEdits: Boolean = false,
    /** Ordered effective runtime states, including all default and door-specific FX records. */
    val states: List<SmeditRoomStateDetails> = emptyList(),
)

@Serializable
data class SmeditRoomStateResourceLinks(
    val level: String,
    val effects: String,
    val enemies: String,
    val enemyGraphics: String,
    val scrolling: String,
    val placedObjects: String,
    val background: String,
    val specialXray: String,
)

@Serializable
data class SmeditRoomStateDoorReference(
    @SerialName("room_id") val roomId: String? = null,
    @SerialName("project_room_id") val projectRoomId: String? = null,
    val identity: Int,
)

/**
 * Tool-facing condition tree. This intentionally omits derived engine fields
 * such as argumentKind and routineCode so its JSON can be copied unchanged
 * into set_room_state_condition's compare-and-set arguments.
 */
@Serializable
data class SmeditRoomStateCondition(
    val kind: String,
    val argument: Int? = null,
    val negated: Boolean = false,
    val children: List<SmeditRoomStateCondition> = emptyList(),
    @SerialName("source_door") val sourceDoor: SmeditRoomStateDoorReference? = null,
)

fun ProjectRoomStateCondition.toSmeditRoomStateCondition(): SmeditRoomStateCondition =
    SmeditRoomStateCondition(
        kind = kind.name,
        argument = argument,
        negated = negated,
        children = children.map(ProjectRoomStateCondition::toSmeditRoomStateCondition),
        sourceDoor = sourceDoor?.let { reference ->
            SmeditRoomStateDoorReference(
                roomId = reference.roomId.takeIf { reference.projectRoomId == null }?.let(::formatToolRoomId),
                projectRoomId = reference.projectRoomId,
                identity = reference.identity,
            )
        },
    )

fun SmeditRoomStateCondition.toProjectRoomStateCondition(): ProjectRoomStateCondition {
    val conditionKind = ProjectRoomStateConditionKind.entries.singleOrNull { it.isRoomSelectorKind && it.name == kind }
        ?: error("Unknown room-state condition kind '$kind'.")
    val door = sourceDoor?.let { reference ->
        val nativeRoomId = reference.roomId?.let(::parseToolRoomId)
        require((nativeRoomId == null) != (reference.projectRoomId == null)) {
            "A source door requires exactly one owning room identity."
        }
        ProjectSourceDoorReference(nativeRoomId ?: 0, reference.identity, reference.projectRoomId)
    }
    return projectRoomStateCondition(
        conditionKind,
        argument,
        negated,
        children.map(SmeditRoomStateCondition::toProjectRoomStateCondition),
        door,
    )
}

private fun parseToolRoomId(value: String): Int {
    val normalized = value.trim().removePrefix("0x").removePrefix("0X").removePrefix("\$")
    return normalized.toIntOrNull(16)?.takeIf { it in 0..0xFFFF }
        ?: error("'$value' is not a 16-bit hexadecimal room id.")
}

private fun formatToolRoomId(roomId: Int): String =
    "0x" + roomId.toString(16).uppercase().padStart(4, '0')

@Serializable
data class SmeditRoomStateGraphState(
    val id: String,
    val index: Int,
    val sourceIndex: Int? = null,
    val summary: String,
    val defaultState: Boolean,
    val editable: Boolean,
    /** Null only when authored executable ASM owns this selector. */
    val condition: SmeditRoomStateCondition? = null,
    val executablePredicate: String? = null,
    val resources: SmeditRoomStateResourceLinks,
)

@Serializable
data class SmeditRoomStateResourceGroup(
    val kind: String,
    val resourceId: String,
    val stateIds: List<String>,
)

@Serializable
data class SmeditRoomStateGraphDetails(
    val roomId: String,
    val roomName: String,
    val area: String,
    val selectorSourceManaged: Boolean,
    val structuralSourceManaged: Boolean,
    val states: List<SmeditRoomStateGraphState>,
    val sharedResources: List<SmeditRoomStateResourceGroup>,
)

@Serializable
data class SmeditRoomRuntimeSources(
    val selectors: Boolean,
    val structural: Boolean,
    val effects: Boolean,
    val objects: Boolean,
    val enemies: Boolean,
    val initialScrolls: Boolean,
    val doors: Boolean,
)

@Serializable
data class SmeditRoomRuntimeProblem(
    val severity: String,
    val category: String,
    val code: String,
    val message: String,
    val stateId: String? = null,
    val suggestedTool: String? = null,
)

@Serializable
data class SmeditRoomRuntimeState(
    val id: String,
    val index: Int,
    val details: SmeditRoomStateDetails,
    val selector: SmeditRoomStateGraphState? = null,
    val sharedResources: List<SmeditRoomStateResourceGroup> = emptyList(),
    val objects: List<SmeditRoomObject> = emptyList(),
    val killCount: Int? = null,
    val enemies: List<SmeditPlacedEnemy> = emptyList(),
    val enemyGraphics: List<SmeditEnemyGraphicsEntry> = emptyList(),
    val initialScrollResourceId: String? = null,
    val initialScrollCells: List<SmeditRoomScrollCell> = emptyList(),
)

@Serializable
data class SmeditRoomRuntimeDetails(
    val roomId: String,
    val roomName: String,
    val area: String,
    val widthScreens: Int,
    val heightScreens: Int,
    val stateCount: Int,
    val sources: SmeditRoomRuntimeSources,
    val states: List<SmeditRoomRuntimeState>,
    val doors: List<SmeditRoomDoor>,
    val totalProblemCount: Int,
    val problemsTruncated: Boolean,
    val problems: List<SmeditRoomRuntimeProblem>,
)

@Serializable
data class SmeditMusicTrackSummary(
    /** Stable song-set/play-index identity, such as 0C:05. */
    val id: String,
    val name: String,
    val songSet: Int,
    val playIndex: Int,
    val bankName: String,
    val category: String? = null,
    val tempo: Int,
    val durationTicks: Int,
    val noteCount: Int,
    val commandCount: Int,
    val activeChannels: List<Int> = emptyList(),
    val edited: Boolean = false,
    val projectOwned: Boolean = false,
    val imported: Boolean = false,
)

@Serializable
data class SmeditMusicNoteDetails(
    /** Stable only while this track remains unchanged; use with expectedTick/expectedNoteValue when editing. */
    val index: Int,
    val tick: Int,
    val duration: Int,
    val noteValue: Int,
    val noteName: String,
    val velocity: Int,
    val quantize: Int,
    val instrument: Int,
    val instrumentName: String? = null,
)

@Serializable
data class SmeditMusicCommandDetails(
    val index: Int,
    val tick: Int,
    val command: Int,
    val commandHex: String,
    val params: List<Int> = emptyList(),
)

@Serializable
data class SmeditMusicChannelDetails(
    val channel: Int,
    val durationTicks: Int,
    val noteCount: Int,
    val commandCount: Int,
    val instruments: List<Int> = emptyList(),
    val returnedNoteCount: Int,
    val returnedCommandCount: Int,
    val notesTruncated: Boolean,
    val commandsTruncated: Boolean,
    val notes: List<SmeditMusicNoteDetails> = emptyList(),
    val commands: List<SmeditMusicCommandDetails> = emptyList(),
    val voice: Int = channel + 1,
    val volumeRange: String? = null,
    val instrumentNoteCounts: Map<Int, Int> = emptyMap(),
    val lowestNote: String? = null,
    val highestNote: String? = null,
)

@Serializable
data class SmeditMusicTrackDetails(
    val id: String,
    val name: String,
    val songSet: Int,
    val playIndex: Int,
    val bankName: String,
    val category: String? = null,
    val tempo: Int,
    val durationTicks: Int,
    val noteCount: Int,
    val commandCount: Int,
    val edited: Boolean,
    val projectOwned: Boolean,
    val imported: Boolean,
    val tickRangeStart: Int,
    val tickRangeEndExclusive: Int,
    val channels: List<SmeditMusicChannelDetails> = emptyList(),
    /** Distinct explicit native master-volume values at tick zero, independent of the returned channel window. */
    val startingMasterVolumeLevels: List<Int> = emptyList(),
    val hasMasterVolumeAutomation: Boolean = false,
    val revision: String? = null,
)

@Serializable
data class SmeditMusicInstrumentTrackUsage(
    val trackId: String,
    val trackName: String,
    val noteCount: Int,
    val usesInstrument: Boolean,
)

@Serializable
data class SmeditMusicSampleSourceDetails(
    val srcn: Int,
    val sourceType: String,
    val noiseRate: Int? = null,
    val resourceId: String,
    val name: String,
    val description: String,
    val origin: String,
)

@Serializable
data class SmeditMusicInstrumentDetails(
    val index: Int,
    val name: String? = null,
    /** Editor-derived summary of the recording/noise source and active envelope. */
    val description: String,
    val projectEdited: Boolean,
    val nameEdited: Boolean,
    val usedInTargetTrack: Boolean,
    val targetNoteCount: Int,
    val srcn: Int,
    val sourceType: String,
    val sampleSource: Int? = null,
    val noiseRate: Int? = null,
    val sourceAvailable: Boolean,
    val sourceName: String? = null,
    val adsr1: Int,
    val adsr2: Int,
    val gain: Int,
    val pitchAdj: Int,
    val nativePitch: Int,
    val baselineNativePitch: Int,
    val envelopeMode: String,
    val attackRate: Int,
    val decayRate: Int,
    val sustainLevel: Int,
    val sustainRate: Int,
    val gainMode: String,
    val gainValue: Int,
    val transposeSemitones: Int? = null,
    val fineTuneCents: Int? = null,
    val trackUsage: List<SmeditMusicInstrumentTrackUsage> = emptyList(),
)

@Serializable
data class SmeditMusicInstrumentBankDetails(
    val trackId: String,
    val trackName: String,
    val songSet: Int,
    val bankName: String,
    val bankKey: String,
    val sharedBank: Boolean,
    val sharedTrackCount: Int,
    val sharedTracks: List<SmeditMusicInstrumentTrackUsage> = emptyList(),
    val effectsMayShareInstruments: Boolean = true,
    val requestedInstrumentIndices: List<Int> = emptyList(),
    val instruments: List<SmeditMusicInstrumentDetails> = emptyList(),
    val availableSampleSources: List<SmeditMusicSampleSourceDetails> = emptyList(),
    val warning: String? = null,
)

@Serializable
data class SmeditPatchSummary(
    val id: String,
    val name: String,
    val description: String,
    val enabled: Boolean,
    val configType: String? = null,
    val configurable: Boolean = false,
)

@Serializable
data class SmeditPatchConfigChoice(
    val label: String,
    val value: Int,
)

@Serializable
data class SmeditPatchConfigField(
    val key: String,
    val label: String,
    val type: String,
    val min: Int,
    val max: Int,
    val currentValue: Int? = null,
    val defaultValue: Int? = null,
    val description: String = "",
    val category: String? = null,
    val unit: String = "",
    val choices: List<SmeditPatchConfigChoice> = emptyList(),
)

@Serializable
data class SmeditPatchDetails(
    val id: String,
    val name: String,
    val description: String,
    val enabled: Boolean,
    val configType: String? = null,
    val configValue: Int? = null,
    val configData: Map<String, Int> = emptyMap(),
    val configurable: Boolean = false,
    val configFieldCount: Int = 0,
    val configFields: List<SmeditPatchConfigField> = emptyList(),
)

@Serializable
data class SmeditPaletteSummary(
    val id: String,
    val name: String,
    val kind: String,
    val category: String,
    val description: String,
    val colorCount: Int,
    val rowCount: Int,
    val colorsPerRow: Int = 16,
    val editable: Boolean,
    val sourceManaged: Boolean,
    val modified: Boolean,
    val affectedPaletteIds: List<String> = emptyList(),
    /** Semantically related palettes that are not implicitly changed. */
    val relatedPaletteIds: List<String> = emptyList(),
    val usage: String? = null,
    val message: String? = null,
)

@Serializable
data class SmeditPaletteDetails(
    val id: String,
    val name: String,
    val kind: String,
    val category: String,
    val description: String,
    val colorCount: Int,
    val rowCount: Int,
    val colorsPerRow: Int = 16,
    val editable: Boolean,
    val sourceManaged: Boolean,
    val modified: Boolean,
    val affectedPaletteIds: List<String> = emptyList(),
    val relatedPaletteIds: List<String> = emptyList(),
    val usage: String? = null,
    val message: String? = null,
    /** Native SNES BGR555 words, ordered by row then column. */
    val colorsBgr555: List<Int> = emptyList(),
    /** The same colors as provider-friendly #RRGGBB strings. */
    val colorsRgbHex: List<String> = emptyList(),
)

@Serializable
data class SmeditItemType(
    val name: String,
    val variant: String,
    val plmId: Int,
    val plmIdHex: String,
    val custom: Boolean = false,
)

@Serializable
data class SmeditPlacedItem(
    val name: String,
    val plmId: Int,
    val plmIdHex: String,
    val x: Int,
    val y: Int,
    val parameter: Int,
    val parameterHex: String,
)

@Serializable
data class SmeditRoomItemState(
    val id: String,
    val index: Int,
    val condition: String,
    val items: List<SmeditPlacedItem>,
)

@Serializable
data class SmeditRoomItemsDetails(
    val roomId: String,
    val roomName: String,
    val widthBlocks: Int,
    val heightBlocks: Int,
    val sourceManaged: Boolean,
    val states: List<SmeditRoomItemState>,
)

@Serializable
data class SmeditScrollTriggerCommand(
    val screenIndex: Int,
    val screenX: Int,
    val screenY: Int,
    val value: Int,
    val valueName: String,
)

@Serializable
data class SmeditRoomObject(
    /** State-local compare-and-set handle. Reinspect after every object mutation. */
    val index: Int,
    val plmId: Int,
    val plmIdHex: String,
    val name: String,
    val category: String,
    val x: Int,
    val y: Int,
    val parameter: Int,
    val parameterHex: String,
    /** False when a dedicated item, save-station, or scroll-trigger workflow owns mutation safety. */
    val genericEditable: Boolean,
    val mutationTool: String,
    /** Present only for B703 scroll triggers; null means the stream could not be decoded safely. */
    val scrollCommands: List<SmeditScrollTriggerCommand>? = null,
    val greyDoorUnlock: com.supermetroid.editor.data.GreyDoorUnlock? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val switchOptions: com.supermetroid.editor.data.SwitchOptions = com.supermetroid.editor.data.SwitchOptions.DEFAULT,
)

@Serializable
data class SmeditRoomObjectState(
    val id: String,
    val index: Int,
    val condition: String,
    val objects: List<SmeditRoomObject>,
)

@Serializable
data class SmeditRoomObjectsDetails(
    val roomId: String,
    val roomName: String,
    val widthBlocks: Int,
    val heightBlocks: Int,
    val widthScreens: Int,
    val heightScreens: Int,
    val sourceManaged: Boolean,
    val states: List<SmeditRoomObjectState>,
)

@Serializable
data class SmeditPlacedEnemy(
    /** State-local compare-and-set handle. Reinspect after every enemy mutation. */
    val index: Int,
    val enemyId: Int,
    val enemyIdHex: String,
    val name: String,
    val x: Int,
    val y: Int,
    val initParam: Int,
    val initParamHex: String,
    val properties: Int,
    val propertiesHex: String,
    val extra1: Int,
    val extra1Hex: String,
    val extra2: Int,
    val extra2Hex: String,
    val extra3: Int,
    val extra3Hex: String,
)

@Serializable
data class SmeditEnemyGraphicsEntry(
    val enemyId: Int,
    val enemyIdHex: String,
    val name: String,
    val vramDestination: Int,
    val vramDestinationHex: String,
    val paletteOffset: Int,
)

@Serializable
data class SmeditRoomEnemyState(
    val id: String,
    val index: Int,
    val condition: String,
    val killCount: Int,
    val enemies: List<SmeditPlacedEnemy>,
    val graphics: List<SmeditEnemyGraphicsEntry>,
)

@Serializable
data class SmeditRoomEnemiesDetails(
    val roomId: String,
    val roomName: String,
    val widthPixels: Int,
    val heightPixels: Int,
    val sourceManaged: Boolean,
    val states: List<SmeditRoomEnemyState>,
)

@Serializable
data class SmeditRoomScrollCell(
    val x: Int,
    val y: Int,
    val value: Int,
    val valueName: String,
)

@Serializable
data class SmeditRoomScrollState(
    val id: String,
    val index: Int,
    val condition: String,
    /** Physical table identity; equal ids currently share one grid. */
    val resourceId: String,
    val cells: List<SmeditRoomScrollCell>,
)

@Serializable
data class SmeditRoomScrollsDetails(
    val roomId: String,
    val roomName: String,
    val widthScreens: Int,
    val heightScreens: Int,
    val sourceManaged: Boolean,
    val states: List<SmeditRoomScrollState>,
    val cameraPresets: List<com.supermetroid.editor.data.RoomCameraPreset> = emptyList(),
    val cameraTriggers: List<com.supermetroid.editor.data.RoomCameraTrigger> = emptyList(),
)

@Serializable
data class SmeditDoorCameraDetails(
    val setup: com.supermetroid.editor.data.DoorCameraSetup,
    val explanation: String,
    val problem: String? = null,
    val gridsByState: Map<String, List<Int>> = emptyMap(),
    /** setup describes the effective behavior; true means no advanced override was authored. */
    val usesDefault: Boolean = false,
)

@Serializable
data class SmeditDoorConsumer(
    val roomId: String,
    val roomName: String,
    val doorIndex: Int,
)

@Serializable
data class SmeditRoomDoor(
    val index: Int,
    /** Stable authored declaration identity; equals the index for fixed native lists. */
    val identity: Int,
    val kind: String,
    val editable: Boolean,
    val doorDefPointer: Int,
    val doorDefPointerHex: String,
    val destinationRoomId: String? = null,
    val destinationRoomName: String? = null,
    val bitflag: Int,
    val bitflagHex: String,
    val direction: Int? = null,
    val directionName: String,
    val closure: Int? = null,
    val closureName: String? = null,
    val elevator: Boolean,
    val crossArea: Boolean,
    val doorCapCode: Int,
    val doorCapCodeHex: String,
    val doorCapX: Int,
    val doorCapY: Int,
    val screenX: Int,
    val screenY: Int,
    val distanceFromDoor: Int,
    val distanceFromDoorHex: String,
    val entryCode: Int,
    val entryCodeHex: String,
    val arrivalLabel: String? = null,
    val shared: Boolean,
    val sharedConsumers: List<SmeditDoorConsumer> = emptyList(),
    val camera: SmeditDoorCameraDetails? = null,
)

@Serializable
data class SmeditRoomDoorsDetails(
    val roomId: String,
    val roomName: String,
    val sourceManaged: Boolean,
    val doors: List<SmeditRoomDoor>,
)

@Serializable
data class SmeditRoomTileCoordinate(
    val x: Int,
    val y: Int,
    val layer: Int = 1,
    val pixelX: Int? = null,
    val pixelY: Int? = null,
)

@Serializable
data class SmeditTilePaletteColor(
    val colorIndex: Int,
    val paletteIndex: Int,
    val bgr555: Int,
    val bgr555Hex: String,
    val rgbHex: String,
)

@Serializable
data class SmeditMetatileSubtileDetails(
    val quadrant: String,
    val word: Int,
    val wordHex: String,
    val tileNumber: Int,
    val tileNumberHex: String,
    val tileSource: String,
    val paletteRow: Int,
    val priority: Boolean,
    val hFlip: Boolean,
    val vFlip: Boolean,
    val usedColorIndices: List<Int>,
    val usedColors: List<SmeditTilePaletteColor>,
)

@Serializable
data class SmeditMetatileDetails(
    val tileset: Int,
    val metatileId: Int,
    val metatileIdHex: String,
    val tableSource: String,
    val placeholder: Boolean,
    val subtiles: List<SmeditMetatileSubtileDetails>,
)

@Serializable
data class SmeditSampledTilePixel(
    val requestedPixelX: Int,
    val requestedPixelY: Int,
    val sourcePixelX: Int,
    val sourcePixelY: Int,
    val quadrant: String,
    val tileNumber: Int,
    val paletteRow: Int,
    val color: SmeditTilePaletteColor,
)

@Serializable
data class SmeditRoomTileDetails(
    val x: Int,
    val y: Int,
    val layer: Int,
    val blockWord: Int,
    val blockWordHex: String,
    val metatileId: Int,
    val metatileIdHex: String,
    val blockType: Int? = null,
    val bts: Int? = null,
    val btsHex: String? = null,
    val hFlip: Boolean,
    val vFlip: Boolean,
    val metatile: SmeditMetatileDetails,
    val sampledPixel: SmeditSampledTilePixel? = null,
)

@Serializable
data class SmeditRoomTilesDetails(
    val roomId: String,
    val roomName: String,
    val stateId: String,
    val stateCondition: String,
    val layoutResourceId: String,
    val sourceManaged: Boolean,
    val widthBlocks: Int,
    val heightBlocks: Int,
    val tileset: Int,
    val tilesetPaletteId: String,
    val hasLayer2: Boolean,
    val tiles: List<SmeditRoomTileDetails>,
    val reusableLibraryBackground: Boolean = false,
)

@Serializable
data class SmeditRoomTileSearchMatch(
    val x: Int,
    val y: Int,
    val layer: Int,
    val blockWord: Int,
    val blockWordHex: String,
    val metatileId: Int,
    val metatileIdHex: String,
    val blockType: Int? = null,
    val bts: Int? = null,
    val hFlip: Boolean,
    val vFlip: Boolean,
    val paletteRows: List<Int>,
    val usedPaletteIndices: List<Int>,
    val usedColorsBgr555: List<Int>,
)

@Serializable
data class SmeditRoomTileSearchDetails(
    val roomId: String,
    val roomName: String,
    val stateId: String,
    val stateCondition: String,
    val layoutResourceId: String,
    val sourceManaged: Boolean,
    val widthBlocks: Int,
    val heightBlocks: Int,
    val tileset: Int,
    val tilesetPaletteId: String,
    val hasLayer2: Boolean,
    val totalMatches: Int,
    val truncated: Boolean,
    val matches: List<SmeditRoomTileSearchMatch>,
)

@Serializable
data class SmeditEditorSettingsSummary(
    val theme: String,
    val fontSize: String,
    val emulatorBackend: String,
    val emulatorFollowLiveRoom: Boolean,
    val roomSidebarTab: String,
    val roomItemNamesVisible: Boolean,
    val roomMetaNamesVisible: Boolean,
    val roomEnemyNamesVisible: Boolean,
    val aiSelectedProvider: String? = null,
    val aiSelectedModel: String? = null,
)

@Serializable
data class SmeditAsmSearchMatch(
    val fileId: String,
    val displayName: String,
    val line: Int,
    val column: Int,
    val text: String,
)

@Serializable
data class SmeditDocumentationMatch(
    val path: String,
    val line: Int,
    val text: String,
)

@Serializable
data class SmeditDocumentationExcerpt(
    val path: String,
    val startLine: Int,
    val endLine: Int,
    val text: String,
)

@Serializable
data class SmeditProjectFileSummary(
    val path: String,
    val kind: String,
    val sizeBytes: Long,
    val lineCount: Int,
)

@Serializable
data class SmeditProjectFileMatch(
    val path: String,
    val line: Int,
    val column: Int,
    val text: String,
)

@Serializable
data class SmeditProjectFileExcerpt(
    val path: String,
    val startLine: Int,
    val endLine: Int,
    val text: String,
)

@Serializable
data class SmeditAsmFileSummary(
    val fileId: String,
    val displayName: String,
    val unsaved: Boolean,
    val lineCount: Int,
    val characterCount: Int,
)

@Serializable
data class SmeditAsmFileExcerpt(
    val fileId: String,
    val displayName: String,
    val unsaved: Boolean,
    val startLine: Int,
    val endLine: Int,
    val text: String,
)

@Serializable
data class SmeditAsmModuleSummary(
    val id: String,
    val title: String,
    val description: String? = null,
    val revision: String,
    val lineCount: Int,
    val enabled: Boolean? = null,
    val unsaved: Boolean = false,
)

@Serializable
data class SmeditAsmModuleExcerpt(
    val module: SmeditAsmModuleSummary,
    val startLine: Int,
    val endLine: Int,
    val text: String,
)

@Serializable
data class SmeditProjectChangeCategory(
    val category: String,
    val count: Int,
    val details: List<String> = emptyList(),
)

@Serializable
data class SmeditAsmSourceChangeSummary(
    val fileId: String,
    val kind: String,
    val title: String,
    val detail: String,
    val origin: String,
    val projectModule: Boolean,
    val enabled: Boolean,
    val savedOverride: Boolean,
    val unsaved: Boolean,
)

@Serializable
data class SmeditAsmAssetChangeSummary(
    val path: String,
    val kind: String,
    val title: String,
    val detail: String,
    val origin: String,
    val sizeBytes: Int,
    val changedBytes: Int,
    val managed: Boolean,
)

@Serializable
data class SmeditProjectChanges(
    val dirty: Boolean,
    val projectCategoryCount: Int,
    val projectChangeCount: Int,
    val categories: List<SmeditProjectChangeCategory>,
    val asmSources: List<SmeditAsmSourceChangeSummary> = emptyList(),
    val asmAssets: List<SmeditAsmAssetChangeSummary> = emptyList(),
    val warnings: List<String> = emptyList(),
)

@Serializable
data class SmeditValidationIssue(
    val severity: String,
    val category: String,
    val roomId: String? = null,
    val roomName: String,
    val message: String,
)

@Serializable
data class SmeditValidationReport(
    val roomCount: Int,
    val errorCount: Int,
    val warningCount: Int,
    val infoCount: Int,
    val truncated: Boolean,
    val issues: List<SmeditValidationIssue>,
)

@Serializable
data class SmeditResourceUsage(
    val resourceType: String,
    val resourceId: String,
    val usageType: String,
    val ownerType: String,
    val ownerId: String,
    val ownerName: String,
    val detail: String,
)

/** Semantic workspace reads implemented by desktop today and reusable by MCP/CLI adapters later. */
interface SmeditWorkspaceAccess {
    /** Opaque revision of live external workspace inputs, including unsaved source buffers. */
    fun mutationRevision(): String? = null
    fun workspaceSummary(): SmeditWorkspaceSummary
    fun rooms(): List<SmeditRoomSummary>
    fun room(roomId: Int): SmeditRoomDetails?
    fun roomRuntime(roomId: Int): SmeditRoomRuntimeDetails? = null
    fun roomStateGraph(roomId: Int): SmeditRoomStateGraphDetails? = null
    fun musicTracks(): List<SmeditMusicTrackSummary> = emptyList()
    fun musicTrack(
        identifier: String,
        channel: Int?,
        startTick: Int,
        endTickExclusive: Int,
        noteLimit: Int,
        commandLimit: Int,
    ): SmeditMusicTrackDetails? = null
    fun musicInstruments(identifier: String, instrumentIndices: Set<Int>): SmeditMusicInstrumentBankDetails? = null
    fun musicBank(track: String): SmeditMusicBank? = null
    fun soundPresets(track: String?, query: String, offset: Int, limit: Int, replaceSample: Int?): SmeditSoundPresets? = null
    fun patches(): List<SmeditPatchSummary>
    fun patch(identifier: String): SmeditPatchDetails?
    fun palettes(): List<SmeditPaletteSummary> = emptyList()
    fun palette(identifier: String): SmeditPaletteDetails? = null
    fun itemTypes(): List<SmeditItemType> = emptyList()
    fun roomItems(roomId: Int): SmeditRoomItemsDetails? = null
    fun roomObjects(roomId: Int): SmeditRoomObjectsDetails? = null
    fun roomEnemies(roomId: Int): SmeditRoomEnemiesDetails? = null
    fun roomScrolls(roomId: Int): SmeditRoomScrollsDetails? = null
    fun roomDoors(roomId: Int): SmeditRoomDoorsDetails? = null
    fun roomConnections(roomId: Int, destinationRoomId: Int?, limit: Int): SmeditRoomConnectionsDetails? = null
    fun explainRoomBuild(roomId: Int, stateId: String?, resource: String, index: Int): SmeditRoomBuildExplanation? = null
    fun explainTileBuild(roomId: Int, stateId: String?, x: Int, y: Int, layer: Int): SmeditTileBuildExplanation? = null
    fun roomTiles(
        roomId: Int,
        stateId: String?,
        coordinates: List<SmeditRoomTileCoordinate>,
    ): SmeditRoomTilesDetails? = null
    fun findRoomTiles(
        roomId: Int,
        stateId: String?,
        layer: Int,
        metatileIds: Set<Int>,
        paletteRows: Set<Int>,
        colorIndices: Set<Int>,
        colorsBgr555: Set<Int>,
        blockTypes: Set<Int>,
        btsValues: Set<Int>,
        limit: Int,
    ): SmeditRoomTileSearchDetails? = null
    fun tilesetMetatile(tileset: Int, metatileId: Int): SmeditMetatileDetails? = null
    fun editorSettings(): SmeditEditorSettingsSummary
    fun searchDocs(query: String, limit: Int): List<SmeditDocumentationMatch> = emptyList()
    fun readDoc(path: String, startLine: Int, maxLines: Int): SmeditDocumentationExcerpt? = null
    fun projectFiles(): List<SmeditProjectFileSummary> = emptyList()
    fun searchProjectFiles(query: String, limit: Int): List<SmeditProjectFileMatch> = emptyList()
    fun readProjectFile(path: String, startLine: Int, maxLines: Int): SmeditProjectFileExcerpt? = null
    fun asmFiles(): List<SmeditAsmFileSummary> = emptyList()
    fun readAsmFile(fileId: String, startLine: Int, maxLines: Int): SmeditAsmFileExcerpt? = null
    fun asmModules(): List<SmeditAsmModuleSummary> = emptyList()
    fun readAsmModule(id: String, startLine: Int, maxLines: Int): SmeditAsmModuleExcerpt? = null
    fun projectChanges(): SmeditProjectChanges = SmeditProjectChanges(false, 0, 0, emptyList())
    fun validateProject(limit: Int): SmeditValidationReport = SmeditValidationReport(0, 0, 0, 0, false, emptyList())
    fun findResourceUsages(resourceType: String, identifier: String, limit: Int): List<SmeditResourceUsage> = emptyList()
    fun searchAsm(query: String, limit: Int): List<SmeditAsmSearchMatch>
}

/**
 * Provider- and transport-neutral semantic tool registry. OpenAI, Claude, MCP,
 * CLI, and future web adapters should expose these definitions rather than
 * reaching into EditorState independently.
 */
class SmeditToolRegistry(
    private val access: SmeditWorkspaceAccess,
    private val previewMusic: ((planId: String, instrument: Int?, noteValue: Int) -> SmeditMusicPreview)? = null,
) {
    val definitions: List<SmeditToolDefinition> = listOf(
        SmeditToolDefinition(
            name = "get_workspace_summary",
            description = "Describe the currently open SMEDIT project or ROM, edit state, selected room, patches, and ASM workspace.",
            inputSchema = objectSchema(),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_rooms",
            description = "List rooms in the current ROM hack. Optionally filter by room name, hexadecimal room id, handle, or area.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Optional case-insensitive room filter."),
                    "limit" to integerSchema("Maximum rooms to return, from 1 through 100."),
                ),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "get_room",
            description = "Get effective metadata for one room, including dimensions, map position, every runtime state's condition and state fields, and every effective default or door-specific FX record.",
            inputSchema = objectSchema(
                properties = mapOf("room_id" to stringSchema("Room id in hexadecimal, such as 91F8, 0x91F8, or \$91F8.")),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "inspect_room_runtime",
            description = "Inspect one room as a joined runtime system in a single bounded call: selector priority and typed conditions, scalar fields and FX, shared resource identities, PLMs, enemies and GFX, initial scroll grids, doors, source ownership, and room-specific actionable problems. Use targeted tools for large tile data or before any index-based mutation.",
            inputSchema = objectSchema(
                properties = mapOf("room_id" to stringSchema("Room id in hexadecimal, such as 91F8, 0x91F8, or \$91F8.")),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "get_room_state_graph",
            description = "Inspect one room's ordered selector graph, complete typed condition trees, mandatory default fallthrough, executable-ASM predicates, stable state identities, and resource sharing across states. Use this before condition or order mutations.",
            inputSchema = objectSchema(
                properties = mapOf("room_id" to stringSchema("Room id in hexadecimal, such as 91F8, 0x91F8, or $91F8.")),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        *soundTools(),
        SmeditToolDefinition(
            name = "list_music_tracks",
            description = "List editable Super Metroid music arrangements with stable song-set/play-index ids, sound-bank identity, tempo, duration, and event counts. Use get_music_track before replacing or editing notes.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Optional case-insensitive track id, name, bank, or category filter."),
                    "song_set" to integerSchema("Optional song-set/sound-bank byte from 0 through 255.", 0, 255),
                    "limit" to integerSchema("Maximum tracks to return, from 1 through 100."),
                ),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "get_music_track",
            description = "Inspect music, master level and fades. Set both limits to 0 for a compact whole-track summary with revision, voice numbers, pitch and volume ranges and sound counts. Reinspect after any edit.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "track" to stringSchema("Stable track id such as 0C:05, or an exact unique track name."),
                    "channel" to integerSchema("Optional zero-based channel from 0 through 7. Omit for all eight channels.", 0, 7),
                    "start_tick" to integerSchema("Inclusive first tick to return. Defaults to 0.", 0, 80000),
                    "end_tick" to integerSchema("Exclusive last tick to return. Defaults to 80001.", 1, 80001),
                    "note_limit" to integerSchema("Maximum notes, default 200.", 0, 500),
                    "command_limit" to integerSchema("Maximum commands, default 100.", 0, 500),
                ),
                required = listOf("track"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "get_music_instruments",
            description = "Inspect the effective shared sound bank for one track. Returns instrument names and derived descriptions, exact raw CAS values, semantic ADSR/Gain/tuning controls, per-track usage, available sample/noise sources, and shared-bank scope. Use these exact values before edit_music_instruments.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "track" to stringSchema("Stable track id such as 18:0E, or an exact unique track name."),
                    "instrument_indices" to integerArraySchema("Optional instrument slots from 0 through 41. Omit to inspect all slots.", 0, 41),
                ),
                required = listOf("track"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_room_fx",
            description = "Inspect effective FX for every state of matching rooms in one call. Results preserve ordered door-specific records. Native liquid options are flow_left=0x01, bg_animate=0x02 (vertical BG2 shimmer), bg_liquid=0x04 (horizontal BG2 shimmer), large_tide=0x40, and small_tide=0x80. Tides are not required for BG shimmer.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Optional case-insensitive room id, name, handle, or area filter."),
                    "areas" to stringArraySchema("Optional case-insensitive area names, such as Crateria."),
                    "room_ids" to stringArraySchema("Optional hexadecimal room ids."),
                    "limit" to integerSchema("Maximum rooms to return, from 1 through 100."),
                ),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_patches",
            description = "List project patches and whether they are enabled. Optionally return only enabled or disabled patches.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "status" to enumSchema("Patch status filter.", listOf("all", "enabled", "disabled")),
                ),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "get_patch",
            description = "Get one patch and its provider-neutral configuration schema, including canonical field keys, ranges, defaults, choices, and current values.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "patch" to stringSchema("Patch id, config type, or exact patch name."),
                    "field_query" to stringSchema("Optional case-insensitive field key or label filter."),
                    "limit" to integerSchema("Maximum configuration fields to return, from 1 through 100."),
                ),
                required = listOf("patch"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_palettes",
            description = "List editable tileset and sprite palettes, including runtime roles and related boss tables. Use get_palette before proposing exact color changes. Kraid's assembled full-health preview uses its health-stage BG and OAM palettes, not only the base Kraid palette.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Optional case-insensitive id, name, description, kind, or category filter."),
                    "kind" to enumSchema("Optional palette kind.", listOf("all", "tileset", "sprite")),
                    "limit" to integerSchema("Maximum palettes to return, from 1 through 100."),
                ),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "get_palette",
            description = "Read one palette's current ordered colors in SNES BGR555 and #RRGGBB form, plus runtime usage, related palettes, source ownership, and shared-resource safety information.",
            inputSchema = objectSchema(
                properties = mapOf("palette" to stringSchema("Stable palette id from list_palettes, or an exact unique palette name.")),
                required = listOf("palette"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_item_types",
            description = "List vanilla and currently enabled custom item PLM variants that can be placed in rooms.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Optional case-insensitive item, variant, or PLM id filter."),
                    "limit" to integerSchema("Maximum item variants to return, from 1 through 100."),
                ),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_room_items",
            description = "Inspect effective item placements for every state of one room. Coordinates are zero-based 16x16 room-block coordinates.",
            inputSchema = objectSchema(
                properties = mapOf("room_id" to stringSchema("Room id in hexadecimal, such as 91F8, 0x91F8, or $91F8.")),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_room_objects",
            description = "Inspect every effective state-local PLM/object in one room. Returns ephemeral indices, exact compare-and-set fields, semantic categories, dedicated mutation guidance, and typed B703 scroll-trigger command streams. Reinspect after every object mutation.",
            inputSchema = objectSchema(
                properties = mapOf("room_id" to stringSchema("Room id in hexadecimal, such as 91F8, 0x91F8, or $91F8.")),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_room_enemies",
            description = "Inspect effective enemy populations, exact state-local compare-and-set indices, kill quotas, and paired GFX/VRAM entries for every state of one room.",
            inputSchema = objectSchema(
                properties = mapOf("room_id" to stringSchema("Room id in hexadecimal, such as 91F8, 0x91F8, or $91F8.")),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_room_scrolls",
            description = "Inspect each room state's effective initial Red/Blue/Green screen-scroll grid, named camera presets and camera-owned trigger areas. Ordinary scroll-trigger PLM commands are inspected separately.",
            inputSchema = objectSchema(
                properties = mapOf("room_id" to stringSchema("Room id in hexadecimal, such as 91F8, 0x91F8, or $91F8.")),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_room_doors",
            description = "Inspect every door-list slot, compare-and-set fields, stable identity, destination, shared consumers, elevator placeholders, and starting-camera policy with resolved state grids or a problem explanation.",
            inputSchema = objectSchema(
                properties = mapOf("room_id" to stringSchema("Room id in hexadecimal, such as 91F8, 0x91F8, or $91F8.")),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "inspect_room_connections",
            description = "Read current incoming/outgoing room links and optionally find the fewest known directed door transitions to another room. Includes project and live managed source edits, missing-data warnings and reverse room links. Topology only, not playability or reciprocal-door proof. Never builds or changes selection. Use list_room_doors before mutations.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Source room id in hexadecimal."),
                    "destination_room_id" to stringSchema("Optional hexadecimal destination for a directed route search."),
                    "limit" to integerSchema("Maximum entries per incoming, outgoing, route and problem list. Defaults to 30.", 1, 100),
                ),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "explain_room_build",
            description = "Compare a door, PLM, enemy or FX row across working, saved and last desktop build. Includes counts, ownership, source location and verified record address. Read only.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Room id in hexadecimal."),
                    "state_id" to stringSchema("Stable state id. Omit for the default state."),
                    "resource" to enumSchema("Ordered room table.", listOf("doors", "plms", "enemies", "fx")),
                    "index" to integerSchema("Zero-based row, default 0. Compare the same list position in each revision.", 0, 255),
                ),
                required = listOf("room_id", "resource"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "explain_tile_build",
            description = "Compare one room block in working, saved and last built data. Includes layout ownership, source line (one-based), shared states, target exclusions, freshness, and compressed level location. Read only. Never starts a build.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Room id in hexadecimal."),
                    "state_id" to stringSchema("Stable state id. Omit for the default state."),
                    "x" to integerSchema("Zero-based block column.", 0, 255),
                    "y" to integerSchema("Zero-based block row.", 0, 255),
                    "layer" to integerSchema("Layer 1 (default) or embedded Layer 2.", 1, 2),
                ),
                required = listOf("room_id", "x", "y"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "inspect_room_tiles",
            description = "Decode exact effective room blocks for one state. Returns block word/type/BTS, room flips, all four 8x8 metatile words, tile sources, palette rows, used color indices, and current project BGR555/RGB colors. Optional pixel_x/pixel_y samples the exact rendered color within a 16x16 block. Use this instead of guessing which palette ramp a visible tile uses.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Room id in hexadecimal."),
                    "state_id" to stringSchema("Optional stable state id. Omit to inspect the default state."),
                    "coordinates" to roomTileCoordinatesSchema(),
                ),
                required = listOf("room_id", "coordinates"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "find_room_tiles",
            description = "Search every effective block in one room state by metatile id, palette row, used 4bpp color index, exact current BGR555 color, block type, or BTS. Filters from different categories are combined with AND. Use the returned coordinates with inspect_room_tiles for full decoding.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Room id in hexadecimal."),
                    "state_id" to stringSchema("Optional stable state id. Omit to search the default state."),
                    "layer" to integerSchema("Room layer: 1 or 2.", 1, 2),
                    "metatile_ids" to integerArraySchema("Optional metatile ids from 0 through 1023.", 0, 0x3FF),
                    "palette_rows" to integerArraySchema("Optional palette rows from 0 through 7.", 0, 7),
                    "color_indices" to integerArraySchema("Optional used 4bpp color indices from 0 through 15.", 0, 15),
                    "colors_bgr555" to integerArraySchema("Optional exact current SNES BGR555 colors from 0 through 32767.", 0, 0x7FFF),
                    "block_types" to integerArraySchema("Optional Layer 1 block types from 0 through 15.", 0, 15),
                    "bts_values" to integerArraySchema("Optional Layer 1 BTS bytes from 0 through 255.", 0, 255),
                    "limit" to integerSchema("Maximum returned coordinates, from 1 through 100.", 1, 100),
                ),
                required = listOf("room_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "get_tileset_metatile",
            description = "Decode one tileset metatile definition, including all four 8x8 tile words, source tables, palette rows, used color indices, and exact current project colors. Tileset metatiles are shared assets; this read does not imply that changing one room block changes the definition.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "tileset" to integerSchema("Tileset id from 0 through 28.", 0, 28),
                    "metatile_id" to integerSchema("Metatile id from 0 through 1023.", 0, 0x3FF),
                ),
                required = listOf("tileset", "metatile_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "get_editor_settings",
            description = "Read non-secret global SMEDIT preferences. API credentials are never exposed.",
            inputSchema = objectSchema(),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "search_docs",
            description = "Search SMEDIT's curated ROM, editor, boss, sound, validation, and ASM-workflow documentation. Use this for implementation constraints and engine behavior instead of guessing.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Non-empty documentation search terms."),
                    "limit" to integerSchema("Maximum matches to return, from 1 through 100."),
                ),
                required = listOf("query"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "read_doc",
            description = "Read a bounded line range from a SMEDIT documentation file returned by search_docs. Paths are restricted to the curated docs tree.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "path" to stringSchema("Documentation path returned by search_docs, such as rom/write_safety.md."),
                    "start_line" to integerSchema("First one-based line to read, from 1 through 100000.", 1, 100000),
                    "max_lines" to integerSchema("Maximum lines to return, from 1 through 200.", 1, 200),
                ),
                required = listOf("path"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_project_files",
            description = "List readable text files stored beside the open project, including its README and project-specific notes. Binary ROMs, save states, images, hidden files, and the raw .smedit project payload are excluded.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Optional case-insensitive path filter."),
                    "limit" to integerSchema("Maximum files to return, from 1 through 100."),
                ),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "search_project_files",
            description = "Search readable project-local README, documentation, and configuration text. This complements curated search_docs with hack-specific intent and constraints.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Non-empty case-insensitive literal text to find."),
                    "limit" to integerSchema("Maximum matches to return, from 1 through 100."),
                ),
                required = listOf("query"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "read_project_file",
            description = "Read a bounded line range from a project-local text file returned by list_project_files or search_project_files.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "path" to stringSchema("Project-relative path returned by a project-file tool, such as README.md."),
                    "start_line" to integerSchema("First one-based line to read, from 1 through 100000.", 1, 100000),
                    "max_lines" to integerSchema("Maximum lines to return, from 1 through 200.", 1, 200),
                ),
                required = listOf("path"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_asm_files",
            description = "List source files in the loaded ASM workspace with live unsaved-buffer status and bounded size metadata.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Optional case-insensitive file id or display-name filter."),
                    "limit" to integerSchema("Maximum files to return, from 1 through 100."),
                ),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "read_asm_file",
            description = "Read a bounded line range from one ASM file. Live unsaved editor text takes precedence over saved source.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "file_id" to stringSchema("Exact ASM file id returned by list_asm_files or search_asm."),
                    "start_line" to integerSchema("First one-based line to read, from 1 through 100000.", 1, 100000),
                    "max_lines" to integerSchema("Maximum lines to return, from 1 through 200.", 1, 200),
                ),
                required = listOf("file_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "search_asm",
            description = "Search the loaded ASM workspace, including live unsaved editor buffers, for literal source text.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to stringSchema("Non-empty literal source text to find."),
                    "limit" to integerSchema("Maximum matches to return, from 1 through 100."),
                ),
                required = listOf("query"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "list_asm_modules",
            description = "List bundled ASM modules, locally saved library modules, and installed project modules. The id starts with bundled/, library/, or project/.",
            inputSchema = objectSchema(properties = mapOf(
                "query" to stringSchema("Optional filter for module id, title, or description."),
                "limit" to integerSchema("Maximum modules to return, from 1 through 100."),
            )),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "read_asm_module",
            description = "Read a bounded source excerpt and revision of a bundled, library, or project module. Reads include the current editor draft.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "module_id" to stringSchema("Exact module id from list_asm_modules."),
                    "start_line" to integerSchema("First one-based line, from 1 through 100000.", 1, 100000),
                    "max_lines" to integerSchema("Maximum lines to read, from 1 through 200.", 1, 200),
                ),
                required = listOf("module_id"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "write_asm_module",
            description = "Stage a new library/project module or one exact text replacement for approval. Project creations start disabled and project edits go to the shared ASM draft. Copy bundled source with copy_asm_module before editing it.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "module_id" to stringSchema("Existing library/ or project/ id, or a new id ending in .asm."),
                    "source" to stringSchema("Complete new module source. Only for creation."),
                    "expected_revision" to stringSchema("Current revision from read_asm_module. Required for edits."),
                    "find" to stringSchema("Exact, non-empty source text occurring once. Required for edits."),
                    "replacement" to stringSchema("Text replacing find. An empty string removes the match."),
                ),
                required = listOf("module_id"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "copy_asm_module",
            description = "Stage a copy of a bundled, saved, or project module into a new saved library entry or disabled project module. The full source and its inline dependencies accompany the copy.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "source_id" to stringSchema("Exact module id from list_asm_modules."),
                    "expected_revision" to stringSchema("Source revision from read_asm_module."),
                    "module_id" to stringSchema("New library/ or project/ id ending in .asm."),
                ),
                required = listOf("source_id", "expected_revision", "module_id"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "get_project_changes",
            description = "Inventory current semantic project edits plus saved and unsaved ASM source/asset changes without returning unbounded raw diffs.",
            inputSchema = objectSchema(),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "validate_project",
            description = "Run SMEDIT's ROM-wide project validator and return bounded errors, warnings, and informational findings before export.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "limit" to integerSchema("Maximum validation issues to return, from 1 through 100."),
                ),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "find_resource_usages",
            description = "Find bounded semantic consumers of a room, music track, tileset palette, patch/custom item, or literal ASM resource before changing a shared dependency.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "resource_type" to enumSchema(
                        "Resource identity kind. auto recognizes common room, track, palette, and patch ids.",
                        listOf("auto", "room", "music_track", "palette", "patch", "asm_text"),
                    ),
                    "identifier" to stringSchema("Stable id or exact name, such as 91F8, 18:05, tileset:9, environmental_damage, or an ASM label."),
                    "limit" to integerSchema("Maximum usages to return, from 1 through 100."),
                ),
                required = listOf("identifier"),
            ),
            effect = SmeditToolEffect.READ_ONLY,
        ),
        SmeditToolDefinition(
            name = "create_room",
            description = "Stage a project-owned room for approval. Omit both map coordinates to find empty space. One screen is 16x16 blocks. Seed terrain and embedded L2 with regions, or reuse a library_background from a matching tileset instead of embedded L2. Default None FX, blue scrolls, automatic map outline, no objects, enemies or doors.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "name" to stringSchema("New room display name; SMEDIT derives a unique handle."),
                    "area" to integerSchema("Area index: 0=Crateria, 1=Brinstar, 2=Norfair, 3=Wrecked Ship, 4=Maridia, 5=Tourian, 6=Ceres.", 0, 6),
                    "map_x" to integerSchema("Left room-coordinate column on the 64-wide area map.", 0, 63),
                    "map_y" to integerSchema("Top room-coordinate row on the engine-safe 31-row area map.", 0, 30),
                    "width" to integerSchema("Room width in screens.", 1, 16),
                    "height" to integerSchema("Room height in screens.", 1, 16),
                    "tileset" to integerSchema("Initial tileset id. Match the donor for the same graphics.", 0, 28),
                    "library_background" to roomLibraryBackgroundSchema(),
                    "regions" to roomRegionsSchema(),
                ),
                required = listOf("name", "area", "width", "height", "tileset"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "clone_room",
            description = "Stage a new project-owned room cloned from one explicit effective source state. First call get_room_state_graph and copy the complete ordered state ids and source condition. The clone receives one default state, not the full source graph. Effective layout/scalars/default FX/objects/scroll commands/enemies/GFX/initial scrolls/background pointers are copied; save stations and door-selected FX are not. Optional outgoing doors become independent DoorDefs, while incoming or reciprocal doors are never created.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "source_room_id" to stringSchema("Source room id in hexadecimal."),
                    "source_state_id" to stringSchema("Exact source state id from get_room_state_graph."),
                    "expected_state_ids" to stringArraySchema("Complete current ordered source state-id list from get_room_state_graph."),
                    "expected_source_condition" to stateConditionSchema("Complete current typed condition of the source state."),
                    "name" to stringSchema("New room display name; SMEDIT derives a unique handle."),
                    "area" to integerSchema("Destination area index: 0=Crateria through 6=Ceres.", 0, 6),
                    "map_x" to integerSchema("Left destination room-coordinate column.", 0, 63),
                    "map_y" to integerSchema("Top destination room-coordinate row.", 0, 30),
                    "copy_doors" to booleanSchema("Copy outgoing connections into independent DoorDefs. Defaults to true."),
                ),
                required = listOf(
                    "source_room_id", "source_state_id", "expected_state_ids", "expected_source_condition",
                    "name", "area", "map_x", "map_y",
                ),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "set_room_music",
            description = "Stage a room-music change for explicit user approval. This never applies the change itself. Empty room_ids means every room. By default SMEDIT protects rooms whose runtime states use distinct music, rooms with state-specific project music edits, and all of Tourian because its Metroid/boss/cutscene sounds depend on native song instruments. The two safety classes require separate explicit overrides.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "music_data" to integerSchema("Music data/song-set byte, from 0 through 255.", 0, 255),
                    "music_track" to integerSchema("Music track/play-index byte, from 0 through 255.", 0, 255),
                    "room_ids" to stringArraySchema("Optional hexadecimal room ids. An empty array targets all rooms."),
                    "exclude_room_ids" to stringArraySchema("Optional hexadecimal room ids to exclude."),
                    "exclude_areas" to stringArraySchema("Optional case-insensitive area names to exclude, such as Ceres."),
                    "overwrite_special_state_music" to booleanSchema(
                        "Explicit opt-in to overwrite distinct boss/event/state-specific music. Defaults to false.",
                    ),
                    "overwrite_audio_sensitive_music" to booleanSchema(
                        "Explicit opt-in to overwrite Tourian's song-dependent music. This can glitch Metroid/boss/cutscene sounds or deadlock door transitions. Defaults to false.",
                    ),
                ),
                required = listOf("music_data", "music_track"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "set_room_state_fields",
            description = "Stage exact scalar changes to one stable room state for explicit approval. Use get_room first. Only fields named in update_fields are changed; sibling states and unmentioned fields are preserved. Music changes in Tourian require overwrite_audio_sensitive_music=true because native enemy, boss, and cutscene sounds depend on the Tourian song instruments.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_id" to stringSchema("Exact stable state id returned by get_room."),
                    "update_fields" to enumArraySchema(
                        "Exact state fields to modify. List only fields intentionally requested.",
                        listOf("tileset", "music_data", "music_track", "bg_scrolling"),
                    ),
                    "tileset" to integerSchema("Optional tileset id from 0 through 28.", 0, 28),
                    "music_data" to integerSchema("Optional music data/song-set byte from 0 through 255.", 0, 255),
                    "music_track" to integerSchema("Optional music track/play-index byte from 0 through 255.", 0, 255),
                    "bg_scrolling" to integerSchema("Optional Layer 2 scrolling word from 0 through 65535.", 0, 0xFFFF),
                    "overwrite_audio_sensitive_music" to booleanSchema(
                        "Explicit opt-in to change music in Tourian. This can glitch Metroid/boss/cutscene sounds or deadlock door transitions. Defaults to false.",
                    ),
                ),
                required = listOf("room_id", "state_id", "update_fields"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "set_room_state_condition",
            description = "Stage complete replacement of one non-default typed room-state condition for approval. First call get_room_state_graph, then copy the complete expected condition tree. Authored executable ASM predicates and the mandatory default fallthrough are intentionally excluded.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_id" to stringSchema("Exact stable state id from get_room_state_graph."),
                    "expected_condition" to stateConditionSchema("Complete current typed condition tree from get_room_state_graph."),
                    "condition" to stateConditionSchema("Complete replacement typed condition tree."),
                ),
                required = listOf("room_id", "state_id", "expected_condition", "condition"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "add_room_state",
            description = "Stage creation of one conditional room state for approval by cloning an exact template state's effective scalar fields, FX, layout, PLMs, enemies/GFX, initial scrolls, background, X-ray, and state-local command streams. First call get_room_state_graph and copy its complete ordered state ids plus the template's complete current typed condition. The new state retains the template's resource-sharing topology and normal copy-on-write behavior.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "template_state_id" to stringSchema("Exact template state id from get_room_state_graph."),
                    "expected_state_ids" to stringArraySchema("Complete current ordered state-id list from get_room_state_graph."),
                    "expected_template_condition" to stateConditionSchema("Complete current typed condition of the template state."),
                    "condition" to stateConditionSchema("Complete non-default typed condition for the new state."),
                ),
                required = listOf("room_id", "template_state_id", "expected_state_ids", "expected_template_condition", "condition"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "duplicate_room_state",
            description = "Stage duplication of one exact room state for approval. This is an explicit clone operation: all effective state content is copied, shared resource identities stay linked to the source state, and the duplicate receives the supplied non-default condition. First call get_room_state_graph and copy the complete current order and source condition.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "source_state_id" to stringSchema("Exact state id to duplicate from get_room_state_graph."),
                    "expected_state_ids" to stringArraySchema("Complete current ordered state-id list from get_room_state_graph."),
                    "expected_source_condition" to stateConditionSchema("Complete current typed condition of the source state."),
                    "condition" to stateConditionSchema("Complete non-default typed condition for the duplicate."),
                ),
                required = listOf("room_id", "source_state_id", "expected_state_ids", "expected_source_condition", "condition"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "delete_room_state",
            description = "Stage deletion of one exact non-default room state for approval. First call get_room_state_graph and copy the complete current order and target condition. Shared resources used by surviving states are preserved; resources unique to the deleted state become unreferenced and are cleaned by the normal room-state lifecycle. The mandatory default state cannot be deleted.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_id" to stringSchema("Exact non-default state id from get_room_state_graph."),
                    "expected_state_ids" to stringArraySchema("Complete current ordered state-id list from get_room_state_graph."),
                    "expected_condition" to stateConditionSchema("Complete current typed condition of the state being deleted."),
                ),
                required = listOf("room_id", "state_id", "expected_state_ids", "expected_condition"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "reorder_room_states",
            description = "Stage replacement of one room's complete selector order for approval. Copy expected_state_ids from get_room_state_graph. The same identities must appear exactly once and the mandatory default state must remain last; order changes priority because the first true condition wins.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "expected_state_ids" to stringArraySchema("Complete current ordered state-id list from get_room_state_graph."),
                    "state_ids" to stringArraySchema("Complete replacement order containing the same state ids exactly once."),
                ),
                required = listOf("room_id", "expected_state_ids", "state_ids"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "configure_patch",
            description = "Stage enabling, disabling, or configuring one existing patch for explicit user approval. Use get_patch first and send canonical configuration keys. This never applies the change itself.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "patch" to stringSchema("Patch id, config type, or exact patch name."),
                    "enabled" to booleanSchema("Optional requested enabled state."),
                    "values" to integerMapSchema("Optional configuration values keyed by canonical get_patch field keys."),
                ),
                required = listOf("patch"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "set_room_fx",
            description = "Stage partial default-FX changes for explicit approval, preserving door-specific variants and every field not named in update_fields. Empty room_ids and areas target all rooms. Conditional boss/event states, ASM-managed FX, unreadable graphs, and runtime-indexed Mother Brain FX are protected by default. Inspect with list_room_fx when selecting exact states. For an invisible lava heat shimmer set update_fields=[\"fx_type\",\"liquid_surface_start\",\"liquid_surface_new\",\"liquid_options\"], fx_type=2, both heights=65535, and liquid_options=[\"bg_animate\"]; do not add a tide.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "update_fields" to enumArraySchema(
                        "Exact FX fields to modify. List only fields intentionally requested; supplied values for fields absent from this list are ignored.",
                        listOf(
                            "fx_type", "liquid_surface_start", "liquid_surface_new", "liquid_speed", "liquid_delay",
                            "fx_bit_a", "fx_bit_b", "fx_bit_c", "liquid_options", "palette_fx_bitflags",
                            "tile_anim_bitflags", "palette_blend",
                        ),
                    ),
                    "room_ids" to stringArraySchema("Optional hexadecimal room ids."),
                    "areas" to stringArraySchema("Optional case-insensitive area names."),
                    "exclude_room_ids" to stringArraySchema("Optional hexadecimal room ids to exclude."),
                    "exclude_areas" to stringArraySchema("Optional case-insensitive area names to exclude."),
                    "state_ids" to stringArraySchema("Optional stable state ids from get_room/list_room_fx. State ids repeat by room and filter within every selected room."),
                    "state_targets" to stringArraySchema("Optional exact room/state pairs such as 0x91F8:state-2. Use this instead of state_ids for a reviewed cross-room subset."),
                    "only_if_fx_types" to integerArraySchema("Optional compare-and-set filter of current native FX types; 0 means None.", 0, 0x2C),
                    "include_conditional_states" to booleanSchema("Explicit opt-in to edit non-default boss/event/door/equipment states. Defaults to false."),
                    "fx_type" to integerSchema("Optional native FX dispatch offset: even values from 0 through 44; 2=Lava, 4=Acid, 6=Water.", 0, 0x2C),
                    "liquid_surface_start" to integerSchema("Optional starting liquid height word; 65535 keeps the visible liquid off-screen.", 0, 0xFFFF),
                    "liquid_surface_new" to integerSchema("Optional target liquid height word; 65535 keeps the visible liquid off-screen.", 0, 0xFFFF),
                    "liquid_speed" to integerSchema("Optional signed 16-bit/8.8 speed stored as an unsigned word.", 0, 0xFFFF),
                    "liquid_delay" to integerSchema("Optional movement delay byte.", 0, 0xFF),
                    "fx_bit_a" to integerSchema("Optional native rendering-control byte.", 0, 0xFF),
                    "fx_bit_b" to integerSchema("Optional native layer-priority byte.", 0, 0xFF),
                    "fx_bit_c" to integerSchema("Optional raw liquid-options byte. If liquid_options is also provided, the semantic liquid_options list takes precedence.", 0, 0xFF),
                    "liquid_options" to enumArraySchema(
                        "Optional exact semantic liquid-options list. Takes precedence over fx_bit_c; unspecified options are cleared.",
                        listOf("flow_left", "bg_animate", "bg_liquid", "large_tide", "small_tide"),
                    ),
                    "palette_fx_bitflags" to integerSchema("Optional palette-FX flags byte.", 0, 0xFF),
                    "tile_anim_bitflags" to integerSchema("Optional animated-tile flags byte.", 0, 0xFF),
                    "palette_blend" to integerSchema("Optional palette-blend byte.", 0, 0xFF),
                ),
                required = listOf("update_fields"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "set_palette_colors",
            description = "Stage exact partial color changes to one or more tileset or sprite palettes in one atomic approval. Use get_palette first. Always send palette_edits, including for one palette. Include exactly one entry per unique palette id and combine every row/index for that palette in its changes array. SMEDIT merges repeated entries with compatible indices. Each index is row * colors_per_row + column using that palette's reported width. Unmentioned colors in explicit targets are preserved. Ridley's inherited entrance fades update when their header colors change. Include a fade target to preserve specified colors during a header change. Sprite and boss preview caches refresh after approval.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "palette_edits" to paletteEditsSchema(),
                ),
                required = listOf("palette_edits"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "place_item",
            description = "Stage placement of one item at zero-based 16x16 room-block coordinates for explicit approval. Use list_item_types and list_room_items first. all_states targets every current runtime state; single_state requires an exact stable state_id.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "plm_id" to integerSchema("Item PLM id returned by list_item_types.", 1, 0xFFFF),
                    "x" to integerSchema("Zero-based room-block X coordinate.", 0, 255),
                    "y" to integerSchema("Zero-based room-block Y coordinate.", 0, 255),
                    "state_scope" to enumSchema("Whether the item belongs to every state or one state.", listOf("all_states", "single_state")),
                    "state_id" to stringSchema("Exact stable state id from get_room/list_room_items; required for single_state."),
                    "item_parameter" to integerSchema("Optional explicit item collection-bit parameter. Omit to allocate a safe unused project value.", 1, 0x1FF),
                ),
                required = listOf("room_id", "plm_id", "x", "y", "state_scope"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "edit_room_item",
            description = "Stage an exact item move, type/parameter update, or removal for approval. First call list_room_items, then copy the complete expected item identity into the expected_* fields. For remove, omit plm_id, x, y, and item_parameter. all_states requires that exact item in every state and changes them atomically. To restore the original room pickups, use restore_room_defaults.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "operation" to enumSchema("Item edit operation.", listOf("update", "remove")),
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_scope" to enumSchema("Whether to edit every matching state or exactly one state.", listOf("all_states", "single_state")),
                    "state_id" to stringSchema("Exact stable state id; required for single_state."),
                    "expected_plm_id" to integerSchema("Exact current item PLM id from list_room_items.", 1, 0xFFFF),
                    "expected_x" to integerSchema("Exact current zero-based room-block X coordinate.", 0, 255),
                    "expected_y" to integerSchema("Exact current zero-based room-block Y coordinate.", 0, 255),
                    "expected_item_parameter" to integerSchema("Exact current collection-bit parameter.", 0, 0xFFFF),
                    "plm_id" to integerSchema("Optional replacement item PLM id returned by list_item_types.", 1, 0xFFFF),
                    "x" to integerSchema("Optional replacement zero-based room-block X coordinate.", 0, 255),
                    "y" to integerSchema("Optional replacement zero-based room-block Y coordinate.", 0, 255),
                    "item_parameter" to integerSchema("Optional replacement collection-bit parameter.", 1, 0x1FF),
                ),
                required = listOf(
                    "operation", "room_id", "state_scope", "expected_plm_id", "expected_x", "expected_y",
                    "expected_item_parameter",
                ),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "add_room_object",
            description = "Stage one generic PLM/object addition in one exact room state for approval. Item PLMs, save stations, and B703 scroll triggers are rejected because their dedicated workflows coordinate collection flags, spawn records, or typed command streams.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_id" to stringSchema("Exact stable state id from list_room_objects."),
                    "plm_id" to integerSchema("Native PLM id from 1 through 65535.", 1, 0xFFFF),
                    "x" to integerSchema("Zero-based room-block X coordinate.", 0, 255),
                    "y" to integerSchema("Zero-based room-block Y coordinate.", 0, 255),
                    "parameter" to integerSchema("Native PLM parameter word.", 0, 0xFFFF),
                ),
                required = listOf("room_id", "state_id", "plm_id", "x", "y", "parameter"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "edit_room_object",
            description = "Stage an exact generic PLM/object update or removal in one room state. First call list_room_objects and copy its state-local index plus all four expected fields. Item PLMs, save stations, and scroll triggers remain owned by their dedicated workflows.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "operation" to enumSchema("Object edit operation.", listOf("update", "remove")),
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_id" to stringSchema("Exact stable state id from list_room_objects."),
                    "object_index" to integerSchema("Exact state-local object index from list_room_objects.", 0, 255),
                    "expected_plm_id" to integerSchema("Exact current PLM id.", 1, 0xFFFF),
                    "expected_x" to integerSchema("Exact current room-block X coordinate.", 0, 255),
                    "expected_y" to integerSchema("Exact current room-block Y coordinate.", 0, 255),
                    "expected_parameter" to integerSchema("Exact current parameter word.", 0, 0xFFFF),
                    "plm_id" to integerSchema("Optional replacement PLM id.", 1, 0xFFFF),
                    "x" to integerSchema("Optional replacement room-block X coordinate.", 0, 255),
                    "y" to integerSchema("Optional replacement room-block Y coordinate.", 0, 255),
                    "parameter" to integerSchema("Optional replacement parameter word.", 0, 0xFFFF),
                ),
                required = listOf(
                    "operation", "room_id", "state_id", "object_index", "expected_plm_id", "expected_x",
                    "expected_y", "expected_parameter",
                ),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "set_room_scroll_trigger_commands",
            description = "Stage replacement of one B703 scroll trigger's complete typed command stream in one exact state. This does not modify the room-entry Red/Blue/Green grid. First call list_room_objects and copy the trigger index, all four object fields, and the complete expected command list.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_id" to stringSchema("Exact stable state id from list_room_objects."),
                    "object_index" to integerSchema("Exact state-local B703 object index from list_room_objects.", 0, 255),
                    "expected_plm_id" to integerSchema("Must be the exact current B703 PLM id.", 1, 0xFFFF),
                    "expected_x" to integerSchema("Exact current room-block X coordinate.", 0, 255),
                    "expected_y" to integerSchema("Exact current room-block Y coordinate.", 0, 255),
                    "expected_parameter" to integerSchema("Exact current parameter word.", 0, 0xFFFF),
                    "expected_commands" to scrollTriggerCommandsSchema("Complete current command list from list_room_objects."),
                    "commands" to scrollTriggerCommandsSchema("Complete replacement command list. Values are 0=Red, 1=Blue, and 2=Green."),
                ),
                required = listOf(
                    "room_id", "state_id", "object_index", "expected_plm_id", "expected_x", "expected_y",
                    "expected_parameter", "expected_commands", "commands",
                ),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "add_room_enemy",
            description = "Stage one enemy placement in one exact room state for approval. SMEDIT validates the 32-actor limit and automatically pairs a safe GFX/VRAM entry when the species needs one.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_id" to stringSchema("Exact stable state id from list_room_enemies."),
                    "enemy_id" to integerSchema("Enemy species header pointer in bank \$A0.", 0x8000, 0xFFC0),
                    "x" to integerSchema("Native pixel X word.", 0, 0xFFFF),
                    "y" to integerSchema("Native pixel Y word.", 0, 0xFFFF),
                    "init_param" to integerSchema("Optional initialization/orientation word. Defaults to 0.", 0, 0xFFFF),
                    "properties" to integerSchema("Optional enemy properties word. Defaults to 0x2800.", 0, 0xFFFF),
                    "extra1" to integerSchema("Optional enemy-specific extra-properties word. Defaults to 0.", 0, 0xFFFF),
                    "extra2" to integerSchema("Optional enemy-specific parameter 1 word. Defaults to 0.", 0, 0xFFFF),
                    "extra3" to integerSchema("Optional enemy-specific parameter 2 word. Defaults to 0.", 0, 0xFFFF),
                ),
                required = listOf("room_id", "state_id", "enemy_id", "x", "y"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "edit_room_enemy",
            description = "Stage an exact enemy update or removal for approval. First call list_room_enemies and copy enemy_index plus all eight expected words. Indices are state-local and must be reinspected after every mutation.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "operation" to enumSchema("Enemy edit operation.", listOf("update", "remove")),
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_id" to stringSchema("Exact stable state id from list_room_enemies."),
                    "enemy_index" to integerSchema("Exact state-local enemy index from list_room_enemies.", 0, 31),
                    "expected_enemy_id" to integerSchema("Exact current species word.", 0x8000, 0xFFC0),
                    "expected_x" to integerSchema("Exact current X word.", 0, 0xFFFF),
                    "expected_y" to integerSchema("Exact current Y word.", 0, 0xFFFF),
                    "expected_init_param" to integerSchema("Exact current initialization word.", 0, 0xFFFF),
                    "expected_properties" to integerSchema("Exact current properties word.", 0, 0xFFFF),
                    "expected_extra1" to integerSchema("Exact current extra-properties word.", 0, 0xFFFF),
                    "expected_extra2" to integerSchema("Exact current parameter 1 word.", 0, 0xFFFF),
                    "expected_extra3" to integerSchema("Exact current parameter 2 word.", 0, 0xFFFF),
                    "x" to integerSchema("Optional replacement X word.", 0, 0xFFFF),
                    "y" to integerSchema("Optional replacement Y word.", 0, 0xFFFF),
                    "init_param" to integerSchema("Optional replacement initialization word.", 0, 0xFFFF),
                    "properties" to integerSchema("Optional replacement properties word.", 0, 0xFFFF),
                    "extra1" to integerSchema("Optional replacement extra-properties word.", 0, 0xFFFF),
                    "extra2" to integerSchema("Optional replacement parameter 1 word.", 0, 0xFFFF),
                    "extra3" to integerSchema("Optional replacement parameter 2 word.", 0, 0xFFFF),
                ),
                required = listOf(
                    "operation", "room_id", "state_id", "enemy_index", "expected_enemy_id", "expected_x", "expected_y",
                    "expected_init_param", "expected_properties", "expected_extra1", "expected_extra2", "expected_extra3",
                ),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "set_room_scrolls",
            description = "Stage exact state-local initial screen-scroll changes for approval. First call list_room_scrolls and copy each state id, coordinate, and expected value. Multiple states/cells are atomic; shared grids are safely forked when only some consumers change.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "scroll_edits" to roomScrollEditsSchema(),
                ),
                required = listOf("room_id", "scroll_edits"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "edit_room_door",
            description = "Stage an exact field edit of one existing door connection for approval. First call list_room_doors and copy its index, identity, DoorDef pointer, and every expected native field. Structural add/remove, elevator-routing placeholders, and shared native DoorDefs are intentionally excluded.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Source room id in hexadecimal."),
                    "door_index" to integerSchema("Exact zero-based door-list index from list_room_doors.", 0, 15),
                    "door_identity" to integerSchema("Exact stable declaration identity from list_room_doors.", 0, 0xFFFF),
                    "expected_door_def_pointer" to integerSchema("Exact current DoorDef pointer from list_room_doors; zero is valid for relocatable authored doors.", 0, 0xFFFF),
                    "expected_destination_room_id" to stringSchema("Exact current destination room id from list_room_doors."),
                    "expected_bitflag" to integerSchema("Exact current native direction/flag word.", 0, 0xFFFF),
                    "expected_door_cap_code" to integerSchema("Exact current packed door-cap coordinate word.", 0, 0xFFFF),
                    "expected_screen_x" to integerSchema("Exact current destination screen X byte.", 0, 255),
                    "expected_screen_y" to integerSchema("Exact current destination screen Y byte.", 0, 255),
                    "expected_distance_from_door" to integerSchema("Exact current spawn-distance word.", 0, 0xFFFF),
                    "expected_entry_code" to integerSchema("Exact current arrival-ASM pointer word.", 0, 0xFFFF),
                    "destination_room_id" to stringSchema("Optional replacement destination room id."),
                    "bitflag" to integerSchema("Optional replacement native direction/flag word. High-byte values 0–11 encode travel and closure; low bits include cross-area/elevator flags.", 0, 0xFFFF),
                    "door_cap_code" to integerSchema("Optional replacement packed door-cap coordinate word.", 0, 0xFFFF),
                    "screen_x" to integerSchema("Optional replacement destination screen X byte.", 0, 255),
                    "screen_y" to integerSchema("Optional replacement destination screen Y byte.", 0, 255),
                    "distance_from_door" to integerSchema("Optional replacement spawn-distance word.", 0, 0xFFFF),
                    "entry_code" to integerSchema("Optional replacement arrival-ASM pointer: zero or \$8000–\$FFFE. Symbolic managed arrivals cannot be replaced through this numeric field.", 0, 0xFFFF),
                ),
                required = listOf(
                    "room_id", "door_index", "door_identity", "expected_door_def_pointer",
                    "expected_destination_room_id", "expected_bitflag", "expected_door_cap_code",
                    "expected_screen_x", "expected_screen_y", "expected_distance_from_door", "expected_entry_code",
                ),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "set_room_tiles",
            description = "Stage room blocks for approval. Choose regions for copy, tile and fill, tile_edits for individual blocks, or library_background to reuse a matching library program while keeping the current motion and embedded plane. For a lossless donor-tile copy from inspect_room_tiles, send x, y, layer, block_word, and optional bts; omit metatile_id, block_type, h_flip, and v_flip. Matching redundant decoded fields are accepted, but conflicting values are rejected with the exact edit index. For component edits, omit block_word and supply only the components to change; all other components are preserved. all_states edits every distinct layout resource; single_state safely forks a shared layout before editing it. This changes room layout blocks, not the globally shared tileset metatile definition. ASM-source-owned layouts are rejected until source-backed tile writes are available.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal."),
                    "state_scope" to enumSchema("Whether to edit every state or exactly one state.", listOf("all_states", "single_state")),
                    "state_id" to stringSchema("Stable state id; required for single_state."),
                    "tile_edits" to roomTileEditsSchema(),
                    "library_background" to roomLibraryBackgroundSchema(),
                    "regions" to roomRegionsSchema(),
                ),
                required = listOf("room_id", "state_scope"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "restore_room_defaults",
            description = "Stage a reset to the project's source ROM across every state of one room. Use tiles to restore the entire layout (Layer 1, BTS, embedded Layer 2); use items to remove custom pickups and recover original pickups with their original collection parameters; use tiles_and_items to do both in one approval. The editor computes all differences, including floor tiles and item moves or replacements. Use this for requests to undo room-wide tile or pickup edits back to the original. Other room data is outside this tool's scope. ASM-owned layouts and pickups require source editing.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "room_id" to stringSchema("Target room id in hexadecimal from list_rooms or get_room."),
                    "content" to enumSchema("Which room data to restore in all states.", listOf("tiles", "items", "tiles_and_items")),
                ),
                required = listOf("room_id", "content"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "clone_music_track",
            description = "Create a separate version only when requested. Prefer editing the existing track for a remix in place. same_bank shares instruments and samples. independent_bank isolates them and can require a full bank copy in ROM. Check inspect_music_bank first and report the proposed ROM cost.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "source_track" to stringSchema("Stable source track id from list_music_tracks."),
                    "name" to stringSchema("Name for the new track, from 1 through 80 characters."),
                    "bank_mode" to enumSchema("Whether to share or independently copy the source sound bank.", listOf("same_bank", "independent_bank")),
                    "new_bank_name" to stringSchema("Optional name for the copied bank. Used only with independent_bank."),
                ),
                required = listOf("source_track", "name", "bank_mode"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "rename_music_track",
            description = "Stage an identity-preserving rename of a project-created music track. The song-set/play-index id, arrangement, sound bank, and room assignments stay unchanged. Native ROM tracks must be cloned before they can be renamed.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "track" to stringSchema("Stable project track id from list_music_tracks, or its exact unique current name."),
                    "name" to stringSchema("New track name, from 1 through 80 characters."),
                ),
                required = listOf("track", "name"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "replace_music_track",
            description = "Stage copying one inspected arrangement over an existing target track while preserving the target identity. Source and target must currently use the same sound bank so instrument/sample meanings remain correct.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "source_track" to stringSchema("Stable source track id from list_music_tracks."),
                    "target_track" to stringSchema("Stable target track id from list_music_tracks."),
                ),
                required = listOf("source_track", "target_track"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "edit_music_track",
            description = "Stage one arrangement edit. Prefer voice_edits for entire voices of any length. Use note_operations only for individual notes. Master volume is track-wide.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "track" to stringSchema("Stable target track id from list_music_tracks."),
                    "expected_tempo" to integerSchema("Optional compare-and-set current tempo from 1 through 255.", 1, 255),
                    "tempo" to integerSchema("Optional replacement tempo from 1 through 255.", 1, 255),
                    "master_volume" to integerSchema("Optional native master volume at tick 0 from 0 through 255 (255 is maximum). Adds the opening level if absent or updates existing opening levels. Master fades and later volume events are preserved.", 0, 255),
                    "note_operations" to musicNoteOperationsSchema(),
                    "expected_track_revision" to stringSchema("Copy get_music_track revision for voice_edits."),
                    "voice_edits" to buildJsonObject {
                        put("type", "array")
                        put("description", "One operation per whole voice. Do not combine with note_operations. mute keeps notes, clear_notes removes them.")
                        put("minItems", 1)
                        put("maxItems", 8)
                        put("items", objectSchema(mapOf(
                            "voice" to integerSchema("Piano roll voice 1–8.", 1, 8),
                            "operation" to enumSchema("Action.", listOf("clear_notes", "mute", "adjust_volume", "transpose", "replace_instrument")),
                            "delta" to integerSchema("adjust_volume only. Add to all levels and fade targets.", -255, 255),
                            "semitones" to integerSchema("transpose only.", -71, 71),
                            "from_instrument" to integerSchema("replace_instrument source.", 0, 41),
                            "to_instrument" to integerSchema("replace_instrument destination in this bank.", 0, 41),
                        ), listOf("voice", "operation")))
                    },
                ),
                required = listOf("track"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
        SmeditToolDefinition(
            name = "edit_music_instruments",
            description = "Stage atomic shared-bank instrument edits for explicit approval. Supports sample/noise source, ADSR or Gain mode and parameters, native or source-relative tuning, and instrument display names. Every edit requires the exact raw values and current name from get_music_instruments. Set source_type when changing between sample and noise, and tuning_mode when changing tuning. For backward compatibility, source-relative fields take precedence over a redundant native_pitch when tuning_mode is omitted. Shared banks require acknowledge_shared_bank=true; no bank is cloned implicitly.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "track" to stringSchema("Stable target track id from get_music_instruments."),
                    "acknowledge_shared_bank" to booleanSchema("Required and true when get_music_instruments reports sharedBank=true."),
                    "instrument_edits" to musicInstrumentEditsSchema(),
                ),
                required = listOf("track", "instrument_edits"),
            ),
            effect = SmeditToolEffect.MUTATION,
        ),
    )

    private val definitionsByName = definitions.associateBy(SmeditToolDefinition::name)
    private val json = Json { encodeDefaults = true }
    private val graphJson = Json { encodeDefaults = false }

    fun definition(name: String): SmeditToolDefinition? = definitionsByName[name]

    fun execute(name: String, arguments: JsonObject): SmeditToolResult {
        val definition = definitionsByName[name]
            ?: return failure("unknown_tool", "SMEDIT does not expose a tool named '$name'.")
        if (definition.effect != SmeditToolEffect.READ_ONLY) {
            return failure("approval_required", "Mutation tools require a separately approved action plan.")
        }
        return try {
            when (name) {
                "get_workspace_summary" -> success(json.encodeToJsonElement(SmeditWorkspaceSummary.serializer(), access.workspaceSummary()))
                "list_rooms" -> {
                    val query = arguments.string("query")?.trim().orEmpty()
                    val limit = arguments.limit()
                    val rooms = access.rooms().asSequence().filter { room ->
                        query.isEmpty() || listOf(room.id, room.name, room.handle.orEmpty(), room.area.orEmpty()).any {
                            it.contains(query, ignoreCase = true)
                        }
                    }.take(limit).toList()
                    success(json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SmeditRoomSummary.serializer()), rooms))
                }
                "get_room" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val room = access.room(roomId)
                        ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
                    success(json.encodeToJsonElement(SmeditRoomDetails.serializer(), room))
                }
                "inspect_room_runtime" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val runtime = access.roomRuntime(roomId)
                        ?: return failure("room_runtime_unavailable", "The joined runtime view for ${formatRoomId(roomId)} is not safely readable.")
                    success(graphJson.encodeToJsonElement(SmeditRoomRuntimeDetails.serializer(), runtime))
                }
                "get_room_state_graph" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val graph = access.roomStateGraph(roomId)
                        ?: return failure("room_state_graph_unavailable", "The state graph for ${formatRoomId(roomId)} is not safely readable.")
                    success(graphJson.encodeToJsonElement(SmeditRoomStateGraphDetails.serializer(), graph))
                }
                "inspect_music_bank" -> {
                    val track = arguments.string("track")?.trim()?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "track is required.")
                    val bank = access.musicBank(track)
                        ?: return failure("music_track_not_found", "No available bank for '$track'.")
                    success(json.encodeToJsonElement(SmeditMusicBank.serializer(), bank))
                }
                "list_sound_presets" -> {
                    val track = arguments.string("track")?.trim()?.takeIf(String::isNotEmpty)
                    val limit = arguments.positiveInt("limit", 20, 50)
                    val offset = arguments.boundedInt("offset", 0, 0, 100000)
                    if (limit == null || offset == null || ("track" in arguments && track == null)) {
                        return failure("invalid_arguments", "Use a valid track, offset 0–100000 and limit 1–50.")
                    }
                    val replace = arguments.optionalInt("replace_sample")
                    if ("replace_sample" in arguments && (track == null || replace !in 40..63)) {
                        return failure("invalid_arguments", "replace_sample requires a track and project sample number 40–63.")
                    }
                    val presets = access.soundPresets(track, arguments.string("query")?.trim().orEmpty(), offset, limit, replace)
                        ?: return failure("presets_unavailable", "Check the selected track and desktop preset library.")
                    success(json.encodeToJsonElement(SmeditSoundPresets.serializer(), presets))
                }
                "preview_music_change" -> {
                    val render = previewMusic ?: return failure("preview_unavailable", "Open a desktop music proposal.")
                    val id = arguments.string("plan_id")?.takeIf(String::isNotBlank)
                        ?: return failure("invalid_arguments", "plan_id is required.")
                    val index = arguments.optionalInt("instrument")
                    val note = arguments.boundedInt("note_value", 164, 128, 199)
                    if (note == null || ("instrument" in arguments && index !in 0..41) || ("note_value" in arguments && index == null)) {
                        return failure("invalid_arguments", "Use instrument 0–41 with note_value 128–199 or omit both for track playback.")
                    }
                    success(json.encodeToJsonElement(SmeditMusicPreview.serializer(), render(id, index, note)))
                }
                "list_music_tracks" -> {
                    val query = arguments.string("query")?.trim().orEmpty()
                    val requestedSongSet = arguments.optionalInt("song_set")
                    if ("song_set" in arguments && requestedSongSet !in 0..255) {
                        return failure("invalid_arguments", "song_set must be an integer from 0 through 255.")
                    }
                    val tracks = access.musicTracks().asSequence().filter { track ->
                        (requestedSongSet == null || track.songSet == requestedSongSet) &&
                            (query.isEmpty() || listOf(track.id, track.name, track.bankName, track.category.orEmpty()).any {
                                it.contains(query, ignoreCase = true)
                            })
                    }.take(arguments.limit(default = 100)).toList()
                    success(json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SmeditMusicTrackSummary.serializer()), tracks))
                }
                "get_music_track" -> {
                    val identifier = arguments.string("track")?.trim()?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "track is required.")
                    val channel = arguments.optionalInt("channel")
                    if ("channel" in arguments && channel !in 0..7) {
                        return failure("invalid_arguments", "channel must be an integer from 0 through 7.")
                    }
                    val startTick = arguments.boundedInt("start_tick", default = 0, minimum = 0, maximum = 80000)
                        ?: return failure("invalid_arguments", "start_tick must be an integer from 0 through 80000.")
                    val endTick = arguments.boundedInt("end_tick", default = 80001, minimum = 1, maximum = 80001)
                        ?: return failure("invalid_arguments", "end_tick must be an integer from 1 through 80001.")
                    if (endTick <= startTick) return failure("invalid_arguments", "end_tick must be greater than start_tick.")
                    val noteLimit = arguments.boundedInt("note_limit", default = 200, minimum = 0, maximum = 500)
                        ?: return failure("invalid_arguments", "note_limit must be an integer from 0 through 500.")
                    val commandLimit = arguments.boundedInt("command_limit", default = 100, minimum = 0, maximum = 500)
                        ?: return failure("invalid_arguments", "command_limit must be an integer from 0 through 500.")
                    val track = access.musicTrack(identifier, channel, startTick, endTick, noteLimit, commandLimit)
                        ?: return failure("music_track_not_found", "No music track uniquely matches '$identifier'.")
                    success(json.encodeToJsonElement(SmeditMusicTrackDetails.serializer(), track))
                }
                "get_music_instruments" -> {
                    val identifier = arguments.string("track")?.trim()?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "track is required.")
                    val indices = arguments.intSet("instrument_indices", 0, 41)
                        ?: return failure("invalid_arguments", "instrument_indices must be an array of integers from 0 through 41.")
                    val details = access.musicInstruments(identifier, indices)
                        ?: return failure("music_track_not_found", "No music track uniquely matches '$identifier'.")
                    success(json.encodeToJsonElement(SmeditMusicInstrumentBankDetails.serializer(), details))
                }
                "list_room_fx" -> {
                    val query = arguments.string("query")?.trim().orEmpty()
                    val areas = arguments.stringList("areas")
                        ?: return failure("invalid_arguments", "areas must be an array of strings.")
                    val requestedIds = arguments.stringList("room_ids")
                        ?: return failure("invalid_arguments", "room_ids must be an array of hexadecimal room ids.")
                    val ids = requestedIds.map { raw ->
                        parseRoomId(raw) ?: return failure("invalid_room_id", "'$raw' is not a 16-bit hexadecimal room id.")
                    }.toSet()
                    val rooms = access.rooms().asSequence().filter { room ->
                        val roomId = parseRoomId(room.id)
                        (ids.isEmpty() || roomId in ids) &&
                            (areas.isEmpty() || areas.any { it.equals(room.area, ignoreCase = true) }) &&
                            (query.isEmpty() || listOf(room.id, room.name, room.handle.orEmpty(), room.area.orEmpty()).any {
                                it.contains(query, ignoreCase = true)
                            })
                    }.mapNotNull { summary ->
                        parseRoomId(summary.id)?.let(access::room)?.let { room ->
                            SmeditRoomFxDetails(room.id, room.name, room.area, room.states)
                        }
                    }.take(arguments.limit(default = 100)).toList()
                    success(json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SmeditRoomFxDetails.serializer()), rooms))
                }
                "list_patches" -> {
                    val status = arguments.string("status")?.lowercase() ?: "all"
                    if (status !in setOf("all", "enabled", "disabled")) {
                        return failure("invalid_arguments", "status must be all, enabled, or disabled.")
                    }
                    val patches = access.patches().filter {
                        status == "all" || (status == "enabled") == it.enabled
                    }
                    success(json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SmeditPatchSummary.serializer()), patches))
                }
                "get_patch" -> {
                    val identifier = arguments.string("patch")?.trim()?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "patch is required.")
                    val patch = access.patch(identifier)
                        ?: return failure("patch_not_found", "No patch uniquely matches '$identifier'.")
                    val query = arguments.string("field_query")?.trim().orEmpty()
                    val fields = patch.configFields.asSequence().filter { field ->
                        query.isEmpty() || field.key.contains(query, ignoreCase = true) ||
                            field.label.contains(query, ignoreCase = true)
                    }.take(arguments.limit()).toList()
                    success(json.encodeToJsonElement(SmeditPatchDetails.serializer(), patch.copy(configFields = fields)))
                }
                "list_palettes" -> {
                    val query = arguments.string("query")?.trim().orEmpty()
                    val kind = arguments.string("kind")?.lowercase() ?: "all"
                    if (kind !in setOf("all", "tileset", "sprite")) {
                        return failure("invalid_arguments", "kind must be all, tileset, or sprite.")
                    }
                    val palettes = access.palettes().asSequence().filter { palette ->
                        (kind == "all" || palette.kind == kind) &&
                            (query.isEmpty() || listOf(
                                palette.id, palette.name, palette.description, palette.kind, palette.category,
                            ).any { it.contains(query, ignoreCase = true) })
                    }.take(arguments.limit(default = 100)).toList()
                    success(json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SmeditPaletteSummary.serializer()), palettes))
                }
                "get_palette" -> {
                    val identifier = arguments.string("palette")?.trim()?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "palette is required.")
                    val palette = access.palette(identifier)
                        ?: return failure("palette_not_found", "No palette uniquely matches '$identifier'.")
                    success(json.encodeToJsonElement(SmeditPaletteDetails.serializer(), palette))
                }
                "list_item_types" -> {
                    val query = arguments.string("query")?.trim().orEmpty()
                    val types = access.itemTypes().asSequence().filter { item ->
                        query.isEmpty() || listOf(item.name, item.variant, item.plmIdHex).any {
                            it.contains(query, ignoreCase = true)
                        }
                    }.take(arguments.limit(default = 100)).toList()
                    success(json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SmeditItemType.serializer()), types))
                }
                "list_room_items" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val details = access.roomItems(roomId)
                        ?: return failure("room_not_found", "No readable room exists at ${formatRoomId(roomId)}.")
                    success(json.encodeToJsonElement(SmeditRoomItemsDetails.serializer(), details))
                }
                "list_room_objects" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val details = access.roomObjects(roomId)
                        ?: return failure("room_objects_unavailable", "Room objects for ${formatRoomId(roomId)} are not safely readable.")
                    success(json.encodeToJsonElement(SmeditRoomObjectsDetails.serializer(), details))
                }
                "list_room_enemies" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val details = access.roomEnemies(roomId)
                        ?: return failure("room_enemies_unavailable", "Enemy resources for ${formatRoomId(roomId)} are not safely readable.")
                    success(json.encodeToJsonElement(SmeditRoomEnemiesDetails.serializer(), details))
                }
                "list_room_scrolls" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val details = access.roomScrolls(roomId)
                        ?: return failure("room_scrolls_unavailable", "Initial scroll grids for ${formatRoomId(roomId)} are not safely readable.")
                    success(json.encodeToJsonElement(SmeditRoomScrollsDetails.serializer(), details))
                }
                "list_room_doors" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val details = access.roomDoors(roomId)
                        ?: return failure("room_doors_unavailable", "Door connections for ${formatRoomId(roomId)} are not safely readable.")
                    success(json.encodeToJsonElement(SmeditRoomDoorsDetails.serializer(), details))
                }
                "inspect_room_connections" -> {
                    val roomId = arguments.string("room_id")?.let(::parseRoomId)
                        ?: return failure("invalid_room_id", "Supply a hexadecimal room_id.")
                    val destination = arguments.string("destination_room_id")?.let(::parseRoomId)
                    if ("destination_room_id" in arguments && destination == null) {
                        return failure("invalid_room_id", "Supply a hexadecimal destination_room_id or omit it.")
                    }
                    val limit = arguments.boundedInt("limit", 30, 1, 100)
                        ?: return failure("invalid_arguments", "Supply a limit from 1 to 100.")
                    val result = access.roomConnections(roomId, destination, limit)
                        ?: return failure("room_connections_unavailable", "Load a ROM and choose rooms in the current catalog.")
                    success(json.encodeToJsonElement(SmeditRoomConnectionsDetails.serializer(), result))
                }
                "explain_room_build" -> {
                    val roomId = arguments.string("room_id")?.let(::parseRoomId)
                        ?: return failure("invalid_room_id", "Supply a hexadecimal room_id.")
                    val resource = arguments.string("resource")?.takeIf { it in setOf("doors", "plms", "enemies", "fx") }
                        ?: return failure("invalid_arguments", "Choose doors, plms, enemies or fx.")
                    val index = arguments.boundedInt("index", 0, 0, 255)
                        ?: return failure("invalid_arguments", "Supply a row index from 0 to 255.")
                    val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
                    if ("state_id" in arguments && stateId == null) {
                        return failure("invalid_arguments", "Supply a stable state_id or omit it for the default.")
                    }
                    val result = access.explainRoomBuild(roomId, stateId, resource, index)
                        ?: return failure("resource_unavailable", "Select a readable room, state and record index.")
                    success(json.encodeToJsonElement(SmeditRoomBuildExplanation.serializer(), result))
                }
                "explain_tile_build" -> {
                    val roomId = arguments.string("room_id")?.let(::parseRoomId)
                        ?: return failure("invalid_room_id", "Supply a hexadecimal room_id.")
                    val x = arguments.optionalInt("x")
                    val y = arguments.optionalInt("y")
                    val layer = arguments.boundedInt("layer", 1, 1, 2)
                    if (x == null || x !in 0..255 || y == null || y !in 0..255 || layer == null) {
                        return failure("invalid_arguments", "Use x and y from 0 to 255 and layer 1 or 2.")
                    }
                    val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
                    if ("state_id" in arguments && stateId == null) {
                        return failure("invalid_arguments", "Supply a stable state_id or omit it for the default.")
                    }
                    val result = access.explainTileBuild(roomId, stateId, x, y, layer)
                        ?: return failure("tile_unavailable", "Select a readable room, state and in-bounds block.")
                    success(json.encodeToJsonElement(SmeditTileBuildExplanation.serializer(), result))
                }
                "inspect_room_tiles" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
                    val coordinates = arguments.roomTileCoordinates()
                        ?: return failure(
                            "invalid_arguments",
                            "coordinates must contain 1 through 64 objects with x/y block coordinates, optional layer 1/2, and an optional complete pixel_x/pixel_y pair from 0 through 15.",
                        )
                    val details = access.roomTiles(roomId, stateId, coordinates)
                        ?: return failure("room_tiles_unavailable", "The requested room state or tile data is not readable.")
                    success(json.encodeToJsonElement(SmeditRoomTilesDetails.serializer(), details))
                }
                "find_room_tiles" -> {
                    val rawId = arguments.string("room_id")
                        ?: return failure("invalid_arguments", "room_id is required.")
                    val roomId = parseRoomId(rawId)
                        ?: return failure("invalid_room_id", "'$rawId' is not a 16-bit hexadecimal room id.")
                    val stateId = arguments.string("state_id")?.trim()?.takeIf(String::isNotEmpty)
                    val layer = arguments.optionalInt("layer") ?: 1
                    if (layer !in 1..2) return failure("invalid_arguments", "layer must be 1 or 2.")
                    val metatileIds = arguments.intSet("metatile_ids", 0, 0x3FF)
                        ?: return failure("invalid_arguments", "metatile_ids must contain integers from 0 through 1023.")
                    val paletteRows = arguments.intSet("palette_rows", 0, 7)
                        ?: return failure("invalid_arguments", "palette_rows must contain integers from 0 through 7.")
                    val colorIndices = arguments.intSet("color_indices", 0, 15)
                        ?: return failure("invalid_arguments", "color_indices must contain integers from 0 through 15.")
                    val colorsBgr555 = arguments.intSet("colors_bgr555", 0, 0x7FFF)
                        ?: return failure("invalid_arguments", "colors_bgr555 must contain integers from 0 through 32767.")
                    val blockTypes = arguments.intSet("block_types", 0, 15)
                        ?: return failure("invalid_arguments", "block_types must contain integers from 0 through 15.")
                    val btsValues = arguments.intSet("bts_values", 0, 255)
                        ?: return failure("invalid_arguments", "bts_values must contain integers from 0 through 255.")
                    val details = access.findRoomTiles(
                        roomId = roomId,
                        stateId = stateId,
                        layer = layer,
                        metatileIds = metatileIds,
                        paletteRows = paletteRows,
                        colorIndices = colorIndices,
                        colorsBgr555 = colorsBgr555,
                        blockTypes = blockTypes,
                        btsValues = btsValues,
                        limit = arguments.limit(),
                    ) ?: return failure("room_tiles_unavailable", "The requested room state or layer is not readable.")
                    success(json.encodeToJsonElement(SmeditRoomTileSearchDetails.serializer(), details))
                }
                "get_tileset_metatile" -> {
                    val tileset = arguments.optionalInt("tileset")
                        ?.takeIf { it in 0 until 29 }
                        ?: return failure("invalid_arguments", "tileset must be an integer from 0 through 28.")
                    val metatileId = arguments.optionalInt("metatile_id")
                        ?.takeIf { it in 0..0x3FF }
                        ?: return failure("invalid_arguments", "metatile_id must be an integer from 0 through 1023.")
                    val details = access.tilesetMetatile(tileset, metatileId)
                        ?: return failure("metatile_unavailable", "Tileset $tileset metatile $metatileId is not readable.")
                    success(json.encodeToJsonElement(SmeditMetatileDetails.serializer(), details))
                }
                "get_editor_settings" -> success(
                    json.encodeToJsonElement(SmeditEditorSettingsSummary.serializer(), access.editorSettings()),
                )
                "search_docs" -> {
                    val query = arguments.string("query")?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "query must not be blank.")
                    val matches = access.searchDocs(query, arguments.limit())
                    success(
                        json.encodeToJsonElement(
                            kotlinx.serialization.builtins.ListSerializer(SmeditDocumentationMatch.serializer()),
                            matches,
                        ),
                    )
                }
                "read_doc" -> {
                    val path = arguments.string("path")?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "path must not be blank.")
                    val startLine = arguments.positiveInt("start_line", default = 1, maximum = 100000)
                        ?: return failure("invalid_arguments", "start_line must be an integer from 1 through 100000.")
                    val maxLines = arguments.positiveInt("max_lines", default = 120, maximum = 200)
                        ?: return failure("invalid_arguments", "max_lines must be an integer from 1 through 200.")
                    val excerpt = access.readDoc(path, startLine, maxLines)
                        ?: return failure("doc_not_found", "No readable SMEDIT documentation file exists at '$path'.")
                    success(json.encodeToJsonElement(SmeditDocumentationExcerpt.serializer(), excerpt))
                }
                "list_project_files" -> {
                    val query = arguments.string("query")?.trim().orEmpty()
                    val files = access.projectFiles().asSequence().filter { file ->
                        query.isEmpty() || file.path.contains(query, ignoreCase = true)
                    }.take(arguments.limit(default = 100)).toList()
                    success(json.encodeToJsonElement(
                        kotlinx.serialization.builtins.ListSerializer(SmeditProjectFileSummary.serializer()), files,
                    ))
                }
                "search_project_files" -> {
                    val query = arguments.string("query")?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "query must not be blank.")
                    val matches = access.searchProjectFiles(query, arguments.limit())
                    success(json.encodeToJsonElement(
                        kotlinx.serialization.builtins.ListSerializer(SmeditProjectFileMatch.serializer()), matches,
                    ))
                }
                "read_project_file" -> {
                    val path = arguments.string("path")?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "path must not be blank.")
                    val startLine = arguments.positiveInt("start_line", default = 1, maximum = 100000)
                        ?: return failure("invalid_arguments", "start_line must be an integer from 1 through 100000.")
                    val maxLines = arguments.positiveInt("max_lines", default = 120, maximum = 200)
                        ?: return failure("invalid_arguments", "max_lines must be an integer from 1 through 200.")
                    val excerpt = access.readProjectFile(path, startLine, maxLines)
                        ?: return failure("project_file_not_found", "No readable project text file exists at '$path'.")
                    success(json.encodeToJsonElement(SmeditProjectFileExcerpt.serializer(), excerpt))
                }
                "list_asm_files" -> {
                    val query = arguments.string("query")?.trim().orEmpty()
                    val files = access.asmFiles().asSequence().filter { file ->
                        query.isEmpty() || file.fileId.contains(query, ignoreCase = true) ||
                            file.displayName.contains(query, ignoreCase = true)
                    }.take(arguments.limit(default = 100)).toList()
                    success(json.encodeToJsonElement(
                        kotlinx.serialization.builtins.ListSerializer(SmeditAsmFileSummary.serializer()), files,
                    ))
                }
                "read_asm_file" -> {
                    val fileId = arguments.string("file_id")?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "file_id must not be blank.")
                    val startLine = arguments.positiveInt("start_line", default = 1, maximum = 100000)
                        ?: return failure("invalid_arguments", "start_line must be an integer from 1 through 100000.")
                    val maxLines = arguments.positiveInt("max_lines", default = 120, maximum = 200)
                        ?: return failure("invalid_arguments", "max_lines must be an integer from 1 through 200.")
                    val excerpt = access.readAsmFile(fileId, startLine, maxLines)
                        ?: return failure("asm_file_not_found", "No loaded ASM source exists with file id '$fileId'.")
                    success(json.encodeToJsonElement(SmeditAsmFileExcerpt.serializer(), excerpt))
                }
                "search_asm" -> {
                    val query = arguments.string("query")?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "query must not be blank.")
                    val matches = access.searchAsm(query, arguments.limit())
                    success(json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SmeditAsmSearchMatch.serializer()), matches))
                }
                "list_asm_modules" -> {
                    val query = arguments.string("query")?.trim().orEmpty()
                    val modules = access.asmModules().filter { module ->
                        listOf(module.id, module.title, module.description.orEmpty()).any { it.contains(query, ignoreCase = true) }
                    }.take(arguments.limit(default = 100))
                    success(json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(SmeditAsmModuleSummary.serializer()), modules))
                }
                "read_asm_module" -> {
                    val id = arguments.string("module_id")?.trim()?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "module_id must not be blank.")
                    val start = arguments.positiveInt("start_line", default = 1, maximum = 100000)
                        ?: return failure("invalid_arguments", "start_line must be an integer from 1 through 100000.")
                    val count = arguments.positiveInt("max_lines", default = 120, maximum = 200)
                        ?: return failure("invalid_arguments", "max_lines must be an integer from 1 through 200.")
                    val excerpt = access.readAsmModule(id, start, count)
                        ?: return failure("asm_module_not_found", "No source excerpt exists at '$id' line $start.")
                    success(json.encodeToJsonElement(SmeditAsmModuleExcerpt.serializer(), excerpt))
                }
                "get_project_changes" -> success(
                    json.encodeToJsonElement(SmeditProjectChanges.serializer(), access.projectChanges()),
                )
                "validate_project" -> success(
                    json.encodeToJsonElement(SmeditValidationReport.serializer(), access.validateProject(arguments.limit(default = 100))),
                )
                "find_resource_usages" -> {
                    val identifier = arguments.string("identifier")?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: return failure("invalid_arguments", "identifier must not be blank.")
                    val resourceType = arguments.string("resource_type")?.trim()?.lowercase() ?: "auto"
                    if (resourceType !in setOf("auto", "room", "music_track", "palette", "patch", "asm_text")) {
                        return failure("invalid_arguments", "resource_type is not supported.")
                    }
                    val usages = access.findResourceUsages(resourceType, identifier, arguments.limit(default = 100))
                    success(json.encodeToJsonElement(
                        kotlinx.serialization.builtins.ListSerializer(SmeditResourceUsage.serializer()), usages,
                    ))
                }
                else -> failure("unknown_tool", "SMEDIT does not expose a tool named '$name'.")
            }
        } catch (problem: Exception) {
            failure("tool_failed", problem.message ?: "The SMEDIT tool failed.")
        }
    }

    private fun success(data: JsonElement) = SmeditToolResult(
        buildJsonObject {
            put("ok", true)
            put("data", data)
        },
        isError = false,
    )

    private fun failure(code: String, message: String) = SmeditToolResult(
        buildJsonObject {
            put("ok", false)
            put("error", buildJsonObject {
                put("code", code)
                put("message", message)
            })
        },
        isError = true,
    )

    private fun JsonObject.string(name: String): String? =
        (get(name) as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.stringList(name: String): List<String>? {
        val value = get(name) ?: return emptyList()
        return (value as? JsonArray)?.map { element ->
            (element as? JsonPrimitive)?.contentOrNull ?: return null
        }
    }

    private fun JsonObject.limit(default: Int = 25): Int =
        (get("limit") as? JsonPrimitive)?.intOrNull?.coerceIn(1, 100) ?: default

    private fun JsonObject.positiveInt(name: String, default: Int, maximum: Int): Int? {
        val value = get(name) ?: return default
        return (value as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..maximum }
    }

    private fun JsonObject.boundedInt(name: String, default: Int, minimum: Int, maximum: Int): Int? {
        val value = get(name) ?: return default
        return (value as? JsonPrimitive)?.intOrNull?.takeIf { it in minimum..maximum }
    }

    private fun JsonObject.optionalInt(name: String): Int? =
        (get(name) as? JsonPrimitive)?.intOrNull

    private fun JsonObject.intSet(name: String, minimum: Int, maximum: Int): Set<Int>? {
        val value = get(name) ?: return emptySet()
        return (value as? JsonArray)?.map { element ->
            (element as? JsonPrimitive)?.intOrNull?.takeIf { it in minimum..maximum } ?: return null
        }?.toSet()
    }

    private fun JsonObject.roomTileCoordinates(): List<SmeditRoomTileCoordinate>? {
        val values = get("coordinates") as? JsonArray ?: return null
        if (values.size !in 1..64) return null
        return values.map { element ->
            val coordinate = element as? JsonObject ?: return null
            val x = (coordinate["x"] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 0 } ?: return null
            val y = (coordinate["y"] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 0 } ?: return null
            val layer = (coordinate["layer"] as? JsonPrimitive)?.intOrNull ?: 1
            if (layer !in 1..2) return null
            val pixelX = (coordinate["pixel_x"] as? JsonPrimitive)?.intOrNull
            val pixelY = (coordinate["pixel_y"] as? JsonPrimitive)?.intOrNull
            if ((pixelX == null) != (pixelY == null) || pixelX != null && (pixelX !in 0..15 || pixelY !in 0..15)) return null
            SmeditRoomTileCoordinate(x, y, layer, pixelX, pixelY)
        }
    }

    private fun parseRoomId(value: String): Int? {
        val normalized = value.trim().removePrefix("0x").removePrefix("0X").removePrefix("\$")
        return normalized.toIntOrNull(16)?.takeIf { it in 0..0xFFFF }
    }

    private fun formatRoomId(roomId: Int): String = "$" + roomId.toString(16).uppercase().padStart(4, '0')

    companion object {
        private fun objectSchema(
            properties: Map<String, JsonObject> = emptyMap(),
            required: List<String> = emptyList(),
        ) = buildJsonObject {
            put("type", "object")
            put("properties", JsonObject(properties))
            if (properties.values.any { it["\$ref"] == JsonPrimitive(CONDITION_REF) }) {
                put("\$defs", buildJsonObject { put("roomCondition", conditionDefinition()) })
            }
            put("required", JsonArray(required.map(::JsonPrimitive)))
            put("additionalProperties", false)
        }

        private fun stringSchema(description: String) = buildJsonObject {
            put("type", "string")
            put("description", description)
        }

        private fun integerSchema(description: String, minimum: Int = 1, maximum: Int = 100) = buildJsonObject {
            put("type", "integer")
            put("description", description)
            put("minimum", minimum)
            put("maximum", maximum)
        }

        private fun stringArraySchema(description: String) = buildJsonObject {
            put("type", "array")
            put("description", description)
            put("items", buildJsonObject { put("type", "string") })
        }

        private fun paletteChangesSchema() = buildJsonObject {
            put("type", "array")
            put("description", "One or more exact palette entries. Include changes from every relevant row in this one array. color must be #RRGGBB.")
            put("minItems", 1)
            put("items", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("index", integerSchema("Zero-based color index, equal to row * colors_per_row + column.", 0, 4095))
                    put("color", stringSchema("Six-digit RGB color such as #FF8000."))
                })
                put("required", JsonArray(listOf("index", "color").map(::JsonPrimitive)))
                put("additionalProperties", false)
            })
        }

        private fun paletteEditsSchema() = buildJsonObject {
            put("type", "array")
            put("description", "One or more palette edits to stage atomically. Use exactly one entry per unique palette id; SMEDIT merges non-conflicting duplicates defensively.")
            put("minItems", 1)
            put("items", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("palette", stringSchema("Stable palette id from list_palettes."))
                    put("changes", paletteChangesSchema())
                })
                put("required", JsonArray(listOf("palette", "changes").map(::JsonPrimitive)))
                put("additionalProperties", false)
            })
        }

        private fun roomTileCoordinatesSchema() = buildJsonObject {
            put("type", "array")
            put("description", "One through 64 zero-based room-block coordinates to decode.")
            put("minItems", 1)
            put("maxItems", 64)
            put("items", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("x", integerSchema("Zero-based room-block X coordinate.", 0, 255))
                    put("y", integerSchema("Zero-based room-block Y coordinate.", 0, 255))
                    put("layer", integerSchema("Room layer: 1 or 2. Defaults to 1.", 1, 2))
                    put("pixel_x", integerSchema("Optional rendered pixel X within the 16x16 block.", 0, 15))
                    put("pixel_y", integerSchema("Optional rendered pixel Y within the 16x16 block.", 0, 15))
                })
                put("required", JsonArray(listOf("x", "y").map(::JsonPrimitive)))
                put("additionalProperties", false)
            })
        }

        private fun roomLibraryBackgroundSchema() = objectSchema(mapOf(
            "room_id" to stringSchema("Donor hex room with reusable library background. Check inspect_room_tiles first."),
            "state_id" to stringSchema("Stable donor state ID."),
        ), listOf("room_id", "state_id"))

        const val EDIT_DRAFT_REGIONS = "edit_draft_regions"

        /** Supplied by the desktop only during a draft revision. Never part of the ordinary tool list. */
        fun draftRegionsTool(attached: Boolean) = SmeditToolDefinition(
            name = EDIT_DRAFT_REGIONS,
            description = "Apply ordered region edits to the current pending draft. Keep everything else. Requires approval." +
                if (attached) " copy_selection and tile_selection read the attached rectangle locally. Omit all source_* fields for these operations. For copy_selection match the exact selection size." else "",
            inputSchema = objectSchema(mapOf("regions" to roomRegionsSchema(attached)), listOf("regions")),
            effect = SmeditToolEffect.MUTATION,
        )

        private fun roomRegionsSchema(attached: Boolean = false) = buildJsonObject {
            put("type", "array")
            put("minItems", 1)
            put("maxItems", 32)
            put("description", "Ordered rectangles in zero-based blocks. Last write wins. Donors are frozen before any writes. Up to 65536 block-layer writes. L1 includes collision and BTS unless graphics_only. L2 is embedded only. No objects or door connections.")
            put("items", objectSchema(mapOf(
                "op" to enumSchema("Copy once, tile a repeating rectangle or fill with a word.",
                    if (attached) listOf("copy_selection", "tile_selection", "copy", "tile", "fill")
                    else listOf("copy", "tile", "fill")),
                "layers" to enumSchema("Layers to edit.", listOf("l1", "l2", "both")),
                "x" to integerSchema("Destination left.", 0, 255),
                "y" to integerSchema("Destination top.", 0, 255),
                "width" to integerSchema("Destination block count across.", 1, 256),
                "height" to integerSchema("Destination block count down.", 1, 256),
                "source_room_id" to stringSchema("Copy/tile donor hex room ID."),
                "source_state_id" to stringSchema("Copy/tile stable donor state ID."),
                "source_x" to integerSchema("Copy/tile donor left.", 0, 255),
                "source_y" to integerSchema("Copy/tile donor top.", 0, 255),
                "source_width" to integerSchema("Tile only. Repeat this many blocks horizontally.", 1, 256),
                "source_height" to integerSchema("Tile only. Repeat this many blocks vertically.", 1, 256),
                "graphics_only" to booleanSchema("Copy/tile while preserving L1 collision and BTS."),
                "block_word" to integerSchema("Fill only. Exact block word.", 0, 65535),
                "bts" to integerSchema("L1 fill only. Omit to preserve current BTS.", 0, 255),
            ), listOf("op", "layers", "x", "y", "width", "height")))
        }

        private fun roomTileEditsSchema() = buildJsonObject {
            put("type", "array")
            put("description", "One through 256 explicit block edits. Exact-copy mode uses block_word plus optional bts. Component mode omits block_word and supplies at least one of metatile_id, block_type, bts, h_flip, or v_flip. Do not copy every decoded inspect_room_tiles field into an exact edit.")
            put("minItems", 1)
            put("maxItems", 256)
            put("items", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("x", integerSchema("Zero-based room-block X coordinate.", 0, 255))
                    put("y", integerSchema("Zero-based room-block Y coordinate.", 0, 255))
                    put("layer", integerSchema("Room layer: 1 or 2. Defaults to 1.", 1, 2))
                    put("block_word", integerSchema("Optional exact 16-bit block word for lossless donor copies. Send it with optional bts only. Redundant metatile_id, block_type, h_flip, or v_flip values are accepted only when they match the encoded word.", 0, 0xFFFF))
                    put("metatile_id", integerSchema("Optional metatile id from 0 through 1023.", 0, 0x3FF))
                    put("block_type", integerSchema("Optional Layer 1 collision block type from 0 through 15.", 0, 15))
                    put("bts", integerSchema("Optional Layer 1 BTS byte from 0 through 255.", 0, 255))
                    put("h_flip", booleanSchema("Optional room-block horizontal flip."))
                    put("v_flip", booleanSchema("Optional room-block vertical flip."))
                })
                put("required", JsonArray(listOf("x", "y").map(::JsonPrimitive)))
                put("additionalProperties", false)
            })
        }

        private fun roomScrollEditsSchema() = buildJsonObject {
            put("type", "array")
            put("description", "One through 256 exact state/cell updates. Values are 0=Red (camera blocked), 1=Blue (normal), and 2=Green (open with lower vertical clamp).")
            put("minItems", 1)
            put("maxItems", 256)
            put("items", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("state_id", stringSchema("Exact stable state id from list_room_scrolls."))
                    put("x", integerSchema("Zero-based screen X coordinate.", 0, 14))
                    put("y", integerSchema("Zero-based screen Y coordinate.", 0, 14))
                    put("expected_value", integerSchema("Exact current value from list_room_scrolls.", 0, 2))
                    put("value", integerSchema("Replacement value: 0=Red, 1=Blue, 2=Green.", 0, 2))
                })
                put("required", JsonArray(listOf("state_id", "x", "y", "expected_value", "value").map(::JsonPrimitive)))
                put("additionalProperties", false)
            })
        }

        private fun scrollTriggerCommandsSchema(description: String) = buildJsonObject {
            put("type", "array")
            put("description", description)
            put("maxItems", 128)
            put("items", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("screen_index", integerSchema("Zero-based row-major room screen index.", 0, 255))
                    put("value", integerSchema("Scroll value: 0=Red, 1=Blue, 2=Green.", 0, 2))
                })
                put("required", JsonArray(listOf("screen_index", "value").map(::JsonPrimitive)))
                put("additionalProperties", false)
            })
        }

        // Each tool is its own JSON Schema document. Share one recursive
        // definition inside it, keeping argument and approval validation local.
        private const val CONDITION_REF = "#/\$defs/roomCondition"

        private fun stateConditionSchema(description: String) = buildJsonObject {
            put("\$ref", CONDITION_REF)
            put("description", description)
        }

        private fun conditionDefinition() = buildJsonObject {
            put("type", "object")
            put("description", "Typed condition. At most 64 nodes and 8 levels of nesting.")
            put("properties", buildJsonObject {
                put("kind", enumSchema("Typed condition kind.", ProjectRoomStateConditionKind.entries.filter { it.isRoomSelectorKind }.map { it.name }))
                put("argument", integerSchema("Optional native/semantic argument word.", 0, 0xFFFF))
                put("negated", booleanSchema("Whether to invert this condition. Defaults to false."))
                put("source_door", buildJsonObject {
                    put("type", "object")
                    put("description", "Optional stable authored DoorDef identity for INCOMING_DOOR; mutually exclusive with argument.")
                    put("properties", buildJsonObject {
                        put("room_id", stringSchema("Owning hexadecimal room id."))
                        put("project_room_id", stringSchema("Owning project-room identity; mutually exclusive with room_id."))
                        put("identity", integerSchema("Stable DoorDef declaration identity.", 0, 0xFFFF))
                    })
                    put("required", JsonArray(listOf("identity").map(::JsonPrimitive)))
                    put("additionalProperties", false)
                })
                put("children", buildJsonObject {
                    put("type", "array")
                    put("description", "Child trees for ALL_OF/ANY_OF; omit or use an empty list for leaf conditions.")
                    put("maxItems", 64)
                    put("items", buildJsonObject { put("\$ref", CONDITION_REF) })
                })
            })
            put("required", JsonArray(listOf("kind").map(::JsonPrimitive)))
            put("additionalProperties", false)
        }

        private fun soundTools(): Array<SmeditToolDefinition> {
            val track = stringSchema("Track id.")
            val replace = integerSchema("Optional. Release this project sample only if the destination instrument is its sole user. Omit to retain it.", 40, 63)
            val target = mapOf(
                "track" to track,
                "replace_sample" to replace,
                "instrument" to integerSchema("Destination sound slot.", 0, 41),
                "expected_bank_revision" to stringSchema("From inspect_music_bank."),
                "acknowledge_shared_bank" to booleanSchema("Required true for shared banks."),
            )
            val required = listOf("track", "instrument", "expected_bank_revision")
            return arrayOf(
                SmeditToolDefinition("inspect_music_bank", "Check SPC RAM (freeBytes and gaps), sample and instrument slots, sharing, revision and additional sound-only ROM reservations. bankRomUploadBytes measures full bank copies. romCheckProblem means ROM cost is unknown.",
                    objectSchema(mapOf("track" to track), listOf("track")), SmeditToolEffect.READ_ONLY),
                SmeditToolDefinition("list_sound_presets", "Search local preset metadata. Include track for sample fit and optional lossy compact size.",
                    objectSchema(mapOf("track" to track, "query" to stringSchema("Name filter."), "replace_sample" to replace,
                        "limit" to integerSchema("Page size.", 1, 50), "offset" to integerSchema("Skip matches.", 0, 100000))),
                    SmeditToolEffect.READ_ONLY),
                SmeditToolDefinition("apply_sound_preset", "Stage a preset on one bank instrument. Exact by default. Compact resamples a copy only when explicitly requested.",
                    objectSchema(target + mapOf(
                        "preset_id" to stringSchema("From list_sound_presets."),
                        "expected_preset_revision" to stringSchema("Preset revision."),
                        "compact" to booleanSchema("Allow lossy fitting when too large."),
                    ), required + listOf("preset_id", "expected_preset_revision")), SmeditToolEffect.MUTATION),
                SmeditToolDefinition("create_music_sample", "Generate and stage a bank sample. Periodic waves loop from frame 0 by default. Noise is a one-shot. Empty slots get an audible envelope.",
                    objectSchema(target + mapOf(
                        "name" to stringSchema("Sound and sample name, 1–64 characters."),
                        "waveform" to enumSchema("Generator.", listOf("sine", "triangle", "pulse", "saw", "noise")),
                        "period_frames" to integerSchema("Multiple of 16, default 48. Use 32–48 for a wide pitch range. Ignored for noise.", 32, 512),
                        "level_percent" to integerSchema("Level, default 45.", 1, 100),
                        "frames" to integerSchema("Multiple of 16, at most four periods or 4096 for noise.", 16, 4096),
                        "loop_start" to integerSchema("Frame, multiple of 16. Loop over whole periods for pitched waves. -1 disables loop.", -1, 4095),
                        "crossfade_frames" to integerSchema("Multiple of 16, at most half the loop.", 0, 256),
                        "harmonics" to integerArraySchema("Optional sine partial levels in percent starting at fundamental, up to 8. Sine only.", 0, 100),
                        "native_pitch" to integerSchema("Default tunes periodic waves to C4.", 1, 65535),
                    ), required + listOf("name", "waveform")), SmeditToolEffect.MUTATION),
                SmeditToolDefinition("preview_music_change", "Compare local native renders of a pending music plan. Returns signal metrics only. The user can listen on the approval card.",
                    objectSchema(mapOf("plan_id" to stringSchema("Pending plan id."), "instrument" to integerSchema("Changed slot, omit for track.", 0, 41),
                        "note_value" to integerSchema("Audition pitch, C4=164.", 128, 199)), listOf("plan_id")), SmeditToolEffect.READ_ONLY),
            )
        }

        private fun musicNoteOperationsSchema() = buildJsonObject {
            put("type", "array")
            put("description", "Zero through 128 note operations. add requires tick, duration, note_value, and channel. update/delete require note_index, expected_tick, and expected_note_value from get_music_track. update supplies only fields to change.")
            put("maxItems", 128)
            put("items", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("operation", enumSchema("Note operation.", listOf("add", "update", "delete")))
                    put("channel", integerSchema("Zero-based music channel.", 0, 7))
                    put("note_index", integerSchema("Channel-local index returned by get_music_track; required for update/delete.", 0, 9999))
                    put("expected_tick", integerSchema("Expected current tick; required for update/delete.", 0, 80000))
                    put("expected_note_value", integerSchema("Expected current native pitch; required for update/delete.", 0x80, 0xC7))
                    put("tick", integerSchema("New start tick.", 0, 80000))
                    put("duration", integerSchema("Positive duration in ticks.", 1, 80000))
                    put("note_value", integerSchema("Native pitch from 128 (C1) through 199 (B6).", 0x80, 0xC7))
                    put("velocity", integerSchema("Velocity from 0 through 15.", 0, 15))
                    put("quantize", integerSchema("Quantize/gate value from 0 through 7.", 0, 7))
                    put("instrument", integerSchema("Sound-bank instrument index from 0 through 41.", 0, 41))
                })
                put("required", JsonArray(listOf("operation", "channel").map(::JsonPrimitive)))
                put("additionalProperties", false)
            })
        }

        private fun musicInstrumentEditsSchema() = buildJsonObject {
            put("type", "array")
            put("description", "One through 42 unique instrument-slot edits. Copy every expected_* value from the latest get_music_instruments result. name is the editor display name; an empty name clears it. description is derived and therefore read-only. Omit source and tuning mutation fields when those properties are not changing.")
            put("minItems", 1)
            put("maxItems", 42)
            put("items", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("index", integerSchema("Sound-bank instrument slot.", 0, 41))
                    put("expected_srcn", integerSchema("Exact current srcn from inspection.", 0, 255))
                    put("expected_adsr1", integerSchema("Exact current ADSR1 byte from inspection.", 0, 255))
                    put("expected_adsr2", integerSchema("Exact current ADSR2 byte from inspection.", 0, 255))
                    put("expected_gain", integerSchema("Exact current Gain byte from inspection.", 0, 255))
                    put("expected_native_pitch", integerSchema("Exact current nativePitch from inspection.", 0, 65535))
                    put("expected_name", stringSchema("Exact current custom name from inspection, or an empty string when name is null."))
                    put("name", stringSchema("Optional editor display name up to 64 characters. Empty clears the custom name."))
                    put("source_type", enumSchema("Explicit source mode when changing or restating a source. Selects which source value is applied.", listOf("sample", "noise")))
                    put("sample_source", integerSchema("BRR sample source from 0 through 63. Applied when source_type=sample, or when it is the only source field.", 0, 63))
                    put("noise_rate", integerSchema("DSP noise rate from 0 through 31. Applied when source_type=noise, or when it is the only source field.", 0, 31))
                    put("envelope_mode", enumSchema("Active envelope system.", listOf("adsr", "gain")))
                    put("attack_rate", integerSchema("ADSR attack rate; 0 is slowest and 15 is fastest.", 0, 15))
                    put("decay_rate", integerSchema("ADSR decay rate from 0 through 7.", 0, 7))
                    put("sustain_level", integerSchema("ADSR sustain level from 0 through 7.", 0, 7))
                    put("sustain_rate", integerSchema("ADSR held-note fade rate from 0 through 31; 0 holds.", 0, 31))
                    put("gain_mode", enumSchema("Gain envelope shape.", listOf("fixed", "linear_fall", "exponential_fall", "linear_rise", "bent_rise")))
                    put("gain_value", integerSchema("Gain level 0 through 127 in fixed mode, or rate 0 through 31 in a rate mode.", 0, 127))
                    put("tuning_mode", enumSchema("Explicit tuning representation to apply. Use source_relative with transpose/fine, or native with native_pitch.", listOf("source_relative", "native")))
                    put("native_pitch", integerSchema("Exact native 8.8 tuning value. Applied with tuning_mode=native, or when no source-relative field is supplied.", 0, 65535))
                    put("transpose_semitones", integerSchema("Absolute source-relative transpose from -24 through 24 semitones. Selects source-relative tuning when tuning_mode is omitted.", -24, 24))
                    put("fine_tune_cents", integerSchema("Absolute source-relative fine tuning from -50 through 50 cents. Selects source-relative tuning when tuning_mode is omitted.", -50, 50))
                })
                put("required", JsonArray(listOf(
                    "index", "expected_srcn", "expected_adsr1", "expected_adsr2", "expected_gain",
                    "expected_native_pitch", "expected_name",
                ).map(::JsonPrimitive)))
                put("additionalProperties", false)
            })
        }

        private fun integerArraySchema(description: String, minimum: Int, maximum: Int) = buildJsonObject {
            put("type", "array")
            put("description", description)
            put("items", buildJsonObject {
                put("type", "integer")
                put("minimum", minimum)
                put("maximum", maximum)
            })
        }

        private fun enumArraySchema(description: String, values: List<String>) = buildJsonObject {
            put("type", "array")
            put("description", description)
            put("items", buildJsonObject {
                put("type", "string")
                put("enum", JsonArray(values.map(::JsonPrimitive)))
            })
        }

        private fun enumSchema(description: String, values: List<String>) = buildJsonObject {
            put("type", "string")
            put("description", description)
            put("enum", JsonArray(values.map(::JsonPrimitive)))
        }

        private fun booleanSchema(description: String) = buildJsonObject {
            put("type", "boolean")
            put("description", description)
        }

        private fun integerMapSchema(description: String) = buildJsonObject {
            put("type", "object")
            put("description", description)
            put("additionalProperties", buildJsonObject { put("type", "integer") })
        }
    }
}
