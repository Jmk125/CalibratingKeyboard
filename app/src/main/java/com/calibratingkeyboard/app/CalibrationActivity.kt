package com.calibratingkeyboard.app

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.calibratingkeyboard.core.CalibrationSession
import com.calibratingkeyboard.core.KeyShape
import com.calibratingkeyboard.core.TouchModel

/**
 * Shows a phrase and highlights the next letter. Tap where you *think* that key is.
 * Every tap teaches the model; the red dots show where each key's touches are now expected.
 */
class CalibrationActivity : Activity(), KeyboardView.Listener {
    private lateinit var store: ModelStore
    private lateinit var model: TouchModel
    private lateinit var session: CalibrationSession
    private lateinit var keyboard: KeyboardView
    private lateinit var phraseView: TextView
    private lateinit var statusView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ModelStore(this)
        model = store.load()
        session = CalibrationSession(model)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = "Calibration"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Tap each highlighted key — letters, spaces, commas and full stops — the way you " +
                "normally would. Don't try to correct for the screen; hold the phone how you usually " +
                "type. The outlines and dots show where the keyboard now expects your taps."
            setPadding(0, pad / 2, 0, pad)
        })

        phraseView = TextView(this).apply {
            textSize = 22f
            typeface = Typeface.MONOSPACE
            setPadding(0, pad, 0, pad)
        }
        root.addView(phraseView)

        statusView = TextView(this).apply { setPadding(0, 0, 0, pad) }
        root.addView(statusView)

        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@CalibrationActivity).apply {
                text = "Done"
                setOnClickListener { finish() }
            })
            addView(Button(this@CalibrationActivity).apply {
                text = "Start over"
                setOnClickListener {
                    model.reset(); store.save(model)
                    session = CalibrationSession(model)
                    refresh()
                }
            })
        })

        // Push the keyboard to the bottom like a real one.
        root.addView(android.view.View(this), LinearLayout.LayoutParams(0, 0, 1f))

        keyboard = KeyboardView(this, model, store.theme).apply {
            listener = this@CalibrationActivity
            showLearned = true
        }
        root.addView(keyboard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.BOTTOM })

        setContentView(root)
        refresh()
    }

    override fun onKeyDown(pointerId: Int, key: KeyShape, ux: Double, uy: Double) {
        // Only the position matters here, not what the keyboard thought it was.
        session.onTouch(ux, uy)
        refresh()
    }

    override fun onKeyUp(pointerId: Int, key: KeyShape) {}

    private fun refresh() {
        val s = SpannableString(session.phrase)
        val i = session.position
        s.setSpan(ForegroundColorSpan(0xFF888888.toInt()), 0, i, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(BackgroundColorSpan(0xFFFFC857.toInt()), i, i + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        phraseView.text = s
        keyboard.target = session.expected
        statusView.text = "Phrases done: ${session.completedPhrases}   ·   taps learned: ${model.sampleCount.toInt()}"
        keyboard.invalidate()
    }

    override fun onPause() {
        super.onPause()
        store.save(model)
    }
}
