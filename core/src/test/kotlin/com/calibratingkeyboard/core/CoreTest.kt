package com.calibratingkeyboard.core

import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoreTest {
    /** A synthetic user whose touches are systematically shifted and noisy. */
    private class FakeUser(val biasX: Double, val biasY: Double, val noise: Double, seed: Long) {
        private val rnd = Random(seed)
        fun tap(c: Char) = tap(c.toString())
        fun tap(id: String): Pair<Double, Double> {
            val k = KeyboardLayout.home(id)!!
            return k.cx + biasX + rnd.nextGaussian() * noise to k.cy + biasY + rnd.nextGaussian() * noise
        }
    }

    private fun accuracy(model: TouchModel, user: FakeUser, n: Int = 3000): Double {
        val dec = KeyboardDecoder(model)
        val letters = KeyboardLayout.letters.map { it.char!! }
        val rnd = Random(99)
        var ok = 0
        repeat(n) {
            val c = letters[rnd.nextInt(letters.size)]
            val (x, y) = user.tap(c)
            if (dec.decode(Layer.LETTERS, x, y).id == c.toString()) ok++
        }
        return ok.toDouble() / n
    }

    @Test fun typingTestShowsCalibratedKeyboardMakesFewerMistakes() {
        val user = FakeUser(biasX = 0.30, biasY = 0.40, noise = 0.16, seed = 11)
        val model = TouchModel()
        val cal = CalibrationSession(model, seed = 1)
        repeat(450) { val (x, y) = user.tap(cal.expected); cal.onTouch(x, y) }
        val before = model.serialize()

        val test = TypingTest(seed = 2)
        var n = 0
        while (!test.finished) { val (x, y) = user.tap(test.expected); test.onTouch(x, y); n++ }
        assertEquals(test.totalTaps, n)
        assertEquals(n, test.taps.size)
        assertEquals(before, model.serialize(), "test must not train the model")

        val c = test.compare(model)
        println("typing test: ${c.regularMistakes}/${c.taps} regular vs ${c.calibratedMistakes}/${c.taps} calibrated, reduction=${c.reduction}, fixes=${c.topFixes}")
        assertTrue(c.calibratedMistakes < c.regularMistakes)
        assertEquals(c.regularMistakes - c.calibratedMistakes, c.fixed - c.introduced)
    }

    @Test fun testLengthsReachTheirTarget() {
        for (target in listOf(150, 500, 1200)) {
            val t = TypingTest.ofLength(target, seed = 3)
            assertTrue(t.totalTaps >= target && t.totalTaps < target + 60, "target $target got ${t.totalTaps}")
            var n = 0
            while (!t.finished) { t.onTouch(1.0, 1.0); n++ }
            assertEquals(t.totalTaps, n)
        }
    }

    @Test fun manualNudgeMovesKeyAndResetUndoesIt() {
        val model = TouchModel()
        model.nudge("b", 0.2, -0.1)
        val (dx, dy) = model.offset("b")
        assertEquals(0.2, dx, 0.02)
        assertEquals(-0.1, dy, 0.02)
        model.nudge("b", 0.1, 0.0)
        assertEquals(0.3, model.offset("b").first, 0.03)
        // other keys are barely affected
        assertTrue(kotlin.math.abs(model.offset("q").first) < 0.05)
        model.resetKey("b")
        assertEquals(0.0, model.offset("b").first, 0.05)
        // huge nudges stay bounded
        repeat(100) { model.nudge("g", 0.2, 0.0) }
        assertTrue(model.offset("g").first <= 0.71)
    }

    @Test fun layoutHasAll26Letters() {
        assertEquals(26, KeyboardLayout.letters.size)
        assertEquals(26, KeyboardLayout.letters.map { it.char!! }.toSet().size)
    }

    @Test fun untrainedModelBehavesLikeNormalKeyboard() {
        val dec = KeyboardDecoder(TouchModel())
        for (layer in Layer.values()) for (k in KeyboardLayout.keys(layer)) assertEquals(k.id, dec.decode(layer, k.cx, k.cy).id)
        assertEquals("space", dec.decode(Layer.LETTERS, 4.0, 3.5 * KeyboardLayout.ROW_PITCH).id)
    }

    @Test fun calibrationImprovesAccuracyForBiasedUser() {
        val user = FakeUser(biasX = 0.30, biasY = 0.40, noise = 0.16, seed = 1)
        val untrained = TouchModel()
        val before = accuracy(untrained, user)

        val model = TouchModel()
        val session = CalibrationSession(model, seed = 5)
        repeat(400) { val (x, y) = user.tap(session.expected); session.onTouch(x, y) }
        val after = accuracy(model, user)

        println("accuracy before=$before after=$after")
        assertTrue((1 - after) < (1 - before) / 2, "expected error rate to at least halve, got $before -> $after")
        assertTrue(after > 0.9)
    }

    @Test fun spaceBarLearnsAndBoundaryMoves() {
        // A user who taps the space bar too high, landing in the row of B/N.
        val space = KeyboardLayout.home("space")!!
        val rnd = Random(4)
        val model = TouchModel()
        val dec = KeyboardDecoder(model)
        fun tapY() = space.cy - 0.62 + rnd.nextGaussian() * 0.08
        fun missRate(): Double {
            var miss = 0
            repeat(500) { if (dec.decode(Layer.LETTERS, 4.5 + rnd.nextGaussian(), tapY()).id != "space") miss++ }
            return miss / 500.0
        }
        val before = missRate()
        repeat(40) { model.learn("space", 4.5 + rnd.nextGaussian(), tapY()) }
        val after = missRate()
        println("space miss before=$before after=$after")
        assertTrue(after < before / 2, "space misses should drop: $before -> $after")
    }

    @Test fun symbolKeysShareOffsetsWithLettersInSamePosition() {
        val model = TouchModel()
        val q = KeyboardLayout.letter('q')!!
        repeat(20) { model.learn('q', q.cx + 0.3, q.cy) }
        val one = KeyboardLayout.keys(Layer.SYMBOLS).first { it.id == "1" }
        assertEquals(model.offset('q'), model.offset(one.learnId))
    }

    @Test fun layersAreComplete() {
        for (l in Layer.values()) {
            val ids = KeyboardLayout.keys(l).map { it.id }
            assertEquals(ids.size, ids.toSet().size, "duplicate ids in $l")
            for (must in listOf("space", "enter", "backspace", "comma", "period")) assertTrue(must in ids)
        }
        assertTrue(KeyboardLayout.keys(Layer.SYMBOLS).any { it.id == "?" })
        assertTrue(KeyboardLayout.keys(Layer.SYMBOLS).any { it.id == "!" })
    }

    @Test fun learnedOffsetMatchesUserBias() {
        val user = FakeUser(0.2, -0.3, 0.05, 2)
        val model = TouchModel()
        repeat(200) { for (k in KeyboardLayout.letters) { val (x, y) = user.tap(k.char!!); model.learn(k.char!!, x, y) } }
        val (dx, dy) = model.offset('g')
        assertEquals(0.2, dx, 0.05)
        assertEquals(-0.3, dy, 0.05)
    }

    @Test fun outliersAreRejected() {
        val model = TouchModel()
        assertFalse(model.learn('b', 0.0, 0.0))
        assertEquals(0.0, model.sampleCount)
    }

    @Test fun sparseKeysBorrowFromGlobalBias() {
        val user = FakeUser(0.0, 0.35, 0.05, 3)
        val model = TouchModel()
        repeat(60) { for (c in "asdfghjkl") { val (x, y) = user.tap(c); model.learn(c, x, y) } }
        // 'q' was never practised but should still lean downward.
        assertTrue(model.offset('q').second > 0.1)
    }

    @Test fun serializationRoundTrips() {
        val model = TouchModel()
        model.learn('b', 5.6, 3.0 * 0.5 + 2.0); model.learn('b', 5.6, 3.0)
        val copy = TouchModel().also { it.load(model.serialize()) }
        assertEquals(model.offset('b'), copy.offset('b'))
        TouchModel().load("garbage")  // must not throw
    }

    @Test fun passiveLearnerUsesBackspaceCorrection() {
        val model = TouchModel()
        val p = PassiveLearner(model)
        val b = KeyboardLayout.letter('b')!!
        val n = KeyboardLayout.letter('n')!!
        repeat(30) {
            // User aims at B but lands on N's area, deletes, taps B properly.
            p.onKey("n", n.cx - 0.2, n.cy)
            p.onBackspace()
            p.onKey("b", b.cx, b.cy)
        }
        assertTrue(model.sampleCount > 0)
        assertTrue(model.offset('b').first > 0.2, "b should shift right toward where taps land")
    }

    @Test fun passiveLearnerIgnoresDistantCorrections() {
        val model = TouchModel()
        val p = PassiveLearner(model)
        p.onKey("q", 0.5, 0.6); p.onBackspace(); p.onKey("m", 8.0, 3.0)
        assertEquals(0.0, model.sampleCount)
    }

    @Test fun calibrationSessionWalksThroughPhrase() {
        val model = TouchModel()
        val s = CalibrationSession(model, listOf("a b"), seed = 1)
        assertEquals("a", s.expected)
        val a = KeyboardLayout.letter('a')!!
        assertTrue(s.onTouch(a.cx, a.cy))
        assertEquals("space", s.expected)
        val sp = KeyboardLayout.home("space")!!
        assertTrue(s.onTouch(sp.cx, sp.cy))
        assertEquals("b", s.expected)
        assertFalse(s.onTouch(0.0, 0.0), "wild tap rejected, same key requested")
        assertEquals("b", s.expected)
    }
}
