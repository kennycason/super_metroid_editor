package com.supermetroid.editor.ui

import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.rom.ProjectRoomExporter
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ShiftSelectionTest {

    private fun newState(): EditorState {
        val state = EditorState()
        state.testMode = true
        state.initTestLevel(blocksWide = 6, blocksTall = 6)
        return state
    }

    private fun EditorState.writeWord(bx: Int, by: Int, word: Int) {
        val data = workingLevelData!!
        val idx = by * workingBlocksWide + bx
        val offset = 2 + idx * 2
        data[offset] = (word and 0xFF).toByte()
        data[offset + 1] = ((word shr 8) and 0xFF).toByte()
    }

    private fun EditorState.writeBtsForTest(bx: Int, by: Int, bts: Int) {
        val data = workingLevelData!!
        val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        val idx = by * workingBlocksWide + bx
        data[2 + layer1Size + idx] = bts.toByte()
    }

    @Test
    fun `background selection and pattern capture only L2 artwork and preserve flips`() {
        val state = newState()
        state.initTestLevel(6, 6, includeLayer2 = true)
        state.writeWord(0, 0, 0x8123)
        state.writeBtsForTest(0, 0, 0x78)
        state.activeRoomLayer = RoomEditLayer.LAYER2
        val offset = 2 + 6 * 6 * 3
        byteArrayOf(5, 4, 6, 9).copyInto(state.workingLevelData!!, offset)
        state.mapSelStart = 0 to 0
        state.mapSelEnd = 1 to 0
        val selection = requireNotNull(state.selectionPattern())
        assertEquals(5, selection.cells[0]?.metatile)
        assertEquals(0x106, selection.cells[1]?.metatile)
        assertEquals(0, selection.cells[0]?.bts)
        assertEquals(0, selection.cells[0]?.blockType)
        assertEquals(state.currentTilesetId, selection.tilesetId)
        assertTrue(state.captureMapSelection())
        assertEquals(0, state.brush!!.btsAt(0, 0))
        state.beginStroke()
        assertTrue(state.paintAt(1, 1))
        assertTrue(state.endStroke())
        assertEquals(0x405, state.readLayer2BlockWord(1, 1))
        assertEquals(0x906, state.readLayer2BlockWord(2, 1))
        assertEquals(0, state.readBlockWord(1, 1))
        assertTrue(state.undo())
        assertEquals(0, state.readLayer2BlockWord(1, 1))
    }

    @Test
    fun `shift selection creates floating preview without modifying tiles`() {
        val state = newState()
        val sourceWord = 0x8005
        val destWord = 0x8009
        state.writeWord(1, 1, sourceWord)
        state.writeBtsForTest(1, 1, 0x12)
        state.writeWord(2, 1, destWord)

        state.mapSelStart = 1 to 1
        state.mapSelEnd = 1 to 1
        state.shiftSelection(1, 0)

        assertEquals(sourceWord, state.readBlockWord(1, 1), "Source remains unchanged while preview floats")
        assertEquals(0x12, state.readBts(1, 1))
        assertEquals(destWord, state.readBlockWord(2, 1), "Destination is not overwritten before commit")
        assertEquals(FloatingMapSelection(2, 1), state.floatingSelection)
        assertNull(state.mapSelStart)
        assertNotNull(state.brush)
    }

    @Test
    fun `commit floating selection writes destination as one undoable placement`() {
        val state = newState()
        val sourceWord = 0x8005
        val destWord = 0x8009
        state.writeWord(1, 1, sourceWord)
        state.writeBtsForTest(1, 1, 0x12)
        state.writeWord(2, 1, destWord)

        state.mapSelStart = 1 to 1
        state.mapSelEnd = 1 to 1
        state.shiftSelection(1, 0)
        val committed = state.commitFloatingSelection()

        assertTrue(committed)
        assertEquals(sourceWord, state.readBlockWord(1, 1), "Selection placement copies; it does not clear source")
        assertEquals(sourceWord, state.readBlockWord(2, 1), "Destination is overwritten only after commit")
        assertEquals(0x12, state.readBts(2, 1))
        assertNull(state.floatingSelection)

        state.undo()
        assertEquals(destWord, state.readBlockWord(2, 1), "Undo restores overwritten destination")
        assertEquals(sourceWord, state.readBlockWord(1, 1), "Undo leaves original source intact")
    }

    @Test
    fun `floating selection can cross the room edges while retaining an overlapping tile`() {
        val state = newState()
        state.writeWord(4, 4, 0x8010)
        state.writeWord(5, 5, 0x8011)
        state.mapSelStart = 4 to 4
        state.mapSelEnd = 5 to 5

        state.shiftSelection(10, 10)

        assertEquals(FloatingMapSelection(5, 5), state.floatingSelection)
        state.setFloatingSelectionPosition(-9, -9)
        assertEquals(FloatingMapSelection(-1, -1), state.floatingSelection)
    }

    @Test
    fun `selected slopes mirror their independent collision orientation and undo together`() {
        for (horizontal in listOf(true, false)) for (bts in listOf(0x12, 0x52, 0x92, 0xD2, 0x13, 0x93, 0x94, 0x95)) {
            val state = newState()
            state.writeWord(1, 1, 0x1C42)
            state.writeBtsForTest(1, 1, bts)
            state.writeWord(2, 1, 0x1843)
            state.writeBtsForTest(2, 1, bts xor 0x40)
            state.activeTool = EditorTool.SELECT
            state.mapSelStart = 1 to 1
            state.mapSelEnd = 2 to 1
            if (horizontal) state.flipOrCaptureH() else state.flipOrCaptureV()
            state.setFloatingSelectionPosition(4, 4)
            assertTrue(state.commitFloatingSelection())
            val mask = if (horizontal) 0x40 else 0x80
            assertEquals((if (horizontal) bts xor 0x40 else bts) xor mask, state.readBts(4, 4))
            assertEquals(if (horizontal) 0x1C43 else 0x1442, state.readBlockWord(4, 4))
            assertEquals(bts, state.readBts(1, 1))
            state.undo()
            assertEquals(0, state.readBts(4, 4))
            state.redo()
            assertEquals((if (horizontal) bts xor 0x40 else bts) xor mask, state.readBts(4, 4))
        }
    }

    @Test
    fun `one tile eyedrop and copy preserve original slope before flipping`() {
        val state = newState()
        state.writeWord(1, 1, 0x1C42)
        state.writeBtsForTest(1, 1, 0x92)
        state.sampleTile(1, 1)
        assertEquals(0x1C42, state.brush!!.blockWordAt(0, 0))
        assertEquals(0x92, state.brush!!.btsAt(0, 0))
        state.mapSelStart = 1 to 1
        state.mapSelEnd = 1 to 1
        state.copyMapSelectionToBrush()
        assertEquals(0x92, state.brush!!.btsAt(0, 0))
        state.toggleHFlip()
        assertEquals(0xD2, state.brush!!.btsAt(0, 0))
        state.toggleHFlip()
        assertEquals(0x92, state.brush!!.btsAt(0, 0))
    }

    @Test
    fun `paste clips each edge without shifting the source and remains undoable`() {
        for ((x, y) in listOf(5 to 5, -1 to -1, 5 to 0, 0 to -1)) {
            val state = newState()
            val initial = state.workingLevelData!!.copyOf()
            state.setBrushForTest(TileBrush(
                tiles = listOf(listOf(10, 11), listOf(12, 13)),
                blockType = 1,
                btsOverrides = mapOf(0L to 0x12, 1L to 0x52, (1L shl 32) to 0x92, ((1L shl 32) or 1L) to 0xD2),
            ))
            assertTrue(state.beginFloatingSelectionFromBrushAt(x, y))
            assertEquals(FloatingMapSelection(x, y), state.floatingSelection)
            assertTrue(state.commitFloatingSelection())
            for (by in 0..5) for (bx in 0..5) {
                if (bx - x in 0..1 && by - y in 0..1) {
                    assertEquals(0x1000 or (10 + (by - y) * 2 + bx - x), state.readBlockWord(bx, by))
                } else {
                    assertEquals(0, state.readBlockWord(bx, by))
                }
            }
            assertEquals(1, state.undoStack.size)
            state.undo()
            assertArrayEquals(initial, state.workingLevelData)
            state.redo()
            assertTrue(state.undoStack.isNotEmpty())
        }
    }

    @Test
    fun `flipped partial paste in a new room survives project save and ROM rebuild`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val definition = editor.createNewRoom(NewRoomCreationRequest(
            "Selection fixture", false, area = 0, mapX = 0, mapY = 0, width = 1, height = 1,
            tileset = 0, includeEmbeddedLayer2 = false,
        ), parser)
        val workspace = editor.prepareWorkspaceParser(parser)
        editor.loadRoom(definition.previewRoomId, workspace, requireNotNull(workspace.readRoomHeader(definition.previewRoomId)))
        editor.setBrushForTest(TileBrush(
            listOf(listOf(0x42, 0x43)), blockType = 1,
            btsOverrides = mapOf(0L to 0x92, 1L to 0xD2), flipOverrides = mapOf(0L to 3, 1L to 2),
        ))
        editor.beginStroke()
        assertTrue(editor.paintAt(1, 1))
        assertTrue(editor.endStroke())
        val beforePaste = editor.workingLevelData!!.copyOf()
        editor.activeTool = EditorTool.SELECT
        editor.mapSelStart = 1 to 1
        editor.mapSelEnd = 2 to 1
        editor.flipOrCaptureH()
        editor.setFloatingSelectionPosition(15, 15)
        assertTrue(editor.commitFloatingSelection())
        assertEquals(0x1C43, editor.readBlockWord(15, 15))
        assertEquals(0x92, editor.readBts(15, 15))
        editor.undo()
        assertArrayEquals(beforePaste, editor.workingLevelData)
        editor.redo()
        val expected = editor.workingLevelData!!.copyOf()
        val format = SmEditProjectFormat
        val saved = format.decode(format.encode(editor.project.copy(romPath = "fixture.sfc")))
        val original = parser.copyRomData()
        val output = original.copyOf(RomConstants.EXPANDED_ROM_SIZE).also {
            it.fill(0xFF.toByte(), original.size)
        }
        val built = RomParser(output)
        val exported = ProjectRoomExporter(saved, built, output).exportRooms()
        val id = exported.newRoomIds.getValue(definition.id)
        val state = built.parseRoomStatesWithData(id).single()
        assertArrayEquals(expected, built.decompressLZ2(state.levelDataPtr))
    }

    @Test
    fun `flip and rotate selection transform floating preview without writing`() {
        val state = newState()
        state.writeWord(1, 1, 0x8001)
        state.writeWord(2, 1, 0x8002)
        state.writeWord(1, 2, 0x8003)
        state.writeWord(2, 2, 0x8004)
        state.activeTool = EditorTool.SELECT
        state.mapSelStart = 1 to 1
        state.mapSelEnd = 2 to 2

        state.flipOrCaptureH()
        state.rotateOrCapture()

        assertEquals(FloatingMapSelection(1, 1), state.floatingSelection)
        assertNull(state.mapSelStart)
        assertFalse(state.undoStack.isNotEmpty(), "Transforms should not create undo entries before placement")
        assertEquals(2, state.brush!!.rows)
        assertEquals(2, state.brush!!.cols)
        assertFalse(state.brush!!.hFlip, "Rotation should normalize lazy brush-level flips")
        assertFalse(state.brush!!.vFlip)
        assertTrue(state.brush!!.tileHFlip(0, 0))
        assertTrue(state.brush!!.tileVFlip(0, 0))
    }
}
