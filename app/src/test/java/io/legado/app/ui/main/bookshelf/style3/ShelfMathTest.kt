package io.legado.app.ui.main.bookshelf.style3

import io.legado.app.data.entities.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfMathTest {

    private fun book(
        name: String,
        started: Boolean = false,
        time: Long = 0L,
        index: Int = 0,
        total: Int = 100,
        pos: Int = 0
    ) = Book(
        bookUrl = "url:$name",
        name = name,
        author = "author",
        durChapterTitle = if (started) "chapter" else null,
        durChapterIndex = index,
        durChapterPos = pos,
        durChapterTime = time,
        totalChapterNum = total
    )

    @Test
    fun readProgressHandlesUnreadAndBounds() {
        assertEquals(0, ShelfMath.readProgress(book("unread", total = 100)))
        assertEquals(50, ShelfMath.readProgress(book("started", started = true, index = 49)))
        assertEquals(100, ShelfMath.readProgress(book("finished", started = true, index = 99)))
        assertEquals(100, ShelfMath.readProgress(book("overflow", started = true, index = 500)))
        assertEquals(0, ShelfMath.readProgress(book("noToc", started = true, index = 3, total = 0)))
    }

    @Test
    fun lastReadPrefersStartedBooksThenFallsBackToNewest() {
        val unreadNewest = book("unreadNewest", time = 500L)
        val startedOlder = book("startedOlder", started = true, time = 100L)
        val startedNewer = book("startedNewer", started = true, time = 300L)
        assertEquals(
            "startedNewer",
            ShelfMath.pickLastRead(listOf(unreadNewest, startedOlder, startedNewer))?.name
        )
        assertEquals(
            "unreadNewest",
            ShelfMath.pickLastRead(listOf(book("old", time = 10L), unreadNewest))?.name
        )
        assertNull(ShelfMath.pickLastRead(emptyList()))
    }

    @Test
    fun partitionWrapsAtAvailableWidthAndKeepsOversizeItem() {
        val rows = ShelfMath.partition(listOf(30, 30, 30, 30), 100, 5) { it }
        assertEquals(listOf(listOf(30, 30, 30), listOf(30)), rows)
        val oversize = ShelfMath.partition(listOf(150, 30), 100, 5) { it }
        assertEquals(listOf(listOf(150), listOf(30)), oversize)
        assertTrue(ShelfMath.partition(emptyList<Int>(), 100, 2) { it }.isEmpty())
    }

    @Test
    fun spineWidthAndJitterStayBounded() {
        assertTrue(ShelfMath.spineWidthDp("a") in 36..56)
        assertTrue(ShelfMath.spineWidthDp("这是一个特别特别特别长的书名") in 36..56)
        val key = ShelfMath.bookKey(book("name"))
        val jitter = ShelfMath.heightJitterDp(key)
        assertTrue(jitter in -4..4)
        assertTrue(ShelfMath.spineWidthJitterDp(key) in -3..3)
        assertTrue(ShelfMath.tiltDegrees(key) in -1.5f..2.0f)
    }

    @Test
    fun paletteIndexAndTitleDirectionAreStable() {
        assertTrue(ShelfMath.spineColorIndex("key", 12) in 0..11)
        assertEquals(ShelfMath.spineColorIndex("key", 12), ShelfMath.spineColorIndex("key", 12))
        assertTrue(ShelfMath.isCjkDominant("诡秘之主"))
        assertFalse(ShelfMath.isCjkDominant("Harry Potter"))
        assertFalse(ShelfMath.isCjkDominant(""))
    }
}
