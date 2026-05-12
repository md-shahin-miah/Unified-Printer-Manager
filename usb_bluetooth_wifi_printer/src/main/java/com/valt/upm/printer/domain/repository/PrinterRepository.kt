package com.valt.upm.printer.domain.repository

import com.valt.upm.printer.domain.model.ConnectionState
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrintResult
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The single source of truth for printer state. Holds at most one open transport.
 * Implemented by [com.valt.upm.printer.data.repository.PrinterRepositoryImpl]; consumers
 * normally interact through [com.valt.upm.printer.di.PrinterManager] rather than this
 * interface directly.
 */
interface PrinterRepository {

    val connectionState: StateFlow<ConnectionState>

    fun discover(type: ConnectionType, timeoutMs: Long): Flow<PrinterDevice>

    suspend fun known(type: ConnectionType): PrintResult<List<PrinterDevice>>

    suspend fun connect(device: PrinterDevice, config: PrinterConfig): PrintResult<Unit>

    suspend fun disconnect(): PrintResult<Unit>

    suspend fun print(commands: List<PrintCommand>): PrintResult<Unit>

    suspend fun sendRaw(bytes: ByteArray): PrintResult<Unit>

    suspend fun status(): PrintResult<PrinterStatus>

    fun currentDevice(): PrinterDevice?
    fun currentConfig(): PrinterConfig?
    fun isConnected(): Boolean
    fun connectedType(): ConnectionType?
}
