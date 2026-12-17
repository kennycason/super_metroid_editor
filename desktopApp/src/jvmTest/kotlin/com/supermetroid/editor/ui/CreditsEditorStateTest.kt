package com.supermetroid.editor.ui

import com.supermetroid.editor.asm.AsmCreditsSourceModule
import com.supermetroid.editor.asm.AsmPlmSourceBridge
import com.supermetroid.editor.asm.AsmPlmSourceCatalog
import com.supermetroid.editor.asm.AsmProjectTestFixture
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.ProjectCreditsGroup
import com.supermetroid.editor.data.ProjectCreditAttribution
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.CreditsData
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CreditsEditorStateTest {
    @TempDir lateinit var temporary: File

    @Test fun `reordering sections and names preserves attribution across ASM history and a built ROM`() = runBlocking<Unit> {
        val fixture = AsmProjectTestFixture.synthetic(File(temporary, "order").apply { mkdirs() }, TestRomHelper.requireRomBytes())
        val parser = RomParser(fixture.rom)
        val project = SmEditProject(fixture.romFile.path).apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
            creditsGroups += ProjectCreditsGroup("MY TEAM", mutableListOf("KENNY", "SAMUS"))
            creditsGroups += automaticCreditGroup(ProjectCreditAttribution(
                "samus:revision", "samus", "Community Samus", listOf("Artist26"),
                sourceUrl = "https://example.com/samus.png", repositoryName = "Community Sprites", revision = "c".repeat(40),
            ))
        }
        val editor = EditorState().apply {
            testMode = true
            initForProject(fixture.projectFile, project)
        }
        val workspace = AsmWorkspaceState().apply { bindProject(fixture.projectFile.path, true) }
        val bridge = AsmPlmSourceBridge(AsmPlmSourceCatalog.load(fixture.workspace.originalDirectory, parser), workspace,
            registerSaveParticipant = false) { project }
        editor.asmPlmSourceBridge = bridge
        workspace.sourceSaveParticipant = bridge
        workspace.sourceTextObserver = bridge.credits::sourceChanged

        assertTrue(editor.moveCreditsGroup(1, 0), editor.statusMessage)
        val reordered = workspace.projectSourceText(AsmCreditsSourceModule.FILE)
        assertTrue("; CREDIT ATTRIBUTION:" in reordered)
        assertEquals(project.creditsGroups, AsmCreditsSourceModule.parse(reordered, parser))
        assertTrue(editor.moveCreditsName(0, 0, 2), editor.statusMessage)
        val namesMoved = workspace.projectSourceText(AsmCreditsSourceModule.FILE)
        val expected = project.creditsGroups.map { it.copy(names = it.names.toMutableList()) }
        assertEquals(expected, AsmCreditsSourceModule.parse(namesMoved, parser))
        assertTrue(editor.undo(), editor.statusMessage)
        assertEquals(reordered, workspace.projectSourceText(AsmCreditsSourceModule.FILE))
        assertTrue(editor.redo(), editor.statusMessage)
        assertEquals(namesMoved, workspace.projectSourceText(AsmCreditsSourceModule.FILE))
        assertFalse(editor.moveCreditsName(0, -1, 0))
        assertFalse(editor.moveCreditsGroup(0, 2))

        // The ordinary exporter uses the same authored ordering after source declarations are resolved.
        val portable = SmEditProject("fixture.sfc", creditsGroups = expected.toMutableList())
        val built = kotlin.test.assertNotNull(RomExporter(portable, parser).build())
        val parsed = kotlin.test.assertNotNull(CreditsData.parseCredits(RomParser(built.resultRom)))
        assertEquals(expected.map { it.header to it.names }, parsed.sections.takeLast(2).map { it.header to it.names })
    }

    @Test
    fun `visual credits undo redo restores model and managed ASM source together`() = runBlocking {
        val fixture = AsmProjectTestFixture.synthetic(
            File(temporary, "editor").apply { mkdirs() },
            TestRomHelper.requireRomBytes(),
        )
        val parser = RomParser(fixture.rom)
        val project = SmEditProject(fixture.romFile.path).apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        }
        val editor = EditorState().apply {
            testMode = true
            initForProject(fixture.projectFile, project)
        }
        val workspace = AsmWorkspaceState().apply { bindProject(fixture.projectFile.path, true) }
        val bridge = AsmPlmSourceBridge(
            AsmPlmSourceCatalog.load(fixture.workspace.originalDirectory, parser),
            workspace,
            registerSaveParticipant = false,
        ) { project }
        editor.asmPlmSourceBridge = bridge
        workspace.sourceSaveParticipant = bridge
        workspace.sourceTextObserver = bridge.credits::sourceChanged
        val freeRows = CreditsData.parseCredits(parser)!!.freeRowIndices.size

        assertTrue(editor.addCreditsGroup(freeRows), editor.statusMessage)
        val authored = workspace.projectSourceText(AsmCreditsSourceModule.FILE)
        assertEquals("NEW SECTION", project.creditsGroups.single().header)
        assertTrue("; CREDIT NAME: NAME HERE" in authored)
        assertEquals(1, editor.undoStack.size)

        assertTrue(editor.undo(), editor.statusMessage)
        assertTrue(project.creditsGroups.isEmpty())
        assertFalse("; CREDIT GROUP:" in workspace.projectSourceText(AsmCreditsSourceModule.FILE))
        assertTrue(editor.redo(), editor.statusMessage)
        assertEquals("NEW SECTION", project.creditsGroups.single().header)
        assertEquals(authored, workspace.projectSourceText(AsmCreditsSourceModule.FILE))

        val newer = authored.replace("; CREDIT NAME: NAME HERE", "; CREDIT NAME: SAMUS")
        assertTrue(workspace.updateSourceEditText(AsmCreditsSourceModule.FILE, newer))
        assertEquals("SAMUS", project.creditsGroups.single().names.single())
        assertFalse(editor.undo(), "A newer ASM edit must block an older visual source undo")
        assertTrue(editor.statusMessage.contains("newer edit", ignoreCase = true))
        assertEquals(newer, workspace.projectSourceText(AsmCreditsSourceModule.FILE))
    }
}
