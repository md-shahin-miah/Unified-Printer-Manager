package com.valt.upm.printer.domain.model

import android.graphics.Bitmap

/**
 * High-level printable primitive. The active [com.valt.upm.printer.domain.protocol.CommandEncoder]
 * translates these into the wire bytes the printer expects.
 *
 * Callers compose a list of commands and hand it to [com.valt.upm.printer.di.PrinterManager.print].
 */
sealed class PrintCommand {

    data class Text(
        val value: String,
        val style: TextStyle = TextStyle()
    ) : PrintCommand()

    /** Inserts a newline. Cheap and explicit instead of forcing "\n" into text. */
    data object LineBreak : PrintCommand()

    /** Feeds N blank lines after the current cursor. */
    data class Feed(val lines: Int = 1) : PrintCommand()

    /** Feed N dots (finer than [Feed]) — useful before [Cut]. */
    data class FeedDots(val dots: Int) : PrintCommand()

    data class Align(val alignment: Alignment) : PrintCommand()

    /**
     * Raster image. The library handles scaling to the active paper width and
     * Floyd–Steinberg dithering to 1-bit before sending.
     */
    data class Image(
        val bitmap: Bitmap,
        val scaleToWidth: Boolean = true,
        val dither: Boolean = true
    ) : PrintCommand()

    data class Barcode1D(
        val data: String,
        val symbology: BarcodeSymbology = BarcodeSymbology.CODE128,
        val heightDots: Int = 80,
        val moduleWidth: Int = 2,
        val hriPosition: HriPosition = HriPosition.BELOW
    ) : PrintCommand()

    data class QrCode(
        val data: String,
        val moduleSize: Int = 6,
        val errorCorrection: QrErrorCorrection = QrErrorCorrection.M
    ) : PrintCommand()

    /** Send arbitrary bytes verbatim. Escape hatch for unsupported printer features. */
    data class Raw(val bytes: ByteArray) : PrintCommand() {
        override fun equals(other: Any?): Boolean =
            this === other || (other is Raw && bytes.contentEquals(other.bytes))
        override fun hashCode(): Int = bytes.contentHashCode()
    }

    /**
     * Paper cut. Caller decides when — the library never auto-cuts.
     * Falls back to a deep feed if the printer lacks a cutter.
     */
    data class Cut(val partial: Boolean = true, val feedBeforeCut: Int = 3) : PrintCommand()

    /** Trigger the cash drawer kick-out pulse (printers with RJ-11 port). */
    data class OpenCashDrawer(val pin: DrawerPin = DrawerPin.PIN_2) : PrintCommand()

    /** Reset printer state to defaults. */
    data object Initialize : PrintCommand()
}

enum class Alignment { LEFT, CENTER, RIGHT }
enum class HriPosition { NONE, ABOVE, BELOW, BOTH }
enum class QrErrorCorrection { L, M, Q, H }
enum class DrawerPin { PIN_2, PIN_5 }

enum class BarcodeSymbology {
    UPC_A, UPC_E, EAN13, EAN8, CODE39, ITF, CODABAR, CODE93, CODE128
}
