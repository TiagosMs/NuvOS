package com.decklauncher.data

import android.content.Context
import android.content.SharedPreferences

object CustomEmulatorManager {
    private const val PREFS_NAME = "deck_launcher_custom_emulators"
    private const val KEY_CUSTOM_EMULATOR_PKGS = "custom_emulator_packages"
    private const val KEY_REMOVED_EMULATOR_PKGS = "removed_emulator_packages"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getCustomEmulatorPackages(context: Context): Set<String> {
        return getPrefs(context).getStringSet(KEY_CUSTOM_EMULATOR_PKGS, emptySet()) ?: emptySet()
    }

    fun getRemovedEmulatorPackages(context: Context): Set<String> {
        return getPrefs(context).getStringSet(KEY_REMOVED_EMULATOR_PKGS, emptySet()) ?: emptySet()
    }

    fun isCustomEmulator(context: Context, packageName: String): Boolean {
        return getCustomEmulatorPackages(context).contains(packageName.lowercase())
    }

    fun isRemovedEmulator(context: Context, packageName: String): Boolean {
        return getRemovedEmulatorPackages(context).contains(packageName.lowercase())
    }

    fun isEmulator(context: Context, packageName: String, label: String): Boolean {
        val pkg = packageName.lowercase()
        if (isRemovedEmulator(context, pkg)) return false
        if (isCustomEmulator(context, pkg)) return true
        return IntroManager.isEmulator(packageName, label)
    }

    fun addCustomEmulator(context: Context, packageName: String) {
        val pkg = packageName.lowercase()
        val prefs = getPrefs(context)
        val removed = getRemovedEmulatorPackages(context).toMutableSet()
        if (removed.remove(pkg)) {
            prefs.edit().putStringSet(KEY_REMOVED_EMULATOR_PKGS, removed).apply()
        }
        val custom = getCustomEmulatorPackages(context).toMutableSet()
        custom.add(pkg)
        prefs.edit().putStringSet(KEY_CUSTOM_EMULATOR_PKGS, custom).apply()
    }

    fun removeEmulator(context: Context, packageName: String) {
        val pkg = packageName.lowercase()
        val prefs = getPrefs(context)
        val custom = getCustomEmulatorPackages(context).toMutableSet()
        if (custom.remove(pkg)) {
            prefs.edit().putStringSet(KEY_CUSTOM_EMULATOR_PKGS, custom).apply()
        }
        val removed = getRemovedEmulatorPackages(context).toMutableSet()
        removed.add(pkg)
        prefs.edit().putStringSet(KEY_REMOVED_EMULATOR_PKGS, removed).apply()
    }

    fun toggleEmulator(context: Context, packageName: String, label: String): Boolean {
        val currentlyEmulator = isEmulator(context, packageName, label)
        return if (currentlyEmulator) {
            removeEmulator(context, packageName)
            false
        } else {
            addCustomEmulator(context, packageName)
            true
        }
    }
}
