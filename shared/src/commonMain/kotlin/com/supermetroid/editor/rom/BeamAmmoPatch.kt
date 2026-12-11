package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.loadResource

object BeamAmmoPatch {
    const val CONFIG_TYPE = "beam_ammo"
    const val PATCH_ID = "bundled_beam_ammo"
    const val HUD_PATCH_ID = "bundled_beam_ammo_hud"
    const val STARTING_AMMO = "starting_ammo"
    const val EXPANSION_AMMO = "ammo_per_expansion"
    const val SMALL_DROP_AMMO = "ammo_per_small_drop"
    const val BIG_DROP_AMMO = "ammo_per_big_drop"
    const val DEFAULT_STARTING_AMMO = 30
    const val DEFAULT_EXPANSION_AMMO = 10
    const val DEFAULT_SMALL_DROP_AMMO = 2
    const val DEFAULT_BIG_DROP_AMMO = 3
    const val MAX_AMMO = 999
    const val STATION_PLM = 0xF50C
    const val CONFIG_PC = 0x1A7800
    const val PLACEMENT_DEPENDENCY = "Enable Lo Beam or remove the placed Beam Ammo expansions and refill stations before building."

    private const val MAX_DROP_RECORDS = 192
    private const val REFILL_TILEMAP_END_PC = 0x029CCAL
    private const val DROP_WEIGHTS_OFFSET = 6
    private const val SMALL_DROP_AMOUNT_OFFSET = DROP_WEIGHTS_OFFSET + MAX_DROP_RECORDS * 4 + 2
    private const val BIG_DROP_AMOUNT_OFFSET = SMALL_DROP_AMOUNT_OFFSET + 2
    private const val CONFIG_SIZE = BIG_DROP_AMOUNT_OFFSET + 2
    private val dropKeyPattern = Regex("drop_([0-9a-fA-F]{4})_([12])")
    private val placementPlms = setOf(0xF500, 0xF504, 0xF508, STATION_PLM)
    private val bundledWrites by lazy {
        val ips = checkNotNull(loadResource("patches/beam_ammo.ips")) { "The bundled Lo Beam patch is missing." }
        PatchRepository.parseIps(ips.use { it.readBytes() })
    }

    fun enabled(patches: List<SmPatch>): SmPatch? = patches.firstOrNull { it.id == PATCH_ID && it.enabled }

    fun ownsPlacement(plmId: Int): Boolean = plmId in placementPlms

    fun hasPlacements(project: SmEditProject): Boolean = project.rooms.values.any { room ->
        (room.plmChanges.asSequence() + room.states.asSequence().flatMap { it.plmChanges.asSequence() })
            .any { it.action == "add" && ownsPlacement(it.plmId) }
    } || project.newRooms.any { room -> room.initialState.plms.any { ownsPlacement(it.id) } }

    /** Existing weight keys use suffix 1 for small drops and 2 for big drops. */
    fun dropKey(speciesId: Int, rounds: Int): String = "drop_${speciesId.toString(16).uppercase().padStart(4, '0')}_$rounds"

    fun smallDropAmmo(patch: SmPatch): Int = patch.configData?.get(SMALL_DROP_AMMO) ?: DEFAULT_SMALL_DROP_AMMO

    fun bigDropAmmo(patch: SmPatch): Int = patch.configData?.get(BIG_DROP_AMMO) ?: DEFAULT_BIG_DROP_AMMO

    fun writes(patch: SmPatch): List<PatchWrite> {
        require(patch.id == PATCH_ID && patch.configValue == null) { "Lo Beam requires the bundled patch and named settings." }
        val data = patch.configData.orEmpty()
        // Older bundled snapshots have a three-row refill message. Upgrade
        // the payload while keeping the project's named settings.
        val writes = if (patch.writes.none { it.offset == REFILL_TILEMAP_END_PC && it.bytes == listOf(0x00, 0x9E) }) {
            bundledWrites
        } else patch.writes
        val table = checkNotNull(writes.singleOrNull { it.offset == CONFIG_PC.toLong() && it.bytes.size == CONFIG_SIZE }) {
            "The Lo Beam patch is missing its configuration table."
        }
        val startingAmmo = data[STARTING_AMMO] ?: DEFAULT_STARTING_AMMO
        val expansion = data[EXPANSION_AMMO] ?: DEFAULT_EXPANSION_AMMO
        val smallDrop = smallDropAmmo(patch)
        val bigDrop = bigDropAmmo(patch)
        require(startingAmmo in 0..MAX_AMMO && expansion in 1..MAX_AMMO) {
            "Lo Beam starting ammo must be 0–$MAX_AMMO and expansion ammo must be 1–$MAX_AMMO."
        }
        require(smallDrop in 1..MAX_AMMO && bigDrop in 1..MAX_AMMO) {
            "Lo Beam pickup amounts must be 1–$MAX_AMMO."
        }
        val weights = mutableMapOf<Int, IntArray>()
        data.forEach { (key, value) ->
            if (key == STARTING_AMMO || key == EXPANSION_AMMO || key == SMALL_DROP_AMMO || key == BIG_DROP_AMMO) return@forEach
            val match = requireNotNull(dropKeyPattern.matchEntire(key)) { "Unknown Lo Beam setting '$key'." }
            val species = match.groupValues[1].toInt(16)
            val size = match.groupValues[2].toInt()
            require(species >= 0x8000 && key == dropKey(species, size) && value in 0..255) {
                "Invalid Lo Beam drop weight for '$key'."
            }
            if (value > 0) weights.getOrPut(species) { IntArray(2) }[size - 1] = value
        }
        require(weights.size <= MAX_DROP_RECORDS) { "Lo Beam supports $MAX_DROP_RECORDS enemy drop records." }
        val bytes = MutableList(CONFIG_SIZE) { 0 }
        fun word(offset: Int, value: Int) {
            bytes[offset] = value and 255
            bytes[offset + 1] = value ushr 8
        }
        word(0, startingAmmo)
        word(2, expansion)
        word(4, 0xB34A)
        word(SMALL_DROP_AMOUNT_OFFSET, smallDrop)
        word(BIG_DROP_AMOUNT_OFFSET, bigDrop)
        weights.entries.sortedBy { it.key }.forEachIndexed { index, (species, chance) ->
            require(chance.sum() <= 255) { "Lo Beam drop weights for $${species.toString(16).uppercase()} must total at most 255." }
            val offset = DROP_WEIGHTS_OFFSET + index * 4
            word(offset, species)
            bytes[offset + 2] = chance[0]
            bytes[offset + 3] = chance[1]
        }
        return writes.map { if (it === table) it.copy(bytes = bytes) else it }
    }
}
