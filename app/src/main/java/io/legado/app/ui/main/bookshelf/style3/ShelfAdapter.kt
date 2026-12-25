package io.legado.app.ui.main.bookshelf.style3

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.StateSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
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
    private val onSpineClick: (Book) -> Unit,
    private val onContinueClick: (Book) -> Unit,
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

        init {
            binding.flCover.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val radius = 5f * view.resources.displayMetrics.density
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
        }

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

            binding.root.setBackgroundColor(palette.paper)

            // 立体书：封面在前，右侧/底部露出书页厚度，左侧压出书脊。
            val pageTop = when {
                palette.isEInk -> 0xFFF7F7F7.toInt()
                palette.isDark -> 0xFFD8CBB8.toInt()
                else -> 0xFFF8F0E2.toInt()
            }
            val pageBottom = when {
                palette.isEInk -> 0xFFD7D7D7.toInt()
                palette.isDark -> 0xFFA69781.toInt()
                else -> 0xFFD8C8AE.toInt()
            }
            val pageLine = when {
                palette.isEInk -> Color.argb(48, 20, 20, 20)
                palette.isDark -> Color.argb(46, 35, 28, 20)
                else -> Color.argb(38, 70, 55, 35)
            }
            val pageEdge = when {
                palette.isEInk -> Color.argb(70, 20, 20, 20)
                palette.isDark -> Color.argb(64, 30, 24, 18)
                else -> Color.argb(52, 70, 55, 35)
            }
            binding.bookPages.background = BookPagesDrawable(
                topColor = pageTop,
                bottomColor = pageBottom,
                lineColor = pageLine,
                edgeColor = pageEdge,
                radiusPx = 5f * density,
                density = density
            )
            val spineColor = ColorUtils.blendARGB(
                palette.coverEdge,
                palette.ink,
                if (palette.isDark) 0.30f else 0.22f
            )
            binding.bookSpine.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    ColorUtils.setAlphaComponent(spineColor, if (palette.isEInk) 140 else 225),
                    Color.TRANSPARENT
                )
            ).apply {
                cornerRadius = 3f * density
            }

            binding.flCover.cameraDistance = 3200f * density
            if (palette.isEInk) {
                binding.flCover.rotationY = 0f
                binding.flCover.rotationX = 0f
                binding.flCover.elevation = 0f
            } else {
                binding.flCover.rotationY = -20f
                binding.flCover.rotationX = 3f
                binding.flCover.elevation = 10f * density
            }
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

            binding.root.setOnClickListener { onContinueClick(book) }
            binding.root.setOnLongClickListener {
                onLongClick(book)
                true
            }
            binding.btnContinue.setOnClickListener { onContinueClick(book) }
        }
    }

    private inner class RowHolder(private val rowView: ShelfRowView) :
        RecyclerView.ViewHolder(rowView) {

        fun bind(item: ShelfRowItem) {
            rowView.bind(
                specs = item.specs,
                palette = ShelfPalettes.current(),
                showUnread = AppConfig.showUnread,
                onClick = onSpineClick,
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
