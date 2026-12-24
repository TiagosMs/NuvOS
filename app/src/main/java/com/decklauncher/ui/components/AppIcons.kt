package com.decklauncher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.decklauncher.ui.theme.TextWhite
import kotlin.math.cos
import kotlin.math.sin

enum class NuvIcon {
    GAMEPAD, BOOKS, PALETTE, DATABASE, GEAR, CLOSE, SEARCH, STAR, STAR_FILLED,
    FOLDER, PLUS, PLAY, WIFI, GRID, CAROUSEL, DOWNLOAD, CHECK, SLIDERS, STORE
}

@Composable
fun VectorIcon(icon: NuvIcon, modifier: Modifier = Modifier.size(20.dp), tint: Color = TextWhite) {
    Canvas(modifier = modifier) {
        val s = 1.5.dp.toPx()
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (icon) {
            NuvIcon.GAMEPAD -> {
                val p = Path().apply {
                    moveTo(w * .28f, h * .28f); lineTo(w * .72f, h * .28f)
                    cubicTo(w * .88f, h * .28f, w * .94f, h * .44f, w * .90f, h * .68f)
                    cubicTo(w * .86f, h * .84f, w * .76f, h * .86f, w * .70f, h * .74f)
                    lineTo(w * .62f, h * .58f); lineTo(w * .38f, h * .58f); lineTo(w * .30f, h * .74f)
                    cubicTo(w * .24f, h * .86f, w * .14f, h * .84f, w * .10f, h * .68f)
                    cubicTo(w * .06f, h * .44f, w * .12f, h * .28f, w * .28f, h * .28f); close()
                }
                drawPath(p, tint, style = stroke)
                drawLine(tint, Offset(w * .23f, h * .44f), Offset(w * .37f, h * .44f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * .30f, h * .37f), Offset(w * .30f, h * .51f), s, StrokeCap.Round)
                drawCircle(tint, s * .7f, Offset(w * .70f, h * .38f))
                drawCircle(tint, s * .7f, Offset(w * .70f, h * .50f))
                drawCircle(tint, s * .7f, Offset(w * .64f, h * .44f))
                drawCircle(tint, s * .7f, Offset(w * .76f, h * .44f))
            }
            NuvIcon.BOOKS -> {
                val r = CornerRadius(2.dp.toPx())
                drawRoundRect(tint, Offset(w * .14f, h * .20f), Size(w * .20f, h * .65f), r, stroke)
                drawRoundRect(tint, Offset(w * .40f, h * .14f), Size(w * .20f, h * .71f), r, stroke)
                val b3 = Path().apply {
                    moveTo(w * .66f, h * .85f); lineTo(w * .78f, h * .26f)
                    lineTo(w * .94f, h * .30f); lineTo(w * .82f, h * .85f); close()
                }
                drawPath(b3, tint, style = stroke)
            }
            NuvIcon.PALETTE -> {
                drawCircle(tint, w * .38f, center, style = stroke)
                drawCircle(tint, s * .9f, Offset(w * .36f, h * .38f))
                drawCircle(tint, s * .9f, Offset(w * .54f, h * .30f))
                drawCircle(tint, s * .9f, Offset(w * .66f, h * .44f))
                drawCircle(tint, s * 1.4f, Offset(w * .60f, h * .64f), style = stroke)
            }
            NuvIcon.DATABASE -> {
                drawOval(tint, Offset(w * .18f, h * .12f), Size(w * .64f, h * .22f), style = stroke)
                drawLine(tint, Offset(w * .18f, h * .23f), Offset(w * .18f, h * .75f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * .82f, h * .23f), Offset(w * .82f, h * .75f), s, StrokeCap.Round)
                val mid = Path().apply { moveTo(w * .18f, h * .50f); cubicTo(w * .18f, h * .62f, w * .82f, h * .62f, w * .82f, h * .50f) }
                val bot = Path().apply { moveTo(w * .18f, h * .75f); cubicTo(w * .18f, h * .87f, w * .82f, h * .87f, w * .82f, h * .75f) }
                drawPath(mid, tint, style = stroke); drawPath(bot, tint, style = stroke)
            }
            NuvIcon.GEAR -> {
                val cx = w / 2f; val cy = h / 2f; val rOut = w * .44f; val rIn = w * .33f
                val gp = Path()
                for (i in 0 until 8) {
                    val base = i * 2.0 * Math.PI / 8.0
                    val step = 2.0 * Math.PI / 8.0
                    val pts = listOf(base to rIn, (base + step * .30) to rOut, (base + step * .54) to rOut, (base + step * .84) to rIn)
                    pts.forEachIndexed { idx, (a, rad) ->
                        val px = cx + cos(a).toFloat() * rad; val py = cy + sin(a).toFloat() * rad
                        if (i == 0 && idx == 0) gp.moveTo(px, py) else gp.lineTo(px, py)
                    }
                }
                gp.close()
                drawPath(gp, tint, style = stroke)
                drawCircle(tint, w * .15f, Offset(cx, cy), style = stroke)
            }
            NuvIcon.CLOSE -> {
                val p = w * .24f
                drawLine(tint, Offset(p, p), Offset(w - p, h - p), s, StrokeCap.Round)
                drawLine(tint, Offset(w - p, p), Offset(p, h - p), s, StrokeCap.Round)
            }
            NuvIcon.SEARCH -> {
                drawCircle(tint, w * .28f, Offset(w * .44f, h * .44f), style = stroke)
                drawLine(tint, Offset(w * .65f, h * .65f), Offset(w * .86f, h * .86f), s * 1.2f, StrokeCap.Round)
            }
            NuvIcon.STAR, NuvIcon.STAR_FILLED -> {
                val sp = Path()
                val cx = w / 2f; val cy = h / 2f; val rO = w * .44f; val rI = w * .20f
                for (i in 0 until 10) {
                    val a = Math.toRadians(-90.0 + i * 36.0)
                    val r = if (i % 2 == 0) rO else rI
                    val px = cx + cos(a).toFloat() * r; val py = cy + sin(a).toFloat() * r
                    if (i == 0) sp.moveTo(px, py) else sp.lineTo(px, py)
                }
                sp.close()
                if (icon == NuvIcon.STAR_FILLED) drawPath(sp, tint) else drawPath(sp, tint, style = stroke)
            }
            NuvIcon.FOLDER -> {
                val fp = Path().apply {
                    moveTo(w * .12f, h * .26f); lineTo(w * .40f, h * .26f); lineTo(w * .50f, h * .36f)
                    lineTo(w * .88f, h * .36f); lineTo(w * .88f, h * .80f); lineTo(w * .12f, h * .80f); close()
                }
                drawPath(fp, tint, style = stroke)
            }
            NuvIcon.PLUS -> {
                drawLine(tint, Offset(w * .22f, h * .50f), Offset(w * .78f, h * .50f), s * 1.15f, StrokeCap.Round)
                drawLine(tint, Offset(w * .50f, h * .22f), Offset(w * .50f, h * .78f), s * 1.15f, StrokeCap.Round)
            }
            NuvIcon.PLAY -> {
                val pp = Path().apply { moveTo(w * .28f, h * .20f); lineTo(w * .82f, h * .50f); lineTo(w * .28f, h * .80f); close() }
                drawPath(pp, tint)
            }
            NuvIcon.WIFI -> {
                drawCircle(tint, s, Offset(w * .50f, h * .78f))
                for (i in 1..3) {
                    val r = w * (.16f * i)
                    drawArc(tint, 225f, 90f, false, Offset(w * .5f - r, h * .78f - r), Size(r * 2, r * 2), style = stroke)
                }
            }
            NuvIcon.GRID -> {
                val r = CornerRadius(2.dp.toPx())
                val sz = Size(w * .32f, h * .32f)
                drawRoundRect(tint, Offset(w * .14f, h * .14f), sz, r, stroke)
                drawRoundRect(tint, Offset(w * .54f, h * .14f), sz, r, stroke)
                drawRoundRect(tint, Offset(w * .14f, h * .54f), sz, r, stroke)
                drawRoundRect(tint, Offset(w * .54f, h * .54f), sz, r, stroke)
            }
            NuvIcon.CAROUSEL -> {
                val r = CornerRadius(2.dp.toPx())
                drawRoundRect(tint, Offset(w * .32f, h * .20f), Size(w * .36f, h * .60f), r, stroke)
                drawRoundRect(tint, Offset(w * .08f, h * .30f), Size(w * .16f, h * .40f), r, stroke)
                drawRoundRect(tint, Offset(w * .76f, h * .30f), Size(w * .16f, h * .40f), r, stroke)
            }
            NuvIcon.DOWNLOAD -> {
                drawLine(tint, Offset(w * .50f, h * .18f), Offset(w * .50f, h * .66f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * .32f, h * .50f), Offset(w * .50f, h * .68f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * .68f, h * .50f), Offset(w * .50f, h * .68f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * .20f, h * .82f), Offset(w * .80f, h * .82f), s, StrokeCap.Round)
            }
            NuvIcon.CHECK -> {
                drawLine(tint, Offset(w * .20f, h * .52f), Offset(w * .42f, h * .74f), s * 1.2f, StrokeCap.Round)
                drawLine(tint, Offset(w * .42f, h * .74f), Offset(w * .82f, h * .28f), s * 1.2f, StrokeCap.Round)
            }
            NuvIcon.SLIDERS -> {
                listOf(.28f to .35f, .50f to .68f, .72f to .44f).forEach { (y, x) ->
                    drawLine(tint, Offset(w * .14f, h * y), Offset(w * .86f, h * y), s, StrokeCap.Round)
                    drawCircle(tint, s * 1.5f, Offset(w * x, h * y))
                }
            }
            NuvIcon.STORE -> {
                drawRoundRect(tint, Offset(w * .16f, h * .34f), Size(w * .68f, h * .52f), CornerRadius(3.dp.toPx()), stroke)
                val handle = Path().apply {
                    moveTo(w * .34f, h * .34f)
                    cubicTo(w * .34f, h * .14f, w * .66f, h * .14f, w * .66f, h * .34f)
                }
                drawPath(handle, tint, style = stroke)
            }
        }
    }
}
