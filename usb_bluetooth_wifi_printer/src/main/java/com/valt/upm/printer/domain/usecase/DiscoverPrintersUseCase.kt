package com.valt.upm.printer.domain.usecase

import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.repository.PrinterRepository
import kotlinx.coroutines.flow.Flow

class DiscoverPrintersUseCase(private val repository: PrinterRepository) {
    operator fun invoke(type: ConnectionType, timeoutMs: Long = 10_000L): Flow<PrinterDevice> =
        repository.discover(type, timeoutMs)
}
