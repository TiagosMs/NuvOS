package com.decklauncher.data

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.decklauncher.model.AppCategory
import com.decklauncher.model.AppItem
import com.decklauncher.model.ItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.RandomAccessFile

data class PlatformSpec(
    val id: String,
    val name: String,
    val shortName: String,
    val colorHex: Long,
    val aspectRatio: Float,
    val folderAliases: Set<String>,
    val libretroSystem: String? = null,
    val screenScraperId: Int? = null,
    val defaultRetroArchCore: String? = null
)

data class EmulatorConfig(
    val packageName: String,
    val name: String,
    val systems: List<String>,
    val extensions: Set<String>,
    val intro: String?,
    val isRetroArch: Boolean,
    val action: String?,
    val component: String?,
    val mimeType: String?,
    val dataPattern: String?,
    val extras: Map<String, String>
)

data class RetroArchCore(val soName: String, val label: String, val systems: Set<String>)

object PlatformRegistry {
    val ALL: List<PlatformSpec> = listOf(
        PlatformSpec("switch", "Nintendo Switch", "NSW", 0xFFE60012, 0.66f, setOf("switch", "nsw", "nx"), "Nintendo - Switch", 225),
        PlatformSpec("wiiu", "Wii U", "WIIU", 0xFF009AC7, 0.71f, setOf("wiiu", "wii u"), "Nintendo - Wii U", 18),
        PlatformSpec("wii", "Nintendo Wii", "WII", 0xFF009AC7, 0.71f, setOf("wii"), "Nintendo - Wii", 16, "dolphin_libretro_android.so"),
        PlatformSpec("gamecube", "GameCube", "GC", 0xFF6A5ACD, 0.71f, setOf("gc", "ngc", "gamecube"), "Nintendo - GameCube", 13, "dolphin_libretro_android.so"),
        PlatformSpec("3ds", "Nintendo 3DS", "3DS", 0xFFD12228, 0.90f, setOf("3ds", "n3ds"), "Nintendo - Nintendo 3DS", 17, "citra_libretro_android.so"),
        PlatformSpec("nds", "Nintendo DS", "NDS", 0xFF0082C8, 1.00f, setOf("nds", "ds"), "Nintendo - Nintendo DS", 15, "melonds_libretro_android.so"),
        PlatformSpec("n64", "Nintendo 64", "N64", 0xFF1E88E5, 1.38f, setOf("n64"), "Nintendo - Nintendo 64", 14, "mupen64plus_next_gles3_libretro_android.so"),
        PlatformSpec("snes", "Super Nintendo", "SNES", 0xFF7B61FF, 1.38f, setOf("snes", "sfc", "superfamicom"), "Nintendo - Super Nintendo Entertainment System", 4, "snes9x_libretro_android.so"),
        PlatformSpec("nes", "NES / Famicom", "NES", 0xFFCC2936, 0.73f, setOf("nes", "fc", "famicom"), "Nintendo - Nintendo Entertainment System", 3, "fceumm_libretro_android.so"),
        PlatformSpec("gba", "Game Boy Advance", "GBA", 0xFF7E38B7, 1.00f, setOf("gba"), "Nintendo - Game Boy Advance", 12, "mgba_libretro_android.so"),
        PlatformSpec("gbc", "Game Boy Color", "GBC", 0xFF8B5CF6, 1.00f, setOf("gbc"), "Nintendo - Game Boy Color", 10, "gambatte_libretro_android.so"),
        PlatformSpec("gb", "Game Boy", "GB", 0xFF64748B, 1.00f, setOf("gb"), "Nintendo - Game Boy", 9, "gambatte_libretro_android.so"),
        PlatformSpec("ps3", "PlayStation 3", "PS3", 0xFF1E3A8A, 0.84f, setOf("ps3"), "Sony - PlayStation 3", 59),
        PlatformSpec("ps2", "PlayStation 2", "PS2", 0xFF003791, 0.71f, setOf("ps2"), "Sony - PlayStation 2", 58),
        PlatformSpec("ps1", "PlayStation", "PS1", 0xFF6B7280, 1.00f, setOf("ps1", "psx", "playstation"), "Sony - PlayStation", 57, "swanstation_libretro_android.so"),
        PlatformSpec("psp", "PlayStation Portable", "PSP", 0xFF2672EC, 0.60f, setOf("psp"), "Sony - PlayStation Portable", 61, "ppsspp_libretro_android.so"),
        PlatformSpec("psvita", "PS Vita", "VITA", 0xFF0284C7, 0.78f, setOf("psvita", "vita"), "Sony - PlayStation Vita", 62),
        PlatformSpec("dreamcast", "Dreamcast", "DC", 0xFFF97316, 1.00f, setOf("dc", "dreamcast"), "Sega - Dreamcast", 23, "flycast_libretro_android.so"),
        PlatformSpec("saturn", "Sega Saturn", "SAT", 0xFF334155, 0.71f, setOf("saturn", "sat"), "Sega - Saturn", 22, "yabasanshiro_libretro_android.so"),
        PlatformSpec("genesis", "Mega Drive / Genesis", "MD", 0xFF1D4ED8, 0.72f, setOf("md", "megadrive", "genesis"), "Sega - Mega Drive - Genesis", 1, "genesis_plus_gx_libretro_android.so"),
        PlatformSpec("sms", "Master System / GG", "SMS", 0xFFDC2626, 0.72f, setOf("sms", "mastersystem", "gg", "gamegear"), "Sega - Master System - Mark III", 2, "genesis_plus_gx_libretro_android.so"),
        PlatformSpec("xbox", "Xbox Clássico", "XBOX", 0xFF107C10, 0.71f, setOf("xbox", "xbox_classic"), "Microsoft - Xbox", 32),
        PlatformSpec("arcade", "Arcade / FBNeo", "ARC", 0xFFEAB308, 0.72f, setOf("arcade", "mame", "fbneo", "fba", "neogeo"), "FBNeo - Arcade Games", 75, "fbneo_libretro_android.so"),
        PlatformSpec("pce", "PC Engine", "PCE", 0xFFEA580C, 1.00f, setOf("pce", "pcengine", "tg16"), "NEC - PC Engine - TurboGrafx 16", 31, "mednafen_pce_fast_libretro_android.so"),
        PlatformSpec("atari2600", "Atari 2600", "2600", 0xFFB45309, 0.73f, setOf("atari", "atari2600"), "Atari - 2600", 26, "stella_libretro_android.so"),
        PlatformSpec("wonderswan", "WonderSwan", "WS", 0xFF0EA5E9, 0.75f, setOf("ws", "wsc", "wonderswan"), "Bandai - WonderSwan Color", 46, "mednafen_wswan_libretro_android.so"),
        PlatformSpec("pico8", "PICO-8", "P8", 0xFFFF004D, 1.00f, setOf("pico8", "pico-8"), null, null, "fake08_libretro_android.so"),
        PlatformSpec("pc", "PC / Windows", "PC", 0xFF475569, 0.67f, setOf("pc", "windows", "dos"), "DOS", 135)
    )

    private val byId = ALL.associateBy { it.id }

    fun get(systemId: String?): PlatformSpec? = systemId?.let { byId[it.lowercase()] }

    val RETROARCH_CORES = listOf(
        RetroArchCore("snes9x_libretro_android.so", "Snes9x (SNES)", setOf("snes")),
        RetroArchCore("bsnes_libretro_android.so", "bsnes (SNES)", setOf("snes")),
        RetroArchCore("fceumm_libretro_android.so", "FCEUmm (NES)", setOf("nes")),
        RetroArchCore("nestopia_libretro_android.so", "Nestopia (NES)", setOf("nes")),
        RetroArchCore("mgba_libretro_android.so", "mGBA (GBA/GB/GBC)", setOf("gba", "gb", "gbc")),
        RetroArchCore("gambatte_libretro_android.so", "Gambatte (GB/GBC)", setOf("gb", "gbc")),
        RetroArchCore("mupen64plus_next_gles3_libretro_android.so", "Mupen64Plus-Next (N64)", setOf("n64")),
        RetroArchCore("parallel_n64_libretro_android.so", "ParaLLEl N64", setOf("n64")),
        RetroArchCore("melonds_libretro_android.so", "melonDS (NDS)", setOf("nds")),
        RetroArchCore("desmume_libretro_android.so", "DeSmuME (NDS)", setOf("nds")),
        RetroArchCore("citra_libretro_android.so", "Citra (3DS)", setOf("3ds")),
        RetroArchCore("swanstation_libretro_android.so", "SwanStation (PS1)", setOf("ps1")),
        RetroArchCore("pcsx_rearmed_libretro_android.so", "PCSX-ReARMed (PS1)", setOf("ps1")),
        RetroArchCore("ppsspp_libretro_android.so", "PPSSPP (PSP)", setOf("psp")),
        RetroArchCore("genesis_plus_gx_libretro_android.so", "Genesis Plus GX (MD/SMS/GG)", setOf("genesis", "sms")),
        RetroArchCore("picodrive_libretro_android.so", "PicoDrive (MD/32X)", setOf("genesis", "sms")),
        RetroArchCore("flycast_libretro_android.so", "Flycast (Dreamcast/Naomi)", setOf("dreamcast", "arcade")),
        RetroArchCore("yabasanshiro_libretro_android.so", "YabaSanshiro (Saturn)", setOf("saturn")),
        RetroArchCore("fbneo_libretro_android.so", "FinalBurn Neo (Arcade)", setOf("arcade")),
        RetroArchCore("mame2003_plus_libretro_android.so", "MAME 2003-Plus (Arcade)", setOf("arcade")),
        RetroArchCore("mednafen_pce_fast_libretro_android.so", "Beetle PCE Fast", setOf("pce")),
        RetroArchCore("stella_libretro_android.so", "Stella (Atari 2600)", setOf("atari2600")),
        RetroArchCore("mednafen_wswan_libretro_android.so", "Beetle WonderSwan", setOf("wonderswan")),
        RetroArchCore("fake08_libretro_android.so", "FAKE-08 (PICO-8)", setOf("pico8")),
        RetroArchCore("dolphin_libretro_android.so", "Dolphin (GC/Wii)", setOf("gamecube", "wii"))
    )

    fun coresForSystem(systemId: String?): List<RetroArchCore> =
        if (systemId.isNullOrBlank()) RETROARCH_CORES
        else RETROARCH_CORES.filter { systemId in it.systems }.ifEmpty { RETROARCH_CORES }
}

object Emulators {
    private val ALLOWED_ACTIONS = setOf(
        Intent.ACTION_VIEW,
        Intent.ACTION_MAIN,
        "me.magnum.melonds.LAUNCH_ROM"
    )
    private val FORBIDDEN_PACKAGES = setOf(
        "com.android.settings", "com.android.systemui", "com.android.shell",
        "com.android.packageinstaller", "com.google.android.packageinstaller"
    )
    val ALL_EXTENSIONS = setOf(
        "iso", "cso", "pbp", "chd", "cue", "m3u", "bin", "gz", "img", "ecm",
        "gcm", "wbfs", "rvz", "ciso", "gcz", "dol", "wad",
        "wua", "wux", "wud", "rpx", "wuhb",
        "nds", "dsi", "3ds", "cci", "cxi", "cia", "z3ds", "3dsx",
        "nsp", "xci", "nca", "nro",
        "sfc", "smc", "nes", "fds", "gba", "gb", "gbc",
        "n64", "z64", "v64",
        "md", "gen", "smd", "sms", "gg", "pce", "a26", "ws", "wsc",
        "cdi", "gdi", "mds", "vpk", "xbe", "xiso", "p8", "zip", "7z"
    )

    private val LEADING_NUM = Regex("^\\d+[\\s._-]+")
    private val BRACKETS = Regex("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]")
    private val MULTI_SPACE = Regex("\\s+")
    private val DISC_REGEX = Regex("(?i)[\\(\\[\\s_-]*(?:disc|disk|cd|side)\\s*(\\d+)[\\)\\]]*")
    private val CUE_FILE_REGEX = Regex("FILE\\s+\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val UNSAFE_PATH_CHARS = Regex("[\\\\:*?\"<>|]")

    @Volatile private var cachedConfigs: List<EmulatorConfig>? = null

    fun invalidateConfigCache() { cachedConfigs = null }

    fun loadConfigs(context: Context): List<EmulatorConfig> {
        cachedConfigs?.let { return it }
        synchronized(this) {
            cachedConfigs?.let { return it }
            val bundled = runCatching {
                context.assets.open("emulators.json").bufferedReader().use { parseConfigsJson(it.readText(), isExternal = false) }
            }.getOrDefault(emptyList())

            val extFile = File(Environment.getExternalStorageDirectory(), "Launcher/emulators.json")
            val external = if (extFile.exists() && extFile.isFile && extFile.length() in 2..(256 * 1024)) {
                runCatching { parseConfigsJson(extFile.readText(), isExternal = true) }.getOrDefault(emptyList())
            } else emptyList()

            val merged = LinkedHashMap<String, EmulatorConfig>()
            bundled.forEach { merged[it.packageName] = it }
            external.forEach { merged[it.packageName] = it }
            PrefsStore.customEmulatorProfiles(context).forEach { prof ->
                merged[prof.packageName] = profileToConfig(prof)
            }
            return merged.values.toList().also { cachedConfigs = it }
        }
    }

    private fun profileToConfig(p: com.decklauncher.model.CustomEmulatorProfile): EmulatorConfig {
        val sys = p.systems.ifEmpty { listOf("ps2", "ps1", "psp", "gba", "snes", "nds", "3ds", "gamecube", "wii", "wiiu", "switch", "xbox") }
        val (action, mime, data, extras, isRa) = when (p.template) {
            com.decklauncher.model.CustomLaunchTemplate.AUTO_VIEW -> Quint(Intent.ACTION_VIEW, null, "{uri}", emptyMap(), false)
            com.decklauncher.model.CustomLaunchTemplate.VIEW_OCTET -> Quint(Intent.ACTION_VIEW, "application/octet-stream", "{uri}", emptyMap(), false)
            com.decklauncher.model.CustomLaunchTemplate.MAIN_BOOTPATH -> Quint(Intent.ACTION_MAIN, null, null, mapOf("bootPath" to "{path}"), false)
            com.decklauncher.model.CustomLaunchTemplate.MAIN_AUTOSTART -> Quint(Intent.ACTION_MAIN, null, null, mapOf("AutoStartFile" to "{uri}"), false)
            com.decklauncher.model.CustomLaunchTemplate.MAIN_GAMEPATH -> Quint(Intent.ACTION_MAIN, null, null, mapOf("GAMEPATH" to "{path}"), false)
            com.decklauncher.model.CustomLaunchTemplate.RETROARCH -> Quint(
                Intent.ACTION_MAIN, null, null,
                mapOf("ROM" to "{path}", "LIBRETRO" to "/data/data/${p.packageName}/cores/{core}"),
                true
            )
            com.decklauncher.model.CustomLaunchTemplate.APP_ONLY -> Quint(Intent.ACTION_MAIN, null, null, emptyMap(), false)
        }
        return EmulatorConfig(p.packageName, p.name, sys, ALL_EXTENSIONS, sys.firstOrNull(), isRa, action, null, mime, data, extras)
    }

    private data class Quint<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

    /** Validated parser — fixes P0 optString("") bug and blocks untrusted external intent injection. */
    fun parseConfigsJson(jsonStr: String, isExternal: Boolean): List<EmulatorConfig> {
        val arr = JSONArray(jsonStr)
        val limit = if (isExternal) minOf(arr.length(), 100) else arr.length()
        val list = mutableListOf<EmulatorConfig>()
        for (i in 0 until limit) {
            val o = arr.optJSONObject(i) ?: continue
            val pkg = o.optString("package").trim()
            val name = o.optString("name").trim()
            if (pkg.isBlank() || name.isBlank()) continue
            if (isExternal && (pkg in FORBIDDEN_PACKAGES || pkg.startsWith("com.android."))) continue

            val systems = o.optJSONArray("systems")?.let { a ->
                (0 until a.length()).mapNotNull { a.optString(it).lowercase().takeIf { s -> s.isNotBlank() } }
            }.orEmpty()
            val exts = o.optJSONArray("extensions")?.let { a ->
                (0 until a.length()).mapNotNull { a.optString(it).lowercase().takeIf { s -> s.isNotBlank() } }.toSet()
            }.orEmpty()

            val launch = o.optJSONObject("launch")
            val action = launch?.optString("action")?.takeIf { it.isNotBlank() }
            if (isExternal && action != null && action !in ALLOWED_ACTIONS) continue

            val component = launch?.optString("component")?.takeIf { it.isNotBlank() }
            if (component != null) {
                val parts = component.split('/')
                if (parts.size != 2 || parts[0] != pkg) continue
            }

            val extras = LinkedHashMap<String, String>()
            launch?.optString("bootPath")?.takeIf { it.isNotBlank() }?.let { extras["bootPath"] = it }
            launch?.optString("uriExtra")?.takeIf { it.isNotBlank() }?.let { extras[it] = "{uri}" }
            launch?.optJSONObject("extras")?.let { exObj ->
                val keys = exObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    exObj.optString(k).takeIf { it.isNotBlank() }?.let { extras[k] = it }
                }
            }

            list.add(
                EmulatorConfig(
                    packageName = pkg,
                    name = name,
                    systems = systems,
                    extensions = exts,
                    intro = o.optString("intro").takeIf { it.isNotBlank() },
                    isRetroArch = o.optBoolean("isRetroArch", pkg.startsWith("com.retroarch")),
                    action = action,
                    component = component,
                    mimeType = launch?.optString("type")?.takeIf { it.isNotBlank() },
                    dataPattern = launch?.optString("data")?.takeIf { it.isNotBlank() },
                    extras = extras
                )
            )
        }
        return list
    }

    fun isKnownEmulatorPackage(context: Context, packageName: String): Boolean {
        val pkg = packageName.lowercase()
        if (pkg in PrefsStore.customEmuRemoved(context)) return false
        if (pkg in PrefsStore.customEmuAdded(context)) return true
        return loadConfigs(context).any { it.packageName.equals(pkg, ignoreCase = true) }
    }

    fun cleanRomTitle(fileName: String): String {
        val base = fileName.substringBeforeLast('.')
        return base
            .replace('_', ' ')
            .replace(LEADING_NUM, "")
            .replace(BRACKETS, "")
            .replace(DISC_REGEX, "")
            .let { t ->
                when {
                    t.endsWith(", The", ignoreCase = true) -> "The " + t.dropLast(5)
                    t.endsWith(", A", ignoreCase = true) -> "A " + t.dropLast(3)
                    else -> t
                }
            }
            .replace(MULTI_SPACE, " ")
            .trim()
            .ifBlank { base }
    }

    fun extractDiscInfo(fileName: String): Pair<String?, Int> {
        val m = DISC_REGEX.find(fileName) ?: return null to 1
        val num = m.groupValues.getOrNull(1)?.toIntOrNull() ?: 1
        return cleanRomTitle(fileName).lowercase() to num
    }

    fun detectSystem(fileName: String, folderHint: String?, file: File? = null): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val folderSys = detectSystemFromFolder(folderHint)
        when (ext) {
            "nds", "dsi" -> return "nds"
            "3ds", "cci", "cxi", "cia", "z3ds", "3dsx" -> return "3ds"
            "nsp", "xci", "nca", "nro" -> return "switch"
            "wua", "wux", "wud", "rpx", "wuhb" -> return "wiiu"
            "sfc", "smc" -> return "snes"
            "nes", "fds" -> return "nes"
            "gba" -> return "gba"
            "gbc" -> return "gbc"
            "gb" -> return "gb"
            "n64", "z64", "v64" -> return "n64"
            "md", "gen", "smd" -> return "genesis"
            "sms", "gg" -> return "sms"
            "pce" -> return "pce"
            "a26" -> return "atari2600"
            "ws", "wsc" -> return "wonderswan"
            "cdi", "gdi" -> return "dreamcast"
            "mds" -> return "saturn"
            "vpk" -> return "psvita"
            "xbe", "xiso" -> return "xbox"
            "p8" -> return "pico8"
            "gcm" -> return "gamecube"
            "wbfs" -> return "wii"
            "rvz", "gcz", "ciso", "dol", "wad" -> return if (folderSys == "wii") "wii" else "gamecube"
            "cso" -> return if (folderSys == "ps2") "ps2" else "psp"
            "pbp" -> return if (folderSys == "ps1") "ps1" else "psp"
        }
        if (folderSys != null) return folderSys
        if (file != null && ext in setOf("iso", "bin", "chd")) {
            detectFromHeader(file)?.let { return it }
        }
        return when (ext) {
            "zip", "7z" -> "arcade"
            "cue", "m3u", "img", "ecm" -> "ps1"
            "iso", "chd", "gz" -> "ps2"
            else -> "unknown"
        }
    }

    fun detectSystemFromFolder(folderPath: String?): String? {
        if (folderPath.isNullOrBlank()) return null
        val segments = folderPath.lowercase().split('/', '\\', ':').reversed()
        for (seg in segments) {
            PlatformRegistry.ALL.firstOrNull { seg in it.folderAliases }?.let { return it.id }
        }
        return null
    }

    private fun detectFromHeader(file: File): String? = runCatching {
        if (!file.exists() || !file.canRead() || file.length() < 64) return null
        RandomAccessFile(file, "r").use { raf ->
            val buf = ByteArray(minOf(file.length(), 65536L).toInt())
            raf.readFully(buf)
            if (buf.size > 0x20 && buf[0x18] == 0x5D.toByte() && buf[0x19] == 0x1C.toByte() && buf[0x1A] == 0x9E.toByte() && buf[0x1B] == 0xA3.toByte()) return "wii"
            if (buf.size > 0x20 && buf[0x1C] == 0xC2.toByte() && buf[0x1D] == 0x33.toByte() && buf[0x1E] == 0x9F.toByte() && buf[0x1F] == 0x3D.toByte()) return "gamecube"
            val text = String(buf, Charsets.ISO_8859_1)
            when {
                text.contains("PSP GAME") || text.contains("UMD_DATA.BIN") -> "psp"
                text.contains("PLAYSTATION") -> if (file.length() > 750L * 1024 * 1024) "ps2" else "ps1"
                text.contains("SEGA SEGASATURN") -> "saturn"
                text.contains("SEGA SEGAKATANA") -> "dreamcast"
                else -> null
            }
        }
    }.getOrNull()

    fun parseCueReferencedBins(cueContent: String): Set<String> =
        CUE_FILE_REGEX.findAll(cueContent).map { it.groupValues[1].substringAfterLast('/').substringAfterLast('\\').lowercase() }.toSet()

    fun parseM3uEntries(m3uContent: String): Set<String> =
        m3uContent.lineSequence().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith('#') }
            .map { it.substringAfterLast('/').substringAfterLast('\\').lowercase() }.toSet()

    /** Resolves SAF tree URI to a physical file when on primary/SD storage, else null (uses SAF DocumentFile). */
    fun resolvePhysicalDir(treeUriStr: String): File? = runCatching {
        val decoded = Uri.decode(treeUriStr)
        val marker = "/tree/"
        val docId = decoded.substringAfter(marker, "")
        if (docId.isBlank()) return null
        val colon = docId.indexOf(':')
        if (colon <= 0) return null
        val volume = docId.substring(0, colon)
        val rel = docId.substring(colon + 1).trimStart('/')
        val base = if (volume.equals("primary", ignoreCase = true)) {
            Environment.getExternalStorageDirectory()
        } else {
            File("/storage/$volume")
        }
        val target = if (rel.isBlank()) base else File(base, rel)
        target.takeIf { it.exists() && it.isDirectory && it.canRead() }
    }.getOrNull()

    /** Incremental multi-folder ROM scan (supports SAF DocumentFile + microSD + .cue/.m3u dedup + multi-disc). */
    suspend fun scanAllRoms(
        context: Context,
        installedPackages: Set<String>
    ): List<AppItem> = withContext(Dispatchers.IO) {
        val db = LauncherDb.get(context)
        val cached = db.getAllIndexedRoms()
        val configs = loadConfigs(context)
        val folders = PrefsStore.romFolders(context)

        val discovered = mutableListOf<IndexedRom>()
        val hiddenAuxFiles = mutableSetOf<String>()

        if (folders.isNotEmpty()) {
            for (folder in folders) {
                val phys = resolvePhysicalDir(folder.uri)
                if (phys != null) {
                    scanPhysicalDir(phys, cached, discovered, hiddenAuxFiles)
                } else {
                    val tree = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(folder.uri)) }.getOrNull()
                    if (tree != null && tree.exists()) {
                        scanSafTree(context, tree, folder.displayName, cached, discovered, hiddenAuxFiles, depth = 0)
                    }
                }
            }
        } else {
            // Sensible default ROMs directories (including /sdcard/emulacao/Roms!)
            val ext = Environment.getExternalStorageDirectory()
            listOf("emulacao/Roms", "Emulacao/Roms", "emulacao", "ROMs", "Roms", "Games", "Emulation/roms", "RetroArch/roms").forEach { sub ->
                val dir = File(ext, sub)
                if (dir.exists() && dir.isDirectory && dir.canRead()) {
                    scanPhysicalDir(dir, cached, discovered, hiddenAuxFiles)
                }
            }
        }

        // Filter out .bin/.cue tracks referenced by .cue / .m3u playlists
        val filtered = discovered.filterNot { rom ->
            val fname = rom.path.substringAfterLast('/').lowercase()
            fname in hiddenAuxFiles
        }
        db.replaceRomIndex(filtered)

        // Group multi-disc titles into a single AppItem with discPaths
        val grouped = LinkedHashMap<String, MutableList<IndexedRom>>()
        for (r in filtered) {
            val key = if (r.discGroup != null) "${r.systemId}::${r.discGroup}" else r.path
            grouped.getOrPut(key) { mutableListOf() }.add(r)
        }

        val allMeta = db.getAllMetadata()
        grouped.values.map { group ->
            val sortedDiscs = group.sortedBy { it.discNum }
            val primary = sortedDiscs.first()
            val stableId = "rom_${MediaStore.safeKey(primary.path)}"
            val meta = allMeta[stableId]
            val emuPkg = meta?.emulatorOverride?.takeIf { it in installedPackages }
                ?: pickBestEmulator(primary.systemId, primary.path.substringAfterLast('.', "").lowercase(), configs, installedPackages)
                ?: ""
            AppItem(
                id = stableId,
                label = meta?.customTitle ?: primary.title,
                packageName = emuPkg,
                category = AppCategory.JOGOS,
                itemType = ItemType.ROM,
                romPath = primary.path,
                romUri = primary.uri,
                systemId = primary.systemId,
                coverPath = MediaStore.getCoverFile(context, stableId)?.absolutePath,
                isFavorite = meta?.isFavorite ?: false,
                isHidden = meta?.isHidden ?: false,
                collection = meta?.collection,
                playSeconds = meta?.playSeconds ?: 0L,
                playCount = meta?.playCount ?: 0,
                lastPlayedAt = meta?.lastPlayedAt ?: 0L,
                year = meta?.year,
                genre = meta?.genre,
                developer = meta?.developer,
                synopsis = meta?.synopsis,
                emulatorOverride = meta?.emulatorOverride,
                retroArchCore = meta?.retroArchCore,
                discPaths = if (sortedDiscs.size > 1) sortedDiscs.map { it.path } else emptyList()
            )
        }
    }

    private fun scanPhysicalDir(
        root: File,
        cached: Map<String, IndexedRom>,
        out: MutableList<IndexedRom>,
        hiddenAux: MutableSet<String>
    ) {
        val files = root.walkTopDown().maxDepth(6).filter { it.isFile && !it.name.startsWith('.') }.toList()
        // Pass 1: collect .m3u and .cue referenced tracks so .bin audio tracks are deduplicated
        for (f in files) {
            when (f.extension.lowercase()) {
                "cue" -> runCatching { hiddenAux.addAll(parseCueReferencedBins(f.readText())) }
                "m3u" -> runCatching { hiddenAux.addAll(parseM3uEntries(f.readText())) }
            }
        }
        // Pass 2: incremental index check (size + mtime)
        for (f in files) {
            val ext = f.extension.lowercase()
            if (ext !in ALL_EXTENSIONS) continue
            val path = f.absolutePath
            val size = f.length()
            val mtime = f.lastModified()
            val prev = cached[path]
            if (prev != null && prev.size == size && prev.mtime == mtime) {
                out.add(prev)
            } else {
                val sys = detectSystem(f.name, f.parentFile?.absolutePath, f)
                if (sys == "unknown") continue
                val (dg, dn) = extractDiscInfo(f.name)
                out.add(IndexedRom(path, null, size, mtime, sys, cleanRomTitle(f.name), dg, dn))
            }
        }
    }

    private fun scanSafTree(
        context: Context,
        dir: DocumentFile,
        folderHint: String,
        cached: Map<String, IndexedRom>,
        out: MutableList<IndexedRom>,
        hiddenAux: MutableSet<String>,
        depth: Int
    ) {
        if (depth > 5) return
        val children = dir.listFiles()
        for (c in children) {
            val name = c.name ?: continue
            if (name.startsWith('.')) continue
            if (c.isDirectory) {
                scanSafTree(context, c, "$folderHint/$name", cached, out, hiddenAux, depth + 1)
                continue
            }
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext == "cue" || ext == "m3u") {
                runCatching {
                    context.contentResolver.openInputStream(c.uri)?.bufferedReader()?.use { r ->
                        val text = r.readText()
                        if (ext == "cue") hiddenAux.addAll(parseCueReferencedBins(text))
                        else hiddenAux.addAll(parseM3uEntries(text))
                    }
                }
            }
            if (ext !in ALL_EXTENSIONS) continue
            val key = c.uri.toString()
            val size = c.length()
            val mtime = c.lastModified()
            val prev = cached[key]
            if (prev != null && prev.size == size && prev.mtime == mtime) {
                out.add(prev)
            } else {
                val sys = detectSystem(name, folderHint, null)
                if (sys == "unknown") continue
                val (dg, dn) = extractDiscInfo(name)
                out.add(IndexedRom(key, key, size, mtime, sys, cleanRomTitle(name), dg, dn))
            }
        }
    }

    fun pickBestEmulator(
        systemId: String,
        ext: String,
        configs: List<EmulatorConfig>,
        installedPackages: Set<String>
    ): String? {
        val installed = configs.filter { it.packageName in installedPackages }
        // Prefer standalone emulator matching system + extension before RetroArch
        installed.firstOrNull { !it.isRetroArch && systemId in it.systems && ext in it.extensions }?.let { return it.packageName }
        installed.firstOrNull { !it.isRetroArch && systemId in it.systems }?.let { return it.packageName }
        installed.firstOrNull { it.isRetroArch && systemId in it.systems }?.let { return it.packageName }
        return installed.firstOrNull { ext in it.extensions }?.packageName
    }

    /** Builds a validated, FileProvider/SAF-safe launch intent (supports RetroArch LIBRETRO + extras map). */
    fun buildLaunchIntent(
        context: Context,
        item: AppItem,
        overridePath: String? = null
    ): Intent? {
        val rawPath = overridePath ?: item.romPath ?: return null
        val pkg = item.emulatorOverride?.takeIf { it.isNotBlank() } ?: item.packageName
        if (pkg.isBlank()) return null

        val config = loadConfigs(context).firstOrNull { it.packageName == pkg }
        val isContentUri = rawPath.startsWith("content://")
        val file = if (!isContentUri) File(rawPath) else null
        if (file != null && !file.exists()) return null

        val contentUri: Uri = when {
            isContentUri -> Uri.parse(rawPath)
            item.romUri?.startsWith("content://") == true -> Uri.parse(item.romUri)
            else -> runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file!!)
            }.getOrElse { Uri.parse("file://${file!!.absolutePath}") }
        }
        val pathStr = file?.absolutePath ?: rawPath
        val coreName = item.retroArchCore?.takeIf { it.isNotBlank() }
            ?: PlatformRegistry.get(item.systemId)?.defaultRetroArchCore
            ?: "snes9x_libretro_android.so"

        val action = config?.action ?: Intent.ACTION_VIEW
        val intent = Intent(action).apply {
            setPackage(pkg)
            config?.component?.split('/')?.takeIf { it.size == 2 }?.let { (p, cls) -> component = ComponentName(p, cls) }
            config?.extras?.forEach { (k, tmpl) ->
                putExtra(k, tmpl.replace("{path}", pathStr).replace("{uri}", contentUri.toString()).replace("{core}", coreName))
            }
            when {
                config?.mimeType != null -> setDataAndType(contentUri, config.mimeType)
                config?.dataPattern != null || config == null -> data = contentUri
            }
            if (contentUri.scheme == "content") clipData = ClipData.newRawUri(null, contentUri)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        if (contentUri.scheme == "content") {
            runCatching { context.grantUriPermission(pkg, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            if (file != null) grantSiblingRomPermissions(context, pkg, file)
        }
        return intent
    }

    private fun grantSiblingRomPermissions(context: Context, pkg: String, file: File) {
        val dir = file.parentFile ?: return
        val siblings = when (file.extension.lowercase()) {
            "wbfs" -> (1..3).map { File(dir, "${file.nameWithoutExtension}.wbf$it") }.filter { it.exists() }
            "cue" -> runCatching { parseCueReferencedBins(file.readText()) }.getOrDefault(emptySet()).mapNotNull { n -> dir.listFiles()?.firstOrNull { it.name.equals(n, true) } }
            else -> emptyList()
        }
        siblings.forEach { sib ->
            runCatching { context.grantUriPermission(pkg, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sib), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    fun launchRom(context: Context, item: AppItem, options: Bundle? = null, overridePath: String? = null): Boolean {
        val rawPath = overridePath ?: item.romPath ?: return false
        val pkg = item.emulatorOverride?.takeIf { it.isNotBlank() } ?: item.packageName
        if (pkg.isBlank()) return false
        buildLaunchIntent(context, item, overridePath)?.let { if (tryStart(context, it, options)) return true }

        val file = if (!rawPath.startsWith("content://")) File(rawPath) else null
        val contentUri = when {
            rawPath.startsWith("content://") -> Uri.parse(rawPath)
            item.romUri?.startsWith("content://") == true -> Uri.parse(item.romUri)
            file != null && file.exists() -> runCatching { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file) }.getOrNull()
            else -> null
        }
        if (contentUri != null) {
            runCatching { context.grantUriPermission(pkg, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val candidates = listOf(
                Intent(Intent.ACTION_VIEW).setPackage(pkg).setDataAndType(contentUri, "*/*"),
                Intent(Intent.ACTION_VIEW).setPackage(pkg).setDataAndType(contentUri, "application/octet-stream"),
                Intent(Intent.ACTION_VIEW, contentUri).setPackage(pkg)
            )
            for (cand in candidates) {
                cand.clipData = ClipData.newRawUri(null, contentUri)
                cand.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                if (tryStart(context, cand, options)) return true
            }
        }
        val launchApp = context.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        return tryStart(context, launchApp, options)
    }

    private fun tryStart(context: Context, intent: Intent, options: Bundle?): Boolean = runCatching {
        if (options != null) context.startActivity(intent, options) else context.startActivity(intent)
        true
    }.getOrDefault(false)

    // --- Safe RomOrganizer (Never overwrites existing targets, keeps .cue + .bin paired!) ---
    data class OrganizeMove(val source: File, val destination: File, val systemId: String)

    fun planRomOrganization(rootDir: File): List<OrganizeMove> {
        if (!rootDir.exists() || !rootDir.isDirectory) return emptyList()
        val files = rootDir.listFiles()?.filter { it.isFile && !it.name.startsWith('.') }.orEmpty()
        val cueBins = mutableMapOf<String, String>() // binName.lowercase -> targetSystem
        val planned = mutableListOf<OrganizeMove>()
        val reservedTargets = mutableSetOf<String>()

        // Pass 1: .cue files + associated .bin tracks stay together
        for (f in files) {
            if (f.extension.lowercase() == "cue") {
                val sys = detectSystem(f.name, rootDir.absolutePath, f).takeIf { it != "unknown" } ?: "_Revisar"
                val dest = uniqueTarget(File(rootDir, sys), f.name, reservedTargets)
                planned.add(OrganizeMove(f, dest, sys))
                runCatching {
                    parseCueReferencedBins(f.readText()).forEach { bin -> cueBins[bin] = sys }
                }
            }
        }
        // Pass 2: all other ROM files (respecting .cue pairs)
        for (f in files) {
            val ext = f.extension.lowercase()
            if (ext == "cue" || ext !in ALL_EXTENSIONS) continue
            val cleanName = f.name.replace(UNSAFE_PATH_CHARS, "_")
            val sys = cueBins[f.name.lowercase()]
                ?: detectSystem(f.name, rootDir.absolutePath, f).takeIf { it != "unknown" }
                ?: "_Revisar"
            val dest = uniqueTarget(File(rootDir, sys), cleanName, reservedTargets)
            planned.add(OrganizeMove(f, dest, sys))
        }
        return planned
    }

    private fun uniqueTarget(dir: File, fileName: String, reserved: MutableSet<String>): File {
        val base = fileName.substringBeforeLast('.', fileName)
        val ext = fileName.substringAfterLast('.', "").let { if (it.isNotEmpty() && fileName.contains('.')) ".$it" else "" }
        var candidate = File(dir, fileName)
        var counter = 2
        while (candidate.exists() || candidate.absolutePath in reserved) {
            candidate = File(dir, "${base}_$counter$ext")
            counter++
        }
        reserved.add(candidate.absolutePath)
        return candidate
    }

    fun executeRomOrganization(moves: List<OrganizeMove>): Pair<Int, Int> {
        var moved = 0; var skipped = 0
        for (m in moves) {
            if (!m.source.exists() || m.destination.exists()) { skipped++; continue }
            m.destination.parentFile?.mkdirs()
            if (m.source.renameTo(m.destination)) moved++ else skipped++
        }
        return moved to skipped
    }
}
