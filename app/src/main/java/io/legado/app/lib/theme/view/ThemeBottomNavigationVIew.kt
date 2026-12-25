package io.legado.app.lib.theme.view

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.shape.ShapeAppearanceModel
import io.legado.app.databinding.ViewNavigationBadgeBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.Selector
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getSecondaryTextColor
import io.legado.app.ui.widget.GlassSurfaceDrawable
import io.legado.app.ui.widget.text.BadgeView
import io.legado.app.utils.ColorUtils

class ThemeBottomNavigationVIew(context: Context, attrs: AttributeSet) :
    BottomNavigationView(context, attrs) {

    init {
        val bgColor = context.bottomBackground
        setBackgroundColor(bgColor)
        val textIsDark = ColorUtils.isColorLight(bgColor)
        val textColor = context.getSecondaryTextColor(textIsDark)
        val colorStateList = Selector.colorBuild()
            .setDefaultColor(textColor)
            .setSelectedColor(ThemeStore.accentColor(context)).create()
        itemIconTintList = colorStateList
        itemTextColor = colorStateList

        if (AppConfig.isEInkMode) {
            isItemHorizontalTranslationEnabled = false
            itemBackground = ColorDrawable(Color.TRANSPARENT)
        }

        ViewCompat.setOnApplyWindowInsetsListener(this, null)
    }

    /**
     * 把底部四个入口切换成液态玻璃。电子墨水模式仍保留纸张式的平面底栏。
     */
    fun applyLiquidGlass() {
        if (AppConfig.isEInkMode) return
        val bgColor = context.bottomBackground
        val dark = !ColorUtils.isColorLight(bgColor)
        val density = resources.displayMetrics.density
        val white = Color.WHITE
        val topBase = androidx.core.graphics.ColorUtils.blendARGB(
            bgColor, white, if (dark) 0.12f else 0.24f
        )
        val bottomBase = androidx.core.graphics.ColorUtils.blendARGB(
            bgColor, Color.BLACK, if (dark) 0.12f else 0.04f
        )
        val fillTop = Color.argb(
            if (dark) 202 else 226,
            Color.red(topBase), Color.green(topBase), Color.blue(topBase)
        )
        val fillBottom = Color.argb(
            if (dark) 158 else 174,
            Color.red(bottomBase), Color.green(bottomBase), Color.blue(bottomBase)
        )
        background = GlassSurfaceDrawable(
            cornerRadiusPx = 30f * density,
            topColor = fillTop,
            bottomColor = fillBottom,
            borderColor = Color.argb(if (dark) 80 else 200, 255, 255, 255),
            highlightColor = Color.argb(if (dark) 44 else 170, 255, 255, 255),
            sheenColor = Color.argb(if (dark) 24 else 62, 255, 255, 255),
            shadowColor = Color.TRANSPARENT,
            borderWidthPx = 1f * density
        )
        clipToOutline = true
        elevation = 9f * density

        val accent = ThemeStore.accentColor(context)
        isItemActiveIndicatorEnabled = true
        itemActiveIndicatorColor = ColorStateList.valueOf(
            Color.argb(if (dark) 80 else 48, Color.red(accent), Color.green(accent), Color.blue(accent))
        )
        itemActiveIndicatorWidth = (58f * density).toInt()
        itemActiveIndicatorHeight = (36f * density).toInt()
        itemActiveIndicatorMarginHorizontal = (4f * density).toInt()
        itemActiveIndicatorShapeAppearance = ShapeAppearanceModel.builder()
            .setAllCornerSizes(100f * density)
            .build()
    }

    fun addBadgeView(index: Int): BadgeView {
        //获取底部菜单view
        val menuView = getChildAt(0) as ViewGroup
        //获取第index个itemView
        val itemView = menuView.getChildAt(index) as ViewGroup
        val badgeBinding = ViewNavigationBadgeBinding.inflate(LayoutInflater.from(context))
        itemView.addView(badgeBinding.root)
        return badgeBinding.viewBadge
    }

}