package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class KraidEncounterTest {
    private fun arena(parser: RomParser) = EditorState().apply {
        testMode = true
        loadRoom(0xA59F, parser, assertNotNull(parser.readRoomHeader(0xA59F)))
        switchRoomState(1, parser)
    }

    @Test
    fun `both original states match the room checks and native scripted tiles without adopting source`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = arena(parser)
        for (index in listOf(1, 0)) {
            editor.switchRoomState(index, parser)
            val before = editor.project.rooms.keys.toSet()
            val review = KraidEncounter.inspect(editor, parser)
            assertEquals(if (index == 1) "Fight" else "After defeat", review.state)
            assertEquals(emptyList(), review.issues)
            assertEquals(KraidEncounter.order, review.actors.map { it.id })
            assertEquals(((2..6) + (10..13)).map { IntOffset(it, 18) }.toSet(), review.rise.toSet())
            assertEquals((2..16).map { IntOffset(it, 18) } + (5..26).map { IntOffset(it, 27) }, review.cleared)
            assertTrue(review.differences.isEmpty() && review.missingTail.isEmpty())
            assertEquals(before, editor.project.rooms.keys)
            assertFalse(editor.dirty)
        }
    }

    @Test
    fun `guided placement rejects individual boss records and keeps Mini Kraid independent`() {
        val editor = EditorState().apply { testMode = true; initTestLevel(16, 16) }
        KraidEncounter.order.forEach { editor.addEnemy(it, 48, 64) }
        assertTrue(editor.workingEnemies.isEmpty())
        editor.addEnemy(0xE0FF, 48, 64)
        assertEquals(0xE0FF, editor.workingEnemies.single().id)
        assertFalse(KraidEncounter.isArena(editor))
    }

    @Test
    fun `collision restore keeps art flips and unrelated tiles and respects state changes and history`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = arena(parser)
        val original = editor.readBlockWord(2, 18)
        val bts = editor.readBts(2, 18)
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        editor.setBrushForTest(TileBrush.single(0x123, 0xD, 0x79).copy(hFlip = true, vFlip = true))
        editor.beginStroke()
        editor.paintAt(2, 18)
        editor.paintAt(0, 0)
        editor.endStroke()
        val before = editor.readBlockWord(2, 18)
        assertEquals(0xDD23, before)
        val stale = KraidEncounter.inspect(editor, parser)
        editor.setTileProperties(5, 27, 1, 0x22)
        editor.restoreKraidCollision(stale)
        assertEquals(before, editor.readBlockWord(2, 18))
        val plan = KraidEncounter.inspect(editor, parser)
        assertEquals(setOf(IntOffset(2, 18), IntOffset(5, 27)), assertNotNull(plan.guide(true)).changed)
        editor.switchRoomState(0, parser)
        editor.restoreKraidCollision(plan)
        editor.switchRoomState(1, parser)
        assertEquals(before, editor.readBlockWord(2, 18))
        editor.restoreKraidCollision(plan)
        assertEquals((original and 0xF000) or 0xD23, editor.readBlockWord(2, 18))
        assertEquals(bts, editor.readBts(2, 18))
        assertEquals(before, editor.readBlockWord(0, 0))
        assertTrue(KraidEncounter.inspect(editor, parser).differences.isEmpty())
        assertTrue(editor.undo())
        assertEquals(before, editor.readBlockWord(2, 18))
        assertEquals(0x22, editor.readBts(5, 27))
        assertTrue(editor.redo())
        assertTrue(KraidEncounter.inspect(editor, parser).differences.isEmpty())
    }

    @Test
    fun `unrecognized PLM code suppresses guide and repairs`() {
        val clean = TestRomHelper.requireRomParser()
        val parser = RomParser(clean.getRomData().copyOf().apply { this[clean.snesToPc(0xA7ACD7)] = 0 })
        val editor = arena(parser)
        editor.removeEnemy(editor.workingEnemies.last())
        val plan = KraidEncounter.inspect(editor, parser)
        assertTrue(plan.issues.any { "code" in it })
        assertTrue(plan.rise.isEmpty() && plan.cleared.isEmpty() && plan.missingTail.isEmpty())
    }

    @Test
    fun `living state flags conflicting FX and blocks automatic completion until resolved`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = arena(parser)
        editor.setFxChange(com.supermetroid.editor.data.FxChange(fxType = 0x0A))
        editor.removeEnemy(editor.workingEnemies.last())
        val plan = KraidEncounter.inspect(editor, parser)
        assertTrue(plan.issues.any { "Rain" in it }, plan.issues.toString())
        assertTrue(plan.missingTail.isEmpty())
        editor.switchRoomState(0, parser)
        assertTrue(KraidEncounter.inspect(editor, parser).issues.none { "Rain" in it })
        editor.switchRoomState(1, parser)
        editor.setFxChange(com.supermetroid.editor.data.FxChange(fxType = 0))
        assertEquals(1, KraidEncounter.inspect(editor, parser).missingTail.size)
    }

    @Test
    fun `first review uses the loaded ROM without creating a room or edit history`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            loadRoom(0xA59F, parser, assertNotNull(parser.readRoomHeader(0xA59F)))
        }
        val previous = editor.project.rooms.toMap()
        val version = editor.editVersion
        val plan = KraidEncounter.inspect(editor, parser)
        assertTrue(plan.issues.isEmpty(), plan.issues.toString())
        assertEquals(previous, editor.project.rooms)
        assertEquals(version, editor.editVersion)
        assertFalse(editor.undo())
    }

    @Test
    fun `a custom population prefix or changed door cannot be repaired by appending`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = arena(parser)
        editor.removeEnemy(editor.workingEnemies.last())
        val body = editor.workingEnemies.first()
        editor.updateEnemy(body, body.copy(extra2 = 0xABCD))
        assertTrue(KraidEncounter.inspect(editor, parser).missingTail.isEmpty())
        assertTrue(editor.undo())
        val left = editor.workingPlms.single { it.id == 0xC848 }
        editor.removePlm(left.x, left.y, left.id)
        val review = KraidEncounter.inspect(editor, parser)
        assertTrue(review.issues.any { "(2, 23)" in it }, review.issues.toString())
        assertTrue(review.missingTail.isEmpty())
    }

    @Test
    fun `only a matching prefix can be completed and stale plans do nothing`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = arena(parser)
        val original = editor.workingEnemies.toList()
        editor.removeEnemy(original.last())
        editor.removeEnemy(original[6])
        val plan = KraidEncounter.inspect(editor, parser)
        assertEquals(original.takeLast(2), plan.missingTail, plan.issues.toString())
        editor.restoreKraidParts(plan)
        assertEquals(original, editor.workingEnemies)
        assertTrue(editor.undo())
        assertEquals(original.take(6), editor.workingEnemies)
        assertTrue(editor.redo())
        assertEquals(original, editor.workingEnemies)
        editor.removeEnemy(original[2])
        assertTrue(KraidEncounter.inspect(editor, parser).missingTail.isEmpty())
        editor.restoreKraidParts(plan)
        assertEquals(original - original[2], editor.workingEnemies)
    }
}
