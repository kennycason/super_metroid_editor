package com.supermetroid.editor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.withEmbeddedLayer2
import com.supermetroid.editor.rom.baseSourceStateIndex

enum class LayoutEditScope {
    THIS_STATE,
    ALL_SHARING_STATES,
}

data class LayoutEditingContext(
    val roomId: Int,
    val stateId: String,
    val stateName: String,
    val resourceId: String,
    val allStateIds: List<String>,
    val allStateNames: List<String>,
    val sharingStateIds: List<String>,
    val sharingStateNames: List<String>,
    val scope: LayoutEditScope?,
    val hasResourceEdits: Boolean,
    val hasLegacyPrivateEdits: Boolean,
) {
    val sharingStateCount: Int get() = sharingStateIds.size
    val isShared: Boolean get() = sharingStateCount > 1
    val requiresScopeChoice: Boolean get() = sharingStateCount > 1 && scope == null
}

/** Scope belongs to a room/resource pair. A delayed decision may only replay
 * the edit for the state and consumers shown in the original prompt. */
internal class RoomLayoutEditSession {
    private val choices = mutableMapOf<Pair<Int, String>, LayoutEditScope>()
    private var action: (() -> Unit)? = null
    var pending by mutableStateOf<LayoutEditingContext?>(null)
        private set

    fun context(roomEdits: RoomEdits, state: RoomStateEdits, stateDisplayName: (RoomStateEdits) -> String): LayoutEditingContext {
        val resourceId = state.resources.level
        val sharingStates = roomEdits.states.filter { it.resources.level == resourceId }
        val resourceOperations = roomEdits.levelResourceOperations[resourceId].orEmpty()
        val explicitScope = choices[roomEdits.roomId to resourceId]
        val inferredScope = when {
            sharingStates.size <= 1 -> LayoutEditScope.THIS_STATE
            explicitScope == LayoutEditScope.ALL_SHARING_STATES -> explicitScope
            resourceOperations.any { it.edits.isNotEmpty() } -> LayoutEditScope.ALL_SHARING_STATES
            else -> null
        }
        return LayoutEditingContext(
            roomId = roomEdits.roomId,
            stateId = state.id,
            stateName = stateDisplayName(state),
            resourceId = resourceId,
            allStateIds = roomEdits.states.map { it.id },
            allStateNames = roomEdits.states.map(stateDisplayName),
            sharingStateIds = sharingStates.map { it.id },
            sharingStateNames = sharingStates.map(stateDisplayName),
            scope = inferredScope,
            hasResourceEdits = roomEdits.asmLayoutSourceVersion != 0 || resourceId in roomEdits.embeddedLayer2Overrides || resourceOperations.any { it.edits.isNotEmpty() },
            hasLegacyPrivateEdits = state.operations.any { it.edits.isNotEmpty() },
        )
    }

    fun rememberScope(roomId: Int, resourceId: String, scope: LayoutEditScope) {
        choices[roomId to resourceId] = scope
    }

    fun forget(roomId: Int, resourceId: String) {
        choices.remove(roomId to resourceId)
    }

    fun queue(context: LayoutEditingContext, edit: () -> Unit) {
        if (pending == context) return
        action = edit
        pending = context
    }

    fun resolve(current: LayoutEditingContext, scope: LayoutEditScope, fork: () -> Boolean) {
        val prompt = pending ?: return
        val edit = action
        dismiss()
        if (current != prompt) return
        if (scope == LayoutEditScope.THIS_STATE) {
            if (!fork()) return
        } else {
            rememberScope(prompt.roomId, prompt.resourceId, scope)
        }
        edit?.invoke()
    }

    fun dismiss() {
        pending = null
        action = null
    }

    fun reset() {
        dismiss()
        choices.clear()
    }
}

internal fun levelResourceOwner(roomEdits: RoomEdits, state: RoomStateEdits): RoomStateEdits =
    if (!state.levelResourceChanged) {
        state
    } else {
        roomEdits.states.firstOrNull { candidate ->
            candidate.resources.level == state.resources.level && !candidate.levelResourceChanged
        } ?: state
    }

/** Apply visual deltas to a detached level. This is also used for read-only
 * comparisons with an earlier saved revision, where no live ASM bridge belongs. */
internal fun effectiveVisualLevelData(
    roomEdits: RoomEdits,
    state: RoomStateEdits,
    romParser: RomParser,
    followLinkedResource: Boolean = true,
    includeSharedOperations: Boolean = true,
    includeStateOperations: Boolean = true,
    prospectiveLayoutEdits: List<TileEdit> = emptyList(),
    embeddedLayer2: Boolean? = roomEdits.embeddedLayer2Overrides[state.resources.level],
): ByteArray? {
    val room = romParser.readRoomHeader(roomEdits.roomId) ?: return null
    val runtimeStates = romParser.parseRoomStatesWithData(roomEdits.roomId)
    if (runtimeStates.getOrNull(state.baseSourceStateIndex() ?: return null) == null) return null
    val levelOwner = if (followLinkedResource) levelResourceOwner(roomEdits, state) else state
    val sourceIndex = levelOwner.baseSourceStateIndex() ?: return null
    val levelRuntimeState = runtimeStates.getOrNull(sourceIndex) ?: return null
    val effectiveWidth = roomEdits.effectiveHeaderChange?.width ?: room.width
    val effectiveHeight = roomEdits.effectiveHeaderChange?.height ?: room.height
    val levelPtr = levelRuntimeState.levelDataPtr.takeIf { it != 0 } ?: room.levelDataPtr
    var data = romParser.decompressLZ2(levelPtr)
    if (effectiveWidth != room.width || effectiveHeight != room.height) {
        data = resizeLevelData(data, room.width, room.height, effectiveWidth, effectiveHeight)
    } else {
        data = data.copyOf()
    }
    val visibleBlocks = effectiveWidth * effectiveHeight * 256
    if (embeddedLayer2 == true) data = withEmbeddedLayer2(data, visibleBlocks, true)
    fun applyOperations(operations: List<EditOperation>) {
        val blocksWide = effectiveWidth * 16
        val blocksTall = effectiveHeight * 16
        val totalBlocks = blocksWide * blocksTall
        if (data.size < 2) return
        val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        val layer2Start = embeddedLayer2StartOffset(data, totalBlocks)
        for (operation in operations) for (edit in operation.edits) {
            if (edit.blockX !in 0 until blocksWide || edit.blockY !in 0 until blocksTall) continue
            val index = edit.blockY * blocksWide + edit.blockX
            if (edit.layer == TILE_EDIT_LAYER_2) {
                if (layer2Start == null) continue
                val offset = layer2Start + index * 2
                data[offset] = (edit.newBlockWord and 0xFF).toByte()
                data[offset + 1] = ((edit.newBlockWord ushr 8) and 0xFF).toByte()
            } else {
                val wordOffset = 2 + index * 2
                val btsOffset = 2 + layer1Size + index
                if (wordOffset + 1 >= data.size || btsOffset >= data.size) continue
                data[wordOffset] = (edit.newBlockWord and 0xFF).toByte()
                data[wordOffset + 1] = ((edit.newBlockWord ushr 8) and 0xFF).toByte()
                data[btsOffset] = edit.newBts.toByte()
            }
        }
    }
    applyOperations(roomEdits.operations)
    if (includeSharedOperations) {
        applyOperations(roomEdits.levelResourceOperations[state.resources.level].orEmpty())
    }
    if (prospectiveLayoutEdits.isNotEmpty()) applyOperations(listOf(EditOperation("Pattern preview", prospectiveLayoutEdits)))
    if (includeStateOperations) applyOperations(state.operations)
    return if (embeddedLayer2 == false) withEmbeddedLayer2(data, visibleBlocks, false) else data
}

internal fun levelWordAt(
    data: ByteArray,
    blockX: Int,
    blockY: Int,
    layer: Int,
    blocksWide: Int,
    blocksTall: Int,
): Int? {
    if (blockX !in 0 until blocksWide || blockY !in 0 until blocksTall || data.size < 2) return null
    val index = blockY * blocksWide + blockX
    val offset = if (layer == TILE_EDIT_LAYER_2) {
        val start = embeddedLayer2StartOffset(data, blocksWide * blocksTall) ?: return null
        start + index * 2
    } else {
        2 + index * 2
    }
    if (offset + 1 >= data.size) return null
    return (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
}

internal fun levelBtsAt(data: ByteArray, blockX: Int, blockY: Int, blocksWide: Int): Int? {
    if (blockX < 0 || blockY < 0 || blockX >= blocksWide || data.size < 2) return null
    val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
    val offset = 2 + layer1Size + blockY * blocksWide + blockX
    if (offset !in data.indices) return null
    return data[offset].toInt() and 0xFF
}
