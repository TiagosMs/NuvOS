package com.decklauncher.ui.components

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.decklauncher.data.*
import com.decklauncher.model.*
import com.decklauncher.ui.dialogs.RegisterOverlayKeys
import com.decklauncher.ui.theme.*
import java.io.File

/** Always-mounted PS5-style bottom command deck so enter AND exit animations play smoothly. */
@Composable
fun GameHubSheet(app: AppItem?, isVisible: Boolean, vm: LauncherViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val accent = LocalAccentColor.current
    val glyphStyle = LocalGlyphStyle.current
    val focusRequester = remember { FocusRequester() }
    var selectedIdx by remember { mutableIntStateOf(0) }
    var lastApp by remember { mutableStateOf(app) }
    if (app != null) lastApp = app
    val target = lastApp

    LaunchedEffect(isVisible) {
        if (isVisible) { selectedIdx = 0; runCatching { focusRequester.requestFocus() } }
    }

    fun handleKey(item: AppItem, code: Int): Boolean = when {
        code == KeyEvent.KEYCODE_DPAD_UP || GlyphMapper.isBackKey(code, glyphStyle) -> {
            SoundEffectManager.playMenuClose(); vm.closeOverlay(); true
        }
        code == KeyEvent.KEYCODE_DPAD_LEFT -> { if (selectedIdx > 0) { selectedIdx--; SoundEffectManager.playNavMove() }; true }
        code == KeyEvent.KEYCODE_DPAD_RIGHT -> { if (selectedIdx < 3) { selectedIdx++; SoundEffectManager.playNavMove() }; true }
        code == KeyEvent.KEYCODE_BUTTON_X -> { vm.setOverlay(Overlay.GameMetadataEditor(item)); true }
        code == KeyEvent.KEYCODE_BUTTON_Y -> { SoundEffectManager.playConfirm(); vm.toggleFavorite(item); true }
        code == KeyEvent.KEYCODE_BUTTON_SELECT -> { vm.setOverlay(Overlay.ItemMenu(item)); true }
        GlyphMapper.isConfirmKey(code, glyphStyle) -> {
            when (selectedIdx) {
                0 -> { vm.closeOverlay(); vm.requestLaunch(item) }
                1 -> { SoundEffectManager.playConfirm(); vm.toggleFavorite(item) }
                2 -> vm.setOverlay(Overlay.GameMetadataEditor(item))
                3 -> vm.setOverlay(Overlay.ItemMenu(item))
            }
            true
        }
        else -> false
    }

    if (isVisible && target != null) {
        RegisterOverlayKeys("game_hub_${target.id}") { code -> handleKey(target, code) }
    }

    AnimatedVisibility(
        visible = isVisible && target != null,
        enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(Motion.Base, easing = Motion.EaseOut)) + fadeIn(tween(Motion.Fast)),
        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(Motion.Fast, easing = Motion.EaseOut)) + fadeOut(tween(Motion.Fast)),
        modifier = modifier
    ) {
        val item = target ?: return@AnimatedVisibility
        val platform = remember(item.systemId) { PlatformRegistry.get(item.systemId) }
        val platformLabel = platform?.name ?: when {
            item.itemType == ItemType.CLOUD -> "Cloud Streaming"
            item.itemType == ItemType.SHORTCUT -> "Atalho Fixado"
            item.category == AppCategory.EMULADORES -> "Emulador"
            else -> "Android"
        }
        val platformColor = platform?.let { Color(it.colorHex) } ?: accent
        val coverFile = remember(item.coverPath, item.id) {
            item.coverPath?.let(::File)?.takeIf { it.exists() } ?: MediaStore.getCoverFile(context, item.id)
        }
        val iconBmp by produceState<Bitmap?>(null, item.packageName, coverFile) {
            value = if (coverFile == null) MediaStore.loadAppIcon(context, item.packageName) else null
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) false else handleKey(item, ev.nativeKeyEvent.keyCode)
                }
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(SurfaceLow.copy(alpha = 0.98f))
                .border(1.dp, BorderActive, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .drawBehind { drawLine(TopBevel, Offset(24.dp.toPx(), 1f), Offset(size.width - 24.dp.toPx(), 1f), 1.dp.toPx()) }
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    // Anchor thumbnail (cover or real app icon)
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceMid)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp)),
                        Alignment.Center
                    ) {
                        when {
                            coverFile != null -> AsyncImage(
                                model = ImageRequest.Builder(context).data(coverFile).size(160, 160).build(),
                                contentDescription = item.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                            )
                            iconBmp != null -> Image(iconBmp!!.asImageBitmap(), item.label, Modifier.fillMaxSize().padding(6.dp).clip(RoundedCornerShape(8.dp)))
                            else -> VectorIcon(NuvIcon.GAMEPAD, Modifier.size(26.dp), TextPrimary)
                        }
                    }

                    // Title + quiet editorial facts
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(platformColor))
                            val facts = buildList {
                                add(platformLabel)
                                item.year?.let { add(it.toString()) }
                                item.genre?.takeIf { it.isNotBlank() }?.let { add(it) }
                                if (item.discPaths.size > 1) add("${item.discPaths.size} discos")
                            }.joinToString("  ·  ")
                            Text(facts, style = MaterialTheme.typography.labelSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(item.label, style = MaterialTheme.typography.headlineSmall, color = TextWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!item.synopsis.isNullOrBlank()) {
                            Text(item.synopsis, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // Tabular session telemetry
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(LibraryRepository.formatLastPlayed(item.lastPlayedAt), style = MaterialTheme.typography.labelMedium, color = TextWhite)
                        Text("${LibraryRepository.formatPlayTime(item.playSeconds)}  ·  ${item.playCount}x", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }

                // Action Row
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    HubButton(GlyphMapper.label(GamepadAction.CONFIRM, glyphStyle), "Iniciar", selectedIdx == 0, primary = true, accent = accent) {
                        vm.closeOverlay(); vm.requestLaunch(item)
                    }
                    HubButton(GlyphMapper.label(GamepadAction.ADD, glyphStyle), if (item.isFavorite) "Favorito" else "Favoritar", selectedIdx == 1, primary = false, accent = accent) {
                        SoundEffectManager.playConfirm(); vm.toggleFavorite(item)
                    }
                    HubButton(GlyphMapper.label(GamepadAction.OPTIONS, glyphStyle), "Metadados", selectedIdx == 2, primary = false, accent = accent) {
                        vm.setOverlay(Overlay.GameMetadataEditor(item))
                    }
                    HubButton(GlyphMapper.label(GamepadAction.SELECT, glyphStyle), "Opções", selectedIdx == 3, primary = false, accent = accent) {
                        vm.setOverlay(Overlay.ItemMenu(item))
                    }
                }
            }
        }
    }
}

@Composable
private fun HubButton(glyph: String, label: String, focused: Boolean, primary: Boolean, accent: Color, onClick: () -> Unit) {
    val bg = when {
        focused && primary -> accent
        focused -> NeutralBtnBgFocused
        primary -> accent.copy(alpha = 0.58f)
        else -> NeutralBtnBg
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(if (focused) 1.5.dp else 1.dp, if (focused) FocusRing else BorderSubtle, RoundedCornerShape(10.dp))
            .drawBehind {
                if (focused || primary) drawLine(TopBevel, Offset(10.dp.toPx(), 1f), Offset(size.width - 10.dp.toPx(), 1f), 1.dp.toPx())
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp)
    ) {
        KeycapBadge(glyph)
        Text(label, style = MaterialTheme.typography.labelLarge, color = TextWhite, maxLines = 1)
    }
}
