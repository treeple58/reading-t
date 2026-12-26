package io.legado.app.ui.main.bookshelf.coverflow

import android.content.Context
import android.content.Intent
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.databinding.ViewNovelFlowBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.main.bookshelf.style3.ShelfMath
import io.legado.app.ui.main.bookshelf.style3.ShelfPalettes
import io.legado.app.utils.applyNavigationBarPadding
import io.legado.app.utils.applyStatusBarPadding
import io.legado.app.utils.cnCompare
import io.legado.app.utils.startActivityForBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * 横屏 NovelFlow：平面封面横向堆叠，中间选中项置顶。
 */
class NovelFlowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : android.widget.FrameLayout(context, attrs) {

    var onSearchClick: (() -> Unit)? = null
    var onMoreClick: ((View) -> Unit)? = null
    var onDiscoveryClick: (() -> Unit)? = null
    var onRssClick: (() -> Unit)? = null
    var onMyClick: (() -> Unit)? = null

    private val binding = ViewNovelFlowBinding.inflate(LayoutInflater.from(context), this, true)
    private val snapHelper = LinearSnapHelper()

    private var coverAdapter: CoverFlowAdapter? = null
    private var adapterReady = false
    private var currentCoverHeight = 0
    private var currentSlotWidth = 0
    private var currentItemHeight = 0
    private var slotWidth = 1

    private var started = false
    private var scope: CoroutineScope? = null
    private var booksJob: Job? = null
    private var groups: List<BookGroup> = emptyList()
    private var selectedGroupId = BookGroup.IdAll
    private var books: List<Book> = emptyList()
    private var selectedBookUrl: String? = null
    private var selectedBook: Book? = null
    private var groupObserverAttached = false

    private val groupObserver = Observer<List<BookGroup>> { onGroupsChanged(it) }

    init {
        isClickable = true
        isFocusable = true
        clipChildren = false
        clipToPadding = false
        bindPalette()
        bindInsets()
        bindActions()
        hideBookInfo()
        binding.rvCovers.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left > 0 && bottom - top > 0 &&
                (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)
            ) {
                ensureAdapter()
            }
        }
        binding.rvCovers.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                updateCarousel()
            }
        })
    }

    fun start(lifecycleOwner: LifecycleOwner) {
        if (started) return
        started = true
        scope = lifecycleOwner.lifecycleScope
        refreshShortcuts()
        appDb.bookGroupDao.show.observeForever(groupObserver)
        groupObserverAttached = true
        loadBooks(selectedGroupId)
        ensureAdapter()
    }

    fun stop() {
        if (!started) return
        started = false
        booksJob?.cancel()
        booksJob = null
        if (groupObserverAttached) {
            appDb.bookGroupDao.show.removeObserver(groupObserver)
            groupObserverAttached = false
        }
        scope = null
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    private fun bindPalette() {
        val palette = ShelfPalettes.current()
        setBackgroundColor(palette.paper)
        binding.tvGroup.setTextColor(palette.ink)
        binding.btnSearch.setColorFilter(palette.ink)
        binding.btnMore.setColorFilter(palette.ink)
        binding.btnDiscovery.setColorFilter(palette.ink)
        binding.btnRss.setColorFilter(palette.ink)
        binding.btnMy.setColorFilter(palette.ink)
        binding.tvProgress.setTextColor(palette.inkSecondary)
        binding.tvBookTitle.setTextColor(palette.ink)
        binding.tvAuthor.setTextColor(palette.inkSecondary)
        binding.tvDetail.setTextColor(palette.ink)
        binding.tvEmpty.setTextColor(palette.inkSecondary)
        val center = if (palette.isDark) {
            val base = androidx.core.graphics.ColorUtils.blendARGB(
                palette.paper,
                palette.shelfTop,
                0.72f
            )
            androidx.core.graphics.ColorUtils.blendARGB(base, palette.accent, 0.12f)
        } else {
            androidx.core.graphics.ColorUtils.blendARGB(palette.paper, palette.shelfTop, 0.68f)
        }
        binding.backdrop.setColors(center, palette.paper)
        binding.tvGroup.text = context.getString(R.string.novelflow_all_books)
        refreshShortcuts()
    }

    private fun bindInsets() {
        binding.topBar.applyStatusBarPadding()
        binding.bottomBar.applyNavigationBarPadding(true)
    }

    fun refreshShortcuts() {
        binding.btnDiscovery.isVisible = AppConfig.showDiscovery
        binding.btnRss.isVisible = AppConfig.showRSS
    }

    private fun bindActions() {
        binding.tvGroup.setOnClickListener { showGroupMenu() }
        binding.btnDiscovery.setOnClickListener { onDiscoveryClick?.invoke() }
        binding.btnRss.setOnClickListener { onRssClick?.invoke() }
        binding.btnMy.setOnClickListener { onMyClick?.invoke() }
        binding.btnSearch.setOnClickListener { onSearchClick?.invoke() }
        binding.btnMore.setOnClickListener { onMoreClick?.invoke(it) }
        binding.tvDetail.setOnClickListener {
            selectedBook?.let { openBookInfo(it) }
        }
    }

    private fun onGroupsChanged(list: List<BookGroup>) {
        groups = list.filter { it.groupId != BookGroup.IdAll }
        if (selectedGroupId != BookGroup.IdAll &&
            groups.none { it.groupId == selectedGroupId }
        ) {
            selectedGroupId = BookGroup.IdAll
            selectedBookUrl = null
            selectedBook = null
            updateGroupLabel()
            loadBooks(BookGroup.IdAll)
        } else {
            updateGroupLabel()
        }
    }

    private fun updateGroupLabel() {
        val label = if (selectedGroupId == BookGroup.IdAll) {
            context.getString(R.string.novelflow_all_books)
        } else {
            groups.firstOrNull { it.groupId == selectedGroupId }
                ?.let { group -> group.groupName.trim().ifEmpty { group.getManageName(context) } }
                ?: context.getString(R.string.novelflow_all_books)
        }
        if (binding.tvGroup.text != label) {
            binding.tvGroup.text = label
        }
    }

    private fun showGroupMenu() {
        val popup = PopupMenu(context, binding.tvGroup)
        popup.menu.add(Menu.NONE, 0, 0, context.getString(R.string.novelflow_all_books)).apply {
            setCheckable(true)
            setChecked(selectedGroupId == BookGroup.IdAll)
        }
        groups.forEachIndexed { index, group ->
            val name = group.groupName.trim().ifEmpty { group.getManageName(context) }
            popup.menu.add(Menu.NONE, index + 1, index + 1, name).apply {
                setCheckable(true)
                setChecked(selectedGroupId == group.groupId)
            }
        }
        popup.setOnMenuItemClickListener { item ->
            val groupId = if (item.itemId == 0) {
                BookGroup.IdAll
            } else {
                groups.getOrNull(item.itemId - 1)?.groupId ?: return@setOnMenuItemClickListener true
            }
            selectGroup(groupId)
            true
        }
        popup.show()
    }

    private fun selectGroup(groupId: Long) {
        if (selectedGroupId == groupId) return
        selectedGroupId = groupId
        selectedBookUrl = null
        selectedBook = null
        updateGroupLabel()
        loadBooks(groupId)
    }

    private fun loadBooks(groupId: Long) {
        booksJob?.cancel()
        val currentScope = scope ?: return
        booksJob = currentScope.launch {
            appDb.bookDao.flowByGroup(groupId)
                .map { sortBooks(it, groupId) }
                .flowOn(Dispatchers.Default)
                .catch { it.printStackTrace() }
                .collect { onBooksChanged(it) }
        }
    }

    private fun sortBooks(list: List<Book>, groupId: Long): List<Book> {
        return when (AppConfig.getBookSortByGroupId(groupId)) {
            1 -> list.sortedByDescending { it.latestChapterTime }
            2 -> list.sortedWith { a, b -> a.name.cnCompare(b.name) }
            3 -> list.sortedBy { it.order }
            4 -> list.sortedByDescending { max(it.latestChapterTime, it.durChapterTime) }
            else -> list.sortedByDescending { it.durChapterTime }
        }
    }

    private fun onBooksChanged(list: List<Book>) {
        books = list
        if (list.isEmpty()) {
            showEmpty()
        } else if (adapterReady) {
            submitBooks(list)
        }
    }

    private fun ensureAdapter() {
        val rvWidth = binding.rvCovers.width
        val rvHeight = binding.rvCovers.height
        if (rvWidth <= 0 || rvHeight <= 0) return
        val reflectionGap = (4f * resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val groupHeight = (rvHeight * 0.94f).toInt().coerceAtLeast(1)
        val coverHeight = ((groupHeight - reflectionGap) / 1.20f).toInt().coerceAtLeast(1)
        val reflectionHeight = (coverHeight * 0.20f).toInt().coerceAtLeast(1)
        val coverWidth = (coverHeight * 5f / 7f).toInt().coerceAtLeast(1)
        val newSlotWidth = (coverWidth * 0.80f).toInt().coerceAtLeast(1)
        if (adapterReady &&
            coverHeight == currentCoverHeight &&
            newSlotWidth == currentSlotWidth &&
            rvHeight == currentItemHeight
        ) {
            return
        }
        snapHelper.attachToRecyclerView(null)
        binding.rvCovers.adapter = null
        val padding = max(0, (rvWidth - newSlotWidth) / 2)
        binding.rvCovers.setPadding(padding, 0, padding, 0)
        binding.rvCovers.layoutManager = LinearLayoutManager(
            context,
            RecyclerView.HORIZONTAL,
            false
        )
        binding.rvCovers.setHasFixedSize(true)
        binding.rvCovers.itemAnimator = null
        val adapter = CoverFlowAdapter(
            coverWidth = coverWidth,
            coverHeight = coverHeight,
            reflectionHeight = reflectionHeight,
            reflectionGap = reflectionGap,
            slotWidth = newSlotWidth,
            itemHeight = rvHeight
        ) { position -> onCoverClick(position) }
        binding.rvCovers.adapter = adapter
        coverAdapter = adapter
        snapHelper.attachToRecyclerView(binding.rvCovers)
        currentCoverHeight = coverHeight
        currentSlotWidth = newSlotWidth
        currentItemHeight = rvHeight
        slotWidth = newSlotWidth
        adapterReady = true
        if (books.isEmpty()) {
            showEmpty()
        } else {
            submitBooks(books)
        }
    }

    private fun submitBooks(list: List<Book>) {
        val adapter = coverAdapter ?: return
        binding.tvEmpty.isVisible = false
        val targetUrl = selectedBookUrl?.takeIf { url -> list.any { it.bookUrl == url } }
            ?: ShelfMath.pickLastRead(list)?.bookUrl
            ?: list.firstOrNull()?.bookUrl
        val targetIndex = list.indexOfFirst { it.bookUrl == targetUrl }.coerceAtLeast(0)
        adapter.submitList(list) {
            binding.rvCovers.post {
                if (coverAdapter?.currentList?.isNotEmpty() == true) {
                    centerOnPosition(targetIndex, smooth = false)
                    updateCarousel()
                }
            }
        }
    }

    private fun centerOnPosition(position: Int, smooth: Boolean) {
        val layoutManager = binding.rvCovers.layoutManager as? LinearLayoutManager ?: return
        if (position < 0) return
        if (smooth) {
            val scroller = object : LinearSmoothScroller(context) {
                override fun getVerticalSnapPreference(): Int = SNAP_TO_START
                override fun getHorizontalSnapPreference(): Int = SNAP_TO_START
                override fun calculateSpeedPerPixel(displayMetrics: android.util.DisplayMetrics): Float {
                    return 72f / displayMetrics.densityDpi
                }
            }
            scroller.targetPosition = position
            layoutManager.startSmoothScroll(scroller)
        } else {
            layoutManager.scrollToPositionWithOffset(position, 0)
            binding.rvCovers.post {
                val view = binding.rvCovers.findViewHolderForAdapterPosition(position)?.itemView
                if (view != null) {
                    val dx = ((view.left + view.right) / 2f - binding.rvCovers.width / 2f).toInt()
                    if (abs(dx) > 1) binding.rvCovers.scrollBy(dx, 0)
                }
                updateCarousel()
            }
        }
    }

    private fun updateCarousel() {
        val rv = binding.rvCovers
        if (rv.width <= 0) return
        val centerX = rv.width / 2f
        val slot = slotWidth.toFloat().coerceAtLeast(1f)
        var centerChild: View? = null
        var bestDistance = Float.MAX_VALUE
        for (i in 0 until rv.childCount) {
            val child = rv.getChildAt(i)
            val distance = abs((child.left + child.right) / 2f - centerX)
            val scale = (1f - 0.11f * (distance / slot)).coerceAtLeast(0.65f)
            child.scaleX = scale
            child.scaleY = scale
            if (distance < bestDistance) {
                bestDistance = distance
                centerChild = child
            }
        }
        val centerPosition = centerChild?.let { rv.getChildAdapterPosition(it) }
            ?: RecyclerView.NO_POSITION
        if (centerPosition != RecyclerView.NO_POSITION) {
            updateSelected(centerPosition)
        }
    }

    private fun updateSelected(position: Int) {
        val list = coverAdapter?.currentList ?: return
        val book = list.getOrNull(position) ?: return
        selectedBookUrl = book.bookUrl
        selectedBook = book
        binding.tvBookTitle.text = book.name.trim().ifEmpty { context.getString(R.string.shelf_untitled) }
        binding.tvProgress.text = readProgressText(book)
        binding.tvAuthor.text = book.author
        binding.tvAuthor.isVisible = book.author.isNotBlank()
        binding.bookInfo.isVisible = true
        binding.tvProgress.isVisible = true
        binding.tvDetail.isVisible = true
        binding.tvEmpty.isVisible = false
    }

    private fun readProgressText(book: Book): String {
        val chapterTitle = book.durChapterTitle?.trim().orEmpty()
        val readChapter = when {
            !ShelfMath.hasStarted(book) -> context.getString(R.string.book_info_progress_unread)
            chapterTitle.isEmpty() -> context.getString(
                R.string.shelf_chapter_number,
                book.durChapterIndex.coerceAtLeast(0) + 1,
                ""
            )
            else -> chapterTitle
        }
        return context.getString(R.string.shelf_read_to, readChapter) +
            " · " +
            context.getString(R.string.shelf_progress, ShelfMath.readProgress(book))
    }

    private fun hideBookInfo() {
        binding.tvProgress.isVisible = false
        binding.bookInfo.isVisible = false
        binding.tvDetail.isVisible = false
    }

    private fun showEmpty() {
        selectedBookUrl = null
        selectedBook = null
        binding.tvEmpty.isVisible = true
        binding.tvBookTitle.text = ""
        binding.tvAuthor.text = ""
        binding.tvProgress.text = ""
        hideBookInfo()
        coverAdapter?.submitList(emptyList())
    }

    private fun onCoverClick(position: Int) {
        val book = coverAdapter?.currentList?.getOrNull(position) ?: return
        if (book.bookUrl == selectedBookUrl) {
            context.startActivityForBook(book)
        } else {
            centerOnPosition(position, smooth = true)
        }
    }

    private fun openBookInfo(book: Book) {
        val intent = Intent(context, BookInfoActivity::class.java).apply {
            putExtra("name", book.name)
            putExtra("author", book.author)
        }
        context.startActivity(intent)
    }

}
