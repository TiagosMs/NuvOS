package com.decklauncher.ui.dialogs

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.decklauncher.data.LauncherUiState
import com.decklauncher.data.LauncherViewModel
import com.decklauncher.data.SoundEffectManager
import com.decklauncher.model.GlyphMapper
import com.decklauncher.model.LauncherInterface
import com.decklauncher.ui.theme.*

/** Visual 3-card Interface Chooser shown on initial open and in Configurações → Aparência. */
@Composable
fun InterfacePickerDialog(ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val glyphStyle = LocalGlyphStyle.current
    val accent = LocalAccentColor.current
    val options = LauncherInterface.entries
    var idx by remember { mutableIntStateOf(options.indexOf(ui.launcherInterface).coerceAtLeast(0)) }

    fun applySelected() {
        SoundEffectManager.playConfirm()
        vm.selectInterface(options[idx], closePicker = true)
    }

    NuvDialog(
        title = "Escolher Interface",
        subtitle = "◄ ► navega  ·  A aplica  ·  Você pode trocar depois em Configurações → Aparência",
        maxWidth = 760.dp,
        onDismiss = {
            vm.selectInterface(ui.launcherInterface, closePicker = true)
            onDismiss()
        },
        onKeyEvent = { code ->
            when {
                code == KeyEvent.KEYCODE_DPAD_LEFT -> { if (idx > 0) { idx--; SoundEffectManager.playNavMove() }; true }
                code == KeyEvent.KEYCODE_DPAD_RIGHT -> { if (idx < options.lastIndex) { idx++; SoundEffectManager.playNavMove() }; true }
                GlyphMapper.isConfirmKey(code, glyphStyle) -> { applySelected(); true }
                else -> false
            }
        }
    ) {
        Row(Modifier.fillMaxWidth().weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            options.forEachIndexed { i, iface ->
                val focused = i == idx
                val desc = when (iface) {
                    LauncherInterface.NUVOS -> "Hero cinematográfico, logo 3D e capas retrato"
                    LauncherInterface.SWITCH_DARK -> "Switch 2 Basic Black, capas 1:1 e dock flutuante"
                    LauncherInterface.SWITCH_LIGHT -> "Switch 2 Basic White, capas 1:1 e dock flutuante"
                }
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (focused) SurfaceMid else SurfaceLow)
                        .border(if (focused) 2.dp else 1.dp, if (focused) FocusRing else BorderSubtle, RoundedCornerShape(14.dp))
                        .clickable { if (idx == i) applySelected() else { idx = i; SoundEffectManager.playNavMove() } }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InterfaceMiniPreview(iface, accent, Modifier.fillMaxWidth().aspectRatio(16f / 10f))
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(iface.label, style = MaterialTheme.typography.titleSmall, color = TextWhite, maxLines = 1)
                        if (ui.launcherInterface == iface) {
                            Box(Modifier.clip(RoundedCornerShape(4.dp)).background(accent).padding(horizontal = 5.dp, vertical = 1.dp)) {
                                Text("Atual", style = MaterialTheme.typography.labelSmall, color = TextWhite)
                            }
                        }
                    }
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 2)
                }
            }
        }

        HorizontalDivider(color = BorderSubtle)
        Row(Modifier.fillMaxWidth(), Arrangement.End, Alignment.CenterVertically) {
            ModalButton("Usar ${options[idx].label}") { applySelected() }
        }
    }
}

@Composable
private fun InterfaceMiniPreview(iface: LauncherInterface, accent: Color, modifier: Modifier) {
    when (iface) {
        LauncherInterface.NUVOS -> {
            Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF10131A)).border(1.dp, BorderSubtle, RoundedCornerShape(10.dp)).padding(8.dp)) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(0.5f).background(Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent))))
                Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Box(Modifier.size(width = 36.dp, height = 5.dp).clip(CircleShape).background(TextWhite.copy(alpha = 0.7f)))
                        Box(Modifier.size(width = 24.dp, height = 5.dp).clip(CircleShape).background(TextMuted.copy(alpha = 0.6f)))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(width = 58.dp, height = 8.dp).clip(RoundedCornerShape(2.dp)).background(TextWhite))
                        Box(Modifier.size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(TextMuted))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                        Box(Modifier.size(width = 24.dp, height = 34.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.7f)).border(1.5.dp, FocusRing, RoundedCornerShape(4.dp)))
                        repeat(4) {
                            Box(Modifier.size(width = 22.dp, height = 30.dp).clip(RoundedCornerShape(4.dp)).background(SurfaceHigh))
                        }
                    }
                }
            }
        }
        LauncherInterface.SWITCH_DARK, LauncherInterface.SWITCH_LIGHT -> {
            val light = iface == LauncherInterface.SWITCH_LIGHT
            val bg = if (light) Color(0xFFEBEBEB) else Color(0xFF2D2D2D)
            val tile = if (light) Color.White else Color(0xFF3E4148)
            val dock = if (light) Color.White else Color(0xFF42454C)
            val cyan = Color(0xFF24D8FF)
            val tileCols = listOf(Color(0xFF3B82F6), Color(0xFFEAB308), Color(0xFFEF4444), Color(0xFF10B981))
            Box(modifier.clip(RoundedCornerShape(10.dp)).background(bg).border(1.dp, BorderSubtle, RoundedCornerShape(10.dp)).padding(8.dp)) {
                Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFE60012)))
                        Box(Modifier.size(width = 22.dp, height = 4.dp).clip(CircleShape).background(if (light) Color(0xFF333333) else Color.White.copy(alpha = 0.8f)))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        tileCols.forEachIndexed { idx, col ->
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(5.dp))
                                    .background(col.copy(alpha = if (idx == 0) 0.9f else 0.72f))
                                    .then(if (idx == 0) Modifier.border(1.5.dp, cyan, RoundedCornerShape(5.dp)) else Modifier.border(0.5.dp, tile, RoundedCornerShape(5.dp)))
                            )
                        }
                    }
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(dock).padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(Color(0xFFE60012), Color(0xFFF59E0B), Color(0xFF22C55E), Color(0xFFEF4444), Color(0xFF3B82F6), Color(0xFF06B6D4), Color(0xFF9CA3AF), Color(0xFF9CA3AF)).forEach { c ->
                            Box(Modifier.size(5.dp).clip(CircleShape).background(c))
                        }
                    }
                }
            }
        }
    }
}
