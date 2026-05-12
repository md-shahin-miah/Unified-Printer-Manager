package com.valt.upm.printer.data.discovery

import android.content.Context
import com.valt.upm.printer.domain.discovery.DiscoveryService
import com.valt.upm.printer.domain.model.ConnectionType

internal class DiscoveryFactory(private val context: Context) {
    fun get(type: ConnectionType): DiscoveryService = when (type) {
        ConnectionType.BLUETOOTH_CLASSIC -> BluetoothClassicDiscoveryService(context)
        ConnectionType.BLUETOOTH_LE -> BleDiscoveryService(context)
        ConnectionType.USB -> UsbDiscoveryService(context)
        ConnectionType.TCP -> TcpDiscoveryService()
        ConnectionType.BUILT_IN -> BuiltInDiscoveryService(context)
    }
}
