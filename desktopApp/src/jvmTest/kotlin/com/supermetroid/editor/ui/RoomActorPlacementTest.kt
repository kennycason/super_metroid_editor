package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.EnemyGraphicsSlots
import com.supermetroid.editor.rom.EnemySpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomActorPlacementTest {
    private fun fresh(id: Int) = newEnemyPlacement(id, 104, 120, 256)

    @Test
    fun `mechanism and animal presets reproduce native room records and complete groups`() {
        val parser = TestRomHelper.requireRomParser()
        val examples = mapOf(
            0xD4FF to 0x9BC8, 0xD53F to 0xA2CE, 0xD5BF to 0xDE4D, 0xD5FF to 0xADAD,
            0xD73F to 0x9938, 0xE1FF to 0x91F8, 0xE23F to 0xDF8D, 0xE27F to 0xDD58,
            0xE5BF to 0x9AD9, 0xE5FF to 0x9CB3, 0xF2D3 to 0x9804, 0xF313 to 0x9804,
            0xED7F to 0xDCB1, 0xEDFF to 0xDCB1, 0xEE3F to 0xDCB1, 0xEE7F to 0xDCB1,
            0xED3F to 0xDC65, 0xF07F to 0xD8C5, 0xD07F to 0x91F8, 0xF0BF to 0xCEFB,
            0xF0FF to 0xC98E, 0xEFFF to 0xA66A,
        )
        // The horizontal shutter and alternate corpse header have no native population.
        assertEquals(examples.keys + setOf(0xD57F, 0xEDBF), ShutterPlacement.profiles.keys + RoomActor.byId.keys)
        for ((id, room) in examples) {
            val rows = parser.parseRoomStatesWithData(room).flatMap { state ->
                enemyPlacementRows(parser.parseEnemyPopulation(state.enemySetPtr)).toList()
            }
            val row = assertNotNull(rows.firstOrNull { row ->
                row.enemy.id == id && row.enemy == fresh(id).copy(x = row.enemy.x, y = row.enemy.y)
            }, RomParser.enemyName(id))
            assertEquals(EnemyFormation.forSpecies(id), row.formation)
            RoomActor.byId[id]?.nativePosition(row.enemy)?.let { assertEquals(IntOffset(row.enemy.x, row.enemy.y), it) }
        }
        val acid = newEnemyPlacement(0xF0FF, 44, 154, 256, 0xB1E5)
        assertEquals(2, acid.extra3)
        assertTrue(acid in parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xB1E5)).enemySetPtr))
    }

    @Test
    fun `all new choices have nonblank previews including grouped ship and Shaktool`() {
        val parser = TestRomHelper.requireRomParser()
        EnemySpriteCache.setRomParser(parser)
        try {
            for (id in ShutterPlacement.profiles.keys + RoomActor.byId.keys) {
                val actor = RoomActor.byId[id]
                val options = actor?.options?.keys.orEmpty().ifEmpty { setOf(0) }
                for (option in options) {
                    val e = if (actor != null && actor.options.isNotEmpty()) actor.select(fresh(id), option) else fresh(id)
                    val label = "${RomParser.enemyName(id)} $option"
                    val sprite = assertNotNull(EnemySpriteCache.getPreview(e, formation = EnemyFormation.forSpecies(id)), label)
                    val image = sprite.image
                    assertTrue(image.getRGB(0, 0, image.width, image.height, null, 0, image.width).any { it ushr 24 != 0 }, label)
                    assertNotNull(enemyMovementSummary(e, parser), label)
                    if (id == 0xD07F) assertTrue(image.width >= 160)
                    if (id == 0xF07F) assertTrue(image.width >= 48 && image.height >= 36)
                }
            }
            val links = assertNotNull(EnemySpritemap(parser).shaktoolPieces())
            assertEquals(listOf(0, -3, -10, -21, -32, -38, -41), links.map { it.offsetX })
            assertEquals(listOf(0, -12, -22, -27, -22, -12, 0), links.map { it.offsetY })
            val escape = fresh(0xF2D3).copy(extra2 = 2)
            assertEquals(160 to 200, roomEnemyDisplayPosition(escape, 256, 256, EnemySpriteCache.getPreview(escape)))
            assertEquals(104 to 120, roomEnemyDisplayPosition(escape, 128, 128, null))
        } finally {
            EnemySpriteCache.setRomParser(null)
        }
    }

    @Test
    fun `guides read ROM trigger distances and fixed barrier stages without moving the source`() {
        val parser = TestRomHelper.requireRomParser()
        val bird = fresh(0xE5FF)
        val etecoon = fresh(0xE5BF)
        val door = fresh(0xE23F)
        assertEquals(EnemyTriggerArea(IntRect(9, 57, 200, 184)), RoomActor.DACHORA.guide(bird, parser, 256))
        assertEquals(EnemyTriggerArea(IntRect(0, -7, 256, 248)), RoomActor.ETECOON.guide(etecoon, parser, 256))
        assertEquals(EnemyTriggerArea(IntRect(57, 73, 152, 168)), RoomActor.CERES_DOOR.guide(door, parser, 256))
        assertNull(RoomActor.CERES_DOOR.guide(door.copy(extra2 = 2), parser, 256))
        val bytes = parser.getRomData().copyOf()
        bytes[parser.snesToPc(0xA7F4C9)] = 24
        bytes[parser.snesToPc(0xA7E9BA)] = 0
        assertEquals(EnemyTriggerArea(IntRect(81, 57, 128, 184)), RoomActor.DACHORA.guide(bird, RomParser(bytes), 256))
        assertNull(RoomActor.ETECOON.guide(etecoon, RomParser(bytes), 256))
        assertEquals(IntOffset(488, 184), RoomActor.SIDEHOPPER.forcedStart(fresh(0xED7F).copy(extra2 = 0), parser))
        assertNull(RoomActor.SIDEHOPPER.forcedStart(fresh(0xED7F), parser))
        val barriers = assertNotNull(ZebetiteSites.read(parser)).sites
        assertEquals(listOf(824, 632, 632, 440, 248, 248), barriers.map { it.center.x })
        assertEquals(listOf(111, 71, 151, 111, 71, 151), barriers.map { it.center.y })
        assertEquals(listOf(48, 16, 16, 48, 16, 16), barriers.map { it.height })
    }

    @Test
    fun `choices own only native bits and retain custom words and arrival heights`() {
        val custom = fresh(0xE5BF).copy(initParam = 0x1234, extra1 = 0x8421, extra2 = 0xBEEF, extra3 = 0xFE03)
        assertEquals(custom.copy(extra3 = 0xFE02), RoomActor.ETECOON.select(custom, 2))
        assertEquals(custom.copy(extra2 = 0x3EEF), RoomActor.SHAKTOOL.select(custom, 0))
        assertEquals(custom.copy(extra2 = 3), RoomActor.CERES_DOOR.select(custom, 3))
        assertEquals(3, RoomActor.CERES_DOOR.select(fresh(0xE23F), 3).initParam)
        val lift = fresh(0xD73F)
        val up = RoomActor.ELEVATOR.select(lift, 1)
        assertEquals(lift.copy(extra2 = 1, extra3 = 24), up)
        assertEquals(lift, RoomActor.ELEVATOR.select(up, 0))
        assertEquals(576, RoomActor.ELEVATOR.select(lift.copy(extra3 = 576), 1).extra3)
        val shutter = fresh(0xD53F).copy(initParam = 0x0137, extra1 = 0xFF10, extra2 = 0xAB04, extra3 = 987)
        assertEquals(shutter.copy(extra2 = 0xAB01), ShutterPlacement.withTrigger(shutter, 1))
        assertEquals(shutter.copy(initParam = 0x0108), ShutterPlacement.withSpeed(shutter, 8))
        assertEquals(shutter.copy(initParam = 0x0037), ShutterPlacement.withDirection(shutter, 0))
        assertNull(ShutterPlacement.guide(shutter.copy(extra2 = 0xAB01, extra3 = 0), 256))
        assertEquals(EnemyTravelArrow(IntOffset(104, 120), IntOffset(40, 120)), ShutterPlacement.guide(fresh(0xD57F), 256))
    }

    @Test
    fun `linked actors reserve all slots and custom records survive without being regrouped`() {
        fun editor() = EditorState().apply { testMode = true; initTestLevel(16, 16) }
        val partial = EnemyGraphicsSlots(listOf(1, 2, 3), emptySet(), emptyList()) { true }
        val loaded = EnemyGraphicsSlots(listOf(1, 2, 0xD07F), emptySet(), emptyList()) { true }
        assertNotNull(editor().enemyPlacementProblem(0xD07F, partial))
        assertNull(editor().enemyPlacementProblem(0xD07F, loaded))
        assertNotNull(editor().enemyPlacementProblem(0xD0BF))
        for (group in listOf(EnemyFormation.DACHORA, EnemyFormation.SHAKTOOL, EnemyFormation.SHIP)) {
            val entries = group.members(fresh(group.id))
            val custom = entries.dropLast(1) + entries.last().copy(extra1 = 0x1000)
            assertTrue(enemyPlacementRows(custom).all { it.individualActorPart })
            assertTrue(enemyPlacementRows(entries.dropLast(1)).all { it.individualActorPart })
            val editor = editor()
            editor.addEnemy(group.id, 104, 120)
            assertEquals(entries, editor.workingEnemies)
            val row = enemyPlacementRows(entries).single()
            assertFalse(row.individualActorPart)
            editor.editEnemyPlacement(row, row.enemy.copy(x = 112))
            assertEquals(entries.map { it.copy(x = 112) }, editor.workingEnemies)
            assertTrue(editor.undo())
            assertEquals(entries, editor.workingEnemies)
            editor.editEnemyPlacement(row, null)
            assertTrue(editor.workingEnemies.isEmpty())
            val crowded = editor()
            repeat(33 - group.size) { crowded.addEnemy(0xD47F, 8, 8) }
            val before = crowded.workingEnemies.toList()
            crowded.addEnemy(group.id, 104, 120)
            assertEquals(before, crowded.workingEnemies)
            assertNotNull(crowded.enemyPlacementProblem(0xED3F))
        }
    }

    @Test
    fun `placement inventory counts individual catalog headers`() {
        val guided = RomParser.ENEMY_CATALOG.filter { enemyPlacementProfile(it.first) != null }
        assertEquals(114, guided.size, "Remaining: ${RomParser.ENEMY_CATALOG - guided.toSet()}")
    }
}
