package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.asm.snapshotRoomForResize
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.LibraryBackgroundEdits
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.procgen.LevelGrid
import com.supermetroid.editor.procgen.TilesetProfile
import com.supermetroid.editor.rom.ProjectRoomExporter
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RoomReskinTest {
    private fun style(parser: RomParser, target: Int, donor: Int = 0): RoomReskinStyle {
        val graphics = TileGraphics(parser).also { assertTrue(it.loadTileset(target)) }
        return learnRoomReskinStyle(parser, target, graphics, donor)
    }

    @Test fun `background only preserves every terrain byte and exports matching shared graphics`() {
        val base = TestRomHelper.requireRomBytes()
        val parser = RomParser(base)
        val room = requireNotNull(parser.readRoomHeader(0x9E9F))
        val options = style(parser, room.tileset).backgrounds
        val choice = options.indexOfFirst { it.key.pointer != room.bgDataPtr }
        assertTrue(choice >= 0)
        val plan = requireNotNull(style(parser, room.tileset, choice).preview(room.roomId, null, backgroundOnly = true))
        assertEquals(0, plan.tileEdits)
        for (preview in plan.previews) {
            assertContentEquals(preview.before.level, preview.after.level)
            assertEquals(preview.before.room.tileset, preview.after.room.tileset)
            assertEquals(options[choice].key.pointer, preview.after.room.bgDataPtr)
        }
        val project = SmEditProject("fixture.sfc")
        project.rooms[project.roomKey(room.roomId)] = plan.change.after
        val output = base.copyOf(RomConstants.EXPANDED_ROM_SIZE).also { it.fill(0xFF.toByte(), base.size) }
        ProjectRoomExporter(project, parser, output).exportRooms()
        val built = RomParser(output)
        for ((before, after) in parser.parseRoomStatesWithData(room.roomId).zip(built.parseRoomStatesWithData(room.roomId))) {
            assertEquals(before.tileset, after.tileset)
            assertEquals(before.levelDataPtr, after.levelDataPtr)
            assertEquals(options[choice].key.pointer, after.bgDataPtr)
            assertContentEquals(parser.decompressLZ2(before.levelDataPtr), built.decompressLZ2(after.levelDataPtr))
        }
        assertFailsWith<IllegalArgumentException> {
            style(parser, 9).preview(room.roomId, null, backgroundOnly = true)
        }
    }

    @Test fun `retile only changes the visual bits and leaves BTS and embedded layer 2 byte exact`() {
        val level = byteArrayOf(
            8, 0, 0x31, 0x85.toByte(), 0x33, 0x0A, 0x54, 0x15, 0x61, 0xED.toByte(),
            0x07, 0, 0x92.toByte(), 0x40, 0x24, 0x03, 0x71, 0x06, 0x34, 0x01, 0x50, 0x01,
        )
        val graphics = TileGraphics(RomParser(ByteArray(RomConstants.ROM_SIZE)))
        val result = retileRoomLayout(level, 4, 1, TilesetProfile.synthetic(), graphics)
        assertEquals(listOf(0x8120, 0x00FF, 0x1120, 0xE120), result.edits.map { it.newBlockWord })
        assertTrue(result.edits.all { it.newBlockWord ushr 12 == it.oldBlockWord ushr 12 && it.newBts == it.oldBts })
        assertContentEquals(level.copyOfRange(10, level.size), result.data.copyOfRange(10, level.size))
        assertEquals(2, result.approximate)
    }

    @Test fun `trim follows signed extensions to door caps and bounds bad links`() {
        // The top-left block extends two cells right, then down to a door cap.
        // The remaining extensions form a cycle and an out-of-bounds link.
        val grid = requireNotNull(LevelGrid.parse(byteArrayOf(
            12, 0, 0, 0x50, 0, 0x50, 0, 0xD0.toByte(),
            0, 0x50, 0, 0x50, 0, 0xC0.toByte(),
            2, -2, 1, 1, -1, 0x41,
        ), 3, 2))
        assertEquals(9, grid.reskinRole(0, 0))
        assertEquals(9, grid.reskinRole(2, 1))
        assertEquals(8, grid.reskinRole(1, 0))
        assertEquals(8, grid.reskinRole(0, 1))
    }

    @Test fun `reskin builds both Morph Ball states and leaves every other room unchanged`() {
        val base = TestRomHelper.requireRomBytes()
        val parser = RomParser(base)
        val morph = requireNotNull(parser.readRoomHeader(0x9E9F))
        val editor = EditorState().apply {
            testMode = true
            initForProject(File("RoomReskinTest.smedit"), SmEditProject("fixture.sfc"))
            loadRoom(morph.roomId, parser, morph)
        }
        val project = editor.project
        val original = project.rooms.values.associate { it.roomId to snapshotRoomForResize(it) }
        val target = 9
        val plan = requireNotNull(style(parser, target).preview(morph.roomId, original[morph.roomId]))
        val preview = plan.previews.first()
        assertEquals(2, plan.previews.size)
        assertTrue(plan.tileEdits > 0)
        assertNotEquals(morph.bgDataPtr, preview.after.room.bgDataPtr)
        assertEquals(original, project.rooms.values.associateBy { it.roomId })

        val history = RoomReskinHistory(project, parser, plan.change)
        assertTrue(editor.applyRoomReskin(history, editor.editVersion), editor.statusMessage)
        assertEquals(target, editor.currentTilesetId)
        assertFalse(editor.undo(), "Canvas undo cannot remove the visual edits alone")
        assertTrue(editor.restoreRoomReskin(undo = true), editor.statusMessage)
        assertEquals(morph.tileset, editor.currentTilesetId)
        assertTrue(editor.restoreRoomReskin(undo = false), editor.statusMessage)

        val output = base.copyOf(RomConstants.EXPANDED_ROM_SIZE).also { it.fill(0xFF.toByte(), base.size) }
        val saved = Json.decodeFromString<SmEditProject>(Json.encodeToString(SmEditProject.serializer(), project))
        ProjectRoomExporter(saved, parser, output).exportRooms()
        val built = RomParser(output)
        val beforeStates = parser.parseRoomStatesWithData(morph.roomId)
        val afterStates = built.parseRoomStatesWithData(morph.roomId)
        assertEquals(beforeStates.size, afterStates.size)
        assertEquals(1, afterStates.map { it.levelDataPtr }.distinct().size, "Shared room states share the new layout")
        for (info in parser.roomCatalog.rooms) {
            val id = info.getRoomIdAsInt()
            if (id != morph.roomId) assertEquals(parser.parseRoomStatesWithData(id), built.parseRoomStatesWithData(id), info.name)
        }
        for ((before, after) in beforeStates.zip(afterStates)) {
            assertEquals(target, after.tileset)
            assertEquals(preview.after.room.bgDataPtr, after.bgDataPtr)
            assertEquals(preview.after.room.bgScrolling, after.bgScrolling)
            assertEquals(before.plmSetPtr, after.plmSetPtr)
            assertEquals(before.fxPtr, after.fxPtr)
            assertEquals(before.musicTrack, after.musicTrack)
            val oldLevel = parser.decompressLZ2(before.levelDataPtr)
            val builtLevel = built.decompressLZ2(after.levelDataPtr)
            val layer1Bytes = (oldLevel[0].toInt() and 255) or ((oldLevel[1].toInt() and 255) shl 8)
            assertContentEquals(oldLevel.copyOfRange(2 + layer1Bytes, oldLevel.size), builtLevel.copyOfRange(2 + layer1Bytes, builtLevel.size))
            for (offset in 3 until 2 + layer1Bytes step 2) {
                assertEquals(oldLevel[offset].toInt() and 0xF0, builtLevel[offset].toInt() and 0xF0)
            }
            assertContentEquals(preview.after.level, builtLevel)
        }

        project.rooms.getValue(project.roomKey(morph.roomId)).fxChange = com.supermetroid.editor.data.FxChange(fxType = 6)
        assertFalse(editor.restoreRoomReskin(undo = true), "Undo must preserve newer edits")
        assertEquals(target, editor.currentTilesetId)
    }

    @Test fun `Maridia via Crateria converges on direct Tourian across save and ROM export`() {
        val base = TestRomHelper.requireRomBytes()
        val parser = RomParser(base)
        // Exercise the same single-room planner against every supported Maridia layout.
        val ids = parser.roomCatalog.rooms.mapNotNull { info ->
            val room = parser.readRoomHeader(info.getRoomIdAsInt()) ?: return@mapNotNull null
            room.roomId.takeIf { room.area == 4 && !shouldSkipBulkBiomeRoom(info, room) }
        }
        fun reopen(plans: List<RoomReskinPlan>): SmEditProject {
            val project = SmEditProject("fixture.sfc")
            for (plan in plans) project.rooms[project.roomKey(plan.change.roomId)] = plan.change.after
            val encoded = SmEditProjectFormat.encode(project)
            assertTrue(encoded.contains("\"regionReskin\":true"), "Keep compatibility with saved reskins")
            return SmEditProjectFormat.decode(encoded)
        }
        val crateria = style(parser, 0)
        val tourian = style(parser, 13)
        val via = reopen(ids.map { requireNotNull(crateria.preview(it, null)) })
        val direct = ids.map { requireNotNull(tourian.preview(it, null)) }
        val repeat = ids.map { requireNotNull(tourian.preview(it, via.rooms.getValue(via.roomKey(it)))) }
        assertEquals(43, direct.size)
        assertEquals(46, direct.sumOf { it.previews.size })
        val output = base.copyOf(RomConstants.EXPANDED_ROM_SIZE).also { it.fill(0xFF.toByte(), base.size) }
        ProjectRoomExporter(reopen(repeat), parser, output).exportRooms()
        val built = RomParser(output)
        val graphics = TileGraphics(parser).also { assertTrue(it.loadTileset(13)) }
        for ((room, repeated) in direct.zip(repeat)) {
            val id = room.change.roomId
            val original = parser.parseRoomStatesWithData(id)
            val exported = built.parseRoomStatesWithData(id)
            assertEquals(original.size, exported.size, room.name)
            assertEquals(original.size, room.previews.size, room.name)
            assertEquals(room.previews.size, repeated.previews.size)
            for ((i, preview) in room.previews.withIndex()) {
                val context = "${room.name} state $i"
                val after = preview.after
                val state = exported[i]
                assertEquals(13, state.tileset, context)
                assertEquals(after.room.bgDataPtr, state.bgDataPtr, context)
                assertEquals(after.room.bgScrolling, state.bgScrolling, context)
                assertEquals(original[i].plmSetPtr, state.plmSetPtr, context)
                assertFalse(repeated.previews[i].retainedBackground, context)
                assertContentEquals(after.level, repeated.previews[i].after.level, context)
                val old = parser.decompressLZ2(original[i].levelDataPtr)
                val data = built.decompressLZ2(state.levelDataPtr)
                assertContentEquals(after.level, data, context)
                val bytes = (old[0].toInt() and 255) or ((old[1].toInt() and 255) shl 8)
                assertContentEquals(old.copyOfRange(2 + bytes, old.size), data.copyOfRange(2 + bytes, data.size), context)
                for (offset in 3 until 2 + bytes step 2) {
                    assertEquals(old[offset].toInt() and 0xF0, data[offset].toInt() and 0xF0, context)
                }
                val grid = requireNotNull(LevelGrid.parse(data, after.room.width * 16, after.room.height * 16))
                for (y in 0 until grid.height) for (x in 0 until grid.width) {
                    val index = grid.word(x, y) and 0x3FF
                    assertFalse(graphics.isPlaceholderMetatile(index), context)
                    if (grid.isSand(x, y) || grid.type(x, y) == 0xA && grid.bts(x, y) == 0x0F) {
                        assertTrue(index != 0x44 && index != 0xFF, "Invisible sand or breakable passage in $context")
                    }
                }
            }
        }
        assertEquals(2, direct.single { it.name == "Shaktool Room" }.previews.map { it.label }.distinct().size)
    }

    @Test fun `alternate styles keep authored shared tiles, library choices and embedded backgrounds`() {
        val parser = TestRomHelper.requireRomParser()
        val first = style(parser, 0)
        val models = listOf(0xDA2B, 0xD9FE, 0xD54D, 0xCF54, 0xD9AA).associateWith {
            requireNotNull(first.preview(it, null)).change.after
        }
        val manual = models.getValue(0xDA2B).states.single()
        val pointer = requireNotNull(manual.libraryBackgroundPointer)
        assertEquals(pointer, manual.reskinBackgroundPointer)
        manual.reskinBackgroundPointer = null // A legacy choice has no evidence of automatic assignment.
        models.getValue(0xD9FE).states.single().libraryBackgroundPointer = 0
        models.getValue(0xD54D).states.single().libraryBackgroundEdits = LibraryBackgroundEdits(pointer, 32, 32, mapOf(0 to 1))
        val embedded = models.getValue(0xCF54)
        val resource = embedded.states.single().resources.level
        embedded.levelResourceOperations.getValue(resource).add(EditOperation("Paint", listOf(
            TileEdit(0, 0, 0x8044, 0x809E), TileEdit(0, 0, 0, 0x32, layer = TILE_EDIT_LAYER_2),
        )))
        val alternate = style(parser, 13, donor = 1)
        val previews = models.mapValues { (id, room) -> requireNotNull(alternate.preview(id, room)).previews.single() }
        assertEquals(pointer, previews.getValue(0xDA2B).after.room.bgDataPtr)
        assertEquals(0, previews.getValue(0xD9FE).after.room.bgDataPtr)
        assertEquals(pointer, previews.getValue(0xD54D).after.backgroundEdits?.sourcePointer)
        assertEquals(pointer, previews.getValue(0xCF54).after.room.bgDataPtr)
        assertEquals(0x809E, LevelGrid.parse(previews.getValue(0xCF54).after.level, 16, 16)?.word(0, 0))
        assertEquals(4, previews.values.count { it.retainedBackground })
        assertNotEquals(alternate.backgrounds.first().key.pointer, alternate.backgrounds[1].key.pointer)
        assertEquals(alternate.backgrounds[1].key.pointer, previews.getValue(0xD9AA).after.room.bgDataPtr)
        assertFalse(previews.getValue(0xD9AA).retainedBackground)
        val applied = requireNotNull(alternate.preview(0xD9AA, models.getValue(0xD9AA))).change.after
        assertEquals(null, alternate.preview(0xD9AA, applied), "Identical styles should have no effect")
        val default = style(parser, 13)
        val changed = requireNotNull(default.preview(0xD9AA, applied)).previews.single()
        assertEquals(default.backgrounds.first().key.pointer, changed.after.room.bgDataPtr)
        assertFalse(changed.after.level.contentEquals(previews.getValue(0xD9AA).after.level))
        assertEquals(null, default.preview(0xDCB1, null), "Native Tourian rooms stay untouched")
    }

    @Test fun `a manual background clear and its undo retain ownership across a reskin`() {
        val parser = TestRomHelper.requireRomParser()
        val id = 0xCF54
        val editor = EditorState().apply {
            testMode = true
            initForProject(File("RoomReskinTest.smedit"), SmEditProject("fixture.sfc"))
            loadRoom(id, parser, requireNotNull(parser.readRoomHeader(id)))
        }
        val before = editor.project.rooms[editor.project.roomKey(id)]?.let(::snapshotRoomForResize)
        val change = requireNotNull(style(parser, 1).preview(id, before)).change
        assertTrue(editor.applyRoomReskin(RoomReskinHistory(editor.project, parser, change), editor.editVersion))
        fun state() = editor.project.rooms.getValue(editor.project.roomKey(id)).states.single()
        val donor = requireNotNull(state().reskinBackgroundPointer)
        assertTrue(editor.selectLibraryBackground(0, parser))
        assertEquals(0, state().libraryBackgroundPointer)
        assertEquals(null, state().reskinBackgroundPointer)
        assertTrue(editor.undo())
        assertEquals(donor, state().libraryBackgroundPointer)
        assertEquals(donor, state().reskinBackgroundPointer)
        assertTrue(editor.redo())
        val repeated = requireNotNull(style(parser, 13).preview(id, editor.project.rooms[editor.project.roomKey(id)]))
        assertEquals(0, repeated.previews.single().after.room.bgDataPtr)
    }

    @Test fun `reskin rejects unsupported rooms and mismatched snapshots`() {
        val parser = TestRomHelper.requireRomParser()
        val style = style(parser, 9)
        val moved = RoomEdits(0x9E9F, roomHeaderChange = com.supermetroid.editor.data.RoomHeaderChange(area = 0))
        val owned = RoomEdits(0x91F8, asmLayoutSourceVersion = 1)
        assertEquals(0, style.preview(moved.roomId, moved)?.previews?.first()?.after?.room?.area)
        assertFailsWith<IllegalArgumentException> { style.preview(owned.roomId, moved) }
        assertTrue(assertFailsWith<IllegalArgumentException> { style.preview(owned.roomId, owned) }
            .message.orEmpty().contains("owned by ASM"))
        val boss = parser.roomCatalog.rooms.single { it.name == "Draygon's Room" }
        assertFailsWith<IllegalArgumentException> { style.preview(boss.getRoomIdAsInt(), null) }
    }

    @Test fun `reskin history stays with its room and a stale preview cannot apply after navigation`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            initForProject(File("RoomReskinTest.smedit"), SmEditProject("fixture.sfc"))
        }
        val style = style(parser, 13)
        val a = 0xD9AA
        val b = 0xD54D
        fun load(id: Int) = editor.loadRoom(id, parser, requireNotNull(parser.readRoomHeader(id)))
        fun preview(id: Int): RoomReskinHistory {
            val room = editor.project.rooms[editor.project.roomKey(id)]?.let(::snapshotRoomForResize)
            return RoomReskinHistory(editor.project, parser, requireNotNull(style.preview(id, room)).change)
        }
        load(a)
        val first = preview(a)
        val version = editor.editVersion
        load(b)
        assertFalse(editor.applyRoomReskin(first, version))
        assertFalse(editor.applyRoomReskin(first, editor.editVersion))
        assertTrue(editor.project.rooms.values.none { it.hasEdits })
        assertTrue(editor.applyRoomReskin(preview(b), editor.editVersion), editor.statusMessage)
        val bApplied = snapshotRoomForResize(editor.project.rooms.getValue(editor.project.roomKey(b)))
        load(a)
        assertFalse(editor.restoreRoomReskin(undo = true))
        assertTrue(editor.applyRoomReskin(preview(a), editor.editVersion), editor.statusMessage)
        load(b)
        assertTrue(editor.restoreRoomReskin(undo = true), editor.statusMessage)
        assertNotEquals(13, editor.currentTilesetId)
        load(a)
        assertEquals(13, editor.currentTilesetId)
        assertFalse(editor.restoreRoomReskin(undo = false))
        assertTrue(editor.restoreRoomReskin(undo = true), editor.statusMessage)
        load(b)
        assertTrue(editor.restoreRoomReskin(undo = false), editor.statusMessage)
        assertEquals(bApplied, editor.project.rooms[editor.project.roomKey(b)])
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun `Generate previews the active room and applies only that room`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            loadRoom(0x9E9F, parser, requireNotNull(parser.readRoomHeader(0x9E9F)))
        }
        withHeadlessComposeScene(Constraints(maxWidth = 900, maxHeight = 830), content = {
            MaterialTheme {
                BiomeGeneratorPanel(editor, parser, parser.roomCatalog.rooms)
            }
        }) { scene, render ->
            fun nodes(root: SemanticsNode): List<SemanticsNode> = listOf(root) + root.children.flatMap(::nodes)
            fun allNodes() = scene.roots.flatMap { nodes(it.semanticsOwner.unmergedRootSemanticsNode) }
            suspend fun click(label: Regex) {
                val button = awaitComposeValue(render, "Missing $label") {
                    allNodes().firstOrNull { node ->
                        node.config.contains(SemanticsActions.OnClick) && !node.config.contains(SemanticsProperties.Disabled) &&
                            nodes(node).any { child -> child.config.getOrNull(SemanticsProperties.Text).orEmpty().any { label.matches(it.text) } }
                    }
                }
                assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            fun hasText(label: String) = allNodes().any { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
            }
            assertTrue(hasText("Experimental"))
            click(Regex("Reskin room…"))
            assertFalse(hasText("Select all"))
            assertTrue(hasText("Choose tileset…"))
            editor.loadRoom(0xCF54, parser, requireNotNull(parser.readRoomHeader(0xCF54)))
            render()
            assertFalse(hasText("Apply to this room"), "Leaving the room closes its preview")
            editor.loadRoom(0x9E9F, parser, requireNotNull(parser.readRoomHeader(0x9E9F)))
            render()
            click(Regex("Reskin room…"))
            click(Regex("Choose tileset…"))
            click(Regex("Heated Norfair · 9"))
            val image = awaitComposeValue(render, "Missing before/after images for the selected room") {
                allNodes().firstOrNull { "After reskin" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            }
            assertTrue(allNodes().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty()
                .any { it.text.startsWith("Applies to 2 states in this room") } })
            assertNotEquals(9, editor.currentTilesetId, "Preview is read-only")
            assertTrue(image.config[SemanticsActions.OnClick].action!!.invoke())
            click(Regex("Show original"))
            click(Regex("Back to comparison"))
            click(Regex("Hide background"))
            click(Regex("Show background"))
            click(Regex("Apply to this room"))
            assertEquals(9, editor.currentTilesetId)
            assertEquals(listOf(0x9E9F), editor.project.rooms.values.filter { it.hasEdits }.map { it.roomId })
            click(Regex("Reskin room…"))
            click(Regex("Undo reskin"))
            assertNotEquals(9, editor.currentTilesetId)
            click(Regex("Redo reskin"))
            assertEquals(9, editor.currentTilesetId)
        }
    }
}
