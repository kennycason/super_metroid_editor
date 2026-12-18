package com.supermetroid.editor.ui

import com.supermetroid.editor.data.AppSettings
import com.supermetroid.editor.data.SmEditProject
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlin.test.*

class RoomsSidebarStateTest {
    @Test fun `selected panel persists by name without modifying other preferences or saving on open`() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        var settings = json.decodeFromString<AppSettings>("{}").copy(fontSize = "LARGER", theme = "LIGHT")
        var writes = 0
        val state = RoomsSidebarState(settings.roomSidebarTab) { writes++; settings = settings.copy(roomSidebarTab = it) }
        assertEquals(RoomSidebarTab.ROOM_INFO, state.selectedTab)
        assertEquals(0, writes)
        state.select(RoomSidebarTab.ROUTING)
        state.select(RoomSidebarTab.ROUTING)
        assertEquals(1, writes)
        val saved = json.decodeFromString<AppSettings>(json.encodeToString(settings))
        val restored = RoomsSidebarState(saved.roomSidebarTab) { fail("Restoration must not write config") }
        assertEquals(RoomSidebarTab.ROUTING, restored.selectedTab)
        assertEquals("LARGER", saved.fontSize)
        assertEquals("LIGHT", saved.theme)
        assertEquals(RoomSidebarTab.ROOM_INFO, RoomsSidebarState("REMOVED_PANEL") {}.selectedTab)
        assertEquals(RoomSidebarTab.TILESET, RoomsSidebarState("TILESET") {}.selectedTab, "Explicit saved selections survive the reorder")
    }

    @Test fun `each sidebar viewport survives pane changes and has independent scroll state`() = runBlocking<Unit> {
        val state = RoomsSidebarState("ROOM_INFO") {}
        val info = state.verticalScroll(RoomSidebarTab.ROOM_INFO)
        val tiles = state.verticalScroll(RoomSidebarTab.TILESET)
        info.scrollTo(480)
        tiles.scrollTo(200)
        state.tilesetHorizontalScroll.scrollTo(64)
        state.select(RoomSidebarTab.TILESET)
        state.select(RoomSidebarTab.PATTERNS)
        state.select(RoomSidebarTab.ROOM_INFO)
        assertSame(info, state.verticalScroll(RoomSidebarTab.ROOM_INFO))
        assertEquals(480, info.value)
        assertEquals(200, tiles.value)
        assertEquals(64, state.tilesetHorizontalScroll.value)
        assertNotSame(info, state.verticalScroll(RoomSidebarTab.GENERATE))
        assertEquals(0, state.verticalScroll(RoomSidebarTab.PATTERNS).value)
    }

    @Test fun `routing choices survive tab changes and follow actual editor selection and project changes`() {
        val sidebar = RoomsSidebarState("ROUTING") {}
        val project = SmEditProject(romPath = "")
        sidebar.routing.followEditorSelection(project, 0x91F8)
        sidebar.routing.sourceRoomId.value = 0xA000 // Local browsing leaves the editor selection alone.
        sidebar.routing.destinationRoomId.value = 0xA100
        sidebar.select(RoomSidebarTab.TILESET)
        sidebar.select(RoomSidebarTab.ROUTING)
        sidebar.routing.followEditorSelection(project, 0x91F8)
        assertEquals(0xA000, sidebar.routing.sourceRoomId.value)
        assertEquals(0xA100, sidebar.routing.destinationRoomId.value)
        sidebar.routing.followEditorSelection(project, 0x92FD)
        assertEquals(0x92FD, sidebar.routing.sourceRoomId.value)
        assertEquals(0xA100, sidebar.routing.destinationRoomId.value)
        sidebar.routing.followEditorSelection(SmEditProject(romPath = ""), 0x91F8)
        assertEquals(0x91F8, sidebar.routing.sourceRoomId.value)
        assertNull(sidebar.routing.destinationRoomId.value)
    }
}
