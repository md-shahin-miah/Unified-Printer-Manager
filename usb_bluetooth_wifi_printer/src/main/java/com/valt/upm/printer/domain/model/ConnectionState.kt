package com.valt.upm.printer.domain.model

/**
 * Observable state of the single active connection inside the [com.valt.upm.printer.di.PrinterManager].
 *
 * Consumers `collect` a `StateFlow<ConnectionState>` to drive UI without polling.
 */
sealed class ConnectionState {
    data object Idle : ConnectionState()

    data class Connecting(val device: PrinterDevice) : ConnectionState()

    data class Connected(
        val device: PrinterDevice,
        val config: PrinterConfig
    ) : ConnectionState() {
        val connectionType: ConnectionType get() = device.connectionType
    }

    data class Disconnecting(val device: PrinterDevice) : ConnectionState()

    data class Failed(
        val device: PrinterDevice?,
        val error: PrinterError
    ) : ConnectionState()
}
