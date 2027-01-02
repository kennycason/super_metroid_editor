package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.runBlocking
import com.supermetroid.editor.asm.AsmProjectTestFixture
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.LibraryBackgroundEdits
import com.supermetroid.editor.data.StateDataChange
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.data.TileDefaultOverride
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.TilesetGridData
import java.io.File
import java.util.UUID
import org.junit.jupiter.api.io.TempDir
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class SwitchTemplateTest {
    @TempDir lateinit var directory: File

    @Test
    fun `original indexed pairs fit four pieces and round trip the sprite editor sheet`() {
        for (template in SwitchTemplates.defaults) {
            val art = SwitchArtwork(template)
            assertTrue(art.pieces.size in 1..4, template.name)
            assertEquals(template, template.withSheet(template.sheet()))
            val slots = art.pieces.indices.toList()
            for ((i, frame) in template.frames.withIndex()) {
                val words = art.frameWords(i, slots)
                for (n in frame.indices) {
                    val x = n % 16
                    val y = n / 16
                    val word = words[x / 8 + y / 8 * 2]
                    val mask = listOf(0, 7, 56, 63)[word ushr 14]
                    assertEquals(frame[n].digitToInt(16), art.pieces[word and 1023][(x % 8 + y % 8 * 8) xor mask])
                }
            }
            if (template.sink) assertTrue(template.pressed!!.take(128).all { it == '0' })
        }
    }

    @Test
    fun `library is local and copies never replace the builtins`() {
        val library = SwitchTemplateLibrary(directory)
        val original = SwitchTemplates.defaults.first()
        assertFails { library.save(original) }
        assertFails { library.delete(original) }
        val clone = original.copy(id = UUID.randomUUID().toString(), name = "My plate")
        library.save(clone)
        val edited = clone.withSheet(clone.sheet().apply { this[0] = 8 })
        library.save(edited)
        assertEquals(SwitchTemplates.defaults + edited, library.load { fail(it) })
        assertFails { library.save(edited.copy(id = "../other")) }
        library.delete(edited)
        assertEquals(SwitchTemplates.defaults, library.load { fail(it) })
    }

    private fun editor(parser: RomParser) = EditorState().apply {
        testMode = true
        val base = File(directory, "base.sfc").apply { writeBytes(parser.getRomData()) }
        initForProject(File(directory, "test.smedit"), SmEditProject(base.path))
        loadRoom(0x91F8, parser, requireNotNull(parser.readRoomHeader(0x91F8)))
    }

    private fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
    private fun TilesetGridData.tile(index: Int) = IntArray(256) { p ->
        pixels[(index / gridCols * 16 + p / 16) * width + index % gridCols * 16 + p % 16]
    }
    private fun ComposeScene.nodes() = roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun ComposeScene.click(label: String) {
        val button = nodes().firstOrNull { node ->
            node.config.contains(SemanticsActions.OnClick) && walk(node).any { child ->
                label in child.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() ||
                    child.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
            }
        }
        assertTrue(assertNotNull(button, label).config[SemanticsActions.OnClick].action!!.invoke())
    }

    @Test
    fun `gallery manages local copies and stages both CRE destinations without a project edit`() = runBlocking<Unit> {
        val editor = editor(TestRomHelper.requireRomParser())
        val library = SwitchTemplateLibrary(File(directory, "library"))
        var staged: SwitchPlacement? = null
        val slots = editor.switchTemplateSpaces().cre.available
        for (step in 1..2) {
            withHeadlessComposeScene(Constraints(maxWidth = 960, maxHeight = 720), content = {
                MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) {
                    Surface(Modifier.fillMaxSize()) {
                        Box {
                            SwitchTemplateBrowser(editor, ShotSwitch.Trigger.PRESSURE, null, library, {}) { staged = it }
                        }
                    }
                }
            }, afterTest = { surface ->
                val file = File("build/test-output/switch-library-$step.png").apply { parentFile.mkdirs() }
                surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { file.writeBytes(it.bytes) } }
            }) { scene, render ->
                if (step == 1) {
                    scene.click("+ New"); render()
                    scene.click("Pressed frame"); render()
                    scene.click("Cancel"); render()
                    scene.click("Clone"); render()
                    scene.click("Edit pixels"); render()
                    scene.click("Close"); render()
                    scene.click("Save template"); render()
                    assertEquals(1, library.load { fail(it) }.count { !it.builtIn })
                    scene.click("Edit"); render()
                    scene.click("Cancel"); render()
                    scene.click("Delete"); render()
                    scene.click("Confirm delete"); render()
                    assertEquals(SwitchTemplates.defaults, library.load { fail(it) })
                } else {
                    scene.click("Plate ↑"); render()
                    scene.click("Shared CRE"); render()
                    scene.click("Choose CRE tiles"); render()
                    scene.click("Template destination #${slots[3]}"); render()
                    scene.click("Template destination #${slots[4]}"); render()
                    scene.click("Preview in room"); render()
                    assertEquals(listOf(slots[3], slots[4]), staged?.destinations)
                    assertNull(editor.project.customGfx.creGfx)
                    assertNull(editor.project.customGfx.creTileTable)
                }
            }
        }
    }

    @Test
    fun `compressed table fallback keeps the original design intact`() = runBlocking<Unit> {
        val editor = editor(TestRomHelper.requireRomParser())
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val gate = editor.workingPlms.single { it.id == 0xC82A && it.x == 29 }
        val space = editor.switchTemplateSpaces().cre
        val first = space.plan(SwitchTemplates.defaults[2], space.available.take(2))
        editor.placeTemplateSwitch(ShotSwitch.create(47, 76, gate, first.artIds.first(), first.template.trigger,
            SwitchOptions(pressedArt = first.artIds.last())), first)
        val library = SwitchTemplateLibrary(File(directory, "library"))
        var staged: SwitchPlacement? = null
        withHeadlessComposeScene(Constraints(maxWidth = 760, maxHeight = 620), content = {
            MaterialTheme {
                SwitchTemplateBrowser(editor, ShotSwitch.Trigger.COLLISION, null, library, {}) { staged = it }
            }
        }) { scene, render ->
            scene.click("Square"); render()
            scene.click("Shared CRE"); render()
            scene.click("Choose CRE tiles"); render()
            scene.click("Try resting tile only"); render()
            scene.click("Preview in room"); render()
            assertEquals(SwitchTemplates.defaults[3].restingOnly(), staged?.template)
            assertEquals(1, staged?.artIds?.size)
            assertNotNull(SwitchTemplates.defaults[3].pressed)
            assertContentEquals(first.after.table, editor.tileGraphics!!.getRawCreTileTable())
        }
    }

    @Test
    fun `new contact switches preview paired sprites and switching back restores shot art without installing tiles`() = runBlocking<Unit> {
        val editor = editor(TestRomHelper.requireRomParser())
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val before = editor.workingPlms.toList()
        val expanded = mutableStateOf(true)
        var guide: ShotSwitchGuide? = null
        withHeadlessComposeScene(Constraints(maxWidth = 960, maxHeight = 720), content = {
            MaterialTheme {
                ShotSwitchControls(editor, 47, 76, null, { guide = it }, expanded.value, { expanded.value = it },
                    initialTrigger = ShotSwitch.Trigger.COLLISION)
            }
        }) { scene, render ->
            for (trigger in listOf(ShotSwitch.Trigger.COLLISION, ShotSwitch.Trigger.PRESSURE)) {
                if (trigger == ShotSwitch.Trigger.PRESSURE) {
                    scene.click("Pressure")
                    render()
                }
                val button = assertNotNull(guide).button
                assertEquals(trigger, ShotSwitch.trigger(button.id))
                assertEquals(trigger == ShotSwitch.Trigger.PRESSURE, button.switchOptions.halfHeight)
                assertNotNull(button.switchOptions.pressedArt)
                val rest = assertNotNull(guide?.previewPixels)
                scene.click("Preview")
                render()
                assertFalse(rest.contentEquals(assertNotNull(guide?.previewPixels)))
            }
            scene.click("Shot")
            render()
            val shot = assertNotNull(guide).button
            assertEquals(ShotSwitch.DEFAULT_ART, ShotSwitch.art(shot.id))
            assertEquals(SwitchOptions.DEFAULT, shot.switchOptions)
            scene.click("Cancel")
            render()
            assertFalse(expanded.value)
            assertEquals(before, editor.workingPlms)
            assertTrue(editor.project.customGfx.varGfx.isEmpty())
            assertNull(editor.project.customGfx.creGfx)
        }
    }

    @Test
    fun `room switch stages a template then cancels without writing artwork`() = runBlocking<Unit> {
        val editor = editor(TestRomHelper.requireRomParser())
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val expanded = mutableStateOf(true)
        var guide: ShotSwitchGuide? = null
        withHeadlessComposeScene(Constraints(maxWidth = 960, maxHeight = 720), content = {
            MaterialTheme {
                ShotSwitchControls(editor, 47, 76, null, { guide = it }, expanded.value, { expanded.value = it })
            }
        }) { scene, render ->
            scene.click("Change"); render()
            scene.click("Library…"); render()
            scene.click("Plate ↓"); render()
            scene.click("Choose area tiles"); render()
            scene.click("Preview in room"); render()
            assertTrue(assertNotNull(guide).button.switchOptions.halfHeight)
            val rest = assertNotNull(guide?.previewPixels)
            scene.click("Preview"); render()
            assertFalse(rest.contentEquals(guide?.previewPixels))
            scene.click("Cancel"); render()
            assertFalse(expanded.value)
            assertTrue(editor.project.customGfx.varGfx.isEmpty())
            assertTrue(editor.project.customGfx.tileTables.isEmpty())
            assertNull(editor.project.customGfx.creGfx)
            assertNull(editor.project.customGfx.creTileTable)
        }
    }

    @Test
    fun `room and library buttons commit visible tiles from a short inspector and survive saving`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val header = assertNotNull(parser.readRoomHeader(0x91F8))
        val editor = editor(parser)
        assertTrue(editor.loadEditorTileset(0, parser))
        val tileset = TilesetEditorState().apply { refreshGrid(editor.editorTileGraphics) }
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        assertTrue(editor.saveProject(parser))
        val file = File(directory, "test.smedit")

        suspend fun place(x: Int, y: Int, name: String, edit: Boolean = false, preview: Boolean = false) {
            val template = SwitchTemplates.defaults.single { it.name == name }
            val word = editor.readBlockWord(x, y)
            val before = editor.workingPlms.toList()
            var refreshes = 0
            withHeadlessComposeScene(Constraints(maxWidth = 1080, maxHeight = 660), content = {
                MaterialTheme {
                    Box {
                        TilePropertiesPanel(x, y, word and 1023, word ushr 12, editor.readBts(x, y),
                            editorState = editor, romParser = parser, rooms = emptyList(), roomHeader = header,
                            roomId = editor.currentRoomId, emulatorConnected = false, onMoveSamusHere = null,
                            onDismiss = {}, onEditTilePixels = { _, _ -> }, onTilePixelsApplied = {
                                tileset.refreshGrid(editor.editorTileGraphics)
                                refreshes++
                            })
                    }
                }
            }) { scene, render ->
                // A semantic click can invoke a button completely outside the scroll viewport.
                suspend fun clickAt(label: String) {
                    val button = scene.roots.reversed().flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
                        .first { node -> node.config.contains(SemanticsActions.OnClick) && walk(node).any { child ->
                            child.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
                        } }
                    val bounds = button.boundsInWindow
                    assertTrue(bounds.height >= 24f && bounds.width >= 24f, "$label is clipped to $bounds")
                    scene.sendPointerEvent(PointerEventType.Move, bounds.center)
                    scene.sendPointerEvent(PointerEventType.Press, bounds.center, button = PointerButton.Primary)
                    scene.sendPointerEvent(PointerEventType.Release, bounds.center, button = PointerButton.Primary)
                    repeat(3) { render() }
                }
                clickAt(if (edit) "Edit pressure switch" else "+ Add Switch")
                clickAt("Change")
                clickAt("Library…")
                clickAt(name)
                clickAt("Choose area tiles")
                if (preview) clickAt("Preview in room")
                assertFalse(editor.dirty)
                assertEquals(before, editor.workingPlms)
                assertEquals(0, refreshes)
                clickAt(if (edit) "Apply switch" else "Place switch")
                assertTrue(editor.dirty, editor.statusMessage)
                assertEquals(1, refreshes)
                val placed = editor.workingPlms.single { it.x == x && it.y == y }
                val labels = scene.nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
                for (tile in listOf(ShotSwitch.art(placed.id), assertNotNull(placed.switchOptions.pressedArt))) {
                    assertContains(labels, "Tileset #0 · Tile #$tile")
                }
            }
            val button = editor.workingPlms.single { it.x == x && it.y == y }
            assertEquals(template.trigger, ShotSwitch.trigger(button.id))
            assertEquals(template.sink, button.switchOptions.halfHeight)
            assertEquals(29, ShotSwitch.targetX(button))
            assertEquals(71, ShotSwitch.targetY(button))
            assertTrue(editor.saveProject(parser))
            val reopened = EditorState().apply {
                testMode = true
                initForProject(file, ProjectFileService.loadProject(file))
                loadRoom(header.roomId, parser, header)
                assertTrue(loadEditorTileset(0, parser))
            }
            val savedGrid = assertNotNull(reopened.editorTileGraphics?.renderTilesetGrid())
            assertTrue(button in reopened.workingPlms)
            val room = assertNotNull(MapRenderer(parser, reopened.tileGraphics).renderRoomFromLevelData(
                header, assertNotNull(reopened.workingLevelData), reopened.workingPlms, reopened.workingEnemies))
            val palette = editor.tileGraphics!!.getPalettes()!![template.palette].apply { this[0] = 0 }
            val ids = listOf(ShotSwitch.art(button.id), assertNotNull(button.switchOptions.pressedArt))
            template.frames.forEachIndexed { i, frame ->
                val pixels = IntArray(256) { palette[frame[it].digitToInt(16)] }
                assertContains(editor.addedEditorMetatiles(), ids[i])
                assertContains(reopened.addedEditorMetatiles(), ids[i])
                assertContentEquals(pixels, assertNotNull(tileset.gridData).tile(ids[i]))
                assertContentEquals(pixels, savedGrid.tile(ids[i]))
                assertContentEquals(pixels, editor.editorTileGraphics!!.switchPixels(ids[i]))
                assertContentEquals(pixels, reopened.tileGraphics!!.switchPixels(ids[i]))
                if (i == 0) for (p in pixels.indices) if (pixels[p] != 0) {
                    assertEquals(pixels[p], room.pixels[(y * 16 + p / 16) * room.width + x * 16 + p % 16])
                }
            }
        }
        place(43, 71, "Round", preview = true)
        place(47, 76, "Plate ↑")
        place(47, 76, "Plate ↓", edit = true)
    }

    @Test
    fun `added tiles reveal both area frames on a small canvas even after panning or reopening without a room`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val gate = editor.workingPlms.single { it.id == 0xC82A && it.x == 29 }
        val space = editor.switchTemplateSpaces().area
        val plan = space.plan(SwitchTemplates.defaults.first(), space.available.take(2))
        val (rest, pressed) = plan.destinations
        val draft = ShotSwitch.create(47, 76, gate, rest, plan.template.trigger,
            SwitchOptions(pressedArt = pressed, halfHeight = true))
        editor.placeTemplateSwitch(draft, plan)
        assertTrue(editor.undo())
        assertFalse(draft in editor.workingPlms)
        assertTrue(editor.saveProject(parser))
        val file = File(directory, "test.smedit")
        val reopened = EditorState().apply {
            testMode = true
            initForProject(file, ProjectFileService.loadProject(file))
            assertTrue(loadEditorTileset(1, parser))
            assertTrue(addedEditorMetatiles().isEmpty())
            assertTrue(loadEditorTileset(0, parser))
            assertEquals(setOf(rest, pressed), addedEditorMetatiles().toSet())
        }
        val tileset = TilesetEditorState().apply { refreshGrid(reopened.editorTileGraphics) }
        withHeadlessComposeScene(Constraints.fixed(540, 360), content = {
            MaterialTheme { TilesetCanvas(parser, reopened, tileset, Modifier.fillMaxSize()) }
        }) { scene, render ->
            fun grid() = scene.nodes().single {
                "Tileset grid" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            }
            suspend fun reveal(tile: Int) {
                scene.click("Area #$tile")
                assertEquals(tile, reopened.editorSelectedMetatile)
                awaitComposeValue(render, "Both axes must reveal tile #$tile") {
                    val area = grid()
                    val x = (tile % 32) * 32f - area.config[SemanticsProperties.HorizontalScrollAxisRange].value()
                    val y = (tile / 32) * 32f - area.config[SemanticsProperties.VerticalScrollAxisRange].value()
                    Unit.takeIf { x >= 0 && y >= 0 && x + 32 <= area.boundsInRoot.width && y + 32 <= area.boundsInRoot.height }
                }
            }
            reveal(rest)
            val center = grid().boundsInRoot.center
            scene.sendPointerEvent(PointerEventType.Scroll, center, scrollDelta = Offset(-1024f, -1024f))
            render()
            assertEquals(0f, grid().config[SemanticsProperties.VerticalScrollAxisRange].value())
            reveal(rest)
            reveal(pressed)
            assertFalse(reopened.dirty)
        }
    }

    @Test
    fun `ASM source switch uses the shared graphic assets`() {
        val fixture = AsmProjectTestFixture.create(directory)
        val parser = RomParser(fixture.rom)
        val project = SmEditProject(fixture.romFile.path).apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        }
        val editor = EditorState().apply {
            testMode = true
            initForProject(fixture.projectFile, project)
            loadRoom(0x91F8, parser, requireNotNull(parser.readRoomHeader(0x91F8)))
            addPlm(0xC82A, 29, 71, 0x8000)
        }
        val space = editor.switchTemplateSpaces().cre
        val plan = space.plan(SwitchTemplates.defaults[2], space.available.take(2))
        val gate = assertNotNull(editor.workingPlms.find { it.id == 0xC82A }, editor.statusMessage)
        val draft = ShotSwitch.create(47, 76, gate, plan.destinations[0], plan.template.trigger,
            SwitchOptions(pressedArt = plan.destinations[1]))
        editor.placeTemplateSwitch(draft, plan)
        assertNull(project.customGfx.creGfx)
        assertNull(project.customGfx.creTileTable)
        val logs = mutableListOf<String>()
        val built = assertNotNull(ProjectFileService.buildRom(project, parser, logs::add, logs::add, fixture.projectFile.path), logs.joinToString("\n"))
        val output = TileGraphics(RomParser(built.resultRom)).apply { assertTrue(loadTileset(0)) }
        assertContentEquals(plan.after.graphics, output.getRawCreGfx())
        assertContentEquals(plan.after.table, output.getRawCreTileTable())
    }

    @Test
    fun `areawide references, shared room operations and patches disqualify reserved slots`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val tiles = editor.switchTemplateSpaces().cre.available
        val other = TileGraphics(parser).apply {
            assertTrue(loadTileset(13))
            assertTrue(setMetatileWord(300, 0, 0x28D))
        }
        editor.project.customGfx.tileTables["13"] = java.util.Base64.getEncoder().encodeToString(other.getRawVarTileTable())
        val room = editor.project.getOrCreateRoom(0x92FD)
        room.levelResourceOperations["level-1"] = mutableListOf(EditOperation("Layer 2", edits =
            listOf(TileEdit(0, 0, 0, 0x400 or tiles[0], layer = 2))))
        val gate = RomParser.PlmEntry(0xC82A, 3, 4, 0x8000)
        val button = ShotSwitch.create(1, 5, gate, tiles[1], options = SwitchOptions(pressedArt = tiles[2]))
        room.plmChanges += button.change("add")
        val space = editor.switchTemplateSpaces().cre
        assertTrue(tiles.take(3).none { it in space.available })
        assertEquals(3, space.slots.size)
        assertFalse(0x28D in space.slots)
        assertNotNull(space.problem(SwitchArtwork(SwitchTemplates.defaults.first())))
        assertNull(space.problem(SwitchArtwork(SwitchTemplates.defaults[2])))
        editor.project.patches += PatchRepository.loadBundledPatches().single { it.id == BeamAmmoPatch.PATCH_ID }.apply { enabled = true }
        val blocked = editor.switchTemplateSpaces().cre
        assertTrue(blocked.slots.isEmpty())
        assertContains(assertNotNull(blocked.limitation), "Beam Ammo")
    }

    @Test
    fun `two compact designs can coexist and an oversized pair is refused`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val gate = editor.workingPlms.single { it.id == 0xC82A && it.x == 29 }
        val custom = SwitchTemplates.defaults.first().copy(rest = "f" + SwitchTemplates.defaults.first().rest.drop(1))
        assertEquals(5, SwitchArtwork(custom).pieces.size)
        assertNotNull(editor.switchTemplateSpaces().cre.problem(SwitchArtwork(custom)))
        val plans = listOf(SwitchTemplates.defaults[2], SwitchTemplates.defaults[4]).mapIndexed { index, template ->
            val space = editor.switchTemplateSpaces().cre
            assertEquals(4 - index * 2, space.slots.size)
            if (index == 1) {
                val square = SwitchTemplates.defaults[3]
                val tooLarge = space.plan(square, space.available.take(2))
                assertContains(assertFails { editor.validateSwitchResources(tooLarge) }.message.orEmpty(), "compressed bytes")
                editor.validateSwitchResources(space.plan(square.restingOnly(), space.available.take(1)))
            }
            val plan = space.plan(template, space.available.take(template.tileCount))
            if (index == 1) assertEquals(plan.artIds.first() or 0x800, plan.artIds.last())
            val draft = ShotSwitch.create(47 + index, 76, gate, plan.artIds[0], template.trigger,
                SwitchOptions(pressedArt = plan.artIds[1]))
            editor.placeTemplateSwitch(draft, plan)
            plan
        }
        assertTrue(editor.switchTemplateSpaces().cre.slots.isEmpty())
        for (plan in plans) {
            assertEquals(plan.destinations, editor.switchTemplateSpaces().cre.existing(plan.template))
            plan.destinations.forEachIndexed { i, tile -> assertContentEquals(plan.previews[i], editor.tileGraphics!!.renderMetatile(tile)) }
        }
        assertTrue(editor.undo())
        assertEquals(plans.last().destinations, editor.switchTemplateSpaces().cre.existing(plans.last().template))
    }

    @Test
    fun `all pairs fit a clean ROM with no writes on preview`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val space = editor.switchTemplateSpaces().cre
        assertEquals(4, space.slots.size)
        assertTrue(space.available.size >= 2)
        assertTrue(space.available.none { it in 0x8E..0x95 || it == 255 || it in 0xD8..0xDB })
        for (template in SwitchTemplates.defaults) {
            val plan = space.plan(template, space.available.take(template.tileCount))
            editor.validateSwitchResources(plan)
            assertFalse(plan.reuse)
            val palette = editor.tileGraphics!!.getPalettes()!![template.palette].apply { this[0] = 0 }
            template.frames.forEachIndexed { i, frame ->
                assertContentEquals(IntArray(256) { palette[frame[it].digitToInt(16)] }, plan.previews[i])
            }
        }
        assertNull(editor.project.customGfx.creGfx)
        assertNull(editor.project.customGfx.creTileTable)
        assertFails { space.plan(SwitchTemplates.defaults.first(), listOf(255, space.available.first())) }
        assertFails { space.plan(SwitchTemplates.defaults.first(), List(2) { space.available.first() }) }
    }

    @Test
    fun `stale destination refused then pressure art and half-height survive save and export`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        assertTrue(editor.loadEditorTileset(0, parser))
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val gate = editor.workingPlms.single { it.id == 0xC82A && it.x == 29 }
        val space = editor.switchTemplateSpaces().cre
        val tiles = space.available.take(2)
        val plan = space.plan(SwitchTemplates.defaults.first(), tiles)
        val draft = ShotSwitch.create(47, 76, gate, tiles[0], ShotSwitch.Trigger.PRESSURE,
            SwitchOptions(pressedArt = tiles[1], halfHeight = true, toggle = true))
        editor.setTileDefault(13, tiles[1], 0, 1)
        assertFails { editor.placeTemplateSwitch(draft, plan) }
        assertNull(editor.project.customGfx.creGfx)
        assertFalse(draft in editor.workingPlms)
        editor.clearTileDefault(13, tiles[1])
        editor.placeTemplateSwitch(draft, plan)
        assertTrue(draft in editor.workingPlms)
        assertEquals(tiles.toSet(), editor.addedEditorMetatiles().toSet())
        assertEquals(TileDefaultOverride(8, 0), editor.project.getTileDefault(0, tiles[0]))
        assertEquals(TileDefaultOverride(1, 0), editor.project.getTileDefault(0, tiles[1]))
        val installed = editor.switchTemplateSpaces().cre
        assertTrue(installed.slots.isEmpty())
        assertEquals(tiles, installed.existing(plan.template))
        assertTrue(installed.plan(plan.template, tiles).reuse)
        assertNotNull(installed.problem(SwitchArtwork(SwitchTemplates.defaults.last())))
        assertTrue(editor.saveProject(parser))
        val project = ProjectFileService.loadProject(File(directory, "test.smedit"))
        val built = assertNotNull(RomExporter(project, parser).build())
        val output = RomParser(built.resultRom)
        assertTrue(output.parseRoomStatesWithData(0x91F8).any { draft in output.parsePlmSet(it.plmSetPtr) })
        val exported = TileGraphics(output).apply { assertTrue(loadTileset(0)) }
        tiles.forEachIndexed { i, tile ->
            assertContentEquals(plan.previews[i], exported.renderMetatile(tile))
            assertContentEquals(plan.previews[i], editor.editorTileGraphics!!.renderMetatile(tile))
        }
    }

    @Test
    fun `all six area designs coexist survive export and leave the shared tileset pointer owner alone`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        assertTrue(editor.loadEditorTileset(0, parser))
        val original = TileGraphics(parser).apply { assertTrue(loadTileset(1)) }
        val before = editor.switchTemplateSpaces().area
        assertEquals((576..639).toList(), before.slots)
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val gate = editor.workingPlms.single { it.id == 0xC82A && it.x == 29 }
        val plans = SwitchTemplates.defaults.mapIndexed { i, design ->
            val spaces = editor.switchTemplateSpaces()
            val space = spaces.automatic(editor, design)
            assertSame(spaces.area, space)
            val plan = space.plan(design, space.available.take(design.tileCount))
            assertFalse(plan.reuse)
            val draft = ShotSwitch.create(47 + i, 76, gate, plan.artIds.first(), design.trigger,
                SwitchOptions(pressedArt = plan.artIds.last(), halfHeight = design.sink))
            editor.placeTemplateSwitch(draft, plan)
            assertTrue(draft in editor.workingPlms)
            plan
        }
        val installed = editor.switchTemplateSpaces().area
        assertEquals(48, installed.slots.size)
        assertEquals(10, before.available.size - installed.available.size)
        assertNull(editor.project.customGfx.creGfx)
        assertNull(editor.project.customGfx.creTileTable)
        assertTrue(editor.saveProject(parser))
        val project = ProjectFileService.loadProject(File(directory, "test.smedit"))
        val built = RomParser(assertNotNull(RomExporter(project, parser).build()).resultRom)
        val output = TileGraphics(built).apply { assertTrue(loadTileset(0)) }
        for (plan in plans) {
            assertEquals(plan.destinations, installed.existing(plan.template))
            assertTrue(installed.plan(plan.template, plan.destinations).reuse)
            plan.artIds.forEachIndexed { i, art ->
                assertContentEquals(plan.previews[i], output.switchPixels(art))
                assertContentEquals(plan.previews[i], editor.editorTileGraphics!!.switchPixels(art))
            }
        }
        assertContentEquals(original.getRawCreGfx(), output.getRawCreGfx())
        assertContentEquals(original.getRawCreTileTable(), output.getRawCreTileTable())
        assertTrue(output.loadTileset(1))
        assertContentEquals(original.getRawVarGfx(), output.getRawVarGfx())
        assertContentEquals(original.getRawVarTileTable(), output.getRawVarTileTable())
        assertTrue(editor.undo())
        assertEquals(48, editor.switchTemplateSpaces().area.slots.size)
    }

    @Test
    fun `area checks state scope hidden references nonblank pixels and stale destination before committing`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val room = editor.project.getOrCreateRoom(0x91F8)
        val state = room.ensureStateManifest(parser).last()
        state.stateDataChange = StateDataChange(tileset = 1)
        val multi = editor.switchTemplateSpaces(ItemStateScope.ALL_STATES)
        assertEquals(listOf(0, 1), multi.area.tilesets)
        assertSame(multi.area, multi.automatic(editor, SwitchTemplates.defaults.first()))
        assertEquals(listOf(0), editor.switchTemplateSpaces(ItemStateScope.THIS_STATE).area.tilesets)
        state.stateDataChange = StateDataChange(tileset = TileGraphics.KRAID_TILESET)
        assertContains(assertFails { editor.switchTemplateSpaces() }.message.orEmpty(), "This state")
        assertNull(editor.switchTemplateSpaces(ItemStateScope.THIS_STATE).area.limitation)
        state.stateDataChange = null
        val graphics = assertNotNull(editor.tileGraphics)
        val before = editor.switchTemplateSpaces().area
        val first = before.available.first()
        graphics.writePixelIndex(576, 0, 0, 5)
        assertTrue(graphics.setMetatileWord(first, 0, 577 or 0x4000))
        val encoder = java.util.Base64.getEncoder()
        editor.project.customGfx.varGfx["0"] = encoder.encodeToString(graphics.getRawVarGfx())
        editor.project.customGfx.tileTables["0"] = encoder.encodeToString(graphics.getRawVarTileTable())
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val gate = editor.workingPlms.single { it.id == 0xC82A && it.x == 29 }
        state.libraryBackgroundEdits = LibraryBackgroundEdits(0x8999, 32, 32, mapOf(1 to (578 or 0x8000)))
        val space = editor.switchTemplateSpaces().area
        assertEquals((579..639).toList(), space.slots)
        assertFalse(first in space.available)
        val plan = space.plan(SwitchTemplates.defaults.first(), space.available.take(2))
        val draft = ShotSwitch.create(47, 76, gate, plan.artIds.first(), plan.template.trigger,
            SwitchOptions(pressedArt = plan.artIds.last(), halfHeight = true))
        editor.setTileDefault(0, plan.destinations[1], 0, 1)
        assertFails { editor.placeTemplateSwitch(draft, plan) }
        assertFalse(draft in editor.workingPlms)
        assertContentEquals(plan.before.graphics, editor.tileGraphics!!.getRawVarGfx())
        assertContentEquals(plan.before.table, editor.tileGraphics!!.getRawVarTileTable())
    }

    @Test
    fun `all states share tile numbers across tilesets and a changed second bank blocks the whole placement`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        assertTrue(editor.loadEditorTileset(1, parser))
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val gate = editor.workingPlms.single { it.id == 0xC82A && it.x == 29 }
        val state = editor.project.getOrCreateRoom(0x91F8).ensureStateManifest(parser).first()
        state.stateDataChange = StateDataChange(tileset = 1)
        val template = SwitchTemplates.defaults.first()
        val space = editor.switchTemplateSpaces().automatic(editor, template)
        val plan = space.plan(template, space.available.take(2))
        assertEquals(setOf(0, 1), plan.resources.keys)
        val draft = ShotSwitch.create(47, 76, gate, plan.artIds.first(), template.trigger,
            SwitchOptions(pressedArt = plan.artIds.last(), halfHeight = true))
        val second = plan.resources.getValue(1).before.graphics.copyOf()
        second[0] = (second[0].toInt() xor 1).toByte()
        editor.project.customGfx.varGfx["1"] = java.util.Base64.getEncoder().encodeToString(second)
        assertFails { editor.placeTemplateSwitch(draft, plan) }
        assertFalse(draft in editor.workingPlms)
        assertFalse(editor.project.customGfx.varGfx.containsKey("0"))
        assertTrue(editor.project.customGfx.tileTables.isEmpty())
        editor.project.customGfx.varGfx.remove("1")
        editor.placeTemplateSwitch(draft, plan)
        assertEquals(plan.destinations, editor.switchTemplateSpaces().area.existing(template))
        val built = RomParser(assertNotNull(RomExporter(editor.project, parser).build()).resultRom)
        val states = built.parseRoomStatesWithData(0x91F8)
        assertEquals(setOf(0, 1), states.map { it.tileset }.toSet())
        for (roomState in states) {
            assertTrue(draft in built.parsePlmSet(roomState.plmSetPtr))
            val output = TileGraphics(built).apply { assertTrue(loadTileset(roomState.tileset)) }
            plan.destinations.forEachIndexed { i, tile ->
                for (n in 0..255) {
                    assertEquals(template.frames[i][n].digitToInt(16), output.readMetatilePixel(tile, n % 16, n / 16))
                }
            }
        }
    }

    private fun installLegacyTile(editor: EditorState) {
        val graphics = assertNotNull(editor.tileGraphics)
        val slots = BeamAmmoPatch.stationGraphicsSlots
        val pressed = SwitchTemplates.defaults.first().pressed!!
        for ((quadrant, slot) in slots.withIndex()) {
            for (i in 0..63) {
                val offset = (quadrant / 2 * 8 + i / 8) * 16 + quadrant % 2 * 8 + i % 8
                graphics.writePixelIndex(slot, i % 8, i / 8, pressed[offset].digitToInt(16))
            }
        }
        assertTrue(graphics.setMetatileWords(254, slots.map { it or 0x2200 }.toIntArray()))
        val encoder = java.util.Base64.getEncoder()
        editor.project.customGfx.creGfx = encoder.encodeToString(graphics.getRawCreGfx())
        editor.project.customGfx.creTileTable = encoder.encodeToString(graphics.getRawCreTileTable())
    }

    @Test
    fun `full CRE defaults to area and packing requires explicit review without mutating the project`() = runBlocking<Unit> {
        val editor = editor(TestRomHelper.requireRomParser())
        installLegacyTile(editor)
        val spaces = editor.switchTemplateSpaces()
        assertTrue(spaces.cre.slots.isEmpty())
        val packed = assertNotNull(spaces.packed)
        assertEquals(3, packed.slots.size)
        val template = SwitchTemplates.defaults.first()
        assertSame(spaces.area, spaces.automatic(editor, template))
        val library = SwitchTemplateLibrary(File(directory, "library"))
        var staged: SwitchPlacement? = null
        for (packing in listOf(false, true)) {
            withHeadlessComposeScene(Constraints(maxWidth = 820, maxHeight = 710), content = {
                MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) {
                    Surface(Modifier.fillMaxSize()) {
                        Box { SwitchTemplateBrowser(editor, template.trigger, null, library, {}) { staged = it } }
                    }
                }
            }, afterTest = { surface ->
                val file = File("build/test-output/switch-library-${if (packing) "pack" else "area"}.png").apply { parentFile.mkdirs() }
                surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { file.writeBytes(it.bytes) } }
            }) { scene, render ->
                if (packing) {
                    scene.click("Shared CRE"); render()
                    scene.click("Review CRE"); render()
                    scene.click("Pack #254"); render()
                    scene.click("Template destination #120"); render()
                    scene.click("Template destination #121"); render()
                } else {
                    scene.click("Choose area tiles"); render()
                    scene.click("#256–511"); render()
                    scene.click("#768–1023"); render()
                }
                scene.click("Preview in room"); render()
                val plan = assertNotNull(staged)
                assertEquals(if (packing) SwitchStorage.CRE else SwitchStorage.AREA, plan.storage)
                assertEquals(if (packing) 254 else null, plan.packedTile)
                assertContentEquals(plan.before.table, editor.tileGraphics!!.snapshot(packing, null).table)
            }
        }
    }

    @Test
    fun `packing preserves every unrelated rendered tile and is blocked by another owner`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        editor.addPlm(0xC82A, 29, 71, 0x8000)
        val gate = editor.workingPlms.single { it.id == 0xC82A && it.x == 29 }
        installLegacyTile(editor)
        val graphics = assertNotNull(editor.tileGraphics)
        val old = (0..255).map { graphics.renderMetatile(it) }
        val oldAir = graphics.readTileIndices(SHARED_AIR_PIECE)
        val space = assertNotNull(editor.switchTemplateSpaces().packed)
        val plan = space.plan(SwitchTemplates.defaults.first(), listOf(120, 121))
        val draft = ShotSwitch.create(47, 76, gate, 120, plan.template.trigger, SwitchOptions(121, halfHeight = true))
        val other = TileGraphics(parser).apply { assertTrue(loadTileset(13)); assertTrue(setMetatileWord(300, 0, 0x28D)) }
        editor.project.customGfx.tileTables["13"] = java.util.Base64.getEncoder().encodeToString(other.getRawVarTileTable())
        assertNull(editor.switchTemplateSpaces().packed)
        assertFails { editor.placeTemplateSwitch(draft, plan) }
        editor.project.customGfx.tileTables.remove("13")
        editor.placeTemplateSwitch(draft, plan)
        assertEquals(plan.destinations, editor.switchTemplateSpaces().cre.existing(plan.template))
        val output = TileGraphics(RomParser(assertNotNull(RomExporter(editor.project, parser).build()).resultRom))
        assertTrue(output.loadTileset(0))
        assertTrue(usesPackedAir(assertNotNull(output.getMetatileWords(254))))
        assertContentEquals(oldAir, output.readTileIndices(SHARED_AIR_PIECE))
        for (tile in old.indices) {
            val i = plan.destinations.indexOf(tile)
            assertContentEquals(if (i < 0) old[tile] else plan.previews[i], output.renderMetatile(tile), "tile #$tile")
        }
    }
}
