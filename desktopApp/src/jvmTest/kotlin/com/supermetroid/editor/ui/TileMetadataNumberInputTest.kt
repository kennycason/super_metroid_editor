package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.data.EnemyChange
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.enemyEntryFromFields
import com.supermetroid.editor.rom.ensureStateManifest
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class TileMetadataNumberInputTest {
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
            scene.button("+ Add Runtime Object").click(); render()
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
                    scene.button("+ Add Runtime Object").click(); render()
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
                    val shutter = "Door Shutter 2 (variant)"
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
                scene.button("+ Add Runtime Object").click(); render()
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
    fun `new Sciser Zero Viola Puyo and Boyon match vanilla placements`() {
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

    private fun fixture() = EditorState().apply { testMode = true; initTestLevel(16, 16) }

    @Composable
    private fun panel(editor: EditorState, parser: RomParser, x: Int = 0, y: Int = 0, mixed: Boolean = false) {
        TilePropertiesPanel(x, y, 0, 0, editor.readBts(x, y), initialBtsMixed = mixed,
            selectionEndX = if (mixed) 1 else x, selectionTileCount = if (mixed) 2 else 1,
            editorState = editor, romParser = parser, rooms = emptyList(), roomHeader = null,
            roomId = editor.currentRoomId, emulatorConnected = false, onMoveSamusHere = null, onDismiss = {})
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
    private fun SemanticsNode.click() { assertTrue(config[SemanticsActions.OnClick].action!!.invoke()) }
}
