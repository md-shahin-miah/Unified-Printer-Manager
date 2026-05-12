package com.valt.upm.printer.data.protocol

import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.protocol.CommandEncoder

/**
 * Passes everything through unchanged — only [PrintCommand.Raw] is honoured.
 * Use when targeting a printer language the library does not natively support.
 */
internal class RawEncoder : CommandEncoder {
    override fun encode(commands: List<PrintCommand>, config: PrinterConfig): ByteArray {
        val total = commands.sumOf { (it as? PrintCommand.Raw)?.bytes?.size ?: 0 }
        val out = ByteArray(total)
        var i = 0
        for (cmd in commands) {
            if (cmd is PrintCommand.Raw) {
                System.arraycopy(cmd.bytes, 0, out, i, cmd.bytes.size)
                i += cmd.bytes.size
            }
        }
        return out
    }

    override fun statusQueryBytes(): ByteArray = ByteArray(0)
}
