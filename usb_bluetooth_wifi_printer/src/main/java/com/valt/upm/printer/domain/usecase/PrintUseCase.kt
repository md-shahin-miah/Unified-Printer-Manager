package com.valt.upm.printer.domain.usecase

import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrintResult
import com.valt.upm.printer.domain.repository.PrinterRepository

class PrintUseCase(private val repository: PrinterRepository) {
    suspend operator fun invoke(commands: List<PrintCommand>): PrintResult<Unit> =
        repository.print(commands)

    suspend fun raw(bytes: ByteArray): PrintResult<Unit> = repository.sendRaw(bytes)
}
