package com.calibratingkeyboard.core

/**
 * Learns while you type normally, with no calibration screen.
 *
 * Heuristic: if you tap a key, immediately hit backspace, and then tap a *different* key that
 * the first touch landed close to (just outside its edge), the first touch was probably an
 * inaccurate attempt at the second key. We feed that touch to the model as evidence for the
 * corrected key, at reduced weight since the guess can be wrong (a plain typo looks the same).
 */
class PassiveLearner(
    private val model: TouchModel,
    private val weight: Double = 0.35,
    private val maxMissDistance: Double = 0.6,
) {
    private data class Tap(val learnId: String, val x: Double, val y: Double)

    private var last: Tap? = null
    private var awaiting: Tap? = null

    /** A key that types something was tapped (not backspace). [learnId] is its [KeyShape.learnId]. */
    fun onKey(learnId: String, x: Double, y: Double) {
        val pending = awaiting
        val home = KeyboardLayout.home(learnId)
        if (pending != null && home != null && pending.learnId != learnId &&
            KeyboardLayout.distanceToKey(home, pending.x, pending.y) <= maxMissDistance
        ) {
            model.learn(learnId, pending.x, pending.y, weight)
        }
        awaiting = null
        last = Tap(learnId, x, y)
    }

    fun onBackspace() {
        awaiting = last
        last = null
    }

    /** Cursor moves, layer switches, anything that breaks the pattern. */
    fun onOther() {
        last = null
        awaiting = null
    }
}
