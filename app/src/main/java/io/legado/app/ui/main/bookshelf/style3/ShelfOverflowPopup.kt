package io.legado.app.ui.main.bookshelf.style3

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.graphics.ColorUtils
import io.legado.app.R

/**
 * 书架的“更多”弹层。
 *
 * 菜单项仍来自原有菜单资源，动作也直接交给 BaseBookshelfFragment 的
 * onCompatOptionsItemSelected 处理；这里只重建液态玻璃外观。
 */
internal class ShelfOverflowPopup(
    private val context: Context,
    private val anchor: View,
    private val onAction: (MenuItem) -> Unit
) {

    private var popupWindow: PopupWindow? = null
    private var menuHolder: PopupMenu? = null

    fun show() {
        dismiss()
        val palette = ShelfPalettes.current()
        val density = context.resources.displayMetrics.density
        val menu = PopupMenu(context, anchor).also {
            it.inflate(R.menu.main_bookshelf)
        }
        menuHolder = menu

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipToOutline = true
            background = ShelfGlass.panel(palette, density)
            elevation = 14f * density
            setPadding(0, (8f * density).toInt(), 0, (8f * density).toInt())
        }
        val items = ArrayList<MenuItem>()
        for (i in 0 until menu.menu.size()) {
            val item = menu.menu.getItem(i)
            if (item.itemId == R.id.menu_search || !item.isVisible) continue
            items.add(item)
        }
        items.forEachIndexed { index, item ->
            panel.addView(createRow(item, palette, density))
            if (index != items.lastIndex) {
                panel.addView(
                    View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            (1f * density).toInt().coerceAtLeast(1)
                        ).apply {
                            marginStart = (54f * density).toInt()
                            marginEnd = (16f * density).toInt()
                        }
                        setBackgroundColor(
                            ColorUtils.setAlphaComponent(palette.ink, if (palette.isDark) 24 else 18)
                        )
                    }
                )
            }
        }

        val shadowPadding = (9f * density).toInt()
        val root = FrameLayout(context).apply {
            setPadding(shadowPadding, shadowPadding, shadowPadding, shadowPadding)
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = true
            setOnClickListener { dismiss() }
        }
        val maxPanelWidth = context.resources.displayMetrics.widthPixels - (72f * density).toInt()
        val panelWidth = minOf((252f * density).toInt(), maxPanelWidth)
        root.addView(
            panel,
            FrameLayout.LayoutParams(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        val totalWidth = panelWidth + shadowPadding * 2
        val window = PopupWindow(
            root,
            totalWidth,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = 16f * density
            isClippingEnabled = true
        }
        window.setOnDismissListener {
            if (popupWindow === window) {
                popupWindow = null
                menuHolder = null
            }
        }
        popupWindow = window
        window.showAsDropDown(anchor, anchor.width - totalWidth, (6f * density).toInt())
    }

    fun dismiss() {
        popupWindow?.dismiss()
        popupWindow = null
        menuHolder = null
    }

    private fun createRow(item: MenuItem, palette: ShelfPalette, density: Float): View {
        val rippleColor = ColorUtils.setAlphaComponent(palette.ink, if (palette.isDark) 42 else 28)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (44f * density).toInt()
            setPadding((16f * density).toInt(), 0, (16f * density).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            background = RippleDrawable(ColorStateList.valueOf(rippleColor), null, null)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                dismiss()
                onAction(item)
            }
        }
        val icon = item.icon
        if (icon != null) {
            val drawable = icon.constantState?.newDrawable()?.mutate() ?: icon.mutate()
            drawable.setTint(palette.ink)
            row.addView(
                ImageView(context).apply {
                    setImageDrawable(drawable)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    layoutParams = LinearLayout.LayoutParams(
                        (20f * density).toInt(),
                        (20f * density).toInt()
                    ).apply {
                        marginEnd = (14f * density).toInt()
                    }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            )
        }
        row.addView(
            TextView(context).apply {
                text = item.title
                setTextColor(palette.ink)
                textSize = 15f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }
        )
        return row
    }
}
