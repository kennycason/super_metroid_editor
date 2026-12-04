package com.supermetroid.editor.asm

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class AsmCompileTreeDiskCacheTest {
    @TempDir
    lateinit var temporary: File

    @Test
    fun `compile tree cache round trips complete verified variant inputs`() {
        val key = "ab".repeat(32)
        val directory = File(temporary, "trees")
        val expected = AsmCompileTreeCacheEntry(
            rom = ByteArray(0x8000) { (it and 0xFF).toByte() },
            output = listOf("assembled", "all labels resolved"),
            symbols = "[labels]\n80:8000 Start\n".toByteArray(),
        )

        AsmCompileTreeDiskCache.store(directory, key, expected)
        val restored = AsmCompileTreeDiskCache.load(directory, key, expected.rom.size)

        assertTrue(restored != null)
        assertContentEquals(expected.rom, restored.rom)
        assertEquals(expected.output, restored.output)
        assertContentEquals(expected.symbols, restored.symbols)
        AsmCompileTreeDiskCache.clearForTests()
    }

    @Test
    fun `corrupt or wrong sized compile tree cache is only a miss`() {
        val key = "cd".repeat(32)
        val directory = File(temporary, "trees")
        val entry = AsmCompileTreeCacheEntry(ByteArray(0x8000), emptyList(), byteArrayOf(1))
        AsmCompileTreeDiskCache.store(directory, key, entry)

        assertNull(AsmCompileTreeDiskCache.load(directory, key, 0x10000))
        File(directory, "tree-$key.bin.gz").writeText("not a cache")
        assertNull(AsmCompileTreeDiskCache.load(directory, key, entry.rom.size))
        AsmCompileTreeDiskCache.clearForTests()
    }
}
