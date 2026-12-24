package com.decklauncher.data

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.net.Uri
import android.os.Build
import android.os.Process
import com.decklauncher.model.AppCategory
import com.decklauncher.model.AppItem
import com.decklauncher.model.ItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object ShortcutManager {
    fun compositeId(packageName: String, rawId: String): String = "$packageName::$rawId"

    suspend fun savePinnedShortcut(context: Context, info: ShortcutInfo, label: String) = withContext(Dispatchers.IO) {
        val compId = compositeId(info.`package`, info.id)
        LauncherDb.get(context).upsertShortcut(
            PinnedShortcutRecord(compId, info.id, info.`package`, label, System.currentTimeMillis())
        )
        // Preserve shortcut artwork so Better xCloud / GeForce NOW / Moonlight shortcuts show real covers!
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val la = context.getSystemService(LauncherApps::class.java) ?: return@runCatching
                val drawable = la.getShortcutIconDrawable(info, context.resources.displayMetrics.densityDpi) ?: return@runCatching
                val bmp = MediaStore.drawableToClampedBitmap(drawable, 360)
                MediaStore.saveCoverBitmap(context, compId, bmp)
            }
        }
    }

    fun getPinnedShortcuts(context: Context): List<PinnedShortcutRecord> = LauncherDb.get(context).getShortcuts()

    fun removePinnedShortcut(context: Context, compositeId: String) = LauncherDb.get(context).deleteShortcut(compositeId)

    fun launchShortcut(context: Context, record: PinnedShortcutRecord): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps ?: return false
            la.startShortcut(record.packageName, record.rawId, null, null, Process.myUserHandle())
            true
        }.getOrDefault(false)
    }
}

data class CloudGameEntry(val id: String, val label: String, val url: String, val service: String)

object CloudGameManager {
    private const val PREFS = "nuvos_v2_prefs"
    private const val KEY_LIST = "cloud_games_v2"

    val STREAMING_PRESETS = listOf(
        CloudGameEntry("cloud_xcloud", "Xbox Cloud Gaming", "https://www.xbox.com/play", "xCloud"),
        CloudGameEntry("cloud_gfn", "GeForce NOW", "https://play.geforcenow.com", "GeForce NOW"),
        CloudGameEntry("cloud_luna", "Amazon Luna", "https://luna.amazon.com", "Luna"),
        CloudGameEntry("cloud_boosteroid", "Boosteroid", "https://cloud.boosteroid.com", "Boosteroid"),
        CloudGameEntry("cloud_fortnite", "Fortnite (Cloud)", "https://www.xbox.com/play/games/fortnite/BT5P2X999VH2", "xCloud"),
        CloudGameEntry("cloud_forza5", "Forza Horizon 5", "https://www.xbox.com/play/games/forza-horizon-5/9NKX70BBCDRN", "xCloud"),
        CloudGameEntry("cloud_halo", "Halo Infinite", "https://www.xbox.com/play/games/halo-infinite/9PP5G1F0C2B6", "xCloud"),
        CloudGameEntry("cloud_starfield", "Starfield", "https://www.xbox.com/play/games/starfield/9NCJSXWZTP88", "xCloud"),
        CloudGameEntry("cloud_gta5", "Grand Theft Auto V", "https://www.xbox.com/play/games/grand-theft-auto-v/9NXMBTB02ZSF", "xCloud"),
        CloudGameEntry("cloud_palworld", "Palworld", "https://www.xbox.com/play/games/palworld/9NKV34XDW014", "xCloud")
    )

    fun getCloudGames(context: Context): List<CloudGameEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val url = o.optString("url")
                if (!HttpClient.isSafeHttpsUrl(url)) return@mapNotNull null
                CloudGameEntry(o.getString("id"), o.getString("label"), url, o.optString("service", "Cloud"))
            }
        }.getOrDefault(emptyList())
    }

    fun addCloudGame(context: Context, label: String, url: String, service: String = "Cloud"): Boolean {
        if (label.isBlank() || !HttpClient.isSafeHttpsUrl(url)) return false
        val id = "cloud_${MediaStore.safeKey(url)}"
        val list = getCloudGames(context).filter { it.id != id } + CloudGameEntry(id, label.trim(), url.trim(), service)
        save(context, list)
        return true
    }

    fun removeCloudGame(context: Context, id: String) = save(context, getCloudGames(context).filter { it.id != id })

    private fun save(context: Context, list: List<CloudGameEntry>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("label", it.label).put("url", it.url).put("service", it.service)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    fun launchCloudUrl(context: Context, url: String?): Boolean {
        if (!HttpClient.isSafeHttpsUrl(url)) return false
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    fun toAppItems(context: Context, metaMap: Map<String, com.decklauncher.model.GameMetadata>): List<AppItem> =
        getCloudGames(context).map { entry ->
            val m = metaMap[entry.id]
            AppItem(
                id = entry.id,
                label = m?.customTitle ?: entry.label,
                packageName = "cloud.nuvos",
                category = AppCategory.JOGOS,
                itemType = ItemType.CLOUD,
                cloudUrl = entry.url,
                coverPath = MediaStore.getCoverFile(context, entry.id)?.absolutePath,
                isFavorite = m?.isFavorite ?: false,
                isHidden = m?.isHidden ?: false,
                collection = m?.collection,
                playSeconds = m?.playSeconds ?: 0L,
                playCount = m?.playCount ?: 0,
                lastPlayedAt = m?.lastPlayedAt ?: 0L,
                year = m?.year,
                genre = m?.genre ?: entry.service,
                synopsis = m?.synopsis
            )
        }
}
