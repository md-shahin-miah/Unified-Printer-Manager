package com.shahin.unifiedprintermanager.printer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.valt.upm.printer.di.PrinterManager
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PaperWidth
import com.valt.upm.printer.domain.model.PrintCommand
import com.valt.upm.printer.domain.model.PrintResult
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.model.Protocol
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.nio.charset.Charset

/**
 * Single shared VM that drives all three screens. Each screen pre-filters the
 * device list it cares about; the underlying [PrinterManager] is a process-wide
 * singleton, so connection state is consistent across screens.
 */
class PrinterViewModel(app: Application) : AndroidViewModel(app) {

    private val printer: PrinterManager = PrinterManager.create(app)

    val connectionState = printer.connectionState

    private val _devices = MutableStateFlow<List<PrinterDevice>>(emptyList())
    val devices: StateFlow<List<PrinterDevice>> = _devices.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log.asStateFlow()

    private val _status = MutableStateFlow<PrinterStatus?>(null)
    val status: StateFlow<PrinterStatus?> = _status.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private var discoveryJob: Job? = null

    // -------------------------------------------------------------- discovery

    fun discover(type: ConnectionType, timeoutMs: Long = 10_000L) {
        discoveryJob?.cancel()
        _devices.value = emptyList()
        log("Discovering $type…")
        discoveryJob = viewModelScope.launch {
            // Prepend already-known (paired BT / attached USB) immediately.
            printer.known(type).onSuccess { known ->
                _devices.update { merge(it, known) }
            }
            printer.discover(type, timeoutMs).collect { d ->
                _devices.update { merge(it, listOf(d)) }
            }
            log("Discovery complete (${_devices.value.size} devices)")
        }
    }

    fun stopDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
    }

    fun addManualTcp(host: String, port: Int) {
        val device = PrinterDevice(
            id = "$host:$port",
            name = "$host:$port",
            connectionType = ConnectionType.TCP,
            address = "$host:$port"
        )
        _devices.update { merge(it, listOf(device)) }
    }

    private fun merge(existing: List<PrinterDevice>, incoming: List<PrinterDevice>): List<PrinterDevice> {
        val byId = LinkedHashMap<String, PrinterDevice>(existing.size + incoming.size)
        for (d in existing) byId[d.id] = d
        for (d in incoming) byId.putIfAbsent(d.id, d)
        return byId.values.toList()
    }

    // -------------------------------------------------------------- connect

    fun connect(device: PrinterDevice, config: PrinterConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            log("Connecting to ${device.name}…")
            when (val r = printer.connect(device, config)) {
                is PrintResult.Success -> log("Connected via ${device.connectionType}")
                is PrintResult.Failure -> log("Connect failed: ${r.error.message}")
            }
            _isBusy.value = false
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            _isBusy.value = true
            log("Disconnecting…")
            printer.disconnect()
            log("Disconnected")
            _status.value = null
            _isBusy.value = false
        }
    }

    // -------------------------------------------------------------- print

    fun printBluetoothSample() = run("Bluetooth sample") { printer.print(SampleReceipt.bluetooth(it.paperWidth)) }
    fun printUsbSample() = run("USB sample") { printer.print(SampleReceipt.usb(it.paperWidth)) }
    fun printWifiSample() = run("Wi-Fi sample") { printer.print(SampleReceipt.wifi(it.paperWidth)) }
    fun printBuiltInSample() = run("built-in sample") {
        val vendor = printer.currentDevice()?.extras?.get("vendor") ?: "Built-in"
        printer.print(SampleReceipt.builtIn(it.paperWidth, vendor))
    }

    fun printText(text: String) = run("text") {
        printer.print {
            text(text)
            feed(3)
            cut()
        }
    }

    fun printRawHex(hex: String) = run("raw hex") {
        val bytes = hex.replace(Regex("\\s"), "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        printer.sendRaw(bytes)
    }

    fun openCashDrawer() = run("drawer kick") {
        printer.print(listOf(PrintCommand.OpenCashDrawer()))
    }

    fun cutPaper(partial: Boolean) = run("cut") {
        printer.print(listOf(PrintCommand.Cut(partial = partial)))
    }

    fun checkStatus() {
        viewModelScope.launch {
            _isBusy.value = true
            log("Querying status…")
            when (val r = printer.status()) {
                is PrintResult.Success -> {
                    _status.value = r.value
                    log("Status: online=${r.value.online} paper=${r.value.paperPresent} cover=${r.value.coverClosed}")
                }
                is PrintResult.Failure -> log("Status failed: ${r.error.message}")
            }
            _isBusy.value = false
        }
    }

    private inline fun run(label: String, crossinline block: suspend (PrinterConfig) -> PrintResult<Unit>) {
        viewModelScope.launch {
            val cfg = printer.currentConfig() ?: run {
                log("Not connected — cannot $label")
                return@launch
            }
            _isBusy.value = true
            log("Sending $label…")
            when (val r = block(cfg)) {
                is PrintResult.Success -> log("$label OK")
                is PrintResult.Failure -> log("$label failed: ${r.error.message}")
            }
            _isBusy.value = false
        }
    }

    // -------------------------------------------------------------- log

    fun log(line: String) {
        _log.update { (it + line).takeLast(200) }
    }

    fun clearLog() {
        _log.value = emptyList()
    }
}

/** UI-side data class so screens can mutate config locally before sending it down. */
data class UiPrinterConfig(
    val paperWidth: PaperWidth = PaperWidth.MM_80,
    val protocol: Protocol = Protocol.AUTO,
    val charsetName: String = "UTF-8",
    val bluetoothSecure: Boolean = false
) {
    fun toPrinterConfig(): PrinterConfig = PrinterConfig(
        paperWidth = paperWidth,
        protocol = protocol,
        charset = Charset.forName(charsetName),
        connectionParams = com.valt.upm.printer.domain.model.ConnectionParams(
            bluetoothSecure = bluetoothSecure
        )
    )
}
