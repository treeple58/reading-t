package io.legado.app.ui.main.bookshelf.style3

/**
 * 书架到详情页的过渡状态。
 * 详情页返回过渡结束时通过回调通知书架：可以恢复书脊并刷新书架数据。
 */
internal object BookOpenTransition {

    var onReturnFinished: (() -> Unit)? = null

    fun notifyReturnFinished() {
        val callback = onReturnFinished
        onReturnFinished = null
        callback?.invoke()
    }

}
