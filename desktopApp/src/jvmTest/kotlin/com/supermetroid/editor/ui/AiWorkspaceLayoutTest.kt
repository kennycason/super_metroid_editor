package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.ai.AiConversationStore
import com.supermetroid.editor.ai.AiCredentialStore
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Surface
import org.junit.jupiter.api.io.TempDir

class AiWorkspaceLayoutTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `composer keeps useful height grows for multiline text and conversation stays at bottom`() = runBlocking {
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
        )
        repeat(18) { index ->
            state.addChatMessage(
                if (index % 2 == 0) AiChatRole.USER else AiChatRole.ASSISTANT,
                "Conversation history line $index with enough text to occupy the viewport.",
            )
        }
        state.addChatMessage(AiChatRole.ASSISTANT, "Newest marker")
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
            val initialComposerHeight = tagged(scene, "ai-prompt").boundsInRoot.height
            assertTrue(
                initialComposerHeight >= 96f,
                "Composer collapsed to $initialComposerHeight px; tags=" + nodes(scene).filter {
                    it.config.contains(SemanticsProperties.TestTag)
                }.joinToString { "${it.config[SemanticsProperties.TestTag]}=${it.boundsInRoot}" },
            )
            assertConversationAtBottom(scene, listState, render)
            assertNewestMessageVisible(scene)

            val prompt = tagged(scene, "ai-prompt")
            val multiline = (1..8).joinToString("\n") { "A longer prompt line $it" }
            assertTrue(prompt.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(multiline)))
            val grownComposerHeight = awaitComposeValue(render, "Composer did not grow for multiline input") {
                val field = tagged(scene, "ai-prompt")
                field.boundsInRoot.height.takeIf { height ->
                    height > initialComposerHeight && field.config[SemanticsProperties.EditableText].text == multiline
                }
            }
            assertTrue(grownComposerHeight <= 240f, "Composer exceeded its bounded maximum")
            assertConversationAtBottom(scene, listState, render)
            assertNewestMessageVisible(scene)
        }
    }

    @Test
    fun `selectable messages survive conversation replacement and smart link changes`() {
        val state = AiWorkspaceState(
            credentialStore = AiCredentialStore(temporary) { null },
            conversationStore = AiConversationStore(temporary),
            providerList = emptyList(),
        )
        repeat(40) { index ->
            state.addChatMessage(
                if (index % 2 == 0) AiChatRole.USER else AiChatRole.ASSISTANT,
                "Initial conversation $index references room 0x91F8 and ASM address \$8F:91F8.",
            )
        }
        var roomIds by mutableStateOf(emptySet<Int>())
        var asmLinksEnabled by mutableStateOf(false)
        val listState = LazyListState()

        val scene = ComposeScene()
        val surface = Surface.makeRasterN32Premul(900, 600)
        try {
            scene.constraints = Constraints.fixed(900, 600)
            scene.setContent {
                CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                    MaterialTheme {
                        Box(Modifier.fillMaxSize()) {
                            AiWorkspaceCanvas(
                                state = state,
                                modifier = Modifier.fillMaxSize(),
                                listState = listState,
                                smartLinkRoomIds = roomIds,
                                asmSmartLinksEnabled = asmLinksEnabled,
                            )
                        }
                    }
                }
            }
            var frameTime = System.nanoTime()
            fun render() {
                repeat(8) {
                    frameTime += 16_666_667
                    scene.render(surface.canvas, frameTime)
                }
            }

            render()
            repeat(8) {
                runBlocking { listState.scrollToItem(0) }
                render()
                runBlocking { listState.scrollToItem(state.conversationItems.lastIndex) }
                render()
            }
            repeat(12) { cycle ->
                state.newConversation()
                state.addChatMessage(AiChatRole.USER, "Inspect Landing Site state $cycle")
                state.addChatMessage(
                    AiChatRole.ASSISTANT,
                    "Room 0x91F8 uses cap \$C8A8 and code \$8F:91F8 for cycle $cycle.",
                )
                roomIds = if (cycle % 2 == 0) setOf(0x91F8) else emptySet()
                asmLinksEnabled = cycle % 3 == 0
                render()
            }
        } finally {
            scene.close()
            surface.close()
        }
    }

    private suspend fun assertConversationAtBottom(scene: ComposeScene, state: LazyListState, render: suspend () -> Unit) {
        val list = tagged(scene, "ai-message-list")
        val range = list.config[SemanticsProperties.VerticalScrollAxisRange]
        awaitComposeValue(render, "Conversation did not scroll to its newest message") {
            Unit.takeIf { !state.canScrollForward && range.maxValue() - range.value() < 1f }
        }
    }

    private fun assertNewestMessageVisible(scene: ComposeScene) {
        val newest = nodes(scene).filter { text(it) == "Newest marker" }
            .maxByOrNull { it.boundsInRoot.height }?.boundsInRoot
            ?: error("Newest message semantics were not composed")
        val conversation = tagged(scene, "ai-conversation").boundsInRoot
        assertTrue(
            newest.height > 0f && newest.top >= conversation.top && newest.bottom <= conversation.bottom,
            "Newest message is outside the conversation viewport: newest=$newest, conversation=$conversation",
        )
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::descendants)

    private fun nodes(scene: ComposeScene): List<SemanticsNode> =
        scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }

    private fun tagged(scene: ComposeScene, tag: String): SemanticsNode =
        nodes(scene).single {
            it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag] == tag
        }

    private fun text(node: SemanticsNode): String =
        if (node.config.contains(SemanticsProperties.Text)) {
            node.config[SemanticsProperties.Text].joinToString("") { it.text }
        } else ""
}
