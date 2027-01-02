package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import java.awt.event.MouseEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.supermetroid.editor.data.CommunitySamusSpriteSource
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.CommunitySamusSourceCodec
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RoomRenderData
import com.supermetroid.editor.rom.SamusCommunityAnimationCatalog
import com.supermetroid.editor.rom.SamusCommunityLivePoseMapper
import com.supermetroid.editor.rom.SamusCommunitySheetDecoder
import com.supermetroid.editor.rom.SamusSpriteDecoder
import com.supermetroid.editor.rom.readEditableLibraryBackground
import io.github.oshai.kotlinlogging.KotlinLogging
import java.awt.image.BufferedImage
import java.awt.RenderingHints
import javax.imageio.ImageIO
import kotlin.math.roundToInt

private val mapCanvasLog = KotlinLogging.logger {}
private const val ROOM_MIN_ZOOM = 0.25f
internal const val ROOM_MAX_ZOOM = 20f
private const val ROOM_MAX_FIT_ZOOM = 4f

// Keep the original quarter-step controls below 400%, then use whole steps for pixel work.
internal fun roomZoomFromSlider(step: Float): Float {
    // Material's discrete slider can report a tick a few ULPs below its integer position.
    val tick = step.roundToInt().coerceIn(0, 31)
    return if (tick <= 15) (tick + 1) / 4f else tick - 11f
}
internal fun roomZoomSliderStep(zoom: Float) = if (zoom <= 4f) zoom * 4f - 1f else zoom + 11f

// Compose packs both dimensions into one Constraints value. At high zoom on HiDPI displays
// the full room can exceed that limit. Keep both axes within 15 bits and scale at placement.
internal fun roomLayoutScale(content: IntSize, physicalZoom: Float): Int {
    var scale = 1
    while (maxOf(content.width, content.height) * physicalZoom / scale > 32_760f) scale *= 2
    return scale
}

internal fun Modifier.roomDisplayScale(factor: Int): Modifier = if (factor == 1) this else layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    layout(content.width * factor, content.height * factor) {
        content.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = factor.toFloat()
            scaleY = factor.toFloat()
        }
    }
}

private const val ROOM_ZOOM_EPSILON = 0.0005f
private val inMemoryRoomZooms = mutableStateMapOf<Int, Float>()

internal val FontSize.roomToolbarHeight: Dp get() = (body.value + 18).dp

data class SamusTrackerState(
    val x: Float,
    val y: Float,
    val poseId: Int?,
    val animationFrame: Int?,
    val equippedItems: Int,
    val spriteX: Float? = null,
    val spriteY: Float? = null,
)

internal fun samusSuitForEquippedItems(equippedItems: Int): SamusSpriteDecoder.SuitType = when {
    equippedItems and 0x0020 != 0 -> SamusSpriteDecoder.SuitType.GRAVITY
    equippedItems and 0x0001 != 0 -> SamusSpriteDecoder.SuitType.VARIA
    else -> SamusSpriteDecoder.SuitType.POWER
}

internal data class RenderedSamusTrackerFrame(
    val bitmap: ImageBitmap,
    val originX: Int,
    val originY: Int,
    val usesSpriteOrigin: Boolean = true,
    val anchorOffsetY: Int = 0,
)

internal class CommunitySamusTrackerRenderer(
    private val sheet: SamusCommunitySheetDecoder.DecodedSheet,
    private val catalog: SamusCommunityAnimationCatalog,
) {
    private data class AnimationKey(
        val groupName: String,
        val variantName: String,
        val suit: SamusSpriteDecoder.SuitType,
    )

    private data class FrameKey(
        val animation: AnimationKey,
        val frameIndex: Int,
        val anchorOffsetY: Int,
    )

    private val groups = catalog.groups.associateBy { it.name }
    private val animations = mutableMapOf<AnimationKey, com.supermetroid.editor.rom.SpriteAnimation>()
    private val renderedFrames = mutableMapOf<FrameKey, RenderedSamusTrackerFrame>()

    fun render(state: SamusTrackerState): RenderedSamusTrackerFrame? = runCatching {
        val poseId = state.poseId ?: return@runCatching null
        val animationFrame = state.animationFrame ?: return@runCatching null
        val livePose = SamusCommunityLivePoseMapper.map(poseId, animationFrame)
            ?: return@runCatching null
        val group = groups[livePose.groupName] ?: return@runCatching null
        val variant = group.variants.firstOrNull { it.name == livePose.variantName }
            ?: return@runCatching null
        val animationKey = AnimationKey(
            groupName = livePose.groupName,
            variantName = livePose.variantName,
            suit = samusSuitForEquippedItems(state.equippedItems),
        )
        val animation = animations.getOrPut(animationKey) {
            catalog.buildAnimation(sheet, group, variant, animationKey.suit)
        }
        if (animation.frames.isEmpty()) return@runCatching null
        val frameIndex = livePose.frameIndex % animation.frames.size
        val frameKey = FrameKey(animationKey, frameIndex, livePose.physicsAnchorOffsetY)
        renderedFrames.getOrPut(frameKey) {
            val frame = animation.frames[frameIndex]
            require(frame.pixels.any { it ushr 24 != 0 })
            val image = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_ARGB)
            image.setRGB(0, 0, frame.width, frame.height, frame.pixels, 0, frame.width)
            RenderedSamusTrackerFrame(
                bitmap = image.toComposeImageBitmap(),
                originX = frame.originX,
                originY = frame.originY,
                usesSpriteOrigin = false,
                anchorOffsetY = livePose.physicsAnchorOffsetY,
            )
        }
    }.getOrNull()
}

internal fun loadCommunitySamusTrackerRenderer(
    source: CommunitySamusSpriteSource,
): CommunitySamusTrackerRenderer? = runCatching {
    val sheet = CommunitySamusSourceCodec.load(source).result.sheet ?: return@runCatching null
    CommunitySamusTrackerRenderer(sheet, SamusCommunityAnimationCatalog.loadBundled())
}.getOrNull()

internal fun renderSamusTrackerFrame(
    decoder: SamusSpriteDecoder,
    state: SamusTrackerState,
): RenderedSamusTrackerFrame? = runCatching {
    val poseId = state.poseId ?: return@runCatching null
    val frameIndex = state.animationFrame ?: return@runCatching null
    if (poseId !in 0 until decoder.animationCount) return@runCatching null
    if (frameIndex !in 0 until decoder.getFrameCount(poseId)) return@runCatching null
    val pose = decoder.getPose(poseId, frameIndex) ?: return@runCatching null
    // Keep the same 96px canvas used by the Samus workspace so extended aiming,
    // grapple, and shinespark poses are not clipped in the room overlay.
    val width = 96
    val height = 96
    val originX = width / 2
    val originY = height / 2 + 8
    val pixels = decoder.renderPose(
        pose = pose,
        palette = decoder.readPalette(samusSuitForEquippedItems(state.equippedItems)),
        width = width,
        height = height,
        centerX = originX,
        centerY = originY,
    )
    if (pixels.none { it ushr 24 != 0 }) return@runCatching null
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    image.setRGB(0, 0, width, height, pixels, 0, width)
    RenderedSamusTrackerFrame(image.toComposeImageBitmap(), originX, originY)
}.getOrNull()

internal enum class RoomTileTransformShortcut {
    FLIP_HORIZONTAL,
    FLIP_VERTICAL,
    ROTATE_CLOCKWISE,
}

internal fun roomTileTransformShortcut(
    key: Key,
    commandDown: Boolean,
): RoomTileTransformShortcut? {
    if (commandDown) return null
    return when (key) {
        Key.X, Key.H -> RoomTileTransformShortcut.FLIP_HORIZONTAL
        Key.Y, Key.V -> RoomTileTransformShortcut.FLIP_VERTICAL
        Key.R -> RoomTileTransformShortcut.ROTATE_CLOCKWISE
        else -> null
    }
}

internal fun roomTileToolShortcut(key: Key, commandDown: Boolean): EditorTool? {
    if (commandDown) return null
    return when (key) {
        Key.Q, Key.S -> EditorTool.SELECT
        Key.P -> EditorTool.PAINT
        Key.F, Key.G -> EditorTool.FILL
        Key.E -> EditorTool.ERASE
        Key.I -> EditorTool.SAMPLE
        else -> null
    }
}

internal fun roomTileNudge(key: Key, step: Int): IntOffset? = when (key) {
    Key.DirectionUp -> IntOffset(0, -step)
    Key.DirectionDown -> IntOffset(0, step)
    Key.DirectionLeft -> IntOffset(-step, 0)
    Key.DirectionRight -> IntOffset(step, 0)
    else -> null
}

private fun mapCanvasLogLine(message: Any? = "") {
    val text = message?.toString() ?: ""
    when {
        text.startsWith("ERROR") || text.contains(" ERROR:") -> mapCanvasLog.error { text }
        text.startsWith("WARN") || text.contains(" WARN:") -> mapCanvasLog.warn { text }
        else -> mapCanvasLog.info { text }
    }
}

internal fun defaultRoomZoomForViewport(
    viewportWidthPx: Int,
    viewportHeightPx: Int,
    density: Float,
    roomWidthPx: Int,
    roomHeightPx: Int,
    minZoom: Float = ROOM_MIN_ZOOM,
    maxZoom: Float = ROOM_MAX_FIT_ZOOM,
): Float? {
    if (viewportWidthPx <= 0 || viewportHeightPx <= 0 || density <= 0f ||
        roomWidthPx <= 0 || roomHeightPx <= 0
    ) {
        return null
    }
    val viewportWidthDp = viewportWidthPx / density
    val viewportHeightDp = viewportHeightPx / density
    val fitWidth = viewportWidthDp / roomWidthPx
    val fitHeight = viewportHeightDp / roomHeightPx
    return maxOf(fitWidth, fitHeight).coerceIn(minZoom, maxZoom)
}

internal fun shouldSaveRoomZoom(
    hasSavedZoom: Boolean,
    zoomLevel: Float,
    fitZoom: Float,
): Boolean =
    hasSavedZoom || kotlin.math.abs(zoomLevel - fitZoom) > ROOM_ZOOM_EPSILON

/** Applies the current canvas fit until the user sets a zoom for the room. */
private class RoomCanvasZoom(private val roomId: Int?, arrivalZoom: Float?) : MutableState<Float> {
    var fitZoom by mutableStateOf(1f)
    private var manualZoom by mutableStateOf(arrivalZoom ?: roomId?.let(inMemoryRoomZooms::get))

    override var value: Float
        get() = manualZoom ?: fitZoom
        set(zoom) {
            val clamped = zoom.coerceIn(ROOM_MIN_ZOOM, ROOM_MAX_ZOOM)
            if (shouldSaveRoomZoom(manualZoom != null, clamped, fitZoom)) {
                manualZoom = clamped
                if (roomId != null) inMemoryRoomZooms[roomId] = clamped
            }
        }

    override fun component1(): Float = value
    override fun component2(): (Float) -> Unit = { value = it }
}

internal fun originalScrollTriggersAt(
    originalPlms: List<RomParser.PlmEntry>,
    x: Int,
    y: Int,
): List<RomParser.PlmEntry> =
    originalPlms.filter { it.id == 0xB703 && it.x == x && it.y == y }

internal fun reusableScrollCommandPtrs(
    originalPlms: List<RomParser.PlmEntry>,
    currentPlms: List<RomParser.PlmEntry>,
): List<Int> =
    (originalPlms + currentPlms)
        .asSequence()
        .filter { it.id == 0xB703 }
        .map { it.param }
        .distinct()
        .sorted()
        .toList()

private data class DoorWarningTile(
    val x: Int,
    val y: Int,
    val hasError: Boolean,
)

/**
 * Shot block (type 0xC) BTS classification.
 * BTS is an index into the PLM table at $94:9EA6. Each entry selects a PLM
 * whose setup routine determines which weapons can break the block.
 *
 * Vanilla SM supports BTS 0x00-0x0B only:
 *   BTS 0x00-0x03: Any weapon breakable (beam/missile/bomb), visible, various sizes
 *   BTS 0x04-0x07: Hidden shot blocks (look solid, any-weapon-breakable when revealed)
 *   BTS 0x08-0x09: Power bomb only (reform / permanent)
 *   BTS 0x0A-0x0B: Super missile only (reform / permanent)
 *   BTS 0x0C-0x0F: Map to PLM $B62F (no-op stub) — NOT functional in vanilla SM.
 *                   Some ROM hacks patch the table to add missile-only blocks here.
 *   BTS 0x40-0x4F: Door cap PLMs (managed by door PLMs, not user-editable)
 */
internal fun mergeDoorBitflagWithMatchedOrientation(
    currentBitflag: Int,
    matchedOrientation: Int?,
    crossArea: Boolean? = null,
): Int {
    val currentLowFlags = currentBitflag and 0xFF
    val lowFlags = when (crossArea) {
        null -> currentLowFlags
        true -> currentLowFlags or 0x40
        false -> currentLowFlags and 0x40.inv()
    }
    val orientation = matchedOrientation ?: ((currentBitflag shr 8) and 0xFF)
    return ((orientation and 0xFF) shl 8) or (lowFlags and 0xFF)
}

/** Edit orthogonal DoorDef fields without losing elevator, cross-area or escape-gate bits. */
internal fun editedDoorBitflag(
    current: Int,
    travel: Int = (current ushr 8) and 3,
    closure: Int = current ushr 10,
    elevator: Boolean = current and 0x80 != 0,
): Int {
    require(current in 0..0xFFFF && travel in 0..3 && closure in 0..63)
    val flags = (current and 0x7F) or if (elevator) 0x80 else 0
    return ((closure * 4 + travel) shl 8) or flags
}

/** The legend uses the same transparent square and glyphs as crisp canvas metadata. */
@Composable
private fun TileMetaIcon(overlay: TileOverlay, sizeDp: Dp) {
    val density = LocalDensity.current.density
    val image = remember(overlay, sizeDp, density) {
        metadataLegendImage(overlay, (sizeDp.value * density).roundToInt()).toComposeImageBitmap()
    }
    ProjectActionTooltip(metadataOverlayLegend(overlay)) {
        Image(image, contentDescription = overlay.label, modifier = Modifier.size(sizeDp),
            filterQuality = FilterQuality.None)
    }
}

private data class RoomEnemyDrag(val species: Int, val positionInRoot: Offset)
private data class ScrollPlacementRequest(val start: IntOffset, val end: IntOffset)
private data class RoomObjectDrag(val placement: RoomObjectPlacement, val positionInRoot: Offset)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun MapCanvas(
    room: RoomInfo?,
    romParser: RomParser?,
    editorState: EditorState? = null,
    rooms: List<RoomInfo> = emptyList(),
    samusTracker: SamusTrackerState? = null,
    emulatorConnected: Boolean = false,
    onMoveSamusHere: ((x: Int, y: Int) -> Unit)? = null,
    onRoomSelected: ((RoomInfo) -> Unit)? = null,
    onRoomHistory: ((forward: Boolean) -> Unit)? = null,
    onWorkspaceChanged: (() -> Unit)? = null,
    onNavigateToAsm: ((Int) -> Unit)? = null,
    onNavigateToDoorArrival: ((Int, Boolean, Int?) -> Unit)? = null,
    onNavigateToDoorSource: ((Int) -> Unit)? = null,
    onNavigateToPlmPlacement: ((RomParser.PlmEntry) -> Unit)? = null,
    onNavigateToScrollCommands: ((RomParser.PlmEntry) -> Unit)? = null,
    onNavigateToSaveSpawn: ((RomParser.PlmEntry) -> Unit)? = null,
    onNavigateToEnemyPlacement: ((RomParser.EnemyEntry) -> Unit)? = null,
    onNavigateToBoss: ((BossDestination) -> Unit)? = null,
    onTilePixelsApplied: () -> Unit = {},
    roomKeyboardNavigationEnabled: Boolean = true,
    showItemNames: Boolean = true,
    showItemsInRoomToolbar: Boolean = true,
    showMetaNames: Boolean = true,
    highlightItems: Boolean = true,
    showEnemyNames: Boolean = true,
    showFlatSlopeSurfaces: Boolean = true,
    crispMetadata: Boolean = true,
    modifier: Modifier = Modifier,
    roomsSidebarState: RoomsSidebarState? = null,
    onGettingStarted: (() -> Unit)? = null,
) {
    var showGrid by remember { mutableStateOf(true) }
    var showShortChargeRuler by remember { mutableStateOf(false) }
    var shortChargeStutters by remember { mutableStateOf(0) }
    var shortChargeTaps by remember { mutableStateOf(0) }
    var tileMetaExpanded by remember { mutableStateOf(false) }
    var showMakeUniqueLayoutDialog by remember { mutableStateOf(false) }
    var showCopyLayoutDialog by remember { mutableStateOf(false) }
    var showShareLayoutDialog by remember { mutableStateOf(false) }
    var showApplySelectionDialog by remember { mutableStateOf(false) }
    var applySelectionStateIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingLayoutRevert by remember { mutableStateOf<LayoutEditScope?>(null) }
    val overlayPreferences = remember { TileOverlayPreferences() }
    val overlayToggles = overlayPreferences.toggles
    val selectedRoomId = room?.getRoomIdAsInt()
    var doorTarget by remember(editorState, romParser) { mutableStateOf<DoorCanvasTarget?>(null) }
    val arrival = doorTarget?.takeIf { it.door.destRoomPtr == selectedRoomId }
    val zoomState = remember(selectedRoomId) { RoomCanvasZoom(selectedRoomId, arrival?.zoom) }
    LaunchedEffect(selectedRoomId) {
        if (doorTarget?.door?.destRoomPtr != selectedRoomId) doorTarget = null
    }
    val hScrollState = remember(selectedRoomId) { ScrollState(0) }
    val vScrollState = remember(selectedRoomId) { ScrollState(0) }
    val romVersion = editorState?.romVersion ?: 0
    val editVersion = editorState?.editVersion ?: 0
    val roomHeader = remember(selectedRoomId, romParser, editorState, romVersion, editVersion) {
        if (selectedRoomId == null || romParser == null) null
        else romParser.readRoomHeader(selectedRoomId)?.let { header ->
            editorState?.takeIf { it.currentRoomId == selectedRoomId }?.roomHeaderForRender(header, romParser) ?: header
        }
    }
    val canEditLayer2 = remember(selectedRoomId, romParser, editorState, romVersion, editVersion) {
        editorState != null && editorState.currentRoomId == selectedRoomId && editorState.canEditEmbeddedLayer2()
    }
    val backgroundPointer = roomHeader?.bgDataPtr ?: 0
    val hasLibraryBackground = backgroundPointer != 0
    val librarySource = remember(romParser, backgroundPointer, romVersion) {
        if (hasLibraryBackground) romParser?.readEditableLibraryBackground(backgroundPointer) else null
    }
    val libraryContext = remember(editorState, selectedRoomId, librarySource, editVersion) {
        if (librarySource != null && editorState?.currentRoomId == selectedRoomId) {
            editorState?.libraryBackgroundContext(librarySource)
        } else null
    }
    val libraryBrush = remember(selectedRoomId, libraryContext?.stateId, librarySource) {
        libraryContext?.let { LibraryBackgroundBrush(it.tilemap.words.first()) }
    }
    var libraryLayer2Selected by remember(selectedRoomId, romParser, editorState?.currentStateId, backgroundPointer) {
        mutableStateOf(false)
    }
    val librarySelected = libraryLayer2Selected && hasLibraryBackground
    val editingLibraryLayer2 = librarySelected && libraryBrush?.previewRoom == false
    val viewingLibraryLayer2 = librarySelected && !editingLibraryLayer2
    val zoomLevel = zoomState.value
    AttachMacPinchZoom(LocalSwingWindow.current, zoomState, minZoom = ROOM_MIN_ZOOM, maxZoom = ROOM_MAX_ZOOM)
    val editingLayer2 = canEditLayer2 && !librarySelected && editorState?.activeRoomLayer == RoomEditLayer.LAYER2
    val layer2Selected = editingLayer2 || librarySelected
    val shownOverlays = overlayToggles.filterValues { it }.keys.let {
        if (layer2Selected) it + TileOverlay.LAYER2 else it
    }
    var outlineEnabled by remember { mutableStateOf(true) }
    val showOutline = (editingLayer2 || editingLibraryLayer2) && outlineEnabled
    val visibleOverlays = when {
        editingLibraryLayer2 -> setOf(TileOverlay.LAYER2)
        showOutline -> shownOverlays - TileOverlay.LAYER1
        else -> shownOverlays
    }
    val showLayer1 = TileOverlay.LAYER1 in visibleOverlays
    val activeOverlays = shownOverlays - TileOverlay.LAYER1
    val customItems = remember(editorState?.patchVersion, editorState?.project?.patches) {
        editorState?.enabledCustomItems().orEmpty()
    }
    val customEnemyRevision = editorState?.asmVisualSourceRevision
    val customEnemyNames = remember(editorState, customEnemyRevision) {
        editorState?.customEnemyCatalog().orEmpty().toMap()
    }
    val layoutContext = editorState?.currentLayoutEditingContext()
        ?.takeIf { context -> context.roomId == selectedRoomId }

    val mapFocusReq = remember { FocusRequester() }
    var enemyPickerOpen by remember(editorState, romParser) { mutableStateOf(false) }
    var enemyPickerHasFocus by remember { mutableStateOf(false) }
    val enemyPickerPosition = remember(editorState, romParser) { mutableStateOf<Offset?>(null) }
    var armedEnemy by remember(selectedRoomId, editorState?.currentStateId, editorState?.currentStateIndex, romParser, layer2Selected) {
        mutableStateOf<Int?>(null)
    }
    var itemPlacementForm by remember { mutableStateOf(ItemPlacementForm.VISIBLE) }
    var armedObject by remember(selectedRoomId, editorState?.currentStateId, editorState?.currentStateIndex, romParser,
        layer2Selected, showItemsInRoomToolbar) { mutableStateOf<RoomObjectPlacement?>(null) }
    var objectDrag by remember(selectedRoomId, editorState?.currentStateId, editorState?.currentStateIndex, romParser,
        layer2Selected, showItemsInRoomToolbar) { mutableStateOf<RoomObjectDrag?>(null) }
    var roomViewportCoordinates by remember(selectedRoomId, romParser) { mutableStateOf<LayoutCoordinates?>(null) }
    var enemySearch by remember(editorState, romParser) { mutableStateOf("") }
    val canPlaceInRoom = editorState != null && !layer2Selected && editorState.currentRoomId == selectedRoomId &&
        editorState.workingLevelData != null && editorState.floatingSelection == null && editorState.pendingLayoutEditScope == null
    val showEnemyPicker = enemyPickerOpen && canPlaceInRoom
    val placementPixelScale = zoomLevel * LocalDensity.current.density
    fun roomPointFromRoot(root: Offset): Offset? {
        val viewport = roomViewportCoordinates?.takeIf { it.isAttached } ?: return null
        return if (viewport.boundsInRoot().contains(root)) root - viewport.positionInRoot() else null
    }
    fun objectTile(position: Offset): IntOffset? {
        val es = editorState ?: return null
        val viewport = roomViewportCoordinates?.takeIf { it.isAttached } ?: return null
        val pixel = roomCanvasPixel(position, viewport.size, placementPixelScale, IntOffset(hScrollState.value, vScrollState.value),
            IntSize(es.workingBlocksWide * 16, es.workingBlocksTall * 16)) ?: return null
        return IntOffset(pixel.x / 16, pixel.y / 16)
    }
    fun pickObject(placement: RoomObjectPlacement) {
        val es = editorState ?: return
        es.cancelDoorStamp()
        armedEnemy = null
        armedObject = placement.takeUnless { it == armedObject }
        if (armedObject != null) es.postStatus(when (placement.action) {
            PlacementAction.SWITCH -> "Choose the switch target and artwork."
            PlacementAction.SCROLL -> "Click a tile or drag a line for a scroll trigger. Esc cancels."
            PlacementAction.PIXELS -> "Click a tile to edit its pixels. Esc cancels."
            else -> "Click a tile to place ${placement.name}. Esc cancels."
        })
        mapFocusReq.requestFocus()
    }
    fun placeRoomObject(placement: RoomObjectPlacement, position: Offset) {
        val es = editorState ?: return
        if (!canPlaceInRoom || (placement.action == PlacementAction.PLM && !showItemsInRoomToolbar)) return
        val tile = objectTile(position) ?: return
        es.cancelDoorStamp()
        placement.place(es, tile.x, tile.y)
        if (overlayToggles[TileOverlay.ITEMS] != true) overlayPreferences.toggle(TileOverlay.ITEMS)
        mapFocusReq.requestFocus()
    }
    fun closeEnemyPicker() {
        enemyPickerOpen = false
        enemyPickerHasFocus = false
        armedEnemy = null
        mapFocusReq.requestFocus()
    }
    fun toggleEnemyPicker() {
        if (showEnemyPicker) closeEnemyPicker()
        else if (canPlaceInRoom) {
            editorState?.cancelDoorStamp()
            armedObject = null
            armedEnemy = null
            enemyPickerOpen = true
        }
    }
    var showDoorWizard by remember(selectedRoomId, editorState?.currentStateId, romParser, layer2Selected) { mutableStateOf(false) }
    var doorDrop by remember(selectedRoomId, editorState?.currentStateId, romParser, layer2Selected) { mutableStateOf<DoorDrop?>(null) }
    val pendingDoor = doorDrop
    if (pendingDoor != null && editorState != null && romParser != null) {
        DoorLinkDialog(editorState, romParser, rooms, pendingDoor, onSetUpReturn = onRoomSelected?.let { navigate ->
            { stamp, destination ->
                doorTarget = DoorCanvasTarget(stamp.entry, zoomLevel, returnFrom = stamp)
                navigate(destination)
            }
        }) {
            doorDrop = null
            mapFocusReq.requestFocus()
        }
    }
    if (showDoorWizard && editorState != null && romParser != null) {
        DoorStampDialog(editorState, romParser, rooms) {
            showDoorWizard = false
            mapFocusReq.requestFocus()
        }
    }
    var tilePanelHasFocus by remember { mutableStateOf(false) }
    var pixelsHaveFocus by remember(selectedRoomId, editorState?.currentStateId, editorState?.currentStateIndex,
        editorState?.currentTilesetId, layer2Selected, romParser) { mutableStateOf(false) }
    val libraryPicker = remember(libraryBrush, editorState, mapFocusReq) {
        if (libraryBrush != null && editorState != null) {
            LibraryBackgroundPicker(libraryBrush) {
                editorState.activeTool = EditorTool.PAINT
                mapFocusReq.requestFocus()
            }
        } else null
    }
    if (editingLibraryLayer2 && roomsSidebarState != null && libraryPicker != null) {
        DisposableEffect(roomsSidebarState, libraryPicker) {
            roomsSidebarState.libraryBackgroundPicker = libraryPicker
            roomsSidebarState.select(RoomSidebarTab.TILESET)
            onDispose {
                if (roomsSidebarState.libraryBackgroundPicker === libraryPicker) {
                    roomsSidebarState.libraryBackgroundPicker = null
                }
            }
        }
    }

    fun selectRoomLayer(layer: RoomEditLayer, library: Boolean = layer == RoomEditLayer.LAYER2 && !canEditLayer2) {
        val es = editorState ?: return
        if (library && !hasLibraryBackground) return
        if (librarySelected != library || layer2Selected != (layer == RoomEditLayer.LAYER2)) {
            es.cancelDoorStamp()
            es.cancelFloatingSelection()
            libraryBrush?.cancelFloating()
            es.mapSelStart = null
            es.mapSelEnd = null
            es.hoverBlockX = -1
            es.hoverBlockY = -1
        }
        if (library) libraryBrush?.previewRoom = false
        libraryLayer2Selected = library
        es.activeRoomLayer = if (library) RoomEditLayer.LAYER1 else layer
        mapFocusReq.requestFocus()
    }

    var showSavePatternDialog by remember(selectedRoomId, editorState?.currentStateId, layer2Selected) { mutableStateOf(false) }
    if (showSavePatternDialog && editorState != null) {
        SaveSelectionPatternDialog(editorState) { showSavePatternDialog = false; mapFocusReq.requestFocus() }
    }

    fun selectRoomTool(tool: EditorTool) {
        val es = editorState ?: return
        armedObject = null
        es.cancelDoorStamp()
        if (editingLibraryLayer2 && libraryContext != null && libraryBrush != null) {
            selectLibraryTool(tool, libraryBrush, libraryContext, es)
        } else {
            val hasSelection = es.mapSelStart != null && es.mapSelEnd != null
            when {
                tool == EditorTool.PAINT && hasSelection -> es.captureMapSelection()
                else -> {
                    if (tool != EditorTool.SELECT) es.cancelFloatingSelection()
                    es.activeTool = tool
                }
            }
        }
        mapFocusReq.requestFocus()
    }

    fun transformRoomTiles(transform: RoomTileTransformShortcut) {
        val es = editorState ?: return
        if (es.doorStamp != null) return
        if (editingLibraryLayer2 && libraryContext != null && libraryBrush != null) {
            transformLibraryBrush(transform, libraryBrush, libraryContext, es)
        } else when (transform) {
            RoomTileTransformShortcut.FLIP_HORIZONTAL -> es.flipOrCaptureH()
            RoomTileTransformShortcut.FLIP_VERTICAL -> es.flipOrCaptureV()
            RoomTileTransformShortcut.ROTATE_CLOCKWISE -> es.rotateOrCapture()
        }
        mapFocusReq.requestFocus()
    }

    Card(
        modifier = modifier,
        shape = RectangleShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()
            .focusRequester(mapFocusReq)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                // The floating inspector is a child of the canvas. Its fields need F, E, minus,
                // Backspace and clipboard shortcuts before the map can act on them.
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (keyEvent.key == Key.Escape && armedObject != null) {
                    armedObject = null
                    return@onPreviewKeyEvent true
                }
                if (keyEvent.key == Key.Escape && (showEnemyPicker || armedEnemy != null)) {
                    if (armedEnemy != null) armedEnemy = null else closeEnemyPicker()
                    return@onPreviewKeyEvent true
                }
                if (tilePanelHasFocus || pixelsHaveFocus || (showEnemyPicker && enemyPickerHasFocus)) return@onPreviewKeyEvent false
                if (canPlaceInRoom && keyEvent.key == Key.N && !keyEvent.isCtrlPressed && !keyEvent.isMetaPressed &&
                    !keyEvent.isAltPressed && !keyEvent.isShiftPressed) {
                    toggleEnemyPicker()
                    return@onPreviewKeyEvent true
                }
                when (keyEvent.key) {
                    Key.Equals -> {
                        zoomState.value = (zoomLevel * EditorColors.ZOOM_FACTOR).coerceIn(ROOM_MIN_ZOOM, ROOM_MAX_ZOOM)
                        true
                    }
                    Key.Minus -> {
                        zoomState.value = (zoomLevel / EditorColors.ZOOM_FACTOR).coerceIn(ROOM_MIN_ZOOM, ROOM_MAX_ZOOM)
                        true
                    }
                    else -> {
                        val es = editorState ?: return@onPreviewKeyEvent false
                        val commandDown = keyEvent.isCtrlPressed || keyEvent.isMetaPressed
                        if (editingLibraryLayer2 && libraryBrush != null && libraryContext != null &&
                            handleLibraryBackgroundKey(keyEvent.key, commandDown, libraryBrush, libraryContext, es)
                        ) return@onPreviewKeyEvent true
                        if (librarySelected) {
                            when (keyEvent.key) {
                                Key.DirectionUp, Key.DirectionDown -> Unit
                                Key.S, Key.Z, Key.Y -> if (!commandDown) return@onPreviewKeyEvent false
                                else -> return@onPreviewKeyEvent false
                            }
                        }
                        roomTileTransformShortcut(keyEvent.key, commandDown)?.let {
                            transformRoomTiles(it)
                            return@onPreviewKeyEvent true
                        }
                        roomTileToolShortcut(keyEvent.key, commandDown)?.let {
                            selectRoomTool(it)
                            return@onPreviewKeyEvent true
                        }
                        val nudge = roomTileNudge(keyEvent.key, if (commandDown) 16 else 1)
                        if (nudge != null && !librarySelected &&
                            (es.floatingSelection != null || (es.mapSelStart != null && es.mapSelEnd != null))
                        ) {
                            es.shiftSelection(nudge.x, nudge.y)
                            return@onPreviewKeyEvent true
                        }
                        when (keyEvent.key) {
                            Key.C -> commandDown && es.copyMapSelectionToBrush()
                            Key.P -> if (commandDown && es.mapSelStart != null && es.mapSelEnd != null) {
                                showSavePatternDialog = true
                                true
                            } else false
                            Key.V -> {
                                if (commandDown) {
                                    armedObject = null
                                    es.cancelDoorStamp()
                                    val bx = es.hoverBlockX.takeIf { it >= 0 } ?: es.floatingSelection?.x ?: 0
                                    val by = es.hoverBlockY.takeIf { it >= 0 } ?: es.floatingSelection?.y ?: 0
                                    es.beginFloatingSelectionFromBrushAt(bx, by); true
                                } else false
                            }
                            Key.DirectionUp -> {
                                if (roomKeyboardNavigationEnabled && onRoomSelected != null && rooms.isNotEmpty()) {
                                    val currentIdx = rooms.indexOfFirst { it.handle == room?.handle }
                                    val newIdx = if (currentIdx > 0) currentIdx - 1 else rooms.lastIndex
                                    if (newIdx in rooms.indices) onRoomSelected(rooms[newIdx])
                                    true
                                } else false
                            }
                            Key.DirectionDown -> {
                                if (roomKeyboardNavigationEnabled && onRoomSelected != null && rooms.isNotEmpty()) {
                                    val currentIdx = rooms.indexOfFirst { it.handle == room?.handle }
                                    val newIdx = if (currentIdx < rooms.lastIndex) currentIdx + 1 else 0
                                    if (newIdx in rooms.indices) onRoomSelected(rooms[newIdx])
                                    true
                                } else false
                            }
                            Key.Z -> {
                                if (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) {
                                    if (keyEvent.isShiftPressed) es.redo() else es.undo()
                                    true
                                } else false
                            }
                            Key.Y -> {
                                if (commandDown) {
                                    es.redo(); true
                                } else false
                            }
                            Key.S -> if (commandDown) { es.saveProject(romParser); true } else false
                            Key.Delete, Key.Backspace -> when {
                                es.mapSelStart != null && es.mapSelEnd != null -> {
                                    es.eraseMapSelection()
                                    true
                                }
                                es.floatingSelection != null -> es.cancelFloatingSelection()
                                else -> false
                            }
                            Key.Enter -> {
                                if (es.floatingSelection != null) {
                                    es.commitFloatingSelection(); true
                                } else if (es.activeTool == EditorTool.SELECT && es.mapSelStart != null) {
                                    es.beginFloatingSelectionFromMapSelection(); true
                                } else false
                            }
                            Key.Escape -> {
                                if (es.cancelDoorStamp() || es.cancelFloatingSelection()) {
                                    true
                                } else if (es.activeTool == EditorTool.SELECT && es.mapSelStart != null) {
                                    es.mapSelStart = null; es.mapSelEnd = null; true
                                } else if (es.activeTool == EditorTool.PAINT) {
                                    es.activeTool = EditorTool.SELECT
                                    true
                                } else false
                            }
                            else -> false
                        }
                    }
                }
            }
        ) {
            if (room != null && romParser != null) {
                val rv = romVersion
                var isLoading by remember(room.id, romParser, rv) { mutableStateOf(true) }
                var errorMessage by remember(room.id, romParser, rv) { mutableStateOf<String?>(null) }
                // Include working dimensions in keys so resize triggers a full re-render
                val dimKey = (editorState?.workingBlocksWide ?: 0) to (editorState?.workingBlocksTall ?: 0)
                var renderData by remember(room.id, romParser, rv, dimKey) { mutableStateOf<RoomRenderData?>(null) }

                LaunchedEffect(room.id, romParser, rv, dimKey) {
                    isLoading = true
                    errorMessage = null
                    renderData = null
                    try {
                        val roomId = room.getRoomIdAsInt()
                        val romHeader = romParser.readRoomHeader(roomId)
                        if (romHeader != null) {
                            // Apply any project header changes (e.g. resize) before loading/rendering
                            // Load working level data for editing
                            editorState?.loadRoomForCanvas(roomId, romParser, romHeader)
                            val renderHeader = editorState?.roomHeaderForRender(romHeader, romParser) ?: romHeader
                            // Render using effective dimensions and resized level data
                            val es = editorState
                            renderData = if (es?.roomPropertiesPreviewAvailable() == false) {
                                errorMessage = es.roomPropertiesPreviewProblem ?: es.selectorPreviewProblem ?: "Wait for the room header/state source."
                                null
                            } else if (es?.hasManagedLayouts() == true && es.workingLevelData == null) {
                                errorMessage = es.layoutPreviewProblem ?: "Wait for the room layout source."
                                null
                            } else if (es?.workingLevelData != null) {
                                MapRenderer(romParser, es.tileGraphics).renderRoomFromLevelData(
                                    renderHeader, es.workingLevelData!!, es.workingPlms, es.workingEnemies)
                            } else {
                                MapRenderer(romParser).renderRoom(renderHeader)
                            }
                            if (renderData == null && errorMessage == null) errorMessage = "Failed to render"
                        } else {
                            errorMessage = "Room header not found"
                        }
                    } catch (e: Exception) {
                        errorMessage = "Error: ${e.message}"
                        mapCanvasLog.error(e) { "Room render/load failed: ${e.message}" }
                    } finally {
                        isLoading = false
                    }
                }

                val sourceLayoutReady = editorState != null && (editorState.hasManagedLayouts() || editorState.hasManagedRoomProperties() || editorState.hasManagedSelectors()) &&
                    editorState.workingLevelData != null && editorState.roomPropertiesPreviewAvailable()
                LaunchedEffect(room.id, romParser, isLoading, sourceLayoutReady) {
                    // A saved authored layout can arrive after its asynchronous workspace bridge.
                    // Recover the initial source-only loading/error view without loading native data.
                    if (!isLoading && sourceLayoutReady && renderData == null) {
                        val es = requireNotNull(editorState)
                        val header = romParser.readRoomHeader(room.getRoomIdAsInt())?.let { es.roomHeaderForRender(it, romParser) }
                        if (header != null) {
                            renderData = MapRenderer(romParser, es.tileGraphics).renderRoomFromLevelData(
                                header, requireNotNull(es.workingLevelData), es.workingPlms, es.workingEnemies)
                            if (renderData != null) errorMessage = null
                        }
                    }
                }

                var canvasViewport by remember { mutableStateOf(IntSize.Zero) }
                val libraryMap = libraryContext?.tilemap
                // Keep the scroll range stable and leave the full source accessible in small rooms.
                val contentSize = renderData?.let { data ->
                    IntSize(
                        maxOf(data.width, (libraryMap?.widthTiles ?: 0) * 8),
                        maxOf(data.height, (libraryMap?.heightTiles ?: 0) * 8),
                    )
                }
                renderData?.let { data ->
                    val fitZoom = defaultRoomZoomForViewport(
                        viewportWidthPx = canvasViewport.width,
                        viewportHeightPx = canvasViewport.height,
                        density = LocalDensity.current.density,
                        roomWidthPx = data.width,
                        roomHeightPx = data.height,
                    )
                    if (fitZoom != null) SideEffect { zoomState.fitZoom = fitZoom }
                }

                // ─── Compact toolbar ─────────────────────────────
                val toolbarFont = LocalEditorTheme.current.fontSize.value
                val controlHeight = toolbarFont.roomToolbarHeight
                val toolIcon = (toolbarFont.body.value + 4).dp
                val actionIcon = toolIcon + 1.dp
                RoomToolbarRow {
                    if (editorState != null) {
                        FilterChip(
                            selected = !layer2Selected,
                            onClick = { selectRoomLayer(RoomEditLayer.LAYER1) },
                            label = { Text(TileOverlay.LAYER1.label, fontSize = toolbarFont.tabLabel) },
                            modifier = Modifier.height(controlHeight)
                        )
                        if (canEditLayer2) {
                            FilterChip(
                                selected = editingLayer2,
                                enabled = renderData != null,
                                onClick = { selectRoomLayer(RoomEditLayer.LAYER2) },
                                label = { Text(TileOverlay.LAYER2.label, fontSize = toolbarFont.tabLabel) },
                                modifier = Modifier.height(controlHeight),
                            )
                        }
                        if (hasLibraryBackground) {
                            FilterChip(
                                selected = librarySelected,
                                enabled = renderData != null,
                                onClick = { selectRoomLayer(RoomEditLayer.LAYER2, library = true) },
                                label = { Text(if (libraryContext == null) "$LIBRARY_BG_LABEL · View only" else LIBRARY_BG_LABEL, fontSize = toolbarFont.tabLabel) },
                                modifier = Modifier.height(controlHeight),
                            )
                        }
                        if (editingLayer2 || editingLibraryLayer2) {
                            ProjectActionTooltip("Trace foreground walls and slopes while painting the background") {
                                FilterChip(
                                    selected = outlineEnabled,
                                    onClick = { outlineEnabled = !outlineEnabled; mapFocusReq.requestFocus() },
                                    label = { Text("L1 outline", fontSize = toolbarFont.tabLabel) },
                                    modifier = Modifier.height(controlHeight),
                                )
                            }
                        }
                        if (libraryBrush != null && libraryContext != null) {
                            FilterChip(
                                selected = librarySelected && libraryBrush.previewRoom,
                                enabled = librarySelected,
                                onClick = { libraryBrush.previewRoom = !libraryBrush.previewRoom; mapFocusReq.requestFocus() },
                                label = { Text("Room preview", fontSize = toolbarFont.tabLabel) },
                                modifier = Modifier.height(controlHeight),
                            )
                            if (libraryContext.sharingStates.size > 1) {
                                LibraryBackgroundScope(libraryContext, libraryBrush, enabled = editingLibraryLayer2)
                            }
                            if (roomsSidebarState == null && libraryPicker != null) {
                                var pickerOpen by remember(editingLibraryLayer2, libraryBrush) { mutableStateOf(false) }
                                Box {
                                    FilterChip(
                                        selected = pickerOpen,
                                        enabled = editingLibraryLayer2 && editorState.tileGraphics != null,
                                        onClick = { pickerOpen = true },
                                        label = { Text("BG tiles ▾", fontSize = toolbarFont.tabLabel) },
                                        modifier = Modifier.height(controlHeight),
                                    )
                                    val graphics = editorState.tileGraphics
                                    if (editingLibraryLayer2 && graphics != null) {
                                        DropdownMenu(pickerOpen, { pickerOpen = false; mapFocusReq.requestFocus() }) {
                                            LibraryBackgroundTilePicker(
                                                graphics, editorState.paletteVersion, libraryPicker,
                                                onPick = { pickerOpen = false; libraryPicker.onPick() },
                                                modifier = Modifier.size(224.dp, 320.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        RoomToolDivider()
                    }

                    // Zoom
                    Text("${(zoomLevel * 100).roundToInt()}%", fontSize = toolbarFont.detail,
                        modifier = Modifier.widthIn(min = (toolbarFont.detail.value * 3.2f).dp).alignByBaseline())
                    ProjectActionTooltip("Zoom in (+) or out (−)") {
                        Slider(
                            value = roomZoomSliderStep(zoomLevel),
                            onValueChange = { zoomState.value = roomZoomFromSlider(it); mapFocusReq.requestFocus() },
                            valueRange = 0f..31f,
                            steps = 30,
                            modifier = Modifier.width(112.dp).height(controlHeight).semantics {
                                contentDescription = "Room zoom"
                                // Expose the zoom itself to accessibility clients, independent of slider spacing.
                                progressBarRangeInfo = ProgressBarRangeInfo(zoomLevel, ROOM_MIN_ZOOM..ROOM_MAX_ZOOM)
                                setProgress { value ->
                                    zoomState.value = value
                                    mapFocusReq.requestFocus()
                                    true
                                }
                            }
                        )
                    }

                    // Grid toggle
                    ProjectActionTooltip("Toggle the tile grid") {
                        FilterChip(
                            selected = showGrid,
                            onClick = { showGrid = !showGrid; mapFocusReq.requestFocus() },
                            label = { Text("Grid", fontSize = toolbarFont.detail) },
                            modifier = Modifier.height(controlHeight)
                        )
                    }
                    // Short Charge Ruler toggle
                    ProjectActionTooltip("Measure short charge distance") {
                        FilterChip(
                            selected = showShortChargeRuler,
                            onClick = { showShortChargeRuler = !showShortChargeRuler; mapFocusReq.requestFocus() },
                            label = { Text("Ruler", fontSize = toolbarFont.detail) },
                            modifier = Modifier.height(controlHeight)
                        )
                    }
                    if (showShortChargeRuler) {
                        StutterSelector(
                            selectedStutters = shortChargeStutters,
                            onStuttersChanged = { shortChargeStutters = it; mapFocusReq.requestFocus() }
                        )
                        TapSelector(
                            selectedTaps = shortChargeTaps,
                            onTapsChanged = { shortChargeTaps = it; mapFocusReq.requestFocus() }
                        )
                    }

                    RoomToolDivider()

                    // Tile Meta multi-select dropdown (trigger: icon like map + label, same color as map square)
                    val firstOverlay = visibleOverlays.firstOrNull()
                    val overlayCount = visibleOverlays.size
                    val triggerBg = firstOverlay?.let { Color(it.color.toInt()) } ?: MaterialTheme.colorScheme.surfaceVariant
                    val triggerFg = if (overlayCount > 0) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    Box {
                        Surface(
                            modifier = Modifier
                                .height(controlHeight)
                                .widthIn(min = 136.dp)
                                .clickable { tileMetaExpanded = true },
                            shape = MaterialTheme.shapes.small,
                            color = triggerBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (firstOverlay != null) {
                                    TileMetaIcon(overlay = firstOverlay, sizeDp = actionIcon)
                                }
                                Text(
                                    text = if (overlayCount > 0) "Tile Meta ($overlayCount)" else "Tile Meta",
                                    fontSize = toolbarFont.body,
                                    color = triggerFg
                                )
                                Text(
                                    text = "▼",
                                    fontSize = toolbarFont.statusBar,
                                    color = triggerFg.copy(alpha = 0.8f)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = tileMetaExpanded,
                            onDismissRequest = { tileMetaExpanded = false; mapFocusReq.requestFocus() }
                        ) {
                            TileOverlay.values().forEach { overlay ->
                                val isOn = overlay in visibleOverlays
                                DropdownMenuItem(
                                    enabled = !editingLibraryLayer2 || overlay == TileOverlay.LAYER2,
                                    modifier = Modifier.heightIn(min = if (overlay == TileOverlay.LAYER3) 42.dp else controlHeight),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Checkbox(
                                                checked = isOn,
                                                onCheckedChange = null,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            TileMetaIcon(overlay = overlay, sizeDp = actionIcon)
                                            if (overlay == TileOverlay.LAYER3) {
                                                Column {
                                                    Text(overlay.label, fontSize = toolbarFont.body)
                                                    Text(
                                                        "Liquid, fog, and rain",
                                                        fontSize = toolbarFont.statusBar,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            } else {
                                                Text(overlay.label, fontSize = toolbarFont.body)
                                            }
                                        }
                                    },
                                    onClick = {
                                        if (overlay == TileOverlay.LAYER1 && showOutline) {
                                            outlineEnabled = false
                                            if (overlayToggles[overlay] != true) overlayPreferences.toggle(overlay)
                                        } else if (overlay == TileOverlay.LAYER2 && layer2Selected) {
                                            selectRoomLayer(RoomEditLayer.LAYER1)
                                            if (overlayToggles[overlay] == true) overlayPreferences.toggle(overlay)
                                        } else {
                                            overlayPreferences.toggle(overlay)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    if (layoutContext != null) {
                        RoomToolDivider()
                        RoomStateToolbarMenu(layoutContext, editorState, romParser, editorState.activeRoomAreaForEditing(),
                            onDismiss = { mapFocusReq.requestFocus() },
                        ) { closeMenu ->
                            val enabled = !librarySelected && (layoutContext.allStateIds.size > 1 || layoutContext.hasResourceEdits)
                            if (layoutContext.isShared) {
                                DropdownMenuItem(
                                    text = { Text("Make layout unique to this state…", fontSize = toolbarFont.detail) },
                                    enabled = enabled,
                                    onClick = { closeMenu(); showMakeUniqueLayoutDialog = true },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Copy layout from state…", fontSize = toolbarFont.detail) },
                                enabled = enabled && layoutContext.allStateIds.size > 1,
                                onClick = { closeMenu(); showCopyLayoutDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Use another state’s layout…", fontSize = toolbarFont.detail) },
                                enabled = enabled && layoutContext.allStateIds.size > 1,
                                onClick = { closeMenu(); showShareLayoutDialog = true },
                            )
                            if (layoutContext.hasResourceEdits) {
                                DropdownMenuItem(
                                    text = {
                                        Text(if (layoutContext.isShared) "Revert shared layout edits…" else "Revert unique layout edits…",
                                            fontSize = toolbarFont.detail)
                                    },
                                    enabled = enabled,
                                    onClick = {
                                        closeMenu()
                                        pendingLayoutRevert = if (layoutContext.isShared) LayoutEditScope.ALL_SHARING_STATES
                                            else LayoutEditScope.THIS_STATE
                                    },
                                )
                            }
                        }
                    }

                    // ─── Editor tools ─────────────────────────────
                    if (editorState != null) {
                        RoomToolDivider()

                        // Tool selection with icons
                        TooltipToolChip("Select tiles (Q or S)",
                            selected = editorState.activeTool == EditorTool.SELECT,
                            enabled = !viewingLibraryLayer2,
                            onClick = { selectRoomTool(EditorTool.SELECT) },
                            label = { Icon(Icons.Default.SelectAll, contentDescription = "Select (Q)", modifier = Modifier.size(toolIcon)) },
                            modifier = Modifier.height(controlHeight)
                        )
                        TooltipToolChip("Paint repeatedly (P or $commandKeyLabel+C on a selection) · Esc to select",
                            selected = editorState.activeTool == EditorTool.PAINT,
                            enabled = !viewingLibraryLayer2,
                            onClick = { selectRoomTool(EditorTool.PAINT) },
                            label = { Icon(Icons.Default.Brush, contentDescription = "Paint (P)", modifier = Modifier.size(toolIcon)) },
                            modifier = Modifier.height(controlHeight)
                        )
                        TooltipToolChip("Fill connected tiles (F or G)",
                            selected = editorState.activeTool == EditorTool.FILL,
                            enabled = !viewingLibraryLayer2,
                            onClick = { selectRoomTool(EditorTool.FILL) },
                            label = { Icon(Icons.Default.FormatColorFill, contentDescription = "Fill (F)", modifier = Modifier.size(toolIcon)) },
                            modifier = Modifier.height(controlHeight)
                        )
                        TooltipToolChip(if (editingLibraryLayer2) "Restore tile (E)" else "Erase tiles (E)",
                            selected = editorState.activeTool == EditorTool.ERASE,
                            enabled = !viewingLibraryLayer2,
                            onClick = { selectRoomTool(EditorTool.ERASE) },
                            label = {
                                Icon(Icons.Outlined.Delete, contentDescription = if (editingLibraryLayer2) "Restore tile (E)" else "Erase (E)",
                                    modifier = Modifier.size(toolIcon))
                            },
                            modifier = Modifier.height(controlHeight)
                        )
                        TooltipToolChip("Sample tile (I)",
                            selected = editorState.activeTool == EditorTool.SAMPLE,
                            enabled = !viewingLibraryLayer2,
                            onClick = { selectRoomTool(EditorTool.SAMPLE) },
                            label = { Icon(Icons.Default.Colorize, contentDescription = "Sample (I)", modifier = Modifier.size(toolIcon)) },
                            modifier = Modifier.height(controlHeight)
                        )

                        RoomToolDivider()

                        // Undo / Redo with icons
                        @Suppress("UNUSED_VARIABLE") val uv = editorState.undoVersion
                        TooltipIconButton("Undo ($commandKeyLabel+Z)",
                            onClick = { editorState.undo(); mapFocusReq.requestFocus() },
                            enabled = editorState.undoStack.isNotEmpty(),
                            modifier = Modifier.size(controlHeight)
                        ) {
                            Icon(Icons.Default.Undo, contentDescription = "Undo",
                                modifier = Modifier.size(actionIcon),
                                tint = if (editorState.undoStack.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                                       else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                        }
                        TooltipIconButton("Redo ($commandKeyLabel+Y or $commandKeyLabel+Shift+Z)",
                            onClick = { editorState.redo(); mapFocusReq.requestFocus() },
                            enabled = editorState.redoStack.isNotEmpty(),
                            modifier = Modifier.size(controlHeight)
                        ) {
                            Icon(Icons.Default.Redo, contentDescription = "Redo",
                                modifier = Modifier.size(actionIcon),
                                tint = if (editorState.redoStack.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                                       else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                        }


                        RoomToolDivider()

                        // Flip / Rotate buttons
                        val canTransformBrushOrSelection = editingLibraryLayer2 || (!librarySelected && editorState.doorStamp == null &&
                            (editorState.brush != null || (editorState.mapSelStart != null && editorState.mapSelEnd != null)))
                        TooltipIconButton("Flip horizontally (X or H)",
                            onClick = { transformRoomTiles(RoomTileTransformShortcut.FLIP_HORIZONTAL) },
                            enabled = canTransformBrushOrSelection,
                            modifier = Modifier.size(controlHeight)
                        ) {
                            Icon(Icons.Default.Flip, contentDescription = "Horizontal flip (X)",
                                modifier = Modifier.size(actionIcon),
                                tint = if (if (editingLibraryLayer2) libraryBrush?.word?.and(0x4000) == 0x4000 else editorState.brush?.hFlip == true)
                                    MaterialTheme.colorScheme.primary
                                       else if (canTransformBrushOrSelection) MaterialTheme.colorScheme.onSurface
                                       else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                        }
                        TooltipIconButton("Flip vertically (Y or V)",
                            onClick = { transformRoomTiles(RoomTileTransformShortcut.FLIP_VERTICAL) },
                            enabled = canTransformBrushOrSelection,
                            modifier = Modifier.size(controlHeight)
                        ) {
                            Icon(Icons.Default.Flip, contentDescription = "Vertical flip (Y)",
                                modifier = Modifier.size(actionIcon).graphicsLayer(rotationZ = 90f),
                                tint = if (if (editingLibraryLayer2) libraryBrush?.word?.and(0x8000) == 0x8000 else editorState.brush?.vFlip == true)
                                    MaterialTheme.colorScheme.primary
                                       else if (canTransformBrushOrSelection) MaterialTheme.colorScheme.onSurface
                                       else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                        }
                        TooltipIconButton("Rotate clockwise (R)",
                            onClick = { transformRoomTiles(RoomTileTransformShortcut.ROTATE_CLOCKWISE) },
                            enabled = canTransformBrushOrSelection,
                            modifier = Modifier.size(controlHeight)
                        ) {
                            Icon(Icons.Default.RotateRight, contentDescription = "Rotate clockwise (R)",
                                modifier = Modifier.size(actionIcon),
                                tint = if (canTransformBrushOrSelection) MaterialTheme.colorScheme.onSurface
                                       else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                        }

                        // ─── Save Picture ────────────────────────────────
                        if (renderData != null) {
                            RoomToolDivider()
                            val coroutineScopeForSave = rememberCoroutineScope()
                            var exportMenuExpanded by remember { mutableStateOf(false) }
                            Box {
                                TooltipIconButton("Export room",
                                    onClick = { exportMenuExpanded = true },
                                    modifier = Modifier.size(controlHeight)
                                ) {
                                    Icon(
                                        Icons.Default.SaveAlt,
                                        contentDescription = "Export room",
                                        modifier = Modifier.size(actionIcon),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DropdownMenu(
                                    expanded = exportMenuExpanded,
                                    onDismissRequest = { exportMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Export as PNG", fontSize = toolbarFont.body) },
                                        onClick = {
                                            exportMenuExpanded = false
                                            coroutineScopeForSave.launch {
                                                val roomName = room.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
                                                val chooser = javax.swing.JFileChooser().apply {
                                                    dialogTitle = "Save Map as PNG"
                                                    selectedFile = java.io.File("$roomName.png")
                                                    fileFilter = javax.swing.filechooser.FileNameExtensionFilter("PNG Image", "png")
                                                }
                                                if (chooser.showSaveDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                                                    var file = chooser.selectedFile
                                                    if (!file.name.endsWith(".png", ignoreCase = true)) file = java.io.File(file.path + ".png")
                                                    val rd = renderData!!
                                                    val roomId = room.getRoomIdAsInt()
                                                    val rh = roomHeader
                                                    val rWidthScreens = rh?.width ?: 0
                                                    val rHeightScreens = rh?.height ?: 0
                                                    val renderer = MapRenderer(romParser, editorState.tileGraphics)
                                                    val levelData = editorState.workingLevelData
                                                    val edited = if (levelData != null && rh != null) {
                                                        renderer.renderRoomFromLevelData(rh, levelData, editorState.workingPlms, editorState.workingEnemies)
                                                    } else null
                                                    val background = if (rh != null && TileOverlay.LAYER2 in activeOverlays) {
                                                        renderer.renderLayer2(rh, levelData, embeddedOnly = editingLayer2,
                                                            libraryTilemap = libraryContext?.tilemap)
                                                    } else null
                                                    val img = buildCompositeImage(
                                                        edited ?: rd, activeOverlays, showGrid, editorState.workingScrolls, rWidthScreens, rHeightScreens,
                                                        layer2Pixels = background, customItems = customItems, customEnemyNames = customEnemyNames,
                                                        showItemNames = showItemNames, showMetaNames = showMetaNames, highlightItems = highlightItems,
                                                        showEnemyNames = showEnemyNames, showFlatSlopeSurfaces = showFlatSlopeSurfaces,
                                                        roomId = roomId, showLayer1 = TileOverlay.LAYER1 in shownOverlays,
                                                    )
                                                    ImageIO.write(img, "PNG", file)
                                                }
                                            }
                                            mapFocusReq.requestFocus()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export as JSON", fontSize = toolbarFont.body) },
                                        onClick = {
                                            exportMenuExpanded = false
                                            if (editorState != null && romParser != null && room != null) {
                                                try {
                                                    val rid = room.getRoomIdAsInt()
                                                    val json = editorState.exportRoomToJson(rid, romParser)
                                                    val roomHex = rid.toString(16).uppercase().padStart(4, '0')
                                                    val defaultName = "${room.name.replace(" ", "_")}_$roomHex.json"
                                                    val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Export Room JSON", java.awt.FileDialog.SAVE)
                                                    dialog.file = defaultName
                                                    dialog.isVisible = true
                                                    val dir = dialog.directory; val file = dialog.file
                                                    if (dir != null && file != null) {
                                                        java.io.File(dir, file).writeText(json)
                                                        mapCanvasLogLine("Exported room to: $dir$file")
                                                    }
                                                } catch (ex: Exception) {
                                                    mapCanvasLogLine("Room export failed: ${ex.message}")
                                                    editorState.postStatus("Room export failed: ${ex.message}")
                                                }
                                            }
                                            mapFocusReq.requestFocus()
                                        }
                                    )
                                }
                            }
                        }

                        RoomToolDivider()
                        key(selectedRoomId, editorState.currentStateId, editorState.currentStateIndex, romParser, layer2Selected, showItemsInRoomToolbar) {
                            RoomObjectTools(editorState, armedObject, canPlaceInRoom,
                                multipleStates = (layoutContext?.allStateIds?.size ?: 0) > 1) { pickObject(it) }
                        }
                        RoomToolDivider()
                        TooltipToolChip("Place enemies (N)", selected = showEnemyPicker || armedEnemy != null,
                            enabled = canPlaceInRoom, onClick = ::toggleEnemyPicker,
                            label = {
                                val icon = remember { EnemyPlacementRow(0, newEnemyPlacement(0xDC3F, 0, 0, 256)) }
                                Box(Modifier.size(toolIcon).wrapContentSize(unbounded = true)) {
                                    EnemyPlacementThumbnail(icon, "Geemer", thumbnailSize = controlHeight - 6.dp)
                                }
                            },
                            modifier = Modifier.height(controlHeight).testTag("room-place-enemy")
                                .semantics { contentDescription = "Place enemies (N)" },
                        )
                        Box {
                            val enabled = !layer2Selected && editorState.currentRoomId == selectedRoomId &&
                                editorState.workingLevelData != null && editorState.floatingSelection == null
                            var menuOpen by remember(selectedRoomId, editorState.currentStateId, romParser, enabled) {
                                mutableStateOf(false)
                            }
                            TooltipToolChip("Choose a door, place it on the map, then link it",
                                selected = menuOpen || editorState.doorStamp != null,
                                enabled = enabled,
                                onClick = { armedObject = null; armedEnemy = null; menuOpen = true },
                                label = {
                                    val brush = remember {
                                        DoorEdge.LEFT.brush(null, RomParser.DOOR_CAP_PLMS.single { it.color == "Blue" && it.direction == "Right" })
                                    }
                                    val roomGraphics = editorState.tileGraphics
                                    val graphics = remember(roomGraphics, romParser, editorState.paletteVersion, editorState.asmVisualSourceRevision) {
                                        roomGraphics?.takeIf { it.supportsDoorFrame() } ?: toolbarTileset(editorState, romParser, 0)
                                    }
                                    val image = rememberDoorImage(editorState, romParser, brush, graphics)
                                    Box(Modifier.size(toolIcon).wrapContentSize(unbounded = true)) {
                                        RoomToolbarArtwork(image, "Door", controlHeight - 6.dp)
                                    }
                                },
                                modifier = Modifier.height(controlHeight).semantics { contentDescription = "Place door" },
                            )
                            val dismiss = { menuOpen = false; mapFocusReq.requestFocus() }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = dismiss) {
                                DoorStampPicker(editorState, romParser, onPick = dismiss, onConfigure = {
                                    menuOpen = false
                                    showDoorWizard = true
                                }, onCapOnly = {
                                    menuOpen = false
                                    pickObject(it)
                                })
                            }
                        }
                        key(selectedRoomId, editorState.currentStateId, editorState.currentStateIndex, romParser, layer2Selected, showItemsInRoomToolbar) {
                            if (showItemsInRoomToolbar) RoomItemToolbar(editorState, romParser, itemPlacementForm, armedObject, enabled = canPlaceInRoom,
                                onCycleForm = {
                                    if (armedObject?.action == PlacementAction.PLM && armedObject?.station == null) armedObject = null
                                    itemPlacementForm = itemPlacementForm.next()
                                },
                                onPick = ::pickObject,
                                drag = RoomPlacementDrag(
                                    move = { placement, root ->
                                        editorState.cancelDoorStamp()
                                        armedObject = null
                                        armedEnemy = null
                                        objectDrag = RoomObjectDrag(placement, root)
                                    },
                                    drop = { placement, root ->
                                        objectDrag = null
                                        roomPointFromRoot(root)?.let { placeRoomObject(placement, it) }
                                    },
                                    cancel = { objectDrag = null },
                                ),
                            )
                        }
                    }

                }

                val stamp = editorState?.doorStamp
                val placement = if (editorState != null && stamp != null)
                    stamp.placement(editorState, pendingDoor?.x ?: editorState.hoverBlockX, pendingDoor?.y ?: editorState.hoverBlockY) else null
                val conflict = placement?.conflict(editorState?.workingPlms.orEmpty())
                if (stamp != null) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        val hint = if (stamp is DoorFrame) stamp.label else "Click to place · ${stamp.label}"
                        Text(conflict ?: hint, Modifier.weight(1f), maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontSize = toolbarFont.body,
                            color = if (conflict == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        TextButton(onClick = { showDoorWizard = true }) { Text("Configure") }
                        ProjectActionTooltip("Cancel door placement (Esc)") {
                            TextButton(onClick = { editorState.cancelDoorStamp(); mapFocusReq.requestFocus() }) { Text("Cancel") }
                        }
                    }
                }

                // ─── Map Display ─────────────────────────────────────
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EditorColors.romBackground),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Loading...", color = Color.White)
                            }
                        }
                        errorMessage != null -> {
                            Text(errorMessage!!, color = MaterialTheme.colorScheme.error)
                        }
                        renderData != null && contentSize != null -> {
                            val data = renderData!!
                            val currentRoomId = room.getRoomIdAsInt()
                            val samusSourceVersion = editorState?.samusSourceVersion ?: 0
                            val activeCommunitySource = remember(editorState, samusSourceVersion) {
                                editorState?.project?.customGfx?.samusCommunitySource
                            }
                            var communitySamusRenderer by remember(
                                activeCommunitySource?.sha256,
                                samusSourceVersion,
                            ) {
                                mutableStateOf<CommunitySamusTrackerRenderer?>(null)
                            }
                            val samusTrackerActive = samusTracker != null
                            LaunchedEffect(
                                activeCommunitySource?.sha256,
                                samusSourceVersion,
                                samusTrackerActive,
                            ) {
                                communitySamusRenderer = activeCommunitySource?.takeIf { samusTrackerActive }?.let { source ->
                                    withContext(Dispatchers.IO) {
                                        loadCommunitySamusTrackerRenderer(source)
                                    }
                                }
                            }
                            // Native pixel/palette edits are also project-owned Samus art. Keep
                            // them as the normal renderer and as fallback for unmapped poses.
                            val samusPreviewParser = remember(
                                romParser,
                                editorState,
                                editorState?.spriteVersion,
                                editorState?.paletteVersion,
                                editorState?.asmVisualSourceRevision,
                                samusTrackerActive,
                            ) {
                                editorState?.takeIf { samusTrackerActive }?.let {
                                    runCatching { it.nativeSprites.previewParser(romParser) }.getOrDefault(romParser)
                                } ?: romParser
                            }
                            val samusSpriteDecoder = remember(samusPreviewParser) {
                                SamusSpriteDecoder(samusPreviewParser)
                            }
                            val samusTrackerFrame = remember(
                                communitySamusRenderer,
                                samusSpriteDecoder,
                                samusTracker?.poseId,
                                samusTracker?.animationFrame,
                                samusTracker?.equippedItems,
                            ) {
                                samusTracker?.let { tracker ->
                                    communitySamusRenderer?.render(tracker)
                                        ?: renderSamusTrackerFrame(samusSpriteDecoder, tracker)
                                }
                            }
                            // Use effective dimensions from EditorState (updates immediately on resize)
                            val effectiveBlocksWide = editorState?.workingBlocksWide ?: data.blocksWide
                            val effectiveBlocksTall = editorState?.workingBlocksTall ?: data.blocksTall
                            val doorDiagnostics = remember(currentRoomId, editVersion, rooms, romParser) {
                                val es = editorState
                                if (es == null) emptyMap()
                                else doorDiagnosticsForRoom(currentRoomId, romParser, es, rooms)
                            }
                            val doorWarningTiles = remember(
                                currentRoomId,
                                editVersion,
                                effectiveBlocksWide,
                                effectiveBlocksTall,
                                doorDiagnostics,
                            ) {
                                val es = editorState ?: return@remember emptyList()
                                val doorSlots = es.effectiveDoorsForRoom(currentRoomId, romParser)
                                buildList {
                                    for (y in 0 until effectiveBlocksTall) {
                                        for (x in 0 until effectiveBlocksWide) {
                                            if (((es.readBlockWord(x, y) shr 12) and 0x0F) != 0x09) continue
                                            when (doorTileWarningSeverity(es.readBts(x, y), doorSlots, doorDiagnostics)) {
                                                DoorConnectionSeverity.ERROR -> add(DoorWarningTile(x, y, hasError = true))
                                                DoorConnectionSeverity.WARNING -> add(DoorWarningTile(x, y, hasError = false))
                                                null -> Unit
                                            }
                                        }
                                    }
                                }
                            }
                            val scrollVer = editorState?.scrollVersion ?: 0
                            val scrollDataForOverlay = remember(scrollVer, roomHeader) {
                                val ws = editorState?.workingScrolls
                                if (ws != null && (ws.isNotEmpty() || editorState?.hasManagedInitialScrolls() == true)) ws.copyOf()
                                else roomHeader?.let { rh -> romParser.parseScrollData(rh.roomScrollsPtr, rh.width, rh.height) }
                            }
                            val rWidthScreens = roomHeader?.width ?: 0
                            val rHeightScreens = roomHeader?.height ?: 0
                            val activeRoomArea = editorState?.activeRoomAreaForEditing() ?: roomHeader?.area ?: 0
                            val saveSpawnMarkers = remember(roomHeader, editVersion, activeRoomArea) {
                                val es = editorState
                                val rh = roomHeader
                                if (es == null || rh == null) emptyList()
                                else es.workingPlms
                                    .filter { it.id == 0xB76F }
                                    .mapNotNull { plm ->
                                        val saveIndex = plm.param and 0xFF
                                        val spawn = es.effectiveSaveStationSpawn(activeRoomArea, saveIndex, romParser) ?: return@mapNotNull null
                                        SaveSpawnMarker(
                                            x = spawn.scrollX + spawn.samusXSigned + 112,
                                            y = spawn.scrollY + spawn.samusYSigned + 24,
                                            label = "S$saveIndex",
                                            source = spawn.source,
                                        )
                                    }
                            }

                            val defaultFx = remember(roomHeader, editVersion) {
                                if (roomHeader == null) null
                                else (editorState?.effectiveFxEntries(roomHeader.roomId, romParser)
                                    ?: romParser.parseFxEntries(roomHeader.fxPtr))
                                    .lastOrNull { it.isDefault }
                            }

                            // Layer 3 FX overlay data + fxType for animation
                            val layer3Info = remember(defaultFx, activeOverlays.contains(TileOverlay.LAYER3)) {
                                if (!activeOverlays.contains(TileOverlay.LAYER3)) null
                                else {
                                    val fxType = defaultFx?.fxType ?: 0
                                    if (!shouldRenderLayer3Fx(
                                            fxType,
                                            defaultFx?.liquidSurfaceStart ?: 0xFFFF,
                                        )) null
                                    else romParser.renderLayer3Image(fxType, layer3Palette(fxType))
                                        ?.let { pixels -> Triple(pixels, fxType, defaultFx) }
                                }
                            }
                            // Layer 2 BG overlay data
                            val showRoomBackground = TileOverlay.LAYER2 in activeOverlays
                            val roomBackground = remember(roomHeader, showRoomBackground, editingLayer2, editVersion) {
                                lazy {
                                    if (!showRoomBackground || roomHeader == null) null
                                    else {
                                        val renderer = MapRenderer(romParser, editorState?.tileGraphics)
                                        renderer.renderLayer2(roomHeader, editorState?.workingLevelData, embeddedOnly = editingLayer2,
                                            libraryTilemap = libraryContext?.tilemap)
                                    }
                                }
                            }
                            val layer2Data = if (editingLibraryLayer2) null else roomBackground.value

                            val liquidBg2ShimmerMode = if (layer2Data == null) null else nativeLiquidBg2ShimmerMode(
                                defaultFx?.fxType ?: 0,
                                defaultFx?.fxBitC ?: 0,
                            )
                            var liquidBg2ShimmerPhase by remember(currentRoomId, liquidBg2ShimmerMode) {
                                mutableStateOf(0)
                            }
                            LaunchedEffect(currentRoomId, liquidBg2ShimmerMode) {
                                liquidBg2ShimmerPhase = 0
                                val mode = liquidBg2ShimmerMode ?: return@LaunchedEffect
                                val phaseDelayMillis = (mode.framesPerPhase * 1_000L + 30L) / 60L
                                while (true) {
                                    kotlinx.coroutines.delay(phaseDelayMillis)
                                    liquidBg2ShimmerPhase = Math.floorMod(
                                        liquidBg2ShimmerPhase - 1,
                                        mode.phaseCount,
                                    )
                                }
                            }
                            val displayedLayer2Data = remember(
                                layer2Data,
                                data.width,
                                data.height,
                                liquidBg2ShimmerMode,
                                liquidBg2ShimmerPhase,
                            ) {
                                val mode = liquidBg2ShimmerMode
                                if (mode != null && layer2Data != null && layer2Data.size == data.width * data.height) {
                                    warpNativeLiquidBg2(
                                        layer2Data,
                                        data.width,
                                        data.height,
                                        mode,
                                        liquidBg2ShimmerPhase,
                                    )
                                } else layer2Data
                            }

                            val effectiveRenderData = remember(data, editVersion, roomHeader) {
                                lazy {
                                    val es = editorState
                                    val levelData = es?.workingLevelData
                                    if (levelData != null && roomHeader != null) {
                                        MapRenderer(romParser, es.tileGraphics).renderRoomFromLevelData(
                                            roomHeader, levelData, es.workingPlms, es.workingEnemies,
                                        ) ?: data
                                    } else data
                                }
                            }

                            val canvasViewW = canvasViewport.width
                            val canvasViewH = canvasViewport.height
                            var isPainting by remember(currentRoomId, layer2Selected, librarySelected) { mutableStateOf(false) }
                            var toolHint by remember(currentRoomId) { mutableStateOf<RoomToolHint?>(null) }

                            // Right-click properties popup state
                            var propsBlockX by remember { mutableStateOf(-1) }
                            var propsBlockY by remember { mutableStateOf(-1) }
                            var propsSelectionEndX by remember { mutableStateOf(-1) }
                            var propsSelectionEndY by remember { mutableStateOf(-1) }
                            var propsSelectionTileCount by remember { mutableStateOf(1) }
                            var propsExpanded by remember(layer2Selected, librarySelected) { mutableStateOf(false) }
                            var pixelDraft by remember(currentRoomId, editorState?.currentStateId, editorState?.currentStateIndex,
                                editorState?.currentTilesetId, layer2Selected, romParser) { mutableStateOf<RoomTilePixelDraft?>(null) }
                            fun closePixels() {
                                pixelDraft = null
                                pixelsHaveFocus = false
                                mapFocusReq.requestFocus()
                            }
                            var propsBlockType by remember { mutableStateOf<Int?>(null) }
                            var propsBts by remember { mutableStateOf(0) }
                            var propsBtsMixed by remember { mutableStateOf(false) }
                            var propsMetatile by remember { mutableStateOf(0) }
                            var placementGuide by remember(currentRoomId) { mutableStateOf<EnemyPlacementGuide?>(null) }
                            var inspectedEnemy by remember(currentRoomId, editorState?.currentStateId, editorState?.currentStateIndex, layer2Selected) {
                                mutableStateOf<EnemyPlacementRow?>(null)
                            }
                            var inspectEnemyOnLeft by remember(currentRoomId) { mutableStateOf(false) }
                            var enemyDrag by remember(currentRoomId, showEnemyPicker) { mutableStateOf<RoomEnemyDrag?>(null) }
                            var placementPointer by remember(currentRoomId, armedEnemy, armedObject) { mutableStateOf<Offset?>(null) }
                            var scrollStart by remember(armedObject, currentRoomId) { mutableStateOf<IntOffset?>(null) }
                            var scrollDialog by remember(currentRoomId, editorState?.currentStateId, editorState?.currentStateIndex,
                                romParser, layer2Selected) { mutableStateOf<ScrollPlacementRequest?>(null) }
                            val switchTool = armedObject?.takeIf { it.action == PlacementAction.SWITCH }
                            var configuringGuide by remember(switchTool) { mutableStateOf<ShotSwitchGuide?>(null) }
                            val placementSwitchGuide = switchTool?.configuredSwitch?.guideAt(placementPointer?.let(::objectTile))
                                ?: configuringGuide
                            var switchGuide by remember { mutableStateOf<ShotSwitchGuide?>(null) }
                            var propsPanelOnLeft by remember { mutableStateOf(false) }
                            var propsPanelDragOffset by remember {
                                mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
                            }
                            var propsPanelSize by remember {
                                mutableStateOf(androidx.compose.ui.unit.IntSize.Zero)
                            }

                            // Right-click context menu state
                            var contextMenuExpanded by remember(layer2Selected, librarySelected) { mutableStateOf(false) }
                            var contextMenuOffset by remember { mutableStateOf(DpOffset.Zero) }
                            val density = LocalDensity.current.density

                            val displayScale = roomLayoutScale(contentSize, zoomLevel * density)
                            val layoutZoom = zoomLevel / displayScale
                            val roomPixelScale = zoomLevel * density
                            val enemyRoomSize = IntSize(effectiveBlocksWide * 16, effectiveBlocksTall * 16)
                            fun enemyPixel(position: Offset): IntOffset? = roomCanvasPixel(
                                position, canvasViewport, roomPixelScale, IntOffset(hScrollState.value, vScrollState.value), enemyRoomSize,
                            )
                            fun pointerToBlock(posX: Float, posY: Float): Pair<Int, Int> {
                                // Pointer & scroll are in physical pixels; layout uses dp.
                                // Tile display size in pointer units = 16 * zoom * density.
                                val tilePx = 16f * zoomLevel * density
                                return Pair(
                                    ((posX + hScrollState.value) / tilePx).toInt(),
                                    ((posY + vScrollState.value) / tilePx).toInt()
                                )
                            }

                            fun canOpenProperties(): Boolean {
                                if (pixelDraft?.preview != null) {
                                    editorState?.postStatus("Apply your pixel edits or close the pixel window first.")
                                    return false
                                }
                                if (pixelDraft != null) closePixels()
                                return true
                            }

                            fun openPixels(x: Int, y: Int, left: Boolean, shotSwitch: RomParser.PlmEntry? = null, pressed: Boolean = false) {
                                val es = editorState ?: return
                                val draft = RoomTilePixelDraft.open(es, romParser, x, y, left, shotSwitch, pressed)
                                if (draft == null) es.postStatus("This tile has no editable graphics in the room’s tileset.")
                                else {
                                    tilePanelHasFocus = false
                                    propsExpanded = false
                                    pixelDraft = draft
                                }
                            }

                            fun placeCanvasEnemy(species: Int, position: Offset): Boolean {
                                val es = editorState ?: return false
                                if (!canPlaceInRoom || es.currentRoomId != currentRoomId || isPainting) return false
                                val pixel = enemyPixel(position) ?: return false
                                if (!canOpenProperties()) return false
                                val count = es.workingEnemies.size
                                es.addEnemy(species, pixel.x, pixel.y)
                                if (es.workingEnemies.size <= count) return false
                                propsExpanded = false
                                inspectedEnemy = null
                                if (overlayToggles[TileOverlay.ENEMIES] != true) overlayPreferences.toggle(TileOverlay.ENEMIES)
                                return true
                            }

                            fun showTileProperties() {
                                inspectedEnemy = null
                                // Anchor opposite the first selection. Retain the user's position
                                // (including a manual drag) until the panel is dismissed.
                                if (propsExpanded) return
                                val center = (propsBlockX + propsSelectionEndX + 1) * 8f * zoomLevel * density
                                propsPanelOnLeft = center - hScrollState.value >= canvasViewW / 2f
                                propsPanelDragOffset = Offset.Zero
                                propsExpanded = true
                            }

                            fun openTileProperties(bx: Int, by: Int) {
                                val es = editorState ?: return
                                if (!canOpenProperties()) return
                                val word = es.readBlockWord(bx, by)
                                propsBlockX = bx
                                propsBlockY = by
                                propsSelectionEndX = bx
                                propsSelectionEndY = by
                                propsSelectionTileCount = 1
                                propsMetatile = word and 0x3FF
                                propsBlockType = (word shr 12) and 0xF
                                propsBts = es.readBts(bx, by)
                                propsBtsMixed = false
                                showTileProperties()
                            }

                            fun openSelectionProperties(): Boolean {
                                val es = editorState ?: return false
                                val selection = es.mapSelectionProperties() ?: return false
                                if (!canOpenProperties()) return false
                                propsBlockX = selection.minX
                                propsBlockY = selection.minY
                                propsSelectionEndX = selection.maxX
                                propsSelectionEndY = selection.maxY
                                propsSelectionTileCount = selection.tileCount
                                propsMetatile = selection.metatile
                                propsBlockType = selection.blockType
                                propsBts = selection.bts ?: es.readBts(selection.minX, selection.minY)
                                propsBtsMixed = selection.bts == null
                                showTileProperties()
                                return true
                            }

                            val overflowSpecies = if (TileOverlay.ENEMIES in activeOverlays)
                                rememberEnemyGraphicsSlots(editorState, currentRoomId)?.overflow.orEmpty() else emptySet()
                            val switchLabel = if (TileOverlay.ITEMS in activeOverlays && editorState != null)
                                switchGuide?.labelOverride(editorState.workingPlms) else null
                            val compositeForEdit = remember(effectiveRenderData, switchLabel, overflowSpecies, activeOverlays, showLayer1, showGrid, scrollDataForOverlay?.contentHashCode(), scrollVer, displayedLayer2Data, liquidBg2ShimmerPhase, customItems, customEnemyNames, showItemNames, showMetaNames, highlightItems, showEnemyNames, showFlatSlopeSurfaces, editingLibraryLayer2, crispMetadata) {
                                if (editingLibraryLayer2) return@remember null
                                val annotations = if (crispMetadata) mutableListOf<RoomAnnotation>() else null
                                val image = buildCompositeImage(
                                    effectiveRenderData.value,
                                    activeOverlays,
                                    showGrid,
                                    scrollDataForOverlay,
                                    rWidthScreens,
                                    rHeightScreens,
                                    layer2Pixels = displayedLayer2Data,
                                    customItems = customItems,
                                    customEnemyNames = customEnemyNames,
                                    showItemNames = showItemNames,
                                    showMetaNames = showMetaNames,
                                    highlightItems = highlightItems,
                                    showEnemyNames = showEnemyNames,
                                    showFlatSlopeSurfaces = showFlatSlopeSurfaces,
                                    roomId = room?.getRoomIdAsInt(),
                                    overflowEnemySpecies = overflowSpecies,
                                    showLayer1 = showLayer1,
                                    switchLabel = switchLabel,
                                    annotations = annotations,
                                )
                                RoomCanvasComposite(image, annotations.orEmpty())
                            }
                            val editBitmap = remember(compositeForEdit) { compositeForEdit?.image?.toComposeImageBitmap() }

                            LaunchedEffect(Unit) { mapFocusReq.requestFocus() }
                            val scrollTargetX = editorState?.scrollTargetBlockX ?: -1
                            val scrollTargetY = editorState?.scrollTargetBlockY ?: -1
                            var locatedBlock by remember(room, editorState?.currentStateId) { mutableStateOf<Pair<Int, Int>?>(null) }
                            LaunchedEffect(locatedBlock) {
                                if (locatedBlock != null) {
                                    kotlinx.coroutines.delay(1800)
                                    locatedBlock = null
                                }
                            }
                            LaunchedEffect(scrollTargetX, scrollTargetY) {
                                if (scrollTargetX >= 0 && scrollTargetY >= 0 && editorState != null) {
                                    val tilePx = 16f * zoomLevel * density
                                    val targetPxX = ((scrollTargetX + 0.5f) * tilePx).toInt()
                                    val targetPxY = ((scrollTargetY + 0.5f) * tilePx).toInt()
                                    hScrollState.scrollTo((targetPxX - canvasViewW / 2).coerceIn(0, hScrollState.maxValue))
                                    vScrollState.scrollTo((targetPxY - canvasViewH / 2).coerceIn(0, vScrollState.maxValue))
                                    locatedBlock = scrollTargetX to scrollTargetY
                                    editorState.scrollTargetBlockX = -1
                                    editorState.scrollTargetBlockY = -1
                                }
                            }
                            if (arrival != null) {
                                val maximum = IntOffset(hScrollState.maxValue, vScrollState.maxValue)
                                LaunchedEffect(arrival, canvasViewport, maximum) {
                                    if (canvasViewW <= 0 || canvasViewH <= 0 ||
                                        maximum.x == Int.MAX_VALUE || maximum.y == Int.MAX_VALUE) return@LaunchedEffect
                                    if (arrival.door.screenX in 0 until data.blocksWide / 16 &&
                                        arrival.door.screenY in 0 until data.blocksTall / 16) {
                                        val offset = arrival.scroll(canvasViewport, maximum, density)
                                        hScrollState.scrollTo(offset.x)
                                        vScrollState.scrollTo(offset.y)
                                        if (arrival.hasCap) locatedBlock = arrival.capX to arrival.capY
                                    }
                                    doorTarget = null
                                    if (arrival.returnFrom != null && editorState != null) {
                                        doorDrop = editorState.returnDoorDrop(arrival.returnFrom, romParser)
                                        if (doorDrop == null) editorState.postStatus(
                                            "First door linked. Check both openings before setting up a return link.")
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onSizeChanged { canvasViewport = it }
                                    .onGloballyPositioned { roomViewportCoordinates = it }
                                    .testTag("room-editor-viewport")
                                    .then(
                                        if (armedEnemy != null || armedObject != null)
                                            Modifier.pointerHoverIcon(PointerIcon(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.CROSSHAIR_CURSOR)))
                                        else if (editorState != null && !viewingLibraryLayer2)
                                            Modifier.pointerHoverIcon(PixelEditorCursors.forEditorTool(editorState.activeTool))
                                        else Modifier
                                    )
                                    .roomCanvasNavigation(zoomState, hScrollState, vScrollState, ROOM_MIN_ZOOM, ROOM_MAX_ZOOM)
                                    .onPointerEvent(PointerEventType.Press) { event ->
                                        mapFocusReq.requestFocus()
                                        if (event.changes.first().isConsumed) return@onPointerEvent
                                        val side = event.roomSideButton()
                                        if (side != null && editorState != null && roomKeyboardNavigationEnabled) {
                                            event.changes.first().consume()
                                            if (isPainting || librarySelected || pixelDraft != null ||
                                                editorState.floatingSelection != null || editorState.pendingLayoutEditScope != null
                                            ) return@onPointerEvent
                                            when (side) {
                                                SideButtonAction.UNDO -> editorState.undo()
                                                SideButtonAction.REDO -> editorState.redo()
                                                SideButtonAction.PREVIOUS_ROOM, SideButtonAction.NEXT_ROOM ->
                                                    onRoomHistory?.invoke(side == SideButtonAction.NEXT_ROOM)
                                                SideButtonAction.PREVIOUS_TOOL, SideButtonAction.NEXT_TOOL -> {
                                                    selectRoomTool(adjacentCanvasTool(editorState.activeTool, side == SideButtonAction.NEXT_TOOL))
                                                    toolHint = RoomToolHint(editorState.activeTool, event.changes.first().position)
                                                }
                                            }
                                            return@onPointerEvent
                                        }
                                        if (librarySelected) return@onPointerEvent
                                        val ne = event.nativeEvent as? MouseEvent
                                        val primary = event.button == PointerButton.Primary || ne?.button == MouseEvent.BUTTON1
                                        val secondary = event.button == PointerButton.Secondary || ne?.button == MouseEvent.BUTTON3
                                        val pendingObject = armedObject
                                        if (pendingObject != null && (primary || secondary)) {
                                            val change = event.changes.first()
                                            change.consume()
                                            if (secondary) {
                                                scrollStart = null
                                                armedObject = null
                                                return@onPointerEvent
                                            }
                                            val at = objectTile(change.position) ?: return@onPointerEvent
                                            if (!canPlaceInRoom || isPainting || !canOpenProperties()) return@onPointerEvent
                                            propsExpanded = false
                                            inspectedEnemy = null
                                            if (pendingObject.action == PlacementAction.SCROLL) {
                                                scrollStart = at
                                                placementPointer = change.position
                                                return@onPointerEvent
                                            }
                                            when (pendingObject.action) {
                                                PlacementAction.PIXELS -> openPixels(at.x, at.y, change.position.x > canvasViewW / 2)
                                                PlacementAction.SWITCH -> {
                                                    val configured = pendingObject.configuredSwitch ?: return@onPointerEvent
                                                    val es = editorState ?: return@onPointerEvent
                                                    val error = configured.place(es, at.x, at.y, onTilePixelsApplied)
                                                    if (error != null) {
                                                        es.postStatus(error)
                                                        return@onPointerEvent
                                                    }
                                                    if (overlayToggles[TileOverlay.ITEMS] != true) overlayPreferences.toggle(TileOverlay.ITEMS)
                                                }
                                                else -> placeRoomObject(pendingObject, change.position)
                                            }
                                            armedObject = null
                                            return@onPointerEvent
                                        }
                                        val pending = armedEnemy
                                        if (pending != null && (primary || secondary)) {
                                            val change = event.changes.first()
                                            change.consume()
                                            if (secondary || placeCanvasEnemy(pending, change.position)) armedEnemy = null
                                            return@onPointerEvent
                                        }
                                        if (secondary && editorState != null) {
                                            if (editorState.cancelDoorStamp()) return@onPointerEvent
                                            val pos = event.changes.first().position
                                            val actor = if (editorState.activeRoomLayer == RoomEditLayer.LAYER1 &&
                                                editorState.currentRoomId == currentRoomId && TileOverlay.ENEMIES in activeOverlays
                                            ) {
                                                enemyPixel(pos)?.let { pixel ->
                                                    roomEnemyAt(editorState.workingEnemies, currentRoomId, enemyRoomSize.width,
                                                        enemyRoomSize.height, pixel.x, pixel.y)
                                                }
                                            } else null
                                            if (actor != null) {
                                                if (canOpenProperties()) {
                                                    propsExpanded = false
                                                    inspectEnemyOnLeft = pos.x >= canvasViewW / 2f
                                                    inspectedEnemy = actor
                                                }
                                                return@onPointerEvent
                                            }
                                            val (bx, by) = pointerToBlock(pos.x, pos.y)
                                            val ss = editorState.mapSelStart
                                            val se = editorState.mapSelEnd
                                            val hasMultiSel = ss != null && se != null &&
                                                (kotlin.math.abs(ss.first - se.first) > 0 || kotlin.math.abs(ss.second - se.second) > 0)

                                            if (hasMultiSel) {
                                                contextMenuOffset = DpOffset((pos.x / density).dp, (pos.y / density).dp)
                                                contextMenuExpanded = true
                                            } else if (editorState.activeRoomLayer == RoomEditLayer.LAYER1) {
                                                if (bx in 0 until effectiveBlocksWide && by in 0 until effectiveBlocksTall) {
                                                    openTileProperties(bx, by)
                                                }
                                            }
                                        } else if (ne != null && ne.button == MouseEvent.BUTTON1 && editorState != null) {
                                            val (bx, by) = pointerToBlock(event.changes.first().position.x, event.changes.first().position.y)
                                            if (bx !in 0 until effectiveBlocksWide || by !in 0 until effectiveBlocksTall) return@onPointerEvent
                                            if (ne.isMetaDown || ne.isControlDown) {
                                                if (onRoomSelected != null) {
                                                    val door = editorState.doorForNavigation(bx, by) ?: return@onPointerEvent
                                                    val destRoom = rooms.firstOrNull { it.getRoomIdAsInt() == door.destRoomPtr }
                                                        ?: return@onPointerEvent
                                                    if (!canOpenProperties()) return@onPointerEvent
                                                    doorTarget = DoorCanvasTarget(door, zoomLevel)
                                                    onRoomSelected(destRoom)
                                                }
                                                return@onPointerEvent
                                            }
                                            if (editorState.doorStamp != null) {
                                                val paint = editorState.doorStamp
                                                if (paint is DoorFrame && !ne.isShiftDown &&
                                                    paint.placement(editorState, bx, by)?.let { it.conflict(editorState.workingPlms) == null } == true) {
                                                    doorDrop = DoorDrop(paint, bx, by, existing = false)
                                                } else editorState.paintAt(bx, by)
                                                return@onPointerEvent
                                            }
                                            if (editorState.floatingSelection != null) {
                                                editorState.setFloatingSelectionPosition(bx, by)
                                                editorState.commitFloatingSelection()
                                                return@onPointerEvent
                                            }
                                            when (editorState.activeTool) {
                                                EditorTool.SELECT -> {
                                                    if (!ne.isShiftDown) editorState.unlinkedDoorAt(bx, by)?.let { frame ->
                                                        doorDrop = DoorDrop(frame, bx, by, existing = true)
                                                        return@onPointerEvent
                                                    }
                                                    editorState.mapSelStart = Pair(bx, by)
                                                    editorState.mapSelEnd = Pair(bx, by)
                                                    isPainting = true
                                                }
                                                EditorTool.PAINT -> if (editorState.brush != null) {
                                                    isPainting = true; editorState.beginStroke(); editorState.paintAt(bx, by)
                                                }
                                                EditorTool.FILL -> if (editorState.brush != null) {
                                                    editorState.beginStroke(); editorState.floodFill(bx, by); editorState.endStroke()
                                                }
                                                EditorTool.ERASE -> {
                                                    isPainting = true; editorState.beginStroke(); editorState.eraseAt(bx, by)
                                                }
                                                EditorTool.SAMPLE -> {
                                                    editorState.sampleTile(bx, by)
                                                }
                                            }
                                        }
                                    }
                                    .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                                        if (scrollStart != null && armedObject?.action == PlacementAction.SCROLL) {
                                            val change = event.changes.first()
                                            placementPointer = change.position
                                            change.consume()
                                        }
                                    }
                                    .onPointerEvent(PointerEventType.Release, PointerEventPass.Initial) { event ->
                                        val start = scrollStart
                                        val pending = armedObject
                                        if (start != null && pending?.action == PlacementAction.SCROLL && event.button == PointerButton.Primary) {
                                            val change = event.changes.first()
                                            val end = objectTile(change.position)
                                            if (canPlaceInRoom && end != null) {
                                                scrollDialog = ScrollPlacementRequest(start, start.scrollEnd(end))
                                            }
                                            scrollStart = null
                                            armedObject = null
                                            change.consume()
                                        }
                                    }
                                    .onPointerEvent(PointerEventType.Release) { event ->
                                        if (event.button == PointerButton.Back || event.button == PointerButton.Forward) return@onPointerEvent
                                        if (event.changes.first().isConsumed || librarySelected) return@onPointerEvent
                                        if (isPainting && editorState?.activeTool == EditorTool.SELECT) {
                                            isPainting = false
                                            if (editorState.activeRoomLayer == RoomEditLayer.LAYER1) openSelectionProperties()
                                        } else if (isPainting) {
                                            isPainting = false; editorState?.endStroke()
                                        }
                                    }
                                    .onPointerEvent(PointerEventType.Move) { event ->
                                        if (!tilePanelHasFocus && !pixelsHaveFocus && !showEnemyPicker) mapFocusReq.requestFocus()
                                        if (event.changes.first().isConsumed || event.isCanvasPanning()) return@onPointerEvent
                                        val pos = event.changes.first().position
                                        if (armedEnemy != null || armedObject != null) placementPointer = pos
                                        if (editorState != null && !librarySelected) {
                                            val (bx, by) = pointerToBlock(pos.x, pos.y)
                                            editorState.updateHover(bx, by)
                                            if (!isPainting && editorState.floatingSelection != null) {
                                                editorState.setFloatingSelectionPosition(bx, by)
                                            }
                                        }
                                        if (isPainting && editorState != null && !librarySelected) {
                                            val (bx, by) = pointerToBlock(pos.x, pos.y)
                                            when (editorState.activeTool) {
                                                EditorTool.SELECT -> editorState.mapSelEnd = Pair(bx, by)
                                                EditorTool.PAINT -> editorState.paintAt(bx, by)
                                                EditorTool.ERASE -> editorState.eraseAt(bx, by)
                                                else -> {}
                                            }
                                        }
                                    }
                                    .onPointerEvent(PointerEventType.Enter) { event ->
                                        if (!tilePanelHasFocus && !pixelsHaveFocus && !showEnemyPicker) mapFocusReq.requestFocus()
                                        if (editorState != null && !librarySelected) {
                                            val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                                            if (armedEnemy != null || armedObject != null) placementPointer = pos
                                            val (bx, by) = pointerToBlock(pos.x, pos.y)
                                            editorState.updateHover(bx, by)
                                            if (!isPainting && editorState.floatingSelection != null) {
                                                editorState.setFloatingSelectionPosition(bx, by)
                                            }
                                        }
                                    }
                                    .onPointerEvent(PointerEventType.Exit) {
                                        placementPointer = null
                                        if (editorState != null) { editorState.hoverBlockX = -1; editorState.hoverBlockY = -1 }
                                    }
                                    .horizontalScroll(hScrollState)
                                    .verticalScroll(vScrollState)
                                    .roomDisplayScale(displayScale)
                            ) {
                                val contentModifier = Modifier.width((contentSize.width * layoutZoom).dp)
                                    .height((contentSize.height * layoutZoom).dp)
                                if (editingLibraryLayer2 && editorState != null && libraryContext != null && libraryPicker != null) {
                                    LibraryBackgroundLayer(
                                        libraryContext, libraryPicker.brush, editorState.tileGraphics, editorState.paletteVersion,
                                        editorState.activeTool, contentSize, showGrid, onPick = libraryPicker.onPick,
                                        onEdit = { editorState.editLibraryBackground(libraryContext, it, libraryPicker.brush.scope) },
                                        modifier = contentModifier,
                                    )
                                } else if (editBitmap != null) Box(contentModifier) {
                                    Image(
                                        bitmap = editBitmap,
                                        contentDescription = room.name,
                                        modifier = Modifier
                                            .requiredWidth((data.width * layoutZoom).dp)
                                            .requiredHeight((data.height * layoutZoom).dp),
                                        contentScale = ContentScale.FillBounds,
                                        filterQuality = FilterQuality.None,
                                    )
                                    // Animated Layer 3 overlay (fog, rain, spores, liquid surface)
                                    if (layer3Info != null) {
                                        val l3Pixels = layer3Info.first
                                        val l3FxType = layer3Info.second
                                        val l3LiquidSurfaceRow = nativeLiquidLayer3SurfaceRow(l3FxType)
                                        val l3LiquidSurfaceY = l3LiquidSurfaceRow?.let {
                                            layer3Info.third?.liquidSurfaceStart
                                        }
                                        val l3SrcW = 256
                                        val l3SrcH = 264
                                        // Use full 256x264 tile — BG3 nametable is 32x33 rows
                                        val l3TileW = 256
                                        val l3TileH = l3SrcH
                                        val l3Bitmap = remember(l3Pixels) {
                                            val img = java.awt.image.BufferedImage(l3SrcW, l3SrcH, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                                            img.setRGB(0, 0, l3SrcW, l3SrcH, l3Pixels, 0, l3SrcW)
                                            img.toComposeImageBitmap()
                                        }
                                        // V-flipped bitmap for water tiling (alternating rows tessellate better)
                                        val l3BitmapFlipped = remember(l3Pixels, l3FxType) {
                                            if (l3FxType != 0x06) null
                                            else {
                                                val img = java.awt.image.BufferedImage(l3SrcW, l3SrcH, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                                                img.setRGB(0, 0, l3SrcW, l3SrcH, l3Pixels, 0, l3SrcW)
                                                val flipped = java.awt.image.BufferedImage(l3SrcW, l3SrcH, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                                                val g2 = flipped.createGraphics()
                                                g2.drawImage(img, 0, l3SrcH, l3SrcW, 0, 0, 0, l3SrcW, l3SrcH, null)
                                                g2.dispose()
                                                flipped.toComposeImageBitmap()
                                            }
                                        }
                                        val l3Scroll = remember(l3FxType) { layer3ScrollSpeed(l3FxType) }
                                        var l3OffsetX by remember { mutableStateOf(0f) }
                                        var l3OffsetY by remember { mutableStateOf(0f) }
                                        if (l3Scroll.first != 0f || l3Scroll.second != 0f) {
                                            LaunchedEffect(l3FxType) {
                                                var frame = 0f
                                                while (true) {
                                                    kotlinx.coroutines.delay(16L)
                                                    frame += 1f
                                                    val dx = when (l3FxType) {
                                                        0x08 -> kotlin.math.sin(frame * 0.02f) * 0.8f // Spores: sinusoidal sway
                                                        else -> l3Scroll.first
                                                    }
                                                    val dy = when (l3FxType) {
                                                        0x06 -> kotlin.math.sin(frame * 0.008f) * 0.15f // Water: very gentle vertical bob
                                                        else -> l3Scroll.second
                                                    }
                                                    l3OffsetX = (l3OffsetX + dx + l3TileW) % l3TileW
                                                    l3OffsetY = (l3OffsetY + dy + l3TileH) % l3TileH
                                                }
                                            }
                                        }
                                        // Standard L3 tiled overlay (rain, fog, spores, lava surface, etc.)
                                        Canvas(
                                                modifier = Modifier
                                                    .requiredWidth((data.width * layoutZoom).dp)
                                                    .requiredHeight((data.height * layoutZoom).dp)
                                                    .graphicsLayer { clip = true }
                                            ) {
                                                val scaleX = size.width / data.width
                                                val scaleY = size.height / data.height
                                                val scaledW = l3TileW * scaleX
                                                val scaledH = l3TileH * scaleY
                                                val ox = (l3OffsetX % l3TileW) * scaleX
                                                val oy = (l3OffsetY % l3TileH) * scaleY
                                                val startX = ox - scaledW
                                                val surfacePixelY = l3LiquidSurfaceY?.let { it * scaleY }
                                                val sourceSurfacePixelY = (l3LiquidSurfaceRow ?: 0) * 8f * scaleY
                                                val startY = surfacePixelY?.let { it - sourceSurfacePixelY + oy }
                                                    ?: (oy - scaledH)

                                                val drawTiledLayer: DrawScope.() -> Unit = {
                                                    var ty = startY
                                                    var rowIdx = 0
                                                    while (ty < size.height) {
                                                        var tx = startX
                                                        // For water: alternate V-flipped rows for seamless tessellation
                                                        val bmp = if (l3BitmapFlipped != null && rowIdx % 2 == 1) l3BitmapFlipped else l3Bitmap
                                                        while (tx < size.width) {
                                                            val dstW = kotlin.math.ceil(scaledW).toInt()
                                                            val dstH = kotlin.math.ceil(scaledH).toInt()
                                                            val ix = tx.toInt()
                                                            val iy = ty.toInt()
                                                            if (ix + dstW > 0 && iy + dstH > 0 &&
                                                                ix < size.width.toInt() && iy < size.height.toInt()) {
                                                                drawImage(
                                                                    image = bmp,
                                                                    dstOffset = androidx.compose.ui.unit.IntOffset(ix, iy),
                                                                    dstSize = androidx.compose.ui.unit.IntSize(dstW, dstH),
                                                                    filterQuality = androidx.compose.ui.graphics.FilterQuality.None
                                                                )
                                                            }
                                                            tx += scaledW
                                                        }
                                                        ty += scaledH
                                                        rowIdx++
                                                    }
                                                }

                                                if (surfacePixelY != null) {
                                                    val clipTop = nativeLiquidLayer3ClipTop(
                                                        surfacePixelY,
                                                        size.height,
                                                    ) ?: return@Canvas
                                                    clipRect(top = clipTop) {
                                                        drawTiledLayer()
                                                    }
                                                } else {
                                                    drawTiledLayer()
                                                }
                                            }
                                    }
                                    // Liquid level overlay (water/lava/acid)
                                    if (roomHeader != null && overlayToggles[TileOverlay.LIQUID] == true) {
                                        val effectiveFxType = defaultFx?.fxType ?: 0
                                        val effectiveLiquidStart = defaultFx?.liquidSurfaceStart ?: 0xFFFF
                                        if (effectiveLiquidStart != 0xFFFF) {
                                            val liquidY = effectiveLiquidStart
                                            val liquidColor = when (liquidPhysicsIndex(effectiveFxType)) {
                                                1 -> Color(0x44FF4400)     // lava (orange-red) — Varia protects
                                                2 -> Color(0x44CCCC00)    // acid (yellow) — ignores suits
                                                3 -> Color(0x443388FF)     // water (blue) — no damage
                                                else -> Color(0x443388FF)  // unknown — default blue
                                            }
                                            Canvas(
                                                modifier = Modifier
                                                    .requiredWidth((data.width * layoutZoom).dp)
                                                    .requiredHeight((data.height * layoutZoom).dp)
                                            ) {
                                                val scaleY = size.height / data.height
                                                val surfacePixelY = liquidY.toFloat() * scaleY
                                                if (surfacePixelY < size.height) {
                                                    drawRect(
                                                        color = liquidColor,
                                                        topLeft = androidx.compose.ui.geometry.Offset(0f, surfacePixelY),
                                                        size = androidx.compose.ui.geometry.Size(size.width, size.height - surfacePixelY)
                                                    )
                                                    drawLine(
                                                        color = liquidColor.copy(alpha = 0.8f),
                                                        start = androidx.compose.ui.geometry.Offset(0f, surfacePixelY),
                                                        end = androidx.compose.ui.geometry.Offset(size.width, surfacePixelY),
                                                        strokeWidth = 2f
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    RoomMetadataLayer(
                                        annotations = compositeForEdit?.annotations.orEmpty(),
                                        roomWidth = data.width,
                                        roomHeight = data.height,
                                        scale = zoomLevel * density,
                                        displayScale = displayScale,
                                        scrollX = hScrollState.value,
                                        scrollY = vScrollState.value,
                                        viewportWidth = canvasViewW,
                                        viewportHeight = canvasViewH,
                                        modifier = contentModifier,
                                    )
                                    if (doorWarningTiles.isNotEmpty()) {
                                        Canvas(
                                            modifier = Modifier
                                                .requiredWidth((data.width * layoutZoom).dp)
                                                .requiredHeight((data.height * layoutZoom).dp)
                                        ) {
                                            val tileW = size.width / data.blocksWide
                                            val tileH = size.height / data.blocksTall
                                            for (tile in doorWarningTiles) {
                                                val color = if (tile.hasError) Color(0xFFFF5252) else Color(0xFFFFB43B)
                                                val topLeft = androidx.compose.ui.geometry.Offset(tile.x * tileW, tile.y * tileH)
                                                val tileSize = androidx.compose.ui.geometry.Size(tileW, tileH)
                                                drawRect(
                                                    color = color.copy(alpha = 0.12f),
                                                    topLeft = topLeft,
                                                    size = tileSize,
                                                )
                                                drawRect(
                                                    color = color.copy(alpha = 0.95f),
                                                    topLeft = topLeft,
                                                    size = tileSize,
                                                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                                                        width = if (tile.hasError) 3f else 2f,
                                                        pathEffect = if (tile.hasError) null else {
                                                            androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f, 3f))
                                                        },
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                    if (activeOverlays.contains(TileOverlay.ITEMS) && saveSpawnMarkers.isNotEmpty()) {
                                        Canvas(
                                            modifier = Modifier
                                                .requiredWidth((data.width * layoutZoom).dp)
                                                .requiredHeight((data.height * layoutZoom).dp)
                                        ) {
                                            val scaleX = size.width / data.width
                                            val scaleY = size.height / data.height
                                            for (marker in saveSpawnMarkers) {
                                                val x = marker.x * scaleX
                                                val y = marker.y * scaleY
                                                if (x < 0f || y < 0f || x > size.width || y > size.height) continue
                                                val color = when (marker.source) {
                                                    "ROM" -> Color(0xFF44CCFF)
                                                    "Auto" -> Color(0xFF66DD88)
                                                    else -> Color(0xFFFFDD44)
                                                }
                                                drawCircle(
                                                    color = Color.Black.copy(alpha = 0.75f),
                                                    radius = 7f,
                                                    center = androidx.compose.ui.geometry.Offset(x, y),
                                                )
                                                drawCircle(
                                                    color = color.copy(alpha = 0.9f),
                                                    radius = 5f,
                                                    center = androidx.compose.ui.geometry.Offset(x, y),
                                                )
                                                drawLine(
                                                    color = Color.White,
                                                    start = androidx.compose.ui.geometry.Offset(x - 9f, y),
                                                    end = androidx.compose.ui.geometry.Offset(x + 9f, y),
                                                    strokeWidth = 1.5f,
                                                )
                                                drawLine(
                                                    color = Color.White,
                                                    start = androidx.compose.ui.geometry.Offset(x, y - 9f),
                                                    end = androidx.compose.ui.geometry.Offset(x, y + 9f),
                                                    strokeWidth = 1.5f,
                                                )
                                            }
                                        }
                                    }
                                    if (editorState != null && editorState.activeTool == EditorTool.FILL &&
                                        editorState.floatingSelection == null && editorState.hoverBlockX >= 0) {
                                        val b = editorState.brush
                                        val tg = editorState.tileGraphics
                                        val cache = remember(editorState, currentRoomId, editVersion,
                                            editorState.activeRoomLayer, b) {
                                            RoomFillPreviewCache(editorState::previewFloodFill)
                                        }
                                        val preview = cache.at(editorState.hoverBlockX, editorState.hoverBlockY)
                                        if (preview != null && b != null && tg != null) {
                                            RoomFillPreviewOverlay(preview, b, tg, effectiveBlocksWide, effectiveBlocksTall,
                                                editorState.paletteVersion, Modifier.matchParentSize())
                                        }
                                    }
                                    // Ghost preview: render actual tile graphics for paint or floating selection placement.
                                    if (editorState != null && stamp != null && placement != null) {
                                        DoorStampOverlay(editorState, romParser, stamp, placement, conflict != null,
                                            Modifier.requiredWidth((data.width * layoutZoom).dp)
                                                .requiredHeight((data.height * layoutZoom).dp).clipToBounds())
                                    }
                                    if (editorState != null && stamp == null && editorState.brush != null &&
                                        ((editorState.activeTool == EditorTool.PAINT && editorState.hoverBlockX >= 0) ||
                                            editorState.floatingSelection != null)) {
                                        val floating = editorState.floatingSelection
                                        val hx = floating?.x ?: editorState.hoverBlockX
                                        val hy = floating?.y ?: editorState.hoverBlockY
                                        val b = editorState.brush!!
                                        val tg = editorState.tileGraphics
                                        // Build a preview image of the brush at the hover position
                                        val previewBitmap = remember(b, tg) {
                                            if (tg == null) null
                                            else {
                                                val pw = b.cols * 16; val ph = b.rows * 16
                                                val img = BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB)
                                                val bgFill = 0xFF000000.toInt()
                                                for (r in 0 until b.rows) {
                                                    for (c in 0 until b.cols) {
                                                        val ck = (r.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL)
                                                        if (ck in b.skipCells) continue
                                                        val idx = b.tiles.getOrNull(r)?.getOrNull(c) ?: continue
                                                        val pixels = tg.renderMetatile(idx) ?: continue
                                                        val dc = if (b.hFlip) (b.cols - 1 - c) else c
                                                        val dr = if (b.vFlip) (b.rows - 1 - r) else r
                                                        val effH = b.tileHFlip(r, c)
                                                        val effV = b.tileVFlip(r, c)
                                                        for (ty in 0 until 16) for (tx in 0 until 16) {
                                                            val sx = if (effH) 15 - tx else tx
                                                            val sy = if (effV) 15 - ty else ty
                                                            val argb = pixels[sy * 16 + sx]
                                                            img.setRGB(dc * 16 + tx, dr * 16 + ty, if (argb != 0) argb else bgFill)
                                                        }
                                                    }
                                                }
                                                for (y in 0 until ph) for (x in 0 until pw) {
                                                    val p = img.getRGB(x, y)
                                                    if (p != 0) img.setRGB(x, y, (p and 0x00FFFFFF) or 0x99000000.toInt())
                                                }
                                                img.toComposeImageBitmap()
                                            }
                                        }
                                        if (previewBitmap != null) {
                                            Canvas(
                                                modifier = Modifier
                                                    .requiredWidth((data.width * layoutZoom).dp)
                                                    .requiredHeight((data.height * layoutZoom).dp)
                                                    .semantics {
                                                        contentDescription = if (floating != null) "Selection preview" else "Brush preview"
                                                    }
                                            ) {
                                                clipRect {
                                                    drawImage(
                                                        previewBitmap,
                                                        dstOffset = IntOffset((hx * size.width / data.blocksWide).roundToInt(), (hy * size.height / data.blocksTall).roundToInt()),
                                                        dstSize = IntSize((b.cols * size.width / data.blocksWide).roundToInt(), (b.rows * size.height / data.blocksTall).roundToInt()),
                                                        filterQuality = FilterQuality.None,
                                                    )
                                                }
                                            }
                                        }
                                        if (floating != null) {
                                            Canvas(
                                                modifier = Modifier
                                                    .requiredWidth((data.width * layoutZoom).dp)
                                                    .requiredHeight((data.height * layoutZoom).dp)
                                                    .clipToBounds()
                                            ) {
                                                val tileW = size.width / data.blocksWide
                                                val tileH = size.height / data.blocksTall
                                                val rx = hx * tileW
                                                val ry = hy * tileH
                                                val rw = b.cols * tileW
                                                val rh = b.rows * tileH
                                                drawRect(
                                                    color = Color.Cyan.copy(alpha = 0.12f),
                                                    topLeft = androidx.compose.ui.geometry.Offset(rx, ry),
                                                    size = androidx.compose.ui.geometry.Size(rw, rh)
                                                )
                                                drawRect(
                                                    color = Color.Cyan.copy(alpha = 0.9f),
                                                    topLeft = androidx.compose.ui.geometry.Offset(rx, ry),
                                                    size = androidx.compose.ui.geometry.Size(rw, rh),
                                                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                                                        width = 2f,
                                                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 4f))
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    placementGuide?.let { guide ->
                                        Canvas(Modifier.requiredWidth((data.width * layoutZoom).dp)
                                            .requiredHeight((data.height * layoutZoom).dp).clipToBounds()) {
                                            val scaleX = size.width / data.width
                                            val scaleY = size.height / data.height
                                            fun drawTravel(arrow: EnemyTravelArrow) {
                                                val start = Offset(arrow.start.x * scaleX, arrow.start.y * scaleY)
                                                val end = Offset(arrow.end.x * scaleX, arrow.end.y * scaleY)
                                                val delta = end - start
                                                val length = delta.getDistance()
                                                if (length > 0f) {
                                                    val back = delta * minOf(0.4f, 6.dp.toPx() / length)
                                                    val side = Offset(-back.y, back.x) * 0.55f
                                                    val stroke = 1.5.dp.toPx()
                                                    drawLine(Color.Cyan, start, end, stroke)
                                                    drawLine(Color.Cyan, end, end - back + side, stroke)
                                                    drawLine(Color.Cyan, end, end - back - side, stroke)
                                                }
                                            }
                                            fun drawArea(bounds: androidx.compose.ui.unit.IntRect, color: Color) {
                                                if (bounds.isEmpty) return
                                                val origin = Offset(bounds.left * scaleX, bounds.top * scaleY)
                                                val area = androidx.compose.ui.geometry.Size(bounds.width * scaleX, bounds.height * scaleY)
                                                drawRect(color.copy(alpha = 0.12f), origin, area)
                                                drawRect(color, origin, area, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                                            }
                                            fun drawFlightPath(points: List<androidx.compose.ui.unit.IntOffset>) {
                                                if (points.isEmpty()) return
                                                val path = androidx.compose.ui.graphics.Path().apply {
                                                    moveTo(points.first().x * scaleX, points.first().y * scaleY)
                                                    for (point in points.drop(1)) lineTo(point.x * scaleX, point.y * scaleY)
                                                }
                                                drawPath(path, Color.Cyan, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                                            }
                                            when (guide) {
                                                is EnemyPathPreview -> {
                                                    drawFlightPath(guide.points)
                                                    guide.travel?.let(::drawTravel)
                                                }
                                                is EnemyDamageArea -> drawArea(guide.bounds, Color(0xFFFFB74D))
                                                is KraidArenaGuide -> guide.tiles.forEach { tile ->
                                                    val x = tile.x * 16
                                                    val y = tile.y * 16
                                                    drawArea(androidx.compose.ui.unit.IntRect(x, y, x + 16, y + 16),
                                                        if (tile in guide.changed) Color(0xFFFFB74D) else Color.Cyan)
                                                }
                                                is ZebetiteSites -> guide.sites.forEach { drawArea(it, Color.Cyan) }
                                                is EnemyTravelArrow -> drawTravel(guide)
                                                is RinkaLaunchSites -> {
                                                    val radius = 6 * scaleX
                                                    val stroke = 1.dp.toPx()
                                                    for (vent in guide.vents) {
                                                        drawCircle(Color.Cyan, radius, Offset(vent.x * scaleX, vent.y * scaleY),
                                                            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                                                    }
                                                    val center = Offset(guide.preferred.x * scaleX, guide.preferred.y * scaleY)
                                                    drawCircle(Color.Cyan, radius, center, style = androidx.compose.ui.graphics.drawscope.Stroke(2 * stroke))
                                                    drawLine(Color.Cyan, center - Offset(radius, 0f), center + Offset(radius, 0f), stroke)
                                                    drawLine(Color.Cyan, center - Offset(0f, radius), center + Offset(0f, radius), stroke)
                                                }
                                                is EnemyGlidePreview -> drawFlightPath(guide.points)
                                                is EnemyTriggerArea -> {
                                                    drawArea(guide.bounds, Color.Cyan)
                                                    guide.travel?.let(::drawTravel)
                                                }
                                                is EnemyPatrolPreview -> {
                                                    val left = guide.leftX * scaleX
                                                    val right = guide.rightX * scaleX
                                                    val y = guide.y * scaleY
                                                    val color = if (left < right) Color.Cyan else Color.Red
                                                    drawLine(color, Offset(left, y), Offset(right, y), 2.dp.toPx())
                                                    for (x in listOf(left, right)) {
                                                        drawLine(color, Offset(x, y - 5.dp.toPx()), Offset(x, y + 5.dp.toPx()), 2.dp.toPx())
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    // Select mode cursor: crosshair outline
                                    if (editorState != null && editorState.hoverBlockX >= 0 && editorState.activeTool == EditorTool.SELECT
                                        && editorState.mapSelStart == null && editorState.floatingSelection == null) {
                                        Canvas(
                                            modifier = Modifier
                                                .requiredWidth((data.width * layoutZoom).dp)
                                                .requiredHeight((data.height * layoutZoom).dp)
                                        ) {
                                            val tileW = size.width / data.blocksWide
                                            val tileH = size.height / data.blocksTall
                                            drawRect(
                                                color = Color.White.copy(alpha = 0.5f),
                                                topLeft = androidx.compose.ui.geometry.Offset(editorState.hoverBlockX * tileW, editorState.hoverBlockY * tileH),
                                                size = androidx.compose.ui.geometry.Size(tileW, tileH),
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                                    width = 1.5f,
                                                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f, 3f))
                                                )
                                            )
                                        }
                                    }
                                    // Erase cursor: red X
                                    if (editorState != null && editorState.hoverBlockX >= 0 && editorState.activeTool == EditorTool.ERASE) {
                                        Canvas(
                                            modifier = Modifier
                                                .requiredWidth((data.width * layoutZoom).dp)
                                                .requiredHeight((data.height * layoutZoom).dp)
                                        ) {
                                            val tileW = size.width / data.blocksWide
                                            val tileH = size.height / data.blocksTall
                                            val x0 = editorState.hoverBlockX * tileW
                                            val y0 = editorState.hoverBlockY * tileH
                                            drawRect(
                                                color = Color.Red.copy(alpha = 0.15f),
                                                topLeft = androidx.compose.ui.geometry.Offset(x0, y0),
                                                size = androidx.compose.ui.geometry.Size(tileW, tileH),
                                            )
                                            drawRect(
                                                color = Color.Red.copy(alpha = 0.6f),
                                                topLeft = androidx.compose.ui.geometry.Offset(x0, y0),
                                                size = androidx.compose.ui.geometry.Size(tileW, tileH),
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f)
                                            )
                                            val pad = tileW * 0.25f
                                            drawLine(Color.Red.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(x0 + pad, y0 + pad), androidx.compose.ui.geometry.Offset(x0 + tileW - pad, y0 + tileH - pad), strokeWidth = 1.5f)
                                            drawLine(Color.Red.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(x0 + tileW - pad, y0 + pad), androidx.compose.ui.geometry.Offset(x0 + pad, y0 + tileH - pad), strokeWidth = 1.5f)
                                        }
                                    }
                                    // Sample cursor: outline
                                    if (editorState != null && editorState.hoverBlockX >= 0 && editorState.activeTool == EditorTool.SAMPLE) {
                                        Canvas(
                                            modifier = Modifier
                                                .requiredWidth((data.width * layoutZoom).dp)
                                                .requiredHeight((data.height * layoutZoom).dp)
                                        ) {
                                            val tileW = size.width / data.blocksWide
                                            val tileH = size.height / data.blocksTall
                                            drawRect(
                                                color = Color.Cyan.copy(alpha = 0.4f),
                                                topLeft = androidx.compose.ui.geometry.Offset(editorState.hoverBlockX * tileW, editorState.hoverBlockY * tileH),
                                                size = androidx.compose.ui.geometry.Size(tileW, tileH),
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
                                            )
                                        }
                                    }
                                    if (showLayer1 && editorState != null) pixelDraft?.let { draft ->
                                        if (draft.matches(editorState)) {
                                            RoomTilePixelPreview(draft, data.width, data.height, displayedLayer2Data,
                                                Modifier.requiredWidth((data.width * layoutZoom).dp).requiredHeight((data.height * layoutZoom).dp))
                                        }
                                    }
                                    // Right-click selection border
                                    if (propsExpanded && propsBlockX >= 0 && switchGuide == null) {
                                        Canvas(
                                            modifier = Modifier
                                                .requiredWidth((data.width * layoutZoom).dp)
                                                .requiredHeight((data.height * layoutZoom).dp)
                                        ) {
                                            val tileW = size.width / data.blocksWide
                                            val tileH = size.height / data.blocksTall
                                            drawRect(
                                                color = Color.Yellow.copy(alpha = 0.7f),
                                                topLeft = androidx.compose.ui.geometry.Offset(propsBlockX * tileW, propsBlockY * tileH),
                                                size = androidx.compose.ui.geometry.Size(tileW, tileH),
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
                                            )
                                        }
                                    }
                                    // Map selection rectangle (dotted-style)
                                    if (editorState != null && editorState.mapSelStart != null && editorState.mapSelEnd != null) {
                                        val sel0 = editorState.mapSelStart!!
                                        val sel1 = editorState.mapSelEnd!!
                                        val minBx = minOf(sel0.first, sel1.first)
                                        val minBy = minOf(sel0.second, sel1.second)
                                        val maxBx = maxOf(sel0.first, sel1.first)
                                        val maxBy = maxOf(sel0.second, sel1.second)
                                        Canvas(
                                            modifier = Modifier
                                                .requiredWidth((data.width * layoutZoom).dp)
                                                .requiredHeight((data.height * layoutZoom).dp)
                                        ) {
                                            val tileW = size.width / data.blocksWide
                                            val tileH = size.height / data.blocksTall
                                            val rx = minBx * tileW
                                            val ry = minBy * tileH
                                            val rw = (maxBx - minBx + 1) * tileW
                                            val rh = (maxBy - minBy + 1) * tileH
                                            drawRect(
                                                color = Color.White.copy(alpha = 0.15f),
                                                topLeft = androidx.compose.ui.geometry.Offset(rx, ry),
                                                size = androidx.compose.ui.geometry.Size(rw, rh)
                                            )
                                            drawRect(
                                                color = Color.White.copy(alpha = 0.9f),
                                                topLeft = androidx.compose.ui.geometry.Offset(rx, ry),
                                                size = androidx.compose.ui.geometry.Size(rw, rh),
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                                    width = 2f,
                                                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                                                )
                                            )
                                        }
                                    }
                                    val cameraTriggers = editorState?.let { es ->
                                        es.project.rooms[es.project.roomKey(es.currentRoomId)]?.cameraTriggers.orEmpty().filter {
                                            (it.stateId == "*" || it.stateId == es.currentStateId) &&
                                                (TileOverlay.SCROLL_PLMS in activeOverlays || it.id == es.cameraTriggerFocusId)
                                        }
                                    }.orEmpty()
                                    if (cameraTriggers.isNotEmpty()) Canvas(Modifier.requiredWidth((data.width * layoutZoom).dp)
                                        .requiredHeight((data.height * layoutZoom).dp)) {
                                        val tileW = size.width / data.blocksWide
                                        val tileH = size.height / data.blocksTall
                                        cameraTriggers.forEach { trigger ->
                                            val origin = androidx.compose.ui.geometry.Offset(trigger.x * tileW, trigger.y * tileH)
                                            val area = androidx.compose.ui.geometry.Size(trigger.width * tileW, trigger.height * tileH)
                                            drawRect(Color(0xFFFFA040).copy(alpha = 0.25f), origin, area)
                                            drawRect(Color(0xFFFFA040), origin, area, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                                        }
                                    }
                                    // Keep the user's selection intact when locating an item or inspector tile.
                                    locatedBlock?.let { (x, y) ->
                                        Canvas(Modifier.requiredWidth((data.width * layoutZoom).dp).requiredHeight((data.height * layoutZoom).dp)) {
                                            val tile = androidx.compose.ui.geometry.Size(size.width / data.blocksWide, size.height / data.blocksTall)
                                            val origin = androidx.compose.ui.geometry.Offset(x * tile.width, y * tile.height)
                                            drawRect(Color.Black, origin, tile, style = androidx.compose.ui.graphics.drawscope.Stroke(5f))
                                            drawRect(Color.Yellow, origin, tile, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f))
                                        }
                                    }
                                    if (editorState != null) (placementSwitchGuide ?: switchGuide?.takeIf { propsExpanded })?.let { guide ->
                                        ShotSwitchGuideOverlay(
                                            guide, editorState.tileGraphics.takeIf { showLayer1 }, editorState.editVersion,
                                            data.blocksWide, data.blocksTall, displayedLayer2Data.takeIf { TileOverlay.LAYER2 in activeOverlays },
                                            Modifier.requiredWidth((data.width * layoutZoom).dp).requiredHeight((data.height * layoutZoom).dp),
                                        )
                                    }
                                    // Live Samus tracker (emulator overlay)
                                    if (samusTracker != null) {
                                        Canvas(
                                            modifier = Modifier
                                                .requiredWidth((data.width * layoutZoom).dp)
                                                .requiredHeight((data.height * layoutZoom).dp)
                                        ) {
                                            val scaleX = size.width / data.width
                                            val scaleY = size.height / data.height
                                            val cx = samusTracker.x * scaleX
                                            val cy = samusTracker.y * scaleY
                                            val sprite = samusTrackerFrame
                                            if (sprite != null) {
                                                val spriteOriginX = if (sprite.usesSpriteOrigin) {
                                                    (samusTracker.spriteX ?: samusTracker.x) * scaleX
                                                } else {
                                                    samusTracker.x * scaleX
                                                }
                                                val spriteOriginY = if (sprite.usesSpriteOrigin) {
                                                    (samusTracker.spriteY ?: samusTracker.y) * scaleY
                                                } else {
                                                    (samusTracker.y + sprite.anchorOffsetY) * scaleY
                                                }
                                                drawImage(
                                                    image = sprite.bitmap,
                                                    srcOffset = IntOffset.Zero,
                                                    srcSize = IntSize(sprite.bitmap.width, sprite.bitmap.height),
                                                    dstOffset = IntOffset(
                                                        (spriteOriginX - sprite.originX * scaleX).roundToInt(),
                                                        (spriteOriginY - sprite.originY * scaleY).roundToInt(),
                                                    ),
                                                    dstSize = IntSize(
                                                        (sprite.bitmap.width * scaleX).roundToInt().coerceAtLeast(1),
                                                        (sprite.bitmap.height * scaleY).roundToInt().coerceAtLeast(1),
                                                    ),
                                                    filterQuality = FilterQuality.None,
                                                )
                                            } else {
                                                // Keep position tracking available for transient or unsupported poses.
                                                val markerSize = 12f
                                                drawRect(
                                                    color = Color.Green.copy(alpha = 0.35f),
                                                    topLeft = androidx.compose.ui.geometry.Offset(cx - markerSize, cy - markerSize),
                                                    size = androidx.compose.ui.geometry.Size(markerSize * 2, markerSize * 2),
                                                )
                                                drawRect(
                                                    color = Color.Green.copy(alpha = 0.9f),
                                                    topLeft = androidx.compose.ui.geometry.Offset(cx - markerSize, cy - markerSize),
                                                    size = androidx.compose.ui.geometry.Size(markerSize * 2, markerSize * 2),
                                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
                                                )
                                            }
                                        }
                                    }
                                }
                                if (showOutline) {
                                    ForegroundGuide(effectiveRenderData.value, Modifier
                                        .requiredWidth((data.width * layoutZoom).dp)
                                        .requiredHeight((data.height * layoutZoom).dp))
                                }
                            }

                            toolHint?.let { hint ->
                                RoomToolHint(hint, canvasViewport, Modifier.align(Alignment.TopStart)) { toolHint = null }
                            }

                            // ─── Right-click context menu (multi-tile selection only) ──────
                            DropdownMenu(
                                expanded = contextMenuExpanded,
                                onDismissRequest = { contextMenuExpanded = false },
                                offset = contextMenuOffset
                            ) {
                                if (!editingLayer2) DropdownMenuItem(
                                    text = { Text("Edit Tile Metadata", fontSize = 11.sp) },
                                    onClick = {
                                        contextMenuExpanded = false
                                        openSelectionProperties()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Paint", fontSize = 11.sp) },
                                    onClick = {
                                        contextMenuExpanded = false
                                        selectRoomTool(EditorTool.PAINT)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Save Selection as Pattern…", fontSize = 11.sp) },
                                    trailingIcon = { Text("$commandKeyLabel+P", fontSize = 11.sp) },
                                    onClick = {
                                        contextMenuExpanded = false
                                        showSavePatternDialog = true
                                    }
                                )
                                if ((layoutContext?.allStateIds?.size ?: 0) > 1) {
                                    DropdownMenuItem(
                                        text = { Text("Apply Selection to States…", fontSize = 11.sp) },
                                        onClick = {
                                            contextMenuExpanded = false
                                            applySelectionStateIds = emptySet()
                                            showApplySelectionDialog = true
                                        },
                                    )
                                }
                            }

                            // ─── Right-click tile properties panel (floating, non-modal) ──────
                            if (propsExpanded && editorState != null) {
                                val maxX = (canvasViewW - propsPanelSize.width).coerceAtLeast(0).toFloat()
                                val baseX = if (propsPanelOnLeft) 0f else maxX
                                // Keep a usable scroll area below the pinned header on shorter windows.
                                val maxY = (canvasViewH - 152f * density).coerceAtLeast(0f)
                                val panelX = (baseX + propsPanelDragOffset.x).coerceIn(0f, maxX)
                                val panelY = propsPanelDragOffset.y.coerceIn(0f, maxY)
                                TilePropertiesPanel(
                                    blockX = propsBlockX,
                                    blockY = propsBlockY,
                                    metatile = propsMetatile,
                                    initialBlockType = propsBlockType,
                                    initialBts = propsBts,
                                    initialBtsMixed = propsBtsMixed,
                                    selectionEndX = propsSelectionEndX,
                                    selectionEndY = propsSelectionEndY,
                                    selectionTileCount = propsSelectionTileCount,
                                    editorState = editorState,
                                    romParser = romParser,
                                    rooms = rooms,
                                    roomHeader = roomHeader,
                                    roomId = room.getRoomIdAsInt(),
                                    emulatorConnected = emulatorConnected,
                                    onMoveSamusHere = onMoveSamusHere,
                                    onWorkspaceChanged = onWorkspaceChanged,
                                    onNavigateToAsm = onNavigateToAsm,
                                    onNavigateToDoorArrival = onNavigateToDoorArrival,
                                    onNavigateToDoorSource = onNavigateToDoorSource,
                                    onNavigateToPlmPlacement = onNavigateToPlmPlacement,
                                    onNavigateToScrollCommands = onNavigateToScrollCommands,
                                    onNavigateToSaveSpawn = onNavigateToSaveSpawn,
                                    onNavigateToEnemyPlacement = onNavigateToEnemyPlacement,
                                    onDismiss = { propsExpanded = false; mapFocusReq.requestFocus() },
                                    onPlacementGuide = { placementGuide = it },
                                    onShotSwitchGuide = { switchGuide = it },
                                    onTilePixelsApplied = onTilePixelsApplied,
                                    showPlacementScope = !showItemsInRoomToolbar,
                                    onEditTilePixels = { shotSwitch, pressed ->
                                        openPixels(propsBlockX, propsBlockY, propsPanelOnLeft, shotSwitch, pressed)
                                    },
                                    onRoomSelected = onRoomSelected,
                                    onNavigateToBoss = onNavigateToBoss,
                                    onDrag = { delta ->
                                        val x = (baseX + propsPanelDragOffset.x).coerceIn(0f, maxX)
                                        val y = propsPanelDragOffset.y.coerceIn(0f, maxY)
                                        propsPanelDragOffset = Offset((x + delta.x).coerceIn(0f, maxX) - baseX,
                                            (y + delta.y).coerceIn(0f, maxY))
                                    },
                                    modifier = Modifier
                                        .onFocusChanged { tilePanelHasFocus = it.hasFocus }
                                        .focusGroup()
                                        .align(if (propsPanelOnLeft) Alignment.TopStart else Alignment.TopEnd)
                                        .offset { IntOffset((panelX - baseX).roundToInt(), panelY.roundToInt()) }
                                        .heightIn(max = ((canvasViewH - panelY) / density).dp)
                                        .onSizeChanged { propsPanelSize = it },
                                )
                            }

                            if (editorState != null && switchTool != null && switchTool.configuredSwitch == null) {
                                SwitchPlacementDialog(editorState, requireNotNull(switchTool.trigger),
                                    onGuide = { configuringGuide = it },
                                    onConfigured = { configured ->
                                        armedObject = switchTool.copy(trigger = configured.trigger, configuredSwitch = configured)
                                        propsExpanded = false
                                        inspectedEnemy = null
                                        editorState.postStatus("Click a tile to place the ${configured.trigger.label.lowercase()} switch. Esc cancels.")
                                        mapFocusReq.requestFocus()
                                    }) {
                                    armedObject = null
                                    mapFocusReq.requestFocus()
                                }
                            }
                            if (editorState != null) scrollDialog?.let { request ->
                                ScrollPlacementDialog(editorState, request.start, request.end) {
                                    scrollDialog = null
                                    mapFocusReq.requestFocus()
                                }
                            }
                            if (editorState != null) pixelDraft?.let { draft ->
                                key(draft) {
                                    RoomTilePixelEditor(draft, editorState, canvasViewport, onFocus = { pixelsHaveFocus = it },
                                        onApplied = onTilePixelsApplied, onClose = ::closePixels, modifier = Modifier.align(Alignment.TopStart))
                                }
                            }

                            if (editorState != null) {
                                val actor = inspectedEnemy?.takeIf { editorState.workingEnemies.getOrNull(it.index) == it.enemy }
                                if (actor != null) {
                                    RoomEnemyInspector(actor, editorState, romParser,
                                        onClose = {
                                            inspectedEnemy = null
                                            tilePanelHasFocus = false
                                            mapFocusReq.requestFocus()
                                        },
                                        onPlacementGuide = { placementGuide = it },
                                        modifier = Modifier
                                            .align(if (inspectEnemyOnLeft) Alignment.TopStart else Alignment.TopEnd)
                                            .zIndex(1f)
                                            .padding(8.dp)
                                            .heightIn(max = (canvasViewH / density).dp)
                                            .onFocusChanged { tilePanelHasFocus = it.hasFocus }
                                            .focusGroup(),
                                    )
                                }

                                val drag = enemyDrag
                                val ghostSpecies = drag?.species ?: armedEnemy
                                val point = if (drag != null) roomPointFromRoot(drag.positionInRoot) else placementPointer
                                val pixel = point?.let(::enemyPixel)
                                if (ghostSpecies != null && pixel != null) {
                                    RoomEnemyGhost(ghostSpecies, editorState, pixel, roomPixelScale,
                                        IntOffset(hScrollState.value, vScrollState.value), Modifier.matchParentSize())
                                }
                                val objectPlacement = objectDrag?.placement ?: armedObject
                                val movingObject = objectDrag
                                val objectPoint = if (movingObject != null) roomPointFromRoot(movingObject.positionInRoot) else placementPointer
                                val tile = objectPoint?.let(::objectTile)
                                if (objectPlacement != null && objectPlacement.action != PlacementAction.SWITCH && tile != null) {
                                    val start = scrollStart
                                    val snap = if (objectPlacement.action == PlacementAction.CAP)
                                        editorState.suggestedDoorCapPlacement(tile.x, tile.y, RomParser.doorCapDefFor(objectPlacement.plmId)?.direction)
                                    else null
                                    val anchor = snap?.let { IntOffset(it.anchorX, it.anchorY) } ?: tile
                                    RoomObjectGhost(objectPlacement, start ?: anchor, roomPixelScale * 16,
                                        IntOffset(hScrollState.value, vScrollState.value), Modifier.matchParentSize(),
                                        end = start?.scrollEnd(tile) ?: anchor)
                                }

                                if (showEnemyPicker) {
                                    RoomEnemyPicker(
                                        editorState, enemySearch, { enemySearch = it },
                                        onPick = { id ->
                                            armedObject = null
                                            armedEnemy = id
                                            editorState.postStatus("Click the room to place ${editorState.enemyDisplayName(id)}. Esc cancels.")
                                            mapFocusReq.requestFocus()
                                        },
                                        onClose = ::closeEnemyPicker,
                                        drag = RoomPlacementDrag(
                                            move = { id, root ->
                                                armedObject = null
                                                armedEnemy = null
                                                enemyDrag = RoomEnemyDrag(id, root)
                                            },
                                            drop = { id, root ->
                                                enemyDrag = null
                                                roomPointFromRoot(root)?.let { placeCanvasEnemy(id, it) }
                                            },
                                            cancel = { enemyDrag = null },
                                        ),
                                        dragging = drag != null,
                                        viewport = canvasViewport,
                                        position = enemyPickerPosition,
                                        modifier = Modifier.align(Alignment.TopStart)
                                            .onFocusChanged { enemyPickerHasFocus = it.hasFocus }
                                            .focusGroup(),
                                    )
                                }
                            }

                            // Short Charge Ruler — floating centered overlay
                            if (showShortChargeRuler) {
                                Box(modifier = Modifier.align(Alignment.Center)) {
                                    ShortChargeRuler(
                                        stutters = shortChargeStutters,
                                        selectedTaps = shortChargeTaps,
                                        zoomLevel = zoomLevel
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (romParser == null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Choose NEW to start a project or OPEN to return to one.")
                            if (onGettingStarted != null) {
                                OutlinedButton(onClick = onGettingStarted) { Text("Getting started in SMEDIT Help") }
                            }
                        }
                    } else Text("Select a room from the list", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    editorState?.pendingLayoutEditScope?.let { prompt ->
        AlertDialog(
            onDismissRequest = editorState::dismissPendingLayoutEditScope,
            title = { Text("Editing a shared layout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("These ${prompt.sharingStateCount} states share this layout")
                    Text(prompt.sharingStateNames.joinToString(), fontWeight = FontWeight.SemiBold)
                    if (editorState.doorStamp != null) {
                        Text(
                            "The frame and cap will appear in every state above. Make the layout unique to place the door only in this state. Any connection you add belongs to the room.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text("Choose Edit shared layout for platforms, floors and walls that belong in every state above.")
                        Text("Make unique… gives “${prompt.stateName}” its own copy of the entire layout.")
                        Text(
                            "The layout includes ${TileOverlay.LAYER1.label}, collision (BTS) and embedded ${TileOverlay.LAYER2.label}. " +
                                "Enemies, objects, effects and music stay separate.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        editorState.resolvePendingLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
                        mapFocusReq.requestFocus()
                    },
                ) { Text("Edit shared layout") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = editorState::dismissPendingLayoutEditScope) {
                        Text("Cancel")
                    }
                    TextButton(
                        onClick = {
                            editorState.resolvePendingLayoutEditScope(LayoutEditScope.THIS_STATE)
                            mapFocusReq.requestFocus()
                        },
                    ) { Text("Make unique…") }
                }
            },
        )
    }

    if (showMakeUniqueLayoutDialog && layoutContext != null && editorState != null && romParser != null) {
        AlertDialog(
            onDismissRequest = { showMakeUniqueLayoutDialog = false },
            title = { Text("Make layout unique?") },
            text = {
                Text(
                    "${layoutContext.stateName} currently shares its complete layout with " +
                        "${layoutContext.sharingStateCount - 1} other state" +
                        if (layoutContext.sharingStateCount == 2) {
                            ". A separate complete layout will be written only when it differs."
                        } else {
                            "s. A separate complete layout will be written only when it differs."
                        }
                )
            },
            confirmButton = {
                Button(onClick = {
                    editorState.makeCurrentLayoutUnique(romParser)
                    showMakeUniqueLayoutDialog = false
                    mapFocusReq.requestFocus()
                }) { Text("Make unique") }
            },
            dismissButton = {
                TextButton(onClick = { showMakeUniqueLayoutDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showCopyLayoutDialog && layoutContext != null && editorState != null && romParser != null) {
        AlertDialog(
            onDismissRequest = { showCopyLayoutDialog = false },
            title = { Text("Copy layout from state") },
            text = {
                Column(
                    modifier = Modifier.requiredSizeIn(maxHeight = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "Makes this state’s layout unique, then replaces its ${TileOverlay.LAYER1.label} tiles, collision, BTS, " +
                            "and compatible ${TileOverlay.LAYER2.label} tiles.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    layoutContext.allStateIds.zip(layoutContext.allStateNames)
                        .filter { (stateId, _) -> stateId != layoutContext.stateId }
                        .forEach { (stateId, stateName) ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    showCopyLayoutDialog = false
                                    editorState.copyLayoutFromState(stateId, romParser)
                                },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    stateName,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            }
                        }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCopyLayoutDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showApplySelectionDialog && layoutContext != null && editorState != null && romParser != null) {
        AlertDialog(
            onDismissRequest = { showApplySelectionDialog = false },
            title = { Text("Apply selection to states") },
            text = {
                Column(
                    modifier = Modifier.requiredSizeIn(maxHeight = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "Copies the selected ${if (editorState.activeRoomLayer == RoomEditLayer.LAYER2) TileOverlay.LAYER2.label else "${TileOverlay.LAYER1.label} and BTS"} " +
                            "tiles into unique layouts for the chosen states.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    layoutContext.allStateIds.zip(layoutContext.allStateNames)
                        .filter { (stateId, _) -> stateId != layoutContext.stateId }
                        .forEach { (stateId, stateName) ->
                            val checked = stateId in applySelectionStateIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        applySelectionStateIds = if (checked) {
                                            applySelectionStateIds - stateId
                                        } else {
                                            applySelectionStateIds + stateId
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.size(24.dp))
                                Text(stateName, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                }
            },
            confirmButton = {
                Button(
                    enabled = applySelectionStateIds.isNotEmpty(),
                    onClick = {
                        editorState.applySelectionToStates(applySelectionStateIds, romParser)
                        showApplySelectionDialog = false
                        mapFocusReq.requestFocus()
                    },
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showApplySelectionDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showShareLayoutDialog && layoutContext != null && editorState != null && romParser != null) {
        AlertDialog(
            onDismissRequest = { showShareLayoutDialog = false },
            title = { Text("Use another state’s layout") },
            text = {
                Column(
                    modifier = Modifier.requiredSizeIn(maxHeight = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "This replaces ${layoutContext.stateName}’s complete layout with the chosen state’s layout " +
                            "and links them. Future tile edits affect every state using that layout.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    layoutContext.allStateIds.zip(layoutContext.allStateNames)
                        .filter { (stateId, _) -> stateId != layoutContext.stateId }
                        .forEach { (stateId, stateName) ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    editorState.shareCurrentLayoutWithState(stateId, romParser)
                                    showShareLayoutDialog = false
                                    mapFocusReq.requestFocus()
                                },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    stateName,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            }
                        }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShareLayoutDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (pendingLayoutRevert != null && layoutContext != null && editorState != null && romParser != null) {
        val revertingShared = pendingLayoutRevert == LayoutEditScope.ALL_SHARING_STATES
        AlertDialog(
            onDismissRequest = { pendingLayoutRevert = null },
            title = { Text(if (revertingShared) "Revert shared layout edits?" else "Revert unique layout edits?") },
            text = {
                Text(
                    if (revertingShared) {
                        "This removes shared tile and collision edits from all ${layoutContext.sharingStateCount} linked states."
                    } else {
                        "This resets ${layoutContext.stateName}’s unique tile and collision edits to its ROM source."
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (revertingShared) {
                        editorState.revertSharedLayoutEdits(romParser)
                    } else {
                        editorState.revertCurrentStateLayoutEdits(romParser)
                    }
                    pendingLayoutRevert = null
                    mapFocusReq.requestFocus()
                }) { Text("Revert") }
            },
            dismissButton = {
                TextButton(onClick = { pendingLayoutRevert = null }) { Text("Cancel") }
            },
        )
    }
}


private data class SaveSpawnMarker(
    val x: Int,
    val y: Int,
    val label: String,
    val source: String,
)
