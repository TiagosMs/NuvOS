package com.decklauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.decklauncher.model.GlyphStyle

// Obsidian Graphite Hardware Ramp (unslop + Material3 dark first-class tokens)
val ColorBgDeep = Color(0xFF0D0E12)
val SurfaceLow = Color(0xFF15171D)
val SurfaceMid = Color(0xFF1D2028)
val SurfaceHigh = Color(0xFF272B35)
val SurfaceElevated = Color(0xFF2E333F)
val ConsoleBg = Color(0xFF12141A)

// Three Strict Text Roles (WCAG AA >= 4.5:1 on surfaces)
val TextWhite = Color(0xFFF3F5F8)
val TextPrimary = Color(0xFFA5ABB8)
val TextMuted = Color(0xFF7B8290)
val FocusRing = Color(0xFFF8FAFC)
val BorderSubtle = Color(0x16FFFFFF)   // ~8.5% quiet hairline
val BorderActive = Color(0x38FFFFFF)   // ~22% crisp panel edge
val TopBevel = Color(0x22FFFFFF)       // ~13% subtle top highlight on dark controls

// Controls & Semantic States
val NeutralBtnBg = Color(0xFF1F232C)
val NeutralBtnBgFocused = Color(0xFF2D3340)
val NeutralGlyphBg = Color(0xFF2A2F3B)
val DangerBtnBg = Color(0xFF3A1A20)
val DangerBtnText = Color(0xFFF8A5AE)
val StatusGreen = Color(0xFF4CC38A)
val StatusAmber = Color(0xFFE9A84C)
val ScrimColor = Color(0xCC07080B)

// Directional Cinema Hero Scrims (calm dark left/bottom, luminous upper-right)
val TopScrimStart = Color(0xD80B0C10)
val TopScrimMid = Color(0x660B0C10)
val HeroScrimMid = Color(0x450B0C10)
val BottomScrimMid = Color(0xD40B0C10)
val BottomScrimEnd = Color(0xFA0D0E12)
val LeftScrimStrong = Color(0xE60D0E12)
val LeftScrimSoft = Color(0x660D0E12)

val LocalAccentColor = staticCompositionLocalOf { Color(0xFF627B56) }
val LocalGlyphStyle = staticCompositionLocalOf { GlyphStyle.XBOX }

@Composable
fun DeckLauncherTheme(
    accentColor: Color = Color(0xFF627B56),
    glyphStyle: GlyphStyle = GlyphStyle.XBOX,
    content: @Composable () -> Unit
) {
    val scheme = darkColorScheme(
        primary = accentColor,
        secondary = SurfaceHigh,
        background = ColorBgDeep,
        surface = SurfaceLow,
        surfaceVariant = SurfaceMid,
        outline = BorderSubtle,
        onPrimary = TextWhite,
        onSecondary = TextWhite,
        onBackground = TextWhite,
        onSurface = TextPrimary,
        onSurfaceVariant = TextMuted
    )
    CompositionLocalProvider(LocalAccentColor provides accentColor, LocalGlyphStyle provides glyphStyle) {
        MaterialTheme(colorScheme = scheme, typography = DeckTypography, content = content)
    }
}
