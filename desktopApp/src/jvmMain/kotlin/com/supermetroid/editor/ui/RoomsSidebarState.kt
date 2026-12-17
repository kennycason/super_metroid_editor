package com.supermetroid.editor.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supermetroid.editor.data.AppConfig

internal enum class RoomSidebarTab(val label: String) {
    ROOM_INFO("Info"), TILESET("Tileset"), PATTERNS("Patterns"), ROUTING("Routing"), GENERATE("Generate"),
}

internal fun visibleRoomSidebarTabs(experimentalEnabled: Boolean): List<RoomSidebarTab> =
    RoomSidebarTab.entries.filter { experimentalEnabled || it != RoomSidebarTab.GENERATE }

/** Owned above view/tab composition: returning from ASM must not reset a sidebar viewport. */
internal class RoomsSidebarState(
    initialTab: String = AppConfig.load().roomSidebarTab,
    private val persistTab: (String) -> Unit = { tab -> AppConfig.update { copy(roomSidebarTab = tab) } },
) {
    var selectedTab by mutableStateOf(RoomSidebarTab.entries.firstOrNull { it.name == initialTab } ?: RoomSidebarTab.ROOM_INFO)
        private set
    var libraryBackgroundPicker by mutableStateOf<LibraryBackgroundPicker?>(null)
    private val vertical = RoomSidebarTab.entries.associateWith { ScrollState(0) }
    val tilesetHorizontalScroll = ScrollState(0)
    val tilesetZoom = mutableStateOf(DEFAULT_TILESET_PREVIEW_ZOOM)
    val routing = RoomConnectionsState()
    fun verticalScroll(tab: RoomSidebarTab): ScrollState = vertical.getValue(tab)

    fun select(tab: RoomSidebarTab) {
        if (selectedTab == tab) return
        selectedTab = tab
        persistTab(tab.name)
    }
}
