package com.valt.upm.printer.data.transport

import android.bluetooth.BluetoothManager
import android.content.Context
import android.hardware.usb.UsbManager
import com.valt.upm.printer.data.transport.builtin.BuiltInPrinterRegistry
import com.valt.upm.printer.domain.model.ConnectionParams
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.transport.PrinterTransport

internal class TransportFactory(private val context: Context) {

    fun create(device: PrinterDevice, params: ConnectionParams): PrinterTransport {
        return when (device.connectionType) {
            ConnectionType.TCP -> TcpPrinterTransport(device, params)
            ConnectionType.BLUETOOTH_CLASSIC -> {
                val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
                    ?: error("Bluetooth adapter unavailable")
                BluetoothClassicPrinterTransport(device, adapter, params)
            }
            ConnectionType.BLUETOOTH_LE -> {
                val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
                    ?: error("Bluetooth adapter unavailable")
                BlePrinterTransport(device, context, adapter, params)
            }
            ConnectionType.USB -> {
                val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
                val usbDevice = manager.deviceList[device.address]
                    ?: error("USB device ${device.address} not attached")
                UsbPrinterTransport(device, context, usbDevice, params)
            }
            ConnectionType.BUILT_IN -> {
                val driver = BuiltInPrinterRegistry.driverFor(context, device.address)
                    ?: error("No built-in printer driver matches '${device.address}' on this device")
                BuiltInPrinterTransport(device, driver, context)
            }
        }
    }
}
