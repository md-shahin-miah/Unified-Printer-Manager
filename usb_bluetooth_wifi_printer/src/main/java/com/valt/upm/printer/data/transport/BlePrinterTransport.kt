package com.valt.upm.printer.data.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import com.valt.upm.printer.domain.model.ConnectionParams
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.transport.PrinterTransport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * GATT-based BLE transport. BLE thermal printers are highly fragmented in their
 * characteristic UUIDs — callers supply the correct UUIDs through [ConnectionParams].
 *
 * Threading: GATT callbacks fire on the binder thread. We hop into the IO dispatcher
 * by completing CompletableDeferred from the callback.
 */
@SuppressLint("MissingPermission")
internal class BlePrinterTransport(
    override val device: PrinterDevice,
    private val context: Context,
    private val adapter: BluetoothAdapter,
    private val params: ConnectionParams
) : PrinterTransport {

    override val type: ConnectionType = ConnectionType.BLUETOOTH_LE

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var writeChar: BluetoothGattCharacteristic? = null
    @Volatile private var notifyChar: BluetoothGattCharacteristic? = null
    @Volatile private var connected = false

    private val notificationBuffer = ConcurrentLinkedQueue<ByteArray>()
    private val opMutex = Mutex()

    private var connectDeferred: CompletableDeferred<Unit>? = null
    private var servicesDeferred: CompletableDeferred<Unit>? = null
    private var mtuDeferred: CompletableDeferred<Int>? = null
    @Volatile private var writeDeferred: CompletableDeferred<Boolean>? = null

    override val isOpen: Boolean get() = connected && gatt != null

    override suspend fun open(): Unit = withContext(Dispatchers.IO) {
        val remote = adapter.getRemoteDevice(device.address)
        connectDeferred = CompletableDeferred()
        servicesDeferred = CompletableDeferred()

        gatt = if (Build.VERSION.SDK_INT >= 23) {
            remote.connectGatt(context, false, callback, android.bluetooth.BluetoothDevice.TRANSPORT_LE)
        } else {
            remote.connectGatt(context, false, callback)
        }

        withTimeoutOrNull(params.connectTimeoutMs) { connectDeferred?.await() }
            ?: error("BLE connect timed out")
        withTimeoutOrNull(params.connectTimeoutMs) { servicesDeferred?.await() }
            ?: error("BLE service discovery timed out")

        // Negotiate MTU
        mtuDeferred = CompletableDeferred()
        gatt?.requestMtu(params.bleMtu)
        withTimeoutOrNull(2_000L) { mtuDeferred?.await() }

        val service = gatt?.getService(params.bleServiceUuid) ?: error("BLE service ${params.bleServiceUuid} not found")
        writeChar = service.getCharacteristic(params.bleWriteCharacteristicUuid)
            ?: error("Write char ${params.bleWriteCharacteristicUuid} not found")
        val notifyUuid = params.bleNotifyCharacteristicUuid
        if (notifyUuid != null) {
            val nc = service.getCharacteristic(notifyUuid)
            notifyChar = nc
            if (nc != null) enableNotifications(nc)
        }
    }

    override suspend fun write(bytes: ByteArray, chunkSize: Int, interChunkDelayMs: Long) = opMutex.withLock {
        withContext(Dispatchers.IO) {
            val g = gatt ?: error("Not open")
            val ch = writeChar ?: error("No write characteristic")
            val mtu = (chunkSize.takeIf { it in 1..512 } ?: 180).coerceAtMost(509)
            val writeType = if (params.bleWriteWithoutResponse) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }
            var i = 0
            while (i < bytes.size) {
                val len = minOf(mtu, bytes.size - i)
                val chunk = bytes.copyOfRange(i, i + len)
                writeDeferred = CompletableDeferred()
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeCharacteristic(ch, chunk, writeType)
                } else {
                    ch.writeType = writeType
                    ch.value = chunk
                    g.writeCharacteristic(ch)
                }
                val ok = withTimeoutOrNull(params.ioTimeoutMs) { writeDeferred?.await() } ?: false
                if (!ok && !params.bleWriteWithoutResponse) error("BLE write failed at offset $i")
                i += len
                if (interChunkDelayMs > 0) delay(interChunkDelayMs)
            }
        }
    }

    override suspend fun read(maxBytes: Int, timeoutMs: Long): ByteArray {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (notificationBuffer.isEmpty() && System.currentTimeMillis() < deadline) delay(20)
        if (notificationBuffer.isEmpty()) return ByteArray(0)
        val out = ByteArray(maxBytes)
        var i = 0
        while (i < maxBytes) {
            val chunk = notificationBuffer.poll() ?: break
            val copy = minOf(chunk.size, maxBytes - i)
            System.arraycopy(chunk, 0, out, i, copy)
            i += copy
        }
        return out.copyOf(i)
    }

    override suspend fun probeStatus(): PrinterStatus {
        // Most BLE thermal printers do not respond. Return reachability only.
        return PrinterStatus(reachable = isOpen)
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null; writeChar = null; notifyChar = null
        connected = false
        notificationBuffer.clear()
    }

    // ---------------------------------------------------------------- GATT

    private fun enableNotifications(ch: BluetoothGattCharacteristic) {
        val g = gatt ?: return
        g.setCharacteristicNotification(ch, true)
        val descriptor = ch.getDescriptor(CCC_UUID) ?: return
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            @Suppress("DEPRECATION")
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            g.writeDescriptor(descriptor)
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                connected = true
                connectDeferred?.complete(Unit)
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connected = false
                connectDeferred?.completeExceptionally(IllegalStateException("GATT disconnected, status=$status"))
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) servicesDeferred?.complete(Unit)
            else servicesDeferred?.completeExceptionally(IllegalStateException("discoverServices status=$status"))
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            mtuDeferred?.complete(mtu)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
            writeDeferred?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            ch.value?.let { notificationBuffer.add(it.copyOf()) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            notificationBuffer.add(value.copyOf())
        }
    }

    companion object {
        private val CCC_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
