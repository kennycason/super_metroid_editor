package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.asm.*
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import java.awt.Canvas
import java.awt.event.KeyEvent as AwtKeyEvent
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import kotlin.test.*

/** One real source revision from native input to both published files and a new editor session. */
@OptIn(ExperimentalComposeUiApi::class)
class LayoutBuildRoundTripTest {
    @TempDir lateinit var directory: File

    @Test fun `offscreen Flyway tile edit survives undo save ROM IPS and cold reopen`() = runBlocking<Unit> {
        val fixture = AsmProjectTestFixture.create(directory)
        val parser = RomParser(fixture.rom)
        val project = SmEditProject(fixture.romFile.path).apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        }
        val catalog = AsmPlmSourceCatalog.load(fixture.workspace.originalDirectory, parser)
        val workspace = AsmWorkspaceState().apply { bindProject(fixture.projectFile.path, true) }
        val editor = EditorState().apply {
            testMode = true
            initForProject(fixture.projectFile, project)
            attachAsmWorkspaceState(workspace)
            bindRoomSources(catalog, workspace)
        }
        val asset = AsmAssetManifest.loadBundled().single { it.path == "LevelData_Flyway.bin" }
        val link = AsmSemanticBridge.buildIndex(parser).roomSourcesFor(asset.snesAddress)
            .single { it.roomId == 0x9879 && it.sourceStateIndex == 1 }
        assertTrue(RoomAsmNavigation(editor, workspace, { "Flyway" }).openFromAsm(link), editor.statusMessage)
        val draft = workspace.sourceEditorText(PLM_SOURCE_FILE)
        val line = draft.lineSequence().single { it.endsWith("; L1 tiles (type/flip/metatile) y=8, x=16") }
        val digit = Regex("""\$[0-9A-F]{4}""").findAll(line).elementAt(4).range.first + 2
        // Toggle just the horizontal flip bit of block (20, 8).
        val key = (line[digit].digitToInt(16) xor 4).digitToChar(16).uppercaseChar()
        val offset = draft.indexOf(line) + digit
        val expected = draft.replaceRange(offset, offset + 1, key.toString())
        workspace.selectSourceEditorMatch(PLM_SOURCE_FILE, draft.take(offset).count { it == '\n' }, digit)
        withHeadlessComposeScene(Constraints.fixed(1100, 800), content = { MaterialTheme { AsmWorkspaceCanvas(workspace) } }) { scene, render ->
            fun children(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::children)
            fun field() = scene.roots.flatMap { children(it.semanticsOwner.unmergedRootSemanticsNode) }
                .single { it.config.contains(SemanticsProperties.EditableText) }
            val page = field().config[SemanticsProperties.EditableText].text
            assertContains(page, line)
            val start = page.indexOf(line) + digit
            selectComposeText(TextRange(start, start + 1), render, ::field)
            repeat(55) {
                scene.sendPointerEvent(PointerEventType.Scroll, Offset(300f, 300f), scrollDelta = Offset(0f, -1f))
                render()
            }
            assertFalse(field().config[SemanticsProperties.EditableText].text.startsWith(page))
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_TYPED, 0L, 0, AwtKeyEvent.VK_UNDEFINED, key)))
            render()
            assertTrue(expected == workspace.projectSourceText(PLM_SOURCE_FILE), "Only the selected digit should change")
            assertTrue(workspace.undoSourceEdit(PLM_SOURCE_FILE), workspace.error)
            render()
            assertTrue(draft == workspace.sourceEditorText(PLM_SOURCE_FILE))
            assertTrue(workspace.redoSourceEdit(PLM_SOURCE_FILE), workspace.error)
            render()
            assertTrue(expected == workspace.projectSourceText(PLM_SOURCE_FILE))
        }
        val stateId = project.rooms.getValue("9879").states.single { it.sourceStateIndex == 1 }.id
        val native = parser.parseRoomStatesWithData(0x9879)
        val expectedBytes = parser.decompressLZ2(native[1].levelDataPtr).copyOf()
        val highByte = 3 + 2 * (8 * 48 + 20)
        expectedBytes[highByte] = (expectedBytes[highByte].toInt() xor 4).toByte()
        assertTrue(editor.saveProjectWithSources(parser), editor.statusMessage)
        assertFalse(editor.dirty)
        assertFalse(workspace.hasUnsavedSourceChanges(PLM_SOURCE_FILE))
        val output = File(assertNotNull(editor.exportToRomAsync(parser), editor.statusMessage))
        val rom = output.readBytes()
        val ips = File(assertNotNull(editor.exportToIpsAsync(parser), editor.statusMessage))
        val applied = fixture.rom.copyOf()
        for (write in PatchRepository.parseIps(ips.readBytes())) {
            write.bytes.forEachIndexed { index, value -> applied[write.offset.toInt() + index] = value.toByte() }
        }
        assertContentEquals(rom, applied)
        assertContentEquals(rom, output.readBytes())
        assertContentEquals(fixture.rom, fixture.romFile.readBytes())
        val built = RomParser(rom)
        val states = built.parseRoomStatesWithData(0x9879)
        assertEquals(native.size, states.size)
        assertEquals(1, states.map { it.levelDataPtr }.distinct().size)
        assertContentEquals(expectedBytes, built.decompressLZ2(states[1].levelDataPtr))

        val reopened = ProjectFileService.loadProject(fixture.projectFile)
        val fresh = AsmWorkspaceState().apply { bindProject(fixture.projectFile.path, true) }
        assertTrue(expected == fresh.projectSourceText(PLM_SOURCE_FILE))
        val next = EditorState().apply {
            testMode = true
            initForProject(fixture.projectFile, reopened)
            attachAsmWorkspaceState(fresh)
            bindRoomSources(catalog, fresh)
            loadRoom(0x9879, parser, parser.readRoomHeader(0x9879)!!)
            requestLayoutNavigation(0x9879, null, stateId)
        }
        assertEquals(stateId, next.currentPlmStateId())
        assertEquals((expectedBytes[highByte - 1].toInt() and 255) or ((expectedBytes[highByte].toInt() and 255) shl 8), next.readBlockWord(20, 8))
    }
}
