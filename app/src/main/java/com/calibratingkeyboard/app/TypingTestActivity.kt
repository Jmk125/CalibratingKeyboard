package com.calibratingkeyboard.app

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.calibratingkeyboard.core.Comparison
import com.calibratingkeyboard.core.KeyShape
import com.calibratingkeyboard.core.TouchModel
import com.calibratingkeyboard.core.TypingTest
import kotlin.math.roundToInt

/**
 * Held-out typing test. You type a few fresh phrases on a plain-looking keyboard (nothing is
 * learned from them). Then the exact same taps are replayed through a regular keyboard and
 * through your calibrated one, and the mistakes are counted for each.
 */
class TypingTestActivity : Activity(), KeyboardView.Listener {
    private lateinit var store: ModelStore
    private lateinit var calibrated: TouchModel
    private lateinit var test: TypingTest
    private lateinit var keyboard: KeyboardView
    private lateinit var root: LinearLayout
    private lateinit var phraseView: TextView
    private lateinit var statusView: TextView
    companion object { const val EXTRA_TAPS = "taps" }

    private val pad get() = (16 * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ModelStore(this)
        calibrated = store.load()
        start()
    }

    private fun start() {
        test = TypingTest.ofLength(intent.getIntExtra(EXTRA_TAPS, 150))
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        top.addView(TextView(this).apply { text = "Typing test (about ${intent.getIntExtra(EXTRA_TAPS, 150)} taps)"; textSize = 24f; typeface = Typeface.DEFAULT_BOLD })
        top.addView(TextView(this).apply {
            text = "Type the highlighted letters as you normally would. Nothing is learned from this " +
                "test, and the keyboard shows no adjustments. At the end we replay your exact taps on " +
                "a regular keyboard and on your calibrated one."
            setPadding(0, pad / 2, 0, pad / 2)
        })
        phraseView = TextView(this).apply { textSize = 22f; typeface = Typeface.MONOSPACE; setPadding(0, pad / 2, 0, pad / 2) }
        top.addView(phraseView)
        statusView = TextView(this)
        top.addView(statusView)
        top.addView(Button(this).apply { text = "Cancel"; setOnClickListener { finish() } })

        // The on-screen keyboard here is deliberately a plain one (empty model), no feedback on right/wrong.
        keyboard = KeyboardView(this, TouchModel(), store.theme).apply { listener = this@TypingTestActivity }

        root.addView(top)
        root.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f))
        root.addView(keyboard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        setContentView(root)
        refresh()
    }

    override fun onKeyDown(pointerId: Int, key: KeyShape, ux: Double, uy: Double) {
        test.onTouch(ux, uy)
        if (test.finished) showResults() else refresh()
    }

    override fun onKeyUp(pointerId: Int, key: KeyShape) {}

    private fun refresh() {
        phraseView.text = highlightedPhrase(test.phrase, test.position)
        statusView.text = "${test.taps.size} / ${test.totalTaps} taps"
    }

    private fun pct(x: Double) = "${"%.1f".format(x * 100)}%"

    private fun showResults() {
        val c: Comparison = test.compare(calibrated)
        store.addResult(c.taps, c.regularMistakes, c.calibratedMistakes)

        val headline = when {
            c.regularMistakes == 0 && c.calibratedMistakes == 0 -> "No mistakes on either keyboard — you're already accurate!"
            c.reduction == null -> "Calibration introduced ${c.calibratedMistakes} mistakes where a regular keyboard had none."
            c.reduction!! > 0 -> "${(c.reduction!! * 100).roundToInt()}% fewer typos"
            c.reduction == 0.0 -> "No difference this time"
            else -> "Calibration did worse this time (${(-c.reduction!! * 100).roundToInt()}% more typos)"
        }

        val detail = buildString {
            append("Out of ${c.taps} taps:\n\n")
            append("Regular keyboard:  ${c.regularMistakes} mistakes (${pct(c.regularRate)})\n")
            append("Your calibration:  ${c.calibratedMistakes} mistakes (${pct(c.calibratedRate)})\n\n")
            append("Fixed by calibration: ${c.fixed}\n")
            append("Newly broken by it: ${c.introduced}\n")
            if (c.topFixes.isNotEmpty()) {
                append("\nBiggest fixes (what you meant → what a regular keyboard typed):\n")
                for (f in c.topFixes) append("  ${f.expected} → ${f.regularPick}   ×${f.count}\n")
            }
            if (c.taps < 100) append("\n(Small sample — treat with caution.)")
            append("\nThis is measured on taps the keyboard never learned from, so it's a fair test. " +
                "Results vary run to run; repeat for a better picture.")
        }

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        col.addView(TextView(this).apply { text = "Results"; textSize = 24f; typeface = Typeface.DEFAULT_BOLD })
        col.addView(TextView(this).apply {
            text = headline; textSize = 28f; typeface = Typeface.DEFAULT_BOLD; setPadding(0, pad, 0, pad)
        })
        col.addView(TextView(this).apply { text = detail; typeface = Typeface.MONOSPACE; textSize = 14f })
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, pad, 0, 0)
            addView(Button(this@TypingTestActivity).apply { text = "Run again"; setOnClickListener { start() } })
            addView(Button(this@TypingTestActivity).apply { text = "Done"; setOnClickListener { finish() } })
        })
        setContentView(ScrollView(this).apply { addView(col) })
    }
}
