package com.decklauncher.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.decklauncher.ui.theme.Motion
import com.decklauncher.ui.theme.TextMuted
import kotlinx.coroutines.launch
import java.io.File

/**
 * Fullscreen console intro player:
 * - Solid opaque black container prevents Home flash on fade-out.
 * - Aspect-ratio preserving TextureView matrix (no stretched 4:3 console intros).
 * - Proper Surface + MediaPlayer teardown with zero leaks.
 */
@Composable
fun BootIntroPlayer(
    introFile: File,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val videoAlpha = remember { Animatable(1f) }
    var finished by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var activeSurface by remember { mutableStateOf<Surface?>(null) }

    fun releaseResources() {
        mediaPlayer?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
        mediaPlayer = null
        runCatching { activeSurface?.release() }
        activeSurface = null
    }

    fun finishSmooth() {
        if (finished) return
        finished = true
        scope.launch {
            videoAlpha.animateTo(0f, tween(Motion.Base))
            releaseResources()
            onFinished()
        }
    }

    DisposableEffect(introFile) {
        onDispose { releaseResources() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { finishSmooth() }
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            val surface = Surface(st)
                            activeSurface = surface
                            val mp = MediaPlayer()
                            mediaPlayer = mp
                            runCatching {
                                mp.setDataSource(introFile.absolutePath)
                                mp.setSurface(surface)
                                mp.setOnVideoSizeChangedListener { _, vw, vh ->
                                    if (vw > 0 && vh > 0 && width > 0 && height > 0) {
                                        val viewRatio = width.toFloat() / height
                                        val vidRatio = vw.toFloat() / vh
                                        val sx = if (vidRatio > viewRatio) 1f else vidRatio / viewRatio
                                        val sy = if (vidRatio > viewRatio) viewRatio / vidRatio else 1f
                                        val m = Matrix()
                                        m.setScale(sx, sy, width / 2f, height / 2f)
                                        setTransform(m)
                                    }
                                }
                                mp.setOnPreparedListener { it.start() }
                                mp.setOnCompletionListener { finishSmooth() }
                                mp.setOnErrorListener { _, _, _ -> finishSmooth(); true }
                                mp.prepareAsync()
                            }.onFailure { finishSmooth() }
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            releaseResources()
                            return true
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = videoAlpha.value }
        )

        Text(
            text = "Toque ou pressione B / START para pular",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted.copy(alpha = 0.65f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        )
    }
}
