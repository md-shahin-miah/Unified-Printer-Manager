package com.valt.upm.printer.data.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import com.valt.upm.printer.data.protocol.EscPosStatusParser
import com.valt.upm.printer.domain.model.ConnectionParams
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.transport.PrinterTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.InputStream
import java.io.OutputStream

@SuppressLint("MissingPermission")
internal class BluetoothClassicPrinterTransport(
    override val device: PrinterDevice,
    private val adapter: BluetoothAdapter,
    private val params: ConnectionParams
) : PrinterTransport {

    override val type: ConnectionType = ConnectionType.BLUETOOTH_CLASSIC

    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var out: OutputStream? = null
    @Volatile private var input: InputStream? = null

    override val isOpen: Boolean get() = socket?.isConnected == true

    override suspend fun open() = withContext(Dispatchers.IO) {
        // Cancel discovery before any SPP connection — discovery cripples RFCOMM throughput.
        runCatching { adapter.cancelDiscovery() }

        val remote: BluetoothDevice = adapter.getRemoteDevice(device.address)
        val sock = if (params.bluetoothSecure) {
            remote.createRfcommSocketToServiceRecord(params.bluetoothSppUuid)
        } else {
            remote.createInsecureRfcommSocketToServiceRecord(params.bluetoothSppUuid)
        }
        withTimeout(params.connectTimeoutMs) { sock.connect() }
        socket = sock
        out = sock.outputStream
        input = sock.inputStream
    }

    override suspend fun write(bytes: ByteArray, chunkSize: Int, interChunkDelayMs: Long) = withContext(Dispatchers.IO) {
        val o = out ?: error("Not open")
        if (chunkSize <= 0 || bytes.size <= chunkSize) {
            o.write(bytes)
            o.flush()
        } else {
            var i = 0
            while (i < bytes.size) {
                val len = minOf(chunkSize, bytes.size - i)
                o.write(bytes, i, len)
                o.flush()
                i += len
                if (interChunkDelayMs > 0) delay(interChunkDelayMs)
            }
        }
    }

    override suspend fun read(maxBytes: Int, timeoutMs: Long): ByteArray = withContext(Dispatchers.IO) {
        val s = input ?: return@withContext ByteArray(0)
        // BluetoothSocket has no read timeout; emulate with a polling loop.
        val deadline = System.currentTimeMillis() + timeoutMs
        while (s.available() == 0 && System.currentTimeMillis() < deadline) {
            delay(20)
        }
        if (s.available() == 0) return@withContext ByteArray(0)
        val buf = ByteArray(maxBytes)
        val n = s.read(buf, 0, minOf(maxBytes, s.available()))
        if (n <= 0) ByteArray(0) else buf.copyOf(n)
    }

    override suspend fun probeStatus(): PrinterStatus {
        return try {
            val query = byteArrayOf(0x10, 0x04, 0x01)
            write(query, query.size, 0)
            val raw = read(4, params.ioTimeoutMs)
            EscPosStatusParser.parse(raw, reachable = isOpen)
        } catch (_: Throwable) {
            PrinterStatus(reachable = isOpen)
        }
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        runCatching { out?.flush() }
        runCatching { input?.close() }
        runCatching { out?.close() }
        runCatching { socket?.close() }
        input = null; out = null; socket = null
    }
}
