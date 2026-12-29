package com.supermetroid.editor.data

import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProjectHistoryTest {
    @Test
    fun `ten distinct project paths survive restarts and read-only ROM sessions`() {
        val root = Files.createTempDirectory("project-history").toFile()
        val prefs = Preferences.userRoot().node("smedit-history-test-" + UUID.randomUUID())
        try {
            val files = (1..11).map { index ->
                File(root, "Folder $index/Sandbox.smedit").apply { parentFile.mkdirs(); createNewFile() }
            }
            val history = ProjectHistory(prefs)
            files.forEach(history::record)
            assertEquals(files.reversed().take(10), history.recentProjects())
            history.record(File(root, "./Folder 2/Sandbox.smedit"))
            history.record(File(root, "base.sfc"))
            val reopened = ProjectHistory(prefs)
            assertEquals(files[1].path, reopened.lastProjectPath())
            val expected = listOf(files[1]) + files.reversed().take(9)
            assertEquals(expected, reopened.recentProjects())
            reopened.clearLastProject()
            assertNull(history.lastProjectPath())
            files[1].delete()
            assertEquals(expected.drop(1), history.recentProjects())
            files[1].createNewFile()
            assertEquals(expected, history.recentProjects())
        } finally {
            prefs.removeNode()
            root.deleteRecursively()
        }
    }
}
