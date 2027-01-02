package com.decklauncher.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.decklauncher.data.*
import com.decklauncher.model.*
import com.decklauncher.ui.components.BootIntroPlayer
import com.decklauncher.ui.components.GameHubSheet
import com.decklauncher.ui.components.NuvIcon
import com.decklauncher.ui.components.QuickAccessDrawer
import com.decklauncher.ui.components.VectorIcon
import com.decklauncher.ui.theme.*
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

private data class Sw2Palette(
    val isLight: Boolean,
    val bg: Color,
    val emptyCardBg: Color,
    val emptyCardBorder: Color,
    val dockBg: Color,
    val dockBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val focusLabel: Color,
    val hairline: Color,
    val neutralIcon: Color,
    val chipBg: Color,
    val glyphCircleBg: Color,
    val glyphCircleFg: Color
)

private val Sw2FocusBrush = Brush.linearGradient(
    listOf(Color(0xFF1CE5FF), Color(0xFF63F6E5), Color(0xFF00B2FF))
)

private data class Sw2DockSpec(val label: String, val tint: Color, val tabMatch: Int? = null)

private fun buildSw2Palette(isLight: Boolean, isOled: Boolean): Sw2Palette = if (isLight) {
    Sw2Palette(
        isLight = true,
        bg = Color(0xFFEBEBEB),
        emptyCardBg = Color(0xFFFFFFFF),
        emptyCardBorder = Color(0xFFE2E2E2),
        dockBg = Color(0xFFFFFFFF),
        dockBorder = Color(0xFFDCDCDC),
        textPrimary = Color(0xFF2B2B2B),
        textSecondary = Color(0xFF666B73),
        focusLabel = Color(0xFF0076D6),
        hairline = Color(0xFFD3D3D3),
        neutralIcon = Color(0xFF5A5E66),
        chipBg = Color(0xFFE0E2E6),
        glyphCircleBg = Color(0xFF2B2B2B),
        glyphCircleFg = Color(0xFFFFFFFF)
    )
} else {
    Sw2Palette(
        isLight = false,
        bg = if (isOled) Color.Black else Color(0xFF2D2D2D),
        emptyCardBg = Color(0xFF393B40),
        emptyCardBorder = Color(0xFF474A52),
        dockBg = Color(0xFF41444A),
        dockBorder = Color(0xFF50545D),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFB5BAC4),
        focusLabel = Color(0xFF4AD8FF),
        hairline = Color(0xFF43464E),
        neutralIcon = Color(0xFFE4E7EC),
        chipBg = Color(0xFF3D4047),
        glyphCircleBg = Color(0xFFEAECEF),
        glyphCircleFg = Color(0xFF1F2126)
    )
}

@Composable
fun Switch2HomeScreen(ui: LauncherUiState, vm: LauncherViewModel, onSelectHz: (Int) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val glyphStyle = LocalGlyphStyle.current
    val isLight = ui.launcherInterface == LauncherInterface.SWITCH_LIGHT
    val pal = remember(isLight, ui.backgroundMode) { buildSw2Palette(isLight, ui.backgroundMode == BackgroundMode.OLED) }
    val idleEnabled = ui.overlay == Overlay.None && ui.activeIntroFile == null && !ui.isLaunchingFade
    val focusedItem = ui.visibleItems.getOrNull(ui.selectedIndex)

    LaunchedEffect(focusedItem?.id, ui.themeMusicEnabled, idleEnabled) {
        if (focusedItem != null && idleEnabled && ui.themeMusicEnabled) ThemeMusicManager.playTheme(context, focusedItem.id)
        else ThemeMusicManager.stopTheme()
    }

    val dockItems = remember(pal.neutralIcon) {
        listOf(
            Sw2DockSpec("Jogos", Color(0xFFE60012), tabMatch = 0),
            Sw2DockSpec("Todos os Jogos", Color(0xFFF59E0B), tabMatch = 1),
            Sw2DockSpec("Emuladores", Color(0xFF22C55E), tabMatch = 2),
            Sw2DockSpec("Minhas Lojas", Color(0xFFEF4444)),
            Sw2DockSpec("Apps", Color(0xFF3B82F6), tabMatch = 3),
            Sw2DockSpec("Arquivos", Color(0xFF06B6D4)),
            Sw2DockSpec("Adicionar Jogo", pal.neutralIcon),
            Sw2DockSpec("Busca Global", pal.neutralIcon),
            Sw2DockSpec("Configurações", pal.neutralIcon),
            Sw2DockSpec("Menu Rápido", pal.neutralIcon)
        )
    }

    Box(modifier.fillMaxSize().background(pal.bg)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenH = maxHeight
            val tileSize: Dp = (screenH * 0.42f).coerceIn(136.dp, 232.dp)
            val compactH = screenH < 460.dp

            Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
                // 1. Minimalist Switch 2 Top Bar (Avatar Left, Clock + Wi-Fi + Battery Right)
                Switch2TopBar(ui, pal, compactH, context, vm)

                // 2. Center Stage: 1:1 Rounded Square Tiles (or Apps/Grid View)
                Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                    when {
                        ui.isLoading -> CircularProgressIndicator(color = pal.focusLabel)
                        ui.selectedTab == 3 -> Switch2AppsGrid(
                            apps = ui.visibleItems,
                            selectedIndex = ui.selectedIndex,
                            storePackages = ui.storePackages,
                            isFocused = ui.focusArea == FocusArea.CAROUSEL,
                            isFastRepeating = ui.isFastRepeating,
                            pal = pal,
                            context = context,
                            onColumnsChanged = { vm.appsGridCols = it },
                            onSelect = vm::setSelectedIndex,
                            onLaunch = vm::requestLaunch,
                            onOptions = { vm.setOverlay(Overlay.ItemMenu(it)) }
                        )
                        ui.visibleItems.isEmpty() -> Switch2EmptyRow(ui.selectedTab, ui.favoritesOnly, tileSize, pal) {
                            when {
                                ui.favoritesOnly -> vm.toggleFavoritesFilter()
                                ui.selectedTab == 1 -> vm.setOverlay(Overlay.RomFolders)
                                ui.selectedTab == 2 -> vm.setOverlay(Overlay.CustomEmulators)
                                else -> vm.setOverlay(Overlay.AddGame)
                            }
                        }
                        ui.layoutMode == LayoutMode.GRID -> Switch2SquareGrid(ui, pal, context, density, vm)
                        else -> Switch2GameCarousel(ui, tileSize, pal, context, density, vm)
                    }
                }

                // 3. Signature Switch 2 Floating Pill Dock + Focused Label Underneath
                Switch2PillDock(
                    items = dockItems,
                    activeTab = ui.selectedTab,
                    dockFocused = ui.focusArea == FocusArea.BOTTOM_DOCK,
                    focusedIdx = ui.dockIndex,
                    pal = pal,
                    compactH = compactH,
                    onClick = { idx ->
                        vm.setDockIndex(idx)
                        SoundEffectManager.playConfirm()
                        vm.executeSwitchDockAction(idx)
                    }
                )

                // 4. Switch 2 Minimal Bottom Legend & Handheld Silhouette
                Switch2BottomBar(
                    ui = ui,
                    hasFocusedItem = focusedItem != null,
                    glyphStyle = glyphStyle,
                    pal = pal,
                    onHandheldClick = { vm.setOverlay(Overlay.QuickAccess) },
                    onDetails = {
                        focusedItem?.let { item ->
                            if (ui.selectedTab == 3) {
                                vm.setOverlay(Overlay.Confirm("Desinstalar?", "Deseja desinstalar \"${item.label}\"?", "Desinstalar", true) {
                                    vm.closeOverlay(); vm.requestUninstall(item.packageName)
                                })
                            } else vm.setOverlay(Overlay.GameHub(item))
                        }
                    },
                    onOptions = { focusedItem?.let { vm.setOverlay(Overlay.ItemMenu(it)) } },
                    onConfirm = {
                        when (ui.focusArea) {
                            FocusArea.TOP_BAR -> vm.setOverlay(Overlay.AvatarPicker)
                            FocusArea.BOTTOM_DOCK -> vm.executeSwitchDockAction(ui.dockIndex)
                            FocusArea.CAROUSEL -> focusedItem?.let { vm.requestLaunch(it) }
                        }
                    }
                )
            }
        }

        GameHubSheet((ui.overlay as? Overlay.GameHub)?.item, ui.overlay is Overlay.GameHub, vm, Modifier.align(Alignment.BottomCenter))
        QuickAccessDrawer(ui, ui.overlay is Overlay.QuickAccess, vm, onSelectHz, Modifier.align(Alignment.CenterEnd))
        ui.activeIntroFile?.let { BootIntroPlayer(it, vm::onIntroFinished) }
        if (ui.isLaunchingFade) Box(Modifier.fillMaxSize().background(Color.Black))
    }
}

@Composable
private fun Switch2TopBar(ui: LauncherUiState, pal: Sw2Palette, compactH: Boolean, ctx: Context, vm: LauncherViewModel) {
    val avatarFocused = ui.focusArea == FocusArea.TOP_BAR
    val customAvatar = remember(ui.avatarId, ui.mediaVersion) {
        if (ui.avatarId == -1) MediaStore.getAvatarFile(ctx).takeIf { it.exists() } else null
    }
    val avatarColor = Color(PrefsStore.AVATAR_COLORS.getOrElse(ui.avatarId.coerceAtLeast(0)) { PrefsStore.AVATAR_COLORS[0] })

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = if (compactH) 12.dp else 20.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(if (compactH) 42.dp else 48.dp)
                    .clip(CircleShape)
                    .then(
                        if (avatarFocused) Modifier.border(3.dp, Sw2FocusBrush, CircleShape).padding(3.dp)
                        else Modifier.border(2.dp, if (pal.isLight) Color.White else Color(0xFF595D66), CircleShape)
                    )
                    .clip(CircleShape)
                    .background(avatarColor)
                    .clickable(role = Role.Button) { vm.setOverlay(Overlay.AvatarPicker) },
                Alignment.Center
            ) {
                if (customAvatar != null) {
                    AsyncImage(
                        ImageRequest.Builder(ctx).data(customAvatar).setParameter("lm", customAvatar.lastModified()).setParameter("v", ui.mediaVersion).size(128, 128).build(),
                        ui.profileName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(ui.profileName.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
            }

            if (avatarFocused) {
                Text("Página de ${ui.profileName}", style = MaterialTheme.typography.titleSmall, color = pal.focusLabel, fontWeight = FontWeight.Medium)
            } else if (ui.selectedTab != 0 || ui.favoritesOnly) {
                val sectionLabel = buildList {
                    when (ui.selectedTab) {
                        1 -> add("Todos os Jogos")
                        2 -> add("Emuladores")
                        3 -> add("Todos os Apps")
                    }
                    if (ui.favoritesOnly) add("★ Favoritos")
                }.joinToString(" · ")
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(pal.chipBg)
                        .clickable { if (ui.favoritesOnly) vm.toggleFavoritesFilter() else vm.selectTab(0) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(sectionLabel, style = MaterialTheme.typography.labelMedium, color = pal.textPrimary)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ui.currentTime.isNotBlank()) {
                Text(ui.currentTime, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = pal.textPrimary)
            }
            Switch2WifiIcon(ui.wifiBars, pal.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${ui.batteryPct}%", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = pal.textPrimary)
                Switch2BatteryIcon(ui.batteryPct, ui.isCharging, pal.textPrimary)
            }
        }
    }
}

@Composable
private fun Switch2GameCarousel(
    ui: LauncherUiState,
    tileSize: Dp,
    pal: Sw2Palette,
    ctx: Context,
    density: Density,
    vm: LauncherViewModel
) {
    val items = ui.visibleItems
    val safeIdx = ui.selectedIndex.coerceIn(0, items.lastIndex)
    val focused = items[safeIdx]
    val carFocused = ui.focusArea == FocusArea.CAROUSEL
    val rowState = rememberLazyListState()

    LaunchedEffect(ui.selectedTab) { rowState.scrollToItem(safeIdx) }
    LaunchedEffect(ui.selectedTab, safeIdx) {
        if (ui.isFastRepeating) rowState.scrollToItem(safeIdx) else rowState.animateScrollToItem(safeIdx)
    }

    val startPad = 48.dp
    val startPadPx = with(density) { startPad.roundToPx() }
    val focusedOffsetPx by remember(safeIdx) {
        derivedStateOf {
            rowState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == safeIdx }?.offset ?: 0
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxTitleX = with(density) { (maxWidth - 280.dp).coerceAtLeast(startPad).roundToPx() }
        val titleX = (startPadPx + focusedOffsetPx).coerceIn(startPadPx, maxTitleX)

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Signature Switch 2 Cyan Floating Title Directly Above the Focused Tile
            Box(Modifier.fillMaxWidth().height(26.dp)) {
                if (carFocused) {
                    Row(
                        modifier = Modifier.offset { IntOffset(titleX, 0) }.widthIn(max = 360.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch2MiniCardIcon(pal.focusLabel)
                        Text(
                            text = focused.label,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            color = pal.focusLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(start = startPad, end = startPad, top = 4.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(items, key = { _, it -> it.id }, contentType = { _, _ -> "sw2_tile" }) { idx, item ->
                    Switch2GameTile(
                        item = item,
                        isFocused = carFocused && idx == safeIdx,
                        isReordering = ui.isReorderMode,
                        tileSize = tileSize,
                        pal = pal,
                        mediaVersion = ui.mediaVersion,
                        ctx = ctx,
                        density = density,
                        onClick = { if (idx == safeIdx && carFocused) vm.requestLaunch(item) else vm.setSelectedIndex(idx) },
                        onLongClick = { vm.setSelectedIndex(idx); vm.setOverlay(Overlay.ItemMenu(item)) }
                    )
                }
                val emptySlots = (4 - items.size).coerceAtLeast(0)
                items(emptySlots, key = { "empty_$it" }, contentType = { "sw2_empty" }) {
                    Box(
                        Modifier
                            .padding(5.dp)
                            .size(tileSize)
                            .clip(RoundedCornerShape(18.dp))
                            .background(pal.emptyCardBg)
                            .border(1.dp, pal.emptyCardBorder, RoundedCornerShape(18.dp))
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Switch2GameTile(
    item: AppItem,
    isFocused: Boolean,
    isReordering: Boolean,
    tileSize: Dp,
    pal: Sw2Palette,
    mediaVersion: Int,
    ctx: Context,
    density: Density,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val scaleState = animateFloatAsState(if (isFocused) 1.025f else 1f, Motion.FocusSpec, label = "sw2_s")
    val coverFile = remember(item.coverPath, mediaVersion) {
        item.coverPath?.let(::File)?.takeIf { it.exists() } ?: MediaStore.getCoverFile(ctx, item.id)
    }
    val hasCover = coverFile != null
    val iconBmp by produceState<Bitmap?>(null, item.packageName, hasCover) {
        value = if (!hasCover) MediaStore.loadAppIcon(ctx, item.packageName) else null
    }
    val px = with(density) { tileSize.roundToPx().coerceAtLeast(220) }

    Box(
        Modifier
            .size(tileSize + 10.dp)
            .graphicsLayer { val s = scaleState.value; scaleX = s; scaleY = s }
            .drawWithContent {
                drawContent()
                if (isFocused) {
                    val strokePx = 3.5.dp.toPx()
                    val half = strokePx / 2f
                    val cr = CornerRadius(22.dp.toPx() - half)
                    if (isReordering) {
                        drawRoundRect(StatusAmber, Offset(half, half), Size(size.width - strokePx, size.height - strokePx), cr, style = Stroke(strokePx))
                    } else {
                        drawRoundRect(Sw2FocusBrush, Offset(half, half), Size(size.width - strokePx, size.height - strokePx), cr, style = Stroke(strokePx))
                    }
                }
            }
            .padding(5.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(pal.emptyCardBg)
            .border(1.dp, if (isFocused) Color.Transparent else pal.emptyCardBorder, RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        if (coverFile != null) {
            AsyncImage(
                model = ImageRequest.Builder(ctx)
                    .data(coverFile).setParameter("lm", coverFile.lastModified()).setParameter("v", mediaVersion)
                    .size(px, px).crossfade(false).build(),
                contentDescription = item.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                Arrangement.Center,
                Alignment.CenterHorizontally
            ) {
                if (iconBmp != null) {
                    Image(iconBmp!!.asImageBitmap(), item.label, Modifier.size((tileSize * 0.36f).coerceIn(48.dp, 76.dp)).clip(RoundedCornerShape(16.dp)))
                } else {
                    VectorIcon(NuvIcon.GAMEPAD, Modifier.size(40.dp), pal.textSecondary)
                }
                Spacer(Modifier.height(10.dp))
                Text(item.label, style = MaterialTheme.typography.titleSmall, color = pal.textPrimary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Switch2SquareGrid(ui: LauncherUiState, pal: Sw2Palette, ctx: Context, density: Density, vm: LauncherViewModel) {
    val items = ui.visibleItems
    val safeIdx = ui.selectedIndex.coerceIn(0, items.lastIndex)
    val carFocused = ui.focusArea == FocusArea.CAROUSEL
    val gridState = rememberLazyGridState()
    LaunchedEffect(ui.selectedTab, safeIdx) {
        if (ui.isFastRepeating) gridState.scrollToItem(safeIdx) else gridState.animateScrollToItem(safeIdx)
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(144.dp),
        contentPadding = PaddingValues(horizontal = 36.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        gridItemsIndexed(items, key = { _, it -> it.id }, contentType = { _, _ -> "sw2_g" }) { idx, item ->
            Switch2GameTile(
                item = item, isFocused = carFocused && idx == safeIdx, isReordering = ui.isReorderMode,
                tileSize = 136.dp, pal = pal, mediaVersion = ui.mediaVersion, ctx = ctx, density = density,
                onClick = { if (idx == safeIdx && carFocused) vm.requestLaunch(item) else vm.setSelectedIndex(idx) },
                onLongClick = { vm.setSelectedIndex(idx); vm.setOverlay(Overlay.ItemMenu(item)) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Switch2AppsGrid(
    apps: List<AppItem>,
    selectedIndex: Int,
    storePackages: Set<String>,
    isFocused: Boolean,
    isFastRepeating: Boolean,
    pal: Sw2Palette,
    context: Context,
    onColumnsChanged: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onLaunch: (AppItem) -> Unit,
    onOptions: (AppItem) -> Unit
) {
    val safeIdx = selectedIndex.coerceIn(0, (apps.size - 1).coerceAtLeast(0))
    val gridState = rememberLazyGridState()
    LaunchedEffect(safeIdx, apps.size) {
        if (safeIdx in apps.indices) {
            if (isFastRepeating) gridState.scrollToItem(safeIdx) else gridState.animateScrollToItem(safeIdx)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 32.dp)) {
        val cols = (maxWidth / 120.dp).toInt().coerceIn(4, 7)
        SideEffect { onColumnsChanged(cols) }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(cols),
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            gridItemsIndexed(apps, key = { _, a -> a.id }, contentType = { _, _ -> "sw2_app" }) { idx, app ->
                val focused = isFocused && idx == safeIdx
                val bmp by produceState<Bitmap?>(null, app.packageName) { value = MediaStore.loadAppIcon(context, app.packageName) }
                val tag = when {
                    app.category == AppCategory.JOGOS -> "Jogos"
                    app.category == AppCategory.EMULADORES -> "Emu"
                    app.packageName.lowercase() in storePackages -> "Loja"
                    else -> null
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(pal.emptyCardBg)
                        .then(
                            if (focused) Modifier.border(3.dp, Sw2FocusBrush, RoundedCornerShape(16.dp))
                            else Modifier.border(1.dp, pal.emptyCardBorder, RoundedCornerShape(16.dp))
                        )
                        .combinedClickable(onClick = { onSelect(idx); onLaunch(app) }, onLongClick = { onSelect(idx); onOptions(app) })
                        .padding(8.dp)
                ) {
                    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                        if (bmp != null) Image(bmp!!.asImageBitmap(), app.label, Modifier.size(44.dp).clip(RoundedCornerShape(11.dp)))
                        else VectorIcon(NuvIcon.GAMEPAD, Modifier.size(30.dp), pal.textSecondary)
                        Spacer(Modifier.height(6.dp))
                        Text(app.label, style = MaterialTheme.typography.labelMedium, color = if (focused) pal.focusLabel else pal.textPrimary, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                    }
                    if (tag != null) {
                        Box(Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(4.dp)).background(pal.chipBg).padding(horizontal = 4.dp, vertical = 1.dp)) {
                            Text(tag, style = MaterialTheme.typography.labelSmall, color = pal.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Switch2EmptyRow(tab: Int, favOnly: Boolean, tileSize: Dp, pal: Sw2Palette, onAction: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(4) {
                Box(
                    Modifier.size(tileSize * 0.72f).clip(RoundedCornerShape(18.dp))
                        .background(pal.emptyCardBg).border(1.dp, pal.emptyCardBorder, RoundedCornerShape(18.dp))
                )
            }
        }
        val cta = when {
            favOnly -> "Ver todos os jogos"
            tab == 1 -> "Adicionar Pastas de ROMs"
            tab == 2 -> "Gerenciar Emuladores"
            else -> "Adicionar Jogos"
        }
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(pal.focusLabel).clickable(role = Role.Button, onClick = onAction)
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) { Text(cta, style = MaterialTheme.typography.labelLarge, color = Color.White) }
    }
}

@Composable
private fun Switch2PillDock(
    items: List<Sw2DockSpec>,
    activeTab: Int,
    dockFocused: Boolean,
    focusedIdx: Int,
    pal: Sw2Palette,
    compactH: Boolean,
    onClick: (Int) -> Unit
) {
    val slotSize = if (compactH) 38.dp else 44.dp
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(pal.dockBg)
                .border(1.dp, pal.dockBorder, RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = if (compactH) 5.dp else 7.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compactH) 6.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { idx, spec ->
                val focused = dockFocused && idx == focusedIdx
                val scale = animateFloatAsState(if (focused) 1.09f else 1f, Motion.FocusSpec, label = "sw2_d$idx")
                val isActiveTab = spec.tabMatch == activeTab
                Box(
                    Modifier
                        .size(slotSize)
                        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                        .clip(CircleShape)
                        .then(if (focused) Modifier.border(2.5.dp, Sw2FocusBrush, CircleShape) else Modifier)
                        .clickable(role = Role.Button) { onClick(idx) },
                    Alignment.Center
                ) {
                    if (idx == 0) {
                        Box(Modifier.size(slotSize - 8.dp).clip(CircleShape).background(spec.tint), Alignment.Center) {
                            Switch2DockGlyph(idx, Color.White, Modifier.size(if (compactH) 18.dp else 21.dp))
                        }
                    } else {
                        Switch2DockGlyph(idx, spec.tint, Modifier.size(if (compactH) 20.dp else 23.dp))
                    }
                    if (isActiveTab && !focused) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(4.dp).size(6.dp)
                                .clip(CircleShape).background(pal.focusLabel)
                        )
                    }
                }
            }
        }
        // Signature Switch 2 Cyan Label Directly Below Pill Dock When Dock Focused
        Box(Modifier.height(18.dp), Alignment.Center) {
            if (dockFocused) {
                Text(
                    text = items.getOrNull(focusedIdx)?.label.orEmpty(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = pal.focusLabel,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun Switch2BottomBar(
    ui: LauncherUiState,
    hasFocusedItem: Boolean,
    glyphStyle: GlyphStyle,
    pal: Sw2Palette,
    onHandheldClick: () -> Unit,
    onDetails: () -> Unit,
    onOptions: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(1.dp).background(pal.hairline))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 10.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically
        ) {
            Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = onHandheldClick).padding(4.dp)) {
                Switch2HandheldIcon(pal.textPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ui.isReorderMode) {
                    Sw2Hint("◄►", "Mover", pal) {}
                    Sw2Hint(GlyphMapper.label(GamepadAction.CONFIRM, glyphStyle), "Concluir", pal, onConfirm)
                } else if (ui.focusArea == FocusArea.CAROUSEL && hasFocusedItem) {
                    Sw2Hint(GlyphMapper.label(GamepadAction.ADD, glyphStyle), if (ui.selectedTab == 3) "Desinstalar" else "Detalhes", pal, onDetails)
                    Sw2Hint("+", "Opções", pal, onOptions)
                    Sw2Hint(GlyphMapper.label(GamepadAction.CONFIRM, glyphStyle), "Iniciar", pal, onConfirm)
                } else {
                    Sw2Hint(GlyphMapper.label(GamepadAction.CONFIRM, glyphStyle), "OK", pal, onConfirm)
                }
            }
        }
    }
}

@Composable
private fun Sw2Hint(glyph: String, label: String, pal: Sw2Palette, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(pal.glyphCircleBg), Alignment.Center) {
            Text(glyph.take(2), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = pal.glyphCircleFg, maxLines = 1)
        }
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = pal.textPrimary)
    }
}

// --- Crisp Switch 2 Vector Icons (Zero external icon packs!) ---
@Composable
private fun Switch2MiniCardIcon(tint: Color) {
    Canvas(Modifier.size(14.dp)) {
        val r = CornerRadius(2.5.dp.toPx())
        drawRoundRect(tint, Offset(size.width * 0.14f, size.height * 0.08f), Size(size.width * 0.72f, size.height * 0.84f), r)
        drawRect(Color(0x55000000), Offset(size.width * 0.28f, size.height * 0.66f), Size(size.width * 0.44f, size.height * 0.12f))
    }
}

@Composable
private fun Switch2WifiIcon(bars: Int, tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val s = 1.7.dp.toPx()
        val stroke = Stroke(s, cap = StrokeCap.Round)
        val cx = size.width * 0.5f; val cy = size.height * 0.78f
        drawCircle(if (bars > 0) tint else tint.copy(alpha = 0.25f), s * 0.85f, Offset(cx, cy))
        for (i in 1..3) {
            val r = size.width * (0.16f * i)
            val col = if (bars >= i) tint else tint.copy(alpha = 0.25f)
            drawArc(col, 225f, 90f, false, Offset(cx - r, cy - r), Size(r * 2, r * 2), style = stroke)
        }
    }
}

@Composable
private fun Switch2BatteryIcon(pct: Int, charging: Boolean, tint: Color) {
    Canvas(Modifier.size(width = 28.dp, height = 14.dp)) {
        val s = 1.5.dp.toPx()
        val bodyW = size.width - 4.dp.toPx()
        drawRoundRect(tint, Offset(0f, 1.dp.toPx()), Size(bodyW, size.height - 2.dp.toPx()), CornerRadius(3.dp.toPx()), Stroke(s))
        drawRoundRect(tint, Offset(bodyW + 1.dp.toPx(), size.height * 0.30f), Size(2.5.dp.toPx(), size.height * 0.40f), CornerRadius(1.dp.toPx()))
        val fillCol = when {
            charging -> Color(0xFF34D399)
            pct <= 15 -> Color(0xFFEF4444)
            else -> tint
        }
        val innerPad = 2.8.dp.toPx()
        val fillW = ((bodyW - innerPad * 2) * (pct.coerceIn(5, 100) / 100f)).coerceAtLeast(2.dp.toPx())
        drawRoundRect(fillCol, Offset(innerPad, innerPad + 0.5.dp.toPx()), Size(fillW, size.height - innerPad * 2 - 1.dp.toPx()), CornerRadius(1.5.dp.toPx()))
    }
}

@Composable
private fun Switch2HandheldIcon(tint: Color) {
    Canvas(Modifier.size(width = 36.dp, height = 17.dp)) {
        val s = 1.5.dp.toPx()
        val r = CornerRadius(4.dp.toPx())
        drawRoundRect(tint, Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), r, Stroke(s))
        drawLine(tint, Offset(size.width * 0.24f, 1.dp.toPx()), Offset(size.width * 0.24f, size.height - 1.dp.toPx()), s)
        drawLine(tint, Offset(size.width * 0.76f, 1.dp.toPx()), Offset(size.width * 0.76f, size.height - 1.dp.toPx()), s)
        drawCircle(tint, 1.4.dp.toPx(), Offset(size.width * 0.13f, size.height * 0.42f))
        drawCircle(tint, 1.4.dp.toPx(), Offset(size.width * 0.87f, size.height * 0.58f))
    }
}

@Composable
private fun Switch2DockGlyph(idx: Int, tint: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val s = 1.8.dp.toPx()
        val st = Stroke(s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val cr = CornerRadius(3.dp.toPx())
        when (idx) {
            0 -> { // Dual Joy-Con / NuvOS Home emblem inside red circle
                drawRoundRect(tint, Offset(w * .14f, h * .14f), Size(w * .30f, h * .72f), CornerRadius(5.dp.toPx()), st)
                drawRoundRect(tint, Offset(w * .56f, h * .14f), Size(w * .30f, h * .72f), CornerRadius(5.dp.toPx()))
                drawCircle(tint, w * .07f, Offset(w * .29f, h * .38f))
                drawCircle(Color(0xFFE60012), w * .07f, Offset(w * .71f, h * .60f))
            }
            1 -> { // Amber rounded square All-Games ("C" / collection frame)
                drawRoundRect(tint, Offset(w * .14f, h * .14f), Size(w * .72f, h * .72f), cr, st)
                drawRoundRect(tint, Offset(w * .30f, h * .30f), Size(w * .16f, h * .16f), CornerRadius(1.dp.toPx()))
                drawRoundRect(tint, Offset(w * .54f, h * .30f), Size(w * .16f, h * .16f), CornerRadius(1.dp.toPx()))
                drawRoundRect(tint, Offset(w * .30f, h * .54f), Size(w * .16f, h * .16f), CornerRadius(1.dp.toPx()))
                drawRoundRect(tint, Offset(w * .54f, h * .54f), Size(w * .16f, h * .16f), CornerRadius(1.dp.toPx()))
            }
            2 -> { // Green News/Emulators stacked card
                drawRoundRect(tint, Offset(w * .14f, h * .16f), Size(w * .72f, h * .68f), cr, st)
                drawLine(tint, Offset(w * .30f, h * .36f), Offset(w * .70f, h * .36f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * .30f, h * .52f), Offset(w * .70f, h * .52f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * .30f, h * .68f), Offset(w * .54f, h * .68f), s, StrokeCap.Round)
            }
            3 -> { // Coral Shopping Bag (Stores)
                drawRoundRect(tint, Offset(w * .16f, h * .34f), Size(w * .68f, h * .52f), cr, st)
                val handle = Path().apply {
                    moveTo(w * .34f, h * .34f)
                    cubicTo(w * .34f, h * .12f, w * .66f, h * .12f, w * .66f, h * .34f)
                }
                drawPath(handle, tint, style = st)
            }
            4 -> { // Blue Album/Apps Frame
                drawRoundRect(tint, Offset(w * .12f, h * .20f), Size(w * .76f, h * .60f), cr, st)
                val p = Path().apply {
                    moveTo(w * .18f, h * .70f); lineTo(w * .40f, h * .46f)
                    lineTo(w * .56f, h * .62f); lineTo(w * .68f, h * .50f); lineTo(w * .82f, h * .70f)
                }
                drawPath(p, tint, style = st)
            }
            5 -> { // Cyan Virtual Card / File Manager
                val fp = Path().apply {
                    moveTo(w * .12f, h * .24f); lineTo(w * .40f, h * .24f); lineTo(w * .50f, h * .36f)
                    lineTo(w * .88f, h * .36f); lineTo(w * .88f, h * .78f); lineTo(w * .12f, h * .78f); close()
                }
                drawPath(fp, tint, style = st)
            }
            6 -> { // Joy-Con / Add Game (+)
                drawRoundRect(tint, Offset(w * .18f, h * .18f), Size(w * .64f, h * .64f), CornerRadius(6.dp.toPx()), st)
                drawLine(tint, Offset(w * .34f, h * .50f), Offset(w * .66f, h * .50f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * .50f, h * .34f), Offset(w * .50f, h * .66f), s, StrokeCap.Round)
            }
            7 -> { // Search
                drawCircle(tint, w * .27f, Offset(w * .44f, h * .44f), style = st)
                drawLine(tint, Offset(w * .64f, h * .64f), Offset(w * .85f, h * .85f), s * 1.1f, StrokeCap.Round)
            }
            8 -> { // Gear (Settings)
                val cx = w / 2f; val cy = h / 2f; val rO = w * .43f; val rI = w * .31f
                val gp = Path()
                for (i in 0 until 8) {
                    val b = i * 2.0 * Math.PI / 8.0; val step = 2.0 * Math.PI / 8.0
                    listOf(b to rI, (b + step * .28) to rO, (b + step * .54) to rO, (b + step * .82) to rI).forEachIndexed { k, (a, rad) ->
                        val px = cx + cos(a).toFloat() * rad; val py = cy + sin(a).toFloat() * rad
                        if (i == 0 && k == 0) gp.moveTo(px, py) else gp.lineTo(px, py)
                    }
                }
                gp.close()
                drawPath(gp, tint, style = st)
                drawCircle(tint, w * .14f, Offset(cx, cy), style = st)
            }
            else -> { // Power / Quick Access
                val r = w * .33f
                drawArc(tint, -60f, 300f, false, Offset(w * .5f - r, h * .54f - r), Size(r * 2, r * 2), style = st)
                drawLine(tint, Offset(w * .5f, h * .14f), Offset(w * .5f, h * .48f), s, StrokeCap.Round)
            }
        }
    }
}
