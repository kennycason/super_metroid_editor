package com.supermetroid.editor.ui

import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.launch

private val checkpointKeys = listOf(Key.F1, Key.F2, Key.F3, Key.F4)

@Composable
internal fun Modifier.emulatorViewportKeyboard(state: EmulatorWorkspaceState): Modifier {
    val scope = rememberCoroutineScope()
    // The viewport can keep Compose focus while another window receives the key-up.
    if (LocalWindowInfo.current.isWindowFocused) {
        DisposableEffect(state) {
            onDispose { state.releaseKeyboardInput() }
        }
    }
    return onFocusChanged { if (!it.isFocused) state.releaseKeyboardInput() }
        .onPreviewKeyEvent { event ->
            when (event.type) {
                KeyEventType.KeyUp -> state.updateKey(event.key, down = false)
                KeyEventType.KeyDown -> {
                    when (event.key) {
                        Key.Spacebar -> state.setLoopRunning(!state.isRunning)
                        in checkpointKeys -> {
                            val slot = state.saveSlots[checkpointKeys.indexOf(event.key)]
                            if (event.isShiftPressed) {
                                state.clearCheckpointModifierKeys()
                                scope.launch { state.loadSlot(slot) }
                            } else {
                                scope.launch { state.saveSlot(slot) }
                            }
                        }
                        Key.F5 -> scope.launch { state.saveQuickState() }
                        Key.Grave -> scope.launch { state.reloadLastCheckpoint() }
                        else -> return@onPreviewKeyEvent state.updateKey(event.key, down = true)
                    }
                    true
                }
                else -> false
            }
        }
        .focusable()
}
