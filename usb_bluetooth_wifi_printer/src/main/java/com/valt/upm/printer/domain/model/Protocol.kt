package com.valt.upm.printer.domain.model

/**
 * Wire protocol the printer expects.
 *
 * In practice consumers should leave this at [AUTO] — the library inspects the
 * connected device (USB vendor ID, Bluetooth name patterns, transport type) and
 * picks the right dialect on its own.
 *
 * Override explicitly only if you know the printer's protocol or you're driving
 * a proprietary device through [RAW].
 */
enum class Protocol {
    /** Detect on connect — falls back to [ESC_POS] when no other signal matches. */
    AUTO,
    /** Epson-style; covers the vast majority of receipt printers worldwide. */
    ESC_POS,
    /** Zebra Mobile Printer Language. */
    CPCL,
    /** Zebra Programming Language. */
    ZPL,
    /** TSC / Godex / Argox label printers. */
    TSPL,
    /**
     * Pass-through. The caller exclusively sends pre-built [PrintCommand.Raw]
     * payloads and the library injects no control sequences.
     */
    RAW
}
