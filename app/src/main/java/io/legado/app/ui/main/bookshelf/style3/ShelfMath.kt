package io.legado.app.ui.main.bookshelf.style3

import io.legado.app.data.entities.Book
import kotlin.math.roundToInt

internal data class SpineSpec(
    val book: Book,
    val widthPx: Int,
    val heightPx: Int,
    val rotationDeg: Float,
    val key: String,
    val selected: Boolean = false,
    val leadingBookend: Boolean = false,
    val leadingGapPx: Int = 0
)

internal object ShelfMetrics {
    const val SIDE_PADDING_DP = 14
    const val SPINE_BASE_HEIGHT_DP = 153
    const val SPINE_HEIGHT_JITTER_DP = 4
    const val SPINE_MIN_WIDTH_DP = 36
    const val SPINE_MAX_WIDTH_DP = 56
    const val CUSTOM_SPINE_WIDTH_DP = 44
    const val SPINE_GAP_DP = 2
    const val GROUP_GAP_DP = 18
    const val BOOKEND_WIDTH_DP = 12
    const val BOOKEND_HEIGHT_RATIO = 0.5f
    const val GROUP_LEAN_DEGREES = -6f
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

    fun heightJitterDp(key: String): Int {
        val hash = key.hashCode()
        return ((hash ushr 13) and 0xFF) % (ShelfMetrics.SPINE_HEIGHT_JITTER_DP * 2 + 1) -
            ShelfMetrics.SPINE_HEIGHT_JITTER_DP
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
