package com.supermetroid.editor.ui

import androidx.compose.foundation.clickable
import com.supermetroid.editor.asm.AsmRoomSelectorsSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectRoomStateConditionArgumentKind
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.WramComparison
import com.supermetroid.editor.data.WramReadWidth
import com.supermetroid.editor.rom.RoomStateCondition
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RoomStateSimulationContext
import com.supermetroid.editor.rom.SmEditGreyDoors
import com.supermetroid.editor.rom.baseSourceStateIndex

import com.supermetroid.editor.rom.displaySummary
import com.supermetroid.editor.rom.projectRoomStateCondition
import com.supermetroid.editor.rom.packedBossConditionArgument
import com.supermetroid.editor.rom.flattened
import com.supermetroid.editor.rom.matches

private fun vanillaEventSource(id: Int): String = when (id) {
    0 -> "In Pit Room (\$975C), the grey doors set this global flag as soon as five pirates are defeated. " +
        "To create the same trigger, select a grey door cap → Unlock when… → Set Zebes awake at enemy quota. " +
        "The room state is evaluated on entry."
    1 -> "The giant Metroid encounter in Tourian sets this after draining the Sidehopper."
    2 -> "The Mother Brain encounter sets this when the tank glass breaks."
    in 3..5 -> "Mother Brain’s room stores the number of destroyed Zebetites as a three-bit counter. This is bit ${id - 3}."
    in 6..9 -> "The matching statue’s animation in the Golden Four room sets this after its boss is defeated."
    0x0A -> "The Golden Four statue sequence opens the path to Tourian."
    0x0B -> "Breaking the glass tube in Maridia sets this flag."
    0x0C -> "The Lower Norfair Chozo statue sets this when it lowers the acid."
    0x0D -> "Shaktool sets this after clearing the passage."
    0x0E -> "Mother Brain’s escape sequence starts the timer. The first escape room also sets this flag."
    0x0F -> "The escape sequence in Bomb Torizo’s room sets this when the animals escape."
    in 0x10..0x13 -> "The enemy quota trigger in Tourian’s Metroid room ${id - 0x0F} records the clear."
    0x15 -> "The Speed Booster lava chase sets this when Samus outruns the lava."
    else -> "No verified vanilla trigger. Custom ASM can set this global flag."
}

/** Generated linkage names are useful in ASM, but too long for state rows and scope prompts. */
internal fun selectorRoutineCaption(roomId: Int, stateId: String, label: String): String =
    if (label == AsmRoomSelectorsSource.conditionName(roomId, stateId) + "_Predicate") "Custom predicate" else label

@Composable
internal fun SelectorConversionDialog(preview: com.supermetroid.editor.asm.AsmSelectorConversionPreview,
                                     area: Int, error: String?, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Convert recognized predicates?") },
        text = {
            Column(Modifier.roomListScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This replaces the marked handwritten predicates with typed selector data. The original code and notes are retained as comments. Other states and resource identities stay unchanged.")
                Text("The current draft cannot build. After conversion, the build executes the generated condition logic—not the original handwritten routine.")
                preview.selectors.order.forEachIndexed { index, id ->
                    if (id in preview.stateIds) Text("State ${index + 1}: ${preview.selectors.conditions.getValue(id).displaySummary(area)}")
                }
                Text("You can undo this conversion from either ASM or the room editor.")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Convert to typed selectors") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep source unchanged") } },
    )
}

internal data class ItemPickupConditionOption(
    val id: Int,
    val label: String,
)

@Composable
internal fun rememberItemPickupConditionOptions(editorState: EditorState, romParser: RomParser): List<ItemPickupConditionOption> {
    val basePlms = remember(romParser) {
        romParser.roomCatalog.rooms.associate { room ->
            val id = room.getRoomIdAsInt()
            id to romParser.parseRoomStatesWithData(id).distinctBy { it.plmSetPtr }
                .flatMap { romParser.parsePlmSet(it.plmSetPtr, decodeGreyDoors = false) }
        }
    }
    return remember(romParser, editorState, editorState.editVersion, editorState.patchVersion, editorState.asmPlmSourceBridge) {
        itemPickupConditionOptions(editorState, romParser, basePlms)
    }
}

internal fun itemPickupConditionOptions(
    editorState: EditorState,
    romParser: RomParser,
    basePlms: Map<Int, List<RomParser.PlmEntry>>,
): List<ItemPickupConditionOption> {
    val customNames = editorState.enabledCustomItemPlms().associate { it.plmId to it.item.name }
    val projectRooms = editorState.projectRoomInfos()
    return (projectRooms + romParser.roomCatalog.rooms).distinctBy { it.getRoomIdAsInt() }.flatMap { room ->
        val roomId = room.getRoomIdAsInt()
        val edits = editorState.project.rooms[editorState.project.roomKey(roomId)]
        val plms = if (edits == null && roomId in basePlms) basePlms.getValue(roomId) else {
            // A temporarily invalid ASM draft has no effective placements to offer.
            runCatching { editorState.effectivePlmsForRoom(roomId, romParser, allStates = true) }.getOrDefault(emptyList())
        }
        plms.mapNotNull { item ->
            val name = customNames[item.id] ?: RomParser.itemNameForPlm(item.id) ?: return@mapNotNull null
            if (item.param !in 0..0x1FF) return@mapNotNull null
            val id = item.param.toString(16).uppercase().padStart(3, '0')
            ItemPickupConditionOption(item.param, "$name — ${room.name} (${item.x}, ${item.y}) — ID \$$id")
        }
    }.distinctBy { it.id }
        .sortedWith(compareBy<ItemPickupConditionOption>({ !it.label.startsWith("Missile ") }, { it.id }))
}

internal data class IncomingDoorConditionOption(
    val pointer: Int? = null,
    val sourceDoor: com.supermetroid.editor.data.ProjectSourceDoorReference? = null,
    val label: String,
) {
    fun matches(condition: ProjectRoomStateCondition) = if (condition.sourceDoor != null) condition.sourceDoor == sourceDoor
        else condition.argument != null && condition.argument == pointer
    fun condition(negated: Boolean = false) = projectRoomStateCondition(
        ProjectRoomStateConditionKind.INCOMING_DOOR, pointer.takeIf { sourceDoor == null }, negated, sourceDoor = sourceDoor)
    companion object {
        fun native(pointer: Int, label: String = "Door $${pointer.toString(16).uppercase().padStart(4, '0')}") =
            IncomingDoorConditionOption(pointer = pointer, label = label)
        fun fromCondition(condition: ProjectRoomStateCondition) = condition.sourceDoor?.let {
            IncomingDoorConditionOption(sourceDoor = it, label = it.caption)
        } ?: native(requireNotNull(condition.argument))
    }
}

internal data class StateConditionKindPickerGroup(
    val title: String?,
    val kinds: List<ProjectRoomStateConditionKind>,
)

internal val STATE_CONDITION_KIND_PICKER_GROUPS = listOf(
    StateConditionKindPickerGroup(
        "World & room",
        listOf(
            ProjectRoomStateConditionKind.INCOMING_DOOR,
            ProjectRoomStateConditionKind.EVENT_SET,
            ProjectRoomStateConditionKind.ESCAPE_ACTIVE,
            ProjectRoomStateConditionKind.DOOR_BIT_SET,
            ProjectRoomStateConditionKind.CHOZO_BLOCK_DESTROYED,
            ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED,
        ),
    ),
    StateConditionKindPickerGroup(
        "Bosses",
        listOf(
            ProjectRoomStateConditionKind.AREA_MAIN_BOSS_DEAD,
            ProjectRoomStateConditionKind.AREA_BOSS_BIT_SET,
            ProjectRoomStateConditionKind.BOSS_DEFEATED,
        ),
    ),
    StateConditionKindPickerGroup(
        "Collected gear",
        listOf(
            ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED,
            ProjectRoomStateConditionKind.BEAM_COLLECTED,
            ProjectRoomStateConditionKind.MORPH_BALL_COLLECTED,
            ProjectRoomStateConditionKind.MORPH_BALL_AND_MISSILES,
            ProjectRoomStateConditionKind.POWER_BOMBS_COLLECTED,
            ProjectRoomStateConditionKind.SPEED_BOOSTER_COLLECTED,
        ),
    ),
    StateConditionKindPickerGroup(
        "Equipped gear",
        listOf(
            ProjectRoomStateConditionKind.EQUIPMENT_EQUIPPED,
            ProjectRoomStateConditionKind.BEAM_EQUIPPED,
        ),
    ),
    StateConditionKindPickerGroup(
        "Maximum capacity",
        listOf(
            ProjectRoomStateConditionKind.ENERGY_CAPACITY_AT_LEAST,
            ProjectRoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST,
            ProjectRoomStateConditionKind.SUPER_MISSILE_CAPACITY_AT_LEAST,
            ProjectRoomStateConditionKind.POWER_BOMB_CAPACITY_AT_LEAST,
            ProjectRoomStateConditionKind.RESERVE_CAPACITY_AT_LEAST,
        ),
    ),
    StateConditionKindPickerGroup(
        "Current health & ammo",
        listOf(
            ProjectRoomStateConditionKind.CURRENT_ENERGY_AT_LEAST,
            ProjectRoomStateConditionKind.CURRENT_MISSILES_AT_LEAST,
            ProjectRoomStateConditionKind.CURRENT_SUPER_MISSILES_AT_LEAST,
            ProjectRoomStateConditionKind.CURRENT_POWER_BOMBS_AT_LEAST,
            ProjectRoomStateConditionKind.CURRENT_RESERVE_ENERGY_AT_LEAST,
        ),
    ),
    StateConditionKindPickerGroup(
        "Advanced",
        listOf(ProjectRoomStateConditionKind.NEVER),
    ),
)

private val GREY_DOOR_CONDITION_KINDS = listOf(
    ProjectRoomStateConditionKind.EVENT_SET,
    ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED,
    ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED,
    ProjectRoomStateConditionKind.BOSS_DEFEATED,
    ProjectRoomStateConditionKind.ROOM_ENEMY_QUOTA_MET,
    ProjectRoomStateConditionKind.ESCAPE_ACTIVE,
    ProjectRoomStateConditionKind.WRAM_EQUALS,
    ProjectRoomStateConditionKind.NEVER,
)

private data class CollectedEquipmentOption(
    val label: String,
    val kind: ProjectRoomStateConditionKind,
    val argument: Int? = null,
    val legacyKind: ProjectRoomStateConditionKind? = null,
) {
    fun matches(condition: ProjectRoomStateCondition): Boolean =
        condition.kind == legacyKind || (condition.kind == kind && condition.argument == argument)
}

private val GREY_DOOR_EQUIPMENT_OPTIONS = (
    RoomStateCondition.EQUIPMENT_NAMES.map { (mask, label) ->
        val legacyKind = when (mask) {
            0x0004 -> ProjectRoomStateConditionKind.MORPH_BALL_COLLECTED
            0x2000 -> ProjectRoomStateConditionKind.SPEED_BOOSTER_COLLECTED
            else -> null
        }
        CollectedEquipmentOption(label, ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED, mask, legacyKind)
    } + RoomStateCondition.BEAM_NAMES.map { (mask, label) ->
        CollectedEquipmentOption(label, ProjectRoomStateConditionKind.BEAM_COLLECTED, mask)
    } + CollectedEquipmentOption("Power Bombs", ProjectRoomStateConditionKind.POWER_BOMBS_COLLECTED)
).sortedBy { it.label }

private val GREY_DOOR_EQUIPMENT_KINDS = GREY_DOOR_EQUIPMENT_OPTIONS.flatMap { listOfNotNull(it.kind, it.legacyKind) }.toSet()

internal fun stateConditionKindPickerLabel(kind: ProjectRoomStateConditionKind): String = when (kind) {
    ProjectRoomStateConditionKind.DEFAULT -> "Default"
    ProjectRoomStateConditionKind.INCOMING_DOOR -> "Entered through a specific door"
    ProjectRoomStateConditionKind.AREA_MAIN_BOSS_DEAD -> "Primary boss defeated (this area)"
    ProjectRoomStateConditionKind.NEVER -> "Never (always false)"
    ProjectRoomStateConditionKind.EVENT_SET -> "Event is set"
    ProjectRoomStateConditionKind.AREA_BOSS_BIT_SET -> "Boss flag set (this area)"
    ProjectRoomStateConditionKind.MORPH_BALL_COLLECTED -> "Morph Ball collected"
    ProjectRoomStateConditionKind.MORPH_BALL_AND_MISSILES -> "Morph Ball + missiles collected"
    ProjectRoomStateConditionKind.POWER_BOMBS_COLLECTED -> "Power Bombs collected"
    ProjectRoomStateConditionKind.SPEED_BOOSTER_COLLECTED -> "Speed Booster collected"
    ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED -> "Equipment collected"
    ProjectRoomStateConditionKind.BEAM_COLLECTED -> "Beam collected"
    ProjectRoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST -> "Missile capacity ≥ N"
    ProjectRoomStateConditionKind.SUPER_MISSILE_CAPACITY_AT_LEAST -> "Super Missile capacity ≥ N"
    ProjectRoomStateConditionKind.POWER_BOMB_CAPACITY_AT_LEAST -> "Power Bomb capacity ≥ N"
    ProjectRoomStateConditionKind.ENERGY_CAPACITY_AT_LEAST -> "Energy capacity ≥ N"
    ProjectRoomStateConditionKind.RESERVE_CAPACITY_AT_LEAST -> "Reserve capacity ≥ N"
    ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED -> "Specific item pickup collected"
    ProjectRoomStateConditionKind.BOSS_DEFEATED -> "Boss defeated (any area)"
    ProjectRoomStateConditionKind.EQUIPMENT_EQUIPPED -> "Equipment equipped"
    ProjectRoomStateConditionKind.BEAM_EQUIPPED -> "Beam equipped"
    ProjectRoomStateConditionKind.CURRENT_ENERGY_AT_LEAST -> "Current energy ≥ N"
    ProjectRoomStateConditionKind.CURRENT_MISSILES_AT_LEAST -> "Current missiles ≥ N"
    ProjectRoomStateConditionKind.CURRENT_SUPER_MISSILES_AT_LEAST -> "Current Super Missiles ≥ N"
    ProjectRoomStateConditionKind.CURRENT_POWER_BOMBS_AT_LEAST -> "Current Power Bombs ≥ N"
    ProjectRoomStateConditionKind.CURRENT_RESERVE_ENERGY_AT_LEAST -> "Current reserve energy ≥ N"
    ProjectRoomStateConditionKind.DOOR_BIT_SET -> "Persistent door flag set"
    ProjectRoomStateConditionKind.CHOZO_BLOCK_DESTROYED -> "Chozo block destroyed"
    ProjectRoomStateConditionKind.ESCAPE_ACTIVE -> "Escape active"
    ProjectRoomStateConditionKind.ROOM_ENEMY_QUOTA_MET -> "Room enemy quota met"
    ProjectRoomStateConditionKind.WRAM_EQUALS -> "WRAM comparison"
    ProjectRoomStateConditionKind.ALL_OF -> "All conditions (AND)"
    ProjectRoomStateConditionKind.ANY_OF -> "Any condition (OR)"
}

// ── State Condition Editor ─────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoomStateSimulatorDialog(
    states: List<Pair<String, ProjectRoomStateCondition>>,
    area: Int,
    itemPickupOptions: List<ItemPickupConditionOption>,
    onDismiss: () -> Unit,
    incomingDoorOptions: List<IncomingDoorConditionOption> = emptyList(),
    initialEntrance: IncomingDoorConditionOption? = null,
    destinationName: String? = null,
    arrival: @Composable (String, IncomingDoorConditionOption, (RoomStateSimulationContext) -> Unit) -> Unit = { _, _, _ -> },
) {
    var context by remember(states, area, incomingDoorOptions, initialEntrance) {
        mutableStateOf(RoomStateSimulationContext(area = area, maxEnergy = 99, currentEnergy = 99,
            incomingDoorPointer = initialEntrance?.pointer, incomingSourceDoor = initialEntrance?.sourceDoor))
    }
    val leaves = states.flatMap { it.second.flattened() }
        .filter { it.kind != ProjectRoomStateConditionKind.ALL_OF && it.kind != ProjectRoomStateConditionKind.ANY_OF }
    val unsupported = leaves.any { it.kind == ProjectRoomStateConditionKind.WRAM_EQUALS }
    val matches = states.map { !unsupported && it.second.matches(context) }
    val winner = matches.indexOfFirst { it }

    fun toggleSet(source: Set<Int>, value: Int, checked: Boolean): Set<Int> =
        if (checked) source + value else source - value

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(destinationName?.let { "Arrival in $it" } ?: "Simulate room load") },
        text = {
            Column(
                modifier = Modifier.requiredSizeIn(maxHeight = 680.dp).roomListScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    "Set the load-time values below. The first matching branch wins. The game skips later matches.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (unsupported) Text("These selectors read WRAM. A runtime snapshot is required to resolve this load.")
                states.forEachIndexed { index, (_, condition) ->
                    val status = when {
                        unsupported -> "unknown"
                        index == winner -> "SELECTED"
                        matches[index] -> "matches later"
                        else -> "does not match"
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = if (index == winner) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Text(
                                projectConditionLabel(condition, area),
                                fontSize = ROOM_INFO_BODY_FONT_SIZE,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                status,
                                fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                                fontWeight = if (index == winner) FontWeight.Bold else FontWeight.Normal,
                                color = if (index == winner) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Divider()
                Text("Inputs", fontWeight = FontWeight.SemiBold)

                // A door may affect FX, the background or scrolls even in a single-state room.
                val incomingDoors = incomingDoorOptions
                    .filter { it == initialEntrance || it.sourceDoor != null || it.pointer != null }
                    .distinctBy { it.sourceDoor ?: it.pointer }
                if (initialEntrance != null) {
                    Text(initialEntrance.label, fontSize = ROOM_INFO_BODY_FONT_SIZE)
                } else if (incomingDoors.isNotEmpty()) {
                    var expanded by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Incoming door", modifier = Modifier.width(130.dp), fontSize = ROOM_INFO_BODY_FONT_SIZE)
                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = it },
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().menuAnchor().clickable { expanded = true },
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.extraSmall,
                            ) {
                                Text(
                                    incomingDoors.firstOrNull { it.pointer == context.incomingDoorPointer && it.sourceDoor == context.incomingSourceDoor }?.label
                                        ?: "Choose entrance",
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    fontSize = ROOM_INFO_BODY_FONT_SIZE,
                                )
                            }
                            SearchableMenu(expanded, { expanded = false }, listOf(null) + incomingDoors,
                                label = { it?.label ?: "Choose entrance" }, placeholder = "Search incoming doors…",
                                selected = { it?.pointer == context.incomingDoorPointer && it?.sourceDoor == context.incomingSourceDoor },
                                onSelect = { door ->
                                    context = context.copy(incomingDoorPointer = door?.pointer, incomingSourceDoor = door?.sourceDoor)
                                })
                        }
                    }
                }

                val chosen = incomingDoors.firstOrNull {
                    it.pointer == context.incomingDoorPointer && it.sourceDoor == context.incomingSourceDoor
                }
                if (chosen != null && winner >= 0) arrival(states[winner].first, chosen) { sampled ->
                    // Use live values with the simulator's symbolic identity for a relocated entrance.
                    context = sampled.copy(incomingDoorPointer = chosen.pointer, incomingSourceDoor = chosen.sourceDoor)
                }
                if (incomingDoors.isEmpty()) Text("No readable incoming connections.", fontSize = ROOM_INFO_CAPTION_FONT_SIZE)

                val eventIds = buildSet {
                    leaves.filter { it.kind == ProjectRoomStateConditionKind.EVENT_SET }
                        .mapNotNullTo(this) { it.argument }
                    if (leaves.any { it.kind == ProjectRoomStateConditionKind.ESCAPE_ACTIVE }) add(0x0E)
                }
                eventIds.sorted().forEach { event ->
                    SimulatorCheckboxRow(
                        label = RoomStateCondition.EVENT_NAMES[event] ?: "Event \$${event.toString(16)}",
                        checked = event in context.events,
                        onCheckedChange = { context = context.copy(events = toggleSet(context.events, event, it)) },
                    )
                }

                val collectedEquipmentMasks = buildSet {
                    leaves.filter { it.kind == ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED }
                        .mapNotNullTo(this) { it.argument }
                    if (leaves.any { it.kind == ProjectRoomStateConditionKind.MORPH_BALL_COLLECTED ||
                            it.kind == ProjectRoomStateConditionKind.MORPH_BALL_AND_MISSILES }) add(0x0004)
                    if (leaves.any { it.kind == ProjectRoomStateConditionKind.SPEED_BOOSTER_COLLECTED }) add(0x2000)
                }
                collectedEquipmentMasks.forEach { mask ->
                    SimulatorMaskRow(
                        label = "${RoomStateCondition.EQUIPMENT_NAMES[mask] ?: "Equipment"} collected",
                        mask = mask,
                        value = context.collectedEquipment,
                        onValueChange = { context = context.copy(collectedEquipment = it) },
                    )
                }
                leaves.filter { it.kind == ProjectRoomStateConditionKind.EQUIPMENT_EQUIPPED }
                    .mapNotNull { it.argument }.distinct().forEach { mask ->
                        SimulatorMaskRow(
                            label = "${RoomStateCondition.EQUIPMENT_NAMES[mask] ?: "Equipment"} equipped",
                            mask = mask,
                            value = context.equippedEquipment,
                            onValueChange = { context = context.copy(equippedEquipment = it) },
                        )
                    }
                leaves.filter { it.kind == ProjectRoomStateConditionKind.BEAM_COLLECTED }
                    .mapNotNull { it.argument }.distinct().forEach { mask ->
                        SimulatorMaskRow(
                            label = "${RoomStateCondition.BEAM_NAMES[mask] ?: "Beam"} collected",
                            mask = mask,
                            value = context.collectedBeams,
                            onValueChange = { context = context.copy(collectedBeams = it) },
                        )
                    }
                leaves.filter { it.kind == ProjectRoomStateConditionKind.BEAM_EQUIPPED }
                    .mapNotNull { it.argument }.distinct().forEach { mask ->
                        SimulatorMaskRow(
                            label = "${RoomStateCondition.BEAM_NAMES[mask] ?: "Beam"} equipped",
                            mask = mask,
                            value = context.equippedBeams,
                            onValueChange = { context = context.copy(equippedBeams = it) },
                        )
                    }

                fun needs(kind: ProjectRoomStateConditionKind): Boolean = leaves.any { it.kind == kind }
                if (needs(ProjectRoomStateConditionKind.MORPH_BALL_AND_MISSILES) ||
                    needs(ProjectRoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST)
                ) SimulatorValueRow("Maximum missiles", context.maxMissiles) {
                    context = context.copy(maxMissiles = it)
                }
                if (needs(ProjectRoomStateConditionKind.CURRENT_MISSILES_AT_LEAST)) {
                    SimulatorValueRow("Current missiles", context.currentMissiles) {
                        context = context.copy(currentMissiles = it)
                    }
                }
                if (needs(ProjectRoomStateConditionKind.SUPER_MISSILE_CAPACITY_AT_LEAST)) {
                    SimulatorValueRow("Maximum Supers", context.maxSuperMissiles) {
                        context = context.copy(maxSuperMissiles = it)
                    }
                }
                if (needs(ProjectRoomStateConditionKind.CURRENT_SUPER_MISSILES_AT_LEAST)) {
                    SimulatorValueRow("Current Supers", context.currentSuperMissiles) {
                        context = context.copy(currentSuperMissiles = it)
                    }
                }
                if (needs(ProjectRoomStateConditionKind.POWER_BOMBS_COLLECTED) ||
                    needs(ProjectRoomStateConditionKind.POWER_BOMB_CAPACITY_AT_LEAST)
                ) SimulatorValueRow("Maximum Power Bombs", context.maxPowerBombs) {
                    context = context.copy(maxPowerBombs = it)
                }
                if (needs(ProjectRoomStateConditionKind.CURRENT_POWER_BOMBS_AT_LEAST)) {
                    SimulatorValueRow("Current Power Bombs", context.currentPowerBombs) {
                        context = context.copy(currentPowerBombs = it)
                    }
                }
                if (needs(ProjectRoomStateConditionKind.ENERGY_CAPACITY_AT_LEAST)) {
                    SimulatorValueRow("Maximum energy", context.maxEnergy) { context = context.copy(maxEnergy = it) }
                }
                if (needs(ProjectRoomStateConditionKind.CURRENT_ENERGY_AT_LEAST)) {
                    SimulatorValueRow("Current energy", context.currentEnergy) {
                        context = context.copy(currentEnergy = it)
                    }
                }
                if (needs(ProjectRoomStateConditionKind.RESERVE_CAPACITY_AT_LEAST)) {
                    SimulatorValueRow("Maximum reserve", context.maxReserveEnergy) {
                        context = context.copy(maxReserveEnergy = it)
                    }
                }
                if (needs(ProjectRoomStateConditionKind.CURRENT_RESERVE_ENERGY_AT_LEAST)) {
                    SimulatorValueRow("Current reserve", context.currentReserveEnergy) {
                        context = context.copy(currentReserveEnergy = it)
                    }
                }

                val itemLabels = itemPickupOptions.associate { it.id to it.label }
                leaves.filter { it.kind == ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED }
                    .mapNotNull { it.argument }.distinct().forEach { id ->
                        SimulatorCheckboxRow(
                            label = itemLabels[id] ?: "Item pickup ID \$${id.toString(16).uppercase().padStart(3, '0')}",
                            checked = id in context.collectedItemPickupIds,
                            onCheckedChange = {
                                context = context.copy(
                                    collectedItemPickupIds = toggleSet(context.collectedItemPickupIds, id, it)
                                )
                            },
                        )
                    }
                leaves.filter { it.kind == ProjectRoomStateConditionKind.DOOR_BIT_SET }
                    .mapNotNull { it.argument }.distinct().forEach { id ->
                        SimulatorCheckboxRow(
                            label = "Door bit \$${id.toString(16).uppercase().padStart(3, '0')} set",
                            checked = id in context.openedDoorIds,
                            onCheckedChange = {
                                context = context.copy(openedDoorIds = toggleSet(context.openedDoorIds, id, it))
                            },
                        )
                    }
                leaves.filter { it.kind == ProjectRoomStateConditionKind.CHOZO_BLOCK_DESTROYED }
                    .mapNotNull { it.argument }.distinct().forEach { id ->
                        SimulatorCheckboxRow(
                            label = "Chozo block \$${id.toString(16).uppercase().padStart(3, '0')} destroyed",
                            checked = id in context.destroyedChozoBlockIds,
                            onCheckedChange = {
                                context = context.copy(
                                    destroyedChozoBlockIds = toggleSet(context.destroyedChozoBlockIds, id, it)
                                )
                            },
                        )
                    }

                val bossRequirements = leaves.mapNotNull { leaf ->
                    when (leaf.kind) {
                        ProjectRoomStateConditionKind.AREA_MAIN_BOSS_DEAD -> area to 0x01
                        ProjectRoomStateConditionKind.AREA_BOSS_BIT_SET -> area to (leaf.argument ?: 0)
                        ProjectRoomStateConditionKind.BOSS_DEFEATED -> {
                            val packed = leaf.argument ?: 0
                            ((packed ushr 8) and 0xFF) to (packed and 0xFF)
                        }
                        else -> null
                    }
                }.distinct()
                bossRequirements.forEach { (bossArea, mask) ->
                    val currentBits = context.bossBitsByArea[bossArea] ?: 0
                    SimulatorCheckboxRow(
                        label = "${RoomStateCondition.BOSS_NAMES[bossArea to mask] ?: "Area $bossArea boss"} defeated",
                        checked = currentBits and mask != 0,
                        onCheckedChange = { checked ->
                            val updated = if (checked) currentBits or mask else currentBits and mask.inv()
                            context = context.copy(bossBitsByArea = context.bossBitsByArea + (bossArea to updated))
                        },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun SimulatorCheckboxRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.size(24.dp))
        Text(label, fontSize = ROOM_INFO_BODY_FONT_SIZE)
    }
}

@Composable
private fun SimulatorMaskRow(label: String, mask: Int, value: Int, onValueChange: (Int) -> Unit) {
    SimulatorCheckboxRow(
        label = label,
        checked = value and mask != 0,
        onCheckedChange = { checked -> onValueChange(if (checked) value or mask else value and mask.inv()) },
    )
}

@Composable
private fun SimulatorValueRow(label: String, value: Int, onValueChange: (Int) -> Unit) {
    EditableIntRow(label = label, value = value, min = 0, max = 0xFFFF, live = true, onValueChange = onValueChange)
}

internal fun projectConditionLabel(condition: ProjectRoomStateCondition, area: Int): String =
    condition.displaySummary(area)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StateConditionEditor(
    condition: ProjectRoomStateCondition,
    area: Int,
    incomingDoors: List<IncomingDoorConditionOption>,
    itemPickupOptions: List<ItemPickupConditionOption>,
    onChange: (ProjectRoomStateCondition) -> Unit,
    onOpenBuilder: (() -> Unit)? = null,
    forGreyDoor: Boolean = false,
    liveNumbers: Boolean = false,
) {
    if (condition.kind == ProjectRoomStateConditionKind.ALL_OF ||
        condition.kind == ProjectRoomStateConditionKind.ANY_OF
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
            shape = MaterialTheme.shapes.extraSmall,
        ) {
            Column(Modifier.padding(horizontal = 7.dp, vertical = 5.dp)) {
                Text(projectConditionLabel(condition, area), fontSize = ROOM_INFO_BODY_FONT_SIZE)
                if (onOpenBuilder != null) {
                    TextButton(
                        onClick = onOpenBuilder,
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp),
                    ) { Text("Edit compound logic…", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
                }
            }
        }
        return
    }
    val equipmentPicker = forGreyDoor && condition.kind in GREY_DOOR_EQUIPMENT_KINDS
    val selectedKind = if (equipmentPicker) ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED else condition.kind
    val availableGroups = if (forGreyDoor) {
        listOf(StateConditionKindPickerGroup(null, GREY_DOOR_CONDITION_KINDS))
    } else {
        STATE_CONDITION_KIND_PICKER_GROUPS.mapNotNull { group ->
            val kinds = group.kinds.filter { kind ->
                kind != ProjectRoomStateConditionKind.INCOMING_DOOR || incomingDoors.isNotEmpty() || condition.kind == kind
            }
            group.copy(kinds = kinds).takeIf { kinds.isNotEmpty() }
        }
    }
    var kindExpanded by remember(condition.kind) { mutableStateOf(false) }

    fun selectKind(kind: ProjectRoomStateConditionKind): ProjectRoomStateCondition {
        if (kind == selectedKind) return condition
        return when (kind) {
            ProjectRoomStateConditionKind.INCOMING_DOOR -> incomingDoors.first().condition()
            ProjectRoomStateConditionKind.WRAM_EQUALS ->
                projectRoomStateCondition(kind, wramComparison = WramComparison(0x7E0000, WramReadWidth.BYTE, 0))
            else -> {
                val argument = when (kind) {
                    ProjectRoomStateConditionKind.AREA_BOSS_BIT_SET ->
                        RoomStateCondition.BOSS_NAMES.keys.firstOrNull { it.first == area }?.second ?: 1
                    ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED, ProjectRoomStateConditionKind.EQUIPMENT_EQUIPPED ->
                        RoomStateCondition.EQUIPMENT_NAMES.keys.first()
                    ProjectRoomStateConditionKind.BEAM_COLLECTED, ProjectRoomStateConditionKind.BEAM_EQUIPPED ->
                        RoomStateCondition.BEAM_NAMES.keys.first()
                    ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED -> itemPickupOptions.firstOrNull()?.id ?: 0
                    ProjectRoomStateConditionKind.BOSS_DEFEATED -> {
                        val first = RoomStateCondition.BOSS_NAMES.keys.first()
                        packedBossConditionArgument(first.first, first.second)
                    }
                    else -> null
                }
                projectRoomStateCondition(kind, argument)
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Condition",
            fontSize = ROOM_INFO_BODY_FONT_SIZE,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(100.dp),
        )
        ExposedDropdownMenuBox(
            expanded = kindExpanded,
            onExpandedChange = { kindExpanded = it },
            modifier = Modifier.weight(1f),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().menuAnchor().clickable { kindExpanded = true },
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.extraSmall,
            ) {
                Text(
                    stateConditionKindPickerLabel(selectedKind),
                    fontSize = ROOM_INFO_BODY_FONT_SIZE,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
            SearchableMenu(kindExpanded, { kindExpanded = false }, availableGroups.flatMap { it.kinds },
                label = ::stateConditionKindPickerLabel, selected = { it == selectedKind },
                group = { kind -> availableGroups.firstOrNull { kind in it.kinds }?.title },
                placeholder = "Search conditions…", onSelect = { onChange(selectKind(it)) })
        }
    }

    val arguments: List<Pair<Int, String>> = if (equipmentPicker) {
        GREY_DOOR_EQUIPMENT_OPTIONS.mapIndexed { index, gear -> index to gear.label }
    } else when (condition.kind) {
        ProjectRoomStateConditionKind.EVENT_SET -> RoomStateCondition.EVENT_NAMES.entries
            .sortedBy { it.key }.map { it.key to it.value }
        ProjectRoomStateConditionKind.AREA_BOSS_BIT_SET -> RoomStateCondition.BOSS_FLAG_MASKS.map { mask ->
            mask to (RoomStateCondition.BOSS_NAMES[area to mask]
                ?: "Custom boss flag \$${mask.toString(16).uppercase().padStart(2, '0')}")
        }
        ProjectRoomStateConditionKind.INCOMING_DOOR -> incomingDoors.mapIndexed { index, door -> index to door.label }
        ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED ->
            RoomStateCondition.EQUIPMENT_NAMES.map { it.key to it.value }
        ProjectRoomStateConditionKind.BEAM_COLLECTED ->
            RoomStateCondition.BEAM_NAMES.map { it.key to it.value }
        ProjectRoomStateConditionKind.EQUIPMENT_EQUIPPED ->
            RoomStateCondition.EQUIPMENT_NAMES.map { it.key to it.value }
        ProjectRoomStateConditionKind.BEAM_EQUIPPED ->
            RoomStateCondition.BEAM_NAMES.map { it.key to it.value }
        ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED -> itemPickupOptions.map { it.id to it.label }
        ProjectRoomStateConditionKind.BOSS_DEFEATED -> ROOM_AREA_NAMES.indices.flatMap { bossArea ->
            RoomStateCondition.BOSS_FLAG_MASKS.mapNotNull { mask ->
                val name = RoomStateCondition.BOSS_NAMES[bossArea to mask]
                    ?: if (forGreyDoor) return@mapNotNull null
                    else "Custom boss flag \$${mask.toString(16).uppercase().padStart(2, '0')}"
                packedBossConditionArgument(bossArea, mask) to "${ROOM_AREA_NAMES[bossArea]} — $name"
            }
        }
        else -> emptyList()
    }
    if (arguments.isNotEmpty()) {
        var argumentExpanded by remember(condition.kind, condition.argument) { mutableStateOf(false) }
        val selectedLabel = when {
            equipmentPicker -> GREY_DOOR_EQUIPMENT_OPTIONS.firstOrNull { it.matches(condition) }?.label
            condition.kind == ProjectRoomStateConditionKind.INCOMING_DOOR ->
                incomingDoors.firstOrNull { it.matches(condition) }?.label ?: condition.sourceDoor?.caption
                    ?: "Door $${(condition.argument ?: 0).toString(16).uppercase()} (not currently incoming)"
            else -> arguments.firstOrNull { it.first == condition.argument }?.second
        }
            ?: if (condition.kind == ProjectRoomStateConditionKind.EVENT_SET) {
                "Event \$${(condition.argument ?: 0).toString(16).uppercase().padStart(2, '0')}"
            } else "Custom \$${(condition.argument ?: 0).toString(16).uppercase()}"
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (selectedKind) {
                    ProjectRoomStateConditionKind.EVENT_SET -> "Event"
                    ProjectRoomStateConditionKind.AREA_BOSS_BIT_SET -> "Boss"
                    ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED -> "Equipment"
                    ProjectRoomStateConditionKind.BEAM_COLLECTED -> "Beam"
                    ProjectRoomStateConditionKind.EQUIPMENT_EQUIPPED -> "Equipment"
                    ProjectRoomStateConditionKind.BEAM_EQUIPPED -> "Beam"
                    ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED -> "Pickup"
                    ProjectRoomStateConditionKind.BOSS_DEFEATED -> "Boss"
                    else -> "Door"
                },
                fontSize = ROOM_INFO_BODY_FONT_SIZE,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(100.dp),
            )
            ExposedDropdownMenuBox(
                expanded = argumentExpanded,
                onExpandedChange = { argumentExpanded = it },
                modifier = Modifier.weight(1f),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().menuAnchor().clickable { argumentExpanded = true },
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.extraSmall,
                ) {
                    Text(
                        selectedLabel,
                        fontSize = ROOM_INFO_BODY_FONT_SIZE,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
                SearchableMenu(argumentExpanded, { argumentExpanded = false }, arguments,
                    label = { if (condition.kind == ProjectRoomStateConditionKind.BOSS_DEFEATED) it.second.substringAfter(" — ") else it.second },
                    group = { if (condition.kind == ProjectRoomStateConditionKind.BOSS_DEFEATED) ROOM_AREA_NAMES[it.first ushr 8] else null },
                    selected = { it.second == selectedLabel },
                    placeholder = "Search by name…", width = 420.dp,
                    onSelect = { (value, _) ->
                        onChange(when {
                            equipmentPicker -> {
                                val equipment = GREY_DOOR_EQUIPMENT_OPTIONS[value]
                                if (equipment.matches(condition)) condition
                                else projectRoomStateCondition(equipment.kind, equipment.argument, condition.negated)
                            }
                            condition.kind == ProjectRoomStateConditionKind.INCOMING_DOOR ->
                                incomingDoors[value].condition(condition.negated)
                            else -> projectRoomStateCondition(condition.kind, value, condition.negated)
                        })
                    })
            }
        }
    }

    if (condition.argumentKind == ProjectRoomStateConditionArgumentKind.CAPACITY) {
        EditableIntRow(
            label = "Minimum",
            value = condition.argument ?: 0,
            min = 0,
            max = 0xFFFF,
            live = liveNumbers,
            onValueChange = { value ->
                onChange(projectRoomStateCondition(condition.kind, value, condition.negated))
            },
        )
    }

    if (condition.argumentKind == ProjectRoomStateConditionArgumentKind.EVENT_ID) {
        EditableIntRow(
            label = "Event ID",
            value = condition.argument ?: 0,
            min = 0,
            max = if (forGreyDoor) SmEditGreyDoors.MAX_EVENT_ID else 0xFF,
            live = liveNumbers,
            onValueChange = { value ->
                onChange(projectRoomStateCondition(condition.kind, value, condition.negated))
            },
        )
        if (!forGreyDoor) {
            val outsideEvents = (condition.argument ?: 0) >= 0x40
            Text(
                if (outsideEvents) "This ID reads outside the vanilla event table (\$00–\$3F)."
                else "Global flag checked when this room loads.",
                fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                color = if (outsideEvents) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val eventId = condition.argument ?: 0
        if (eventId in 0..0x3F) {
            var explain by remember(eventId) { mutableStateOf(false) }
            TextButton(onClick = { explain = !explain }, contentPadding = PaddingValues(0.dp)) {
                Text(if (explain) "Hide vanilla trigger" else "Where is this set?", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
            }
            if (explain) Text(vanillaEventSource(eventId), fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
        }
    }

    if (condition.argumentKind == ProjectRoomStateConditionArgumentKind.DOOR_BIT_INDEX ||
        condition.argumentKind == ProjectRoomStateConditionArgumentKind.CHOZO_BLOCK_BIT_INDEX
    ) {
        EditableIntRow(
            label = if (condition.argumentKind == ProjectRoomStateConditionArgumentKind.DOOR_BIT_INDEX) {
                "Door ID"
            } else {
                "Block ID"
            },
            value = condition.argument ?: 0,
            min = 0,
            max = 0x1FF,
            live = liveNumbers,
            onValueChange = { value ->
                onChange(projectRoomStateCondition(condition.kind, value, condition.negated))
            },
        )
    }

    condition.wramComparison?.let { comparison ->
        fun update(updated: WramComparison) = onChange(condition.copy(wramComparison = updated))
        EditableHexRow("WRAM address", comparison.address, byteCount = 3, live = liveNumbers) {
            update(comparison.copy(address = it))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(100.dp))
            Checkbox(
                checked = comparison.width == WramReadWidth.WORD,
                onCheckedChange = { word ->
                    val width = if (word) WramReadWidth.WORD else WramReadWidth.BYTE
                    val mask = if (comparison.mask == comparison.width.fullMask) width.fullMask else comparison.mask
                    update(comparison.copy(width = width, mask = mask))
                },
                modifier = Modifier.size(24.dp),
            )
            Text("Read a 16-bit word", fontSize = ROOM_INFO_BODY_FONT_SIZE)
        }
        EditableHexRow("Mask", comparison.mask, comparison.width.byteCount,
            suffix = if (comparison.mask == comparison.width.fullMask) " (all bits)" else "",
            live = liveNumbers,
        ) { update(comparison.copy(mask = it)) }
        EditableHexRow("Value", comparison.value, comparison.width.byteCount, live = liveNumbers) {
            update(comparison.copy(value = it))
        }
        comparison.validationError()?.let { message ->
            Text(message, fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.error)
        }
    }

    if (condition.kind == ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED) {
        Text(
            "Checks the save bit for this pickup.",
            fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 100.dp, top = 1.dp),
        )
    }

    if (condition.kind == ProjectRoomStateConditionKind.AREA_BOSS_BIT_SET ||
        condition.kind == ProjectRoomStateConditionKind.BOSS_DEFEATED && !forGreyDoor
    ) {
        Text(
            "Named bosses are verified vanilla flags; custom flags are available for ASM hacks.",
            fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 100.dp, top = 1.dp),
        )
    }

    if (condition.kind != ProjectRoomStateConditionKind.DEFAULT) {
        val invertLabel = when (condition.kind) {
            ProjectRoomStateConditionKind.EVENT_SET -> "Not set instead"
            ProjectRoomStateConditionKind.INCOMING_DOOR -> "Entered through any other door"
            ProjectRoomStateConditionKind.AREA_MAIN_BOSS_DEAD,
            ProjectRoomStateConditionKind.AREA_BOSS_BIT_SET,
            ProjectRoomStateConditionKind.BOSS_DEFEATED -> "Boss is not defeated"
            ProjectRoomStateConditionKind.EQUIPMENT_EQUIPPED,
            ProjectRoomStateConditionKind.BEAM_EQUIPPED -> "Not equipped instead"
            ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED,
            ProjectRoomStateConditionKind.BEAM_COLLECTED,
            ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED,
            ProjectRoomStateConditionKind.MORPH_BALL_COLLECTED,
            ProjectRoomStateConditionKind.POWER_BOMBS_COLLECTED,
            ProjectRoomStateConditionKind.SPEED_BOOSTER_COLLECTED -> "Not collected instead"
            ProjectRoomStateConditionKind.DOOR_BIT_SET -> "Door bit is not set"
            ProjectRoomStateConditionKind.CHOZO_BLOCK_DESTROYED -> "Block is still intact"
            ProjectRoomStateConditionKind.ESCAPE_ACTIVE -> "Escape is not active"
            ProjectRoomStateConditionKind.ROOM_ENEMY_QUOTA_MET -> "Room enemy quota is incomplete"
            ProjectRoomStateConditionKind.WRAM_EQUALS -> "Value does not match"
            else -> if (condition.argumentKind == ProjectRoomStateConditionArgumentKind.CAPACITY) {
                "Below this value instead"
            } else {
                "Invert this condition"
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(100.dp))
            Checkbox(
                checked = condition.negated,
                onCheckedChange = { inverted ->
                    onChange(projectRoomStateCondition(
                        condition.kind, condition.argument, inverted,
                        sourceDoor = condition.sourceDoor, wramComparison = condition.wramComparison,
                    ))
                },
                modifier = Modifier.size(24.dp),
            )
            Text(invertLabel, fontSize = ROOM_INFO_BODY_FONT_SIZE)
        }
    }
    if (onOpenBuilder != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                onClick = onOpenBuilder,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                modifier = Modifier.height(24.dp),
            ) { Text("Build AND / OR logic…", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
        }
    }
}

@Composable
internal fun ConditionBuilderDialog(
    initialCondition: ProjectRoomStateCondition,
    area: Int,
    incomingDoors: List<IncomingDoorConditionOption>,
    itemPickupOptions: List<ItemPickupConditionOption>,
    onDismiss: () -> Unit,
    forGreyDoor: Boolean = false,
    extraControls: @Composable () -> Unit = {},
    onApply: (ProjectRoomStateCondition) -> Unit,
) {
    var condition by remember(initialCondition) { mutableStateOf(initialCondition) }
    val invalidNumbers = remember { mutableStateMapOf<Any, Unit>() }
    val validCondition = if (forGreyDoor) runCatching {
        SmEditGreyDoors.validateCondition(condition)
    }.isSuccess else com.supermetroid.editor.rom.SmEditCompiledRoomStateConditionFormat.conditionTreeIsValid(condition)
    val valid = invalidNumbers.isEmpty() && validCondition
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (forGreyDoor) "Grey door unlock logic" else "Condition logic") },
        text = {
            Column(
                modifier = Modifier.requiredSizeIn(maxHeight = 620.dp).roomListScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (forGreyDoor) "The cap checks this rule while the room is active."
                    else "Build the load-time test as nested AND / OR groups. This entire expression " +
                        "is evaluated before the room graph moves to the next ELSE IF.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (condition.kind != ProjectRoomStateConditionKind.ALL_OF &&
                    condition.kind != ProjectRoomStateConditionKind.ANY_OF
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = {
                            condition = projectRoomStateCondition(
                                ProjectRoomStateConditionKind.ALL_OF,
                                children = listOf(
                                    condition,
                                    projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0),
                                ),
                            )
                        }) { Text("Add AND") }
                        TextButton(onClick = {
                            condition = projectRoomStateCondition(
                                ProjectRoomStateConditionKind.ANY_OF,
                                children = listOf(
                                    condition,
                                    projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0),
                                ),
                            )
                        }) { Text("Add OR") }
                    }
                }
                CompositionLocalProvider(LocalInvalidNumberInputs provides invalidNumbers) {
                    ConditionExpressionNodeEditor(
                        condition = condition,
                        area = area,
                        incomingDoors = incomingDoors,
                        itemPickupOptions = itemPickupOptions,
                        depth = 0,
                        forGreyDoor = forGreyDoor,
                        onChange = { condition = it },
                    )
                }
                if (invalidNumbers.isEmpty()) {
                    Text(
                        "Preview: ${projectConditionLabel(condition, area)}",
                        fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                        color = if (validCondition) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
                extraControls()
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onApply(condition) }) { Text("Apply logic") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConditionExpressionNodeEditor(
    condition: ProjectRoomStateCondition,
    area: Int,
    incomingDoors: List<IncomingDoorConditionOption>,
    itemPickupOptions: List<ItemPickupConditionOption>,
    depth: Int,
    forGreyDoor: Boolean,
    onChange: (ProjectRoomStateCondition) -> Unit,
) {
    val isGroup = condition.kind == ProjectRoomStateConditionKind.ALL_OF ||
        condition.kind == ProjectRoomStateConditionKind.ANY_OF
    if (!isGroup) {
        StateConditionEditor(
            condition = condition,
            area = area,
            incomingDoors = incomingDoors,
            itemPickupOptions = itemPickupOptions,
            onChange = onChange,
            forGreyDoor = forGreyDoor,
            liveNumbers = true,
        )
        return
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.small,
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (condition.kind == ProjectRoomStateConditionKind.ALL_OF) "ALL of (AND)" else "ANY of (OR)",
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    val newKind = if (condition.kind == ProjectRoomStateConditionKind.ALL_OF) {
                        ProjectRoomStateConditionKind.ANY_OF
                    } else {
                        ProjectRoomStateConditionKind.ALL_OF
                    }
                    onChange(
                        projectRoomStateCondition(
                            newKind,
                            negated = condition.negated,
                            children = condition.children,
                        )
                    )
                }) { Text(if (condition.kind == ProjectRoomStateConditionKind.ALL_OF) "Use OR" else "Use AND") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = condition.negated,
                    onCheckedChange = { onChange(condition.copy(negated = it, routineCode = 0)) },
                    modifier = Modifier.size(24.dp),
                )
                Text("Invert this whole group", fontSize = ROOM_INFO_BODY_FONT_SIZE)
            }
            condition.children.forEachIndexed { index, child ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(start = (depth * 4).dp),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.extraSmall,
                ) {
                    Column(Modifier.padding(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                enabled = condition.children.size > 2,
                                onClick = {
                                    onChange(
                                        condition.copy(
                                            children = condition.children.filterIndexed { childIndex, _ ->
                                                childIndex != index
                                            },
                                            routineCode = 0,
                                        )
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.height(22.dp),
                            ) { Text("Remove", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
                        }
                        ConditionExpressionNodeEditor(
                            condition = child,
                            area = area,
                            incomingDoors = incomingDoors,
                            itemPickupOptions = itemPickupOptions,
                            depth = depth + 1,
                            forGreyDoor = forGreyDoor,
                            onChange = { updated ->
                                onChange(
                                    condition.copy(
                                        children = condition.children.toMutableList().also { it[index] = updated },
                                        routineCode = 0,
                                    )
                                )
                            },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    onChange(
                        condition.copy(
                            children = condition.children +
                                projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0),
                            routineCode = 0,
                        )
                    )
                }) { Text("+ Condition") }
                TextButton(
                    enabled = depth < 7,
                    onClick = {
                        val nested = projectRoomStateCondition(
                            ProjectRoomStateConditionKind.ALL_OF,
                            children = listOf(
                                projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0),
                                projectRoomStateCondition(ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED, 0x0004),
                            ),
                        )
                        onChange(condition.copy(children = condition.children + nested, routineCode = 0))
                    },
                ) { Text("+ Nested group") }
            }
        }
    }
}

@Composable
internal fun RoomStateToolbarMenu(
    context: LayoutEditingContext,
    editorState: EditorState,
    romParser: RomParser,
    area: Int,
    onDismiss: () -> Unit,
    layoutActions: @Composable ColumnScope.(closeMenu: () -> Unit) -> Unit,
) {
    val states = editorState.project.rooms[editorState.project.roomKey(context.roomId)]?.effectiveStates.orEmpty()
    val template = states.firstOrNull { it.id == context.stateId } ?: return
    val names = context.allStateIds.zip(context.allStateNames).toMap()
    val font = LocalEditorTheme.current.fontSize.value
    val selectorsEditable = editorState.selectorEditingAvailable()
    var expanded by remember(context.roomId, context.stateId) { mutableStateOf(false) }
    var duplicate by remember(context.roomId, context.stateId, selectorsEditable) { mutableStateOf<Boolean?>(null) }
    val layoutLabel = if (context.isShared) "Shared layout · ${context.sharingStateCount} states" else "Unique layout"
    Box {
        Surface(
            modifier = Modifier.height(font.roomToolbarHeight).clickable { expanded = true },
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("State: ${context.stateName}", fontSize = font.detail, fontWeight = FontWeight.SemiBold)
                Text("· $layoutLabel", fontSize = font.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("▾", fontSize = font.statusBar)
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false; onDismiss() },
            modifier = Modifier.heightIn(max = 420.dp),
        ) {
            for (state in states) {
                val selected = state.id == template.id
                DropdownMenuItem(
                    text = {
                        Text(names[state.id] ?: state.id, fontSize = font.detail,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    },
                    enabled = state.baseSourceStateIndex() != null,
                    onClick = {
                        expanded = false
                        if (!selected && editorState.currentRoomId == context.roomId) editorState.switchRoomState(state.id, romParser)
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = font.roomToolbarHeight),
                )
            }
            Divider()
            DropdownMenuItem(
                text = { Text("Add state…", fontSize = font.detail) },
                enabled = selectorsEditable,
                onClick = { expanded = false; duplicate = false },
            )
            DropdownMenuItem(
                text = { Text("Duplicate state…", fontSize = font.detail) },
                enabled = selectorsEditable,
                onClick = { expanded = false; duplicate = true },
            )
            Divider()
            Text(layoutLabel, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), fontSize = font.statusBar,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            layoutActions { expanded = false }
        }
    }
    duplicate?.let { copyCondition ->
        AddRoomStateDialog(
            editorState, romParser, context.roomId, area, template.id, template.effectiveCondition,
            states.map { it.effectiveCondition }, rememberItemPickupConditionOptions(editorState, romParser),
            duplicate = copyCondition,
            onDismiss = { duplicate = null; onDismiss() },
        )
    }
}

@Composable
internal fun AddRoomStateDialog(
    editorState: EditorState,
    romParser: RomParser,
    roomId: Int,
    area: Int,
    templateId: String,
    templateCondition: ProjectRoomStateCondition,
    existingConditions: List<ProjectRoomStateCondition>,
    itemPickupOptions: List<ItemPickupConditionOption>,
    duplicate: Boolean,
    onDismiss: () -> Unit,
) {
    val initialCondition = templateCondition.takeIf { duplicate && it.kind != ProjectRoomStateConditionKind.DEFAULT }
        ?: projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0)
    var condition by remember(initialCondition) { mutableStateOf(initialCondition) }
    var showBuilder by remember(initialCondition) { mutableStateOf(false) }
    var error by remember(roomId, templateId) { mutableStateOf<String?>(null) }
    val invalidNumbers = remember { mutableStateMapOf<Any, Unit>() }
    val duplicatesExistingBranch = condition in existingConditions
    val incomingDoors = remember(editorState, romParser, roomId, editorState.editVersion) {
        editorState.incomingDoorConditionOptions(roomId, romParser)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (duplicate) "Duplicate state" else "Add condition") },
        text = {
            Column(
                modifier = Modifier.requiredSizeIn(maxHeight = 520.dp).roomListScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Content starts as a copy of “${projectConditionLabel(templateCondition, area)}”. Unedited ROM resources remain " +
                        "linked; existing state-specific changes are copied so the new state looks the same.",
                )
                Text(
                    "Branches are checked from top to bottom. The new branch is inserted after " +
                        "the selected state and before ELSE.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CompositionLocalProvider(LocalInvalidNumberInputs provides invalidNumbers) {
                    StateConditionEditor(
                        condition = condition,
                        area = area,
                        incomingDoors = incomingDoors,
                        itemPickupOptions = itemPickupOptions,
                        onChange = { condition = it },
                        onOpenBuilder = { showBuilder = true },
                        liveNumbers = true,
                    )
                }
                if (duplicatesExistingBranch) {
                    Text(
                        "Choose a different condition. An identical earlier branch would always " +
                            "win, so this one could never be selected.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !duplicatesExistingBranch && invalidNumbers.isEmpty(),
                onClick = {
                    runCatching {
                        check(editorState.currentRoomId == roomId && editorState.selectorEditingAvailable()) {
                            "Room state editing is unavailable. Open the state menu again."
                        }
                        val newId = editorState.addRoomState(templateId, condition, romParser)
                        if (editorState.currentStateId != newId) editorState.switchRoomState(newId, romParser)
                    }.onSuccess { onDismiss() }
                        .onFailure { error = it.message ?: "No state changes were applied." }
                },
            ) { Text("Add state") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (showBuilder) {
        ConditionBuilderDialog(
            initialCondition = condition,
            area = area,
            incomingDoors = incomingDoors,
            itemPickupOptions = itemPickupOptions,
            onDismiss = { showBuilder = false },
            onApply = {
                condition = it
                showBuilder = false
            },
        )
    }
}

@Composable
internal fun DeleteRoomStateDialog(
    stateName: String,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    error: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete room state?") },
        text = {
            Column {
                Text("Delete “$stateName” and its state-specific edits? Shared resources used by other " +
                    "states are kept. The mandatory ELSE state cannot be deleted.")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = onDelete) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
