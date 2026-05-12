package com.valt.upm.printer.data.transport.builtin

import android.content.Context
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterStatus

/**
 * Pluggable driver for an integrated thermal printer (Sunmi, iMin, PAX, Telpo, …).
 *
 * Each vendor exposes a different AIDL service but converges on the same conceptual
 * surface: bind, send bytes, read status, unbind. Implementations live behind this
 * interface so [BuiltInPrinterTransport] doesn't have to know about the specifics.
 *
 * Drivers are stateless w.r.t. the [BuiltInPrinterRegistry]; one instance is created
 * per connection by the registry. Implementations should be safe to call from a
 * single coroutine — the manager-level mutex serialises access.
 */
interface BuiltInPrinterDriver {

    /** Display name shown to the user (e.g. "Sunmi"). */
    val vendorName: String

    val isOpen: Boolean

    /** True if this device appears to have the vendor's service installed. */
    fun isAvailable(context: Context): Boolean

    suspend fun open(context: Context)

    /** Most vendors accept raw ESC/POS bytes via a `sendRAWData`-style call. */
    suspend fun write(bytes: ByteArray)

    suspend fun status(): PrinterStatus

    suspend fun close()

    /**
     * When true, the transport calls [executeCommands] instead of encoding to
     * ESC/POS bytes and calling [write]. Use the vendor's native API for the
     * widest firmware compatibility.
     */
    val supportsNativeCommands: Boolean get() = false

    /**
     * Native command pipeline. Default falls back to [write] with ESC/POS bytes
     * for drivers that haven't opted into the native path. Implementations that
     * set [supportsNativeCommands] = true should map each [PrintCommand] to the
     * appropriate vendor SDK call.
     */
    suspend fun executeCommands(commands: List<PrintCommand>, config: PrinterConfig) {
        throw UnsupportedOperationException("Driver $vendorName has no native command path")
    }
}
