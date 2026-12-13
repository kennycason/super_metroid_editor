package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.loadResource

object ChargeUpgradesPatch {
    data class Setting(val key: String, val range: IntRange, val defaultValue: Int) {
        fun value(patch: SmPatch): Int = patch.configData?.get(key) ?: defaultValue
    }

    val overchargeAmmoCost = Setting("ammo_cost", 1..BeamAmmoPatch.MAX_AMMO, 2)

    enum class Upgrade(
        val configType: String,
        val primarySetting: Setting,
        internal val configOffset: Long,
        internal val configSize: Int,
    ) {
        QUICK_CHARGE("quick_charge", Setting("charge_frames", 2..600, 40), 0x1D500, 240),
        OVERCHARGE("overcharge", Setting("damage_percent", 100..1000, 150), 0x1D480, 4),
        ;

        val patchId: String get() = "bundled_$configType"

        internal val bundledWrites by lazy {
            val resource = checkNotNull(loadResource("patches/$configType.ips")) {
                "The bundled $configType patch is missing."
            }
            PatchRepository.parseIps(resource.use { it.readBytes() })
        }

        val settings: List<Setting>
            get() = if (this == OVERCHARGE) listOf(primarySetting, overchargeAmmoCost) else listOf(primarySetting)
    }

    val configTypes: Set<String> = Upgrade.entries.map { it.configType }.toSet()
    val patchIds: Set<String> = Upgrade.entries.map { it.patchId }.toSet()

    fun forPatch(id: String): Upgrade? = Upgrade.entries.firstOrNull { it.patchId == id }

    fun refreshBundleMetadata(patch: SmPatch, bundle: SmPatch) {
        if (forPatch(patch.id) == null) return
        patch.configType = bundle.configType
        if (patch.id == Upgrade.QUICK_CHARGE.patchId) {
            patch.resources.removeAll {
                it.namespace == "rom_region" && it.start == 0x1D400 && it.endInclusive == 0x1D477 &&
                    it.label == "Quick Charge progression table"
            }
        }
        patch.resources.addAll(bundle.resources.filterNot(patch.resources::contains))
    }

    fun writes(patch: SmPatch): List<PatchWrite> {
        val upgrade = requireNotNull(forPatch(patch.id))
        val settings = upgrade.settings
        val keys = settings.map(Setting::key) + BeamInventoryPatch.SHOW_IN_PAUSE
        require(patch.configValue == null && patch.configData.orEmpty().keys.all { it in keys }) {
            "${patch.name} accepts only ${keys.joinToString { "'$it'" }} as named settings."
        }
        BeamInventoryPatch.validateVisibility(patch)
        for (setting in settings) {
            require(setting.value(patch) in setting.range) {
                "${patch.name} requires '${setting.key}' in ${setting.range.first}–${setting.range.last}."
            }
        }
        val bytes = when (upgrade) {
            Upgrade.QUICK_CHARGE -> quickChargeSteps(upgrade.primarySetting.value(patch))
            Upgrade.OVERCHARGE -> settings.flatMap { setting ->
                val value = setting.value(patch)
                listOf(value and 0xFF, value ushr 8)
            }
        }
        val config = checkNotNull(upgrade.bundledWrites.singleOrNull {
            it.offset == upgrade.configOffset && it.bytes.size == upgrade.configSize
        }) { "The bundled ${patch.name} configuration data is missing." }
        return upgrade.bundledWrites.map { write ->
            if (write === config) write.copy(bytes = bytes, expectedBytes = List(bytes.size) { 0xFF }) else write
        }
    }

    private fun quickChargeSteps(frames: Int): List<Int> {
        val steps = MutableList(120) { it + 1 }
        val holdFrames = IntArray(steps.size) { 1 }
        fun fillStage(start: Int, end: Int, duration: Int) {
            for (frame in 0 until duration) {
                val lower = start + (end - start) * frame / duration
                val upper = start + (end - start) * (frame + 1) / duration
                for (counter in lower until upper) steps[counter] = upper
            }
        }
        fun distributeHoldFrames(counters: List<Int>, extra: Int) {
            for ((index, counter) in counters.withIndex()) {
                holdFrames[counter] += extra * (index + 1) / counters.size - extra * index / counters.size
            }
        }

        // Native counter 1 starts the shot and flare. At 16 the buildup sound starts.
        if (frames > 60) {
            distributeHoldFrames((2 until 60).filter { it != 16 }, frames - 60)
        } else if (frames == 2) {
            fillStage(1, 60, 1)
        } else {
            val soundFrames = (((frames - 1) * 15 + 29) / 59).coerceIn(1, frames - 2)
            fillStage(1, 16, soundFrames)
            fillStage(16, 60, frames - 1 - soundFrames)
        }
        // Keep a quarter-second regular-charge window even at the fastest setting.
        val overchargeFrames = maxOf(15, (frames * 2 + 1) / 3)
        if (overchargeFrames > 40) {
            distributeHoldFrames((60 until 100).toList(), overchargeFrames - 40)
        } else {
            fillStage(60, 100, overchargeFrames)
        }
        return buildList {
            for ((counter, next) in steps.withIndex()) {
                add(next)
                add(holdFrames[counter])
            }
        }
    }
}
