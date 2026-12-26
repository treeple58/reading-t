package io.legado.app.ui.book.info

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.databinding.ItemBookInfoChapterBinding
import io.legado.app.databinding.ItemBookInfoHeaderBinding
import io.legado.app.databinding.ItemBookInfoStateBinding
import io.legado.app.databinding.ItemBookInfoTocHeaderBinding
import io.legado.app.ui.widget.image.CoverImageView

internal sealed interface BookInfoItem

internal data class BookInfoHeaderItem(
    val book: Book,
    val status: String,
    val progressLabel: String,
    val progressCaption: String,
    val progressChapter: String,
    val chapterProgress: Int,
) : BookInfoItem

internal data class BookInfoTocHeaderItem(
    val tocCount: Int,
    val tocCountLabel: String,
    val ascending: Boolean,
    val directoryAvailable: Boolean,
    val showSectionLine: Boolean,
) : BookInfoItem

internal data class BookInfoChapterItem(
    val chapter: BookChapter,
    val displayTitle: String,
    val displayNumber: String,
    val isCurrent: Boolean,
    val volumeItemCount: Int = 0,
) : BookInfoItem

internal enum class BookInfoState {
    LOADING,
    EMPTY,
    ERROR,
}

internal data class BookInfoStateItem(
    val state: BookInfoState,
    val message: String,
) : BookInfoItem

internal class BookInfoAdapter(
    private val palette: BookInfoPalette,
    private val callback: Callback,
) : ListAdapter<BookInfoItem, RecyclerView.ViewHolder>(diffCallback) {

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is BookInfoHeaderItem -> TYPE_HEADER
        is BookInfoTocHeaderItem -> TYPE_TOC_HEADER
        is BookInfoChapterItem -> TYPE_CHAPTER
        is BookInfoStateItem -> TYPE_STATE
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderHolder(ItemBookInfoHeaderBinding.inflate(inflater, parent, false))
            TYPE_TOC_HEADER -> TocHeaderHolder(
                ItemBookInfoTocHeaderBinding.inflate(inflater, parent, false)
            )
            TYPE_CHAPTER -> ChapterHolder(ItemBookInfoChapterBinding.inflate(inflater, parent, false))
            else -> StateHolder(ItemBookInfoStateBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is HeaderHolder -> (getItem(position) as BookInfoHeaderItem).let(holder::bind)
            is TocHeaderHolder -> (getItem(position) as BookInfoTocHeaderItem).let(holder::bind)
            is ChapterHolder -> (getItem(position) as BookInfoChapterItem).let(holder::bind)
            is StateHolder -> (getItem(position) as BookInfoStateItem).let(holder::bind)
        }
    }

    fun itemAt(position: Int): BookInfoItem? = if (position in 0 until itemCount) getItem(position) else null

    private inner class HeaderHolder(
        private val binding: ItemBookInfoHeaderBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BookInfoHeaderItem) = binding.run {
            val context = root.context
            val density = context.resources.displayMetrics.density
            callback.loadCover(ivCover, item.book)
            tvName.text = item.book.name.trim().ifEmpty {
                context.getString(R.string.book_info_untitled)
            }
            tvName.setTextColor(palette.primary)
            tvAuthor.text = item.book.getRealAuthor().trim().ifEmpty {
                context.getString(R.string.book_info_unknown_author)
            }
            tvAuthor.setTextColor(palette.secondary)
            val authorArrow = ContextCompat.getDrawable(context, R.drawable.ic_arrow_right)?.mutate()
            if (authorArrow != null) {
                val size = (13f * density).toInt()
                authorArrow.setBounds(0, 0, size, size)
                authorArrow.setTint(palette.secondary)
                tvAuthor.setCompoundDrawablesRelative(null, null, authorArrow, null)
                tvAuthor.compoundDrawablePadding = (4f * density).toInt()
            }
            tvOrigin.text = item.status
            tvOrigin.setTextColor(palette.secondary)

            val actionBackground = pressedBackground(
                context, palette.surfaceRaised, palette.pressed, 18f, palette.divider
            )
            tvChangeSource.background = actionBackground
            tvChangeGroup.background = actionBackground.constantState?.newDrawable()?.mutate()
            tvChangeSource.setTextColor(palette.primary)
            tvChangeGroup.setTextColor(palette.primary)
            tvChangeSource.visibility = View.VISIBLE
            tvChangeGroup.visibility = View.VISIBLE

            cardProgress.background = roundedBackground(
                palette.surface, 14f * density, palette.divider
            )
            tvProgressLabel.text = item.progressLabel
            tvProgressLabel.setTextColor(palette.primary)
            pbBookProgress.progress = item.chapterProgress
            pbBookProgress.progressTintList = ColorStateList.valueOf(palette.accent)
            pbBookProgress.progressBackgroundTintList = ColorStateList.valueOf(palette.track)
            tvChapterProgress.text = context.getString(
                R.string.book_info_chapter_progress, item.chapterProgress
            )
            tvChapterProgress.setTextColor(palette.secondary)

            cardCover.setOnClickListener { callback.onCoverClick() }
            cardCover.setOnLongClickListener {
                callback.onCoverLongClick()
                true
            }
            ivCover.setOnClickListener { callback.onCoverClick() }
            ivCover.setOnLongClickListener {
                callback.onCoverLongClick()
                true
            }
            tvName.setOnClickListener { callback.onTitleClick() }
            tvAuthor.setOnClickListener { callback.onAuthorClick() }
            tvChangeSource.setOnClickListener { callback.onChangeSource() }
            tvChangeGroup.setOnClickListener { callback.onChangeGroup() }
        }
    }

    private inner class TocHeaderHolder(
        private val binding: ItemBookInfoTocHeaderBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BookInfoTocHeaderItem) = binding.run {
            val context = root.context
            val density = context.resources.displayMetrics.density
            viewSectionLine.visibility = if (item.showSectionLine) View.VISIBLE else View.GONE
            viewSectionLine.setBackgroundColor(palette.divider)
            root.setPadding(
                root.paddingLeft,
                if (item.showSectionLine) (30f * density).toInt() else 0,
                root.paddingRight,
                root.paddingBottom
            )
            tvTocTitle.text = context.getString(R.string.chapter_list)
            tvTocTitle.setTextColor(palette.primary)
            tvTocCount.text = item.tocCountLabel
            tvTocCount.setTextColor(palette.secondary)
            tvSort.text = context.getString(
                if (item.ascending) R.string.book_info_order_asc else R.string.book_info_order_desc
            )
            tvSort.setTextColor(palette.primary)
            tvSort.background = null
            tvSort.visibility = if (item.directoryAvailable && item.tocCount > 0) {
                View.VISIBLE
            } else {
                View.GONE
            }
            tvSort.setOnClickListener { callback.onSortToggle() }
        }
    }

    private inner class ChapterHolder(
        private val binding: ItemBookInfoChapterBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BookInfoChapterItem) = binding.run {
            val context = root.context
            val isVolume = item.chapter.isVolume
            tvChapterNumber.visibility = if (isVolume) View.GONE else View.VISIBLE
            tvChapterNumber.text = if (isVolume) "" else item.displayNumber
            tvChapterNumber.setTextColor(palette.secondary)
            tvChapterTitle.text = item.displayTitle
            tvChapterTitle.setTextColor(palette.primary)
            tvChapterTitle.textSize = if (isVolume) 19f else 17f
            tvChapterSubtitle.visibility = when {
                isVolume -> {
                    tvChapterSubtitle.text = context.getString(
                        R.string.book_info_volume_items,
                        item.volumeItemCount
                    )
                    View.VISIBLE
                }

                item.isCurrent -> {
                    tvChapterSubtitle.text = context.getString(R.string.book_info_last_read)
                    View.VISIBLE
                }

                else -> View.GONE
            }
            tvChapterSubtitle.setTextColor(palette.secondary)
            ivChapterArrow.visibility = View.VISIBLE
            ivChapterArrow.setColorFilter(palette.secondary)
            root.isClickable = true
            root.isFocusable = true
            root.setOnClickListener {
                if (isVolume) {
                    callback.onVolumeClick(item.chapter)
                } else {
                    callback.onChapterClick(item.chapter)
                }
            }
            ViewCompat.setAccessibilityHeading(root, isVolume)
        }
    }

    private inner class StateHolder(
        private val binding: ItemBookInfoStateBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BookInfoStateItem) = binding.run {
            val context = root.context
            val loading = item.state == BookInfoState.LOADING
            pbState.visibility = if (loading) View.VISIBLE else View.GONE
            pbState.indeterminateTintList = ColorStateList.valueOf(palette.accent)
            tvState.text = item.message
            tvState.setTextColor(palette.secondary)
            tvRetry.visibility = if (item.state == BookInfoState.ERROR) View.VISIBLE else View.GONE
            tvRetry.setTextColor(palette.primary)
            tvRetry.background = pressedBackground(
                context, palette.surfaceRaised, palette.pressed, 20f, palette.divider
            )
            tvRetry.setOnClickListener { callback.onRetry() }
        }
    }

    interface Callback {
        fun loadCover(view: CoverImageView, book: Book)
        fun onCoverClick()
        fun onCoverLongClick()
        fun onTitleClick()
        fun onAuthorClick()
        fun onChangeSource()
        fun onChangeGroup()
        fun onSortToggle()
        fun onVolumeClick(chapter: BookChapter)
        fun onChapterClick(chapter: BookChapter)
        fun onRetry()
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_CHAPTER = 1
        private const val TYPE_STATE = 2
        private const val TYPE_TOC_HEADER = 3

        private val diffCallback = object : DiffUtil.ItemCallback<BookInfoItem>() {
            override fun areItemsTheSame(oldItem: BookInfoItem, newItem: BookInfoItem): Boolean {
                return when {
                    oldItem is BookInfoHeaderItem && newItem is BookInfoHeaderItem -> true
                    oldItem is BookInfoTocHeaderItem && newItem is BookInfoTocHeaderItem -> true
                    oldItem is BookInfoChapterItem && newItem is BookInfoChapterItem -> {
                        oldItem.chapter.bookUrl == newItem.chapter.bookUrl &&
                            oldItem.chapter.index == newItem.chapter.index &&
                            oldItem.chapter.url == newItem.chapter.url
                    }

                    oldItem is BookInfoStateItem && newItem is BookInfoStateItem -> true
                    else -> false
                }
            }

            override fun areContentsTheSame(oldItem: BookInfoItem, newItem: BookInfoItem): Boolean {
                return oldItem == newItem
            }
        }
    }
}

internal class BookInfoDividerDecoration(
    context: Context,
    private val palette: BookInfoPalette,
) : RecyclerView.ItemDecoration() {

    private val density = context.resources.displayMetrics.density
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.divider
        strokeWidth = density.coerceAtLeast(1f)
    }

    override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val adapter = parent.adapter as? BookInfoAdapter ?: return
        for (index in 0 until parent.childCount) {
            val child = parent.getChildAt(index)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION) continue
            val item = adapter.itemAt(position) ?: continue
            if (item !is BookInfoChapterItem) continue
            val y = child.bottom.toFloat()
            val start = child.left + 20f * density
            val end = child.right - 20f * density
            canvas.drawLine(start, y, end, y, dividerPaint)
        }
    }
}
