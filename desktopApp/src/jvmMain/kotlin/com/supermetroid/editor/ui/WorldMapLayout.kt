package com.supermetroid.editor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supermetroid.editor.data.WorldMapScreenEdit
import com.supermetroid.editor.data.WorldMapOffset
import com.supermetroid.editor.rom.MinimapData
import java.awt.Color
import java.awt.Rectangle
import java.awt.geom.Line2D
import kotlin.math.hypot

// Screen translations for the original game. Crateria sets the origin and Ceres sits off to the side.
// This arrangement keeps occupied pause-map screens separate while keeping cross-area links close.
internal val vanillaWorldMapOffsets = listOf(
    WorldMapOffset(0, 0), WorldMapOffset(-5, 22), WorldMapOffset(25, 41),
    WorldMapOffset(30, -4), WorldMapOffset(25, 16), WorldMapOffset(-4, 1), WorldMapOffset(52, 35),
)

internal fun worldMapOffsets(overrides: Map<Int, WorldMapOffset>): Map<Int, WorldMapOffset> =
    vanillaWorldMapOffsets.indices.associateWith { overrides[it] ?: vanillaWorldMapOffsets[it] }

internal fun Map<Int, WorldMapOffset>.positionsText(): String = MinimapData.AREA_NAMES.indices.joinToString("\n") { area ->
    val offset = getValue(area)
    "${area} ${MinimapData.AREA_NAMES[area]}  ${offset.x}, ${offset.y}"
}

internal class AreasWorkspaceState {
    val world = WorldMapLayoutState()
    var showProperties by mutableStateOf(false)
    private var showingWorld by mutableStateOf(false)

    var allAreas: Boolean
        get() = showingWorld
        set(value) {
            if (value && !showingWorld) world.selectedArea = null
            showingWorld = value
        }
}

internal data class WorldMapEdits(
    val offsets: Map<Int, WorldMapOffset> = emptyMap(),
    val screens: Map<Int, Map<Int, WorldMapScreenEdit>> = emptyMap(),
) {
    fun layoutText(): String = buildString {
        append(worldMapOffsets(offsets).positionsText())
        for ((area, tiles) in screens.toSortedMap()) {
            if (tiles.isEmpty()) continue
            append("\n\n${MinimapData.AREA_NAMES[area]} tiles")
            for ((edit, entries) in tiles.toSortedMap().entries.groupBy { it.value }) {
                val visibility = if (edit.hidden) " · hidden" else ""
                append("\n  Offset (${edit.offset.x}, ${edit.offset.y})$visibility · ")
                append(entries.joinToString(" ") { (index, _) ->
                    "(${index % MinimapData.MAP_WIDTH}, ${index / MinimapData.MAP_WIDTH})"
                })
            }
        }
    }
}

internal data class WorldTileSelection(val area: Int, val screens: Set<Int>)

internal operator fun WorldMapOffset.plus(other: WorldMapOffset) = WorldMapOffset(x + other.x, y + other.y)

internal fun Map<Int, Map<Int, WorldMapScreenEdit>>.editScreens(
    selection: WorldTileSelection, change: (WorldMapScreenEdit) -> WorldMapScreenEdit,
): Map<Int, Map<Int, WorldMapScreenEdit>> {
    val original = WorldMapScreenEdit()
    val screens = get(selection.area).orEmpty().toMutableMap()
    for (index in selection.screens) {
        val edit = change(screens[index] ?: original)
        if (edit == original) screens.remove(index) else screens[index] = edit
    }
    return if (screens.isEmpty()) this - selection.area else this + (selection.area to screens)
}

internal class WorldMapLayoutState {
    var selectedArea by mutableStateOf<Int?>(null)
    var lockedAreas by mutableStateOf(emptySet<Int>())
    var artwork by mutableStateOf(false)
    var showLinks by mutableStateOf(true)

    private val undo = ArrayDeque<WorldMapEdits>()
    private val redo = ArrayDeque<WorldMapEdits>()
    private var revision by mutableIntStateOf(0)

    val canUndo get() = revision.let { undo.isNotEmpty() }
    val canRedo get() = revision.let { redo.isNotEmpty() }

    fun edits(editor: EditorState): WorldMapEdits {
        revision
        return WorldMapEdits(editor.project.worldMapOffsets.toMap(), editor.project.worldMapScreenEdits.toMap())
    }

    fun current(editor: EditorState): Map<Int, WorldMapOffset> = worldMapOffsets(edits(editor).offsets)

    fun move(editor: EditorState, area: Int, offset: WorldMapOffset) {
        if (area in lockedAreas) return
        val before = edits(editor)
        val changed = if (offset == vanillaWorldMapOffsets[area]) before.offsets - area else before.offsets + (area to offset)
        commit(editor, before.copy(offsets = changed), "Moved ${MinimapData.AREA_NAMES[area]} (${offset.x}, ${offset.y})")
    }

    fun moveTiles(editor: EditorState, selection: WorldTileSelection, delta: WorldMapOffset) {
        if (selection.area in lockedAreas || delta == WorldMapOffset(0, 0)) return
        val before = edits(editor)
        val screens = before.screens.editScreens(selection) { it.copy(offset = it.offset + delta) }
        commit(editor, before.copy(screens = screens), "Moved map tiles (${delta.x}, ${delta.y})")
    }

    fun setTilesHidden(editor: EditorState, selection: WorldTileSelection, hidden: Boolean) {
        if (selection.area in lockedAreas) return
        val before = edits(editor)
        val screens = before.screens.editScreens(selection) { it.copy(hidden = hidden) }
        commit(editor, before.copy(screens = screens), if (hidden) "Hid map tiles" else "Restored map tiles")
    }

    fun resetTiles(editor: EditorState, area: Int) {
        if (area in lockedAreas) return
        val before = edits(editor)
        commit(editor, before.copy(screens = before.screens - area), "Reset tiles for ${MinimapData.AREA_NAMES[area]}")
    }

    fun reset(editor: EditorState) = commit(editor, WorldMapEdits(), "Reset world layout")

    private fun commit(editor: EditorState, next: WorldMapEdits, message: String) {
        val before = edits(editor)
        if (before == next) return
        undo.addLast(before)
        if (undo.size > 100) undo.removeFirst()
        redo.clear()
        apply(editor, next, message)
    }

    fun undo(editor: EditorState) {
        val previous = undo.removeLastOrNull() ?: return
        redo.addLast(edits(editor))
        apply(editor, previous, "Undid world layout edit")
    }

    fun redo(editor: EditorState) {
        val next = redo.removeLastOrNull() ?: return
        undo.addLast(edits(editor))
        apply(editor, next, "Redid world layout edit")
    }

    private fun apply(editor: EditorState, layout: WorldMapEdits, message: String) {
        val areaOriginsChanged = editor.project.worldMapOffsets != layout.offsets
        editor.updateWorldMapLayout(layout)
        revision++
        if (areaOriginsChanged) {
            editor.logHistory.log("World layout · " + current(editor).positionsText().lineSequence().joinToString(" · "))
        }
        editor.postStatus(message)
    }
}

internal fun Rectangle.inWorld(offset: WorldMapOffset): Rectangle =
    Rectangle(Math.addExact(x, offset.x), Math.addExact(y, offset.y), width, height)

internal data class WorldMapPrint(
    val offsets: Map<Int, WorldMapOffset>,
    val showNames: Boolean = true,
    val showLinks: Boolean = false,
    val transparent: Boolean = false,
    val crop: Boolean = true,
    val screenEdits: Map<Int, Map<Int, WorldMapScreenEdit>> = emptyMap(),
)

internal fun MapLink.worldLine(map: WorldMapProjection): Line2D.Float? {
    val from = map.anchorOffset(source.area, source.x, source.y, source.edge) ?: return null
    val to = map.anchorOffset(targetArea, target.x, target.y, targetEdge) ?: return null
    return Line2D.Float(source.x + from.x, source.y + from.y, target.x + to.x, target.y + to.y)
}

internal fun MapLink.lineColor(line: Line2D.Float): Color = when {
    source.elevator -> Color(0x75BFFF)
    exact && hypot(line.x2 - line.x1, line.y2 - line.y1) <= .25f -> Color(0x8CE6AB)
    else -> Color(0xF5CB76)
}
