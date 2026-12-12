package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.headless.SmeditPatchCatalog
import com.supermetroid.editor.headless.SmeditPatchRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GtCodePatchTest {
    @Test
    fun `bundled IPS matches the settings encoder at vanilla defaults`() {
        val patch = PatchRepository.loadBundledPatches().single { it.id == GtCodePatch.PATCH_ID }
        val writes = GtCodePatch.writes(patch)
        assertEquals(patch.writes, writes.map { it.copy(expectedBytes = null) })
        assertTrue(writes.all { it.expectedBytes?.size == it.bytes.size })
        assertEquals(GtCodePatch.PATCH_ID, SmeditPatchCatalog.configSchema("gt_code")?.patchId)
    }

    @Test
    fun `headless IPS encodes keep grant and remove alongside different capacities`() {
        val result = SmeditBuildService().buildPatch(request(mapOf(
            "energy" to 299,
            "reserve_energy" to -1,
            "varia_suit" to 2,
            "gravity_suit" to 2,
            "morph_ball" to 0,
            "screw_attack" to 1,
            "spazer" to 2,
            "ice_beam" to 0,
        )))
        val tableAddress = 0x157A80L
        val tableRecord = PatchRepository.parseIps(result.ipsPatchBytes).single { write ->
            tableAddress in write.offset until write.offset + write.bytes.size
        }
        val words = tableRecord.bytes.drop((tableAddress - tableRecord.offset).toInt()).chunked(2)
            .map { (low, high) -> low or (high shl 8) }
        assertEquals(listOf(299, 0xFFFF, 100, 20, 20, 0x0004, 0xF31A, 0x0002, 0x1009), words)
    }

    @Test
    fun `invalid GT Code settings fail before generating a patch`() {
        for (invalid in listOf("energy" to 0, "reserve_energy" to 401, "varia_suit" to 3, "unknown" to 1)) {
            assertFailsWith<IllegalArgumentException> { SmeditBuildService().buildPatch(request(mapOf(invalid))) }
        }
    }

    private fun request(config: Map<String, Int>) =
        SmeditBuildRequest(patches = mapOf("gt_code" to SmeditPatchRequest(config = config)))
}
