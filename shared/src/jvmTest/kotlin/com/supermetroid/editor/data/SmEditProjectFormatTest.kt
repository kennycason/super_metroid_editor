package com.supermetroid.editor.data

import kotlinx.serialization.json.*
import kotlin.test.*

class SmEditProjectFormatTest {
    private fun minimal() = buildJsonObject {
        put("projectFormat", SmEditProject.PROJECT_FORMAT)
        put("projectFormatVersion", SmEditProject.CURRENT_PROJECT_FORMAT_VERSION)
        put("projectId", "format-test")
        put("romPath", "base.smc")
    }

    @Test fun `current envelope is explicit even with a serializer that omits default values`() {
        val project = SmEditProject("base.smc")
        val encoded = Json.encodeToString(SmEditProject.serializer(), project)
        assertContains(encoded, "\"projectFormat\":\"smedit-project\"")
        assertContains(encoded, "\"projectFormatVersion\":1")
        assertEquals(project, SmEditProjectFormat.decode(encoded))
        assertEquals(project.projectId, SmEditProjectFormat.decode(SmEditProjectFormat.encode(project)).projectId)
        assertNotEquals(project.projectId, SmEditProject("base.smc").projectId)
        assertTrue(project.projectId.matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")))
    }

    @Test fun `optional domain values default normally without a legacy upgrade layer`() {
        val project = SmEditProjectFormat.decode(minimal().toString())
        assertTrue(project.rooms.isEmpty()); assertTrue(project.newRooms.isEmpty())
        assertFalse(project.asmWorkspace.enabled)
        assertEquals(ProjectRomBuildMode.PATCHED_ROM, project.asmWorkspace.buildMode)
        assertFalse(project.asmWorkspace.expandRomTo4MiB)
        assertEquals(PatchSortOrder.NAME_ASCENDING, project.generalSettings.patchBrowser.sortOrder)
        assertEquals(project, SmEditProjectFormat.decode(SmEditProjectFormat.encode(project)))
    }

    @Test fun `loading an older save station deletion repairs the spawn and its undo history`() {
        val project = SmEditProject("base.smc")
        val room = project.getOrCreateRoom(0xDE23)
        val active = SaveStationSpawnChange(5, 0, room.roomId, 0xAABC, 0, 0, 0x98, 0xFFE0)
        val legacyClear = active.copy(clearSlot = true)
        room.saveStationSpawns += legacyClear
        room.operations += EditOperation(
            description = "Remove save station",
            plmHistory = RoomPlmHistory(
                stateId = null,
                before = RoomPlmHistorySnapshot(saveSpawns = listOf(active)),
                after = RoomPlmHistorySnapshot(saveSpawns = listOf(legacyClear)),
            ),
        )

        val reopened = SmEditProjectFormat.decode(SmEditProjectFormat.encode(project))
        val reopenedRoom = reopened.rooms.getValue("DE23")
        val history = assertNotNull(reopenedRoom.operations.single().plmHistory)
        assertEquals(listOf(SaveStationSpawnChange.cleared(5, 0)), reopenedRoom.saveStationSpawns)
        assertEquals(reopenedRoom.saveStationSpawns, history.after.saveSpawns)
        assertEquals(listOf(active), history.before.saveSpawns)
        assertEquals(reopened, SmEditProjectFormat.decode(SmEditProjectFormat.encode(reopened)))
    }

    @Test fun `managed intro scene text images and playback settings round trip`() {
        val project = SmEditProject("base.smc")
        project.introSequence.scenes.single().apply {
            name = "Opening"
            text = "A FRIEND ARRIVES."
            imagePngBase64 = "iVBORw0KGgo="
            imageFileName = "opening.png"
            imageSha256 = "abc123"
            imageSource = IntroImageSource.UPLOADED_PNG
            imageFrame = 3
            layout = IntroSceneLayout.TEXT_PANEL_BOTTOM
            imageFit = IntroImageFit.COVER
            advanceMode = IntroAdvanceMode.EITHER
            durationFrames = 420
            postRevealInputDelayFrames = 60
            vignetteTiming = IntroVignetteTiming.UNIFORM
            transition = IntroTransition.CUT
        }

        val reopened = SmEditProjectFormat.decode(SmEditProjectFormat.encode(project))

        assertEquals(project.introSequence, reopened.introSequence)
    }

    @Test fun `debugger watches round trip while older projects default to none`() {
        val project = SmEditProject("base.smc")
        project.asmWorkspace.debugWatches += ProjectAsmDebugWatch(
            name = "Energy",
            expression = "Energy",
            resolvedAddress = 0x7E09C2,
            widthBytes = 2,
        )

        val reopened = SmEditProjectFormat.decode(SmEditProjectFormat.encode(project))

        assertEquals(project.asmWorkspace.debugWatches, reopened.asmWorkspace.debugWatches)
        assertTrue(SmEditProjectFormat.decode(minimal().toString()).asmWorkspace.debugWatches.isEmpty())
    }

    @Test fun `credits groups and ASM source ownership round trip deeply`() {
        val project = SmEditProject("base.smc")
        project.creditsGroups += ProjectCreditsGroup(
            header = "SMEDIT TEAM",
            names = mutableListOf("SAMUS ARAN", "BABY METROID"),
        )
        project.asmWorkspace.creditsSourceVersion = 1

        val reopened = SmEditProjectFormat.decode(SmEditProjectFormat.encode(project))

        assertEquals(project.creditsGroups, reopened.creditsGroups)
        assertEquals(1, reopened.asmWorkspace.creditsSourceVersion)
        reopened.creditsGroups.single().names += "RIDLEY"
        assertEquals(2, project.creditsGroups.single().names.size, "Nested names must not alias after decoding")
        assertEquals(0, SmEditProjectFormat.decode(minimal().toString()).asmWorkspace.creditsSourceVersion)
    }

    @Test fun `source image provenance round trips and older projects default to none`() {
        val project = SmEditProject("base.smc")
        project.sourceImages["native-source:9580D8"] = ProjectSourceImageReference(
            relativePath = "data/source-images/native-source_9580d8/" + "a".repeat(64) + ".png",
            originalFileName = "title-logo-source.png",
            sha256 = "a".repeat(64),
            byteSize = 8192,
        )

        val reopened = SmEditProjectFormat.decode(SmEditProjectFormat.encode(project))

        assertEquals(project.sourceImages, reopened.sourceImages)
        assertTrue(SmEditProjectFormat.decode(minimal().toString()).sourceImages.isEmpty())
    }

    @Test fun `unsafe source image provenance is rejected`() {
        val project = SmEditProject("base.smc")
        project.sourceImages["title"] = ProjectSourceImageReference(
            relativePath = "../../outside.png",
            originalFileName = "outside.png",
            sha256 = "a".repeat(64),
            byteSize = 1,
        )

        assertFailsWith<IllegalArgumentException> { SmEditProjectFormat.encode(project) }
    }

    @Test fun `missing old future malformed and wrong format headers are rejected before their contents`() {
        val header = minimal()
        val bad = listOf(JsonPrimitive(0), JsonPrimitive(2), JsonPrimitive(21), JsonPrimitive("1"), JsonNull, JsonPrimitive(true), JsonPrimitive(1.5))
        bad.forEach { version ->
            val text = JsonObject(header + ("projectFormatVersion" to version) + ("rooms" to JsonPrimitive("invalid"))).toString()
            assertContains(assertFailsWith<IllegalArgumentException> { SmEditProjectFormat.decode(text) }.message.orEmpty(), "Unsupported project format")
        }
        for (key in listOf("projectFormat", "projectFormatVersion")) {
            assertFailsWith<IllegalArgumentException> { SmEditProjectFormat.decode(JsonObject(header - key).toString()) }
        }
        assertFailsWith<IllegalArgumentException> { SmEditProjectFormat.decode("""{"romPath":"base.smc"}""") }
        assertFailsWith<IllegalArgumentException> { SmEditProjectFormat.decode(JsonObject(header + ("projectFormat" to JsonPrimitive("other"))).toString()) }
    }

    @Test fun `unknown fields and invalid enums are errors rather than silently discarded authoring data`() {
        assertFails { SmEditProjectFormat.decode(JsonObject(minimal() + ("unknown" to JsonPrimitive(1))).toString()) }
        assertFails { SmEditProjectFormat.decode(JsonObject(minimal() + ("asmWorkspace" to buildJsonObject {
            put("enabled", true); put("buildMode", "FUTURE_ASM_MODE")
        })).toString()) }
        assertFails { SmEditProjectFormat.decode(JsonObject(minimal() + ("asmWorkspace" to buildJsonObject {
            put("enabled", JsonNull)
        })).toString()) }
        assertFails { SmEditProjectFormat.decode(JsonObject(minimal() + ("rooms" to buildJsonObject {
            put("91F8", buildJsonObject { put("roomId", 0x91F8); put("unknownResourceOwner", 1) })
        })).toString()) }
        assertFails { SmEditProjectFormat.decode(JsonObject(minimal() - "projectId").toString()) }
        for (key in listOf("projectId", "romPath")) {
            assertFails { SmEditProjectFormat.decode(JsonObject(minimal() + (key to JsonPrimitive(7))).toString()) }
            assertFails { SmEditProjectFormat.decode(JsonObject(minimal() + (key to JsonNull)).toString()) }
        }
        assertFailsWith<IllegalArgumentException> { SmEditProjectFormat.decode(JsonObject(minimal() + ("projectId" to JsonPrimitive(""))).toString()) }
        assertFailsWith<IllegalArgumentException> { SmEditProjectFormat.encode(SmEditProject("base.smc", projectId = "")) }
        assertFailsWith<IllegalArgumentException> { SmEditProjectFormat.encode(SmEditProject("base.smc", projectFormatVersion = 21)) }
    }
}
