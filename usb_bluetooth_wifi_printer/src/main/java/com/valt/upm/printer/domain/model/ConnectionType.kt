package com.valt.upm.printer.domain.model

enum class ConnectionType {
    BLUETOOTH_CLASSIC,
    BLUETOOTH_LE,
    USB,
    TCP,
    /**
     * The device's own integrated thermal printer (Sunmi, iMin, PAX, Telpo, …).
     * Accessed through the vendor's AIDL service rather than a serial/byte stream.
     */
    BUILT_IN
}
