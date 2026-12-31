package com.supermetroid.editor.ui

import com.supermetroid.editor.data.WorldMapOffset
import com.supermetroid.editor.data.WorldMapScreenEdit
import com.supermetroid.editor.rom.MinimapData
import java.awt.Rectangle
import kotlin.math.floor

private fun sourceIndex(x: Int, y: Int): Int? =
    (y * MinimapData.MAP_WIDTH + x).takeIf { x in 0 until MinimapData.MAP_WIDTH && y in 0 until MinimapData.MAP_HEIGHT }

private fun sourceScreen(index: Int) = WorldMapOffset(index % MinimapData.MAP_WIDTH, index / MinimapData.MAP_WIDTH)

private fun WorldMapOffset.screenBounds() = Rectangle(x, y, 1, 1)

/** Right and bottom edges at integer coordinates belong to the preceding source screen. */
internal fun worldMapAnchorScreen(x: Float, y: Float, edge: Int?): Int? = sourceIndex(
    floor(if (edge == 1) Math.nextDown(x) else x).toInt(),
    floor(if (edge == 3) Math.nextDown(y) else y).toInt(),
)

internal data class WorldMapPlacement(
    val area: Int,
    val offset: WorldMapOffset,
    val sourceBounds: Rectangle,
    val regions: List<Rectangle>,
    val clipped: Boolean,
    val selected: Boolean = false,
) {
    val bounds = sourceBounds.inWorld(offset)
}

internal data class ProjectedWorldArea(
    val placements: List<WorldMapPlacement>,
    val visible: Map<Int, WorldMapOffset>,
    val hidden: Map<Int, WorldMapOffset>,
) {
    val bounds = placements.map { it.bounds }.reduceOrNull(Rectangle::union)

    fun select(rect: Rectangle, includeHidden: Boolean): Set<Int> = buildSet {
        for ((index, point) in visible) if (rect.contains(point.x, point.y)) add(index)
        if (includeHidden) for ((index, point) in hidden) if (rect.contains(point.x, point.y)) add(index)
    }
}

/** Source screens, view hit targets and PNG clipping share the same world translations. */
internal class WorldMapProjection(
    contentBounds: Map<Int, Rectangle>,
    occupied: Map<Int, List<Rectangle>>,
    private val offsets: Map<Int, WorldMapOffset>,
    private val screenEdits: Map<Int, Map<Int, WorldMapScreenEdit>> = emptyMap(),
    selection: WorldTileSelection? = null,
) {
    val areas = contentBounds.toSortedMap().mapValues { (area, bounds) ->
        projectArea(area, bounds, occupied[area].orEmpty(), offsets.getValue(area), screenEdits[area].orEmpty(),
            selection?.takeIf { it.area == area }?.screens.orEmpty())
    }
    val placements = areas.values.flatMap { it.placements }

    fun bounds(crop: Boolean = true, includeHidden: Boolean = false): Rectangle {
        val visible = areas.values.mapNotNull { it.bounds }
        val hidden = if (includeHidden) areas.values.flatMap { it.hidden.values }.map { it.screenBounds() } else emptyList()
        val grids = if (crop) emptyList() else areas.keys.map { area ->
            Rectangle(0, 0, MinimapData.MAP_WIDTH, MinimapData.MAP_HEIGHT).inWorld(offsets.getValue(area))
        }
        return (visible + hidden + grids).reduceOrNull(Rectangle::union) ?: Rectangle(0, 0, 1, 1)
    }

    fun hit(point: WorldMapOffset, wantedArea: Int? = null, includeHidden: Boolean = false): WorldTileSelection? {
        val candidates = if (wantedArea == null) areas.entries.toList().asReversed()
        else areas.entries.filter { it.key == wantedArea }
        for ((area, projected) in candidates) {
            val hidden = if (includeHidden) projected.hidden.entries.lastOrNull { it.value == point } else null
            val hit = hidden ?: projected.visible.entries.lastOrNull { it.value == point }
            if (hit != null) return WorldTileSelection(area, setOf(hit.key))
        }
        return null
    }

    fun overlaps(movedArea: Int? = null, delta: WorldMapOffset = WorldMapOffset(0, 0), selected: Set<Int>? = null): Set<WorldMapOffset> {
        val seen = mutableSetOf<WorldMapOffset>()
        return buildSet {
            for ((area, projected) in areas) for ((index, point) in projected.visible) {
                val moved = if (area == movedArea && (selected == null || index in selected)) point + delta else point
                if (!seen.add(moved)) add(moved)
            }
        }
    }

    fun anchorOffset(area: Int, x: Float, y: Float, edge: Int?): WorldMapOffset? {
        val index = worldMapAnchorScreen(x, y, edge)
        val edit = index?.let { screenEdits[area]?.get(it) }
        if (edit?.hidden == true) return null
        val base = offsets.getValue(area)
        return if (edit == null) base else base + edit.offset
    }
}

private fun projectArea(
    area: Int,
    bounds: Rectangle,
    occupied: List<Rectangle>,
    base: WorldMapOffset,
    edits: Map<Int, WorldMapScreenEdit>,
    selected: Set<Int>,
): ProjectedWorldArea {
    val source = buildSet {
        for (room in occupied) for (y in room.y until room.y + room.height) for (x in room.x until room.x + room.width) {
            sourceIndex(x, y)?.let(::add)
        }
    }.sorted()
    if (source.none { it in edits || it in selected }) {
        return ProjectedWorldArea(listOf(WorldMapPlacement(area, base, bounds, occupied, clipped = false)),
            source.associateWith { sourceScreen(it) + base }, emptyMap())
    }

    val visible = linkedMapOf<Int, WorldMapOffset>()
    val hidden = linkedMapOf<Int, WorldMapOffset>()
    // Keep unchanged cells behind moved pieces and keep overlaps deterministic.
    val groups = linkedMapOf((base to false) to mutableListOf<Int>())
    for (index in source) {
        val edit = edits[index]
        val offset = if (edit == null) base else base + edit.offset
        if (edit?.hidden == true) hidden[index] = sourceScreen(index) + offset
        else groups.getOrPut(offset to (index in selected)) { mutableListOf() }.add(index)
    }
    val placements = buildList {
        for ((group, indices) in groups.entries.sortedBy { it.key.second }) {
            if (indices.isEmpty()) continue
            val (offset, moving) = group
            for (index in indices) visible[index] = sourceScreen(index) + offset
            val regions = horizontalRuns(indices)
            add(WorldMapPlacement(area, offset, regions.reduce(Rectangle::union), regions, clipped = true, selected = moving))
        }
    }
    return ProjectedWorldArea(placements, visible, hidden)
}

private fun horizontalRuns(indices: List<Int>): List<Rectangle> = buildList {
    for (index in indices) {
        val source = sourceScreen(index)
        val previous = lastOrNull()
        if (previous != null && previous.y == source.y && previous.x + previous.width == source.x) previous.width++
        else add(source.screenBounds())
    }
}
