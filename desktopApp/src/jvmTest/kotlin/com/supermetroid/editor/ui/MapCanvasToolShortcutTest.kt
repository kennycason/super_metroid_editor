package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.readEditableLibraryBackground
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class MapCanvasToolShortcutTest {
    @Test fun `mapping station stamps the cabinet and slopes in one reversible operation`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val station = RomParser.STATION_PLMS.single { it.plmId == 0xB6D3 }
        editor.loadRoom(0x91F8, parser, assertNotNull(parser.readRoomHeader(0x91F8)))
        editor.placeStation(station, 5, 10)
        assertTrue(editor.statusMessage.contains("tileset"))
        editor.loadRoom(0x9994, parser, assertNotNull(parser.readRoomHeader(0x9994)))
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        val before = assertNotNull(editor.workingLevelData).copyOf()
        val entries = editor.workingPlms.toList()
        editor.placeStation(station, 5, 10)
        val entry = assertNotNull(editor.workingPlms.singleOrNull { it.id == station.plmId && it.x == 5 && it.y == 10 }, editor.statusMessage)
        assertTrue(entry in editor.plmsForTileInspection(4, 11))
        assertEquals(0x1507, editor.readBlockWord(4, 9))
        assertEquals(0x1107, editor.readBlockWord(5, 9))
        assertEquals(1, editor.readBts(4, 9))
        assertEquals(0x41, editor.readBts(5, 9))
        assertEquals(0x850B, editor.readBlockWord(5, 10))
        assertEquals(0x850D, editor.readBlockWord(5, 12))
        assertTrue(editor.undo())
        assertTrue(before.contentEquals(editor.workingLevelData))
        assertEquals(entries, editor.workingPlms)
    }

    @Test fun `toolbar places a gate and opens scroll configuration only after dragging`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(980, 780), content = {
            MaterialTheme { MapCanvas(room, parser, editor, showItemsInRoomToolbar = false) }
        }) { scene, render ->
            fun viewport() = scene.nodes().singleOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "room-editor-viewport" }
            fun label(s: String) = scene.nodes().lastOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == s }
            }
            suspend fun click(s: String) {
                val node = requireNotNull(scene.described(s) ?: label(s)) { "Missing $s" }
                val button = generateSequence(node) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
                assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            awaitComposeValue(render, "Room canvas") { viewport() }
            assertTrue(requireNotNull(scene.described("Room zoom")).config[SemanticsActions.SetProgress].action!!.invoke(1f))
            render()
            fun at(x: Int, y: Int) = requireNotNull(viewport()).boundsInRoot.topLeft + Offset(16f * x + 8, 16f * y + 8)
            click("Gate ▾")
            assertNotNull(label("Red (right)"))
            assertNull(label("Gate: Blue (left)"))
            click("Blue (left)")
            scene.sendPointerEvent(PointerEventType.Press, at(12, 5), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, at(12, 5), button = PointerButton.Primary)
            render()
            assertEquals(2, editor.workingPlms.count { RomParser.isGatePlm(it.id) && it.x == 12 }, editor.statusMessage)
            val entries = editor.workingPlms.toList()
            click("Scroll")
            scene.sendPointerEvent(PointerEventType.Move, at(4, 4))
            render()
            scene.sendPointerEvent(PointerEventType.Press, at(4, 4), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, at(7, 5), buttons = PointerButtons(isPrimaryPressed = true))
            render()
            assertNull(label("Scroll Trigger"))
            scene.sendPointerEvent(PointerEventType.Release, at(7, 5), button = PointerButton.Primary)
            render()
            assertEquals(entries, editor.workingPlms)
            awaitComposeValue(render, "Waiting for the scroll zone wizard · ${editor.statusMessage}") { scene.described("Scroll screen 1, 1") }
            click("Scroll screen 1, 1")
            click("Apply")
            assertEquals(listOf(5, 6, 7), editor.workingPlms.filter { it.id == 0xB63B && it.y == 4 }.map { it.x }, editor.statusMessage)
            assertTrue(editor.undo())
            assertEquals(entries, editor.workingPlms)
            render()
            click("Switch ▾")
            click("Collision switch")
            click("Choose location")
            scene.sendPointerEvent(PointerEventType.Move, at(7, 7))
            render()
            scene.sendPointerEvent(PointerEventType.Press, at(7, 7), button = PointerButton.Secondary)
            scene.sendPointerEvent(PointerEventType.Release, at(7, 7), button = PointerButton.Secondary)
            render()
            assertEquals(entries, editor.workingPlms)
            assertTrue(editor.project.customGfx.varGfx.isEmpty())
            assertNull(editor.project.customGfx.creGfx)
            click("Switch ▾")
            click("Pressure switch")
            assertNotNull(label("Configure switch"))
            assertNotNull(label("Pressed tile"))
            click("Choose location")
            assertNull(label("Configure switch"))
            assertEquals(entries, editor.workingPlms)
            // A blocked first click must leave the preview armed and the gate intact.
            scene.sendPointerEvent(PointerEventType.Move, at(12, 7))
            scene.sendPointerEvent(PointerEventType.Press, at(12, 7), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, at(12, 7), button = PointerButton.Primary)
            render()
            assertEquals(entries, editor.workingPlms)
            scene.sendPointerEvent(PointerEventType.Move, at(6, 7))
            render()
            scene.sendPointerEvent(PointerEventType.Press, at(6, 7), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, at(6, 7), button = PointerButton.Primary)
            render()
            val plate = editor.workingPlms.single { ShotSwitch.isSwitch(it.id) && it.x == 6 && it.y == 7 }
            assertEquals(ShotSwitch.Trigger.PRESSURE, ShotSwitch.trigger(plate.id))
            assertTrue(ShotSwitch.pointsTo(plate, entries.single { it.id == 0xC82A && it.x == 12 }))
            assertTrue(plate.switchOptions.halfHeight)
            assertNotNull(plate.switchOptions.pressedArt)
            assertTrue(ShotSwitch.art(plate.id) != ShotSwitch.DEFAULT_ART)
            click("Switch ▾")
            click("Shot switch")
            click("Choose location")
            scene.sendPointerEvent(PointerEventType.Press, at(8, 7), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, at(8, 7), button = PointerButton.Primary)
            render()
            val shot = editor.workingPlms.single { ShotSwitch.isSwitch(it.id) && it.x == 8 && it.y == 7 }
            assertEquals(ShotSwitch.Trigger.SHOT, ShotSwitch.trigger(shot.id))
            assertEquals(plate.param, shot.param)
            click("Pixels")
            scene.sendPointerEvent(PointerEventType.Press, at(6, 6), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, at(6, 6), button = PointerButton.Primary)
            render()
            click("Close tile pixel editor")
        }
    }

    @Test fun `station icons include artwork across their full height`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val common = assertNotNull(toolbarTileset(editor, parser, 0))
        val map = assertNotNull(toolbarTileset(editor, parser, 0x15))
        val expectedSizes = mapOf(
            0xB76F to IntSize(32, 96),
            0xB6DF to IntSize(48, 48),
            0xB6EB to IntSize(48, 48),
            0xB6D3 to IntSize(64, 64),
            0xB70B to IntSize(64, 32),
            RomParser.BEAM_REFILL_STATION.plmId to IntSize(48, 48),
        )
        val stations = RomParser.STATION_PLMS + RomParser.BEAM_REFILL_STATION
        for (station in stations) {
            val image = assertNotNull(stationToolbarImage(editor, station.plmId, common, map), station.name)
            assertEquals(expectedSizes.getValue(station.plmId), IntSize(image.width, image.height), station.name)
            val pixels = image.toPixelMap()
            for (row in 0 until image.height step 16) {
                assertTrue((row until row + 16).any { y -> (0 until image.width).any { x -> pixels[x, y].alpha > 0f } },
                    "${station.name} is missing artwork in the row starting at $row")
            }
        }
    }

    @Test fun `room toolbar drops pickups and stations and edits the same pickup in tile metadata`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        val showItems = mutableStateOf(true)
        val editor = EditorState().apply {
            testMode = true
            project.patches += PatchRepository.loadBundledPatches().single { it.id == LongBeamPatch.PATCH_ID }.apply {
                enabled = true
                configData = mutableMapOf(LongBeamPatch.Slot.LONG.enabledKey to 1)
            }
        }
        withHeadlessComposeScene(Constraints.fixed(1200, 800), content = {
            MaterialTheme { MapCanvas(room, parser, editor, showItemsInRoomToolbar = showItems.value) }
        }) { scene, render ->
            fun viewport() = scene.nodes().singleOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "room-editor-viewport" }
            awaitComposeValue(render, "Waiting for the room canvas") { viewport() }
            assertTrue(scene.described("Place Long Beam (Visible)") != null)
            assertTrue(scene.described("Place Gravity Suit (Visible)") != null)
            assertTrue(scene.described("Place Save Point") != null)
            val toolbar = scene.nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() }.toList()
            val pickups = toolbar.filter { it.startsWith("Place ") && it.endsWith(" (Visible)") }
            assertEquals(listOf("Energy Tank", "Reserve Tank", "Missile", "Super Missile", "Power Bomb",
                "Charge Beam", "Ice Beam", "Wave Beam", "Spazer", "Plasma Beam", "Grapple Beam",
                "Morph Ball", "Bomb", "Spring Ball", "Varia Suit", "Gravity Suit", "Hi-Jump Boots", "Speed Booster",
                "Space Jump", "Screw Attack", "X-Ray Scope", "Long Beam").map { "Place $it (Visible)" }, pickups)
            assertTrue(toolbar.indexOf("Place enemies (N)") in 0 until toolbar.indexOf("Place door"))
            assertTrue(toolbar.indexOf("Place door") in 0 until toolbar.indexOf("Place Save Point"))
            val formBounds = assertNotNull(scene.described("Item placement form: Visible")).boundsInRoot
            val firstPickup = assertNotNull(scene.described("Place Energy Tank (Visible)")).boundsInRoot
            assertEquals(formBounds.top, firstPickup.top)
            assertTrue(formBounds.right < firstPickup.left)
            val zoom = requireNotNull(scene.described("Room zoom"))
            assertTrue(zoom.config[SemanticsActions.SetProgress].action!!.invoke(1f))
            render()
            fun tile(x: Int, y: Int) = requireNotNull(viewport()).boundsInRoot.topLeft + Offset(x * 16f + 8f, y * 16f + 8f)
            suspend fun click(node: SemanticsNode?) {
                val action = generateSequence(requireNotNull(node)) { it.parent }
                    .first { it.config.contains(SemanticsActions.OnClick) }
                assertTrue(action.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            click(scene.described("Item placement form: Visible"))
            val start = requireNotNull(scene.described("Place Missile (Hidden)")).boundsInRoot.center
            val target = tile(8, 8)
            val before = editor.workingPlms.toList()
            scene.sendPointerEvent(PointerEventType.Move, start)
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, target)
            render()
            assertEquals(before, editor.workingPlms)
            scene.sendPointerEvent(PointerEventType.Release, target, button = PointerButton.Primary)
            render()
            val missile = editor.workingPlms.single { it.id == 0xEF83 && it.x == 8 && it.y == 8 }
            scene.rightClick(target)
            render()
            click(scene.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { text -> text.text == "Chozo" } })
            assertTrue(missile.copy(id = 0xEF2F) in editor.workingPlms, editor.statusMessage)
            assertTrue(editor.undo())
            render()
            assertTrue(missile in editor.workingPlms)
            click(scene.described("Close tile properties"))

            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            click(scene.described("Place Energy Refill"))
            scene.sendPointerEvent(PointerEventType.Press, tile(4, 6), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, tile(4, 6), button = PointerButton.Primary)
            render()
            assertTrue(editor.workingPlms.any { it.id == 0xB6DF && it.x == 4 && it.y == 6 }, editor.statusMessage)
            assertEquals(0xC4, editor.readBlockWord(4, 6) and 0x3FF)

            click(scene.described("Item placement form: Hidden"))
            assertTrue(scene.described("Place Missile (Chozo)") != null)
            click(scene.described("Item placement form: Chozo"))
            assertTrue(scene.described("Place Missile (Visible)") != null)
            showItems.value = false
            render()
            assertNull(scene.described("Place Missile (Visible)"))
            assertNull(scene.described("Place Energy Refill"))
            assertTrue(scene.described("Place door") != null)
            assertTrue(scene.described("Place enemies (N)") != null)
        }
    }

    @Test fun `state toolbar previews by identity and creates branches with the shared condition dialog`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = parser.roomCatalog.rooms.single { it.getRoomIdAsInt() == 0x9E9F }
        val editor = EditorState().apply { testMode = true }
        withHeadlessComposeScene(Constraints(maxWidth = 1200, maxHeight = 800), content = {
            MaterialTheme { MapCanvas(room, parser, editor) }
        }) { scene, render ->
            fun text(label: String) = scene.nodes().firstOrNull {
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { text -> text.text == label }
            }
            fun button(label: String) = generateSequence(requireNotNull(text(label)) { "Missing $label" }) { it.parent }
                .first { it.config.contains(SemanticsActions.OnClick) }
            suspend fun click(label: String) {
                assertTrue(button(label).config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            suspend fun eventId(id: String) {
                val input = requireNotNull(scene.described("Event ID"))
                assertTrue(input.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(id)))
                render()
            }
            awaitComposeValue(render, "Waiting for the state toolbar") { text("State: Default") }
            val edits = editor.project.rooms.getValue(editor.project.roomKey(room.getRoomIdAsInt()))
            val awake = edits.states.first()
            val default = edits.states.last()
            click("State: Default")
            assertTrue(text("Use another state’s layout…") != null)
            click("Zebes is awake")
            assertEquals(awake.id, editor.currentStateId)
            assertEquals(listOf(awake, default), edits.states)

            click("State: Zebes is awake")
            click("Duplicate state…")
            assertTrue(button("Add state").config.contains(SemanticsProperties.Disabled))
            assertTrue(text("Global flag checked when this room loads.") != null)
            click("Where is this set?")
            assertTrue(scene.nodes().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty()
                .any { it.text.contains("Pit Room") } })
            eventId("\$40")
            assertTrue(text("This ID reads outside the vanilla event table (\$00–\$3F).") != null)
            eventId("\$15")
            click("Add state")
            val duplicate = edits.states[1]
            assertEquals(duplicate.id, editor.currentStateId)
            assertEquals(0x15, duplicate.condition.argument)
            assertEquals(awake.resources, duplicate.resources)
            assertEquals(default.id, edits.states.last().id)

            click("State: Event \$15 set")
            click("Add state…")
            eventId("\$16")
            click("Add state")
            assertEquals(0x16, edits.states[2].condition.argument)
            assertEquals(edits.states[2].id, editor.currentStateId)
            assertEquals(default.id, edits.states.last().id)
        }
    }

    @Test fun `optional return setup targets the exact source and requires a second confirmation`() = runBlocking<Unit> {
        val base = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val newRoom = editor.createNewRoom(NewRoomCreationRequest("Return test", false, area = 0, mapX = 2, mapY = 2,
            width = 1, height = 1, tileset = 0), base)
        val parser = editor.prepareWorkspaceParser(base)
        val id = newRoom.previewRoomId
        editor.loadRoom(id, parser, requireNotNull(parser.readRoomHeader(id)))
        editor.currentLayoutEditingContext()
        val cap = com.supermetroid.editor.rom.RomParser.DOOR_CAP_PLMS.single { it.name == "Green Right" }
        editor.armDoorStamp(DoorFrame(id, editor.currentPlmStateId(), DoorEdge.LEFT, cap))
        assertTrue(editor.paintAt(8, 8), editor.statusMessage)
        val source = parser.roomCatalog.rooms.single { it.getRoomIdAsInt() == 0x92B3 }
        val destination = parser.roomCatalog.rooms.single { it.getRoomIdAsInt() == id }
        val room = mutableStateOf(source)
        withHeadlessComposeScene(Constraints(maxWidth = 1500, maxHeight = 720), content = {
            MaterialTheme { MapCanvas(room.value, parser, editor, listOf(source, destination), onRoomSelected = { room.value = it }) }
        }) { scene, render ->
            awaitComposeValue(render, "Expected source room") { scene.described(source.name) }
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            fun text(label: String) = scene.nodes().lastOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
            }
            suspend fun click(label: String) {
                val node = requireNotNull(text(label)) { "$label missing · ${editor.statusMessage}" }
                val button = generateSequence(node) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
                assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            val blue = com.supermetroid.editor.rom.RomParser.DOOR_CAP_PLMS.single { it.name == "Blue Left" }
            editor.armDoorStamp(DoorFrame(editor.currentRoomId, editor.currentPlmStateId(), DoorEdge.RIGHT, blue))
            render()
            val image = requireNotNull(scene.described(source.name))
            val at = image.positionInRoot + Offset(image.size.width * 18.5f / editor.workingBlocksWide, 32f)
            scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary,
                nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            render()
            click("Choose room…")
            click(destination.name)
            click("Choose destination door…")
            click(doorDestinationLabel(0, 0, 0))
            click("Set up the return link in ${destination.name} next")
            click("Link door")
            assertEquals(destination, room.value)
            assertTrue(newRoom.doors.isEmpty())
            assertEquals(id, editor.effectiveDoorsForRoom(source.getRoomIdAsInt(), parser).last().destRoomPtr)
            assertTrue(text(source.name) != null && text(doorDestinationLabel(1, 1, 0)) != null, editor.statusMessage)
            click("Link return door")
            val back = editor.doorEntries.single()
            assertEquals(source.getRoomIdAsInt(), back.destRoomPtr)
            assertEquals(1, back.screenX)
            assertEquals(0x061E, back.doorCapCode)
            assertTrue(editor.undo())
            assertEquals(cap, editor.unlinkedDoorAt(1, 6)?.cap)
            assertEquals(id, editor.effectiveDoorsForRoom(source.getRoomIdAsInt(), parser).last().destRoomPtr)
        }
    }

    @Test fun `Ctrl click carries zoom and reveals the far corner door of Landing Site`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val tube = parser.roomCatalog.rooms.single { it.getRoomIdAsInt() == 0x95D4 }
        val destination = parser.roomCatalog.rooms.single { it.getRoomIdAsInt() == 0x91F8 }
        val room = mutableStateOf(tube)
        withHeadlessComposeScene(Constraints(maxWidth = 960, maxHeight = 540), content = {
            MaterialTheme { MapCanvas(room.value, parser, editor, parser.roomCatalog.rooms, onRoomSelected = { room.value = it }) }
        }) { scene, render ->
            val source = awaitComposeValue(render, "Expected Crateria Tube") { scene.described(tube.name) }
            val zoom = requireNotNull(scene.described("Room zoom"))
            assertTrue(zoom.config[SemanticsActions.SetProgress].action!!.invoke(3f))
            render()
            val screenWidth = source.size.width
            assertEquals(editor.doorEntries.first(), editor.doorForNavigation(0, 6))
            assertEquals(editor.doorEntries.first(), editor.doorForNavigation(1, 9))
            assertNull(editor.doorForNavigation(2, 7))
            val at = source.positionInRoot + Offset(screenWidth / 32f, screenWidth * 7.5f / 16f)
            assertTrue(source.boundsInRoot.contains(at))
            scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary,
                nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, InputEvent.CTRL_DOWN_MASK,
                    0, 0, 1, false, MouseEvent.BUTTON1))
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            render()
            assertEquals(destination, room.value)
            val image = requireNotNull(scene.described(destination.name))
            assertEquals(screenWidth * 9, image.size.width)
            assertTrue(image.positionInRoot.x < 0 && image.positionInRoot.y < 0)
            val cap = image.positionInRoot + Offset((8 + 14.5f / 16) * screenWidth, (4 + 6.5f / 16) * screenWidth)
            assertTrue(image.boundsInRoot.contains(cap), "Expected $cap in ${image.boundsInRoot}")
            assertTrue(editor.undoStack.isEmpty())
        }
    }

    @Test fun `canvas side buttons separate edit history room history and tool cycling`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = parser.roomCatalog.rooms.single { it.getRoomIdAsInt() == 0x95D4 }
        val history = mutableListOf<Boolean>()
        withHeadlessComposeScene(Constraints(maxWidth = 960, maxHeight = 540), content = {
            MaterialTheme { MapCanvas(room, parser, editor, onRoomHistory = { history += it }) }
        }) { scene, render ->
            val at = awaitComposeValue(render, "Expected room") { scene.described(room.name) }.boundsInRoot.center
            suspend fun press(button: PointerButton, shift: Boolean = false, alt: Boolean = false) {
                scene.sendPointerEvent(PointerEventType.Press, at, button = button,
                    keyboardModifiers = PointerKeyboardModifiers(isShiftPressed = shift, isAltPressed = alt))
                scene.sendPointerEvent(PointerEventType.Release, at, button = button)
                render()
            }
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            val before = editor.readBts(1, 1)
            val after = before xor 1
            editor.setTileProperties(1, 1, editor.readBlockWord(1, 1) ushr 12, after)
            assertEquals(1, editor.undoStack.size)
            press(PointerButton.Back)
            assertEquals(before, editor.readBts(1, 1))
            press(PointerButton.Forward)
            assertEquals(after, editor.readBts(1, 1))
            val original = editor.doorEntries.first()
            val edited = original.copy(distFromDoor = original.distFromDoor xor 1)
            editor.updateDoor(0, edited)
            press(PointerButton.Back)
            assertEquals(original, editor.doorEntries.first())
            assertTrue(editor.project.getOrCreateRoom(editor.currentRoomId).doorChanges.isEmpty())
            press(PointerButton.Forward)
            assertEquals(edited, editor.doorEntries.first())
            press(PointerButton.Back, shift = true)
            press(PointerButton.Forward, shift = true)
            assertEquals(listOf(false, true), history)
            press(PointerButton.Forward, alt = true)
            assertEquals(EditorTool.PAINT, editor.activeTool)
            assertTrue(scene.nodes().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Paint" } })
            press(PointerButton.Back, alt = true)
            assertEquals(EditorTool.SELECT, editor.activeTool)
            assertEquals(after, editor.readBts(1, 1))
        }
    }

    @Test fun `both door dialogs can move before committing and Shift can skip the link popup`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints(maxWidth = 1500, maxHeight = 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Waiting for room") { scene.described(room.name) }
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            val frame = DoorFrame(editor.currentRoomId, editor.currentPlmStateId(), DoorEdge.RIGHT,
                com.supermetroid.editor.rom.RomParser.DOOR_CAP_PLMS.single { it.name == "Red Left" })
            val doors = editor.doorEntries.toList()
            // The link dialog and the toolbar behind it both have a Cancel button.
            fun text(label: String) = scene.nodes().lastOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
            }
            suspend fun click(label: String) {
                val button = generateSequence(requireNotNull(text(label)) { "$label missing · ${editor.statusMessage}" }) { it.parent }
                    .first { it.config.contains(SemanticsActions.OnClick) }
                assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            suspend fun moveDialog(title: String, destination: Offset) {
                val start = requireNotNull(text(title)).boundsInRoot.center
                scene.sendPointerEvent(PointerEventType.Move, start)
                scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Move, (start + destination) / 2f); render()
                scene.sendPointerEvent(PointerEventType.Move, destination); render()
                scene.sendPointerEvent(PointerEventType.Release, destination, button = PointerButton.Primary); render()
                val moved = requireNotNull(text(title)).boundsInRoot.center
                assertTrue(if (destination.x < start.x) moved.x < start.x - 300 && moved.y < start.y
                    else moved.x > start.x + 300 && moved.y > start.y)
                val grip = requireNotNull(scene.described("Drag to move")).positionInRoot
                assertTrue(grip.x >= 0 && grip.y >= 0)
                assertTrue(editor.undoStack.isEmpty())
            }
            suspend fun clickAt(at: Offset) {
                scene.sendPointerEvent(PointerEventType.Move, at)
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
                render()
            }
            suspend fun place(shift: Boolean = false) {
                render()
                val canvas = requireNotNull(scene.described(room.name))
                val placing = editor.doorStamp != null
                val at = canvas.positionInRoot + Offset(canvas.size.width * (if (placing) 18.5f else 30.5f) / editor.workingBlocksWide,
                    canvas.size.height * (if (placing) 4.5f else 6.5f) / editor.workingBlocksTall)
                scene.sendPointerEvent(PointerEventType.Move, at)
                render()
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L,
                        if (shift) InputEvent.SHIFT_DOWN_MASK else 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
                render()
            }
            clickAt(requireNotNull(scene.described("Place door")).boundsInWindow.center)
            assertNull(text("Add door"))
            assertNull(text("Choose room…"))
            click("Choose destination first…")
            val initialTitle = requireNotNull(text("Add door")).boundsInRoot.center
            moveDialog("Add door", Offset(1499f, 719f))
            clickAt(initialTitle)
            assertNull(text("Add door"))
            assertNull(editor.doorStamp)
            clickAt(requireNotNull(scene.described("Place door")).boundsInWindow.center)
            clickAt(requireNotNull(scene.described("Red door on the right edge")).boundsInWindow.center)
            assertEquals(frame, editor.doorStamp)
            assertNull(text("Choose destination first…"))
            place()
            assertTrue(text("Link right door") != null)
            assertTrue(scene.described("Door placement preview") != null)
            clickAt(requireNotNull(text("Cancel")).boundsInWindow.center)
            assertNull(text("Link right door"))
            assertTrue(editor.undoStack.isEmpty())
            assertEquals(frame, editor.doorStamp)
            click("Configure")
            assertEquals(initialTitle, requireNotNull(text("Add door")).boundsInRoot.center)
            assertTrue(scene.described("Red Left cap on the right edge") != null)
            moveDialog("Add door", Offset(1f, 1f))
            clickAt(requireNotNull(text("Place first")).boundsInRoot.center)
            assertEquals(frame, editor.doorStamp)
            place()
            moveDialog("Link right door", Offset(1499f, 719f))
            assertTrue(scene.described("Door placement preview") != null)
            clickAt(requireNotNull(text("Leave unlinked")).boundsInRoot.center)
            assertEquals(frame, editor.unlinkedDoorAt(30, 6), editor.statusMessage)
            assertEquals(doors, editor.doorEntries)
            place()
            assertTrue(text("Link door") != null, editor.statusMessage)
            assertNull(text("Leave unlinked"))
            click("Cancel")
            assertTrue(editor.undo())
            editor.armDoorStamp(frame)
            place(shift = true)
            assertNull(text("Link door"))
            assertEquals(frame, editor.unlinkedDoorAt(31, 9), editor.statusMessage)
            assertEquals(1, editor.undoStack.size)
            place()
            click("Choose room…")
            click("Landing Site")
            click("Choose destination door…")
            val entrance = editor.effectiveDoorwayOpenings(0x91F8, 0, parser).first()
            click(doorDestinationLabel(entrance.direction, entrance.screenX, entrance.screenY))
            click("Link door")
            assertEquals(doors.size + 1, editor.doorEntries.size, editor.statusMessage)
            assertEquals(0x91F8, editor.doorEntries.last().destRoomPtr)
            assertEquals(2, editor.undoStack.size)
            assertTrue(editor.undo())
            assertEquals(frame, editor.unlinkedDoorAt(30, 6))
            assertEquals(doors, editor.doorEntries)
        }
    }

    @Test
    fun `door preview snaps to the hovered screen cancels with Escape and commits just once on mouse down`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1100, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Waiting for room") { scene.described(room.name) }
            assertTrue(scene.described("Place door") != null)
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            editor.selectMetatile(82)
            val clipboard = editor.brush
            val target = editor.effectiveDoorwayOpenings(0x91F8, 0, parser).first()
            val stamp = editor.planDoorStamp(parser, DoorEdge.RIGHT,
                com.supermetroid.editor.rom.RomParser.DOOR_CAP_PLMS.single { it.name == "Red Left" }, target, "Landing Site")
            val level = editor.workingLevelData!!.copyOf()
            suspend fun hover(): Offset {
                editor.armDoorStamp(stamp)
                render()
                val canvas = requireNotNull(scene.described(room.name))
                val pos = canvas.positionInRoot + Offset(canvas.size.width * 18.5f / editor.workingBlocksWide,
                    canvas.size.height * 4.5f / editor.workingBlocksTall)
                scene.sendPointerEvent(PointerEventType.Move, pos)
                awaitComposeValue(render, "Expected door preview") { scene.described("Door placement preview") }
                assertNull(scene.described("Brush preview"))
                assertContentEquals(level, editor.workingLevelData)
                return pos
            }
            hover()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_ESCAPE))
            render()
            assertNull(editor.doorStamp)
            assertNull(scene.described("Door placement preview"))
            assertTrue(editor.undoStack.isEmpty())
            val at = hover()
            scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary,
                nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
            scene.sendPointerEvent(PointerEventType.Move, at + Offset(200f, 0f))
            scene.sendPointerEvent(PointerEventType.Release, at + Offset(200f, 0f), button = PointerButton.Primary)
            render()
            assertNull(editor.doorStamp, editor.statusMessage)
            assertTrue(stamp.capAt(30, 6) in editor.workingPlms)
            assertEquals(stamp.index, editor.readBts(31, 6))
            assertEquals(1, editor.undoStack.size)
            assertEquals(clipboard, editor.brush)
            assertTrue(editor.undo())
            assertContentEquals(level, editor.workingLevelData)
        }
    }

    @Test
    fun `typing hex in tile properties keeps focus and does not activate canvas tools`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            val canvas = awaitComposeValue(render, "Expected room canvas") { scene.described(room.name) }
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            val at = canvas.boundsInRoot.topLeft + Offset(24f, 24f)
            scene.rightClick(at); render()
            fun field() = requireNotNull(scene.described("BTS"))
            val tool = editor.activeTool
            selectComposeText(TextRange(0), render, ::field)
            scene.sendPointerEvent(PointerEventType.Move, at + Offset(10f, 10f))
            render()
            assertTrue(field().config[SemanticsProperties.Focused])
            val command = if (System.getProperty("os.name").contains("Mac", true)) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK
            scene.pressKey(AwtKeyEvent.VK_A, command)
            render()
            for (char in "FE") {
                val code = AwtKeyEvent.getExtendedKeyCodeForChar(char.code)
                scene.pressKey(code)
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_TYPED, 0L, 0, AwtKeyEvent.VK_UNDEFINED, char)))
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_RELEASED, 0L, 0, code, char)))
                render()
                assertEquals(tool, editor.activeTool)
                assertTrue(field().config[SemanticsProperties.Focused])
            }
            assertEquals("\$FE", field().config[SemanticsProperties.EditableText].text)
            scene.pressKey(AwtKeyEvent.VK_ENTER)
            render()
            assertEquals("\$FE", field().config[SemanticsProperties.EditableText].text)
            scene.rightClick(at); render()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_F))
            assertEquals(EditorTool.FILL, editor.activeTool)
        }
    }

    @Test
    fun `E selects Erase after selecting a region and switching tools without editing tiles`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Expected loaded room canvas") {
                scene.described(room.name)?.takeIf { editor.workingLevelData != null }
            }
            scene.toolButton("Select (Q)").config[SemanticsActions.OnClick].action!!.invoke()
            render()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_S))
            editor.mapSelStart = 1 to 1
            editor.mapSelEnd = 2 to 2
            assertTrue(scene.pressKey(AwtKeyEvent.VK_F))
            render()
            assertEquals(EditorTool.FILL, editor.activeTool)
            val before = editor.workingLevelData!!.copyOf()
            val history = editor.undoStack.toList()
            val dirty = editor.dirty
            repeat(2) {
                assertTrue(scene.pressKey(AwtKeyEvent.VK_E))
                assertEquals(EditorTool.ERASE, editor.activeTool)
                render()
                assertContentEquals(before, editor.workingLevelData, "Selecting Erase must not erase the old selection")
                assertEquals(history, editor.undoStack)
                assertEquals(dirty, editor.dirty)
                assertNull(editor.pendingLayoutEditScope)
            }
            assertTrue(scene.toolButton("Erase (E)").config[SemanticsProperties.Selected])
            assertTrue(scene.pressKey(AwtKeyEvent.VK_P))
            render()
            assertEquals(EditorTool.PAINT, editor.activeTool)
            assertNull(editor.floatingSelection)
            assertEquals(2, editor.brush?.cols)
            assertEquals(2, editor.brush?.rows)
            assertTrue(scene.pressKey(AwtKeyEvent.VK_E))
            render()
            assertEquals(EditorTool.ERASE, editor.activeTool)
            assertEquals(null, editor.floatingSelection)
            assertContentEquals(before, editor.workingLevelData)
            assertEquals(history, editor.undoStack)
        }
    }

    @Test
    fun `Landing Site help walkthrough works with the mouse through Save Selection as Pattern`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x91F8", "landingSite", "Landing Site")
        withHeadlessComposeScene(Constraints(maxWidth = 1200, maxHeight = 800), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Expected Landing Site") { scene.described(room.name) }
            render()
            fun tile(x: Int, y: Int): Offset {
                val canvas = requireNotNull(scene.described(room.name))
                return canvas.positionInRoot + Offset(
                    canvas.size.width * (x + 0.5f) / editor.workingBlocksWide,
                    canvas.size.height * (y + 0.5f) / editor.workingBlocksTall,
                )
            }
            suspend fun clickAt(start: Offset, end: Offset = start) {
                scene.sendPointerEvent(PointerEventType.Move, start)
                scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                if (end != start) scene.sendPointerEvent(PointerEventType.Move, end, buttons = PointerButtons(isPrimaryPressed = true))
                scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary)
                render()
            }
            suspend fun clickLabel(label: String) {
                val text = scene.nodes().first { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == label } }
                clickAt(text.boundsInWindow.center)
            }
            val floor = (88..89).map { editor.readBlockWord(it, 77) }
            assertTrue(floor.all { it ushr 12 == 8 })
            clickAt(scene.toolButton("Select (Q)").boundsInWindow.center)
            clickAt(tile(88, 77), tile(89, 77))
            clickAt(scene.toolButton("Paint (P)").boundsInWindow.center)
            assertEquals(2, editor.brush?.cols)
            clickAt(tile(88, 73))
            clickLabel("Edit shared layout")
            clickAt(tile(90, 73))
            clickAt(scene.toolButton("Select (Q)").boundsInWindow.center)
            clickAt(tile(88, 73), tile(91, 73))
            scene.rightClick(tile(89, 73))
            render()
            clickLabel("Save Selection as Pattern…")
            val field = awaitComposeValue(render, "Expected the pattern name field") {
                scene.nodes().firstOrNull { it.config.contains(SemanticsActions.SetText) &&
                    it.config.getOrNull(SemanticsProperties.Focused) == true }
            }
            assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString("Short ledge")))
            render()
            clickLabel("Save")
            assertEquals("Short ledge", editor.project.patterns.lastOrNull()?.name)
            assertEquals(4, editor.project.patterns.last().cells.size)
            val states = requireNotNull(editor.currentLayoutEditingContext()).sharingStateIds
            assertEquals(4, states.size)
            for (id in states) {
                editor.switchRoomState(id, parser)
                assertEquals(floor + floor, (88..91).map { editor.readBlockWord(it, 73) })
            }
        }
    }

    @Test
    fun `Copy arms a persistent brush while command P names the current selection`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1200, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Expected room canvas") { scene.described(room.name) }
            scene.toolButton("Select (Q)").config[SemanticsActions.OnClick].action!!.invoke()
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            editor.setTileProperties(1, 1, 8, 0x12)
            val before = editor.workingLevelData!!.copyOf()
            render()
            val canvas = requireNotNull(scene.described(room.name))
            fun tile(x: Int, y: Int) = canvas.positionInRoot + Offset(
                canvas.size.width * (x + 0.5f) / editor.workingBlocksWide,
                canvas.size.height * (y + 0.5f) / editor.workingBlocksTall,
            )
            suspend fun dragSelection() {
                scene.sendPointerEvent(PointerEventType.Move, tile(2, 1))
                scene.sendPointerEvent(PointerEventType.Press, tile(2, 1), button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                scene.sendPointerEvent(PointerEventType.Move, tile(1, 1), buttons = PointerButtons(isPrimaryPressed = true))
                scene.sendPointerEvent(PointerEventType.Release, tile(1, 1), button = PointerButton.Primary)
                render()
                assertEquals(2 to 1, editor.mapSelStart)
                assertEquals(1 to 1, editor.mapSelEnd)
            }
            dragSelection()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_C, InputEvent.CTRL_DOWN_MASK))
            render()
            assertEquals(EditorTool.PAINT, editor.activeTool)
            assertEquals(2, editor.brush?.cols)
            assertNull(editor.floatingSelection)
            assertNull(editor.mapSelStart)
            assertContentEquals(before, editor.workingLevelData)
            for (x in listOf(4, 8)) {
                val at = tile(x, 6)
                scene.sendPointerEvent(PointerEventType.Move, at)
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
                render()
                assertEquals(0x12, editor.readBts(x, 6))
                assertEquals(EditorTool.PAINT, editor.activeTool)
            }
            assertTrue(editor.undo())
            assertEquals(0x12, editor.readBts(4, 6))
            assertTrue(editor.undo())
            assertContentEquals(before, editor.workingLevelData)
            assertTrue(scene.pressKey(AwtKeyEvent.VK_ESCAPE))
            assertEquals(EditorTool.SELECT, editor.activeTool)
            dragSelection()
            val count = editor.project.patterns.size
            assertTrue(scene.pressKey(AwtKeyEvent.VK_P, InputEvent.META_DOWN_MASK))
            val field = awaitComposeValue(render, "Pattern name should receive focus") {
                scene.nodes().firstOrNull { it.config.contains(SemanticsActions.SetText) &&
                    it.config.getOrNull(SemanticsProperties.Focused) == true }
            }
            assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString("Platform")))
            render()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_ENTER))
            render()
            assertEquals(count + 1, editor.project.patterns.size)
            assertEquals("Platform", editor.project.patterns.last().name)
            assertEquals(0x12, editor.project.patterns.last().cells.first()?.bts)
            assertContentEquals(before, editor.workingLevelData)
        }
    }

    @Test
    fun `library Copy and Paint keep a reusable background brush`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0x92B3))
        val editor = EditorState().apply { testMode = true; loadRoom(room.roomId, parser, room) }
        val context = requireNotNull(editor.libraryBackgroundContext(requireNotNull(parser.readEditableLibraryBackground(room.bgDataPtr))))
        val brush = LibraryBackgroundBrush(0)
        for (key in listOf(Key.C, Key.P)) {
            brush.start = IntOffset.Zero
            brush.end = IntOffset(1, 0)
            assertTrue(handleLibraryBackgroundKey(key, key == Key.C, brush, context, editor))
            assertNull(brush.floating)
            assertNull(brush.start)
            assertEquals(EditorTool.PAINT, editor.activeTool)
            assertEquals(context.tilemap.words.take(2), brush.stamp(context.tilemap, IntOffset(3, 0)).values.toList())
            assertEquals(context.tilemap.words.take(2), brush.stamp(context.tilemap, IntOffset(6, 0)).values.toList())
            assertTrue(handleLibraryBackgroundKey(Key.Escape, false, brush, context, editor))
            assertEquals(EditorTool.SELECT, editor.activeTool)
        }
    }

    @Test
    fun `library E activates Restore without restoring the selected tiles and Delete remains undoable`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0x92B3))
        val source = requireNotNull(parser.readEditableLibraryBackground(room.bgDataPtr))
        val editor = EditorState().apply { testMode = true; loadRoom(room.roomId, parser, room) }
        val context = requireNotNull(editor.libraryBackgroundContext(source))
        val changedWord = context.tilemap.words[0] xor 0x4000
        assertTrue(editor.editLibraryBackground(context, mapOf(0 to changedWord), LayoutEditScope.THIS_STATE))
        val edited = requireNotNull(editor.libraryBackgroundContext(source))
        val brush = LibraryBackgroundBrush(changedWord).apply { start = IntOffset.Zero; end = IntOffset.Zero }
        val history = editor.undoStack.toList()
        editor.activeTool = EditorTool.FILL
        assertTrue(handleLibraryBackgroundKey(Key.E, false, brush, edited, editor))
        assertEquals(EditorTool.ERASE, editor.activeTool)
        assertEquals(changedWord, editor.libraryBackgroundContext(source)?.tilemap?.words?.get(0))
        assertEquals(history, editor.undoStack)
        assertNull(brush.start)
        assertNull(brush.end)

        brush.start = IntOffset.Zero
        brush.end = IntOffset.Zero
        assertTrue(handleLibraryBackgroundKey(Key.Delete, false, brush, edited, editor))
        assertEquals(source.tilemap.words[0], editor.libraryBackgroundContext(source)?.tilemap?.words?.get(0))
        assertEquals(history.size + 1, editor.undoStack.size)
        assertTrue(editor.undo())
        assertEquals(changedWord, editor.libraryBackgroundContext(source)?.tilemap?.words?.get(0))

        brush.floatAt(edited.tilemap, IntOffset.Zero)
        assertTrue(handleLibraryBackgroundKey(Key.E, false, brush, edited, editor))
        assertNull(brush.floating)
        assertEquals(EditorTool.ERASE, editor.activeTool)
        assertEquals(history, editor.undoStack)
    }

    @Test
    fun `Delete still erases a region as one undoable action after E activates the brush`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Expected loaded room canvas") {
                scene.described(room.name)?.takeIf { editor.workingLevelData != null }
            }
            scene.toolButton("Select (Q)").config[SemanticsActions.OnClick].action!!.invoke()
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            editor.setTileProperties(1, 1, 8, 0x12)
            editor.mapSelStart = 1 to 1
            editor.mapSelEnd = 2 to 2
            val before = editor.workingLevelData!!.copyOf()
            val historySize = editor.undoStack.size
            render()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_E)); render()
            assertEquals(historySize, editor.undoStack.size)
            assertTrue(scene.pressKey(AwtKeyEvent.VK_DELETE)); render()
            assertEquals(0xFF, editor.readBlockWord(1, 1))
            assertEquals(0, editor.readBts(1, 1))
            assertEquals(historySize + 1, editor.undoStack.size)
            assertEquals(EditorTool.ERASE, editor.activeTool)
            assertTrue(editor.undo())
            assertContentEquals(before, editor.workingLevelData)

            // Tool selection must leave focus on the canvas, so the next click erases.
            editor.mapSelStart = null
            editor.mapSelEnd = null
            render()
            val canvas = requireNotNull(scene.described(room.name))
            val position = canvas.positionInRoot + Offset(canvas.size.width / editor.workingBlocksWide * 1.5f,
                canvas.size.height / editor.workingBlocksTall * 1.5f)
            scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary,
                nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary,
                nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_RELEASED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
            render()
            assertEquals(0xFF, editor.readBlockWord(1, 1))
            assertEquals(historySize + 1, editor.undoStack.size)
        }
    }

    @Test
    fun `tile popup keeps its dragged position across selections until dismissed`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(900, 580), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            val canvas = awaitComposeValue(render, "Expected room canvas") { scene.described(room.name) }
            fun header() = scene.nodes().first { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "⠿" }
            }.boundsInRoot.center
            val at = canvas.boundsInRoot.topLeft + Offset(24f, 24f)
            scene.rightClick(at); render()
            val original = header()
            assertTrue(original.x > 450)
            val to = original + Offset(-170f, 110f)
            scene.sendPointerEvent(PointerEventType.Move, original)
            scene.sendPointerEvent(PointerEventType.Press, original, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, original + Offset(-15f, 15f)); render()
            scene.sendPointerEvent(PointerEventType.Move, to); render()
            scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary); render()
            assertTrue(header().x < original.x - 140 && header().y > original.y + 80)
            assertTrue(editor.undoStack.isEmpty())
            val dragged = header()
            scene.rightClick(at + Offset(16f, 0f)); render()
            assertEquals(dragged, header())
            val opposite = at + Offset(520f, 0f)
            scene.rightClick(opposite); render()
            assertEquals(dragged, header())
            generateSequence(requireNotNull(scene.described("Close tile properties"))) { it.parent }
                .first { it.config.contains(SemanticsActions.OnClick) }.config[SemanticsActions.OnClick].action!!.invoke()
            render()
            scene.rightClick(opposite); render()
            assertTrue(header().x < 450)
            assertEquals(original.y, header().y)
        }
    }

    private fun ComposeScene.rightClick(at: Offset) {
        sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Secondary,
            nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON3))
        sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Secondary)
    }

    private fun ComposeScene.nodes(): Sequence<SemanticsNode> {
        fun walk(node: SemanticsNode): Sequence<SemanticsNode> =
            sequenceOf(node) + node.children.asSequence().flatMap(::walk)
        return roots.asSequence().flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
    private fun ComposeScene.described(label: String) = nodes().firstOrNull {
        label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }
    private fun ComposeScene.toolButton(label: String) = generateSequence(requireNotNull(described(label))) { it.parent }
        .first { it.config.contains(SemanticsActions.OnClick) && it.config.contains(SemanticsProperties.Selected) }
    private fun ComposeScene.pressKey(code: Int, modifiers: Int = 0) = sendKeyEvent(KeyEvent(
        AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifiers, code, AwtKeyEvent.CHAR_UNDEFINED)))
}
