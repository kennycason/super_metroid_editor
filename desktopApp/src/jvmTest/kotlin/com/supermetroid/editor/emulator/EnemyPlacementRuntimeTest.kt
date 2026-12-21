package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.libretro.LibretroConstants
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SourceEnemyPopulation
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.ui.ChootGlide
import com.supermetroid.editor.ui.MultiviolaFlight
import com.supermetroid.editor.ui.HibashiPillar
import com.supermetroid.editor.ui.KihunterPlacement
import com.supermetroid.editor.ui.FirefleaFlight
import com.supermetroid.editor.ui.SqueeptLeap
import com.supermetroid.editor.ui.AlcoonBurrow
import com.supermetroid.editor.ui.EvirFlight
import com.supermetroid.editor.ui.NinjaPirateArena
import com.supermetroid.editor.ui.PuuRise
import com.supermetroid.editor.ui.EyeWatcher
import com.supermetroid.editor.ui.KzanMotion
import com.supermetroid.editor.ui.PuromiArc
import com.supermetroid.editor.ui.BangChase
import com.supermetroid.editor.ui.TurtleFamily
import com.supermetroid.editor.ui.KraidEncounter
import com.supermetroid.editor.ui.RoomActor
import com.supermetroid.editor.ui.enemyPlacementRows
import com.supermetroid.editor.ui.newEnemyPlacement
import com.supermetroid.editor.ui.dragonFireballOffset
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.EnemyPlacementFlag
import com.supermetroid.editor.ui.PiratePatrol
import com.supermetroid.editor.ui.PlacementOrientation
import com.supermetroid.editor.ui.PlacementSpeed
import com.supermetroid.editor.ui.ProjectFileService
import com.supermetroid.editor.ui.SkulteraPath
import com.supermetroid.editor.ui.ViolaPath
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir

class EnemyPlacementRuntimeTest {
    @TempDir lateinit var directory: File

    @Test
    fun `growing shutters extend once in both directions inside their trigger and after a delay`() {
        var frame = 0
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 260, observeFrame = { core ->
            core.holdSamusAt(if (frame++ < 100) 192 else 193, 32)
        }) {
            addEnemy(0xD4FF, 272, 96)
            updateEnemy(workingEnemies.last(), workingEnemies.last().copy(extra2 = 80))
            addEnemy(0xD4FF, 352, 192)
            updateEnemy(workingEnemies.last(), workingEnemies.last().copy(initParam = 0, extra1 = 1, extra2 = 32))
        }
        assertTrue(traces[0].take(100).all { it.y == 96 })
        assertEquals(136, traces[0].last().y)
        assertEquals(152, traces[1].last().y)
    }

    @Test
    fun `vertical horizontal and destructible shutters and Kamer honor their endpoints and holds`() {
        for (ids in listOf(listOf(0xD53F, 0xD57F), listOf(0xD5BF, 0xD5FF))) {
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 340, observeFrame = { it.holdSamusAt(64, 32) }) {
                for ((index, id) in ids.withIndex()) {
                    addEnemy(id, 144 + 160 * index, 144)
                    val entry = workingEnemies.last()
                    updateEnemy(entry, entry.copy(initParam = 16 or (index shl 8), extra1 = if (index == 0) 0xFFFF else 0x0101,
                        extra2 = 0x4002))
                }
                assertEquals(2, workingEnemies.size, statusMessage)
            }
            assertTrue(traces[0].takeLast(150).all { it == Position(144, 80) })
            val travel = traces[1].map { if (ids.last() == 0xD57F) it.x - 304 else it.y - 144 }
            assertEquals(0, travel.min())
            assertEquals(64, travel.max())
            assertTrue(travel.zipWithNext().count { (a, b) -> a == 64 && b == 63 } >= 2)
        }
    }

    @Test
    fun `Shaktool links the six following slots and keeps its neighboring actor separate`() {
        for (curl in listOf(0, 0x8000)) {
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 90, observeFrame = { core ->
                core.holdSamusAt(32, 32)
            }) {
                addEnemy(0xF07F, 200, 144)
                val row = enemyPlacementRows(workingEnemies).single()
                editEnemyPlacement(row, row.enemy.copy(extra2 = curl))
                addEnemy(0xD53F, 320, 128)
                assertEquals(8, workingEnemies.size, statusMessage)
            }
            for (i in 1..6) {
                assertTrue(traces[i].zip(traces[i - 1]).all { (a, b) ->
                    (a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) in 90..200
                }, "Detached link $i for curl $curl")
            }
            assertTrue(traces[3].distinct().size > 4, "The head must move")
            assertTrue(traces.last().all { it == Position(320, 128) })
        }
    }

    @Test
    fun `Etecoon delay counts down while Dachora starts with four hidden echoes`() {
        val delays = mutableListOf<Int>()
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 90, observeFrame = { core ->
            core.holdSamusAt(64, 32)
            delays += core.word(0x0FB6 + 5 * 0x40)
            for (i in 1..4) {
                assertEquals(0x0100, core.word(0x0F86 + i * 0x40) and 0x0100)
            }
        }) {
            addEnemy(0xE5FF, 304, 120)
            addEnemy(0xE5BF, 200, 128)
            val animal = workingEnemies.last()
            updateEnemy(animal, animal.copy(extra3 = 0xF002))
            assertEquals(6, workingEnemies.size, statusMessage)
        }
        assertTrue(delays.first() > delays.last() && delays.all { it and 255 == 2 }, delays.toString())
        assertTrue(delays.zipWithNext().all { (a, b) -> a - b == 256 || a == 2 && b == 2 })
        assertTrue(traces.first().all { it.x == 304 })
    }

    @Test
    fun `Ceres steam cycles through the selected directional maps and hidden frames`() {
        val maps = List(4) { mutableSetOf<Int>() }
        val visible = List(4) { mutableListOf<Boolean>() }
        recordRoom(0x95FF, 0x948C, 1, 0, 200, observeFrame = { core ->
            core.holdSamusAt(64, 32)
            maps.forEachIndexed { i, values ->
                values += core.word(0x0F8E + i * 0x40)
                visible[i] += core.word(0x0F86 + i * 0x40) and 0x0500 == 0
            }
        }) {
            for (i in 0..3) {
                addEnemy(0xE1FF, 96 + i * 32, 128)
                val entry = workingEnemies.last()
                updateEnemy(entry, entry.copy(extra2 = i, properties = entry.properties or 0x800))
            }
        }
        for ((i, pose) in listOf(0xF160, 0xF1A6, 0xF1EC, 0xF232).withIndex()) {
            assertTrue(pose in maps[i] && maps[i].size == 7, "Direction $i used ${maps[i].map { it.toString(16) }}")
            assertTrue(visible[i].windowed(64).any { it.none { shown -> shown } })
            assertTrue(visible[i].windowed(21).any { it.all { shown -> shown } })
        }
    }

    @Test
    fun `Tourian corpse poses use the selected maps and the living Sidehopper uses the scripted start`() {
        val maps = mutableMapOf<Int, Int>()
        val poses = listOf(RoomActor.ZOOMER to 4, RoomActor.RIPPER to 2, RoomActor.SKREE to 2)
        val traces = recordRoom(0xDCB1, 0xDC65, 1, 0, 8, observeFrame = { core ->
            for (i in 0..10) maps[i] = core.word(0x0F8E + i * 0x40)
        }) {
            for ((kind, pose) in poses) {
                val e = workingEnemies.first { it.id == kind.id }
                updateEnemy(e, kind.select(e.copy(properties = e.properties or 0x0800), pose))
            }
        }
        assertEquals(Position(488, 184), traces[1].first())
        assertEquals(0xED91, maps[3])
        assertEquals(0xEDA9, maps[6])
        assertEquals(0xEDCB, maps[8])
    }

    @Test
    fun `Ceres door switches its closed facing when the role changes`() {
        val poses = mutableSetOf<Int>()
        recordRoom(0xDF8D, 0xDF45, 0, 0, 120, stateIndex = 1, observeFrame = { core ->
            core.holdSamusAt(144, 128)
            poses += core.word(0x0F8E)
        }) {
            val door = workingEnemies.first()
            assertEquals(0xE23F, door.id)
            updateEnemy(door, RoomActor.CERES_DOOR.select(door, 1))
        }
        assertTrue(0xF95F in poses, "Closed door poses ${poses.map { it.toString(16) }}")
    }

    @Test
    fun `restored Kraid parts survive a build and the boss rises from below the arena`() {
        val parser = TestRomHelper.requireRomParser()
        var frame = 0
        var expected = emptySet<Int>()
        var before = emptyList<Int>()
        var after = emptyList<Int>()
        val positions = recordRoom(0xA59F, 0xA56B, 1, 0, 1600, stateIndex = 1, observeFrame = { core ->
            fun ceiling() = List(32) { x -> core.word(0x10002 + (18 * 32 + x) * 2) }
            core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
            when (++frame) {
                900 -> {
                    before = ceiling()
                    // Drive the native second phase by lowering HP below 7/8 after the intro.
                    core.writeWram(0x0F8C, byteArrayOf(0xEE.toByte(), 2))
                }
                1600 -> after = ceiling()
            }
        }) {
            val original = workingEnemies.toList()
            original.asReversed().forEach { removeEnemy(it) }
            val review = KraidEncounter.inspect(this, parser)
            expected = review.rise.mapTo(mutableSetOf()) { it.x }
            assertEquals(original, review.missingTail, review.issues.toString())
            restoreKraidParts(review)
            assertEquals(original, workingEnemies)
        }
        val body = positions.first()
        assertEquals(Position(176, 592), body.first())
        assertTrue(body.take(900).any { it.y in 450..462 })
        assertTrue(body.any { it.y in 294..296 }, "Kraid reached Y ${body.minOf { it.y }}")
        assertEquals(expected, before.indices.filter { before[it] != after[it] }.toSet())
    }

    @Test
    fun `Kraid defeated entry clears both strips at the tile guide coordinates`() {
        val parser = TestRomHelper.requireRomParser()
        var blocks = emptyList<Int>()
        var observed = emptyList<Int>()
        recordRoom(0xA59F, 0xA56B, 1, 0, 120, stateIndex = 0,
            beforeEntry = { core -> core.writeWram(0xD829, byteArrayOf(1)) },
            deletedOnEntry = (1..5).toSet(),
            observeFrame = { core -> observed = blocks.map { core.word(0x10002 + 2 * it) } }) {
            val review = KraidEncounter.inspect(this, parser)
            blocks = review.cleared.map { it.y * 32 + it.x }
        }
        val expected = listOf(0x13C) + List(14) { if (it % 2 == 0) 0x131 else 0x130 } +
            List(22) { if (it % 2 == 0) 0x111 else 0x110 }
        assertEquals(expected, observed)
    }

    private data class Position(val x: Int, val y: Int)

    @Test
    fun `Turtle family links four babies wakes from a real shot and carries Samus past its native ride threshold`() {
        var frame = 0
        var woke = false
        var boarded = false
        var reachedPeak = false
        var fellAfterPeak = false
        var rideY = 65535
        val phases = mutableSetOf<Int>()
        val traces = recordRoom(0xD055, 0xD017, 1, 1, 1600, beforeEntry = { core ->
            core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3)); core.writeWram(0x09C4, byteArrayOf(0xE7.toByte(), 3))
        }, observeFrame = { core ->
            core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
            val function = core.word(0x0FA8)
            phases += function
            val x = core.word(0x0F7A); val y = core.word(0x0F7E)
            repeat(4) { child ->
                val slot = (child + 1) * 0x40
                assertEquals(0, core.word(0x0FAA + slot))
                assertEquals(core.word(0x0F96), core.word(0x0F96 + slot))
                assertEquals(core.word(0x0F98), core.word(0x0F98 + slot))
            }
            if (frame < 120) {
                assertEquals(1, core.word(0x0FB2)); assertEquals(Position(472, 973), Position(x, y))
                core.holdSamusAt(320, 800); core.shootRight(false)
            } else if (core.word(0x0FB2) != 0) {
                core.holdSamusAt(core.word(0x0F7A + 0x40) - 64, core.word(0x0F7E + 0x40) + 8)
                core.shootRight(frame % 20 == 0)
                core.writeWram(0x0911, byteArrayOf(0, 1))
            } else {
                woke = true
                core.shootRight(false)
                if (!reachedPeak && function in setOf(0x8FEB, 0x9083, 0x90CC)) {
                    boarded = true
                    core.holdSamusAt(x, y - core.word(0x0F84) - core.word(0x0B00))
                } else core.holdSamusAt((x - 100).coerceAtLeast(32), y - 80)
            }
            if (function == 0x90CC) { reachedPeak = true; rideY = minOf(rideY, y) }
            if (reachedPeak && function == 0x90E1) fellAfterPeak = true
            frame++
        }) {
            workingEnemies.toList().forEach(::removeEnemy)
            addEnemy(TurtleFamily.MOTHER, 472, 973)
            addEnemy(0xD47F, 128, 800, initParam = 0, properties = 0x2000)
            assertEquals(6, workingEnemies.size, statusMessage)
        }
        assertTrue(woke && boarded && reachedPeak && fellAfterPeak, "Observed mother phases: ${phases.map { it.toString(16) }}")
        assertTrue(rideY in 481..487, "Native ride rises strictly past Y 488 in 7 px steps: $rideY")
        assertTrue(traces[1].map { it.x }.distinct().size > 4)
        assertTrue(traces[5].all { it == Position(128, 800) })
    }

    @Test
    fun `Turtle babies follow configured starting crawl directions and stop and spin under real standing contact`() {
        var frame = 0
        val phases = mutableSetOf<Int>()
        var stillX = -1
        var stood = false
        var spun = false
        val traces = recordRoom(0xD055, 0xD017, 1, 1, 700, observeFrame = { core ->
            val slot = 0x40
            val x = core.word(0x0F7A + slot); val y = core.word(0x0F7E + slot)
            val function = core.word(0x0FA8 + slot)
            phases += function
            if (function == 0x916E) { stood = true; if (stillX < 0) stillX = x }
            if (function == 0x91F8 || function == 0x9239) spun = true
            if (frame in 80..179 || frame in 200..219) core.holdSamusAt(x, y - core.word(0x0F84 + slot) - core.word(0x0B00))
            else core.holdSamusAt(320, 800)
            frame++
        }) {
            workingEnemies.toList().forEach(::removeEnemy)
            addEnemy(TurtleFamily.MOTHER, 472, 973)
            val row = enemyPlacementsNear(472, 973).single()
            val babies = requireNotNull(row.babies).mapIndexed { i, it -> if (i == 0) it.copy(x = 392, extra2 = 1) else it }
            editEnemyPlacement(row, row.enemy, babies = babies)
            assertEquals(5, workingEnemies.size, statusMessage)
        }
        assertTrue(traces[1][30].x > 392, "Right-facing baby must take its first crawl steps right")
        assertTrue(stood && spun, "Baby phases: ${phases.map { it.toString(16) }}; standing X $stillX")
    }

    @Test
    fun `Bang stationary triple absorbs real shots grows and releases the equipped charged beam without touching the next actor`() {
        for (beam in listOf(0, 1)) {
            var frame = 0
            var sawDischarge = false
            var finalIds = emptyList<Int>()
            var maxStoredDamage = 0
            val growth = mutableSetOf<Int>()
            val dischargedTypes = mutableSetOf<Int>()
            val dischargedDirections = mutableSetOf<Int>()
            var finalEnergy = 0
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 1200, beforeEntry = { core ->
                core.writeWram(0x09A6, byteArrayOf(beam.toByte(), 0))
                core.writeWram(0x09A8, byteArrayOf(beam.toByte(), 0))
                core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
                core.writeWram(0x09C4, byteArrayOf(0xE7.toByte(), 3))
            }, observeFrame = { core ->
                core.holdSamusAt(80, 128)
                val alive = core.word(0x0F78 + 0x40) == BangChase.SPECIES
                if (alive) {
                    assertEquals(0xBCC1, core.word(0x0FB2 + 0x40))
                    growth += core.word(0x8040)
                    maxStoredDamage = maxOf(maxStoredDamage, core.word(0x0FB0 + 0x40))
                    for (part in listOf(0, 0x80)) {
                        assertEquals(176, core.word(0x0F7A + part))
                        assertEquals(120, core.word(0x0F7E + part))
                    }
                }
                for (slot in 0 until 5) {
                    val type = core.word(0x0C18 + slot * 2)
                    if ((type and 0x1F) == (0x10 or beam) && core.word(0x0C2C + slot * 2) > 0) {
                        sawDischarge = true
                        dischargedTypes += type
                        dischargedDirections += core.word(0x0C04 + slot * 2) and 15
                    }
                }
                finalIds = (0..3).map { core.word(0x0F78 + it * 0x40) }
                finalEnergy = core.word(0x09C2)
                core.shootRight(alive && frame++ % 150 == 60)
            }) {
                for (row in 2..15) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, 0, 0)
                addEnemy(BangChase.SPECIES, 176, 120)
                addEnemy(0xD47F, 400, 32, initParam = 0, properties = 0x2000)
                assertEquals(4, workingEnemies.size, statusMessage)
            }
            assertTrue(growth.containsAll(setOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9)), "Growth stages: $growth")
            assertTrue(maxStoredDamage > 0)
            assertTrue(sawDischarge, "Bang must release the equipped charged beam ($beam), types $dischargedTypes")
            assertEquals(setOf(7), dischargedDirections)
            assertEquals(999 - maxStoredDamage, finalEnergy, "The discharged beam must return the absorbed damage to Samus")
            assertEquals(listOf(0, 0, 0, 0xD47F), finalIds)
            assertTrue(traces[3].all { it == Position(400, 32) })
        }
    }

    @Test
    fun `Bang chase settings load the native speed targets and acceleration cadence while keeping its visual parts together`() {
        val maxima = mutableListOf<Int>()
        for ((speed, response) in listOf(0 to 0, 7 to 0, 7 to 12)) {
            var maxSpeed = 0
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 90, beforeEntry = { core ->
                core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
                core.writeWram(0x09C4, byteArrayOf(0xE7.toByte(), 3))
            }, observeFrame = { core ->
                core.holdSamusAt(64, 120)
                assertEquals(0x02FF + speed * 0x100, core.word(0x7856))
                assertEquals(3 + response, core.word(0x785A))
                maxSpeed = maxOf(maxSpeed, core.word(0x7854))
                for (part in listOf(0, 0x80)) {
                    assertEquals(core.word(0x0F7A + 0x40), core.word(0x0F7A + part))
                    assertEquals(core.word(0x0F7E + 0x40), core.word(0x0F7E + part))
                }
            }) {
                for (row in 2..15) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, if (col == 10) 8 else 0, 0)
                addEnemy(BangChase.SPECIES, 200, 120)
                val placement = enemyPlacementsNear(200, 120).single()
                editEnemyPlacement(placement, placement.enemy.copy(initParam = 0x5678, extra3 = (response shl 8) or speed))
                addEnemy(0xD47F, 400, 32, initParam = 0, properties = 0x2000)
                assertEquals(4, workingEnemies.size, statusMessage)
            }
            maxima += maxSpeed
            assertTrue(traces[1].any { it != Position(200, 120) }, "Chase Samus must move the core")
            if (speed == 7 && response == 0) assertTrue(traces[1].any { it.x < 160 }, "Bang passes through the solid column")
            assertTrue(traces[3].all { it == Position(400, 32) })
        }
        assertTrue(maxima[1] > maxima[0], "A larger target must allow more speed: $maxima")
        assertTrue(maxima[2] < maxima[1], "A longer acceleration interval must build speed more gradually: $maxima")
    }

    @Test
    fun `Bang camera activity decides whether its off-screen core can chase`() {
        val traces = (0..1).map { activity ->
            recordRoom(0x95FF, 0x948C, 1, 0, 160, observeFrame = { core ->
                core.holdSamusAt(128, 64)
            }) {
                addEnemy(BangChase.SPECIES, 176, 352)
                val placement = enemyPlacementsNear(176, 352).single()
                editEnemyPlacement(placement, EnemyPlacementFlag.ACTIVITY.apply(placement.enemy.copy(initParam = 1), activity))
                assertEquals(3, workingEnemies.size, statusMessage)
            }[1]
        }
        assertTrue(traces[0].all { it == Position(176, 352) })
        assertTrue(traces[1].any { abs(it.x - 176) + abs(it.y - 352) > 16 })
    }

    @Test
    fun `Puromi head and automatic trailing parts follow the preview in both directions with configured speed radius and pause`() {
        val parser = TestRomHelper.requireRomParser()
        val durationBySpeed = mutableMapOf<Int, Int>()
        for ((direction, speed, radius, pause) in listOf(listOf(1, 16, 64, 33), listOf(0, 16, 64, 1),
            listOf(1, 32, 80, 33), listOf(0, 16, 80, 256))) {
            val entry = newEnemyPlacement(PuromiArc.SPECIES, 128, 160, 512).copy(initParam = 0x5678,
                extra2 = (radius shl 8) or speed, extra3 = ((pause - 1) shl 8) or direction)
            val guide = assertNotNull(PuromiArc.preview(entry, parser))
            val path = guide.points.map { Position(it.x, it.y) }.toSet()
            val phases = mutableListOf<Int>()
            var separatedParts = false
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 1200, observeFrame = { core ->
                core.holdSamusAt(32, 32)
                phases += core.word(0x0FA8)
                assertEquals(speed, core.word(0x0FAC))
                assertEquals(radius, core.word(0x0FAE))
                assertEquals(direction, core.word(0x0FB0))
                assertEquals(pause - 1, core.word(0x0FB2))
                assertEquals(128, core.word(0x800C)); assertEquals(160, core.word(0x800E))
                val projectiles = (2..8 step 2).map { core.word(0x7800 + it) }
                assertEquals(4, projectiles.distinct().size)
                val points = projectiles.map { index ->
                    assertEquals(0xBBC7, core.word(0x1997 + index))
                    Position(core.word(0x1A4B + index), core.word(0x1A93 + index)).also {
                        assertTrue(it in path, "Body must follow the displayed arc: $it")
                    }
                }
                val sprites = (2..6 step 2).map { core.word(0x7820 + it) }
                assertEquals(3, sprites.distinct().size)
                sprites.forEach { index ->
                    val point = Position(core.word(0xF0F8 + index), core.word(0xF1F8 + index))
                    assertTrue(point in path, "Visual segment must follow the displayed arc: $point")
                }
                if (points.distinct().size == 4) separatedParts = true
            }) {
                for (row in 2..15) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, if (row == 8) 8 else 0, 0)
                addEnemy(PuromiArc.SPECIES, 128, 160)
                workingEnemies.single().let { updateEnemy(it, entry) }
                addEnemy(0xD47F, 400, 32, initParam = 0, properties = 0x2000)
                assertEquals(2, workingEnemies.size, statusMessage)
            }
            val runs = mutableListOf<Pair<Int, Int>>()
            phases.forEach { phase ->
                if (runs.lastOrNull()?.first == phase) runs[runs.lastIndex] = phase to runs.last().second + 1
                else runs += phase to 1
            }
            assertTrue(runs.size >= 5, "Puromi must complete repeated cycles: $runs")
            assertTrue(runs.drop(1).dropLast(1).filter { it.first == 0x9615 }.all { it.second == pause }, "Pause must count the displayed updates: $runs")
            durationBySpeed[speed] = runs.first { it.first == 0x9682 }.second
            assertTrue(traces[0].all { it in path }, "The head must follow its guide")
            assertEquals(160 - radius * 255 / 256, traces[0].minOf { it.y })
            val upperTravel = traces[0].zipWithNext().filter { (a, b) -> a.y < 140 && b.y < 140 }.map { (a, b) -> b.x - a.x }
            assertTrue(upperTravel.any { if (direction == 0) it > 0 else it < 0 })
            assertTrue(upperTravel.all { if (direction == 0) it >= 0 else it <= 0 })
            assertTrue(separatedParts, "The game must create its own trailing body")
            assertTrue(traces[1].all { it == Position(400, 32) }, "The arc must leave the following enemy slot intact")
        }
        assertTrue(durationBySpeed.getValue(32) < durationBySpeed.getValue(16))
    }

    @Test
    fun `Puromi zero angular speed keeps the head and all trailing projectiles at their starting point`() {
        var frame = 0
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 400, observeFrame = { core ->
            core.holdSamusAt(32, 32)
            if (frame++ > 40) assertEquals(0x9682, core.word(0x0FA8))
            for (part in 2..8 step 2) {
                val index = core.word(0x7800 + part)
                assertEquals(Position(187, 184), Position(core.word(0x1A4B + index), core.word(0x1A93 + index)))
            }
        }) {
            addEnemy(PuromiArc.SPECIES, 128, 160)
            workingEnemies.single().let { updateEnemy(it, it.copy(extra2 = 0x4000)) }
            assertEquals(1, workingEnemies.size, statusMessage)
        }
        assertTrue(traces[0].all { it == Position(187, 184) })
    }

    @Test
    fun `Puromi waits off-screen between arcs but completes an already launched arc before clearing its activity override`() {
        val phases = mutableSetOf<Int>()
        var frame = 0
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 600, observeFrame = { core ->
            core.holdSamusAt(128, 64)
            assertEquals(0x9615, core.word(0x0FA8))
            assertEquals(32, core.word(0x0FAA))
            phases += core.word(0x0FA8 + 0x40)
            if (frame++ > 400) {
                assertEquals(0x9615, core.word(0x0FA8 + 0x40))
                assertEquals(0, core.word(0x0F86 + 0x40) and 0x0800)
            }
        }) {
            addEnemy(PuromiArc.SPECIES, 64, 352)
            addEnemy(PuromiArc.SPECIES, 176, 352)
            workingEnemies.last().let { updateEnemy(it, it.copy(properties = it.properties or 0x0800)) }
            assertEquals(2, workingEnemies.size, statusMessage)
        }
        assertTrue(traces[0].all { it == Position(123, 376) })
        assertTrue(phases.containsAll(listOf(0x9615, 0x9682)))
        assertTrue(traces[1].any { it.y < 352 })
        assertTrue(traces[1].takeLast(100).all { it == Position(117, 376) })
    }

    @Test
    fun `Kzan drops through tiles then pauses and rises while its lower collision piece follows without moving the next actor`() {
        val fallDurations = mutableListOf<Int>()
        for (speed in listOf(0, 32, 64)) {
            val phases = mutableListOf<Int>()
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 1000, observeFrame = { core ->
                core.holdSamusAt(32, 32)
                phases += core.word(0x0FA8)
                assertEquals(core.word(0x0F7E) + 12, core.word(0x0F7E + 0x40), "The lower collision piece must follow at the native 12 px runtime offset")
                assertEquals(0x8CE5, core.word(0x0F8E))
            }) {
                for (row in 2..15) for (col in 1 until workingBlocksWide - 1) {
                    setTileProperties(col, row, if (row == 8) 8 else 0, 0)
                }
                addEnemy(KzanMotion.TOP, 176, 80)
                val row = enemyPlacementsNear(176, 80).single()
                editEnemyPlacement(row, row.enemy.copy(initParam = 0x5678, extra2 = 0xAB00 or speed, extra3 = 0x6010))
                addEnemy(0xD47F, 400, 32, initParam = 0, properties = 0x2000)
                assertEquals(3, workingEnemies.size, statusMessage)
            }
            val runs = mutableListOf<Pair<Int, Int>>()
            for (phase in phases) {
                if (runs.lastOrNull()?.first == phase) runs[runs.lastIndex] = phase to runs.last().second + 1
                else runs += phase to 1
            }
            assertTrue(runs.map { it.first }.containsAll(listOf(0x8BB4, 0x8BDC, 0x8C4A, 0x8C5D)))
            assertTrue(runs.drop(1).dropLast(1).filter { it.first == 0x8BB4 }.all { it.second == 16 }, "Top pause must use its configured byte: $runs")
            assertTrue(runs.dropLast(1).filter { it.first == 0x8C4A }.all { it.second == 64 }, "Bottom pause is the native 64 updates: $runs")
            fallDurations += runs.first { it.first == 0x8BDC }.second
            assertEquals(80, traces[0].minOf { it.y })
            assertEquals(176, traces[0].maxOf { it.y })
            assertTrue(traces[0].all { it.x == 176 })
            assertTrue(traces[0].zipWithNext().count { (a, b) -> a.y > 80 && b.y == 80 } >= 2)
            assertTrue(traces[2].all { it == Position(400, 32) })
        }
        assertTrue(fallDurations[0] > fallDurations[1] && fallDurations[1] > fallDurations[2], "Starting speed must change the fall time: $fallDurations")
    }

    @Test
    fun `Kzan camera activity decides whether its off-screen platform cycles`() {
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 500, observeFrame = { core ->
            core.holdSamusAt(128, 64)
        }) {
            addEnemy(KzanMotion.TOP, 64, 352)
            val near = enemyPlacementsNear(64, 352).single()
            editEnemyPlacement(near, EnemyPlacementFlag.ACTIVITY.apply(near.enemy.copy(extra3 = 0x4010), 0))
            addEnemy(KzanMotion.TOP, 176, 352)
            val active = enemyPlacementsNear(176, 352).single()
            editEnemyPlacement(active, active.enemy.copy(extra3 = 0x4010))
            assertEquals(4, workingEnemies.size, statusMessage)
        }
        assertTrue(traces[0].all { it == Position(64, 352) })
        assertEquals(352, traces[2].minOf { it.y })
        assertEquals(416, traces[2].maxOf { it.y })
        assertTrue(traces[2].zipWithNext().count { (a, b) -> a.y > 352 && b.y == 352 } >= 2)
    }

    @Test
    fun `Kzan raw zero pause wraps to a long wait instead of starting immediately`() {
        var firstTimer = 0
        var lastTimer = 0
        var frame = 0
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 300, observeFrame = { core ->
            core.holdSamusAt(32, 32)
            assertEquals(0x8BB4, core.word(0x0FA8))
            val timer = core.word(0x0FAA)
            if (frame++ == 0) firstTimer = timer
            lastTimer = timer
        }) {
            addEnemy(KzanMotion.TOP, 176, 80)
            val row = enemyPlacementsNear(176, 80).single()
            editEnemyPlacement(row, row.enemy.copy(extra3 = 0x6000))
            assertEquals(2, workingEnemies.size, statusMessage)
        }
        assertTrue(firstTimer in 65000..65535, "Zero must wrap through the native 16-bit decrement: $firstTimer")
        assertEquals(firstTimer - 299, lastTimer)
        assertTrue(traces[0].all { it == Position(176, 80) })
        assertTrue(traces[1].all { it == Position(176, 92) })
    }

    @Test
    fun `Eye waits for Morph Ball and strict proximity then tracks Samus and closes at either exact outer boundary`() {
        var frame = 0
        val functions = mutableListOf<Int>()
        val angles = mutableSetOf<Int>()
        var beamVisible = false
        var beamCleared = false
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 500, beforeEntry = { core ->
            core.writeWram(0x09A2, byteArrayOf(0, 0))
            core.writeWram(0x09A4, byteArrayOf(0, 0))
        }, observeFrame = { core ->
            val function = core.word(0x0FB2 + 0x40)
            functions += function
            if (frame < 50) assertEquals(0x90F1, function, "Eye stays dormant without collected Morph Ball")
            if (frame in 60..149) assertEquals(0x90F1, function, "Exactly 128 px on either axis cannot activate Eye")
            if (frame in 200..269) {
                assertEquals(0x9160, function)
                assertEquals(1, core.word(0x0FAC + 0x40))
                angles += core.word(0x0FAE + 0x40)
                if ((0 until 224).any { core.word(0x9100 + it * 2) != 0xFF }) beamVisible = true
            }
            if (frame in 315..319 || frame >= 450) {
                assertEquals(0x90F1, function)
                assertEquals(0, core.word(0x0FAC + 0x40))
            }
            if (frame == 499) beamCleared = (0 until 256).all { core.word(0x9100 + it * 2) == 0xFF }
            if (frame >= 50) core.writeWram(0x09A4, byteArrayOf(4, 0))
            when {
                frame < 50 -> core.holdSamusAt(200, 128)
                frame < 100 -> core.holdSamusAt(256, 128)
                frame < 150 -> core.holdSamusAt(128, 256)
                frame < 220 -> core.holdSamusAt(255, 255)
                frame < 270 -> core.holdSamusAt(128, 64)
                frame < 320 -> core.holdSamusAt(304, 128)
                frame < 400 -> core.holdSamusAt(200, 128)
                else -> core.holdSamusAt(128, 256)
            }
            frame++
        }) {
            for (row in 2..31) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, 0, 0)
            addEnemy(EyeWatcher.SPECIES, 128, 128)
            addEnemy(0xD47F, 400, 32, initParam = 0, properties = 0x2000)
            assertEquals(3, workingEnemies.size, statusMessage)
        }
        assertTrue(functions.containsAll(listOf(0x90F1, 0x912E, 0x9160, 0x91CE)))
        assertTrue(angles.size > 1, "The active beam must turn to follow Samus")
        assertTrue(beamVisible && beamCleared, "Native HDMA must both draw and clear the beam")
        assertTrue(traces[0].all { it == Position(120, 128) })
        assertTrue(traces[1].all { it == Position(128, 128) })
        assertTrue(traces[2].all { it == Position(400, 32) }, "Eye must leave the following actor intact")
    }

    @Test
    fun `Eye supports all four native mount offsets and both closed eye orientations`() {
        for (mount in 0..3) {
            val facing = mount and 1
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 50, beforeEntry = { core ->
                core.writeWram(0x09A4, byteArrayOf(0, 0))
            }, observeFrame = { core ->
                core.holdSamusAt(200, 128)
                assertEquals(listOf(0x92B1, 0x9299, 0x92BD, 0x92A5)[mount], core.word(0x0F8E))
                assertEquals(if (facing == 0) 0x9241 else 0x926D, core.word(0x0F8E + 0x40))
            }) {
                addEnemy(EyeWatcher.SPECIES, 128, 128)
                val row = enemyPlacementsNear(128, 128).single()
                editEnemyPlacement(row, row.enemy.copy(extra3 = 0x8000 or mount), requireNotNull(row.eye).copy(extra2 = facing))
                assertEquals(2, workingEnemies.size, statusMessage)
            }
            val offset = listOf(Position(120, 128), Position(136, 128), Position(128, 120), Position(128, 136))[mount]
            assertTrue(traces[0].all { it == offset })
            assertTrue(traces[1].all { it == Position(128, 128) })
        }
    }

    @Test
    fun `Oum settles before its exact rolling trigger then turns at walls and attacks inside its separate range`() {
        var frame = 0
        var settledAt = -1
        var rolledAt = -1
        var attackedAt = -1
        var sawBounce = false
        val phases = mutableSetOf<Int>()
        val directions = mutableSetOf<Int>()
        var previous = 0xCDE6
        val (oum, neighbor) = recordRoom(0x95FF, 0x948C, 1, 0, 2000, observeFrame = { core ->
            val function = core.word(0x0FA8)
            val bouncing = core.word(0x0FB0) != 0
            phases += function
            if (bouncing) sawBounce = true
            if (!bouncing && settledAt < 0) settledAt = frame
            if (frame < 10) assertEquals(0xCB87, core.word(0x0F8E), "The preview must match Oum's native first extended map")
            if (settledAt < 0 || frame <= settledAt + 30) {
                assertEquals(0xCDE6, function, "Exactly 24 px stays idle after settling")
                core.holdSamusAt(152, 32)
            } else core.holdSamusAt(153, 32)
            if (function == 0xCE2B) {
                if (rolledAt < 0) rolledAt = frame
                directions += core.word(0x0FAE)
            }
            if (function == 0xCF40 && previous == 0xCE2B) {
                if (attackedAt < 0) attackedAt = frame
                assertTrue(abs(core.word(0x0F7A) - core.word(0x0AF6)) < 32, "Attacks must start inside the separate 32 px check")
            }
            previous = function
            frame++
        }) {
            for (row in 2..15) for (col in 1 until workingBlocksWide - 1) {
                setTileProperties(col, row, if (row >= 13 || col == 3 || col == 20) 8 else 0, 0)
            }
            addEnemy(0xD37F, 176, 112)
            val entry = workingEnemies.single()
            updateEnemy(entry, entry.copy(initParam = 0x5678, extra2 = 0xBEEF, extra3 = 0xCAFE))
            addEnemy(0xD47F, 400, 32, initParam = 0, properties = 0x2000)
            assertEquals(2, workingEnemies.size, statusMessage)
        }
        assertTrue(sawBounce && settledAt >= 0)
        assertTrue(rolledAt > settledAt + 30)
        assertTrue(attackedAt >= rolledAt + 128, "The native cooldown must precede the first attack")
        assertTrue(phases.containsAll(setOf(0xCDE6, 0xCE2B, 0xCF40)))
        assertEquals(setOf(0, 1), directions)
        assertEquals(80, oum.minOf { it.x })
        assertEquals(304, oum.maxOf { it.x })
        assertTrue(oum.drop(settledAt).all { it.y == 192 })
        assertTrue(neighbor.all { it == Position(400, 32) })
    }

    @Test
    fun `Oum camera activity decides whether an off-screen placement falls and settles`() {
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 800, observeFrame = { core ->
            core.holdSamusAt(128, 64)
        }) {
            for (row in 17..31) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, if (row >= 28) 8 else 0, 0)
            addEnemy(0xD37F, 64, 352)
            workingEnemies.last().let { updateEnemy(it, EnemyPlacementFlag.ACTIVITY.apply(it, 0)) }
            addEnemy(0xD37F, 176, 352)
            assertEquals(2, workingEnemies.size, statusMessage)
        }
        assertTrue(traces[0].all { it == Position(64, 352) }, "Near-camera Oum must wait on the lower screen")
        assertEquals(Position(176, 432), traces[1].last(), "Off-screen Oum must settle onto the lower floor")
        assertTrue(traces[1].map { it.y }.distinct().size > 10)
    }

    @Test
    fun `Puu paired setup cycles normally then rises to its configured target under a real grapple latch and returns after release`() {
        for (rise in listOf(80, 112)) {
            var frame = 0
            var normalMin = 0xFFFF
            var grappleMin = 0xFFFF
            var restingWhileGrappled = 0
            var returned = false
            val phases = mutableSetOf<Int>()
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 1500, beforeEntry = { core ->
                core.writeWram(0x09A2, byteArrayOf(0, 0x40))
                core.writeWram(0x09A4, byteArrayOf(0, 0x40))
                core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
                core.writeWram(0x09C4, byteArrayOf(0xE7.toByte(), 3))
            }, observeFrame = { core ->
                core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
                val y = core.word(0x0F7E + 0x40)
                val function = core.word(0x0FB2 + 0x40)
                phases += function
                if (frame < 450) normalMin = minOf(normalMin, y)
                if (frame in 450 until 1100) grappleMin = minOf(grappleMin, y)
                if (function == 0xC4DC) restingWhileGrappled++
                if (frame >= 1100 && function == 0xC283 && y == 176) returned = true
                if (frame > 1) assertTrue((y - core.word(0x0F7E)) in setOf(12, 16, 20), "Balloon must follow the body's inflation state")
                if (frame in 450 until 1100) {
                    core.writeWram(0x09D2, byteArrayOf(4, 0))
                    core.holdSamusAt(112, y + 8)
                    core.shootRight(true)
                } else {
                    core.holdSamusAt(112, 184)
                    core.shootRight(false)
                }
                frame++
            }) {
                for (row in 2..15) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, 0, 0)
                addEnemy(PuuRise.SPECIES, 176, 176)
                assertEquals(2, workingEnemies.size, statusMessage)
                val pair = enemyPlacementsNear(176, 176).single()
                editEnemyPlacement(pair, pair.enemy.copy(extra3 = rise))
                addEnemy(0xD47F, 64, 32, initParam = 0, properties = 0x2000)
                assertEquals(3, workingEnemies.size, statusMessage)
            }
            assertTrue(normalMin in 97..112, "Normal target is 64 px, followed by the native wiggle-centering overshoot: $normalMin")
            assertTrue(grappleMin in (176 - rise - 15)..(176 - rise), "Configured rise $rise reached Y $grappleMin; phases ${phases.map { it.toString(16) }}")
            assertTrue(restingWhileGrappled > 20, "Native Grapple Beam must hold it at the configured height ($restingWhileGrappled frames); phases ${phases.map { it.toString(16) }}")
            assertTrue(returned, "Releasing Grapple must let both parts sink to the authored resting position")
            assertTrue(traces[2].all { it == Position(64, 32) }, "The pair must not move the following actor")
        }
    }

    @Test
    fun `Puu normal rise stops at a ceiling and repeats without losing its balloon`() {
        val phases = mutableSetOf<Int>()
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 1000, observeFrame = { core ->
            phases += core.word(0x0FB2 + 0x40)
            core.holdSamusAt(32, 176)
        }) {
            for (row in 2..15) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, if (row == 6) 8 else 0, 0)
            addEnemy(PuuRise.SPECIES, 176, 176)
            assertEquals(2, workingEnemies.size, statusMessage)
        }
        assertEquals(128, traces[1].minOf { it.y })
        assertEquals(176, traces[1].maxOf { it.y })
        assertTrue(phases.containsAll(setOf(0xC283, 0xC2A6, 0xC2CF, 0xC500, 0xC51D)))
        assertTrue(traces[1].zipWithNext().count { (a, b) -> a.y < 176 && b.y == 176 } >= 3)
        assertTrue(traces[0].all { it.x in 173..179 })
    }

    @Test
    fun `ninja pirate post guides match native rounded arenas through spin jumps divekicks and landings`() {
        val parser = TestRomHelper.requireRomParser()
        for (id in listOf(0xF593, 0xF613)) {
            var frame = 0
            val phases = List(2) { mutableSetOf<Int>() }
            val posts = listOf(Triple(63, 257, 160), Triple(318, 450, 384))
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 1600, beforeEntry = { core ->
                core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
                core.writeWram(0x09C4, byteArrayOf(0xE7.toByte(), 3))
            }, observeFrame = { core ->
                core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
                for ((slot, bounds) in posts.withIndex()) {
                    val offset = 0x40 * slot
                    assertEquals(bounds.first, core.word(0x0FB0 + offset))
                    assertEquals(bounds.second, core.word(0x0FB2 + offset))
                    assertEquals(bounds.third, core.word(0x0FAE + offset))
                    phases[slot] += core.word(0x0FA8 + offset)
                }
                core.holdSamusAt(when { frame < 90 -> 32; frame < 800 -> 160; else -> 384 }, 128)
                frame++
            }) {
                for (row in 2..15) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, if (row >= 13) 8 else 0, 0)
                addEnemy(id, 64, 176)
                workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = 1, extra3 = 192)) }
                addEnemy(id, 448, 176)
                workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = 0, extra3 = 128)) }
                assertEquals(2, workingEnemies.size, statusMessage)
                assertEquals(63, assertNotNull(NinjaPirateArena.posts(workingEnemies[0], parser)).start)
                assertEquals(450, assertNotNull(NinjaPirateArena.posts(workingEnemies[1], parser)).start)
                addEnemy(0xD47F, 32, 48, initParam = 0, properties = 0x2000)
                assertEquals(3, workingEnemies.size, statusMessage)
            }
            for (slot in 0..1) {
                val spin = if (slot == 0) setOf(0xF890, 0xF8C5) else setOf(0xF817, 0xF84C)
                assertTrue(phases[slot].containsAll(spin), "${id.toString(16)}, slot $slot: ${phases[slot].map { it.toString(16) }}")
                assertTrue(phases[slot].any { it in setOf(0xF985, 0xFA59) }, "Must rise for a divekick")
                assertTrue(phases[slot].any { it in setOf(0xF9C1, 0xFA95) }, "Must divekick")
                assertTrue(phases[slot].any { it in setOf(0xFA15, 0xFAE9) }, "Must return to a post")
                assertTrue(traces[slot].any { it.x == posts[slot].first && it.y == 176 })
                assertTrue(traces[slot].any { it.x == posts[slot].second && it.y == 176 })
                assertTrue(traces[slot].minOf { it.y } < 120)
            }
            assertTrue(traces[2].all { it == Position(32, 48) }, "No writes into the following enemy")
        }
    }

    @Test
    fun `native zero-spacing silver ninja stays at one post while throwing claws`() {
        var fired = false
        val trace = recordRoom(0x95FF, 0x948C, 1, 0, 500, observeFrame = { core ->
            assertEquals(176, core.word(0x0FB0))
            assertEquals(176, core.word(0x0FB2))
            if (!fired) fired = (0 until 18).any { core.word(0x1997 + 2 * it) == 0xA189 }
            core.holdSamusAt(112, 128)
        }) {
            for (row in 2..15) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, if (row >= 13) 8 else 0, 0)
            addEnemy(0xF613, 176, 176)
            assertEquals(0, workingEnemies.single().extra3)
        }.single()
        assertTrue(fired, "A single-post silver ninja must still throw its native claws")
        assertTrue(trace.all { it == Position(176, 176) })
    }

    @Test
    fun `Polyp vent checks both exact proximity boundaries and repeats native randomized rock eruptions`() {
        var frame = 0
        var previous = 0xB596
        var rocks = false
        val shots = mutableListOf<Pair<Int, Int>>()
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 600, beforeEntry = { core ->
            core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
            core.writeWram(0x09C4, byteArrayOf(0xE7.toByte(), 3))
        }, observeFrame = { core ->
            core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
            val function = core.word(0x0FA8)
            if (frame in 1..60 || frame >= 480) assertEquals(0xB596, function, "Polyp must wait outside either strict trigger boundary")
            if (previous == 0xB5B2 && function == 0xB5EA) shots += frame to core.word(0x0FAA)
            if (!rocks) rocks = (0 until 18).any { core.word(0x1997 + 2 * it) == 0xBD5A }
            assertEquals(0x0500, core.word(0x0F86) and 0x0500, "Native hidden vent flags must remain set")
            when {
                frame < 30 -> core.holdSamusAt(96, 144)
                frame < 60 -> core.holdSamusAt(97, 80)
                frame < 400 -> core.holdSamusAt(97, 81)
                else -> core.holdSamusAt(96, 144)
            }
            previous = function
            frame++
        }) {
            for (row in 2..14) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, 0, 0)
            addEnemy(0xD1FF, 160, 144)
            val vent = workingEnemies.single()
            updateEnemy(vent, vent.copy(initParam = 0x1234, extra1 = 0x80, extra2 = 0xBEEF, extra3 = 0xCAFE))
            addEnemy(0xD47F, 64, 48, initParam = 0, properties = 0x2000)
        }
        assertTrue(rocks, "The hidden vent must spawn native lavaquake rocks")
        assertTrue(shots.size >= 3, "Recorded eruptions: $shots")
        assertTrue(shots.all { (_, pause) -> pause in 16..72 && pause % 8 == 0 })
        assertTrue(shots.zipWithNext().all { (a, b) -> b.first - a.first == a.second + 3 }, "Eruption frames and native pauses: $shots")
        assertTrue(traces[0].all { it == Position(160, 144) })
        assertTrue(traces[1].all { it == Position(64, 48) })
    }

    @Test
    fun `Reflec native initialization uses all eight displayed surfaces and matching reflection axes`() {
        recordRoom(0x95FF, 0x948C, 1, 0, 60, observeFrame = { core ->
            repeat(8) { facing ->
                val offset = 0x40 * facing
                assertEquals(0xDF1A + 17 * facing, core.word(0x0F8E + offset))
                assertEquals(facing % 4, core.word(0x0FB6 + offset))
                assertTrue(core.word(0x0F86 + offset) and 0x1000 != 0)
                assertEquals(64 + 48 * (facing % 4), core.word(0x0F7A + offset))
                assertEquals(80 + 80 * (facing / 4), core.word(0x0F7E + offset))
            }
            core.holdSamusAt(32, 32)
        }) {
            repeat(8) { facing ->
                addEnemy(0xDBFF, 64 + 48 * (facing % 4), 80 + 80 * (facing / 4))
                workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = facing, extra3 = 0xBEEF)) }
            }
            assertEquals(8, workingEnemies.size, statusMessage)
        }
    }

    @Test
    fun `Reflec surface angles return horizontal beams left upward or downward while parallel shots do not reflect`() {
        for ((facing, reflected) in listOf(0 to 7, 1 to 9, 2 to null, 3 to 4)) {
            val directions = mutableSetOf<Int>()
            var frame = 0
            var hit = false
            recordRoom(0x95FF, 0x948C, 1, 0, 180, observeFrame = { core ->
                if (core.word(0x0FA0) > 0) hit = true
                // Reflec clears the type's high bit; a reflected basic beam has type zero.
                for (projectile in 0 until 5) if (core.word(0x0C40 + 2 * projectile) != 0) {
                    directions += core.word(0x0C04 + 2 * projectile) and 15
                }
                core.holdSamusAt(80, 128)
                core.shootRight(frame++ % 20 == 0)
            }) {
                for (row in 2..12) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, 0, 0)
                addEnemy(0xDBFF, 176, 120)
                workingEnemies.single().let { updateEnemy(it, it.copy(extra2 = facing)) }
            }
            assertTrue(hit, "The beam must reach facing $facing")
            assertTrue(2 in directions, "Samus must fire to the right")
            if (reflected == null) assertTrue(directions.all { it == 2 }, "Parallel directions: $directions")
            else assertTrue(reflected in directions, "Facing $facing should reflect toward $reflected: $directions")
        }
    }

    @Test
    fun `Evir triples follow configured vertical legs share graphics aim on both sides and regrow their projectile`() {
        for ((speed, frames) in listOf(8 to 249, 12 to 25)) {
            var frame = 0
            var previousDirection = 0
            var previousY: Long? = null
            var previousShot = 0x8A34
            var leftShot = false
            var regenerated = false
            var reversals = 0
            val turnFrames = mutableListOf<Int>()
            val launchedDirections = mutableSetOf<Int>()
            val phases = mutableSetOf<Int>()
            val traces = recordRoom(0x95FF, 0x948C, 1, 0, 1600, beforeEntry = { core ->
                core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
                core.writeWram(0x09C4, byteArrayOf(0xE7.toByte(), 3))
            }, observeFrame = { core ->
                core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
                val direction = core.word(0x7800)
                val y = (core.word(0x0F7E).toLong() shl 16) + core.word(0x0F80)
                previousY?.let { last ->
                    val delta = (y - last).toInt()
                    assertEquals((if (previousDirection == 0) -1 else 1) * speed * 4096, delta, "Frame $frame, game state ${core.word(0x0998)}")
                    if (direction != previousDirection) {
                        assertEquals(frames - 1, core.word(0x0FB0))
                        turnFrames += frame
                        reversals++
                    }
                }
                previousY = y
                previousDirection = direction
                val facing = core.word(0x0FAA)
                assertEquals(176 + if (facing == 0) -4 else 4, core.word(0x0F7A + 0x40))
                assertEquals((core.word(0x0F7E) + 10) and 0xFFFF, core.word(0x0F7E + 0x40))
                assertEquals(core.word(0x0F96), core.word(0x0F96 + 0x80), "Projectile inherits body palette")
                assertEquals(core.word(0x0F98), core.word(0x0F98 + 0x80), "Projectile inherits body tiles")
                val shot = core.word(0x0FAC + 0x80)
                phases += shot
                if (frame in 1..60) assertEquals(0x8A34, shot, "Exactly 128 px on either side keeps the projectile attached")
                if (shot == 0x8A3B) {
                    val shotFacing = core.word(0x0FAA + 0x80)
                    launchedDirections += shotFacing
                    if (shotFacing == 0) leftShot = true
                }
                if (previousShot == 0x8A78 && shot == 0x8A34) regenerated = true
                previousShot = shot
                core.holdSamusAt(when {
                    frame < 30 -> 48
                    frame < 60 -> 304
                    !leftShot -> 49
                    !regenerated -> 32
                    else -> 303
                }, 64)
                frame++
            }) {
                // Collision is deliberately left solid across part of the vertical path.
                for (row in 5..8) for (col in 9..12) setTileProperties(col, row, 8, 0)
                addEnemy(EvirFlight.BODY, 176, 96)
                assertEquals(3, workingEnemies.size, statusMessage)
                val row = enemyPlacementsNear(176, 96).single()
                val entry = EvirFlight.withTurnFrames(PlacementSpeed.EVIR.apply(row.enemy, speed), frames)
                editEnemyPlacement(row, EnemyPlacementFlag.ACTIVITY.apply(entry, 1))
                addEnemy(0xD47F, 64, 48, initParam = 0, properties = 0x2000)
                assertEquals(4, workingEnemies.size, statusMessage)
            }
            assertTrue(reversals > 4)
            assertTrue(turnFrames.zipWithNext().all { (a, b) -> b - a == frames }, "Repeated turn frames: $turnFrames")
            assertTrue(phases.containsAll(listOf(0x8A34, 0x8A3B, 0x8A78)), "Projectile phases: $phases")
            assertEquals(setOf(0, 1), launchedDirections)
            assertTrue(regenerated, "Projectile regrows and attaches again before the next shot")
            assertTrue(traces[0].all { it.x == 176 })
            assertTrue(traces[3].all { it == Position(64, 48) }, "No writes into the next actor")
        }
    }

    @Test
    fun `Lavaman native triples respect attack boundaries grow at the selected speed throw and retract`() {
        for (speed in listOf(16, 58)) {
            var frame = 0
            var returned = 0
            var previousHead = 0xB11A
            var previousArm = 0
            var previousHeight = 0
            var measuredGrowth = 0
            val headPhases = mutableSetOf<Int>()
            val armPhases = mutableSetOf<Int>()
            val handDirections = mutableSetOf<Int>()
            var fired = false
            val (head, pillar, hand, neighbor) = recordRoom(0x95FF, 0x948C, 1, 0, 1600, observeFrame = { core ->
                val headFunction = core.word(0x0FB2)
                val armFunction = core.word(0x0FB2 + 0x40)
                val height = core.word(0x0FB0 + 0x40)
                headPhases += headFunction
                armPhases += armFunction
                if (frame in 1..60) assertEquals(0xB11A, headFunction, "Exactly 96 px on either side keeps Lavaman idle")
                if (previousHead != 0xB11A && headFunction == 0xB11A) returned++
                when {
                    frame < 30 -> core.holdSamusAt(112, 96)
                    frame < 60 -> core.holdSamusAt(304, 96)
                    returned == 0 -> core.holdSamusAt(129, 96)
                    else -> core.holdSamusAt(240, 96)
                }
                if (armFunction == 0xB204 && previousArm == armFunction) {
                    val growth = (previousHeight - height) and 0xFFFF
                    assertTrue(growth in (speed / 16)..((speed + 15) / 16), "Speed $speed grew $growth px")
                    measuredGrowth++
                }
                if (core.word(0x0FB2 + 0x80) == 0xB31F) {
                    handDirections += core.word(0x0FAA + 0x80)
                }
                if (!fired) fired = (0 until 18).any { core.word(0x1997 + 2 * it) == 0xE0E0 }
                previousHead = headFunction
                previousArm = armFunction
                previousHeight = height
                frame++
            }) {
                for (row in 2..15) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, 0, 0)
                // Keep the hand on the native first screen: off-screen lava is deleted immediately.
                addEnemy(0xE83F, 208, 216)
                assertEquals(3, workingEnemies.size, statusMessage)
                val placement = enemyPlacementsNear(208, 216).single()
                editEnemyPlacement(placement, PlacementSpeed.LAVAMAN.apply(placement.enemy, speed))
                addEnemy(0xD47F, 64, 48, initParam = 0, properties = 0x2000)
                assertEquals(4, workingEnemies.size, statusMessage)
            }
            assertTrue(headPhases.containsAll(listOf(0xB175, 0xB193, 0xB1B8, 0xB11A)), "Head phases: $headPhases")
            assertTrue(armPhases.containsAll(listOf(0xB1DD, 0xB204, 0xB291, 0xB295)), "Pillar phases: $armPhases")
            assertTrue(measuredGrowth > 15)
            assertEquals(setOf(0, 1), handDirections, "Throws toward Samus on both sides")
            assertTrue(fired, "The hand must spawn its native lava projectiles")
            assertTrue(returned >= 2, "All three parts must complete repeated attacks")
            assertTrue(head.all { it.x == 208 } && head.any { it.y > 216 })
            assertTrue(pillar.distinct().size > 20 && hand.distinct().size > 20)
            assertTrue(neighbor.all { it == Position(64, 48) }, "No writes into the following actor")
        }
    }

    @Test
    fun `Alcoon emergence checks both landing-area boundaries then walks fires and hides again`() {
        val parser = TestRomHelper.requireRomParser()
        val phases = mutableSetOf<Int>()
        var predictedLanding = 0
        var frame = 0
        var fired = false
        var returned = false
        var leftHidingSpot = false
        val (body, neighbor) = recordRoom(0x95FF, 0x948C, 1, 0, 3600, observeFrame = { core ->
            val function = core.word(0x0FA8)
            phases += function
            assertEquals(predictedLanding, core.word(0x7806), "The guide must match the native initialization probe")
            if (frame in 1..60) assertEquals(0xDD71, function, "Alcoon must wait at either exact trigger boundary")
            when {
                frame < 30 -> core.holdSamusAt(192, 168) // Exactly 80 px horizontally.
                frame < 60 -> core.holdSamusAt(193, 136) // Exactly 32 px above the landing center.
                function == 0xDD71 && !leftHidingSpot -> core.holdSamusAt(193, 137)
                else -> core.holdSamusAt(193, 32)
            }
            if (function != 0xDD71) leftHidingSpot = true
            if (leftHidingSpot && function == 0xDD71 && core.word(0x0F7A) == 272 && core.word(0x0F7E) == 216) returned = true
            if (!fired) fired = (0 until 18).any { core.word(0x1997 + 2 * it) == 0x9E90 }
            frame++
        }) {
            for (row in 2..15) for (col in 1 until workingBlocksWide - 1) setTileProperties(col, row, if (row >= 12) 8 else 0, 0)
            addEnemy(0xE9BF, 272, 216)
            assertEquals(1, workingEnemies.size, statusMessage)
            val entry = workingEnemies.single()
            predictedLanding = assertNotNull(AlcoonBurrow.landing(this, entry, assertNotNull(AlcoonBurrow.setup(parser)))).y
            assertEquals(168, predictedLanding)
            addEnemy(0xD47F, 64, 48, initParam = 0, properties = 0x2000)
        }
        assertTrue(phases.containsAll(listOf(0xDDC6, 0xDE05, 0xDE4B, 0xDECC, 0xDECD, 0xDEEC)), "Alcoon phases: ${phases.map { it.toString(16) }}")
        assertTrue(body.minOf { it.y } < 80, "Alcoon Y span ${body.minOf { it.y }}..${body.maxOf { it.y }}")
        assertTrue(body.any { abs(it.x - 272) >= 112 }, "Alcoon X span ${body.minOf { it.x }}..${body.maxOf { it.x }}")
        assertTrue(fired, "The emerged Alcoon must spit its native fireballs")
        assertTrue(returned, "It must return to its original buried point")
        assertTrue(neighbor.all { it == Position(64, 48) })
    }

    private fun hasStokeProjectile(core: LibretroCore): Boolean {
        val ids = core.readWram(0x1997, 18 * 2)
        return (ids.indices step 2).any { ids[it] == 0xF2.toByte() && ids[it + 1] == 0xDB.toByte() }
    }

    @Test
    fun `Stokes walk at the selected pace and turn at a wall and an open ledge`() {
        val (left, right) = recordPreBowling(450) {
            removeEnemy(workingEnemies.single())
            // A flat platform at y=32 with a wall on the left and open air past x=175.
            for (x in 5..10) setTileProperties(x, 2, 8, 0)
            setTileProperties(4, 1, 8, 0)
            repeat(2) { addEnemy(0xCEFF, 128, 24) }
            workingEnemies.last().let {
                updateEnemy(it, PlacementSpeed.STOKE.apply(PlacementOrientation.STOKE.apply(it, 1), 32))
            }
        }
        assertTrue(left.first().x < 128 && right.first().x > 128)
        for ((trace, pace) in listOf(left to 1, right to 2)) {
            val steps = trace.zipWithNext { a, b -> b.x - a.x }
            assertTrue(pace in steps && -pace in steps)
            assertEquals(88, trace.minOf { it.x }, "Left edge of hitbox touches the wall")
            assertTrue(trace.maxOf { it.x } in 183..185, "Stoke reverses as its feet clear the ledge")
            assertTrue(trace.all { it.y == 24 })
        }
    }

    @Test
    fun `Fix Stoke Patrol keeps a spitting Stoke on its platform across repeated ledge turns`() {
        var fired = false
        val trace = recordPreBowling(3600, observeFrame = { core ->
            if (!fired) {
                fired = hasStokeProjectile(core)
            }
        }) {
            project.patches.single { it.id == "bundled_fix_stoke_patrol" }.enabled = true
            removeEnemy(workingEnemies.single())
            // Air on both sides of a 48-pixel platform.
            for (x in 6..8) setTileProperties(x, 2, 8, 0)
            addEnemy(0xCEFF, 120, 24)
            workingEnemies.single().let { updateEnemy(it, PlacementSpeed.STOKE.apply(it, 24)) }
        }.single()
        assertTrue(fired)
        assertTrue(trace.all { it.y == 24 && it.x in 87..153 }, "The floor probe may step just past each edge")
        for (window in trace.chunked(300)) {
            assertTrue(window.minOf { it.x } < 95 && window.maxOf { it.x } > 145, "The patrol must keep crossing the platform")
        }
    }

    @Test
    fun `a stationary Stoke still fires its native projectile`() {
        var sawShot = false
        val trace = recordPreBowling(800, observeFrame = { core ->
            if (!sawShot) {
                sawShot = hasStokeProjectile(core)
            }
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xCEFF, 128, 152)
            workingEnemies.last().let { updateEnemy(it, PlacementSpeed.STOKE.apply(it, 0)) }
        }.single()
        assertEquals(setOf(Position(128, 152)), trace.toSet())
        assertTrue(sawShot, "Expected Stoke projectile \$DBF2")
    }

    @Test
    fun `new placements round trip through export and patrol the Pre-Bowling room`() {
        val positions = recordPreBowling(450) {
            val native = workingEnemies.single()
            removeEnemy(native)
            addEnemy(0xDC3F, native.x, native.y)
            assertEquals(native, workingEnemies.single())
            addEnemy(0xD47F, 128, 24)
            addEnemy(0xD3FF, 128, 40)
            val entries = workingEnemies.toList()
            assertEquals(16, entries[1].extra2)
            assertEquals(80 to 176, entries[2].extra2 to entries[2].extra3)
            assertTrue(undo())
            assertTrue(redo())
            assertEquals(entries, workingEnemies)
        }
        assertTrue(positions[0].distinctBy { it.x }.size > 8, "Geemer should crawl along the upper platform")
        for (trace in positions.drop(1)) {
            val steps = trace.zipWithNext { a, b -> b.x - a.x }
            assertTrue(1 in steps && -1 in steps, "Every patrol should travel both ways at 1 px/frame")
        }
        assertEquals(79, positions[2].minOf { it.x }, "Gripper reverses after crossing its minimum X")
        assertEquals(176, positions[2].maxOf { it.x }, "Gripper reverses on reaching its maximum X")
    }

    @Test
    fun `Wavers start in opposite directions and Sidehoppers jump away from their selected surfaces`() {
        val (left, right, floor, ceiling) = recordPreBowling(32) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xD63F, 112, 32)
            addEnemy(0xD63F, 144, 32)
            workingEnemies.last().let { updateEnemy(it, PlacementOrientation.TRAVEL_BIT_0.apply(it, 1)) }
            // The middle corridor runs from y=96 through 159. Small Sidehoppers have a 13 px half-height.
            addEnemy(0xD93F, 128, 147)
            addEnemy(0xD93F, 128, 109)
            workingEnemies.last().let { updateEnemy(it, PlacementOrientation.HOPPER.apply(it, 1)) }
        }
        assertTrue(left.take(8).last().x < left.first().x)
        assertTrue(right.take(8).last().x > right.first().x)
        assertTrue(floor.minOf { it.y } < 147 - 8)
        assertTrue(ceiling.maxOf { it.y } > 109 + 8)
    }

    @Test
    fun `walking pirates start toward their selected patrol posts`() {
        val (left, right) = recordPreBowling(360, observeFrame = { core ->
            // Keep Samus above the patrol so the pirates walk instead of aiming at her.
            core.writeWram(0x0AFA, byteArrayOf(48, 0))
            core.writeWram(0x0B14, byteArrayOf(48, 0))
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xF653, 80, 128)
            addEnemy(0xF653, 160, 128)
            workingEnemies.last().let { updateEnemy(it, PlacementOrientation.TRAVEL_BIT_0.apply(it, 1).copy(extra3 = 32)) }
        }
        assertTrue(left.first { it.x != 80 }.x < 80 && right.first { it.x != 160 }.x > 160)
        assertTrue(left.minOf { it.x } in 63..64 && left.maxOf { it.x } <= 97)
        assertTrue(right.maxOf { it.x } in 192..193 && right.minOf { it.x } >= 127)
    }

    @Test
    fun `nearby beam fire triggers the walking pirate flinch only when enabled`() {
        // After entering either native flinch pose, the animation pointer waits at the following instruction.
        val flinchPoses = setOf(0xFB54, 0xFB60)
        val flinched = BooleanArray(2)
        var frame = 0
        recordPreBowling(160, observeFrame = { core ->
            for (slot in flinched.indices) {
                if (core.word(0x0F92 + 0x40 * slot) in flinchPoses) flinched[slot] = true
            }
            // Shoot across the same two placements with Samus held in the middle corridor.
            core.holdSamusAt(56, 128)
            core.shootRight(frame % 20 == 0)
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            repeat(2) { addEnemy(0xF653, 128, 128) }
            workingEnemies.last().let { updateEnemy(it, PiratePatrol.WALKING.withBehavior(it, 0)) }
        }
        assertEquals(listOf(true, false), flinched.toList())
    }

    @Test
    fun `wall pirates jump the configured gap in opposite directions at both paces`() {
        val (slow, quick) = recordPreBowling(300, observeFrame = { core ->
            // Wall pirates start a jump when Samus is near their height.
            core.writeWram(0x0AFA, byteArrayOf(128.toByte(), 0))
            core.writeWram(0x0B14, byteArrayOf(128.toByte(), 0))
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xF353, 48, 128)
            addEnemy(0xF353, 208, 128)
            workingEnemies.last().let {
                updateEnemy(it, PiratePatrol.WALL.withBehavior(PlacementOrientation.WALL_PIRATE.apply(it, 1), 0))
            }
        }
        fun crossing(trace: List<Position>, start: Int, end: Int): Int {
            val departure = trace.indexOfFirst { abs(it.x - start) > 4 }
            val arrival = trace.indexOfFirst { abs(it.x - end) <= 4 }
            assertTrue(departure >= 0 && arrival > departure, "Expected a jump from $start to $end, saw ${trace.minOf { it.x }}..${trace.maxOf { it.x }}")
            return arrival - departure
        }
        val slowFrames = crossing(slow, 48, 208)
        val quickFrames = crossing(quick, 208, 48)
        assertTrue(slowFrames in (2 * quickFrames - 2)..(2 * quickFrames + 2), "$slowFrames vs $quickFrames frames")
    }

    @Test
    fun `wall spitters fire across the selected gap at their chosen speed and trigger`() {
        // Record the frame each fireball passes two known points, grouped by its firing lane.
        val crossings = mutableMapOf<Pair<Int, Int>, MutableList<Int>>()
        var frame = 0
        recordPreBowling(620, observeFrame = { core ->
            val samusY = if (frame < 300) 48 else 120
            for (address in listOf(0x0AFA, 0x0B14)) core.writeWram(address, byteArrayOf(samusY.toByte(), 0))
            for (slot in 0 until 36 step 2) {
                val id = core.word(0x1997 + slot)
                if (id != 0xDFCA && id != 0xDFBC) continue
                val x = core.word(0x1A4B + slot)
                val y = core.word(0x1A93 + slot)
                if ((id == 0xDFCA && (x == 184 || x == 168)) || (id == 0xDFBC && (x == 60 || x == 72))) {
                    crossings.getOrPut(y to x) { mutableListOf() }.add(frame)
                }
            }
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xE6FF, 200, 32)
            addEnemy(0xE6FF, 200, 56)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = 16 shl 8)) }
            addEnemy(0xE73F, 48, 128)
            workingEnemies.last().let {
                updateEnemy(it, PlacementOrientation.WALL_SPITTER.apply(it, 1).copy(extra3 = 0x1005))
            }
        }
        fun arrivals(y: Int, x: Int) = assertNotNull(crossings[y to x], "Missing crossing at ($x, $y): $crossings")
        val slowCycle = arrivals(32, 184)
        val fastCycle = arrivals(56, 184)
        assertTrue(slowCycle.size >= 3 && fastCycle.size >= 3)
        assertEquals(64, (slowCycle[2] - slowCycle[1]) - (fastCycle[2] - fastCycle[1]), "80 vs 16 frames of idle time")
        assertEquals(8, arrivals(32, 168)[1] - slowCycle[1], "Fune shoots left at 2 px/frame")
        val nearHeight = arrivals(132, 60)
        assertTrue(nearHeight.none { it in 120..299 } && nearHeight.any { it >= 300 })
        val nearStart = nearHeight.first { it >= 300 }
        assertEquals(8, arrivals(132, 72).first { it > nearStart } - nearStart, "Namihe shoots right at 1.5 px/frame")
    }

    @Test
    fun `Yapping Maw lunges from its mount when Samus enters the configured range`() {
        var frame = 0
        val (floor, ceiling) = recordPreBowling(520, observeFrame = { core ->
            // In the middle phase Samus is inside the floor Maw's detection range but beyond
            // its neck, so it cannot pull her into the ceiling Maw's shorter range.
            val x = if (frame < 360) 240 else 176
            val y = if (frame < 160) 40 else 128
            core.holdSamusAt(x, y)
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xE7BF, 144, 152)
            addEnemy(0xE7BF, 144, 104)
            workingEnemies.last().let { updateEnemy(it, PlacementOrientation.YAPPING_MAW.apply(it, 0).copy(extra2 = 48)) }
        }
        assertTrue(floor.slice(165..355).any { it.x > 160 && it.y < 152 }, "Floor Maw should lunge up toward Samus at its 112 px setting")
        assertTrue(ceiling.slice(165..355).all { it == Position(144, 104) }, "Ceiling Maw should wait outside its 48 px range")
        assertTrue(ceiling.drop(360).any { it.x > 152 && it.y > 112 }, "Ceiling Maw should lunge down toward Samus")
    }

    @Test
    fun `Zeb and Zebbo wait below Samus then rise dash toward her and return to their pipe`() {
        var frame = 0
        val (zeb, zebbo) = recordPreBowling(265, observeFrame = { core ->
            if (frame == 25) {
                assertEquals(0x100, core.word(0x0F86) and 0x100, "Zeb waits hidden")
                assertEquals(0, core.word(0x0FC6) and 0x100, "Zebbo was set to visible on entry")
            }
            // Move Samus to the upper corridor after launch, clear of the flyers and the exit doors.
            core.holdSamusAt(128, if (frame in 40..75) 120 else 24)
            if (frame == 264) assertEquals(0x968F, core.word(0x079B))
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xF193, 96, 152)
            addEnemy(0xF1D3, 160, 152)
            workingEnemies.last().let { updateEnemy(it, EnemyPlacementFlag.ENTRY.apply(it, 0)) }
        }
        for ((trace, start, step) in listOf(Triple(zeb, 96, 2), Triple(zebbo, 160, -2))) {
            val origin = Position(start, 152)
            assertTrue(trace.take(40).all { it == origin })
            val launch = trace.indexOfFirst { it.x != start }
            assertTrue(launch > 40 && trace[launch].y < 120)
            assertEquals(step * 8, trace[launch + 8].x - trace[launch].x)
            val edge = trace.indexOfFirst { abs(it.x - start) > 120 }
            assertTrue(edge > launch && trace.drop(edge + 1).contains(origin), "The escaped flyer should return to $origin")
        }
    }

    @Test
    fun `Gamet swarm waits for Samus then launches five staggered dashes in formation`() {
        var frame = 0
        val traces = recordPreBowling(240, observeFrame = { core ->
            when (frame) {
                in 0..39 -> core.holdSamusAt(160, 120) // Exactly 48 px away, outside the trigger.
                in 40..69 -> core.holdSamusAt(140, 176) // Inside the horizontal range, but below the pipe.
                in 70..125 -> core.holdSamusAt(140, 120)
                else -> core.holdSamusAt(200, 32)
            }
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xF213, 112, 152)
        }
        assertEquals(5, traces.size)
        val launches = traces.map { trace ->
            assertTrue(trace.take(70).all { it == Position(112, 152) })
            val first = trace.indexOfFirst { it.x != 112 }
            assertTrue(first in 71 until trace.size - 8, "Each member must launch")
            assertEquals(24, trace[first + 8].x - trace[first].x, "Default dash speed is 3 px/frame")
            first
        }
        assertEquals(5, launches.distinct().size)
        val heights = traces.mapIndexed { i, trace -> trace[launches[i]].y }
        assertEquals(listOf(0, -16, -32, 16, 32), heights.map { it - heights.first() })
    }

    @Test
    fun `Geegas wait for Samus on the selected side then fly and dip at the chosen horizontal speed`() {
        var frame = 0
        val (right, left) = recordPreBowling(345, observeFrame = { core ->
            core.holdSamusAt(if (frame < 180) 212 else 40, if (frame < 45) 200 else 120)
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            repeat(2) { addEnemy(0xF253, 120, 120) }
            workingEnemies.last().let {
                updateEnemy(it, PlacementSpeed.GEEGA.apply(PlacementOrientation.GEEGA.apply(it, 1), 24))
            }
        }
        val origin = Position(120, 120)
        assertTrue(right.take(45).all { it == origin } && left.take(180).all { it == origin })
        val r = right.indexOfFirst { it.x > origin.x }
        val l = left.indexOfFirst { it.x < origin.x }
        assertTrue(r in 46..100 && l in 181..240)
        assertEquals(16, right[r + 8].x - right[r].x)
        assertEquals(-12, left[l + 8].x - left[l].x)
        assertTrue(right.drop(r).any { it.y > 128 } && left.drop(l).any { it.y > 128 })
    }

    @Test
    fun `pipe flyer defeat setting controls which Zeb returns after a beam kill`() {
        var frame = 0
        var sawRespawnSlot = false
        recordPreBowling(600, observeFrame = { core ->
            core.holdSamusAt(72, 134)
            if (core.word(0x0FB8) == 0xDAFF) sawRespawnSlot = true
            core.shootRight(!sawRespawnSlot && frame % 16 == 0)
            if (frame == 599) {
                assertTrue(sawRespawnSlot, "Expected the native respawn placeholder after the second Zeb was hit")
                assertEquals(0, core.word(0x0F78), "The first Zeb stays defeated")
                assertEquals(0xF193, core.word(0x0FB8), "The second Zeb respawns")
                assertEquals(160, core.word(0x0FBA))
            }
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xF193, 120, 128)
            workingEnemies.last().let { updateEnemy(it, EnemyPlacementFlag.DEFEAT.apply(EnemyPlacementFlag.ENTRY.apply(it, 0), 0)) }
            addEnemy(0xF193, 160, 128)
            workingEnemies.last().let { updateEnemy(it, EnemyPlacementFlag.ENTRY.apply(it, 0)) }
        }
    }

    @Test
    fun `the three fly variants remain active together with their native placement defaults`() {
        recordRoom(0x95FF, 0x948C, 1, 0, 80, observeFrame = { core ->
            core.holdSamusAt(48, 32)
            for ((slot, id) in listOf(0xD0FF, 0xD13F, 0xD17F).withIndex()) {
                assertEquals(id, core.word(0x0F78 + slot * 0x40))
                assertTrue(core.word(0x0FB2 + slot * 0x40) in setOf(0xB14E, 0xB17C, 0xB1AA, 0xB1D2))
            }
        }) {
            assertTrue(workingEnemies.isEmpty())
            for (id in listOf(0xD0FF, 0xD13F, 0xD17F)) {
                addEnemy(id, 192, 120)
                assertEquals(id, workingEnemies.last().id, statusMessage)
            }
            assertEquals(3, workingEnemies.size)
        }
    }

    @Test
    fun `all three fly defaults circle at the exact trigger boundary then swoop and retreat`() {
        val idleFunctions = setOf(0xB14E, 0xB17C)
        for (id in listOf(0xD0FF, 0xD13F, 0xD17F)) {
            val seenIdle = mutableSetOf<Int>()
            val phases = mutableSetOf<Int>()
            var frame = 0
            val trace = recordPreBowling(180, observeFrame = { core ->
                val function = core.word(0x0FB2)
                phases += function
                if (frame in 1..40) {
                    assertTrue(function in idleFunctions, "${id.toString(16)} frame $frame state=${function.toString(16)}")
                    seenIdle += function
                }
                // Observe each completed move, then place Samus at the boundary for the next AI check.
                if (frame < 40) core.holdSamusAt(core.word(0x0F7A) - 112, 32)
                if (frame == 40) core.holdSamusAt(core.word(0x0F7A) - 111, 32)
                frame++
            }) {
                removeEnemy(workingEnemies.single())
                addEnemy(id, 192, 120)
            }.single()
            assertEquals(idleFunctions, seenIdle)
            assertTrue(trace.take(40).distinct().size > 8, "Idle circles should animate movement")
            assertTrue(phases.containsAll(setOf(0xB1AA, 0xB1D2)), "${id.toString(16)} must both attack and retreat")
            assertTrue(trace.drop(40).minOf { it.y } < 80, "The swoop passes through the solid ceiling")
        }
    }

    @Test
    fun `Fireflea circles match the native path at every starting point and in both directions`() {
        val parser = TestRomHelper.requireRomParser()
        val entries = mutableListOf<RomParser.EnemyEntry>()
        val ticks = IntArray(16) { -1 }
        val angles = IntArray(16)
        val measured = IntArray(16)
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 360, observeFrame = { core ->
            core.holdSamusAt(400, 400)
            for ((i, entry) in entries.withIndex()) {
                val slot = i * 0x40
                val step = if (entry.extra2 and 1 == 0) -256 else 256
                val tick = core.word(0x0FA4 + slot)
                val angle = core.word(0x0FAE + slot)
                if (ticks[i] >= 0 && tick != ticks[i]) {
                    assertEquals((angles[i] + step * ((tick - ticks[i]) and 0xFFFF)) and 0xFFFF, angle)
                    measured[i]++
                }
                ticks[i] = tick; angles[i] = angle
                val offset = assertNotNull(FirefleaFlight.offset(entry, parser, ((angle - step) and 0xFFFF) ushr 8))
                assertEquals(entry.x + offset.x, core.word(0x0F7A + slot), "X of circle $i")
                assertEquals(entry.y + offset.y, core.word(0x0F7E + slot), "Y of circle $i")
            }
        }) {
            for (direction in 0..1) for (phase in FirefleaFlight.startingPoints.keys) {
                addEnemy(0xD6BF, 128 + direction * 192, 128)
                val current = workingEnemies.last()
                val placed = current.copy(properties = 0x2800, extra2 = (phase shl 8) or 2 or direction)
                updateEnemy(current, placed)
                entries += placed
            }
        }
        assertTrue(measured.all { it > 100 }, "Measured native updates: ${measured.toList()}")
        val guide = assertNotNull(FirefleaFlight.preview(entries.first(), parser))
        val expected = guide.points.map { Position(it.x - entries.first().x, it.y - entries.first().y) }.toSet()
        // With 16 actors the game can lag. Combine the staggered starting phases to cover the full path.
        for (direction in 0..1) {
            val observed = (direction * 8 until direction * 8 + 8).flatMap { i ->
                traces[i].map { Position(it.x - entries[i].x, it.y - entries[i].y) }
            }.toSet()
            assertEquals(expected, observed, "Complete native orbit in direction $direction")
        }
    }

    @Test
    fun `Fireflea vertical paths reverse at their selected radii and cross solid tiles at the selected speed`() {
        val settings = listOf(4 to 0, 8 to 2, 16 to 4, 32 to 7)
        val traces = recordRoom(0x95FF, 0x948C, 1, 0, 450, observeFrame = { core -> core.holdSamusAt(400, 400) }) {
            for (direction in 0..1) for ((speed, radius) in settings) {
                val x = 64 + settings.indexOf(speed to radius) * 64
                setTileProperties(x / 16, 8, 8, 0)
                addEnemy(0xD6BF, x, 128)
                workingEnemies.last().let { updateEnemy(it, it.copy(properties = 0x2800, extra2 = 0xBD90 or direction,
                    extra3 = (radius shl 8) or speed)) }
            }
            addEnemy(0xD6BF, 384, 128)
            workingEnemies.last().let { updateEnemy(it, it.copy(properties = 0x2800, extra2 = 0, extra3 = 0x0200)) }
        }
        for (i in 0..7) {
            val (speed, radiusIndex) = settings[i % 4]
            val radius = (radiusIndex + 1) * 8
            val trace = traces[i]
            assertTrue(trace.all { it.x == 64 + (i % 4) * 64 })
            val steps = trace.zipWithNext { a, b -> b.y - a.y }
            assertTrue(steps.any { it < 0 } && steps.any { it > 0 })
            assertTrue(steps.all { kotlin.math.abs(it) <= (speed + 15) / 16 })
            assertTrue(trace.minOf { it.y } in (128 - radius - 2)..(128 - radius))
            assertTrue(trace.maxOf { it.y } in (128 + radius)..(128 + radius + 2))
        }
        assertEquals(setOf(Position(384, 128)), traces.last().toSet())
    }

    @Test
    fun `Koma face blocks require Morph Ball and the selected side then turn once inside their trigger range`() {
        for (side in 0..1) {
            val active = mutableListOf<Int>()
            var finalMap = 0
            var frame = 0
            val sign = if (side == 0) -1 else 1
            val traces = recordRoom(0x968F, 0x9461, 1, 1, 220,
                beforeEntry = { core -> core.writeWram(0x09A4, byteArrayOf(0, 0)) }, observeFrame = { core ->
                    active += core.word(0x0FA8)
                    finalMap = core.word(0x0F8E)
                    if (frame == 20) core.writeWram(0x09A4, byteArrayOf(4, 0))
                    val (x, y) = when {
                        frame < 20 -> 128 + sign * 32 to 80 // Nearby, before Morph Ball.
                        frame < 40 -> 128 - sign * 32 to 80 // Wrong side, after Morph Ball.
                        frame < 60 -> 128 + sign * 64 to 80 // Exactly at the X limit.
                        frame < 80 -> 128 + sign * 32 to 144 // Exactly at the Y limit.
                        frame < 170 -> 128 + sign * 32 to 80
                        else -> 128 - sign * 96 to 176 // Does not turn back after activation.
                    }
                    core.holdSamusAt(x, y)
                    frame++
                }) {
                removeEnemy(workingEnemies.single())
                addEnemy(0xEA7F, 128, 80)
                workingEnemies.single().let { updateEnemy(it, it.copy(extra3 = side)) }
            }
            assertTrue(active.take(81).all { it == 0 }, "Side $side waited through the excluded regions: $active")
            assertTrue(active.takeLast(100).all { it == 1 })
            assertEquals(if (side == 0) 0xE958 else 0xE984, finalMap)
            assertEquals(setOf(Position(128, 80)), traces.single().toSet())
        }
    }

    @Test
    fun `Kihunters of all three colors fly with attached wings then swoop toward Samus below`() {
        for (id in KihunterPlacement.bodies) {
            val states = mutableListOf<Int>()
            var frame = 0
            val traces = recordPreBowling(360, observeFrame = { core ->
                states += core.word(0x0FA8)
                assertEquals(core.word(0x0F96), core.word(0x0FD6), "Wings inherit body palette")
                assertEquals(core.word(0x0F98), core.word(0x0FD8), "Wings inherit body tile offset")
                core.holdSamusAt(if (frame++ < 45) 400 else core.word(0x0F7A), 176)
            }) {
                removeEnemy(workingEnemies.single())
                for (y in 2..13) for (x in 2..13) {
                    setTileProperties(x, y, if (y == 13 || x == 2 || x == 13) 8 else 0, 0)
                }
                addEnemy(id, 128, 80)
                addEnemy(0xD47F, 64, 32, initParam = 0, properties = 0x2000)
            }
            assertTrue(states.take(45).all { it == 0xF268 }, "Stays in idle flight until Samus is below and nearby: $states")
            assertTrue(0xF3B8 in states, "Enters the native swoop")
            assertEquals(traces[0], traces[1])
            assertTrue(traces[0].take(45).map { it.x }.distinct().size > 20)
            assertTrue(traces[0].any { it.y > 112 })
            assertEquals(setOf(Position(64, 32)), traces.last().toSet())
        }
    }

    @Test
    fun `wingless Kihunters land hop and spit acid while their reserved wing slot leaves the neighbor intact`() {
        for (id in KihunterPlacement.bodies) {
            val states = mutableSetOf<Int>()
            var acid = false
            var wingsHidden = true
            val traces = recordRoom(0x968F, 0x9461, 1, 1, 600, deletedOnEntry = setOf(1), observeFrame = { core ->
                states += core.word(0x0FA8)
                wingsHidden = wingsHidden && (core.word(0x0FC6) and 0x0200 != 0 || core.word(0x0FB8) == 0)
                for (i in 0 until 18) if (core.word(0x1997 + i * 2) in setOf(0xCF18, 0xCF26)) acid = true
                core.holdSamusAt(core.word(0x0F7A) + 80, 64)
            }) {
                removeEnemy(workingEnemies.single())
                for (y in 2..13) for (x in 2..13) {
                    setTileProperties(x, y, if (y == 13 || x == 2 || x == 13) 8 else 0, 0)
                }
                addEnemy(id, 128, 80)
                workingEnemies.first().let { updateEnemy(it, KihunterPlacement.withForm(it, 1)) }
                addEnemy(0xD47F, 64, 32, initParam = 0, properties = 0x2000)
            }
            assertTrue(wingsHidden)
            assertTrue(0xF5F0 in states, "Enters native hop: $states")
            assertTrue(acid, "Fires native acid spit: $states")
            val steps = traces.first().zipWithNext { a, b -> b.y - a.y }
            assertTrue(steps.any { it < 0 } && steps.any { it > 0 }, "Falls and jumps: $id")
            assertEquals(setOf(Position(64, 32)), traces.last().toSet())
        }
    }

    @Test
    fun `Yards follow all eight starting paths at their native crawl speed`() {
        val functions = listOf(0xCFCE, 0xCFE5, 0xCFFC, 0xCFB7, 0xCFEB, 0xCFBD, 0xCFA6, 0xCFD4)
        val firstTicks = IntArray(8) { -1 }
        val starts = IntArray(8)
        val measured = BooleanArray(8)
        val traces = recordRoom(roomId = 0x95FF, sourceRoom = 0x948C, doorIndex = 1, killCount = 0,
            frameCount = 240, observeFrame = { core ->
                // Keep Samus more than 96 px below the snails so they keep crawling.
                core.holdSamusAt(400, 400)
                for (path in 0..7) {
                    val slot = path * 0x40
                    if (measured[path] || core.word(0x0FB2 + slot) != functions[path] || core.word(0x7810 + slot) != 0) continue
                    val tick = core.word(0x0FA4 + slot)
                    val position = if (path < 4) core.word(0x0F7E + slot) else core.word(0x0F7A + slot)
                    val fraction = if (path < 4) core.word(0x0F80 + slot) else core.word(0x0F7C + slot)
                    val fixed = (position shl 16) or fraction
                    if (firstTicks[path] < 0) {
                        firstTicks[path] = tick
                        starts[path] = fixed
                    } else if (((tick - firstTicks[path]) and 0xFFFF) == 16) {
                        val sign = if (path in listOf(0, 2, 4, 6)) -1 else 1
                        assertEquals(sign * 8 * 65536, fixed - starts[path], "Path $path at 0.5 px/frame")
                        measured[path] = true
                    }
                }
            }) {
            for (y in 2..13) for (x in 3..14) {
                setTileProperties(x, y, if (y == 2 || y == 13 || x == 3 || x == 14) 8 else 0, 0)
            }
            for (path in 0..7) {
                val x = when (path) { 0, 1 -> 72; 2, 3 -> 216; else -> 144 }
                val y = when (path) { 4, 5 -> 56; 6, 7 -> 200; else -> 128 }
                addEnemy(0xDBBF, x, y)
                workingEnemies.last().let { updateEnemy(it, it.copy(initParam = path, properties = 0xA800)) }
            }
            addEnemy(0xDBBF, 160, 200)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = 31, properties = 0xA800)) }
        }
        assertTrue(measured.all { it }, "Measured paths ${measured.toList()}")
        assertEquals(setOf(Position(160, 200)), traces.last().toSet())
    }

    @Test
    fun `Hibashi pairs repeat at the selected pause with damage bounds matching the editor guide`() {
        val parser = TestRomHelper.requireRomParser()
        val pauses = listOf(80, 0, 0xFFFF)
        val intervals = List(3) { mutableListOf<Int>() }
        val inactiveAt = IntArray(3) { -1 }
        val minTop = IntArray(3) { Int.MAX_VALUE }
        val maxBottom = IntArray(3) { Int.MIN_VALUE }
        val firstActive = BooleanArray(3)
        var frame = 0
        val traces = recordPreBowling(700, observeFrame = { core ->
            core.holdSamusAt(208, 32)
            for (i in pauses.indices) {
                val body = i * 0x80
                val state = core.word(0x0FA8 + body)
                val tick = core.word(0x0FA4 + body)
                if (frame == 0) firstActive[i] = state == 0x9062
                if (state == 0x902F && inactiveAt[i] < 0) inactiveAt[i] = tick
                if (state == 0x9062 && inactiveAt[i] >= 0) {
                    intervals[i] += (tick - inactiveAt[i]) and 0xFFFF
                    inactiveAt[i] = -1
                }
                val hitbox = body + 0x40
                if (core.word(0x0F82 + hitbox) == 8 && core.word(0x0F86 + hitbox) and 0x0400 == 0) {
                    val y = core.word(0x0F7E + hitbox)
                    val radius = core.word(0x0F84 + hitbox)
                    minTop[i] = minOf(minTop[i], y - radius)
                    maxBottom[i] = maxOf(maxBottom[i], y + radius)
                }
            }
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            for ((i, pause) in pauses.withIndex()) {
                addEnemy(0xE07F, 80 + i * 48, 176)
                workingEnemies[workingEnemies.lastIndex - 1].let { updateEnemy(it, it.copy(extra2 = pause)) }
            }
            addEnemy(0xD47F, 64, 32, initParam = 0, properties = 0x2000)
        }
        assertTrue(firstActive.all { it }, "Every pillar starts its first burst on entry")
        for (i in pauses.indices) {
            assertTrue(intervals[i].size >= 3)
            assertEquals(setOf(if (i == 0) 81 else 1), intervals[i].toSet())
            val guide = assertNotNull(HibashiPillar.damageArea(newEnemyPlacement(0xE07F, 80 + i * 48, 176, 256), parser)).bounds
            assertEquals(guide.top, minTop[i])
            assertEquals(guide.bottom, maxBottom[i])
            assertTrue(traces[i * 2].all { it == Position(80 + i * 48, 176) })
        }
        assertTrue(traces.last().all { it == Position(64, 32) })
    }

    @Test
    fun `Kago breaks on the selected beam hit and releases one bug for each hit`() {
        for (hits in listOf(1, 3, 11)) {
            val occupied = BooleanArray(18)
            var bugs = 0
            var frame = 0
            var finalId = 0
            var neighborId = 0
            val traces = recordPreBowling(400, observeFrame = { core ->
                finalId = core.word(0x0F78)
                neighborId = core.word(0x0FB8)
                for (i in occupied.indices) {
                    val active = core.word(0x1997 + i * 2) == 0xD02E
                    if (active && !occupied[i]) bugs++
                    occupied[i] = active
                }
                core.holdSamusAt(56, 128)
                core.shootRight(finalId != 0 && frame++ % 20 == 8)
            }) {
                removeEnemy(workingEnemies.single())
                for (y in 3..10) for (x in 2..13) setTileProperties(x, y, if (y == 10) 8 else 0, 0)
                addEnemy(0xE7FF, 128, 128)
                workingEnemies.single().let { updateEnemy(it, it.copy(extra2 = hits - 1)) }
                addEnemy(0xD47F, 64, 48, initParam = 0, properties = 0x2000)
            }
            assertEquals(0, finalId, "Kago breaks after $hits hits")
            assertEquals(hits, bugs)
            assertEquals(0xD47F, neighborId)
            assertTrue(traces.last().all { it == Position(64, 48) })
        }
    }

    @Test
    fun `Metarees launch inside the native band and set dive speed from Samus height`() {
        val states = List(2) { mutableListOf<Int>() }
        val particles = mutableSetOf<Int>()
        val nativeParticles = setOf(0x8BFA, 0x8C08, 0x8C16, 0x8C24)
        val velocities = IntArray(2)
        var frame = 0
        val traces = recordRoom(roomId = 0x95FF, sourceRoom = 0x948C, doorIndex = 1, killCount = 0,
            frameCount = 180, observeFrame = { core ->
                for (i in states.indices) {
                    val state = core.word(0x0FAA + 0x40 * i)
                    if (states[i].lastOrNull() == 0x8987 && state == 0x89D4) {
                        val startY = listOf(48, 96)[i]
                        velocities[i] = core.word(0x0FB2 + 0x40 * i)
                        assertEquals(((core.word(0x0AFA) - startY) / 24 and 0xFF) + 4, velocities[i])
                    }
                    states[i] += state
                }
                for (i in 0 until 18) {
                    val id = core.word(0x1997 + i * 2)
                    if (id in nativeParticles) particles += id
                }
                core.holdSamusAt(if (frame++ < 20) 56 else 57, 168)
            }) {
            for (y in 2..13) for (x in 3..18) setTileProperties(x, y, if (y == 13) 8 else 0, 0)
            addEnemy(0xD67F, 128, 48)
            addEnemy(0xD67F, 128, 96)
        }
        assertEquals(listOf(9, 7), velocities.toList())
        for (i in traces.indices) {
            assertTrue(states[i].take(21).all { it == 0x8987 }, "Exactly 72 px away stays idle")
            assertTrue(0x89D4 in states[i] && 0x89F3 in states[i] && 0x8A5C in states[i])
            assertTrue(traces[i].zipWithNext().any { (a, b) -> b.x == a.x - 2 && b.y == a.y + velocities[i] })
        }
        assertEquals(nativeParticles, particles)
    }

    @Test
    fun `Trippers and Suspensor Platforms travel both ways at the selected horizontal speed`() {
        val traces = recordPreBowling(450, observeFrame = { core -> core.holdSamusAt(208, 176) }) {
            removeEnemy(workingEnemies.single())
            for (y in 2..14) for (x in 2..13) {
                setTileProperties(x, y, if (x == 2 || x == 13 || y == 14) 8 else 0, 0)
            }
            for ((species, id) in listOf(0xD7FF, 0xD83F).withIndex()) for (variant in 0..2) {
                addEnemy(id, 128, 64 + 32 * species)
                workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = if (variant == 1) 1 else 0,
                    extra3 = if (variant == 2) 0 else 16)) }
            }
        }
        for (slot in listOf(0, 3)) {
            val (left, right, still) = traces.drop(slot)
            assertTrue(left[8].x < left.first().x && right[8].x > right.first().x)
            for (trace in listOf(left, right)) {
                val steps = trace.zipWithNext { a, b -> b.x - a.x }
                assertTrue(1 in steps && -1 in steps)
                assertEquals(64, trace.minOf { it.x })
                assertEquals(192, trace.maxOf { it.x })
                assertEquals(1, trace.map { it.y }.distinct().size)
            }
            assertEquals(setOf(Position(128, if (slot == 0) 64 else 96)), still.toSet())
        }
    }

    @Test
    fun `rideable platforms sink at their vertical cap then rise back after Samus steps off`() {
        val parser = TestRomHelper.requireRomParser()
        for (id in listOf(0xD7FF, 0xD83F)) {
            val depths = mutableListOf<Int>()
            for (cap in listOf(0, 16, 40)) {
                var frame = 0
                var riddenFrames = 0
                var capTick: Int? = null
                var capY = 0
                var measured = cap == 0
                val trace = recordPreBowling(450, observeFrame = { core ->
                    if (core.word(0x7800) == 1) riddenFrames++
                    if (!measured && core.word(0x0FB2) == cap && core.word(0x7800) == 1) {
                        val tick = core.word(0x0FA4)
                        val y = (core.word(0x0F7E) shl 16) or core.word(0x0F80)
                        if (capTick == null) {
                            capTick = tick
                            capY = y
                        } else if ((tick - capTick!!) and 0xFFFF == 16) {
                            val table = parser.snesToPc(0xA3838F) + cap * 8
                            val speed = (parser.readUInt16At(table + 2) shl 16) or parser.readUInt16At(table)
                            assertEquals(speed * 16, y - capY, "Sixteen AI updates at the selected vertical cap")
                            measured = true
                        }
                    }
                    if (frame++ in 20..109) {
                        core.holdSamusAt(128, core.word(0x0F7E) - core.word(0x0F84) - core.word(0x0B00))
                    } else core.holdSamusAt(208, 176)
                }) {
                    removeEnemy(workingEnemies.single())
                    for (y in 2..13) for (x in 2..13) setTileProperties(x, y, if (y == 13) 8 else 0, 0)
                    addEnemy(id, 128, 80)
                    workingEnemies.single().let { updateEnemy(it, it.copy(extra3 = cap shl 8)) }
                }.single()
                assertTrue(riddenFrames > 70, "Samus rides ${id.toString(16)} at cap $cap")
                assertTrue(measured, "Reached the native vertical cap")
                assertTrue(trace.all { it.x == 128 })
                assertTrue(trace.last().y in 77..80, "Returns to its starting height with native subpixel overshoot")
                if (cap == 0) assertEquals(setOf(Position(128, 80)), trace.toSet())
                depths += trace.maxOf { it.y }
            }
            assertTrue(depths[0] < depths[1] && depths[1] < depths[2], "The chosen caps produce different sink rates")
        }
    }

    @Test
    fun `Metroids and Mochtroids pursue beyond the camera only when enabled and stop at solid tiles`() {
        val traces = recordRoom(roomId = 0x95FF, sourceRoom = 0x948C, doorIndex = 1, killCount = 0,
            frameCount = 240, observeFrame = { core -> core.holdSamusAt(128, 80) }) {
            for (y in 16..25) for (x in 2..29) setTileProperties(x, y, if (y == 16) 8 else 0, 0)
            for (id in listOf(0xDD7F, 0xD8FF)) {
                addEnemy(id, 128, 352)
                addEnemy(id, 128, 352)
                workingEnemies.last().let { updateEnemy(it, EnemyPlacementFlag.ACTIVITY.apply(it, 1)) }
            }
        }
        for ((slot, radius) in listOf(0 to 10, 2 to 12)) {
            assertEquals(setOf(Position(128, 352)), traces[slot].toSet(), "Near-camera placement waits on the lower screen")
            val active = traces[slot + 1]
            assertTrue(active.last().y < active.first().y, "Off-screen placement pursues Samus")
            assertEquals(272 + radius, active.minOf { it.y }, "Cannot cross the ceiling at y=272")
        }
    }

    @Test
    fun `Metroid latches and Mochtroid drains energy when their pursuit reaches Samus`() {
        for (id in listOf(0xDD7F, 0xD8FF)) {
            var lastState = 0
            var contactFrames = 0
            var energy = 999
            val trace = recordRoom(roomId = 0x968F, sourceRoom = 0x9461, doorIndex = 1, killCount = 1,
                frameCount = 330, beforeEntry = { core ->
                    core.writeWram(0x09C2, byteArrayOf(0xE7.toByte(), 3))
                    core.writeWram(0x09C4, byteArrayOf(0xE7.toByte(), 3))
                }, observeFrame = { core ->
                    val state = core.word(0x0FB2)
                    // Mochtroid consumes and clears its touch state during AI, while the contact animation stays selected.
                    val touching = if (id == 0xDD7F) state == 2 else core.word(0x7802) == 0xA759
                    if (touching) contactFrames++
                    if (id == 0xDD7F && state == 2 && lastState == 2) {
                        assertEquals(core.word(0x0AF6), core.word(0x0F7A))
                        assertEquals(core.word(0x0AFA) - 8, core.word(0x0F7E))
                    }
                    lastState = state
                    energy = core.word(0x09C2)
                    core.holdSamusAt(128, 139)
                }) {
                removeEnemy(workingEnemies.single())
                for (y in 2..10) for (x in 2..13) setTileProperties(x, y, if (y == 10) 8 else 0, 0)
                addEnemy(id, 128, 80)
            }.single()
            assertTrue(trace.any { it.y > 96 }, "Pursues Samus from overhead")
            assertTrue(contactFrames > 80,
                "Contact for ${id.toString(16)} lasted $contactFrames frames, energy $energy, final position ${trace.last()}")
            assertTrue(energy in 1..998, "Contact drains energy")
        }
    }

    @Test
    fun `Metroid first ice hit respects the configured freeze threshold`() {
        for (threshold in listOf(0, 5, 45)) {
            val remaining = mutableListOf<Int>()
            var frozen = false
            var frame = 0
            recordRoom(roomId = 0x95FF, sourceRoom = 0x948C, doorIndex = 1, killCount = 0,
                frameCount = 160, beforeEntry = { core ->
                    core.writeWram(0x09A6, byteArrayOf(2, 0))
                    core.writeWram(0x09A8, byteArrayOf(2, 0))
                }, observeFrame = { core ->
                    val current = core.word(0x0FB6)
                    if (remaining.lastOrNull() != current) remaining += current
                    if (core.word(0x0F9E) != 0) frozen = true
                    core.holdSamusAt(56, 128)
                    core.shootRight(frame++ == 64)
                }) {
                // Leave time to shoot after the door entry animation releases Samus.
                for (y in 3..10) for (x in 2..29) setTileProperties(x, y, if (y == 10) 8 else 0, 0)
                addEnemy(0xDD7F, 400, 120)
                workingEnemies.single().let { updateEnemy(it, EnemyPlacementFlag.ACTIVITY.apply(it.copy(extra3 = threshold), 1)) }
            }
            assertEquals(threshold <= 30, frozen, "First ice hit at threshold $threshold, remaining values $remaining")
            val expected = when (threshold) {
                0 -> listOf(0)
                5 -> listOf(5, 0)
                else -> listOf(45, 15)
            }
            assertEquals(expected, remaining, "Pure ice beam hit contributes 30 damage")
        }
    }

    @Test
    fun `Work Robots use the selected inactive poses and only the power-aware variant patrols and fires`() {
        val poses = listOf(0, 1, 2)
        val idleMaps = listOf(0xD7E1, 0xD7C1, 0xD801)
        val laserIds = setOf(0xD2A6, 0xD2B4, 0xD2C2, 0xD2D0, 0xD2DE)
        for (powered in listOf(false, true)) {
            val maps = List(6) { mutableSetOf<Int>() }
            var fired = false
            val traces = recordRoom(roomId = 0x95FF, sourceRoom = 0x948C, doorIndex = 1, killCount = 0,
                frameCount = 900, beforeEntry = { core ->
                    // The native init tests bit 0 of the current area's boss byte.
                    core.writeWram(0xD828, byteArrayOf(if (powered) 1 else 0))
                }, observeFrame = { core ->
                    core.holdSamusAt(48, 64)
                    for (i in maps.indices) maps[i] += core.word(0x0F8E + i * 0x40)
                    for (i in 0 until 18) if (core.word(0x1997 + i * 2) in laserIds) fired = true
                }) {
                for (y in 3..12) for (x in 3..28) {
                    setTileProperties(x, y, if (y == 12 || x == 3 || x == 28) 8 else 0, 0)
                }
                for (id in listOf(0xE8FF, 0xE93F)) for (pose in poses) {
                    addEnemy(id, 128 + 64 * pose, 160)
                    workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = pose)) }
                }
            }
            for (i in 0..2) {
                val still = traces[i + 3]
                assertEquals(setOf(Position(128 + 64 * i, 160)), still.toSet())
                assertEquals(setOf(idleMaps[i]), maps[i + 3], "Deactivated variant retains its selected pose")
                if (powered) {
                    assertTrue(traces[i].distinctBy { it.x }.size > 8, "Powered robot patrols")
                } else {
                    assertEquals(still, traces[i])
                    assertEquals(setOf(idleMaps[i]), maps[i], "Power-aware variant uses its inactive pose")
                }
            }
            assertEquals(powered, fired, "Only powered robots emit lasers")
        }
    }

    @Test
    fun `Atomics chase on both axes at the selected speed regardless of spin and cross solid tiles`() {
        val initial = arrayOfNulls<Position>(4)
        var firstTick: Int? = null
        var measured = false
        var frame = 0
        val traces = recordPreBowling(160, observeFrame = { core ->
            core.holdSamusAt(if (frame++ < 80) 208 else 48, if (frame < 80) 176 else 48)
            val tick = core.word(0x0FA4)
            if (firstTick == null) firstTick = tick
            val elapsed = (tick - firstTick!!) and 0xFFFF
            if (!measured && (elapsed == 0 || elapsed == 16)) {
                for (i in initial.indices) {
                    val current = Position(core.word(0x0F7A + i * 0x40), core.word(0x0F7E + i * 0x40))
                    if (elapsed == 0) initial[i] = current
                    else {
                        val distance = listOf(8, 8, 16, 0)[i]
                        assertEquals(Position(initial[i]!!.x + distance, initial[i]!!.y + distance), current)
                    }
                }
                if (elapsed == 16) measured = true
            }
        }) {
            removeEnemy(workingEnemies.single())
            // Solid tiles lie across the chase path on both axes.
            for (y in 2..13) for (x in 2..13) {
                setTileProperties(x, y, if (x == 10 || y == 9) 8 else 0, 0)
            }
            for (spin in 0..3) {
                addEnemy(0xE9FF, 128, 112)
                workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = spin, extra3 = listOf(8, 8, 16, 0)[spin])) }
            }
        }
        assertTrue(measured)
        assertEquals(traces[0], traces[1], "Spin animations share the same chase behavior")
        assertTrue(traces[2].any { it.x > 176 && it.y > 160 }, "Passes through the solid row and column")
        for (trace in traces.take(3)) {
            assertTrue(trace.last().x < trace[80].x && trace.last().y < trace[80].y, "Turns toward Samus on both axes")
        }
        assertEquals(setOf(Position(128, 112)), traces[3].toSet(), "Stationary still has its selected spin")
    }

    @Test
    fun `Zoa waits at the launch boundary rises to Samus then flies on its chosen side and returns`() {
        val states = mutableListOf<Int>()
        var frame = 0
        var shooting = false
        var returned = false
        val trace = recordRoom(roomId = 0x95FF, sourceRoom = 0x948C, doorIndex = 1, killCount = 0,
            frameCount = 650, observeFrame = { core ->
                val state = core.word(0x0FB4)
                states += state
                if (state == 0xB4D6) shooting = true
                if (shooting && state == 0xB482) returned = true
                val samusX = when {
                    frame++ < 20 || returned -> 112
                    shooting -> 241
                    else -> 113
                }
                core.holdSamusAt(samusX, 80)
            }) {
            addEnemy(0xDA7F, 240, 144)
        }.single()
        assertTrue(states.take(21).all { it == 0xB482 }, "Exactly 128 px away keeps Zoa hidden")
        assertTrue(0xB4A8 in states && shooting && returned)
        val flightStart = states.indexOf(0xB4D6)
        assertEquals(80, trace[flightStart].y, "Rises to Samus's height")
        assertTrue(trace.drop(flightStart).zipWithNext().any { (a, b) -> b.x < a.x && b.y == a.y },
            "Keeps flying left after Samus moves to its right")
        assertEquals(Position(240, 144), trace.last(), "Returns to its placed point")
    }

    @Test
    fun `Holtz body and flames swoop toward Samus inside the trigger and recover at a ceiling`() {
        val states = mutableListOf<Int>()
        var frame = 0
        var flameFrames = 0
        val (body, flames, neighbor) = recordRoom(0x95FF, 0x948C, 1, 0, 650, observeFrame = { core ->
            states += core.word(0x0FB2)
            core.holdSamusAt(if (frame++ < 30) 160 else 161, 240)
            if (core.word(0x0F86 + 0x40) and 0x0100 == 0) {
                assertEquals(core.word(0x0F7A), core.word(0x0F7A + 0x40))
                assertEquals(core.word(0x0F7E) + 12, core.word(0x0F7E + 0x40))
                flameFrames++
            }
        }) {
            for (y in 2..12) for (x in 3..23) {
                setTileProperties(x, y, if (y == 2 || y == 12 || x == 3 || x == 23) 8 else 0, 0)
            }
            addEnemy(0xD33F, 272, 64)
            assertEquals(2, workingEnemies.size, statusMessage)
            val pair = enemyPlacementsNear(272, 64).single()
            editEnemyPlacement(pair, EnemyPlacementFlag.ACTIVITY.apply(pair.enemy, 1))
            addEnemy(0xD47F, 64, 48, initParam = 0, properties = 0x2000)
        }
        assertTrue(states.take(31).all { it == 0xC771 }, "Exactly 112 px away keeps Holtz idle")
        assertTrue(states.containsAll(listOf(0xC7BB, 0xC7D6, 0xC82D, 0xC888)), "Holtz must complete its swoop: ${states.toSet()}")
        assertTrue(states.dropWhile { it != 0xC888 }.any { it == 0xC771 }, "Recovers after reaching the ceiling")
        assertTrue(body.any { it.x < 272 && it.y > 64 })
        assertTrue(flameFrames > 50 && flames.distinct().size > 20)
        assertTrue(neighbor.all { it == Position(64, 48) })
    }

    @Test
    fun `Squeept native random jump heights match its guide and return to the launch point through solid tiles`() {
        val parser = TestRomHelper.requireRomParser()
        val jumps = assertNotNull(SqueeptLeap.jumps(parser))
        val byVelocity = jumps.associateBy { it.velocityWord }
        val measured = mutableSetOf<Int>()
        val velocities = mutableSetOf<Int>()
        var previousFunction = 0
        var expectedRise: Int? = null
        var minimumY = 240
        var flameFrames = 0
        val (body, flames, neighbor) = recordRoom(0x95FF, 0x948C, 1, 0, 1400, observeFrame = { core ->
            core.holdSamusAt(48, 32)
            val function = core.word(0x0FB2)
            val y = core.word(0x0F7E)
            if (function == 0xBF3E && previousFunction == 0xBF1A) {
                val jump = assertNotNull(byVelocity[core.word(0x0FAC)])
                velocities += jump.velocityWord
                expectedRise = jump.riseAtSubpixel(core.word(0x0F80))
                minimumY = y
                assertEquals(240, y, "Each jump starts from the placed launch point")
            }
            if (expectedRise != null) {
                minimumY = minOf(minimumY, y)
                if (function == 0xBF1A) {
                    assertEquals(expectedRise, 240 - minimumY)
                    measured += 240 - minimumY
                    expectedRise = null
                }
            }
            previousFunction = function
            if (core.word(0x0F86 + 0x40) and 0x0100 == 0) {
                assertEquals(160, core.word(0x0F7A + 0x40))
                assertEquals(y, core.word(0x0F7E + 0x40))
                flameFrames++
            }
        }) {
            for (x in 8..12) setTileProperties(x, 8, 8, 0)
            addEnemy(0xD2BF, 160, 240)
            assertEquals(2, workingEnemies.size, statusMessage)
            addEnemy(0xD47F, 64, 48, initParam = 0, properties = 0x2000)
        }
        assertEquals(byVelocity.keys, velocities, "All four native random launches were observed")
        assertTrue(measured.all { it in jumps.minOf { jump -> jump.minRise }..jumps.maxOf { jump -> jump.maxRise } })
        assertTrue(body.all { it.x == 160 })
        assertTrue(body.minOf { it.y } < 128, "The higher jumps pass through the solid row")
        assertTrue(flameFrames > 50 && flames.distinct().size > 20, "Flames follow the rising body")
        assertTrue(neighbor.all { it == Position(64, 48) })
    }

    @Test
    fun `Geruta body and flames swoop together inside the trigger and recover at the ceiling`() {
        val states = mutableListOf<Int>()
        var frame = 0
        var flameFrames = 0
        val offsets = mutableSetOf<Int>()
        val (body, flames, neighbor) = recordRoom(roomId = 0x95FF, sourceRoom = 0x948C, doorIndex = 1, killCount = 0,
            frameCount = 550, observeFrame = { core ->
                states += core.word(0x0FB2)
                core.holdSamusAt(if (frame++ < 30) 80 else 81, 160)
                if (core.word(0x0F86 + 0x40) and 0x0100 == 0) {
                    val offset = core.word(0x7804).toShort().toInt()
                    assertEquals(core.word(0x0F7A), core.word(0x0F7A + 0x40))
                    assertEquals(core.word(0x0F7E) + offset, core.word(0x0F7E + 0x40))
                    offsets += offset
                    flameFrames++
                }
            }) {
            for (y in 2..12) for (x in 3..23) {
                setTileProperties(x, y, if (y == 2 || y == 12 || x == 3 || x == 23) 8 else 0, 0)
            }
            addEnemy(0xD2FF, 272, 64)
            val pair = enemyPlacementsNear(272, 64).single()
            editEnemyPlacement(pair, EnemyPlacementFlag.ACTIVITY.apply(pair.enemy, 1))
            addEnemy(0xD47F, 64, 48, initParam = 0, properties = 0x2000)
        }
        assertTrue(states.take(31).all { it == 0xC2E7 }, "Exactly 192 px away leaves Geruta idle")
        assertTrue(0xC33F in states && 0xC361 in states && 0xC3B1 in states && 0xC406 in states,
            "Geruta phases ${states.groupingBy { it.toString(16) }.eachCount()}, body ${body.first()} to ${body.last()}")
        assertTrue(states.dropWhile { it != 0xC406 }.any { it == 0xC2E7 }, "Recovers after reaching the ceiling")
        assertTrue(body.any { it.x < 272 && it.y > 64 })
        assertTrue(flameFrames > 50 && offsets.size > 2, "Flames track both swoop animations")
        assertTrue(flames.distinct().size > 20)
        assertTrue(neighbor.all { it == Position(64, 48) })
    }

    @Test
    fun `Boulders use the sided trigger then roll or bounce from the placed Y`() {
        val states = List(3) { mutableListOf<Int>() }
        val finalIds = IntArray(3)
        var frame = 0
        val (roll, shatter, drop) = recordPreBowling(400, observeFrame = { core ->
            for (i in states.indices) {
                states[i] += core.word(0x0FA8 + i * 0x40)
                finalIds[i] = core.word(0x0F78 + i * 0x40)
            }
            when (frame++) {
                in 0..9 -> core.holdSamusAt(160, 64)  // Outside both drops at their right edge.
                in 10..19 -> core.holdSamusAt(144, 80) // Outside both at the bottom edge.
                in 20..29 -> core.holdSamusAt(144, 64) // Inside both, on the left/top edge of the shatter trigger.
                in 30..39 -> core.holdSamusAt(128, 144) // Start the ground roll at its left/top edge.
                else -> core.holdSamusAt(48, 64)
            }
        }) {
            removeEnemy(workingEnemies.single())
            for (y in 2..10) for (x in 1..14) {
                setTileProperties(x, y, if (y == 10 || x == 1 || x == 14) 8 else 0, 0)
            }
            addEnemy(0xDFBF, 128, 145)
            addEnemy(0xDFBF, 160, 128)
            workingEnemies.last().let { updateEnemy(it, it.copy(initParam = 16, extra2 = 0x0200, extra3 = 0x4010)) }
            addEnemy(0xDFBF, 64, 128)
            workingEnemies.last().let { updateEnemy(it, it.copy(initParam = 16, extra3 = 0x4060)) }
        }
        assertTrue(roll.take(30).all { it == Position(128, 144) })
        assertTrue(0x8942 in states[0] && roll.any { it.x > 144 })
        assertEquals(0, finalIds[0], "Ground roll breaks at the wall")
        for ((i, trace) in listOf(shatter, drop).withIndex()) {
            val ai = states[i + 1]
            assertTrue(ai.take(21).all { it == 0x879A }, "Wait outside the activation rectangle")
            assertEquals(64, trace.first().y)
            assertTrue(0x87ED in ai && 0x888B in ai)
            assertEquals(128, trace[ai.indexOf(0x8832)].y, "Initial bounce occurs at the stored Y")
        }
        assertTrue(shatter.any { it.x < 160 } && 0x8942 !in states[1])
        assertEquals(0, finalIds[1], "Shatters on the first ground collision after bouncing left")
        assertTrue(drop.any { it.x > 64 } && 0x8942 in states[2], "Bounces right and enters the roll")
    }

    @Test
    fun `Reo and Skree attack inside their horizontal ranges and can wake up off-screen`() {
        val states = List(6) { mutableListOf<Int>() }
        val fragments = mutableSetOf<Int>()
        val skreeParticles = setOf(0x8BC2, 0x8BD0, 0x8BDE, 0x8BEC)
        var frame = 0
        val traces = recordRoom(roomId = 0x95FF, sourceRoom = 0x948C, doorIndex = 1, killCount = 0,
            frameCount = 180, observeFrame = { core ->
                for (i in states.indices) states[i] += core.word(0x0FAA + i * 0x40)
                for (i in 0 until 18) {
                    val id = core.word(0x1997 + i * 2)
                    if (id in skreeParticles) fragments += id
                }
                // x=80 is exactly 160 px from Reo and 48 px from Skree. One step activates both.
                core.holdSamusAt(if (frame++ < 20) 80 else 81, 128)
            }) {
            // The Moat has a second screen below the camera. Give both sets the same flight space.
            for (top in listOf(2, 20)) for (row in 0..8) for (x in 3..17) {
                setTileProperties(x, top + row, if (row == 0 || row == 8) 8 else 0, 0)
            }
            for ((id, x) in listOf(0xD27F to 240, 0xDB7F to 128)) {
                addEnemy(id, x, 64)
                addEnemy(id, x, 352)
                addEnemy(id, x, 352)
                workingEnemies.last().let { updateEnemy(it, EnemyPlacementFlag.ACTIVITY.apply(it, 1)) }
            }
        }
        for ((slot, idle) in listOf(0 to 0xBBED, 3 to 0xC6D5)) {
            assertTrue(states[slot].take(21).all { it == idle }, "No attack at the exact range")
            assertTrue(states[slot + 1].all { it == idle }, "Near-camera placement waits on the lower screen")
            assertTrue(states[slot + 2].take(21).all { it == idle } && states[slot + 2].drop(21).any { it != idle },
                "Off-screen placement uses the same horizontal threshold")
        }
        assertTrue(traces[0].any { it.x < 240 && it.y > 64 }, "Reo swoops toward Samus")
        assertTrue(0xBCB7 in states[0] && 0xBC32 in states[0], "Reo climbs and recovers")
        assertTrue(states[0].dropWhile { it != 0xBC32 }.any { it == 0xBBED }, "Reo can attack again")
        assertTrue(0xC6F7 in states[3] && 0xC77F in states[3], "Skree winds up and burrows")
        assertTrue(traces[3].zipWithNext().any { (a, b) -> b.x == a.x - 1 && b.y == a.y + 6 })
        assertEquals(skreeParticles, fragments)
    }

    @Test
    fun `Dragon body and wings rise together and fire three times from the guided height on each side`() {
        val restY = 152
        val fireY = restY - assertNotNull(dragonFireballOffset(TestRomHelper.requireRomParser()))
        val shots = mutableListOf<Int>()
        val occupied = BooleanArray(18)
        val (body, wings, neighbor) = recordPreBowling(950, observeFrame = { core ->
            for (i in occupied.indices) {
                val offset = i * 2
                val active = core.word(0x1997 + offset) == 0xB5CB
                if (active && !occupied[i]) {
                    val y = core.word(0x1A93 + offset)
                    // The projectile may already have taken its first -3.75 px step this frame.
                    val launchY = when (val vy = core.word(0x1ADB + offset)) {
                        0xFC3F -> y
                        0xFC5F -> y + 4
                        else -> error("Unexpected initial fireball velocity $vy")
                    }
                    assertEquals(fireY, launchY)
                    shots += core.word(0x1AB7 + offset).toShort().toInt()
                }
                occupied[i] = active
            }
            core.holdSamusAt(if (shots.firstOrNull()?.let { it > 0 } == true) 48 else 208, 48)
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xD4BF, 128, restY)
            addEnemy(0xD47F, 64, 96, initParam = 0, properties = 0x2000)
        }
        assertEquals(body, wings)
        assertEquals(restY - 49, body.minOf { it.y })
        assertTrue(body.dropWhile { it.y != restY - 49 }.any { it.y == restY })
        assertTrue(neighbor.all { it == Position(64, 96) })
        assertTrue(shots.size >= 6, "Expected two volleys, got $shots")
        assertEquals(1, shots.take(3).distinct().size)
        assertEquals(List(3) { -shots.first() }, shots.drop(3).take(3))
    }

    @Test
    fun `Multiviola launch arrows match eight frames of flight and the fireballs turn on contact`() {
        val parser = TestRomHelper.requireRomParser()
        val settings = MultiviolaFlight.directions.keys.map { it to 2 } +
            listOf(0xB730 to 5, 0x80 to 2, 0xC0 to 2, 0x80 to 0, 0x60 to 0)
        val startX = IntArray(settings.size)
        val startY = IntArray(settings.size)
        val headings = mutableSetOf<Int>()
        val defaultSlot = settings.indexOf(0x60 to 2) * 0x40
        var firstTick: Int? = null
        var checked = false
        recordPreBowling(650, observeFrame = { core ->
            core.holdSamusAt(208, 32)
            headings += core.word(0x0FB4 + defaultSlot)
            // Several fireballs can cause lag frames. Measure eight actual AI updates.
            val tick = core.word(0x0FA4)
            if (firstTick == null) firstTick = tick
            val elapsed = (tick - firstTick!!) and 0xFFFF
            if (!checked && (elapsed == 0 || elapsed == 8)) for ((i, setting) in settings.withIndex()) {
                val slot = i * 0x40
                val x = (core.word(0x0F7A + slot) shl 16) or core.word(0x0F7C + slot)
                val y = (core.word(0x0F7E + slot) shl 16) or core.word(0x0F80 + slot)
                if (elapsed == 0) {
                    startX[i] = x
                    startY[i] = y
                } else {
                    val entry = RomParser.EnemyEntry(0xD1BF, 128, 112, 0, 0x2000, extra2 = setting.first, extra3 = setting.second)
                    val arrow = MultiviolaFlight.preview(entry, parser)
                    assertEquals(setting.first, core.word(0x0FB4 + slot), "Slot $i must still be in open flight")
                    assertEquals(arrow?.let { it.end.x - it.start.x } ?: 0, (x - startX[i]) shr 16, "X for $setting")
                    assertEquals(arrow?.let { it.end.y - it.start.y } ?: 0, (y - startY[i]) shr 16, "Y for $setting")
                }
            }
            if (elapsed == 8) checked = true
        }) {
            removeEnemy(workingEnemies.single())
            for (y in 1..14) for (x in 2..13) {
                val solid = y == 1 || y == 14 || x == 2 || x == 13
                setTileProperties(x, y, if (solid) 8 else 0, 0)
            }
            for ((angle, speed) in settings) {
                // Enemies start moving during the incoming door transition.
                addEnemy(0xD1BF, 128, if (speed == 5) 64 else 112)
                val enemy = workingEnemies.last()
                updateEnemy(enemy, enemy.copy(extra2 = angle, extra3 = speed))
            }
        }
        assertTrue(checked)
        assertEquals(setOf(0x60, 0x20, 0xA0, 0xE0), headings)
    }

    @Test
    fun `Bulls reach their selected straight flight speeds then brake and aim again`() {
        val settings = listOf(3 to 3, 0 to 0, 0 to 6, 0 to 7)
        val speeds = settings.map { mutableListOf<Int>() }
        val xPositions = settings.map { mutableListOf<Int>() }
        var frame = 0
        recordPreBowling(220, observeFrame = { core ->
            core.holdSamusAt(if (frame++ < 94) 232 else 24, 120)
            for (i in settings.indices) {
                val slot = 0x40 * i
                speeds[i] += core.word(0x0FAE + slot)
                xPositions[i] += (core.word(0x0F7A + slot) shl 16) or core.word(0x0F7C + slot)
            }
        }) {
            removeEnemy(workingEnemies.single())
            for ((pace, speed) in settings) {
                addEnemy(0xE97F, 32, 120)
                val bull = workingEnemies.last()
                updateEnemy(bull, bull.copy(extra2 = pace, extra3 = speed))
            }
        }
        for ((i, terminal) in listOf(1872, 1080, 2880, 2880).withIndex()) {
            val first = speeds[i].indexOf(24)
            val full = speeds[i].indexOf(terminal)
            val steps = listOf(12, 9, 15, 15)[i]
            val interval = if (i == 0) 6 else 3
            assertTrue(first >= 0 && full > first, "Slot $i never completed its charge")
            assertEquals((steps - 1) * interval, full - first)
            assertEquals(terminal * 127, xPositions[i][full + 1] - xPositions[i][full], "Straight flight in 16.16 pixels")
        }
        val peak = speeds.first().indexOf(1872)
        val braking = ((peak + 1) until speeds.first().size).filter { speeds.first()[it] < speeds.first()[it - 1] }
        assertTrue(braking.size >= 3)
        assertEquals(listOf(2, 2), braking.take(3).zipWithNext { a, b -> b - a })
        assertTrue(xPositions.first().drop(peak).zipWithNext().any { (a, b) -> b < a }, "Next charge aimed left")
    }

    @Test
    fun `Owtches patrol in the selected direction and burrow for the chosen time even at rest`() {
        val x = listOf(128, 96, 192)
        val radius = listOf(48, 16, 32)
        val waits = listOf(64, 32, 96)
        val underground = IntArray(x.size)
        val completed = IntArray(x.size)
        var frame = 0
        val traces = recordPreBowling(1600, observeFrame = { core ->
            core.holdSamusAt(208, 64)
            for (i in x.indices) {
                val slot = 0x40 * i
                if (frame == 0) {
                    assertEquals(x[i] - radius[i], core.word(0x7802 + slot))
                    assertEquals(x[i] + radius[i], core.word(0x7804 + slot))
                }
                if (core.word(0x0FB0 + slot) == 2) {
                    assertEquals(168, core.word(0x0F7E + slot))
                    underground[i]++
                } else if (underground[i] > 0) {
                    assertEquals(waits[i], underground[i], "Time underground in slot $i")
                    completed[i]++
                    underground[i] = 0
                }
            }
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            for ((i, position) in x.withIndex()) {
                addEnemy(0xD03F, position, 152)
                val owtch = workingEnemies.last()
                if (i == 1) updateEnemy(owtch, owtch.copy(extra2 = 0, extra3 = 0x0020))
                if (i == 2) updateEnemy(owtch, owtch.copy(extra2 = 0x0201, extra3 = 0x0100))
            }
        }
        assertTrue(traces[0].first { it.x != x[0] }.x > x[0])
        assertTrue(traces[1].first { it.x != x[1] }.x < x[1])
        assertTrue(traces[0].all { it.x in 79..176 })
        assertEquals(78 to 112, traces[1].minOf { it.x } to traces[1].maxOf { it.x })
        assertTrue(traces[2].all { it.x == x[2] })
        for ((i, trace) in traces.withIndex()) {
            assertTrue(completed[i] > 0, "Slot $i completed a burrow")
            assertTrue(trace.dropWhile { it.y != 168 }.any { it.y == 152 }, "Slot $i resurfaced")
        }
    }

    @Test
    fun `Rinka aims once at launch and returns to its placed point for the next ring`() {
        val origin = Position(128, 128)
        var launches = 0
        var moving = false
        var returned = false
        val trace = recordPreBowling(640, observeFrame = { core ->
            val inFlight = core.word(0x0FA8) == 0xB85B
            if (inFlight && !moving) launches++
            if (!inFlight && moving && core.word(0x0F7A) == origin.x && core.word(0x0F7E) == origin.y) returned = true
            moving = inFlight
            core.holdSamusAt(if (launches == 0) 200 else 48, origin.y)
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xD23F, origin.x, origin.y)
        }.single()
        assertTrue(trace.any { it.x > 216 }, "First ring keeps flying right after Samus moves left")
        assertTrue(returned && launches >= 2)
        assertTrue(trace.any { it.x < 80 }, "The next ring aims left")
    }

    @Test
    fun `arena Rinkas use a preferred free vent and find another when it is occupied`() {
        val preferred = Position(999, 38)
        val traces = recordRoom(roomId = 0xDD58, sourceRoom = 0xDDF3, doorIndex = 2, killCount = 0,
            frameCount = 4, observeFrame = {}) {
            val rinkas = workingEnemies.filter { it.id == 0xD23F }
            assertEquals(listOf(1, 2, 3), rinkas.map { it.extra2 })
            for (enemy in rinkas.take(2)) updateEnemy(enemy, enemy.copy(x = preferred.x, y = preferred.y))
        }
        assertEquals(preferred, traces[3].first())
        assertEquals(Position(999, 166), traces[4].first(), "Second Rinka uses the next free vent on screen")
    }

    @Test
    fun `Beetom checks horizontal lunge range at each decision and latches on contact`() {
        val expectedBranches = listOf(0xB82F, 0xB90F)
        var decisions = 0
        var checking = false
        var attached = false
        recordPreBowling(440, observeFrame = { core ->
            val function = core.word(0x0FAC)
            val x = core.word(0x0F7A)
            if (checking) {
                assertEquals(expectedBranches[decisions++], function)
                checking = false
            }
            if (decisions < 2) {
                val distance = if (decisions == 0) 96 else 95
                core.holdSamusAt(if (x < 128) x + distance else x - distance, 32)
                checking = function == 0xB814
            } else {
                core.holdSamusAt(x, core.word(0x0F7E))
                if (function == 0xBCF8 || function == 0xBD42) attached = true
            }
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xE87F, 128, 152)
        }
        assertEquals(2, decisions)
        assertTrue(attached)
    }

    @Test
    fun `only the Beetom set to respawn returns after a power bomb`() {
        var frame = 0
        var waiting = false
        recordPreBowling(640, observeFrame = { core ->
            core.holdSamusAt(48, 32)
            if (frame == 0) {
                // Supply one explosion to the native power bomb collision pass.
                core.writeWram(0x0CE2, byteArrayOf(120, 0))
                core.writeWram(0x0CE4, byteArrayOf(120, 0))
                core.writeWram(0x0CEA, byteArrayOf(0, 0xF0.toByte()))
            }
            if (frame == 1) core.writeWram(0x0CEA, byteArrayOf(0, 0))
            if (core.word(0x0FB8) == 0xDAFF) waiting = true
            if (frame++ == 639) {
                assertTrue(waiting, "Respawning Beetom passed through the native respawn placeholder")
                assertEquals(0, core.word(0x0F78))
                assertEquals(0xE87F, core.word(0x0FB8))
            }
        }) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xE87F, 104, 152)
            addEnemy(0xE87F, 152, 152)
            workingEnemies.last().let { updateEnemy(it, EnemyPlacementFlag.DEFEAT.apply(it, 1)) }
        }
    }

    @Test
    fun `Sbugs wait inside both trigger axes then follow the selected movement`() {
        // Leave room on both sides for the wandering path that collides with blocks.
        val origin = Position(128, 128)
        var frame = 0
        val paths = listOf(0, 0, 1, 2, 3, 4, 5, 6, 0)
        val traces = recordPreBowling(92, observeFrame = { core ->
            when (frame++) {
                in 0..19 -> core.holdSamusAt(origin.x + 16, origin.y)
                in 20..39 -> core.holdSamusAt(origin.x, origin.y + 16)
                in 40..49 -> core.holdSamusAt(origin.x + 15, origin.y)
                else -> core.holdSamusAt(origin.x - 40, origin.y)
            }
        }) {
            removeEnemy(workingEnemies.single())
            for ((i, path) in paths.withIndex()) {
                addEnemy(if (i == 1) 0xD8BF else 0xD87F, origin.x, origin.y)
                val enemy = workingEnemies.last()
                updateEnemy(enemy, enemy.copy(extra2 = if (i == 1) 0x4003 else 2,
                    extra3 = (path shl 8) or (if (i == paths.lastIndex) 0 else 16)))
            }
        }
        for (trace in traces) assertTrue(trace.take(40).all { it == origin }, "Either axis can keep the roach at rest")
        val straight = traces[0]
        assertEquals(setOf(origin.y), straight.map { it.y }.toSet())
        assertEquals(32, straight[65].x - straight[49].x)
        val alternate = traces[1]
        assertEquals(setOf(origin.x), alternate.map { it.x }.toSet())
        assertEquals(-48, alternate[65].y - alternate[49].y)
        val zigzag = traces[2].slice(46..78)
        assertTrue(zigzag.last().x > zigzag.first().x && zigzag.zipWithNext().any { (a, b) -> b.y > a.y } &&
            zigzag.zipWithNext().any { (a, b) -> b.y < a.y })
        assertTrue(traces[3][65].x > traces[3][50].x, "Continues toward Samus's position at activation")
        assertTrue(traces[7][65].x < traces[7][50].x, "Continues away from Samus's position at activation")
        for (i in 4..5) assertTrue(traces[i].drop(40).distinct().size > 5, "Wandering path ${paths[i]} moves")
        assertTrue(traces[6].drop(80).all { it == Position(191, origin.y) }, "One 32-frame burst, then wait again")
        assertTrue(traces.last().all { it == origin }, "Zero range stays idle")
    }

    @Test
    fun `Wrecked Ship sparks switch phases and emit falling projectiles at the configured interval`() {
        var frame = 0
        val steady = 0xE694
        val active = 0xE6B7
        val inactive = 0xE695
        val phases = mutableListOf<Pair<Int, Int>>()
        val randomPhases = mutableListOf<Pair<Int, Int>>()
        val drops = mutableListOf<Int>()
        var sawFallingSpark = false
        recordPreBowling(300, observeFrame = { core ->
            core.holdSamusAt(48, 40)
            assertEquals(steady, core.word(0x0FAA))
            for ((slot, changes) in listOf(1 to phases, 3 to randomPhases)) {
                val function = core.word(0x0FAA + slot * 0x40)
                if (function != changes.lastOrNull()?.second) changes += frame to function
            }
            if (core.word(0x0FB2 + 2 * 0x40) == 24) drops += frame
            if (!sawFallingSpark) sawFallingSpark = (0 until 18).any { slot ->
                val offset = 2 * slot
                core.word(0x1997 + offset) == 0xF498 && core.word(0x1A93 + offset) > 128
            }
            frame++
        }) {
            removeEnemy(workingEnemies.single())
            for ((i, mode) in listOf(0, 1, 2, 1).withIndex()) {
                addEnemy(0xEA3F, 80 + 32 * i, 112)
                val enemy = workingEnemies.last()
                val interval = when (i) { 2 -> 24; 3 -> 0x8123; else -> enemy.extra3 }
                updateEnemy(enemy, enemy.copy(extra2 = mode, extra3 = interval))
            }
        }
        assertTrue(phases.size >= 7)
        for ((a, b) in phases.drop(1).zipWithNext()) {
            assertEquals(if (a.second == active) inactive else active, b.second)
            assertEquals(if (a.second == active) 32 else 40, b.first - a.first)
        }
        val randomIntervals = randomPhases.drop(1).zipWithNext().map { (a, b) ->
            val interval = b.first - a.first
            assertTrue(interval in (if (a.second == active) 4..67 else 12..75))
            interval
        }
        assertTrue(randomIntervals.distinct().size >= 3)
        assertTrue(drops.size > 8 && drops.zipWithNext().all { (a, b) -> b - a == 24 })
        assertTrue(sawFallingSpark, "A falling spark projectile travelled below the emitter")
    }

    @Test
    fun `Choot glide guides match all five in-game paths and the configured jump delay`() {
        val parser = TestRomHelper.requireRomParser()
        val origin = Position(152, 168)
        var frame = 0
        val guides = mutableListOf<List<Position>>()
        val traces = recordPreBowling(420, observeFrame = { core ->
            core.holdSamusAt(if (frame++ < 40) 72 else 128, 24)
        }) {
            removeEnemy(workingEnemies.single())
            for ((i, pattern) in listOf(0, 1, 2, 3, 4, 0).withIndex()) {
                addEnemy(0xD3BF, origin.x, origin.y)
                val enemy = workingEnemies.last()
                val placed = enemy.copy(extra2 = (pattern shl 8) or 2, extra3 = if (i == 5) 16 else 0)
                updateEnemy(enemy, placed)
                guides += assertNotNull(ChootGlide.preview(placed, parser)).points.map { Position(it.x, it.y) }
            }
        }
        fun List<Position>.withoutHolds() = filterIndexed { i, p -> i == 0 || p != this[i - 1] }
        for ((i, trace) in traces.withIndex()) {
            assertTrue(trace.take(40).all { it == origin }, "Samus is exactly 80 px away")
            val expected = guides[i].withoutHolds()
            val sideStep = trace.indexOfFirst { it.x != origin.x }
            assertTrue(sideStep > 40 && trace.take(sideStep).minOf { it.y } <= expected.first().y)
            val glide = expected.dropWhile { it.x == origin.x }
            assertEquals(glide, trace.drop(sideStep).withoutHolds().take(glide.size), "Glide $i through landing")
        }
        assertEquals(16, traces.last().indexOfFirst { it != origin } - traces.first().indexOfFirst { it != origin })
    }

    @Test
    fun `Cacatacs patrol the selected radius and stationary Cacatacs still fire spikes`() {
        var firedUp = false
        var firedDown = false
        val (floor, ceiling, stationary) = recordPreBowling(900, observeFrame = { core ->
            core.holdSamusAt(176, 24)
            if (!firedUp || !firedDown) for (slot in 0 until 18) {
                val offset = slot * 2
                if (core.word(0x1997 + offset) != 0xDAFE) continue
                when (core.word(0x1AFF + offset)) {
                    2 -> if (core.word(0x1A4B + offset) == 48) firedUp = true
                    8 -> firedDown = true
                }
            }
        }) {
            removeEnemy(workingEnemies.single())
            for (entry in listOf(
                RomParser.EnemyEntry(0xCFFF, 120, 56, 0, 0x2000, extra2 = 0x0100, extra3 = 0x1000),
                RomParser.EnemyEntry(0xCFFF, 128, 56, 0, 0x2000, extra2 = 0x0001, extra3 = 0x2001),
                RomParser.EnemyEntry(0xCFFF, 48, 128, 0, 0x2000, extra2 = 0x0100, extra3 = 0x0001),
            )) {
                addEnemy(entry.id, entry.x, entry.y)
                updateEnemy(workingEnemies.last(), entry)
            }
        }
        assertTrue(floor.first { it.x != 120 }.x < 120)
        assertTrue(ceiling.first { it.x != 128 }.x > 128)
        assertEquals(103 to 136, floor.minOf { it.x } to floor.maxOf { it.x })
        assertEquals(62 to 192, ceiling.minOf { it.x } to ceiling.maxOf { it.x })
        assertTrue((floor + ceiling).all { it.y == 56 })
        assertEquals(setOf(Position(48, 128)), stationary.toSet())
        assertTrue(firedUp, "Stationary floor cactus fired upward")
        assertTrue(firedDown, "Ceiling cactus fired downward")
    }

    @Test
    fun `Skultera swim all four paths at the configured horizontal speed`() {
        val (wave, level, gentle, deep) = recordPreBowling(64) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xD6FF, 96, 40)
            addEnemy(0xD6FF, 160, 24)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = 0x0108, extra3 = SkulteraPath.LEVEL)) }
            for (path in listOf(SkulteraPath.GENTLE, SkulteraPath.DEEP)) {
                addEnemy(0xD6FF, 128, 44)
                workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = 0, extra3 = path)) }
            }
        }
        assertEquals(31, wave[31].x - wave.first().x)
        // The integer sine multiply peaks one pixel short of the configured radius.
        assertEquals(40 - 15, wave.minOf { it.y })
        assertEquals(44 - 7, gentle.minOf { it.y })
        assertEquals(44 - 31, deep.minOf { it.y })
        assertTrue((gentle + deep).all { it.x == 128 })
        assertTrue(level.first().x - level.last().x in 31..32)
        assertEquals(setOf(24), level.map { it.y }.toSet())
    }

    @Test
    fun `Sciser and Zero crawl at their native floor speeds`() {
        val (sciser, zero) = recordPreBowling(20) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xD77F, 96, 152)
            addEnemy(0xD7BF, 144, 152)
        }
        assertEquals(Position(12, 0), travelOver16Frames(sciser))
        assertEquals(Position(4, 0), travelOver16Frames(zero))
    }

    private fun travelOver16Frames(trace: List<Position>) =
        Position(trace[17].x - trace[1].x, trace[17].y - trace[1].y)

    @Test
    fun `Violas travel along all four starting paths`() {
        val traces = recordPreBowling(20) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xDABF, 112, 152)
            workingEnemies.last().let { updateEnemy(it, ViolaPath.apply(it, 3)) }
            addEnemy(0xDABF, 144, 104)
            workingEnemies.last().let { updateEnemy(it, ViolaPath.apply(it, 2)) }
            // The upper corridor has walls at x=31 and x=224.
            addEnemy(0xDABF, 40, 8)
            workingEnemies.last().let { updateEnemy(it, ViolaPath.apply(it, 0)) }
            addEnemy(0xDABF, 216, 8)
        }
        assertEquals(listOf(Position(12, 0), Position(12, 0), Position(0, 12), Position(0, 12)),
            traces.map(::travelOver16Frames))
    }

    @Test
    fun `Puyos hop outside long hop range and wait the configured number of frames`() {
        val (immediate, delayed, later, longHops) = recordPreBowling(240) {
            removeEnemy(workingEnemies.single())
            addEnemy(0xCFBF, 112, 156)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = 0, extra3 = 0)) }
            addEnemy(0xCFBF, 144, 156)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra3 = 0)) }
            addEnemy(0xCFBF, 160, 156)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = 64, extra3 = 0)) }
            addEnemy(0xCFBF, 128, 156)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = 0, extra3 = 256)) }
        }
        fun firstHop(trace: List<Position>) = trace.indexOfFirst { it.y < 156 }
        assertTrue(firstHop(immediate) >= 0, "Puyo can hop with zero long hop range")
        assertTrue(firstHop(delayed) >= 0, "Puyo with a 32-frame pause should also hop")
        // Enemies can act during the door transition. Both longer pauses end inside the trace.
        assertTrue(firstHop(immediate) < firstHop(delayed))
        assertEquals(32, firstHop(later) - firstHop(delayed))
        fun maxStep(trace: List<Position>) = trace.zipWithNext { a, b -> abs(b.x - a.x) }.max()
        assertEquals(1, maxStep(immediate))
        assertEquals(2, maxStep(longHops), "The long-hop animation travels at 2 px/frame")
    }

    @Test
    fun `Boyon bounce presets rise to distinct heights only inside the trigger range`() {
        val words = listOf(0x0003, 0x0004, 0x0103, 0x0104, 0x0304, 0x0306)
        val traces = recordPreBowling(160) {
            removeEnemy(workingEnemies.single())
            for (word in words) {
                addEnemy(0xCEBF, 128, 152)
                workingEnemies.last().let { updateEnemy(it, it.copy(extra2 = word, extra3 = 256)) }
            }
            addEnemy(0xCEBF, 128, 152)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra3 = 0)) }
        }
        assertEquals(setOf(Position(128, 152)), traces.last().toSet())
        assertEquals(listOf(46, 52, 67, 70, 97, 100), traces.dropLast(1).map { trace -> 152 - trace.minOf { it.y } })
        assertTrue(traces.flatten().all { it.x == 128 })
        fun period(trace: List<Position>): Int {
            val landings = trace.indices.drop(1).filter { trace[it - 1].y < 152 && trace[it].y == 152 }
            return landings[1] - landings[0]
        }
        for ((regular, quick) in traces.dropLast(1).chunked(2)) {
            assertTrue(period(quick) < period(regular))
        }
    }

    private fun LibretroCore.holdSamusAt(x: Int, y: Int) {
        for (address in listOf(0x0AF6, 0x0B10)) writeWram(address, byteArrayOf(x.toByte(), (x ushr 8).toByte()))
        for (address in listOf(0x0AFA, 0x0B14)) writeWram(address, byteArrayOf(y.toByte(), (y ushr 8).toByte()))
    }

    private fun LibretroCore.shootRight(fire: Boolean) = setInput(0, List(16) { button ->
        when (button) {
            LibretroConstants.RETRO_DEVICE_ID_JOYPAD_RIGHT -> 1
            LibretroConstants.RETRO_DEVICE_ID_JOYPAD_X -> if (fire) 1 else 0
            else -> 0
        }
    })

    private fun LibretroCore.word(address: Int): Int {
        val (low, high) = readWram(address, 2)
        return (low.toInt() and 0xFF) or ((high.toInt() and 0xFF) shl 8)
    }

    private fun recordPreBowling(
        frameCount: Int, observeFrame: (LibretroCore) -> Unit = {}, place: EditorState.() -> Unit,
    ): List<List<Position>> = recordRoom(0x968F, 0x9461, 1, 1, frameCount, observeFrame = observeFrame, place = place)

    private fun recordRoom(
        roomId: Int, sourceRoom: Int, doorIndex: Int, killCount: Int, frameCount: Int,
        beforeEntry: (LibretroCore) -> Unit = {},
        deletedOnEntry: Set<Int> = emptySet(),
        stateIndex: Int? = null,
        observeFrame: (LibretroCore) -> Unit, place: EditorState.() -> Unit,
    ): List<List<Position>> {
        val parser = TestRomHelper.requireRomParser()
        val base = File(directory, "base.sfc").apply { writeBytes(parser.getRomData()) }
        val project = SmEditProject(romPath = base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id == "bundled_skip_intro" }.onEach { it.enabled = true }.toMutableList())
        val room = assertNotNull(parser.readRoomHeader(roomId))
        val file = File(directory, "test.smedit")
        val editor = EditorState().apply {
            testMode = true
            initForProject(file, project)
            loadRoom(room.roomId, parser, room)
        }
        stateIndex?.let { editor.switchRoomState(it, parser) }
        editor.place()
        val entries = editor.workingEnemies.toList()
        assertTrue(editor.saveProject(parser))
        val reopened = ProjectFileService.loadProject(file)
        val messages = mutableListOf<String>()
        val bytes = assertNotNull(ProjectFileService.buildRom(reopened, parser, messages::add, messages::add),
            messages.joinToString("\n")).resultRom
        val built = RomParser(bytes)
        val pointer = built.parseRoomStatesWithData(room.roomId)[editor.currentStateIndex].enemySetPtr
        assertEquals(entries, built.parseEnemyPopulation(pointer))
        val expected = SourceEnemyPopulation(roomId.toString(16), entries, killCount).bytes()
        val pc = built.snesToPc(0xA10000 or pointer)
        assertContentEquals(expected, bytes.copyOfRange(pc, pc + expected.size))

        val corePath = LibretroCoreDiscovery.findCore()
        assumeTrue(corePath != null, "Snes9x libretro core required")
        val core = LibretroCore(requireNotNull(corePath))
        fun frames(count: Int, start: Boolean = false) {
            core.setInput(0, List(16) { if (start && it == 3) 1 else 0 })
            repeat(count) { core.run() }
        }
        core.setSaveDirectory(directory.path)
        core.init()
        try {
            assertTrue(core.loadGame(File(directory, "patrol.sfc").apply { writeBytes(bytes) }.path))
            frames(100)
            for (attempt in 0 until 80) {
                if (core.word(0x0998) in 7..8) break
                frames(1, start = true)
                frames(12)
            }
            frames(410)
            beforeEntry(core)
            core.beginDoorTransition(built, sourceRoom, doorIndex)
            for (frame in 0 until 300) {
                frames(1)
                if (core.word(0x079B) == room.roomId && core.word(0x0998) == 8) break
            }
            assertEquals(room.roomId, core.word(0x079B))
            assertEquals(entries.mapIndexed { index, entry -> if (index in deletedOnEntry) 0 else entry.id },
                entries.indices.map { core.word(0x0F78 + 0x40 * it) })
            val positions = entries.map { mutableListOf<Position>() }
            repeat(frameCount) {
                core.run()
                observeFrame(core)
                positions.forEachIndexed { slot, trace ->
                    val offset = slot * 0x40
                    trace += Position(core.word(0x0F7A + offset), core.word(0x0F7E + offset))
                }
            }
            return positions
        } finally {
            core.close()
        }
    }
}
