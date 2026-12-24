package com.decklauncher.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.decklauncher.R
import com.decklauncher.data.*
import com.decklauncher.model.*
import com.decklauncher.ui.components.*
import com.decklauncher.ui.theme.*
import java.io.File

@Composable
fun DeckHomeScreen(ui: LauncherUiState, vm: LauncherViewModel, onSelectHz: (Int) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val accent = LocalAccentColor.current
    val idleEnabled = ui.overlay == Overlay.None && ui.activeIntroFile == null && !ui.isLaunchingFade
    val focusedItem = ui.visibleItems.getOrNull(ui.selectedIndex)

    val heroFile by produceState<File?>(null, focusedItem?.id, ui.mediaVersion) { value = focusedItem?.let { MediaStore.getHeroFile(context, it.id) } }
    val logoFile by produceState<File?>(null, focusedItem?.id, ui.mediaVersion) { value = focusedItem?.let { MediaStore.getLogoFile(context, it.id) } }
    val auraColor by produceState(accent, focusedItem?.id, focusedItem?.packageName, ui.mediaVersion, accent) {
        value = focusedItem?.let { MediaStore.extractAuraColor(context, it.id, accent, it.packageName) } ?: accent
    }
    val ghostIcon by produceState<Bitmap?>(null, focusedItem?.packageName, heroFile, ui.backgroundMode, ui.performanceMode) {
        value = if (focusedItem != null && heroFile == null && ui.backgroundMode == BackgroundMode.IMMERSIVE && ui.performanceMode != PerformanceMode.ECO) {
            MediaStore.loadAppIcon(context, focusedItem.packageName)
        } else null
    }

    LaunchedEffect(focusedItem?.id, ui.themeMusicEnabled, idleEnabled) {
        if (focusedItem != null && idleEnabled && ui.themeMusicEnabled) ThemeMusicManager.playTheme(context, focusedItem.id)
        else ThemeMusicManager.stopTheme()
    }

    Box(modifier.fillMaxSize().background(if (ui.backgroundMode == BackgroundMode.OLED) Color.Black else ColorBgDeep)) {
        HomeBackdrop(ui.backgroundMode, heroFile, ghostIcon, ui.hasCustomWallpaper, auraColor, ui.performanceMode, ui.mediaVersion, context)

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compactH = maxHeight < 480.dp
            val cardHeight: Dp = when {
                maxHeight < 360.dp -> 124.dp; maxHeight < 440.dp -> 154.dp; maxHeight < 580.dp -> 186.dp; else -> 236.dp
            }
            val logoHeight: Dp = (maxHeight * 0.13f).coerceIn(36.dp, 102.dp)

            Column(Modifier.fillMaxSize().padding(top = if (compactH) 2.dp else 6.dp)) {
                TopBar(
                    selectedTab = ui.selectedTab, onTabSelected = vm::selectTab,
                    isTopBarFocused = ui.focusArea == FocusArea.TOP_BAR, focusedTopBarIndex = ui.topBarIndex,
                    profileName = ui.profileName, avatarId = ui.avatarId, mediaVersion = ui.mediaVersion,
                    batteryPct = ui.batteryPct, isCharging = ui.isCharging, wifiBars = ui.wifiBars, currentTime = ui.currentTime,
                    onProfileClick = { vm.setOverlay(Overlay.AvatarPicker) }, onFilesClick = vm::openOrPickFileManager,
                    onStoresClick = { vm.setOverlay(Overlay.Stores) }, onSearchClick = { vm.setOverlay(Overlay.Search) },
                    onAddGameClick = { vm.setOverlay(Overlay.AddGame) }, onStartMenuClick = { vm.setOverlay(Overlay.StartMenu(0)) }
                )

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        ui.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = accent) }
                        ui.selectedTab == 3 -> AllAppsGridSection(
                            apps = ui.visibleItems,
                            selectedIndex = ui.selectedIndex,
                            storePackages = ui.storePackages,
                            isGridFocused = ui.focusArea == FocusArea.CAROUSEL,
                            isFastRepeating = ui.isFastRepeating,
                            onColumnsChanged = { vm.appsGridCols = it },
                            onSelect = vm::setSelectedIndex,
                            onLaunch = vm::requestLaunch,
                            onOptions = { vm.setOverlay(Overlay.ItemMenu(it)) }
                        )
                        ui.visibleItems.isEmpty() -> EmptyLibraryState(ui.selectedTab, ui.favoritesOnly) {
                            when {
                                ui.favoritesOnly -> vm.toggleFavoritesFilter()
                                ui.selectedTab == 1 -> vm.setOverlay(Overlay.RomFolders)
                                ui.selectedTab == 2 -> vm.setOverlay(Overlay.CustomEmulators)
                                else -> vm.setOverlay(Overlay.AddGame)
                            }
                        }
                        else -> GamesLibraryContent(ui, logoFile, logoHeight, cardHeight, compactH, context, density, accent, vm)
                    }
                }

                BottomBar(
                    selectedTab = ui.selectedTab, isReorderMode = ui.isReorderMode,
                    hasFocusedItem = focusedItem != null,
                    onConfirm = { focusedItem?.let { vm.requestLaunch(it) } },
                    onDetails = { focusedItem?.let { vm.setOverlay(Overlay.GameHub(it)) } },
                    onOptions = { focusedItem?.let { vm.setOverlay(Overlay.ItemMenu(it)) } },
                    onAdd = {
                        when (ui.selectedTab) {
                            0 -> vm.setOverlay(Overlay.AddGame)
                            1 -> focusedItem?.let { vm.togglePinToHome(it) }
                            2 -> focusedItem?.let { vm.setOverlay(Overlay.ConfigureEmulator(it.packageName, it.label)) }
                            3 -> focusedItem?.let { app ->
                                vm.setOverlay(Overlay.Confirm("Desinstalar?", "Deseja desinstalar \"${app.label}\"?", "Desinstalar", true) {
                                    vm.closeOverlay(); vm.requestUninstall(app.packageName)
                                })
                            }
                        }
                    },
                    onQuickMenu = { vm.setOverlay(Overlay.QuickAccess) }, onExitReorder = { vm.setReorderMode(false) }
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
private fun HomeBackdrop(mode: BackgroundMode, heroFile: File?, ghostIcon: Bitmap?, hasWallpaper: Boolean, aura: Color, perf: PerformanceMode, ver: Int, ctx: Context) {
    when (mode) {
        BackgroundMode.OLED -> Unit
        BackgroundMode.SOLID -> IsolatedAuraWash(aura, perf)
        BackgroundMode.WALLPAPER -> {
            if (hasWallpaper) AsyncImage(ImageRequest.Builder(ctx).data(MediaStore.getWallpaperFile(ctx)).setParameter("v", ver).size(1280, 720).build(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            DirectionalCinemaScrim()
        }
        BackgroundMode.IMMERSIVE -> {
            Crossfade(targetState = heroFile, animationSpec = tween(Motion.Slow, easing = Motion.EaseOut), label = "hero_fade") { file ->
                if (file != null) {
                    AsyncImage(ImageRequest.Builder(ctx).data(file).setParameter("lm", file.lastModified()).setParameter("v", ver).size(1280, 720).build(), null, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize()) {
                        IsolatedAuraWash(aura, perf)
                        if (ghostIcon != null) {
                            Image(
                                ghostIcon.asImageBitmap(), null,
                                Modifier.align(Alignment.TopEnd).padding(top = 54.dp, end = 48.dp).size(196.dp)
                                    .clip(RoundedCornerShape(36.dp)).graphicsLayer { alpha = 0.09f; rotationZ = -6f }
                            )
                        }
                    }
                }
            }
            DirectionalCinemaScrim()
        }
    }
}

@Composable
private fun IsolatedAuraWash(target: Color, perf: PerformanceMode) {
    if (perf == PerformanceMode.ECO) return
    val animColor = animateColorAsState(target, tween(Motion.Slow, easing = Motion.EaseOut), label = "aura")
    Box(Modifier.fillMaxSize().drawBehind {
        val c = animColor.value
        drawRect(Brush.radialGradient(listOf(c.copy(alpha = 0.24f), c.copy(alpha = 0.08f), ColorBgDeep), Offset(size.width * 0.78f, size.height * 0.22f), size.maxDimension * 0.72f))
    })
}

@Composable
private fun DirectionalCinemaScrim() {
    Box(Modifier.fillMaxSize().drawWithCache {
        val vertical = Brush.verticalGradient(0f to TopScrimStart, 0.18f to TopScrimMid, 0.46f to HeroScrimMid, 0.74f to BottomScrimMid, 1f to BottomScrimEnd)
        val horizontal = Brush.horizontalGradient(0f to LeftScrimStrong, 0.46f to LeftScrimSoft, 0.85f to Color.Transparent)
        onDrawBehind { drawRect(vertical); drawRect(horizontal) }
    })
}

@Composable
private fun InlineFilterBar(ui: LauncherUiState, accent: Color, vm: LauncherViewModel, modifier: Modifier = Modifier) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        item("fav", "chip") { QuietChip(if (ui.favoritesOnly) "★ Favoritos" else "Favoritos", ui.favoritesOnly, accent, vm::toggleFavoritesFilter) }
        itemsIndexed(ui.collections, key = { _, c -> "col_$c" }, contentType = { _, _ -> "chip" }) { _, col ->
            val active = ui.activeCollection == col
            QuietChip(col, active, accent) { vm.selectCollectionFilter(if (active) null else col) }
        }
        item("sort", "chip") { QuietChip("${ui.sortMode.label} · ${ui.layoutMode.label}", false, accent) { vm.setOverlay(Overlay.StartMenu(0)) } }
    }
}

@Composable
private fun QuietChip(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(7.dp)).background(if (active) accent else SurfaceMid.copy(alpha = 0.72f))
            .border(1.dp, if (active) FocusRing else BorderSubtle, RoundedCornerShape(7.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 9.dp, vertical = 4.dp)
    ) { Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) TextWhite else TextPrimary, maxLines = 1) }
}

@Composable
private fun GamesLibraryContent(
    ui: LauncherUiState, logoFile: File?, logoHeight: Dp, cardHeight: Dp, compactH: Boolean,
    context: Context, density: Density, accent: Color, vm: LauncherViewModel
) {
    val items = ui.visibleItems
    val safeIdx = ui.selectedIndex.coerceIn(0, items.lastIndex)
    val focused = items[safeIdx]
    val carFocused = ui.focusArea == FocusArea.CAROUSEL
    val showFilters = ui.selectedTab == 0 || ui.selectedTab == 1

    if (ui.layoutMode == LayoutMode.GRID) {
        val gridState = rememberLazyGridState()
        LaunchedEffect(ui.selectedTab) { gridState.scrollToItem(safeIdx) }
        LaunchedEffect(ui.selectedTab, safeIdx) { if (ui.isFastRepeating) gridState.scrollToItem(safeIdx) else gridState.animateScrollToItem(safeIdx) }
        Column(Modifier.fillMaxSize()) {
            if (showFilters) InlineFilterBar(ui, accent, vm, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp))
            LazyVerticalGrid(
                state = gridState, columns = GridCells.Adaptive(136.dp), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                gridItemsIndexed(items, key = { _, it -> it.id }, contentType = { _, _ -> "gc" }) { idx, item ->
                    GameCard(item, carFocused && idx == safeIdx, ui.isReorderMode, 176.dp, ui.coverAspectMode, ui.performanceMode, ui.mediaVersion, context, density, accent,
                        onClick = { if (idx == safeIdx) vm.requestLaunch(item) else vm.setSelectedIndex(idx) },
                        onLongClick = { vm.setSelectedIndex(idx); vm.setOverlay(Overlay.ItemMenu(item)) }
                    )
                }
            }
        }
        return
    }

    val rowState = rememberLazyListState()
    LaunchedEffect(ui.selectedTab) { rowState.scrollToItem(safeIdx) }
    LaunchedEffect(ui.selectedTab, safeIdx) { if (ui.isFastRepeating) rowState.scrollToItem(safeIdx) else rowState.animateScrollToItem(safeIdx) }
    val platform = remember(focused.systemId) { PlatformRegistry.get(focused.systemId) }
    val platformColor = platform?.let { Color(it.colorHex) } ?: accent
    val platformName = platform?.name ?: when {
        focused.itemType == ItemType.CLOUD -> "Cloud Streaming"; focused.itemType == ItemType.SHORTCUT -> "Atalho"
        focused.category == AppCategory.EMULADORES -> "Emulador"; else -> "Android"
    }

    Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
        // Left-Anchored Editorial Hero Stage
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = if (compactH) 4.dp else 10.dp)) {
            if (showFilters) InlineFilterBar(ui, accent, vm, Modifier.align(Alignment.TopEnd).widthIn(max = 380.dp))

            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.72f), verticalArrangement = Arrangement.spacedBy(if (compactH) 4.dp else 6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(platformColor))
                    val eyebrow = buildList {
                        add(platformName); focused.year?.let { add(it.toString()) }
                        focused.genre?.takeIf { it.isNotBlank() }?.let { add(it) }
                        if (focused.discPaths.size > 1) add("${focused.discPaths.size} discos")
                    }.joinToString("  ·  ")
                    Text(eyebrow, style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                GameLogo3D(focused.label, logoFile, logoHeight, ui.mediaVersion)

                val telemetry = buildList {
                    if (focused.playSeconds >= 60) add("Jogado ${LibraryRepository.formatPlayTime(focused.playSeconds)}")
                    if (focused.lastPlayedAt > 0) add(LibraryRepository.formatLastPlayed(focused.lastPlayedAt))
                }.joinToString("  ·  ")
                val subline = when {
                    telemetry.isNotBlank() -> telemetry
                    !focused.synopsis.isNullOrBlank() -> focused.synopsis
                    ui.selectedTab == 2 -> "Pressione Y para configurar rotas e cores"
                    else -> "Pronto para iniciar"
                }
                Text(subline, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Box(
                Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(6.dp))
                    .background(ColorBgDeep.copy(alpha = 0.62f)).padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text("%02d / %02d".format(safeIdx + 1, items.size), style = MaterialTheme.typography.labelMedium, color = TextPrimary)
            }
        }

        // Focused Console Card Dock (generous top/bottom padding prevents focus lift/scale clipping!)
        LazyRow(
            state = rowState, contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(items, key = { _, it -> it.id }, contentType = { _, _ -> "c" }) { idx, item ->
                GameCard(item, carFocused && idx == safeIdx, ui.isReorderMode, cardHeight, ui.coverAspectMode, ui.performanceMode, ui.mediaVersion, context, density, accent,
                    onClick = { if (idx == safeIdx) vm.requestLaunch(item) else vm.setSelectedIndex(idx) },
                    onLongClick = { vm.setSelectedIndex(idx); vm.setOverlay(Overlay.ItemMenu(item)) }
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(selectedTab: Int, favoritesOnly: Boolean, onPrimaryAction: () -> Unit) {
    val accent = LocalAccentColor.current
    val (title, desc, cta) = when {
        favoritesOnly -> Triple("Nenhum favorito", "Marque jogos com estrela para aparecerem aqui", "Ver todos os jogos")
        selectedTab == 1 -> Triple("Nenhum jogo encontrado", "Adicione pastas de ROMs ou aplicativos nas configurações", "Adicionar Pastas de ROMs")
        selectedTab == 2 -> Triple(stringResource(R.string.empty_emulators_title), stringResource(R.string.empty_emulators_desc), "Gerenciar Emuladores")
        else -> Triple(stringResource(R.string.empty_games_title), stringResource(R.string.empty_games_desc), "Adicionar Jogos")
    }
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(16.dp)).background(SurfaceLow.copy(alpha = 0.92f))
                .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                .drawBehind { drawLine(TopBevel, Offset(16.dp.toPx(), 1f), Offset(size.width - 16.dp.toPx(), 1f), 1.dp.toPx()) }
                .padding(24.dp)
        ) {
            VectorIcon(NuvIcon.GAMEPAD, Modifier.size(32.dp), accent)
            Text(title, style = MaterialTheme.typography.titleLarge, color = TextWhite)
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(accent).clickable(role = Role.Button, onClick = onPrimaryAction).padding(horizontal = 18.dp, vertical = 10.dp)) {
                Text(cta, style = MaterialTheme.typography.labelLarge, color = TextWhite)
            }
        }
    }
}
