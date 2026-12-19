package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.CustomItemDef
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.RomParser

internal data class ItemSpriteCoord(val x: Int, val y: Int)

internal data class ItemLocation(
    val itemName: String,
    val shortLabel: String,
    val sprite: ItemSpriteCoord?,
    val plm: RomParser.PlmEntry,
    val room: RoomInfo,
    val area: Int,
    val customItemId: String? = null,
    val iconColor: Int? = null,
    val pickupGraphics: List<Int>? = null,
) {
    val areaName: String get() = itemAreaName(area)
    val navigationKey: String
        get() = "${room.handle}:${plm.id}:${plm.x}:${plm.y}:${plm.param}"
}

private data class ItemLocationDef(
    val name: String,
    val shortLabel: String,
    val sprite: ItemSpriteCoord?,
    val customItemId: String? = null,
    val iconColor: Int? = null,
    val pickupGraphics: List<Int>? = null,
)

private val ITEM_SPRITE_COORDS = mapOf(
    "Morph Ball" to ItemSpriteCoord(0, 0),
    "Bomb" to ItemSpriteCoord(32, 0),
    "Energy Tank" to ItemSpriteCoord(64, 0),
    "Missile" to ItemSpriteCoord(0, 16),
    "Super Missile" to ItemSpriteCoord(32, 16),
    "Power Bomb" to ItemSpriteCoord(64, 16),
    "Reserve Tank" to ItemSpriteCoord(96, 16),
    "Hi-Jump Boots" to ItemSpriteCoord(0, 32),
    "Speed Booster" to ItemSpriteCoord(32, 32),
    "Grapple Beam" to ItemSpriteCoord(64, 32),
    "X-Ray Scope" to ItemSpriteCoord(96, 32),
    "Spring Ball" to ItemSpriteCoord(0, 48),
    "Space Jump" to ItemSpriteCoord(32, 48),
    "Screw Attack" to ItemSpriteCoord(64, 48),
    "Charge Beam" to ItemSpriteCoord(96, 48),
    "Spazer" to ItemSpriteCoord(0, 64),
    "Wave Beam" to ItemSpriteCoord(32, 64),
    "Ice Beam" to ItemSpriteCoord(64, 64),
    "Plasma Beam" to ItemSpriteCoord(96, 64),
    "Varia Suit" to ItemSpriteCoord(0, 80),
    "Gravity Suit" to ItemSpriteCoord(32, 80),
)

private val MAJOR_ITEM_ORDER = listOf(
    "Morph Ball",
    "Bomb",
    "Spring Ball",
    "Hi-Jump Boots",
    "Speed Booster",
    "Space Jump",
    "Screw Attack",
    "Varia Suit",
    "Gravity Suit",
    "Grapple Beam",
    "X-Ray Scope",
    "Charge Beam",
    "Ice Beam",
    "Wave Beam",
    "Spazer",
    "Plasma Beam",
)

private val PICKUP_SECTION_TITLES = mapOf(
    "Energy Tank" to "Energy Tanks",
    "Reserve Tank" to "Reserve Tanks",
    "Missile" to "Missiles",
    "Super Missile" to "Super Missiles",
    "Power Bomb" to "Power Bombs",
)

private data class ItemLocationSection(val key: String, val title: String, val locations: List<ItemLocation>)

private fun otherItemSections(
    nativeLocations: Map<String, List<ItemLocation>>,
    customLocations: Map<String, List<ItemLocation>>,
): List<ItemLocationSection> = buildList {
    for ((name, placements) in nativeLocations) {
        if (name !in PICKUP_SECTION_TITLES && (placements.size > 1 || name !in MAJOR_ITEM_ORDER)) {
            add(ItemLocationSection("native:$name", name, placements))
        }
    }
    for ((id, placements) in customLocations) {
        if (placements.size > 1) add(ItemLocationSection("patch:$id", placements.first().itemName, placements))
    }
}.sortedWith(compareBy({ it.title.lowercase() }, { it.key }))

private fun ItemLocation.selectionKey(inGrid: Boolean) = if (inGrid) "grid:$navigationKey" else navigationKey

private val LOCATION_ITEM_SORT = compareBy<ItemLocation>(
    { if (it.area < 0) Int.MAX_VALUE else it.area },
    { it.room.getRoomIdAsInt() },
    { it.plm.y },
    { it.plm.x },
    { it.plm.id },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemLocationPanel(
    rooms: List<RoomInfo>,
    selectedRoom: RoomInfo?,
    romParser: RomParser?,
    editorState: EditorState,
    onRoomSelected: (RoomInfo) -> Unit,
    modifier: Modifier = Modifier,
    onKeyboardNavigatorChanged: (((Int) -> Boolean)?) -> Unit = {},
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val itemBitmap = remember {
        try {
            useResource("item_sprites.png") { loadImageBitmap(it) }
        } catch (_: Exception) {
            null
        }
    }

    val editVersion = editorState.editVersion
    val romVersion = editorState.romVersion
    val patchVersion = editorState.patchVersion
    val customItems = remember(patchVersion, editorState.project.patches) {
        editorState.enabledCustomItems()
    }
    val itemLocations = remember(rooms, romParser, editVersion, romVersion, customItems, editorState.project,
        editorState.asmNavigationEnabled, editorState.asmPlmSourceBridge, editorState.asmVisualSourceRevision) {
        if (romParser == null) emptyList()
        else collectItemLocations(rooms, romParser, editorState, customItems)
    }

    val nativeLocations = remember(itemLocations) {
        itemLocations.filter { it.customItemId == null }.groupBy { it.itemName }
    }
    val customLocations = remember(itemLocations) { customItemLocationsById(itemLocations) }
    val majorLocations = remember(nativeLocations) { MAJOR_ITEM_ORDER.mapNotNull { nativeLocations[it]?.first() } }
    val pickupSections = remember(nativeLocations) {
        PICKUP_SECTION_TITLES.map { (name, title) -> ItemLocationSection("native:$name", title, nativeLocations[name].orEmpty()) }
    }
    val otherSections = remember(nativeLocations, customLocations) {
        otherItemSections(nativeLocations, customLocations)
    }
    val gridLocations = remember(majorLocations, customItems, customLocations) {
        majorLocations + customItems.mapNotNull { customLocations[it.id]?.first() }
    }
    val navigableLocations = remember(gridLocations, pickupSections, otherSections) {
        gridLocations + pickupSections.flatMap { it.locations } + otherSections.flatMap { it.locations }
    }
    val navigationKeys = remember(navigableLocations, gridLocations.size) {
        navigableLocations.mapIndexed { index, location -> location.selectionKey(inGrid = index < gridLocations.size) }
    }
    var selectedLocationKey by remember { mutableStateOf<String?>(null) }
    val selectedRoomHandle = selectedRoom?.handle
    val selectedLocationIndexByKey = navigationKeys.indexOf(selectedLocationKey)
    val selectedLocationIndex = if (selectedLocationIndexByKey >= 0) {
        selectedLocationIndexByKey
    } else {
        navigableLocations.indexOfFirst { it.room.handle == selectedRoomHandle }
    }
    val navigationFocusRequester = rememberVerticalSelectionFocusRequester(
        enabled = navigableLocations.isNotEmpty(),
        requestFocusKey = romParser
    )

    fun selectLocation(location: ItemLocation, inGrid: Boolean = false) {
        requestVerticalSelectionFocus(navigationFocusRequester)
        selectedLocationKey = location.selectionKey(inGrid)
        editorState.scrollTargetBlockX = location.plm.x
        editorState.scrollTargetBlockY = location.plm.y
        onRoomSelected(location.room)
    }

    fun selectIndex(index: Int) = selectLocation(navigableLocations[index], inGrid = index < gridLocations.size)

    fun isSelectedLocation(location: ItemLocation, inGrid: Boolean = false): Boolean {
        val selectedKey = selectedLocationKey
        return if (selectedKey != null) {
            location.selectionKey(inGrid) == selectedKey
        } else {
            selectedRoomHandle == location.room.handle
        }
    }

    LaunchedEffect(navigableLocations, navigationKeys, selectedRoomHandle) {
        if (selectedRoomHandle == null) {
            selectedLocationKey = null
            return@LaunchedEffect
        }

        if (navigableLocations.getOrNull(selectedLocationIndexByKey)?.room?.handle != selectedRoomHandle) {
            selectedLocationKey = navigationKeys.getOrNull(navigableLocations.indexOfFirst { it.room.handle == selectedRoomHandle })
        }
    }

    DisposableEffect(navigableLocations, gridLocations.size, selectedLocationIndex) {
        val navigator: (Int) -> Boolean = { delta ->
            if (navigableLocations.isEmpty()) {
                false
            } else {
                val step = if (delta < 0) -1 else 1
                val nextIndex = if (selectedLocationIndex in navigableLocations.indices) {
                    (selectedLocationIndex + step + navigableLocations.size) % navigableLocations.size
                } else if (step < 0) {
                    navigableLocations.lastIndex
                } else {
                    0
                }
                selectIndex(nextIndex)
                true
            }
        }
        onKeyboardNavigatorChanged(navigator)
        onDispose { onKeyboardNavigatorChanged(null) }
    }

    Surface(
        modifier = modifier.verticalSelectionKeyNavigation(
            focusRequester = navigationFocusRequester,
            itemCount = navigableLocations.size,
            selectedIndex = selectedLocationIndex,
            enabled = navigableLocations.isNotEmpty(),
            onSelectIndex = ::selectIndex
        ),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Items (${itemLocations.size})",
                    fontSize = fs.heading,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }

            Divider()

            if (romParser == null || rooms.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Open a ROM to see item locations",
                        fontSize = fs.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@Column
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "major_header") {
                    ItemSectionHeader("Major")
                }
                item(key = "major_grid") {
                    if (majorLocations.isEmpty()) {
                        EmptyItemSection("No major items found")
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (location in majorLocations) {
                                MajorItemButton(
                                    bitmap = itemBitmap,
                                    location = location,
                                    isSelected = isSelectedLocation(location, inGrid = true),
                                    onClick = { selectLocation(location, inGrid = true) },
                                )
                            }
                        }
                    }
                }

                if (customItems.isNotEmpty()) {
                    item(key = "custom_header") {
                        ItemSectionHeader("Patch Items")
                    }
                    item(key = "custom_grid") {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (item in customItems) {
                                key(item.id) {
                                    val placements = customLocations[item.id].orEmpty()
                                    val first = placements.firstOrNull()
                                    CustomItemTile(itemBitmap, item, placements, first != null && isSelectedLocation(first, inGrid = true)) {
                                        selectLocation(it, inGrid = true)
                                    }
                                }
                            }
                        }
                    }
                }

                for (section in pickupSections) {
                    itemRows(section, itemBitmap, ::isSelectedLocation, ::selectLocation)
                }
                if (otherSections.isNotEmpty()) {
                    item("other_header") { ItemSectionHeader("Other Items") }
                    for (section in otherSections) {
                        itemRows(section, itemBitmap, ::isSelectedLocation, ::selectLocation, subheading = true)
                    }
                }
            }
        }
    }
}

internal fun customItemLocationsById(locations: List<ItemLocation>): Map<String, List<ItemLocation>> =
    locations.filter { it.customItemId != null }.groupBy { requireNotNull(it.customItemId) }

internal fun collectItemLocations(
    rooms: List<RoomInfo>,
    romParser: RomParser,
    editorState: EditorState?,
    customItems: List<CustomItemDef>,
    roomAreas: Map<String, Int> = collectRoomAreas(rooms, romParser, editorState),
): List<ItemLocation> {
    val itemDefByPlmId = buildMap {
        for (def in RomParser.ITEM_DEFS) {
            val locationDef = ItemLocationDef(
                name = def.name,
                shortLabel = def.shortLabel,
                sprite = ITEM_SPRITE_COORDS[def.name],
            )
            put(def.chozoId, locationDef)
            put(def.visibleId, locationDef)
            put(def.hiddenId, locationDef)
        }
        for (item in customItems) {
            val locationDef = ItemLocationDef(
                name = item.name,
                shortLabel = item.shortLabel,
                sprite = ItemSpriteCoord(item.iconX, item.iconY),
                customItemId = item.id,
                iconColor = item.longBeamOrbColor,
                pickupGraphics = item.pickupGraphics,
            )
            item.chozoPlmId?.let { put(it, locationDef) }
            item.visiblePlmId?.let { put(it, locationDef) }
            item.hiddenPlmId?.let { put(it, locationDef) }
        }
    }

    val result = mutableListOf<ItemLocation>()
    for (roomInfo in rooms) {
        val roomId = try {
            roomInfo.getRoomIdAsInt()
        } catch (_: Exception) {
            continue
        }
        val plms = try {
            editorState?.effectivePlmsForRoom(roomId, romParser, allStates = true)
                ?: romParser.getAllPlmEntriesForRoom(roomId)
        } catch (_: Exception) {
            emptyList()
        }

        for (plm in plms) {
            val def = itemDefByPlmId[plm.id] ?: continue
            result.add(
                ItemLocation(
                    itemName = def.name,
                    shortLabel = def.shortLabel,
                    sprite = def.sprite,
                    plm = plm,
                    room = roomInfo,
                    area = roomAreas[roomInfo.handle] ?: -1,
                    customItemId = def.customItemId,
                    iconColor = def.iconColor,
                    pickupGraphics = def.pickupGraphics,
                )
            )
        }
    }

    return result.sortedWith(LOCATION_ITEM_SORT)
}

internal fun List<ItemLocation>.vanillaItemsNamed(itemName: String): List<ItemLocation> =
    filter { it.customItemId == null && it.itemName == itemName }

@Composable
private fun ItemSectionHeader(title: String, subheading: Boolean = false) {
    val fs = LocalEditorTheme.current.fontSize.value
    Text(
        text = title,
        fontSize = if (subheading) fs.detail else fs.body,
        fontWeight = if (subheading) FontWeight.SemiBold else FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun EmptyItemSection(text: String) {
    val fs = LocalEditorTheme.current.fontSize.value
    Text(
        text = text,
        fontSize = fs.detail,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.itemRows(
    section: ItemLocationSection,
    bitmap: ImageBitmap?,
    isSelectedLocation: (ItemLocation) -> Boolean,
    onLocationSelected: (ItemLocation) -> Unit,
    subheading: Boolean = false,
) {
    val (key, title, locations) = section
    item(key = "${key}_header") {
        ItemSectionHeader("$title (${locations.size})", subheading)
    }
    if (locations.isEmpty()) {
        item(key = "${key}_empty") {
            EmptyItemSection("No ${title.lowercase()} found")
        }
        return
    }

    itemsIndexed(
        items = locations,
        key = { index, location ->
            "${key}_${location.navigationKey}_$index"
        },
    ) { index, location ->
        ItemLocationRow(
            bitmap = bitmap,
            location = location,
            index = index + 1,
            isSelected = isSelectedLocation(location),
            onClick = { onLocationSelected(location) },
        )
    }
}

@Composable
private fun CustomItemTile(
    bitmap: ImageBitmap?,
    item: CustomItemDef,
    placements: List<ItemLocation>,
    isSelected: Boolean,
    onSelect: (ItemLocation) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val location = placements.firstOrNull()
    Surface(
        modifier = Modifier
            .alpha(if (location == null) 0.50f else 1f)
            .clickable(enabled = location != null) { location?.let(onSelect) },
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemGlyph(
                bitmap = bitmap,
                sprite = ItemSpriteCoord(item.iconX, item.iconY),
                label = item.shortLabel,
                sizeDp = 22,
                iconColor = item.longBeamOrbColor,
                pickupGraphics = item.pickupGraphics,
            )
            Spacer(Modifier.width(6.dp))
            Column {
                Text(
                    text = if (placements.size > 1) "${item.name} (${placements.size})" else item.name,
                    fontSize = fs.detail,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = location?.room?.name ?: "Not placed",
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MajorItemButton(
    bitmap: ImageBitmap?,
    location: ItemLocation,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(32.dp)
            .clickable(onClick = onClick),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            ItemGlyph(
                bitmap = bitmap,
                sprite = location.sprite,
                label = location.shortLabel,
                sizeDp = 24,
            )
        }
    }
}

@Composable
private fun ItemLocationRow(
    bitmap: ImageBitmap?,
    location: ItemLocation,
    index: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemGlyph(
                bitmap = bitmap,
                sprite = location.sprite,
                label = location.shortLabel,
                sizeDp = 20,
                iconColor = location.iconColor,
                pickupGraphics = location.pickupGraphics,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "#$index ${location.areaName}",
                    fontSize = fs.body,
                    fontWeight = FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = location.room.name,
                    fontSize = fs.detail,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "(${location.plm.x},${location.plm.y})",
                fontSize = fs.detail,
                fontFamily = FontFamily.Monospace,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ItemGlyph(
    bitmap: ImageBitmap?,
    sprite: ItemSpriteCoord?,
    label: String,
    sizeDp: Int,
    iconColor: Int? = null,
    pickupGraphics: List<Int>? = null,
) {
    val orb = remember(iconColor, pickupGraphics) {
        (pickupGraphics?.let(::pickupFrameImage) ?: iconColor?.let(::longBeamOrbImage))?.toComposeImageBitmap()
    }
    val image = orb ?: bitmap
    if (image != null && (sprite != null || orb != null)) {
        Canvas(modifier = Modifier.size(sizeDp.dp)) {
            drawImage(
                image = image,
                srcOffset = if (orb != null) IntOffset.Zero else IntOffset(checkNotNull(sprite).x, sprite.y),
                srcSize = IntSize(16, 16),
                dstOffset = IntOffset(0, 0),
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                filterQuality = FilterQuality.None,
            )
        }
    } else {
        Surface(
            modifier = Modifier.size(sizeDp.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(4.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = label.take(2),
                    fontSize = LocalEditorTheme.current.fontSize.value.detail,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

private fun itemAreaName(area: Int): String = when (area) {
    0 -> "Crateria"
    1 -> "Brinstar"
    2 -> "Norfair"
    3 -> "Wrecked Ship"
    4 -> "Maridia"
    5 -> "Tourian"
    6 -> "Ceres"
    else -> "Unknown"
}
