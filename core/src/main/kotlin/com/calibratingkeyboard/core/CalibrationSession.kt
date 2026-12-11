package com.calibratingkeyboard.core

/**
 * Guided calibration: the app shows a phrase, the user taps each letter in turn, and every
 * tap is recorded against the letter that was *asked for* — so the data is unambiguous,
 * unlike normal typing where we'd have to guess what was intended.
 */
class CalibrationSession(
    private val model: TouchModel,
    phrases: List<String> = defaultPhrases(),
    seed: Long = System.nanoTime(),
) {
    private val queue = phrases.shuffled(kotlin.random.Random(seed))
        .map { it.lowercase() }
    private var phraseIndex = 0
    private var pos = 0

    /** The phrase currently being typed (spaces included for display). */
    val phrase: String get() = queue[phraseIndex % queue.size]

    /** Index into [phrase] of the next letter to tap. */
    val position: Int get() = pos

    val expected: Char get() = phrase[pos]

    /** Number of phrases fully completed. */
    var completedPhrases = 0
        private set

    init { skipNonLetters() }

    /**
     * Register a tap at ([x], [y]) in key units for the expected letter, then advance.
     * Returns false if the tap was too far from the expected key to be a genuine attempt
     * (it's ignored and the same letter is asked for again).
     */
    fun onTouch(x: Double, y: Double): Boolean {
        val accepted = model.learn(expected, x, y)
        if (accepted) advance()
        return accepted
    }

    private fun advance() {
        pos++
        skipNonLetters()
    }

    private fun skipNonLetters() {
        while (true) {
            if (pos >= phrase.length) {
                completedPhrases++
                phraseIndex++
                pos = 0
            }
            if (phrase[pos].isLetter()) return
            pos++
        }
    }

    companion object {
        fun defaultPhrases() = listOf(
            "the quick brown fox jumps over the lazy dog",
            "pack my box with five dozen liquor jugs",
            "how vexingly quick daft zebras jump",
            "sphinx of black quartz judge my vow",
            "jackdaws love my big sphinx of quartz",
            "the five boxing wizards jump quickly",
            "bright vixens jump dozy fowl quack",
            "we promptly judged antique ivory buckles",
            "a quart jar of oil mixed with zinc oxide",
            "crazy fredrick bought many very exquisite opal jewels",
        )
    }
}
