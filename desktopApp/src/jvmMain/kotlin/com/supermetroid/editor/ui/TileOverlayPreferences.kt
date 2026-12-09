package com.supermetroid.editor.ui

import androidx.compose.runtime.mutableStateMapOf
import com.supermetroid.editor.data.AppConfig

private const val HIDE_LAYER1_SETTING = "HIDE_LAYER1"

/** View preferences, never room/project edits. Persist each click, not each composition. */
internal class TileOverlayPreferences(
    initial: List<String>? = AppConfig.load().roomEditorEnabledTileOverlays,
    private val persist: (List<String>) -> Unit = { enabled ->
        AppConfig.update { copy(roomEditorEnabledTileOverlays = enabled) }
    },
) {
    private val selected = initial?.toSet()
    private val state = mutableStateMapOf(*TileOverlay.entries.map { overlay ->
        val enabled = if (overlay == TileOverlay.LAYER1) selected?.contains(HIDE_LAYER1_SETTING) != true
        else if (selected == null) overlay in DEFAULT_OVERLAYS
        else overlay.name in selected
        overlay to enabled
    }.toTypedArray())
    val toggles: Map<TileOverlay, Boolean> get() = state

    fun toggle(overlay: TileOverlay) {
        state[overlay] = state[overlay] != true
        // Keep the saved visibility flag compatible with configs written before Layer 1 had a positive toggle.
        persist(buildList {
            TileOverlay.entries.filter { it != TileOverlay.LAYER1 && state[it] == true }.forEach { add(it.name) }
            if (state[TileOverlay.LAYER1] == false) add(HIDE_LAYER1_SETTING)
        })
    }

    private companion object {
        val DEFAULT_OVERLAYS = setOf(TileOverlay.ITEMS, TileOverlay.ENEMIES, TileOverlay.LAYER2, TileOverlay.LIQUID)
    }
}
