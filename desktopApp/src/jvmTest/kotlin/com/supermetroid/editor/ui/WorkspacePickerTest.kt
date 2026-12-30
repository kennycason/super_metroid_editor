package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.mainTabs
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.workspaceShortcut
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.KeyEvent as AwtKey
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class WorkspacePickerTest {
    private fun key(code: Int, modifiers: Int = 0, type: Int = AwtKey.KEY_PRESSED) =
        KeyEvent(AwtKey(Canvas(), type, 0L, modifiers, code, AwtKey.CHAR_UNDEFINED))

    private fun ComposeScene.nodes(): List<SemanticsNode> {
        fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::walk)
        return roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }

    @Test fun `filtering station and gate groups keeps the actual gate parameter`() = runBlocking<Unit> {
        val editor = EditorState().apply { testMode = true }
        val open = mutableStateOf(true)
        var choice: Pair<Int, Int>? = null
        withHeadlessComposeScene(Constraints.fixed(460, 600), content = {
            MaterialTheme {
                StationGateMenu(editor, open.value, { open.value = false },
                    placeStation = { fail("Selected a station instead of a gate") },
                    placeGate = { choice = it.plmId to it.param })
            }
        }) { scene, render ->
            val search = scene.nodes().single { it.config.contains(SemanticsActions.SetText) }
            assertTrue(search.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("yellow (right)")))
            render()
            assertNull(choice)
            scene.sendKeyEvent(key(AwtKey.VK_ENTER))
            render()
            assertFalse(open.value)
            assertEquals(0xC836 to 0x0E, choice)
        }
    }

    @Test fun `workspace shortcuts require the platform command key and exactly the intended modifiers`() {
        for (mac in listOf(false, true)) {
            val command = if (mac) AwtKey.META_DOWN_MASK else AwtKey.CTRL_DOWN_MASK
            mainTabs.forEachIndexed { index, tab ->
                val code = AwtKey.VK_0 + if (index < 9) index + 1 else 0
                val mods = if (index == 10) command or AwtKey.SHIFT_DOWN_MASK else command
                assertEquals(tab.id, workspaceShortcut(key(code, mods), mac), tab.name)
                assertNull(workspaceShortcut(key(code), mac))
                assertNull(workspaceShortcut(key(code, mods), !mac))
                assertNull(workspaceShortcut(key(code, mods or AwtKey.ALT_DOWN_MASK), mac))
                assertNull(workspaceShortcut(key(code, mods, AwtKey.KEY_RELEASED), mac))
                assertTrue(HelpTopic.KEYS.matches(tab.shortcut))
            }
            assertNull(workspaceShortcut(key(AwtKey.VK_1, command or AwtKey.SHIFT_DOWN_MASK), mac))
            assertNull(workspaceShortcut(key(AwtKey.VK_S, command), mac))
        }
    }

    @Test fun `filtering the Map room picker preserves a pending move and selects by the original room ID`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val map = MinimapEditorState().apply {
            loadArea(parser, 0, editor, selectRoomId = 0x91F8)
            moveRoom(1, 0, editor)
        }
        val move = assertNotNull(map.moveBuffer)
        withHeadlessComposeScene(Constraints.fixed(440, 1050), content = {
            MaterialTheme { MinimapSidebar(map, parser, editor) }
        }) { scene, render ->
            val current = scene.nodes().single { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text?.startsWith("0x91F8 ") == true }
            val button = generateSequence(current) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
            for (code in listOf(AwtKey.VK_ESCAPE, AwtKey.VK_ENTER)) {
                button.config[SemanticsActions.OnClick].action!!.invoke()
                render()
                val search = scene.nodes().single { it.config.getOrNull(SemanticsProperties.Focused) == true && it.config.contains(SemanticsActions.SetText) }
                search.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("0x93FE"))
                render()
                assertSame(move, map.moveBuffer)
                assertEquals(0x91F8, map.selectedRoom?.roomId)
                scene.sendKeyEvent(key(code))
                render()
                if (code == AwtKey.VK_ESCAPE) assertSame(move, map.moveBuffer)
            }
            assertEquals(0x93FE, map.selectedRoom?.roomId)
            assertFalse(map.isMovingRoom)
            assertTrue(map.undoStack.isEmpty())
        }
    }

    @Test fun `search keeps focus and exposes the selection while only Enter commits the original value`() = runBlocking<Unit> {
        val open = mutableStateOf(true)
        val chosen = mutableListOf<Int>()
        val options = (0x91C0..0x91FF).toList()
        withHeadlessComposeScene(Constraints.fixed(540, 480), content = {
            MaterialTheme {
                SearchableMenu(open.value, { open.value = false }, options, selected = { it == 0x91F8 },
                    label = { "0x${it.toString(16).uppercase()} Room" }, onSelect = { chosen += it })
            }
        }) { scene, render ->
            fun field() = scene.nodes().single { it.config.contains(SemanticsActions.SetText) }
            fun search(text: String) = assertTrue(field().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(text)))
            fun hasScrollbar() = scene.nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == "picker-scrollbar" }
            fun visible(label: String) = scene.nodes().any { it.boundsInWindow.height > 0 &&
                it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == label }
            assertTrue(hasScrollbar())
            assertTrue(visible("0x91F8 Room"))
            assertTrue(field().config[SemanticsProperties.Focused])
            val list = scene.nodes().single { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }
            assertTrue(list.config[SemanticsActions.ScrollBy].action!!.invoke(0f, -3000f))
            render()
            assertTrue(visible("0x91C0 Room"))
            assertFalse(visible("0x91F8 Room"))
            assertTrue(chosen.isEmpty())
            search("missing"); render()
            assertTrue(visible("No matches"))
            scene.sendKeyEvent(key(AwtKey.VK_ENTER)); render()
            assertTrue(open.value)
            search("0x91f8"); render()
            assertTrue(visible("0x91F8 Room"))
            assertFalse(hasScrollbar())
            scene.sendKeyEvent(key(AwtKey.VK_ESCAPE)); render()
            assertFalse(open.value)
            assertTrue(chosen.isEmpty())
            open.value = true
            render()
            search("91f"); render()
            scene.sendKeyEvent(key(AwtKey.VK_DOWN)); render()
            scene.sendKeyEvent(key(AwtKey.VK_DOWN)); render()
            scene.sendKeyEvent(key(AwtKey.VK_UP)); render()
            assertTrue(chosen.isEmpty())
            scene.sendKeyEvent(key(AwtKey.VK_ENTER)); render()
            assertEquals(listOf(0x91F1), chosen)
            assertFalse(open.value)
        }
    }
}
