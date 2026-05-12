package com.valt.upm.printer.domain.model

/**
 * Typed errors surfaced through [PrintResult.Failure]. No exceptions cross the public API —
 * everything that can fail is encoded here so consumers `when` over it exhaustively.
 */
sealed class PrinterError(open val message: String, open val cause: Throwable? = null) {
    data class PermissionDenied(val permission: String) :
        PrinterError("Missing or denied permission: $permission")

    data class AdapterUnavailable(val type: ConnectionType, override val message: String) :
        PrinterError(message)

    data class AdapterDisabled(val type: ConnectionType) :
        PrinterError("${type.name} adapter is disabled")

    data class DeviceNotFound(val id: String) :
        PrinterError("Printer not found: $id")

    data class AlreadyConnected(val device: PrinterDevice) :
        PrinterError("Already connected to ${device.name}; disconnect first")

    data object NotConnected : PrinterError("No active printer connection")

    data class ConnectionFailed(override val message: String, override val cause: Throwable? = null) :
        PrinterError(message, cause)

    data class Timeout(val operation: String, val timeoutMs: Long) :
        PrinterError("Timed out after ${timeoutMs}ms during $operation")

    data class WriteFailed(override val message: String, override val cause: Throwable? = null) :
        PrinterError(message, cause)

    data class ReadFailed(override val message: String, override val cause: Throwable? = null) :
        PrinterError(message, cause)

    data class UnsupportedOperation(override val message: String) : PrinterError(message)

    data class Cancelled(val reason: String = "Operation cancelled") : PrinterError(reason)

    data class Unknown(override val message: String, override val cause: Throwable? = null) :
        PrinterError(message, cause)
}
