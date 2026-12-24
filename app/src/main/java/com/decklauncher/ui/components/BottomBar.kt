package com.decklauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.decklauncher.R
import com.decklauncher.model.GamepadAction
import com.decklauncher.model.GlyphMapper
import com.decklauncher.ui.theme.BorderSubtle
import com.decklauncher.ui.theme.LocalGlyphStyle
import com.decklauncher.ui.theme.TextPrimary

@Composable
fun BottomBar(
    selectedTab: Int,
    isReorderMode: Boolean,
    hasFocusedItem: Boolean,
    onConfirm: () -> Unit,
    onDetails: () -> Unit,
    onOptions: () -> Unit,
    onAdd: () -> Unit,
    onQuickMenu: () -> Unit,
    onExitReorder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalGlyphStyle.current
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderSubtle))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isReorderMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    PromptItem("◄ ►", stringResource(R.string.action_move), {})
                    PromptItem(GlyphMapper.label(GamepadAction.CONFIRM, style), stringResource(R.string.action_done), onExitReorder)
                    PromptItem(GlyphMapper.label(GamepadAction.BACK, style), stringResource(R.string.action_cancel), onExitReorder)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (hasFocusedItem) {
                        val primaryLabel = if (selectedTab == 0 || selectedTab == 1) stringResource(R.string.action_play) else stringResource(R.string.action_open)
                        PromptItem(GlyphMapper.label(GamepadAction.CONFIRM, style), primaryLabel, onConfirm)
                        if (selectedTab != 3) PromptItem(GlyphMapper.label(GamepadAction.DETAILS, style), stringResource(R.string.action_details), onDetails)
                        PromptItem(GlyphMapper.label(GamepadAction.OPTIONS, style), if (selectedTab == 3) "Mover / Opções" else stringResource(R.string.action_options), onOptions)
                    }
                    when (selectedTab) {
                        0 -> PromptItem(GlyphMapper.label(GamepadAction.ADD, style), stringResource(R.string.action_add), onAdd)
                        1 -> if (hasFocusedItem) PromptItem(GlyphMapper.label(GamepadAction.ADD, style), "Na aba Jogos", onAdd)
                        2 -> if (hasFocusedItem) PromptItem(GlyphMapper.label(GamepadAction.ADD, style), "Configurar", onAdd)
                        3 -> if (hasFocusedItem) PromptItem(GlyphMapper.label(GamepadAction.ADD, style), "Desinstalar", onAdd)
                    }
                }
                PromptItem(GlyphMapper.label(GamepadAction.R3, style), stringResource(R.string.action_quick_menu), onQuickMenu)
            }
        }
    }
}

@Composable
private fun PromptItem(glyph: String, label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        KeycapBadge(glyph)
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1)
    }
}
