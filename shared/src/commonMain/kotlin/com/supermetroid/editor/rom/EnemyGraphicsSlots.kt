package com.supermetroid.editor.rom

/** Native transfers keep their slots, including transfers with no actor in the population.
 * New transfers follow the first occurrence of each species in the edited population. */
class EnemyGraphicsSlots(
    retained: List<Int>,
    nativeWithoutTransfer: Set<Int>,
    population: Iterable<Int>,
    private val hasTransfer: (Int) -> Boolean,
) {
    private val covered = retained.toSet() + nativeWithoutTransfer
    val additions = population.distinct().filter { it !in covered && hasTransfer(it) }
    private val required = retained + additions
    val occupied = required.take(LIMIT)
    val overflow = required.drop(LIMIT).toSet() - occupied.toSet()

    /** A formation can require more than one distinct transfer, e.g. both halves of the ship. */
    fun fitsTogether(vararg species: Int): Boolean =
        required.size + species.distinct().count { it !in covered && it !in required && hasTransfer(it) } <= LIMIT

    fun blocks(species: Int): Boolean = species in overflow ||
        (occupied.size == LIMIT && species !in covered && species !in occupied && hasTransfer(species))

    fun fullMessage(species: Int, name: (Int) -> String = RomParser.Companion::enemyName): String =
        "${name(species)} needs another enemy graphics slot. All four slots are used by ${occupied.joinToString(", ", transform = name)}. " +
            "Reuse a listed species or free a graphics slot in this state."

    companion object {
        const val LIMIT = 4
    }
}

/** An uncompiled/custom header can be unknown in a preview. */
fun RomParser.enemyGraphicsSizeWord(species: Int): Int? {
    if (species !in 0x8000..0xFFC0) return null
    val pc = snesToPc(0xA00000 or species)
    if (pc < 0 || pc + 64 > getRomData().size || readByteAt(pc + 12) !in 0xA0..0xB3) return null
    return readUInt16At(pc)
}

/** Native followers can share graphics or remain invisible despite a nonzero size word. */
fun RomParser.inheritedEnemyGraphicsSpecies(population: List<RomParser.EnemyEntry>): Set<Int> {
    fun nativeInit(species: Int, routine: Int, bank: Int = 0xA8): Boolean {
        val pc = snesToPc(0xA00000 or species)
        return pc >= 0 && pc + 0x14 <= getRomData().size &&
            readByteAt(pc + 12) == bank && readUInt16At(pc + 0x12) == routine
    }
    val inherited = setOf(0xEAFF, 0xEB7F, 0xEBFF).filterTo(mutableSetOf()) { wings ->
        val indices = population.indices.filter { population[it].id == wings }
        indices.isNotEmpty() && nativeInit(wings, 0xF214) && nativeInit(wings - 0x40, 0xF188) &&
            indices.all { it > 0 && population[it - 1].id == wings - 0x40 }
    }
    // $A8:88BD copies from two slots before the projectile. Require every occurrence
    // to belong to a native body/arms/projectile chain before omitting its transfer.
    val projectiles = population.indices.filter { population[it].id == 0xE67F }
    if (projectiles.isNotEmpty() && nativeInit(0xE63F, 0x87E0) && nativeInit(0xE67F, 0x88B0) &&
        projectiles.all { i -> i >= 2 && population[i - 2].let { it.id == 0xE63F && it.extra2 == 0 } &&
            population[i - 1].let { it.id == 0xE63F && it.extra2 != 0 } }) inherited += 0xE67F
    // $A6:8B85/8B99 only follow the previous platform's position; no sprite is drawn.
    val kzanBottoms = population.indices.filter { population[it].id == 0xE03F }
    if (kzanBottoms.isNotEmpty() && nativeInit(0xDFFF, 0x8B2F, 0xA6) && nativeInit(0xE03F, 0x8B85, 0xA6) &&
        kzanBottoms.all { it > 0 && population[it - 1].id == 0xDFFF }) inherited += 0xE03F
    // The mother copies graphics and parent indices to exactly the next four slots ($A2:8DD8).
    val turtleBabies = population.indices.filter { population[it].id == 0xCF7F }
    if (turtleBabies.isNotEmpty() && nativeInit(0xCF3F, 0x8D6C, 0xA2) && nativeInit(0xCF7F, 0x8D9D, 0xA2)) {
        val linked = population.indices.filter { i -> population[i].id == 0xCF3F && i + 4 < population.size &&
            (1..4).all { population[i + it].id == 0xCF7F } }.flatMap { i -> (1..4).map { i + it } }.toSet()
        if (turtleBabies.all { it in linked }) inherited += 0xCF7F
    }
    return inherited
}
