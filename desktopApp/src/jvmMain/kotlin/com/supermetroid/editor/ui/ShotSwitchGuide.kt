package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RomParser.PlmEntry
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TileGraphics

/** Room coordinates only. The link is transient and follows the inspector's uncommitted choice. */
internal data class ShotSwitchGuide(val button: PlmEntry, val target: PlmEntry, val previewArt: Boolean) {
    val switchBounds = IntRect(button.x, button.y, button.x + 1, button.y + 1)
    val targetBounds = ShotSwitch.targetEnd(target).let { (x, y) ->
        IntRect(minOf(target.x, x), minOf(target.y, y), maxOf(target.x, x) + 1, maxOf(target.y, y) + 1)
    }

    /** Keep the coordinate label in sync without rebuilding the room image on each art choice. */
    fun labelOverride(entries: List<PlmEntry>): PlmEntry? = entries.singleOrNull {
        ShotSwitch.isSwitch(it.id) && it.x == button.x && it.y == button.y && it.param != button.param
    }?.copy(param = button.param)
}

internal fun TileGraphics.switchPixels(art: Int): IntArray? {
    val pixels = renderMetatile(art and 0x3FF) ?: return null
    val flip = (if (art and 0x400 != 0) 15 else 0) or (if (art and 0x800 != 0) 240 else 0)
    return if (flip == 0) pixels else IntArray(256) { pixels[it xor flip] }
}

@Composable
internal fun ShotSwitchGuideOverlay(
    guide: ShotSwitchGuide, graphics: TileGraphics?, version: Int, blocksWide: Int, blocksTall: Int,
    background: IntArray?, modifier: Modifier,
) {
    val preview = remember(guide, graphics, version) {
        if (guide.previewArt) graphics?.switchPixels(ShotSwitch.art(guide.button.id)) else null
    }
    Canvas(modifier) {
        val tile = Size(size.width / blocksWide, size.height / blocksTall)
        preview?.let { drawRoomTilePreview(guide.button.x, guide.button.y, it, tile, blocksWide * 16, background) }
        fun outline(area: IntRect) {
            val origin = Offset(area.left * tile.width, area.top * tile.height)
            val extent = Size(area.width * tile.width, area.height * tile.height)
            drawRect(Color.Black.copy(alpha = 0.7f), origin, extent, style = Stroke(3.dp.toPx()))
            drawRect(Color.White, origin, extent, style = Stroke(1.5.dp.toPx()))
        }
        outline(guide.switchBounds)
        outline(guide.targetBounds)
    }
}
