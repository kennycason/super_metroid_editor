package com.supermetroid.editor.data

import com.supermetroid.editor.util.EditorLog
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private fun env(name: String): String? {
    return System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }
}

private fun defaultNavExportDir(): String {
    val configured = env("SMEDIT_NAV_EXPORT_DIR")
    if (!configured.isNullOrEmpty()) return configured
    val cwd = File(System.getProperty("user.dir")).absoluteFile
    val editorDir = when {
        cwd.name == "super_metroid_editor" -> cwd
        File(cwd, "super_metroid_rl/super_metroid_editor").isDirectory ->
            File(cwd, "super_metroid_rl/super_metroid_editor")
        else -> cwd
    }
    return File(editorDir, "export/sm_nav").absolutePath
}

@Serializable
data class WindowConfig(
    val x: Int = -1,
    val y: Int = -1,
    val width: Int = 1400,
    val height: Int = 900,
)

@Serializable
data class AppSettings(
    val lastRomPath: String? = null,
    val window: WindowConfig = WindowConfig(),
    val lastRoomPerProject: Map<String, String> = emptyMap(),
    val emulatorBackend: String = "libretro",
    val emulatorNavExportDir: String = defaultNavExportDir(),
    val emulatorFollowLiveRoom: Boolean = true,
    val libretroCorePath: String? = null,
    val libretroAudioEnabled: Boolean = true,
    val retroArchPath: String? = null,
    val retroArchCorePath: String? = null,
    val retroArchNwaPort: Int = 55355,
    val theme: String = "DARK",
    val fontSize: String = "MEDIUM",
    /** App-wide opt-in for unfinished tools, such as room generation. */
    val experimentalEnabled: Boolean = false,
    val emulatorAudioVolume: Float = 1.0f,
    val emulatorAudioMuted: Boolean = false,
    val emulatorWindowWidth: Float = 512f,
    val emulatorWindowX: Float = 40f,
    val emulatorWindowY: Float = 40f,
    val patchFavoriteIds: List<String> = emptyList(),
    val patchFavoritesMigratedToGlobalConfig: Boolean = false,
    val roomEditorShowItemNames: Boolean = true,
    val roomEditorShowMetaNames: Boolean = true,
    /** Display-resolution annotations in the app; PNG exports retain native bitmap labels. */
    val roomEditorCrispMetadata: Boolean = true,
    val roomEditorHighlightItems: Boolean = true,
    val roomEditorShowEnemyNames: Boolean = true,
    val roomEditorShowFlatSlopeSurfaces: Boolean = true,
    val roomEditorShowItemsInToolbar: Boolean = true,
    /** Enabled overlay names. Null uses defaults. Layer 1 is visible unless HIDE_LAYER1 is present. */
    val roomEditorEnabledTileOverlays: List<String>? = null,
    /** Stable Rooms sidebar tab name; view preference, not project content. */
    val roomSidebarTab: String = "ROOM_INFO",
    val mainSidebarWidthDp: Float = 340f,
    val sidebarBottomPaneHeightDp: Float = 0f,
    val asmProblemsPaneHeightDp: Float = 180f,
    val hexEditorWindowX: Float = -1f,
    val hexEditorWindowY: Float = -1f,
    val hexEditorWindowWidth: Float = -1f,
    val hexEditorWindowHeight: Float = -1f,
    val hexEditorNavWidth: Float = -1f,
    /** AI preferences only. Provider credentials are stored separately from config.json. */
    val aiSelectedProvider: String? = null,
    /** Last provider-returned model selected by the user, keyed by stable provider id. */
    val aiSelectedModels: Map<String, String> = emptyMap(),
    /** Preferred credential source per provider. Secrets remain outside config.json. */
    val aiCredentialSources: Map<String, String> = emptyMap(),
    val aiWindowX: Float = -1f,
    val aiWindowY: Float = -1f,
    val aiWindowWidth: Float = -1f,
    val aiWindowHeight: Float = -1f,
)

object AppConfig {
    private val configDir = File(System.getProperty("user.home"), ".smedit")
    private val configFile = File(configDir, "config.json")
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    private var cached: AppSettings? = null

    private fun withEnvOverrides(settings: AppSettings): AppSettings {
        return settings.copy(
            emulatorBackend = env("SMEDIT_EMULATOR_BACKEND") ?: settings.emulatorBackend,
            emulatorNavExportDir = env("SMEDIT_NAV_EXPORT_DIR") ?: settings.emulatorNavExportDir,
        )
    }

    fun load(): AppSettings {
        cached?.let { return it }
        if (!configFile.exists()) {
            val defaults = withEnvOverrides(AppSettings())
            cached = defaults
            return defaults
        }
        return try {
            val settings = withEnvOverrides(json.decodeFromString<AppSettings>(configFile.readText()))
            cached = settings
            settings
        } catch (e: Exception) {
            EditorLog.error(e, "[Config] Failed to read config: ${e.message}")
            val defaults = withEnvOverrides(AppSettings())
            cached = defaults
            defaults
        }
    }

    fun save(settings: AppSettings) {
        cached = settings
        try {
            configDir.mkdirs()
            configFile.writeText(json.encodeToString(settings))
        } catch (e: Exception) {
            EditorLog.error(e, "[Config] Failed to write config: ${e.message}")
        }
    }

    fun update(block: AppSettings.() -> AppSettings) {
        save(block(load()))
    }
}
