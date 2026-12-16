package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.RoomInfo
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class RoomListViewTest {
    @Test fun `search keeps focus after backspacing matching and unmatched queries to empty`() = runBlocking {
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
}
