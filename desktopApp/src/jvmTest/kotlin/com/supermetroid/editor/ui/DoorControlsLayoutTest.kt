package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.asm.*
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.serialization.json.Json
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Surface
import org.junit.jupiter.api.io.TempDir
import java.awt.Canvas
import java.io.File
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.math.abs
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class DoorControlsLayoutTest {
    @TempDir lateinit var directory: File

    @Test fun `camera defaults are hidden until Advanced and selecting Automatic is a read only no op`() {
        for (asm in listOf(false, true)) {
            val fixture = fixture(asm)
            val before = Json.encodeToString(SmEditProject.serializer(), fixture.editor.project)
            val history = fixture.editor.undoStack.toList()
            val dirty = fixture.editor.dirty
            withScene(content = { tilePanel(fixture) }) { scene, render ->
                assertTrue(nodes(scene).none { text(it).startsWith("Arrival camera:") })
                assertTrue(nodes(scene).none { text(it) == "Review camera setup" })
                click(nodes(scene).single { text(it) == "▸ Advanced" }); render()
                val camera = nodes(scene).single { text(it) == "Arrival camera: Automatic ▾" }
                val destination = fixture.rooms.single { it.getRoomIdAsInt() == fixture.editor.doorEntries.first().destRoomPtr }
                assertTrue(nodes(scene).any { text(it) == "Camera when entering ${destination.name}" })
                click(camera); render()
                click(nodes(scene).single { text(it) == "Automatic (recommended)" }); render()
                assertEquals(before, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
                assertEquals(history, fixture.editor.undoStack)
                assertEquals(dirty, fixture.editor.dirty)
            }
        }
    }

    @Test fun `ambiguous inferred camera is visible normally and Review opens its Advanced override`() {
        val fixture = fixture(asm = false)
        val editor = fixture.editor
        editor.loadRoom(0x91F8, fixture.parser, assertNotNull(fixture.parser.readRoomHeader(0x91F8)))
        editor.updateDoor(0, editor.doorEntries.first().copy(destRoomPtr = 0x99BD, bitflag = 0x0400,
            doorCapCode = 0x0601, screenX = 0, screenY = 0, entryCode = 0))
        val reference = fixture.parser.parseDoorList(assertNotNull(fixture.parser.readRoomHeader(0x92FD)).doorOut).first()
        editor.project.getOrCreateRoom(0x92FD).apply {
            doorChanges += com.supermetroid.editor.data.DoorChange(0, 0x99BD, 0, 0, 0, 0, 0x8000, 0)
            cameraEntries[com.supermetroid.editor.rom.cameraDoorKey(reference.doorDefPtr, 0)] =
                com.supermetroid.editor.data.DoorCameraSetup(com.supermetroid.editor.data.CameraMode.PRESERVE)
        }
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        withScene(content = { Column { RoomDoorsSection(0x91F8, fixture.parser, editor, fixture.rooms, null, null) } }) { scene, render ->
            assertTrue(nodes(scene).any { text(it).startsWith("Arrival camera needs attention:") })
            assertTrue(nodes(scene).none { text(it).startsWith("Arrival camera:") })
            click(nodes(scene).single { text(it) == "Review camera setup" }); render()
            assertTrue(nodes(scene).any { text(it) == "Arrival camera: Automatic ▾" })
            assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
        }
    }

    @Test
    fun `long connection and destination names fit selected controls and wider menus at every font size`() {
        val fixture = fixture(asm = false)
        val rooms = fixture.rooms.map { it.copy(name = "An especially long Pink Brinstar Hopper Room destination — ${it.name}") }
        for (font in FontSize.entries) withScene(font = font, content = {
            tilePanel(fixture, rooms, initialBts = 0x80)
        }) { scene, render ->
            assertTrue(nodes(scene).none { text(it).startsWith("Connection 1 →") }, "Stored connection is an advanced detail")
            val destination = nodes(scene).single { text(it).startsWith("An especially long") }
            assertFits(destination, "$font selected destination room")
            assertTrue(layout(destination).lineCount > 1, "Exercise wrapping, not just short labels")
            val heading = nodes(scene).single { text(it) == "Door Connection" }
            val roomField = tagged(scene, "door-room-picker")
            val doorField = tagged(scene, "door-destination-picker")
            val travel = nodes(scene).single { text(it) == "Travel:" }
            assertTrue(heading.boundsInRoot.bottom <= roomField.boundsInRoot.top)
            assertTrue(roomField.boundsInRoot.bottom <= doorField.boundsInRoot.top)
            assertTrue(doorField.boundsInRoot.bottom <= travel.boundsInRoot.top)
            assertTrue(nodes(scene).none { text(it) == "Screen col:" || text(it) == "Screen row:" })
            click(nodes(scene).single { text(it) == "▸ Advanced" }); render()
            assertTrue(nodes(scene).first { it.config.contains(SemanticsActions.ScrollBy) }
                .config[SemanticsActions.ScrollBy].action!!.invoke(0f, 250f))
            render()
            val selected = nodes(scene).single { text(it).startsWith("Connection 1 →") }
            assertFits(selected, "$font selected connection")

            click(selected); render()
            val menuLabels = nodes(scene).filter { text(it).startsWith("Connection ") && it.id != selected.id }
                .filter { clickable(it).boundsInRoot.width >= 380 }
            assertEquals(fixture.editor.doorEntries.size, menuLabels.size, "Every connection appears in the wider menu")
            menuLabels.forEach { assertFits(it, "$font menu ${text(it)}") }
            val rows = menuLabels.sortedBy { it.boundsInRoot.top }
            rows.zipWithNext().forEach { (first, second) ->
                assertTrue(first.boundsInRoot.bottom <= second.boundsInRoot.top, "Connection labels must not overlap")
            }
            assertTrue(nodes(scene).none { text(it) == "Use existing connection…" })
        }
    }

    @Test
    fun `tile subtype menu fits complete labels on one line`() {
        val fixture = fixture(asm = false)
        for (font in FontSize.entries) withScene(font = font, content = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                tilePanel(fixture, initialBlockType = 0xC)
            }
        }) { scene, render ->
            click(nodes(scene).single { text(it) == "Any Weapon (reform, 1x1)" })
            render()

            val options = nodes(scene).filter { text(it).startsWith("0x0") }
            assertEquals(12, options.size)
            for (option in options) {
                assertFits(option, "$font ${text(option)}")
                assertEquals(1, layout(option).lineCount, text(option))
            }
        }
    }

    @Test
    fun `room browsing changing cancelling and empty destinations never edit until an actual door is chosen`() {
        val fixture = fixture(asm = false)
        val original = fixture.editor.doorEntries.toList()
        val door = original.first()
        val choices = destinationChoices(fixture, door.direction)
        val target = choices.first { it.second.size > 1 }
        val other = choices.first { it.first != target.first && it.second.isNotEmpty() }
        val empty = choices.first { it.second.isEmpty() }
        val before = Json.encodeToString(SmEditProject.serializer(), fixture.editor.project)
        val dirty = fixture.editor.dirty
        val history = fixture.editor.undoVersion
        val level = assertNotNull(fixture.editor.workingLevelData).copyOf()
        withScene(content = { tilePanel(fixture) }) { scene, render ->
            fun assertUnchanged() {
                assertEquals(original, fixture.editor.doorEntries)
                assertEquals(before, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
                assertEquals(dirty, fixture.editor.dirty)
                assertEquals(history, fixture.editor.undoVersion)
                assertContentEquals(level, fixture.editor.workingLevelData)
            }
            click(tagged(scene, "door-room-picker")); render()
            searchRooms(scene, target.first.name); render()
            scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0,
                AwtKeyEvent.VK_ESCAPE, AwtKeyEvent.CHAR_UNDEFINED))); render()
            assertUnchanged()

            chooseRoom(scene, render, target.first)
            assertUnchanged()
            assertTrue(nodes(scene).any { text(it) == "Cancel room choice" })
            chooseRoom(scene, render, other.first)
            assertUnchanged()
            assertTrue(descendants(tagged(scene, "door-room-picker")).any { text(it) == other.first.name })
            click(nodes(scene).single { text(it) == "Cancel room choice" }); render()
            assertUnchanged()
            assertFalse(nodes(scene).any { text(it) == "Cancel room choice" })

            chooseRoom(scene, render, empty.first)
            assertTrue(tagged(scene, "door-destination-picker").config.contains(SemanticsProperties.Disabled))
            assertTrue(nodes(scene).any { text(it).startsWith("No compatible ") })
            assertUnchanged()
            click(nodes(scene).single { text(it) == "Cancel room choice" }); render()

            chooseRoom(scene, render, target.first)
            click(tagged(scene, "door-destination-picker")); render()
            val opening = target.second.last()
            click(nodes(scene).last { text(it) == doorDestinationLabel(opening.direction, opening.screenX, opening.screenY) })
            render()
            val updated = fixture.editor.doorEntries.first()
            assertEquals(opening.roomId, updated.destRoomPtr)
            assertEquals(opening.screenX, updated.screenX)
            assertEquals(opening.screenY, updated.screenY)
            assertEquals(opening.doorCapCode, updated.doorCapCode)
            assertEquals(original.drop(1), fixture.editor.doorEntries.drop(1), "Other connections must not change")
            assertContentEquals(level, fixture.editor.workingLevelData)
            assertTrue(fixture.editor.dirty)
            assertFalse(nodes(scene).any { text(it) == "Cancel room choice" }, "A committed choice is no longer a draft")
        }
    }

    @Test
    fun `destination drafts reset on source selection state data changes and unavailable controls and reject stale popup actions`() {
        val fixture = fixture(asm = false)
        fixture.editor.switchRoomState(0, fixture.parser)
        val current = mutableStateOf(fixture.editor.doorEntries.first())
        val selection = mutableStateOf(0)
        val enabled = mutableStateOf(true)
        val selected = mutableListOf<DoorwayOpening>()
        val target = destinationChoices(fixture, current.value.direction).first { it.second.isNotEmpty() }
        val before = Json.encodeToString(SmEditProject.serializer(), fixture.editor.project)
        withScene(content = {
            Column { DoorDestinationPicker(current.value, fixture.room.roomId, current.value.direction,
                fixture.rooms, fixture.parser, fixture.editor, enabled.value,
                selectionKey = selection.value, onDoorwaySelected = { selected += it }) }
        }) { scene, render ->
            fun stage() { chooseRoom(scene, render, target.first); assertTrue(nodes(scene).any { text(it) == "Cancel room choice" }) }
            fun assertCleared() { assertFalse(nodes(scene).any { text(it) == "Cancel room choice" }); assertTrue(selected.isEmpty()) }
            stage(); selection.value++; render(); assertCleared()
            stage(); fixture.editor.switchRoomState(1, fixture.parser); render(); assertCleared()
            stage(); current.value = current.value.copy(screenX = current.value.screenX + 1); render(); assertCleared()
            stage(); enabled.value = false; render(); assertCleared()
            assertTrue(tagged(scene, "door-room-picker").config.contains(SemanticsProperties.Disabled))
            enabled.value = true; render()
            stage(); click(tagged(scene, "door-destination-picker")); render()
            val opening = target.second.first()
            val staleAction = clickable(nodes(scene).last { text(it) == doorDestinationLabel(opening.direction, opening.screenX, opening.screenY) })
                .config[SemanticsActions.OnClick].action!!
            assertEquals(before, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
            val otherDoor = fixture.editor.doorEntries[1]
            fixture.editor.updateDoor(1, otherDoor.copy(distFromDoor = otherDoor.distFromDoor xor 1))
            val afterExternalEdit = Json.encodeToString(SmEditProject.serializer(), fixture.editor.project)
            staleAction.invoke() // Even a callback retained across an external edit may not apply its old snapshot.
            render(); assertCleared()
            assertEquals(afterExternalEdit, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
        }
    }

    @Test fun `door picker previews every cap on its exit edge without editing the room`() {
        val f = fixture(asm = false)
        val editor = f.editor
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        withScene(font = FontSize.LARGER, height = 400, content = {
            DoorStampPicker(editor, f.parser, onPick = {}, onConfigure = {})
        }) { scene, _ ->
            nodes(scene).filter { text(it).isNotEmpty() }.forEach { assertFits(it, text(it)) }
            for (cap in RomParser.DOOR_CAP_PLMS) {
                val edge = DoorEdge.entries.single { it.capFaces == cap.direction }
                val label = "${cap.color} door on the ${edge.label.lowercase()} edge"
                val image = nodes(scene).single { label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
                assertTrue(image.boundsInRoot.height > 0 && image.boundsInRoot.width > 0, label)
                click(image)
                assertEquals(DoorFrame(editor.currentRoomId, editor.currentPlmStateId(), edge, cap), editor.doorStamp)
            }
            editor.cancelDoorStamp()
            assertTrue(editor.undoStack.isEmpty())
            assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
        }
    }

    @Test fun `door wizard keeps a live draft and Apply stages Paint until the click`() {
        val f = fixture(asm = false)
        val editor = f.editor
        editor.currentLayoutEditingContext()
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        var closed = false
        withScene(height = 600, screenshot = "add-door", content = {
            DoorStampDialog(editor, f.parser, f.rooms) { closed = true }
        }) { scene, render ->
            fun choose(label: String) { click(nodes(scene).single { text(it) == label }); render() }
            fun applyDisabled() = clickable(nodes(scene).single { text(it) == "Apply" }).config.contains(SemanticsProperties.Disabled)
            assertTrue(applyDisabled())
            choose("Top")
            assertTrue(nodes(scene).any { text(it) == "4 × 3 tiles" })
            choose("Red")
            assertTrue(nodes(scene).any { "Red Down cap on the top edge" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() })
            choose("Right")
            val landing = f.rooms.single { it.getRoomIdAsInt() == 0x91F8 }
            val target = editor.effectiveDoorwayOpenings(0x91F8, 0, f.parser).first()
            fun selectDestination() {
                chooseRoom(scene, render, landing)
                click(tagged(scene, "door-destination-picker")); render()
                choose(doorDestinationLabel(target.direction, target.screenX, target.screenY))
                assertFalse(applyDisabled())
            }
            selectDestination()
            chooseRoom(scene, render, f.rooms.first { it.getRoomIdAsInt() != 0x91F8 })
            assertTrue(applyDisabled())
            selectDestination()
            choose("Apply")
            assertTrue(closed)
            val stamp = assertNotNull(editor.doorStamp)
            assertEquals(target, stamp.opening)
            assertEquals("Red Left", stamp.cap.name)
            assertEquals(EditorTool.PAINT, editor.activeTool)
            assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
            assertFalse(editor.dirty)
            assertTrue(editor.undoStack.isEmpty())
        }
    }

    private suspend fun bindWorkspace(fixture: Fixture): AsmWorkspaceState {
        val src = File(directory, "reference/src").apply { mkdirs() }
        val data = File(directory, "reference/data").apply { mkdirs() }
        val macros = "macro PLMPopEntry(ID,X,Y,Param)\n dw <ID>\n db <X>,<Y>\n dw <Param>\nendmacro\n"
        File(src, "main.asm").writeText("incsrc macros.asm\nincsrc bank_8F.asm\nincsrc bank_83.asm\n")
        File(src, "macros.asm").writeText(macros)
        File(src, PLM_SOURCE_FILE).writeText("; Native rooms\n")
        File(src, DOOR_SOURCE_FILE).writeText("; Native doors\n")
        val reference = AsmReferenceWorkspace(src.parentFile,
            AsmReferenceMetadata(AsmReferenceContract.REPOSITORY_URL, AsmReferenceContract.COMMIT,
                "test", "base.sfc", "ab".repeat(32), fixture.parser.getRomData().size, 0),
            AsmSourceParser().parse(src, data, emptyList()))
        val file = File(directory, "Doors.smedit").apply { writeText("{}") }
        val repository = AsmProjectWorkspaceRepository(emptyList(), emptyList())
        repository.initialize(file.path, reference)
        val workspace = AsmWorkspaceState(projectRepository = repository)
        workspace.bindProject(file.path, true)
        fixture.editor.initForProject(file, fixture.editor.project)
        fixture.editor.bindRoomSources(AsmPlmSourceCatalog("", macros, emptyMap(), fixture.parser, emptyMap()), workspace)
        fixture.editor.loadRoom(fixture.room.roomId, fixture.parser, fixture.room)
        return workspace
    }

    @Test fun `place first in ASM keeps the door list untouched until linking and undoes each stage`() = runBlocking<Unit> {
        val f = fixture(asm = true)
        val workspace = bindWorkspace(f)
        val editor = f.editor
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        val before = workspace.projectSourceText(PLM_SOURCE_FILE)
        val doors = workspace.projectSourceText(DOOR_SOURCE_FILE)
        val prior = editor.doorEntries.toList()
        withScene(height = 620, content = { DoorStampDialog(editor, f.parser, f.rooms) {} }) { scene, render ->
            click(nodes(scene).single { text(it) == "Green" }); render()
            click(nodes(scene).single { text(it) == "Place first" }); render()
        }
        val frame = assertNotNull(editor.doorStamp as? DoorFrame)
        val spot = (0 until editor.workingBlocksTall step 16).firstNotNullOf { y ->
            (0 until editor.workingBlocksWide step 16).firstNotNullOfOrNull { x ->
                frame.placement(editor, x, y)?.takeIf { it.conflict(editor.workingPlms) == null }
            }
        }
        assertTrue(editor.paintAt(spot.x, spot.y), editor.statusMessage)
        assertEquals(prior, editor.doorEntries)
        assertEquals(doors, workspace.projectSourceText(DOOR_SOURCE_FILE))
        val sealed = workspace.projectSourceText(PLM_SOURCE_FILE)
        assertNotEquals(before, sealed)
        assertEquals(frame, editor.unlinkedDoorAt(spot.x, spot.y))
        val target = editor.effectiveDoorwayOpenings(0x91F8, 0, f.parser).first()
        val stamp = editor.planDoorStamp(f.parser, frame.edge, frame.cap, target, "Landing Site")
        assertTrue(editor.placeDoorStamp(stamp, spot.x, spot.y, existingFrame = true), editor.statusMessage)
        assertEquals(prior.size + 1, editor.doorEntries.size)
        assertEquals(1, editor.workingPlms.count { it == spot.cap })
        assertNotEquals(doors, workspace.projectSourceText(DOOR_SOURCE_FILE))
        assertTrue(editor.undo(), editor.statusMessage)
        assertEquals(doors, workspace.projectSourceText(DOOR_SOURCE_FILE))
        assertEquals(sealed, workspace.projectSourceText(PLM_SOURCE_FILE))
        assertTrue(editor.undo(), editor.statusMessage)
        assertEquals(before, workspace.projectSourceText(PLM_SOURCE_FILE))
        assertTrue(editor.redo(), editor.statusMessage)
        assertTrue(editor.redo(), editor.statusMessage)
        assertEquals(prior.size + 1, editor.doorEntries.size)
    }

    @Test fun `placing a door in ASM adopts frame cap and route as one reversible edit`() = runBlocking<Unit> {
        val f = fixture(asm = true)
        val workspace = bindWorkspace(f)
        val editor = f.editor
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        val level = assertNotNull(editor.workingLevelData).copyOf()
        val objects = editor.workingPlms.toList()
        val doors = editor.doorEntries.toList()
        val source = listOf(PLM_SOURCE_FILE, DOOR_SOURCE_FILE).associateWith { workspace.projectSourceText(it) }
        val target = editor.effectiveDoorwayOpenings(0x91F8, 0, f.parser).first()
        val stamp = editor.planDoorStamp(f.parser, DoorEdge.RIGHT, RomParser.DOOR_CAP_PLMS.single { it.name == "Green Left" }, target, "Landing Site")
        val placement = (0 until editor.workingBlocksTall step 16).firstNotNullOf { y ->
            (0 until editor.workingBlocksWide step 16).firstNotNullOfOrNull { x ->
                stamp.placement(editor, x, y)?.takeIf { it.conflict(objects) == null }
            }
        }
        editor.armDoorStamp(stamp)
        assertTrue(editor.paintAt(placement.x, placement.y), editor.statusMessage)
        assertEquals(doors.size + 1, editor.doorEntries.size)
        assertTrue(placement.cap in editor.workingPlms)
        assertEquals(1, editor.undoStack.size)
        val room = editor.project.getOrCreateRoom(f.room.roomId)
        assertEquals(1, room.asmDoorSourceVersion)
        assertEquals(1, room.asmLayoutSourceVersion)
        assertEquals(1, room.asmPlmSourceVersion)
        assertTrue(room.states.all { it.plmChanges.isEmpty() })
        assertTrue(room.doorChanges.isEmpty())
        for ((file, text) in source) assertNotEquals(text, workspace.projectSourceText(file))
        assertTrue(editor.undo(), editor.statusMessage)
        for ((file, text) in source) assertEquals(text, workspace.projectSourceText(file))
        assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
        assertEquals(doors, editor.doorEntries)
        assertEquals(objects, editor.workingPlms)
        assertContentEquals(level, editor.workingLevelData)
        assertTrue(editor.redo(), editor.statusMessage)
        assertTrue(placement.cap in editor.workingPlms)
        for (edit in placement.edits) assertEquals(edit.newBlockWord, editor.readBlockWord(edit.blockX, edit.blockY))
    }

    @Test
    fun `browsing a room in ASM mode never adopts source increments its revision or changes build status`() = runBlocking {
        val fixture = fixture(asm = true)
        val workspace = bindWorkspace(fixture)
        val target = destinationChoices(fixture, fixture.editor.doorEntries.first().direction).first { it.second.isNotEmpty() }
        val before = Json.encodeToString(SmEditProject.serializer(), fixture.editor.project)
        val source = workspace.projectSourceText(DOOR_SOURCE_FILE)
        val roomSource = workspace.projectSourceText(PLM_SOURCE_FILE)
        val revision = workspace.sourceBufferRevision
        val buildRequired = workspace.sourceBuildRequired
        val dirty = fixture.editor.dirty
        withScene(content = { tilePanel(fixture) }) { scene, render ->
            chooseRoom(scene, render, target.first)
            assertTrue(nodes(scene).any { text(it) == "Cancel room choice" })
            assertEquals(before, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
            assertEquals(source, workspace.projectSourceText(DOOR_SOURCE_FILE))
            assertEquals(roomSource, workspace.projectSourceText(PLM_SOURCE_FILE))
            assertEquals(revision, workspace.sourceBufferRevision)
            assertEquals(buildRequired, workspace.sourceBuildRequired)
            assertEquals(dirty, fixture.editor.dirty)
            click(nodes(scene).single { text(it) == "Cancel room choice" }); render()
            assertEquals(before, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
            assertEquals(revision, workspace.sourceBufferRevision)
        }
    }

    @Test
    fun `an unlinked new room doorway only allocates and relinks its whole opening after selecting a destination door`() {
        val fixture = fixture(asm = false)
        val definition = fixture.editor.createNewRoom(NewRoomCreationRequest("Door Selection UI", false,
            area = 0, mapX = 2, mapY = 2, width = 1, height = 1, tileset = 0), fixture.parser)
        val workspace = fixture.editor.prepareWorkspaceParser(fixture.parser)
        val room = assertNotNull(workspace.readRoomHeader(definition.previewRoomId))
        fixture.editor.loadRoom(room.roomId, workspace, room)
        repeat(4) { fixture.editor.setTileProperties(15, it, 0x9, 127) }
        val target = fixture.rooms.firstNotNullOf { info ->
            fixture.editor.effectiveDoorwayOpenings(info.getRoomIdAsInt(), 0, workspace).firstOrNull()?.let { info to it }
        }
        val before = Json.encodeToString(SmEditProject.serializer(), fixture.editor.project)
        val level = assertNotNull(fixture.editor.workingLevelData).copyOf()
        withScene(content = {
            TilePropertiesPanel(15, 1, 0, 0x9, 127, editorState = fixture.editor, romParser = workspace,
                rooms = fixture.rooms, roomHeader = room, roomId = room.roomId, emulatorConnected = false,
                onMoveSamusHere = null, onDismiss = {})
        }) { scene, render ->
            assertTrue(tagged(scene, "door-destination-picker").config.contains(SemanticsProperties.Disabled))
            chooseRoom(scene, render, target.first)
            assertTrue(definition.doors.isEmpty())
            assertEquals(before, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
            assertContentEquals(level, fixture.editor.workingLevelData)
            click(tagged(scene, "door-destination-picker")); render()
            val opening = target.second
            click(nodes(scene).last { text(it) == doorDestinationLabel(opening.direction, opening.screenX, opening.screenY) }); render()
            assertEquals(opening.roomId, fixture.editor.doorEntries.single().destRoomPtr)
            assertEquals(opening.doorCapCode, fixture.editor.doorEntries.single().doorCapCode)
            assertEquals(1, definition.doors.size)
            repeat(4) { assertEquals(0, fixture.editor.readBts(15, it)) }
            assertFalse(nodes(scene).any { text(it) == "Cancel room choice" })
        }
    }

    @Test
    fun `door source link is inline and managed arrival creation is only under Advanced in ASM mode`() {
        for (asm in listOf(false, true)) {
            val fixture = fixture(asm)
            val before = Json.encodeToString(SmEditProject.serializer(), fixture.editor.project)
            val dirty = fixture.editor.dirty
            val actions = mutableListOf<String>()
            withScene(content = {
                tilePanel(fixture, onSource = { actions += "source:$it" },
                    onArrival = { index, create, _ -> actions += "arrival:$index:$create" })
            }) { scene, render ->
                val heading = nodes(scene).single { text(it) == "Door Connection" }
                val inlineLink = nodes(scene).singleOrNull {
                    text(it) == "ASM" && abs(it.boundsInRoot.center.y - heading.boundsInRoot.center.y) < 2
                }
                assertEquals(asm, inlineLink != null)
                assertTrue(nodes(scene).none { text(it) == "Door data ASM" })
                assertTrue(nodes(scene).none { text(it) == "Create managed arrival ASM…" })
                if (inlineLink != null) click(inlineLink)
                click(nodes(scene).single { text(it) == "▸ Advanced" }); render()
                val create = nodes(scene).singleOrNull { text(it) == "Create managed arrival ASM…" }
                assertEquals(asm, create != null)
                if (create != null) click(create)
                assertEquals(if (asm) listOf("source:0", "arrival:0:true") else emptyList(), actions)
                assertEquals(before, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
                assertEquals(dirty, fixture.editor.dirty, "Expanding and navigating must not edit the project")
            }
        }
    }

    @Test
    fun `Doors starts expanded in both modes and each newly selected room while ROM overview has no structural actions`() {
        for (asm in listOf(false, true)) {
            val fixture = fixture(asm)
            val selectedRoom = mutableStateOf(fixture.room.roomId)
            val before = Json.encodeToString(SmEditProject.serializer(), fixture.editor.project)
            withScene(content = {
                Column { RoomDoorsSection(selectedRoom.value, fixture.parser, fixture.editor, fixture.rooms, {}, {}) }
            }) { scene, render ->
                fun heading() = nodes(scene).single { text(it) == "Doors" }
                assertEquals(fixture.editor.doorEntries.size, nodes(scene).count { text(it).startsWith("Travels ") })
                assertEquals(asm, nodes(scene).any { text(it) == "Add connection" })
                assertEquals(asm, nodes(scene).any { text(it) == "Remove" })
                assertEquals(asm, nodes(scene).any { text(it) == "ASM" })
                click(heading()); render()
                assertTrue(nodes(scene).none { text(it).startsWith("Travels ") })
                click(heading()); render()
                assertEquals(fixture.editor.doorEntries.size, nodes(scene).count { text(it).startsWith("Travels ") })
                selectedRoom.value = 0x91F8
                fixture.editor.loadRoom(0x91F8, fixture.parser, assertNotNull(fixture.parser.readRoomHeader(0x91F8)))
                render()
                assertTrue(nodes(scene).any { text(it).startsWith("Travels ") }, "Selecting another room starts expanded")
                assertEquals(before, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
            }
        }
    }

    @Test
    fun `a room with zero doors shows its empty expandable Doors section`() {
        val fixture = fixture(asm = false)
        val definition = fixture.editor.createNewRoom(
            NewRoomCreationRequest("Empty Doors UI", false, area = 0, mapX = 2, mapY = 2,
                width = 1, height = 1, tileset = 0), fixture.parser)
        val workspace = fixture.editor.prepareWorkspaceParser(fixture.parser)
        fixture.editor.loadRoom(definition.previewRoomId, workspace,
            assertNotNull(workspace.readRoomHeader(definition.previewRoomId)))
        val before = Json.encodeToString(SmEditProject.serializer(), fixture.editor.project)
        withScene(content = {
            Column { RoomDoorsSection(definition.previewRoomId, workspace, fixture.editor, fixture.rooms, null, null) }
        }) { scene, render ->
            assertTrue(nodes(scene).any { text(it) == "Doors" })
            assertTrue(nodes(scene).any { text(it) == "No door connections." })
            click(nodes(scene).single { text(it) == "Doors" }); render()
            assertTrue(nodes(scene).none { text(it) == "No door connections." })
            assertEquals(before, Json.encodeToString(SmEditProject.serializer(), fixture.editor.project))
        }
    }

    @Test
    fun `room overview orders FX Doors Screen Scrolls Data Ownership then Space Usage`() {
        val fixture = fixture(asm = true)
        val runtime = buildRoomRuntimeSnapshot(fixture.room, fixture.parser, fixture.editor, AsmWorkspaceState())
        withScene(height = 4000, content = {
            RoomPropertiesPanel(fixture.room, fixture.parser, fixture.editor, runtimeSnapshot = runtime)
        }) { scene, _ ->
            val headings = listOf("FX Data", "Doors", "Screen Scrolls", "Data Ownership", "Space Usage").map { label ->
                nodes(scene).first { text(it) == label }
            }
            headings.zipWithNext().forEach { (first, second) ->
                assertTrue(first.boundsInRoot.bottom < second.boundsInRoot.top,
                    "${text(first)} must precede ${text(second)}")
            }
            assertTrue(nodes(scene).any { text(it).startsWith("Travels ") })
        }
    }

    @Test
    fun `visual-only room info omits ASM ownership navigation and redundant summary rows`() {
        val fixture = fixture(asm = false)
        val runtime = buildRoomRuntimeSnapshot(fixture.room, fixture.parser, fixture.editor, AsmWorkspaceState())
        withScene(height = 4000, content = {
            RoomPropertiesPanel(fixture.room, fixture.parser, fixture.editor, runtimeSnapshot = runtime)
        }) { scene, _ ->
            val labels = nodes(scene).map(::text)
            assertTrue("Data Ownership" !in labels)
            assertTrue("Header" !in labels)
            assertTrue("State fields" !in labels)
            assertTrue("Room Header" in labels, "The actual editable header section remains")
            assertTrue("Space Usage" in labels)
        }
    }

    @Test
    fun `a new left exit keeps the right exit and offers the exact return in a new room`() {
        val fixture = fixture(asm = false)
        val editor = fixture.editor
        val definition = editor.createNewRoom(NewRoomCreationRequest("Doorway test", false,
            area = 0, mapX = 2, mapY = 2, width = 2, height = 2, tileset = 0), fixture.parser)
        var workspace = editor.prepareWorkspaceParser(fixture.parser)
        val rooms = workspace.roomCatalog.rooms
        val targetId = definition.previewRoomId
        val sourceId = 0x99BD
        val target = assertNotNull(workspace.readRoomHeader(targetId))
        val source = assertNotNull(workspace.readRoomHeader(sourceId))
        editor.loadRoom(targetId, workspace, target)
        editor.setTileProperties(31, 25, 9, 0)
        editor.applyBulkEdits("Complete doorway", editor.standardDoorwayEdits(31, 25))
        val opening = editor.effectiveDoorwayOpenings(targetId, 1, workspace).single()
        assertEquals(4, opening.tileCount)

        editor.loadRoom(sourceId, workspace, source)
        val original = editor.doorEntries.toList()
        assertEquals(0, original.first().direction and 3)
        editor.setTileProperties(0, 9, 9, 0)
        withScene(font = FontSize.LARGER, content = {
            TilePropertiesPanel(0, 9, 696, 9, 0, editorState = editor, romParser = workspace,
                rooms = rooms, roomHeader = source, roomId = sourceId, emulatorConnected = false,
                onMoveSamusHere = null, onDismiss = {})
        }) { scene, render ->
            assertTrue(nodes(scene).any { text(it) == "Travel Left · arrive at right edge" })
            click(nodes(scene).single { text(it) == "Complete 4-block doorway" })
            render()
            assertEquals("Right", editor.suggestedDoorCapPlacement(0, 9)?.direction)
            chooseRoom(scene, render, rooms.single { it.getRoomIdAsInt() == targetId })
            assertEquals(original, editor.doorEntries)
            click(tagged(scene, "door-destination-picker"))
            render()
            click(nodes(scene).last { text(it) == doorDestinationLabel(1, 1, 1) })
            render()
        }
        assertEquals(original.size + 1, editor.doorEntries.size)
        assertEquals(original, editor.doorEntries.dropLast(1))
        assertEquals(opening.doorCapCode, editor.doorEntries.last().doorCapCode)
        assertTrue(editor.undo())
        assertEquals(original, editor.doorEntries)
        for (y in 6..9) assertEquals(0, editor.readBts(0, y))
        assertTrue(editor.redo())
        for (y in 6..9) assertEquals(original.size, editor.readBts(0, y))
        editor.updateDoor(original.size, editor.doorEntries.last().copy(distFromDoor = 28))
        editor.loadRoom(targetId, workspace, target)
        assertTrue(editor.incomingDoorConditionOptions(targetId, workspace).isEmpty())
        withScene(content = {
            TilePropertiesPanel(31, 25, 255, 9, 0, editorState = editor, romParser = workspace,
                rooms = rooms, roomHeader = target, roomId = targetId, emulatorConnected = false,
                onMoveSamusHere = null, onWorkspaceChanged = { workspace = editor.prepareWorkspaceParser() }, onDismiss = {})
        }) { scene, render ->
            click(nodes(scene).single { text(it).startsWith("Add return to Green Pirates Shaft") })
            render()
        }
        assertFalse(doorDiagnosticsForRoom(sourceId, workspace, editor, rooms).getValue(original.size).needsAttention)
        assertFalse(doorDiagnosticsForRoom(targetId, workspace, editor, rooms).getValue(0).needsAttention)

        val saved = SmEditProjectFormat.decode(SmEditProjectFormat.encode(editor.project.copy(romPath = "fixture.sfc")))
        val result = SmeditBuildService().build(fixture.parser.copyRomData(), SmeditBuildRequest(), saved)
        val built = RomParser(result.romBytes)
        val header = assertNotNull(built.readRoomHeader(sourceId))
        assertNotEquals(source.doorOut, header.doorOut)
        val exits = built.parseDoorList(header.doorOut)
        assertEquals(original, exits.dropLast(1))
        val exit = exits.last()
        assertEquals(1, exit.direction and 3)
        assertEquals(28, exit.distFromDoor)
        assertEquals(opening.doorCapCode, exit.doorCapCode)
        val destination = assertNotNull(built.readRoomHeader(exit.destRoomPtr))
        val reverse = built.parseDoorList(destination.doorOut).single()
        assertEquals(sourceId, reverse.destRoomPtr)
        assertEquals(0, reverse.direction and 3)
        assertEquals(0x0601, reverse.doorCapCode)
        val level = built.decompressLZ2(header.levelDataPtr)
        val grid = assertNotNull(com.supermetroid.editor.procgen.LevelGrid.parse(level, header.width * 16, header.height * 16))
        for (y in 6..9) assertEquals(original.size, grid.bts(0, y))
        for (y in 70..73) assertEquals(0, grid.bts(15, y))
    }

    private data class Fixture(val parser: RomParser, val editor: EditorState, val room: Room, val rooms: List<RoomInfo>)

    private fun fixture(asm: Boolean): Fixture {
        val parser = TestRomHelper.requireRomParser()
        val room = assertNotNull(parser.readRoomHeader(0x9879))
        val editor = EditorState().apply {
            testMode = true
            project.asmWorkspace.enabled = asm
            project.asmWorkspace.buildMode = if (asm) ProjectRomBuildMode.ASM_SOURCE else ProjectRomBuildMode.PATCHED_ROM
            loadRoom(room.roomId, parser, room)
        }
        assertTrue(editor.doorEntries.size >= 2)
        return Fixture(parser, editor, room, parser.roomCatalog.rooms)
    }

    private fun destinationChoices(fixture: Fixture, direction: Int) = fixture.rooms
        .filter { it.getRoomIdAsInt() != fixture.room.roomId && it.getRoomIdAsInt() != fixture.editor.doorEntries.first().destRoomPtr }
        .map { it to fixture.editor.effectiveDoorwayOpenings(it.getRoomIdAsInt(), direction, fixture.parser) }

    private fun searchRooms(scene: ComposeScene, query: String) {
        val search = nodes(scene).single { it.config.contains(SemanticsProperties.EditableText) }
        assertTrue(search.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(query)))
    }

    private fun chooseRoom(scene: ComposeScene, render: () -> Unit, room: RoomInfo) {
        click(tagged(scene, "door-room-picker")); render()
        searchRooms(scene, room.name); render()
        click(nodes(scene).last { text(it) == room.name }); render()
    }

    @Composable
    private fun tilePanel(fixture: Fixture, rooms: List<RoomInfo> = fixture.rooms, initialBts: Int = 0, initialBlockType: Int = 0x9,
        onSource: ((Int) -> Unit)? = null, onArrival: ((Int, Boolean, Int?) -> Unit)? = null) {
        TilePropertiesPanel(0, 0, 0, initialBlockType, initialBts, editorState = fixture.editor, romParser = fixture.parser,
            rooms = rooms, roomHeader = fixture.room, roomId = fixture.room.roomId, emulatorConnected = false,
            onMoveSamusHere = null, onNavigateToDoorSource = onSource, onNavigateToDoorArrival = onArrival, onDismiss = {})
    }

    private fun withScene(font: FontSize = FontSize.MEDIUM, height: Int = 1000, screenshot: String? = null,
        content: @Composable () -> Unit, check: (ComposeScene, () -> Unit) -> Unit) {
        val scene = ComposeScene()
        val surface = Surface.makeRasterN32Premul(600, height)
        try {
            scene.constraints = Constraints.fixed(600, height)
            val settings = EditorThemeState().apply { fontSize.value = font }
            scene.setContent {
                CompositionLocalProvider(LocalEditorTheme provides settings) {
                    MaterialTheme(typography = font.materialTypography()) {
                        Box(Modifier.fillMaxSize()) { content() }
                    }
                }
            }
            var time = System.nanoTime()
            val render = { repeat(8) { time += 16_666_667; scene.render(surface.canvas, time) }; Unit }
            render()
            check(scene, render)
            if (screenshot != null) {
                val file = File("build/test-output/$screenshot.png").apply { parentFile.mkdirs() }
                surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { file.writeBytes(it.bytes) } }
            }
        } finally { scene.close(); surface.close() }
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)
    private fun nodes(scene: ComposeScene) = scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun text(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text }
    private fun tagged(scene: ComposeScene, tag: String) = nodes(scene).single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun clickable(node: SemanticsNode): SemanticsNode =
        if (node.config.contains(SemanticsActions.OnClick)) node else clickable(assertNotNull(node.parent, "Missing action for ${text(node)}"))
    private fun click(node: SemanticsNode) { assertTrue(clickable(node).config[SemanticsActions.OnClick].action!!.invoke()) }
    private fun layout(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results))
        return results.single()
    }
    private fun assertFits(node: SemanticsNode, message: String) {
        val result = layout(node)
        assertFalse(result.hasVisualOverflow, "$message: text layout overflow")
        assertTrue(node.boundsInRoot.height >= result.size.height - 1, "$message: clipped by its parent")
    }
}
