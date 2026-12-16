package com.supermetroid.editor.emulator

import kotlin.test.*

class DoorArrivalMonitorTest {
    private val monitor = DoorArrivalMonitor()
    private val wram = ByteArray(0x2000)
    private var reads = 0

    private fun sample(state: Int, width: Int = 2, height: Int = 1) {
        wram[0x0998] = state.toByte()
        wram[0x07A9] = width.toByte()
        wram[0x07AB] = height.toByte()
        monitor.sample("rom", wram) { count ->
            reads++
            ByteArray(count) { it.toByte() }
        }
    }

    @Test fun `read one grid after transition and discard interrupted transitions`() {
        sample(6)
        sample(8)
        sample(9)
        sample(10)
        sample(11)
        assertEquals(0, reads)
        sample(8)
        val arrival = assertNotNull(monitor.last)
        assertEquals(listOf(0, 1), arrival.scrolls)
        sample(8)
        assertSame(arrival, monitor.last)
        sample(9)
        assertNull(monitor.last)
        monitor.reset()
        sample(8)
        assertNull(monitor.last)
        sample(11)
        sample(12)
        sample(8)
        assertNull(monitor.last)
        assertEquals(1, reads)
    }

    @Test fun `truncated snapshots and out of bounds dimensions never read extra memory`() {
        sample(10)
        monitor.sample("rom", ByteArray(32)) { error("unexpected read") }
        sample(8)
        assertNull(monitor.last)
        sample(9)
        sample(8, 10, 6)
        assertNull(assertNotNull(monitor.last).scrolls)
        sample(9)
        sample(8, 17, 1)
        assertNull(assertNotNull(monitor.last).scrolls)
        assertEquals(0, reads)
    }
}
