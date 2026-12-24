package com.decklauncher.ui.dialogs

import android.content.Context
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.decklauncher.data.MediaStore
import com.decklauncher.data.SoundEffectManager
import com.decklauncher.model.AppItem
import com.decklauncher.model.GlyphMapper
import com.decklauncher.ui.components.NuvIcon
import com.decklauncher.ui.components.VectorIcon
import com.decklauncher.ui.theme.*
import java.io.File

/** In-window gamepad input router: ensures D-Pad, AXIS_HAT_X/Y and Left Stick reach every overlay. */
object OverlayInputBus { @Volatile var handler: ((Int) -> Boolean)? = null }

@Composable
fun RegisterOverlayKeys(key: Any = Unit, onKey: (Int) -> Boolean) {
    val latest by rememberUpdatedState(onKey)
    DisposableEffect(key) {
        val wrapped: (Int) -> Boolean = { code -> latest(code) }
        OverlayInputBus.handler = wrapped
        onDispose { if (OverlayInputBus.handler === wrapped) OverlayInputBus.handler = null }
    }
}

/** In-window hardware modal overlay with edge-to-edge + IME safety and full D-Pad/HAT routing. */
@Composable
fun NuvDialog(
    title: String, subtitle: String? = null, maxWidth: Dp = 540.dp, maxHeightFraction: Float = 0.90f,
    onDismiss: () -> Unit, onKeyEvent: ((Int) -> Boolean)? = null, headerExtra: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val glyphStyle = LocalGlyphStyle.current
    RegisterOverlayKeys(title) { code ->
        if (onKeyEvent?.invoke(code) == true) true
        else if (GlyphMapper.isBackKey(code, glyphStyle)) { SoundEffectManager.playCancelBack(); onDismiss(); true }
        else false
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(ScrimColor).safeDrawingPadding().imePadding()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        Alignment.Center
    ) {
        val maxPanelH = (maxHeight * maxHeightFraction).coerceAtLeast(220.dp)
        Column(
            Modifier.fillMaxWidth(0.92f).widthIn(max = maxWidth).heightIn(max = maxPanelH)
                .clip(RoundedCornerShape(18.dp)).background(SurfaceLow).border(1.dp, BorderActive, RoundedCornerShape(18.dp))
                .drawBehind { drawLine(TopBevel, Offset(18.dp.toPx(), 1f), Offset(size.width - 18.dp.toPx(), 1f), 1.dp.toPx()) }
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = TextWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (headerExtra != null) { headerExtra(); Spacer(Modifier.width(8.dp)) }
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(NeutralBtnBg).border(1.dp, BorderSubtle, CircleShape)
                        .clickable(role = Role.Button) { SoundEffectManager.playMenuClose(); onDismiss() },
                    Alignment.Center
                ) { VectorIcon(NuvIcon.CLOSE, Modifier.size(15.dp), TextPrimary) }
            }
            HorizontalDivider(color = BorderSubtle)
            content()
        }
    }
}

@Composable
fun ModalOptionRow(title: String, subtitle: String? = null, trailing: String? = null, focused: Boolean = false, destructive: Boolean = false, onClick: () -> Unit) {
    val bg = when {
        focused && destructive -> DangerBtnBg; focused -> NeutralBtnBgFocused
        destructive -> DangerBtnBg.copy(alpha = 0.48f); else -> SurfaceMid.copy(alpha = 0.65f)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(11.dp)).background(bg)
            .border(if (focused) 1.5.dp else 1.dp, if (focused) FocusRing else BorderSubtle, RoundedCornerShape(11.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 13.dp, vertical = 8.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (destructive) DangerBtnText else TextWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!trailing.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(trailing, style = MaterialTheme.typography.labelMedium, color = if (focused) TextWhite else TextPrimary, maxLines = 1)
        }
    }
}

@Composable
fun ModalChip(label: String, active: Boolean, focused: Boolean = false, onClick: () -> Unit) {
    val accent = LocalAccentColor.current
    Box(
        Modifier.heightIn(min = 34.dp).clip(RoundedCornerShape(8.dp))
            .background(if (active) accent else if (focused) NeutralBtnBgFocused else NeutralBtnBg)
            .border(if (focused || active) 1.5.dp else 1.dp, if (focused || active) FocusRing else BorderSubtle, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 11.dp, vertical = 6.dp),
        Alignment.Center
    ) { Text(label, style = MaterialTheme.typography.labelMedium, color = TextWhite, maxLines = 1) }
}

@Composable
fun ModalButton(label: String, primary: Boolean = true, destructive: Boolean = false, focused: Boolean = false, onClick: () -> Unit) {
    val bg = when { destructive -> DangerBtnBg; primary -> LocalAccentColor.current; else -> NeutralBtnBg }
    Box(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(bg)
            .border(if (focused) 2.dp else 1.dp, if (focused) FocusRing else BorderSubtle, RoundedCornerShape(10.dp))
            .drawBehind { if (primary || focused) drawLine(TopBevel, Offset(10.dp.toPx(), 1f), Offset(size.width - 10.dp.toPx(), 1f), 1.dp.toPx()) }
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        Alignment.Center
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (destructive) DangerBtnText else TextWhite) }
}

@Composable
fun NuvTextField(value: String, onValueChange: (String) -> Unit, label: String, secret: Boolean = false, singleLine: Boolean = true, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        singleLine = singleLine, visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = LocalAccentColor.current, unfocusedBorderColor = BorderSubtle,
            focusedContainerColor = ColorBgDeep.copy(alpha = 0.55f), unfocusedContainerColor = ColorBgDeep.copy(alpha = 0.35f),
            focusedTextColor = TextWhite, unfocusedTextColor = TextPrimary, focusedLabelColor = TextWhite, unfocusedLabelColor = TextMuted
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun ConfirmActionDialog(title: String, message: String, confirmLabel: String, isDestructive: Boolean = false, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val glyphStyle = LocalGlyphStyle.current
    var selectedBtn by remember { mutableIntStateOf(if (isDestructive) 0 else 1) }
    NuvDialog(title, maxWidth = 420.dp, onDismiss = onDismiss, onKeyEvent = { code ->
        when {
            code == KeyEvent.KEYCODE_DPAD_LEFT -> { selectedBtn = 0; SoundEffectManager.playNavMove(); true }
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> { selectedBtn = 1; SoundEffectManager.playNavMove(); true }
            GlyphMapper.isConfirmKey(code, glyphStyle) -> {
                if (selectedBtn == 1) { SoundEffectManager.playConfirm(); onConfirm() } else { SoundEffectManager.playCancelBack(); onDismiss() }; true
            }
            else -> false
        }
    }) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) {
            ModalButton("Cancelar", primary = false, focused = selectedBtn == 0, onClick = onDismiss)
            ModalButton(confirmLabel, primary = !isDestructive, destructive = isDestructive, focused = selectedBtn == 1, onClick = onConfirm)
        }
    }
}

@Composable
fun TextInputModal(title: String, hint: String, initial: String, secret: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    var reveal by remember { mutableStateOf(false) }
    NuvDialog(title, maxWidth = 460.dp, onDismiss = onDismiss) {
        NuvTextField(text, { text = it }, hint, secret = secret && !reveal)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            if (secret) ModalChip(if (reveal) "Ocultar" else "Mostrar", reveal) { reveal = !reveal } else Spacer(Modifier.width(1.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModalButton("Cancelar", primary = false, onClick = onDismiss)
                ModalButton("Salvar", primary = true) { onSave(text); onDismiss() }
            }
        }
    }
}

fun handleGridDpad(code: Int, idx: Int, size: Int, cols: Int): Int? {
    if (size <= 0) return null
    val next = when (code) {
        KeyEvent.KEYCODE_DPAD_LEFT -> (idx - 1).coerceAtLeast(0)
        KeyEvent.KEYCODE_DPAD_RIGHT -> (idx + 1).coerceAtMost(size - 1)
        KeyEvent.KEYCODE_DPAD_UP -> if (idx - cols >= 0) idx - cols else idx
        KeyEvent.KEYCODE_DPAD_DOWN -> (idx + cols).coerceAtMost(size - 1)
        else -> return null
    }
    if (next != idx) SoundEffectManager.playNavMove()
    return next
}

/** Wraps scrollable dialog content with a subtle bottom fade so rows never look razor-sliced. */
@Composable
fun ScrollFadeBox(modifier: Modifier = Modifier, bgColor: Color = SurfaceLow, content: @Composable BoxScope.() -> Unit) {
    Box(modifier) {
        content()
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(16.dp).background(Brush.verticalGradient(listOf(Color.Transparent, bgColor))))
    }
}

/** Reusable D-Pad navigable icon grid with hoisted CompositionLocals for smooth 60/120fps scrolling. */
@Composable
fun AppIconPickerGrid(
    items: List<AppItem>, focusedIdx: Int, isSelected: (AppItem) -> Boolean,
    onColumnsChanged: (Int) -> Unit, onItemClick: (Int, AppItem) -> Unit, modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = LocalAccentColor.current
    val gridState = rememberLazyGridState()
    LaunchedEffect(focusedIdx, items.size) { if (focusedIdx in items.indices) gridState.animateScrollToItem(focusedIdx) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cols = (maxWidth / 116.dp).toInt().coerceIn(3, 6)
        SideEffect { onColumnsChanged(cols) }
        LazyVerticalGrid(
            state = gridState, columns = GridCells.Fixed(cols),
            contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 3.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(items, key = { _, it -> it.id }, contentType = { _, _ -> "icon_tile" }) { i, item ->
                AppIconGridTile(item, i == focusedIdx, isSelected(item), context, accent) { onItemClick(i, item) }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(16.dp).background(Brush.verticalGradient(listOf(Color.Transparent, SurfaceLow))))
    }
}

@Composable
private fun AppIconGridTile(item: AppItem, focused: Boolean, selected: Boolean, context: Context, accent: Color, onClick: () -> Unit) {
    val coverFile = remember(item.coverPath) { item.coverPath?.let(::File)?.takeIf { it.exists() } }
    val iconBmp by produceState<Bitmap?>(null, item.packageName, coverFile) { value = if (coverFile == null) MediaStore.loadAppIcon(context, item.packageName) else null }
    val bg = when {
        focused && selected -> accent.copy(alpha = 0.34f); focused -> NeutralBtnBgFocused
        selected -> accent.copy(alpha = 0.18f); else -> SurfaceMid.copy(alpha = 0.68f)
    }
    Box(
        Modifier.fillMaxWidth().height(108.dp).clip(RoundedCornerShape(12.dp)).background(bg)
            .border(if (focused) 2.dp else 1.dp, if (focused) FocusRing else if (selected) accent else BorderSubtle, RoundedCornerShape(12.dp))
            .drawBehind { if (!focused) drawLine(TopBevel, Offset(12.dp.toPx(), 1f), Offset(size.width - 12.dp.toPx(), 1f), 1.dp.toPx()) }
            .clickable(role = Role.Button, onClick = onClick).padding(8.dp)
    ) {
        Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(11.dp)).background(SurfaceLow), Alignment.Center) {
                when {
                    coverFile != null -> AsyncImage(ImageRequest.Builder(context).data(coverFile).size(128, 128).build(), item.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    iconBmp != null -> Image(iconBmp!!.asImageBitmap(), item.label, Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(9.dp)))
                    else -> VectorIcon(NuvIcon.GAMEPAD, Modifier.size(24.dp), TextPrimary)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(item.label, style = MaterialTheme.typography.labelMedium, color = if (focused || selected) TextWhite else TextPrimary, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
        }
        if (selected) {
            Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(accent), Alignment.Center) {
                VectorIcon(NuvIcon.CHECK, Modifier.size(11.dp), TextWhite)
            }
        }
    }
}
