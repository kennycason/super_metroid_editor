package com.supermetroid.editor.data

import java.io.File
import java.util.prefs.Preferences

/** Machine-local ROM and project locations. */
object RomPreferences {
    private const val PREFS_KEY_ROM_PATH = "last_rom_path"
    private const val PREFS_KEY_PROJECT_PARENT = "new_project_parent"
    
    private val prefs: Preferences = Preferences.userNodeForPackage(RomPreferences::class.java)
    private val projects = ProjectHistory(prefs)
    
    fun getLastRomPath(): String? {
        val path = prefs.get(PREFS_KEY_ROM_PATH, null)
        return if (path != null && File(path).exists()) path else null
    }
    
    fun setLastRomPath(path: String) {
        prefs.put(PREFS_KEY_ROM_PATH, path)
    }

    fun getProjectParent(): File? = prefs.get(PREFS_KEY_PROJECT_PARENT, null)?.let(::File)?.takeIf { it.isDirectory }

    fun rememberProjectParent(parent: File) {
        if (parent.isDirectory && parent.absolutePath.length <= Preferences.MAX_VALUE_LENGTH) {
            prefs.put(PREFS_KEY_PROJECT_PARENT, parent.absolutePath)
        }
    }

    fun getLastProjectPath(): String? = projects.lastProjectPath()
    fun setLastProjectPath(path: String) = projects.record(File(path))
    fun clearLastProjectPath() = projects.clearLastProject()
    fun recentProjects(): List<File> = projects.recentProjects()
    
    fun clearLastRomPath() {
        prefs.remove(PREFS_KEY_ROM_PATH)
    }
}

/** Opening a read-only ROM clears the startup project but keeps the recent projects menu. */
internal class ProjectHistory(private val prefs: Preferences) {
    private val startupKey = "last_project_path"
    // One path per key keeps the preferences value limit independent of the list length.
    private val recentKeys = List(10) { "recent_project_$it" }

    fun lastProjectPath(): String? = prefs.get(startupKey, null)?.takeIf { File(it).isFile }

    fun clearLastProject() = prefs.remove(startupKey)

    private fun storedProjects(): List<File> = recentKeys.mapNotNull { prefs.get(it, null)?.let(::File) }

    // A disconnected drive may return later. Skip unavailable entries without forgetting them.
    fun recentProjects(): List<File> = storedProjects().filter { it.isFile }

    fun record(file: File) {
        val project = file.absoluteFile.normalize()
        if (!project.extension.equals("smedit", true) || project.path.length > Preferences.MAX_VALUE_LENGTH) return
        prefs.put(startupKey, project.path)
        val previous = storedProjects()
        val updated = (listOf(project) + previous).distinct().take(recentKeys.size)
        updated.forEachIndexed { i, entry ->
            if (entry != previous.getOrNull(i)) prefs.put(recentKeys[i], entry.path)
        }
    }
}
