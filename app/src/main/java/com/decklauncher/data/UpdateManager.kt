package com.decklauncher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.Keep
import com.decklauncher.BuildConfig
import org.json.JSONObject

@Keep
data class UpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val hasUpdate: Boolean,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val htmlUrl: String,
    val publishedAt: String,
    val apkSize: Long = 0L
) {
    val formattedApkSize: String
        get() = if (apkSize > 0) String.format("%.1f MB", apkSize / (1024.0 * 1024.0)) else ""
}

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class Success(val info: UpdateInfo) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

object UpdateManager {
    const val GITHUB_REPO = "TiagosMs/NuvOS"
    private const val RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
    private const val ALLOWED_PREFIX = "https://github.com/$GITHUB_REPO/"

    fun isAllowedReleaseUrl(url: String?): Boolean =
        HttpClient.isSafeHttpsUrl(url) && url!!.startsWith(ALLOWED_PREFIX, ignoreCase = true)

    suspend fun checkForUpdates(context: Context): Result<UpdateInfo> {
        val raw = HttpClient.getString(
            context,
            RELEASES_API_URL,
            mapOf("Accept" to "application/vnd.github.v3+json")
        ).getOrElse { return Result.failure(it) }

        return runCatching {
            val json = JSONObject(raw)
            val tag = json.optString("tag_name").trim()
            val html = json.optString("html_url").takeIf { isAllowedReleaseUrl(it) }
                ?: "https://github.com/$GITHUB_REPO/releases"
            var apkUrl: String? = null
            var apkSize = 0L
            json.optJSONArray("assets")?.let { assets ->
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    if (a.optString("name").endsWith(".apk", true)) {
                        val candidate = a.optString("browser_download_url")
                        if (isAllowedReleaseUrl(candidate)) {
                            apkUrl = candidate
                            apkSize = a.optLong("size", 0L)
                            break
                        }
                    }
                }
            }
            val current = BuildConfig.VERSION_NAME
            UpdateInfo(
                currentVersion = current,
                latestVersion = tag,
                hasUpdate = isNewerVersion(tag, current),
                releaseTitle = json.optString("name", tag),
                releaseNotes = json.optString("body", ""),
                apkDownloadUrl = apkUrl,
                htmlUrl = html,
                publishedAt = json.optString("published_at", ""),
                apkSize = apkSize
            )
        }
    }

    /** Semver comparison handling pre-release suffixes (e.g. 2.0.0 > 2.0.0-beta > 1.1.2). */
    fun isNewerVersion(latest: String, current: String): Boolean {
        val (lCore, lPre) = splitSemver(latest)
        val (cCore, cPre) = splitSemver(current)
        if (lCore.isEmpty()) return false
        val len = maxOf(lCore.size, cCore.size)
        for (i in 0 until len) {
            val l = lCore.getOrElse(i) { 0 }
            val c = cCore.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return when {
            lPre == null && cPre != null -> true   // stable beats pre-release of same version
            lPre != null && cPre == null -> false  // pre-release does NOT beat stable
            lPre != null && cPre != null -> lPre > cPre
            else -> false
        }
    }

    private fun splitSemver(raw: String): Pair<List<Int>, String?> {
        val clean = raw.trim().removePrefix("v").removePrefix("V")
        if (clean.isBlank()) return emptyList<Int>() to null
        val dash = clean.indexOf('-')
        val core = if (dash >= 0) clean.substring(0, dash) else clean
        val pre = if (dash >= 0) clean.substring(dash + 1).takeIf { it.isNotBlank() } else null
        val nums = core.split('.').mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        return nums to pre
    }

    fun openDownloadOrRelease(context: Context, info: UpdateInfo): Boolean {
        val target = info.apkDownloadUrl?.takeIf { isAllowedReleaseUrl(it) }
            ?: info.htmlUrl.takeIf { isAllowedReleaseUrl(it) }
            ?: return false
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
}
