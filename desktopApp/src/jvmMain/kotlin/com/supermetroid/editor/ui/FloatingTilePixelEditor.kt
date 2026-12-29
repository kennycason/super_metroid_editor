package com.supermetroid.editor.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** In-page tool window: the tileset stays visible and can still be scrolled underneath it. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FloatingTilePixelEditor(
    availableWidth: Dp, availableHeight: Dp, metatile: Int, onActivate: () -> Unit, onClose: () -> Unit,
    compact: Boolean = false, openOnLeft: Boolean = false, modifier: Modifier = Modifier,
    content: @Composable (MutableIntState) -> Unit,
) {
    val density = LocalDensity.current
    // Reserve the existing toolbar and palette space. Each zoom step adds 4 dp per pixel.
    val initialZoom = if (compact) 16 else 20
    val zoom = remember { mutableIntStateOf(initialZoom) }
    val growth = (16 * (zoom.intValue - initialZoom)).dp
    val baseWidth = if (compact) 348.dp else 640.dp
    val width = minOf(baseWidth + maxOf(0.dp, growth), availableWidth)
    val height = minOf(if (compact) 472.dp + growth else maxOf(400.dp, 480.dp + growth), availableHeight)
    val maxX = with(density) { (availableWidth - width).toPx().coerceAtLeast(0f) }
    val maxY = with(density) { (availableHeight - height).toPx().coerceAtLeast(0f) }
    // Keep the preferred side or dragged location when zooming back out.
    var dragged by remember { mutableStateOf<Offset?>(null) }
    fun position(): Offset {
        val preferred = dragged ?: Offset(if (openOnLeft) 8f else maxX - 8f, 8f)
        return Offset(preferred.x.coerceIn(0f, maxX), preferred.y.coerceIn(0f, maxY))
    }
    Surface(
        modifier = modifier.offset { position().let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
            .width(width).height(height).semantics { contentDescription = "Tile pixel editor window" }
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { onActivate() },
        shape = MaterialTheme.shapes.medium, shadowElevation = 12.dp, tonalElevation = 4.dp,
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(34.dp)
                .semantics { contentDescription = "Move tile pixel editor" }
                .pointerHoverIcon(PointerIcon(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.MOVE_CURSOR)))
                .pointerInput(maxX, maxY) {
                    detectDragGestures { change, delta ->
                        change.consume()
                        dragged = position() + delta
                    }
                }.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("⠿  Tile #$metatile · Pixels", fontSize = LocalEditorTheme.current.fontSize.value.body)
                Spacer(Modifier.weight(1f))
                ProjectActionTooltip("Close tile pixel editor") {
                    TextButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = "Close tile pixel editor" }) { Text("✕") }
                }
            }
            content(zoom)
        }
    }
}
