package com.decklauncher.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.decklauncher.data.MediaStore
import com.decklauncher.model.AppCategory
import com.decklauncher.model.AppItem
import com.decklauncher.ui.theme.*

/** Full All-Apps 2D Console Grid with tab badges, D-Pad navigation, Move-to-Tab & Uninstall. */
@Composable
fun AllAppsGridSection(
    apps: List<AppItem>,
    selectedIndex: Int,
    storePackages: Set<String>,
    isGridFocused: Boolean,
    isFastRepeating: Boolean,
    onColumnsChanged: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onLaunch: (AppItem) -> Unit,
    onOptions: (AppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = LocalAccentColor.current
    val safeIdx = selectedIndex.coerceIn(0, (apps.size - 1).coerceAtLeast(0))
    val focusedApp = apps.getOrNull(safeIdx)
    val gridState = rememberLazyGridState()

    LaunchedEffect(safeIdx, apps.size) {
        if (safeIdx in apps.indices) {
            if (isFastRepeating) gridState.scrollToItem(safeIdx) else gridState.animateScrollToItem(safeIdx)
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        // Editorial header row (aligned visually at 24dp via 18dp + 6dp)
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(focusedApp?.label ?: "Todos os Apps", style = MaterialTheme.typography.titleLarge, color = TextWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                focusedApp?.let { app ->
                    val tag = when {
                        app.category == AppCategory.JOGOS -> "Jogos"
                        app.category == AppCategory.EMULADORES -> "Emuladores"
                        app.packageName.lowercase() in storePackages -> "Loja"
                        else -> "Apps"
                    }
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(SurfaceMid).border(1.dp, BorderSubtle, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                        Text(tag, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                    }
                }
            }
            Text(
                if (apps.isEmpty()) "0 apps" else "%02d / %02d".format(safeIdx + 1, apps.size),
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
        }

        if (apps.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                Text("Nenhum aplicativo encontrado", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            }
        } else {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val cols = (maxWidth / 124.dp).toInt().coerceIn(4, 7)
                SideEffect { onColumnsChanged(cols) }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(cols),
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(apps, key = { _, app -> app.id }, contentType = { _, _ -> "all_app_tile" }) { idx, app ->
                        val focused = isGridFocused && idx == safeIdx
                        val badge = when {
                            app.category == AppCategory.JOGOS -> "Jogos"
                            app.category == AppCategory.EMULADORES -> "Emu"
                            app.packageName.lowercase() in storePackages -> "Loja"
                            else -> null
                        }
                        AppGridTile(
                            app = app,
                            badge = badge,
                            focused = focused,
                            context = context,
                            accent = accent,
                            onClick = { onSelect(idx); onLaunch(app) },
                            onLongClick = { onSelect(idx); onOptions(app) }
                        )
                    }
                }
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(18.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, ColorBgDeep)))
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppGridTile(
    app: AppItem,
    badge: String?,
    focused: Boolean,
    context: Context,
    accent: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val bmp by produceState<Bitmap?>(null, app.packageName) { value = MediaStore.loadAppIcon(context, app.packageName) }
    val scale = animateFloatAsState(if (focused) 1.03f else 1f, Motion.FocusSpec, label = "ag_s")

    Box(
        Modifier
            .fillMaxWidth()
            .height(110.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(RoundedCornerShape(13.dp))
            .background(if (focused) SurfaceMid else SurfaceLow)
            .border(if (focused) 2.dp else 1.dp, if (focused) FocusRing else BorderSubtle, RoundedCornerShape(13.dp))
            .drawBehind {
                if (!focused) drawLine(TopBevel, Offset(13.dp.toPx(), 1f), Offset(size.width - 13.dp.toPx(), 1f), 1.dp.toPx())
            }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(8.dp)
    ) {
        Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(11.dp)).background(SurfaceHigh.copy(alpha = 0.65f)), Alignment.Center) {
                if (bmp != null) {
                    Image(bmp!!.asImageBitmap(), app.label, Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(9.dp)))
                } else {
                    Text(app.label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = TextWhite)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = app.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (focused) TextWhite else TextPrimary,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (badge != null) {
            Box(
                Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(4.dp))
                    .background(if (badge == "Jogos") accent.copy(alpha = 0.85f) else ColorBgDeep.copy(alpha = 0.82f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(badge, style = MaterialTheme.typography.labelSmall, color = TextWhite)
            }
        }

        if (focused) {
            Box(Modifier.align(Alignment.BottomCenter).size(width = 20.dp, height = 3.dp).clip(CircleShape).background(accent))
        }
    }
}
