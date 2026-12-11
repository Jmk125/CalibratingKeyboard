package com.calibratingkeyboard.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.calibratingkeyboard.core.Action
import com.calibratingkeyboard.core.KeyShape
import com.calibratingkeyboard.core.Layer
import com.calibratingkeyboard.core.PassiveLearner
import com.calibratingkeyboard.core.TouchModel

class CalibratingKeyboardService : InputMethodService(), KeyboardView.Listener {

    private lateinit var store: ModelStore
    private var model = TouchModel()
    private var learner = PassiveLearner(model)
    private var keyboard: KeyboardView? = null
    private var settingsPanel: View? = null
    private var layer = Layer.LETTERS
    private var shifted = false
    private var dirty = false
    private var previewing = false
    private var hintView: TextView? = null

    private val dp get() = resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())
    private var repeatingPointer = -1
    private val repeatBackspace = object : Runnable {
        override fun run() {
            deleteOne()
            handler.postDelayed(this, 50)
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = ModelStore(this)
    }

    override fun onCreateInputView(): View = buildUi()

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Pick up a calibration finished in the app, or setting changes, since last shown.
        layer = Layer.LETTERS
        shifted = false
        setInputView(buildUi())
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopRepeat()
        if (dirty) { store.save(model); dirty = false }
    }

    // ---- UI ----------------------------------------------------------------------------

    private fun buildUi(): View {
        val theme = store.theme
        model = store.load()
        learner = PassiveLearner(model)

        val kb = KeyboardView(this, model, theme).apply {
            listener = this@CalibratingKeyboardService
            layer = this@CalibratingKeyboardService.layer
            shifted = this@CalibratingKeyboardService.shifted
        }
        keyboard = kb

        val panel = buildSettingsPanel(theme).also { it.visibility = View.GONE }
        settingsPanel = panel

        val frame = FrameLayout(this).apply {
            addView(kb, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
            addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }

        // Slim bar above the keys: a hint when uncalibrated, and the settings gear.
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(theme.bg)
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * dp).toInt(), 0, (4 * dp).toInt(), 0)
            addView(TextView(context).apply {
                text = if (model.sampleCount == 0.0) "Not calibrated yet — tap ⚙ to start" else ""
                setTextColor(theme.text)
                alpha = 0.7f
                textSize = 12f
                hintView = this
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(context).apply {
                text = "⚙"
                setTextColor(theme.text)
                textSize = 20f
                gravity = Gravity.CENTER
                setOnClickListener { togglePanel() }
            }, LinearLayout.LayoutParams((44 * dp).toInt(), (34 * dp).toInt()))
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar)
            addView(frame)
        }
    }

    private fun togglePanel() {
        if (previewing) { setPreview(false); return }
        val p = settingsPanel ?: return
        p.visibility = if (p.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    /** Read-only look at where your keys' touch areas sit. Typing is disabled while it's on. */
    private fun setPreview(on: Boolean) {
        previewing = on
        keyboard?.apply { showLearned = on; interactive = !on }
        settingsPanel?.visibility = View.GONE
        hintView?.text = when {
            on -> "Viewing your adjustments — tap ⚙ to go back to typing"
            model.sampleCount == 0.0 -> "Not calibrated yet — tap ⚙ to start"
            else -> ""
        }
    }

    private fun chip(text: String, theme: Theme, selected: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        setTextColor(if (selected) Color.BLACK else theme.text)
        background = GradientDrawable().apply {
            cornerRadius = 10 * dp
            setColor(if (selected) theme.pressed else theme.key)
        }
        minHeight = 0; minimumHeight = 0
        setPadding((8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt())
        setOnClickListener { onClick() }
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        for (v in views) addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins((3 * dp).toInt(), (3 * dp).toInt(), (3 * dp).toInt(), (3 * dp).toInt())
        })
    }

    private fun buildSettingsPanel(theme: Theme): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
        }
        col.addView(TextView(this).apply {
            text = "Keyboard settings"; setTextColor(theme.text); typeface = Typeface.DEFAULT_BOLD
        })
        col.addView(row(*THEMES.mapIndexed { i, t ->
            chip(t.name, theme, i == store.themeIndex) { store.themeIndex = i; refreshUi() }
        }.toTypedArray()))
        col.addView(row(
            chip("View my adjustments", theme) { setPreview(true) },
            chip("Learn as I type: " + if (store.passiveLearning) "ON" else "OFF", theme, store.passiveLearning) {
                store.passiveLearning = !store.passiveLearning; refreshUi(keepPanel = true)
            },
        ))
        col.addView(row(
            chip("Vibration: " + listOf("Off", "Light", "Medium", "Strong")[store.haptic], theme) {
                store.haptic = (store.haptic + 1) % 4
                keyboard?.haptic = store.haptic
                keyboard?.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                refreshUi(keepPanel = true)
            },
            chip("Adjust keys", theme) {
                if (dirty) { store.save(model); dirty = false }
                startActivity(Intent(this, ManualAdjustActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
        ))
        col.addView(row(
            chip("Recalibrate", theme) {
                if (dirty) { store.save(model); dirty = false }
                startActivity(Intent(this, CalibrationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            chip("Reset calibration", theme) {
                store.clear(); dirty = false
                Toast.makeText(this, "Calibration reset", Toast.LENGTH_SHORT).show()
                refreshUi()
            },
        ))
        col.addView(row(chip("Close", theme) { togglePanel() }))
        return ScrollView(this).apply {
            setBackgroundColor(theme.bg)
            addView(col)
        }
    }

    private fun refreshUi(keepPanel: Boolean = false) {
        if (dirty) { store.save(model); dirty = false }
        setInputView(buildUi())
        if (keepPanel) settingsPanel?.visibility = View.VISIBLE
    }

    // ---- input -------------------------------------------------------------------------

    override fun onKeyDown(pointerId: Int, key: KeyShape, ux: Double, uy: Double) {
        val ic = currentInputConnection ?: return
        val action = key.action
        if (action == null) {
            val raw = key.text ?: return
            val out = if (shifted && layer == Layer.LETTERS) raw.uppercase() else raw
            ic.commitText(out, 1)
            if (shifted) setShift(false)
            if (store.passiveLearning) { learner.onKey(key.learnId, ux, uy); dirty = true }
            return
        }
        when (action) {
            Action.SHIFT -> { setShift(!shifted); learner.onOther() }
            Action.ENTER -> { enter(); learner.onOther() }
            Action.BACKSPACE -> {
                deleteOne()
                learner.onBackspace()
                stopRepeat()
                repeatingPointer = pointerId
                handler.postDelayed(repeatBackspace, 400)
            }
            Action.GOTO_SYMBOLS -> setLayer(Layer.SYMBOLS)
            Action.GOTO_MORE -> setLayer(Layer.MORE)
            Action.GOTO_LETTERS -> setLayer(Layer.LETTERS)
        }
    }

    override fun onKeyUp(pointerId: Int, key: KeyShape) {
        if (pointerId == repeatingPointer) stopRepeat()
    }

    private fun setLayer(l: Layer) {
        layer = l
        keyboard?.layer = l
        learner.onOther()
    }

    private fun stopRepeat() {
        handler.removeCallbacks(repeatBackspace)
        repeatingPointer = -1
    }

    private fun setShift(on: Boolean) { shifted = on; keyboard?.shifted = on }

    private fun deleteOne() {
        val ic = currentInputConnection ?: return
        if (ic.getSelectedText(0).isNullOrEmpty()) ic.deleteSurroundingText(1, 0) else ic.commitText("", 1)
    }

    private fun enter() {
        val ic = currentInputConnection ?: return
        val opts = currentInputEditorInfo?.imeOptions ?: 0
        val action = opts and EditorInfo.IME_MASK_ACTION
        val noEnterAction = opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }
}
