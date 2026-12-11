package com.calibratingkeyboard.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Learns, per physical key position, where *this user's* touches actually land relative to
 * where the key is drawn. Letters, space, enter, punctuation... everything is learned the same
 * way, keyed by [KeyShape.learnId].
 *
 * Each key keeps a running mean of (touch - nominal centre). To cope with keys that have few
 * samples, a key's offset is blended with the average offset across all keys ("you tap low on
 * everything") using [priorStrength] pseudo-samples. Old data fades slowly (rate floor
 * [minRate]) so the model follows changes in grip or posture.
 */
class TouchModel(
    private val priorStrength: Double = 4.0,
    private val maxOffset: Double = 0.7,
    private val minRate: Double = 0.03,
    private val outlierMargin: Double = 0.8,
) {
    private class Stat(var n: Double = 0.0, var dx: Double = 0.0, var dy: Double = 0.0)

    private val stats = HashMap<String, Stat>()
    private val global = Stat()

    /** Total number of (weighted) samples learned so far. */
    val sampleCount: Double get() = global.n

    /** Record that a touch at ([x], [y]) was meant for the key [id]. Returns false if rejected as an outlier. */
    fun learn(id: String, x: Double, y: Double, weight: Double = 1.0): Boolean {
        val key = KeyboardLayout.home(id) ?: return false
        val dx = x - key.cx
        val dy = y - key.cy
        if (abs(dx) > key.hw + outlierMargin || abs(dy) > key.hh + outlierMargin) return false
        update(stats.getOrPut(id) { Stat() }, dx, dy, weight)
        update(global, dx, dy, weight)
        return true
    }

    fun learn(char: Char, x: Double, y: Double, weight: Double = 1.0) = learn(char.lowercaseChar().toString(), x, y, weight)

    private fun update(s: Stat, dx: Double, dy: Double, w: Double) {
        s.n += w
        val rate = max(w / s.n, minRate * w)
        s.dx += rate * (dx - s.dx)
        s.dy += rate * (dy - s.dy)
    }

    /** Learned offset (dx, dy) for a key: shrunk towards the global offset, then clamped. */
    fun offset(id: String): Pair<Double, Double> {
        val g = globalOffset()
        val s = stats[id] ?: return g
        val total = s.n + priorStrength
        return clamp((s.n * s.dx + priorStrength * g.first) / total, (s.n * s.dy + priorStrength * g.second) / total)
    }

    fun offset(char: Char) = offset(char.lowercaseChar().toString())

    /**
     * Manually move where a key listens for touches by ([dx], [dy]) key units, on top of whatever
     * has been learned. (Later learning can still gradually pull it back, as it should if the
     * manual change was wrong.)
     */
    fun nudge(id: String, dx: Double, dy: Double) {
        if (KeyboardLayout.home(id) == null) return
        val s = stats.getOrPut(id) { Stat() }
        // Give the key enough weight that the change isn't diluted by shrinkage towards the global offset.
        if (s.n < 8.0) { global.n += 8.0 - s.n; s.n = 8.0 }
        val k = (s.n + priorStrength) / s.n
        s.dx += dx * k
        s.dy += dy * k
        val len = hypot(s.dx, s.dy)
        val cap = maxOffset * 1.5
        if (len > cap) { s.dx *= cap / len; s.dy *= cap / len }
    }

    /** Forget everything specific to one key (it falls back to your overall tendency). */
    fun resetKey(id: String) { stats.remove(id) }

    /** Your overall tendency across all keys, in key units (shrunk towards zero while data is thin). */
    fun globalOffset(): Pair<Double, Double> {
        val f = global.n / (global.n + 6.0)
        return clamp(global.dx * f, global.dy * f)
    }

    private fun clamp(dx: Double, dy: Double): Pair<Double, Double> {
        val len = hypot(dx, dy)
        if (len <= maxOffset) return dx to dy
        val k = maxOffset / len
        return dx * k to dy * k
    }

    /** Where this user's touches for [key] are expected to land. */
    fun learnedCenter(key: KeyShape): Pair<Double, Double> {
        val (dx, dy) = offset(key.learnId)
        return key.cx + dx to key.cy + dy
    }

    /** The key on [layer] whose learned area the touch is closest to (distance measured in key sizes). */
    fun decode(layer: Layer, x: Double, y: Double): KeyShape {
        var best: KeyShape? = null
        var bestD = Double.MAX_VALUE
        for (k in KeyboardLayout.keys(layer)) {
            val (cx, cy) = learnedCenter(k)
            val nx = (x - cx) / k.hw
            val ny = (y - cy) / k.hh
            val d = nx * nx + ny * ny
            if (d < bestD) { bestD = d; best = k }
        }
        return best!!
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
            if (p.size != 4 || p[0].isEmpty()) continue
            val n = p[1].toDoubleOrNull() ?: continue
            val dx = p[2].toDoubleOrNull() ?: continue
            val dy = p[3].toDoubleOrNull() ?: continue
            if (!n.isFinite() || !dx.isFinite() || !dy.isFinite()) continue
            val target = if (p[0] == "*") global else {
                if (KeyboardLayout.home(p[0]) == null) continue
                stats.getOrPut(p[0]) { Stat() }
            }
            target.n = max(0.0, min(n, 1e6)); target.dx = dx; target.dy = dy
        }
    }
}

/** Turns raw touch positions (in key units) into keys, using the learned [TouchModel]. */
class KeyboardDecoder(private val model: TouchModel) {
    fun decode(layer: Layer, x: Double, y: Double): KeyShape =
        model.decode(layer, x.coerceIn(0.0, KeyboardLayout.WIDTH - 1e-6), y.coerceIn(0.0, KeyboardLayout.HEIGHT - 1e-6))
}
