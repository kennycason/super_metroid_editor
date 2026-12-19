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
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.EnemyGraphicsSlots
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

@Composable
internal fun EnemyPlacementEditor(
    enemy: EnemyEntry, name: String, parser: RomParser, editor: EditorState, onSave: (EnemyEntry) -> Unit, onCancel: () -> Unit,
    onPatrolPreview: (EnemyEntry?) -> Unit,
) {
    var draft by remember(enemy) { mutableStateOf(enemy) }
    val profile = enemyPlacementProfile(enemy.id)
    val roomWidth = editor.workingBlocksWide * 16
    var patrol by remember(enemy, roomWidth) {
        mutableStateOf(if (profile?.movement == EnemyMovement.BOUNDED_PATROL) GripperPatrol.of(enemy, roomWidth) else null)
    }
    var advanced by remember(enemy) { mutableStateOf(profile == null) }
    val invalid = remember(enemy) { mutableStateMapOf<Any, Unit>() }
    val font = LocalEditorTheme.current.fontSize.value
    if (profile?.movement == EnemyMovement.BOUNDED_PATROL) {
        val publish by rememberUpdatedState(onPatrolPreview)
        DisposableEffect(draft) {
            publish(draft)
            onDispose { publish(null) }
        }
    }
    CompositionLocalProvider(LocalInvalidNumberInputs provides invalid) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EnemyPlacementThumbnail(draft, name)
                Column {
                    Text(name, fontSize = font.body, fontWeight = FontWeight.Bold)
                    Text("ID " + hexWord(enemy.id), fontSize = font.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            EditableNumberRow("X:", draft.x, 0..65535, live = true, labelWidth = tilePropertiesLabelWidth()) { x ->
                val moved = draft.copy(x = x)
                draft = patrol?.apply(moved, roomWidth) ?: moved
            }
            EditableNumberRow("Y:", draft.y, 0..65535, live = true, labelWidth = tilePropertiesLabelWidth()) { draft = draft.copy(y = it) }

            if (profile != null) {
                Text(profile.description, fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                EnemyMovementFields(profile, draft, parser) { draft = it }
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
                Surface(onClick = { onSave(draft) }, enabled = invalid.isEmpty(), shape = MaterialTheme.shapes.small,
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
internal fun rememberEnemyGraphicsSlots(editor: EditorState?, roomId: Int): EnemyGraphicsSlots? =
    remember(editor, roomId, editor?.currentRoomId, editor?.currentStateId, editor?.editVersion, editor?.romVersion,
        editor?.asmNavigationEnabled, editor?.asmVisualSourceRevision, editor?.enemyPreviewProblem) {
        editor?.takeIf { it.currentRoomId == roomId }?.enemyGraphicsSlots()
    }

@Composable
internal fun EnemyPlacementThumbnail(entry: EnemyEntry, name: String, blocked: Boolean = false) {
    val image = EnemySpriteCache.getPreview(entry)?.image
    val error = MaterialTheme.colorScheme.error
    val frame = if (blocked) Modifier.drawWithContent {
        drawContent()
        val stroke = 2.dp.toPx()
        drawRect(error, style = Stroke(stroke))
        drawLine(error, Offset.Zero, Offset(size.width, size.height), stroke)
        drawLine(error, Offset(size.width, 0f), Offset(0f, size.height), stroke)
    } else Modifier
    Box(Modifier.size(32.dp).then(frame), contentAlignment = Alignment.Center) {
        if (image == null) {
            Box(Modifier.size(9.dp).rotate(45f).background(MaterialTheme.colorScheme.tertiary)
                .semantics { contentDescription = "$name placement marker" })
        } else {
            val bitmap = remember(image) { image.toComposeImageBitmap() }
            Image(bitmap, contentDescription = "$name preview",
                modifier = Modifier.size(32.dp).scale(if (shouldFlipEnemySprite(entry)) -1f else 1f, 1f),
                filterQuality = FilterQuality.None)
        }
    }
}

@Composable
private fun EnemyMovementFields(profile: EnemyPlacementProfile, entry: EnemyEntry, parser: RomParser, update: (EnemyEntry) -> Unit) {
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
    if (profile.movement == EnemyMovement.SKULTERA) {
        val path = SkulteraPath.choice(entry.extra3)
        PlacementChoice("Swim path", path, SkulteraPath.choices, SkulteraPath.display(entry.extra3)) {
            if (it != path) update(entry.copy(extra3 = it))
        }
    }
    if (profile.movement == EnemyMovement.BOYON || profile.movement == EnemyMovement.PUYO) {
        val boyon = profile.movement == EnemyMovement.BOYON
        if (boyon) {
            PlacementChoice("Bounce", entry.extra2, BoyonBounce.choices, BoyonBounce.display(entry.extra2)) {
                update(entry.copy(extra2 = it))
            }
        } else {
            EditableNumberRow("Hop pause", puyoPauseFrames(entry.extra2), 0..0x8000, suffix = "frames", live = true,
                labelWidth = tilePropertiesLabelWidth()) { update(entry.copy(extra2 = it)) }
        }
        val label = if (boyon) "Trigger range" else "Long hop range"
        if (entry.extra3 in horizontalTriggerRange) {
            EditableNumberRow(label, entry.extra3, horizontalTriggerRange, suffix = "px", live = true,
                labelWidth = tilePropertiesLabelWidth()) { update(entry.copy(extra3 = it)) }
        } else {
            // Imported high words wrap the game's signed comparison and have no simple radius.
            PlacementChoice(label, entry.extra3, mapOf(profile.parameter2 to "${profile.parameter2} px"),
                customPlacementValue(entry.extra3)) { update(entry.copy(extra3 = it)) }
        }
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
private fun PlacementChoice(label: String, value: Int, choices: Map<Int, String>, custom: String = "", select: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val canChoose = choices.size > 1 || value !in choices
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
    Flag("Extended spritemap", entry.extra1 and 4 != 0) { checked ->
        update(entry.copy(extra1 = if (checked) entry.extra1 or 4 else entry.extra1 and 4.inv()))
    }
}
