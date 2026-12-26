package io.legado.app.ui.main.bookshelf.coverflow

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.util.AttributeSet
import android.widget.FrameLayout

/**
 * 封面倒影的渐隐容器：子 View 为翻转后的封面，绘制后用 DST_IN 遮罩向下淡出。
 */
class CoverReflectionView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var fadeShader: LinearGradient? = null

    init {
        setWillNotDraw(false)
        clipChildren = true
        clipToPadding = true
        // 留出 1px 透明收边，避免翻转封面在容器最后一行的裁剪边缘形成亮线。
        setPadding(0, 0, 0, 1)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fadeShader = if (w > 0 && h > 0) {
            LinearGradient(
                0f,
                0f,
                0f,
                h.toFloat(),
                intArrayOf(
                    Color.argb(0x66, 0, 0, 0),
                    Color.argb(0x00, 0, 0, 0)
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            null
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val shader = fadeShader
        if (shader == null) {
            super.dispatchDraw(canvas)
            return
        }
        val save = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        super.dispatchDraw(canvas)
        fadePaint.shader = shader
        fadePaint.alpha = 255
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fadePaint)
        canvas.restoreToCount(save)
    }

}
