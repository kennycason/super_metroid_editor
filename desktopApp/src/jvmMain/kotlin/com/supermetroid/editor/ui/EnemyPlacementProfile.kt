package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.EnemySpritemap
import com.supermetroid.editor.rom.PirateSpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

/** Which part of a population record selects a movement speed, and which bank reads it. */
internal enum class PlacementSpeed(
    val label: String, private val table: Int, val presets: List<Int> = listOf(0, 8, 16, 24, 32, 48, 64),
) {
    CRAWLER("Crawl speed", 0xA3E5F0, listOf(31, 0, 1, 2, 3, 7, 14)),
    YARD("Crawl speed", 0xA3CCA2, listOf(31, 0, 1, 2, 3, 4, 7, 11, 15, 19, 23, 27)),
    RIPPER("Flight speed", 0xA28187),
    GRIPPER("Flight speed", 0xA28187),
    SHUTTER("Move speed", 0xA28187),
    STOKE("Walk speed", 0xA28187, listOf(0, 1, 8, 16, 24, 32, 48, 64)),
    SKULTERA("Swim speed", 0xA38187),
    GEEGA("Horizontal speed", 0xB38187, listOf(0, 8, 16, 24, 32, 36, 48, 64)),
    GAMET("Dash speed", 0xB38187),
    ATOMIC("Chase speed", 0xA88187),
    LAVAMAN("Arm speed", 0xA88187, listOf(8, 16, 24, 32, 48, 58, 64)),
    EVIR("Vertical speed", 0xA88187, listOf(0, 4, 8, 12, 16, 24, 32)),
    PLATFORM("Horizontal speed", 0xA38187),
    KZAN("Starting fall speed", 0xA68187),
    CACATAC("Patrol speed", 0xA28187, listOf(0, 2, 3, 4, 8, 16, 24, 32, 48, 64)),
    OWTCH("Patrol speed", 0xA28187, listOf(0, 2, 4, 8, 16, 28, 32, 48, 64));

    fun indexOf(entry: EnemyEntry) = when (this) {
        CRAWLER, YARD, RIPPER -> entry.extra2
        GRIPPER, SHUTTER -> entry.initParam and 0xFF
        STOKE, GEEGA, ATOMIC -> entry.extra3
        SKULTERA, KZAN -> entry.extra2 and 0xFF
        GAMET, CACATAC, LAVAMAN -> entry.extra3 ushr 8
        OWTCH, PLATFORM, EVIR -> entry.extra3 and 0xFF
    }

    fun apply(entry: EnemyEntry, index: Int): EnemyEntry = when (this) {
        CRAWLER, YARD, RIPPER -> entry.copy(extra2 = index)
        GRIPPER, SHUTTER -> entry.copy(initParam = (entry.initParam and 0xFF00) or index)
        STOKE, GEEGA, ATOMIC -> entry.copy(extra3 = index)
        SKULTERA, KZAN -> entry.copy(extra2 = (entry.extra2 and 0xFF00) or index)
        GAMET, CACATAC, LAVAMAN -> entry.copy(extra3 = (index shl 8) or (entry.extra3 and 0xFF))
        OWTCH, PLATFORM, EVIR -> entry.copy(extra3 = (entry.extra3 and 0xFF00) or index)
    }

    fun display(parser: RomParser, index: Int, canStartAfterLanding: Boolean): String {
        if (index == 255 && canStartAfterLanding) return "Start after landing"
        val crawler = this == CRAWLER || this == YARD
        val stride = if (crawler) 2 else 8
        val pc = parser.snesToPc(table) + index * stride
        if (index !in 0..(if (crawler) 31 else 64) || pc + stride > parser.getRomData().size) {
            return customPlacementValue(index)
        }
        val whole = parser.readUInt16At(pc).toShort()
        val pixels = if (crawler) whole / 256.0 else whole + parser.readUInt16At(pc + 2) / 65536.0
        if (pixels == 0.0 && this !in listOf(SKULTERA, GEEGA, GAMET, KZAN)) return "Stationary"
        return pixels.toString().removeSuffix(".0") + " px/frame"
    }
}

internal enum class PlacementOrientation(
    val label: String, clear: String, set: String, private val mask: Int, private val setValue: Int = 1,
    private val usesParameter2: Boolean = false,
) {
    RIPPER("Initial travel", "Left", "Right", 0xFFFF, usesParameter2 = true),
    STOKE("Initial travel", "Left", "Right", 0xFFFF),
    GEEGA("Launch direction", "Right", "Left", 0xFFFF),
    TRAVEL_BIT_0("Initial travel", "Left", "Right", 1),
    WALL_PIRATE("Starting wall", "Left wall", "Right wall", 1),
    NINJA_POST("Starting post", "Right", "Left", 1),
    WALL_SPITTER("Mount", "Right wall", "Left wall", 0x00F0, 0x0010),
    YAPPING_MAW("Mount", "Ceiling", "Floor", 0xFFFF, usesParameter2 = true),
    SKULTERA("Initial travel", "Right", "Left", 0xFF00, 0x0100),
    CACATAC("Mount", "Ceiling", "Floor", 0xFF00, 0x0100),
    HOPPER("Starting surface", "Floor", "Ceiling", 0xFFFF),
    LARGE_HOPPER("Starting surface", "Floor", "Ceiling", 0xFFFF, 0x8000);

    val choices = mapOf(0 to clear, 1 to set)
    private fun word(entry: EnemyEntry) = if (usesParameter2) entry.extra3 else entry.extra2
    fun indexOf(entry: EnemyEntry) = if ((word(entry) and mask) == 0) 0 else 1

    fun apply(entry: EnemyEntry, choice: Int): EnemyEntry {
        if (indexOf(entry) == choice) return entry
        val value = (word(entry) and mask.inv()) or (if (choice == 0) 0 else setValue)
        return if (usesParameter2) entry.copy(extra3 = value) else entry.copy(extra2 = value)
    }
}

internal enum class PiratePatrol(
    val distanceLabel: String, val maxDistance: Int, val behaviorLabel: String, val behaviors: Map<Int, String>,
) {
    WALKING("Patrol radius", 0x7FFF, "Nearby shots", mapOf(0 to "Keep moving", 1 to "Flinch")),
    // The arc uses an eight-bit horizontal radius (half the specified wall spacing).
    WALL("Wall spacing", 511, "Jump pace", mapOf(0 to "Quick", 1 to "Slow"));

    fun behavior(entry: EnemyEntry) = (entry.extra2 ushr 15) and 1
    fun withBehavior(entry: EnemyEntry, choice: Int) = entry.copy(extra2 = (entry.extra2 and 0x7FFF) or (choice shl 15))

    fun distanceSummary(distance: Int) = when {
        distance !in 0..maxDistance -> customPlacementValue(distance)
        this == WALKING -> "$distance px each way"
        else -> "$distance px between walls"
    }
}

internal enum class EnemyMovement(
    val orientation: PlacementOrientation? = null, speed: PlacementSpeed? = null, val piratePatrol: PiratePatrol? = null,
    val patrolRadius: PatrolRadius? = null, val horizontalTrigger: HorizontalAttackTrigger? = null,
) {
    CRAWLER(speed = PlacementSpeed.CRAWLER),
    SHUTTER,
    ROOM_ACTOR,
    YARD(speed = PlacementSpeed.YARD),
    HIBASHI,
    KAGO,
    PUU,
    EYE,
    KZAN(speed = PlacementSpeed.KZAN),
    POLYP,
    PUROMI,
    BANG,
    TURTLE_FAMILY,
    BABY_TURTLE,
    REFLEC,
    KIHUNTER,
    FIREFLEA,
    FACE_BLOCK,
    VIOLA(speed = PlacementSpeed.CRAWLER),
    WALL_PATROL(PlacementOrientation.RIPPER, PlacementSpeed.RIPPER),
    GROUND_PATROL(PlacementOrientation.STOKE, PlacementSpeed.STOKE),
    BOUNDED_PATROL(speed = PlacementSpeed.GRIPPER),
    WAVER(PlacementOrientation.TRAVEL_BIT_0),
    HOPPER(PlacementOrientation.HOPPER),
    LARGE_HOPPER(PlacementOrientation.LARGE_HOPPER),
    SKULTERA(PlacementOrientation.SKULTERA, PlacementSpeed.SKULTERA),
    PUYO,
    BOYON,
    CACATAC(PlacementOrientation.CACATAC, patrolRadius = PatrolRadius.CACATAC),
    OWTCH(patrolRadius = PatrolRadius.OWTCH),
    OUM(horizontalTrigger = HorizontalAttackTrigger.OUM_ROLL),
    BULL,
    DRAGON,
    MULTIVIOLA,
    ATOMIC(speed = PlacementSpeed.ATOMIC),
    HOMING,
    WORK_ROBOT,
    DEACTIVATED_ROBOT,
    RIDEABLE_PLATFORM(speed = PlacementSpeed.PLATFORM),
    CHOOT,
    SBUG,
    SPARK,
    RINKA,
    FLY(horizontalTrigger = HorizontalAttackTrigger.FLY_SWOOP),
    BEETOM(horizontalTrigger = HorizontalAttackTrigger.LUNGE),
    REO(horizontalTrigger = HorizontalAttackTrigger.SWOOP),
    SKREE(horizontalTrigger = HorizontalAttackTrigger.DIVE),
    METAREE(horizontalTrigger = HorizontalAttackTrigger.METAL_DIVE),
    ZOA(horizontalTrigger = HorizontalAttackTrigger.RISE),
    GERUTA(horizontalTrigger = HorizontalAttackTrigger.GERUTA_SWOOP),
    HOLTZ(horizontalTrigger = HorizontalAttackTrigger.HOLTZ_SWOOP),
    SQUEEPT,
    ALCOON,
    LAVAMAN(speed = PlacementSpeed.LAVAMAN),
    EVIR(speed = PlacementSpeed.EVIR, horizontalTrigger = HorizontalAttackTrigger.EVIR_SHOT),
    BOULDER,
    WALKING_PIRATE(PlacementOrientation.TRAVEL_BIT_0, piratePatrol = PiratePatrol.WALKING),
    WALL_PIRATE(PlacementOrientation.WALL_PIRATE, piratePatrol = PiratePatrol.WALL),
    NINJA_PIRATE(PlacementOrientation.NINJA_POST),
    WALL_SPITTER(PlacementOrientation.WALL_SPITTER),
    YAPPING_MAW(PlacementOrientation.YAPPING_MAW),
    ZEB,
    GAMET(speed = PlacementSpeed.GAMET),
    GEEGA(PlacementOrientation.GEEGA, PlacementSpeed.GEEGA);

    val speed = speed ?: patrolRadius?.speed
    val isPipeFlyer get() = this == ZEB || this == GEEGA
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
    val extraProperties: Int = 0,
    val extendedPose: Boolean = false,
) {
    fun initialPoseRecord(entry: EnemyEntry, parser: RomParser): Int? {
        if (movement == EnemyMovement.ROOM_ACTOR) return RoomActor.byId[entry.id]?.record(entry, parser)
        if (movement == EnemyMovement.TURTLE_FAMILY || movement == EnemyMovement.BABY_TURTLE) return TurtleFamily.initialRecord(entry)
        if (movement == EnemyMovement.BANG) return BangChase.initialRecord(entry)
        if (movement == EnemyMovement.EYE) return EyeWatcher.initialRecord(entry)
        if (movement == EnemyMovement.PUU) return if (entry.extra2 == 0) 0xA8C173 else 0xA8C199
        if (movement == EnemyMovement.REFLEC) return ReflecFacing.initialRecord(entry, parser)
        if (movement == EnemyMovement.EVIR) return if (entry.extra2 == 0) 0xA886A7 else 0xA886C3
        if (movement == EnemyMovement.LAVAMAN) return when (entry.extra2) {
            0 -> 0xA8AC9C
            1 -> 0xA8ADDC
            2 -> 0xA8AE0C
            else -> null
        }
        if (movement == EnemyMovement.YARD) return YardCrawl.initialPoseRecord(parser, entry.initParam)
        if (movement == EnemyMovement.SBUG) {
            val heading = entry.extra2 ushr 8
            val pose = ((heading - 0x30) and 0xFF) ushr 5
            return EnemySpritemap.initialListRecordAt(parser, 0xA3A111 + 2 * pose)
        }
        if (movement == EnemyMovement.SPARK) {
            val mode = Spark.mode(entry)
            return if (mode in Spark.modes) EnemySpritemap.initialListRecordAt(parser, 0xA8E682 + 2 * mode) else null
        }
        if (movement == EnemyMovement.ATOMIC) {
            return if (entry.extra2 in AtomicSpin.choices) EnemySpritemap.initialListRecordAt(parser, 0xA8E380 + 2 * entry.extra2) else null
        }
        if (movement == EnemyMovement.DEACTIVATED_ROBOT) {
            val pose = WorkRobotPose.indexOf(entry.extra2)
            return if (pose in WorkRobotPose.choices) EnemySpritemap.initialListRecordAt(parser, 0xA8CC30 + 2 * pose) else null
        }
        if (movement == EnemyMovement.RIDEABLE_PLATFORM && entry.extra2 !in RideablePlatform.directions) return null
        val alternate = when (movement) {
            EnemyMovement.ZEB, EnemyMovement.RINKA -> entry.extra2 != 0
            EnemyMovement.OWTCH -> entry.extra2 and 1 != 0
            EnemyMovement.BOULDER -> entry.extra2 ushr 8 != 0
            EnemyMovement.GERUTA, EnemyMovement.HOLTZ, EnemyMovement.SQUEEPT -> entry.extra2 and 0x8000 != 0
            EnemyMovement.HIBASHI -> entry.extra3 != 0
            EnemyMovement.RIDEABLE_PLATFORM -> entry.extra2 == 1
            else -> movement.orientation?.indexOf(entry) == 1
        }
        if (movement == EnemyMovement.WALL_SPITTER) {
            return EnemySpritemap.wallSpitterIdleRecord(parser, WallSpitter.heightTriggered(entry), facingRight = alternate)
        }
        return poses?.let { if (alternate) it.alternate else it.primary }
    }
}

private fun crawler(description: String, aliases: String, speed: Int, turnScript: Int = 0, afterLanding: Boolean = true) =
    EnemyPlacementProfile(EnemyMovement.CRAWLER, description, aliases, speed, turnScript,
        init = 3, properties = 0x2001, canStartAfterLanding = afterLanding)

private fun hopper(movement: EnemyMovement, aliases: String, floorRecord: Int, ceilingRecord: Int) =
    EnemyPlacementProfile(movement, "Hops toward Samus from the floor or ceiling", aliases,
        poses = InitialPoseRecords(floorRecord, ceilingRecord))

private fun walkingPirate(color: String, radius: Int, flinches: Boolean = true) = EnemyPlacementProfile(
    EnemyMovement.WALKING_PIRATE, "$color walking pirate. Patrol radius sets how far it walks to each side on level ground.",
    "$color walking pirate $color walking space pirate", parameter1 = if (flinches) 0x8000 else 0, parameter2 = radius, extraProperties = 4,
)

private fun wallPirate(color: String, spacing: Int, slowJump: Boolean = false) = EnemyPlacementProfile(
    EnemyMovement.WALL_PIRATE, "$color wall pirate. Match the spacing to the opposite wall. It jumps when Samus is near its height.",
    "$color wall pirate $color wall space pirate", parameter1 = if (slowJump) 0x8000 else 0, parameter2 = spacing, extraProperties = 4,
)

private fun zeb(animation: Int) = EnemyPlacementProfile(
    EnemyMovement.ZEB, "Place at a pipe mouth. Rises when Samus is above it, then flies toward her.",
    "pipe flyer spawner", parameter1 = animation, properties = 0x6900, poses = InitialPoseRecords(0xB387AB, 0xB38A1D),
)

// Parlor, state $9314. Both headers use the same initialization and movement routines.
private val sbug = EnemyPlacementProfile(EnemyMovement.SBUG, "Starts moving when Samus enters the shaded area.",
    "roach sbug", parameter1 = 0xA002, parameter2 = 80, properties = 0x2400)

private fun kihunter(color: String, parameter: Int = 0) = EnemyPlacementProfile(EnemyMovement.KIHUNTER,
    "Places body and wings together. Winged Kihunters fly and swoop at Samus below them. Wingless Kihunters fall, hop and spit acid.",
    "$color ki hunter bee hachi", parameter1 = parameter, properties = 0x2800)

private fun fly(aliases: String) = EnemyPlacementProfile(EnemyMovement.FLY,
    "Circles in open air, swoops toward Samus and retreats. Passes through solid tiles.",
    "$aliases circling fly swooping flyer", poses = InitialPoseRecords(0xA2B013))

private val placementProfiles = mapOf(
    TurtleFamily.MOTHER to EnemyPlacementProfile(EnemyMovement.TURTLE_FAMILY,
        "Mother turtle and four babies. Touch or shoot a baby to wake her; stand on her hovering shell to ride upward. Place on a clear, level floor.",
        "mother turtle mama turtle tatori maridia rideable family", properties = 0xA800),
    TurtleFamily.BABY to EnemyPlacementProfile(EnemyMovement.BABY_TURTLE,
        "Baby turtle. Added with the mother turtle family so its parent link and shared graphics are set up together.",
        "baby turtle mini turtle tatori family", parameter1 = 0xFFFF, properties = 0xA800),
    BangChase.SPECIES to EnemyPlacementProfile(EnemyMovement.BANG,
        "Places electricity, core and shell together. Absorbs shots, grows, then fires a charged beam toward Samus and disappears.",
        "shot absorber bubble charge beam floating orb", parameter1 = BangChase.CORE, parameter2 = 0x0101, properties = 0x2800),
    PuromiArc.SPECIES to EnemyPlacementProfile(EnemyMovement.PUROMI,
        "Repeating fire arc. The game creates the trailing segments automatically. Place its center at the lava or ground surface, with clear space above.",
        "fire arc fire snake lava snake pillar segmented flame", parameter1 = 0x4010, parameter2 = 0x2001,
        poses = InitialPoseRecords(0xA69490)),
    KzanMotion.TOP to EnemyPlacementProfile(EnemyMovement.KZAN,
        "Places the spike platform and its lower collision piece together. Drops, pauses below, then slowly rises back to its starting height.",
        "spike platform spiky death falling rising crusher", parameter1 = 64, parameter2 = 0x6810,
        properties = 0xA800, poses = InitialPoseRecords(0xA68B29)),
    0xD37F to EnemyPlacementProfile(EnemyMovement.OUM,
        "Drops and bounces to a floor, then starts rolling when Samus is close. Turns at walls and can attack while rolling.",
        "maridia halfie climb rolling shell snail", properties = 0xA800, extraProperties = 4,
        poses = InitialPoseRecords(0xA2CA4B), extendedPose = true),
    EyeWatcher.SPECIES to EnemyPlacementProfile(EnemyMovement.EYE,
        "Places its mount and eye together. Watches Samus after Morph Ball is collected; uses the first two enemy slots.",
        "morph ball watcher wall neck light beam", parameter2 = 0x8000, properties = 0x2C00),
    PuuRise.SPECIES to EnemyPlacementProfile(EnemyMovement.PUU,
        "Places balloon and body together. Inflates, rises and sinks on its own. Grapple the body to use the configured rise target.",
        "powamp grapple balloon puffer maridia", parameter1 = 1, parameter2 = 112, properties = 0x2C00),
    0xD1FF to EnemyPlacementProfile(EnemyMovement.POLYP,
        "Hidden lava-rock vent. Erupts when Samus enters the shaded area, firing rocks in random arcs. Place where the rocks should emerge.",
        "lava rocks lavaquake norfair vent emitter", properties = 0x2500, poses = InitialPoseRecords(0xA2B51A)),
    0xDBFF to EnemyPlacementProfile(EnemyMovement.REFLEC,
        "Stationary reflector. Facing sets the angle of its reflective surface. Reflects incoming shots without moving.",
        "reflector reflective mirror shield"),
    EvirFlight.BODY to EnemyPlacementProfile(EnemyMovement.EVIR,
        "Places body, arms and projectile together. Moves up and down through solid tiles, faces Samus and fires toward her when she is near.",
        "maridia sand swimming shooter evir", parameter2 = 0xF808, poses = InitialPoseRecords(0xA886A7)),
    EnemyFormation.LAVAMAN.id to EnemyPlacementProfile(EnemyMovement.LAVAMAN,
        "Places head, pillar and throwing hand together. Faces Samus, grows an arm toward her height, throws lava and retracts.",
        "lavaman magdollite norfair lava pillar hand", parameter2 = 0x3A60, properties = 0x2800),
    0xE9BF to EnemyPlacementProfile(EnemyMovement.ALCOON,
        "Waits inside the ground, jumps out when Samus nears its landing area, then walks and spits fireballs before hiding again.",
        "norfair crateria burrowing fireball walker", properties = 0x2800, poses = InitialPoseRecords(0xA8DBE9)),
    EnemyFormation.HOLTZ.id to EnemyPlacementProfile(EnemyMovement.HOLTZ,
        "Places body and flames together. Swoops toward Samus, then climbs back to a ceiling. Place with room to dive below it.",
        "norfair swooping flyer flames", poses = InitialPoseRecords(0xA2C61C, 0xA2C6B0)),
    EnemyFormation.SQUEEPT.id to EnemyPlacementProfile(EnemyMovement.SQUEEPT,
        "Places body and flames together. Jumps straight up, falls through solid tiles, then returns to its launch point.",
        "norfair lava jumper flames", poses = InitialPoseRecords(0xA2BE3C, 0xA2BE62)),
    0xD0FF to fly("mellow"),
    0xD13F to fly("mella"),
    0xD17F to fly("memu menu"),
    0xD6BF to EnemyPlacementProfile(EnemyMovement.FIREFLEA, "Flies in a circle or up and down around its center. Passes through solid tiles.",
        "firefly light bug orbit", parameter1 = 2, parameter2 = 0x0210, poses = InitialPoseRecords(0xA38C2F)),
    0xEA7F to EnemyPlacementProfile(EnemyMovement.FACE_BLOCK, "Stone face block. Turns once toward Samus after Morph Ball is collected.",
        "face block blue brinstar statue stone", parameter1 = 64, properties = 0xA000, poses = InitialPoseRecords(0xA8E828)),
    0xEABF to kihunter("green"),
    0xEB3F to kihunter("gold yellow"),
    0xEBBF to kihunter("red", 0x50),
    0xDBBF to EnemyPlacementProfile(EnemyMovement.YARD, "Place against a solid surface. Crawls around corners and hides when Samus faces it.",
        "maridia snail shell crawler", parameter1 = 1, init = 6, properties = 0xA000),
    EnemyFormation.HIBASHI.id to EnemyPlacementProfile(EnemyMovement.HIBASHI,
        "Places a flame and its damage hitbox together. Erupts on entry, then repeats after the selected pause.",
        "fire pillar lava flame", parameter1 = 80, properties = 0x2500, poses = InitialPoseRecords(0xA68D1D, 0xA68DA9)),
    0xE7FF to EnemyPlacementProfile(EnemyMovement.KAGO, "Releases a bug when shot and breaks after the selected number of hits.",
        "bug nest hive", parameter1 = 10, properties = 0xA000, poses = InitialPoseRecords(0xA8AB1E)),
    0xD67F to EnemyPlacementProfile(EnemyMovement.METAREE,
        "Place above Samus's path. Dives toward her, burrows on impact and scatters four metal fragments. Her height at launch sets its fall speed.",
        "metal skree ceiling diver", poses = InitialPoseRecords(0xA38910)),
    0xD7FF to EnemyPlacementProfile(EnemyMovement.RIDEABLE_PLATFORM, "Rideable flyer. Reverses at walls and can sink while carrying Samus.",
        "flying turtle platform", parameter2 = 16, properties = 0xA000, poses = InitialPoseRecords(0xA39C41, 0xA39C57)),
    0xD83F to EnemyPlacementProfile(EnemyMovement.RIDEABLE_PLATFORM, "Rideable platform. Sinks under Samus and rises back after she steps off.",
        "suspensor floating platform kamer2", parameter2 = 0x2800, properties = 0xA000,
        poses = InitialPoseRecords(0xA39BE9, 0xA39BFF)),
    0xD8FF to EnemyPlacementProfile(EnemyMovement.HOMING, "Chases Samus and drains energy on contact. Solid tiles block its flight.",
        "mocktroid false metroid maridia", poses = InitialPoseRecords(0xA3A745)),
    0xDD7F to EnemyPlacementProfile(EnemyMovement.HOMING, "Chases Samus and latches on to drain energy. Solid tiles block its flight.",
        "tourian energy drainer", parameter2 = 5),
    0xE8FF to EnemyPlacementProfile(EnemyMovement.WORK_ROBOT,
        "Wakes when the area's first boss flag is set. In Wrecked Ship, this is Phantoon. Patrols and fires lasers from solid ground.",
        "powered wrecked ship robot", properties = 0x2800, poses = InitialPoseRecords(0xA8C6E5)),
    0xE93F to EnemyPlacementProfile(EnemyMovement.DEACTIVATED_ROBOT, "Stays deactivated in its selected pose, even after Phantoon is defeated.",
        "Work Robot (broken) unpowered wrecked ship robot", properties = 0xA800),
    0xE9FF to EnemyPlacementProfile(EnemyMovement.ATOMIC, "Chases Samus on both axes and passes through solid tiles. Speed applies to each axis.",
        "wrecked ship homing", parameter2 = 8),
    0xDA7F to EnemyPlacementProfile(EnemyMovement.ZOA, "Starts hidden. Rises to Samus's height, flies toward her and returns after leaving the screen.",
        "maridia pipe flyer", properties = 0x6100, poses = InitialPoseRecords(0xA3B3D7)),
    EnemyFormation.GERUTA.id to EnemyPlacementProfile(EnemyMovement.GERUTA, "Places a body and its flames together. Swoops toward Samus, then climbs back to the ceiling.",
        "norfair swooping flyer flames", poses = InitialPoseRecords(0xA2C0F3, 0xA2C18F)),
    0xDFBF to EnemyPlacementProfile(EnemyMovement.BOULDER, "Waits for Samus in the shaded area, then rolls or drops.",
        "falling rock rockfall", parameter2 = 128, init = 80, poses = InitialPoseRecords(0xA686CB, 0xA686A7)),
    0xD27F to EnemyPlacementProfile(EnemyMovement.REO, "Place overhead. Swoops toward Samus, climbs back up and can attack again.",
        "rio swooping flyer", poses = InitialPoseRecords(0xA2BB4B)),
    0xDB7F to EnemyPlacementProfile(EnemyMovement.SKREE, "Place overhead. Dives toward Samus, burrows on impact and scatters four fragments.",
        "Skree (Norfair) ceiling diver", poses = InitialPoseRecords(0xA3C65E)),
    EnemyFormation.DRAGON.id to EnemyPlacementProfile(EnemyMovement.DRAGON, "Places body and wings together. Faces Samus as it rises, fires, then sinks.",
        "norfair lava dragon wings fireballs"),
    0xD1BF to EnemyPlacementProfile(EnemyMovement.MULTIVIOLA, "Bounces off walls, floors and ceilings. The arrow shows its first eight frames of flight in open space.",
        "norfair bouncing fireball", parameter1 = 0x60, parameter2 = 2, poses = InitialPoseRecords(0xA2B2DC)),
    0xE97F to EnemyPlacementProfile(EnemyMovement.BULL, "Aims at Samus and charges straight ahead. Slows to aim again when she moves out of its path.",
        "Zeb Spawner (pipe)", parameter1 = 3, parameter2 = 3, properties = 0x2800, poses = InitialPoseRecords(0xA8D841)),
    0xD03F to EnemyPlacementProfile(EnemyMovement.OWTCH, "Place on a level stretch. Occasionally burrows one tile down, even when stationary.",
        "Maridia burrower thorn", parameter1 = 0x0101, parameter2 = 0x0208, poses = InitialPoseRecords(0xA2A3AD, 0xA2A3BF)),
    0xD23F to EnemyPlacementProfile(EnemyMovement.RINKA, "Aims at Samus as it launches, then keeps that direction throughout its flight.",
        "tourian ring emitter", properties = 0x6000, poses = InitialPoseRecords(0xA2B9E8, 0xA2BA14)),
    0xE87F to EnemyPlacementProfile(EnemyMovement.BEETOM, "Place on a floor. Lunges toward Samus and latches on to drain energy.",
        "green brinstar hopper leech", poses = InitialPoseRecords(0xA8B698)),
    0xCEFF to EnemyPlacementProfile(EnemyMovement.GROUND_PATROL,
        "Place its center 8 px above a solid floor. Turns at walls and ledges and pauses to spit.",
        "mini-crocomire mini crocomire", parameter2 = 0x10, poses = InitialPoseRecords(0xA28934, 0xA2895A)),
    0xD77F to crawler("Crawls along surfaces and around corners", "crab crawler", 2),
    0xD7BF to crawler("Crawls along surfaces and around corners", "slug crawler", 0),
    0xD87F to sbug,
    0xD8BF to sbug.copy(description = "Uses a fixed graphics layout. Choose Sbug (roach) for ordinary rooms."),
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
    0xCFFF to EnemyPlacementProfile(EnemyMovement.CACATAC,
        "Fires spikes from the floor or ceiling. Keep its patrol on a level stretch.",
        "cactus spike patrol", parameter1 = 0x0100, parameter2 = 0x0301, poses = InitialPoseRecords(0xA29EDC, 0xA29E8C)),
    0xD3BF to EnemyPlacementProfile(EnemyMovement.CHOOT,
        "Jumps when Samus is less than 5 tiles away horizontally. The map shows its glide back down.",
        "maridia glider parachute", parameter1 = 0x0203, parameter2 = 16, poses = InitialPoseRecords(0xA2D82E)),
    0xCEBF to EnemyPlacementProfile(EnemyMovement.BOYON, "Bounces straight up when Samus is within horizontal range.",
        "bounce", parameter1 = 3, parameter2 = 32, poses = InitialPoseRecords(0xA286AB)),
    0xE6FF to EnemyPlacementProfile(EnemyMovement.WALL_SPITTER, "Wall spitter. Fires across the room on a timer by default.",
        "wall spitter fireball turret", parameter1 = 0x5000, parameter2 = 0xF007, properties = 0xA000),
    0xE73F to EnemyPlacementProfile(EnemyMovement.WALL_SPITTER, "Wall spitter. Fires when Samus is near its height by default.",
        "wall spitter fireball turret", parameter1 = 0x1001, parameter2 = 0x8005, properties = 0xA000),
    0xE7BF to EnemyPlacementProfile(EnemyMovement.YAPPING_MAW, "Lunges when Samus is at least 32 px away and within range. Its neck reaches up to 64 px.",
        "grabbing mouth", parameter1 = 112, parameter2 = 1, poses = InitialPoseRecords(0xA89FC7, 0xA89F6F)),
    0xEA3F to EnemyPlacementProfile(EnemyMovement.SPARK, "Place where the electric arc should appear.",
        "Wrecked Ship spark Spa (variant)", parameter1 = 1, parameter2 = 32),
    0xF193 to zeb(0),
    0xF1D3 to zeb(2),
    EnemyFormation.GAMET.id to EnemyPlacementProfile(EnemyMovement.GAMET,
        "Five Gamets rise from one pipe, spread into formation, then dash toward Samus.",
        "gamet swarm pipe flyer formation", parameter2 = 0x3030, properties = 0x6800, poses = InitialPoseRecords(0xB38AE1)),
    0xF253 to EnemyPlacementProfile(EnemyMovement.GEEGA, "Flies out when Samus is in front of it and near its height, then dips toward her.",
        "pipe flyer spawner", parameter2 = 32, properties = 0x6100, poses = InitialPoseRecords(0xB38F24, 0xB38EFC)),
    0xF353 to wallPirate("Grey", 160, slowJump = true),
    0xF413 to wallPirate("Gold", 160),
    0xF453 to wallPirate("Magenta", 416),
    0xF493 to wallPirate("Silver", 132),
    0xF593 to EnemyPlacementProfile(EnemyMovement.NINJA_PIRATE,
        "Gold ninja pirate. Fights between two posts, jumping over Samus, dive-kicking and throwing claws.",
        "gold ninja metal elite space pirate mk.ii", parameter1 = 1, parameter2 = 192, properties = 0x2800, extraProperties = 4),
    0xF613 to EnemyPlacementProfile(EnemyMovement.NINJA_PIRATE,
        "Silver ninja pirate. Kicks and throws claws. Post spacing lets it fight between two positions or stay at one post.",
        "silver ninja escape space pirate mk.ii", properties = 0x2800, extraProperties = 4),
    0xF653 to walkingPirate("Grey", 16),
    0xF693 to walkingPirate("Green", 24),
    0xF6D3 to walkingPirate("Red", 8),
    0xF713 to walkingPirate("Gold", 16),
    0xF753 to walkingPirate("Magenta", 48),
    0xF793 to walkingPirate("Silver", 16, flinches = false),
) + ShutterPlacement.profiles + RoomActor.byId.mapValues { it.value.profile() }

internal fun enemyPlacementProfile(id: Int): EnemyPlacementProfile? = placementProfiles[id]

internal sealed interface EnemyPlacementGuide
internal data class EnemyTravelArrow(val start: IntOffset, val end: IntOffset) : EnemyPlacementGuide
internal data class EnemyPatrolPreview(val leftX: Int, val rightX: Int, val y: Int) : EnemyPlacementGuide
internal data class EnemyTriggerArea(val bounds: IntRect, val travel: EnemyTravelArrow? = null) : EnemyPlacementGuide
internal data class EnemyDamageArea(val bounds: IntRect) : EnemyPlacementGuide
internal data class EnemyPathPreview(val points: List<IntOffset>, val travel: EnemyTravelArrow? = null) : EnemyPlacementGuide
internal data class RinkaLaunchSites(val preferred: IntOffset, val vents: List<IntOffset>) : EnemyPlacementGuide

internal fun rinkaVents(parser: RomParser): List<IntOffset> {
    // $A2:B69B scans eleven six-byte entries: X, Y, availability index.
    val start = parser.snesToPc(0xA2B75B)
    if (start + 11 * 6 > parser.getRomData().size) return emptyList()
    return List(11) { i ->
        val at = start + i * 6
        IntOffset(parser.readUInt16At(at), parser.readUInt16At(at + 2))
    }
}

internal enum class HorizontalAttackTrigger(
    val title: String, private val address: Int, private val routine: Int = 0,
    val flags: List<EnemyPlacementFlag> = listOf(EnemyPlacementFlag.ACTIVITY),
    private val alternateAddress: Int? = null,
) {
    LUNGE("Lunge", 0xA8B817, 0xAF0B, listOf(EnemyPlacementFlag.DEFEAT)),
    SWOOP("Swoop", 0xA2BBED, 0xBB9B),
    DIVE("Dive", 0xA3C6E5),
    METAL_DIVE("Dive", 0xA38997),
    RISE("Launch", 0xA3B485, 0xAF0B, listOf(EnemyPlacementFlag.ACTIVITY, EnemyPlacementFlag.DEFEAT)),
    GERUTA_SWOOP("Swoop", 0xA2C2EF, 0xBB9B),
    FLY_SWOOP("Swoop", 0xA2B159, 0xBB9B, alternateAddress = 0xA2B187),
    HOLTZ_SWOOP("Swoop", 0xA2C779, 0xBB9B),
    EVIR_SHOT("Shot", 0xA889DC, 0xAF0B),
    OUM_ROLL("Roll", 0xA2CE0D, 0xAF0B),
    OUM_ATTACK("Attack", 0xA2CE67, 0xAF0B);

    fun range(parser: RomParser): Int? {
        fun readRange(site: Int): Int? {
            val pc = parser.snesToPc(site)
            if (pc + 7 > parser.getRomData().size) return null
            // The ceiling divers compare absolute X distance inline. The others load it and call bank A0.
            val matches = if (routine == 0) parser.readByteAt(pc) == 0xC9 && parser.readByteAt(pc + 3) == 0xB0
                else parser.readByteAt(pc) == 0xA9 && parser.readByteAt(pc + 3) == 0x22 &&
                    parser.readUInt16At(pc + 4) == routine && parser.readByteAt(pc + 6) == 0xA0
            return if (matches) parser.readUInt16At(pc + 1).takeIf { it in enemyTriggerRange } else null
        }
        val range = readRange(address) ?: return null
        // Flies check separately in each orbit direction. A single band must describe both.
        return range.takeIf { alternateAddress == null || readRange(alternateAddress) == range }
    }
}

/** The body rises through the expiry frame. The projectile starts at a separate offset above the body. */
internal fun dragonFireballOffset(parser: RomParser): Int? {
    fun immediate(address: Int, opcode: Int): Int? {
        val pc = parser.snesToPc(address)
        if (pc + 3 > parser.getRomData().size || parser.readByteAt(pc) != opcode) return null
        return parser.readUInt16At(pc + 1)
    }
    val timer = immediate(0xA2E65A, 0xA9) ?: return null
    val fraction = immediate(0xA2E6CE, 0xE9) ?: return null
    val whole = immediate(0xA2E6D7, 0xE9) ?: return null
    val mouth = immediate(0x86B4F6, 0xE9) ?: return null
    val distance = (enemyDelayFrames(timer) + 1L) * ((whole.toLong() shl 16) + fraction)
    return (((distance + 65535) ushr 16) + mouth).takeIf { it in 1L..65535L }?.toInt()
}

internal fun EnemyPlacementProfile.placementGuide(entry: EnemyEntry, parser: RomParser, roomHeightPx: Int, editor: EditorState? = null): EnemyPlacementGuide? {
    if (movement == EnemyMovement.SHUTTER) return ShutterPlacement.guide(entry, roomHeightPx)
    if (movement == EnemyMovement.ROOM_ACTOR) return RoomActor.byId[entry.id]?.guide(entry, parser, (editor?.workingBlocksWide ?: 0) * 16)
    if (movement == EnemyMovement.TURTLE_FAMILY) return TurtleFamily.preview(entry, parser)
    if (movement == EnemyMovement.PUROMI) return PuromiArc.preview(entry, parser)
    if (movement == EnemyMovement.KZAN) return KzanMotion.preview(entry)
    if (movement == EnemyMovement.EYE) return EyeWatcher.preview(entry, parser)
    if (movement == EnemyMovement.PUU) return PuuRise.preview(entry)
    if (movement == EnemyMovement.NINJA_PIRATE) return NinjaPirateArena.posts(entry, parser)?.takeIf { it.left < it.right }
        ?.let { EnemyPatrolPreview(it.left, it.right, entry.y) }
    if (movement == EnemyMovement.POLYP) return PolypVent.trigger(entry, parser)
    if (movement == EnemyMovement.EVIR && entry.extra2 != 0) return null
    if (movement == EnemyMovement.LAVAMAN) {
        val range = entry.extra3 and 0xFF
        if (entry.extra2 != 0 || range == 0 || roomHeightPx <= 0) return null
        return EnemyTriggerArea(IntRect(entry.x - range + 1, 0, entry.x + range, roomHeightPx))
    }
    if (movement == EnemyMovement.ALCOON) return editor?.let { AlcoonBurrow.preview(it, entry, parser) }
    if (movement == EnemyMovement.FIREFLEA) return FirefleaFlight.preview(entry, parser)
    if (movement == EnemyMovement.FACE_BLOCK) return FaceBlockTrigger.preview(entry)
    if (movement == EnemyMovement.KIHUNTER) return KihunterPlacement.swoopArea(entry, parser, roomHeightPx)
    if (movement == EnemyMovement.HIBASHI) return HibashiPillar.damageArea(entry, parser)
    if (EnemyFormation.forSpecies(entry.id)?.let { it.isFlamePair && !it.validLeader(entry) } == true) return null
    if (movement == EnemyMovement.SQUEEPT) {
        val rise = SqueeptLeap.jumps(parser)?.maxOf { it.maxRise } ?: return null
        return EnemyTravelArrow(IntOffset(entry.x, entry.y), IntOffset(entry.x, entry.y - rise))
    }
    if (movement == EnemyMovement.DRAGON) {
        if (entry.extra2 != 0) return null
        val offset = dragonFireballOffset(parser) ?: return null
        return EnemyTravelArrow(IntOffset(entry.x, entry.y), IntOffset(entry.x, entry.y - offset))
    }
    if (movement == EnemyMovement.MULTIVIOLA) return MultiviolaFlight.preview(entry, parser)
    if (movement == EnemyMovement.RINKA) {
        return RinkaLaunchSites(IntOffset(entry.x, entry.y), if (entry.extra2 == 0) emptyList() else rinkaVents(parser))
    }
    if (movement == EnemyMovement.BOULDER) return boulderGuide(entry)
    movement.horizontalTrigger?.let { trigger ->
        val range = trigger.range(parser) ?: return null
        if (range == 0 || roomHeightPx <= 0) return null
        return EnemyTriggerArea(IntRect(entry.x - range + 1, 0, entry.x + range, roomHeightPx))
    }
    if (movement == EnemyMovement.CHOOT) return ChootGlide.preview(entry, parser)
    if (movement == EnemyMovement.SBUG) {
        val range = entry.extra3 and 0xFF
        if (range == 0 || (entry.extra3 ushr 8) !in Sbug.paths) return null
        return EnemyTriggerArea(IntRect(entry.x - range + 1, entry.y - range + 1, entry.x + range, entry.y + range))
    }
    movement.patrolRadius?.let { patrol ->
        if (patrol.speed.indexOf(entry) !in 1..64 || (entry.extra2 and 0xFF) > patrol.lastStartState) return null
        val radius = patrol.radii(parser)[patrol.indexOf(entry)] ?: return null
        return EnemyPatrolPreview(entry.x - radius, entry.x + radius, entry.y)
    }
    if (movement == EnemyMovement.GAMET) {
        val range = GametSwarm.triggerRange(entry)
        if (range == 0) return null
        // $B3:8BFF accepts Samus at or above the leader, strictly inside the horizontal range.
        return EnemyTriggerArea(IntRect(entry.x - range + 1, 0, entry.x + range, entry.y + 1))
    }
    if (movement == EnemyMovement.ZEB) {
        // The native proximity checks take Samus's center, with the upper edge included ($B3:8890).
        return EnemyTriggerArea(IntRect(entry.x - 63, entry.y - 96, entry.x + 64, entry.y))
    }
    if (movement == EnemyMovement.GEEGA) {
        // Geega includes its own X when launching right and excludes it when launching left ($B3:8FB5).
        val left = if (PlacementOrientation.GEEGA.indexOf(entry) == 0) entry.x else entry.x - 192
        return EnemyTriggerArea(IntRect(left, entry.y - 47, left + 192, entry.y + 48))
    }
    if (movement == EnemyMovement.BOUNDED_PATROL) return EnemyPatrolPreview(entry.extra2, entry.extra3, entry.y)
    val patrol = movement.piratePatrol ?: return null
    val distance = entry.extra3
    if (distance !in 1..patrol.maxDistance) return null
    if (patrol == PiratePatrol.WALKING) return EnemyPatrolPreview(entry.x - distance, entry.x + distance, entry.y)

    // Wall pirate init aligns X to 0, 8 or 16 within the tile ($B2:F007).
    val startX = (entry.x and 0xFFF0) + when (entry.x and 15) {
        in 0..7 -> 0
        in 8..10 -> 8
        else -> 16
    }
    return if (PlacementOrientation.WALL_PIRATE.indexOf(entry) == 0) EnemyPatrolPreview(startX, startX + distance, entry.y)
        else EnemyPatrolPreview(startX - distance, startX, entry.y)
}

internal fun matchesEnemyPlacement(id: Int, name: String, query: String): Boolean {
    val term = query.trim()
    val hex = term.lowercase().removePrefix("0x").removePrefix("$")
    return name.contains(term, ignoreCase = true) ||
        (hex.isNotEmpty() && id.toString(16).contains(hex)) ||
        enemyPlacementProfile(id)?.aliases?.contains(term, ignoreCase = true) == true
}

internal fun newEnemyPlacement(id: Int, x: Int, y: Int, roomWidthPx: Int, roomId: Int? = null): EnemyEntry {
    val profile = enemyPlacementProfile(id) ?: return EnemyEntry(id, x, y, initParam = 0, properties = 0x2800)
    val entry = EnemyEntry(id, x, y, profile.init, profile.properties, extra1 = profile.extraProperties,
        extra2 = profile.parameter1, extra3 = profile.parameter2)
    if (id == RoomActor.CHOZO.id && roomId == 0xB1E5) return RoomActor.CHOZO.select(entry, 2)
    if (profile.movement != EnemyMovement.BOUNDED_PATROL) return entry
    return GripperPatrol.SHORT.apply(entry, roomWidthPx)
}

internal object GametSwarm {
    fun triggerRange(leader: EnemyEntry) = leader.extra3 and 0xFF
    fun withRange(leader: EnemyEntry, range: Int) = leader.copy(extra3 = (leader.extra3 and 0xFF00) or range)
}

internal enum class EnemyFormation(val id: Int, val size: Int) {
    DACHORA(0xE5FF, 5), SHAKTOOL(0xF07F, 7), SHIP(0xD07F, 3),
    GAMET(0xF213, 5), DRAGON(0xD4BF, 2), GERUTA(0xD2FF, 2), HIBASHI(0xE07F, 2),
    HOLTZ(0xD33F, 2), SQUEEPT(0xD2BF, 2), LAVAMAN(0xE83F, 3), EVIR(EvirFlight.BODY, 3), PUU(PuuRise.SPECIES, 2), EYE(EyeWatcher.SPECIES, 2), KZAN(KzanMotion.TOP, 2), BANG(BangChase.SPECIES, 3),
    KIHUNTER_GREEN(0xEABF, 2), KIHUNTER_GOLD(0xEB3F, 2), KIHUNTER_RED(0xEBBF, 2), TURTLES(TurtleFamily.MOTHER, 5);

    val isFlamePair get() = this == GERUTA || this == HOLTZ || this == SQUEEPT
    fun label(speciesName: String) = when (this) { GAMET -> "$speciesName swarm ($size)"; TURTLES -> "$speciesName family ($size)"; else -> speciesName }
    fun validLeader(entry: EnemyEntry) = when (this) {
        DACHORA -> entry.extra2 in 0..1
        SHAKTOOL -> entry.extra3 == 0
        SHIP -> true
        GAMET -> GametSwarm.triggerRange(entry) != 0
        DRAGON, LAVAMAN, EVIR -> entry.extra2 == 0
        GERUTA, HOLTZ, SQUEEPT -> entry.extra2 and 0x8000 == 0
        HIBASHI -> entry.extra3 == 0
        PUU -> entry.extra2 != 0
        EYE -> EyeWatcher.supportedMount(entry)
        BANG -> entry.extra2 == BangChase.CORE
        KIHUNTER_GREEN, KIHUNTER_RED, KIHUNTER_GOLD, KZAN, TURTLES -> true
    }

    private fun follower(leader: EnemyEntry, role: Int) = when (this) {
        DACHORA -> EnemyEntry(id, leader.x, leader.y, initParam = 0,
            properties = 0x0500 or (leader.properties and 0x0800), extra2 = 0x8000 or leader.extra2)
        SHAKTOOL -> EnemyEntry(id, leader.x, leader.y, initParam = 0, properties = 0x2000,
            extra2 = leader.extra2 and 0x8000, extra3 = role * 2)
        SHIP -> EnemyEntry(RoomActor.SHIP_BOTTOM, leader.x, leader.y, initParam = 0, properties = 0x2400, extra3 = role - 1)
        GAMET -> GametSwarm.withRange(leader, 0)
        DRAGON -> EnemyEntry(id, leader.x, leader.y, initParam = 2, properties = 0x2400, extra2 = 1)
        GERUTA -> EnemyEntry(id, leader.x, leader.y, initParam = 5, properties = 0x2400 or (leader.properties and 0x0800), extra2 = 0x8000)
        HOLTZ -> EnemyEntry(id, leader.x, leader.y, initParam = 6, properties = 0x2400 or (leader.properties and 0x0800), extra2 = 0x8000)
        SQUEEPT -> EnemyEntry(id, leader.x, leader.y, initParam = 2, properties = 0x2400 or (leader.properties and 0x0800), extra2 = 0x8000)
        HIBASHI -> EnemyEntry(id, leader.x, leader.y, initParam = 0, properties = 0x2100 or (leader.properties and 0x0800), extra3 = 1)
        PUU -> EnemyEntry(id, leader.x, leader.y, initParam = 0, properties = 0x2000 or (leader.properties and 0x0800))
        EYE -> EyeWatcher.eyeFor(leader)
        KZAN -> EnemyEntry(KzanMotion.BOTTOM, leader.x, (leader.y + 8) and 0xFFFF, initParam = 0, properties = 0x0100)
        BANG -> EnemyEntry(id, leader.x, leader.y, initParam = 0, properties = 0x2000 or (leader.properties and 0x0800),
            extra2 = if (role == 0) BangChase.ELECTRICITY else BangChase.SHELL)
        TURTLES -> TurtleFamily.baby(leader, role - 1)
        LAVAMAN -> EnemyEntry(id, leader.x, leader.y, initParam = 0, properties = 0x2400 or (leader.properties and 0x0800), extra2 = role)
        EVIR -> if (role == 1) EnemyEntry(id, leader.x, leader.y, initParam = 0,
            properties = 0x2400 or (leader.properties and 0x0800), extra2 = 1)
            else EnemyEntry(EvirFlight.PROJECTILE, leader.x, leader.y, initParam = 0, properties = 0x2800, extra2 = 2)
        KIHUNTER_GREEN, KIHUNTER_RED, KIHUNTER_GOLD -> EnemyEntry(id + 0x40, leader.x, leader.y,
            initParam = 0, properties = 0x2400 or (leader.properties and 0x0800), extra2 = 0x20)
    }

    fun members(leader: EnemyEntry) = if (this == BANG) listOf(follower(leader, 0), leader, follower(leader, 2))
        else listOf(leader) + (1 until size).map { follower(leader, it) }

    /** Only collapse records that can be edited together without losing any per-member settings. */
    fun startsAt(entries: List<EnemyEntry>, index: Int): Boolean {
        if (this == BANG) return entries.size - index >= size && validLeader(entries[index + 1]) &&
            entries.subList(index, index + size) == members(entries[index + 1])
        val leader = entries[index]
        if (!validLeader(leader) || entries.size - index < size) return false
        if (this == TURTLES) return entries.subList(index + 1, index + size).all {
            it.id == TurtleFamily.BABY && kotlin.math.abs(it.x - leader.x) <= 255 && kotlin.math.abs(it.y - leader.y) <= 255
        }
        if (this == EYE) return entries[index + 1].let {
            it.id == id && !EyeWatcher.isMount(it) && it.x == leader.x && it.y == leader.y
        }
        return (1 until size).all { entries[index + it] == follower(leader, it) }
    }

    companion object {
        fun forSpecies(id: Int) = entries.firstOrNull { it.id == id }
    }
}

/** Index starts the serialized group; the editable controller can be later, as with Bang's middle core. */
internal data class EnemyPlacementRow(val index: Int, val enemy: EnemyEntry, val formation: EnemyFormation? = null,
    val eye: EnemyEntry? = null, val babies: List<EnemyEntry>? = null) {
    val individualDragonPart get() = enemy.id == EnemyFormation.DRAGON.id && formation == null
    val individualFlamePart get() = formation == null && EnemyFormation.forSpecies(enemy.id)?.isFlamePair == true
    val individualHibashiPart get() = enemy.id == EnemyFormation.HIBASHI.id && formation == null
    val individualKihunterPart get() = (enemy.id in KihunterPlacement.bodies || enemy.id in KihunterPlacement.wings) && formation == null
    val individualLavamanPart get() = enemy.id == EnemyFormation.LAVAMAN.id && formation == null
    val individualEvirPart get() = enemy.id in setOf(EvirFlight.BODY, EvirFlight.PROJECTILE) && formation == null
    val individualPuuPart get() = enemy.id == PuuRise.SPECIES && formation == null
    val individualEyePart get() = enemy.id == EyeWatcher.SPECIES && formation == null
    val individualKzanPart get() = enemy.id in setOf(KzanMotion.TOP, KzanMotion.BOTTOM) && formation == null
    val individualBangPart get() = enemy.id == BangChase.SPECIES && formation == null
    val individualMotherTurtle get() = enemy.id == TurtleFamily.MOTHER && formation == null
    val individualActorPart get() = formation == null && when (enemy.id) {
        RoomActor.DACHORA.id, RoomActor.SHAKTOOL.id, RoomActor.SHIP.id, RoomActor.SHIP_BOTTOM -> true
        else -> false
    }
    fun name(speciesName: String) = when {
        individualDragonPart -> if (enemy.extra2 == 0) "$speciesName body" else "$speciesName wings"
        individualFlamePart -> if (enemy.extra2 and 0x8000 == 0) "$speciesName body" else "$speciesName flames"
        individualHibashiPart -> if (enemy.extra3 == 0) "$speciesName flame" else "$speciesName hitbox"
        individualKihunterPart && enemy.id in KihunterPlacement.bodies -> "$speciesName body"
        individualLavamanPart -> "$speciesName ${lavamanRole(enemy.extra2)}"
        individualEvirPart && enemy.id == EvirFlight.BODY -> "$speciesName ${if (enemy.extra2 == 0) "body" else "arms"}"
        individualPuuPart -> "$speciesName ${if (enemy.extra2 == 0) "body" else "balloon"}"
        individualEyePart -> "$speciesName ${if (EyeWatcher.isMount(enemy)) "mount" else "watcher"}"
        individualKzanPart -> if (enemy.id == KzanMotion.TOP) "$speciesName top" else "Kzan lower collision piece"
        individualBangPart -> "$speciesName ${BangChase.role(enemy)}"
        individualMotherTurtle -> "$speciesName mother"
        individualActorPart -> when (enemy.id) {
            RoomActor.DACHORA.id -> if (enemy.extra2 and 0x8000 != 0) "$speciesName echo" else "$speciesName leader"
            RoomActor.SHIP.id -> "$speciesName upper hull"
            RoomActor.SHIP_BOTTOM -> if (enemy.extra3 == 0) "Ship lower hull" else "Ship entrance pad"
            else -> "$speciesName piece"
        }
        else -> formation?.label(speciesName) ?: speciesName
    }
    fun records(entry: EnemyEntry, replacementEye: EnemyEntry? = eye, replacementBabies: List<EnemyEntry>? = null): List<EnemyEntry> {
        if (formation == EnemyFormation.TURTLES && babies != null) {
            val moved = replacementBabies ?: babies.map { it.copy(x = it.x + entry.x - enemy.x, y = it.y + entry.y - enemy.y) }
            val activityChanged = (entry.properties xor enemy.properties) and 0x0800 != 0
            return listOf(entry) + moved.map { if (activityChanged) it.copy(properties = (it.properties and 0xF7FF) or (entry.properties and 0x0800)) else it }
        }
        return if (formation == EnemyFormation.EYE && replacementEye != null) listOf(entry, replacementEye.copy(x = entry.x, y = entry.y))
            else formation?.members(entry) ?: listOf(entry)
    }
}

internal fun lavamanRole(role: Int) = when (role) { 0 -> "head"; 1 -> "pillar"; 2 -> "hand"; else -> "custom part" }

internal fun enemyPlacementRows(entries: List<EnemyEntry>) = sequence {
    var index = 0
    while (index < entries.size) {
        val enemy = entries[index]
        val formation = EnemyFormation.forSpecies(enemy.id)?.takeIf { it.startsAt(entries, index) }
        val anchor = if (formation == EnemyFormation.BANG) entries[index + 1] else enemy
        yield(EnemyPlacementRow(index, anchor, formation, if (formation == EnemyFormation.EYE) entries[index + 1] else null,
            if (formation == EnemyFormation.TURTLES) entries.subList(index + 1, index + 5).toList() else null))
        index += formation?.size ?: 1
    }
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

internal object Sbug {
    val paths = mapOf(0 to "Straight", 1 to "Zigzag", 2 to "Toward Samus", 3 to "Wander until blocked",
        4 to "Wander with reversals", 5 to "Short bursts", 6 to "Away from Samus")
    val headings = mapOf(0x40 to "Up", 0x20 to "Up-right", 0x00 to "Right", 0xE0 to "Down-right",
        0xC0 to "Down", 0xA0 to "Down-left", 0x80 to "Left", 0x60 to "Up-left")
    val speeds = mapOf(0 to "Stationary", 1 to "Slow", 2 to "Medium", 3 to "Fast", 4 to "Very fast")

    fun headingLabel(angle: Int): String {
        val nearest = headings.getValue((angle + 0x10) and 0xE0)
        return headings[angle] ?: "Near ${nearest.lowercase()} · $" + angle.toString(16).uppercase().padStart(2, '0')
    }
}

internal object Spark {
    val modes = mapOf(0 to "Steady", 1 to "Intermittent", 2 to "Falling sparks")
    fun mode(entry: EnemyEntry) = entry.extra2 and 3

    // A negative base rolls a new timer on every reset. The inactive phase adds eight before the 16-bit countdown.
    fun frames(word: Int, inactive: Boolean = false): String {
        val extra = if (inactive) 8 else 0
        if (word >= 0x8000) return "${4 + extra}–${67 + extra}"
        return if (word + extra == 0) "65,536" else (word + extra).toString()
    }
}

internal enum class EnemyPlacementFlag(val label: String, private val bit: Int, clear: String, set: String) {
    ACTIVITY("Check for Samus", 0x0800, "Near the camera", "Even off-screen"),
    ENTRY("On room entry", 0x0100, "Visible", "Hidden"),
    DEFEAT("After defeat", 0x4000, "Stay defeated", "Respawn");

    val choices = mapOf(0 to clear, 1 to set)
    fun indexOf(entry: EnemyEntry) = if (entry.properties and bit == 0) 0 else 1
    fun apply(entry: EnemyEntry, choice: Int) = entry.copy(properties =
        if (choice == 0) entry.properties and bit.inv() else entry.properties or bit)
}

internal object AtomicSpin {
    val choices = mapOf(0 to "Up-right", 1 to "Up-left", 2 to "Down-left", 3 to "Down-right")
}

internal object ReflecFacing {
    val choices = mapOf(0 to "Left", 1 to "Up-left", 2 to "Up", 3 to "Up-right",
        4 to "Right", 5 to "Down-right", 6 to "Down", 7 to "Down-left")

    fun initialRecord(entry: EnemyEntry, parser: RomParser): Int? {
        if (entry.extra2 !in choices) return null
        val list = EnemySpritemap.initialListRecordAt(parser, 0xA3DC0B + 2 * entry.extra2) ?: return null
        val pc = parser.snesToPc(list)
        // Each native list first sets its reflection axis, then displays the selected surface.
        if (pc < 0 || pc + 8 > parser.getRomData().size || parser.readUInt16At(pc) != 0xDBC8) return null
        return list + 4
    }
}

internal object WorkRobotPose {
    val choices = mapOf(0 to "Neutral", 1 to "Lean left", 2 to "Lean right")
    // The native clamp accepts 0..3, but its pose pointer table only has three entries.
    fun indexOf(word: Int) = if (word in 0..3) word else 0
    fun display(word: Int) = choices[indexOf(word)] ?: customPlacementValue(word)
}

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

// Both Puyo and Choot decrement before testing the sign bit. $8000 counts down from $7FFF.
internal fun enemyDelayFrames(word: Int) = if (word <= 0x8000) word else 0

internal fun RomParser.placementWords(address: Int, count: Int, stride: Int = 2): Map<Int, Int> {
    val pc = snesToPc(address)
    if (pc + (count - 1) * stride + 2 > getRomData().size) return emptyMap()
    return (0 until count).associateWith { readUInt16At(pc + stride * it) }
}

internal enum class PatrolRadius(val speed: PlacementSpeed, private val table: Int, private val count: Int, val lastStartState: Int) {
    CACATAC(PlacementSpeed.CACATAC, 0xA29F36, 6, 2), OWTCH(PlacementSpeed.OWTCH, 0xA2A3DD, 8, 1);

    fun radii(parser: RomParser) = parser.placementWords(table, count)
    fun indexOf(entry: EnemyEntry) = if (this == OWTCH) entry.extra3 ushr 8 else entry.extra3 and 0xFF
    fun apply(entry: EnemyEntry, index: Int) = entry.copy(extra3 =
        if (this == OWTCH) (index shl 8) or (entry.extra3 and 0xFF) else (entry.extra3 and 0xFF00) or index)
}

internal fun owtchBurrowTimes(parser: RomParser) = parser.placementWords(0xA2A3ED, 6).mapValues { (_, frames) ->
    if (frames == 0) 65536 else frames
}

// The native distance comparison tests the sign of a 16-bit subtraction.
internal val enemyTriggerRange = 0..0x8000

/** A decrement followed by BPL expires after one step for negative values, except $8000 wraps positive first. */
internal fun enemyCountdownSteps(word: Int) = if (word > 0x8000) 1 else word + 1

private fun triggerSummary(word: Int, label: String) = when {
    word !in enemyTriggerRange -> "$label · ${customPlacementValue(word)}"
    word == 0 -> "$label off"
    else -> "$label < $word px"
}

internal object WallSpitter {
    val styles = mapOf(0 to "Timed spit", 1 to "Height-triggered spit")
    fun heightTriggered(entry: EnemyEntry) = entry.extra2 and 0xF != 0

    fun withStyle(entry: EnemyEntry, style: Int): EnemyEntry {
        if (heightTriggered(entry) == (style != 0)) return entry
        return entry.copy(extra2 = (entry.extra2 and 0xFFF0) or style)
    }

    fun fireballSpeed(parser: RomParser, index: Int, facingRight: Boolean): String {
        if (index !in 0..7) return customPlacementValue(index)
        // Each row of the native table contains left and right signed 8.8 velocities.
        val pc = parser.snesToPc(if (facingRight) 0x86DEB8 else 0x86DEB6) + index * 4
        if (pc + 2 > parser.getRomData().size) return customPlacementValue(index)
        val velocity = parser.readUInt16At(pc).toShort().toInt()
        return (kotlin.math.abs(velocity) / 256.0).toString().removeSuffix(".0") + " px/frame"
    }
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
    if (movement == EnemyMovement.SHUTTER) return ShutterPlacement.summary(entry, parser)
    if (movement == EnemyMovement.ROOM_ACTOR) return RoomActor.byId[entry.id]?.summary(entry)
    if (movement == EnemyMovement.PUU && entry.extra2 == 0) return "Body · Controls preceding balloon"
    if (movement == EnemyMovement.EVIR && entry.extra2 != 0) return "Arms · Follows previous Evir body"
    if (movement == EnemyMovement.LAVAMAN && entry.extra2 != 0) return "${lavamanRole(entry.extra2).replaceFirstChar { it.uppercase() }} · Linked enemy part"
    if (movement == EnemyMovement.HIBASHI && entry.extra3 != 0) return "Damage hitbox · Follows previous flame"
    if (EnemyFormation.forSpecies(entry.id)?.let { it.isFlamePair && !it.validLeader(entry) } == true) {
        return "Flames · Follows previous ${RomParser.enemyName(entry.id)}"
    }
    return buildList {
        when (movement) {
            EnemyMovement.TURTLE_FAMILY -> { add("Mother and four babies"); add("Wakes when a baby is disturbed") }
            EnemyMovement.BABY_TURTLE -> add(TurtleFamily.starts[entry.extra2]?.let { "Starts ${it.lowercase()}" } ?: customPlacementValue(entry.extra2))
            EnemyMovement.BANG -> {
                add(BangChase.movements.getValue(BangChase.movement(entry)))
                if (BangChase.movement(entry) != 0) add(BangChase.speeds(parser)[BangChase.speed(entry)] ?: customPlacementValue(BangChase.speed(entry)))
                add(EnemyPlacementFlag.ACTIVITY.choices.getValue(EnemyPlacementFlag.ACTIVITY.indexOf(entry)))
            }
            EnemyMovement.PUROMI -> {
                add(PuromiArc.directions[PuromiArc.direction(entry)] ?: customPlacementValue(PuromiArc.direction(entry)))
                add("${PuromiArc.radius(entry)} px radius")
                add("${PuromiArc.pause(entry)}-frame pause")
            }
            EnemyMovement.KZAN -> {
                add("${KzanMotion.distance(entry)} px drop")
                add("${KzanMotion.pauseFrames(entry)}-frame top pause")
                add(EnemyPlacementFlag.ACTIVITY.choices.getValue(EnemyPlacementFlag.ACTIVITY.indexOf(entry)))
            }
            EnemyMovement.EYE -> add("Watches Samus · Requires Morph Ball")
            EnemyMovement.OUM -> add("Bounces, then rolls · Turns at walls")
            EnemyMovement.PUU -> {
                add(if (entry.extra3 in 0..0x7FFF) "${entry.extra3} px grapple rise" else customPlacementValue(entry.extra3))
                add(EnemyPlacementFlag.ACTIVITY.choices.getValue(EnemyPlacementFlag.ACTIVITY.indexOf(entry)))
            }
            EnemyMovement.NINJA_PIRATE -> {
                add("${PlacementOrientation.NINJA_POST.choices.getValue(PlacementOrientation.NINJA_POST.indexOf(entry))} post")
                add(if (entry.extra3 == 0) "Stays at one post" else if (entry.extra3 in 1..255) "${entry.extra3} px post spacing" else customPlacementValue(entry.extra3))
                add(EnemyPlacementFlag.ACTIVITY.choices.getValue(EnemyPlacementFlag.ACTIVITY.indexOf(entry)))
            }
            EnemyMovement.POLYP -> {
                add("Lava-rock vent")
                add(EnemyPlacementFlag.ENTRY.choices.getValue(EnemyPlacementFlag.ENTRY.indexOf(entry)))
                add(EnemyPlacementFlag.ACTIVITY.choices.getValue(EnemyPlacementFlag.ACTIVITY.indexOf(entry)))
            }
            EnemyMovement.REFLEC -> add(ReflecFacing.choices[entry.extra2]?.let { "Faces ${it.lowercase()}" } ?: customPlacementValue(entry.extra2))
            EnemyMovement.EVIR -> add("Turns every ${EvirFlight.turnFrames(entry)} frames")
            EnemyMovement.LAVAMAN -> add(if (entry.extra3 and 0xFF == 0) "Attack disabled" else "Attack < ${entry.extra3 and 0xFF} px")
            EnemyMovement.FIREFLEA -> {
                add(FirefleaFlight.movements.getValue(FirefleaFlight.movement(entry)))
                add(FirefleaFlight.directions(entry).getValue(FirefleaFlight.direction(entry)))
                add(FirefleaFlight.radii(parser)[entry.extra3 ushr 8]?.let { "$it px radius" } ?: customPlacementValue(entry.extra3 ushr 8))
                add(FirefleaFlight.speedLabel(entry, parser, entry.extra3 and 0xFF))
            }
            EnemyMovement.FACE_BLOCK -> {
                if (entry.extra2 == 0) add("Decorative") else {
                    add(if (entry.extra2 in 1..0x7FFF) "Trigger < ${entry.extra2} px" else customPlacementValue(entry.extra2))
                    add("Samus on the ${FaceBlockTrigger.sides.getValue(FaceBlockTrigger.side(entry)).lowercase()}")
                }
            }
            EnemyMovement.KIHUNTER -> add(if (KihunterPlacement.form(entry) == 0) "Winged · Swoops at Samus below" else "Wingless · Hops and spits acid")
            EnemyMovement.SQUEEPT -> {
                SqueeptLeap.jumps(parser)?.let { add("Rises ${it.minOf { jump -> jump.minRise }}–${it.maxOf { jump -> jump.maxRise }} px") }
                add("Returns to launch point")
            }
            EnemyMovement.ALCOON -> {
                add("Buried · Emerges near landing point")
                add(EnemyPlacementFlag.ACTIVITY.choices.getValue(EnemyPlacementFlag.ACTIVITY.indexOf(entry)))
            }
            EnemyMovement.YARD -> add(YardCrawl.paths[entry.initParam] ?: customPlacementValue(entry.initParam))
            EnemyMovement.HIBASHI -> add("${enemyCountdownSteps(entry.extra2)}-frame pause between bursts")
            EnemyMovement.KAGO -> add("${enemyCountdownSteps(entry.extra2)} hits to break")
            EnemyMovement.RIDEABLE_PLATFORM -> {
                add(RideablePlatform.directions[entry.extra2]?.let { "Starts ${it.lowercase()}" } ?: customPlacementValue(entry.extra2))
                add(RideablePlatform.verticalSpeedLabel(parser, entry.extra3 ushr 8).let {
                    if (it == "Stay level") it else "Vertical $it"
                })
            }
            EnemyMovement.HOMING -> {
                add("Chases Samus")
                if (entry.id == 0xDD7F) add("Freeze at ${entry.extra3} ice damage")
                val activity = EnemyPlacementFlag.ACTIVITY
                add(activity.choices.getValue(activity.indexOf(entry)))
            }
            EnemyMovement.WORK_ROBOT -> {
                add("Area power")
                add("Inactive · ${WorkRobotPose.display(entry.extra2)}")
            }
            EnemyMovement.DEACTIVATED_ROBOT -> {
                add("Deactivated")
                add(WorkRobotPose.display(entry.extra2))
            }
            EnemyMovement.ATOMIC -> add(AtomicSpin.choices[entry.extra2]?.let { "$it spin" } ?: customPlacementValue(entry.extra2))
            EnemyMovement.DRAGON -> if (entry.extra2 != 0) add("Wings") else {
                add(dragonFireballOffset(parser)?.let { "Fireball Y ${entry.y - it}" } ?: "Rises to fire")
            }
            EnemyMovement.MULTIVIOLA -> {
                add(MultiviolaFlight.directionLabel(entry.extra2 and 0xFF))
                add(MultiviolaFlight.speedLabel(parser, entry.extra2, entry.extra3 and 0xFF))
            }
            EnemyMovement.BULL -> {
                val speed = BullCharge.speeds(parser)[entry.extra3]
                add(speed?.label ?: customPlacementValue(entry.extra3))
                val pace = BullCharge.paces(parser)[entry.extra2]
                add(pace?.buildupLabel(speed) ?: customPlacementValue(entry.extra2))
            }
            EnemyMovement.RINKA -> add(if (entry.extra2 == 0) "Placed launch point" else "Mother Brain arena vents")
            EnemyMovement.BOULDER -> {
                val motion = BoulderMotion.of(entry)
                add(motion.label)
                if (motion != BoulderMotion.ROLL) add("${entry.extra3 ushr 8} px drop")
                add(if (entry.extra2 ushr 8 == 0) "Right" else "Left")
                val width = entry.extra3 and 0xFF
                val height = entry.initParam and 0xFF
                add(if (width == 0 || height == 0) "Trigger off" else "$width × $height px trigger")
            }
            EnemyMovement.SBUG -> {
                val path = entry.extra3 ushr 8
                add(Sbug.paths[path] ?: customPlacementValue(path))
                add(Sbug.headingLabel(entry.extra2 ushr 8))
                add(Sbug.speeds[entry.extra2 and 0xFF] ?: customPlacementValue(entry.extra2 and 0xFF))
                add(triggerSummary(entry.extra3 and 0xFF, "Trigger"))
            }
            EnemyMovement.SPARK -> {
                val mode = Spark.mode(entry)
                add(Spark.modes[mode] ?: customPlacementValue(mode))
                when (mode) {
                    1 -> add("${Spark.frames(entry.extra3)} on / ${Spark.frames(entry.extra3, inactive = true)} off (frames)")
                    2 -> add("Every ${Spark.frames(entry.extra3)} frames")
                }
            }
            EnemyMovement.CRAWLER -> add(CrawlerSurface.of(entry).title)
            EnemyMovement.VIOLA -> add(ViolaPath.choices.getValue(ViolaPath.of(entry)))
            EnemyMovement.BOUNDED_PATROL -> add("X ${entry.extra2}–${entry.extra3}")
            EnemyMovement.GAMET -> {
                val range = GametSwarm.triggerRange(entry)
                add(if (range == 0) "Follower" else "Trigger < $range px")
            }
            EnemyMovement.BOYON -> {
                add(BoyonBounce.display(entry.extra2))
                add(triggerSummary(entry.extra3, "Trigger"))
            }
            EnemyMovement.PUYO -> {
                val pause = enemyDelayFrames(entry.extra2)
                add(if (pause == 0) "No pause" else "$pause-frame pause")
                add(triggerSummary(entry.extra3, "Long hops"))
            }
            else -> movement.orientation?.let {
                val side = it.choices.getValue(it.indexOf(entry))
                add(when (movement) {
                    EnemyMovement.HOPPER, EnemyMovement.LARGE_HOPPER, EnemyMovement.WALL_PIRATE,
                    EnemyMovement.WALL_SPITTER, EnemyMovement.YAPPING_MAW, EnemyMovement.CACATAC -> side
                    EnemyMovement.GEEGA -> "Flies ${side.lowercase()}"
                    else -> "Starts ${side.lowercase()}"
                })
            }
        }
        movement.horizontalTrigger?.let { trigger ->
            trigger.range(parser)?.let { add(triggerSummary(it, trigger.title)) }
            for (flag in trigger.flags) {
                add(if (flag == EnemyPlacementFlag.DEFEAT) {
                    if (flag.indexOf(entry) == 1) "Respawns" else "Stays defeated"
                } else flag.choices.getValue(flag.indexOf(entry)))
            }
        }
        movement.speed?.let {
            val value = it.display(parser, it.indexOf(entry), profile.canStartAfterLanding)
            add(if (movement == EnemyMovement.RIDEABLE_PLATFORM && value == "Stationary") "No horizontal travel" else value)
        }
        val patrolRadius = movement.patrolRadius
        if (patrolRadius != null && patrolRadius.speed.indexOf(entry) != 0) {
            val direction = entry.extra2 and 0xFF
            add(when (direction) {
                0 -> "Starts left"
                1 -> "Starts right"
                else -> customPlacementValue(direction)
            })
            val radius = patrolRadius.indexOf(entry)
            add(patrolRadius.radii(parser)[radius]?.let { "$it px each way" } ?: customPlacementValue(radius))
        }
        if (movement == EnemyMovement.OWTCH) {
            val time = entry.extra2 ushr 8
            add(owtchBurrowTimes(parser)[time]?.let { "$it frames underground" } ?: customPlacementValue(time))
        }
        if (movement == EnemyMovement.CHOOT) {
            val pattern = entry.extra2 ushr 8
            add(ChootGlide.patterns[pattern] ?: customPlacementValue(pattern))
            ChootGlide.heightChoices(parser, pattern)[entry.extra2 and 0xFF]?.let { add("$it px glide") }
            val delay = enemyDelayFrames(entry.extra3)
            add(if (delay == 0) "No delay" else "$delay-frame delay")
        }
        movement.piratePatrol?.let { patrol ->
            add(patrol.distanceSummary(entry.extra3))
            add(when (patrol) {
                PiratePatrol.WALL -> if (patrol.behavior(entry) == 0) "Quick jump" else "Slow jump"
                PiratePatrol.WALKING -> if (patrol.behavior(entry) == 0) "No flinch" else "Flinches near shots"
            })
        }
        if (movement == EnemyMovement.SKULTERA) add(SkulteraPath.display(entry.extra3))
        if (movement == EnemyMovement.WALL_SPITTER) {
            add(if (WallSpitter.heightTriggered(entry)) triggerSummary(entry.extra3 ushr 8, "Vertical range")
                else "${entry.extra2 ushr 8}-frame pause")
            add(WallSpitter.fireballSpeed(parser, entry.extra3 and 0xFF, PlacementOrientation.WALL_SPITTER.indexOf(entry) == 1))
        }
        if (movement == EnemyMovement.YAPPING_MAW) {
            add(if (entry.extra2 <= 32) "Lunge off" else triggerSummary(entry.extra2, "Lunge"))
        }
        if (movement.isPipeFlyer) add(if (EnemyPlacementFlag.ENTRY.indexOf(entry) == 1) "Starts hidden" else "Starts visible")
        if (movement.isPipeFlyer) {
            add(if (EnemyPlacementFlag.DEFEAT.indexOf(entry) == 1) "Respawns" else "Stays defeated")
        }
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
    WALL_PIRATE(1, false),
    GROUND_PIRATE(1, true);

    fun isFacingRight(entry: EnemyEntry): Boolean {
        val set = (entry.extra2 and parameter1Mask) != 0
        return set == rightWhenSet
    }

    fun applyFacing(entry: EnemyEntry, right: Boolean): EnemyEntry {
        if (right == isFacingRight(entry)) return entry
        val value = if (right == rightWhenSet) entry.extra2 or parameter1Mask else entry.extra2 and parameter1Mask.inv()
        return entry.copy(extra2 = value)
    }
}

internal fun enemyFacingFieldInfo(id: Int): EnemyFacingField? = when {
    PirateSpritemap.supports(id) -> if (id <= 0xF493) EnemyFacingField.WALL_PIRATE else EnemyFacingField.GROUND_PIRATE
    else -> null
}
