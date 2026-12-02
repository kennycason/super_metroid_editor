package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.SamusSpriteDecoder
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class SamusTrackerStateTest {

    @Test
    fun `active equipment selects the live Samus suit palette`() {
        assertEquals(SamusSpriteDecoder.SuitType.POWER, samusSuitForEquippedItems(0))
        assertEquals(SamusSpriteDecoder.SuitType.VARIA, samusSuitForEquippedItems(0x0001))
        assertEquals(SamusSpriteDecoder.SuitType.GRAVITY, samusSuitForEquippedItems(0x0020))
        assertEquals(SamusSpriteDecoder.SuitType.GRAVITY, samusSuitForEquippedItems(0x0021))
    }

    @Test
    fun `live pose and frame render on the room overlay canvas`() {
        val parser = TestRomHelper.requireRomParser()
        val frame = renderSamusTrackerFrame(
            decoder = SamusSpriteDecoder(parser),
            state = SamusTrackerState(
                x = 128f,
                y = 96f,
                poseId = 0x09,
                animationFrame = 0,
                equippedItems = 0x0020,
            ),
        )

        assertNotNull(frame)
        assertEquals(96, frame!!.bitmap.width)
        assertEquals(96, frame.bitmap.height)
        assertEquals(48, frame.originX)
        assertEquals(56, frame.originY)
    }
}
