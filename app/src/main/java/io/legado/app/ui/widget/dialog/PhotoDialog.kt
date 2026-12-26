package io.legado.app.ui.widget.dialog

import android.annotation.SuppressLint
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import com.bumptech.glide.request.RequestOptions
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.databinding.DialogPhotoViewBinding
import io.legado.app.help.book.BookHelp
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.model.BookCover
import io.legado.app.model.ImageProvider
import io.legado.app.model.ReadBook
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 显示图片
 */
class PhotoDialog() : BaseDialogFragment(R.layout.dialog_photo_view) {

    constructor(
        src: String,
        sourceOrigin: String? = null,
        saveLabelRes: Int = R.string.save_image,
        suggestedName: String? = null
    ) : this() {
        arguments = Bundle().apply {
            putString("src", src)
            putString("sourceOrigin", sourceOrigin)
            putInt("saveLabelRes", saveLabelRes)
            putString("suggestedName", suggestedName)
        }
    }

    private val binding by viewBinding(DialogPhotoViewBinding::bind)
    private var saving = false

    override fun onStart() {
        super.onStart()
        setLayout(1f, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    @SuppressLint("CheckResult")
    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        val arguments = arguments ?: return
        val src = arguments.getString("src") ?: return
        binding.tvSave.setText(arguments.getInt("saveLabelRes", R.string.save_image))
        binding.tvSave.setOnClickListener { saveCurrentImage() }
        binding.root.setOnApplyWindowInsetsListenerCompat { _, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            val margin = top + (12f * resources.displayMetrics.density).toInt()
            val params = binding.tvSave.layoutParams as ViewGroup.MarginLayoutParams
            if (params.topMargin != margin) {
                params.topMargin = margin
                binding.tvSave.layoutParams = params
            }
            insets
        }
        ImageProvider.get(src)?.let {
            binding.photoView.setImageBitmap(it)
            return
        }
        val file = ReadBook.book?.let { book ->
            BookHelp.getImage(book, src)
        }
        if (file?.exists() == true) {
            ImageLoader.load(requireContext(), file)
                .error(R.drawable.image_loading_error)
                .dontTransform()
                .downsample(DownsampleStrategy.NONE)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .into(binding.photoView)
        } else {
            ImageLoader.load(requireContext(), src).apply {
                arguments.getString("sourceOrigin")?.let { sourceOrigin ->
                    apply(RequestOptions().set(OkHttpModelLoader.sourceOriginOption, sourceOrigin))
                }
            }.error(BookCover.defaultDrawable)
                .dontTransform()
                .downsample(DownsampleStrategy.NONE)
                .into(binding.photoView)
        }
    }

    private fun saveCurrentImage() {
        if (saving) return
        val bitmap = (binding.photoView.drawable as? BitmapDrawable)?.bitmap ?: return
        val arguments = arguments ?: return
        val src = arguments.getString("src").orEmpty()
        val suggestedName = arguments.getString("suggestedName")
            ?: src.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
        val extension = src.substringAfterLast('.', "").substringBefore('?').lowercase()
        val asPng = bitmap.hasAlpha() || extension in setOf("png", "webp", "gif")
        val baseName = sanitizeFileName(suggestedName).ifEmpty { "image" }
        val time = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.getDefault()).format(Date())
        val fileName = "${baseName}_${time}"
        saving = true
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { saveBitmap(bitmap, fileName, asPng) }
            }
            saving = false
            if (result.isSuccess) {
                toastOnUi(R.string.save_image_success)
            } else {
                toastOnUi(
                    getString(
                        R.string.save_image_failed,
                        result.exceptionOrNull()?.localizedMessage.orEmpty()
                    )
                )
            }
        }
    }

    private fun saveBitmap(bitmap: Bitmap, fileName: String, asPng: Boolean) {
        val mime = if (asPng) "image/png" else "image/jpeg"
        val extension = if (asPng) "png" else "jpg"
        val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = requireContext().contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.$extension")
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/阅读"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("could not create image")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    if (!bitmap.compress(format, 95, output)) error("could not write image")
                } ?: error("could not open image output")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val directory = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "阅读"
            )
            if (!directory.exists() && !directory.mkdirs()) {
                error("could not create pictures directory")
            }
            val file = File(directory, "$fileName.$extension")
            FileOutputStream(file).use { output ->
                if (!bitmap.compress(format, 95, output)) error("could not write image")
            }
            MediaScannerConnection.scanFile(
                requireContext(),
                arrayOf(file.absolutePath),
                arrayOf(mime),
                null
            )
        }
    }

    private fun sanitizeFileName(raw: String?): String {
        return raw
            ?.replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), "_")
            ?.trim()
            ?.take(60)
            ?: ""
    }

}
