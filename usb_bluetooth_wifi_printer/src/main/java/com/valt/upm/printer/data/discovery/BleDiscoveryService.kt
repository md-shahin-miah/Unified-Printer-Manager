package com.valt.upm.printer.data.discovery

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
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

@SuppressLint("MissingPermission")
internal class BleDiscoveryService(private val context: Context) : DiscoveryService {

    override val type: ConnectionType = ConnectionType.BLUETOOTH_LE

    override suspend fun known(): List<PrinterDevice> = emptyList() // BLE has no concept of paired-only listing

    override fun discover(timeoutMs: Long): Flow<PrinterDevice> = callbackFlow {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null || adapter.isEnabled.not()) { close(); return@callbackFlow }

        val seen = HashSet<String>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                emit(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                for (r in results) emit(r)
            }

            private fun emit(result: ScanResult) {
                val dev = result.device ?: return
                val address = dev.address ?: return
                if (!seen.add(address)) return
                trySend(
                    PrinterDevice(
                        id = address,
                        name = result.scanRecord?.deviceName ?: dev.name ?: address,
                        connectionType = ConnectionType.BLUETOOTH_LE,
                        address = address,
                        rssi = result.rssi,
                        isPaired = false
                    )
                )
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0)
            .build()
        scanner.startScan(null, settings, callback)

        val timeoutJob = launch {
            delay(timeoutMs)
            runCatching { scanner.stopScan(callback) }
            close()
        }

        awaitClose {
            timeoutJob.cancel()
            runCatching { scanner.stopScan(callback) }
        }
    }.flowOn(Dispatchers.IO)
}
