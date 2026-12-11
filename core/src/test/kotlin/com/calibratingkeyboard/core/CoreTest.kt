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
        fun tap(c: Char): Pair<Double, Double> {
            val k = KeyboardLayout.letter(c)!!
            return k.cx + biasX + rnd.nextGaussian() * noise to k.cy + biasY + rnd.nextGaussian() * noise
        }
    }

    private fun accuracy(model: TouchModel, user: FakeUser, n: Int = 3000): Double {
        val dec = KeyboardDecoder(model)
        val letters = KeyboardLayout.letters.map { it.char }
        val rnd = Random(99)
        var ok = 0
        repeat(n) {
            val c = letters[rnd.nextInt(letters.size)]
            val (x, y) = user.tap(c)
            if (dec.decode(x, y) == Hit.Letter(c)) ok++
        }
        return ok.toDouble() / n
    }

    @Test fun layoutHasAll26Letters() {
        assertEquals(26, KeyboardLayout.letters.size)
        assertEquals(26, KeyboardLayout.letters.map { it.char }.toSet().size)
    }

    @Test fun untrainedModelBehavesLikeNormalKeyboard() {
        val dec = KeyboardDecoder(TouchModel())
        for (k in KeyboardLayout.letters) assertEquals(Hit.Letter(k.char), dec.decode(k.cx, k.cy))
        assertEquals(Hit.Special(KeyboardLayout.SPACE), dec.decode(4.0, 3.5 * KeyboardLayout.ROW_PITCH))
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

    @Test fun learnedOffsetMatchesUserBias() {
        val user = FakeUser(0.2, -0.3, 0.05, 2)
        val model = TouchModel()
        repeat(200) { for (k in KeyboardLayout.letters) { val (x, y) = user.tap(k.char); model.learn(k.char, x, y) } }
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
            p.onLetter('n', n.cx - 0.2, n.cy)
            p.onBackspace()
            p.onLetter('b', b.cx, b.cy)
        }
        assertTrue(model.sampleCount > 0)
        assertTrue(model.offset('b').first > 0.2, "b should shift right toward where taps land")
    }

    @Test fun passiveLearnerIgnoresDistantCorrections() {
        val model = TouchModel()
        val p = PassiveLearner(model)
        p.onLetter('q', 0.5, 0.6); p.onBackspace(); p.onLetter('m', 8.0, 3.0)
        assertEquals(0.0, model.sampleCount)
    }

    @Test fun calibrationSessionWalksThroughPhraseSkippingSpaces() {
        val model = TouchModel()
        val s = CalibrationSession(model, listOf("a b"), seed = 1)
        assertEquals('a', s.expected)
        val a = KeyboardLayout.letter('a')!!
        assertTrue(s.onTouch(a.cx, a.cy))
        assertEquals('b', s.expected)
        assertFalse(s.onTouch(0.0, 0.0), "wild tap rejected, same letter requested")
        assertEquals('b', s.expected)
    }
}
