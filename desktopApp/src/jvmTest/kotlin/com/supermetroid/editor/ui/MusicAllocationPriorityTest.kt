package com.supermetroid.editor.ui

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MusicAllocationPriorityTest {
    @Test fun `music preserves native level-data banks until general banks are exhausted`() {
        val priority = musicTransferBankPriority()
        val levelDataFallback = (0xC0..0xCE) + (0xE0..0xFF)
        val general = (0x80..0xFF).filterNot { it in levelDataFallback }

        assertEquals((0x80..0xFF).toSet(), priority.toSet())
        assertEquals(priority.size, priority.distinct().size)
        assertEquals(listOf(0xB8, 0x85, 0x83, 0x89), priority.take(4))
        assertTrue(general.maxOf(priority::indexOf) < levelDataFallback.minOf(priority::indexOf))
        assertTrue(priority.indexOf(0x89) < priority.indexOf(0xCE))
    }
}
