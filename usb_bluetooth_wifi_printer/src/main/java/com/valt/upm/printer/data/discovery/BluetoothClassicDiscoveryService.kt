package com.valt.upm.printer.data.discovery

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.valt.upm.printer.domain.discovery.DiscoveryService
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@SuppressLint("MissingPermission")
internal class BluetoothClassicDiscoveryService(
    private val context: Context
) : DiscoveryService {

    override val type: ConnectionType = ConnectionType.BLUETOOTH_CLASSIC

    private fun adapter(): BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    override suspend fun known(): List<PrinterDevice> = withContext(Dispatchers.IO) {
        val a = adapter() ?: return@withContext emptyList()
        if (!a.isEnabled) return@withContext emptyList()
        a.bondedDevices.orEmpty().map { it.toPrinterDevice(isPaired = true) }
    }

    override fun discover(timeoutMs: Long): Flow<PrinterDevice> = callbackFlow {
        val a = adapter()
        if (a == null) { close(); return@callbackFlow }
        if (!a.isEnabled) { close(); return@callbackFlow }

        // Emit already-paired devices first so callers see something instantly.
        a.bondedDevices.orEmpty().forEach { trySend(it.toPrinterDevice(isPaired = true)) }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action != BluetoothDevice.ACTION_FOUND) return
                val dev = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                } ?: return
                val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                trySend(dev.toPrinterDevice(isPaired = false, rssi = rssi.takeIf { it != Short.MIN_VALUE.toInt() }))
            }
        }
        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        a.startDiscovery()

        // Auto-stop after the timeout window — scoped to the flow so cancellation cleans up.
        val timeoutJob = launch {
            delay(timeoutMs)
            runCatching { a.cancelDiscovery() }
            close()
        }

        awaitClose {
            timeoutJob.cancel()
            runCatching { a.cancelDiscovery() }
            runCatching { context.unregisterReceiver(receiver) }
        }
    }.flowOn(Dispatchers.IO)

    private fun BluetoothDevice.toPrinterDevice(isPaired: Boolean, rssi: Int? = null) = PrinterDevice(
        id = address,
        name = name ?: address,
        connectionType = ConnectionType.BLUETOOTH_CLASSIC,
        address = address,
        rssi = rssi,
        isPaired = isPaired
    )
}
