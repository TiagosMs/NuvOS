package com.decklauncher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.Keep
import com.decklauncher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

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
        get() = if (apkSize > 0) {
            String.format("%.1f MB", apkSize / (1024.0 * 1024.0))
        } else ""
}

sealed class UpdateCheckState {
    object Idle : UpdateCheckState()
    object Checking : UpdateCheckState()
    data class Success(val info: UpdateInfo) : UpdateCheckState()
    data class Error(val message: String) : UpdateCheckState()
}

object UpdateManager {
    const val GITHUB_REPO = "TiagosMs/NuvOS"
    private const val RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun checkForUpdates(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(RELEASES_API_URL)
                .header("User-Agent", "NuvOS-Launcher-App")
                .header("Accept", "application/vnd.github.v3+json")
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                return@withContext Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
            }

            val bodyStr = response.body?.string() ?: return@withContext Result.failure(Exception("Resposta vazia da API do GitHub"))
            val json = JSONObject(bodyStr)

            val tagName = json.optString("tag_name", "").trim()
            val name = json.optString("name", tagName)
            val body = json.optString("body", "")
            val htmlUrl = json.optString("html_url", "https://github.com/$GITHUB_REPO/releases")
            val publishedAt = json.optString("published_at", "")

            var apkUrl: String? = null
            var apkSize = 0L

            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val assetName = asset.optString("name", "")
                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            val currentVer = BuildConfig.VERSION_NAME
            val isNewer = isNewerVersion(tagName, currentVer)

            Result.success(
                UpdateInfo(
                    currentVersion = currentVer,
                    latestVersion = tagName,
                    hasUpdate = isNewer,
                    releaseTitle = name,
                    releaseNotes = body,
                    apkDownloadUrl = apkUrl,
                    htmlUrl = htmlUrl,
                    publishedAt = publishedAt,
                    apkSize = apkSize
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isNewerVersion(latest: String, current: String): Boolean {
        val cleanLatest = latest.trim().removePrefix("v").removePrefix("V")
        val cleanCurrent = current.trim().removePrefix("v").removePrefix("V")
        if (cleanLatest == cleanCurrent || cleanLatest.isBlank()) return false

        val latestParts = cleanLatest.split(".").mapNotNull { it.takeWhile { c -> c.isDigit() }.toIntOrNull() }
        val currentParts = cleanCurrent.split(".").mapNotNull { it.takeWhile { c -> c.isDigit() }.toIntOrNull() }

        val length = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until length) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    fun openDownloadOrRelease(context: Context, updateInfo: UpdateInfo) {
        val targetUrl = updateInfo.apkDownloadUrl ?: updateInfo.htmlUrl
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }
}
