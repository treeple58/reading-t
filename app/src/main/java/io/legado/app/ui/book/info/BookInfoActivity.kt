package io.legado.app.ui.book.info

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.children
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.BookType
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.databinding.ActivityBookInfoBinding
import io.legado.app.databinding.ViewBookInfoLandscapeInfoBinding
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.AppWebDav
import io.legado.app.help.book.addType
import io.legado.app.help.book.getRemoteUrl
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.book.isWebFile
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.model.remote.RemoteBookWebDav
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.audio.AudioPlayActivity
import io.legado.app.ui.book.art.BookArtEditActivity
import io.legado.app.ui.book.changecover.ChangeCoverDialog
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.group.GroupSelectDialog
import io.legado.app.ui.book.info.edit.BookInfoEditActivity
import io.legado.app.ui.book.manga.ReadMangaActivity
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ReadBookActivity.Companion.RESULT_DELETED
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.widget.image.CoverImageView
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.dialog.VariableDialog
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.applyNavigationBarPadding
import io.legado.app.utils.dpToPx
import io.legado.app.utils.longToastOnUi
import io.legado.app.utils.openFileUri
import io.legado.app.utils.sendToClip
import io.legado.app.utils.shareWithQr
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import java.util.Locale
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class BookInfoActivity :
    VMBaseActivity<ActivityBookInfoBinding, BookInfoViewModel>(),
    GroupSelectDialog.CallBack,
    ChangeBookSourceDialog.CallBack,
    ChangeCoverDialog.CallBack,
    VariableDialog.Callback,
    BookInfoAdapter.Callback {
    private val localBookTreeSelect = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { treeUri ->
            AppConfig.defaultBookTreeUri = treeUri.toString()
        }
    }
    private val readBookResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.upBook(intent)
        when (it.resultCode) {
            RESULT_OK -> {
                viewModel.inBookshelf = true
                upTvBookshelf()
            }

            RESULT_DELETED -> {
                setResult(RESULT_OK)
                finish()
            }
        }
    }
    private val infoEditResult = registerForActivityResult(
        StartActivityContract(BookInfoEditActivity::class.java)
    ) {
        if (it.resultCode == RESULT_OK) {
            viewModel.upEditBook()
        }
    }
    private val artEditResult = registerForActivityResult(
        StartActivityContract(BookArtEditActivity::class.java)
    ) {
        if (it.resultCode == RESULT_OK) {
            viewModel.reloadCurrentBook()
        }
    }
    private val editSourceResult = registerForActivityResult(
        StartActivityContract(BookSourceEditActivity::class.java)
    ) {
        if (it.resultCode == RESULT_CANCELED) {
            return@registerForActivityResult
        }
        book?.let { book ->
            viewModel.bookSource = appDb.bookSourceDao.getBookSource(book.origin)
            viewModel.refreshBook(book)
        }
    }
    private var chapterChanged = false
    private val waitDialog by lazy { WaitDialog(this) }
    private var editMenuItem: MenuItem? = null
    private var detailEntered = false
    private val palette by lazy { BookInfoPalettes.current() }
    private val isLandscape by lazy {
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }
    private var infoAdapter: BookInfoAdapter? = null
    private var tocAdapter: BookInfoAdapter? = null
    private var landscapeInfoBinding: ViewBookInfoLandscapeInfoBinding? = null
    private var chapters: List<BookChapter> = emptyList()
    private var tocLoading = true
    private var tocError: String? = null
    private var ascending = true
    private val collapsedVolumes = mutableSetOf<Int>()
    private val book get() = viewModel.getBook(false)

    override val binding by viewBinding(ActivityBookInfoBinding::inflate)
    override val viewModel by viewModels<BookInfoViewModel>()

    @SuppressLint("PrivateResource")
    override fun onActivityCreated(savedInstanceState: Bundle?) {
        binding.root.setBackgroundColor(palette.background)
        binding.titleBar.setBackgroundColor(palette.background)
        binding.titleBar.setTitleTextColor(palette.primary)
        binding.titleBar.setColorFilter(palette.primary)
        setupCenteredTitle()
        binding.refreshLayout.setColorSchemeColors(palette.accent)
        binding.refreshLayout.setProgressBackgroundColorSchemeColor(palette.surfaceRaised)
        binding.refreshInfoLayout.setColorSchemeColors(palette.accent)
        binding.refreshInfoLayout.setProgressBackgroundColorSchemeColor(palette.surfaceRaised)
        binding.flAction.setBackgroundColor(palette.background)
        binding.flAction.applyNavigationBarPadding(true)
        binding.flAction.translationY = 12f * resources.displayMetrics.density
        configureActionButtons()
        if (isLandscape) {
            binding.refreshLayout.visibility = View.GONE
            binding.landscapeContent.visibility = View.VISIBLE
            binding.flAction.visibility = View.GONE
            binding.landscapeContent.applyNavigationBarPadding(true)
            binding.viewSplitDivider.setBackgroundColor(palette.divider)
            val info = ViewBookInfoLandscapeInfoBinding.inflate(
                layoutInflater,
                binding.landscapeInfoContainer,
                true
            )
            landscapeInfoBinding = info
            setupLandscapeInfo(info)
            tocAdapter = BookInfoAdapter(palette, this).also {
                binding.rvTocContent.layoutManager = LinearLayoutManager(this)
                binding.rvTocContent.adapter = it
                binding.rvTocContent.addItemDecoration(BookInfoDividerDecoration(this, palette))
            }
        } else {
            binding.refreshLayout.visibility = View.VISIBLE
            binding.landscapeContent.visibility = View.GONE
            binding.flAction.visibility = View.VISIBLE
            infoAdapter = BookInfoAdapter(palette, this).also {
                binding.rvContent.layoutManager = LinearLayoutManager(this)
                binding.rvContent.adapter = it
                binding.rvContent.addItemDecoration(BookInfoDividerDecoration(this, palette))
            }
        }
        binding.refreshLayout.setOnRefreshListener { refreshFromGesture() }
        binding.refreshInfoLayout.setOnRefreshListener { refreshFromGesture() }
        viewModel.bookData.observe(this) { showBook(it) }
        viewModel.chapterListData.observe(this) {
            chapters = it
            tocLoading = false
            tocError = null
            rebuildContent()
        }
        viewModel.chapterListLoading.observe(this) {
            tocLoading = it
            if (it) tocError = null
            rebuildContent()
        }
        viewModel.chapterListError.observe(this) {
            tocError = it
            rebuildContent()
        }
        viewModel.waitDialogData.observe(this) { upWaitDialogStatus(it) }
        viewModel.initData(intent)
        binding.tvRead.setOnClickListener { readCurrentBook() }
        binding.tvLandscapeRead.setOnClickListener { readCurrentBook() }
        binding.tvShelf.setOnClickListener { toggleShelf() }
        binding.tvLandscapeShelf.setOnClickListener { toggleShelf() }
    }

    private fun readCurrentBook() {
        viewModel.getBook()?.let { book ->
            if (book.isWebFile) {
                showWebFileDownloadAlert {
                    readBook(it)
                }
            } else {
                readBook(book)
            }
        }
    }

    private fun toggleShelf() {
        viewModel.getBook()?.let { book ->
            if (viewModel.inBookshelf) {
                deleteBook()
            } else if (book.isWebFile) {
                showWebFileDownloadAlert()
            } else {
                viewModel.addToBookshelf {
                    upTvBookshelf()
                }
            }
        }
    }

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.book_info, menu)
        editMenuItem = menu.findItem(R.id.menu_edit)
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean {
        menu.findItem(R.id.menu_can_update)?.isChecked =
            viewModel.bookData.value?.canUpdate ?: true
        menu.findItem(R.id.menu_split_long_chapter)?.isChecked =
            viewModel.bookData.value?.getSplitLongChapter() ?: true
        menu.findItem(R.id.menu_login)?.isVisible =
            !viewModel.bookSource?.loginUrl.isNullOrBlank()
        menu.findItem(R.id.menu_set_source_variable)?.isVisible =
            viewModel.bookSource != null
        menu.findItem(R.id.menu_set_book_variable)?.isVisible =
            viewModel.bookSource != null
        menu.findItem(R.id.menu_can_update)?.isVisible =
            viewModel.bookSource != null
        menu.findItem(R.id.menu_split_long_chapter)?.isVisible =
            viewModel.bookData.value?.isLocalTxt ?: false
        menu.findItem(R.id.menu_upload)?.isVisible =
            viewModel.bookData.value?.isLocal ?: false
        menu.findItem(R.id.menu_delete_alert)?.isChecked =
            LocalConfig.bookInfoDeleteAlert
        return super.onMenuOpened(featureId, menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_edit -> {
                viewModel.getBook()?.let {
                    infoEditResult.launch {
                        putExtra("bookUrl", it.bookUrl)
                    }
                }
            }

            R.id.menu_share_it -> {
                viewModel.getBook()?.let {
                    val bookJson = GSON.toJson(it)
                    val shareStr = "${it.bookUrl}#$bookJson"
                    shareWithQr(shareStr, it.name)
                }
            }

            R.id.menu_custom_art -> {
                viewModel.getBook()?.let { book ->
                    artEditResult.launch {
                        putExtra("bookUrl", book.bookUrl)
                        putExtra("name", book.name)
                        putExtra("author", book.author)
                    }
                }
            }

            R.id.menu_refresh -> {
                refreshBook()
            }

            R.id.menu_login -> viewModel.bookSource?.let {
                startActivity<SourceLoginActivity> {
                    putExtra("type", "bookSource")
                    putExtra("key", it.bookSourceUrl)
                }
            }

            R.id.menu_top -> viewModel.topBook()
            R.id.menu_set_source_variable -> setSourceVariable()
            R.id.menu_set_book_variable -> setBookVariable()
            R.id.menu_copy_book_url -> viewModel.getBook()?.bookUrl?.let {
                sendToClip(it)
            }

            R.id.menu_copy_toc_url -> viewModel.getBook()?.tocUrl?.let {
                sendToClip(it)
            }

            R.id.menu_can_update -> {
                viewModel.getBook()?.let {
                    it.canUpdate = !it.canUpdate
                    if (viewModel.inBookshelf) {
                        if (!it.canUpdate) {
                            it.removeType(BookType.updateError)
                        }
                        viewModel.saveBook(it)
                    }
                }
            }

            R.id.menu_clear_cache -> viewModel.clearCache()
            R.id.menu_log -> showDialogFragment<AppLogDialog>()
            R.id.menu_split_long_chapter -> {
                tocLoading = true
                tocError = null
                rebuildContent()
                viewModel.getBook()?.let {
                    it.setSplitLongChapter(!item.isChecked)
                    viewModel.loadBookInfo(it, false)
                }
                item.isChecked = !item.isChecked
                if (!item.isChecked) longToastOnUi(R.string.need_more_time_load_content)
            }

            R.id.menu_delete_alert -> LocalConfig.bookInfoDeleteAlert = !item.isChecked
            R.id.menu_upload -> {
                viewModel.getBook()?.let { book ->
                    book.getRemoteUrl()?.let {
                        alert(R.string.draw, R.string.sure_upload) {
                            okButton {
                                upLoadBook(book)
                            }
                            cancelButton()
                        }
                    } ?: upLoadBook(book)
                }
            }
        }
        return super.onCompatOptionsItemSelected(item)
    }

    override fun observeLiveBus() {
        viewModel.actionLive.observe(this) {
            when (it) {
                "selectBooksDir" -> localBookTreeSelect.launch {
                    title = getString(R.string.select_book_folder)
                }
            }
        }
    }

    private fun refreshFromGesture() {
        binding.refreshLayout.isRefreshing = false
        binding.refreshInfoLayout.isRefreshing = false
        refreshBook()
    }

    private fun refreshBook() {
        tocLoading = true
        tocError = null
        rebuildContent()
        viewModel.getBook()?.let {
            viewModel.refreshBook(it)
        }
    }

    private fun upLoadBook(
        book: Book,
        bookWebDav: RemoteBookWebDav? = AppWebDav.defaultBookWebDav,
    ) {
        lifecycleScope.launch {
            waitDialog.setText("上传中.....")
            waitDialog.show()
            try {
                bookWebDav
                    ?.upload(book)
                    ?: throw NoStackTraceException("未配置webDav")
                //更新书籍最后更新时间,使之比远程书籍的时间新
                book.lastCheckTime = System.currentTimeMillis()
                viewModel.saveBook(book)
            } catch (e: Exception) {
                toastOnUi(e.localizedMessage)
            } finally {
                waitDialog.dismiss()
            }
        }
    }

    private fun setupCenteredTitle() {
        val toolbar = binding.titleBar.toolbar
        val titleText = binding.titleBar.title?.toString() ?: return
        val centerTitle = {
            val titleView = toolbar.children.firstOrNull {
                it is TextView && it.text?.toString() == titleText
            } as? TextView
            if (titleView != null) {
                titleView.translationX =
                    (toolbar.width - titleView.width) / 2f - titleView.left
            }
        }
        toolbar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> centerTitle() }
        toolbar.post { centerTitle() }
    }

    private fun configureActionButtons() {
        fun styleShelf(view: TextView) {
            view.setTextColor(palette.primary)
            view.background = pressedBackground(
                this, palette.surface, palette.pressed, 14f, palette.divider
            )
        }

        fun styleRead(view: TextView) {
            view.setTextColor(palette.accent)
            view.background = pressedBackground(
                this,
                androidx.core.graphics.ColorUtils.setAlphaComponent(palette.accent, 38),
                androidx.core.graphics.ColorUtils.setAlphaComponent(palette.accent, 72),
                14f,
                palette.accent,
            )
        }

        styleShelf(binding.tvShelf)
        styleShelf(binding.tvLandscapeShelf)
        styleRead(binding.tvRead)
        styleRead(binding.tvLandscapeRead)
    }

    private fun setupLandscapeInfo(info: ViewBookInfoLandscapeInfoBinding) {
        val density = resources.displayMetrics.density
        info.tvLandscapeName.setTextColor(palette.primary)
        info.tvLandscapeAuthor.setTextColor(palette.secondary)
        info.tvLandscapeTerms.setTextColor(palette.secondary)
        info.tvLandscapeProgressCaption.setTextColor(palette.secondary)
        info.tvLandscapeProgressChapter.setTextColor(palette.primary)
        info.tvLandscapeChapterProgress.setTextColor(palette.secondary)

        val actionBackground = pressedBackground(
            this, palette.surface, palette.pressed, 18f, palette.divider
        )
        info.tvLandscapeChangeSource.background = actionBackground
        info.tvLandscapeChangeGroup.background =
            actionBackground.constantState?.newDrawable()?.mutate()
        info.tvLandscapeChangeSource.setTextColor(palette.primary)
        info.tvLandscapeChangeGroup.setTextColor(palette.primary)
        info.cardLandscapeProgress.background = roundedBackground(
            palette.surface, 14f * density, palette.divider
        )
        info.pbLandscapeBookProgress.progressTintList = ColorStateList.valueOf(palette.accent)
        info.pbLandscapeBookProgress.progressBackgroundTintList =
            ColorStateList.valueOf(palette.track)
        info.cardLandscapeCover.setCardBackgroundColor(palette.surfaceRaised)

        info.cardLandscapeCover.setOnClickListener { onCoverClick() }
        info.cardLandscapeCover.setOnLongClickListener {
            onCoverLongClick()
            true
        }
        info.ivLandscapeCover.setOnClickListener { onCoverClick() }
        info.ivLandscapeCover.setOnLongClickListener {
            onCoverLongClick()
            true
        }
        info.tvLandscapeName.setOnClickListener { onTitleClick() }
        info.tvLandscapeAuthor.setOnClickListener { onAuthorClick() }
        info.tvLandscapeChangeSource.setOnClickListener { onChangeSource() }
        info.tvLandscapeChangeGroup.setOnClickListener { onChangeGroup() }
    }

    private fun bindLandscapeInfo(
        info: ViewBookInfoLandscapeInfoBinding,
        item: BookInfoHeaderItem,
    ) {
        loadCover(info.ivLandscapeCover, item.book)
        info.tvLandscapeName.text = item.book.name.trim().ifEmpty {
            getString(R.string.book_info_untitled)
        }
        info.tvLandscapeAuthor.text = item.book.getRealAuthor().trim().ifEmpty {
            getString(R.string.book_info_unknown_author)
        }
        info.tvLandscapeTerms.text = item.status
        info.tvLandscapeTerms.visibility =
            if (item.status.isNotBlank()) View.VISIBLE else View.GONE
        info.tvLandscapeProgressCaption.text = item.progressCaption
        info.tvLandscapeProgressCaption.visibility =
            if (item.progressCaption.isNotBlank()) View.VISIBLE else View.GONE
        info.tvLandscapeProgressChapter.text = item.progressChapter
        info.pbLandscapeBookProgress.progress = item.chapterProgress
        info.tvLandscapeChapterProgress.text = getString(
            R.string.book_info_chapter_progress, item.chapterProgress
        )
    }

    private fun showBook(book: Book) {
        upTvBookshelf()
        rebuildContent()
        if (!detailEntered) {
            detailEntered = true
            binding.flAction.animate()
                .translationY(0f)
                .setDuration(260L)
                .setInterpolator(android.view.animation.DecelerateInterpolator())
                .start()
        }
    }

    private fun upTvBookshelf() {
        val label = getString(
            if (viewModel.inBookshelf) R.string.remove_from_bookshelf
            else R.string.add_to_bookshelf
        )
        binding.tvShelf.text = label
        binding.tvLandscapeShelf.text = label
        editMenuItem?.isVisible = viewModel.inBookshelf
        rebuildContent()
    }

    private fun rebuildContent() {
        val currentBook = viewModel.getBook(false) ?: return
        val hasStarted = hasStarted(currentBook)
        val chapterPercent = chapterProgress(currentBook)
        val tocVolumeCount = chapters.count { it.isVolume }
        val tocChapterCount = chapters.count { !it.isVolume }
        val tocCount = tocChapterCount
        val tocCountLabel = when {
            currentBook.isWebFile -> getString(R.string.book_info_toc_web_file)
            tocLoading && chapters.isEmpty() -> getString(R.string.book_info_toc_loading)
            tocVolumeCount > 0 -> getString(
                R.string.book_info_toc_count,
                tocVolumeCount,
                tocChapterCount
            )

            else -> getString(R.string.book_info_toc_count_no_volume, tocChapterCount)
        }
        val currentChapterTitle = if (hasStarted) {
            currentBook.durChapterTitle
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: chapters.firstOrNull { it.index == currentBook.durChapterIndex }?.title
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        val hasReadTitle = currentChapterTitle != null
        val progressTitle = if (hasReadTitle) {
            getString(R.string.book_info_progress_read_to, currentChapterTitle)
        } else {
            getString(R.string.book_info_progress_unread)
        }
        val progressCaption = if (hasReadTitle) {
            getString(R.string.book_info_progress_read_to_prefix)
        } else {
            ""
        }
        val progressChapter = currentChapterTitle
            ?: getString(R.string.book_info_progress_unread)
        val statusParts = LinkedHashSet<String>()
        currentBook.kind
            ?.splitNotBlank(",", "\n")
            ?.forEach { if (it.isNotBlank()) statusParts.add(it) }
        if (currentBook.isLocal) {
            statusParts.add(getString(R.string.book_info_status_local))
        } else {
            statusParts.add(getString(R.string.book_info_status_online))
            currentBook.originName.trim().takeIf { it.isNotEmpty() }?.let(statusParts::add)
        }

        val headerItem = BookInfoHeaderItem(
            book = currentBook,
            status = statusParts.joinToString(" · "),
            progressLabel = progressTitle,
            progressCaption = progressCaption,
            progressChapter = progressChapter,
            chapterProgress = chapterPercent,
        )
        val infoItems = listOf<BookInfoItem>(headerItem)
        val tocItems = mutableListOf<BookInfoItem>()
        tocItems += BookInfoTocHeaderItem(
            tocCount = tocCount,
            tocCountLabel = tocCountLabel,
            ascending = ascending,
            directoryAvailable = !currentBook.isWebFile,
            showSectionLine = !isLandscape,
        )

        if (!currentBook.isWebFile) {
            when {
                tocLoading && chapters.isEmpty() -> tocItems += BookInfoStateItem(
                    BookInfoState.LOADING,
                    getString(R.string.book_info_toc_loading)
                )

                tocError != null && chapters.isEmpty() -> tocItems += BookInfoStateItem(
                    BookInfoState.ERROR,
                    getString(R.string.error_get_chapter_list)
                )

                chapters.isEmpty() -> tocItems += BookInfoStateItem(
                    BookInfoState.EMPTY,
                    getString(R.string.book_info_toc_empty)
                )

                else -> appendTocItems(tocItems, currentBook, hasStarted)
            }
        }
        if (isLandscape) {
            landscapeInfoBinding?.let { bindLandscapeInfo(it, headerItem) }
            tocAdapter?.submitList(tocItems.toList())
        } else {
            infoAdapter?.submitList(infoItems + tocItems)
        }
    }

    private fun appendTocItems(
        items: MutableList<BookInfoItem>,
        book: Book,
        hasStarted: Boolean,
    ) {
        val groups = buildTocGroups()
        val orderedGroups = if (ascending) groups else groups.asReversed()
        var ordinal = 0
        orderedGroups.forEach { group ->
            val volume = group.volume
            if (volume != null) {
                items += BookInfoChapterItem(
                    chapter = volume,
                    displayTitle = volume.getDisplayTitle(),
                    displayNumber = "",
                    isCurrent = false,
                    volumeItemCount = group.chapters.size,
                )
            }
            val orderedChapters = if (ascending) {
                group.chapters
            } else {
                group.chapters.asReversed()
            }
            val collapsed = volume != null && volume.index in collapsedVolumes
            if (collapsed) {
                ordinal += orderedChapters.size
            } else {
                orderedChapters.forEach { chapter ->
                    ordinal++
                    items += BookInfoChapterItem(
                        chapter = chapter,
                        displayTitle = chapter.getDisplayTitle(),
                        displayNumber = String.format(Locale.US, "%02d", ordinal),
                        isCurrent = hasStarted && chapter.index == book.durChapterIndex,
                    )
                }
            }
        }
    }

    private fun buildTocGroups(): List<TocGroup> {
        val groups = mutableListOf<TocGroup>()
        var current: TocGroup? = null
        chapters.forEach { chapter ->
            if (chapter.isVolume) {
                current = TocGroup(chapter, mutableListOf()).also { groups.add(it) }
            } else {
                val group = current ?: TocGroup(null, mutableListOf()).also {
                    groups.add(it)
                    current = it
                }
                group.chapters.add(chapter)
            }
        }
        return groups
    }

    private data class TocGroup(
        val volume: BookChapter?,
        val chapters: MutableList<BookChapter>,
    )

    private fun hasStarted(book: Book): Boolean {
        return !book.durChapterTitle.isNullOrBlank() ||
            book.durChapterIndex > 0 ||
            book.durChapterPos > 0 ||
            book.durChapterTime > 0
    }

    private fun chapterProgress(book: Book): Int {
        if (!hasStarted(book)) return 0
        val chapter = chapters.firstOrNull { it.index == book.durChapterIndex } ?: return 0
        val start = chapter.start
        val end = chapter.end
        if (start != null && end != null && end > start) {
            val fraction = (book.durChapterPos.toLong() - start).toFloat() / (end - start)
            return (fraction.coerceIn(0f, 1f) * 100).roundToInt()
        }
        val wordCount = chapter.wordCount
            ?.filter(Char::isDigit)
            ?.toIntOrNull()
            ?: return 0
        if (wordCount <= 0) return 0
        return (book.durChapterPos.toFloat() / wordCount * 100)
            .coerceIn(0f, 100f)
            .roundToInt()
    }

    override fun loadCover(view: CoverImageView, book: Book) {
        view.load(
            book.getDisplayCover(),
            book.name,
            book.author,
            false,
            book.origin
        )
    }

    override fun onCoverClick() {
        viewModel.getBook()?.let { book ->
            book.getDisplayCover()?.takeIf { it.isNotBlank() }?.let { path ->
                showDialogFragment(
                    PhotoDialog(
                        src = path,
                        sourceOrigin = book.origin,
                        saveLabelRes = R.string.save_cover,
                        suggestedName = book.name
                    )
                )
            }
        }
    }

    override fun onCoverLongClick() {
        viewModel.getBook()?.let {
            showDialogFragment(ChangeCoverDialog(it.name, it.author))
        }
    }

    override fun onTitleClick() {
        viewModel.getBook(false)?.let { book ->
            startActivity<SearchActivity> {
                putExtra("key", book.name)
            }
        }
    }

    override fun onAuthorClick() {
        viewModel.getBook(false)?.let { book ->
            val key = book.author.ifBlank { book.getRealAuthor() }
            if (key.isNotBlank()) {
                startActivity<SearchActivity> {
                    putExtra("key", key)
                }
            }
        }
    }

    override fun onChangeSource() {
        viewModel.getBook()?.let { book ->
            showDialogFragment(ChangeBookSourceDialog(book.name, book.author))
        }
    }

    override fun onChangeGroup() {
        viewModel.getBook()?.let { book ->
            showDialogFragment(GroupSelectDialog(book.group))
        }
    }

    override fun onSortToggle() {
        if (chapters.isEmpty()) return
        ascending = !ascending
        rebuildContent()
        if (isLandscape) {
            binding.rvTocContent.scrollToPosition(0)
        } else {
            binding.rvContent.scrollToPosition(0)
        }
    }

    override fun onVolumeClick(chapter: BookChapter) {
        if (!chapter.isVolume) return
        if (!collapsedVolumes.add(chapter.index)) {
            collapsedVolumes.remove(chapter.index)
        }
        rebuildContent()
    }

    override fun onChapterClick(chapter: BookChapter) {
        val currentBook = viewModel.getBook() ?: return
        lifecycleScope.launch {
            chapterChanged = true
            currentBook.durChapterIndex = chapter.index
            currentBook.durChapterPos = 0
            currentBook.durChapterTitle = chapter.title
            currentBook.durChapterTime = System.currentTimeMillis()
            withContext(IO) {
                appDb.bookDao.update(currentBook)
            }
            viewModel.bookData.value = currentBook
            readBook(currentBook)
        }
    }

    override fun onRetry() {
        refreshBook()
    }

    private fun setSourceVariable() {
        lifecycleScope.launch {
            val source = viewModel.bookSource
            if (source == null) {
                toastOnUi("书源不存在")
                return@launch
            }
            val comment =
                source.getDisplayVariableComment("源变量可在js中通过source.getVariable()获取")
            val variable = withContext(IO) { source.getVariable() }
            showDialogFragment(
                VariableDialog(
                    getString(R.string.set_source_variable),
                    source.getKey(),
                    variable,
                    comment
                )
            )
        }
    }

    private fun setBookVariable() {
        lifecycleScope.launch {
            val source = viewModel.bookSource
            if (source == null) {
                toastOnUi("书源不存在")
                return@launch
            }
            val book = viewModel.getBook() ?: return@launch
            val variable = withContext(IO) { book.getCustomVariable() }
            val comment = source.getDisplayVariableComment(
                """书籍变量可在js中通过book.getVariable("custom")获取"""
            )
            showDialogFragment(
                VariableDialog(
                    getString(R.string.set_book_variable),
                    book.bookUrl,
                    variable,
                    comment
                )
            )
        }
    }

    override fun setVariable(key: String, variable: String?) {
        when (key) {
            viewModel.bookSource?.getKey() -> viewModel.bookSource?.setVariable(variable)
            viewModel.bookData.value?.bookUrl -> viewModel.bookData.value?.let {
                it.putCustomVariable(variable)
                if (viewModel.inBookshelf) {
                    viewModel.saveBook(it)
                }
            }
        }
    }

    @SuppressLint("InflateParams")
    private fun deleteBook() {
        viewModel.getBook()?.let {
            if (LocalConfig.bookInfoDeleteAlert) {
                alert(
                    titleResource = R.string.draw,
                    messageResource = R.string.sure_del
                ) {
                    var checkBox: CheckBox? = null
                    if (it.isLocal) {
                        checkBox = CheckBox(this@BookInfoActivity).apply {
                            setText(R.string.delete_book_file)
                            isChecked = LocalConfig.deleteBookOriginal
                        }
                        val view = LinearLayout(this@BookInfoActivity).apply {
                            setPadding(16.dpToPx(), 0, 16.dpToPx(), 0)
                            addView(checkBox)
                        }
                        customView { view }
                    }
                    yesButton {
                        if (checkBox != null) {
                            LocalConfig.deleteBookOriginal = checkBox.isChecked
                        }
                        viewModel.delBook(LocalConfig.deleteBookOriginal) {
                            setResult(RESULT_OK)
                            finish()
                        }
                    }
                    noButton()
                }
            } else {
                viewModel.delBook(LocalConfig.deleteBookOriginal) {
                    setResult(RESULT_OK)
                    finish()
                }
            }
        }
    }

    private fun showWebFileDownloadAlert(
        onClick: ((Book) -> Unit)? = null,
    ) {
        val webFiles = viewModel.webFiles
        if (webFiles.isEmpty()) {
            toastOnUi("Unexpected webFileData")
            return
        }
        selector(
            R.string.download_and_import_file,
            webFiles
        ) { _, webFile, _ ->
            if (webFile.isSupported) {
                /* import */
                viewModel.importOrDownloadWebFile<Book>(webFile) {
                    onClick?.invoke(it)
                }
            } else if (webFile.isSupportDecompress) {
                /* 解压筛选后再选择导入项 */
                viewModel.importOrDownloadWebFile<Uri>(webFile) { uri ->
                    viewModel.getArchiveFilesName(uri) { fileNames ->
                        if (fileNames.size == 1) {
                            viewModel.importArchiveBook(uri, fileNames[0]) {
                                onClick?.invoke(it)
                            }
                        } else {
                            showDecompressFileImportAlert(uri, fileNames, onClick)
                        }
                    }
                }
            } else {
                alert(
                    title = getString(R.string.draw),
                    message = getString(R.string.file_not_supported, webFile.name)
                ) {
                    neutralButton(R.string.open_fun) {
                        /* download only */
                        viewModel.importOrDownloadWebFile<Uri>(webFile) {
                            openFileUri(it, "*/*")
                        }
                    }
                    noButton()
                }
            }
        }
    }

    private fun showDecompressFileImportAlert(
        archiveFileUri: Uri,
        fileNames: List<String>,
        success: ((Book) -> Unit)? = null,
    ) {
        if (fileNames.isEmpty()) {
            toastOnUi(R.string.unsupport_archivefile_entry)
            return
        }
        selector(
            R.string.import_select_book,
            fileNames
        ) { _, name, _ ->
            viewModel.importArchiveBook(archiveFileUri, name) {
                success?.invoke(it)
            }
        }
    }

    private fun readBook(book: Book) {
        if (!viewModel.inBookshelf) {
            book.addType(BookType.notShelf)
            viewModel.saveBook(book) {
                viewModel.saveChapterList {
                    startReadActivity(book)
                }
            }
        } else {
            viewModel.saveBook(book) {
                startReadActivity(book)
            }
        }
    }

    private fun startReadActivity(book: Book) {
        when {
            book.isAudio -> readBookResult.launch(
                Intent(this, AudioPlayActivity::class.java)
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf)
            )

            else -> readBookResult.launch(
                Intent(
                    this,
                    if (!book.isLocal && book.isImage && AppConfig.showMangaUi) ReadMangaActivity::class.java
                    else ReadBookActivity::class.java
                )
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf)
                    .putExtra("chapterChanged", chapterChanged)
            )
        }
    }

    override val oldBook: Book?
        get() = viewModel.bookData.value

    override fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>) {
        viewModel.changeTo(source, book, toc)
    }

    override fun coverChangeTo(coverUrl: String) {
        viewModel.bookData.value?.let { book ->
            book.customCoverUrl = coverUrl
            if (viewModel.inBookshelf) {
                viewModel.saveBook(book)
            }
            rebuildContent()
            infoAdapter?.notifyItemChanged(0)
        }
    }

    override fun upGroup(requestCode: Int, groupId: Long) {
        viewModel.getBook()?.let { book ->
            book.group = groupId
            if (viewModel.inBookshelf) {
                viewModel.saveBook(book)
            } else if (groupId > 0) {
                viewModel.addToBookshelf {
                    upTvBookshelf()
                }
            }
        }
    }

    private fun upWaitDialogStatus(isShow: Boolean) {
        val showText = "Loading....."
        if (isShow) {
            waitDialog.run {
                setText(showText)
                show()
            }
        } else {
            waitDialog.dismiss()
        }
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.shelf_pop_enter, R.anim.shelf_pop_exit)
    }

}
