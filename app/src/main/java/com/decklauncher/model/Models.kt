package com.decklauncher.model

import androidx.compose.runtime.Immutable

enum class AppCategory { JOGOS, EMULADORES, APPS }
enum class ItemType { APP, ROM, CLOUD, SHORTCUT }

enum class CustomLaunchTemplate(val label: String) {
    AUTO_VIEW("Automático (VIEW + URI)"),
    VIEW_OCTET("VIEW + octet-stream (3DS/PSP)"),
    MAIN_BOOTPATH("MAIN + bootPath (PS2/PS1)"),
    MAIN_AUTOSTART("MAIN + AutoStartFile (Dolphin)"),
    MAIN_GAMEPATH("MAIN + GAMEPATH (DraStic)"),
    RETROARCH("RetroArch (LIBRETRO Core)"),
    APP_ONLY("Abrir Emulador Direto")
}

@Immutable
data class CustomEmulatorProfile(
    val packageName: String,
    val name: String,
    val systems: List<String>,
    val template: CustomLaunchTemplate = CustomLaunchTemplate.AUTO_VIEW
)

enum class FolderCategory(val id: String, val title: String) {
    SYSTEM("system", "Sistema"),
    MEDIA("media", "Mídia"),
    SOCIAL("social", "Social"),
    PRODUCTIVITY("productivity", "Produtividade"),
    TOOLS("tools", "Ferramentas"),
    CREATIVE("creative", "Criatividade"),
    OTHER("other", "Outros")
}

enum class GameSortMode(val label: String) {
    RECENTS("Recentes"),
    CUSTOM("Ordem Manual"),
    NAME_ASC("Alfabética (A–Z)"),
    MOST_PLAYED("Mais Jogados"),
    PLAYTIME("Tempo de Jogo"),
    YEAR("Ano de Lançamento")
}

enum class LayoutMode(val label: String) { CAROUSEL("Carrossel"), GRID("Grade") }

enum class LauncherInterface(val label: String) {
    NUVOS("NuvOS Clássico"),
    SWITCH_DARK("Switch 2 (Escuro)"),
    SWITCH_LIGHT("Switch 2 (Claro)")
}

enum class CoverAspectMode(val label: String) {
    AUTO("Automático"),
    PORTRAIT_2_3("Retrato 2:3"),
    SQUARE_1_1("Quadrado 1:1"),
    LANDSCAPE_4_3("Paisagem 4:3")
}

enum class PerformanceMode(val label: String) {
    FULL("Completo"),
    BALANCED("Equilibrado"),
    ECO("Econômico")
}

enum class GlyphStyle(val label: String) {
    XBOX("Xbox (A/B/X/Y)"),
    PLAYSTATION("PlayStation (✕/○/□/△)"),
    NINTENDO("Nintendo (B/A/Y/X)")
}

enum class BackgroundMode(val label: String) {
    IMMERSIVE("Imersivo (Hero)"),
    WALLPAPER("Papel de Parede"),
    SOLID("Escuro Neutro"),
    OLED("Preto OLED")
}

enum class LaunchTransitionType(val label: String) {
    FADE("Fade Escuro"),
    ZOOM("Zoom Rápido"),
    NONE("Instantâneo")
}

enum class ArtworkProvider(val label: String) {
    STEAMGRIDDB("SteamGridDB"),
    IIDB("iiDB"),
    LIBRETRO("Libretro"),
    SCREENSCRAPER("ScreenScraper")
}

enum class MediaSlot(val label: String) {
    COVER("Capa"),
    HERO("Banner / Hero"),
    LOGO("Logo 3D"),
    MUSIC("Música Tema")
}

@Immutable
data class AppItem(
    val id: String,
    val label: String,
    val packageName: String,
    val activityName: String? = null,
    val category: AppCategory = AppCategory.APPS,
    val folderCategory: FolderCategory? = null,
    val itemType: ItemType = ItemType.APP,
    val romPath: String? = null,
    val romUri: String? = null,
    val systemId: String? = null,
    val cloudUrl: String? = null,
    val coverPath: String? = null,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val collection: String? = null,
    val playSeconds: Long = 0L,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val year: Int? = null,
    val genre: String? = null,
    val developer: String? = null,
    val synopsis: String? = null,
    val emulatorOverride: String? = null,
    val retroArchCore: String? = null,
    val discPaths: List<String> = emptyList()
)

@Immutable
data class PlatformSummary(
    val systemId: String,
    val name: String,
    val shortName: String,
    val colorHex: Long,
    val romCount: Int,
    val coverPath: String?,
    val aspectRatio: Float
)

@Immutable
data class GameMetadata(
    val appId: String,
    val customTitle: String? = null,
    val synopsis: String? = null,
    val genre: String? = null,
    val developer: String? = null,
    val year: Int? = null,
    val rating: Float? = null,
    val sgdbGameId: Long? = null,
    val iidbParentId: Long? = null,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val collection: String? = null,
    val emulatorOverride: String? = null,
    val retroArchCore: String? = null,
    val playSeconds: Long = 0L,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val customOrder: Int = Int.MAX_VALUE
)

@Immutable
data class SearchGameCandidate(
    val id: String,
    val title: String,
    val provider: ArtworkProvider,
    val year: Int? = null,
    val platform: String? = null,
    val thumbUrl: String? = null
)

@Immutable
data class MediaCandidate(
    val id: String,
    val title: String,
    val url: String,
    val thumbUrl: String,
    val provider: ArtworkProvider,
    val subtitle: String = ""
)

@Immutable
data class BatchScrapeProgress(
    val active: Boolean = false,
    val current: Int = 0,
    val total: Int = 0,
    val currentTitle: String = "",
    val matched: Int = 0
)

@Immutable
data class RomFolderEntry(val uri: String, val displayName: String)
