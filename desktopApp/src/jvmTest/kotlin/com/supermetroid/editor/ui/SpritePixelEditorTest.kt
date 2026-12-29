package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.rom.EnemySpriteGraphics
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomVisualAssets
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class SpritePixelEditorTest {
    @Test fun `enemy and native pixel editors select ink on click and save palette edits without rewriting tiles`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val sidehopper = EnemySpriteGraphics.EDITOR_ENEMIES.first { it.speciesId == 0xD93F }
        for (enemy in listOf(true, false)) {
            val editor = EditorState().apply { testMode = true }
            val sheet = editor.nativeSprites.loadSheet(parser, "9AF200", 0x90C3E1)
            fun palette(rom: RomParser) = if (enemy) {
                assertNotNull(EnemySpriteGraphics.readEnemyPalette(rom, sidehopper.speciesId))
            } else RomVisualAssets.palette(rom, 0x90C3E1, 16)
            val original = palette(parser)
            withHeadlessComposeScene(Constraints.fixed(1200, 820), content = {
                MaterialTheme {
                    if (enemy) EnemySpriteViewer(sidehopper, parser, editor)
                    else NativeSpritePixelEditing(parser, editor, sheet, { null }, {}, Modifier)
                }
            }) { scene, render ->
                fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)
                fun all() = scene.roots.flatMap { nodes(it.semanticsOwner.unmergedRootSemanticsNode) }
                fun described(description: String) = all().single {
                    description in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                }
                fun hasText(label: String) = all().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } }
                suspend fun click(label: String) {
                    val node = all().single { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { text -> text.text == label } }
                    val button = generateSequence(node) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
                    assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                    render()
                }
                suspend fun pointer(at: Offset, button: PointerButton) {
                    scene.sendPointerEvent(PointerEventType.Press, at, button = button); render()
                    scene.sendPointerEvent(PointerEventType.Release, at, button = button); render()
                }
                if (enemy) click("Edit Tiles")
                val ink = "Sprite palette color 2"
                pointer(described(ink).boundsInWindow.center, PointerButton.Primary)
                assertTrue(described(ink).config[SemanticsProperties.Selected])
                assertFalse(hasText("HSV"))
                pointer(described("Sprite palette color 0").boundsInWindow.center, PointerButton.Secondary)
                assertFalse(hasText("HSV"))
                pointer(described(ink).boundsInWindow.center, PointerButton.Secondary)
                assertTrue(hasText("HSV"))
                pointer(described("Saturation and brightness").boundsInWindow.center, PointerButton.Primary)
                click("Cancel")
                assertFalse(editor.dirty)
                pointer(described(ink).boundsInWindow.center, PointerButton.Secondary)
                pointer(described("Saturation and brightness").boundsInWindow.center, PointerButton.Primary)
                assertTrue(described("Apply palette color").config[SemanticsActions.OnClick].action!!.invoke())
                render()
                assertFalse(editor.dirty)
                click("Apply")
                assertTrue(editor.dirty)
                assertTrue(editor.project.customGfx.spriteTileBlocks.isEmpty())
                assertTrue(editor.project.customGfx.visualTileBlocks.isEmpty())
                val built = assertNotNull(RomExporter(editor.project.copy(romPath = "base.smc"), parser).build())
                val changed = palette(RomParser(built.resultRom))
                assertNotEquals(original[2], changed[2])
                assertContentEquals(original.copyOf().apply { this[2] = changed[2] }, changed)
                if (!enemy) {
                    pointer(described("Sprite pixels").boundsInRoot.topLeft + Offset(4f, 4f), PointerButton.Primary)
                    click("Apply")
                    val updated = editor.nativeSprites.loadSheet(parser, "9AF200", 0x90C3E1)
                    assertEquals(2, updated.indices[0])
                    assertContentEquals(sheet.indices.copyOf().apply { this[0] = 2 }, updated.indices)
                }
            }
        }
    }

    @Test fun `select copy flip and clipped paste work through pointer keyboard and history`() = runBlocking<Unit> {
        val red = 0xFFFF0000.toInt()
        val green = 0xFF00FF00.toInt()
        val blue = 0xFF0000FF.toInt()
        val white = 0xFFFFFFFF.toInt()
        val original = IntArray(16).also { it[0] = red; it[1] = green; it[4] = blue; it[5] = white }
        var applied: IntArray? = null
        val theme = EditorThemeState().apply { fontSize.value = FontSize.LARGER }
        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            CompositionLocalProvider(LocalEditorTheme provides theme) {
                MaterialTheme(typography = FontSize.LARGER.materialTypography()) {
                    SpritePixelEditor("Fixture", original, 4, 4, onApply = { applied = it.copyOf() }, onClose = {})
                }
            }
        }) { scene, render ->
            fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)
            fun all() = scene.roots.flatMap { nodes(it.semanticsOwner.unmergedRootSemanticsNode) }
            suspend fun click(label: Regex) {
                val button = awaitComposeValue(render, "Missing $label") {
                    all().firstOrNull { node ->
                        node.config.contains(SemanticsActions.OnClick) && !node.config.contains(SemanticsProperties.Disabled) &&
                            nodes(node).any { child ->
                                child.config.getOrNull(SemanticsProperties.Text).orEmpty().any { label.matches(it.text) } ||
                                    child.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any(label::matches)
                            }
                    }
                }
                assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            suspend fun key(code: Int, command: Boolean = false) {
                val mask = if (!command) 0 else if (System.getProperty("os.name").contains("Mac", true)) InputEvent.META_DOWN_MASK
                    else InputEvent.CTRL_DOWN_MASK
                assertTrue(scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, mask, code, AwtKeyEvent.CHAR_UNDEFINED))))
                render()
            }
            fun text(label: String) = all().firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
            }
            assertTrue(text("Select (S)") == null)
            scene.sendPointerEvent(PointerEventType.Move, assertNotNull(text("Select")).boundsInWindow.center)
            awaitComposeValue(render, "Show selection shortcut on hover") { text("Select pixels (S)") }
            scene.sendPointerEvent(PointerEventType.Move, Offset.Zero)
            render()
            val undo = all().single { "Undo" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            scene.sendPointerEvent(PointerEventType.Move, undo.boundsInWindow.center)
            awaitComposeValue(render, "Show platform shortcut even before the first edit") { text("Undo ($commandKeyLabel+Z)") }
            scene.sendPointerEvent(PointerEventType.Move, Offset.Zero)
            render()
            click(Regex("Select"))
            val canvas = assertNotNull(all().firstOrNull {
                "Sprite pixels" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            }).boundsInRoot
            val from = canvas.topLeft + Offset(4f, 4f)
            scene.sendPointerEvent(PointerEventType.Press, from, button = PointerButton.Primary)
            render()
            scene.sendPointerEvent(PointerEventType.Move, from + Offset(8f, 8f), buttons = PointerButtons(isPrimaryPressed = true))
            render()
            scene.sendPointerEvent(PointerEventType.Release, from + Offset(8f, 8f), button = PointerButton.Primary)
            render()
            click(Regex("Copy"))
            key(AwtKeyEvent.VK_V, command = true)
            click(Regex("Flip H"))
            repeat(3) { key(AwtKeyEvent.VK_RIGHT); key(AwtKeyEvent.VK_DOWN) }
            click(Regex("Place pixels"))
            click(Regex("Apply"))
            assertEquals(green, assertNotNull(applied)[15])
            assertContentEquals(original.copyOfRange(0, 6), applied!!.copyOfRange(0, 6))
            click(Regex("Undo"))
            click(Regex("Apply"))
            assertContentEquals(original, applied)
            click(Regex("Redo"))
            click(Regex("Apply"))
            assertEquals(green, applied!![15])
            key(AwtKeyEvent.VK_C, command = true)
            click(Regex("Paste"))
            key(AwtKeyEvent.VK_ESCAPE)
            click(Regex("Apply"))
            assertEquals(green, applied!![15])
        }
    }
}
