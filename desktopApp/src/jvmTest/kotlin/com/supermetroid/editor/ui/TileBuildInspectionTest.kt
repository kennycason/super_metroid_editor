package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.api.DesktopSmeditWorkspaceAccess
import com.supermetroid.editor.api.SmeditTileBuildExplanation
import com.supermetroid.editor.api.SmeditToolEffect
import com.supermetroid.editor.api.SmeditToolRegistry
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.ensureStateManifest
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.io.TempDir
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class TileBuildInspectionTest {
    @TempDir lateinit var directory: File

    private fun editor(parser: RomParser) = EditorState().apply {
        testMode = true
        val input = File(directory, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        initForProject(File(directory, "test.smedit"), SmEditProject(input.path))
        val room = project.getOrCreateRoom(0x9879)
        room.ensureStateManifest(parser)
        loadRoom(0x9879, parser, parser.readRoomHeader(0x9879)!!)
        switchRoomState(room.states[1].id, parser)
    }

    @Test fun `visual tile compares saved working and actual ROM with stable sharing and no inspection side effects`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val stateId = assertNotNull(editor.currentPlmStateId())
        fun inspect() = assertNotNull(RoomBuildInspection.capture(editor, parser, 0x9879, stateId).explain(20, 8, 1))
        assertTrue(editor.saveProject())
        val native = inspect()
        assertEquals("Native", native.owner)
        assertEquals(native.working, native.saved)
        assertEquals(editor.project.rooms.getValue("9879").states.map { it.id }, native.sharingStateIds)
        assertNull(native.built)
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        val bts = editor.readBts(20, 8) xor 1
        editor.setTileProperties(20, 8, 8, bts)
        val working = inspect()
        assertEquals("Visual", working.owner)
        assertEquals(native.saved, working.saved)
        assertEquals(bts, working.working?.bts)
        assertTrue(working.projectDirty)
        val bytesBefore = File(editor.projectFilePath).readBytes()
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        val history = editor.undoStack.toList()
        val registry = SmeditToolRegistry(DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { emptyList() }, { null }))
        val tool = "explain_tile_build"
        assertEquals(SmeditToolEffect.READ_ONLY, registry.definition(tool)?.effect)
        fun read(x: Int, layer: Int = 1) = registry.execute(tool, buildJsonObject {
            put("room_id", "9879"); put("state_id", stateId); put("x", x); put("y", 8); put("layer", layer)
        })
        val turn = read(20)
        assertFalse(turn.isError, turn.outputJson())
        assertEquals(working, Json.decodeFromJsonElement(SmeditTileBuildExplanation.serializer(), turn.output.getValue("data")))
        assertTrue(read(48).isError)
        assertTrue(read(0, 3).isError)
        assertFalse(turn.outputJson().contains(directory.path))
        assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
        assertContentEquals(bytesBefore, File(editor.projectFilePath).readBytes())
        assertEquals(history, editor.undoStack)
        assertTrue(editor.dirty)
        val output = assertNotNull(editor.exportToRom(parser), editor.statusMessage)
        val built = inspect()
        val evidence = assertNotNull(built.built)
        assertEquals("Matches build", built.buildStatus)
        assertEquals(working.working, built.saved)
        assertEquals(built.working, evidence.tile)
        assertTrue(evidence.writeOwners.isNotEmpty())
        val actual = RomParser(File(output).readBytes())
        val stream = actual.parseRoomStatesWithData(0x9879)[evidence.stateIndex].levelDataPtr
        assertEquals(actual.snesToPc(stream), evidence.headerlessPcOffset)
        editor.setTileProperties(20, 8, 8, bts xor 2)
        val stale = inspect()
        assertEquals("Older build", stale.buildStatus)
        assertNotEquals(stale.working, stale.built?.tile)
        assertEquals(built.built, stale.built)
        // Exercise a real failed preview after a successful export. No stale address
        // should survive a failed attempt, even when there is still a ROM on disk.
        editor.project.getOrCreateRoom(0x9879).asmLayoutSourceVersion = 1
        assertNull(editor.buildRomPreview(parser).preview)
        val failed = inspect()
        assertEquals("Build failed", failed.buildStatus)
        assertNull(failed.built)
        assertTrue(File(output).isFile)
        editor.initForProject(File(directory, "other.smedit"), SmEditProject(editor.project.romPath))
        assertNull(editor.lastRoomBuild)
    }

    @Test fun `a new room compares embedded Layer 2 separately from its terrain and never infers a missing layer`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val room = editor.createNewRoom(NewRoomCreationRequest(
            "Inspection", false, area = 0, mapX = 4, mapY = 4, width = 1, height = 1,
            tileset = 6, includeEmbeddedLayer2 = false,
        ), parser)
        val preview = editor.prepareWorkspaceParser(parser)
        val id = room.previewRoomId
        editor.loadRoom(id, preview, assertNotNull(preview.readRoomHeader(id)))
        fun inspect(layer: Int) = assertNotNull(RoomBuildInspection.capture(editor, preview, id, null).explain(0, 0, layer))
        val terrain = assertNotNull(inspect(1).working)
        assertNull(inspect(2).working)
        assertTrue(editor.setEmbeddedBackgroundEnabled(true, preview))
        editor.applyBulkEdits("Background", listOf(TileEdit(0, 0, 0, 0x42, layer = TILE_EDIT_LAYER_2)))
        assertTrue(editor.saveProject())
        val layer = inspect(2)
        assertEquals(room.id, layer.projectRoomId)
        assertEquals("Visual", layer.owner)
        assertEquals(0x42, layer.working?.blockWord)
        assertNull(layer.working?.bts)
        assertEquals(layer.working, layer.saved)
        assertEquals(terrain, inspect(1).working)
        assertTrue(editor.setEmbeddedBackgroundEnabled(false, preview))
        assertNull(inspect(2).working)
        assertEquals(layer.saved, inspect(2).saved)
    }

    @Test fun `headered ROM evidence follows the authored selector order and fails closed without it`() {
        val parser = RomParser(ByteArray(512) { 0x5A } + TestRomHelper.requireRomBytes())
        val project = SmEditProject("headered.smc")
        val result = assertNotNull(RomExporter(project, parser).build())
        assertEquals(512, result.headerSize)
        val id = 0x9879
        val room = project.getOrCreateRoom(id).apply {
            ensureStateManifest(parser)
            asmStateSelectorsSourceVersion = 1
        }
        val stamp = BuildStamp(1, 1, project.asmWorkspace.buildMode)
        val first = room.states.first().id
        fun inspect(output: RomBuildResult?) = RoomBuildEvidence.capture(stamp, project, output, "Failed")
            .inspect(id, null, first, 20, 8, 1)
        assertNull(inspect(result))
        assertNull(inspect(null))
        val order = room.states.map { it.id }.reversed()
        val built = assertNotNull(inspect(result.copy(sourceStateOrder = mapOf(id to order))))
        assertEquals(order.lastIndex, built.stateIndex)
        val stream = parser.parseRoomStatesWithData(id).last().levelDataPtr
        assertEquals(parser.snesToPc(stream) - 512, built.headerlessPcOffset)
    }

    @Test fun `invalid ASM never masquerades as native and never modifies a live manifest`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState()
        val model = editor.project.getOrCreateRoom(0x9879)
        model.asmLayoutSourceVersion = 1
        assertTrue(model.states.isEmpty())
        val inspection = RoomBuildInspection.capture(editor, parser, 0x9879, null)
        val info = assertNotNull(inspection.explain(1, 1, 1))
        assertNull(info.working)
        assertNotNull(info.targetProblem)
        assertNotNull(info.headlessProblem)
        assertTrue(model.states.isEmpty())
        assertFalse(editor.dirty)
        assertNull(inspection.explain(-1, 1, 1))
        assertNull(RoomBuildInspection.capture(editor, parser, 0x9879, "unknown").explain(1, 1, 1))
    }

    @Test fun `default state reads never create a manifest in the live project`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState()
        val id = 0x9879
        val inspection = RoomBuildInspection.capture(editor, parser, id, null)
        val tile = assertNotNull(inspection.explain(1, 1, 1))
        assertNotNull(tile.working)
        assertEquals("state-${parser.parseRoomStatesWithData(id).size}", tile.stateId)
        assertEquals("Native", tile.owner)
        assertTrue(editor.project.rooms.isEmpty())
        assertTrue(editor.undoStack.isEmpty())
    }

    @Test fun `scope prompt never applies an old gesture to a different state or a failed fork`() {
        val session = RoomLayoutEditSession()
        val prompt = LayoutEditingContext(1, "a", "A", "shared", listOf("a", "b"), listOf("A", "B"),
            listOf("a", "b"), listOf("A", "B"), null, false, false)
        var calls = 0
        session.queue(prompt) { calls++ }
        session.resolve(prompt.copy(stateId = "b"), LayoutEditScope.ALL_SHARING_STATES) { error("wrong state") }
        session.queue(prompt) { calls++ }
        session.resolve(prompt, LayoutEditScope.THIS_STATE) { false }
        assertEquals(0, calls)
        assertNull(session.pending)
        session.queue(prompt) { calls++ }
        session.resolve(prompt, LayoutEditScope.THIS_STATE) { true }
        assertEquals(1, calls)
    }

    @Test fun `narrow room sidebar explains a map selection and sends navigation to the tile`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        editor.mapSelStart = 20 to 8
        editor.mapSelEnd = 20 to 8
        val runtime = buildRoomRuntimeSnapshot(parser.readRoomHeader(0x9879)!!, parser, editor, AsmWorkspaceState())
        withHeadlessComposeScene(Constraints.fixed(298, 960), content = {
            MaterialTheme { Column { ExplainRoomBuild(editor, parser, runtime, editor.currentPlmStateId()!!, RoomRuntimeNavigation()) } }
        }) { scene, render ->
            fun descendants(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::descendants)
            fun nodes() = scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
            fun label(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
            suspend fun click(text: String) {
                val node = awaitComposeValue(render, "Missing $text") {
                    nodes().firstOrNull { n -> n.config.contains(SemanticsActions.OnClick) && descendants(n).any { label(it) == text } }
                }
                assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            click("Explain this build")
            click("Show tile")
            assertTrue(nodes().any { label(it).contains("0x9879") })
            assertEquals(20, editor.scrollTargetBlockX)
            assertEquals(8, editor.scrollTargetBlockY)
            assertTrue(nodes().any { label(it).contains("state-1") && label(it).contains("state-2") })
            click("Doors")
            click("Next")
            awaitComposeValue(render, "Missing second door") {
                nodes().firstOrNull { label(it).startsWith("Row 2 of") }
            }
            click("Tiles")
            click("Show tile")
            assertFalse(editor.dirty)
        }
    }
}
