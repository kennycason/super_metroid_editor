package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.SamusSpriteDecoder
import com.supermetroid.editor.rom.SamusCommunityAnimationCatalog
import com.supermetroid.editor.rom.SamusCommunitySheetDecoder
import com.supermetroid.editor.rom.TestRomHelper
import java.awt.image.BufferedImage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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

    @Test
    fun `community poses render from the sheet at corrected Samus physics origins`() {
        val blank = BufferedImage(
            SamusCommunitySheetDecoder.FORMAT_WIDTH,
            SamusCommunitySheetDecoder.FORMAT_HEIGHT,
            BufferedImage.TYPE_INT_ARGB,
        )
        val decoded = SamusCommunitySheetDecoder()
            .decode(blank, "tracker-community-fixture.png")
            .sheet
        assertNotNull(decoded)
        val decodedSheet = decoded!!
        val communityColor = 0xFFBADA55.toInt()
        val visibleImages = setOf("stand_right", "crouch_right", "morphball_stand_right")
        val sheet = decodedSheet.copy(
            images = decodedSheet.images.mapValues { (name, image) ->
                if (name !in visibleImages) image else image.copy(
                    pixels = IntArray(image.width * image.height) { communityColor },
                    paletteIndices = null,
                    paletteInterval = null,
                )
            },
        )
        val renderer = CommunitySamusTrackerRenderer(
            sheet,
            SamusCommunityAnimationCatalog.loadBundled(),
        )
        val frame = renderer.render(
            SamusTrackerState(
                x = 128f,
                y = 96f,
                poseId = 0x01,
                animationFrame = 0,
                equippedItems = 0,
                spriteX = 130f,
                spriteY = 102f,
            ),
        )

        assertNotNull(frame)
        assertFalse(frame!!.usesSpriteOrigin)
        assertEquals(0, frame.anchorOffsetY)
        assertEquals(15, frame.originX)
        assertEquals(29, frame.originY)

        val crouch = renderer.render(SamusTrackerState(128f, 101f, 0x27, 0, 0))
        val morphBall = renderer.render(SamusTrackerState(128f, 110f, 0x1D, 0, 0))
        assertNotNull(crouch)
        assertNotNull(morphBall)
        assertEquals(-5, crouch!!.anchorOffsetY)
        assertEquals(-14, morphBall!!.anchorOffsetY)
    }
}
