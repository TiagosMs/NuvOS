package com.decklauncher.data

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.decklauncher.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LibrarySnapshot(
    val allItems: List<AppItem>,
    val romItems: List<AppItem>,
    val platforms: List<PlatformSummary>,
    val installedPackages: Set<String>
)

object LibraryRepository {

    suspend fun loadFullLibrary(context: Context): LibrarySnapshot = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val db = LauncherDb.get(context)
        val metaMap = db.getAllMetadata()
        val pinnedHome = PrefsStore.pinnedHomeIds(context)
        val customGamesAdd = PrefsStore.customGameAdded(context)
        val customGamesRem = PrefsStore.customGameRemoved(context)
        val usageMap = queryUsageSeconds(context)

        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            pm.queryIntentActivities(mainIntent, 0)
        }

        val installedPkgs = HashSet<String>(resolved.size)
        val appItems = mutableListOf<AppItem>()

        for (ri in resolved) {
            val ai = ri.activityInfo ?: continue
            val pkg = ai.packageName
            if (pkg == selfPkg) continue
            installedPkgs.add(pkg)

            val id = pkg
            val meta = metaMap[id]
            val rawLabel = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrBlank() } ?: pkg
            val pkgLower = pkg.lowercase()
            val isEmu = Emulators.isKnownEmulatorPackage(context, pkg)
            val isGame = !isEmu && (
                pkgLower in customGamesAdd || id in pinnedHome ||
                    (pkgLower !in customGamesRem && AppClassifier.isLikelyGame(ai.applicationInfo))
                )

            val category = when {
                isEmu -> AppCategory.EMULADORES
                isGame -> AppCategory.JOGOS
                else -> AppCategory.APPS
            }
            val folder = if (category == AppCategory.APPS) AppClassifier.classifyFolder(ai.applicationInfo) else null
            val usageSec = usageMap[pkg] ?: 0L
            val totalSec = maxOf(meta?.playSeconds ?: 0L, usageSec)

            appItems.add(
                AppItem(
                    id = id,
                    label = meta?.customTitle ?: rawLabel,
                    packageName = pkg,
                    activityName = ai.name,
                    category = category,
                    folderCategory = folder,
                    itemType = ItemType.APP,
                    coverPath = MediaStore.getCoverFile(context, id)?.absolutePath,
                    isFavorite = meta?.isFavorite ?: false,
                    isHidden = meta?.isHidden ?: false,
                    collection = meta?.collection,
                    playSeconds = totalSec,
                    playCount = meta?.playCount ?: 0,
                    lastPlayedAt = meta?.lastPlayedAt ?: 0L,
                    year = meta?.year,
                    genre = meta?.genre,
                    developer = meta?.developer,
                    synopsis = meta?.synopsis
                )
            )
        }

        val uniqueApps = appItems.distinctBy { it.id }

        // Pinned shortcuts (PinItemRequest)
        val shortcuts = ShortcutManager.getPinnedShortcuts(context).map { sc ->
            val m = metaMap[sc.compositeId]
            AppItem(
                id = sc.compositeId,
                label = m?.customTitle ?: sc.label,
                packageName = sc.packageName,
                category = AppCategory.JOGOS,
                itemType = ItemType.SHORTCUT,
                coverPath = MediaStore.getCoverFile(context, sc.compositeId)?.absolutePath,
                isFavorite = m?.isFavorite ?: false,
                isHidden = m?.isHidden ?: false,
                collection = m?.collection,
                playSeconds = m?.playSeconds ?: 0L,
                playCount = m?.playCount ?: 0,
                lastPlayedAt = m?.lastPlayedAt ?: 0L,
                year = m?.year,
                genre = m?.genre ?: "Atalho",
                synopsis = m?.synopsis
            )
        }

        // Cloud games
        val cloudItems = CloudGameManager.toAppItems(context, metaMap)

        // Incremental ROM scan
        val roms = Emulators.scanAllRoms(context, installedPkgs)
        val showAllRoms = PrefsStore.showAllRomsInHome(context)
        val homeRoms = if (showAllRoms) roms else roms.filter { it.id in pinnedHome || it.isFavorite }

        val platforms = buildPlatformSummaries(roms)
        val combined = (uniqueApps + shortcuts + cloudItems + homeRoms).distinctBy { it.id }

        LibrarySnapshot(combined, roms, platforms, installedPkgs)
    }

    fun buildPlatformSummaries(roms: List<AppItem>): List<PlatformSummary> =
        roms.filterNot { it.isHidden }
            .groupBy { it.systemId ?: "unknown" }
            .mapNotNull { (sysId, list) ->
                val spec = PlatformRegistry.get(sysId) ?: return@mapNotNull null
                PlatformSummary(
                    systemId = spec.id,
                    name = spec.name,
                    shortName = spec.shortName,
                    colorHex = spec.colorHex,
                    romCount = list.size,
                    coverPath = list.firstNotNullOfOrNull { it.coverPath },
                    aspectRatio = spec.aspectRatio
                )
            }
            .sortedByDescending { it.romCount }

    fun queryUsageSeconds(context: Context): Map<String, Long> = runCatching {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyMap()
        val end = System.currentTimeMillis()
        val start = end - 365L * 24 * 60 * 60 * 1000
        val stats = usm.queryAndAggregateUsageStats(start, end) ?: return emptyMap()
        stats.mapValues { (_, v) -> v.totalTimeInForeground / 1000L }
    }.getOrDefault(emptyMap())

    fun sortItems(
        items: List<AppItem>,
        mode: GameSortMode,
        customOrder: Map<String, Int> = emptyMap()
    ): List<AppItem> = when (mode) {
        GameSortMode.RECENTS -> items.sortedWith(
            compareByDescending<AppItem> { it.lastPlayedAt > 0L }
                .thenByDescending { it.lastPlayedAt }
                .thenBy { customOrder[it.id] ?: Int.MAX_VALUE }
                .thenBy { it.label.lowercase(Locale.getDefault()) }
        )
        GameSortMode.CUSTOM -> items.sortedWith(
            compareBy<AppItem> { customOrder[it.id] ?: Int.MAX_VALUE }
                .thenBy { it.label.lowercase(Locale.getDefault()) }
        )
        GameSortMode.NAME_ASC -> items.sortedBy { it.label.lowercase(Locale.getDefault()) }
        GameSortMode.MOST_PLAYED -> items.sortedWith(
            compareByDescending<AppItem> { it.playCount }
                .thenByDescending { it.playSeconds }
                .thenBy { it.label.lowercase(Locale.getDefault()) }
        )
        GameSortMode.PLAYTIME -> items.sortedWith(
            compareByDescending<AppItem> { it.playSeconds }
                .thenBy { it.label.lowercase(Locale.getDefault()) }
        )
        GameSortMode.YEAR -> items.sortedWith(
            compareByDescending<AppItem> { it.year ?: 0 }
                .thenBy { it.label.lowercase(Locale.getDefault()) }
        )
    }

    fun filterForTab(
        allItems: List<AppItem>,
        romItems: List<AppItem>,
        tab: Int,
        showHidden: Boolean,
        favoritesOnly: Boolean,
        activeCollection: String?
    ): List<AppItem> {
        val base = when (tab) {
            0 -> allItems.filter { it.category == AppCategory.JOGOS }
            1 -> (allItems.filter { it.category == AppCategory.JOGOS } + romItems).distinctBy { it.id }
            2 -> allItems.filter { it.category == AppCategory.EMULADORES }
            3 -> allItems.filter { it.itemType == ItemType.APP }
            else -> return emptyList()
        }
        return base.filter { item ->
            if (!showHidden && item.isHidden) return@filter false
            if ((tab == 0 || tab == 1) && favoritesOnly && !item.isFavorite) return@filter false
            if ((tab == 0 || tab == 1) && !activeCollection.isNullOrBlank() && item.collection != activeCollection) return@filter false
            true
        }
    }

    fun searchLibrary(allItems: List<AppItem>, romItems: List<AppItem>, query: String, filter: String): List<AppItem> {
        val q = query.trim().lowercase(Locale.getDefault())
        val pool = (allItems + romItems).distinctBy { it.id }.filterNot { it.isHidden }
        return pool.filter { item ->
            val filterOk = when (filter) {
                "GAMES" -> item.category == AppCategory.JOGOS && item.itemType != ItemType.ROM
                "ROMS" -> item.itemType == ItemType.ROM
                "FAV" -> item.isFavorite
                "APPS" -> item.category == AppCategory.APPS
                else -> true
            }
            if (!filterOk) return@filter false
            if (q.isBlank()) return@filter true
            item.label.lowercase(Locale.getDefault()).contains(q) ||
                (item.systemId?.lowercase()?.contains(q) == true) ||
                (PlatformRegistry.get(item.systemId)?.name?.lowercase()?.contains(q) == true) ||
                (item.genre?.lowercase()?.contains(q) == true) ||
                (item.collection?.lowercase()?.contains(q) == true)
        }.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    fun formatPlayTime(playSeconds: Long): String {
        val mins = playSeconds / 60L
        return when {
            mins <= 0L -> "0 min"
            mins < 60L -> "$mins min"
            else -> {
                val h = mins / 60L
                val m = mins % 60L
                if (m == 0L) "${h}h" else "${h}h ${m}m"
            }
        }
    }

    fun formatLastPlayed(lastPlayedAt: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (lastPlayedAt <= 0L) return "Nunca iniciado"
        val diff = (nowMs - lastPlayedAt).coerceAtLeast(0L)
        return when {
            diff < 5 * 60_000L -> "Jogado agora há pouco"
            diff < 60 * 60_000L -> "Jogado nesta hora"
            diff < 24 * 60 * 60_000L -> "Jogado hoje"
            diff < 48 * 60 * 60_000L -> "Jogado ontem"
            else -> "Jogado em " + SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(lastPlayedAt))
        }
    }
}
