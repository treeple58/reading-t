package io.legado.app.ui.main.bookshelf.coverflow

import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.data.entities.Book
import io.legado.app.databinding.ItemCoverFlowBinding

internal class CoverFlowAdapter(
    private val coverWidth: Int,
    private val coverHeight: Int,
    private val reflectionHeight: Int,
    private val reflectionGap: Int,
    private val slotWidth: Int,
    private val itemHeight: Int,
    private val onClick: (Int) -> Unit
) : ListAdapter<Book, CoverFlowAdapter.Holder>(diffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemCoverFlowBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        binding.root.layoutParams = RecyclerView.LayoutParams(slotWidth, itemHeight)
        binding.coverGroup.layoutParams = FrameLayout.LayoutParams(
            coverWidth,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        binding.ivCover.layoutParams = LinearLayout.LayoutParams(coverWidth, coverHeight)
        binding.reflectionFrame.layoutParams = LinearLayout.LayoutParams(
            coverWidth,
            reflectionHeight
        ).apply {
            topMargin = reflectionGap
        }
        binding.ivReflection.layoutParams = FrameLayout.LayoutParams(
            coverWidth,
            coverHeight,
            Gravity.TOP
        )
        binding.ivReflection.scaleY = -1f
        binding.root.clipChildren = false
        binding.root.clipToPadding = false
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val book = getItem(position)
        holder.binding.root.setOnClickListener {
            val currentPosition = holder.bindingAdapterPosition
            if (currentPosition != RecyclerView.NO_POSITION) {
                onClick(currentPosition)
            }
        }
        val coverPath = book.getDisplayCover()
        holder.binding.ivCover.contentDescription = book.name
        holder.binding.ivCover.load(
            coverPath,
            book.name,
            book.author,
            false,
            book.origin
        )
        holder.binding.ivReflection.load(
            coverPath,
            book.name,
            book.author,
            false,
            book.origin
        )
    }

    class Holder(val binding: ItemCoverFlowBinding) : RecyclerView.ViewHolder(binding.root)

    companion object {
        private val diffCallback = object : DiffUtil.ItemCallback<Book>() {
            override fun areItemsTheSame(oldItem: Book, newItem: Book): Boolean {
                return oldItem.bookUrl == newItem.bookUrl
            }

            override fun areContentsTheSame(oldItem: Book, newItem: Book): Boolean {
                return oldItem.name == newItem.name &&
                    oldItem.author == newItem.author &&
                    oldItem.origin == newItem.origin &&
                    oldItem.getDisplayCover() == newItem.getDisplayCover() &&
                    oldItem.durChapterTitle == newItem.durChapterTitle &&
                    oldItem.durChapterIndex == newItem.durChapterIndex &&
                    oldItem.durChapterPos == newItem.durChapterPos &&
                    oldItem.totalChapterNum == newItem.totalChapterNum
            }
        }
    }

}
