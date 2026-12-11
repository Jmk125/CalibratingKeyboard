package com.calibratingkeyboard.app

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Button
import android.widget.Toast
import com.calibratingkeyboard.core.TouchModel
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.abs
import kotlin.math.roundToInt
import android.widget.TextView

/** Setup screen: enable the keyboard, pick it, calibrate, test it. */
class MainActivity : Activity() {
    private lateinit var store: ModelStore
    private lateinit var status: TextView
    private lateinit var summary: TextView
    private lateinit var history: TextView
    private lateinit var preview: KeyboardView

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
        col.addView(body("4. Test it: type a few fresh phrases and see how many mistakes calibration saves versus a regular keyboard."))
        for ((label, taps) in listOf("Quick test (~150 taps)" to 150, "Standard test (~500 taps)" to 500, "Large test (~1,200 taps)" to 1200)) {
            col.addView(button(label) {
                startActivity(Intent(this, TypingTestActivity::class.java).putExtra(TypingTestActivity.EXTRA_TAPS, taps))
            })
        }
        history = body("")
        col.addView(history)

        col.addView(title("Your adjustments").apply { textSize = 18f; setPadding(0, pad, 0, 0) })
        summary = body("")
        col.addView(summary)
        preview = KeyboardView(this, store.load(), store.theme).apply {
            showLearned = true
            interactive = false
        }
        col.addView(preview)
        col.addView(CheckBox(this).apply {
            text = "Exaggerate ×3 so small shifts are easier to see"
            setOnCheckedChangeListener { _, on -> preview.exaggerate = if (on) 3.0 else 1.0 }
        })
        col.addView(body("Outlined boxes and dots show where each key's touch area now sits compared with where the key is drawn."))

        col.addView(button("Adjust individual keys by hand") {
            startActivity(Intent(this, ManualAdjustActivity::class.java))
        })
        col.addView(body("Back up: uninstalling the app erases your calibration. Copy it first, then paste it back after reinstalling."))
        col.addView(button("Copy my calibration") {
            val clip = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clip.setPrimaryClip(ClipData.newPlainText("keyboard calibration", store.load().serialize()))
            Toast.makeText(this, "Copied — paste it into a note to keep it", Toast.LENGTH_LONG).show()
        })
        col.addView(button("Paste calibration") {
            val clip = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = clip.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
            val m = TouchModel().also { it.load(text) }
            if (m.sampleCount > 0) { store.save(m); refreshStatus(); Toast.makeText(this, "Calibration restored", Toast.LENGTH_SHORT).show() }
            else Toast.makeText(this, "No calibration found on the clipboard", Toast.LENGTH_LONG).show()
        })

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
        val model = store.load()
        val n = model.sampleCount.toInt()
        status.text = if (n == 0) "Not calibrated yet." else "Calibrated from $n taps."
        preview.model = model
        preview.theme = store.theme
        preview.invalidate()
        history.text = store.results().takeLast(5).reversed().joinToString("\n") { r ->
            val reg = "%.1f".format(100.0 * r.regular / r.taps)
            val cal = "%.1f".format(100.0 * r.calibrated / r.taps)
            val cut = if (r.regular > 0) "  (${((r.regular - r.calibrated) * 100.0 / r.regular).roundToInt()}% fewer)" else ""
            "${java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(r.time)}: regular $reg% → calibrated $cal% mistakes over ${r.taps} taps$cut"
        }.let { if (it.isEmpty()) "" else "Test history:\n$it" }
        val (gx, gy) = model.globalOffset()
        summary.text = if (n == 0) "Nothing learned yet. Calibrate, and your adjustments will show here." else
            "On average your taps land ${(abs(gx) * 100).roundToInt()}% of a key ${if (gx >= 0) "right" else "left"} " +
                "and ${(abs(gy) * 100).roundToInt()}% of a key ${if (gy >= 0) "below" else "above"} where the keys are drawn. " +
                "The keyboard has moved its touch areas to match."
    }
}
