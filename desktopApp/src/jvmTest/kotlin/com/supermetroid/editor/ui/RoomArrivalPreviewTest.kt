package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.runBlocking
import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import kotlin.test.*

class RoomArrivalPreviewTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun `entrance picker selects the first matching state and previews a fallback door too`() = runBlocking<Unit> {
        val first = IncomingDoorConditionOption.native(0x8123, "North entrance")
        val other = IncomingDoorConditionOption.native(0x8567, "West entrance")
        val states = listOf(
            "first" to first.condition(),
            "later" to first.condition(),
            "fallback" to projectRoomStateCondition(ProjectRoomStateConditionKind.DEFAULT),
        )
        withHeadlessComposeScene(Constraints(maxWidth = 660, maxHeight = 890), content = {
            MaterialTheme {
                RoomStateSimulatorDialog(states, 0, emptyList(), {}, listOf(first, other)) { state, door ->
                    androidx.compose.material3.Text("$state via ${door.label}")
                }
            }
        }) { scene, render ->
            fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
            fun nodes() = scene.roots.flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }
            fun label(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
            suspend fun click(text: String) {
                val node = awaitComposeValue(render, "Missing $text") {
                    nodes().firstOrNull { n -> n.config.contains(SemanticsActions.OnClick) && all(n).any { label(it) == text } }
                }
                assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            click("Choose entrance")
            click(first.label)
            assertTrue(nodes().any { label(it) == "first via North entrance" })
            click(first.label)
            click(other.label)
            assertTrue(nodes().any { label(it) == "fallback via West entrance" })
        }
    }

    @Test fun `symbolic entrances never collide with the default zero FX selector`() {
        val ref = ProjectSourceDoorReference(0, 4, "new-room")
        val native = emptyDefaultFxEntry().copy(doorSelect = 0x8888)
        val source = emptyDefaultFxEntry().copy(sourceDoor = ref, fxType = 4)
        val fallback = emptyDefaultFxEntry()
        val rows = listOf(native, source, fallback)
        assertEquals(source, entranceFx(rows, IncomingDoorConditionOption(sourceDoor = ref, label = "source")))
        assertEquals(native, entranceFx(rows, IncomingDoorConditionOption.native(0x8888)))
        assertEquals(fallback, entranceFx(rows, IncomingDoorConditionOption.native(0x8889)))
        assertNull(entranceFx(rows.dropLast(1), IncomingDoorConditionOption.native(0x8889)))
    }

    @Test fun `only complete scroll-only arrival code can change the simulated grid`() {
        val initial = listOf(1, 1)
        val analysis = DoorAsmScrollAnalysis(listOf(DoorScrollWrite(0, 0x20), DoorScrollWrite(2, 0x20)), true, true, false)
        assertEquals(listOf(2, 1), arrivalScrolls(initial, analysis))
        assertEquals(listOf(1, 1), initial)
        assertNull(arrivalScrolls(initial, analysis.copy(hasOtherEffects = true)))
        assertNull(arrivalScrolls(initial, analysis.copy(decodedCompletely = false)))
        assertNull(arrivalScrolls(initial, analysis.copy(writes = listOf(DoorScrollWrite(2, 0x22)))))
        assertNull(arrivalScrolls(initial, analysis.copy(writes = listOf(DoorScrollWrite(3, 0x20)))))
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun `show arrival is the only step that changes the displayed room state and camera`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = assertNotNull(parser.readRoomHeader(0x9879))
        editor.loadRoom(room.roomId, parser, room)
        val entrance = editor.roomEntrances(room.roomId, parser).first()
        val initial = editor.currentStateIndex
        val state = if (initial == 0) "state-2" else "state-1"
        var closed = false
        withHeadlessComposeScene(Constraints.fixed(340, 730), content = {
            MaterialTheme { RoomArrivalPanel(editor, parser, room, state, entrance) { closed = true } }
        }) { scene, render ->
            fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
            val show = awaitComposeValue(render, "No arrival navigation") {
                scene.roots.flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }.firstOrNull { node ->
                    node.config.contains(SemanticsActions.OnClick) && all(node).any { child ->
                        child.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Show arrival on map" }
                    }
                }
            }
            assertEquals(initial, editor.currentStateIndex)
            assertTrue(editor.project.rooms.isEmpty())
            assertTrue(show.config[SemanticsActions.OnClick].action!!.invoke())
            assertTrue(closed)
            assertEquals(state, editor.currentStateId)
            val door = entrance.door
            assertEquals(if (door.direction >= 4) door.doorCapCode and 255 else door.screenX * 16 + 8, editor.scrollTargetBlockX)
            assertEquals(if (door.direction >= 4) door.doorCapCode ushr 8 else door.screenY * 16 + 8, editor.scrollTargetBlockY)
            assertFalse(editor.dirty)
        }
    }

    @Test fun `entrance preview follows an unselected state and leaves loaded room and history intact`() {
        val parser = TestRomHelper.requireRomParser()
        val id = 0x9879
        val editor = EditorState()
        editor.loadRoom(id, parser, assertNotNull(parser.readRoomHeader(id)))
        val choices = editor.roomEntrances(id, parser)
        assertTrue(choices.isNotEmpty())
        val entrance = choices.first()
        val room = editor.project.getOrCreateRoom(id).also { it.ensureStateManifest(parser) }
        val selected = room.states.first { it.sourceStateIndex != editor.currentStateIndex }
        val original = editor.currentStateId
        val oldGrid = editor.workingScrolls.copyOf()
        val history = editor.undoStack.toList()
        selected.scrollChanges += ScrollChange(0, 0, 1, 2)
        selected.fxChange = FxChange(fxType = 4, liquidSurfaceStart = 123)
        room.embeddedLayer2Overrides[selected.resources.level] = true
        val inspect = RoomBuildInspection.capture(editor, parser, id, selected.id)
        val normal = assertNotNull(inspect.arrivalPreview(entrance))
        assertEquals(selected.id, normal.stateId)
        assertEquals(2, normal.initial?.first())
        assertEquals(true, normal.embedded)
        assertEquals(123, normal.fx?.liquidSurfaceStart)
        val opaque = assertNotNull(inspect.arrivalPreview(entrance.copy(arrivalLabel = "Arrival_Custom", managed = true)))
        assertNull(opaque.afterArrival)
        assertTrue(opaque.problems.any { "Arrival_Custom" in it })
        assertNull(inspect.arrivalPreview(entrance.copy(door = entrance.door.copy(destRoomPtr = 0x91F8))))
        assertEquals(original, editor.currentStateId)
        assertContentEquals(oldGrid, editor.workingScrolls)
        assertEquals(history, editor.undoStack)
        assertFalse(editor.dirty)
    }
}
