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
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.databinding.DialogBookGroupEditBinding
import io.legado.app.databinding.ItemGroupEditBookBinding
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.primaryColor
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.externalFiles
import io.legado.app.utils.gone
import io.legado.app.utils.inputStream
import io.legado.app.utils.readUri
import io.legado.app.utils.setLayout
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.legado.app.utils.visible
import kotlinx.coroutines.launch
import splitties.init.appCtx
import splitties.views.onClick
import java.io.FileOutputStream

class GroupEditDialog() : BaseDialogFragment(R.layout.dialog_book_group_edit) {

    constructor(bookGroup: BookGroup? = null) : this() {
        arguments = Bundle().apply {
            putParcelable("group", bookGroup?.copy())
        }
    }

    private val binding by viewBinding(DialogBookGroupEditBinding::bind)
    private val viewModel by viewModels<GroupViewModel>()
    private var bookGroup: BookGroup? = null
    private val groupBooksAdapter = GroupBooksAdapter()
    private val selectImage = registerForActivityResult(HandleFileContract()) {
        it.uri ?: return@registerForActivityResult
        readUri(it.uri) { fileDoc, inputStream ->
            try {
                var file = requireContext().externalFiles
                val suffix = fileDoc.name.substringAfterLast(".")
                val fileName = it.uri.inputStream(requireContext()).getOrThrow().use { tmp ->
                    MD5Utils.md5Encode(tmp) + ".$suffix"
                }
                file = FileUtils.createFileIfNotExist(file, "covers", fileName)
                FileOutputStream(file).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
                binding.ivCover.load(file.absolutePath)
            } catch (e: Exception) {
                appCtx.toastOnUi(e.localizedMessage)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.toolBar.setBackgroundColor(primaryColor)
        @Suppress("DEPRECATION")
        bookGroup = arguments?.getParcelable("group")
        bookGroup?.let {
            binding.btnDelete.visible(it.groupId > 0 || it.groupId == Long.MIN_VALUE)
            binding.tieGroupName.setText(it.groupName)
            binding.ivCover.load(it.cover)
            if (it.bookSort + 1 !in 0..<binding.spSort.count) {
                it.bookSort = -1
            }
            binding.spSort.setSelection(it.bookSort + 1)
            binding.cbEnableRefresh.isChecked = it.enableRefresh
        } ?: let {
            binding.toolBar.title = getString(R.string.add_group)
            binding.btnDelete.gone()
            binding.ivCover.load()
        }
        setupGroupBooks()
        binding.run {
            ivCover.onClick {
                selectImage.launch {
                    mode = HandleFileContract.IMAGE
                }
            }
            btnCancel.onClick {
                dismiss()
            }
            btnOk.onClick {
                val groupName = tieGroupName.text?.toString()
                if (groupName.isNullOrEmpty()) {
                    toastOnUi("分组名称不能为空")
                } else {
                    val bookSort = binding.spSort.selectedItemPosition - 1
                    val coverPath = binding.ivCover.bitmapPath
                    val enableRefresh = binding.cbEnableRefresh.isChecked
                    bookGroup?.let {
                        it.groupName = groupName
                        it.cover = coverPath
                        it.bookSort = bookSort
                        it.enableRefresh = enableRefresh
                        viewModel.upGroup(it) {
                            dismiss()
                        }
                    } ?: let {
                        viewModel.addGroup(
                            groupName,
                            bookSort,
                            enableRefresh,
                            coverPath
                        ) {
                            dismiss()
                        }
                    }
                }

            }
            btnDelete.onClick {
                deleteGroup {
                    bookGroup?.let {
                        viewModel.delGroup(it) {
                            dismiss()
                        }
                    }
                }
            }
        }
    }

    private fun setupGroupBooks() {
        val group = bookGroup
        if (group == null) {
            binding.llGroupBooks.gone()
            return
        }
        val editable = group.groupId > 0
        groupBooksAdapter.editable = editable
        groupBooksAdapter.onRemove = { book ->
            viewModel.removeBookFromGroup(book, group.groupId)
        }
        if (editable) {
            binding.tvAddBooks.visible()
            binding.tvAddBooks.onClick {
                showDialogFragment(GroupBookPickerDialog(group.groupId))
            }
        } else {
            binding.tvAddBooks.gone()
        }
        binding.rvGroupBooks.layoutManager = LinearLayoutManager(requireContext())
        binding.rvGroupBooks.adapter = groupBooksAdapter
        lifecycleScope.launch {
            viewModel.flowGroupBooks(group.groupId).collect { books ->
                if (!editable && books.isEmpty()) {
                    binding.llGroupBooks.gone()
                    return@collect
                }
                binding.llGroupBooks.visible()
                binding.tvGroupBooksTitle.text =
                    getString(R.string.group_books_in_group, books.size)
                groupBooksAdapter.submit(books)
                if (books.isEmpty()) {
                    binding.rvGroupBooks.gone()
                    return@collect
                }
                binding.rvGroupBooks.visible()
                val density = resources.displayMetrics.density
                val rowHeight = (48f * density).toInt()
                val maxHeight = (220f * density).toInt()
                val height = minOf(books.size * rowHeight, maxHeight)
                binding.rvGroupBooks.layoutParams.apply {
                    if (this.height != height) {
                        this.height = height
                        binding.rvGroupBooks.layoutParams = this
                    }
                }
            }
        }
    }

    private class GroupBooksAdapter :
        RecyclerView.Adapter<GroupBooksAdapter.Holder>() {

        private var books: List<Book> = emptyList()
        var editable: Boolean = false
        var onRemove: (Book) -> Unit = {}

        fun submit(items: List<Book>) {
            books = items.sortedBy { it.name }
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val itemBinding = ItemGroupEditBookBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return Holder(itemBinding)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val book = books[position]
            holder.binding.tvBookName.text = book.name.ifBlank {
                holder.binding.root.context.getString(R.string.shelf_untitled)
            }
            holder.binding.tvRemoveBook.visibility =
                if (editable) View.VISIBLE else View.GONE
            holder.binding.tvRemoveBook.setOnClickListener {
                if (editable) onRemove(book)
            }
        }

        override fun getItemCount(): Int = books.size

        class Holder(val binding: ItemGroupEditBookBinding) :
            RecyclerView.ViewHolder(binding.root)
    }

    private fun deleteGroup(ok: () -> Unit) {
        alert(R.string.delete, R.string.sure_del) {
            yesButton {
                ok.invoke()
            }
            noButton()
        }
    }

}