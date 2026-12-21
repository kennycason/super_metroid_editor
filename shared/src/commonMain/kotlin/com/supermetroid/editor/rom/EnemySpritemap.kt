package com.supermetroid.editor.rom

/**
 * Parses OAM-based spritemaps for regular (non-boss) enemies and assembles
 * them into renderable sprites.
 *
 * SM enemy sprites use OAM spritemaps stored in the enemy's AI bank.
 * Each spritemap defines a list of OAM entries (8x8 or 16x16 tiles) at
 * signed X/Y offsets from the enemy center.
 *
 * Spritemap format (per entry = 5 bytes):
 *   Bytes 0-1 (LE word): [s___ ____ XXXX XXXX  __XX XXXX X___ ____]
 *     - Bit 15: size flag (1 = 16x16, 0 = 8x8)
 *     - Bits 8-0: signed 9-bit X displacement from center
 *   Byte 2: signed 8-bit Y displacement from center
 *   Bytes 3-4 (LE word): [VHoo pppn cccc cccc]
 *     - V: vertical flip
 *     - H: horizontal flip
 *     - oo: OBJ priority
 *     - ppp: palette row
 *     - n: name table select (tile number bit 8)
 *     - cccccccc: tile number low 8 bits
 *
 * Instruction lists interleave frame records with variable-width control
 * instructions. The discovery helpers below are intentionally best-effort;
 * exact control-flow interpretation is a separate concern from OAM parsing.
 */
class EnemySpritemap(private val romParser: RomParser) {

    data class OamEntry(
        val xOffset: Int,
        val yOffset: Int,
        val tileNum: Int,
        val palRow: Int,
        val hFlip: Boolean,
        val vFlip: Boolean,
        val is16x16: Boolean,
        val priority: Int = 0
    )

    data class Spritemap(
        val entries: List<OamEntry>,
        val snesAddress: Int
    )

    data class AnimationFrame(
        val duration: Int,
        val spritemap: Spritemap,
        val renderableFrame: RenderableFrame = RenderableFrame.Oam(spritemap)
    )

    internal enum class InstructionTraceTermination {
        LOOP,
        SLEEP,
        WAIT,
        DELETE,
        FRAME_LIMIT,
        OPERATION_LIMIT,
        UNSUPPORTED_HANDLER,
        INVALID_DATA,
    }

    internal data class InstructionTrace(
        val frames: List<AnimationFrame>,
        val handlerAddresses: List<Int>,
        val termination: InstructionTraceTermination,
        val terminalAddress: Int,
    )

    data class AssembledSprite(
        val width: Int,
        val height: Int,
        val pixels: IntArray,
        val originX: Int,
        val originY: Int,
        val spritemap: Spritemap
    )

    data class RenderOptions(
        val normalizeExtendedTilemaps: Boolean = true,
        val extendedTilemapOriginX: Int = 0,
        val extendedTilemapOriginY: Int = 0,
        val wrapExtendedTilemapTilePage: Boolean = false,
        val extendedTilemapsBehindOam: Boolean = false,
        val oamTileNumberMode: OamTileNumberMode = OamTileNumberMode.LOW_8,
        val oamTileNumberBase: Int = 0,
        val oamPaletteRows: Map<Int, IntArray> = emptyMap(),
        /** BG palette rows are a separate CGRAM owner from identically numbered OBJ rows. */
        val extendedTilemapPaletteRows: Map<Int, IntArray> = emptyMap(),
        /** Fallback palette for extended BG tilemaps when their row is not explicitly supplied. */
        val extendedTilemapPalette: IntArray? = null,
        val extendedOamOriginX: Int = 0,
        val extendedOamOriginY: Int = 0,
        val preserveExtendedChildDrawOrder: Boolean = false,
        val reverseExtendedOamDrawOrder: Boolean = false,
        /**
         * The engine reads an extended tilemap child's X/Y fields while walking the
         * mixed child list, but ProcessExtendedTilemap writes only to the destinations
         * encoded in the tilemap itself. Some legacy previews positioned BG tilemaps
         * from those otherwise-unused fields, so this remains opt-in per source-backed
         * renderer until their boss-specific BG scroll origins are migrated.
         */
        val ignoreExtendedTilemapChildOffsets: Boolean = false,
        /** Draw OAM priorities below this value behind BG tilemaps and the rest in front. */
        val extendedTilemapOamPrioritySplit: Int? = null,
        val extendedTilemapBlankTiles: Set<Int> = setOf(0x0338)
    )

    enum class OamTileNumberMode {
        LOW_8,
        LOW_9,
        OR_BASE_LOW_9
    }

    sealed class RenderableFrame {
        abstract val snesAddress: Int

        data class Oam(
            val spritemap: Spritemap
        ) : RenderableFrame() {
            override val snesAddress: Int = spritemap.snesAddress
        }

        data class Extended(
            val spritemap: ExtendedSpritemap
        ) : RenderableFrame() {
            override val snesAddress: Int = spritemap.snesAddress
        }
    }

    data class ExtendedSpritemap(
        val children: List<ExtendedChild>,
        val snesAddress: Int
    )

    sealed class ExtendedChild {
        abstract val xOffset: Int
        abstract val yOffset: Int
        abstract val hitboxPtr: Int
        abstract val snesAddress: Int

        data class Oam(
            override val xOffset: Int,
            override val yOffset: Int,
            val spritemap: Spritemap,
            override val hitboxPtr: Int
        ) : ExtendedChild() {
            override val snesAddress: Int = spritemap.snesAddress
        }

        data class Tilemap(
            override val xOffset: Int,
            override val yOffset: Int,
            val tilemap: ExtendedTilemap,
            override val hitboxPtr: Int
        ) : ExtendedChild() {
            override val snesAddress: Int = tilemap.snesAddress
        }
    }

    data class ExtendedTilemap(
        val runs: List<ExtendedTilemapRun>,
        val snesAddress: Int
    ) {
        val tileCount: Int get() = runs.sumOf { it.tiles.size }
    }

    data class ExtendedTilemapRun(
        val dest: Int,
        val tiles: List<Int>
    )

    private data class TileDrawCommand(
        val x: Int,
        val y: Int,
        val tileNum: Int,
        val hFlip: Boolean,
        val vFlip: Boolean,
        val is16x16: Boolean,
        val paletteRow: Int = 0,
        val priority: Int = 0,
    )

    private data class TileDrawLayer(
        val commands: List<TileDrawCommand>,
        val usesExtendedTilemapData: Boolean
    )

    fun renderInitialOamRecord(speciesId: Int, record: Int): AssembledSprite? {
        val pc = romParser.snesToPc(record)
        if (pc + 4 > romParser.getRomData().size || romParser.readUInt16At(pc) !in 1..0x7FFF) return null
        val sprite = parseSpritemap((record and 0xFF0000) or romParser.readUInt16At(pc + 2)) ?: return null
        val tiles = EnemySpriteGraphics.loadStandardOamRenderTileData(romParser, speciesId) ?: return null
        val palette = EnemySpriteGraphics.loadEnemyPreviewPaletteSource(romParser, speciesId)?.colors ?: return null
        return renderSpritemap(sprite, tiles, palette)
    }

    /** Extended enemy maps carry OAM parts and hitbox pointers in a different native record shape. */
    fun renderInitialExtendedRecord(speciesId: Int, record: Int): AssembledSprite? {
        val pc = romParser.snesToPc(record)
        if (pc < 0 || pc + 4 > romParser.getRomData().size || romParser.readUInt16At(pc) !in 1..0x7FFF) return null
        val sprite = parseExtendedSpritemap((record and 0xFF0000) or romParser.readUInt16At(pc + 2)) ?: return null
        val tiles = EnemySpriteGraphics.loadStandardOamRenderTileData(romParser, speciesId) ?: return null
        val palette = EnemySpriteGraphics.loadEnemyPreviewPaletteSource(romParser, speciesId)?.colors ?: return null
        return renderRenderableFrame(RenderableFrame.Extended(sprite), tiles, palette,
            RenderOptions(reverseExtendedOamDrawOrder = true))
    }

    /** Wings inherit the body's graphics and palette, and draw behind its lower-index slot. */
    fun renderKihunterInitial(speciesId: Int, winged: Boolean): AssembledSprite? {
        if (speciesId !in setOf(0xEABF, 0xEB3F, 0xEBBF)) return null
        val body = renderInitialOamRecord(speciesId, 0xA8E9FA) ?: return null
        if (!winged) return body
        val wings = renderInitialOamRecord(speciesId, 0xA8EA4E) ?: return null
        return composeAssembledSprites(listOf(wings, body))
    }

    /** Resting left-facing pose: arms are layer 4, ahead of body and projectile on layer 5. */
    fun renderEvirInitial(complete: Boolean): AssembledSprite? {
        val body = renderInitialOamRecord(0xE63F, 0xA886A7) ?: return null
        if (!complete) return body
        val arms = renderInitialOamRecord(0xE63F, 0xA886C3)?.let {
            it.copy(originX = it.originX + 4, originY = it.originY - 10)
        } ?: return null
        val projectile = renderInitialOamRecord(0xE67F, 0xA8876F)?.let {
            it.copy(originX = it.originX + 4, originY = it.originY - 18)
        } ?: return null
        return composeAssembledSprites(listOf(projectile, body, arms))
    }

    /** First body update places the deflated balloon twelve pixels above the authored body center. */
    fun renderPuuInitial(): AssembledSprite? {
        val body = renderInitialOamRecord(0xE8BF, 0xA8C173) ?: return null
        val balloon = renderInitialOamRecord(0xE8BF, 0xA8C199)?.let { it.copy(originY = it.originY + 12) } ?: return null
        return composeAssembledSprites(listOf(body, balloon))
    }

    /** Native Bang starts at growth zero; its shell draws behind the lower-index core. */
    fun renderBangInitial(): AssembledSprite? {
        val core = renderInitialOamRecord(0xDB3F, 0xA3B75E) ?: return null
        val shell = renderInitialOamRecord(0xDB3F, 0xA3B8AC) ?: return null
        return composeAssembledSprites(listOf(shell, core))
    }

    data class TurtleBabyPose(val offsetX: Int, val offsetY: Int, val initialTravel: Int)

    /** The mother's lower slot has OAM priority over her four independently positioned babies. */
    fun renderTurtleFamilyInitial(babies: List<TurtleBabyPose>): AssembledSprite? {
        if (babies.size != 4 || babies.any { kotlin.math.abs(it.offsetX) > 512 || kotlin.math.abs(it.offsetY) > 512 }) return null
        val mother = renderInitialOamRecord(0xCF3F, 0xA28C44) ?: return null
        val children = babies.map { pose ->
            renderInitialOamRecord(0xCF7F, if (pose.initialTravel and 0x8000 != 0) 0xA28B82 else 0xA28C74)?.let {
                it.copy(originX = it.originX - pose.offsetX, originY = it.originY - pose.offsetY)
            } ?: return null
        }
        return composeAssembledSprites(children.asReversed() + mother)
    }

    data class ShaktoolPiece(val offsetX: Int, val offsetY: Int, val record: Int, val layer: Int)

    /** $AA:DE43 / DC2A. Carry the fractional part of each link into the next one. */
    fun shaktoolPieces(): List<ShaktoolPiece>? {
        fun word(address: Int): Int? {
            val pc = romParser.snesToPc(address)
            return if (pc + 2 <= romParser.getRomData().size) romParser.readUInt16At(pc) else null
        }
        var x = 0
        var y = 0
        return (0..12 step 2).map { role ->
            if (role != 0) {
                val index = ((word(0xAADEB1 + role) ?: return null) ushr 8) * 2
                x += word(0xAAE0BD + index)?.toShort()?.toInt() ?: return null
                y += word(0xAAE03D + index)?.toShort()?.toInt() ?: return null
            }
            ShaktoolPiece(x shr 8, y shr 8, initialListRecordAt(romParser, 0xAADEBF + role) ?: return null,
                word(0xAADECD + role) ?: return null)
        }
    }

    fun renderShaktoolInitial(): AssembledSprite? {
        val pieces = shaktoolPieces() ?: return null
        val layers = pieces.asReversed().sortedByDescending { it.layer }.map { piece ->
            val sprite = renderInitialOamRecord(0xF07F, piece.record) ?: return null
            sprite.copy(originX = sprite.originX - piece.offsetX, originY = sprite.originY - piece.offsetY)
        }
        return composeAssembledSprites(layers)
    }

    /** Eye's mount is offset by its init AI; the lower-index mount draws in front. */
    fun renderEyeInitial(mount: Int, facingLeft: Boolean): AssembledSprite? {
        val record = when (mount) { 0 -> 0xA89044; 1 -> 0xA89038; 2 -> 0xA8904A; 3 -> 0xA8903E; else -> return null }
        val base = renderInitialOamRecord(0xE6BF, record)?.let {
            it.copy(originX = it.originX + when (mount) { 0 -> 8; 1 -> -8; else -> 0 },
                originY = it.originY + when (mount) { 2 -> 8; 3 -> -8; else -> 0 })
        } ?: return null
        val eye = renderInitialOamRecord(0xE6BF, if (facingLeft) 0xA8900E else 0xA88FFC) ?: return null
        return composeAssembledSprites(listOf(eye, base))
    }

    /**
     * Parse a spritemap at the given SNES address.
     * @return parsed Spritemap or null if the data doesn't look valid
     */
    fun parseSpritemap(snesAddr: Int): Spritemap? {
        val rom = romParser.getRomData()
        val pc = romParser.snesToPc(snesAddr)
        if (pc < 0 || pc + 2 > rom.size) return null

        val count = readU16(rom, pc)
        // The shared "nothing" spritemaps are valid zero-entry structures.
        if (count !in 0..64) return null
        if (pc + 2 + count * 5 > rom.size) return null

        val entries = mutableListOf<OamEntry>()
        for (i in 0 until count) {
            val ePc = pc + 2 + i * 5
            val xWord = readU16(rom, ePc)
            val yByte = rom[ePc + 2].toInt() and 0xFF
            val attr = readU16(rom, ePc + 3)

            val is16x16 = (xWord and 0x8000) != 0
            val xRaw9 = xWord and 0x01FF
            val xOffset = if ((xRaw9 and 0x100) != 0) xRaw9 or 0xFFFFFF00.toInt() else xRaw9
            val yOffset = if (yByte > 127) yByte - 256 else yByte

            val tileNum = attr and 0x01FF
            val palRow = (attr shr 9) and 7
            val priority = (attr shr 12) and 3
            val hFlip = (attr shr 14) and 1 != 0
            val vFlip = (attr shr 15) and 1 != 0

            entries.add(OamEntry(xOffset, yOffset, tileNum, palRow, hFlip, vFlip, is16x16, priority))
        }
        return Spritemap(entries, snesAddr)
    }

    fun parseRenderableFrame(snesAddr: Int): RenderableFrame? {
        parseExtendedSpritemap(snesAddr)?.let { return RenderableFrame.Extended(it) }
        return parseSpritemap(snesAddr)?.let { RenderableFrame.Oam(it) }
    }

    /**
     * Parse a vanilla multibox/extended enemy spritemap:
     *
     *   count
     *   x, y, spritemapOrExtendedTilemapPtr, hitboxPtr
     *   ...
     *
     * The pointed child is an extended tilemap when its first word is $FFFE;
     * otherwise it is a normal OAM spritemap.
     */
    fun parseExtendedSpritemap(snesAddr: Int): ExtendedSpritemap? {
        val rom = romParser.getRomData()
        val pc = romParser.snesToPc(snesAddr)
        if (pc < 0 || pc + 2 > rom.size) return null

        // Vanilla reads only the low byte. Ceres steam deliberately uses a
        // non-zero high byte ($1001), which must not turn into 4097 children.
        val count = readU16(rom, pc) and 0xFF
        if (count !in 1..64) return null
        if (pc + 2 + count * 8 > rom.size) return null

        val bank = snesAddr and 0xFF0000
        val children = mutableListOf<ExtendedChild>()

        for (i in 0 until count) {
            val ePc = pc + 2 + i * 8
            val x = readS16(rom, ePc)
            val y = readS16(rom, ePc + 2)
            val childPtr = readU16(rom, ePc + 4)
            val hitboxPtr = readU16(rom, ePc + 6)
            if (childPtr < 0x8000) return null

            val childSnes = bank or childPtr
            val childPc = romParser.snesToPc(childSnes)
            if (childPc < 0 || childPc + 2 > rom.size) return null

            val firstWord = readU16(rom, childPc)
            val child = if (firstWord == 0xFFFE) {
                val tilemap = parseExtendedTilemap(childSnes) ?: return null
                ExtendedChild.Tilemap(x, y, tilemap, hitboxPtr)
            } else {
                val spritemap = parseSpritemap(childSnes) ?: return null
                ExtendedChild.Oam(x, y, spritemap, hitboxPtr)
            }
            children.add(child)
        }

        return ExtendedSpritemap(children, snesAddr)
    }

    fun parseExtendedTilemap(snesAddr: Int): ExtendedTilemap? {
        val rom = romParser.getRomData()
        val pc = romParser.snesToPc(snesAddr)
        if (pc < 0 || pc + 2 > rom.size) return null
        if (readU16(rom, pc) != 0xFFFE) return null

        val runs = mutableListOf<ExtendedTilemapRun>()
        var offset = pc + 2
        var totalTiles = 0

        for (run in 0 until 128) {
            if (offset + 2 > rom.size) return null
            val dest = readU16(rom, offset)
            offset += 2
            if (dest == 0xFFFF) {
                return if (runs.isEmpty()) null else ExtendedTilemap(runs, snesAddr)
            }
            if (offset + 2 > rom.size) return null
            val count = readU16(rom, offset)
            offset += 2
            if (count !in 1..1024) return null
            if (offset + count * 2 > rom.size) return null

            val tiles = MutableList(count) { idx -> readU16(rom, offset + idx * 2) }
            offset += count * 2
            totalTiles += count
            if (totalTiles > 4096) return null
            runs.add(ExtendedTilemapRun(dest, tiles))
        }
        return null
    }

    /**
     * Find the best default spritemap for an enemy species by tracing the
     * init function's instruction list setup.
     *
     * Strategy:
     * 1. Scan init function for `STA $0F92,x` (9D 92 0F)
     * 2. Trace back to find the source value (immediate, table lookup, or Y register)
     * 3. If a direction table is found, try ALL entries and pick the widest sprite
     *    (floor-facing directions are wider than wall-crawling directions)
     * 4. Follow the instruction list to find the first animation frame with a valid spritemap
     */
    fun findDefaultSpritemap(speciesId: Int): Spritemap? {
        val rom = romParser.getRomData()
        val headerPc = romParser.snesToPc(RomConstants.BANK_ENEMY_AI or speciesId)
        if (headerPc < 0 || headerPc + 0x3A > rom.size) return null

        val aiBank = rom[headerPc + 0x0C].toInt() and 0xFF
        val initAiPtr = readU16(rom, headerPc + 0x12)
        val initPc = romParser.snesToPc((aiBank shl 16) or initAiPtr)
        if (initPc < 0 || initPc + 20 > rom.size) return null

        // This shared init AI selects through an indirect table; scanning its opcodes as map data
        // produces a huge invalid pose. Use the source's species-specific, left-facing idle entry.
        if ((speciesId == 0xE6FF || speciesId == 0xE73F) && aiBank == 0xA8) {
            val list = wallSpitterIdleRecord(romParser, heightTriggered = speciesId == 0xE73F, facingRight = false) ?: return null
            val map = 0xA80000 or romParser.readUInt16At(romParser.snesToPc(list + 2))
            return parseSpritemap(map)
        }

        SOURCE_VERIFIED_DEFAULT_INSTRUCTION_LISTS[speciesId and 0xFFFF]
            ?.takeIf { (it ushr 16) == aiBank }
            ?.let { verifiedList ->
                traceInstructionList(verifiedList, maxFrames = 1)
                    .frames
                    .firstOrNull()
                    ?.spritemap
                    ?.let { return it }
            }

        // Read tile data size to validate spritemap results
        val rawTileSize = readU16(rom, headerPc)
        val tileCount = (rawTileSize and 0x7FFF) / RomConstants.BYTES_PER_4BPP_TILE

        // Check if there's a direction table — if so, try all directions and pick best
        val dirTableAddr = findDirectionTableAddress(rom, initPc)
        if (dirTableAddr != null) {
            val tablePc = romParser.snesToPc((aiBank shl 16) or dirTableAddr)
            if (tablePc >= 0 && tablePc + 8 <= rom.size) {
                val dirSmap = findBestDirectionSpritemap(rom, tablePc, aiBank)
                // Validate that tile indices fit within the species' tile data
                if (dirSmap != null && spritemapFitsTileData(dirSmap, tileCount)) {
                    return dirSmap
                }
            }
        }

        // No direction table or invalid results — use direct instruction list pointer
        val instrListPtr = findInstructionListPointer(rom, initPc, aiBank) ?: return null
        return findFirstSpritemap(rom, instrListPtr, aiBank, tileCount)
    }

    /**
     * Find a spritemap for a specific [initParam] value from the enemy population data.
     *
     * If the species has a direction table, [initParam] is used as a byte index into it
     * (the SM engine does `LDA dirTable,Y` where Y = initParam). Each table entry is a
     * 2-byte instruction list pointer, so direction index = initParam / 2.
     *
     * Returns null if the species has no direction table or the index is out of range,
     * in which case the caller should fall back to [findDefaultSpritemap].
     */
    fun findSpritemapForInitParam(speciesId: Int, initParam: Int): Spritemap? {
        if (initParam == 0) return null // direction 0 = default, no need for special lookup
        val rom = romParser.getRomData()
        val headerPc = romParser.snesToPc(RomConstants.BANK_ENEMY_AI or speciesId)
        if (headerPc < 0 || headerPc + 0x3A > rom.size) return null

        val aiBank = rom[headerPc + 0x0C].toInt() and 0xFF
        val initAiPtr = readU16(rom, headerPc + 0x12)
        val initPc = romParser.snesToPc((aiBank shl 16) or initAiPtr)
        if (initPc < 0 || initPc + 20 > rom.size) return null

        val rawTileSize = readU16(rom, headerPc)
        val tileCount = (rawTileSize and 0x7FFF) / RomConstants.BYTES_PER_4BPP_TILE

        val dirTableAddr = findDirectionTableAddress(rom, initPc) ?: return null
        val tablePc = romParser.snesToPc((aiBank shl 16) or dirTableAddr)
        if (tablePc < 0) return null

        // initParam is a byte index; each entry is 2 bytes
        val entryPc = tablePc + initParam
        if (entryPc + 1 >= rom.size) return null
        val instrListPtr = readU16(rom, entryPc)
        if (instrListPtr == 0) return null

        val smap = findFirstSpritemap(rom, instrListPtr, aiBank, tileCount) ?: return null
        return if (spritemapFitsTileData(smap, tileCount)) smap else null
    }

    /**
     * Get all animation frames for a species (first direction/mode).
     */
    fun findAnimationFrames(speciesId: Int, maxFrames: Int = 32): List<AnimationFrame> {
        val rom = romParser.getRomData()
        val headerPc = romParser.snesToPc(RomConstants.BANK_ENEMY_AI or speciesId)
        if (headerPc < 0 || headerPc + 0x3A > rom.size) return emptyList()

        val aiBank = rom[headerPc + 0x0C].toInt() and 0xFF
        val initAiPtr = readU16(rom, headerPc + 0x12)
        val initPc = romParser.snesToPc((aiBank shl 16) or initAiPtr)
        if (initPc < 0 || initPc + 20 > rom.size) return emptyList()

        val verifiedList = SOURCE_VERIFIED_DEFAULT_INSTRUCTION_LISTS[speciesId and 0xFFFF]
        if (verifiedList != null && (verifiedList ushr 16) == aiBank) {
            val verifiedFrameLimit = SOURCE_VERIFIED_DEFAULT_FRAME_COUNTS[speciesId and 0xFFFF]
            val trace = traceInstructionList(
                verifiedList,
                verifiedFrameLimit?.let { minOf(maxFrames, it) } ?: maxFrames,
            )
            if (
                trace.frames.isNotEmpty() &&
                trace.termination != InstructionTraceTermination.UNSUPPORTED_HANDLER &&
                trace.termination != InstructionTraceTermination.INVALID_DATA
            ) {
                return trace.frames
            }
        }

        val instrListPtr = findInstructionListPointer(rom, initPc, aiBank) ?: return emptyList()
        return parseAnimationFrames(rom, instrListPtr, aiBank, maxFrames)
    }

    /**
     * Test seam for validating the legacy best-effort scanner against every
     * named source instruction list, including lists that no species init AI
     * happens to expose through [findAnimationFrames].
     */
    internal fun parseAnimationFramesAt(
        snesAddr: Int,
        maxFrames: Int = 32,
    ): List<AnimationFrame> = parseAnimationFrames(
        romParser.getRomData(),
        snesAddr and 0xFFFF,
        (snesAddr ushr 16) and 0xFF,
        maxFrames,
    )

    /** Source-bounded interpreter used by the verified ordinary-enemy slices. */
    internal fun traceInstructionListAt(
        snesAddr: Int,
        maxFrames: Int = 32,
    ): InstructionTrace = traceInstructionList(snesAddr, maxFrames)

    fun findSpecialPreviewSpritemap(speciesId: Int): Spritemap? =
        when (speciesId) {
            SUSPENSOR_PLATFORM_SPECIES_ID -> parseSpritemap(SUSPENSOR_PLATFORM_SPRITEMAP_ADDRS.first())
            else -> null
        }

    fun renderSpecialEnemyPreview(
        speciesId: Int,
        tileData: ByteArray,
        palette: IntArray
    ): AssembledSprite? =
        when (speciesId) {
            METROID_SPECIES_ID -> MetroidSpritemap(romParser).let { renderer ->
                if (renderer.load(tileData)) renderer.renderComposition(MetroidSpritemap.COMPOSITIONS.first())
                else null
            }
            SUSPENSOR_PLATFORM_SPECIES_ID ->
                findSpecialPreviewSpritemap(speciesId)?.let { renderSpritemap(it, tileData, palette) }
            ZEBETITE_SPECIES_ID -> findDefaultSpritemap(speciesId)
                ?.let { renderSpritemap(it, tileData, palette) }
                ?.let(::composeZebetitePreview)
            DRAGON_SPECIES_ID -> renderDragonIdlePreview(tileData, palette)
            BANG_SPECIES_ID -> renderBangIdlePreview(tileData, palette)
            else -> null
        }

    fun buildSpecialEnemyAnimation(
        speciesId: Int,
        tileData: ByteArray,
        palette: IntArray,
        enemyName: String
    ): SpriteAnimation? =
        when (speciesId) {
            METROID_SPECIES_ID -> MetroidSpritemap(romParser).let { renderer ->
                if (!renderer.load(tileData)) null
                else renderer.renderAnimation(MetroidSpritemap.ANIMATIONS.first())?.copy(name = enemyName)
            }
            SUSPENSOR_PLATFORM_SPECIES_ID -> buildSuspensorPlatformAnimation(tileData, palette, enemyName)
            BANG_SPECIES_ID -> buildBangDischargeAnimation(tileData, palette, enemyName)
            else -> null
        }

    /** Dragon occupies paired body and wing slots even while idling. */
    private fun renderDragonIdlePreview(
        tileData: ByteArray,
        palette: IntArray,
    ): AssembledSprite? {
        val body = traceRenderedLayer(DRAGON_BODY_IDLE_LIST, 1, tileData, palette)?.firstOrNull()?.second
        val wings = traceRenderedLayer(DRAGON_WINGS_IDLE_LIST, 1, tileData, palette)?.firstOrNull()?.second
        return composeAssembledSprites(listOf(wings, body))
    }

    /**
     * Bang is three adjacent enemy slots at runtime: electricity, core, and shell.
     * The ordinary preview must therefore assemble the two visible idle slots instead
     * of presenting one of their alternating half-spritemaps as the whole enemy.
     */
    private fun renderBangIdlePreview(
        tileData: ByteArray,
        palette: IntArray,
    ): AssembledSprite? {
        val core = traceRenderedLayer(BANG_CORE_IDLE_LIST, 1, tileData, palette)?.firstOrNull()?.second
        val shell = traceRenderedLayer(BANG_SHELL_IDLE_LIST, 1, tileData, palette)?.firstOrNull()?.second
        // Shell is the later enemy slot. Draw it first so the lower-index core slot
        // retains the same overlap priority it has in SNES OAM.
        return composeAssembledSprites(listOf(shell, core))
    }

    /**
     * Zebetite OAM is only the animated red core and its two thin rails. The
     * familiar metallic ends are foreground tiles in Mother Brain's room. Crop
     * those source-owned caps from the room renderer and attach them to every
     * health-state pose so the sprite workspace shows the in-game composite.
     */
    private fun composeZebetitePreview(core: AssembledSprite): AssembledSprite {
        val casing = zebetiteCasing ?: return core
        val width = ZEBETITE_CASING_WIDTH
        val height = core.height + ZEBETITE_CAP_HEIGHT * 2
        val pixels = IntArray(width * height)

        fun copyCap(cap: IntArray, destinationY: Int) {
            cap.forEachIndexed { index, color ->
                // MapRenderer has an opaque room backdrop; the preview canvas
                // should retain the normal transparent checkerboard around caps.
                if (color != RomConstants.ROM_BG_COLOR) {
                    val x = index % width
                    val y = index / width
                    pixels[(destinationY + y) * width + x] = color
                }
            }
        }

        copyCap(casing.top, 0)
        val coreLeft = (width - core.width) / 2
        for (y in 0 until core.height) for (x in 0 until core.width) {
            val color = core.pixels[y * core.width + x]
            if (color ushr 24 != 0) {
                pixels[(y + ZEBETITE_CAP_HEIGHT) * width + coreLeft + x] = color
            }
        }
        copyCap(casing.bottom, height - ZEBETITE_CAP_HEIGHT)

        return AssembledSprite(
            width = width,
            height = height,
            pixels = pixels,
            originX = width / 2,
            originY = core.originY + ZEBETITE_CAP_HEIGHT,
            spritemap = core.spritemap,
        )
    }

    private data class ZebetiteCasing(val top: IntArray, val bottom: IntArray)

    private val zebetiteCasing: ZebetiteCasing? by lazy {
        val room = romParser.readRoomHeader(MOTHER_BRAIN_ROOM_ID) ?: return@lazy null
        val render = MapRenderer(romParser).renderRoom(room) ?: return@lazy null
        if (render.width < ZEBETITE_CASING_X + ZEBETITE_CASING_WIDTH ||
            render.height < ZEBETITE_BOTTOM_CAP_Y + ZEBETITE_CAP_HEIGHT) return@lazy null

        fun crop(y: Int) = IntArray(ZEBETITE_CASING_WIDTH * ZEBETITE_CAP_HEIGHT) { index ->
            val x = index % ZEBETITE_CASING_WIDTH
            val dy = index / ZEBETITE_CASING_WIDTH
            render.pixels[(y + dy) * render.width + ZEBETITE_CASING_X + x]
        }
        ZebetiteCasing(crop(ZEBETITE_TOP_CAP_Y), crop(ZEBETITE_BOTTOM_CAP_Y))
    }

    /**
     * Reproduce Bang's full-growth discharge from its three independently timed
     * native instruction lists. Frame boundaries are the union of all three lists,
     * so sparks do not get stretched to the core/shell cadence.
     */
    private fun buildBangDischargeAnimation(
        tileData: ByteArray,
        palette: IntArray,
        enemyName: String,
    ): SpriteAnimation? {
        val core = traceRenderedLayer(BANG_CORE_GROWING_LIST, 7, tileData, palette) ?: return null
        val shell = traceRenderedLayer(BANG_SHELL_GROWING_LIST, 7, tileData, palette) ?: return null
        val electricity = traceRenderedLayer(BANG_ELECTRICITY_LIST, 14, tileData, palette) ?: return null
        val layers = listOf(shell, core, electricity)
        val totalTicks = layers.maxOf { layer -> layer.sumOf { it.first } }
        val boundaries = buildSet {
            add(0)
            add(totalTicks)
            layers.forEach { layer ->
                var elapsed = 0
                layer.forEach { (duration, _) ->
                    elapsed += duration
                    if (elapsed < totalTicks) add(elapsed)
                }
            }
        }.sorted()

        fun spriteAt(layer: List<Pair<Int, AssembledSprite?>>, tick: Int): AssembledSprite? {
            var elapsed = 0
            layer.forEach { (duration, sprite) ->
                elapsed += duration
                if (tick < elapsed) return sprite
            }
            // A sleeping instruction list continues displaying its final spritemap.
            return layer.lastOrNull()?.second
        }

        val composed = boundaries.zipWithNext().mapNotNull { (start, end) ->
            val sprite = composeAssembledSprites(layers.map { spriteAt(it, start) }) ?: return@mapNotNull null
            (end - start) to sprite
        }
        if (composed.isEmpty()) return null
        return anchoredSpriteAnimation("$enemyName · full-growth discharge", composed, loop = true)
    }

    private fun traceRenderedLayer(
        instructionList: Int,
        expectedFrames: Int,
        tileData: ByteArray,
        palette: IntArray,
    ): List<Pair<Int, AssembledSprite?>>? {
        val trace = traceInstructionList(instructionList, expectedFrames)
        if (trace.termination == InstructionTraceTermination.UNSUPPORTED_HANDLER ||
            trace.termination == InstructionTraceTermination.INVALID_DATA ||
            trace.frames.size != expectedFrames
        ) return null
        return trace.frames.map { frame ->
            frame.duration to if (frame.spritemap.entries.isEmpty()) {
                null
            } else {
                renderRenderableFrame(frame.renderableFrame, tileData, palette) ?: return null
            }
        }
    }

    /** Layers are supplied from back to front in painter order. */
    private fun composeAssembledSprites(layers: List<AssembledSprite?>): AssembledSprite? {
        val sprites = layers.filterNotNull()
        if (sprites.isEmpty()) return null
        val minX = sprites.minOf { -it.originX }
        val minY = sprites.minOf { -it.originY }
        val maxX = sprites.maxOf { it.width - it.originX }
        val maxY = sprites.maxOf { it.height - it.originY }
        val width = maxX - minX
        val height = maxY - minY
        if (width <= 0 || height <= 0) return null

        val pixels = IntArray(width * height)
        sprites.forEach { sprite ->
            for (y in 0 until sprite.height) for (x in 0 until sprite.width) {
                val color = sprite.pixels[y * sprite.width + x]
                if (color ushr 24 == 0) continue
                val dx = x - sprite.originX - minX
                val dy = y - sprite.originY - minY
                if (dx in 0 until width && dy in 0 until height) pixels[dy * width + dx] = color
            }
        }
        return AssembledSprite(
            width = width,
            height = height,
            pixels = pixels,
            originX = -minX,
            originY = -minY,
            spritemap = Spritemap(
                entries = sprites.flatMap { it.spritemap.entries },
                snesAddress = sprites.first().spritemap.snesAddress,
            ),
        )
    }

    /**
     * Find the direction table address from the init function, if one exists.
     * Matches the specific pattern: `TAY; LDA $xxxx,y; STA $0F92,x`
     * which is the standard SNES enemy direction table lookup.
     * Returns the 16-bit SNES offset of the table within the AI bank, or null.
     */
    private fun findDirectionTableAddress(rom: ByteArray, initPc: Int): Int? {
        val scanLimit = minOf(120, rom.size - initPc - 5)
        for (i in 0 until scanLimit) {
            val pc = initPc + i
            if (rom[pc].toInt() and 0xFF != 0x9D) continue
            if (rom[pc + 1].toInt() and 0xFF != 0x92) continue
            if (rom[pc + 2].toInt() and 0xFF != 0x0F) continue

            // Found STA $0F92,x — look for the exact pattern:
            // A8       TAY
            // B9 xx xx LDA $xxxx,y
            // 9D 92 0F STA $0F92,x  (we're here)
            if (i >= 4 &&
                rom[pc - 4].toInt() and 0xFF == 0xA8 &&  // TAY
                rom[pc - 3].toInt() and 0xFF == 0xB9) {  // LDA abs,y
                return readU16(rom, pc - 2)
            }
        }
        return null
    }

    /**
     * Try all entries in a direction table and return the spritemap with the
     * widest bounding box. Floor-facing directions produce wider sprites than
     * wall-crawling directions, so this picks the most recognizable orientation.
     */
    private fun findBestDirectionSpritemap(rom: ByteArray, tablePc: Int, aiBank: Int): Spritemap? {
        var bestSmap: Spritemap? = null
        var bestWidth = -1

        for (dir in 0 until 4) {
            if (tablePc + dir * 2 + 1 >= rom.size) break
            val instrListPtr = readU16(rom, tablePc + dir * 2)
            if (instrListPtr == 0) continue

            val smap = findFirstSpritemap(rom, instrListPtr, aiBank) ?: continue

            // Calculate bounding box width
            val minX = smap.entries.minOf { it.xOffset }
            val maxX = smap.entries.maxOf { it.xOffset + (if (it.is16x16) 16 else 8) }
            val width = maxX - minX

            if (width > bestWidth) {
                bestWidth = width
                bestSmap = smap
            }
        }

        return bestSmap
    }

    /**
     * Render a spritemap into an ARGB pixel array using the given tile data and palette.
     *
     * @param spritemap the parsed spritemap to render
     * @param tileData raw decompressed 4bpp tile bytes
     * @param palette 16-color ARGB palette (index 0 = transparent)
     * @return assembled sprite or null on failure
     */
    fun renderSpritemap(
        spritemap: Spritemap,
        tileData: ByteArray,
        palette: IntArray,
        oamPaletteRows: Map<Int, IntArray> = emptyMap(),
        oamTileNumberMode: OamTileNumberMode = OamTileNumberMode.LOW_8,
        oamTileNumberBase: Int = 0,
    ): AssembledSprite? {
        if (spritemap.entries.isEmpty()) return null

        var minX = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var minY = Int.MAX_VALUE
        var maxY = Int.MIN_VALUE

        for (entry in spritemap.entries) {
            val size = if (entry.is16x16) 16 else 8
            minX = minOf(minX, entry.xOffset)
            maxX = maxOf(maxX, entry.xOffset + size)
            minY = minOf(minY, entry.yOffset)
            maxY = maxOf(maxY, entry.yOffset + size)
        }

        val w = maxX - minX
        val h = maxY - minY
        if (w <= 0 || h <= 0) return null

        val pixels = IntArray(w * h)

        // The engine copies source entries to ascending OAM slots. SNES OBJ overlap
        // priority is the reverse of a painter's algorithm: the lower OAM index wins.
        // Draw high indices first so the first source entry is composited on top.
        for (entry in spritemap.entries.asReversed()) {
            val localTile = oamTileNumber(
                entry,
                RenderOptions(
                    oamTileNumberMode = oamTileNumberMode,
                    oamTileNumberBase = oamTileNumberBase,
                ),
            )
            val entryPalette = oamPaletteRows[entry.palRow] ?: palette

            if (entry.is16x16) {
                render16x16Tile(pixels, w, h, minX, minY, entry, localTile, tileData, entryPalette)
            } else {
                render8x8Tile(pixels, w, h, minX, minY, entry, localTile, tileData, entryPalette)
            }
        }

        return AssembledSprite(w, h, pixels, -minX, -minY, spritemap)
    }

    fun renderRenderableFrame(
        frame: RenderableFrame,
        tileData: ByteArray,
        palette: IntArray,
        options: RenderOptions = RenderOptions(),
        extendedTilemapTileData: ByteArray? = null
    ): AssembledSprite? {
        return when (frame) {
            is RenderableFrame.Oam -> renderSpritemap(
                frame.spritemap,
                tileData,
                palette,
                options.oamPaletteRows,
                options.oamTileNumberMode,
                options.oamTileNumberBase,
            )
            is RenderableFrame.Extended -> renderExtendedSpritemap(
                frame.spritemap,
                tileData,
                palette,
                options,
                extendedTilemapTileData
            )
        }
    }

    fun flattenRenderableFrame(frame: RenderableFrame): Spritemap {
        return when (frame) {
            is RenderableFrame.Oam -> frame.spritemap
            is RenderableFrame.Extended -> flattenExtendedSpritemap(frame.spritemap)
        }
    }

    fun flattenExtendedSpritemap(ext: ExtendedSpritemap): Spritemap {
        val entries = ext.children.flatMap { child ->
            when (child) {
                is ExtendedChild.Oam -> child.spritemap.entries.map { entry ->
                    entry.copy(
                        xOffset = entry.xOffset + child.xOffset,
                        yOffset = entry.yOffset + child.yOffset
                    )
                }
                is ExtendedChild.Tilemap -> emptyList()
            }
        }
        return Spritemap(entries, ext.snesAddress)
    }

    fun renderExtendedSpritemap(
        ext: ExtendedSpritemap,
        tileData: ByteArray,
        palette: IntArray,
        options: RenderOptions = RenderOptions(),
        extendedTilemapTileData: ByteArray? = null
    ): AssembledSprite? {
        val flattened = flattenExtendedSpritemap(ext)
        val oamCommands = ext.children.filterIsInstance<ExtendedChild.Oam>()
            .flatMap { buildOamCommands(it, options) }
            .let { commands ->
                // Extended children append all of their entries to ascending OAM
                // slots. Reverse the complete flattened command stream—not merely
                // the child list—when reproducing lower-OAM-index overlap priority.
                if (options.reverseExtendedOamDrawOrder) commands.asReversed() else commands
            }
        val tilemapCommands = buildExtendedTilemapCommands(ext, options)
        val layers = buildExtendedDrawLayers(ext, options, oamCommands, tilemapCommands)
        val commands = layers.flatMap { it.commands }
        if (commands.isEmpty()) return null

        var minX = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var minY = Int.MAX_VALUE
        var maxY = Int.MIN_VALUE

        for (cmd in commands) {
            val size = if (cmd.is16x16) 16 else 8
            minX = minOf(minX, cmd.x)
            maxX = maxOf(maxX, cmd.x + size)
            minY = minOf(minY, cmd.y)
            maxY = maxOf(maxY, cmd.y + size)
        }

        val w = maxX - minX
        val h = maxY - minY
        if (w <= 0 || h <= 0) return null

        val pixels = IntArray(w * h)
        val tilemapData = extendedTilemapTileData ?: tileData

        fun renderLayer(layer: TileDrawLayer) {
            val data = if (layer.usesExtendedTilemapData) tilemapData else tileData
            val layerPalette = if (layer.usesExtendedTilemapData) {
                options.extendedTilemapPalette ?: palette
            } else {
                palette
            }
            val layerPaletteRows = if (layer.usesExtendedTilemapData) {
                options.extendedTilemapPaletteRows
            } else {
                options.oamPaletteRows
            }
            for (cmd in layer.commands) {
                renderTileCommand(pixels, w, h, minX, minY, cmd, data, layerPalette, layerPaletteRows)
            }
        }

        for (layer in layers) {
            renderLayer(layer)
        }

        return AssembledSprite(w, h, pixels, -minX, -minY, flattened)
    }

    private fun buildExtendedDrawLayers(
        ext: ExtendedSpritemap,
        options: RenderOptions,
        oamCommands: List<TileDrawCommand>,
        tilemapCommands: List<TileDrawCommand>
    ): List<TileDrawLayer> {
        options.extendedTilemapOamPrioritySplit?.let { split ->
            // Extended OAM children are copied into ascending OAM slots in source order.
            // Within one OBJ priority, lower OAM indices win overlap, so composite each
            // group in reverse source order. The caller-provided split models the room's
            // BG/OBJ priority boundary without pretending every boss uses the same setup.
            val behind = oamCommands.filter { it.priority < split }.asReversed()
            val inFront = oamCommands.filter { it.priority >= split }.asReversed()
            return listOf(
                TileDrawLayer(behind, usesExtendedTilemapData = false),
                TileDrawLayer(tilemapCommands, usesExtendedTilemapData = true),
                TileDrawLayer(inFront, usesExtendedTilemapData = false),
            ).filter { it.commands.isNotEmpty() }
        }

        if (options.preserveExtendedChildDrawOrder) {
            val layers = mutableListOf<TileDrawLayer>()
            var emittedTilemaps = false
            for (child in ext.children) {
                when (child) {
                    is ExtendedChild.Oam -> {
                        val commands = buildOamCommands(child, options)
                        if (commands.isNotEmpty()) {
                            layers.add(TileDrawLayer(commands, usesExtendedTilemapData = false))
                        }
                    }
                    is ExtendedChild.Tilemap -> if (!emittedTilemaps) {
                        emittedTilemaps = true
                        if (tilemapCommands.isNotEmpty()) {
                            layers.add(TileDrawLayer(tilemapCommands, usesExtendedTilemapData = true))
                        }
                    }
                }
            }
            return layers
        }

        return if (options.extendedTilemapsBehindOam) {
            listOf(
                TileDrawLayer(tilemapCommands, usesExtendedTilemapData = true),
                TileDrawLayer(oamCommands, usesExtendedTilemapData = false)
            )
        } else {
            listOf(
                TileDrawLayer(oamCommands, usesExtendedTilemapData = false),
                TileDrawLayer(tilemapCommands, usesExtendedTilemapData = true)
            )
        }.filter { it.commands.isNotEmpty() }
    }

    private fun buildOamCommands(
        child: ExtendedChild.Oam,
        options: RenderOptions
    ): List<TileDrawCommand> {
        return child.spritemap.entries.map { entry ->
            TileDrawCommand(
                x = entry.xOffset + child.xOffset + options.extendedOamOriginX,
                y = entry.yOffset + child.yOffset + options.extendedOamOriginY,
                tileNum = oamTileNumber(entry, options),
                hFlip = entry.hFlip,
                vFlip = entry.vFlip,
                is16x16 = entry.is16x16,
                paletteRow = entry.palRow,
                priority = entry.priority,
            )
        }
    }

    private fun oamTileNumber(entry: OamEntry, options: RenderOptions): Int {
        return when (options.oamTileNumberMode) {
            OamTileNumberMode.LOW_8 -> entry.tileNum and 0xFF
            OamTileNumberMode.LOW_9 -> entry.tileNum and 0x1FF
            OamTileNumberMode.OR_BASE_LOW_9 -> options.oamTileNumberBase or (entry.tileNum and 0x1FF)
        }
    }

    private fun buildExtendedTilemapCommands(
        ext: ExtendedSpritemap,
        options: RenderOptions
    ): List<TileDrawCommand> {
        val tilemapChildren = ext.children.filterIsInstance<ExtendedChild.Tilemap>()
        if (tilemapChildren.isEmpty()) return emptyList()

        data class PositionedTilemap(val child: ExtendedChild.Tilemap, val row: Int, val col: Int, val run: ExtendedTilemapRun)

        val positionedRuns = tilemapChildren.flatMap { child ->
            child.tilemap.runs.map { run ->
                PositionedTilemap(
                    child = child,
                    row = tilemapDestRow(run.dest),
                    col = tilemapDestCol(run.dest),
                    run = run
                )
            }
        }
        if (positionedRuns.isEmpty()) return emptyList()

        val minRow = if (options.normalizeExtendedTilemaps) positionedRuns.minOf { it.row } else 0
        val minCol = if (options.normalizeExtendedTilemaps) positionedRuns.minOf { it.col } else 0
        val tileLayer = linkedMapOf<Pair<Int, Int>, TileDrawCommand>()

        for (run in positionedRuns) {
            val childX = if (options.ignoreExtendedTilemapChildOffsets) 0 else run.child.xOffset
            val childY = if (options.ignoreExtendedTilemapChildOffsets) 0 else run.child.yOffset
            val y = options.extendedTilemapOriginY + childY + (run.row - minRow) * 8
            val startX = options.extendedTilemapOriginX + childX + (run.col - minCol) * 8
            for ((idx, tileWord) in run.run.tiles.withIndex()) {
                val x = startX + idx * 8
                val key = x to y
                if (isExtendedTilemapBlank(tileWord, options)) {
                    tileLayer.remove(key)
                    continue
                }
                tileLayer[key] = TileDrawCommand(
                    x = x,
                    y = y,
                    tileNum = extendedTilemapTileNumber(tileWord, options),
                    hFlip = (tileWord shr 14) and 1 != 0,
                    vFlip = (tileWord shr 15) and 1 != 0,
                    is16x16 = false,
                    paletteRow = (tileWord shr 10) and 0x7
                )
            }
        }
        return tileLayer.values.toList()
    }

    private fun isExtendedTilemapBlank(tileWord: Int, options: RenderOptions): Boolean =
        (tileWord and 0x03FF) in options.extendedTilemapBlankTiles

    private fun extendedTilemapTileNumber(
        tileWord: Int,
        options: RenderOptions
    ): Int {
        val tileNum = tileWord and 0x03FF
        return if (options.wrapExtendedTilemapTilePage && tileNum in 0x100..0x1FF) {
            tileNum and 0xFF
        } else {
            tileNum
        }
    }

    private fun renderTileCommand(
        pixels: IntArray,
        w: Int,
        h: Int,
        originX: Int,
        originY: Int,
        cmd: TileDrawCommand,
        tileData: ByteArray,
        palette: IntArray,
        paletteRows: Map<Int, IntArray>
    ) {
        val commandPalette = paletteRows[cmd.paletteRow] ?: palette
        if (cmd.is16x16) {
            val subTiles = intArrayOf(
                cmd.tileNum, cmd.tileNum + 1,
                cmd.tileNum + 16, cmd.tileNum + 17
            )
            val subOffsets = arrayOf(
                0 to 0, 8 to 0,
                0 to 8, 8 to 8
            )
            for (si in 0 until 4) {
                val subTile = subTiles[si]
                val (subDx, subDy) = subOffsets[si]
                val adjDx = if (cmd.hFlip) 8 - subDx else subDx
                val adjDy = if (cmd.vFlip) 8 - subDy else subDy
                render8x8TileCommand(
                    pixels, w, h, originX, originY,
                    cmd.copy(
                        x = cmd.x + adjDx,
                        y = cmd.y + adjDy,
                        tileNum = subTile,
                        is16x16 = false
                    ),
                    tileData,
                    commandPalette
                )
            }
        } else {
            render8x8TileCommand(pixels, w, h, originX, originY, cmd, tileData, commandPalette)
        }
    }

    private fun render8x8TileCommand(
        pixels: IntArray,
        w: Int,
        h: Int,
        originX: Int,
        originY: Int,
        cmd: TileDrawCommand,
        tileData: ByteArray,
        palette: IntArray
    ) {
        val tileOffset = cmd.tileNum * RomConstants.BYTES_PER_4BPP_TILE
        if (tileOffset < 0 || tileOffset + RomConstants.BYTES_PER_4BPP_TILE > tileData.size) return

        for (py in 0 until 8) {
            for (px in 0 until 8) {
                val srcX = if (cmd.hFlip) 7 - px else px
                val srcY = if (cmd.vFlip) 7 - py else py
                val ci = readPixelFromTile(tileData, tileOffset, srcX, srcY)
                if (ci == 0) continue

                val dx = cmd.x - originX + px
                val dy = cmd.y - originY + py
                if (dx in 0 until w && dy in 0 until h) {
                    pixels[dy * w + dx] = palette[ci.coerceIn(0, palette.size - 1)] or (0xFF shl 24)
                }
            }
        }
    }

    private fun render8x8Tile(
        pixels: IntArray, w: Int, h: Int,
        originX: Int, originY: Int,
        entry: OamEntry, localTile: Int,
        tileData: ByteArray, palette: IntArray
    ) {
        val tileOffset = localTile * RomConstants.BYTES_PER_4BPP_TILE
        if (tileOffset + RomConstants.BYTES_PER_4BPP_TILE > tileData.size) return

        for (py in 0 until 8) {
            for (px in 0 until 8) {
                val srcX = if (entry.hFlip) 7 - px else px
                val srcY = if (entry.vFlip) 7 - py else py
                val ci = readPixelFromTile(tileData, tileOffset, srcX, srcY)
                if (ci == 0) continue

                val dx = entry.xOffset - originX + px
                val dy = entry.yOffset - originY + py
                if (dx in 0 until w && dy in 0 until h) {
                    pixels[dy * w + dx] = palette[ci.coerceIn(0, palette.size - 1)] or (0xFF shl 24)
                }
            }
        }
    }

    private fun render16x16Tile(
        pixels: IntArray, w: Int, h: Int,
        originX: Int, originY: Int,
        entry: OamEntry, localTile: Int,
        tileData: ByteArray, palette: IntArray
    ) {
        // 16x16 OBJ = 2x2 grid of 8x8 tiles:
        // [N, N+1] top row
        // [N+16, N+17] bottom row
        val subTiles = intArrayOf(
            localTile,      localTile + 1,
            localTile + 16, localTile + 17
        )
        val subOffsets = arrayOf(
            0 to 0, 8 to 0,
            0 to 8, 8 to 8
        )

        for (si in 0 until 4) {
            val subTile = subTiles[si]
            val tileOffset = subTile * RomConstants.BYTES_PER_4BPP_TILE
            if (tileOffset + RomConstants.BYTES_PER_4BPP_TILE > tileData.size) continue

            val (subDx, subDy) = subOffsets[si]
            // With flipping, the sub-tile positions are mirrored
            val adjDx = if (entry.hFlip) 8 - subDx else subDx
            val adjDy = if (entry.vFlip) 8 - subDy else subDy

            for (py in 0 until 8) {
                for (px in 0 until 8) {
                    val srcX = if (entry.hFlip) 7 - px else px
                    val srcY = if (entry.vFlip) 7 - py else py
                    val ci = readPixelFromTile(tileData, tileOffset, srcX, srcY)
                    if (ci == 0) continue

                    val dx = entry.xOffset - originX + adjDx + px
                    val dy = entry.yOffset - originY + adjDy + py
                    if (dx in 0 until w && dy in 0 until h) {
                        pixels[dy * w + dx] = palette[ci.coerceIn(0, palette.size - 1)] or (0xFF shl 24)
                    }
                }
            }
        }
    }

    private fun readPixelFromTile(tileData: ByteArray, tileOffset: Int, px: Int, py: Int): Int {
        val bit = 7 - px
        val bp0 = (tileData[tileOffset + py * 2].toInt() shr bit) and 1
        val bp1 = (tileData[tileOffset + py * 2 + 1].toInt() shr bit) and 1
        val bp2 = (tileData[tileOffset + py * 2 + 16].toInt() shr bit) and 1
        val bp3 = (tileData[tileOffset + py * 2 + 17].toInt() shr bit) and 1
        return bp0 or (bp1 shl 1) or (bp2 shl 2) or (bp3 shl 3)
    }

    private fun tilemapDestOffset(dest: Int): Int = (dest - EXTENDED_TILEMAP_BASE_DEST).coerceAtLeast(0)

    private fun tilemapDestRow(dest: Int): Int = tilemapDestOffset(dest) / 0x40

    private fun tilemapDestCol(dest: Int): Int = (tilemapDestOffset(dest) and 0x3F) / 2

    companion object {
        /** The shared Fune/Namihe AI chooses its idle animation from this bank-A8 pointer table. */
        fun wallSpitterIdleRecord(parser: RomParser, heightTriggered: Boolean, facingRight: Boolean): Int? {
            val slot = (if (heightTriggered) 0xA896DF else 0xA896D7) + (if (facingRight) 2 else 0)
            return initialListRecordAt(parser, slot)
        }

        /** A bank-local pointer to an instruction list that begins with a timed pose. */
        fun initialListRecordAt(parser: RomParser, slot: Int): Int? {
            val pc = parser.snesToPc(slot)
            if (pc + 2 > parser.getRomData().size) return null
            val pointer = parser.readUInt16At(pc)
            if (pointer < 0x8000) return null
            val record = (slot and 0xFF0000) or pointer
            return record.takeIf { parser.snesToPc(it) + 4 <= parser.getRomData().size }
        }

        fun hasSpecialEnemyPreview(speciesId: Int): Boolean =
            speciesId == METROID_SPECIES_ID || speciesId == SUSPENSOR_PLATFORM_SPECIES_ID ||
                speciesId == DRAGON_SPECIES_ID || speciesId == BANG_SPECIES_ID ||
                speciesId == ZEBETITE_SPECIES_ID

        private const val METROID_SPECIES_ID = 0xDD7F
        private const val SUSPENSOR_PLATFORM_SPECIES_ID = 0xD83F
        private const val DRAGON_SPECIES_ID = 0xD4BF
        private const val BANG_SPECIES_ID = 0xDB3F
        private const val ZEBETITE_SPECIES_ID = 0xE27F
        private const val MOTHER_BRAIN_ROOM_ID = 0xDD58
        private const val ZEBETITE_CASING_X = 0x330
        private const val ZEBETITE_CASING_WIDTH = 16
        private const val ZEBETITE_TOP_CAP_Y = 0x50
        private const val ZEBETITE_BOTTOM_CAP_Y = 0x88
        private const val ZEBETITE_CAP_HEIGHT = 8
        private const val DRAGON_BODY_IDLE_LIST = 0xA2E59B
        private const val DRAGON_WINGS_IDLE_LIST = 0xA2E5A1
        private const val BANG_CORE_IDLE_LIST = 0xA3B85A
        private const val BANG_CORE_GROWING_LIST = 0xA3B88A
        private const val BANG_SHELL_IDLE_LIST = 0xA3B9A8
        private const val BANG_SHELL_GROWING_LIST = 0xA3B9D8
        private const val BANG_ELECTRICITY_LIST = 0xA3BA00
        private const val EXTENDED_TILEMAP_BASE_DEST = 0x2000
        private const val MAX_INTERPRETER_OPERATIONS = 512

        /**
         * Exact vanilla entry lists proved by the source parity fixtures. These
         * are deliberately narrow until additional init-AI paths are modeled.
         */
        private val SOURCE_VERIFIED_DEFAULT_INSTRUCTION_LISTS = mapOf(
            0xCEBF to 0xA286AB, // Boyon: idle list after the one-time setup handlers
            0xCFBF to 0xA299AD, // Puyo: init calls SetPuyoInstList with grounded/fast
            0xD03F to 0xA2A3AD, // Owtch: left setup list falls through here
            0xD33F to 0xA2C61C, // Holtz: visible body idle loop (not its flame companion)
            0xD3BF to 0xA2D82C, // Choot: init calls SetChootInstList with idle
            0xD4BF to 0xA2E59B, // Dragon: main body idle, facing left
            0xD73F to 0xA394D6, // Elevator: global standard sprite tiles
            0xD87F to 0xA3A071, // Sbug/roach: direction is selected through a runtime table
            0xD8BF to 0xA3A071, // Sbug/roach alternate VRAM layout, same visual lists
            0xD8FF to 0xA3A745, // Mochtroid: free-floating loop
            0xD93F to 0xA3AA82, // Sidehopper, landed upside-up (init0 = 0)
            0xD97F to 0xA3AFAD, // Dessgeega, landed upside-up (variant index 3)
            0xD9BF to 0xA3B0D1, // Large Sidehopper, landed upside-up
            0xD9FF to 0xA3B0D1, // Tourian/invincible Large Sidehopper, shared visual list
            0xDA3F to 0xA3B23F, // Large Dessgeega, landed upside-up
            0xDCFF to 0xA3E25C, // Zoomer, upside-right (init orientation = 0)
            0xE63F to 0xA886A7, // Evir body: facing is selected relative to Samus
            0xE67F to 0xA8876F, // Evir projectile: normal/attached pose
            0xE83F to 0xA8AC9C, // Magdollite/Lavaman: primary head, idle facing left
            0xE87F to 0xA8B698, // Beetom: crawling facing left visual list
            0xEABF to 0xA8E9FA, // Kihunter green body: idling facing left
            0xEAFF to 0xA8EA4E, // Kihunter green wings: flapping facing left
            0xEB3F to 0xA8E9FA, // Kihunter gold body: shared body animation data
            0xEB7F to 0xA8EA4E, // Kihunter gold wings: shared wing animation data
            0xEBBF to 0xA8E9FA, // Kihunter red body: shared body animation data
            0xEBFF to 0xA8EA4E, // Kihunter red wings: shared wing animation data
            0xE1FF to 0xA6F061, // Ceres steam, visible up animation
            0xE27F to 0xA6FDCC, // Big zebetite, HP >= 800
            0xE8FF to 0xA8C6E5, // Powered work robot: native initial standing pose
            0xE93F to 0xA8C6D3, // Deactivated work robot: neutral pose selected by init0 = 0
            0xECBF to 0xA9CFA2, // Baby Metroid cutscene, initial animation
            0xECFF to 0xA98C69, // Mother Brain falling tubes, bottom-left
            0xED7F to 0xA9ECE3, // Sidehopper corpse: initially alive, idle (parameter 1 = 0)
            0xEDBF to 0xA9ECE3, // Sidehopper corpse alternate graphics, same behavior
            0xEDFF to 0xA9ECF5, // Zoomer corpse, parameter 1 = 0
            0xEE3F to 0xA9ED07, // Ripper corpse, parameter 1 = 0
            0xEE7F to 0xA9ED13, // Skree corpse, parameter 1 = 0
            0xF653 to 0xB2FB64, // Grey walking Space Pirate, facing left (init0 bit 0 = 0)
        )

        /**
         * Exact source-label boundaries for defaults that end in a state handler
         * rather than an instruction-language loop. Without this bound the generic
         * tracer can fall through into the adjacent labeled action.
         */
        private val SOURCE_VERIFIED_DEFAULT_FRAME_COUNTS = mapOf(
            0xCEBF to 4,
            0xD33F to 4,
            0xD4BF to 1,
            0xD8FF to 4,
            0xD93F to 4,
            0xD97F to 4,
            0xD9BF to 4,
            0xD9FF to 4,
            0xDA3F to 4,
            0xE27F to 1,
            0xE8FF to 1,
            0xE93F to 1,
            0xEABF to 3,
            0xEAFF to 3,
            0xEB3F to 3,
            0xEB7F to 3,
            0xEBBF to 3,
            0xEBFF to 3,
        )

        /** Handlers whose exact operand widths and linear behavior source parity proves. */
        private val SOURCE_VERIFIED_LINEAR_HANDLERS = mapOf(
            0xA3AA68 to 2, // Sidehopper: queue sound [[Y]]
            0xA3AAFE to 0, // Sidehopper: ready to hop
            0xA3BA78 to 0, // Bang: queue acquired-suit sound
            0xA3BAA8 to 0, // Bang: finished-growing flag = 1
            0xA2C6D2 to 0, // Holtz: animation finished flag = 1
            0xA2C6DD to 0, // Holtz: hide flame companion
            0xA2C6E8 to 0, // Holtz: show flame companion
            0xA2E5FB to 0, // Dragon: animation finished flag = 1
            0xA3E660 to 2, // Crawler/Zoomer: function = [[Y]]
            0xA6F11D to 0, // Ceres steam: intangible and invisible
            0xA6F135 to 0, // Ceres steam: tangible and visible
            0xA88173 to 0, // Beetom: enable off-screen processing
            0xA8AE12 to 2, // Magdollite: queue sound [[Y]]
            0xA8AE26 to 0, // Magdollite: move down 2 pixels
            0xA8AE3A to 0, // Magdollite: set waiting flag
            0xA8AE45 to 0, // Magdollite: move pillar down 1 pixel
            0xA8AE50 to 0, // Magdollite: move pillar up 1 pixel
            0xA8AE64 to 0, // Magdollite: move down and reveal slaves
            0xA8AEBA to 0, // Magdollite: set cooldown timer
            0xA8AECA to 0, // Magdollite: shift right hand
            0xA8AEE4 to 0, // Magdollite: shift left hand
            0xA8AEFE to 0, // Magdollite: spawn lava projectile
            0xA8AF18 to 0, // Magdollite: restore right hand position
            0xA8AF44 to 0, // Magdollite: restore left hand position
            0xA8F5E4 to 0, // Kihunter: begin hop movement
            0xA8F67F to 0, // Kihunter: finish landing / acid animation
            0xA8F6D2 to 0, // Kihunter: fire acid facing left
            0xA8F6D8 to 0, // Kihunter: fire acid facing right
            0xA8CD09 to 0, // Work robot: move left, handling wall/fall
            0xA8CECF to 0, // Work robot: move right, handling wall/fall
            0xA8D091 to 0, // Work robot: play movement sound if on screen
            0xA8D0C6 to 0, // Work robot: try shooting down-right
            0xA8D0D2 to 0, // Work robot: try shooting up-left
            0xA8D100 to 0, // Work robot: try shooting right
            0xA8D107 to 0, // Work robot: try shooting left
            0xA8D131 to 0, // Work robot: try shooting down-left
            0xA8D13D to 0, // Work robot: go to the left-facing walking list
            0xA8D16B to 0, // Work robot: try shooting up-right
            0xB2FCB8 to 2, // Walking pirate: function = [[Y]]
        )

        /** Source handlers which unconditionally replace the list pointer. */
        private val SOURCE_VERIFIED_GOTO_HANDLERS = mapOf(
            0xA9CFB4 to 0xA9CFA2, // Baby Metroid: go to initial animation
        )

        private val SUSPENSOR_PLATFORM_SPRITEMAP_ADDRS = intArrayOf(
            0xA3A021,
            0xA3A02D,
            0xA3A039,
            0xA3A045
        )
    }

    private fun readS16(data: ByteArray, offset: Int): Int {
        val word = readU16(data, offset)
        return if (word >= 0x8000) word - 0x10000 else word
    }

    /**
     * Scan the init function for `STA $0F92,x` and trace back to find the
     * instruction list pointer value. Also follows JSR calls within the AI bank,
     * including cross-function tracing for indirect stores (LDA abs,x pattern).
     */
    private fun findInstructionListPointer(rom: ByteArray, initPc: Int, aiBank: Int): Int? {
        // First try the main init function
        val result = scanForInstrListPtr(rom, initPc, aiBank)
        if (result != null) return result

        // If not found, follow BRA (80 xx) at the start — boss sub-entities
        // may branch into a sibling entity's init code
        if (rom[initPc].toInt() and 0xFF == 0xAE && // LDX $xxxx
            rom[initPc + 3].toInt() and 0xFF == 0x80) { // BRA rel8
            val rel = rom[initPc + 4].toInt() // signed byte
            val braTarget = initPc + 5 + rel
            if (braTarget > 0 && braTarget + 10 < rom.size) {
                val braResult = scanForInstrListPtr(rom, braTarget, aiBank)
                if (braResult != null) return braResult
                val braAbsResult = scanForAbsoluteInstrListStore(rom, braTarget, aiBank)
                if (braAbsResult != null) return braAbsResult
            }
        }

        // If not found, follow JSR calls in the first 80 bytes
        val jsrLimit = minOf(80, rom.size - initPc - 2)
        for (i in 0 until jsrLimit) {
            val pc = initPc + i
            if (rom[pc].toInt() and 0xFF == 0x20) { // JSR abs
                val jsrTarget = readU16(rom, pc + 1)
                val jsrPc = romParser.snesToPc((aiBank shl 16) or jsrTarget)
                if (jsrPc >= 0 && jsrPc + 10 < rom.size) {
                    val jsrResult = scanForInstrListPtr(rom, jsrPc, aiBank)
                    if (jsrResult != null) return jsrResult

                    // Cross-function trace: the JSR target may load from an
                    // enemy instance variable (LDA abs,x; STA $0F92,x).
                    // Trace back to the caller to find where that var was set.
                    val varOffset = scanForIndirectVar(rom, jsrPc)
                    if (varOffset != null) {
                        val crossRef = traceVarSetInCaller(rom, initPc, aiBank, varOffset)
                        if (crossRef != null) return crossRef
                    }
                }
            }
        }

        // Some init functions store to an enemy variable (e.g. $7E:7800,x) early,
        // then load from it and store to $0F92,x much later (past 120 bytes).
        // Scan with a wider range for indirect var patterns in the init function itself.
        val varRef = scanForIndirectVar(rom, initPc, scanRange = 200)
        if (varRef != null) {
            val crossRef = traceVarSetInCaller(rom, initPc, aiBank, varRef)
            if (crossRef != null) return crossRef
        }

        // Boss sub-entities: init code may use absolute STA $xxxx (opcode 8D)
        // to a fixed enemy slot address instead of indexed STA $0F92,x.
        // The instruction list is at offset +$1A within each 64-byte enemy slot
        // (slots at $0F78, $0FB8, $0FF8, $1038, ...).
        val absResult = scanForAbsoluteInstrListStore(rom, initPc, aiBank)
        if (absResult != null) return absResult

        return null
    }

    /**
     * Scan for `LDA #imm; STA $xxxx` where $xxxx is the instruction list
     * address in a fixed enemy slot (offset +$1A from a slot base).
     * Used by boss sub-entities that know their slot assignment at compile time.
     */
    private fun scanForAbsoluteInstrListStore(rom: ByteArray, startPc: Int, aiBank: Int): Int? {
        val scanLimit = minOf(120, rom.size - startPc - 5)
        for (i in 0 until scanLimit) {
            val pc = startPc + i
            // Look for STA $xxxx (8D xx xx)
            if (rom[pc].toInt() and 0xFF != 0x8D) continue
            val dest = readU16(rom, pc + 1)
            // Check if dest is at instruction list offset (+$1A) within an enemy slot
            // Enemy slots: base $0F78 + n * $40, instruction list at base + $1A
            if (dest < 0x0F92 || dest > 0x1200) continue
            if ((dest - 0x0F78) % 0x40 != 0x1A) continue
            // Found a store to an instruction list slot — trace back for the value
            val result = traceValueSource(rom, pc, i, aiBank)
            if (result != null) return result
        }
        return null
    }

    private data class IndirectVarRef(val address: Int, val isLong: Boolean)

    /**
     * In a subroutine, find a load-then-store pattern to $0F92,x and return
     * the source variable address. Handles both absolute (BD) and long (BF)
     * addressing modes — bank $7E enemy vars use long addressing.
     */
    private fun scanForIndirectVar(rom: ByteArray, startPc: Int, scanRange: Int = 60): IndirectVarRef? {
        val scanLimit = minOf(scanRange, rom.size - startPc - 7)
        for (i in 0 until scanLimit) {
            val pc = startPc + i
            if (rom[pc].toInt() and 0xFF != 0x9D) continue
            if (rom[pc + 1].toInt() and 0xFF != 0x92) continue
            if (rom[pc + 2].toInt() and 0xFF != 0x0F) continue

            // BF xx xx xx = LDA long,x (4-byte instruction, bank $7E enemy vars)
            for (back in 4..8) {
                if (i >= back && rom[pc - back].toInt() and 0xFF == 0xBF) {
                    val addr = readU16(rom, pc - back + 1) or
                        ((rom[pc - back + 3].toInt() and 0xFF) shl 16)
                    return IndirectVarRef(addr, isLong = true)
                }
            }
            // BD xx xx = LDA abs,x (3-byte instruction)
            for (back in 3..6) {
                if (i >= back && rom[pc - back].toInt() and 0xFF == 0xBD) {
                    return IndirectVarRef(readU16(rom, pc - back + 1), isLong = false)
                }
            }
        }
        return null
    }

    /**
     * In the caller (init function), find a store to the same variable
     * and trace back to find the source value. Handles both STA abs,x (9D)
     * and STA long,x (9F) addressing modes.
     */
    private fun traceVarSetInCaller(rom: ByteArray, callerPc: Int, aiBank: Int, varRef: IndirectVarRef): Int? {
        val scanLimit = minOf(160, rom.size - callerPc - 7)

        for (i in 0 until scanLimit) {
            val pc = callerPc + i
            if (varRef.isLong) {
                if (rom[pc].toInt() and 0xFF != 0x9F) continue
                if (pc + 3 >= rom.size) continue
                val addr = readU16(rom, pc + 1) or
                    ((rom[pc + 3].toInt() and 0xFF) shl 16)
                if (addr != varRef.address) continue
            } else {
                if (rom[pc].toInt() and 0xFF != 0x9D) continue
                val addr = readU16(rom, pc + 1)
                if (addr != varRef.address) continue
            }

            val result = traceValueSource(rom, pc, i, aiBank)
            if (result != null) return result
        }
        return null
    }

    /**
     * Common value-source tracing: given a STA instruction at [staPc],
     * search the preceding bytes for an LDA pattern that reveals the value.
     */
    private fun traceValueSource(rom: ByteArray, staPc: Int, offsetFromStart: Int, aiBank: Int): Int? {
        for (back in 3..10) {
            if (offsetFromStart < back) continue
            val src = staPc - back
            val op = rom[src].toInt() and 0xFF
            when (op) {
                0xA9 -> return readU16(rom, src + 1)          // LDA #$xxxx
                0xB9 -> {                                      // LDA $xxxx,y (table)
                    val tableAddr = readU16(rom, src + 1)
                    val tablePc = romParser.snesToPc((aiBank shl 16) or tableAddr)
                    if (tablePc >= 0 && tablePc + 1 < rom.size)
                        return readU16(rom, tablePc)
                }
                0xA0 -> {                                      // LDY #$xxxx then TYA
                    val possibleTya = rom.getOrNull(staPc - 1)?.toInt()?.and(0xFF)
                    if (possibleTya == 0x98 || back == 3)
                        return readU16(rom, src + 1)
                }
            }
        }
        // Also check TYA (98) immediately before the STA, with LDY #imm earlier
        if (offsetFromStart >= 1 && rom[staPc - 1].toInt() and 0xFF == 0x98) {
            for (j in 2..30) {
                if (offsetFromStart >= j && rom[staPc - j].toInt() and 0xFF == 0xA0) {
                    return readU16(rom, staPc - j + 1)
                }
            }
        }
        return null
    }

    private fun scanForInstrListPtr(rom: ByteArray, startPc: Int, aiBank: Int): Int? {
        val scanLimit = minOf(120, rom.size - startPc - 5)

        for (i in 0 until scanLimit) {
            val pc = startPc + i
            // Look for STA $0F92,x = 9D 92 0F
            if (rom[pc].toInt() and 0xFF != 0x9D) continue
            if (rom[pc + 1].toInt() and 0xFF != 0x92) continue
            if (rom[pc + 2].toInt() and 0xFF != 0x0F) continue

            // Found STA $0F92,x. Trace back for the value source.
            val result = traceValueSource(rom, pc, i, aiBank)
            if (result != null) return result
        }

        return null
    }

    private fun findFirstSpritemap(
        rom: ByteArray, instrListPtr: Int, aiBank: Int, tileCount: Int = Int.MAX_VALUE
    ): Spritemap? {
        return findFirstSpritemapImpl(rom, instrListPtr, aiBank, tileCount, depth = 0)
    }

    private fun findFirstSpritemapImpl(
        rom: ByteArray, instrListPtr: Int, aiBank: Int, tileCount: Int, depth: Int
    ): Spritemap? {
        val ilPc = romParser.snesToPc((aiBank shl 16) or instrListPtr)
        if (ilPc < 0) return null

        // Format A: [timer(2), spritemap_ptr(2)] — standard
        // Entries with timer >= 0x8000 are handler/control opcodes (skipped).
        // Spritemap pointers must be in the LoROM ROM range ($8000-$FFFF) since
        // addresses $0000-$7FFF are WRAM/hardware on SNES, not valid data locations.
        var offset = 0
        for (frame in 0 until 64) {
            if (ilPc + offset + 3 >= rom.size) break
            val word0 = readU16(rom, ilPc + offset)
            val word1 = readU16(rom, ilPc + offset + 2)
            offset += 4

            if (word0 == 0 && word1 == 0) break
            if (word0 >= 0x8000) continue
            if (word0 == 0) continue
            if (word1 < 0x8000) continue

            val smapSnes = (aiBank shl 16) or word1
            val (_, smap) = parseRenderableSpritemap(smapSnes) ?: continue
            if (spritemapFitsTileData(smap, tileCount)) return smap
        }

        // Some enemies (e.g. Sidehopper) use a 2-level AI structure where handler
        // params in the first instruction list point to secondary instruction lists
        // that contain the actual animation frames. Follow handler params one level deep.
        if (depth < 1) {
            offset = 0
            for (frame in 0 until 16) {
                if (ilPc + offset + 3 >= rom.size) break
                val word0 = readU16(rom, ilPc + offset)
                val word1 = readU16(rom, ilPc + offset + 2)
                offset += 4

                if (word0 == 0 && word1 == 0) break
                // Handler entry: word0 >= 0x8000, param (word1) is a valid LoROM address
                if (word0 >= 0x8000 && word1 in 0x8000..0xFFFF) {
                    val sub = findFirstSpritemapImpl(rom, word1, aiBank, tileCount, depth + 1)
                    if (sub != null && sub.entries.size >= 3 && isPlausibleSpritemap(sub)
                        && spritemapFitsTileData(sub, tileCount)) return sub
                }
            }
        }

        // Format B fallback: try word1/word0 as direct spritemap addresses.
        // Use strict validation to avoid matching random ROM data.
        offset = 0
        for (frame in 0 until 64) {
            if (ilPc + offset + 3 >= rom.size) break
            val word0 = readU16(rom, ilPc + offset)
            val word1 = readU16(rom, ilPc + offset + 2)
            offset += 4

            if (word0 == 0 && word1 == 0) break

            // Try word1 as spritemap (handler's param may be a spritemap pointer)
            if (word1 > 0 && word1 < 0x8000) {
                val smapSnes = (aiBank shl 16) or word1
                val (_, smap) = parseRenderableSpritemap(smapSnes) ?: continue
                if (isPlausibleSpritemap(smap)) return smap
            }
            // Try word0 as spritemap
            if (word0 > 0) {
                val smapSnes = (aiBank shl 16) or word0
                val (_, smap) = parseRenderableSpritemap(smapSnes) ?: continue
                if (isPlausibleSpritemap(smap)) return smap
            }
        }

        return null
    }

    private fun parseRenderableSpritemap(
        snesAddr: Int,
        allowEmpty: Boolean = false,
    ): Pair<RenderableFrame, Spritemap>? {
        val frame = parseRenderableFrame(snesAddr) ?: return null
        val flattened = flattenRenderableFrame(frame)
        if (!allowEmpty && flattened.entries.isEmpty()) return null
        return frame to flattened
    }

    /**
     * Check if all tile indices in the spritemap would fit within [tileCount] tiles
     * arranged in a 16-tile-wide VRAM grid. Used to validate direction table results.
     */
    private fun spritemapFitsTileData(smap: Spritemap, tileCount: Int): Boolean {
        for (entry in smap.entries) {
            val local = entry.tileNum and 0xFF
            if (entry.is16x16) {
                // 16x16 uses tiles [N, N+1, N+16, N+17]
                val maxTile = maxOf(local + 1, local + 17)
                if (maxTile >= tileCount) return false
            } else {
                if (local >= tileCount) return false
            }
        }
        return true
    }

    /**
     * Validate that a parsed spritemap looks like real sprite data, not random code bytes.
     * Used to filter false positives in Format B fallback.
     */
    private fun isPlausibleSpritemap(smap: Spritemap): Boolean {
        if (smap.entries.size > 24) return false
        val nameTableBits = smap.entries.map { it.tileNum and 0x100 }.toSet()
        // All entries should use the same name table (0 or 1)
        if (nameTableBits.size > 1) return false
        // Bounding box should be reasonable
        val minX = smap.entries.minOf { it.xOffset }
        val maxX = smap.entries.maxOf { it.xOffset + (if (it.is16x16) 16 else 8) }
        val minY = smap.entries.minOf { it.yOffset }
        val maxY = smap.entries.maxOf { it.yOffset + (if (it.is16x16) 16 else 8) }
        if (maxX - minX > 128 || maxY - minY > 128) return false
        return true
    }

    /**
     * Build a [SpriteAnimation] from an enemy's instruction list frames.
     * Renders each frame's spritemap using the provided tile data and palette.
     *
     * @param speciesId  Enemy species ID (hex offset in bank $A0)
     * @param tileData   Raw 4bpp tile bytes for this enemy
     * @param palette    16-color ARGB palette (index 0 = transparent)
     * @param enemyName  Human-readable name for the animation
     * @return SpriteAnimation with rendered frames, or null if no frames found
     */
    fun buildAnimation(
        speciesId: Int,
        tileData: ByteArray,
        palette: IntArray,
        enemyName: String = "Enemy 0x${speciesId.toString(16).uppercase()}"
    ): SpriteAnimation? {
        val rawFrames = findAnimationFrames(speciesId)
        if (rawFrames.isEmpty()) return null

        val animFrames = rawFrames.mapNotNull { frame ->
            val assembled = renderRenderableFrame(frame.renderableFrame, tileData, palette) ?: return@mapNotNull null
            SpriteAnimationFrame(
                pixels = assembled.pixels,
                width = assembled.width,
                height = assembled.height,
                durationTicks = frame.duration,
                label = "$enemyName Frame"
            )
        }
        if (animFrames.isEmpty()) return null

        return SpriteAnimation(
            name = enemyName,
            frames = animFrames,
            loop = true
        )
    }

    /** Render an explicitly source-routed ordinary-enemy action. */
    fun buildSourceAnimation(
        definition: SourceEnemyAnimations.Definition,
        tileData: ByteArray,
        palette: IntArray,
    ): SpriteAnimation? {
        data class Pending(
            val layers: List<AssembledSprite>,
            val duration: Int,
            val label: String,
        )

        val contextSprites = definition.contextInstructionList?.let { address ->
            val trace = traceInstructionList(address, maxFrames = definition.contextExpectedFrames)
            if (trace.termination == InstructionTraceTermination.UNSUPPORTED_HANDLER ||
                trace.termination == InstructionTraceTermination.INVALID_DATA ||
                trace.frames.size != definition.contextExpectedFrames) return null
            trace.frames.map { frame ->
                renderRenderableFrame(frame.renderableFrame, tileData, palette) ?: return null
            }
        }.orEmpty()

        val pending = mutableListOf<Pending>()
        var actionFrameIndex = 0
        definition.instructionLists.zip(definition.expectedFramesPerList)
            .forEachIndexed { listIndex, (address, expectedFrames) ->
                // The parity manifest pins the exact frame count belonging to each
                // source label. Stop on that boundary: several vanilla lists then
                // execute a state handler or intentionally fall through into the
                // next labeled list.
                val trace = traceInstructionList(address, maxFrames = expectedFrames)
                if (trace.termination == InstructionTraceTermination.UNSUPPORTED_HANDLER ||
                    trace.termination == InstructionTraceTermination.INVALID_DATA ||
                    trace.frames.size != expectedFrames) return null
                trace.frames.forEachIndexed { frameIndex, frame ->
                    val rawSprite = renderRenderableFrame(frame.renderableFrame, tileData, palette) ?: return null
                    val sprite = if (definition.speciesId == ZEBETITE_SPECIES_ID) {
                        composeZebetitePreview(rawSprite)
                    } else {
                        rawSprite
                    }
                    val context = contextSprites.getOrNull(actionFrameIndex % contextSprites.size.coerceAtLeast(1))
                    val layers = if (context == null) {
                        listOf(sprite)
                    } else if (definition.contextOnTop) {
                        listOf(sprite, context)
                    } else {
                        listOf(context, sprite)
                    }
                    pending += Pending(
                        layers,
                        frame.duration,
                        "${definition.name} ${listIndex + 1}.${frameIndex + 1}",
                    )
                    actionFrameIndex++
                }
            }
        if (pending.isEmpty()) return null

        val sprites = pending.flatMap { it.layers }
        val minX = sprites.minOf { -it.originX }
        val minY = sprites.minOf { -it.originY }
        val maxX = sprites.maxOf { it.width - it.originX }
        val maxY = sprites.maxOf { it.height - it.originY }
        val width = maxX - minX
        val height = maxY - minY
        if (width <= 0 || height <= 0) return null

        val frames = pending.map { frame ->
            val pixels = IntArray(width * height)
            frame.layers.forEach { sprite ->
                for (y in 0 until sprite.height) for (x in 0 until sprite.width) {
                    val color = sprite.pixels[y * sprite.width + x]
                    if (color ushr 24 == 0) continue
                    val dx = x - sprite.originX - minX
                    val dy = y - sprite.originY - minY
                    if (dx in 0 until width && dy in 0 until height) pixels[dy * width + dx] = color
                }
            }
            SpriteAnimationFrame(pixels, width, height, frame.duration, frame.label)
        }
        return SpriteAnimation(definition.name, frames, definition.loop)
    }

    private fun buildSuspensorPlatformAnimation(
        tileData: ByteArray,
        palette: IntArray,
        enemyName: String
    ): SpriteAnimation? {
        val frames = mutableListOf<SpriteAnimationFrame>()
        for (idx in SUSPENSOR_PLATFORM_SPRITEMAP_ADDRS.indices) {
            val addr = SUSPENSOR_PLATFORM_SPRITEMAP_ADDRS[idx]
            val smap = parseSpritemap(addr) ?: continue
            val assembled = renderSpritemap(smap, tileData, palette) ?: continue
            frames.add(SpriteAnimationFrame(
                pixels = assembled.pixels,
                width = assembled.width,
                height = assembled.height,
                durationTicks = 10,
                label = "$enemyName Frame ${idx + 1}"
            ))
        }
        if (frames.isEmpty()) return null
        return SpriteAnimation(enemyName, frames, loop = true)
    }

    /**
     * Interpret the source-verified subset of the vanilla enemy instruction
     * language. Unknown handlers stop with an explicit status so callers never
     * mistake a guessed width for a successful trace.
     */
    private fun traceInstructionList(
        startSnesAddr: Int,
        maxFrames: Int,
    ): InstructionTrace {
        val rom = romParser.getRomData()
        val bank = startSnesAddr and 0xFF0000
        val frames = mutableListOf<AnimationFrame>()
        val handlers = mutableListOf<Int>()
        val visited = mutableSetOf<Long>()
        var address = startSnesAddr
        var loopCounter = 0

        fun finish(termination: InstructionTraceTermination): InstructionTrace =
            InstructionTrace(frames, handlers, termination, address)

        fun pcFor(snesAddress: Int, bytes: Int): Int? {
            val pc = romParser.snesToPc(snesAddress)
            return pc.takeIf { it >= 0 && it + bytes <= rom.size }
        }

        fun wordAt(snesAddress: Int): Int? =
            pcFor(snesAddress, 2)?.let { readU16(rom, it) }

        fun byteAt(snesAddress: Int): Int? =
            pcFor(snesAddress, 1)?.let { rom[it].toInt() and 0xFF }

        fun advance(bytes: Int) {
            address = bank or (((address and 0xFFFF) + bytes) and 0xFFFF)
        }

        repeat(MAX_INTERPRETER_OPERATIONS) {
            val state = ((address.toLong() and 0xFFFFFFL) shl 16) or (loopCounter.toLong() and 0xFFFF)
            if (!visited.add(state)) return finish(InstructionTraceTermination.LOOP)

            val opcode = wordAt(address) ?: return finish(InstructionTraceTermination.INVALID_DATA)
            if (opcode < 0x8000) {
                val spritemapPointer = wordAt(bank or (((address and 0xFFFF) + 2) and 0xFFFF))
                    ?: return finish(InstructionTraceTermination.INVALID_DATA)
                val spritemapAddress = bank or spritemapPointer
                val (renderable, flattened) = parseRenderableSpritemap(spritemapAddress, allowEmpty = true)
                    ?: return finish(InstructionTraceTermination.INVALID_DATA)
                frames += AnimationFrame(opcode, flattened, renderable)
                advance(4)
                if (frames.size >= maxFrames) {
                    return finish(InstructionTraceTermination.FRAME_LIMIT)
                }
                return@repeat
            }

            val handlerAddress = bank or opcode
            handlers += handlerAddress
            SOURCE_VERIFIED_GOTO_HANDLERS[handlerAddress]?.let { target ->
                address = target
                return@repeat
            }
            SOURCE_VERIFIED_LINEAR_HANDLERS[handlerAddress]?.let { operandBytes ->
                advance(2 + operandBytes)
                return@repeat
            }

            when (opcode) {
                0x807C -> return finish(InstructionTraceTermination.DELETE)
                0x808A -> advance(4) // call function [[Y]]
                0x809C -> advance(6) // call function [[Y]] with A = [[Y] + 2]
                0x80ED -> { // go to [[Y]]
                    val target = wordAt(bank or (((address and 0xFFFF) + 2) and 0xFFFF))
                        ?: return finish(InstructionTraceTermination.INVALID_DATA)
                    address = bank or target
                }
                0x80F2 -> { // go to Y + signed byte [[Y]]
                    val operandAddress = bank or (((address and 0xFFFF) + 2) and 0xFFFF)
                    val relative = byteAt(operandAddress)
                        ?: return finish(InstructionTraceTermination.INVALID_DATA)
                    val signed = if (relative >= 0x80) relative - 0x100 else relative
                    address = bank or (((operandAddress and 0xFFFF) + signed) and 0xFFFF)
                }
                0x8108, 0x8110 -> { // decrement timer; branch while non-zero
                    loopCounter = (loopCounter - 1) and 0xFFFF
                    if (loopCounter != 0) {
                        val target = wordAt(bank or (((address and 0xFFFF) + 2) and 0xFFFF))
                            ?: return finish(InstructionTraceTermination.INVALID_DATA)
                        address = bank or target
                    } else {
                        advance(4)
                    }
                }
                0x8118 -> { // decrement timer; relative branch while non-zero
                    loopCounter = (loopCounter - 1) and 0xFFFF
                    if (loopCounter != 0) {
                        val operandAddress = bank or (((address and 0xFFFF) + 2) and 0xFFFF)
                        val relative = byteAt(operandAddress)
                            ?: return finish(InstructionTraceTermination.INVALID_DATA)
                        val signed = if (relative >= 0x80) relative - 0x100 else relative
                        address = bank or (((operandAddress and 0xFFFF) + signed) and 0xFFFF)
                    } else {
                        advance(3)
                    }
                }
                0x8123 -> { // timer = [[Y]]
                    loopCounter = wordAt(bank or (((address and 0xFFFF) + 2) and 0xFFFF))
                        ?: return finish(InstructionTraceTermination.INVALID_DATA)
                    advance(4)
                }
                0x812C -> advance(4) // skip the next instruction word
                0x812F -> return finish(InstructionTraceTermination.SLEEP)
                0x813A -> return finish(InstructionTraceTermination.WAIT)
                0x814B -> advance(9) // seven-byte VRAM-transfer operand
                0x8173, 0x817D -> advance(2) // off-screen processing flag
                else -> return finish(InstructionTraceTermination.UNSUPPORTED_HANDLER)
            }
        }
        return finish(InstructionTraceTermination.OPERATION_LIMIT)
    }

    private fun parseAnimationFrames(
        rom: ByteArray, instrListPtr: Int, aiBank: Int, maxFrames: Int
    ): List<AnimationFrame> {
        val ilPc = romParser.snesToPc((aiBank shl 16) or instrListPtr)
        if (ilPc < 0) return emptyList()

        val frames = mutableListOf<AnimationFrame>()
        val seenPtrs = mutableSetOf<Int>()
        var offset = 0

        for (frame in 0 until maxFrames) {
            if (ilPc + offset + 3 >= rom.size) break
            val word0 = readU16(rom, ilPc + offset)
            val word1 = readU16(rom, ilPc + offset + 2)
            offset += 4

            if (word0 == 0 && word1 == 0) break
            // GOTO opcode — stop to avoid infinite loop
            if (word0 == 0x8000) break
            if (word0 >= 0x8000) continue

            if (word1 in seenPtrs) continue
            seenPtrs.add(word1)

            val smapSnes = (aiBank shl 16) or word1
            val (renderableFrame, smap) = parseRenderableSpritemap(smapSnes) ?: continue
            frames.add(AnimationFrame(word0, smap, renderableFrame))
        }
        return frames
    }

}
