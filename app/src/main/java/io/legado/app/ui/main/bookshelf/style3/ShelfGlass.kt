package io.legado.app.ui.main.bookshelf.style3

import android.graphics.Color
import android.graphics.drawable.StateListDrawable
import android.util.StateSet
import androidx.core.graphics.ColorUtils
import io.legado.app.ui.widget.GlassSurfaceDrawable

/**
 * 书架界面使用的液态玻璃配色。
 */
internal object ShelfGlass {

    const val ICON_BUTTON_INSET_DP = 2f

    private fun alpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    fun iconButton(
        palette: ShelfPalette,
        density: Float,
        pressed: Boolean = false
    ): GlassSurfaceDrawable {
        val radius = 24f * density
        val inset = ICON_BUTTON_INSET_DP * density
        val borderWidth = 1f * density
        if (palette.isEInk) {
            return GlassSurfaceDrawable(
                cornerRadiusPx = radius,
                topColor = palette.paper,
                bottomColor = palette.paper,
                borderColor = alpha(palette.ink, 150),
                highlightColor = Color.TRANSPARENT,
                sheenColor = Color.TRANSPARENT,
                shadowColor = Color.TRANSPARENT,
                borderWidthPx = borderWidth,
                shapeInsetPx = inset
            )
        }
        val dark = palette.isDark
        var top = if (dark) Color.argb(198, 78, 69, 58) else Color.argb(222, 255, 253, 247)
        var bottom = if (dark) Color.argb(142, 33, 28, 23) else Color.argb(158, 243, 235, 221)
        if (pressed) {
            top = ColorUtils.blendARGB(top, palette.accent, 0.22f)
            bottom = ColorUtils.blendARGB(bottom, palette.accent, 0.16f)
        }
        return GlassSurfaceDrawable(
            cornerRadiusPx = radius,
            topColor = top,
            bottomColor = bottom,
            borderColor = if (dark) Color.argb(78, 255, 255, 255) else Color.argb(205, 255, 255, 255),
            highlightColor = if (dark) Color.argb(72, 255, 255, 255) else Color.argb(220, 255, 255, 255),
            sheenColor = if (dark) Color.argb(24, 255, 255, 255) else Color.argb(64, 255, 255, 255),
            shadowColor = if (dark) Color.argb(90, 0, 0, 0) else Color.argb(48, 35, 28, 20),
            borderWidthPx = borderWidth,
            shapeInsetPx = inset
        )
    }

    fun iconButtonStateList(palette: ShelfPalette, density: Float): StateListDrawable =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), iconButton(palette, density, pressed = true))
            addState(StateSet.WILD_CARD, iconButton(palette, density))
        }

    fun panel(
        palette: ShelfPalette,
        density: Float,
        radiusDp: Float = 24f
    ): GlassSurfaceDrawable {
        val radius = radiusDp * density
        val borderWidth = 1f * density
        if (palette.isEInk) {
            return GlassSurfaceDrawable(
                cornerRadiusPx = radius,
                topColor = palette.paper,
                bottomColor = palette.paper,
                borderColor = alpha(palette.ink, 140),
                highlightColor = Color.TRANSPARENT,
                sheenColor = Color.TRANSPARENT,
                shadowColor = Color.TRANSPARENT,
                borderWidthPx = borderWidth
            )
        }
        val dark = palette.isDark
        return GlassSurfaceDrawable(
            cornerRadiusPx = radius,
            topColor = if (dark) Color.argb(226, 48, 42, 35) else Color.argb(236, 253, 248, 239),
            bottomColor = if (dark) Color.argb(216, 28, 24, 20) else Color.argb(226, 243, 235, 220),
            borderColor = if (dark) Color.argb(82, 255, 255, 255) else Color.argb(215, 255, 255, 255),
            highlightColor = if (dark) Color.argb(64, 255, 255, 255) else Color.argb(225, 255, 255, 255),
            sheenColor = if (dark) Color.argb(28, 255, 255, 255) else Color.argb(48, 255, 255, 255),
            shadowColor = if (dark) Color.argb(100, 0, 0, 0) else Color.argb(52, 40, 30, 20),
            borderWidthPx = borderWidth
        )
    }
}
