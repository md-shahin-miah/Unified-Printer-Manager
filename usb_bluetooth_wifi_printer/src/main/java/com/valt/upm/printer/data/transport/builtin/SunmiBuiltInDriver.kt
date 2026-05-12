package com.valt.upm.printer.data.transport.builtin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.IBinder
import com.valt.upm.printer.domain.model.Alignment
import com.valt.upm.printer.domain.model.BarcodeSymbology
import com.valt.upm.printer.domain.model.HriPosition
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.model.PrinterStatus.TriState
import com.valt.upm.printer.domain.model.QrErrorCorrection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import woyou.aidlservice.jiuiv5.ICallback
import woyou.aidlservice.jiuiv5.IWoyouService
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Sunmi V1 / V2 / V2s / T2 / D2 built-in printer driver.
 *
 * Uses Sunmi's high-level AIDL methods (printText, printBitmap, printBarCode,
 * printQRCode, lineWrap, cutPaper, …) inside a buffer-mode transaction.
 *
 * Why not just send ESC/POS via `sendRAWData`?
 *  - Sunmi V1/V2 firmware varies wildly. Some builds silently drop raw byte
 *    streams entirely; others sanitise them and reject anything that isn't a
 *    very narrow ESC/POS subset.
 *  - Sunmi's high-level methods go through their tested print pipeline and are
 *    reliable across every firmware in the wild.
 *
 * Buffer mode: `enterPrinterBuffer(true)` → operations → `exitPrinterBuffer(true)`
 * batches all the calls into one print transaction and triggers the flush. The
 * `(commit=true)` argument is what actually fires the print engine — without it
 * the operations queue forever.
 */
internal class SunmiBuiltInDriver : BuiltInPrinterDriver {

    override val vendorName: String = "Sunmi"
    override val supportsNativeCommands: Boolean = true

    @Volatile private var service: IWoyouService? = null
    @Volatile private var connection: ServiceConnection? = null
    @Volatile private var boundContext: Context? = null

    private val noopCallback = object : ICallback.Stub() {
        override fun onRunResult(isSuccess: Boolean) = Unit
        override fun onReturnString(result: String?) = Unit
        override fun onRaiseException(code: Int, msg: String?) = Unit
        override fun onPrintResult(code: Int, msg: String?) = Unit
    }

    override val isOpen: Boolean get() = service != null

    override fun isAvailable(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(SUNMI_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    override suspend fun open(context: Context): Unit = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        bindAndAwait(appContext)
        runCatching { service?.printerInit(noopCallback) }
    }

    /**
     * Raw byte path — kept for `printer.sendRaw(bytes)` callers. Most app code
     * goes through [executeCommands] now.
     */
    override suspend fun write(bytes: ByteArray): Unit = withContext(Dispatchers.IO) {
        val s = service ?: error("Sunmi service not bound")
        runCatching { s.enterPrinterBuffer(true) }
        try {
            s.sendRAWData(bytes, noopCallback)
        } finally {
            runCatching { s.exitPrinterBuffer(true) }
        }
    }

    /**
     * High-level command path. Each [PrintCommand] maps to a Sunmi AIDL call.
     * Wrapped in a buffer-mode transaction so the whole receipt prints atomically.
     */
    override suspend fun executeCommands(commands: List<PrintCommand>, config: PrinterConfig): Unit = withContext(Dispatchers.IO) {
        val s = service ?: error("Sunmi service not bound")

        runCatching { s.enterPrinterBuffer(true) }
        try {
            var currentSize = BASE_FONT_SIZE
            runCatching { s.setFontSize(currentSize, noopCallback) }
            runCatching { s.setAlignment(ALIGN_LEFT, noopCallback) }

            for (cmd in commands) {
                when (cmd) {
                    is PrintCommand.Initialize -> {
                        s.printerInit(noopCallback)
                        currentSize = BASE_FONT_SIZE
                        s.setFontSize(currentSize, noopCallback)
                    }

                    is PrintCommand.Align -> s.setAlignment(alignmentCode(cmd.alignment), noopCallback)

                    is PrintCommand.Text -> {
                        // Map height multiplier → font size. Width multiplier and bold
                        // aren't directly settable through Sunmi's API, so we lean on
                        // font size + the fact that printText auto-feeds (no extra LF
                        // needed when followed by LineBreak — we just live with the
                        // slight spacing since printText always wraps).
                        val target = (BASE_FONT_SIZE * cmd.style.heightMultiplier.coerceAtLeast(1))
                            .coerceAtMost(MAX_FONT_SIZE)
                        if (target != currentSize) {
                            s.setFontSize(target, noopCallback)
                            currentSize = target
                        }
                        // `printOriginalText` does NOT auto-wrap; we control line
                        // breaks ourselves via PrintCommand.LineBreak / Feed. Falls
                        // back to printText on firmware that doesn't support it.
                        try {
                            s.printOriginalText(cmd.value, noopCallback)
                        } catch (_: Throwable) {
                            s.printText(cmd.value, noopCallback)
                        }
                    }

                    is PrintCommand.LineBreak -> s.lineWrap(1, noopCallback)

                    is PrintCommand.Feed -> s.lineWrap(cmd.lines.coerceAtLeast(0), noopCallback)

                    is PrintCommand.FeedDots -> {
                        // Sunmi has no dot-precision feed. Approximate using lineWrap
                        // (24 dots ≈ one line at base font size).
                        val lines = (cmd.dots / 24).coerceAtLeast(0)
                        if (lines > 0) s.lineWrap(lines, noopCallback)
                    }

                    is PrintCommand.Image -> {
                        val target = if (cmd.scaleToWidth) config.paperWidth.dotsPerLine else cmd.bitmap.width
                        val bmp = scaleBitmap(cmd.bitmap, target)
                        s.printBitmap(bmp, noopCallback)
                    }

                    is PrintCommand.Barcode1D -> {
                        s.printBarCode(
                            cmd.data,
                            barcodeSymbologyCode(cmd.symbology),
                            cmd.heightDots.coerceIn(1, 255),
                            cmd.moduleWidth.coerceIn(2, 6),
                            hriPositionCode(cmd.hriPosition),
                            noopCallback
                        )
                        s.lineWrap(1, noopCallback)
                    }

                    is PrintCommand.QrCode -> {
                        s.printQRCode(
                            cmd.data,
                            cmd.moduleSize.coerceIn(1, 16),
                            qrErrorCorrectionCode(cmd.errorCorrection),
                            noopCallback
                        )
                        s.lineWrap(1, noopCallback)
                    }

                    is PrintCommand.Raw -> s.sendRAWData(cmd.bytes, noopCallback)

                    is PrintCommand.Cut -> {
                        if (cmd.feedBeforeCut > 0) s.lineWrap(cmd.feedBeforeCut, noopCallback)
                        // Many V1 / D2 units have no cutter. Swallow the error so the
                        // rest of the receipt still prints.
                        runCatching { s.cutPaper(noopCallback) }
                    }

                    is PrintCommand.OpenCashDrawer -> runCatching { s.openDrawer(noopCallback) }
                }
            }
        } finally {
            // Commit the transaction — this is what actually triggers the print head.
            runCatching { s.exitPrinterBuffer(true) }
        }
    }

    override suspend fun status(): PrinterStatus = withContext(Dispatchers.IO) {
        val s = service ?: return@withContext PrinterStatus(reachable = false)
        try {
            val state = s.updatePrinterState()
            val online = when (state) {
                3, 505 -> TriState.NO
                else -> TriState.YES
            }
            val reachable = online != TriState.NO
            PrinterStatus(
                reachable = reachable,
                online = online,
                paperPresent = when (state) {
                    4 -> TriState.NO
                    1, 2, 5, 6, 7 -> TriState.YES
                    else -> TriState.UNKNOWN
                },
                coverClosed = when (state) {
                    6 -> TriState.NO
                    1, 2, 4, 5, 7 -> TriState.YES
                    else -> TriState.UNKNOWN
                },
                cutterOk = when (state) {
                    7 -> TriState.NO
                    1, 2, 4, 5, 6 -> TriState.YES
                    else -> TriState.UNKNOWN
                },
                overheated = when (state) {
                    5 -> TriState.YES
                    1, 2, 4, 6, 7 -> TriState.NO
                    else -> TriState.UNKNOWN
                },
                voltageOk = TriState.UNKNOWN,
                rawAsbBytes = byteArrayOf(
                    ((state ushr 24) and 0xFF).toByte(),
                    ((state ushr 16) and 0xFF).toByte(),
                    ((state ushr 8) and 0xFF).toByte(),
                    (state and 0xFF).toByte()
                )
            )
        } catch (_: Throwable) {
            PrinterStatus(reachable = isOpen)
        }
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        val ctx = boundContext
        val sc = connection
        if (ctx != null && sc != null) {
            runCatching { ctx.unbindService(sc) }
        }
        service = null
        connection = null
        boundContext = null
    }

    // -------------------------------------------------------------- bind

    private suspend fun bindAndAwait(appContext: Context) = suspendCancellableCoroutine<Unit> { cont ->
        val intent = Intent(SUNMI_SERVICE_ACTION).apply { setPackage(SUNMI_PACKAGE) }
        val sc = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                service = IWoyouService.Stub.asInterface(binder)
                if (cont.isActive) cont.resume(Unit)
            }
            override fun onServiceDisconnected(name: ComponentName) {
                service = null
            }
        }
        connection = sc
        boundContext = appContext
        val bound = try {
            appContext.bindService(intent, sc, Context.BIND_AUTO_CREATE)
        } catch (t: Throwable) {
            connection = null; boundContext = null
            cont.resumeWithException(IllegalStateException("bindService threw: ${t.message}", t))
            return@suspendCancellableCoroutine
        }
        if (!bound) {
            connection = null; boundContext = null
            cont.resumeWithException(IllegalStateException("Failed to bind Sunmi printer service"))
        }
        cont.invokeOnCancellation {
            runCatching { appContext.unbindService(sc) }
        }
    }

    // -------------------------------------------------------------- helpers

    private fun scaleBitmap(bitmap: Bitmap, targetWidth: Int): Bitmap {
        if (bitmap.width == targetWidth) return bitmap
        val ratio = targetWidth.toFloat() / bitmap.width
        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun alignmentCode(a: Alignment): Int = when (a) {
        Alignment.LEFT -> ALIGN_LEFT
        Alignment.CENTER -> ALIGN_CENTER
        Alignment.RIGHT -> ALIGN_RIGHT
    }

    private fun barcodeSymbologyCode(b: BarcodeSymbology): Int = when (b) {
        BarcodeSymbology.UPC_A -> 0
        BarcodeSymbology.UPC_E -> 1
        BarcodeSymbology.EAN13 -> 2
        BarcodeSymbology.EAN8 -> 3
        BarcodeSymbology.CODE39 -> 4
        BarcodeSymbology.ITF -> 5
        BarcodeSymbology.CODABAR -> 6
        BarcodeSymbology.CODE93 -> 7
        BarcodeSymbology.CODE128 -> 8
    }

    private fun hriPositionCode(h: HriPosition): Int = when (h) {
        HriPosition.NONE -> 0
        HriPosition.ABOVE -> 1
        HriPosition.BELOW -> 2
        HriPosition.BOTH -> 3
    }

    private fun qrErrorCorrectionCode(q: QrErrorCorrection): Int = when (q) {
        QrErrorCorrection.L -> 0
        QrErrorCorrection.M -> 1
        QrErrorCorrection.Q -> 2
        QrErrorCorrection.H -> 3
    }

    companion object {
        private const val SUNMI_PACKAGE = "woyou.aidlservice.jiuiv5"
        private const val SUNMI_SERVICE_ACTION = "woyou.aidlservice.jiuiv5.IWoyouService"

        private const val ALIGN_LEFT = 0
        private const val ALIGN_CENTER = 1
        private const val ALIGN_RIGHT = 2

        private const val BASE_FONT_SIZE = 24f
        private const val MAX_FONT_SIZE = 72f
    }
}
