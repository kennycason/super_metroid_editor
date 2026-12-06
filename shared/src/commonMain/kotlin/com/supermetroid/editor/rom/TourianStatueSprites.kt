package com.supermetroid.editor.rom

/** G4 mixes room BG tiles with three enemy projectiles; the enemy instruction maps are unused. */
class TourianStatueSprites(
    private val parser: RomParser,
    private val applyTilesetEdits: (TileGraphics, Int) -> Unit = { _, _ -> },
) {
    companion object {
        const val SPECIES = 0xEFFF
        const val ROOM_ID = 0xA66A
        const val TILES = 0x87B364
        const val TILE_BYTES = 0x1600
        const val PALETTE = 0xAAD745
        const val ORIGIN_X = 0x78
        const val ORIGIN_Y = 0xB8
        data class Part(val name: String, val map: Int, val x: Int, val y: Int, val palette: Int)
        val PARTS = listOf(
            Part("Ridley statue", 0x8D9192, 0x8E, 0x55, 0xAAD745),
            Part("Phantoon statue", 0x8D9207, 0x84, 0x88, 0xAAD765),
            Part("Base decoration", 0x8D916D, 0x78, 0xB8, 0xAAD785),
        )
        data class BackgroundPart(val name: String, val paletteRow: Int, val animatedTilesObject: Int, val idleLoop: Int)
        val BACKGROUND_PARTS = listOf(
            BackgroundPart("Kraid statue", 7, 0x878558, 0x87848A),
            BackgroundPart("Draygon statue", 6, 0x87855E, 0x8784F2),
        )
    }

    fun renderObjects(part: Part? = null): EnemySpritemap.AssembledSprite? {
        val maps = EnemySpritemap(parser)
        val rows = mapOf(1 to RomVisualAssets.palette(parser, 0xAAD745, 16),
            2 to RomVisualAssets.palette(parser, 0xAAD765, 16), 7 to RomVisualAssets.palette(parser, 0xAAD785, 16))
        val parts = if (part == null) PARTS else listOf(part)
        val entries = parts.flatMap { definition ->
            val map = maps.parseSpritemap(definition.map) ?: return null
            map.entries.map { entry ->
                if (part != null) entry else entry.copy(xOffset = entry.xOffset + definition.x - ORIGIN_X,
                    yOffset = entry.yOffset + definition.y - ORIGIN_Y)
            }
        }
        return maps.renderSpritemap(EnemySpritemap.Spritemap(entries, parts.first().map),
            RomVisualAssets.raw(parser, TILES, TILE_BYTES), rows.getValue(1), rows)
    }

    /** Include the BG Kraid/Draygon sculpture, without importing room terrain into the sprite sheet. */
    fun renderComplete(): SpriteAnimationFrame? {
        val (graphics, layout) = loadBackground() ?: return null
        val (pixels, width, height) = graphics.renderBgTilemap(layout.words, columns = layout.widthTiles) ?: return null
        val objects = renderObjects() ?: return null
        for (y in 0 until objects.height) for (x in 0 until objects.width) {
            val px = ORIGIN_X - objects.originX + x
            val py = ORIGIN_Y - objects.originY + y
            val color = objects.pixels[y * objects.width + x]
            if (px in 0 until width && py in 0 until height && color ushr 24 != 0) pixels[py * width + px] = color
        }
        return SpriteAnimationFrame(pixels, width, height, label = "Golden Four statue").trimTransparent(padding = 4)
    }

    /** Render the four timed entries of the room's idle loop over the statue's BG2 tiles. */
    fun renderBackgroundPart(part: BackgroundPart): SpriteAnimation? {
        val (graphics, layout) = loadBackground() ?: return null
        val columns = layout.widthTiles
        val cells = layout.words.indices.filter { (layout.words[it] shr 10) and 7 == part.paletteRow }
        if (cells.isEmpty()) return null
        val left = cells.minOf { it % columns }
        val top = cells.minOf { it / columns }
        val width = cells.maxOf { it % columns } - left + 1
        val height = cells.maxOf { it / columns } - top + 1
        val words = IntArray(width * height) { layout.words[(top + it / width) * columns + left + it % width] }

        val graphicsBytes = graphics.getRawVarGfx() ?: return null
        val header = parser.snesToPc(part.animatedTilesObject)
        val size = parser.readUInt16At(header + 2)
        val destination = parser.readUInt16At(header + 4) * 2
        val tileSize = TileGraphics.BYTES_PER_TILE
        if (size == 0 || size % tileSize != 0 || destination % tileSize != 0 || destination + size > graphicsBytes.size) return null
        val animatedTiles = (destination / tileSize) until ((destination + size) / tileSize)
        if (cells.none { (layout.words[it] and 0x3FF) in animatedTiles }) return null

        val instructions = parser.snesToPc(part.idleLoop)
        val frames = (0 until 4).map { index ->
            val ticks = parser.readUInt16At(instructions + index * 4)
            val source = parser.readUInt16At(instructions + index * 4 + 2)
            if (ticks !in 1..0x7FFF || source < 0x8000 || source + size > 0x10000) return null
            RomVisualAssets.raw(parser, 0x870000 or source, size).copyInto(graphicsBytes, destination)
            graphics.applyCustomVarGfx(graphicsBytes)
            val (pixels, frameWidth, frameHeight) = graphics.renderBgTilemap(words, columns = width, paletteRow = part.paletteRow) ?: return null
            SpriteAnimationFrame(pixels, frameWidth, frameHeight, ticks, "${part.name} · idle ${index + 1}")
        }
        return SpriteAnimation(part.name, frames, loop = true)
    }

    private fun loadBackground(): Pair<TileGraphics, BackgroundTilemap>? {
        val room = parser.readRoomHeader(ROOM_ID) ?: return null
        val graphics = TileGraphics(parser)
        if (!graphics.loadTileset(room.tileset)) return null
        applyTilesetEdits(graphics, room.tileset)
        val layout = parser.readBgTilemapLayout(room.bgDataPtr) ?: return null
        return graphics to layout
    }
}
