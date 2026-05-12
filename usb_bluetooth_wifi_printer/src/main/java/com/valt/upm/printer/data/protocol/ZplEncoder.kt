package com.valt.upm.printer.data.protocol

import com.valt.upm.printer.data.encoder.BitmapRasterizer
import com.valt.upm.printer.domain.model.BarcodeSymbology
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.protocol.CommandEncoder
import java.io.ByteArrayOutputStream

/**
 * Zebra ZPL II. Label-based; one ^XA…^XZ frame per `encode` call.
 */
internal class ZplEncoder : CommandEncoder {

    override fun encode(commands: List<PrintCommand>, config: PrinterConfig): ByteArray {
        val out = ByteArrayOutputStream()
        out.writeAscii("^XA\n^PW${config.paperWidth.dotsPerLine}\n")
        var x = 20
        var y = 20
        for (cmd in commands) {
            when (cmd) {
                is PrintCommand.Initialize -> { /* implicit per label */ }
                is PrintCommand.Align -> { /* ZPL aligns per-field; skipped at this layer */ }
                is PrintCommand.Text -> {
                    val h = 20 * cmd.style.heightMultiplier.coerceIn(1, 8)
                    val w = 20 * cmd.style.widthMultiplier.coerceIn(1, 8)
                    out.writeAscii("^FO$x,$y^A0N,$h,$w^FD${escapeZpl(cmd.value)}^FS\n")
                    y += h + 8
                }
                is PrintCommand.LineBreak -> y += 28
                is PrintCommand.Feed -> y += 28 * cmd.lines
                is PrintCommand.FeedDots -> y += cmd.dots
                is PrintCommand.Image -> {
                    val targetWidth = if (cmd.scaleToWidth) config.paperWidth.dotsPerLine else cmd.bitmap.width
                    val raster = BitmapRasterizer.rasterize(cmd.bitmap, targetWidth, cmd.dither)
                    val totalBytes = raster.bytes.size
                    val rowBytes = raster.widthBytes
                    val hex = raster.bytes.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
                    out.writeAscii("^FO$x,$y^GFA,$totalBytes,$totalBytes,$rowBytes,$hex^FS\n")
                    y += raster.heightDots
                }
                is PrintCommand.Barcode1D -> {
                    val tok = when (cmd.symbology) {
                        BarcodeSymbology.CODE128 -> "^BCN,${cmd.heightDots},Y,N,N"
                        BarcodeSymbology.CODE39 -> "^B3N,N,${cmd.heightDots},Y,N"
                        BarcodeSymbology.EAN13 -> "^BEN,${cmd.heightDots},Y,N"
                        BarcodeSymbology.EAN8 -> "^B8N,${cmd.heightDots},Y,N"
                        BarcodeSymbology.UPC_A -> "^BUN,${cmd.heightDots},Y,N,N"
                        BarcodeSymbology.UPC_E -> "^B9N,${cmd.heightDots},Y,N,N"
                        BarcodeSymbology.CODE93 -> "^BAN,${cmd.heightDots},Y,N"
                        BarcodeSymbology.ITF -> "^B2N,${cmd.heightDots},Y,N,N"
                        BarcodeSymbology.CODABAR -> "^BKN,N,${cmd.heightDots},Y,N,A,A"
                    }
                    out.writeAscii("^FO$x,$y$tok^FD${escapeZpl(cmd.data)}^FS\n")
                    y += cmd.heightDots + 24
                }
                is PrintCommand.QrCode -> {
                    out.writeAscii("^FO$x,$y^BQN,2,${cmd.moduleSize}^FDLA,${escapeZpl(cmd.data)}^FS\n")
                    y += cmd.moduleSize * 30
                }
                is PrintCommand.Raw -> out.write(cmd.bytes)
                is PrintCommand.Cut -> out.writeAscii("^MMC\n^CN1\n")
                is PrintCommand.OpenCashDrawer -> { /* no-op */ }
            }
        }
        out.writeAscii("^XZ\n")
        return out.toByteArray()
    }

    override fun statusQueryBytes(): ByteArray = "~HS".toByteArray(Charsets.US_ASCII)

    private fun escapeZpl(s: String): String = s.replace("^", " ").replace("~", " ")

    private fun ByteArrayOutputStream.writeAscii(s: String) = write(s.toByteArray(Charsets.US_ASCII))
}
