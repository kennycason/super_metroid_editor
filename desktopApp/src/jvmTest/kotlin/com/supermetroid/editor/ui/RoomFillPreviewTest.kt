package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class RoomFillPreviewTest {
    @Test
    fun `hover plans only the connected region without modifying the level or history`() {
        val editor = EditorState().apply { testMode = true; initTestLevel(4, 4) }
        val level = editor.workingLevelData!!
        for (y in 0..3) putWord(level, 2 + (y * 4 + 2) * 2, 0x8063)
        putWord(level, 2 + (1 * 4 + 1) * 2, 0x8063)
        val original = level.copyOf()
        val version = editor.editVersion
        editor.setBrushForTest(TileBrush.single(5, blockType = 1, bts = 0x12).copy(hFlip = true))

        val cache = RoomFillPreviewCache(editor::previewFloodFill)
        val preview = assertNotNull(cache.at(0, 0))
        assertEquals(7, preview.edits.size)
        assertTrue(preview.edits.all { it.blockX < 2 && (it.blockX != 1 || it.blockY != 1) })
        assertTrue(preview.edits.all { it.newBlockWord == 0x1405 && it.newBts == 0x52 })
        assertSame(preview, cache.at(1, 3), "Moving inside a region should reuse its image")
        assertContentEquals(original, editor.workingLevelData)
        assertEquals(version, editor.editVersion)
        assertFalse(editor.dirty)
        assertTrue(editor.undoStack.isEmpty())

        editor.beginStroke()
        assertTrue(editor.floodFill(0, 0))
        assertTrue(editor.endStroke())
        assertEquals(preview.edits, editor.undoStack.last().edits)
        assertTrue(editor.undo())
        assertContentEquals(original, editor.workingLevelData)
    }

    @Test
    fun `embedded background preview and fill preserve terrain and collision`() {
        val editor = EditorState().apply {
            testMode = true
            initTestLevel(4, 4, includeLayer2 = true)
            activeRoomLayer = RoomEditLayer.LAYER2
            setBrushForTest(TileBrush.single(5, blockType = 8, bts = 0x12).copy(hFlip = true))
        }
        val level = editor.workingLevelData!!
        val backgroundStart = 2 + 16 * 3
        for (y in 0..3) putWord(level, backgroundStart + (y * 4 + 2) * 2, 0x63)
        for (i in 0..15) level[2 + 16 * 2 + i] = 7
        val original = level.copyOf()
        val preview = editor.previewFloodFill(0, 0)
        assertEquals(8, preview.size)
        assertTrue(preview.all { it.layer == TILE_EDIT_LAYER_2 && it.newBlockWord == 0x405 && it.newBts == 0 })
        assertContentEquals(original, editor.workingLevelData)

        editor.beginStroke()
        assertTrue(editor.floodFill(0, 0))
        assertTrue(editor.endStroke())
        for (y in 0..3) for (x in 0..3) {
            assertEquals(0, editor.readBlockWord(x, y))
            assertEquals(7, editor.readBts(x, y))
            assertEquals(if (x < 2) 0x405 else if (x == 2) 0x63 else 0, editor.readLayer2BlockWord(x, y))
        }
        assertTrue(editor.undo())
        assertContentEquals(original, editor.workingLevelData)
    }

    @Test
    fun `unavailable and no-op fills have no preview`() {
        val editor = EditorState().apply { testMode = true; initTestLevel(4, 4) }
        assertTrue(editor.previewFloodFill(0, 0).isEmpty())
        editor.setBrushForTest(TileBrush.single(0, blockType = 0))
        assertTrue(editor.previewFloodFill(0, 0).isEmpty())
        editor.setBrushForTest(TileBrush.single(5))
        assertTrue(editor.previewFloodFill(-1, 0).isEmpty())
        assertTrue(editor.previewFloodFill(4, 0).isEmpty())
        editor.activeRoomLayer = RoomEditLayer.LAYER2
        assertTrue(editor.previewFloodFill(0, 0).isEmpty())
        editor.activeRoomLayer = RoomEditLayer.LAYER1
        editor.setBrushForTest(TileBrush(listOf(listOf(1, 2))))
        assertTrue(editor.previewFloodFill(0, 0).isEmpty())
    }

    @Test
    fun `preview artwork follows brush flips and leaves holes in the region transparent`() {
        val graphics = TileGraphics(TestRomHelper.requireRomParser()).apply { assertTrue(loadTileset(0)) }
        val brush = TileBrush.single(269).copy(hFlip = true, vFlip = true)
        val preview = RoomFillPreview(listOf(TileEdit(1, 0, 0, 269), TileEdit(0, 1, 0, 269), TileEdit(1, 1, 0, 269)))
        val image = assertNotNull(preview.render(graphics, brush))
        val pixels = assertNotNull(graphics.renderMetatile(269))
        for (y in 0..15) for (x in 0..15) {
            assertEquals(0, image.getRGB(x, y), "The unfilled hole should be transparent")
            assertEquals(pixels[(15 - y) * 16 + 15 - x].takeUnless { it == 0 } ?: 0xFF000000.toInt(),
                image.getRGB(16 + x, y))
        }
    }

    @Test
    fun `fill overlay blends tile artwork at seventy percent opacity`() = runBlocking<Unit> {
        val graphics = TileGraphics(TestRomHelper.requireRomParser()).apply { assertTrue(loadTileset(0)) }
        val brush = TileBrush.single(269)
        val pixels = assertNotNull(graphics.renderMetatile(269))
        val pixel = pixels.indices.first { pixels[it] and 0xFFFFFF != 0 }
        val background = 0xFF204060.toInt()
        withHeadlessComposeScene(Constraints.fixed(32, 16), content = {
            Box(Modifier.fillMaxSize().background(Color(background))) {
                RoomFillPreviewOverlay(RoomFillPreview(listOf(TileEdit(0, 0, 0, 269))), brush, graphics,
                    2, 1, 0, Modifier.matchParentSize())
            }
        }, afterTest = { surface ->
            surface.makeImageSnapshot().use { image -> Bitmap.makeFromImage(image).use { bitmap ->
                val actual = bitmap.getColor(pixel % 16, pixel / 16)
                for (shift in listOf(0, 8, 16)) {
                    val expected = (((pixels[pixel] ushr shift) and 255) * 0.7f +
                        ((background ushr shift) and 255) * 0.3f).roundToInt()
                    assertTrue(abs(expected - ((actual ushr shift) and 255)) <= 2)
                }
                assertEquals(background, bitmap.getColor(24, 8), "Unfilled cells should retain the room image")
            } }
        }) { _, _ -> }
    }

    @Test
    fun `room canvas shows bucket preview on hover and clears it on exit or tool change`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            val canvas = awaitComposeValue(render, "Expected a loaded room canvas") {
                scene.image(room.name)?.takeIf { editor.workingLevelData != null }
            }
            editor.selectMetatile(82)
            editor.activeTool = EditorTool.FILL
            render()
            val original = editor.workingLevelData!!.copyOf()
            val dirty = editor.dirty
            val version = editor.editVersion
            val position = canvas.positionInRoot + Offset(canvas.size.width / editor.workingBlocksWide * 1.5f,
                canvas.size.height / editor.workingBlocksTall * 1.5f)
            scene.sendPointerEvent(PointerEventType.Move, position)
            render()
            assertTrue(editor.hoverBlockX >= 0,
                "Pointer $position on ${canvas.boundsInRoot} left hover at ${editor.hoverBlockX},${editor.hoverBlockY}")
            val plan = editor.previewFloodFill(editor.hoverBlockX, editor.hoverBlockY)
            assertTrue(plan.isNotEmpty(), "Expected a fill at ${editor.hoverBlockX},${editor.hoverBlockY}; tool=${editor.activeTool}")
            val preview = awaitComposeValue(render, "Expected the bucket's hover preview") { scene.image("Fill preview") }
            assertEquals("${plan.size} tiles, 70% opacity", preview.config[SemanticsProperties.StateDescription])
            assertContentEquals(original, editor.workingLevelData)
            assertEquals(dirty, editor.dirty)
            assertEquals(version, editor.editVersion)

            scene.sendPointerEvent(PointerEventType.Move, Offset(position.x, canvas.boundsInRoot.top - 2f))
            awaitComposeValue(render, "Leaving the room should hide the fill preview") {
                Unit.takeIf { scene.image("Fill preview") == null }
            }
            scene.sendPointerEvent(PointerEventType.Move, position)
            awaitComposeValue(render, "Re-entering the room should restore the fill preview") { scene.image("Fill preview") }
            editor.activeTool = EditorTool.PAINT
            awaitComposeValue(render, "Switching to Paint should restore its brush preview") { scene.image("Brush preview") }
            assertNull(scene.image("Fill preview"))
        }
    }

    private fun putWord(data: ByteArray, offset: Int, word: Int) {
        data[offset] = word.toByte()
        data[offset + 1] = (word ushr 8).toByte()
    }

    private fun ComposeScene.image(description: String): SemanticsNode? {
        fun descendants(node: SemanticsNode): Sequence<SemanticsNode> =
            sequenceOf(node) + node.children.asSequence().flatMap(::descendants)
        return roots.asSequence().flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }.firstOrNull {
            description in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }
    }
}
