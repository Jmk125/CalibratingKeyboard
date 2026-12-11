package com.calibratingkeyboard.core

import kotlin.math.hypot
import kotlin.math.max

enum class Layer { LETTERS, SYMBOLS, MORE }

enum class Action { SHIFT, BACKSPACE, ENTER, GOTO_LETTERS, GOTO_SYMBOLS, GOTO_MORE }

/**
 * One key at its nominal (drawn) position, in key units.
 *
 * [learnId] names the *physical position* the model learns for. Letters learn under their own
 * letter; keys in the symbol layers reuse the id of the letter key in the same spot, so what
 * you learn on the letter layer carries over to the symbol layers automatically.
 */
data class KeyShape(
    val id: String,
    val label: String,
    val text: String?,
    val action: Action?,
    val learnId: String,
    val cx: Double,
    val cy: Double,
    val hw: Double,
    val hh: Double,
) {
    val x0 get() = cx - hw
    val x1 get() = cx + hw
    val y0 get() = cy - hh
    val y1 get() = cy + hh
    val char: Char? get() = if (text != null && text.length == 1 && text[0] in 'a'..'z') text[0] else null
}

/**
 * Geometry in "key units": one letter key is 1.0 wide, the keyboard is [WIDTH] wide and rows
 * are [ROW_PITCH] tall. Units (not pixels) keep what's learned valid across screen sizes.
 */
object KeyboardLayout {
    const val WIDTH = 10.0
    const val ROW_PITCH = 1.25
    const val ROWS = 4
    const val HEIGHT = ROWS * ROW_PITCH

    private val letterRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val rowOffsets = listOf(0.0, 0.5, 1.5)

    private val symbolRows = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "$", "%", "&", "-", "+", "(", ")"),
        listOf("*", "\"", "'", ":", ";", "!", "?"),
    )
    private val moreRows = listOf(
        listOf("~", "`", "|", "\\", "^", "_", "=", "[", "]", "{"),
        listOf("}", "<", ">", "/", "€", "£", "¥", "°", "©"),
        listOf("…", "±", "×", "÷", "¿", "¡", "§"),
    )

    private fun build(layer: Layer): List<KeyShape> {
        val rows = when (layer) {
            Layer.LETTERS -> letterRows.map { r -> r.map { it.toString() } }
            Layer.SYMBOLS -> symbolRows
            Layer.MORE -> moreRows
        }
        val keys = ArrayList<KeyShape>()
        for ((r, row) in rows.withIndex()) {
            val cy = (r + 0.5) * ROW_PITCH
            for ((i, s) in row.withIndex()) {
                val learn = letterRows[r][i].toString()
                keys += KeyShape(s, s, s, null, learn, rowOffsets[r] + i + 0.5, cy, 0.5, ROW_PITCH / 2)
            }
        }
        fun wide(id: String, label: String, text: String?, action: Action?, learn: String, row: Int, x0: Double, x1: Double) =
            KeyShape(id, label, text, action, learn, (x0 + x1) / 2, (row + 0.5) * ROW_PITCH, (x1 - x0) / 2, ROW_PITCH / 2)

        // row 2 edges
        val leftAction = when (layer) {
            Layer.LETTERS -> wide("shift", "⇧", null, Action.SHIFT, "shift", 2, 0.0, 1.5)
            Layer.SYMBOLS -> wide("more", "=\\<", null, Action.GOTO_MORE, "shift", 2, 0.0, 1.5)
            Layer.MORE -> wide("more", "?123", null, Action.GOTO_SYMBOLS, "shift", 2, 0.0, 1.5)
        }
        keys += leftAction
        keys += wide("backspace", "⌫", null, Action.BACKSPACE, "backspace", 2, 8.5, 10.0)

        // bottom row
        keys += when (layer) {
            Layer.LETTERS -> wide("symbols", "?123", null, Action.GOTO_SYMBOLS, "symbols", 3, 0.0, 1.5)
            else -> wide("letters", "ABC", null, Action.GOTO_LETTERS, "symbols", 3, 0.0, 1.5)
        }
        keys += wide("comma", ",", ",", null, "comma", 3, 1.5, 2.5)
        keys += wide("space", "", " ", null, "space", 3, 2.5, 7.0)
        keys += wide("period", ".", ".", null, "period", 3, 7.0, 8.25)
        keys += wide("enter", "⏎", null, Action.ENTER, "enter", 3, 8.25, 10.0)
        return keys
    }

    private val layers: Map<Layer, List<KeyShape>> = Layer.values().associateWith { build(it) }

    fun keys(layer: Layer): List<KeyShape> = layers.getValue(layer)

    /** The 26 letter keys. */
    val letters: List<KeyShape> = keys(Layer.LETTERS).filter { it.char != null }

    private val homes: Map<String, KeyShape> = keys(Layer.LETTERS).associateBy { it.learnId }

    /** The key (on the letter layer) that owns a learn id; where that physical position nominally is. */
    fun home(learnId: String): KeyShape? = homes[learnId]

    fun letter(c: Char): KeyShape? = homes[c.lowercaseChar().toString()]?.takeIf { it.char != null }

    /** Straight-line distance from a point to a key's rectangle (0 if inside). */
    fun distanceToKey(key: KeyShape, x: Double, y: Double): Double {
        val dx = max(max(key.x0 - x, 0.0), x - key.x1)
        val dy = max(max(key.y0 - y, 0.0), y - key.y1)
        return hypot(dx, dy)
    }
}
