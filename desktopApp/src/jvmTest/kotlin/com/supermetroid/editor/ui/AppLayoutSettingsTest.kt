package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.state.ToggleableState
import com.supermetroid.editor.ai.AiConversationStore
import com.supermetroid.editor.ai.AiCredentialStore
import com.supermetroid.editor.data.AppSettings
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.io.File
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
        assertTrue(settings.roomEditorCrispMetadata)
        assertTrue(settings.roomEditorShowItemsInToolbar)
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

    @Test fun `bitmap metadata preference round trips without affecting overlay selection`() {
        val settings = AppSettings(roomEditorCrispMetadata = false,
            roomEditorShowItemsInToolbar = false,
            roomEditorEnabledTileOverlays = listOf("SHOT_SUPER", "SCROLL_PLMS"))
        val restored = json.decodeFromString<AppSettings>(json.encodeToString(settings))
        assertFalse(restored.roomEditorCrispMetadata)
        assertFalse(restored.roomEditorShowItemsInToolbar)
        assertEquals(settings.roomEditorEnabledTileOverlays, restored.roomEditorEnabledTileOverlays)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun `metadata style control toggles both ways without writing on composition`() = runBlocking<Unit> {
        val crisp = mutableStateOf(true)
        var changes = 0
        withHeadlessComposeScene(Constraints.fixed(420, 180), content = {
            MaterialTheme {
                RoomMetadataStyleSetting(crisp.value, { crisp.value = it; changes++ }, FontSize.MEDIUM)
            }
        }) { scene, render ->
            fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
            fun checkbox() = scene.roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
                .single { it.config.contains(SemanticsProperties.ToggleableState) }
            assertEquals(0, changes)
            for ((state, enabled) in listOf(ToggleableState.Off to false, ToggleableState.On to true)) {
                assertTrue(checkbox().config[SemanticsActions.OnClick].action!!.invoke())
                render()
                assertEquals(enabled, crisp.value)
                assertEquals(state, checkbox().config[SemanticsProperties.ToggleableState])
            }
            assertEquals(2, changes)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `Settings close icon dismisses the popup`(@TempDir temporary: File) = runBlocking<Unit> {
        val visible = mutableStateOf(true)
        val emulator = EmulatorWorkspaceState()
        val ai = AiWorkspaceState(AiCredentialStore(temporary) { null }, AiConversationStore(temporary), emptyList())
        withHeadlessComposeScene(Constraints.fixed(600, 400), content = {
            MaterialTheme { if (visible.value) SettingsPopup({ visible.value = false }, emulator, ai) }
        }) { scene, render ->
            fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
            val close = scene.roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }.single {
                "Close settings" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            }.boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Press, close, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, close, button = PointerButton.Primary); render()
            assertFalse(visible.value)
        }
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
