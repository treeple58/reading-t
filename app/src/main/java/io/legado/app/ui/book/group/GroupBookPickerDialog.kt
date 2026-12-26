package io.legado.app.ui.book.group

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.databinding.DialogRecyclerViewBinding
import io.legado.app.databinding.ItemGroupBookPickBinding
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.utils.gone
import io.legado.app.utils.setLayout
import io.legado.app.utils.visible
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.launch

class GroupBookPickerDialog() : BaseDialogFragment(R.layout.dialog_recycler_view) {

    constructor(groupId: Long) : this() {
        arguments = Bundle().apply {
            putLong("groupId", groupId)
        }
    }

    private val binding by viewBinding(DialogRecyclerViewBinding::bind)
    private val viewModel by viewModels<GroupViewModel>()
    private val adapter = BookPickAdapter()
    private var groupId: Long = 0

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, 0.82f)
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        groupId = arguments?.getLong("groupId") ?: 0L
        binding.toolBar.setBackgroundColor(primaryColor)
        binding.toolBar.title = getString(R.string.group_add_books)
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter
        binding.tvCancel.visible()
        binding.tvCancel.setOnClickListener {
            dismissAllowingStateLoss()
        }
        binding.tvOk.setTextColor(requireContext().accentColor)
        binding.tvOk.visible()
        binding.tvOk.setOnClickListener {
            val selected = adapter.selectedBooks()
            if (selected.isNotEmpty()) {
                viewModel.addBooksToGroup(groupId, selected)
            }
            dismissAllowingStateLoss()
        }
        lifecycleScope.launch {
            appDb.bookDao.flowByGroup(BookGroup.IdAll).collect { books ->
                val candidates = books.filter { (it.group and groupId) == 0L }
                adapter.setItems(candidates)
                if (candidates.isEmpty()) {
                    binding.tvMsg.visible()
                    binding.tvMsg.text = getString(R.string.group_no_books_to_add)
                    binding.tvOk.isEnabled = false
                } else {
                    binding.tvMsg.gone()
                    binding.tvOk.isEnabled = true
                }
            }
        }
    }

    private class BookPickAdapter :
        RecyclerView.Adapter<BookPickAdapter.Holder>() {

        private var books: List<Book> = emptyList()
        private val selected = mutableSetOf<String>()

        fun setItems(items: List<Book>) {
            books = items.sortedBy { it.name }
            val urls = books.map { it.bookUrl }.toSet()
            selected.retainAll(urls)
            notifyDataSetChanged()
        }

        fun selectedBooks(): List<Book> {
            return books.filter { it.bookUrl in selected }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val itemBinding = ItemGroupBookPickBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return Holder(itemBinding)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val book = books[position]
            holder.binding.cbBook.text = book.name.ifBlank {
                holder.binding.root.context.getString(R.string.shelf_untitled)
            }
            holder.binding.cbBook.isChecked = book.bookUrl in selected
            holder.binding.cbBook.setOnUserCheckedChangeListener { checked ->
                if (checked) {
                    selected.add(book.bookUrl)
                } else {
                    selected.remove(book.bookUrl)
                }
            }
        }

        override fun getItemCount(): Int = books.size

        class Holder(val binding: ItemGroupBookPickBinding) :
            RecyclerView.ViewHolder(binding.root)
    }

}
