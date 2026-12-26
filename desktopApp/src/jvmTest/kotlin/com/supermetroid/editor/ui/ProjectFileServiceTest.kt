package com.supermetroid.editor.ui

import com.supermetroid.editor.data.CommunitySamusSpriteSource
import com.supermetroid.editor.data.CommunitySamusInjectionArtifact
import com.supermetroid.editor.data.CustomAsmEntry
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.data.PatchSortOrder
import com.supermetroid.editor.data.ProjectPaths
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.RoomHeaderChange
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomWritePlan
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertFalse

class ProjectFileServiceTest {
    @TempDir
    lateinit var tempDir: File

    @Test
    fun `oversized segment reaches the failed planner with its owner and allowed bank intact`() {
        val parser = TestRomHelper.requireRomParser()
        val base = File(tempDir, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        val project = SmEditProject(base.path)
        project.customAsm["DCFF:shotAi"] = CustomAsmEntry("EA ".repeat(0x8001))
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(tempDir, "blocked.smedit"), project)
        }
        val result = editor.buildRomPreview(parser)
        assertNull(result.preview)
        val plan = requireNotNull(result.spacePlan) { result.error.orEmpty() }
        val failure = requireNotNull(plan.allocationFailure) { result.error.orEmpty() }
        assertEquals("custom-asm:project", failure.request.owner)
        assertEquals(0x8001, failure.request.size)
        assertTrue(failure.exceedsBank)
        assertEquals(listOf(0xA0), plan.blockedBanks().map { it.bank })
        assertTrue(result.error.orEmpty().contains(failure.request.id))
        assertTrue(editor.logHistory.snapshot().any { it.isError && failure.request.id in it.message })
        assertTrue(parser.copyRomData().contentEquals(base.readBytes()))
        assertTrue(tempDir.listFiles().orEmpty().none { it != base && it.extension in listOf("sfc", "smc", "ips") })
    }

    @Test
    fun `both async exports keep every room blocker and the build context after the status changes`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val base = File(tempDir, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        val project = SmEditProject(base.path)
        project.getOrCreateRoom(0x91F8).roomHeaderChange = RoomHeaderChange(mapX = 100)
        project.getOrCreateRoom(0x92FD).roomHeaderChange = RoomHeaderChange(mapX = 101)
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(tempDir, "blocked.smedit"), project)
        }
        for (ips in listOf(false, true)) {
            val start = editor.logHistory.snapshot().size
            assertNull(if (ips) editor.exportToIpsAsync(parser) else editor.exportToRomAsync(parser))
            assertTrue(editor.statusIsError)
            val summary = editor.statusMessage
            assertTrue(summary.startsWith("Export blocked by 2 preflight error"), summary)
            editor.postStatus("Another action")
            val entries = editor.logHistory.snapshot().drop(start)
            assertTrue(entries.any { it.message.startsWith("[EXPORT] Starting export") })
            val errors = entries.filter { it.isError }.map { it.message }
            assertTrue(errors.any { "[\$91F8]" in it && "Map rectangle (100," in it })
            assertTrue(errors.any { "[\$92FD]" in it && "Map rectangle (101," in it })
            assertEquals(1, errors.count { summary in it })
            assertEquals("Another action", entries.last().message)
        }
        assertTrue(tempDir.listFiles().orEmpty().none { it != base && it.extension in listOf("sfc", "smc", "ips") })
    }

    @Test
    fun `saving omits empty rooms on disk without removing live undo identities`() {
        val projectFile = File(tempDir, "empty-room.smedit")
        val project = SmEditProject("base.smc")
        val liveRoom = project.getOrCreateRoom(0x91F8)
        assertTrue(ProjectFileService.saveProject(project, projectFile.path, null, false) {})
        org.junit.jupiter.api.Assertions.assertSame(liveRoom, project.rooms["91F8"])
        assertTrue(ProjectFileService.loadProject(projectFile).rooms.isEmpty())
    }

    @Test
    fun `source project save uses an immutable snapshot and does not clear newer GUI edits`() = runBlocking {
        val file = File(tempDir, "Async Source.smedit").apply { writeText("{}") }
        val project = SmEditProject("base.smc").apply { buildName = "before" }
        val state = EditorState().apply { testMode = true; initForProject(file, project); markDirty() }
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var capturedText = ""
        val save = async {
            state.saveProjectAsync { text, path ->
                assertEquals(file.absolutePath, path)
                capturedText = text
                started.complete(Unit)
                release.await()
                true
            }
        }
        try {
            withTimeout(5_000) { started.await() }
            assertTrue(state.projectSaveInProgress)
            project.buildName = "newer"
            state.markDirty() // Assigning dirty=true again must still advance the revision.
            release.complete(Unit)
            assertTrue(save.await())
            assertTrue(state.dirty)
            assertTrue(capturedText.contains("\"buildName\":\"before\""))
            assertFalse(capturedText.contains("\"buildName\":\"newer\""))
            assertTrue(state.saveProjectAsync())
            assertFalse(state.dirty)
            assertFalse(state.projectSaveInProgress)
            assertEquals("newer", ProjectFileService.loadProject(file).buildName)
        } finally { release.complete(Unit); save.await() }
    }

    @Test
    fun `a synchronous save cannot overtake a delayed save and an explicit save queues the newest revision`() = runBlocking<Unit> {
        val file = File(tempDir, "Order.smedit")
        val project = SmEditProject("base.smc").apply { buildName = "before" }
        val state = EditorState().apply { testMode = true; initForProject(file, project); markDirty() }
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val older = async {
            state.saveProjectAsync { text, path ->
                started.complete(Unit)
                release.await()
                ProjectFileService.saveSerializedProject(text, path, {})
            }
        }
        try {
            withTimeout(5_000) { started.await() }
            state.setProjectBuildName("newer")
            assertFalse(state.saveProject())
            assertTrue(state.dirty)
            val newer = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { state.saveProjectAsync() }
            assertFalse(newer.isCompleted)
            release.complete(Unit)
            assertTrue(older.await())
            assertTrue(newer.await())
            assertEquals("newer", ProjectFileService.loadProject(file).buildName)
            assertFalse(state.dirty)
        } finally {
            release.complete(Unit)
        }
    }

    @Test
    fun `a project switch invalidates both in-flight and queued saves`() = runBlocking<Unit> {
        val first = File(tempDir, "First.smedit")
        val second = File(tempDir, "Second.smedit")
        val state = EditorState().apply { testMode = true; initForProject(first, SmEditProject("a.smc")) }
        val gate = CompletableDeferred<Unit>()
        val writing = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            state.saveProjectAsync { _, _ -> gate.await(); true }
        }
        val queued = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            state.saveProjectAsync { _, _ -> error("A stale queued save must never run") }
        }
        state.initForProject(second, SmEditProject("b.smc"))
        state.markDirty()
        gate.complete(Unit)
        assertFalse(writing.await())
        assertFalse(queued.await())
        assertTrue(state.dirty)
        assertFalse(second.exists())
    }

    @Test
    fun `failed project persistence blocks ROM and IPS publication`() = runBlocking<Unit> {
        val base = File(tempDir, "base.smc").apply { writeBytes(ByteArray(0x8000)) }
        val parser = RomParser(base.readBytes())
        val state = EditorState().apply {
            testMode = true
            initForProject(File(tempDir, "bad.smedit").apply { mkdir() }, SmEditProject(base.absolutePath))
            markDirty()
        }
        assertNull(state.exportToRom(parser))
        assertNull(state.exportToIps(parser))
        assertNull(state.exportToIpsAsync(parser))
        assertFalse(state.romBuildInProgress)
        assertTrue(state.logHistory.snapshot().any { it.isError && it.message.startsWith("Save failed: ") })
        assertTrue(state.dirty)
        val output = ProjectPaths(File(state.projectFilePath)).romOutput(state.project)
        assertFalse(output.exists())
        assertFalse(File(tempDir, "${output.nameWithoutExtension}.ips").exists())
    }

    @Test
    fun `IPS publication stages both files from the verified bytes before replacing the existing ROM`() {
        val original = ByteArray(0x8000)
        val patched = original.copyOf().apply { this[42] = 7 }
        val base = File(tempDir, "base.sfc").apply { writeBytes(original) }
        val project = SmEditProject(base.path)
        val file = File(tempDir, "test.smedit")
        val rom = ProjectPaths(file).romOutput(project).apply { writeText("previous build") }
        val ips = File(tempDir, "${rom.nameWithoutExtension}.ips").apply { mkdir() }
        val exporter = RomExporter(project, RomParser(original), projectFilePath = file.path)
        val verified = RomBuildResult(
            original, original, patched, 0, RomWritePlan(original).report(),
            roomsPatched = 0, patchesApplied = 1, musicPatched = 0, graphicsPatched = 0,
            samusPatched = 0, minimapPatched = 0, textPatched = 0, asmPatched = 0,
        )
        assertNull(exporter.export(verified, includeIps = true))
        assertEquals("previous build", rom.readText())
        assertTrue(ips.delete())
        assertEquals(ips.path, exporter.export(verified, includeIps = true))
        assertTrue(base.readBytes().contentEquals(original))
        assertTrue(rom.readBytes().contentEquals(patched))
        assertTrue(ips.readBytes().contentEquals(buildIpsPatch(original, patched)))
    }

    @Test
    fun `async ROM export stops if the selected project changes before suspension resumes`() = runBlocking<Unit> {
        val first = File(tempDir, "First.smedit").apply { writeText("{}") }
        val second = File(tempDir, "Second.smedit").apply { writeText("{}") }
        val state = EditorState().apply { testMode = true; initForProject(first, SmEditProject("one.smc")) }
        val oldHistory = state.logHistory
        val output = state.exportToRomAsync(RomParser(ByteArray(0x8000))) {
            state.initForProject(second, SmEditProject("two.smc"))
        }
        oldHistory.log("ERROR: from previous project")
        assertTrue(state.logHistory.snapshot().none { it.isError || "First.smedit" in it.message || "Preparing ROM" in it.message })
        assertTrue(state.statusMessage.isEmpty())
        assertNull(output)
        assertFalse(state.romBuildInProgress)
        assertEquals(second.absolutePath, state.projectFilePath)
        assertEquals("{}", first.readText())
        assertEquals("{}", second.readText())
    }

    @Test
    fun `execution keeps a clean build mode and persists an ASM draft before snapshotting`() = runBlocking<Unit> {
        val sources = asmEditorTestWorkspace(tempDir, "; original")
        val file = File(tempDir, "Test.smedit")
        val project = SmEditProject("base.sfc").apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.PATCHED_ROM
        }
        val state = EditorState().apply {
            testMode = true
            initForProject(file, project)
            attachAsmWorkspaceState(sources)
        }
        assertTrue(state.saveForExecution())
        assertEquals(ProjectRomBuildMode.PATCHED_ROM, ProjectFileService.loadProject(file).asmWorkspace.buildMode)
        val bank = "bank_8F.asm"
        sources.openSource(bank, 0)
        assertTrue(sources.updateSourceEditText(bank, "; draft"))
        val parser = RomParser(ByteArray(0x8000))
        assertNull(state.exportToIps(parser))
        assertTrue(sources.hasUnsavedSourceChanges(bank))
        assertTrue(state.saveProjectWithSources(parser))
        assertEquals("; draft", File(tempDir, "asm/overrides/src/$bank").readText())
        assertEquals(ProjectRomBuildMode.ASM_SOURCE, ProjectFileService.loadProject(file).asmWorkspace.buildMode)
        assertFalse(sources.hasUnsavedSourceChanges(bank))
        assertFalse(state.dirty)
    }

    @Test
    fun `the export log preserves the reason an ASM source could not be saved`() = runBlocking<Unit> {
        val sources = asmEditorTestWorkspace(tempDir, "; original")
        val state = EditorState().apply {
            testMode = true
            initForProject(File(tempDir, "Test.smedit"), SmEditProject("base.sfc").apply { asmWorkspace.enabled = true })
            attachAsmWorkspaceState(sources)
        }
        val bank = "bank_8F.asm"
        sources.openSource(bank, 0)
        assertTrue(sources.updateSourceEditText(bank, "; draft"))
        val outside = File(sources.projectWorkspace!!.root, "overrides/src/$bank")
        outside.parentFile.mkdirs()
        outside.writeText("; external edit")
        assertNull(state.exportToRomAsync(RomParser(ByteArray(0x8000))))
        val reason = requireNotNull(sources.error)
        assertTrue(reason.contains(bank))
        assertTrue(state.logHistory.snapshot().any { it.isError && reason in it.message })
        assertEquals("; external edit", outside.readText())
    }

    @Test
    fun `execution cannot adopt an ASM buffer from a previously bound project`() = runBlocking<Unit> {
        val sources = asmEditorTestWorkspace(tempDir, "; original")
        sources.openSource("bank_8F.asm", 0)
        assertTrue(sources.updateSourceEditText("bank_8F.asm", "; work in progress"))
        val file = File(tempDir, "New.smedit")
        val state = EditorState().apply {
            testMode = true
            initForProject(file, SmEditProject("base.sfc").apply { asmWorkspace.enabled = true })
            attachAsmWorkspaceState(sources)
        }
        assertFalse(state.saveForExecution())
        assertTrue(sources.hasUnsavedSourceChanges("bank_8F.asm"))
        assertFalse(file.exists())
    }

    @Test
    fun `failed async project save keeps pending changes unsaved`() = runBlocking {
        val file = File(tempDir, "Save Failure.smedit").apply { writeText("{}") }
        val state = EditorState().apply { testMode = true; initForProject(file, SmEditProject("base.smc")); markDirty() }
        assertFalse(state.saveProjectAsync { _, _ -> false })
        assertTrue(state.dirty)
        assertFalse(state.projectSaveInProgress)
        assertEquals("{}", file.readText())
    }

    @Test
    fun `project file preserves patch browser settings`() {
        val projectFile = File(tempDir, "patch-browser.smedit")
        val project = SmEditProject(romPath = "base.smc").also {
            it.generalSettings.patchBrowser.sortOrder = PatchSortOrder.NAME_DESCENDING
            it.generalSettings.patchBrowser.favoritesFirst = false
            it.generalSettings.patchBrowser.favoritePatchIds += "config_environmental_damage"
        }

        assertTrue(ProjectFileService.saveProject(project, projectFile.absolutePath, null, false) {})
        val reopened = ProjectFileService.loadProject(projectFile)

        assertEquals(PatchSortOrder.NAME_DESCENDING, reopened.generalSettings.patchBrowser.sortOrder)
        assertEquals(false, reopened.generalSettings.patchBrowser.favoritesFirst)
        assertEquals(
            listOf("config_environmental_damage"),
            reopened.generalSettings.patchBrowser.favoritePatchIds,
        )
    }

    @Test
    fun `current project save is stable and does not create schema upgrade sidecars`() {
        val projectFile = File(tempDir, "test.smedit")
        val project = SmEditProject("base.smc")
        assertTrue(ProjectFileService.saveProject(project, projectFile.path, null, false) {})
        val original = projectFile.readText()
        val reopened = ProjectFileService.loadProject(projectFile)
        assertEquals(project.projectId, reopened.projectId)
        assertTrue(ProjectFileService.saveProject(reopened, projectFile.path, null, false) {})
        assertEquals(original, projectFile.readText())
        assertEquals(listOf("test.smedit"), tempDir.listFiles()!!.map { it.name })
    }

    @Test
    fun `project file preserves portable community Samus source metadata and bytes`() {
        val projectFile = File(tempDir, "community-samus.smedit")
        val source = CommunitySamusSpriteSource(
            formatId = "spritesomething-f3428d26",
            pngBase64 = "iVBORw0KGgo=",
            sha256 = "ab".repeat(32),
            sourceName = "samus_test.png",
            displayName = "Test Samus",
            authors = listOf("Sprite Artist"),
            category = "Custom",
            catalogName = "samus_test",
            catalogVersion = 3,
            catalogRevision = "12".repeat(20),
            sourceUrl = "https://example.invalid/samus_test.png",
            injectionArtifact = CommunitySamusInjectionArtifact(
                formatId = CommunitySamusInjectionArtifact.MAP_RANDOMIZER_IPS_V1,
                ipsBase64 = "UEFUQ0hFT0Y=",
                sha256 = "cd".repeat(32),
                baseRomSha256 = "ef".repeat(32),
                baseRomSize = 0x300000,
                outputRomSize = 0x400000,
                providerRevision = "34".repeat(20),
                sourceSheetSha256 = "ab".repeat(32),
                sourceUrl = "https://example.invalid/samus_test.ips",
            ),
        )
        val project = SmEditProject(romPath = "base.smc").also {
            it.customGfx.samusCommunitySource = source
        }

        assertTrue(ProjectFileService.saveProject(project, projectFile.absolutePath, null, false) {})
        val reopened = ProjectFileService.loadProject(projectFile)

        assertEquals(source, reopened.customGfx.samusCommunitySource)
        assertEquals(SmEditProject.CURRENT_PROJECT_FORMAT_VERSION, reopened.projectFormatVersion)
    }

    @Test
    fun `project file preserves the opt-in ASM workspace contract`() {
        val projectFile = File(tempDir, "asm-project.smedit")
        val project = SmEditProject(romPath = "base.smc").also {
            it.asmWorkspace.enabled = true
            it.asmWorkspace.sourceRevision = "11c906f547ed"
            it.asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        }

        assertTrue(ProjectFileService.saveProject(project, projectFile.absolutePath, null, false) {})
        val reopened = ProjectFileService.loadProject(projectFile)

        assertTrue(reopened.asmWorkspace.enabled)
        assertEquals("11c906f547ed", reopened.asmWorkspace.sourceRevision)
        assertEquals(ProjectRomBuildMode.ASM_SOURCE, reopened.asmWorkspace.buildMode)
        assertEquals(SmEditProject.CURRENT_PROJECT_FORMAT_VERSION, reopened.projectFormatVersion)
    }

    @Test
    fun `loaded ROM build refuses to ignore saved ASM source overrides`() {
        val projectFile = File(tempDir, "asm-edited.smedit").apply { writeText("{}") }
        val override = File(tempDir, "asm/overrides/src/bank_90.asm")
        override.parentFile.mkdirs()
        override.writeText("; saved project edit")
        val project = SmEditProject(romPath = "base.smc").also {
            it.asmWorkspace.enabled = true
            it.asmWorkspace.buildMode = ProjectRomBuildMode.PATCHED_ROM
        }
        val messages = mutableListOf<String>()

        val result = ProjectFileService.buildRom(
            project = project,
            romParser = RomParser(ByteArray(0x300000)),
            onLog = messages::add,
            onStatus = messages::add,
            projectFilePath = projectFile.absolutePath,
        )

        assertNull(result)
        assertTrue(messages.any { it.contains("cannot ignore saved ASM source edits") })
    }
}
