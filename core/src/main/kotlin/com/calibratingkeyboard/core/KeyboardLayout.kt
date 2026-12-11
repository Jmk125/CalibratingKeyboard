package com.calibratingkeyboard.core

import kotlin.math.hypot

/**
 * Geometry of the keyboard in "key units": one letter key is 1.0 wide, the whole
 * keyboard is [WIDTH] units wide, and rows are [ROW_PITCH] units tall.
 *
 * Working in units (instead of pixels) means the learned offsets stay valid when the
 * phone rotates, the screen size changes, or the keyboard is resized.
 */
object KeyboardLayout {
    const val WIDTH = 10.0
    const val ROW_PITCH = 1.25
    const val ROWS = 4
    const val HEIGHT = ROWS * ROW_PITCH

    private val letterRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val rowOffsets = listOf(0.0, 0.5, 1.5)

    /** A letter key at its nominal (drawn) position. */
    data class Letter(val char: Char, val row: Int, val cx: Double, val cy: Double)

    /** A fixed-rectangle key (shift, backspace, space...). These are not learned. */
    data class Special(val id: String, val label: String, val row: Int, val x0: Double, val x1: Double) {
        val y0 get() = row * ROW_PITCH
        val y1 get() = (row + 1) * ROW_PITCH
        fun contains(x: Double, y: Double) = x >= x0 && x < x1 && y >= y0 && y < y1
    }

    val letters: List<Letter> = letterRows.flatMapIndexed { r, chars ->
        chars.mapIndexed { i, c -> Letter(c, r, rowOffsets[r] + i + 0.5, (r + 0.5) * ROW_PITCH) }
    }

    private val byChar = letters.associateBy { it.char }

    val specials: List<Special> = listOf(
        Special(SHIFT, "⇧", 2, 0.0, 1.5),
        Special(BACKSPACE, "⌫", 2, 8.5, 10.0),
        Special(COMMA, ",", 3, 0.0, 1.5),
        Special(SPACE, "", 3, 1.5, 7.5),
        Special(PERIOD, ".", 3, 7.5, 8.75),
        Special(ENTER, "⏎", 3, 8.75, 10.0),
    )

    const val SHIFT = "shift"
    const val BACKSPACE = "backspace"
    const val COMMA = "comma"
    const val SPACE = "space"
    const val PERIOD = "period"
    const val ENTER = "enter"

    fun letter(c: Char): Letter? = byChar[c.lowercaseChar()]

    fun special(x: Double, y: Double): Special? = specials.firstOrNull { it.contains(x, y) }

    /** Distance between the nominal centres of two letters, in key units. */
    fun distance(a: Char, b: Char): Double {
        val la = letter(a) ?: return Double.MAX_VALUE
        val lb = letter(b) ?: return Double.MAX_VALUE
        return hypot(la.cx - lb.cx, la.cy - lb.cy)
    }
}
