package com.calibratingkeyboard.app

/** Colours for the keyboard. Add a line to [THEMES] to add a style. */
data class Theme(
    val name: String,
    val bg: Int,
    val key: Int,
    val action: Int,
    val text: Int,
    val pressed: Int,
    val accent: Int,
)

val THEMES = listOf(
    Theme("Dark", 0xFF1B1D21.toInt(), 0xFF3A3F47.toInt(), 0xFF2A2E34.toInt(), 0xFFEEEEEE.toInt(), 0xFF6C8EF5.toInt(), 0xFFFF5A5F.toInt()),
    Theme("Light", 0xFFD9DCE1.toInt(), 0xFFFFFFFF.toInt(), 0xFFBFC4CC.toInt(), 0xFF202124.toInt(), 0xFF9DB7FF.toInt(), 0xFFD93025.toInt()),
    Theme("Ocean", 0xFF0B2536.toInt(), 0xFF1B4A66.toInt(), 0xFF133548.toInt(), 0xFFE6F6FF.toInt(), 0xFF2FB5C9.toInt(), 0xFFFFB347.toInt()),
    Theme("Rose", 0xFF3A1F2B.toInt(), 0xFF6B3B50.toInt(), 0xFF50293C.toInt(), 0xFFFFE9F1.toInt(), 0xFFFF7DA8.toInt(), 0xFF8FF0C8.toInt()),
    Theme("Mono", 0xFF000000.toInt(), 0xFF1E1E1E.toInt(), 0xFF111111.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF00E676.toInt()),
)
