package io.legado.app.ui.main.bookshelf.coverflow

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * RecyclerView 默认按子 View 顺序绘制；封面重叠时中央封面需要最后绘制。
 */
class CoverFlowRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : RecyclerView(context, attrs) {

    private var drawOrder: IntArray? = null

    init {
        setChildrenDrawingOrderEnabled(true)
    }

    override fun dispatchDraw(canvas: Canvas) {
        val count = childCount
        if (count > 1) {
            drawOrder = (0 until count).sortedByDescending { index ->
                val child = getChildAt(index)
                abs((child.left + child.right) / 2f - width / 2f)
            }.toIntArray()
        } else {
            drawOrder = null
        }
        super.dispatchDraw(canvas)
    }

    override fun getChildDrawingOrder(childCount: Int, i: Int): Int {
        return drawOrder?.getOrNull(i) ?: i
    }

}
