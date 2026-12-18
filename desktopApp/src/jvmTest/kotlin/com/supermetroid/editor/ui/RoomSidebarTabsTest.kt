package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.asm.AsmWorkspaceState
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class RoomSidebarTabsTest {
    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)
    private fun nodes(scene: ComposeScene) = scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun label(scene: ComposeScene, text: String) = nodes(scene).single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == text
    }

    @Test fun `sidebar tab labels stay ordered and readable at small and largest text sizes`() = runBlocking<Unit> {
        for (width in listOf(300, 340, 480)) for (font in listOf(FontSize.SMALL, FontSize.LARGER)) for (experimental in listOf(false, true)) {
            val theme = EditorThemeState().apply { fontSize.value = font }
            var selected by mutableStateOf(RoomSidebarTab.ROOM_INFO)
            withHeadlessComposeScene(Constraints.fixed(width, 100), content = {
                CompositionLocalProvider(LocalEditorTheme provides theme) {
                    MaterialTheme { RoomSidebarTabs(selected, experimental) { selected = it } }
                }
            }) { scene, render ->
                val expected = listOf("Info", "Tileset", "Patterns", "Routing") + if (experimental) listOf("Generate") else emptyList()
                val labels = nodes(scene).filter { it.config.contains(SemanticsProperties.Text) }
                assertEquals(expected, labels.map { it.config[SemanticsProperties.Text].single().text })
                labels.forEach { node ->
                    val layouts = mutableListOf<TextLayoutResult>()
                    assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                    assertFalse(layouts.single().hasVisualOverflow, "$width/$font/$experimental clipped ${node.config[SemanticsProperties.Text]}")
                }
                val routing = generateSequence(label(scene, "Routing")) { it.parent }.first { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab }
                assertTrue(routing.config[SemanticsActions.OnClick].action!!.invoke())
                render()
                assertEquals(RoomSidebarTab.ROUTING, selected)
                if (experimental) {
                    selected = RoomSidebarTab.GENERATE
                    render()
                    val generate = label(scene, "Generate")
                    val layouts = mutableListOf<TextLayoutResult>()
                    assertTrue(generate.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                    assertTrue(generate.boundsInRoot.width >= layouts.single().size.width - 1,
                        "Restored Generate must scroll into view at $width/$font")
                    assertTrue(generate.boundsInRoot.right <= width)
                }
            }
        }
    }

    @Test fun `experimental setting reveals Generate and disabling it leaves Info selected`() = runBlocking<Unit> {
        var experimental by mutableStateOf(false)
        val persisted = mutableListOf<String>()
        val sidebar = RoomsSidebarState("GENERATE", persisted::add)
        val editor = EditorState().apply { testMode = true }
        val asm = AsmWorkspaceState()
        withHeadlessComposeScene(Constraints.fixed(400, 900), content = {
            MaterialTheme {
                Surface {
                    Column(Modifier.fillMaxSize()) {
                        ExperimentalFeaturesSetting(experimental) { experimental = it }
                        RoomsTabSidebar(emptyList(), null, {}, null, editor, asm, sidebar, { null }, { null }, {},
                            300f, {}, {}, {}, experimentalEnabled = experimental, modifier = Modifier.weight(1f))
                    }
                }
            }
        }) { scene, render ->
            fun hasGenerate() = nodes(scene).any { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == "Generate" }
            fun toggleExperimental() {
                val row = generateSequence(label(scene, "Enable experimental features")) { it.parent }
                    .first { it.config.contains(SemanticsActions.OnClick) }
                assertTrue(row.config[SemanticsActions.OnClick].action!!.invoke())
            }
            assertFalse(hasGenerate())
            assertEquals(RoomSidebarTab.ROOM_INFO, sidebar.selectedTab)
            assertEquals(listOf("ROOM_INFO"), persisted)
            toggleExperimental()
            render()
            assertTrue(hasGenerate())
            sidebar.select(RoomSidebarTab.GENERATE)
            render()
            assertNotNull(label(scene, "Generate room"), "Enabled Generate mounts the generator")
            toggleExperimental()
            render()
            assertFalse(hasGenerate())
            assertTrue(nodes(scene).none { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == "Generate room" })
            assertEquals(RoomSidebarTab.ROOM_INFO, sidebar.selectedTab)
            sidebar.select(RoomSidebarTab.ROUTING)
            render()
            assertNotNull(label(scene, "Open a ROM to explore room connections."))
        }
    }
}
