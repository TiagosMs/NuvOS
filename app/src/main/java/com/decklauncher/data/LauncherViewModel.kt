package com.decklauncher.data

import android.app.ActivityOptions
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.decklauncher.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
data class LauncherUiState(
    val isLoading: Boolean = true,
    val selectedTab: Int = 0, // 0=Jogos, 1=Plataformas, 2=Emuladores, 3=Apps
    val focusArea: FocusArea = FocusArea.CAROUSEL,
    val topBarIndex: Int = 0,
    val dockIndex: Int = 0,
    val selectedIndex: Int = 0,
    val isReorderMode: Boolean = false,
    val isFastRepeating: Boolean = false,
    val overlay: Overlay = Overlay.None,
    val activeIntroFile: File? = null,
    val isLaunchingFade: Boolean = false,
    val mediaVersion: Int = 0,

    // Library data
    val allItems: List<AppItem> = emptyList(),
    val romItems: List<AppItem> = emptyList(),
    val visibleItems: List<AppItem> = emptyList(),
    val platforms: List<PlatformSummary> = emptyList(),
    val installedPackages: Set<String> = emptySet(),

    // Filters & Preferences
    val favoritesOnly: Boolean = false,
    val activeCollection: String? = null,
    val collections: List<String> = emptyList(),
    val romFolders: List<RomFolderEntry> = emptyList(),
    val storePackages: Set<String> = emptySet(),
    val fileManagerPackage: String? = null,
    val profileName: String = "Jogador",
    val avatarId: Int = 0,
    val backgroundMode: BackgroundMode = BackgroundMode.IMMERSIVE,
    val backdropBlurEnabled: Boolean = true,
    val accentColorLong: Long = PrefsStore.ACCENT_PRESETS[0].colorLong,
    val hasCustomWallpaper: Boolean = false,
    val launchTransition: LaunchTransitionType = LaunchTransitionType.FADE,
    val performanceMode: PerformanceMode = PerformanceMode.FULL,
    val glyphStyle: GlyphStyle = GlyphStyle.XBOX,
    val layoutMode: LayoutMode = LayoutMode.CAROUSEL,
    val launcherInterface: LauncherInterface = LauncherInterface.NUVOS,
    val coverAspectMode: CoverAspectMode = CoverAspectMode.AUTO,
    val sortMode: GameSortMode = GameSortMode.RECENTS,
    val artworkProvider: ArtworkProvider = ArtworkProvider.STEAMGRIDDB,
    val sfxEnabled: Boolean = true,
    val themeMusicEnabled: Boolean = true,
    val introsEnabled: Boolean = true,
    val showHidden: Boolean = false,
    val showAllRomsInHome: Boolean = false,
    val preferredHz: Int = 0,

    // Live System Status
    val batteryPct: Int = 100,
    val isCharging: Boolean = false,
    val batteryTempC: Float = 0f,
    val wifiBars: Int = 0, // 0=offline, 1..4 real signal bars
    val currentTime: String = "",
    val supportedRefreshRates: List<Int> = listOf(60),
    val currentRefreshRate: Int = 60,

    // Async Operations
    val updateState: UpdateCheckState = UpdateCheckState.Idle,
    val batchScrape: BatchScrapeProgress = BatchScrapeProgress(),
    val toastMessage: String? = null
)

@OptIn(FlowPreview::class)
class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val _state = MutableStateFlow(LauncherUiState())
    val state: StateFlow<LauncherUiState> = _state.asStateFlow()

    private val reloadRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var batchScrapeJob: Job? = null
    private var launchFadeJob: Job? = null
    private var pendingLaunchItem: AppItem? = null
    private var pendingLaunchPath: String? = null
    private var activeSessionAppId: String? = null
    private var activeSessionStartMs: Long = 0L
    private var pendingUninstallPkg: String? = null
    @Volatile var appsGridCols: Int = 6

    init {
        viewModelScope.launch(Dispatchers.IO) {
            PrefsStore.migrateLegacyIfNeeded(ctx)
            SoundEffectManager.initAsync(ctx)
            val showWizard = !PrefsStore.setupDone(ctx)
            val showPicker = !showWizard && !PrefsStore.interfaceChosen(ctx)
            _state.update { cur ->
                readPrefsSnapshot(cur).copy(
                    overlay = when {
                        showWizard -> Overlay.Wizard
                        showPicker -> Overlay.InterfacePicker
                        else -> Overlay.None
                    },
                    isLoading = true
                )
            }
            requestReload(immediate = true)
        }

        // Coalesced, cancellable library reloads (eliminates concurrent write races!)
        viewModelScope.launch {
            reloadRequests.debounce(250).collectLatest {
                performReload()
            }
        }
    }

    private fun readPrefsSnapshot(base: LauncherUiState): LauncherUiState = base.copy(
        profileName = PrefsStore.profileName(ctx),
        avatarId = PrefsStore.avatarId(ctx),
        backgroundMode = PrefsStore.backgroundMode(ctx),
        backdropBlurEnabled = PrefsStore.backdropBlurEnabled(ctx),
        accentColorLong = PrefsStore.accentColor(ctx),
        hasCustomWallpaper = MediaStore.hasCustomWallpaper(ctx),
        launchTransition = PrefsStore.launchTransition(ctx),
        performanceMode = PrefsStore.performanceMode(ctx),
        glyphStyle = PrefsStore.glyphStyle(ctx),
        layoutMode = PrefsStore.layoutMode(ctx),
        launcherInterface = PrefsStore.launcherInterface(ctx),
        coverAspectMode = PrefsStore.coverAspectMode(ctx),
        sortMode = PrefsStore.sortMode(ctx),
        artworkProvider = PrefsStore.artworkProvider(ctx),
        sfxEnabled = PrefsStore.sfxEnabled(ctx),
        themeMusicEnabled = PrefsStore.themeMusicEnabled(ctx),
        introsEnabled = PrefsStore.introsEnabled(ctx),
        showHidden = PrefsStore.showHidden(ctx),
        showAllRomsInHome = PrefsStore.showAllRomsInHome(ctx),
        preferredHz = PrefsStore.preferredHz(ctx),
        romFolders = PrefsStore.romFolders(ctx),
        storePackages = PrefsStore.storePackages(ctx),
        fileManagerPackage = PrefsStore.fileManagerPackage(ctx),
        collections = PrefsStore.collections(ctx),
        mediaVersion = MediaStore.mediaVersion
    )

    fun requestReload(immediate: Boolean = false) {
        if (immediate) viewModelScope.launch { performReload() }
        else reloadRequests.tryEmit(Unit)
    }

    private suspend fun performReload() {
        val snap = LibraryRepository.loadFullLibrary(ctx)
        val customOrder = withContext(Dispatchers.IO) {
            LauncherDb.get(ctx).getAllMetadata().mapValues { it.value.customOrder }
        }
        _state.update { cur ->
            val visible = computeVisible(snap.allItems, snap.romItems, cur.selectedTab, cur.showHidden, cur.favoritesOnly, cur.activeCollection, cur.sortMode, customOrder)
            val maxIdx = (visible.size - 1).coerceAtLeast(0)
            cur.copy(
                isLoading = false,
                allItems = snap.allItems,
                romItems = snap.romItems,
                platforms = snap.platforms,
                installedPackages = snap.installedPackages,
                visibleItems = visible,
                selectedIndex = cur.selectedIndex.coerceIn(0, maxIdx),
                mediaVersion = MediaStore.mediaVersion
            )
        }
    }

    private fun computeVisible(
        allItems: List<AppItem>,
        romItems: List<AppItem>,
        tab: Int,
        showHidden: Boolean,
        favOnly: Boolean,
        collection: String?,
        sortMode: GameSortMode,
        customOrder: Map<String, Int>
    ): List<AppItem> {
        val filtered = LibraryRepository.filterForTab(allItems, romItems, tab, showHidden, favOnly, collection)
        return LibraryRepository.sortItems(filtered, if (tab == 3) GameSortMode.NAME_ASC else sortMode, customOrder)
    }

    private fun recomputeVisibleAsync() {
        viewModelScope.launch(Dispatchers.Default) {
            val customOrder = LauncherDb.get(ctx).getAllMetadata().mapValues { it.value.customOrder }
            _state.update { cur ->
                val vis = computeVisible(cur.allItems, cur.romItems, cur.selectedTab, cur.showHidden, cur.favoritesOnly, cur.activeCollection, cur.sortMode, customOrder)
                val maxIdx = (vis.size - 1).coerceAtLeast(0)
                cur.copy(visibleItems = vis, selectedIndex = cur.selectedIndex.coerceIn(0, maxIdx), mediaVersion = MediaStore.mediaVersion)
            }
        }
    }

    /** Single-item update without reloading the entire library! */
    fun refreshSingleItem(appId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val meta = LauncherDb.get(ctx).getMetadata(appId)
            val newCover = MediaStore.getCoverFile(ctx, appId)?.absolutePath
            fun patch(list: List<AppItem>): List<AppItem> = list.map { it ->
                if (it.id != appId) it else it.copy(
                    label = meta.customTitle ?: it.label,
                    coverPath = newCover,
                    isFavorite = meta.isFavorite,
                    isHidden = meta.isHidden,
                    collection = meta.collection,
                    year = meta.year,
                    genre = meta.genre,
                    developer = meta.developer,
                    synopsis = meta.synopsis,
                    emulatorOverride = meta.emulatorOverride,
                    retroArchCore = meta.retroArchCore,
                    playSeconds = meta.playSeconds,
                    playCount = meta.playCount,
                    lastPlayedAt = meta.lastPlayedAt
                )
            }
            _state.update { cur ->
                val nextAll = patch(cur.allItems)
                val nextRoms = patch(cur.romItems)
                cur.copy(
                    allItems = nextAll,
                    romItems = nextRoms,
                    platforms = LibraryRepository.buildPlatformSummaries(nextRoms),
                    mediaVersion = MediaStore.mediaVersion
                )
            }
            recomputeVisibleAsync()
        }
    }

    // --- Navigation & Selection ---
    fun selectTab(tab: Int) {
        val clamped = tab.coerceIn(0, 3)
        if (_state.value.selectedTab == clamped) return
        SoundEffectManager.playTabSwitch()
        _state.update { it.copy(selectedTab = clamped, selectedIndex = 0, isReorderMode = false, focusArea = FocusArea.CAROUSEL) }
        recomputeVisibleAsync()
    }

    fun setFocusArea(area: FocusArea) = _state.update { it.copy(focusArea = area) }
    fun setTopBarIndex(idx: Int) = _state.update { it.copy(topBarIndex = idx) }
    fun setDockIndex(idx: Int) = _state.update { it.copy(dockIndex = idx.coerceIn(0, 9)) }
    fun selectInterface(iface: LauncherInterface, closePicker: Boolean = false) {
        PrefsStore.setLauncherInterface(ctx, iface)
        PrefsStore.setInterfaceChosen(ctx, true)
        _state.update { cur ->
            cur.copy(
                launcherInterface = iface,
                focusArea = FocusArea.CAROUSEL,
                overlay = if (closePicker) Overlay.None else cur.overlay
            )
        }
    }
    fun executeSwitchDockAction(idx: Int) {
        when (idx) {
            0 -> selectTab(0)
            1 -> selectTab(1)
            2 -> selectTab(2)
            3 -> setOverlay(Overlay.Stores)
            4 -> selectTab(3)
            5 -> openOrPickFileManager()
            6 -> setOverlay(Overlay.AddGame)
            7 -> setOverlay(Overlay.Search)
            8 -> setOverlay(Overlay.StartMenu(0))
            9 -> setOverlay(Overlay.QuickAccess)
        }
    }
    fun setSelectedIndex(idx: Int, fastRepeat: Boolean = false) = _state.update { it.copy(selectedIndex = idx, isFastRepeating = fastRepeat, focusArea = FocusArea.CAROUSEL) }
    fun setOverlay(overlay: Overlay) {
        if (overlay != Overlay.None) ThemeMusicManager.pauseTheme()
        _state.update { it.copy(overlay = overlay, isReorderMode = false) }
    }
    fun closeOverlay() = _state.update { it.copy(overlay = Overlay.None) }
    fun setReorderMode(active: Boolean) = _state.update { it.copy(isReorderMode = active) }
    fun consumeToast() = _state.update { it.copy(toastMessage = null) }
    fun showToast(msg: String) = _state.update { it.copy(toastMessage = msg) }

    fun jumpToLetter(letter: Char) {
        val list = _state.value.visibleItems
        val idx = list.indexOfFirst { it.label.startsWith(letter, ignoreCase = true) }
        if (idx >= 0) {
            setSelectedIndex(idx)
            SoundEffectManager.playConfirm()
        } else {
            showToast("Nenhum item iniciando com '$letter'")
        }
    }

    fun swapSelectedItem(delta: Int) {
        val cur = _state.value
        val items = cur.visibleItems
        val from = cur.selectedIndex
        val to = from + delta
        if (from !in items.indices || to !in items.indices) return
        val mutable = items.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        // Automatically switch to CUSTOM sort so manual order persists across restarts!
        PrefsStore.setSortMode(ctx, GameSortMode.CUSTOM)
        viewModelScope.launch(Dispatchers.IO) {
            LauncherDb.get(ctx).saveCustomOrder(mutable.map { it.id })
        }
        SoundEffectManager.playNavMove()
        _state.update { it.copy(visibleItems = mutable, selectedIndex = to, sortMode = GameSortMode.CUSTOM) }
    }

    // --- Filters ---
    fun toggleFavoritesFilter() {
        _state.update { it.copy(favoritesOnly = !it.favoritesOnly, selectedIndex = 0) }
        recomputeVisibleAsync()
    }

    fun selectCollectionFilter(name: String?) {
        _state.update { it.copy(activeCollection = name, selectedIndex = 0) }
        recomputeVisibleAsync()
    }

    // --- Launch Flow & Real Playtime Session Tracking ---
    fun requestLaunch(item: AppItem, overridePath: String? = null) {
        // Multi-disc game without chosen disc -> show DiscPicker!
        if (overridePath == null && item.discPaths.size > 1) {
            setOverlay(Overlay.DiscPicker(item))
            return
        }
        // Emulator clicked in Emuladores tab -> open its ROM browser if it has ROMs!
        if (_state.value.selectedTab == 2 && item.category == AppCategory.EMULADORES && overridePath == null && _state.value.overlay == Overlay.None) {
            val emuRoms = _state.value.romItems.filter { it.packageName == item.packageName || it.emulatorOverride == item.packageName }
            if (emuRoms.isNotEmpty()) {
                SoundEffectManager.playMenuOpen()
                setOverlay(Overlay.PlatformGames(title = item.label, emulatorPackage = item.packageName))
                return
            }
        }

        ThemeMusicManager.stopTheme()
        SoundEffectManager.playGameLaunch()
        pendingLaunchItem = item
        pendingLaunchPath = overridePath

        viewModelScope.launch {
            val introFile = IntroManager.resolveIntroFile(ctx, item)
            if (introFile != null) {
                _state.update { it.copy(activeIntroFile = introFile, overlay = Overlay.None) }
            } else {
                executeActualLaunch(item, overridePath)
            }
        }
    }

    fun onIntroFinished() {
        val item = pendingLaunchItem
        val path = pendingLaunchPath
        _state.update { it.copy(activeIntroFile = null) }
        if (item != null) executeActualLaunch(item, path)
    }

    fun launchEmulatorDirect(item: AppItem) {
        ThemeMusicManager.stopTheme()
        SoundEffectManager.playGameLaunch()
        executeActualLaunch(item, null)
    }

    private fun executeActualLaunch(item: AppItem, overridePath: String?) {
        val trans = _state.value.launchTransition
        val fadeFirst = trans == LaunchTransitionType.FADE
        if (fadeFirst) _state.update { it.copy(isLaunchingFade = true) }

        launchFadeJob?.cancel()
        launchFadeJob = viewModelScope.launch {
            if (fadeFirst) delay(150)
            val opts = when (trans) {
                LaunchTransitionType.ZOOM -> runCatching {
                    ActivityOptions.makeCustomAnimation(ctx, android.R.anim.fade_in, android.R.anim.fade_out).toBundle()
                }.getOrNull()
                else -> null
            }

            val ok = when (item.itemType) {
                ItemType.ROM -> Emulators.launchRom(ctx, item, opts, overridePath)
                ItemType.CLOUD -> CloudGameManager.launchCloudUrl(ctx, item.cloudUrl)
                ItemType.SHORTCUT -> {
                    val rec = withContext(Dispatchers.IO) { ShortcutManager.getPinnedShortcuts(ctx).firstOrNull { it.compositeId == item.id } }
                    rec != null && ShortcutManager.launchShortcut(ctx, rec)
                }
                ItemType.APP -> launchAndroidApp(item, opts)
            }

            if (ok) {
                activeSessionAppId = item.id
                activeSessionStartMs = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    LauncherDb.get(ctx).updateMetadata(item.id) {
                        it.copy(playCount = it.playCount + 1, lastPlayedAt = activeSessionStartMs)
                    }
                }
                // Safety fallback: clear fade if OS didn't background launcher within 1.5s
                delay(1500)
                _state.update { it.copy(isLaunchingFade = false) }
            } else {
                // Immediately roll back fade so launcher NEVER soft-locks on black screen!
                _state.update { it.copy(isLaunchingFade = false, toastMessage = "Não foi possível iniciar \"${item.label}\"") }
            }
        }
    }

    private fun launchAndroidApp(item: AppItem, opts: android.os.Bundle?): Boolean = runCatching {
        val intent = if (!item.activityName.isNullOrBlank()) {
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(item.packageName, item.activityName))
        } else {
            ctx.packageManager.getLaunchIntentForPackage(item.packageName)
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        if (opts != null) ctx.startActivity(intent, opts) else ctx.startActivity(intent)
        true
    }.getOrDefault(false)

    /** Records real elapsed play duration when returning from a launched game/app! */
    fun onActivityResumed() {
        launchFadeJob?.cancel()
        _state.update { it.copy(isLaunchingFade = false) }
        if (pendingUninstallPkg != null) {
            pendingUninstallPkg = null
            requestReload(immediate = true)
        }
        val appId = activeSessionAppId ?: return
        val started = activeSessionStartMs
        activeSessionAppId = null
        activeSessionStartMs = 0L
        val elapsedSec = ((System.currentTimeMillis() - started) / 1000L).coerceIn(0L, 12L * 3600L)
        if (elapsedSec >= 3L) {
            viewModelScope.launch(Dispatchers.IO) {
                LauncherDb.get(ctx).updateMetadata(appId) { it.copy(playSeconds = it.playSeconds + elapsedSec) }
                refreshSingleItem(appId)
            }
        } else {
            refreshSingleItem(appId)
        }
    }

    // --- System Status Updates (fed by MainActivity lifecycle receivers) ---
    fun updateSystemStatus(batteryPct: Int? = null, charging: Boolean? = null, tempC: Float? = null, wifiBars: Int? = null, time: String? = null) {
        _state.update { cur ->
            cur.copy(
                batteryPct = batteryPct ?: cur.batteryPct,
                isCharging = charging ?: cur.isCharging,
                batteryTempC = tempC ?: cur.batteryTempC,
                wifiBars = wifiBars ?: cur.wifiBars,
                currentTime = time ?: cur.currentTime
            )
        }
    }

    fun updateDisplayModes(rates: List<Int>, currentRate: Int) {
        _state.update { it.copy(supportedRefreshRates = rates.ifEmpty { listOf(60) }, currentRefreshRate = currentRate) }
    }

    // --- Settings & Item Actions ---
    fun updatePreference(block: () -> Unit, reloadLibrary: Boolean = false) {
        block()
        var sfx = true
        var music = true
        _state.update { cur ->
            readPrefsSnapshot(cur).also { sfx = it.sfxEnabled; music = it.themeMusicEnabled }
        }
        SoundEffectManager.setEnabled(sfx)
        if (!music) ThemeMusicManager.stopTheme()
        if (reloadLibrary) requestReload() else recomputeVisibleAsync()
    }

    fun toggleFavorite(item: AppItem) {
        viewModelScope.launch(Dispatchers.IO) {
            LauncherDb.get(ctx).updateMetadata(item.id) { it.copy(isFavorite = !it.isFavorite) }
            refreshSingleItem(item.id)
        }
    }

    fun toggleHidden(item: AppItem) {
        viewModelScope.launch(Dispatchers.IO) {
            LauncherDb.get(ctx).updateMetadata(item.id) { it.copy(isHidden = !it.isHidden) }
            refreshSingleItem(item.id)
        }
    }

    fun togglePinToHome(item: AppItem) {
        val pinned = PrefsStore.pinnedHomeIds(ctx).contains(item.id)
        if (item.itemType == ItemType.APP) {
            val inGames = item.category == AppCategory.JOGOS
            PrefsStore.toggleCustomGame(ctx, item.packageName, !inGames)
            PrefsStore.setPinnedHome(ctx, item.id, !inGames)
            showToast(if (inGames) "\"${item.label}\" movido para Apps" else "\"${item.label}\" adicionado à aba Jogos")
        } else {
            PrefsStore.setPinnedHome(ctx, item.id, !pinned)
            showToast(if (pinned) "Removido da aba Jogos" else "\"${item.label}\" adicionado à aba Jogos")
        }
        requestReload(immediate = true)
    }

    fun moveAppToCategory(item: AppItem, target: AppCategory) {
        when (target) {
            AppCategory.JOGOS -> {
                PrefsStore.toggleCustomEmulator(ctx, item.packageName, false)
                PrefsStore.toggleCustomGame(ctx, item.packageName, true)
                PrefsStore.setPinnedHome(ctx, item.id, true)
                showToast("\"${item.label}\" movido para Jogos")
            }
            AppCategory.EMULADORES -> {
                PrefsStore.toggleCustomGame(ctx, item.packageName, false)
                PrefsStore.setPinnedHome(ctx, item.id, false)
                PrefsStore.toggleCustomEmulator(ctx, item.packageName, true)
                showToast("\"${item.label}\" movido para Emuladores")
            }
            AppCategory.APPS -> {
                PrefsStore.toggleCustomGame(ctx, item.packageName, false)
                PrefsStore.toggleCustomEmulator(ctx, item.packageName, false)
                PrefsStore.setPinnedHome(ctx, item.id, false)
                showToast("\"${item.label}\" movido para Apps")
            }
        }
        requestReload(immediate = true)
    }

    fun saveCustomEmulatorProfile(profile: CustomEmulatorProfile) {
        PrefsStore.saveCustomEmulatorProfile(ctx, profile)
        showToast("Emulador \"${profile.name}\" configurado")
        requestReload(immediate = true)
    }

    fun toggleStorePackage(pkg: String) {
        val cur = pkg.lowercase() in PrefsStore.storePackages(ctx)
        PrefsStore.toggleStorePackage(ctx, pkg, !cur)
        _state.update { it.copy(storePackages = PrefsStore.storePackages(ctx)) }
    }

    fun setFileManagerPackage(pkg: String) {
        PrefsStore.setFileManagerPackage(ctx, pkg)
        _state.update { it.copy(fileManagerPackage = pkg) }
    }

    fun openOrPickFileManager() {
        val saved = PrefsStore.fileManagerPackage(ctx)
        val app = saved?.let { p -> _state.value.allItems.firstOrNull { it.packageName.equals(p, true) } }
        if (app != null) requestLaunch(app) else setOverlay(Overlay.FileManagerPicker)
    }

    fun removeCloudOrShortcut(item: AppItem) {
        when (item.itemType) {
            ItemType.SHORTCUT -> ShortcutManager.removePinnedShortcut(ctx, item.id)
            ItemType.CLOUD -> CloudGameManager.removeCloudGame(ctx, item.id)
            else -> PrefsStore.setPinnedHome(ctx, item.id, false)
        }
        requestReload(immediate = true)
    }

    fun saveGameMetadata(itemId: String, title: String?, synopsis: String?, genre: String?, year: Int?, collection: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            LauncherDb.get(ctx).updateMetadata(itemId) {
                it.copy(
                    customTitle = title?.trim()?.takeIf { s -> s.isNotBlank() },
                    synopsis = synopsis?.trim()?.takeIf { s -> s.isNotBlank() },
                    genre = genre?.trim()?.takeIf { s -> s.isNotBlank() },
                    year = year,
                    collection = collection?.trim()?.takeIf { s -> s.isNotBlank() }
                )
            }
            refreshSingleItem(itemId)
        }
    }

    fun saveEmulatorOverride(itemId: String, emulatorPkg: String?, retroArchCore: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            LauncherDb.get(ctx).updateMetadata(itemId) {
                it.copy(emulatorOverride = emulatorPkg, retroArchCore = retroArchCore)
            }
            refreshSingleItem(itemId)
        }
    }

    fun addRomFolder(uri: Uri, name: String) {
        PrefsStore.addRomFolder(ctx, RomFolderEntry(uri.toString(), name))
        _state.update { it.copy(romFolders = PrefsStore.romFolders(ctx)) }
        requestReload(immediate = true)
    }

    fun removeRomFolder(uri: String) {
        PrefsStore.removeRomFolder(ctx, uri)
        _state.update { it.copy(romFolders = PrefsStore.romFolders(ctx)) }
        requestReload(immediate = true)
    }

    fun addCloudGame(label: String, url: String, service: String = "Cloud") {
        if (CloudGameManager.addCloudGame(ctx, label, url, service)) {
            showToast("\"$label\" adicionado")
            requestReload(immediate = true)
        } else {
            showToast("URL inválida (somente HTTPS)")
        }
    }

    fun deleteAllMetadataForItem(itemId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            MediaStore.deleteAllForApp(ctx, itemId)
            refreshSingleItem(itemId)
            showToast("Metadados removidos")
        }
    }

    fun clearAllLibraryMetadata() {
        viewModelScope.launch {
            MediaStore.clearAllMetadata(ctx)
            showToast("Todos os metadados foram limpos")
            requestReload(immediate = true)
        }
    }

    fun startBatchScrape(items: List<AppItem>, missingOnly: Boolean) {
        batchScrapeJob?.cancel()
        batchScrapeJob = viewModelScope.launch {
            Scrapers.batchScrapeFlow(ctx, items, missingOnly).collect { prog ->
                _state.update { it.copy(batchScrape = prog, mediaVersion = MediaStore.mediaVersion) }
            }
            requestReload(immediate = true)
        }
    }

    fun cancelBatchScrape() {
        batchScrapeJob?.cancel()
        _state.update { it.copy(batchScrape = BatchScrapeProgress()) }
        requestReload()
    }

    fun importLocalMetadata() {
        viewModelScope.launch {
            val count = Scrapers.importLocalMetadataFromRomFolders(ctx, _state.value.romItems)
            showToast(if (count > 0) "$count jogos importados de gamelist/Pegasus" else "Nenhum gamelist.xml/metadata.pegasus.txt encontrado")
            if (count > 0) requestReload(immediate = true)
        }
    }

    fun organizeRomFolders() {
        viewModelScope.launch(Dispatchers.IO) {
            var movedTotal = 0; var skippedTotal = 0
            for (f in PrefsStore.romFolders(ctx)) {
                val dir = Emulators.resolvePhysicalDir(f.uri) ?: continue
                val moves = Emulators.planRomOrganization(dir)
                val (m, s) = Emulators.executeRomOrganization(moves)
                movedTotal += m; skippedTotal += s
            }
            showToast("ROMs organizadas: $movedTotal movidas, $skippedTotal ignoradas")
            if (movedTotal > 0) requestReload(immediate = true)
        }
    }

    fun checkForUpdates() {
        _state.update { it.copy(updateState = UpdateCheckState.Checking) }
        viewModelScope.launch {
            val res = UpdateManager.checkForUpdates(ctx)
            _state.update {
                it.copy(
                    updateState = res.fold(
                        onSuccess = { info -> UpdateCheckState.Success(info) },
                        onFailure = { err -> UpdateCheckState.Error(err.message ?: "Erro de rede") }
                    )
                )
            }
        }
    }

    fun openAndroidAppInfo(packageName: String) {
        runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun requestUninstall(packageName: String) {
        val isSystemOnly = runCatching {
            val ai = ctx.packageManager.getApplicationInfo(packageName, 0)
            (ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (ai.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        }.getOrDefault(false)
        if (isSystemOnly) {
            showToast("App do sistema — abrindo Informações do App")
            openAndroidAppInfo(packageName)
            return
        }
        pendingUninstallPkg = packageName
        val uri = Uri.parse("package:$packageName")
        val ok = runCatching {
            ctx.startActivity(Intent(Intent.ACTION_DELETE, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess || runCatching {
            @Suppress("DEPRECATION")
            ctx.startActivity(Intent(Intent.ACTION_UNINSTALL_PACKAGE, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!ok) {
            showToast("Abrindo Informações do App para desinstalar")
            openAndroidAppInfo(packageName)
        }
    }

    fun openSystemSettings(action: String = Settings.ACTION_SETTINGS) {
        runCatching { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
