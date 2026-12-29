package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.headless.SmeditPatchCatalog
import com.supermetroid.editor.headless.SmeditPatchRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SteadyShotPatchTest {
    private fun bundle() = PatchRepository.loadBundledPatches().single { it.id == SteadyShotPatch.PATCH_ID }

    @Test fun `refresh preserves the order of current project resources`() {
        val patch = bundle()
        val before = patch.resources.toList()
        SteadyShotPatch.refreshBundleMetadata(patch, bundle())
        assertEquals(before, patch.resources)
    }

    @Test fun `default and configured damage words preserve the checked hooks and immutable bundle`() {
        val patch = bundle()
        val original = patch.writes.toList()
        assertEquals(125, SteadyShotPatch.writes(patch).single { it.offset == SteadyShotPatch.DAMAGE_PERCENT_PC }.bytes.let { it[0] or (it[1] shl 8) })
        for (percent in listOf(100, 137, 237, 1000)) {
            patch.configData = mutableMapOf("damage_percent" to percent, "show_in_pause" to 1)
            val writes = SteadyShotPatch.writes(patch)
            val config = writes.single { it.offset == SteadyShotPatch.DAMAGE_PERCENT_PC }
            assertEquals(listOf(percent and 255, percent ushr 8), config.bytes)
            assertEquals(listOf(255, 255), config.expectedBytes)
            assertEquals(original.filterNot { it.offset == config.offset }.map { it.bytes },
                writes.filterNot { it.offset == config.offset }.map { it.bytes })
            assertEquals(listOf(0xBD, 0x18, 0x0C, 0x48), writes.single { it.offset == 0x0839E6L }.expectedBytes)
        }
        assertEquals(original, patch.writes)
    }

    @Test fun `invalid damage settings fail instead of being clamped or ignored`() {
        for (config in listOf(mapOf("damage_percent" to 99), mapOf("damage_percent" to 1001),
            mapOf("damage_percent" to -1), mapOf("damage" to 250), mapOf("show_in_pause" to 2))) {
            assertFailsWith<IllegalArgumentException> { SteadyShotPatch.writes(bundle().apply { configData = config.toMutableMap() }) }
        }
        assertFailsWith<IllegalArgumentException> { SteadyShotPatch.writes(bundle().apply { configValue = 250 }) }
    }

    @Test fun `headless schema and legacy projects export the setting with current resource claims`() {
        val bundled = bundle()
        val field = SmeditPatchCatalog.configSchema("steady_shot")!!.fields.single { it.key == "damage_percent" }
        assertEquals(125, field.defaultValue)
        assertEquals(100, field.min)
        assertEquals(1000, field.max)
        val legacy = bundled.copy(enabled = true, configType = null, writes = mutableListOf(),
            resources = bundled.resources.filter { it.start != SteadyShotPatch.DAMAGE_PERCENT_PC.toInt() }
                .map { if (it.start == 0x09F800) it.copy(endInclusive = 0x09F88B) else it }.toMutableList())
        val project = SmEditProject("base.sfc", patches = mutableListOf(legacy))
        val result = SmeditBuildService().buildPatch(SmeditBuildRequest(patches = mapOf(
            "steady_shot" to SmeditPatchRequest(config = mapOf("damage_percent" to 237)),
            "overcharge" to SmeditPatchRequest(config = mapOf("damage_percent" to 275)),
        )), project)
        val writes = PatchRepository.parseIps(result.ipsPatchBytes)
        fun byteAt(pc: Long) = writes.single { pc >= it.offset && pc < it.offset + it.bytes.size }.let { it.bytes[(pc - it.offset).toInt()] }
        assertEquals(237, byteAt(SteadyShotPatch.DAMAGE_PERCENT_PC))
        assertEquals(0, byteAt(SteadyShotPatch.DAMAGE_PERCENT_PC + 1))
        val claims = result.report.writePlan!!.resources
        assertEquals(0x09F8FF, claims.single { it.label == "Steady Shot damage and pickup routines" }.endInclusive)
        assertEquals(0x09F900, claims.single { it.label == "Steady Shot damage percentage" }.start)
        assertTrue(result.ipsPatchBytes.isNotEmpty())
        assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(SmeditBuildRequest(patches = mapOf(
                "steady_shot" to SmeditPatchRequest(config = mapOf("damage_percent" to 1001)))))
        }
    }
}
