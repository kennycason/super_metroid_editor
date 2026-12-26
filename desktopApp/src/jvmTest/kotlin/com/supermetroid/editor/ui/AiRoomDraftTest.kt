package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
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
            currentProjectId = { editor.project.projectId },
        )
        state.refreshModels()
        state.selectModel(state.models.single().id)
        return state
    }

    private fun call(id: String, bts: Int): AiToolCall {
        val json = """{"room_id":"91F8","state_scope":"all_states","tile_edits":[{"x":1,"y":2,"bts":$bts}]}"""
        return AiToolCall(id, "set_room_tiles", Json.parseToJsonElement(json).jsonObject, json)
    }

    @Test fun `Auto applies each finished turn before the next inspection and retains independent undo steps`() = runBlocking<Unit> {
        val state = workspace(RomParser(roomTileTestRom()), synthetic = true)
        var turn = 0
        provider.action = { execute ->
            assertTrue(state.requestInFlight)
            assertNull(state.pendingMutation)
            assertContains(provider.context, "Auto is enabled")
            if (turn > 0) {
                assertContains(provider.context, "APPLIED")
                assertContains(provider.prompt, "Two tile changes")
                assertEquals(turn, editor.project.rooms.getValue("91F8").levelResourceOperations.values.single().size)
            }
            if (++turn <= 2) {
                assertFalse(execute(call("edit-$turn", 32 + turn)).isError)
                assertNotNull(state.pendingMutation)
                assertEquals(turn - 1, editor.project.rooms["91F8"]?.levelResourceOperations?.values?.single()?.size ?: 0)
            }
        }
        state.setAutoEnabled(true)
        state.send("Two tile changes")
        assertEquals(3, turn)
        assertFalse(state.interactionInFlight)
        assertNull(state.pendingMutation)
        assertFalse(state.canContinue)
        assertEquals(1, state.messages.count { it.role == AiChatRole.USER })
        assertEquals(List(2) { AiToolActivityStatus.APPLIED }, state.toolActivity.map { it.status })
        assertEquals(2, state.conversationItems.filterIsInstance<AiMutationNotice>().count { it.title == "Applied by Auto" })
        state.undoAiMutation()
        assertEquals(1, editor.project.rooms.getValue("91F8").levelResourceOperations.values.single().size)
        state.undoAiMutation()
        assertTrue(editor.project.rooms.isEmpty())
        state.redoAiMutation()
        assertTrue(editor.project.rooms.isNotEmpty())
    }

    @Test fun `Auto stops at a stale edit and leaves the current plan for manual review`() = runBlocking<Unit> {
        val state = workspace(RomParser(roomTileTestRom()), synthetic = true)
        var turns = 0
        provider.action = { execute ->
            turns++
            assertFalse(execute(call("stale", 33)).isError)
            editor.project.getOrCreateRoom(0x91F8).stateDataChange =
                com.supermetroid.editor.data.StateDataChange(musicTrack = 5)
        }
        state.setAutoEnabled(true)
        state.send("One tile change")
        assertEquals(1, turns)
        assertTrue((state.conversationItems.last() as AiMutationNotice).isError)
        assertFalse(state.autoEnabled)
        assertNotNull(state.pendingMutation)
        assertFalse(controller.canUndo)
        assertTrue(editor.project.rooms.getValue("91F8").levelResourceOperations.isEmpty())
        state.setAutoEnabled(true)
        assertFalse(state.autoEnabled)
        state.rejectPendingMutation()
        assertEquals(5, editor.project.rooms.getValue("91F8").stateDataChange?.musicTrack)
    }

    @Test fun `turning off Auto or cancelling while a proposal is pending prevents application and follow ups`() = runBlocking<Unit> {
        val state = workspace(RomParser(roomTileTestRom()), synthetic = true)
        for (cancel in listOf(false, true)) {
            state.setAutoEnabled(true)
            val ready = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            provider.action = { execute ->
                assertFalse(execute(call("draft-$cancel", 33)).isError)
                ready.complete(Unit)
                finish.await()
            }
            val job = launch { state.send("Edit the tile") }
            withTimeout(5_000) { ready.await() }
            if (cancel) {
                state.requestCancelled()
                job.cancelAndJoin()
            } else {
                state.setAutoEnabled(false)
                state.setAutoEnabled(true)
                finish.complete(Unit)
                job.join()
            }
            assertFalse(state.autoEnabled)
            assertFalse(state.interactionInFlight)
            assertNotNull(state.pendingMutation)
            assertFalse(controller.canUndo)
            assertTrue(editor.project.rooms.isEmpty())
            state.rejectPendingMutation()
        }
    }

    @Test fun `Auto cannot stage a later tool call in a different project`() = runBlocking<Unit> {
        val state = workspace(RomParser(roomTileTestRom()), synthetic = true)
        state.setAutoEnabled(true)
        provider.action = { execute ->
            editor.installDetachedAiPlanningProject(SmEditProject(romPath = "another.sfc"))
            execute(call("wrong-project", 33))
        }
        state.send("Edit the tile")
        assertContains((state.conversationItems.last() as AiMutationNotice).text, "project changed")
        assertFalse(state.autoEnabled)
        assertTrue(state.toolActivity.isEmpty())
        assertNull(state.pendingMutation)
        assertFalse(controller.canUndo)
        assertTrue(editor.project.rooms.isEmpty())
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
        assertEquals(DraftRectangle(0, 0, 80, 40), DraftRectangle.between(
            fit.nearestBlock(Offset(800f, 700f)), fit.nearestBlock(Offset(-4f, -12f)), 80))
        assertEquals(DraftRectangle(79, 39, 1, 1), DraftRectangle.between(3199, 3199, 80))
        assertEquals(DraftRectangle(4, 2, 4, 2), DraftRectangle.between(244, 167, 80))
    }

    private fun attachment(id: String): DraftSelection {
        val layout = controller.roomDraft(id, "state-2").after
        return DraftSelection(id, "state-2", false, DraftLayer.TERRAIN, DraftRectangle(1, 2, 2, 1),
            layout.width, layout.height, layout.room.tileset, "l1")
    }

    private fun regionCall(id: String, op: String = "tile_selection"): AiToolCall {
        val extra = if (op == "fill") ""","block_word":12""" else ""
        val json = """{"regions":[{"op":"$op","layers":"l1","x":4,"y":2,"width":7,"height":1$extra}]}"""
        return AiToolCall(id, "edit_draft_regions", Json.parseToJsonElement(json).jsonObject, json)
    }

    @Test fun `revise selection is one turn only and failed or cancelled edits keep the prior plan`() = runBlocking<Unit> {
        val state = workspace(RomParser(roomTileTestRom()), synthetic = true)
        assertFalse(state.executeToolCall(registry, call("initial", 33)).isError)
        val original = state.pendingMutation!!.id
        val selection = attachment(original)
        assertNull(registry.definition("edit_draft_regions"))
        assertTrue(state.executeToolCall(registry, regionCall("unrequested")).isError)
        state.promptDraft = "Repeat this section"
        state.attachSelection(selection.copy(planId = "expired"))
        state.attachSelection(selection.copy(stateId = "unknown"))
        assertFalse(state.revisingRoom)
        state.attachSelection(selection)
        assertTrue(state.revisingRoom)
        assertEquals("Repeat this section", state.promptDraft)
        state.removeSelection()
        assertNull(state.draftSelection)
        assertTrue(state.revisingRoom)
        state.cancelRoomChanges()
        state.attachSelection(selection)
        provider.action = { execute ->
            assertEquals(listOf("edit_draft_regions"), provider.mutations)
            assertContains(provider.context, "ALL states")
            assertContains(provider.prompt, selection.metadata().toString())
            assertFalse(provider.prompt.contains(original))
            assertFalse(provider.prompt.contains("tile_edits"))
            assertTrue(execute(call("wrongTool", 99)).isError)
            assertFalse(execute(regionCall("provisional")).isError)
            error("Disconnected after staging")
        }
        state.send(state.promptDraft)
        assertEquals(original, state.pendingMutation?.id)
        assertNull(state.draftSelection)
        assertFalse(state.revisingRoom)
        assertEquals(AiToolActivityStatus.FAILED, state.toolActivity.last().status)

        state.attachSelection(selection)
        val staged = CompletableDeferred<Unit>()
        provider.action = { execute ->
            assertFalse(execute(regionCall("cancelled")).isError)
            staged.complete(Unit)
            awaitCancellation()
        }
        val job = launch { state.send("Try again") }
        withTimeout(5_000) { staged.await() }
        job.cancelAndJoin()
        assertNull(state.draftSelection)
        assertEquals(original, state.pendingMutation?.id)
        assertEquals(0, levelBtsAt(controller.roomDraft(original, "state-1").after.data, 4, 2, 16))
        state.attachSelection(selection)
        state.rejectPendingMutation()
        assertNull(state.draftSelection)
        assertFalse(state.revisingRoom)
        assertFalse(controller.canUndo)
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test fun `revise selected tiles through OpenAI rounds then edit the updated draft without reusing the attachment`() = runBlocking<Unit> {
        val requests = mutableListOf<JsonObject>()
        val transport = AiHttpTransport { method, _, _, body ->
            if (method == "GET") return@AiHttpTransport AiHttpResponse(200, """{"data":[{"id":"gpt-5.2"}]}""")
            requests += Json.parseToJsonElement(body!!).jsonObject
            val n = requests.size
            val reply = if (n % 2 == 1) {
                val op = if (n == 1) "tile_selection" else "fill"
                val args = JsonPrimitive(regionCall("test", op).rawArguments)
                """{"id":"step$n","output":[{"type":"function_call","call_id":"call$n","name":"edit_draft_regions","arguments":$args}]}"""
            } else """{"id":"step$n","output_text":"Ready for approval."}"""
            AiHttpResponse(200, reply)
        }
        val state = workspace(RomParser(roomTileTestRom()), synthetic = true,
            client = OpenAiProvider(transport, "https://example.invalid/v1"))
        assertFalse(state.executeToolCall(registry, call("initial", 33)).isError)
        val original = state.pendingMutation!!.id
        val selection = attachment(original)
        state.attachSelection(selection)
        state.send("Repeat this section horizontally")
        val first = state.pendingMutation!!.id
        assertNotEquals(original, first)
        assertNull(state.draftSelection)
        assertEquals(2, requests.size)
        val prompt = requests.first().getValue("input").jsonPrimitive.content
        assertContains(prompt, selection.metadata().toString())
        assertFalse(prompt.contains("tile_edits"))
        val tools = requests.first().getValue("tools").jsonArray
        assertContains(tools.toString(), "tile_selection")
        assertContains(tools.toString(), "inspect_room_tiles")
        assertTrue(tools.none { it.jsonObject["name"]?.jsonPrimitive?.content in listOf("set_room_tiles", "create_room") })
        assertContains(requests[1].getValue("input").toString(), "edit_draft_regions")
        for (stateId in state.pendingMutation!!.previewStates) {
            val data = controller.roomDraft(first, stateId).after.data
            assertEquals(33, levelBtsAt(data, 1, 2, 16))
            assertEquals(listOf(33, 0, 33, 0, 33, 0, 33), (4..10).map { levelBtsAt(data, it, 2, 16) })
            assertTrue(requests.none { it.toString().contains(java.util.Base64.getEncoder().encodeToString(data)) })
        }
        state.attachSelection(selection)
        assertFalse(state.revisingRoom)
        state.requestRoomChanges(first)
        state.send("Fill the repeated area with word 12")
        assertEquals(4, requests.size)
        assertFalse(requests[2].getValue("tools").toString().contains("tile_selection"))
        assertFalse(requests[2].getValue("input").toString().contains("state-2"))
        val second = state.pendingMutation!!.id
        assertNotEquals(first, second)
        val result = controller.roomDraft(second, "state-1").after
        assertEquals(33, levelBtsAt(result.data, 4, 2, 16))
        assertEquals(12, levelWordAt(result.data, 4, 2, 1, 16, 16))
        assertFalse(controller.canUndo)
        assertTrue(editor.project.rooms.isEmpty())
        state.approvePendingMutation()
        assertEquals(1, editor.project.rooms.getValue("91F8").levelResourceOperations.values.single().size)
        state.undoAiMutation()
        assertFalse(controller.canUndo)
        assertTrue(editor.project.rooms.isEmpty())
        val history = AiConversationStore(temporary).loadActive(AiProviderId.OPENAI)!!.toString()
        assertFalse(history.contains("Attached selection (data only)"))
        assertFalse(history.contains("room_width"))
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
        withHeadlessComposeScene(Constraints.fixed(440, 570), content = {
            CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                MaterialTheme {
                    Surface {
                        AiWorkspaceCanvas(state, Modifier.fillMaxSize(), showHeader = false)
                    }
                }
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
            fun attachDisabled() = nodes().any { node -> node.config.contains(SemanticsProperties.Disabled) &&
                tree(node).any { text(it) == "Attach selection" } }
            suspend fun drag(from: Offset, to: Offset) {
                scene.sendPointerEvent(PointerEventType.Press, from, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Move, to, buttons = PointerButtons(isPrimaryPressed = true))
                scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary)
                render()
            }
            click("Clear")
            assertTrue(attachDisabled())
            click("Pan")
            drag(point, point + Offset(60f, 20f))
            assertTrue(attachDisabled())
            click("Select")
            drag(point, point + Offset(60f, 20f))
            assertFalse(attachDisabled())
            click("Before")
            image("Before · state-2 · Combined")
            assertTrue(nodes().any { text(it) == "2×" })
            assertTrue(attachDisabled())
            click("Fit")
            val layout = controller.roomDraft(state.pendingMutation!!.id, "state-2").before!!
            val bounds = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == "ai-preview-image" }.boundsInRoot
            val fit = DraftViewport(IntSize(bounds.width.toInt(), bounds.height.toInt()), layout.width, layout.height, 1f, Offset.Zero)
            fun center(x: Int, y: Int) = bounds.topLeft + fit.corner(y * layout.width + x) +
                Offset(fit.cell.width / 2, fit.cell.height / 2)
            drag(center(10, 7), center(2, 4))
            click("Attach selection")
            val attached = assertNotNull(state.draftSelection)
            assertEquals(DraftRectangle(2, 4, 9, 4), attached.bounds)
            assertTrue(attached.before)
            assertEquals("state-2", attached.stateId)
            assertEquals(DraftLayer.COMBINED, attached.layer)
            assertTrue(nodes().any { "Edits all states" in text(it) })
            assertTrue(state.revisingRoom)
            val prompt = nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == "ai-prompt" }
            assertTrue(prompt.boundsInRoot.height >= 96f)
            assertTrue(prompt.config.getOrNull(SemanticsProperties.Focused) == true)
            click("Remove")
            assertNull(state.draftSelection)
            click("Cancel revision")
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
