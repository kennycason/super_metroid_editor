package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.SamusCommunityLayout
import com.supermetroid.editor.rom.CommunitySamusSourceCodec
import com.supermetroid.editor.rom.MapRandoSamusSprite
import com.supermetroid.editor.rom.SamusCommunitySheetDecoder
import org.junit.jupiter.api.io.TempDir
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CommunitySamusCatalogRepositoryTest {
    @TempDir
    lateinit var temporaryDirectory: File

    @Test
    fun `bundled sheets lead the community list and retain their artist credits offline`() {
        val remote = MapRandoSamusSprite(
            "remote", 1, "Downloadable Sprite", listOf("Remote Artist"), null, "Samus",
        )
        val catalog = CommunitySamusCatalogSnapshot("ab".repeat(20), listOf(remote))
        val entries = communitySamusCatalogEntries(catalog)
        assertEquals(listOf("Santa Samus", "DOOMGirl", "Downloadable Sprite"), entries.map { it.sprite.displayName })
        val artists = listOf("Luke Vinze", "Khaotik Neutral")
        val repository = CommunitySamusCatalogRepository(temporaryDirectory, fetchBytes = { error("Offline") })
        val offline = communitySamusCatalogEntries(null)
        assertEquals(entries.take(2), offline)

        for ((entry, artist) in offline.zip(artists)) {
            assertTrue(repository.isAvailable(entry))
            assertTrue(assertNotNull(repository.loadShowcase(entry)).hasVisiblePixels)
            val session = CommunitySamusPreviewLoader().load(entry, repository)
            assertTrue(session.result.isValid)
            assertEquals(listOf(artist), session.metadata?.authors)
            assertEquals(null, session.catalogRevision)
            assertTrue(communitySamusCatalogMatches(entry.sprite, artist, "SMEDIT"))
        }
    }

    @Test
    fun `newer catalog reuses injector only when its individual sheet matches provider`() {
        val revision = "84".repeat(20)
        val providerRevision = CommunitySamusCatalogRepository.INJECTABLE_CATALOG_REVISION
        val manifest =
            """
            [
              {
                "category_name": "Samus",
                "sprites": [
                  {
                    "name": "samus_test",
                    "version": 2,
                    "display_name": "Test Samus",
                    "authors": ["Sprite Artist"]
                  }
                ]
              }
            ]
            """.trimIndent().toByteArray()
        val png = ByteArrayOutputStream().use { output ->
            ImageIO.write(
                BufferedImage(
                    SamusCommunitySheetDecoder.FORMAT_WIDTH,
                    SamusCommunitySheetDecoder.FORMAT_HEIGHT,
                    BufferedImage.TYPE_INT_ARGB,
                ),
                "png",
                output,
            )
            output.toByteArray()
        }
        val requests = mutableListOf<String>()
        val sourceHash = CommunitySamusSourceCodec.sha256(png)
        val ips = "PATCH".toByteArray() + byteArrayOf(
            0, 0, 1,
            0, 1,
            0x7F,
        ) + "EOF".toByteArray()
        val repository = CommunitySamusCatalogRepository(temporaryDirectory, fetchBytes = { url ->
            requests += url
            when (url) {
                CommunitySamusCatalogRepository.REVISION_URL -> "{\"sha\":\"$revision\"}".toByteArray()
                CommunitySamusCatalogRepository.manifestUrl(revision) -> manifest
                CommunitySamusCatalogRepository.spriteUrl(revision, "samus_test") -> png
                CommunitySamusCatalogRepository.spriteUrl(providerRevision, "samus_test") -> png
                CommunitySamusCatalogRepository.patchUrl("samus_test") -> ips
                else -> error("Unexpected URL $url")
            }
        })

        val snapshot = repository.refresh()
        val sprite = snapshot.sprites.single()
        val download = repository.download(snapshot, sprite)

        assertEquals(revision, snapshot.revision)
        assertEquals("Test Samus", sprite.displayName)
        assertTrue(download.file.isFile)
        assertContentEquals(png, download.file.readBytes())
        assertEquals(3, requests.size)
        val showcase = assertNotNull(repository.loadShowcase(snapshot, sprite))
        assertEquals(SamusCommunitySheetDecoder.IMAGE_COUNT, showcase.images.size)
        assertEquals(
            SamusCommunityLayout.loadBundled().rows.flatten(),
            showcase.images.map { it.name },
        )
        assertFalse(showcase.hasVisiblePixels)

        val mismatch = assertFailsWith<IllegalArgumentException> {
            repository.downloadInjectionArtifact(
                snapshot,
                sprite,
                sourceSheetSha256 = "cd".repeat(32),
            )
        }
        assertTrue(mismatch.message.orEmpty().contains("changed after the verified injector"))
        assertEquals(4, requests.size)

        val artifact = repository.downloadInjectionArtifact(
            snapshot,
            sprite,
            sourceSheetSha256 = sourceHash,
        )
        assertEquals(CommunitySamusCatalogRepository.MAP_RANDOMIZER_REVISION, artifact.artifact.providerRevision)
        assertEquals(sourceHash, artifact.artifact.sourceSheetSha256)
        assertEquals(5, requests.size)

        val cachedArtifact = repository.downloadInjectionArtifact(
            snapshot,
            sprite,
            sourceSheetSha256 = sourceHash,
        )
        assertTrue(cachedArtifact.usedCachedFile)
        assertEquals(5, requests.size)

        val cachedDownload = repository.download(snapshot, sprite)
        assertTrue(cachedDownload.usedCachedFile)
        assertEquals(5, requests.size)

        val offlineRepository = CommunitySamusCatalogRepository(temporaryDirectory, fetchBytes = { error("offline") })
        val offline = offlineRepository.refresh()
        assertTrue(offline.usedCachedCatalog)
        assertEquals(revision, offline.revision)
        assertTrue(offline.notice.orEmpty().contains("saved copy"))
        assertTrue(
            offlineRepository.downloadInjectionArtifact(
                offline,
                offline.sprites.single(),
                sourceSheetSha256 = sourceHash,
            ).usedCachedFile,
        )
    }
}
