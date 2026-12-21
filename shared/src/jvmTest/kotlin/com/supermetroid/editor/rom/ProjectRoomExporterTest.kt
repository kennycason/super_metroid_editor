package com.supermetroid.editor.rom

import com.supermetroid.editor.data.EnemyChange
import com.supermetroid.editor.data.RoomHeaderChange
import com.supermetroid.editor.data.RoomRepository
import com.supermetroid.editor.data.SaveStationSpawnChange
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.ScrollChange
import com.supermetroid.editor.data.ScrollCommand
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TileEdit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ProjectRoomExporterTest {
    @Test
    fun `native animal init preserves authored flags while custom AI retains the legacy instruction default`() {
        for (custom in listOf(false, true)) {
            val rom = TestRomHelper.requireRomBytes().copyOf()
            val parser = RomParser(rom)
            val project = SmEditProject(romPath = "base.smc")
            val room = project.getOrCreateRoom(0xDE23)
            val population = listOf(
                RomParser.EnemyEntry(0xE5BF, 48, 128, 0, 0x0C00, extra3 = 0x1202),
                RomParser.EnemyEntry(0xE5FF, 128, 120, 0, 0x0C00, extra2 = 1),
            ) + List(4) { RomParser.EnemyEntry(0xE5FF, 128, 120, 0, 0x0D00, extra2 = 0x8001) }
            if (custom) {
                rom[parser.snesToPc(0xA0E5BF) + 12] = 0xA8.toByte()
                rom[parser.snesToPc(0xA0E5FF) + 0x12] = 0
            }
            population.forEach { e -> room.enemyChanges += EnemyChange("add", e.id, e.x, e.y,
                initParam = e.initParam, properties = e.properties, extra2 = e.extra2, extra3 = e.extra3) }
            ProjectRoomExporter(project, parser, rom).exportRooms()
            val header = requireNotNull(parser.readRoomHeader(room.roomId))
            val expected = if (custom) population.map { it.copy(properties = it.properties or 0x2000) } else population
            assertEquals(expected, parser.parseEnemyPopulation(header.enemySetPtr))
            assertEquals(listOf(0xE5BF, 0xE5FF), parser.parseEnemyGfxSet(header.enemyGfxPtr).map { it.speciesId })
        }
    }

    @Test
    fun `Turtle family inherits all four baby graphics in source completion and legacy export`() {
        val rom = TestRomHelper.requireRomBytes().copyOf()
        val parser = RomParser(rom)
        val native = parser.parseEnemyPopulation(requireNotNull(parser.readRoomHeader(0xD055)).enemySetPtr)
        val family = native.map { it.copy(x = it.x - 344, y = 400) }
        assertEquals(setOf(0xCF7F), parser.inheritedEnemyGraphicsSpecies(family + family))
        for (entries in listOf(family.drop(1), family.dropLast(1), family.reversed(), family + family.last())) {
            assertTrue(parser.inheritedEnemyGraphicsSpecies(entries).isEmpty())
        }
        for (id in listOf(0xCF3F, 0xCF7F)) {
            val pc = parser.snesToPc(0xA00000 or id) + 0x12
            val original = rom[pc]; rom[pc] = 0
            assertTrue(parser.inheritedEnemyGraphicsSpecies(family).isEmpty())
            rom[pc] = original
        }
        val population = family + listOf(0xD47F, 0xCEFF, 0xD3FF).map { RomParser.EnemyEntry(it, 64, 80, 0, 0x2000) }
        val empty = SourceEnemyGraphics("empty", emptyList())
        val graphics = completeEnemyGraphics(parser, population, emptyList(), empty, empty)
        assertEquals(listOf(0xCF3F, 0xD47F, 0xCEFF, 0xD3FF), graphics.entries.map { it.speciesId })
        val retained = SourceEnemyGraphics("native", listOf(RomParser.EnemyGfxEntry(0xCF3F, 1), RomParser.EnemyGfxEntry(0xCF7F, 2)))
        assertEquals(retained, completeEnemyGraphics(parser, family, emptyList(), retained, empty))
        val project = SmEditProject(romPath = "base.smc")
        val room = project.getOrCreateRoom(0xDE23)
        population.forEach { entry -> room.enemyChanges += EnemyChange("add", entry.id, entry.x, entry.y,
            initParam = entry.initParam, properties = entry.properties, extra2 = entry.extra2, extra3 = entry.extra3) }
        ProjectRoomExporter(project, parser, rom).exportRooms()
        val header = requireNotNull(parser.readRoomHeader(room.roomId))
        assertEquals(population, parser.parseEnemyPopulation(header.enemySetPtr))
        assertEquals(graphics.entries.map { it.speciesId }, parser.parseEnemyGfxSet(header.enemyGfxPtr).map { it.speciesId })
    }

    @Test
    fun `Kzan invisible lower pieces use no extra graphics transfer in source completion and legacy export`() {
        val rom = TestRomHelper.requireRomBytes().copyOf()
        val parser = RomParser(rom)
        val pair = listOf(RomParser.EnemyEntry(0xDFFF, 176, 80, 0, 0xA800, extra2 = 64, extra3 = 0x6810),
            RomParser.EnemyEntry(0xE03F, 176, 88, 0, 0x0100))
        assertEquals(setOf(0xE03F), parser.inheritedEnemyGraphicsSpecies(pair + pair))
        for (population in listOf(pair.reversed(), pair.drop(1), pair + pair.last())) {
            assertTrue(parser.inheritedEnemyGraphicsSpecies(population).isEmpty())
        }
        for (id in listOf(0xDFFF, 0xE03F)) {
            for (offset in listOf(12, 0x12)) {
                val pc = parser.snesToPc(0xA00000 or id) + offset
                val original = rom[pc]
                rom[pc] = 0
                assertTrue(parser.inheritedEnemyGraphicsSpecies(pair).isEmpty())
                rom[pc] = original
            }
        }
        val population = pair + listOf(0xD47F, 0xCEFF, 0xD3FF).map { RomParser.EnemyEntry(it, 64, 80, 0, 0x2000) }
        val empty = SourceEnemyGraphics("test", emptyList())
        val graphics = completeEnemyGraphics(parser, population, emptyList(), empty, empty)
        assertEquals(listOf(0xDFFF, 0xD47F, 0xCEFF, 0xD3FF), graphics.entries.map { it.speciesId })
        val retained = SourceEnemyGraphics("native", listOf(RomParser.EnemyGfxEntry(0xDFFF, 1), RomParser.EnemyGfxEntry(0xE03F, 2)))
        assertEquals(retained, completeEnemyGraphics(parser, pair, emptyList(), retained, empty))
        val project = SmEditProject(romPath = "base.smc")
        val room = project.getOrCreateRoom(0xDE23)
        population.forEach { entry -> room.enemyChanges += EnemyChange("add", entry.id, entry.x, entry.y,
            initParam = entry.initParam, properties = entry.properties, extra2 = entry.extra2, extra3 = entry.extra3) }
        ProjectRoomExporter(project, parser, rom).exportRooms()
        val header = requireNotNull(parser.readRoomHeader(room.roomId))
        assertEquals(population, parser.parseEnemyPopulation(header.enemySetPtr))
        assertEquals(graphics.entries.map { it.speciesId }, parser.parseEnemyGfxSet(header.enemyGfxPtr).map { it.speciesId })
        // An extra individual lower record makes graphics inference conservative. It must
        // not turn animation processing on for either native collision-only record.
        val mixedRom = TestRomHelper.requireRomBytes().copyOf()
        val mixedParser = RomParser(mixedRom)
        val mixedProject = SmEditProject(romPath = "base.smc")
        val mixedRoom = mixedProject.getOrCreateRoom(0xDE23)
        val mixed = pair + pair.last().copy(y = 120)
        mixed.forEach { entry -> mixedRoom.enemyChanges += EnemyChange("add", entry.id, entry.x, entry.y,
            initParam = entry.initParam, properties = entry.properties, extra2 = entry.extra2, extra3 = entry.extra3) }
        ProjectRoomExporter(mixedProject, mixedParser, mixedRom).exportRooms()
        val mixedHeader = requireNotNull(mixedParser.readRoomHeader(mixedRoom.roomId))
        assertEquals(mixed, mixedParser.parseEnemyPopulation(mixedHeader.enemySetPtr))
        assertEquals(listOf(0xDFFF, 0xE03F), mixedParser.parseEnemyGfxSet(mixedHeader.enemyGfxPtr).map { it.speciesId })
    }

    @Test
    fun `Double Chamber layer 2 export preserves layer 1 and all allocated BTS bytes`() {
        val rom = TestRomHelper.requireRomBytes().copyOf()
        val parser = RomParser(rom)
        val room = requireNotNull(parser.readRoomHeader(0xADAD))
        val original = parser.decompressLZ2(room.levelDataPtr)
        val project = SmEditProject(romPath = "base.smc")
        project.getOrCreateRoom(room.roomId).operations += EditOperation(
            "Edit Double Chamber background",
            listOf(TileEdit(0, 0, 0x03C1, 0x0523, layer = TILE_EDIT_LAYER_2)),
        )

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val exportedRoom = requireNotNull(exported.readRoomHeader(room.roomId))
        val expected = original.copyOf().also {
            it[0x2402] = 0x23
            it[0x2403] = 0x05
        }
        assertContentEquals(expected, exported.decompressLZ2(exportedRoom.levelDataPtr))
    }

    @Test
    fun `resizing Double Chamber on export preserves the actual layer 2`() {
        val rom = TestRomHelper.requireRomBytes().copyOf()
        val parser = RomParser(rom)
        val room = requireNotNull(parser.readRoomHeader(0xADAD))
        val original = parser.decompressLZ2(room.levelDataPtr)
        val project = SmEditProject(romPath = "base.smc")
        project.getOrCreateRoom(room.roomId).roomHeaderChange = RoomHeaderChange(width = 5)

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val exportedRoom = requireNotNull(exported.readRoomHeader(room.roomId))
        val resized = exported.decompressLZ2(exportedRoom.levelDataPtr)
        val layer2Start = 2 + 5 * 2 * 256 * 3
        assertEquals(layer2Start + 5 * 2 * 256 * 2, resized.size)
        for (y in 0 until 32) for (x in 0 until 64) {
            val originalOffset = 0x2402 + (y * 64 + x) * 2
            val resizedOffset = layer2Start + (y * 80 + x) * 2
            assertEquals(original[originalOffset], resized[resizedOffset], "Layer 2 low byte at ($x,$y)")
            assertEquals(original[originalOffset + 1], resized[resizedOffset + 1], "Layer 2 high byte at ($x,$y)")
        }
    }

    @Test
    fun `source layout reuses its private native allocation when it still fits`() {
        val rom = TestRomHelper.requireRomBytes().copyOf()
        val parser = RomParser(rom)
        val room = requireNotNull(parser.readRoomHeader(0x9D19))
        val originalState = parser.parseRoomStatesWithData(room.roomId).single()
        val original = parser.decompressLZ2(originalState.levelDataPtr)
        val project = SmEditProject(romPath = "base.smc")
        val edits = project.getOrCreateRoom(room.roomId)
        edits.ensureStateManifest(parser)
        edits.asmLayoutSourceVersion = 1
        val sourceLayouts = edits.states.associate { state ->
            state.id to SourceRoomLayoutResource(
                identity = state.resources.level,
                width = room.width * 16,
                height = room.height * 16,
                values = original.map { it.toInt() and 0xFF },
            )
        }

        val result = ProjectRoomExporter(
            project = project,
            romParser = parser,
            romData = rom,
            sourceLayouts = mapOf(room.roomId to sourceLayouts),
        ).exportRooms()

        val exported = RomParser(rom)
        assertEquals(originalState.levelDataPtr, exported.parseRoomStatesWithData(room.roomId).single().levelDataPtr)
        assertContentEquals(original, exported.decompressLZ2(originalState.levelDataPtr))
        assertTrue(result.allocations.none { it.label.contains("source layout") })
    }

    @Test
    fun `source layout can relocate into managed expanded banks`() {
        exerciseLayoutRelocation(oversized = false)
    }

    @Test
    fun `source layout cannot span two expanded banks`() {
        exerciseLayoutRelocation(oversized = true)
    }

    private fun exerciseLayoutRelocation(oversized: Boolean) {
        val vanilla = TestRomHelper.requireRomBytes()
        val rom = vanilla.copyOf(RomConstants.EXPANDED_ROM_SIZE).also {
            it.fill(0xFF.toByte(), vanilla.size, it.size)
        }
        val parser = RomParser(rom)
        val room = requireNotNull(parser.readRoomHeader(0x9D19))
        val originalState = parser.parseRoomStatesWithData(room.roomId).single()
        val original = parser.decompressLZ2(originalState.levelDataPtr)
        val incompressible = original.copyOf()
        var random = 0x13579BDF
        // Leave a compressible tail for the relocation case. A level must fit one bank.
        val end = if (oversized) incompressible.size else incompressible.size / 2
        for (index in 2 until end) {
            random = random * 1103515245 + 12345
            incompressible[index] = (random ushr 16).toByte()
        }
        val originalCompressedSize = parser.decompressLZ2WithSize(originalState.levelDataPtr).second
        val compressedSize = LZ5Compressor.compress(incompressible).size
        assertTrue(compressedSize > originalCompressedSize)
        assertEquals(oversized, compressedSize > 0x8000 - 2)

        // Remove every vanilla relocation candidate without disturbing the
        // expanded banks that this test is proving.
        (0xC0..0xCE).forEach { bank ->
            rom[parser.snesToPc((bank shl 16) or 0xFFFF)] = 0
        }
        val project = SmEditProject(romPath = "base.smc")
        val edits = project.getOrCreateRoom(room.roomId)
        edits.ensureStateManifest(parser)
        edits.asmLayoutSourceVersion = 1
        val sourceLayouts = edits.states.associate { state ->
            state.id to SourceRoomLayoutResource(
                identity = state.resources.level,
                width = room.width * 16,
                height = room.height * 16,
                values = incompressible.map { it.toInt() and 0xFF },
            )
        }

        val exporter = ProjectRoomExporter(
            project = project,
            romParser = parser,
            romData = rom,
            sourceLayouts = mapOf(room.roomId to sourceLayouts),
        )
        if (oversized) {
            val failure = assertFailsWith<RomSegmentAllocationException> { exporter.exportRooms() }.failure
            assertEquals(compressedSize, failure.request.size)
            assertTrue(failure.largestCompatibleBytes < compressedSize)
            return
        }
        val result = exporter.exportRooms()

        val exported = RomParser(rom)
        val pointer = exported.parseRoomStatesWithData(room.roomId).single().levelDataPtr
        assertTrue((pointer ushr 16) in 0xE0..0xFF, "pointer=${pointer.toString(16)}")
        assertContentEquals(incompressible, exported.decompressLZ2(pointer))
        assertTrue(result.allocations.any { it.bank in 0xE0..0xFF && it.label.contains("source layout") })
    }

    @Test
    fun `custom scroll behavior rejects a target outside the room`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = RoomRepository().getAllRooms().first().getRoomIdAsInt()
        val room = parser.readRoomHeader(roomId)!!
        val project = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(roomId).customScrollCommands["cmd_0"] = mutableListOf(
                ScrollCommand(room.width * room.height, 1)
            )
        }

        val failure = assertFailsWith<ProjectRoomExportException> {
            ProjectRoomExporter(project, parser, rom).exportRooms()
        }

        assertTrue(failure.message.orEmpty().contains("invalid entry"))
        assertTrue(failure.message.orEmpty().contains("screen indices"))
    }

    @Test
    fun `custom scroll behavior rejects empty and duplicate screen writes`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = RoomRepository().getAllRooms().first().getRoomIdAsInt()

        val emptyProject = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(roomId).customScrollCommands["cmd_0"] = mutableListOf()
        }
        val emptyFailure = assertFailsWith<ProjectRoomExportException> {
            ProjectRoomExporter(emptyProject, parser, rom.copyOf()).exportRooms()
        }
        assertTrue(emptyFailure.message.orEmpty().contains("is empty"))

        val duplicateProject = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(roomId).customScrollCommands["cmd_0"] = mutableListOf(
                ScrollCommand(0, 1),
                ScrollCommand(0, 0),
            )
        }
        val duplicateFailure = assertFailsWith<ProjectRoomExportException> {
            ProjectRoomExporter(duplicateProject, parser, rom.copyOf()).exportRooms()
        }
        assertTrue(duplicateFailure.message.orEmpty().contains("more than once"))
    }

    @Test
    fun `expanded scroll data aborts when bank 8F has no free space`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = RoomRepository().getAllRooms()
            .map { it.getRoomIdAsInt() }
            .first { id ->
                val room = parser.readRoomHeader(id)
                room != null && room.roomScrollsPtr > 1 && room.width > 0 && room.height > 0
            }
        val room = parser.readRoomHeader(roomId)!!

        fillTrailingBank8FFreeSpace(rom, parser)

        val project = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(roomId).roomHeaderChange = RoomHeaderChange(
                width = room.width + 1,
                height = room.height,
            )
        }

        val failure = assertFailsWith<RomSegmentAllocationException> {
            ProjectRoomExporter(project, parser, rom).exportRooms()
        }.failure
        assertEquals(listOf(0x8F), failure.request.allowedBanks)
        assertTrue("scroll data" in failure.request.label)
        assertTrue(failure.largestCompatibleBytes < failure.request.size)
    }

    @Test
    fun `population and graphics export resolve overlapping placements before the in-place write`() {
        val rom = TestRomHelper.requireRomBytes().copyOf()
        val parser = RomParser(rom)
        val project = SmEditProject(romPath = "base.smc")
        val room = project.getOrCreateRoom(0x968F)
        val header = requireNotNull(parser.readRoomHeader(room.roomId))
        val native = parser.parseEnemyPopulation(header.enemySetPtr).single()
        // Replace the original actor with a Waver at the same coordinates and remove its moved twin.
        val placed = EnemyChange("add", 0xD63F, native.x, native.y, properties = 0x2800)
        room.enemyChanges += placed
        room.enemyChanges += placed
        room.enemyChanges += placed.copy(action = "update", x = 144, origX = native.x, origY = native.y, origIndex = 2)
        room.enemyChanges += placed.copy(action = "remove", x = 144, origX = 144, origY = native.y, origIndex = 2)
        room.enemyChanges += EnemyChange("remove", native.id, native.x, native.y, origX = native.x, origY = native.y, origIndex = 0)

        ProjectRoomExporter(project, parser, rom).exportRooms()
        val built = requireNotNull(parser.readRoomHeader(room.roomId))
        assertEquals(header.enemySetPtr, built.enemySetPtr)
        assertEquals(listOf(RomParser.EnemyEntry(placed.enemyId, placed.x, placed.y, 0, 0x2800)),
            parser.parseEnemyPopulation(built.enemySetPtr))
        assertTrue(parser.parseEnemyGfxSet(built.enemyGfxPtr).any { it.speciesId == placed.enemyId })
    }

    @Test
    fun `Kihunter pairs use one graphics transfer in legacy export and source completion`() {
        for (id in listOf(0xEABF, 0xEB3F, 0xEBBF)) {
            val rom = TestRomHelper.requireRomBytes().copyOf()
            val parser = RomParser(rom)
            val pair = listOf(RomParser.EnemyEntry(id, 128, 80, 0, 0x2800),
                RomParser.EnemyEntry(id + 0x40, 128, 80, 0, 0x2C00, extra2 = 32))
            val empty = SourceEnemyGraphics("test", emptyList())
            val completed = completeEnemyGraphics(parser, pair, emptyList(), empty, empty)
            assertEquals(listOf(id), completed.entries.map { it.speciesId })
            // Every occurrence needs its matching predecessor. Do not infer sharing for an orphan.
            assertTrue(parser.inheritedEnemyGraphicsSpecies(pair + pair.last()).isEmpty())
            assertTrue(parser.inheritedEnemyGraphicsSpecies(pair.reversed()).isEmpty())
            assertTrue(parser.inheritedEnemyGraphicsSpecies(listOf(pair.last())).isEmpty())
            assertEquals(setOf(id + 0x40), parser.inheritedEnemyGraphicsSpecies(pair + pair))
            val changedInit = parser.snesToPc(0xA00000 or (id + 0x40)) + 0x12
            val originalByte = rom[changedInit]
            rom[changedInit] = 0
            assertTrue(parser.inheritedEnemyGraphicsSpecies(pair).isEmpty())
            rom[changedInit] = originalByte
            val project = SmEditProject(romPath = "base.smc")
            val room = project.getOrCreateRoom(0xDE23)
            pair.forEach { entry -> room.enemyChanges += EnemyChange("add", entry.id, entry.x, entry.y,
                initParam = entry.initParam, properties = entry.properties, extra2 = entry.extra2) }
            ProjectRoomExporter(project, parser, rom).exportRooms()
            val header = requireNotNull(parser.readRoomHeader(room.roomId))
            assertEquals(pair, parser.parseEnemyPopulation(header.enemySetPtr))
            assertEquals(listOf(id), parser.parseEnemyGfxSet(header.enemyGfxPtr).map { it.speciesId })
        }
    }

    @Test
    fun `Evir triples inherit projectile graphics in source completion and legacy export without pruning retained transfers`() {
        val rom = TestRomHelper.requireRomBytes().copyOf()
        val parser = RomParser(rom)
        val triple = listOf(
            RomParser.EnemyEntry(0xE63F, 128, 96, 0, 0x2000, extra3 = 0xF808),
            RomParser.EnemyEntry(0xE63F, 128, 96, 0, 0x2400, extra2 = 1),
            RomParser.EnemyEntry(0xE67F, 128, 96, 0, 0x2800, extra2 = 2))
        assertEquals(setOf(0xE67F), parser.inheritedEnemyGraphicsSpecies(triple + triple))
        for (population in listOf(triple.drop(1), triple.reversed(), triple + triple.last(),
            listOf(triple[0].copy(extra2 = 1), triple[1], triple[2]),
            listOf(triple[0], triple[1].copy(extra2 = 0), triple[2]),
            listOf(triple[0], triple[2], triple[1]))) {
            assertTrue(parser.inheritedEnemyGraphicsSpecies(population).isEmpty())
        }
        for (id in listOf(0xE63F, 0xE67F)) {
            val pc = parser.snesToPc(0xA00000 or id) + 0x12
            val original = rom[pc]
            rom[pc] = 0
            assertTrue(parser.inheritedEnemyGraphicsSpecies(triple).isEmpty())
            rom[pc] = original
        }
        val empty = SourceEnemyGraphics("test", emptyList())
        val population = triple + listOf(0xD47F, 0xCEFF, 0xD3FF).map { RomParser.EnemyEntry(it, 64, 80, 0, 0x2000) }
        val graphics = completeEnemyGraphics(parser, population, emptyList(), empty, empty)
        assertEquals(listOf(0xE63F, 0xD47F, 0xCEFF, 0xD3FF), graphics.entries.map { it.speciesId })
        val retained = SourceEnemyGraphics("native", listOf(RomParser.EnemyGfxEntry(0xE63F, 1), RomParser.EnemyGfxEntry(0xE67F, 2)))
        assertEquals(retained, completeEnemyGraphics(parser, triple, emptyList(), retained, empty))
        val project = SmEditProject(romPath = "base.smc")
        val room = project.getOrCreateRoom(0xDE23)
        population.forEach { entry -> room.enemyChanges += EnemyChange("add", entry.id, entry.x, entry.y,
            initParam = entry.initParam, properties = entry.properties, extra2 = entry.extra2, extra3 = entry.extra3) }
        ProjectRoomExporter(project, parser, rom).exportRooms()
        val header = requireNotNull(parser.readRoomHeader(room.roomId))
        assertEquals(population, parser.parseEnemyPopulation(header.enemySetPtr))
        assertEquals(graphics.entries.map { it.speciesId }, parser.parseEnemyGfxSet(header.enemyGfxPtr).map { it.speciesId })
    }

    @Test
    fun `state graphics overflow names the offending placement and the four occupied slots`() {
        val bytes = TestRomHelper.requireRomBytes()
        val parser = RomParser(bytes)
        val project = SmEditProject(romPath = "base.smc")
        val room = project.getOrCreateRoom(0xDE23)
        room.ensureStateManifest(parser)
        val state = room.states.last()
        for (id in listOf(0xDC3F, 0xD93F, 0xCEFF, 0xD47F, 0xD47F, 0xD3FF)) {
            state.enemyChanges += EnemyChange("add", id, 48, 64)
        }
        val error = assertFailsWith<ProjectRoomExportException> {
            ProjectRoomExporter(project, parser, bytes).exportRooms()
        }.message.orEmpty()
        assertTrue(error.contains("0xDE23 ${state.id}, actor at (48, 64)"), error)
        for (id in listOf(0xDC3F, 0xD93F, 0xCEFF, 0xD47F, 0xD3FF)) assertTrue(error.contains(RomParser.enemyName(id)), error)
        assertTrue(error.contains("All four slots"), error)
    }

    @Test
    fun `enemy graphics export rejects the fixed roach variant before a Metroid transfer`() {
        val base = TestRomHelper.requireRomBytes()
        val project = SmEditProject(romPath = "base.smc")
        val room = project.getOrCreateRoom(0xDE23)
        room.enemyChanges += EnemyChange("add", 0xD87F, 64, 160)
        room.enemyChanges += EnemyChange("add", 0xD8BF, 128, 176)
        room.enemyChanges += EnemyChange("add", 0xDD7F, 0, 0)

        val unsafe = base.copyOf()
        val failure = assertFailsWith<ProjectRoomExportException> {
            ProjectRoomExporter(project, RomParser(unsafe), unsafe).exportRooms()
        }
        assertTrue(failure.message.orEmpty().contains("enemy \$DD7F requests 4096 bytes at buffer offset \$8C00"))

        room.enemyChanges[1] = room.enemyChanges[1].copy(enemyId = 0xD87F)
        room.enemyChanges += EnemyChange("add", 0xE27F, 232, 128) // Zebetite uses no enemy tile transfer.
        val output = base.copyOf()
        ProjectRoomExporter(project, RomParser(output), output).exportRooms()
        val exported = RomParser(output)
        val exportedRoom = requireNotNull(exported.readRoomHeader(room.roomId))
        assertEquals(listOf(0xD87F, 0xDD7F), exported.parseEnemyGfxSet(exportedRoom.enemyGfxPtr).map { it.speciesId })
        assertEquals(listOf(0xD87F, 0xD87F, 0xDD7F, 0xE27F), exported.parseEnemyPopulation(exportedRoom.enemySetPtr).map { it.id })
    }

    @Test
    fun `save station index eight aborts because the game cannot address it`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = RoomRepository().getAllRooms().first().getRoomIdAsInt()
        val project = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(roomId).saveStationSpawns.add(
                SaveStationSpawnChange(
                    area = 0,
                    saveIndex = RomParser.SAVE_STATION_SLOT_COUNT,
                    roomId = roomId,
                    doorPtr = 0,
                    scrollX = 0,
                    scrollY = 0,
                    samusY = 0,
                    samusX = 0,
                )
            )
        }

        val failure = assertFailsWith<ProjectRoomExportException> {
            ProjectRoomExporter(project, parser, rom).exportRooms()
        }

        assertTrue(failure.message.orEmpty().contains("unreachable"))
        assertTrue(failure.message.orEmpty().contains("0-7"))
    }

    @Test
    fun `save station export cannot overwrite the occupied gunship slot`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = 0x93D5
        val project = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(roomId).saveStationSpawns.add(
                SaveStationSpawnChange(
                    area = 0,
                    saveIndex = 0,
                    roomId = roomId,
                    doorPtr = 0,
                    scrollX = 0,
                    scrollY = 0,
                    samusY = 0,
                    samusX = 0,
                )
            )
        }

        val failure = assertFailsWith<ProjectRoomExportException> {
            ProjectRoomExporter(project, parser, rom).exportRooms()
        }

        assertTrue(failure.message.orEmpty().contains("cannot overwrite occupied load-station 0:0"))
        assertTrue(failure.message.orEmpty().contains("0x91F8"))

        val clearProject = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(roomId).saveStationSpawns.add(
                SaveStationSpawnChange(
                    area = 0,
                    saveIndex = 0,
                    roomId = 0,
                    doorPtr = 0,
                    scrollX = 0,
                    scrollY = 0,
                    samusY = 0,
                    samusX = 0,
                    clearSlot = true,
                )
            )
        }
        val clearFailure = assertFailsWith<ProjectRoomExportException> {
            ProjectRoomExporter(clearProject, parser, rom.copyOf()).exportRooms()
        }
        assertTrue(clearFailure.message.orEmpty().contains("cannot clear load-station 0:0"))
        assertTrue(clearFailure.message.orEmpty().contains("0x91F8"))
    }

    @Test
    fun `shared scroll pointer uses copy on write and preserves the other room`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomIds = RoomRepository().getAllRooms().map { it.getRoomIdAsInt() }
        val sourceRoomId = roomIds.first { id ->
            val room = parser.readRoomHeader(id)
            room != null && room.roomScrollsPtr > 1 && room.width > 0 && room.height > 0 &&
                parser.findAllStateDataOffsets(id).isNotEmpty()
        }
        val sourceRoom = parser.readRoomHeader(sourceRoomId)!!
        val otherRoomId = roomIds.first { it != sourceRoomId && parser.findAllStateDataOffsets(it).isNotEmpty() }
        val otherStateOffset = parser.findAllStateDataOffsets(otherRoomId).first()
        writeU16(rom, otherStateOffset + 14, sourceRoom.roomScrollsPtr)
        val aliasedParser = RomParser(rom)
        val originalScrolls = aliasedParser.parseScrollData(
            sourceRoom.roomScrollsPtr,
            sourceRoom.width,
            sourceRoom.height,
        )
        val newValue = if (originalScrolls[0] == 0) 1 else 0
        val project = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(sourceRoomId).scrollChanges.add(
                ScrollChange(0, 0, originalScrolls[0], newValue)
            )
        }

        ProjectRoomExporter(project, aliasedParser, rom).exportRooms()

        val exported = RomParser(rom)
        val sourcePointer = exported.readRoomHeader(sourceRoomId)!!.roomScrollsPtr
        assertNotEquals(sourceRoom.roomScrollsPtr, sourcePointer)
        assertEquals(sourceRoom.roomScrollsPtr, exported.readUInt16At(otherStateOffset + 14))
        assertContentEquals(
            originalScrolls,
            exported.parseScrollData(sourceRoom.roomScrollsPtr, sourceRoom.width, sourceRoom.height),
        )
        assertEquals(newValue, exported.parseScrollData(sourcePointer, sourceRoom.width, sourceRoom.height)[0])
    }

    @Test
    fun `editing a special uniform scroll value materializes a private table`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = RoomRepository().getAllRooms()
            .map { it.getRoomIdAsInt() }
            .first { id ->
                val room = parser.readRoomHeader(id)
                room != null && room.roomScrollsPtr <= 1 && room.width > 0 && room.height > 0 &&
                    parser.findAllStateDataOffsets(id).isNotEmpty()
            }
        val room = parser.readRoomHeader(roomId)!!
        val originalScrolls = parser.parseScrollData(room.roomScrollsPtr, room.width, room.height)
        val replacement = if (originalScrolls[0] == 0) 1 else 0
        val project = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(roomId).scrollChanges.add(
                ScrollChange(0, 0, originalScrolls[0], replacement)
            )
        }

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val pointer = exported.readRoomHeader(roomId)!!.roomScrollsPtr
        assertTrue(pointer > 1)
        val actual = exported.parseScrollData(pointer, room.width, room.height)
        assertEquals(replacement, actual[0])
        assertContentEquals(originalScrolls.drop(1), actual.drop(1))
    }

    private fun fillTrailingBank8FFreeSpace(rom: ByteArray, parser: RomParser) {
        val bankStart = parser.snesToPc(0x8F8000)
        val bankEndExclusive = parser.snesToPc(0x8FFFFF) + 1
        var firstTrailingFree = bankEndExclusive
        while (firstTrailingFree > bankStart && (rom[firstTrailingFree - 1].toInt() and 0xFF) == 0xFF) {
            firstTrailingFree--
        }
        for (offset in firstTrailingFree until bankEndExclusive) {
            rom[offset] = 0
        }
    }

    private fun writeU16(data: ByteArray, offset: Int, value: Int) {
        data[offset] = (value and 0xFF).toByte()
        data[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}
