package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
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
        val button = ShotSwitch.create(74, 75, gate, 0x47B)
        editor.addPlm(gate.id, gate.x, gate.y, gate.param, ItemStateScope.THIS_STATE)
        assertTrue(gate in editor.workingPlms, editor.statusMessage)
        editor.addPlm(button.id, button.x, button.y, button.param, ItemStateScope.ALL_STATES)
        assertFalse(button in editor.workingPlms)
        editor.addPlm(button.id, button.x, button.y, button.param, ItemStateScope.THIS_STATE)
        assertTrue(button in editor.workingPlms, editor.statusMessage)
        assertTrue(editor.saveProject(parser))
        val saved = ProjectFileService.loadProject(file)
        val reopened = EditorState().apply {
            testMode = true
            initForProject(file, saved)
            loadRoom(0x91F8, parser, header)
        }
        assertTrue(button in reopened.workingPlms)
        val output = RomParser(SmeditBuildService().build(parser.copyRomData(), SmeditBuildRequest(), saved).romBytes)
        val states = output.parseRoomStatesWithData(0x91F8)
        assertEquals(1, states.count { button in output.parsePlmSet(it.plmSetPtr) })
        val state = saved.getOrCreateRoom(0x91F8).states.single { button.change("add") in it.plmChanges }
        state.plmChanges += gate.change("remove")
        val problem = assertFails { ProjectRoomExporter(saved, parser, parser.copyRomData()).exportRooms() }
        assertContains(problem.message.orEmpty(), "Edit or remove the switch")
    }
}
