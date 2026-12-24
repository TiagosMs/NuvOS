package com.decklauncher

import android.view.KeyEvent
import com.decklauncher.data.LibraryRepository
import com.decklauncher.model.*
import org.junit.Assert.*
import org.junit.Test

class LibraryLogicTest {
    @Test
    fun playtimeFormattingNeverFakesTenMinutesForZero() {
        assertEquals("0 min", LibraryRepository.formatPlayTime(0L))
        assertEquals("0 min", LibraryRepository.formatPlayTime(45L))
        assertEquals("1 min", LibraryRepository.formatPlayTime(60L))
        assertEquals("1h", LibraryRepository.formatPlayTime(3600L))
        assertEquals("2h 15m", LibraryRepository.formatPlayTime(2 * 3600L + 15 * 60L))
        assertEquals("Nunca iniciado", LibraryRepository.formatLastPlayed(0L))
    }

    @Test
    fun sortingAndGlobalSearchAndPlatformsWork() {
        val a = AppItem("1", "Zelda", "pkg.z", category = AppCategory.JOGOS, itemType = ItemType.ROM, systemId = "snes", year = 1991, playSeconds = 7200, playCount = 5, isFavorite = true)
        val b = AppItem("2", "Chrono Trigger", "pkg.c", category = AppCategory.JOGOS, itemType = ItemType.ROM, systemId = "snes", year = 1995, playSeconds = 1800, playCount = 12)
        val c = AppItem("3", "God of War", "pkg.g", category = AppCategory.JOGOS, itemType = ItemType.ROM, systemId = "ps2", year = 2005, playSeconds = 3600, playCount = 3)

        assertEquals(listOf("Chrono Trigger", "God of War", "Zelda"), LibraryRepository.sortItems(listOf(a, b, c), GameSortMode.NAME_ASC).map { it.label })
        assertEquals(listOf("Zelda", "God of War", "Chrono Trigger"), LibraryRepository.sortItems(listOf(a, b, c), GameSortMode.PLAYTIME).map { it.label })
        assertEquals(listOf("Chrono Trigger", "Zelda", "God of War"), LibraryRepository.sortItems(listOf(a, b, c), GameSortMode.MOST_PLAYED).map { it.label })
        assertEquals(listOf("God of War", "Chrono Trigger", "Zelda"), LibraryRepository.sortItems(listOf(a, b, c), GameSortMode.YEAR).map { it.label })

        val favSearch = LibraryRepository.searchLibrary(listOf(a, b, c), emptyList(), "", "FAV")
        assertEquals(listOf("Zelda"), favSearch.map { it.label })

        val ps2Search = LibraryRepository.searchLibrary(listOf(a, b, c), emptyList(), "PlayStation 2", "ALL")
        assertEquals(listOf("God of War"), ps2Search.map { it.label })

        val platforms = LibraryRepository.buildPlatformSummaries(listOf(a, b, c))
        assertEquals(2, platforms.size)
        assertEquals("snes", platforms[0].systemId)
        assertEquals(2, platforms[0].romCount)
    }

    @Test
    fun glyphMapperHandlesXboxPlayStationAndNintendoSwap() {
        assertEquals("✕", GlyphMapper.label(GamepadAction.CONFIRM, GlyphStyle.PLAYSTATION))
        assertEquals("○", GlyphMapper.label(GamepadAction.BACK, GlyphStyle.PLAYSTATION))
        assertTrue(GlyphMapper.isConfirmKey(KeyEvent.KEYCODE_BUTTON_A, GlyphStyle.XBOX))
        assertTrue(GlyphMapper.isBackKey(KeyEvent.KEYCODE_BUTTON_B, GlyphStyle.XBOX))
        assertTrue(GlyphMapper.isConfirmKey(KeyEvent.KEYCODE_BUTTON_B, GlyphStyle.NINTENDO))
        assertTrue(GlyphMapper.isBackKey(KeyEvent.KEYCODE_BUTTON_A, GlyphStyle.NINTENDO))
    }
}
