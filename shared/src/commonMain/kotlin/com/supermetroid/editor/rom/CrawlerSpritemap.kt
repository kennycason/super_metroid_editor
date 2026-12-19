package com.supermetroid.editor.rom

/** These bank-A3 crawlers index their initial instruction list with the low two init bits. */
class CrawlerSpritemap(private val parser: RomParser) {
    companion object {
        private val poseTables = mapOf(
            0xD77F to 0xA396DB, 0xD7BF to 0xA3992B, 0xDC3F to 0xA3E03B,
            0xDC7F to 0xA3E2CC, 0xDCBF to 0xA3E2CC, 0xDCFF to 0xA3E2CC, 0xDD3F to 0xA3E2CC,
        )
        val SPECIES = poseTables.keys
    }

    fun renderInitial(speciesId: Int, orientation: Int): EnemySpritemap.AssembledSprite? {
        val pointers = poseTables[speciesId] ?: return null
        val table = parser.snesToPc(pointers + (orientation and 3) * 2)
        val list = 0xA30000 or parser.readUInt16At(table)
        // The four-byte FunctionInY record is followed by the first timed pose.
        return EnemySpritemap(parser).renderInitialOamRecord(speciesId, list + 4)
    }
}
