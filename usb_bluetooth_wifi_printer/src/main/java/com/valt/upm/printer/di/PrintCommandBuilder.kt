package com.valt.upm.printer.di

import android.graphics.Bitmap
import com.valt.upm.printer.domain.model.Alignment
import com.valt.upm.printer.domain.model.BarcodeSymbology
import com.valt.upm.printer.domain.model.DrawerPin
import com.valt.upm.printer.domain.model.HriPosition
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.QrErrorCorrection
import com.valt.upm.printer.domain.model.TextStyle

/**
 * Fluent builder for [PrintCommand] lists. Used by the `printer.print { ... }` DSL.
 *
 * Builders are NOT thread-safe — build the list on one coroutine and hand off.
 */
@DslMarker
annotation class PrintDsl

@PrintDsl
class PrintCommandBuilder {
    private val commands = mutableListOf<PrintCommand>()

    fun initialize() = add(PrintCommand.Initialize)
    fun align(alignment: Alignment) = add(PrintCommand.Align(alignment))
    fun left() = align(Alignment.LEFT)
    fun center() = align(Alignment.CENTER)
    fun right() = align(Alignment.RIGHT)

    fun text(value: String, style: TextStyle = TextStyle()) = add(PrintCommand.Text(value, style))
    fun textln(value: String, style: TextStyle = TextStyle()) {
        text(value, style)
        lineBreak()
    }
    fun bold(value: String) = textln(value, TextStyle(bold = true))
    fun big(value: String) = textln(value, TextStyle(widthMultiplier = 2, heightMultiplier = 2))

    fun lineBreak() = add(PrintCommand.LineBreak)
    fun feed(lines: Int = 1) = add(PrintCommand.Feed(lines))
    fun feedDots(dots: Int) = add(PrintCommand.FeedDots(dots))

    fun image(bitmap: Bitmap, scaleToWidth: Boolean = true, dither: Boolean = true) =
        add(PrintCommand.Image(bitmap, scaleToWidth, dither))

    fun barcode(
        data: String,
        symbology: BarcodeSymbology = BarcodeSymbology.CODE128,
        height: Int = 80,
        moduleWidth: Int = 2,
        hri: HriPosition = HriPosition.BELOW
    ) = add(PrintCommand.Barcode1D(data, symbology, height, moduleWidth, hri))

    fun qr(data: String, moduleSize: Int = 6, ec: QrErrorCorrection = QrErrorCorrection.M) =
        add(PrintCommand.QrCode(data, moduleSize, ec))

    fun raw(bytes: ByteArray) = add(PrintCommand.Raw(bytes))
    fun cut(partial: Boolean = true, feedBeforeCut: Int = 3) = add(PrintCommand.Cut(partial, feedBeforeCut))
    fun openCashDrawer(pin: DrawerPin = DrawerPin.PIN_2) = add(PrintCommand.OpenCashDrawer(pin))

    /** Escape hatch for arbitrary [PrintCommand] subclasses. */
    operator fun PrintCommand.unaryPlus() = add(this)

    private fun add(cmd: PrintCommand): PrintCommandBuilder {
        commands += cmd
        return this
    }

    fun build(): List<PrintCommand> = commands.toList()
}
