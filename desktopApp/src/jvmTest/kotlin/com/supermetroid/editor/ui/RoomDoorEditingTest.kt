package com.supermetroid.editor.ui

import kotlin.test.*

class RoomDoorEditingTest {
    @Test fun `shift only higher door indices while preserving the upper flag and non-door BTS`() {
        val bts = listOf(0, 2, 0x83, 0x84)
        val shifts = planDoorwayShifts(1, 4, 1, { x, _ -> if (x == 3) 0x8000 else 0x9FFF }, { x, _ -> bts[x] })
        assertEquals(listOf(DoorwayShift(1, 0, 1), DoorwayShift(2, 0, 0x82)), shifts)
    }

    @Test fun `a reference at the end of the grid blocks all shifts`() {
        val bts = listOf(2, 0x81, 3, 1)
        val problem = assertFailsWith<IllegalArgumentException> {
            planDoorwayShifts(1, 2, 2, { _, _ -> 0x9000 }, { x, y -> bts[y * 2 + x] })
        }
        assertTrue("2 doorway tile(s)" in problem.message.orEmpty())
    }
}
