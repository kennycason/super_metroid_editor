package com.supermetroid.editor.rom

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Raw sprite palette reading/writing for Samus, beams, bosses, and enemies.
 *
 * These palettes are stored as raw (uncompressed) BGR555 data at fixed
 * PC offsets in the ROM, unlike tileset palettes which are LZ5-compressed.
 *
 * Each suit has 33 palette rows × 16 colors = 528 colors (1056 bytes).
 * The first row is the "base" palette; subsequent rows are animation frames
 * (visor flash, damage flash, crystal flash, etc.).
 *
 * ROM addresses verified against super_metroid_colors regions.ts.
 */
object SpritePalettes {
    const val RIDLEY_BASE_ID = "boss_ridley"
    const val RIDLEY_EYE_FADE_ID = "boss_ridley_eye_fade"
    const val RIDLEY_BODY_FADE_ID = "boss_ridley_body_fade"
    const val RIDLEY_HEALTH_ID = "boss_ridley_health"


    // ─── ROM PC offsets (unheadered) ───────────────────────────────

    /** Palette region: id, display name, PC offset, color count */
    data class PaletteRegion(
        val id: String,
        val name: String,
        val description: String,
        val offset: Int,
        val colorCount: Int,
        val category: String,
        val colorsPerRow: Int = 16,
    ) {
        init {
            require(colorsPerRow > 0 && colorCount % colorsPerRow == 0) {
                "$id must contain complete $colorsPerRow-color rows"
            }
        }

        val byteSize: Int get() = colorCount * 2
        val rowCount: Int get() = colorCount / colorsPerRow
        val rowByteSize: Int get() = colorsPerRow * 2
    }

    private fun region(
        id: String,
        name: String,
        description: String,
        offset: Int,
        colorCount: Int,
        category: String,
        colorsPerRow: Int = 16,
    ) = PaletteRegion(id, name, description, offset, colorCount, category, colorsPerRow)

    val SAMUS_POWER = region("samus_power", "Power Suit", "Default suit (all animation frames)", 0x0D9400, 528, "samus")
    val SAMUS_VARIA = region("samus_varia", "Varia Suit", "Varia suit (all animation frames)", 0x0D9820, 528, "samus")
    val SAMUS_GRAVITY = region("samus_gravity", "Gravity Suit", "Gravity suit (all animation frames)", 0x0D9C40, 528, "samus")
    val SAMUS_EXTRA = region("samus_extra", "Samus Extra", "Ship, crystal flash, hyper beam palettes", 0x0DA060, 432, "samus")
    val BEAM_STANDARD = region("beam_standard", "Standard Beam", "Power beam projectile colors", 0x0D7C00, 16, "beams")

    val BOSS_REGIONS: List<PaletteRegion> = listOf(
        region("boss_spore_spawn", "Spore Spawn", "Spore projectiles, four health rows, and eight body death rows", 0x12E359, 208, "bosses"),
        region(RIDLEY_BASE_ID, "Ridley", "Shared Ceres and Norfair header palette", 0x13614F, 16, "bosses"),
        region(RIDLEY_EYE_FADE_ID, "Ridley (eye entrance fade)", "16 steps for OBJ colors 12–14, brightest first", 0x1362AA, 48, "bosses", colorsPerRow = 3),
        region(RIDLEY_BODY_FADE_ID, "Ridley (body entrance fade)", "16 steps for OBJ colors 1–11, darkest first", 0x13630A, 176, "bosses", colorsPerRow = 11),
        region(RIDLEY_HEALTH_ID, "Ridley (health stages)", "Three runtime stages for OBJ colors 1–14", 0x13646A, 42, "bosses", colorsPerRow = 14),
        region("boss_kraid", "Kraid", "Kraid initial/base rows; runtime health palettes can overwrite these", 0x138687, 48, "bosses"),
        region("boss_kraid_bg", "Kraid (room background)", "Kraid room environment palette; not the body palette", 0x13AAA6, 16, "bosses"),
        region("boss_kraid_health_bg", "Kraid (health stages · BG)", "Kraid BG2 body palettes: hurt, health 1–8, and death", 0x13B3D3, 160, "bosses"),
        region("boss_kraid_health_oam", "Kraid (health stages · OAM)", "Kraid arm, foot, lint, and nail palettes: hurt and health 1–8", 0x13B513, 144, "bosses"),
        region("boss_phantoon", "Phantoon", "Initial enemy-header palette followed by an unused row; combat uses separate health stages", 0x13CA01, 32, "bosses"),
        region("boss_phantoon_health", "Phantoon (health stages)", "Phantoon runtime health palettes from health 1/8 through full health", 0x13CB41, 128, "bosses"),
        region(
            "boss_draygon",
            "Draygon",
            "OBJ rows 7/1/2/3, runtime BG row 5, and hurt flash; BG row 5 should match tileset 28 (\$1C) row 5 at spawn",
            0x12A1F7,
            96,
            "bosses",
        ),
        region(
            "boss_draygon_health",
            "Draygon (health stages · BG)",
            "Eight health stages × four colors; replaces BG row 5 columns 9–12 after palette updates",
            0x1296AF,
            32,
            "bosses",
            colorsPerRow = 4,
        ),
        region("boss_crocomire", "Crocomire", "Crocomire palettes (all rows)", 0x12387D, 96, "bosses"),
        region("boss_mother_brain", "Mother Brain", "Mother Brain palettes (all rows)", 0x149472, 112, "bosses"),
        region("boss_botwoon", "Botwoon", "Botwoon palette", 0x199319, 16, "bosses"),
        region("boss_botwoon_health", "Botwoon (health)", "Botwoon health-based palette transitions", 0x19971B, 128, "bosses"),
        region("boss_torizo", "Torizo", "Torizo palettes (all rows)", 0x150687, 160, "bosses"),
        region("boss_golden_torizo_1", "Golden Torizo (palette 1)", "GT health-based palette set 1", 0x020032, 128, "bosses"),
        region("boss_golden_torizo_2", "Golden Torizo (palette 2)", "GT health-based palette set 2", 0x020132, 128, "bosses"),
        region("boss_big_metroid", "Baby Metroid (end-game)", "End-game Baby Metroid palette", 0x14F8E6, 16, "bosses"),
        region("boss_mini_kraid", "Mini Kraid", "Mini Kraid palette", 0x13198C, 16, "bosses"),
        region("boss_zebetites", "Zebetites", "Zebetites palette", 0x14D6BC, 16, "bosses"),
    )

    val ENEMY_REGIONS: List<PaletteRegion> = listOf(
        region("enemy_metroid", "Metroid", "Metroid palette", 0x11E9AF, 16, "enemies"),
        region("enemy_metroid_modified", "Metroid (modified)", "Metroid variant palette", 0x11A725, 16, "enemies"),
        region("enemy_space_pirate", "Space Pirate", "Space Pirate palette (Crateria)", 0x190687, 16, "enemies"),
        region("enemy_space_pirate_brinstar", "Space Pirate (Brinstar)", "Space Pirate Brinstar palette", 0x1906A7, 16, "enemies"),
        region("enemy_space_pirate_norfair", "Space Pirate (Norfair)", "Space Pirate Norfair palette", 0x190727, 16, "enemies"),
        region("enemy_space_pirate_maridia", "Space Pirate (Maridia)", "Space Pirate Maridia palette", 0x1906C7, 16, "enemies"),
        region("enemy_space_pirate_tourian", "Space Pirate (Tourian)", "Space Pirate Tourian palette", 0x190707, 16, "enemies"),
        region("enemy_tourian_escape_pirate", "Tourian Escape Pirate", "Tourian escape sequence pirate palette", 0x19E525, 16, "enemies"),
        region("enemy_kihunter_green", "Kihunter (green)", "Kihunter green palette", 0x14699A, 16, "enemies"),
        region("enemy_kihunter_red", "Kihunter (red)", "Kihunter red palette", 0x1469BA, 16, "enemies"),
        region("enemy_kihunter_gold", "Kihunter (gold)", "Kihunter gold palette", 0x1469DA, 16, "enemies"),
        region("enemy_zoomer", "Zoomer", "Zoomer palette", 0x11E5B0, 16, "enemies"),
        region("enemy_geemer", "Geemer (Wrecked Ship)", "Geemer palette", 0x11DFA2, 16, "enemies"),
        region("enemy_ripper", "Ripper", "Ripper palette", 0x116457, 16, "enemies"),
        region("enemy_ripper_ii", "Gripper (Grapple Ripper)", "Gripper palette", 0x11617B, 16, "enemies"),
        region("enemy_sidehopper", "Sidehopper", "Sidehopper palette", 0x11AA48, 16, "enemies"),
        region("enemy_sidehopper_big", "Sidehopper (big)", "Big Sidehopper palette", 0x11B085, 16, "enemies"),
        region("enemy_dessgeega", "Dessgeega", "Dessgeega palette", 0x11AF85, 16, "enemies"),
        region("enemy_waver", "Waver", "Waver palette", 0x118687, 16, "enemies"),
        region("enemy_reo", "Reo", "Reo palette", 0x113A7B, 16, "enemies"),
        region("enemy_skree", "Skree", "Skree palette", 0x119B9B, 16, "enemies"),
        region("enemy_skree_norfair", "Skree (Norfair)", "Norfair Skree palette", 0x11C63E, 16, "enemies"),
        region("enemy_viola", "Viola", "Viola palette", 0x11B5B3, 16, "enemies"),
        region("enemy_multiviola", "Multiviola", "Multiviola palette", 0x1132BC, 16, "enemies"),
        region("enemy_zeela", "Zeela", "Zeela palette", 0x11E23C, 16, "enemies"),
        region("enemy_sova", "Sova", "Sova palette", 0x11E57C, 16, "enemies"),
        region("enemy_sciser", "Sciser", "Sciser (Maridia crab) palette", 0x11965B, 16, "enemies"),
        region("enemy_skultera", "Skultera", "Skultera palette", 0x11900A, 16, "enemies"),
        region("enemy_dragon", "Dragon", "Dragon palette (Norfair lava dragon)", 0x11657B, 16, "enemies"),
        region("enemy_geruta", "Geruta", "Geruta palette", 0x1140D1, 16, "enemies"),
        region("enemy_holtz", "Holtz", "Holtz palette", 0x1145FA, 16, "enemies"),
        region("enemy_squeept", "Squeept", "Squeept palette", 0x113E1C, 16, "enemies"),
        region("enemy_cacatac", "Cacatac", "Cacatac palette", 0x111E6A, 16, "enemies"),
        region("enemy_owtch", "Owtch", "Owtch (spike enemy) palette", 0x11238B, 16, "enemies"),
        region("enemy_beetom", "Beetom", "Beetom palette", 0x14365E, 16, "enemies"),
        region("enemy_atomic", "Atomic", "Atomic palette", 0x146230, 16, "enemies"),
        region("enemy_zoa", "Zoa", "Zoa palette", 0x11B3A1, 16, "enemies"),
        region("enemy_oum", "Zero", "Zero palette", 0x11980B, 16, "enemies"),
        region("enemy_alcoon", "Alcoon", "Alcoon palette", 0x145BC7, 16, "enemies"),
        region("enemy_puu", "Puu", "Puu (Maridia ghost) palette", 0x144143, 16, "enemies"),
        region("enemy_evir", "Evir", "Evir palette", 0x140687, 16, "enemies"),
        region("enemy_yapping_maw", "Yapping Maw", "Yapping Maw palette", 0x141F4F, 16, "enemies"),
        region("enemy_namihe", "Namihe", "Namihe palette", 0x14159D, 16, "enemies"),
        region("enemy_fune", "Fune", "Fune palette", 0x141379, 16, "enemies"),
        region("enemy_lavaman", "Lavaman", "Lavaman palette", 0x142C1C, 16, "enemies"),
        region("enemy_puromi", "Puromi", "Puromi palette", 0x131470, 16, "enemies"),
        region("enemy_hibashi", "Hibashi", "Hibashi (flame) palette", 0x130CFB, 16, "enemies"),
        region("enemy_fireflea", "Fireflea", "Fireflea palette", 0x118C0F, 16, "enemies"),
        region("enemy_zeb", "Zeb", "Zeb (pipe bug) palette", 0x19878B, 16, "enemies"),
        region("enemy_zebbo", "Zebbo", "Zebbo palette", 0x1989FD, 16, "enemies"),
        region("enemy_gamet", "Gamet", "Gamet palette", 0x198AC1, 16, "enemies"),
        region("enemy_geega", "Geega", "Geega palette", 0x198EDC, 16, "enemies"),
        region("enemy_koma", "Koma", "Koma palette", 0x1467AC, 16, "enemies"),
        region("enemy_shaktool", "Shaktool", "Shaktool palette", 0x155911, 16, "enemies"),
        region("enemy_work_robot", "Work Robot", "Work Robot palette", 0x1446B3, 16, "enemies"),
        region("enemy_wrecked_ship_robot", "Wrecked Ship Robot", "Wrecked Ship Robot palette", 0x14F8A6, 16, "enemies"),
        region("enemy_etecoon", "Etecoon", "Etecoon palette", 0x13E7FE, 16, "enemies"),
        region("enemy_dachora", "Dachora", "Dachora palette", 0x13F225, 16, "enemies"),
        region("enemy_samus_ship", "Samus Ship (sprite)", "Samus ship enemy sprite palette", 0x11259E, 16, "enemies"),
        region("enemy_thin_hopping_blob", "Thin Hopping Blob", "Thin Hopping Blob palette", 0x112FF3, 16, "enemies"),
        region("enemy_maridia_snail", "Maridia Large Snail", "Maridia Large Snail palette", 0x1188F0, 16, "enemies"),
        region("enemy_hachi_1", "Hachi (bee 1)", "Kihunter bee variant 1 palette", 0x11B0A5, 16, "enemies"),
        region("enemy_hachi_2", "Hachi (bee 2)", "Kihunter bee variant 2 palette", 0x11B217, 16, "enemies"),
        region("enemy_nuclear_waffle", "Nuclear Waffle", "Nuclear Waffle palette", 0x146587, 16, "enemies"),
        region("enemy_ws_orbs", "Wrecked Ship Orbs", "Wrecked Ship Orbs palette", 0x145821, 16, "enemies"),
        region("enemy_lava_seahorse", "Lava Seahorse", "Lava Seahorse palette", 0x1562BD, 16, "enemies"),
        region("enemy_walking_lava_seahorse", "Walking Lava Seahorse", "Walking Lava Seahorse palette", 0x15631D, 16, "enemies"),
        region("enemy_mini_crocomire", "Mini Crocomire", "Mini Crocomire palette", 0x008202, 16, "enemies"),
        region("enemy_space_pirate_gold", "Space Pirate (gold)", "Space Pirate gold / Mini Maridia Turtle palette", 0x1906E7, 16, "enemies"),
        region("enemy_mother_bomb", "Mother Bomb", "Mother Bomb palette", 0x14EBAC, 16, "enemies"),
        region("enemy_escape_etecoon", "Escape Etecoon", "Escape sequence Etecoon palette", 0x11C8A6, 16, "enemies"),
    )

    val REGIONS: List<PaletteRegion> = listOf(
        SAMUS_POWER, SAMUS_VARIA, SAMUS_GRAVITY, SAMUS_EXTRA, BEAM_STANDARD
    ) + BOSS_REGIONS + ENEMY_REGIONS

    val SAMUS_REGIONS: List<PaletteRegion> = REGIONS.filter { it.category == "samus" }
    val BEAM_REGIONS: List<PaletteRegion> = REGIONS.filter { it.category == "beams" }
    val BOSSES_REGIONS: List<PaletteRegion> = REGIONS.filter { it.category == "bosses" }
    val ENEMIES_REGIONS: List<PaletteRegion> = REGIONS.filter { it.category == "enemies" }

    fun findRegion(id: String): PaletteRegion? = REGIONS.find { it.id == id }

    val RIDLEY_ENTRANCE_IDS: List<String> = listOf(RIDLEY_EYE_FADE_ID, RIDLEY_BODY_FADE_ID)
    val RIDLEY_PALETTE_IDS: List<String> = listOf(RIDLEY_BASE_ID, RIDLEY_HEALTH_ID) + RIDLEY_ENTRANCE_IDS

    fun ridleyEntranceColumns(regionId: String): IntRange? = when (regionId) {
        RIDLEY_EYE_FADE_ID -> 12..14
        RIDLEY_BODY_FADE_ID -> 1..11
        else -> null
    }

    fun projectOverrideIds(overrides: Map<String, String>): Set<String> =
        if (RIDLEY_BASE_ID in overrides) overrides.keys + RIDLEY_ENTRANCE_IDS else overrides.keys

    fun supportsOverrideSize(region: PaletteRegion, size: Int): Boolean =
        size == region.byteSize ||
            (region.id == RIDLEY_BASE_ID && size == 320) ||
            (region.id == "boss_spore_spawn" && size == 352)

    /**
     * Resolve the bytes shared by preview and ROM export. The legacy Ridley range included
     * adjacent actors and the entrance index table. Only its first row belongs to Ridley.
     * A legacy Spore Spawn override is an editable prefix of the full sprite palette.
     */
    @OptIn(ExperimentalEncodingApi::class)
    fun projectOverrideBytes(
        romData: ByteArray?,
        overrides: Map<String, String>,
        region: PaletteRegion,
    ): ByteArray? {
        overrides[region.id]?.let {
            val bytes = Base64.decode(it)
            require(supportsOverrideSize(region, bytes.size)) {
                "Sprite palette '${region.name}' has ${bytes.size} bytes; expected ${region.byteSize}."
            }
            return if (region.id == RIDLEY_BASE_ID && bytes.size > region.byteSize) bytes.copyOf(region.byteSize) else bytes
        }
        val columns = ridleyEntranceColumns(region.id) ?: return null
        val baseRegion = requireNotNull(findRegion(RIDLEY_BASE_ID))
        val base = projectOverrideBytes(romData, overrides, baseRegion)?.let(::bytesToColors) ?: return null
        val originalBase = romData?.let { readColors(it, baseRegion) }
        val originalFade = romData?.let { readColors(it, region) }
        val eye = region.id == RIDLEY_EYE_FADE_ID
        val brightest = region.rowCount - 1
        val colors = IntArray(region.colorCount) { index ->
            val colorIndex = columns.first + index % region.colorsPerRow
            val color = base[colorIndex]
            if (originalFade != null && color == originalBase?.get(colorIndex)) {
                originalFade[index]
            } else {
                val row = index / region.colorsPerRow
                val step = if (eye) brightest - row else row
                fun fadeChannel(shift: Int): Int {
                    val channel = (color ushr shift) and 31
                    return ((channel * step + brightest / 2) / brightest) shl shift
                }
                fadeChannel(0) or fadeChannel(5) or fadeChannel(10)
            }
        }
        if (originalFade != null && colors.contentEquals(originalFade)) return null
        return colorsToBytes(colors)
    }

    fun readProjectColors(romData: ByteArray, overrides: Map<String, String>, region: PaletteRegion): IntArray? {
        val original = readColors(romData, region) ?: return null
        val override = runCatching { projectOverrideBytes(romData, overrides, region) }.getOrNull()
        if (override != null) bytesToColors(override).copyInto(original)
        return original
    }

    private fun headerSize(romData: ByteArray): Int =
        if (romData.size % 0x8000 == RomConstants.SMC_HEADER_SIZE) RomConstants.SMC_HEADER_SIZE else 0

    // ─── Read/write BGR555 colors from ROM ─────────────────────────

    /**
     * Read a palette region from ROM as an array of BGR555 values.
     * Returns null if the offset is out of range.
     */
    fun readColors(romData: ByteArray, region: PaletteRegion): IntArray? {
        val offset = region.offset + headerSize(romData)
        if (offset + region.byteSize > romData.size) return null
        val colors = IntArray(region.colorCount)
        for (i in 0 until region.colorCount) {
            val addr = offset + i * 2
            colors[i] = (romData[addr].toInt() and 0xFF) or
                    ((romData[addr + 1].toInt() and 0xFF) shl 8)
        }
        return colors
    }

    /**
     * Read a single logical palette row from a region.
     * Row 0 is the "base" palette displayed in the editor preview.
     */
    fun readRow(romData: ByteArray, region: PaletteRegion, row: Int): IntArray? {
        if (row < 0 || row >= region.rowCount) return null
        val rowByteSize = region.rowByteSize
        val offset = region.offset + headerSize(romData) + row * rowByteSize
        if (offset + rowByteSize > romData.size) return null
        val colors = IntArray(region.colorsPerRow)
        for (i in 0 until region.colorsPerRow) {
            val addr = offset + i * 2
            colors[i] = (romData[addr].toInt() and 0xFF) or
                    ((romData[addr + 1].toInt() and 0xFF) shl 8)
        }
        return colors
    }

    /**
     * Write modified BGR555 colors back to a ROM data array (in-place).
     * Used during export to patch Samus/beam palettes.
     */
    fun writeColors(romData: ByteArray, region: PaletteRegion, colors: IntArray) {
        require(colors.size == region.colorCount) {
            "Expected ${region.colorCount} colors for ${region.id}, got ${colors.size}"
        }
        val offset = region.offset + headerSize(romData)
        for (i in colors.indices) {
            val addr = offset + i * 2
            romData[addr] = (colors[i] and 0xFF).toByte()
            romData[addr + 1] = ((colors[i] shr 8) and 0xFF).toByte()
        }
    }

    /**
     * Convert a BGR555 color array to raw bytes (for base64 serialization).
     */
    fun colorsToBytes(colors: IntArray): ByteArray {
        val data = ByteArray(colors.size * 2)
        for (i in colors.indices) {
            data[i * 2] = (colors[i] and 0xFF).toByte()
            data[i * 2 + 1] = ((colors[i] shr 8) and 0xFF).toByte()
        }
        return data
    }

    /**
     * Convert raw bytes back to a BGR555 color array.
     */
    fun bytesToColors(data: ByteArray): IntArray {
        val colors = IntArray(data.size / 2)
        for (i in colors.indices) {
            colors[i] = (data[i * 2].toInt() and 0xFF) or
                    ((data[i * 2 + 1].toInt() and 0xFF) shl 8)
        }
        return colors
    }

    // ─── Tileset names (for Area palette editor) ─────────────────

    val TILESET_NAMES = arrayOf(
        "Crateria Cave",            // 0
        "Crateria Surface",         // 1
        "Crateria / Blue Brinstar", // 2
        "Red Crateria",             // 3
        "Old Tourian",              // 4
        "Wrecked Ship (off)",       // 5
        "Wrecked Ship (on)",        // 6
        "Green Brinstar",           // 7
        "Red Brinstar",             // 8
        "Pre-Kraid / Warehouse",    // 9
        "Upper Norfair",            // 10
        "Lower Norfair",            // 11
        "Inner Maridia",            // 12
        "Outer Maridia",            // 13
        "Tourian 1",                // 14
        "Tourian 2",                // 15
        "Mother Brain",             // 16
        "Ceres",                    // 17
        "Ceres Elevator",           // 18
        "Blue Crateria (alt)",      // 19
        "Green Brinstar (alt)",     // 20
        "Crateria (dark)",          // 21
        "Kraid Room",               // 22
        "Crocomire Room",           // 23
        "Draygon Room",             // 24
        "Unused 1",                 // 25
        "Unused 2",                 // 26
        "Debug",                    // 27
        "Title Screen",             // 28
    )

    fun tilesetName(index: Int): String =
        if (index in TILESET_NAMES.indices) TILESET_NAMES[index] else "Tileset $index"

    /**
     * Convert BGR555 to ARGB8888 for UI display.
     */
    fun bgr555ToArgb(bgr555: Int): Int {
        val r5 = bgr555 and 0x1F
        val g5 = (bgr555 shr 5) and 0x1F
        val b5 = (bgr555 shr 10) and 0x1F
        val r8 = (r5 shl 3) or (r5 shr 2)
        val g8 = (g5 shl 3) or (g5 shr 2)
        val b8 = (b5 shl 3) or (b5 shr 2)
        return (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
    }
}
