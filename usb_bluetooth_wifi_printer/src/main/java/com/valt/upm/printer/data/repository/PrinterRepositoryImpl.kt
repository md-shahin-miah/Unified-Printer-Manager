package com.valt.upm.printer.data.repository

import android.content.Context
import com.valt.upm.printer.data.discovery.DiscoveryFactory
import com.valt.upm.printer.data.permission.PermissionGuard
import com.valt.upm.printer.data.protocol.EncoderFactory
import com.valt.upm.printer.data.protocol.ProtocolDetector
import com.valt.upm.printer.data.transport.TransportFactory
import com.valt.upm.printer.domain.model.Protocol
import com.valt.upm.printer.domain.model.ConnectionState
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrintResult
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterError
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.repository.PrinterRepository
import com.valt.upm.printer.domain.transport.PrinterTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal class PrinterRepositoryImpl(
    private val context: Context,
    private val transportFactory: TransportFactory = TransportFactory(context),
    private val discoveryFactory: DiscoveryFactory = DiscoveryFactory(context)
) : PrinterRepository {

    private val mutex = Mutex()
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    override val connectionState: StateFlow<ConnectionState> = _state.asStateFlow()

    @Volatile private var activeTransport: PrinterTransport? = null
    @Volatile private var activeConfig: PrinterConfig? = null

    // ------------------------------------------------------------------ discovery

    override fun discover(type: ConnectionType, timeoutMs: Long): Flow<PrinterDevice> {
        PermissionGuard.check(context, type)?.let { return emptyFlow() }
        return discoveryFactory.get(type).discover(timeoutMs)
    }

    override suspend fun known(type: ConnectionType): PrintResult<List<PrinterDevice>> {
        PermissionGuard.check(context, type)?.let { return PrintResult.failure(it) }
        return runCatching { discoveryFactory.get(type).known() }
            .fold(
                onSuccess = { PrintResult.success(it) },
                onFailure = { PrintResult.failure(PrinterError.Unknown(it.message ?: "known() failed", it)) }
            )
    }

    // ------------------------------------------------------------------ connect

    override suspend fun connect(device: PrinterDevice, config: PrinterConfig): PrintResult<Unit> = mutex.withLock {
        PermissionGuard.check(context, device.connectionType)?.let { return PrintResult.failure(it) }

        activeTransport?.let { existing ->
            if (existing.device.id == device.id && existing.isOpen) {
                return PrintResult.failure(PrinterError.AlreadyConnected(existing.device))
            }
            // Different target — tear down silently before connecting to the new one.
            runCatching { existing.close() }
            activeTransport = null
            activeConfig = null
        }

        _state.value = ConnectionState.Connecting(device)
        return try {
            val transport = transportFactory.create(device, config.connectionParams)
            withContext(Dispatchers.IO) {
                withTimeout(config.connectionParams.connectTimeoutMs + 2_000L) { transport.open() }
            }
            // Resolve AUTO → concrete protocol once, store back into the active config
            // so subsequent prints don't re-detect each time.
            val resolved = if (config.protocol == Protocol.AUTO) {
                config.copy(protocol = ProtocolDetector.detect(device))
            } else config
            activeTransport = transport
            activeConfig = resolved
            _state.value = ConnectionState.Connected(device, resolved)
            PrintResult.success(Unit)
        } catch (ce: CancellationException) {
            _state.value = ConnectionState.Idle
            throw ce
        } catch (t: TimeoutCancellationException) {
            _state.value = ConnectionState.Failed(device, PrinterError.Timeout("connect", config.connectionParams.connectTimeoutMs))
            PrintResult.failure(PrinterError.Timeout("connect", config.connectionParams.connectTimeoutMs))
        } catch (t: Throwable) {
            val err = PrinterError.ConnectionFailed(t.message ?: "connect failed", t)
            _state.value = ConnectionState.Failed(device, err)
            PrintResult.failure(err)
        }
    }

    // ------------------------------------------------------------------ disconnect

    override suspend fun disconnect(): PrintResult<Unit> = mutex.withLock {
        val t = activeTransport ?: return PrintResult.success(Unit)
        _state.value = ConnectionState.Disconnecting(t.device)
        return try {
            withContext(Dispatchers.IO) { t.close() }
            PrintResult.success(Unit)
        } catch (e: Throwable) {
            PrintResult.failure(PrinterError.Unknown("close failed: ${e.message}", e))
        } finally {
            activeTransport = null
            activeConfig = null
            _state.value = ConnectionState.Idle
        }
    }

    // ------------------------------------------------------------------ print

    override suspend fun print(commands: List<PrintCommand>): PrintResult<Unit> = mutex.withLock {
        val transport = activeTransport ?: return PrintResult.failure(PrinterError.NotConnected)
        val config = activeConfig ?: return PrintResult.failure(PrinterError.NotConnected)
        return try {
            if (transport.supportsNativeCommands) {
                // Vendor SDK pipeline (Sunmi, iMin, …) — skip the ESC/POS encoder
                // entirely and let the driver call the OEM AIDL methods directly.
                withContext(Dispatchers.IO) {
                    transport.executeCommands(commands, config)
                }
            } else {
                // Byte pipeline — encode to wire bytes, then write through the
                // transport. CPU-bound encoding stays off the IO thread.
                val bytes = withContext(Dispatchers.Default) {
                    EncoderFactory.create(config.protocol).encode(commands, config)
                }
                withContext(Dispatchers.IO) {
                    transport.write(bytes, config.writeChunkSize, config.interChunkDelayMs)
                }
            }
            PrintResult.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            handleIoFailure(transport, t)
            PrintResult.failure(PrinterError.WriteFailed(t.message ?: "write failed", t))
        }
    }

    override suspend fun sendRaw(bytes: ByteArray): PrintResult<Unit> = mutex.withLock {
        val transport = activeTransport ?: return PrintResult.failure(PrinterError.NotConnected)
        val config = activeConfig ?: return PrintResult.failure(PrinterError.NotConnected)
        return try {
            withContext(Dispatchers.IO) {
                transport.write(bytes, config.writeChunkSize, config.interChunkDelayMs)
            }
            PrintResult.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            handleIoFailure(transport, t)
            PrintResult.failure(PrinterError.WriteFailed(t.message ?: "write failed", t))
        }
    }

    override suspend fun status(): PrintResult<PrinterStatus> = mutex.withLock {
        val transport = activeTransport ?: return PrintResult.failure(PrinterError.NotConnected)
        return try {
            val status = withContext(Dispatchers.IO) { transport.probeStatus() }
            PrintResult.success(status)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PrintResult.failure(PrinterError.ReadFailed(t.message ?: "status failed", t))
        }
    }

    // ------------------------------------------------------------------ snapshot

    override fun currentDevice(): PrinterDevice? = activeTransport?.device
    override fun currentConfig(): PrinterConfig? = activeConfig
    override fun isConnected(): Boolean = activeTransport?.isOpen == true
    override fun connectedType(): ConnectionType? = activeTransport?.takeIf { it.isOpen }?.type

    // ------------------------------------------------------------------ internal

    private suspend fun handleIoFailure(transport: PrinterTransport, t: Throwable) {
        // If the channel is no longer healthy, surface a disconnection state so the
        // UI can react and the caller is forced to reconnect.
        if (!transport.isOpen) {
            runCatching { transport.close() }
            activeTransport = null
            activeConfig = null
            _state.value = ConnectionState.Failed(transport.device, PrinterError.WriteFailed(t.message ?: "broken pipe", t))
        }
    }
}
