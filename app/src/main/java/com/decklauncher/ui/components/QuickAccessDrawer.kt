package com.decklauncher.ui.components

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.decklauncher.data.*
import com.decklauncher.model.GlyphMapper
import com.decklauncher.model.PerformanceMode
import com.decklauncher.ui.dialogs.RegisterOverlayKeys
import com.decklauncher.ui.theme.*

/** SteamOS-inspired right hardware blade with quiet hairline sections and real Display.Mode Hz control. */
@Composable
fun QuickAccessDrawer(
    ui: LauncherUiState,
    isVisible: Boolean,
    vm: LauncherViewModel,
    onSelectHz: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val glyphStyle = LocalGlyphStyle.current
    val accent = LocalAccentColor.current
    val focusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    val am = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVol = remember { (am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1) }

    var volume by remember { mutableFloatStateOf(0.5f) }
    var brightness by remember { mutableFloatStateOf(0.65f) }
    var selectedRow by remember { mutableIntStateOf(0) }
    var selectedLetter by remember { mutableStateOf('A') }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            selectedRow = 0
            volume = (am?.getStreamVolume(AudioManager.STREAM_MUSIC)?.toFloat() ?: 7f) / maxVol
            val wb = activity?.window?.attributes?.screenBrightness ?: -1f
            brightness = if (wb >= 0f) wb else runCatching { (Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 165) / 255f).coerceIn(0.05f, 1f) }.getOrDefault(0.65f)
            runCatching { focusRequester.requestFocus() }
        }
    }
    LaunchedEffect(selectedRow) { scrollState.animateScrollTo((selectedRow * 96).coerceAtMost(scrollState.maxValue)) }

    fun setBright(v: Float) {
        val c = v.coerceIn(0.05f, 1f)
        if (Settings.System.canWrite(context)) runCatching { Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (c * 255).toInt()) }
        activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = c } }
    }
    fun setVol(v: Float) { am?.setStreamVolume(AudioManager.STREAM_MUSIC, (v * maxVol).toInt().coerceIn(0, maxVol), 0) }
    fun stepRow(delta: Int) {
        when (selectedRow) {
            0 -> { brightness = (brightness + delta * 0.1f).coerceIn(0.05f, 1f); setBright(brightness) }
            1 -> { volume = (volume + delta * 0.1f).coerceIn(0f, 1f); setVol(volume) }
            2 -> {
                val i = (ui.supportedRefreshRates.indexOf(ui.currentRefreshRate).coerceAtLeast(0) + delta).coerceIn(0, ui.supportedRefreshRates.lastIndex)
                onSelectHz(ui.supportedRefreshRates[i])
            }
            3 -> {
                val ms = PerformanceMode.entries
                vm.updatePreference({ PrefsStore.setPerformanceMode(context, ms[(ms.indexOf(ui.performanceMode) + delta).coerceIn(0, ms.lastIndex)]) })
            }
            4 -> if (delta < 0) vm.updatePreference({ PrefsStore.setSfxEnabled(context, !ui.sfxEnabled) }) else vm.updatePreference({ PrefsStore.setThemeMusicEnabled(context, !ui.themeMusicEnabled) })
            5 -> vm.openSystemSettings(if (delta < 0) Settings.ACTION_WIFI_SETTINGS else Settings.ACTION_BLUETOOTH_SETTINGS)
            6 -> selectedLetter = (selectedLetter.code + delta).coerceIn('A'.code, 'Z'.code).toChar()
        }
        SoundEffectManager.playNavMove()
    }

    fun handleKey(code: Int): Boolean = when {
        code == KeyEvent.KEYCODE_BUTTON_THUMBR || GlyphMapper.isBackKey(code, glyphStyle) -> { SoundEffectManager.playMenuClose(); vm.closeOverlay(); true }
        code == KeyEvent.KEYCODE_DPAD_UP -> { if (selectedRow > 0) { selectedRow--; SoundEffectManager.playNavMove() }; true }
        code == KeyEvent.KEYCODE_DPAD_DOWN -> { if (selectedRow < 6) { selectedRow++; SoundEffectManager.playNavMove() }; true }
        code == KeyEvent.KEYCODE_DPAD_LEFT -> { stepRow(-1); true }
        code == KeyEvent.KEYCODE_DPAD_RIGHT -> { stepRow(1); true }
        GlyphMapper.isConfirmKey(code, glyphStyle) -> {
            when (selectedRow) {
                4 -> vm.updatePreference({ PrefsStore.setSfxEnabled(context, !ui.sfxEnabled) })
                5 -> vm.openSystemSettings(Settings.ACTION_WIFI_SETTINGS)
                6 -> { vm.jumpToLetter(selectedLetter); vm.closeOverlay() }
            }
            SoundEffectManager.playConfirm(); true
        }
        else -> false
    }

    if (isVisible) RegisterOverlayKeys("quick_access") { code -> handleKey(code) }

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(Motion.Base, easing = Motion.EaseOut)) + fadeIn(tween(Motion.Fast)),
        exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(Motion.Fast, easing = Motion.EaseOut)) + fadeOut(tween(Motion.Fast)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 276.dp, max = 336.dp)
                .fillMaxHeight()
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { ev -> if (ev.type != KeyEventType.KeyDown) false else handleKey(ev.nativeKeyEvent.keyCode) }
                .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                .background(SurfaceLow.copy(alpha = 0.98f))
                .border(1.dp, BorderActive, RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Hardware Telemetry Header
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Acesso Rápido", style = MaterialTheme.typography.titleLarge, color = TextWhite)
                        val info = buildList {
                            add("${ui.batteryPct}%" + if (ui.isCharging) " ⚡" else "")
                            if (ui.batteryTempC > 1f) add("${ui.batteryTempC.toInt()}°C")
                            if (ui.currentTime.isNotBlank()) add(ui.currentTime)
                        }.joinToString("  ·  ")
                        Text(info, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceMid)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("${ui.currentRefreshRate} Hz", style = MaterialTheme.typography.labelMedium, color = accent)
                    }
                }
                HorizontalDivider(color = BorderSubtle)

                QuickSection("Brilho", "${(brightness * 100).toInt()}%", selectedRow == 0, accent) {
                    Slider(brightness, { brightness = it; setBright(it) }, Modifier.height(26.dp), colors = SliderDefaults.colors(TextWhite, accent, inactiveTrackColor = SurfaceHigh))
                }
                QuickSection("Volume", "${(volume * 100).toInt()}%", selectedRow == 1, accent) {
                    Slider(volume, { volume = it; setVol(it) }, Modifier.height(26.dp), colors = SliderDefaults.colors(TextWhite, accent, inactiveTrackColor = SurfaceHigh))
                }
                QuickSection("Taxa de Tela", null, selectedRow == 2, accent) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ui.supportedRefreshRates.forEach { hz -> QuickChip("$hz Hz", hz == ui.currentRefreshRate, accent) { onSelectHz(hz) } }
                    }
                }
                QuickSection("Desempenho", null, selectedRow == 3, accent) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PerformanceMode.entries.forEach { m ->
                            QuickChip(m.label, m == ui.performanceMode, accent) { vm.updatePreference({ PrefsStore.setPerformanceMode(context, m) }) }
                        }
                    }
                }
                QuickSection("Áudio do Launcher", null, selectedRow == 4, accent) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickChip(if (ui.sfxEnabled) "SFX On" else "SFX Off", ui.sfxEnabled, accent) { vm.updatePreference({ PrefsStore.setSfxEnabled(context, !ui.sfxEnabled) }) }
                        QuickChip(if (ui.themeMusicEnabled) "Música On" else "Música Off", ui.themeMusicEnabled, accent) { vm.updatePreference({ PrefsStore.setThemeMusicEnabled(context, !ui.themeMusicEnabled) }) }
                    }
                }
                QuickSection("Conectividade", null, selectedRow == 5, accent) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickChip("Wi-Fi", false, accent) { vm.openSystemSettings(Settings.ACTION_WIFI_SETTINGS) }
                        QuickChip("Bluetooth", false, accent) { vm.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS) }
                    }
                }
                QuickSection("Salto Alfabético", null, selectedRow == 6, accent) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            QuickChip("◄", false, accent) { if (selectedLetter > 'A') selectedLetter-- }
                            Text("$selectedLetter", style = MaterialTheme.typography.titleMedium, color = TextWhite)
                            QuickChip("►", false, accent) { if (selectedLetter < 'Z') selectedLetter++ }
                        }
                        QuickChip("Pular", true, accent) { vm.jumpToLetter(selectedLetter); vm.closeOverlay() }
                    }
                }
            }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(18.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, SurfaceLow)))
            )
        }
    }
}

@Composable
private fun QuickSection(label: String, valueText: String?, focused: Boolean, accent: Color, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) SurfaceMid else Color.Transparent)
            .drawBehind {
                if (focused) {
                    drawLine(accent, Offset(0f, 8.dp.toPx()), Offset(0f, size.height - 8.dp.toPx()), 3.dp.toPx())
                } else {
                    drawLine(BorderSubtle, Offset(8.dp.toPx(), size.height), Offset(size.width - 8.dp.toPx(), size.height), 1.dp.toPx())
                }
            }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (focused) TextWhite else TextPrimary)
            if (valueText != null) Text(valueText, style = MaterialTheme.typography.labelMedium, color = if (focused) accent else TextMuted)
        }
        content()
    }
}

@Composable
private fun QuickChip(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) accent else NeutralBtnBg)
            .border(1.dp, if (active) FocusRing else BorderSubtle, RoundedCornerShape(7.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        Alignment.Center
    ) { Text(label, style = MaterialTheme.typography.labelMedium, color = TextWhite, maxLines = 1) }
}
