package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SourceEnemyPopulation
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.ui.EditorState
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

    private data class Position(val x: Int, val y: Int)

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
            workingEnemies.last().let { updateEnemy(it, PlacementOrientation.WAVER.apply(it, 1)) }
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

    private fun recordPreBowling(
        frameCount: Int, observeFrame: (LibretroCore) -> Unit = {}, place: EditorState.() -> Unit,
    ): List<List<Position>> {
        val parser = TestRomHelper.requireRomParser()
        val base = File(directory, "base.sfc").apply { writeBytes(parser.getRomData()) }
        val project = SmEditProject(romPath = base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id == "bundled_skip_intro" }.onEach { it.enabled = true }.toMutableList())
        val room = assertNotNull(parser.readRoomHeader(0x968F))
        val file = File(directory, "test.smedit")
        val editor = EditorState().apply {
            testMode = true
            initForProject(file, project)
            loadRoom(room.roomId, parser, room)
        }
        editor.place()
        val entries = editor.workingEnemies.toList()
        assertTrue(editor.saveProject(parser))
        val reopened = ProjectFileService.loadProject(file)
        val messages = mutableListOf<String>()
        val bytes = assertNotNull(ProjectFileService.buildRom(reopened, parser, messages::add, messages::add),
            messages.joinToString("\n")).resultRom
        val built = RomParser(bytes)
        val pointer = assertNotNull(built.readRoomHeader(room.roomId)).enemySetPtr
        assertEquals(entries, built.parseEnemyPopulation(pointer))
        val expected = SourceEnemyPopulation("Pre-Bowling", entries, killCount = 1).bytes()
        val pc = built.snesToPc(0xA10000 or pointer)
        assertContentEquals(expected, bytes.copyOfRange(pc, pc + expected.size))

        val corePath = LibretroCoreDiscovery.findCore()
        assumeTrue(corePath != null, "Snes9x libretro core required")
        val core = LibretroCore(requireNotNull(corePath))
        fun word(address: Int) = core.readWram(address, 2).let { (it[0].toInt() and 255) or ((it[1].toInt() and 255) shl 8) }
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
                if (word(0x0998) in 7..8) break
                frames(1, start = true)
                frames(12)
            }
            frames(410)
            core.beginDoorTransition(built, 0x9461, 1)
            for (frame in 0 until 300) {
                frames(1)
                if (word(0x079B) == room.roomId && word(0x0998) == 8) break
            }
            assertEquals(room.roomId, word(0x079B))
            assertEquals(entries.map { it.id }, entries.indices.map { word(0x0F78 + 0x40 * it) })
            val positions = entries.map { mutableListOf<Position>() }
            repeat(frameCount) {
                frames(1)
                observeFrame(core)
                positions.forEachIndexed { slot, trace ->
                    val offset = slot * 0x40
                    trace += Position(word(0x0F7A + offset), word(0x0F7E + offset))
                }
            }
            return positions
        } finally {
            core.close()
        }
    }
}
