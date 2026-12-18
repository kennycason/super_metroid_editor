package com.supermetroid.editor.ui

import com.supermetroid.editor.data.AppSettings
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLayoutSettingsTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `legacy settings receive current layout defaults`() {
        val settings = json.decodeFromString<AppSettings>("{}")

        assertEquals(340f, settings.mainSidebarWidthDp)
        assertEquals(0f, settings.sidebarBottomPaneHeightDp)
        assertEquals(180f, settings.asmProblemsPaneHeightDp)
        assertEquals("ROOM_INFO", settings.roomSidebarTab)
        assertFalse(settings.experimentalEnabled)
    }

    @Test
    fun `sidebar layout dimensions survive settings round trip`() {
        val settings = AppSettings(
            mainSidebarWidthDp = 412f,
            sidebarBottomPaneHeightDp = 368f,
            asmProblemsPaneHeightDp = 246f,
        )

        val restored = json.decodeFromString<AppSettings>(json.encodeToString(settings))

        assertEquals(412f, restored.mainSidebarWidthDp)
        assertEquals(368f, restored.sidebarBottomPaneHeightDp)
        assertEquals(246f, restored.asmProblemsPaneHeightDp)
    }

    @Test
    fun `streaming preset is full hd`() {
        assertEquals(1920, STREAMING_WINDOW_WIDTH)
        assertEquals(1080, STREAMING_WINDOW_HEIGHT)
    }

    @Test fun `experimental opt in round trips and legacy selected tabs retain their names`() {
        val legacy = json.decodeFromString<AppSettings>("""{"roomSidebarTab":"GENERATE","fontSize":"LARGER"}""")
        assertFalse(legacy.experimentalEnabled)
        assertEquals("GENERATE", legacy.roomSidebarTab)
        val enabled = legacy.copy(experimentalEnabled = true)
        val restored = json.decodeFromString<AppSettings>(json.encodeToString(enabled))
        assertTrue(restored.experimentalEnabled)
        assertEquals("LARGER", restored.fontSize)
        assertEquals("GENERATE", restored.roomSidebarTab)
    }
}
