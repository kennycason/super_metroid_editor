package com.supermetroid.editor.ui

import com.supermetroid.editor.api.SmeditBuiltLayout
import com.supermetroid.editor.api.SmeditLayoutTile
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser

internal data class BuildStamp(val projectRevision: Long, val sourceRevision: Long?, val mode: ProjectRomBuildMode)

internal fun tileAt(data: ByteArray, width: Int, height: Int, x: Int, y: Int, layer: Int): SmeditLayoutTile? {
    val word = levelWordAt(data, x, y, layer, width, height) ?: return null
    val bts = if (layer == 1) levelBtsAt(data, x, y, width) ?: return null else null
    return SmeditLayoutTile(word, bts)
}

internal fun Int.buildHex(digits: Int) = "0x" + toString(16).uppercase().padStart(digits, '0')

/** Retain one private output and compact provenance, never the mutable project, original
 * ROM, uncompressed rooms or complete write payloads. A failed attempt replaces old proof. */
internal class RoomBuildEvidence private constructor(
    val stamp: BuildStamp,
    val failure: String?,
    private val bytes: ByteArray?,
    private val headerSize: Int,
    private val placements: Map<String, Int>,
    private val stateOrder: Map<Int, List<String>>,
    private val writes: List<Write>,
) {
    val romSha256 by lazy { bytes?.let(::bytesSha256) }

    fun physicalRoom(roomId: Int, projectRoomId: String?): Int? =
        if (projectRoomId != null) placements[projectRoomId] else roomId.takeUnless { it in placements.values }

    private data class Write(val range: IntRange, val owner: String)

    internal data class ResolvedState(
        val parser: RomParser,
        val physical: Int,
        val header: com.supermetroid.editor.data.Room,
        val index: Int,
        val state: RomParser.StateData,
    )

    fun resolve(roomId: Int, projectRoomId: String?, stateId: String): ResolvedState? {
        val parser = RomParser(bytes ?: return null)
        val physical = physicalRoom(roomId, projectRoomId) ?: return null
        val header = parser.readRoomHeader(physical) ?: return null
        val states = parser.parseRoomStatesWithData(physical)
        val order = stateOrder[physical]
        // Rooms with no project state model retain the native manifest's deterministic ids.
        val index = if (order == null) states.indices.firstOrNull { stateId == "state-${it + 1}" } ?: return null
            else order.indexOf(stateId).takeIf { it >= 0 && order.size == states.size } ?: return null
        return ResolvedState(parser, physical, header, index, states[index])
    }

    fun writers(pc: Int, length: Int) = writes.filter { it.range.first < pc + length && it.range.last >= pc }.map { it.owner }.distinct()

    fun pcOffset(parser: RomParser, snes: Int) = parser.snesToPc(snes) - headerSize

    fun inspect(roomId: Int, projectRoomId: String?, stateId: String, x: Int, y: Int, layer: Int): SmeditBuiltLayout? {
        val (parser, physical, header, index, state) = resolve(roomId, projectRoomId, stateId) ?: return null
        val ptr = state.levelDataPtr
        val pc = pcOffset(parser, ptr)
        val (data, length) = parser.decompressLZ2WithSize(ptr)
        val writers = writers(pc, length)
        return SmeditBuiltLayout(physical.buildHex(4), index, ptr.buildHex(6), pc, writers,
            tileAt(data, header.width * 16, header.height * 16, x, y, layer))
    }

    companion object {
        fun capture(stamp: BuildStamp, snapshot: SmEditProject, result: RomBuildResult?, status: String): RoomBuildEvidence {
            if (result == null) return RoomBuildEvidence(stamp, status.ifBlank { "Build failed" },
                null, 0, emptyMap(), emptyMap(), emptyList())
            val order = buildMap<Int, List<String>> {
                for (room in snapshot.rooms.values) {
                    val projectId = snapshot.newRoomForPreviewId(room.roomId)?.id
                    val physical = if (projectId == null) room.roomId else result.newRoomIds[projectId] ?: continue
                    if (room.asmStateSelectorsSourceVersion != 0) {
                        // An unknown authored order must never silently fall back to native order.
                        put(physical, result.sourceStateOrder[room.roomId].orEmpty().toList())
                    } else if (room.states.isNotEmpty()) put(physical, room.states.map { it.id })
                }
            }
            return RoomBuildEvidence(stamp, null, result.resultRom.copyOf(), result.headerSize,
                result.newRoomIds.toMap(), order, result.writeReport.writes.map { Write(it.offset..it.endInclusive, it.owner) })
        }
    }
}
