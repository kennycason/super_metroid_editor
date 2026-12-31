package com.supermetroid.editor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supermetroid.editor.data.CustomItemDef
import com.supermetroid.editor.rom.BossPoseScanner
import com.supermetroid.editor.rom.EnemySpriteGraphics
import com.supermetroid.editor.rom.EnemySpritemap
import com.supermetroid.editor.rom.LongBeamOrb
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RoomRenderData
import com.supermetroid.editor.rom.ShotGate
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.ShipSpritemap
import com.supermetroid.editor.rom.PirateSpritemap
import com.supermetroid.editor.rom.RoomBossPreview
import com.supermetroid.editor.rom.CrawlerSpritemap
import com.supermetroid.editor.rom.TourianStatueSprites
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/**
 * Assembles and caches enemy sprites from ROM data (OAM spritemaps + tile data + palette).
 * No bundled-image fallback: missing native data remains an explicit marker.
 *
 * Call [setRomParser] when a ROM is loaded to enable native rendering.
 * The cache is keyed by species ID hex string (e.g. "D47F").
 */
internal data class AnchoredEnemySprite(val image: BufferedImage, val originX: Int, val originY: Int) {
    fun leftAt(x: Int, flipped: Boolean): Int = x - if (flipped) image.width - originX else originX
}

internal object EnemySpriteCache {
    /** Cache key: "speciesHex" for default, "speciesHex:initParam" for directional variants. */
    private val cache = mutableMapOf<String, AnchoredEnemySprite?>()
    private var previewParser by mutableStateOf<RomParser?>(null)

    /** Set (or clear) the ROM parser. Clears the cache so sprites are re-assembled. */
    fun setRomParser(rp: RomParser?) {
        if (rp !== previewParser) {
            cache.clear()
            previewParser = rp
        }
    }

    /** Get the default sprite for a species (no direction). */
    fun get(hexId: String): BufferedImage? = preview(hexId, 0)?.image

    /**
     * Get a direction-aware sprite for a species + initParam.
     * If initParam selects a valid direction from the species' direction table,
     * a different spritemap is rendered (e.g. left-facing vs right-facing).
     * Falls back to the default sprite if no direction table exists.
     */
    fun get(hexId: String, initParam: Int): BufferedImage? = preview(hexId, initParam)?.image

    private fun preview(hexId: String, initParam: Int): AnchoredEnemySprite? {
        val key = if (initParam == 0) hexId else "$hexId:$initParam"
        return cache.getOrPut(key) {
            val id = hexId.toIntOrNull(16) ?: return@getOrPut null
            assembleFromRom(id, initParam) ?: if (initParam != 0) preview(hexId, 0) else null
        }
    }

    fun scriptedStart(enemy: RomParser.EnemyEntry) = previewParser?.let { RoomActor.byId[enemy.id]?.forcedStart(enemy, it) }

    fun getPreview(row: EnemyPlacementRow) = getPreview(
        row.enemy, row.individualDragonPart, row.individualKihunterPart, row.individualEvirPart,
        row.individualPuuPart, row.individualEyePart, row.eye, row.individualBangPart,
        row.babies, row.individualMotherTurtle, row.formation,
    )

    fun getPreview(enemy: RomParser.EnemyEntry, individualDragonPart: Boolean = false,
        individualKihunterPart: Boolean = false, individualEvirPart: Boolean = false, individualPuuPart: Boolean = false,
        individualEyePart: Boolean = false, eye: RomParser.EnemyEntry? = null, individualBangPart: Boolean = false,
        turtleBabies: List<RomParser.EnemyEntry>? = null, individualMotherTurtle: Boolean = false,
        formation: EnemyFormation? = null): AnchoredEnemySprite? {
        val parser = previewParser ?: return null
        val hexId = enemy.id.toString(16).uppercase().padStart(4, '0')
        if (formation == EnemyFormation.SHAKTOOL) return cache.getOrPut("shaktool:group") {
            EnemySpritemap(parser).renderShaktoolInitial()?.let(::assembledSpriteToImage)
        }
        if (formation == EnemyFormation.SHIP) return cache.getOrPut("ship:landed") {
            ShipSpritemap(parser).renderLanded()?.let(::assembledSpriteToImage)
        }
        if (enemy.id == TurtleFamily.MOTHER && !individualMotherTurtle) {
            val babies = turtleBabies ?: EnemyFormation.TURTLES.members(enemy).drop(1)
            TurtleFamily.poses(enemy, babies, parser)?.let { poses ->
                return cache.getOrPut("turtles:$poses") {
                    previewParser?.let { EnemySpritemap(it).renderTurtleFamilyInitial(poses) }?.let(::assembledSpriteToImage)
                }
            }
        }
        if (enemy.id == TourianStatueSprites.SPECIES) {
            return cache.getOrPut("g4:objects") {
                previewParser?.let { TourianStatueSprites(it).renderObjects() }?.let(::assembledSpriteToImage)
            }
        }
        if (enemy.id == ShipSpritemap.TOP_SPECIES || enemy.id == ShipSpritemap.BOTTOM_SPECIES) {
            val pad = enemy.id == ShipSpritemap.BOTTOM_SPECIES && enemy.extra3 != 0
            return cache.getOrPut("ship:$hexId:$pad") {
                previewParser?.let { ShipSpritemap(it).renderPart(enemy.id, entrancePad = pad) }
                    ?.let(::assembledSpriteToImage)
            }
        }
        if (PirateSpritemap.supports(enemy.id)) {
            val sprite = cache.getOrPut("pirate:$hexId:${enemy.extra2 and 1}") {
                previewParser?.let { PirateSpritemap(it).renderInitial(enemy.id, enemy.extra2) }
                    ?.let(::assembledSpriteToImage)
            }
            if (enemy.id in NinjaPirateArena.species) {
                val start = NinjaPirateArena.posts(enemy, parser)?.start ?: return sprite
                return sprite?.copy(originX = sprite.originX - (start - enemy.x))
            }
            return sprite
        }
        if (enemy.id in CrawlerSpritemap.SPECIES) {
            return cache.getOrPut("crawler:$hexId:${enemy.initParam and 3}") {
                previewParser?.let { CrawlerSpritemap(it).renderInitial(enemy.id, enemy.initParam) }?.let(::assembledSpriteToImage)
            }
        }
        if (enemy.id in KihunterPlacement.bodies) {
            val winged = !individualKihunterPart && KihunterPlacement.form(enemy) == 0
            return cache.getOrPut("kihunter:$hexId:$winged") {
                previewParser?.let { EnemySpritemap(it).renderKihunterInitial(enemy.id, winged) }?.let(::assembledSpriteToImage)
            }
        }
        if (enemy.id == EvirFlight.BODY && enemy.extra2 == 0) {
            return cache.getOrPut("evir:${!individualEvirPart}") {
                previewParser?.let { EnemySpritemap(it).renderEvirInitial(complete = !individualEvirPart) }?.let(::assembledSpriteToImage)
            }
        }
        if (enemy.id == PuuRise.SPECIES && enemy.extra2 != 0 && !individualPuuPart) {
            return cache.getOrPut("puu:pair") {
                previewParser?.let { EnemySpritemap(it).renderPuuInitial() }?.let(::assembledSpriteToImage)
            }
        }
        if (enemy.id == BangChase.SPECIES && enemy.extra2 == BangChase.CORE && !individualBangPart) {
            return cache.getOrPut("bang:initial") {
                previewParser?.let { EnemySpritemap(it).renderBangInitial() }?.let(::assembledSpriteToImage)
            }
        }
        if (enemy.id == EyeWatcher.SPECIES && EyeWatcher.supportedMount(enemy) && !individualEyePart) {
            val mount = EyeWatcher.mount(enemy)
            val facing = (eye ?: EyeWatcher.eyeFor(enemy)).extra2 and 1
            return cache.getOrPut("eye:$mount:$facing") {
                previewParser?.let { EnemySpritemap(it).renderEyeInitial(mount, facing != 0) }?.let(::assembledSpriteToImage)
            }
        }
        val profile = enemyPlacementProfile(enemy.id)
        val record = if (individualDragonPart && enemy.id == EnemyFormation.DRAGON.id) {
            if (enemy.extra2 == 0) 0xA2E59B else 0xA2E5A1
        } else profile?.initialPoseRecord(enemy, parser) ?: return preview(hexId, enemy.initParam)
        val sprite = cache.getOrPut("placement:$hexId:$record") {
            previewParser?.let {
                val maps = EnemySpritemap(it)
                if (profile?.extendedPose == true) maps.renderInitialExtendedRecord(enemy.id, record)
                else maps.renderInitialOamRecord(enemy.id, record)
            }?.let(::assembledSpriteToImage)
        }
        if (enemy.id == EyeWatcher.SPECIES && EyeWatcher.supportedMount(enemy)) {
            return sprite?.copy(originX = sprite.originX + when (EyeWatcher.mount(enemy)) { 0 -> 8; 1 -> -8; else -> 0 },
                originY = sprite.originY + when (EyeWatcher.mount(enemy)) { 2 -> 8; 3 -> -8; else -> 0 })
        }
        if (enemy.id == 0xD6BF) {
            val offset = FirefleaFlight.offset(enemy, parser) ?: return sprite
            return sprite?.copy(originX = sprite.originX - offset.x, originY = sprite.originY - offset.y)
        }
        if (enemy.id == PuromiArc.SPECIES) {
            val offset = PuromiArc.offset(enemy, parser) ?: return sprite
            return sprite?.copy(originX = sprite.originX - offset.x, originY = sprite.originY - offset.y)
        }
        return sprite
    }

    private fun assembleFromRom(speciesId: Int, initParam: Int): AnchoredEnemySprite? {
        val rp = previewParser ?: return null
        if (speciesId in RoomBossPreview.SPECIES) return RoomBossPreview(rp).render(speciesId)?.let(::assembledSpriteToImage)

        // Load tile data and palette from ROM
        val tileData = EnemySpriteGraphics.loadEnemyTileData(rp, speciesId)
        val previewTileSource = EnemySpriteGraphics.loadEnemyPreviewTileSource(rp, speciesId, tileData)
        val td = previewTileSource?.bytes ?: return null
        val paletteSource = EnemySpriteGraphics.loadEnemyPreviewPaletteSource(rp, speciesId)
        val palette = paletteSource?.colors ?: return null

        // Boss special rendering (Torizos)
        if (BossPoseScanner.usesSpecialAssembledPreview(speciesId)) {
            val renderTd = EnemySpriteGraphics.loadEnemyRenderTileData(rp, speciesId, td) ?: td
            val scanner = BossPoseScanner(rp)
            val pose = scanner.scanPoses(speciesId, minEntries = 3).firstOrNull() ?: return null
            val assembled = scanner.renderPose(pose, renderTd, palette) ?: return null
            return assembledSpriteToImage(assembled)
        }

        // Standard OAM spritemap rendering
        val smap = EnemySpritemap(rp)
        smap.renderSpecialEnemyPreview(speciesId, td, palette)?.let {
            return assembledSpriteToImage(it)
        }

        // Try initParam-specific direction if non-zero
        val renderTd = EnemySpriteGraphics.loadStandardOamRenderTileData(rp, speciesId, td) ?: td
        if (initParam != 0) {
            val dirSmap = smap.findSpritemapForInitParam(speciesId, initParam)
            if (dirSmap != null) {
                val assembled = smap.renderSpritemap(dirSmap, renderTd, palette)
                if (assembled != null && isValidSprite(assembled)) {
                    return assembledSpriteToImage(assembled)
                }
            }
        }

        smap.findDefaultSpritemap(speciesId)?.let { map ->
            smap.renderSpritemap(map, renderTd, palette)?.takeIf(::isValidSprite)?.let {
                return assembledSpriteToImage(it)
            }
        }
        // Some init functions expose extended maps that the plain default-map scanner cannot render.
        return smap.findAnimationFrames(speciesId).firstNotNullOfOrNull { frame ->
            smap.renderRenderableFrame(frame.renderableFrame, renderTd, palette)
                ?.takeIf { sprite -> sprite.pixels.any { it ushr 24 != 0 } }?.let(::assembledSpriteToImage)
        }
    }

    private fun isValidSprite(sprite: EnemySpritemap.AssembledSprite): Boolean {
        if (sprite.pixels.none { it ushr 24 != 0 }) return false
        val totalPixels = sprite.width * sprite.height
        if (totalPixels <= 64) return true
        val nonTransparent = sprite.pixels.count { (it ushr 24) > 0 }
        return nonTransparent >= totalPixels * 5 / 100
    }

    private fun assembledSpriteToImage(sprite: EnemySpritemap.AssembledSprite): AnchoredEnemySprite {
        val img = BufferedImage(sprite.width, sprite.height, BufferedImage.TYPE_INT_ARGB)
        img.setRGB(0, 0, sprite.width, sprite.height, sprite.pixels, 0, sprite.width)
        return AnchoredEnemySprite(img, sprite.originX, sprite.originY)
    }

}

internal object ItemSpriteSheetCache {
    private var sheet: BufferedImage? = null
    private var loaded = false

    fun get(): BufferedImage? {
        if (!loaded) {
            loaded = true
            sheet = ItemSpriteSheetCache::class.java.getResourceAsStream("/item_sprites.png")
                ?.use { ImageIO.read(it) }
        }
        return sheet
    }
}

internal data class RoomItemSpriteCoord(val x: Int, val y: Int)

internal fun scrollPlmMarkerLabel(plmId: Int): String? = when (plmId) {
    0xB703 -> "S"
    0xB63B -> "→"
    0xB647 -> "↑"
    0xB63F -> "←"
    0xB643 -> "↓"
    else -> null
}

internal data class ItemOverlayDef(
    val name: String,
    val shortLabel: String,
    val sprite: RoomItemSpriteCoord?,
    val iconColor: Int? = null,
    val pickupGraphics: List<Int>? = null,
)

internal fun longBeamOrbImage(color: Int): BufferedImage = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
    setRGB(0, 0, 16, 16, LongBeamOrb.iconArgb(color), 0, 16)
}

internal val ROOM_ITEM_SPRITE_COORDS = mapOf(
    "Morph Ball" to RoomItemSpriteCoord(0, 0),
    "Bomb" to RoomItemSpriteCoord(32, 0),
    "Energy Tank" to RoomItemSpriteCoord(64, 0),
    "Missile" to RoomItemSpriteCoord(0, 16),
    "Super Missile" to RoomItemSpriteCoord(32, 16),
    "Power Bomb" to RoomItemSpriteCoord(64, 16),
    "Reserve Tank" to RoomItemSpriteCoord(96, 16),
    "Hi-Jump Boots" to RoomItemSpriteCoord(0, 32),
    "Speed Booster" to RoomItemSpriteCoord(32, 32),
    "Grapple Beam" to RoomItemSpriteCoord(64, 32),
    "X-Ray Scope" to RoomItemSpriteCoord(96, 32),
    "Spring Ball" to RoomItemSpriteCoord(0, 48),
    "Space Jump" to RoomItemSpriteCoord(32, 48),
    "Screw Attack" to RoomItemSpriteCoord(64, 48),
    "Charge Beam" to RoomItemSpriteCoord(96, 48),
    "Spazer" to RoomItemSpriteCoord(0, 64),
    "Wave Beam" to RoomItemSpriteCoord(32, 64),
    "Ice Beam" to RoomItemSpriteCoord(64, 64),
    "Plasma Beam" to RoomItemSpriteCoord(96, 64),
    "Varia Suit" to RoomItemSpriteCoord(0, 80),
    "Gravity Suit" to RoomItemSpriteCoord(32, 80),
)

internal fun buildItemOverlayDefs(customItems: List<CustomItemDef>): Map<Int, ItemOverlayDef> = buildMap {
    for (item in RomParser.ITEM_DEFS) {
        val def = ItemOverlayDef(
            name = item.name,
            shortLabel = item.shortLabel,
            sprite = ROOM_ITEM_SPRITE_COORDS[item.name],
        )
        put(item.chozoId, def)
        put(item.visibleId, def)
        put(item.hiddenId, def)
    }
    for (item in customItems) {
        val def = ItemOverlayDef(
            name = item.name,
            shortLabel = item.shortLabel,
            sprite = RoomItemSpriteCoord(item.iconX, item.iconY),
            iconColor = item.longBeamOrbColor,
            pickupGraphics = item.pickupGraphics,
        )
        item.chozoPlmId?.let { put(it, def) }
        item.visiblePlmId?.let { put(it, def) }
        item.hiddenPlmId?.let { put(it, def) }
    }
}

/** Keep the PLM badge visually aligned with the cap color rendered in the room. */
internal fun doorCapOverlayBorderColor(plmId: Int): java.awt.Color? =
    RomParser.doorCapColor(plmId)?.let { java.awt.Color(it, true) }

internal const val SCREEN_PX = 16 * 16  // 256 — one screen in pixels

internal fun hiddenRoomEnemyCompanions(enemies: List<RomParser.EnemyEntry>): Set<Int> =
    enemies.flatMap { RoomBossPreview.COMPANIONS[it.id].orEmpty() }.toSet()

/** These rooms initially select an empty boss-dead state. Supply only a non-editable overlay portrait. */
internal fun roomEnemyPreviewEntries(enemies: List<RomParser.EnemyEntry>, roomId: Int?): List<RomParser.EnemyEntry> {
    val species = when (roomId) { 0xCD13 -> 0xE4BF; 0xDA60 -> 0xDE3F; else -> return enemies }
    if (enemies.any { it.id == species }) return enemies
    val portrait = RomParser.EnemyEntry(species, 0, 0, 0, 0)
    return if (EnemySpriteCache.getPreview(portrait) != null) enemies + portrait else enemies
}

/** Only the preview moves; stored population coordinates and export data are untouched. */
internal fun roomEnemyDisplayPosition(enemy: RomParser.EnemyEntry, width: Int, height: Int, preview: AnchoredEnemySprite?): Pair<Int, Int> {
    EnemySpriteCache.scriptedStart(enemy)?.let {
        if (it.x in 0 until width && it.y in 0 until height) return it.x to it.y
    }
    if (enemy.id !in RoomBossPreview.SPECIES || preview == null) return enemy.x to enemy.y
    val image = preview.image
    val left = enemy.x - preview.originX
    val top = enemy.y - preview.originY
    val outside = enemy.x <= 0 || enemy.y <= 0 || enemy.x >= width || enemy.y >= height ||
        left + image.width <= 0 || top + image.height <= 0 || left >= width || top >= height
    val position = if (outside) (width / 2 + preview.originX - image.width / 2) to (height / 2 + preview.originY - image.height / 2)
        else enemy.x to enemy.y
    return when (enemy.id) {
        0xE2BF -> position.first to position.second + 48
        0xEEFF -> position.first to position.second - 16
        // Its init spawn is a statue position on the left; the active pose falls from the right door.
        0xEF7F -> (width - 80).coerceAtLeast(width / 2) to position.second - 16
        else -> position
    }
}

/** Pirates and movement-profile sprites already contain their placed orientation in the OAM. */
internal fun shouldFlipEnemySprite(enemy: RomParser.EnemyEntry): Boolean =
    !PirateSpritemap.supports(enemy.id) && enemyFacingFieldInfo(enemy.id)?.isFacingRight(enemy) == false

internal fun drawSpeedBoosterOverlay(g2: java.awt.Graphics2D, x: Int, y: Int, size: Int, color: java.awt.Color) {
    // Background
    g2.color = java.awt.Color(0, 0, 0, 200)
    g2.fillRect(x, y, size, size)

    // Arrow: right-pointing chevron like the speed booster icon
    val m = size / 8f  // unit
    val cx = x + size / 2f
    val cy = y + size / 2f

    // Double chevron arrow (two >>)
    val arrowXs1 = floatArrayOf(cx - 2 * m, cx, cx - 2 * m)
    val arrowYs1 = floatArrayOf(cy - 3 * m, cy, cy + 3 * m)
    val arrowXs2 = floatArrayOf(cx + 0.5f * m, cx + 2.5f * m, cx + 0.5f * m)
    val arrowYs2 = floatArrayOf(cy - 3 * m, cy, cy + 3 * m)

    g2.stroke = java.awt.BasicStroke(1.5f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND)
    g2.color = color
    g2.drawPolyline(arrowXs1.map { it.toInt() }.toIntArray(), arrowYs1.map { it.toInt() }.toIntArray(), 3)
    g2.drawPolyline(arrowXs2.map { it.toInt() }.toIntArray(), arrowYs2.map { it.toInt() }.toIntArray(), 3)

    // Colored border
    g2.stroke = java.awt.BasicStroke(1f)
    g2.drawRect(x, y, size - 1, size - 1)
}

private fun crispSlopeStroke(g2: java.awt.Graphics2D): java.awt.BasicStroke {
    val scale = kotlin.math.abs(g2.transform.scaleX).toFloat().coerceAtLeast(0.01f)
    val pixels = if (16 * scale >= 10f) 2f else 1f
    return java.awt.BasicStroke(pixels / scale, java.awt.BasicStroke.CAP_BUTT, java.awt.BasicStroke.JOIN_MITER)
}

/**
 * Draw the actual collision profile for a slope tile, matching SMILE's overlay style.
 *
 * Uses the ROM height table to draw the exact solid area polygon per tile.
 * BTS bit 6 (0x40) is the collision engine's X-flip flag ($94:87C0).
 * BTS bit 7 (0x80) selects ceiling vs floor.
 * Shapes with all-zero heights (passthrough/air slopes) draw an orange square.
 */
internal fun drawSlopeOverlay(g2: java.awt.Graphics2D, px: Int, py: Int, bts: Int, color: java.awt.Color,
    crisp: Boolean = false) {
    val s = 16
    val shape = bts and 0x1F
    val isCeiling = (bts and 0x80) != 0
    val xFlip = (bts and 0x40) != 0
    val bg = java.awt.Color(color.red, color.green, color.blue, if (crisp) 40 else 80)
    val border = java.awt.Color(color.red, color.green, color.blue, if (crisp) 100 else 200)
    val stroke = if (crisp) crispSlopeStroke(g2) else java.awt.BasicStroke(1.5f)
    if (crisp) g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

    val heights = SLOPE_HEIGHTS[shape]
    if (heights.all { it == 0 }) {
        g2.color = bg
        g2.fillRect(px, py, s, s)
        g2.color = border
        g2.stroke = stroke
        g2.drawRect(px, py, s, s)
        g2.stroke = java.awt.BasicStroke(1f)
        return
    }

    val xPts = mutableListOf<Int>()
    val yPts = mutableListOf<Int>()

    // Build the height profile for each pixel column
    val profile = IntArray(s) { screenX ->
        val col = if (xFlip) screenX else (s - 1 - screenX)
        heights[col].coerceIn(0, s)
    }

    if (!isCeiling) {
        // Find first and last column with height > 0 to avoid baseline overshoot
        val first = profile.indexOfFirst { it > 0 }.takeIf { it >= 0 } ?: 0
        val last = profile.indexOfLast { it > 0 }.takeIf { it >= 0 } ?: (s - 1)
        xPts.add(px + first); yPts.add(py + s)
        for (screenX in first..last) {
            xPts.add(px + screenX); yPts.add(py + s - profile[screenX])
        }
        xPts.add(px + last); yPts.add(py + s)
    } else {
        val first = profile.indexOfFirst { it > 0 }.takeIf { it >= 0 } ?: 0
        val last = profile.indexOfLast { it > 0 }.takeIf { it >= 0 } ?: (s - 1)
        xPts.add(px + first); yPts.add(py)
        for (screenX in first..last) {
            xPts.add(px + screenX); yPts.add(py + profile[screenX])
        }
        xPts.add(px + last); yPts.add(py)
    }

    g2.color = bg
    g2.fillPolygon(xPts.toIntArray(), yPts.toIntArray(), xPts.size)
    g2.color = border
    g2.stroke = stroke
    g2.drawPolygon(xPts.toIntArray(), yPts.toIntArray(), xPts.size)
    g2.stroke = java.awt.BasicStroke(1f)
}

internal fun isFlatSurfaceBlock(blockType: Int, bts: Int): Boolean {
    return blockType == 0x8 || (blockType == 0xE && bts == 0x00)
}

internal fun drawFlatSurfaceOverlay(g2: java.awt.Graphics2D, data: RoomRenderData, color: java.awt.Color,
    annotations: MutableList<RoomAnnotation>? = null) {
    val blocksWide = data.blocksWide
    val blocksTall = data.blocksTall
    if (blocksWide == 0 || blocksTall == 0 || data.blockTypes.isEmpty()) return

    fun hasFlatSurfaceAt(x: Int, y: Int): Boolean {
        if (x !in 0 until blocksWide || y !in 0 until blocksTall) return false
        val idx = y * blocksWide + x
        val bts = if (idx < data.btsData.size) data.btsData[idx].toInt() and 0xFF else 0
        return idx < data.blockTypes.size && isFlatSurfaceBlock(data.blockTypes[idx], bts)
    }

    val lineColor = java.awt.Color(color.red, color.green, color.blue, if (annotations != null) 110 else 220)
    val oldStroke = g2.stroke
    g2.color = lineColor
    g2.stroke = java.awt.BasicStroke(1.5f, java.awt.BasicStroke.CAP_SQUARE, java.awt.BasicStroke.JOIN_MITER)
    // Cache vector edges in screen-sized chunks. Panning only paints visible chunks,
    // and joining their segments in one path avoids dark overlaps at tile boundaries.
    val paths = if (annotations != null) mutableMapOf<Pair<Int, Int>, java.awt.geom.Path2D.Float>() else null
    fun edge(x1: Int, y1: Int, x2: Int, y2: Int) {
        if (paths == null) g2.drawLine(x1, y1, x2, y2)
        else paths.getOrPut(minOf(x1, x2) / SCREEN_PX to minOf(y1, y2) / SCREEN_PX) { java.awt.geom.Path2D.Float() }.apply {
            moveTo(x1.toFloat(), y1.toFloat())
            lineTo(x2.toFloat(), y2.toFloat())
        }
    }

    for (by in 0 until blocksTall) {
        for (bx in 0 until blocksWide) {
            if (!hasFlatSurfaceAt(bx, by)) continue

            val px = bx * 16
            val py = by * 16
            val right = px + 16
            val bottom = py + 16

            if (by > 0 && !hasFlatSurfaceAt(bx, by - 1)) edge(px, py, right, py)
            if (by < blocksTall - 1 && !hasFlatSurfaceAt(bx, by + 1)) edge(px, bottom, right, bottom)
            if (bx > 0 && !hasFlatSurfaceAt(bx - 1, by)) edge(px, py, px, bottom)
            if (bx < blocksWide - 1 && !hasFlatSurfaceAt(bx + 1, by)) edge(right, py, right, bottom)
        }
    }
    if (paths != null && annotations != null) {
        for (path in paths.values) {
            paintRoomAnnotation(g2, annotations, path.bounds.apply { grow(2, 2) }) { target ->
                target.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
                target.color = lineColor
                target.stroke = crispSlopeStroke(target)
                target.draw(path)
            }
        }
    }

    g2.stroke = oldStroke
}

/** Native-resolution image for export, or a canvas base with separately collected display annotations. */
internal fun buildCompositeImage(
    data: RoomRenderData,
    activeOverlays: Set<TileOverlay>,
    showGrid: Boolean,
    scrollData: IntArray? = null,
    roomWidthScreens: Int = 0,
    roomHeightScreens: Int = 0,
    layer3Pixels: IntArray? = null,
    layer3Width: Int = 256,
    layer3Height: Int = 264,
    layer2Pixels: IntArray? = null,
    customItems: List<CustomItemDef> = emptyList(),
    customEnemyNames: Map<Int, String> = emptyMap(),
    showItemNames: Boolean = true,
    showMetaNames: Boolean = true,
    highlightItems: Boolean = true,
    showEnemyNames: Boolean = true,
    showFlatSlopeSurfaces: Boolean = true,
    roomId: Int? = null,
    showLayer1: Boolean = true,
    overflowEnemySpecies: Set<Int> = emptySet(),
    annotations: MutableList<RoomAnnotation>? = null,
    switchLabel: RomParser.PlmEntry? = null,
): BufferedImage {
    val img = BufferedImage(data.width, data.height, BufferedImage.TYPE_INT_ARGB)

    val lightenLayer1 = showLayer1 && TileOverlay.LIGHTEN in activeOverlays
    val background = layer2Pixels?.takeIf { TileOverlay.LAYER2 in activeOverlays && it.size == data.pixels.size }
    val pixels = if (showLayer1 && !lightenLayer1 && background == null) {
        data.pixels
    } else {
        IntArray(data.pixels.size) { i ->
            val foreground = if (showLayer1) data.pixels[i] else RomConstants.ROM_BG_COLOR
            val layer2 = background?.get(i) ?: 0
            when {
                foreground == RomConstants.ROM_BG_COLOR && layer2 != 0 -> layer2
                lightenLayer1 -> {
                    val r = minOf(((foreground shr 16) and 0xFF) * 3, 255)
                    val g = minOf(((foreground shr 8) and 0xFF) * 3, 255)
                    val b = minOf((foreground and 0xFF) * 3, 255)
                    (foreground and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
                }
                else -> foreground
            }
        }
    }
    img.setRGB(0, 0, data.width, data.height, pixels, 0, data.width)

    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF)

    // Layer 3 overlay: tile the L3 image across the room
    if (activeOverlays.contains(TileOverlay.LAYER3) && layer3Pixels != null && layer3Width > 0 && layer3Height > 0) {
        val l3Img = BufferedImage(layer3Width, layer3Height, BufferedImage.TYPE_INT_ARGB)
        l3Img.setRGB(0, 0, layer3Width, layer3Height, layer3Pixels, 0, layer3Width)
        val oldComposite = g.composite
        g.composite = java.awt.AlphaComposite.SrcOver
        for (ty in 0 until data.height step layer3Height) {
            for (tx in 0 until data.width step layer3Width) {
                g.drawImage(l3Img, tx, ty, null)
            }
        }
        g.composite = oldComposite
    }

    // Draw per-screen scroll color overlay
    if (activeOverlays.contains(TileOverlay.SCROLLS) && scrollData != null && roomWidthScreens > 0) {
        val scrollColors = arrayOf(
            java.awt.Color(200, 40, 40, 40),   // Red (hidden)
            java.awt.Color(40, 80, 200, 40),    // Blue (explorable)
            java.awt.Color(40, 160, 50, 40),    // Green (open with lower vertical clamp)
        )
        val scrollBorderColors = arrayOf(
            java.awt.Color(200, 40, 40, 120),
            java.awt.Color(40, 80, 200, 120),
            java.awt.Color(40, 160, 50, 120),
        )
        val g2 = g as java.awt.Graphics2D
        for (sy in 0 until roomHeightScreens) {
            for (sx in 0 until roomWidthScreens) {
                val idx = sy * roomWidthScreens + sx
                val scrollVal = scrollData.getOrElse(idx) { 0x01 }.coerceIn(0, 2)
                val px = sx * SCREEN_PX
                val py = sy * SCREEN_PX
                g2.color = scrollColors[scrollVal]
                g2.fillRect(px, py, SCREEN_PX, SCREEN_PX)
                g2.color = scrollBorderColors[scrollVal]
                g2.stroke = java.awt.BasicStroke(2f)
                g2.drawRect(px + 1, py + 1, SCREEN_PX - 3, SCREEN_PX - 3)
                g2.stroke = java.awt.BasicStroke(1f)
            }
        }
    }

    // Draw room screen boundaries without coupling them to coordinate labels.
    if (showGrid) {
        g.color = java.awt.Color(255, 255, 255, 0x30)
        var x = 0
        while (x <= data.width) {
            g.drawLine(x, 0, x, data.height)
            x += SCREEN_PX
        }
        var y = 0
        while (y <= data.height) {
            g.drawLine(0, y, data.width, y)
            y += SCREEN_PX
        }
    }

    // Draw one-based screen coordinates independently of the grid. Screen (1, 1) is top-left.
    if (activeOverlays.contains(TileOverlay.SCREEN_COORDINATES)) {
        val g2 = g as java.awt.Graphics2D
        g2.font = java.awt.Font("SansSerif", java.awt.Font.BOLD, 12)
        for (screenY in 0 until roomHeightScreens) {
            for (screenX in 0 until roomWidthScreens) {
                val label = oneBasedRoomCoordinate(screenX, screenY)
                val labelX = screenX * SCREEN_PX + 6
                val labelY = screenY * SCREEN_PX + 17
                val width = g2.fontMetrics.stringWidth(label) + 8
                if (annotations != null) {
                    paintQuietRoomName(g2, annotations, label, labelX + width / 2, screenY * SCREEN_PX + 6,
                        data.width, data.height, fontSize = 8f)
                    continue
                }
                paintRoomAnnotation(g2, annotations, java.awt.Rectangle(labelX - 4, labelY - 14, width + 2, 19)) { ag ->
                    ag.color = java.awt.Color(0, 0, 0, 140)
                    ag.fillRoundRect(labelX - 3, labelY - 13, width, 17, 5, 5)
                    ag.color = java.awt.Color(255, 255, 255, 190)
                    ag.drawString(label, labelX, labelY)
                }
            }
        }
    }

    if (activeOverlays.isEmpty()) {
        g.dispose()
        return img
    }

    val blocksWide = data.blocksWide
    val blocksTall = data.blocksTall

    if (blocksWide == 0 || blocksTall == 0 || data.blockTypes.isEmpty()) {
        g.dispose()
        return img
    }
    val btsData = data.btsData
    val slopeWarningTiles = data.terrainWarnings
        .filter { it.kind == com.supermetroid.editor.rom.TerrainWarningKind.SLOPE_STEP }
        .map { it.y * blocksWide + it.x }.toSet()
    if (showFlatSlopeSurfaces && activeOverlays.contains(TileOverlay.SLOPE)) {
        val slopeOverlay = TileOverlay.SLOPE
        val flatColor = java.awt.Color(
            ((slopeOverlay.color shr 16) and 0xFF).toInt(),
            ((slopeOverlay.color shr 8) and 0xFF).toInt(),
            (slopeOverlay.color and 0xFF).toInt(),
            ((slopeOverlay.color shr 24) and 0xFF).toInt(),
        )
        val flatGraphics = g as java.awt.Graphics2D
        flatGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        drawFlatSurfaceOverlay(flatGraphics, data, flatColor, annotations)
    }

    val extensions = BlockExtensionResolver(data)
    val showUnresolvedExtensions = activeOverlays.any { it in BLOCK_METADATA_OVERLAYS }
    for (by in 0 until blocksTall) {
        for (bx in 0 until blocksWide) {
            val idx = by * blocksWide + bx
            if (idx >= data.blockTypes.size) continue
            val blockType = data.blockTypes[idx]
            val bts = btsData.getOrNull(idx)?.toInt()?.and(0xFF) ?: 0
            val px = bx * 16
            val py = by * 16
            val isExtension = blockType == 0x5 || blockType == 0xD
            // Door-cap PLMs own the direct shot-door badge; their extension tiles still need arrows.
            if (blockType == 0xC && shotBlockCategory(bts) == ShotCategory.DOOR) continue
            val source = if (isExtension) extensions.sourceIndex(idx) else idx
            val overlay = source?.let { blockMetadataOverlay(data.blockTypes[it], btsData.getOrNull(it)?.toInt()?.and(0xFF) ?: 0) }
            if (overlay != null && overlay !in activeOverlays) continue
            if (overlay == null && (!isExtension || !showUnresolvedExtensions)) continue
            val color = overlay?.let { java.awt.Color(it.color.toInt(), true) } ?: java.awt.Color(0xB0, 0xB8, 0xC4, 200)
            val g2 = g as java.awt.Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            if (annotations != null && (isExtension || overlay != TileOverlay.SLOPE)) {
                paintCompactRoomMarker(g2, annotations, px + 15 - ROOM_METADATA_MARKER_SIZE,
                    py + 15 - ROOM_METADATA_MARKER_SIZE, color,
                    label = overlay?.let { compactMetadataLabel(it, bts) }.orEmpty(),
                    arrow = if (isExtension) blockExtensionArrow(blockType, bts, source != null) else null,
                    speed = !isExtension && overlay == TileOverlay.SPEED)
                continue
            }
            g2.font = java.awt.Font("SansSerif", java.awt.Font.BOLD, 7)
            val iconSize = 8
            val iconX = px + 16 - iconSize
            val iconY = py + 16 - iconSize
            if (isExtension) {
                val arrow = blockExtensionArrow(blockType, bts, source != null)
                val markerSize = 10
                val markerX = px + 16 - markerSize
                val markerY = py + 16 - markerSize
                paintRoomAnnotation(g2, annotations, java.awt.Rectangle(markerX - 1, markerY - 1, markerSize + 2, markerSize + 2)) { ag ->
                    ag.color = java.awt.Color(0, 0, 0, 210)
                    ag.fillRect(markerX, markerY, markerSize, markerSize)
                    ag.color = color
                    ag.drawRect(markerX, markerY, markerSize - 1, markerSize - 1)
                    drawMetadataArrow(ag, markerX + markerSize / 2, markerY + markerSize / 2, arrow)
                }
            } else if (overlay == TileOverlay.SLOPE) {
                val slopeColor = if (idx in slopeWarningTiles) java.awt.Color(255, 55, 70, 220) else color
                paintRoomAnnotation(g2, annotations, java.awt.Rectangle(px - 2, py - 2, 20, 20)) { target ->
                    drawSlopeOverlay(target, px, py, bts, slopeColor, crisp = annotations != null)
                }
            } else if (overlay == TileOverlay.SPEED) {
                paintRoomAnnotation(g2, annotations, java.awt.Rectangle(iconX - 1, iconY - 1, iconSize + 2, iconSize + 2)) { ag ->
                    drawSpeedBoosterOverlay(ag, iconX, iconY, iconSize, color)
                }
            } else if (overlay != null) {
                val label = richOverlayLabel(overlay, bts)
                val fm = g2.fontMetrics
                val labelW = fm.stringWidth(label)
                val cellW = maxOf(iconSize, labelW + 2)
                val left = iconX + iconSize - cellW
                paintRoomAnnotation(g2, annotations, java.awt.Rectangle(left - 1, iconY - 1, cellW + 2, iconSize + 2)) { ag ->
                    ag.color = java.awt.Color(0, 0, 0, 200)
                    ag.fillRect(left, iconY, cellW, iconSize)
                    ag.color = color
                    ag.stroke = java.awt.BasicStroke(1.5f)
                    ag.drawRect(left + 1, iconY + 1, cellW - 2, iconSize - 2)
                    ag.stroke = java.awt.BasicStroke(1f)
                    ag.color = java.awt.Color.WHITE
                    ag.drawString(label, left + (cellW - labelW) / 2,
                        iconY + (iconSize + fm.ascent - fm.descent) / 2)
                }
            }
        }
    }

    if (TileOverlay.ITEMS in activeOverlays) {
        val g2 = g as java.awt.Graphics2D
        g2.stroke = java.awt.BasicStroke(1.5f)
        g2.font = java.awt.Font("SansSerif", java.awt.Font.BOLD, 9)
        for (warning in data.terrainWarnings.filter { it.kind == com.supermetroid.editor.rom.TerrainWarningKind.RUNTIME_ITEM_TILE }) {
            paintRoomAnnotation(g2, annotations, java.awt.Rectangle(warning.x * 16 - 1, warning.y * 16 - 1, 18, 18)) { ag ->
                ag.color = java.awt.Color(255, 55, 70, 210)
                ag.drawRect(warning.x * 16, warning.y * 16, 15, 15)
                ag.drawString("!", warning.x * 16 + 5, warning.y * 16 + 12)
            }
        }
        g2.stroke = java.awt.BasicStroke(1f)
    }

    // Draw item / station / gate / door cap labels (positioned at PLM block coordinates)
    if (activeOverlays.contains(TileOverlay.ITEMS) && data.plmEntries.isNotEmpty()) {
        val g2 = g as java.awt.Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
        val labelFont = java.awt.Font("SansSerif", java.awt.Font.BOLD, 9)
        g.font = labelFont
        val fm = g.fontMetrics
        val itemColor = java.awt.Color(0xFF, 0xCC, 0x00)       // gold
        val stationColor = java.awt.Color(0x44, 0xCC, 0xFF)    // cyan
        val gateColor = java.awt.Color(0xCC, 0x66, 0xFF)       // purple
        val itemSpriteSheet = ItemSpriteSheetCache.get()
        val itemDefs = buildItemOverlayDefs(customItems)
        val pickupImages = mutableMapOf<List<Int>, BufferedImage>()
        val orbImages = mutableMapOf<Int, BufferedImage>()
        val gateSwitches = data.plmEntries.filter { ShotGate.switchOffsetX(it) != null }
            .map { Triple(it.x, it.y, it.id) }.toSet()
        for (plm in data.plmEntries) {
            val itemDef = itemDefs[plm.id]
            val isItem = itemDef != null
            val isStation = RomParser.isStationPlm(plm.id)
            val isSwitch = ShotSwitch.isSwitch(plm.id)
            val isGate = RomParser.isGatePlm(plm.id) || isSwitch
            val isDoorCap = RomParser.doorCapColor(plm.id) != null
            if (!isItem && !isStation && !isGate && !isDoorCap) continue
            val gateStep = ShotGate.bodyStepY(plm.id)
            val pairedSwitchId = when (gateStep) {
                1 -> 0xC836
                -1 -> 0xC83A
                else -> null
            }
            if (pairedSwitchId != null && Triple(plm.x, plm.y, pairedSwitchId) in gateSwitches) continue
            val name = when {
                isItem -> itemDef?.name ?: continue
                isStation -> RomParser.stationNameForPlm(plm.id) ?: continue
                isDoorCap -> RomParser.doorCapDisplayName(plm.id) ?: continue
                isSwitch -> {
                    val link = switchLabel?.takeIf { it.x == plm.x && it.y == plm.y } ?: plm
                    "${ShotSwitch.trigger(link.id).label} → " + oneBasedRoomCoordinate(ShotSwitch.targetX(link), ShotSwitch.targetY(link))
                }
                else -> RomParser.gateNameForPlm(plm.id, plm.param) ?: continue
            }
            val badgeBorder = when {
                isStation -> stationColor
                isGate -> gateColor
                isDoorCap -> doorCapOverlayBorderColor(plm.id) ?: continue
                else -> itemColor
            }
            val horiz = isDoorCap && RomParser.doorCapIsHorizontal(plm.id)
            val cx = if (horiz) plm.x * 16 + 32 else plm.x * 16 + 8
            val cy = when {
                horiz -> plm.y * 16 + 8
                isDoorCap -> plm.y * 16 + 32
                else -> plm.y * 16 + 8
            }
            if (isItem) {
                val sprite = itemDef?.sprite
                val orb = itemDef?.pickupGraphics?.let { pickupImages.getOrPut(it) { pickupFrameImage(it) } }
                    ?: itemDef?.iconColor?.let { orbImages.getOrPut(it) { longBeamOrbImage(it) } }
                val sheet = orb ?: itemSpriteSheet
                if (sheet != null && sprite != null) {
                    if (highlightItems) {
                        g2.color = java.awt.Color(0, 0, 0, 160)
                        g2.fillRoundRect(cx - 10, cy - 10, 20, 20, 4, 4)
                        g2.color = itemColor
                        g2.drawRoundRect(cx - 10, cy - 10, 20, 20, 4, 4)
                    }
                    val sourceX = if (orb == null) sprite.x else 0
                    val sourceY = if (orb == null) sprite.y else 0
                    g2.drawImage(
                        sheet,
                        cx - 8,
                        cy - 8,
                        cx + 8,
                        cy + 8,
                        sourceX,
                        sourceY,
                        sourceX + 16,
                        sourceY + 16,
                        null,
                    )
                } else {
                    val label = itemDef?.shortLabel?.take(2).orEmpty()
                    val labelW = fm.stringWidth(label)
                    paintRoomAnnotation(g2, annotations, java.awt.Rectangle(cx - 9, cy - 9, 19, 19)) { ag ->
                        ag.color = java.awt.Color(0, 0, 0, 200)
                        ag.fillRoundRect(cx - 8, cy - 8, 16, 16, 4, 4)
                        ag.color = itemColor
                        ag.drawRoundRect(cx - 8, cy - 8, 16, 16, 4, 4)
                        ag.color = java.awt.Color.WHITE
                        ag.drawString(label, cx - labelW / 2, cy + (fm.ascent - fm.descent) / 2)
                    }
                }
            }
            val shouldDrawName = if (isItem) showItemNames else showMetaNames
            if (shouldDrawName) {
                if (annotations != null) {
                    val top = when {
                        isItem -> cy + 11
                        gateStep == -1 || plm.id == 0xC83A -> cy + 7
                        isGate -> cy - 14
                        else -> cy - 3
                    }
                    paintQuietRoomName(g2, annotations, name, cx, top, data.width, data.height)
                    continue
                }
                val textWidth = fm.stringWidth(name)
                val badgeW = textWidth + 6
                val badgeH = fm.height + 2
                val bx = (cx - badgeW / 2).coerceIn(0, maxOf(0, data.width - badgeW))
                val rawBadgeY = when {
                    isItem -> cy + 12
                    gateStep == -1 || plm.id == 0xC83A -> cy + 8
                    isGate -> cy - 8 - badgeH
                    else -> cy - badgeH / 2
                }
                val by = rawBadgeY.coerceIn(0, maxOf(0, data.height - badgeH))
                paintRoomAnnotation(g2, annotations, java.awt.Rectangle(bx - 1, by - 1, badgeW + 3, badgeH + 3)) { ag ->
                    ag.color = java.awt.Color(0, 0, 0, 200)
                    ag.fillRoundRect(bx, by, badgeW, badgeH, 4, 4)
                    ag.color = badgeBorder
                    ag.drawRoundRect(bx, by, badgeW, badgeH, 4, 4)
                    ag.color = java.awt.Color.WHITE
                    ag.drawString(name, bx + 3, by + fm.ascent + 1)
                }
            }
        }
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF)
    }

    // Scroll topology must remain visible when optional metadata names are hidden.
    // The compact marker identifies the activation tile; the longer badge is only a label.
    if (activeOverlays.contains(TileOverlay.SCROLL_PLMS) && data.plmEntries.isNotEmpty()) {
        val g2 = g as java.awt.Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        val labelFont = java.awt.Font("SansSerif", java.awt.Font.BOLD, 9)
        val scrollBadgeColor = java.awt.Color(0xFF, 0x80, 0x40)
        for (plm in data.plmEntries) {
            if (!RomParser.isScrollPlm(plm.id)) continue
            val name = RomParser.scrollPlmName(plm.id) ?: continue
            val cx = plm.x * 16 + 8
            val cy = plm.y * 16 + 8
            val marker = scrollPlmMarkerLabel(plm.id) ?: continue
            val markerSize = 10
            val markerX = cx - markerSize / 2
            val markerY = cy - markerSize / 2
            g2.font = java.awt.Font("SansSerif", java.awt.Font.BOLD, 8)
            val markerFm = g2.fontMetrics
            val arrow = when (plm.id) {
                0xB63B -> MetadataArrow.RIGHT
                0xB63F -> MetadataArrow.LEFT
                0xB647 -> MetadataArrow.UP
                0xB643 -> MetadataArrow.DOWN
                else -> null
            }
            if (annotations != null) {
                paintCompactRoomMarker(g2, annotations, plm.x * 16 + 15 - ROOM_METADATA_MARKER_SIZE,
                    plm.y * 16 + 15 - ROOM_METADATA_MARKER_SIZE, scrollBadgeColor,
                    label = compactMetadataLabel(TileOverlay.SCROLL_PLMS), arrow = arrow)
                if (showMetaNames && arrow == null) {
                    paintQuietRoomName(g2, annotations, name, cx, plm.y * 16 + 17, data.width, data.height)
                }
                continue
            }
            paintRoomAnnotation(g2, annotations, java.awt.Rectangle(markerX - 1, markerY - 1, markerSize + 2, markerSize + 2)) { ag ->
                ag.color = java.awt.Color(0, 0, 0, 210)
                ag.fillRoundRect(markerX, markerY, markerSize, markerSize, 3, 3)
                ag.color = scrollBadgeColor
                ag.stroke = java.awt.BasicStroke(1.5f)
                ag.drawRoundRect(markerX, markerY, markerSize - 1, markerSize - 1, 3, 3)
                ag.stroke = java.awt.BasicStroke(1f)
                ag.color = java.awt.Color.WHITE
                if (arrow != null) drawMetadataArrow(ag, cx, cy, arrow)
                else ag.drawString(marker, cx - markerFm.stringWidth(marker) / 2, cy + (markerFm.ascent - markerFm.descent) / 2)
            }

            // Extensions always use their directional marker, even when names are enabled.
            if (!showMetaNames || arrow != null) continue
            g2.font = labelFont
            val fm = g2.fontMetrics
            val textWidth = fm.stringWidth(name)
            val badgeW = textWidth + 6
            val badgeH = fm.height + 2
            val bx = cx - badgeW / 2
            val by = cy - badgeH / 2
            paintRoomAnnotation(g2, annotations, java.awt.Rectangle(bx - 1, by - 1, badgeW + 3, badgeH + 3)) { ag ->
                ag.color = java.awt.Color(0, 0, 0, 200)
                ag.fillRoundRect(bx, by, badgeW, badgeH, 4, 4)
                ag.color = scrollBadgeColor
                ag.drawRoundRect(bx, by, badgeW, badgeH, 4, 4)
                ag.color = java.awt.Color.WHITE
                ag.drawString(name, bx + 3, by + fm.ascent + 1)
            }
        }
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF)
    }

    // Draw enemy sprites / markers (positioned at enemy pixel coordinates)
    if (activeOverlays.contains(TileOverlay.ENEMIES)) {
        val g2 = g as java.awt.Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
        val labelFont = java.awt.Font("SansSerif", java.awt.Font.BOLD, 9)
        g.font = labelFont
        val fm = g.fontMetrics
        val markerColor = java.awt.Color(0xFF, 0x66, 0x44)
        val enemies = roomEnemyPreviewEntries(data.enemyEntries, roomId)
        val hiddenCompanions = hiddenRoomEnemyCompanions(enemies)
        val hasStatueSpawner = enemies.any { it.id == TourianStatueSprites.SPECIES && it.extra2 == 0 }
        for (placement in enemyPlacementRows(enemies)) {
            val enemy = placement.enemy
            if (enemy.id in hiddenCompanions) continue
            if (hasStatueSpawner && enemy.id == TourianStatueSprites.SPECIES && enemy.extra2 != 0) continue
            val preview = EnemySpriteCache.getPreview(placement)
            val (ex, ey) = roomEnemyDisplayPosition(enemy, data.width, data.height, preview)
            if (ex < 0 || ex >= data.width || ey < 0 || ey >= data.height) continue
            val sprite = preview?.image
            if (preview != null && sprite != null) {
                val flipH = shouldFlipEnemySprite(enemy)
                val sx = preview.leftAt(ex, flipH)
                val sy = ey - preview.originY
                if (flipH) {
                    g2.drawImage(sprite, sx + sprite.width, sy, sx, sy + sprite.height,
                        0, 0, sprite.width, sprite.height, null)
                } else {
                    g2.drawImage(sprite, sx, sy, null)
                }
            } else {
                val diamondSize = 6
                val dx = intArrayOf(ex, ex + diamondSize, ex, ex - diamondSize)
                val dy = intArrayOf(ey - diamondSize, ey, ey + diamondSize, ey)
                g2.color = java.awt.Color(0xFF, 0x44, 0x22, 180)
                g2.fillPolygon(dx, dy, 4)
                g2.color = markerColor
                g2.stroke = java.awt.BasicStroke(1.5f)
                g2.drawPolygon(dx, dy, 4)
                g2.stroke = java.awt.BasicStroke(1f)
            }

            // The top, bottom and entrance pad are one ship, so only its top entry owns a label.
            if (showEnemyNames && enemy.id != ShipSpritemap.BOTTOM_SPECIES &&
                (showMetaNames || !RomParser.isMapMetaEnemy(enemy.id))) {
                val name = placement.name(customEnemyNames[enemy.id] ?: RomParser.enemyName(enemy.id))
                if (annotations != null) {
                    val labelCenter = if (enemy.id in RoomBossPreview.SPECIES && preview != null)
                        ex - preview.originX + preview.image.width / 2 else ex
                    paintQuietRoomName(g2, annotations, name, labelCenter, ey - (preview?.originY ?: 6) - 9,
                        data.width, data.height)
                    continue
                }
                val textWidth = fm.stringWidth(name)
                val badgeW = textWidth + 6
                val badgeH = fm.height + 2
                val labelCenter = if (enemy.id in RoomBossPreview.SPECIES && preview != null)
                    ex - preview.originX + preview.image.width / 2 else ex
                val bx = (labelCenter - badgeW / 2).coerceIn(0, maxOf(0, data.width - badgeW - 1))
                val by = (ey - (preview?.originY ?: 6) - badgeH - 2).coerceIn(0, maxOf(0, data.height - badgeH - 1))
                paintRoomAnnotation(g2, annotations, java.awt.Rectangle(bx - 1, by - 1, badgeW + 3, badgeH + 3)) { ag ->
                    ag.color = java.awt.Color(0, 0, 0, 200)
                    ag.fillRoundRect(bx, by, badgeW, badgeH, 4, 4)
                    ag.color = markerColor
                    ag.drawRoundRect(bx, by, badgeW, badgeH, 4, 4)
                    ag.color = java.awt.Color.WHITE
                    ag.drawString(name, bx + 3, by + fm.ascent + 1)
                }
            }
        }
        if (overflowEnemySpecies.isNotEmpty()) {
            for (placement in enemyPlacementRows(data.enemyEntries)) {
                val enemy = placement.enemy
                if (enemy.id !in overflowEnemySpecies && !(placement.formation == EnemyFormation.SHIP && RoomActor.SHIP_BOTTOM in overflowEnemySpecies)) continue
                val preview = EnemySpriteCache.getPreview(placement)
                val (ex, ey) = roomEnemyDisplayPosition(enemy, data.width, data.height, preview)
                val width = preview?.image?.width ?: 14
                val height = preview?.image?.height ?: 14
                val originX = preview?.originX ?: 7
                val left = ex - (if (shouldFlipEnemySprite(enemy)) width - originX else originX) - 1
                val top = ey - (preview?.originY ?: 7) - 1
                val right = left + width + 1
                val bottom = top + height + 1
                fun cross() {
                    g2.drawRect(left, top, right - left, bottom - top)
                    g2.drawLine(left, top, right, bottom)
                    g2.drawLine(left, bottom, right, top)
                }
                g2.color = java.awt.Color.BLACK
                g2.stroke = java.awt.BasicStroke(3f)
                cross()
                g2.color = java.awt.Color(0xFF, 0x54, 0x54)
                g2.stroke = java.awt.BasicStroke(1f)
                cross()
            }
        }
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF)
    }

    g.dispose()
    return img
}
