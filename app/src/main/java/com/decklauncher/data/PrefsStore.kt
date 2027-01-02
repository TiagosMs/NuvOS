package com.decklauncher.data

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.os.Build
import com.decklauncher.BuildConfig
import com.decklauncher.model.*
import org.json.JSONArray
import org.json.JSONObject

data class AccentPreset(val name: String, val colorLong: Long)

object PrefsStore {
    private const val PREFS = "nuvos_v2_prefs"

    val ACCENT_PRESETS = listOf(
        AccentPreset("Oliva NuvOS", 0xFF627B56),
        AccentPreset("Azul Console", 0xFF3B82F6),
        AccentPreset("Ciano Arcade", 0xFF06B6D4),
        AccentPreset("Vermelho Switch", 0xFFEF4444),
        AccentPreset("Roxo Deck", 0xFF8B5CF6),
        AccentPreset("Âmbar Retro", 0xFFF59E0B),
        AccentPreset("Esmeralda", 0xFF10B981),
        AccentPreset("Neutro Puro", 0xFF94A3B8)
    )

    val AVATAR_COLORS = listOf(
        0xFF627B56L, 0xFF3B82F6L, 0xFFEF4444L, 0xFF8B5CF6L,
        0xFFF59E0BL, 0xFF06B6D4L, 0xFF10B981L, 0xFFEC4899L
    )

    private fun p(c: Context): SharedPreferences = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** One-time non-destructive migration from v1.1 scattered SharedPreferences files. */
    fun migrateLegacyIfNeeded(c: Context) {
        val prefs = p(c)
        if (prefs.getBoolean("migrated_v2", false)) return
        val ed = prefs.edit()

        val prof = c.getSharedPreferences("deck_profile_prefs", Context.MODE_PRIVATE)
        prof.getString("profile_name", null)?.let { ed.putString("profile_name", it) }
        ed.putInt("avatar_id", prof.getInt("avatar_id", 0))

        val theme = c.getSharedPreferences("deck_theme_prefs", Context.MODE_PRIVATE)
        theme.getString("background_mode", null)?.let { ed.putString("bg_mode", it) }
        if (theme.contains("accent_color")) ed.putLong("accent_color", theme.getLong("accent_color", ACCENT_PRESETS[0].colorLong))

        val sgdb = c.getSharedPreferences("steamgriddb_prefs", Context.MODE_PRIVATE)
        sgdb.getString("api_key", null)?.let { ed.putString("sgdb_key", it) }

        val iidb = c.getSharedPreferences("iidb_prefs", Context.MODE_PRIVATE)
        iidb.getString("iidb_api_key", null)?.let { ed.putString("iidb_key", it) }
        ed.putBoolean("theme_music_enabled", iidb.getBoolean("theme_music_enabled", true))

        val setup = c.getSharedPreferences("deck_setup_prefs", Context.MODE_PRIVATE)
        ed.putBoolean("setup_done", setup.getBoolean("setup_completed", false))
        val legacyUri = setup.getString("rom_folder_uri", null)
        val legacyName = setup.getString("rom_folder_name", null) ?: "ROMs"
        if (!legacyUri.isNullOrBlank()) {
            val arr = JSONArray().put(JSONObject().put("uri", legacyUri).put("name", legacyName))
            ed.putString("rom_folders", arr.toString())
        }

        val pinned = c.getSharedPreferences("deck_launcher_pinned_games", Context.MODE_PRIVATE)
        pinned.getStringSet("pinned_ids", null)?.let { ed.putStringSet("pinned_home_ids", it) }

        val customEmu = c.getSharedPreferences("deck_launcher_custom_emulators", Context.MODE_PRIVATE)
        customEmu.getStringSet("added_emulators", null)?.let { ed.putStringSet("custom_emu_added", it) }
        customEmu.getStringSet("removed_emulators", null)?.let { ed.putStringSet("custom_emu_removed", it) }

        val intro = c.getSharedPreferences("deck_intro_prefs", Context.MODE_PRIVATE)
        ed.putBoolean("intros_enabled", intro.getBoolean("intros_enabled", true))

        val trans = c.getSharedPreferences("deck_transition_prefs", Context.MODE_PRIVATE)
        trans.getString("launch_transition", null)?.let { ed.putString("launch_transition", it) }

        // Migrate legacy pinned shortcuts into SQLite with composite keys
        val scPrefs = c.getSharedPreferences("pinned_shortcuts_prefs", Context.MODE_PRIVATE)
        scPrefs.getString("pinned_shortcuts_list", null)?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                val db = LauncherDb.get(c)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val rid = o.getString("id")
                    val pkg = o.getString("packageName")
                    db.upsertShortcut(PinnedShortcutRecord("$pkg::$rid", rid, pkg, o.getString("label"), o.optLong("timestamp", 0L)))
                }
            }
        }

        ed.putBoolean("migrated_v2", true).apply()
    }

    // --- Profile & Appearance ---
    fun profileName(c: Context) = p(c).getString("profile_name", null)?.takeIf { it.isNotBlank() } ?: "Jogador"
    fun setProfileName(c: Context, v: String) = p(c).edit().putString("profile_name", v.trim().ifBlank { "Jogador" }).apply()
    fun avatarId(c: Context) = p(c).getInt("avatar_id", 0)
    fun setAvatarId(c: Context, v: Int) = p(c).edit().putInt("avatar_id", v).apply()
    fun backgroundMode(c: Context) = enumOrDefault(p(c).getString("bg_mode", null), BackgroundMode.IMMERSIVE)
    fun setBackgroundMode(c: Context, v: BackgroundMode) = p(c).edit().putString("bg_mode", v.name).apply()
    fun backdropBlurEnabled(c: Context) = p(c).getBoolean("backdrop_blur", true)
    fun setBackdropBlurEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("backdrop_blur", v).apply()
    fun accentColor(c: Context) = p(c).getLong("accent_color", ACCENT_PRESETS[0].colorLong)
    fun setAccentColor(c: Context, v: Long) = p(c).edit().putLong("accent_color", v).apply()
    fun launchTransition(c: Context) = enumOrDefault(p(c).getString("launch_transition", null), LaunchTransitionType.FADE)
    fun setLaunchTransition(c: Context, v: LaunchTransitionType) = p(c).edit().putString("launch_transition", v.name).apply()
    fun performanceMode(c: Context) = enumOrDefault(p(c).getString("perf_mode", null), PerformanceMode.FULL)
    fun setPerformanceMode(c: Context, v: PerformanceMode) = p(c).edit().putString("perf_mode", v.name).apply()
    fun glyphStyle(c: Context) = enumOrDefault(p(c).getString("glyph_style", null), GlyphStyle.XBOX)
    fun setGlyphStyle(c: Context, v: GlyphStyle) = p(c).edit().putString("glyph_style", v.name).apply()
    fun layoutMode(c: Context) = enumOrDefault(p(c).getString("layout_mode", null), LayoutMode.CAROUSEL)
    fun setLayoutMode(c: Context, v: LayoutMode) = p(c).edit().putString("layout_mode", v.name).apply()
    fun launcherInterface(c: Context) = enumOrDefault(p(c).getString("launcher_interface", null), LauncherInterface.NUVOS)
    fun setLauncherInterface(c: Context, v: LauncherInterface) = p(c).edit().putString("launcher_interface", v.name).apply()
    fun interfaceChosen(c: Context) = p(c).getBoolean("interface_chosen", false)
    fun setInterfaceChosen(c: Context, v: Boolean) = p(c).edit().putBoolean("interface_chosen", v).apply()
    fun coverAspectMode(c: Context) = enumOrDefault(p(c).getString("cover_aspect", null), CoverAspectMode.AUTO)
    fun setCoverAspectMode(c: Context, v: CoverAspectMode) = p(c).edit().putString("cover_aspect", v.name).apply()
    fun sortMode(c: Context) = enumOrDefault(p(c).getString("sort_mode", null), GameSortMode.RECENTS)
    fun setSortMode(c: Context, v: GameSortMode) = p(c).edit().putString("sort_mode", v.name).apply()
    fun preferredHz(c: Context) = p(c).getInt("preferred_hz", 0)
    fun setPreferredHz(c: Context, hz: Int) = p(c).edit().putInt("preferred_hz", hz).apply()

    // --- Audio & Intros ---
    fun sfxEnabled(c: Context) = p(c).getBoolean("sfx_enabled", true)
    fun setSfxEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("sfx_enabled", v).apply()
    fun themeMusicEnabled(c: Context) = p(c).getBoolean("theme_music_enabled", true)
    fun setThemeMusicEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("theme_music_enabled", v).apply()
    fun introsEnabled(c: Context) = p(c).getBoolean("intros_enabled", true)
    fun setIntrosEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("intros_enabled", v).apply()
    fun customIntroFor(c: Context, appId: String): String? = p(c).getString("intro_$appId", null)
    fun setCustomIntroFor(c: Context, appId: String, introKey: String?) = p(c).edit().apply {
        if (introKey.isNullOrBlank()) remove("intro_$appId") else putString("intro_$appId", introKey)
    }.apply()

    // --- Setup, Library, ROM Folders, Collections ---
    fun setupDone(c: Context) = p(c).getBoolean("v2_onboarding_done", false)
    fun setSetupDone(c: Context, v: Boolean) = p(c).edit().putBoolean("v2_onboarding_done", v).apply()
    fun showHidden(c: Context) = p(c).getBoolean("show_hidden", false)
    fun setShowHidden(c: Context, v: Boolean) = p(c).edit().putBoolean("show_hidden", v).apply()
    fun showAllRomsInHome(c: Context) = p(c).getBoolean("show_all_roms_home", false)
    fun setShowAllRomsInHome(c: Context, v: Boolean) = p(c).edit().putBoolean("show_all_roms_home", v).apply()

    fun customGameAdded(c: Context): Set<String> = p(c).getStringSet("custom_game_added", emptySet())?.map { it.lowercase() }?.toSet() ?: emptySet()
    fun customGameRemoved(c: Context): Set<String> = p(c).getStringSet("custom_game_removed", emptySet())?.map { it.lowercase() }?.toSet() ?: emptySet()
    fun toggleCustomGame(c: Context, pkg: String, isGame: Boolean) {
        val k = pkg.lowercase()
        val add = customGameAdded(c).toMutableSet()
        val rem = customGameRemoved(c).toMutableSet()
        if (isGame) { add.add(k); rem.remove(k) } else { add.remove(k); rem.add(k) }
        p(c).edit().putStringSet("custom_game_added", add).putStringSet("custom_game_removed", rem).apply()
    }

    private val DEFAULT_STORES = setOf(
        "com.android.vending", "com.aurora.store", "com.epicgames.portal",
        "dev.imranr.obtainium", "org.fdroid.fdroid", "com.valvesoftware.android.steam.community"
    )
    fun storePackages(c: Context): Set<String> {
        val prefs = p(c)
        return if (prefs.contains("store_packages")) prefs.getStringSet("store_packages", emptySet())?.map { it.lowercase() }?.toSet() ?: emptySet()
        else DEFAULT_STORES
    }
    fun toggleStorePackage(c: Context, pkg: String, isStore: Boolean) {
        val k = pkg.lowercase()
        val next = storePackages(c).toMutableSet().apply { if (isStore) add(k) else remove(k) }
        p(c).edit().putStringSet("store_packages", next).apply()
    }

    fun fileManagerPackage(c: Context): String? = p(c).getString("file_manager_pkg", null)?.takeIf { it.isNotBlank() }
    fun setFileManagerPackage(c: Context, pkg: String?) = p(c).edit().apply {
        if (pkg.isNullOrBlank()) remove("file_manager_pkg") else putString("file_manager_pkg", pkg)
    }.apply()

    fun customEmulatorProfiles(c: Context): List<CustomEmulatorProfile> {
        val raw = p(c).getString("custom_emu_profiles", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val pkg = o.optString("pkg").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = o.optString("name", pkg)
                val sysArr = o.optJSONArray("systems")
                val sys = (0 until (sysArr?.length() ?: 0)).mapNotNull { sysArr?.optString(it)?.takeIf { s -> s.isNotBlank() } }
                val tpl = enumOrDefault(o.optString("template"), CustomLaunchTemplate.AUTO_VIEW)
                CustomEmulatorProfile(pkg, name, sys, tpl)
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomEmulatorProfile(c: Context, profile: CustomEmulatorProfile) {
        val list = customEmulatorProfiles(c).filter { it.packageName != profile.packageName } + profile
        val arr = JSONArray()
        list.forEach { prof ->
            arr.put(JSONObject().put("pkg", prof.packageName).put("name", prof.name)
                .put("systems", JSONArray(prof.systems)).put("template", prof.template.name))
        }
        p(c).edit().putString("custom_emu_profiles", arr.toString()).apply()
        toggleCustomEmulator(c, profile.packageName, true)
        Emulators.invalidateConfigCache()
    }

    fun romFolders(c: Context): List<RomFolderEntry> {
        val raw = p(c).getString("rom_folders", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val uri = o.optString("uri").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                RomFolderEntry(uri, o.optString("name", "ROMs"))
            }
        }.getOrDefault(emptyList())
    }

    fun addRomFolder(c: Context, entry: RomFolderEntry) {
        val list = romFolders(c).filter { it.uri != entry.uri } + entry
        saveRomFolders(c, list)
    }

    fun removeRomFolder(c: Context, uri: String) = saveRomFolders(c, romFolders(c).filter { it.uri != uri })

    private fun saveRomFolders(c: Context, list: List<RomFolderEntry>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("uri", it.uri).put("name", it.displayName)) }
        p(c).edit().putString("rom_folders", arr.toString()).apply()
    }

    fun pinnedHomeIds(c: Context): Set<String> = p(c).getStringSet("pinned_home_ids", emptySet())?.toSet() ?: emptySet()
    fun setPinnedHome(c: Context, id: String, pinned: Boolean) {
        val next = pinnedHomeIds(c).toMutableSet().apply { if (pinned) add(id) else remove(id) }
        p(c).edit().putStringSet("pinned_home_ids", next).apply()
    }

    fun customEmuAdded(c: Context): Set<String> = p(c).getStringSet("custom_emu_added", emptySet())?.map { it.lowercase() }?.toSet() ?: emptySet()
    fun customEmuRemoved(c: Context): Set<String> = p(c).getStringSet("custom_emu_removed", emptySet())?.map { it.lowercase() }?.toSet() ?: emptySet()
    fun toggleCustomEmulator(c: Context, pkg: String, isEmu: Boolean) {
        val k = pkg.lowercase()
        val add = customEmuAdded(c).toMutableSet()
        val rem = customEmuRemoved(c).toMutableSet()
        if (isEmu) { add.add(k); rem.remove(k) } else { add.remove(k); rem.add(k) }
        p(c).edit().putStringSet("custom_emu_added", add).putStringSet("custom_emu_removed", rem).apply()
    }

    fun collections(c: Context): List<String> =
        p(c).getStringSet("collections", emptySet())?.sorted() ?: emptyList()

    fun addCollection(c: Context, name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val next = collections(c).toMutableSet().apply { add(clean) }
        p(c).edit().putStringSet("collections", next).apply()
    }

    fun removeCollection(c: Context, name: String) {
        val next = collections(c).toMutableSet().apply { remove(name) }
        p(c).edit().putStringSet("collections", next).apply()
    }

    // --- Scrapers & API Keys ---
    fun artworkProvider(c: Context) = enumOrDefault(p(c).getString("artwork_provider", null), ArtworkProvider.STEAMGRIDDB)
    fun setArtworkProvider(c: Context, v: ArtworkProvider) = p(c).edit().putString("artwork_provider", v.name).apply()
    fun sgdbApiKey(c: Context) = p(c).getString("sgdb_key", null)?.trim().takeUnless { it.isNullOrBlank() } ?: BuildConfig.SGDB_API_KEY.trim()
    fun setSgdbApiKey(c: Context, v: String) = p(c).edit().putString("sgdb_key", v.trim()).apply()
    fun iidbApiKey(c: Context) = p(c).getString("iidb_key", null)?.trim().takeUnless { it.isNullOrBlank() } ?: BuildConfig.IIDB_API_KEY.trim()
    fun setIidbApiKey(c: Context, v: String) = p(c).edit().putString("iidb_key", v.trim()).apply()
    fun screenScraperUser(c: Context) = p(c).getString("ss_user", "")?.trim() ?: ""
    fun screenScraperPass(c: Context) = p(c).getString("ss_pass", "")?.trim() ?: ""
    fun setScreenScraperCreds(c: Context, user: String, pass: String) =
        p(c).edit().putString("ss_user", user.trim()).putString("ss_pass", pass.trim()).apply()

    // --- Backup & Restore (excludes secret API keys for safety) ---
    fun exportBackupJson(c: Context): String = JSONObject().apply {
        put("version", 2)
        put("profileName", profileName(c))
        put("avatarId", avatarId(c))
        put("bgMode", backgroundMode(c).name)
        put("backdropBlur", backdropBlurEnabled(c))
        put("accentColor", accentColor(c))
        put("launchTransition", launchTransition(c).name)
        put("perfMode", performanceMode(c).name)
        put("glyphStyle", glyphStyle(c).name)
        put("layoutMode", layoutMode(c).name)
        put("launcherInterface", launcherInterface(c).name)
        put("coverAspect", coverAspectMode(c).name)
        put("sortMode", sortMode(c).name)
        put("sfxEnabled", sfxEnabled(c))
        put("themeMusicEnabled", themeMusicEnabled(c))
        put("introsEnabled", introsEnabled(c))
        put("pinnedHomeIds", JSONArray(pinnedHomeIds(c).toList()))
        put("customEmuAdded", JSONArray(customEmuAdded(c).toList()))
        put("customEmuRemoved", JSONArray(customEmuRemoved(c).toList()))
        put("storePackages", JSONArray(storePackages(c).toList()))
        fileManagerPackage(c)?.let { put("fileManagerPkg", it) }
        put("collections", JSONArray(collections(c)))
        put("gameMeta", LauncherDb.get(c).exportMetaJson())
    }.toString(2)

    fun importBackupJson(c: Context, raw: String): Boolean = runCatching {
        val o = JSONObject(raw)
        if (o.optInt("version", 0) < 1) return false
        val ed = p(c).edit()
        o.optString("profileName").takeIf { it.isNotBlank() }?.let { ed.putString("profile_name", it) }
        if (o.has("avatarId")) ed.putInt("avatar_id", o.optInt("avatarId", 0))
        o.optString("bgMode").takeIf { it.isNotBlank() }?.let { ed.putString("bg_mode", it) }
        if (o.has("backdropBlur")) ed.putBoolean("backdrop_blur", o.optBoolean("backdropBlur", true))
        if (o.has("accentColor")) ed.putLong("accent_color", o.optLong("accentColor"))
        o.optString("launchTransition").takeIf { it.isNotBlank() }?.let { ed.putString("launch_transition", it) }
        o.optString("perfMode").takeIf { it.isNotBlank() }?.let { ed.putString("perf_mode", it) }
        o.optString("glyphStyle").takeIf { it.isNotBlank() }?.let { ed.putString("glyph_style", it) }
        o.optString("layoutMode").takeIf { it.isNotBlank() }?.let { ed.putString("layout_mode", it) }
        o.optString("launcherInterface").takeIf { it.isNotBlank() }?.let { ed.putString("launcher_interface", it) }
        o.optString("coverAspect").takeIf { it.isNotBlank() }?.let { ed.putString("cover_aspect", it) }
        o.optString("sortMode").takeIf { it.isNotBlank() }?.let { ed.putString("sort_mode", it) }
        if (o.has("sfxEnabled")) ed.putBoolean("sfx_enabled", o.optBoolean("sfxEnabled", true))
        if (o.has("themeMusicEnabled")) ed.putBoolean("theme_music_enabled", o.optBoolean("themeMusicEnabled", true))
        if (o.has("introsEnabled")) ed.putBoolean("intros_enabled", o.optBoolean("introsEnabled", true))
        o.optJSONArray("pinnedHomeIds")?.let { ed.putStringSet("pinned_home_ids", it.toStringSet()) }
        o.optJSONArray("customEmuAdded")?.let { ed.putStringSet("custom_emu_added", it.toStringSet()) }
        o.optJSONArray("customEmuRemoved")?.let { ed.putStringSet("custom_emu_removed", it.toStringSet()) }
        o.optJSONArray("storePackages")?.let { ed.putStringSet("store_packages", it.toStringSet()) }
        o.optString("fileManagerPkg").takeIf { it.isNotBlank() }?.let { ed.putString("file_manager_pkg", it) }
        o.optJSONArray("collections")?.let { ed.putStringSet("collections", it.toStringSet()) }
        ed.apply()
        o.optJSONArray("gameMeta")?.let { LauncherDb.get(c).importMetaJson(it) }
        true
    }.getOrDefault(false)

    private fun JSONArray.toStringSet(): Set<String> =
        (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }.toSet()

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T =
        raw?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback
}

object AppClassifier {
    private val streamingGames = setOf(
        "com.limelight", "com.valvesoftware.steamlink", "com.nvidia.geforcenow",
        "com.microsoft.xcloud", "com.gamepass", "com.redphx.betterxcloud",
        "psplay.grill.com", "com.streaming.pxplay", "io.github.streetpea.chiaki",
        "app.gamenative", "com.xstreaming", "dev.nxnative", "org.t3brecomp",
        "io.github.kalasyan", "com.megabonk", "com.tj."
    )

    fun isLikelyGame(info: ApplicationInfo): Boolean {
        val pkg = info.packageName.lowercase()
        if (streamingGames.any { pkg.startsWith(it) }) return true
        @Suppress("DEPRECATION")
        if ((info.flags and ApplicationInfo.FLAG_IS_GAME) != 0) return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && info.category == ApplicationInfo.CATEGORY_GAME
    }

    fun classifyFolder(info: ApplicationInfo): FolderCategory {
        val pkg = info.packageName.lowercase()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (info.category) {
                ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_AUDIO -> return FolderCategory.MEDIA
                ApplicationInfo.CATEGORY_SOCIAL -> return FolderCategory.SOCIAL
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> return FolderCategory.PRODUCTIVITY
                ApplicationInfo.CATEGORY_IMAGE -> return FolderCategory.CREATIVE
                ApplicationInfo.CATEGORY_MAPS, ApplicationInfo.CATEGORY_NEWS -> return FolderCategory.TOOLS
            }
        }
        return when {
            pkg.contains("settings") || pkg.contains("vending") || pkg.contains("android.system") ||
                pkg.contains("launcher") || pkg.contains("files") || pkg.contains("store") -> FolderCategory.SYSTEM
            pkg.contains("youtube") || pkg.contains("spotify") || pkg.contains("netflix") ||
                pkg.contains("plex") || pkg.contains("twitch") || pkg.contains("vlc") ||
                pkg.contains("stremio") || pkg.contains("smarttube") -> FolderCategory.MEDIA
            pkg.contains("discord") || pkg.contains("whatsapp") || pkg.contains("telegram") ||
                pkg.contains("instagram") || pkg.contains("reddit") || pkg.contains("twitter") -> FolderCategory.SOCIAL
            pkg.contains("chrome") || pkg.contains("firefox") || pkg.contains("brave") ||
                pkg.contains("browser") || pkg.contains("termux") || pkg.contains("zarchiver") -> FolderCategory.TOOLS
            pkg.contains("office") || pkg.contains("docs") || pkg.contains("notion") ||
                pkg.contains("mail") || pkg.contains("calendar") -> FolderCategory.PRODUCTIVITY
            pkg.contains("photo") || pkg.contains("draw") || pkg.contains("paint") ||
                pkg.contains("camera") || pkg.contains("editor") -> FolderCategory.CREATIVE
            else -> FolderCategory.OTHER
        }
    }
}
