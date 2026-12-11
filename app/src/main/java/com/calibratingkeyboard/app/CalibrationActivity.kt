package com.calibratingkeyboard.app

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.calibratingkeyboard.core.CalibrationSession
import com.calibratingkeyboard.core.KeyShape
import com.calibratingkeyboard.core.TouchModel

/**
 * Shows a phrase and highlights the next key. Tap where you *think* that key is.
 * Every tap teaches the model. (Adjustments are hidden here so they don't influence you.)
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

        // Everything above the keyboard is padded; the keyboard itself is edge-to-edge,
        // exactly as wide as the real one.
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        top.addView(TextView(this).apply {
            text = "Calibration"; textSize = 24f; typeface = Typeface.DEFAULT_BOLD
        })
        top.addView(TextView(this).apply {
            text = "Tap each highlighted key — letters, spaces, commas and full stops — the way you " +
                "normally would. Don't try to correct for the screen; hold the phone how you usually " +
                "type. You can check your adjustments afterwards on the main screen."
            setPadding(0, pad / 2, 0, pad / 2)
        })
        phraseView = TextView(this).apply {
            textSize = 22f; typeface = Typeface.MONOSPACE; setPadding(0, pad / 2, 0, pad / 2)
        }
        top.addView(phraseView)
        statusView = TextView(this).apply { setPadding(0, 0, 0, pad / 2) }
        top.addView(statusView)
        top.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@CalibrationActivity).apply {
                text = "Done"; setOnClickListener { finish() }
            })
            addView(Button(this@CalibrationActivity).apply {
                text = "Test it"
                setOnClickListener {
                    store.save(model)
                    startActivity(Intent(this@CalibrationActivity, TypingTestActivity::class.java).putExtra(TypingTestActivity.EXTRA_TAPS, 150))
                    finish()
                }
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

        keyboard = KeyboardView(this, model, store.theme).apply { listener = this@CalibrationActivity }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(top)
        root.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f)) // pushes the keyboard to the bottom
        root.addView(keyboard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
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
        phraseView.text = highlightedPhrase(session.phrase, session.position)
        keyboard.target = session.expected
        statusView.text = "Phrases done: ${session.completedPhrases}   ·   taps learned: ${model.sampleCount.toInt()}"
    }

    override fun onPause() {
        super.onPause()
        store.save(model)
    }
}
