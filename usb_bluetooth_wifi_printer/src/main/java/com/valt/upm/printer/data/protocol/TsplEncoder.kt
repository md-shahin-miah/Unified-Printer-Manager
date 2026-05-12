package com.valt.upm.printer.data.protocol

import com.valt.upm.printer.data.encoder.BitmapRasterizer
import com.valt.upm.printer.domain.model.BarcodeSymbology
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.protocol.CommandEncoder
import java.io.ByteArrayOutputStream

/**
 * TSPL / TSPL2 — used by TSC, Godex, and several rebadged label printers.
 */
internal class TsplEncoder : CommandEncoder {

    override fun encode(commands: List<PrintCommand>, config: PrinterConfig): ByteArray {
        val out = ByteArrayOutputStream()
        val widthMm = config.paperWidth.millimeters
        out.writeAscii("SIZE $widthMm mm, 100 mm\r\n")
        out.writeAscii("GAP 2 mm,0\r\n")
        out.writeAscii("CLS\r\n")
        var x = 10
        var y = 10
        for (cmd in commands) {
            when (cmd) {
                is PrintCommand.Initialize -> out.writeAscii("CLS\r\n")
                is PrintCommand.Align -> { /* TSPL coordinates are absolute */ }
                is PrintCommand.Text -> {
                    val w = cmd.style.widthMultiplier.coerceIn(1, 8)
                    val h = cmd.style.heightMultiplier.coerceIn(1, 8)
                    out.writeAscii("TEXT $x,$y,\"3\",0,$w,$h,\"${cmd.value.replace("\"", "'")}\"\r\n")
                    y += 24 * h
                }
                is PrintCommand.LineBreak -> y += 24
                is PrintCommand.Feed -> y += 24 * cmd.lines
                is PrintCommand.FeedDots -> y += cmd.dots
                is PrintCommand.Image -> {
                    val targetWidth = if (cmd.scaleToWidth) config.paperWidth.dotsPerLine else cmd.bitmap.width
                    val raster = BitmapRasterizer.rasterize(cmd.bitmap, targetWidth, cmd.dither)
                    out.writeAscii("BITMAP $x,$y,${raster.widthBytes},${raster.heightDots},0,")
                    out.write(raster.bytes)
                    out.writeAscii("\r\n")
                    y += raster.heightDots
                }
                is PrintCommand.Barcode1D -> {
                    val type = when (cmd.symbology) {
                        BarcodeSymbology.CODE128 -> "128"
                        BarcodeSymbology.CODE39 -> "39"
                        BarcodeSymbology.EAN13 -> "EAN13"
                        BarcodeSymbology.EAN8 -> "EAN8"
                        BarcodeSymbology.UPC_A -> "UPCA"
                        BarcodeSymbology.UPC_E -> "UPCE"
                        BarcodeSymbology.CODE93 -> "93"
                        BarcodeSymbology.ITF -> "ITF14"
                        BarcodeSymbology.CODABAR -> "CODA"
                    }
                    out.writeAscii("BARCODE $x,$y,\"$type\",${cmd.heightDots},1,0,${cmd.moduleWidth},${cmd.moduleWidth},\"${cmd.data}\"\r\n")
                    y += cmd.heightDots + 24
                }
                is PrintCommand.QrCode -> {
                    val ec = "M"
                    out.writeAscii("QRCODE $x,$y,$ec,${cmd.moduleSize},A,0,\"${cmd.data}\"\r\n")
                    y += cmd.moduleSize * 30
                }
                is PrintCommand.Raw -> out.write(cmd.bytes)
                is PrintCommand.Cut -> out.writeAscii("CUT\r\n")
                is PrintCommand.OpenCashDrawer -> { /* no-op */ }
            }
        }
        out.writeAscii("PRINT 1,1\r\n")
        return out.toByteArray()
    }

    override fun statusQueryBytes(): ByteArray = byteArrayOf(0x1B, '!'.code.toByte(), '?'.code.toByte())

    private fun ByteArrayOutputStream.writeAscii(s: String) = write(s.toByteArray(Charsets.US_ASCII))
}
