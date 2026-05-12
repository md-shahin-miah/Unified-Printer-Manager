package com.valt.upm.printer.data.transport

import android.content.Context
import com.valt.upm.printer.data.transport.builtin.BuiltInPrinterDriver
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.transport.PrinterTransport

/**
 * [PrinterTransport] backed by an in-device thermal printer driver.
 *
 * Forwards both the byte path ([write]) and the native command path
 * ([executeCommands]) to the driver, so a vendor SDK that exposes high-level
 * methods can use them directly instead of having to translate ESC/POS bytes.
 */
internal class BuiltInPrinterTransport(
    override val device: PrinterDevice,
    private val driver: BuiltInPrinterDriver,
    private val context: Context
) : PrinterTransport {

    override val type: ConnectionType = ConnectionType.BUILT_IN

    override val isOpen: Boolean get() = driver.isOpen

    override val supportsNativeCommands: Boolean get() = driver.supportsNativeCommands

    override suspend fun open() = driver.open(context)

    override suspend fun write(bytes: ByteArray, chunkSize: Int, interChunkDelayMs: Long) {
        driver.write(bytes)
    }

    override suspend fun read(maxBytes: Int, timeoutMs: Long): ByteArray = ByteArray(0)

    override suspend fun probeStatus(): PrinterStatus = driver.status()

    override suspend fun close() = driver.close()

    override suspend fun executeCommands(commands: List<PrintCommand>, config: PrinterConfig) {
        driver.executeCommands(commands, config)
    }
}
