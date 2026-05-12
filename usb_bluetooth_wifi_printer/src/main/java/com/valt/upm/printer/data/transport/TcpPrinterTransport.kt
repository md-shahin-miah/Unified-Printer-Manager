package com.valt.upm.printer.data.transport

import com.valt.upm.printer.data.protocol.EscPosStatusParser
import com.valt.upm.printer.domain.model.ConnectionParams
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.transport.PrinterTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

internal class TcpPrinterTransport(
    override val device: PrinterDevice,
    private val params: ConnectionParams
) : PrinterTransport {

    override val type: ConnectionType = ConnectionType.TCP

    @Volatile private var socket: Socket? = null
    @Volatile private var out: OutputStream? = null
    @Volatile private var input: InputStream? = null

    override val isOpen: Boolean get() = socket?.isConnected == true && socket?.isClosed == false

    override suspend fun open() = withContext(Dispatchers.IO) {
        val (host, portStr) = device.address.split(":").let {
            require(it.size == 2) { "TCP address must be host:port — got ${device.address}" }
            it[0] to it[1]
        }
        val port = portStr.toInt()
        val s = Socket().apply {
            keepAlive = params.tcpKeepAlive
            tcpNoDelay = params.tcpNoDelay
            soTimeout = params.ioTimeoutMs.toInt()
        }
        s.connect(InetSocketAddress(host, port), params.connectTimeoutMs.toInt())
        socket = s
        out = s.getOutputStream()
        input = s.getInputStream()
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
        val s = socket ?: return@withContext ByteArray(0)
        val original = s.soTimeout
        s.soTimeout = timeoutMs.toInt().coerceAtLeast(1)
        try {
            val buf = ByteArray(maxBytes)
            val n = input?.read(buf) ?: -1
            if (n <= 0) ByteArray(0) else buf.copyOf(n)
        } catch (_: Throwable) {
            ByteArray(0)
        } finally {
            s.soTimeout = original
        }
    }

    override suspend fun probeStatus(): PrinterStatus {
        // ESC/POS real-time status query — ignored by non-ESC/POS printers.
        val query = byteArrayOf(0x10, 0x04, 0x01, 0x10, 0x04, 0x02, 0x10, 0x04, 0x03, 0x10, 0x04, 0x04)
        return try {
            write(query, query.size, 0)
            val raw = withTimeoutOrNull(params.ioTimeoutMs) { read(8, params.ioTimeoutMs) } ?: ByteArray(0)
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
