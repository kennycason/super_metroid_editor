package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.stateEditsForId
import com.supermetroid.editor.rom.stateEditsForSourceIndex
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.image.BufferedImage

internal const val NATIVE_MAP_SCREEN = MapRenderer.BLOCK_SIZE * MapRenderer.BLOCKS_PER_SCREEN

/** A detached copy of the layouts and graphics used when rendering room artwork. */
internal class RoomArtwork(
    areas: IntRange,
    layouts: List<DraftLayout>,
    private val renderers: Map<Int, MapRenderer>,
) {
    // Small side rooms can occupy unused screens of larger rooms and draw over them.
    private val byArea = layouts.sortedByDescending { it.width * it.height }.groupBy { it.room.area }
    val occupied = areas.associateWith { area ->
        byArea[area].orEmpty().map { it.room }.map { room -> Rectangle(room.mapX, room.mapY, room.width, room.height) }
    }
    val bounds = occupied.mapValues { (_, rooms) -> rooms.reduceOrNull(Rectangle::union) ?: Rectangle(0, 0, 1, 1) }

    // Native batches can be cancelled and started while the same view is still open.
    private val nativeRendering = Mutex()

    fun drawArea(g: Graphics2D, area: Int, cell: Int) = draw(area, cell, listOf(g)) {}

    /** Paint a batch of clipped regions at native scale. Each intersecting room is drawn once. */
    suspend fun nativeRegions(area: Int, regions: List<Rectangle>): List<BufferedImage> = nativeRendering.withLock {
        val context = currentCoroutineContext()
        val images = regions.map { rect ->
            BufferedImage(rect.width * NATIVE_MAP_SCREEN, rect.height * NATIVE_MAP_SCREEN, BufferedImage.TYPE_INT_ARGB)
        }
        val targets = images.zip(regions) { image, rect ->
            image.createGraphics().apply {
                clipRect(0, 0, image.width, image.height)
                translate(-rect.x * NATIVE_MAP_SCREEN, -rect.y * NATIVE_MAP_SCREEN)
            }
        }
        try {
            draw(area, NATIVE_MAP_SCREEN, targets) { context.ensureActive() }
        } finally {
            targets.forEach(Graphics2D::dispose)
        }
        images
    }

    private fun draw(area: Int, cell: Int, targets: List<Graphics2D>, checkActive: () -> Unit) {
        targets.forEach { it.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR) }
        for (layout in byArea[area].orEmpty()) {
            checkActive()
            val room = layout.room
            val x = room.mapX * cell
            val y = room.mapY * cell
            val width = room.width * cell
            val height = room.height * cell
            val intersecting = targets.filter { it.hitClip(x, y, width, height) }
            if (intersecting.isEmpty()) continue
            val renderer = renderers.getValue(room.tileset)
            val terrain = requireNotNull(renderer.renderRoomFromLevelData(room, layout.data, emptyList(), emptyList()))
            val background = renderer.renderLayer2(room, layout.data, libraryTilemap = layout.library)
            val image = buildCompositeImage(terrain, setOf(TileOverlay.LAYER2), showGrid = false, layer2Pixels = background)
            intersecting.forEach { it.drawImage(image, x, y, width, height, null) }
        }
    }
}

/** Freeze the project inputs on the UI thread before painting on a worker. */
internal fun captureRoomArtwork(editor: EditorState, parser: RomParser, areas: IntRange): RoomArtwork {
    val renderers = mutableMapOf<Int, MapRenderer>()
    val layouts = parser.roomCatalog.rooms.mapNotNull { info ->
        val id = info.getRoomIdAsInt()
        val native = requireNotNull(parser.readRoomHeader(id)) { "Cannot read ${info.name}." }
        val edits = editor.project.rooms[editor.project.roomKey(id)]
        if ((edits?.effectiveHeaderChange?.area ?: native.area) !in areas) return@mapNotNull null
        try {
            val layout = if (edits == null) DraftLayout(native, parser.decompressLZ2(native.levelDataPtr)) else {
                val model = editor.roomSourceSnapshot(id, parser)
                val selected = if (id == editor.currentRoomId) model.stateEditsForId(editor.currentStateId) else null
                val state = selected ?: model.stateEditsForSourceIndex(parser.preferredPreviewStateIndex(id))
                    ?: model.effectiveStates.last()
                editor.draftLayout(parser, model, state.id)
            }
            val room = layout.room
            require(room.mapX + room.width <= MinimapData.MAP_WIDTH && room.mapY + room.height <= MinimapData.MAP_HEIGHT) {
                "Move the room inside its area map."
            }
            renderers.getOrPut(room.tileset) { editor.roomArtworkRenderer(parser, room.tileset) }
            layout
        } catch (e: Exception) {
            throw IllegalStateException("${info.name} · ${e.message}", e)
        }
    }
    return RoomArtwork(areas, layouts, renderers)
}
