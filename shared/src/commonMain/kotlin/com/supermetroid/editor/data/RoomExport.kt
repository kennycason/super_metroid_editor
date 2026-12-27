package com.supermetroid.editor.data

import kotlinx.serialization.Serializable

/**
 * A snapshot of one effective state. Full import resolves dependencies against the base ROM
 * and project. Version 1.x additions must have defaults and preserve existing field semantics.
 */
@Serializable
data class RoomExportData(
    val version: String = "1.0",
    val roomId: String,          // hex, e.g., "91F8"
    val roomName: String,
    val width: Int,              // screens
    val height: Int,             // screens
    val tileset: Int,
    val area: Int,
    val levelDataBase64: String, // base64 of decompressed level data
    val scrollData: List<Int>,   // one byte per screen (0=red, 1=blue, 2=green)
    val enemies: List<EnemyExport> = emptyList(),
    val plms: List<PlmExport> = emptyList(),
    val doors: List<DoorExport> = emptyList(),
    val fx: FxExport? = null,
    val musicTrack: Int = 0,
    val musicControl: Int = 0,
    val upScroller: Int = 0x70,
    val downScroller: Int = 0xA0,
    val creBitflag: Int = 0,
    val bgScrolling: Int = 0,
    val bgDataPtr: Int = 0,
    val enemyGfx: List<ProjectEnemyGfxEntry> = emptyList(),
    val enemyKillCount: Int = 0,
    val scrollCommands: Map<Int, List<ScrollCommand>> = emptyMap(),
    val mainAsmPtr: Int = 0,
    val setupAsmPtr: Int = 0,
    val xraySpecialCasingPtr: Int = 0,
    val sourceStateId: String? = null,
    val sourceStateIndex: Int? = null,
    val baseRomSha256: String? = null,
    val omittedSaveStations: Int = 0,
)

@Serializable
data class EnemyExport(
    val species: String,    // hex species ID
    val x: Int, val y: Int,
    val initParam: Int = 0,
    val properties: Int = 0,
    val extra1: Int = 0,
    val extra2: Int = 0,
    val extra3: Int = 0,
)

@Serializable
data class PlmExport(
    val id: String,     // hex PLM ID
    val x: Int, val y: Int,
    val param: Int = 0,
    val greyDoorUnlock: GreyDoorUnlock? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val switchOptions: SwitchOptions = SwitchOptions.DEFAULT,
)

@Serializable
data class DoorExport(
    val destRoom: String,   // hex room ID
    val bitflag: Int = 0,
    val direction: Int = 0,
    val doorCapCode: Int = 0,
    val screenX: Int = 0, val screenY: Int = 0,
    val distFromDoor: Int = 0,
    val entryCode: Int = 0,
    val projectDestinationId: String? = null,
)

@Serializable
data class FxExport(
    val type: Int = 0,
    val surfaceStart: Int = 0,
    val surfaceNew: Int = 0,
    val surfaceSpeed: Int = 0,
    val surfaceDelay: Int = 0,
    val fxBitA: Int = 0,
    val fxBitB: Int = 0,
    val fxBitC: Int = 0,
    val paletteFxBitflags: Int = 0,
    val tileAnimBitflags: Int = 0,
    val paletteBlend: Int = 0,
)
