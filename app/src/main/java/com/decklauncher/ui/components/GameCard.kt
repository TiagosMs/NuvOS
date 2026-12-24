package com.decklauncher.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.decklauncher.data.MediaStore
import com.decklauncher.data.PlatformRegistry
import com.decklauncher.model.AppItem
import com.decklauncher.model.CoverAspectMode
import com.decklauncher.model.PerformanceMode
import com.decklauncher.ui.theme.*
import java.io.File

fun resolveCardAspectRatio(item: AppItem, mode: CoverAspectMode): Float = when (mode) {
    CoverAspectMode.PORTRAIT_2_3 -> 0.67f
    CoverAspectMode.SQUARE_1_1 -> 1.00f
    CoverAspectMode.LANDSCAPE_4_3 -> 1.33f
    CoverAspectMode.AUTO -> PlatformRegistry.get(item.systemId)?.aspectRatio ?: 0.67f
}

/**
 * Console Game Card:
 * - Zero idle looping animations (0 recompositions/s at rest!).
 * - CompositionLocals hoisted by parent (Google jetpack-compose-performance rule).
 * - Each fallback card gets its OWN subtle icon-derived tonal wash (never a repetitive single-color clone).
 * - Focused card lifts cleanly with precision 2dp off-white bezel + top specular edge; NO duplicated bottom label!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameCard(
    item: AppItem,
    isFocused: Boolean,
    isReordering: Boolean,
    cardHeight: Dp,
    aspectMode: CoverAspectMode,
    perfMode: PerformanceMode,
    mediaVersion: Int,
    context: Context,
    density: Density,
    accent: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ratio = remember(item.systemId, aspectMode) { resolveCardAspectRatio(item, aspectMode) }
    val cardWidth = (cardHeight * ratio).coerceIn(cardHeight * 0.64f, cardHeight * 1.38f)
    val shape = RoundedCornerShape(14.dp)

    // Animated states read ONLY inside graphicsLayer (Draw phase — zero recompositions!)
    val scaleState = animateFloatAsState(if (isFocused) 1.035f else 1.0f, Motion.FocusSpec, label = "s")
    val liftState = animateFloatAsState(if (isFocused) -4f else 0f, Motion.FocusSpec, label = "y")
    val alphaState = animateFloatAsState(if (isFocused) 1.0f else 0.78f, Motion.FocusSpec, label = "a")

    val coverFile = remember(item.coverPath, mediaVersion) {
        item.coverPath?.let(::File)?.takeIf { it.exists() } ?: MediaStore.getCoverFile(context, item.id)
    }
    val hasCover = coverFile != null
    val iconBitmap by produceState<Bitmap?>(null, item.packageName, hasCover) {
        value = if (!hasCover) MediaStore.loadAppIcon(context, item.packageName) else null
    }
    val platformSpec = remember(item.systemId) { PlatformRegistry.get(item.systemId) }
    val cardTint by produceState(platformSpec?.let { Color(it.colorHex) } ?: SurfaceElevated, item.id, item.packageName, hasCover) {
        value = when {
            platformSpec != null -> Color(platformSpec.colorHex)
            !hasCover -> MediaStore.extractAuraColor(context, item.id, SurfaceElevated, item.packageName)
            else -> SurfaceElevated
        }
    }

    val widthPx = with(density) { cardWidth.roundToPx().coerceAtLeast(160) }
    val heightPx = with(density) { cardHeight.roundToPx().coerceAtLeast(160) }

    Box(
        modifier = modifier
            .size(cardWidth, cardHeight)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
                translationY = liftState.value.dp.toPx()
                alpha = if (perfMode == PerformanceMode.ECO) 1f else alphaState.value
            }
            .clip(shape)
            .background(SurfaceLow)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .drawWithContent {
                drawContent()
                val strokePx = (if (isFocused) 2.dp else 1.dp).toPx()
                val half = strokePx / 2f
                val borderCol = when {
                    isReordering && isFocused -> StatusAmber
                    isFocused -> FocusRing
                    else -> BorderSubtle
                }
                drawRoundRect(
                    color = borderCol,
                    topLeft = Offset(half, half),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(14.dp.toPx() - half),
                    style = Stroke(width = strokePx)
                )
                if (!isFocused) {
                    drawLine(TopBevel, Offset(14.dp.toPx(), 1f), Offset(size.width - 14.dp.toPx(), 1f), 1.dp.toPx())
                }
            }
    ) {
        if (coverFile != null) {
            val useFit = aspectMode == CoverAspectMode.AUTO && ratio > 0.85f
            if (useFit) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(cardTint.copy(alpha = 0.22f), SurfaceLow))))
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(coverFile).setParameter("lm", coverFile.lastModified()).setParameter("v", mediaVersion)
                    .size(widthPx, heightPx).crossfade(false).build(),
                contentDescription = item.label,
                contentScale = if (useFit) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Distinct per-app tonal surface + crisp icon + quiet caption
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(cardTint.copy(alpha = 0.20f), SurfaceLow, ColorBgDeep)))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap!!.asImageBitmap(),
                            contentDescription = item.label,
                            modifier = Modifier.size((cardWidth * 0.44f).coerceIn(42.dp, 68.dp)).clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        VectorIcon(NuvIcon.GAMEPAD, Modifier.size(34.dp), TextPrimary)
                    }
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isFocused) TextWhite else TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Minimal status metadata badges (top corners)
        Row(
            Modifier.align(Alignment.TopStart).fillMaxWidth().padding(8.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically
        ) {
            if (platformSpec != null) {
                Box(Modifier.clip(RoundedCornerShape(4.dp)).background(ColorBgDeep.copy(alpha = 0.84f)).padding(horizontal = 5.dp, vertical = 2.dp)) {
                    Text(platformSpec.shortName, style = MaterialTheme.typography.labelSmall, color = Color(platformSpec.colorHex))
                }
            } else Spacer(Modifier.width(1.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (item.discPaths.size > 1) {
                    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(ColorBgDeep.copy(alpha = 0.84f)).padding(horizontal = 4.dp, vertical = 2.dp)) {
                        Text("${item.discPaths.size}D", style = MaterialTheme.typography.labelSmall, color = TextWhite)
                    }
                }
                if (item.isFavorite) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(ColorBgDeep.copy(alpha = 0.84f)), Alignment.Center) {
                        VectorIcon(NuvIcon.STAR_FILLED, Modifier.size(10.dp), StatusAmber)
                    }
                }
            }
        }

        // Focused accent signature bar at bottom center of focused card
        if (isFocused) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .size(width = 24.dp, height = 3.dp)
                    .clip(CircleShape)
                    .background(if (isReordering) StatusAmber else accent)
            )
        }
    }
}
