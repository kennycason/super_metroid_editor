package com.supermetroid.editor.cli

import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.util.StagedOutputs
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CliOutputsTest {
    @TempDir lateinit var dir: File

    @Test fun `build rejects inputs aliases and duplicate destinations before publishing`() {
        val input = File(dir, "base.sfc").apply { writeText("private fixture") }
        val config = File(dir, "build.json").apply { writeText("{}") }
        val out = File(dir, "out.sfc")
        val link = Files.createLink(File(dir, "alias").toPath(), input.toPath()).toFile()
        for (collision in listOf(input, link, File(dir, "./base.sfc"), config, out)) {
            val args = listOf("--config", config.path, "--output", out.path, "--patch", collision.path)
            assertFailsWith<IllegalArgumentException> { cmdBuild(Json, input.path, args) }
            assertFalse(out.exists())
            assertEquals("private fixture", input.readText())
            assertEquals("{}", config.readText())
        }
        val original = SmEditProjectFormat.encode(SmEditProject(input.name))
        val project = File(dir, "test.smedit").apply { writeText(original) }
        config.writeText("""{"project":"test.smedit"}""")
        val failure = assertFailsWith<IllegalArgumentException> {
            cmdBuild(Json, null, listOf("--config", config.path, "--patch", out.path, "--report", project.path))
        }
        assertTrue("conflicts" in failure.message.orEmpty())
        assertEquals(original, project.readText())
    }

    @Test fun `patch-only build protects the project base even without an explicit ROM argument`() {
        val folder = File(dir, "project").apply { mkdirs() }
        val base = File(folder, "base.sfc").apply { writeText("original bytes") }
        File(folder, "test.smedit").writeText(SmEditProjectFormat.encode(SmEditProject(base.name)))
        val config = File(dir, "build.json").apply { writeText("""{"project":"project/test.smedit"}""") }
        val failure = assertFailsWith<IllegalArgumentException> {
            cmdBuild(Json, null, listOf("--config", config.path, "--patch", base.path))
        }
        assertTrue("conflicts" in failure.message.orEmpty())
        assertEquals("original bytes", base.readText())
    }

    @Test fun `file cannot also be a directory and report cannot overwrite patch`() {
        val patch = File(dir, "new.ips")
        val config = File(dir, "build.json").apply { writeText("{}") }
        for (report in listOf(patch, File(patch, "report.json"))) {
            assertFailsWith<IllegalArgumentException> {
                cmdBuild(Json, null, listOf("--config", config.path, "--patch", patch.path, "--report", report.path))
            }
            assertFalse(patch.exists())
        }
    }

    @Test fun `output aliases through a directory symlink are rejected before writing`() {
        org.junit.jupiter.api.Assumptions.assumeFalse(System.getProperty("os.name").startsWith("Windows"))
        val link = Files.createSymbolicLink(File(dir, "alias").toPath(), dir.toPath()).toFile()
        val target = File(dir, "new.ips")
        assertFailsWith<IllegalArgumentException> { StagedOutputs(emptyList(), listOf(target, File(link, target.name))) }
        assertFailsWith<IllegalArgumentException> { StagedOutputs(emptyList(), listOf(link)) }
        assertFalse(target.exists())
    }

    @Test fun `failure staging the last output leaves earlier files intact`() {
        val first = File(dir, "first").apply { writeText("old") }
        val last = File(dir, "last")
        assertFailsWith<IOException> {
            StagedOutputs(emptyList(), listOf(first, last)).publish { target, temp ->
                if (target == last) throw IOException("simulated failure")
                temp.writeText("new")
            }
        }
        assertEquals("old", first.readText())
        assertEquals(listOf(first), dir.listFiles()!!.toList())
    }

    @Test fun `a misspelled build field cannot quietly create an empty IPS`() {
        val config = File(dir, "build.json").apply { writeText("""{"patchess":{"higher_jump":{}}}""") }
        val ips = File(dir, "patch.ips")
        assertFailsWith<IllegalArgumentException> { cmdBuild(Json, null, listOf("--config", config.path, "--patch", ips.path)) }
        assertFalse(ips.exists())
    }

    @Test fun `build publishes distinct ROM IPS and report after the build succeeds`() {
        val input = File(dir, "base.sfc").apply { writeBytes(ByteArray(0x300000)) }
        val config = File(dir, "build.json").apply { writeText("{}") }
        val rom = File(dir, "build/out.sfc")
        val ips = File(dir, "build/out.ips")
        val report = File(dir, "report.json")
        cmdBuild(Json, input.path, listOf("--config", config.path, "-o", rom.path, "--patch", ips.path, "--report", report.path))
        assertContentEquals(input.readBytes(), rom.readBytes())
        assertEquals("PATCHEOF", ips.readText())
        assertTrue("changedBytes" in report.readText())
    }
}
