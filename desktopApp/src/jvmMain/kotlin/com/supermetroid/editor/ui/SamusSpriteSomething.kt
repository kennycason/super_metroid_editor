package com.supermetroid.editor.ui

import com.supermetroid.editor.data.CommunitySamusInjectionArtifact
import com.supermetroid.editor.data.VANILLA_JU_SHA256
import com.supermetroid.editor.rom.CommunitySamusSourceCodec
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.SamusCommunitySheetDecoder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/** Runs the pinned SpriteSomething tool on temporary copies of the ROM and sheet. */
internal class SamusSpriteSomething(
    private val cacheDirectory: File = File(System.getProperty("user.home"), ".smedit/cache/community-samus"),
) {
    fun prepare(png: ByteArray, loadedRom: ByteArray, python: String): CommunitySamusInjectionArtifact {
        require(python.isNotBlank()) { "Enter a Python 3 command or the full path to its executable." }
        val base = when (loadedRom.size) {
            RomConstants.ROM_SIZE -> loadedRom
            RomConstants.ROM_SIZE_WITH_HEADER -> loadedRom.copyOfRange(RomConstants.SMC_HEADER_SIZE, loadedRom.size)
            else -> error("Preparing local Samus sheets requires a clean 3 MiB Super Metroid (JU) base ROM.")
        }
        require(CommunitySamusSourceCodec.sha256(base) == VANILLA_JU_SHA256) {
            "Preparing local Samus sheets requires a clean Super Metroid (JU) base ROM."
        }

        return withTool { workspace, tool ->
            val source = File(workspace, "samus.png").apply { writeBytes(png) }
            val input = File(workspace, "base.sfc").apply { writeBytes(base) }
            val output = File(workspace, "injected.sfc")
            runTool(
                python, tool, output, "prepare the sheet",
                "-c", RUN_INJECTOR, "SpriteSomething.py", "--cli=1", "--mode=inject-new",
                "--sprite=${source.absolutePath}", "--src-filename=${input.absolutePath}",
                "--dest-filename=${output.absolutePath}",
            )
            require(output.length() == RomConstants.EXPANDED_ROM_SIZE.toLong()) {
                "SpriteSomething did not produce the expected 4 MiB ROM."
            }
            val injected = output.readBytes()
            // The desktop exporter's Spider Ball support shares this exact pose routine.
            require(injected.copyOfRange(0x0881A9, 0x0881AD).contentEquals(SHARED_POSE_ROUTINE)) {
                "SpriteSomething output is missing the expanded Samus pose routine."
            }
            val ips = buildIpsPatch(base, injected)
            CommunitySamusInjectionArtifact(
                formatId = CommunitySamusInjectionArtifact.SPRITESOMETHING_IPS_V1,
                ipsBase64 = Base64.getEncoder().encodeToString(ips),
                sha256 = CommunitySamusSourceCodec.sha256(ips),
                baseRomSha256 = VANILLA_JU_SHA256,
                baseRomSize = base.size,
                outputRomSize = injected.size,
                providerRevision = REVISION,
                sourceSheetSha256 = CommunitySamusSourceCodec.sha256(png),
                sourceUrl = "https://github.com/Artheau/SpriteSomething/tree/$REVISION",
            )
        }
    }

    fun extract(loadedRom: ByteArray, python: String): ByteArray {
        require(python.isNotBlank()) { "Enter a Python 3 command or the full path to its executable." }
        return withTool { workspace, tool ->
            val input = File(workspace, "input.sfc").apply { writeBytes(loadedRom) }
            val output = File(workspace, "samus.png")
            runTool(
                python, tool, output, "extract Samus from this ROM",
                "-c", EXTRACT_SAMUS, input.absolutePath, output.absolutePath,
            )
            val bytes = output.readBytes()
            val validation = SamusCommunitySheetDecoder().decode(bytes, output.name)
            require(validation.isValid) {
                "Extracted PNG does not match the community sheet format: " +
                    validation.issues.filter { it.severity == SamusCommunitySheetDecoder.Severity.ERROR }
                        .joinToString { it.message }
            }
            bytes
        }
    }

    private fun <T> withTool(action: (workspace: File, tool: File) -> T): T {
        val archive = readToolArchive()
        val workspace = Files.createTempDirectory("smedit-samus-").toFile()
        try {
            return action(workspace, extractTool(archive, workspace))
        } finally {
            workspace.deleteRecursively()
        }
    }

    private fun readToolArchive(): ByteArray {
        val file = File(cacheDirectory, "SpriteSomething-$REVISION.zip")
        if (file.isFile && file.length() in 1..MAX_ARCHIVE_BYTES.toLong()) {
            val cached = file.readBytes()
            if (CommunitySamusSourceCodec.sha256(cached) == ARCHIVE_SHA256) return cached
        }
        val connection = URI.create(ARCHIVE_URL).toURL().openConnection().apply {
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        val downloaded = connection.getInputStream().use { it.readNBytes(MAX_ARCHIVE_BYTES + 1) }
        require(downloaded.size <= MAX_ARCHIVE_BYTES && CommunitySamusSourceCodec.sha256(downloaded) == ARCHIVE_SHA256) {
            "The SpriteSomething download did not match its pinned SHA-256."
        }
        cacheDirectory.mkdirs()
        writeBytesAtomically(file, downloaded)
        return downloaded
    }

    private fun extractTool(archive: ByteArray, workspace: File): File {
        val root = workspace.toPath().toAbsolutePath()
        ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val destination = root.resolve(entry.name).normalize()
                require(destination.startsWith(root)) { "Invalid SpriteSomething archive path." }
                if (entry.isDirectory) {
                    Files.createDirectories(destination)
                } else {
                    Files.createDirectories(destination.parent)
                    Files.copy(zip, destination)
                }
            }
        }
        return File(workspace, "SpriteSomething-$REVISION")
    }

    private fun runTool(python: String, tool: File, output: File, operation: String, vararg args: String) {
        val log = File(output.parentFile, "spritesomething.log")
        val process = try {
            ProcessBuilder(python, *args).directory(tool).redirectErrorStream(true).redirectOutput(log).start()
        } catch (problem: IOException) {
            throw IOException("Could not start Python 3 using '$python'. Choose the full path to your Python executable.", problem)
        }
        try {
            process.outputStream.close()
            check(process.waitFor(60, TimeUnit.SECONDS)) { "SpriteSomething timed out trying to $operation." }
            if (process.exitValue() != 0 || !output.isFile) {
                val lines = RandomAccessFile(log, "r").use { reader ->
                    val tail = ByteArray(minOf(reader.length(), 4096).toInt())
                    reader.seek(reader.length() - tail.size)
                    reader.readFully(tail)
                    tail.decodeToString().lineSequence().filter { it.isNotBlank() }.toList()
                }
                val detail = lines.firstOrNull { "No module named" in it } ?: lines.lastOrNull()
                error("SpriteSomething could not $operation${detail?.let { ": $it" }.orEmpty()}")
            }
        } finally {
            if (process.isAlive) process.destroyForcibly().waitFor(3, TimeUnit.SECONDS)
        }
    }

    companion object {
        // SpriteSomething submodule pinned by the existing Map Randomizer catalog provider.
        private const val REVISION = "8ae2179ed19c59778e7e102a42301c120e81eb65"
        private const val ARCHIVE_URL = "https://codeload.github.com/Artheau/SpriteSomething/zip/$REVISION"
        private const val ARCHIVE_SHA256 = "c5a8aafd2be8a236bbb185b76a003bcf4833e0dad5e2b07626e0a4839c94b125"
        private const val MAX_ARCHIVE_BYTES = 8 * 1024 * 1024
        private val SHARED_POSE_ROUTINE = byteArrayOf(0xA5.toByte(), 0x8B.toByte(), 0xF0.toByte(), 0x2E)

        // Pillow's low-level conversion in the pinned injector reads the palette
        // before recent Pillow versions have loaded it into the image core.
        private val RUN_INJECTOR = """
            import runpy
            import sys
            from PIL import Image

            putpalette = Image.Image.putpalette
            def putpalette_and_load(image, *args, **kwargs):
                putpalette(image, *args, **kwargs)
                image.load()
            Image.Image.putpalette = putpalette_and_load

            sys.argv = sys.argv[1:]
            runpy.run_path(sys.argv[0], run_name="__main__")
        """.trimIndent()

        // Open Super Metroid directly for renamed hacks. The pinned extractor
        // calls an unimplemented author lookup, which is only used for the stamp.
        private val EXTRACT_SAMUS = """
            import json
            import os
            import sys
            from source.meta.common import common
            from source.snes.metroid3.samus.sprite import Sprite

            class RomSprite(Sprite):
                def translate_author(self, rom):
                    return ""

            game_path = ["snes", "metroid3"]
            with open(common.get_resource(game_path + ["manifests"], "manifest.json")) as manifest:
                samus = json.load(manifest)["1"]
            sprite = RomSprite(sys.argv[1], samus, os.path.join(*game_path, "samus"), "")
            sprite.get_master_PNG_image().save(sys.argv[2], "PNG")
        """.trimIndent()
    }
}
