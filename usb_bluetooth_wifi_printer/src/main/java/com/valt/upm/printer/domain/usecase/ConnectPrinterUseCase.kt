package com.valt.upm.printer.domain.usecase

import com.valt.upm.printer.domain.model.PrintResult
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.repository.PrinterRepository

class ConnectPrinterUseCase(private val repository: PrinterRepository) {
    suspend operator fun invoke(device: PrinterDevice, config: PrinterConfig): PrintResult<Unit> =
        repository.connect(device, config)
}
