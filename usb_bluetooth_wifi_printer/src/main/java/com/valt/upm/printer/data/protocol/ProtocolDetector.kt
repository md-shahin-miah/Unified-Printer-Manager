package com.valt.upm.printer.data.protocol

import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.Protocol

/**
 * Resolves [Protocol.AUTO] to a concrete protocol based on signals available at
 * connect time:
 *  - USB vendor ID (most reliable)
 *  - Device name patterns (the only signal Bluetooth gives us)
 *
 * Returns [Protocol.ESC_POS] as the safe default. ~95% of receipt printers
 * worldwide accept ESC/POS, so this default rarely surprises.
 *
 * Detection rules are kept in [ProtocolDetector.rules] and can be extended by
 * consumers at startup, e.g.
 *
 * ```
 * ProtocolDetector.rules.add(0) { d ->
 *     if (d.name.startsWith("MY-PRINTER-")) Protocol.TSPL else null
 * }
 * ```
 */
object ProtocolDetector {

    fun interface Rule {
        /** Return a protocol if this rule matches, or null to defer to the next rule. */
        fun match(device: PrinterDevice): Protocol?
    }

    /** Mutable so consumers can inject custom rules. Earlier rules win. */
    val rules: MutableList<Rule> = mutableListOf(
        Rule(::builtInRule),
        Rule(::nameBasedRule),
        Rule(::usbVendorRule)
    )

    // Built-in printers (Sunmi, iMin, …) all use ESC/POS bytes internally.
    private fun builtInRule(device: PrinterDevice): Protocol? =
        if (device.connectionType == ConnectionType.BUILT_IN) Protocol.ESC_POS else null

    fun detect(device: PrinterDevice): Protocol {
        for (rule in rules) {
            rule.match(device)?.let { return it }
        }
        return Protocol.ESC_POS
    }

    // -------------------------------------------------------------- name patterns

    private fun nameBasedRule(device: PrinterDevice): Protocol? {
        val n = device.name.uppercase()
        return when {
            "ZPL" in n -> Protocol.ZPL
            "CPCL" in n -> Protocol.CPCL
            "TSPL" in n -> Protocol.TSPL
            "ZEBRA" in n -> {
                // Mobile Zebras (ZQ / iMZ / QLn series) speak CPCL.
                if (n.startsWith("ZQ") || n.startsWith("IMZ") || n.startsWith("QLN")) Protocol.CPCL
                else Protocol.ZPL
            }
            n.startsWith("TSC") || "TTP-" in n -> Protocol.TSPL
            n.startsWith("ARGOX") -> Protocol.TSPL
            n.startsWith("GODEX") || n.startsWith("DT4") -> Protocol.TSPL
            // Common ESC/POS receipt-printer name prefixes
            n.startsWith("EPSON") -> Protocol.ESC_POS
            n.startsWith("STAR") -> Protocol.ESC_POS
            n.startsWith("BIXOLON") -> Protocol.ESC_POS
            n.startsWith("XPRINTER") -> Protocol.ESC_POS
            n.startsWith("MUNBYN") -> Protocol.ESC_POS
            n.startsWith("RPP") -> Protocol.ESC_POS // generic Bluetooth POS
            n.startsWith("BLUETOOTH PRINTER") -> Protocol.ESC_POS
            else -> null
        }
    }

    // -------------------------------------------------------------- USB vendor IDs

    private fun usbVendorRule(device: PrinterDevice): Protocol? {
        if (device.connectionType != ConnectionType.USB) return null
        val vid = device.extras["vendorId"]?.toIntOrNull() ?: return null
        return when (vid) {
            0x0A5F -> Protocol.ZPL          // Zebra Technologies
            0x1659 -> Protocol.TSPL         // TSC Auto ID
            0x1A86 -> null                  // QinHeng CH340 — could be anything, defer
            0x067B -> null                  // Prolific USB-Serial — defer
            // Everything else with a known printer VID → ESC/POS
            in PrinterVendorIds.ESC_POS -> Protocol.ESC_POS
            else -> null
        }
    }
}

/**
 * Curated lists of USB Vendor IDs that ship printers. Used both for protocol
 * detection and for filtering [com.valt.upm.printer.data.discovery.UsbDiscoveryService]
 * down to printer-like devices.
 *
 * Mutable so applications can register additional vendors without forking the library.
 */
object PrinterVendorIds {
    /** Vendors whose products universally speak ESC/POS. */
    val ESC_POS: MutableSet<Int> = mutableSetOf(
        0x04B8, // Seiko Epson
        0x0519, // Star Micronics
        0x04F9, // Brother
        0x1504, // Bixolon
        0x154F, // SNBC / Beiyang
        0x0DD4, // Custom S.p.A.
        0x0FE6, // ICS Advent (generic POS)
        0x0416, // WinChipHead
        0x28E9, // Generic Chinese (GD32)
        0x0483, // STMicroelectronics — common in cheap thermals
        0x1CBE, // Luminary / Stellaris
        0x1FC9, // NXP
        0x0828, // Generic POS hardware
        0x056E, // Elecom
        0x076A, // Mustek
        0x20D1, // Rongta / generic
        0x6868  // Generic Bluetooth/USB combo
    )

    /** Vendors that primarily ship label printers (ZPL/CPCL/TSPL). */
    val LABEL: MutableSet<Int> = mutableSetOf(
        0x0A5F, // Zebra
        0x1659, // TSC
        0x0EB8, // Argox
        0x18C5, // Godex
        0x1664  // Datamax-O'Neil
    )

    /** USB-serial bridges that *might* be a printer; require name corroboration. */
    val USB_SERIAL_BRIDGES: MutableSet<Int> = mutableSetOf(
        0x1A86, // QinHeng CH340 / CH341
        0x0403, // FTDI
        0x067B, // Prolific PL2303
        0x10C4  // Silicon Labs CP210x
    )

    fun isKnownPrinterVendor(vid: Int): Boolean =
        vid in ESC_POS || vid in LABEL || vid in USB_SERIAL_BRIDGES
}
