package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class TilesetToolbarTest {
    @Test
    fun `tileset viewport pans with middle drag and both wheel axes while clicks keep the scrolled tile coordinates`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true; assertTrue(loadEditorTileset(13, parser)); selectEditorMetatile(0) }
        val tileset = TilesetEditorState().apply { refreshGrid(editor.editorTileGraphics) }
        withHeadlessComposeScene(Constraints.fixed(500, 420), content = {
            MaterialTheme { TilesetCanvas(parser, editor, tileset, Modifier.fillMaxSize()) }
        }) { scene, render ->
            val grid = nodes(scene).single { "Tileset grid" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.boundsInRoot
            val start = Offset(grid.left + 160f, grid.top + 96f)
            fun horizontal() = nodes(scene).firstNotNullOf { it.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) }.value()
            fun vertical() = nodes(scene).firstNotNullOf { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }.value()
            val middle = PointerButtons(isTertiaryPressed = true)
            suspend fun drag(to: Offset) {
                // Establish the pointer's hover target before pressing, as on the desktop.
                scene.sendPointerEvent(PointerEventType.Move, start)
                scene.sendPointerEvent(PointerEventType.Press, start, buttons = middle, button = PointerButton.Tertiary)
                scene.sendPointerEvent(PointerEventType.Move, to, buttons = middle)
                scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Tertiary)
                render()
            }
            drag(start - Offset(100f, 80f))
            assertEquals(100f, horizontal())
            assertEquals(80f, vertical())
            assertEquals(0, editor.editorSelectedMetatile, "Panning changed the selected tile")
            assertFalse(editor.dirty)
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, start, button = PointerButton.Primary)
            render()
            assertEquals(5 * 32 + 8, editor.editorSelectedMetatile)
            drag(start + Offset(150f, 100f))
            assertEquals(0f, horizontal())
            assertEquals(0f, vertical())
            scene.sendPointerEvent(PointerEventType.Scroll, start, scrollDelta = Offset(90f, 70f)); render()
            assertEquals(90f, horizontal())
            assertEquals(70f, vertical())
            scene.sendPointerEvent(PointerEventType.Scroll, start, scrollDelta = Offset(0f, 20f),
                keyboardModifiers = PointerKeyboardModifiers(isShiftPressed = true)); render()
            assertEquals(110f, horizontal())
            assertEquals(70f, vertical())
            scene.sendPointerEvent(PointerEventType.Scroll, start, scrollDelta = Offset(0f, -1f),
                keyboardModifiers = PointerKeyboardModifiers(isMetaPressed = true))
            val expectedX = ((110f + start.x - grid.left) * EditorColors.ZOOM_FACTOR - (start.x - grid.left)).roundToInt().toFloat()
            val expectedY = ((70f + start.y - grid.top) * EditorColors.ZOOM_FACTOR - (start.y - grid.top)).roundToInt().toFloat()
            awaitComposeValue(render, "Zoom did not preserve the tileset point beneath the cursor") {
                Unit.takeIf { horizontal() == expectedX && vertical() == expectedY }
            }
            assertFalse(editor.dirty)
        }
    }

    @Test
    fun `narrow tileset toolbar wraps complete controls and keeps metadata legible`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            initTestLevel(blocksWide = 1, blocksTall = 1)
            assertTrue(loadEditorTileset(13, parser))
            selectEditorMetatile(325)
        }
        val tileset = TilesetEditorState().apply { refreshGrid(editor.editorTileGraphics) }
        val theme = EditorThemeState().apply { fontSize.value = FontSize.LARGER }
        val labels = listOf("Tileset 13", "#325 (0x145)", "0x1 Slope", "Half solid: bottom", "Vanilla default",
            "Compose", "Pixels", "Export", "Import", "Revert", "200%")

        withHeadlessComposeScene(Constraints.fixed(1500, 420), content = {
            CompositionLocalProvider(LocalEditorTheme provides theme) {
                MaterialTheme(typography = theme.fontSize.value.materialTypography()) {
                    TilesetCanvas(parser, editor, tileset, Modifier.fillMaxSize())
                }
            }
        }) { scene, render ->
            fun labelBounds(width: Int) = labels.associateWith { label ->
                val node = nodes(scene).single { candidate ->
                    candidate.config.getOrNull(SemanticsProperties.Text).orEmpty().any {
                        it.text == label || label.startsWith("#") && it.text.startsWith(label)
                    }
                }
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                val layout = layouts.single()
                assertEquals(1, layout.lineCount, label)
                assertFalse(layout.hasVisualOverflow, "$label overflowed at width $width")
                node.boundsInRoot.also { bounds ->
                    assertTrue(bounds.left >= 0 && bounds.right <= width, "$label outside the toolbar")
                    assertTrue(bounds.height >= layout.size.height - 1, "$label clipped by its parent")
                }
            }

            val wide = labelBounds(1500)
            val wideCenter = wide.getValue("Tileset 13").center.y
            assertTrue(wide.values.all { abs(it.center.y - wideCenter) <= 1f }, "Expected one row: $wide")

            scene.constraints = Constraints.fixed(720, 420)
            render()
            val narrow = labelBounds(720)
            val centers = narrow.values.map { it.center.y }.sorted()
            assertEquals(1, centers.zipWithNext().count { (a, b) -> b - a > 18f }, "Expected two rows: $narrow")

            scene.constraints = Constraints.fixed(500, 420)
            render()
            labelBounds(500)

            fun hasLabel(label: String) = nodes(scene).any { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
            }
            editor.setTileDefault(13, 325, blockType = 8, bts = 0)
            awaitComposeValue(render, "Changing a default should update its source and properties") {
                Unit.takeIf { hasLabel("Project default") && hasLabel("0x8 Solid") && hasLabel("Reset") }
            }
            editor.clearTileDefault(13, 325)
            awaitComposeValue(render, "Reset should restore the vanilla slope and hide the override control") {
                Unit.takeIf { hasLabel("Vanilla default") && hasLabel("0x1 Slope") &&
                    hasLabel("Half solid: bottom") && !hasLabel("Reset") }
            }
        }
    }

    @Test
    fun `arrow keys move the clicked tile selection and scroll it into view`() = runBlocking {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { assertTrue(loadEditorTileset(13, parser)) }
        val tileset = TilesetEditorState().apply { refreshGrid(editor.editorTileGraphics) }

        withHeadlessComposeScene(Constraints.fixed(500, 240), content = {
            MaterialTheme { TilesetCanvas(parser, editor, tileset, Modifier.fillMaxSize()) }
        }) { scene, render ->
            val grid = nodes(scene).single {
                "Tileset grid" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            }.boundsInRoot
            val firstTile = Offset(grid.left + 16, grid.top + 16)
            scene.sendPointerEvent(PointerEventType.Press, firstTile, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, firstTile, button = PointerButton.Primary)
            render()
            assertEquals(0, editor.editorSelectedMetatile)

            fun pressArrow(code: Int) {
                assertTrue(scene.sendKeyEvent(KeyEvent(AwtKeyEvent(
                    Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0, code, AwtKeyEvent.CHAR_UNDEFINED,
                ))))
            }

            pressArrow(AwtKeyEvent.VK_UP)
            pressArrow(AwtKeyEvent.VK_LEFT)
            assertEquals(0, editor.editorSelectedMetatile)
            pressArrow(AwtKeyEvent.VK_RIGHT)
            assertEquals(1, editor.editorSelectedMetatile)
            pressArrow(AwtKeyEvent.VK_DOWN)
            assertEquals(33, editor.editorSelectedMetatile)
            pressArrow(AwtKeyEvent.VK_LEFT)
            assertEquals(32, editor.editorSelectedMetatile)
            pressArrow(AwtKeyEvent.VK_UP)
            assertEquals(0, editor.editorSelectedMetatile)

            repeat(32) { pressArrow(AwtKeyEvent.VK_RIGHT) }
            assertEquals(31, editor.editorSelectedMetatile)
            repeat(32) { pressArrow(AwtKeyEvent.VK_DOWN) }
            assertEquals(1023, editor.editorSelectedMetatile)
            awaitComposeValue(render, "The last tile should be visible in both scroll directions") {
                val currentNodes = nodes(scene)
                val horizontal = currentNodes.firstNotNullOf { it.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) }
                val vertical = currentNodes.firstNotNullOf { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }
                Unit.takeIf { horizontal.value() == horizontal.maxValue() && vertical.value() == vertical.maxValue() }
            }
        }
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::descendants)

    private fun nodes(scene: ComposeScene) =
        scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
}
