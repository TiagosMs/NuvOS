package com.decklauncher.ui.dialogs

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.decklauncher.data.*
import com.decklauncher.model.*
import com.decklauncher.ui.components.GameCard
import com.decklauncher.ui.components.NuvIcon
import com.decklauncher.ui.components.VectorIcon
import com.decklauncher.ui.theme.*
import kotlinx.coroutines.launch
import java.io.File

// --- 1. Item Options Menu (Clean, non-redundant, full gamepad support) ---
@Composable
fun ItemMenuDialog(item: AppItem, ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val glyphStyle = LocalGlyphStyle.current
    val isPinned = remember(item.id, ui.mediaVersion) { PrefsStore.pinnedHomeIds(context).contains(item.id) }
    val uninstallAction: () -> Unit = {
        vm.setOverlay(Overlay.Confirm("Desinstalar?", "Deseja desinstalar \"${item.label}\"?", "Desinstalar", true) { vm.closeOverlay(); vm.requestUninstall(item.packageName) })
    }
    val actions = buildList {
        add(Triple(if (ui.selectedTab == 3) "Abrir" else "Iniciar", if (item.category == AppCategory.EMULADORES) "Abrir app do emulador diretamente" else null, false) to {
            onDismiss(); if (item.category == AppCategory.EMULADORES) vm.launchEmulatorDirect(item) else vm.requestLaunch(item)
        })
        if (item.itemType == ItemType.APP) {
            if (item.category != AppCategory.JOGOS) add(Triple("Mover para aba Jogos", "Exibe este app na tela inicial de Jogos", false) to { vm.moveAppToCategory(item, AppCategory.JOGOS); onDismiss() })
            if (item.category != AppCategory.EMULADORES) add(Triple("Mover para aba Emuladores", "Move para a aba Emuladores", false) to { vm.moveAppToCategory(item, AppCategory.EMULADORES); onDismiss() })
            if (item.category != AppCategory.APPS) add(Triple("Deixar somente em Apps", "Remove de Jogos/Emuladores mantendo em Apps", false) to { vm.moveAppToCategory(item, AppCategory.APPS); onDismiss() })
            val isStore = item.packageName.lowercase() in ui.storePackages
            add(Triple(if (isStore) "Remover de Minhas Lojas" else "Adicionar em Minhas Lojas", "Atalho no ícone de sacola na barra superior", false) to { vm.toggleStorePackage(item.packageName); onDismiss() })
            if (ui.selectedTab == 3) add(Triple("Desinstalar Aplicativo", null, true) to uninstallAction)
        }
        add(Triple(if (item.isFavorite) "Remover dos Favoritos" else "Adicionar aos Favoritos", null, false) to { vm.toggleFavorite(item); onDismiss() })
        add(Triple("Metadados e Artes", "Editar título, sinopse, capa, banner, logo e música", false) to { vm.setOverlay(Overlay.GameMetadataEditor(item)) })
        if (item.category == AppCategory.EMULADORES) add(Triple("Configurar Sistemas e Lançamento", "Resolve emuladores não reconhecidos", false) to { vm.setOverlay(Overlay.ConfigureEmulator(item.packageName, item.label)) })
        if (item.itemType == ItemType.ROM) {
            add(Triple("Emulador e Core (RetroArch)", item.retroArchCore ?: item.emulatorOverride ?: "Automático", false) to { vm.setOverlay(Overlay.EmulatorOverride(item)) })
            add(Triple(if (isPinned) "Remover da aba Jogos" else "Adicionar à aba Jogos", null, false) to { vm.togglePinToHome(item); onDismiss() })
        }
        add(Triple("Vídeo de Intro", PrefsStore.customIntroFor(context, item.id) ?: "Automático", false) to { vm.setOverlay(Overlay.IntroPicker(item)) })
        if (ui.selectedTab != 3) add(Triple("Reordenar Posição", "Move este card na ordem manual", false) to { onDismiss(); vm.setReorderMode(true) })
        add(Triple(if (item.isHidden) "Mostrar Novamente" else "Ocultar da Lista", null, false) to { vm.toggleHidden(item); onDismiss() })
        if (item.itemType == ItemType.APP) {
            add(Triple("Informações do App (Android)", item.packageName, false) to { onDismiss(); vm.openAndroidAppInfo(item.packageName) })
            if (ui.selectedTab != 3) add(Triple("Desinstalar Aplicativo", null, true) to uninstallAction)
        } else if (item.itemType == ItemType.CLOUD || item.itemType == ItemType.SHORTCUT) {
            add(Triple("Remover Atalho / Cloud", null, true) to {
                vm.setOverlay(Overlay.Confirm("Remover?", "Remover \"${item.label}\" do NuvOS?", "Remover", true) { vm.closeOverlay(); vm.removeCloudOrShortcut(item) })
            })
        }
    }

    var idx by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    LaunchedEffect(idx) { listState.animateScrollToItem(idx) }

    NuvDialog(item.label, PlatformRegistry.get(item.systemId)?.name ?: item.packageName, 440.dp, onDismiss = onDismiss, onKeyEvent = { code ->
        when {
            code == KeyEvent.KEYCODE_DPAD_UP -> { if (idx > 0) { idx--; SoundEffectManager.playNavMove() }; true }
            code == KeyEvent.KEYCODE_DPAD_DOWN -> { if (idx < actions.lastIndex) { idx++; SoundEffectManager.playNavMove() }; true }
            GlyphMapper.isConfirmKey(code, glyphStyle) -> { SoundEffectManager.playConfirm(); actions[idx].second(); true }
            else -> false
        }
    }) {
        ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            LazyColumn(state = listState, contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                itemsIndexed(actions, key = { i, a -> "${i}_${a.first.first}" }, contentType = { _, _ -> "act" }) { i, (meta, act) ->
                    ModalOptionRow(meta.first, meta.second, focused = i == idx, destructive = meta.third) { idx = i; SoundEffectManager.playConfirm(); act() }
                }
            }
        }
    }
}

// --- 2. Platform & Emulator Games Browser ---
@Composable
fun PlatformGamesDialog(title: String, systemId: String?, emulatorPackage: String?, ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val accent = LocalAccentColor.current
    val glyphStyle = LocalGlyphStyle.current
    var query by remember { mutableStateOf("") }
    val games = remember(ui.romItems, systemId, emulatorPackage, query) {
        ui.romItems.filter { rom ->
            if (rom.isHidden && !ui.showHidden) return@filter false
            val matchScope = when {
                systemId != null -> rom.systemId.equals(systemId, true)
                emulatorPackage != null -> rom.packageName == emulatorPackage || rom.emulatorOverride == emulatorPackage
                else -> true
            }
            matchScope && (query.isBlank() || rom.label.contains(query, ignoreCase = true))
        }.sortedBy { it.label.lowercase() }
    }
    var selected by remember { mutableIntStateOf(0) }
    val gridState = rememberLazyGridState()
    LaunchedEffect(selected) { if (selected in games.indices) gridState.animateScrollToItem(selected) }

    NuvDialog(title, "${games.size} jogos • A jogar • X opções • Y fixar em Jogos", 760.dp, onDismiss = onDismiss, headerExtra = {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (emulatorPackage != null) ui.allItems.firstOrNull { it.packageName == emulatorPackage }?.let { emu ->
                ModalChip("Abrir App", false) { onDismiss(); vm.launchEmulatorDirect(emu) }
                ModalChip("Configurar", false) { vm.setOverlay(Overlay.ConfigureEmulator(emu.packageName, emu.label)) }
            }
            if (games.isNotEmpty()) ModalChip("Raspar Artes", false) { vm.setOverlay(Overlay.BatchScrape(games, missingOnly = true)) }
        }
    }, onKeyEvent = { code ->
        when {
            code == KeyEvent.KEYCODE_DPAD_LEFT -> { if (selected > 0) { selected--; SoundEffectManager.playNavMove() }; true }
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> { if (selected < games.lastIndex) { selected++; SoundEffectManager.playNavMove() }; true }
            code == KeyEvent.KEYCODE_DPAD_UP -> { if (selected >= 3) { selected -= 3; SoundEffectManager.playNavMove() }; true }
            code == KeyEvent.KEYCODE_DPAD_DOWN -> { if (selected + 3 <= games.lastIndex) { selected += 3; SoundEffectManager.playNavMove() }; true }
            code == KeyEvent.KEYCODE_BUTTON_X -> { games.getOrNull(selected)?.let { vm.setOverlay(Overlay.ItemMenu(it)) }; true }
            code == KeyEvent.KEYCODE_BUTTON_Y -> { games.getOrNull(selected)?.let { vm.togglePinToHome(it) }; true }
            GlyphMapper.isConfirmKey(code, glyphStyle) -> { games.getOrNull(selected)?.let { onDismiss(); vm.requestLaunch(it) }; true }
            else -> false
        }
    }) {
        NuvTextField(query, { query = it; selected = 0 }, "Filtrar jogos nesta lista...")
        if (games.isEmpty()) Text("Nenhuma ROM encontrada.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        else ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            LazyVerticalGrid(state = gridState, columns = GridCells.Adaptive(128.dp), contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                gridItemsIndexed(games, key = { _, g -> g.id }, contentType = { _, _ -> "plat_rom" }) { i, game ->
                    GameCard(game, i == selected, false, 158.dp, ui.coverAspectMode, ui.performanceMode, ui.mediaVersion, context, density, accent,
                        onClick = { if (i == selected) { onDismiss(); vm.requestLaunch(game) } else selected = i },
                        onLongClick = { selected = i; vm.setOverlay(Overlay.ItemMenu(game)) }
                    )
                }
            }
        }
    }
}

// --- 3. Global Search across ALL Apps, ROMs, Cloud, Platforms, Favorites ---
@Composable
fun GlobalSearchDialog(ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }
    val results = remember(ui.allItems, ui.romItems, query, filter) {
        LibraryRepository.searchLibrary(ui.allItems, ui.romItems, query, filter)
    }

    NuvDialog(title = "Busca Global", subtitle = "${results.size} resultados", maxWidth = 600.dp, onDismiss = onDismiss) {
        NuvTextField(query, { query = it }, "Nome do jogo, console, gênero ou coleção...")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL" to "Tudo", "GAMES" to "Jogos", "ROMS" to "ROMs", "FAV" to "Favoritos", "APPS" to "Apps").forEach { (k, label) ->
                ModalChip(label, filter == k) { filter = k }
            }
        }
        ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            LazyColumn(contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                itemsIndexed(results, key = { _, it -> it.id }, contentType = { _, _ -> "sr" }) { _, item ->
                    val sub = listOfNotNull(PlatformRegistry.get(item.systemId)?.name, item.genre, item.year?.toString()).joinToString(" • ")
                    ModalOptionRow(item.label, sub.ifBlank { item.itemType.name }, trailing = if (item.isFavorite) "★" else null) {
                        onDismiss(); vm.requestLaunch(item)
                    }
                }
            }
        }
    }
}

// --- 4. Unified Visual Media Picker (Cover grids for BOTH game selection AND artwork selection, full D-Pad support!) ---
@Composable
fun MediaPickerDialog(
    item: AppItem,
    slot: MediaSlot,
    defaultProvider: ArtworkProvider,
    onPickLocalGallery: () -> Unit,
    vm: LauncherViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val glyphStyle = LocalGlyphStyle.current
    val accent = LocalAccentColor.current
    val scope = rememberCoroutineScope()
    val providers = if (slot == MediaSlot.MUSIC) listOf(ArtworkProvider.IIDB) else ArtworkProvider.entries
    var provider by remember { mutableStateOf(if (slot == MediaSlot.MUSIC) ArtworkProvider.IIDB else defaultProvider) }
    var query by remember { mutableStateOf(Emulators.cleanRomTitle(item.label)) }
    var games by remember { mutableStateOf<List<SearchGameCandidate>>(emptyList()) }
    var chosenGame by remember { mutableStateOf<SearchGameCandidate?>(null) }
    var media by remember { mutableStateOf<List<MediaCandidate>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var applyingId by remember { mutableStateOf<String?>(null) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var focusIdx by remember { mutableIntStateOf(0) }
    var cols by remember { mutableIntStateOf(4) }
    val gridState = rememberLazyGridState()

    DisposableEffect(Unit) { onDispose { runCatching { previewPlayer?.release() }; previewPlayer = null } }

    fun runSearch() {
        scope.launch {
            loading = true; chosenGame = null; media = emptyList(); focusIdx = 0
            games = Scrapers.searchGames(context, query, provider, item.systemId)
            if (games.size == 1) { chosenGame = games.first(); media = Scrapers.fetchMediaForGame(context, games.first(), slot, item.systemId) }
            loading = false
        }
    }

    fun selectGame(g: SearchGameCandidate) {
        scope.launch { loading = true; chosenGame = g; focusIdx = 0; media = Scrapers.fetchMediaForGame(context, g, slot, item.systemId); loading = false }
    }

    fun applyMedia(m: MediaCandidate) {
        if (applyingId != null) return
        scope.launch {
            applyingId = m.id
            val saved = MediaStore.downloadAndSave(context, item.id, m.url, slot)
            applyingId = null
            if (saved != null) { vm.refreshSingleItem(item.id); vm.showToast("${slot.label} salva"); onDismiss() }
            else vm.showToast("Falha ao baixar mídia")
        }
    }

    LaunchedEffect(provider) { runSearch() }
    LaunchedEffect(focusIdx, chosenGame) {
        val count = if (chosenGame == null) games.size else media.size
        if (focusIdx in 0 until count) gridState.animateScrollToItem(focusIdx)
    }

    NuvDialog(
        title = "${slot.label} — ${item.label}",
        subtitle = if (chosenGame == null) "D-Pad navega capas · A escolhe jogo · LB/RB troca fonte" else "${chosenGame!!.title} · A aplica · X troca jogo",
        maxWidth = 740.dp,
        onDismiss = onDismiss,
        headerExtra = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (chosenGame != null) ModalChip("Trocar jogo", false) { chosenGame = null; focusIdx = 0 }
                if (slot != MediaSlot.MUSIC) ModalChip("Galeria", false, onClick = onPickLocalGallery)
            }
        },
        onKeyEvent = { code ->
            val count = if (chosenGame == null) games.size else media.size
            if (slot != MediaSlot.MUSIC || chosenGame == null) {
                handleGridDpad(code, focusIdx, count, cols)?.let { focusIdx = it; return@NuvDialog true }
            }
            when {
                code == KeyEvent.KEYCODE_BUTTON_L1 -> { provider = providers[(providers.indexOf(provider) - 1).coerceAtLeast(0)]; SoundEffectManager.playTabSwitch(); true }
                code == KeyEvent.KEYCODE_BUTTON_R1 -> { provider = providers[(providers.indexOf(provider) + 1).coerceAtMost(providers.lastIndex)]; SoundEffectManager.playTabSwitch(); true }
                code == KeyEvent.KEYCODE_BUTTON_X && chosenGame != null -> { chosenGame = null; focusIdx = 0; SoundEffectManager.playCancelBack(); true }
                GlyphMapper.isConfirmKey(code, glyphStyle) && !loading -> {
                    SoundEffectManager.playConfirm()
                    if (chosenGame == null) games.getOrNull(focusIdx)?.let(::selectGame) else media.getOrNull(focusIdx)?.let(::applyMedia)
                    true
                }
                else -> false
            }
        }
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(providers, key = { _, p -> p.name }, contentType = { _, _ -> "prov" }) { _, p ->
                ModalChip(p.label, provider == p) { provider = p }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            NuvTextField(query, { query = it }, "Buscar jogo...", modifier = Modifier.weight(1f))
            ModalButton("Buscar") { runSearch() }
        }

        if (loading) {
            Box(Modifier.fillMaxWidth().height(210.dp), Alignment.Center) { CircularProgressIndicator(color = accent) }
        } else if (chosenGame == null) {
            if (games.isEmpty()) {
                val msg = if (Scrapers.isMissingApiKey(context, provider)) "Chave API de ${provider.label} não configurada (Configurações → Metadados)." else "Nenhum jogo encontrado em ${provider.label}. Tente outra fonte ou nome."
                Text(msg, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            } else {
                BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                    val c = (maxWidth / 124.dp).toInt().coerceIn(3, 5)
                    SideEffect { cols = c }
                    ScrollFadeBox(Modifier.fillMaxWidth()) {
                        LazyVerticalGrid(
                            state = gridState, columns = GridCells.Fixed(c),
                            contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 3.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                        gridItemsIndexed(games, key = { _, g -> "${g.provider}_${g.id}" }, contentType = { _, _ -> "game_cov" }) { i, g ->
                            val focused = i == focusIdx
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(0.68f).clip(RoundedCornerShape(11.dp)).background(SurfaceMid)
                                    .border(if (focused) 2.dp else 1.dp, if (focused) FocusRing else BorderSubtle, RoundedCornerShape(11.dp))
                                    .clickable { focusIdx = i; selectGame(g) }
                            ) {
                                if (g.thumbUrl != null) {
                                    AsyncImage(ImageRequest.Builder(context).data(g.thumbUrl).size(260, 380).build(), g.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Box(Modifier.fillMaxSize(), Alignment.Center) { VectorIcon(NuvIcon.GAMEPAD, Modifier.size(30.dp), TextMuted) }
                                }
                                Column(
                                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                        .background(Brush.verticalGradient(listOf(Color.Transparent, ColorBgDeep.copy(alpha = 0.92f), ColorBgDeep)))
                                        .padding(horizontal = 7.dp, vertical = 6.dp)
                                ) {
                                    Text(g.title, style = MaterialTheme.typography.labelMedium, color = TextWhite, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val meta = listOfNotNull(g.year?.toString(), g.platform).joinToString(" · ")
                                    if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    }
                }
            }
        } else if (media.isEmpty()) {
            Text("Nenhuma mídia encontrada para ${slot.label}.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        } else if (slot == MediaSlot.MUSIC) {
            ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                LazyColumn(contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(media, key = { _, m -> m.id }, contentType = { _, _ -> "mus" }) { i, m ->
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                ModalOptionRow(m.title, m.subtitle, trailing = if (applyingId == m.id) "Salvando..." else "Aplicar", focused = i == focusIdx) { applyMedia(m) }
                            }
                            ModalChip("Ouvir", false) {
                                runCatching { previewPlayer?.release() }
                                previewPlayer = MediaPlayer().apply {
                                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                                    setDataSource(m.url); setOnPreparedListener { it.start() }; prepareAsync()
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val aspect = when (slot) { MediaSlot.HERO -> 16f / 9f; MediaSlot.LOGO -> 2.1f; else -> 0.67f }
            val minW = if (slot == MediaSlot.COVER) 114.dp else 184.dp
            BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                val c = (maxWidth / minW).toInt().coerceIn(2, 5)
                SideEffect { cols = c }
                ScrollFadeBox(Modifier.fillMaxWidth()) {
                    LazyVerticalGrid(
                        state = gridState, columns = GridCells.Fixed(c),
                        contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 3.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                    gridItemsIndexed(media, key = { _, m -> "${m.provider}_${m.id}_${m.url}" }, contentType = { _, _ -> "art" }) { i, m ->
                        val focused = i == focusIdx
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(aspect).clip(RoundedCornerShape(10.dp)).background(SurfaceMid)
                                .border(if (focused) 2.dp else 1.dp, if (focused) FocusRing else BorderSubtle, RoundedCornerShape(10.dp))
                                .clickable { focusIdx = i; applyMedia(m) },
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                ImageRequest.Builder(context).data(m.thumbUrl).size(360, 360).build(), m.title,
                                contentScale = if (slot == MediaSlot.LOGO) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().padding(if (slot == MediaSlot.LOGO) 8.dp else 0.dp)
                            )
                            if (m.subtitle.isNotBlank()) {
                                Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).clip(RoundedCornerShape(4.dp)).background(ColorBgDeep.copy(alpha = 0.82f)).padding(horizontal = 5.dp, vertical = 2.dp)) {
                                    Text(m.subtitle, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                }
                            }
                            if (applyingId == m.id) Box(Modifier.fillMaxSize().background(ScrimColor), Alignment.Center) { CircularProgressIndicator(color = accent) }
                        }
                    }
                }
                }
            }
        }
    }
}

// --- 6. Game Metadata Editor (Live visual cover/hero/logo preview cards + pinned footer actions — NEVER clipped!) ---
@Composable
fun GameMetadataDialog(item: AppItem, ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(item.label) }
    var genre by remember { mutableStateOf(item.genre.orEmpty()) }
    var year by remember { mutableStateOf(item.year?.toString().orEmpty()) }
    var synopsis by remember { mutableStateOf(item.synopsis.orEmpty()) }
    var collection by remember { mutableStateOf(item.collection.orEmpty()) }
    var scraping by remember { mutableStateOf(false) }

    val glyphStyle = LocalGlyphStyle.current
    val coverFile = remember(item.id, ui.mediaVersion) { MediaStore.getCoverFile(context, item.id) }
    val heroFile = remember(item.id, ui.mediaVersion) { MediaStore.getHeroFile(context, item.id) }
    val logoFile = remember(item.id, ui.mediaVersion) { MediaStore.getLogoFile(context, item.id) }
    val hasMusic = remember(item.id, ui.mediaVersion) { MediaStore.findSoundbite(context, item.id) != null }
    var artIdx by remember { mutableIntStateOf(0) }
    val slots = MediaSlot.entries

    NuvDialog("Metadados — ${item.label}", "◄ ► escolhe arte · A troca Capa/Hero/Logo/Música", 620.dp, onDismiss = onDismiss, onKeyEvent = { code ->
        when {
            code == KeyEvent.KEYCODE_DPAD_LEFT -> { if (artIdx > 0) { artIdx--; SoundEffectManager.playNavMove() }; true }
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> { if (artIdx < slots.lastIndex) { artIdx++; SoundEffectManager.playNavMove() }; true }
            GlyphMapper.isConfirmKey(code, glyphStyle) -> { SoundEffectManager.playConfirm(); vm.setOverlay(Overlay.MediaPicker(item, slots[artIdx])); true }
            else -> false
        }
    }) {
        ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().height(78.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetadataArtTile("Capa", coverFile, ui.mediaVersion, ContentScale.Crop, artIdx == 0, context, Modifier.width(58.dp).fillMaxHeight()) { vm.setOverlay(Overlay.MediaPicker(item, MediaSlot.COVER)) }
                    MetadataArtTile("Banner Hero", heroFile, ui.mediaVersion, ContentScale.Crop, artIdx == 1, context, Modifier.weight(1.25f).fillMaxHeight()) { vm.setOverlay(Overlay.MediaPicker(item, MediaSlot.HERO)) }
                    MetadataArtTile("Logo 3D", logoFile, ui.mediaVersion, ContentScale.Fit, artIdx == 2, context, Modifier.weight(1f).fillMaxHeight()) { vm.setOverlay(Overlay.MediaPicker(item, MediaSlot.LOGO)) }
                    Box(
                        Modifier.width(68.dp).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(SurfaceMid)
                            .border(if (artIdx == 3) 2.dp else 1.dp, if (artIdx == 3) FocusRing else BorderSubtle, RoundedCornerShape(10.dp))
                            .clickable { vm.setOverlay(Overlay.MediaPicker(item, MediaSlot.MUSIC)) }.padding(6.dp),
                        Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            VectorIcon(NuvIcon.PLAY, Modifier.size(16.dp), if (hasMusic) StatusGreen else TextMuted)
                            Text(if (hasMusic) "Música ✓" else "Música", style = MaterialTheme.typography.labelSmall, color = TextPrimary, maxLines = 1)
                        }
                    }
                }
                NuvTextField(title, { title = it }, "Título exibido")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NuvTextField(genre, { genre = it }, "Gênero", modifier = Modifier.weight(1f))
                    NuvTextField(year, { year = it.filter(Char::isDigit).take(4) }, "Ano", modifier = Modifier.width(96.dp))
                }
                NuvTextField(collection, { collection = it }, "Coleção (ex: Zelda, RPGs)")
                NuvTextField(synopsis, { synopsis = it }, "Sinopse / Descrição", singleLine = false)
            }
        }
        HorizontalDivider(color = BorderSubtle)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModalButton(if (scraping) "Baixando..." else "Auto-Raspar", primary = false) {
                    if (!scraping) scope.launch {
                        scraping = true
                        val ok = Scrapers.autoScrapeItem(context, item, missingOnly = false)
                        scraping = false; vm.refreshSingleItem(item.id)
                        vm.showToast(if (ok) "Artes atualizadas" else "Nenhuma arte encontrada")
                    }
                }
                ModalButton("Deletar Artes", primary = false, destructive = true) {
                    vm.setOverlay(Overlay.Confirm("Apagar artes?", "Remove capa, hero, logo e música de \"${item.label}\"?", "Apagar", true) { vm.closeOverlay(); vm.deleteAllMetadataForItem(item.id) })
                }
            }
            ModalButton("Salvar") {
                vm.saveGameMetadata(item.id, title, synopsis, genre, year.toIntOrNull(), collection)
                if (collection.isNotBlank()) PrefsStore.addCollection(context, collection)
                vm.showToast("Metadados salvos"); onDismiss()
            }
        }
    }
}

@Composable
private fun MetadataArtTile(label: String, file: File?, ver: Int, scale: ContentScale, focused: Boolean, ctx: android.content.Context, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(SurfaceMid)
            .border(if (focused) 2.dp else 1.dp, if (focused) FocusRing else BorderSubtle, RoundedCornerShape(10.dp)).clickable(onClick = onClick)
    ) {
        if (file != null) {
            AsyncImage(
                ImageRequest.Builder(ctx).data(file).setParameter("lm", file.lastModified()).setParameter("v", ver).size(260, 260).build(),
                label, contentScale = scale, modifier = Modifier.fillMaxSize().padding(if (scale == ContentScale.Fit) 8.dp else 0.dp)
            )
        } else {
            Box(Modifier.fillMaxSize(), Alignment.Center) { VectorIcon(NuvIcon.PLUS, Modifier.size(18.dp), TextMuted) }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(ColorBgDeep.copy(alpha = 0.78f)).padding(vertical = 3.dp), Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextWhite, maxLines = 1)
        }
    }
}

// --- 7. Add Game / ROM / Cloud / Streaming Picker ---
@Composable
fun AddGameDialog(ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val glyphStyle = LocalGlyphStyle.current
    var mode by remember { mutableIntStateOf(1) } // 0=Apps Android, 1=ROMs, 2=Cloud
    var query by remember { mutableStateOf("") }
    var cloudName by remember { mutableStateOf("") }
    var cloudUrl by remember { mutableStateOf("https://") }
    var idx by remember { mutableIntStateOf(0) }
    var cols by remember { mutableIntStateOf(4) }
    val pinned = remember(ui.mediaVersion, ui.allItems) { PrefsStore.pinnedHomeIds(context) }
    val list = remember(mode, ui.allItems, ui.romItems, query) {
        val base = if (mode == 0) ui.allItems.filter { it.itemType == ItemType.APP && it.category != AppCategory.EMULADORES } else ui.romItems
        base.filter { query.isBlank() || it.label.contains(query, true) }.sortedBy { it.label.lowercase() }
    }
    LaunchedEffect(mode) { idx = 0 }

    NuvDialog(
        title = "Adicionar à aba Jogos",
        subtitle = "LB/RB trocam aba • D-Pad navega grade • A fixa/remove",
        maxWidth = 700.dp,
        onDismiss = onDismiss,
        onKeyEvent = { code ->
            if (mode != 2) handleGridDpad(code, idx, list.size, cols)?.let { idx = it; return@NuvDialog true }
            when {
                code == KeyEvent.KEYCODE_BUTTON_L1 -> { mode = (mode - 1).coerceAtLeast(0); SoundEffectManager.playTabSwitch(); true }
                code == KeyEvent.KEYCODE_BUTTON_R1 -> { mode = (mode + 1).coerceAtMost(2); SoundEffectManager.playTabSwitch(); true }
                mode != 2 && GlyphMapper.isConfirmKey(code, glyphStyle) -> { list.getOrNull(idx)?.let { SoundEffectManager.playConfirm(); vm.togglePinToHome(it) }; true }
                else -> false
            }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModalChip("Apps Android", mode == 0) { mode = 0; query = "" }
            ModalChip("ROMs (${ui.romItems.size})", mode == 1) { mode = 1; query = "" }
            ModalChip("Cloud / Streaming", mode == 2) { mode = 2; query = "" }
        }
        if (mode == 2) {
            ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 14.dp)) {
                    NuvTextField(cloudName, { cloudName = it }, "Nome do jogo ou serviço")
                    NuvTextField(cloudUrl, { cloudUrl = it }, "URL (https://...)")
                    ModalButton("Adicionar Cloud") { vm.addCloudGame(cloudName, cloudUrl); cloudName = ""; cloudUrl = "https://" }
                    CloudGameManager.STREAMING_PRESETS.forEach { preset ->
                        ModalOptionRow(preset.label, "${preset.service} • ${preset.url}", trailing = "Adicionar") { vm.addCloudGame(preset.label, preset.url, preset.service) }
                    }
                }
            }
        } else {
            NuvTextField(query, { query = it; idx = 0 }, "Filtrar por nome...")
            if (list.isEmpty()) Text("Nenhum item encontrado. Adicione pastas de ROMs no Menu Iniciar.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            else AppIconPickerGrid(
                items = list,
                focusedIdx = idx,
                isSelected = { it.id in pinned || (mode == 0 && it.category == AppCategory.JOGOS) },
                onColumnsChanged = { cols = it },
                onItemClick = { i, it -> idx = i; vm.togglePinToHome(it) },
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

// --- 8. Per-Game Emulator & RetroArch Core Override ---
@Composable
fun EmulatorOverrideDialog(item: AppItem, ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val configs = remember { Emulators.loadConfigs(context) }
    val installedEmus = remember(configs, ui.installedPackages) {
        configs.filter { it.packageName in ui.installedPackages && (item.systemId == null || item.systemId in it.systems || it.isRetroArch) }
    }
    var selectedPkg by remember { mutableStateOf(item.emulatorOverride ?: item.packageName) }
    var selectedCore by remember { mutableStateOf(item.retroArchCore ?: PlatformRegistry.get(item.systemId)?.defaultRetroArchCore ?: "") }
    val isRetroArch = selectedPkg.startsWith("com.retroarch")
    val cores = remember(item.systemId) { PlatformRegistry.coresForSystem(item.systemId) }

    NuvDialog(title = "Emulador e Core — ${item.label}", maxWidth = 540.dp, onDismiss = onDismiss) {
        ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Emulador Instalado:", style = MaterialTheme.typography.labelLarge, color = TextWhite)
                ModalOptionRow("Automático (Padrão do Sistema)", null, trailing = if (selectedPkg.isBlank()) "Ativo" else null) { selectedPkg = "" }
                installedEmus.forEach { cfg ->
                    ModalOptionRow(cfg.name, cfg.packageName, trailing = if (selectedPkg == cfg.packageName) "Ativo" else null) {
                        selectedPkg = cfg.packageName
                    }
                }
                if (isRetroArch) {
                    Spacer(Modifier.height(6.dp))
                    Text("Core LIBRETRO (RetroArch):", style = MaterialTheme.typography.labelLarge, color = TextWhite)
                    cores.forEach { core ->
                        ModalOptionRow(core.label, core.soName, trailing = if (selectedCore == core.soName) "Ativo" else null) {
                            selectedCore = core.soName
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = BorderSubtle)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            ModalButton("Salvar") {
                vm.saveEmulatorOverride(item.id, selectedPkg.ifBlank { null }, if (isRetroArch) selectedCore.ifBlank { null } else null)
                vm.showToast("Emulador atualizado")
                onDismiss()
            }
        }
    }
}

// --- 9. Small Focused Utility Modals (BatchScrape, Avatar, Intro, Disc, RomFolders, CustomEmulators, Collections, Backup) ---
@Composable
fun BatchScrapeDialog(items: List<AppItem>, missingOnly: Boolean, ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { vm.startBatchScrape(items, missingOnly) }
    val p = ui.batchScrape
    NuvDialog(title = "Scraping em Lote", maxWidth = 460.dp, onDismiss = { vm.cancelBatchScrape(); onDismiss() }) {
        Text(p.currentTitle.ifBlank { "Preparando..." }, style = MaterialTheme.typography.titleSmall, color = TextWhite)
        LinearProgressIndicator(
            progress = { if (p.total > 0) p.current.toFloat() / p.total else 0f },
            color = LocalAccentColor.current,
            trackColor = SurfaceHigh,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
        )
        Text("${p.current} / ${p.total} processados • ${p.matched} atualizados", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            ModalButton(if (p.active) "Cancelar" else "Concluir", primary = !p.active) {
                if (p.active) vm.cancelBatchScrape()
                onDismiss()
            }
        }
    }
}

@Composable
fun AvatarPickerDialog(ui: LauncherUiState, vm: LauncherViewModel, onPickGalleryAvatar: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(ui.profileName) }
    NuvDialog("Perfil do Jogador", maxWidth = 460.dp, onDismiss = onDismiss) {
        NuvTextField(name, { name = it }, "Nome exibido")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PrefsStore.AVATAR_COLORS.forEachIndexed { idx, col ->
                val active = ui.avatarId == idx
                Box(Modifier.size(34.dp).clip(CircleShape).background(Color(col)).border(if (active) 2.dp else 1.dp, if (active) FocusRing else BorderSubtle, CircleShape)
                    .clickable { vm.updatePreference({ PrefsStore.setAvatarId(context, idx) }) }, Alignment.Center) {
                    Text(name.take(1).uppercase(), style = MaterialTheme.typography.labelLarge, color = TextWhite)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            ModalButton("Foto da Galeria", primary = false, onClick = onPickGalleryAvatar)
            ModalButton("Salvar") { vm.updatePreference({ PrefsStore.setProfileName(context, name) }); onDismiss() }
        }
    }
}

@Composable
fun IntroPickerDialog(item: AppItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val installed = remember { IntroManager.listInstalledUserIntros() }
    val current = remember { PrefsStore.customIntroFor(context, item.id) }
    NuvDialog("Intro — ${item.label}", "Coloque MP4s em /sdcard/Launcher/intros/", 460.dp, onDismiss = onDismiss) {
        ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            LazyColumn(contentPadding = PaddingValues(top = 2.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item("auto", "i") { ModalOptionRow("Automático", "Detecta pela plataforma", if (current == null) "Ativo" else null) { PrefsStore.setCustomIntroFor(context, item.id, null); onDismiss() } }
            item("none", "i") { ModalOptionRow("Desativado", "Abre o jogo imediatamente", if (current == "none") "Ativo" else null) { PrefsStore.setCustomIntroFor(context, item.id, "none"); onDismiss() } }
            itemsIndexed(IntroManager.AVAILABLE_KEYS, key = { _, p -> p.first }, contentType = { _, _ -> "i" }) { _, (k, label) ->
                ModalOptionRow(label, if (k in installed) "$k.mp4 disponível" else "Falta $k.mp4 em /sdcard/Launcher/intros/", if (current == k) "Ativo" else null) {
                    PrefsStore.setCustomIntroFor(context, item.id, k); onDismiss()
                }
            }
        }
        }
    }
}

@Composable
fun DiscPickerDialog(item: AppItem, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val glyphStyle = LocalGlyphStyle.current
    var idx by remember { mutableIntStateOf(0) }
    NuvDialog("Escolher Disco — ${item.label}", maxWidth = 460.dp, onDismiss = onDismiss, onKeyEvent = { code ->
        when {
            code == KeyEvent.KEYCODE_DPAD_UP -> { if (idx > 0) idx--; true }
            code == KeyEvent.KEYCODE_DPAD_DOWN -> { if (idx < item.discPaths.lastIndex) idx++; true }
            GlyphMapper.isConfirmKey(code, glyphStyle) -> { onDismiss(); vm.requestLaunch(item, item.discPaths[idx]); true }
            else -> false
        }
    }) {
        item.discPaths.forEachIndexed { i, path -> ModalOptionRow("Disco ${i + 1}", path.substringAfterLast('/'), focused = i == idx) { onDismiss(); vm.requestLaunch(item, path) } }
    }
}

@Composable
fun RomFoldersDialog(ui: LauncherUiState, vm: LauncherViewModel, onPickRomFolder: () -> Unit, onDismiss: () -> Unit) {
    NuvDialog("Pastas de ROMs (SAF / microSD)", "Adicione pastas da memória interna ou microSD", 540.dp, onDismiss = onDismiss, headerExtra = { ModalButton("+ Pasta", onClick = onPickRomFolder) }) {
        if (ui.romFolders.isEmpty()) Text("Nenhuma pasta adicionada. O NuvOS verifica /sdcard/emulacao/Roms e /sdcard/ROMs automaticamente.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        else ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            LazyColumn(contentPadding = PaddingValues(top = 2.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(ui.romFolders, key = { _, f -> f.uri }, contentType = { _, _ -> "rf" }) { _, f ->
                    ModalOptionRow(f.displayName, f.uri, "Remover", destructive = true) { vm.removeRomFolder(f.uri) }
                }
            }
        }
    }
}

@Composable
fun CollectionsDialog(ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var newName by remember { mutableStateOf("") }
    NuvDialog("Coleções", maxWidth = 480.dp, onDismiss = onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            NuvTextField(newName, { newName = it }, "Nova coleção (ex: Zerados, Coop)", modifier = Modifier.weight(1f))
            ModalButton("Criar") { if (newName.isNotBlank()) { vm.updatePreference({ PrefsStore.addCollection(context, newName) }); newName = "" } }
        }
        ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            LazyColumn(contentPadding = PaddingValues(top = 2.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(ui.collections, key = { _, c -> c }, contentType = { _, _ -> "col" }) { _, col ->
                    ModalOptionRow(col, trailing = "Excluir", destructive = true) { vm.updatePreference({ PrefsStore.removeCollection(context, col) }) }
                }
            }
        }
    }
}

@Composable
fun CustomEmulatorsDialog(ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val glyphStyle = LocalGlyphStyle.current
    var query by remember { mutableStateOf("") }
    val apps = remember(ui.allItems, query) {
        ui.allItems.filter { it.itemType == ItemType.APP && (query.isBlank() || it.label.contains(query, true)) }
            .sortedWith(compareByDescending<AppItem> { it.category == AppCategory.EMULADORES }.thenBy { it.label.lowercase() })
    }
    var idx by remember { mutableIntStateOf(0) }
    var cols by remember { mutableIntStateOf(4) }

    NuvDialog(
        title = "Gerenciar Emuladores",
        subtitle = "A marca/desmarca • X configura sistemas e abertura",
        maxWidth = 700.dp,
        onDismiss = onDismiss,
        headerExtra = {
            apps.getOrNull(idx)?.let { cur ->
                ModalChip("Config: ${cur.label.take(12)}", false) { vm.setOverlay(Overlay.ConfigureEmulator(cur.packageName, cur.label)) }
            }
        },
        onKeyEvent = { code ->
            handleGridDpad(code, idx, apps.size, cols)?.let { idx = it; return@NuvDialog true }
            when {
                code == KeyEvent.KEYCODE_BUTTON_X -> { apps.getOrNull(idx)?.let { vm.setOverlay(Overlay.ConfigureEmulator(it.packageName, it.label)) }; true }
                GlyphMapper.isConfirmKey(code, glyphStyle) -> {
                    apps.getOrNull(idx)?.let { app ->
                        PrefsStore.toggleCustomEmulator(context, app.packageName, app.category != AppCategory.EMULADORES)
                        SoundEffectManager.playConfirm(); vm.requestReload(immediate = true)
                    }
                    true
                }
                else -> false
            }
        }
    ) {
        NuvTextField(query, { query = it; idx = 0 }, "Buscar aplicativo...")
        AppIconPickerGrid(
            items = apps,
            focusedIdx = idx,
            isSelected = { it.category == AppCategory.EMULADORES },
            onColumnsChanged = { cols = it },
            onItemClick = { i, app ->
                idx = i
                PrefsStore.toggleCustomEmulator(context, app.packageName, app.category != AppCategory.EMULADORES)
                vm.requestReload(immediate = true)
            },
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

/** Universal configurator for unrecognized/forked emulators (systems + launch template). */
@Composable
fun ConfigureEmulatorDialog(packageName: String, label: String, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val glyphStyle = LocalGlyphStyle.current
    val existing = remember(packageName) {
        PrefsStore.customEmulatorProfiles(context).firstOrNull { it.packageName == packageName }
            ?: Emulators.loadConfigs(context).firstOrNull { it.packageName == packageName }?.let {
                CustomEmulatorProfile(packageName, it.name, it.systems, if (it.isRetroArch) CustomLaunchTemplate.RETROARCH else CustomLaunchTemplate.AUTO_VIEW)
            }
    }
    var selectedSystems by remember { mutableStateOf(existing?.systems?.toSet() ?: emptySet()) }
    var template by remember { mutableStateOf(existing?.template ?: CustomLaunchTemplate.AUTO_VIEW) }
    val templates = CustomLaunchTemplate.entries
    var focusRow by remember { mutableIntStateOf(0) } // 0 = systems cycle, 1 = template cycle, 2 = save

    NuvDialog(
        title = "Configurar — $label",
        subtitle = "Vincule sistemas e modo de abertura para este emulador ($packageName)",
        maxWidth = 600.dp,
        onDismiss = onDismiss,
        onKeyEvent = { code ->
            when {
                code == KeyEvent.KEYCODE_DPAD_UP -> { if (focusRow > 0) { focusRow--; SoundEffectManager.playNavMove() }; true }
                code == KeyEvent.KEYCODE_DPAD_DOWN -> { if (focusRow < 2) { focusRow++; SoundEffectManager.playNavMove() }; true }
                focusRow == 1 && code == KeyEvent.KEYCODE_DPAD_LEFT -> {
                    template = templates[(templates.indexOf(template) - 1 + templates.size) % templates.size]; SoundEffectManager.playNavMove(); true
                }
                focusRow == 1 && code == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    template = templates[(templates.indexOf(template) + 1) % templates.size]; SoundEffectManager.playNavMove(); true
                }
                GlyphMapper.isConfirmKey(code, glyphStyle) && focusRow == 2 -> {
                    SoundEffectManager.playConfirm()
                    vm.saveCustomEmulatorProfile(CustomEmulatorProfile(packageName, label, selectedSystems.toList(), template))
                    onDismiss(); true
                }
                else -> false
            }
        }
    ) {
        Text("1. Quais consoles este emulador roda? (toque para marcar)", style = MaterialTheme.typography.labelLarge, color = TextWhite)
        ScrollFadeBox(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 86.dp),
                contentPadding = PaddingValues(top = 2.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                gridItemsIndexed(PlatformRegistry.ALL, key = { _, p -> p.id }, contentType = { _, _ -> "sys" }) { _, spec ->
                    val active = spec.id in selectedSystems
                    ModalChip(spec.shortName, active) {
                        selectedSystems = if (active) selectedSystems - spec.id else selectedSystems + spec.id
                    }
                }
            }
        }
        Text("2. Método de abertura da ROM (◄ ► com D-Pad):", style = MaterialTheme.typography.labelLarge, color = TextWhite)
        ModalOptionRow(template.label, "Se falhar, o NuvOS testa VIEW/URI e fallback automático", trailing = "◄ ►", focused = focusRow == 1) {
            template = templates[(templates.indexOf(template) + 1) % templates.size]
        }
        HorizontalDivider(color = BorderSubtle)
        Row(Modifier.fillMaxWidth(), Arrangement.End) {
            ModalButton("Salvar Emulador", focused = focusRow == 2) {
                vm.saveCustomEmulatorProfile(CustomEmulatorProfile(packageName, label, selectedSystems.toList(), template))
                onDismiss()
            }
        }
    }
}

@Composable
fun BackupRestoreDialog(onExportBackup: () -> Unit, onImportBackup: () -> Unit, onDismiss: () -> Unit) {
    NuvDialog("Backup e Restauração", "Salva/restaura perfil, favoritos, coleções e metadados (JSON)", 480.dp, onDismiss = onDismiss) {
        ModalOptionRow("Exportar Backup (.json)", "Cria arquivo JSON via seletor de documentos", "Exportar", onClick = onExportBackup)
        ModalOptionRow("Restaurar Backup (.json)", "Importa configurações e metadados de um backup", "Importar", onClick = onImportBackup)
    }
}

@Composable
fun FileManagerPickerDialog(ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val glyphStyle = LocalGlyphStyle.current
    val apps = remember(ui.allItems) {
        ui.allItems.filter { it.itemType == ItemType.APP }.sortedWith(
            compareByDescending<AppItem> { it.packageName.contains("file", true) || it.packageName.contains("explorer", true) || it.packageName.contains("zarchiver", true) || it.packageName.contains("documents", true) }
                .thenBy { it.label.lowercase() }
        )
    }
    var idx by remember { mutableIntStateOf(0) }
    var cols by remember { mutableIntStateOf(4) }

    NuvDialog(
        title = "Escolher Navegador de Arquivos",
        subtitle = "A define e abre • Alterável depois no Menu NuvOS",
        maxWidth = 680.dp,
        onDismiss = onDismiss,
        onKeyEvent = { code ->
            handleGridDpad(code, idx, apps.size, cols)?.let { idx = it; return@NuvDialog true }
            if (GlyphMapper.isConfirmKey(code, glyphStyle)) {
                apps.getOrNull(idx)?.let { app -> SoundEffectManager.playConfirm(); vm.setFileManagerPackage(app.packageName); onDismiss(); vm.requestLaunch(app) }
                true
            } else false
        }
    ) {
        AppIconPickerGrid(apps, idx, { it.packageName.equals(ui.fileManagerPackage, true) }, { cols = it }, { i, app ->
            idx = i; vm.setFileManagerPackage(app.packageName); onDismiss(); vm.requestLaunch(app)
        }, Modifier.weight(1f, fill = false))
    }
}

/** Minhas Lojas modal (opened from Store icon on TopBar): icon grid with D-Pad support. */
@Composable
fun StoresDialog(ui: LauncherUiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val glyphStyle = LocalGlyphStyle.current
    val allApps = remember(ui.allItems) { ui.allItems.filter { it.itemType == ItemType.APP }.sortedBy { it.label.lowercase() } }
    val stores = remember(allApps, ui.storePackages) { allApps.filter { it.packageName.lowercase() in ui.storePackages } }
    var editing by remember { mutableStateOf(stores.isEmpty()) }
    var idx by remember { mutableIntStateOf(0) }
    var cols by remember { mutableIntStateOf(4) }
    val shown = if (editing) allApps else stores

    LaunchedEffect(editing) { idx = 0 }

    NuvDialog(
        title = if (editing) "Escolher Minhas Lojas" else "Minhas Lojas",
        subtitle = if (editing) "A marca/desmarca • X concluir" else "A abre loja • X editar lojas",
        maxWidth = 680.dp,
        onDismiss = onDismiss,
        headerExtra = { ModalChip(if (editing) "Concluir" else "Editar", editing) { editing = !editing } },
        onKeyEvent = { code ->
            handleGridDpad(code, idx, shown.size, cols)?.let { idx = it; return@NuvDialog true }
            when {
                code == KeyEvent.KEYCODE_BUTTON_X -> { editing = !editing; SoundEffectManager.playTabSwitch(); true }
                GlyphMapper.isConfirmKey(code, glyphStyle) -> {
                    shown.getOrNull(idx)?.let { app ->
                        SoundEffectManager.playConfirm()
                        if (editing) vm.toggleStorePackage(app.packageName) else { onDismiss(); vm.requestLaunch(app) }
                    }
                    true
                }
                else -> false
            }
        }
    ) {
        if (shown.isEmpty()) Text("Nenhuma loja selecionada. Pressione X ou toque em Editar.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        else AppIconPickerGrid(
            items = shown,
            focusedIdx = idx,
            isSelected = { editing && it.packageName.lowercase() in ui.storePackages },
            onColumnsChanged = { cols = it },
            onItemClick = { i, app -> idx = i; if (editing) vm.toggleStorePackage(app.packageName) else { onDismiss(); vm.requestLaunch(app) } },
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}
