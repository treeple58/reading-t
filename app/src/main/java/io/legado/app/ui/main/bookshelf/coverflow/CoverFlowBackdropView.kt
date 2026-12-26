package io.legado.app.ui.main.bookshelf.coverflow

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

class CoverFlowBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var centerColor = 0
    private var edgeColor = 0
    private var shader: RadialGradient? = null

    fun setColors(center: Int, edge: Int) {
        if (centerColor == center && edgeColor == edge) return
        centerColor = center
        edgeColor = edge
        buildShader()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        buildShader()
    }

    private fun buildShader() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0 || centerColor == 0 || edgeColor == 0) {
            shader = null
            return
        }
        shader = RadialGradient(
            w / 2f,
            h * 0.36f,
            max(w, h) * 0.62f,
            intArrayOf(centerColor, edgeColor),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val current = shader
        if (current != null) {
            paint.shader = current
        } else {
            paint.shader = null
            paint.color = edgeColor
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

}
