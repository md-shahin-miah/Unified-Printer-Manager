package com.valt.upm.printer.domain.model

import java.util.UUID

/**
 * Per-transport optional parameters. Callers only set fields relevant to the
 * transport they are using; everything has a sensible default that works with
 * the vast majority of real-world thermal printers.
 */
data class ConnectionParams(
    /** Connection attempt timeout in milliseconds. */
    val connectTimeoutMs: Long = 8_000L,
    /** Read/write timeout once connected. */
    val ioTimeoutMs: Long = 5_000L,
    /** Bluetooth Classic SPP service UUID. */
    val bluetoothSppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"),
    /** Optional secure-vs-insecure RFCOMM selection. Insecure works on more devices. */
    val bluetoothSecure: Boolean = false,
    /** BLE write characteristic UUID — varies by manufacturer; common one shown. */
    val bleServiceUuid: UUID = UUID.fromString("000018F0-0000-1000-8000-00805F9B34FB"),
    val bleWriteCharacteristicUuid: UUID = UUID.fromString("00002AF1-0000-1000-8000-00805F9B34FB"),
    val bleNotifyCharacteristicUuid: UUID? = null,
    /** Some printers accept Write Without Response only. */
    val bleWriteWithoutResponse: Boolean = true,
    /** BLE MTU to request (Android default 23, max 517). */
    val bleMtu: Int = 247,
    /** USB endpoint to write to. null → first OUT bulk endpoint on first claimable interface. */
    val usbInterfaceIndex: Int? = null,
    val usbEndpointIndex: Int? = null,
    /** TCP keepalive. */
    val tcpKeepAlive: Boolean = true,
    /** TCP NoDelay → flush each packet immediately. */
    val tcpNoDelay: Boolean = true
)
