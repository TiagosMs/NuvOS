package com.decklauncher.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween

// Single canonical exponential ease-out curve (unslop + impeccable: zero bouncy springs!)
object Motion {
    const val Fast = 140
    const val Base = 200
    const val Slow = 340

    val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val Decelerate = EaseOut

    val FocusSpec = tween<Float>(durationMillis = 160, easing = EaseOut)
}
