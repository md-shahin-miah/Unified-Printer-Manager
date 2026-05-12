package com.valt.upm.printer.data.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import com.valt.upm.printer.domain.model.ConnectionParams
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.transport.PrinterTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal class UsbPrinterTransport(
    override val device: PrinterDevice,
    private val context: Context,
    private val usbDevice: UsbDevice,
    private val params: ConnectionParams
) : PrinterTransport {

    override val type: ConnectionType = ConnectionType.USB

    @Volatile private var connection: UsbDeviceConnection? = null
    @Volatile private var iface: UsbInterface? = null
    @Volatile private var endpointOut: UsbEndpoint? = null
    @Volatile private var endpointIn: UsbEndpoint? = null

    override val isOpen: Boolean get() = connection != null

    override suspend fun open() = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        if (!manager.hasPermission(usbDevice)) {
            requestPermission(manager)
        }
        check(manager.hasPermission(usbDevice)) { "USB permission denied" }

        val (claimedIface, outEp, inEp) = pickEndpoints()
            ?: error("No bulk OUT endpoint on ${usbDevice.deviceName}")

        val conn = manager.openDevice(usbDevice) ?: error("openDevice returned null")
        check(conn.claimInterface(claimedIface, true)) { "claimInterface failed" }
        connection = conn
        iface = claimedIface
        endpointOut = outEp
        endpointIn = inEp
    }

    override suspend fun write(bytes: ByteArray, chunkSize: Int, interChunkDelayMs: Long) = withContext(Dispatchers.IO) {
        val conn = connection ?: error("Not open")
        val ep = endpointOut ?: error("No OUT endpoint")
        val maxChunk = if (chunkSize > 0) chunkSize else ep.maxPacketSize.coerceAtLeast(64)
        var i = 0
        while (i < bytes.size) {
            val len = minOf(maxChunk, bytes.size - i)
            val written = conn.bulkTransfer(ep, bytes.copyOfRange(i, i + len), len, params.ioTimeoutMs.toInt())
            if (written < 0) error("bulkTransfer failed at offset $i")
            i += len
            if (interChunkDelayMs > 0) delay(interChunkDelayMs)
        }
    }

    override suspend fun read(maxBytes: Int, timeoutMs: Long): ByteArray = withContext(Dispatchers.IO) {
        val conn = connection ?: return@withContext ByteArray(0)
        val ep = endpointIn ?: return@withContext ByteArray(0)
        val buf = ByteArray(maxBytes)
        val n = conn.bulkTransfer(ep, buf, maxBytes, timeoutMs.toInt())
        if (n <= 0) ByteArray(0) else buf.copyOf(n)
    }

    override suspend fun probeStatus(): PrinterStatus {
        return try {
            val query = byteArrayOf(0x10, 0x04, 0x01)
            write(query, query.size, 0)
            val raw = withTimeoutOrNull(params.ioTimeoutMs) { read(8, params.ioTimeoutMs) } ?: ByteArray(0)
            com.valt.upm.printer.data.protocol.EscPosStatusParser.parse(raw, reachable = isOpen)
        } catch (_: Throwable) {
            PrinterStatus(reachable = isOpen)
        }
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        val conn = connection
        val face = iface
        if (conn != null && face != null) {
            runCatching { conn.releaseInterface(face) }
            runCatching { conn.close() }
        }
        connection = null; iface = null; endpointOut = null; endpointIn = null
    }

    // -------------------------------------------------------------- helpers

    private data class Endpoints(val iface: UsbInterface, val out: UsbEndpoint, val `in`: UsbEndpoint?)

    private fun pickEndpoints(): Endpoints? {
        // Prefer interface 7 (printer class) but fall back to any interface with a bulk OUT.
        val target = params.usbInterfaceIndex
        for (i in 0 until usbDevice.interfaceCount) {
            if (target != null && i != target) continue
            val iface = usbDevice.getInterface(i)
            if (target == null && iface.interfaceClass != UsbConstants.USB_CLASS_PRINTER) continue
            val outEp = findBulkEndpoint(iface, UsbConstants.USB_DIR_OUT) ?: continue
            val inEp = findBulkEndpoint(iface, UsbConstants.USB_DIR_IN)
            return Endpoints(iface, outEp, inEp)
        }
        // Fallback: any interface with a bulk OUT (for devices that misreport their class).
        for (i in 0 until usbDevice.interfaceCount) {
            val iface = usbDevice.getInterface(i)
            val outEp = findBulkEndpoint(iface, UsbConstants.USB_DIR_OUT) ?: continue
            val inEp = findBulkEndpoint(iface, UsbConstants.USB_DIR_IN)
            return Endpoints(iface, outEp, inEp)
        }
        return null
    }

    private fun findBulkEndpoint(iface: UsbInterface, direction: Int): UsbEndpoint? {
        val target = params.usbEndpointIndex
        for (i in 0 until iface.endpointCount) {
            if (target != null && i != target) continue
            val ep = iface.getEndpoint(i)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK && ep.direction == direction) return ep
        }
        return null
    }

    private suspend fun requestPermission(manager: UsbManager) = suspendCancellableCoroutine<Unit> { cont ->
        val action = "${context.packageName}.USB_PERMISSION_${usbDevice.deviceId}"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action != action) return
                runCatching { c.unregisterReceiver(this) }
                if (cont.isActive) cont.resume(Unit)
            }
        }
        val filter = IntentFilter(action)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_IMMUTABLE else 0
        val pending = PendingIntent.getBroadcast(context, 0, Intent(action).setPackage(context.packageName), flags)
        manager.requestPermission(usbDevice, pending)
        cont.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }
    }
}
