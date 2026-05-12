package com.valt.upm.printer.domain.transport

import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus

/**
 * Bidirectional byte pipe to a single printer. Implementations are NOT thread-safe;
 * the [com.valt.upm.printer.di.PrinterManager] serialises access via a Mutex.
 *
 * All blocking calls should run on `Dispatchers.IO` — callers are responsible for
 * dispatching, the implementation does not switch contexts.
 */
interface PrinterTransport {

    val type: ConnectionType
    val device: PrinterDevice
    val isOpen: Boolean

    /** Opens the underlying channel. Throws on failure — the manager maps to [com.valt.upm.printer.domain.model.PrinterError]. */
    suspend fun open()

    /** Writes the entire [bytes] payload, honouring chunk size and inter-chunk pacing. */
    suspend fun write(bytes: ByteArray, chunkSize: Int, interChunkDelayMs: Long)

    /**
     * Reads up to [maxBytes], returning what is available within [timeoutMs].
     * Returns an empty array if nothing arrived — never null. Many cheap printers
     * never respond, so callers should treat empty reads as "unknown" not "failed".
     */
    suspend fun read(maxBytes: Int, timeoutMs: Long): ByteArray

    /** Best-effort liveness check — used by `PrinterManager.checkStatus()`. */
    suspend fun probeStatus(): PrinterStatus

    /** Idempotent: safe to call multiple times. */
    suspend fun close()

    /**
     * True when [executeCommands] should be called instead of encoding to bytes
     * and calling [write]. Transports backed by vendor SDKs (Sunmi, iMin, …)
     * set this so the repository routes through their native AIDL surface,
     * which is more reliable than feeding raw ESC/POS through `sendRAWData`.
     */
    val supportsNativeCommands: Boolean get() = false

    /**
     * Native command path. Called by the repository when [supportsNativeCommands]
     * is true, *instead of* encoding the commands to bytes and writing them.
     * Default throws — implementations must override when they opt in.
     */
    suspend fun executeCommands(commands: List<PrintCommand>, config: PrinterConfig) {
        throw UnsupportedOperationException("Override executeCommands when supportsNativeCommands=true")
    }
}
