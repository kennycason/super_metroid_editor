package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RoomConnection
import com.supermetroid.editor.rom.RoomConnectionGraph
import com.supermetroid.editor.rom.RoomConnectionNode
import com.supermetroid.editor.rom.RoomConnectionProblem
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class RoomConnectionsPanelTest {
    private val rooms = listOf(RoomConnectionNode(0x91F8, "Landing Site", "Crateria"),
        RoomConnectionNode(0xA000, "Baby Croc's Cavern", "Brinstar"), RoomConnectionNode(0xA100, "Green Pirate Room", "Brinstar"))
    private val edges = listOf(RoomConnection(0x91F8, 0xA000, 1, 7, 0x8100, "Left", 0, 0),
        RoomConnection(0xA000, 0xA100, 0, 0, 0x8200, "Down", 0, 0))
    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)
    private fun nodes(scene: ComposeScene) = scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun tagged(scene: ComposeScene, tag: String) = nodes(scene).single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun click(scene: ComposeScene, tag: String) = assertTrue(tagged(scene, tag).config[SemanticsActions.OnClick].action!!.invoke())
    private fun text(scene: ComposeScene, tag: String) = descendants(tagged(scene, tag))
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.joinToString { it.text }

    @Test fun `browser finds directional routes and navigates locally until explicitly opened`() = runBlocking<Unit> {
        for (font in listOf(FontSize.SMALL, FontSize.LARGER)) {
            val theme = EditorThemeState().apply { fontSize.value = font }
            var openedRoom: Int? = null
            withHeadlessComposeScene(Constraints.fixed(860, 760), content = {
                CompositionLocalProvider(LocalEditorTheme provides theme) {
                    MaterialTheme {
                        Surface {
                            RoomConnectionsPanel(RoomConnectionGraph(rooms, edges), 0x91F8, { openedRoom = it },
                                Modifier.fillMaxSize().padding(16.dp))
                        }
                    }
                }
            }, afterTest = { surface ->
                val file = java.io.File(TestRomHelper.outputDir(), "room-connections-${font.name.lowercase()}.png")
                file.parentFile.mkdirs()
                surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { file.writeBytes(it.bytes) } }
            }) { scene, render ->
                click(scene, "connection-destination")
                render()
                val search = selectComposeText(TextRange(0), render) {
                    nodes(scene).single { it.config.contains(SemanticsActions.SetText) }
                }
                assertTrue(search.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("a100")))
                render()
                assertEquals("a100", nodes(scene).single { it.config.contains(SemanticsActions.SetText) }.config[SemanticsProperties.EditableText].text)
                assertEquals("1 room", text(scene, "connection-search-count"))
                click(scene, "connection-choice-${0xA100}")
                render()
                assertContains(text(scene, "connection-route-result"), "2 door transitions")
                assertNull(openedRoom, "Selecting a route target must leave the canvas alone")
                click(scene, "connection-swap")
                render()
                assertContains(text(scene, "connection-route-result"), "No directed route")
                click(scene, "connection-incoming-${0xA000}-0")
                render()
                assertContains(text(scene, "connection-source"), "Baby Croc's Cavern")
                assertNull(openedRoom, "Browsing incoming links must leave the canvas alone")
                click(scene, "connection-open")
                assertEquals(0xA000, openedRoom)
                assertTrue(tagged(scene, "connection-open").boundsInRoot.right <= 860)
            }
        }
    }

    @Test fun `refresh keeps chosen rooms while replacing route evidence and reports missing source data`() = runBlocking<Unit> {
        var graph by mutableStateOf(RoomConnectionGraph(rooms, edges))
        withHeadlessComposeScene(Constraints.fixed(640, 700), content = {
            MaterialTheme { RoomConnectionsPanel(graph, 0x91F8, {}) }
        }) { scene, render ->
            click(scene, "connection-destination")
            render()
            click(scene, "connection-choice-${0xA100}")
            render()
            assertContains(text(scene, "connection-route-result"), "2 door transitions")
            graph = RoomConnectionGraph(rooms, edges.take(1), listOf(RoomConnectionProblem(0xA000, "Source is invalid")))
            render()
            assertContains(text(scene, "connection-route-result"), "Missing data may hide a route")
            assertContains(text(scene, "connection-source"), "Landing Site")
            assertContains(text(scene, "connection-destination"), "Green Pirate Room")
            assertTrue(nodes(scene).any { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { "Source is invalid" in it.text } == true })
        }
    }

    @Test fun `routing fits a narrow sidebar with scrolling and retained route choices`() = runBlocking<Unit> {
        for (font in listOf(FontSize.SMALL, FontSize.LARGER)) {
            val theme = EditorThemeState().apply { fontSize.value = font }
            val state = RoomConnectionsState(0x91F8).apply { destinationRoomId.value = 0xA100 }
            val scroll = ScrollState(0)
            withHeadlessComposeScene(Constraints.fixed(340, 420), content = {
                CompositionLocalProvider(LocalEditorTheme provides theme) {
                    MaterialTheme {
                        Surface {
                            Column(Modifier.fillMaxSize()) {
                                RoomSidebarTabs(RoomSidebarTab.ROUTING, false, {})
                                RoomConnectionsPanel(RoomConnectionGraph(rooms, edges), 0x91F8, {},
                                    Modifier.weight(1f).padding(8.dp), compact = true, state = state, scrollState = scroll)
                            }
                        }
                    }
                }
            }, afterTest = { surface ->
                val file = java.io.File(TestRomHelper.outputDir(), "room-routing-sidebar-${font.name.lowercase()}.png")
                file.parentFile.mkdirs()
                surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { file.writeBytes(it.bytes) } }
            }) { scene, render ->
                assertContains(text(scene, "connection-route-result"), "2 door transitions")
                assertTrue(scroll.maxValue > 0, "The routing pane must scroll inside the resized sidebar")
                scroll.scrollTo(scroll.maxValue)
                render()
                assertEquals(0x91F8, state.sourceRoomId.value)
                assertEquals(0xA100, state.destinationRoomId.value)
                assertTrue(tagged(scene, "connection-outgoing-${0x91F8}-1").boundsInRoot.width > 0)
                nodes(scene).filter { it.config.contains(SemanticsActions.GetTextLayoutResult) }.forEach { node ->
                    val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                    assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                    assertTrue(layouts.none { it.hasVisualOverflow }, "$font clipped routing text")
                }
                scroll.scrollTo(0)
                render()
            }
        }
    }
}
