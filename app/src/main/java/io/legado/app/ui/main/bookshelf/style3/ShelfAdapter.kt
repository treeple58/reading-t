package io.legado.app.ui.main.bookshelf.style3

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.StateSet
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.databinding.ItemShelfHeroBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.widget.image.CoverImageView

internal sealed interface ShelfItem
internal data class ShelfHeroItem(val book: Book) : ShelfItem
internal data class ShelfRowItem(val specs: List<SpineSpec>) : ShelfItem

internal class ShelfAdapter(
    private val onClick: (Book) -> Unit,
    private val onLongClick: (Book) -> Unit,
    private val loadCover: (CoverImageView, Book) -> Unit
) : ListAdapter<ShelfItem, RecyclerView.ViewHolder>(diffCallback) {

    override fun getItemViewType(position: Int): Int {
        return when (getItem(position)) {
            is ShelfHeroItem -> TYPE_HERO
            is ShelfRowItem -> TYPE_ROW
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HERO -> HeroHolder(
                ItemShelfHeroBinding.inflate(inflater, parent, false)
            )

            else -> RowHolder(
                ShelfRowView(parent.context).apply {
                    layoutParams = RecyclerView.LayoutParams(
                        RecyclerView.LayoutParams.MATCH_PARENT,
                        RecyclerView.LayoutParams.WRAP_CONTENT
                    )
                }
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is HeroHolder -> (getItem(position) as? ShelfHeroItem)?.let { holder.bind(it.book) }
            is RowHolder -> (getItem(position) as? ShelfRowItem)?.let { holder.bind(it) }
        }
    }

    private inner class HeroHolder(private val binding: ItemShelfHeroBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(book: Book) {
            val context = binding.root.context
            val density = context.resources.displayMetrics.density
            val palette = ShelfPalettes.current()
            val title = book.name.trim().ifEmpty { context.getString(R.string.shelf_untitled) }
            binding.tvTitle.text = title
            if (book.author.isBlank()) {
                binding.tvAuthor.isGone = true
            } else {
                binding.tvAuthor.isVisible = true
                binding.tvAuthor.text = book.author
            }
            binding.tvTitle.setTextColor(palette.ink)
            binding.tvAuthor.setTextColor(palette.inkSecondary)
            binding.tvProgress.setTextColor(palette.inkSecondary)
            binding.tvProgress.text = context.getString(R.string.shelf_progress, ShelfMath.readProgress(book))
            binding.progress.setColors(palette.track, palette.accent)
            binding.progress.setPercent(ShelfMath.readProgress(book))

            if (palette.isEInk) {
                binding.root.setBackgroundColor(palette.paper)
            } else {
                binding.root.setBackgroundResource(
                    if (palette.isDark) R.drawable.bg_shelf_ink_dark else R.drawable.bg_shelf_ink_light
                )
            }

            binding.flCover.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 4f * density
                setColor(palette.coverEdge)
            }
            binding.flCover.elevation = if (palette.isEInk) 0f else 8f * density
            binding.flCover.rotationY = if (palette.isEInk) 0f else -8f
            binding.flCover.cameraDistance = 8000f * density
            loadCover(binding.ivCover, book)

            binding.btnContinue.setText(
                if (ShelfMath.hasStarted(book)) R.string.continue_read else R.string.start_reading
            )
            binding.btnContinue.setTextColor(palette.onAccent)
            binding.btnContinue.compoundDrawablePadding = (8f * density).toInt()
            val normal = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8f * density
                setColor(palette.accent)
            }
            val pressed = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8f * density
                setColor(ColorUtils.blendARGB(palette.accent, Color.BLACK, 0.16f))
            }
            binding.btnContinue.background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), pressed)
                addState(StateSet.WILD_CARD, normal)
            }
            val arrow = ContextCompat.getDrawable(context, R.drawable.ic_arrow_right)?.mutate()
            if (arrow != null) {
                val size = (15f * density).toInt()
                arrow.setBounds(0, 0, size, size)
                binding.btnContinue.setCompoundDrawablesRelative(null, null, arrow, null)
                TextViewCompat.setCompoundDrawableTintList(
                    binding.btnContinue,
                    ColorStateList.valueOf(palette.onAccent)
                )
            }

            binding.root.setOnClickListener { onClick(book) }
            binding.root.setOnLongClickListener {
                onLongClick(book)
                true
            }
            binding.btnContinue.setOnClickListener { onClick(book) }
        }
    }

    private inner class RowHolder(private val rowView: ShelfRowView) :
        RecyclerView.ViewHolder(rowView) {

        fun bind(item: ShelfRowItem) {
            rowView.bind(
                specs = item.specs,
                palette = ShelfPalettes.current(),
                showUnread = AppConfig.showUnread,
                onClick = onClick,
                onLongClick = onLongClick
            )
        }
    }

    companion object {
        private const val TYPE_HERO = 0
        private const val TYPE_ROW = 1

        private val diffCallback = object : DiffUtil.ItemCallback<ShelfItem>() {
            override fun areItemsTheSame(oldItem: ShelfItem, newItem: ShelfItem): Boolean {
                return when {
                    oldItem is ShelfHeroItem && newItem is ShelfHeroItem -> true
                    oldItem is ShelfRowItem && newItem is ShelfRowItem -> {
                        oldItem.specs.size == newItem.specs.size &&
                            oldItem.specs.indices.all { i ->
                                oldItem.specs[i].key == newItem.specs[i].key
                            }
                    }

                    else -> false
                }
            }

            override fun areContentsTheSame(oldItem: ShelfItem, newItem: ShelfItem): Boolean {
                return when {
                    oldItem is ShelfHeroItem && newItem is ShelfHeroItem ->
                        sameHeroContent(oldItem.book, newItem.book)

                    oldItem is ShelfRowItem && newItem is ShelfRowItem -> {
                        oldItem.specs.size == newItem.specs.size &&
                            oldItem.specs.indices.all { i ->
                                val a = oldItem.specs[i]
                                val b = newItem.specs[i]
                                a.widthPx == b.widthPx &&
                                    a.heightPx == b.heightPx &&
                                    a.rotationDeg == b.rotationDeg &&
                                    sameSpineContent(a.book, b.book)
                            }
                    }

                    else -> false
                }
            }
        }

        private fun sameHeroContent(a: Book, b: Book): Boolean {
            return a.bookUrl == b.bookUrl &&
                a.name == b.name &&
                a.author == b.author &&
                a.origin == b.origin &&
                a.getDisplayCover() == b.getDisplayCover() &&
                a.durChapterTitle == b.durChapterTitle &&
                a.durChapterIndex == b.durChapterIndex &&
                a.durChapterPos == b.durChapterPos &&
                a.durChapterTime == b.durChapterTime &&
                a.totalChapterNum == b.totalChapterNum
        }

        private fun sameSpineContent(a: Book, b: Book): Boolean {
            return a.name == b.name &&
                a.author == b.author &&
                a.origin == b.origin &&
                a.getDisplayCover() == b.getDisplayCover() &&
                a.getUnreadChapterNum() == b.getUnreadChapterNum()
        }
    }
}
