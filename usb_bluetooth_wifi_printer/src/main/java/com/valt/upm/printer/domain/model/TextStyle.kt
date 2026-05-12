package com.valt.upm.printer.domain.model

data class TextStyle(
    val bold: Boolean = false,
    val underline: Boolean = false,
    val doubleStrike: Boolean = false,
    val inverted: Boolean = false,
    val widthMultiplier: Int = 1, // 1..8
    val heightMultiplier: Int = 1, // 1..8
    val font: Font = Font.A
) {
    enum class Font { A, B, C }
}
