package com.calibratingkeyboard.app

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.calibratingkeyboard.core.KeyShape
import com.calibratingkeyboard.core.KeyboardLayout
import com.calibratingkeyboard.core.TouchModel
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Fix a specific habit by hand: pick a key, then move where it listens for your taps.
 * Outlines show the current touch areas (this screen is for checking and adjusting, so the
 * adjustments are visible here).
 */
class ManualAdjustActivity : Activity(), KeyboardView.Listener {
    private lateinit var store: ModelStore
    private lateinit var model: TouchModel
    private lateinit var keyboard: KeyboardView
    private lateinit var info: TextView
    private var selected: KeyShape? = null
    private var pickingWrongKey = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ModelStore(this)
        model = store.load()
        val pad = (16 * resources.displayMetrics.density).toInt()

        val top = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        top.addView(TextView(this).apply { text = "Adjust keys"; textSize = 24f; typeface = Typeface.DEFAULT_BOLD })
        top.addView(TextView(this).apply {
            text = "Tap a key to select it, then use the arrows to move where it listens for your taps. " +
                "Arrows point where your finger is landing: if you mean B but hit N (to its right), nudge B right."
            setPadding(0, pad / 2, 0, pad / 2)
        })
        info = TextView(this).apply { setPadding(0, 0, 0, pad / 2) }
        top.addView(info)

        fun nudge(dx: Double, dy: Double) {
            val k = selected ?: return
            model.nudge(k.learnId, dx, dy); store.save(model); refresh()
        }
        val step = 0.05
        top.addView(row(
            btn("◀") { nudge(-step, 0.0) }, btn("▲") { nudge(0.0, -step) },
            btn("▼") { nudge(0.0, step) }, btn("▶") { nudge(step, 0.0) },
        ))
        top.addView(row(
            btn("I keep hitting a different key…") {
                if (selected == null) info.text = "Select the key you MEAN first." else {
                    pickingWrongKey = true
                    info.text = "Now tap the key you keep hitting instead."
                }
            },
            btn("Reset this key") { selected?.let { model.resetKey(it.learnId); store.save(model); refresh() } },
            btn("Done") { finish() },
        ))

        keyboard = KeyboardView(this, model, store.theme).apply {
            listener = this@ManualAdjustActivity
            showLearned = true
        }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(top)
        root.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f))
        root.addView(keyboard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        setContentView(root)
        refresh()
    }

    private fun btn(label: String, f: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; setOnClickListener { f() }
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        for (v in views) addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }

    override fun onKeyDown(pointerId: Int, key: KeyShape, ux: Double, uy: Double) {
        val a = selected
        if (pickingWrongKey && a != null) {
            pickingWrongKey = false
            // Move the meant key toward the key being hit by mistake, by a small step.
            val b = KeyboardLayout.home(key.learnId)
            val home = KeyboardLayout.home(a.learnId)
            if (b != null && home != null && b.learnId != a.learnId) {
                val dx = b.cx - home.cx
                val dy = b.cy - home.cy
                val len = hypot(dx, dy)
                val s = 0.1
                model.nudge(a.learnId, dx / len * s, dy / len * s)
                store.save(model)
            }
        } else {
            selected = KeyboardLayout.home(key.learnId)
        }
        refresh()
    }

    override fun onKeyUp(pointerId: Int, key: KeyShape) {}

    private fun refresh() {
        keyboard.target = selected?.id
        keyboard.invalidate()
        val k = selected
        info.text = if (k == null) "No key selected." else {
            val (dx, dy) = model.offset(k.learnId)
            val name = if (k.label.isEmpty()) k.id else k.label.uppercase()
            "Selected: $name — touch area is ${(abs(dx) * 100).roundToInt()}% of a key ${if (dx >= 0) "right" else "left"} " +
                "and ${(abs(dy) * 100).roundToInt()}% ${if (dy >= 0) "down" else "up"} of where it's drawn."
        }
    }
}
