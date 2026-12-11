package com.supermetroid.editor.asm

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.api.DesktopSmeditMutationController
import com.supermetroid.editor.api.DesktopSmeditWorkspaceAccess
import com.supermetroid.editor.api.SmeditToolRegistry
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SpcData
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.AsmWorkspaceCanvas
import com.supermetroid.editor.ui.AsmWorkspaceSidebar
import com.supermetroid.editor.ui.ProjectFileService
import com.supermetroid.editor.ui.SoundEffectPrograms
import com.supermetroid.editor.ui.awaitComposeValue
import com.supermetroid.editor.ui.withHeadlessComposeScene
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AsmModuleLibraryTest {
    @TempDir lateinit var directory: File

    @Test
    fun `a shared module retains source and sound effects across import and library reopen`() {
        val root = File(directory, "library")
        val library = AsmModuleLibrary(root)
        val queen = assertNotNull(library.read("bundled/metroid_queen.asm"))
        val objectives = assertNotNull(library.read("bundled/objectives_pause_screen.asm"))
        assertEquals("Metroid Queen", queen.title)
        assertEquals("Objectives Pause Screen", objectives.title)
        assertEquals(listOf("Metroid Queen roar", "Metroid Queen hurt roar"), queen.soundEffects().map { it.name })
        assertContains(objectives.text, "Objectives_MainPauseRoutine")
        val exported = File(directory, queen.fileName).apply { writeText(queen.text) }
        val imported = library.import(exported)
        assertEquals("library/metroid_queen.asm", imported.id)
        assertEquals(queen.revision, imported.revision)
        assertEquals(imported, AsmModuleLibrary(root).read(imported.id))
        assertFailsWith<IllegalArgumentException> { library.saveCopy(queen.fileName, "; another module\n") }
        assertFailsWith<IllegalArgumentException> { library.write("library/../other.asm", null, queen.text) }
    }

    @Test
    fun `AI can read copy and edit modules through approval and guard against newer source`() = runBlocking {
        val fixture = AsmProjectTestFixture.synthetic(directory, objectSourceTestRom())
        val parser = RomParser(fixture.rom)
        val library = AsmModuleLibrary(File(directory, "library"))
        val state = AsmWorkspaceState(moduleLibrary = library).apply { bindProject(fixture.projectFile.path, true) }
        val project = SmEditProject(fixture.romFile.path).apply { asmWorkspace.enabled = true }
        val editor = EditorState().apply { testMode = true; initForProject(fixture.projectFile, project) }
        val access = DesktopSmeditWorkspaceAccess(editor, state, { parser }, { emptyList() }, { null })
        val tools = SmeditToolRegistry(access)
        val mutations = DesktopSmeditMutationController(editor, access, asmWorkspaceState = state)
        val savedId = "library/my_hud.asm"
        val projectId = "project/my_hud.asm"
        val donorId = "bundled/simple_hud_mod.asm"
        fun read(id: String) = tools.execute("read_asm_module", buildJsonObject { put("module_id", id) })
        fun copy(from: String, to: String, revision: String) = mutations.plan("copy_asm_module", buildJsonObject {
            put("source_id", from)
            put("module_id", to)
            put("expected_revision", revision)
        })
        fun edit(id: String, revision: String) = mutations.plan("write_asm_module", buildJsonObject {
            put("module_id", id)
            put("expected_revision", revision)
            put("find", "dw \$344B,\$3449,\$744B")
            put("replacement", "dw \$344B,\$3449,\$744C")
        })

        assertContains(tools.execute("list_asm_modules", buildJsonObject {}).outputJson(), donorId)
        val excerpt = read(donorId)
        assertFalse(excerpt.isError)
        val revision = excerpt.output.getValue("data").jsonObject.getValue("module").jsonObject.getValue("revision").jsonPrimitive.content
        val toLibrary = copy(donorId, savedId, revision)
        assertNull(library.read(savedId))
        assertTrue(tools.execute("copy_asm_module", buildJsonObject {}).isError)
        mutations.approve(assertNotNull(toLibrary.plan, toLibrary.result.outputJson()).id)
        assertEquals(revision, library.read(savedId)?.revision)

        val plannedEdit = edit(savedId, revision)
        val saved = assertNotNull(library.read(savedId))
        library.write(savedId, saved.text, saved.text + "; newer text\n")
        val stale = assertNotNull(plannedEdit.plan, plannedEdit.result.outputJson())
        assertFailsWith<IllegalStateException> { mutations.approve(stale.id) }
        mutations.reject(stale.id)
        val newer = assertNotNull(library.read(savedId))
        state.openSource(savedId)
        val currentEdit = edit(savedId, newer.revision)
        mutations.approve(assertNotNull(currentEdit.plan, currentEdit.result.outputJson()).id)
        assertContains(assertNotNull(library.read(savedId)).text, "\$744C")
        assertEquals(library.read(savedId)?.text, state.sourceEditorText(savedId))
        mutations.undo()
        assertEquals(newer, library.read(savedId))
        assertEquals(newer.text, state.sourceEditorText(savedId))
        val libraryDraft = newer.text + "\n; library draft\n"
        assertTrue(state.updateSourceEditText(savedId, libraryDraft))
        assertEquals(libraryDraft, state.moduleSource(savedId)?.text)
        assertTrue(edit(savedId, assertNotNull(state.moduleSource(savedId)).revision).result.isError)
        state.discardSourceBuffer(savedId)

        val toProject = copy(savedId, projectId, newer.revision)
        mutations.approve(assertNotNull(toProject.plan, toProject.result.outputJson()).id)
        assertEquals(newer.text, state.moduleSource(projectId)?.text)
        assertTrue(projectId in state.disabledProjectModuleFileIds)
        mutations.undo()
        assertNull(state.moduleSource(projectId))
        mutations.redo()
        val projectEdit = edit(projectId, newer.revision)
        mutations.approve(assertNotNull(projectEdit.plan, projectEdit.result.outputJson()).id)
        assertTrue(state.hasUnsavedSourceChanges(projectId))
        assertContains(read(projectId).outputJson(), "\$744C")
        assertEquals(newer.text, File(fixture.workspace.root, "modules/my_hud.asm").readText())
        mutations.undo()
        assertFalse(state.hasUnsavedSourceChanges(projectId))

        val fresh = "library/new_module.asm"
        val creation = mutations.plan("write_asm_module", buildJsonObject {
            put("module_id", fresh)
            put("source", "; An AI-authored module\n")
        })
        assertNull(library.read(fresh))
        mutations.approve(assertNotNull(creation.plan, creation.result.outputJson()).id)
        assertEquals("; An AI-authored module\n", library.read(fresh)?.text)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `Library adds an editable template in place and Source adds modules from its dropdown`() = runBlocking {
        val referenceRoot = File(directory, "reference")
        val src = File(referenceRoot, "src").apply { mkdirs() }
        val data = File(referenceRoot, "data").apply { mkdirs() }
        File(src, "main.asm").writeText("incsrc bank_8F.asm\n")
        File(src, "bank_8F.asm").writeText("; Project source\n")
        val reference = AsmReferenceWorkspace(
            referenceRoot,
            AsmReferenceMetadata(AsmReferenceContract.REPOSITORY_URL, AsmReferenceContract.COMMIT,
                "test", "base.sfc", "ab".repeat(32), 0x300000, 0),
            AsmSourceParser().parse(src, data, emptyList()),
        )
        val projectFile = File(directory, "LibraryTest.smedit").apply { writeText("{}") }
        val repository = AsmProjectWorkspaceRepository(emptyList(), emptyList())
        repository.initialize(projectFile.path, reference)
        val library = AsmModuleLibrary(File(directory, "library"))
        val state = AsmWorkspaceState(projectRepository = repository, moduleLibrary = library).apply {
            bindProject(projectFile.path, true)
        }
        val bundledId = "bundled/metroid_queen.asm"
        val localId = "library/metroid_queen.asm"
        val projectId = "project/metroid_queen.asm"

        withModuleWorkspace(state, projectFile.path) { scene, render ->
            val previousFile = state.selectedFileId
            assertTrue(nodes(scene).none { node -> node.hasText("▾ ASM MODULES") })
            click(scene, render, "Library")
            state.query = "Metroid Queen"
            render()
            click(scene, render, "Metroid Queen")
            assertTrue(state.isLibrarySourceSelected)
            assertEquals(localId, state.selectedFileId)
            assertNull(library.read(localId))

            val template = assertNotNull(library.read(bundledId))
            val edited = template.text + "\n; custom library draft\n"
            assertTrue(state.updateSourceEditText(localId, edited))
            click(scene, render, "Save *")
            assertEquals(edited, library.read(localId)?.text)
            assertEquals(template, library.read(bundledId))
            assertEquals(1, library.editorEntries().count { it.id == localId })

            click(scene, render, "Add to Project")
            awaitComposeValue(render, "Expected the library module to show as added") {
                Unit.takeIf { nodes(scene).any { it.hasText("Added to Project") } }
            }
            assertEquals(localId, state.selectedFileId)
            assertTrue(projectId in state.disabledProjectModuleFileIds)
            assertEquals(edited, state.moduleSource(projectId)?.text)
            assertFalse(state.addModuleToProject(localId))
            val projectChanges = state.projectSourceChangesSnapshot()
            val projectRevision = state.sourceBufferRevision
            assertTrue(state.updateSourceEditText(localId, edited + "\n; further library edits\n"))
            assertTrue(state.saveSource())
            assertEquals(projectChanges, state.projectSourceChangesSnapshot())
            assertEquals(projectRevision, state.sourceBufferRevision)

            click(scene, render, "Source")
            assertEquals(previousFile, state.selectedFileId)
            state.query = ""
            render()
            click(scene, render, "+ Module")
            awaitComposeValue(render, "Expected a new project module action in the dropdown") {
                Unit.takeIf { nodes(scene).any { it.hasText("New module…") } }
            }
            click(scene, render, "HUD Missile Watermark")
            awaitComposeValue(render, "Expected the dropdown to open the added module in Source") {
                Unit.takeIf { state.selectedFileId == "project/simple_hud_mod.asm" }
            }
            assertTrue("project/simple_hud_mod.asm" in state.disabledProjectModuleFileIds)
            click(scene, render, "Library")
            assertEquals(localId, state.selectedFileId)
        }
    }

    @Test
    fun `library assembly resolves source context and keeps output separate from the project`() = runBlocking {
        val fixture = AsmProjectTestFixture.synthetic(directory, objectSourceTestRom())
        val library = AsmModuleLibrary(File(directory, "library"))
        val module = library.saveCopy("test_hook", "org \$83F020\n  JSL Freespace_Bank83_F000\n")
        val state = AsmWorkspaceState(moduleLibrary = library).apply { bindProject(fixture.projectFile.path, true) }
        val originalProjectReport = state.buildReport
        val originalProjectModules = state.projectModuleFileIds
        state.openSource(module.id)
        val external = assertNotNull(state.sourceIndex(module.id)?.resolveLabel(module.id, 1, "Freespace_Bank83_F000"))
        assertEquals(DOOR_SOURCE_FILE, external.fileId)
        state.openLabel(module.id, 1, external.name)
        assertEquals(DOOR_SOURCE_FILE, state.selectedFileId)
        state.goBack()
        assertEquals(module.id, state.selectedFileId)

        state.assembleLibraryModule(RomParser(fixture.rom))
        val report = assertNotNull(state.libraryBuildReport(module.id))
        assertTrue(report.succeeded, report.output.joinToString("\n"))
        assertEquals(0x83F020, report.symbols.addressAt(module.id, 1))
        assertEquals(originalProjectReport, state.buildReport)
        assertContentEquals(fixture.rom, fixture.romFile.readBytes())
        assertEquals(originalProjectModules, state.projectModuleFileIds)

        assertTrue(state.updateSourceEditText(module.id, module.text + "  JSL MissingLabel\n"))
        assertNull(state.libraryBuildReport(module.id))
        state.assembleLibraryModule(RomParser(fixture.rom))
        val failure = assertNotNull(state.libraryBuildReport(module.id))
        assertFalse(failure.succeeded)
        val diagnostic = failure.diagnostics.first { it.fileId == module.id }
        assertTrue(state.openDiagnostic(diagnostic))
        assertEquals(2, state.selectedLineIndex)
        state.showSourceBrowser()
        assertEquals(DOOR_SOURCE_FILE, state.selectedFileId)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `library modules use the normal source editor save and clone without a project`() = runBlocking {
        val library = AsmModuleLibrary(File(directory, "library"))
        val state = AsmWorkspaceState(moduleLibrary = library)
        val initial = "Entry:\n    nop\n"
        val edited = "Entry:\n    rtl\n"
        val module = library.saveCopy("my_module", initial)
        val clonedId = "library/my_module_copy.asm"

        withModuleWorkspace(state) { scene, render ->
            click(scene, render, "Library")
            state.query = "my module"
            render()
            click(scene, render, "my module")
            assertEquals(module.id, state.selectedFileId)
            val setText = awaitComposeValue(render, "Expected the editable source pane") {
                nodes(scene).firstNotNullOfOrNull { node ->
                    node.config.getOrNull(SemanticsActions.SetText)?.action
                        ?.takeIf { node.config.getOrNull(SemanticsProperties.EditableText)?.text?.contains("Entry:") == true }
                }
            }
            assertTrue(setText(AnnotatedString(edited)))
            assertTrue(state.hasUnsavedSourceChanges(module.id))
            assertTrue(state.unsavedSourceFileIds.isEmpty())
            assertEquals(edited, state.moduleSource(module.id)?.text)
            assertEquals(initial, library.read(module.id)?.text)
            assertTrue(state.undoSourceEdit())
            assertTrue(state.redoSourceEdit())
            click(scene, render, "Save *")
            assertEquals(edited, AsmModuleLibrary(File(directory, "library")).read(module.id)?.text)
            assertFalse(state.hasUnsavedSourceChanges(module.id))

            click(scene, render, "Module settings")
            click(scene, render, "Clone")
            click(scene, render, "Clone")
            assertEquals(clonedId, state.selectedFileId)
            assertContains(assertNotNull(library.read(clonedId)).text, edited)
            assertEquals(edited, library.read(module.id)?.text)

            click(scene, render, "Module settings")
            click(scene, render, "Delete")
            click(scene, render, "Delete")
            assertNull(library.read(clonedId))
            assertEquals(edited, library.read(module.id)?.text)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private suspend fun withModuleWorkspace(
        state: AsmWorkspaceState,
        projectPath: String = "",
        test: suspend (ComposeScene, suspend () -> Unit) -> Unit,
    ) = withHeadlessComposeScene(Constraints(maxWidth = 1100, maxHeight = 800), content = {
        MaterialTheme {
            Row(Modifier.fillMaxSize()) {
                AsmWorkspaceSidebar(
                    state, null, null, projectPath, projectPath.isNotEmpty(), {},
                    modifier = Modifier.width(340.dp),
                )
                AsmWorkspaceCanvas(
                    state,
                    modifier = Modifier.weight(1f),
                    onSaveProject = { error("A library save must not save the project") },
                )
            }
        }
    }, test = test)

    @OptIn(ExperimentalComposeUiApi::class)
    private suspend fun click(scene: ComposeScene, render: suspend () -> Unit, label: String) {
        val onClick = awaitComposeValue(render, "Expected $label") {
            nodes(scene).filter { node ->
                node.hasText(label) || node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
            }.flatMap { node -> generateSequence(node) { it.parent } }
                .firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.OnClick)?.action }
        }
        assertTrue(onClick())
        render()
    }

    private fun SemanticsNode.hasText(label: String): Boolean =
        config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true

    @OptIn(ExperimentalComposeUiApi::class)
    private fun nodes(scene: ComposeScene): Sequence<SemanticsNode> {
        fun descendants(node: SemanticsNode): Sequence<SemanticsNode> =
            sequenceOf(node) + node.children.asSequence().flatMap(::descendants)
        return scene.roots.asSequence().flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
    }

    @Test
    fun `the Queen and Objectives leave a clean build when disabled and assemble together when enabled`() {
        val fixture = AsmProjectTestFixture.create(directory)
        val repo = AsmProjectWorkspaceRepository(starterModules = emptyList())
        val library = AsmModuleLibrary(File(directory, "library"))
        val files = listOf("bundled/metroid_queen.asm", "bundled/objectives_pause_screen.asm").map { id ->
            val module = assertNotNull(library.read(id))
            repo.createModule(fixture.projectFile.path, module.fileName, initialSource = module.text, enabled = false).second
        }
        val project = SmEditProject(fixture.romFile.path).apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        }
        val parser = RomParser(fixture.rom)
        val logs = mutableListOf<String>()
        fun build(): ByteArray {
            logs.clear()
            val result = ProjectFileService.buildRom(project, parser, logs::add, logs::add, fixture.projectFile.path)
            return assertNotNull(result, logs.joinToString("\n")).resultRom
        }
        val reference = assertNotNull(repo.load(fixture.projectFile.path)).referenceWorkspace
        library.editorEntries().forEach { module ->
            val check = AsmModuleAssembler().assemble(module, library, reference, null, fixture.rom)
            assertTrue(check.succeeded, "${module.fileName}: ${check.output.joinToString("\n")}")
        }
        assertContentEquals(fixture.rom, build())
        files.forEach { repo.setModuleEnabled(fixture.projectFile.path, it, true) }
        val built = RomParser(build())
        val effects = SoundEffectPrograms.installed(SpcData.buildInitialSpcRam(built))
        assertEquals(setOf("2:80", "3:30"), assertNotNull(effects).entries.map { it.key }.toSet())
        assertEquals(0x0C40, built.readUInt16At(built.snesToPc(0xA0F7D3)))
        assertEquals(0x5C, built.readByteAt(built.snesToPc(0x8290FF)))
        assertTrue(project.soundEffectPrograms.isEmpty())
    }
}
