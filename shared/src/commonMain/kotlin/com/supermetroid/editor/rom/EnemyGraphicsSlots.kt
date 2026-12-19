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
