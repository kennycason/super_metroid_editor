package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PickupAppearance
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.headless.SmeditPatchRequest
import kotlin.test.*

class PatchPickupsTest {
    private fun patches() = PatchRepository.loadBundledPatches().filter { PatchPickups.forPatch(it).isNotEmpty() }

    @Test fun `switches only offer enabled visible variants and preserve custom tier names`() {
        val bundles = patches()
        assertTrue(ShotSwitch.customPickups(bundles).isEmpty())
        val longBeam = bundles.single { it.id == LongBeamPatch.PATCH_ID }.apply {
            enabled = true
            longBeamNames = mapOf("long_beam" to "Range Up")
        }
        val rewards = ShotSwitch.customPickups(bundles)
        assertEquals(mapOf(LongBeamPatch.Slot.LONG.plm to "Range Up"), rewards)
        val item = RomParser.PlmEntry(rewards.keys.single(), 3, 4, 0x1FF)
        for (id in listOf(item.id + 4, item.id + 8, LongBeamPatch.Slot.LONGER.plm, 0xF300)) {
            assertFalse(ShotSwitch.isTarget(item.copy(id = id), rewards))
        }
        assertFalse(ShotSwitch.isTarget(item.copy(param = 512), rewards))
        val button = ShotSwitch.create(1, 2, item, custom = rewards)
        longBeam.enabled = false
        assertFailsWith<IllegalArgumentException> {
            ShotSwitch.validate(listOf(item, button), 16, 16, "Room", ShotSwitch.customPickups(bundles))
        }
    }

    @Test fun `every bundled Visible pickup compiles as a dormant reward and decodes with its original flag`() {
        val base = TestRomHelper.requireRomBytes()
        val service = SmeditBuildService()
        for (patch in patches()) {
            val config = if (patch.id == LongBeamPatch.PATCH_ID)
                LongBeamPatch.Slot.entries.associate { it.enabledKey to 1 } else emptyMap()
            val rewards = ShotSwitch.customPickups(listOf(patch.copy(enabled = true, configData = config.toMutableMap())))
            assertEquals(PatchPickups.forPatch(patch).size, rewards.size, patch.id)
            // Legacy saves can omit the bundled item definitions. Hydrate only the build copy.
            if (patch.id == "bundled_hyper_beam_item") patch.customItems.clear()
            val project = SmEditProject("base.sfc", patches = mutableListOf(patch))
            val room = project.getOrCreateRoom(0x91F8)
            val entries = rewards.keys.flatMapIndexed { i, id ->
                val item = RomParser.PlmEntry(id, 62 + i, 70, 0x100 + i)
                val button = ShotSwitch.create(62 + i, 72, item, trigger = ShotSwitch.Trigger.entries[i % 3], custom = rewards)
                listOf(button, item)
            }
            room.plmChanges += entries.map { it.change("add") }
            val request = SmeditBuildRequest(patches = mapOf(patch.id to SmeditPatchRequest(config = config)))
            val built = RomParser(service.build(base, request, project).romBytes)
            for (state in built.parseRoomStatesWithData(0x91F8)) {
                assertTrue(built.parsePlmSet(state.plmSetPtr).containsAll(entries), patch.id)
                val raw = built.parsePlmSet(state.plmSetPtr, decodeGreyDoors = false)
                for (entry in entries) {
                    val compiled = raw.single { it.x == entry.x && it.y == entry.y }
                    assertTrue(ShotSwitch.isCompiled(built, compiled.id), patch.id)
                    assertEquals(entry.param, compiled.param)
                }
            }
            assertFalse(patch.enabled, "Request overrides must stay out of the project")
            if (patch.id == "bundled_hyper_beam_item") assertTrue(patch.customItems.isEmpty())
        }
    }

    @Test fun `every bundled pickup has two lossless frames and its current fanfare by default`() {
        val decoder = TileDecoder()
        val bundles = patches()
        assertEquals(9, bundles.size)
        for (patch in bundles) for (item in PatchPickups.forPatch(patch)) {
            val bytes = PatchPickups.defaultGraphics(patch, item)
            val pixels = PickupSprite.pixels(bytes)
            assertEquals(bytes, PickupSprite.encode(bytes, pixels), item.id)
            val before = PatchPickups.writes(patch)
            val message = before.single { it.offset == item.messagePc }
            assertEquals(LongBeamPatch.pickupMessage(item.defaultFanfare(patch)), message.bytes.take(64))
            // Give the same coordinate in each frame different colors, in different quadrants.
            pixels[0] = PickupSprite.palette[1]
            pixels[15 * 32 + 31] = PickupSprite.palette[8]
            val art = PickupSprite.encode(bytes, pixels)
            val raw = art.map(Int::toByte).toByteArray()
            assertEquals(1, decoder.decode4bppTileIndices(raw, 0)[0])
            assertEquals(8, decoder.decode4bppTileIndices(raw, 7 * 32)[63])
            val changed = patch.copy(pickupAppearance = mapOf(item.id to PickupAppearance("Focus Beam", graphics = art)))
            val after = PatchPickups.writes(changed)
            assertEquals(art, after.single { it.offset == item.graphicsPc }.bytes)
            val newMessage = after.single { it.offset == item.messagePc }.bytes
            assertEquals(LongBeamPatch.pickupMessage("Focus Beam"), newMessage.take(64))
            assertEquals(message.bytes.drop(64), newMessage.drop(64), "Preserve Beam Ammo refill text")
            assertEquals(before, PatchPickups.writes(patch))
        }
    }

    @Test fun `explicit default inventory names keep their native artwork`() {
        for (patch in patches()) {
            val names = PatchPickups.forPatch(patch).mapNotNull { item ->
                item.inventory?.let { item.id to PickupAppearance(inventoryName = it.lowercase()) }
            }.toMap()
            val before = PatchPickups.writes(patch)
            patch.pickupAppearance = names
            assertEquals(before, PatchPickups.writes(patch), patch.id)
        }
    }

    @Test fun `headless fanfare override preserves existing project pixels and inventory name`() {
        val patch = patches().single { it.id == "bundled_overcharge" }
        val art = List(256) { 84 }
        patch.pickupAppearance = mapOf("overcharge" to PickupAppearance(inventoryName = "FOCUS", graphics = art))
        val project = SmEditProject("base.sfc", patches = mutableListOf(patch))
        val request = SmeditBuildRequest(patches = mapOf("overcharge" to SmeditPatchRequest(config = mapOf("show_in_pause" to 1),
            pickupAppearance = mapOf("overcharge" to PickupAppearance(fanfareText = "Focus Beam")))))
        val rom = SmeditBuildService().build(TestRomHelper.requireRomParser().getRomData(), request, project).romBytes
        assertEquals(art, rom.copyOfRange(0x4F300, 0x4F400).map { it.toInt() and 255 })
        assertEquals(LongBeamPatch.pickupMessage("Focus Beam"), rom.copyOfRange(0x2A040, 0x2A080).map { it.toInt() and 255 })
        val tile = ((rom[0x1DB16].toInt() and 255) or (rom[0x1DB17].toInt() shl 8)) and 0x3FF
        val pc = 0x1B0000 + tile * 32
        assertEquals(PickupLabelFont.tiles("FOCUS", 4).first(), rom.copyOfRange(pc, pc + 32).map { it.toInt() and 255 })
        assertNull(patch.pickupAppearance.getValue("overcharge").fanfareText)
    }

    @Test fun `long beam tiers sharing a preset get private pixels in every PLM variant`() {
        val patch = patches().single { it.id == LongBeamPatch.PATCH_ID }
        val first = LongBeamPatch.Slot.LONG
        val second = LongBeamPatch.Slot.LONGER
        patch.configData = mutableMapOf(second.paletteKey to first.palette.ordinal, second.enabledKey to 1)
        patch.longBeamNames = mapOf(first.id to "Range Up")
        patch.pickupAppearance = mapOf(first.id to PickupAppearance(graphics = List(256) { 42 }))
        val writes = PatchPickups.writes(patch)
        for ((slot, expected) in listOf(first to 0xFA00, second to 0xF600)) {
            val block = writes.single { it.offset == 0x20000L + (slot.plm and 0x7FFF) }.bytes
            for (variant in 0..2) {
                val script = word(block, 2 + variant * 4) - slot.plm
                assertEquals(0x8764, word(block, script))
                assertEquals(expected, word(block, script + 2))
            }
        }
        assertEquals(LongBeamPatch.pickupMessage("Range Up"), writes.single { it.offset == 0x29EC0L }.bytes)
    }

    @Test fun `all eight weapons rows plus Spider and Hyper get independent tiles in a ROM build`() {
        val bundles = patches().filterNot { it.id.endsWith("hold_aim_down") }
        val request = SmeditBuildRequest(patches = bundles.associate { patch ->
            val items = PatchPickups.forPatch(patch)
            val names = items.filter { it.inventory != null }.associate { item ->
                item.id to PickupAppearance(inventoryName = item.weaponsRow?.let { "BEAM $it-Z" } ?: "TEST")
            }
            val config = buildMap {
                if (items.any { it.weaponsRow != null }) put(BeamInventoryPatch.SHOW_IN_PAUSE, 1)
                if (patch.id == LongBeamPatch.PATCH_ID) LongBeamPatch.Slot.entries.forEach { put(it.enabledKey, 1) }
            }
            patch.id to SmeditPatchRequest(config = config, pickupAppearance = names)
        })
        val base = TestRomHelper.requireRomParser().getRomData()
        val rom = SmeditBuildService().build(base, request).romBytes
        val owned = mutableSetOf<Int>()
        fun verifyRow(address: Int, name: String) {
            val bytes = rom.copyOfRange(address, address + 10).map { it.toInt() and 255 }
            assertEquals(0x08FF, word(bytes, 0))
            val tiles = PickupLabelFont.tiles(name, 4)
            for (i in 0..3) {
                val tile = word(bytes, i * 2 + 2) and 0x3FF
                assertTrue(owned.add(tile), "Independent row at $address")
                val pc = 0x1B0000 + tile * 32
                assertEquals(tiles[i], rom.copyOfRange(pc, pc + 32).map { it.toInt() and 255 })
            }
        }
        for (row in 0..7) verifyRow(0x1DB00 + row * 10, "BEAM $row-Z")
        verifyRow(0x14008, "TEST")
        val spider = PickupLabelFont.tiles("TEST", 8)
        assertEquals(spider.take(4).flatten(), rom.copyOfRange(0x1B47C0, 0x1B4840).map { it.toInt() and 255 })
        assertEquals(spider.drop(4).flatten(), rom.copyOfRange(0x1B4AE0, 0x1B4B60).map { it.toInt() and 255 })
        val invisible = bundles.single { it.id == SteadyShotPatch.PATCH_ID }.apply {
            enabled = true
            pickupAppearance = mapOf("steady_shot" to PickupAppearance(inventoryName = "FOCUS"))
        }
        assertNull(BeamInventoryPatch.build(listOf(invisible)))
    }

    @Test fun `custom inventory art preserves every unedited row including shared charge tiles`() {
        val patches = patches().filter { PatchPickups.forPatch(it).any { item -> item.weaponsRow != null } }
        patches.forEach { it.enabled = true; it.configData = mutableMapOf(BeamInventoryPatch.SHOW_IN_PAUSE to 1) }
        val original = BeamInventoryPatch.build(patches)!!.writes.associate { it.offset to it.bytes }
        patches.single { it.id == "bundled_overcharge" }.pickupAppearance = mapOf("overcharge" to PickupAppearance(inventoryName = "FOCUS"))
        val custom = BeamInventoryPatch.build(patches)!!.writes.associate { it.offset to it.bytes }
        for (row in (0..7) - 2) {
            val label = original.getValue(0x1DB00).subList(row * 10, row * 10 + 10)
            assertEquals(label, custom.getValue(0x1DB00).subList(row * 10, row * 10 + 10))
            for (i in 1..4) {
                val pc = 0x1B0000L + (word(label, 2 * i) and 0x3FF) * 32
                assertEquals(original[pc], custom[pc])
            }
        }
        val raw = PickupLabelFont.tiles("A", 1).single().map(Int::toByte).toByteArray()
        assertEquals(listOf(11,11,10,11,11,11,11,11), TileDecoder().decode4bppTileIndices(raw).slice(16..23))
    }

    @Test fun `unsupported text or art fails before export`() {
        val patch = patches().single { it.id == "bundled_overcharge" }
        for (bad in listOf(PickupAppearance("x".repeat(20)), PickupAppearance(""),
            PickupAppearance(inventoryName = "TOO LONG!"), PickupAppearance(inventoryName = "♥"),
            PickupAppearance(graphics = listOf(16)), PickupAppearance(graphics = List(256) { 256 }))) {
            patch.pickupAppearance = mapOf("overcharge" to bad)
            assertFailsWith<IllegalArgumentException> { PatchPickups.writes(patch) }
        }
        patch.pickupAppearance = mapOf("typo" to PickupAppearance("Hello"))
        assertFailsWith<IllegalArgumentException> { PatchPickups.writes(patch) }
    }

    @Test fun `held Overcharge renders the native mature flare with the in-game flash palette`() {
        val parser = TestRomHelper.requireRomParser()
        val animation = assertNotNull(ProjectileSprites(parser).overchargeFlare())
        assertTrue(animation.loop)
        assertEquals(14, animation.frames.size)
        assertEquals(56, animation.totalTicks)
        val palette = RomVisualAssets.palette(parser, 0x9AFC00, 16).toSet()
        assertTrue(animation.frames.all { it.pixels.all(palette::contains) && it.pixels.any { color -> color != 0 } })
        assertFalse(animation.frames[0].pixels.contentEquals(animation.frames[1].pixels))
    }

    private fun word(bytes: List<Int>, i: Int) = bytes[i] or (bytes[i + 1] shl 8)
}
