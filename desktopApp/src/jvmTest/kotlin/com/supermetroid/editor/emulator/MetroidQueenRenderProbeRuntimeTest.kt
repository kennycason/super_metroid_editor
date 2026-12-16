package com.supermetroid.editor.emulator

import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.asm.AsmProjectWorkspaceRepository
import com.supermetroid.editor.asm.AsmReferenceWorkspace
import com.supermetroid.editor.asm.AsmSourceBaseline
import com.supermetroid.editor.asm.AsmSourceParser
import org.junit.jupiter.api.io.TempDir
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SpcData
import com.supermetroid.editor.ui.ProjectFileService
import com.supermetroid.editor.ui.SoundEffects
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

class MetroidQueenRenderProbeRuntimeTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `ASM Sandbox Queen is instantiated after Landing Site reload`() {
        val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "projects/Super Metroid ASM Sandbox").isDirectory }
        assumeTrue(root != null, "Repository root not found")
        val project = File(root, "projects/Super Metroid ASM Sandbox")
        val sandbox = File(project, "Super Metroid ASM Sandbox.smedit")
        val state = File(project, "states/slot_0.state")
        val corePath = LibretroCoreDiscovery.findCore()
        assumeTrue(sandbox.isFile, "ASM Sandbox project not found")
        assumeTrue(state.isFile, "ASM Sandbox slot 0 state not found")
        assumeTrue(corePath != null, "Snes9x libretro core not found")

        // Never synchronize caches or write emulator files in a developer's project.
        val projectModel = ProjectFileService.loadProject(sandbox)
        val baseRom = File(projectModel.romPath)
        assumeTrue(baseRom.isFile, "ASM Sandbox base ROM not found")
        val input = baseRom.readBytes()
        val projectFile = sandbox.copyTo(File(temporary, sandbox.name))
        val asm = File(temporary, "asm")
        assertTrue(File(project, "asm").copyRecursively(asm))
        val baseline = assertNotNull(AsmSourceBaseline.load(asm))
        val reference = File(temporary, "reference")
        val src = File(reference, "src")
        val data = File(reference, "data").apply { mkdirs() }
        baseline.extract(asm, src)
        AsmProjectWorkspaceRepository().initializeFromRom(
            projectFile.path,
            AsmReferenceWorkspace(reference, baseline.reference, AsmSourceParser().parse(src, data, emptyList())),
            input,
            requireExistingBaseline = true,
        )
        val logs = mutableListOf<String>()
        val normalRoar = assertNotNull(projectModel.soundEffectPrograms["2:80"])
        val hurtRoar = assertNotNull(projectModel.soundEffectPrograms["3:30"])
        assertEquals(2, normalRoar.voices.size)
        assertEquals(2, hurtRoar.voices.size)
        assertTrue(normalRoar.voices.flatMap { it.steps }.any { it.opcode == 0xFC })
        assertTrue(hurtRoar.voices.flatMap { it.steps }.any { it.opcode == 0xFC })
        val build = assertNotNull(
            ProjectFileService.buildRom(
                projectModel,
                RomParser(input),
                logs::add,
                logs::add,
                projectFile.absolutePath,
            ),
            logs.joinToString("\n"),
        )
        val builtEffects = SoundEffects.catalog(SpcData.buildInitialSpcRam(RomParser(build.resultRom)), projectModel)
        assertEquals("Metroid Queen roar", builtEffects.first { it.identity.key == "2:80" }.identity.name)
        assertEquals("Metroid Queen hurt roar", builtEffects.first { it.identity.key == "3:30" }.identity.name)
        val rom = File(temporary, "built.smc").apply { writeBytes(build.resultRom) }
        val core = LibretroCore(requireNotNull(corePath))
        core.setSaveDirectory(File(temporary, "states").apply { mkdirs() }.absolutePath)
        core.init()
        try {
            assertTrue(core.loadGame(rom.absolutePath))
            core.unserializeState(state.readBytes())
            // This historical state was captured against a different source build.
            // Discard its one-frame Samus DMA descriptors before advancing it; the
            // current game code recreates them, while retaining them can strand the
            // CPU in an obsolete 64 KiB transfer during every NMI.
            core.writeWram(SAMUS_TILE_TRANSFER_STATE, ByteArray(SAMUS_TILE_TRANSFER_STATE_BYTES))
            repeat(2) { core.run() }

            // The user's live slot may already contain a Queen from manual testing.
            // Only use it to bootstrap the room, then force a clean Landing Site reload.
            assertEquals(0x91F8, word(core, 0x079B))

            // Re-enter the engine's normal loading-game-data state. Unlike a fabricated
            // door transition, this reconstructs every room-load prerequisite (camera,
            // IRQ, destination room, graphics, and enemies) from the active load station.
            // The historical snapshot's index 2 is an unused zero-filled Crateria slot,
            // so explicitly select Crateria's real Landing Site load station (index 0).
            val dispatcher = core.runUntil(listOf(MAIN_GAME_STATE_DISPATCH), 10_000_000, 60)
            assertEquals(DebugHaltReason.BREAKPOINT, dispatcher.haltReason)
            writeWord(core, 0x0998, GAME_STATE_LOADING_GAME_DATA)
            val loadStationAreaRead = core.runUntil(listOf(LOAD_FROM_LOAD_STATION_AREA_READ), 10_000_000, 60)
            assertEquals(
                DebugHaltReason.BREAKPOINT,
                loadStationAreaRead.haltReason,
                "Load-station path was not reached; pc=${loadStationAreaRead.cpu.pc.toString(16)}, " +
                    "db=${loadStationAreaRead.cpu.db.toString(16)}, gameState=${word(core, 0x0998).toString(16)}",
            )
            writeWord(core, 0x079F, CRATERIA_AREA)
            writeWord(core, 0x078B, LANDING_SITE_LOAD_STATION)
            // Exercise the room's default pre-awakening state. The snapshot may carry
            // late-game event flags, including the escape-state selector.
            core.writeWram(EVENT_FLAGS, ByteArray(EVENT_FLAG_BYTES))
            val queenInit = core.runUntil(listOf(QUEEN_INIT_AI), 100_000_000, MAX_RELOAD_FRAMES)
            assertEquals(
                DebugHaltReason.BREAKPOINT,
                queenInit.haltReason,
                "Queen init was not reached; room=${word(core, 0x079B).toString(16)}, " +
                    "state=${word(core, 0x07BB).toString(16)}, population=${word(core, 0x07CF).toString(16)}",
            )
            core.run()
            assertEquals(0x91F8, word(core, 0x079B))
            assertEquals(DEFAULT_LANDING_SITE_STATE, word(core, 0x07BB))
            assertEquals(DEFAULT_LANDING_SITE_POPULATION, word(core, 0x07CF))

            val loadedEnemyIds = enemyIds(core)
            assertTrue(
                loadedEnemyIds.any { it == QUEEN_ID },
                "Queen enemy was absent after Landing Site reload",
            )
            val queenSlot = loadedEnemyIds.indexOf(QUEEN_ID)
            val queen = ENEMY_RAM + queenSlot * ENEMY_SLOT_SIZE
            var renderFrames = 0
            while (renderFrames < MAX_RENDER_FRAMES && word(core, queen + 0x16) !in QUEEN_RESOURCE_RANGE) {
                core.run()
                renderFrames++
            }
            val queenHomeX = word(core, queen + 2)
            val queenHomeY = word(core, queen + 6)
            val queenMaxX = queenHomeX + QUEEN_ADVANCE_DISTANCE
            assertEquals(queenHomeX, word(core, queen + QUEEN_HOME_X_OFFSET))
            assertEquals(queenHomeY, word(core, queen + QUEEN_HOME_Y_OFFSET))
            // The sandbox deliberately starts at 500. Check its actual authored
            // tuning, then exercise all three tiers at the example's full health.
            assertEquals(500, word(core, queen + QUEEN_HEALTH_OFFSET))
            writeWord(core, queen + QUEEN_HEALTH_OFFSET, QUEEN_FULL_HEALTH)
            assertTrue(
                word(core, queen + 0x16) in QUEEN_RESOURCE_RANGE,
                "Queen render state: spritemap=${word(core, queen + 0x16).toString(16)}, " +
                    "instructions=${word(core, queen + 0x1A).toString(16)}, " +
                    "timer=${word(core, queen + 0x1C).toString(16)}, bank=${word(core, queen + 0x2E).toString(16)}, " +
                    "gameState=${word(core, 0x0998).toString(16)}, frames=$renderFrames",
            )
            assertTrue(word(core, queen + 0x1A) in QUEEN_RESOURCE_RANGE)
            assertEquals(0x00B5, word(core, queen + 0x2E))

            // Direct OAM writes wrap negative screen coordinates, which used to
            // make the detached head appear beside the ship while the Queen was
            // well off-screen to the left. Prove that a full render frame culls
            // it, then immediately center the camera and prove the draw path is
            // still live rather than accepting a frame where the AI never ran.
            val savedSamusX = word(core, SAMUS_X_POSITION)
            val savedSamusY = word(core, SAMUS_Y_POSITION)
            val savedCameraX = word(core, LAYER1_X_POSITION)
            val savedCameraY = word(core, LAYER1_Y_POSITION)
            val savedIdealCameraX = word(core, IDEAL_LAYER1_X_POSITION)
            val savedIdealCameraY = word(core, IDEAL_LAYER1_Y_POSITION)
            val queenCameraY = (queenHomeY - 0x60).coerceAtLeast(0)
            val offscreenCameraX = queenHomeX + QUEEN_OFFSCREEN_CAMERA_DISTANCE
            writeWord(core, SAMUS_X_POSITION, offscreenCameraX + 0x80)
            writeWord(core, SAMUS_Y_POSITION, queenHomeY)
            writeWord(core, LAYER1_X_POSITION, offscreenCameraX)
            writeWord(core, LAYER1_Y_POSITION, queenCameraY)
            writeWord(core, IDEAL_LAYER1_X_POSITION, offscreenCameraX)
            writeWord(core, IDEAL_LAYER1_Y_POSITION, queenCameraY)
            val offscreenHeadDraw = core.runUntil(listOf(QUEEN_HEAD_DRAW_PROBE), 10_000_000, 1)
            assertEquals(
                DebugHaltReason.FRAME_LIMIT,
                offscreenHeadDraw.haltReason,
                "Queen head was drawn with the Queen fully off-screen; " +
                    "pc=${offscreenHeadDraw.cpu.pc.toString(16)}, cameraX=${word(core, LAYER1_X_POSITION).toString(16)}",
            )

            val centeredCameraX = (queenHomeX - 0x80).coerceAtLeast(0)
            writeWord(core, SAMUS_X_POSITION, queenHomeX + 0x70)
            writeWord(core, SAMUS_Y_POSITION, queenHomeY)
            writeWord(core, LAYER1_X_POSITION, centeredCameraX)
            writeWord(core, LAYER1_Y_POSITION, queenCameraY)
            writeWord(core, IDEAL_LAYER1_X_POSITION, centeredCameraX)
            writeWord(core, IDEAL_LAYER1_Y_POSITION, queenCameraY)
            val onscreenHeadDraw = core.runUntil(listOf(QUEEN_HEAD_DRAW_PROBE), 10_000_000, 2)
            assertEquals(
                DebugHaltReason.BREAKPOINT,
                onscreenHeadDraw.haltReason,
                "Queen head draw did not resume on-screen; pc=${onscreenHeadDraw.cpu.pc.toString(16)}",
            )
            writeWord(core, SAMUS_X_POSITION, savedSamusX)
            writeWord(core, SAMUS_Y_POSITION, savedSamusY)
            writeWord(core, LAYER1_X_POSITION, savedCameraX)
            writeWord(core, LAYER1_Y_POSITION, savedCameraY)
            writeWord(core, IDEAL_LAYER1_X_POSITION, savedIdealCameraX)
            writeWord(core, IDEAL_LAYER1_Y_POSITION, savedIdealCameraY)
            // Keep the first healthy cycle deterministic: M2's calm selector
            // performs one height-selected strike and one neutral strike.
            writeWord(core, SAMUS_X_POSITION, savedSamusX)
            writeWord(core, SAMUS_Y_POSITION, queenHomeY)
            writeWord(core, SAMUS_INVINCIBILITY_TIMER, 0xFFFF)

            // Milestone 4 reaches the first jaw strike through the real AI and
            // verifies the compact frame-B descriptors before NMI consumes them.
            val firstJawUpload = core.runUntil(listOf(QUEEN_HEAD_UPLOAD_DONE), 100_000_000, MAX_AI_FRAMES)
            assertEquals(
                DebugHaltReason.BREAKPOINT,
                firstJawUpload.haltReason,
                "Queen never queued her open-mouth graphics; phase=${word(core, queen + QUEEN_PHASE_OFFSET)}",
            )
            assertEquals(QUEEN_PHASE_ATTACK_OPEN, word(core, queen + QUEEN_PHASE_OFFSET))
            assertEquals(queenMaxX, word(core, queen + 2))
            assertEquals(QUEEN_ATTACK_COUNT, word(core, queen + QUEEN_ATTACK_COUNT_OFFSET))
            val gfxOffset = word(core, queen + QUEEN_GFX_OFFSET)
            val uploadEnd = word(core, VRAM_WRITE_STACK)
            val uploadStart = uploadEnd - QUEEN_HEAD_UPLOAD_BYTES
            assertTrue(uploadStart >= 0, "Queen head upload underflowed the VRAM queue")
            QUEEN_HEAD_UPLOADS.forEachIndexed { index, expected ->
                val record = VRAM_WRITE_TABLE + uploadStart + index * VRAM_WRITE_RECORD_BYTES
                assertEquals(expected.size, word(core, record), "Queen head upload $index size")
                assertEquals(expected.source, word(core, record + 2), "Queen head upload $index source")
                assertEquals(QUEEN_HEAD_TILES_BANK, byte(core, record + 4), "Queen head upload $index bank")
                assertEquals(
                    QUEEN_DYNAMIC_VRAM_BASE + gfxOffset * 0x10 + expected.destination,
                    word(core, record + 5),
                    "Queen head upload $index destination",
                )
            }

            // Continue from the breakpoint and observe two open/close strikes,
            // then the backward walk to the exact authored home position.
            var maxX = word(core, queen + 2)
            var attackOpenEntries = 0
            var attackClosedEntries = 0
            var sawRetreat = false
            var sawSpit = false
            var returnedHome = false
            var previousPhase = -1
            val maxNeckCursor = mutableMapOf<Int, Int>()
            var sawNeckRetraction = false
            repeat(MAX_AI_FRAMES) {
                core.run()
                val x = word(core, queen + 2)
                val phase = word(core, queen + QUEEN_PHASE_OFFSET)
                maxX = maxOf(maxX, x)
                if (phase != previousPhase) {
                    if (phase == QUEEN_PHASE_ATTACK_OPEN) attackOpenEntries++
                    if (phase == QUEEN_PHASE_ATTACK_CLOSED) attackClosedEntries++
                    previousPhase = phase
                }
                sawRetreat = sawRetreat || phase == QUEEN_PHASE_RETREAT
                sawSpit = sawSpit || phase == QUEEN_PHASE_SPIT_OPEN || phase == QUEEN_PHASE_SPIT_WAIT
                returnedHome = returnedHome || (sawRetreat && x == queenHomeX)
                if (phase == QUEEN_PHASE_ATTACK_OPEN || phase == QUEEN_PHASE_ATTACK_CLOSED) {
                    val neck = word(core, queen + QUEEN_NECK_OFFSET)
                    val pattern = neck ushr 8
                    val cursor = neck and 0xFF
                    assertTrue(pattern in 0..2, "Invalid Queen neck pattern: $pattern")
                    maxNeckCursor[pattern] = maxOf(maxNeckCursor[pattern] ?: 0, cursor)
                    sawNeckRetraction = sawNeckRetraction ||
                        phase == QUEEN_PHASE_ATTACK_CLOSED && cursor in 1 until QUEEN_FORWARD_NECK_LENGTH
                }
                assertTrue(x in queenHomeX..queenMaxX, "Queen left her movement bounds: ${x.toString(16)}")
                assertEquals(queenHomeY, word(core, queen + 6))
            }
            assertEquals(queenMaxX, maxX)
            assertTrue(attackOpenEntries >= 2, "Queen did not perform two open-mouth strikes")
            assertTrue(attackClosedEntries >= 2, "Queen did not close her mouth after both strikes")
            assertTrue(sawRetreat, "Queen never entered her retreat phase")
            assertTrue(returnedHome, "Queen never returned to her home position")
            assertTrue(sawSpit, "Queen never entered her three-blob spit phase")
            assertEquals(QUEEN_FORWARD_NECK_LENGTH, maxNeckCursor[0])
            assertEquals(QUEEN_DOWN_NECK_LENGTH, maxNeckCursor[2])
            assertTrue(sawNeckRetraction, "Queen never retracted along an articulated neck path")

            // Force a clean retreat completion and inspect the native enemy-
            // projectile slots. M2 launches three blobs from the mouth, holds
            // their initial bearing for 16 frames, then corrects course fourteen
            // times at four-frame intervals.
            core.writeWram(ENEMY_PROJECTILE_IDS, ByteArray(ENEMY_PROJECTILE_BYTES))
            writeWord(core, SAMUS_X_POSITION, queenHomeX + 0xA0)
            writeWord(core, SAMUS_Y_POSITION, queenHomeY)
            val spitCameraX = (queenHomeX - 0x80).coerceAtLeast(0)
            val spitCameraY = (queenHomeY - 0x60).coerceAtLeast(0)
            writeWord(core, LAYER1_X_POSITION, spitCameraX)
            writeWord(core, LAYER1_Y_POSITION, spitCameraY)
            writeWord(core, IDEAL_LAYER1_X_POSITION, spitCameraX)
            writeWord(core, IDEAL_LAYER1_Y_POSITION, spitCameraY)
            writeWord(core, queen + 2, queenHomeX)
            writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_RETREAT)
            val firstSpitSpawn = core.runUntil(listOf(SPAWN_ENEMY_PROJECTILE), 10_000_000, 60)
            assertEquals(DebugHaltReason.BREAKPOINT, firstSpitSpawn.haltReason)
            val spitSound = core.runUntil(listOf(QUEUE_SOUND_LIB2_MAX6), 10_000_000, 60)
            assertEquals(DebugHaltReason.BREAKPOINT, spitSound.haltReason)
            assertEquals(QUEEN_SPIT_SOUND, spitSound.cpu.a and 0xFFFF)
            assertEquals(DebugHaltReason.STEP, core.stepInstruction().haltReason)
            val spitRoar = core.runUntil(listOf(QUEUE_SOUND_LIB2_MAX6), 10_000_000, 60)
            assertEquals(DebugHaltReason.BREAKPOINT, spitRoar.haltReason)
            assertEquals(QUEEN_NORMAL_ROAR, spitRoar.cpu.a and 0xFFFF)
            assertEquals(QUEEN_PHASE_SPIT_OPEN, word(core, queen + QUEEN_PHASE_OFFSET))
            assertEquals(QUEEN_SPIT_OPEN_FRAMES, word(core, queen + QUEEN_TIMER_OFFSET))
            val spitSlots = enemyProjectileIds(core).mapIndexedNotNull { index, id ->
                index.takeIf { id == QUEEN_SPIT_PROJECTILE_ID }
            }
            assertEquals(
                QUEEN_SPIT_COUNT,
                spitSlots.size,
                "Enemy projectiles: ${enemyProjectileIds(core).joinToString { it.toString(16) }}",
            )
            spitSlots.forEach { slot ->
                val offset = slot * 2
                assertEquals(queenHomeX + QUEEN_SPIT_X_OFFSET, word(core, ENEMY_PROJECTILE_X + offset))
                assertEquals(queenHomeY - QUEEN_SPIT_Y_OFFSET, word(core, ENEMY_PROJECTILE_Y + offset))
                assertEquals(QUEEN_SPIT_HOMING_INITIAL, word(core, ENEMY_PROJECTILE_TIMERS + offset))
                assertEquals(QUEEN_SPIT_PROPERTIES, word(core, ENEMY_PROJECTILE_PROPERTIES + offset))
            }
            repeat(QUEEN_SPIT_INITIAL_BEARING_FRAMES + 1) { core.run() }
            spitSlots.forEach { slot ->
                val offset = slot * 2
                assertEquals(QUEEN_SPIT_PROJECTILE_ID, word(core, ENEMY_PROJECTILE_IDS + offset))
                assertTrue(word(core, ENEMY_PROJECTILE_X + offset) > queenHomeX + QUEEN_SPIT_X_OFFSET)
                assertEquals(QUEEN_SPIT_HOMING_AFTER_FIRST_CORRECTION, word(core, ENEMY_PROJECTILE_TIMERS + offset))
                assertEquals(QUEEN_SPIT_SPRITEMAP, word(core, ENEMY_PROJECTILE_SPRITEMAPS + offset))
            }

            // Exhausting M2's homing corrections changes a blob to a straight
            // coast; it remains alive until it crosses the viewport margin.
            val coastingOffset = spitSlots.first() * 2
            val projectileCameraX = word(core, LAYER1_X_POSITION)
            val projectileCameraY = word(core, LAYER1_Y_POSITION)
            writeWord(core, ENEMY_PROJECTILE_X + coastingOffset, projectileCameraX + 0x80)
            writeWord(core, ENEMY_PROJECTILE_Y + coastingOffset, projectileCameraY + 0x60)
            writeWord(core, ENEMY_PROJECTILE_TIMERS + coastingOffset, 0)
            core.run()
            assertEquals(QUEEN_SPIT_PROJECTILE_ID, word(core, ENEMY_PROJECTILE_IDS + coastingOffset))
            assertEquals(0xFFFF, word(core, ENEMY_PROJECTILE_TIMERS + coastingOffset))
            writeWord(core, ENEMY_PROJECTILE_X + coastingOffset, projectileCameraX + 0x130)
            core.run()
            assertEquals(0, word(core, ENEMY_PROJECTILE_IDS + coastingOffset))

            // Once all three shootable blobs are gone, the mouth closes and the
            // encounter returns to the health-scaled idle phase.
            core.writeWram(ENEMY_PROJECTILE_IDS, ByteArray(ENEMY_PROJECTILE_BYTES))
            writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_SPIT_OPEN)
            writeWord(core, queen + QUEEN_TIMER_OFFSET, 1)
            core.run()
            assertEquals(QUEEN_PHASE_SPIT_WAIT, word(core, queen + QUEEN_PHASE_OFFSET))
            core.run()
            assertEquals(QUEEN_PHASE_IDLE, word(core, queen + QUEEN_PHASE_OFFSET))

            // M2's 150/100/50 HP split maps to 3000/2000/1000 here. Exercise
            // both exact boundaries, desperation, and recovery back to calm.
            QUEEN_AGGRESSION_CASES.forEach { expected ->
                writeWord(core, queen + 2, queenHomeX)
                writeWord(core, queen + QUEEN_HEALTH_OFFSET, expected.health)
                writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_UNKNOWN)
                core.run()
                assertEquals(expected.tier, word(core, queen + QUEEN_AGGRESSION_OFFSET))
                assertEquals(QUEEN_PHASE_IDLE, word(core, queen + QUEEN_PHASE_OFFSET))
                assertEquals(expected.idleFrames, word(core, queen + QUEEN_TIMER_OFFSET))

                writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_ADVANCE)
                writeWord(core, queen + QUEEN_TIMER_OFFSET, 1)
                core.run()
                assertEquals(QUEEN_PHASE_ATTACK_OPEN, word(core, queen + QUEEN_PHASE_OFFSET))
                assertEquals(expected.openFrames, word(core, queen + QUEEN_TIMER_OFFSET))

                writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_ATTACK_OPEN)
                writeWord(core, queen + QUEEN_NECK_OFFSET, 0)
                core.run()
                assertEquals(QUEEN_PHASE_ATTACK_OPEN, word(core, queen + QUEEN_PHASE_OFFSET))
                assertEquals(expected.openFrames, word(core, queen + QUEEN_TIMER_OFFSET))
                assertEquals(expected.neckSteps, word(core, queen + QUEEN_NECK_OFFSET) and 0xFF)
            }

            // Walking Foley is deliberately sparse: three alternating thuds
            // across the 48-pixel advance/retreat, with no queue call between
            // gait boundaries. These are stock, bank-stable library-3 cues.
            writeWord(core, queen + 2, queenHomeX)
            writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_ADVANCE)
            writeWord(core, queen + QUEEN_TIMER_OFFSET, 0x30)
            val hardStep = core.runUntil(listOf(QUEUE_SOUND_LIB3_MAX3), 10_000_000, 1)
            assertEquals(DebugHaltReason.BREAKPOINT, hardStep.haltReason)
            assertEquals(QUEEN_FOOTSTEP_HARD, hardStep.cpu.a and 0xFFFF)
            core.run()
            writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_ADVANCE)
            writeWord(core, queen + QUEEN_TIMER_OFFSET, 0x20)
            val softStep = core.runUntil(listOf(QUEUE_SOUND_LIB3_MAX3), 10_000_000, 1)
            assertEquals(DebugHaltReason.BREAKPOINT, softStep.haltReason)
            assertEquals(QUEEN_FOOTSTEP_SOFT, softStep.cpu.a and 0xFFFF)
            core.run()
            writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_ADVANCE)
            writeWord(core, queen + QUEEN_TIMER_OFFSET, 0x1F)
            val betweenSteps = core.runUntil(listOf(QUEUE_SOUND_LIB3_MAX3), 10_000_000, 1)
            assertEquals(DebugHaltReason.FRAME_LIMIT, betweenSteps.haltReason)

            // A live-health comparison chooses the sharper custom roar on the
            // first frame below the desperate threshold, independent of the
            // aggression cache and the currently loaded song.
            core.writeWram(ENEMY_PROJECTILE_IDS, ByteArray(ENEMY_PROJECTILE_BYTES))
            writeWord(core, queen + 2, queenHomeX)
            writeWord(core, queen + QUEEN_HEALTH_OFFSET, QUEEN_DESPERATE_HEALTH - 1)
            writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_RETREAT)
            val desperateRoar = core.runUntil(listOf(QUEUE_SOUND_LIB3_MAX3), 10_000_000, 2)
            assertEquals(DebugHaltReason.BREAKPOINT, desperateRoar.haltReason)
            assertEquals(QUEEN_HURT_ROAR, desperateRoar.cpu.a and 0xFFFF)
            core.run()
            core.writeWram(ENEMY_PROJECTILE_IDS, ByteArray(ENEMY_PROJECTILE_BYTES))

            // The articulated head extends beyond the native body rectangle.
            // Its own contact box must still hurt an upright Samus at the tip.
            writeWord(core, queen + 2, queenHomeX)
            writeWord(core, queen + 6, queenHomeY)
            writeWord(core, queen + QUEEN_HEALTH_OFFSET, QUEEN_FULL_HEALTH)
            writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_ATTACK_OPEN)
            writeWord(core, queen + QUEEN_TIMER_OFFSET, QUEEN_ATTACK_OPEN_FRAMES)
            writeWord(core, queen + QUEEN_NECK_OFFSET, QUEEN_FORWARD_NECK_LENGTH)
            writeByte(core, SAMUS_MOVEMENT_TYPE, 0)
            writeWord(core, SAMUS_X_RADIUS, STANDING_SAMUS_X_RADIUS)
            writeWord(core, SAMUS_Y_RADIUS, STANDING_SAMUS_Y_RADIUS)
            writeWord(core, SAMUS_ENERGY, 99)
            writeWord(core, SAMUS_INVINCIBILITY_TIMER, 0)
            writeWord(core, SAMUS_KNOCKBACK_TIMER, 0)
            writeWord(core, SAMUS_X_POSITION, queenHomeX + QUEEN_FORWARD_HEAD_CONTACT_X_OFFSET)
            writeWord(core, SAMUS_Y_POSITION, queenHomeY + QUEEN_FORWARD_HEAD_CONTACT_Y_OFFSET)
            core.run()
            assertTrue(word(core, SAMUS_ENERGY) < 99, "Extended Queen head did not damage upright Samus")
            assertTrue(word(core, SAMUS_INVINCIBILITY_TIMER) in 0x5F..0x60)
            assertTrue(word(core, SAMUS_KNOCKBACK_TIMER) in 4..5)

            // Keep visual verification available without producing test artifacts by
            // default. This catches failures where the enemy exists and executes AI,
            // but its palette/tile DMA never reaches the rendered frame.
            val captureOutput = System.getenv("SMEDIT_CAPTURE_QUEEN_FRAME")?.takeIf(String::isNotBlank)
            if (captureOutput != null) {
                val cameraX = (queenHomeX - 0x80).coerceAtLeast(0)
                val cameraY = (queenHomeY - 0x60).coerceAtLeast(0)
                // Use a complete forward extension so opt-in visual QA includes
                // both neck attachment points rather than an arbitrary idle frame.
                writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_ATTACK_OPEN)
                writeWord(core, queen + QUEEN_TIMER_OFFSET, QUEEN_AGGRESSION_CASES.first().openFrames)
                writeWord(core, queen + QUEEN_NECK_OFFSET, QUEEN_FORWARD_NECK_LENGTH)
                writeWord(core, SAMUS_X_POSITION, queenHomeX + 0x70)
                writeWord(core, SAMUS_Y_POSITION, queenHomeY)
                writeWord(core, LAYER1_X_POSITION, cameraX)
                writeWord(core, LAYER1_Y_POSITION, cameraY)
                writeWord(core, IDEAL_LAYER1_X_POSITION, cameraX)
                writeWord(core, IDEAL_LAYER1_Y_POSITION, cameraY)
                core.run()
            }
            val frame = assertNotNull(core.captureRuntimeSnapshot(includeFrame = true, includeWram = false).frame)
            assertTrue(frame.pixels.any { it and 0x00FF_FFFF != 0 }, "Landing Site frame remained blank")
            captureOutput?.let { outputPath ->
                val image = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_ARGB)
                image.setRGB(0, 0, frame.width, frame.height, frame.pixels, 0, frame.width)
                File(outputPath).also { it.parentFile?.mkdirs() }.let { ImageIO.write(image, "png", it) }
            }
            // Opt-in artifact publishing keeps ordinary tests hermetic while
            // allowing a verified runtime pass to refresh the playable sandbox.
            System.getenv("SMEDIT_EXPORT_QUEEN_ROM")?.takeIf(String::isNotBlank)?.let { outputPath ->
                val requested = File(outputPath)
                val output = if (requested.isAbsolute) requested else File(requireNotNull(root), outputPath)
                output.also { it.parentFile?.mkdirs() }.writeBytes(build.resultRom)
            }

            // Milestone 8: a missile must collide with the articulated mouth,
            // not the Queen's broad native body rectangle. The hit is consumed,
            // deals M2's scaled 1/150 damage, and freezes the exact neck cursor
            // for M2's original $60-frame capture window.
            core.writeWram(SAMUS_PROJECTILE_TYPES, ByteArray(SAMUS_PROJECTILE_BYTES))
            writeWord(core, queen + 2, queenHomeX)
            writeWord(core, queen + 6, queenHomeY)
            writeWord(core, queen + QUEEN_HEALTH_OFFSET, QUEEN_FULL_HEALTH)
            writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_ATTACK_OPEN)
            writeWord(core, queen + QUEEN_TIMER_OFFSET, QUEEN_ATTACK_OPEN_FRAMES)
            writeWord(core, queen + QUEEN_NECK_OFFSET, 0)
            writeWord(core, SAMUS_X_POSITION, queenHomeX + 0xA0)
            writeWord(core, SAMUS_Y_POSITION, queenHomeY)
            writeWord(core, SAMUS_PROJECTILE_COUNTER, 1)
            writeWord(core, SAMUS_PROJECTILE_TYPES, NORMAL_MISSILE_TYPE)
            writeWord(
                core,
                SAMUS_PROJECTILE_X,
                queenHomeX + QUEEN_OPEN_MOUTH_X_OFFSET,
            )
            writeWord(
                core,
                SAMUS_PROJECTILE_Y,
                queenHomeY + QUEEN_OPEN_MOUTH_Y_OFFSET,
            )
            core.run()
            assertEquals(QUEEN_PHASE_STUNNED, word(core, queen + QUEEN_PHASE_OFFSET))
            assertEquals(QUEEN_STUN_FRAMES, word(core, queen + QUEEN_TIMER_OFFSET))
            assertEquals(QUEEN_FULL_HEALTH - QUEEN_MISSILE_DAMAGE, word(core, queen + QUEEN_HEALTH_OFFSET))
            assertEquals(0, word(core, SAMUS_PROJECTILE_TYPES))
            assertEquals(0, word(core, SAMUS_PROJECTILE_COUNTER))
            assertEquals(0, word(core, queen + QUEEN_NECK_OFFSET) and 0xFF)
            core.run()
            assertEquals(QUEEN_STUN_FRAMES - 1, word(core, queen + QUEEN_TIMER_OFFSET))
            assertEquals(0, word(core, queen + QUEEN_NECK_OFFSET) and 0xFF)

            // A missed capture gets exactly the remaining 95 frames, then
            // resumes the interrupted open-mouth lunge on the expiry frame.
            val activeStun = core.serializeState()
            writeWord(core, SAMUS_X_POSITION, queenHomeX + 0x180)
            writeWord(core, SAMUS_Y_POSITION, queenHomeY + 0x80)
            repeat(QUEEN_STUN_FRAMES - 2) { core.run() }
            assertEquals(QUEEN_PHASE_STUNNED, word(core, queen + QUEEN_PHASE_OFFSET))
            assertEquals(1, word(core, queen + QUEEN_TIMER_OFFSET))
            core.run()
            assertEquals(QUEEN_PHASE_ATTACK_OPEN, word(core, queen + QUEEN_PHASE_OFFSET))
            core.unserializeState(activeStun)

            // The native Queen body rectangle overlaps the approach lane. Contact
            // during stun/capture must not damage or knock Samus away from the mouth.
            writeByte(core, SAMUS_MOVEMENT_TYPE, 0)
            writeWord(core, SAMUS_ENERGY, 99)
            writeWord(core, SAMUS_INVINCIBILITY_TIMER, 0)
            writeWord(core, SAMUS_KNOCKBACK_TIMER, 0)
            writeWord(core, SAMUS_X_POSITION, queenHomeX)
            writeWord(core, SAMUS_Y_POSITION, queenHomeY)
            core.run()
            assertEquals(99, word(core, SAMUS_ENERGY))
            assertEquals(0, word(core, SAMUS_INVINCIBILITY_TIMER))
            assertEquals(0, word(core, SAMUS_KNOCKBACK_TIMER))

            // Roll a real Morph Ball toward a fully extended stunned mouth. The
            // first two positions are outside the dedicated actor; the third
            // overlaps it, immediately closes the jaw, and pins Samus to the
            // exact articulated mouth rather than beginning a proximity pull.
            writeWord(core, queen + QUEEN_NECK_OFFSET, QUEEN_FORWARD_NECK_LENGTH)
            val extendedMouthActorX =
                queenHomeX + QUEEN_STUNNED_MOUTH_ACTOR_X_OFFSET + QUEEN_FORWARD_NECK_X_OFFSET
            val extendedMouthActorY =
                queenHomeY + QUEEN_STUNNED_MOUTH_ACTOR_Y_OFFSET + QUEEN_FORWARD_NECK_Y_OFFSET
            writeWord(core, SAMUS_POSE, MORPH_BALL_RIGHT_POSE)
            writeByte(core, SAMUS_MOVEMENT_TYPE, MORPH_BALL_MOVEMENT_TYPE)
            writeWord(core, SAMUS_X_RADIUS, MORPH_BALL_X_RADIUS)
            writeWord(core, SAMUS_Y_RADIUS, MORPH_BALL_Y_RADIUS)
            writeWord(core, SAMUS_X_BASE_SPEED, 0)
            writeWord(core, SAMUS_X_BASE_SUB_SPEED, 0)
            writeWord(core, SAMUS_X_EXTRA_RUN_SPEED, 0)
            writeWord(core, SAMUS_X_EXTRA_RUN_SUB_SPEED, 0)
            writeWord(core, SAMUS_Y_SPEED, 0)
            writeWord(core, SAMUS_Y_SUB_SPEED, 0)
            var approachX = extendedMouthActorX + QUEEN_MOUTH_APPROACH_START
            writeWord(core, SAMUS_X_POSITION, approachX)
            writeWord(core, SAMUS_Y_POSITION, extendedMouthActorY + QUEEN_MOUTH_APPROACH_Y_OFFSET)
            val mouthProbe = core.runUntil(listOf(QUEEN_MOUTH_POSITION_PROBE), 10_000_000, 1)
            assertEquals(DebugHaltReason.BREAKPOINT, mouthProbe.haltReason)
            assertEquals(
                extendedMouthActorX,
                word(core, DP_TEMP_14),
                "Calculated extended mouth actor X did not match the rendered neck path; " +
                    "neck=${word(core, queen + QUEEN_NECK_OFFSET).toString(16)}",
            )
            assertEquals(
                extendedMouthActorY,
                word(core, DP_TEMP_12),
                "Calculated extended mouth actor Y did not match the rendered neck path",
            )
            core.run()
            assertEquals(QUEEN_PHASE_STUNNED, word(core, queen + QUEEN_PHASE_OFFSET))
            var approachFrames = 0
            var heardBite = false
            while (word(core, queen + QUEEN_PHASE_OFFSET) == QUEEN_PHASE_STUNNED && approachFrames < 16) {
                approachX -= QUEEN_MOUTH_APPROACH_STEP
                writeWord(core, SAMUS_X_POSITION, approachX)
                writeWord(core, SAMUS_Y_POSITION, extendedMouthActorY + QUEEN_MOUTH_APPROACH_Y_OFFSET)
                val bite = core.runUntil(listOf(QUEUE_SOUND_LIB2_MAX6), 10_000_000, 1)
                if (bite.haltReason == DebugHaltReason.BREAKPOINT) {
                    assertEquals(QUEEN_BITE_SOUND, bite.cpu.a and 0xFFFF)
                    heardBite = true
                    core.run()
                } else {
                    assertEquals(DebugHaltReason.FRAME_LIMIT, bite.haltReason)
                }
                approachFrames++
            }
            assertEquals(QUEEN_PHASE_CAPTURE_RETRACT, word(core, queen + QUEEN_PHASE_OFFSET))
            assertTrue(approachFrames in 1 until 16, "Morph Ball never overlapped the extended mouth actor")
            assertTrue(heardBite, "Queen capture did not queue its one-shot bite Foley")
            assertTrue(
                word(core, SAMUS_X_POSITION) in
                    (extendedMouthActorX - MORPH_BALL_X_RADIUS)..
                    (extendedMouthActorX + QUEEN_MOUTH_ACTOR_RIGHT + MORPH_BALL_X_RADIUS),
                "Captured Morph Ball left the extended mouth actor",
            )
            assertTrue(
                word(core, SAMUS_Y_POSITION) in
                    (extendedMouthActorY - MORPH_BALL_Y_RADIUS)..
                    (extendedMouthActorY + QUEEN_MOUTH_ACTOR_BOTTOM + MORPH_BALL_Y_RADIUS),
                "Captured Morph Ball left the extended mouth actor",
            )
            assertTrue(
                byte(core, SAMUS_MOVEMENT_TYPE) in MORPH_BALL_MOVEMENT_TYPES,
                "Mouth actor captured a non-Morph movement state",
            )
            assertEquals(MORPH_BALL_Y_RADIUS, word(core, SAMUS_Y_RADIUS))
            assertEquals(SAMUS_LOCKED_HANDLER, word(core, SAMUS_CURRENT_STATE_HANDLER))
            var retractFrames = 0
            while (word(core, queen + QUEEN_PHASE_OFFSET) != QUEEN_PHASE_MOUTH_HELD && retractFrames < 64) {
                core.run()
                retractFrames++
            }
            assertEquals(QUEEN_PHASE_MOUTH_HELD, word(core, queen + QUEEN_PHASE_OFFSET))
            assertTrue(retractFrames in 1 until 64, "Queen did not retract the captured Morph Ball")
            assertTrue(
                word(core, SAMUS_X_POSITION) in
                    (queenHomeX + QUEEN_CAPTURED_MOUTH_X_OFFSET - 1)..
                    (queenHomeX + QUEEN_CAPTURED_MOUTH_X_OFFSET + 1),
                "Captured Morph Ball drifted horizontally out of the retracted jaw",
            )
            assertTrue(
                word(core, SAMUS_Y_POSITION) in
                    (queenHomeY + QUEEN_CAPTURED_MOUTH_Y_OFFSET - 1)..
                    (queenHomeY + QUEEN_CAPTURED_MOUTH_Y_OFFSET + 1),
                "Captured Morph Ball drifted vertically out of the retracted jaw",
            )
            assertTrue(
                byte(core, SAMUS_MOVEMENT_TYPE) in MORPH_BALL_MOVEMENT_TYPES,
                "Captured Samus did not settle into a bomb-capable Morph Ball state",
            )
            assertEquals(MORPH_BALL_Y_RADIUS, word(core, SAMUS_Y_RADIUS))
            assertEquals(SAMUS_NORMAL_HANDLER, word(core, SAMUS_CURRENT_STATE_HANDLER))

            // Exercise the alternate mouth-bomb escape through real controller
            // input. Captured Samus must create a native bomb, wait for its real
            // zero-timer explosion, and leave that explosion visible after the hit.
            writeWord(core, EQUIPPED_ITEMS, word(core, EQUIPPED_ITEMS) or BOMBS_EQUIPPED)
            writeWord(core, SHOT_BINDING, SNES_X_MASK)
            val mouthBombOffset = fireBomb(core)
            assertEquals(QUEEN_PHASE_MOUTH_HELD, word(core, queen + QUEEN_PHASE_OFFSET))
            var mouthFuseFrames = 0
            while (word(core, queen + QUEEN_PHASE_OFFSET) == QUEEN_PHASE_MOUTH_HELD && mouthFuseFrames < 120) {
                core.run()
                mouthFuseFrames++
            }
            assertEquals(QUEEN_PHASE_MOUTH_EJECT, word(core, queen + QUEEN_PHASE_OFFSET))
            assertTrue(mouthFuseFrames in 1 until 120, "Native mouth bomb never reached the Queen")
            assertEquals(SAMUS_LOCKED_HANDLER, word(core, SAMUS_CURRENT_STATE_HANDLER))
            assertEquals(
                QUEEN_FULL_HEALTH - QUEEN_MISSILE_DAMAGE - QUEEN_MOUTH_BOMB_DAMAGE,
                word(core, queen + QUEEN_HEALTH_OFFSET),
            )
            assertEquals(
                SPENT_BOMB_TYPE,
                word(core, SAMUS_PROJECTILE_TYPES + mouthBombOffset) and 0xFF00,
            )
            assertEquals(0, word(core, SAMUS_BOMB_TIMERS + mouthBombOffset - FIRST_BOMB_SLOT_OFFSET))

            // Start a clean swallowed cycle by holding left, including the case
            // where left was already down as the bite completed. The pull into
            // the body is gradual, then one stomach bomb removes exactly 20% of
            // full health and selects M2's seven-vector steep vomit neck.
            writeWord(core, queen + QUEEN_HEALTH_OFFSET, QUEEN_FULL_HEALTH)
            writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_CAPTURE_RETRACT)
            writeWord(core, queen + QUEEN_NECK_OFFSET, 1)
            writeWord(core, SAMUS_X_POSITION, queenHomeX + QUEEN_CAPTURED_MOUTH_X_OFFSET)
            writeWord(core, SAMUS_Y_POSITION, queenHomeY + QUEEN_CAPTURED_MOUTH_Y_OFFSET)
            core.setInput(0, List(JOYPAD_BUTTONS) { if (it == JOYPAD_LEFT) 1 else 0 })
            var heldLeftRetractFrames = 0
            while (word(core, queen + QUEEN_PHASE_OFFSET) == QUEEN_PHASE_CAPTURE_RETRACT && heldLeftRetractFrames < 8) {
                core.run()
                heldLeftRetractFrames++
            }
            assertEquals(QUEEN_PHASE_MOUTH_HELD, word(core, queen + QUEEN_PHASE_OFFSET))
            assertTrue(heldLeftRetractFrames in 1 until 8, "Held-left setup never completed jaw retraction")
            // Left is no longer newly pressed on this frame; only the held-input
            // path can begin swallowing now.
            core.run()
            core.setInput(0, List(JOYPAD_BUTTONS) { 0 })
            assertEquals(QUEEN_PHASE_SWALLOW, word(core, queen + QUEEN_PHASE_OFFSET))
            var swallowFrames = 0
            while (word(core, queen + QUEEN_PHASE_OFFSET) != QUEEN_PHASE_STOMACH_HELD && swallowFrames < 64) {
                core.run()
                swallowFrames++
            }
            assertEquals(QUEEN_PHASE_STOMACH_HELD, word(core, queen + QUEEN_PHASE_OFFSET))
            assertTrue(swallowFrames in 1 until 64, "Samus never reached the Queen's stomach")
            assertEquals(queenHomeX + QUEEN_STOMACH_X_OFFSET, word(core, SAMUS_X_POSITION))
            assertEquals(queenHomeY + QUEEN_STOMACH_Y_OFFSET, word(core, SAMUS_Y_POSITION))
            assertEquals(SAMUS_NORMAL_HANDLER, word(core, SAMUS_CURRENT_STATE_HANDLER))
            assertEquals(SAMUS_HIDDEN_DRAWING_HANDLER, word(core, SAMUS_DRAWING_HANDLER))
            val stomachBombOffset = fireBomb(core)
            assertEquals(QUEEN_PHASE_STOMACH_HELD, word(core, queen + QUEEN_PHASE_OFFSET))
            var stomachFuseFrames = 0
            while (word(core, queen + QUEEN_PHASE_OFFSET) == QUEEN_PHASE_STOMACH_HELD && stomachFuseFrames < 120) {
                core.run()
                stomachFuseFrames++
            }
            assertEquals(QUEEN_PHASE_VOMIT_EXTEND, word(core, queen + QUEEN_PHASE_OFFSET))
            assertTrue(stomachFuseFrames in 1 until 120, "Native stomach bomb never reached the Queen")
            assertEquals(
                SPENT_BOMB_TYPE,
                word(core, SAMUS_PROJECTILE_TYPES + stomachBombOffset) and 0xFF00,
            )
            assertEquals(0, word(core, SAMUS_BOMB_TIMERS + stomachBombOffset - FIRST_BOMB_SLOT_OFFSET))
            assertEquals(SAMUS_LOCKED_HANDLER, word(core, SAMUS_CURRENT_STATE_HANDLER))
            assertEquals(SAMUS_DEFAULT_DRAWING_HANDLER, word(core, SAMUS_DRAWING_HANDLER))
            assertEquals(QUEEN_FULL_HEALTH - QUEEN_STOMACH_BOMB_DAMAGE, word(core, queen + QUEEN_HEALTH_OFFSET))
            assertEquals(QUEEN_VOMIT_PATTERN, word(core, queen + QUEEN_NECK_OFFSET) ushr 8)

            var vomitFrames = 0
            while (word(core, queen + QUEEN_PHASE_OFFSET) != QUEEN_PHASE_VOMIT_HOLD && vomitFrames < 16) {
                core.run()
                vomitFrames++
            }
            assertEquals(QUEEN_PHASE_VOMIT_HOLD, word(core, queen + QUEEN_PHASE_OFFSET))
            assertEquals(QUEEN_VOMIT_NECK_LENGTH, word(core, queen + QUEEN_NECK_OFFSET) and 0xFF)
            assertEquals(QUEEN_VOMIT_HOLD_FRAMES, word(core, queen + QUEEN_TIMER_OFFSET))

            // M2's $50 Queen delay is longer than this port's 24-frame release.
            // The path ends 48 pixels right and only eight pixels above its
            // origin; Samus is then released while the neck remains extended.
            val beforeVomitEjection = core.serializeState()
            val vomitStartX = word(core, SAMUS_X_POSITION)
            val vomitStartY = word(core, SAMUS_Y_POSITION)
            repeat(QUEEN_VOMIT_EJECT_FRAMES) { core.run() }
            assertEquals(QUEEN_PHASE_VOMIT_HOLD, word(core, queen + QUEEN_PHASE_OFFSET))
            assertEquals(
                QUEEN_VOMIT_HOLD_FRAMES - QUEEN_VOMIT_EJECT_FRAMES,
                word(core, queen + QUEEN_TIMER_OFFSET),
            )
            assertEquals(vomitStartX + QUEEN_VOMIT_EJECT_X_DISTANCE, word(core, SAMUS_X_POSITION))
            assertEquals(vomitStartY + QUEEN_VOMIT_EJECT_Y_DISTANCE, word(core, SAMUS_Y_POSITION))
            assertEquals(SAMUS_NORMAL_HANDLER, word(core, SAMUS_CURRENT_STATE_HANDLER))
            assertEquals(SAMUS_DEFAULT_DRAWING_HANDLER, word(core, SAMUS_DRAWING_HANDLER))

            // Continue beyond the release frame. The Queen must finish the
            // remaining hold, retract the neck, and return to retreat without
            // corrupting the long AI return address or relocking Samus.
            var postReleaseFrames = 0
            while (
                word(core, queen + QUEEN_PHASE_OFFSET) != QUEEN_PHASE_RETREAT &&
                postReleaseFrames < QUEEN_POST_RELEASE_FRAME_LIMIT
            ) {
                core.run()
                postReleaseFrames++
            }
            assertEquals(QUEEN_PHASE_RETREAT, word(core, queen + QUEEN_PHASE_OFFSET))
            assertTrue(postReleaseFrames in 1 until QUEEN_POST_RELEASE_FRAME_LIMIT)
            assertEquals(SAMUS_NORMAL_HANDLER, word(core, SAMUS_CURRENT_STATE_HANDLER))
            assertEquals(SAMUS_DEFAULT_DRAWING_HANDLER, word(core, SAMUS_DRAWING_HANDLER))
            core.unserializeState(beforeVomitEjection)

            // Four more completed stomach hits prove the 600/3000 tuning: the
            // fifth total cycle kills the Queen and unlocks/ejects Samus through
            // the native big-enemy death path.
            repeat(4) { cycle ->
                writeWord(core, queen + QUEEN_PHASE_OFFSET, QUEEN_PHASE_STOMACH_HELD)
                writeWord(core, queen + QUEEN_INVINCIBILITY_OFFSET, 0)
                armBomb(core, queenHomeX + QUEEN_STOMACH_X_OFFSET, queenHomeY + QUEEN_STOMACH_Y_OFFSET)
                val expectedHealth = QUEEN_FULL_HEALTH - QUEEN_STOMACH_BOMB_DAMAGE * (cycle + 2)
                var armedFrames = 0
                while (word(core, queen + QUEEN_HEALTH_OFFSET) != expectedHealth && armedFrames < 4) {
                    core.run()
                    armedFrames++
                }
                assertEquals(
                    expectedHealth,
                    word(core, queen + QUEEN_HEALTH_OFFSET),
                    "Synthetic stomach hit $cycle missed after $armedFrames frames",
                )
                if (cycle < 3) {
                    assertEquals(
                        QUEEN_PHASE_VOMIT_EXTEND,
                        word(core, queen + QUEEN_PHASE_OFFSET),
                    )
                } else {
                    var deathFrames = 0
                    while (word(core, queen) == QUEEN_ID && deathFrames < 16) {
                        core.run()
                        deathFrames++
                    }
                    assertEquals(0, word(core, queen), "Five stomach bombs did not finish the Queen death transition")
                    assertEquals(SAMUS_NORMAL_HANDLER, word(core, SAMUS_CURRENT_STATE_HANDLER))
                    assertEquals(SAMUS_DEFAULT_DRAWING_HANDLER, word(core, SAMUS_DRAWING_HANDLER))
                }
            }
        } finally {
            core.close()
        }
    }

    private fun enemyIds(core: LibretroCore): List<Int> =
        (0 until ENEMY_SLOTS).map { word(core, ENEMY_RAM + it * ENEMY_SLOT_SIZE) }

    private fun enemyProjectileIds(core: LibretroCore): List<Int> =
        (0 until ENEMY_PROJECTILE_SLOTS).map { word(core, ENEMY_PROJECTILE_IDS + it * 2) }

    private fun word(core: LibretroCore, address: Int): Int {
        val bytes = core.readWram(address, 2)
        return (bytes[0].toInt() and 0xFF) or ((bytes[1].toInt() and 0xFF) shl 8)
    }

    private fun byte(core: LibretroCore, address: Int): Int = core.readWram(address, 1)[0].toInt() and 0xFF

    private fun writeWord(core: LibretroCore, address: Int, value: Int) {
        core.writeWram(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))
    }

    private fun writeByte(core: LibretroCore, address: Int, value: Int) {
        core.writeWram(address, byteArrayOf(value.toByte()))
    }

    private fun armBomb(core: LibretroCore, x: Int, y: Int) {
        writeWord(core, SAMUS_BOMB_COUNTER, 1)
        writeWord(core, SAMUS_PROJECTILE_INSTRUCTION_POINTERS + FIRST_BOMB_SLOT_OFFSET, BOMB_EXPLOSION_INSTRUCTION_LIST)
        writeWord(core, SAMUS_PROJECTILE_INSTRUCTION_TIMERS + FIRST_BOMB_SLOT_OFFSET, 1)
        writeWord(core, SAMUS_PROJECTILE_PRE_INSTRUCTIONS + FIRST_BOMB_SLOT_OFFSET, BOMB_PRE_INSTRUCTION)
        writeWord(core, SAMUS_PROJECTILE_TYPES + FIRST_BOMB_SLOT_OFFSET, BOMB_TYPE)
        writeWord(core, SAMUS_PROJECTILE_DIRECTIONS + FIRST_BOMB_SLOT_OFFSET, 0)
        writeWord(core, SAMUS_PROJECTILE_X_RADII + FIRST_BOMB_SLOT_OFFSET, BOMB_INITIAL_EXPLOSION_RADIUS)
        writeWord(core, SAMUS_PROJECTILE_Y_RADII + FIRST_BOMB_SLOT_OFFSET, BOMB_INITIAL_EXPLOSION_RADIUS)
        writeWord(core, SAMUS_PROJECTILE_X + FIRST_BOMB_SLOT_OFFSET, x)
        writeWord(core, SAMUS_PROJECTILE_Y + FIRST_BOMB_SLOT_OFFSET, y)
        writeWord(core, SAMUS_BOMB_TIMERS, 0)
    }

    private fun fireBomb(core: LibretroCore): Int {
        core.setInput(0, List(JOYPAD_BUTTONS) { if (it == JOYPAD_X) 1 else 0 })
        core.run()
        core.setInput(0, List(JOYPAD_BUTTONS) { 0 })
        return assertNotNull(
            (FIRST_BOMB_SLOT_OFFSET until SAMUS_PROJECTILE_BYTES step 2).firstOrNull { offset ->
                word(core, SAMUS_PROJECTILE_TYPES + offset) and 0xFF00 == BOMB_TYPE
            },
            "Captured Morph Ball input did not create a native bomb: " +
                "pose=${word(core, SAMUS_POSE).toString(16)}, " +
                "movement=${byte(core, SAMUS_MOVEMENT_TYPE).toString(16)}, " +
                "cooldown=${word(core, SAMUS_PROJECTILE_COOLDOWN_TIMER)}, " +
                "bombs=${word(core, SAMUS_BOMB_COUNTER)}, " +
                "handler=${word(core, SAMUS_CURRENT_STATE_HANDLER).toString(16)}",
        )
    }

    private companion object {
        const val QUEEN_ID = 0xF7D3
        const val ENEMY_RAM = 0x0F78
        const val ENEMY_SLOT_SIZE = 0x40
        const val ENEMY_SLOTS = 32
        const val CRATERIA_AREA = 0x0000
        const val LANDING_SITE_LOAD_STATION = 0x0000
        const val GAME_STATE_LOADING_GAME_DATA = 0x0006
        const val EVENT_FLAGS = 0xD820
        const val EVENT_FLAG_BYTES = 3
        const val SAMUS_TILE_TRANSFER_STATE = 0x071D
        const val SAMUS_TILE_TRANSFER_STATE_BYTES = 6
        const val MAIN_GAME_STATE_DISPATCH = 0x828963
        const val LOAD_FROM_LOAD_STATION_AREA_READ = 0x80C443
        const val DEFAULT_LANDING_SITE_STATE = 0xEA64
        const val DEFAULT_LANDING_SITE_POPULATION = 0xEDA9
        const val QUEEN_INIT_AI = 0xB5F000
        const val QUEEN_HEAD_DRAW_PROBE = 0xB8FFE8
        const val QUEEN_HEAD_UPLOAD_DONE = 0xB8FFF0
        const val QUEEN_MOUTH_POSITION_PROBE = 0xB8FFD8
        const val DP_TEMP_12 = 0x0012
        const val DP_TEMP_14 = 0x0014
        const val QUEEN_ADVANCE_DISTANCE = 0x30
        const val QUEEN_OFFSCREEN_CAMERA_DISTANCE = 0x180
        const val QUEEN_PHASE_OFFSET = 0x30
        const val QUEEN_TIMER_OFFSET = 0x32
        const val QUEEN_HOME_X_OFFSET = 0x34
        const val QUEEN_HOME_Y_OFFSET = 0x36
        const val QUEEN_ATTACK_COUNT_OFFSET = 0x38
        const val QUEEN_AGGRESSION_OFFSET = 0x3A
        const val QUEEN_NECK_OFFSET = 0x3C
        const val QUEEN_HEALTH_OFFSET = 0x14
        const val QUEEN_GFX_OFFSET = 0x20
        const val QUEEN_INVINCIBILITY_OFFSET = 0x28
        const val QUEEN_PHASE_IDLE = 0x0000
        const val QUEEN_PHASE_ADVANCE = 0x0001
        const val QUEEN_PHASE_ATTACK_OPEN = 0x0002
        const val QUEEN_PHASE_ATTACK_CLOSED = 0x0003
        const val QUEEN_PHASE_RETREAT = 0x0004
        const val QUEEN_PHASE_SPIT_OPEN = 0x0005
        const val QUEEN_PHASE_SPIT_WAIT = 0x0006
        const val QUEEN_PHASE_STUNNED = 0x0007
        const val QUEEN_PHASE_CAPTURE_PULL = 0x0008
        const val QUEEN_PHASE_CAPTURE_RETRACT = 0x0009
        const val QUEEN_PHASE_MOUTH_HELD = 0x000A
        const val QUEEN_PHASE_SWALLOW = 0x000B
        const val QUEEN_PHASE_STOMACH_HELD = 0x000C
        const val QUEEN_PHASE_MOUTH_EJECT = 0x000D
        const val QUEEN_PHASE_VOMIT_EXTEND = 0x000E
        const val QUEEN_PHASE_VOMIT_HOLD = 0x000F
        const val QUEEN_PHASE_UNKNOWN = 0xFFFF
        const val QUEEN_FULL_HEALTH = 3000
        const val QUEEN_DESPERATE_HEALTH = 1000
        const val QUEEN_ATTACK_OPEN_FRAMES = 0x12
        const val QUEEN_STUN_FRAMES = 0x60
        const val QUEEN_MISSILE_DAMAGE = 20
        const val QUEEN_MOUTH_BOMB_DAMAGE = 200
        const val QUEEN_STOMACH_BOMB_DAMAGE = 600
        const val QUEEN_OPEN_MOUTH_X_OFFSET = 0x1E
        const val QUEEN_OPEN_MOUTH_Y_OFFSET = -0x0A
        const val QUEEN_STUNNED_MOUTH_ACTOR_X_OFFSET = 0x21
        const val QUEEN_STUNNED_MOUTH_ACTOR_Y_OFFSET = -0x06
        const val QUEEN_CAPTURED_MOUTH_X_OFFSET = 0x2A
        const val QUEEN_CAPTURED_MOUTH_Y_OFFSET = 0x02
        const val QUEEN_FORWARD_NECK_X_OFFSET = 0x30
        const val QUEEN_FORWARD_NECK_Y_OFFSET = 0x03
        const val QUEEN_MOUTH_APPROACH_START = 0x24
        const val QUEEN_MOUTH_APPROACH_Y_OFFSET = 0x00
        const val QUEEN_MOUTH_APPROACH_STEP = 0x04
        const val QUEEN_MOUTH_ACTOR_RIGHT = 0x12
        const val QUEEN_MOUTH_ACTOR_BOTTOM = 0x21
        const val QUEEN_STOMACH_X_OFFSET = -0x18
        const val QUEEN_STOMACH_Y_OFFSET = 0x08
        const val QUEEN_VOMIT_PATTERN = 3
        const val QUEEN_VOMIT_NECK_LENGTH = 7
        const val QUEEN_VOMIT_HOLD_FRAMES = 0x50
        const val QUEEN_VOMIT_EJECT_FRAMES = 0x18
        const val QUEEN_VOMIT_EJECT_X_DISTANCE = 0x30
        const val QUEEN_VOMIT_EJECT_Y_DISTANCE = -0x08
        const val QUEEN_POST_RELEASE_FRAME_LIMIT = 0x80
        const val QUEEN_ATTACK_COUNT = 0x0002
        const val QUEEN_FORWARD_NECK_LENGTH = 0x17
        const val QUEEN_DOWN_NECK_LENGTH = 0x14
        const val QUEEN_FORWARD_HEAD_CONTACT_X_OFFSET = 0x54
        const val QUEEN_FORWARD_HEAD_CONTACT_Y_OFFSET = -0x01
        const val QUEEN_SPIT_PROJECTILE_ID = 0xF4A6
        const val QUEEN_SPIT_COUNT = 3
        const val QUEEN_SPIT_OPEN_FRAMES = 0x20
        const val QUEEN_SPIT_X_OFFSET = 0x38
        const val QUEEN_SPIT_Y_OFFSET = 0x04
        const val QUEEN_SPIT_INITIAL_BEARING_FRAMES = 0x10
        const val QUEEN_SPIT_HOMING_INITIAL = 0x0E10
        const val QUEEN_SPIT_HOMING_AFTER_FIRST_CORRECTION = 0x0D03
        const val QUEEN_SPIT_PROPERTIES = 0x1060
        const val QUEEN_SPIT_SPRITEMAP = 0xFFF1
        const val QUEEN_SPIT_SOUND = 0x004C
        const val QUEEN_BITE_SOUND = 0x0053
        const val QUEEN_NORMAL_ROAR = 0x0080
        const val QUEEN_HURT_ROAR = 0x0030
        const val QUEEN_FOOTSTEP_HARD = 0x0004
        const val QUEEN_FOOTSTEP_SOFT = 0x0005
        const val ENEMY_PROJECTILE_SLOTS = 18
        const val ENEMY_PROJECTILE_BYTES = ENEMY_PROJECTILE_SLOTS * 2
        const val ENEMY_PROJECTILE_IDS = 0x1997
        const val ENEMY_PROJECTILE_TIMERS = 0x19DF
        const val ENEMY_PROJECTILE_X = 0x1A4B
        const val ENEMY_PROJECTILE_Y = 0x1A93
        const val ENEMY_PROJECTILE_SPRITEMAPS = 0x1B6B
        const val ENEMY_PROJECTILE_PROPERTIES = 0x1BD7
        const val SAMUS_X_POSITION = 0x0AF6
        const val SAMUS_Y_POSITION = 0x0AFA
        const val SAMUS_X_RADIUS = 0x0AFE
        const val SAMUS_Y_RADIUS = 0x0B00
        const val SAMUS_Y_SUB_SPEED = 0x0B2C
        const val SAMUS_Y_SPEED = 0x0B2E
        const val SAMUS_X_EXTRA_RUN_SPEED = 0x0B42
        const val SAMUS_X_EXTRA_RUN_SUB_SPEED = 0x0B44
        const val SAMUS_X_BASE_SPEED = 0x0B46
        const val SAMUS_X_BASE_SUB_SPEED = 0x0B48
        const val EQUIPPED_ITEMS = 0x09A2
        const val SHOT_BINDING = 0x09B2
        const val SAMUS_ENERGY = 0x09C2
        const val SAMUS_POSE = 0x0A1C
        const val SAMUS_MOVEMENT_TYPE = 0x0A1F
        const val MORPH_BALL_RIGHT_POSE = 0x1D
        const val MORPH_BALL_MOVEMENT_TYPE = 0x04
        const val MORPH_BALL_X_RADIUS = 0x07
        const val MORPH_BALL_Y_RADIUS = 0x07
        const val STANDING_SAMUS_X_RADIUS = 0x05
        const val STANDING_SAMUS_Y_RADIUS = 0x18
        const val SAMUS_CURRENT_STATE_HANDLER = 0x0A42
        const val SAMUS_DRAWING_HANDLER = 0x0A5C
        const val SAMUS_NORMAL_HANDLER = 0xE695
        const val SAMUS_LOCKED_HANDLER = 0xE713
        const val SAMUS_HIDDEN_DRAWING_HANDLER = 0xE90E
        const val SAMUS_DEFAULT_DRAWING_HANDLER = 0xEB52
        const val SAMUS_INVINCIBILITY_TIMER = 0x18A8
        const val SAMUS_KNOCKBACK_TIMER = 0x18AA
        const val SAMUS_PROJECTILE_X = 0x0B64
        const val SAMUS_PROJECTILE_Y = 0x0B78
        const val SAMUS_PROJECTILE_X_RADII = 0x0BB4
        const val SAMUS_PROJECTILE_Y_RADII = 0x0BC8
        const val SAMUS_PROJECTILE_DIRECTIONS = 0x0C04
        const val SAMUS_PROJECTILE_TYPES = 0x0C18
        const val SAMUS_PROJECTILE_INSTRUCTION_POINTERS = 0x0C40
        const val SAMUS_PROJECTILE_INSTRUCTION_TIMERS = 0x0C54
        const val SAMUS_PROJECTILE_PRE_INSTRUCTIONS = 0x0C68
        const val SAMUS_BOMB_TIMERS = 0x0C86
        const val SAMUS_PROJECTILE_COOLDOWN_TIMER = 0x0CCC
        const val SAMUS_PROJECTILE_COUNTER = 0x0CCE
        const val SAMUS_BOMB_COUNTER = 0x0CD2
        const val SAMUS_PROJECTILE_BYTES = 0x14
        const val FIRST_BOMB_SLOT_OFFSET = 0x0A
        const val NORMAL_MISSILE_TYPE = 0x0100
        const val BOMB_TYPE = 0x0500
        const val SPENT_BOMB_TYPE = 0x0600
        const val BOMB_EXPLOSION_INSTRUCTION_LIST = 0xA06B
        const val BOMB_PRE_INSTRUCTION = 0xB099
        const val BOMB_INITIAL_EXPLOSION_RADIUS = 0x0008
        const val BOMBS_EQUIPPED = 0x1000
        const val SNES_X_MASK = 0x0040
        const val JOYPAD_BUTTONS = 12
        const val JOYPAD_LEFT = 6
        const val JOYPAD_X = 9
        val MORPH_BALL_MOVEMENT_TYPES = setOf(0x04, 0x08, 0x11, 0x12, 0x13)
        const val LAYER1_X_POSITION = 0x0911
        const val LAYER1_Y_POSITION = 0x0915
        const val IDEAL_LAYER1_X_POSITION = 0x0B0A
        const val IDEAL_LAYER1_Y_POSITION = 0x0B0E
        const val SPAWN_ENEMY_PROJECTILE = 0x868027
        const val QUEUE_SOUND_LIB2_MAX6 = 0x8090CB
        const val QUEUE_SOUND_LIB3_MAX3 = 0x809139
        const val VRAM_WRITE_TABLE = 0x00D0
        const val VRAM_WRITE_STACK = 0x0330
        const val VRAM_WRITE_RECORD_BYTES = 7
        const val QUEEN_HEAD_UPLOAD_BYTES = VRAM_WRITE_RECORD_BYTES * 6
        const val QUEEN_DYNAMIC_VRAM_BASE = 0x7000
        const val QUEEN_HEAD_TILES_BANK = 0xB6
        val QUEEN_HEAD_UPLOADS = listOf(
            HeadUpload(0x0080, 0xF200, 0x00C0),
            HeadUpload(0x0080, 0xF280, 0x01C0),
            HeadUpload(0x0080, 0xF300, 0x02C0),
            HeadUpload(0x0080, 0xF380, 0x03C0),
            HeadUpload(0x0080, 0xF400, 0x04C0),
            HeadUpload(0x0080, 0xF480, 0x05C0),
        )
        val QUEEN_AGGRESSION_CASES = listOf(
            AggressionCase(2000, 0, 90, 18, 1),
            AggressionCase(1999, 1, 60, 18, 1),
            AggressionCase(1000, 1, 60, 18, 1),
            AggressionCase(999, 2, 30, 9, 2),
            AggressionCase(3000, 0, 90, 18, 1),
        )
        val QUEEN_RESOURCE_RANGE = 0xF000..0xFFFF
        const val MAX_RELOAD_FRAMES = 600
        const val MAX_RENDER_FRAMES = 300
        const val MAX_AI_FRAMES = 360
    }

    private data class HeadUpload(val size: Int, val source: Int, val destination: Int)
    private data class AggressionCase(
        val health: Int,
        val tier: Int,
        val idleFrames: Int,
        val openFrames: Int,
        val neckSteps: Int,
    )
}
