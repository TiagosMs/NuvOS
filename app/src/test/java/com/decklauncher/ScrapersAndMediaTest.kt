package com.decklauncher

import com.decklauncher.data.HttpClient
import com.decklauncher.data.MediaStore
import com.decklauncher.data.Scrapers
import org.junit.Assert.*
import org.junit.Test

class ScrapersAndMediaTest {
    @Test
    fun safeKeyPreventsPathTraversalAndCollisions() {
        val evil = MediaStore.safeKey("../../etc/passwd")
        assertFalse(evil.contains(".."))
        assertFalse(evil.contains('/'))
        assertFalse(evil.contains('\\'))

        val k1 = MediaStore.safeKey("app.one::play")
        val k2 = MediaStore.safeKey("app.two::play")
        assertNotEquals(k1, k2)
    }

    @Test
    fun httpsValidatorBlocksCleartextAndInjection() {
        assertTrue(HttpClient.isSafeHttpsUrl("https://www.steamgriddb.com/api/v2/games"))
        assertFalse(HttpClient.isSafeHttpsUrl("http://insecure.example.com"))
        assertFalse(HttpClient.isSafeHttpsUrl("file:///etc/passwd"))
        assertFalse(HttpClient.isSafeHttpsUrl("https://example.com\r\nX-Inject: 1"))
    }

    @Test
    fun libretroUrlAndPegasusMetadataParserWork() {
        val url = Scrapers.buildLibretroUrl("Nintendo - Super Nintendo Entertainment System", "Named_Boxarts", "Super Metroid (USA)")
        assertTrue(url.startsWith("https://thumbnails.libretro.com/"))
        assertTrue(url.endsWith("Super%20Metroid%20%28USA%29.png"))

        val pegasus = """
            game: Super Metroid
            file: Super Metroid (USA).sfc
            genre: Action / Adventure
            developer: Nintendo R&D1
            release: 1994-03-19
            description: Samus returns to Zebes.
            assets.boxFront: media/box.png
        """.trimIndent()
        val entries = Scrapers.parsePegasusMetadata(pegasus)
        assertEquals(1, entries.size)
        assertEquals("Super Metroid", entries[0].title)
        assertEquals("Super Metroid (USA).sfc", entries[0].fileRef)
        assertEquals(1994, entries[0].year)
        assertEquals("media/box.png", entries[0].coverPath)
    }

    @Test
    fun iidbAssetTypesUseValidApiGalleryTypes() {
        val heroTypes = Scrapers.iidbAssetTypesFor(com.decklauncher.model.MediaSlot.HERO)
        assertFalse(heroTypes.contains("background"))
        assertTrue(heroTypes.contains("hero"))
        assertTrue(heroTypes.contains("banner"))
        val coverTypes = Scrapers.iidbAssetTypesFor(com.decklauncher.model.MediaSlot.COVER)
        assertEquals(listOf("boxart", "iisu_boxart"), coverTypes)
    }
}
