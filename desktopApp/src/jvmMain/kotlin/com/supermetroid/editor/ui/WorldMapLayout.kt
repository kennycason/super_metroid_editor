package com.supermetroid.editor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    var allAreas by mutableStateOf(false)
    var showProperties by mutableStateOf(false)
    val world = WorldMapLayoutState()
}

internal class WorldMapLayoutState {
    var selectedArea by mutableIntStateOf(0)
    var lockedAreas by mutableStateOf(emptySet<Int>())
    var artwork by mutableStateOf(false)
    var showLinks by mutableStateOf(true)

    private val undo = ArrayDeque<Map<Int, WorldMapOffset>>()
    private val redo = ArrayDeque<Map<Int, WorldMapOffset>>()
    private var revision by mutableIntStateOf(0)

    val canUndo get() = revision.let { undo.isNotEmpty() }
    val canRedo get() = revision.let { redo.isNotEmpty() }

    fun current(editor: EditorState): Map<Int, WorldMapOffset> {
        revision
        return worldMapOffsets(editor.project.worldMapOffsets)
    }

    fun move(editor: EditorState, area: Int, offset: WorldMapOffset) {
        if (area in lockedAreas) return
        val changed = editor.project.worldMapOffsets.toMutableMap()
        if (offset == vanillaWorldMapOffsets[area]) changed.remove(area)
        else changed[area] = offset
        commit(editor, changed)
    }

    fun reset(editor: EditorState) = commit(editor, emptyMap())

    private fun commit(editor: EditorState, offsets: Map<Int, WorldMapOffset>) {
        if (editor.project.worldMapOffsets == offsets) return
        undo.addLast(editor.project.worldMapOffsets.toMap())
        if (undo.size > 100) undo.removeFirst()
        redo.clear()
        apply(editor, offsets)
    }

    fun undo(editor: EditorState) {
        val previous = undo.removeLastOrNull() ?: return
        redo.addLast(editor.project.worldMapOffsets.toMap())
        apply(editor, previous)
    }

    fun redo(editor: EditorState) {
        val next = redo.removeLastOrNull() ?: return
        undo.addLast(editor.project.worldMapOffsets.toMap())
        apply(editor, next)
    }

    private fun apply(editor: EditorState, offsets: Map<Int, WorldMapOffset>) {
        editor.updateWorldMapOffsets(offsets)
        revision++
        val positions = current(editor)
        val selected = positions.getValue(selectedArea)
        editor.logHistory.log("World layout · " + positions.positionsText().lineSequence().joinToString(" · "))
        editor.postStatus("World layout · ${MinimapData.AREA_NAMES[selectedArea]} (${selected.x}, ${selected.y})")
    }
}

internal fun Rectangle.inWorld(offset: WorldMapOffset): Rectangle =
    Rectangle(Math.addExact(x, offset.x), Math.addExact(y, offset.y), width, height)

internal fun worldMapBounds(
    areas: Map<Int, Rectangle>, offsets: Map<Int, WorldMapOffset>, crop: Boolean = true,
): Rectangle = areas.map { (area, bounds) ->
    val rect = if (crop) bounds else Rectangle(0, 0, MinimapData.MAP_WIDTH, MinimapData.MAP_HEIGHT)
    rect.inWorld(offsets.getValue(area))
}.reduceOrNull(Rectangle::union) ?: Rectangle(0, 0, 1, 1)

/** Coordinates of occupied screens, using distinct areas to avoid counting room-on-room coverage within one area. */
internal fun overlappingAreaScreens(
    occupied: Map<Int, List<Rectangle>>, offsets: Map<Int, WorldMapOffset>,
): Set<WorldMapOffset> {
    val owners = mutableMapOf<WorldMapOffset, Int>()
    val overlaps = mutableSetOf<WorldMapOffset>()
    for ((area, rects) in occupied) {
        val offset = offsets.getValue(area)
        for (rect in rects) {
            val placed = rect.inWorld(offset)
            for (y in placed.y until placed.y + placed.height) for (x in placed.x until placed.x + placed.width) {
                val screen = WorldMapOffset(x, y)
                val previous = owners.put(screen, area)
                if (previous != null && previous != area) overlaps += screen
            }
        }
    }
    return overlaps
}

internal data class WorldMapPrint(
    val offsets: Map<Int, WorldMapOffset>,
    val showNames: Boolean = true,
    val showLinks: Boolean = false,
    val transparent: Boolean = false,
    val crop: Boolean = true,
)

internal fun MapLink.worldLine(offsets: Map<Int, WorldMapOffset>): Line2D.Float {
    val from = offsets.getValue(source.area)
    val to = offsets.getValue(targetArea)
    return Line2D.Float(source.x + from.x, source.y + from.y, target.x + to.x, target.y + to.y)
}

internal fun MapLink.lineColor(line: Line2D.Float): Color = when {
    source.elevator -> Color(0x75BFFF)
    exact && hypot(line.x2 - line.x1, line.y2 - line.y1) <= .25f -> Color(0x8CE6AB)
    else -> Color(0xF5CB76)
}
