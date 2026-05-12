package com.valt.upm.printer.domain.model

/**
 * A discovered or user-provided printer target.
 *
 * [id] is a stable identifier within its [connectionType]:
 *  - Bluetooth: MAC address ("AA:BB:CC:DD:EE:FF")
 *  - USB: device name (UsbDevice#getDeviceName)
 *  - TCP: "host:port"
 */
data class PrinterDevice(
    val id: String,
    val name: String,
    val connectionType: ConnectionType,
    val address: String = id,
    val rssi: Int? = null,
    val isPaired: Boolean = false,
    val extras: Map<String, String> = emptyMap()
)
