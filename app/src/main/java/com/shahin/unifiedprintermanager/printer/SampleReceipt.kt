package com.shahin.unifiedprintermanager.printer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.valt.upm.printer.domain.model.Alignment
import com.valt.upm.printer.domain.model.BarcodeSymbology
import com.valt.upm.printer.domain.model.PaperWidth
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.TextStyle

/**
 * Test receipts — one variant per transport so the operator can tell at a glance
 * which screen produced a given printout. Each receipt exercises every PrintCommand
 * variant (text, bitmap, barcode, QR, alignment, cut, drawer kick is optional).
 */
object SampleReceipt {

    /** Coffee-shop style receipt — used by the Bluetooth screen. */
    fun bluetooth(paperWidth: PaperWidth): List<PrintCommand> = build(
        paperWidth = paperWidth,
        transport = "BLUETOOTH",
        title = "Cafe Bluetooth",
        items = listOf(
            "Espresso" to "2.50",
            "Croissant" to "2.20",
            "Tip" to "1.00"
        ),
        totalLabel = "TOTAL",
        totalValue = "5.70",
        barcodeData = "BT-20260511-001",
        qrPayload = "https://example.com/order/bt-001",
        footer = "Sent via Bluetooth SPP / GATT"
    )

    /** Invoice style — USB printers are usually desk-bound, so a tidy invoice fits. */
    fun usb(paperWidth: PaperWidth): List<PrintCommand> = build(
        paperWidth = paperWidth,
        transport = "USB",
        title = "Invoice #00427",
        items = listOf(
            "USB cable A-B" to "12.00",
            "Thermal roll" to "4.50",
            "Wall mount" to "9.95",
            "Tax (10%)" to "2.65"
        ),
        totalLabel = "AMOUNT DUE",
        totalValue = "29.10",
        barcodeData = "INV-2026-00427",
        qrPayload = "https://example.com/invoice/00427",
        footer = "Sent via USB Bulk Endpoint"
    )

    /** Compact retail-style receipt — used by the built-in printer screen. */
    fun builtIn(paperWidth: PaperWidth, vendor: String = "Built-in"): List<PrintCommand> = build(
        paperWidth = paperWidth,
        transport = "$vendor BUILT-IN",
        title = "On-device Test",
        items = listOf(
            "Print job #1" to "OK",
            "Self check" to "PASS",
            "Vendor SDK" to vendor
        ),
        totalLabel = "STATUS",
        totalValue = "READY",
        barcodeData = "BUILTIN-${vendor.uppercase()}",
        qrPayload = "https://example.com/builtin/${vendor.lowercase()}",
        footer = "Sent via $vendor AIDL service"
    )

    /** Warehouse pick-list — Wi-Fi printers are common on shop floors. */
    fun wifi(paperWidth: PaperWidth): List<PrintCommand> = build(
        paperWidth = paperWidth,
        transport = "WI-FI / LAN",
        title = "Pick List #88",
        items = listOf(
            "SKU-A101 x 2" to "Aisle 3",
            "SKU-B202 x 1" to "Aisle 7",
            "SKU-C303 x 5" to "Cold"
        ),
        totalLabel = "PICKER",
        totalValue = "M. Garcia",
        barcodeData = "WH-PICK-088",
        qrPayload = "https://example.com/pick/88",
        footer = "Sent via TCP port 9100"
    )

    // -------------------------------------------------------------- internals

    private fun build(
        paperWidth: PaperWidth,
        transport: String,
        title: String,
        items: List<Pair<String, String>>,
        totalLabel: String,
        totalValue: String,
        barcodeData: String,
        qrPayload: String,
        footer: String
    ): List<PrintCommand> {
        val is58 = paperWidth == PaperWidth.MM_58
        val cols = if (is58) 32 else 48
        val logo = generateLogoBitmap(paperWidth.dotsPerLine)

        // Pick the largest width multiplier (1 or 2) that still fits the banner
        // text inside the printable area. 58 mm paper at 32 cols can't hold the
        // longer transport names at 2×; auto-shrink to 1× when needed.
        val bannerText = "[ $transport TEST ]"
        val bannerWidthMult = fitMultiplier(bannerText.length, cols, maxMult = 2)
        val bannerHeightMult = if (is58) 2 else 2  // height fits either way

        // Total line: bold + 2× height on 80 mm, plain bold on 58 mm (no headroom).
        val totalHeightMult = if (is58) 1 else 2

        // Barcode / QR sizes scale with paper to keep them roughly the same physical size.
        val barcodeHeight = if (is58) 70 else 100
        val qrModule = if (is58) 5 else 7

        return buildList {
            add(PrintCommand.Initialize)
            add(PrintCommand.Align(Alignment.CENTER))
            add(PrintCommand.Image(logo, scaleToWidth = true, dither = true))
            add(PrintCommand.LineBreak)
            add(
                PrintCommand.Text(
                    bannerText,
                    TextStyle(
                        bold = true,
                        widthMultiplier = bannerWidthMult,
                        heightMultiplier = bannerHeightMult
                    )
                )
            )
            add(PrintCommand.LineBreak)
            add(PrintCommand.Text(title, TextStyle(bold = true)))
            add(PrintCommand.LineBreak)
            add(PrintCommand.Text("Paper: ${paperWidth.millimeters} mm · ${paperWidth.dotsPerLine} dots"))
            add(PrintCommand.LineBreak)
            add(PrintCommand.Text("-".repeat(cols)))
            add(PrintCommand.LineBreak)
            add(PrintCommand.Align(Alignment.LEFT))
            for ((name, value) in items) {
                add(PrintCommand.Text(twoCol(name, value, cols)))
                add(PrintCommand.LineBreak)
            }
            add(PrintCommand.Text("-".repeat(cols)))
            add(PrintCommand.LineBreak)
            add(
                PrintCommand.Text(
                    twoCol(totalLabel, totalValue, cols),
                    TextStyle(bold = true, heightMultiplier = totalHeightMult)
                )
            )
            add(PrintCommand.LineBreak)
            add(PrintCommand.Feed(1))
            add(PrintCommand.Align(Alignment.CENTER))
            add(PrintCommand.Barcode1D(barcodeData, BarcodeSymbology.CODE128, heightDots = barcodeHeight))
            add(PrintCommand.Feed(1))
            add(PrintCommand.QrCode(qrPayload, moduleSize = qrModule))
            add(PrintCommand.Feed(1))
            add(PrintCommand.Text(footer))
            add(PrintCommand.Feed(3))
            add(PrintCommand.Cut(partial = true))
        }
    }

    /** Largest multiplier in `1..maxMult` such that `textLen * m <= cols`. */
    private fun fitMultiplier(textLen: Int, cols: Int, maxMult: Int): Int {
        for (m in maxMult downTo 1) {
            if (textLen * m <= cols) return m
        }
        return 1
    }

    private fun twoCol(left: String, right: String, width: Int): String {
        val pad = (width - left.length - right.length).coerceAtLeast(1)
        return left + " ".repeat(pad) + right
    }

    private fun generateLogoBitmap(widthDots: Int): Bitmap {
        val w = (widthDots * 0.6f).toInt().coerceAtLeast(80)
        val h = 80
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp).apply { drawColor(Color.WHITE) }
        val paint = Paint().apply {
            isAntiAlias = true
            color = Color.BLACK
            textSize = 40f
            isFakeBoldText = true
        }
        val text = "UPM"
        val tw = paint.measureText(text)
        canvas.drawText(text, (w - tw) / 2f, 56f, paint)
        return bmp
    }
}
