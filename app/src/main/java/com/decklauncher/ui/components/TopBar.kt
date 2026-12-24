package com.decklauncher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.decklauncher.R
import com.decklauncher.data.MediaStore
import com.decklauncher.data.PrefsStore
import com.decklauncher.model.GamepadAction
import com.decklauncher.model.GlyphMapper
import com.decklauncher.ui.theme.*

/** TopBar indices: 0=Profile, 1=Files, 2=Lojas, 3=Search, 4=Add (tab 0 only), last=StartMenu Gear. */
fun topBarButtonCount(selectedTab: Int): Int = if (selectedTab == 0) 6 else 5

/**
 * Quiet Chrome TopBar:
 * - No cluttered pill borders around every item; focus ring & surface appear intentionally on active/focused controls.
 * - Active tab uses crisp bottom indicator bar + bright white label; utility dock sits quietly on the right.
 */
@Composable
fun TopBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    isTopBarFocused: Boolean,
    focusedTopBarIndex: Int,
    profileName: String,
    avatarId: Int,
    mediaVersion: Int,
    batteryPct: Int,
    isCharging: Boolean,
    wifiBars: Int,
    currentTime: String,
    onProfileClick: () -> Unit,
    onFilesClick: () -> Unit,
    onStoresClick: () -> Unit,
    onSearchClick: () -> Unit,
    onAddGameClick: () -> Unit,
    onStartMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val glyphStyle = LocalGlyphStyle.current
    val accent = LocalAccentColor.current
    val tabs = listOf(
        stringResource(R.string.tab_games),
        stringResource(R.string.tab_all_games),
        stringResource(R.string.tab_emulators),
        stringResource(R.string.tab_apps)
    )
    val avatarFile = remember(avatarId, mediaVersion) {
        if (avatarId == -1) MediaStore.getAvatarFile(context).takeIf { it.exists() } else null
    }
    val showAdd = selectedTab == 0
    val gearIndex = if (showAdd) 5 else 4

    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        val tight = maxWidth < 860.dp
        val compact = maxWidth < 600.dp

        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            // Left: Quiet Profile Avatar + Name
            val profFocused = isTopBarFocused && focusedTopBarIndex == 0
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (profFocused) SurfaceHigh else Color.Transparent)
                    .border(if (profFocused) 1.5.dp else 0.dp, if (profFocused) FocusRing else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onProfileClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape)
                        .background(Color(PrefsStore.AVATAR_COLORS.getOrElse(avatarId.coerceAtLeast(0)) { PrefsStore.AVATAR_COLORS[0] })),
                    Alignment.Center
                ) {
                    if (avatarFile != null) {
                        AsyncImage(ImageRequest.Builder(context).data(avatarFile).setParameter("v", mediaVersion).size(96, 96).build(), profileName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Text(profileName.take(1).uppercase(), style = MaterialTheme.typography.labelLarge, color = TextWhite)
                    }
                }
                if (!compact) {
                    Text(profileName, style = MaterialTheme.typography.titleSmall, color = TextWhite, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 84.dp))
                }
            }

            // Center: Editorial Console Navigation Tabs (quiet text + crisp accent underline indicator)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 8.dp)) {
                if (!tight) KeycapBadge(GlyphMapper.label(GamepadAction.LB, glyphStyle))
                tabs.forEachIndexed { idx, label ->
                    val active = idx == selectedTab
                    val shown = if (tight && idx == 1) "Todos" else label
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Tab) { onTabSelected(idx) }
                            .padding(horizontal = if (tight) 10.dp else 14.dp, vertical = 6.dp)
                    ) {
                        Text(shown, style = MaterialTheme.typography.titleSmall, color = if (active) TextWhite else TextMuted, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .width(if (active) 20.dp else 0.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(if (active) accent else Color.Transparent)
                        )
                    }
                }
                if (!tight) KeycapBadge(GlyphMapper.label(GamepadAction.RB, glyphStyle))
            }

            // Right: Quiet Utility Dock + Borderless Tabular System Telemetry
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 6.dp)) {
                TopIconChip(NuvIcon.FOLDER, "Arquivos", isTopBarFocused && focusedTopBarIndex == 1, onFilesClick)
                TopIconChip(NuvIcon.STORE, "Lojas", isTopBarFocused && focusedTopBarIndex == 2, onStoresClick)
                TopIconChip(NuvIcon.SEARCH, "Buscar", isTopBarFocused && focusedTopBarIndex == 3, onSearchClick)
                if (showAdd) TopIconChip(NuvIcon.PLUS, "Adicionar", isTopBarFocused && focusedTopBarIndex == 4, onAddGameClick)
                TopIconChip(NuvIcon.GEAR, "Menu", isTopBarFocused && focusedTopBarIndex == gearIndex, onStartMenuClick)

                if (!compact) {
                    Box(Modifier.padding(horizontal = 4.dp).size(1.dp, 16.dp).background(BorderSubtle))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RealSignalBars(wifiBars)
                        BatteryIndicator(batteryPct, isCharging)
                        if (currentTime.isNotBlank()) Text(currentTime, style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TopIconChip(icon: NuvIcon, desc: String, focused: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (focused) SurfaceHigh else SurfaceLow.copy(alpha = 0.55f))
            .border(if (focused) 1.5.dp else 1.dp, if (focused) FocusRing else BorderSubtle, RoundedCornerShape(9.dp))
            .clickable(role = Role.Button, onClickLabel = desc, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        VectorIcon(icon, Modifier.size(16.dp), if (focused) TextWhite else TextPrimary)
    }
}

/** Signature detail of NuvOS: machined hardware keycap with subtle 1dp top bevel. */
@Composable
fun KeycapBadge(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = 20.dp)
            .widthIn(min = 22.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(NeutralGlyphBg)
            .border(1.dp, BorderSubtle, RoundedCornerShape(5.dp))
            .drawBehind {
                drawLine(TopBevel, Offset(3f, 1.5f), Offset(size.width - 3f, 1.5f), strokeWidth = 1.dp.toPx())
            }
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextWhite, maxLines = 1)
    }
}

@Composable
private fun RealSignalBars(bars: Int) {
    Canvas(Modifier.size(15.dp, 11.dp)) {
        val w = size.width / 5f
        for (i in 0 until 4) {
            val h = size.height * (0.35f + i * 0.21f)
            drawRoundRect(
                color = if (i < bars) TextPrimary else TextMuted.copy(alpha = 0.28f),
                topLeft = Offset(i * (w * 1.25f), size.height - h),
                size = Size(w * 0.85f, h),
                cornerRadius = CornerRadius(1.dp.toPx())
            )
        }
    }
}

@Composable
private fun BatteryIndicator(pct: Int, charging: Boolean) {
    val fill = when {
        charging -> StatusGreen
        pct <= 15 -> DangerBtnText
        else -> TextPrimary
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.size(19.dp, 10.dp)) {
            val bw = size.width - 3.dp.toPx()
            drawRoundRect(TextMuted, Offset.Zero, Size(bw, size.height), CornerRadius(2.dp.toPx()), Stroke(1.1.dp.toPx()))
            drawRoundRect(TextMuted, Offset(bw + 1.dp.toPx(), size.height * 0.28f), Size(2.dp.toPx(), size.height * 0.44f), CornerRadius(1.dp.toPx()))
            val innerW = (bw - 4.dp.toPx()) * (pct.coerceIn(0, 100) / 100f)
            if (innerW > 0f) drawRoundRect(fill, Offset(2.dp.toPx(), 2.dp.toPx()), Size(innerW, size.height - 4.dp.toPx()), CornerRadius(1.dp.toPx()))
        }
        Text("$pct%", style = MaterialTheme.typography.labelSmall, color = fill)
    }
}
