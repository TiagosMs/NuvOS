package com.decklauncher.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Environment
import android.os.SystemClock
import com.decklauncher.R
import com.decklauncher.model.AppItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object SoundEffectManager {
    private var pool: SoundPool? = null
    @Volatile private var enabled: Boolean = true
    private var navMove = 0; private var tabSwitch = 0; private var boundary = 0
    private var confirm = 0; private var cancelBack = 0; private var menuOpen = 0
    private var menuClose = 0; private var gameLaunch = 0; private var volUp = 0
    private var volDown = 0; private var sleep = 0
    private var lastNavAt = 0L; private var streak = 0

    suspend fun initAsync(context: Context) = withContext(Dispatchers.IO) {
        enabled = PrefsStore.sfxEnabled(context)
        if (pool != null) return@withContext
        val appCtx = context.applicationContext
        val p = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            ).build()
        navMove = p.load(appCtx, R.raw.sfx_nav_move, 1)
        tabSwitch = p.load(appCtx, R.raw.sfx_tab_switch, 1)
        boundary = p.load(appCtx, R.raw.sfx_nav_boundary, 1)
        confirm = p.load(appCtx, R.raw.sfx_confirm, 1)
        cancelBack = p.load(appCtx, R.raw.sfx_cancel_back, 1)
        menuOpen = p.load(appCtx, R.raw.sfx_menu_open, 1)
        menuClose = p.load(appCtx, R.raw.sfx_menu_close, 1)
        gameLaunch = p.load(appCtx, R.raw.sfx_game_launch, 1)
        volUp = p.load(appCtx, R.raw.sfx_volume_up, 1)
        volDown = p.load(appCtx, R.raw.sfx_volume_down, 1)
        sleep = p.load(appCtx, R.raw.sfx_sleep, 1)
        pool = p
    }

    fun setEnabled(on: Boolean) { enabled = on }

    private fun play(id: Int, vol: Float, rate: Float = 1f) {
        if (!enabled || id == 0) return
        pool?.play(id, vol, vol, 1, 0, rate)
    }

    fun playNavMove() {
        val now = SystemClock.uptimeMillis()
        streak = if (now - lastNavAt < 240L) (streak + 1).coerceAtMost(8) else 0
        lastNavAt = now
        play(navMove, 0.75f, (1f + streak * 0.035f).coerceIn(1f, 1.28f))
    }

    fun playTabSwitch() { streak = 0; play(tabSwitch, 0.85f) }
    fun playBoundary() = play(boundary, 0.75f)
    fun playConfirm() = play(confirm, 0.9f)
    fun playCancelBack() = play(cancelBack, 0.85f)
    fun playMenuOpen() = play(menuOpen, 0.85f)
    fun playMenuClose() = play(menuClose, 0.85f)
    fun playGameLaunch() = play(gameLaunch, 1f)
    fun playVolumeUp() = play(volUp, 0.95f)
    fun playVolumeDown() = play(volDown, 0.95f)
    fun playSleep() = play(sleep, 1f)

    fun release() {
        runCatching { pool?.release() }
        pool = null
    }
}

object ThemeMusicManager {
    private val lock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var prepared = false
    private var currentAppId: String? = null
    private var focusRequest: AudioFocusRequest? = null
    private var audioManager: AudioManager? = null

    fun isPlaying(): Boolean = synchronized(lock) { prepared && runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false) }

    suspend fun playTheme(context: Context, appId: String) {
        if (!PrefsStore.themeMusicEnabled(context)) {
            stopTheme()
            return
        }
        synchronized(lock) {
            if (currentAppId == appId && prepared && runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)) return
        }
        val file = withContext(Dispatchers.IO) { MediaStore.findSoundbite(context, appId) }
        if (file == null) {
            stopTheme()
            return
        }
        startFile(context.applicationContext, file.absolutePath, appId)
    }

    private fun startFile(appCtx: Context, path: String, appId: String) {
        stopTheme()
        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pauseTheme()
            }.build()
        val granted = am?.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!granted) return

        synchronized(lock) {
            audioManager = am
            focusRequest = req
            currentAppId = appId
            prepared = false
            val mp = MediaPlayer()
            runCatching {
                mp.setAudioAttributes(attrs)
                mp.setDataSource(path)
                mp.isLooping = true
                mp.setVolume(0.60f, 0.60f)
                mp.setOnPreparedListener { p ->
                    synchronized(lock) {
                        if (mediaPlayer === p && currentAppId == appId) {
                            prepared = true
                            runCatching { p.start() }
                        } else {
                            safeRelease(p)
                        }
                    }
                }
                mp.setOnErrorListener { p, _, _ ->
                    synchronized(lock) {
                        safeRelease(p)
                        if (mediaPlayer === p) { mediaPlayer = null; prepared = false }
                    }
                    true
                }
                mp.prepareAsync()
                mediaPlayer = mp
            }.onFailure {
                safeRelease(mp)
                mediaPlayer = null
            }
        }
    }

    fun pauseTheme() = synchronized(lock) {
        if (prepared) runCatching { if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause() }
    }

    fun resumeTheme() = synchronized(lock) {
        if (prepared) runCatching { if (mediaPlayer?.isPlaying == false) mediaPlayer?.start() }
    }

    fun stopTheme() = synchronized(lock) {
        currentAppId = null
        prepared = false
        mediaPlayer?.let { safeRelease(it) }
        mediaPlayer = null
        focusRequest?.let { req -> runCatching { audioManager?.abandonAudioFocusRequest(req) } }
        focusRequest = null
    }

    private fun safeRelease(mp: MediaPlayer) {
        runCatching { if (mp.isPlaying) mp.stop() }
        runCatching { mp.reset() }
        runCatching { mp.release() }
    }
}

object IntroManager {
    val AVAILABLE_KEYS = listOf(
        "ps1" to "PlayStation 1", "ps2" to "PlayStation 2", "psp" to "PSP",
        "gamecube" to "GameCube", "wii" to "Wii", "wiiu" to "Wii U",
        "nds" to "Nintendo DS", "3ds" to "Nintendo 3DS", "switch" to "Nintendo Switch",
        "dreamcast" to "Dreamcast", "xbox_classic" to "Xbox Clássico",
        "xbox_360" to "Xbox 360", "xbox_series" to "Xbox Series"
    )

    fun userIntrosDir(): File = File(Environment.getExternalStorageDirectory(), "Launcher/intros")

    /** Resolves user-supplied console intro MP4 off the Main Thread (0 copyrighted MP4s in APK). */
    suspend fun resolveIntroFile(context: Context, item: AppItem): File? = withContext(Dispatchers.IO) {
        if (!PrefsStore.introsEnabled(context)) return@withContext null
        val custom = PrefsStore.customIntroFor(context, item.id)
        if (custom == "none") return@withContext null

        val key = custom
            ?: item.systemId?.let { mapSystemToIntroKey(it) }
            ?: Emulators.loadConfigs(context).firstOrNull { it.packageName == item.packageName }?.intro
            ?: return@withContext null

        val dir = userIntrosDir()
        val f = File(dir, "$key.mp4")
        f.takeIf { it.exists() && it.isFile && it.length() > 0 }
    }

    fun listInstalledUserIntros(): Set<String> {
        val dir = userIntrosDir()
        if (!dir.exists() || !dir.isDirectory) return emptySet()
        return dir.listFiles()?.filter { it.isFile && it.extension.equals("mp4", true) }
            ?.map { it.nameWithoutExtension.lowercase() }?.toSet() ?: emptySet()
    }

    private fun mapSystemToIntroKey(systemId: String): String? = when (systemId.lowercase()) {
        "xbox" -> "xbox_classic"
        "ps1", "ps2", "psp", "gamecube", "wii", "wiiu", "nds", "3ds", "switch", "dreamcast" -> systemId.lowercase()
        else -> null
    }
}
