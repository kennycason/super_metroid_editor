package com.supermetroid.editor.data

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.Required
import kotlinx.serialization.Transient
import kotlin.random.Random

const val TILE_EDIT_LAYER_1 = 1
const val TILE_EDIT_LAYER_2 = 2

/**
 * A single tile edit: records what one block changed from/to.
 * The block word is the full 16-bit value (metatile index + flip + block type).
 * Layer 1 edits also carry BTS; embedded Layer 2 edits ignore BTS and store
 * only metatile + flip bits in the block word.
 */
@Serializable
data class TileEdit(
    val blockX: Int,
    val blockY: Int,
    val oldBlockWord: Int,   // previous 16-bit block word
    val newBlockWord: Int,   // new 16-bit block word
    val oldBts: Int = 0,     // previous BTS byte
    val newBts: Int = 0,     // new BTS byte
    val layer: Int = TILE_EDIT_LAYER_1
)

/**
 * A single undoable operation: one or more tile edits applied together,
 * optionally combined with PLM and enemy changes.
 */
@Serializable
data class EditOperation(
    val description: String,
    val edits: List<TileEdit> = emptyList(),
    val plmAdds: List<PlmChange> = emptyList(),
    val plmRemoves: List<PlmChange> = emptyList(),
    /** Scope used by PLM changes (historical serialized field name retained). */
    val itemScope: ItemStateScope? = null,
    val enemyAdds: List<EnemyChange> = emptyList(),
    val enemyRemoves: List<EnemyChange> = emptyList(),
    val enemyUpdates: List<EnemyUpdate> = emptyList(),
    val scrollEdits: List<ScrollChange> = emptyList(),
    val stateDataBefore: StateDataChange? = null,
    val stateDataAfter: StateDataChange? = null,
    val fxBefore: FxChange? = null,
    val fxAfter: FxChange? = null,
    /** A placed door must undo its appended connection together with the layout and cap after reload. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val appendedDoor: DoorChange? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val appendedProjectDoor: ProjectDoorDefinition? = null,
    @Transient val doorConnectionHistory: DoorConnectionHistory? = null,
    @Transient val libraryBackgroundChange: LibraryBackgroundChange? = null,
    @Transient val embeddedLayer2Change: EmbeddedLayer2Change? = null,
    /** Layout and object records from the same gesture share this sequence number. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val historyOrder: Long? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val plmHistory: RoomPlmHistory? = null,
    /** Keep the original project key so earlier reskins retain their joint layout and state undo boundary. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    @kotlinx.serialization.SerialName("regionReskin")
    val roomReskin: Boolean = false,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val cameraChange: RoomCameraChange? = null,
) {
    fun hasNonLayoutChanges(): Boolean =
        cameraChange != null || plmHistory != null || plmAdds.isNotEmpty() || plmRemoves.isNotEmpty() || enemyAdds.isNotEmpty() ||
            enemyRemoves.isNotEmpty() || enemyUpdates.isNotEmpty() || scrollEdits.isNotEmpty() ||
            stateDataBefore != null || stateDataAfter != null || fxBefore != null || fxAfter != null
}

/** [stateId] identifies the state holding the history record. Room-wide records use null. */
@Serializable
data class RoomPlmHistory(val stateId: String?, val before: RoomPlmHistorySnapshot, val after: RoomPlmHistorySnapshot)

/** Only resources changed by the operation are included. Empty lists represent cleared resources. */
@Serializable
data class RoomPlmHistorySnapshot(
    val commonChanges: List<PlmChange>? = null,
    val stateChanges: Map<String, List<PlmChange>> = emptyMap(),
    val saveSpawns: List<SaveStationSpawnChange>? = null,
    val commonScrollCommands: Map<String, List<ScrollCommand>>? = null,
    val stateScrollCommands: Map<String, Map<String, List<ScrollCommand>>> = emptyMap(),
)

/** Session history for a visual connection edit or a reset to the native door. */
data class DoorConnectionHistory(
    val roomId: Int, val index: Int, val doorDefPtr: Int,
    val before: List<DoorChange>, val after: List<DoorChange>,
)

@Serializable
data class LibraryBackgroundEdits(
    val sourcePointer: Int,
    val widthTiles: Int,
    val heightTiles: Int,
    /** Sparse row-major SNES tilemap words. */
    val words: Map<Int, Int>,
)

data class LibraryBackgroundChange(
    val roomId: Int,
    val before: Map<String, LibraryBackgroundState>,
    val after: Map<String, LibraryBackgroundState>,
)

data class LibraryBackgroundState(
    val pointer: Int?,
    val edits: LibraryBackgroundEdits?,
    val reskinPointer: Int? = null,
)

data class EmbeddedLayer2Change(val roomId: Int, val layoutId: String, val before: Boolean?, val after: Boolean)

/**
 * Authoring scope for room PLMs, including items, stations, gates and triggers.
 *
 * [ALL_STATES] is stored in [RoomEdits.plmChanges], so it applies to every
 * current room state and to conditions authored later. [THIS_STATE] is stored
 * in [RoomStateEdits.plmChanges].
 */
@Serializable
enum class ItemStateScope {
    THIS_STATE,
    ALL_STATES,
}

@Serializable
data class EnemyUpdate(
    val old: EnemyChange,
    val new: EnemyChange
)

/**
 * A PLM (Post Load Modification) change: add or remove a PLM entry.
 * Used for item placement and other PLM edits.
 */
@Serializable
data class PlmChange(
    val action: String,      // "add" or "remove"
    val plmId: Int,
    val x: Int,
    val y: Int,
    val param: Int = 0,
    val greyDoorUnlock: GreyDoorUnlock? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val switchOptions: SwitchOptions = SwitchOptions.DEFAULT,
)

/** Optional appearance and behaviour of a managed switch. Art includes both flip bits. */
@Serializable
data class SwitchOptions(
    val pressedArt: Int? = null,
    val toggle: Boolean = false,
    val halfHeight: Boolean = false,
) {
    init { require(pressedArt == null || pressedArt in 0..0xFFF) { "Pressed art must be a metatile with optional flips." } }
    companion object { val DEFAULT = SwitchOptions() }
}

@Serializable
data class GreyDoorUnlock(
    val condition: ProjectRoomStateCondition?,
    val openAutomatically: Boolean = false,
    val asmPredicate: String? = null,
) {
    init {
        require((condition == null) != (asmPredicate == null)) { "A grey door needs one typed or ASM condition." }
    }
}

/**
 * A custom scroll command: sets a screen's scroll value when a scroll trigger PLM fires.
 * Used to build command data for new B703 PLMs.
 */
@Serializable
data class ScrollCommand(
    val screenIndex: Int,    // flat index: screenY * roomWidth + screenX
    val scrollValue: Int     // 0=Red, 1=Blue, 2=Green
)

/**
 * Override for one load-station table entry (historically called AreaSave by
 * tools). Save station PLMs reference area + indices 0..7. Coordinates are
 * stored as raw 16-bit values, matching ROM encoding; Samus X may intentionally
 * be negative in two's-complement form.
 */
@Serializable
data class SaveStationSpawnChange(
    val area: Int,
    val saveIndex: Int,
    val roomId: Int,
    val doorPtr: Int,
    val scrollX: Int,
    val scrollY: Int,
    val samusY: Int,
    val samusX: Int,
    val autoDerived: Boolean = false,
    /** True when this override intentionally releases an old load-station slot. */
    val clearSlot: Boolean = false,
) {
    companion object {
        /** Match the unused save records in the base ROM. */
        fun cleared(area: Int, saveIndex: Int) = SaveStationSpawnChange(
            area = area,
            saveIndex = saveIndex,
            roomId = 0,
            doorPtr = 0,
            scrollX = 0x0400,
            scrollY = 0x0400,
            samusY = 0x00B0,
            samusX = 0,
            autoDerived = true,
            clearSlot = true,
        )
    }
}

/**
 * A door property change: modify one field of a door entry.
 */
@Serializable
data class DoorChange(
    val doorIndex: Int,
    val destRoomPtr: Int,
    val bitflag: Int,
    val doorCapCode: Int,
    val screenX: Int,
    val screenY: Int,
    val distFromDoor: Int,
    val entryCode: Int,
    /** An append to a native list. Plain overrides must still name an existing slot. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val added: Boolean = false,
)

/**
 * Address-independent destination used by a project-owned room door.
 *
 * Existing ROM rooms use `rom:91F8`; project rooms use `project:room-1`.
 * `rom:0000` represents the native two-byte elevator placeholder.
 * The build planner resolves both forms only after every new room header has
 * been allocated, so room-to-room links never depend on a preview address.
 */
@Serializable
data class ProjectDoorDefinition(
    var destination: String,
    var bitflag: Int,
    var doorCapCode: Int,
    var screenX: Int,
    var screenY: Int,
    var distFromDoor: Int,
    var entryCode: Int,
    /** Source DoorDef pointer, used only to preserve/remap cloned door-specific FX. */
    val sourceDoorDefPtr: Int = 0,
    /** Checked bank-$8F symbol; no preview address is persisted for executable source. */
    val arrivalAsmLabel: String? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val cameraIdentity: String = "",
)

@Serializable
data class ProjectFxEntry(
    val doorSelect: Int = 0,
    val liquidSurfaceStart: Int = 0xFFFF,
    val liquidSurfaceNew: Int = 0xFFFF,
    val liquidSpeed: Int = 0,
    val liquidDelay: Int = 0,
    val fxType: Int = 0,
    val fxBitA: Int = 0,
    val fxBitB: Int = 0,
    val fxBitC: Int = 0,
    val paletteFxBitflags: Int = 0,
    val tileAnimBitflags: Int = 0,
    val paletteBlend: Int = 0,
)

@Serializable
data class ProjectEnemyEntry(
    val id: Int,
    val x: Int,
    val y: Int,
    val initParam: Int = 0,
    val properties: Int = 0,
    val extra1: Int = 0,
    val extra2: Int = 0,
    val extra3: Int = 0,
)

@Serializable
data class ProjectEnemyGfxEntry(
    val speciesId: Int,
    val paletteIndex: Int,
)

@Serializable
data class ProjectPlmEntry(
    val id: Int,
    val x: Int,
    val y: Int,
    val param: Int = 0,
    val greyDoorUnlock: GreyDoorUnlock? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val switchOptions: SwitchOptions = SwitchOptions.DEFAULT,
)

/** Complete initial state payload for a project-owned room. */
@Serializable
data class ProjectNewRoomState(
    /** Base64 of the decompressed level/BTS/(optional) embedded Layer 2 payload. */
    val levelDataBase64: String,
    var tileset: Int,
    var musicData: Int = 0,
    var musicTrack: Int = 0,
    val fxEntries: MutableList<ProjectFxEntry> = mutableListOf(ProjectFxEntry()),
    val enemies: MutableList<ProjectEnemyEntry> = mutableListOf(),
    val enemyGfx: MutableList<ProjectEnemyGfxEntry> = mutableListOf(),
    var bgScrolling: Int = 0,
    val scrollData: MutableList<Int> = mutableListOf(),
    var xraySpecialCasingPtr: Int = 0,
    var mainAsmPtr: Int = 0,
    val plms: MutableList<ProjectPlmEntry> = mutableListOf(),
    var bgDataPtr: Int = 0,
    var setupAsmPtr: Int = 0,
    /** Population terminator's kill quota, independent from the number of spawned actors. */
    val enemyKillCount: Int = 0,
    /** Independent creation-seed command streams, keyed by PLM row rather than a ROM pointer. */
    val scrollCommands: Map<Int, List<ScrollCommand>> = emptyMap(),
)

@Serializable
data class ProjectNewRoomHeader(
    var index: Int,
    var area: Int,
    var mapX: Int,
    var mapY: Int,
    var width: Int,
    var height: Int,
    var upScroller: Int = 0x70,
    var downScroller: Int = 0xA0,
    var creBitflag: Int = 0,
)

@Serializable
enum class ProjectNewRoomOrigin { BLANK, CLONED }

/**
 * A room owned by the project rather than by the input ROM.
 *
 * [id] is the durable identity. [previewRoomId] is a rebuildable workspace
 * address that lets the existing editor inspect the room through RomParser; it
 * is never used to resolve an exported door or treated as project identity.
 */
@Serializable
data class ProjectNewRoom(
    val id: String,
    var previewRoomId: Int = 0,
    /** Rebuildable workspace DoorDef pointers, parallel to [doors]; never semantic identity. */
    val previewDoorDefPtrs: MutableList<Int> = mutableListOf(),
    var name: String,
    var handle: String,
    val origin: ProjectNewRoomOrigin,
    /** Durable clone provenance when the source is another project-owned room. */
    val sourceProjectRoomId: String? = null,
    /** Native/preview pointer retained for ROM-room provenance and older projects. */
    val sourceRoomId: Int? = null,
    val header: ProjectNewRoomHeader,
    val initialState: ProjectNewRoomState,
    val doors: MutableList<ProjectDoorDefinition> = mutableListOf(),
    // Read and preserve the short-lived beta field in existing projects only.
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val subareaName: String? = null,
)

/**
 * An enemy population change: add, remove, or update an enemy entry.
 * Coordinates are in pixels (same units as the ROM's enemy population data).
 * extra1/extra2/extra3 are the 3 trailing 16-bit fields per entry that must
 * be preserved to avoid crashes (graphics hint, speed, speed2).
 */
@Serializable
data class EnemyChange(
    val action: String,       // "add", "remove", or "update"
    val enemyId: Int,
    val x: Int,
    val y: Int,
    val initParam: Int = 0,
    val properties: Int = 0,
    val extra1: Int = 0,
    val extra2: Int = 0,
    val extra3: Int = 0,
    val origX: Int = 0,       // for "remove"/"update": match the original position
    val origY: Int = 0,
    /** Exact state-local slot for CAS-backed edits; null preserves legacy coordinate matching. */
    val origIndex: Int? = null,
)

/**
 * A room scroll change: set a single screen's scroll value.
 * Values: 0x00=Red (camera blocked), 0x01=Blue (normal),
 * 0x02=Green (open with a lower vertical clamp offset / "show floor").
 */
@Serializable
data class ScrollChange(
    val screenX: Int,
    val screenY: Int,
    val oldValue: Int,
    val newValue: Int
)

/**
 * An FX field change: modify one or more fields of the default FX entry.
 * Only non-null fields are applied on export.
 */
@Serializable
data class FxChange(
    val fxType: Int? = null,
    val liquidSurfaceStart: Int? = null,
    val liquidSurfaceNew: Int? = null,
    val liquidSpeed: Int? = null,
    val liquidDelay: Int? = null,
    val fxBitA: Int? = null,
    val fxBitB: Int? = null,
    val fxBitC: Int? = null,
    val paletteFxBitflags: Int? = null,
    val tileAnimBitflags: Int? = null,
    val paletteBlend: Int? = null
)

/**
 * A state data field change: modify header-level room properties.
 * Only non-null fields are applied on export.
 */
@Serializable
data class StateDataChange(
    val tileset: Int? = null,
    val musicData: Int? = null,
    val musicTrack: Int? = null,
    val bgScrolling: Int? = null
)

/**
 * Serialized, address-independent description of a room-state selector.
 *
 * [routineCode] records a vanilla engine routine for validation and exact
 * round-tripping. Generated SMEDIT predicates use zero because their shared
 * routine address is allocated at export. [kind] and [argumentKind] let the
 * editor present semantic controls instead of raw routine addresses.
 */
@Serializable
data class ProjectRoomStateCondition(
    val kind: ProjectRoomStateConditionKind,
    val argumentKind: ProjectRoomStateConditionArgumentKind,
    val argument: Int? = null,
    val routineCode: Int,
    /**
     * Generated SMEDIT predicates can reverse their test without requiring a
     * second condition kind (for example, "Missiles below 25" or "Varia not
     * collected"). Vanilla selectors always leave this false.
     */
    val negated: Boolean = false,
    /** Child predicates for [ProjectRoomStateConditionKind.ALL_OF] and [ProjectRoomStateConditionKind.ANY_OF]. */
    val children: List<ProjectRoomStateCondition> = emptyList(),
    /** Stable authored DoorDef identity, mutually exclusive with a numeric [argument]. */
    val sourceDoor: ProjectSourceDoorReference? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val wramComparison: WramComparison? = null,
)

@Serializable
enum class WramReadWidth(val byteCount: Int, val fullMask: Int) {
    BYTE(1, 0xFF),
    WORD(2, 0xFFFF),
}

@Serializable
data class WramComparison(
    val address: Int,
    val width: WramReadWidth,
    val value: Int,
    val mask: Int = width.fullMask,
) {
    fun validationError(): String? = when {
        address !in 0x7E0000..0x7FFFFF -> "Use a WRAM address from \$7E0000 through \$7FFFFF."
        width == WramReadWidth.WORD && address and 0xFFFF == 0xFFFF -> "A word must fit within one WRAM bank."
        value !in 0..width.fullMask || mask !in 0..width.fullMask -> "The mask and value must fit the read width."
        else -> null
    }
}

/** A declaration identity, NOT the door's current BTS index or allocated ROM pointer. */
@Serializable
data class ProjectSourceDoorReference(val roomId: Int, val identity: Int, val projectRoomId: String? = null) {
    init {
        require((if (projectRoomId == null) roomId in 0x8000..0xFFFF else roomId == 0 && projectRoomId.isNotBlank()) && identity in 0..65535) { "Invalid source DoorDef identity." }
    }
    val entryLabel: String get() = "SmeditDoors_${projectRoomId?.let { "Project_" + it.encodeToByteArray().joinToString("") { b -> (b.toInt() and 255).toString(16).uppercase().padStart(2, '0') } } ?: roomId.toString(16).uppercase().padStart(4, '0')}_Door_${identity}_Entry"
    val caption: String get() = "${projectRoomId?.let { "Project room $it" } ?: "Room $" + roomId.toString(16).uppercase().padStart(4, '0')} · door ID $identity"
    fun resolveRoomId(identities: Map<Int, String>): Int = if (projectRoomId == null) roomId else
        requireNotNull(identities.entries.singleOrNull { it.value == projectRoomId }?.key) { "Referenced project room $projectRoomId is missing or ambiguous." }
    companion object {
        fun fromEntryLabel(label: String): ProjectSourceDoorReference? {
            Regex("SmeditDoors_Project_([0-9A-F]+)_Door_(0|[1-9][0-9]*)_Entry").matchEntire(label)?.let { match ->
                val encoded = match.groupValues[1]
                if (encoded.length % 2 != 0) return null
                val bytes = encoded.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                val id = bytes.decodeToString()
                val identity = match.groupValues[2].toIntOrNull() ?: return null
                return if (id.isNotBlank() && id.encodeToByteArray().contentEquals(bytes) && identity in 0..65535)
                    ProjectSourceDoorReference(0, identity, id) else null
            }
            val match = Regex("SmeditDoors_([0-9A-F]{4})_Door_(0|[1-9][0-9]*)_Entry").matchEntire(label) ?: return null
            val roomId = match.groupValues[1].toInt(16)
            val identity = match.groupValues[2].toIntOrNull() ?: return null
            return if (roomId in 0x8000..0xFFFF && identity in 0..65535) ProjectSourceDoorReference(roomId, identity) else null
        }
    }
}

@Serializable
enum class ProjectRoomStateConditionKind {
    DEFAULT,
    INCOMING_DOOR,
    AREA_MAIN_BOSS_DEAD,
    NEVER,
    EVENT_SET,
    AREA_BOSS_BIT_SET,
    MORPH_BALL_COLLECTED,
    MORPH_BALL_AND_MISSILES,
    POWER_BOMBS_COLLECTED,
    SPEED_BOOSTER_COLLECTED,
    EQUIPMENT_COLLECTED,
    BEAM_COLLECTED,
    MISSILE_CAPACITY_AT_LEAST,
    SUPER_MISSILE_CAPACITY_AT_LEAST,
    POWER_BOMB_CAPACITY_AT_LEAST,
    ENERGY_CAPACITY_AT_LEAST,
    RESERVE_CAPACITY_AT_LEAST,
    ITEM_PICKUP_COLLECTED,
    BOSS_DEFEATED,
    EQUIPMENT_EQUIPPED,
    BEAM_EQUIPPED,
    CURRENT_ENERGY_AT_LEAST,
    CURRENT_MISSILES_AT_LEAST,
    CURRENT_SUPER_MISSILES_AT_LEAST,
    CURRENT_POWER_BOMBS_AT_LEAST,
    CURRENT_RESERVE_ENERGY_AT_LEAST,
    DOOR_BIT_SET,
    CHOZO_BLOCK_DESTROYED,
    ESCAPE_ACTIVE,
    ALL_OF,
    ANY_OF,
    ROOM_ENEMY_QUOTA_MET,
    WRAM_EQUALS;

    val isRoomSelectorKind: Boolean get() = this != ROOM_ENEMY_QUOTA_MET && this != WRAM_EQUALS
}

@Serializable
enum class ProjectRoomStateConditionArgumentKind {
    NONE,
    EVENT_ID,
    BOSS_BIT_MASK,
    DOOR_POINTER,
    EQUIPMENT_MASK,
    BEAM_MASK,
    CAPACITY,
    ITEM_BIT_INDEX,
    AREA_AND_BOSS_MASK,
    DOOR_BIT_INDEX,
    CHOZO_BLOCK_BIT_INDEX,
    CHILDREN,
}

/**
 * Stable project-level resource identities for one room state.
 *
 * These are deliberately not ROM addresses. States with the same resource ID
 * are linked; an edit can either retain that link or fork one state using
 * copy-on-write. Existing ROM pointers are used only when initially assigning
 * these IDs and may move freely during export.
 */
@Serializable
data class RoomStateResourceLinks(
    val level: String,
    val effects: String,
    val enemies: String,
    val enemyGraphics: String,
    val scrolling: String,
    val placedObjects: String,
    val background: String,
    val specialXray: String,
)

/**
 * State-scoped edits and identity within an existing [RoomEdits] entry.
 *
 * Existing states retain their [sourceStateIndex] so their source record can
 * be verified before writing. New states will have no source index and are
 * allocated by the state-graph writer. [id] remains stable across reordering
 * and ROM relocation.
 */
@Serializable
data class RoomStateEdits(
    val id: String,
    val sourceStateIndex: Int? = null,
    /** Original ROM state whose 26-byte record seeds a newly authored state. */
    val templateSourceStateIndex: Int? = null,
    val sourceCondition: ProjectRoomStateCondition? = null,
    var condition: ProjectRoomStateCondition,
    var resources: RoomStateResourceLinks,
    var conditionChanged: Boolean = false,
    var resourcesChanged: Boolean = false,
    /** True when this state's level pointer must be linked to another state in [resources.level]. */
    var levelResourceChanged: Boolean = false,
    val operations: MutableList<EditOperation> = mutableListOf(),
    val plmChanges: MutableList<PlmChange> = mutableListOf(),
    val enemyChanges: MutableList<EnemyChange> = mutableListOf(),
    val scrollChanges: MutableList<ScrollChange> = mutableListOf(),
    var fxChange: FxChange? = null,
    /**
     * Overrides for FX entries selected by a particular incoming door.
     * Keys are four-digit hexadecimal door-definition pointers (for example,
     * "A18C"). The default doorSelect=0 entry remains in [fxChange].
     */
    val doorFxChanges: MutableMap<String, FxChange> = mutableMapOf(),
    var stateDataChange: StateDataChange? = null,
    val customScrollCommands: MutableMap<String, MutableList<ScrollCommand>> = mutableMapOf(),
    /** Disposable source preview; never a second persisted copy of state fields. */
    @kotlinx.serialization.Transient var asmStatePropertiesProjection: StateDataChange? = null,
    @kotlinx.serialization.Transient var asmConditionProjection: ProjectRoomStateCondition? = null,
    var libraryBackgroundEdits: LibraryBackgroundEdits? = null,
    /** Null inherits the original state pointer. Zero explicitly clears the program. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    var libraryBackgroundPointer: Int? = null,
    /** Only a matching, automatically chosen program may be replaced by another room reskin. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    var reskinBackgroundPointer: Int? = null,
) {
    val effectiveCondition: ProjectRoomStateCondition get() = asmConditionProjection ?: condition
    val effectiveStateDataChange: StateDataChange? get() = asmStatePropertiesProjection ?: stateDataChange
    val hasEdits: Boolean get() =
        conditionChanged || resourcesChanged || levelResourceChanged || operations.isNotEmpty() ||
            plmChanges.isNotEmpty() || enemyChanges.isNotEmpty() ||
            scrollChanges.isNotEmpty() || fxChange != null || doorFxChanges.isNotEmpty() ||
            stateDataChange != null || customScrollCommands.isNotEmpty() || libraryBackgroundEdits != null || libraryBackgroundPointer != null
}

/**
 * Room header change: modify the 11-byte room header in bank $8F.
 * Only non-null fields are applied on export. Field names match the Room data class.
 *
 * Header layout (relative to room PC offset):
 *   Byte 0: index, 1: area, 2: mapX, 3: mapY, 4: width, 5: height,
 *   6: upScroller, 7: downScroller, 8: creBitflag, 9-10: doorOut (LE word)
 */
@Serializable
data class RoomHeaderChange(
    val index: Int? = null,          // Byte 0: room index (0-255)
    val area: Int? = null,           // Byte 1: 0-6 (Crateria, Brinstar, Norfair, Wrecked Ship, Maridia, Tourian, Ceres)
    val mapX: Int? = null,           // Byte 2: 0-63 minimap X position
    val mapY: Int? = null,           // Byte 3: engine-safe minimap Y position 0-30 (row 31 is padding)
    val width: Int? = null,          // Byte 4: room width in screens (1-15)
    val height: Int? = null,         // Byte 5: room height in screens (1-15)
    val upScroller: Int? = null,     // Byte 6: screen-edge up scroller threshold (0x70 default, 0x90 grapple)
    val downScroller: Int? = null,   // Byte 7: screen-edge down scroller threshold (0xA0 default)
    val creBitflag: Int? = null,     // Byte 8: 0x00=no CRE, 0x01=CRE used, 0x02=has BG, 0x05=CRE+BG
    val doorOut: Int? = null,        // Bytes 9-10: door out pointer (16-bit, within bank $8F)
)

/**
 * Per-room edit state: all operations applied to a specific room.
 */
@Serializable
data class RoomEdits(
    val roomId: Int,             // e.g. 0x91F8
    /** Ordered, stable room-state manifest. Empty in projects saved before state-scoped editing. */
    val states: MutableList<RoomStateEdits> = mutableListOf(),
    /** True when selector count/order/encoded sizes require an out-of-line graph rebuild. */
    var stateGraphChanged: Boolean = false,
    /** Tile/BTS edits owned by a complete level resource, whether shared or unique. */
    val levelResourceOperations: MutableMap<String, MutableList<EditOperation>> = mutableMapOf(),
    val operations: MutableList<EditOperation> = mutableListOf(),
    val plmChanges: MutableList<PlmChange> = mutableListOf(),
    val doorChanges: MutableList<DoorChange> = mutableListOf(),
    val enemyChanges: MutableList<EnemyChange> = mutableListOf(),
    val scrollChanges: MutableList<ScrollChange> = mutableListOf(),
    var fxChange: FxChange? = null,
    var stateDataChange: StateDataChange? = null,
    var roomHeaderChange: RoomHeaderChange? = null,
    /** Custom scroll command data keyed by a unique command ID (e.g. "cmd_0", "cmd_1").
     *  Each entry is a list of (screenIndex, scrollValue) pairs.
     *  On export, each is written to free space in $8F and the PLM param is set to the address. */
    val customScrollCommands: MutableMap<String, MutableList<ScrollCommand>> = mutableMapOf(),
    val saveStationSpawns: MutableList<SaveStationSpawnChange> = mutableListOf(),
    /** PLMs are authored in project bank_8F.asm. Identity/format only; no duplicate object values. */
    var asmPlmSourceVersion: Int = 0,
    /** Initial per-screen scroll values live in bank_8F.asm; JSON stores ownership only. */
    var asmInitialScrollSourceVersion: Int = 0,
    /** FX header values live in project bank_83.asm; JSON stores ownership only. */
    var asmFxSourceVersion: Int = 0,
    /** Population and GFX macros share one authored bank_A1.asm buffer; JSON stores only ownership. */
    var asmEnemySourceVersion: Int = 0,
    /** Decoded layout/BTS/L2 declarations in project ASM; JSON stores ownership only. */
    var asmLayoutSourceVersion: Int = 0,
    /** Header scalars and ordinary state fields are authored in project bank_8F.asm. */
    var asmRoomPropertiesSourceVersion: Int = 0,
    @kotlinx.serialization.Transient var asmHeaderPropertiesProjection: RoomHeaderChange? = null,
    var asmStateSelectorsSourceVersion: Int = 0,
    @kotlinx.serialization.Transient var asmSelectorOrderProjection: List<String>? = null,
    /** Door fields and optional structural list are authored in bank_83.asm. */
    var asmDoorSourceVersion: Int = 0,
    @kotlinx.serialization.Transient var asmDoorProjection: List<DoorChange>? = null,
    /** Optional background plane overrides keyed by the same shared layout IDs as tile edits. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val embeddedLayer2Overrides: MutableMap<String, Boolean> = mutableMapOf(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val cameraEntries: MutableMap<String, DoorCameraSetup> = mutableMapOf(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val cameraPresets: MutableList<RoomCameraPreset> = mutableListOf(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val cameraTriggers: MutableList<RoomCameraTrigger> = mutableListOf(),
) {
    val effectiveDoorChanges: List<DoorChange> get() = asmDoorProjection ?: doorChanges
    val effectiveStates: List<RoomStateEdits> get() = asmSelectorOrderProjection?.mapNotNull { id -> states.firstOrNull { it.id == id } } ?: states
    val effectiveHeaderChange: RoomHeaderChange? get() = asmHeaderPropertiesProjection?.copy(
        width = roomHeaderChange?.width, height = roomHeaderChange?.height, doorOut = roomHeaderChange?.doorOut,
    ) ?: roomHeaderChange
    val effectiveStateDataChange: StateDataChange? get() = stateDataChange
    val hasEdits: Boolean get() =
        asmDoorSourceVersion != 0 || asmStateSelectorsSourceVersion != 0 || asmRoomPropertiesSourceVersion != 0 || asmLayoutSourceVersion != 0 || asmPlmSourceVersion != 0 || asmInitialScrollSourceVersion != 0 || asmFxSourceVersion != 0 || asmEnemySourceVersion != 0 || stateGraphChanged || levelResourceOperations.values.any { it.isNotEmpty() } ||
            embeddedLayer2Overrides.isNotEmpty() || states.any { it.hasEdits } || operations.isNotEmpty() || plmChanges.isNotEmpty() || doorChanges.isNotEmpty() ||
        enemyChanges.isNotEmpty() || scrollChanges.isNotEmpty() || fxChange != null ||
        stateDataChange != null || roomHeaderChange != null || customScrollCommands.isNotEmpty() ||
        saveStationSpawns.isNotEmpty() || cameraEntries.isNotEmpty() || cameraPresets.isNotEmpty() || cameraTriggers.isNotEmpty()
}

/**
 * Per-metatile default override: block type + BTS for a specific tileset.
 * Key format in the project map: "tilesetId:metatileIndex" (e.g., "12:82").
 */
@Serializable
data class TileDefaultOverride(
    val blockType: Int,
    val bts: Int = 0
)

/**
 * A single patch write operation: write bytes at an unheadered ROM PC offset.
 * Equivalent to one IPS record.
 */
@Serializable
data class PatchWrite(
    val offset: Long,         // unheadered PC offset (not SNES address)
    val bytes: List<Int>,     // byte values 0x00-0xFF
    /** Optional bytes that must be present before this fixed write is applied. */
    val expectedBytes: List<Int>? = null,
)

/** A patch's claim on a non-ROM runtime or identifier resource. */
@Serializable
data class PatchResourceClaim(
    val namespace: String,
    val start: Int,
    val endInclusive: Int = start,
    val label: String = "",
    val access: String = "exclusive",
    val sharedGroup: String? = null,
)

/**
 * Patch-declared placeable item metadata outside the vanilla PLM catalog.
 * Most custom items also expose an inventory bit to the emulator UI. Runtime
 * effect pickups such as Hyper Beam set [inventoryTracked] to false: they can
 * still be placed and rendered, but do not pretend to own a Samus inventory
 * bit or pause-menu entry.
 */
@Serializable
data class CustomItemDef(
    val id: String,
    var name: String,
    var shortLabel: String,
    var description: String = "",
    var source: String = "patch",
    var inventoryTracked: Boolean = true,
    var itemWordAddress: Int = 0x09A4,
    var bitMask: Int = 0,
    var iconX: Int = 0,
    var iconY: Int = 0,
    var category: String = "Major",
    var visiblePlmId: Int? = null,
    var chozoPlmId: Int? = null,
    var hiddenPlmId: Int? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val longBeamOrbColor: Int? = null,
    /** Effective room icon supplied by the owning patch. */
    @kotlinx.serialization.Transient
    val pickupGraphics: List<Int>? = null,
)

@Serializable
data class PickupAppearance(
    val fanfareText: String? = null,
    val inventoryName: String? = null,
    /** Two 16×16 frames in native, indexed 4bpp format. */
    val graphics: List<Int>? = null,
)

/**
 * A named, toggleable patch: a collection of write operations.
 * Config patches (configType != null) use a GUI to set parameters; writes may be
 * computed at export time from configValue instead of stored in writes.
 */
@Serializable
data class SmPatch(
    val id: String,
    var name: String,
    var description: String = "",
    var enabled: Boolean = false,
    val writes: MutableList<PatchWrite> = mutableListOf(),
    var configType: String? = null,
    var configValue: Int? = null,
    var configData: MutableMap<String, Int>? = null,
    val customItems: MutableList<CustomItemDef> = mutableListOf(),
    /** Headerless input-ROM SHA-256 values this fixed patch was authored for. */
    val compatibleRomHashes: MutableList<String> = mutableListOf(),
    /** Runtime/identifier resources used even when ROM write ranges do not overlap. */
    val resources: MutableList<PatchResourceClaim> = mutableListOf(),
    /** Optional variant family in which only one patch may be enabled. */
    var exclusiveGroup: String? = null,
    /** Patch IDs that cannot safely coexist with this patch. Unlike
     * [exclusiveGroup], this supports one patch conflicting with several
     * otherwise unrelated features. The relationship is treated symmetrically. */
    val incompatiblePatchIds: MutableList<String> = mutableListOf(),
    /** Options-screen label for the environmental damage preset selector. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    var temperatureMenuLabel: String? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    var temperaturePresets: Map<String, TemperaturePresetSetting> = emptyMap(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    var temperaturePresetOrder: List<String> = emptyList(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    var temperatureDefaultPreset: String? = null,
    /** Custom pickup names keyed by the stable Long Beam item IDs. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    var longBeamNames: Map<String, String> = emptyMap(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    var pickupAppearance: Map<String, PickupAppearance> = emptyMap(),
    /** Optional target for Skip Ceres + Intro. The load slot is resolved from the built room. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    var startStation: NewGameStation? = null,
)

@Serializable
data class NewGameStation(val roomKey: String, val x: Int, val y: Int)

@Serializable
data class TemperaturePresetSetting(
    val enabled: Boolean = true,
    val label: String? = null,
)

private val SHARED_ROM_RESOURCE_NAMESPACES = setOf("rom_hook", "rom_region")

/**
 * Whether [write] is covered by an explicitly shared ROM-address claim.
 * Callers may allow an overlap only when the other owner writes identical
 * bytes; the shared claim alone never authorizes replacement bytes.
 */
fun SmPatch.declaresSharedRomWrite(write: PatchWrite): Boolean {
    if (write.bytes.isEmpty()) return false
    val writeStart = write.offset
    val writeEnd = writeStart + write.bytes.size - 1L
    return resources.any { resource ->
        resource.access.equals("shared", ignoreCase = true) &&
            resource.namespace in SHARED_ROM_RESOURCE_NAMESPACES &&
            writeStart >= resource.start.toLong() &&
            writeEnd <= resource.endInclusive.toLong()
    }
}

/** Enabled patch variants that cannot safely coexist, grouped by family ID. */
fun Iterable<SmPatch>.enabledPatchVariantConflicts(): Map<String, List<SmPatch>> =
    mapNotNull { patch ->
        patch.exclusiveGroup
            ?.takeIf { it.isNotBlank() && patch.enabled }
            ?.let { it to patch }
    }
        .groupBy(keySelector = { it.first }, valueTransform = { it.second })
        .filterValues { it.size > 1 }

fun SmPatch.isDeclaredIncompatibleWith(other: SmPatch): Boolean =
    other.id in incompatiblePatchIds || id in other.incompatiblePatchIds

/** Enabled patch pairs that are explicitly known not to compose. */
fun Iterable<SmPatch>.enabledPatchIncompatibilities(): List<Pair<SmPatch, SmPatch>> {
    val enabled = filter(SmPatch::enabled)
    return enabled.indices.flatMap { first ->
        (first + 1 until enabled.size).mapNotNull { second ->
            (enabled[first] to enabled[second]).takeIf { (a, b) -> a.isDeclaredIncompatibleWith(b) }
        }
    }
}

/**
 * Custom tileset graphics data (base64-encoded raw 4bpp bytes).
 * URE (area-specific) keyed by tileset ID; CRE (common) is shared.
 * Enemy/boss sprite overrides are stored as base64-encoded PNG bytes keyed by species ID hex string (e.g. "E4BF").
 */
@Serializable
data class CommunitySamusInjectionArtifact(
    /** Versioned injector output understood by the desktop ROM exporter. */
    val formatId: String,
    /** IPS bytes downloaded from the provider or generated from the source PNG. */
    val ipsBase64: String,
    /** SHA-256 of the decoded IPS bytes. */
    val sha256: String,
    /** Exact clean, unheadered ROM body this IPS was generated against. */
    val baseRomSha256: String,
    val baseRomSize: Int,
    /** Required ROM body size before IPS records are applied. */
    val outputRomSize: Int,
    /** Git commit for the IPS provider or the injector used to generate it. */
    val providerRevision: String,
    /** Binds the injection payload to the PNG source saved beside it. */
    val sourceSheetSha256: String,
    val sourceUrl: String,
) {
    companion object {
        const val MAP_RANDOMIZER_IPS_V1 = "map-randomizer-samus-ips-v1"
        const val SPRITESOMETHING_IPS_V1 = "spritesomething-samus-ips-v1"
    }
}

@Serializable
data class CommunitySamusSpriteSource(
    /** Versioned SpriteSomething sheet layout understood by SMEDIT. */
    val formatId: String,
    /** Original PNG bytes. Keeping the source intact makes projects portable and round trips lossless. */
    val pngBase64: String,
    /** SHA-256 of the decoded base64 bytes, used to reject damaged or hand-edited project payloads. */
    val sha256: String,
    val sourceName: String,
    val displayName: String,
    val authors: List<String> = emptyList(),
    val category: String? = null,
    val catalogName: String? = null,
    val catalogVersion: Int? = null,
    val catalogRevision: String? = null,
    val sourceUrl: String? = null,
    /** Optional, portable ROM-ready build payload. */
    val injectionArtifact: CommunitySamusInjectionArtifact? = null,
    /** Upstream's font-compatible name for the end-credit roll. */
    val creditsName: String? = null,
)

@Serializable
data class TilesetGfxData(
    val varGfx: MutableMap<String, String> = mutableMapOf(),         // key = tilesetId, value = base64 raw 4bpp
    var creGfx: String? = null,                                       // base64 raw 4bpp, shared
    val tileTables: MutableMap<String, String> = mutableMapOf(),      // key = tilesetId, value = base64 raw variable metatile table
    var creTileTable: String? = null,                                  // base64 raw CRE metatile table, shared
    val enemyGfx: MutableMap<String, String> = mutableMapOf(),       // key = speciesId hex, value = base64 PNG bytes
    // Active keys use "enemy:<speciesHex>". Legacy "phantoon:*"/"kraid:*" keys are read only for reset/blocking.
    val spriteTileBlocks: MutableMap<String, String> = mutableMapOf(), // value = base64 raw 4bpp
    val palettes: MutableMap<String, String> = mutableMapOf(),        // key = tilesetId, value = base64 BGR555 (256 bytes raw)
    val spritePalettes: MutableMap<String, String> = mutableMapOf(),  // key = regionId (e.g. "samus_power"), value = base64 BGR555
    /** Source-address keys are checked against NativeSpriteAssets, never arbitrary ROM offsets. */
    val visualTileBlocks: MutableMap<String, String> = mutableMapOf(), // decoded native asset bytes
    val visualPalettes: MutableMap<String, String> = mutableMapOf(), // one exact 32-byte BGR555 row
    val paletteEffects: MutableMap<String, String> = mutableMapOf(),  // key = regionId or "tileset:N", value = effectId
    /** Project-owned community source; ROM injection is a separate guarded export layer. */
    var samusCommunitySource: CommunitySamusSpriteSource? = null,
)

/**
 * A single cell in a tile pattern: metatile index + block type + BTS + per-tile flips.
 * Encodes to the same 16-bit block word format the ROM uses.
 */
@Serializable
data class PatternCell(
    val metatile: Int,         // 0-1023 metatile index
    val blockType: Int = 0x8,  // upper 4 bits of block word
    val bts: Int = 0,
    val hFlip: Boolean = false,
    val vFlip: Boolean = false,
    val plmId: Int = 0,        // PLM ID (item/station/gate); 0 = none
    val plmParam: Int = 0      // PLM parameter byte
)

/**
 * A reusable tile pattern: a named rectangular grid of [PatternCell]s.
 * CRE patterns (tilesetId == null) use common metatiles (0–255 in a standard
 * tileset). URE patterns are specific to a tileset.
 */
@Serializable
data class TilePattern(
    val id: String,
    var name: String,
    val cols: Int,
    val rows: Int,
    val tilesetId: Int? = null,  // null = CRE (shared), otherwise tileset-specific
    val cells: MutableList<PatternCell?> = mutableListOf(),  // row-major: cells[row * cols + col]; null = empty
    var builtIn: Boolean = false,
    val noFlip: Boolean = false   // directional patterns (gates, doors) can't be flipped/rotated
) {
    fun getCell(r: Int, c: Int): PatternCell? {
        val idx = r * cols + c
        return if (idx in cells.indices) cells[idx] else null
    }

    fun setCell(r: Int, c: Int, cell: PatternCell?) {
        val idx = r * cols + c
        while (cells.size <= idx) cells.add(null)
        cells[idx] = cell
    }
}

/**
 * A single minimap tile edit: position + tile word value.
 */
@Serializable
data class MinimapTileEdit(
    val x: Int,
    val y: Int,
    val tileWord: Int,
)

/**
 * A map-station reveal override for one pause-map cell.
 *
 * Reveal data is stored separately from the visible minimap tilemap in the ROM.
 * Keeping it in the project prevents room moves and area reassignment from
 * leaving stale map-station coverage behind.
 */
@Serializable
data class MapStationTileEdit(
    val x: Int,
    val y: Int,
    val revealed: Boolean,
)

/**
 * Custom ASM code to be embedded in the ROM at export time.
 * The bytes are written to free space in the appropriate bank,
 * and the species header pointer is updated to the new address.
 */
@Serializable
data class CustomAsmEntry(
    val hexBytes: String,
    val sourceAsm: String = "",
    val label: String = "",
)

/**
 * Serializable N-SPC note edit used by the sound editor.
 */
@Serializable
data class MusicNoteEdit(
    val tick: Int,
    val duration: Int,
    val noteValue: Int,
    val velocity: Int = 15,
    val quantize: Int = 7,
    val instrument: Int = 0,
)

/**
 * Serializable N-SPC control command edit.
 */
@Serializable
data class MusicCommandEdit(
    val tick: Int,
    val command: Int,
    val params: List<Int> = emptyList(),
)

/** One typed sound-effect operand in the common SPC program, with an explicit base-byte guard. */
@Serializable
data class SoundEffectByteEdit(val expected: Int, val value: Int)

@Serializable
data class SoundEffectInstruction(val opcode: Int, val params: MutableList<Int> = mutableListOf())

@Serializable
data class SoundEffectVoiceProgram(val steps: MutableList<SoundEffectInstruction> = mutableListOf())

/** One independent program. Routing remains a verified native configuration in its library. */
@Serializable
data class SoundEffectProgram(
    val library: Int,
    val id: Int,
    val name: String,
    val routingId: Int,
    val voices: MutableList<SoundEffectVoiceProgram>,
    val baseline: MutableList<SoundEffectVoiceProgram>,
)

/**
 * One editable N-SPC channel in a saved music track edit.
 */
@Serializable
data class MusicChannelEdit(
    val notes: MutableList<MusicNoteEdit> = mutableListOf(),
    val commands: MutableList<MusicCommandEdit> = mutableListOf(),
)

/**
 * Saved instrument table entry. These are SPC RAM instrument table values,
 * not BRR sample bytes.
 */
@Serializable
data class MusicInstrumentEdit(
    val index: Int,
    val tableAddr: Int,
    val srcn: Int,
    val adsr1: Int,
    val adsr2: Int,
    val gain: Int,
    val pitchAdj: Int,
)

/** Shared instrument overrides owned by one song set, independently of its arrangements. */
@Serializable
data class MusicInstrumentBankEdit(
    val instruments: MutableMap<Int, MusicInstrumentEdit> = mutableMapOf(),
    /** Project-owned BRR samples in explicitly reserved directory entries. */
    val samples: MutableMap<Int, MusicSampleEdit> = mutableMapOf(),
)

@Serializable
data class MusicSampleEdit(
    val srcn: Int,
    val startAddr: Int,
    val brrBase64: String,
    val loopByteOffset: Int? = null,
    val name: String,
)

@Serializable
data class MusicTransferBlockEdit(
    val destAddr: Int,
    val dataBase64: String,
)

/** Editable model at import time; retained native streams may contain additional control data. */
@Serializable
data class MusicNativeBaselineEdit(
    val tempo: Int,
    val channels: MutableList<MusicChannelEdit> = mutableListOf(),
    /** Null only for projects saved before loop metadata was introduced. */
    val looping: Boolean? = null,
)

@Serializable
data class MusicNativePayloadEdit(
    val formatLabel: String = "",
    val sourceFileName: String = "",
    val sourcePlayIndex: Int = -1,
    val blocks: MutableList<MusicTransferBlockEdit> = mutableListOf(),
    /** Editable import baseline. Source blocks and samples remain intact after later edits. */
    val baseline: MusicNativeBaselineEdit,
)

/**
 * A saved piano-roll edit for one song set/play index.
 */
@Serializable
data class MusicTrackEdit(
    val songSet: Int,
    val playIndex: Int,
    val trackName: String = "",
    val tempo: Int,
    val channels: MutableList<MusicChannelEdit> = mutableListOf(),
    val nativePayload: MusicNativePayloadEdit? = null,
    /** Null only for projects saved before loop metadata was introduced. */
    val looping: Boolean? = null,
) {
    companion object {
        fun key(songSet: Int, playIndex: Int): String =
            "${songSet.toString(16).uppercase().padStart(2, '0')}:${playIndex.toString(16).uppercase().padStart(2, '0')}"
    }
}

/** Independent palette based on one native bank, with retained imported source bytes. */
@Serializable
data class MusicBankDefinition(
    val songSet: Int,
    val name: String,
    val sourceSongSet: Int,
    val sourceBlocks: MutableList<MusicTransferBlockEdit> = mutableListOf(),
)

/** The reset baseline of an authored track. Arrangement edits live in musicEdits. */
@Serializable
data class MusicTrackDefinition(
    val songSet: Int,
    val playIndex: Int,
    val name: String,
    val baseline: MusicNativeBaselineEdit,
)

/** A null definition marks a disabled original. Authored IDs may be reused after removal. */
@Serializable
data class ArchivedMusicTrack(
    val songSet: Int,
    val playIndex: Int,
    val definition: MusicTrackDefinition? = null,
    val edit: MusicTrackEdit? = null,
) {
    val key get() = MusicTrackEdit.key(songSet, playIndex)
}

@Serializable
enum class PatchSortOrder {
    NAME_ASCENDING,
    NAME_DESCENDING,
}

/**
 * Patch-list presentation choices that travel with the project and never affect ROM output.
 * [favoritePatchIds] is retained only to migrate favorites saved by older SMEDIT builds into
 * the application-wide config; current builds never mutate it.
 */
@Serializable
data class PatchBrowserSettings(
    var sortOrder: PatchSortOrder = PatchSortOrder.NAME_ASCENDING,
    var favoritesFirst: Boolean = true,
    val favoritePatchIds: MutableList<String> = mutableListOf(),
)

/** A custom credit group appended to the end-of-game credits scroll. */
@Serializable
data class ProjectCreditsGroup(
    var header: String = "",
    val names: MutableList<String> = mutableListOf(),
    val attribution: ProjectCreditAttribution? = null,
)

/** Full attribution survives the limited alphabet used by the in-game credit font. */
@Serializable
data class ProjectCreditAttribution(
    val id: String,
    val assetSlot: String,
    val assetName: String,
    val authors: List<String>,
    val sourceUrl: String? = null,
    val repositoryName: String? = null,
    val repositoryUrl: String? = null,
    val providerName: String? = null,
    val providerUrl: String? = null,
    val revision: String? = null,
)

/** Project-local editor preferences shared by all views. */
@Serializable
data class ProjectGeneralSettings(
    val patchBrowser: PatchBrowserSettings = PatchBrowserSettings(),
    var autoCreditsEnabled: Boolean = false,
)

/**
 * Opt-in project ASM mode. Source and binary files live beside the `.smedit`
 * file rather than being serialized into JSON; this records the portable
 * project contract and the immutable upstream revision they were seeded from.
 * asm/base/ separately retains the exact augmented source snapshot and its manifest.
 */
@Serializable
enum class ProjectRomBuildMode {
    PATCHED_ROM,
    ASM_SOURCE,
}

@Serializable
data class ProjectAsmWorkspaceSettings(
    var enabled: Boolean = false,
    var sourceRevision: String = "",
    /**
     * PATCHED_ROM preserves the established exporter exactly. ASM_SOURCE first
     * assembles the project-owned source tree, then runs the same validated
     * semantic-edit and patch transaction over that compiled base.
     */
    var buildMode: ProjectRomBuildMode = ProjectRomBuildMode.PATCHED_ROM,
    /** Adds erased banks $E0-$FF to the checked shared allocator. The base ROM remains immutable. */
    var expandRomTo4MiB: Boolean = false,
    /** The custom end-credit declarations live in project/smedit_credits.asm.
     * Project JSON mirrors them for the visual editor, but must never emit a
     * second ROM write while this source owner is active. */
    var creditsSourceVersion: Int = 0,
    /** Source-owned PLM pilot. Bindings contain identity/layout only, never a second list of objects. */
    val plmSourceBindings: MutableList<ProjectPlmSourceBinding> = mutableListOf(),
    /** Enemy tuning identities only; values remain in the authored bank source. */
    val enemyTuningSourceKeys: MutableSet<String> = mutableSetOf(),
    /** Beam normal/charged word identities only; values remain in bank 93 source. */
    val beamDamageSourceKeys: MutableSet<String> = mutableSetOf(),
    /** Boss stat identities only; values remain in the authored bank A0 source. */
    val bossStatsSourceKeys: MutableSet<String> = mutableSetOf(),
    /** Native patch-data identities (configType:key); numeric values live only in ASM. */
    val patchSourceKeys: MutableSet<String> = mutableSetOf(),
    /** Disabled native-data customizations, by config type, field identity, and exact word values.
     * Active values remain solely in ASM. These snapshots exist only while a patch is disabled. */
    val disabledPatchValues: MutableMap<String, Map<String, List<Int>>> = mutableMapOf(),
    /** Project-owned debugger watch intent. Live values and read failures are deliberately not persisted. */
    val debugWatches: MutableList<ProjectAsmDebugWatch> = mutableListOf(),
)

@Serializable
data class ProjectAsmDebugWatch(
    val name: String,
    val expression: String,
    /** Last verified 24-bit bus address; symbol expressions are re-resolved for each debugger build. */
    val resolvedAddress: Int,
    val widthBytes: Int,
)

@Serializable
data class ProjectPlmSourceBinding(
    val label: String,
    val pointer: Int,
    val entryCount: Int,
)

/** How an imported image is placed inside the fixed 256x224 SNES frame. */
@Serializable
enum class IntroImageFit { FIT, COVER, STRETCH }

/** Image ownership for a managed still. ROM sources remain reciprocal with the sprite editor. */
@Serializable
enum class IntroImageSource {
    NONE,
    ROM_SAMUS_PORTRAIT,
    ROM_MOTHER_BRAIN,
    ROM_METROID_EGG,
    ROM_EGG_HATCHING,
    ROM_BABY_DELIVERED,
    ROM_BABY_EXAMINED,
    UPLOADED_PNG,
}

/** Deliberately small layout set: every option remains legible on a real SNES. */
@Serializable
enum class IntroSceneLayout { TEXT_ONLY, IMAGE_ONLY, TEXT_OVER_IMAGE, TEXT_PANEL_BOTTOM, TEXT_PANEL_TOP }

@Serializable
enum class IntroAdvanceMode { BUTTON, TIMED, EITHER }

@Serializable
enum class IntroTransition { CUT, FADE }

/** Native portrait eye tracks are tilemap animations, not standalone sprites. */
@Serializable
enum class IntroPortraitAnimation { NATIVE_BLINK, DEADPAN, STATIC_OPEN, STATIC_CLOSED, OFF }

@Serializable
enum class IntroTextReveal { NATIVE_TYPEWRITER, INSTANT }

@Serializable
enum class IntroVignetteAnimation { NATIVE, STATIC }

@Serializable
enum class IntroVignetteTiming { NATIVE, UNIFORM }

/**
 * One flattened still in the managed intro. The original PNG is retained so
 * changing fit/layout is lossless; generated SNES tiles are deterministic build output.
 */
@Serializable
data class IntroScene(
    val id: String = newProjectId(),
    var name: String = "Scene",
    var text: String = "",
    /** Base64-encoded PNG. Empty means that the scene has no image. */
    var imagePngBase64: String = "",
    var imageFileName: String = "",
    var imageSha256: String = "",
    var imageSource: IntroImageSource = IntroImageSource.NONE,
    /** Selected still within a ROM cinematic animation; ignored for uploaded PNGs. */
    var imageFrame: Int = 0,
    var imageFit: IntroImageFit = IntroImageFit.FIT,
    var layout: IntroSceneLayout = IntroSceneLayout.TEXT_ONLY,
    var advanceMode: IntroAdvanceMode = IntroAdvanceMode.BUTTON,
    var durationFrames: Int = 300,
    var transition: IntroTransition = IntroTransition.FADE,
    /** Length of the brightness ramps surrounding the narration card. */
    var fadeInFrames: Int = 32,
    var fadeOutFrames: Int = 32,
    var portraitAnimation: IntroPortraitAnimation = IntroPortraitAnimation.OFF,
    var textReveal: IntroTextReveal = IntroTextReveal.INSTANT,
    /** Vanilla English narration emits a character every five frames. */
    var typewriterFramesPerCharacter: Int = 5,
    /** Vanilla ignores input for 60 frames after the final narration character. */
    var postRevealInputDelayFrames: Int = 60,
    /** Optional phase played after this narration card. */
    var vignetteSource: IntroImageSource = IntroImageSource.NONE,
    var vignetteImagePngBase64: String = "",
    var vignetteImageFileName: String = "",
    var vignetteImageSha256: String = "",
    var vignetteFrame: Int = 0,
    var vignetteImageFit: IntroImageFit = IntroImageFit.COVER,
    var vignetteAnimation: IntroVignetteAnimation = IntroVignetteAnimation.NATIVE,
    var vignetteTiming: IntroVignetteTiming = IntroVignetteTiming.NATIVE,
    var vignetteFrameDelay: Int = 10,
    var vignetteLoopCount: Int = 1,
    var vignetteDurationFrames: Int = 320,
    var vignetteAdvanceMode: IntroAdvanceMode = IntroAdvanceMode.TIMED,
    var vignetteTransition: IntroTransition = IntroTransition.FADE,
    var vignetteFadeInFrames: Int = 128,
    var vignetteFadeOutFrames: Int = 32,
    /** Signed pixel scroll positions. Native delivery and examination scenes pan to (0, 8). */
    var vignettePanStartX: Int = 0,
    var vignettePanStartY: Int = 8,
    var vignettePanEndX: Int = 0,
    var vignettePanEndY: Int = 8,
    /** Opaque ARGB values used by the deterministic scene renderer. */
    var backgroundColor: Int = 0xFF000000.toInt(),
    var textColor: Int = 0xFFE8F8E8.toInt(),
    var panelColor: Int = 0xD8000000.toInt(),
)

/** Single owner for the Patches, Text, Sprites, direct-ROM, and ASM views. */
@Serializable
data class IntroSequenceData(
    val scenes: MutableList<IntroScene> = mutableListOf(
        IntroScene(name = "Scene 1", text = "THE LAST METROID IS IN CAPTIVITY.\nTHE GALAXY IS AT PEACE.")
    ),
)

/** Projects created before explicit image sources treated any stored PNG as the active image. */
val IntroScene.effectiveImageSource: IntroImageSource
    get() = if (imageSource == IntroImageSource.NONE && imagePngBase64.isNotBlank()) {
        IntroImageSource.UPLOADED_PNG
    } else {
        imageSource
    }

val IntroScene.effectiveVignetteSource: IntroImageSource
    get() = if (vignetteSource == IntroImageSource.NONE && vignetteImagePngBase64.isNotBlank()) {
        IntroImageSource.UPLOADED_PNG
    } else {
        vignetteSource
    }

/**
 * The .smedit project file. JSON-serializable.
 * Keys are hex room IDs (as strings), values are the list of edit operations.
 */
@Serializable
data class ProjectBaseRom(
    val originalFileName: String,
    /** Identity of the headerless ROM, independent of filename/copier header. */
    val sha256: String,
    val size: Int,
) {
    fun verifyIdentity(actualSha256: String, actualSize: Int) {
        require(size == actualSize && sha256.equals(actualSha256, ignoreCase = true)) {
            "This ROM does not match $originalFileName. Select the same original ROM/revision used by this project (a renamed copy is fine)."
        }
    }
}

/**
 * Provenance for an exact imported image stored beside the project. Converted ROM data remains
 * authoritative, so a missing reference image can never make a build fail.
 */
@Serializable
data class ProjectSourceImageReference(
    /** Project-root-relative path using portable forward slashes. */
    val relativePath: String,
    val originalFileName: String,
    val sha256: String,
    val byteSize: Int,
)

/** Position of an area grid in the editor's world map, measured in screens. */
@Serializable
data class WorldMapOffset(val x: Int, val y: Int)

/** Presentation of one source screen in the combined map. */
@Serializable
data class WorldMapScreenEdit(val offset: WorldMapOffset = WorldMapOffset(0, 0), val hidden: Boolean = false)

@Serializable
data class SmEditProject(
    val romPath: String,
    val rooms: MutableMap<String, RoomEdits> = mutableMapOf(),  // key = "91F8"
    /** Project-owned rooms, ordered so workspace allocation is deterministic. */
    val newRooms: MutableList<ProjectNewRoom> = mutableListOf(),
    val tileDefaults: MutableMap<String, TileDefaultOverride> = mutableMapOf(), // key = "tilesetId:metatileIndex"
    val patches: MutableList<SmPatch> = mutableListOf(),
    val customGfx: TilesetGfxData = TilesetGfxData(),
    val patterns: MutableList<TilePattern> = mutableListOf(),
    val minimapEdits: MutableMap<String, MutableList<MinimapTileEdit>> = mutableMapOf(), // key = area index "0"-"6"
    val mapStationEdits: MutableMap<String, MutableList<MapStationTileEdit>> = mutableMapOf(), // key = area index "0"-"6"
    val textEdits: MutableMap<String, String> = mutableMapOf(), // key = text entry id (e.g. "area_0", "ceres_escape")
    /** Custom end-of-game credit groups appended after the original credits. */
    val creditsGroups: MutableList<ProjectCreditsGroup> = mutableListOf(),
    /** Managed replacement for the six-page vanilla intro; active only while its patch is enabled. */
    val introSequence: IntroSequenceData = IntroSequenceData(),
    val roomNameOverrides: MutableMap<String, String> = mutableMapOf(), // key = room id hex (e.g. "91F8")
    val customAsm: MutableMap<String, CustomAsmEntry> = mutableMapOf(), // key = "speciesHex:fieldName" (e.g. "DCFF:shotAi")
    val musicEdits: MutableMap<String, MusicTrackEdit> = mutableMapOf(), // key = MusicTrackEdit.key(songSet, playIndex)
    val musicBanks: MutableMap<String, MusicBankDefinition> = mutableMapOf(),
    val musicTracks: MutableMap<String, MusicTrackDefinition> = mutableMapOf(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val archivedMusicTracks: MutableList<ArchivedMusicTrack> = mutableListOf(),
    /** The sole owner of instrument overrides, keyed by hexadecimal song set. */
    val musicInstrumentBanks: MutableMap<String, MusicInstrumentBankEdit> = mutableMapOf(),
    /** Display-only instrument names, keyed by song set and instrument slot. Never changes ROM bytes. */
    val musicInstrumentNames: MutableMap<String, String> = mutableMapOf(),
    /** Recording labels keyed by song set + content/loop identity, never just a reusable SRCN. */
    val musicSampleNames: MutableMap<String, String> = mutableMapOf(),
    val soundEffectEdits: MutableMap<String, SoundEffectByteEdit> = mutableMapOf(),
    val soundEffectPrograms: MutableMap<String, SoundEffectProgram> = mutableMapOf(),
    val generalSettings: ProjectGeneralSettings = ProjectGeneralSettings(),
    val asmWorkspace: ProjectAsmWorkspaceSettings = ProjectAsmWorkspaceSettings(),
    var versionMajor: Int = 1,
    var versionMinor: Int = 0,
    var buildName: String = "",
    /** Serialization schema only; unrelated to the exported ROM version above. */
    @Required val projectFormatVersion: Int = CURRENT_PROJECT_FORMAT_VERSION,
    @Required val projectId: String = newProjectId(),
    val baseRom: ProjectBaseRom? = null,
    /** Distinguishes this development baseline from the retired numbered beta formats. */
    @Required val projectFormat: String = PROJECT_FORMAT,
    /** Latest exact source image for each stable editor asset identity. Older hashed files remain on disk. */
    val sourceImages: MutableMap<String, ProjectSourceImageReference> = mutableMapOf(),
    /** Overrides for the world map's area origins, keyed by the native area ID. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val worldMapOffsets: MutableMap<Int, WorldMapOffset> = mutableMapOf(),
    /** Area ID to source screen index (y × 64 + x). Combined map presentation only. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val worldMapScreenEdits: MutableMap<Int, Map<Int, WorldMapScreenEdit>> = mutableMapOf(),
) {
    companion object {
        const val PROJECT_FORMAT = "smedit-project"
        const val CURRENT_PROJECT_FORMAT_VERSION = 1
    }
    fun roomKey(roomId: Int): String = roomId.toString(16).uppercase().padStart(4, '0')

    fun getOrCreateRoom(roomId: Int): RoomEdits {
        val key = roomKey(roomId)
        return rooms.getOrPut(key) { RoomEdits(roomId) }
    }

    fun newRoomForPreviewId(roomId: Int): ProjectNewRoom? =
        newRooms.firstOrNull { it.previewRoomId == roomId }

    fun newRoomDestination(id: String): String = "project:$id"

    fun romRoomDestination(roomId: Int): String =
        "rom:${roomId.toString(16).uppercase().padStart(4, '0')}"

    fun tileDefaultKey(tilesetId: Int, metatileIndex: Int): String = "$tilesetId:$metatileIndex"

    fun getTileDefault(tilesetId: Int, metatileIndex: Int): TileDefaultOverride? =
        tileDefaults[tileDefaultKey(tilesetId, metatileIndex)]

    fun setTileDefault(tilesetId: Int, metatileIndex: Int, blockType: Int, bts: Int) {
        tileDefaults[tileDefaultKey(tilesetId, metatileIndex)] = TileDefaultOverride(blockType, bts)
    }

    fun removeTileDefault(tilesetId: Int, metatileIndex: Int) {
        tileDefaults.remove(tileDefaultKey(tilesetId, metatileIndex))
    }
}

/** Opaque workspace identity; generated once for a new project, never inferred from its path. */
private fun newProjectId(): String {
    val bytes = Random.nextBytes(16)
    bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
    bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
    val hex = bytes.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
}
