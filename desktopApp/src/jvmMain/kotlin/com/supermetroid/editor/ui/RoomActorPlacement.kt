package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.EnemySpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry
import com.supermetroid.editor.rom.ShipSpritemap

/** $A6:FB72 chooses one of four sites, two with separate lower halves. */
internal data class ZebetiteSites(val sites: List<IntRect>) : EnemyPlacementGuide {
    companion object {
        fun read(parser: RomParser): ZebetiteSites? {
            val pc = parser.snesToPc(0xA6FC03)
            if (pc + 48 > parser.getRomData().size) return null
            val boxes = mutableListOf<IntRect>()
            for (i in 0..3) {
                fun word(table: Int) = parser.readUInt16At(pc + 8 * table + 2 * i)
                val x = word(3)
                val height = word(1)
                if (height !in 1..256 || x < 8) return null
                fun box(y: Int) = IntRect(x - 8, y - height, x + 8, y + height)
                boxes += box(word(4))
                if (word(0) and 0x8000 != 0) boxes += box(word(5))
            }
            return ZebetiteSites(boxes)
        }
    }
}

/** Small, script-driven actors. Keep native table offsets as the choice keys. */
internal enum class RoomActor(
    val id: Int, val description: String, val aliases: String, val properties: Int = 0x2000,
    val parameter1: Int = 0, val parameter2: Int = 0, val label: String = "", val options: Map<Int, String> = emptyMap(),
    val activity: Boolean = false,
) {
    STEAM(0xE1FF, "Intermittent steam jet. The game staggers the first burst, then repeats it.",
        "vent jet smoke landing site ceres", label = "Jet direction", activity = true,
        options = mapOf(0 to "Up", 1 to "Left", 2 to "Down", 3 to "Right", 4 to "Rotating left", 5 to "Rotating right")),
    CERES_DOOR(0xE23F, "Ceres door graphics and collision. Requires the Ceres graphics layout and escape scripts.",
        "ceres hatch elevator overlay invisible wall", 0xA800, label = "Door role",
        options = mapOf(0 to "Faces right", 1 to "Faces left", 2 to "Elevator overlay", 3 to "Ridley room",
            4 to "Invisible wall", 5 to "Escape left wall", 6 to "Escape right wall")),
    ZEBETITE(0xE27F, "One controller runs all four Tourian barriers. The game spawns the lower halves and tracks destroyed barriers in events 3–5.",
        "zebetite barrier gate tourian regenerating"),
    ELEVATOR(0xD73F, "Place at the resting height. The room also needs an elevator door and activation tiles.",
        "lift station upper lower shaft", 0x2C00, parameter2 = 320, label = "Departure",
        options = mapOf(0 to "Down", 1 to "Up")),
    ETECOON(0xE5BF, "Wall-jump teacher. Wakes when Samus is nearby vertically. Its route uses the Green Brinstar shaft layout.",
        "wall jump teacher friendly animal monkey", 0x0C00, label = "Run-up",
        options = mapOf(0 to "Left", 1 to "Right", 2 to "Hop in center"), activity = true),
    DACHORA(0xE5FF, "Shinespark teacher with four echoes. Use a long runway and open shaft like the Dachora room.",
        "speed booster ostrich bird friendly animal shinespark", 0x0C00, parameter1 = 1, label = "Starts facing",
        options = mapOf(0 to "Left", 1 to "Right"), activity = true),
    ESCAPE_ETECOON(0xF2D3, "Rescue scene. Each role sets its own starting position in the Bomb Torizo room.",
        "escape animal rescue critter", label = "Escape role",
        options = mapOf(0 to "Run left", 2 to "Run right", 4 to "Wait for rescue"), activity = true),
    ESCAPE_DACHORA(0xF313, "Rescue scene. Reacts to rising acid and the animals' escape event in the Bomb Torizo room.",
        "escape animal rescue critter bird", 0x2400, activity = true),
    SIDEHOPPER(0xED7F, "Tourian remains. The drained pose crumbles on contact. The living version uses a scripted encounter.",
        "dust drained husk dead sidehopper", 0xA000, parameter1 = 2, label = "Start",
        options = mapOf(2 to "Already drained", 0 to "Alive in Tourian")),
    SIDEHOPPER_ALT(0xEDBF, "Alternate graphics header. Use Sidehopper Corpse for the original Tourian placements.",
        "dust drained husk dead sidehopper alternate", 0xA000, parameter1 = 2, label = "Start", options = SIDEHOPPER.options),
    ZOOMER(0xEDFF, "Drained Zoomer. Crumbles on contact using the shared Tourian corpse graphics.",
        "dust dead husk zoomer", 0xA000, label = "Pose", options = mapOf(0 to "Pose 1", 2 to "Pose 2", 4 to "Pose 3")),
    RIPPER(0xEE3F, "Drained Ripper. Crumbles on contact using the shared Tourian corpse graphics.",
        "dust dead husk", 0xA000, label = "Pose", options = mapOf(0 to "Pose 1", 2 to "Pose 2")),
    SKREE(0xEE7F, "Drained Skree. Crumbles on contact using the shared Tourian corpse graphics.",
        "dust dead husk", 0xA000, label = "Pose", options = ZOOMER.options),
    DUST_STATUE(0xED3F, "Crumbling statue. Requires the first enemy slot and the Dust Torizo room's background setup.",
        "dead torizo sand dust statue", 0x2800),
    SHAKTOOL(0xF07F, "Places both saws, four arm pieces and the head together. Allow room for the arm to roll.",
        "shaktool digger sand digging saw", label = "Curl",
        options = mapOf(0 to "Clockwise", 1 to "Counterclockwise")),
    SHIP(0xD07F, "Gunship with lower hull and entrance pad. Requires the first three slots and Landing Site scripts.",
        "samus ship gunship save refill landing site", 0x2400),
    GLASS(0xF0BF, "Glass Tunnel graphics and palettes. The tunnel's Power Bomb block and room scripts control the break.",
        "glass tube maridia noob tube crack", 0x2200),
    CHOZO(0xF0FF, "Chozo statue. Each script creates a hand at a fixed room tile and needs its original room layout.",
        "bowling alley acid statue gravity suit wrecked ship lower norfair", label = "Room script",
        options = mapOf(0 to "Bowling Alley", 2 to "Acid Statue")),
    STATUE(0xEFFF, "Golden Four entrance. The base spawns the decorations. The other records run room scripts.",
        "g4 golden four statues tourian entrance", label = "Statue role",
        options = mapOf(0 to "Base", 2 to "Ridley", 4 to "Phantoon"));

    fun profile() = EnemyPlacementProfile(EnemyMovement.ROOM_ACTOR, description, aliases,
        parameter1 = parameter1, parameter2 = parameter2, properties = properties, extendedPose = this == STEAM)

    fun choice(e: EnemyEntry) = when (this) {
        ETECOON -> e.extra3 and 255
        CHOZO -> e.extra3
        SHAKTOOL -> e.extra2 ushr 15
        else -> e.extra2
    }

    fun select(e: EnemyEntry, code: Int): EnemyEntry {
        if (code == choice(e)) return e
        return when (this) {
            ETECOON -> e.copy(extra3 = (e.extra3 and 0xFF00) or code)
            CHOZO -> e.copy(extra3 = code)
            SHAKTOOL -> e.copy(extra2 = (e.extra2 and 0x7FFF) or (code shl 15))
            // The original Ceres records mirror the role in init. Keep custom init words.
            CERES_DOOR -> e.copy(extra2 = code, initParam = if (e.initParam == e.extra2) code else e.initParam)
            ELEVATOR -> e.copy(extra2 = code, extra3 = when {
                e.extra2 == 0 && e.extra3 == 320 && code == 1 -> 24
                e.extra2 == 1 && e.extra3 == 24 && code == 0 -> 320
                else -> e.extra3
            })
            else -> e.copy(extra2 = code)
        }
    }

    fun summary(e: EnemyEntry): String {
        val value = options[choice(e)] ?: customPlacementValue(choice(e))
        return when (this) {
            ZEBETITE -> if (e.extra2 == 0) "Four barriers · Event sequence" else "Lower half · Spawned by controller"
            STEAM -> "Steam · $value"
            ELEVATOR -> "$value · Arrives from Y ${e.extra3}"
            ETECOON -> "$value · ${e.extra3 ushr 8} frame delay"
            DACHORA -> "Faces ${value.lowercase()} · Four echoes"
            ESCAPE_DACHORA -> "Escape run · ${activityLabel(e)}"
            DUST_STATUE -> "Crumble on contact · First slot"
            SHAKTOOL -> "$value · Seven linked pieces"
            SHIP -> "Hull and entrance pad · Three slots"
            GLASS -> "Glass Tunnel · Palette loader"
            else -> value
        }
    }

    private fun activityLabel(e: EnemyEntry) = EnemyPlacementFlag.ACTIVITY.let { it.choices.getValue(it.indexOf(e)) }

    fun record(e: EnemyEntry, parser: RomParser): Int? {
        val code = choice(e)
        if (options.isNotEmpty() && code !in options) return null
        return when (this) {
            STEAM -> listOf(0xA6F06D, 0xA6F0A1, 0xA6F0D5, 0xA6F109, 0xA6F0A1, 0xA6F109)[code]
            CERES_DOOR -> listOf(0xA6F59C, 0xA6F5EE, 0xA6F612, 0xA6F546, 0xA6F622, 0xA6F62C, 0xA6F636)[code]
            ELEVATOR -> 0xA394D6
            ETECOON -> 0xA7E8CE
            DACHORA -> if (code == 0) 0xA7F399 else 0xA7F45B
            ESCAPE_ETECOON -> listOf(0xB3E55A, 0xB3E586, 0xB3E5C6)[code / 2]
            ESCAPE_DACHORA -> 0xB3E968
            SIDEHOPPER, SIDEHOPPER_ALT -> if (code == 0) 0xA9ECE3 else 0xA9ECEF
            ZOOMER -> EnemySpritemap.initialListRecordAt(parser, 0xA9D86A + code)
            RIPPER -> EnemySpritemap.initialListRecordAt(parser, 0xA9D897 + code)
            SKREE -> EnemySpritemap.initialListRecordAt(parser, 0xA9D8C0 + code)
            DUST_STATUE -> 0xA9D6DC
            SHAKTOOL -> if (e.extra3 in 0..12 && e.extra3 % 2 == 0) EnemySpritemap.initialListRecordAt(parser, 0xAADEBF + e.extra3) else null
            CHOZO -> if (code == 0) 0xAAE45B else 0xAAE3A1
            else -> null
        }
    }

    /** These scripts replace authored coordinates. Zebetite shows the start of the sequence. */
    fun forcedStart(e: EnemyEntry, parser: RomParser): IntOffset? {
        fun word(address: Int): Int? {
            val pc = parser.snesToPc(address)
            return if (pc + 2 <= parser.getRomData().size) parser.readUInt16At(pc) else null
        }
        return when {
            this == ZEBETITE -> ZebetiteSites.read(parser)?.sites?.firstOrNull()?.center
            this == ESCAPE_ETECOON && e.extra2 in options ->
                IntOffset(word(0xB3E718 + e.extra2) ?: return null, word(0xB3E71E + e.extra2) ?: return null)
            (this == SIDEHOPPER || this == SIDEHOPPER_ALT) && e.extra2 == 0 ->
                IntOffset(word(0xA9D7FA) ?: return null, word(0xA9D800) ?: return null)
            else -> null
        }
    }

    fun guide(e: EnemyEntry, parser: RomParser, width: Int): EnemyPlacementGuide? {
        fun range(address: Int, opcode: Int = 0xA9): Int? {
            val pc = parser.snesToPc(address)
            if (pc + 3 > parser.getRomData().size || parser.readByteAt(pc) != opcode) return null
            return parser.readUInt16At(pc + 1).takeIf { it in 1..0x8000 }
        }
        fun area(x: Int, y: Int) = EnemyTriggerArea(IntRect(e.x - x + 1, e.y - y + 1, e.x + x, e.y + y))
        return when (this) {
            ZEBETITE -> if (e.extra2 == 0) ZebetiteSites.read(parser) else null
            ELEVATOR -> if (e.extra2 in options && e.y != e.extra3)
                EnemyTravelArrow(IntOffset(e.x, e.extra3), IntOffset(e.x, e.y)) else null
            ETECOON -> {
                val radius = range(0xA7E9BA) ?: return null
                if (width > 0) EnemyTriggerArea(IntRect(0, e.y - radius + 1, width, e.y + radius)) else null
            }
            DACHORA -> {
                val pc = parser.snesToPc(0xA7F585)
                if (e.extra2 !in options || pc + 3 > parser.getRomData().size ||
                    parser.readByteAt(pc) != 0xAD || parser.readUInt16At(pc + 1) != 0xF4C9) return null
                val x = parser.placementWords(0xA7F4C9, 1)[0]?.takeIf { it in 1..0x8000 } ?: return null
                area(x, range(0xA7F57B) ?: return null)
            }
            CERES_DOOR -> if (e.extra2 in 0..1) area(range(0xA6F64B, 0xC9) ?: return null,
                range(0xA6F65D, 0xC9) ?: return null) else null
            else -> null
        }
    }

    fun nativePosition(e: EnemyEntry): IntOffset? = when (this) {
        DACHORA -> IntOffset(96, 1704)
        ETECOON -> if (choice(e) in options) IntOffset(607 + choice(e) * 16, 2968) else null
        ESCAPE_ETECOON, ESCAPE_DACHORA -> IntOffset(224, 184)
        DUST_STATUE -> IntOffset(288, 148)
        SHAKTOOL -> IntOffset(168, 184)
        SHIP -> IntOffset(1152, 1144)
        GLASS -> IntOffset(128, 256)
        CHOZO -> when (choice(e)) { 0 -> IntOffset(1224, 394); 2 -> IntOffset(44, 154); else -> null }
        STATUE -> when (choice(e)) { 0 -> IntOffset(120, 184); 2 -> IntOffset(142, 85); 4 -> IntOffset(132, 136); else -> null }
        else -> null
    }

    companion object {
        const val SHIP_BOTTOM = ShipSpritemap.BOTTOM_SPECIES
        val byId = entries.associateBy { it.id }
    }
}

@Composable
internal fun RoomActorFields(
    actor: RoomActor, entry: EnemyEntry, parser: RomParser, editor: EditorState, slot: Int, update: (EnemyEntry) -> Unit,
) {
    val font = LocalEditorTheme.current.fontSize.value
    @Composable fun Hint(text: String, warning: Boolean = false) {
        Text(text, fontSize = font.detail, color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val code = actor.choice(entry)
    if (actor.options.isNotEmpty()) {
        PlacementChoice(actor.label, code, actor.options, customPlacementValue(code)) { update(actor.select(entry, it)) }
        if (code !in actor.options) Hint("Custom value. Choose a listed option to use a known script.", warning = true)
    }
    if (actor.activity) {
        val flag = EnemyPlacementFlag.ACTIVITY
        PlacementChoice("Activity", flag.indexOf(entry), flag.choices) { update(flag.apply(entry, it)) }
    }
    when (actor) {
        RoomActor.ETECOON -> {
            EditableNumberRow("Start delay", entry.extra3 ushr 8, 0..255, suffix = "frames", live = true,
                labelWidth = tilePropertiesLabelWidth()) { update(entry.copy(extra3 = (it shl 8) or code)) }
            Hint("Place one of each run-up together. The band shows the wake-up height across the room.")
        }
        RoomActor.DACHORA -> Hint("The shaded area wakes the bird. The four echoes follow its facing and activity.")
        RoomActor.ELEVATOR -> {
            EditableNumberRow("Arrival Y", entry.extra3, 0..65535, suffix = "px", live = true,
                labelWidth = tilePropertiesLabelWidth()) { update(entry.copy(extra3 = it)) }
            if (code in actor.options && entry.y != entry.extra3) Hint("The arrow shows the incoming ride from Arrival Y to Resting Y.")
            if ((code == 0 && entry.extra3 <= entry.y) || (code == 1 && entry.extra3 >= entry.y))
                Hint(if (code == 0) "Start arrivals below the platform." else "Start arrivals above the platform.", warning = true)
        }
        RoomActor.ZEBETITE -> {
            if (code != 0) {
                Hint("This is a lower half. The controller normally creates it at runtime.", warning = true)
                TextButton(onClick = { update(actor.select(entry, 0)) }) { Text("Use barrier controller", fontSize = font.detail) }
            } else {
                Hint("Events select the next site from right to left. The outlines show the fixed hitboxes. X and Y do not move them.")
                if (editor.workingEnemies.withIndex().any { it.index != slot && it.value.id == actor.id && it.value.extra2 == 0 })
                    Hint("Another controller already runs this sequence.", warning = true)
                if (editor.currentRoomId != 0xDD58) Hint("Requires the Tourian barrier room's layout and graphics.")
            }
        }
        RoomActor.STEAM -> if (code in 4..5) Hint("Rotation depends on the Ceres elevator room.")
        RoomActor.CERES_DOOR -> if (code in 0..1) Hint("The shaded area marks the door's proximity check.")
        RoomActor.CHOZO -> when (code) {
            0 -> Hint("Creates the hand at tile (74, 23) and a block at (23, 29). Moving the statue leaves those tiles fixed.")
            2 -> Hint("Creates the hand at tile (12, 29), independent of the statue's position.")
        }
        RoomActor.STATUE -> if (code != 0 && editor.workingEnemies.withIndex().none {
                it.index != slot && it.value.id == actor.id && it.value.extra2 == 0
            }) Hint("Add a Base record to draw the statue decorations.", warning = true)
        RoomActor.SHIP, RoomActor.DUST_STATUE -> if (slot != 0) Hint("This script needs the first enemy slot.", warning = true)
        RoomActor.SIDEHOPPER, RoomActor.SIDEHOPPER_ALT, RoomActor.ZOOMER, RoomActor.RIPPER, RoomActor.SKREE -> {
            val living = (actor == RoomActor.SIDEHOPPER || actor == RoomActor.SIDEHOPPER_ALT) && code == 0
            val owners = rememberEnemyGraphicsSlots(editor, editor.currentRoomId)?.occupied
            if (living) Hint("The living encounter checks the visibility of the first enemy in the room.")
            when {
                owners == null -> Hint("Uses the Tourian Sidehopper Corpse graphics.")
                RoomActor.SIDEHOPPER.id !in owners ->
                    Hint("Missing shared graphics. This pose needs the Sidehopper Corpse graphics from Tourian.", warning = true)
                living && RoomActor.SIDEHOPPER_ALT.id !in owners ->
                    Hint("The living pose also needs the large Sidehopper Corpse graphics.", warning = true)
            }
        }
        else -> Unit
    }
    if (actor != RoomActor.ZEBETITE) actor.forcedStart(entry, parser)?.let { start ->
        Hint("The game sets the starting position to (${start.x}, ${start.y}) regardless of X and Y.")
    }
    actor.nativePosition(entry)?.let { position ->
        if (position.x < editor.workingBlocksWide * 16 && position.y < editor.workingBlocksTall * 16 &&
            (position.x != entry.x || position.y != entry.y)) {
            TextButton(onClick = { update(entry.copy(x = position.x, y = position.y)) }) {
                Text("Use original position (${position.x}, ${position.y})", fontSize = font.detail)
            }
        }
    }
}
