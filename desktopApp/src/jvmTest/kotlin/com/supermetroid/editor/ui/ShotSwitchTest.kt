package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.rom.*
import com.supermetroid.editor.rom.RomParser.PlmEntry
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.*

class ShotSwitchTest {
    @TempDir lateinit var directory: File

    @Test
    fun `old switch headers decode without options and malformed draw words stay raw`() {
        val rom = ByteArray(0x300000)
        val parser = RomParser(rom)
        val population = parser.snesToPc(0x8F8000)
        val header = parser.snesToPc(0x84F000)
        fun word(offset: Int, value: Int) {
            rom[offset] = value.toByte()
            rom[offset + 1] = (value ushr 8).toByte()
        }
        word(population, 0xF000)
        word(population + 4, 0x0201)
        word(header + 2, 0xF00D)
        word(header + 6, 0x64DB)
        byteArrayOf(0x53, 0x4D, 0x53, 0x57, 1).copyInto(rom, header + 8)
        word(header + 25, 0xC4DB)
        assertEquals(PlmEntry(0x64DB, 0, 0, 0x0201), parser.parsePlmSet(0x8000).single())
        word(header + 25, 0xC4DA)
        assertEquals(0xF000, parser.parsePlmSet(0x8000).single().id)
    }

    @Test
    fun `automatic feedback preserves flips and only plates sink and only gates and doors toggle`() {
        assertEquals(0xCD6, ShotSwitch.pressedArt(0x6CDB))
        assertEquals(0x4AB, ShotSwitch.pressedArt(0x34AB))
        val cap = PlmEntry(0xC896, 3, 4, 0x8000)
        val item = PlmEntry(0xEEDB, 8, 4, 10)
        for (trigger in ShotSwitch.Trigger.entries) {
            assertFailsWith<IllegalArgumentException> {
                ShotSwitch.create(1, 1, item, trigger = trigger, options = SwitchOptions(toggle = true))
            }
            if (trigger != ShotSwitch.Trigger.PRESSURE) assertFailsWith<IllegalArgumentException> {
                ShotSwitch.create(1, 1, cap, trigger = trigger, options = SwitchOptions(halfHeight = true))
            }
        }
        assertFailsWith<IllegalArgumentException> { SwitchOptions(0x1000) }
        assertFailsWith<IllegalArgumentException> { ShotSwitch.validateOptions(cap.copy(switchOptions = SwitchOptions(0))) }
        val links = ShotSwitch.Trigger.entries.mapIndexed { n, kind ->
            ShotSwitch.create(1, n, cap, trigger = kind, options = SwitchOptions(0, toggle = true))
        }
        val guide = assertNotNull(linkedSwitchGuide(links + cap, emptyList(), 6, 4))
        assertEquals(links, listOf(guide.button) + guide.otherButtons)
        assertEquals(IntRect(3, 4, 7, 5), guide.targetBounds)
        assertNull(linkedSwitchGuide(links + cap, emptyList(), 7, 4))
    }

    @Test
    fun `activation and art are independent of the target and dormant items must have exclusive tiles`() {
        val item = PlmEntry(0xEEDB, 4, 3, 0x1FF)
        val gate = PlmEntry(0xC82A, 6, 9, 0x8000)
        val door = PlmEntry(0xC88A, 8, 5, 0x8000)
        for (trigger in ShotSwitch.Trigger.entries) {
            for (target in listOf(item, gate, door)) {
                val button = ShotSwitch.create(1, 1, target, 0xFFF, trigger)
                assertEquals(trigger, ShotSwitch.trigger(button.id))
                assertEquals(0xFFF, ShotSwitch.art(button.id))
                assertTrue(ShotSwitch.pointsTo(button, target))
                assertEquals(target == item, ShotSwitch.revealsItem(button.id))
                ShotSwitch.validate(listOf(button, target), 16, 16, "Test")
            }
        }
        val buttons = ShotSwitch.Trigger.entries.mapIndexed { i, kind -> ShotSwitch.create(1, i, item, trigger = kind) }
        ShotSwitch.validate(buttons + item, 16, 16, "Test")
        for (invalid in listOf(item.copy(id = 0xEF2F), item.copy(id = 0xEF83), item.copy(param = 512),
            gate.copy(x = item.x, y = item.y))) {
            assertFailsWith<IllegalArgumentException> { ShotSwitch.validate(buttons + invalid, 16, 16, "Test") }
        }
        assertFailsWith<IllegalArgumentException> {
            ShotSwitch.validate(buttons + item + door.copy(x = item.x, y = 1), 16, 16, "Test")
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `link guide outlines the complete gate and cap with no interior grid or fill`() = runBlocking<Unit> {
        val gate = PlmEntry(0xC832, 5, 6, 0x8000)
        val cap = PlmEntry(0xC896, 3, 4, 0x8000)
        val guide = ShotSwitchGuide(ShotSwitch.create(1, 1, gate), gate, false)
        assertEquals(IntRect(5, 2, 6, 7), guide.targetBounds)
        assertEquals(IntRect(3, 4, 7, 5), ShotSwitchGuide(ShotSwitch.create(1, 1, cap), cap, false).targetBounds)
        withHeadlessComposeScene(Constraints.fixed(160, 160), content = {
            ShotSwitchGuideOverlay(guide, null, 0, 8, 8, null, Modifier.fillMaxSize().background(Color.Black))
        }, afterTest = { surface ->
            surface.makeImageSnapshot().use { image -> Bitmap.makeFromImage(image).use { bitmap ->
                for ((x, y) in listOf(20 to 30, 30 to 40, 100 to 90, 110 to 40, 110 to 140)) {
                    assertTrue(bitmap.getColor(x, y) and 255 > 150, "Missing border at ($x, $y)")
                }
                for ((x, y) in listOf(30 to 30, 110 to 60, 110 to 120, 70 to 70)) {
                    assertEquals(0, bitmap.getColor(x, y) and 0xFFFFFF)
                }
            } }
        }) { _, _ -> }
    }

    @Test
    fun `new rewards skip vanilla flags in other rooms above the first free range`() {
        val parser = TestRomHelper.requireRomParser()
        val project = SmEditProject("fixture.sfc")
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "flags.smedit"), project)
            loadRoom(0x91F8, parser, assertNotNull(parser.readRoomHeader(0x91F8)))
        }
        for (flag in 0x51..0x7F) {
            project.getOrCreateRoom(0x92FD).plmChanges += PlmEntry(0xEEDB, flag, 1, flag).change("add")
        }
        editor.addPlm(0xEEDB, 68, 75, 0)
        val reward = editor.getPlmsAt(68, 75).single()
        assertTrue(reward.param > 0x80, "Flag $80 belongs to an original missile tank")
        assertTrue(parser.roomCatalog.rooms.none { room ->
            parser.getAllPlmEntriesForRoom(room.getRoomIdAsInt()).any { RomParser.isItemPlm(it.id) && it.param == reward.param }
        })
    }

    @Test
    fun `invalid targets blocked and gate partners and footprints stay distinct`() {
        val gate = PlmEntry(0xC82A, 6, 9, 0x8000)
        val paired = PlmEntry(0xC836, 6, 9, 0)
        val button = ShotSwitch.create(19, 3, gate)
        val caps = listOf(0xC8A2, 0xC842, 0xBAF4, 0xC826, 0xC82E, 0xC836)
        assertTrue(caps.none { ShotSwitch.isTarget(PlmEntry(it, 6, 9, 0)) })
        val population = listOf(gate, paired, button)
        ShotSwitch.validate(population, 32, 16, "Test")
        for (invalid in listOf(
            listOf(button), population + gate, population + button,
            listOf(gate.copy(id = 0xC88A), button), listOf(gate, button.copy(y = 12, x = 6)),
            listOf(gate, paired, button.copy(x = 5, y = 9)),
            population + List(37) { PlmEntry(0xDB44, 0, 0, 0) },
        )) assertFailsWith<IllegalArgumentException> { ShotSwitch.validate(invalid, 32, 16, "Test") }
    }

    @Test
    fun `switch renders the selected room art without modifying the map or its collision`() {
        val parser = TestRomHelper.requireRomParser()
        val room = assertNotNull(parser.readRoomHeader(0xAE74))
        val renderer = MapRenderer(parser)
        val original = assertNotNull(renderer.renderRoom(room))
        val button = ShotSwitch.create(12, 8, original.plmEntries.single { it.id == 0xC82A }, 0x4DB)
        val level = parser.decompressLZ2(room.levelDataPtr)
        val preview = assertNotNull(renderer.renderRoomFromLevelData(room, level, original.plmEntries + button))
        for (dy in 0..15) for (dx in 0..15) {
            val pixel = original.pixels[(20 * 16 + dy) * original.width + 6 * 16 + (15 - dx)]
            assertEquals(pixel, preview.pixels[(8 * 16 + dy) * preview.width + 12 * 16 + dx])
        }
        assertContentEquals(original.blockTypes, preview.blockTypes)
        assertContentEquals(original.btsData, preview.btsData)
    }

    @Test
    fun `state scoped link survives save reopen and headless compilation and fails if the gate disappears`() {
        val parser = TestRomHelper.requireRomParser()
        val file = File(directory, "switch.smedit")
        val base = File(directory, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        val project = SmEditProject(base.path)
        val header = assertNotNull(parser.readRoomHeader(0x91F8))
        project.getOrCreateRoom(0x91F8).ensureStateManifest(parser)
        val editor = EditorState().apply {
            testMode = true
            initForProject(file, project)
            loadRoom(0x91F8, parser, header)
        }
        val gate = PlmEntry(0xC82A, 62, 72, 0x8000)
        val button = ShotSwitch.create(74, 75, gate, 0x47B, options = SwitchOptions(0xFFD, toggle = true))
        val item = PlmEntry(0xEEDB, 68, 75, 0x102)
        val plate = ShotSwitch.create(72, 73, item, trigger = ShotSwitch.Trigger.PRESSURE,
            options = SwitchOptions(halfHeight = true))
        editor.addPlm(item.id, item.x, item.y, item.param, ItemStateScope.ALL_STATES)
        editor.addPlm(plate.id, plate.x, plate.y, plate.param, ItemStateScope.THIS_STATE, switchOptions = plate.switchOptions)
        assertTrue(plate in editor.workingPlms, editor.statusMessage)
        val before = editor.workingPlms.toList()
        assertFails {
            editor.updateRoomObjectFields(0x91F8, editor.currentPlmStateId(), before, before.indexOf(item), item.copy(x = 67))
        }
        assertEquals(before, editor.workingPlms)
        editor.addPlm(gate.id, gate.x, gate.y, gate.param, ItemStateScope.THIS_STATE)
        assertTrue(gate in editor.workingPlms, editor.statusMessage)
        editor.addPlm(button.id, button.x, button.y, button.param, ItemStateScope.ALL_STATES, switchOptions = button.switchOptions)
        assertFalse(button in editor.workingPlms)
        editor.addPlm(button.id, button.x, button.y, button.param, ItemStateScope.THIS_STATE, switchOptions = button.switchOptions)
        assertTrue(button in editor.workingPlms, editor.statusMessage)
        assertTrue(editor.saveProject(parser))
        val saved = ProjectFileService.loadProject(file)
        val reopened = EditorState().apply {
            testMode = true
            initForProject(file, saved)
            loadRoom(0x91F8, parser, header)
        }
        assertTrue(button in reopened.workingPlms)
        assertTrue(plate in reopened.workingPlms && item in reopened.workingPlms)
        val output = RomParser(SmeditBuildService().build(parser.copyRomData(), SmeditBuildRequest(), saved).romBytes)
        val states = output.parseRoomStatesWithData(0x91F8)
        assertEquals(1, states.count { button in output.parsePlmSet(it.plmSetPtr) })
        for (branch in states) {
            val logical = output.parsePlmSet(branch.plmSetPtr)
            assertTrue(item in logical)
            assertEquals(button in logical, plate in logical)
            val raw = output.parsePlmSet(branch.plmSetPtr, decodeGreyDoors = false).single { it.x == item.x && it.y == item.y }
            if (plate in logical) assertTrue(ShotSwitch.isCompiled(output, raw.id)) else assertEquals(item, raw)
        }
        val state = saved.getOrCreateRoom(0x91F8).states.single { button.change("add") in it.plmChanges }
        state.plmChanges += gate.change("remove")
        val problem = assertFails { ProjectRoomExporter(saved, parser, parser.copyRomData()).exportRooms() }
        assertContains(problem.message.orEmpty(), "Edit or remove the switch")
    }
}
