package com.decklauncher.shortcut

import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.decklauncher.R
import com.decklauncher.data.ShortcutManager
import com.decklauncher.ui.dialogs.ConfirmActionDialog
import com.decklauncher.ui.theme.DeckLauncherTheme
import kotlinx.coroutines.launch

class ConfirmPinShortcutActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val la = getSystemService(LauncherApps::class.java)
            val req = la?.getPinItemRequest(intent)
            if (req != null && req.isValid && req.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                val info = req.shortcutInfo
                val label = info?.shortLabel?.toString() ?: info?.longLabel?.toString() ?: "Atalho"
                val pkg = info?.`package` ?: "App"

                setContent {
                    DeckLauncherTheme {
                        ConfirmActionDialog(
                            title = getString(R.string.shortcut_pin_title),
                            message = getString(R.string.shortcut_pin_msg, label, pkg),
                            confirmLabel = getString(R.string.action_add),
                            isDestructive = false,
                            onConfirm = {
                                lifecycleScope.launch {
                                    val ok = runCatching {
                                        req.accept()
                                        if (info != null) ShortcutManager.savePinnedShortcut(this@ConfirmPinShortcutActivity, info, label)
                                        true
                                    }.getOrDefault(false)
                                    val msg = if (ok) getString(R.string.shortcut_pin_ok, label) else getString(R.string.shortcut_pin_fail)
                                    Toast.makeText(this@ConfirmPinShortcutActivity, msg, Toast.LENGTH_SHORT).show()
                                    finish()
                                }
                            },
                            onDismiss = { finish() }
                        )
                    }
                }
                return
            }
        }
        Toast.makeText(this, getString(R.string.shortcut_invalid), Toast.LENGTH_SHORT).show()
        finish()
    }
}
