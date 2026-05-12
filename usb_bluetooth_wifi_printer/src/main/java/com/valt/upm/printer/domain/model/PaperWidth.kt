package com.valt.upm.printer.domain.model

/**
 * Physical paper width of the thermal roll.
 *
 * [dotsPerLine] is the printable raster width in dots assuming standard 203 DPI heads:
 *  - 58 mm roll → 384 dots
 *  - 80 mm roll → 576 dots
 *
 * [custom] lets callers target non-standard rolls (e.g. 110 mm wide-format) without
 * forking the enum-style values.
 */
sealed class PaperWidth(val dotsPerLine: Int, val millimeters: Int) {
    data object MM_58 : PaperWidth(dotsPerLine = 384, millimeters = 58)
    data object MM_80 : PaperWidth(dotsPerLine = 576, millimeters = 80)
    data class Custom(val mm: Int, val dots: Int) : PaperWidth(dotsPerLine = dots, millimeters = mm)
}
