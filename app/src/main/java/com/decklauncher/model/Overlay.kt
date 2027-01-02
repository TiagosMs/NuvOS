package com.decklauncher.model

sealed interface Overlay {
    data object None : Overlay
    data object Wizard : Overlay
    data object InterfacePicker : Overlay
    data class StartMenu(val initialTab: Int = 0) : Overlay
    data object QuickAccess : Overlay
    data class GameHub(val item: AppItem) : Overlay
    data class ItemMenu(val item: AppItem) : Overlay
    data class PlatformGames(
        val title: String,
        val systemId: String? = null,
        val emulatorPackage: String? = null
    ) : Overlay
    data object Search : Overlay
    data object Stores : Overlay
    data object FileManagerPicker : Overlay
    data class MediaPicker(val item: AppItem, val slot: MediaSlot) : Overlay
    data class GameMetadataEditor(val item: AppItem) : Overlay
    data object AddGame : Overlay
    data class EmulatorOverride(val item: AppItem) : Overlay
    data class IntroPicker(val item: AppItem) : Overlay
    data class DiscPicker(val item: AppItem) : Overlay
    data object AvatarPicker : Overlay
    data object CustomEmulators : Overlay
    data class ConfigureEmulator(val packageName: String, val label: String) : Overlay
    data object RomFolders : Overlay
    data object CollectionsManager : Overlay
    data object BackupRestore : Overlay
    data class BatchScrape(val items: List<AppItem>, val missingOnly: Boolean = true) : Overlay
    data class TextInput(
        val title: String,
        val hint: String,
        val initial: String = "",
        val secret: Boolean = false,
        val onSave: (String) -> Unit
    ) : Overlay
    data class Confirm(
        val title: String,
        val message: String,
        val confirmLabel: String,
        val isDestructive: Boolean = false,
        val onConfirm: () -> Unit
    ) : Overlay
}
