package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.TestRomHelper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class VanillaTileDefaultsTest {
    @Test fun `bundled defaults exactly match extraction from every vanilla room state`() {
        val bundled = javaClass.getResourceAsStream("/vanilla_tile_defaults.tsv")!!.bufferedReader().use { it.readText() }
        val entries = VanillaTileDefaults.decode(bundled)
        assertEquals(entries, VanillaTileDefaults.extract(TestRomHelper.requireRomParser()))
        assertEquals(5460, entries.size)
        assertEquals(29, entries.map { it.tileset }.distinct().size)
        assertEquals(entries.size, entries.map { it.tileset to it.metatile }.distinct().size)
        assertTrue(entries.none { it.properties.blockType == 5 || it.properties.blockType == 13 })
    }

    @Test fun `single tile painting uses vanilla slope BTS and mirrors its collision with the artwork`() {
        val editor = EditorState().apply {
            testMode = true
            initTestLevel(4, 4)
            setRoomTileGraphicsForTest(null, tilesetId = 9)
        }
        assertEquals(TileDefault(1, 0x52), editor.getEffectiveTileDefault(9, 0x124))
        for (flips in 0..3) {
            editor.selectMetatile(0x124)
            if (flips and 1 != 0) editor.toggleHFlip()
            if (flips and 2 != 0) editor.toggleVFlip()
            editor.beginStroke()
            assertTrue(editor.paintAt(1, 1))
            editor.endStroke()
            assertEquals(1, editor.readBlockWord(1, 1) ushr 12)
            assertEquals(flips, (editor.readBlockWord(1, 1) ushr 10) and 3)
            assertEquals(0x52 xor (flips shl 6), editor.readBts(1, 1))
            assertTrue(editor.undo(), editor.statusMessage)
            assertEquals(0, editor.readBts(1, 1))
        }
    }

    @Test fun `tileset rectangle and explicit project defaults retain independent slope shapes`() {
        val editor = EditorState().apply {
            testMode = true
            initTestLevel(4, 4)
            setRoomTileGraphicsForTest(null, tilesetId = 9)
        }
        editor.beginTilesetDrag(4, 9)
        editor.updateTilesetDrag(5, 9)
        editor.endTilesetDrag(32)
        val brush = assertNotNull(editor.brush)
        assertEquals(listOf(0x124, 0x125), brush.tiles.single())
        assertEquals(0x52, brush.btsAt(0, 0))
        assertEquals(0x92, brush.btsAt(0, 1))

        editor.setTileDefault(9, 0x124, 8, 0)
        editor.selectMetatile(0x124)
        assertEquals(8, assertNotNull(editor.brush).blockType)
        editor.clearTileDefault(9, 0x124)
        editor.selectMetatile(0x124)
        assertEquals(0x52, assertNotNull(editor.brush).btsAt(0, 0))
    }

    @Test fun `reference defaults distinguish tilesets and palette aliases while learning new tiles with BTS`() {
        val editor = EditorState().apply {
            testMode = true
            initTestLevel(4, 4)
        }
        assertEquals(TileDefault(9), editor.getEffectiveTileDefault(0, 0x340))
        assertEquals(TileDefault(0), editor.getEffectiveTileDefault(6, 0x340))
        assertEquals(editor.getEffectiveTileDefault(9, 0x124), editor.getEffectiveTileDefault(10, 0x124))

        val custom = (0..1023).first { VanillaTileDefaults.get(0, it) == null && VanillaTileDefaults.get(9, it) == null && TilesetDefaults.get(it) == null }
        editor.workingLevelData!![2] = custom.toByte()
        editor.workingLevelData!![3] = ((custom ushr 8) or 0x80).toByte()
        editor.setTileProperties(0, 0, 1, 0x92)
        assertEquals(TileDefault(1, 0x92), editor.getEffectiveTileDefault(0, custom))
        assertEquals(TileDefault(0), editor.getEffectiveTileDefault(9, custom))
        assertEquals(TileDefault(1, 0x52), editor.getEffectiveTileDefault(9, 0x124))
    }
}
