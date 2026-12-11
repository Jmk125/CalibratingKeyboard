package com.calibratingkeyboard.core

/**
 * Guided calibration: the app shows a phrase, the user taps each character in turn (letters,
 * spaces, commas and full stops), and every tap is recorded against the key that was *asked
 * for* — so the data is unambiguous, unlike normal typing where we'd have to guess.
 */
class CalibrationSession(
    private val model: TouchModel,
    phrases: List<String> = defaultPhrases(),
    seed: Long = System.nanoTime(),
) {
    private val queue = phrases.shuffled(kotlin.random.Random(seed)).map { it.lowercase() }
    private var phraseIndex = 0
    private var pos = 0

    /** The phrase currently being typed. */
    val phrase: String get() = queue[phraseIndex % queue.size]

    /** Index into [phrase] of the next character to tap. */
    val position: Int get() = pos

    /** Learn id of the key to tap next ("a", "space", "comma", "period"...). */
    val expected: String get() = targetId(phrase[pos])!!

    /** Number of phrases fully completed. */
    var completedPhrases = 0
        private set

    init { skipNonTargets() }

    /**
     * Register a tap at ([x], [y]) in key units for the expected key, then advance.
     * Returns false if the tap was too far from the key to be a genuine attempt
     * (it's ignored and the same key is asked for again).
     */
    fun onTouch(x: Double, y: Double): Boolean {
        val accepted = model.learn(expected, x, y)
        if (accepted) { pos++; skipNonTargets() }
        return accepted
    }

    private fun skipNonTargets() {
        while (true) {
            if (pos >= phrase.length) {
                completedPhrases++
                phraseIndex++
                pos = 0
            }
            if (targetId(phrase[pos]) != null) return
            pos++
        }
    }

    companion object {
        fun defaultPhrases() = listOf(
            "the quick brown fox jumps over the lazy dog.",
            "pack my box with five dozen liquor jugs, please.",
            "how vexingly quick daft zebras jump.",
            "sphinx of black quartz, judge my vow.",
            "jackdaws love my big sphinx of quartz.",
            "the five boxing wizards jump quickly.",
            "bright vixens jump, dozy fowl quack.",
            "we promptly judged antique ivory buckles.",
            "a quart jar of oil mixed with zinc oxide.",
            "crazy fredrick bought many very exquisite opal jewels.",
            "can you bring a new big book back by noon.",
            "maybe not, but then again, maybe so.",
        )
    }
}

/** The key id to tap for a character in a calibration/test phrase, or null if it's not tappable. */
internal fun targetId(c: Char): String? = when {
    c in 'a'..'z' -> c.toString()
    c == ' ' -> "space"
    c == ',' -> "comma"
    c == '.' -> "period"
    else -> null
}
