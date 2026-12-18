package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.PickupAppearance
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.rom.ChargeUpgradesPatch
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.PatchPickups
import com.supermetroid.editor.rom.PickupSprite
import com.supermetroid.editor.rom.ProjectileSprites
import com.supermetroid.editor.rom.RomParser
import java.awt.image.BufferedImage

private fun frameImage(pixels: IntArray, frame: Int) = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
    setRGB(0, 0, 16, 16, pixels, frame * 16, 32)
}

internal fun pickupFrameImage(graphics: List<Int>) = frameImage(PickupSprite.pixels(graphics), 0)

@Composable
internal fun PatchPickupEditor(
    patch: SmPatch, items: List<PatchPickups.Item>, editor: EditorState, parser: RomParser?, modifier: Modifier,
) {
    var selected by remember { mutableStateOf(0) }
    val item = items[selected]
    val revision = editor.patchVersion
    val appearance = patch.pickupAppearance[item.id] ?: PickupAppearance()
    val source = remember(item, revision) { runCatching { PatchPickups.defaultGraphics(patch, item) } }
    val graphics = appearance.graphics ?: source.getOrNull()
    val sheet = remember(graphics) { graphics?.let { runCatching { PickupSprite.pixels(it) } } }
    var editPickup by remember(item) { mutableStateOf(false) }
    var flareSheet by remember(parser) { mutableStateOf<NativeSpriteEditorState.Sheet?>(null) }
    var error by remember(item) { mutableStateOf<String?>(null) }

    val pixels = sheet?.getOrNull()
    if (editPickup && graphics != null && pixels != null) {
        SpritePixelEditor(label = "${item.fanfare} pickup", initialPixels = pixels, imageWidth = 32, imageHeight = 16,
            fixedPalette = PickupSprite.palette,
            liveReferenceFrames = { draft, _, _ -> List(2) { frameImage(draft, it).toComposeImageBitmap() } },
            onApply = { draft ->
                val encoded = PickupSprite.encode(graphics, draft)
                editor.setPickupAppearance(patch, item, appearance.copy(graphics = encoded.takeUnless { it == source.getOrNull() }))
                editPickup = false
            },
            onClose = { editPickup = false }, modifier = modifier)
        return
    }
    if (parser != null) flareSheet?.let { open ->
        NativeSpritePixelEditing(parser, editor, open, { ProjectileSprites(it).overchargeFlare() }, { flareSheet = null }, modifier)
        return
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (items.size > 1) SpriteOptionSelector(items.map { it.fanfare }, selected, { selected = it })
        key(item.id) {
            val fanfare = item.defaultFanfare(patch)
            PickupNameField("Fanfare text", fanfare, appearance.fanfareText,
                "Up to 19 letters, spaces, periods or hyphens, e.g. FOCUS BEAM.", LongBeamPatch::validName) {
                editor.setPickupAppearance(patch, item, appearance.copy(fanfareText = it))
            }
            if (item.weaponsRow != null) ShowBeamInInventory(patch, editor)
            item.inventory?.let { inventory ->
                PickupNameField("Inventory display name", inventory, appearance.inventoryName,
                    "Up to ${item.inventoryLimit} letters, digits, spaces, periods or hyphens, e.g. FOCUS.",
                    { PatchPickups.validInventoryName(item, it) }) {
                    editor.setPickupAppearance(patch, item, appearance.copy(inventoryName = it))
                }
            }
            if (item.id == "hyper_beam") Text("This label appears whenever Hyper Beam mode is active.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail)
            Text("Pickup sprite", style = MaterialTheme.typography.titleSmall)
            Text("The visible item, Chozo orb and hidden block use these two frames.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pixels != null) for (i in 0..1) {
                    val bitmap = remember(pixels, i) { frameImage(pixels, i).toComposeImageBitmap() }
                    Canvas(Modifier.size(56.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        drawImage(bitmap, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
                    }
                }
                SpriteWorkspaceAction("Edit pixels", { editPickup = true }, pixels != null && source.isSuccess)
                if (appearance.graphics != null) TextButton(onClick = {
                    editor.setPickupAppearance(patch, item, appearance.copy(graphics = null))
                }) { Text("Restore sprite") }
            }
            (source.exceptionOrNull() ?: sheet?.exceptionOrNull())?.let {
                Text(it.message ?: "Pickup art unavailable", color = MaterialTheme.colorScheme.error)
            }
        }
        if (patch.id == ChargeUpgradesPatch.Upgrade.OVERCHARGE.patchId) {
            Text(ProjectileSprites.OVERCHARGE_FLARE, style = MaterialTheme.typography.titleSmall)
            if (parser == null) Text("Load a ROM to preview the cannon flare.")
            else {
                val animation = remember(parser, editor.spriteVersion, editor.paletteVersion, editor.asmVisualSourceRevision) {
                    runCatching { ProjectileSprites(editor.nativeSprites.previewParser(parser)).overchargeFlare() }
                }
                Text("Overcharge uses the white flash palette. Tiles $50–$53 in the shared sprite sheet also supply the regular charge flare.",
                    fontSize = LocalEditorTheme.current.fontSize.value.detail)
                val status = editor.nativeSpriteEditingStatus("9AD200")
                SpriteWorkspaceAction("Edit shared flare pixels", {
                    runCatching { editor.nativeSprites.loadSheet(parser, "9AD200", ProjectileSprites.FLASH_PALETTE) }
                        .onSuccess { flareSheet = it }.onFailure { error = it.message }
                }, status.editable)
                status.message?.let { Text(it, fontSize = LocalEditorTheme.current.fontSize.value.detail) }
                (error ?: animation.exceptionOrNull()?.message)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                AnimationPlayer(animation.getOrNull(), previewSize = 112)
            }
        }
    }
}

@Composable
private fun PickupNameField(
    label: String, default: String, override: String?, hint: String, valid: (String) -> Boolean, onChange: (String?) -> Unit,
) {
    var draft by remember(default) { mutableStateOf(override ?: default) }
    val invalid = !valid(draft)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppOutlinedTextField(draft, { next ->
                draft = next
                if (valid(next)) onChange(next.takeUnless { it.isBlank() || it.equals(default, ignoreCase = true) })
            }, Modifier.width(234.dp).testTag(label), label = label, singleLine = true)
            if (draft != default || override != null) TextButton(onClick = { draft = default; onChange(null) }) { Text("Restore") }
        }
        Text(if (invalid) "$hint Saved text: ${override ?: default}" else if (draft.isBlank()) "Using $default" else hint,
            fontSize = LocalEditorTheme.current.fontSize.value.detail,
            color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
