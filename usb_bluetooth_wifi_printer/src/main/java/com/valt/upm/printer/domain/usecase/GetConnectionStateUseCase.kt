package com.valt.upm.printer.domain.usecase

import com.valt.upm.printer.domain.model.ConnectionState
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.repository.PrinterRepository
import kotlinx.coroutines.flow.StateFlow

class GetConnectionStateUseCase(private val repository: PrinterRepository) {
    operator fun invoke(): StateFlow<ConnectionState> = repository.connectionState

    fun isConnected(): Boolean = repository.isConnected()
    fun connectedType(): ConnectionType? = repository.connectedType()
    fun currentDevice(): PrinterDevice? = repository.currentDevice()
}
