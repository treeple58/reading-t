package io.legado.app.ui.main.bookshelf.style3

import io.legado.app.help.config.AppConfig

internal data class ShelfPalette(
    val isDark: Boolean,
    val isEInk: Boolean,
    val paper: Int,
    val ink: Int,
    val inkSecondary: Int,
    val accent: Int,
    val onAccent: Int,
    val track: Int,
    val shelfTop: Int,
    val shelfBottom: Int,
    val shelfHighlight: Int,
    val shelfShadow: Int,
    val coverEdge: Int,
    val band: Int,
    val bandInk: Int,
    val bandHighlight: Int,
    val bandEdge: Int,
    val spineColors: IntArray
)

internal object ShelfPalettes {

    private val LIGHT = ShelfPalette(
        isDark = false,
        isEInk = false,
        paper = 0xFFF5EFE2.toInt(),
        ink = 0xFF2B251D.toInt(),
        inkSecondary = 0xFF7E7262.toInt(),
        accent = 0xFFB5452D.toInt(),
        onAccent = 0xFFFFF8ED.toInt(),
        track = 0xFFE3D7C2.toInt(),
        shelfTop = 0xFFF4EDDF.toInt(),
        shelfBottom = 0xFFE1D4BE.toInt(),
        shelfHighlight = 0xFFFFFFFF.toInt(),
        shelfShadow = 0x55493D2C.toInt(),
        coverEdge = 0xFFD8CBBA.toInt(),
        band = 0xFFD4BA8F.toInt(),
        bandInk = 0xFF3A2D1C.toInt(),
        bandHighlight = 0xFFF0DFBD.toInt(),
        bandEdge = 0xFF9C8056.toInt(),
        spineColors = intArrayOf(
            0xFF5B6C7B.toInt(),
            0xFF4F6A5A.toInt(),
            0xFF8B4A37.toInt(),
            0xFFAE8850.toInt(),
            0xFF6C3037.toInt(),
            0xFFD5C5A8.toInt(),
            0xFF3E4A5B.toInt(),
            0xFF7A5A3D.toInt(),
            0xFF6D5879.toInt(),
            0xFF3C665F.toInt(),
            0xFF8A6E4C.toInt(),
            0xFF55504B.toInt()
        )
    )

    private val DARK = ShelfPalette(
        isDark = true,
        isEInk = false,
        paper = 0xFF171411.toInt(),
        ink = 0xFFEDE4D3.toInt(),
        inkSecondary = 0xFFA99C89.toInt(),
        accent = 0xFFD46A4F.toInt(),
        onAccent = 0xFFFFF7EC.toInt(),
        track = 0xFF3A3329.toInt(),
        shelfTop = 0xFF3E352B.toInt(),
        shelfBottom = 0xFF2A241D.toInt(),
        shelfHighlight = 0xFF554A3B.toInt(),
        shelfShadow = 0x99000000.toInt(),
        coverEdge = 0xFF2D2620.toInt(),
        band = 0xFFCDB48B.toInt(),
        bandInk = 0xFF3B2C1B.toInt(),
        bandHighlight = 0xFFE7D5B2.toInt(),
        bandEdge = 0xFF8E7650.toInt(),
        spineColors = intArrayOf(
            0xFF4D5D6B.toInt(),
            0xFF42584B.toInt(),
            0xFF7E4333.toInt(),
            0xFF997A4A.toInt(),
            0xFF5D2A31.toInt(),
            0xFFBAA98C.toInt(),
            0xFF374252.toInt(),
            0xFF6B4F36.toInt(),
            0xFF5E4C69.toInt(),
            0xFF355A54.toInt(),
            0xFF755C3F.toInt(),
            0xFF4A4541.toInt()
        )
    )

    private val EINK = ShelfPalette(
        isDark = false,
        isEInk = true,
        paper = 0xFFFFFFFF.toInt(),
        ink = 0xFF111111.toInt(),
        inkSecondary = 0xFF555555.toInt(),
        accent = 0xFF111111.toInt(),
        onAccent = 0xFFFFFFFF.toInt(),
        track = 0xFFDDDDDD.toInt(),
        shelfTop = 0xFFF2F2F2.toInt(),
        shelfBottom = 0xFFD9D9D9.toInt(),
        shelfHighlight = 0xFFFFFFFF.toInt(),
        shelfShadow = 0x33000000.toInt(),
        coverEdge = 0xFFBBBBBB.toInt(),
        band = 0xFFE2E2E2.toInt(),
        bandInk = 0xFF1A1A1A.toInt(),
        bandHighlight = 0xFFFFFFFF.toInt(),
        bandEdge = 0xFF9A9A9A.toInt(),
        spineColors = intArrayOf(
            0xFFD9D9D9.toInt(),
            0xFFBDBDBD.toInt(),
            0xFF9E9E9E.toInt(),
            0xFF808080.toInt(),
            0xFF666666.toInt(),
            0xFF4D4D4D.toInt(),
            0xFFE6E6E6.toInt(),
            0xFF8C8C8C.toInt(),
            0xFF707070.toInt(),
            0xFFB0B0B0.toInt(),
            0xFFA6A6A6.toInt(),
            0xFF595959.toInt()
        )
    )

    fun current(): ShelfPalette {
        if (AppConfig.isEInkMode) return EINK
        if (AppConfig.isNightTheme) return DARK
        return LIGHT
    }

    fun textColorForSpine(baseColor: Int): Int {
        val r = (baseColor shr 16) and 0xFF
        val g = (baseColor shr 8) and 0xFF
        val b = baseColor and 0xFF
        // Approximate perceived luminance; light spines get dark ink, dark spines get paper ink.
        val luminance = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        return if (luminance > 0.52f) 0xFF241E16.toInt() else 0xFFF8F1E4.toInt()
    }
}
