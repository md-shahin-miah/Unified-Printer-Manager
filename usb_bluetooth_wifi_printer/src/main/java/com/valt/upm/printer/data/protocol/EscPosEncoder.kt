package com.valt.upm.printer.data.protocol

import com.valt.upm.printer.data.encoder.BitmapRasterizer
import com.valt.upm.printer.domain.model.Alignment
import com.valt.upm.printer.domain.model.BarcodeSymbology
import com.valt.upm.printer.domain.model.DrawerPin
import com.valt.upm.printer.domain.model.HriPosition
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.QrErrorCorrection
import com.valt.upm.printer.domain.model.TextStyle
import com.valt.upm.printer.domain.protocol.CommandEncoder
import java.io.ByteArrayOutputStream

/**
 * Epson-style ESC/POS encoder. Covers the command set common to the vast majority of
 * receipt printers (Epson, Star, Bixolon, Xprinter, Munbyn, generic Chinese clones).
 */
internal class EscPosEncoder : CommandEncoder {

    override fun encode(commands: List<PrintCommand>, config: PrinterConfig): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(ESC_INIT)
        for (cmd in commands) {
            when (cmd) {
                is PrintCommand.Initialize -> out.write(ESC_INIT)
                is PrintCommand.Align -> out.write(alignBytes(cmd.alignment))
                is PrintCommand.Text -> {
                    writeStyle(out, cmd.style)
                    out.write(cmd.value.toByteArray(config.charset))
                    resetStyle(out)
                }
                is PrintCommand.LineBreak -> out.write(byteArrayOf(LF))
                is PrintCommand.Feed -> out.write(byteArrayOf(ESC, 'd'.code.toByte(), cmd.lines.coerceIn(0, 255).toByte()))
                is PrintCommand.FeedDots -> out.write(byteArrayOf(ESC, 'J'.code.toByte(), cmd.dots.coerceIn(0, 255).toByte()))
                is PrintCommand.Image -> {
                    val targetWidth = if (cmd.scaleToWidth) config.paperWidth.dotsPerLine else cmd.bitmap.width
                    val raster = BitmapRasterizer.rasterize(cmd.bitmap, targetWidth, cmd.dither)
                    writeRaster(out, raster)
                }
                is PrintCommand.Barcode1D -> writeBarcode(out, cmd)
                is PrintCommand.QrCode -> writeQrCode(out, cmd)
                is PrintCommand.Raw -> out.write(cmd.bytes)
                is PrintCommand.Cut -> writeCut(out, cmd)
                is PrintCommand.OpenCashDrawer -> writeDrawerKick(out, cmd.pin)
            }
        }
        return out.toByteArray()
    }

    override fun statusQueryBytes(): ByteArray = byteArrayOf(DLE, EOT, 1)

    // ------------------------------------------------------------------ style

    private fun writeStyle(out: ByteArrayOutputStream, style: TextStyle) {
        // Font A/B
        val fontCode = when (style.font) {
            TextStyle.Font.A -> 0x00
            TextStyle.Font.B -> 0x01
            TextStyle.Font.C -> 0x02
        }
        out.write(byteArrayOf(ESC, 'M'.code.toByte(), fontCode.toByte()))

        // Bold (ESC E n)
        out.write(byteArrayOf(ESC, 'E'.code.toByte(), if (style.bold) 1 else 0))
        // Underline (ESC - n)
        out.write(byteArrayOf(ESC, '-'.code.toByte(), if (style.underline) 1 else 0))
        // Double-strike (ESC G n)
        out.write(byteArrayOf(ESC, 'G'.code.toByte(), if (style.doubleStrike) 1 else 0))
        // Inverted (GS B n)
        out.write(byteArrayOf(GS, 'B'.code.toByte(), if (style.inverted) 1 else 0))
        // Size (GS ! n) — width upper nibble, height lower nibble
        val w = (style.widthMultiplier.coerceIn(1, 8) - 1) and 0x0F
        val h = (style.heightMultiplier.coerceIn(1, 8) - 1) and 0x0F
        out.write(byteArrayOf(GS, '!'.code.toByte(), ((w shl 4) or h).toByte()))
    }

    private fun resetStyle(out: ByteArrayOutputStream) {
        out.write(byteArrayOf(ESC, 'E'.code.toByte(), 0))
        out.write(byteArrayOf(ESC, '-'.code.toByte(), 0))
        out.write(byteArrayOf(ESC, 'G'.code.toByte(), 0))
        out.write(byteArrayOf(GS, 'B'.code.toByte(), 0))
        out.write(byteArrayOf(GS, '!'.code.toByte(), 0))
    }

    private fun alignBytes(alignment: Alignment): ByteArray {
        val n: Byte = when (alignment) {
            Alignment.LEFT -> 0
            Alignment.CENTER -> 1
            Alignment.RIGHT -> 2
        }
        return byteArrayOf(ESC, 'a'.code.toByte(), n)
    }

    // ------------------------------------------------------------------ raster

    private fun writeRaster(out: ByteArrayOutputStream, raster: BitmapRasterizer.Raster) {
        // GS v 0 m xL xH yL yH d1...dk
        // Chunk by height to stay under the 65535 byte yH/yL limit and to avoid
        // overflowing tiny printer RAM buffers.
        val chunkRows = 256
        var row = 0
        while (row < raster.heightDots) {
            val rows = minOf(chunkRows, raster.heightDots - row)
            val xL = (raster.widthBytes and 0xFF).toByte()
            val xH = ((raster.widthBytes ushr 8) and 0xFF).toByte()
            val yL = (rows and 0xFF).toByte()
            val yH = ((rows ushr 8) and 0xFF).toByte()
            out.write(byteArrayOf(GS, 'v'.code.toByte(), '0'.code.toByte(), 0, xL, xH, yL, yH))
            val offset = row * raster.widthBytes
            out.write(raster.bytes, offset, rows * raster.widthBytes)
            row += rows
        }
    }

    // ------------------------------------------------------------------ barcode

    private fun writeBarcode(out: ByteArrayOutputStream, cmd: PrintCommand.Barcode1D) {
        // HRI position (GS H n)
        val hriCode: Byte = when (cmd.hriPosition) {
            HriPosition.NONE -> 0
            HriPosition.ABOVE -> 1
            HriPosition.BELOW -> 2
            HriPosition.BOTH -> 3
        }
        out.write(byteArrayOf(GS, 'H'.code.toByte(), hriCode))
        // Width (GS w n) and height (GS h n)
        out.write(byteArrayOf(GS, 'w'.code.toByte(), cmd.moduleWidth.coerceIn(2, 6).toByte()))
        out.write(byteArrayOf(GS, 'h'.code.toByte(), cmd.heightDots.coerceIn(1, 255).toByte()))

        val type: Byte = when (cmd.symbology) {
            BarcodeSymbology.UPC_A -> 65
            BarcodeSymbology.UPC_E -> 66
            BarcodeSymbology.EAN13 -> 67
            BarcodeSymbology.EAN8 -> 68
            BarcodeSymbology.CODE39 -> 69
            BarcodeSymbology.ITF -> 70
            BarcodeSymbology.CODABAR -> 71
            BarcodeSymbology.CODE93 -> 72
            BarcodeSymbology.CODE128 -> 73
        }
        val payload = cmd.data.toByteArray(Charsets.US_ASCII)
        // Function B form: GS k m n d1..dn
        out.write(byteArrayOf(GS, 'k'.code.toByte(), type, payload.size.toByte()))
        out.write(payload)
    }

    // ------------------------------------------------------------------ QR

    private fun writeQrCode(out: ByteArrayOutputStream, cmd: PrintCommand.QrCode) {
        val model = 50 // model 2
        val size = cmd.moduleSize.coerceIn(1, 16).toByte()
        val ec: Byte = when (cmd.errorCorrection) {
            QrErrorCorrection.L -> 48
            QrErrorCorrection.M -> 49
            QrErrorCorrection.Q -> 50
            QrErrorCorrection.H -> 51
        }
        // 1) Select model: GS ( k pL pH cn fn n1 n2  → 1D 28 6B 04 00 31 41 model 00
        out.write(byteArrayOf(GS, '('.code.toByte(), 'k'.code.toByte(), 4, 0, 49, 65, model.toByte(), 0))
        // 2) Module size: GS ( k pL pH cn fn n  → 1D 28 6B 03 00 31 43 n
        out.write(byteArrayOf(GS, '('.code.toByte(), 'k'.code.toByte(), 3, 0, 49, 67, size))
        // 3) Error correction: GS ( k pL pH cn fn n  → 1D 28 6B 03 00 31 45 n
        out.write(byteArrayOf(GS, '('.code.toByte(), 'k'.code.toByte(), 3, 0, 49, 69, ec))
        // 4) Store data: GS ( k pL pH cn fn m d1..dk
        val data = cmd.data.toByteArray(Charsets.UTF_8)
        val storeLen = data.size + 3
        val pL = (storeLen and 0xFF).toByte()
        val pH = ((storeLen ushr 8) and 0xFF).toByte()
        out.write(byteArrayOf(GS, '('.code.toByte(), 'k'.code.toByte(), pL, pH, 49, 80, 48))
        out.write(data)
        // 5) Print: GS ( k pL pH cn fn m  → 1D 28 6B 03 00 31 51 30
        out.write(byteArrayOf(GS, '('.code.toByte(), 'k'.code.toByte(), 3, 0, 49, 81, 48))
    }

    // ------------------------------------------------------------------ cut / drawer

    private fun writeCut(out: ByteArrayOutputStream, cmd: PrintCommand.Cut) {
        if (cmd.feedBeforeCut > 0) {
            out.write(byteArrayOf(ESC, 'd'.code.toByte(), cmd.feedBeforeCut.coerceIn(0, 255).toByte()))
        }
        // GS V m → 0 full, 1 partial. Function B (GS V 66 n) is also supported but m=0/1 works widest.
        out.write(byteArrayOf(GS, 'V'.code.toByte(), if (cmd.partial) 1 else 0))
    }

    private fun writeDrawerKick(out: ByteArrayOutputStream, pin: DrawerPin) {
        val m: Byte = if (pin == DrawerPin.PIN_2) 0 else 1
        // ESC p m t1 t2 — 50/250ms pulse defaults
        out.write(byteArrayOf(ESC, 'p'.code.toByte(), m, 25, 250.toByte()))
    }

    companion object {
        private const val ESC: Byte = 0x1B
        private const val GS: Byte = 0x1D
        private const val DLE: Byte = 0x10
        private const val EOT: Byte = 0x04
        private const val LF: Byte = 0x0A
        private val ESC_INIT = byteArrayOf(ESC, '@'.code.toByte())
    }
}
