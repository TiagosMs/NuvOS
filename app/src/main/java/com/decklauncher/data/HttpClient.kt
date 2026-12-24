package com.decklauncher.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

object HttpClient {
    const val MAX_JSON_BYTES = 2 * 1024 * 1024
    const val MAX_MEDIA_BYTES = 12 * 1024 * 1024

    @Volatile private var client: OkHttpClient? = null
    private val gate = Semaphore(2)

    fun isSafeHttpsUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && !trimmed.contains('\n') && !trimmed.contains('\r')
    }

    fun get(context: Context): OkHttpClient = client ?: synchronized(this) {
        client ?: OkHttpClient.Builder()
            .cache(Cache(File(context.applicationContext.cacheDir, "http_cache"), 32L * 1024 * 1024))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
            .also { client = it }
    }

    suspend fun getString(
        context: Context,
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = MAX_JSON_BYTES
    ): Result<String> = getBytes(context, url, headers, maxBytes).map { it.toString(Charsets.UTF_8) }

    suspend fun getBytes(
        context: Context,
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = MAX_MEDIA_BYTES
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (!isSafeHttpsUrl(url)) return@withContext Result.failure(IllegalArgumentException("HTTPS required"))
        gate.withPermit {
            var attempt = 0
            while (attempt < 2) {
                attempt++
                try {
                    val req = Request.Builder()
                        .url(url.trim())
                        .header("User-Agent", "NuvOS-Launcher/2.0 (Android)")
                        .apply { headers.forEach { (k, v) -> header(k, v) } }
                        .build()

                    get(context).newCall(req).execute().use { res ->
                        if (res.code == 429 && attempt == 1) {
                            val retrySec = res.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 5L) ?: 2L
                            delay(retrySec * 1000L)
                            return@use
                        }
                        if (!res.isSuccessful) {
                            return@withContext Result.failure(HttpStatusException(res.code, res.message))
                        }
                        val body = res.body ?: return@withContext Result.failure(IllegalStateException("Empty body"))
                        val declared = body.contentLength()
                        if (declared > maxBytes) {
                            return@withContext Result.failure(IllegalStateException("Payload exceeds limit"))
                        }
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0
                        body.byteStream().use { input ->
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                total += read
                                if (total > maxBytes) {
                                    return@withContext Result.failure(IllegalStateException("Payload exceeds limit"))
                                }
                                out.write(buf, 0, read)
                            }
                        }
                        return@withContext Result.success(out.toByteArray())
                    }
                } catch (e: Exception) {
                    if (attempt >= 2) return@withContext Result.failure(e)
                }
            }
            Result.failure(IllegalStateException("Request failed"))
        }
    }
}

class HttpStatusException(val code: Int, message: String) : Exception("HTTP $code: $message")
