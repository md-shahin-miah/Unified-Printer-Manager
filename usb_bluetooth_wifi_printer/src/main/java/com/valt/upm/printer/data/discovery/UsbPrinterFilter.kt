package com.valt.upm.printer.data.discovery

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import com.valt.upm.printer.data.protocol.PrinterVendorIds

/**
 * Decides whether an attached [UsbDevice] should appear in the printer discovery
 * list. Default rules:
 *
 *  1. Device or any interface declares the USB Printer class (`0x07`) → include.
 *  2. Vendor-specific interface (`0xFF`) with a bulk OUT endpoint AND the device's
 *     vendor ID is on the known-printer list → include.
 *  3. CDC Data interface (`0x0A`) on a known USB-serial bridge VID → include
 *     (cheap thermals often present as USB-serial).
 *  4. Anything else → exclude (mice, keyboards, hubs, webcams, mass storage…).
 *
 * Toggle [strict] to `false` if you want to bypass filtering entirely (every
 * device with at least one bulk OUT endpoint will be listed). Useful when
 * adding support for an obscure printer that doesn't match any rule yet — once
 * its VID is known, append it to [PrinterVendorIds.ESC_POS] etc. and restore strict.
 */
object UsbPrinterFilter {

    @Volatile var strict: Boolean = true

    private const val USB_CLASS_CDC_DATA = 10

    fun isLikelyPrinter(device: UsbDevice): Boolean {
        // Rule 1: declared printer class on the device itself.
        if (device.deviceClass == UsbConstants.USB_CLASS_PRINTER) return true

        var hasPrinterIface = false
        var hasVendorSpecBulkOut = false
        var hasCdcData = false

        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            val ifaceHasBulkOut = (0 until iface.endpointCount).any { j ->
                val ep = iface.getEndpoint(j)
                ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK && ep.direction == UsbConstants.USB_DIR_OUT
            }
            when (iface.interfaceClass) {
                UsbConstants.USB_CLASS_PRINTER -> hasPrinterIface = true
                UsbConstants.USB_CLASS_VENDOR_SPEC -> if (ifaceHasBulkOut) hasVendorSpecBulkOut = true
                USB_CLASS_CDC_DATA -> hasCdcData = true
            }
        }

        if (hasPrinterIface) return true
        if (!strict) return hasVendorSpecBulkOut || hasCdcData

        if (hasVendorSpecBulkOut && PrinterVendorIds.isKnownPrinterVendor(device.vendorId)) return true
        if (hasCdcData && device.vendorId in PrinterVendorIds.USB_SERIAL_BRIDGES) return true
        return false
    }
}
