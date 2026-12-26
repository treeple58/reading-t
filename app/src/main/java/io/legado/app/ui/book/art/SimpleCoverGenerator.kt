package io.legado.app.ui.book.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import io.legado.app.data.entities.Book
import io.legado.app.ui.main.bookshelf.style3.ShelfMath
import io.legado.app.ui.main.bookshelf.style3.ShelfPalette
import io.legado.app.ui.main.bookshelf.style3.ShelfPalettes

/**
 * 与默认书脊配对的简洁封面。
 *
 * 颜色直接取自当前主题下该书的默认书脊颜色；封面只保留书名、作者、
 * 细线和细边框，不依赖插画素材。
 */
internal object SimpleCoverGenerator {

    const val WIDTH = 800
    const val HEIGHT = 1120

    fun generate(
        book: Book,
        palette: ShelfPalette,
        fallbackTitle: String,
    ): Bitmap {
        val colorIndex = ShelfMath.spineColorIndex(
            ShelfMath.bookKey(book),
            palette.spineColors.size
        )
        val baseColor = palette.spineColors[colorIndex]
        val inkColor = ShelfPalettes.textColorForSpine(baseColor)

        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val topColor = ColorUtils.blendARGB(baseColor, Color.WHITE, 0.055f)
        val bottomColor = ColorUtils.blendARGB(baseColor, Color.BLACK, 0.09f)
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f,
                0f,
                0f,
                HEIGHT.toFloat(),
                topColor,
                bottomColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), background)

        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(55, 0, 0, 0)
        }
        canvas.drawLine(0f, HEIGHT * 0.055f, WIDTH.toFloat(), HEIGHT * 0.055f, rulePaint)
        canvas.drawLine(0f, HEIGHT * 0.945f, WIDTH.toFloat(), HEIGHT * 0.945f, rulePaint)

        val insetX = WIDTH * 0.075f
        val insetY = HEIGHT * 0.075f
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = ColorUtils.setAlphaComponent(inkColor, 48)
        }
        canvas.drawRoundRect(
            insetX,
            insetY,
            WIDTH - insetX,
            HEIGHT - insetY,
            4f,
            4f,
            framePaint
        )

        val title = book.name.trim().ifEmpty { fallbackTitle }
        drawTitle(canvas, title, inkColor)

        val author = book.author.trim()
        if (author.isNotEmpty()) {
            drawAuthor(canvas, author, inkColor)
        }
        return bitmap
    }

    private fun drawTitle(canvas: Canvas, title: String, inkColor: Int) {
        val chars = title.toList()
        if (chars.isEmpty()) return

        val perLine = when {
            chars.size <= 4 -> chars.size
            chars.size <= 9 -> 3
            chars.size <= 16 -> 4
            else -> 5
        }
        val lines = chars.chunked(perLine).map { it.joinToString("") }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Typeface.create("serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            color = inkColor
        }

        var textSize = if (lines.size == 1) WIDTH * 0.1308f else WIDTH * 0.1154f
        val maxBlockHeight = HEIGHT * 0.42f
        val maxLineWidth = (WIDTH - 2f * WIDTH * 0.075f) * 0.9f

        fun blockHeight(): Float = textSize * LINE_HEIGHT_MULTIPLIER * lines.size
        fun widestLine(): Float {
            paint.textSize = textSize
            return lines.maxOf { paint.measureText(it) }
        }

        while (textSize > 24f && (blockHeight() > maxBlockHeight || widestLine() > maxLineWidth)) {
            textSize *= 0.94f
        }
        paint.textSize = textSize

        val lineHeight = textSize * LINE_HEIGHT_MULTIPLIER
        val blockHeight = lineHeight * lines.size
        val startY = HEIGHT * 0.34f - blockHeight / 2f
        val metrics = paint.fontMetrics
        for ((index, line) in lines.withIndex()) {
            val centerY = startY + lineHeight * index + lineHeight / 2f
            val baseline = centerY - (metrics.ascent + metrics.descent) / 2f
            canvas.drawText(line, WIDTH / 2f, baseline, paint)
        }
    }

    private fun drawAuthor(canvas: Canvas, author: String, inkColor: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            color = ColorUtils.setAlphaComponent(inkColor, 220)
            textSize = WIDTH * 0.062f
        }
        val maxWidth = (WIDTH - 2f * WIDTH * 0.075f) * 0.82f
        val measured = paint.measureText(author)
        if (measured > maxWidth) {
            paint.textSize *= maxWidth / measured
        }
        val metrics = paint.fontMetrics
        val top = HEIGHT * 0.85f
        val baseline = top - metrics.ascent
        canvas.drawText(author, WIDTH / 2f, baseline, paint)
    }

    private const val LINE_HEIGHT_MULTIPLIER = 1.22f
}
