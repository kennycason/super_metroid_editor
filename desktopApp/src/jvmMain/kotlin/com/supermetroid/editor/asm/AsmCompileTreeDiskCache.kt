package com.supermetroid.editor.asm

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

internal data class AsmCompileTreeCacheEntry(
    val rom: ByteArray,
    val output: List<String>,
    val symbols: ByteArray,
)

/** Disposable, content-addressed cache for complete Asar variants. A cache hit
 * still flows through every ownership/hook/composition validator; it only
 * replaces the deterministic Asar process that produced ROM + symbols. */
internal object AsmCompileTreeDiskCache {
    private const val MAGIC = 0x534D5443 // SMTC
    private const val VERSION = 1
    private const val MAX_FILE_BYTES = 128L * 1024 * 1024
    private const val MAX_ROM_BYTES = 5 * 1024 * 1024
    private const val MAX_SYMBOL_BYTES = 64 * 1024 * 1024
    private const val MAX_OUTPUT_LINES = 10_000
    private const val MAX_OUTPUT_BYTES = 16 * 1024 * 1024
    private const val MAX_STRING_BYTES = 256 * 1024
    private const val MAX_ENTRIES = 48
    private const val MAX_TOTAL_BYTES = 512L * 1024 * 1024
    private val KEY = Regex("[0-9a-f]{64}")
    private val touchedDirectories = linkedSetOf<File>()

    fun load(directory: File, key: String, expectedRomSize: Int): AsmCompileTreeCacheEntry? = runCatching {
        require(KEY.matches(key))
        remember(directory)
        val target = target(directory, key)
        require(directory.isDirectory && !Files.isSymbolicLink(directory.toPath()))
        require(target.isFile && !Files.isSymbolicLink(target.toPath()))
        require(target.length() in 1..MAX_FILE_BYTES)
        target.inputStream().buffered().use { compressed ->
            DataInputStream(GZIPInputStream(compressed)).use { input ->
                require(input.readInt() == MAGIC)
                require(input.readInt() == VERSION)
                require(input.readString() == key)
                val rom = input.readByteArray(MAX_ROM_BYTES)
                require(rom.size == expectedRomSize)
                val symbols = input.readByteArray(MAX_SYMBOL_BYTES)
                val lineCount = input.readInt()
                require(lineCount in 0..MAX_OUTPUT_LINES)
                var outputBytes = 0
                val output = List(lineCount) {
                    input.readString().also { line ->
                        outputBytes += line.toByteArray(Charsets.UTF_8).size
                        require(outputBytes <= MAX_OUTPUT_BYTES)
                    }
                }
                require(input.read() == -1)
                AsmCompileTreeCacheEntry(rom, output, symbols)
            }
        }.also { target.setLastModified(System.currentTimeMillis()) }
    }.getOrNull()

    fun store(directory: File, key: String, entry: AsmCompileTreeCacheEntry) {
        runCatching {
            require(KEY.matches(key))
            require(entry.rom.size in 1..MAX_ROM_BYTES)
            require(entry.symbols.size in 1..MAX_SYMBOL_BYTES)
            require(entry.output.size <= MAX_OUTPUT_LINES)
            require(entry.output.sumOf { it.toByteArray(Charsets.UTF_8).size } <= MAX_OUTPUT_BYTES)
            remember(directory)
            directory.mkdirs()
            require(!Files.isSymbolicLink(directory.toPath()))
            val target = target(directory, key)
            val temporary = File(directory, ".${target.name}.${UUID.randomUUID()}.tmp")
            try {
                DataOutputStream(FastGzipOutputStream(temporary.outputStream().buffered())).use { output ->
                    output.writeInt(MAGIC)
                    output.writeInt(VERSION)
                    output.writeString(key)
                    output.writeByteArray(entry.rom)
                    output.writeByteArray(entry.symbols)
                    output.writeInt(entry.output.size)
                    entry.output.forEach { line -> output.writeString(line) }
                }
                require(temporary.length() in 1..MAX_FILE_BYTES)
                moveAtomically(temporary, target)
            } finally {
                Files.deleteIfExists(temporary.toPath())
            }
            prune(directory, target)
        }
    }

    private fun target(directory: File, key: String): File = File(directory, "tree-$key.bin.gz").also {
        require(it.canonicalFile.parentFile == directory.canonicalFile)
    }

    @Synchronized
    private fun prune(directory: File, newest: File) {
        val files = directory.listFiles().orEmpty()
            .filter { it.isFile && it.name.matches(Regex("tree-[0-9a-f]{64}\\.bin\\.gz")) }
            .sortedWith(compareByDescending<File> { it == newest }.thenByDescending(File::lastModified))
        var retainedBytes = 0L
        files.forEachIndexed { index, file ->
            retainedBytes += file.length()
            if (index >= MAX_ENTRIES || retainedBytes > MAX_TOTAL_BYTES) file.delete()
        }
    }

    @Synchronized
    private fun remember(directory: File) {
        touchedDirectories += directory.absoluteFile.normalize()
    }

    @Synchronized
    internal fun clearForTests() {
        touchedDirectories.forEach { directory ->
            directory.listFiles().orEmpty()
                .filter { it.isFile && it.name.matches(Regex("tree-[0-9a-f]{64}\\.bin\\.gz")) }
                .forEach(File::delete)
        }
        touchedDirectories.clear()
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun DataOutputStream.writeString(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_STRING_BYTES)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readString(): String {
        val size = readInt()
        require(size in 0..MAX_STRING_BYTES)
        return ByteArray(size).also(::readFully).toString(Charsets.UTF_8)
    }

    private fun DataOutputStream.writeByteArray(value: ByteArray) {
        writeInt(value.size)
        write(value)
    }

    private fun DataInputStream.readByteArray(maxSize: Int): ByteArray {
        val size = readInt()
        require(size in 0..maxSize)
        return ByteArray(size).also(::readFully)
    }

    /** Cache compression favors build latency; the size cap still bounds disk use. */
    private class FastGzipOutputStream(output: OutputStream) : GZIPOutputStream(output) {
        init {
            def.setLevel(Deflater.BEST_SPEED)
        }
    }
}
