package com.valt.upm.printer.domain.usecase

import com.valt.upm.printer.domain.model.PrintResult
import com.valt.upm.printer.domain.repository.PrinterRepository

class DisconnectPrinterUseCase(private val repository: PrinterRepository) {
    suspend operator fun invoke(): PrintResult<Unit> = repository.disconnect()
}
