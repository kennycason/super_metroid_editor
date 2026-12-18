package com.supermetroid.editor.ui

import com.supermetroid.editor.data.CommunitySamusInjectionArtifact
import com.supermetroid.editor.data.CommunitySamusSpriteSource
import com.supermetroid.editor.data.ProjectCreditsGroup
import com.supermetroid.editor.data.SmEditProject
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutomaticCreditsTest {
    @Test fun `applied sprite receives editable deduplicated credits after enabling Auto Credits`() {
        val editor = EditorState().apply { testMode = true }
        val source = source()
        editor.project.creditsGroups += ProjectCreditsGroup("MY TEAM", mutableListOf("KENNY"))
        assertTrue(editor.setCommunitySamusSource(source))
        assertEquals(1, editor.project.creditsGroups.size)

        editor.setAutoCreditsEnabled(true)
        val automatic = editor.project.creditsGroups.last()
        assertEquals("COMMUNITY SAMUS", automatic.header)
        assertTrue("ARTIST TWO SIX" in automatic.names)
        assertTrue("MAPRANDOSPRITES" in automatic.names)
        assertTrue("MAP RANDOMIZER" in automatic.names)
        assertEquals(source.authors, automatic.attribution?.authors)
        assertEquals(source.sourceUrl, automatic.attribution?.sourceUrl)
        assertNull(editor.autoCreditsProblem)

        assertTrue(editor.updateCreditsGroupHeader(1, "SPRITE THANKS"))
        assertTrue(editor.updateCreditsGroupName(1, 0, "MY CUSTOM WORDING"))
        assertTrue(editor.moveCreditsGroup(1, 0))
        assertTrue(editor.moveCreditsName(0, 0, 2))
        val edited = editor.project.creditsGroups.map { it.copy(names = it.names.toMutableList()) }
        assertTrue(editor.syncAutomaticCredits())
        assertEquals(edited, editor.project.creditsGroups)

        val saved = Json.decodeFromString<SmEditProject>(Json.encodeToString(SmEditProject.serializer(), editor.project))
        assertEquals(edited, saved.creditsGroups)
        assertTrue(saved.generalSettings.autoCreditsEnabled)
        assertEquals(source.creditsName, saved.customGfx.samusCommunitySource?.creditsName)
        assertTrue(editor.undo())
        assertEquals("MY CUSTOM WORDING", editor.project.creditsGroups.first().names.first())
        assertTrue(editor.redo())
        assertEquals(edited, editor.project.creditsGroups)
    }

    @Test fun `replacing and removing sources updates pristine credits and preserves custom wording`() {
        val editor = EditorState().apply { testMode = true; setAutoCreditsEnabled(true) }
        editor.setCommunitySamusSource(source())
        editor.setCommunitySamusSource(source('b'))
        assertEquals("samus:${"b".repeat(64)}", editor.project.creditsGroups.single().attribution?.id)
        assertTrue(editor.restoreBaseRomSamus())
        assertTrue(editor.project.creditsGroups.isEmpty())

        editor.setCommunitySamusSource(source())
        assertTrue(editor.updateCreditsGroupHeader(0, "WITH THANKS"))
        editor.setCommunitySamusSource(source('b'))
        assertEquals(listOf("WITH THANKS", "COMMUNITY SAMUS"), editor.project.creditsGroups.map { it.header })
        assertTrue(editor.syncAutomaticCredits())
        assertEquals(2, editor.project.creditsGroups.size)
        editor.setAutoCreditsEnabled(false)
        editor.restoreBaseRomSamus()
        assertEquals(2, editor.project.creditsGroups.size)
    }

    @Test fun `preview sources create no credit while capacity failures keep the applied sprite recoverable`() {
        val editor = EditorState().apply { testMode = true; setAutoCreditsEnabled(true) }
        editor.setCommunitySamusSource(source().copy(injectionArtifact = null))
        assertTrue(editor.project.creditsGroups.isEmpty())
        repeat(5) { assertTrue(editor.addCreditsGroup()) }
        val applied = source()
        assertTrue(editor.setCommunitySamusSource(applied))
        assertEquals(applied, editor.project.customGfx.samusCommunitySource)
        assertEquals(5, editor.project.creditsGroups.size)
        assertNotNull(editor.autoCreditsProblem)
        assertTrue(editor.removeCreditsGroup(0))
        assertTrue(editor.syncAutomaticCredits())
        assertNotNull(editor.project.creditsGroups.last().attribution)
        assertNull(editor.autoCreditsProblem)
        assertFalse(Json.decodeFromString<com.supermetroid.editor.data.ProjectGeneralSettings>("{}").autoCreditsEnabled)
    }

    private fun source(hashChar: Char = 'a'): CommunitySamusSpriteSource {
        val hash = hashChar.toString().repeat(64)
        return CommunitySamusSpriteSource(
            formatId = "spritesomething-v1", pngBase64 = "", sha256 = hash,
            sourceName = "community.png", displayName = "Community Samus", authors = listOf("Artïst26"),
            creditsName = "Community Samus", catalogName = "community", catalogRevision = "c".repeat(40),
            sourceUrl = "https://example.com/community.png",
            injectionArtifact = CommunitySamusInjectionArtifact(
                formatId = CommunitySamusInjectionArtifact.MAP_RANDOMIZER_IPS_V1, ipsBase64 = "", sha256 = hash,
                baseRomSha256 = hash, baseRomSize = 0x300000, outputRomSize = 0x400000,
                providerRevision = "d".repeat(40), sourceSheetSha256 = hash, sourceUrl = "https://example.com/community.ips",
            ),
        )
    }
}
