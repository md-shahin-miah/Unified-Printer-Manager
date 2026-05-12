package com.valt.upm.printer.di

import android.content.Context
import com.valt.upm.printer.data.repository.PrinterRepositoryImpl
import com.valt.upm.printer.domain.model.ConnectionState
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrintResult
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.repository.PrinterRepository
import com.valt.upm.printer.domain.usecase.CheckPrinterStatusUseCase
import com.valt.upm.printer.domain.usecase.ConnectPrinterUseCase
import com.valt.upm.printer.domain.usecase.DisconnectPrinterUseCase
import com.valt.upm.printer.domain.usecase.DiscoverPrintersUseCase
import com.valt.upm.printer.domain.usecase.GetConnectionStateUseCase
import com.valt.upm.printer.domain.usecase.PrintUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Single public entry point of the library.
 *
 * Lifecycle: one instance per process — created via [PrinterManager.create] with an
 * application context. The manager owns at most one active transport at a time, so
 * consumers never have to coordinate connection ownership themselves.
 *
 * Threading: every suspending method is safe to call from any dispatcher. Internally
 * the manager hops to `Dispatchers.IO` for transport I/O and `Dispatchers.Default`
 * for image encoding.
 */
class PrinterManager private constructor(
    private val repository: PrinterRepository
) {

    // Public use-case façades — consumers can inject the manager and pull the
    // narrow callable they care about, keeping clean-architecture discipline.
    val discoverPrinters: DiscoverPrintersUseCase = DiscoverPrintersUseCase(repository)
    val connectPrinter: ConnectPrinterUseCase = ConnectPrinterUseCase(repository)
    val disconnectPrinter: DisconnectPrinterUseCase = DisconnectPrinterUseCase(repository)
    val printJob: PrintUseCase = PrintUseCase(repository)
    val checkStatus: CheckPrinterStatusUseCase = CheckPrinterStatusUseCase(repository)
    val getConnectionState: GetConnectionStateUseCase = GetConnectionStateUseCase(repository)

    // -------------------------------------------------- observable state

    val connectionState: StateFlow<ConnectionState> get() = repository.connectionState

    // -------------------------------------------------- discovery

    /** Stream of discovered devices for the given transport. Cancel collection to stop. */
    fun discover(type: ConnectionType, timeoutMs: Long = 10_000L): Flow<PrinterDevice> =
        repository.discover(type, timeoutMs)

    /** Snapshot of devices already known to the OS (paired BT, attached USB). */
    suspend fun known(type: ConnectionType): PrintResult<List<PrinterDevice>> =
        repository.known(type)

    // -------------------------------------------------- connection

    suspend fun connect(device: PrinterDevice, config: PrinterConfig = PrinterConfig()): PrintResult<Unit> =
        repository.connect(device, config)

    suspend fun disconnect(): PrintResult<Unit> = repository.disconnect()

    // -------------------------------------------------- print

    suspend fun print(commands: List<PrintCommand>): PrintResult<Unit> = repository.print(commands)

    /** DSL form: `manager.print { text("Hi"); feed(2); cut() }`. */
    suspend fun print(block: PrintCommandBuilder.() -> Unit): PrintResult<Unit> {
        val builder = PrintCommandBuilder().apply(block)
        return repository.print(builder.build())
    }

    suspend fun sendRaw(bytes: ByteArray): PrintResult<Unit> = repository.sendRaw(bytes)

    // -------------------------------------------------- status / snapshot

    suspend fun status(): PrintResult<PrinterStatus> = repository.status()

    fun isConnected(): Boolean = repository.isConnected()
    fun connectedType(): ConnectionType? = repository.connectedType()
    fun currentDevice(): PrinterDevice? = repository.currentDevice()
    fun currentConfig(): PrinterConfig? = repository.currentConfig()

    companion object {
        @Volatile private var instance: PrinterManager? = null

        /**
         * Creates or returns the shared [PrinterManager]. Always pass an *application*
         * context — the manager outlives any single Activity.
         */
        @JvmStatic
        fun create(context: Context): PrinterManager {
            val app = context.applicationContext
            return instance ?: synchronized(this) {
                instance ?: PrinterManager(PrinterRepositoryImpl(app)).also { instance = it }
            }
        }

        /** For tests / advanced consumers that want to supply their own repository. */
        @JvmStatic
        fun create(repository: PrinterRepository): PrinterManager = PrinterManager(repository)
    }
}
