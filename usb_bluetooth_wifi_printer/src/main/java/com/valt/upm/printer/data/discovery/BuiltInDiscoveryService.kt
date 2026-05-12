package com.valt.upm.printer.data.discovery

import android.content.Context
import com.valt.upm.printer.data.transport.builtin.BuiltInPrinterRegistry
import com.valt.upm.printer.domain.discovery.DiscoveryService
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Emits one [PrinterDevice] per OEM driver that recognises the current device.
 * In 99% of cases this yields zero or one device — Sunmi terminals don't usually
 * also have an iMin service installed.
 */
internal class BuiltInDiscoveryService(private val context: Context) : DiscoveryService {

    override val type: ConnectionType = ConnectionType.BUILT_IN

    override suspend fun known(): List<PrinterDevice> = withContext(Dispatchers.IO) {
        BuiltInPrinterRegistry.availableDrivers(context).map { it.toPrinterDevice() }
    }

    override fun discover(timeoutMs: Long): Flow<PrinterDevice> = flow {
        BuiltInPrinterRegistry.availableDrivers(context).forEach { emit(it.toPrinterDevice()) }
    }.flowOn(Dispatchers.IO)

    private fun com.valt.upm.printer.data.transport.builtin.BuiltInPrinterDriver.toPrinterDevice(): PrinterDevice =
        PrinterDevice(
            id = "builtin:${vendorName.lowercase()}",
            name = "$vendorName built-in printer",
            connectionType = ConnectionType.BUILT_IN,
            address = vendorName,
            extras = mapOf("vendor" to vendorName)
        )
}
