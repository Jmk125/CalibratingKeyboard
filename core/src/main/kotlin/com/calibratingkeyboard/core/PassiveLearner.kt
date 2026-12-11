package com.calibratingkeyboard.core

/**
 * Learns while you type normally, with no calibration screen.
 *
 * Heuristic: if you tap a letter, immediately hit backspace, and then tap a *neighbouring*
 * letter, the first touch was almost certainly an inaccurate attempt at the second letter.
 * We feed that touch to the model as evidence for the corrected letter (at reduced weight,
 * since the guess can be wrong).
 */
class PassiveLearner(private val model: TouchModel, private val weight: Double = 0.5) {
    private data class Tap(val char: Char, val x: Double, val y: Double)

    private var last: Tap? = null
    private var awaiting: Tap? = null

    fun onLetter(char: Char, x: Double, y: Double) {
        val pending = awaiting
        if (pending != null && pending.char != char &&
            KeyboardLayout.distance(pending.char, char) <= 1.6
        ) {
            model.learn(char, pending.x, pending.y, weight)
        }
        awaiting = null
        last = Tap(char, x, y)
    }

    fun onBackspace() {
        awaiting = last
        last = null
    }

    /** Space, enter, punctuation, cursor moves: anything that breaks the pattern. */
    fun onOther() {
        last = null
        awaiting = null
    }
}
