package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TileGraphics
import kotlin.math.round

/** A private working copy keeps in-progress strokes out of saves, exports and the Tiles tab. */
internal class RoomTilePixelDraft private constructor(
    val x: Int, val y: Int, val word: Int, val graphics: TileGraphics,
    val defaults: Map<Int, IntArray>, val openOnLeft: Boolean,
    private val shotSwitch: RomParser.PlmEntry?,
) {
    val metatile = word and 0x3FF
    fun sourceX(x: Int) = if (word and 0x400 != 0) 15 - x else x
    fun sourceY(y: Int) = if (word and 0x800 != 0) 15 - y else y
    var preview by mutableStateOf<IntArray?>(null)
    val sharing = run {
        val count = (0 until graphics.definedMetatileCount()).count { index ->
            index != metatile && graphics.getMetatileWords(index)?.any { (it and 0x3FF) in defaults } == true
        }
        when {
            defaults.keys.any { graphics.tileSource(it) == TileGraphics.TileSource.CRE } ->
                "Shared graphics · Changes can affect other tilesets"
            count > 0 -> "Shares graphics with $count other tile${if (count == 1) "" else "s"}"
            else -> "Changes affect every use of tile #$metatile"
        }
    }

    fun matches(editor: EditorState): Boolean =
        x in 0 until editor.workingBlocksWide && y in 0 until editor.workingBlocksTall &&
        editor.currentTilesetId == graphics.getCachedTilesetId() &&
        (if (shotSwitch == null) editor.readBlockWord(x, y) and 0xFFF == word
         else shotSwitch in editor.getPlmsAt(x, y)) &&
        graphics.getMetatileWords(metatile).contentEquals(editor.tileGraphics?.getMetatileWords(metatile))

    companion object {
        fun open(editor: EditorState, parser: RomParser, x: Int, y: Int, openOnLeft: Boolean,
                 shotSwitch: RomParser.PlmEntry? = null): RoomTilePixelDraft? {
            if (x !in 0 until editor.workingBlocksWide || y !in 0 until editor.workingBlocksTall) return null
            val word = if (shotSwitch == null) editor.readBlockWord(x, y) and 0xFFF else {
                if (!ShotSwitch.isSwitch(shotSwitch.id) || shotSwitch.x != x || shotSwitch.y != y) return null
                ShotSwitch.art(shotSwitch.id)
            }
            val id = editor.currentTilesetId
            val current = editor.tileGraphics ?: return null
            val index = word and 0x3FF
            if (current.getCachedTilesetId() != id || index >= current.definedMetatileCount()) return null
            val pieces = current.getMetatileWords(index)?.map { it and 0x3FF }?.distinct() ?: return null
            val copy = TileGraphics(parser)
            if (!copy.loadTileset(id)) return null
            // A pasted metatile may point to different pieces than it did in the base ROM.
            // Restore those slots only, leaving the current composition and palette intact.
            val defaults = pieces.associateWith { copy.readTileIndices(it) ?: return null }
            editor.applyCustomGfxToTileGraphics(copy, id)
            return RoomTilePixelDraft(x, y, word, copy, defaults, openOnLeft, shotSwitch).takeIf { it.matches(editor) }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun RoomTilePixelEditor(
    draft: RoomTilePixelDraft, editor: EditorState, viewport: IntSize, onFocus: (Boolean) -> Unit,
    onApplied: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    with(LocalDensity.current) {
        FloatingTilePixelEditor(viewport.width.toDp(), viewport.height.toDp(), draft.metatile,
            onActivate = { focus.requestFocus() }, onClose = onClose, compact = true, openOnLeft = draft.openOnLeft,
            modifier = modifier.onFocusChanged { onFocus(it.hasFocus) }.focusGroup()) { zoom ->
            TilePixelEditor(draft.graphics, editor, null, onClose, zoom, Modifier.focusRequester(focus),
                roomDraft = draft, onApplied = onApplied)
        }
    }
}

/** Draw only the active placement during a stroke. Apply refreshes the complete room normally. */
@Composable
internal fun RoomTilePixelPreview(
    draft: RoomTilePixelDraft, roomWidth: Int, roomHeight: Int, background: IntArray?, modifier: Modifier,
) {
    Canvas(modifier) {
        val tile = Size(16 * size.width / roomWidth, 16 * size.height / roomHeight)
        draft.preview?.let { drawRoomTilePreview(draft.x, draft.y, it, tile, roomWidth, background) }
        drawRect(Color.Yellow, Offset(draft.x * tile.width, draft.y * tile.height), tile, style = Stroke(1.dp.toPx()))
    }
}

/** Transparent pixels reveal Layer 2, including when replacing an existing PLM drawing. */
internal fun DrawScope.drawRoomTilePreview(
    blockX: Int, blockY: Int, pixels: IntArray, tile: Size, roomWidth: Int, background: IntArray?,
) {
    val pixel = Size(tile.width / 16, tile.height / 16)
    pixels.forEachIndexed { index, argb ->
        val x = blockX * 16 + index % 16
        val y = blockY * 16 + index / 16
        val color = if (argb != 0) argb else background?.getOrNull(y * roomWidth + x)
            ?.takeIf { it != 0 } ?: RomConstants.ROM_BG_COLOR
        // Snap shared edges once so fractional zoom cannot reveal the old tile between pixels.
        val left = round(x * pixel.width)
        val top = round(y * pixel.height)
        drawRect(Color(color), Offset(left, top),
            Size(round((x + 1) * pixel.width) - left, round((y + 1) * pixel.height) - top))
    }
}
