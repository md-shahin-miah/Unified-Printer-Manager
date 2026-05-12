package com.valt.upm.printer.data.transport.builtin

import android.content.Context

/**
 * Registry of known built-in printer drivers. Order matters when a device hosts
 * more than one vendor service (rare in practice) — earlier entries win.
 *
 * Consumers can register additional vendors at startup:
 *
 * ```
 * BuiltInPrinterRegistry.drivers.add(0, MyVendorDriver())
 * ```
 */
object BuiltInPrinterRegistry {

    /** Mutable so apps can inject custom OEM drivers without forking the library. */
    val drivers: MutableList<BuiltInPrinterDriver> = mutableListOf(
        SunmiBuiltInDriver()
    )

    internal fun availableDrivers(context: Context): List<BuiltInPrinterDriver> =
        drivers.filter { it.isAvailable(context) }

    internal fun driverFor(context: Context, vendorAddress: String): BuiltInPrinterDriver? =
        availableDrivers(context).firstOrNull { it.vendorName.equals(vendorAddress, ignoreCase = true) }
}
