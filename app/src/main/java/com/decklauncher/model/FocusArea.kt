package com.decklauncher.model

enum class FocusArea { TOP_BAR, CAROUSEL, BOTTOM_DOCK }

enum class GamepadAction { CONFIRM, BACK, OPTIONS, ADD, DETAILS, LB, RB, START, SELECT, R3 }

object GlyphMapper {
    fun label(action: GamepadAction, style: GlyphStyle): String = when (style) {
        GlyphStyle.XBOX -> when (action) {
            GamepadAction.CONFIRM -> "A"
            GamepadAction.BACK -> "B"
            GamepadAction.OPTIONS -> "X"
            GamepadAction.ADD -> "Y"
            GamepadAction.DETAILS -> "▼"
            GamepadAction.LB -> "LB"
            GamepadAction.RB -> "RB"
            GamepadAction.START -> "START"
            GamepadAction.SELECT -> "SELECT"
            GamepadAction.R3 -> "R3"
        }
        GlyphStyle.PLAYSTATION -> when (action) {
            GamepadAction.CONFIRM -> "✕"
            GamepadAction.BACK -> "○"
            GamepadAction.OPTIONS -> "□"
            GamepadAction.ADD -> "△"
            GamepadAction.DETAILS -> "▼"
            GamepadAction.LB -> "L1"
            GamepadAction.RB -> "R1"
            GamepadAction.START -> "OPT"
            GamepadAction.SELECT -> "SHARE"
            GamepadAction.R3 -> "R3"
        }
        GlyphStyle.NINTENDO -> when (action) {
            GamepadAction.CONFIRM -> "A"
            GamepadAction.BACK -> "B"
            GamepadAction.OPTIONS -> "Y"
            GamepadAction.ADD -> "X"
            GamepadAction.DETAILS -> "▼"
            GamepadAction.LB -> "L"
            GamepadAction.RB -> "R"
            GamepadAction.START -> "+"
            GamepadAction.SELECT -> "-"
            GamepadAction.R3 -> "RS"
        }
    }

    fun isConfirmKey(keyCode: Int, style: GlyphStyle): Boolean = when (keyCode) {
        android.view.KeyEvent.KEYCODE_ENTER,
        android.view.KeyEvent.KEYCODE_DPAD_CENTER -> true
        android.view.KeyEvent.KEYCODE_BUTTON_A -> style != GlyphStyle.NINTENDO
        android.view.KeyEvent.KEYCODE_BUTTON_B -> style == GlyphStyle.NINTENDO
        else -> false
    }

    fun isBackKey(keyCode: Int, style: GlyphStyle): Boolean = when (keyCode) {
        android.view.KeyEvent.KEYCODE_BACK,
        android.view.KeyEvent.KEYCODE_ESCAPE -> true
        android.view.KeyEvent.KEYCODE_BUTTON_B -> style != GlyphStyle.NINTENDO
        android.view.KeyEvent.KEYCODE_BUTTON_A -> style == GlyphStyle.NINTENDO
        else -> false
    }
}
