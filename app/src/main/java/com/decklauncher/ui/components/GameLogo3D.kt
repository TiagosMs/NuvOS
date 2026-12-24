package com.decklauncher.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.decklauncher.data.MediaStore
import com.decklauncher.ui.theme.TextWhite
import java.io.File

/**
 * Left-aligned Hero Title / 3D Extruded Logo (zero looping idle motion = 0 idle recompositions!).
 * Extrusion runs strictly on Dispatchers.Default via produceState.
 */
@Composable
fun GameLogo3D(
    title: String,
    logoFile: File?,
    maxHeight: Dp,
    mediaVersion: Int,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val targetPx = with(density) { maxHeight.roundToPx().coerceIn(88, 320) }

    val extruded by produceState<Bitmap?>(null, logoFile, logoFile?.lastModified(), targetPx, mediaVersion) {
        value = logoFile?.takeIf { it.exists() }?.let { MediaStore.loadExtrudedLogo(it, targetPx) }
    }

    Box(modifier = modifier.heightIn(max = maxHeight), contentAlignment = Alignment.CenterStart) {
        if (extruded != null) {
            Image(
                bitmap = extruded!!.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                modifier = Modifier.heightIn(max = maxHeight).widthIn(max = maxHeight * 3.4f)
            )
        } else {
            Text(
                text = title,
                style = (if (maxHeight < 64.dp) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium).copy(
                    shadow = Shadow(color = Color.Black.copy(alpha = 0.65f), blurRadius = 10f)
                ),
                color = TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
