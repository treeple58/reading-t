package io.legado.app.ui.main.bookshelf.style3

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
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
    private val bandHeight = ShelfMetrics.BAND_HEIGHT_DP * density
    private val bandCenterFromBaseline = ShelfMetrics.BAND_CENTER_FROM_BASELINE_DP * density

    private val boardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bandLinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bandPressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val bandTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()
    private val bandRect = RectF()

    private var specs: List<SpineSpec> = emptyList()
    private var palette: ShelfPalette? = null
    private var pressedBandKey: Long? = null

    init {
        setWillNotDraw(false)
    }

    fun bind(
        specs: List<SpineSpec>,
        palette: ShelfPalette,
        showUnread: Boolean,
        onClick: (Book, View) -> Unit,
        onLongClick: (Book) -> Unit,
        onBandLongClick: ((Long) -> Unit)? = null
    ) {
        this.specs = specs
        this.palette = palette
        pressedBandKey = null
        removeAllViews()
        specs.forEach { spec ->
            val spine = SpineView(context)
            spine.bind(
                spec = spec,
                palette = palette,
                showUnread = showUnread,
                onClick = onClick,
                onLongClick = onLongClick,
                onBandLongClick = onBandLongClick,
                onBandPressChanged = { bandKey, pressed ->
                    if (pressed) {
                        pressedBandKey = bandKey
                    } else if (pressedBandKey == bandKey) {
                        pressedBandKey = null
                    }
                    invalidate()
                }
            )
            addView(spine)
        }
        requestLayout()
        invalidate()
    }

    fun isTouchOnSpine(x: Float, y: Float): Boolean {
        val inverse = Matrix()
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility != View.VISIBLE) continue
            if (!child.matrix.invert(inverse)) continue
            val point = floatArrayOf(x - child.left, y - child.top)
            inverse.mapPoints(point)
            if (point[0] in 0f..child.width.toFloat() &&
                point[1] in 0f..child.height.toFloat()
            ) {
                return true
            }
        }
        return false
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
            val childLeft = x + spec.viewOffsetXPx
            val top = baseline - spec.heightPx - spec.bottomLiftPx
            val childBottom = baseline - spec.bottomLiftPx
            child.layout(childLeft, top, childLeft + spec.widthPx, childBottom)
            child.pivotX = spec.widthPx / 2f
            child.pivotY = spec.heightPx.toFloat()
            child.rotation = spec.rotationDeg
            x += spec.collisionWidthPx + gap.toInt()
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
        fun drawOne(atX: Float, height: Float) {
            val top = baseline - height
            if (palette.isEInk) {
                boardPaint.shader = null
                boardPaint.color = palette.shelfTop
                rect.set(atX, top, atX + bookendWidth, baseline)
                canvas.drawRoundRect(rect, 2f * density, 2f * density, boardPaint)
            } else {
                boardPaint.shader = LinearGradient(
                    0f, top, 0f, baseline,
                    palette.shelfTop, palette.shelfBottom, Shader.TileMode.CLAMP
                )
                rect.set(atX, top, atX + bookendWidth, baseline)
                canvas.drawRoundRect(rect, 2f * density, 2f * density, boardPaint)
                linePaint.color = palette.shelfHighlight
                linePaint.alpha = 190
                canvas.drawRect(
                    atX + 1.5f * density,
                    top + 1f * density,
                    atX + bookendWidth - 1.5f * density,
                    top + 2f * density,
                    linePaint
                )
                linePaint.alpha = 0
            }
        }

        var x = sidePadding
        specs.forEach { spec ->
            x += spec.leadingGapPx
            val bookendHeight = spec.heightPx * ShelfMetrics.BOOKEND_HEIGHT_RATIO
            if (spec.leadingBookend) {
                drawOne(x, bookendHeight)
                x += bookendWidth
            }
            x += spec.collisionWidthPx
            if (spec.trailingBookend) {
                drawOne(x, bookendHeight)
                x += bookendWidth
            }
            x += gap
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        drawGroupBands(canvas)
    }

    private fun drawGroupBands(canvas: Canvas) {
        val p = palette ?: return
        if (specs.none { it.bandKey != null }) return
        val baseline = height - boardShadow - boardHeight
        val centerY = baseline - bandCenterFromBaseline
        val top = centerY - bandHeight / 2f
        val bottom = centerY + bandHeight / 2f
        var x = sidePadding
        var runKey: Long? = null
        var runName: String? = null
        var runStart = 0f
        var runEnd = 0f

        fun flush() {
            if (runKey == null || runEnd <= runStart) {
                runKey = null
                runName = null
                return
            }
            bandRect.set(runStart, top, runEnd, bottom)
            val pressed = runKey == pressedBandKey
            bandPaint.color = if (pressed) {
                ColorUtils.blendARGB(p.band, p.bandHighlight, 0.65f)
            } else {
                p.band
            }
            canvas.drawRoundRect(bandRect, 2f * density, 2f * density, bandPaint)
            bandLinePaint.color = p.bandHighlight
            bandLinePaint.alpha = 180
            canvas.drawRect(
                runStart + 2f * density,
                top + 1f * density,
                runEnd - 2f * density,
                top + 2f * density,
                bandLinePaint
            )
            bandLinePaint.color = p.bandEdge
            bandLinePaint.alpha = 210
            canvas.drawRect(
                runStart + 1.5f * density,
                bottom - 1.4f * density,
                runEnd - 1.5f * density,
                bottom - 0.5f * density,
                bandLinePaint
            )
            if (pressed) {
                bandPressPaint.color = ColorUtils.setAlphaComponent(p.accent, 220)
                bandPressPaint.strokeWidth = 1.4f * density
                canvas.drawRoundRect(bandRect, 2f * density, 2f * density, bandPressPaint)
            }
            val name = runName?.trim()
            val maxTextWidth = (runEnd - runStart - 10f * density)
            if (!name.isNullOrEmpty() && maxTextWidth > 0f) {
                bandTextPaint.color = p.bandInk
                bandTextPaint.textSize = 12f * density
                val text = TextUtils.ellipsize(
                    name,
                    bandTextPaint,
                    maxTextWidth,
                    TextUtils.TruncateAt.END
                ).toString()
                val textWidth = bandTextPaint.measureText(text)
                if (textWidth > 0f) {
                    val textX = (runStart + runEnd) / 2f
                    val textBaseline = centerY -
                        (bandTextPaint.ascent() + bandTextPaint.descent()) / 2f
                    canvas.drawText(text, textX, textBaseline, bandTextPaint)
                }
            }
            bandLinePaint.alpha = 255
            runKey = null
            runName = null
        }

        specs.forEach { spec ->
            x += spec.leadingGapPx
            if (spec.leadingBookend) {
                x += bookendWidth
            }
            val cellStart = x
            val cellEnd = x + spec.collisionWidthPx
            if (spec.bandKey != null) {
                if (runKey != spec.bandKey) {
                    flush()
                    runKey = spec.bandKey
                    runName = spec.bandName
                    runStart = cellStart
                    runEnd = cellEnd
                } else {
                    runEnd = cellEnd
                }
            } else {
                flush()
            }
            x += spec.collisionWidthPx + gap
        }
        flush()
    }
}
