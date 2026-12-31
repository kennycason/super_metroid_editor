package com.supermetroid.editor.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.EnemyGraphicsSlots
import com.supermetroid.editor.rom.MotherBrainSpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

@Composable
internal fun EnemyPlacementEditor(
    placement: EnemyPlacementRow, name: String, parser: RomParser, editor: EditorState, onSave: (EnemyEntry, EnemyEntry?, List<EnemyEntry>?) -> Unit, onCancel: () -> Unit,
    onPlacementGuide: (EnemyPlacementGuide?) -> Unit,
) {
    val enemy = placement.enemy
    var draft by remember(enemy) { mutableStateOf(enemy) }
    var eye by remember(placement) { mutableStateOf(placement.eye) }
    var babies by remember(placement) { mutableStateOf(placement.babies) }
    fun moveDraft(moved: EnemyEntry) {
        babies = babies?.map { it.copy(x = it.x + moved.x - draft.x, y = it.y + moved.y - draft.y) }
        draft = moved
    }
    val individualGamet = enemy.id == EnemyFormation.GAMET.id && placement.formation == null
    val profile = enemyPlacementProfile(enemy.id).takeUnless {
        placement.individualActorPart || individualGamet || placement.individualDragonPart || placement.individualFlamePart || placement.individualHibashiPart || placement.individualKihunterPart || placement.individualLavamanPart || placement.individualEvirPart || placement.individualPuuPart || placement.individualEyePart || placement.individualKzanPart || placement.individualBangPart || placement.individualMotherTurtle
    }
    val roomWidth = editor.workingBlocksWide * 16
    val roomHeight = editor.workingBlocksTall * 16
    var patrol by remember(enemy, roomWidth) {
        mutableStateOf(if (profile?.movement == EnemyMovement.BOUNDED_PATROL) GripperPatrol.of(enemy, roomWidth) else null)
    }
    var advanced by remember(enemy) { mutableStateOf(profile == null) }
    val invalid = remember(enemy) { mutableStateMapOf<Any, Unit>() }
    val font = LocalEditorTheme.current.fontSize.value
    val preview = remember(profile, draft, parser, roomHeight, editor.editVersion) { profile?.placementGuide(draft, parser, roomHeight, editor) }
    if (preview != null) {
        val publish by rememberUpdatedState(onPlacementGuide)
        DisposableEffect(preview) {
            publish(preview)
            onDispose { publish(null) }
        }
    }
    CompositionLocalProvider(LocalInvalidNumberInputs provides invalid) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EnemyPlacementThumbnail(placement.copy(enemy = draft, eye = eye, babies = babies), name)
                Column {
                    Text(name, fontSize = font.body, fontWeight = FontWeight.Bold)
                    Text("ID " + hexWord(enemy.id), fontSize = font.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val xLabel = if (profile?.movement == EnemyMovement.PUROMI ||
                profile?.movement == EnemyMovement.FIREFLEA && FirefleaFlight.movement(draft) == 1) "Center X" else "X:"
            EditableNumberRow(xLabel, draft.x, 0..65535, live = true, labelWidth = tilePropertiesLabelWidth()) { x ->
                val moved = draft.copy(x = x)
                moveDraft(patrol?.apply(moved, roomWidth) ?: moved)
            }
            val yLabel = when {
                profile?.movement == EnemyMovement.FIREFLEA -> "Center Y"
                enemy.id == RoomActor.ELEVATOR.id || placement.formation == EnemyFormation.DRAGON || profile?.movement in listOf(EnemyMovement.RIDEABLE_PLATFORM, EnemyMovement.PUU) -> "Resting Y"
                profile?.movement == EnemyMovement.BOULDER && BoulderMotion.of(draft) != BoulderMotion.ROLL -> "Bounce Y"
                profile?.movement == EnemyMovement.HIBASHI -> "Base Y"
                profile?.movement == EnemyMovement.SQUEEPT -> "Launch Y"
                profile?.movement == EnemyMovement.ALCOON -> "Hiding Y"
                profile?.movement == EnemyMovement.LAVAMAN -> "Head Y"
                profile?.movement == EnemyMovement.EVIR -> "Starting Y"
                profile?.movement == EnemyMovement.POLYP -> "Vent Y"
                profile?.movement == EnemyMovement.NINJA_PIRATE -> "Standing Y"
                profile?.movement == EnemyMovement.OUM -> "Drop Y"
                profile?.movement == EnemyMovement.KZAN -> "Upper Y"
                profile?.movement == EnemyMovement.PUROMI -> "Base Y"
                profile?.movement == EnemyMovement.TURTLE_FAMILY -> "Shell base Y"
                else -> "Y:"
            }
            EditableNumberRow(yLabel, draft.y, 0..65535,
                live = true, labelWidth = tilePropertiesLabelWidth()) { moveDraft(draft.copy(y = it)) }

            if (placement.individualActorPart) Text("Individual record. The picker places the full group. Editing this part leaves adjacent records unchanged.",
                fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (individualGamet) {
                Text("Individual Gamet record. The swarm preset places a leader and four matching followers.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualDragonPart) {
                val role = if (draft.extra2 == 0) "body" else "wings"
                Text("Individual Dragon $role record. The body moves the next enemy slot as its wings. The picker places both together.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualFlamePart) {
                val role = if (draft.extra2 and 0x8000 == 0) "body" else "flame"
                Text("Individual ${RomParser.enemyName(draft.id)} $role record. Flames follow the preceding enemy slot. The picker places both together.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualHibashiPart) {
                val role = if (draft.extra3 == 0) "flame" else "hitbox"
                Text("Individual Hibashi $role record. The flame moves the next enemy slot as its damage hitbox. The picker places both together.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualKihunterPart) {
                Text("Individual Kihunter record. Wings follow the preceding enemy. The picker places a matching body and wings together.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualLavamanPart) {
                Text("Individual Lavaman ${lavamanRole(draft.extra2)} record. Its head, pillar and hand require three consecutive slots. The picker places them together.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualEvirPart) {
                Text("Individual Evir record. Its body, arms and projectile require three consecutive slots. The picker places them together.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualPuuPart) {
                Text("Individual Puu record. The balloon must be followed by its body. The picker places both together.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualEyePart) {
                Text("Individual Eye record. The picker places a mount and watcher in the first two enemy slots; the beam reads the second slot directly.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualKzanPart) {
                Text("Individual Kzan record. Its lower collision piece follows the preceding top record. The picker places a matching pair together.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualBangPart) {
                Text("Individual Bang ${BangChase.role(draft)} record. Its core controls the electricity before it and shell after it. The picker places all three together.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (placement.individualMotherTurtle) Text("Individual mother turtle record. The guided preset keeps the mother first and links four babies after her. Custom records remain separate.",
                fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (profile != null) {
                Text(profile.description, fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (profile.movement == EnemyMovement.EYE) {
                    PlacementChoice("Mount position", EyeWatcher.mount(draft), EyeWatcher.mounts) { draft = EyeWatcher.withMount(draft, it) }
                    eye?.let { watcher ->
                        PlacementChoice("Closed eye faces", watcher.extra2 and 1, EyeWatcher.facing) { eye = EyeWatcher.withFacing(watcher, it) }
                    }
                    EyeWatcher.proximity(parser)?.let { range ->
                        Text("After Morph Ball is collected, Samus must be less than ${range.activateX} px away horizontally and ${range.activateY} px vertically to open the eye. The shaded area shows this trigger.",
                            fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Its light tracks Samus, then closes at ${range.deactivateX} px horizontally or ${range.deactivateY} px vertically. It does not fire damaging shots.",
                            fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (placement.index != 0) Text("Eye's beam requires its mount and watcher in the first two enemy slots. This pair is later in the list.",
                        fontSize = font.detail, color = MaterialTheme.colorScheme.error)
                }
                val actor = RoomActor.byId[draft.id]
                if (actor != null) {
                    RoomActorFields(actor, draft, parser, editor, placement.index) { draft = it }
                    if (placement.formation == EnemyFormation.SHAKTOOL && draft.extra3 != 0)
                        Text("Set Parameter 2 to zero for the first saw.", fontSize = font.detail, color = MaterialTheme.colorScheme.error)
                } else EnemyMovementFields(profile, draft, parser) { draft = it }
                if (profile.movement == EnemyMovement.TURTLE_FAMILY) {
                    if (placement.index != 0) Text("The mother must occupy the first enemy slot. This family is later in the list.",
                        fontSize = font.detail, color = MaterialTheme.colorScheme.error)
                    TurtleFamily.rideHeight(parser)?.let { height ->
                        val speed = TurtleFamily.rideSpeed(parser)?.let { " She rises $it px/frame while ridden." }.orEmpty()
                        Text("Ride threshold: Y $height, set by the game.$speed The arrow marks this height, wherever she is boarded; she may rise slightly past it.",
                            fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (draft.y <= height) Text("This starting position is already above the ride threshold, so boarding will not produce a long upward ride.",
                            fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    var showBabies by remember(enemy) { mutableStateOf(false) }
                    TextButton(onClick = { showBabies = !showBabies }, contentPadding = PaddingValues(0.dp)) {
                        Text(if (showBabies) "▾ Babies (4)" else "▸ Babies (4)", fontSize = font.detail)
                    }
                    if (showBabies) babies?.forEachIndexed { index, baby ->
                        Text("Baby ${index + 1}", fontSize = font.detail, fontWeight = FontWeight.Bold)
                        EditableNumberRow("Offset X ${index + 1}", baby.x - draft.x, -255..255, suffix = "px", live = true,
                            labelWidth = tilePropertiesLabelWidth()) { offset ->
                            babies = babies?.mapIndexed { i, old -> if (i == index) old.copy(x = draft.x + offset) else old }
                        }
                        PlacementChoice("Starts ${index + 1}", baby.extra2, TurtleFamily.starts, customPlacementValue(baby.extra2)) { travel ->
                            babies = babies?.mapIndexed { i, old -> if (i == index) old.copy(extra2 = travel) else old }
                        }
                    }
                }
                if (profile.movement == EnemyMovement.NINJA_PIRATE) {
                    NinjaPirateFields(draft, parser, roomWidth) { draft = it }
                }
                if (profile.movement == EnemyMovement.ALCOON) {
                    AlcoonFields(draft, parser, editor, preview as? EnemyTriggerArea) { draft = it }
                }
                if (preview is RinkaLaunchSites) {
                    val arena = editor.workingEnemies.firstOrNull()?.id == MotherBrainSpritemap.BODY_SPECIES_ID
                    RinkaFields(draft, enemy.extra2, preview, arena, roomWidth, roomHeight) { draft = it }
                }
                if (profile.movement == EnemyMovement.BOUNDED_PATROL) {
                    GripperPatrolFields(draft, patrol, select = { choice ->
                        patrol = choice
                        if (choice != null) draft = choice.apply(draft, roomWidth)
                    }, update = { draft = it })
                }
                if (profile.movement == EnemyMovement.GROUND_PATROL && editor.stokeNeedsFloor(draft.x, draft.y)) {
                    Text("Stoke turns in place here. Its feet need flat, solid ground.",
                        fontSize = font.detail, color = MaterialTheme.colorScheme.error)
                    editor.nearbyStokeFloor(draft.x, draft.y)?.let { floor ->
                        TextButton(onClick = { draft = draft.copy(x = floor.x, y = floor.y) },
                            contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Text("Place on floor at (${floor.x}, ${floor.y})", fontSize = font.detail)
                        }
                    }
                }
            } else {
                enemyFacingFieldInfo(draft.id)?.let { facing ->
                    val right = facing.isFacingRight(draft)
                    PlacementChoice("Facing", if (right) 1 else 0, mapOf(0 to "Left", 1 to "Right")) { direction ->
                        draft = facing.applyFacing(draft, direction == 1)
                    }
                }
            }

            TextButton(onClick = { advanced = !advanced }, enabled = invalid.isEmpty() || !advanced,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)) {
                Text(if (advanced) "▾ Advanced" else "▸ Advanced", fontSize = font.detail)
            }
            if (advanced) {
                EnemyFlags(draft) { draft = it }
                @Composable fun RawWord(label: String, value: Int, set: (Int) -> Unit) =
                    EditableNumberRow(label, value, 0..0xFFFF, initialRadix = NumberRadix.HEX, hexDigits = 4,
                        live = true, labelWidth = tilePropertiesLabelWidth(), onValueChange = set)
                RawWord("Init parameter", draft.initParam) { draft = draft.copy(initParam = it) }
                RawWord("Properties", draft.properties) { draft = draft.copy(properties = it) }
                RawWord("Extra properties", draft.extra1) { draft = draft.copy(extra1 = it) }
                RawWord("Parameter 1", draft.extra2) { patrol = null; draft = draft.copy(extra2 = it) }
                RawWord("Parameter 2", draft.extra3) { patrol = null; draft = draft.copy(extra3 = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(onClick = { onSave(draft, eye, babies) }, enabled = invalid.isEmpty() && placement.formation?.validLeader(draft) != false &&
                    babies.orEmpty().all { it.x in 0..65535 && it.y in 0..65535 },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer) {
                    Text("Save", fontSize = font.detail, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
                Surface(onClick = onCancel, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text("Cancel", fontSize = font.detail, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
    }
}

@Composable
internal fun rememberRoomEnemySpecies(editor: EditorState): Set<Int> =
    remember(editor, editor.currentRoomId, editor.currentStateId, editor.currentStateIndex, editor.editVersion) {
        editor.workingEnemies.mapTo(mutableSetOf()) { it.id }
    }

@Composable
internal fun rememberEnemyGraphicsSlots(editor: EditorState?, roomId: Int): EnemyGraphicsSlots? =
    remember(editor, roomId, editor?.currentRoomId, editor?.currentStateId, editor?.editVersion, editor?.romVersion,
        editor?.asmNavigationEnabled, editor?.asmVisualSourceRevision, editor?.enemyPreviewProblem) {
        editor?.takeIf { it.currentRoomId == roomId }?.enemyGraphicsSlots()
    }

@Composable
internal fun EnemyPlacementThumbnail(placement: EnemyPlacementRow, name: String, blocked: Boolean = false, thumbnailSize: Dp = 32.dp) {
    val entry = placement.enemy
    val image = EnemySpriteCache.getPreview(placement)?.image
    val error = MaterialTheme.colorScheme.error
    val frame = if (blocked) Modifier.drawWithContent {
        drawContent()
        val stroke = 2.dp.toPx()
        drawRect(error, style = Stroke(stroke))
        drawLine(error, Offset.Zero, Offset(size.width, size.height), stroke)
        drawLine(error, Offset(size.width, 0f), Offset(0f, size.height), stroke)
    } else Modifier
    Box(Modifier.size(thumbnailSize).then(frame), contentAlignment = Alignment.Center) {
        if (image == null) {
            Box(Modifier.size(9.dp).rotate(45f).background(MaterialTheme.colorScheme.tertiary)
                .semantics { contentDescription = "$name placement marker" })
        } else {
            val bitmap = remember(image) { image.toComposeImageBitmap() }
            Image(bitmap, contentDescription = "$name preview",
                modifier = Modifier.size(thumbnailSize).scale(if (shouldFlipEnemySprite(entry)) -1f else 1f, 1f),
                filterQuality = FilterQuality.None)
        }
    }
}

@Composable
private fun EnemyMovementFields(profile: EnemyPlacementProfile, entry: EnemyEntry, parser: RomParser, update: (EnemyEntry) -> Unit) {
    if (profile.movement == EnemyMovement.SHUTTER) return ShutterFields(entry, parser, update)
    if (profile.movement in listOf(EnemyMovement.TURTLE_FAMILY, EnemyMovement.BABY_TURTLE)) {
        if (profile.movement == EnemyMovement.BABY_TURTLE) {
            PlacementChoice("Initial crawl", entry.extra2, TurtleFamily.starts, customPlacementValue(entry.extra2)) { update(entry.copy(extra2 = it)) }
            Text("This baby belongs to the mother's four-baby group. Stand on it to stop it; step off and back on to make it spin.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val activity = EnemyPlacementFlag.ACTIVITY
        PlacementChoice("Activity", activity.indexOf(entry), activity.choices) { update(activity.apply(entry, it)) }
        TurtleFamily.travelRadius(parser)?.let { radius ->
            Text("Babies turn around about $radius px from their own spawn point. Crawling uses short animation steps; the game sets their movement pace.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (profile.movement == EnemyMovement.BANG) {
        PlacementChoice("Movement", BangChase.movement(entry), BangChase.movements) { update(BangChase.withMovement(entry, it)) }
        if (BangChase.movement(entry) != 0) {
            PlacementChoice("Speed target", BangChase.speed(entry), BangChase.speeds(parser), customPlacementValue(BangChase.speed(entry))) {
                update(BangChase.withSpeed(entry, it))
            }
            PlacementChoice("Acceleration", BangChase.response(entry), BangChase.accelerationFrames(parser).mapValues { "Every ${it.value} frames" },
                customPlacementValue(BangChase.response(entry))) { update(BangChase.withResponse(entry, it)) }
            BangChase.brakingFrames(parser)[BangChase.response(entry)]?.let { frames ->
                Text("Braking updates every $frames frames with this setting. The speed target is approximate; the game can accelerate a little past it.",
                    fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val activity = EnemyPlacementFlag.ACTIVITY
        PlacementChoice("Activity", activity.indexOf(entry), activity.choices) { update(activity.apply(entry, it)) }
        Text("Starts small and grows as it absorbs shots. Its released beam uses Samus's equipped beam type and the damage it absorbed. Moving Bangs pass through solid tiles; shots can knock them back.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!EnemyFormation.BANG.validLeader(entry)) Text("The grouped record must remain the Bang core. Electricity and shell use their own records.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
    }
    if (profile.movement == EnemyMovement.PUROMI) {
        PlacementChoice("Travel", PuromiArc.direction(entry), PuromiArc.directions, customPlacementValue(PuromiArc.direction(entry))) {
            update(PuromiArc.withDirection(entry, it))
        }
        EditableNumberRow("Arc radius", PuromiArc.radius(entry), 0..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(PuromiArc.withRadius(entry, it))
        }
        val speeds = PuromiArc.speeds.associateWith { PuromiArc.speedLabel(entry, parser, it) }
        PlacementChoice("Arc speed", PuromiArc.speed(entry), speeds, PuromiArc.speedLabel(entry, parser, PuromiArc.speed(entry))) {
            update(PuromiArc.withSpeed(entry, it))
        }
        EditableNumberRow("Arc pause", PuromiArc.pause(entry), 1..256, suffix = "frames", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(PuromiArc.withPause(entry, it))
        }
        Text("The path shows the head's arc, including its ends below the base. Speed describes the head; the trailing segments finish before the next pause. Solid tiles do not stop the arc.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Waits near the camera between arcs. Once launched, the whole arc finishes even off-screen.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (profile.movement == EnemyMovement.KZAN) {
        EditableNumberRow("Drop distance", KzanMotion.distance(entry), 0..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(KzanMotion.withDistance(entry, it))
        }
        val pause = KzanMotion.pause(entry)
        if (pause == 0) {
            PlacementChoice("Top pause", pause, mapOf(0 to "65,536 frames", 1 to "1 frame", 16 to "16 frames", 48 to "48 frames", 112 to "112 frames")) {
                update(KzanMotion.withPause(entry, it))
            }
        } else EditableNumberRow("Top pause", pause, 1..255, suffix = "frames", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(KzanMotion.withPause(entry, it))
        }
        val activity = EnemyPlacementFlag.ACTIVITY
        PlacementChoice("Movement", activity.indexOf(entry), activity.choices) { update(activity.apply(entry, it)) }
        KzanMotion.returnMotion(parser)?.let { (frames, speed) ->
            Text("Pauses $frames frames at the bottom, then rises at ${speed.toString().removeSuffix(".0")} px/frame. These values are set by the game.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("The arrow shows its downward travel. It accelerates while falling, even from a starting speed of zero. Solid tiles do not stop it; keep the route clear.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (profile.movement == EnemyMovement.OUM) {
        Text("Place above a solid floor with room to roll. Facing and speed are set by the game. Samus can hold it back by pushing against it.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalAttackTrigger.OUM_ATTACK.range(parser)?.let { range ->
            Text(if (range == 0) "Rolling attacks are disabled in this ROM."
                else "While rolling, it can attack with Samus less than $range px away horizontally, after its cooldown and between bounces.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (profile.movement == EnemyMovement.PUU) {
        if (entry.extra3 in 0..0x7FFF) {
            EditableNumberRow("Grapple rise", entry.extra3, 0..0x7FFF, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
                update(entry.copy(extra3 = it))
            }
        } else PlacementChoice("Grapple rise", entry.extra3, PuuRise.presets, customPlacementValue(entry.extra3)) {
            update(entry.copy(extra3 = it))
        }
        val activity = EnemyPlacementFlag.ACTIVITY
        PlacementChoice(activity.label, activity.indexOf(entry), activity.choices) { update(activity.apply(entry, it)) }
        PuuRise.normalRise(parser)?.let { rise ->
            Text("Normal rise target: $rise px. The arrow shows the body target while grappled. It can rise a little past a target as it finishes wiggling; ceilings stop its rise.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("Place with clear space above. Inflation, movement speed and pauses are set by the game.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!EnemyFormation.PUU.validLeader(entry)) Text("Set Parameter 1 to a nonzero value for the balloon. The body has its own record.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
    }
    if (profile.movement == EnemyMovement.POLYP) {
        for (flag in listOf(EnemyPlacementFlag.ENTRY, EnemyPlacementFlag.ACTIVITY)) {
            PlacementChoice(flag.label, flag.indexOf(entry), flag.choices) { update(flag.apply(entry, it)) }
        }
        Text("The shaded area shows where Samus triggers another eruption. Rock speed, arc and pause are chosen by the game. The vent is hidden by default.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (profile.movement == EnemyMovement.REFLEC) {
        PlacementChoice("Facing", entry.extra2, ReflecFacing.choices, customPlacementValue(entry.extra2)) { update(entry.copy(extra2 = it)) }
        Text("Opposite facings share the same reflection angle. The preview shows the chosen surface.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (entry.extra2 !in ReflecFacing.choices) Text("Choose a facing for native Reflec behavior. Custom parameter values remain in Advanced.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
    }
    if (profile.movement == EnemyMovement.EVIR) {
        EditableNumberRow("Turn every", EvirFlight.turnFrames(entry), 1..256, suffix = "frames", live = true,
            labelWidth = tilePropertiesLabelWidth()) { update(EvirFlight.withTurnFrames(entry, it)) }
        val travel = EvirFlight.legTravel(entry, parser)?.toString()?.removeSuffix(".0")
        Text(if (travel != null) "After the first turn: $travel px between turns. The game sets its first turn."
            else "The game sets its first turn. Later turns use this interval and vertical speed.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("When ready, it aims at Samus and fires. It regrows its projectile after it flies off-screen. Solid tiles do not block its movement.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!EnemyFormation.EVIR.validLeader(entry)) Text("Set Parameter 1 to zero for the body. The arms and projectile have their own records.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
    }
    if (profile.movement == EnemyMovement.LAVAMAN) {
        EditableNumberRow("Attack range", entry.extra3 and 0xFF, 0..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(entry.copy(extra3 = (entry.extra3 and 0xFF00) or it))
        }
        val activity = EnemyPlacementFlag.ACTIVITY
        PlacementChoice(activity.label, activity.indexOf(entry), activity.choices) { update(activity.apply(entry, it)) }
        Text("Place the resting head at the liquid surface with room above for the pillar. The shaded area shows its horizontal attack range, at any height. Zero disables attacks.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (entry.extra3 ushr 8 == 0) Text("A stationary arm cannot rise toward Samus above it. Choose a moving arm speed.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
        if (!EnemyFormation.LAVAMAN.validLeader(entry)) Text("Set Parameter 1 to zero for the head. The pillar and hand have their own records.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
    }
    if (profile.movement == EnemyMovement.FIREFLEA) {
        PlacementChoice("Movement", FirefleaFlight.movement(entry), FirefleaFlight.movements) { update(FirefleaFlight.withMovement(entry, it)) }
        val circular = FirefleaFlight.movement(entry) == 1
        PlacementChoice(if (circular) "Orbit direction" else "Initial travel", FirefleaFlight.direction(entry), FirefleaFlight.directions(entry)) {
            update(FirefleaFlight.withDirection(entry, it))
        }
        val radii = remember(parser) { FirefleaFlight.radii(parser).mapValues { "${it.value} px" } }
        PlacementChoice("Travel radius", entry.extra3 ushr 8, radii, customPlacementValue(entry.extra3 ushr 8)) {
            update(entry.copy(extra3 = (it shl 8) or (entry.extra3 and 0xFF)))
        }
        val speeds = remember(parser, entry.extra2) { FirefleaFlight.speedPresets.associateWith { FirefleaFlight.speedLabel(entry, parser, it) } }
        PlacementChoice(if (circular) "Orbit pace" else "Vertical speed", entry.extra3 and 0xFF, speeds,
            FirefleaFlight.speedLabel(entry, parser, entry.extra3 and 0xFF)) {
            update(entry.copy(extra3 = (entry.extra3 and 0xFF00) or it))
        }
        if (circular) PlacementChoice("Starting point", entry.extra2 ushr 8, FirefleaFlight.startingPoints, customPlacementValue(entry.extra2 ushr 8)) {
            update(entry.copy(extra2 = (it shl 8) or (entry.extra2 and 0xFF)))
        }
        Text(if (circular) "X and Y set the orbit center. The path and arrow show its flight and starting direction."
            else "Y sets the middle of its vertical path. It can move a little past each end before turning.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (profile.movement == EnemyMovement.FACE_BLOCK) {
        if (entry.extra2 in 0..0x7FFF) {
            EditableNumberRow("Trigger range", entry.extra2, 0..0x7FFF, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
                update(entry.copy(extra2 = it))
            }
        } else PlacementChoice("Trigger range", entry.extra2, mapOf(0 to "Decorative", 64 to "64 px"), customPlacementValue(entry.extra2)) {
            update(entry.copy(extra2 = it))
        }
        PlacementChoice("Activation side", FaceBlockTrigger.side(entry), FaceBlockTrigger.sides) { update(FaceBlockTrigger.withSide(entry, it)) }
        Text("0 keeps the face forward. Otherwise it turns once when Samus enters the shaded area, after collecting Morph Ball.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (profile.movement == EnemyMovement.KIHUNTER) {
        PlacementChoice("Starting form", KihunterPlacement.form(entry), KihunterPlacement.forms) {
            update(KihunterPlacement.withForm(entry, it))
        }
        Text(if (KihunterPlacement.form(entry) == 0) "The shaded area shows where Samus triggers a swoop from this position. It moves with the Kihunter."
            else "Place above solid ground so it can land and hop. The wing slot stays reserved in both forms.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (profile.movement == EnemyMovement.YARD) {
        PlacementChoice("Starting path", entry.initParam, YardCrawl.paths, customPlacementValue(entry.initParam)) {
            update(entry.copy(initParam = it))
        }
    }
    if (profile.movement == EnemyMovement.HIBASHI) {
        val pause = enemyCountdownSteps(entry.extra2)
        EditableNumberRow("Burst pause", pause, 1..32769, suffix = "frames", live = true, labelWidth = tilePropertiesLabelWidth()) {
            if (it != pause) update(entry.copy(extra2 = it - 1))
        }
        Text("The orange area shows the damage reach across a full burst.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!EnemyFormation.HIBASHI.validLeader(entry)) Text("Parameter 2 selects a hitbox. Set it to zero for the flame.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
    }
    if (profile.movement == EnemyMovement.KAGO) {
        val hits = enemyCountdownSteps(entry.extra2)
        EditableNumberRow("Hits to break", hits, 1..32769, suffix = "hits", live = true, labelWidth = tilePropertiesLabelWidth()) {
            if (it != hits) update(entry.copy(extra2 = it - 1))
        }
    }
    if (profile.movement == EnemyMovement.BOULDER) BoulderFields(entry, update)
    if (profile.movement == EnemyMovement.RIDEABLE_PLATFORM) {
        PlacementChoice("Initial travel", entry.extra2, RideablePlatform.directions, customPlacementValue(entry.extra2)) {
            update(entry.copy(extra2 = it))
        }
        val vertical = entry.extra3 ushr 8
        val speeds = remember(parser) { RideablePlatform.verticalPresets.associateWith { RideablePlatform.verticalSpeedLabel(parser, it) } }
        PlacementChoice("Vertical speed", vertical, speeds, RideablePlatform.verticalSpeedLabel(parser, vertical)) {
            update(entry.copy(extra3 = (it shl 8) or (entry.extra3 and 0xFF)))
        }
        Text("Maximum speed while sinking under Samus and rising back after she steps off.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (entry.extra2 !in RideablePlatform.directions) Text("Choose Left or Right to use a native movement direction.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
    }
    if (profile.movement == EnemyMovement.HOMING) {
        val activity = EnemyPlacementFlag.ACTIVITY
        PlacementChoice(activity.label, activity.indexOf(entry), activity.choices) { update(activity.apply(entry, it)) }
        if (entry.id == 0xDD7F) {
            EditableNumberRow("Freeze threshold", entry.extra3, 0..65535, suffix = "ice damage", live = true,
                labelWidth = tilePropertiesLabelWidth()) { update(entry.copy(extra3 = it)) }
            Text("Ice damage needed for the first freeze. Zero freezes on the first ice hit.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (profile.movement == EnemyMovement.WORK_ROBOT || profile.movement == EnemyMovement.DEACTIVATED_ROBOT) {
        WorkRobotFields(entry, profile.movement == EnemyMovement.WORK_ROBOT, update)
    }
    if (profile.movement == EnemyMovement.ATOMIC) {
        PlacementChoice("Spin animation", entry.extra2, AtomicSpin.choices, customPlacementValue(entry.extra2)) {
            update(entry.copy(extra2 = it))
        }
    }
    if (EnemyFormation.forSpecies(entry.id)?.let { it.isFlamePair && !it.validLeader(entry) } == true) {
        Text("Parameter 1 selects flames. Use a value below $8000 for the body.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
    }
    if (profile.movement == EnemyMovement.SQUEEPT) {
        val jumps = remember(parser) { SqueeptLeap.jumps(parser) }
        Text(if (jumps != null) "Jump rise: ${jumps.minOf { it.minRise }}–${jumps.maxOf { it.maxRise }} px. The game chooses the height each time; the arrow shows the highest jump."
            else "The game chooses the jump height each time.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Place its launch point at the liquid surface with room above it. It resets after falling near the bottom of a room screen.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (profile.movement == EnemyMovement.DRAGON) {
        if (!EnemyFormation.DRAGON.validLeader(entry)) {
            Text("Set Parameter 1 to zero for the body. The wings have their own record.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
        } else dragonFireballOffset(parser)?.let { offset ->
            EditableNumberRow("Fireball Y", entry.y - offset, -offset..(65535 - offset), suffix = "px", live = true,
                labelWidth = tilePropertiesLabelWidth()) { update(entry.copy(y = it + offset)) }
        }
    }
    if (profile.movement == EnemyMovement.MULTIVIOLA) {
        val angle = entry.extra2 and 0xFF
        PlacementChoice("Starting direction", angle, MultiviolaFlight.directions, MultiviolaFlight.directionLabel(angle)) {
            update(entry.copy(extra2 = (entry.extra2 and 0xFF00) or it))
        }
        val speed = entry.extra3 and 0xFF
        val choices = remember(parser, angle) { (0..8).associateWith { MultiviolaFlight.speedLabel(parser, angle, it) } }
        PlacementChoice("Flight speed", speed, choices, MultiviolaFlight.speedLabel(parser, angle, speed)) {
            update(entry.copy(extra3 = (entry.extra3 and 0xFF00) or it))
        }
    }
    if (profile.movement == EnemyMovement.CRAWLER) {
        val surface = CrawlerSurface.of(entry)
        PlacementChoice("Starting surface", surface.pose, CrawlerSurface.entries.associate { it.pose to it.title }) { pose ->
            update(setCrawlerSurface(entry, CrawlerSurface.entries.first { it.pose == pose }))
        }
        val signs = crawlerVelocity(entry)
        val customDirection = when (signs) { 0 -> "Left / down"; 2 -> "Right / up"; else -> "Right / down" }
        PlacementChoice("Initial travel", signs, surface.directions, "Custom · $customDirection") { direction ->
            if (direction != signs) update(entry.copy(properties = (entry.properties and 3.inv()) or direction))
        }
    }
    if (profile.movement == EnemyMovement.VIOLA) {
        PlacementChoice("Starting path", ViolaPath.of(entry), ViolaPath.choices) { update(ViolaPath.apply(entry, it)) }
    }
    profile.movement.orientation?.let { side ->
        PlacementChoice(side.label, side.indexOf(entry), side.choices) { update(side.apply(entry, it)) }
    }
    profile.movement.piratePatrol?.let { patrol ->
        PiratePatrolFields(patrol, profile.parameter2, entry, update)
    }
    if (profile.movement == EnemyMovement.GAMET) {
        val range = GametSwarm.triggerRange(entry)
        EditableNumberRow("Trigger range", range, 1..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(GametSwarm.withRange(entry, it))
        }
        if (range == 0) Text("The swarm leader needs a trigger range of 1–255 px.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
    }
    profile.movement.speed?.let { speed ->
        val index = speed.indexOf(entry)
        val presets = remember(profile, parser) {
            val choices = if (profile.canStartAfterLanding) speed.presets + 255 else speed.presets
            choices.associateWith { speed.display(parser, it, profile.canStartAfterLanding) }
        }
        PlacementChoice(speed.label, index, presets, speed.display(parser, index, profile.canStartAfterLanding)) {
            update(speed.apply(entry, it))
        }
    }
    val patrol = profile.movement.patrolRadius
    if (patrol != null && patrol.speed.indexOf(entry) != 0) {
        val direction = entry.extra2 and 0xFF
        PlacementChoice("Initial travel", direction, mapOf(0 to "Left", 1 to "Right"), customPlacementValue(direction)) {
            update(entry.copy(extra2 = (entry.extra2 and 0xFF00) or it))
        }
        val radius = patrol.indexOf(entry)
        val radii = remember(parser, patrol) { patrol.radii(parser).mapValues { "${it.value} px" } }
        PlacementChoice("Patrol radius", radius, radii, customPlacementValue(radius)) {
            update(patrol.apply(entry, it))
        }
    }
    if (profile.movement == EnemyMovement.OWTCH) {
        val time = entry.extra2 ushr 8
        val times = remember(parser) { owtchBurrowTimes(parser).mapValues { "${it.value} frames" } }
        PlacementChoice("Time underground", time, times, customPlacementValue(time)) {
            update(entry.copy(extra2 = (it shl 8) or (entry.extra2 and 0xFF)))
        }
    }
    if (profile.movement == EnemyMovement.BULL) BullFields(entry, parser, update)
    if (profile.movement == EnemyMovement.CHOOT) {
        val pattern = entry.extra2 ushr 8
        PlacementChoice("Glide pattern", pattern, ChootGlide.patterns, customPlacementValue(pattern)) {
            update(ChootGlide.withPattern(entry, it, parser))
        }
        val cycles = entry.extra2 and 0xFF
        val heights = remember(parser, pattern) { ChootGlide.heightChoices(parser, pattern).mapValues { "${it.value} px" } }
        PlacementChoice("Glide height", cycles, heights, if (cycles == 0) "Choose a height" else customPlacementValue(cycles)) {
            update(entry.copy(extra2 = (entry.extra2 and 0xFF00) or it))
        }
        EditableNumberRow("Jump delay", enemyDelayFrames(entry.extra3), 0..0x8000, suffix = "frames", live = true,
            labelWidth = tilePropertiesLabelWidth()) { update(entry.copy(extra3 = it)) }
    }
    if (profile.movement == EnemyMovement.SBUG) SbugFields(entry, update)
    if (profile.movement == EnemyMovement.SPARK) SparkFields(entry, profile.parameter2, update)
    if (profile.movement == EnemyMovement.SKULTERA) {
        val path = SkulteraPath.choice(entry.extra3)
        PlacementChoice("Swim path", path, SkulteraPath.choices, SkulteraPath.display(entry.extra3)) {
            if (it != path) update(entry.copy(extra3 = it))
        }
    }
    if (profile.movement == EnemyMovement.WALL_SPITTER) WallSpitterFields(entry, parser, update)
    if (profile.movement == EnemyMovement.FLY) {
        Text("Speed and retreat timing are set by the game.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    profile.movement.horizontalTrigger?.let { trigger ->
        for (flag in trigger.flags) {
            PlacementChoice(flag.label, flag.indexOf(entry), flag.choices) { update(flag.apply(entry, it)) }
        }
        trigger.range(parser)?.let { range ->
            val hint = when {
                range == 0 -> "${trigger.title} disabled in this ROM."
                trigger == HorizontalAttackTrigger.LUNGE -> "When choosing its next move, it lunges if Samus is less than $range px away horizontally."
                trigger == HorizontalAttackTrigger.GERUTA_SWOOP -> "Can start a swoop when Samus is less than $range px away horizontally, at any height."
                trigger == HorizontalAttackTrigger.HOLTZ_SWOOP -> "Can start a swoop when Samus is less than $range px away horizontally, at any height. It aims toward her when it launches."
                trigger == HorizontalAttackTrigger.FLY_SWOOP -> "While circling, it can swoop when Samus is less than $range px away horizontally, at any height. The shaded area moves with it."
                trigger == HorizontalAttackTrigger.OUM_ROLL -> "After settling on a floor, it starts rolling when Samus is less than $range px away horizontally, at any height. The shaded area shows this first trigger."
                else -> "Samus triggers the ${trigger.title.lowercase()} from less than $range px to either side, at any height."
            }
            Text(hint, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (profile.movement.isPipeFlyer) {
        for (setting in listOf(EnemyPlacementFlag.ENTRY, EnemyPlacementFlag.DEFEAT)) {
            PlacementChoice(setting.label, setting.indexOf(entry), setting.choices) { update(setting.apply(entry, it)) }
        }
        Text("The shaded area shows where Samus triggers a launch.", fontSize = LocalEditorTheme.current.fontSize.value.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (profile.movement == EnemyMovement.ZEB && (entry.extra2 != 0) != (profile.parameter1 != 0)) {
            TextButton(onClick = { update(entry.copy(extra2 = profile.parameter1)) }, contentPadding = PaddingValues(0.dp)) {
                Text("Use ${RomParser.enemyName(entry.id)} animation", fontSize = LocalEditorTheme.current.fontSize.value.detail)
            }
        }
    }
    if (profile.movement == EnemyMovement.YAPPING_MAW) {
        EnemyTriggerRangeField("Lunge range", entry.extra2, profile.parameter1) { update(entry.copy(extra2 = it)) }
        if (entry.extra2 <= 32) {
            Text("Choose a range above 32 px to enable lunges.", fontSize = LocalEditorTheme.current.fontSize.value.detail)
        }
    }
    if (profile.movement == EnemyMovement.BOYON || profile.movement == EnemyMovement.PUYO) {
        val boyon = profile.movement == EnemyMovement.BOYON
        if (boyon) {
            PlacementChoice("Bounce", entry.extra2, BoyonBounce.choices, BoyonBounce.display(entry.extra2)) {
                update(entry.copy(extra2 = it))
            }
        } else {
            EditableNumberRow("Hop pause", enemyDelayFrames(entry.extra2), 0..0x8000, suffix = "frames", live = true,
                labelWidth = tilePropertiesLabelWidth()) { update(entry.copy(extra2 = it)) }
        }
        val label = if (boyon) "Trigger range" else "Long hop range"
        EnemyTriggerRangeField(label, entry.extra3, profile.parameter2) { update(entry.copy(extra3 = it)) }
    }
}

@Composable
private fun NinjaPirateFields(entry: EnemyEntry, parser: RomParser, roomWidth: Int, update: (EnemyEntry) -> Unit) {
    val font = LocalEditorTheme.current.fontSize.value
    if (entry.extra3 in 0..255) {
        EditableNumberRow("Post spacing", entry.extra3, 0..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(entry.copy(extra3 = it))
        }
    } else {
        PlacementChoice("Post spacing", entry.extra3, NinjaPirateArena.spacingPresets, customPlacementValue(entry.extra3)) {
            update(entry.copy(extra3 = it))
        }
        Text("Custom spacing is preserved. Choose a preset for native spacing controls.", fontSize = font.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val activity = EnemyPlacementFlag.ACTIVITY
    PlacementChoice(activity.label, activity.indexOf(entry), activity.choices) { update(activity.apply(entry, it)) }
    val posts = NinjaPirateArena.posts(entry, parser)
    posts?.let {
        Text(if (posts.left == posts.right) "Both posts at X ${posts.start}. It can still kick, jump and throw claws."
            else "Posts at X ${posts.left} and ${posts.right}; starts at X ${posts.start}. The game rounds the requested spacing.",
            fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val leftStart = entry.extra2 and 1 != 0
    val outside = posts?.let { it.right >= roomWidth } ?: (entry.extra3 in 0..255 &&
        (entry.x - (if (leftStart) 0 else entry.extra3) < 0 || entry.x + (if (leftStart) entry.extra3 else 0) >= roomWidth))
    if (outside) Text("Keep both fighting posts inside the room.", fontSize = font.detail, color = MaterialTheme.colorScheme.error)
    Text("Place its feet on level ground with headroom for jumps. It starts facing into the arena; walls do not stop its horizontal jumps.",
        fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AlcoonFields(entry: EnemyEntry, parser: RomParser, editor: EditorState, preview: EnemyTriggerArea?, update: (EnemyEntry) -> Unit) {
    val font = LocalEditorTheme.current.fontSize.value
    val activity = EnemyPlacementFlag.ACTIVITY
    PlacementChoice(activity.label, activity.indexOf(entry), activity.choices) { update(activity.apply(entry, it)) }
    val setup = AlcoonBurrow.setup(parser)
    if (setup != null) {
        Text(if (setup.horizontalRange == 0 || setup.verticalRange == 0) "Emergence is disabled in this ROM."
            else "Emerges with Samus less than ${setup.horizontalRange} px away horizontally and ${setup.verticalRange} px above or below its landing height.",
            fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Returns to hide at ${setup.hideDistance} px from its starting X. Movement and firing pace are set by the game.",
            fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val landing = preview?.travel?.end ?: setup?.let { AlcoonBurrow.landing(editor, entry, it) }
    Text(if (landing != null) "Flat landing preview: (${landing.x}, ${landing.y})." +
        if (preview != null) " The shaded area shows where Samus can trigger emergence." else ""
        else "No flat landing preview here. Check for a clear path above its hiding spot and a solid floor to land on.",
        fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (AlcoonBurrow.buried(editor, entry, parser) == false) {
        Text("Place the hiding spot inside solid ground.", fontSize = font.detail, color = MaterialTheme.colorScheme.error)
        AlcoonBurrow.nearbyHidingSpot(editor, entry, parser)?.let { position ->
            TextButton(onClick = { update(entry.copy(x = position.x, y = position.y)) }, contentPadding = PaddingValues(0.dp)) {
                Text("Place under floor at (${position.x}, ${position.y})", fontSize = font.detail)
            }
        }
    }
}

@Composable
private fun WorkRobotFields(entry: EnemyEntry, active: Boolean, update: (EnemyEntry) -> Unit) {
    val pose = WorkRobotPose.indexOf(entry.extra2)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f)) {
            PlacementChoice(if (active) "Inactive pose" else "Pose", pose, WorkRobotPose.choices, WorkRobotPose.display(entry.extra2)) {
                if (it != pose) update(entry.copy(extra2 = it))
            }
        }
        if (active) EnemyPlacementThumbnail(EnemyPlacementRow(0, entry.copy(id = 0xE93F)), "Inactive robot")
    }
    if (pose == 3) Text("This value reads past the native pose table. Choose Neutral, Lean left or Lean right.",
        fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun BoulderFields(entry: EnemyEntry, update: (EnemyEntry) -> Unit) {
    val motion = BoulderMotion.of(entry)
    val height = entry.extra3 ushr 8
    var lastHeight by remember(entry.id) { mutableStateOf<Int?>(null) }
    PlacementChoice("Movement", motion.ordinal, BoulderMotion.entries.associate { it.ordinal to it.label }) { choice ->
        if (height > 0) lastHeight = height
        // The Blue Brinstar preset drops 160 px. Keep a new drop inside the room when there is less headroom.
        update(BoulderMotion.entries[choice].apply(entry, lastHeight ?: entry.y.coerceIn(1, 160)))
    }
    if (motion != BoulderMotion.SHATTER) {
        val left = entry.extra2 ushr 8 != 0
        PlacementChoice("Travel direction", if (left) 1 else 0, mapOf(0 to "Right", 1 to "Left")) { side ->
            if ((side == 1) != left) update(entry.copy(extra2 = (side shl 8) or (entry.extra2 and 0xFF)))
        }
    } else {
        Text("Bounces left, then breaks when it hits the ground.", fontSize = LocalEditorTheme.current.fontSize.value.detail)
    }
    if (motion != BoulderMotion.ROLL) {
        EditableNumberRow("Drop height", height, 1..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(entry.copy(extra3 = (it shl 8) or (entry.extra3 and 0xFF)))
        }
    }
    val width = entry.extra3 and 0xFF
    val depth = entry.initParam and 0xFF
    EditableNumberRow("Trigger width", width, 0..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
        update(entry.copy(extra3 = (entry.extra3 and 0xFF00) or it))
    }
    EditableNumberRow("Trigger height", depth, 0..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
        update(entry.copy(initParam = (entry.initParam and 0xFF00) or it))
    }
    if (width == 0 || depth == 0) Text("The trigger needs both a width and a height to activate.",
        fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun BullFields(entry: EnemyEntry, parser: RomParser, update: (EnemyEntry) -> Unit) {
    val speeds = remember(parser) { BullCharge.speeds(parser) }
    val paces = remember(parser) { BullCharge.paces(parser) }
    val speed = speeds[entry.extra3]
    val choices = remember(speeds) { speeds.entries.distinctBy { it.value }.associate { it.key to it.value.label } }
    val selected = speeds.entries.firstOrNull { it.value == speed }?.key ?: entry.extra3
    PlacementChoice("Charge speed", selected, choices, customPlacementValue(entry.extra3)) {
        if (it != selected) update(entry.copy(extra3 = it))
    }
    val buildup = remember(paces, speed) { paces.mapValues { it.value.buildupLabel(speed) } }
    PlacementChoice("Charge buildup", entry.extra2, buildup, customPlacementValue(entry.extra2)) {
        update(entry.copy(extra2 = it))
    }
    paces[entry.extra2]?.let { pace ->
        Text(if (pace.brakeEvery == 1) "Brakes every frame." else "Brakes every ${pace.brakeEvery} frames.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RinkaFields(entry: EnemyEntry, originalMode: Int, sites: RinkaLaunchSites, arena: Boolean,
                        roomWidth: Int, roomHeight: Int, update: (EnemyEntry) -> Unit) {
    val bossMode = entry.extra2 != 0
    if (arena || bossMode || originalMode != 0) {
        PlacementChoice("Launch site", if (bossMode) 1 else 0, mapOf(0 to "Placed position", 1 to "Mother Brain arena")) {
            val arenaMode = if (originalMode != 0) originalMode else 1
            if ((it != 0) != bossMode) update(entry.copy(extra2 = if (it == 0) 0 else arenaMode))
        }
    }
    if (bossMode) {
        val choices = sites.vents.mapIndexedNotNull { i, point ->
            if (point.x in 0 until roomWidth && point.y in 0 until roomHeight) i to "Vent ${i + 1} · (${point.x}, ${point.y})" else null
        }.toMap()
        PlacementChoice("Preferred vent", sites.vents.indexOf(sites.preferred), choices, "Placed position (${entry.x}, ${entry.y})") {
            val point = sites.vents[it]
            update(entry.copy(x = point.x, y = point.y))
        }
    }
    val hint = when {
        !bossMode -> "The ring marks where this Rinka returns after leaving the screen."
        !arena -> "This setting uses Mother Brain's arena. Choose Placed position to launch from here."
        else -> "The cross marks the preferred launch point. If it is off screen or occupied, the arena chooses another free vent."
    }
    Text(hint, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SbugFields(entry: EnemyEntry, update: (EnemyEntry) -> Unit) {
    val path = entry.extra3 ushr 8
    val range = entry.extra3 and 0xFF
    val heading = entry.extra2 ushr 8
    val speed = entry.extra2 and 0xFF
    PlacementChoice("Movement", path, Sbug.paths, customPlacementValue(path)) {
        update(entry.copy(extra3 = (it shl 8) or range))
    }
    val pathHint = when (path) {
        2, 6 -> "Chooses its direction when triggered and keeps it as Samus moves."
        3 -> "After hitting a block, it waits for Samus to come near again."
        5 -> "Moves for 32 frames, then checks the trigger range again."
        else -> null
    }
    if (pathHint != null) Text(pathHint, fontSize = LocalEditorTheme.current.fontSize.value.detail,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    val headingLabel = if (path in 2..4 || path == 6) "Facing at rest" else "Starting direction"
    PlacementChoice(headingLabel, heading, Sbug.headings, Sbug.headingLabel(heading)) {
        update(entry.copy(extra2 = (it shl 8) or speed))
    }
    PlacementChoice("Scurry speed", speed, Sbug.speeds, customPlacementValue(speed)) {
        update(entry.copy(extra2 = (heading shl 8) or it))
    }
    EditableNumberRow("Trigger range", range, 0..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
        update(entry.copy(extra3 = (path shl 8) or it))
    }
    if (range == 0) Text("A range of 0 keeps this Sbug idle.", fontSize = LocalEditorTheme.current.fontSize.value.detail)
}

@Composable
private fun SparkFields(entry: EnemyEntry, defaultInterval: Int, update: (EnemyEntry) -> Unit) {
    val mode = Spark.mode(entry)
    PlacementChoice("Spark pattern", mode, Spark.modes, customPlacementValue(mode)) {
        update(entry.copy(extra2 = (entry.extra2 and 3.inv()) or it))
    }
    if (mode !in 1..2) return

    val interval = entry.extra3
    // Preserve a wrapped zero countdown or any imported random encoding until a new timing is chosen.
    val timing = when (interval) { 0 -> 2; in 1..0x7FFF -> 0; else -> 1 }
    PlacementChoice("Timing", timing, mapOf(0 to "Fixed", 1 to "Random · 4–67 frames"), "Fixed · 65,536 frames") {
        if (it != timing) update(entry.copy(extra3 = if (it == 0) defaultInterval else 0xFFFF))
    }
    if (timing == 0) {
        EditableNumberRow(if (mode == 1) "Active time" else "Drop interval", interval, 1..0x7FFF, suffix = "frames",
            live = true, labelWidth = tilePropertiesLabelWidth()) { update(entry.copy(extra3 = it)) }
    }
    if (mode == 1) Text("Off for ${Spark.frames(interval, inactive = true)} frames between bursts.",
        fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun EnemyTriggerRangeField(label: String, value: Int, default: Int, update: (Int) -> Unit) {
    if (value in enemyTriggerRange) {
        EditableNumberRow(label, value, enemyTriggerRange, suffix = "px", live = true,
            labelWidth = tilePropertiesLabelWidth(), onValueChange = update)
    } else {
        // Imported high words wrap the game's signed comparison and have no simple radius.
        PlacementChoice(label, value, mapOf(default to "$default px"), customPlacementValue(value), update)
    }
}

@Composable
private fun WallSpitterFields(entry: EnemyEntry, parser: RomParser, update: (EnemyEntry) -> Unit) {
    val heightTriggered = WallSpitter.heightTriggered(entry)
    PlacementChoice("Attack style", if (heightTriggered) 1 else 0, WallSpitter.styles) { update(WallSpitter.withStyle(entry, it)) }
    if (heightTriggered) {
        val range = entry.extra3 ushr 8
        EditableNumberRow("Vertical range", range, 0..255, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(entry.copy(extra3 = (it shl 8) or (entry.extra3 and 0xFF)))
        }
        if (range == 0) Text("Choose a range above 0 px to enable shots.", fontSize = LocalEditorTheme.current.fontSize.value.detail)
    } else {
        EditableNumberRow("Shot pause", entry.extra2 ushr 8, 0..255, suffix = "frames", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(entry.copy(extra2 = (it shl 8) or (entry.extra2 and 0xFF)))
        }
    }
    val facingRight = PlacementOrientation.WALL_SPITTER.indexOf(entry) == 1
    val speeds = remember(parser, facingRight) { (0..7).associateWith { WallSpitter.fireballSpeed(parser, it, facingRight) } }
    val speed = entry.extra3 and 0xFF
    PlacementChoice("Fireball speed", speed, speeds, customPlacementValue(speed)) {
        update(entry.copy(extra3 = (entry.extra3 and 0xFF00) or it))
    }
}

@Composable
private fun PiratePatrolFields(patrol: PiratePatrol, defaultDistance: Int, entry: EnemyEntry, update: (EnemyEntry) -> Unit) {
    val choices = remember(patrol, defaultDistance) {
        val presets = if (patrol == PiratePatrol.WALKING) listOf(8, 16, 24, 32, 48, 64, 128) else listOf(32, 64, 96, 128, 160, 256)
        (presets + defaultDistance).distinct().sorted().associateWith { px ->
            if (px == 16) "1 tile" else (px / 16.0).toString().removeSuffix(".0") + " tiles"
        } + (-1 to "Custom distance")
    }
    var custom by remember(entry.id) { mutableStateOf(false) }
    val distance = entry.extra3
    val customInput = custom || (distance !in choices && distance in 0..patrol.maxDistance)
    PlacementChoice(patrol.distanceLabel, if (customInput) -1 else distance, choices, customPlacementValue(distance)) { choice ->
        custom = choice == -1
        if (!custom) update(entry.copy(extra3 = choice))
    }
    if (customInput) {
        EditableNumberRow("Distance", distance, 0..patrol.maxDistance, suffix = "px", live = true,
            labelWidth = tilePropertiesLabelWidth()) {
            custom = true
            update(entry.copy(extra3 = it))
        }
    }
    PlacementChoice(patrol.behaviorLabel, patrol.behavior(entry), patrol.behaviors) {
        update(patrol.withBehavior(entry, it))
    }
}

@Composable
private fun GripperPatrolFields(
    entry: EnemyEntry, patrol: GripperPatrol?, select: (GripperPatrol?) -> Unit, update: (EnemyEntry) -> Unit,
) {
    PlacementChoice("Patrol", patrol?.ordinal ?: -1, GripperPatrol.choices) { select(GripperPatrol.entries.getOrNull(it)) }
    if (patrol == null) {
        EditableNumberRow("Left limit", entry.extra2, 0..65535, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(entry.copy(extra2 = it))
        }
        EditableNumberRow("Right limit", entry.extra3, 0..65535, suffix = "px", live = true, labelWidth = tilePropertiesLabelWidth()) {
            update(entry.copy(extra3 = it))
        }
    }
    if (entry.extra2 >= entry.extra3 || entry.x !in entry.extra2..entry.extra3) {
        Text("For a patrol, place X between distinct left and right limits.", fontSize = LocalEditorTheme.current.fontSize.value.detail,
            color = MaterialTheme.colorScheme.error)
    }
}

private fun hexWord(word: Int) = "$" + word.toString(16).uppercase().padStart(4, '0')


@Composable
internal fun PlacementChoice(label: String, value: Int, choices: Map<Int, String>, custom: String = "", select: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val canChoose = choices.isNotEmpty() && (choices.size > 1 || value !in choices)
    TilePickerField(label, choices[value] ?: custom, label, canChoose, { open = true }) {
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { (code, name) ->
                DropdownMenuItem(text = { Text(name, fontSize = LocalEditorTheme.current.fontSize.value.body) },
                    onClick = { open = false; select(code) }, modifier = Modifier.heightIn(min = 32.dp))
            }
        }
    }
}

@Composable
private fun EnemyFlags(entry: EnemyEntry, update: (EnemyEntry) -> Unit) {
    val flags = listOf(0x8000 to "Solid to Samus", 0x0100 to "Invisible", 0x0800 to "Process off-screen",
        0x0400 to "Intangible", 0x1000 to "Block plasma", 0x2000 to "Process instructions")
    @Composable fun Flag(label: String, checked: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = set).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked, onCheckedChange = null, modifier = Modifier.size(18.dp))
            Text(label, fontSize = LocalEditorTheme.current.fontSize.value.body, modifier = Modifier.padding(start = 6.dp))
        }
    }
    for ((bit, label) in flags) {
        Flag(label, entry.properties and bit != 0) { checked ->
            update(entry.copy(properties = if (checked) entry.properties or bit else entry.properties and bit.inv()))
        }
    }
    // Shutter AI consumes the extra word as movement data and clears it on initialization.
    if (entry.id in ShutterPlacement.profiles) return
    Flag("Extended spritemap", entry.extra1 and 4 != 0) { checked ->
        update(entry.copy(extra1 = if (checked) entry.extra1 or 4 else entry.extra1 and 4.inv()))
    }
}
