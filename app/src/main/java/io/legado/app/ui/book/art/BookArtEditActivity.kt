package io.legado.app.ui.book.art

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.SeekBar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.yalantis.ucrop.UCrop
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.databinding.ActivityBookArtEditBinding
import io.legado.app.help.book.BookArtFiles
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.main.bookshelf.style3.ShelfMath
import io.legado.app.ui.main.bookshelf.style3.ShelfMetrics
import io.legado.app.ui.main.bookshelf.style3.ShelfPalettes
import io.legado.app.ui.main.bookshelf.style3.SpineSpec
import io.legado.app.ui.main.bookshelf.style3.SpineView
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

class BookArtEditActivity : BaseActivity<ActivityBookArtEditBinding>() {

    override val binding by viewBinding(ActivityBookArtEditBinding::inflate)

    private var book: Book? = null
    private var cropForSpine = false
    private var coverTemp: File? = null
    private var spineTemp: File? = null
    private var coverCleared = false
    private var spineCleared = false
    private var cropDestination: File? = null
    private var spinePreview: SpineView? = null
    private var spineScale = 1f
    private var saving = false

    private val selectImage = registerForActivityResult(HandleFileContract()) { result ->
        val uri = result.uri ?: return@registerForActivityResult
        startCrop(uri)
    }

    private val cropResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        var applied = false
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val output = UCrop.getOutput(data)
            if (output != null) {
                val file = File(output.path ?: return@registerForActivityResult)
                applyCropResult(file)
                applied = true
            } else {
                toastOnUi(R.string.book_art_crop_failed)
            }
        } else if (data != null) {
            UCrop.getError(data)?.let {
                toastOnUi(it.localizedMessage ?: getString(R.string.book_art_crop_failed))
            }
        }
        if (!applied) {
            cropDestination?.delete()
        }
        cropDestination = null
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        binding.root.setOnApplyWindowInsetsListenerCompat { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(
                view.paddingLeft,
                view.paddingTop,
                view.paddingRight,
                insets.bottom
            )
            windowInsets
        }
        binding.btnPickCover.setOnClickListener {
            if (book == null) return@setOnClickListener
            cropForSpine = false
            selectImage.launch { mode = HandleFileContract.IMAGE }
        }
        binding.btnPickSpine.setOnClickListener {
            if (book == null) return@setOnClickListener
            cropForSpine = true
            selectImage.launch { mode = HandleFileContract.IMAGE }
        }
        binding.btnResetCover.setOnClickListener {
            coverTemp?.delete()
            coverTemp = null
            coverCleared = true
            upPreview()
        }
        binding.btnSimpleCover.setOnClickListener {
            applySimpleCover()
        }
        binding.btnResetSpine.setOnClickListener {
            spineTemp?.delete()
            spineTemp = null
            spineCleared = true
            upPreview()
        }
        binding.seekSpineScale.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                spineScale = spineScaleFromProgress(progress)
                updateSpineScaleText()
                upPreview()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        setupSpineTipLink()
        loadBook()
    }

    private fun setupSpineTipLink() {
        val tip = getString(R.string.book_art_spine_tip)
        val link = getString(R.string.book_art_spine_tip_copy)
        val prompt = getString(R.string.book_art_spine_copy_prompt)
        val text = SpannableStringBuilder(tip).append(" ").append(link)
        val linkStart = tip.length + 1
        text.setSpan(object : ClickableSpan() {
            override fun onClick(widget: View) {
                this@BookArtEditActivity.sendToClip(prompt)
            }

            override fun updateDrawState(ds: TextPaint) {
                super.updateDrawState(ds)
                ds.color = Color.parseColor("#4A90E2")
                ds.isUnderlineText = true
            }
        }, linkStart, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        binding.tvSpineTip.text = text
        binding.tvSpineTip.movementMethod = LinkMovementMethod.getInstance()
        binding.tvSpineTip.highlightColor = Color.TRANSPARENT
    }

    private fun progressFromSpineScale(scale: Float): Int {
        val range = ShelfMetrics.CUSTOM_SPINE_MAX_SCALE - ShelfMetrics.CUSTOM_SPINE_MIN_SCALE
        return (((scale - ShelfMetrics.CUSTOM_SPINE_MIN_SCALE) / range) * 100f)
            .roundToInt()
            .coerceIn(0, 100)
    }

    private fun spineScaleFromProgress(progress: Int): Float {
        val range = ShelfMetrics.CUSTOM_SPINE_MAX_SCALE - ShelfMetrics.CUSTOM_SPINE_MIN_SCALE
        return ShelfMetrics.CUSTOM_SPINE_MIN_SCALE + progress / 100f * range
    }

    private fun updateSpineScaleText() {
        binding.tvSpineScaleValue.text =
            getString(R.string.book_art_spine_scale_value, (spineScale * 100f).roundToInt())
    }

    private fun loadBook() {
        val bookUrl = intent.getStringExtra("bookUrl")
        val name = intent.getStringExtra("name") ?: ""
        val author = intent.getStringExtra("author") ?: ""
        lifecycleScope.launch {
            val loaded = withContext(IO) {
                bookUrl?.let { appDb.bookDao.getBook(it) }
                    ?: appDb.bookDao.getBook(name, author)
            }
            if (loaded == null) {
                toastOnUi(R.string.book_art_not_found)
                finish()
                return@launch
            }
            book = loaded
            spineScale = loaded.customSpineScale.coerceIn(
                ShelfMetrics.CUSTOM_SPINE_MIN_SCALE,
                ShelfMetrics.CUSTOM_SPINE_MAX_SCALE
            )
            binding.seekSpineScale.progress = progressFromSpineScale(spineScale)
            updateSpineScaleText()
            binding.btnPickCover.isEnabled = true
            binding.btnPickSpine.isEnabled = true
            upPreview()
        }
    }

    private fun startCrop(source: Uri) {
        val dest = File(
            cacheDir,
            "book_art_${if (cropForSpine) "spine" else "cover"}_${System.currentTimeMillis()}.jpg"
        )
        cropDestination?.delete()
        cropDestination = dest
        val options = UCrop.Options().apply {
            setToolbarTitle(
                getString(if (cropForSpine) R.string.book_art_crop_spine else R.string.book_art_crop_cover)
            )
            setToolbarColor(primaryColor)
            setToolbarWidgetColor(primaryTextColor)
            setActiveControlsWidgetColor(accentColor)
            setCompressionFormat(Bitmap.CompressFormat.JPEG)
            setCompressionQuality(92)
            setFreeStyleCropEnabled(false)
        }
        val request = UCrop.of(source, Uri.fromFile(dest))
            .withAspectRatio(if (cropForSpine) 1f else 5f, if (cropForSpine) 3.5f else 7f)
            .withMaxResultSize(
                if (cropForSpine) 400 else 800,
                if (cropForSpine) 1400 else 1120
            )
            .withOptions(options)
        cropResult.launch(request.getIntent(this))
    }

    private fun applyCropResult(file: File) {
        if (cropForSpine) {
            spineTemp?.takeIf { it != file }?.delete()
            spineTemp = file
            spineCleared = false
        } else {
            coverTemp?.takeIf { it != file }?.delete()
            coverTemp = file
            coverCleared = false
        }
        upPreview()
    }

    private fun applySimpleCover() {
        val currentBook = book ?: return
        val file = File(
            cacheDir,
            "book_art_simple_cover_${System.currentTimeMillis()}.jpg"
        )
        val generated = runCatching {
            val bitmap = SimpleCoverGenerator.generate(
                currentBook,
                ShelfPalettes.current(),
                getString(R.string.shelf_untitled)
            )
            try {
                FileOutputStream(file).use { output ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)) {
                        "compress failed"
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }
        if (generated.isSuccess) {
            coverTemp?.takeIf { it != file }?.delete()
            coverTemp = file
            coverCleared = false
            upPreview()
        } else {
            file.delete()
            toastOnUi(R.string.book_art_simple_cover_failed)
        }
    }

    private fun upPreview() {
        val currentBook = book ?: return
        val coverPath = when {
            coverCleared -> currentBook.coverUrl
            coverTemp != null -> coverTemp?.absolutePath
            else -> currentBook.getDisplayCover()
        }
        binding.ivCoverPreview.load(
            coverPath,
            currentBook.name,
            currentBook.author,
            false,
            currentBook.origin
        )
        val customSpinePath = when {
            spineCleared -> null
            spineTemp != null -> spineTemp?.absolutePath
            else -> currentBook.customSpineUrl
        }
        val density = resources.displayMetrics.density
        val previewHeightPx = binding.spinePreviewContainer.layoutParams.height
            .takeIf { it > 0 } ?: (252f * density).toInt()
        val previewWidthPx = (72f * spineScale * density)
            .roundToInt().coerceAtLeast(1)
        binding.spinePreviewContainer.layoutParams.apply {
            if (width != previewWidthPx) {
                width = previewWidthPx
                binding.spinePreviewContainer.layoutParams = this
            }
        }
        val previewBook = currentBook.copy(
            customSpineUrl = customSpinePath,
            customSpineScale = spineScale
        )
        val preview = spinePreview ?: SpineView(this).also {
            spinePreview = it
            binding.spinePreviewContainer.addView(
                it,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        preview.bind(
            SpineSpec(
                book = previewBook,
                widthPx = previewWidthPx,
                heightPx = previewHeightPx,
                rotationDeg = 0f,
                key = ShelfMath.bookKey(previewBook)
            ),
            ShelfPalettes.current(),
            showUnread = false,
            onClick = { _, _ -> },
            onLongClick = {}
        )
        val canResetCover = !coverCleared &&
            (coverTemp != null || !currentBook.customCoverUrl.isNullOrBlank())
        val canResetSpine = !spineCleared &&
            (spineTemp != null || !currentBook.customSpineUrl.isNullOrBlank())
        binding.btnResetCover.isEnabled = canResetCover
        binding.btnResetCover.alpha = if (canResetCover) 1f else 0.38f
        binding.btnResetSpine.isEnabled = canResetSpine
        binding.btnResetSpine.alpha = if (canResetSpine) 1f else 0.38f
    }

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.book_art_edit, menu)
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_save -> saveData()
            else -> return super.onCompatOptionsItemSelected(item)
        }
        return true
    }

    private fun saveData() {
        val currentBook = book ?: return
        if (saving) return
        saving = true
        val coverToSave = coverTemp
        val spineToSave = spineTemp
        lifecycleScope.launch {
            val result = withContext(IO) {
                runCatching {
                    val latest = appDb.bookDao.getBook(currentBook.bookUrl) ?: currentBook
                    val oldCover = latest.customCoverUrl
                    val oldSpine = latest.customSpineUrl
                    val newCover = when {
                        coverCleared -> null
                        coverToSave != null -> BookArtFiles.save(latest, coverToSave, false)
                        else -> oldCover
                    }
                    val newSpine = when {
                        spineCleared -> null
                        spineToSave != null -> BookArtFiles.save(latest, spineToSave, true)
                        else -> oldSpine
                    }
                    if (newCover != oldCover) {
                        BookArtFiles.cleanupPath(oldCover)
                    }
                    if (newSpine != oldSpine) {
                        BookArtFiles.cleanupPath(oldSpine)
                    }
                    latest.customCoverUrl = newCover
                    latest.customSpineUrl = newSpine
                    latest.customSpineScale = spineScale
                    appDb.bookDao.update(latest)
                }
            }
            if (result.isSuccess) {
                setResult(Activity.RESULT_OK)
                coverToSave?.delete()
                spineToSave?.delete()
                finish()
            } else {
                saving = false
                toastOnUi(
                    getString(
                        R.string.book_art_save_failed,
                        result.exceptionOrNull()?.localizedMessage.orEmpty()
                    )
                )
            }
        }
    }

    override fun onDestroy() {
        coverTemp?.delete()
        spineTemp?.delete()
        coverTemp = null
        spineTemp = null
        cropDestination?.delete()
        cropDestination = null
        super.onDestroy()
    }
}
