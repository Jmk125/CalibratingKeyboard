package com.calibratingkeyboard.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.calibratingkeyboard.core.KeyboardDecoder
import com.calibratingkeyboard.core.KeyboardLayout
import com.calibratingkeyboard.core.Hit
import com.calibratingkeyboard.core.TouchModel

/**
 * Draws the keyboard at its normal (nominal) key positions, and reports touches in
 * "key units" so the learned model can decide which key was meant.
 */
class KeyboardView(context: Context, private val model: TouchModel) : View(context) {

    interface Listener {
        /** A finger went down at ([ux], [uy]) key units; [hit] is what the model decoded. */
        fun onKeyDown(pointerId: Int, hit: Hit, ux: Double, uy: Double)
        fun onKeyUp(pointerId: Int, hit: Hit)
    }

    var listener: Listener? = null
    var shifted = false
        set(v) { field = v; invalidate() }

    /** Draw a dot where each key's touches are learned to land, so you can see the effect. */
    var showLearned = false
        set(v) { field = v; invalidate() }

    /** Outline this letter (used by calibration mode to show which key to tap). */
    var target: Char? = null
        set(v) { field = v; invalidate() }

    /** If true the view shows keys but never reports touches as input. */
    var interactive = true

    private val decoder = KeyboardDecoder(model)
    private val pressed = HashMap<Int, Hit>()   // pointerId -> decoded key currently held
    private var flashChar: Char? = null
    private var flashId: String? = null

    private val dp = resources.displayMetrics.density
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A3F47.toInt() }
    private val specialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2E34.toInt() }
    private val pressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF6C8EF5.toInt() }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFEEEEEE.toInt(); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT
    }
    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFC857.toInt(); style = Paint.Style.STROKE; strokeWidth = 3 * dp
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF5A5F.toInt() }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x99FF5A5F.toInt(); strokeWidth = 2 * dp
    }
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
        textPaint.textSize = 0.5f * u

        for (k in KeyboardLayout.letters) {
            rect.set(
                ((k.cx - 0.5) * u).toFloat() + pad, ((k.cy - KeyboardLayout.ROW_PITCH / 2) * u).toFloat() + pad,
                ((k.cx + 0.5) * u).toFloat() - pad, ((k.cy + KeyboardLayout.ROW_PITCH / 2) * u).toFloat() - pad,
            )
            canvas.drawRoundRect(rect, radius, radius, if (flashChar == k.char) pressPaint else keyPaint)
            if (target == k.char) canvas.drawRoundRect(rect, radius, radius, targetPaint)
            val label = if (shifted) k.char.uppercaseChar() else k.char
            canvas.drawText(label.toString(), rect.centerX(), rect.centerY() + textPaint.textSize / 3, textPaint)
        }
        for (s in KeyboardLayout.specials) {
            rect.set(
                (s.x0 * u).toFloat() + pad, (s.y0 * u).toFloat() + pad,
                (s.x1 * u).toFloat() - pad, (s.y1 * u).toFloat() - pad,
            )
            canvas.drawRoundRect(rect, radius, radius, if (flashId == s.id) pressPaint else specialPaint)
            if (s.id == KeyboardLayout.SHIFT && shifted) canvas.drawRoundRect(rect, radius, radius, targetPaint)
            canvas.drawText(s.label, rect.centerX(), rect.centerY() + textPaint.textSize / 3, textPaint)
        }

        if (showLearned) {
            for (k in KeyboardLayout.letters) {
                val (lx, ly) = model.learnedCenter(k.char)
                val x0 = (k.cx * u).toFloat(); val y0 = (k.cy * u).toFloat()
                val x1 = (lx * u).toFloat(); val y1 = (ly * u).toFloat()
                canvas.drawLine(x0, y0, x1, y1, linePaint)
                canvas.drawCircle(x1, y1, 0.08f * u, dotPaint)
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
                val hit = decoder.decode(ux, uy)
                pressed[id] = hit
                flash(hit)
                listener?.onKeyDown(id, hit, ux, uy)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                pressed.remove(id)?.let { listener?.onKeyUp(id, it) }
                clearFlashSoon()
            }
            MotionEvent.ACTION_CANCEL -> {
                for ((id, hit) in pressed) listener?.onKeyUp(id, hit)
                pressed.clear()
                clearFlashSoon()
            }
        }
        return true
    }

    private fun flash(hit: Hit) {
        when (hit) {
            is Hit.Letter -> { flashChar = hit.char; flashId = null }
            is Hit.Special -> { flashId = hit.id; flashChar = null }
        }
        invalidate()
    }

    private fun clearFlashSoon() {
        postDelayed({ flashChar = null; flashId = null; invalidate() }, 80)
    }
}
