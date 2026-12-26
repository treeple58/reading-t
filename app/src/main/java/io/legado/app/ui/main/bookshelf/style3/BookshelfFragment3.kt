package io.legado.app.ui.main.bookshelf.style3


import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.CheckBox
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.databinding.FragmentBookshelf3Binding
import io.legado.app.help.book.isLocal
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.ui.book.art.BookArtEditActivity
import io.legado.app.ui.book.group.GroupEditDialog
import io.legado.app.ui.book.group.GroupSelectDialog
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.main.bookshelf.BaseBookshelfFragment
import io.legado.app.utils.applyTint
import io.legado.app.utils.cnCompare
import io.legado.app.utils.dpToPx
import io.legado.app.utils.flowWithLifecycleAndDatabaseChangeFirst
import io.legado.app.utils.observeEvent
import io.legado.app.utils.setEdgeEffectColor
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * 拟物书脊书架。
 * 顶部主推最近阅读，下面按分组渲染书堆：分组有书立和纸卷腰封；
 * 未分组区有书立，只有最右一本斜立。
 */
class BookshelfFragment3() : BaseBookshelfFragment(R.layout.fragment_bookshelf3),
    GroupSelectDialog.CallBack {

    constructor(position: Int) : this() {
        arguments = Bundle().apply { putInt("position", position) }
    }

    companion object {
        private const val GROUP_REQUEST_CODE = 100
    }

    private val binding by viewBinding(FragmentBookshelf3Binding::bind)

    private val shelfAdapter: ShelfAdapter by lazy {
        ShelfAdapter(
            onSpineClick = { book, _ ->
                if (selectionMode) {
                    toggleSelection(book)
                } else {
                    openBookInfo(book)
                }
            },
            onContinueClick = { openBook(it) },
            onSpineLongClick = {
                if (selectionMode) {
                    toggleSelection(it)
                } else {
                    enterSelection(it)
                }
            },
            onBandLongClick = { groupId ->
                bookGroups.firstOrNull { it.groupId == groupId }?.let { group ->
                    showDialogFragment(GroupEditDialog(group))
                }
            },
            onHeroLongClick = { openBookInfo(it) },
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
    private var bookGroups: List<BookGroup> = emptyList()

    private var selectionMode = false
    private val selectedBookUrls = mutableSetOf<String>()
    private var selectionMenuShown = false
    private var selectionBackCallback: OnBackPressedCallback? = null
    private var appliedThinSpines: Boolean? = null

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        selectionMenuShown = false
        initSelectionBackCallback()
        setSupportToolbar(binding.titleBar.toolbar)
        binding.titleBar.title = getString(R.string.bookshelf)
        initRecyclerView()
        applyPalette()
        initBookGroupData()
        initBooksData()
        if (selectionMode) {
            updateSelectionUi()
        }
    }

    private fun initSelectionBackCallback() {
        val callback = object : OnBackPressedCallback(selectionMode) {
            override fun handleOnBackPressed() {
                exitSelection()
            }
        }
        selectionBackCallback = callback
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, callback)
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
        initBlankTapListener()
        binding.rvBookshelf.post { rebuildRows() }
    }

    private fun initBlankTapListener() {
        val touchSlop = ViewConfiguration.get(requireContext()).scaledTouchSlop
        var tracking = false
        var downOnBlank = false
        var downX = 0f
        var downY = 0f
        binding.rvBookshelf.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (!selectionMode) return false
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        tracking = true
                        downX = e.x
                        downY = e.y
                        downOnBlank = isBlankShelfTap(e.x, e.y)
                    }

                    MotionEvent.ACTION_MOVE -> {
                        if (tracking &&
                            (abs(e.x - downX) > touchSlop || abs(e.y - downY) > touchSlop)
                        ) {
                            tracking = false
                        }
                    }

                    MotionEvent.ACTION_UP -> {
                        if (tracking && downOnBlank &&
                            abs(e.x - downX) <= touchSlop && abs(e.y - downY) <= touchSlop
                        ) {
                            rv.post { if (selectionMode) exitSelection() }
                        }
                        tracking = false
                    }

                    MotionEvent.ACTION_CANCEL -> tracking = false
                }
                return false
            }
        })
    }

    private fun isBlankShelfTap(x: Float, y: Float): Boolean {
        val item = binding.rvBookshelf.findChildViewUnder(x, y) ?: return true
        if (item is ShelfRowView) {
            return !item.isTouchOnSpine(x - item.left, y - item.top)
        }
        return false
    }

    override fun upGroup(data: List<BookGroup>) {
        bookGroups = data.filter { it.groupId > 0 }
        rebuildRows()
    }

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
        if (selectionMode) {
            val available = list.mapTo(HashSet()) { it.bookUrl }
            selectedBookUrls.retainAll(available)
            if (selectedBookUrls.isEmpty()) {
                selectionMode = false
            }
            updateSelectionUi()
        }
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
        val density = resources.displayMetrics.density
        val availableWidth = (recyclerWidth - 2 * ShelfMetrics.SIDE_PADDING_DP * density)
            .toInt()
            .coerceAtLeast(1)
        val gapPx = (ShelfMetrics.SPINE_GAP_DP * density).toInt()
        val groupGapPx = (ShelfMetrics.GROUP_GAP_DP * density).toInt()
        val bookendPx = (ShelfMetrics.BOOKEND_WIDTH_DP * density).toInt()

        fun buildSpec(
            book: Book,
            bandKey: Long? = null,
            bandName: String? = null
        ): SpineSpec {
            val title = book.name.trim().ifEmpty { getString(R.string.shelf_untitled) }
            val key = ShelfMath.bookKey(book)
            val baseWidthDp = if (!book.customSpineUrl.isNullOrBlank()) {
                ShelfMetrics.CUSTOM_SPINE_WIDTH_DP
            } else {
                ShelfMath.spineWidthDp(title, key, AppConfig.thinSpines)
            }
            val widthDp = ShelfMath.scaledSpineWidthDp(baseWidthDp, book.customSpineScale)
            val widthPx = (widthDp * density).toInt()
            val heightPx = (
                (ShelfMetrics.SPINE_BASE_HEIGHT_DP + ShelfMath.heightJitterDp(key)) * density
                ).toInt()
            return SpineSpec(
                book = book,
                widthPx = widthPx,
                heightPx = heightPx,
                rotationDeg = 0f,
                key = key,
                selected = book.bookUrl in selectedBookUrls,
                bandKey = bandKey,
                bandName = bandName
            )
        }

        // 同一本书如果属于多个可见分组，只在顺序最靠前的分组里出现一次。
        val assignedUrls = HashSet<String>()
        val groupSpecGroups = ArrayList<List<SpineSpec>>()
        bookGroups.forEach { group ->
            val groupBooks = books.filter { book ->
                book.bookUrl !in assignedUrls && (book.group and group.groupId) != 0L
            }
            if (groupBooks.isNotEmpty()) {
                groupBooks.forEach { assignedUrls.add(it.bookUrl) }
                val specs = groupBooks.map {
                    buildSpec(it, bandKey = group.groupId, bandName = group.groupName)
                }
                groupSpecGroups.add(specs)
            }
        }
        val ungroupedSpecs = books
            .filter { it.bookUrl !in assignedUrls }
            .map { buildSpec(it) }
            .toMutableList()
        if (ungroupedSpecs.isNotEmpty()) {
            ungroupedSpecs[0] = ungroupedSpecs[0].copy(leadingBookend = true)
            val last = ungroupedSpecs.last()
            val overhang = ShelfMath.leaningLeftOverhangPx(
                last.widthPx,
                last.heightPx,
                ShelfMetrics.UNGROUPED_LEAN_DEGREES
            )
            ungroupedSpecs[ungroupedSpecs.lastIndex] = last.copy(
                rotationDeg = ShelfMetrics.UNGROUPED_LEAN_DEGREES,
                collisionWidthPx = last.widthPx + overhang,
                viewOffsetXPx = overhang,
                bottomLiftPx = ShelfMath.leaningBottomLiftPx(
                    last.widthPx,
                    ShelfMetrics.UNGROUPED_LEAN_DEGREES
                )
            )
        }

        val groupRows = buildGroupRows(
            groupSpecGroups,
            availableWidth,
            gapPx,
            groupGapPx,
            bookendPx
        )
        val ungroupedRows = buildUngroupedRows(
            ungroupedSpecs,
            availableWidth,
            gapPx,
            bookendPx
        ).map { row ->
            if (row.size == 1) {
                val spec = row[0]
                listOf(
                    spec.copy(
                        rotationDeg = 0f,
                        collisionWidthPx = spec.widthPx,
                        viewOffsetXPx = 0,
                        bottomLiftPx = 0,
                        trailingBookend = true
                    )
                )
            } else {
                row
            }
        }
        rows = groupRows + ungroupedRows
        shelfAdapter.submitList(buildItems())
    }

    private fun buildGroupRows(
        groups: List<List<SpineSpec>>,
        availableWidth: Int,
        gapPx: Int,
        groupGapPx: Int,
        bookendPx: Int
    ): List<List<SpineSpec>> {
        if (groups.isEmpty()) return emptyList()
        val rows = ArrayList<List<SpineSpec>>()
        var row = ArrayList<SpineSpec>()
        var used = 0

        fun finishRow() {
            if (row.isNotEmpty()) {
                rows.add(row)
                row = ArrayList()
                used = 0
            }
        }

        groups.forEach { group ->
            val groupWidth = bookendPx + group.sumOf { it.collisionWidthPx } +
                gapPx * (group.size - 1).coerceAtLeast(0)
            if (row.isNotEmpty() && used + groupGapPx + groupWidth > availableWidth) {
                finishRow()
            }
            group.forEachIndexed { index, spec ->
                var leadingGap = 0
                val leadingBookend = index == 0
                if (leadingBookend) {
                    leadingGap = if (row.isNotEmpty()) groupGapPx else 0
                } else if (row.isNotEmpty()) {
                    leadingGap = gapPx
                }
                var required = leadingGap + (if (leadingBookend) bookendPx else 0) + spec.collisionWidthPx
                if (row.isNotEmpty() && used + required > availableWidth) {
                    finishRow()
                    leadingGap = 0
                    required = (if (leadingBookend) bookendPx else 0) + spec.collisionWidthPx
                }
                row.add(
                    spec.copy(
                        leadingBookend = leadingBookend,
                        leadingGapPx = leadingGap
                    )
                )
                used += required
            }
        }
        finishRow()
        return rows
    }

    private fun buildUngroupedRows(
        specs: List<SpineSpec>,
        availableWidth: Int,
        gapPx: Int,
        bookendPx: Int
    ): List<List<SpineSpec>> {
        if (specs.isEmpty()) return emptyList()
        val rows = ArrayList<List<SpineSpec>>()
        var row = ArrayList<SpineSpec>()
        var used = 0

        fun finishRow() {
            if (row.isNotEmpty()) {
                rows.add(row)
                row = ArrayList()
                used = 0
            }
        }

        specs.forEach { spec ->
            var leadingGap = if (row.isNotEmpty()) gapPx else 0
            val leadingBookend = spec.leadingBookend
            var required = leadingGap + (if (leadingBookend) bookendPx else 0) +
                spec.collisionWidthPx
            if (row.isNotEmpty() && used + required > availableWidth) {
                finishRow()
                leadingGap = 0
                required = (if (leadingBookend) bookendPx else 0) + spec.collisionWidthPx
            }
            row.add(spec.copy(leadingGapPx = leadingGap))
            used += required
        }
        finishRow()
        return rows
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

    private fun openBookArt(book: Book) {
        startActivity<BookArtEditActivity> {
            putExtra("bookUrl", book.bookUrl)
            putExtra("name", book.name)
            putExtra("author", book.author)
        }
    }

    private fun openBookInfo(book: Book) {
        val intent = Intent(requireContext(), BookInfoActivity::class.java).apply {
            putExtra("name", book.name)
            putExtra("author", book.author)
        }
        startActivity(intent)
        requireActivity().overridePendingTransition(
            R.anim.shelf_enter,
            R.anim.shelf_exit
        )
    }

    private fun selectedBooks(): List<Book> {
        if (selectedBookUrls.isEmpty()) return emptyList()
        return books.filter { it.bookUrl in selectedBookUrls }
    }

    private fun enterSelection(book: Book) {
        if (!selectionMode) {
            selectionMode = true
            selectedBookUrls.clear()
        }
        selectedBookUrls.add(book.bookUrl)
        updateSelectionUi()
        rebuildRows()
    }

    private fun toggleSelection(book: Book) {
        if (selectedBookUrls.remove(book.bookUrl)) {
            if (selectedBookUrls.isEmpty()) {
                exitSelection()
                return
            }
        } else {
            selectedBookUrls.add(book.bookUrl)
        }
        updateSelectionUi()
        rebuildRows()
    }

    private fun exitSelection() {
        selectionMode = false
        selectedBookUrls.clear()
        updateSelectionUi()
        rebuildRows()
    }

    private fun updateSelectionUi() {
        if (selectionMode) {
            binding.titleBar.title = getString(R.string.shelf_selected_count, selectedBookUrls.size)
            if (!selectionMenuShown) {
                binding.titleBar.menu.clear()
                menuInflater.inflate(R.menu.bookshelf_select, binding.titleBar.menu)
                binding.titleBar.menu.applyTint(requireContext())
                val close = ContextCompat.getDrawable(requireContext(), R.drawable.ic_baseline_close)
                    ?.mutate()
                close?.setTint(requireContext().primaryTextColor)
                binding.titleBar.toolbar.navigationIcon = close
                binding.titleBar.toolbar.navigationContentDescription = getString(R.string.cancel)
                binding.titleBar.toolbar.setNavigationOnClickListener { exitSelection() }
                selectionMenuShown = true
            }
            selectionBackCallback?.isEnabled = true
        } else {
            binding.titleBar.title = getString(R.string.bookshelf)
            if (selectionMenuShown) {
                binding.titleBar.menu.clear()
                onCompatCreateOptionsMenu(binding.titleBar.menu)
                binding.titleBar.menu.applyTint(requireContext())
                binding.titleBar.toolbar.navigationIcon = null
                binding.titleBar.toolbar.navigationContentDescription = null
                binding.titleBar.toolbar.setNavigationOnClickListener(null)
                selectionMenuShown = false
            }
            selectionBackCallback?.isEnabled = false
        }
    }

    override fun onCompatOptionsItemSelected(item: MenuItem) {
        if (selectionMode) {
            when (item.itemId) {
                R.id.menu_select_group -> {
                    showDialogFragment(
                        GroupSelectDialog(
                            groupId = 0,
                            requestCode = GROUP_REQUEST_CODE,
                            singleSelect = true,
                            onlyVisible = true
                        )
                    )
                }

                R.id.menu_select_custom_art -> {
                    val targets = selectedBooks()
                    when (targets.size) {
                        1 -> {
                            val book = targets.first()
                            exitSelection()
                            openBookArt(book)
                        }

                        0 -> exitSelection()
                        else -> toastOnUi(R.string.shelf_custom_art_single)
                    }
                }

                R.id.menu_select_delete -> alertDeleteSelection()
            }
            return
        }
        super.onCompatOptionsItemSelected(item)
    }

    private fun alertDeleteSelection() {
        val targets = selectedBooks()
        if (targets.isEmpty()) {
            exitSelection()
            return
        }
        alert(titleResource = R.string.draw, messageResource = R.string.sure_del) {
            var checkBox: CheckBox? = null
            if (targets.any { it.isLocal }) {
                checkBox = CheckBox(requireContext()).apply {
                    setText(R.string.delete_book_file)
                    isChecked = LocalConfig.deleteBookOriginal
                }
                val view = LinearLayout(requireContext()).apply {
                    setPadding(16.dpToPx(), 0, 16.dpToPx(), 0)
                    addView(checkBox)
                }
                customView { view }
            }
            okButton {
                val deleteOriginal = checkBox?.isChecked ?: false
                if (checkBox != null) {
                    LocalConfig.deleteBookOriginal = deleteOriginal
                }
                viewModel.deleteBooks(targets, deleteOriginal)
                exitSelection()
            }
            noButton()
        }
    }

    override fun upGroup(requestCode: Int, groupId: Long) {
        if (requestCode != GROUP_REQUEST_CODE) return
        if (groupId <= 0L) return
        val targets = selectedBooks()
        viewModel.updateBookGroup(targets, groupId)
        exitSelection()
    }

    override fun onPause() {
        selectionBackCallback?.isEnabled = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        selectionBackCallback?.isEnabled = selectionMode
        val thinSpines = AppConfig.thinSpines
        if (appliedThinSpines != thinSpines) {
            appliedThinSpines = thinSpines
            rebuildRows()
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
        binding.root.setBackgroundColor(palette.paper)
        binding.tvEmpty.setTextColor(palette.inkSecondary)
        binding.ivEmpty.setColorFilter(palette.inkSecondary)
        binding.refreshLayout.setColorSchemeColors(palette.accent)
        binding.rvBookshelf.setEdgeEffectColor(palette.accent)
    }

    override fun onDestroyView() {
        booksFlowJob?.cancel()
        booksFlowJob = null
        selectionBackCallback = null
        selectionMenuShown = false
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
