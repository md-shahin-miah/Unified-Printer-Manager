package com.valt.upm.printer.domain.model

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Per-connection runtime configuration. Independent of the device identity so the
 * same [PrinterDevice] can be used with different paper widths or protocols.
 */
data class PrinterConfig(
    val paperWidth: PaperWidth = PaperWidth.MM_80,
    /**
     * Defaults to [Protocol.AUTO] — the library detects the printer's dialect from
     * the device metadata at connect time and stores the resolved value back into
     * the active config. Override only when you know better.
     */
    val protocol: Protocol = Protocol.AUTO,
    /**
     * Charset used to encode [PrintCommand.Text] payloads. Common values:
     *  - GBK / GB18030 for Chinese
     *  - Shift_JIS for Japanese
     *  - CP437 / CP858 for Western Europe
     *  - UTF-8 for modern printers that explicitly support it
     */
    val charset: Charset = StandardCharsets.UTF_8,
    val connectionParams: ConnectionParams = ConnectionParams(),
    /** Chunk size for transports that prefer small writes (BLE especially). */
    val writeChunkSize: Int = 512,
    /** Delay between chunks for cheap printers that drop bytes when fed too fast. */
    val interChunkDelayMs: Long = 0L
)
