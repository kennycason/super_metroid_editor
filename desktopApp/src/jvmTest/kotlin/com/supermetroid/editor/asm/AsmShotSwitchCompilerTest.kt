package com.supermetroid.editor.asm

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.ui.ProjectFileService
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AsmShotSwitchCompilerTest {
    @TempDir lateinit var directory: File

    @Test
    fun `source switch uses a real header in just the selected state and reads back its art and target`() {
        val fixture = AsmProjectTestFixture.create(directory)
        val repository = AsmProjectWorkspaceRepository()
        val workspace = requireNotNull(repository.loadForBuild(fixture.projectFile.path))
        val project = SmEditProject(fixture.romFile.path).apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
            patches += PatchRepository.loadBundledPatches().single { it.id == "bundled_hyper_beam_item" }
                .apply { enabled = true }
        }
        val parser = RomParser(fixture.rom)
        val room = project.getOrCreateRoom(0x91F8)
        val source = File(workspace.workingDirectory, "src/$PLM_SOURCE_FILE").readText()
        val migration = AsmRoomObjectSource.migrate(source, room, parser, "Landing Site", emptyMap())
        room.states.addAll(migration.states)
        room.asmPlmSourceVersion = 1
        val state = room.states.single { it.condition.kind == ProjectRoomStateConditionKind.DEFAULT }.id
        val gate = RomParser.PlmEntry(0xC82A, 62, 72, 0x8000)
        val button = ShotSwitch.create(74, 75, gate, 0x4DB, ShotSwitch.Trigger.PRESSURE,
            SwitchOptions(0x80D, toggle = true, halfHeight = true))
        val item = RomParser.PlmEntry(0xEEDB, 68, 75, 0x100)
        val contact = ShotSwitch.create(67, 72, item, trigger = ShotSwitch.Trigger.COLLISION)
        val hyper = RomParser.PlmEntry(0xF300, 65, 70, 0x101)
        val reveal = ShotSwitch.create(64, 70, hyper, custom = ShotSwitch.customPickups(project.patches))
        val cap = RomParser.PlmEntry(0xC896, 56, 68, 0x111)
        val toggler = ShotSwitch.create(60, 71, cap, options = SwitchOptions(toggle = true))
        val edited = AsmRoomObjectSource(migration.text).edit(room, state, false, { false }, button,
            companions = listOf(gate, item, contact, cap, toggler, hyper, reveal))
        assertTrue("%SmeditShotSwitch(" in edited)
        assertTrue(", toggleSink, \$080D)" in edited)
        repository.saveSource(fixture.projectFile.path, PLM_SOURCE_FILE, edited)
        val reloaded = File(workspace.workingDirectory, "src/$PLM_SOURCE_FILE").readText()
        assertEquals(button, AsmRoomObjectSource(reloaded).resources(room).getValue(state).entries.last())
        val logs = mutableListOf<String>()
        val result = assertNotNull(ProjectFileService.buildRom(project, parser, logs::add, logs::add, fixture.projectFile.path),
            logs.joinToString("\n"))
        val output = RomParser(result.resultRom)
        val states = output.parseRoomStatesWithData(room.roomId)
        assertEquals(1, states.count { button in output.parsePlmSet(it.plmSetPtr) })
        assertTrue(output.parsePlmSet(states.last().plmSetPtr).containsAll(listOf(contact, item, cap, toggler, hyper, reveal)))
        val custom = output.parsePlmSet(states.last().plmSetPtr, decodeGreyDoors = false).single { it.x == hyper.x && it.y == hyper.y }
        assertTrue(ShotSwitch.isCompiled(output, custom.id))
        assertEquals(hyper.param, custom.param)
        val reward = output.parsePlmSet(states.last().plmSetPtr, decodeGreyDoors = false).single { it.x == item.x && it.y == item.y }
        assertTrue(ShotSwitch.isCompiled(output, reward.id))
        assertEquals(item.param, reward.param)
        val raw = output.parsePlmSet(states.last().plmSetPtr, decodeGreyDoors = false).single { it.x == button.x && it.y == button.y }
        assertTrue(ShotSwitch.isCompiled(output, raw.id))
        assertEquals(button.param, raw.param)
    }
}
