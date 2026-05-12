package com.valt.upm.printer.domain.protocol

import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig

/**
 * Translates [PrintCommand]s into wire bytes for a specific printer language.
 * Stateless and thread-safe — a single instance can encode for many connections.
 */
interface CommandEncoder {
    fun encode(commands: List<PrintCommand>, config: PrinterConfig): ByteArray

    /**
     * Bytes that, when written, request the printer's real-time status.
     * Implementations return an empty array if the protocol has no such command.
     */
    fun statusQueryBytes(): ByteArray
}
