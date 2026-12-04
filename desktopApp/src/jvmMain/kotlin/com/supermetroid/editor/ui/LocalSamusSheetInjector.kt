package com.supermetroid.editor.ui

import com.supermetroid.editor.data.CommunitySamusInjectionArtifact
import com.supermetroid.editor.data.VANILLA_JU_SHA256
import com.supermetroid.editor.rom.CommunitySamusSourceCodec
import com.supermetroid.editor.rom.RomConstants
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/** Generates the same portable IPS payload used by the catalog, using a private PNG as input. */
internal class LocalSamusSheetInjector(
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

        val archive = readInjectorArchive()
        val workspace = Files.createTempDirectory("smedit-samus-").toFile()
        try {
            val tool = extractInjector(archive, workspace)
            val source = File(workspace, "samus.png").apply { writeBytes(png) }
            val input = File(workspace, "base.sfc").apply { writeBytes(base) }
            val output = File(workspace, "injected.sfc")
            runInjector(python, tool, source, input, output)
            require(output.length() == RomConstants.EXPANDED_ROM_SIZE.toLong()) {
                "SpriteSomething did not produce the expected 4 MiB ROM."
            }
            val injected = output.readBytes()
            // The desktop exporter's Spider Ball support shares this exact pose routine.
            require(injected.copyOfRange(0x0881A9, 0x0881AD).contentEquals(SHARED_POSE_ROUTINE)) {
                "SpriteSomething output is missing the expanded Samus pose routine."
            }
            val ips = buildIpsPatch(base, injected)
            return CommunitySamusInjectionArtifact(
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
        } finally {
            workspace.deleteRecursively()
        }
    }

    private fun readInjectorArchive(): ByteArray {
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

    private fun extractInjector(archive: ByteArray, workspace: File): File {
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

    private fun runInjector(python: String, tool: File, source: File, input: File, output: File) {
        val log = File(output.parentFile, "injector.log")
        val process = try {
            ProcessBuilder(
                python, "SpriteSomething.py", "--cli=1", "--mode=inject-new",
                "--sprite=${source.absolutePath}", "--src-filename=${input.absolutePath}",
                "--dest-filename=${output.absolutePath}",
            ).directory(tool).redirectErrorStream(true).redirectOutput(log).start()
        } catch (problem: IOException) {
            throw IOException("Could not start Python 3 using '$python'. Choose the full path to your Python executable.", problem)
        }
        try {
            process.outputStream.close()
            check(process.waitFor(60, TimeUnit.SECONDS)) { "SpriteSomething timed out while preparing the sheet." }
            if (process.exitValue() != 0 || !output.isFile) {
                val lines = RandomAccessFile(log, "r").use { reader ->
                    val tail = ByteArray(minOf(reader.length(), 4096).toInt())
                    reader.seek(reader.length() - tail.size)
                    reader.readFully(tail)
                    tail.decodeToString().lineSequence().filter { it.isNotBlank() }.toList()
                }
                val detail = lines.firstOrNull { "No module named" in it } ?: lines.lastOrNull()
                error("SpriteSomething could not prepare the sheet${detail?.let { ": $it" }.orEmpty()}")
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
    }
}
