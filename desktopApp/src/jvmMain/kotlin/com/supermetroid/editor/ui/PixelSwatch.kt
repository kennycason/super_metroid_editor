package com.supermetroid.editor.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import java.awt.event.MouseEvent

internal typealias PixelSwatchAction = (row: Int, column: Int, edit: Boolean) -> Unit

/** Drawing palettes choose ink on click. Only writable colors offer a secondary edit action. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.pixelSwatch(onSelect: () -> Unit, onEdit: (() -> Unit)?): Modifier {
    val edit = if (onEdit == null) Modifier else Modifier
        .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
            val mouse = event.nativeEvent as? MouseEvent
            if (event.button == PointerButton.Secondary || mouse?.button == MouseEvent.BUTTON3 || mouse?.isPopupTrigger == true) {
                event.changes.forEach { it.consume() }
                onEdit()
            }
        }
        .semantics { customActions = listOf(CustomAccessibilityAction("Edit palette color") { onEdit(); true }) }
    return this.then(edit).clickable(onClickLabel = "Select color", onClick = onSelect)
}
