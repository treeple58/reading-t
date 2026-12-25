package io.legado.app.ui.book.info

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.StateSet
import io.legado.app.help.config.AppConfig

internal data class BookInfoPalette(
    val background: Int,
    val surface: Int,
    val surfaceRaised: Int,
    val primary: Int,
    val secondary: Int,
    val divider: Int,
    val track: Int,
    val accent: Int,
    val onAccent: Int,
    val pressed: Int,
)

internal object BookInfoPalettes {

    private val dark = BookInfoPalette(
        background = 0xFF111313.toInt(),
        surface = 0xFF1B1E1E.toInt(),
        surfaceRaised = 0xFF282C2C.toInt(),
        primary = 0xFFF2F0EA.toInt(),
        secondary = 0xFFA8ADAA.toInt(),
        divider = 0xFF343838.toInt(),
        track = 0xFF3A3E3E.toInt(),
        accent = 0xFFE6D3B7.toInt(),
        onAccent = 0xFF1A1917.toInt(),
        pressed = 0xFF383D3C.toInt(),
    )

    private val light = BookInfoPalette(
        background = 0xFFF4F1EB.toInt(),
        surface = 0xFFFFFDF8.toInt(),
        surfaceRaised = 0xFFEAE4D9.toInt(),
        primary = 0xFF252321.toInt(),
        secondary = 0xFF77716A.toInt(),
        divider = 0xFFD8D0C4.toInt(),
        track = 0xFFD9D1C5.toInt(),
        accent = 0xFF9A4E37.toInt(),
        onAccent = 0xFFFFF8EF.toInt(),
        pressed = 0xFFDDD5C8.toInt(),
    )

    private val eInk = BookInfoPalette(
        background = 0xFFFFFFFF.toInt(),
        surface = 0xFFFFFFFF.toInt(),
        surfaceRaised = 0xFFEEEEEE.toInt(),
        primary = 0xFF111111.toInt(),
        secondary = 0xFF555555.toInt(),
        divider = 0xFFBBBBBB.toInt(),
        track = 0xFFDDDDDD.toInt(),
        accent = 0xFF111111.toInt(),
        onAccent = 0xFFFFFFFF.toInt(),
        pressed = 0xFFD8D8D8.toInt(),
    )

    fun current(): BookInfoPalette = when {
        AppConfig.isEInkMode -> eInk
        AppConfig.isNightTheme -> dark
        else -> light
    }
}

internal fun roundedBackground(color: Int, radiusDp: Float, strokeColor: Int? = null): GradientDrawable {
    return GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusDp
        setColor(color)
        if (strokeColor != null) {
            setStroke(1, strokeColor)
        }
    }
}

internal fun pressedBackground(
    context: Context,
    normalColor: Int,
    pressedColor: Int,
    radiusDp: Float,
    strokeColor: Int? = null,
): StateListDrawable {
    val density = context.resources.displayMetrics.density
    val normal = roundedBackground(normalColor, radiusDp * density, strokeColor)
    val pressed = roundedBackground(pressedColor, radiusDp * density, strokeColor)
    return StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), pressed)
        addState(StateSet.WILD_CARD, normal)
    }
}
