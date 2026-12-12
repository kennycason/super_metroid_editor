package com.supermetroid.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.ui.ProjectRunControls
import com.supermetroid.editor.ui.ProjectToolbar
import com.supermetroid.editor.ui.withHeadlessComposeScene
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiNavigationTest {
    @Test
    fun `sidebar contains the editor tabs in order`() {
        assertEquals(
            listOf("Rooms", "Items", "Tiles", "Patches", "Sound", "Sprites", "Map", "Text", "Enemy", "Boss", "ASM"),
            mainTabs.map { (_, label) -> label },
        )
    }

    @Test
    fun `configured AI toggles beside Run even when the toolbar wraps`() = runBlocking {
        var aiConfigured by mutableStateOf(false)
        var aiOpen by mutableStateOf(false)
        var runCount = 0
        withHeadlessComposeScene(Constraints.fixed(240, 160), content = {
            MaterialTheme {
                Box {
                    ProjectToolbar(Modifier.fillMaxWidth(), leadingContent = {
                        Text("Project", modifier = Modifier.width(150.dp))
                    }) {
                        ProjectRunControls(
                            aiConfigured = aiConfigured,
                            aiOpen = aiOpen,
                            onToggleAi = { aiOpen = !aiOpen },
                            onRun = { runCount++ },
                            runEnabled = true,
                            running = false,
                        )
                    }
                }
            }
        }) { scene, render ->
            fun label(text: String) = scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
                .singleOrNull { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == text }

            assertNotNull(label("RUN"))
            assertNull(label("AI"))
            aiConfigured = true
            render()
            val ai = button(assertNotNull(label("AI")))
            val run = button(assertNotNull(label("RUN")))
            assertEquals(ai.boundsInRoot.top, run.boundsInRoot.top)
            assertEquals(ai.boundsInRoot.right + 8f, run.boundsInRoot.left)
            assertTrue(ai.boundsInRoot.top > assertNotNull(label("Project")).boundsInRoot.bottom)

            assertTrue(ai.config[SemanticsActions.OnClick].action!!.invoke())
            assertTrue(aiOpen)
            render()
            assertTrue(button(assertNotNull(label("AI"))).config[SemanticsActions.OnClick].action!!.invoke())
            assertFalse(aiOpen)
            assertEquals(0, runCount)
            assertTrue(run.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(1, runCount)
        }
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)

    private fun button(label: SemanticsNode): SemanticsNode {
        return assertNotNull(generateSequence(label) { it.parent }.firstOrNull {
            it.config.getOrNull(SemanticsProperties.Role) == Role.Button && it.config.contains(SemanticsActions.OnClick)
        })
    }
}
