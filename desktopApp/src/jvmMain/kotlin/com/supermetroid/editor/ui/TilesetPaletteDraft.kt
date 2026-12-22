package com.supermetroid.editor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.TileGraphics

internal class TilesetPaletteDraft(val graphics: TileGraphics) {
    private val edits = mutableStateMapOf<Int, Int>()
    val hasChanges: Boolean get() = edits.isNotEmpty()

    fun colorAt(row: Int, column: Int): Int =
        edits[row * 16 + column] ?: graphics.getSnesBgr555(row, column)

    fun setColor(row: Int, column: Int, color: Int) {
        val index = row * 16 + column
        if (color == graphics.getSnesBgr555(row, column)) edits.remove(index)
        else edits[index] = color
    }

    fun clear() = edits.clear()

    @Composable
    fun previewPalettes(paletteVersion: Int): Array<IntArray>? {
        val changes = edits.toMap()
        return remember(this, paletteVersion, changes) {
            graphics.getPalettes()?.apply {
                for ((index, color) in changes) {
                    this[index / 16][index % 16] = SpritePalettes.bgr555ToArgb(color)
                }
            }
        }
    }

    fun apply(editor: EditorState, roomDraft: RoomTilePixelDraft? = null): Boolean {
        if (!hasChanges) return true
        val id = graphics.getCachedTilesetId()
        if (roomDraft == null) {
            if (editor.editorTilesetId != id || editor.editorTileGraphics !== graphics) return false
        } else if (roomDraft.graphics !== graphics || !roomDraft.matches(editor)) return false
        val colors = IntArray(8 * 16) { colorAt(it / 16, it % 16) }
        val status = editor.tilesetPaletteEditingStatus(id)
        if (!editor.saveTilesetPaletteFromColors(id, colors)) return false
        if (roomDraft != null) editor.applyCustomPaletteToTileGraphics(graphics, id)
        clear()
        for (affectedId in status.affectedTilesetIds.ifEmpty { listOf(id) }) {
            editor.clearPaletteEffect("tileset:$affectedId")
        }
        if (!status.sourceManaged) editor.postStatus("Applied palette to tileset $id")
        return true
    }
}

@Composable
internal fun TilesetEditorState.previewPalette(draft: TilesetPaletteDraft?) {
    DisposableEffect(this, draft) {
        if (draft != null) paletteDraft = draft
        onDispose { if (paletteDraft === draft) paletteDraft = null }
    }
}
