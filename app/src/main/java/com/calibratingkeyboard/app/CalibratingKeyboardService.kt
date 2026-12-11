package com.calibratingkeyboard.app

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import com.calibratingkeyboard.core.Hit
import com.calibratingkeyboard.core.KeyboardLayout
import com.calibratingkeyboard.core.PassiveLearner
import com.calibratingkeyboard.core.TouchModel

class CalibratingKeyboardService : InputMethodService(), KeyboardView.Listener {

    private lateinit var store: ModelStore
    private var model = TouchModel()
    private var learner = PassiveLearner(model)
    private var view: KeyboardView? = null
    private var shifted = false
    private var dirty = false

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

    override fun onCreateInputView(): View {
        // The view captures `model`, so rebuild it whenever we reload from disk.
        model = store.load()
        learner = PassiveLearner(model)
        return KeyboardView(this, model).also {
            it.listener = this
            view = it
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Pick up a calibration finished in the app since the keyboard was last shown.
        setInputView(onCreateInputView())
        shifted = false
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopRepeat()
        if (dirty) { store.save(model); dirty = false }
    }

    override fun onKeyDown(pointerId: Int, hit: Hit, ux: Double, uy: Double) {
        val ic = currentInputConnection ?: return
        when (hit) {
            is Hit.Letter -> {
                val c = if (shifted) hit.char.uppercaseChar() else hit.char
                ic.commitText(c.toString(), 1)
                if (shifted) setShift(false)
                if (store.passiveLearning) { learner.onLetter(hit.char, ux, uy); dirty = true }
            }
            is Hit.Special -> when (hit.id) {
                KeyboardLayout.SPACE -> { ic.commitText(" ", 1); learner.onOther() }
                KeyboardLayout.COMMA -> { ic.commitText(",", 1); learner.onOther() }
                KeyboardLayout.PERIOD -> { ic.commitText(".", 1); learner.onOther() }
                KeyboardLayout.SHIFT -> setShift(!shifted)
                KeyboardLayout.ENTER -> { enter(); learner.onOther() }
                KeyboardLayout.BACKSPACE -> {
                    deleteOne()
                    learner.onBackspace()
                    stopRepeat()
                    repeatingPointer = pointerId
                    handler.postDelayed(repeatBackspace, 400)
                }
            }
        }
    }

    override fun onKeyUp(pointerId: Int, hit: Hit) {
        if (pointerId == repeatingPointer) stopRepeat()
    }

    private fun stopRepeat() {
        handler.removeCallbacks(repeatBackspace)
        repeatingPointer = -1
    }

    private fun setShift(on: Boolean) { shifted = on; view?.shifted = on }

    private fun deleteOne() {
        val ic = currentInputConnection ?: return
        if (ic.getSelectedText(0).isNullOrEmpty()) ic.deleteSurroundingText(1, 0) else ic.commitText("", 1)
    }

    private fun enter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }
}
