package com.supermetroid.editor.rom

import com.supermetroid.editor.data.LibraryBackgroundEdits
import com.supermetroid.editor.data.SmEditProject
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class LibraryBackgroundEditingTest {
    @Test
    fun `a saved tilemap exports private screen transfers after the original background commands`() {
        val parser = TestRomHelper.requireRomParser()
        val roomId = 0x92B3
        val nativeStates = parser.parseRoomStatesWithData(roomId)
        val pointer = nativeStates.first().bgDataPtr
        assertEquals(listOf(pointer, pointer), nativeStates.map { it.bgDataPtr })
        val source = requireNotNull(parser.readEditableLibraryBackground(pointer))
        val map = source.tilemap
        val changes = listOf(0, 31, 32, map.words.lastIndex).distinct().associateWith { map.words[it] xor 0x4600 }
        val project = SmEditProject(romPath = "")
        val state = project.getOrCreateRoom(roomId).apply { ensureStateManifest(parser) }.states.first()
        val edit = LibraryBackgroundEdits(pointer, map.widthTiles, map.heightTiles, changes)
        state.libraryBackgroundEdits = edit
        val saved = Json.decodeFromString<SmEditProject>(Json.encodeToString(project))

        val image = parser.copyRomData()
        ProjectRoomExporter(saved, parser, image).exportRooms()
        val exported = RomParser(image)
        val states = exported.parseRoomStatesWithData(roomId)
        val clonePointer = states.first().bgDataPtr
        assertNotEquals(pointer, clonePointer)
        assertEquals(pointer, states.last().bgDataPtr)
        val originalProgram = requireNotNull(parser.parseLibraryBackground(pointer))
        val cloneProgram = requireNotNull(exported.parseLibraryBackground(clonePointer))
        assertEquals(
            originalProgram.commands.dropLast(1),
            cloneProgram.commands.take(originalProgram.commands.size - 1),
        )
        assertContentEquals(map.words, requireNotNull(exported.readBgTilemapLayout(pointer)).words)
        assertContentEquals(requireNotNull(source.applyEdits(edit)).words, requireNotNull(exported.readBgTilemapLayout(clonePointer)).words)
    }

    @Test
    fun `door-dependent and runtime-source tilemaps do not offer a static editor`() {
        val parser = TestRomHelper.requireRomParser()
        assertNull(parser.readEditableLibraryBackground(0xB76A))
        assertNull(parser.readEditableLibraryBackground(0xB84D))
    }
}
