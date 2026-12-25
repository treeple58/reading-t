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
    private val titleTypeface = Typeface.create("serif", Typeface.NORMAL)

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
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

    private var baseColor = 0
    private var textColor = 0
    private var accentColor = 0
    private var isEInk = false
    private var isSelected = false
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

    fun bind(
        spec: SpineSpec,
        palette: ShelfPalette,
        showUnread: Boolean,
        onClick: (Book) -> Unit,
        onLongClick: (Book) -> Unit
    ) {
        isEInk = palette.isEInk
        isSelected = spec.selected
        val book = spec.book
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
        setOnClickListener { onClick(book) }
        setOnLongClickListener {
            onLongClick(book)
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
        textColor = ShelfPalettes.textColorForSpine(baseColor)
        customSpinePath = path
        if (path == null) return
        val file = File(path)
        if (!file.exists()) return
        val target = object : CustomTarget<Bitmap>() {
            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                if (customSpinePath != path) return
                customSpineBitmap = resource
                textColor = ShelfPalettes.textColorForSpine(titleAreaAverageColor(resource))
                invalidate()
            }

            override fun onLoadCleared(placeholder: Drawable?) {
                if (customSpinePath == path) {
                    customSpineBitmap = null
                    textColor = ShelfPalettes.textColorForSpine(baseColor)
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

    private fun titleAreaAverageColor(bitmap: Bitmap): Int {
        val sampleWidth = 16
        val sampleHeight = 16
        val sample = Bitmap.createScaledBitmap(bitmap, sampleWidth, sampleHeight, true)
        val left = (sampleWidth * 0.18f).toInt().coerceAtLeast(0)
        val right = (sampleWidth * 0.82f).toInt().coerceAtMost(sampleWidth)
        val top = (sampleHeight * 0.12f).toInt().coerceAtLeast(0)
        val bottom = (sampleHeight * 0.88f).toInt().coerceAtMost(sampleHeight)
        var red = 0
        var green = 0
        var blue = 0
        var count = 0
        for (y in top until bottom) {
            for (x in left until right) {
                val color = sample.getPixel(x, y)
                red += Color.red(color)
                green += Color.green(color)
                blue += Color.blue(color)
                count++
            }
        }
        if (sample !== bitmap) {
            sample.recycle()
        }
        if (count == 0) return Color.GRAY
        return Color.rgb(red / count, green / count, blue / count)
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
        titleBottom = h - 10f * density
        if (titleBottom <= titleTop + 4f * density) {
            titleBottom = h - 4f * density
        }
        titlePaint.textSize = 11.5f * density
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

        titlePaint.color = textColor
        if (customBitmap != null) {
            val shadowColor = if (ColorUtils.calculateLuminance(textColor) > 0.5) {
                Color.argb(165, 0, 0, 0)
            } else {
                Color.argb(150, 255, 255, 255)
            }
            titlePaint.setShadowLayer(2f * density, 0f, 1f * density, shadowColor)
        } else {
            titlePaint.clearShadowLayer()
        }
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
            val textWidth = titlePaint.measureText(rotatedTitle)
            val baseline = cy - (titlePaint.ascent() + titlePaint.descent()) / 2f
            canvas.drawText(rotatedTitle, cx - textWidth / 2f, baseline, titlePaint)
            canvas.restore()
        }
        if (customBitmap != null) {
            titlePaint.clearShadowLayer()
        }

        if (isPressed) {
            pressedPaint.color = Color.argb(40, 255, 255, 255)
            canvas.drawPath(path, pressedPaint)
        }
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
