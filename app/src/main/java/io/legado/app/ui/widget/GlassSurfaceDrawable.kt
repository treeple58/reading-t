package io.legado.app.ui.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.annotation.ColorInt

/**
 * 液态玻璃表面。
 *
 * 用半透明渐变、顶部高光、边缘反射和轮廓阴影模拟玻璃，不依赖额外的模糊库。
 * 通过 [getOutline] 提供圆角轮廓，这样 View 的 elevation 也能投出柔和的浮起阴影。
 */
class GlassSurfaceDrawable(
    private val cornerRadiusPx: Float,
    @param:ColorInt private val topColor: Int,
    @param:ColorInt private val bottomColor: Int,
    @param:ColorInt private val borderColor: Int,
    @param:ColorInt private val highlightColor: Int,
    @param:ColorInt private val sheenColor: Int,
    @param:ColorInt private val shadowColor: Int,
    private val borderWidthPx: Float = 0f,
    private val shapeInsetPx: Float = 0f
) : Drawable() {

    private var alphaValue = 255
    private var colorFilterValue: ColorFilter? = null
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val inset = shapeInsetPx.coerceAtMost(minOf(b.width(), b.height()) / 2f)
        val left = b.left + inset
        val top = b.top + inset
        val right = b.right - inset
        val bottom = b.bottom - inset
        if (right <= left || bottom <= top) return
        val radius = cornerRadiusPx.coerceAtMost(minOf(right - left, bottom - top) / 2f)

        // A very subtle rim shadow so the glass still reads as a floating pane when
        // elevation shadows are disabled (e.g. e-ink mode).
        val shadow = withAlpha(shadowColor)
        if (Color.alpha(shadow) > 0) {
            shadowPaint.color = shadow
            rect.set(left, top + 0.6f, right, bottom + 0.6f)
            canvas.drawRoundRect(rect, radius, radius, shadowPaint)
        }

        fillPaint.shader = LinearGradient(
            left, top, left, bottom,
            withAlpha(topColor), withAlpha(bottomColor), Shader.TileMode.CLAMP
        )
        fillPaint.colorFilter = colorFilterValue
        rect.set(left + borderWidthPx / 2f, top + borderWidthPx / 2f, right - borderWidthPx / 2f, bottom - borderWidthPx / 2f)
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        // Soft specular glow near the upper-left corner.
        val sheen = withAlpha(sheenColor)
        if (Color.alpha(sheen) > 0) {
            path.reset()
            path.addRoundRect(rect, radius, radius, Path.Direction.CW)
            val save = canvas.save()
            canvas.clipPath(path)
            sheenPaint.shader = RadialGradient(
                left + (right - left) * 0.24f,
                top + (bottom - top) * 0.12f,
                maxOf(right - left, bottom - top) * 0.86f,
                sheen,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            sheenPaint.colorFilter = colorFilterValue
            canvas.drawRect(left, top, right, bottom, sheenPaint)
            canvas.restoreToCount(save)
        }

        if (borderWidthPx > 0f) {
            val border = withAlpha(borderColor)
            if (Color.alpha(border) > 0) {
                borderPaint.color = border
                borderPaint.strokeWidth = borderWidthPx
                borderPaint.colorFilter = colorFilterValue
                rect.set(left + borderWidthPx / 2f, top + borderWidthPx / 2f, right - borderWidthPx / 2f, bottom - borderWidthPx / 2f)
                canvas.drawRoundRect(rect, radius, radius, borderPaint)
            }
        }

        val highlight = withAlpha(highlightColor)
        if (Color.alpha(highlight) > 0) {
            highlightPaint.color = highlight
            highlightPaint.colorFilter = colorFilterValue
            val lineHeight = borderWidthPx.coerceAtLeast(1f)
            val horizontalInset = (radius * 0.7f).coerceAtMost((right - left) / 3f)
            rect.set(
                left + horizontalInset,
                top + borderWidthPx + 0.2f,
                right - horizontalInset,
                top + borderWidthPx + 0.2f + lineHeight
            )
            canvas.drawRoundRect(rect, lineHeight, lineHeight, highlightPaint)
        }
    }

    private fun withAlpha(color: Int): Int {
        if (alphaValue == 255) return color
        return Color.argb(Color.alpha(color) * alphaValue / 255, Color.red(color), Color.green(color), Color.blue(color))
    }

    override fun getOutline(outline: Outline) {
        val b = bounds
        val inset = shapeInsetPx.coerceAtMost(minOf(b.width(), b.height()) / 2f)
        outline.setRoundRect(
            (b.left + inset).toInt(),
            (b.top + inset).toInt(),
            (b.right - inset).toInt(),
            (b.bottom - inset).toInt(),
            cornerRadiusPx
        )
    }

    override fun setAlpha(alpha: Int) {
        if (alphaValue != alpha) {
            alphaValue = alpha
            invalidateSelf()
        }
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        if (colorFilterValue != colorFilter) {
            colorFilterValue = colorFilter
            invalidateSelf()
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
