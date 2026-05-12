package com.valt.upm.printer.data.discovery

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import com.valt.upm.printer.domain.discovery.DiscoveryService
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * USB has no asynchronous scan — devices are either attached or not. `discover` emits
 * the current set (filtered to printers via [UsbPrinterFilter]) and completes.
 *
 * Callers wanting live attach events should observe `ACTION_USB_DEVICE_ATTACHED`
 * in their own broadcast receiver; the library intentionally avoids a hidden one.
 */
internal class UsbDiscoveryService(private val context: Context) : DiscoveryService {

    override val type: ConnectionType = ConnectionType.USB

    override suspend fun known(): List<PrinterDevice> = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        manager.deviceList.values
            .filter { UsbPrinterFilter.isLikelyPrinter(it) }
            .map { it.toPrinterDevice() }
    }

    override fun discover(timeoutMs: Long): Flow<PrinterDevice> = flow {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        manager.deviceList.values
            .filter { UsbPrinterFilter.isLikelyPrinter(it) }
            .forEach { emit(it.toPrinterDevice()) }
    }.flowOn(Dispatchers.IO)

    private fun UsbDevice.toPrinterDevice(): PrinterDevice {
        val displayName = buildString {
            append(productName ?: "USB Printer")
            append(" (")
            append("%04X".format(vendorId))
            append(':')
            append("%04X".format(productId))
            append(')')
        }
        return PrinterDevice(
            id = deviceName,
            name = displayName,
            connectionType = ConnectionType.USB,
            address = deviceName,
            extras = mapOf(
                "vendorId" to vendorId.toString(),
                "productId" to productId.toString(),
                "deviceClass" to deviceClass.toString(),
                "productName" to (productName ?: ""),
                "manufacturer" to (manufacturerName ?: ""),
                "interfaceClasses" to interfaceClassesString(),
                "usbClass" to deviceClass.usbClassName()
            )
        )
    }

    private fun UsbDevice.interfaceClassesString(): String =
        (0 until interfaceCount).joinToString(",") { getInterface(it).interfaceClass.toString() }

    private fun Int.usbClassName(): String = when (this) {
        UsbConstants.USB_CLASS_PRINTER -> "Printer"
        UsbConstants.USB_CLASS_VENDOR_SPEC -> "Vendor"
        UsbConstants.USB_CLASS_PER_INTERFACE -> "Per-Interface"
        10 -> "CDC-Data"
        else -> "USB-$this"
    }
}
