package io.legado.app.ui.main.bookshelf.style3

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import io.legado.app.R
import io.legado.app.data.entities.Book
import java.io.File
import kotlin.math.max

internal class SpineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val corner = 2.5f * density
    private val titleTypeface = Typeface.create("serif", Typeface.BOLD)

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val transitionGrayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(126, 129, 134)
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val selectionBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = titleTypeface
        textAlign = Paint.Align.CENTER
    }

    private val path = Path()
    private val checkPath = Path()
    private val imageMatrix = Matrix()
    private val selectionRect = RectF()
    var transitionGrayAlpha: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    private var baseColor = 0
    private var textColor = 0
    private var accentColor = 0
    private var isEInk = false
    private var isSelected = false
    private var isCustomSpine = false
    private var hasGroupBand = false
    private var title = ""
    private var titleCjk = true
    private var hasUnread = false
    private var titleTop = 0f
    private var titleBottom = 0f
    private var stackedChars: List<String> = emptyList()
    private var stackedLineHeight = 0f
    private var stackedStartY = 0f
    private var rotatedTitle = ""
    private var customSpinePath: String? = null
    private var customSpineBitmap: Bitmap? = null
    private var customSpineTarget: CustomTarget<Bitmap>? = null
    private var groupBandLongClick: ((Long) -> Unit)? = null
    private var onBandPressChanged: ((Long, Boolean) -> Unit)? = null
    private var bandKey: Long? = null
    private var isBandPressed = false
    private var touchDownY = 0f

    fun bind(
        spec: SpineSpec,
        palette: ShelfPalette,
        showUnread: Boolean,
        onClick: (Book, View) -> Unit,
        onLongClick: (Book) -> Unit,
        onBandLongClick: ((Long) -> Unit)? = null,
        onBandPressChanged: ((Long, Boolean) -> Unit)? = null
    ) {
        isEInk = palette.isEInk
        isSelected = spec.selected
        val book = spec.book
        isCustomSpine = !book.customSpineUrl.isNullOrBlank()
        hasGroupBand = spec.bandKey != null
        title = book.name.trim().ifEmpty { context.getString(R.string.shelf_untitled) }
        titleCjk = ShelfMath.isCjkDominant(title)
        val index = ShelfMath.spineColorIndex(spec.key, palette.spineColors.size)
        baseColor = palette.spineColors[index]
        textColor = ShelfPalettes.textColorForSpine(baseColor)
        accentColor = palette.accent
        hasUnread = showUnread && book.getUnreadChapterNum() > 0
        contentDescription = if (book.author.isBlank()) title else "$title ${book.author}"
        isClickable = true
        isFocusable = true
        groupBandLongClick = onBandLongClick
        this.onBandPressChanged = onBandPressChanged
        bandKey = spec.bandKey
        isBandPressed = false
        setOnClickListener { onClick(book, this@SpineView) }
        setOnLongClickListener {
            val groupBandKey = bandKey
            if (groupBandKey != null && groupBandLongClick != null && isInGroupBand(touchDownY)) {
                clearBandPress()
                isPressed = false
                groupBandLongClick?.invoke(groupBandKey)
            } else {
                onLongClick(book)
            }
            true
        }
        loadCustomSpine(book.customSpineUrl)
        updateTitleLayout()
        invalidate()
    }

    private fun loadCustomSpine(rawPath: String?) {
        val path = rawPath?.takeIf { it.isNotBlank() }
        if (path == customSpinePath && (path == null || customSpineBitmap != null)) return
        customSpineTarget?.let { Glide.with(this).clear(it) }
        customSpineTarget = null
        customSpineBitmap = null
        customSpinePath = path
        if (path == null) return
        val file = File(path)
        if (!file.exists()) return
        val target = object : CustomTarget<Bitmap>() {
            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                if (customSpinePath != path) return
                customSpineBitmap = resource
                invalidate()
            }

            override fun onLoadCleared(placeholder: Drawable?) {
                if (customSpinePath == path) {
                    customSpineBitmap = null
                    invalidate()
                }
            }
        }
        customSpineTarget = target
        Glide.with(this)
            .asBitmap()
            .load(file)
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .into(target)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownY = event.y
                val key = bandKey
                if (key != null && isInGroupBand(event.y)) {
                    isBandPressed = true
                    onBandPressChanged?.invoke(key, true)
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (isBandPressed && !isInGroupBand(event.y)) {
                    clearBandPress()
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> clearBandPress()
        }
        return super.onTouchEvent(event)
    }

    private fun clearBandPress() {
        if (!isBandPressed) return
        isBandPressed = false
        bandKey?.let { onBandPressChanged?.invoke(it, false) }
    }

    private fun isInGroupBand(y: Float): Boolean {
        if (!hasGroupBand) return false
        val bandCenter = height - ShelfMetrics.BAND_CENTER_FROM_BASELINE_DP * density
        val halfBand = (ShelfMetrics.BAND_HEIGHT_DP / 2f + 2f) * density
        return y in (bandCenter - halfBand)..(bandCenter + halfBand)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateTitleLayout()
    }

    private fun updateTitleLayout() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val badgeArea = if (hasUnread) 17f * density else 0f
        titleTop = 11f * density + badgeArea
        val bandReserve = if (hasGroupBand) {
            (ShelfMetrics.BAND_CENTER_FROM_BASELINE_DP +
                ShelfMetrics.BAND_HEIGHT_DP / 2f +
                ShelfMetrics.BAND_TITLE_GAP_DP) * density
        } else {
            10f * density
        }
        titleBottom = h - bandReserve
        if (titleBottom <= titleTop + 4f * density) {
            titleBottom = h - 4f * density
        }
        titlePaint.textSize = 13f * density
        titlePaint.typeface = titleTypeface
        if (titleCjk) {
            val lineHeight = titlePaint.textSize * 1.13f
            val available = (titleBottom - titleTop).coerceAtLeast(1f)
            val max = (available / lineHeight).toInt().coerceAtLeast(1)
            val cps = codePointStrings(title)
            val display = if (cps.size > max) {
                cps.take((max - 1).coerceAtLeast(0)) + "…"
            } else {
                cps
            }
            stackedChars = display
            stackedLineHeight = lineHeight
            stackedStartY = titleTop + (available - display.size * lineHeight) / 2f +
                titlePaint.textSize * 0.82f
            rotatedTitle = ""
        } else {
            val maxLength = (titleBottom - titleTop).coerceAtLeast(1f)
            rotatedTitle = TextUtils.ellipsize(
                title,
                titlePaint,
                maxLength,
                TextUtils.TruncateAt.END
            ).toString()
            stackedChars = emptyList()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        path.reset()
        path.addRoundRect(0f, 0f, w, h, corner, corner, Path.Direction.CW)

        val save = canvas.save()
        canvas.clipPath(path)
        val customBitmap = customSpineBitmap
        if (customBitmap != null) {
            drawCustomImage(canvas, customBitmap, w, h)
            drawCustomEdgeShading(canvas, w, h)
        } else {
            drawDefaultBackground(canvas, w, h)
        }
        canvas.restoreToCount(save)

        if (hasUnread) {
            badgePaint.color = accentColor
            canvas.drawCircle(w / 2f, 8f * density, 2.6f * density, badgePaint)
        }

        if (isSelected) {
            val overlay = canvas.save()
            canvas.clipPath(path)
            selectionPaint.style = Paint.Style.FILL
            selectionPaint.color = Color.argb(
                58,
                Color.red(accentColor),
                Color.green(accentColor),
                Color.blue(accentColor)
            )
            canvas.drawRect(0f, 0f, w, h, selectionPaint)
            canvas.restoreToCount(overlay)

            selectionBorderPaint.color = accentColor
            selectionBorderPaint.strokeWidth = 1.8f * density
            selectionRect.set(
                1f * density,
                1f * density,
                w - 1f * density,
                h - 1f * density
            )
            canvas.drawRoundRect(selectionRect, corner, corner, selectionBorderPaint)

            val cx = w - 8.5f * density
            val cy = 9f * density
            selectionPaint.style = Paint.Style.FILL
            selectionPaint.color = accentColor
            canvas.drawCircle(cx, cy, 5.8f * density, selectionPaint)

            checkPath.reset()
            checkPath.moveTo(cx - 2.6f * density, cy + 0.2f * density)
            checkPath.lineTo(cx - 0.8f * density, cy + 2f * density)
            checkPath.lineTo(cx + 2.8f * density, cy - 2f * density)
            checkPaint.color = Color.WHITE
            checkPaint.strokeWidth = 1.5f * density
            canvas.drawPath(checkPath, checkPaint)
        }

        if (!isCustomSpine) {
            titlePaint.color = textColor
            titlePaint.clearShadowLayer()
            if (titleCjk) {
                var y = stackedStartY
                for (char in stackedChars) {
                    canvas.drawText(char, w / 2f, y, titlePaint)
                    y += stackedLineHeight
                }
            } else if (rotatedTitle.isNotEmpty()) {
                val cx = w / 2f
                val cy = (titleTop + titleBottom) / 2f
                canvas.save()
                canvas.rotate(90f, cx, cy)
                val baseline = cy - (titlePaint.ascent() + titlePaint.descent()) / 2f
                // titlePaint is center-aligned; drawing at cx keeps the rotated title centered.
                canvas.drawText(rotatedTitle, cx, baseline, titlePaint)
                canvas.restore()
            }
        }

        if (isPressed && !isBandPressed) {
            pressedPaint.color = Color.argb(40, 255, 255, 255)
            canvas.drawPath(path, pressedPaint)
        }

        val grayAlpha = (transitionGrayAlpha * 255f).toInt()
        if (grayAlpha > 0) {
            transitionGrayPaint.alpha = grayAlpha
            canvas.drawPath(path, transitionGrayPaint)
            transitionGrayPaint.alpha = 255
        }
    }

    fun setTransitionGray(alpha: Float) {
        transitionGrayAlpha = alpha
    }

    private fun drawDefaultBackground(canvas: Canvas, w: Float, h: Float) {
        if (isEInk) {
            backgroundPaint.shader = null
            backgroundPaint.color = baseColor
            canvas.drawPath(path, backgroundPaint)
            linePaint.color = Color.argb(55, 0, 0, 0)
            canvas.drawRect(0f, 7f * density, w, 8.2f * density, linePaint)
            canvas.drawRect(0f, h - 8.2f * density, w, h - 7f * density, linePaint)
        } else {
            backgroundPaint.shader = LinearGradient(
                0f, 0f, w, 0f,
                intArrayOf(
                    ColorUtils.blendARGB(baseColor, Color.WHITE, 0.22f),
                    baseColor,
                    ColorUtils.blendARGB(baseColor, Color.BLACK, 0.18f)
                ),
                floatArrayOf(0f, 0.38f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, backgroundPaint)

            linePaint.color = Color.argb(36, 255, 255, 255)
            canvas.drawRect(0f, 6.5f * density, w, 8f * density, linePaint)
            linePaint.color = Color.argb(34, 0, 0, 0)
            canvas.drawRect(0f, h - 8f * density, w, h - 6.5f * density, linePaint)

            linePaint.color = Color.argb(38, 255, 255, 255)
            canvas.drawRect(1.1f * density, 0f, 2f * density, h, linePaint)
            linePaint.color = Color.argb(42, 0, 0, 0)
            canvas.drawRect(w - 2.1f * density, 0f, w - 1.2f * density, h, linePaint)
        }
    }

    private fun drawCustomImage(canvas: Canvas, bitmap: Bitmap, w: Float, h: Float) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val scale = max(w / bw, h / bh)
        imageMatrix.reset()
        imageMatrix.setScale(scale, scale)
        imageMatrix.postTranslate((w - bw * scale) / 2f, (h - bh * scale) / 2f)
        canvas.drawBitmap(bitmap, imageMatrix, imagePaint)
    }

    /**
     * 自定义书脊图片会盖掉默认书脊的渐变高光/阴影，这里补回同样的侧边阴影与上下压线，
     * 让自定义书脊仍有立体的书本厚度。
     */
    private fun drawCustomEdgeShading(canvas: Canvas, w: Float, h: Float) {
        backgroundPaint.shader = LinearGradient(
            0f, 0f, w * 0.42f, 0f,
            Color.argb(26, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w * 0.42f, h, backgroundPaint)
        backgroundPaint.shader = LinearGradient(
            w * 0.62f, 0f, w, 0f,
            Color.TRANSPARENT,
            Color.argb(72, 0, 0, 0),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(w * 0.62f, 0f, w, h, backgroundPaint)

        linePaint.color = Color.argb(44, 255, 255, 255)
        canvas.drawRect(0f, 6.5f * density, w, 8f * density, linePaint)
        linePaint.color = Color.argb(64, 0, 0, 0)
        canvas.drawRect(0f, h - 8f * density, w, h - 6.5f * density, linePaint)
        linePaint.color = Color.argb(38, 255, 255, 255)
        canvas.drawRect(1.1f * density, 0f, 2f * density, h, linePaint)
        linePaint.color = Color.argb(68, 0, 0, 0)
        canvas.drawRect(w - 2.1f * density, 0f, w - 1.2f * density, h, linePaint)
        linePaint.color = Color.WHITE
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    private fun codePointStrings(text: String): List<String> {
        val result = ArrayList<String>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            result.add(String(Character.toChars(cp)))
            i += Character.charCount(cp)
        }
        return result
    }
}
