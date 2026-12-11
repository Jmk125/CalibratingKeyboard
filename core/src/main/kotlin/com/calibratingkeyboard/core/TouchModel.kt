package com.calibratingkeyboard.core

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Learns, per letter key, where *this user's* touches actually land relative to where the
 * key is drawn.
 *
 * Each key keeps a running mean of (touch - nominal centre). To cope with keys that have
 * few samples, a key's offset is blended with the average offset across all keys
 * ("you tap low on everything") using [priorStrength] pseudo-samples. Old data fades
 * slowly (rate floor [minRate]) so the model follows changes in grip or posture.
 */
class TouchModel(
    private val priorStrength: Double = 4.0,
    private val maxOffset: Double = 0.6,
    private val minRate: Double = 0.03,
    private val outlierRadius: Double = 1.3,
) {
    private class Stat(var n: Double = 0.0, var dx: Double = 0.0, var dy: Double = 0.0)

    private val stats = HashMap<Char, Stat>()
    private val global = Stat()

    /** Total number of (weighted) samples learned so far. */
    val sampleCount: Double get() = global.n

    /** Record that a touch at ([x], [y]) was meant for [char]. Returns false if rejected as an outlier. */
    fun learn(char: Char, x: Double, y: Double, weight: Double = 1.0): Boolean {
        val key = KeyboardLayout.letter(char) ?: return false
        val dx = x - key.cx
        val dy = y - key.cy
        if (hypot(dx, dy) > outlierRadius) return false
        update(stats.getOrPut(key.char) { Stat() }, dx, dy, weight)
        update(global, dx, dy, weight)
        return true
    }

    private fun update(s: Stat, dx: Double, dy: Double, w: Double) {
        s.n += w
        val rate = max(w / s.n, minRate * w)
        s.dx += rate * (dx - s.dx)
        s.dy += rate * (dy - s.dy)
    }

    /** Learned offset (dx, dy) for a key: shrunk towards the global offset, then clamped. */
    fun offset(char: Char): Pair<Double, Double> {
        val g = shrunkGlobal()
        val s = stats[char.lowercaseChar()] ?: return g
        val total = s.n + priorStrength
        val dx = (s.n * s.dx + priorStrength * g.first) / total
        val dy = (s.n * s.dy + priorStrength * g.second) / total
        return clamp(dx, dy)
    }

    private fun shrunkGlobal(): Pair<Double, Double> {
        // Shrink the global mean towards zero while it's based on little data.
        val f = global.n / (global.n + 6.0)
        return clamp(global.dx * f, global.dy * f)
    }

    private fun clamp(dx: Double, dy: Double): Pair<Double, Double> {
        val len = hypot(dx, dy)
        if (len <= maxOffset) return dx to dy
        val k = maxOffset / len
        return dx * k to dy * k
    }

    /** Where this user's touches for [char] are expected to land. */
    fun learnedCenter(char: Char): Pair<Double, Double> {
        val key = KeyboardLayout.letter(char)!!
        val (dx, dy) = offset(char)
        return key.cx + dx to key.cy + dy
    }

    /** The letter whose learned centre is nearest to ([x], [y]). */
    fun decodeLetter(x: Double, y: Double): Char {
        var best = 'q'
        var bestD = Double.MAX_VALUE
        for (k in KeyboardLayout.letters) {
            val (cx, cy) = learnedCenter(k.char)
            val d = (x - cx) * (x - cx) + (y - cy) * (y - cy)
            if (d < bestD) { bestD = d; best = k.char }
        }
        return best
    }

    fun reset() { stats.clear(); global.n = 0.0; global.dx = 0.0; global.dy = 0.0 }

    // --- persistence: a tiny text format, no dependencies -------------------------------

    fun serialize(): String = buildString {
        append("v1\n")
        append("*,${global.n},${global.dx},${global.dy}\n")
        for ((c, s) in stats) append("$c,${s.n},${s.dx},${s.dy}\n")
    }

    fun load(text: String?) {
        reset()
        if (text.isNullOrBlank()) return
        val lines = text.lines()
        if (lines.firstOrNull() != "v1") return
        for (line in lines.drop(1)) {
            val p = line.split(',')
            if (p.size != 4 || p[0].length != 1) continue
            val n = p[1].toDoubleOrNull() ?: continue
            val dx = p[2].toDoubleOrNull() ?: continue
            val dy = p[3].toDoubleOrNull() ?: continue
            if (!n.isFinite() || !dx.isFinite() || !dy.isFinite()) continue
            val target = if (p[0] == "*") global else stats.getOrPut(p[0][0]) { Stat() }
            target.n = max(0.0, min(n, 1e6)); target.dx = dx; target.dy = dy
        }
    }
}

/** What a touch resolved to. */
sealed class Hit {
    data class Letter(val char: Char) : Hit()
    data class Special(val id: String) : Hit()
}

/** Turns raw touch positions (in key units) into keys, using the learned [TouchModel]. */
class KeyboardDecoder(private val model: TouchModel) {
    fun decode(x: Double, y: Double): Hit {
        val cx = x.coerceIn(0.0, KeyboardLayout.WIDTH - 1e-6)
        val cy = y.coerceIn(0.0, KeyboardLayout.HEIGHT - 1e-6)
        KeyboardLayout.special(cx, cy)?.let { return Hit.Special(it.id) }
        return Hit.Letter(model.decodeLetter(cx, cy))
    }
}
