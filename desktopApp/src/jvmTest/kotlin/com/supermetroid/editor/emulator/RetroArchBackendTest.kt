package com.supermetroid.editor.emulator

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class RetroArchBackendTest {

    @Test
    fun `default path is platform-appropriate`() {
        val path = RetroArchBackend.defaultRetroArchPath()
        // Should return a non-null path on any supported platform
        val os = System.getProperty("os.name", "").lowercase()
        if (os.contains("mac") || os.contains("win") || os.contains("linux")) {
            assertNotNull(path)
        }
    }

    @Test
    fun `Windows checks cores beside the selected executable before the roaming profile`(@TempDir root: File) {
        val executable = root.resolve("Portable RetroArch/retroarch.exe")
        val appData = root.resolve("Roaming")
        val roaming = appData.resolve("RetroArch/cores/snes9x_libretro.dll")
        roaming.parentFile.mkdirs()
        roaming.createNewFile()
        assertEquals(roaming.path, RetroArchBackend.windowsSnesCore(executable, appData))
        val portable = executable.resolveSibling("cores/snes9x_libretro.dll")
        portable.parentFile.mkdirs()
        portable.createNewFile()
        assertEquals(portable.path, RetroArchBackend.windowsSnesCore(executable, appData))
    }

    @Test
    fun `Windows checks other installs for a stale default and respects a custom path`(@TempDir root: File) {
        val legacy = root.resolve("RetroArch-Win64")
        val installed = root.resolve("Program Files/RetroArch").apply { mkdirs() }
        val directories = listOf(legacy, installed)
        val previous = legacy.resolve("retroarch.exe")
        val actual = installed.resolve("retroarch.exe").apply { createNewFile() }
        assertEquals(actual.path, RetroArchBackend.windowsRetroArchPath(null, directories))
        assertEquals(actual.path, RetroArchBackend.windowsRetroArchPath(previous.path, directories))
        val custom = root.resolve("portable/retroarch.exe").path
        assertEquals(custom, RetroArchBackend.windowsRetroArchPath(custom, directories))
        legacy.mkdirs()
        previous.createNewFile()
        assertEquals(previous.path, RetroArchBackend.windowsRetroArchPath(null, directories))
    }

    @Test
    fun `backend starts disconnected`() {
        val backend = RetroArchBackend()
        assertEquals("retroarch", backend.name)
        assertFalse(backend.isConnected)
    }

    @Test
    fun `registry includes retroarch backend`() {
        val backends = EmulatorRegistry.availableBackends()
        assert(backends.contains("retroarch")) { "Expected 'retroarch' in available backends: $backends" }
        assert(backends.contains("libretro")) { "Expected 'libretro' in available backends: $backends" }
    }

    @Test
    fun `listStates returns empty for retroarch`() {
        val backend = RetroArchBackend()
        // listStates should work even when disconnected (returns empty)
        kotlinx.coroutines.runBlocking {
            val states = backend.listStates()
            assertEquals(0, states.size)
        }
    }
}
