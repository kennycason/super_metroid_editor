package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

/** $A2:E9DA uses separate growth states. $A2:EE1F and $A2:F11E share the mover layout. */
internal object ShutterPlacement {
    const val GROWING = 0xD4FF
    const val HORIZONTAL = 0xD57F
    val profiles = mapOf(
        GROWING to EnemyPlacementProfile(EnemyMovement.SHUTTER,
            "Extends once from 16 to 64 px. Place the small end just inside the ceiling or floor.",
            "door shutter growing gate early supers ice beam", parameter1 = 144, parameter2 = 16, init = 1,
            properties = 0xA800, poses = InitialPoseRecords(0xA2E998)),
        0xD53F to EnemyPlacementProfile(EnemyMovement.SHUTTER,
            "Vertical gate. Each shot moves it to the other end of its travel by default.",
            "door shutter 2 vertical shootable gate x-ray", parameter1 = 0x4004, init = 8,
            properties = 0xA800, extraProperties = 0xFFFF, poses = InitialPoseRecords(0xA2E9AA)),
        HORIZONTAL to EnemyPlacementProfile(EnemyMovement.SHUTTER,
            "Horizontal gate. Leave space on the travel side for the full 64 px bar.",
            "door shutter 2 (variant) horizontal shootable gate", parameter1 = 0x4004, init = 8,
            properties = 0xA800, extraProperties = 0xFFFF, poses = InitialPoseRecords(0xA2E9D4)),
        0xD5BF to EnemyPlacementProfile(EnemyMovement.SHUTTER,
            "Breakable vertical gate. Pair with a second gate moving the opposite way for a closing passage.",
            "door shutter 2 (variant 2) destroyable gate tourian escape", parameter1 = 0x2000, parameter2 = 16,
            init = 8, properties = 0xA800, extraProperties = 0x00FF, poses = InitialPoseRecords(0xA2E9AA)),
        0xD5FF to EnemyPlacementProfile(EnemyMovement.SHUTTER,
            "Rideable vertical platform. Moves when Samus gets close and carries her between stops.",
            "door shutter 2 (variant 3) kamer moving lift platform double chamber", parameter1 = 0x4001, parameter2 = 32,
            init = 0x108, properties = 0xA800, extraProperties = 0x0404, poses = InitialPoseRecords(0xA2EDE7)),
    )

    private val triggers = mapOf(0 to "Timer", 1 to "Samus nearby", 2 to "Immediately", 3 to "First shot", 4 to "Each shot")
    fun triggers(e: EnemyEntry) = if (e.id == GROWING) triggers.filterKeys { it <= 1 } else triggers
    fun trigger(e: EnemyEntry) = if (e.id == GROWING) e.initParam else e.extra2 and 255
    fun withTrigger(e: EnemyEntry, mode: Int): EnemyEntry {
        if (e.id == GROWING) return e.copy(initParam = mode)
        val wait = if (mode <= 1 && trigger(e) > 1 && e.extra3 == 0) 48 else e.extra3
        return e.copy(extra2 = (e.extra2 and 0xFF00) or mode, extra3 = wait)
    }
    fun directions(e: EnemyEntry) = when (e.id) {
        GROWING -> mapOf(0 to "Down", 1 to "Up")
        HORIZONTAL -> mapOf(0 to "Left", 1 to "Right")
        else -> mapOf(0 to "Up", 1 to "Down")
    }
    fun direction(e: EnemyEntry) = if (e.id == GROWING) e.extra1 else e.initParam ushr 8
    fun withDirection(e: EnemyEntry, code: Int) = if (e.id == GROWING) e.copy(extra1 = code)
        else e.copy(initParam = (code shl 8) or (e.initParam and 255))
    fun speed(e: EnemyEntry) = if (e.id == GROWING) e.extra3 and 255 else PlacementSpeed.SHUTTER.indexOf(e)
    fun withSpeed(e: EnemyEntry, code: Int) = if (e.id == GROWING) e.copy(extra3 = (e.extra3 and 0xFF00) or code)
        else PlacementSpeed.SHUTTER.apply(e, code)
    fun speedLabel(e: EnemyEntry, parser: RomParser, code: Int): String {
        if (e.id != GROWING) return PlacementSpeed.SHUTTER.display(parser, code, false)
        val pc = parser.snesToPc(0xA2EA56) + 4 * code
        if (code !in 0..23 || pc + 4 > parser.getRomData().size) return customPlacementValue(code)
        val pixels = parser.readUInt16At(pc) + parser.readUInt16At(pc + 2) / 65536.0
        return pixels.toString().removeSuffix(".0") + " px/frame"
    }

    fun stopLabel(code: Int) = when (code) {
        255 -> "Hold here"
        0 -> "Reverse"
        else -> "Wait ${code * 16 + 1} frames"
    }
    val stops = listOf(255, 0, 1, 2, 3, 4, 6, 8, 12, 16, 24, 32, 60).associateWith(::stopLabel)

    fun summary(e: EnemyEntry, parser: RomParser): String {
        val mode = triggers(e)[trigger(e)] ?: return customPlacementValue(trigger(e))
        val side = directions(e)[direction(e)] ?: return customPlacementValue(direction(e))
        val motion = if (e.id == GROWING) "Grows ${side.lowercase()}" else "$side ${e.extra2 ushr 8} px"
        return "$motion · $mode · ${speedLabel(e, parser, speed(e))}"
    }

    fun guide(e: EnemyEntry, height: Int): EnemyPlacementGuide? {
        val growing = e.id == GROWING
        if (trigger(e) !in triggers(e) || direction(e) !in 0..1 || speed(e) !in (if (growing) 0..23 else 1..64)) return null
        val distance = if (growing) 40 else e.extra2 ushr 8
        if (distance == 0) return null
        val delta = if ((direction(e) == 0) == growing) distance else -distance
        val start = IntOffset(e.x, e.y)
        val end = start + if (e.id == HORIZONTAL) IntOffset(delta, 0) else IntOffset(0, delta)
        val arrow = EnemyTravelArrow(start, end)
        val range = if (growing) e.extra2 else e.extra3
        if (trigger(e) != 1 || height <= 0) return arrow
        if (range !in 1..0x8000) return null
        return EnemyTriggerArea(IntRect(e.x - range + 1, 0, e.x + range, height), arrow)
    }
}

@Composable
internal fun ShutterFields(entry: EnemyEntry, parser: RomParser, update: (EnemyEntry) -> Unit) {
    val s = ShutterPlacement
    val growing = entry.id == s.GROWING
    val horizontal = entry.id == s.HORIZONTAL
    val mode = s.trigger(entry)
    val direction = s.direction(entry)
    PlacementChoice(if (growing) "Extends" else "First move", direction, s.directions(entry), customPlacementValue(direction)) {
        update(s.withDirection(entry, it))
    }
    if (!growing) {
        EditableNumberRow("Travel", entry.extra2 ushr 8, 0..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(entry.copy(extra2 = (it shl 8) or mode))
        }
    }
    val speed = s.speed(entry)
    val presets = if (growing) (0..23).toList() else PlacementSpeed.SHUTTER.presets
    PlacementChoice(if (growing) "Growth speed" else "Move speed", speed, presets.associateWith { s.speedLabel(entry, parser, it) },
        s.speedLabel(entry, parser, speed)) { update(s.withSpeed(entry, it)) }
    PlacementChoice("Start on", mode, s.triggers(entry), customPlacementValue(mode)) { update(s.withTrigger(entry, it)) }
    if (mode == 0 || mode == 1) {
        val wait = if (growing) entry.extra2 else entry.extra3
        val set = { n: Int -> update(if (growing) entry.copy(extra2 = n) else entry.copy(extra3 = n)) }
        if (mode == 1) EnemyTriggerRangeField("Trigger range", wait, 48, set)
        else EditableNumberRow("Start delay", wait, 0..65535, suffix = "frames", live = true,
            labelWidth = tilePropertiesLabelWidth(), onValueChange = set)
    }
    if (!growing) {
        val low = entry.extra1 and 255
        val high = entry.extra1 ushr 8
        PlacementChoice(if (horizontal) "Left stop" else "Top stop", low, s.stops, s.stopLabel(low)) {
            update(entry.copy(extra1 = (high shl 8) or it))
        }
        PlacementChoice(if (horizontal) "Right stop" else "Bottom stop", high, s.stops, s.stopLabel(high)) {
            update(entry.copy(extra1 = (it shl 8) or low))
        }
    }
    val activity = EnemyPlacementFlag.ACTIVITY
    PlacementChoice("Activity", activity.indexOf(entry), activity.choices) { update(activity.apply(entry, it)) }
    val hint = when {
        direction !in 0..1 || mode !in s.triggers(entry) -> "Custom setup. Choose a listed direction and trigger for the standard movement."
        !growing && (speed == 0 || entry.extra2 ushr 8 == 0) -> "Set travel and speed above zero to move."
        !growing && mode == 0 && entry.extra3 == 0 -> "A zero timer wraps to 65,536 frames. Choose Immediately to skip the delay."
        mode == 1 && (if (growing) entry.extra2 else entry.extra3) !in 1..0x8000 -> "Choose a trigger range from 1 to 32,768 px for the proximity guide."
        mode == 1 -> "The band shows the horizontal trigger range at any height."
        !growing && mode == 4 -> "Choose Hold here at both stops to alternate ends with each shot."
        else -> null
    }
    if (hint != null) Text(hint, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
