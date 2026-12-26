package io.legado.app.ui.book.group

import android.app.Application
import io.legado.app.base.BaseViewModel
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup

class GroupViewModel(application: Application) : BaseViewModel(application) {

    fun flowGroupBooks(groupId: Long) = appDb.bookDao.flowByGroup(groupId)

    fun addBooksToGroup(groupId: Long, books: List<Book>) {
        if (groupId <= 0) return
        execute {
            books.forEach { book ->
                appDb.bookDao.getBook(book.bookUrl)?.let { latest ->
                    latest.group = latest.group or groupId
                    appDb.bookDao.update(latest)
                }
            }
        }
    }

    fun removeBookFromGroup(book: Book, groupId: Long) {
        if (groupId <= 0) return
        execute {
            appDb.bookDao.getBook(book.bookUrl)?.let { latest ->
                latest.group = latest.group and groupId.inv()
                appDb.bookDao.update(latest)
            }
        }
    }

    fun upGroup(vararg bookGroup: BookGroup, finally: (() -> Unit)? = null) {
        execute {
            appDb.bookGroupDao.update(*bookGroup)
        }.onFinally {
            finally?.invoke()
        }
    }

    fun addGroup(
        groupName: String,
        bookSort: Int,
        enableRefresh: Boolean,
        cover: String?,
        finally: () -> Unit
    ) {
        execute {
            val groupId = appDb.bookGroupDao.getUnusedId()
            val bookGroup = BookGroup(
                groupId = groupId,
                groupName = groupName,
                cover = cover,
                bookSort = bookSort,
                enableRefresh = enableRefresh,
                order = appDb.bookGroupDao.maxOrder.plus(1)
            )
            appDb.bookGroupDao.getByID(groupId) ?: appDb.bookDao.removeGroup(groupId)
            appDb.bookGroupDao.insert(bookGroup)
        }.onFinally {
            finally()
        }
    }

    fun delGroup(bookGroup: BookGroup, finally: () -> Unit) {
        execute {
            appDb.bookGroupDao.delete(bookGroup)
            appDb.bookDao.removeGroup(bookGroup.groupId)
        }.onFinally {
            finally()
        }
    }


}