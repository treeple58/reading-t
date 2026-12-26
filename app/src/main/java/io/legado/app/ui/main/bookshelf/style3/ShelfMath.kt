package io.legado.app.ui.main.bookshelf.style3

import io.legado.app.data.entities.Book
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class SpineSpec(
    val book: Book,
    val widthPx: Int,
    val heightPx: Int,
    val rotationDeg: Float,
    val key: String,
    val selected: Boolean = false,
    val leadingBookend: Boolean = false,
    val trailingBookend: Boolean = false,
    val leadingGapPx: Int = 0,
    val collisionWidthPx: Int = widthPx,
    val viewOffsetXPx: Int = 0,
    val bottomLiftPx: Int = 0,
    val bandKey: Long? = null,
    val bandName: String? = null
)

internal object ShelfMetrics {
    const val SIDE_PADDING_DP = 14
    const val SPINE_BASE_HEIGHT_DP = 153
    const val SPINE_HEIGHT_JITTER_DP = 4
    const val SPINE_MIN_WIDTH_DP = 36
    const val SPINE_MAX_WIDTH_DP = 56
    const val SPINE_THIN_SCALE = 0.80f
    const val SPINE_THIN_MIN_WIDTH_DP = 30
    const val SPINE_THIN_MAX_WIDTH_DP = 46
    const val CUSTOM_SPINE_WIDTH_DP = 44
    const val CUSTOM_SPINE_MIN_SCALE = 0.5f
    const val CUSTOM_SPINE_MAX_SCALE = 1.5f
    const val SPINE_GAP_DP = 1
    const val GROUP_GAP_DP = 18
    const val BOOKEND_WIDTH_DP = 12
    const val BOOKEND_HEIGHT_RATIO = 0.5f
    const val UNGROUPED_LEAN_DEGREES = -9f
    const val BAND_HEIGHT_DP = 20f
    const val BAND_CENTER_FROM_BASELINE_DP = 30f
    const val BAND_TITLE_GAP_DP = 2f
    const val ROW_HEIGHT_DP = 194
    const val BOARD_HEIGHT_DP = 12
    const val BOARD_SHADOW_DP = 16
}

internal object ShelfMath {

    fun hasStarted(book: Book): Boolean =
        !book.durChapterTitle.isNullOrBlank() || book.durChapterIndex > 0 || book.durChapterPos > 0

    fun readProgress(book: Book): Int {
        if (!hasStarted(book)) return 0
        val total = book.totalChapterNum
        if (total <= 0) return 0
        val read = (book.durChapterIndex.coerceAtLeast(0) + 1).coerceAtMost(total)
        return (read * 100f / total).roundToInt().coerceIn(0, 100)
    }

    fun pickLastRead(books: List<Book>): Book? {
        if (books.isEmpty()) return null
        val started = books.filter { hasStarted(it) }
        return (started.ifEmpty { books }).maxByOrNull { it.durChapterTime }
    }

    fun bookKey(book: Book): String = "${book.bookUrl}\u0001${book.name}\u0001${book.author}"

    fun spineWidthDp(title: String): Int {
        val length = title.codePointCount(0, title.length).coerceAtMost(16)
        return (ShelfMetrics.SPINE_MIN_WIDTH_DP + length * 1.5f)
            .roundToInt()
            .coerceIn(ShelfMetrics.SPINE_MIN_WIDTH_DP, ShelfMetrics.SPINE_MAX_WIDTH_DP)
    }

    fun scaledSpineWidthDp(baseWidthDp: Int, scale: Float): Int {
        val clamped = scale.coerceIn(
            ShelfMetrics.CUSTOM_SPINE_MIN_SCALE,
            ShelfMetrics.CUSTOM_SPINE_MAX_SCALE
        )
        return (baseWidthDp * clamped).roundToInt().coerceAtLeast(1)
    }

    fun spineWidthDp(title: String, key: String, thin: Boolean): Int {
        val rawWidth = spineWidthDp(title) + spineWidthJitterDp(key)
        val scale = if (thin) ShelfMetrics.SPINE_THIN_SCALE else 1f
        val minWidth = if (thin) {
            ShelfMetrics.SPINE_THIN_MIN_WIDTH_DP
        } else {
            ShelfMetrics.SPINE_MIN_WIDTH_DP
        }
        val maxWidth = if (thin) {
            ShelfMetrics.SPINE_THIN_MAX_WIDTH_DP
        } else {
            ShelfMetrics.SPINE_MAX_WIDTH_DP
        }
        return (rawWidth * scale).roundToInt().coerceIn(minWidth, maxWidth)
    }

    fun heightJitterDp(key: String): Int {
        val hash = key.hashCode()
        return ((hash ushr 13) and 0xFF) % (ShelfMetrics.SPINE_HEIGHT_JITTER_DP * 2 + 1) -
            ShelfMetrics.SPINE_HEIGHT_JITTER_DP
    }

    /**
     * 在书名长度决定的宽度上叠加一点确定性的厚度差，
     * 让书脊不只是高度不同，同时仍保持在统一的书脊宽度范围内。
     */
    fun spineWidthJitterDp(key: String): Int {
        val hash = key.hashCode()
        return ((hash ushr 21) and 0xFF) % 7 - 3
    }

    fun tiltDegrees(key: String): Float {
        val hash = key.hashCode()
        if (((hash ushr 5) and 0x3) != 0) return 0f
        val step = ((hash ushr 9) and 0x7) - 3
        return step * 0.5f
    }

    fun spineColorIndex(key: String, count: Int): Int {
        if (count <= 0) return 0
        return Math.floorMod(key.hashCode(), count)
    }

    /**
     * 书脊绕底部中心旋转后，实际外接矩形向左伸出的部分。
     * 当前只使用负角度（最左/最右书向左斜靠），正值按 0 处理。
     */
    fun leaningLeftOverhangPx(widthPx: Int, heightPx: Int, rotationDeg: Float): Int {
        if (rotationDeg >= 0f) return 0
        val radians = Math.toRadians(rotationDeg.toDouble())
        val sinAbs = abs(sin(radians))
        val cosine = cos(radians)
        val overhang = heightPx * sinAbs - widthPx / 2.0 * (1.0 - cosine)
        return ceil(overhang).toInt().coerceAtLeast(0)
    }

    /**
     * 书脊绕底部中心旋转后，最低的底角会落到原底边以下；
     * 布局时把整本书上提这个距离，旋转后的外接矩形才不会压进书架板。
     */
    fun leaningBottomLiftPx(widthPx: Int, rotationDeg: Float): Int {
        if (rotationDeg == 0f) return 0
        val radians = Math.toRadians(rotationDeg.toDouble())
        return ceil(widthPx / 2.0 * abs(sin(radians))).toInt().coerceAtLeast(0)
    }

    fun isCjkDominant(text: String): Boolean {
        if (text.isEmpty()) return false
        var cjk = 0
        var letters = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            if (cp <= ' '.code) continue
            letters++
            if (isCjk(cp)) cjk++
        }
        return letters > 0 && cjk * 10 >= letters * 6
    }

    private fun isCjk(cp: Int): Boolean {
        return (cp in 0x4E00..0x9FFF) ||
            (cp in 0x3400..0x4DBF) ||
            (cp in 0xF900..0xFAFF) ||
            (cp in 0x3040..0x30FF) ||
            (cp in 0xAC00..0xD7AF) ||
            (cp in 0x3100..0x312F)
    }

    fun <T> partition(
        items: List<T>,
        availableWidthPx: Int,
        gapPx: Int,
        widthOf: (T) -> Int
    ): List<List<T>> {
        if (items.isEmpty()) return emptyList()
        val limit = availableWidthPx.coerceAtLeast(1)
        val rows = mutableListOf<List<T>>()
        var row = mutableListOf<T>()
        var used = 0
        for (item in items) {
            val width = widthOf(item).coerceAtLeast(1)
            val extra = if (row.isEmpty()) width else gapPx + width
            if (row.isNotEmpty() && used + extra > limit) {
                rows.add(row)
                row = mutableListOf()
                row.add(item)
                used = width
            } else {
                row.add(item)
                used += extra
            }
        }
        if (row.isNotEmpty()) rows.add(row)
        return rows
    }
}
