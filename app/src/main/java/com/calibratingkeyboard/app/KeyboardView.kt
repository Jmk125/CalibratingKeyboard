package com.calibratingkeyboard.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import com.calibratingkeyboard.core.Action
import com.calibratingkeyboard.core.KeyShape
import com.calibratingkeyboard.core.KeyboardDecoder
import com.calibratingkeyboard.core.KeyboardLayout
import com.calibratingkeyboard.core.Layer
import com.calibratingkeyboard.core.TouchModel

/**
 * Draws the keyboard at its normal (nominal) key positions, and reports touches in
 * "key units" so the learned model can decide which key was meant.
 */
class KeyboardView(context: Context, var model: TouchModel, var theme: Theme = THEMES[0]) : View(context) {

    interface Listener {
        /** A finger went down at ([ux], [uy]) key units; [key] is what the model decoded. */
        fun onKeyDown(pointerId: Int, key: KeyShape, ux: Double, uy: Double)
        fun onKeyUp(pointerId: Int, key: KeyShape)
    }

    var listener: Listener? = null
    var layer = Layer.LETTERS
        set(v) { field = v; invalidate() }
    var shifted = false
        set(v) { field = v; invalidate() }

    /** Draw an outline + dot where each key's touches are now expected to land. */
    var showLearned = false
        set(v) { field = v; invalidate() }

    /** Multiplies the drawn adjustment so small shifts are easy to see (1 = true scale). */
    var exaggerate = 1.0
        set(v) { field = v; invalidate() }

    /** Outline the key with this id (used by calibration to show what to tap). */
    var target: String? = null
        set(v) { field = v; invalidate() }

    /** If false the view only displays; it never reports touches. */
    var interactive = true

    /** 0 = off, 1 = light, 2 = medium, 3 = strong. */
    var haptic = ModelStore(context).haptic

    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    @Suppress("DEPRECATION")
    private fun buzz() {
        val v = vibrator ?: return
        if (haptic <= 0 || !v.hasVibrator()) return
        val ms = longArrayOf(0, 8, 16, 28)[haptic]
        val amp = intArrayOf(0, 60, 130, 230)[haptic]
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, amp)) else v.vibrate(ms)
    }

    private val pressed = HashMap<Int, KeyShape>()
    private var flashId: String? = null

    private val dp = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private val unit get() = width / KeyboardLayout.WIDTH.toFloat()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (w / KeyboardLayout.WIDTH * KeyboardLayout.HEIGHT).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val u = unit
        val pad = 0.06f * u
        val radius = 0.12f * u
        canvas.drawColor(theme.bg)
        textPaint.color = theme.text

        for (k in KeyboardLayout.keys(layer)) {
            rect.set((k.x0 * u).toFloat() + pad, (k.y0 * u).toFloat() + pad, (k.x1 * u).toFloat() - pad, (k.y1 * u).toFloat() - pad)
            fill.color = when {
                flashId == k.id -> theme.pressed
                k.action != null -> theme.action
                else -> theme.key
            }
            canvas.drawRoundRect(rect, radius, radius, fill)

            outline.color = theme.pressed
            outline.strokeWidth = 3 * dp
            if (target == k.id) canvas.drawRoundRect(rect, radius, radius, outline.apply { color = 0xFFFFC857.toInt() })
            if (k.action == Action.SHIFT && shifted) canvas.drawRoundRect(rect, radius, radius, outline.apply { color = theme.pressed })

            textPaint.textSize = if (k.label.length > 1) 0.32f * u else 0.5f * u
            val label = if (shifted && layer == Layer.LETTERS && k.char != null) k.label.uppercase() else k.label
            canvas.drawText(label, rect.centerX(), rect.centerY() + textPaint.textSize / 3, textPaint)
        }

        if (showLearned) {
            outline.color = theme.accent
            outline.strokeWidth = 1.5f * dp
            dot.color = theme.accent
            for (k in KeyboardLayout.keys(layer)) {
                val (off_x, off_y) = model.offset(k.learnId)
                val cx = ((k.cx + off_x * exaggerate) * u).toFloat()
                val cy = ((k.cy + off_y * exaggerate) * u).toFloat()
                rect.set(cx - (k.hw * u).toFloat() + pad, cy - (k.hh * u).toFloat() + pad, cx + (k.hw * u).toFloat() - pad, cy + (k.hh * u).toFloat() - pad)
                canvas.drawRoundRect(rect, radius, radius, outline)
                canvas.drawCircle(cx, cy, 0.07f * u, dot)
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!interactive) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val ux = e.getX(i) / unit.toDouble()
                val uy = e.getY(i) / unit.toDouble()
                val key = KeyboardDecoder(model).decode(layer, ux, uy)
                pressed[id] = key
                buzz()
                flashId = key.id
                invalidate()
                listener?.onKeyDown(id, key, ux, uy)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                pressed.remove(id)?.let { listener?.onKeyUp(id, it) }
                clearFlashSoon()
            }
            MotionEvent.ACTION_CANCEL -> {
                for ((id, key) in pressed) listener?.onKeyUp(id, key)
                pressed.clear()
                clearFlashSoon()
            }
        }
        return true
    }

    private fun clearFlashSoon() {
        postDelayed({ flashId = null; invalidate() }, 80)
    }
}
