package com.decklauncher.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.decklauncher.model.GameMetadata
import org.json.JSONArray
import org.json.JSONObject

data class IndexedRom(
    val path: String,
    val uri: String?,
    val size: Long,
    val mtime: Long,
    val systemId: String,
    val title: String,
    val discGroup: String?,
    val discNum: Int
)

data class PinnedShortcutRecord(
    val compositeId: String,
    val rawId: String,
    val packageName: String,
    val label: String,
    val timestamp: Long
)

class LauncherDb private constructor(context: Context) : SQLiteOpenHelper(
    context.applicationContext, "nuvos_v2.db", null, 1
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE rom_index (
                path TEXT PRIMARY KEY,
                uri TEXT,
                size INTEGER NOT NULL,
                mtime INTEGER NOT NULL,
                system_id TEXT NOT NULL,
                title TEXT NOT NULL,
                disc_group TEXT,
                disc_num INTEGER NOT NULL DEFAULT 1
            )
        """)
        db.execSQL("CREATE INDEX idx_rom_system ON rom_index(system_id)")

        db.execSQL("""
            CREATE TABLE game_meta (
                app_id TEXT PRIMARY KEY,
                custom_title TEXT,
                synopsis TEXT,
                genre TEXT,
                developer TEXT,
                year INTEGER,
                rating REAL,
                sgdb_id INTEGER,
                iidb_id INTEGER,
                favorite INTEGER NOT NULL DEFAULT 0,
                hidden INTEGER NOT NULL DEFAULT 0,
                collection TEXT,
                emu_override TEXT,
                ra_core TEXT,
                play_seconds INTEGER NOT NULL DEFAULT 0,
                play_count INTEGER NOT NULL DEFAULT 0,
                last_played INTEGER NOT NULL DEFAULT 0,
                custom_order INTEGER NOT NULL DEFAULT 2147483647
            )
        """)

        db.execSQL("""
            CREATE TABLE negative_cache (
                cache_key TEXT PRIMARY KEY,
                expires_at INTEGER NOT NULL
            )
        """)

        db.execSQL("""
            CREATE TABLE pinned_shortcuts (
                composite_id TEXT PRIMARY KEY,
                raw_id TEXT NOT NULL,
                pkg TEXT NOT NULL,
                label TEXT NOT NULL,
                ts INTEGER NOT NULL
            )
        """)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    // --- Incremental ROM Index ---
    fun getAllIndexedRoms(): Map<String, IndexedRom> {
        val map = LinkedHashMap<String, IndexedRom>()
        readableDatabase.rawQuery(
            "SELECT path, uri, size, mtime, system_id, title, disc_group, disc_num FROM rom_index", null
        ).use { c ->
            while (c.moveToNext()) {
                val r = IndexedRom(
                    path = c.getString(0),
                    uri = c.getString(1),
                    size = c.getLong(2),
                    mtime = c.getLong(3),
                    systemId = c.getString(4),
                    title = c.getString(5),
                    discGroup = c.getString(6),
                    discNum = c.getInt(7)
                )
                map[r.path] = r
            }
        }
        return map
    }

    fun replaceRomIndex(roms: List<IndexedRom>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("rom_index", null, null)
            for (r in roms) {
                db.insertWithOnConflict("rom_index", null, ContentValues().apply {
                    put("path", r.path)
                    put("uri", r.uri)
                    put("size", r.size)
                    put("mtime", r.mtime)
                    put("system_id", r.systemId)
                    put("title", r.title)
                    put("disc_group", r.discGroup)
                    put("disc_num", r.discNum)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // --- Game Metadata & Playtime ---
    fun getAllMetadata(): Map<String, GameMetadata> {
        val map = HashMap<String, GameMetadata>()
        readableDatabase.rawQuery("SELECT * FROM game_meta", null).use { c ->
            while (c.moveToNext()) {
                val meta = GameMetadata(
                    appId = c.getString(0),
                    customTitle = c.getString(1),
                    synopsis = c.getString(2),
                    genre = c.getString(3),
                    developer = c.getString(4),
                    year = if (c.isNull(5)) null else c.getInt(5),
                    rating = if (c.isNull(6)) null else c.getFloat(6),
                    sgdbGameId = if (c.isNull(7)) null else c.getLong(7),
                    iidbParentId = if (c.isNull(8)) null else c.getLong(8),
                    isFavorite = c.getInt(9) != 0,
                    isHidden = c.getInt(10) != 0,
                    collection = c.getString(11),
                    emulatorOverride = c.getString(12),
                    retroArchCore = c.getString(13),
                    playSeconds = c.getLong(14),
                    playCount = c.getInt(15),
                    lastPlayedAt = c.getLong(16),
                    customOrder = c.getInt(17)
                )
                map[meta.appId] = meta
            }
        }
        return map
    }

    fun getMetadata(appId: String): GameMetadata =
        getAllMetadata()[appId] ?: GameMetadata(appId)

    fun upsertMetadata(meta: GameMetadata) {
        writableDatabase.insertWithOnConflict("game_meta", null, ContentValues().apply {
            put("app_id", meta.appId)
            put("custom_title", meta.customTitle)
            put("synopsis", meta.synopsis)
            put("genre", meta.genre)
            put("developer", meta.developer)
            if (meta.year != null) put("year", meta.year) else putNull("year")
            if (meta.rating != null) put("rating", meta.rating) else putNull("rating")
            if (meta.sgdbGameId != null) put("sgdb_id", meta.sgdbGameId) else putNull("sgdb_id")
            if (meta.iidbParentId != null) put("iidb_id", meta.iidbParentId) else putNull("iidb_id")
            put("favorite", if (meta.isFavorite) 1 else 0)
            put("hidden", if (meta.isHidden) 1 else 0)
            put("collection", meta.collection)
            put("emu_override", meta.emulatorOverride)
            put("ra_core", meta.retroArchCore)
            put("play_seconds", meta.playSeconds)
            put("play_count", meta.playCount)
            put("last_played", meta.lastPlayedAt)
            put("custom_order", meta.customOrder)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun updateMetadata(appId: String, transform: (GameMetadata) -> GameMetadata): GameMetadata {
        val next = transform(getMetadata(appId))
        upsertMetadata(next)
        return next
    }

    fun saveCustomOrder(ids: List<String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.forEachIndexed { idx, id ->
                val cur = getMetadata(id)
                upsertMetadata(cur.copy(customOrder = idx))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearAllScrapeIds() {
        writableDatabase.execSQL("UPDATE game_meta SET sgdb_id = NULL, iidb_id = NULL")
        writableDatabase.delete("negative_cache", null, null)
    }

    // --- 7-day Negative Scrape Cache ---
    fun isNegativelyCached(key: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        readableDatabase.rawQuery(
            "SELECT expires_at FROM negative_cache WHERE cache_key = ?", arrayOf(key)
        ).use { c ->
            return c.moveToFirst() && c.getLong(0) > nowMs
        }
    }

    fun putNegativeCache(key: String, ttlMs: Long = 7L * 24 * 60 * 60 * 1000) {
        writableDatabase.insertWithOnConflict("negative_cache", null, ContentValues().apply {
            put("cache_key", key)
            put("expires_at", System.currentTimeMillis() + ttlMs)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Pinned Shortcuts (Composite Key = pkg::rawId) ---
    fun getShortcuts(): List<PinnedShortcutRecord> {
        val out = mutableListOf<PinnedShortcutRecord>()
        readableDatabase.rawQuery(
            "SELECT composite_id, raw_id, pkg, label, ts FROM pinned_shortcuts ORDER BY ts DESC", null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(PinnedShortcutRecord(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4)))
            }
        }
        return out
    }

    fun upsertShortcut(record: PinnedShortcutRecord) {
        writableDatabase.insertWithOnConflict("pinned_shortcuts", null, ContentValues().apply {
            put("composite_id", record.compositeId)
            put("raw_id", record.rawId)
            put("pkg", record.packageName)
            put("label", record.label)
            put("ts", record.timestamp)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteShortcut(compositeId: String) {
        writableDatabase.delete("pinned_shortcuts", "composite_id = ?", arrayOf(compositeId))
    }

    // --- Backup & Restore ---
    fun exportMetaJson(): JSONArray = JSONArray().apply {
        getAllMetadata().values.forEach { m ->
            put(JSONObject().apply {
                put("appId", m.appId)
                put("customTitle", m.customTitle)
                put("synopsis", m.synopsis)
                put("genre", m.genre)
                put("developer", m.developer)
                put("year", m.year)
                put("favorite", m.isFavorite)
                put("hidden", m.isHidden)
                put("collection", m.collection)
                put("emuOverride", m.emulatorOverride)
                put("raCore", m.retroArchCore)
                put("playSeconds", m.playSeconds)
                put("playCount", m.playCount)
                put("lastPlayedAt", m.lastPlayedAt)
                put("customOrder", m.customOrder)
            })
        }
    }

    fun importMetaJson(arr: JSONArray) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("appId").takeIf { it.isNotBlank() } ?: continue
                upsertMetadata(
                    GameMetadata(
                        appId = id,
                        customTitle = o.optString("customTitle").takeIf { it.isNotBlank() },
                        synopsis = o.optString("synopsis").takeIf { it.isNotBlank() },
                        genre = o.optString("genre").takeIf { it.isNotBlank() },
                        developer = o.optString("developer").takeIf { it.isNotBlank() },
                        year = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
                        isFavorite = o.optBoolean("favorite", false),
                        isHidden = o.optBoolean("hidden", false),
                        collection = o.optString("collection").takeIf { it.isNotBlank() },
                        emulatorOverride = o.optString("emuOverride").takeIf { it.isNotBlank() },
                        retroArchCore = o.optString("raCore").takeIf { it.isNotBlank() },
                        playSeconds = o.optLong("playSeconds", 0L),
                        playCount = o.optInt("playCount", 0),
                        lastPlayedAt = o.optLong("lastPlayedAt", 0L),
                        customOrder = o.optInt("customOrder", Int.MAX_VALUE)
                    )
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        @Volatile private var instance: LauncherDb? = null
        fun get(context: Context): LauncherDb =
            instance ?: synchronized(this) { instance ?: LauncherDb(context).also { instance = it } }
    }
}
