package io.legado.app.help.book

import io.legado.app.data.entities.Book
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.externalFiles
import splitties.init.appCtx
import java.io.File

/**
 * 自定义封面/书脊的本地文件管理。
 *
 * 文件放在应用专属目录，数据库只保存绝对路径；重置或删除书籍时清理。
 */
object BookArtFiles {

    private const val DIR = "custom_book_art"
    private const val COVER_TAG = "_cover_"
    private const val SPINE_TAG = "_spine_"

    private fun fileId(book: Book): String {
        return MD5Utils.md5Encode(
            book.bookUrl.ifBlank { "${book.name}\u0001${book.author}" }
        )
    }

    fun save(book: Book, source: File, spine: Boolean): String {
        // 文件名带内容摘要，重复上传同一张图复用文件，换图时获得新的缓存 key。
        val contentHash = source.inputStream().use { MD5Utils.md5Encode(it) }
        val fileName = buildString {
            append(fileId(book))
            append(if (spine) SPINE_TAG else COVER_TAG)
            append(contentHash)
            append(".jpg")
        }
        val target = FileUtils.createFileIfNotExist(appCtx.externalFiles, DIR, fileName)
        source.inputStream().use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        return target.absolutePath
    }

    /**
     * 只清理应用专属目录里的文件，远程 URL 或用户自己路径不动。
     */
    fun cleanupPath(path: String?) {
        if (path.isNullOrBlank()) return
        val artRoot = File(appCtx.externalFiles, DIR).absolutePath + File.separator
        if (!path.startsWith(artRoot)) return
        val file = File(path)
        if (file.exists()) {
            FileUtils.delete(file)
        }
    }

    fun deleteForBook(book: Book) {
        cleanupPath(book.customCoverUrl)
        cleanupPath(book.customSpineUrl)
        val prefix = fileId(book)
        File(appCtx.externalFiles, DIR).listFiles()
            ?.filter { it.name.startsWith(prefix) }
            ?.forEach { FileUtils.delete(it) }
    }
}
