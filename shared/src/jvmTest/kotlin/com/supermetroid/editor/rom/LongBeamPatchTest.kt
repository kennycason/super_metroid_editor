package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.rom.LongBeamPatch.Mode
import com.supermetroid.editor.rom.LongBeamPatch.Slot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LongBeamPatchTest {
    @Test
    fun `all sixteen ownership states use the highest fixed range or sum bonuses`() {
        val fixed = settings(Mode.FIXED, listOf(128, 80, 220, 240))
        val stacking = settings(Mode.STACKING, listOf(30, 50, 70, 20))
        assertEquals(listOf(96, 128, 96, 128, 220, 220, 220, 220) + List(8) { 240 }, (0..15).map(fixed::range))
        val firstEight = listOf(96, 126, 146, 176, 166, 196, 216, 246)
        assertEquals(firstEight + firstEight.map { it + 20 }, (0..15).map(stacking::range))
    }

    @Test
    fun `vanilla overrides both modes and disabled upgrades are ignored`() {
        for (mode in Mode.entries) {
            val settings = settings(mode, listOf(128, 170, 200, 255), mapOf(
                Slot.LONGER.vanillaKey to 1, Slot.LONGEST.enabledKey to 0, Slot.ULTRA.vanillaKey to 1,
            ))
            val partialRange = if (mode == Mode.FIXED) 128 else 224
            assertEquals(listOf(96, partialRange, null, null, 96, partialRange, null, null) + List(8) { null }, (0..15).map(settings::range))
        }
    }

    @Test
    fun `legacy projects keep the first pickup while fixed and stacking defaults support three upgrades`() {
        val patch = SmPatch(LongBeamPatch.PATCH_ID, "Long Beam", configData = mutableMapOf(LongBeamPatch.RANGE_PIXELS to 56))
        val legacy = LongBeamPatch.settings(patch)
        assertEquals(listOf(Slot.LONG), legacy.upgrades.filter { it.enabled }.map { it.slot })
        assertEquals(56, legacy.range(0))
        assertEquals(null, legacy.range(1))

        patch.configData!![Slot.LONGER.enabledKey] = 1
        patch.configData!![Slot.LONGEST.enabledKey] = 1
        assertEquals(listOf(56, 128, 192, 192, null, null, null, null), (0..7).map(LongBeamPatch.settings(patch)::range))
        patch.configData!![LongBeamPatch.MODE_KEY] = Mode.STACKING.ordinal
        assertEquals(206, LongBeamPatch.settings(patch).range(7))
    }

    @Test
    fun `serialized legacy payloads refresh without losing author settings or compatibility claims`() {
        val bundled = bundle()
        assertEquals(bundled.customItems, LongBeamPatch.settings(bundled).upgrades.map { it.item() })
        val oldTable = bundled.writes.single { it.offset == 0x027C00L }.let { it.copy(bytes = it.bytes.take(64)) }
        val legacy = bundled.copy(
            enabled = true,
            writes = mutableListOf(oldTable),
            customItems = bundled.customItems.take(3).toMutableList(),
            configData = mutableMapOf(LongBeamPatch.RANGE_PIXELS to 72),
            compatibleRomHashes = bundled.compatibleRomHashes.toMutableList(),
            resources = mutableListOf(),
        )
        LongBeamPatch.upgradeLegacyBundle(legacy, bundled)
        assertEquals(4, legacy.customItems.size)
        assertEquals(bundled.resources, legacy.resources)
        assertEquals(bundled.compatibleRomHashes, legacy.compatibleRomHashes)
        assertEquals(true, legacy.enabled)
        assertEquals(72, LongBeamPatch.settings(legacy).startingPixels)
        assertEquals(listOf(0, 72, 0, 0), LongBeamPatch.writes(legacy).single { it.offset == 0x027C00L }.bytes.take(4))
    }

    @Test
    fun `existing four tier projects refresh equipment code and keep their settings`() {
        val bundled = bundle()
        val old = bundled.copy(
            writes = bundled.writes.filter { it.offset != 0x01DC00L }.map { write ->
                if (write.offset == 0x027AC0L) write.copy(bytes = List(write.bytes.size) { 0 }) else write
            }.toMutableList(),
            configData = mutableMapOf(LongBeamPatch.RANGE_PIXELS to 72, "show_in_pause" to 1),
            longBeamNames = mapOf(Slot.LONG.id to "Blue Beam"),
        )
        LongBeamPatch.upgradeLegacyBundle(old, bundled)
        assertEquals(bundled.writes.single { it.offset == 0x027AC0L }, old.writes.single { it.offset == 0x027AC0L })
        assertEquals(bundled.writes.single { it.offset == 0x01DC00L }, old.writes.single { it.offset == 0x01DC00L })
        assertEquals("Blue Beam", LongBeamPatch.settings(old).upgrades.first().name)
        assertEquals(72, LongBeamPatch.settings(old).startingPixels)
        assertTrue(BeamInventoryPatch.showsInPause(old))
    }

    @Test
    fun `the largest stacked range has a carry word and custom names fit the message tilemap`() {
        val patch = bundle().apply {
            configData = inputs(Mode.STACKING, List(4) { 255 }, mapOf(LongBeamPatch.RANGE_PIXELS to 255))
            longBeamNames = mapOf(Slot.LONGER.id to "Blue Long-Beam")
        }
        val writes = LongBeamPatch.writes(patch)
        val maxRow = writes.single { it.offset == 0x027C00L }.bytes.takeLast(8)
        assertEquals(listOf(0, 251, 4, 0, 119, 133, 3, 0), maxRow)
        val message = writes.single { it.offset == 0x029F00L }.bytes.map(Int::toByte).toByteArray()
        assertEquals("BLUE LONG-BEAM", TextData.decodeUiMessage(message, 0))
        patch.longBeamNames = mapOf(Slot.LONGER.id to "This name is much too long")
        assertFailsWith<IllegalArgumentException> { LongBeamPatch.writes(patch) }
    }

    @Test
    fun `custom colors generate separate graphics while leaving both white letters intact`() {
        val patch = bundle().apply {
            configData = mutableMapOf(Slot.LONG.colorKey to 0x001F, Slot.LONGER.colorKey to 0x7C00)
        }
        val writes = LongBeamPatch.writes(patch)
        val red = writes.single { it.offset == 0x04FA00L }
        val blue = writes.single { it.offset == 0x04FB00L }
        val source = patch.writes.single { it.offset == 0x04F600L }.bytes.map(Int::toByte).toByteArray()
        assertEquals(List(256) { 0xFF }, red.expectedBytes)
        assertNotEquals(red.bytes, blue.bytes)
        assertEquals(listOf(0x00, 0xFA), writes.single { it.offset == 0x027A00L }.bytes.subList(14, 16))
        assertEquals(listOf(0x00, 0xFB), writes.single { it.offset == 0x027C80L }.bytes.subList(14, 16))
        val decoder = TileDecoder()
        for (art in listOf(red, blue)) {
            val custom = art.bytes.map(Int::toByte).toByteArray()
            for (offset in 0 until 256 step 32) {
                val before = decoder.decode4bppTileIndices(source, offset)
                val after = decoder.decode4bppTileIndices(custom, offset)
                assertEquals(before.indices.filter { before[it] == 10 }, after.indices.filter { after[it] == 10 })
                assertEquals(before.indices.filter { before[it] == 0 }, after.indices.filter { after[it] == 0 })
            }
        }
        val preset = bundle()
        patch.configData!![Slot.LONG.colorKey] = LongBeamPatch.PRESET_COLOR
        patch.configData!![Slot.LONGER.colorKey] = LongBeamPatch.PRESET_COLOR
        assertEquals(LongBeamPatch.writes(preset), LongBeamPatch.writes(patch))
    }

    private fun settings(mode: Mode, pixels: List<Int>, overrides: Map<String, Int> = emptyMap()) =
        LongBeamPatch.settings(SmPatch(LongBeamPatch.PATCH_ID, "Long Beam", configData = inputs(mode, pixels, overrides)))

    private fun inputs(mode: Mode, pixels: List<Int>, overrides: Map<String, Int>) = buildMap {
        put(LongBeamPatch.MODE_KEY, mode.ordinal)
        for (slot in Slot.entries) {
            put(slot.enabledKey, 1)
            put(slot.vanillaKey, 0)
            put(slot.pixelsKey, pixels[slot.ordinal])
        }
        putAll(overrides)
    }.toMutableMap()

    private fun bundle() = PatchRepository.loadBundledPatches().single { it.id == LongBeamPatch.PATCH_ID }
}
