package com.supermetroid.editor.ui

import com.supermetroid.editor.data.ProjectNewRoom
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.rom.BackgroundTilemap
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.roomSizeProblem
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.readEditableLibraryBackground
import java.awt.image.BufferedImage
import java.util.Base64

internal enum class DraftLayer(val label: String) {
    COMBINED("Combined"), TERRAIN("Terrain"), BACKGROUND("Background"), EMBEDDED("Embedded L2"),
}

internal class DraftLayout(val room: Room, val data: ByteArray, val library: BackgroundTilemap? = null) {
    val width = room.width * 16
    val height = room.height * 16
    val embedded = embeddedLayer2StartOffset(data, width * height) != null
    val usesLibrary = room.bgDataPtr != 0
    val backgroundName = when {
        usesLibrary -> "Library $" + room.bgDataPtr.toString(16).uppercase()
        embedded -> "Embedded L2"
        else -> "No background"
    }

    fun describeBlock(index: Int): String {
        val x = index % width
        val y = index / width
        fun word(layer: Int) = levelWordAt(data, x, y, layer, width, height)
        return buildList {
            add("($x, $y)")
            add("L1 %04X".format(word(1)))
            add("BTS %02X".format(levelBtsAt(data, x, y, width)))
            if (embedded) add("Embedded L2 %04X".format(word(2)))
        }.joinToString("   ·   ")
    }

    init {
        roomSizeProblem(room.width, room.height)?.let { throw IllegalArgumentException(it) }
        require(data.size >= 2)
        val size = (data[0].toInt() and 255) or ((data[1].toInt() and 255) shl 8)
        require(size % 2 == 0 && size >= 2 * width * height && data.size >= 2 + size + size / 2) {
            "The layout has incomplete terrain or BTS data."
        }
    }
}

/** Creation has no published room pointer yet. Render the exact single-state seed. */
internal fun ProjectNewRoom.draftLayout() = DraftLayout(
    Room(
        previewRoomId, name, handle, header.index, header.area, header.mapX, header.mapY,
        header.width, header.height, header.upScroller, header.downScroller, header.creBitflag,
        doorOut = 0, tileset = initialState.tileset, bgDataPtr = initialState.bgDataPtr,
        bgScrolling = initialState.bgScrolling,
    ),
    Base64.getDecoder().decode(initialState.levelDataBase64),
)

/** The caller supplies a detached model so populating a missing manifest cannot dirty the editor. */
internal fun EditorState.draftLayout(parser: RomParser, model: RoomEdits, stateId: String): DraftLayout {
    val native = requireNotNull(parser.readRoomHeader(model.roomId))
    val state = model.ensureStateManifest(parser).single { it.id == stateId }
    val changes = model.effectiveHeaderChange
    val room = RoomStateLoader.header(native, model, state, requireNotNull(state.baseSourceStateIndex()), parser).copy(
        width = changes?.width ?: native.width, height = changes?.height ?: native.height,
        area = changes?.area ?: native.area,
        mapX = changes?.mapX ?: native.mapX, mapY = changes?.mapY ?: native.mapY,
    )
    val library = state.libraryBackgroundEdits?.let { edits ->
        requireNotNull(parser.readEditableLibraryBackground(room.bgDataPtr)?.applyEdits(edits)) {
            "The edited library background is unavailable."
        }
    }
    return DraftLayout(room, requireNotNull(effectiveLevelDataForAi(model, state, parser)), library)
}

/** One selected state. Bits 0 and 1 identify L1 (including BTS) and embedded L2 changes. */
internal class DraftChanges(before: DraftLayout?, after: DraftLayout) {
    private val flags = ByteArray(after.width * after.height)
    val libraryChanged = before != null && before.room.bgDataPtr != after.room.bgDataPtr
    val terrainCount: Int
    val embeddedCount: Int

    init {
        val w = after.width
        val h = after.height
        if (before != null) {
            require(before.width == w && before.height == h)
            for (i in flags.indices) {
                val x = i % w
                val y = i / w
                val terrain = levelWordAt(before.data, x, y, 1, w, h) != levelWordAt(after.data, x, y, 1, w, h) ||
                    levelBtsAt(before.data, x, y, w) != levelBtsAt(after.data, x, y, w)
                val embedded = levelWordAt(before.data, x, y, 2, w, h) != levelWordAt(after.data, x, y, 2, w, h)
                flags[i] = ((if (terrain) 1 else 0) or (if (embedded) 2 else 0)).toByte()
            }
        }
        terrainCount = flags.count { it.toInt() and 1 != 0 }
        embeddedCount = flags.count { it.toInt() and 2 != 0 }
    }

    fun visible(layer: DraftLayer, layout: DraftLayout): List<Int> {
        val mask = when (layer) {
            DraftLayer.COMBINED -> 3
            DraftLayer.TERRAIN -> 1
            DraftLayer.BACKGROUND -> if (layout.usesLibrary) 0 else 2
            DraftLayer.EMBEDDED -> 2
        }
        return flags.indices.filter { flags[it].toInt() and mask != 0 }
    }
}

/** Freeze the project graphics in a private cache before rendering off the UI thread. */
internal fun EditorState.roomArtworkRenderer(parser: RomParser, tileset: Int): MapRenderer {
    val graphics = TileGraphics(parser)
    check(graphics.loadTileset(tileset)) { "Tileset $tileset is unavailable." }
    applyCustomGfxToTileGraphics(graphics, tileset)
    return MapRenderer(parser, graphics)
}

/** Only this preview owns the renderer and its graphics cache. Never load the state on the editor canvas. */
internal class AiRoomDraft(
    editor: EditorState,
    parser: RomParser,
    val before: DraftLayout?,
    val after: DraftLayout,
) {
    val changes = DraftChanges(before, after)
    val layers = buildList {
        add(DraftLayer.COMBINED)
        add(DraftLayer.TERRAIN)
        if (after.usesLibrary || before?.usesLibrary == true || after.embedded || before?.embedded == true)
            add(DraftLayer.BACKGROUND)
        if ((after.usesLibrary && after.embedded) || (before?.usesLibrary == true && before.embedded))
            add(DraftLayer.EMBEDDED)
    }

    private val renderer = runCatching { editor.roomArtworkRenderer(parser, after.room.tileset) }

    // A cancelled background render may finish after a view change. TileGraphics caches are mutable.
    @Synchronized
    fun render(layout: DraftLayout, layer: DraftLayer): BufferedImage {
        val map = renderer.getOrThrow()
        val room = layout.room
        val terrain = requireNotNull(map.renderRoomFromLevelData(room, layout.data, emptyList(), emptyList()))
        val showEmbedded = layer == DraftLayer.EMBEDDED
        val background = when {
            layer == DraftLayer.TERRAIN -> null
            !showEmbedded && layout.usesLibrary -> requireNotNull(
                map.renderLayer2(room, layout.data, libraryTilemap = layout.library)
            ) { "Library background unavailable. Try Terrain." }
            layout.embedded -> requireNotNull(map.renderLayer2(room, layout.data, embeddedOnly = true))
            else -> null
        }
        return buildCompositeImage(
            terrain, setOf(TileOverlay.LAYER2), showGrid = false, layer2Pixels = background,
            showLayer1 = layer == DraftLayer.COMBINED || layer == DraftLayer.TERRAIN,
        )
    }
}
