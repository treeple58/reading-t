package io.legado.app.ui.main.bookshelf.style3

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class ShelfProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private var percent = 0

    fun setColors(trackColor: Int, progressColor: Int) {
        trackPaint.color = trackColor
        progressPaint.color = progressColor
        invalidate()
    }

    fun setPercent(value: Int) {
        val coerced = value.coerceIn(0, 100)
        if (percent != coerced) {
            percent = coerced
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val radius = h / 2f
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, trackPaint)
        if (percent > 0) {
            rect.set(0f, 0f, w * percent / 100f, h)
            canvas.drawRoundRect(rect, radius, radius, progressPaint)
        }
    }
}
