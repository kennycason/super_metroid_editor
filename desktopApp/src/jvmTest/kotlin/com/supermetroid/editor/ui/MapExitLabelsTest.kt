package com.supermetroid.editor.ui

import com.supermetroid.editor.data.DoorChange
import com.supermetroid.editor.data.RoomHeaderChange
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.io.TempDir
import java.awt.Rectangle
import java.awt.geom.Point2D
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*

class MapExitLabelsTest {
    @Test fun `the world connector to Wrecked Ship Entrance uses the reciprocal West Ocean opening`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val areas = MinimapData.AREA_NAMES.indices
        val entrance = Point2D.Float(12f, 14.5f)
        fun MapExits.westEntranceLinks() = links.filter { it.source.area == 0 && it.targetArea == 3 && it.target == entrance }

        val map = editor.captureMapExits(parser, areas, includeLinks = true)
        val west = MapExit(0, 46f, 4.5f, 1, "Wrecked Ship", false)
        assertEquals(listOf(MapLink(west, 3, entrance, exact = true, targetEdge = 0)), map.westEntranceLinks())
        assertTrue(map.links.any { it.source.area == 3 && it.source.x == entrance.x && it.source.y == entrance.y &&
            it.targetArea == 0 && it.target == Point2D.Float(west.x, west.y) })
        val partialRoom = MapExit(0, 44f, 2.5f, 1, "Wrecked Ship", false)
        assertTrue(map.links.any { it.source == partialRoom && it.target == Point2D.Float(10f, 12.5f) })
        assertEquals(editor.captureMapExits(parser, areas).exits, map.exits)

        // Make the entrance return lead elsewhere. All West Ocean departures still share its slot,
        // but the map no longer has a source opening identified by this doorway's return.
        val eastReturn = assertNotNull(parser.parseDoorEntry(assertNotNull(parser.readRoomHeader(0xCBD5)).doorOut, 0))
        editor.project.getOrCreateRoom(0xCA08).doorChanges += DoorChange(
            0, eastReturn.destRoomPtr, eastReturn.bitflag, eastReturn.doorCapCode,
            eastReturn.screenX, eastReturn.screenY, eastReturn.distFromDoor, eastReturn.entryCode,
        )
        val oneWay = editor.captureMapExits(parser, areas, includeLinks = true)
        assertEquals(setOf(west, partialRoom, partialRoom.copy(x = 43f)), oneWay.westEntranceLinks().map { it.source }.toSet())
    }

    @Test fun `vanilla export identifies actual elevator triggers and every source opening without changing the project`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val state = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        val links = editor.captureMapExits(parser, MinimapData.AREA_NAMES.indices)
        assertEquals(33, links.exits.size)
        assertFalse(links.incomplete)
        assertTrue(MapExit(0, 52.5f, 11f, 3, "Maridia", true) in links.exits)
        assertTrue(MapExit(1, 26.5f, 8f, 2, "Crateria", true) in links.exits)
        assertTrue(MapExit(0, 46f, .5f, 1, "Wrecked Ship", false) in links.exits)
        assertTrue(links.exits.none { it.destination == MinimapData.AREA_NAMES[it.area] })
        for (artwork in listOf(false, true)) {
            val sheet = state.mapImage(editor, true, artwork, showExits = true)
            val labels = sheet.exitLabels.values.flatMap { it.labels }
            assertTrue(sheet.exitLabels.values.none { it.incomplete })
            assertTrue(labels.any { it.exits.size > 1 })
            assertTrue(sheet.render().width > 3000)
            assertEquals(links.exits.toSet(), labels.flatMap { it.exits }.toSet())
        }
        assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
        assertTrue(editor.undoStack.isEmpty())
        assertTrue(state.undoStack.isEmpty())
    }

    @Test fun `a one way edit uses the moved source opening even when its arrival screen is elsewhere`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val edits = editor.project.getOrCreateRoom(0x968F)
        edits.roomHeaderChange = RoomHeaderChange(mapX = 2, mapY = 22)
        edits.doorChanges += DoorChange(1, 0xA7DE, 0x0400, 0, 0, 6, 0x8000, 0)
        val state = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        val clean = state.mapImage(editor, false, false)
        val annotated = state.mapImage(editor, false, false, showExits = true)
        assertTrue(clean.exitLabels.isEmpty())
        val exit = MapExit(0, 3f, 22.5f, 1, "Norfair", false)
        val label = annotated.exitLabels.getValue(0).labels.single { exit in it.exits }
        assertEquals(96f, label.leaders.single().x1)
        assertEquals(720f, label.leaders.single().y1)
        edits.doorChanges.clear()
        assertFalse(exit in editor.captureMapExits(parser, 0..0).exits)
        // Rendering uses the frozen snapshot. Unannotated output has no callout pixels.
        val box = label.box
        val image = annotated.render()
        val plain = clean.render()
        fun colors(map: java.awt.image.BufferedImage) =
            map.getRGB(box.x, box.y, box.width, box.height, null, 0, box.width).distinct()
        assertTrue(colors(image).size > 8)
        assertEquals(1, colors(plain).size)
    }

    @Test fun `new rooms require a physical trigger and use its edited slot without a reverse link`() {
        val base = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = editor.createNewRoom(NewRoomCreationRequest("Exit", false, area = 0, mapX = 2, mapY = 2,
            width = 1, height = 1, tileset = 0), base)
        val parser = editor.prepareWorkspaceParser(base)
        val id = room.previewRoomId
        editor.loadRoom(id, parser, assertNotNull(parser.readRoomHeader(id)))
        val slot = editor.addProjectRoomDoor(id, 0xA7DE, 0, 0, 0, parser)
        val expected = MapExit(0, 3f, 2.5f, 1, "Norfair", false)
        val missing = editor.captureMapExits(parser, 0..0)
        assertTrue(missing.incomplete)
        assertFalse(expected in missing.exits)
        for (y in 6..9) editor.setTileProperties(15, y, 9, slot or 0x80)
        assertTrue(expected in editor.captureMapExits(parser, 0..0).exits)
        editor.project.getOrCreateRoom(id).asmDoorSourceVersion = 1
        assertFalse(expected in editor.captureMapExits(parser, 0..0).exits)
    }

    @Test fun `native area strip boundaries preserve both halves of a callout`(@TempDir temp: File) {
        val cell = 256
        val exit = MapExit(0, 4f, 4f, 1, "Brinstar", false)
        val labels = layoutMapExits(MapExits(listOf(exit), false), 0, cell, listOf(Rectangle(0, 0, 4, 8)))
        val box = labels.labels.single().box
        assertTrue(box.y < 1024 && box.y + box.height > 1024)
        val file = File(temp, "strip.png")
        MapImage(mapOf(0 to Rectangle(0, 0, 4, 8)), cell, mapOf(0 to labels)) { _, _, _ -> }.write(file)
        val reader = ImageIO.getImageReadersByFormatName("PNG").next()
        ImageIO.createImageInputStream(file).use { input ->
            try {
                reader.input = input
                val region = reader.read(0, reader.defaultReadParam.apply { sourceRegion = box })
                for (row in listOf(1023, 1024)) {
                    assertTrue(region.getRGB(0, row - box.y, box.width, 1, null, 0, box.width).distinct().size > 3)
                }
            } finally { reader.dispose() }
        }
    }

    @Test fun `labels avoid occupied screens and other labels at each scale and report no space`() {
        val exits = MapExits(listOf(MapExit(0, 3f, 1.5f, 1, "Wrecked Ship", false),
            MapExit(0, 3f, 2.5f, 1, "Brinstar", false), MapExit(0, 2.5f, 3f, 3, "Maridia", true)), false)
        for (cell in listOf(32, 40, 64, 256)) {
            val occupied = Rectangle(1, 1, 2, 2)
            val plan = layoutMapExits(exits, 0, cell, listOf(occupied))
            assertFalse(plan.incomplete)
            assertEquals(3, plan.labels.size)
            for (label in plan.labels) {
                assertFalse(label.box.intersects(Rectangle(cell, cell, 2 * cell, 2 * cell)))
                assertTrue(Rectangle(0, 0, cell * 64, cell * 32).contains(label.box))
                for (other in plan.labels - label) {
                    assertFalse(label.box.intersects(other.box))
                    assertFalse(other.leaders.any(label.box::intersectsLine))
                }
            }
        }
        val full = layoutMapExits(exits, 0, 32, listOf(Rectangle(0, 0, 64, 32)))
        assertTrue(full.incomplete)
        assertTrue(full.labels.isEmpty())
    }
}
