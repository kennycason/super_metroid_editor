package com.supermetroid.editor.rom

enum class EnemyDropSource(val category: String) {
    ENEMY("Enemies"),
    RESPAWNING("Respawning enemies"),
    PIRATE("Space pirates"),
    BOSS("Bosses and minibosses"),
    ESCAPE_REWARD("Bosses and minibosses"),
    BOSS_PROJECTILE("Boss attacks"),
    NONE("No pickup roll"),
}

data class EnemyDropSpecies(
    val speciesId: Int,
    val name: String,
    val source: EnemyDropSource,
) {
    val speciesHex: String get() = speciesId.toString(16).uppercase()
    val defaultKey: String get() = "species_$speciesHex"
}

/** Native NTSC bank-A0 headers, including actors that never roll a pickup. */
object EnemyDropCatalog {
    private val escapeRewards = setOf(0xE13F, 0xEC7F)
    private val bosses = setOf(0xDDBF, 0xDE3F, 0xDF3F, 0xE0FF, 0xE17F, 0xE2BF, 0xE4BF, 0xEEFF, 0xEF7F, 0xF293, 0xF593)
    private val bossAttacks = setOf(0xDE7F, 0xDF7F, 0xE43F, 0xE4FF, 0xEF3F, 0xEFBF)
    private val respawning = setOf(0xD0FF, 0xD13F, 0xD17F, 0xD23F, 0xD87F, 0xD8BF, 0xF193, 0xF1D3, 0xF213, 0xF253)
    private val withoutPickup = setOf(
        0xD07F, 0xD0BF, 0xD1FF, 0xD4FF, 0xD53F, 0xD57F, 0xD5BF, 0xD5FF, 0xD73F, 0xD83F, 0xDAFF,
        0xDDFF, 0xDEBF, 0xDEFF, 0xDFBF, 0xDFFF, 0xE03F, 0xE07F, 0xE0BF, 0xE1BF, 0xE1FF, 0xE23F, 0xE27F,
        0xE2FF, 0xE33F, 0xE37F, 0xE3BF, 0xE3FF, 0xE47F, 0xE53F, 0xE57F, 0xE5BF, 0xE5FF,
        0xE8FF, 0xE93F, 0xEA3F, 0xEA7F, 0xEC3F, 0xECBF, 0xECFF, 0xED3F, 0xED7F, 0xEDBF, 0xEDFF,
        0xEE3F, 0xEE7F, 0xEEBF, 0xEFFF, 0xF03F, 0xF07F, 0xF0BF, 0xF0FF, 0xF2D3, 0xF313,
    )
    private val names = mapOf(
        0xCF3F to "Mama Turtle", 0xCF7F to "Baby Turtle", 0xD1FF to "Lava Rocks", 0xD37F to "Oum",
        0xD7BF to "Zero", 0xD9BF to "Sidehopper (large)", 0xDAFF to "Respawn Helper", 0xDD3F to "Zoomer (moving)",
        0xDDFF to "Crocomire Tongue", 0xDF7F to "Spore Spawn Stalk", 0xE77F to "Coven", 0xE8BF to "Powamp",
        0xE97F to "Bull", 0xEB3F to "Kihunter (yellow)", 0xEB7F to "Kihunter (yellow, wings)",
        0xEBBF to "Kihunter (red)", 0xEBFF to "Kihunter (red, wings)",
        0xEC3F to "Mother Brain (glass phase)", 0xEC7F to "Mother Brain",
        0xECBF to "Baby Metroid (cutscene)", 0xECFF to "Mother Brain Tubes",
        0xEEFF to "Bomb Torizo", 0xEF7F to "Golden Torizo",
    ) + listOf("Grey", "Green", "Red", "Gold", "Magenta", "Silver").flatMapIndexed { colorIndex, color ->
        listOf("wall", "ninja", "walking").mapIndexed { formIndex, form ->
            (0xF353 + colorIndex * 0x40 + formIndex * 0x180) to "Space Pirate ($color, $form)"
        }
    }

    val species: List<EnemyDropSpecies> by lazy {
        ((0xCEBF..0xF0FF step 0x40).toList() + (0xF193..0xF793 step 0x40)).map { id ->
            val source = when {
                id in escapeRewards -> EnemyDropSource.ESCAPE_REWARD
                id in bosses -> EnemyDropSource.BOSS
                id in bossAttacks -> EnemyDropSource.BOSS_PROJECTILE
                id in withoutPickup -> EnemyDropSource.NONE
                id in respawning -> EnemyDropSource.RESPAWNING
                id >= 0xF353 -> EnemyDropSource.PIRATE
                else -> EnemyDropSource.ENEMY
            }
            EnemyDropSpecies(id, names[id] ?: RomParser.enemyName(id), source)
        }
    }

    /** Header field +$3A is a bank-B4 pointer to six native weights. */
    fun tablePc(parser: RomParser, speciesId: Int): Int? {
        val rom = parser.getRomData()
        val header = parser.snesToPc(RomConstants.BANK_ENEMY_AI or speciesId)
        if (header < 0 || header + 0x3C > rom.size) return null
        val pointer = (rom[header + 0x3A].toInt() and 0xFF) or ((rom[header + 0x3B].toInt() and 0xFF) shl 8)
        if (pointer !in 0x8000..0xFFFE) return null
        return parser.snesToPc(0xB40000 or pointer).takeIf { it >= 0 && it + 6 <= rom.size }
    }
}
