package com.supermetroid.editor.asm

import com.supermetroid.editor.data.GreyDoorUnlock
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.DEFAULT
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.WRAM_EQUALS
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.WramComparison
import com.supermetroid.editor.data.WramReadWidth
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SmEditGreyDoors
import com.supermetroid.editor.rom.projectRoomStateCondition
import com.supermetroid.editor.ui.ProjectFileService
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AsmGreyDoorCompilerTest {
    @TempDir lateinit var directory: File

    @Test
    fun `checked Asar build links guided expressions and executable predicates from the same room list`() {
        val fixture = AsmProjectTestFixture.create(directory)
        val repository = AsmProjectWorkspaceRepository()
        val workspace = requireNotNull(repository.loadForBuild(fixture.projectFile.path))
        val project = SmEditProject(fixture.romFile.path).apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        }
        val parser = RomParser(fixture.rom)
        val room = project.getOrCreateRoom(0x91F8)
        val originalBank = File(workspace.workingDirectory, "src/$PLM_SOURCE_FILE").readText()
        val migration = AsmRoomObjectSource.migrate(originalBank, room, parser, "Landing Site", emptyMap())
        room.states.addAll(migration.states)
        room.asmPlmSourceVersion = 1
        val state = room.states.single { it.condition.kind == DEFAULT }.id
        val typed = GreyDoorUnlock(projectRoomStateCondition(WRAM_EQUALS, negated = true,
            wramComparison = WramComparison(0x7ED822, WramReadWidth.BYTE, 0x10, 0x10)))
        val raw = GreyDoorUnlock(null, true, "SmeditGreyDoorPredicate_LandingSite_Unlock")
        val routine = """
            macro SmeditGreyDoorPredicate_LandingSite()
                ; SMEDIT managed grey door predicate v1
                lda.l $7ED829
                lsr
                rtl
            endmacro
        """.trimIndent()
        var source = migration.text + "\n" + routine + "\n"
        for ((y, unlock) in listOf(0x16 to typed, 0x46 to raw)) {
            source = AsmRoomObjectSource(source).edit(room, state, false,
                { it.x == 0x8E && it.y == y && RomParser.isDoorCapPlm(it.id) },
                RomParser.PlmEntry(0xC842, 0x8E, y, 0x9000, unlock))
        }
        val authored = AsmRoomObjectSource(source).resources(room).getValue(state).entries
        assertEquals(listOf(typed, raw), authored.filter { it.x == 0x8E }.sortedBy { it.y }.mapNotNull { it.greyDoorUnlock })
        repository.saveSource(fixture.projectFile.path, PLM_SOURCE_FILE, source)
        val logs = mutableListOf<String>()
        val result = assertNotNull(ProjectFileService.buildRom(project, parser, logs::add, logs::add, fixture.projectFile.path),
            logs.joinToString("\n"))
        val output = RomParser(result.resultRom)
        val ptr = assertNotNull(output.parseRoomStatesWithData(room.roomId).lastOrNull()).plmSetPtr
        val caps = output.parsePlmSet(ptr, decodeGreyDoors = false).filter { it.x == 0x8E }.sortedBy { it.y }
        assertEquals(2, caps.size)
        assertTrue(caps.all { SmEditGreyDoors.isCompiledCap(output, it.id) })
        assertEquals(typed, output.parsePlmSet(ptr).single { it.x == 0x8E && it.y == 0x16 }.greyDoorUnlock)
    }
}
