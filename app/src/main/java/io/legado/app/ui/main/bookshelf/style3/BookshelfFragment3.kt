package io.legado.app.ui.main.bookshelf.style3

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.os.Bundle
import android.view.View
import android.view.ViewOutlineProvider
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.databinding.FragmentBookshelf3Binding
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.main.bookshelf.BaseBookshelfFragment
import io.legado.app.utils.applyStatusBarPadding
import io.legado.app.utils.cnCompare
import io.legado.app.utils.flowWithLifecycleAndDatabaseChangeFirst
import io.legado.app.utils.observeEvent
import io.legado.app.utils.setEdgeEffectColor
import io.legado.app.utils.setLightStatusBar
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * 拟物书脊书架。
 * 顶部主推最近阅读，下面用全部书籍渲染书脊与书架板。
 */
class BookshelfFragment3() : BaseBookshelfFragment(R.layout.fragment_bookshelf3) {

    constructor(position: Int) : this() {
        arguments = Bundle().apply { putInt("position", position) }
    }

    private val binding by viewBinding(FragmentBookshelf3Binding::bind)

    private val shelfAdapter: ShelfAdapter by lazy {
        ShelfAdapter(
            onSpineClick = { openBookInfo(it) },
            onContinueClick = { openBook(it) },
            onLongClick = { openBookInfo(it) },
            loadCover = { cover, book ->
                cover.load(
                    book.getDisplayCover(),
                    book.name,
                    book.author,
                    false,
                    book.origin,
                    this,
                    viewLifecycleOwner.lifecycle
                )
            }
        )
    }

    override var groupId: Long = BookGroup.IdAll
    override var books: List<Book> = emptyList()
    private var lastRead: Book? = null
    private var rows: List<List<SpineSpec>> = emptyList()
    private var booksFlowJob: Job? = null
    private var overflowPopup: ShelfOverflowPopup? = null

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.shelfHeader.applyStatusBarPadding(true)
        initHeaderButtons()
        initRecyclerView()
        applyPalette()
        initBooksData()
    }

    private fun initHeaderButtons() {
        val density = resources.displayMetrics.density
        val outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val inset = ShelfGlass.ICON_BUTTON_INSET_DP * density
                outline.setOval(
                    inset.toInt(),
                    inset.toInt(),
                    (view.width - inset).toInt(),
                    (view.height - inset).toInt()
                )
            }
        }
        listOf(binding.btnSearch, binding.btnMore).forEach { button ->
            button.outlineProvider = outlineProvider
            button.clipToOutline = true
        }
        binding.btnSearch.setOnClickListener {
            startActivity<SearchActivity>()
        }
        binding.btnMore.setOnClickListener {
            overflowPopup?.dismiss()
            overflowPopup = ShelfOverflowPopup(requireContext(), binding.btnMore) { item ->
                onCompatOptionsItemSelected(item)
            }.also { it.show() }
        }
    }

    private fun initRecyclerView() {
        binding.rvBookshelf.apply {
            layoutManager = LinearLayoutManager(context)
            itemAnimator = null
            adapter = shelfAdapter
        }
        binding.refreshLayout.setOnRefreshListener {
            binding.refreshLayout.isRefreshing = false
            activityViewModel.upToc(books)
        }
        binding.rvBookshelf.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            val width = right - left
            val oldWidth = oldRight - oldLeft
            if (width > 0 && width != oldWidth) {
                binding.rvBookshelf.post { rebuildRows() }
            }
        }
        binding.rvBookshelf.post { rebuildRows() }
    }

    override fun upGroup(data: List<BookGroup>) = Unit

    override fun upSort() {
        initBooksData()
    }

    private fun initBooksData() {
        booksFlowJob?.cancel()
        booksFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookDao.flowByGroup(BookGroup.IdAll)
                .map { list ->
                    val sort = AppConfig.getBookSortByGroupId(BookGroup.IdAll)
                    when (sort) {
                        1 -> list.sortedByDescending { it.latestChapterTime }
                        2 -> list.sortedWith { o1, o2 -> o1.name.cnCompare(o2.name) }
                        3 -> list.sortedBy { it.order }
                        4 -> list.sortedByDescending { max(it.latestChapterTime, it.durChapterTime) }
                        else -> list.sortedByDescending { it.durChapterTime }
                    }
                }
                .flowWithLifecycleAndDatabaseChangeFirst(
                    viewLifecycleOwner.lifecycle,
                    Lifecycle.State.RESUMED,
                    AppDatabase.BOOK_TABLE_NAME
                )
                .catch {
                    AppLog.put("书架更新出错", it)
                }
                .conflate()
                .flowOn(Dispatchers.Default)
                .collect { list ->
                    onBooksChanged(list)
                    delay(100)
                }
        }
    }

    private fun onBooksChanged(list: List<Book>) {
        books = list
        lastRead = ShelfMath.pickLastRead(list)
        if (list.isEmpty()) {
            rows = emptyList()
            shelfAdapter.submitList(emptyList())
            binding.llEmpty.isVisible = true
            binding.refreshLayout.isEnabled = false
        } else {
            binding.llEmpty.isVisible = false
            binding.refreshLayout.isEnabled = true
            rebuildRows()
        }
    }

    private fun rebuildRows() {
        if (!isAdded) return
        val recyclerWidth = binding.rvBookshelf.width
        if (recyclerWidth <= 0) {
            rows = emptyList()
            shelfAdapter.submitList(buildItems())
            return
        }
        val palette = ShelfPalettes.current()
        val density = resources.displayMetrics.density
        val availableWidth = (recyclerWidth - 2 * ShelfMetrics.SIDE_PADDING_DP * density)
            .toInt()
            .coerceAtLeast(1)
        val gapPx = (ShelfMetrics.SPINE_GAP_DP * density).toInt()
        val specs = books.map { book ->
            val title = book.name.trim().ifEmpty { getString(R.string.shelf_untitled) }
            val key = ShelfMath.bookKey(book)
            val widthPx = (ShelfMath.spineWidthDp(title) * density).toInt()
            val heightPx = (
                (ShelfMetrics.SPINE_BASE_HEIGHT_DP + ShelfMath.heightJitterDp(key)) * density
                ).toInt()
            val rotation = if (palette.isEInk) 0f else ShelfMath.tiltDegrees(key)
            SpineSpec(
                book = book,
                widthPx = widthPx,
                heightPx = heightPx,
                rotationDeg = rotation,
                key = key
            )
        }
        rows = ShelfMath.partition(specs, availableWidth, gapPx) { it.widthPx }
        shelfAdapter.submitList(buildItems())
    }

    private fun buildItems(): List<ShelfItem> {
        val items = ArrayList<ShelfItem>(rows.size + 1)
        lastRead?.let { items.add(ShelfHeroItem(it)) }
        rows.forEach { items.add(ShelfRowItem(it)) }
        return items
    }

    private fun openBook(book: Book) {
        startActivityForBook(book)
    }

    private fun openBookInfo(book: Book) {
        startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
        }
    }

    override fun gotoTop() {
        if (AppConfig.isEInkMode) {
            binding.rvBookshelf.scrollToPosition(0)
        } else {
            binding.rvBookshelf.smoothScrollToPosition(0)
        }
    }

    private fun applyPalette() {
        val palette = ShelfPalettes.current()
        val density = resources.displayMetrics.density
        binding.root.setBackgroundColor(palette.paper)
        binding.shelfHeader.setBackgroundColor(Color.TRANSPARENT)
        binding.tvShelfTitle.setTextColor(palette.ink)
        binding.tvEmpty.setTextColor(palette.inkSecondary)
        binding.ivEmpty.setColorFilter(palette.inkSecondary)
        binding.refreshLayout.setColorSchemeColors(palette.accent)
        binding.rvBookshelf.setEdgeEffectColor(palette.accent)

        val iconTint = ColorStateList.valueOf(palette.ink)
        ImageViewCompat.setImageTintList(binding.btnSearch, iconTint)
        ImageViewCompat.setImageTintList(binding.btnMore, iconTint)
        binding.btnSearch.background = ShelfGlass.iconButtonStateList(palette, density)
        binding.btnMore.background = ShelfGlass.iconButtonStateList(palette, density)
        binding.btnSearch.backgroundTintList = null
        binding.btnMore.backgroundTintList = null
        val iconElevation = if (palette.isEInk) 0f else 5f * density
        binding.btnSearch.elevation = iconElevation
        binding.btnMore.elevation = iconElevation
    }

    private fun applySystemBars() {
        val activity = activity as? BaseActivity<*> ?: return
        val palette = ShelfPalettes.current()
        activity.window.statusBarColor =
            if (AppConfig.isTransparentStatusBar) Color.TRANSPARENT else palette.paper
        activity.setLightStatusBar(!palette.isDark)
    }

    override fun onResume() {
        super.onResume()
        applySystemBars()
    }

    override fun onPause() {
        overflowPopup?.dismiss()
        overflowPopup = null
        (activity as? BaseActivity<*>)?.setupSystemBar()
        super.onPause()
    }

    override fun onDestroyView() {
        overflowPopup?.dismiss()
        overflowPopup = null
        booksFlowJob?.cancel()
        booksFlowJob = null
        super.onDestroyView()
    }

    @SuppressLint("NotifyDataSetChanged")
    override fun observeLiveBus() {
        super.observeLiveBus()
        observeEvent<String>(EventBus.BOOKSHELF_REFRESH) {
            applyPalette()
            shelfAdapter.notifyDataSetChanged()
        }
    }
}
