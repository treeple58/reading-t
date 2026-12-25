package io.legado.app.ui.main.bookshelf.style3

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.annotation.ColorInt

/**
 * 立体书右侧和底部露出的书页。绘制细密的页边线，避免看起来只是一圈纯色厚边。
 */
internal class BookPagesDrawable(
    @param:ColorInt private val topColor: Int,
    @param:ColorInt private val bottomColor: Int,
    @param:ColorInt private val lineColor: Int,
    @param:ColorInt private val edgeColor: Int,
    private val radiusPx: Float,
    private val density: Float
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    init {
        fillPaint.style = Paint.Style.FILL
        linePaint.style = Paint.Style.STROKE
        linePaint.strokeWidth = density.coerceAtLeast(1f)
        edgePaint.style = Paint.Style.STROKE
        edgePaint.strokeWidth = density.coerceAtLeast(1f)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val radius = radiusPx.coerceAtMost(minOf(b.width(), b.height()) / 2f)
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())

        fillPaint.shader = LinearGradient(
            b.left.toFloat(), b.top.toFloat(), b.left.toFloat(), b.bottom.toFloat(),
            topColor, bottomColor, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        path.reset()
        path.addRoundRect(rect, radius, radius, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(path)
        linePaint.color = lineColor
        val step = 3f * density
        var y = b.top + step
        while (y < b.bottom) {
            canvas.drawLine(b.left.toFloat(), y, b.right.toFloat(), y, linePaint)
            y += step
        }
        // 靠近右侧的页边压线，让书页厚度更有层次。
        edgePaint.color = edgeColor
        canvas.drawLine(
            (b.right - 1.8f * density).coerceAtLeast(b.left.toFloat()),
            b.top.toFloat(),
            (b.right - 1.8f * density).coerceAtLeast(b.left.toFloat()),
            b.bottom.toFloat(),
            edgePaint
        )
        canvas.restoreToCount(save)
    }

    override fun getOutline(outline: Outline) {
        val b = bounds
        val radius = radiusPx.coerceAtMost(minOf(b.width(), b.height()) / 2f)
        outline.setRoundRect(b.left, b.top, b.right, b.bottom, radius)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        linePaint.alpha = alpha
        edgePaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        linePaint.colorFilter = colorFilter
        edgePaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
