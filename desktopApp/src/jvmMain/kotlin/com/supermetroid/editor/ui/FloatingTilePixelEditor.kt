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
import androidx.compose.runtime.LaunchedEffect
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
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val width = minOf(640.dp, availableWidth)
    val height = minOf(480.dp, availableHeight)
    val maxX = with(density) { (availableWidth - width).toPx().coerceAtLeast(0f) }
    val maxY = with(density) { (availableHeight - height).toPx().coerceAtLeast(0f) }
    var position by remember { mutableStateOf(Offset((maxX - 8).coerceAtLeast(0f), minOf(8f, maxY))) }
    LaunchedEffect(maxX, maxY) {
        position = Offset(position.x.coerceIn(0f, maxX), position.y.coerceIn(0f, maxY))
    }
    Surface(
        modifier = Modifier.offset { IntOffset(position.x.roundToInt(), position.y.roundToInt()) }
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
                        position = Offset((position.x + delta.x).coerceIn(0f, maxX), (position.y + delta.y).coerceIn(0f, maxY))
                    }
                }.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("⠿  Tile #$metatile · Pixels", fontSize = LocalEditorTheme.current.fontSize.value.body)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = "Close tile pixel editor" }) { Text("✕") }
            }
            content()
        }
    }
}
