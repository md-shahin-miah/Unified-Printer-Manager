package com.valt.upm.printer.data.protocol

import com.valt.upm.printer.data.encoder.BitmapRasterizer
import com.valt.upm.printer.domain.model.Alignment
import com.valt.upm.printer.domain.model.BarcodeSymbology
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.protocol.CommandEncoder
import java.io.ByteArrayOutputStream

/**
 * Zebra CPCL (Mobile Printer Language). Page-based: commands accumulate into the
 * current label, terminated by `PRINT`. Handles a meaningful subset suitable for
 * mobile receipt/label printers.
 */
internal class CpclEncoder : CommandEncoder {

    override fun encode(commands: List<PrintCommand>, config: PrinterConfig): ByteArray {
        val out = ByteArrayOutputStream()
        // Page header: ! 0 200 200 <height> 1
        out.writeAscii("! 0 200 200 1200 1\r\n")
        var y = 0
        var x = 0
        var alignment = Alignment.LEFT
        for (cmd in commands) {
            when (cmd) {
                is PrintCommand.Initialize -> { /* no-op for CPCL */ }
                is PrintCommand.Align -> alignment = cmd.alignment
                is PrintCommand.Text -> {
                    val cmdName = when (alignment) {
                        Alignment.LEFT -> "TEXT"
                        Alignment.CENTER -> "CENTER\r\nTEXT"
                        Alignment.RIGHT -> "RIGHT\r\nTEXT"
                    }
                    val scale = (cmd.style.heightMultiplier.coerceIn(1, 4))
                    val font = "7 " + (scale - 1)
                    out.writeAscii("$cmdName $font $x $y ${cmd.value}\r\n")
                    if (alignment != Alignment.LEFT) out.writeAscii("LEFT\r\n")
                    y += 25 * scale
                }
                is PrintCommand.LineBreak -> y += 25
                is PrintCommand.Feed -> y += 25 * cmd.lines
                is PrintCommand.FeedDots -> y += cmd.dots
                is PrintCommand.Image -> {
                    val targetWidth = if (cmd.scaleToWidth) config.paperWidth.dotsPerLine else cmd.bitmap.width
                    val raster = BitmapRasterizer.rasterize(cmd.bitmap, targetWidth, cmd.dither)
                    // EG <widthBytes> <height> <xPos> <yPos> <data hex>
                    val hex = raster.bytes.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
                    out.writeAscii("EG ${raster.widthBytes} ${raster.heightDots} $x $y $hex\r\n")
                    y += raster.heightDots
                }
                is PrintCommand.Barcode1D -> {
                    val type = when (cmd.symbology) {
                        BarcodeSymbology.UPC_A -> "UPCA"
                        BarcodeSymbology.UPC_E -> "UPCE"
                        BarcodeSymbology.EAN13 -> "EAN13"
                        BarcodeSymbology.EAN8 -> "EAN8"
                        BarcodeSymbology.CODE39 -> "39"
                        BarcodeSymbology.ITF -> "I2OF5"
                        BarcodeSymbology.CODABAR -> "CODABAR"
                        BarcodeSymbology.CODE93 -> "93"
                        BarcodeSymbology.CODE128 -> "128"
                    }
                    out.writeAscii("BARCODE $type 1 1 ${cmd.heightDots} $x $y ${cmd.data}\r\n")
                    y += cmd.heightDots + 10
                }
                is PrintCommand.QrCode -> {
                    out.writeAscii("BARCODE QR $x $y M 2 U ${cmd.moduleSize}\r\n")
                    out.writeAscii("MA,${cmd.data}\r\n")
                    out.writeAscii("ENDQR\r\n")
                    y += cmd.moduleSize * 30
                }
                is PrintCommand.Raw -> out.write(cmd.bytes)
                is PrintCommand.Cut -> out.writeAscii("CUT\r\n")
                is PrintCommand.OpenCashDrawer -> { /* CPCL has no drawer kick */ }
            }
        }
        out.writeAscii("FORM\r\nPRINT\r\n")
        return out.toByteArray()
    }

    override fun statusQueryBytes(): ByteArray = "{STATUS}\r\n".toByteArray(Charsets.US_ASCII)

    private fun ByteArrayOutputStream.writeAscii(s: String) = write(s.toByteArray(Charsets.US_ASCII))
}
