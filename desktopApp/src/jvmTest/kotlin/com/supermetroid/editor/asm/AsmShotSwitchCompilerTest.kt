package com.supermetroid.editor.asm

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
        }
        val parser = RomParser(fixture.rom)
        val room = project.getOrCreateRoom(0x91F8)
        val source = File(workspace.workingDirectory, "src/$PLM_SOURCE_FILE").readText()
        val migration = AsmRoomObjectSource.migrate(source, room, parser, "Landing Site", emptyMap())
        room.states.addAll(migration.states)
        room.asmPlmSourceVersion = 1
        val state = room.states.single { it.condition.kind == ProjectRoomStateConditionKind.DEFAULT }.id
        val gate = RomParser.PlmEntry(0xC82A, 62, 72, 0x8000)
        val button = ShotSwitch.create(74, 75, gate, 0x4DB)
        val edited = AsmRoomObjectSource(migration.text).edit(room, state, false, { false }, button, companions = listOf(gate))
        assertTrue("%SmeditShotSwitch(" in edited)
        repository.saveSource(fixture.projectFile.path, PLM_SOURCE_FILE, edited)
        val reloaded = File(workspace.workingDirectory, "src/$PLM_SOURCE_FILE").readText()
        assertEquals(button, AsmRoomObjectSource(reloaded).resources(room).getValue(state).entries.last())
        val logs = mutableListOf<String>()
        val result = assertNotNull(ProjectFileService.buildRom(project, parser, logs::add, logs::add, fixture.projectFile.path),
            logs.joinToString("\n"))
        val output = RomParser(result.resultRom)
        val states = output.parseRoomStatesWithData(room.roomId)
        assertEquals(1, states.count { button in output.parsePlmSet(it.plmSetPtr) })
        val raw = output.parsePlmSet(states.last().plmSetPtr, decodeGreyDoors = false).single { it.x == button.x && it.y == button.y }
        assertTrue(ShotSwitch.isCompiled(output, raw.id))
        assertEquals(button.param, raw.param)
    }
}
