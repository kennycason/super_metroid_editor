package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.supermetroid.editor.ai.*
import com.supermetroid.editor.api.*
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class AiRoomDraftTest {
    @TempDir lateinit var temporary: File
    private val editor = EditorState().apply { testMode = true }
    private val provider = RevisionProvider()
    private lateinit var controller: DesktopSmeditMutationController
    private lateinit var registry: SmeditToolRegistry

    private suspend fun workspace(
        parser: RomParser, synthetic: Boolean = false, client: AiProvider = provider,
    ): AiWorkspaceState {
        editor.installDetachedAiPlanningProject(SmEditProject(romPath = "test.sfc"))
        val access = DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { emptyList() }, { null })
        val workspace = if (!synthetic) access else object : SmeditWorkspaceAccess by access {
            override fun workspaceSummary() = SmeditWorkspaceSummary(projectLoaded = true)
        }
        registry = SmeditToolRegistry(workspace)
        controller = DesktopSmeditMutationController(editor, workspace, parser = { parser })
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null }.also { it.save(AiProviderId.OPENAI, "test-key") },
            conversationStore = AiConversationStore(temporary),
            providerList = listOf(client), toolRegistry = registry, mutationController = controller,
        )
        state.refreshModels()
        state.selectModel(state.models.single().id)
        return state
    }

    private fun call(id: String, bts: Int): AiToolCall {
        val json = """{"room_id":"91F8","state_scope":"all_states","tile_edits":[{"x":1,"y":2,"bts":$bts}]}"""
        return AiToolCall(id, "set_room_tiles", Json.parseToJsonElement(json).jsonObject, json)
    }

    @Test fun `inspection uses the drawn bounds after fitting panning and zoom`() {
        val fit = DraftViewport(IntSize(400, 300), 80, 40, 1f, Offset.Zero)
        assertNull(fit.blockAt(Offset(0f, 49f)))
        assertEquals(0, fit.blockAt(Offset(0f, 50f)))
        assertEquals(3199, fit.blockAt(Offset(399f, 249f)))
        assertNull(fit.blockAt(Offset(399f, 250f)))
        val zoom = DraftViewport(IntSize(400, 300), 80, 40, 4f, Offset(-9000f, -9000f))
        assertEquals(3199, zoom.blockAt(Offset(399f, 299f)))
        assertEquals(Offset(380f, 280f), zoom.corner(3199))
    }

    @Test fun `revise replaces one draft only on a successful turn and saves no preview data`() = runBlocking<Unit> {
        val state = workspace(RomParser(roomTileTestRom()), synthetic = true)
        val initial = state.executeToolCall(registry, call("initial", 33))
        assertFalse(initial.isError, initial.output.toString())
        val original = state.pendingMutation!!.id
        provider.action = { execute ->
            assertTrue(execute(call("unrequested", 55)).isError)
        }
        state.send("Explain this proposal")
        assertContains(provider.context, "Do not stage another")
        assertEquals(original, state.pendingMutation!!.id)

        state.requestRoomChanges(original)
        provider.action = { execute ->
            assertTrue(execute(call("invalid", 256)).isError)
        }
        state.send("Try a bad value")
        assertFalse(state.revisingRoom)
        assertEquals(original, state.pendingMutation!!.id)

        state.requestRoomChanges(original)
        provider.action = { execute ->
            assertFalse(execute(call("failed", 44)).isError)
            error("No reply")
        }
        state.send("Try 44")
        assertEquals(original, state.pendingMutation!!.id)
        assertEquals(AiToolActivityStatus.FAILED, state.toolActivity.last().status)

        state.requestRoomChanges(original)
        val staged = CompletableDeferred<Unit>()
        provider.action = { execute ->
            assertFalse(execute(call("cancelled", 45)).isError)
            staged.complete(Unit)
            awaitCancellation()
        }
        val job = launch { state.send("Try 45") }
        withTimeout(5_000) { staged.await() }
        job.cancelAndJoin()
        assertEquals(original, state.pendingMutation!!.id)
        assertFalse(state.revisingRoom)
        assertFalse(controller.canUndo)
        assertTrue(editor.project.rooms.isEmpty())

        state.requestRoomChanges(original)
        provider.action = { execute ->
            assertContains(provider.context, "complete replacement")
            assertEquals(listOf("set_room_tiles"), provider.mutations)
            assertContains(provider.prompt, call("initial", 33).rawArguments)
            assertFalse(execute(call("replacement", 46)).isError)
            assertEquals(original, state.pendingMutation!!.id)
            assertTrue(execute(call("duplicate", 47)).isError)
        }
        state.send("Use 46 instead")
        val replacement = state.pendingMutation!!.id
        assertNotEquals(original, replacement)
        assertFails { controller.approve(original) }
        state.approvePendingMutation(original)
        state.rejectPendingMutation(original)
        assertEquals(replacement, state.pendingMutation?.id)
        assertEquals(listOf(AiToolActivityStatus.SUPERSEDED, AiToolActivityStatus.AWAITING_APPROVAL),
            state.conversationItems.filterIsInstance<AiMutationPlanMessage>().map { it.status })
        val draft = controller.roomDraft(replacement, "state-1")
        assertEquals(46, levelBtsAt(draft.after.data, 1, 2, 16))
        assertContains(draft.after.describeBlock(33), "(1, 2)")
        assertContains(draft.after.describeBlock(33), "BTS 2E")
        assertTrue(editor.project.rooms.isEmpty())
        assertFalse(state.canUndoAiMutation)
        state.approvePendingMutation()
        assertTrue(state.canUndoAiMutation)
        state.undoAiMutation()
        assertFalse(state.canUndoAiMutation)
        assertTrue(state.canRedoAiMutation)
        assertTrue(editor.project.rooms.isEmpty())
        state.redoAiMutation()
        assertTrue(editor.project.rooms.isNotEmpty())
        val stored = AiConversationStore(temporary).loadActive(AiProviderId.OPENAI)!!
        assertTrue(stored.items.any { it.status == "SUPERSEDED" })
        assertFalse(stored.toString().contains("Previous set_room_tiles arguments"))
        assertFalse(stored.toString().contains("levelDataBase64"))
    }

    @Test fun `revise through OpenAI tool rounds uses the most recent arguments and keeps layouts local`() = runBlocking<Unit> {
        val requests = mutableListOf<JsonObject>()
        val transport = AiHttpTransport { method, _, _, body ->
            if (method == "GET") return@AiHttpTransport AiHttpResponse(200, """{"data":[{"id":"gpt-5.2"}]}""")
            requests += Json.parseToJsonElement(body!!).jsonObject
            val n = requests.size
            val reply = if (n % 2 == 1) {
                val args = JsonPrimitive(call("draft", n).rawArguments)
                """{"id":"step$n","output":[{"type":"function_call","call_id":"call$n","name":"set_room_tiles","arguments":$args}]}"""
            } else """{"id":"step$n","output_text":"Ready for approval."}"""
            AiHttpResponse(200, reply)
        }
        val state = workspace(RomParser(roomTileTestRom()), synthetic = true,
            client = OpenAiProvider(transport, "https://example.invalid/v1"))
        state.send("Change the BTS byte")
        for (previous in listOf(1, 3)) {
            val id = state.pendingMutation!!.id
            val preview = controller.roomDraft(id, "state-1")
            assertEquals(previous, levelBtsAt(preview.after.data, 1, 2, 16))
            state.requestRoomChanges(id)
            state.send("Increase it by two")
            val request = requests[previous + 1]
            assertEquals("step${previous + 1}", request.getValue("previous_response_id").jsonPrimitive.content)
            assertContains(request.getValue("input").jsonPrimitive.content, call("draft", previous).rawArguments)
            val tools = request.getValue("tools").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content }
            assertTrue("set_room_tiles" in tools && "inspect_room_tiles" in tools && "create_room" !in tools)
            assertContains(requests.last().getValue("input").toString(), "approval_required")
            assertNotEquals(id, state.pendingMutation?.id)
            assertTrue(requests.none { it.toString().contains(java.util.Base64.getEncoder().encodeToString(preview.after.data)) })
        }
        assertEquals(6, requests.size)
        assertEquals(5, levelBtsAt(controller.roomDraft(state.pendingMutation!!.id, "state-2").after.data, 1, 2, 16))
        state.rejectPendingMutation()
        assertFalse(controller.canUndo)
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test fun `room preview controls compare states and layers without changing live selection`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val state = workspace(parser)
        editor.loadRoom(0x92FD, parser, requireNotNull(parser.readRoomHeader(0x92FD)))
        val selection = editor.currentRoomId to editor.currentStateIndex
        val original = editor.workingLevelData!!.copyOf()
        val status = editor.dirty to editor.editVersion
        val result = state.executeToolCall(registry, call("pending", 137))
        assertFalse(result.isError, result.output.toString())
        withHeadlessComposeScene(Constraints.fixed(650, 950), content = {
            CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                MaterialTheme { AiWorkspaceCanvas(state, Modifier.fillMaxSize(), showHeader = false) }
            }
        }) { scene, render ->
            fun tree(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::tree)
            fun nodes() = scene.roots.flatMap { tree(it.semanticsOwner.unmergedRootSemanticsNode) }
            fun text(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
            suspend fun click(label: String) {
                val node = awaitComposeValue(render, "Missing $label") {
                    nodes().lastOrNull { it.config.contains(SemanticsActions.OnClick) && tree(it).any { n -> text(n) == label } }
                }
                assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            suspend fun image(label: String) {
                awaitComposeValue(render, "Missing image $label") {
                    nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true }
                }
            }
            image("Proposed · state-1 · Combined")
            click("Before")
            image("Before · state-1 · Combined")
            click("Highlight")
            click("Combined ▾")
            click("Terrain")
            image("Before · state-1 · Terrain")
            click("After")
            click("state-1 ▾")
            click("state-2")
            image("Proposed · state-2 · Combined")
            click("Expand")
            click("+")
            assertTrue(nodes().any { text(it) == "2×" })
            val canvas = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == "ai-preview-image" }
            val point = canvas.boundsInRoot.center
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            render()
            assertTrue(nodes().any { text(it).startsWith("(") && "BTS " in text(it) })
            click("Before")
            image("Before · state-2 · Combined")
            assertTrue(nodes().any { text(it) == "2×" })
            click("Fit")
            click("Close")
            click("Revise")
            assertTrue(state.revisingRoom)
            click("Cancel revision")
            assertFalse(state.revisingRoom)
            assertEquals(selection, editor.currentRoomId to editor.currentStateIndex)
            assertEquals(status, editor.dirty to editor.editVersion)
            assertContentEquals(original, editor.workingLevelData)
            assertFalse(controller.canUndo)
            state.rejectPendingMutation()
            render()
            assertTrue(nodes().none { it.config.getOrNull(SemanticsProperties.TestTag) == "ai-room-preview" })
        }
    }

    private class RevisionProvider : AiProvider {
        override val id = AiProviderId.OPENAI
        lateinit var action: suspend (suspend (AiToolCall) -> SmeditToolResult) -> Unit
        var prompt = ""
        var context = ""
        var mutations = emptyList<String>()
        override suspend fun listModels(apiKey: String) = listOf(AiModel("test-model"))
        override suspend fun createResponse(
            apiKey: String, modelId: String, prompt: String, previousResponseId: String?, runtimeContext: String?,
            toolDefinitions: List<SmeditToolDefinition>, executeTool: (suspend (AiToolCall) -> SmeditToolResult)?,
        ): AiChatReply {
            this.prompt = prompt
            context = runtimeContext.orEmpty()
            mutations = toolDefinitions.filter { it.effect == SmeditToolEffect.MUTATION }.map { it.name }
            action(requireNotNull(executeTool))
            return AiChatReply("response", "Review the draft.")
        }
    }
}
