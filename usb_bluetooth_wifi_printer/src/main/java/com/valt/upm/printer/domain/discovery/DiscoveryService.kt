package com.valt.upm.printer.domain.discovery

import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import kotlinx.coroutines.flow.Flow

/**
 * Stream-based discovery for a single connection type. Implementations emit each
 * device as they are found and complete when the underlying scan ends. Cancelling
 * collection MUST tear down the native scan (BroadcastReceiver, BLE scanner, ...).
 */
interface DiscoveryService {
    val type: ConnectionType

    fun discover(timeoutMs: Long = 10_000L): Flow<PrinterDevice>

    /** Synchronously list devices already known (paired BT devices, attached USB, etc.). */
    suspend fun known(): List<PrinterDevice>
}
