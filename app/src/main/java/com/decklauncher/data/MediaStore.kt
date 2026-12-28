package com.decklauncher.data

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

object MediaStore {
    private val UNSAFE_CHARS = Regex("[^a-zA-Z0-9._-]")

    // Byte-bounded caches (all trimmed on onTrimMemory)
    private val iconCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount.coerceAtLeast(1)
    }
    private val extrudedLogoCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount.coerceAtLeast(1)
    }
    private val backdropCache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount.coerceAtLeast(1)
    }
    private val auraCache = LruCache<String, Int>(256)
    private val missingIcons = LruCache<String, Boolean>(256)

    @Volatile var mediaVersion: Int = 0
        private set

    fun bumpVersion() { mediaVersion++ }

    /** Strict path-traversal-proof filename key derived from appId. */
    fun safeKey(rawId: String): String {
        val cleaned = rawId.replace("..", "_").replace(UNSAFE_CHARS, "_").take(80).trim('_')
        val hash = sha1Short(rawId)
        return if (cleaned.isBlank()) "item_$hash" else "${cleaned}_$hash"
    }

    private fun sha1Short(input: String): String =
        MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
            .take(5).joinToString("") { "%02x".format(it) }

    private fun legacySafe(rawId: String): String = rawId.replace(UNSAFE_CHARS, "_")

    private fun dir(c: Context, name: String): File = File(c.filesDir, name).apply { if (!exists()) mkdirs() }

    private fun findFile(c: Context, folder: String, prefix: String, appId: String, exts: List<String>): File? {
        val d = dir(c, folder)
        val keys = listOf(safeKey(appId), legacySafe(appId))
        for (k in keys) {
            for (ext in exts) {
                val f = File(d, "$prefix$k.$ext")
                if (f.exists() && f.length() > 0) return f
            }
        }
        return null
    }

    fun getCoverFile(c: Context, appId: String): File? = findFile(c, "covers", "cover_", appId, listOf("webp", "png", "jpg"))
    fun getHeroFile(c: Context, appId: String): File? = findFile(c, "heroes", "hero_", appId, listOf("webp", "png", "jpg"))
    fun getLogoFile(c: Context, appId: String): File? = findFile(c, "logos", "logo_", appId, listOf("webp", "png"))
    fun getSoundbiteFile(c: Context, appId: String): File = File(dir(c, "soundbites"), "${safeKey(appId)}.ogg")
    fun getWallpaperFile(c: Context): File = File(c.filesDir, "custom_wallpaper.webp").let {
        if (it.exists()) it else File(c.filesDir, "custom_wallpaper.png")
    }
    fun getAvatarFile(c: Context): File = File(c.filesDir, "profile_avatar.webp")

    fun findSoundbite(c: Context, appId: String): File? {
        val safe = getSoundbiteFile(c, appId)
        if (safe.exists() && safe.length() > 0) return safe
        val legacy = File(dir(c, "soundbites"), "${legacySafe(appId)}.ogg")
        return legacy.takeIf { it.exists() && it.length() > 0 }
    }

    fun hasCustomWallpaper(c: Context): Boolean = getWallpaperFile(c).let { it.exists() && it.length() > 0 }
    fun hasCustomAvatar(c: Context): Boolean = getAvatarFile(c).let { it.exists() && it.length() > 0 }

    private fun deleteAllVariants(c: Context, folder: String, prefix: String, appId: String, exts: List<String>) {
        val d = dir(c, folder)
        for (k in listOf(safeKey(appId), legacySafe(appId))) {
            for (ext in exts) File(d, "$prefix$k.$ext").takeIf { it.exists() }?.delete()
        }
    }

    fun deleteCover(c: Context, appId: String) {
        deleteAllVariants(c, "covers", "cover_", appId, listOf("webp", "png", "jpg"))
        invalidateItem(appId)
    }

    fun deleteHero(c: Context, appId: String) {
        deleteAllVariants(c, "heroes", "hero_", appId, listOf("webp", "png", "jpg"))
        deleteAllVariants(c, "heroes", "hero_blur_", appId, listOf("webp", "jpg"))
        invalidateItem(appId)
    }

    fun deleteLogo(c: Context, appId: String) {
        deleteAllVariants(c, "logos", "logo_", appId, listOf("webp", "png"))
        invalidateItem(appId)
    }

    fun deleteSoundbite(c: Context, appId: String) {
        findSoundbite(c, appId)?.delete()
        invalidateItem(appId)
    }

    fun deleteAllForApp(c: Context, appId: String) {
        deleteCover(c, appId)
        deleteHero(c, appId)
        deleteLogo(c, appId)
        deleteSoundbite(c, appId)
    }

    suspend fun clearAllMetadata(c: Context) = withContext(Dispatchers.IO) {
        listOf("covers", "heroes", "logos", "soundbites").forEach { name ->
            File(c.filesDir, name).deleteRecursively()
        }
        LauncherDb.get(c).clearAllScrapeIds()
        trimAllMemory()
        bumpVersion()
    }

    fun invalidateItem(appId: String) {
        auraCache.remove(appId)
        extrudedLogoCache.evictAll()
        bumpVersion()
    }

    fun trimAllMemory() {
        iconCache.evictAll()
        extrudedLogoCache.evictAll()
        backdropCache.evictAll()
        auraCache.evictAll()
        missingIcons.evictAll()
    }

    // --- Safe Sampled Decoding (Zero OOM) ---
    fun decodeSampledBytes(bytes: ByteArray, maxW: Int, maxH: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        opts.inSampleSize = computeInSampleSize(opts.outWidth, opts.outHeight, maxW, maxH)
        opts.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    fun decodeSampledUri(c: Context, uri: Uri, maxW: Int, maxH: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        opts.inSampleSize = computeInSampleSize(opts.outWidth, opts.outHeight, maxW, maxH)
        opts.inJustDecodeBounds = false
        return c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun computeInSampleSize(w: Int, h: Int, reqW: Int, reqH: Int): Int {
        var sample = 1
        while ((w / (sample * 2)) >= reqW && (h / (sample * 2)) >= reqH) sample *= 2
        return sample
    }

    private fun fitBitmap(src: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val scale = minOf(maxW.toFloat() / src.width.coerceAtLeast(1), maxH.toFloat() / src.height.coerceAtLeast(1), 1f)
        if (scale >= 0.99f) return src
        val nw = (src.width * scale).toInt().coerceAtLeast(1)
        val nh = (src.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    @Suppress("DEPRECATION")
    private fun writeWebp(bmp: Bitmap, target: File, lossless: Boolean, quality: Int = 85) {
        val fmt = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && lossless -> Bitmap.CompressFormat.WEBP_LOSSLESS
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Bitmap.CompressFormat.WEBP_LOSSY
            else -> Bitmap.CompressFormat.WEBP
        }
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use { bmp.compress(fmt, quality, it) }
        if (target.exists()) target.delete()
        tmp.renameTo(target)
    }

    // --- Save / Download Artwork ---
    suspend fun saveCoverBitmap(c: Context, appId: String, src: Bitmap): File = withContext(Dispatchers.IO) {
        deleteAllVariants(c, "covers", "cover_", appId, listOf("webp", "png", "jpg"))
        val fitted = fitBitmap(src, 420, 630)
        val out = File(dir(c, "covers"), "cover_${safeKey(appId)}.webp")
        writeWebp(fitted, out, lossless = false, quality = 86)
        if (fitted !== src) fitted.recycle()
        invalidateItem(appId)
        out
    }

    suspend fun saveHeroBitmap(c: Context, appId: String, src: Bitmap): File = withContext(Dispatchers.IO) {
        deleteAllVariants(c, "heroes", "hero_", appId, listOf("webp", "png", "jpg"))
        deleteAllVariants(c, "heroes", "hero_blur_", appId, listOf("webp", "jpg"))
        val fitted = fitBitmap(src, 1280, 720)
        val out = File(dir(c, "heroes"), "hero_${safeKey(appId)}.webp")
        writeWebp(fitted, out, lossless = false, quality = 82)
        if (fitted !== src) fitted.recycle()
        invalidateItem(appId)
        out
    }

    /** Soft photographic light blur computed off-UI-thread (2-pass separable box blur, cached in LRU). */
    suspend fun loadLightBlurredBackdrop(file: File): Bitmap? = withContext(Dispatchers.Default) {
        val key = "${file.absolutePath}_${file.lastModified()}"
        backdropCache.get(key)?.let { return@withContext it }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return@withContext null
        opts.inSampleSize = computeInSampleSize(opts.outWidth, opts.outHeight, 360, 202)
        opts.inJustDecodeBounds = false
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@withContext null
        val small = fitBitmap(raw, 360, 202)
        val w = small.width; val h = small.height
        val src = IntArray(w * h); val tmp = IntArray(w * h)
        small.getPixels(src, 0, w, 0, 0, w, h)
        if (small !== raw) small.recycle()
        raw.recycle()
        val r = 2; val div = 2 * r + 1
        repeat(2) {
            for (y in 0 until h) {
                val row = y * w; var sr = 0; var sg = 0; var sb = 0
                for (dx in -r..r) { val p = src[row + dx.coerceIn(0, w - 1)]; sr += (p shr 16) and 0xFF; sg += (p shr 8) and 0xFF; sb += p and 0xFF }
                for (x in 0 until w) {
                    tmp[row + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                    val o = src[row + (x - r).coerceIn(0, w - 1)]; val n = src[row + (x + r + 1).coerceIn(0, w - 1)]
                    sr += ((n shr 16) and 0xFF) - ((o shr 16) and 0xFF); sg += ((n shr 8) and 0xFF) - ((o shr 8) and 0xFF); sb += (n and 0xFF) - (o and 0xFF)
                }
            }
            for (x in 0 until w) {
                var sr = 0; var sg = 0; var sb = 0
                for (dy in -r..r) { val p = tmp[dy.coerceIn(0, h - 1) * w + x]; sr += (p shr 16) and 0xFF; sg += (p shr 8) and 0xFF; sb += p and 0xFF }
                for (y in 0 until h) {
                    src[y * w + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                    val o = tmp[(y - r).coerceIn(0, h - 1) * w + x]; val n = tmp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                    sr += ((n shr 16) and 0xFF) - ((o shr 16) and 0xFF); sg += ((n shr 8) and 0xFF) - ((o shr 8) and 0xFF); sb += (n and 0xFF) - (o and 0xFF)
                }
            }
        }
        Bitmap.createBitmap(src, w, h, Bitmap.Config.ARGB_8888).also { backdropCache.put(key, it) }
    }

    suspend fun saveLogoBitmap(c: Context, appId: String, src: Bitmap): File = withContext(Dispatchers.IO) {
        deleteAllVariants(c, "logos", "logo_", appId, listOf("webp", "png"))
        val fitted = fitBitmap(src, 640, 320)
        val out = File(dir(c, "logos"), "logo_${safeKey(appId)}.webp")
        writeWebp(fitted, out, lossless = true, quality = 100)
        if (fitted !== src) fitted.recycle()
        invalidateItem(appId)
        out
    }

    suspend fun downloadAndSave(c: Context, appId: String, url: String, slot: com.decklauncher.model.MediaSlot): File? =
        withContext(Dispatchers.IO) {
            val bytes = HttpClient.getBytes(c, url).getOrNull() ?: return@withContext null
            when (slot) {
                com.decklauncher.model.MediaSlot.MUSIC -> {
                    val out = getSoundbiteFile(c, appId)
                    val tmp = File(out.parentFile, "${out.name}.tmp")
                    FileOutputStream(tmp).use { it.write(bytes) }
                    if (out.exists()) out.delete()
                    tmp.renameTo(out)
                    invalidateItem(appId)
                    out
                }
                com.decklauncher.model.MediaSlot.COVER -> {
                    val bmp = decodeSampledBytes(bytes, 480, 720) ?: return@withContext null
                    try { saveCoverBitmap(c, appId, bmp) } finally { bmp.recycle() }
                }
                com.decklauncher.model.MediaSlot.HERO -> {
                    val bmp = decodeSampledBytes(bytes, 1440, 810) ?: return@withContext null
                    try { saveHeroBitmap(c, appId, bmp) } finally { bmp.recycle() }
                }
                com.decklauncher.model.MediaSlot.LOGO -> {
                    val bmp = decodeSampledBytes(bytes, 720, 360) ?: return@withContext null
                    try { saveLogoBitmap(c, appId, bmp) } finally { bmp.recycle() }
                }
            }
        }

    suspend fun importLocalUri(c: Context, appId: String, uri: Uri, slot: com.decklauncher.model.MediaSlot): File? =
        withContext(Dispatchers.IO) {
            val (mw, mh) = when (slot) {
                com.decklauncher.model.MediaSlot.HERO -> 1440 to 810
                com.decklauncher.model.MediaSlot.LOGO -> 720 to 360
                else -> 480 to 720
            }
            val bmp = decodeSampledUri(c, uri, mw, mh) ?: return@withContext null
            try {
                when (slot) {
                    com.decklauncher.model.MediaSlot.COVER -> saveCoverBitmap(c, appId, bmp)
                    com.decklauncher.model.MediaSlot.HERO -> saveHeroBitmap(c, appId, bmp)
                    com.decklauncher.model.MediaSlot.LOGO -> saveLogoBitmap(c, appId, bmp)
                    com.decklauncher.model.MediaSlot.MUSIC -> null
                }
            } finally { bmp.recycle() }
        }

    suspend fun saveWallpaperFromUri(c: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bmp = decodeSampledUri(c, uri, 1920, 1080) ?: return@withContext false
        try {
            val fitted = fitBitmap(bmp, 1920, 1080)
            File(c.filesDir, "custom_wallpaper.png").delete()
            writeWebp(fitted, File(c.filesDir, "custom_wallpaper.webp"), lossless = false, quality = 85)
            if (fitted !== bmp) fitted.recycle()
            bumpVersion()
            true
        } finally { bmp.recycle() }
    }

    suspend fun saveAvatarFromUri(c: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bmp = decodeSampledUri(c, uri, 256, 256) ?: return@withContext false
        try {
            val side = minOf(bmp.width, bmp.height)
            val cropped = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(cropped, 160, 160, true)
            writeWebp(scaled, getAvatarFile(c), lossless = false, quality = 88)
            if (scaled !== cropped) scaled.recycle()
            if (cropped !== bmp) cropped.recycle()
            PrefsStore.setAvatarId(c, -1)
            bumpVersion()
            true
        } finally { bmp.recycle() }
    }

    // --- App Icon Cache (Clamped <= 192px) ---
    suspend fun loadAppIcon(c: Context, packageName: String): Bitmap? = withContext(Dispatchers.IO) {
        if (packageName.isBlank() || missingIcons.get(packageName) == true) return@withContext null
        iconCache.get(packageName)?.let { return@withContext it }
        val bmp = runCatching {
            val d = c.packageManager.getApplicationIcon(packageName)
            drawableToClampedBitmap(d, 192)
        }.getOrNull()
        if (bmp != null) iconCache.put(packageName, bmp) else missingIcons.put(packageName, true)
        bmp
    }

    fun drawableToClampedBitmap(drawable: Drawable, maxSize: Int = 192): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val b = drawable.bitmap
            return if (b.width <= maxSize && b.height <= maxSize) b else fitBitmap(b, maxSize, maxSize)
        }
        val w = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(maxSize) ?: maxSize
        val h = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(maxSize) ?: maxSize
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        return bmp
    }

    // --- Async 3D Extruded Logo (Strict Dispatchers.Default) ---
    suspend fun loadExtrudedLogo(file: File, targetHeightPx: Int): Bitmap? = withContext(Dispatchers.Default) {
        val hPx = targetHeightPx.coerceIn(96, 360)
        val key = "${file.absolutePath}_${file.lastModified()}_$hPx"
        extrudedLogoCache.get(key)?.let { return@withContext it }

        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return@withContext null
        opts.inSampleSize = computeInSampleSize(opts.outWidth, opts.outHeight, hPx * 3, hPx)
        opts.inJustDecodeBounds = false
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@withContext null
        try {
            val fitted = fitBitmap(raw, (hPx * 2.8f).toInt(), hPx)
            val layers = 5
            val step = (hPx * 0.012f).coerceIn(1.2f, 2.8f)
            val pad = (layers * step).toInt() + 4
            val out = Bitmap.createBitmap(fitted.width + pad, fitted.height + pad, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            for (i in layers downTo 1) {
                val shade = (28 + (layers - i) * 14).coerceIn(20, 95)
                paint.colorFilter = PorterDuffColorFilter(android.graphics.Color.argb(210, shade, shade, shade + 12), PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(fitted, i * step, i * step, paint)
            }
            paint.colorFilter = null
            canvas.drawBitmap(fitted, 0f, 0f, paint)
            if (fitted !== raw) fitted.recycle()
            extrudedLogoCache.put(key, out)
            out
        } finally {
            raw.recycle()
        }
    }

    // --- Adaptive Aura Extraction (Hero -> Cover -> App Icon so every app has a unique subtle tone!) ---
    suspend fun extractAuraColor(c: Context, appId: String, fallback: Color, packageName: String? = null): Color = withContext(Dispatchers.Default) {
        auraCache.get(appId)?.let { return@withContext Color(it) }
        val file = getHeroFile(c, appId) ?: getCoverFile(c, appId)
        val bmp = if (file != null) {
            BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = 8 })
        } else {
            packageName?.let { loadAppIcon(c, it) }
        } ?: return@withContext fallback
        val shouldRecycle = file != null
        try {
            var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0L
            val stepX = (bmp.width / 12).coerceAtLeast(1)
            val stepY = (bmp.height / 12).coerceAtLeast(1)
            for (y in 0 until bmp.height step stepY) {
                for (x in 0 until bmp.width step stepX) {
                    val px = bmp.getPixel(x, y)
                    if (android.graphics.Color.alpha(px) < 120) continue
                    val r = android.graphics.Color.red(px)
                    val g = android.graphics.Color.green(px)
                    val b = android.graphics.Color.blue(px)
                    val maxC = maxOf(r, g, b)
                    val minC = minOf(r, g, b)
                    if (maxC > 45 && (maxC - minC) > 25) {
                        rSum += r; gSum += g; bSum += b; count++
                    }
                }
            }
            val result = if (count > 0) {
                android.graphics.Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
            } else {
                android.graphics.Color.argb(255, (fallback.red * 255).toInt(), (fallback.green * 255).toInt(), (fallback.blue * 255).toInt())
            }
            auraCache.put(appId, result)
            Color(result)
        } finally {
            if (shouldRecycle) bmp.recycle()
        }
    }
}
