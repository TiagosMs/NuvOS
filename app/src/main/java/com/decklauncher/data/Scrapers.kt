package com.decklauncher.data

import android.content.Context
import android.util.Xml
import com.decklauncher.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.net.URLEncoder

object Scrapers {
    private const val SGDB_BASE = "https://www.steamgriddb.com/api/v2"
    private const val IIDB_BASE = "https://iidb-api.iisu.network/api/v1"
    private const val LIBRETRO_BASE = "https://thumbnails.libretro.com"
    private const val SS_BASE = "https://www.screenscraper.fr/api2/jeuInfos.php"
    private val LIBRETRO_BAD = Regex("[&*/:`<>?\\\\|\"]")

    private fun enc(s: String): String = URLEncoder.encode(s.trim(), "UTF-8").replace("+", "%20")
    private fun JSONObject.optStr(k: String): String? = if (isNull(k)) null else optString(k).takeIf { it.isNotBlank() }

    fun isMissingApiKey(c: Context, p: ArtworkProvider): Boolean = when (p) {
        ArtworkProvider.STEAMGRIDDB -> PrefsStore.sgdbApiKey(c).isBlank()
        ArtworkProvider.IIDB -> PrefsStore.iidbApiKey(c).isBlank()
        ArtworkProvider.SCREENSCRAPER -> PrefsStore.screenScraperUser(c).isBlank() || PrefsStore.screenScraperPass(c).isBlank()
        ArtworkProvider.LIBRETRO -> false
    }

    internal fun iidbAssetTypesFor(slot: MediaSlot): List<String> = when (slot) {
        MediaSlot.COVER -> listOf("boxart", "iisu_boxart")
        MediaSlot.HERO -> listOf("hero", "banner", "screenshot")
        MediaSlot.LOGO -> listOf("logo")
        MediaSlot.MUSIC -> listOf("soundbite")
    }

    // --- 1. Unified Game Search (User picks matched game — no blind games.first()!) ---
    suspend fun searchGames(
        context: Context,
        query: String,
        provider: ArtworkProvider,
        systemId: String? = null
    ): List<SearchGameCandidate> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        when (provider) {
            ArtworkProvider.STEAMGRIDDB -> searchSgdbGames(context, clean)
            ArtworkProvider.IIDB -> searchIidbGames(context, clean)
            ArtworkProvider.LIBRETRO -> searchLibretroGames(clean, systemId)
            ArtworkProvider.SCREENSCRAPER -> searchScreenScraperGames(context, clean, systemId)
        }
    }

    // --- 2. Unified Artwork / Soundbite Fetch for Selected Game ---
    suspend fun fetchMediaForGame(
        context: Context,
        game: SearchGameCandidate,
        slot: MediaSlot,
        systemId: String? = null
    ): List<MediaCandidate> = withContext(Dispatchers.IO) {
        when (game.provider) {
            ArtworkProvider.STEAMGRIDDB -> fetchSgdbMedia(context, game.id.toLongOrNull() ?: return@withContext emptyList(), slot)
            ArtworkProvider.IIDB -> fetchIidbMedia(context, game.id.toLongOrNull() ?: return@withContext emptyList(), slot)
            ArtworkProvider.LIBRETRO -> fetchLibretroMedia(game.title, systemId, slot)
            ArtworkProvider.SCREENSCRAPER -> fetchScreenScraperMedia(context, game.title, systemId, slot)
        }
    }

    // --- SteamGridDB ---
    private suspend fun searchSgdbGames(c: Context, query: String, useNegativeCache: Boolean = false): List<SearchGameCandidate> {
        val key = PrefsStore.sgdbApiKey(c)
        if (key.isBlank()) return emptyList()
        val negKey = "sgdb_search_${query.lowercase()}"
        val db = LauncherDb.get(c)
        if (useNegativeCache && db.isNegativelyCached(negKey)) return emptyList()

        val raw = HttpClient.getString(c, "$SGDB_BASE/search/autocomplete/${enc(query)}", mapOf("Authorization" to "Bearer $key")).getOrNull() ?: return emptyList()
        val arr = runCatching { JSONObject(raw).takeIf { it.optBoolean("success") }?.optJSONArray("data") }.getOrNull()
        if (arr == null || arr.length() == 0) { if (useNegativeCache) db.putNegativeCache(negKey); return emptyList() }
        val base = (0 until minOf(arr.length(), 12)).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val year = o.optLong("release_date", 0L).takeIf { it > 0 }?.let { java.util.Calendar.getInstance().apply { timeInMillis = it * 1000L }.get(java.util.Calendar.YEAR) }
            SearchGameCandidate(o.getLong("id").toString(), o.getString("name"), ArtworkProvider.STEAMGRIDDB, year, if (o.optBoolean("verified")) "Verificado" else null)
        }
        return coroutineScope {
            base.map { cand ->
                async {
                    val gid = cand.id.toLongOrNull() ?: return@async cand
                    val gridRaw = HttpClient.getString(c, "$SGDB_BASE/grids/game/$gid?limit=1", mapOf("Authorization" to "Bearer $key")).getOrNull()
                    val first = gridRaw?.let { runCatching { JSONObject(it).optJSONArray("data")?.optJSONObject(0) }.getOrNull() }
                    val thumb = first?.optStr("thumb")?.takeIf { HttpClient.isSafeHttpsUrl(it) } ?: first?.optStr("url")?.takeIf { HttpClient.isSafeHttpsUrl(it) }
                    cand.copy(thumbUrl = thumb)
                }
            }.awaitAll()
        }.sortedWith(compareByDescending<SearchGameCandidate> { it.thumbUrl != null }.thenByDescending { it.platform == "Verificado" })
    }

    private suspend fun fetchSgdbMedia(c: Context, gameId: Long, slot: MediaSlot): List<MediaCandidate> {
        val key = PrefsStore.sgdbApiKey(c)
        if (key.isBlank() || slot == MediaSlot.MUSIC) return emptyList()
        val ep = when (slot) { MediaSlot.COVER -> "grids/game/$gameId"; MediaSlot.HERO -> "heroes/game/$gameId"; MediaSlot.LOGO -> "logos/game/$gameId"; MediaSlot.MUSIC -> return emptyList() }
        val raw = HttpClient.getString(c, "$SGDB_BASE/$ep", mapOf("Authorization" to "Bearer $key")).getOrNull() ?: return emptyList()
        val arr = runCatching { JSONObject(raw).takeIf { it.optBoolean("success") }?.optJSONArray("data") }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optStr("url")?.takeIf { HttpClient.isSafeHttpsUrl(it) } ?: return@mapNotNull null
            val thumb = o.optStr("thumb")?.takeIf { HttpClient.isSafeHttpsUrl(it) } ?: url
            MediaCandidate(o.getLong("id").toString(), o.optStr("style") ?: "artwork", url, thumb, ArtworkProvider.STEAMGRIDDB, "${o.optInt("width")}×${o.optInt("height")}")
        }
    }

    // --- iiDB / iiSU Network ---
    private suspend fun searchIidbGames(c: Context, query: String, useNegativeCache: Boolean = false): List<SearchGameCandidate> {
        val key = PrefsStore.iidbApiKey(c)
        if (key.isBlank()) return emptyList()
        val negKey = "iidb_search_${query.lowercase()}"
        val db = LauncherDb.get(c)
        if (useNegativeCache && db.isNegativelyCached(negKey)) return emptyList()

        val raw = HttpClient.getString(c, "$IIDB_BASE/search/parents?q=${enc(query)}&limit=15", mapOf("X-API-Key" to key, "Accept" to "application/json")).getOrNull() ?: return emptyList()
        val arr = runCatching { JSONObject(raw).let { it.optJSONArray("results") ?: it.optJSONArray("candidates") } }.getOrNull()
        if (arr == null || arr.length() == 0) { if (useNegativeCache) db.putNegativeCache(negKey); return emptyList() }
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = if (o.has("parent_id")) o.optLong("parent_id") else o.optLong("id")
            val year = when { !o.isNull("initial_release_year") -> o.optInt("initial_release_year"); !o.isNull("year") -> o.optInt("year"); else -> null }
            SearchGameCandidate(id.toString(), o.optString("name"), ArtworkProvider.IIDB, year, o.optStr("primary_platform"), o.optStr("boxart_url")?.takeIf { HttpClient.isSafeHttpsUrl(it) })
        }
    }

    private suspend fun fetchIidbMedia(c: Context, parentId: Long, slot: MediaSlot): List<MediaCandidate> {
        val key = PrefsStore.iidbApiKey(c)
        if (key.isBlank()) return emptyList()
        val headers = mapOf("X-API-Key" to key, "Accept" to "application/json")
        val seen = HashSet<String>()
        val out = mutableListOf<MediaCandidate>()
        for (assetType in iidbAssetTypesFor(slot)) {
            if (assetType == "screenshot" && out.isNotEmpty()) break
            val raw = HttpClient.getString(c, "$IIDB_BASE/assets/parents/$parentId/gallery?asset_type=$assetType&limit=25", headers).getOrNull() ?: continue
            val arr = runCatching { JSONObject(raw).optJSONArray("items") }.getOrNull() ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optStr("url")?.takeIf { HttpClient.isSafeHttpsUrl(it) && seen.add(it) } ?: continue
                val thumb = o.optStr("thumbnail_url")?.takeIf { HttpClient.isSafeHttpsUrl(it) } ?: url
                val name = o.optStr("display_name") ?: "$assetType #${out.size + 1}"
                val sub = o.optInt("duration_ms", 0).takeIf { it > 0 }?.let { "${it / 1000}s" } ?: o.optStr("resolution").orEmpty()
                out.add(MediaCandidate(o.optLong("id", out.size.toLong()).toString(), name, url, thumb, ArtworkProvider.IIDB, sub))
            }
        }
        return out
    }

    // --- Libretro Thumbnails (ZERO API KEY!) ---
    fun buildLibretroUrl(systemName: String, folder: String, gameName: String): String {
        val safeGame = gameName.replace(LIBRETRO_BAD, "_").trim()
        return "$LIBRETRO_BASE/${enc(systemName)}/$folder/${enc(safeGame)}.png"
    }

    private fun searchLibretroGames(query: String, systemId: String?): List<SearchGameCandidate> {
        val sysName = PlatformRegistry.get(systemId)?.libretroSystem
        val regions = listOf("(USA)", "(World)", "(Europe)", "(Japan)", "(USA, Europe)", "")
        return regions.mapIndexed { idx, r ->
            val full = if (r.isBlank()) query else "$query $r"
            SearchGameCandidate(
                id = "lr_$idx",
                title = full,
                provider = ArtworkProvider.LIBRETRO,
                platform = sysName ?: "Multiplataforma",
                thumbUrl = sysName?.let { buildLibretroUrl(it, "Named_Boxarts", full) }
            )
        }
    }

    private suspend fun fetchLibretroMedia(title: String, systemId: String?, slot: MediaSlot): List<MediaCandidate> {
        if (slot == MediaSlot.MUSIC || slot == MediaSlot.LOGO) return emptyList()
        val folder = if (slot == MediaSlot.HERO) "Named_Snaps" else "Named_Boxarts"
        val systems = PlatformRegistry.get(systemId)?.libretroSystem?.let { listOf(it) }
            ?: PlatformRegistry.ALL.mapNotNull { it.libretroSystem }.take(8)
        return systems.mapIndexed { i, sys ->
            val url = buildLibretroUrl(sys, folder, title)
            MediaCandidate("lr_${i}_$title", title, url, url, ArtworkProvider.LIBRETRO, sys.substringAfter(" - "))
        }
    }

    // --- ScreenScraper.fr (Optional user credentials, pulls synopsis/genre/year/developer/boxart/wheel/fanart) ---
    private suspend fun searchScreenScraperGames(c: Context, query: String, systemId: String?): List<SearchGameCandidate> {
        val user = PrefsStore.screenScraperUser(c)
        val pass = PrefsStore.screenScraperPass(c)
        if (user.isBlank() || pass.isBlank()) return emptyList()
        val sysParam = PlatformRegistry.get(systemId)?.screenScraperId?.let { "&systemeid=$it" } ?: ""
        val url = "https://www.screenscraper.fr/api2/jeuRecherche.php?ssid=${enc(user)}&sspassword=${enc(pass)}&softname=NuvOS&output=json&recherche=${enc(query)}$sysParam"
        val raw = HttpClient.getString(c, url).getOrNull() ?: return emptyList()
        val arr = runCatching { JSONObject(raw).optJSONObject("response")?.optJSONArray("jeux") }.getOrNull() ?: return emptyList()
        return (0 until minOf(arr.length(), 15)).mapNotNull { i ->
            val j = arr.optJSONObject(i) ?: return@mapNotNull null
            val names = j.optJSONArray("noms")
            val title = names?.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val year = j.optJSONArray("dates")?.optJSONObject(0)?.optString("text")?.take(4)?.toIntOrNull()
            val plat = j.optJSONObject("systeme")?.optString("text")
            val medias = j.optJSONArray("medias")
            var thumb: String? = null
            if (medias != null) {
                for (mIdx in 0 until medias.length()) {
                    val mo = medias.optJSONObject(mIdx) ?: continue
                    if (mo.optString("type") in setOf("box-2D", "box-3D", "mixrbv2")) {
                        val u = mo.optString("url")
                        if (HttpClient.isSafeHttpsUrl(u)) { thumb = u; break }
                    }
                }
            }
            SearchGameCandidate(j.optString("id"), title, ArtworkProvider.SCREENSCRAPER, year, plat, thumb)
        }
    }

    private suspend fun fetchScreenScraperMedia(c: Context, title: String, systemId: String?, slot: MediaSlot): List<MediaCandidate> {
        val user = PrefsStore.screenScraperUser(c)
        val pass = PrefsStore.screenScraperPass(c)
        if (user.isBlank() || pass.isBlank() || slot == MediaSlot.MUSIC) return emptyList()
        val sysParam = PlatformRegistry.get(systemId)?.screenScraperId?.let { "&systemeid=$it" } ?: ""
        val url = "$SS_BASE?ssid=${enc(user)}&sspassword=${enc(pass)}&softname=NuvOS&output=json&romnom=${enc(title)}$sysParam"
        val raw = HttpClient.getString(c, url).getOrNull() ?: return emptyList()
        val jeu = runCatching { JSONObject(raw).optJSONObject("response")?.optJSONObject("jeu") }.getOrNull() ?: return emptyList()
        val medias = jeu.optJSONArray("medias") ?: return emptyList()
        val wanted = when (slot) {
            MediaSlot.COVER -> setOf("box-2D", "box-3D", "mixrbv2")
            MediaSlot.HERO -> setOf("fanart", "ss", "sstitle")
            MediaSlot.LOGO -> setOf("wheel", "wheel-hd")
            MediaSlot.MUSIC -> emptySet()
        }
        return (0 until medias.length()).mapNotNull { i ->
            val m = medias.optJSONObject(i) ?: return@mapNotNull null
            val type = m.optString("type")
            if (type !in wanted) return@mapNotNull null
            val mUrl = m.optString("url").takeIf { HttpClient.isSafeHttpsUrl(it) } ?: return@mapNotNull null
            MediaCandidate("${type}_$i", type, mUrl, mUrl, ArtworkProvider.SCREENSCRAPER, m.optString("region", ""))
        }
    }

    // --- Auto-Scrape Single Item (Shares sgdbGameId/iidbParentId + saves metadata!) ---
    suspend fun autoScrapeItem(context: Context, item: AppItem, missingOnly: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        val needCover = !missingOnly || MediaStore.getCoverFile(context, item.id) == null
        val needHero = !missingOnly || MediaStore.getHeroFile(context, item.id) == null
        val needLogo = !missingOnly || MediaStore.getLogoFile(context, item.id) == null
        if (!needCover && !needHero && !needLogo) return@withContext false

        var anySaved = false
        val db = LauncherDb.get(context)
        val cleanTitle = Emulators.cleanRomTitle(item.label)

        // 1. Preferred provider (iiDB or SGDB)
        if (PrefsStore.iidbApiKey(context).isNotBlank()) {
            val best = searchIidbGames(context, cleanTitle, useNegativeCache = missingOnly).firstOrNull()
            if (best != null) {
                val pid = best.id.toLongOrNull()
                db.updateMetadata(item.id) { it.copy(iidbParentId = pid, year = it.year ?: best.year) }
                if (needCover) {
                    val coverUrl = best.thumbUrl ?: pid?.let { fetchIidbMedia(context, it, MediaSlot.COVER).firstOrNull()?.url }
                    if (coverUrl != null && MediaStore.downloadAndSave(context, item.id, coverUrl, MediaSlot.COVER) != null) anySaved = true
                }
                if (pid != null) {
                    if (needHero) fetchIidbMedia(context, pid, MediaSlot.HERO).firstOrNull()?.let { if (MediaStore.downloadAndSave(context, item.id, it.url, MediaSlot.HERO) != null) anySaved = true }
                    if (needLogo) fetchIidbMedia(context, pid, MediaSlot.LOGO).firstOrNull()?.let { if (MediaStore.downloadAndSave(context, item.id, it.url, MediaSlot.LOGO) != null) anySaved = true }
                }
            }
        }

        // 2. SteamGridDB (shares single sgdbGameId for Cover + Hero + Logo!)
        if (PrefsStore.sgdbApiKey(context).isNotBlank() && (needCover && MediaStore.getCoverFile(context, item.id) == null || needHero && MediaStore.getHeroFile(context, item.id) == null || needLogo && MediaStore.getLogoFile(context, item.id) == null)) {
            val existingId = db.getMetadata(item.id).sgdbGameId
            val gid = existingId ?: searchSgdbGames(context, cleanTitle, useNegativeCache = missingOnly).firstOrNull()?.let { g ->
                g.id.toLongOrNull()?.also { parsed -> db.updateMetadata(item.id) { it.copy(sgdbGameId = parsed, year = it.year ?: g.year) } }
            }
            if (gid != null) {
                if (MediaStore.getCoverFile(context, item.id) == null) {
                    fetchSgdbMedia(context, gid, MediaSlot.COVER).firstOrNull()?.let {
                        if (MediaStore.downloadAndSave(context, item.id, it.url, MediaSlot.COVER) != null) anySaved = true
                    }
                }
                if (MediaStore.getHeroFile(context, item.id) == null) {
                    fetchSgdbMedia(context, gid, MediaSlot.HERO).firstOrNull()?.let {
                        if (MediaStore.downloadAndSave(context, item.id, it.url, MediaSlot.HERO) != null) anySaved = true
                    }
                }
                if (MediaStore.getLogoFile(context, item.id) == null) {
                    fetchSgdbMedia(context, gid, MediaSlot.LOGO).firstOrNull()?.let {
                        if (MediaStore.downloadAndSave(context, item.id, it.url, MediaSlot.LOGO) != null) anySaved = true
                    }
                }
            }
        }

        // 3. Zero-key Libretro fallback for ROMs still missing cover
        if (MediaStore.getCoverFile(context, item.id) == null && item.systemId != null) {
            val lrSys = PlatformRegistry.get(item.systemId)?.libretroSystem
            if (lrSys != null) {
                for (region in listOf("(USA)", "(World)", "(Europe)", "")) {
                    val candidate = if (region.isBlank()) cleanTitle else "$cleanTitle $region"
                    val url = buildLibretroUrl(lrSys, "Named_Boxarts", candidate)
                    if (MediaStore.downloadAndSave(context, item.id, url, MediaSlot.COVER) != null) {
                        anySaved = true
                        break
                    }
                }
            }
        }
        anySaved
    }

    fun batchScrapeFlow(context: Context, items: List<AppItem>, missingOnly: Boolean): Flow<BatchScrapeProgress> = flow {
        var matched = 0
        items.forEachIndexed { index, item ->
            emit(BatchScrapeProgress(active = true, current = index + 1, total = items.size, currentTitle = item.label, matched = matched))
            if (autoScrapeItem(context, item, missingOnly)) matched++
        }
        emit(BatchScrapeProgress(active = false, current = items.size, total = items.size, currentTitle = "Concluído", matched = matched))
    }

    // --- Local ES-DE gamelist.xml & Pegasus metadata.pegasus.txt Importer ---
    data class ImportedGameInfo(
        val fileRef: String,
        val title: String?,
        val synopsis: String?,
        val genre: String?,
        val developer: String?,
        val year: Int?,
        val coverPath: String?,
        val heroPath: String?,
        val logoPath: String?
    )

    fun parseGamelistXml(xml: String): List<ImportedGameInfo> {
        val out = mutableListOf<ImportedGameInfo>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(xml.reader())
            var event = parser.eventType
            var inGame = false
            var tag = ""
            var path = ""; var name: String? = null; var desc: String? = null
            var genre: String? = null; var dev: String? = null; var year: Int? = null
            var img: String? = null; var fanart: String? = null; var marquee: String? = null

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        tag = parser.name.lowercase()
                        if (tag == "game") {
                            inGame = true; path = ""; name = null; desc = null; genre = null; dev = null; year = null; img = null; fanart = null; marquee = null
                        }
                    }
                    XmlPullParser.TEXT -> if (inGame) {
                        val txt = parser.text?.trim().orEmpty()
                        if (txt.isNotEmpty()) when (tag) {
                            "path" -> path = txt.substringAfterLast('/')
                            "name" -> name = txt
                            "desc" -> desc = txt
                            "genre" -> genre = txt
                            "developer" -> dev = txt
                            "releasedate" -> year = txt.take(4).toIntOrNull()
                            "image", "thumbnail" -> if (img == null) img = txt
                            "fanart" -> fanart = txt
                            "marquee" -> marquee = txt
                        }
                    }
                    XmlPullParser.END_TAG -> if (parser.name.equals("game", true) && inGame) {
                        inGame = false
                        if (path.isNotBlank()) out.add(ImportedGameInfo(path, name, desc, genre, dev, year, img, fanart, marquee))
                    }
                }
                event = parser.next()
            }
        }
        return out
    }

    fun parsePegasusMetadata(text: String): List<ImportedGameInfo> {
        val out = mutableListOf<ImportedGameInfo>()
        var title: String? = null; var file: String? = null; var desc: String? = null
        var genre: String? = null; var dev: String? = null; var year: Int? = null
        var box: String? = null; var bg: String? = null; var logo: String? = null

        fun flush() {
            val f = file?.substringAfterLast('/')
            if (!f.isNullOrBlank()) out.add(ImportedGameInfo(f, title, desc, genre, dev, year, box, bg, logo))
            title = null; file = null; desc = null; genre = null; dev = null; year = null; box = null; bg = null; logo = null
        }

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isBlank() || line.startsWith('#')) continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).trim().lowercase()
            val value = line.substring(colon + 1).trim()
            when (key) {
                "game" -> { flush(); title = value }
                "file" -> file = value
                "description", "summary" -> desc = value
                "genre", "genres" -> genre = value
                "developer" -> dev = value
                "release" -> year = value.take(4).toIntOrNull()
                "assets.boxfront", "assets.box_front" -> box = value
                "assets.background" -> bg = value
                "assets.logo" -> logo = value
            }
        }
        flush()
        return out
    }

    suspend fun importLocalMetadataFromRomFolders(context: Context, roms: List<AppItem>): Int = withContext(Dispatchers.IO) {
        val romByFileName = roms.mapNotNull { r -> r.romPath?.substringAfterLast('/')?.lowercase()?.let { it to r } }.toMap()
        if (romByFileName.isEmpty()) return@withContext 0
        val db = LauncherDb.get(context)
        var imported = 0

        for (folder in PrefsStore.romFolders(context)) {
            val dir = Emulators.resolvePhysicalDir(folder.uri) ?: continue
            dir.walkTopDown().maxDepth(4).filter { it.isFile && (it.name.equals("gamelist.xml", true) || it.name.equals("metadata.pegasus.txt", true)) }
                .forEach { metaFile ->
                    val parsed = runCatching {
                        val content = metaFile.readText()
                        if (metaFile.name.endsWith(".xml", true)) parseGamelistXml(content) else parsePegasusMetadata(content)
                    }.getOrDefault(emptyList())
                    val baseDir = metaFile.parentFile ?: dir
                    for (entry in parsed) {
                        val item = romByFileName[entry.fileRef.lowercase()] ?: continue
                        db.updateMetadata(item.id) { cur ->
                            cur.copy(
                                customTitle = cur.customTitle ?: entry.title,
                                synopsis = cur.synopsis ?: entry.synopsis,
                                genre = cur.genre ?: entry.genre,
                                developer = cur.developer ?: entry.developer,
                                year = cur.year ?: entry.year
                            )
                        }
                        entry.coverPath?.let { p ->
                            val f = File(baseDir, p.removePrefix("./"))
                            if (f.exists() && MediaStore.getCoverFile(context, item.id) == null) {
                                MediaStore.decodeSampledBytes(f.readBytes(), 480, 720)?.let { b ->
                                    MediaStore.saveCoverBitmap(context, item.id, b); b.recycle()
                                }
                            }
                        }
                        entry.heroPath?.let { p ->
                            val f = File(baseDir, p.removePrefix("./"))
                            if (f.exists() && MediaStore.getHeroFile(context, item.id) == null) {
                                MediaStore.decodeSampledBytes(f.readBytes(), 1440, 810)?.let { b ->
                                    MediaStore.saveHeroBitmap(context, item.id, b); b.recycle()
                                }
                            }
                        }
                        entry.logoPath?.let { p ->
                            val f = File(baseDir, p.removePrefix("./"))
                            if (f.exists() && MediaStore.getLogoFile(context, item.id) == null) {
                                MediaStore.decodeSampledBytes(f.readBytes(), 720, 360)?.let { b ->
                                    MediaStore.saveLogoBitmap(context, item.id, b); b.recycle()
                                }
                            }
                        }
                        imported++
                    }
                }
        }
        imported
    }
}
