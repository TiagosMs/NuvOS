package com.decklauncher

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.*
import android.net.*
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import coil.imageLoader
import com.decklauncher.data.*
import com.decklauncher.model.*
import com.decklauncher.ui.DeckHomeScreen
import com.decklauncher.ui.Switch2HomeScreen
import com.decklauncher.ui.components.topBarButtonCount
import com.decklauncher.ui.dialogs.*
import com.decklauncher.ui.theme.DeckLauncherTheme
import com.decklauncher.ui.wizard.SetupWizardScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private val vm: LauncherViewModel by viewModels()

    // Input state
    private var joyRepeatJob: Job? = null
    private var longPressJob: Job? = null
    private var longPressConsumed = false
    private var ignoreNextConfirmUp = false
    private var confirmDownOnHome = false
    private var activeAxisDir = 0
    private var lastMotionTime = 0L

    private var pendingLocalMediaTarget: Pair<String, MediaSlot>? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            vm.requestReload()
        }
    }

    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            vm.updateSystemStatus(time = currentClockString())
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent ?: return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
            val pct = if (level >= 0) (level * 100 / scale).coerceIn(0, 100) else 100
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            vm.updateSystemStatus(batteryPct = pct, charging = charging, tempC = temp)
        }
    }

    // SAF & Document Pickers
    private val romFolderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = DocumentFile.fromTreeUri(this, uri)?.name ?: uri.lastPathSegment ?: "ROMs"
            vm.addRomFolder(uri, name)
            vm.showToast("Pasta \"$name\" adicionada")
        }
    }

    private val wallpaperPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) lifecycleScope.launch {
            val ok = MediaStore.saveWallpaperFromUri(this@MainActivity, uri)
            if (ok) {
                vm.updatePreference({ PrefsStore.setBackgroundMode(this@MainActivity, BackgroundMode.WALLPAPER) })
                vm.showToast("Papel de parede atualizado")
            }
        }
    }

    private val avatarPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) lifecycleScope.launch {
            if (MediaStore.saveAvatarFromUri(this@MainActivity, uri)) {
                vm.updatePreference({})
                vm.showToast("Avatar atualizado")
            }
        }
    }

    private val localMediaPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val target = pendingLocalMediaTarget
        pendingLocalMediaTarget = null
        if (uri != null && target != null) lifecycleScope.launch {
            val saved = MediaStore.importLocalUri(this@MainActivity, target.first, uri, target.second)
            if (saved != null) {
                vm.refreshSingleItem(target.first)
                vm.closeOverlay()
                vm.showToast("${target.second.label} importada da galeria")
            } else {
                vm.showToast("Falha ao importar imagem")
            }
        }
    }

    private val backupExportPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) lifecycleScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                val json = PrefsStore.exportBackupJson(this@MainActivity)
                contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                true
            }.getOrDefault(false)
            vm.showToast(if (ok) "Backup exportado com sucesso" else "Falha ao exportar backup")
        }
    }

    private val backupImportPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@runCatching false
                PrefsStore.importBackupJson(this@MainActivity, text)
            }.getOrDefault(false)
            withContext(Dispatchers.Main) {
                if (ok) {
                    vm.updatePreference({}, reloadLibrary = true)
                    vm.closeOverlay()
                    vm.showToast("Backup restaurado com sucesso")
                } else {
                    vm.showToast("Arquivo de backup inválido")
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupImmersiveWindow()
        applyDisplayRefreshRate(PrefsStore.preferredHz(this))

        setContent {
            val ui by vm.state.collectAsState()

            LaunchedEffect(ui.toastMessage) {
                ui.toastMessage?.let { msg ->
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    vm.consumeToast()
                }
            }

            DeckLauncherTheme(accentColor = Color(ui.accentColorLong), glyphStyle = ui.glyphStyle) {
                if (ui.overlay is Overlay.Wizard) {
                    SetupWizardScreen(
                        ui = ui,
                        vm = vm,
                        onPickRomFolder = { romFolderPicker.launch(null) },
                        onOpenStoragePermission = { openAllFilesPermission() },
                        onOpenHomeRoleSettings = { openDefaultLauncherSettings() },
                        onFinish = { vm.closeOverlay() }
                    )
                } else {
                    val onSelectHz: (Int) -> Unit = { hz ->
                        vm.updatePreference({ PrefsStore.setPreferredHz(this@MainActivity, hz) })
                        applyDisplayRefreshRate(hz)
                    }
                    if (ui.launcherInterface == LauncherInterface.NUVOS) {
                        DeckHomeScreen(ui = ui, vm = vm, onSelectHz = onSelectHz)
                    } else {
                        Switch2HomeScreen(ui = ui, vm = vm, onSelectHz = onSelectHz)
                    }
                    RenderOverlay(ui, vm)
                }
            }
        }
    }

    @Composable
    private fun RenderOverlay(ui: LauncherUiState, vm: LauncherViewModel) {
        when (val ov = ui.overlay) {
            Overlay.None, Overlay.Wizard, is Overlay.GameHub, Overlay.QuickAccess -> Unit
            Overlay.InterfacePicker -> InterfacePickerDialog(ui, vm, vm::closeOverlay)
            is Overlay.StartMenu -> StartMenuDialog(
                initialTab = ov.initialTab,
                ui = ui,
                vm = vm,
                onPickWallpaper = { wallpaperPicker.launch("image/*") },
                onOpenHomeRoleSettings = { openDefaultLauncherSettings() },
                onOpenUsageStatsSettings = { vm.openSystemSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS) },
                onOpenStoragePermission = { openAllFilesPermission() },
                onDismiss = vm::closeOverlay
            )
            is Overlay.ItemMenu -> ItemMenuDialog(ov.item, ui, vm, vm::closeOverlay)
            is Overlay.PlatformGames -> PlatformGamesDialog(ov.title, ov.systemId, ov.emulatorPackage, ui, vm, vm::closeOverlay)
            Overlay.Search -> GlobalSearchDialog(ui, vm, vm::closeOverlay)
            Overlay.Stores -> StoresDialog(ui, vm, vm::closeOverlay)
            Overlay.FileManagerPicker -> FileManagerPickerDialog(ui, vm, vm::closeOverlay)
            is Overlay.MediaPicker -> MediaPickerDialog(
                item = ov.item,
                slot = ov.slot,
                defaultProvider = ui.artworkProvider,
                onPickLocalGallery = {
                    pendingLocalMediaTarget = ov.item.id to ov.slot
                    localMediaPicker.launch("image/*")
                },
                vm = vm,
                onDismiss = vm::closeOverlay
            )
            is Overlay.GameMetadataEditor -> GameMetadataDialog(ov.item, ui, vm, vm::closeOverlay)
            Overlay.AddGame -> AddGameDialog(ui, vm, vm::closeOverlay)
            is Overlay.EmulatorOverride -> EmulatorOverrideDialog(ov.item, ui, vm, vm::closeOverlay)
            is Overlay.BatchScrape -> BatchScrapeDialog(ov.items, ov.missingOnly, ui, vm, vm::closeOverlay)
            Overlay.AvatarPicker -> AvatarPickerDialog(ui, vm, onPickGalleryAvatar = { avatarPicker.launch("image/*") }, onDismiss = vm::closeOverlay)
            is Overlay.IntroPicker -> IntroPickerDialog(ov.item, vm::closeOverlay)
            is Overlay.DiscPicker -> DiscPickerDialog(ov.item, vm, vm::closeOverlay)
            Overlay.RomFolders -> RomFoldersDialog(ui, vm, onPickRomFolder = { romFolderPicker.launch(null) }, onDismiss = vm::closeOverlay)
            Overlay.CustomEmulators -> CustomEmulatorsDialog(ui, vm, vm::closeOverlay)
            is Overlay.ConfigureEmulator -> ConfigureEmulatorDialog(ov.packageName, ov.label, vm, vm::closeOverlay)
            Overlay.CollectionsManager -> CollectionsDialog(ui, vm, vm::closeOverlay)
            Overlay.BackupRestore -> BackupRestoreDialog(
                onExportBackup = { backupExportPicker.launch("nuvos-backup.json") },
                onImportBackup = { backupImportPicker.launch(arrayOf("application/json", "*/*")) },
                onDismiss = vm::closeOverlay
            )
            is Overlay.TextInput -> TextInputModal(ov.title, ov.hint, ov.initial, ov.secret, ov.onSave, vm::closeOverlay)
            is Overlay.Confirm -> ConfirmActionDialog(ov.title, ov.message, ov.confirmLabel, ov.isDestructive, ov.onConfirm, vm::closeOverlay)
        }
    }

    // --- Lifecycle: Receivers STRICTLY inside onStart / onStop ---
    override fun onStart() {
        super.onStart()
        vm.updateSystemStatus(time = currentClockString())
        registerSafe(timeReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        })
        registerSafe(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        registerSafe(packageReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        registerNetworkMonitor()
    }

    override fun onResume() {
        super.onResume()
        setupImmersiveWindow()
        vm.onActivityResumed()
        if (vm.state.value.overlay is Overlay.Wizard) vm.requestReload(immediate = true)
    }

    override fun onPause() {
        super.onPause()
        ThemeMusicManager.pauseTheme()
    }

    override fun onStop() {
        super.onStop()
        joyRepeatJob?.cancel(); joyRepeatJob = null
        longPressJob?.cancel(); longPressJob = null
        activeAxisDir = 0
        ThemeMusicManager.stopTheme()
        runCatching { unregisterReceiver(timeReceiver) }
        runCatching { unregisterReceiver(batteryReceiver) }
        runCatching { unregisterReceiver(packageReceiver) }
        unregisterNetworkMonitor()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) SoundEffectManager.release()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            MediaStore.trimAllMemory()
            imageLoader.memoryCache?.clear()
        }
    }

    private fun registerSafe(receiver: BroadcastReceiver, filter: IntentFilter) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(receiver, filter)
        }
    }

    private fun registerNetworkMonitor() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val bars = if (!hasInternet) 0 else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val dbm = caps.signalStrength
                    when {
                        dbm == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED -> 4
                        dbm >= -55 -> 4
                        dbm >= -67 -> 3
                        dbm >= -78 -> 2
                        else -> 1
                    }
                } else 4
                vm.updateSystemStatus(wifiBars = bars)
            }
            override fun onLost(network: Network) {
                vm.updateSystemStatus(wifiBars = 0)
            }
        }
        networkCallback = cb
        runCatching { cm.registerDefaultNetworkCallback(cb) }
    }

    private fun unregisterNetworkMonitor() {
        val cb = networkCallback ?: return
        networkCallback = null
        runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
    }

    // --- Real Refresh Rate Switching via Display.Mode ---
    private fun applyDisplayRefreshRate(preferredHz: Int) {
        val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        val modes = disp?.supportedModes?.toList().orEmpty()
        if (modes.isEmpty()) return
        val curW = disp?.mode?.physicalWidth ?: modes.first().physicalWidth
        val curH = disp?.mode?.physicalHeight ?: modes.first().physicalHeight
        val matching = modes.filter { it.physicalWidth == curW && it.physicalHeight == curH }.ifEmpty { modes }
        val rates = matching.map { it.refreshRate.toInt() }.distinct().sorted()
        val chosen = if (preferredHz > 0) {
            matching.minByOrNull { abs(it.refreshRate - preferredHz) }
        } else {
            matching.maxByOrNull { it.refreshRate }
        } ?: return
        val lp = window.attributes
        lp.preferredDisplayModeId = chosen.modeId
        window.attributes = lp
        vm.updateDisplayModes(rates, chosen.refreshRate.toInt())
    }

    private fun setupImmersiveWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun openDefaultLauncherSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                runCatching { startActivity(rm.createRequestRoleIntent(RoleManager.ROLE_HOME)); return }
            }
        }
        vm.openSystemSettings(Settings.ACTION_HOME_SETTINGS)
    }

    private fun openAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
                return
            }
        }
        vm.openSystemSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }

    private fun currentClockString(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    // --- Gamepad & Keyboard Handling (Zero Focus Traps, Fixed Reorder ACTION_UP Bug) ---
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val ui = vm.state.value
        val code = event.keyCode

        // 1. Intro video skip
        if (ui.activeIntroFile != null) {
            if (event.action == KeyEvent.ACTION_DOWN && (code == KeyEvent.KEYCODE_BUTTON_START || code == KeyEvent.KEYCODE_BUTTON_SELECT || GlyphMapper.isBackKey(code, ui.glyphStyle))) {
                vm.onIntroFinished()
                return true
            }
            return true
        }

        // 2. Any overlay open (Wizard, StartMenu, Dialogs, GameHub, QuickAccess) -> route directly via OverlayInputBus!
        if (ui.overlay != Overlay.None) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                val handled = OverlayInputBus.handler?.invoke(code) == true
                if (handled) {
                    if (GlyphMapper.isConfirmKey(code, ui.glyphStyle)) {
                        confirmDownOnHome = false
                        ignoreNextConfirmUp = true
                    }
                    return true
                }
            }
            return super.dispatchKeyEvent(event)
        }

        // 3. Reorder mode: intercept confirm/back cleanly so ACTION_UP never launches the game!
        if (ui.isReorderMode) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                when {
                    code == KeyEvent.KEYCODE_DPAD_LEFT -> { vm.swapSelectedItem(-1); return true }
                    code == KeyEvent.KEYCODE_DPAD_RIGHT -> { vm.swapSelectedItem(1); return true }
                    GlyphMapper.isConfirmKey(code, ui.glyphStyle) || GlyphMapper.isBackKey(code, ui.glyphStyle) -> {
                        ignoreNextConfirmUp = true
                        vm.setReorderMode(false)
                        SoundEffectManager.playConfirm()
                        return true
                    }
                }
            }
            return true
        }

        // 4. Confirm key with hold-to-reorder (strictly requires matching ACTION_DOWN on Home!)
        if (GlyphMapper.isConfirmKey(code, ui.glyphStyle)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                longPressConsumed = false
                confirmDownOnHome = true
                if (ui.focusArea == FocusArea.CAROUSEL && ui.selectedTab == 0 && ui.visibleItems.isNotEmpty()) {
                    longPressJob?.cancel()
                    longPressJob = lifecycleScope.launch {
                        delay(520)
                        longPressConsumed = true
                        vm.setReorderMode(true)
                        SoundEffectManager.playMenuOpen()
                    }
                }
                return true
            }
            if (event.action == KeyEvent.ACTION_UP) {
                longPressJob?.cancel(); longPressJob = null
                val hadDown = confirmDownOnHome
                confirmDownOnHome = false
                if (ignoreNextConfirmUp || !hadDown) { ignoreNextConfirmUp = false; return true }
                if (longPressConsumed) { longPressConsumed = false; return true }
                handleConfirm(ui)
                return true
            }
            return true
        }

        if (event.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event)

        val isSwitch2 = ui.launcherInterface != LauncherInterface.NUVOS
        return when {
            code == KeyEvent.KEYCODE_DPAD_LEFT -> { moveHorizontal(ui, -1, event.repeatCount > 0); true }
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> { moveHorizontal(ui, 1, event.repeatCount > 0); true }
            code == KeyEvent.KEYCODE_DPAD_UP -> {
                when (ui.focusArea) {
                    FocusArea.BOTTOM_DOCK -> { vm.setFocusArea(FocusArea.CAROUSEL); SoundEffectManager.playNavMove() }
                    FocusArea.CAROUSEL -> {
                        if (ui.selectedTab == 3 && ui.selectedIndex >= vm.appsGridCols) {
                            vm.setSelectedIndex(ui.selectedIndex - vm.appsGridCols, event.repeatCount > 0)
                        } else {
                            vm.setFocusArea(FocusArea.TOP_BAR)
                            vm.setTopBarIndex(if (isSwitch2) 0 else ui.topBarIndex.coerceIn(0, topBarButtonCount(ui.selectedTab) - 1))
                        }
                        SoundEffectManager.playNavMove()
                    }
                    FocusArea.TOP_BAR -> Unit
                }
                true
            }
            code == KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (ui.focusArea == FocusArea.TOP_BAR) {
                    vm.setFocusArea(FocusArea.CAROUSEL)
                    SoundEffectManager.playNavMove()
                } else if (ui.focusArea == FocusArea.CAROUSEL && ui.selectedTab == 3) {
                    val next = ui.selectedIndex + vm.appsGridCols
                    if (next < ui.visibleItems.size) { vm.setSelectedIndex(next, event.repeatCount > 0); SoundEffectManager.playNavMove() }
                    else if (isSwitch2) { vm.setFocusArea(FocusArea.BOTTOM_DOCK); SoundEffectManager.playNavMove() }
                    else SoundEffectManager.playBoundary()
                } else if (ui.focusArea == FocusArea.CAROUSEL && isSwitch2) {
                    vm.setFocusArea(FocusArea.BOTTOM_DOCK)
                    SoundEffectManager.playNavMove()
                } else if (ui.focusArea == FocusArea.CAROUSEL) {
                    ui.visibleItems.getOrNull(ui.selectedIndex)?.let {
                        SoundEffectManager.playMenuOpen()
                        vm.setOverlay(Overlay.GameHub(it))
                    }
                }
                true
            }
            code == KeyEvent.KEYCODE_BUTTON_L1 -> { vm.selectTab((ui.selectedTab - 1).coerceAtLeast(0)); true }
            code == KeyEvent.KEYCODE_BUTTON_R1 -> { vm.selectTab((ui.selectedTab + 1).coerceAtMost(3)); true }
            code == KeyEvent.KEYCODE_BUTTON_START -> { SoundEffectManager.playMenuOpen(); vm.setOverlay(Overlay.StartMenu(0)); true }
            code == KeyEvent.KEYCODE_BUTTON_THUMBR -> { SoundEffectManager.playMenuOpen(); vm.setOverlay(Overlay.QuickAccess); true }
            code == KeyEvent.KEYCODE_BUTTON_X || code == KeyEvent.KEYCODE_BUTTON_SELECT -> {
                if (!isSwitch2 && ui.focusArea == FocusArea.TOP_BAR && ui.topBarIndex == 1) {
                    SoundEffectManager.playMenuOpen(); vm.setOverlay(Overlay.FileManagerPicker)
                } else ui.visibleItems.getOrNull(ui.selectedIndex)?.let {
                    SoundEffectManager.playMenuOpen()
                    vm.setOverlay(Overlay.ItemMenu(it))
                }
                true
            }
            code == KeyEvent.KEYCODE_BUTTON_Y -> {
                if (isSwitch2 && ui.selectedTab != 3) {
                    ui.visibleItems.getOrNull(ui.selectedIndex)?.let { SoundEffectManager.playMenuOpen(); vm.setOverlay(Overlay.GameHub(it)) }
                } else when (ui.selectedTab) {
                    0 -> { SoundEffectManager.playMenuOpen(); vm.setOverlay(Overlay.AddGame) }
                    1 -> ui.visibleItems.getOrNull(ui.selectedIndex)?.let { SoundEffectManager.playConfirm(); vm.togglePinToHome(it) }
                    2 -> ui.visibleItems.getOrNull(ui.selectedIndex)?.let { SoundEffectManager.playMenuOpen(); vm.setOverlay(Overlay.ConfigureEmulator(it.packageName, it.label)) }
                    3 -> ui.visibleItems.getOrNull(ui.selectedIndex)?.let { app ->
                        SoundEffectManager.playMenuOpen()
                        vm.setOverlay(Overlay.Confirm("Desinstalar?", "Deseja desinstalar \"${app.label}\"?", "Desinstalar", true) {
                            vm.closeOverlay(); vm.requestUninstall(app.packageName)
                        })
                    }
                }
                true
            }
            GlyphMapper.isBackKey(code, ui.glyphStyle) -> {
                if (ui.focusArea != FocusArea.CAROUSEL) { vm.setFocusArea(FocusArea.CAROUSEL); SoundEffectManager.playCancelBack() }
                true
            }
            else -> super.dispatchKeyEvent(event)
        }
    }

    private fun handleConfirm(ui: LauncherUiState) {
        if (ui.focusArea == FocusArea.BOTTOM_DOCK) {
            SoundEffectManager.playConfirm()
            vm.executeSwitchDockAction(ui.dockIndex)
            return
        }
        if (ui.focusArea == FocusArea.TOP_BAR) {
            SoundEffectManager.playConfirm()
            if (ui.launcherInterface != LauncherInterface.NUVOS) { vm.setOverlay(Overlay.AvatarPicker); return }
            val showAdd = ui.selectedTab == 0
            when (ui.topBarIndex) {
                0 -> vm.setOverlay(Overlay.AvatarPicker)
                1 -> vm.openOrPickFileManager()
                2 -> vm.setOverlay(Overlay.Stores)
                3 -> vm.setOverlay(Overlay.Search)
                4 -> vm.setOverlay(if (showAdd) Overlay.AddGame else Overlay.StartMenu(0))
                else -> vm.setOverlay(Overlay.StartMenu(0))
            }
            return
        }
        ui.visibleItems.getOrNull(ui.selectedIndex)?.let { vm.requestLaunch(it) }
    }

    private fun moveHorizontal(ui: LauncherUiState, delta: Int, fastRepeat: Boolean) {
        if (ui.focusArea == FocusArea.BOTTOM_DOCK) {
            val next = (ui.dockIndex + delta).coerceIn(0, 9)
            if (next != ui.dockIndex) { vm.setDockIndex(next); SoundEffectManager.playNavMove() }
            else SoundEffectManager.playBoundary()
            return
        }
        if (ui.focusArea == FocusArea.TOP_BAR) {
            if (ui.launcherInterface != LauncherInterface.NUVOS) return
            val maxIdx = topBarButtonCount(ui.selectedTab) - 1
            val next = (ui.topBarIndex + delta).coerceIn(0, maxIdx)
            if (next != ui.topBarIndex) { vm.setTopBarIndex(next); SoundEffectManager.playNavMove() }
            else SoundEffectManager.playBoundary()
            return
        }
        val size = ui.visibleItems.size
        if (size == 0) return
        val next = (ui.selectedIndex + delta).coerceIn(0, size - 1)
        if (next != ui.selectedIndex) {
            vm.setSelectedIndex(next, fastRepeat)
            SoundEffectManager.playNavMove()
        } else {
            SoundEffectManager.playBoundary()
        }
    }

    // D-Pad Hat Switch (AXIS_HAT_X/Y on Mangmi/Xbox/Switch handhelds!) + Analog Left Stick (AXIS_X/Y)
    @SuppressLint("RestrictedApi")
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val isController = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (event.source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD ||
            (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        if (!isController || event.action != MotionEvent.ACTION_MOVE) return super.onGenericMotionEvent(event)

        val now = SystemClock.uptimeMillis()
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val stickX = event.getAxisValue(MotionEvent.AXIS_X)
        val stickY = event.getAxisValue(MotionEvent.AXIS_Y)

        val dir = when {
            hatX < -0.5f -> KeyEvent.KEYCODE_DPAD_LEFT
            hatX > 0.5f -> KeyEvent.KEYCODE_DPAD_RIGHT
            hatY < -0.5f -> KeyEvent.KEYCODE_DPAD_UP
            hatY > 0.5f -> KeyEvent.KEYCODE_DPAD_DOWN
            stickX < -0.55f -> KeyEvent.KEYCODE_DPAD_LEFT
            stickX > 0.55f -> KeyEvent.KEYCODE_DPAD_RIGHT
            stickY < -0.55f -> KeyEvent.KEYCODE_DPAD_UP
            stickY > 0.55f -> KeyEvent.KEYCODE_DPAD_DOWN
            abs(hatX) < 0.2f && abs(hatY) < 0.2f && abs(stickX) < 0.25f && abs(stickY) < 0.25f -> 0
            else -> activeAxisDir
        }

        if (dir == activeAxisDir) return true
        if (dir != 0 && now - lastMotionTime < 16L) return true
        lastMotionTime = now
        activeAxisDir = dir
        joyRepeatJob?.cancel()
        if (dir != 0) {
            dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, dir))
            joyRepeatJob = lifecycleScope.launch {
                delay(300)
                var rep = 1
                while (activeAxisDir == dir) {
                    dispatchKeyEvent(KeyEvent(now, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, dir, rep++))
                    delay(if (rep > 4) 65 else 115)
                }
            }
        }
        return true
    }
}
