package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.PlmEntry
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.DoorEdge
import com.supermetroid.editor.ui.DoorFrame
import com.supermetroid.editor.ui.NewRoomCreationRequest
import com.supermetroid.editor.ui.doorStampTargets
import com.supermetroid.editor.ui.LayoutEditScope
import com.supermetroid.editor.ui.planDoorStamp
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.ui.ProjectFileService
import com.supermetroid.editor.ui.SwitchTemplates
import com.supermetroid.editor.ui.switchTemplateSpaces
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ShotSwitchRuntimeTest {
    @TempDir lateinit var temporary: File

    @Test fun `a stamped blue door opens to a real beam and walking through follows its new connection`() =
        exerciseDoor(link = true)

    @Test fun `a shot through a sealed blue door leaves the outer wall solid and cannot trigger slot zero`() =
        exerciseDoor(link = false)

    @Test fun `a one way door enters a new project room through a frame with no return slot`() =
        exerciseDoor(link = true, newDestination = true)

    private fun exerciseDoor(link: Boolean, newDestination: Boolean = false) {
        val cap = PlmEntry(0, 78, 70, 0) // Coordinates only. Blue doors open through a shot block.
        var index = -1
        var destination = 0
        withSwitches(emptyList(), setup = { project, base ->
            val editor = EditorState().apply {
                testMode = true
                initForProject(File(temporary, "door.smedit"), project)
            }
            val parser = if (newDestination) {
                val room = editor.createNewRoom(NewRoomCreationRequest("One way", false, area = 0,
                    mapX = 2, mapY = 2, width = 1, height = 1, tileset = 0), base)
                val workspace = editor.prepareWorkspaceParser(base)
                destination = room.previewRoomId
                editor.loadRoom(destination, workspace, assertNotNull(workspace.readRoomHeader(destination)))
                editor.currentLayoutEditingContext()
                editor.applyBulkEdits("Arrival corridor", buildList {
                    for (x in 0..12) for (y in 6..10) add(TileEdit(x, y, editor.readBlockWord(x, y),
                        if (y == 10) 0x80FF else 0x00FF, editor.readBts(x, y), 0))
                })
                editor.armDoorStamp(DoorFrame(destination, editor.currentPlmStateId(), DoorEdge.LEFT,
                    RomParser.DOOR_CAP_PLMS.single { it.name == "Blue Right" }))
                assertTrue(editor.paintAt(1, 6), editor.statusMessage)
                editor.prepareWorkspaceParser()
            } else base
            editor.loadRoom(0x91F8, parser, assertNotNull(parser.readRoomHeader(0x91F8)))
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            // A short level corridor near the ship, ending at the right edge of screen (5, 5).
            editor.applyBulkEdits("Approach", buildList {
                for (x in 73..79) for (y in 70..74) add(TileEdit(x, y, editor.readBlockWord(x, y),
                    if (y == 74) 0x80FF else 0x00FF, editor.readBts(x, y), 0))
            })
            val native = editor.doorEntries.first { it.direction == 4 && !it.isElevator }
            if (!newDestination) destination = native.destRoomPtr
            val opening = if (newDestination) editor.doorStampTargets(destination, 0, parser).single()
                else editor.effectiveDoorwayOpenings(destination, 0, parser).first { it.doorCapCode == native.doorCapCode }
            val stamp = editor.planDoorStamp(parser, DoorEdge.RIGHT, RomParser.DOOR_CAP_PLMS.first(), opening, "Test")
            index = stamp.index
            editor.armDoorStamp(if (link) stamp else DoorFrame(stamp.roomId, stamp.stateId, stamp.edge, stamp.cap))
            assertTrue(editor.paintAt(74, 71), editor.statusMessage)
        }) { rom, header ->
            val doors = rom.parseDoorList(header.doorOut)
            val outer = cap.copy(x = cap.x + 1)
            assertEquals(if (link) index else 0, bts(outer))
            frames(40, 7)
            frames(20)
            move(75 * 16, 74 * 16 - 21)
            frames(3)
            assertEquals(12, tile(cap) ushr 12)
            frames(2, 9)
            frames(55)
            assertEquals(0, tile(cap) ushr 12)
            if (link) {
                awaitWord(0x078D, doors[index].doorDefPtr, 7)
                frames(350)
                val roomId = doors[index].destRoomPtr
                assertEquals(roomId, word(0x079B))
                if (newDestination) {
                    val arrival = assertNotNull(rom.readRoomHeader(roomId))
                    assertEquals(0, arrival.area)
                    assertTrue(rom.parseDoorList(arrival.doorOut).isEmpty())
                    val x = word(0x0AF6)
                    frames(20, 7)
                    assertTrue(word(0x0AF6) > x, "Samus should be free to walk into the room")
                } else assertEquals(destination, roomId)
            } else {
                assertEquals(index, doors.size)
                frames(150, 7)
                assertEquals(8, tile(outer) ushr 12)
                assertEquals(0x91F8, word(0x079B))
                assertTrue(word(0x0AF6) in 77 * 16 until 79 * 16)
            }
            assertEquals(8, word(0x0998))
        }
    }

    @Test
    fun `installed library plate loads the authored VRAM pieces and returns to full height`() = checkLibraryPlate(area = false)

    @Test
    fun `area library plate loads the authored VRAM pieces and returns to full height`() = checkLibraryPlate(area = true)

    private fun checkLibraryPlate(area: Boolean) {
        val gate = PlmEntry(0xC832, 65, 76, 0x8000)
        lateinit var plate: PlmEntry
        lateinit var art: ByteArray
        lateinit var slots: List<Int>
        withSwitches(listOf(gate), setup = { project, parser ->
            val editor = EditorState().apply {
                testMode = true
                initForProject(File(temporary, "library.smedit"), project)
                loadRoom(0x91F8, parser, assertNotNull(parser.readRoomHeader(0x91F8)))
            }
            val space = editor.switchTemplateSpaces().let { if (area) it.area else it.cre }
            val plan = space.plan(SwitchTemplates.defaults.first(), space.available.take(2))
            art = plan.after.graphics
            slots = space.slots.take(4)
            plate = ShotSwitch.create(51, 70, gate, plan.artIds.first(), plan.template.trigger,
                SwitchOptions(plan.artIds.last(), toggle = true, halfHeight = plan.template.sink))
            editor.placeTemplateSwitch(plate, plan)
        }) { _, _ ->
            for (slot in slots) {
                val offset = (if (area) slot else slot - TileGraphics.CRE_TILE_START) * 32
                assertContentEquals(art.copyOfRange(offset, offset + 32), core.readVram(slot * 32, 32))
            }
            val raised = ShotSwitch.blockWord(plate.id)
            assertEquals(raised, tile(plate))
            frames(40, 7)
            frames(20)
            move(51 * 16 + 8, 70 * 16 - 40)
            frames(36)
            assertEquals(0x1000 or assertNotNull(plate.switchOptions.pressedArt), tile(plate))
            assertEquals(0, bts(plate))
            awaitWord(0x1D27 + slot(gate), 0xBC6B)
            frames(25)
            assertEquals(70 * 16 + 8, word(0x0AFA) + word(0x0B00))
            move(48 * 16 + 8, 70 * 16 - 40)
            frames(4)
            move(51 * 16 + 8, 70 * 16 - 40)
            awaitTile(plate, raised)
            assertEquals(70 * 16, word(0x0AFA) + word(0x0B00))
        }
    }

    @Test
    fun `a pressure plate reveals the patched Hyper Beam with its original collection flag and beam effect`() {
        val patches = PatchRepository.loadBundledPatches().filter {
            it.id == "bundled_hyper_beam_item" || it.id == "bundled_spider_ball"
        }.onEach { it.enabled = true }
        val hyper = PlmEntry(0xF300, 68, 75, 0x100)
        val plate = ShotSwitch.create(63, 73, hyper, trigger = ShotSwitch.Trigger.PRESSURE,
            custom = ShotSwitch.customPickups(patches))
        withSwitches(listOf(plate, hyper), setup = { project, _ -> project.patches.addAll(patches) }) { output, room ->
            assertTrue(hyper in output.parsePlmSet(room.plmSetPtr))
            assertTrue(ShotSwitch.isCompiled(output, itemId(hyper)))
            assertEquals(0, bts(hyper))
            assertEquals(0, word(0x0A76))
            frames(40, 7) // Step off the ship before testing room collision.
            frames(20)
            move(plate.x * 16 + 8, plate.y * 16 - 40)
            frames(32)
            assertEquals(0x80D6, tile(plate))
            assertEquals(hyper.id, itemId(hyper))
            assertEquals(0x45, bts(hyper))
            assertEquals(0, word(0xD870 + hyper.param / 8) and 1)
            move(hyper.x * 16 - 24, 77 * 16 - 21)
            frames(40, 7)
            assertEquals(1, word(0xD870 + hyper.param / 8) and 1)
            assertEquals(0x1009, word(0x09A6))
            assertEquals(0x8000, word(0x0A76))
        }
    }

    @Test
    fun `beam and contact switches open native gates and caps and release collectible rewards`() {
        val gate = PlmEntry(0xC82A, 62, 72, 0x8000)
        val other = PlmEntry(0xC832, 65, 76, 0x8000)
        val caps = listOf(0xC842, 0xC88A, 0xC872, 0xC85A).mapIndexed { i, id ->
            PlmEntry(id, 56 + i, 68, if (i == 0) 0x9000 else 0x8000)
        }
        // Use a non-preset CRE tile flipped both ways for the real beam test.
        val trigger = ShotSwitch.create(74, 75, gate, 0xCD6)
        val switches = listOf(trigger, ShotSwitch.create(74, 74, other, 0x4DB)) +
            caps.mapIndexed { i, cap -> if (i == 0) ShotSwitch.create(69, 75, cap) else ShotSwitch.create(68 + i, 70, cap) }
        val missile = PlmEntry(0xEEDB, 68, 75, 0x100)
        val beam = PlmEntry(0xEEEB, 61, 72, 0x101)
        val tank = PlmEntry(0xEED7, 64, 70, 0x102)
        val pressure = ShotSwitch.create(63, 73, missile, trigger = ShotSwitch.Trigger.PRESSURE)
        val touch = ShotSwitch.create(60, 70, beam, trigger = ShotSwitch.Trigger.COLLISION)
        val shoot = ShotSwitch.create(59, 72, tank)
        val rewards = listOf(pressure, missile, beam, touch, shoot, tank)
        // Same logical tile and activation, different compiled actions.
        val contacts = listOf(
            ShotSwitch.create(51, 70, other, trigger = ShotSwitch.Trigger.PRESSURE),
            ShotSwitch.create(48, 70, caps[1], trigger = ShotSwitch.Trigger.PRESSURE),
            ShotSwitch.create(54, 70, caps[2], trigger = ShotSwitch.Trigger.COLLISION),
        )
        withSwitches(listOf(gate, other) + caps + contacts + switches + rewards) { exported, header ->
            val raw = exported.parsePlmSet(header.plmSetPtr, decodeGreyDoors = false)
            assertEquals(switches + rewards, exported.parsePlmSet(header.plmSetPtr).takeLast(switches.size + rewards.size))
            assertEquals(3 + rewards.size + contacts.size, raw.filter { ShotSwitch.isCompiled(exported, it.id) }.distinctBy { it.id }.size)

            val down = slot(gate)
            val up = slot(other)
            val capSlots = caps.map(::slot)
            val switchSlots = switches.map(::slot)
            assertEquals(0x80DB, word(0x10002 + block(pressure) * 2))
            assertEquals(0x00DB, word(0x10002 + block(touch) * 2))
            for (item in listOf(missile, beam, tank)) {
                assertTrue(itemId(item) != item.id)
                assertEquals(0, bts(item))
            }
            assertEquals(0xCCD6, word(0x10002 + block(trigger) * 2))
            assertEquals(0xC4DB, word(0x10002 + block(switches[1]) * 2))
            assertEquals(0xC0DB, word(0x10002 + block(switches[2]) * 2))
            assertEquals(0x44, word(0x16402 + block(trigger)) and 255)
            assertEquals(0xBB6B, word(0x1CD7 + down))
            write(0x1D77 + switchSlots.first(), 0x8300) // power bomb
            frames(4)
            assertEquals(0xBB6B, word(0x1CD7 + down))
            frames(40, 7) // face right
            frames(20)
            fun fireFrom(x: Int, floor: Int = 77) {
                write(0x0AF6, x * 16)
                write(0x0AFA, floor * 16 - 21)
                frames(2)
                frames(2, 9) // Fire with the standard beam.
                frames(95)
            }
            fireFrom(70)
            assertEquals(0xBC1D, word(0x1D27 + down), "Downward gate should be asleep in its open list")
            assertEquals(0xBBA4, word(0x1CD7 + up))
            assertEquals(0x00FF, word(0x10002 + (block(gate) + header.width * 16) * 2))
            assertEquals(0xBE1C, word(0x1CD7 + capSlots[0]))
            fireFrom(66)
            assertEquals(0, word(0x1C37 + capSlots[0]), "The grey cap opens from a separate beam shot")
            assertEquals(caps.drop(1).map { it.id }, capSlots.drop(1).map { word(0x1C37 + it) })
            move(51 * 16 + 8, 70 * 16 - 40)
            awaitWord(0x1D27 + up, 0xBC6B) // opening animation, clear trigger, then sleep
            assertEquals(caps[1].id, word(0x1C37 + capSlots[1]))
            move(48 * 16 + 8, 70 * 16 - 40)
            awaitWord(0x1C37 + capSlots[1], 0)
            assertEquals(caps[2].id, word(0x1C37 + capSlots[2]))
            move(54 * 16 + 8, 70 * 16 + 8)
            awaitWord(0x1C37 + capSlots[2], 0)
            // Exercise the remaining cap and repeated hits using the native shot latch.
            switchSlots.forEach { write(0x1D77 + it, 0x8100) }
            frames(125) // Yellow left holds the open draw for $5C frames after animating.
            assertEquals(0xBC1D, word(0x1D27 + down), "Firing again must never close the gate")
            assertEquals(0xBC6B, word(0x1D27 + up))
            capSlots.forEach { assertEquals(0, word(0x1C37 + it), "Cap should finish opening") }

            assertEquals(0, bts(missile), "Walking through the dormant pickup must not collect it")
            move(pressure.x * 16 - word(0x0AFE), pressure.y * 16 + 8)
            frames(3)
            assertEquals(0, bts(missile), "Standing beside the plate must not fire it")
            move(pressure.x * 16 + 8, pressure.y * 16 - 40)
            frames(32)
            assertEquals(pressure.y * 16, word(0x0AFA) + word(0x0B00))
            assertEquals(0x80D6, tile(pressure))
            assertEquals(missile.id, itemId(missile))
            assertTrue(tile(missile) in 0xB04C..0xB04D)
            assertEquals(0x45, bts(missile))
            assertEquals(0, bts(beam))
            assertEquals(0, bts(tank))
            move(touch.x * 16 + 8, touch.y * 16 + 8)
            frames(10)
            assertEquals(beam.id, itemId(beam))
            assertTrue(tile(beam) in 0xB08E..0xB095)
            assertEquals(0x45, bts(beam))
            assertEquals(0, bts(tank))
            fireFrom(56, floor = 74)
            assertEquals(tank.id, itemId(tank))
            assertTrue(tile(tank) in 0xB04A..0xB04B)
            assertEquals(0x45, bts(tank))
            move(missile.x * 16 - 24, 77 * 16 - 21)
            frames(40, 7)
            assertEquals(1, word(0xD870 + missile.param / 8) and 7, "Only the missile pickup flag should be set")
            assertEquals(5, word(0x09C8))
        }
    }

    @Test
    fun `switches toggle gates and caps while pressure plates carry Samus back up and rearm on release`() {
        val gate = PlmEntry(0xC832, 65, 76, 0x8000)
        val plate = ShotSwitch.create(51, 70, gate, trigger = ShotSwitch.Trigger.PRESSURE,
            options = SwitchOptions(0xCD8, toggle = true, halfHeight = true))
        val cap = PlmEntry(0xC88A, 56, 68, 0x10F)
        val otherCap = PlmEntry(0xC84E, 60, 67, 0x9000)
        val toggle = SwitchOptions(toggle = true)
        val switch = ShotSwitch.create(74, 75, cap, 0x4DB, options = toggle)
        val touch = ShotSwitch.create(54, 70, otherCap, trigger = ShotSwitch.Trigger.COLLISION, options = toggle)
        val openOnly = ShotSwitch.create(68, 73, cap)
        val downGate = PlmEntry(0xC82A, 62, 72, 0x8000)
        val downSwitch = ShotSwitch.create(74, 74, downGate, 0x47B, options = toggle)
        val objects = listOf(gate, plate, switch, cap, otherCap, touch, openOnly, downSwitch, downGate)
        withSwitches(objects) { exported, header ->
            assertEquals(objects, exported.parsePlmSet(header.plmSetPtr).takeLast(objects.size))
            val up = slot(gate)
            val door = slot(cap)
            val closed = tile(cap)
            val horizontal = tile(otherCap)
            assertEquals(0x8000, word(0x1DC7 + door))
            assertEquals(0x80DB, tile(plate))
            fun land() = move(51 * 16 + 8, 70 * 16 - 40)
            fun leave() {
                move(48 * 16 + 8, 70 * 16 - 40)
                frames(4)
            }
            frames(40, 7) // step off the ship
            frames(20)
            land()
            frames(36)
            assertEquals(0x1CD8, tile(plate), "The pressed art should retain both flips on the lowered floor")
            awaitWord(0x1D27 + up, 0xBC6B)
            frames(25)
            assertEquals(0x1CD8, tile(plate))
            assertEquals(0, bts(plate))
            assertEquals(70 * 16 + 8, word(0x0AFA) + word(0x0B00), "Samus should settle on the lower half")
            assertEquals(0xBB52, word(0x1CD7 + up), "Holding the plate must not close the gate")
            leave()
            land()
            awaitTile(plate, 0x80DB)
            assertEquals(70 * 16, word(0x0AFA) + word(0x0B00), "The rising floor must lift Samus in the same frame")
            assertEquals(word(0x0AFA), word(0x0B14), "Previous position must follow the lift")
            awaitWord(0x1D27 + up, 0xBC92)
            frames(60)
            assertEquals(0x80DB, tile(plate), "Holding the raised plate must not reopen the gate")
            assertEquals(70 * 16, word(0x0AFA) + word(0x0B00))
            leave()
            land()
            awaitWord(0x1D27 + up, 0xBC6B)
            assertEquals(0x1CD8, tile(plate), "The plate should sink again after release")
            leave()
            fun hit(button: PlmEntry) {
                write(0x1D77 + slot(button), 0x8000)
                frames(20)
            }
            hit(switch)
            assertEquals(0xC4D6, tile(switch), "Default dark tile keeps the flip")
            assertEquals(0x82, tile(cap))
            hit(openOnly)
            assertEquals(0x82, tile(cap))
            move(cap.x * 16 + 8, cap.y * 16 + 24)
            hit(switch)
            assertEquals(0x82, tile(cap), "Do not close the door through Samus")
            leave()
            hit(switch)
            assertEquals(0xC4DB, tile(switch))
            assertEquals(closed, tile(cap))
            hit(openOnly)
            assertEquals(0x82, tile(cap))
            assertEquals(0, word(0xD8B0 + cap.param / 8) and 0x80)
            fun enter() {
                repeat(22) {
                    move(touch.x * 16 + 8, touch.y * 16 + 8)
                    frames(1)
                }
            }
            enter()
            assertEquals(0x484, tile(otherCap))
            assertEquals(0xD6, tile(touch))
            leave()
            enter()
            assertEquals(horizontal, tile(otherCap))
            assertEquals(0xDB, tile(touch))
            val down = slot(downGate)
            leave()
            write(0x1D77 + slot(downSwitch), 0x8000)
            frames(1)
            assertEquals(0xC0FF, tile(downSwitch), "Automatic feedback blinks for a custom tile")
            awaitWord(0x1D27 + down, 0xBC1D)
            assertEquals(0xC47B, tile(downSwitch))
            hit(downSwitch)
            awaitWord(0x1D27 + down, 0xBC44)
        }
    }

    @Test
    fun `a rising plate waits under a low ceiling and an already raised plate never lifts Samus`() {
        val cap = PlmEntry(0xC88A, 56, 68, 0x10F)
        val plate = ShotSwitch.create(51, 70, cap, trigger = ShotSwitch.Trigger.PRESSURE,
            options = SwitchOptions(toggle = true, halfHeight = true))
        val remote = ShotSwitch.create(74, 75, cap, options = SwitchOptions(toggle = true))
        withSwitches(listOf(plate, cap, remote)) { _, _ ->
            val closed = tile(cap)
            val top = plate.y * 16
            val x = plate.x * 16 + 8
            fun leave() {
                move(x - 48, top - 40)
                frames(4)
            }
            frames(40, 7)
            frames(20)
            write(0x1D77 + slot(remote), 0x8000)
            frames(20)
            assertEquals(0x82, tile(cap))
            move(x, top - word(0x0B00))
            frames(1)
            assertEquals(top, word(0x0AFA) + word(0x0B00), "The other switch opened the cap, so this plate is already up")
            frames(20)
            assertEquals(closed, tile(cap))
            leave()
            move(x, top - 40)
            frames(50)
            assertEquals(0x82, tile(cap), "Changing to a falling pose as the plate sinks must not count as a release")
            assertEquals(0x10D6, tile(plate))
            assertEquals(top + 8, word(0x0AFA) + word(0x0B00))
            // Stand beside the lowered plate so Samus retains her full standing height.
            val step = block(plate) - 1
            write(0x10002 + step * 2, 0x1000)
            core.writeWram(0x16402 + step, byteArrayOf(0))
            move(x - 16, word(0x0AFA))
            frames(5)
            // An upside-down half block leaves 48 pixels over the low floor and only 40 over the high one.
            val ceiling = block(plate) - 3 * width * 16
            val originalCeiling = word(0x10002 + ceiling * 2)
            val originalBts = word(0x16402 + ceiling).toByte()
            write(0x10002 + ceiling * 2, 0x1000)
            core.writeWram(0x16402 + ceiling, byteArrayOf(0x80.toByte()))
            assertTrue(word(0x0B00) * 2 in 41..48)
            move(x, top + 8 - word(0x0B00))
            frames(25)
            assertEquals(closed, tile(cap))
            assertEquals(0x10D6, tile(plate), "Keep the floor down while Samus has insufficient headroom")
            assertEquals(top + 8, word(0x0AFA) + word(0x0B00))
            leave()
            assertEquals(0x80DB, tile(plate), "Restore the floor when Samus leaves")

            // With the ceiling cleared, walk onto the plate from the adjacent half-height step.
            write(0x10002 + ceiling * 2, originalCeiling)
            core.writeWram(0x16402 + ceiling, byteArrayOf(originalBts))
            move(x, top - 40)
            frames(50)
            assertEquals(0x82, tile(cap))
            move(x - 16, word(0x0AFA))
            frames(5)
            val standingY = word(0x0AFA)
            assertEquals(top + 8, standingY + word(0x0B00))
            awaitTile(plate, 0x80DB, button = 7)
            assertEquals(standingY - 8, word(0x0AFA))
            assertEquals(top, word(0x0AFA) + word(0x0B00))
            awaitTile(cap, closed)
        }
    }

    private class Player(val core: LibretroCore, val width: Int) {
        fun word(address: Int) = core.readWram(address, 2).let { (it[0].toInt() and 255) or ((it[1].toInt() and 255) shl 8) }
        fun write(address: Int, value: Int) = core.writeWram(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))
        fun frames(count: Int, button: Int = -1) {
            core.setInput(0, List(16) { if (it == button) 1 else 0 })
            repeat(count) { core.run() }
        }
        fun block(entry: PlmEntry) = entry.y * width * 16 + entry.x
        fun slot(entry: PlmEntry) = (0 until 0x50 step 2).single {
            word(0x1C37 + it) != 0 && word(0x1C87 + it) == block(entry) * 2
        }
        fun bts(entry: PlmEntry) = word(0x16402 + block(entry)) and 255
        fun tile(entry: PlmEntry) = word(0x10002 + block(entry) * 2)
        fun awaitTile(entry: PlmEntry, expected: Int, button: Int = -1) =
            awaitWord(0x10002 + block(entry) * 2, expected, button)
        fun itemId(entry: PlmEntry) = word(0x1C37 + slot(entry))
        fun move(x: Int, y: Int) {
            write(0x0AF6, x)
            write(0x0AFA, y)
        }
        fun awaitWord(address: Int, expected: Int, button: Int = -1) {
            for (frame in 0 until 150) {
                if (word(address) == expected) return
                frames(1, button)
            }
            assertEquals(expected, word(address), "Timed out at WRAM ${address.toString(16)}")
        }
    }

    private fun withSwitches(objects: List<PlmEntry>, setup: (SmEditProject, RomParser) -> Unit = { _, _ -> },
                             check: Player.(RomParser, Room) -> Unit) {
        val parser = TestRomHelper.requireRomParser()
        val skip = PatchRepository.loadBundledPatches().single { it.id == "bundled_skip_intro" }.apply { enabled = true }
        val project = SmEditProject("fixture.sfc", patches = mutableListOf(skip))
        val room = project.getOrCreateRoom(0x91F8)
        objects.forEach { room.plmChanges += it.change("add") }
        setup(project, parser)
        val logs = mutableListOf<String>()
        val built = assertNotNull(ProjectFileService.buildRom(project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val exported = RomParser(built.resultRom)
        val header = assertNotNull(exported.readRoomHeader(0x91F8))
        val path = LibretroCoreDiscovery.findCore()
        assumeTrue(path != null, "Snes9x libretro core required")
        val rom = File(temporary, "switches.sfc").apply { writeBytes(built.resultRom) }
        val core = LibretroCore(requireNotNull(path))
        core.setSaveDirectory(temporary.path)
        core.init()
        try {
            assertTrue(core.loadGame(rom.path))
            val player = Player(core, header.width)
            with(player) {
                frames(100)
                for (attempt in 0 until 80) {
                    if (word(0x0998) in 7..8) break
                    frames(1, 3)
                    frames(12)
                }
                frames(420)
                assertEquals(0x91F8, word(0x079B))
                check(exported, header)
            }
        } finally {
            core.close()
        }
    }
}
