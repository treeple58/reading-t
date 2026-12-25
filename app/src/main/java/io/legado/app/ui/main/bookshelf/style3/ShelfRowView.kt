package io.legado.app.ui.main.bookshelf.style3

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.ViewGroup
import io.legado.app.data.entities.Book

internal class ShelfRowView(context: Context) : ViewGroup(context) {

    private val density = resources.displayMetrics.density
    private val sidePadding = ShelfMetrics.SIDE_PADDING_DP * density
    private val gap = ShelfMetrics.SPINE_GAP_DP * density
    private val groupGap = ShelfMetrics.GROUP_GAP_DP * density
    private val bookendWidth = ShelfMetrics.BOOKEND_WIDTH_DP * density
    private val rowHeightPx = (ShelfMetrics.ROW_HEIGHT_DP * density).toInt()
    private val boardHeight = ShelfMetrics.BOARD_HEIGHT_DP * density
    private val boardShadow = ShelfMetrics.BOARD_SHADOW_DP * density

    private val boardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private var specs: List<SpineSpec> = emptyList()
    private var palette: ShelfPalette? = null

    init {
        setWillNotDraw(false)
    }

    fun bind(
        specs: List<SpineSpec>,
        palette: ShelfPalette,
        showUnread: Boolean,
        onClick: (Book) -> Unit,
        onLongClick: (Book) -> Unit
    ) {
        this.specs = specs
        this.palette = palette
        removeAllViews()
        specs.forEach { spec ->
            val spine = SpineView(context)
            spine.bind(spec, palette, showUnread, onClick, onLongClick)
            addView(spine)
        }
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        specs.forEachIndexed { index, spec ->
            val child = getChildAt(index)
            child?.measure(
                MeasureSpec.makeMeasureSpec(spec.widthPx, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(spec.heightPx, MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(width, rowHeightPx)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val baseline = (height - boardShadow - boardHeight).toInt()
        var x = sidePadding.toInt()
        specs.forEachIndexed { index, spec ->
            val child = getChildAt(index) ?: return@forEachIndexed
            x += spec.leadingGapPx
            if (spec.leadingBookend) {
                x += bookendWidth.toInt()
            }
            val top = baseline - spec.heightPx
            child.layout(x, top, x + spec.widthPx, baseline)
            child.pivotX = spec.widthPx / 2f
            child.pivotY = spec.heightPx.toFloat()
            child.rotation = spec.rotationDeg
            x += spec.widthPx + gap.toInt()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val p = palette ?: return
        val baseline = h - boardShadow - boardHeight

        if (p.isEInk) {
            boardPaint.shader = null
            boardPaint.color = p.shelfTop
            rect.set(0f, baseline, w, baseline + boardHeight)
            canvas.drawRoundRect(rect, 4f * density, 4f * density, boardPaint)
            linePaint.color = p.ink
            linePaint.alpha = 180
            canvas.drawRect(0f, baseline, w, baseline + 1f * density, linePaint)
            canvas.drawRect(0f, baseline + boardHeight - 1f * density, w, baseline + boardHeight, linePaint)
            linePaint.alpha = 255
            drawBookends(canvas, p, baseline)
            return
        }

        shadowPaint.shader = LinearGradient(
            0f, baseline + boardHeight, 0f, h,
            p.shelfShadow, Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        rect.set(0f, baseline + boardHeight - 1f * density, w, h)
        val shadowRadius = boardHeight / 2f
        canvas.drawRoundRect(rect, shadowRadius, shadowRadius, shadowPaint)

        boardPaint.shader = LinearGradient(
            0f, baseline, 0f, baseline + boardHeight,
            p.shelfTop, p.shelfBottom, Shader.TileMode.CLAMP
        )
        rect.set(0f, baseline, w, baseline + boardHeight)
        canvas.drawRoundRect(rect, 4f * density, 4f * density, boardPaint)

        linePaint.color = p.shelfHighlight
        linePaint.alpha = 190
        canvas.drawRect(7f * density, baseline + 0.6f * density, w - 7f * density, baseline + 1.4f * density, linePaint)
        linePaint.alpha = 0
        drawBookends(canvas, p, baseline)
    }

    private fun drawBookends(canvas: Canvas, palette: ShelfPalette, baseline: Float) {
        var x = sidePadding
        specs.forEach { spec ->
            x += spec.leadingGapPx
            if (spec.leadingBookend) {
                val height = spec.heightPx * ShelfMetrics.BOOKEND_HEIGHT_RATIO
                val top = baseline - height
                if (palette.isEInk) {
                    boardPaint.shader = null
                    boardPaint.color = palette.shelfTop
                    rect.set(x, top, x + bookendWidth, baseline)
                    canvas.drawRoundRect(rect, 2f * density, 2f * density, boardPaint)
                } else {
                    boardPaint.shader = LinearGradient(
                        0f, top, 0f, baseline,
                        palette.shelfTop, palette.shelfBottom, Shader.TileMode.CLAMP
                    )
                    rect.set(x, top, x + bookendWidth, baseline)
                    canvas.drawRoundRect(rect, 2f * density, 2f * density, boardPaint)
                    linePaint.color = palette.shelfHighlight
                    linePaint.alpha = 190
                    canvas.drawRect(
                        x + 1.5f * density,
                        top + 1f * density,
                        x + bookendWidth - 1.5f * density,
                        top + 2f * density,
                        linePaint
                    )
                    linePaint.alpha = 0
                }
                x += bookendWidth
            }
            x += spec.widthPx + gap
        }
    }
}
