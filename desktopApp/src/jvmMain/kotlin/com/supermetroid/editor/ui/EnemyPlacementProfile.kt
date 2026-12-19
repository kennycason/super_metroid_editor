package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.PirateSpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

/** Which part of a population record selects a movement speed, and which bank reads it. */
internal enum class PlacementSpeed(
    val label: String, private val table: Int, val presets: List<Int> = listOf(0, 8, 16, 24, 32, 48, 64),
) {
    CRAWLER("Crawl speed", 0xA3E5F0, listOf(31, 0, 1, 2, 3, 7, 14)),
    RIPPER("Flight speed", 0xA28187),
    GRIPPER("Flight speed", 0xA28187),
    STOKE("Walk speed", 0xA28187, listOf(0, 1, 8, 16, 24, 32, 48, 64)),
    SKULTERA("Swim speed", 0xA38187);

    fun indexOf(entry: EnemyEntry) = when (this) {
        CRAWLER, RIPPER -> entry.extra2
        GRIPPER -> entry.initParam and 0xFF
        STOKE -> entry.extra3
        SKULTERA -> entry.extra2 and 0xFF
    }

    fun apply(entry: EnemyEntry, index: Int): EnemyEntry = when (this) {
        CRAWLER, RIPPER -> entry.copy(extra2 = index)
        GRIPPER -> entry.copy(initParam = (entry.initParam and 0xFF00) or index)
        STOKE -> entry.copy(extra3 = index)
        SKULTERA -> entry.copy(extra2 = (entry.extra2 and 0xFF00) or index)
    }

    fun display(parser: RomParser, index: Int, canStartAfterLanding: Boolean): String {
        if (index == 255 && canStartAfterLanding) return "Start after landing"
        val crawler = this == CRAWLER
        val stride = if (crawler) 2 else 8
        val pc = parser.snesToPc(table) + index * stride
        if (index !in 0..(if (crawler) 31 else 64) || pc + stride > parser.getRomData().size) {
            return customPlacementValue(index)
        }
        val whole = parser.readUInt16At(pc).toShort()
        val pixels = if (crawler) whole / 256.0 else whole + parser.readUInt16At(pc + 2) / 65536.0
        if (pixels == 0.0 && this != SKULTERA) return "Stationary"
        return pixels.toString().removeSuffix(".0") + " px/frame"
    }
}

internal enum class PlacementOrientation(
    val label: String, clear: String, set: String, private val mask: Int, private val setValue: Int = 1,
) {
    RIPPER("Initial travel", "Left", "Right", 0xFFFF),
    STOKE("Initial travel", "Left", "Right", 0xFFFF),
    WAVER("Initial travel", "Left", "Right", 1),
    SKULTERA("Initial travel", "Right", "Left", 0xFF00, 0x0100),
    HOPPER("Starting surface", "Floor", "Ceiling", 0xFFFF),
    LARGE_HOPPER("Starting surface", "Floor", "Ceiling", 0xFFFF, 0x8000);

    val choices = mapOf(0 to clear, 1 to set)
    private fun word(entry: EnemyEntry) = if (this == RIPPER) entry.extra3 else entry.extra2
    fun indexOf(entry: EnemyEntry) = if ((word(entry) and mask) == 0) 0 else 1

    fun apply(entry: EnemyEntry, choice: Int): EnemyEntry {
        if (indexOf(entry) == choice) return entry
        val value = (word(entry) and mask.inv()) or (if (choice == 0) 0 else setValue)
        return if (this == RIPPER) entry.copy(extra3 = value) else entry.copy(extra2 = value)
    }
}

internal enum class EnemyMovement(val orientation: PlacementOrientation? = null, val speed: PlacementSpeed? = null) {
    CRAWLER(speed = PlacementSpeed.CRAWLER),
    VIOLA(speed = PlacementSpeed.CRAWLER),
    WALL_PATROL(PlacementOrientation.RIPPER, PlacementSpeed.RIPPER),
    GROUND_PATROL(PlacementOrientation.STOKE, PlacementSpeed.STOKE),
    BOUNDED_PATROL(speed = PlacementSpeed.GRIPPER),
    WAVER(PlacementOrientation.WAVER),
    HOPPER(PlacementOrientation.HOPPER),
    LARGE_HOPPER(PlacementOrientation.LARGE_HOPPER),
    SKULTERA(PlacementOrientation.SKULTERA, PlacementSpeed.SKULTERA),
    PUYO,
    BOYON,
}

/** Addresses of the first timed animation records for each starting orientation in the native AI. */
internal data class InitialPoseRecords(val primary: Int, val alternate: Int = primary)

/** Placement controls and defaults for one exact bank-A0 enemy header. */
internal data class EnemyPlacementProfile(
    val movement: EnemyMovement,
    val description: String,
    val aliases: String,
    val parameter1: Int = 0,
    val parameter2: Int = 0,
    val init: Int = 0,
    val properties: Int = 0x2000,
    val canStartAfterLanding: Boolean = false,
    val poses: InitialPoseRecords? = null,
) {
    fun initialPoseRecord(entry: EnemyEntry): Int? = poses?.let {
        if (movement.orientation?.indexOf(entry) == 1) it.alternate else it.primary
    }
}

private fun crawler(description: String, aliases: String, speed: Int, turnScript: Int = 0, afterLanding: Boolean = true) =
    EnemyPlacementProfile(EnemyMovement.CRAWLER, description, aliases, speed, turnScript,
        init = 3, properties = 0x2001, canStartAfterLanding = afterLanding)

private fun hopper(movement: EnemyMovement, aliases: String, floorRecord: Int, ceilingRecord: Int) =
    EnemyPlacementProfile(movement, "Hops toward Samus from the floor or ceiling", aliases,
        poses = InitialPoseRecords(floorRecord, ceilingRecord))

private val placementProfiles = mapOf(
    0xCEFF to EnemyPlacementProfile(EnemyMovement.GROUND_PATROL,
        "Place its center 8 px above a solid floor. Turns at walls and ledges and pauses to spit.",
        "mini-crocomire mini crocomire", parameter2 = 0x10, poses = InitialPoseRecords(0xA28934, 0xA2895A)),
    0xD77F to crawler("Crawls along surfaces and around corners", "crab crawler", 2),
    0xD7BF to crawler("Crawls along surfaces and around corners", "slug crawler", 0),
    0xDABF to EnemyPlacementProfile(EnemyMovement.VIOLA, "Follows the surface it starts against", "fireball crawler",
        parameter1 = 2, parameter2 = 6, init = 3, properties = 0x2001, canStartAfterLanding = true,
        poses = InitialPoseRecords(0xA3B5EF)),
    0xDC3F to crawler("Crawls toward Samus along surfaces", "Geemer (horizontal) Wrecked Ship Zoomer", 1, afterLanding = false),
    0xDCFF to crawler("Follows surfaces around corners", "geemer zoomer", 1),
    0xDD3F to crawler("Armored surface crawler", "Stone Geemer, Sova (grey), Zoomer (moving)", 2),
    0xDC7F to crawler("Brinstar surface crawler", "crawler", 1, turnScript = 2),
    0xDCBF to crawler("Norfair surface crawler", "crawler fire zoomer", 1, turnScript = 4),
    0xD47F to EnemyPlacementProfile(EnemyMovement.WALL_PATROL, "Reverses at walls", "ripper", 0x10, poses = InitialPoseRecords(0xA2E48B, 0xA2E477)),
    0xD43F to EnemyPlacementProfile(EnemyMovement.WALL_PATROL, "Jet-powered flyer that reverses at walls", "ripper ii (variant)", 0x18, poses = InitialPoseRecords(0xA2E2E0, 0xA2E2F4)),
    0xD3FF to EnemyPlacementProfile(EnemyMovement.BOUNDED_PATROL, "Grapple target. Starts right and turns at walls or patrol limits.",
        "ripper ii grapple", init = 0x10, properties = 0x2800, poses = InitialPoseRecords(0xA2E1AF)),
    0xD63F to EnemyPlacementProfile(EnemyMovement.WAVER, "Flies in a wave and reverses at walls", "waver", properties = 0x2800,
        poses = InitialPoseRecords(0xA386A7, 0xA386AD)),
    0xD93F to hopper(EnemyMovement.HOPPER, "small sidehopper", 0xA3AA88, 0xA3AAAE),
    0xD97F to hopper(EnemyMovement.HOPPER, "small desgeega", 0xA3AFAF, 0xA3AFCD),
    0xD9BF to hopper(EnemyMovement.LARGE_HOPPER, "large sidehopper super-sidehopper", 0xA3B0D7, 0xA3B0FD),
    0xD9FF to hopper(EnemyMovement.LARGE_HOPPER, "tourian super-sidehopper", 0xA3B0D7, 0xA3B0FD),
    0xDA3F to hopper(EnemyMovement.LARGE_HOPPER, "large desgeega super-desgeega", 0xA3B241, 0xA3B25F),
    0xD6FF to EnemyPlacementProfile(EnemyMovement.SKULTERA, "Swims back and forth, turning at obstacles",
        "maridia fish", parameter1 = 0x10, parameter2 = SkulteraPath.ROLLING, poses = InitialPoseRecords(0xA39062, 0xA3902C)),
    0xCFBF to EnemyPlacementProfile(EnemyMovement.PUYO, "Hops toward Samus. Long hops can occur when she is within horizontal range.",
        "hopper", parameter1 = 32, parameter2 = 22, poses = InitialPoseRecords(0xA299AD)),
    0xCEBF to EnemyPlacementProfile(EnemyMovement.BOYON, "Bounces straight up when Samus is within horizontal range.",
        "bounce", parameter1 = 3, parameter2 = 32, poses = InitialPoseRecords(0xA286AB)),
)

internal fun enemyPlacementProfile(id: Int): EnemyPlacementProfile? = placementProfiles[id]

internal fun matchesEnemyPlacement(id: Int, name: String, query: String): Boolean {
    val term = query.trim()
    val hex = term.lowercase().removePrefix("0x").removePrefix("$")
    return name.contains(term, ignoreCase = true) ||
        (hex.isNotEmpty() && id.toString(16).contains(hex)) ||
        enemyPlacementProfile(id)?.aliases?.contains(term, ignoreCase = true) == true
}

internal fun newEnemyPlacement(id: Int, x: Int, y: Int, roomWidthPx: Int): EnemyEntry {
    val profile = enemyPlacementProfile(id) ?: return EnemyEntry(id, x, y, initParam = 0, properties = 0x2800)
    val entry = EnemyEntry(id, x, y, profile.init, profile.properties, extra2 = profile.parameter1, extra3 = profile.parameter2)
    if (profile.movement != EnemyMovement.BOUNDED_PATROL) return entry
    return GripperPatrol.SHORT.apply(entry, roomWidthPx)
}

internal enum class GripperPatrol(val title: String, private val radius: Int?) {
    ROOM("Wall to wall", null), SHORT("3 tiles each way", 48), LONG("6 tiles each way", 96);

    fun apply(entry: EnemyEntry, roomWidth: Int): EnemyEntry {
        val last = (roomWidth - 1).coerceAtLeast(0)
        return entry.copy(extra2 = radius?.let { (entry.x - it).coerceIn(0, last) } ?: 0,
            extra3 = radius?.let { (entry.x + it).coerceIn(0, last) } ?: last)
    }

    companion object {
        fun of(entry: EnemyEntry, roomWidth: Int) = entries.firstOrNull { it.apply(entry, roomWidth) == entry }
        val choices = entries.associate { it.ordinal to it.title } + (-1 to "Custom limits")
    }
}

internal fun customPlacementValue(word: Int) = "Custom · $" + word.toString(16).uppercase().padStart(4, '0')

internal object ViolaPath {
    // Viola's init uses the same two property bits for both the script and the velocity signs.
    val choices = mapOf(3 to "Floor · right", 2 to "Ceiling · right", 0 to "Left wall · down", 1 to "Right wall · down")
    fun of(entry: EnemyEntry) = entry.properties and 3
    fun apply(entry: EnemyEntry, path: Int) = entry.copy(properties = (entry.properties and 3.inv()) or path)
}

internal object BoyonBounce {
    // Native combinations of the jump-height index (high byte) and speed multiplier (low byte).
    val choices = mapOf(0x0003 to "Low", 0x0004 to "Low, quick", 0x0103 to "Medium", 0x0104 to "Medium, quick",
        0x0304 to "High", 0x0306 to "High, quick")
    fun display(word: Int) = choices[word] ?: customPlacementValue(word)
}

// The grounded timer decrements before testing the sign bit. $8000 counts down from $7FFF.
internal fun puyoPauseFrames(word: Int) = if (word <= 0x8000) word else 0

// The native distance comparison tests the sign of a 16-bit subtraction.
internal val horizontalTriggerRange = 0..0x8000

private fun triggerSummary(word: Int, label: String) = when {
    word !in horizontalTriggerRange -> "$label · ${customPlacementValue(word)}"
    word == 0 -> "$label off"
    else -> "$label < $word px"
}

internal object SkulteraPath {
    // Parameter 2 packs phase advance (high byte) and vertical radius (low byte).
    // Native $1001 has no whole-pixel displacement after the game's integer sine multiply.
    const val LEVEL = 0x1001
    const val GENTLE = 0x0208
    const val ROLLING = 0x0210
    const val DEEP = 0x0220
    val choices = mapOf(LEVEL to "Level", GENTLE to "Gentle wave", ROLLING to "Rolling wave", DEEP to "Deep wave")

    fun choice(word: Int) = if ((word and 0xFF) <= 1 || (word and 0x7F00) == 0) LEVEL else word
    fun display(word: Int) = choices[choice(word)] ?: customPlacementValue(word)
}

internal fun enemyMovementSummary(entry: EnemyEntry, parser: RomParser): String? {
    val profile = enemyPlacementProfile(entry.id) ?: return null
    val movement = profile.movement
    return buildList {
        when (movement) {
            EnemyMovement.CRAWLER -> add(CrawlerSurface.of(entry).title)
            EnemyMovement.VIOLA -> add(ViolaPath.choices.getValue(ViolaPath.of(entry)))
            EnemyMovement.BOUNDED_PATROL -> add("X ${entry.extra2}–${entry.extra3}")
            EnemyMovement.BOYON -> {
                add(BoyonBounce.display(entry.extra2))
                add(triggerSummary(entry.extra3, "Trigger"))
            }
            EnemyMovement.PUYO -> {
                val pause = puyoPauseFrames(entry.extra2)
                add(if (pause == 0) "No pause" else "$pause-frame pause")
                add(triggerSummary(entry.extra3, "Long hops"))
            }
            else -> movement.orientation?.let {
                val side = it.choices.getValue(it.indexOf(entry))
                add(if (movement == EnemyMovement.HOPPER || movement == EnemyMovement.LARGE_HOPPER) side else "Starts ${side.lowercase()}")
            }
        }
        movement.speed?.let { add(it.display(parser, it.indexOf(entry), profile.canStartAfterLanding)) }
        if (movement == EnemyMovement.SKULTERA) add(SkulteraPath.display(entry.extra3))
    }.joinToString(" · ")
}

// The initialization script selects the pose; the two low property bits independently select
// velocity signs. 0 = left/down, 2 = right/up, 1 and 3 = right/down ($A3:E043, $A3:E67A).
internal enum class CrawlerSurface(val title: String, val pose: Int, val directions: Map<Int, String>) {
    FLOOR("Floor", 3, mapOf(1 to "Right", 0 to "Left")),
    CEILING("Ceiling", 2, mapOf(2 to "Right")),
    LEFT_WALL("Left wall", 0, mapOf(0 to "Down")),
    RIGHT_WALL("Right wall", 1, mapOf(1 to "Down", 2 to "Up"));

    companion object {
        fun of(entry: EnemyEntry) = entries.first { it.pose == (entry.initParam and 3) }
    }
}

internal fun crawlerVelocity(entry: EnemyEntry): Int = when (val signs = entry.properties and 3) {
    3 -> 1
    else -> signs
}

internal fun setCrawlerSurface(entry: EnemyEntry, surface: CrawlerSurface): EnemyEntry {
    if (surface == CrawlerSurface.of(entry)) return entry
    val signs = if (crawlerVelocity(entry) in surface.directions) entry.properties and 3 else surface.directions.keys.first()
    return entry.copy(initParam = (entry.initParam and 3.inv()) or surface.pose,
        properties = (entry.properties and 3.inv()) or signs)
}

/** Existing facing controls for species whose room records specify an initial side. */
internal enum class EnemyFacingField(private val parameter1Mask: Int, private val rightWhenSet: Boolean) {
    INIT_WORD(0, false),
    WALL_SIDE(0x10, false),
    WALL_PIRATE(1, false),
    GROUND_PIRATE(1, true);

    fun isFacingRight(entry: EnemyEntry): Boolean {
        val set = if (this == INIT_WORD) entry.initParam != 0 else (entry.extra2 and parameter1Mask) != 0
        return set == rightWhenSet
    }

    fun applyFacing(entry: EnemyEntry, right: Boolean): EnemyEntry {
        if (right == isFacingRight(entry)) return entry
        if (this == INIT_WORD) return entry.copy(initParam = if (right) 0 else 1)
        val value = if (right == rightWhenSet) entry.extra2 or parameter1Mask else entry.extra2 and parameter1Mask.inv()
        return entry.copy(extra2 = value)
    }
}

internal fun enemyFacingFieldInfo(id: Int): EnemyFacingField? = when {
    id == 0xE73F || id == 0xE6FF -> EnemyFacingField.WALL_SIDE
    id == 0xD2FF || id == 0xD33F -> EnemyFacingField.INIT_WORD
    PirateSpritemap.supports(id) -> if (id <= 0xF493) EnemyFacingField.WALL_PIRATE else EnemyFacingField.GROUND_PIRATE
    else -> null
}
