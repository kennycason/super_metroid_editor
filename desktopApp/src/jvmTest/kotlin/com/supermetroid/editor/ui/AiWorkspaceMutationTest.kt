package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.ai.AiCredentialStore
import com.supermetroid.editor.ai.AiConversationStore
import com.supermetroid.editor.ai.AiChatReply
import com.supermetroid.editor.ai.AiHttpResponse
import com.supermetroid.editor.ai.AiHttpTransport
import com.supermetroid.editor.ai.OpenAiProvider
import com.supermetroid.editor.ai.AiModel
import com.supermetroid.editor.ai.AiProvider
import com.supermetroid.editor.ai.AiProviderId
import com.supermetroid.editor.ai.AiToolCall
import com.supermetroid.editor.ai.StoredAiConversation
import com.supermetroid.editor.ai.StoredAiConversationItem
import com.supermetroid.editor.api.SmeditAsmSearchMatch
import com.supermetroid.editor.api.SmeditEditorSettingsSummary
import com.supermetroid.editor.api.SmeditMutationController
import com.supermetroid.editor.api.SmeditMutationPlan
import com.supermetroid.editor.api.SmeditMutationPlanKind
import com.supermetroid.editor.api.SmeditMutationPlanningResult
import com.supermetroid.editor.api.SmeditMutationTransition
import com.supermetroid.editor.api.SmeditPatchMutationPlan
import com.supermetroid.editor.api.SmeditPatchSummary
import com.supermetroid.editor.api.SmeditPatchDetails
import com.supermetroid.editor.api.SmeditPatchValueChange
import com.supermetroid.editor.api.SmeditRoomStateFieldChange
import com.supermetroid.editor.api.SmeditRoomStateFieldsMutationPlan
import com.supermetroid.editor.api.SmeditRoomStateGraphMutationPlan
import com.supermetroid.editor.api.SmeditRoomCreationMutationPlan
import com.supermetroid.editor.api.SmeditPaletteColorChange
import com.supermetroid.editor.api.SmeditPaletteMutationPlan
import com.supermetroid.editor.api.SmeditPaletteTargetMutationPlan
import com.supermetroid.editor.api.SmeditItemMutationPlan
import com.supermetroid.editor.api.SmeditEnemyMutationPlan
import com.supermetroid.editor.api.SmeditPlacedEnemy
import com.supermetroid.editor.api.SmeditRoomDetails
import com.supermetroid.editor.api.SmeditRoomScrollChangePlan
import com.supermetroid.editor.api.SmeditRoomScrollsMutationPlan
import com.supermetroid.editor.api.SmeditDoorMutationPlan
import com.supermetroid.editor.api.SmeditRoomDoor
import com.supermetroid.editor.api.SmeditRoomSummary
import com.supermetroid.editor.api.SmeditToolRegistry
import com.supermetroid.editor.api.SmeditToolDefinition
import com.supermetroid.editor.api.SmeditToolResult
import com.supermetroid.editor.api.SmeditWorkspaceAccess
import com.supermetroid.editor.api.SmeditWorkspaceSummary
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.rom.projectRoomStateCondition
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.awaitCancellation
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.io.TempDir

class AiWorkspaceMutationTest {
    @TempDir lateinit var temporary: File

    private suspend fun conversationWithResponses(
        requests: MutableList<JsonObject>,
        vararg responses: AiHttpResponse,
    ): AiWorkspaceState {
        val queue = ArrayDeque(responses.toList())
        val transport = AiHttpTransport { method, _, _, body ->
            if (method == "GET") return@AiHttpTransport AiHttpResponse(200, """{"data":[{"id":"gpt-5.2"}]}""")
            requests += Json.parseToJsonElement(requireNotNull(body)).jsonObject
            queue.removeFirst()
        }
        return AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null }.also { it.save(AiProviderId.OPENAI, "test-key") },
            conversationStore = AiConversationStore(temporary),
            providerList = listOf(OpenAiProvider(transport, "https://example.invalid/v1")),
            toolRegistry = SmeditToolRegistry(EmptyWorkspace()),
            mutationController = FakeMutationController(),
        ).also {
            it.refreshModels()
            if (it.selectedModelId == null) it.selectModel("gpt-5.2")
        }
    }

    private val proposeMusic = AiHttpResponse(200, """
        {"id":"r1","output":[{"type":"function_call","call_id":"c1","name":"set_room_music","arguments":"{}"}]}
    """.trimIndent())
    private val nextStep = AiHttpResponse(200, """{"id":"r2","output_text":"Next, check the remaining rooms."}""")
    private val finished = AiHttpResponse(200, """{"id":"r3","output_text":"All done."}""")

    @Test
    fun `Auto below Send and Continue applies a new plan and resumes until the final reply`() = runBlocking<Unit> {
        val requests = mutableListOf<JsonObject>()
        val state = conversationWithResponses(requests, proposeMusic, nextStep, finished)
        val goal = "Set the music and check the remaining rooms."
        state.addChatMessage(AiChatRole.USER, goal)
        state.commitAssistantReply("Still checking.", 0, toolBudgetExhausted = true)
        withHeadlessComposeScene(Constraints.fixed(420, 520), content = {
            CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                MaterialTheme { AiWorkspaceCanvas(state, Modifier.fillMaxSize(), showHeader = false) }
            }
        }) { scene, render ->
            fun tagged(tag: String) = semanticsNodes(scene).single {
                it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag] == tag
            }
            fun click(tag: String) = assertTrue(tagged(tag).config[SemanticsActions.OnClick].action!!.invoke())
            assertFalse(state.autoEnabled)
            assertTrue(tagged("ai-auto").boundsInRoot.top >= tagged("ai-continue").boundsInRoot.bottom)
            click("ai-auto")
            render()
            assertTrue(state.autoEnabled)
            assertTrue(semanticsNodes(scene).any { semanticsText(it).contains("billed follow-ups") })
            assertTrue(requests.isEmpty())
            click("ai-continue")
            awaitComposeValue(render, "Auto did not reach the final reply") {
                Unit.takeIf { !state.requestInFlight && state.messages.last().text == "All done." }
            }
            render()
            assertTrue(tagged("ai-auto").boundsInRoot.top >= tagged("ai-send").boundsInRoot.bottom)
        }
        assertEquals(3, requests.size)
        assertTrue(requests.last().getValue("input").jsonPrimitive.content.contains(goal))
        assertTrue(requests.last().getValue("instructions").jsonPrimitive.content.contains("set_room_music plan-1 APPLIED"))
        assertEquals("r2", requests.last().getValue("previous_response_id").jsonPrimitive.content)
        assertEquals(AiToolActivityStatus.APPLIED, state.toolActivity.single().status)
        assertTrue(state.canUndoAiMutation)
        assertFalse(state.canContinue)
        assertFalse(conversationWithResponses(requests).autoEnabled)
        state.newConversation()
        assertFalse(state.autoEnabled)
    }

    @Test
    fun `Cancel in the Auto composer interrupts the follow up and retains the applied step`() = runBlocking<Unit> {
        var calls = 0
        val transport = AiHttpTransport { method, _, _, _ ->
            if (method == "GET") return@AiHttpTransport AiHttpResponse(200, """{"data":[{"id":"gpt-5.2"}]}""")
            when (++calls) {
                1 -> proposeMusic
                2 -> nextStep
                else -> awaitCancellation()
            }
        }
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null }.also { it.save(AiProviderId.OPENAI, "test-key") },
            conversationStore = AiConversationStore(temporary),
            providerList = listOf(OpenAiProvider(transport, "https://example.invalid/v1")),
            toolRegistry = SmeditToolRegistry(EmptyWorkspace()),
            mutationController = FakeMutationController(),
        )
        state.refreshModels()
        state.selectModel("gpt-5.2")
        state.promptDraft = "Set music and review the rooms"
        withHeadlessComposeScene(Constraints.fixed(420, 420), content = {
            CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                MaterialTheme { AiWorkspaceCanvas(state, Modifier.fillMaxSize(), showHeader = false) }
            }
        }) { scene, render ->
            fun click(tag: String) {
                val action = semanticsNodes(scene).single {
                    it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag] == tag
                }.config[SemanticsActions.OnClick]
                assertTrue(action.action!!.invoke())
            }
            click("ai-auto")
            render()
            click("ai-send")
            awaitComposeValue(render, "Expected Auto follow-up") { Unit.takeIf { calls == 3 } }
            render()
            assertTrue(state.requestProgress.contains("Turn 2"))
            click("ai-cancel")
            awaitComposeValue(render, "Cancel did not stop Auto") { Unit.takeIf { !state.interactionInFlight } }
            assertEquals(3, calls)
            assertFalse(state.autoEnabled)
            assertTrue(state.canUndoAiMutation)
            assertEquals(AiToolActivityStatus.APPLIED, state.toolActivity.single().status)
            assertEquals("Request cancelled", (state.conversationItems.last() as AiMutationNotice).title)
        }
    }

    @Test
    fun `Auto resumes a tool budget stop and stops on a normal question`() = runBlocking<Unit> {
        val requests = mutableListOf<JsonObject>()
        val reads = (0..8).map { n -> AiHttpResponse(200,
            """{"id":"r$n","output":[{"type":"function_call","call_id":"c$n","name":"get_workspace_summary","arguments":"{}"}]}""") }
        val question = AiHttpResponse(200, """{"id":"last","output_text":"Which rooms should I edit?"}""")
        val state = conversationWithResponses(requests, *reads.toTypedArray(), nextStep, question)
        state.setAutoEnabled(true)
        state.send("Check the remaining rooms.")
        assertEquals(11, requests.size)
        assertEquals(List(8) { AiToolActivityStatus.SUCCEEDED }, state.toolActivity.map { it.status })
        assertTrue(state.messages[1].toolBudgetExhausted)
        assertEquals("Which rooms should I edit?", state.messages.last().text)
        assertFalse(state.canContinue)
        assertNull(state.pendingMutation)
        assertFalse(state.canUndoAiMutation)
    }

    @Test
    fun `Auto bounds repeated billed turns and leaves Continue available`() = runBlocking<Unit> {
        var turns = 0
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null }.also { it.save(AiProviderId.OPENAI, "test-key") },
            conversationStore = AiConversationStore(temporary),
            providerList = listOf(TestProvider { _, _ ->
                check(++turns <= 32)
                AiChatReply("r$turns", "Still inspecting", toolBudgetExhausted = true)
            }),
        )
        state.refreshModels()
        state.selectModel("test-model")
        state.setAutoEnabled(true)
        state.send("Inspect the project")
        assertEquals(32, turns)
        assertFalse(state.autoEnabled)
        assertTrue(state.canContinue)
        assertTrue(state.errorMessage.orEmpty().contains("Auto paused"))
    }

    @Test
    fun `Auto leaves a staged plan untouched when the provider fails before replying`() = runBlocking<Unit> {
        val requests = mutableListOf<JsonObject>()
        val error = AiHttpResponse(500, """{"error":{"message":"Lost connection"}}""")
        val state = conversationWithResponses(requests, proposeMusic, error, finished)
        state.setAutoEnabled(true)
        state.send("Set the music")
        assertEquals(2, requests.size)
        assertFalse(state.autoEnabled)
        assertEquals("plan-1", state.pendingMutation?.id)
        assertTrue((state.conversationItems.last() as AiMutationNotice).isError)
        assertFalse(state.canUndoAiMutation)
        state.rejectPendingMutation()
    }

    @Test
    fun `approval waits for Continue and a restored chat carries its goal and current plan status`() = runBlocking<Unit> {
        val requests = mutableListOf<JsonObject>()
        val state = conversationWithResponses(requests, proposeMusic, nextStep)
        state.send("Set the music and check the remaining rooms.")
        assertFalse(state.canContinue)
        state.approvePendingMutation()
        assertEquals(2, requests.size)
        assertTrue(state.canContinue)
        state.promptDraft = "New question"
        assertFalse(state.canContinue)

        val restored = conversationWithResponses(requests, finished, finished)
        assertTrue(restored.canContinue)
        restored.send("continuecontinue")
        val continued = requests.last()
        assertEquals("r2", continued.getValue("previous_response_id").jsonPrimitive.content)
        val input = continued.getValue("input").jsonPrimitive.content
        assertTrue(input.contains("Set the music and check the remaining rooms."))
        assertTrue(input.contains("Next, check the remaining rooms."))
        assertTrue(continued.getValue("instructions").jsonPrimitive.content.contains("set_room_music plan-1 APPLIED"))
        assertFalse(restored.canContinue)
        restored.newConversation()
        restored.send("Continue")
        assertEquals("Continue", requests.last().getValue("input").jsonPrimitive.content)
        assertFalse("previous_response_id" in requests.last())
        assertFalse(requests.last().toString().contains("plan-1 APPLIED"))
    }

    @Test
    fun `lost provider history retries once from bounded excerpts before any tool runs`() = runBlocking<Unit> {
        for (code in listOf("previous_response_not_found", "context_length_exceeded")) {
            val error = AiHttpResponse(400, """{"error":{"code":"$code","message":"Chain unavailable"}}""")
            val requests = mutableListOf<JsonObject>()
            val state = conversationWithResponses(requests, nextStep, error, finished, error, error)
            state.newConversation()
            state.send("Lower voice 5 " + "a".repeat(4000) + "excluded tail")
            state.send("And voice 6?")
            assertEquals(3, requests.size)
            assertEquals("r2", requests[1].getValue("previous_response_id").jsonPrimitive.content)
            assertFalse("previous_response_id" in requests[2])
            val input = requests[2].getValue("input").jsonPrimitive.content
            assertTrue(input.contains("Lower voice 5"))
            assertFalse(input.contains("excluded tail"))
            assertTrue(input.endsWith("And voice 6?"))
            state.send("Continue")
            assertEquals(5, requests.size)
            assertTrue((state.conversationItems.last() as AiMutationNotice).isError)
        }
    }

    @Test
    fun `chain failure after staging never repeats a tool and rejection reaches the next turn`() = runBlocking<Unit> {
        val requests = mutableListOf<JsonObject>()
        val error = AiHttpResponse(400, """{"error":{"code":"context_length_exceeded","message":"Too long"}}""")
        val state = conversationWithResponses(requests, nextStep, proposeMusic, error, finished)
        state.send("Inspect the rooms")
        state.send("Set their music")
        assertEquals(3, requests.size)
        assertTrue((state.conversationItems.last() as AiMutationNotice).isError)
        assertEquals("plan-1", state.pendingMutation?.id)
        state.rejectPendingMutation()
        assertFalse(state.canContinue)
        state.send("What remains?")
        assertFalse("previous_response_id" in requests.last())
        assertTrue(requests.last().getValue("instructions").jsonPrimitive.content.contains("plan-1 REJECTED"))
    }

    @Test
    fun `a tool budget stop can be continued after reopening without repeating Continue as the goal`() {
        val store = AiConversationStore(temporary)
        fun open() = AiWorkspaceState(AiCredentialStore(temporary) { null }, store, emptyList())
        val state = open()
        state.addChatMessage(AiChatRole.USER, "Make the bass quieter.")
        state.addChatMessage(AiChatRole.USER, "Continue")
        state.commitAssistantReply("Still checking.", 0, toolBudgetExhausted = true)
        val restored = open()
        assertTrue(restored.canContinue)
        val prompt = AiConversationProgress.resumePrompt(restored.messages, "Keep going")
        assertTrue(prompt.contains("Make the bass quieter."))
        assertFalse(prompt.contains("Continue"))
    }

    @Test
    fun `historical conversations can be selected without losing the composer draft`() {
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
        )
        state.addChatMessage(AiChatRole.USER, "First historical prompt")
        val firstId = state.activeConversationId
        state.newConversation()
        state.addChatMessage(AiChatRole.USER, "Second historical prompt")
        val secondId = state.activeConversationId
        state.promptDraft = "Keep this draft while browsing"

        assertEquals(2, state.conversationHistory.size)
        assertEquals(secondId, state.activeConversationId)
        assertTrue(state.selectConversation(firstId))
        assertEquals(firstId, state.activeConversationId)
        assertEquals("First historical prompt", (state.conversationItems.single() as AiChatMessage).text)
        assertEquals("Keep this draft while browsing", state.promptDraft)
        assertTrue(state.selectConversation(secondId))
        assertEquals("Second historical prompt", (state.conversationItems.single() as AiChatMessage).text)
    }

    @Test
    fun `conversation custom names persist and replace generated tab titles`() {
        val conversations = AiConversationStore(temporary)
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = conversations,
            providerList = emptyList(),
        )
        state.addChatMessage(AiChatRole.USER, "A very long generated conversation title about Kraid palettes")
        val conversationId = state.activeConversationId

        assertTrue(state.renameConversation(conversationId, "Red Kraid"))
        assertEquals("Red Kraid", state.conversationHistory.single { it.id == conversationId }.title)
        assertEquals("Red Kraid", state.conversationHistory.single { it.id == conversationId }.customTitle)

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = conversations,
            providerList = emptyList(),
        )
        assertEquals("Red Kraid", restored.conversationHistory.single { it.id == conversationId }.title)
        restored.showConversationHistory()
        assertTrue(restored.historyVisible)
        assertTrue(restored.selectConversation(conversationId))
        assertFalse(restored.historyVisible)

        assertTrue(restored.renameConversation(conversationId, ""))
        assertEquals(
            "A very long generated conversation title about Kraid palettes".take(64),
            restored.conversationHistory.single { it.id == conversationId }.title,
        )
    }

    @Test
    @OptIn(ExperimentalComposeUiApi::class)
    fun `rendered History tab opens renameable conversation list`() = runBlocking<Unit> {
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
        )
        state.addChatMessage(AiChatRole.USER, "Generated palette conversation title")
        state.renameConversation(state.activeConversationId, "Red Kraid")
        withHeadlessComposeScene(Constraints.fixed(900, 700), content = {
            CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                MaterialTheme { AiWorkspaceCanvas(state, Modifier.fillMaxSize()) }
            }
        }) { scene, render ->
            assertTrue(semanticsNodes(scene).any { semanticsText(it) == "Red Kraid" })
            val history = semanticsNodes(scene).single {
                it.config.contains(SemanticsActions.OnClick) && semanticsTextDeep(it) == "History"
            }
            val clickPosition = Offset(history.boundsInRoot.center.x, history.boundsInRoot.center.y)
            scene.sendPointerEvent(PointerEventType.Press, clickPosition, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, clickPosition, button = PointerButton.Primary)
            render()

            assertTrue(state.historyVisible)
            assertTrue(semanticsNodes(scene).any { semanticsText(it) == "Conversation history" })
            assertTrue(semanticsNodes(scene).any { semanticsTextDeep(it).contains("Conversation name") })
            assertTrue(semanticsNodes(scene).any { semanticsTextDeep(it) == "Open" })
        }
    }

    @Test
    fun `request failures appear chronologically after the user message and persist`() = runBlocking {
        val credentials = AiCredentialStore(temporary) { null }.also {
            it.save(AiProviderId.OPENAI, "test-key")
        }
        val conversations = AiConversationStore(temporary)
        val provider = TestProvider { _, _ -> error("OpenAI exceeded the SMEDIT tool-call limit.") }
        val state = AiWorkspaceState(
            credentialStore = credentials,
            conversationStore = conversations,
            providerList = listOf(provider),
        )
        state.refreshModels()
        state.selectModel("test-model")

        state.send("Recolor Kraid.")

        assertFalse(state.requestInFlight)
        assertNull(state.errorMessage)
        assertEquals(listOf(AiChatMessage::class, AiMutationNotice::class), state.conversationItems.map { it::class })
        val failure = state.conversationItems.last() as AiMutationNotice
        assertTrue(failure.isError)
        assertEquals("OpenAI request failed", failure.title)
        assertTrue(failure.text.contains("tool-call limit"))

        val restored = AiWorkspaceState(
            credentialStore = credentials,
            conversationStore = conversations,
            providerList = listOf(provider),
        )
        val restoredFailure = restored.conversationItems.last() as AiMutationNotice
        assertEquals("OpenAI request failed", restoredFailure.title)
        assertTrue(restoredFailure.isError)
    }

    @Test
    fun `request timeout clears thinking state and appends a failure message`() = runBlocking {
        val credentials = AiCredentialStore(temporary) { null }.also {
            it.save(AiProviderId.OPENAI, "test-key")
        }
        val state = AiWorkspaceState(
            credentialStore = credentials,
            conversationStore = AiConversationStore(temporary),
            providerList = listOf(TestProvider { _, _ -> awaitCancellation() }),
            requestTimeoutMillis = 25,
        )
        state.refreshModels()
        state.selectModel("test-model")

        state.send("Do a bounded step.")

        assertFalse(state.requestInFlight)
        val failure = state.conversationItems.last() as AiMutationNotice
        assertTrue(failure.isError)
        assertTrue(failure.text.contains("timed out after 25 ms"))
    }

    @Test
    fun `follow-up after a failed turn includes the failed request as provider context`() = runBlocking {
        val credentials = AiCredentialStore(temporary) { null }.also {
            it.save(AiProviderId.OPENAI, "test-key")
        }
        val runtimeContexts = mutableListOf<String?>()
        var requestCount = 0
        val provider = TestProvider { _, runtimeContext ->
            runtimeContexts += runtimeContext
            if (requestCount++ == 0) error("Temporary provider failure")
            AiChatReply("response-2", "I can continue in a bounded step.")
        }
        val state = AiWorkspaceState(
            credentialStore = credentials,
            conversationStore = AiConversationStore(temporary),
            providerList = listOf(provider),
        )
        state.refreshModels()
        state.selectModel("test-model")

        state.send("Recolor every related Kraid palette.")
        state.send("Can you do that in smaller steps?")

        assertTrue(runtimeContexts[1]!!.contains("Recolor every related Kraid palette."))
        assertEquals(AiChatRole.ASSISTANT, (state.conversationItems.last() as AiChatMessage).role)
        assertFalse(state.requestInFlight)
    }

    @Test
    fun `palette and item approval details survive history switching and restart`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.executeToolCall(
            registry,
            AiToolCall("palette-call", "set_palette_colors", buildJsonObject {}, "{}"),
        )
        runBlocking { state.approvePendingMutation() }
        val paletteConversationId = state.activeConversationId
        state.newConversation()
        state.executeToolCall(
            registry,
            AiToolCall("item-call", "place_item", buildJsonObject {}, "{}"),
        )
        runBlocking { state.approvePendingMutation() }

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        val item = (restored.conversationItems.first() as AiMutationPlanMessage).plan.item
        assertEquals("Missile (Visible)", item?.itemName)
        assertTrue(restored.selectConversation(paletteConversationId))
        val palette = (restored.conversationItems.first() as AiMutationPlanMessage).plan.palette
        assertEquals("sprite:boss_kraid_health_bg", palette?.paletteId)
        assertEquals("sprite:boss_kraid_health_oam", palette?.additionalTargets?.single()?.paletteId)
    }

    @Test
    fun `room state field approval details survive restart`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.executeToolCall(
            registry,
            AiToolCall("state-fields-call", "set_room_state_fields", buildJsonObject {}, "{}"),
        )
        runBlocking { state.approvePendingMutation() }

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        val message = restored.conversationItems.first() as AiMutationPlanMessage
        val fields = message.plan.roomStateFields

        assertEquals(SmeditMutationPlanKind.ROOM_STATE_FIELDS, message.plan.kind)
        assertEquals("state-1", fields?.stateId)
        assertEquals("Music data", fields?.changes?.first()?.label)
        assertEquals(0x24, fields?.changes?.first()?.after)
        assertEquals(AiToolActivityStatus.APPLIED, message.status)
    }

    @Test
    fun `state graph approval details and typed conditions survive restart`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.executeToolCall(
            registry,
            AiToolCall("state-graph-call", "set_room_state_condition", buildJsonObject {}, "{}"),
        )
        runBlocking { state.approvePendingMutation() }

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        val message = restored.conversationItems.first() as AiMutationPlanMessage
        val graph = message.plan.stateGraph

        assertEquals(SmeditMutationPlanKind.STATE_GRAPH, message.plan.kind)
        assertEquals("state-1", graph?.stateId)
        assertEquals(ProjectRoomStateConditionKind.EVENT_SET, graph?.beforeCondition?.kind)
        assertEquals(ProjectRoomStateConditionKind.ALL_OF, graph?.afterCondition?.kind)
        assertEquals(25, graph?.afterCondition?.children?.last()?.argument)
        assertEquals(AiToolActivityStatus.APPLIED, message.status)
    }

    @Test
    fun `state lifecycle approval preserves template order and resource behavior across restart`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.executeToolCall(
            registry,
            AiToolCall("state-lifecycle-call", "add_room_state", buildJsonObject {}, "{}"),
        )

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        val graph = (restored.conversationItems.first() as AiMutationPlanMessage).plan.stateGraph

        assertEquals("add", graph?.operation)
        assertEquals("state-1", graph?.templateStateId)
        assertEquals("state-new-1", graph?.stateId)
        assertEquals(listOf("state-1", "state-new-1", "state-2"), graph?.afterOrder)
        assertTrue(graph?.resourceBehavior.orEmpty().single().contains("copy-on-write"))
    }

    @Test
    fun `room creation approval details survive restart`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.executeToolCall(
            registry,
            AiToolCall("room-creation-call", "clone_room", buildJsonObject {}, "{}"),
        )

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        val creation = (restored.conversationItems.first() as AiMutationPlanMessage).plan.roomCreation

        assertEquals("clone", creation?.operation)
        assertEquals("room-stable-test", creation?.projectRoomId)
        assertEquals("state-1", creation?.sourceStateId)
        assertEquals(3, creation?.copiedDoorCount)
        assertTrue(creation?.resourceBehavior.orEmpty().single().contains("save stations"))
    }

    @Test
    fun `enemy approval details survive restart`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.executeToolCall(
            registry,
            AiToolCall("enemy-call", "edit_room_enemy", buildJsonObject {}, "{}"),
        )
        runBlocking { state.approvePendingMutation() }

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        val message = restored.conversationItems.first() as AiMutationPlanMessage

        assertEquals(SmeditMutationPlanKind.ENEMY, message.plan.kind)
        assertEquals(0xDEF0, message.plan.enemy?.before?.extra3)
        assertEquals(64, message.plan.enemy?.after?.x)
        assertEquals(AiToolActivityStatus.APPLIED, message.status)
    }

    @Test
    fun `initial scroll approval details survive restart`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.executeToolCall(
            registry,
            AiToolCall("scroll-call", "set_room_scrolls", buildJsonObject {}, "{}"),
        )
        runBlocking { state.approvePendingMutation() }

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        val message = restored.conversationItems.first() as AiMutationPlanMessage
        val scrolls = message.plan.roomScrolls

        assertEquals(SmeditMutationPlanKind.ROOM_SCROLLS, message.plan.kind)
        assertEquals("state-2", scrolls?.changes?.single()?.stateId)
        assertEquals(0, scrolls?.changes?.single()?.beforeValue)
        assertEquals("Green", scrolls?.changes?.single()?.afterName)
        assertEquals(AiToolActivityStatus.APPLIED, message.status)
    }

    @Test
    fun `door approval details survive restart`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.executeToolCall(
            registry,
            AiToolCall("door-call", "edit_room_door", buildJsonObject {}, "{}"),
        )
        runBlocking { state.approvePendingMutation() }

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        val message = restored.conversationItems.first() as AiMutationPlanMessage
        val door = message.plan.door

        assertEquals(SmeditMutationPlanKind.DOOR, message.plan.kind)
        assertEquals(0x8000, door?.before?.distanceFromDoor)
        assertEquals(0x9000, door?.after?.distanceFromDoor)
        assertEquals(AiToolActivityStatus.APPLIED, message.status)
    }

    @Test
    fun `mutation tool call returns approval required and waits for explicit approval`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val mutations = FakeMutationController()
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = mutations,
        )
        state.addChatMessage(AiChatRole.USER, "Set the music.")
        val plansCreatedAfterSequence = state.conversationItems.last().sequence

        val result = state.executeToolCall(
            registry,
            AiToolCall(
                callId = "call-music",
                name = "set_room_music",
                arguments = buildJsonObject {
                    put("music_data", 0x18)
                    put("music_track", 5)
                },
                rawArguments = "{\"music_data\":24,\"music_track\":5}",
            ),
        )

        assertFalse(result.isError)
        assertEquals("approval_required", result.output.getValue("status").toString().trim('"'))
        assertEquals("plan-1", state.pendingMutation?.id)
        assertEquals(AiToolActivityStatus.AWAITING_APPROVAL, state.toolActivity.single().status)
        assertEquals(0, mutations.approvals)
        state.commitAssistantReply("The plan is ready for approval.", plansCreatedAfterSequence)
        assertEquals(
            listOf(AiChatMessage::class, AiChatMessage::class, AiMutationPlanMessage::class),
            state.conversationItems.map { it::class },
        )

        mutations.beforeApprove = {
            assertEquals(AiMutationAction.APPLYING, state.mutationActionInFlight)
        }
        runBlocking { state.approvePendingMutation() }

        assertEquals(1, mutations.approvals)
        assertNull(state.pendingMutation)
        assertNull(state.mutationActionInFlight)
        assertEquals(AiToolActivityStatus.APPLIED, state.toolActivity.single().status)
        assertTrue(state.canUndoAiMutation)
        assertEquals(4, state.conversationItems.size)
        assertTrue(state.conversationItems[2] is AiMutationPlanMessage)
        assertEquals(AiToolActivityStatus.APPLIED, (state.conversationItems[2] as AiMutationPlanMessage).status)
        assertTrue(state.conversationItems[3] is AiMutationNotice)
        assertEquals("Applied room music.", (state.conversationItems[3] as AiMutationNotice).text)

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        assertEquals(4, restored.conversationItems.size)
        assertEquals("Set the music.", (restored.conversationItems[0] as AiChatMessage).text)
        assertEquals("The plan is ready for approval.", (restored.conversationItems[1] as AiChatMessage).text)
        assertEquals(AiToolActivityStatus.APPLIED, (restored.conversationItems[2] as AiMutationPlanMessage).status)
        assertEquals("Applied room music.", (restored.conversationItems[3] as AiMutationNotice).text)
        assertNull(restored.pendingMutation)
        assertFalse(restored.canUndoAiMutation, "In-memory optimistic undo snapshots must not be revived after restart")
    }

    @Test
    fun `mutation validation failure records its exact error in the conversation`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )

        fun reject() = state.executeToolCall(
            registry,
            AiToolCall(
                callId = "bad-palette-call-${state.toolActivity.size}",
                name = "set_palette_colors",
                arguments = buildJsonObject {},
                rawArguments = "{bad json}",
                argumentError = "Tool arguments were not a JSON object.",
            ),
        )
        val result = reject()
        val repeated = reject()

        assertTrue(result.isError)
        assertTrue(repeated.isError)
        val notice = state.conversationItems.single() as AiMutationNotice
        assertTrue(notice.isError)
        assertEquals("SMEDIT rejected set_palette_colors", notice.title)
        assertTrue(notice.text.contains("Tool arguments were not a JSON object."))
        assertTrue(notice.text.contains("invalid_arguments"))
    }

    @Test
    fun `restoring history collapses repeated identical validation notices`() {
        val conversations = AiConversationStore(temporary)
        conversations.save(
            StoredAiConversation(
                id = "duplicate-errors",
                providerId = AiProviderId.OPENAI.configId,
                updatedAtEpochMillis = 1,
                nextSequence = 3,
                items = listOf(1L, 2L, 3L).map { sequence ->
                    StoredAiConversationItem(
                        sequence = sequence,
                        kind = "notice",
                        text = "Use palette_edits or palette + changes, not both.",
                        title = "SMEDIT rejected set_palette_colors",
                        isError = true,
                    )
                },
            ),
        )

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = conversations,
            providerList = emptyList(),
        )

        assertEquals(1, restored.conversationItems.size)
        assertEquals(1, conversations.loadActive(AiProviderId.OPENAI)?.items?.size)
    }

    @Test
    fun `unapproved plans expire safely when conversation history is restored`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.executeToolCall(
            registry,
            AiToolCall(
                callId = "call-music",
                name = "set_room_music",
                arguments = buildJsonObject {
                    put("music_data", 0x18)
                    put("music_track", 5)
                },
                rawArguments = "{}",
            ),
        )

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )

        assertNull(restored.pendingMutation)
        assertEquals(AiToolActivityStatus.REJECTED, (restored.conversationItems[0] as AiMutationPlanMessage).status)
        val notice = restored.conversationItems[1] as AiMutationNotice
        assertTrue(notice.text.contains("expired"))
    }

    @Test
    fun `reject exposes progress and records its completion`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val mutations = FakeMutationController()
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = mutations,
        )
        state.executeToolCall(
            registry,
            AiToolCall(
                callId = "call-to-reject",
                name = "set_room_music",
                arguments = buildJsonObject {
                    put("music_data", 0x18)
                    put("music_track", 5)
                },
                rawArguments = "{}",
            ),
        )
        mutations.beforeReject = {
            assertEquals(AiMutationAction.REJECTING, state.mutationActionInFlight)
        }

        runBlocking { state.rejectPendingMutation() }

        assertNull(state.pendingMutation)
        assertNull(state.mutationActionInFlight)
        assertEquals(AiToolActivityStatus.REJECTED, (state.conversationItems[0] as AiMutationPlanMessage).status)
        assertTrue((state.conversationItems[1] as AiMutationNotice).text.startsWith("Rejected"))
    }

    @Test
    @OptIn(ExperimentalComposeUiApi::class)
    fun `rendered approve button applies its pending plan`() = runBlocking<Unit> {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val mutations = FakeMutationController()
        val sent = mutableListOf<String>()
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null }.also { it.save(AiProviderId.OPENAI, "test-key") },
            conversationStore = AiConversationStore(temporary),
            providerList = listOf(TestProvider { prompt, _ ->
                sent += prompt
                AiChatReply("finished", "Music checked.")
            }),
            toolRegistry = registry,
            mutationController = mutations,
        )
        state.refreshModels()
        state.selectModel("test-model")
        state.addChatMessage(AiChatRole.USER, "Set the music, then check it.")
        state.executeToolCall(
            registry,
            AiToolCall(
                callId = "rendered-approval",
                name = "set_room_music",
                arguments = buildJsonObject {
                    put("music_data", 0x18)
                    put("music_track", 5)
                },
                rawArguments = "{}",
            ),
        )
        val listState = LazyListState()

        withHeadlessComposeScene(Constraints.fixed(900, 600), content = {
            CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                MaterialTheme {
                    Box(Modifier.fillMaxSize()) {
                        AiWorkspaceCanvas(state, Modifier.fillMaxSize(), listState)
                    }
                }
            }
        }) { scene, render ->
            val approve = semanticsNodes(scene).singleOrNull {
                it.config.contains(SemanticsActions.OnClick) && semanticsTextDeep(it) == "Approve"
            } ?: error(
                "Approve action not found; clickable nodes=" + semanticsNodes(scene)
                    .filter { it.config.contains(SemanticsActions.OnClick) }
                    .joinToString { "text='${semanticsTextDeep(it)}' bounds=${it.boundsInRoot}" },
            )
            assertFalse(
                semanticsNodes(scene).any {
                    semanticsText(it) == "Approve" && it.config.contains(SemanticsActions.SetSelection)
                },
                "Button labels must not join the selectable conversation text.",
            )
            val clickPosition = Offset(approve.boundsInRoot.center.x, approve.boundsInRoot.center.y)
            scene.sendPointerEvent(PointerEventType.Press, clickPosition, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, clickPosition, button = PointerButton.Primary)
            awaitComposeValue(render, "Approval did not finish") { Unit.takeIf { state.pendingMutation == null } }
            render()

            assertEquals(1, mutations.approvals)
            assertNull(state.pendingMutation)
            assertTrue(semanticsNodes(scene).any { semanticsText(it) == "Approved plan" })
            assertTrue(semanticsNodes(scene).any { semanticsText(it) == "Applied room music." })
            assertFalse(listState.canScrollForward, "Completion notice must be visible at the conversation bottom")
            scene.constraints = Constraints.fixed(480, 600)
            render()
            assertTrue(semanticsNodes(scene).any { semanticsTextDeep(it) == "Continue" && it.boundsInRoot.width > 0 })
            state.promptDraft = "Next question"
            render()
            assertFalse(semanticsNodes(scene).any { semanticsTextDeep(it) == "Continue" })
            assertTrue(semanticsNodes(scene).any { semanticsTextDeep(it) == "Send" })
            assertTrue(sent.isEmpty())
            state.promptDraft = ""
            render()
            val resume = semanticsNodes(scene).single {
                it.config.contains(SemanticsActions.OnClick) && semanticsTextDeep(it) == "Continue"
            }
            assertTrue(resume.config[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertTrue(sent.single().contains("Set the music, then check it."))
            assertEquals("Music checked.", state.messages.last().text)
            assertEquals(1, mutations.approvals)
        }
    }

    @Test
    fun `legacy conversation history moves approval plan below its assistant reply`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )
        state.addChatMessage(AiChatRole.USER, "Stage a music change.")
        state.executeToolCall(
            registry,
            AiToolCall(
                callId = "legacy-call",
                name = "set_room_music",
                arguments = buildJsonObject {
                    put("music_data", 0x18)
                    put("music_track", 5)
                },
                rawArguments = "{}",
            ),
        )
        state.addChatMessage(AiChatRole.ASSISTANT, "This plan needs your approval.")

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = FakeMutationController(),
        )

        assertEquals(
            listOf(AiChatMessage::class, AiChatMessage::class, AiMutationPlanMessage::class, AiMutationNotice::class),
            restored.conversationItems.map { it::class },
        )
        assertEquals("This plan needs your approval.", (restored.conversationItems[1] as AiChatMessage).text)
    }

    @Test
    fun `applied patch plan details persist across restart`() {
        val registry = SmeditToolRegistry(EmptyWorkspace())
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = PatchMutationController(),
        )

        state.executeToolCall(
            registry,
            AiToolCall(
                callId = "call-patch",
                name = "configure_patch",
                arguments = buildJsonObject {
                    put("patch", "environmental_damage")
                    put("enabled", true)
                },
                rawArguments = "{}",
            ),
        )
        runBlocking { state.approvePendingMutation() }

        val restored = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
            toolRegistry = registry,
            mutationController = PatchMutationController(),
        )
        val message = restored.conversationItems.first() as AiMutationPlanMessage
        val patch = message.plan.patch

        assertEquals(SmeditMutationPlanKind.PATCH, message.plan.kind)
        assertEquals(AiToolActivityStatus.APPLIED, message.status)
        assertEquals("Environmental Damage", patch?.patchName)
        assertEquals(false, patch?.beforeEnabled)
        assertEquals(true, patch?.afterEnabled)
        assertEquals(
            listOf(
                SmeditPatchValueChange("heat_per_second", "Heated rooms", 0, 2),
                SmeditPatchValueChange("lava_per_second", "Lava", 0, 5),
                SmeditPatchValueChange("acid_per_second", "Acid", 0, 10),
            ),
            patch?.valueChanges,
        )
    }

    private class FakeMutationController : SmeditMutationController {
        var approvals = 0
        var beforeApprove: (() -> Unit)? = null
        var beforeReject: (() -> Unit)? = null
        override var canUndo = false
        override val canRedo = false

        override fun plan(toolName: String, arguments: JsonObject): SmeditMutationPlanningResult {
            val base = SmeditMutationPlan(
                id = "plan-1",
                toolName = toolName,
                title = "Set room music to 0x18:0x05",
                musicData = 0x18,
                musicTrack = 5,
                affectedRoomCount = 2,
                affectedStateCount = 5,
                affectedRoomPreview = emptyList(),
                excludedRoomIds = emptyList(),
                excludedAreas = listOf("Ceres"),
                warnings = emptyList(),
            )
            val plan = when (toolName) {
                "set_palette_colors" -> base.copy(
                    title = "Recolor Kraid",
                    kind = SmeditMutationPlanKind.PALETTE,
                    palette = SmeditPaletteMutationPlan(
                        paletteId = "sprite:boss_kraid_health_bg",
                        paletteName = "Kraid (health stages · BG)",
                        paletteKind = "sprite",
                        sourceManaged = false,
                        affectedPaletteIds = emptyList(),
                        colorChanges = listOf(SmeditPaletteColorChange(128, 8, 0, "#00FF00", "#FF0000")),
                        additionalTargets = listOf(
                            SmeditPaletteTargetMutationPlan(
                                paletteId = "sprite:boss_kraid_health_oam",
                                paletteName = "Kraid (health stages · OAM)",
                                paletteKind = "sprite",
                                sourceManaged = false,
                                affectedPaletteIds = emptyList(),
                                colorChanges = listOf(SmeditPaletteColorChange(128, 8, 0, "#00FF00", "#FF0000")),
                            ),
                        ),
                    ),
                )
                "place_item" -> base.copy(
                    title = "Place missile",
                    kind = SmeditMutationPlanKind.ITEM,
                    item = SmeditItemMutationPlan(
                        roomId = "0x91F8",
                        roomName = "Landing Site",
                        itemName = "Missile (Visible)",
                        plmIdHex = "0xEEDB",
                        x = 4,
                        y = 6,
                        parameterHex = "0x0051",
                        stateScope = "all_states",
                        stateIds = listOf("state-1", "state-2"),
                        sourceManaged = false,
                    ),
                )
                "edit_room_enemy" -> {
                    val before = SmeditPlacedEnemy(
                        index = 0,
                        enemyId = 0xD13F,
                        enemyIdHex = "0xD13F",
                        name = "Ripper",
                        x = 40,
                        y = 56,
                        initParam = 0x1234,
                        initParamHex = "0x1234",
                        properties = 0x2800,
                        propertiesHex = "0x2800",
                        extra1 = 0x5678,
                        extra1Hex = "0x5678",
                        extra2 = 0x9ABC,
                        extra2Hex = "0x9ABC",
                        extra3 = 0xDEF0,
                        extra3Hex = "0xDEF0",
                    )
                    base.copy(
                        title = "Update Ripper",
                        kind = SmeditMutationPlanKind.ENEMY,
                        enemy = SmeditEnemyMutationPlan(
                            operation = "update",
                            roomId = "0x91F8",
                            roomName = "Landing Site",
                            stateId = "state-1",
                            stateCondition = "Default",
                            enemyIndex = 0,
                            before = before,
                            after = before.copy(x = 64),
                            sourceManaged = false,
                        ),
                    )
                }
                "set_room_scrolls" -> base.copy(
                    title = "Edit initial scrolls in Landing Site",
                    kind = SmeditMutationPlanKind.ROOM_SCROLLS,
                    roomScrolls = SmeditRoomScrollsMutationPlan(
                        roomId = "0x91F8",
                        roomName = "Landing Site",
                        widthScreens = 2,
                        heightScreens = 2,
                        sourceManaged = false,
                        changes = listOf(
                            SmeditRoomScrollChangePlan(
                                stateId = "state-2",
                                stateCondition = "Standard (default)",
                                x = 1,
                                y = 1,
                                beforeValue = 0,
                                beforeName = "Red",
                                afterValue = 2,
                                afterName = "Green",
                            ),
                        ),
                    ),
                )
                "edit_room_door" -> {
                    val before = SmeditRoomDoor(
                        index = 0,
                        identity = 0,
                        kind = "connection",
                        editable = true,
                        doorDefPointer = 0x9000,
                        doorDefPointerHex = "0x9000",
                        destinationRoomId = "0x9AD9",
                        destinationRoomName = "Green Brinstar",
                        bitflag = 0x0040,
                        bitflagHex = "0x0040",
                        direction = 0,
                        directionName = "Right",
                        closure = 0,
                        closureName = "None",
                        elevator = false,
                        crossArea = true,
                        doorCapCode = 0x0101,
                        doorCapCodeHex = "0x0101",
                        doorCapX = 1,
                        doorCapY = 1,
                        screenX = 0,
                        screenY = 0,
                        distanceFromDoor = 0x8000,
                        distanceFromDoorHex = "0x8000",
                        entryCode = 0,
                        entryCodeHex = "0x0000",
                        shared = false,
                    )
                    base.copy(
                        title = "Edit door 1 in Landing Site",
                        kind = SmeditMutationPlanKind.DOOR,
                        door = SmeditDoorMutationPlan(
                            roomId = "0x91F8",
                            roomName = "Landing Site",
                            sourceManaged = false,
                            before = before,
                            after = before.copy(distanceFromDoor = 0x9000, distanceFromDoorHex = "0x9000"),
                        ),
                    )
                }
                "set_room_state_fields" -> base.copy(
                    title = "Edit Landing Site · state-1",
                    kind = SmeditMutationPlanKind.ROOM_STATE_FIELDS,
                    roomStateFields = SmeditRoomStateFieldsMutationPlan(
                        roomId = "0x91F8",
                        roomName = "Landing Site",
                        stateId = "state-1",
                        stateCondition = "Event 0 set",
                        sourceManaged = false,
                        changes = listOf(
                            SmeditRoomStateFieldChange("music_data", "Music data", 0, 0x24),
                            SmeditRoomStateFieldChange("music_track", "Music track", 0, 3),
                        ),
                    ),
                )
                "set_room_state_condition" -> base.copy(
                    title = "Edit state condition in Landing Site",
                    kind = SmeditMutationPlanKind.STATE_GRAPH,
                    stateGraph = SmeditRoomStateGraphMutationPlan(
                        operation = "condition",
                        roomId = "0x91F8",
                        roomName = "Landing Site",
                        stateId = "state-1",
                        sourceManaged = false,
                        beforeOrder = listOf("state-1", "state-2"),
                        afterOrder = listOf("state-1", "state-2"),
                        beforeCondition = projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 1),
                        afterCondition = projectRoomStateCondition(
                            ProjectRoomStateConditionKind.ALL_OF,
                            children = listOf(
                                projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 7),
                                projectRoomStateCondition(ProjectRoomStateConditionKind.CURRENT_MISSILES_AT_LEAST, 25),
                            ),
                        ),
                    ),
                )
                "add_room_state" -> base.copy(
                    title = "Add state to Landing Site",
                    kind = SmeditMutationPlanKind.STATE_GRAPH,
                    stateGraph = SmeditRoomStateGraphMutationPlan(
                        operation = "add",
                        roomId = "0x91F8",
                        roomName = "Landing Site",
                        stateId = "state-new-1",
                        templateStateId = "state-1",
                        sourceManaged = false,
                        beforeOrder = listOf("state-1", "state-2"),
                        afterOrder = listOf("state-1", "state-new-1", "state-2"),
                        afterCondition = projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 7),
                        resourceBehavior = listOf("Template resources retain copy-on-write sharing."),
                    ),
                )
                "clone_room" -> base.copy(
                    title = "Clone Landing Site as Landing Site Copy",
                    kind = SmeditMutationPlanKind.ROOM_CREATION,
                    roomCreation = SmeditRoomCreationMutationPlan(
                        operation = "clone",
                        projectRoomId = "room-stable-test",
                        roomName = "Landing Site Copy",
                        areaIndex = 0,
                        areaName = "Crateria",
                        mapX = 1,
                        mapY = 2,
                        widthScreens = 5,
                        heightScreens = 5,
                        tileset = 0,
                        sourceRoomId = "0x91F8",
                        sourceRoomName = "Landing Site",
                        sourceStateId = "state-1",
                        sourceStateCondition = "Event 1 set",
                        copyDoors = true,
                        copiedDoorCount = 3,
                        resourceBehavior = listOf("Does not copy save stations."),
                    ),
                )
                else -> base
            }
            return SmeditMutationPlanningResult(
                result = SmeditToolResult(
                    output = buildJsonObject {
                        put("ok", true)
                        put("status", "approval_required")
                    },
                    isError = false,
                ),
                plan = plan,
            )
        }

        override fun approve(planId: String): SmeditMutationTransition {
            beforeApprove?.invoke()
            approvals++
            canUndo = true
            return SmeditMutationTransition(planId, "Applied room music.")
        }

        override fun reject(planId: String) {
            beforeReject?.invoke()
        }
        override fun undo() = error("not used")
        override fun redo() = error("not used")
    }

    private class PatchMutationController : SmeditMutationController {
        override var canUndo = false
        override val canRedo = false

        override fun plan(toolName: String, arguments: JsonObject): SmeditMutationPlanningResult {
            val plan = SmeditMutationPlan(
                id = "patch-plan-1",
                toolName = toolName,
                title = "Configure Environmental Damage",
                musicData = 0,
                musicTrack = 0,
                affectedRoomCount = 0,
                affectedStateCount = 0,
                affectedRoomPreview = emptyList(),
                excludedRoomIds = emptyList(),
                excludedAreas = emptyList(),
                warnings = emptyList(),
                kind = SmeditMutationPlanKind.PATCH,
                patch = SmeditPatchMutationPlan(
                    patchId = "environmental_damage",
                    patchName = "Environmental Damage",
                    configType = "environmental_damage",
                    beforeEnabled = false,
                    afterEnabled = true,
                    valueChanges = listOf(
                        SmeditPatchValueChange("heat_per_second", "Heated rooms", 0, 2),
                        SmeditPatchValueChange("lava_per_second", "Lava", 0, 5),
                        SmeditPatchValueChange("acid_per_second", "Acid", 0, 10),
                    ),
                    automaticallyDisabledPatches = emptyList(),
                ),
            )
            return SmeditMutationPlanningResult(
                result = SmeditToolResult(
                    output = buildJsonObject {
                        put("ok", true)
                        put("status", "approval_required")
                    },
                    isError = false,
                ),
                plan = plan,
            )
        }

        override fun approve(planId: String): SmeditMutationTransition {
            canUndo = true
            return SmeditMutationTransition(planId, "Applied configure environmental damage.")
        }

        override fun reject(planId: String) = Unit
        override fun undo() = error("not used")
        override fun redo() = error("not used")
    }

    private class TestProvider(
        private val response: suspend (prompt: String, runtimeContext: String?) -> AiChatReply,
    ) : AiProvider {
        override val id = AiProviderId.OPENAI

        override suspend fun listModels(apiKey: String) = listOf(AiModel("test-model"))

        override suspend fun createResponse(
            apiKey: String,
            modelId: String,
            prompt: String,
            previousResponseId: String?,
            runtimeContext: String?,
            toolDefinitions: List<SmeditToolDefinition>,
            executeTool: (suspend (AiToolCall) -> SmeditToolResult)?,
        ): AiChatReply = response(prompt, runtimeContext)
    }

    private class EmptyWorkspace : SmeditWorkspaceAccess {
        override fun workspaceSummary() = SmeditWorkspaceSummary(projectLoaded = true)
        override fun rooms() = emptyList<SmeditRoomSummary>()
        override fun room(roomId: Int): SmeditRoomDetails? = null
        override fun patches() = emptyList<SmeditPatchSummary>()
        override fun patch(identifier: String): SmeditPatchDetails? = null
        override fun editorSettings() = SmeditEditorSettingsSummary(
            theme = "DARK",
            fontSize = "MEDIUM",
            emulatorBackend = "libretro",
            emulatorFollowLiveRoom = true,
            roomSidebarTab = "TILESET",
            roomItemNamesVisible = true,
            roomMetaNamesVisible = true,
            roomEnemyNamesVisible = true,
        )
        override fun searchAsm(query: String, limit: Int) = emptyList<SmeditAsmSearchMatch>()
    }

    private fun semanticsDescendants(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::semanticsDescendants)

    private fun semanticsNodes(scene: ComposeScene): List<SemanticsNode> =
        scene.roots.flatMap { semanticsDescendants(it.semanticsOwner.unmergedRootSemanticsNode) }

    private fun semanticsText(node: SemanticsNode): String =
        if (node.config.contains(SemanticsProperties.Text)) {
            node.config[SemanticsProperties.Text].joinToString("") { it.text }
        } else ""

    private fun semanticsTextDeep(node: SemanticsNode): String =
        semanticsText(node) + node.children.joinToString("") { semanticsTextDeep(it) }
}
