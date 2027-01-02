package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.data.EnemyChange
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.enemyEntryFromFields
import com.supermetroid.editor.rom.ensureStateManifest
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class TileMetadataNumberInputTest {
    @Test
    fun `switch editor fits a short inspector and keeps automatic art out of the draft`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        editor.setRoomTileGraphicsForTest(TileGraphics(parser).apply { assertTrue(loadTileset(0)) }, 0)
        editor.addPlm(0xC82A, 3, 7, 0x8000)
        val original = ShotSwitch.create(1, 6, editor.workingPlms.single())
        editor.addPlm(original.id, original.x, original.y, original.param)
        val history = editor.undoStack.size
        for (size in listOf(FontSize.MEDIUM, FontSize.LARGER)) {
            val theme = EditorThemeState().apply { fontSize.value = size }
            var guide: ShotSwitchGuide? = null
            withHeadlessComposeScene(Constraints(maxWidth = 340, maxHeight = 384), content = {
                CompositionLocalProvider(LocalEditorTheme provides theme) {
                    MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme, typography = size.materialTypography()) {
                        panel(editor, parser, 1, 6, onShotSwitchGuide = { guide = it })
                    }
                }
            }, afterTest = { surface ->
                val imageFile = File("build/test-output/switch-$size.png").apply { parentFile.mkdirs() }
                surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { imageFile.writeBytes(it.bytes) } }
            }) { scene, render ->
                scene.button("Edit shot switch").click()
                render()
                for (label in listOf("Shot", "Pressure", "Collision", "Change", "Preview", "+ Add pressed tile", "Apply")) {
                    val node = scene.nodes().single { it.hasText(label) }
                    val layout = mutableListOf<TextLayoutResult>()
                    assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layout))
                    assertEquals(1, layout.single().lineCount, label)
                    assertTrue(node.boundsInRoot.height >= layout.single().size.height - 1, label)
                }
                assertFalse(scene.nodes().any { it.hasText("Pressed tile") || it.hasText("Unpressed tile") || it.hasText("CRE…") })
                scene.button("Preview").click()
                render()
                assertEquals(ShotSwitch.pressedArt(original.id), guide?.previewTile)
                assertEquals(original, guide?.button)
                scene.button("End preview").click()
                render()
                assertEquals(ShotSwitchGuide(original, editor.workingPlms.single { it.id == 0xC82A }, false), guide)
                suspend fun clickAt(label: String) {
                    val pos = scene.button(label).boundsInWindow.center
                    scene.sendPointerEvent(PointerEventType.Move, pos)
                    scene.sendPointerEvent(PointerEventType.Press, pos, button = PointerButton.Primary)
                    scene.sendPointerEvent(PointerEventType.Release, pos, button = PointerButton.Primary)
                    render()
                }
                clickAt("+ Add pressed tile")
                clickAt("Red")
                assertEquals(0xDA, guide?.previewTile)
                clickAt("Use tile")
                assertEquals(0xDA, guide?.button?.switchOptions?.pressedArt)
                scene.button("Cancel").click()
                render()
                assertEquals(original, editor.getPlmsAt(1, 6).single())
                assertEquals(history, editor.undoStack.size)
                scene.button("Edit shot switch").click()
                render()
            }
        }
    }

    @Test
    fun `switch reward uses the selected pickup tile and keeps its flag when changing activation`() =
        exerciseReward("Missile", 0xEEDB)

    @Test
    fun `custom Hyper Beam uses the same switch picker preview and reverse link as a standard item`() =
        exerciseReward("Hyper Beam", 0xF300)

    private fun exerciseReward(name: String, id: Int) = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        if (id == 0xF300) editor.project.patches += PatchRepository.loadBundledPatches()
            .single { it.id == "bundled_hyper_beam_item" }.apply { enabled = true }
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 8, 2) }
        }) { scene, render ->
            scene.button("+ Add Item").click()
            render()
            scene.menuItem(name).click()
            render()
        }
        val item = editor.getPlmsAt(8, 2).single()
        assertEquals(id, item.id)
        editor.addPlm(0xC82A, 3, 7, 0x8000)
        var guide: ShotSwitchGuide? = null
        val plate = ShotSwitch.create(1, 6, item, trigger = ShotSwitch.Trigger.PRESSURE, custom = editor.switchPickups())
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 1, 6, onShotSwitchGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Switch").click()
            render()
            scene.button("Pressure").click()
            render()
            scene.button("Toggle open / closed").click()
            render()
            scene.button("Toggle gate ↓ · (4, 8)").click()
            render()
            scene.menuItem("Reveal $name · (9, 3)").click()
            render()
            assertEquals(IntRect(8, 2, 9, 3), guide?.targetBounds)
            assertEquals(plate, guide?.button)
            assertFalse(scene.nodes().any { it.hasText("Toggle open / closed") })
            scene.button("Preview").click()
            render()
            assertTrue(scene.nodes().any { it.hasText("$name appears.") })
            scene.button("Place switch").click()
            render()
            assertEquals(listOf(plate), editor.getPlmsAt(1, 6), editor.statusMessage)
            scene.described("Edit pressure switch").click()
            render()
            scene.button("Collision").click()
            render()
            scene.button("Apply").click()
            render()
            assertEquals(ShotSwitch.Trigger.COLLISION, ShotSwitch.trigger(editor.getPlmsAt(1, 6).single().id))
            assertEquals(listOf(item), editor.getPlmsAt(8, 2))
            assertTrue(editor.undo())
            render()
            assertEquals(listOf(plate), editor.getPlmsAt(1, 6))
        }
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 8, 2, onShotSwitchGuide = { guide = it }) }
        }) { scene, _ ->
            assertEquals(plate, guide?.button)
            assertTrue(scene.nodes().any { it.hasText("$name (Switch reward)") })
            assertTrue(scene.nodes().any { it.hasText("Revealed by pressure switch at (2, 7)") })
            scene.button("✕").click()
            assertTrue(editor.statusMessage.contains("Retarget"), editor.statusMessage)
            assertEquals(listOf(item), editor.getPlmsAt(8, 2))
            editor.removePlm(1, 6, plate.id)
            editor.removePlm(8, 2, item.id)
            assertTrue(editor.getPlmsAt(8, 2).isEmpty())
        }
    }

    @Test
    fun `pressed plate art and options preview together and inspecting a gate shows both switches`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            initTestLevel(32, 32)
            addPlm(0xC82A, 3, 7, 0x8000)
            setBrushForTest(TileBrush.single(123).copy(hFlip = true))
        }
        val gate = editor.workingPlms.single()
        val original = ShotSwitch.create(22, 4, gate, trigger = ShotSwitch.Trigger.COLLISION)
        editor.addPlm(original.id, original.x, original.y, original.param)
        val selection = mutableStateOf(23 to 4)
        val plate = ShotSwitch.create(23, 4, gate, trigger = ShotSwitch.Trigger.PRESSURE,
            options = SwitchOptions(0x47B, toggle = true, halfHeight = true))
        var guide: ShotSwitchGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, selection.value.first, selection.value.second, onShotSwitchGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Switch").click()
            render()
            scene.button("Pressure").click()
            render()
            for (label in listOf("Toggle open / closed", "Sink 8 px when pressed", "Preview")) {
                scene.button(label).click()
                render()
            }
            assertEquals(0xD6, guide?.previewTile)
            assertNull(guide?.button?.switchOptions?.pressedArt)
            scene.button("End preview").click()
            render()
            assertEquals(0xDB, guide?.previewTile)
            scene.button("+ Add pressed tile").click()
            render()
            scene.button("Use brush tile").click()
            render()
            assertEquals(0x47B, guide?.previewTile)
            assertNull(guide?.button?.switchOptions?.pressedArt)
            scene.menuItem("Cancel").click()
            render()
            assertEquals(0xDB, guide?.previewTile)
            assertFalse(scene.nodes().any { it.hasText("Pressed tile") })
            scene.button("+ Add pressed tile").click()
            render()
            scene.button("Use brush tile").click()
            render()
            scene.button("Use tile").click()
            render()
            assertEquals(plate, guide?.button)
            assertTrue(scene.nodes().any { it.hasText("Unpressed tile") })
            assertTrue(scene.nodes().any { it.hasText("Pressed tile") })
            scene.button("Preview").click()
            render()
            assertEquals(0x47B, guide?.previewTile)
            assertTrue(editor.getPlmsAt(23, 4).isEmpty())
            scene.button("Place switch").click()
            render()
            assertEquals(plate, editor.getPlmsAt(23, 4).single())
            assertEquals(0xDB, guide?.previewTile)
            scene.button("Edit pressure switch").click()
            render()
            scene.described("Change pressed tile").click()
            render()
            scene.button("Green").click()
            render()
            assertEquals(0x4D9, guide?.previewTile)
            scene.menuItem("Cancel").click()
            render()
            assertEquals(plate, guide?.button)
            scene.described("Remove pressed tile").click()
            render()
            assertTrue(scene.nodes().any { it.hasText("+ Add pressed tile") })
            assertFalse(scene.nodes().any { it.hasText("Pressed tile") })
            scene.button("Apply").click()
            render()
            assertNull(editor.getPlmsAt(23, 4).single().switchOptions.pressedArt)
            assertTrue(editor.undo())
            render()
            assertEquals(plate, editor.getPlmsAt(23, 4).single())
            selection.value = 3 to 11
            render()
            val reverse = assertNotNull(guide)
            assertEquals(gate, reverse.target)
            assertEquals(setOf(plate, original), (reverse.otherButtons + reverse.button).toSet())
            selection.value = 4 to 10
            render()
            assertNull(guide)
        }
    }

    @Test
    fun `shot switch row pencil reveals the current link and retargets without changing its tile`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            initTestLevel(32, 32)
            addPlm(0xC82A, 3, 7, 0x8000)
            addPlm(0xC832, 17, 12, 0x8000)
        }
        val down = editor.workingPlms.single { it.id == 0xC82A }
        val up = editor.workingPlms.single { it.id == 0xC832 }
        val original = ShotSwitch.create(23, 4, up, 0x47B)
        editor.addPlm(original.id, original.x, original.y, original.param)
        val history = editor.undoStack.size
        var guide: ShotSwitchGuide? = null
        withHeadlessComposeScene(Constraints.fixed(520, 360), content = {
            MaterialTheme { panel(editor, parser, 23, 4, onShotSwitchGuide = { guide = it }) }
        }) { scene, render ->
            fun scroller() = scene.nodes().first { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }
            fun scrollY() = scroller().config[SemanticsProperties.VerticalScrollAxisRange].value()
            assertTrue(scroller().config[SemanticsActions.ScrollBy].action!!.invoke(0f, 220f))
            repeat(3) { render() }
            assertTrue(scrollY() > 0)
            val pencil = scene.described("Edit shot switch")
            val remove = scene.button("✕")
            assertTrue(pencil.boundsInRoot.height > 0 && pencil.boundsInRoot.right <= remove.boundsInRoot.left)
            pencil.click()
            render()
            assertEquals(0f, scrollY())
            assertTrue(scene.button("Shot").boundsInRoot.height > 0)
            assertFalse(scene.nodes().any { it.hasText("When shot") || it.hasText("Use brush tile") })
            assertEquals(ShotSwitchGuide(original, up, false), guide)
            scene.button("Open gate ↑ · (18, 13)").click()
            render()
            scene.menuItem("Open gate ↓ · (4, 8)").click()
            render()
            val changed = ShotSwitch.create(23, 4, down, 0x47B)
            assertEquals(ShotSwitchGuide(changed, down, false), guide)
            assertEquals(listOf(original), editor.getPlmsAt(23, 4))
            assertEquals(history, editor.undoStack.size)
            scene.button("Apply").click()
            render()
            assertEquals(listOf(changed), editor.getPlmsAt(23, 4))
            assertEquals(history + 1, editor.undoStack.size)
            assertTrue(editor.undo())
            render()
            assertEquals(listOf(original), editor.getPlmsAt(23, 4))
            assertEquals(ShotSwitchGuide(original, up, false), guide)
        }
        assertNull(guide)
    }

    @Test
    fun `tile panel places a remote switch and edits its target and art together`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            initTestLevel(32, 32)
            addPlm(0xC82A, 3, 7, 0x8000)
            addPlm(0xC842, 28, 10, 0x9000)
            setBrushForTest(TileBrush.single(123).copy(hFlip = true))
        }
        val gate = editor.workingPlms.single { it.id == 0xC82A }
        val cap = editor.workingPlms.single { it.id == 0xC842 }
        var guide: ShotSwitchGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 23, 4, onShotSwitchGuide = { guide = it }) }
        }) { scene, render ->
            assertNull(guide)
            scene.button("+ Add Switch").click()
            render()
            assertEquals(IntRect(23, 4, 24, 5), guide?.switchBounds)
            assertEquals(IntRect(3, 7, 4, 12), guide?.targetBounds)
            assertTrue(assertNotNull(guide).previewArt)
            scene.button("Place switch").click()
            render()
            val first = ShotSwitch.create(23, 4, gate)
            assertEquals(ShotSwitchGuide(first, gate, false), guide)
            assertEquals(listOf(first), editor.getPlmsAt(23, 4), editor.statusMessage)
            scene.button("Edit shot switch").click()
            render()
            scene.button("Open gate ↓ · (4, 8)").click()
            render()
            scene.menuItem("Open grey door · (29, 11)").click()
            render()
            assertEquals(IntRect(28, 10, 29, 14), guide?.targetBounds)
            assertEquals(28 or (10 shl 8), guide?.labelOverride(editor.workingPlms)?.param)
            assertEquals(listOf(first), editor.getPlmsAt(23, 4))
            scene.button("Cancel").click()
            render()
            assertEquals(ShotSwitchGuide(first, gate, false), guide)
            scene.described("Edit shot switch").click()
            render()
            scene.button("Open gate ↓ · (4, 8)").click()
            render()
            scene.menuItem("Open grey door · (29, 11)").click()
            render()
            scene.button("Change").click()
            render()
            scene.button("Use brush tile").click()
            render()
            scene.button("Use tile").click()
            render()
            val changed = ShotSwitch.create(23, 4, cap, 0x47B)
            assertEquals(ShotSwitchGuide(changed, cap, true), guide)
            scene.button("Apply").click()
            render()
            assertEquals(ShotSwitchGuide(changed, cap, false), guide)
            assertNull(guide?.labelOverride(editor.workingPlms))
            assertEquals(listOf(changed), editor.getPlmsAt(23, 4), editor.statusMessage)
            assertTrue(editor.undo())
            assertEquals(listOf(first), editor.getPlmsAt(23, 4))
            assertTrue(editor.redo())
            editor.removePlm(cap.x, cap.y, cap.id)
            assertTrue(cap in editor.workingPlms)
            assertTrue(editor.statusMessage.contains("Retarget"))
            editor.removePlm(23, 4, changed.id)
            assertTrue(editor.getPlmsAt(23, 4).isEmpty())
            assertEquals(0, editor.readBlockWord(23, 4))
            assertTrue(cap in editor.workingPlms && gate in editor.workingPlms)
        }
        assertNull(guide)
    }

    @Test
    fun `Turtle family picker matches Mama Turtle Room and stages baby offsets directions and all imported words together`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xD055)).enemySetPtr)
        val editor = EditorState().apply { testMode = true; initTestLevel(16, 64) }
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(720, 1800), content = {
            MaterialTheme { panel(editor, parser, 6, 52, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("mother turtle"); render()
            scene.button("Kame family (5)").click(); render()
            val placed = native.map { it.copy(x = 104 + it.x - native[0].x, y = 840) }
            assertEquals(placed, editor.workingEnemies)
            val mother = placed[0].copy(initParam = 0x5678, properties = 0xA880, extra1 = 0x80, extra2 = 0xBEEF, extra3 = 0xCAFE)
            val baby = placed[1].copy(initParam = 0x1234, properties = 0xA980, extra1 = 0x40, extra2 = 0xFFF8, extra3 = 0xBEEF)
            editor.updateEnemy(placed[0], mother); editor.updateEnemy(placed[1], baby); render()
            val before = listOf(mother, baby) + placed.drop(2)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertEquals(EnemyTravelArrow(IntOffset(104, 840), IntOffset(104, 488)), guide)
            assertFalse(scene.nodes().any { it.hasText("Speed target") || it.hasText("Flight speed") })
            scene.button("▸ Babies (4)").click(); render()
            scene.setNumber("Offset X 1", "-60"); render()
            scene.button("Custom · \$FFF8").click(); render()
            scene.menuItem("Right").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(before, editor.workingEnemies)
            scene.button("✎").click(); render()
            scene.button("▸ Babies (4)").click(); render()
            scene.setNumber("Offset X 1", "-60"); render()
            scene.button("Custom · \$FFF8").click(); render()
            scene.menuItem("Right").click(); render()
            scene.setNumber("X:", "108"); render()
            scene.setNumber("Shell base Y", "832"); render()
            scene.button("Even off-screen").click(); render()
            scene.button("Near the camera").click(); render()
            scene.button("Save").click(); render()
            val after = before.map { it.copy(x = it.x + 4, y = 832, properties = it.properties and 0xF7FF) }.toMutableList()
            after[1] = after[1].copy(x = 48, extra2 = 1)
            assertEquals(after, editor.workingEnemies)
            assertNull(guide)
            assertTrue(editor.undo()); assertEquals(before, editor.workingEnemies)
            assertTrue(editor.redo()); assertEquals(after, editor.workingEnemies); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            assertTrue(editor.undo()); assertEquals(after, editor.workingEnemies)
        }
    }

    @Test
    fun `Turtle family protects its first five slots keeps incomplete records separate and clamps new baby spawns at room edges`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD47F, 8, 8) }
        val before = editor.workingEnemies.toList()
        editor.addEnemy(TurtleFamily.MOTHER, 104, 120)
        editor.addEnemy(TurtleFamily.BABY, 104, 120)
        assertEquals(before, editor.workingEnemies)
        assertTrue(assertNotNull(editor.enemyPlacementProblem(TurtleFamily.MOTHER)).contains("first five"))
        assertTrue(assertNotNull(editor.enemyPlacementProblem(TurtleFamily.BABY)).contains("family preset"))
        val edge = fixture().apply { addEnemy(TurtleFamily.MOTHER, 8, 120) }
        assertEquals(5, edge.workingEnemies.size)
        assertTrue(edge.workingEnemies.all { it.x in 0..255 })
        val row = edge.enemyPlacementsNear(8, 120).single()
        assertEquals(EnemyFormation.TURTLES, row.formation)
        val all = edge.workingEnemies.toList()
        for (entries in listOf(all.take(4), all.reversed(), all.toMutableList().also { it[2] = before.single() },
            all.toMutableList().also { it[1] = it[1].copy(x = 600) })) {
            assertTrue(enemyPlacementRows(entries).all { it.formation == null })
        }
        val rawBaby = fixture().apply { addEnemy(TurtleFamily.BABY, 104, 120, initParam = 0, properties = 0xA800) }
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = { MaterialTheme { panel(rawBaby, parser, 6, 7) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("Still").click(); render()
            scene.button("Left").click(); render()
            scene.button("Save").click(); render()
            assertEquals(0xFFFF, rawBaby.workingEnemies.single().extra2)
        }
    }

    @Test
    fun `Turtle ride guidance follows loaded constants and custom family children survive nonvisual edits and stale checks`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true; initTestLevel(16, 64); addEnemy(TurtleFamily.MOTHER, 104, 840) }
        val family = editor.enemyPlacementsNear(104, 840).single()
        assertEquals(488, TurtleFamily.rideHeight(parser)); assertEquals(7, TurtleFamily.rideSpeed(parser))
        assertEquals(48, TurtleFamily.travelRadius(parser))
        val bytes = parser.getRomData().copyOf()
        bytes[parser.snesToPc(0xA28D60)] = 0x80.toByte()
        assertEquals(EnemyTravelArrow(IntOffset(104, 840), IntOffset(104, 384)), TurtleFamily.preview(family.enemy, RomParser(bytes)))
        bytes[parser.snesToPc(0xA29089)] = 0
        assertNull(TurtleFamily.preview(family.enemy, RomParser(bytes)))
        assertNull(TurtleFamily.preview(family.enemy.copy(y = 120), parser))
        val old = editor.workingEnemies.toList()
        editor.workingEnemies[1].let { editor.updateEnemy(it, it.copy(extra3 = 0x1234, extra1 = 0x80)) }
        val changed = editor.workingEnemies.toList()
        editor.editEnemyPlacement(family, family.enemy.copy(x = 108))
        assertEquals(changed, editor.workingEnemies)
        val current = editor.enemyPlacementsNear(104, 840).single()
        editor.editEnemyPlacement(current, current.enemy.copy(x = 108, extra2 = 0xBEEF))
        assertEquals(changed.mapIndexed { index, it -> it.copy(x = it.x + 4, extra2 = if (index == 0) 0xBEEF else it.extra2) }, editor.workingEnemies)
        assertTrue(editor.undo()); assertEquals(changed, editor.workingEnemies)
        assertTrue(editor.undo()); assertEquals(old, editor.workingEnemies)
    }

    @Test
    fun `Bang picker matches the native debug triple and edits its middle core with all parts and history`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val debug = parser.snesToPc(0xB4E309)
        val native = (0..2).map { part -> enemyEntryFromFields(List(8) { parser.readUInt16At(debug + part * 16 + it * 2) }).copy(x = 104, y = 120) }
        val editor = fixture()
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = { MaterialTheme { panel(editor, parser, 6, 7) } }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("shot absorber"); render()
            scene.button("Bang").click(); render()
            assertEquals(native, editor.workingEnemies)
            val original = editor.enemyPlacementsNear(104, 120).single()
            assertEquals(0, original.index)
            assertEquals(native[1], original.enemy)
            val imported = native[1].copy(initParam = 0x5678, properties = 0xA980, extra1 = 0x80, extra3 = 0xFAFF)
            editor.updateEnemy(editor.workingEnemies[1], imported); render()
            val before = listOf(native[0], imported, native[2])
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            scene.button("Custom · $00FF").click(); render()
            scene.button("≈ 7 px/frame").click(); render()
            scene.button("Custom · $00FA").click(); render()
            scene.button("Every 8 frames").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(before, editor.workingEnemies)
            scene.button("✎").click(); render()
            scene.button("Chase Samus").click(); render()
            scene.button("Chase Samus").click(); render()
            scene.button("Custom · $00FF").click(); render()
            scene.button("≈ 7 px/frame").click(); render()
            scene.button("Custom · $00FA").click(); render()
            scene.button("Every 8 frames").click(); render()
            scene.button("Even off-screen").click(); render()
            scene.button("Near the camera").click(); render()
            scene.setNumber("X:", "108"); render()
            scene.setNumber("Y:", "112"); render()
            scene.button("Save").click(); render()
            val saved = imported.copy(x = 108, y = 112, properties = 0xA180, extra3 = 0x0404)
            val after = listOf(native[0].copy(x = 108, y = 112, properties = 0x2000), saved,
                native[2].copy(x = 108, y = 112, properties = 0x2000))
            assertEquals(after, editor.workingEnemies)
            assertTrue(editor.undo()); assertEquals(before, editor.workingEnemies)
            assertTrue(editor.redo()); assertEquals(after, editor.workingEnemies); render()
            scene.button("✎").click(); render()
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 1", "BB4A"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.button("Cancel").click(); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            assertTrue(editor.undo()); assertEquals(after, editor.workingEnemies)
        }
    }

    @Test
    fun `Bang reserves three slots and middle-core grouping keeps overlaps stale edits and custom parts safe`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val crowded = fixture().apply { repeat(30) { addEnemy(0xD47F, 8, 8) } }
        val before = crowded.workingEnemies.toList()
        crowded.addEnemy(BangChase.SPECIES, 104, 120)
        assertEquals(before, crowded.workingEnemies)
        crowded.removeEnemy(crowded.workingEnemies.last())
        crowded.addEnemy(BangChase.SPECIES, 104, 120)
        assertEquals(32, crowded.workingEnemies.size)
        val triple = crowded.workingEnemies.takeLast(3)
        val row = enemyPlacementRows(triple).single()
        assertEquals(EnemyFormation.BANG, row.formation)
        assertEquals(triple[1], row.enemy)
        assertEquals(triple, row.records(row.enemy))
        for (entries in listOf(triple.reversed(), triple.drop(1), triple.dropLast(1),
            listOf(triple[1], triple[0], triple[2]), listOf(triple[0], triple[1], triple[2].copy(extra3 = 0x1234)))) {
            assertTrue(enemyPlacementRows(entries).all { it.formation == null })
        }
        val overlapping = fixture().apply { repeat(2) { addEnemy(BangChase.SPECIES, 104, 120) }; addEnemy(0xD47F, 104, 120) }
        val original = overlapping.workingEnemies.toList()
        val rows = overlapping.enemyPlacementsNear(104, 120)
        assertEquals(listOf(0, 3, 6), rows.map { it.index })
        overlapping.editEnemyPlacement(rows[1], rows[1].enemy.copy(x = 108))
        assertEquals(original.take(3) + original.subList(3, 6).map { it.copy(x = 108) } + original.last(), overlapping.workingEnemies)
        assertTrue(overlapping.undo()); assertEquals(original, overlapping.workingEnemies)
        overlapping.workingEnemies[0].let { overlapping.updateEnemy(it, it.copy(extra3 = 0x1234)) }
        val changed = overlapping.workingEnemies.toList()
        overlapping.editEnemyPlacement(rows[0], rows[0].enemy.copy(y = 128))
        assertEquals(changed, overlapping.workingEnemies)
        val individual = fixture().apply {
            addEnemy(BangChase.SPECIES, 104, 120)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra3 = 0x1234)) }
        }
        val raw = individual.workingEnemies.toList()
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = { MaterialTheme { panel(individual, parser, 6, 7) } }) { scene, render ->
            assertEquals(3, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Movement") || it.hasText("Speed target") })
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            assertEquals(listOf(raw[0].copy(x = 108)) + raw.drop(1), individual.workingEnemies)
        }
    }

    @Test
    fun `Bang movement preserves truthy encodings and chase settings read loaded native tables`() {
        val parser = TestRomHelper.requireRomParser()
        val entry = newEnemyPlacement(BangChase.SPECIES, 104, 120, 256).copy(initParam = 0x5678, extra3 = 0xFAFF)
        assertEquals(entry, BangChase.withMovement(entry, 1))
        assertEquals(0, BangChase.withMovement(entry, 0).initParam)
        assertEquals(entry.copy(extra3 = 0xFA04), BangChase.withSpeed(entry, 4))
        assertEquals(entry.copy(extra3 = 0x04FF), BangChase.withResponse(entry, 4))
        assertEquals("≈ 4 px/frame", BangChase.speeds(parser)[1])
        assertEquals(5, BangChase.accelerationFrames(parser)[1])
        assertEquals(2, BangChase.brakingFrames(parser)[1])
        val bytes = parser.getRomData().copyOf()
        val target = parser.snesToPc(0xA3BA84) + 4 * 2
        bytes[target] = 0xFF.toByte(); bytes[target + 1] = 7
        bytes[parser.snesToPc(0xA3BC6A) + 4 * 4] = 11
        bytes[parser.snesToPc(0xA3BC6C) + 4 * 4] = 5
        val changed = RomParser(bytes)
        assertEquals("≈ 8 px/frame", BangChase.speeds(changed)[4])
        assertEquals(12, BangChase.accelerationFrames(changed)[4])
        assertEquals(6, BangChase.brakingFrames(changed)[4])
        bytes[parser.snesToPc(0xA3BAF1)] = 0
        bytes[parser.snesToPc(0xA3BB01)] = 0
        bytes[parser.snesToPc(0xA3BB0C)] = 0
        assertTrue(BangChase.speeds(RomParser(bytes)).isEmpty())
        assertTrue(BangChase.accelerationFrames(RomParser(bytes)).isEmpty())
        assertTrue(BangChase.brakingFrames(RomParser(bytes)).isEmpty())
    }

    @Test
    fun `Puromi picker matches Pillar Room and stages its full arc without changing unrelated imported words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xB457)).enemySetPtr).first()
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("fire snake"); render()
            scene.button("Puromi").click(); render()
            val placed = editor.workingEnemies.single()
            assertEquals(native.copy(x = 104, y = 120), placed)
            val imported = placed.copy(initParam = 0x5678, properties = 0xA980, extra1 = 0x44, extra3 = 0xA501)
            editor.updateEnemy(placed, imported); render()
            scene.button("✎").click(); render()
            val firstGuide = guide as EnemyPathPreview
            assertEquals(IntOffset(163, 144), firstGuide.points.first())
            assertEquals(IntOffset(45, 144), firstGuide.points.last())
            assertEquals(57, firstGuide.points.minOf { it.y })
            assertFalse(scene.nodes().any { it.hasText("Check for Samus") || it.hasText("Flight speed") })
            scene.button("Right to left").click(); render()
            scene.button("Left to right").click(); render()
            scene.setNumber("Arc radius", "80"); render()
            scene.button("≈ 160 frames for head").click(); render()
            scene.button("≈ 80 frames for head").click(); render()
            scene.setNumber("Arc pause", "40"); render()
            scene.button("Cancel").click(); render()
            assertEquals(imported, editor.workingEnemies.single())
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.setNumber("Arc radius", "256"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.setNumber("Arc radius", "80"); render()
            scene.setNumber("Arc pause", "0"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.setNumber("Arc pause", "40"); render()
            scene.button("Right to left").click(); render()
            scene.button("Left to right").click(); render()
            scene.button("≈ 160 frames for head").click(); render()
            scene.button("≈ 80 frames for head").click(); render()
            scene.setNumber("Center X", "108"); render()
            scene.setNumber("Base Y", "112"); render()
            val moved = guide as EnemyPathPreview
            assertEquals(IntOffset(35, 142), moved.points.first())
            assertEquals(IntOffset(181, 142), moved.points.last())
            scene.button("Save").click(); render()
            val saved = imported.copy(x = 108, y = 112, extra2 = 0x5020, extra3 = 0x2700)
            assertEquals(saved, editor.workingEnemies.single())
            assertNull(guide)
            assertTrue(editor.undo()); assertEquals(imported, editor.workingEnemies.single())
            assertTrue(editor.redo()); assertEquals(saved, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Puromi custom direction and speed stay intact until a supported value is explicitly selected`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply {
            addEnemy(PuromiArc.SPECIES, 104, 120)
            workingEnemies.single().let { updateEnemy(it, it.copy(extra2 = 0x40FF, extra3 = 0xA57F)) }
        }
        val imported = editor.workingEnemies.single()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertNull(guide)
            scene.button("Save").click(); render()
            assertEquals(imported, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Custom · $007F").click(); render()
            scene.button("Right to left").click(); render()
            assertNull(guide)
            scene.button("Custom · $00FF").click(); render()
            scene.button("Stationary").click(); render()
            assertNull(guide)
            scene.setNumber("Arc pause", "256"); render()
            scene.button("Save").click(); render()
            val saved = imported.copy(extra2 = 0x4000, extra3 = 0xFF01)
            assertEquals(saved, editor.workingEnemies.single())
            assertTrue(editor.undo()); assertEquals(imported, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Puromi guide follows loaded native angles and sine rounding and displayed heads remain selectable`() {
        val parser = TestRomHelper.requireRomParser()
        val entry = newEnemyPlacement(PuromiArc.SPECIES, 104, 120, 256)
        assertEquals(IntOffset(59, 24), PuromiArc.offset(entry, parser))
        assertEquals("≈ 160 frames for head", PuromiArc.speedLabel(entry, parser, 16))
        assertEquals("Stationary", PuromiArc.speedLabel(entry, parser, 0))
        assertNull(PuromiArc.preview(entry.copy(extra2 = 0x0010), parser))
        assertNull(PuromiArc.preview(entry.copy(extra2 = 0x4000), parser))
        assertNull(PuromiArc.preview(entry.copy(extra3 = 0x2002), parser))
        val bytes = parser.getRomData().copyOf()
        bytes[parser.snesToPc(0xA0B143) + 0x30] = 0x80.toByte()
        assertEquals(IntOffset(32, 24), PuromiArc.offset(entry, RomParser(bytes)))
        bytes[parser.snesToPc(0xA695FA)] = 0
        bytes[parser.snesToPc(0xA695FB)] = 1
        assertEquals(IntOffset(63, 0), PuromiArc.offset(entry, RomParser(bytes)))
        bytes[parser.snesToPc(0xA69500)] = 0
        assertNull(PuromiArc.preview(entry, RomParser(bytes)))
        assertNull(PuromiArc.offset(entry, RomParser(bytes)))
        val room = assertNotNull(parser.readRoomHeader(0xB457))
        val editor = EditorState().apply { testMode = true; loadRoom(room.roomId, parser, room) }
        val native = editor.workingEnemies.first()
        assertEquals(native, editor.enemyPlacementsNear(native.x + 59, native.y + 24).single().enemy)
        assertEquals(native, editor.enemyPlacementsNear(native.x, native.y).single().enemy)
    }

    @Test
    fun `Kzan picker matches Spiky Death and stages distance speed and top pause with both pieces and history`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseRoomStatesWithData(0xCB8B).map { parser.parseEnemyPopulation(it.enemySetPtr) }
            .first { it.firstOrNull()?.id == KzanMotion.TOP }.take(2)
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("spike platform"); render()
            scene.button("Kzan").click(); render()
            val placed = native.map { it.copy(x = 104, y = 120 + (it.y - native[0].y)) }
            assertEquals(placed, editor.workingEnemies)
            val imported = placed[0].copy(initParam = 0x5678, properties = 0xA980, extra1 = 0x44, extra2 = 0xBE40, extra3 = 0xFA16)
            editor.updateEnemy(placed[0], imported); render()
            val before = listOf(imported, placed[1])
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertEquals(EnemyTravelArrow(IntOffset(104, 120), IntOffset(104, 370)), guide)
            assertTrue(scene.nodes().any { it.hasText("Pauses 64 frames at the bottom, then rises at 0.5 px/frame. These values are set by the game.") })
            scene.setNumber("Drop distance", "96"); render()
            scene.setNumber("Top pause", "20"); render()
            scene.button("4 px/frame").click(); render()
            scene.button("1.5 px/frame").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(before, editor.workingEnemies)
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.setNumber("Drop distance", "256"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.setNumber("Drop distance", "96"); render()
            scene.setNumber("Top pause", "0"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.setNumber("Top pause", "20"); render()
            scene.button("4 px/frame").click(); render()
            scene.button("1.5 px/frame").click(); render()
            scene.button("Even off-screen").click(); render()
            scene.button("Near the camera").click(); render()
            scene.setNumber("X:", "108"); render()
            scene.setNumber("Upper Y", "112"); render()
            assertEquals(EnemyTravelArrow(IntOffset(108, 112), IntOffset(108, 208)), guide)
            scene.button("Save").click(); render()
            val after = listOf(imported.copy(x = 108, y = 112, extra2 = 0xBE18, extra3 = 0x6014, properties = 0xA180), placed[1].copy(x = 108, y = 120))
            assertEquals(after, editor.workingEnemies)
            assertTrue(editor.undo()); assertEquals(before, editor.workingEnemies)
            assertTrue(editor.redo()); assertEquals(after, editor.workingEnemies); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            assertTrue(editor.undo()); assertEquals(after, editor.workingEnemies)
        }
    }

    @Test
    fun `Kzan reserves two records while custom collision followers remain individually editable`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val crowded = fixture().apply { repeat(31) { addEnemy(0xD47F, 8, 8) } }
        val original = crowded.workingEnemies.toList()
        crowded.addEnemy(KzanMotion.TOP, 104, 120)
        assertEquals(original, crowded.workingEnemies)
        crowded.removeEnemy(crowded.workingEnemies.last())
        crowded.addEnemy(KzanMotion.TOP, 104, 120)
        assertEquals(32, crowded.workingEnemies.size)
        val pair = crowded.workingEnemies.takeLast(2)
        assertEquals(EnemyFormation.KZAN, enemyPlacementRows(pair).single().formation)
        for (entries in listOf(pair.reversed(), pair.take(1), listOf(pair[0], original[0], pair[1]),
            listOf(pair[0], pair[1].copy(extra1 = 0x80)))) {
            assertTrue(enemyPlacementRows(entries).all { it.formation == null })
        }
        val editor = fixture().apply {
            addEnemy(KzanMotion.TOP, 104, 120)
            workingEnemies.last().let { updateEnemy(it, it.copy(extra1 = 0x80)) }
        }
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = { MaterialTheme { panel(editor, parser, 6, 7) } }) { scene, render ->
            assertEquals(2, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Drop distance") || it.hasText("Starting fall speed") })
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            assertEquals(listOf(pair[0].copy(x = 108), pair[1].copy(extra1 = 0x80)), editor.workingEnemies)
        }
    }

    @Test
    fun `Kzan imported zero top pause stays an explicit long wait and zero starting speed still accelerates`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply {
            addEnemy(KzanMotion.TOP, 104, 120)
            workingEnemies.first().let { updateEnemy(it, it.copy(extra2 = 0xAB00, extra3 = 0x6800)) }
        }
        val before = editor.workingEnemies.toList()
        assertEquals(65536, KzanMotion.pauseFrames(before[0]))
        assertEquals("0 px/frame", PlacementSpeed.KZAN.display(parser, 0, false))
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = { MaterialTheme { panel(editor, parser, 6, 7) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("Save").click(); render()
            assertEquals(before, editor.workingEnemies)
            scene.button("✎").click(); render()
            scene.button("65,536 frames").click(); render()
            scene.button("48 frames").click(); render()
            scene.setNumber("Top pause", "32"); render()
            scene.button("Save").click(); render()
            assertEquals(before[0].copy(extra3 = 0x6820), editor.workingEnemies[0])
            assertEquals(before[1], editor.workingEnemies[1])
            assertTrue(editor.undo()); assertEquals(before, editor.workingEnemies)
        }
        assertNull(KzanMotion.preview(before[0].copy(extra3 = 0)))
        assertNull(KzanMotion.preview(before[0].copy(y = 65520)))
        assertNull(KzanMotion.preview(before[0].copy(extra2 = 0xABFF)))
        val bytes = parser.getRomData().copyOf()
        bytes[parser.snesToPc(0xA68C06)] = 50
        bytes[parser.snesToPc(0xA68C6A)] = 0xA0.toByte()
        assertEquals(50 to 0.625, KzanMotion.returnMotion(RomParser(bytes)))
        bytes[parser.snesToPc(0xA68C68)] = 0
        assertNull(KzanMotion.returnMotion(RomParser(bytes)))
    }

    @Test
    fun `Eye picker matches Final Missile and stages mount and watcher settings together without losing imported words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseRoomStatesWithData(0x9A90).map { parser.parseEnemyPopulation(it.enemySetPtr) }
            .first { it.firstOrNull()?.id == EyeWatcher.SPECIES }
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("watcher"); render()
            scene.button("Eye").click(); render()
            val placed = native.map { it.copy(x = 104, y = 120) }
            assertEquals(placed, editor.workingEnemies)
            val mount = placed[0].copy(initParam = 0x5678, extra1 = 0x80, extra2 = 0xCAFE, extra3 = 0xABF0)
            val watcher = placed[1].copy(initParam = 0x1234, properties = 0xAC80, extra1 = 0x44, extra2 = 0xBEEF, extra3 = 0x1234)
            editor.updateEnemy(placed[0], mount)
            editor.updateEnemy(placed[1], watcher); render()
            val before = listOf(mount, watcher)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(-23, -7, 232, 248)), guide)
            scene.button("Left of eye").click(); render()
            scene.button("Above eye").click(); render()
            scene.button("Left").click(); render()
            scene.button("Right").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(before, editor.workingEnemies)
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.button("Left of eye").click(); render()
            scene.button("Above eye").click(); render()
            scene.button("Left").click(); render()
            scene.button("Right").click(); render()
            scene.setNumber("X:", "108"); render()
            scene.setNumber("Y:", "112"); render()
            assertEquals(EnemyTriggerArea(IntRect(-19, -15, 236, 240)), guide)
            scene.button("Save").click(); render()
            val after = listOf(mount.copy(x = 108, y = 112, extra3 = 0xABF2), watcher.copy(x = 108, y = 112, extra2 = 0xBEEE))
            assertEquals(after, editor.workingEnemies)
            assertTrue(editor.undo()); assertEquals(before, editor.workingEnemies)
            assertTrue(editor.redo()); assertEquals(after, editor.workingEnemies); render()
            scene.button("✎").click(); render()
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 2", "8004"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            assertNull(guide)
            scene.button("Cancel").click(); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            assertTrue(editor.undo()); assertEquals(after, editor.workingEnemies)
        }
    }

    @Test
    fun `Eye protects its fixed slots and groups all native pairs while custom separate records remain individual`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD47F, 8, 8) }
        val before = editor.workingEnemies.toList()
        editor.addEnemy(EyeWatcher.SPECIES, 104, 120)
        assertEquals(before, editor.workingEnemies)
        assertEquals("Eye needs the first two enemy slots · place it before other enemies", editor.enemyPlacementProblem(EyeWatcher.SPECIES))
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = { MaterialTheme { panel(editor, parser, 6, 7) } }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("watcher"); render()
            assertTrue(scene.button("Eye").config.contains(SemanticsProperties.Disabled))
        }
        for (room in listOf(0x9A90, 0x9E9F, 0x9F64)) {
            val native = parser.parseRoomStatesWithData(room).map { parser.parseEnemyPopulation(it.enemySetPtr) }
                .first { it.firstOrNull()?.id == EyeWatcher.SPECIES }.take(2)
            val row = enemyPlacementRows(native).single()
            assertEquals(EnemyFormation.EYE, row.formation)
            assertEquals(native, row.records(row.enemy))
            assertEquals(native.map { it.copy(x = 108, y = 112) }, row.records(row.enemy.copy(x = 108, y = 112)))
        }
        val mount = newEnemyPlacement(EyeWatcher.SPECIES, 104, 120, 256)
        val pair = EnemyFormation.EYE.members(mount)
        for (entries in listOf(pair.reversed(), pair.take(1), listOf(mount, before.single(), pair[1]),
            listOf(mount.copy(extra3 = 0x8004), pair[1]), listOf(mount, pair[1].copy(x = 112)))) {
            assertTrue(enemyPlacementRows(entries).all { it.formation == null })
        }
        val individual = fixture().apply {
            addEnemy(EyeWatcher.SPECIES, 104, 120, initParam = 0, properties = 0x2C00)
        }
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = { MaterialTheme { panel(individual, parser, 6, 7) } }) { scene, render ->
            scene.button("✎").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Mount position") || it.hasText("Closed eye faces") })
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            assertEquals(pair[1].copy(x = 108), individual.workingEnemies.single())
        }
    }

    @Test
    fun `Eye trigger follows loaded proximity constants and omits unsupported runtime code`() {
        val parser = TestRomHelper.requireRomParser()
        val entry = newEnemyPlacement(EyeWatcher.SPECIES, 104, 120, 256)
        assertEquals(EyeWatcher.Proximity(128, 128, 176, 128), EyeWatcher.proximity(parser))
        val bytes = parser.getRomData().copyOf()
        bytes[parser.snesToPc(0xA89050)] = 64
        bytes[parser.snesToPc(0xA89054)] = 48
        val changed = RomParser(bytes)
        assertEquals(EnemyTriggerArea(IntRect(41, 73, 168, 168)), EyeWatcher.preview(entry, changed))
        bytes[parser.snesToPc(0xA890FE)] = 0
        assertNull(EyeWatcher.preview(entry, RomParser(bytes)))
        assertNull(EyeWatcher.preview(entry.copy(extra3 = 0), parser))
        assertNull(EyeWatcher.preview(entry.copy(extra3 = 0x8004), parser))
    }

    @Test
    fun `Oum defaults match Halfie Climb and its rolling guide preserves imported unused parameters`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xD913)).enemySetPtr).first { it.id == 0xD37F }
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("rolling shell"); render()
            scene.button("Oum").click(); render()
            val placed = editor.workingEnemies.single()
            assertEquals(native.copy(x = 104, y = 120), placed)
            val imported = placed.copy(initParam = 0x5678, properties = 0xA980, extra1 = 0x44, extra2 = 0xBEEF, extra3 = 0xCAFE)
            editor.updateEnemy(placed, imported); render()
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(81, 0, 128, 256)), guide)
            assertFalse(scene.nodes().any { it.hasText("Facing") || it.hasText("Initial travel") || it.hasText("Patrol speed") })
            assertTrue(scene.nodes().any { it.hasText("While rolling, it can attack with Samus less than 32 px away horizontally, after its cooldown and between bounces.") })
            scene.setNumber("Drop Y", "112"); render()
            scene.button("Even off-screen").click(); render()
            scene.button("Near the camera").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(imported, editor.workingEnemies.single())
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.setNumber("X:", "108"); render()
            scene.setNumber("Drop Y", "112"); render()
            assertEquals(EnemyTriggerArea(IntRect(85, 0, 132, 256)), guide)
            scene.button("Even off-screen").click(); render()
            scene.button("Near the camera").click(); render()
            scene.button("Save").click(); render()
            val changed = imported.copy(x = 108, y = 112, properties = 0xA180)
            assertEquals(changed, editor.workingEnemies.single())
            assertNull(guide)
            assertTrue(editor.undo()); assertEquals(imported, editor.workingEnemies.single())
            assertTrue(editor.redo()); assertEquals(changed, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Oum rolling and attack ranges follow the loaded native checks and omit unsupported code shapes`() {
        val parser = TestRomHelper.requireRomParser()
        val entry = newEnemyPlacement(0xD37F, 104, 120, 256)
        val profile = assertNotNull(enemyPlacementProfile(entry.id))
        assertEquals(24, HorizontalAttackTrigger.OUM_ROLL.range(parser))
        assertEquals(32, HorizontalAttackTrigger.OUM_ATTACK.range(parser))
        val bytes = parser.getRomData().copyOf()
        bytes[parser.snesToPc(0xA2CE0E)] = 40
        bytes[parser.snesToPc(0xA2CE68)] = 48
        assertEquals(EnemyTriggerArea(IntRect(65, 0, 144, 256)), profile.placementGuide(entry, RomParser(bytes), 256))
        assertEquals(48, HorizontalAttackTrigger.OUM_ATTACK.range(RomParser(bytes)))
        bytes[parser.snesToPc(0xA2CE10)] = 0
        assertNull(profile.placementGuide(entry, RomParser(bytes), 256))
        bytes[parser.snesToPc(0xA2CE6A)] = 0
        assertNull(HorizontalAttackTrigger.OUM_ATTACK.range(RomParser(bytes)))
    }

    @Test
    fun `Puu picker groups Mt Everest defaults and stages grapple rise with both records and history`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xD0B9)).enemySetPtr).take(2)
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("powamp"); render()
            scene.button("Puu").click(); render()
            val original = native.map { it.copy(x = 104, y = 120) }
            assertEquals(original, editor.workingEnemies)
            val imported = original[0].copy(initParam = 0x1234, extra1 = 0x80, extra2 = 0xBEEF, extra3 = 0xCAFE)
            editor.updateEnemy(original[0], imported); render()
            val before = listOf(imported, original[1])
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertNull(guide)
            assertFalse(scene.nodes().any { it.hasText("Facing") || it.hasText("Flight speed") })
            scene.setNumber("X:", "112"); render()
            scene.button("Save").click(); render()
            assertEquals(before.map { it.copy(x = 112) }, editor.workingEnemies)
            assertTrue(editor.undo()); assertEquals(before, editor.workingEnemies); render()
            scene.button("✎").click(); render()
            scene.button("Custom · \$CAFE").click(); render()
            scene.button("112 px").click(); render()
            assertEquals(EnemyTravelArrow(IntOffset(104, 120), IntOffset(104, 8)), guide)
            scene.setNumber("Grapple rise", "80"); render()
            scene.setNumber("Resting Y", "176"); render()
            scene.button("Cancel").click(); render()
            assertEquals(before, editor.workingEnemies)
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.button("Custom · \$CAFE").click(); render()
            scene.button("112 px").click(); render()
            scene.setNumber("Grapple rise", "32768"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.setNumber("Grapple rise", "80"); render()
            scene.setNumber("X:", "108"); render()
            scene.setNumber("Resting Y", "112"); render()
            assertEquals(EnemyTravelArrow(IntOffset(108, 112), IntOffset(108, 32)), guide)
            scene.button("Even off-screen").click(); render()
            scene.button("Near the camera").click(); render()
            scene.button("Save").click(); render()
            val moved = before.map { it.copy(x = 108, y = 112, properties = it.properties and 0x0800.inv()) }.toMutableList()
            moved[0] = moved[0].copy(extra3 = 80)
            assertEquals(moved, editor.workingEnemies)
            assertTrue(editor.undo()); assertEquals(before, editor.workingEnemies)
            assertTrue(editor.redo()); assertEquals(moved, editor.workingEnemies); render()
            scene.button("✎").click(); render()
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 1", "0"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            assertNull(guide)
            scene.button("Cancel").click(); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            assertTrue(editor.undo()); assertEquals(moved, editor.workingEnemies)
        }
    }

    @Test
    fun `Puu reserves two records while preserving customized body and balloon records as individual parts`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val crowded = fixture().apply { repeat(31) { addEnemy(0xD47F, 8, 8) } }
        val before = crowded.workingEnemies.toList()
        crowded.addEnemy(PuuRise.SPECIES, 104, 120)
        assertEquals(before, crowded.workingEnemies)
        crowded.removeEnemy(crowded.workingEnemies.last())
        crowded.addEnemy(PuuRise.SPECIES, 104, 120)
        assertEquals(32, crowded.workingEnemies.size)
        val pair = crowded.workingEnemies.takeLast(2)
        assertEquals(EnemyFormation.PUU, enemyPlacementRows(pair).single().formation)
        for (entries in listOf(pair.reversed(), pair.take(1), listOf(pair[0], before[0], pair[1]),
            listOf(pair[0], pair[1].copy(extra3 = 0x1234)))) {
            assertTrue(enemyPlacementRows(entries).all { it.formation == null })
        }
        val editor = fixture().apply {
            pair.forEach { part ->
                addEnemy(part.id, part.x, part.y, initParam = part.initParam, properties = part.properties)
                updateEnemy(workingEnemies.last(), if (part.extra2 == 0) part.copy(extra3 = 0x1234) else part)
            }
        }
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = { MaterialTheme { panel(editor, parser, 6, 7) } }) { scene, render ->
            assertEquals(2, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Grapple rise") })
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            assertEquals(listOf(pair[0].copy(x = 108), pair[1].copy(extra3 = 0x1234)), editor.workingEnemies)
        }
    }

    @Test
    fun `Puu normal rise reads the loaded operand while grapple targets preserve custom encodings`() {
        val parser = TestRomHelper.requireRomParser()
        val entry = newEnemyPlacement(PuuRise.SPECIES, 104, 176, 256)
        assertEquals(64, PuuRise.normalRise(parser))
        assertEquals(EnemyTravelArrow(IntOffset(104, 176), IntOffset(104, 64)), PuuRise.preview(entry))
        assertNull(PuuRise.preview(entry.copy(extra2 = 0)))
        assertNull(PuuRise.preview(entry.copy(extra3 = 0)))
        assertNull(PuuRise.preview(entry.copy(extra3 = 0xFFFF)))
        val bytes = parser.getRomData().copyOf()
        bytes[parser.snesToPc(0xA8C19F)] = 48
        assertEquals(48, PuuRise.normalRise(RomParser(bytes)))
        bytes[parser.snesToPc(0xA8C335)] = 0
        assertNull(PuuRise.normalRise(RomParser(bytes)))
    }

    @Test
    fun `ninja pirate defaults match Metal Pirates and Climb records and use searchable color names`() {
        val parser = TestRomHelper.requireRomParser()
        for ((id, room, color) in listOf(Triple(0xF593, 0xB62B, "gold"), Triple(0xF613, 0x96BA, "silver"))) {
            val entries = parser.parseRoomStatesWithData(room).flatMap { parser.parseEnemyPopulation(it.enemySetPtr) }
            assertTrue(entries.any { it.id == id && newEnemyPlacement(id, it.x, it.y, 768) == it })
            assertTrue(matchesEnemyPlacement(id, RomParser.enemyName(id), "$color ninja"))
        }
    }

    @Test
    fun `ninja pirate controls stage rounded posts and preserve opaque imported words through save and history`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        for (id in listOf(0xF593, 0xF613)) {
            val editor = fixture()
            var guide: EnemyPlacementGuide? = null
            withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
                MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
            }) { scene, render ->
                scene.button("+ Add Enemy & Objects").click(); render()
                scene.searchEnemies(if (id == 0xF593) "gold ninja" else "silver ninja"); render()
                scene.button(RomParser.enemyName(id)).click(); render()
                val placed = editor.workingEnemies.single()
                val original = placed.copy(initParam = 0x5678, properties = 0xA180, extra1 = 0x44, extra2 = 0xA4B0, extra3 = 0xFFFF)
                editor.updateEnemy(placed, original); render()
                scene.button("✎").click(); render()
                assertNull(guide)
                assertFalse(scene.nodes().any { it.hasText("Jump pace") || it.hasText("Nearby shots") || it.hasText("Facing") })
                scene.button("Right").click(); render()
                scene.button("Left").click(); render()
                scene.button("Cancel").click(); render()
                assertEquals(original, editor.workingEnemies.single())
                scene.button("✎").click(); render()
                scene.setNumber("X:", "112"); render()
                scene.button("Save").click(); render()
                assertEquals(original.copy(x = 112), editor.workingEnemies.single(), "Moving a custom arena must retain its opaque spacing")
                assertTrue(editor.undo()); assertEquals(original, editor.workingEnemies.single()); render()
                scene.button("✎").click(); render()
                scene.button("Custom · \$FFFF").click(); render()
                scene.button("128 px").click(); render()
                scene.button("Right").click(); render()
                scene.button("Left").click(); render()
                assertEquals(EnemyPatrolPreview(102, 234, 120), guide)
                scene.setNumber("X:", "108"); render()
                scene.setNumber("Standing Y", "112"); render()
                assertEquals(EnemyPatrolPreview(106, 238, 112), guide)
                scene.button("Left").click(); render()
                scene.button("Right").click(); render()
                assertNull(guide)
                assertTrue(scene.nodes().any { it.hasText("Keep both fighting posts inside the room.") })
                scene.button("Right").click(); render()
                scene.button("Left").click(); render()
                scene.setNumber("Post spacing", "256"); render()
                assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
                scene.setNumber("Post spacing", "128"); render()
                scene.button("Near the camera").click(); render()
                scene.button("Even off-screen").click(); render()
                scene.button("Save").click(); render()
                val changed = original.copy(x = 108, y = 112, extra2 = 0xA4B1, extra3 = 128, properties = 0xA980)
                assertEquals(changed, editor.workingEnemies.single())
                assertNull(guide)
                assertTrue(editor.undo()); assertEquals(original, editor.workingEnemies.single())
                assertTrue(editor.redo()); assertEquals(changed, editor.workingEnemies.single()); render()
                scene.button("✎").click(); render()
                scene.setNumber("Post spacing", "0"); render()
                assertNull(guide, "A valid single post must not show an invalid red patrol line")
                assertTrue(scene.nodes().any { it.hasText("Both posts at X 108. It can still kick, jump and throw claws.") })
                scene.button("Save").click(); render()
                assertEquals(changed.copy(extra3 = 0), editor.workingEnemies.single())
            }
        }
    }

    @Test
    fun `ninja post rounding reads the loaded acceleration loop and omits wrapped or unsupported arenas`() {
        val parser = TestRomHelper.requireRomParser()
        val entry = newEnemyPlacement(0xF593, 232, 176, 768)
        assertEquals(NinjaPosts(231, 425, 328, 231), NinjaPirateArena.posts(entry, parser))
        val right = entry.copy(x = 536, extra2 = 0)
        assertEquals(NinjaPosts(343, 537, 440, 537), NinjaPirateArena.posts(right, parser))
        assertEquals(NinjaPosts(128, 128, 128, 128), NinjaPirateArena.posts(newEnemyPlacement(0xF613, 128, 176, 256), parser))
        assertNull(NinjaPirateArena.posts(entry.copy(extra3 = 256), parser))
        assertNull(NinjaPirateArena.posts(entry.copy(extra3 = 0xFFFF), parser))
        assertNull(NinjaPirateArena.posts(entry.copy(x = 0, extra2 = 0), parser))
        assertNull(NinjaPirateArena.posts(entry.copy(x = 65535), parser))
        val bytes = parser.getRomData().copyOf()
        val acceleration = parser.snesToPc(0xB2F63B)
        bytes[acceleration] = 64
        assertEquals(NinjaPosts(227, 429, 328, 227), NinjaPirateArena.posts(entry, RomParser(bytes)))
        bytes[acceleration] = 0
        assertNull(NinjaPirateArena.posts(entry, RomParser(bytes)))
        bytes[acceleration] = 32
        bytes[parser.snesToPc(0xB2F63D)] = 0
        assertNull(NinjaPirateArena.posts(entry, RomParser(bytes)))
    }

    @Test
    fun `Polyp vent defaults match Volcano and guided edits preserve unused imported words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xAE32)).enemySetPtr).first { it.id == 0xD1FF }
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1100), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("lava rocks"); render()
            scene.button("Polyp").click(); render()
            val placed = editor.workingEnemies.single()
            assertEquals(native.copy(x = 104, y = 120), placed)
            val imported = placed.copy(initParam = 0x1234, extra1 = 0x80, extra2 = 0xBEEF, extra3 = 0xCAFE)
            editor.updateEnemy(placed, imported); render()
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(41, 57, 168, 184)), guide)
            assertFalse(scene.nodes().any { it.hasText("Flight speed") || it.hasText("Facing") })
            scene.setNumber("Vent Y", "112"); render()
            scene.button("Hidden").click(); render()
            scene.button("Visible").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(imported, editor.workingEnemies.single())
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.setNumber("X:", "108"); render()
            scene.setNumber("Vent Y", "112"); render()
            scene.button("Near the camera").click(); render()
            scene.button("Even off-screen").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(45, 49, 172, 176)), guide)
            scene.button("Save").click(); render()
            val changed = imported.copy(x = 108, y = 112, properties = imported.properties or 0x0800)
            assertEquals(changed, editor.workingEnemies.single())
            assertNull(guide)
            assertTrue(editor.undo()); assertEquals(imported, editor.workingEnemies.single())
            assertTrue(editor.redo()); assertEquals(changed, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Reflec facing menu stages eight native poses and retains unrelated or custom imported values`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        withHeadlessComposeScene(Constraints.fixed(640, 1100), content = { MaterialTheme { panel(editor, parser, 6, 7) } }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("reflector"); render()
            scene.button("Reflec").click(); render()
            val placed = editor.workingEnemies.single()
            val debug = parser.snesToPc(0xB4E86F)
            assertEquals(enemyEntryFromFields(List(8) { parser.readUInt16At(debug + 2 * it) }).copy(x = 104, y = 120), placed)
            val imported = placed.copy(initParam = 0x1234, properties = 0xA880, extra1 = 0x80, extra3 = 0xBEEF)
            editor.updateEnemy(placed, imported); render()
            scene.button("✎").click(); render()
            scene.button("Left").click(); render()
            scene.button("Up-right").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(imported, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Left").click(); render()
            for (label in ReflecFacing.choices.values) assertTrue(scene.nodes().any { it.hasText(label) })
            scene.button("Down-left").click(); render()
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            val changed = imported.copy(x = 108, extra2 = 7)
            assertEquals(changed, editor.workingEnemies.single())
            assertTrue(editor.undo()); assertEquals(imported, editor.workingEnemies.single())
            assertTrue(editor.redo()); assertEquals(changed, editor.workingEnemies.single())
            val custom = changed.copy(extra2 = 0xC0DE)
            editor.updateEnemy(editor.workingEnemies.single(), custom); render()
            scene.button("✎").click(); render()
            assertTrue(scene.nodes().any { it.hasText("Custom · \$C0DE") })
            scene.setNumber("Y:", "112"); render()
            scene.button("Save").click(); render()
            assertEquals(custom.copy(y = 112), editor.workingEnemies.single())
        }
    }

    @Test
    fun `Polyp trigger and Reflec pose reads follow active ROM operands and omit unsupported shapes`() {
        val parser = TestRomHelper.requireRomParser()
        val entry = newEnemyPlacement(0xD1FF, 104, 120, 256)
        val bytes = parser.getRomData().copyOf()
        bytes[parser.snesToPc(0xA2B59A)] = 32
        bytes[parser.snesToPc(0xA2B5A3)] = 48
        assertEquals(EnemyTriggerArea(IntRect(73, 73, 136, 168)), PolypVent.trigger(entry, RomParser(bytes)))
        bytes[parser.snesToPc(0xA2B599)] = 0
        assertNull(PolypVent.trigger(entry, RomParser(bytes)))
        bytes[parser.snesToPc(0xA2B599)] = 0xA9.toByte()
        bytes[parser.snesToPc(0xA2B5A5)] = 0
        assertNull(PolypVent.trigger(entry, RomParser(bytes)))
        assertNull(ReflecFacing.initialRecord(entry.copy(id = 0xDBFF, extra2 = 8), parser))
        val reflec = newEnemyPlacement(0xDBFF, 104, 120, 256)
        assertNotNull(ReflecFacing.initialRecord(reflec, parser))
        bytes[parser.snesToPc(0xA3DB4C)] = 0
        assertNull(ReflecFacing.initialRecord(reflec, RomParser(bytes)))
    }

    @Test
    fun `Evir picker stages linked movement controls without losing imported packed bytes`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xD461)).enemySetPtr).take(3)
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("evir"); render()
            scene.button("Evir").click(); render()
            val original = native.map { it.copy(x = 104, y = 120) }
            assertEquals(original, editor.workingEnemies)
            val imported = original[0].copy(initParam = 0x1234, properties = 0xA080, extra1 = 0x80, extra3 = 0xFAF8)
            editor.updateEnemy(original[0], imported); render()
            val before = listOf(imported) + original.drop(1)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Facing") })
            assertEquals("251", scene.numberText("Turn every"))
            assertEquals(EnemyTriggerArea(IntRect(-23, 0, 232, 256)), guide)
            scene.setNumber("Turn every", "25"); render()
            scene.button("Cancel").click(); render()
            assertEquals(before, editor.workingEnemies)
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.setNumber("Turn every", "257"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.setNumber("Turn every", "25"); render()
            scene.setNumber("X:", "108"); render()
            scene.setNumber("Starting Y", "112"); render()
            scene.button("Save").click(); render()
            val moved = before.map { it.copy(x = 108, y = 112) }.toMutableList()
            moved[0] = moved[0].copy(extra3 = 0x18F8)
            assertEquals(moved, editor.workingEnemies, "Turn interval must preserve the imported speed byte")
            scene.button("✎").click(); render()
            scene.button("Custom · $00F8").click(); render()
            scene.button("0.75 px/frame").click(); render()
            assertTrue(scene.nodes().any { it.hasText("After the first turn: 18.75 px between turns. The game sets its first turn.") })
            scene.button("Near the camera").click(); render()
            scene.button("Even off-screen").click(); render()
            scene.button("Save").click(); render()
            val changed = moved.mapIndexed { index, entry -> entry.copy(
                properties = entry.properties or if (index < 2) 0x0800 else 0,
                extra3 = if (index == 0) 0x180C else entry.extra3) }
            assertEquals(changed, editor.workingEnemies)
            assertTrue(editor.undo()); assertEquals(moved, editor.workingEnemies)
            assertTrue(editor.redo()); assertEquals(changed, editor.workingEnemies); render()
            scene.button("✎").click(); render()
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 1", "1"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            assertNull(guide)
            scene.button("Cancel").click(); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            assertTrue(editor.undo()); assertEquals(changed, editor.workingEnemies)
        }
    }

    @Test
    fun `Evir reserves three population slots and one graphics slot while keeping custom parts independent`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val crowded = fixture().apply { repeat(30) { addEnemy(0xD47F, 8, 8) } }
        val before = crowded.workingEnemies.toList()
        crowded.addEnemy(EvirFlight.BODY, 104, 120)
        assertEquals(before, crowded.workingEnemies)
        crowded.removeEnemy(crowded.workingEnemies.last())
        crowded.addEnemy(EvirFlight.BODY, 104, 120)
        assertEquals(32, crowded.workingEnemies.size)
        val parts = crowded.workingEnemies.takeLast(3)
        assertEquals(EnemyFormation.EVIR, enemyPlacementRows(parts).single().formation)
        for (records in listOf(parts.take(2), parts.reversed(),
            listOf(parts[0], before[0]) + parts.drop(1), listOf(parts[0], parts[1].copy(extra3 = 0xCAFE), parts[2]))) {
            assertTrue(enemyPlacementRows(records).all { it.formation == null })
        }
        val room = assertNotNull(parser.readRoomHeader(0x95FF))
        val graphicsEditor = EditorState().apply {
            testMode = true; loadRoom(room.roomId, parser, room)
            for (id in listOf(0xCEFF, 0xD47F)) addEnemy(id, 48, 80)
            addEnemy(EvirFlight.BODY, 104, 120)
        }
        assertEquals(5, graphicsEditor.workingEnemies.size, graphicsEditor.statusMessage)
        assertEquals(listOf(0xEA7F, 0xCEFF, 0xD47F, EvirFlight.BODY), assertNotNull(graphicsEditor.enemyGraphicsSlots()).occupied)
        assertFalse(assertNotNull(graphicsEditor.enemyGraphicsSlots()).blocks(EvirFlight.BODY))
        assertTrue(assertNotNull(graphicsEditor.enemyGraphicsSlots()).blocks(0xD63F))
        val custom = fixture().apply {
            parts.forEach { part ->
                addEnemy(part.id, part.x, part.y, initParam = part.initParam, properties = part.properties)
                updateEnemy(workingEnemies.last(), part.copy(extra3 = if (part.extra2 == 1) 0xCAFE else part.extra3))
            }
        }
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = { MaterialTheme { panel(custom, parser, 6, 7) } }) { scene, render ->
            assertEquals(3, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Turn every") })
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            assertEquals(parts[0].copy(x = 108), custom.workingEnemies[0])
            assertEquals(parts[1].copy(extra3 = 0xCAFE), custom.workingEnemies[1])
            assertEquals(parts[2], custom.workingEnemies[2])
        }
    }

    @Test
    fun `Evir repeated travel and shot guide read loaded ROM values without inventing initial endpoints`() {
        val parser = TestRomHelper.requireRomParser()
        val entry = newEnemyPlacement(EvirFlight.BODY, 104, 120, 512)
        val profile = assertNotNull(enemyPlacementProfile(entry.id))
        assertEquals(249, EvirFlight.turnFrames(entry))
        assertEquals(124.5, EvirFlight.legTravel(entry, parser))
        assertEquals(entry.copy(extra3 = 8), EvirFlight.withTurnFrames(entry, 1))
        assertEquals(entry.copy(extra3 = 0xFF08), EvirFlight.withTurnFrames(entry, 256))
        assertNull(EvirFlight.legTravel(entry.copy(extra3 = 0xF8FF), parser))
        val bytes = parser.getRomData().copyOf()
        val range = parser.snesToPc(0xA889DD)
        bytes[range] = 64
        assertEquals(EnemyTriggerArea(IntRect(41, 0, 168, 256)), profile.placementGuide(entry, RomParser(bytes), 256))
        bytes[range - 1] = 0
        assertNull(profile.placementGuide(entry, RomParser(bytes), 256))
        val speed = parser.snesToPc(0xA88187) + 8 * 8
        bytes[speed + 3] = 0x40
        assertNull(EvirFlight.legTravel(entry, RomParser(bytes)), "Unequal up/down speeds cannot promise one travel distance")
        bytes[speed + 7] = 0xC0.toByte()
        assertEquals(62.25, EvirFlight.legTravel(entry, RomParser(bytes)))
    }

    @Test
    fun `Lavaman picker groups its native parts and stages packed range and speed edits with history`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xAEB4)).enemySetPtr).take(3)
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1100), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("lavaman"); render()
            scene.button(RomParser.enemyName(0xE83F)).click(); render()
            val original = native.map { it.copy(x = 104, y = 120) }
            assertEquals(original, editor.workingEnemies)
            val imported = original.first().copy(initParam = 0x1234, extra1 = 0x80, extra3 = 0xF860)
            editor.updateEnemy(original.first(), imported); render()
            val before = listOf(imported) + original.drop(1)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(9, 0, 200, 256)), guide)
            assertTrue(scene.nodes().any { it.hasText("Custom · $00F8") })
            scene.setNumber("Attack range", "48"); render()
            scene.setNumber("Head Y", "112"); render()
            scene.button("Cancel").click(); render()
            assertEquals(before, editor.workingEnemies)
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.setNumber("Attack range", "256"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.setNumber("Attack range", "0"); render()
            assertNull(guide)
            scene.setNumber("Attack range", "48"); render()
            scene.setNumber("X:", "108"); render()
            scene.setNumber("Head Y", "112"); render()
            assertEquals(EnemyTriggerArea(IntRect(61, 0, 156, 256)), guide)
            scene.button("Save").click(); render()
            val moved = before.map { it.copy(x = 108, y = 112) }.toMutableList()
            moved[0] = moved[0].copy(extra3 = 0xF830)
            assertEquals(moved, editor.workingEnemies, "Range edits must preserve an imported speed byte")
            scene.button("✎").click(); render()
            scene.button("Custom · $00F8").click(); render()
            scene.button("2 px/frame").click(); render()
            scene.button("Even off-screen").click(); render()
            scene.button("Near the camera").click(); render()
            scene.button("Save").click(); render()
            val changed = moved.map { it.copy(properties = it.properties and 0x0800.inv()) }.toMutableList()
            changed[0] = changed[0].copy(extra3 = 0x2030)
            assertEquals(changed, editor.workingEnemies, "Speed edits must preserve the range and all unrelated words")
            assertTrue(editor.undo()); assertEquals(moved, editor.workingEnemies)
            assertTrue(editor.redo()); assertEquals(changed, editor.workingEnemies); render()
            scene.button("✎").click(); render()
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 1", "1"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            assertNull(guide)
            scene.button("Cancel").click(); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            assertTrue(editor.undo()); assertEquals(changed, editor.workingEnemies)
        }
    }

    @Test
    fun `Lavaman reserves three slots and keeps customized or interrupted components independent`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { repeat(30) { addEnemy(0xD47F, 8, 8) } }
        val before = editor.workingEnemies.toList()
        editor.addEnemy(0xE83F, 104, 120)
        assertEquals(before, editor.workingEnemies)
        editor.removeEnemy(editor.workingEnemies.last())
        editor.addEnemy(0xE83F, 104, 120)
        assertEquals(32, editor.workingEnemies.size)
        val parts = editor.workingEnemies.takeLast(3)
        assertEquals(EnemyFormation.LAVAMAN, enemyPlacementRows(parts).single().formation)
        assertTrue(editor.undo()); assertEquals(before.dropLast(1), editor.workingEnemies)
        assertTrue(editor.redo()); assertEquals(parts, editor.workingEnemies.takeLast(3))
        for (records in listOf(parts.take(2), parts.reversed(), listOf(parts[0], before[0]) + parts.drop(1),
            listOf(parts[0], parts[1].copy(extra3 = 0xCAFE), parts[2]))) {
            assertTrue(enemyPlacementRows(records).all { it.formation == null })
        }
        val custom = fixture().apply {
            parts.forEach { part ->
                addEnemy(part.id, part.x, part.y, initParam = part.initParam, properties = part.properties)
                updateEnemy(workingEnemies.last(), part.copy(extra3 = if (part.extra2 == 1) 0xCAFE else part.extra3))
            }
        }
        withHeadlessComposeScene(Constraints.fixed(640, 1100), content = { MaterialTheme { panel(custom, parser, 6, 7) } }) { scene, render ->
            assertEquals(3, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Attack range") })
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            assertEquals(parts[0].copy(x = 108), custom.workingEnemies[0])
            assertEquals(parts[1].copy(extra3 = 0xCAFE), custom.workingEnemies[1])
            assertEquals(parts[2], custom.workingEnemies[2])
        }
        val speed = PlacementSpeed.LAVAMAN
        assertEquals("3.625 px/frame", speed.display(parser, 58, false))
        val bytes = parser.getRomData().copyOf()
        val address = parser.snesToPc(0xA88187) + 58 * 8
        bytes[address] = 2; bytes[address + 2] = 0; bytes[address + 3] = 0
        assertEquals("2 px/frame", speed.display(RomParser(bytes), 58, false))
    }

    @Test
    fun `Alcoon pencil previews its landing and stages a buried position without changing imported words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply {
            for (row in 10..15) for (col in 0..15) setTileProperties(col, row, 8, 0)
        }
        val selectedY = mutableStateOf(7)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1100), content = {
            MaterialTheme { panel(editor, parser, 6, selectedY.value, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("burrowing fireball"); render()
            scene.button("Alcoon").click(); render()
            val placed = editor.workingEnemies.single()
            val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0x93AA)).enemySetPtr).first { it.id == 0xE9BF }
            assertEquals(native.copy(x = 104, y = 120), placed)
            val imported = placed.copy(initParam = 0x1234, properties = 0xA980, extra1 = 0x80, extra2 = 0xBEEF, extra3 = 0xCAFE)
            editor.updateEnemy(placed, imported); render()
            scene.button("✎").click(); render()
            assertNull(guide)
            scene.button("Place under floor at (104, 184)").click(); render()
            val expected = EnemyTriggerArea(IntRect(25, 105, 184, 168), EnemyTravelArrow(IntOffset(104, 184), IntOffset(104, 136)))
            assertEquals(expected, guide)
            assertEquals(imported, editor.workingEnemies.single(), "The helper changes only the inspector draft")
            scene.button("Cancel").click(); render()
            assertEquals(imported, editor.workingEnemies.single())
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.button("Place under floor at (104, 184)").click(); render()
            editor.setTileProperties(6, 9, 8, 0); render()
            assertEquals(EnemyTriggerArea(IntRect(25, 89, 184, 152), EnemyTravelArrow(IntOffset(104, 184), IntOffset(104, 120))), guide)
            assertTrue(editor.undo()); render()
            assertEquals(expected, guide, "Terrain changes must invalidate the landing guide")
            scene.button("Even off-screen").click(); render()
            scene.button("Near the camera").click(); render()
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            val saved = imported.copy(x = 108, y = 184, properties = 0xA180)
            assertEquals(saved, editor.workingEnemies.single())
            assertNull(guide)
            selectedY.value = 11; render()
            scene.button("✎").click(); render()
            scene.described("Hiding Y HEX").click(); render()
            assertEquals(saved, editor.workingEnemies.single(), "Switching number base is not an edit")
            scene.button("Cancel").click(); render()
            assertTrue(editor.undo()); assertEquals(imported, editor.workingEnemies.single())
            assertTrue(editor.redo()); assertEquals(saved, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Alcoon probes only supported flat terrain and its trigger values follow the loaded ROM`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        val setup = assertNotNull(AlcoonBurrow.setup(parser))
        assertEquals(AlcoonSetup(80, 32, 112, 150, 8, 24), setup)
        val editor = fixture().apply { for (row in 10..15) for (col in 0..15) setTileProperties(col, row, 8, 0) }
        val entry = newEnemyPlacement(0xE9BF, 104, 184, 256)
        val profile = assertNotNull(enemyPlacementProfile(entry.id))
        assertEquals(IntOffset(104, 136), AlcoonBurrow.landing(editor, entry, setup))
        assertEquals(true, AlcoonBurrow.buried(editor, entry, parser))
        assertEquals(IntOffset(104, 184), AlcoonBurrow.nearbyHidingSpot(editor, entry.copy(y = 120), parser))
        for (type in listOf(1, 5, 13)) {
            editor.setTileProperties(6, 9, type, 0)
            assertNull(profile.placementGuide(entry, parser, 256, editor), "Unsupported terrain type $type must not get a guessed landing")
        }
        editor.setTileProperties(6, 9, 0, 0)
        editor.setTileProperties(6, 11, 13, 0)
        assertNull(AlcoonBurrow.buried(editor, entry, parser), "Custom collision must not be reported as exposed air")
        editor.setTileProperties(6, 11, 8, 0)
        assertNull(AlcoonBurrow.landing(editor, entry.copy(x = 0), setup))
        assertNull(AlcoonBurrow.landing(editor, entry.copy(y = 120), setup))
        bytes[parser.snesToPc(0xA8DCC7)] = 96
        bytes[parser.snesToPc(0xA8DD80)] = 48
        bytes[parser.snesToPc(0xA8DCCB)] = 0x90.toByte()
        assertEquals(EnemyTriggerArea(IntRect(9, 89, 200, 184), EnemyTravelArrow(IntOffset(104, 184), IntOffset(104, 136))),
            profile.placementGuide(entry, RomParser(bytes), 256, editor))
        bytes[parser.snesToPc(0xA8DCC7)] = 0
        assertNull(profile.placementGuide(entry, RomParser(bytes), 256, editor))
        bytes[parser.snesToPc(0xA8DD92)] = 0
        assertNull(AlcoonBurrow.setup(RomParser(bytes)))
        val empty = fixture()
        assertNull(AlcoonBurrow.nearbyHidingSpot(empty, entry, parser))
        assertNull(AlcoonBurrow.landing(empty, entry, setup))
    }

    @Test
    fun `Holtz and Squeept picker pairs preserve imported body words through guided edits and history`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        for ((id, roomId) in listOf(0xD33F to 0xB1E5, 0xD2BF to 0xAFA3)) {
            val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(roomId)).enemySetPtr)
            val at = native.indexOfFirst { it.id == id && it.extra2 and 0x8000 == 0 }
            assertTrue(at >= 0)
            val editor = fixture()
            var guide: EnemyPlacementGuide? = null
            withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
                MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
            }) { scene, render ->
                scene.button("+ Add Enemy & Objects").click(); render()
                scene.searchEnemies(RomParser.enemyName(id)); render()
                scene.button(RomParser.enemyName(id)).click(); render()
                val original = native.subList(at, at + 2).map { it.copy(x = 104, y = 120) }
                assertEquals(original, editor.workingEnemies)
                val imported = original.first().copy(initParam = 0x1234, extra1 = 0x80, extra2 = 0x3456, extra3 = 0xBEEF)
                editor.updateEnemy(original.first(), imported); render()
                val before = listOf(imported, original.last())
                assertEquals(1, scene.nodes().count { it.hasText("✎") })
                scene.button("✎").click(); render()
                assertFalse(scene.nodes().any { it.hasText("Facing") })
                val yLabel = if (id == 0xD33F) "Y:" else "Launch Y"
                val expectedGuide = if (id == 0xD33F) EnemyTriggerArea(IntRect(-7, 0, 216, 256))
                    else EnemyTravelArrow(IntOffset(104, 120), IntOffset(104, -31))
                assertEquals(expectedGuide, guide)
                scene.setNumber(yLabel, "112"); render()
                scene.button("Cancel").click(); render()
                assertEquals(before, editor.workingEnemies)
                assertNull(guide)
                scene.button("✎").click(); render()
                scene.setNumber(yLabel, "112"); render()
                scene.setNumber("X:", "108"); render()
                if (id == 0xD33F) {
                    scene.button("Near the camera").click(); render()
                    scene.button("Even off-screen").click(); render()
                }
                scene.button("Save").click(); render()
                val moved = before.map { it.copy(x = 108, y = 112, properties = it.properties or if (id == 0xD33F) 0x0800 else 0) }
                assertEquals(moved, editor.workingEnemies)
                assertNull(guide)
                assertTrue(editor.undo()); assertEquals(before, editor.workingEnemies)
                assertTrue(editor.redo()); assertEquals(moved, editor.workingEnemies); render()
                scene.button("✎").click(); render()
                scene.button("▸ Advanced").click(); render()
                scene.setNumber("Parameter 1", "8000"); render()
                assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
                assertNull(guide)
                scene.button("Cancel").click(); render()
                scene.button("✕").click(); render()
                assertTrue(editor.workingEnemies.isEmpty())
                assertTrue(editor.undo()); assertEquals(moved, editor.workingEnemies)
            }
        }
    }

    @Test
    fun `flame pairs reserve consecutive slots and retain individual custom or interrupted parts`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        for (id in listOf(0xD33F, 0xD2BF)) {
            val editor = fixture().apply { repeat(31) { addEnemy(0xD47F, 8, 8) } }
            val before = editor.workingEnemies.toList()
            editor.addEnemy(id, 104, 120)
            assertEquals(before, editor.workingEnemies)
            editor.removeEnemy(editor.workingEnemies.last())
            editor.addEnemy(id, 104, 120)
            val (body, flames) = editor.workingEnemies.takeLast(2)
            for (records in listOf(listOf(body), listOf(body, before.first(), flames), listOf(body, flames.copy(extra3 = 0xCAFE)))) {
                assertEquals(records, enemyPlacementRows(records).map { it.enemy }.toList())
            }
            val custom = flames.copy(extra2 = 0x8010, extra3 = 0xCAFE)
            editor.updateEnemy(flames, custom)
            withHeadlessComposeScene(Constraints.fixed(640, 1000), content = { MaterialTheme { panel(editor, parser, 6, 7) } }) { scene, render ->
                assertEquals(2, scene.nodes().count { it.hasText("✎") })
                scene.button("✎").click(); render()
                assertFalse(scene.nodes().any { it.hasText("Facing") })
                scene.setNumber("X:", "108"); render()
                scene.button("Save").click(); render()
                assertEquals(listOf(body.copy(x = 108), custom), editor.workingEnemies.takeLast(2))
            }
        }
    }

    @Test
    fun `Squeept jump guides read the active gravity and velocity table and omit unsupported code shapes`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        assertEquals(listOf(151, 116, 93, 60), SqueeptLeap.jumps(parser)?.map { it.maxRise })
        assertEquals(listOf(150, 115, 92, 59), SqueeptLeap.jumps(parser)?.map { it.minRise })
        val entry = newEnemyPlacement(0xD2BF, 104, 240, 256)
        val profile = assertNotNull(enemyPlacementProfile(entry.id))
        assertEquals(EnemyTravelArrow(IntOffset(104, 240), IntOffset(104, 89)), profile.placementGuide(entry, parser, 512))
        assertNull(profile.placementGuide(entry.copy(extra2 = 0x8000), parser, 512))
        val gravity = listOf(0xA2BF64, 0xA2BFA2, 0xA2BFEA).map(parser::snesToPc)
        bytes[gravity.first()] = 64
        assertNull(SqueeptLeap.jumps(RomParser(bytes)))
        for (address in gravity) bytes[address] = 64
        assertTrue(assertNotNull(SqueeptLeap.jumps(RomParser(bytes))).maxOf { it.maxRise } < 151)
        bytes[parser.snesToPc(0xA2BF21)] = 0
        assertNull(SqueeptLeap.jumps(RomParser(bytes)))
        assertNull(enemyFacingFieldInfo(0xD33F), "Holtz's native AI does not use its init word as facing")
    }

    @Test
    fun `fly picker defaults and pencils preserve imported parameters while editing off-screen activity`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        for ((id, roomId, query) in listOf(Triple(0xD0FF, 0x9879, "mellow"), Triple(0xD13F, 0xA815, "mella"),
            Triple(0xD17F, 0xD646, "memu"))) {
            val editor = fixture()
            var guide: EnemyPlacementGuide? = null
            withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
                MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
            }) { scene, render ->
                scene.button("+ Add Enemy & Objects").click(); render()
                scene.searchEnemies(query); render()
                scene.button(RomParser.enemyName(id)).click(); render()
                val placed = editor.workingEnemies.single()
                val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(roomId)).enemySetPtr).first { it.id == id }
                assertEquals(native.copy(x = 104, y = 120), placed)
                assertEquals("Swoop < 112 px · Near the camera", enemyMovementSummary(placed, parser))
                val imported = placed.copy(initParam = 0x1234, properties = 0xA180, extra1 = 0x80, extra2 = 0xBEEF, extra3 = 0xCAFE)
                editor.updateEnemy(placed, imported); render()
                scene.button("✎").click(); render()
                assertEquals(EnemyTriggerArea(IntRect(-7, 0, 216, 256)), guide)
                assertFalse(scene.nodes().any { it.hasText("Flight speed") })
                scene.button("Near the camera").click(); render()
                scene.button("Even off-screen").click(); render()
                scene.setNumber("X:", "108"); render()
                assertEquals(EnemyTriggerArea(IntRect(-3, 0, 220, 256)), guide)
                assertEquals(imported, editor.workingEnemies.single())
                scene.button("Cancel").click(); render()
                assertEquals(imported, editor.workingEnemies.single())
                assertNull(guide)
                scene.button("✎").click(); render()
                scene.button("Near the camera").click(); render()
                scene.button("Even off-screen").click(); render()
                scene.setNumber("X:", "108"); render()
                scene.button("Save").click(); render()
                val saved = imported.copy(x = 108, properties = 0xA980)
                assertEquals(saved, editor.workingEnemies.single())
                assertNull(guide)
                assertTrue(editor.undo()); assertEquals(imported, editor.workingEnemies.single())
                assertTrue(editor.redo()); assertEquals(saved, editor.workingEnemies.single())
            }
        }
    }

    @Test
    fun `fly swoop guides require matching recognized range checks for both circling directions`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        val trigger = HorizontalAttackTrigger.FLY_SWOOP
        val entry = newEnemyPlacement(0xD0FF, 104, 120, 256)
        val profile = assertNotNull(enemyPlacementProfile(entry.id))
        val clockwise = parser.snesToPc(0xA2B15A)
        val anticlockwise = parser.snesToPc(0xA2B188)
        assertEquals(112, trigger.range(parser))
        bytes[clockwise] = 48
        assertNull(trigger.range(RomParser(bytes)), "A single band cannot represent two different native ranges")
        bytes[anticlockwise] = 48
        assertEquals(EnemyTriggerArea(IntRect(57, 0, 152, 256)), profile.placementGuide(entry, RomParser(bytes), 256))
        bytes[clockwise] = 0; bytes[anticlockwise] = 0
        assertNull(profile.placementGuide(entry, RomParser(bytes), 256))
        bytes[clockwise] = 48; bytes[anticlockwise] = 48
        bytes[anticlockwise + 3] = 0
        assertNull(trigger.range(RomParser(bytes)), "Custom range-call targets must not produce a native guide")
    }

    @Test
    fun `BTS bases preserve history and invalid drafts stay visible until replaced or selection changes`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        val x = mutableStateOf(0)
        withHeadlessComposeScene(Constraints.fixed(600, 900), content = {
            MaterialTheme { panel(editor, parser, x.value) }
        }) { scene, render ->
            assertEquals("\$00", scene.numberText("BTS"))
            scene.described("BTS DEC").click(); render()
            assertEquals("0", scene.numberText("BTS"))
            scene.described("BTS BIN").click(); render()
            assertEquals("%0", scene.numberText("BTS"))
            assertFalse(editor.dirty)
            assertTrue(editor.undoStack.isEmpty())

            for (invalid in listOf("0x", "\$100", "-1")) {
                scene.setNumber("BTS", invalid); render()
                assertEquals(invalid, scene.numberText("BTS"))
                assertEquals(0, editor.readBts(0, 0))
                assertFalse(editor.dirty)
                assertTrue(editor.undoStack.isEmpty())
            }
            x.value = 1; render()
            assertEquals("\$00", scene.numberText("BTS"), "Another tile with the same BTS must not inherit the invalid draft")
            scene.setNumber("BTS", "0b10100101"); render()
            assertEquals(165, editor.readBts(1, 0))
            assertEquals(0, editor.readBts(0, 0))
            assertEquals(1, editor.undoStack.size)
            scene.described("BTS DEC").click(); render()
            assertEquals("165", scene.numberText("BTS"))
            assertEquals(1, editor.undoStack.size)
            editor.undo()
            assertEquals(0, editor.readBts(1, 0))
        }
    }

    @Test
    fun `mixed room slopes start without a chosen shape and apply the first tiles slope in one edit`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply {
            setTileProperties(0, 0, 1, 0x12)
            setTileProperties(1, 0, 1, 0xD4)
            mapSelStart = 0 to 0
            mapSelEnd = 1 to 0
        }
        val history = editor.undoStack.size
        withHeadlessComposeScene(Constraints(maxWidth = 340, maxHeight = 900), content = {
            MaterialTheme {
                TilePropertiesPanel(0, 0, 0, 1, 0x12, initialBtsMixed = true, selectionEndX = 1,
                    selectionTileCount = 2, editorState = editor, romParser = parser, rooms = emptyList(),
                    roomHeader = null, roomId = editor.currentRoomId, emulatorConnected = false,
                    onMoveSamusHere = null, onDismiss = {})
            }
        }) { scene, render ->
            assertFalse(scene.button("0x12").config[SemanticsProperties.Selected])
            assertTrue(scene.button("X-Flip").config.contains(SemanticsProperties.Disabled))
            assertEquals(history, editor.undoStack.size)
            scene.button("0x12").click()
            render()
            assertTrue(scene.button("0x12").config[SemanticsProperties.Selected])
            assertEquals(listOf(0x12, 0x12), listOf(editor.readBts(0, 0), editor.readBts(1, 0)))
            assertEquals(history + 1, editor.undoStack.size)
            assertTrue(editor.undo())
            assertEquals(listOf(0x12, 0xD4), listOf(editor.readBts(0, 0), editor.readBts(1, 0)))
        }
    }

    @Test
    fun `mixed BTS stays mixed across base changes and accepts the first tiles value for the whole selection`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply {
            setTileProperties(1, 0, 0, 1)
            mapSelStart = 0 to 0
            mapSelEnd = 1 to 0
        }
        val history = editor.undoStack.toList()
        withHeadlessComposeScene(Constraints.fixed(600, 900), content = {
            MaterialTheme { panel(editor, parser, mixed = true) }
        }) { scene, render ->
            for (base in listOf("DEC", "BIN", "HEX")) {
                scene.described("BTS $base").click(); render()
                assertEquals("", scene.numberText("BTS"))
                assertTrue(scene.nodes().any { it.hasText("Mixed") })
                assertEquals(history, editor.undoStack)
                assertEquals(1, editor.readBts(1, 0))
            }
            scene.setNumber("BTS", "\$00"); render()
            assertEquals(listOf(0, 0), listOf(editor.readBts(0, 0), editor.readBts(1, 0)))
            assertEquals(history.size + 1, editor.undoStack.size)
            editor.undo()
            assertEquals(listOf(0, 1), listOf(editor.readBts(0, 0), editor.readBts(1, 0)))
        }
    }

    @Test
    fun `save spawn keeps signed local drafts and commits once only when all fields are valid`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply {
            setRoomIdForTest(0x93D5)
            addPlm(0xB76F, 5, 11, 0x8000)
        }
        val station = editor.workingPlms.single { it.id == 0xB76F }
        val slot = station.param and 255
        val before = assertNotNull(editor.effectiveSaveStationSpawn(0, slot, parser))
        val history = editor.undoStack.toList()
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, 5, 11) }
        }) { scene, render ->
            scene.setNumber("Samus X", "-64"); render()
            scene.described("Samus X HEX").click(); render()
            assertEquals("-\$0040", scene.numberText("Samus X"))
            scene.setNumber("Scroll X", "\$100"); render()
            scene.setNumber("Scroll Y", "65536"); render()
            assertTrue(scene.button("Apply Spawn").config.contains(SemanticsProperties.Disabled))
            assertEquals(before, editor.effectiveSaveStationSpawn(0, slot, parser))
            assertEquals(history, editor.undoStack)
            scene.setNumber("Scroll Y", "0"); render()
            assertFalse(scene.button("Apply Spawn").config.contains(SemanticsProperties.Disabled))
            scene.button("Apply Spawn").click(); render()
            val after = assertNotNull(editor.effectiveSaveStationSpawn(0, slot, parser))
            assertEquals(-64, after.samusXSigned)
            assertEquals(256, after.scrollX)
            assertEquals(0, after.scrollY)
            assertEquals(history.size + 1, editor.undoStack.size)
        }
    }

    @Test
    fun `enemy numbers remain local until Save and invalid drafts disable Save without preventing Cancel`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xDCFF, 8, 8) }
        val before = editor.workingEnemies.single()
        val history = editor.undoStack.toList()
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            scene.setNumber("X:", "\$10"); render()
            scene.described("X: BIN").click(); render()
            assertEquals("%10000", scene.numberText("X:"))
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 1", "\$10000"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            assertEquals(before, editor.workingEnemies.single())
            assertEquals(history, editor.undoStack)
            scene.button("Cancel").click(); render()
            assertEquals(before, editor.workingEnemies.single())
            assertEquals(history, editor.undoStack)

            scene.button("✎").click(); render()
            assertEquals("8", scene.numberText("X:"))
            scene.setNumber("X:", "16"); render()
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 1", "%1010"); render()
            scene.button("Save").click(); render()
            assertEquals(16, editor.workingEnemies.single().x)
            assertEquals(10, editor.workingEnemies.single().extra2)
            assertEquals(history.size + 1, editor.undoStack.size)
            editor.undo()
            assertEquals(before, editor.workingEnemies.single())
        }
    }

    @Test
    fun `four graphics slots disable only additional transfers and refresh on removal and undo`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = assertNotNull(parser.readRoomHeader(0x968F))
        val editor = EditorState().apply {
            testMode = true
            loadRoom(room.roomId, parser, room)
            for (id in listOf(0xCEFF, 0xD47F)) addEnemy(id, 80, 80)
        }
        val before = editor.workingEnemies.toList()
        val history = editor.undoStack.size
        val slots = assertNotNull(editor.enemyGraphicsSlots())
        assertEquals(listOf(0xDC3F, 0xDCBF, 0xCEFF, 0xD47F), slots.occupied)
        assertTrue(before.none { it.id == 0xDCBF }, "The room retains Sova graphics without a Sova placement")
        val message = slots.fullMessage(0xD3FF)
        editor.addEnemy(0xD3FF, 48, 64)
        assertEquals(before, editor.workingEnemies)
        assertEquals(history, editor.undoStack.size)
        assertEquals(message, editor.statusMessage)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            suspend fun unavailable(id: Int): Boolean {
                scene.searchEnemies(id.toString(16)); render()
                return scene.button(RomParser.enemyName(id)).config.contains(SemanticsProperties.Disabled)
            }
            assertTrue(unavailable(0xD3FF))
            assertTrue(scene.nodes().any { it.hasText("D3FF · Needs another graphics slot") })
            assertFalse(unavailable(0xD47F))
            assertFalse(unavailable(0xD73F))
            editor.removeEnemy(before.last()); render()
            assertFalse(unavailable(0xD3FF))
            assertTrue(editor.undo()); render()
            assertTrue(unavailable(0xD3FF))
        }
    }

    @Test
    fun `selecting an overflowing placement explains its graphics conflict and removal clears it`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = assertNotNull(parser.readRoomHeader(0xDE23))
        val editor = EditorState().apply {
            testMode = true
            val changes = project.getOrCreateRoom(room.roomId).ensureStateManifest(parser).single().enemyChanges
            for (id in listOf(0xDC3F, 0xD93F, 0xCEFF, 0xD47F)) changes += EnemyChange("add", id, 80, 80)
            changes += EnemyChange("add", 0xD3FF, 8, 8)
            loadRoom(room.roomId, parser, room)
        }
        val x = mutableStateOf(0)
        val message = assertNotNull(editor.enemyGraphicsSlots()).fullMessage(0xD3FF)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser, x.value) } }) { scene, render ->
            assertTrue(scene.nodes().any { it.hasText(message) })
            x.value = 2; render()
            assertFalse(scene.nodes().any { it.hasText(message) })
            x.value = 0; render()
            scene.button("✕").click(); render()
            assertFalse(scene.nodes().any { it.hasText(message) })
            assertTrue(assertNotNull(editor.enemyGraphicsSlots()).overflow.isEmpty())
            assertTrue(editor.undo()); render()
            assertTrue(scene.nodes().any { it.hasText(message) })
        }
    }

    @Test
    fun `enemy menu fits full names and descriptions and previews ordinary enemies and helpers`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        EnemySpriteCache.setRomParser(parser)
        try {
            for (width in listOf(600, 320)) {
                val theme = EditorThemeState().apply { fontSize.value = FontSize.LARGER }
                withHeadlessComposeScene(Constraints.fixed(width, 800), content = {
                    CompositionLocalProvider(LocalEditorTheme provides theme) {
                        MaterialTheme(typography = FontSize.LARGER.materialTypography()) { panel(editor, parser) }
                    }
                }) { scene, render ->
                    scene.button("+ Add Enemy & Objects").click(); render()
                    suspend fun search(value: String) {
                        scene.searchEnemies(value)
                        render()
                    }
                    fun fits(text: String) {
                        val node = scene.nodes().single { it.hasText(text) }
                        val layout = mutableListOf<TextLayoutResult>()
                        assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layout))
                        assertFalse(layout.single().hasVisualOverflow, text)
                        assertTrue(node.boundsInRoot.height >= layout.single().size.height - 1, text)
                    }
                    search("D57F")
                    val shutter = "Horizontal Shutter"
                    scene.described("$shutter preview")
                    fits(shutter)
                    val actualWidth = scene.button(shutter).boundsInRoot.width
                    assertTrue(actualWidth in minOf(width - 50, 410).toFloat()..width.toFloat(), "Row width at $width was $actualWidth")
                    search("stoke")
                    fits("CEFF · " + enemyPlacementProfile(0xCEFF)!!.description)
                    search("E1BF")
                    scene.described("Ridley Explosion (internal helper) placement marker")
                    search("dragon")
                    scene.described("Dragon preview")
                    scene.button("Dragon").click(); render()
                    assertEquals(0xD4BF, editor.workingEnemies.last().id)
                }
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `adding Stoke on a floor tile aligns its feet and adding in midair opens its placement controls`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { setTileProperties(5, 5, 8, 0) }
        val x = mutableStateOf(5)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, x.value, 5) }
        }) { scene, render ->
            suspend fun addStoke() {
                scene.button("+ Add Enemy & Objects").click(); render()
                scene.searchEnemies("Mini-Crocomire"); render()
                scene.button("Stoke").click(); render()
            }
            val history = editor.undoStack.size
            addStoke()
            assertEquals(newEnemyPlacement(0xCEFF, 88, 72, 256), editor.workingEnemies.single())
            assertEquals(history + 1, editor.undoStack.size)
            x.value = 9; render()
            addStoke()
            scene.button("Place on floor at (88, 72)")
            assertEquals(newEnemyPlacement(0xCEFF, 152, 88, 256), editor.workingEnemies.last())
        }
    }

    @Test
    fun `Stoke checks its full footprint and suggests only clear standing positions within the room`() {
        val editor = fixture()
        editor.setTileProperties(3, 3, 1, 0x12)
        assertFalse(editor.stokeIsGrounded(56, 40), "The native ledge probe ignores slopes")
        assertEquals(null, editor.nearbyStokeFloor(56, 40))
        editor.setTileProperties(4, 3, 8, 0)
        assertTrue(editor.stokeIsGrounded(64, 40), "One solid block under either foot can support Stoke")
        assertTrue(editor.stokeIsGrounded(72, 39))
        assertFalse(editor.stokeIsGrounded(72, 38))
        assertFalse(editor.stokeIsGrounded(72, 41), "The body overlaps the floor")
        assertEquals(IntOffset(72, 40), editor.nearbyStokeFloor(56, 24))
        editor.setTileProperties(4, 2, 8, 0)
        assertEquals(IntOffset(72, 24), editor.nearbyStokeFloor(72, 41))
        assertEquals(null, editor.nearbyStokeFloor(248, 248))
        assertFalse(editor.stokeIsGrounded(2, 40))
        assertEquals(null, editor.nearbyStokeFloor(-1, 24))
    }

    @Test
    fun `Stoke floor repair is a coordinate-only draft with cancel save and undo`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { setTileProperties(0, 2, 8, 0); addEnemy(0xCEFF, 8, 8, initParam = 0x1234) }
        val original = editor.workingEnemies.single()
        val history = editor.undoStack.size
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            for (action in listOf("Cancel", "Save")) {
                scene.button("✎").click(); render()
                scene.button("Place on floor at (8, 24)").click(); render()
                assertFalse(scene.nodes().any { it.hasText("Place on floor at (8, 24)") })
                assertEquals(original, editor.workingEnemies.single())
                assertEquals(history, editor.undoStack.size)
                scene.button(action).click(); render()
            }
            assertEquals(original.copy(y = 24), editor.workingEnemies.single())
            assertEquals(history + 1, editor.undoStack.size)
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Stoke inspector turns a stationary placement into a patrol and preserves its other words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xCEFF, 8, 8, initParam = 0xBEEF, properties = 0x2800) }
        val placed = editor.workingEnemies.single()
        val original = placed.copy(extra1 = 0x10, extra2 = 0x8000)
        editor.updateEnemy(placed, original)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("Right")
            scene.button("Stationary").click(); render()
            scene.button("1 px/frame").click(); render()
            scene.button("Save").click(); render()
            val walking = original.copy(extra3 = 16)
            assertEquals(walking, editor.workingEnemies.single())
            val history = editor.undoStack.size
            for (action in listOf("Cancel", "Save")) {
                scene.button("✎").click(); render()
                scene.button("Right").click(); render()
                scene.button("Left").click(); render()
                scene.button("1 px/frame").click(); render()
                scene.button("0.0625 px/frame").click(); render()
                scene.button("▸ Advanced").click(); render()
                assertEquals("\$0000", scene.numberText("Parameter 1"))
                assertEquals("\$0001", scene.numberText("Parameter 2"))
                assertEquals(walking, editor.workingEnemies.single())
                scene.button(action).click(); render()
            }
            assertEquals(original.copy(extra2 = 0, extra3 = 1), editor.workingEnemies.single())
            assertEquals(history + 1, editor.undoStack.size)
            assertTrue(editor.undo())
            assertEquals(walking, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Stoke debug placement and editor patrol preset decode through the same controls`() {
        val parser = TestRomHelper.requireRomParser()
        // Stoke has a debug population in bank B4, outside the normal bank-A1 room lists.
        val pc = parser.snesToPc(0xB4E9D5)
        val debug = enemyEntryFromFields((0 until 8).map { parser.readUInt16At(pc + 2 * it) })
        assertEquals(0xCEFF, debug.id)
        assertEquals("Starts left · 0.0625 px/frame", enemyMovementSummary(debug, parser))
        val placed = newEnemyPlacement(0xCEFF, debug.x, debug.y, 4096)
        assertEquals(debug.copy(extra3 = 16), placed)
        assertEquals("Starts left · 1 px/frame", enemyMovementSummary(placed, parser))
        assertTrue(matchesEnemyPlacement(placed.id, "Stoke", "Mini-Crocomire"))
    }

    @Test
    fun `Ripper travel controls edit the population draft and undo returns the original words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD47F, 8, 8, initParam = 0xBEEF) }
        val before = editor.workingEnemies.single()
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("Stationary").click(); render()
            scene.button("1 px/frame").click(); render()
            scene.button("Left").click(); render()
            scene.button("Right").click(); render()
            assertEquals(before, editor.workingEnemies.single())
            scene.button("Save").click(); render()
            assertEquals(before.copy(extra2 = 0x10, extra3 = 1), editor.workingEnemies.single())
            editor.undo()
            assertEquals(before, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Geemer surface updates the pose and surface contact without touching the other words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xDC3F, 8, 8, initParam = 0xAB03, properties = 0xA901) }
        val before = editor.workingEnemies.single()
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("Floor").click(); render()
            scene.button("Ceiling").click(); render()
            assertEquals(before, editor.workingEnemies.single())
            scene.button("Save").click(); render()
            assertEquals(before.copy(initParam = 0xAB02, properties = 0xA902), editor.workingEnemies.single())
            editor.undo()
            assertEquals(before, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Gripper patrol presets follow spawn X and respect room edges while custom endpoints stay fixed`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD3FF, 8, 8) }
        val before = editor.workingEnemies.single()
        assertEquals(0 to 56, before.extra2 to before.extra3)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("3 tiles each way").click(); render()
            scene.button("Wall to wall").click(); render()
            scene.button("▸ Advanced").click(); render()
            assertEquals("\$0000", scene.numberText("Parameter 1"))
            assertEquals("\$00FF", scene.numberText("Parameter 2"))
            scene.button("Wall to wall").click(); render()
            scene.button("6 tiles each way").click(); render()
            scene.setNumber("X:", "240"); render()
            assertEquals("\$0090", scene.numberText("Parameter 1"))
            assertEquals("\$00FF", scene.numberText("Parameter 2"))
            scene.button("6 tiles each way").click(); render()
            scene.button("Custom limits").click(); render()
            scene.setNumber("X:", "210"); render()
            assertEquals("144", scene.numberText("Left limit"))
            assertEquals("255", scene.numberText("Right limit"))
            assertEquals(before, editor.workingEnemies.single())
            scene.button("Save").click(); render()
            assertEquals(before.copy(x = 210, extra2 = 144, extra3 = 255), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(before, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Gripper speed preserves the high init byte and custom patrol limits`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD3FF, 8, 8, initParam = 0xAB15) }
        val placed = editor.workingEnemies.single()
        val before = placed.copy(extra1 = 0x2468, extra2 = 2, extra3 = 94)
        editor.updateEnemy(placed, before)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("1.3125 px/frame").click(); render()
            scene.button("2 px/frame").click(); render()
            scene.setNumber("Right limit", "100"); render()
            assertEquals(before, editor.workingEnemies.single())
            scene.button("Save").click(); render()
            assertEquals(before.copy(initParam = 0xAB20, extra3 = 100), editor.workingEnemies.single())
        }
    }

    @Test
    fun `crawler aliases resolve distinct species and exceptional pace values stay species specific`() {
        val parser = TestRomHelper.requireRomParser()
        val family = RomParser.ENEMY_CATALOG.filter { (id, name) -> matchesEnemyPlacement(id, name, "geemer") }.map { it.first }.toSet()
        assertEquals(setOf(0xDC3F, 0xDCFF, 0xDD3F), family)
        fun summary(id: Int) = enemyMovementSummary(newEnemyPlacement(id, 8, 8, 256).copy(extra2 = 255), parser)
        assertEquals("Floor · Custom · \$00FF", summary(0xDC3F))
        assertEquals("Floor · Start after landing", summary(0xDC7F))
        assertEquals(2, newEnemyPlacement(0xDC7F, 8, 8, 256).extra3)
        assertEquals(4, newEnemyPlacement(0xDCBF, 8, 8, 256).extra3)
        assertEquals(RomParser.EnemyEntry(0xF123, 8, 8, 0, 0x2800), newEnemyPlacement(0xF123, 8, 8, 256))
    }

    @Test
    fun `Waver travel changes one bit and Cancel leaves the imported placement intact`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD63F, 8, 8) }
        val original = editor.workingEnemies.single().copy(initParam = 0xBEEF, extra2 = 0x8054, extra3 = 0x2345)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        val history = editor.undoStack.size
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            for (action in listOf("Cancel", "Save")) {
                scene.button("✎").click(); render()
                assertFalse(scene.nodes().any { it.hasText("Flight speed") })
                scene.button("Left").click(); render()
                scene.button("Right").click(); render()
                assertEquals(original, editor.workingEnemies.single())
                scene.button(action).click(); render()
            }
            assertEquals(original.copy(extra2 = 0x8055), editor.workingEnemies.single())
            assertEquals(history + 1, editor.undoStack.size)
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `large hopper surface matches native words and preserves an imported ceiling value on Save`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xDA3F, 8, 8) }
        val original = editor.workingEnemies.single().copy(initParam = 0xBEEF, extra1 = 0x808, extra2 = 0x4321, extra3 = 0xBCDE)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            val history = editor.undoStack.size
            scene.button("✎").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            assertEquals(history, editor.undoStack.size)
            scene.button("✎").click(); render()
            scene.button("Ceiling").click(); render()
            scene.button("Floor").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 0), editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Floor").click(); render()
            scene.button("Ceiling").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 0x8000), editor.workingEnemies.single())
        }
    }

    @Test
    fun `Skultera controls preserve packed neighbors and custom wave words across edits`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD6FF, 8, 8) }
        val original = editor.workingEnemies.single().copy(initParam = 0xABCD, extra1 = 0x2468, extra2 = 0xFE12, extra3 = 0xFC19)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("1.125 px/frame").click(); render()
            scene.button("0.5 px/frame").click(); render()
            scene.button("Save").click(); render()
            val slower = original.copy(extra2 = 0xFE08)
            assertEquals(slower, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Left").click(); render()
            scene.button("Right").click(); render()
            scene.button("Custom · \$FC19").click(); render()
            scene.button("Deep wave").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 8, extra3 = 0x0220), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(slower, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Viola path edits low properties and synchronizes the Advanced words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xDABF, 8, 8) }
        val original = editor.workingEnemies.single().copy(initParam = 0xABCD, properties = 0xA901, extra3 = 0x1234)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("Right wall · down").click(); render()
            scene.button("Ceiling · right").click(); render()
            scene.button("0.75 px/frame").click(); render()
            scene.button("1 px/frame").click(); render()
            scene.button("▸ Advanced").click(); render()
            assertEquals("\$A902", scene.numberText("Properties"))
            assertEquals("\$ABCD", scene.numberText("Init parameter"))
            scene.setNumber("Properties", "\$A903"); render()
            scene.button("Floor · right")
            scene.button("Save").click(); render()
            assertEquals(original.copy(properties = 0xA903, extra2 = 3), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Boyon range edits preserve custom bounces and presets commit in a single edit`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xCEBF, 8, 8) }
        val original = editor.workingEnemies.single().copy(extra2 = 0x0205, extra1 = 0x10)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.setNumber("Trigger range", "48"); render()
            scene.button("Save").click(); render()
            val changedRange = original.copy(extra3 = 48)
            assertEquals(changedRange, editor.workingEnemies.single())
            val history = editor.undoStack.size
            for (action in listOf("Cancel", "Save")) {
                scene.button("✎").click(); render()
                scene.button("Custom · \$0205").click(); render()
                scene.button("High, quick").click(); render()
                scene.button("▸ Advanced").click(); render()
                assertEquals("\$0306", scene.numberText("Parameter 1"))
                assertEquals(changedRange, editor.workingEnemies.single())
                scene.button(action).click(); render()
            }
            assertEquals(changedRange.copy(extra2 = 0x0306), editor.workingEnemies.single())
            assertEquals(history + 1, editor.undoStack.size)
            assertTrue(editor.undo())
            assertEquals(changedRange, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Puyo pause and long hop range accept exact units and preserve imported words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xCFBF, 8, 8) }
        val original = editor.workingEnemies.single().copy(extra2 = 0xFFFF, extra3 = 0x8002, initParam = 0xABC1)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals("0", scene.numberText("Hop pause"))
            scene.button("Custom · \$8002").click(); render()
            scene.button("22 px").click(); render()
            scene.setNumber("Long hop range", "44"); render()
            scene.button("Save").click(); render()
            val changedRange = original.copy(extra3 = 44)
            assertEquals(changedRange, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.setNumber("Hop pause", "32769"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.setNumber("Hop pause", "3840"); render()
            scene.button("▸ Advanced").click(); render()
            assertEquals("\$0F00", scene.numberText("Parameter 1"))
            scene.button("Save").click(); render()
            assertEquals(changedRange.copy(extra2 = 3840), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(changedRange, editor.workingEnemies.single())
        }
    }

    @Test
    fun `walking and wall pirate defaults match native room records for every picker variant`() {
        val parser = TestRomHelper.requireRomParser()
        val rooms = mapOf(0xF353 to 0x96BA, 0xF413 to 0xB3A5, 0xF453 to 0xD2AA, 0xF493 to 0xDEDE,
            0xF653 to 0x975C, 0xF693 to 0x99BD, 0xF6D3 to 0xB139, 0xF713 to 0xB4E5, 0xF753 to 0xD2AA, 0xF793 to 0xDEDE)
        for ((id, room) in rooms) {
            val name = RomParser.enemyName(id)
            assertTrue(matchesEnemyPlacement(id, name, if (id <= 0xF493) "wall pirate" else "walking pirate"))
            val header = assertNotNull(parser.readRoomHeader(room))
            val entries = parser.parseRoomStatesWithData(room).flatMap { parser.parseEnemyPopulation(it.enemySetPtr) }
            assertTrue(entries.any { it.id == id && newEnemyPlacement(id, it.x, it.y, header.width * 256) == it },
                "Missing native default for $name")
        }
    }

    @Test
    fun `walking pirate pencil previews the radius on both sides and preserves unrelated flags`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xF653, 72, 8) }
        val before = editor.workingEnemies.single().copy(extra2 = 0xA480)
        editor.updateEnemy(editor.workingEnemies.single(), before)
        var preview: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, x = 4, onPlacementGuide = { preview = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals(EnemyPatrolPreview(56, 88, 8), preview)
            scene.button("1 tile").click(); render()
            scene.button("2 tiles").click(); render()
            assertEquals(EnemyPatrolPreview(40, 104, 8), preview)
            scene.button("Left").click(); render()
            scene.button("Right").click(); render()
            scene.button("Flinch").click(); render()
            scene.button("Keep moving").click(); render()
            scene.button("Save").click(); render()
            assertEquals(null, preview)
            assertEquals(before.copy(extra2 = 0x2481, extra3 = 32), editor.workingEnemies.single())
        }
    }

    @Test
    fun `pirate controls preserve imported flags and commit a custom wall spacing as one edit`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xF353, 8, 8) }
        val original = editor.workingEnemies.single().copy(initParam = 0x5678, extra1 = 0x44, extra2 = 0xA4B0, extra3 = 0xFFFF)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        var preview: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, onPlacementGuide = { preview = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("Left wall").click(); render()
            scene.button("Right wall").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Left wall").click(); render()
            scene.button("Right wall").click(); render()
            scene.button("Slow").click(); render()
            scene.button("Quick").click(); render()
            scene.button("Custom · \$FFFF").click(); render()
            scene.button("Custom distance").click(); render()
            assertEquals("65535", scene.numberText("Distance"))
            scene.setNumber("Distance", "144"); render()
            assertEquals(EnemyPatrolPreview(-136, 8, 8), preview)
            scene.setNumber("X:", "196"); render()
            assertEquals(EnemyPatrolPreview(48, 192, 8), preview)
            scene.button("Right wall").click(); render()
            scene.button("Left wall").click(); render()
            assertEquals(EnemyPatrolPreview(192, 336, 8), preview)
            scene.button("Save").click(); render()
            assertEquals(null, preview)
            assertEquals(original.copy(x = 196, extra2 = 0x24B0, extra3 = 144), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `new enemy defaults and summaries match vanilla placements`() {
        val parser = TestRomHelper.requireRomParser()
        fun check(roomId: Int, id: Int, x: Int, y: Int, summary: String) {
            val room = assertNotNull(parser.readRoomHeader(roomId))
            val native = parser.parseEnemyPopulation(room.enemySetPtr).single { it.id == id && it.x == x && it.y == y }
            assertEquals(native, newEnemyPlacement(id, x, y, room.width * 256))
            assertEquals(summary, enemyMovementSummary(native, parser))
        }
        check(0x957D, 0xD77F, 0x15, 0x98, "Floor · 0.75 px/frame")
        check(0xA0D2, 0xD7BF, 0x430, 0xB8, "Floor · 0.25 px/frame")
        check(0xAB07, 0xDABF, 0x77, 0x348, "Right wall · down · 0.75 px/frame")
        check(0xD646, 0xCFBF, 0x1C0, 0x2DC, "32-frame pause · Long hops < 22 px")
        check(0xA3AE, 0xCEBF, 0x258, 0xA8, "Low · Trigger < 32 px")
        check(0xADAD, 0xE6FF, 0x1C0, 0xD8, "Right wall · 80-frame pause · 2 px/frame")
        check(0xAF14, 0xE73F, 0x1F0, 0x108, "Right wall · Vertical range < 128 px · 1.5 px/frame")
        check(0x92B3, 0xE7BF, 0x2F8, 0xC8, "Floor · Lunge < 112 px")
        check(0xA0A4, 0xF193, 0x180, 0xB8, "Starts hidden · Respawns")
        check(0x965B, 0xF1D3, 0x88, 0xB8, "Starts hidden · Respawns")
        check(0xA253, 0xF253, 0x18, 0x530, "Flies right · 2 px/frame · Starts hidden · Respawns")
        check(0x9FBA, 0xCFFF, 0xC0, 0xB3, "Floor · 0.1875 px/frame · Starts left · 64 px each way")
        check(0x94FD, 0xD3BF, 0x214, 0x53C, "Very wide · 96 px glide · 16-frame delay")
        check(0xDDF3, 0xD23F, 0xE8, 0x1B8, "Placed launch point")
        check(0x9FE5, 0xE87F, 0x50, 0xB8, "Lunge < 96 px · Stays defeated")
        check(0xAEB4, 0xD1BF, 0x78, 0x58, "Down-right · ≈ 2 px/frame")
        check(0xB6EE, 0xDFBF, 0x150, 0x130, "Roll · Right · 128 × 80 px trigger")
        check(0x98E2, 0xD27F, 0x14B, 0x45, "Swoop < 160 px · Near the camera")
        check(0xA3DD, 0xDB7F, 0x148, 0x3C, "Dive < 48 px · Near the camera")
        check(0xD5EC, 0xDA7F, 0x98, 0xD8, "Launch < 128 px · Near the camera · Respawns")
        check(0x9CB3, 0xD67F, 0x62D, 0x6C, "Dive < 72 px · Near the camera")
        check(0x93FE, 0xD7FF, 0x150, 0xD8, "Starts left · Stay level · 1 px/frame")
        check(0x94FD, 0xD83F, 0x4C0, 0x4F0, "Starts left · Vertical ≈ 3.21 px/frame · No horizontal travel")
        val yard = newEnemyPlacement(0xDBBF, 0x398, 0xB8, 1536)
        assertTrue(parser.parseRoomStatesWithData(0xD8C5).any { yard in parser.parseEnemyPopulation(it.enemySetPtr) })
        assertEquals("Floor · left · 0.5 px/frame", enemyMovementSummary(yard, parser))
        check(0x9969, 0xE7FF, 0x100, 0xA0, "11 hits to break")
        val atomic = newEnemyPlacement(0xE9FF, 0x98, 0x4D, 1536)
        assertTrue(parser.parseRoomStatesWithData(0xCC6F).any { atomic in parser.parseEnemyPopulation(it.enemySetPtr) })
        assertEquals("Up-right spin · 0.5 px/frame", enemyMovementSummary(atomic, parser))
        for ((roomId, entry, summary) in listOf(
            Triple(0xD72A, newEnemyPlacement(0xD8FF, 0x80, 0x78, 1024), "Chases Samus · Near the camera"),
            Triple(0xDAE1, newEnemyPlacement(0xDD7F, 0x10C, 0x6A, 1536), "Chases Samus · Freeze at 5 ice damage · Near the camera"),
            Triple(0xCC6F, newEnemyPlacement(0xE8FF, 0x4D, 0xB0, 1280), "Area power · Inactive · Neutral"),
            Triple(0xCC6F, newEnemyPlacement(0xE93F, 0x370, 0xC0, 1280), "Deactivated · Neutral"),
        )) {
            assertTrue(parser.parseRoomStatesWithData(roomId).any { entry in parser.parseEnemyPopulation(it.enemySetPtr) },
                "Native placement for ${entry.id.toString(16)}")
            assertEquals(summary, enemyMovementSummary(entry, parser))
        }

        val room = assertNotNull(parser.readRoomHeader(0xA1AD))
        val boulder = parser.parseEnemyPopulation(room.enemySetPtr).single { it.x == 0x158 && it.id == 0xDFBF }
        assertEquals("Drop and shatter · 160 px drop · Left · 80 × 128 px trigger", enemyMovementSummary(boulder, parser))
        assertEquals(EnemyTriggerArea(IntRect(264, 32, 344, 160), EnemyTravelArrow(IntOffset(344, 32), IntOffset(344, 192))),
            boulderGuide(boulder))
    }

    @Test
    fun `Boulder pencil previews its trigger and bounce while preserving unrelated bytes`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xDFBF, 104, 120) }
        val placed = editor.workingEnemies.single()
        assertEquals(EnemyTriggerArea(IntRect(104, 119, 232, 199)), boulderGuide(placed))
        val original = placed.copy(initParam = 0xAB50, extra1 = 0x80, extra2 = 0x7E05)
        editor.updateEnemy(placed, original)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("Roll").click(); render()
            scene.button("Drop and roll").click(); render()
            assertEquals("120", scene.numberText("Drop height"))
            scene.setNumber("Drop height", "48"); render()
            scene.setNumber("Trigger width", "32"); render()
            scene.setNumber("Trigger height", "24"); render()
            scene.button("Drop and roll").click(); render()
            scene.button("Roll").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(72, 119, 104, 143)), guide)
            scene.button("Roll").click(); render()
            scene.button("Drop and roll").click(); render()
            assertEquals("48", scene.numberText("Drop height"))
            val arrow = EnemyTravelArrow(IntOffset(104, 72), IntOffset(104, 120))
            assertEquals(EnemyTriggerArea(IntRect(72, 72, 104, 96), arrow), guide)
            scene.button("Save").click(); render()
            val falling = original.copy(initParam = 0xAB18, extra3 = 0x3020)
            assertEquals(falling, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Drop and roll").click(); render()
            scene.button("Drop and shatter").click(); render()
            scene.setNumber("Bounce Y", "124"); render()
            scene.setNumber("Trigger width", "0"); render()
            val moved = EnemyTravelArrow(IntOffset(104, 76), IntOffset(104, 124))
            assertEquals(EnemyTriggerArea(IntRect(104, 76, 104, 100), moved), guide)
            scene.button("Cancel").click(); render()
            assertEquals(null, guide)
            assertEquals(falling, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Drop and roll").click(); render()
            scene.button("Drop and shatter").click(); render()
            scene.button("Save").click(); render()
            assertEquals(falling.copy(extra2 = 0x0205), editor.workingEnemies.single())
            assertTrue(editor.undo()); assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Reo and Skree picker aliases open guided attacks and camera edits change only the activity flag`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        for ((id, alias, range) in listOf(Triple(0xD27F, "Rio", 160), Triple(0xDB7F, "Skree (Norfair)", 48),
            Triple(0xD67F, "metal skree", 72))) {
            val editor = fixture()
            var guide: EnemyPlacementGuide? = null
            withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
                MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
            }) { scene, render ->
                scene.button("+ Add Enemy & Objects").click(); render()
                scene.searchEnemies(alias); render()
                scene.button(RomParser.enemyName(id)).click(); render()
                val placed = editor.workingEnemies.single()
                assertEquals(id, placed.id)
                val original = placed.copy(properties = 0x6080, initParam = 0x1234, extra1 = 0x80, extra2 = 42, extra3 = 7)
                editor.updateEnemy(placed, original); render()
                scene.button("✎").click(); render()
                assertEquals(EnemyTriggerArea(IntRect(105 - range, 0, 104 + range, 256)), guide)
                scene.setNumber("X:", "108"); render()
                assertEquals(EnemyTriggerArea(IntRect(109 - range, 0, 108 + range, 256)), guide)
                scene.button("Near the camera").click(); render()
                scene.button("Even off-screen").click(); render()
                scene.button("Save").click(); render()
                assertEquals(original.copy(x = 108, properties = 0x6880), editor.workingEnemies.single())
                assertEquals(null, guide)
                assertTrue(editor.undo())
                assertEquals(original, editor.workingEnemies.single())
            }
        }
    }

    @Test
    fun `flight trigger guides read the active ROM and omit disabled or unrecognized checks`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        for ((id, address) in listOf(0xD27F to 0xA2BBED, 0xDB7F to 0xA3C6E5, 0xDA7F to 0xA3B485,
            0xD2FF to 0xA2C2EF, 0xD67F to 0xA38997)) {
            val entry = newEnemyPlacement(id, 80, 112, 512)
            val profile = assertNotNull(enemyPlacementProfile(id))
            val pc = parser.snesToPc(address)
            bytes[pc + 1] = 24
            assertEquals(EnemyTriggerArea(IntRect(57, 0, 104, 768)), profile.placementGuide(entry, parser, 768))
            bytes[pc + 1] = 0
            assertEquals(null, profile.placementGuide(entry, parser, 768))
            bytes[pc + 1] = 24
            bytes[pc + 3] = 0x60
            assertEquals(null, profile.placementGuide(entry, parser, 768))
        }
    }

    @Test
    fun `Fireflea picker edits circle and vertical paths independently while preserving imported bits`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        val y = mutableStateOf(7)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 6, y.value, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("firefly"); render()
            scene.button("Fireflea").click(); render()
            val placed = editor.workingEnemies.single()
            val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0x9C5E)).enemySetPtr).first()
            assertEquals(native.copy(x = 104, y = 120), placed)
            val original = placed.copy(initParam = 0x1234, properties = 0x6080, extra1 = 0x80, extra2 = 0x456A, extra3 = 0x0310)
            editor.updateEnemy(placed, original); render()
            scene.button("✎").click(); render()
            assertTrue(guide is EnemyPathPreview)
            scene.button("Circle").click(); render()
            scene.button("Up and down").click(); render()
            scene.button("Up").click(); render()
            scene.button("Down").click(); render()
            scene.button("1 px/frame").click(); render()
            scene.button("0.5 px/frame").click(); render()
            scene.button("32 px").click(); render()
            scene.button("48 px").click(); render()
            scene.setNumber("Center Y", "144"); render()
            assertEquals(listOf(IntOffset(104, 96), IntOffset(104, 192)), (guide as EnemyPathPreview).points)
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            assertNull(guide)
            scene.button("✎").click(); render()
            scene.button("Circle").click(); render()
            scene.button("Up and down").click(); render()
            scene.button("Up").click(); render()
            scene.button("Down").click(); render()
            scene.button("1 px/frame").click(); render()
            scene.button("0.5 px/frame").click(); render()
            scene.button("32 px").click(); render()
            scene.button("48 px").click(); render()
            scene.setNumber("Center Y", "144"); render()
            scene.button("Save").click(); render()
            val vertical = original.copy(y = 144, extra2 = 0x4569, extra3 = 0x0508)
            assertEquals(vertical, editor.workingEnemies.single())
            y.value = 9; render()
            scene.button("✎").click(); render()
            scene.button("Up and down").click(); render()
            scene.button("Circle").click(); render()
            scene.button("Counterclockwise").click(); render()
            scene.button("Clockwise").click(); render()
            scene.button("512 frames/orbit").click(); render()
            scene.button("128 frames/orbit").click(); render()
            scene.button(customPlacementValue(0x45)).click(); render()
            scene.button("Top").click(); render()
            scene.setNumber("Center X", "108"); render()
            assertEquals(IntOffset(108, 97), (guide as EnemyPathPreview).points.first())
            scene.button("Save").click(); render()
            val circular = vertical.copy(x = 108, extra2 = 0x406A, extra3 = 0x0520)
            assertEquals(circular, editor.workingEnemies.single())
            assertTrue(editor.undo()); assertEquals(vertical, editor.workingEnemies.single())
            assertTrue(editor.undo()); assertEquals(original, editor.workingEnemies.single())
            assertTrue(editor.redo()); assertTrue(editor.redo()); render()
            val custom = circular.copy(extra3 = 0xFEFD)
            editor.updateEnemy(editor.workingEnemies.single(), custom); render()
            scene.button("✎").click(); render()
            assertNull(guide)
            scene.setNumber("Center X", "112"); render()
            scene.button("Save").click(); render()
            assertEquals(custom.copy(x = 112), editor.workingEnemies.single())
        }
    }

    @Test
    fun `Fireflea pencils open from the center or the visible starting sprite and follow phase changes`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = assertNotNull(parser.readRoomHeader(0x95FF))
        val editor = EditorState().apply { testMode = true; loadRoom(room.roomId, parser, room); addEnemy(0xD6BF, 104, 120) }
        withHeadlessComposeScene(Constraints.fixed(640, 1200), content = {
            MaterialTheme { panel(editor, parser, 7, 7) } // The sprite is on this tile, 23 px right of the center.
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals("104", scene.numberText("Center X"))
            scene.button("Cancel").click(); render()
        }
        for (phase in FirefleaFlight.startingPoints.keys) {
            val old = editor.workingEnemies.single()
            val entry = old.copy(extra2 = (phase shl 8) or 2, extra3 = 0x0710)
            editor.updateEnemy(old, entry)
            val offset = assertNotNull(FirefleaFlight.offset(entry, parser))
            assertEquals(entry, editor.enemyPlacementsNear(entry.x, entry.y).single().enemy)
            assertEquals(entry, editor.enemyPlacementsNear(entry.x + offset.x, entry.y + offset.y).single().enemy)
        }
    }

    @Test
    fun `Koma face block controls show the permitted activation side and preserve custom words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("face block"); render()
            scene.button("Koma").click(); render()
            val placed = editor.workingEnemies.single()
            assertTrue(parser.parseRoomStatesWithData(0x9E9F).any { state ->
                parser.parseEnemyPopulation(state.enemySetPtr).any { it.copy(x = 104, y = 120) == placed }
            })
            val original = placed.copy(initParam = 0x1234, properties = 0xA880, extra1 = 0x80, extra3 = 0xBEEF)
            editor.updateEnemy(placed, original); render()
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(104, 57, 168, 184)), guide)
            scene.button("Right").click(); render()
            scene.button("Left").click(); render()
            scene.setNumber("Trigger range", "96"); render()
            assertEquals(EnemyTriggerArea(IntRect(9, 25, 104, 216)), guide)
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Right").click(); render()
            scene.button("Left").click(); render()
            scene.described("Trigger range HEX").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            scene.setNumber("Trigger range", "0"); render()
            assertNull(guide)
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 0, extra3 = 0xBEEE), editor.workingEnemies.single())
            assertTrue(editor.undo()); assertEquals(original, editor.workingEnemies.single()); render()
            val custom = original.copy(extra2 = 0xFFFF)
            editor.updateEnemy(editor.workingEnemies.single(), custom); render()
            scene.button("✎").click(); render()
            assertNull(guide)
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            assertEquals(custom.copy(x = 108), editor.workingEnemies.single())
        }
    }

    @Test
    fun `Fireflea paths and pace read active ROM tables and face block bounds keep native asymmetry`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        val entry = newEnemyPlacement(0xD6BF, 104, 120, 256)
        assertEquals("256 frames/orbit", FirefleaFlight.speedLabel(entry, parser, 16))
        assertEquals(IntOffset(23, 0), FirefleaFlight.offset(entry, parser))
        bytes[parser.snesToPc(0xA38D21)] = 40
        assertEquals(IntOffset(39, 0), FirefleaFlight.offset(entry, parser))
        bytes[parser.snesToPc(0xA38187) + 16 * 8] = 2
        bytes[parser.snesToPc(0xA38187) + 16 * 8 + 4] = 0xFE.toByte()
        assertEquals("128 frames/orbit", FirefleaFlight.speedLabel(entry, parser, 16))
        assertEquals("2 px/frame", FirefleaFlight.speedLabel(FirefleaFlight.withMovement(entry, 0), parser, 16))
        assertNull(FirefleaFlight.preview(entry.copy(extra3 = 0x0810), parser))
        assertNull(FirefleaFlight.preview(entry.copy(extra3 = 0x02FF), parser))
        assertNull(FirefleaFlight.preview(entry.copy(extra3 = 0x0200), parser))
        val face = newEnemyPlacement(0xEA7F, 104, 120, 256).copy(extra2 = 1)
        assertNull(FaceBlockTrigger.preview(face)) // Equal X belongs to the other side.
        assertEquals(EnemyTriggerArea(IntRect(104, 120, 105, 121)), FaceBlockTrigger.preview(face.copy(extra3 = 1)))
        assertNull(FaceBlockTrigger.preview(face.copy(extra2 = 0)))
        assertNull(FaceBlockTrigger.preview(face.copy(extra2 = 0x8000)))
    }

    @Test
    fun `Kihunter picker pairs each color and form edits preserve imported words through cancel save and undo`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        for ((id, roomId) in listOf(0xEABF to 0x948C, 0xEBBF to 0xB585, 0xEB3F to 0xCA52)) {
            val editor = fixture()
            val selectedY = mutableStateOf(7)
            var guide: EnemyPlacementGuide? = null
            withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
                MaterialTheme { panel(editor, parser, 6, selectedY.value, onPlacementGuide = { guide = it }) }
            }) { scene, render ->
                scene.button("+ Add Enemy & Objects").click(); render()
                scene.searchEnemies(id.toString(16)); render()
                scene.button(RomParser.enemyName(id)).click(); render()
                val placed = editor.workingEnemies.toList()
                val native = parser.parseRoomStatesWithData(roomId).map { parser.parseEnemyPopulation(it.enemySetPtr) }
                    .first { population -> population.any { it.id == id && it.extra2 and 0x8000 == 0 } }
                val nativeIndex = native.indexOfFirst { it.id == id && it.extra2 and 0x8000 == 0 }
                assertEquals(native.subList(nativeIndex, nativeIndex + 2).map { it.copy(x = 104, y = 120) }, placed)
                assertEquals(1, scene.nodes().count { it.hasText("✎") })
                val imported = placed.first().copy(initParam = 0x1234, extra1 = 0x80, extra2 = 0x3456, extra3 = 0x789A)
                editor.updateEnemy(placed.first(), imported); render()
                scene.button("✎").click(); render()
                assertEquals(EnemyTriggerArea(IntRect(9, 152, 200, 256)), guide)
                scene.button("Winged").click(); render()
                scene.button("Wingless").click(); render()
                assertEquals(null, guide)
                scene.setNumber("Y:", "144"); render()
                scene.button("Cancel").click(); render()
                assertEquals(listOf(imported, placed.last()), editor.workingEnemies)
                scene.button("✎").click(); render()
                scene.button("Winged").click(); render()
                scene.button("Wingless").click(); render()
                scene.setNumber("Y:", "144"); render()
                scene.button("Save").click(); render()
                val changed = listOf(imported.copy(y = 144, extra2 = 0xB456), placed.last().copy(y = 144))
                assertEquals(changed, editor.workingEnemies)
                selectedY.value = 9; render()
                // Equivalent imported wingless encodings remain byte-for-byte intact on an unrelated edit.
                scene.button("✎").click(); render()
                scene.button("Wingless").click(); render()
                scene.button("Wingless").click(); render()
                scene.setNumber("X:", "108"); render()
                scene.button("Save").click(); render()
                assertEquals(changed.map { it.copy(x = 108) }, editor.workingEnemies)
                scene.button("✕").click(); render()
                assertTrue(editor.workingEnemies.isEmpty())
                for (expected in listOf(changed.map { it.copy(x = 108) }, changed, listOf(imported, placed.last()))) {
                    assertTrue(editor.undo()); assertEquals(expected, editor.workingEnemies)
                }
                assertTrue(editor.redo()); assertEquals(changed, editor.workingEnemies)
            }
        }
    }

    @Test
    fun `Kihunter formations reserve both slots and retain custom wings as independent records`() {
        val full = fixture().apply { repeat(31) { addEnemy(0xD47F, 8, 8) } }
        val original = full.workingEnemies.toList()
        full.addEnemy(0xEABF, 104, 120)
        assertEquals(original, full.workingEnemies)
        for (id in KihunterPlacement.bodies) {
            val editor = fixture().apply { addEnemy(id, 104, 120) }
            val pair = editor.workingEnemies.toList()
            assertNotNull(enemyPlacementRows(pair).single().formation)
            for (custom in listOf(pair.last().copy(id = id), pair.last().copy(extra2 = 31),
                pair.last().copy(extra1 = 4), pair.last().copy(x = 105), pair.last().copy(properties = 0x2400))) {
                val rows = enemyPlacementRows(listOf(pair.first(), custom)).toList()
                assertEquals(2, rows.size)
                assertTrue(rows.all { it.formation == null })
                assertTrue(rows.first().individualKihunterPart)
                editor.updateEnemy(editor.workingEnemies.last(), custom)
                editor.editEnemyPlacement(editor.enemyPlacementsNear(104, 120).first(), pair.first().copy(y = 128))
                assertEquals(listOf(pair.first().copy(y = 128), custom), editor.workingEnemies)
                assertTrue(editor.undo()); assertTrue(editor.undo())
                assertEquals(pair, editor.workingEnemies)
            }
        }
    }

    @Test
    fun `Kihunter swoop guides read native horizontal and vertical thresholds and hide for wingless forms`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        val entry = newEnemyPlacement(0xEABF, 128, 80, 512)
        assertEquals(EnemyTriggerArea(IntRect(33, 112, 224, 512)), KihunterPlacement.swoopArea(entry, parser, 512))
        assertNull(KihunterPlacement.swoopArea(entry.copy(extra2 = 0xFFFF), parser, 512))
        assertNull(KihunterPlacement.swoopArea(entry, parser, 112))
        bytes[parser.snesToPc(0xA8F180)] = 64
        bytes[parser.snesToPc(0xA8F2FD)] = 48
        assertEquals(EnemyTriggerArea(IntRect(65, 128, 192, 512)), KihunterPlacement.swoopArea(entry, parser, 512))
        bytes[parser.snesToPc(0xA8F2FF)] = 0x30
        assertNull(KihunterPlacement.swoopArea(entry, parser, 512))
    }

    @Test
    fun `Yard pencil preserves imported words and edits native paths independently of crawl speed`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xDBBF, 104, 120) }
        val original = editor.workingEnemies.single().copy(initParam = 0xBEEF, properties = 0xA880, extra1 = 0x80,
            extra2 = 5, extra3 = 0xCAFE)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button("1.5 px/frame").click(); render()
            scene.button("0.75 px/frame").click(); render()
            scene.button("Save").click(); render()
            val slower = original.copy(extra2 = 2)
            assertEquals(slower, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button(customPlacementValue(0xBEEF)).click(); render()
            scene.button("Right wall · down").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(slower, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button(customPlacementValue(0xBEEF)).click(); render()
            scene.button("Right wall · down").click(); render()
            scene.button("Save").click(); render()
            assertEquals(slower.copy(initParam = 3), editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("0.75 px/frame").click(); render()
            scene.button("Stationary").click(); render()
            scene.button("Save").click(); render()
            assertEquals(slower.copy(initParam = 3, extra2 = 31), editor.workingEnemies.single())
            assertTrue(editor.undo()); assertTrue(editor.undo()); assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Kago hit control handles signed countdowns and preserves equivalent imported values`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xE7FF, 104, 120) }
        val original = editor.workingEnemies.single().copy(initParam = 0x1234, properties = 0xA880, extra1 = 0x80,
            extra2 = 0xFFFF, extra3 = 0xCAFE)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals("1", scene.numberText("Hits to break"))
            scene.setNumber("Hits to break", "1"); render()
            scene.setNumber("Y:", "124"); render()
            scene.button("Save").click(); render()
            val moved = original.copy(y = 124)
            assertEquals(moved, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.setNumber("Hits to break", "3"); render()
            scene.button("Cancel").click(); render()
            assertEquals(moved, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.setNumber("Hits to break", "32769"); render()
            scene.button("Save").click(); render()
            assertEquals(moved.copy(extra2 = 0x8000), editor.workingEnemies.single())
            assertTrue(editor.undo()); assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Hibashi picker reserves its hitbox and edits the flame reach and pause as one placement`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xB236)).enemySetPtr).filter { it.id == 0xE07F }.take(2)
        val full = fixture().apply { repeat(31) { addEnemy(0xD47F, 8, 8) } }
        val before = full.workingEnemies.toList()
        full.addEnemy(0xE07F, 104, 120)
        assertEquals(before, full.workingEnemies)
        val editor = fixture()
        val selectedY = mutableStateOf(7)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, selectedY.value, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("fire pillar"); render()
            scene.button("Hibashi").click(); render()
            val original = native.map { it.copy(x = 104, y = 120) }
            assertEquals(original, editor.workingEnemies)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertEquals("81", scene.numberText("Burst pause"))
            assertEquals(EnemyDamageArea(IntRect(96, 2, 112, 139)), guide)
            scene.setNumber("Burst pause", "33"); render()
            scene.setNumber("Base Y", "176"); render()
            assertEquals(EnemyDamageArea(IntRect(96, 58, 112, 195)), guide)
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies)
            assertEquals(null, guide)
            scene.button("✎").click(); render()
            scene.setNumber("Burst pause", "33"); render()
            scene.setNumber("Base Y", "176"); render()
            scene.button("Save").click(); render()
            val moved = original.mapIndexed { index, enemy -> enemy.copy(y = 176, extra2 = if (index == 0) 32 else 0) }
            assertEquals(moved, editor.workingEnemies)
            selectedY.value = 11; render()
            scene.button("✎").click(); render()
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 2", "1"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            assertEquals(null, guide)
            scene.button("Cancel").click(); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            for (expected in listOf(moved, original, emptyList())) {
                assertTrue(editor.undo()); assertEquals(expected, editor.workingEnemies)
            }
            assertTrue(editor.redo()); assertTrue(editor.redo()); render()
            val custom = editor.workingEnemies.last().copy(extra1 = 0x1234, extra3 = 7)
            editor.updateEnemy(editor.workingEnemies.last(), custom); render()
            assertEquals(2, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            scene.setNumber("Y:", "124"); render()
            scene.button("Save").click(); render()
            assertEquals(listOf(moved.first().copy(y = 124), custom), editor.workingEnemies)
        }
    }

    @Test
    fun `Yard poses and Hibashi damage guides read the active ROM and retain signed countdown bounds`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        assertEquals(listOf(1, 2, 32769, 1, 1), listOf(0, 1, 0x8000, 0x8001, 0xFFFF).map(::enemyCountdownSteps))
        val speed = parser.snesToPc(0xA3CCA4)
        bytes[speed] = 0; bytes[speed + 1] = 3
        assertEquals("3 px/frame", PlacementSpeed.YARD.display(parser, 1, false))
        val record = assertNotNull(YardCrawl.initialPoseRecord(parser, 6))
        bytes[parser.snesToPc(record - 12)] = 0x60
        assertEquals(null, YardCrawl.initialPoseRecord(parser, 6))
        assertEquals(null, YardCrawl.initialPoseRecord(parser, 8))
        val entry = newEnemyPlacement(0xE07F, 128, 200, 256)
        assertEquals(EnemyDamageArea(IntRect(120, 82, 136, 219)), HibashiPillar.damageArea(entry, parser))
        bytes[parser.snesToPc(0xA68DE5)] = 120
        bytes[parser.snesToPc(0xA68DE7)] = 32
        bytes[parser.snesToPc(0xA68E27)] = 12
        assertEquals(EnemyDamageArea(IntRect(116, 72, 140, 227)), HibashiPillar.damageArea(entry, parser))
        assertEquals(null, HibashiPillar.damageArea(entry.copy(extra3 = 1), parser))
        bytes[parser.snesToPc(0xA68E26)] = 0x60
        assertEquals(null, HibashiPillar.damageArea(entry, parser))
    }

    @Test
    fun `Tripper and Suspensor pencils independently edit packed speeds and preserve imported words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        for ((id, alias) in listOf(0xD7FF to "flying turtle", 0xD83F to "kamer2")) {
            val editor = fixture()
            withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
                MaterialTheme { panel(editor, parser, 6, 7) }
            }) { scene, render ->
                scene.button("+ Add Enemy & Objects").click(); render()
                scene.searchEnemies(alias); render()
                scene.button(RomParser.enemyName(id)).click(); render()
                val placed = editor.workingEnemies.single()
                assertEquals(id, placed.id)
                val original = placed.copy(initParam = 0x1234, properties = 0xA880, extra1 = 0x80, extra2 = 0xBEEF, extra3 = 0xFF07)
                editor.updateEnemy(placed, original); render()
                scene.button("✎").click(); render()
                scene.button("0.4375 px/frame").click(); render()
                scene.button("1 px/frame").click(); render()
                scene.button("Save").click(); render()
                val faster = original.copy(extra3 = 0xFF10)
                assertEquals(faster, editor.workingEnemies.single())
                scene.button("✎").click(); render()
                scene.button(customPlacementValue(0xFF)).click(); render()
                scene.button("≈ 3.21 px/frame").click(); render()
                scene.button(customPlacementValue(0xBEEF)).click(); render()
                scene.button("Right").click(); render()
                scene.setNumber("Resting Y", "128"); render()
                scene.button("Cancel").click(); render()
                assertEquals(faster, editor.workingEnemies.single())
                scene.button("✎").click(); render()
                scene.button(customPlacementValue(0xFF)).click(); render()
                scene.button("≈ 3.21 px/frame").click(); render()
                scene.button(customPlacementValue(0xBEEF)).click(); render()
                scene.button("Right").click(); render()
                scene.setNumber("Resting Y", "128"); render()
                scene.button("Save").click(); render()
                val sinking = faster.copy(y = 128, extra2 = 1, extra3 = 0x2810)
                assertEquals(sinking, editor.workingEnemies.single())
                scene.button("✎").click(); render()
                scene.button("≈ 3.21 px/frame").click(); render()
                scene.button("Stay level").click(); render()
                scene.button("1 px/frame").click(); render()
                scene.button("Stationary").click(); render()
                scene.button("Save").click(); render()
                assertEquals(sinking.copy(extra3 = 0), editor.workingEnemies.single())
                assertTrue(editor.undo()); assertTrue(editor.undo()); assertTrue(editor.undo())
                assertEquals(original, editor.workingEnemies.single())
            }
        }
    }

    @Test
    fun `platform vertical speed choices measure the active gravity table and reject indices beyond it`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        assertEquals("Stay level", RideablePlatform.verticalSpeedLabel(parser, 0))
        assertEquals("≈ 0.004 px/frame", RideablePlatform.verticalSpeedLabel(parser, 1))
        assertEquals("≈ 17.457 px/frame", RideablePlatform.verticalSpeedLabel(parser, 94))
        assertEquals(customPlacementValue(95), RideablePlatform.verticalSpeedLabel(parser, 95))
        val speed = parser.snesToPc(0xA3838F) + 40 * 8
        bytes[speed] = 0; bytes[speed + 1] = 0x80.toByte()
        bytes[speed + 2] = 1; bytes[speed + 3] = 0
        assertEquals("≈ 1.5 px/frame", RideablePlatform.verticalSpeedLabel(parser, 40))
    }

    @Test
    fun `Metroid and Mochtroid pencils preserve imported words while changing off-screen pursuit`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        for ((id, alias) in listOf(0xD8FF to "false metroid", 0xDD7F to "tourian energy drainer")) {
            val editor = fixture()
            withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
                MaterialTheme { panel(editor, parser, 6, 7) }
            }) { scene, render ->
                scene.button("+ Add Enemy & Objects").click(); render()
                scene.searchEnemies(alias); render()
                scene.button(RomParser.enemyName(id)).click(); render()
                val placed = editor.workingEnemies.single()
                assertEquals(id, placed.id)
                val original = placed.copy(initParam = 0x1234, properties = 0x6080, extra1 = 0x80, extra2 = 0xBEEF, extra3 = 0xCAFE)
                editor.updateEnemy(placed, original); render()
                scene.button("✎").click(); render()
                scene.button("Near the camera").click(); render()
                scene.button("Even off-screen").click(); render()
                scene.button("Cancel").click(); render()
                assertEquals(original, editor.workingEnemies.single())
                scene.button("✎").click(); render()
                scene.button("Near the camera").click(); render()
                scene.button("Even off-screen").click(); render()
                scene.button("Save").click(); render()
                assertEquals(original.copy(properties = 0x6880), editor.workingEnemies.single())
                assertTrue(editor.undo())
                assertEquals(original, editor.workingEnemies.single())
                if (id == 0xDD7F) {
                    render()
                    scene.button("✎").click(); render()
                    scene.setNumber("Freeze threshold", "45"); render()
                    scene.button("Save").click(); render()
                    assertEquals(original.copy(extra3 = 45), editor.workingEnemies.single())
                    assertTrue(editor.undo())
                    assertEquals(original, editor.workingEnemies.single())
                }
            }
        }
    }

    @Test
    fun `Work Robot pose edits preserve equivalent native values and all other imported settings`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        for ((id, alias) in listOf(0xE8FF to "powered wrecked", 0xE93F to "Work Robot (broken)")) {
            val editor = fixture()
            withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
                MaterialTheme { panel(editor, parser, 6, 7) }
            }) { scene, render ->
                scene.button("+ Add Enemy & Objects").click(); render()
                scene.searchEnemies(alias); render()
                scene.button(RomParser.enemyName(id)).click(); render()
                val placed = editor.workingEnemies.single()
                assertEquals(id, placed.id)
                val original = placed.copy(initParam = 0x1234, extra1 = 0x80, extra2 = 0xABCD, extra3 = 0xCAFE)
                editor.updateEnemy(placed, original); render()
                scene.button("✎").click(); render()
                scene.button("Neutral").click(); render()
                val menu = walk(scene.roots.last().semanticsOwner.unmergedRootSemanticsNode)
                menu.single { it.config.contains(SemanticsActions.OnClick) && walk(it).any { n -> n.hasText("Neutral") } }.click(); render()
                scene.setNumber("X:", "108"); render()
                scene.button("Save").click(); render()
                val moved = original.copy(x = 108)
                assertEquals(moved, editor.workingEnemies.single(), "Equivalent Neutral code survives an unrelated edit")
                scene.button("✎").click(); render()
                scene.button("Neutral").click(); render()
                scene.button("Lean left").click(); render()
                scene.button("Cancel").click(); render()
                assertEquals(moved, editor.workingEnemies.single())
                scene.button("✎").click(); render()
                scene.button("Neutral").click(); render()
                scene.button("Lean right").click(); render()
                scene.button("Save").click(); render()
                assertEquals(moved.copy(extra2 = 2), editor.workingEnemies.single())
                assertTrue(editor.undo()); assertTrue(editor.undo())
                assertEquals(original, editor.workingEnemies.single())
                val invalid = original.copy(extra2 = 3)
                editor.updateEnemy(original, invalid); render()
                scene.button("✎").click(); render()
                assertTrue(scene.nodes().any { it.hasText("This value reads past the native pose table. Choose Neutral, Lean left or Lean right.") })
                scene.button(customPlacementValue(3)).click(); render()
                scene.button("Neutral").click(); render()
                scene.button("Save").click(); render()
                assertEquals(original.copy(extra2 = 0), editor.workingEnemies.single())
                assertTrue(editor.undo())
                assertEquals(invalid, editor.workingEnemies.single())
            }
        }
        val invalid = newEnemyPlacement(0xE93F, 104, 120, 256).copy(extra2 = 3)
        assertEquals(null, enemyPlacementProfile(invalid.id)!!.initialPoseRecord(invalid, parser))
        assertEquals(customPlacementValue(3), WorkRobotPose.display(3))
    }

    @Test
    fun `Atomic pencil preserves custom spin and speed until each control changes`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xE9FF, 104, 120) }
        val original = editor.workingEnemies.single().copy(initParam = 0x1234, properties = 0x6080,
            extra1 = 0x80, extra2 = 0xAB03, extra3 = 7)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            scene.button(customPlacementValue(0xAB03)).click(); render()
            scene.button("Down-left").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("0.4375 px/frame").click(); render()
            scene.button("1 px/frame").click(); render()
            scene.button("Save").click(); render()
            val faster = original.copy(extra3 = 16)
            assertEquals(faster, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button(customPlacementValue(0xAB03)).click(); render()
            scene.button("Down-left").click(); render()
            scene.button("Save").click(); render()
            assertEquals(faster.copy(extra2 = 2), editor.workingEnemies.single())
            assertTrue(editor.undo()); assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Zoa pencil previews launch range and independently preserves its hidden and respawn flags`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xDA7F, 104, 120) }
        val original = editor.workingEnemies.single().copy(initParam = 0x1234, properties = 0x6180,
            extra1 = 0x80, extra2 = 0xBEEF, extra3 = 7)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(-23, 0, 232, 256)), guide)
            scene.setNumber("X:", "108"); render()
            assertEquals(EnemyTriggerArea(IntRect(-19, 0, 236, 256)), guide)
            scene.button("Respawn").click(); render()
            scene.button("Stay defeated").click(); render()
            scene.button("Save").click(); render()
            val defeated = original.copy(x = 108, properties = 0x2180)
            assertEquals(defeated, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Near the camera").click(); render()
            scene.button("Even off-screen").click(); render()
            scene.button("Save").click(); render()
            assertEquals(defeated.copy(properties = 0x2980), editor.workingEnemies.single())
            assertTrue(editor.undo()); assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
            assertEquals(null, guide)
        }
    }

    @Test
    fun `Geruta picker matches its native pair and moves or removes both slots as one edit`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xA788)).enemySetPtr).take(2)
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("norfair swooping"); render()
            scene.button("Geruta").click(); render()
            val original = native.map { it.copy(x = 104, y = 120) }
            assertEquals(original, editor.workingEnemies)
            assertEquals(1, editor.undoStack.size)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(-87, 0, 296, 256)), guide)
            scene.setNumber("Y:", "112"); render()
            scene.button("Near the camera").click(); render()
            scene.button("Even off-screen").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies)
            scene.button("✎").click(); render()
            scene.setNumber("Y:", "112"); render()
            scene.button("Near the camera").click(); render()
            scene.button("Even off-screen").click(); render()
            scene.button("Save").click(); render()
            val moved = original.map { it.copy(y = 112, properties = it.properties or 0x0800) }
            assertEquals(moved, editor.workingEnemies)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 1", "8000"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            assertEquals(null, guide)
            scene.button("Cancel").click(); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            for (expected in listOf(moved, original, emptyList())) {
                assertTrue(editor.undo()); assertEquals(expected, editor.workingEnemies)
            }
            assertTrue(editor.redo()); assertTrue(editor.redo())
            assertEquals(moved, editor.workingEnemies)
        }
    }

    @Test
    fun `Geruta reserves two slots and preserves custom or interrupted flame records`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { repeat(31) { addEnemy(0xD47F, 8, 8) } }
        val before = editor.workingEnemies.toList()
        editor.addEnemy(0xD2FF, 104, 120)
        assertEquals(before, editor.workingEnemies)
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = { MaterialTheme { panel(editor, parser, 6, 7) } }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("geruta"); render()
            assertTrue(scene.button("Geruta").config.contains(SemanticsProperties.Disabled))
            editor.removeEnemy(editor.workingEnemies.last()); render()
            scene.button("Geruta").click(); render()
            val (body, flames) = editor.workingEnemies.takeLast(2)
            for (records in listOf(listOf(body), listOf(body, before.first(), flames), listOf(body, flames.copy(extra3 = 0xCAFE)))) {
                assertEquals(records, enemyPlacementRows(records).map { it.enemy }.toList())
            }
            val custom = flames.copy(extra2 = 0x8010, extra3 = 0xCAFE)
            editor.updateEnemy(flames, custom); render()
            assertEquals(2, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            scene.setNumber("X:", "108"); render()
            scene.button("Save").click(); render()
            assertEquals(listOf(body.copy(x = 108), custom), editor.workingEnemies.takeLast(2))
        }
    }

    @Test
    fun `Dragon picker matches the native pair and changing fireball height moves both records as one edit`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xAC5A)).enemySetPtr).take(2)
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("lava dragon"); render()
            scene.button("Dragon").click(); render()
            val original = native.map { it.copy(x = 104, y = 120) }
            assertEquals(original, editor.workingEnemies)
            assertEquals(1, editor.undoStack.size)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertEquals("43", scene.numberText("Fireball Y"))
            scene.setNumber("Fireball Y", "51"); render()
            assertEquals("128", scene.numberText("Resting Y"))
            assertEquals(EnemyTravelArrow(IntOffset(104, 128), IntOffset(104, 51)), guide)
            scene.button("▸ Advanced").click(); render()
            scene.setNumber("Parameter 1", "1"); render()
            assertTrue(scene.button("Save").config.contains(SemanticsProperties.Disabled))
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies)
            scene.button("✎").click(); render()
            scene.setNumber("Resting Y", "128"); render()
            assertEquals("51", scene.numberText("Fireball Y"))
            scene.button("Save").click(); render()
            assertEquals(null, guide)
            val moved = original.map { it.copy(y = 128) }
            assertEquals(moved, editor.workingEnemies)
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            for (expected in listOf(moved, original, emptyList())) {
                assertTrue(editor.undo()); assertEquals(expected, editor.workingEnemies)
            }
            assertTrue(editor.redo()); assertTrue(editor.redo())
            assertEquals(moved, editor.workingEnemies)
        }
    }

    @Test
    fun `Dragon reserves both slots and custom or interrupted wing records remain individually editable`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { repeat(31) { addEnemy(0xD47F, 8, 8) } }
        val before = editor.workingEnemies.toList()
        editor.addEnemy(0xD4BF, 104, 120)
        assertEquals(before, editor.workingEnemies)
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = { MaterialTheme { panel(editor, parser, 6, 7) } }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("dragon"); render()
            assertTrue(scene.button("Dragon").config.contains(SemanticsProperties.Disabled))
            assertTrue(scene.nodes().any { it.hasText("D4BF · Needs 2 enemy slots · 1 free") })
            editor.removeEnemy(editor.workingEnemies.last()); render()
            scene.button("Dragon").click(); render()
            val (body, wings) = editor.workingEnemies.takeLast(2)
            for (records in listOf(listOf(body), listOf(body, before.first(), wings), listOf(body, wings.copy(x = 107)))) {
                assertEquals(records, enemyPlacementRows(records).map { it.enemy }.toList())
            }
            val custom = wings.copy(extra2 = 2, extra3 = 0xCAFE)
            editor.updateEnemy(wings, custom); render()
            assertEquals(2, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            scene.setNumber("X:", "107"); render()
            scene.button("Save").click(); render()
            assertEquals(listOf(body.copy(x = 107), custom), editor.workingEnemies.takeLast(2))
        }
    }

    @Test
    fun `Multiviola pencil keeps custom angles and the unused bytes while previewing the new launch`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD1BF, 104, 120) }
        val imported = editor.workingEnemies.single().copy(initParam = 0x1234, extra1 = 0x80, extra2 = 0xAB30, extra3 = 0xCD05)
        editor.updateEnemy(editor.workingEnemies.single(), imported)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals(EnemyTravelArrow(IntOffset(104, 120), IntOffset(88, 156)), guide)
            scene.button("≈ 5 px/frame").click(); render()
            scene.button("≈ 3 px/frame").click(); render()
            scene.button("Save").click(); render()
            val slower = imported.copy(extra3 = 0xCD03)
            assertEquals(slower, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button(MultiviolaFlight.directionLabel(0x30)).click(); render()
            scene.button("Down-right").click(); render()
            assertEquals(EnemyTravelArrow(IntOffset(104, 120), IntOffset(120, 136)), guide)
            scene.button("≈ 3 px/frame").click(); render()
            scene.button("Stationary").click(); render()
            assertEquals(null, guide)
            scene.button("Cancel").click(); render()
            assertEquals(slower, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button(MultiviolaFlight.directionLabel(0x30)).click(); render()
            scene.button("Up-right").click(); render()
            scene.button("Save").click(); render()
            assertEquals(slower.copy(extra2 = 0xABA0), editor.workingEnemies.single())
            assertTrue(editor.undo()); assertTrue(editor.undo())
            assertEquals(imported, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Dragon height and Multiviola flight measure the active ROM and handle native drift`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        bytes[parser.snesToPc(0xA2E65B)] = 32
        bytes[parser.snesToPc(0x86B4F7)] = 20
        assertEquals(53, dragonFireballOffset(parser))
        bytes[parser.snesToPc(0xA2E65A)] = 0x60
        assertEquals(null, dragonFireballOffset(parser))
        val fireball = newEnemyPlacement(0xD1BF, 128, 120, 256)
        val start = IntOffset(128, 120)
        assertEquals(EnemyTravelArrow(start, IntOffset(128, 112)), MultiviolaFlight.preview(fireball.copy(extra2 = 0x80, extra3 = 0), parser))
        val diagonal = parser.snesToPc(0xA0B7EE + 0x20 * 2)
        bytes[diagonal] = 0; bytes[diagonal + 1] = 0x40
        assertEquals(EnemyTravelArrow(start, IntOffset(132, 131)), MultiviolaFlight.preview(fireball, parser))
    }

    @Test
    fun `Bull and Owtch defaults match native populations and their choices follow the loaded ROM`() {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        val bull = newEnemyPlacement(0xE97F, 240, 136, 512)
        assertTrue(parser.parseRoomStatesWithData(0xCD5C).any { bull in parser.parseEnemyPopulation(it.enemySetPtr) })
        assertEquals("≈ 3.63 px/frame · 72 frames to full speed", enemyMovementSummary(bull, parser))
        val owtch = newEnemyPlacement(0xD03F, 0x180, 0x2B8, 512)
        assertTrue(parser.parseRoomStatesWithData(0xD1DD).any { owtch in parser.parseEnemyPopulation(it.enemySetPtr) })
        assertEquals("0.5 px/frame · Starts right · 48 px each way · 64 frames underground", enemyMovementSummary(owtch, parser))

        bytes[parser.snesToPc(0xA8D95D)] = 12
        bytes[parser.snesToPc(0xA8D895) + 3 * 4] = 4
        assertEquals("≈ 3.56 px/frame · 68 frames to full speed", enemyMovementSummary(bull, parser))
        bytes[parser.snesToPc(0xA8D95D)] = 0
        assertTrue(BullCharge.speeds(parser).isEmpty())
        bytes[parser.snesToPc(0xA2A3DD) + 4] = 40
        bytes[parser.snesToPc(0xA2A3ED) + 2] = 80
        assertEquals("0.5 px/frame · Starts right · 40 px each way · 80 frames underground", enemyMovementSummary(owtch, parser))
        assertEquals(EnemyPatrolPreview(344, 424, 696), enemyPlacementProfile(owtch.id)?.placementGuide(owtch, parser, 1024))
    }

    @Test
    fun `Bull picker finds its old name and preserves equivalent or custom charge settings when editing`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("Zeb Spawner (pipe)"); render()
            scene.button("Bull").click(); render()
            val placed = editor.workingEnemies.single()
            assertEquals(3 to 3, placed.extra2 to placed.extra3)
            val original = placed.copy(extra1 = 0x20, extra2 = 0xBEEF, extra3 = 7)
            editor.updateEnemy(placed, original); render()
            scene.button("✎").click(); render()
            scene.button("≈ 5.58 px/frame").click(); render()
            val menu = walk(scene.roots.last().semanticsOwner.unmergedRootSemanticsNode)
            menu.single { it.config.contains(SemanticsActions.OnClick) && walk(it).any { n -> n.hasText("≈ 5.58 px/frame") } }.click(); render()
            scene.button(customPlacementValue(0xBEEF)).click(); render()
            scene.button("45 frames to full speed").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 0), editor.workingEnemies.single())
            assertTrue(editor.undo()); render()
            scene.button("✎").click(); render()
            scene.button("≈ 5.58 px/frame").click(); render()
            scene.button("≈ 2.09 px/frame").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("≈ 5.58 px/frame").click(); render()
            scene.button("≈ 2.09 px/frame").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra3 = 0), editor.workingEnemies.single())
        }
    }

    @Test
    fun `Owtch guide follows packed patrol edits and stationary placements keep their burrow time`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD03F, 104, 120) }
        val original = editor.workingEnemies.single().copy(initParam = 0x5678, extra1 = 0x80, extra2 = 0xB703, extra3 = 0xFE08)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals(null, guide)
            scene.button(customPlacementValue(0xFE)).click(); render()
            scene.button("32 px").click(); render()
            assertEquals(null, guide, "Imported starting state is still unknown")
            scene.button(customPlacementValue(3)).click(); render()
            scene.button("Right").click(); render()
            assertEquals(EnemyPatrolPreview(72, 136, 120), guide)
            scene.setNumber("X:", "105"); render()
            assertEquals(EnemyPatrolPreview(73, 137, 120), guide)
            scene.button("Save").click(); render()
            val moving = original.copy(x = 105, extra2 = 0xB701, extra3 = 0x0108)
            assertEquals(moving, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("0.5 px/frame").click(); render()
            scene.button("Stationary").click(); render()
            assertEquals(null, guide)
            assertFalse(scene.nodes().any { it.hasText("Patrol radius") })
            scene.button(customPlacementValue(0xB7)).click(); render()
            scene.button("96 frames").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(moving, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button(customPlacementValue(0xB7)).click(); render()
            scene.button("96 frames").click(); render()
            scene.button("0.5 px/frame").click(); render()
            scene.button("Stationary").click(); render()
            scene.button("Save").click(); render()
            assertEquals(moving.copy(extra2 = 0x0201, extra3 = 0x0100), editor.workingEnemies.single())
            assertTrue(editor.undo()); assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Rinka marker follows the draft and the ordinary room picker creates a fixed launcher`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("ring emitter"); render()
            scene.button("Rinka").click(); render()
            val original = editor.workingEnemies.single()
            scene.button("✎").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Mother Brain arena") })
            scene.setNumber("X:", "112"); render()
            assertEquals(RinkaLaunchSites(IntOffset(112, 120), emptyList()), guide)
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            assertEquals(null, guide)
        }
    }

    @Test
    fun `Rinka vent selection edits coordinates together and preserves equivalent boss mode words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply {
            initTestLevel(64, 16)
            addEnemy(0xEC7F, 129, 111)
            addEnemy(0xD23F, 823, 166)
        }
        val original = editor.workingEnemies.last().copy(extra2 = 2, extra3 = 0xCAFE, extra1 = 0x24)
        editor.updateEnemy(editor.workingEnemies.last(), original)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, original.x / 16, original.y / 16, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            val sites = guide as RinkaLaunchSites
            assertEquals(11, sites.vents.size)
            assertEquals(IntOffset(823, 166), sites.preferred)
            scene.button("Mother Brain arena").click(); render()
            scene.button("Placed position").click(); render()
            assertTrue((guide as RinkaLaunchSites).vents.isEmpty())
            scene.button("Placed position").click(); render()
            scene.button("Mother Brain arena").click(); render()
            scene.button("Vent 4 · (823, 166)").click(); render()
            scene.button("Vent 1 · (999, 38)").click(); render()
            assertEquals(sites.copy(preferred = IntOffset(999, 38)), guide)
            scene.button("Save").click(); render()
            assertEquals(original.copy(x = 999, y = 38), editor.workingEnemies.last())
            assertEquals(null, guide)
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.last())
        }
    }

    @Test
    fun `Beetom lunge guide reads the ROM and defeat edits only the respawn bit`() = runBlocking<Unit> {
        val bytes = TestRomHelper.requireRomParser().copyRomData()
        val parser = RomParser(bytes)
        val range = parser.snesToPc(0xA8B818)
        bytes[range] = 48
        val editor = fixture().apply { addEnemy(0xE87F, 104, 120) }
        val original = editor.workingEnemies.single().copy(initParam = 0x1234, properties = 0x2080,
            extra1 = 0x80, extra2 = 0xBEEF, extra3 = 7)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(57, 0, 152, 256)), guide)
            scene.setNumber("X:", "105"); render()
            assertEquals(EnemyTriggerArea(IntRect(58, 0, 153, 256)), guide)
            scene.button("Stay defeated").click(); render()
            scene.button("Respawn").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original.copy(x = 105, properties = 0x6080), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
            assertEquals(null, guide)
        }
        bytes[range] = 0
        val profile = assertNotNull(enemyPlacementProfile(original.id))
        assertEquals(null, profile.placementGuide(original, RomParser(bytes), 256))
        bytes[range - 1] = 0x60
        assertEquals(null, HorizontalAttackTrigger.LUNGE.range(RomParser(bytes)))
    }

    @Test
    fun `Sbug and spark defaults reproduce Parlor and Attic placements`() {
        val parser = TestRomHelper.requireRomParser()
        fun check(room: Int, id: Int, x: Int, y: Int, summary: String): RomParser.EnemyEntry {
            val placed = newEnemyPlacement(id, x, y, 2048)
            assertTrue(parser.parseRoomStatesWithData(room).any { placed in parser.parseEnemyPopulation(it.enemySetPtr) })
            assertEquals(summary, enemyMovementSummary(placed, parser))
            return placed
        }
        val roach = check(0x92FD, 0xD87F, 0x11B, 0xBC, "Straight · Down-left · Medium · Trigger < 80 px")
        assertEquals(roach.copy(id = 0xD8BF), newEnemyPlacement(0xD8BF, roach.x, roach.y, 2048))
        check(0xCA52, 0xEA3F, 0x290, 0xB8, "Intermittent · 32 on / 40 off (frames)")
    }

    @Test
    fun `Sbug edits keep imported angles and update the trigger guide as one draft`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xD8BF, 104, 120) }
        val original = editor.workingEnemies.single().copy(initParam = 0x1234, extra1 = 0x402,
            extra2 = 0xAA07, extra3 = 0x7050)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals(null, guide)
            scene.button(customPlacementValue(0x70)).click(); render()
            scene.button("Zigzag").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(25, 41, 184, 200)), guide)
            scene.setNumber("Trigger range", "0"); render()
            assertEquals(null, guide)
            scene.setNumber("Trigger range", "32"); render()
            assertEquals(EnemyTriggerArea(IntRect(73, 89, 136, 152)), guide)
            scene.button("Save").click(); render()
            val changed = original.copy(extra3 = 0x0120)
            assertEquals(changed, editor.workingEnemies.single())
            assertEquals(null, guide)
            scene.button("✎").click(); render()
            scene.button("Near down-left · \$AA").click(); render()
            scene.button("Up-right").click(); render()
            scene.button(customPlacementValue(7)).click(); render()
            scene.button("Fast").click(); render()
            scene.button("Save").click(); render()
            assertEquals(changed.copy(extra2 = 0x2003), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(changed, editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `spark picker finds the old name and timing edits preserve hidden and imported words`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        withHeadlessComposeScene(Constraints.fixed(640, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("Spa (variant)"); render()
            scene.button("Wrecked Ship spark").click(); render()
            val original = editor.workingEnemies.single().copy(extra2 = 0xC1F3, extra3 = 0x8123)
            editor.updateEnemy(editor.workingEnemies.single(), original); render()
            scene.button("✎").click(); render()
            scene.button(customPlacementValue(3)).click(); render()
            scene.button("Falling sparks").click(); render()
            scene.button("Random · 4–67 frames").click(); render()
            scene.button("Fixed").click(); render()
            scene.setNumber("Drop interval", "24"); render()
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button(customPlacementValue(3)).click(); render()
            scene.button("Steady").click(); render()
            scene.button("Save").click(); render()
            val steady = original.copy(extra2 = 0xC1F0)
            assertEquals(steady, editor.workingEnemies.single())
            editor.updateEnemy(steady, steady.copy(extra3 = 0)); render()
            scene.button("✎").click(); render()
            scene.button("Steady").click(); render()
            scene.button("Intermittent").click(); render()
            assertTrue(scene.nodes().any { it.hasText("Off for 8 frames between bursts.") })
            scene.button("Fixed · 65,536 frames").click(); render()
            scene.button("Fixed").click(); render()
            scene.setNumber("Active time", "48"); render()
            assertTrue(scene.nodes().any { it.hasText("Off for 56 frames between bursts.") })
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 0xC1F1, extra3 = 48), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(steady.copy(extra3 = 0), editor.workingEnemies.single())
        }
    }

    @Test
    fun `Cacatac pencil previews both patrol limits and preserves hidden and imported settings`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xCFFF, 104, 120) }
        val original = editor.workingEnemies.single().copy(initParam = 0x1234, extra1 = 0x80, extra2 = 0xB700)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals(EnemyPatrolPreview(40, 168, 120), guide)
            scene.button("0.1875 px/frame").click(); render()
            scene.button("Stationary").click(); render()
            assertEquals(null, guide)
            assertFalse(scene.nodes().any { it.hasText("Patrol radius") })
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Left").click(); render()
            scene.button("Right").click(); render()
            scene.button("64 px").click(); render()
            scene.button("16 px").click(); render()
            assertEquals(EnemyPatrolPreview(88, 120, 120), guide)
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 0xB701, extra3 = 0x0300), editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Floor").click(); render()
            scene.button("Ceiling").click(); render()
            scene.button("0.1875 px/frame").click(); render()
            scene.button("Stationary").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 1, extra3 = 0), editor.workingEnemies.single())
            assertTrue(editor.undo()); assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Choot height choices stay inside the native speed table and malformed glides have no guide`() {
        val parser = TestRomHelper.requireRomParser()
        val heights = ChootGlide.heightChoices(parser, 2)
        assertEquals((32..256 step 32).toList(), heights.values.toList())
        val entry = newEnemyPlacement(0xD3BF, 100, 300, 256)
        assertEquals(null, ChootGlide.preview(entry.copy(extra2 = 0x0209), parser))
        assertEquals(null, ChootGlide.preview(entry.copy(extra2 = 0x0200), parser))
        val bytes = parser.copyRomData()
        val pointer = parser.snesToPc(0xA2DF62)
        bytes[pointer] = 0xFC.toByte()
        bytes[pointer + 1] = 0xFF.toByte()
        bytes.fill(0, parser.snesToPc(0xA2FFFC), parser.snesToPc(0xA2FFFF) + 1)
        assertEquals(null, ChootGlide.preview(entry, RomParser(bytes)), "A missing terminator cannot read into the next bank")
    }

    @Test
    fun `Choot picker and pencil preview the closest supported glide height as the pattern changes`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, 6, 10, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("glider"); render()
            scene.button("Choot").click(); render()
            val original = editor.workingEnemies.single()
            scene.button("✎").click(); render()
            assertEquals(IntOffset(104, 72), (guide as EnemyGlidePreview).points.first())
            scene.button("Very wide").click(); render()
            scene.button("Wide").click(); render()
            assertEquals(IntOffset(104, 84), (guide as EnemyGlidePreview).points.first())
            scene.button("84 px").click(); render()
            scene.button("140 px").click(); render()
            scene.setNumber("X:", "108"); render()
            val points = (guide as EnemyGlidePreview).points
            assertEquals(IntOffset(108, 28), points.first())
            assertEquals(IntOffset(108, 168), points.last())
            scene.button("Cancel").click(); render()
            assertEquals(null, guide)
            assertEquals(original, editor.workingEnemies.single())

            val imported = original.copy(extra2 = 0x0603, extra3 = 0xFFFF, extra1 = 0x40)
            editor.updateEnemy(original, imported); render()
            scene.button("✎").click(); render()
            assertEquals(null, guide)
            scene.setNumber("Jump delay", "24"); render()
            scene.button("Save").click(); render()
            assertEquals(imported.copy(extra3 = 24), editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button(customPlacementValue(6)).click(); render()
            scene.button("Slow").click(); render()
            scene.button("90 px").click(); render()
            scene.button("60 px").click(); render()
            scene.button("Save").click(); render()
            val changed = imported.copy(extra2 = 0x0302, extra3 = 24)
            assertEquals(changed, editor.workingEnemies.single())
            assertTrue(editor.undo()); assertTrue(editor.undo())
            assertEquals(imported, editor.workingEnemies.single())
            assertTrue(editor.redo()); assertTrue(editor.redo())
            assertEquals(changed, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Gamet picker and pencil place move and remove the five native records together`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val native = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(0xB051)).enemySetPtr)
        val editor = fixture()
        val x = mutableStateOf(8)
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, x.value, 11, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("swarm"); render()
            scene.button("Gamet swarm (5)").click(); render()
            val original = native.map { it.copy(x = 136) }
            assertEquals(original, editor.workingEnemies)
            assertEquals(1, editor.undoStack.size)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            scene.button("✎").click(); render()
            assertEquals("48", scene.numberText("Trigger range"))
            assertEquals(EnemyTriggerArea(IntRect(89, 0, 184, 185)), guide)
            scene.setNumber("Trigger range", "64"); render()
            scene.setNumber("X:", "152"); render()
            assertEquals(EnemyTriggerArea(IntRect(89, 0, 216, 185)), guide)
            scene.button("Cancel").click(); render()
            assertEquals(null, guide)
            assertEquals(original, editor.workingEnemies)
            scene.button("✎").click(); render()
            scene.setNumber("X:", "152"); render()
            scene.setNumber("Trigger range", "64"); render()
            scene.button("3 px/frame").click(); render()
            scene.button("2 px/frame").click(); render()
            scene.button("Save").click(); render()
            val changed = original.mapIndexed { i, enemy -> enemy.copy(x = 152, extra3 = if (i == 0) 0x2040 else 0x2000) }
            assertEquals(changed, editor.workingEnemies)
            assertEquals(2, editor.undoStack.size)
            x.value = 9; render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            for (expected in listOf(changed, original, emptyList())) {
                assertTrue(editor.undo()); assertEquals(expected, editor.workingEnemies)
            }
            for (expected in listOf(original, changed, emptyList())) {
                assertTrue(editor.redo()); assertEquals(expected, editor.workingEnemies)
            }
        }
    }

    @Test
    fun `saved swarm deletion restores original slots beside an overlapping edited swarm`(@TempDir directory: File) {
        val parser = TestRomHelper.requireRomParser()
        val room = assertNotNull(parser.readRoomHeader(0xB051))
        val file = File(directory, "swarm.smedit")
        fun open(project: SmEditProject) = EditorState().apply {
            testMode = true
            initForProject(file, project)
            loadRoom(room.roomId, parser, room)
        }
        val editor = open(SmEditProject(romPath = File(directory, "base.sfc").apply { writeBytes(parser.getRomData()) }.path))
        val native = editor.workingEnemies.toList()
        val leader = native.first()
        editor.addEnemy(leader.id, leader.x, leader.y)
        editor.addEnemy(0xD47F, 64, 80)
        val overlapping = editor.enemyPlacementsNear(leader.x, leader.y)
        assertEquals(2, overlapping.size)
        editor.editEnemyPlacement(overlapping.last(), leader.copy(extra3 = 0x2050))
        val withBoth = editor.workingEnemies.toList()
        editor.editEnemyPlacement(overlapping.first(), null)
        val remaining = withBoth.drop(5)
        assertEquals(remaining, editor.workingEnemies)
        assertTrue(editor.saveProject(parser))
        val saved = ProjectFileService.loadProject(file)
        val built = RomParser(assertNotNull(ProjectFileService.buildRom(saved, parser, {}, {})).resultRom)
        assertEquals(remaining, built.parseEnemyPopulation(assertNotNull(built.readRoomHeader(room.roomId)).enemySetPtr))
        val reopened = open(saved)
        assertEquals(remaining, reopened.workingEnemies)
        assertTrue(reopened.undo()); assertEquals(withBoth, reopened.workingEnemies)
        assertTrue(reopened.undo()); assertEquals(native + native + remaining.last(), reopened.workingEnemies)
        assertTrue(reopened.redo()); assertTrue(reopened.redo())
        assertEquals(remaining, reopened.workingEnemies)
    }

    @Test
    fun `Gamet swarm reserves five slots and custom or interrupted formations stay individually editable`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { repeat(28) { addEnemy(0xD47F, 8, 8) } }
        val before = editor.workingEnemies.toList()
        val history = editor.undoStack.size
        editor.addEnemy(0xF213, 8, 8)
        assertEquals(before, editor.workingEnemies)
        assertEquals(history, editor.undoStack.size)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser, 6, 6) } }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("gamet"); render()
            assertTrue(scene.button("Gamet swarm (5)").config.contains(SemanticsProperties.Disabled))
            assertTrue(scene.nodes().any { it.hasText("F213 · Needs 5 enemy slots · 4 free") })
            editor.removeEnemy(editor.workingEnemies.last()); render()
            scene.button("Gamet swarm (5)").click(); render()
        }
        assertEquals(32, editor.workingEnemies.size)
        val swarm = editor.workingEnemies.takeLast(5)
        assertEquals(EnemyFormation.GAMET, enemyPlacementRows(swarm).single().formation)
        val mixed = swarm.toMutableList().also { it[2] = it[2].copy(extra1 = 0x1234) }
        for (custom in listOf(swarm.dropLast(1), mixed, swarm.take(2) + before.first() + swarm.drop(2))) {
            assertEquals(custom, enemyPlacementRows(custom).map { it.enemy }.toList())
            assertTrue(enemyPlacementRows(custom).none { it.formation != null })
        }
    }

    @Test
    fun `Geega placement guide follows edited launch side and position without normalizing the imported direction`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xF253, 200, 104) }
        val original = editor.workingEnemies.single().copy(extra2 = 0x8002)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        var preview: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, x = 12, y = 6, onPlacementGuide = { preview = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(8, 57, 200, 152)), preview)
            scene.button("Left").click(); render()
            scene.button("Right").click(); render()
            scene.setNumber("X:", "32"); render()
            assertEquals(EnemyTriggerArea(IntRect(32, 57, 224, 152)), preview)
            scene.button("Cancel").click(); render()
            assertEquals(null, preview)
            assertEquals(original, editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("2 px/frame").click(); render()
            scene.button("2.25 px/frame").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra3 = 36), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Zebbo pencil repairs an old animation and changes only the selected placement flags`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xF1D3, 136, 152) }
        val original = editor.workingEnemies.single().copy(initParam = 0x1357, properties = 0xB821,
            extra1 = 0x20, extra2 = 0, extra3 = 0xFFFF)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        var preview: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = {
            MaterialTheme { panel(editor, parser, x = 8, y = 9, onPlacementGuide = { preview = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals(EnemyTriggerArea(IntRect(73, 56, 200, 152)), preview)
            scene.button("Use Zebbo animation").click(); render()
            scene.button("Visible").click(); render()
            scene.button("Hidden").click(); render()
            scene.button("Stay defeated").click(); render()
            scene.button("Respawn").click(); render()
            assertEquals(original, editor.workingEnemies.single())
            scene.button("Save").click(); render()
            assertEquals(null, preview)
            assertEquals(original.copy(properties = 0xF921, extra2 = 2), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `wall spitter pencil keeps the hidden trigger setting and custom fireball until explicitly edited`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xE73F, 8, 8) }
        val original = editor.workingEnemies.single().copy(initParam = 0x4321, extra1 = 0x120, extra2 = 0x4BAD, extra3 = 0x00FE)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            assertEquals("0", scene.numberText("Vertical range"))
            scene.setNumber("Vertical range", "48"); render()
            scene.button("Left wall").click(); render()
            scene.button("Right wall").click(); render()
            scene.button("Cancel").click(); render()
            assertEquals(original, editor.workingEnemies.single())

            scene.button("✎").click(); render()
            scene.setNumber("Vertical range", "48"); render()
            scene.button("Height-triggered spit").click(); render()
            scene.button("Timed spit").click(); render()
            assertEquals("75", scene.numberText("Shot pause"))
            scene.setNumber("Shot pause", "60"); render()
            scene.button("Custom · \$00FE").click(); render()
            scene.button("1 px/frame").click(); render()
            scene.button("Timed spit").click(); render()
            scene.button("Height-triggered spit").click(); render()
            assertEquals("48", scene.numberText("Vertical range"))
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 0x3CA1, extra3 = 0x3003), editor.workingEnemies.single())
            assertTrue(editor.undo())
            assertEquals(original, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Maw pencil edits lunge distance without normalizing an imported floor mount`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xE7BF, 8, 8) }
        val original = editor.workingEnemies.single().copy(extra3 = 0x0402)
        editor.updateEnemy(editor.workingEnemies.single(), original)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.button("✎").click(); render()
            scene.setNumber("Lunge range", "32"); render()
            assertTrue(scene.nodes().any { it.hasText("Choose a range above 32 px to enable lunges.") })
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 32), editor.workingEnemies.single())
            scene.button("✎").click(); render()
            scene.button("Floor").click(); render()
            scene.button("Ceiling").click(); render()
            scene.button("Save").click(); render()
            assertEquals(original.copy(extra2 = 32, extra3 = 0), editor.workingEnemies.single())
        }
    }

    @Test
    fun `editing the second overlapping actor keeps its slot through moves deletion and history`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { repeat(2) { addEnemy(0xD63F, 8, 8) } }
        val original = editor.workingEnemies.first()
        val moved = original.copy(x = 10, extra2 = 1)
        withHeadlessComposeScene(Constraints.fixed(600, 1000), content = { MaterialTheme { panel(editor, parser) } }) { scene, render ->
            scene.nodes().last { it.config.contains(SemanticsActions.OnClick) && walk(it).any { child -> child.hasText("✎") } }.click(); render()
            scene.setNumber("X:", "10"); render()
            scene.button("Left").click(); render()
            scene.button("Right").click(); render()
            scene.button("Save").click(); render()
            assertEquals(listOf(original, moved), editor.workingEnemies)
        }
        editor.removeEnemy(editor.workingEnemies.first())
        assertEquals(listOf(moved), editor.workingEnemies)
        assertTrue(editor.undo())
        assertEquals(listOf(original, moved), editor.workingEnemies)
        assertTrue(editor.undo())
        assertEquals(listOf(original, original), editor.workingEnemies)
        assertTrue(editor.undo())
        assertEquals(listOf(original), editor.workingEnemies)
        repeat(3) { assertTrue(editor.redo()) }
        assertEquals(listOf(moved), editor.workingEnemies)
    }

    @Test
    fun `native room populations decode to the same placements and choices as the inspector`() {
        val parser = TestRomHelper.requireRomParser()
        fun at(room: Int, species: Int) = parser.parseEnemyPopulation(assertNotNull(parser.readRoomHeader(room)).enemySetPtr)
            .filter { it.id == species }
        val fish = at(0x94FD, 0xD6FF)
        val wavers = at(0x990D, 0xD63F)
        assertEquals(newEnemyPlacement(0xD6FF, 0x1D5, 0x571, 0x500), fish[1])
        assertEquals(newEnemyPlacement(0xD63F, 0x213, 0x1E0, 0x400), wavers[1])
        assertEquals("Starts right", enemyMovementSummary(wavers.first(), parser))
        assertEquals("Starts left · 1 px/frame · Rolling wave", enemyMovementSummary(fish.first(), parser))
        assertEquals("Starts right · 0.5 px/frame · Level", enemyMovementSummary(at(0xD104, 0xD6FF).single(), parser))
        for ((room, id) in listOf(0x9B9D to 0xD93F, 0xA815 to 0xD97F, 0xA37C to 0xD9BF, 0xDC19 to 0xD9FF, 0xB40A to 0xDA3F)) {
            val ceiling = at(room, id).first { it.extra2 != 0 }
            val floor = newEnemyPlacement(id, ceiling.x, ceiling.y, 256)
            val orientation = assertNotNull(enemyPlacementProfile(id)?.movement?.orientation)
            assertEquals("Floor", enemyMovementSummary(floor, parser))
            assertEquals("Ceiling", enemyMovementSummary(ceiling, parser))
            assertEquals(ceiling, orientation.apply(floor, 1))
        }
    }

    @Test
    fun `shutter picker edits stops direction and trigger on one undoable draft`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(720, 1800), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("horizontal shutter"); render()
            scene.button("Horizontal Shutter").click(); render()
            val before = editor.workingEnemies.single()
            scene.button("✎").click(); render()
            assertEquals(EnemyTravelArrow(IntOffset(104, 120), IntOffset(40, 120)), guide)
            scene.button("Each shot").click(); render()
            scene.menuItem("Samus nearby").click(); render()
            scene.setNumber("Trigger range", "64"); render()
            scene.button("Left").click(); render()
            scene.menuItem("Right").click(); render()
            scene.button("Hold here").click(); render()
            scene.menuItem("Reverse").click(); render()
            scene.setNumber("Travel", "96"); render()
            assertEquals(EnemyTriggerArea(IntRect(41, 0, 168, 256), EnemyTravelArrow(IntOffset(104, 120), IntOffset(200, 120))), guide)
            scene.button("▸ Advanced").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Extended spritemap") })
            assertEquals(before, editor.workingEnemies.single())
            scene.button("Save").click(); render()
            assertEquals(before.copy(initParam = 0x0108, extra1 = 0xFF00, extra2 = 0x6001, extra3 = 64), editor.workingEnemies.single())
            assertNull(guide)
            assertTrue(editor.undo())
            assertEquals(before, editor.workingEnemies.single())
        }
    }

    @Test
    fun `Dachora picker carries facing and activity to all echoes with cancel save and undo`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        withHeadlessComposeScene(Constraints.fixed(720, 1400), content = {
            MaterialTheme { panel(editor, parser, 6, 7) }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("shinespark"); render()
            scene.button("Dachora").click(); render()
            val before = editor.workingEnemies.toList()
            assertEquals(5, before.size)
            assertEquals(1, scene.nodes().count { it.hasText("✎") })
            for (action in listOf("Cancel", "Save")) {
                scene.button("✎").click(); render()
                scene.button("Right").click(); render()
                scene.menuItem("Left").click(); render()
                scene.button("Even off-screen").click(); render()
                scene.menuItem("Near the camera").click(); render()
                scene.setNumber("X:", "112"); render()
                assertEquals(before, editor.workingEnemies)
                scene.button(action).click(); render()
                if (action == "Cancel") assertEquals(before, editor.workingEnemies)
            }
            assertEquals(before.map { it.copy(x = 112, extra2 = it.extra2 and 0x8000, properties = it.properties and 0xF7FF) },
                editor.workingEnemies)
            assertTrue(editor.undo()); assertEquals(before, editor.workingEnemies)
            assertTrue(editor.redo()); render()
            scene.button("✕").click(); render()
            assertTrue(editor.workingEnemies.isEmpty())
            assertTrue(editor.undo()); assertEquals(5, editor.workingEnemies.size)
        }
    }

    @Test
    fun `Etecoon delay and run-up edit separate bytes and elevator guide previews incoming ride`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture().apply { addEnemy(0xE5BF, 104, 120) }
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(720, 1400), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            scene.button("✎").click(); render()
            scene.setNumber("Start delay", "42"); render()
            scene.button("Left").click(); render()
            scene.menuItem("Hop in center").click(); render()
            scene.button("Save").click(); render()
            assertEquals(0x2A02, editor.workingEnemies.single().extra3)
            editor.removeEnemy(editor.workingEnemies.single())
            editor.addEnemy(0xD73F, 104, 120); render()
            scene.button("✎").click(); render()
            assertEquals(EnemyTravelArrow(IntOffset(104, 320), IntOffset(104, 120)), guide)
            scene.button("Down").click(); render()
            scene.menuItem("Up").click(); render()
            assertEquals("24", scene.numberText("Arrival Y"))
            scene.setNumber("Arrival Y", "36"); render()
            assertEquals(EnemyTravelArrow(IntOffset(104, 36), IntOffset(104, 120)), guide)
            scene.button("Save").click(); render()
            assertEquals(36, editor.workingEnemies.single().extra3)
        }
    }

    @Test
    fun `searching a Kraid component opens one encounter without adding an actor`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        val target = RoomInfo("0xA59F", "kraid", "Kraid's Room")
        var opened: RoomInfo? = null
        val settings = mutableListOf<BossDestination>()
        withHeadlessComposeScene(Constraints.fixed(720, 1400), content = {
            MaterialTheme {
                TilePropertiesPanel(6, 7, 0, 0, 0, editorState = editor, romParser = parser, rooms = listOf(target),
                    roomHeader = null, roomId = editor.currentRoomId, emulatorConnected = false, onMoveSamusHere = null,
                    onDismiss = {}, onRoomSelected = { opened = it }, onNavigateToBoss = { settings += it })
            }
        }) { scene, render ->
            scene.button("+ Add Enemy & Objects").click(); render()
            scene.searchEnemies("E47F"); render()
            assertFalse(scene.nodes().any { it.hasText("Kraid Nail (bad trajectory)") })
            scene.menuItem("Kraid encounter").click(); render()
            assertTrue(scene.nodes().any { it.hasText("Uses a dedicated room") })
            scene.button("HP & damage").click()
            scene.button("Behavior").click()
            assertEquals(listOf(BossDestination.KRAID_STATS, BossDestination.KRAID_BEHAVIOR), settings)
            scene.button("Open Kraid’s Room").click()
            assertEquals(target, opened)
            assertTrue(editor.workingEnemies.isEmpty())
            scene.button("Kraid encounter").click(); render()
            assertFalse(scene.nodes().any { it.hasText("Kraid encounter") })
        }
    }

    @Test
    fun `Kraid opens from any tile switches guide restores missing parts and cleans up on close`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            loadRoom(0xA59F, parser, assertNotNull(parser.readRoomHeader(0xA59F)))
            switchRoomState(1, parser)
        }
        var guide: EnemyPlacementGuide? = null
        withHeadlessComposeScene(Constraints.fixed(720, 1700), content = {
            MaterialTheme { panel(editor, parser, 6, 7, onPlacementGuide = { guide = it }) }
        }) { scene, render ->
            assertNull(guide)
            scene.button("Kraid encounter").click(); render()
            assertEquals(9, (guide as KraidArenaGuide).tiles.size)
            scene.button("Rise").click(); render()
            scene.menuItem("After defeat").click(); render()
            assertEquals(37, (guide as KraidArenaGuide).tiles.size)
            assertFalse(editor.dirty)
            editor.removeEnemy(editor.workingEnemies.last()); render()
            scene.button("Restore missing parts (1)").click(); render()
            assertEquals(KraidEncounter.order, editor.workingEnemies.map { it.id })
            scene.button("▸ Advanced records").click(); render()
            scene.button("Cancel").click(); render()
            scene.button("Kraid encounter").click(); render()
            assertNull(guide)
            assertTrue(editor.undo())
            assertEquals(7, editor.workingEnemies.size)
        }
    }

    @Test
    fun `placement actions stay visible together above runtime objects with or without the item toolbar`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = fixture()
        for (showScope in listOf(false, true)) {
            withHeadlessComposeScene(Constraints.fixed(480, 1400), content = {
                MaterialTheme {
                    TilePropertiesPanel(4, 4, 0, 0, 0, editorState = editor, romParser = parser,
                        rooms = emptyList(), roomHeader = null, roomId = editor.currentRoomId,
                        emulatorConnected = false, onMoveSamusHere = null, onDismiss = {},
                        showPlacementScope = showScope, onEditTilePixels = { _, _ -> })
                }
            }) { scene, _ ->
                val nodes = scene.nodes()
                assertEquals(showScope, nodes.any { it.hasText("Add new PLMs to") })
                assertFalse(nodes.any { it.hasText("More placement tools ▾") || it.hasText("Hide placement tools ▴") })
                val rows = listOf("+ Add Item", "+ Add Station / Gate", "+ Add Switch", "+ Add Door Cap",
                    "+ Add Scroll Trigger", "+ Create Scroll Behavior...", "+ Add Enemy & Objects",
                    "Edit Tile Pixels", "Runtime Objects")
                val positions = rows.map { label -> nodes.single { it.hasText(label) }.boundsInRoot.top }
                assertTrue(positions.zipWithNext().all { (a, b) -> a < b }, rows.zip(positions).toString())
            }
        }
    }

    private fun fixture() = EditorState().apply { testMode = true; initTestLevel(16, 16) }

    @Composable
    private fun panel(editor: EditorState, parser: RomParser, x: Int = 0, y: Int = 0, mixed: Boolean = false,
                      onShotSwitchGuide: (ShotSwitchGuide?) -> Unit = {},
                      onPlacementGuide: (EnemyPlacementGuide?) -> Unit = {}) {
        TilePropertiesPanel(x, y, 0, 0, editor.readBts(x, y), initialBtsMixed = mixed,
            selectionEndX = if (mixed) 1 else x, selectionTileCount = if (mixed) 2 else 1,
            editorState = editor, romParser = parser, rooms = emptyList(), roomHeader = null,
            roomId = editor.currentRoomId, emulatorConnected = false, onMoveSamusHere = null, onDismiss = {},
            onShotSwitchGuide = onShotSwitchGuide, onPlacementGuide = onPlacementGuide)
    }

    private fun ComposeScene.nodes() = roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
    private fun SemanticsNode.hasText(text: String) = config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
    private fun ComposeScene.described(label: String) = nodes().single {
        label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }
    private fun ComposeScene.searchEnemies(query: String) {
        val field = walk(roots.last().semanticsOwner.unmergedRootSemanticsNode).single { it.config.contains(SemanticsActions.SetText) }
        assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(query)))
    }
    private fun ComposeScene.numberText(label: String) = described(label).config[SemanticsProperties.EditableText].text
    private fun ComposeScene.setNumber(label: String, value: String) {
        assertTrue(described(label).config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value)))
    }
    private fun ComposeScene.button(label: String) = nodes().first {
        it.config.contains(SemanticsActions.OnClick) && walk(it).any { child -> child.hasText(label) }
    }
    private fun ComposeScene.menuItem(label: String) = walk(roots.last().semanticsOwner.unmergedRootSemanticsNode).first {
        it.config.contains(SemanticsActions.OnClick) && walk(it).any { child -> child.hasText(label) }
    }
    private fun SemanticsNode.click() { assertTrue(config[SemanticsActions.OnClick].action!!.invoke()) }
}
