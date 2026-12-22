package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.*

class RoomSidebarTabsTest {
    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)
    private fun nodes(scene: ComposeScene) = scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun label(scene: ComposeScene, text: String) = nodes(scene).single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == text
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun `Info edits only custom names and keeps typing focus as the room list updates`() = runBlocking<Unit> {
        val base = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = editor.createNewRoom(NewRoomCreationRequest("Secret Room 1", false, area = 0,
            mapX = 4, mapY = 4, width = 1, height = 1, tileset = 6), base)
        val parser = editor.prepareWorkspaceParser(base)
        editor.loadRoom(room.previewRoomId, parser, requireNotNull(parser.readRoomHeader(room.previewRoomId)))
        val sidebar = RoomsSidebarState("ROOM_INFO") {}
        val asm = AsmWorkspaceState()
        val rooms by derivedStateOf { parser.roomCatalog.rooms.filter { it.handle == room.handle || it.name == "Landing Site" } }
        var selected by mutableStateOf(room.handle)
        withHeadlessComposeScene(Constraints.fixed(380, 980), content = {
            MaterialTheme {
                RoomsTabSidebar(rooms, rooms.single { it.handle == selected }, { selected = it.handle },
                    parser, editor, asm, sidebar, { null }, { null }, { error("Renaming should not reload the workspace") },
                    580f, {}, {}, {})
            }
        }) { scene, render ->
            fun field(description: String) = nodes(scene).single {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
            }
            fun nameField() = field("Room Name")
            suspend fun typeName(value: String) {
                val input = selectComposeText(TextRange(0), render, ::nameField)
                assertTrue(input.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value)))
                render()
                assertTrue(nameField().config[SemanticsProperties.Focused])
            }
            suspend fun key(code: Int) {
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0, code, AwtKeyEvent.CHAR_UNDEFINED)))
                render()
            }
            assertTrue(label(scene, "Room Name").boundsInRoot.top < label(scene, "Room ID").boundsInRoot.top)
            typeName("   ")
            assertEquals("Secret Room 1", room.name)
            typeName("Temporary")
            key(AwtKeyEvent.VK_ESCAPE)
            assertEquals("Secret Room 1", room.name)
            typeName("Baby Croc's\nCavern ")
            key(AwtKeyEvent.VK_ENTER)
            assertEquals("Baby Croc's Cavern", nameField().config[SemanticsProperties.EditableText].text)
            assertTrue(field("Search rooms or items").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("Croc's")))
            render()
            assertNotNull(label(scene, "Baby Croc's Cavern"))
            typeName("Baby Croc's Den ")
            selected = rooms.single { it.name == "Landing Site" }.handle
            render()
            assertTrue(nodes(scene).none { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == "Room Name" })
            selected = room.handle
            render()
            assertEquals("Baby Croc's Den", nameField().config[SemanticsProperties.EditableText].text)
        }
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
