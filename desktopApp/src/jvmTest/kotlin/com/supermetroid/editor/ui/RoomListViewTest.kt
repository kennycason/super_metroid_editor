package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class RoomListViewTest {
    @Test fun `room scrollbar appears for overflow and middle drag scrolls without selecting`() = runBlocking<Unit> {
        val rooms = List(60) { RoomInfo("0x${(0x9100 + it).toString(16)}", "room$it", "Room $it") }
        var selected: RoomInfo? = null
        withHeadlessComposeScene(Constraints.fixed(400, 500), content = {
            MaterialTheme { RoomListView(rooms, null, null, null, onRoomSelected = { selected = it }) }
        }) { scene, render ->
            fun SemanticsNode.tree(): List<SemanticsNode> = listOf(this) + children.flatMap { it.tree() }
            fun nodes() = scene.roots.flatMap { it.semanticsOwner.unmergedRootSemanticsNode.tree() }
            fun visibleRooms() = nodes().filter { it.layoutInfo.isPlaced }.flatMap {
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { value -> value.text }
            }.filter { it.startsWith("Room ") }
            awaitComposeValue(render, "Missing room scrollbar") {
                nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "picker-scrollbar" }
            }
            val before = visibleRooms()
            scene.sendPointerEvent(PointerEventType.Move, Offset(120f, 390f))
            scene.sendPointerEvent(PointerEventType.Press, Offset(120f, 390f), buttons = PointerButtons(isTertiaryPressed = true),
                button = PointerButton.Tertiary)
            scene.sendPointerEvent(PointerEventType.Move, Offset(120f, 165f), buttons = PointerButtons(isTertiaryPressed = true))
            scene.sendPointerEvent(PointerEventType.Release, Offset(120f, 165f), button = PointerButton.Tertiary)
            render()
            val after = visibleRooms()
            assertTrue(before.isNotEmpty() && after.isNotEmpty() && before.first() != after.first(), "$before → $after")
            assertEquals(null, selected)
        }
    }

    @Test fun `search keeps focus after backspacing matching and unmatched queries to empty`() = runBlocking<Unit> {
        val availableRooms = listOf(
            RoomInfo("0x91F8", "landingSite", "Landing Site"),
            RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance"),
        )
        var rooms by mutableStateOf(emptyList<RoomInfo>())
        var selected by mutableStateOf<RoomInfo?>(null)
        withHeadlessComposeScene(Constraints.fixed(400, 600), content = {
            MaterialTheme {
                RoomListView(rooms, selected, null, null, onRoomSelected = { selected = it })
            }
        }) { scene, render ->
            fun SemanticsNode.tree(): List<SemanticsNode> = listOf(this) + children.flatMap { it.tree() }
            fun search() = scene.roots.flatMap { it.semanticsOwner.unmergedRootSemanticsNode.tree() }
                .single { it.config.contains(SemanticsActions.SetText) }
            fun key(code: Int, character: Char = AwtKeyEvent.CHAR_UNDEFINED) {
                for (type in listOf(AwtKeyEvent.KEY_PRESSED, AwtKeyEvent.KEY_RELEASED)) {
                    scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), type, 0L, 0, code, character)))
                }
            }

            rooms = availableRooms
            render()
            key(AwtKeyEvent.VK_DOWN)
            render()
            assertEquals(availableRooms.first(), selected, "Room navigation should receive initial focus when rooms load")

            for (query in listOf("Landing", "zzzz")) {
                val field = selectComposeText(TextRange(0, search().config[SemanticsProperties.EditableText].length), render, ::search)
                assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(query)))
                render()
                selectComposeText(TextRange(query.length), render, ::search)
                repeat(query.length) {
                    key(AwtKeyEvent.VK_BACK_SPACE, '\b')
                    render()
                }
                assertEquals("", search().config[SemanticsProperties.EditableText].text)
                assertEquals(true, search().config.getOrNull(SemanticsProperties.Focused), "Clearing '$query' must keep the search focused")
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_TYPED, 0L, 0, AwtKeyEvent.VK_UNDEFINED, 'g')))
                render()
                assertEquals("g", search().config[SemanticsProperties.EditableText].text, "Typing should continue without clicking the field again")
            }
        }
    }

    @Test fun `rooms search matches room names and placed pickups across states and edits`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val names = setOf(
            "Bowling Alley", "Big Pink", "Main Street", "Wasteland", "Landing Site", "Spore Spawn Super Room",
            "Crateria Power Bomb Room", "Bomb Torizo Room", "Green Brinstar Missile Station",
        )
        val rooms = parser.roomCatalog.rooms.filter { it.name in names } +
            RoomInfo("0x92B3", "gauntletEntrance", "Reserve Depot")
        val landing = rooms.single { it.name == "Landing Site" }
        val editor = EditorState().apply {
            testMode = true
            loadRoom(landing.getRoomIdAsInt(), parser, requireNotNull(parser.readRoomHeader(landing.getRoomIdAsInt())))
        }
        var activeEditor by mutableStateOf<EditorState?>(null)
        withHeadlessComposeScene(Constraints.fixed(420, 800), content = {
            MaterialTheme { RoomListView(rooms, null, parser, activeEditor, onRoomSelected = {}) }
        }) { scene, render ->
            fun SemanticsNode.tree(): List<SemanticsNode> = listOf(this) + children.flatMap { it.tree() }
            fun nodes() = scene.roots.flatMap { it.semanticsOwner.unmergedRootSemanticsNode.tree() }
            suspend fun search(query: String) {
                val field = nodes().single { it.config.contains(SemanticsActions.SetText) }
                assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(query)))
                render()
            }
            fun texts() = nodes().filter { it.layoutInfo.isPlaced }
                .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
            fun expectRooms(vararg expected: String) {
                val visible = texts()
                assertEquals(expected.toSet(), visible.intersect(rooms.map { it.name }.toSet()), visible.toString())
            }

            search("  ReSeRvE  ")
            expectRooms("Bowling Alley", "Reserve Depot")
            assertTrue("0xc98e · Reserve Tank" in texts())
            for (query in listOf("reserve tank", "  Reserve   Tanks ", "reserves", "ReserveTanks", "R-Tank", "r tanks")) {
                search(query)
                expectRooms("Bowling Alley")
                assertTrue("0xc98e · Reserve Tank" in texts())
            }
            for (query in listOf("missile", "missiles")) {
                search(query)
                expectRooms("Big Pink", "Bowling Alley", "Main Street")
                assertTrue("0xcfc9 · Missile" in texts())
            }
            for (query in listOf("super", "supers", "super missile", "  Super   Missiles  ")) {
                search(query)
                expectRooms("Main Street", "Spore Spawn Super Room")
                assertTrue("0xcfc9 · Super Missile" in texts())
            }
            for (query in listOf("power", "power bomb", "power bombs", "powerbomb", "PowerBombs")) {
                search(query)
                expectRooms("Wasteland", "Crateria Power Bomb Room")
            }
            for (query in listOf("bomb", "bombs")) {
                search(query)
                expectRooms("Bomb Torizo Room")
            }
            search("missile station")
            expectRooms("Green Brinstar Missile Station")
            search("0x91f8")
            expectRooms("Landing Site")
            search("gauntletEntrance")
            expectRooms("Reserve Depot")
            search("Crateria")
            expectRooms("Landing Site", "Reserve Depot", "Bomb Torizo Room", "Crateria Power Bomb Room")

            activeEditor = editor
            editor.addPlm(0xEED7, 4, 6, 122, ItemStateScope.THIS_STATE)
            for (query in listOf("energy tank", "energy tanks", "E-Tanks", "etank")) {
                search(query)
                expectRooms("Landing Site")
                assertTrue("0x91f8 · Energy Tank" in texts())
            }
            search("reserve tanks")
            expectRooms("Bowling Alley")
            editor.addPlm(0xEF27, 5, 6, 123, ItemStateScope.THIS_STATE)
            render()
            expectRooms("Bowling Alley", "Landing Site")
            assertTrue("0x91f8 · Reserve Tank" in texts())
            assertTrue(editor.undo())
            render()
            expectRooms("Bowling Alley")
            search("reserve")
            editor.addPlm(0xEFCF, 5, 6, 123, ItemStateScope.THIS_STATE)
            render()
            expectRooms("Bowling Alley", "Reserve Depot", "Landing Site")
            assertTrue(editor.undo())
            render()
            expectRooms("Bowling Alley", "Reserve Depot")
            assertTrue(editor.redo())
            editor.switchRoomState((editor.currentStateIndex + 1) % parser.parseRoomStates(landing.getRoomIdAsInt()).size, parser)
            assertTrue(editor.workingPlms.none { it.id == 0xEFCF })
            render()
            expectRooms("Bowling Alley", "Reserve Depot", "Landing Site")
            search("reserve tanks")
            expectRooms("Bowling Alley", "Landing Site")
        }
    }
}
