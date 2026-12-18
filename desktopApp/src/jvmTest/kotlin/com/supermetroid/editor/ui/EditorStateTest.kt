package com.supermetroid.editor.ui

import com.supermetroid.editor.data.CustomItemDef
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.PatternCell
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.StateDataChange
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TilePattern
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.procgen.LearnedRoomProposal
import com.supermetroid.editor.procgen.LearnedRoomProposalGenerator
import com.supermetroid.editor.procgen.LearnedRoomProposalSource
import com.supermetroid.editor.rom.EnemySpriteGraphics
import com.supermetroid.editor.rom.ProjectRoomExporter
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.projectRoomStateCondition
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Nested
import java.io.File

class EditorStateTest {

    private lateinit var state: EditorState

    @BeforeEach
    fun setUp() {
        state = EditorState()
        state.testMode = true
        state.initTestLevel(blocksWide = 4, blocksTall = 4)
    }

    private fun writeWord(bx: Int, by: Int, word: Int) {
        val data = state.workingLevelData!!
        val idx = by * 4 + bx
        val offset = 2 + idx * 2
        data[offset] = (word and 0xFF).toByte()
        data[offset + 1] = ((word shr 8) and 0xFF).toByte()
    }

    @Test
    fun `pristine intro manager adopts loaded ROM text and cinematic sprite sources`() {
        val parser = TestRomHelper.loadRomParser() ?: return
        val expectedPages = com.supermetroid.editor.rom.TextData.readAllText(parser.getRomData())
            .filter { it.category == com.supermetroid.editor.rom.TextCategory.INTRO_STORY }
            .take(6)

        assertTrue(state.initializeIntroSequenceFromRomIfPristine(parser))
        assertEquals(expectedPages.map { it.text }, state.project.introSequence.scenes.map { it.text })
        assertEquals((1..6).map { "Story frame $it" }, state.project.introSequence.scenes.map { it.name })
        state.project.introSequence.scenes.forEachIndexed { index, scene ->
            assertEquals(com.supermetroid.editor.rom.IntroRomImageResolver.defaultForScene(index), scene.imageSource)
            assertEquals(60, scene.postRevealInputDelayFrames)
            assertEquals(com.supermetroid.editor.data.IntroVignetteTiming.NATIVE, scene.vignetteTiming)
        }

        val first = state.project.introSequence.scenes.first()
        state.updateIntroScene(first.id) { it.name = "CUSTOM" }
        assertFalse(state.initializeIntroSequenceFromRomIfPristine(parser))
        assertEquals("CUSTOM", state.project.introSequence.scenes.first().name)
    }

    @Test
    fun `intro sequence edits share normal undo and redo history`() {
        val scene = state.project.introSequence.scenes.single()
        val original = scene.text

        assertTrue(state.updateIntroScene(scene.id) { it.text = "A NEW INTRO" })
        assertEquals("A NEW INTRO", state.project.introSequence.scenes.single().text)
        assertTrue(state.undo())
        assertEquals(original, state.project.introSequence.scenes.single().text)
        assertTrue(state.redo())
        assertEquals("A NEW INTRO", state.project.introSequence.scenes.single().text)
    }

    @Test
    fun `restore intro defaults clears scene assets and remains undoable`() {
        val first = state.project.introSequence.scenes.single()
        state.updateIntroScene(first.id) {
            it.text = "CUSTOM"
            it.imagePngBase64 = "custom-image"
            it.layout = com.supermetroid.editor.data.IntroSceneLayout.IMAGE_ONLY
        }
        state.addIntroScene(first.id)

        assertTrue(state.restoreIntroSequenceDefaults())
        assertEquals(1, state.project.introSequence.scenes.size)
        assertTrue(state.project.introSequence.scenes.single().imagePngBase64.isBlank())
        assertEquals(com.supermetroid.editor.data.IntroSceneLayout.TEXT_ONLY, state.project.introSequence.scenes.single().layout)

        assertTrue(state.undo())
        assertEquals(2, state.project.introSequence.scenes.size)
        assertEquals("custom-image", state.project.introSequence.scenes.first().imagePngBase64)
    }

    private fun writeBts(bx: Int, by: Int, bts: Int) {
        val data = state.workingLevelData!!
        val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        val idx = by * 4 + bx
        data[2 + layer1Size + idx] = bts.toByte()
    }

    private fun writeLayer2Word(bx: Int, by: Int, word: Int) {
        val data = state.workingLevelData!!
        val totalTiles = 4 * 4
        val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        val idx = by * 4 + bx
        val offset = 2 + layer1Size + totalTiles + idx * 2
        data[offset] = (word and 0xFF).toByte()
        data[offset + 1] = ((word shr 8) and 0xFF).toByte()
    }

    @Test
    fun `background build progress returns to caller without requiring Main dispatcher`() = runBlocking {
        val callerThread = Thread.currentThread()
        val callbackThreads = mutableListOf<Thread>()
        val messages = mutableListOf<String>()

        val result = runBackgroundBuildWithProgress(
            onProgress = { message ->
                callbackThreads += Thread.currentThread()
                messages += message
            },
        ) { report ->
            report("Compile")
            report("Patch")
            42
        }

        assertEquals(42, result)
        assertEquals(listOf("Compile", "Patch"), messages)
        assertTrue(callbackThreads.isNotEmpty())
        assertTrue(callbackThreads.all { it == callerThread })
    }

    @Nested
    inner class ProjectLifecycle {
        @Test
        fun `loading a new ROM clears transient editing state from the previous ROM`() {
            state.setBrushForTest(TileBrush.single(0x09D, blockType = 0x8, bts = 1))
            state.beginFloatingSelectionFromBrushAt(2, 2)
            state.activeTool = EditorTool.PAINT
            state.mapSelStart = 0 to 0
            state.mapSelEnd = 1 to 1
            state.updateHover(1, 1)
            writeWord(0, 0, 0x8063)
            state.setTileProperties(0, 0, blockType = 0xA, bts = 0)

            assertNotNull(state.brush)
            assertNotNull(state.floatingSelection)
            assertTrue(state.metatileBlockTypePresets.isNotEmpty())
            assertTrue(state.undoStack.isNotEmpty())

            state.initForReadOnlyRom("/tmp/expanded-readonly.smc")

            assertNull(state.brush)
            assertEquals(EditorTool.SELECT, state.activeTool)
            assertNull(state.mapSelStart)
            assertNull(state.mapSelEnd)
            assertNull(state.floatingSelection)
            assertEquals(-1, state.hoverBlockX)
            assertEquals(-1, state.hoverBlockY)
            assertEquals(0, state.hoverTileWord)
            assertTrue(state.metatileBlockTypePresets.isEmpty())
            assertTrue(state.undoStack.isEmpty())
            assertTrue(state.redoStack.isEmpty())
            assertNull(state.workingLevelData)
            assertNull(state.originalLevelData)
            assertEquals(0, state.workingBlocksWide)
            assertEquals(0, state.workingBlocksTall)
            assertEquals(0, state.currentRoomId)
        }
    }

    @Nested
    inner class PatchDependencies {
        @Test
        fun `cannot disable the last patch that owns a placed custom item`() {
            val patch = SmPatch(
                id = "spider",
                name = "Spider Ball — Hold Aim Down",
                enabled = true,
                customItems = mutableListOf(
                    CustomItemDef(
                        id = "spider_ball",
                        name = "Spider Ball",
                        shortLabel = "SP",
                        visiblePlmId = 0xF200,
                    )
                ),
            )
            state.project.patches += patch
            state.project.getOrCreateRoom(0x91F8).plmChanges +=
                PlmChange("add", 0xF200, 71, 55, 0x53)

            state.togglePatch(patch.id)

            assertTrue(patch.enabled)
            assertTrue(state.statusMessage.contains("Cannot disable"))
            assertTrue(state.statusMessage.contains("PLM \$F200"))
        }
    }

    @Test
    fun `restore ROM door connection removes just that override and round trips history`() {
        val parser = TestRomHelper.requireRomParser()
        val landingSite = 0x91F8
        val room = requireNotNull(parser.readRoomHeader(landingSite))
        state.loadRoom(landingSite, parser, room)
        val original = state.doorEntries[0]
        assertEquals(0x92FD, original.destRoomPtr)
        val shortcut = original.copy(destRoomPtr = 0xB32E, bitflag = 0x0540, doorCapCode = 0x060E, screenX = 0)
        val otherDoor = state.doorEntries[1].copy(distFromDoor = 0x1234)
        state.updateDoor(0, shortcut)
        state.updateDoor(1, otherDoor)

        assertTrue(state.hasDoorRomOverride(0))
        assertTrue(state.restoreDoorRomDefault(0, shortcut))
        assertEquals(original, state.doorEntries[0])
        assertEquals(otherDoor, state.doorEntries[1])
        assertEquals(listOf(1), state.project.getOrCreateRoom(landingSite).doorChanges.map { it.doorIndex })
        assertFalse(state.hasDoorRomOverride(0))

        assertTrue(state.undo())
        assertEquals(shortcut, state.doorEntries[0])
        assertTrue(state.redo())
        assertEquals(original, state.doorEntries[0])
        assertEquals(otherDoor, state.doorEntries[1])
        val build = requireNotNull(RomExporter(state.project.copy(romPath = "base.sfc"), parser).build())
        val exported = RomParser(build.resultRom).parseDoorList(room.doorOut)
        assertEquals(original, exported[0])
        assertEquals(otherDoor, exported[1])
    }

    @Nested
    inner class DoorCapEditing {
        @Test
        fun `restore ROM default clears recolor history and remains undoable`() {
            val parser = TestRomHelper.loadRomParser() ?: return
            val room = parser.readRoomHeader(0x91F8) ?: return
            state.loadRoom(0x91F8, parser, room)
            val native = state.workingPlms.single {
                RomParser.isDoorCapPlm(it.id) && it.x == 0x8E && it.y == 0x46
            }

            val edits = state.project.getOrCreateRoom(0x91F8)
            edits.plmChanges += PlmChange("remove", native.id, native.x, native.y, native.param)
            edits.plmChanges += PlmChange("add", 0xC85A, native.x, native.y, native.param)
            state.loadRoom(0x91F8, parser, room)
            val effectiveCap = state.workingPlms.single {
                it.id == 0xC85A && it.x == native.x && it.y == native.y
            }
            assertTrue(state.hasDoorCapRomOverride(effectiveCap))

            assertTrue(state.restoreDoorCapRomDefault(effectiveCap))
            assertFalse((edits.plmChanges + edits.states.flatMap { it.plmChanges }).any {
                it.x == native.x && it.y == native.y && RomParser.isDoorCapPlm(it.plmId)
            })
            assertTrue(native in state.workingPlms)

            assertTrue(state.undo())
            assertTrue(state.hasDoorCapRomOverride(effectiveCap))
            assertTrue(state.redo())
            assertFalse(state.hasDoorCapRomOverride(native))
            assertTrue(native in state.workingPlms)
        }

        @Test
        fun `recoloring from a cap sub-tile preserves its anchor and replaces the old cap`() {
            state.addPlm(0xC85A, 1, 0, 0) // Yellow Left, vertically spans y=0..3.

            state.addPlm(0xC8A2, 1, 1, 0) // Blue Left selected from the second visible tile.

            val caps = state.workingPlms.filter { RomParser.isDoorCapPlm(it.id) }
            assertEquals(1, caps.size)
            assertEquals(0xC8A2, caps.single().id)
            assertEquals(1, caps.single().x)
            assertEquals(0, caps.single().y)
            val changes = state.project.getOrCreateRoom(state.currentRoomId).plmChanges
            assertTrue(changes.any { it.action == "remove" && it.plmId == 0xC85A && it.x == 1 && it.y == 0 })
            assertTrue(changes.any { it.action == "add" && it.plmId == 0xC8A2 && it.x == 1 && it.y == 0 })
        }

        @Test
        fun `nearby right-edge doorway supplies canonical cap anchor and repairs a shifted cap`() {
            state.initTestLevel(blocksWide = 16, blocksTall = 16)
            state.addPlm(0xC85A, 14, 5, 0) // Legacy shifted Yellow Left cap.
            for (y in 4..7) state.setTileProperties(15, y, blockType = 0x9, bts = 0)

            val suggested = state.suggestedDoorCapPlacement(15, 4)
            assertNotNull(suggested)
            assertEquals("Left", suggested!!.direction)
            assertEquals(14, suggested.anchorX)
            assertEquals(4, suggested.anchorY)
            assertTrue(suggested.snappedToDoorway)

            // Select the actual doorway, not the malformed cap artwork.
            state.addPlm(0xC8A2, 15, 4, 0)

            val caps = state.workingPlms.filter { RomParser.isDoorCapPlm(it.id) }
            assertEquals(1, caps.size)
            assertEquals(0xC8A2, caps.single().id)
            assertEquals(14, caps.single().x)
            assertEquals(4, caps.single().y)
            val changes = state.project.getOrCreateRoom(state.currentRoomId).plmChanges
            assertTrue(changes.any { it.action == "remove" && it.plmId == 0xC85A && it.x == 14 && it.y == 5 })
            assertTrue(changes.any { it.action == "add" && it.plmId == 0xC8A2 && it.x == 14 && it.y == 4 })
        }

        @Test
        fun `top-edge doorway places horizontal cap two tiles inward`() {
            state.initTestLevel(blocksWide = 16, blocksTall = 16)
            for (x in 4..7) state.setTileProperties(x, 0, blockType = 0x9, bts = 0)

            val suggested = state.suggestedDoorCapPlacement(5, 0)
            assertNotNull(suggested)
            assertEquals("Down", suggested!!.direction)
            assertEquals(4, suggested.anchorX)
            assertEquals(2, suggested.anchorY)

            state.addPlm(0xC8B4, 5, 0, 0)
            val cap = state.workingPlms.single { RomParser.isDoorCapPlm(it.id) }
            assertEquals(4, cap.x)
            assertEquals(2, cap.y)
        }
    }

    @Nested
    inner class ItemStateScopes {
        private fun loadLandingSite(): Pair<RomParser, com.supermetroid.editor.data.Room>? {
            val parser = TestRomHelper.loadRomParser() ?: return null
            val room = parser.readRoomHeader(0x91F8) ?: return null
            state.loadRoom(0x91F8, parser, room)
            return parser to room
        }

        private fun emptyItemCoordinate(parser: RomParser): Pair<Int, Int> {
            val occupied = parser.parseRoomStatesWithData(0x91F8)
                .flatMap { parser.parsePlmSet(it.plmSetPtr) }
                .filter { RomParser.isItemPlm(it.id) }
                .map { it.x to it.y }
                .toSet()
            return (1 until 32).asSequence()
                .flatMap { y -> (1 until 64).asSequence().map { x -> x to y } }
                .first { it !in occupied }
        }

        @Test
        fun `all states item is room wide undoable and inherited by a later condition`() {
            val (parser) = loadLandingSite() ?: return
            val (x, y) = emptyItemCoordinate(parser)
            val item = RomParser.ITEM_DEFS.first()
            state.selectItemEditScope(ItemStateScope.ALL_STATES)

            state.addPlm(item.visibleId, x, y, 0)

            val roomEdits = state.project.getOrCreateRoom(0x91F8)
            val added = roomEdits.plmChanges.last { it.action == "add" && it.x == x && it.y == y }
            assertEquals(item.visibleId, added.plmId)
            assertTrue(roomEdits.states.all { branch ->
                branch.plmChanges.none { it.action == "add" && it.x == x && it.y == y }
            })
            assertEquals(ItemStateScope.ALL_STATES, state.configuredItemScope(
                state.workingPlms.single { it.id == item.visibleId && it.x == x && it.y == y },
            ))

            assertTrue(state.undo())
            assertFalse(state.workingPlms.any { it.id == item.visibleId && it.x == x && it.y == y })
            assertTrue(state.redo())
            assertTrue(state.workingPlms.any { it.id == item.visibleId && it.x == x && it.y == y })

            val template = roomEdits.states.last()
            val newStateId = state.addRoomState(
                template.id,
                projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0x3F),
                parser,
            )
            assertTrue(roomEdits.states.first { it.id == newStateId }.plmChanges.none {
                it.action == "add" && it.x == x && it.y == y
            })
            state.switchRoomState(newStateId, parser)
            assertTrue(state.workingPlms.any {
                it.id == item.visibleId && it.x == x && it.y == y && it.param == added.param
            })
        }

        @Test
        fun `this state item remains on selected branch`() {
            val (parser) = loadLandingSite() ?: return
            val (x, y) = emptyItemCoordinate(parser)
            val item = RomParser.ITEM_DEFS.first()
            state.selectItemEditScope(ItemStateScope.THIS_STATE)

            state.addPlm(item.visibleId, x, y, 0)

            val roomEdits = state.project.getOrCreateRoom(0x91F8)
            val selected = roomEdits.states.first { it.sourceStateIndex == state.currentStateIndex }
            assertTrue(roomEdits.plmChanges.none { it.action == "add" && it.x == x && it.y == y })
            assertTrue(selected.plmChanges.any {
                it.action == "add" && it.plmId == item.visibleId && it.x == x && it.y == y
            })
        }

        @Test
        fun `existing state item can be promoted without changing its collection bit`() {
            val (parser) = loadLandingSite() ?: return
            val (x, y) = emptyItemCoordinate(parser)
            val item = RomParser.ITEM_DEFS.first()
            state.selectItemEditScope(ItemStateScope.THIS_STATE)
            state.addPlm(item.visibleId, x, y, 0)
            val placed = state.workingPlms.single { it.id == item.visibleId && it.x == x && it.y == y }

            state.applyItemToAllStates(placed)

            val roomEdits = state.project.getOrCreateRoom(0x91F8)
            assertTrue(roomEdits.states.all { branch ->
                branch.plmChanges.none { it.x == x && it.y == y }
            })
            assertTrue(roomEdits.plmChanges.any {
                it.action == "add" && it.plmId == item.visibleId &&
                    it.x == x && it.y == y && it.param == placed.param
            })
            for (branch in roomEdits.states) {
                state.switchRoomState(branch.id, parser)
                assertTrue(state.workingPlms.any {
                    it.id == item.visibleId && it.x == x && it.y == y && it.param == placed.param
                })
            }
        }

        @Test
        fun `all states removal is durable and undoable`() {
            val (parser) = loadLandingSite() ?: return
            val (x, y) = emptyItemCoordinate(parser)
            val item = RomParser.ITEM_DEFS.first()
            state.selectItemEditScope(ItemStateScope.ALL_STATES)
            state.addPlm(item.visibleId, x, y, 0)
            val placed = state.workingPlms.single { it.id == item.visibleId && it.x == x && it.y == y }

            state.removePlm(x, y, item.visibleId)

            assertFalse(state.workingPlms.any { it.id == item.visibleId && it.x == x && it.y == y })
            assertTrue(state.project.getOrCreateRoom(0x91F8).plmChanges.any {
                it.action == "remove" && it.plmId == item.visibleId && it.x == x && it.y == y
            })
            assertTrue(state.undo())
            assertTrue(state.workingPlms.any {
                it.id == item.visibleId && it.x == x && it.y == y && it.param == placed.param
            })
            assertTrue(state.redo())
            assertFalse(state.workingPlms.any { it.id == item.visibleId && it.x == x && it.y == y })
        }

        @Test
        fun `all states placement rejects a different item occupying one branch`() {
            val (parser) = loadLandingSite() ?: return
            val states = parser.parseRoomStatesWithData(0x91F8)
            val existing = states.asSequence()
                .flatMap { parser.parsePlmSet(it.plmSetPtr).asSequence() }
                .firstOrNull { RomParser.isItemPlm(it.id) } ?: return
            val replacement = RomParser.ITEM_DEFS.firstOrNull {
                it.name != RomParser.itemNameForPlm(existing.id)
            } ?: return
            state.selectItemEditScope(ItemStateScope.ALL_STATES)

            state.addPlm(replacement.visibleId, existing.x, existing.y, 0)

            val roomEdits = state.project.getOrCreateRoom(0x91F8)
            assertTrue(roomEdits.plmChanges.none {
                it.action == "add" && it.x == existing.x && it.y == existing.y
            })
            assertTrue(state.statusMessage.contains("already occupies that item position"))
        }
    }

    @Nested
    inner class Layer2Editing {
        @Test
        fun `Double Chamber layer 2 paint undo replay and export leave BTS intact`() {
            val parser = TestRomHelper.requireRomParser()
            val room = requireNotNull(parser.readRoomHeader(0xADAD))
            state.loadRoom(room.roomId, parser, room)
            state.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            val original = requireNotNull(state.workingLevelData).copyOf()
            assertEquals(0x03C1, state.readLayer2BlockWord(0, 0))

            state.activeRoomLayer = RoomEditLayer.LAYER2
            state.setBrushForTest(TileBrush.single(0x123).copy(hFlip = true))
            state.beginStroke()
            assertTrue(state.paintAt(0, 0))
            state.endStroke()

            val expected = original.copyOf().also {
                it[0x2402] = 0x23
                it[0x2403] = 0x05
            }
            assertArrayEquals(expected, state.workingLevelData)
            assertTrue(state.undo())
            assertArrayEquals(original, state.workingLevelData)
            assertTrue(state.redo())
            assertArrayEquals(expected, state.workingLevelData)

            state.loadRoom(room.roomId, parser, room)
            assertArrayEquals(expected, state.workingLevelData)
            val rom = parser.copyRomData()
            ProjectRoomExporter(state.project, parser, rom).exportRooms()
            val exported = RomParser(rom)
            val exportedRoom = requireNotNull(exported.readRoomHeader(room.roomId))
            assertArrayEquals(expected, exported.decompressLZ2(exportedRoom.levelDataPtr))
        }

        @Test
        fun `nonzero parallax motion does not hide embedded layer 2`() {
            state.initTestLevel(blocksWide = 4, blocksTall = 4, includeLayer2 = true)
            state.setStateDataChange(StateDataChange(bgScrolling = 0x00C0))

            assertTrue(state.canEditEmbeddedLayer2())
            state.activeRoomLayer = RoomEditLayer.LAYER2
            state.setBrushForTest(TileBrush.single(0x155))
            state.beginStroke()
            assertTrue(state.paintAt(0, 0))
            state.endStroke()
            assertEquals(0x0155, state.readLayer2BlockWord(0, 0))
        }

        @Test
        fun `paint edits embedded layer 2 without changing layer 1`() {
            state.initTestLevel(blocksWide = 4, blocksTall = 4, includeLayer2 = true)
            writeWord(0, 0, 0x8001)
            writeLayer2Word(0, 0, 0x0020)

            state.activeRoomLayer = RoomEditLayer.LAYER2
            state.setBrushForTest(TileBrush.single(0x123).copy(hFlip = true, vFlip = true))
            state.beginStroke()
            assertTrue(state.paintAt(0, 0))
            state.endStroke()

            assertEquals(0x0D23, state.readLayer2BlockWord(0, 0))
            assertEquals(0x8001, state.readBlockWord(0, 0))
            val edit = state.undoStack.last().edits.single()
            assertEquals(TILE_EDIT_LAYER_2, edit.layer)
            assertEquals(0x0020, edit.oldBlockWord)
            assertEquals(0x0D23, edit.newBlockWord)
        }

        @Test
        fun `undo redo and sample use embedded layer 2 words`() {
            state.initTestLevel(blocksWide = 4, blocksTall = 4, includeLayer2 = true)
            writeLayer2Word(1, 0, 0x0456)

            state.activeRoomLayer = RoomEditLayer.LAYER2
            state.setBrushForTest(TileBrush.single(0x077))
            state.beginStroke()
            assertTrue(state.paintAt(1, 0))
            state.endStroke()
            assertEquals(0x0077, state.readLayer2BlockWord(1, 0))

            assertTrue(state.undo())
            assertEquals(0x0456, state.readLayer2BlockWord(1, 0))
            assertTrue(state.redo())
            assertEquals(0x0077, state.readLayer2BlockWord(1, 0))

            state.sampleTile(1, 0)
            assertEquals(0x077, state.brush!!.primaryIndex)
            assertEquals(0x8, state.brush!!.blockType)
        }
    }

    @Nested
    inner class SelectionErase {
        @Test
        fun `erase selection clears layer 1 as one undoable operation`() {
            for (y in 1..2) for (x in 1..2) {
                writeWord(x, y, 0xA100 + y * 4 + x)
                writeBts(x, y, 0x20 + y * 4 + x)
            }
            writeWord(3, 3, 0x8123)
            state.mapSelStart = 2 to 2
            state.mapSelEnd = 1 to 1

            assertTrue(state.eraseMapSelection())

            for (y in 1..2) for (x in 1..2) {
                assertEquals(0x00FF, state.readBlockWord(x, y))
                assertEquals(0, state.readBts(x, y))
            }
            assertEquals(0x8123, state.readBlockWord(3, 3), "tiles outside the selection must remain unchanged")
            assertEquals(1, state.undoStack.size)
            assertEquals(4, state.undoStack.single().edits.size)
            assertEquals("Erase selection 4 tile(s)", state.undoStack.single().description)
            assertEquals(2 to 2, state.mapSelStart, "erasing should preserve the selection marquee")
            assertEquals(1 to 1, state.mapSelEnd)

            assertTrue(state.undo())
            for (y in 1..2) for (x in 1..2) {
                assertEquals(0xA100 + y * 4 + x, state.readBlockWord(x, y))
                assertEquals(0x20 + y * 4 + x, state.readBts(x, y))
            }
        }

        @Test
        fun `erase selection clears only embedded layer 2 when it is active`() {
            state.initTestLevel(blocksWide = 4, blocksTall = 4, includeLayer2 = true)
            writeWord(0, 0, 0x8456)
            writeLayer2Word(0, 0, 0x0123)
            state.activeRoomLayer = RoomEditLayer.LAYER2
            state.mapSelStart = 0 to 0
            state.mapSelEnd = 0 to 0

            assertTrue(state.eraseMapSelection())

            assertEquals(0, state.readLayer2BlockWord(0, 0))
            assertEquals(0x8456, state.readBlockWord(0, 0))
            assertEquals(TILE_EDIT_LAYER_2, state.undoStack.single().edits.single().layer)
        }

        @Test
        fun `erase selection is a no-op without a complete selection`() {
            state.mapSelStart = 0 to 0

            assertFalse(state.eraseMapSelection())
            assertTrue(state.undoStack.isEmpty())
        }
    }

    @Nested
    inner class SelectionProperties {
        @Test
        fun `selection properties report common values and mixed values`() {
            writeWord(0, 0, 0x8123)
            writeWord(1, 0, 0x8456)
            writeBts(0, 0, 0x02)
            writeBts(1, 0, 0x02)
            state.mapSelStart = 0 to 0
            state.mapSelEnd = 1 to 0

            val uniform = requireNotNull(state.mapSelectionProperties())
            assertEquals(2, uniform.tileCount)
            assertEquals(0x8, uniform.blockType)
            assertEquals(0x02, uniform.bts)

            writeWord(1, 0, 0xA456)
            writeBts(1, 0, 0x03)

            val mixed = requireNotNull(state.mapSelectionProperties())
            assertNull(mixed.blockType)
            assertNull(mixed.bts)
        }

        @Test
        fun `setting selection properties preserves graphics and is one undoable edit`() {
            writeWord(1, 1, 0x8523)
            writeWord(2, 1, 0xAC56)
            writeWord(1, 2, 0x1B78)
            writeWord(2, 2, 0xF099)
            writeBts(1, 1, 1)
            writeBts(2, 1, 2)
            writeBts(1, 2, 3)
            writeBts(2, 2, 4)
            writeWord(0, 0, 0x8777)
            state.mapSelStart = 2 to 2
            state.mapSelEnd = 1 to 1

            assertTrue(state.setMapSelectionProperties(blockType = 0x0, bts = 0))

            assertEquals(0x0523, state.readBlockWord(1, 1))
            assertEquals(0x0C56, state.readBlockWord(2, 1))
            assertEquals(0x0B78, state.readBlockWord(1, 2))
            assertEquals(0x0099, state.readBlockWord(2, 2))
            for (y in 1..2) for (x in 1..2) assertEquals(0, state.readBts(x, y))
            assertEquals(0x8777, state.readBlockWord(0, 0))
            assertEquals(1, state.undoStack.size)
            assertEquals(4, state.undoStack.single().edits.size)
            assertEquals("Properties selection 4 tile(s)", state.undoStack.single().description)
            assertEquals(2 to 2, state.mapSelStart)
            assertEquals(1 to 1, state.mapSelEnd)

            assertTrue(state.undo())
            assertEquals(0x8523, state.readBlockWord(1, 1))
            assertEquals(0xAC56, state.readBlockWord(2, 1))
            assertEquals(0x1B78, state.readBlockWord(1, 2))
            assertEquals(0xF099, state.readBlockWord(2, 2))
            assertEquals(1, state.readBts(1, 1))
            assertEquals(2, state.readBts(2, 1))
            assertEquals(3, state.readBts(1, 2))
            assertEquals(4, state.readBts(2, 2))
        }
    }

    // ── Toggle flip ──────────────────────────────────────────────

    @Nested
    inner class TilesetOverrides {
        @Test
        fun `resetCurrentTilesetOverrides clears only selected override groups`() {
            state.project.customGfx.varGfx["0"] = "area"
            state.project.customGfx.varGfx["1"] = "other-area"
            state.project.customGfx.creGfx = "common"
            state.project.customGfx.palettes["0"] = "palette"
            state.project.customGfx.palettes["1"] = "other-palette"
            state.project.customGfx.paletteEffects["tileset:0"] = "random_palette"
            state.project.customGfx.paletteEffects["tileset:1"] = "random_palette"

            assertTrue(state.hasCurrentTilesetOverrides())

            assertTrue(state.resetCurrentTilesetOverrides(areaTiles = true, commonTiles = false, palette = false))
            assertFalse(state.project.customGfx.varGfx.containsKey("0"))
            assertEquals("other-area", state.project.customGfx.varGfx["1"])
            assertEquals("common", state.project.customGfx.creGfx)
            assertEquals("palette", state.project.customGfx.palettes["0"])

            assertTrue(state.resetCurrentTilesetOverrides(areaTiles = false, commonTiles = true, palette = true))
            assertNull(state.project.customGfx.creGfx)
            assertFalse(state.project.customGfx.palettes.containsKey("0"))
            assertFalse(state.project.customGfx.paletteEffects.containsKey("tileset:0"))
            assertEquals("other-palette", state.project.customGfx.palettes["1"])
            assertEquals("random_palette", state.project.customGfx.paletteEffects["tileset:1"])
        }

        @Test
        fun `resetCurrentTilesetOverrides returns false when nothing changed`() {
            assertFalse(state.resetCurrentTilesetOverrides(areaTiles = true, commonTiles = true, palette = true))
        }

        @Test
        fun `resetPaletteOverride clears palette effect`() {
            state.project.customGfx.palettes["0"] = "palette"
            state.project.customGfx.paletteEffects["tileset:0"] = "full_random"

            state.resetPaletteOverride(0)

            assertFalse(state.project.customGfx.palettes.containsKey("0"))
            assertFalse(state.project.customGfx.paletteEffects.containsKey("tileset:0"))
        }

        @Test
        fun `effect-only tileset palette state is treated as an override`() {
            state.project.customGfx.paletteEffects["tileset:0"] = "random_palette"

            assertTrue(state.hasCustomPalette(0))
            assertTrue(state.resetPaletteOverride(0))
            assertFalse(state.hasCustomPalette(0))
        }

        @Test
        fun `sprite palette reset clears effect-only state`() {
            state.project.customGfx.paletteEffects["samus_power"] = "random_palette"

            assertTrue(state.hasSpritePaletteOverride("samus_power"))
            assertTrue(state.resetSpritePaletteOverride("samus_power"))
            assertFalse(state.hasSpritePaletteOverride("samus_power"))
        }
    }

    @Nested
    inner class EnemySprites {
        @Test
        fun `applyEnemyTileSheetEdits encodes pixels against custom enemy palette`() {
            val romParser = TestRomHelper.loadRomParser() ?: return
            val speciesId = 0xDCFF // Zoomer
            val romPalette = EnemySpriteGraphics.readEnemyPalette(romParser, speciesId) ?: return
            val targetColor = romPalette[15]
            if ((1 until romPalette.size).any { it != 15 && romPalette[it] == targetColor }) return

            val customPalette = romPalette.copyOf()
            customPalette[1] = targetColor
            customPalette[15] = romPalette[1]
            state.applyEnemyPalette(romParser, speciesId, customPalette)

            val rawBefore = state.loadEnemyTileData(romParser, speciesId) ?: return
            val gfx = EnemySpriteGraphics(romParser)
            gfx.loadFromRaw(listOf(rawBefore))
            val (_, width, height) = gfx.renderSheet(customPalette, cols = 16) ?: return

            val pixels = IntArray(width * height)
            pixels[0] = customPalette[1]
            state.applyEnemyTileSheetEdits(romParser, speciesId, pixels, width, height)

            val rawAfter = state.loadEnemyTileData(romParser, speciesId) ?: return
            val decoded = EnemySpriteGraphics(romParser)
            decoded.loadFromRaw(listOf(rawAfter))
            assertEquals(1, decoded.readPixelIndex(globalTile = 0, px = 0, py = 0))
        }
    }

    @Nested
    inner class ToggleFlip {
        @Test
        fun `toggleHFlip toggles brush hFlip`() {
            state.setBrushForTest(TileBrush.single(0))
            assertFalse(state.brush!!.hFlip)
            state.toggleHFlip()
            assertTrue(state.brush!!.hFlip)
            state.toggleHFlip()
            assertFalse(state.brush!!.hFlip)
        }

        @Test
        fun `toggleVFlip toggles brush vFlip`() {
            state.setBrushForTest(TileBrush.single(0))
            assertFalse(state.brush!!.vFlip)
            state.toggleVFlip()
            assertTrue(state.brush!!.vFlip)
        }

        @Test
        fun `toggle on null brush is no-op`() {
            state.setBrushForTest(null)
            state.toggleHFlip() // should not throw
            assertNull(state.brush)
        }
    }

    // ── flipOrCapture guards ─────────────────────────────────────

    @Nested
    inner class FlipOrCapture {
        @Test
        fun `flipOrCaptureH in PAINT mode does not re-capture stale map selection`() {
            state.setBrushForTest(TileBrush.single(42))
            state.activeTool = EditorTool.PAINT
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(1, 1)

            state.flipOrCaptureH()

            assertEquals(42, state.brush!!.primaryIndex, "Brush should still be tile 42, not re-captured")
            assertTrue(state.brush!!.hFlip)
        }

        @Test
        fun `flipOrCaptureV in PAINT mode does not re-capture stale map selection`() {
            state.setBrushForTest(TileBrush.single(99))
            state.activeTool = EditorTool.PAINT
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(1, 1)

            state.flipOrCaptureV()

            assertEquals(99, state.brush!!.primaryIndex, "Brush should still be tile 99, not re-captured")
            assertTrue(state.brush!!.vFlip)
        }

        @Test
        fun `rotateOrCapture in PAINT mode does not re-capture stale map selection`() {
            state.setBrushForTest(TileBrush.single(77))
            state.activeTool = EditorTool.PAINT
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(1, 1)

            state.rotateOrCapture()

            assertEquals(77, state.brush!!.primaryIndex, "Brush should still be tile 77")
        }

        @Test
        fun `flipOrCaptureH in SELECT mode captures map selection`() {
            writeWord(0, 0, 0x8005) // tile 5, blockType 8
            writeWord(1, 0, 0x8006) // tile 6, blockType 8
            writeWord(0, 1, 0x8007)
            writeWord(1, 1, 0x8008)

            state.setBrushForTest(TileBrush.single(42))
            state.activeTool = EditorTool.SELECT
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(1, 1)

            state.flipOrCaptureH()

            assertNotEquals(42, state.brush!!.primaryIndex, "Brush should be re-captured from map")
            assertEquals(5, state.brush!!.tiles[0][0])
            assertTrue(state.brush!!.hFlip, "hFlip should be toggled on after capture")
            assertNull(state.mapSelStart, "mapSel should be cleared after capture")
        }
    }

    // ── selectMetatile clears mapSel ─────────────────────────────

    @Nested
    inner class SelectMetatile {
        @Test
        fun `selectMetatile clears stale map selection`() {
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(2, 2)

            state.selectMetatile(10)

            assertNull(state.mapSelStart)
            assertNull(state.mapSelEnd)
            assertEquals(10, state.brush!!.primaryIndex)
        }

        @Test
        fun `selectMetatile sets tileset selection`() {
            state.selectMetatile(35, gridCols = 32)
            assertEquals(Pair(3, 1), state.tilesetSelStart) // 35 % 32 = 3, 35 / 32 = 1
        }

        @Test
        fun `vanilla metatile defaults take precedence over built-in assumptions`() {
            for (id in listOf(82, 93, 94, 95, 111, 112, 113, 157, 189, 190)) {
                state.selectMetatile(id)
                val brush = state.brush!!
                assertEquals(0x8000 or id, brush.blockWordAt(0, 0), "Metatile $id")
                assertEquals(0, brush.btsAt(0, 0), "Metatile $id")
            }

            // Vanilla places this graphic as air, despite the older built-in solid default.
            state.selectMetatile(158)
            assertEquals(158, state.brush!!.blockWordAt(0, 0))
            assertEquals(0, state.brush!!.btsAt(0, 0))

            state.setTileDefault(state.currentTilesetId, 82, blockType = 0xC, bts = 0x01)
            state.selectMetatile(82)
            assertEquals(0xC052, state.brush!!.blockWordAt(0, 0))
            assertEquals(0x01, state.brush!!.btsAt(0, 0))
        }
    }

    // ── Rotate clockwise ─────────────────────────────────────────

    @Nested
    inner class RotateClockwise {
        @Test
        fun `rotate 1x1 keeps same tile`() {
            state.setBrushForTest(TileBrush.single(42))
            state.rotateClockwise()
            assertEquals(42, state.brush!!.tiles[0][0])
            assertEquals(1, state.brush!!.rows)
            assertEquals(1, state.brush!!.cols)
        }

        @Test
        fun `rotate 2x3 becomes 3x2`() {
            // Original:  [[1, 2, 3], [4, 5, 6]]
            // Rotated CW: col 0 bottom→top = [4,1], col 1 = [5,2], col 2 = [6,3]
            val b = TileBrush(tiles = listOf(listOf(1, 2, 3), listOf(4, 5, 6)))
            state.setBrushForTest(b)
            state.rotateClockwise()

            val r = state.brush!!
            assertEquals(3, r.rows)
            assertEquals(2, r.cols)
            assertEquals(listOf(4, 1), r.tiles[0])
            assertEquals(listOf(5, 2), r.tiles[1])
            assertEquals(listOf(6, 3), r.tiles[2])
        }

        @Test
        fun `rotate updates hFlip and vFlip correctly`() {
            // Rule: effective newH = !oldV, effective newV = oldH.
            // Rotation normalizes these into per-cell flags so it cannot also
            // mirror the rotated grid a second time.
            state.setBrushForTest(TileBrush(listOf(listOf(0)), hFlip = false, vFlip = false))
            state.rotateClockwise()
            assertFalse(state.brush!!.hFlip)
            assertFalse(state.brush!!.vFlip)
            assertTrue(state.brush!!.tileHFlip(0, 0))
            assertFalse(state.brush!!.tileVFlip(0, 0))

            // Rotate again: effective H -> H+V.
            state.rotateClockwise()
            assertTrue(state.brush!!.tileHFlip(0, 0))
            assertTrue(state.brush!!.tileVFlip(0, 0))
        }

        @Test
        fun `four rotations return to original`() {
            val original = TileBrush(
                tiles = listOf(listOf(1, 2), listOf(3, 4)),
                hFlip = false, vFlip = false
            )
            state.setBrushForTest(original)
            repeat(4) { state.rotateClockwise() }
            val r = state.brush!!
            assertEquals(original.tiles, r.tiles)
            assertEquals(original.hFlip, r.hFlip)
            assertEquals(original.vFlip, r.vFlip)
        }

        @Test
        fun `rotate remaps flipOverrides`() {
            // 2x2 brush with per-tile flip on (0, 1): h=1
            val key01 = (0L shl 32) or 1L
            val b = TileBrush(
                tiles = listOf(listOf(10, 20), listOf(30, 40)),
                flipOverrides = mapOf(key01 to 1) // row=0, col=1, h=1
            )
            state.setBrushForTest(b)
            state.rotateClockwise()

            // (0,1) → newR=1, newC=2-1-0=1 → (1,1)
            val r = state.brush!!
            val expectedKey = (1L shl 32) or 1L
            assertTrue(r.flipOverrides.containsKey(expectedKey))
            // Effective h=1,v=0 rotates to h=1,v=1.
            assertEquals(3, r.flipOverrides[expectedKey])
        }

        @Test
        fun `rotate moves every cell property once without mirroring the rotated grid again`() {
            fun key(r: Int, c: Int) = (r.toLong() shl 32) or c.toLong()
            val b = TileBrush(
                tiles = listOf(listOf(1, 2, 3), listOf(4, 5, 6)),
                blockType = 8,
                blockTypeOverrides = mapOf(key(1, 2) to 0xA),
                btsOverrides = mapOf(key(0, 1) to 0x34),
                flipOverrides = mapOf(key(0, 1) to 1),
                plmOverrides = mapOf(key(1, 0) to (0xBEEF to 0x1234)),
                skipCells = setOf(key(0, 2)),
            )
            state.setBrushForTest(b)

            state.rotateClockwise()

            val r = state.brush!!
            assertEquals(listOf(listOf(4, 1), listOf(5, 2), listOf(6, 3)), r.tiles)
            assertFalse(r.hFlip)
            assertFalse(r.vFlip)
            assertEquals(0xA, r.blockTypeAt(2, 0))
            assertEquals(0x34, r.btsAt(1, 1))
            assertEquals(0xBEEF to 0x1234, r.plmAt(0, 0))
            assertTrue(key(2, 1) in r.skipCells)
            assertTrue(r.tileHFlip(0, 1), "Unflipped cells quarter-turn to H")
            assertTrue(r.tileHFlip(1, 1), "An H-flipped source remains H after the turn")
            assertTrue(r.tileVFlip(1, 1), "An H-flipped source gains V after the turn")
        }

        @Test
        fun `room rotation persists a true generated quarter turn when no native metatile exists`() {
            val parser = TestRomHelper.loadRomParser() ?: return
            val graphics = TileGraphics(parser)
            assertTrue(graphics.loadTileset(6))
            val sourceMetatile = 352
            val sourcePixels = graphics.renderMetatile(sourceMetatile)!!
            state.setRoomTileGraphicsForTest(graphics, tilesetId = 6)
            state.setBrushForTest(TileBrush.single(sourceMetatile))

            state.rotateClockwise()

            val rotated = state.brush!!
            val actual = graphics.renderMetatile(rotated.primaryIndex)!!
            val expected = IntArray(16 * 16) { index ->
                val x = index % 16
                val y = index / 16
                sourcePixels[(15 - x) * 16 + y]
            }
            assertArrayEquals(expected, actual)
            assertFalse(rotated.tileHFlip(0, 0), "Generated rotation should not masquerade as H-flip")
            assertFalse(rotated.tileVFlip(0, 0))
            assertTrue(state.project.customGfx.tileTables.containsKey("6"))
        }
    }

    // ── Paint ────────────────────────────────────────────────────

    @Nested
    inner class PaintAt {
        @Test
        fun `paint single tile writes correct block word`() {
            state.setBrushForTest(TileBrush.single(0x42, blockType = 0xA))
            state.beginStroke()
            val changed = state.paintAt(1, 2)

            assertTrue(changed)
            val word = state.readBlockWord(1, 2)
            assertEquals(0x42, word and 0x3FF)
            assertEquals(0xA, (word shr 12) and 0xF)
        }

        @Test
        fun `paint with hFlip sets bit 10 and reverses column order`() {
            val b = TileBrush(
                tiles = listOf(listOf(10, 20)),
                hFlip = true,
                blockType = 0x8
            )
            state.setBrushForTest(b)
            state.beginStroke()
            state.paintAt(0, 0)

            // hFlip reverses columns: col 0 → tile at col (cols-1-0)=1 → tile 20
            val word0 = state.readBlockWord(0, 0)
            assertEquals(20, word0 and 0x3FF)
            assertTrue(word0 and (1 shl 10) != 0) // hFlip bit set

            val word1 = state.readBlockWord(1, 0)
            assertEquals(10, word1 and 0x3FF)
        }

        @Test
        fun `paint out of bounds is safely ignored`() {
            state.setBrushForTest(TileBrush.single(1))
            state.beginStroke()
            assertFalse(state.paintAt(-1, 0))
            assertFalse(state.paintAt(0, -1))
        }

        @Test
        fun `paint same tile twice in same stroke is idempotent`() {
            state.setBrushForTest(TileBrush.single(5, blockType = 0x8))
            state.beginStroke()
            state.paintAt(0, 0)
            val changed = state.paintAt(0, 0)
            assertFalse(changed, "Duplicate paint in same stroke should be no-op")
        }

        @Test
        fun `paint multi-tile brush places all tiles`() {
            val b = TileBrush(
                tiles = listOf(listOf(1, 2), listOf(3, 4)),
                blockType = 0x8
            )
            state.setBrushForTest(b)
            state.beginStroke()
            state.paintAt(0, 0)

            assertEquals(1, state.readBlockWord(0, 0) and 0x3FF)
            assertEquals(2, state.readBlockWord(1, 0) and 0x3FF)
            assertEquals(3, state.readBlockWord(0, 1) and 0x3FF)
            assertEquals(4, state.readBlockWord(1, 1) and 0x3FF)
        }
    }

    // ── Sample ───────────────────────────────────────────────────

    @Nested
    inner class SampleTile {
        @Test
        fun `sampleTile creates brush from map data`() {
            val word = 0x42 or (1 shl 10) or (0xA shl 12) // tile 0x42, hFlip, blockType 0xA
            writeWord(2, 1, word)
            writeBts(2, 1, 0x0C)

            state.sampleTile(2, 1)

            val b = state.brush!!
            assertEquals(0x42, b.primaryIndex)
            assertTrue(b.tileHFlip(0, 0))
            assertFalse(b.tileVFlip(0, 0))
            assertEquals(0xA, b.blockTypeAt(0, 0))
            assertEquals(0x0C, b.btsAt(0, 0))
            assertEquals(EditorTool.PAINT, state.activeTool)
        }

        @Test
        fun `sampleTile out of bounds is no-op`() {
            state.setBrushForTest(TileBrush.single(99))
            state.sampleTile(-1, 0)
            assertEquals(99, state.brush!!.primaryIndex, "Brush should be unchanged")
        }
    }

    // ── Flood fill ───────────────────────────────────────────────

    @Nested
    inner class FloodFill {
        @Test
        fun `fill replaces connected region of same tile`() {
            // Fill a 4x4 grid that's all tile 0 with tile 5
            state.setBrushForTest(TileBrush.single(5, blockType = 0x8))
            state.beginStroke()
            val changed = state.floodFill(0, 0)
            assertTrue(changed)

            for (y in 0 until 4) {
                for (x in 0 until 4) {
                    val word = state.readBlockWord(x, y)
                    assertEquals(5, word and 0x3FF, "Tile at ($x, $y) should be 5")
                }
            }
        }

        @Test
        fun `fill does not cross different-tile boundary`() {
            // Place a wall of tile 99 in column 2
            for (y in 0 until 4) writeWord(2, y, 99 or (0x8 shl 12))

            state.setBrushForTest(TileBrush.single(5, blockType = 0x8))
            state.beginStroke()
            state.floodFill(0, 0)

            // Left side should be filled
            assertEquals(5, state.readBlockWord(0, 0) and 0x3FF)
            assertEquals(5, state.readBlockWord(1, 0) and 0x3FF)
            // Wall should be untouched
            assertEquals(99, state.readBlockWord(2, 0) and 0x3FF)
            // Right side should be untouched (still tile 0)
            assertEquals(0, state.readBlockWord(3, 0) and 0x3FF)
        }

        @Test
        fun `fill with same tile is no-op`() {
            state.setBrushForTest(TileBrush.single(0, blockType = 0))
            state.beginStroke()
            // Grid is all tile 0, blockType 0 → fill with same → no change
            assertFalse(state.floodFill(0, 0))
        }

        @Test
        fun `fill rejects multi-tile brush`() {
            state.setBrushForTest(TileBrush(tiles = listOf(listOf(1, 2))))
            state.beginStroke()
            assertFalse(state.floodFill(0, 0))
        }
    }

    // ── Undo / Redo ──────────────────────────────────────────────

    @Nested
    inner class UndoRedo {
        @Test
        fun `undo restores previous state`() {
            state.setBrushForTest(TileBrush.single(42, blockType = 0x8))
            state.beginStroke()
            state.paintAt(0, 0)
            state.endStroke()

            assertEquals(42, state.readBlockWord(0, 0) and 0x3FF)

            state.undo()
            assertEquals(0, state.readBlockWord(0, 0) and 0x3FF, "Should be restored to 0")
        }

        @Test
        fun `redo re-applies undone operation`() {
            state.setBrushForTest(TileBrush.single(42, blockType = 0x8))
            state.beginStroke()
            state.paintAt(0, 0)
            state.endStroke()
            state.undo()
            state.redo()

            assertEquals(42, state.readBlockWord(0, 0) and 0x3FF)
        }

        @Test
        fun `undo on empty stack returns false`() {
            assertFalse(state.undo())
        }

        @Test
        fun `redo on empty stack returns false`() {
            assertFalse(state.redo())
        }

        @Test
        fun `new stroke clears redo stack`() {
            state.setBrushForTest(TileBrush.single(1, blockType = 0x8))
            state.beginStroke()
            state.paintAt(0, 0)
            state.endStroke()
            state.undo()

            // Paint a different tile → redo stack should be cleared
            state.setBrushForTest(TileBrush.single(2, blockType = 0x8))
            state.beginStroke()
            state.paintAt(1, 0)
            state.endStroke()

            assertFalse(state.redo(), "Redo should be unavailable after new stroke")
        }

        @Test
        fun `multiple undo-redo cycles`() {
            state.setBrushForTest(TileBrush.single(10, blockType = 0x8))
            state.beginStroke()
            state.paintAt(0, 0)
            state.endStroke()

            state.setBrushForTest(TileBrush.single(20, blockType = 0x8))
            state.beginStroke()
            state.paintAt(0, 0)
            state.endStroke()

            assertEquals(20, state.readBlockWord(0, 0) and 0x3FF)
            state.undo()
            assertEquals(10, state.readBlockWord(0, 0) and 0x3FF)
            state.undo()
            assertEquals(0, state.readBlockWord(0, 0) and 0x3FF)
            state.redo()
            assertEquals(10, state.readBlockWord(0, 0) and 0x3FF)
        }
    }

    // ── captureMapSelection ──────────────────────────────────────

    @Nested
    inner class CaptureMapSelection {
        @Test
        fun `capture multi-tile selection creates correct brush`() {
            writeWord(0, 0, 5 or (0x8 shl 12))
            writeWord(1, 0, 6 or (0x8 shl 12) or (1 shl 10)) // hFlip
            writeWord(0, 1, 7 or (0x8 shl 12))
            writeWord(1, 1, 8 or (0xA shl 12))

            state.activeTool = EditorTool.SELECT
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(1, 1)
            state.captureMapSelection()

            val b = state.brush!!
            assertEquals(2, b.rows)
            assertEquals(2, b.cols)
            assertEquals(5, b.tiles[0][0])
            assertEquals(6, b.tiles[0][1])
            assertEquals(7, b.tiles[1][0])
            assertEquals(8, b.tiles[1][1])
            assertNull(state.mapSelStart, "mapSel cleared")
            assertNull(state.mapSelEnd)
            assertEquals(EditorTool.PAINT, state.activeTool)
        }

        @Test
        fun `capture preserves per-tile flip overrides`() {
            writeWord(0, 0, 5 or (0x8 shl 12) or (1 shl 10) or (1 shl 11)) // hFlip + vFlip
            writeWord(1, 0, 6 or (0x8 shl 12))

            state.activeTool = EditorTool.SELECT
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(1, 0)
            state.captureMapSelection()

            val b = state.brush!!
            val key00 = 0L
            assertTrue(b.flipOverrides.containsKey(key00))
            assertEquals(3, b.flipOverrides[key00]) // h=1, v=1 → 1 | (1<<1) = 3
        }

        @Test
        fun `capture single tile falls through to sampleTile`() {
            writeWord(2, 3, 0x42 or (0xA shl 12))
            state.activeTool = EditorTool.SELECT
            state.mapSelStart = Pair(2, 3)
            state.mapSelEnd = Pair(2, 3)
            state.captureMapSelection()

            assertEquals(0x42, state.brush!!.primaryIndex)
            assertEquals(EditorTool.PAINT, state.activeTool)
        }
    }

    // ── endTilesetDrag clears mapSel ─────────────────────────────

    @Nested
    inner class EndTilesetDrag {
        @Test
        fun `endTilesetDrag clears stale map selection`() {
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(2, 2)
            state.beginTilesetDrag(0, 0)
            state.updateTilesetDrag(1, 0)
            state.endTilesetDrag(gridCols = 32)

            assertNull(state.mapSelStart)
            assertNull(state.mapSelEnd)
        }

        @Test
        fun `endTilesetDrag creates multi-tile brush`() {
            state.beginTilesetDrag(0, 0)
            state.updateTilesetDrag(2, 1)
            state.endTilesetDrag(gridCols = 32)

            val b = state.brush!!
            assertEquals(2, b.rows) // rows 0..1
            assertEquals(3, b.cols) // cols 0..2
            assertEquals(0, b.tiles[0][0])
            assertEquals(1, b.tiles[0][1])
            assertEquals(2, b.tiles[0][2])
            assertEquals(32, b.tiles[1][0])
        }
    }

    // ── Pattern CRUD ─────────────────────────────────────────────

    @Nested
    inner class PatternCrud {
        @Test
        fun `addPattern creates pattern with correct dimensions`() {
            val pat = state.addPattern("test", cols = 3, rows = 2)
            assertEquals("test", pat.name)
            assertEquals(3, pat.cols)
            assertEquals(2, pat.rows)
            assertEquals(6, pat.cells.size)
            assertTrue(state.project.patterns.contains(pat))
        }

        @Test
        fun `removePattern deletes pattern and clears selection`() {
            val pat = state.addPattern("doomed", cols = 2, rows = 2)
            state.selectPattern(pat.id)
            assertEquals(pat.id, state.selectedPatternId)

            state.removePattern(pat.id)
            assertNull(state.selectedPatternId)
            assertFalse(state.project.patterns.any { it.id == pat.id })
        }

        @Test
        fun `renamePattern changes name`() {
            val pat = state.addPattern("old", cols = 1, rows = 1)
            state.renamePattern(pat.id, "new")
            assertEquals("new", state.project.patterns.find { it.id == pat.id }?.name)
        }

        @Test
        fun `updatePatternCell modifies specific cell`() {
            val pat = state.addPattern("grid", cols = 2, rows = 2)
            val cell = PatternCell(42, blockType = 0xA, bts = 5, hFlip = true)
            state.updatePatternCell(pat.id, r = 1, c = 0, cell)

            val actual = pat.getCell(1, 0)
            assertNotNull(actual)
            assertEquals(42, actual!!.metatile)
            assertEquals(0xA, actual.blockType)
            assertEquals(5, actual.bts)
            assertTrue(actual.hFlip)
        }

        @Test
        fun `resizePattern preserves existing cells`() {
            val pat = state.addPattern("grow", cols = 2, rows = 2)
            state.updatePatternCell(pat.id, r = 0, c = 1, PatternCell(99))

            state.resizePattern(pat.id, newCols = 3, newRows = 3)

            val resized = state.project.patterns.find { it.id == pat.id }!!
            assertEquals(3, resized.cols)
            assertEquals(3, resized.rows)
            assertEquals(99, resized.getCell(0, 1)?.metatile)
            assertNull(resized.getCell(2, 2), "New cells should be null")
        }

        @Test
        fun `resizePattern shrinking truncates cells`() {
            val pat = state.addPattern("shrink", cols = 3, rows = 3)
            state.updatePatternCell(pat.id, r = 2, c = 2, PatternCell(77))

            state.resizePattern(pat.id, newCols = 2, newRows = 2)

            val resized = state.project.patterns.find { it.id == pat.id }!!
            assertEquals(2, resized.cols)
            assertEquals(2, resized.rows)
            assertEquals(4, resized.cells.size)
        }

        @Test
        fun `patternsForTileset returns CRE and matching tileset patterns`() {
            state.addPattern("cre", cols = 1, rows = 1, tilesetId = null)
            state.addPattern("ts5", cols = 1, rows = 1, tilesetId = 5)
            state.addPattern("ts10", cols = 1, rows = 1, tilesetId = 10)

            val forTs5 = state.patternsForTileset(5)
            assertTrue(forTs5.any { it.name == "cre" })
            assertTrue(forTs5.any { it.name == "ts5" })
            assertFalse(forTs5.any { it.name == "ts10" })
        }
    }

    // ── Pattern to Brush conversion ──────────────────────────────

    @Nested
    inner class PatternToBrush {
        @Test
        fun `patternToBrush creates brush with correct tiles`() {
            val pat = state.addPattern("test", cols = 2, rows = 2)
            state.updatePatternCell(pat.id, 0, 0, PatternCell(10, blockType = 0x8))
            state.updatePatternCell(pat.id, 0, 1, PatternCell(20, blockType = 0x8))
            state.updatePatternCell(pat.id, 1, 0, PatternCell(30, blockType = 0xA))
            state.updatePatternCell(pat.id, 1, 1, PatternCell(40, blockType = 0x8))

            val brush = state.patternToBrush(pat)
            assertEquals(2, brush.rows)
            assertEquals(2, brush.cols)
            assertEquals(10, brush.tiles[0][0])
            assertEquals(20, brush.tiles[0][1])
            assertEquals(30, brush.tiles[1][0])
            assertEquals(40, brush.tiles[1][1])
        }

        @Test
        fun `patternToBrush preserves blockType overrides`() {
            val pat = state.addPattern("bt", cols = 2, rows = 1)
            state.updatePatternCell(pat.id, 0, 0, PatternCell(1, blockType = 0x3))
            state.updatePatternCell(pat.id, 0, 1, PatternCell(2, blockType = 0xA))

            val brush = state.patternToBrush(pat)
            assertEquals(0x3, (brush.blockWordAt(0, 0) shr 12) and 0xF)
            assertEquals(0xA, (brush.blockWordAt(0, 1) shr 12) and 0xF)
        }

        @Test
        fun `patternToBrush preserves flip overrides`() {
            val pat = state.addPattern("flip", cols = 1, rows = 1)
            state.updatePatternCell(pat.id, 0, 0, PatternCell(5, hFlip = true, vFlip = true))

            val brush = state.patternToBrush(pat)
            assertTrue(brush.tileHFlip(0, 0))
            assertTrue(brush.tileVFlip(0, 0))
        }

        @Test
        fun `patternToBrush preserves BTS overrides`() {
            val pat = state.addPattern("bts", cols = 1, rows = 1)
            state.updatePatternCell(pat.id, 0, 0, PatternCell(5, bts = 0x0C))

            val brush = state.patternToBrush(pat)
            assertEquals(0x0C, brush.btsAt(0, 0))
        }

        @Test
        fun `selectAndApplyPattern sets brush and tool`() {
            val pat = state.addPattern("apply", cols = 2, rows = 1)
            state.updatePatternCell(pat.id, 0, 0, PatternCell(7))
            state.updatePatternCell(pat.id, 0, 1, PatternCell(8))

            state.selectAndApplyPattern(pat.id)

            assertNotNull(state.brush)
            assertEquals(7, state.brush!!.tiles[0][0])
            assertEquals(8, state.brush!!.tiles[0][1])
            assertEquals(EditorTool.PAINT, state.activeTool)
        }
    }

    // ── Pattern editing (mini editor) ────────────────────────────

    @Nested
    inner class PatternEditing {
        private fun setupPatternForEdit(): TilePattern {
            val pat = state.addPattern("editable", cols = 3, rows = 3)
            state.loadPatternForEdit(pat.id)
            return pat
        }

        @Test
        fun `patPaintAt writes cell to pattern`() {
            val pat = setupPatternForEdit()
            state.setBrushForTest(TileBrush.single(42, blockType = 0xA))
            state.patBeginStroke()
            val changed = state.patPaintAt(1, 1)

            assertTrue(changed)
            val cell = pat.getCell(1, 1)!!
            assertEquals(42, cell.metatile)
            assertEquals(0xA, cell.blockType)
        }

        @Test
        fun `patPaintAt out of bounds is safe`() {
            setupPatternForEdit()
            state.setBrushForTest(TileBrush.single(1))
            state.patBeginStroke()
            assertFalse(state.patPaintAt(-1, 0))
            assertFalse(state.patPaintAt(99, 0))
        }

        @Test
        fun `patPaintAt same cell twice in stroke is idempotent`() {
            setupPatternForEdit()
            state.setBrushForTest(TileBrush.single(5, blockType = 0x8))
            state.patBeginStroke()
            state.patPaintAt(0, 0)
            val changed = state.patPaintAt(0, 0)
            assertFalse(changed)
        }

        @Test
        fun `patEndStroke creates undo operation`() {
            setupPatternForEdit()
            state.setBrushForTest(TileBrush.single(5, blockType = 0x8))
            state.patBeginStroke()
            state.patPaintAt(0, 0)
            state.patEndStroke()

            assertEquals(1, state.patternUndoStack.size)
        }

        @Test
        fun `patUndo restores previous cell`() {
            val pat = setupPatternForEdit()
            state.setBrushForTest(TileBrush.single(42, blockType = 0x8))
            state.patBeginStroke()
            state.patPaintAt(0, 0)
            state.patEndStroke()

            assertEquals(42, pat.getCell(0, 0)?.metatile)
            state.patUndo()
            assertNull(pat.getCell(0, 0), "Cell should be null after undo on fresh pattern")
        }

        @Test
        fun `patRedo reapplies undone edit`() {
            val pat = setupPatternForEdit()
            state.setBrushForTest(TileBrush.single(42, blockType = 0x8))
            state.patBeginStroke()
            state.patPaintAt(0, 0)
            state.patEndStroke()
            state.patUndo()

            state.patRedo()
            assertEquals(42, pat.getCell(0, 0)?.metatile)
        }

        @Test
        fun `patFloodFill fills connected region`() {
            val pat = setupPatternForEdit()
            state.setBrushForTest(TileBrush.single(77, blockType = 0x8))
            state.patFloodFill(0, 0)

            for (r in 0 until 3) for (c in 0 until 3) {
                assertEquals(77, pat.getCell(r, c)?.metatile, "Cell ($r,$c) should be filled")
            }
        }

        @Test
        fun `patFloodFill respects boundaries`() {
            val pat = setupPatternForEdit()
            // Place a wall at row 1
            for (c in 0 until 3) {
                pat.setCell(1, c, PatternCell(99, blockType = 0x8))
            }

            state.setBrushForTest(TileBrush.single(5, blockType = 0x8))
            state.patFloodFill(0, 0)

            assertEquals(5, pat.getCell(0, 0)?.metatile)
            assertEquals(5, pat.getCell(0, 1)?.metatile)
            assertEquals(99, pat.getCell(1, 0)?.metatile, "Wall should be untouched")
            assertNull(pat.getCell(2, 0), "Below wall should be untouched (null)")
        }

        @Test
        fun `patSampleTile creates brush from pattern cell`() {
            val pat = setupPatternForEdit()
            pat.setCell(1, 2, PatternCell(55, blockType = 0xA, bts = 3, hFlip = true))

            state.patSampleTile(2, 1)

            val b = state.brush!!
            assertEquals(55, b.primaryIndex)
            assertEquals(0xA, b.blockTypeAt(0, 0))
            assertEquals(3, b.btsAt(0, 0))
        }
    }

    // ── Item collection bit assignment ────────────────────────────

    @Nested
    inner class CollectionBitAssignment {

        private val MISSILE_VISIBLE = 0xEEDB
        private val ETANK_VISIBLE = 0xEED7
        private val SPRING_VISIBLE = 0xEF03

        @BeforeEach
        fun setUpRoom() {
            state.initTestLevel(blocksWide = 64, blocksTall = 32)
            state.setRoomIdForTest(0x91F8)
        }

        @Test
        fun `new items get unique collection bit params`() {
            state.addPlm(MISSILE_VISIBLE, 10, 10, 0)
            state.addPlm(MISSILE_VISIBLE, 20, 20, 0)
            state.addPlm(ETANK_VISIBLE, 30, 30, 0)

            val params = state.workingPlms
                .filter { it.id in setOf(MISSILE_VISIBLE, ETANK_VISIBLE) }
                .map { it.param }

            assertEquals(3, params.size)
            assertEquals(params.toSet().size, params.size, "All params should be unique")
            assertTrue(params.all { it >= 0x51 }, "Params should be >= 0x51")
        }

        @Test
        fun `removing and re-adding items does not exhaust the param pool`() {
            // Simulate many add/remove cycles (the bug that caused param=0x0006)
            for (i in 0 until 60) {
                state.addPlm(MISSILE_VISIBLE, i, 0, 0)
            }
            // Remove them all
            for (i in 0 until 60) {
                state.removePlm(i, 0, MISSILE_VISIBLE)
            }
            // Now add a fresh item — should get a valid param, not a fallback
            state.addPlm(SPRING_VISIBLE, 5, 5, 0)

            val plm = state.workingPlms.find { it.id == SPRING_VISIBLE && it.x == 5 && it.y == 5 }
            assertNotNull(plm)
            assertTrue(plm!!.param >= 0x51, "Param should be in valid range, got 0x${plm.param.toString(16)}")
            assertNotEquals(0x06, plm.param, "Must not fall back to vanilla param 0x0006")
        }

        @Test
        fun `items across multiple rooms get unique params`() {
            state.setRoomIdForTest(0x91F8)
            state.addPlm(MISSILE_VISIBLE, 10, 10, 0)
            state.addPlm(ETANK_VISIBLE, 20, 20, 0)

            val room1Params = state.workingPlms
                .filter { it.id in setOf(MISSILE_VISIBLE, ETANK_VISIBLE) }
                .map { it.param }.toSet()

            // Switch to a different room
            state.setRoomIdForTest(0x92FD)
            state.addPlm(SPRING_VISIBLE, 5, 5, 0)

            val room2Param = state.workingPlms
                .find { it.id == SPRING_VISIBLE && it.x == 5 && it.y == 5 }!!.param

            assertFalse(room2Param in room1Params,
                "Room 2 param 0x${room2Param.toString(16)} must not collide with room 1 params")
        }

        @Test
        fun `net state computation ignores ghost add entries`() {
            // Add 50 items then remove them all — ghost entries fill change log
            for (i in 0 until 50) {
                state.addPlm(MISSILE_VISIBLE, i, 0, 0)
            }
            for (i in 0 until 50) {
                state.removePlm(i, 0, MISSILE_VISIBLE)
            }

            // Add 50 MORE items — should all get unique params if net state is used
            val addedParams = mutableSetOf<Int>()
            for (i in 0 until 50) {
                state.addPlm(MISSILE_VISIBLE, i, 10, 0)
                val plm = state.workingPlms.find { it.id == MISSILE_VISIBLE && it.x == i && it.y == 10 }
                assertNotNull(plm, "PLM at ($i, 10) should exist")
                assertTrue(plm!!.param >= 0x51, "Param 0x${plm.param.toString(16)} should be >= 0x51")
                assertFalse(plm.param in addedParams, "Param 0x${plm.param.toString(16)} should not be a duplicate")
                addedParams.add(plm.param)
            }
        }

        @Test
        fun `explicit param is preserved when nonzero`() {
            state.addPlm(MISSILE_VISIBLE, 10, 10, 0x42)
            val plm = state.workingPlms.find { it.id == MISSILE_VISIBLE && it.x == 10 && it.y == 10 }
            assertEquals(0x42, plm!!.param, "Explicit nonzero param should be preserved")
        }
    }

    // ── Save selection as pattern ────────────────────────────────

    @Nested
    inner class SaveSelectionAsPattern {
        @Test
        fun `saveSelectionAsPattern captures map region`() {
            writeWord(0, 0, 5 or (0x8 shl 12))
            writeWord(1, 0, 6 or (0xA shl 12) or (1 shl 10)) // hFlip
            writeWord(0, 1, 7 or (0x8 shl 12) or (1 shl 11)) // vFlip
            writeWord(1, 1, 8 or (0x8 shl 12))
            writeBts(1, 0, 0x0C)

            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(1, 1)
            val pat = state.saveSelectionAsPattern("captured")

            assertNotNull(pat)
            assertEquals(2, pat!!.cols)
            assertEquals(2, pat.rows)
            assertEquals(5, pat.getCell(0, 0)?.metatile)
            assertEquals(6, pat.getCell(0, 1)?.metatile)
            assertTrue(pat.getCell(0, 1)?.hFlip == true)
            assertEquals(0x0C, pat.getCell(0, 1)?.bts)
            assertTrue(pat.getCell(1, 0)?.vFlip == true)
        }

        @Test
        fun `saveSelectionAsPattern clears map selection`() {
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(1, 1)
            state.saveSelectionAsPattern("test")

            assertNull(state.mapSelStart)
            assertNull(state.mapSelEnd)
        }

        @Test
        fun `saveSelectionAsPattern with no selection returns null`() {
            state.mapSelStart = null
            assertNull(state.saveSelectionAsPattern("nope"))
        }

        @Test
        fun `saveSelectionAsPattern CRE has null tilesetId`() {
            state.mapSelStart = Pair(0, 0)
            state.mapSelEnd = Pair(0, 0)
            val pat = state.saveSelectionAsPattern("cre", isCre = true)
            assertNull(pat?.tilesetId)
        }
    }

    // ── PLM grouping in paint strokes ─────────────────────────────

    @Nested
    inner class PlmGrouping {
        @Test
        fun `painting pattern with PLM creates single undo entry`() {
            val plmKey = 0L // row=0, col=0
            val brush = TileBrush(
                tiles = listOf(listOf(0x40)),
                blockType = 0x9,
                plmOverrides = mapOf(plmKey to Pair(0xC8A2, 0x0000)),
                btsOverrides = mapOf(plmKey to 0x00)
            )
            state.setBrushForTest(brush)
            state.setRoomIdForTest(0x91F8) // use a valid room key

            val undoBefore = state.undoStack.size
            state.beginStroke()
            state.paintAt(0, 0)
            state.endStroke()

            // Should create exactly ONE undo entry (tiles + PLMs grouped)
            assertEquals(undoBefore + 1, state.undoStack.size,
                "Pattern with PLM should produce a single undo entry")

            val op = state.undoStack.last()
            assertTrue(op.edits.isNotEmpty(), "Should have tile edits")
            assertTrue(op.plmAdds.isNotEmpty(), "Should have PLM adds in the same operation")
            assertEquals(0xC8A2, op.plmAdds.first().plmId, "PLM ID should match brush")
        }

        @Test
        fun `undo of pattern with PLM removes both tiles and PLMs`() {
            val plmKey = 0L
            val brush = TileBrush(
                tiles = listOf(listOf(0x40)),
                blockType = 0x9,
                plmOverrides = mapOf(plmKey to Pair(0xC8A2, 0x0000)),
                btsOverrides = mapOf(plmKey to 0x00)
            )
            state.setBrushForTest(brush)
            state.setRoomIdForTest(0x91F8)

            val origWord = state.readBlockWord(0, 0)
            state.beginStroke()
            state.paintAt(0, 0)
            state.endStroke()

            // PLM should be present
            assertTrue(state.workingPlms.any { it.id == 0xC8A2 && it.x == 0 && it.y == 0 },
                "PLM should exist after painting")

            // Undo
            state.undo()
            assertEquals(origWord, state.readBlockWord(0, 0), "Tile should be restored")
            assertFalse(state.workingPlms.any { it.id == 0xC8A2 && it.x == 0 && it.y == 0 },
                "PLM should be removed after undo")
        }

        @Test
        fun `painting multi-tile pattern collects all PLMs in one stroke`() {
            val plmKey00 = 0L // row=0, col=0
            val brush = TileBrush(
                tiles = listOf(
                    listOf(0x40),
                    listOf(0x60),
                ),
                blockType = 0x9,
                plmOverrides = mapOf(plmKey00 to Pair(0xC8A2, 0x0000)),
                btsOverrides = mapOf(plmKey00 to 0x00)
            )
            state.setBrushForTest(brush)
            state.setRoomIdForTest(0x91F8)

            state.beginStroke()
            state.paintAt(0, 0)
            state.endStroke()

            val op = state.undoStack.last()
            assertEquals(2, op.edits.size, "Should have 2 tile edits")
            assertEquals(1, op.plmAdds.size, "Should have 1 PLM add")
        }

        @Test
        fun `painting a pattern on matching tiles adds the missing PLM once`() {
            val tileWord = 0x40 or (0x9 shl 12)
            writeWord(0, 0, tileWord)
            writeBts(0, 0, 0x00)

            val plmKey = 0L
            val brush = TileBrush(
                tiles = listOf(listOf(0x40)),
                blockType = 0x9,
                plmOverrides = mapOf(plmKey to Pair(0xB76F, 0x8000)),
                btsOverrides = mapOf(plmKey to 0x00)
            )
            state.setBrushForTest(brush)
            state.setRoomIdForTest(0x91F8)

            val undoBefore = state.undoStack.size
            state.beginStroke()
            assertTrue(state.paintAt(0, 0))
            state.endStroke()

            assertEquals(undoBefore + 1, state.undoStack.size)
            val operation = state.undoStack.last()
            assertTrue(operation.edits.isEmpty())
            assertEquals(0xB76F, operation.plmAdds.single().plmId)
            val station = state.getPlmsAt(0, 0).single()
            assertEquals(0xB76F, station.id)

            state.beginStroke()
            assertFalse(state.paintAt(0, 0))
            state.endStroke()
            assertEquals(undoBefore + 1, state.undoStack.size)
            assertEquals(listOf(station), state.getPlmsAt(0, 0))

            assertTrue(state.undo())
            assertTrue(state.getPlmsAt(0, 0).isEmpty())
            assertEquals(tileWord, state.readBlockWord(0, 0))
            assertEquals(0x00, state.readBts(0, 0))
        }
    }

    @Nested
    inner class SaveStationSpawns {
        @BeforeEach
        fun setUpRoom() { state.initTestLevel(blocksWide = 16, blocksTall = 16) }

        @Test
        fun `repainting an existing save station preserves its AreaSave index`() {
            state.setRoomIdForTest(0x93D5)
            state.addPlm(0xB76F, 5, 11, 2)
            val brush = TileBrush(
                tiles = listOf(listOf(0x40)),
                blockType = 0x8,
                plmOverrides = mapOf(0L to Pair(0xB76F, 0x8000)),
            )
            state.setBrushForTest(brush)

            state.beginStroke()
            state.paintAt(5, 11)
            state.endStroke()

            val station = state.workingPlms.single { it.id == 0xB76F && it.x == 5 && it.y == 11 }
            assertEquals(2, station.param and 0xFF)
            val spawns = state.project.rooms.getValue(state.project.roomKey(0x93D5)).saveStationSpawns
            assertEquals(listOf(2), spawns.map { it.saveIndex })
        }

        @Test
        fun `adding save station creates auto-derived spawn override`() {
            state.setRoomIdForTest(0x93D5)

            state.addPlm(0xB76F, 5, 11, 0x8000)

            val roomEdits = state.project.rooms[state.project.roomKey(0x93D5)]
            assertNotNull(roomEdits)
            val spawn = roomEdits!!.saveStationSpawns.single()
            assertEquals(0, spawn.area)
            assertEquals(0, spawn.saveIndex)
            assertEquals(0x93D5, spawn.roomId)
            assertEquals(0xFFE0, spawn.samusX)
            assertEquals(152, spawn.samusY)
            assertTrue(spawn.autoDerived)
        }

        @Test
        fun `adding a Crateria save station does not overwrite the gunship load slot`() {
            val romParser = TestRomHelper.loadRomParser() ?: return
            val room = romParser.readRoomHeader(0x93D5) ?: return
            state.loadRoom(room.roomId, romParser, room)

            state.addPlm(0xB76F, 1, 1, 0x8000)

            val added = state.workingPlms.single { it.id == 0xB76F && it.x == 1 && it.y == 1 }
            assertEquals(2, added.param and 0xFF)
            val spawn = state.project.rooms.getValue(state.project.roomKey(room.roomId))
                .saveStationSpawns.single { it.saveIndex == 2 }
            assertEquals(room.roomId, spawn.roomId)
            assertEquals(0x91F8, romParser.readSaveEntry(0, 0)?.roomId)
        }

        @Test
        fun `adding a ninth save station is rejected without partial editor state`() {
            state.setRoomIdForTest(0x93D5)
            for (index in 0 until RomParser.SAVE_STATION_SLOT_COUNT) {
                state.addPlm(0xB76F, index, 1, 0x8000 or index)
            }
            val plmsBefore = state.workingPlms.toList()
            val editsBefore = state.project.rooms.getValue(state.project.roomKey(0x93D5)).plmChanges.toList()
            val spawnsBefore = state.project.rooms.getValue(state.project.roomKey(0x93D5)).saveStationSpawns.toList()
            val undoBefore = state.undoStack.toList()

            state.addPlm(0xB76F, 9, 1, 0x8000)

            assertEquals(plmsBefore, state.workingPlms)
            assertEquals(editsBefore, state.project.rooms.getValue(state.project.roomKey(0x93D5)).plmChanges)
            assertEquals(spawnsBefore, state.project.rooms.getValue(state.project.roomKey(0x93D5)).saveStationSpawns)
            assertEquals(undoBefore, state.undoStack)
            assertTrue(state.statusMessage.contains("all 8 runtime save slots are in use"))
        }

        @Test
        fun `save station brush rolls back its entire stamp when slots are exhausted`() {
            state.setRoomIdForTest(0x93D5)
            for (index in 0 until RomParser.SAVE_STATION_SLOT_COUNT) {
                state.addPlm(0xB76F, index, 1, 0x8000 or index)
            }
            val roomKey = state.project.roomKey(0x93D5)
            val wordsBefore = listOf(state.readBlockWord(0, 0), state.readBlockWord(1, 0))
            val plmsBefore = state.workingPlms.toList()
            val editsBefore = state.project.rooms.getValue(roomKey).plmChanges.toList()
            val spawnsBefore = state.project.rooms.getValue(roomKey).saveStationSpawns.toList()
            val undoBefore = state.undoStack.toList()
            state.setBrushForTest(
                TileBrush(
                    tiles = listOf(listOf(0x40, 0x41)),
                    blockType = 0x8,
                    plmOverrides = mapOf(1L to Pair(0xB76F, 0x8000)),
                )
            )

            state.beginStroke()
            assertFalse(state.paintAt(0, 0))
            state.endStroke()

            assertEquals(wordsBefore, listOf(state.readBlockWord(0, 0), state.readBlockWord(1, 0)))
            assertEquals(plmsBefore, state.workingPlms)
            assertEquals(editsBefore, state.project.rooms.getValue(roomKey).plmChanges)
            assertEquals(spawnsBefore, state.project.rooms.getValue(roomKey).saveStationSpawns)
            assertEquals(undoBefore, state.undoStack)
            assertTrue(state.statusMessage.contains("all 8 runtime save slots are in use"))
        }

        @Test
        fun `removing save station cleans generated spawn override`() {
            state.setRoomIdForTest(0x93D5)
            state.addPlm(0xB76F, 5, 11, 0x8000)

            state.removePlm(5, 11, 0xB76F)

            val roomEdits = state.project.rooms[state.project.roomKey(0x93D5)]
            assertNotNull(roomEdits)
            assertTrue(roomEdits!!.saveStationSpawns.isEmpty())
        }

        @Test
        fun `reset save station spawn replaces manual override with auto-derived values`() {
            val romParser = TestRomHelper.loadRomParser() ?: return
            state.setRoomIdForTest(0x93D5)
            state.addPlm(0xB76F, 5, 11, 0x8000)

            state.updateSaveStationSpawnPosition(area = 0, saveIndex = 0, samusX = 12, samusY = 34, romParser)
            var spawn = state.project.rooms[state.project.roomKey(0x93D5)]!!.saveStationSpawns.single()
            assertEquals(12, spawn.samusX)
            assertEquals(34, spawn.samusY)
            assertFalse(spawn.autoDerived)

            state.resetSaveStationSpawnToAuto(state.workingPlms.single { it.id == 0xB76F })

            spawn = state.project.rooms[state.project.roomKey(0x93D5)]!!.saveStationSpawns.single()
            assertEquals(0xFFE0, spawn.samusX)
            assertEquals(152, spawn.samusY)
            assertTrue(spawn.autoDerived)
        }

        @Test
        fun `removing save station cleans manual spawn override`() {
            val romParser = TestRomHelper.loadRomParser() ?: return
            state.setRoomIdForTest(0x93D5)
            state.addPlm(0xB76F, 5, 11, 0x8000)
            state.updateSaveStationSpawnPosition(area = 0, saveIndex = 0, samusX = 12, samusY = 34, romParser)

            state.removePlm(5, 11, 0xB76F)

            val roomEdits = state.project.rooms[state.project.roomKey(0x93D5)]
            assertNotNull(roomEdits)
            assertTrue(roomEdits!!.saveStationSpawns.isEmpty())
        }
    }

    @Nested
    inner class LearnedRoomProposalIntegration {
        private fun proposal(words: IntArray): LearnedRoomProposal = LearnedRoomProposal(
            schemaVersion = 1,
            kind = "smedit-room-proposal",
            generator = LearnedRoomProposalGenerator(seed = 77),
            source = LearnedRoomProposalSource(roomId = 0x92FD, roomIdHex = "0x92FD"),
            tileset = 0,
            widthScreens = 1,
            heightScreens = 1,
            widthBlocks = 16,
            heightBlocks = 16,
            layer1Words = words.toList(),
            bts = List(words.size) { 0 },
        )

        @Test
        fun `reviewed learned candidate applies and undoes as one operation`() {
            state.initTestLevel(16, 16)
            state.setRoomIdForTest(0x92FD)
            val words = IntArray(16 * 16)
            words[5 * 16 + 5] = 0x8120
            val candidate = state.prepareLearnedRoomProposals(
                listOf(proposal(words)),
                romParser = null,
            ).single()

            val applied = state.applyLearnedRoomProposal(candidate)

            assertEquals(1, applied)
            assertEquals(0x8120, state.readBlockWord(5, 5))
            assertEquals(1, state.undoStack.size)
            assertTrue(state.undo())
            assertEquals(0, state.readBlockWord(5, 5))
        }

        @Test
        fun `open learned gallery can switch between reviewed candidates`() {
            state.initTestLevel(16, 16)
            state.setRoomIdForTest(0x92FD)
            val firstWords = IntArray(16 * 16).also { it[5 * 16 + 5] = 0x8120 }
            val secondWords = IntArray(16 * 16).also { it[6 * 16 + 6] = 0x8121 }
            val candidates = state.prepareLearnedRoomProposals(
                listOf(proposal(firstWords), proposal(secondWords)),
                romParser = null,
            )
            val first = candidates.first { it.words[5 * 16 + 5] == 0x8120 }
            val second = candidates.first { it.words[6 * 16 + 6] == 0x8121 }

            state.applyLearnedRoomProposal(first, candidates)
            val switched = state.applyLearnedRoomProposal(second, candidates)

            assertEquals(2, switched)
            assertEquals(0, state.readBlockWord(5, 5))
            assertEquals(0x8121, state.readBlockWord(6, 6))
            assertEquals(2, state.undoStack.size)
            assertTrue(state.undo())
            assertEquals(0x8120, state.readBlockWord(5, 5))
            assertEquals(0, state.readBlockWord(6, 6))
            assertTrue(state.undo())
            assertEquals(0, state.readBlockWord(5, 5))
        }

        @Test
        fun `candidate cannot apply after room changed since preview`() {
            state.initTestLevel(16, 16)
            state.setRoomIdForTest(0x92FD)
            val candidateWords = IntArray(16 * 16).also { it[5 * 16 + 5] = 0x8120 }
            val candidate = state.prepareLearnedRoomProposals(
                listOf(proposal(candidateWords)),
                romParser = null,
            ).single()
            state.applyBulkEdits(
                "Intervening edit",
                listOf(TileEdit(3, 3, 0, 0x8121)),
            )

            val error = assertThrows(IllegalArgumentException::class.java) {
                state.applyLearnedRoomProposal(candidate)
            }

            assertTrue(error.message.orEmpty().contains("changed after preview"))
        }
    }

    // ── Gate pattern removal ──────────────────────────────────────

    @Nested
    inner class GatePatternRemoval {
        @Test
        fun `seedBuiltInPatterns removes existing gate patterns`() {
            // Add a fake gate pattern
            val gatePattern = TilePattern(
                id = "builtin_gate_blue_left",
                name = "Gate: Blue (Left)",
                cols = 1, rows = 4, builtIn = true,
                cells = mutableListOf(
                    PatternCell(0x342, blockType = 0x8),
                    PatternCell(0x343, blockType = 0x8),
                    PatternCell(0x343, blockType = 0x8),
                    PatternCell(0x342, blockType = 0x8)
                )
            )
            state.project.patterns.add(gatePattern)
            assertTrue(state.project.patterns.any { it.id == "builtin_gate_blue_left" })

            // seedBuiltInPatterns requires a RomParser, pass null to just run migration
            state.seedBuiltInPatterns(null)

            assertFalse(state.project.patterns.any { it.id == "builtin_gate_blue_left" },
                "Gate pattern should be removed after seeding")
        }
    }

    // ── testMode prevents disk I/O ───────────────────────────────

    @Nested
    inner class TestMode {
        @Test
        fun `testMode true prevents pattern save to disk`() {
            assertTrue(state.testMode, "testMode should be set in setUp")
            val testHome = File(System.getProperty("user.home"))
            assertEquals("user-home", testHome.name, "tests must use an isolated home directory")
            val patternFile = File(testHome, ".smedit/patterns/cre.json")
            val before = patternFile.takeIf { it.isFile }?.readBytes()

            val pat = state.addPattern("ephemeral", cols = 1, rows = 1)
            assertNotNull(pat)
            val afterAdd = patternFile.takeIf { it.isFile }?.readBytes()
            assertTrue(
                (before == null && afterAdd == null) ||
                    (before != null && afterAdd != null && before.contentEquals(afterAdd)),
                "test-mode addPattern must not write the shared pattern library",
            )

            state.removePattern(pat.id)
        }
    }
}
