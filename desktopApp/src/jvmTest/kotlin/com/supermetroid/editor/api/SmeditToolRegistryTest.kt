package com.supermetroid.editor.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.supermetroid.editor.rom.RoomConnection
import com.supermetroid.editor.rom.RoomConnectionGraph
import com.supermetroid.editor.rom.RoomConnectionNode

class SmeditToolRegistryTest {
    private val access = FakeWorkspaceAccess()
    private val registry = SmeditToolRegistry(access)

    @Test fun `connection inspection validates ids and limits and returns a bounded directed route`() {
        val result = registry.execute("inspect_room_connections", Json.parseToJsonElement(
            """{"room_id":"${'$'}91F8","destination_room_id":"0x9E52","limit":1}""",
        ).jsonObject)
        assertFalse(result.isError, result.outputJson())
        assertEquals(Triple(0x91F8, 0x9E52, 1), access.lastConnectionsRequest)
        val data = result.output.getValue("data").jsonObject
        assertEquals("0x91F8", data.getValue("roomId").jsonPrimitive.content)
        assertEquals("found", data.getValue("route").jsonObject.getValue("status").jsonPrimitive.content)
        assertEquals(2, data.getValue("route").jsonObject.getValue("stepCount").jsonPrimitive.content.toInt())
        assertEquals(1, data.getValue("route").jsonObject.getValue("steps").jsonArray.size)
        assertEquals(SmeditToolEffect.READ_ONLY, registry.definition("inspect_room_connections")!!.effect)
        for ((payload, code) in listOf(
            """{"room_id":"nope"}""" to "invalid_room_id",
            """{"room_id":"91F8","destination_room_id":null}""" to "invalid_room_id",
            """{"room_id":"91F8","destination_room_id":"0x10000"}""" to "invalid_room_id",
            """{"room_id":"91F8","limit":101}""" to "invalid_arguments",
            """{"room_id":"91F8","limit":1.5}""" to "invalid_arguments",
            """{"room_id":"FFFF"}""" to "room_connections_unavailable",
        )) {
            val invalid = registry.execute("inspect_room_connections", Json.parseToJsonElement(payload).jsonObject)
            assertTrue(invalid.isError, payload)
            assertEquals(code, invalid.errorCode(), payload)
        }
    }

    @Test
    fun `all tool definitions fit within the provider request budget`() = kotlinx.coroutines.runBlocking<Unit> {
        var toolBytes = 0
        val transport = com.supermetroid.editor.ai.AiHttpTransport { _, _, _, body ->
            val payload = Json.parseToJsonElement(checkNotNull(body)).jsonObject
            toolBytes = payload.getValue("tools").toString().toByteArray().size
            com.supermetroid.editor.ai.AiHttpResponse(200, """{"id":"test","output_text":"ok"}""")
        }
        com.supermetroid.editor.ai.OpenAiProvider(transport, "https://example.invalid/v1").createResponse(
            apiKey = "dummy", modelId = "test", prompt = "hello", toolDefinitions = registry.definitions,
        )
        println("Serialized tools: $toolBytes UTF-8 bytes")
        assertTrue(toolBytes in 1..100_000, "Unexpected tool payload size $toolBytes")
    }

    @Test
    fun `condition tools share a bounded size recursive schema with local references`() {
        val definitions = registry.definitions.filter { "\$defs" in it.inputSchema }
        assertEquals(5, definitions.size)
        definitions.forEach { tool ->
            val schema = tool.inputSchema
            val definition = schema.getValue("\$defs").jsonObject.getValue("roomCondition").jsonObject
            val properties = definition.getValue("properties").jsonObject
            val child = properties.getValue("children").jsonObject.getValue("items").jsonObject
            assertEquals("#/\$defs/roomCondition", child.getValue("\$ref").jsonPrimitive.content)
            assertTrue("source_door" in properties)
            assertTrue(schema.toString().length < 5000, tool.name)
        }
    }

    @Test
    fun `registry publishes transport neutral read and approval backed mutation schemas`() {
        assertEquals(
            setOf(
                "get_workspace_summary", "list_rooms", "get_room", "inspect_room_runtime", "get_room_state_graph", "list_patches", "get_patch",
                "list_room_fx", "get_editor_settings", "search_docs", "read_doc", "search_asm",
                "list_project_files", "search_project_files", "read_project_file", "list_asm_files", "read_asm_file",
                "list_asm_modules", "read_asm_module", "write_asm_module", "copy_asm_module",
                "get_project_changes", "validate_project", "find_resource_usages",
                "list_palettes", "get_palette", "list_item_types", "list_room_items", "list_room_objects", "list_room_enemies", "list_room_scrolls", "list_room_doors", "inspect_room_connections",
                "explain_room_build", "explain_tile_build", "inspect_room_tiles", "find_room_tiles", "get_tileset_metatile",
                "list_music_tracks", "get_music_track", "get_music_instruments",
                "inspect_music_bank", "list_sound_presets", "apply_sound_preset", "create_music_sample", "preview_music_change",
                "create_room", "clone_room", "set_room_music", "set_room_state_fields", "set_room_state_condition", "add_room_state", "duplicate_room_state", "delete_room_state", "reorder_room_states",
                "configure_patch", "set_room_fx", "set_palette_colors", "place_item", "edit_room_item",
                "add_room_object", "edit_room_object", "set_room_scroll_trigger_commands",
                "add_room_enemy", "edit_room_enemy", "set_room_scrolls", "edit_room_door", "set_room_tiles", "restore_room_defaults",
                "clone_music_track", "rename_music_track", "replace_music_track", "edit_music_track", "edit_music_instruments",
            ),
            registry.definitions.mapTo(mutableSetOf(), SmeditToolDefinition::name),
        )
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("set_room_music")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("create_room")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("clone_room")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("set_room_state_fields")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("set_room_state_condition")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("add_room_state")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("duplicate_room_state")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("delete_room_state")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("reorder_room_states")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("configure_patch")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("set_room_fx")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("set_palette_colors")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("place_item")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("edit_room_item")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("add_room_object")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("edit_room_object")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("set_room_scroll_trigger_commands")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("add_room_enemy")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("edit_room_enemy")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("set_room_scrolls")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("edit_room_door")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("set_room_tiles")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("restore_room_defaults")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("clone_music_track")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("rename_music_track")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("replace_music_track")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("edit_music_track")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("write_asm_module")?.effect)
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("copy_asm_module")?.effect)
        val masterVolume = registry.definition("edit_music_track")!!.inputSchema
            .getValue("properties").jsonObject.getValue("master_volume").jsonObject
        assertEquals(JsonPrimitive(0), masterVolume.getValue("minimum"))
        assertEquals(JsonPrimitive(255), masterVolume.getValue("maximum"))
        assertEquals(SmeditToolEffect.MUTATION, registry.definition("edit_music_instruments")?.effect)
        assertTrue(
            "tuning_mode" in registry.definition("edit_music_instruments")!!.inputSchema
                .getValue("properties").jsonObject.getValue("instrument_edits").jsonObject
                .getValue("items").jsonObject.getValue("properties").jsonObject,
        )
        assertTrue(registry.definition("set_room_tiles")!!.description.contains("lossless donor-tile copy"))
        assertTrue(
            registry.definition("set_room_tiles")!!.inputSchema.getValue("properties").jsonObject
                .getValue("tile_edits").jsonObject.getValue("description").jsonPrimitive.content
                .contains("Exact-copy mode"),
        )
        assertEquals(
            listOf("update_fields"),
            registry.definition("set_room_fx")!!.inputSchema.getValue("required").jsonArray
                .map { it.jsonPrimitive.content },
        )
        assertTrue(
            "overwrite_audio_sensitive_music" in registry.definition("set_room_music")!!
                .inputSchema.getValue("properties").jsonObject,
        )
        assertEquals(
            listOf("room_id", "state_id", "update_fields"),
            registry.definition("set_room_state_fields")!!.inputSchema.getValue("required").jsonArray
                .map { it.jsonPrimitive.content },
        )
        assertEquals(
            setOf("palette_edits"),
            registry.definition("set_palette_colors")!!.inputSchema
                .getValue("properties").jsonObject.keys,
        )
        assertEquals(
            listOf("palette_edits"),
            registry.definition("set_palette_colors")!!.inputSchema
                .getValue("required").jsonArray.map { it.jsonPrimitive.content },
        )
        assertTrue(
            registry.definitions.filterNot {
                it.name in setOf(
                    "create_room", "clone_room", "set_room_music", "set_room_state_fields", "set_room_state_condition", "add_room_state", "duplicate_room_state", "delete_room_state", "reorder_room_states",
                    "configure_patch", "set_room_fx", "set_palette_colors",
                    "place_item", "edit_room_item", "add_room_object", "edit_room_object", "set_room_scroll_trigger_commands",
                    "add_room_enemy", "edit_room_enemy", "set_room_scrolls", "edit_room_door", "set_room_tiles", "restore_room_defaults", "clone_music_track", "rename_music_track", "replace_music_track", "edit_music_track",
                    "edit_music_instruments", "apply_sound_preset", "create_music_sample", "write_asm_module", "copy_asm_module",
                )
            }
                .all { it.effect == SmeditToolEffect.READ_ONLY },
        )
        registry.definitions.forEach { definition ->
            assertEquals("object", definition.inputSchema.getValue("type").jsonPrimitive.content)
            assertFalse(definition.inputSchema.getValue("additionalProperties").jsonPrimitive.content.toBoolean())
        }
        val directMutation = registry.execute("set_room_music", buildJsonObject {
            put("music_data", 0x18)
            put("music_track", 5)
        })
        assertTrue(directMutation.isError)
        assertEquals("approval_required", directMutation.errorCode())
    }

    @Test
    fun `patch details expose canonical configuration fields`() {
        val result = registry.execute("get_patch", buildJsonObject { put("patch", "environmental_damage") })

        assertFalse(result.isError)
        val data = result.output.getValue("data").jsonObject
        assertEquals("config_environmental_damage", data.getValue("id").jsonPrimitive.content)
        assertEquals("heat_per_second", data.getValue("configFields").jsonArray.first().jsonObject.getValue("key").jsonPrimitive.content)
    }

    @Test
    fun `room tools normalize ids filter names and cap results`() {
        val listed = registry.execute("list_rooms", buildJsonObject {
            put("query", "brinstar")
            put("limit", 1)
        })
        assertFalse(listed.isError)
        val listedData = listed.output.getValue("data").jsonArray
        assertEquals(1, listedData.size)
        assertEquals("Green Brinstar", listedData.single().jsonObject.getValue("name").jsonPrimitive.content)

        val detail = registry.execute("get_room", buildJsonObject { put("room_id", "\$91f8") })
        assertFalse(detail.isError)
        assertEquals("0x91F8", detail.output.getValue("data").jsonObject.getValue("id").jsonPrimitive.content)
        assertEquals(
            2,
            detail.output.getValue("data").jsonObject.getValue("sourceStateMusic").jsonArray.size,
        )
        assertTrue(
            detail.output.getValue("data").jsonObject.getValue("hasDistinctSourceMusic").jsonPrimitive.content.toBoolean(),
        )
        assertEquals(
            "bg_animate",
            detail.output.getValue("data").jsonObject.getValue("states").jsonArray.single().jsonObject
                .getValue("fxEntries").jsonArray.single().jsonObject.getValue("liquidOptions").jsonArray.single().jsonPrimitive.content,
        )

        val fx = registry.execute("list_room_fx", buildJsonObject {
            put("areas", kotlinx.serialization.json.buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("Crateria")) })
        })
        assertFalse(fx.isError)
        assertEquals(1, fx.output.getValue("data").jsonArray.size)

        val invalid = registry.execute("get_room", buildJsonObject { put("room_id", "not-a-room") })
        assertTrue(invalid.isError)
        assertEquals("invalid_room_id", invalid.errorCode())
    }

    @Test
    fun `state graph exposes copyable typed trees order and shared resources`() {
        val result = registry.execute("get_room_state_graph", buildJsonObject { put("room_id", "91F8") })

        assertFalse(result.isError)
        val graph = result.output.getValue("data").jsonObject
        assertEquals(listOf("state-1", "state-2"), graph.getValue("states").jsonArray.map {
            it.jsonObject.getValue("id").jsonPrimitive.content
        })
        val conditional = graph.getValue("states").jsonArray.first().jsonObject
        val condition = conditional.getValue("condition").jsonObject
        assertEquals("ALL_OF", condition.getValue("kind").jsonPrimitive.content)
        assertFalse("argumentKind" in condition)
        assertFalse("routineCode" in condition)
        assertFalse("sourceDoor" in condition)
        val incomingDoor = condition.getValue("children").jsonArray.last().jsonObject
            .getValue("source_door").jsonObject
        assertEquals("0x91F8", incomingDoor.getValue("room_id").jsonPrimitive.content)
        assertFalse("project_room_id" in incomingDoor)
        val group = graph.getValue("sharedResources").jsonArray.single().jsonObject
        assertEquals("level", group.getValue("kind").jsonPrimitive.content)
        assertEquals(listOf("state-1", "state-2"), group.getValue("stateIds").jsonArray.map {
            it.jsonPrimitive.content
        })
    }

    @Test
    fun `runtime inspection joins state resources and actionable problems`() {
        val result = registry.execute("inspect_room_runtime", buildJsonObject { put("room_id", "91F8") })

        assertFalse(result.isError)
        val runtime = result.output.getValue("data").jsonObject
        val state = runtime.getValue("states").jsonArray.single().jsonObject
        assertEquals("state-1", state.getValue("id").jsonPrimitive.content)
        assertEquals(2, state.getValue("objects").jsonArray.size)
        assertEquals(1, state.getValue("enemies").jsonArray.size)
        assertEquals(4, state.getValue("initialScrollCells").jsonArray.size)
        assertEquals(1, runtime.getValue("doors").jsonArray.size)
        assertEquals("fixture_problem", runtime.getValue("problems").jsonArray.single().jsonObject
            .getValue("code").jsonPrimitive.content)
        assertEquals("validate_project", runtime.getValue("problems").jsonArray.single().jsonObject
            .getValue("suggestedTool").jsonPrimitive.content)
    }

    @Test
    fun `enemy inspection returns exact state local handles and paired graphics`() {
        val result = registry.execute("list_room_enemies", buildJsonObject { put("room_id", "91F8") })

        assertFalse(result.isError)
        val state = result.output.getValue("data").jsonObject.getValue("states").jsonArray.single().jsonObject
        assertEquals(3, state.getValue("killCount").jsonPrimitive.content.toInt())
        val enemy = state.getValue("enemies").jsonArray.single().jsonObject
        assertEquals(0, enemy.getValue("index").jsonPrimitive.content.toInt())
        assertEquals(0xD13F, enemy.getValue("enemyId").jsonPrimitive.content.toInt())
        assertEquals(0xDEF0, enemy.getValue("extra3").jsonPrimitive.content.toInt())
        val graphics = state.getValue("graphics").jsonArray.single().jsonObject
        assertEquals(0xD13F, graphics.getValue("enemyId").jsonPrimitive.content.toInt())
        assertEquals(1, graphics.getValue("paletteOffset").jsonPrimitive.content.toInt())
    }

    @Test
    fun `object inspection returns exact handles categories and typed trigger streams`() {
        val result = registry.execute("list_room_objects", buildJsonObject { put("room_id", "91F8") })

        assertFalse(result.isError)
        val objects = result.output.getValue("data").jsonObject.getValue("states").jsonArray.single().jsonObject
            .getValue("objects").jsonArray
        val generic = objects.first().jsonObject
        assertEquals(0, generic.getValue("index").jsonPrimitive.content.toInt())
        assertEquals("generic", generic.getValue("category").jsonPrimitive.content)
        assertTrue(generic.getValue("genericEditable").jsonPrimitive.content.toBoolean())
        val trigger = objects.last().jsonObject
        assertEquals("scroll_trigger", trigger.getValue("category").jsonPrimitive.content)
        assertEquals("set_room_scroll_trigger_commands", trigger.getValue("mutationTool").jsonPrimitive.content)
        val command = trigger.getValue("scrollCommands").jsonArray.single().jsonObject
        assertEquals(3, command.getValue("screenIndex").jsonPrimitive.content.toInt())
        assertEquals("Green", command.getValue("valueName").jsonPrimitive.content)
    }

    @Test
    fun `initial scroll inspection returns state coordinates values and sharing identity`() {
        val result = registry.execute("list_room_scrolls", buildJsonObject { put("room_id", "91F8") })

        assertFalse(result.isError)
        val data = result.output.getValue("data").jsonObject
        assertEquals(2, data.getValue("widthScreens").jsonPrimitive.content.toInt())
        assertEquals(2, data.getValue("heightScreens").jsonPrimitive.content.toInt())
        val state = data.getValue("states").jsonArray.single().jsonObject
        assertEquals("scrolls-1", state.getValue("resourceId").jsonPrimitive.content)
        val green = state.getValue("cells").jsonArray.last().jsonObject
        assertEquals(1, green.getValue("x").jsonPrimitive.content.toInt())
        assertEquals(1, green.getValue("y").jsonPrimitive.content.toInt())
        assertEquals(2, green.getValue("value").jsonPrimitive.content.toInt())
        assertEquals("Green", green.getValue("valueName").jsonPrimitive.content)
    }

    @Test
    fun `door inspection returns exact native fields and shared consumers`() {
        val result = registry.execute("list_room_doors", buildJsonObject { put("room_id", "91F8") })

        assertFalse(result.isError)
        val data = result.output.getValue("data").jsonObject
        val door = data.getValue("doors").jsonArray.single().jsonObject
        assertEquals(0x9000, door.getValue("doorDefPointer").jsonPrimitive.content.toInt())
        assertEquals("0x9AD9", door.getValue("destinationRoomId").jsonPrimitive.content)
        assertEquals("Right", door.getValue("directionName").jsonPrimitive.content)
        assertEquals(0x8000, door.getValue("distanceFromDoor").jsonPrimitive.content.toInt())
        assertTrue(door.getValue("shared").jsonPrimitive.content.toBoolean())
        assertEquals(2, door.getValue("sharedConsumers").jsonArray.size)
    }

    @Test
    fun `tile tools expose exact palette provenance and validate coordinates`() {
        val inspected = registry.execute("inspect_room_tiles", Json.parseToJsonElement(
            """{"room_id":"91F8","coordinates":[{"x":4,"y":5,"pixel_x":2,"pixel_y":3}]}""",
        ).jsonObject)
        assertFalse(inspected.isError)
        val tile = inspected.output.getValue("data").jsonObject.getValue("tiles").jsonArray.single().jsonObject
        assertEquals(3, tile.getValue("metatileId").jsonPrimitive.content.toInt())
        assertEquals(1, tile.getValue("metatile").jsonObject.getValue("subtiles").jsonArray.single().jsonObject
            .getValue("paletteRow").jsonPrimitive.content.toInt())

        val found = registry.execute("find_room_tiles", Json.parseToJsonElement(
            """{"room_id":"91F8","palette_rows":[1],"colors_bgr555":[31]}""",
        ).jsonObject)
        assertFalse(found.isError)
        assertEquals(1, found.output.getValue("data").jsonObject.getValue("totalMatches").jsonPrimitive.content.toInt())

        val metatile = registry.execute("get_tileset_metatile", buildJsonObject {
            put("tileset", 0)
            put("metatile_id", 3)
        })
        assertFalse(metatile.isError)

        val invalid = registry.execute("inspect_room_tiles", Json.parseToJsonElement(
            """{"room_id":"91F8","coordinates":[{"x":4,"y":5,"pixel_x":2}]}""",
        ).jsonObject)
        assertTrue(invalid.isError)
        assertEquals("invalid_arguments", invalid.errorCode())
    }

    @Test
    fun `music tools filter stable ids and bound event inspection`() {
        val listed = registry.execute("list_music_tracks", Json.parseToJsonElement(
            """{"query":"crateria","song_set":12}""",
        ).jsonObject)
        assertFalse(listed.isError)
        assertEquals("0C:05", listed.output.getValue("data").jsonArray.single().jsonObject.getValue("id").jsonPrimitive.content)

        val detail = registry.execute("get_music_track", Json.parseToJsonElement(
            """{"track":"0C:05","channel":0,"start_tick":0,"end_tick":96,"note_limit":1}""",
        ).jsonObject)
        assertFalse(detail.isError)
        val channel = detail.output.getValue("data").jsonObject.getValue("channels").jsonArray.single().jsonObject
        assertEquals("C4", channel.getValue("notes").jsonArray.single().jsonObject.getValue("noteName").jsonPrimitive.content)
        assertTrue(channel.getValue("notesTruncated").jsonPrimitive.content.toBoolean())

        val instruments = registry.execute("get_music_instruments", Json.parseToJsonElement(
            """{"track":"0C:05","instrument_indices":[4]}""",
        ).jsonObject)
        assertFalse(instruments.isError)
        val bank = instruments.output.getValue("data").jsonObject
        assertEquals("Crateria Surface", bank.getValue("trackName").jsonPrimitive.content)
        val instrument = bank.getValue("instruments").jsonArray.single().jsonObject
        assertEquals("Sample 8 · Fast attack", instrument.getValue("description").jsonPrimitive.content)
        assertEquals("adsr", instrument.getValue("envelopeMode").jsonPrimitive.content)

        val invalid = registry.execute("get_music_track", Json.parseToJsonElement(
            """{"track":"0C:05","start_tick":100,"end_tick":50}""",
        ).jsonObject)
        assertTrue(invalid.isError)
        assertEquals("invalid_arguments", invalid.errorCode())
    }

    @Test
    fun `ASM search validation fails closed before accessing workspace`() {
        val blank = registry.execute("search_asm", buildJsonObject { put("query", "  ") })
        assertTrue(blank.isError)
        assertEquals(0, access.searchCount)

        val found = registry.execute("search_asm", buildJsonObject {
            put("query", "Samus")
            put("limit", 500)
        })
        assertFalse(found.isError)
        assertEquals(1, access.searchCount)
        assertEquals(100, access.lastSearchLimit)
    }

    @Test
    fun `documentation tools validate bounded retrieval`() {
        val found = registry.execute("search_docs", buildJsonObject {
            put("query", "room states")
            put("limit", 500)
        })
        assertFalse(found.isError)
        assertEquals(100, access.lastDocsLimit)

        val read = registry.execute("read_doc", buildJsonObject {
            put("path", "rom/write_safety.md")
            put("start_line", 4)
            put("max_lines", 999)
        })
        assertTrue(read.isError)
        assertEquals("invalid_arguments", read.errorCode())

        val validRead = registry.execute("read_doc", buildJsonObject {
            put("path", "rom/write_safety.md")
            put("start_line", 4)
            put("max_lines", 20)
        })
        assertFalse(validRead.isError)
        assertEquals(4, validRead.output.getValue("data").jsonObject.getValue("startLine").jsonPrimitive.content.toInt())
    }

    @Test
    fun `project source changes validation and usage tools stay bounded`() {
        val files = registry.execute("list_project_files", buildJsonObject { put("query", "readme") })
        assertFalse(files.isError)
        assertEquals("README.md", files.output.getValue("data").jsonArray.single().jsonObject
            .getValue("path").jsonPrimitive.content)

        val blankSearch = registry.execute("search_project_files", buildJsonObject { put("query", "  ") })
        assertTrue(blankSearch.isError)
        assertEquals(0, access.projectSearchCount)

        val asmRead = registry.execute("read_asm_file", buildJsonObject {
            put("file_id", "bank_91.asm")
            put("max_lines", 201)
        })
        assertTrue(asmRead.isError)
        assertEquals("invalid_arguments", asmRead.errorCode())

        val changes = registry.execute("get_project_changes", JsonObject(emptyMap()))
        assertFalse(changes.isError)
        assertEquals(1, changes.output.getValue("data").jsonObject.getValue("projectChangeCount").jsonPrimitive.content.toInt())

        val validation = registry.execute("validate_project", buildJsonObject { put("limit", 500) })
        assertFalse(validation.isError)
        assertEquals(100, access.lastValidationLimit)

        val usages = registry.execute("find_resource_usages", buildJsonObject {
            put("identifier", "18:05")
            put("resource_type", "music_track")
            put("limit", 500)
        })
        assertFalse(usages.isError)
        assertEquals(100, access.lastUsageLimit)
    }

    @Test
    fun `unknown tools return structured errors without invoking access`() {
        val result = registry.execute("write_arbitrary_rom", JsonObject(emptyMap()))
        assertTrue(result.isError)
        assertEquals("unknown_tool", result.errorCode())
        assertNotNull(result.output["error"])
    }

    private fun SmeditToolResult.errorCode(): String =
        output.getValue("error").jsonObject.getValue("code").jsonPrimitive.content

    private class FakeWorkspaceAccess : SmeditWorkspaceAccess {
        var lastConnectionsRequest: Triple<Int, Int?, Int>? = null

        override fun roomConnections(roomId: Int, destinationRoomId: Int?, limit: Int): SmeditRoomConnectionsDetails? {
            lastConnectionsRequest = Triple(roomId, destinationRoomId, limit)
            val nodes = rooms().map { RoomConnectionNode(it.id.removePrefix("0x").toInt(16), it.name, it.area.orEmpty()) }
            val edges = listOf(RoomConnection(0x91F8, 0x9AD9, 0, 0, 0x8000, "Left", 0, 0),
                RoomConnection(0x9AD9, 0x9E52, 0, 0, 0x8010, "Down", 0, 0))
            return RoomConnectionGraph(nodes, edges).describeRoomConnections(roomId, destinationRoomId, limit)
        }
        var searchCount = 0
        var lastSearchLimit = 0
        var lastDocsLimit = 0
        var projectSearchCount = 0
        var lastValidationLimit = 0
        var lastUsageLimit = 0

        override fun workspaceSummary() = SmeditWorkspaceSummary(projectLoaded = true, roomCount = 2)

        override fun rooms() = listOf(
            SmeditRoomSummary("0x91F8", "Landing Site", area = "Crateria"),
            SmeditRoomSummary("0x9AD9", "Green Brinstar", area = "Brinstar"),
            SmeditRoomSummary("0x9E52", "Big Pink", area = "Brinstar"),
        )

        override fun room(roomId: Int): SmeditRoomDetails? = if (roomId == 0x91F8) {
            SmeditRoomDetails(
                id = "0x91F8",
                name = "Landing Site",
                handle = "landing-site",
                area = "Crateria",
                areaIndex = 0,
                mapX = 17,
                mapY = 5,
                widthScreens = 5,
                heightScreens = 2,
                tileset = 0,
                musicData = 6,
                musicTrack = 5,
                stateCount = 1,
                projectStateEditCount = 0,
                edited = false,
                projectOwned = false,
                sourceStateMusic = listOf(
                    SmeditRoomMusicState(0, "Event set", 0x00, 0x00),
                    SmeditRoomMusicState(1, "Standard (default)", 0x06, 0x05),
                ),
                hasDistinctSourceMusic = true,
                states = listOf(
                    SmeditRoomStateDetails(
                        id = "state-1",
                        index = 0,
                        sourceIndex = 0,
                        condition = "Standard (default)",
                        conditionKind = "DEFAULT",
                        defaultState = true,
                        readable = true,
                        projectEdited = false,
                        projectFxEdited = false,
                        fxSourceManaged = false,
                        fxEntries = listOf(
                            SmeditFxEntryDetails(
                                selector = "default",
                                doorSelect = 0,
                                doorSelectHex = "0x0000",
                                liquidSurfaceStart = 0xFFFF,
                                liquidSurfaceNew = 0xFFFF,
                                liquidSpeed = 0,
                                liquidDelay = 0,
                                fxType = 2,
                                fxTypeName = "Lava",
                                fxBitA = 2,
                                fxBitB = 2,
                                fxBitC = 2,
                                liquidOptions = listOf("bg_animate"),
                                paletteFxBitflags = 0,
                                tileAnimBitflags = 0,
                                paletteBlend = 0,
                            ),
                        ),
                    ),
                ),
            )
        } else null

        override fun roomStateGraph(roomId: Int) = if (roomId == 0x91F8) {
            val resources = SmeditRoomStateResourceLinks(
                level = "level-1",
                effects = "fx-1",
                enemies = "enemies-1",
                enemyGraphics = "gfx-1",
                scrolling = "scrolls-1",
                placedObjects = "plms-1",
                background = "background-1",
                specialXray = "xray-1",
            )
            SmeditRoomStateGraphDetails(
                roomId = "0x91F8",
                roomName = "Landing Site",
                area = "Crateria",
                selectorSourceManaged = false,
                structuralSourceManaged = false,
                states = listOf(
                    SmeditRoomStateGraphState(
                        id = "state-1",
                        index = 0,
                        sourceIndex = 0,
                        summary = "All of: event 7; incoming door",
                        defaultState = false,
                        editable = true,
                        condition = SmeditRoomStateCondition(
                            kind = "ALL_OF",
                            children = listOf(
                                SmeditRoomStateCondition(kind = "EVENT_SET", argument = 7),
                                SmeditRoomStateCondition(
                                    kind = "INCOMING_DOOR",
                                    sourceDoor = SmeditRoomStateDoorReference(roomId = "0x91F8", identity = 3),
                                ),
                            ),
                        ),
                        resources = resources,
                    ),
                    SmeditRoomStateGraphState(
                        id = "state-2",
                        index = 1,
                        sourceIndex = 1,
                        summary = "Standard (default)",
                        defaultState = true,
                        editable = false,
                        condition = SmeditRoomStateCondition(kind = "DEFAULT"),
                        resources = resources.copy(effects = "fx-2", enemies = "enemies-2", enemyGraphics = "gfx-2", scrolling = "scrolls-2", placedObjects = "plms-2", background = "background-2", specialXray = "xray-2"),
                    ),
                ),
                sharedResources = listOf(SmeditRoomStateResourceGroup("level", "level-1", listOf("state-1", "state-2"))),
            )
        } else null

        override fun roomRuntime(roomId: Int) = if (roomId == 0x91F8) {
            val details = room(roomId)!!
            val objectState = roomObjects(roomId)!!.states.single()
            val enemyState = roomEnemies(roomId)!!.states.single()
            val scrollState = roomScrolls(roomId)!!.states.single()
            SmeditRoomRuntimeDetails(
                roomId = details.id,
                roomName = details.name,
                area = details.area,
                widthScreens = details.widthScreens,
                heightScreens = details.heightScreens,
                stateCount = 1,
                sources = SmeditRoomRuntimeSources(false, false, false, false, false, false, false),
                states = listOf(
                    SmeditRoomRuntimeState(
                        id = "state-1",
                        index = 0,
                        details = details.states.single(),
                        selector = roomStateGraph(roomId)!!.states.first(),
                        sharedResources = roomStateGraph(roomId)!!.sharedResources,
                        objects = objectState.objects,
                        killCount = enemyState.killCount,
                        enemies = enemyState.enemies,
                        enemyGraphics = enemyState.graphics,
                        initialScrollResourceId = scrollState.resourceId,
                        initialScrollCells = scrollState.cells,
                    ),
                ),
                doors = roomDoors(roomId)!!.doors,
                totalProblemCount = 1,
                problemsTruncated = false,
                problems = listOf(
                    SmeditRoomRuntimeProblem(
                        "WARNING", "Fixture", "fixture_problem", "Fixture problem", "state-1", "validate_project",
                    ),
                ),
            )
        } else null

        override fun musicTracks() = listOf(
            SmeditMusicTrackSummary(
                id = "0C:05",
                name = "Crateria Surface",
                songSet = 0x0C,
                playIndex = 5,
                bankName = "Crateria Surface",
                category = "Crateria",
                tempo = 36,
                durationTicks = 192,
                noteCount = 2,
                commandCount = 1,
                activeChannels = listOf(0),
            ),
        )

        override fun musicTrack(
            identifier: String,
            channel: Int?,
            startTick: Int,
            endTickExclusive: Int,
            noteLimit: Int,
            commandLimit: Int,
        ): SmeditMusicTrackDetails? = if (identifier.equals("0C:05", ignoreCase = true)) {
            val allNotes = listOf(
                SmeditMusicNoteDetails(0, 0, 48, 0xA4, "C4", 15, 7, 4),
                SmeditMusicNoteDetails(1, 48, 48, 0xA6, "D4", 15, 7, 4),
            )
            val returned = allNotes.filter { it.tick in startTick until endTickExclusive }.take(noteLimit)
            SmeditMusicTrackDetails(
                id = "0C:05",
                name = "Crateria Surface",
                songSet = 0x0C,
                playIndex = 5,
                bankName = "Crateria Surface",
                category = "Crateria",
                tempo = 36,
                durationTicks = 192,
                noteCount = 2,
                commandCount = 1,
                edited = false,
                projectOwned = false,
                imported = false,
                tickRangeStart = startTick,
                tickRangeEndExclusive = endTickExclusive,
                channels = listOf(
                    SmeditMusicChannelDetails(
                        channel = channel ?: 0,
                        durationTicks = 192,
                        noteCount = 2,
                        commandCount = 1,
                        instruments = listOf(4),
                        returnedNoteCount = returned.size,
                        returnedCommandCount = 0,
                        notesTruncated = returned.size < allNotes.count { it.tick in startTick until endTickExclusive },
                        commandsTruncated = false,
                        notes = returned,
                    ),
                ),
            )
        } else null

        override fun musicInstruments(identifier: String, instrumentIndices: Set<Int>) =
            if (identifier.equals("0C:05", ignoreCase = true)) {
                SmeditMusicInstrumentBankDetails(
                    trackId = "0C:05",
                    trackName = "Crateria Surface",
                    songSet = 0x0C,
                    bankName = "Crateria Surface",
                    bankKey = "0C",
                    sharedBank = false,
                    sharedTrackCount = 1,
                    requestedInstrumentIndices = listOf(4),
                    instruments = listOf(
                        SmeditMusicInstrumentDetails(
                            index = 4,
                            description = "Sample 8 · Fast attack",
                            projectEdited = false,
                            nameEdited = false,
                            usedInTargetTrack = true,
                            targetNoteCount = 2,
                            srcn = 8,
                            sourceType = "sample",
                            sampleSource = 8,
                            sourceAvailable = true,
                            adsr1 = 0x8F,
                            adsr2 = 0xE0,
                            gain = 0x7F,
                            pitchAdj = 0x0010,
                            nativePitch = 0x1000,
                            baselineNativePitch = 0x1000,
                            envelopeMode = "adsr",
                            attackRate = 15,
                            decayRate = 0,
                            sustainLevel = 7,
                            sustainRate = 0,
                            gainMode = "fixed",
                            gainValue = 127,
                        ),
                    ),
                )
            } else null

        override fun patches() = listOf(SmeditPatchSummary("fast-doors", "Fast Doors", "", enabled = true))

        override fun patch(identifier: String): SmeditPatchDetails? =
            if (identifier == "environmental_damage") {
                SmeditPatchDetails(
                    id = "config_environmental_damage",
                    name = "Environmental Damage",
                    description = "",
                    enabled = false,
                    configType = "environmental_damage",
                    configurable = true,
                    configFieldCount = 1,
                    configFields = listOf(
                        SmeditPatchConfigField(
                            key = "heat_per_second",
                            label = "Heated Rooms",
                            type = "int",
                            min = 0,
                            max = 9999,
                            currentValue = 15,
                            defaultValue = 15,
                        ),
                    ),
                )
            } else null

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
        )

        override fun palette(identifier: String) = palettes().singleOrNull {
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
                colorsBgr555 = List(160) { 0 },
                colorsRgbHex = List(160) { "#000000" },
            )
        }

        override fun itemTypes() = listOf(SmeditItemType("Missile", "Visible", 0xEEDB, "0xEEDB"))

        override fun roomItems(roomId: Int) = if (roomId == 0x91F8) {
            SmeditRoomItemsDetails(
                roomId = "0x91F8",
                roomName = "Landing Site",
                widthBlocks = 80,
                heightBlocks = 32,
                sourceManaged = false,
                states = listOf(SmeditRoomItemState("state-1", 0, "Default", emptyList())),
            )
        } else null

        override fun roomObjects(roomId: Int) = if (roomId == 0x91F8) {
            SmeditRoomObjectsDetails(
                roomId = "0x91F8",
                roomName = "Landing Site",
                widthBlocks = 32,
                heightBlocks = 32,
                widthScreens = 2,
                heightScreens = 2,
                sourceManaged = false,
                states = listOf(
                    SmeditRoomObjectState(
                        id = "state-1",
                        index = 0,
                        condition = "Default",
                        objects = listOf(
                            SmeditRoomObject(0, 0xB700, "0xB700", "PLM 0xB700", "generic", 4, 5, 0, "0x0000", true, "edit_room_object"),
                            SmeditRoomObject(
                                1, 0xB703, "0xB703", "Scroll trigger", "scroll_trigger", 6, 7, 0x9000,
                                "0x9000", false, "set_room_scroll_trigger_commands",
                                listOf(SmeditScrollTriggerCommand(3, 1, 1, 2, "Green")),
                            ),
                        ),
                    ),
                ),
            )
        } else null

        override fun roomEnemies(roomId: Int) = if (roomId == 0x91F8) {
            SmeditRoomEnemiesDetails(
                roomId = "0x91F8",
                roomName = "Landing Site",
                widthPixels = 1280,
                heightPixels = 512,
                sourceManaged = false,
                states = listOf(
                    SmeditRoomEnemyState(
                        id = "state-1",
                        index = 0,
                        condition = "Default",
                        killCount = 3,
                        enemies = listOf(
                            SmeditPlacedEnemy(
                                index = 0,
                                enemyId = 0xD13F,
                                enemyIdHex = "0xD13F",
                                name = "Ripper",
                                x = 40,
                                y = 56,
                                initParam = 0x1234,
                                initParamHex = "0x1234",
                                properties = 0x2800,
                                propertiesHex = "0x2800",
                                extra1 = 0x5678,
                                extra1Hex = "0x5678",
                                extra2 = 0x9ABC,
                                extra2Hex = "0x9ABC",
                                extra3 = 0xDEF0,
                                extra3Hex = "0xDEF0",
                            ),
                        ),
                        graphics = listOf(
                            SmeditEnemyGraphicsEntry(
                                enemyId = 0xD13F,
                                enemyIdHex = "0xD13F",
                                name = "Ripper",
                                vramDestination = 1,
                                vramDestinationHex = "0x0001",
                                paletteOffset = 1,
                            ),
                        ),
                    ),
                ),
            )
        } else null

        override fun roomScrolls(roomId: Int) = if (roomId == 0x91F8) {
            SmeditRoomScrollsDetails(
                roomId = "0x91F8",
                roomName = "Landing Site",
                widthScreens = 2,
                heightScreens = 2,
                sourceManaged = false,
                states = listOf(
                    SmeditRoomScrollState(
                        id = "state-1",
                        index = 0,
                        condition = "Default",
                        resourceId = "scrolls-1",
                        cells = listOf(
                            SmeditRoomScrollCell(0, 0, 0, "Red"),
                            SmeditRoomScrollCell(1, 0, 1, "Blue"),
                            SmeditRoomScrollCell(0, 1, 1, "Blue"),
                            SmeditRoomScrollCell(1, 1, 2, "Green"),
                        ),
                    ),
                ),
            )
        } else null

        override fun roomDoors(roomId: Int) = if (roomId == 0x91F8) {
            SmeditRoomDoorsDetails(
                roomId = "0x91F8",
                roomName = "Landing Site",
                sourceManaged = false,
                doors = listOf(
                    SmeditRoomDoor(
                        index = 0,
                        identity = 0,
                        kind = "connection",
                        editable = false,
                        doorDefPointer = 0x9000,
                        doorDefPointerHex = "0x9000",
                        destinationRoomId = "0x9AD9",
                        destinationRoomName = "Green Brinstar",
                        bitflag = 0,
                        bitflagHex = "0x0000",
                        direction = 0,
                        directionName = "Right",
                        closure = 0,
                        closureName = "None",
                        elevator = false,
                        crossArea = true,
                        doorCapCode = 0x0081,
                        doorCapCodeHex = "0x0081",
                        doorCapX = 0x81,
                        doorCapY = 0,
                        screenX = 0,
                        screenY = 0,
                        distanceFromDoor = 0x8000,
                        distanceFromDoorHex = "0x8000",
                        entryCode = 0,
                        entryCodeHex = "0x0000",
                        shared = true,
                        sharedConsumers = listOf(
                            SmeditDoorConsumer("0x91F8", "Landing Site", 0),
                            SmeditDoorConsumer("0x9AD9", "Green Brinstar", 1),
                        ),
                    ),
                ),
            )
        } else null

        private fun metatile() = SmeditMetatileDetails(
            tileset = 0,
            metatileId = 3,
            metatileIdHex = "0x003",
            tableSource = "Tileset-local variable metatile table",
            placeholder = false,
            subtiles = listOf(
                SmeditMetatileSubtileDetails(
                    quadrant = "top_left",
                    word = 0x0401,
                    wordHex = "0x0401",
                    tileNumber = 1,
                    tileNumberHex = "0x001",
                    tileSource = "Area",
                    paletteRow = 1,
                    priority = false,
                    hFlip = false,
                    vFlip = false,
                    usedColorIndices = listOf(1),
                    usedColors = listOf(SmeditTilePaletteColor(1, 17, 31, "0x001F", "#FF0000")),
                ),
            ),
        )

        override fun roomTiles(
            roomId: Int,
            stateId: String?,
            coordinates: List<SmeditRoomTileCoordinate>,
        ) = SmeditRoomTilesDetails(
            roomId = "0x91F8",
            roomName = "Landing Site",
            stateId = "state-1",
            stateCondition = "Default",
            layoutResourceId = "level-1",
            sourceManaged = false,
            widthBlocks = 80,
            heightBlocks = 32,
            tileset = 0,
            tilesetPaletteId = "tileset:0",
            hasLayer2 = false,
            tiles = coordinates.map { coordinate ->
                SmeditRoomTileDetails(
                    x = coordinate.x,
                    y = coordinate.y,
                    layer = coordinate.layer,
                    blockWord = 0x8003,
                    blockWordHex = "0x8003",
                    metatileId = 3,
                    metatileIdHex = "0x003",
                    blockType = 8,
                    bts = 0,
                    btsHex = "0x00",
                    hFlip = false,
                    vFlip = false,
                    metatile = metatile(),
                )
            },
        )

        override fun findRoomTiles(
            roomId: Int,
            stateId: String?,
            layer: Int,
            metatileIds: Set<Int>,
            paletteRows: Set<Int>,
            colorIndices: Set<Int>,
            colorsBgr555: Set<Int>,
            blockTypes: Set<Int>,
            btsValues: Set<Int>,
            limit: Int,
        ) = SmeditRoomTileSearchDetails(
            roomId = "0x91F8",
            roomName = "Landing Site",
            stateId = "state-1",
            stateCondition = "Default",
            layoutResourceId = "level-1",
            sourceManaged = false,
            widthBlocks = 80,
            heightBlocks = 32,
            tileset = 0,
            tilesetPaletteId = "tileset:0",
            hasLayer2 = false,
            totalMatches = 1,
            truncated = false,
            matches = listOf(SmeditRoomTileSearchMatch(4, 5, 1, 0x8003, "0x8003", 3, "0x003", 8, 0, false, false, listOf(1), listOf(17), listOf(31))),
        )

        override fun tilesetMetatile(tileset: Int, metatileId: Int) = metatile()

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

        override fun searchDocs(query: String, limit: Int): List<SmeditDocumentationMatch> {
            lastDocsLimit = limit
            return listOf(SmeditDocumentationMatch("project/room_model.md", 10, "Room states"))
        }

        override fun readDoc(path: String, startLine: Int, maxLines: Int) =
            SmeditDocumentationExcerpt(path, startLine, startLine + maxLines - 1, "Safe writes")

        override fun projectFiles() = listOf(SmeditProjectFileSummary("README.md", "md", 100, 10))

        override fun searchProjectFiles(query: String, limit: Int): List<SmeditProjectFileMatch> {
            projectSearchCount++
            return listOf(SmeditProjectFileMatch("README.md", 2, 1, "Project intent"))
        }

        override fun readProjectFile(path: String, startLine: Int, maxLines: Int) =
            SmeditProjectFileExcerpt(path, startLine, startLine + maxLines - 1, "Project intent")

        override fun asmFiles() = listOf(SmeditAsmFileSummary("bank_91.asm", "Bank 91", true, 20, 200))

        override fun readAsmFile(fileId: String, startLine: Int, maxLines: Int) =
            SmeditAsmFileExcerpt(fileId, "Bank 91", true, startLine, startLine + maxLines - 1, "Samus:")

        override fun projectChanges() = SmeditProjectChanges(
            dirty = true,
            projectCategoryCount = 1,
            projectChangeCount = 1,
            categories = listOf(SmeditProjectChangeCategory("edited_rooms", 1)),
        )

        override fun validateProject(limit: Int): SmeditValidationReport {
            lastValidationLimit = limit
            return SmeditValidationReport(2, 0, 0, 0, false, emptyList())
        }

        override fun findResourceUsages(resourceType: String, identifier: String, limit: Int): List<SmeditResourceUsage> {
            lastUsageLimit = limit
            return listOf(SmeditResourceUsage(resourceType, identifier, "room_state_music", "room", "0x91F8", "Landing Site", "Uses track"))
        }

        override fun searchAsm(query: String, limit: Int): List<SmeditAsmSearchMatch> {
            searchCount++
            lastSearchLimit = limit
            return listOf(SmeditAsmSearchMatch("bank_91.asm", "Bank 91", 10, 4, "Samus:"))
        }
    }
}

