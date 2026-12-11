package com.calibratingkeyboard.core

/** One recorded tap: which key was asked for, and where the finger landed (key units). */
data class Tap(val expected: String, val x: Double, val y: Double)

/** A (key you meant) → (key a regular keyboard would have typed) mix-up, and how often. */
data class Fix(val expected: String, val regularPick: String, val count: Int)

data class Comparison(
    val taps: Int,
    val regularMistakes: Int,
    val calibratedMistakes: Int,
    /** Taps a regular keyboard got wrong that the calibrated one got right. */
    val fixed: Int,
    /** Taps a regular keyboard got right that the calibrated one got wrong. */
    val introduced: Int,
    val topFixes: List<Fix>,
) {
    val regularRate get() = if (taps == 0) 0.0 else regularMistakes.toDouble() / taps
    val calibratedRate get() = if (taps == 0) 0.0 else calibratedMistakes.toDouble() / taps

    /** Fraction of the regular keyboard's mistakes that went away (negative if calibration made it worse); null if it made none. */
    val reduction: Double? get() = if (regularMistakes == 0) null else (regularMistakes - calibratedMistakes).toDouble() / regularMistakes
}

/**
 * A held-out typing test. The user types fresh phrases on a plain keyboard; nothing is learned
 * from these taps. Afterwards the *same* taps are replayed through a regular keyboard and
 * through the calibrated one, so the comparison is paired and fair.
 */
class TypingTest(phrases: List<String> = defaultPhrases(), seed: Long = System.nanoTime()) {
    private val queue = phrases.shuffled(kotlin.random.Random(seed)).map { it.lowercase() }
    private var phraseIndex = 0
    private var pos = 0
    private val recorded = ArrayList<Tap>()

    val taps: List<Tap> get() = recorded
    var finished = false
        private set

    /** Total number of taps the whole test needs. */
    val totalTaps = queue.sumOf { p -> p.count { targetId(it) != null } }

    val phrase: String get() = queue[phraseIndex.coerceAtMost(queue.size - 1)]
    val position: Int get() = pos
    val expected: String get() = targetId(phrase[pos])!!

    init { skipNonTargets() }

    fun onTouch(x: Double, y: Double) {
        if (finished) return
        recorded += Tap(expected, x, y)
        pos++
        skipNonTargets()
    }

    private fun skipNonTargets() {
        while (!finished) {
            if (pos >= phrase.length) {
                phraseIndex++
                pos = 0
                if (phraseIndex >= queue.size) { finished = true; return }
            }
            if (targetId(phrase[pos]) != null) return
            pos++
        }
    }

    fun compare(calibrated: TouchModel, regular: TouchModel = TouchModel()) = compare(recorded, calibrated, regular)

    companion object {
        fun defaultPhrases() = listOf(
            "we will meet you at the park, then go home.",
            "please send me the file by friday.",
            "my brother bought a very cheap jacket.",
            "just wait, the boxes should arrive soon.",
        )

        /** A test of at least [targetTaps] taps, drawn from a pool of everyday sentences (repeating only if needed). */
        fun ofLength(targetTaps: Int, seed: Long = System.nanoTime()): TypingTest {
            val rnd = kotlin.random.Random(seed)
            val chosen = ArrayList<String>()
            var taps = 0
            while (taps < targetTaps) {
                for (p in pool.shuffled(rnd)) {
                    chosen += p
                    taps += p.count { targetId(it.lowercaseChar()) != null }
                    if (taps >= targetTaps) break
                }
            }
            return TypingTest(chosen, seed)
        }

        private val pool = defaultPhrases() + listOf(
            "i think we should leave early, before the rain starts.",
            "could you pick up some bread, milk, and eggs.",
            "the meeting moved to tuesday at nine.",
            "thanks so much for helping me yesterday.",
            "she quickly packed her bags and left.",
            "what time does the next bus arrive.",
            "my phone is almost out of battery.",
            "let me know if anything changes, okay.",
            "we found a small cafe near the old bridge.",
            "he jumped over the fence and ran away.",
            "i will call you back in a few minutes.",
            "the weather is nice today, so let us walk.",
            "do you want to grab lunch around noon.",
            "please remember to lock the door when you go.",
            "this is a great way to practice typing.",
            "four zebras quietly vexed the jolly king.",
            "every morning, we walk the dog by the lake.",
            "she sold seashells by the shore, quite happily.",
            "no worries, i can handle that tomorrow.",
            "just checking in to see how you are doing.",
            "my favorite movie starts at seven tonight.",
            "the package should be here by next week.",
            "i forgot my keys, so i had to wait outside.",
            "can we reschedule for later this afternoon.",
            "good luck on your exam, you will do well.",
            "please bring a jacket, it gets cold at night.",
        )

        fun compare(taps: List<Tap>, calibrated: TouchModel, regular: TouchModel = TouchModel()): Comparison {
            val reg = KeyboardDecoder(regular)
            val cal = KeyboardDecoder(calibrated)
            var regBad = 0; var calBad = 0; var fixed = 0; var introduced = 0
            val fixes = HashMap<Pair<String, String>, Int>()
            for (t in taps) {
                val r = reg.decode(Layer.LETTERS, t.x, t.y).learnId
                val c = cal.decode(Layer.LETTERS, t.x, t.y).learnId
                val rBad = r != t.expected
                val cBad = c != t.expected
                if (rBad) regBad++
                if (cBad) calBad++
                if (rBad && !cBad) { fixed++; fixes.merge(t.expected to r, 1, Int::plus) }
                if (!rBad && cBad) introduced++
            }
            val top = fixes.entries.sortedByDescending { it.value }.take(5).map { Fix(it.key.first, it.key.second, it.value) }
            return Comparison(taps.size, regBad, calBad, fixed, introduced, top)
        }
    }
}
