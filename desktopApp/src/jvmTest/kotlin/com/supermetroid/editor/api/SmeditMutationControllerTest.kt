package com.supermetroid.editor.api

import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.CustomItemDef
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.FxChange
import com.supermetroid.editor.data.MusicChannelEdit
import com.supermetroid.editor.data.MusicCommandEdit
import com.supermetroid.editor.data.MusicNativeBaselineEdit
import com.supermetroid.editor.data.MusicNoteEdit
import com.supermetroid.editor.data.MusicTrackDefinition
import com.supermetroid.editor.data.MusicTrackEdit
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.data.RoomStateResourceLinks
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.StateDataChange
import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.rom.EnvironmentalDamagePatch
import com.supermetroid.editor.rom.LZ5Compressor
import com.supermetroid.editor.rom.NativeLiquidOptions
import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.ProjectRoomExporter
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SourceEnemyGraphics
import com.supermetroid.editor.rom.SourceEnemyPopulation
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.projectRoomStateCondition
import com.supermetroid.editor.asm.objectSourceTestRom
import com.supermetroid.editor.ui.DraftLayer
import com.supermetroid.editor.ui.DraftLayout
import com.supermetroid.editor.ui.levelWordAt
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.MusicAiSupport
import com.supermetroid.editor.ui.MusicEditConversion
import com.supermetroid.editor.ui.effectiveMapStationData
import com.supermetroid.editor.ui.effectiveMinimapData
import com.supermetroid.editor.ui.findAvailableRoomMapPosition
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertContains
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class SmeditMutationControllerTest {
    @Test
    fun `starting master volume is inspected staged encoded and undoable for one track`() {
        val editor = editor().also(::installProjectMusicFixtures)
        val parser = RomParser(objectSourceTestRom())
        val key = "03:07"
        val baseline = editor.project.musicTracks.getValue(key).baseline
        val sibling = editor.project.musicTracks.getValue("03:08")
        val voice = baseline.channels[1]
        voice.notes += listOf(MusicNoteEdit(48, 24, 0x92), baseline.channels[0].notes.removeAt(0))
        voice.commands += listOf(
            MusicCommandEdit(0, 0xED, listOf(208)),
            MusicCommandEdit(12, 0xE6, listOf(24, 200)),
            MusicCommandEdit(36, 0xE5, listOf(224)),
        )
        val oldNotes = baseline.channels.map { it.notes.toList() }
        val oldCommands = baseline.channels.map { it.commands.toList() }
        val access = DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { emptyList() }, { null })
        val registry = SmeditToolRegistry(access)
        fun inspect() = registry.execute("get_music_track", buildJsonObject {
            put("track", key)
            put("channel", 7)
            put("start_tick", 40)
            put("command_limit", 1)
        }).output.getValue("data").jsonObject

        var encodedLevel: List<Int>? = null
        val controller = DesktopSmeditMutationController(
            editor, FakeWorkspace(), parser = { parser },
            musicProjectValidator = { _, project ->
                val edit = project.musicEdits.getValue(key)
                val ram = ByteArray(65536)
                NspcSequence.encode(MusicEditConversion.toSong(edit), 7, failOnOverflow = true)
                    .forEach { (address, bytes) -> bytes.copyInto(ram, address) }
                val song = NspcSequence.parse(ram, 7)
                encodedLevel = song.channels[1].commands.single { it.tick == 0 && it.command == 0xE5 }.params.toList()
            },
        )
        fun setVolume(level: Int) = controller.plan("edit_music_track", buildJsonObject {
            put("track", key)
            put("master_volume", level)
        })

        assertEquals(JsonArray(emptyList()), inspect().getValue("startingMasterVolumeLevels"))
        assertEquals(JsonPrimitive(true), inspect().getValue("hasMasterVolumeAutomation"))
        for (invalid in listOf(-1, 256)) assertEquals("invalid_arguments", setVolume(invalid).errorCode())
        val planning = setVolume(255)
        val plan = assertNotNull(planning.plan, planning.result.output.toString())
        assertEquals(JsonPrimitive(255), planning.result.output.getValue("master_volume"))
        assertEquals(emptyList(), plan.music?.beforeMasterVolumeLevels)
        assertEquals(255, plan.music?.afterMasterVolume)
        assertTrue(plan.warnings.any { "fades or later events" in it })
        assertEquals(listOf(255), encodedLevel)
        assertTrue(editor.project.musicEdits.isEmpty())
        val direct = registry.execute("edit_music_track", buildJsonObject {
            put("track", key)
            put("master_volume", 255)
        })
        assertTrue(direct.isError)
        assertEquals(JsonPrimitive("approval_required"), direct.output.getValue("error").jsonObject.getValue("code"))

        controller.approve(plan.id)
        val edit = editor.project.musicEdits.getValue(key)
        assertEquals(oldNotes, edit.channels.map { it.notes })
        assertEquals(oldCommands[0], edit.channels[0].commands)
        assertEquals(listOf(MusicCommandEdit(0, 0xE5, listOf(255))) + oldCommands[1], edit.channels[1].commands)
        assertEquals(sibling, editor.project.musicTracks.getValue("03:08"))
        assertEquals(setOf(key), editor.project.musicEdits.keys)
        assertEquals(JsonArray(listOf(JsonPrimitive(255))), inspect().getValue("startingMasterVolumeLevels"))

        controller.undo()
        assertTrue(editor.project.musicEdits.isEmpty())
        controller.redo()
        assertEquals(edit, editor.project.musicEdits.getValue(key))
        assertEquals("no_changes", setVolume(255).errorCode())

        val mute = setVolume(0)
        val mutePlan = assertNotNull(mute.plan, mute.result.output.toString())
        assertEquals(listOf(255), mutePlan.music?.beforeMasterVolumeLevels)
        assertEquals(0, mutePlan.music?.afterMasterVolume)
        assertEquals(listOf(0), encodedLevel)
        controller.approve(mutePlan.id)
        assertEquals(listOf(MusicCommandEdit(0, 0xE5, listOf(0))) + oldCommands[1],
            editor.project.musicEdits.getValue(key).channels[1].commands)
    }

    @Test
    fun `whole voices guard notes outside the inspection window and mute native fades atomically`() {
        val editor = editor().also(::installProjectMusicFixtures)
        val parser = RomParser(objectSourceTestRom())
        val track = "03:07"
        val channels = editor.project.musicTracks.getValue(track).baseline.channels
        channels[0].commands += MusicCommandEdit(12, 0xEE, listOf(8, 188))
        repeat(600) { channels[7].notes += MusicNoteEdit(it * 24, 12, 0x90) }
        val access = DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { emptyList() }, { null })
        val registry = SmeditToolRegistry(access)
        val controller = DesktopSmeditMutationController(editor, access, parser = { parser }, musicProjectValidator = { _, project ->
            NspcSequence.encodedSequenceSize(MusicEditConversion.toSong(project.musicEdits.getValue(track)))
        })
        fun revision() = registry.execute("get_music_track", buildJsonObject {
            put("track", track)
            put("end_tick", 24)
            put("note_limit", 0)
            put("command_limit", 0)
        }).output.getValue("data").jsonObject.getValue("revision")
        val request = buildJsonObject {
            put("track", track)
            put("expected_track_revision", revision())
            put("voice_edits", Json.parseToJsonElement("""[{"voice":1,"operation":"mute"},{"voice":8,"operation":"clear_notes"}]"""))
        }
        val last = channels[7].notes.removeLast()
        assertEquals("stale_music_track", controller.plan("edit_music_track", request).errorCode())
        channels[7].notes += last
        val mixed = JsonObject(request + ("note_operations" to Json.parseToJsonElement("""[{"operation":"delete"}]""")))
        assertEquals("invalid_arguments", controller.plan("edit_music_track", mixed).errorCode())
        val staged = controller.plan("edit_music_track", request)
        val plan = assertNotNull(staged.plan, staged.result.outputJson())
        assertEquals(600, plan.music?.deletedNotes)
        assertTrue(editor.project.musicEdits.isEmpty())
        controller.approve(plan.id)
        val after = editor.project.musicEdits.getValue(track).channels
        assertEquals(channels[0].notes, after[0].notes)
        assertEquals(listOf(0), after[0].commands.single { it.command == 0xED }.params)
        assertEquals(listOf(8, 0), after[0].commands.single { it.command == 0xEE }.params)
        assertTrue(after[7].notes.isEmpty())
        controller.undo()
        assertEquals(request["expected_track_revision"], revision())
    }

    @Test
    fun `project owned note edits apply undo redo and reject stale handles without ROM fixtures`() {
        val editor = editor().also(::installProjectMusicFixtures)
        val parser = RomParser(objectSourceTestRom())
        var validations = 0
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(),
            parser = { parser },
            musicProjectValidator = { _, project ->
                validations++
                val edit = project.musicEdits.getValue("03:07")
                com.supermetroid.editor.rom.NspcSequence.encodedSequenceSize(
                    com.supermetroid.editor.ui.MusicEditConversion.toSong(edit),
                )
            },
        )
        val stale = controller.plan("edit_music_track", buildJsonObject {
            put("track", "03:07")
            put("note_operations", JsonArray(listOf(buildJsonObject {
                put("operation", "update")
                put("channel", 0)
                put("note_index", 0)
                put("expected_tick", 1)
                put("expected_note_value", 0x90)
                put("note_value", 0x91)
            })))
        })
        assertEquals("stale_music_note", stale.errorCode())

        val planning = controller.plan("edit_music_track", buildJsonObject {
            put("track", "03:07")
            put("expected_tempo", 36)
            put("tempo", 40)
            put("note_operations", JsonArray(listOf(
                buildJsonObject {
                    put("operation", "update")
                    put("channel", 0)
                    put("note_index", 0)
                    put("expected_tick", 0)
                    put("expected_note_value", 0x90)
                    put("note_value", 0x91)
                },
                buildJsonObject {
                    put("operation", "add")
                    put("channel", 0)
                    put("tick", 48)
                    put("duration", 24)
                    put("note_value", 0x92)
                    put("instrument", 2)
                },
            )))
        })
        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(1, validations)
        assertTrue(editor.project.musicEdits.isEmpty())

        controller.approve(planning.plan!!.id)
        assertEquals(40, editor.project.musicEdits.getValue("03:07").tempo)
        assertEquals(listOf(0x91, 0x92), editor.project.musicEdits.getValue("03:07").channels[0].notes.map { it.noteValue })
        assertEquals(listOf(40), editor.project.musicEdits.getValue("03:07").channels[0].commands.single().params)
        controller.undo()
        assertTrue(editor.project.musicEdits.isEmpty())
        controller.redo()
        assertEquals(40, editor.project.musicEdits.getValue("03:07").tempo)
    }

    @Test
    fun `same bank arrangement replacement preserves target identity and is undoable`() {
        val editor = editor().also(::installProjectMusicFixtures)
        val parser = RomParser(objectSourceTestRom())
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(),
            parser = { parser },
            musicProjectValidator = { _, project ->
                assertEquals(0x90, project.musicEdits.getValue("03:08").channels[0].notes.single().noteValue)
            },
        )

        val planning = controller.plan("replace_music_track", buildJsonObject {
            put("source_track", "03:07")
            put("target_track", "03:08")
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals("03:08", planning.plan?.music?.targetTrackId)
        assertTrue(editor.project.musicEdits.isEmpty())
        controller.approve(planning.plan!!.id)
        assertEquals("AI Fixture B", editor.project.musicEdits.getValue("03:08").trackName)
        assertEquals(0x90, editor.project.musicEdits.getValue("03:08").channels[0].notes.single().noteValue)
        controller.undo()
        assertTrue(editor.project.musicEdits.isEmpty())
    }

    @Test
    fun `music clone is approval backed and undo redo restore the catalog`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val planning = controller.plan("clone_music_track", buildJsonObject {
            put("source_track", "03:05")
            put("name", "AI Title Copy")
            put("bank_mode", "same_bank")
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.MUSIC, planning.plan?.kind)
        assertTrue(editor.project.musicTracks.isEmpty(), "Planning must not create a track")
        val targetId = planning.plan!!.music!!.targetTrackId

        controller.approve(planning.plan!!.id)
        assertTrue(targetId in editor.project.musicTracks)
        assertTrue(editor.dirty)

        controller.undo()
        assertFalse(targetId in editor.project.musicTracks)
        controller.redo()
        assertTrue(targetId in editor.project.musicTracks)
    }

    @Test
    fun `project track rename preserves identity synchronizes saved edit and supports approval undo redo`() {
        val editor = editor().also(::installProjectMusicFixtures)
        val key = MusicTrackEdit.key(0x03, 0x07)
        val definition = editor.project.musicTracks.getValue(key)
        editor.project.musicEdits[key] = MusicTrackEdit(
            songSet = definition.songSet,
            playIndex = definition.playIndex,
            trackName = definition.name,
            tempo = definition.baseline.tempo,
            channels = definition.baseline.channels,
        )
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())

        val planning = controller.plan("rename_music_track", buildJsonObject {
            put("track", key)
            put("name", "Renamed Fixture")
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals("rename", planning.plan?.music?.operation)
        assertEquals(key, planning.plan?.music?.targetTrackId)
        assertEquals("AI Fixture A", planning.plan?.music?.sourceTrackName)
        assertEquals("Renamed Fixture", planning.plan?.music?.targetTrackName)
        assertEquals("AI Fixture A", editor.project.musicTracks.getValue(key).name, "Planning must not rename")

        controller.approve(planning.plan!!.id)
        assertEquals(setOf(key, "03:08"), editor.project.musicTracks.keys)
        assertEquals("Renamed Fixture", editor.project.musicTracks.getValue(key).name)
        assertEquals("Renamed Fixture", editor.project.musicEdits.getValue(key).trackName)
        controller.undo()
        assertEquals("AI Fixture A", editor.project.musicTracks.getValue(key).name)
        assertEquals("AI Fixture A", editor.project.musicEdits.getValue(key).trackName)
        controller.redo()
        assertEquals("Renamed Fixture", editor.project.musicTracks.getValue(key).name)

        assertEquals(
            "music_track_not_project_owned",
            controller.plan("rename_music_track", buildJsonObject {
                put("track", "03:05")
                put("name", "Native Rename")
            }).errorCode(),
        )
    }

    @Test
    fun `music note edits require inspected expected values and preserve approval atomicity`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val source = MusicAiSupport.track(parser, editor.project, "03:05")!!
        val channel = source.song.channels.indices.first { source.song.channels[it].notes.isNotEmpty() }
        val inspected = source.song.channels[channel].notes.first()
        val stale = controller.plan("edit_music_track", buildJsonObject {
            put("track", "03:05")
            put("note_operations", JsonArray(listOf(buildJsonObject {
                put("operation", "delete")
                put("channel", channel)
                put("note_index", 0)
                put("expected_tick", inspected.tick + 1)
                put("expected_note_value", inspected.noteValue)
            })))
        })
        assertEquals("stale_music_note", stale.errorCode())
        assertTrue(editor.project.musicEdits.isEmpty())

        val endTick = source.song.channels[channel].totalTicks
        val newTempo = if (source.song.tempo == 255) 254 else source.song.tempo + 1
        val planning = controller.plan("edit_music_track", buildJsonObject {
            put("track", "03:05")
            put("expected_tempo", source.song.tempo)
            put("tempo", newTempo)
            put("note_operations", JsonArray(listOf(buildJsonObject {
                put("operation", "add")
                put("channel", channel)
                put("tick", endTick)
                put("duration", 24)
                put("note_value", 0xA4)
                put("instrument", inspected.instrument)
            })))
        })
        assertFalse(planning.result.isError, planning.result.output.toString())
        assertTrue(editor.project.musicEdits.isEmpty(), "Planning must not save the arrangement")

        controller.approve(planning.plan!!.id)
        val edit = editor.project.musicEdits.getValue("03:05")
        assertEquals(newTempo, edit.tempo)
        assertEquals(source.song.channels.sumOf { it.notes.size } + 1, edit.channels.sumOf { it.notes.size })
        controller.undo()
        assertTrue(editor.project.musicEdits.isEmpty())
    }

    @Test
    fun `instrument synth and name edits require shared bank acknowledgement and support undo redo`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor()
        val source = com.supermetroid.editor.ui.MusicBankResolver.sourceRam(parser, editor.project, 0x03)
        val entry = com.supermetroid.editor.rom.NspcRenderer.readInstrumentTable(source)[2]
        val availableSamples = com.supermetroid.editor.ui.MusicSampleCatalog.read(source).filterNot { it.isNoise }
        val redundantSampleSource = entry.srcn.takeIf { current -> availableSamples.any { it.srcn == current } }
            ?: availableSamples.first().srcn
        val redundantNoiseRate = if (entry.srcn >= 0x80) entry.srcn and 31 else 11
        val newAttack = if ((entry.adsr1 and 15) == 15) 14 else (entry.adsr1 and 15) + 1
        var validations = 0
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(),
            parser = { parser },
            musicProjectValidator = { _, project ->
                validations++
                assertEquals("Molten pulse", project.musicInstrumentNames["03:02"])
                assertEquals(newAttack, project.musicInstrumentBanks.getValue("03").instruments.getValue(2).adsr1 and 15)
                assertEquals(entry.srcn, project.musicInstrumentBanks.getValue("03").instruments.getValue(2).srcn)
            },
        )
        fun arguments(acknowledge: Boolean, expectedAttack: Int = entry.adsr1) = buildJsonObject {
            put("track", "03:05")
            put("acknowledge_shared_bank", acknowledge)
            put("instrument_edits", JsonArray(listOf(buildJsonObject {
                put("index", 2)
                put("expected_srcn", entry.srcn)
                put("expected_adsr1", expectedAttack)
                put("expected_adsr2", entry.adsr2)
                put("expected_gain", entry.gain)
                put("expected_native_pitch", entry.nativePitch)
                put("expected_name", "")
                put("name", "Molten pulse")
                put("sample_source", redundantSampleSource)
                put("noise_rate", redundantNoiseRate)
                put("envelope_mode", "adsr")
                put("attack_rate", newAttack)
            })))
        }

        assertEquals(
            "shared_bank_acknowledgement_required",
            controller.plan("edit_music_instruments", arguments(acknowledge = false)).errorCode(),
        )
        assertEquals(
            "stale_music_instrument",
            controller.plan("edit_music_instruments", arguments(acknowledge = true, expectedAttack = entry.adsr1 xor 1)).errorCode(),
        )

        val planning = controller.plan("edit_music_instruments", arguments(acknowledge = true))
        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals("instrument_edit", planning.plan?.music?.operation)
        assertEquals("Molten pulse", planning.plan?.music?.instrumentChanges?.single()?.afterName)
        assertTrue(planning.plan?.warnings.orEmpty().any { it.contains("shared by") })
        assertTrue(planning.plan?.warnings.orEmpty().any { it.contains("supplied both source values") })
        assertTrue(editor.project.musicInstrumentBanks.isEmpty(), "Planning must not write the bank")
        assertTrue(editor.project.musicInstrumentNames.isEmpty(), "Planning must not rename the sound")
        assertEquals(1, validations)

        controller.approve(planning.plan!!.id)
        assertEquals("Molten pulse", editor.project.musicInstrumentNames["03:02"])
        assertEquals(newAttack, editor.project.musicInstrumentBanks.getValue("03").instruments.getValue(2).adsr1 and 15)
        controller.undo()
        assertTrue(editor.project.musicInstrumentBanks.isEmpty())
        assertTrue(editor.project.musicInstrumentNames.isEmpty())
        controller.redo()
        assertEquals("Molten pulse", editor.project.musicInstrumentNames["03:02"])
    }

    @Test
    fun `instrument API stages sample gain ADSR noise and source relative tuning controls`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor()
        val ram = com.supermetroid.editor.ui.MusicBankResolver.sourceRam(parser, editor.project, 0x03)
        val entries = com.supermetroid.editor.rom.NspcRenderer.readInstrumentTable(ram)
        val samples = com.supermetroid.editor.ui.MusicSampleCatalog.read(ram).filterNot { it.isNoise }
        val sampleTarget = entries.first { entry ->
            entry.nativePitch > 0 && samples.any { it.srcn != entry.srcn }
        }
        val sampleSource = samples.first { it.srcn != sampleTarget.srcn }.srcn
        val noiseTarget = entries.first { it.index != sampleTarget.index }
        val noiseRate = if (noiseTarget.srcn == (0x80 or 11)) 10 else 11
        val tuned = com.supermetroid.editor.ui.NativeInstrumentSound.tuning(sampleTarget, sampleTarget.nativePitch, 125.0)
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(),
            parser = { parser },
            musicProjectValidator = { _, project ->
                val bank = project.musicInstrumentBanks.getValue("03").instruments
                val sampleEdit = bank.getValue(sampleTarget.index)
                assertEquals(sampleSource, sampleEdit.srcn)
                assertEquals(0, sampleEdit.adsr1 and 0x80)
                assertEquals(9, sampleEdit.adsr1 and 15)
                assertEquals(4, (sampleEdit.adsr1 ushr 4) and 7)
                assertEquals(6, sampleEdit.adsr2 ushr 5)
                assertEquals(17, sampleEdit.adsr2 and 31)
                assertEquals(0xC0 or 20, sampleEdit.gain)
                assertEquals(tuned.pitchAdj, sampleEdit.pitchAdj)
                assertEquals(0x80 or noiseRate, bank.getValue(noiseTarget.index).srcn)
            },
        )
        fun exact(entry: com.supermetroid.editor.rom.NspcRenderer.InstrumentEntry) = buildJsonObject {
            put("index", entry.index)
            put("expected_srcn", entry.srcn)
            put("expected_adsr1", entry.adsr1)
            put("expected_adsr2", entry.adsr2)
            put("expected_gain", entry.gain)
            put("expected_native_pitch", entry.nativePitch)
            put("expected_name", "")
        }
        val sampleEdit = JsonObject(exact(sampleTarget) + mapOf(
            "source_type" to JsonPrimitive("sample"),
            "sample_source" to JsonPrimitive(sampleSource),
            "envelope_mode" to JsonPrimitive("gain"),
            "attack_rate" to JsonPrimitive(9),
            "decay_rate" to JsonPrimitive(4),
            "sustain_level" to JsonPrimitive(6),
            "sustain_rate" to JsonPrimitive(17),
            "gain_mode" to JsonPrimitive("linear_rise"),
            "gain_value" to JsonPrimitive(20),
            "native_pitch" to JsonPrimitive(sampleTarget.nativePitch),
            "transpose_semitones" to JsonPrimitive(1),
            "fine_tune_cents" to JsonPrimitive(25),
        ))
        val noiseEdit = JsonObject(exact(noiseTarget) + mapOf(
            "source_type" to JsonPrimitive("noise"),
            "noise_rate" to JsonPrimitive(noiseRate),
        ))

        val planning = controller.plan("edit_music_instruments", buildJsonObject {
            put("track", "03:05")
            put("acknowledge_shared_bank", true)
            put("instrument_edits", JsonArray(listOf(sampleEdit, noiseEdit)))
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(2, planning.plan?.music?.instrumentChanges?.size)
        assertTrue(planning.plan?.warnings.orEmpty().any { it.contains("both tuning representations") })
        controller.approve(planning.plan!!.id)
        assertEquals(sampleSource, editor.project.musicInstrumentBanks.getValue("03").instruments.getValue(sampleTarget.index).srcn)
        assertEquals(0x80 or noiseRate, editor.project.musicInstrumentBanks.getValue("03").instruments.getValue(noiseTarget.index).srcn)
    }

    @Test
    fun `arrangement replacement rejects cross bank instrument ambiguity`() {
        val parser = TestRomHelper.requireRomParser()
        val controller = DesktopSmeditMutationController(editor(), FakeWorkspace(), parser = { parser })

        val result = controller.plan("replace_music_track", buildJsonObject {
            put("source_track", "03:05")
            put("target_track", "0C:05")
        })

        assertEquals("incompatible_sound_banks", result.errorCode())
    }

    @Test
    fun `planning resolves exclusions and counts without changing the project`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())

        val planning = controller.plan("set_room_music", musicArguments(excludeAreas = listOf("ceres")))

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals("approval_required", planning.result.output.getValue("status").jsonPrimitive.content)
        assertEquals(2, planning.plan?.affectedRoomCount)
        assertEquals(5, planning.plan?.affectedStateCount)
        assertEquals(listOf("ceres"), planning.plan?.excludedAreas)
        assertTrue(editor.project.rooms.isEmpty(), "Planning must not create room edits")
        assertFalse(editor.dirty)
    }

    @Test
    fun `bulk music protects distinct runtime state music unless explicitly overridden`() {
        val editor = editor()
        val protectedController = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(distinctMusicRoomIds = setOf(0x91F8)),
        )

        val protectedPlan = protectedController.plan("set_room_music", musicArguments()).plan!!

        assertEquals(2, protectedPlan.affectedRoomCount)
        assertEquals(listOf("0x91F8"), protectedPlan.protectedRoomIds)
        assertEquals(listOf("Landing Site (0x91F8)"), protectedPlan.protectedRoomPreview)
        protectedController.approve(protectedPlan.id)
        assertFalse(editor.project.rooms.containsKey("91F8"))
        assertTrue(editor.project.rooms.containsKey("9AD9"))

        val overrideEditor = editor()
        val overrideController = DesktopSmeditMutationController(
            overrideEditor,
            FakeWorkspace(distinctMusicRoomIds = setOf(0x91F8)),
        )
        val overridePlan = overrideController.plan(
            "set_room_music",
            musicArguments(overwriteSpecialStateMusic = true),
        ).plan!!

        assertEquals(3, overridePlan.affectedRoomCount)
        assertTrue(overridePlan.protectedRoomIds.isEmpty())
        assertTrue(overridePlan.warnings.single().contains("flatten distinct boss/event/state music"))
        overrideController.approve(overridePlan.id)
        assertEquals(0x18, overrideEditor.project.rooms["91F8"]?.stateDataChange?.musicData)
    }

    @Test
    fun `bulk music independently protects Tourian song dependent audio`() {
        val protectedEditor = editor()
        val protectedController = DesktopSmeditMutationController(
            protectedEditor,
            FakeWorkspace(includeTourianRoom = true),
        )

        val protectedPlan = protectedController.plan(
            "set_room_music",
            musicArguments(overwriteSpecialStateMusic = true),
        ).plan!!

        assertEquals(3, protectedPlan.affectedRoomCount)
        assertEquals(listOf("0xDCB1"), protectedPlan.protectedRoomIds)
        assertEquals(listOf("Baby Metroid Room (0xDCB1)"), protectedPlan.protectedRoomPreview)
        protectedController.approve(protectedPlan.id)
        assertFalse(protectedEditor.project.rooms.containsKey("DCB1"))

        val overrideEditor = editor()
        val overrideController = DesktopSmeditMutationController(
            overrideEditor,
            FakeWorkspace(includeTourianRoom = true),
        )
        val overridePlan = overrideController.plan(
            "set_room_music",
            musicArguments(overwriteAudioSensitiveMusic = true),
        ).plan!!

        assertEquals(4, overridePlan.affectedRoomCount)
        assertTrue(overridePlan.protectedRoomIds.isEmpty())
        assertTrue(overridePlan.warnings.single().contains("deadlock door transitions"))
        overrideController.approve(overridePlan.id)
        assertEquals(0x18, overrideEditor.project.rooms["DCB1"]?.stateDataChange?.musicData)
    }

    @Test
    fun `exact room state fields stage apply undo and redo without changing sibling states`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val before = kotlinx.serialization.json.Json.encodeToString(
            com.supermetroid.editor.data.SmEditProject.serializer(),
            editor.project,
        )

        val planning = controller.plan(
            "set_room_state_fields",
            stateFieldArguments(
                stateId = "state-1",
                fields = mapOf("tileset" to 5, "music_data" to 0x24, "music_track" to 3, "bg_scrolling" to 0x0101),
            ),
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.ROOM_STATE_FIELDS, planning.plan?.kind)
        assertEquals(4, planning.plan?.roomStateFields?.changes?.size)
        assertEquals(before, kotlinx.serialization.json.Json.encodeToString(com.supermetroid.editor.data.SmEditProject.serializer(), editor.project))

        controller.approve(planning.plan!!.id)
        val room = editor.project.rooms.getValue("91F8")
        assertEquals(StateDataChange(tileset = 5, musicData = 0x24, musicTrack = 3, bgScrolling = 0x0101), room.states[0].stateDataChange)
        assertNull(room.states[1].stateDataChange)
        assertNull(room.stateDataChange)

        controller.undo()
        assertEquals(before, kotlinx.serialization.json.Json.encodeToString(com.supermetroid.editor.data.SmEditProject.serializer(), editor.project))
        controller.redo()
        assertEquals(0x24, editor.project.rooms.getValue("91F8").states[0].stateDataChange?.musicData)
        assertNull(editor.project.rooms.getValue("91F8").states[1].stateDataChange)
    }

    @Test
    fun `state condition replacement uses full CAS and round trips through approval undo redo`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val planning = controller.plan("set_room_state_condition", stateConditionArguments(expectedArgument = 1, argument = 7))

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.STATE_GRAPH, planning.plan?.kind)
        assertEquals(1, planning.plan?.stateGraph?.beforeCondition?.argument)
        assertEquals(7, planning.plan?.stateGraph?.afterCondition?.argument)
        assertTrue(editor.project.rooms.isEmpty(), "Planning must not mutate the state manifest")

        controller.approve(planning.plan!!.id)
        val applied = editor.project.rooms.getValue("91F8")
        assertEquals(7, applied.states.single { it.id == "state-1" }.condition.argument)
        assertEquals(ProjectRoomStateConditionKind.DEFAULT, applied.states.single { it.id == "state-2" }.condition.kind)
        controller.undo()
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals(7, editor.project.rooms.getValue("91F8").states.first().condition.argument)

        val stale = DesktopSmeditMutationController(editor(), FakeWorkspace(), parser = { parser })
            .plan("set_room_state_condition", stateConditionArguments(expectedArgument = 2, argument = 7))
        assertEquals("stale_state_condition", stale.errorCode())
    }

    @Test
    fun `state reordering requires the full current order and keeps default last`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val room = editor.project.getOrCreateRoom(0x91F8)
        room.ensureStateManifest(parser)
        val first = room.states.first()
        room.states.add(
            1,
            RoomStateEdits(
                id = "state-extra",
                templateSourceStateIndex = first.sourceStateIndex,
                condition = projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 2),
                resources = first.resources.copy(),
            ),
        )
        val graph = testRoomStateGraph(
            listOf(
                "state-1" to SmeditRoomStateCondition("EVENT_SET", 1),
                "state-extra" to SmeditRoomStateCondition("EVENT_SET", 2),
                "state-2" to SmeditRoomStateCondition("DEFAULT"),
            ),
        )
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(roomStateGraphsByRoom = mapOf(0x91F8 to graph)),
            parser = { parser },
        )
        val planning = controller.plan(
            "reorder_room_states",
            stateOrderArguments(
                expected = listOf("state-1", "state-extra", "state-2"),
                replacement = listOf("state-extra", "state-1", "state-2"),
            ),
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(listOf("state-1", "state-extra", "state-2"), room.states.map { it.id })
        controller.approve(planning.plan!!.id)
        assertEquals(listOf("state-extra", "state-1", "state-2"), editor.project.rooms.getValue("91F8").states.map { it.id })
        assertTrue(editor.project.rooms.getValue("91F8").stateGraphChanged)
        controller.undo()
        assertEquals(listOf("state-1", "state-extra", "state-2"), editor.project.rooms.getValue("91F8").states.map { it.id })
        controller.redo()
        assertEquals(listOf("state-extra", "state-1", "state-2"), editor.project.rooms.getValue("91F8").states.map { it.id })

        val stale = DesktopSmeditMutationController(
            editor(), FakeWorkspace(roomStateGraphsByRoom = mapOf(0x91F8 to graph)), parser = { parser },
        ).plan(
            "reorder_room_states",
            stateOrderArguments(
                expected = listOf("state-extra", "state-1", "state-2"),
                replacement = listOf("state-1", "state-extra", "state-2"),
            ),
        )
        assertEquals("stale_state_order", stale.errorCode())

        val defaultFirst = DesktopSmeditMutationController(
            editor(), FakeWorkspace(roomStateGraphsByRoom = mapOf(0x91F8 to graph)), parser = { parser },
        ).plan(
            "reorder_room_states",
            stateOrderArguments(
                expected = listOf("state-1", "state-extra", "state-2"),
                replacement = listOf("state-2", "state-extra", "state-1"),
            ),
        )
        assertEquals("invalid_state_order", defaultFirst.errorCode())
    }

    @Test
    fun `state addition clones complete template content and round trips approval undo redo`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val room = editor.project.getOrCreateRoom(0x91F8).also { it.ensureStateManifest(parser) }
        val template = room.states.first()
        template.stateDataChange = StateDataChange(tileset = 5, musicData = 0x24, musicTrack = 3, bgScrolling = 0x0101)
        template.plmChanges += PlmChange("add", 0xB6DF, 4, 6, 0x1234)
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })

        val planning = controller.plan(
            "add_room_state",
            stateLifecycleAddArguments("template_state_id", "expected_template_condition", 7),
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals("add", planning.plan?.stateGraph?.operation)
        assertEquals("state-1", planning.plan?.stateGraph?.templateStateId)
        assertEquals(listOf("state-1", "state-2"), room.states.map { it.id }, "Planning must not mutate membership")
        val newId = planning.plan!!.stateGraph!!.stateId!!

        controller.approve(planning.plan!!.id)
        val applied = editor.project.rooms.getValue("91F8")
        assertEquals(listOf("state-1", newId, "state-2"), applied.states.map { it.id })
        val clone = applied.states.single { it.id == newId }
        assertEquals(7, clone.condition.argument)
        assertEquals(template.resources, clone.resources)
        assertEquals(template.stateDataChange, clone.stateDataChange)
        assertEquals(template.plmChanges, clone.plmChanges)
        assertTrue(applied.stateGraphChanged)

        controller.undo()
        assertEquals(listOf("state-1", "state-2"), editor.project.rooms.getValue("91F8").states.map { it.id })
        controller.redo()
        assertEquals(listOf("state-1", newId, "state-2"), editor.project.rooms.getValue("91F8").states.map { it.id })
    }

    @Test
    fun `state lifecycle approval rejects a newer room edit without partial mutation`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val room = editor.project.getOrCreateRoom(0x91F8).also { it.ensureStateManifest(parser) }
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val planning = controller.plan(
            "add_room_state",
            stateLifecycleAddArguments("template_state_id", "expected_template_condition", 7),
        )
        assertFalse(planning.result.isError)
        room.states.first().stateDataChange = StateDataChange(tileset = 6)

        assertFailsWith<IllegalStateException> { controller.approve(planning.plan!!.id) }
        assertEquals(listOf("state-1", "state-2"), room.states.map { it.id })
        assertEquals(6, room.states.first().stateDataChange?.tileset)
    }

    @Test
    fun `state duplicate and delete use full graph CAS and preserve shared survivors`() {
        val parser = RomParser(objectSourceTestRom())
        val duplicateEditor = editor()
        val duplicateController = DesktopSmeditMutationController(duplicateEditor, FakeWorkspace(), parser = { parser })
        val duplicate = duplicateController.plan(
            "duplicate_room_state",
            stateLifecycleAddArguments("source_state_id", "expected_source_condition", 7),
        )
        assertFalse(duplicate.result.isError, duplicate.result.output.toString())
        assertEquals("duplicate", duplicate.plan?.stateGraph?.operation)

        val editor = editor()
        val room = editor.project.getOrCreateRoom(0x91F8).also { it.ensureStateManifest(parser) }
        val source = room.states.first()
        room.states.add(
            1,
            RoomStateEdits(
                id = "state-extra",
                templateSourceStateIndex = source.sourceStateIndex,
                condition = projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 7),
                resources = source.resources.copy(level = "unique-extra-level"),
                plmChanges = mutableListOf(PlmChange("add", 0xB6DF, 2, 3, 0)),
            ),
        )
        val graph = testRoomStateGraph(
            listOf(
                "state-1" to SmeditRoomStateCondition("EVENT_SET", 1),
                "state-extra" to SmeditRoomStateCondition("EVENT_SET", 7),
                "state-2" to SmeditRoomStateCondition("DEFAULT"),
            ),
        )
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(roomStateGraphsByRoom = mapOf(0x91F8 to graph)),
            parser = { parser },
        )
        val deletion = controller.plan("delete_room_state", stateLifecycleDeleteArguments("state-extra", 7))

        assertFalse(deletion.result.isError, deletion.result.output.toString())
        assertTrue(deletion.plan?.stateGraph?.resourceBehavior.orEmpty().any { it.contains("Preserves shared") })
        assertEquals(3, room.states.size, "Planning must not delete the state")
        controller.approve(deletion.plan!!.id)
        assertEquals(listOf("state-1", "state-2"), editor.project.rooms.getValue("91F8").states.map { it.id })
        assertEquals(source.resources, editor.project.rooms.getValue("91F8").states.first().resources)
        controller.undo()
        assertEquals(listOf("state-1", "state-extra", "state-2"), editor.project.rooms.getValue("91F8").states.map { it.id })
        controller.redo()
        assertEquals(listOf("state-1", "state-2"), editor.project.rooms.getValue("91F8").states.map { it.id })

        val stale = DesktopSmeditMutationController(
            editor(), FakeWorkspace(roomStateGraphsByRoom = mapOf(0x91F8 to graph)), parser = { parser },
        ).plan("delete_room_state", stateLifecycleDeleteArguments("state-extra", 6))
        assertEquals("stale_state_condition", stale.errorCode())
        val defaultDelete = DesktopSmeditMutationController(editor(), FakeWorkspace(), parser = { parser }).plan(
            "delete_room_state",
            stateLifecycleDeleteArguments("state-2", expectedArgument = null, expectedKind = "DEFAULT", order = listOf("state-1", "state-2")),
        )
        assertEquals("default_state_immutable", defaultDelete.errorCode())
    }

    @Test
    fun `blank room creation is detached approval backed and round trips workspace undo redo`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = editor().also {
            it.installDetachedAiPlanningProject(SmEditProject(romPath = "test.sfc"))
        }
        val area = 1
        val (mapX, mapY) = availableRoomPosition(source, editor, area, 2, 1)
        var currentParser = source
        val workspace = FakeWorkspace(mutationRevisionValue = "source-v1")
        val controller = DesktopSmeditMutationController(
            editor,
            workspace,
            workspaceRebuilt = { currentParser = it },
            parser = { currentParser },
        )

        val planning = controller.plan("create_room", buildJsonObject {
            put("name", "AI Test Chamber")
            put("area", area)
            put("map_x", mapX)
            put("map_y", mapY)
            put("width", 2)
            put("height", 1)
            put("tileset", 5)
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.ROOM_CREATION, planning.plan?.kind)
        assertTrue(editor.project.newRooms.isEmpty(), "Planning must not create or materialize a room")
        val stableId = planning.plan!!.roomCreation!!.projectRoomId

        controller.approve(planning.plan!!.id)
        val created = editor.project.newRooms.single()
        assertEquals(stableId, created.id)
        assertTrue(created.previewRoomId != 0)
        assertEquals(2, currentParser.readRoomHeader(created.previewRoomId)?.width)
        assertEquals(5, created.initialState.tileset)

        workspace.mutationRevisionValue = "source-v2"
        assertFailsWith<IllegalArgumentException> { controller.undo() }
        assertEquals(stableId, editor.project.newRooms.single().id)
        workspace.mutationRevisionValue = "source-v1"
        controller.undo()
        assertTrue(editor.project.newRooms.isEmpty())

        workspace.mutationRevisionValue = "source-v2"
        assertFailsWith<IllegalArgumentException> { controller.redo() }
        assertTrue(editor.project.newRooms.isEmpty())
        workspace.mutationRevisionValue = "source-v1"
        controller.redo()
        assertEquals(stableId, editor.project.newRooms.single().id)
        assertTrue(editor.project.newRooms.single().previewRoomId != 0)
    }

    @Test
    fun `room clone targets the inspected state and preserves explicit resource exclusions`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val sourceRoomId = 0x91F8
        val sourceHeader = assertNotNull(source.readRoomHeader(sourceRoomId))
        val editor = editor().also {
            it.installDetachedAiPlanningProject(SmEditProject(romPath = "test.sfc"))
        }
        val sourceEdits = editor.project.getOrCreateRoom(sourceRoomId).also { it.ensureStateManifest(source) }
        sourceEdits.states.first().stateDataChange = StateDataChange(musicData = 0x24, musicTrack = 3)
        val cameraPreset = com.supermetroid.editor.data.RoomCameraPreset("camera", "Upper", sourceHeader.width, sourceHeader.height,
            List(sourceHeader.width * sourceHeader.height) { 2 })
        sourceEdits.cameraPresets += cameraPreset
        sourceEdits.cameraTriggers += com.supermetroid.editor.data.RoomCameraTrigger("selected", "state-1", cameraPreset.id, 2, 3, 2, 1)
        sourceEdits.cameraTriggers += com.supermetroid.editor.data.RoomCameraTrigger("other", "state-2", cameraPreset.id, 5, 3)
        val nativeState = source.parseRoomStatesWithData(sourceRoomId).first()
        val runtimeState = SmeditRoomRuntimeState(
            id = "state-1",
            index = 0,
            details = SmeditRoomStateDetails(
                id = "state-1",
                index = 0,
                sourceIndex = 0,
                condition = "Event 1 set",
                conditionKind = "EVENT_SET",
                defaultState = false,
                readable = true,
                projectEdited = true,
                projectFxEdited = false,
                fxSourceManaged = false,
                tileset = nativeState.tileset,
                musicData = 0x24,
                musicTrack = 3,
                bgScrolling = nativeState.bgScrolling,
                xraySpecialCasingPointer = nativeState.xraySpecialCasingPtr,
                mainAsmPointer = nativeState.mainAsmPtr,
                backgroundPointer = nativeState.bgDataPtr,
                setupAsmPointer = nativeState.setupAsmPtr,
            ),
            killCount = 0,
            initialScrollCells = source.parseScrollData(nativeState.scrollPtr, sourceHeader.width, sourceHeader.height)
                .mapIndexed { index, value ->
                    SmeditRoomScrollCell(index % sourceHeader.width, index / sourceHeader.width, value, "")
                },
        )
        val runtime = SmeditRoomRuntimeDetails(
            roomId = "0x91F8",
            roomName = "Landing Site",
            area = "Crateria",
            widthScreens = sourceHeader.width,
            heightScreens = sourceHeader.height,
            stateCount = 2,
            sources = SmeditRoomRuntimeSources(false, false, false, false, false, false, false),
            states = listOf(runtimeState),
            doors = emptyList(),
            totalProblemCount = 0,
            problemsTruncated = false,
            problems = emptyList(),
        )
        val destination = (0..6).firstNotNullOf { area ->
            runCatching { area to availableRoomPosition(source, editor, area, sourceHeader.width, sourceHeader.height) }
                .getOrNull()
        }
        var currentParser = source
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(roomRuntimesByRoom = mapOf(sourceRoomId to runtime)),
            workspaceRebuilt = { currentParser = it },
            parser = { currentParser },
        )

        val planning = controller.plan("clone_room", buildJsonObject {
            put("source_room_id", "91F8")
            put("source_state_id", "state-1")
            put("expected_state_ids", JsonArray(listOf("state-1", "state-2").map(::JsonPrimitive)))
            put("expected_source_condition", buildJsonObject {
                put("kind", "EVENT_SET")
                put("argument", 1)
            })
            put("name", "Landing Site State One")
            put("area", destination.first)
            put("map_x", destination.second.first)
            put("map_y", destination.second.second)
            put("copy_doors", true)
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        val preview = assertNotNull(planning.plan?.roomCreation)
        val wrongSource = controller.reviseRoom(planning.plan!!.id, "clone_room", buildJsonObject {
            put("source_room_id", "91F8")
            put("source_state_id", "state-2")
        })
        assertEquals("revision_target", wrongSource.planning.errorCode())
        assertEquals("state-1", preview.sourceStateId)
        assertTrue(preview.resourceBehavior.any { it.contains("single default state") })
        assertTrue(preview.resourceBehavior.any { it.contains("Does not copy save stations") })
        val draft = controller.roomDraft(planning.plan!!.id, "state-1")
        assertNull(draft.before)
        assertEquals(nativeState.tileset, draft.after.room.tileset)
        assertTrue(editor.project.newRooms.isEmpty())
        val revision = controller.reviseRoom(planning.plan!!.id, SmeditToolRegistry.EDIT_DRAFT_REGIONS, regionArgs(
            """{"op":"fill","layers":"l1","x":0,"y":0,"width":1,"height":1,"block_word":32790,"bts":4}"""
        ), draft.after.select(planning.plan!!.id, DraftRectangle(0, 0, 1, 1)))
        revision.publish()
        val updated = revision.planning.plan!!
        assertEquals(preview, updated.roomCreation)
        val finalDraft = controller.roomDraft(updated.id, "state-1")
        assertEquals(32790, levelWord(finalDraft.after.data, 0, 0))
        controller.approve(updated.id)
        val clone = editor.project.newRooms.single()
        assertContentEquals(java.util.Base64.getDecoder().decode(clone.initialState.levelDataBase64), finalDraft.after.data)
        assertEquals(0x24, clone.initialState.musicData)
        assertEquals(3, clone.initialState.musicTrack)
        assertEquals(preview.copiedDoorCount, clone.doors.size)
        assertEquals(listOf(0xB703, 0xB63B), clone.initialState.plms.map { it.id })
        assertEquals(cameraPreset.values, clone.initialState.scrollCommands.getValue(0).map { it.scrollValue })
        if (clone.doors.isNotEmpty()) {
            assertNotEquals(source.parseDoorList(sourceHeader.doorOut).first().doorDefPtr, clone.previewDoorDefPtrs.first())
        }
    }

    @Test
    fun `room creation approval rejects a newer project revision without partial creation`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = editor().also {
            it.installDetachedAiPlanningProject(SmEditProject(romPath = "test.sfc"))
        }
        val area = 1
        val (mapX, mapY) = availableRoomPosition(source, editor, area, 1, 1)
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { source })
        val planning = controller.plan("create_room", buildJsonObject {
            put("name", "Stale Chamber")
            put("area", area)
            put("map_x", mapX)
            put("map_y", mapY)
            put("width", 1)
            put("height", 1)
            put("tileset", 0)
        })
        assertFalse(planning.result.isError, planning.result.output.toString())
        editor.project.buildName = "newer edit"

        assertFailsWith<IllegalStateException> { controller.approve(planning.plan!!.id) }
        assertTrue(editor.project.newRooms.isEmpty())
        assertEquals("newer edit", editor.project.buildName)
    }

    @Test
    fun `executable ASM predicates reject typed condition and order mutations`() {
        val parser = RomParser(objectSourceTestRom())
        val graph = testRoomStateGraph(
            listOf(
                "state-1" to null,
                "state-2" to SmeditRoomStateCondition("DEFAULT"),
            ),
            selectorSourceManaged = true,
        )
        val workspace = FakeWorkspace(roomStateGraphsByRoom = mapOf(0x91F8 to graph))
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, workspace, parser = { parser })

        assertEquals(
            "asm_predicate_immutable",
            controller.plan("set_room_state_condition", stateConditionArguments(1, 7)).errorCode(),
        )
        assertEquals(
            "asm_predicate_immutable",
            controller.plan(
                "reorder_room_states",
                stateOrderArguments(listOf("state-1", "state-2"), listOf("state-1", "state-2")),
            ).errorCode(),
        )
        assertEquals(
            "asm_predicate_immutable",
            controller.plan(
                "add_room_state",
                stateLifecycleAddArguments("template_state_id", "expected_template_condition", 7),
            ).errorCode(),
        )
        assertEquals(
            "asm_predicate_immutable",
            controller.plan(
                "delete_room_state",
                stateLifecycleDeleteArguments("state-1", 1, order = listOf("state-1", "state-2")),
            ).errorCode(),
        )
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test
    fun `exact room state fields validate scope no-ops and Tourian music independently`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(roomAreaOverrides = mapOf(0x91F8 to "Tourian")),
            parser = { parser },
        )

        assertEquals(
            "no_changes",
            controller.plan("set_room_state_fields", stateFieldArguments(fields = mapOf("tileset" to 0))).errorCode(),
        )
        assertEquals(
            "invalid_arguments",
            controller.plan("set_room_state_fields", stateFieldArguments(fields = mapOf("tileset" to 29))).errorCode(),
        )
        assertEquals(
            "state_not_found",
            controller.plan("set_room_state_fields", stateFieldArguments(stateId = "missing", fields = mapOf("tileset" to 1))).errorCode(),
        )
        assertEquals(
            "protected_music",
            controller.plan(
                "set_room_state_fields",
                stateFieldArguments(fields = mapOf("music_data" to 0x18)),
            ).errorCode(),
        )
        val allowed = controller.plan(
            "set_room_state_fields",
            stateFieldArguments(
                fields = mapOf("music_data" to 0x18),
                overwriteAudioSensitiveMusic = true,
            ),
        )
        assertFalse(allowed.result.isError, allowed.result.output.toString())
        assertTrue(allowed.plan!!.warnings.single { it.contains("Tourian music") }.contains("deadlock"))
    }

    @Test
    fun `removed songs cannot be assigned by direct AI fields or stale approvals`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())
        val pending = controller.plan("set_room_music", musicArguments(roomIds = listOf("91F8"))).plan!!
        editor.project.archivedMusicTracks += com.supermetroid.editor.data.ArchivedMusicTrack(0x18, 5)
        assertFailsWith<IllegalStateException> { controller.approve(pending.id) }
        controller.reject(pending.id)
        assertEquals("music_track_removed", controller.plan("set_room_music", musicArguments()).errorCode())
        assertEquals("music_track_removed", controller.plan("set_room_state_fields",
            stateFieldArguments(fields = mapOf("music_data" to 0x18, "music_track" to 5))).errorCode())
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test
    fun `music bytes and ASM source mode fail closed`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())

        assertEquals("invalid_arguments", controller.plan("set_room_music", musicArguments(data = -1)).errorCode())
        assertEquals("invalid_arguments", controller.plan("set_room_music", musicArguments(track = 256)).errorCode())

        editor.project.asmWorkspace.enabled = true
        editor.project.asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        val sourceMode = controller.plan("set_room_music", musicArguments())
        assertEquals("asm_source_unsupported", sourceMode.errorCode())
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test
    fun `approval applies all target states and undo redo restore only music fields`() {
        val editor = editor()
        val existing = editor.project.getOrCreateRoom(0x91F8)
        existing.stateDataChange = StateDataChange(tileset = 3, musicData = 6, musicTrack = 5, bgScrolling = 0x1234)
        existing.states += state("state-1", StateDataChange(tileset = 7, musicData = 8, musicTrack = 9))
        existing.states += state("state-2", StateDataChange(bgScrolling = 0x0102, musicData = 10, musicTrack = 11))
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())
        val planning = controller.plan(
            "set_room_music",
            musicArguments(roomIds = listOf("91F8", "9AD9")),
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        controller.approve(planning.plan!!.id)

        assertEquals(StateDataChange(tileset = 3, musicData = 0x18, musicTrack = 5, bgScrolling = 0x1234), existing.stateDataChange)
        assertEquals(StateDataChange(tileset = 7), existing.states[0].stateDataChange)
        assertEquals(StateDataChange(bgScrolling = 0x0102), existing.states[1].stateDataChange)
        assertEquals(StateDataChange(musicData = 0x18, musicTrack = 5), editor.project.rooms["9AD9"]?.stateDataChange)
        assertTrue(editor.dirty)
        assertTrue(controller.canUndo)

        controller.undo()

        assertEquals(StateDataChange(tileset = 3, musicData = 6, musicTrack = 5, bgScrolling = 0x1234), existing.stateDataChange)
        assertEquals(StateDataChange(tileset = 7, musicData = 8, musicTrack = 9), existing.states[0].stateDataChange)
        assertEquals(StateDataChange(bgScrolling = 0x0102, musicData = 10, musicTrack = 11), existing.states[1].stateDataChange)
        assertFalse(editor.project.rooms.containsKey("9AD9"), "Undo removes an otherwise-empty entry created by the AI action")
        assertTrue(controller.canRedo)

        controller.redo()
        assertEquals(StateDataChange(musicData = 0x18, musicTrack = 5), editor.project.rooms["9AD9"]?.stateDataChange)
        assertNull(existing.states[0].stateDataChange?.musicData)
        assertNull(existing.states[0].stateDataChange?.musicTrack)
    }

    @Test
    fun `stale approval and undo are blocked before any partial mutation`() {
        val editor = editor()
        val first = editor.project.getOrCreateRoom(0x91F8)
        first.stateDataChange = StateDataChange(musicData = 1, musicTrack = 2)
        val second = editor.project.getOrCreateRoom(0x9AD9)
        second.stateDataChange = StateDataChange(musicData = 3, musicTrack = 4)
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())
        val stalePlan = controller.plan(
            "set_room_music",
            musicArguments(roomIds = listOf("91F8", "9AD9")),
        ).plan!!
        second.stateDataChange = StateDataChange(musicData = 0x55, musicTrack = 4)

        assertFailsWith<IllegalStateException> { controller.approve(stalePlan.id) }
        assertEquals(StateDataChange(musicData = 1, musicTrack = 2), first.stateDataChange)
        assertEquals(StateDataChange(musicData = 0x55, musicTrack = 4), second.stateDataChange)
        controller.reject(stalePlan.id)

        val applied = controller.plan("set_room_music", musicArguments(roomIds = listOf("91F8"))).plan!!
        controller.approve(applied.id)
        first.stateDataChange = StateDataChange(musicData = 0x44, musicTrack = 5)
        assertFailsWith<IllegalStateException> { controller.undo() }
        assertEquals(StateDataChange(musicData = 0x44, musicTrack = 5), first.stateDataChange)
    }

    @Test
    fun `environmental patch configuration plans applies and round trips through undo redo`() {
        val editor = editor()
        val patch = environmentalPatch()
        editor.project.patches += patch
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())

        val planning = controller.plan(
            "configure_patch",
            patchArguments(
                patch = "environmental_damage",
                enabled = true,
                values = mapOf(
                    EnvironmentalDamagePatch.HEAT_KEY to 1,
                    EnvironmentalDamagePatch.LAVA_KEY to 5,
                    EnvironmentalDamagePatch.ACID_KEY to 10,
                    EnvironmentalDamagePatch.TOURIAN_NO_HEAT_BABY_TO_MB_KEY to 0,
                ),
            ),
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.PATCH, planning.plan?.kind)
        assertEquals(4, planning.plan?.patch?.valueChanges?.size)
        assertFalse(patch.enabled, "Planning must not enable the patch")
        assertNull(patch.configData, "Planning must not configure the patch")

        controller.approve(planning.plan!!.id)
        assertTrue(patch.enabled)
        assertEquals(
            mapOf(
                EnvironmentalDamagePatch.HEAT_KEY to 1,
                EnvironmentalDamagePatch.LAVA_KEY to 5,
                EnvironmentalDamagePatch.ACID_KEY to 10,
                EnvironmentalDamagePatch.TOURIAN_NO_HEAT_BABY_TO_MB_KEY to 0,
            ),
            patch.configData?.toMap(),
        )

        controller.undo()
        assertFalse(patch.enabled)
        assertNull(patch.configData)

        controller.redo()
        assertTrue(patch.enabled)
        assertEquals(5, patch.configData?.get(EnvironmentalDamagePatch.LAVA_KEY))
        patch.configData!![EnvironmentalDamagePatch.LAVA_KEY] = 6
        assertFailsWith<IllegalStateException> { controller.undo() }
        assertEquals(6, patch.configData?.get(EnvironmentalDamagePatch.LAVA_KEY))
    }

    @Test
    fun `enabling an exclusive patch previews applies and undoes the peer disable`() {
        val editor = editor()
        val target = SmPatch("variant-a", "Variant A", enabled = false, exclusiveGroup = "mode")
        val peer = SmPatch("variant-b", "Variant B", enabled = true, exclusiveGroup = "mode")
        editor.project.patches += listOf(target, peer)
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())

        val planning = controller.plan(
            "configure_patch",
            patchArguments(target.id, enabled = true),
        )

        assertEquals(listOf("Variant B"), planning.plan?.patch?.automaticallyDisabledPatches)
        controller.approve(planning.plan!!.id)
        assertTrue(target.enabled)
        assertFalse(peer.enabled)

        controller.undo()
        assertFalse(target.enabled)
        assertTrue(peer.enabled)
    }

    @Test
    fun `patch configuration rejects unknown out of range and stale values without partial mutation`() {
        val editor = editor()
        val patch = environmentalPatch()
        editor.project.patches += patch
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())

        assertEquals(
            "unknown_config_field",
            controller.plan("configure_patch", patchArguments(patch.id, values = mapOf("lava" to 5))).errorCode(),
        )
        assertEquals(
            "config_out_of_range",
            controller.plan(
                "configure_patch",
                patchArguments(patch.id, values = mapOf(EnvironmentalDamagePatch.LAVA_KEY to 10_000)),
            ).errorCode(),
        )
        val plan = controller.plan(
            "configure_patch",
            patchArguments(patch.id, enabled = true, values = mapOf(EnvironmentalDamagePatch.LAVA_KEY to 5)),
        ).plan!!
        patch.configData = mutableMapOf(EnvironmentalDamagePatch.HEAT_KEY to 77)

        assertFailsWith<IllegalStateException> { controller.approve(plan.id) }
        assertFalse(patch.enabled)
        assertEquals(mapOf(EnvironmentalDamagePatch.HEAT_KEY to 77), patch.configData?.toMap())
    }

    @Test
    fun `patch writes fail closed in ASM source mode`() {
        val editor = editor()
        editor.project.patches += environmentalPatch()
        editor.project.asmWorkspace.enabled = true
        editor.project.asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())

        val planning = controller.plan(
            "configure_patch",
            patchArguments("environmental_damage", enabled = true),
        )

        assertEquals("asm_source_unsupported", planning.errorCode())
        assertFalse(editor.project.patches.single().enabled)
    }

    @Test
    fun `room FX plans preserve door variants and round trip all selected states`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val room = editor.project.getOrCreateRoom(0x91F8).also { it.ensureStateManifest(parser) }
        room.states.first().doorFxChanges["8000"] = FxChange(fxType = 4, liquidSurfaceStart = 0x120)
        val before = kotlinx.serialization.json.Json.encodeToString(
            com.supermetroid.editor.data.SmEditProject.serializer(),
            editor.project,
        )
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })

        val defaultOnly = controller.plan(
            "set_room_fx",
            fxArguments(includeConditionalStates = false),
        )
        assertFalse(defaultOnly.result.isError, defaultOnly.result.output.toString())
        assertEquals(1, defaultOnly.plan?.affectedStateCount)
        assertEquals(SmeditMutationPlanKind.ROOM_FX, defaultOnly.plan?.kind)
        assertEquals(before, kotlinx.serialization.json.Json.encodeToString(com.supermetroid.editor.data.SmEditProject.serializer(), editor.project))
        controller.reject(defaultOnly.plan!!.id)

        val exactState = controller.plan(
            "set_room_fx",
            fxArguments(includeConditionalStates = true, stateTargets = listOf("0x91F8:state-1")),
        )
        assertFalse(exactState.result.isError, exactState.result.output.toString())
        assertEquals(1, exactState.plan?.affectedStateCount)
        controller.reject(exactState.plan!!.id)

        val planning = controller.plan(
            "set_room_fx",
            fxArguments(includeConditionalStates = true),
        )
        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(2, planning.plan?.affectedStateCount)
        assertEquals(before, kotlinx.serialization.json.Json.encodeToString(com.supermetroid.editor.data.SmEditProject.serializer(), editor.project))

        controller.approve(planning.plan!!.id)
        val applied = editor.project.rooms.getValue("91F8")
        assertTrue(applied.states.all { it.fxChange?.fxType == 2 })
        assertTrue(applied.states.all { it.fxChange?.fxBitC == NativeLiquidOptions.BG_ANIMATE })
        assertEquals(FxChange(fxType = 4, liquidSurfaceStart = 0x120), applied.states.first().doorFxChanges["8000"])

        controller.undo()
        assertEquals(before, kotlinx.serialization.json.Json.encodeToString(com.supermetroid.editor.data.SmEditProject.serializer(), editor.project))

        controller.redo()
        assertTrue(editor.project.rooms.getValue("91F8").states.all { it.fxChange?.fxType == 2 })
    }

    @Test
    fun `room FX blocks hidden liquid tides and stale approval atomically`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })

        val unsafe = controller.plan(
            "set_room_fx",
            fxArguments(liquidOptions = listOf("small_tide"), includeConditionalStates = true),
        )
        assertEquals("unsafe_hidden_liquid_tide", unsafe.errorCode())
        assertTrue(editor.project.rooms.isEmpty())

        val plan = controller.plan("set_room_fx", fxArguments(includeConditionalStates = true)).plan!!
        editor.project.getOrCreateRoom(0x91F8).fxChange = FxChange(fxBitA = 7)
        assertFailsWith<IllegalStateException> { controller.approve(plan.id) }
        assertEquals(FxChange(fxBitA = 7), editor.project.rooms.getValue("91F8").fxChange)
        assertTrue(editor.project.rooms.getValue("91F8").states.isEmpty())
    }

    @Test
    fun `semantic liquid options take precedence over generated raw byte defaults`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val arguments = JsonObject(
            fxArguments(includeConditionalStates = true) + mapOf(
                "fx_bit_c" to JsonPrimitive(0),
                "fx_bit_a" to JsonPrimitive(0),
                "palette_blend" to JsonPrimitive(0),
            ),
        )

        val planning = controller.plan("set_room_fx", arguments)

        assertFalse(planning.result.isError, planning.result.output.toString())
        controller.approve(planning.plan!!.id)
        assertTrue(
            editor.project.rooms.getValue("91F8").states.all {
                it.fxChange?.fxBitC == NativeLiquidOptions.BG_ANIMATE
            },
        )
        assertTrue(editor.project.rooms.getValue("91F8").states.all { it.fxChange?.fxBitA == null })
        assertTrue(editor.project.rooms.getValue("91F8").states.all { it.fxChange?.paletteBlend == null })
    }

    @Test
    fun `palette color plan applies and round trips through AI undo redo`() {
        val editor = editor()
        val workspace = FakeWorkspace()
        val controller = DesktopSmeditMutationController(editor, workspace)
        val planning = controller.plan(
            "set_palette_colors",
            buildJsonObject {
                put("palette", "sprite:boss_kraid_health_bg")
                put("changes", JsonArray(listOf(buildJsonObject {
                    put("index", 17)
                    put("color", "#FF8000")
                })))
            },
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.PALETTE, planning.plan?.kind)
        assertTrue(editor.project.customGfx.spritePalettes.isEmpty(), "Planning must not write palette data")

        controller.approve(planning.plan!!.id)
        val applied = com.supermetroid.editor.rom.SpritePalettes.bytesToColors(
            java.util.Base64.getDecoder().decode(
                editor.project.customGfx.spritePalettes.getValue("boss_kraid_health_bg"),
            ),
        )
        assertEquals("#FF8400", bgr555Hex(applied[17]))

        controller.undo()
        assertFalse(editor.project.customGfx.spritePalettes.containsKey("boss_kraid_health_bg"))
        controller.redo()
        assertTrue(editor.project.customGfx.spritePalettes.containsKey("boss_kraid_health_bg"))
    }

    @Test
    fun `related Kraid palettes apply atomically in one approval`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())
        val planning = controller.plan(
            "set_palette_colors",
            buildJsonObject {
                put("palette_edits", JsonArray(listOf(
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_bg")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 128)
                            put("color", "#FF0000")
                        })))
                    },
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_oam")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 128)
                            put("color", "#FF0000")
                        })))
                    },
                )))
            },
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(1, planning.plan?.palette?.additionalTargets?.size)
        assertTrue(editor.project.customGfx.spritePalettes.isEmpty())
        controller.approve(planning.plan!!.id)
        assertTrue(editor.project.customGfx.spritePalettes.keys.containsAll(
            listOf("boss_kraid_health_bg", "boss_kraid_health_oam"),
        ))
        controller.undo()
        assertTrue(editor.project.customGfx.spritePalettes.isEmpty())
        controller.redo()
        assertTrue(editor.project.customGfx.spritePalettes.keys.containsAll(
            listOf("boss_kraid_health_bg", "boss_kraid_health_oam"),
        ))
    }

    @Test
    fun `Phantoon base and runtime health palettes apply atomically and round trip`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())
        val planning = controller.plan(
            "set_palette_colors",
            buildJsonObject {
                put("palette_edits", JsonArray(listOf(
                    buildJsonObject {
                        put("palette", "sprite:boss_phantoon")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 1)
                            put("color", "#FF0000")
                        })))
                    },
                    buildJsonObject {
                        put("palette", "sprite:boss_phantoon_health")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 113)
                            put("color", "#FF0000")
                        })))
                    },
                )))
            },
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(1, planning.plan?.palette?.additionalTargets?.size)
        assertTrue(editor.project.customGfx.spritePalettes.isEmpty())
        controller.approve(planning.plan!!.id)
        assertTrue(editor.project.customGfx.spritePalettes.keys.containsAll(
            listOf("boss_phantoon", "boss_phantoon_health"),
        ))
        controller.undo()
        assertTrue(editor.project.customGfx.spritePalettes.isEmpty())
        controller.redo()
        assertTrue(editor.project.customGfx.spritePalettes.keys.containsAll(
            listOf("boss_phantoon", "boss_phantoon_health"),
        ))
    }

    @Test
    fun `non-empty atomic palette batch takes precedence over redundant single fields`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())
        val planning = controller.plan(
            "set_palette_colors",
            buildJsonObject {
                put("palette", "sprite:boss_kraid_health_bg")
                put("changes", JsonArray(listOf(buildJsonObject {
                    put("index", 17)
                    put("color", "#00FF00")
                })))
                put("palette_edits", JsonArray(listOf(
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_bg")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 128)
                            put("color", "#FF0000")
                        })))
                    },
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_oam")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 128)
                            put("color", "#FF0000")
                        })))
                    },
                )))
            },
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(1, planning.plan?.palette?.additionalTargets?.size)
        controller.approve(planning.plan!!.id)
        assertTrue(editor.project.customGfx.spritePalettes.keys.containsAll(
            listOf("boss_kraid_health_bg", "boss_kraid_health_oam"),
        ))
    }

    @Test
    fun `duplicate palette rows merge when their color indices do not conflict`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())
        val planning = controller.plan(
            "set_palette_colors",
            buildJsonObject {
                put("palette_edits", JsonArray(listOf(
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_bg")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 17)
                            put("color", "#FF0000")
                        })))
                    },
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_bg")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 128)
                            put("color", "#FF0000")
                        })))
                    },
                )))
            },
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals("sprite:boss_kraid_health_bg", planning.plan?.palette?.paletteId)
        assertEquals(2, planning.plan?.palette?.colorChanges?.size)
        assertTrue(planning.plan?.palette?.additionalTargets?.isEmpty() == true)
    }

    @Test
    fun `duplicate palette rows reject only a conflicting color assignment`() {
        val controller = DesktopSmeditMutationController(editor(), FakeWorkspace())
        val planning = controller.plan(
            "set_palette_colors",
            buildJsonObject {
                put("palette_edits", JsonArray(listOf(
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_bg")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 17)
                            put("color", "#FF0000")
                        })))
                    },
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_bg")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 17)
                            put("color", "#00FF00")
                        })))
                    },
                )))
            },
        )

        assertEquals("conflicting_palette_index", planning.errorCode())
    }

    @Test
    fun `atomic palette plan skips an already matching target and stages remaining changes`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())
        val planning = controller.plan(
            "set_palette_colors",
            buildJsonObject {
                put("palette_edits", JsonArray(listOf(
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_bg")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 128)
                            put("color", "#000000")
                        })))
                    },
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_oam")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 128)
                            put("color", "#FF0000")
                        })))
                    },
                )))
            },
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals("sprite:boss_kraid_health_oam", planning.plan?.palette?.paletteId)
        assertTrue(planning.plan!!.warnings.any { it.contains("already matches") })
        assertEquals(
            listOf("sprite:boss_kraid_health_bg"),
            (planning.result.output.getValue("already_matching_palette_ids") as JsonArray)
                .map { it.jsonPrimitive.content },
        )
        controller.approve(planning.plan!!.id)
        assertFalse(editor.project.customGfx.spritePalettes.containsKey("boss_kraid_health_bg"))
        assertTrue(editor.project.customGfx.spritePalettes.containsKey("boss_kraid_health_oam"))
    }

    @Test
    fun `related palette approval fails before any write when one target is stale`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace())
        val planning = controller.plan(
            "set_palette_colors",
            buildJsonObject {
                put("palette_edits", JsonArray(listOf(
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_bg")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 128)
                            put("color", "#FF0000")
                        })))
                    },
                    buildJsonObject {
                        put("palette", "sprite:boss_kraid_health_oam")
                        put("changes", JsonArray(listOf(buildJsonObject {
                            put("index", 128)
                            put("color", "#FF0000")
                        })))
                    },
                )))
            },
        )
        val external = java.util.Base64.getEncoder().encodeToString(ByteArray(144 * 2) { 1 })
        editor.project.customGfx.spritePalettes["boss_kraid_health_oam"] = external

        assertFailsWith<IllegalArgumentException> { controller.approve(planning.plan!!.id) }
        assertFalse(editor.project.customGfx.spritePalettes.containsKey("boss_kraid_health_bg"))
        assertEquals(external, editor.project.customGfx.spritePalettes["boss_kraid_health_oam"])
    }

    @Test
    fun `item placement plans all state change and is undoable`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val planning = controller.plan(
            "place_item",
            buildJsonObject {
                put("room_id", "0x91F8")
                put("plm_id", 0xEEDB)
                put("x", 4)
                put("y", 6)
                put("state_scope", "all_states")
            },
        )

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.ITEM, planning.plan?.kind)
        assertTrue(editor.project.rooms.isEmpty(), "Planning must not create a room edit")

        controller.approve(planning.plan!!.id)
        val placed = editor.project.rooms.getValue("91F8").plmChanges.single()
        assertEquals(PlmChange("add", 0xEEDB, 4, 6, 0x51), placed)
        controller.undo()
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals(placed, editor.project.rooms.getValue("91F8").plmChanges.single())
    }

    @Test
    fun `item placement fails closed when global collection parameters are unreadable`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(unreadableItemRoomIds = setOf(0x9AD9)),
            parser = { parser },
        )

        val planning = controller.plan("place_item", buildJsonObject {
            put("room_id", "0x91F8")
            put("plm_id", 0xEEDB)
            put("x", 4)
            put("y", 6)
            put("state_scope", "all_states")
        })

        assertEquals("item_catalog_incomplete", planning.errorCode())
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test
    fun `item update uses exact inspected identity and round trips all states`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val item = SmeditPlacedItem("Missile", 0xEEDB, "0xEEDB", 4, 6, 0x51, "0x0051")
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(placedItemsByRoom = mapOf(0x91F8 to listOf(item))),
            parser = { parser },
        )

        val planning = controller.plan("edit_room_item", buildJsonObject {
            put("operation", "update")
            put("room_id", "0x91F8")
            put("state_scope", "all_states")
            put("expected_plm_id", 0xEEDB)
            put("expected_x", 4)
            put("expected_y", 6)
            put("expected_item_parameter", 0x51)
            put("x", 8)
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertTrue(editor.project.rooms.isEmpty())
        controller.approve(planning.plan!!.id)
        assertEquals(
            listOf(
                PlmChange("remove", 0xEEDB, 4, 6, 0x51),
                PlmChange("add", 0xEEDB, 8, 6, 0x51),
            ),
            editor.project.rooms.getValue("91F8").plmChanges,
        )
        controller.undo()
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals(8, editor.project.rooms.getValue("91F8").plmChanges.last().x)
    }

    @Test
    fun `item removal rejects stale identity before staging`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val item = SmeditPlacedItem("Missile", 0xEEDB, "0xEEDB", 4, 6, 0x51, "0x0051")
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(placedItemsByRoom = mapOf(0x91F8 to listOf(item))),
            parser = { parser },
        )

        val stale = controller.plan("edit_room_item", buildJsonObject {
            put("operation", "remove")
            put("room_id", "0x91F8")
            put("state_scope", "single_state")
            put("state_id", "state-1")
            put("expected_plm_id", 0xEEDB)
            put("expected_x", 4)
            put("expected_y", 6)
            put("expected_item_parameter", 0x52)
        })

        assertEquals("stale_item", stale.errorCode())
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test
    fun `item removal accepts nulls and repeated identity fields while rejecting conflicting values`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val item = SmeditPlacedItem("Missile", 0xEEDB, "0xEEDB", 2, 3, 5, "0x0005")
        val controller = DesktopSmeditMutationController(
            editor, FakeWorkspace(placedItemsByRoom = mapOf(0x91F8 to listOf(item))), parser = { parser },
        )
        fun remove(x: JsonPrimitive) = controller.plan("edit_room_item", buildJsonObject {
            put("operation", "remove")
            put("room_id", "0x91F8")
            put("state_scope", "all_states")
            put("expected_plm_id", item.plmId)
            put("expected_x", item.x)
            put("expected_y", item.y)
            put("expected_item_parameter", item.parameter)
            put("plm_id", JsonNull)
            put("x", x)
            put("y", JsonNull)
            put("item_parameter", JsonNull)
        })

        assertEquals("invalid_arguments", remove(JsonPrimitive(item.x + 1)).errorCode())
        val planning = remove(JsonPrimitive(item.x))
        controller.approve(assertNotNull(planning.plan, planning.result.output.toString()).id)
        assertEquals(listOf(PlmChange("remove", item.plmId, item.x, item.y, item.parameter)), editor.project.rooms.getValue("91F8").plmChanges)
    }

    @Test
    fun `generic room object add is state local approval backed and undoable`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })

        val planning = controller.plan("add_room_object", buildJsonObject {
            put("room_id", "0x91F8")
            put("state_id", "state-1")
            put("plm_id", 0xB6DF)
            put("x", 4)
            put("y", 6)
            put("parameter", 0)
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.OBJECT, planning.plan?.kind)
        assertTrue(editor.project.rooms.isEmpty())
        controller.approve(planning.plan!!.id)
        val edited = editor.project.rooms.getValue("91F8")
        assertEquals(PlmChange("add", 0xB6DF, 4, 6, 0), edited.states.single { it.id == "state-1" }.plmChanges.single())
        assertTrue(edited.states.single { it.id == "state-2" }.plmChanges.isEmpty())
        controller.undo()
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals(0xB6DF, editor.project.rooms.getValue("91F8").states.first().plmChanges.single().plmId)
    }

    @Test
    fun `generic object edits retain switch options and reject converting a toggle to a reward`() {
        val options = SwitchOptions(0x47B, toggle = true, halfHeight = true)
        val control = SmeditRoomObject(0, 0x30DB, "0x30DB", "Pressure switch", "generic", 2, 3, 0x0604,
            "0x0604", true, "edit_room_object", switchOptions = options)
        val gate = SmeditRoomObject(1, 0xC82A, "0xC82A", "Gate", "gate", 4, 6, 0x8000, "0x8000", true, "edit_room_object")
        val rooms = testRoomObjectsWithTrigger().copy(states = listOf(
            SmeditRoomObjectState("state-1", 0, "Default", listOf(control, gate))))
        val controller = DesktopSmeditMutationController(editor(), FakeWorkspace(roomObjectsByRoom = mapOf(0x91F8 to rooms)),
            parser = { RomParser(objectSourceTestRom()) })
        fun plan(id: Int) = controller.plan("edit_room_object", buildJsonObject {
            put("room_id", "91F8")
            put("state_id", "state-1")
            put("operation", "update")
            put("object_index", 0)
            put("expected_plm_id", control.plmId)
            put("expected_x", control.x)
            put("expected_y", control.y)
            put("expected_parameter", control.parameter)
            put("plm_id", id)
        })
        assertEquals("room_object_plan_blocked", plan(0x40DB).errorCode())
        assertEquals(options, plan(0x30DA).plan?.objectMutation?.after?.switchOptions)
    }

    @Test
    fun `generic room object tools reject dedicated item save and trigger workflows`() {
        val parser = RomParser(objectSourceTestRom())
        for (plmId in listOf(0xEEDB, 0xB76F, 0xB703)) {
            val editor = editor()
            val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
            val planning = controller.plan("add_room_object", buildJsonObject {
                put("room_id", "91F8")
                put("state_id", "state-1")
                put("plm_id", plmId)
                put("x", 4)
                put("y", 6)
                put("parameter", 0)
            })
            assertEquals("dedicated_object_workflow", planning.errorCode())
            assertTrue(editor.project.rooms.isEmpty())
        }
    }

    @Test
    fun `typed scroll trigger commands use full CAS and do not touch initial grids`() {
        val primaryEditor = editor()
        val parser = RomParser(scrollTriggerMutationTestRom())
        val objects = testRoomObjectsWithTrigger()
        val controller = DesktopSmeditMutationController(
            primaryEditor,
            FakeWorkspace(roomObjectsByRoom = mapOf(0x91F8 to objects)),
            parser = { parser },
        )
        val planning = controller.plan("set_room_scroll_trigger_commands", buildJsonObject {
            put("room_id", "91F8")
            put("state_id", "state-1")
            put("object_index", 0)
            put("expected_plm_id", 0xB703)
            put("expected_x", 4)
            put("expected_y", 6)
            put("expected_parameter", 0x9000)
            put("expected_commands", JsonArray(listOf(buildJsonObject {
                put("screen_index", 0)
                put("value", 1)
            })))
            put("commands", JsonArray(listOf(buildJsonObject {
                put("screen_index", 0)
                put("value", 2)
            })))
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.OBJECT, planning.plan?.kind)
        assertEquals("scroll_commands", planning.plan?.objectMutation?.operation)
        controller.approve(planning.plan!!.id)
        val state = primaryEditor.project.rooms.getValue("91F8").states.single { it.id == "state-1" }
        assertEquals(listOf(com.supermetroid.editor.data.ScrollCommand(0, 2)), state.customScrollCommands.getValue("cmd_0"))
        assertEquals(
            listOf(
                PlmChange("remove", 0xB703, 4, 6, 0x9000),
                PlmChange("add", 0xB703, 4, 6, 0xCC00),
            ),
            state.plmChanges,
        )
        assertTrue(state.scrollChanges.isEmpty(), "Initial room-entry grids are a separate resource")
        controller.undo()
        assertFalse(primaryEditor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals(2, primaryEditor.project.rooms.getValue("91F8").states.first().customScrollCommands.getValue("cmd_0").single().scrollValue)

        val staleController = DesktopSmeditMutationController(
            editor(),
            FakeWorkspace(roomObjectsByRoom = mapOf(0x91F8 to objects)),
            parser = { parser },
        )
        val stale = staleController.plan("set_room_scroll_trigger_commands", buildJsonObject {
            put("room_id", "91F8")
            put("state_id", "state-1")
            put("object_index", 0)
            put("expected_plm_id", 0xB703)
            put("expected_x", 4)
            put("expected_y", 6)
            put("expected_parameter", 0x9000)
            put("expected_commands", JsonArray(listOf(buildJsonObject {
                put("screen_index", 0)
                put("value", 0)
            })))
            put("commands", JsonArray(emptyList()))
        })
        assertEquals("stale_scroll_commands", stale.errorCode())
    }

    @Test
    fun `enemy update validates paired resources and round trips one state`() {
        val actor = RomParser.EnemyEntry(0xD13F, 40, 56, 0x1234, 0x2800, 0x5678, 0x9ABC, 0xDEF0)
        val parser = RomParser(enemyMutationTestRom(actor))
        val detail = actor.toTestEnemy(0)
        val editor = editor()
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(placedEnemiesByRoom = mapOf(0x91F8 to listOf(detail))),
            parser = { parser },
        )

        val planning = controller.plan("edit_room_enemy", enemyEditArguments(detail, x = 64))

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.ENEMY, planning.plan?.kind)
        assertTrue(editor.project.rooms.isEmpty())
        controller.approve(planning.plan!!.id)
        val change = editor.project.rooms.getValue("91F8").states.single { it.id == "state-1" }.enemyChanges.single()
        assertEquals("update", change.action)
        assertEquals(64, change.x)
        assertEquals(40, change.origX)
        controller.undo()
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals(64, editor.project.rooms.getValue("91F8").states.first().enemyChanges.single().x)
    }

    @Test
    fun `enemy edit rejects stale eight word handle`() {
        val actor = RomParser.EnemyEntry(0xD13F, 40, 56, 0x1234, 0x2800, 0x5678, 0x9ABC, 0xDEF0)
        val parser = RomParser(enemyMutationTestRom(actor))
        val detail = actor.toTestEnemy(0)
        val editor = editor()
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(placedEnemiesByRoom = mapOf(0x91F8 to listOf(detail))),
            parser = { parser },
        )
        val staleArguments = JsonObject(enemyEditArguments(detail).toMap() + ("expected_extra3" to JsonPrimitive(1)))

        val planning = controller.plan("edit_room_enemy", staleArguments)

        assertEquals("stale_enemy", planning.errorCode())
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test
    fun `enemy update preserves inspected slot when placements share species and coordinates`() {
        val first = RomParser.EnemyEntry(0xD13F, 40, 56, 0x1234, 0x2800, 0x5678, 0x9ABC, 0x1111)
        val second = first.copy(extra3 = 0x2222)
        val parser = RomParser(enemyMutationTestRom(first, second))
        val details = listOf(first.toTestEnemy(0), second.toTestEnemy(1))
        val editor = editor()
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(placedEnemiesByRoom = mapOf(0x91F8 to details)),
            parser = { parser },
        )

        val planning = controller.plan("edit_room_enemy", enemyEditArguments(details[1], x = 64))

        assertFalse(planning.result.isError, planning.result.output.toString())
        controller.approve(planning.plan!!.id)
        val change = editor.project.rooms.getValue("91F8").states.first().enemyChanges.single()
        assertEquals(1, change.origIndex)
        val applied = com.supermetroid.editor.rom.applyEnemyChanges(listOf(first, second), listOf(change))
        assertEquals(first, applied[0])
        assertEquals(second.copy(x = 64), applied[1])
    }

    @Test
    fun `enemy add validates paired resources and round trips one state`() {
        val actor = RomParser.EnemyEntry(0xD13F, 40, 56, 0x1234, 0x2800, 0x5678, 0x9ABC, 0xDEF0)
        val parser = RomParser(enemyMutationTestRom(actor))
        val detail = actor.toTestEnemy(0)
        val editor = editor()
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(placedEnemiesByRoom = mapOf(0x91F8 to listOf(detail))),
            parser = { parser },
        )

        val planning = controller.plan("add_room_enemy", buildJsonObject {
            put("room_id", "0x91F8")
            put("state_id", "state-1")
            put("enemy_id", actor.id)
            put("x", 80)
            put("y", 96)
            put("init_param", 0x4321)
            put("properties", 0x2800)
            put("extra1", 1)
            put("extra2", 2)
            put("extra3", 3)
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertTrue(editor.project.rooms.isEmpty())
        controller.approve(planning.plan!!.id)
        val change = editor.project.rooms.getValue("91F8").states.single { it.id == "state-1" }.enemyChanges.single()
        assertEquals("add", change.action)
        assertEquals(80, change.x)
        assertEquals(0x4321, change.initParam)
        controller.undo()
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals(80, editor.project.rooms.getValue("91F8").states.first().enemyChanges.single().x)
    }

    @Test
    fun `initial scroll edits are exact state local atomic and undoable`() {
        val editor = editor()
        val parser = RomParser(objectSourceTestRom())
        val details = testRoomScrolls()
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(roomScrollsByRoom = mapOf(0x91F8 to details)),
            parser = { parser },
        )
        val planning = controller.plan("set_room_scrolls", buildJsonObject {
            put("room_id", "0x91F8")
            put("scroll_edits", JsonArray(listOf(
                buildJsonObject {
                    put("state_id", "state-1")
                    put("x", 0)
                    put("y", 0)
                    put("expected_value", 0)
                    put("value", 1)
                },
                buildJsonObject {
                    put("state_id", "state-2")
                    put("x", 1)
                    put("y", 1)
                    put("expected_value", 0)
                    put("value", 2)
                },
            )))
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.ROOM_SCROLLS, planning.plan?.kind)
        assertEquals(2, planning.plan?.roomScrolls?.changes?.size)
        assertTrue(editor.project.rooms.isEmpty(), "Planning must not materialize the room model")

        controller.approve(planning.plan!!.id)
        val edited = editor.project.rooms.getValue("91F8")
        assertEquals(1, edited.states.single { it.id == "state-1" }.scrollChanges.single().newValue)
        assertEquals(2, edited.states.single { it.id == "state-2" }.scrollChanges.single().newValue)
        controller.undo()
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        val redone = editor.project.rooms.getValue("91F8")
        assertEquals(1, redone.states.single { it.id == "state-1" }.scrollChanges.single().newValue)
        assertEquals(2, redone.states.single { it.id == "state-2" }.scrollChanges.single().newValue)
    }

    @Test
    fun `initial scroll edit rejects a stale inspected cell`() {
        val editor = editor()
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(roomScrollsByRoom = mapOf(0x91F8 to testRoomScrolls())),
            parser = { RomParser(objectSourceTestRom()) },
        )

        val planning = controller.plan("set_room_scrolls", buildJsonObject {
            put("room_id", "91F8")
            put("scroll_edits", JsonArray(listOf(buildJsonObject {
                put("state_id", "state-1")
                put("x", 0)
                put("y", 0)
                put("expected_value", 1)
                put("value", 2)
            })))
        })

        assertEquals("stale_room_scroll", planning.errorCode())
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test
    fun `door field edit uses an exact handle and round trips project state`() {
        val editor = editor()
        val parser = RomParser(doorMutationTestRom())
        val controller = DesktopSmeditMutationController(
            editor,
            FakeWorkspace(roomDoorsByRoom = mapOf(0x91F8 to testRoomDoors())),
            parser = { parser },
        )

        val planning = controller.plan("edit_room_door", doorEditArguments(distanceFromDoor = 0x9000))

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.DOOR, planning.plan?.kind)
        assertEquals(0x9000, planning.plan?.door?.after?.distanceFromDoor)
        assertTrue(editor.project.rooms.isEmpty(), "Planning must not materialize a room edit")
        controller.approve(planning.plan!!.id)
        assertEquals(0x9000, editor.project.rooms.getValue("91F8").doorChanges.single().distFromDoor)
        controller.undo()
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals(0x9000, editor.project.rooms.getValue("91F8").doorChanges.single().distFromDoor)
    }

    @Test
    fun `field edits on an appended door keep it allocated at build`() {
        val editor = editor()
        val parser = RomParser(doorMutationTestRom())
        val original = com.supermetroid.editor.data.DoorChange(1, 0x91F8, 0, 0x0101, 0, 0, 0x8000, 0, added = true)
        editor.project.getOrCreateRoom(0x91F8).doorChanges.add(original)
        val details = testRoomDoors()
        val appended = details.doors.single().copy(index = 1, identity = 1, doorDefPointer = 0, doorDefPointerHex = "0x0000")
        val controller = DesktopSmeditMutationController(editor,
            FakeWorkspace(roomDoorsByRoom = mapOf(0x91F8 to details.copy(doors = details.doors + appended))), parser = { parser })
        val plan = controller.plan("edit_room_door", doorEditArguments(0x9000, 1, 0))
        assertFalse(plan.result.isError, plan.result.output.toString())
        controller.approve(plan.plan!!.id)
        assertEquals(original.copy(distFromDoor = 0x9000), editor.project.rooms.getValue("91F8").doorChanges.single())
        controller.undo()
        assertEquals(original, editor.project.rooms.getValue("91F8").doorChanges.single())
    }

    @Test
    fun `door field edit rejects stale and shared records before staging`() {
        val parser = RomParser(doorMutationTestRom())
        val staleEditor = editor()
        val staleController = DesktopSmeditMutationController(
            staleEditor,
            FakeWorkspace(roomDoorsByRoom = mapOf(0x91F8 to testRoomDoors())),
            parser = { parser },
        )
        val stale = staleController.plan(
            "edit_room_door",
            JsonObject(doorEditArguments(distanceFromDoor = 0x9000).toMap() + ("expected_entry_code" to JsonPrimitive(0x9000))),
        )
        assertEquals("stale_room_door", stale.errorCode())
        assertTrue(staleEditor.project.rooms.isEmpty())

        val sharedEditor = editor()
        val sharedController = DesktopSmeditMutationController(
            sharedEditor,
            FakeWorkspace(roomDoorsByRoom = mapOf(0x91F8 to testRoomDoors(shared = true))),
            parser = { parser },
        )
        val shared = sharedController.plan("edit_room_door", doorEditArguments(distanceFromDoor = 0x9000))
        assertEquals("shared_door_requires_independent", shared.errorCode())
        assertTrue(sharedEditor.project.rooms.isEmpty())
    }

    @Test
    fun `cross room copy checks the donor at approval and redo and preserves collision on request`() {
        val source = TestRomHelper.requireRomParser()
        val editor = editor().apply { installDetachedAiPlanningProject(SmEditProject(romPath = "test.sfc")) }
        val donor = editor.createNewRoom(com.supermetroid.editor.ui.NewRoomCreationRequest("Donor", false,
            area = 0, mapX = 4, mapY = 4, width = 1, height = 1, tileset = 6), source)
        val target = editor.createNewRoom(com.supermetroid.editor.ui.NewRoomCreationRequest("Target", false,
            area = 0, mapX = 5, mapY = 4, width = 1, height = 1, tileset = 6), source)
        val parser = editor.prepareWorkspaceParser(source)
        val workspace = DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { parser.roomCatalog.rooms }, { null })
        val controller = DesktopSmeditMutationController(editor, workspace, parser = { parser })
        fun load(id: Int) = editor.loadRoom(id, parser, requireNotNull(parser.readRoomHeader(id)))
        load(donor.previewRoomId)
        fun paint(value: Int) = editor.applyBulkEdits("Donor", listOf(
            TileEdit(1, 0, editor.readBlockWord(1, 0), value, 0, 19),
            TileEdit(1, 0, editor.readLayer2BlockWord(1, 0), value and 255, layer = 2)))
        paint(0x8111)
        fun plan() = controller.plan("set_room_tiles", kotlinx.serialization.json.Json.parseToJsonElement("""
            {"room_id":"${target.previewRoomId.toString(16)}","state_scope":"all_states","regions":[
            {"op":"tile","layers":"both","x":2,"y":2,"width":5,"height":1,"graphics_only":true,
             "source_room_id":"${donor.previewRoomId.toString(16)}","source_state_id":"state-1",
             "source_x":1,"source_y":0,"source_width":2,"source_height":1}]}
        """).jsonObject).let { requireNotNull(it.plan) { it.result.output.toString() }.id }
        val first = plan()
        val draft = controller.roomDraft(first, "state-1")
        assertEquals(3, draft.changes.embeddedCount)
        assertEquals(listOf(34, 36, 38), draft.changes.visible(DraftLayer.BACKGROUND, draft.after))
        val background = draft.after.select(first, DraftRectangle(2, 2, 1, 1), DraftLayer.BACKGROUND)
        val revision = controller.reviseRoom(first, SmeditToolRegistry.EDIT_DRAFT_REGIONS, regionArgs(
            """{"op":"tile_selection","layers":"l2","x":0,"y":4,"width":16,"height":1}"""
        ), background)
        revision.publish()
        val updated = revision.planning.plan!!.id
        val after = controller.roomDraft(updated, "state-1")
        assertEquals(19, after.changes.embeddedCount)
        assertEquals(draft.changes.terrainCount, after.changes.terrainCount)
        paint(0x8112)
        assertFails { controller.roomDraft(updated, "state-1") }
        assertContains(assertFails { controller.approve(updated) }.message.orEmpty(), "source layout changed")
        controller.reject(updated)
        load(target.previewRoomId)
        val original = editor.readBlockWord(6, 2)
        assertEquals(0, editor.readLayer2BlockWord(6, 2))
        controller.approve(plan())
        assertEquals((original and 0xF000) or 0x112, editor.readBlockWord(6, 2))
        assertEquals(0, editor.readBts(6, 2))
        assertEquals(0x12, editor.readLayer2BlockWord(6, 2))
        controller.undo()
        assertEquals(original, editor.readBlockWord(6, 2))
        load(donor.previewRoomId)
        paint(0x8113)
        assertFails { controller.redo() }
        load(target.previewRoomId)
        assertEquals(original, editor.readBlockWord(6, 2))
    }

    private fun DraftLayout.select(
        id: String, bounds: DraftRectangle, layer: DraftLayer = DraftLayer.TERRAIN, before: Boolean = false,
    ) = DraftSelection(id, "state-1", before, layer, bounds, width, height, room.tileset, requireNotNull(selectableLayers(layer)))

    private fun regionArgs(commands: String) = Json.parseToJsonElement("""{"regions":[$commands]}""").jsonObject

    @Test
    fun `room draft all-state repeat reads only the selected state and preserves earlier state differences`() {
        val editor = editor()
        val parser = RomParser(roomTileTestRom())
        val room = editor.project.getOrCreateRoom(0x91F8)
        val local = EditOperation("State two", listOf(TileEdit(0, 0, 0x8003, 0x8123, 0, 17)))
        room.ensureStateManifest(parser).last().operations += local
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val first = controller.plan("set_room_tiles", Json.parseToJsonElement("""
            {"room_id":"91F8","state_scope":"all_states","tile_edits":[{"x":1,"y":0,"bts":7}]}
        """).jsonObject).plan!!
        val secondState = controller.roomDraft(first.id, "state-2").after
        val donor = secondState.select(first.id, DraftRectangle(0, 0, 2, 1)).copy(stateId = "state-2")
        val revision = controller.reviseRoom(first.id, "edit_draft_regions", regionArgs(
            """{"op":"tile_selection","layers":"l1","x":0,"y":1,"width":16,"height":1}"""
        ), donor)
        revision.publish()
        val updated = assertNotNull(revision.planning.plan)
        assertEquals(listOf("state-1", "state-2"), updated.previewStates)
        for (id in updated.previewStates) {
            val data = controller.roomDraft(updated.id, id).after.data
            assertEquals(if (id == "state-2") 17 else 0, levelBts(data, 0, 0))
            assertEquals(7, levelBts(data, 1, 0))
            assertEquals(0x8123, levelWord(data, 14, 1))
            assertEquals(17, levelBts(data, 14, 1))
            assertEquals(7, levelBts(data, 15, 1))
        }
        controller.approve(updated.id)
        controller.undo()
        assertEquals(listOf(local), editor.project.rooms.getValue("91F8").states.last().operations.toList())
        assertFalse(controller.canUndo)
    }

    @Test
    fun `room draft selection uses frozen before and proposed blocks and refuses stale or malformed inputs`() {
        val editor = editor()
        val parser = RomParser(roomTileTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val initial = controller.plan("set_room_tiles", Json.parseToJsonElement("""
            {"room_id":"91F8","state_scope":"single_state","state_id":"state-1","tile_edits":[
            {"x":0,"y":0,"block_word":291,"bts":33},{"x":1,"y":0,"block_word":292,"bts":34}]}
        """).jsonObject).plan!!
        val tool = SmeditToolRegistry.EDIT_DRAFT_REGIONS
        val draft = controller.roomDraft(initial.id, "state-1")
        val selection = draft.after.select(initial.id, DraftRectangle(0, 0, 2, 1))
        val copy = """{"op":"copy_selection","layers":"l1","x":1,"y":0,"width":2,"height":1}"""
        fun invalid(value: DraftSelection? = selection, command: String = copy) {
            val result = controller.reviseRoom(initial.id, tool, regionArgs(command), value)
            assertTrue(result.planning.result.isError, result.planning.result.output.toString())
            assertNull(result.planning.plan)
        }
        invalid(null)
        invalid(selection.copy(planId = "stale"))
        invalid(selection.copy(stateId = "state-2"))
        invalid(selection.copy(tileset = 100))
        invalid(selection.copy(columns = 32))
        invalid(selection.copy(bounds = DraftRectangle(15, 15, 2, 2)))
        invalid(selection.copy(layer = DraftLayer.BACKGROUND))
        invalid(selection.copy(layers = "both"))
        invalid(command = copy.replace("l1", "l2"))
        invalid(command = copy.replace("}", ""","source_x":0}"""))
        invalid(command = copy.replace("2,", "3,"))
        invalid(command = copy.replace("2,", "17,").replace("copy_selection", "tile_selection"))
        invalid(command = """{"op":"fill","layers":"l1","x":2,"y":2,"width":1,"height":1,"block_word":36864,"bts":127}""")
        val override = JsonObject(regionArgs(copy) + ("room_id" to JsonPrimitive("92FD")))
        assertTrue(controller.reviseRoom(initial.id, tool, override, selection).planning.result.isError)
        val graphics = """{"op":"copy_selection","layers":"l1","x":4,"y":0,"width":2,"height":1,"graphics_only":true}"""
        val staged = controller.reviseRoom(initial.id, tool, regionArgs("$copy,$graphics"), selection)
        val next = assertNotNull(staged.planning.plan, staged.planning.result.output.toString())
        assertEquals(listOf("state-1"), next.roomTiles!!.forkedStateIds)
        staged.publish()
        val revised = controller.roomDraft(next.id, "state-1")
        val blocks = revised.after.data
        assertEquals(listOf(291, 291, 292, 0x8003, 0x8123, 0x8124), (0..5).map { levelWord(blocks, it, 0) })
        assertEquals(listOf(33, 33, 34, 0, 0, 0), (0..5).map { levelBts(blocks, it, 0) })
        assertTrue(controller.reviseRoom(next.id, tool, regionArgs(copy), selection).planning.result.isError)
        val before = revised.before!!.select(next.id, selection.bounds, before = true)
        val restore = controller.reviseRoom(next.id, tool, regionArgs(copy), before)
        restore.publish()
        val last = restore.planning.plan!!.id
        val restored = controller.roomDraft(last, "state-1").after.data
        assertEquals(listOf(33, 0, 0), (0..2).map { levelBts(restored, it, 0) })
        assertEquals(0x8003, levelWord(restored, 2, 0))
        assertEquals(0x8123, levelWord(restored, 4, 0))
        assertTrue(editor.project.rooms.isEmpty())
        controller.approve(last)
        val room = editor.project.rooms.getValue("91F8")
        assertContentEquals(restored, editor.effectiveLevelDataForAi(room, room.states.first(), parser))
        assertContentEquals(draft.before!!.data, editor.effectiveLevelDataForAi(room, room.states.last(), parser))
        controller.undo()
        assertTrue(editor.project.rooms.isEmpty())
        assertFalse(controller.canUndo)
    }

    @Test
    fun `room draft previews full shared layouts and revisions create only one undo entry`() {
        val parser = RomParser(roomTileTestRom())
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        fun args(bts: Int, room: String = "91F8") = kotlinx.serialization.json.Json.parseToJsonElement("""
            {"room_id":"$room","state_scope":"all_states","regions":[
                {"op":"fill","layers":"l1","x":0,"y":0,"width":16,"height":16,"block_word":32771,"bts":$bts}]}
        """).jsonObject
        val tool = "set_room_tiles"
        val first = assertNotNull(controller.plan(tool, args(1)).plan)
        assertEquals(40, first.roomTiles!!.changes.size)
        assertEquals(listOf("state-1", "state-2"), first.previewStates)
        val dirty = editor.dirty
        val version = editor.editVersion
        val selected = editor.currentRoomId
        val canvasHistory = editor.undoStack.toList() to editor.redoStack.toList()
        for (state in first.previewStates) {
            val draft = controller.roomDraft(first.id, state)
            assertEquals(256, draft.changes.terrainCount)
            assertEquals(0, draft.changes.embeddedCount)
            assertEquals(255, draft.changes.visible(DraftLayer.COMBINED, draft.after).last())
            assertEquals(0, levelBts(draft.before!!.data, 15, 15))
            assertEquals(1, levelBts(draft.after.data, 15, 15))
            assertEquals(levelWord(draft.before.data, 15, 15), levelWord(draft.after.data, 15, 15))
        }
        assertFails { controller.roomDraft(first.id, "missing") }
        assertEquals("pending_approval_exists", controller.plan(tool, args(2)).errorCode())
        assertEquals("revision_target", controller.reviseRoom(first.id, "create_room", args(2)).planning.errorCode())
        assertEquals("revision_target", controller.reviseRoom(first.id, tool, args(2, "92FD")).planning.errorCode())
        val otherScope = JsonObject(args(2) + mapOf("state_scope" to JsonPrimitive("single_state"), "state_id" to JsonPrimitive("state-1")))
        assertEquals("revision_target", controller.reviseRoom(first.id, tool, otherScope).planning.errorCode())
        assertEquals("invalid_region", controller.reviseRoom(first.id, tool, args(256)).planning.errorCode())
        val second = controller.reviseRoom(first.id, tool, args(2))
        val competing = controller.reviseRoom(first.id, tool, args(4))
        assertEquals(1, levelBts(controller.roomDraft(first.id, "state-2").after.data, 15, 15))
        second.publish()
        assertFails { competing.publish() }
        assertFails { controller.approve(first.id) }
        assertFails { controller.roomDraft(first.id, "state-1") }
        val third = controller.reviseRoom(second.planning.plan!!.id, tool, args(3))
        third.publish()
        val last = third.planning.plan!!.id
        assertEquals(3, levelBts(controller.roomDraft(last, "state-2").after.data, 15, 15))
        assertTrue(editor.project.rooms.isEmpty())
        assertEquals(dirty, editor.dirty)
        assertEquals(version, editor.editVersion)
        assertEquals(selected, editor.currentRoomId)
        assertEquals(canvasHistory, editor.undoStack.toList() to editor.redoStack.toList())
        assertFalse(controller.canUndo)
        assertFalse(controller.canRedo)
        controller.approve(last)
        fun applied() = editor.project.rooms.getValue("91F8").let {
            levelBts(editor.effectiveLevelDataForAi(it, it.states.last(), parser)!!, 15, 15)
        }
        assertEquals(3, applied())
        controller.undo()
        assertFalse(controller.canUndo)
        assertTrue(editor.project.rooms.isEmpty())
        val rejected = controller.plan(tool, args(5)).plan!!
        controller.roomDraft(rejected.id, "state-1")
        val revised = controller.reviseRoom(rejected.id, tool, args(6))
        revised.publish()
        controller.reject(revised.planning.plan!!.id)
        assertTrue(controller.canRedo)
        assertFalse(controller.canUndo)
        assertTrue(editor.project.rooms.isEmpty())
        controller.redo()
        assertEquals(3, applied())
    }

    @Test
    fun `room draft refuses changed project and ROM inputs even after a candidate was prepared`() {
        var parser = RomParser(roomTileTestRom())
        val editor = editor()
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        fun args(value: Int) = kotlinx.serialization.json.Json.parseToJsonElement("""
            {"room_id":"91F8","state_scope":"single_state","state_id":"state-1",
             "tile_edits":[{"x":0,"y":0,"bts":$value}]}
        """).jsonObject
        val original = controller.plan("set_room_tiles", args(1)).plan!!
        assertFails { controller.roomDraft(original.id, "state-2") }
        val candidate = controller.reviseRoom(original.id, "set_room_tiles", args(2))
        editor.project.getOrCreateRoom(0x91F8).stateDataChange = StateDataChange(musicTrack = 5)
        assertFails { candidate.publish() }
        assertFails { controller.roomDraft(original.id, "state-1") }
        assertEquals("room_revision_failed", controller.reviseRoom(original.id, "set_room_tiles", args(2)).planning.errorCode())
        editor.project.rooms.clear()
        parser = RomParser(roomTileTestRom().apply { this[0] = (this[0] + 1).toByte() })
        assertFails { candidate.publish() }
        assertFails { controller.approve(original.id) }
        controller.reject(original.id)
        assertFalse(controller.canUndo)
    }

    @Test
    fun `ordered region fills and overlapping copies use a frozen donor and one undo`() {
        val editor = editor()
        val parser = RomParser(roomTileTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        fun plan(body: String) = controller.plan("set_room_tiles", kotlinx.serialization.json.Json.parseToJsonElement(
            """{"room_id":"91F8","state_scope":"all_states","regions":[$body]}""").jsonObject)
        val first = plan("""{"op":"fill","layers":"l1","x":0,"y":0,"width":2,"height":16,"block_word":32784,"bts":33}""")
        controller.approve(requireNotNull(first.plan) { first.result.output.toString() }.id)
        val copy = """{"op":"copy","layers":"l1","x":1,"y":0,"width":14,"height":16,"source_room_id":"91F8","source_state_id":"state-1","source_x":0,"source_y":0}"""
        val second = plan(copy + """,{"op":"fill","layers":"l1","x":1,"y":0,"width":1,"height":1,"block_word":32785}""")
        fun data() = editor.project.rooms.getValue("91F8").let { editor.effectiveLevelDataForAi(it, it.states.first(), parser)!! }
        assertEquals(0x8003, levelWord(data(), 2, 0))
        controller.approve(requireNotNull(second.plan) { second.result.output.toString() }.id)
        assertEquals(0x8011, levelWord(data(), 1, 0))
        assertEquals(0x8010, levelWord(data(), 2, 0))
        assertEquals(33, levelBts(data(), 2, 0))
        assertEquals(0x8003, levelWord(data(), 3, 0))
        controller.undo()
        assertEquals(0x8003, levelWord(data(), 2, 0))
        controller.redo()
        assertEquals(0x8010, levelWord(data(), 2, 0))
        assertEquals("invalid_region", plan(copy.replace("14", "16")).errorCode())
        assertEquals("invalid_region", plan(copy.replace("l1", "both")).errorCode())
        assertEquals("invalid_region", plan(copy.replace("14", "-1")).errorCode())
        assertEquals("invalid_region", plan(copy.replace("source_x", "wrong_x")).errorCode())
        val orphan = """{"op":"fill","layers":"l1","x":0,"y":0,"width":1,"height":1,"block_word":36864,"bts":127}"""
        assertEquals("invalid_region", plan(orphan).errorCode())
    }

    @Test
    fun `create a five screen square with tiled donor layers and a floor in one approval`() {
        val source = TestRomHelper.requireRomParser()
        val editor = editor().also { it.installDetachedAiPlanningProject(SmEditProject(romPath = "test.sfc")) }
        val donor = source.roomCatalog.rooms.first { info ->
            val state = source.parseRoomStatesWithData(info.getRoomIdAsInt()).firstOrNull() ?: return@first false
            val header = source.readRoomHeader(info.getRoomIdAsInt()) ?: return@first false
            com.supermetroid.editor.rom.embeddedLayer2StartOffset(source.decompressLZ2(state.levelDataPtr),
                header.width * header.height * 256) != null
        }.getRoomIdAsInt().toString(16)
        var current = source
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(),
            workspaceRebuilt = { current = it }, parser = { current })
        val staged = controller.plan("create_room", kotlinx.serialization.json.Json.parseToJsonElement("""
            {"name":"Brinstar demo","area":1,"width":5,"height":5,"tileset":0,
             "regions":[{"op":"tile","layers":"both","x":0,"y":0,"width":80,"height":80,
                 "source_room_id":"$donor","source_state_id":"state-1","source_x":0,"source_y":0,
                 "source_width":16,"source_height":16,"graphics_only":true},
                 {"op":"fill","layers":"l1","x":0,"y":79,"width":80,"height":1,"block_word":32781,"bts":0}]}
        """).jsonObject)
        assertTrue(editor.project.newRooms.isEmpty())
        val id = requireNotNull(staged.plan) { staged.result.output.toString() }.id
        val draft = controller.roomDraft(id, "state-1")
        assertNull(draft.before)
        assertTrue(draft.after.embedded)
        assertEquals(1280, draft.render(draft.after, DraftLayer.COMBINED).width)
        val area = draft.after.select(id, DraftRectangle(0, 78, 3, 2), DraftLayer.COMBINED)
        assertEquals("both", area.layers)
        val args = regionArgs("""{"op":"tile_selection","layers":"both","x":0,"y":40,"width":80,"height":2}""")
        assertTrue(controller.reviseRoom(id, "edit_draft_regions", args, area.copy(before = true)).planning.result.isError)
        val revision = controller.reviseRoom(id, "edit_draft_regions", args, area)
        revision.publish()
        val updated = revision.planning.plan!!
        assertEquals(staged.plan!!.roomCreation, updated.roomCreation)
        val after = controller.roomDraft(updated.id, "state-1").after
        assertTrue(editor.project.newRooms.isEmpty())
        controller.approve(updated.id)
        val room = editor.project.newRooms.single()
        val data = java.util.Base64.getDecoder().decode(room.initialState.levelDataBase64)
        assertContentEquals(after.data, data)
        for (x in 0 until 80) for (dy in 0..1) for (layer in 1..2) {
            assertEquals(levelWordAt(draft.after.data, x % 3, 78 + dy, layer, 80, 80),
                levelWordAt(data, x, 40 + dy, layer, 80, 80))
        }
        fun word(x: Int, y: Int, layer: Int) = com.supermetroid.editor.ui.levelWordAt(data, x, y, layer, 80, 80)
        assertNotNull(word(0, 0, 2))
        assertEquals(word(0, 0, 2), word(64, 64, 2))
        assertEquals(word(2, 2, 1), word(66, 66, 1))
        assertEquals(32781, word(79, 79, 1))
        controller.undo()
        assertTrue(editor.project.newRooms.isEmpty())
        controller.redo()
        assertEquals(room.id, editor.project.newRooms.single().id)
    }

    @Test
    fun `inspect and reuse an existing library background without overwriting embedded tiles`() {
        val source = TestRomHelper.requireRomParser()
        val donor = source.parseRoomStatesWithData(0x92FD).first()
        val editor = editor().apply { installDetachedAiPlanningProject(SmEditProject(romPath = "test.sfc")) }
        val target = editor.createNewRoom(com.supermetroid.editor.ui.NewRoomCreationRequest("Target", false,
            area = 0, mapX = 4, mapY = 4, width = 1, height = 1, tileset = donor.tileset), source)
        val parser = editor.prepareWorkspaceParser(source)
        val id = target.previewRoomId
        val workspace = DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { parser.roomCatalog.rooms }, { null })
        val controller = DesktopSmeditMutationController(editor, workspace, parser = { parser })
        fun inspect(room: Int) = assertNotNull(workspace.roomTiles(room, "state-1", listOf(SmeditRoomTileCoordinate(0, 0))))
        assertTrue(inspect(0x92FD).reusableLibraryBackground)
        assertFalse(inspect(0x92FD).hasLayer2)
        val before = inspect(id)
        assertTrue(before.hasLayer2)
        val plan = controller.plan("set_room_tiles", kotlinx.serialization.json.Json.parseToJsonElement("""
            {"room_id":"${id.toString(16)}","state_scope":"single_state","state_id":"state-1",
             "library_background":{"room_id":"92FD","state_id":"state-1"}}
        """).jsonObject)
        fun pointer() = workspace.room(id)?.states?.single()?.backgroundPointer
        val draft = controller.roomDraft(requireNotNull(plan.plan) { plan.result.output.toString() }.id, "state-1")
        assertTrue(draft.changes.libraryChanged)
        assertEquals(0, draft.changes.embeddedCount)
        assertTrue(DraftLayer.EMBEDDED in draft.layers)
        fun pixels(layer: DraftLayer) = draft.render(draft.after, layer).getRGB(0, 0, 256, 256, null, 0, 256)
        val library = pixels(DraftLayer.BACKGROUND)
        val embedded = pixels(DraftLayer.EMBEDDED)
        assertFalse(embedded.contentEquals(library))
        assertContentEquals(embedded, draft.render(draft.before!!, DraftLayer.BACKGROUND).getRGB(0, 0, 256, 256, null, 0, 256))
        assertEquals(0, pointer())
        assertNull(draft.after.selectableLayers(DraftLayer.BACKGROUND))
        assertEquals("l1", draft.after.selectableLayers(DraftLayer.COMBINED))
        val area = draft.after.select(plan.plan!!.id, DraftRectangle(0, 1, 1, 1), DraftLayer.EMBEDDED)
        val revision = controller.reviseRoom(plan.plan!!.id, "edit_draft_regions", regionArgs(
            """{"op":"fill","layers":"l2","x":0,"y":1,"width":1,"height":1,"block_word":19}"""
        ), area)
        revision.publish()
        val updated = revision.planning.plan!!.id
        val current = controller.roomDraft(updated, "state-1")
        assertEquals(donor.bgDataPtr, current.after.room.bgDataPtr)
        assertEquals(1, current.changes.embeddedCount)
        controller.approve(updated)
        assertEquals(donor.bgDataPtr, pointer())
        assertEquals(before.copy(reusableLibraryBackground = true), inspect(id))
        controller.undo()
        assertEquals(0, pointer())
        controller.redo()
        assertEquals(donor.bgDataPtr, pointer())
    }

    @Test
    fun `create a Brinstar room seeded with the Parlor library background and motion`() {
        val source = TestRomHelper.requireRomParser()
        val state = source.parseRoomStatesWithData(0x92FD).first()
        val editor = editor().also { it.installDetachedAiPlanningProject(SmEditProject(romPath = "test.sfc")) }
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { source })
        fun proposal(y: Int) = kotlinx.serialization.json.Json.parseToJsonElement("""
           {"name":"Parlor demo","area":1,"width":5,"height":5,"tileset":${state.tileset},
            "library_background":{"room_id":"92FD","state_id":"state-1"},
            "regions":[{"op":"fill","layers":"l1","x":0,"y":$y,"width":80,"height":1,"block_word":32781,"bts":0}]}
        """).jsonObject
        val staged = controller.plan("create_room", proposal(79))
        val id = requireNotNull(staged.plan) { "BG ${state.bgDataPtr}: ${staged.result.output}" }.id
        val draft = controller.roomDraft(id, "state-1")
        assertEquals(state.bgDataPtr, draft.after.room.bgDataPtr)
        assertFalse(draft.after.embedded)
        val bg = draft.render(draft.after, DraftLayer.BACKGROUND)
        assertEquals(1280, bg.width)
        assertEquals(1280, bg.height)
        assertContentEquals(bg.getRGB(0, 0, 256, 256, null, 0, 256), bg.getRGB(1024, 1024, 256, 256, null, 0, 256))
        assertTrue(bg.getRGB(0, 0, 256, 256, null, 0, 256).distinct().size > 1)
        val revision = controller.reviseRoom(id, "create_room", proposal(78))
        revision.publish()
        val revisedId = revision.planning.plan!!.id
        val revised = controller.roomDraft(revisedId, "state-1")
        assertContains(draft.after.describeBlock(80 * 79), "L1 800D")
        assertContains(revised.after.describeBlock(80 * 78), "L1 800D")
        assertFalse(revised.after.describeBlock(80 * 79).contains("L1 800D"))
        assertTrue(editor.project.newRooms.isEmpty())
        assertTrue(editor.project.minimapEdits.isEmpty())
        assertFails { controller.approve(id) }
        controller.approve(revisedId)
        val seed = editor.project.newRooms.single().initialState
        assertContentEquals(revised.after.data, java.util.Base64.getDecoder().decode(seed.levelDataBase64))
        assertEquals(state.bgDataPtr, seed.bgDataPtr)
        assertEquals(state.bgScrolling, seed.bgScrolling)
        assertEquals(state.tileset, seed.tileset)
    }

    @Test
    fun `single state room tile edit forks shared layout and is undoable`() {
        val editor = editor()
        val parser = RomParser(roomTileTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val planning = controller.plan("set_room_tiles", buildJsonObject {
            put("room_id", "0x91F8")
            put("state_scope", "single_state")
            put("state_id", "state-1")
            put("tile_edits", JsonArray(listOf(buildJsonObject {
                put("x", 2)
                put("y", 3)
                put("metatile_id", 7)
            })))
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        assertEquals(SmeditMutationPlanKind.ROOM_TILES, planning.plan?.kind)
        assertEquals(listOf("state-1"), planning.plan?.roomTiles?.forkedStateIds)
        assertTrue(editor.project.rooms.isEmpty(), "Planning must not materialize the room model")

        controller.approve(planning.plan!!.id)
        val edited = editor.project.rooms.getValue("91F8")
        assertEquals("level-ai-1", edited.states.first().resources.level)
        assertEquals("level-1", edited.states.last().resources.level)
        assertEquals(0x8007, levelWord(editor.effectiveLevelDataForAi(edited, edited.states.first(), parser)!!, 2, 3))
        assertEquals(0x8003, levelWord(editor.effectiveLevelDataForAi(edited, edited.states.last(), parser)!!, 2, 3))

        controller.undo()
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals("level-ai-1", editor.project.rooms.getValue("91F8").states.first().resources.level)
    }

    @Test
    fun `exact room tile copies accept matching inspected components and preserve BTS`() {
        val editor = editor()
        val parser = RomParser(roomTileTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val planning = controller.plan("set_room_tiles", buildJsonObject {
            put("room_id", "91F8")
            put("state_scope", "all_states")
            put("tile_edits", JsonArray(listOf(buildJsonObject {
                put("x", 2)
                put("y", 3)
                put("layer", 1)
                put("block_word", 0xD807)
                put("metatile_id", 7)
                put("block_type", 13)
                put("bts", 0x22)
                put("h_flip", false)
                put("v_flip", true)
            })))
        })

        assertFalse(planning.result.isError, planning.result.output.toString())
        controller.approve(planning.plan!!.id)
        val edited = editor.project.rooms.getValue("91F8")
        val data = editor.effectiveLevelDataForAi(edited, edited.states.first(), parser)!!
        assertEquals(0xD807, levelWord(data, 2, 3))
        assertEquals(0x22, levelBts(data, 2, 3))
    }

    @Test
    fun `room tile validation identifies the exact conflicting decoded field`() {
        val editor = editor()
        val parser = RomParser(roomTileTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val planning = controller.plan("set_room_tiles", buildJsonObject {
            put("room_id", "91F8")
            put("state_scope", "all_states")
            put("tile_edits", JsonArray(listOf(buildJsonObject {
                put("x", 2)
                put("y", 3)
                put("block_word", 0xD807)
                put("metatile_id", 8)
            })))
        })

        assertEquals("invalid_arguments", planning.errorCode())
        val message = planning.result.output.getValue("error").jsonObject.getValue("message").jsonPrimitive.content
        assertTrue(message.contains("tile_edits[0].metatile_id"), message)
        assertTrue(message.contains("block_word encodes 7"), message)
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test
    fun `room tile writes reject conflicting duplicates and unavailable layer two`() {
        val editor = editor()
        val parser = RomParser(roomTileTestRom())
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val duplicate = controller.plan("set_room_tiles", buildJsonObject {
            put("room_id", "91F8")
            put("state_scope", "all_states")
            put("tile_edits", JsonArray(listOf(
                buildJsonObject { put("x", 1); put("y", 1); put("metatile_id", 4) },
                buildJsonObject { put("x", 1); put("y", 1); put("bts", 2) },
            )))
        })
        assertEquals("invalid_arguments", duplicate.errorCode())
        val duplicateMessage = duplicate.result.output.getValue("error").jsonObject.getValue("message").jsonPrimitive.content
        assertTrue(duplicateMessage.contains("tile_edits[1] duplicates tile_edits[0]"), duplicateMessage)

        val invalidLayer2 = controller.plan("set_room_tiles", buildJsonObject {
            put("room_id", "91F8")
            put("state_scope", "all_states")
            put("tile_edits", JsonArray(listOf(buildJsonObject {
                put("x", 1); put("y", 1); put("layer", 2); put("block_type", 8)
            })))
        })
        assertEquals("invalid_arguments", invalidLayer2.errorCode())
        val layer2Message = invalidLayer2.result.output.getValue("error").jsonObject.getValue("message").jsonPrimitive.content
        assertEquals("tile_edits[0].block_type is unavailable on Layer 2.", layer2Message)

        val layer2 = controller.plan("set_room_tiles", buildJsonObject {
            put("room_id", "91F8")
            put("state_scope", "all_states")
            put("tile_edits", JsonArray(listOf(buildJsonObject {
                put("x", 1); put("y", 1); put("layer", 2); put("metatile_id", 4)
            })))
        })
        assertEquals("layer2_unavailable", layer2.errorCode())
        assertTrue(editor.project.rooms.isEmpty())
    }

    @Test
    fun `approved room tile changes refresh active canvas across undo and redo`() {
        val editor = editor()
        val parser = RomParser(roomTileTestRom())
        editor.loadRoom(0x91F8, parser, parser.readRoomHeader(0x91F8)!!)
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        val planning = controller.plan("set_room_tiles", buildJsonObject {
            put("room_id", "91F8")
            put("state_scope", "all_states")
            put("tile_edits", JsonArray(listOf(buildJsonObject {
                put("x", 2); put("y", 3); put("metatile_id", 9)
            })))
        })

        controller.approve(planning.plan!!.id)
        assertEquals(0x8009, editor.readBlockWord(2, 3))
        controller.undo()
        assertEquals(0x8003, editor.readBlockWord(2, 3))
        assertFalse(editor.project.rooms.containsKey("91F8"))
        controller.redo()
        assertEquals(0x8009, editor.readBlockWord(2, 3))
    }

    @Test
    fun `room reset restores every native state layout and original pickups in one undoable plan`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor()
        val beam = PlmChange("add", 0xFD44, 3, 6, 0x51)
        editor.project.patches += SmPatch("test_long_beam", "Long Beam", enabled = true, customItems = mutableListOf(
            CustomItemDef("test_beam", "Long Beam", "LB", chozoPlmId = beam.plmId),
        ))
        val access = DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { parser.roomCatalog.rooms }, { null })
        val controller = DesktopSmeditMutationController(editor, access, parser = { parser })

        for (roomId in listOf(0xAB3B, 0xCAF6)) {
            val header = assertNotNull(parser.readRoomHeader(roomId))
            val originalItems = assertNotNull(access.roomItems(roomId)).states
            val changedState = originalItems.first { it.items.isNotEmpty() }
            val pickup = changedState.items.first()
            val room = editor.project.getOrCreateRoom(roomId)
            val state = room.ensureStateManifest(parser).single { it.id == changedState.id }
            val originalLevels = room.states.map { assertNotNull(editor.effectiveLevelDataForAi(room, it, parser)) }
            val nativeLevel = originalLevels[room.states.indexOf(state)]
            val width = header.width * 16
            // Exceed the manual tile tool's 256-edit limit and change BTS and embedded Layer 2 as well.
            fun word(offset: Int) = (nativeLevel[offset].toInt() and 0xFF) or ((nativeLevel[offset + 1].toInt() and 0xFF) shl 8)
            val tiles = (0..299).map { index ->
                val oldWord = word(2 + index * 2)
                val oldBts = nativeLevel[2 + word(0) + index].toInt() and 0xFF
                TileEdit(index % width, index / width, oldWord, oldWord xor 1, oldBts, oldBts xor 1)
            }
            val layer2 = embeddedLayer2StartOffset(nativeLevel, width * header.height * 16)?.let {
                listOf(TileEdit(0, 0, word(it), word(it) xor 1, layer = 2))
            }.orEmpty()
            room.operations += EditOperation("Legacy floor edits", tiles.take(1))
            room.levelResourceOperations[state.resources.level] = mutableListOf(EditOperation("Layout edits", tiles.drop(1) + layer2))
            val removePickup = PlmChange("remove", pickup.plmId, pickup.x, pickup.y, pickup.parameter)
            state.plmChanges += removePickup
            state.operations += EditOperation("Mixed edits", plmRemoves = listOf(removePickup), edits = tiles.take(1))
            room.plmChanges += beam
            val nonPickup = PlmChange("add", 0xB647, 7, 9)
            room.plmChanges += nonPickup
            room.stateDataChange = StateDataChange(musicTrack = 3)

            editor.loadRoom(roomId, parser, header)
            editor.switchRoomState(state.id, parser)
            val editedItems = assertNotNull(access.roomItems(roomId)).states
            val editedLayout = assertNotNull(editor.workingLevelData).copyOf()
            val args = buildJsonObject { put("room_id", roomId.toString(16)); put("content", "tiles_and_items") }
            val planning = controller.plan("restore_room_defaults", args)
            val plan = assertNotNull(planning.plan, planning.result.output.toString())
            assertEquals(SmeditMutationPlanKind.ROOM_RESTORE, plan.kind)
            val preview = plan.roomRestore!!.states.single { it.stateId == state.id }
            assertEquals(300 + layer2.size, preview.changedBlocks)
            assertEquals(listOf(beam.plmId), preview.itemsRemoved.map { it.plmId })
            assertEquals(listOf(pickup), preview.itemsRestored)
            assertEquals(editedItems, access.roomItems(roomId)?.states)
            assertContentEquals(editedLayout, editor.workingLevelData)

            controller.approve(plan.id)
            val restored = editor.project.rooms.getValue(editor.project.roomKey(roomId))
            restored.states.zip(originalLevels).forEach { (target, original) ->
                assertContentEquals(original, editor.effectiveLevelDataForAi(restored, target, parser))
            }
            assertEquals(originalItems, access.roomItems(roomId)?.states)
            assertContentEquals(nativeLevel, editor.workingLevelData)
            assertEquals(listOf(nonPickup), restored.plmChanges)
            assertEquals(StateDataChange(musicTrack = 3), restored.stateDataChange)
            assertTrue(restored.levelResourceOperations.isEmpty() && restored.operations.isEmpty())
            assertTrue(restored.states.all { it.plmChanges.isEmpty() && it.operations.isEmpty() })
            val image = parser.copyRomData()
            val built = RomParser(image)
            ProjectRoomExporter(editor.project, built, image).exportRooms()
            val nativeStates = parser.parseRoomStatesWithData(roomId)
            built.parseRoomStatesWithData(roomId).zip(nativeStates).forEach { (output, original) ->
                assertContentEquals(parser.decompressLZ2(original.levelDataPtr), built.decompressLZ2(output.levelDataPtr))
                val originals = parser.parsePlmSet(original.plmSetPtr)
                val pickups = built.parsePlmSet(output.plmSetPtr).filter { RomParser.isItemPlm(it.id) || it.id == beam.plmId }
                assertEquals(originals.filter { RomParser.isItemPlm(it.id) }, pickups)
            }

            controller.undo()
            assertContentEquals(editedLayout, editor.workingLevelData)
            assertEquals(editedItems, access.roomItems(roomId)?.states)
            controller.redo()
            assertContentEquals(nativeLevel, editor.workingLevelData)
            assertEquals(originalItems, access.roomItems(roomId)?.states)
            assertEquals("no_changes", controller.plan("restore_room_defaults", args).errorCode())
        }
    }

    @Test
    fun `room reset scopes retain the other legacy edits and refuse a stale approval`() {
        val editor = editor()
        val parser = RomParser(roomTileTestRom())
        val roomId = 0x91F8
        val room = editor.project.getOrCreateRoom(roomId)
        val pickup = PlmChange("remove", 0xEEDB, 2, 3, 5)
        val edit = EditOperation("Legacy pickup and tile edit", edits = listOf(TileEdit(2, 3, 0x8003, 0x00FF)), plmRemoves = listOf(pickup))
        room.operations += edit
        room.plmChanges += pickup
        val controller = DesktopSmeditMutationController(editor, FakeWorkspace(), parser = { parser })
        editor.loadRoom(roomId, parser, assertNotNull(parser.readRoomHeader(roomId)))
        fun plan(content: String): SmeditMutationPlan {
            val planning = controller.plan("restore_room_defaults", buildJsonObject {
                put("room_id", "91F8")
                put("content", content)
            })
            return assertNotNull(planning.plan, planning.result.output.toString())
        }

        val singleState = controller.plan("restore_room_defaults", buildJsonObject {
            put("room_id", "91F8")
            put("content", "tiles")
            put("state_id", "state-1")
        })
        assertEquals("invalid_arguments", singleState.errorCode())
        val tiles = plan("tiles")
        val draft = controller.roomDraft(tiles.id, "state-1")
        assertEquals(1, draft.changes.terrainCount)
        assertEquals(0x00FF, levelWord(draft.before!!.data, 2, 3))
        assertEquals(0x8003, levelWord(draft.after.data, 2, 3))
        assertEquals(0x00FF, editor.readBlockWord(2, 3))
        assertTrue(room.states.isEmpty())
        room.stateDataChange = StateDataChange(musicTrack = 3)
        assertFailsWith<IllegalStateException> { controller.approve(tiles.id) }
        assertEquals(listOf(edit), room.operations)
        room.stateDataChange = null
        controller.approve(tiles.id)
        assertEquals(0x8003, editor.readBlockWord(2, 3))
        assertEquals(listOf(pickup), editor.project.rooms.getValue("91F8").plmChanges)
        controller.undo()
        assertTrue(editor.project.rooms.getValue("91F8").states.isEmpty())
        controller.redo()
        controller.undo()

        val items = plan("items")
        controller.approve(items.id)
        val result = editor.project.rooms.getValue("91F8")
        assertTrue(result.plmChanges.isEmpty())
        assertEquals(listOf(edit.copy(plmRemoves = emptyList())), result.operations)
        assertEquals(0x00FF, editor.readBlockWord(2, 3))
    }

    private fun enemyMutationTestRom(vararg actors: RomParser.EnemyEntry): ByteArray = objectSourceTestRom().also { rom ->
        fun word(pc: Int, value: Int) {
            rom[pc] = value.toByte()
            rom[pc + 1] = (value ushr 8).toByte()
        }
        for (stateDataPc in listOf(0x791F8 + 18, 0x79300)) {
            word(stateDataPc + 8, 0x8800)
            word(stateDataPc + 10, 0x8800)
        }
        SourceEnemyPopulation("test population", actors.toList(), 1).bytes().copyInto(rom, 0x108800)
        SourceEnemyGraphics(
            "test graphics",
            actors.distinctBy(RomParser.EnemyEntry::id).mapIndexed { index, actor ->
                RomParser.EnemyGfxEntry(actor.id, index + 1)
            },
        ).bytes()
            .copyInto(rom, 0x1A0800)
        actors.distinctBy(RomParser.EnemyEntry::id).forEach { actor ->
            val speciesPc = 0x100000 + (actor.id and 0x7FFF)
            word(speciesPc, 32)
            rom[speciesPc + 12] = 0xA2.toByte()
            word(speciesPc + 54, actor.id)
            rom[speciesPc + 56] = 0xAD.toByte()
        }
    }

    private fun RomParser.EnemyEntry.toTestEnemy(index: Int) = SmeditPlacedEnemy(
        index = index,
        enemyId = id,
        enemyIdHex = "0x%04X".format(id),
        name = RomParser.enemyName(id),
        x = x,
        y = y,
        initParam = initParam,
        initParamHex = "0x%04X".format(initParam),
        properties = properties,
        propertiesHex = "0x%04X".format(properties),
        extra1 = extra1,
        extra1Hex = "0x%04X".format(extra1),
        extra2 = extra2,
        extra2Hex = "0x%04X".format(extra2),
        extra3 = extra3,
        extra3Hex = "0x%04X".format(extra3),
    )

    private fun enemyEditArguments(enemy: SmeditPlacedEnemy, x: Int? = null) = buildJsonObject {
        put("operation", "update")
        put("room_id", "0x91F8")
        put("state_id", "state-1")
        put("enemy_index", enemy.index)
        put("expected_enemy_id", enemy.enemyId)
        put("expected_x", enemy.x)
        put("expected_y", enemy.y)
        put("expected_init_param", enemy.initParam)
        put("expected_properties", enemy.properties)
        put("expected_extra1", enemy.extra1)
        put("expected_extra2", enemy.extra2)
        put("expected_extra3", enemy.extra3)
        x?.let { put("x", it) }
    }

    private fun levelWord(data: ByteArray, x: Int, y: Int): Int {
        val offset = 2 + (y * 16 + x) * 2
        return (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun levelBts(data: ByteArray, x: Int, y: Int): Int {
        val layer1Size = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        return data[2 + layer1Size + y * 16 + x].toInt() and 0xFF
    }

    private fun bgr555Hex(color: Int): String {
        fun expand(value: Int) = (value * 255 + 15) / 31
        return "#%02X%02X%02X".format(
            expand(color and 31), expand((color ushr 5) and 31), expand((color ushr 10) and 31),
        )
    }

    private fun editor() = EditorState()

    private fun availableRoomPosition(
        parser: RomParser,
        editor: EditorState,
        area: Int,
        width: Int,
        height: Int,
    ): Pair<Int, Int> = requireNotNull(
        findAvailableRoomMapPosition(
            mapData = effectiveMinimapData(parser, editor.project, area),
            stationData = effectiveMapStationData(parser, editor.project, area),
            rooms = parser.roomCatalog.rooms.mapNotNull { parser.readRoomHeader(it.getRoomIdAsInt()) }
                .filter { it.area == area },
            width = width,
            height = height,
            preferredX = 0,
            preferredY = 0,
        ),
    ) { "Area $area has no empty ${width}x$height test footprint" }

    private fun installProjectMusicFixtures(editor: EditorState) {
        fun baseline(pitch: Int) = MusicNativeBaselineEdit(
            tempo = 36,
            channels = MutableList(8) { channel ->
                MusicChannelEdit(
                    notes = if (channel == 0) {
                        mutableListOf(MusicNoteEdit(0, 48, pitch, instrument = 2))
                    } else mutableListOf(),
                    commands = if (channel == 0) {
                        mutableListOf(MusicCommandEdit(0, 0xE7, listOf(36)))
                    } else mutableListOf(),
                )
            },
        )
        editor.project.musicTracks[MusicTrackEdit.key(0x03, 0x07)] =
            MusicTrackDefinition(0x03, 0x07, "AI Fixture A", baseline(0x90))
        editor.project.musicTracks[MusicTrackEdit.key(0x03, 0x08)] =
            MusicTrackDefinition(0x03, 0x08, "AI Fixture B", baseline(0x94))
    }

    private fun state(id: String, change: StateDataChange) = RoomStateEdits(
        id = id,
        condition = projectRoomStateCondition(ProjectRoomStateConditionKind.DEFAULT),
        resources = RoomStateResourceLinks("level", "fx", "enemies", "gfx", "scrolls", "plms", "bg", "xray"),
        stateDataChange = change,
    )

    private fun musicArguments(
        data: Int = 0x18,
        track: Int = 5,
        roomIds: List<String> = emptyList(),
        excludeAreas: List<String> = emptyList(),
        overwriteSpecialStateMusic: Boolean? = null,
        overwriteAudioSensitiveMusic: Boolean? = null,
    ) = buildJsonObject {
        put("music_data", data)
        put("music_track", track)
        if (roomIds.isNotEmpty()) put("room_ids", JsonArray(roomIds.map(::JsonPrimitive)))
        if (excludeAreas.isNotEmpty()) put("exclude_areas", JsonArray(excludeAreas.map(::JsonPrimitive)))
        overwriteSpecialStateMusic?.let { put("overwrite_special_state_music", it) }
        overwriteAudioSensitiveMusic?.let { put("overwrite_audio_sensitive_music", it) }
    }

    private fun stateFieldArguments(
        roomId: String = "91F8",
        stateId: String = "state-1",
        fields: Map<String, Int>,
        overwriteAudioSensitiveMusic: Boolean? = null,
    ) = buildJsonObject {
        put("room_id", roomId)
        put("state_id", stateId)
        put("update_fields", JsonArray(fields.keys.map(::JsonPrimitive)))
        fields.forEach { (field, value) -> put(field, value) }
        overwriteAudioSensitiveMusic?.let { put("overwrite_audio_sensitive_music", it) }
    }

    private fun stateConditionArguments(expectedArgument: Int, argument: Int) = buildJsonObject {
        put("room_id", "91F8")
        put("state_id", "state-1")
        put("expected_condition", buildJsonObject {
            put("kind", "EVENT_SET")
            put("argument", expectedArgument)
        })
        put("condition", buildJsonObject {
            put("kind", "EVENT_SET")
            put("argument", argument)
        })
    }

    private fun stateOrderArguments(expected: List<String>, replacement: List<String>) = buildJsonObject {
        put("room_id", "91F8")
        put("expected_state_ids", JsonArray(expected.map(::JsonPrimitive)))
        put("state_ids", JsonArray(replacement.map(::JsonPrimitive)))
    }

    private fun stateLifecycleAddArguments(
        stateField: String,
        expectedConditionField: String,
        argument: Int,
    ) = buildJsonObject {
        put("room_id", "91F8")
        put(stateField, "state-1")
        put("expected_state_ids", JsonArray(listOf("state-1", "state-2").map(::JsonPrimitive)))
        put(expectedConditionField, buildJsonObject {
            put("kind", "EVENT_SET")
            put("argument", 1)
        })
        put("condition", buildJsonObject {
            put("kind", "EVENT_SET")
            put("argument", argument)
        })
    }

    private fun stateLifecycleDeleteArguments(
        stateId: String,
        expectedArgument: Int?,
        expectedKind: String = "EVENT_SET",
        order: List<String> = listOf("state-1", "state-extra", "state-2"),
    ) = buildJsonObject {
        put("room_id", "91F8")
        put("state_id", stateId)
        put("expected_state_ids", JsonArray(order.map(::JsonPrimitive)))
        put("expected_condition", buildJsonObject {
            put("kind", expectedKind)
            expectedArgument?.let { put("argument", it) }
        })
    }

    private fun testRoomStateGraph(
        stateConditions: List<Pair<String, SmeditRoomStateCondition?>>,
        selectorSourceManaged: Boolean = false,
    ): SmeditRoomStateGraphDetails {
        val resources = SmeditRoomStateResourceLinks(
            "level", "effects", "enemies", "enemy-graphics", "scrolling", "objects", "background", "xray",
        )
        return SmeditRoomStateGraphDetails(
            roomId = "0x91F8",
            roomName = "Landing Site",
            area = "Crateria",
            selectorSourceManaged = selectorSourceManaged,
            structuralSourceManaged = selectorSourceManaged,
            states = stateConditions.mapIndexed { index, (id, condition) ->
                val default = condition?.kind == "DEFAULT"
                SmeditRoomStateGraphState(
                    id = id,
                    index = index,
                    sourceIndex = index,
                    summary = condition?.kind ?: "ASM predicate TestPredicate_$index",
                    defaultState = default,
                    editable = condition != null && !default,
                    condition = condition,
                    executablePredicate = "TestPredicate_$index".takeIf { condition == null },
                    resources = resources,
                )
            },
            sharedResources = emptyList(),
        )
    }

    private fun patchArguments(
        patch: String,
        enabled: Boolean? = null,
        values: Map<String, Int> = emptyMap(),
    ) = buildJsonObject {
        put("patch", patch)
        enabled?.let { put("enabled", it) }
        if (values.isNotEmpty()) put("values", JsonObject(values.mapValues { JsonPrimitive(it.value) }))
    }

    private fun fxArguments(
        liquidOptions: List<String> = listOf("bg_animate"),
        includeConditionalStates: Boolean,
        stateTargets: List<String> = emptyList(),
    ) = buildJsonObject {
        put(
            "update_fields",
            JsonArray(
                listOf("fx_type", "liquid_surface_start", "liquid_surface_new", "liquid_options")
                    .map(::JsonPrimitive),
            ),
        )
        put("room_ids", JsonArray(listOf(JsonPrimitive("91F8"))))
        put("only_if_fx_types", JsonArray(listOf(JsonPrimitive(0))))
        put("include_conditional_states", includeConditionalStates)
        put("fx_type", 2)
        put("liquid_surface_start", 0xFFFF)
        put("liquid_surface_new", 0xFFFF)
        put("liquid_options", JsonArray(liquidOptions.map(::JsonPrimitive)))
        if (stateTargets.isNotEmpty()) put("state_targets", JsonArray(stateTargets.map(::JsonPrimitive)))
    }

    private fun environmentalPatch() = SmPatch(
        id = "config_environmental_damage",
        name = "Environmental Damage",
        description = "Environmental rates",
        enabled = false,
        configType = EnvironmentalDamagePatch.CONFIG_TYPE,
    )

    private fun testRoomScrolls() = SmeditRoomScrollsDetails(
        roomId = "0x91F8",
        roomName = "Landing Site",
        widthScreens = 2,
        heightScreens = 2,
        sourceManaged = false,
        states = listOf("state-1", "state-2").mapIndexed { index, id ->
            SmeditRoomScrollState(
                id = id,
                index = index,
                condition = if (index == 0) "Event" else "Standard (default)",
                resourceId = "scrolls-1",
                cells = List(4) { cellIndex ->
                    SmeditRoomScrollCell(cellIndex % 2, cellIndex / 2, 0, "Red")
                },
            )
        },
    )

    private fun testRoomObjectsWithTrigger() = SmeditRoomObjectsDetails(
        roomId = "0x91F8",
        roomName = "Landing Site",
        widthBlocks = 16,
        heightBlocks = 16,
        widthScreens = 1,
        heightScreens = 1,
        sourceManaged = false,
        states = listOf("state-1", "state-2").mapIndexed { stateIndex, id ->
            SmeditRoomObjectState(
                id = id,
                index = stateIndex,
                condition = if (stateIndex == 0) "Event" else "Standard (default)",
                objects = listOf(
                    SmeditRoomObject(
                        index = 0,
                        plmId = 0xB703,
                        plmIdHex = "0xB703",
                        name = "Scroll trigger",
                        category = "scroll_trigger",
                        x = 4,
                        y = 6,
                        parameter = 0x9000,
                        parameterHex = "0x9000",
                        genericEditable = false,
                        mutationTool = "set_room_scroll_trigger_commands",
                        scrollCommands = listOf(SmeditScrollTriggerCommand(0, 0, 0, 1, "Blue")),
                    ),
                ),
            )
        },
    )

    private fun scrollTriggerMutationTestRom() = objectSourceTestRom().also { rom ->
        RomParser.serializePlmSet(listOf(RomParser.PlmEntry(0xB703, 4, 6, 0x9000)))
            .forEachIndexed { index, value -> rom[0x78000 + index] = value.toByte() }
        rom[0x79000] = 0
        rom[0x79001] = 1
        rom[0x79002] = 0x80.toByte()
    }

    private fun testRoomDoors(shared: Boolean = false) = SmeditRoomDoorsDetails(
        roomId = "0x91F8",
        roomName = "Landing Site",
        sourceManaged = false,
        doors = listOf(
            SmeditRoomDoor(
                index = 0,
                identity = 0,
                kind = "connection",
                editable = !shared,
                doorDefPointer = 0x9000,
                doorDefPointerHex = "0x9000",
                destinationRoomId = "0x91F8",
                destinationRoomName = "Landing Site",
                bitflag = 0,
                bitflagHex = "0x0000",
                direction = 0,
                directionName = "Right",
                closure = 0,
                closureName = "None",
                elevator = false,
                crossArea = false,
                doorCapCode = 0x0101,
                doorCapCodeHex = "0x0101",
                doorCapX = 1,
                doorCapY = 1,
                screenX = 0,
                screenY = 0,
                distanceFromDoor = 0x8000,
                distanceFromDoorHex = "0x8000",
                entryCode = 0,
                entryCodeHex = "0x0000",
                shared = shared,
                sharedConsumers = if (shared) listOf(
                    SmeditDoorConsumer("0x91F8", "Landing Site", 0),
                    SmeditDoorConsumer("0x9AD9", "Green Brinstar", 1),
                ) else emptyList(),
            ),
        ),
    )

    private fun doorEditArguments(distanceFromDoor: Int, index: Int = 0, pointer: Int = 0x9000) = buildJsonObject {
        put("room_id", "91F8")
        put("door_index", index)
        put("door_identity", index)
        put("expected_door_def_pointer", pointer)
        put("expected_destination_room_id", "91F8")
        put("expected_bitflag", 0)
        put("expected_door_cap_code", 0x0101)
        put("expected_screen_x", 0)
        put("expected_screen_y", 0)
        put("expected_distance_from_door", 0x8000)
        put("expected_entry_code", 0)
        put("distance_from_door", distanceFromDoor)
    }

    private fun doorMutationTestRom(): ByteArray = objectSourceTestRom().also { rom ->
        fun word(pc: Int, value: Int) {
            rom[pc] = value.toByte()
            rom[pc + 1] = (value ushr 8).toByte()
        }
        word(0x791F8 + 9, 0x8800)
        word(0x78800, 0x9000)
        word(0x78802, 0)
        val door = 0x19000
        word(door, 0x91F8)
        word(door + 2, 0)
        word(door + 4, 0x0101)
        word(door + 8, 0x8000)
        word(door + 10, 0)
    }

    private fun SmeditMutationPlanningResult.errorCode(): String =
        result.output.getValue("error").jsonObject.getValue("code").jsonPrimitive.content

    private class FakeWorkspace(
        var mutationRevisionValue: String? = null,
        private val distinctMusicRoomIds: Set<Int> = emptySet(),
        includeTourianRoom: Boolean = false,
        private val unreadableItemRoomIds: Set<Int> = emptySet(),
        private val roomAreaOverrides: Map<Int, String> = emptyMap(),
        private val roomStateGraphsByRoom: Map<Int, SmeditRoomStateGraphDetails> = emptyMap(),
        private val roomRuntimesByRoom: Map<Int, SmeditRoomRuntimeDetails> = emptyMap(),
        private val placedItemsByRoom: Map<Int, List<SmeditPlacedItem>> = emptyMap(),
        private val roomObjectsByRoom: Map<Int, SmeditRoomObjectsDetails> = emptyMap(),
        private val placedEnemiesByRoom: Map<Int, List<SmeditPlacedEnemy>> = emptyMap(),
        private val roomScrollsByRoom: Map<Int, SmeditRoomScrollsDetails> = emptyMap(),
        private val roomDoorsByRoom: Map<Int, SmeditRoomDoorsDetails> = emptyMap(),
    ) : SmeditWorkspaceAccess {
        private val roomList = buildList {
            add(SmeditRoomSummary("0x91F8", "Landing Site", area = roomAreaOverrides[0x91F8] ?: "Crateria"))
            add(SmeditRoomSummary("0x9AD9", "Green Brinstar", area = roomAreaOverrides[0x9AD9] ?: "Brinstar"))
            add(SmeditRoomSummary("0xDF45", "Ceres Elevator", area = roomAreaOverrides[0xDF45] ?: "Ceres"))
            if (includeTourianRoom) add(SmeditRoomSummary("0xDCB1", "Baby Metroid Room", area = "Tourian"))
        }
        private val stateCounts = buildMap {
            put(0x91F8, 2)
            put(0x9AD9, 3)
            put(0xDF45, 4)
            if (includeTourianRoom) put(0xDCB1, 2)
        }

        override fun mutationRevision(): String? = mutationRevisionValue
        override fun workspaceSummary() = SmeditWorkspaceSummary(projectLoaded = true, roomCount = roomList.size)
        override fun rooms() = roomList
        override fun room(roomId: Int) = stateCounts[roomId]?.let { count ->
            SmeditRoomDetails(
                id = "0x${roomId.toString(16).uppercase()}",
                name = roomList.single { it.id.endsWith(roomId.toString(16), ignoreCase = true) }.name,
                handle = "room-$roomId",
                area = roomList.single { it.id.endsWith(roomId.toString(16), ignoreCase = true) }.area!!,
                areaIndex = 0,
                mapX = 0,
                mapY = 0,
                widthScreens = 1,
                heightScreens = 1,
                tileset = 0,
                musicData = 0,
                musicTrack = 0,
                stateCount = count,
                projectStateEditCount = 0,
                edited = false,
                projectOwned = false,
                sourceStateMusic = List(count) { index ->
                    SmeditRoomMusicState(
                        index = index,
                        condition = if (index == count - 1) "Standard (default)" else "State $index",
                        musicData = if (roomId in distinctMusicRoomIds && index == 0) 0x24 else 0,
                        musicTrack = if (roomId in distinctMusicRoomIds && index == 0) 3 else 0,
                    )
                },
                hasDistinctSourceMusic = roomId in distinctMusicRoomIds,
                states = List(count) { index ->
                    SmeditRoomStateDetails(
                        id = "state-${index + 1}",
                        index = index,
                        sourceIndex = index,
                        condition = if (index == count - 1) "Standard (default)" else "State $index",
                        conditionKind = if (index == count - 1) "DEFAULT" else "EVENT_SET",
                        defaultState = index == count - 1,
                        readable = true,
                        projectEdited = false,
                        projectFxEdited = false,
                        fxSourceManaged = false,
                        tileset = 0,
                        musicData = if (roomId in distinctMusicRoomIds && index == 0) 0x24 else 0,
                        musicTrack = if (roomId in distinctMusicRoomIds && index == 0) 3 else 0,
                        bgScrolling = 0,
                    )
                },
            )
        }
        override fun roomStateGraph(roomId: Int): SmeditRoomStateGraphDetails? =
            roomStateGraphsByRoom[roomId] ?: room(roomId)?.let { details ->
                val resources = SmeditRoomStateResourceLinks(
                    "level", "effects", "enemies", "enemy-graphics", "scrolling", "objects", "background", "xray",
                )
                SmeditRoomStateGraphDetails(
                    roomId = details.id,
                    roomName = details.name,
                    area = details.area,
                    selectorSourceManaged = false,
                    structuralSourceManaged = false,
                    states = details.states.map { state ->
                        SmeditRoomStateGraphState(
                            id = state.id,
                            index = state.index,
                            sourceIndex = state.sourceIndex,
                            summary = state.condition,
                            defaultState = state.defaultState,
                            editable = !state.defaultState,
                            condition = SmeditRoomStateCondition(
                                kind = if (state.defaultState) "DEFAULT" else "EVENT_SET",
                                argument = if (state.defaultState) null else state.index + 1,
                            ),
                            resources = resources,
                        )
                    },
                    sharedResources = emptyList(),
                )
            }
        override fun roomRuntime(roomId: Int): SmeditRoomRuntimeDetails? = roomRuntimesByRoom[roomId]
        override fun patches() = emptyList<SmeditPatchSummary>()
        override fun patch(identifier: String): SmeditPatchDetails? = null
        override fun palettes() = listOf(
            SmeditPaletteSummary(
                id = "sprite:boss_kraid_health_bg",
                name = "Kraid (health stages · BG)",
                kind = "sprite",
                category = "bosses",
                description = "Kraid BG2 palettes",
                colorCount = 160,
                rowCount = 10,
                editable = true,
                sourceManaged = false,
                modified = false,
            ),
            SmeditPaletteSummary(
                id = "sprite:boss_kraid_health_oam",
                name = "Kraid (health stages · OAM)",
                kind = "sprite",
                category = "bosses",
                description = "Kraid OAM palettes",
                colorCount = 144,
                rowCount = 9,
                editable = true,
                sourceManaged = false,
                modified = false,
            ),
            SmeditPaletteSummary(
                id = "sprite:boss_phantoon",
                name = "Phantoon",
                kind = "sprite",
                category = "bosses",
                description = "Phantoon base palettes",
                colorCount = 32,
                rowCount = 2,
                editable = true,
                sourceManaged = false,
                modified = false,
                relatedPaletteIds = listOf("sprite:boss_phantoon_health"),
            ),
            SmeditPaletteSummary(
                id = "sprite:boss_phantoon_health",
                name = "Phantoon (health stages)",
                kind = "sprite",
                category = "bosses",
                description = "Phantoon runtime health palettes",
                colorCount = 128,
                rowCount = 8,
                editable = true,
                sourceManaged = false,
                modified = false,
                relatedPaletteIds = listOf("sprite:boss_phantoon"),
            ),
        )
        override fun palette(identifier: String): SmeditPaletteDetails? = palettes().singleOrNull {
            it.id == identifier
        }?.let { summary ->
            SmeditPaletteDetails(
                id = summary.id,
                name = summary.name,
                kind = summary.kind,
                category = summary.category,
                description = summary.description,
                colorCount = summary.colorCount,
                rowCount = summary.rowCount,
                editable = true,
                sourceManaged = false,
                modified = false,
                relatedPaletteIds = summary.relatedPaletteIds,
                colorsBgr555 = List(summary.colorCount) { 0 },
                colorsRgbHex = List(summary.colorCount) { "#000000" },
            )
        }
        override fun itemTypes() = listOf(SmeditItemType("Missile", "Visible", 0xEEDB, "0xEEDB"))
        override fun roomItems(roomId: Int): SmeditRoomItemsDetails? {
            if (roomId in unreadableItemRoomIds) return null
            val room = room(roomId) ?: return null
            return SmeditRoomItemsDetails(
                roomId = room.id,
                roomName = room.name,
                widthBlocks = room.widthScreens * 16,
                heightBlocks = room.heightScreens * 16,
                sourceManaged = false,
                states = room.states.map { state ->
                    SmeditRoomItemState(state.id, state.index, state.condition, placedItemsByRoom[roomId].orEmpty())
                },
            )
        }
        override fun roomObjects(roomId: Int): SmeditRoomObjectsDetails? = roomObjectsByRoom[roomId] ?: room(roomId)?.let { room ->
            SmeditRoomObjectsDetails(
                roomId = room.id,
                roomName = room.name,
                widthBlocks = room.widthScreens * 16,
                heightBlocks = room.heightScreens * 16,
                widthScreens = room.widthScreens,
                heightScreens = room.heightScreens,
                sourceManaged = false,
                states = room.states.map { state ->
                    SmeditRoomObjectState(state.id, state.index, state.condition, emptyList())
                },
            )
        }
        override fun roomEnemies(roomId: Int): SmeditRoomEnemiesDetails? {
            val room = room(roomId) ?: return null
            val enemies = placedEnemiesByRoom[roomId].orEmpty()
            return SmeditRoomEnemiesDetails(
                roomId = room.id,
                roomName = room.name,
                widthPixels = room.widthScreens * 256,
                heightPixels = room.heightScreens * 256,
                sourceManaged = false,
                states = room.states.map { state ->
                    SmeditRoomEnemyState(
                        id = state.id,
                        index = state.index,
                        condition = state.condition,
                        killCount = enemies.size,
                        enemies = enemies,
                        graphics = enemies.distinctBy(SmeditPlacedEnemy::enemyId).map { enemy ->
                            SmeditEnemyGraphicsEntry(
                                enemyId = enemy.enemyId,
                                enemyIdHex = enemy.enemyIdHex,
                                name = enemy.name,
                                vramDestination = 1,
                                vramDestinationHex = "0x0001",
                                paletteOffset = 1,
                            )
                        },
                    )
                },
            )
        }
        override fun roomScrolls(roomId: Int): SmeditRoomScrollsDetails? = roomScrollsByRoom[roomId]
        override fun roomDoors(roomId: Int): SmeditRoomDoorsDetails? = roomDoorsByRoom[roomId]
        override fun editorSettings() = SmeditEditorSettingsSummary(
            theme = "DARK",
            fontSize = "MEDIUM",
            emulatorBackend = "libretro",
            emulatorFollowLiveRoom = true,
            roomSidebarTab = "TILESET",
            roomItemNamesVisible = true,
            roomMetaNamesVisible = true,
            roomEnemyNamesVisible = true,
        )
        override fun searchAsm(query: String, limit: Int) = emptyList<SmeditAsmSearchMatch>()
    }
}

internal fun roomTileTestRom(): ByteArray = objectSourceTestRom().also { rom ->
    val header = 0x791F8
    rom[header + 4] = 1
    rom[header + 5] = 1
    val level = ByteArray(2 + 16 * 16 * 3)
    level[0] = 0x00
    level[1] = 0x02
    repeat(16 * 16) { index ->
        val offset = 2 + index * 2
        level[offset] = 0x03
        level[offset + 1] = 0x80.toByte()
    }
    val compressed = LZ5Compressor.compress(level)
    compressed.copyInto(rom, 0x100000)
    fun long(pc: Int, value: Int) {
        rom[pc] = value.toByte()
        rom[pc + 1] = (value ushr 8).toByte()
        rom[pc + 2] = (value ushr 16).toByte()
    }
    long(0x7920A, 0xA08000)
    long(0x79300, 0xA08000)
}
