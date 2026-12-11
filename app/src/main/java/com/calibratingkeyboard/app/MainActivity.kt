package com.calibratingkeyboard.app

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Setup screen: enable the keyboard, pick it, calibrate, test it. */
class MainActivity : Activity() {
    private lateinit var store: ModelStore
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ModelStore(this)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun title(t: String) = TextView(this).apply {
            text = t; textSize = 24f; typeface = Typeface.DEFAULT_BOLD
        }
        fun body(t: String) = TextView(this).apply { text = t; setPadding(0, pad / 2, 0, pad / 2) }
        fun button(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }

        col.addView(title("Calibrating Keyboard"))
        col.addView(body("A keyboard that learns where your fingers actually land, and moves each key's touch area to match."))

        col.addView(body("1. Turn the keyboard on in Android's settings."))
        col.addView(button("Open keyboard settings") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        col.addView(body("2. Make it your active keyboard."))
        col.addView(button("Choose keyboard") {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })
        col.addView(body("3. Calibrate. A minute or two is enough to start; repeat any time for more precision."))
        col.addView(button("Calibrate") {
            startActivity(Intent(this, CalibrationActivity::class.java))
        })
        status = body("")
        col.addView(status)

        col.addView(CheckBox(this).apply {
            text = "Keep learning while I type (uses backspace corrections)"
            isChecked = store.passiveLearning
            setOnCheckedChangeListener { _, checked -> store.passiveLearning = checked }
        })
        col.addView(button("Reset calibration") {
            store.clear(); refreshStatus()
        })

        col.addView(body("Try it here:"))
        col.addView(EditText(this).apply {
            hint = "Type something with the calibrated keyboard"
            minLines = 3
        })

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val n = store.load().sampleCount.toInt()
        status.text = if (n == 0) "Not calibrated yet." else "Calibrated from $n taps."
    }
}
