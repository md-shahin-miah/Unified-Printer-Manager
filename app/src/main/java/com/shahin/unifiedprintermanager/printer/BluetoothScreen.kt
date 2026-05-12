package com.shahin.unifiedprintermanager.printer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.shahin.unifiedprintermanager.ui.theme.UnifiedPrinterManagerTheme
import com.valt.upm.printer.domain.model.ConnectionState
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PaperWidth
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus

@Composable
fun BluetoothScreen(vm: PrinterViewModel, onBack: () -> Unit) {
    val state by vm.connectionState.collectAsState()
    val devices by vm.devices.collectAsState()
    val log by vm.log.collectAsState()
    val status by vm.status.collectAsState()
    val busy by vm.isBusy.collectAsState()

    var btMode by remember { mutableStateOf(ConnectionType.BLUETOOTH_CLASSIC) }
    var config by remember { mutableStateOf(UiPrinterConfig()) }
    var selectedId by remember { mutableStateOf<String?>(null) }

    BluetoothPermissionGate(onDenied = { vm.log("Permission denied: $it") }) {
        BluetoothScreenContent(
            state = state,
            devices = devices,
            log = log,
            status = status,
            busy = busy,
            btMode = btMode,
            config = config,
            selectedId = selectedId,
            onBack = onBack,
            onBtModeChange = { btMode = it },
            onConfigChange = { config = it },
            onSelect = { selectedId = it.id },
            onScan = { vm.discover(btMode) },
            onStop = vm::stopDiscovery,
            onConnect = {
                val device = devices.firstOrNull { it.id == selectedId } ?: return@BluetoothScreenContent
                vm.connect(device, config.toPrinterConfig())
            },
            onPrintSample = vm::printBluetoothSample,
            onPrintText = vm::printText,
            onPrintRawHex = vm::printRawHex,
            onCheckStatus = vm::checkStatus,
            onCutPaper = vm::cutPaper,
            onOpenCashDrawer = vm::openCashDrawer,
            onDisconnect = vm::disconnect,
            onClearLog = vm::clearLog
        )
    }
}

@Composable
fun BluetoothScreenContent(
    state: ConnectionState,
    devices: List<PrinterDevice>,
    log: List<String>,
    status: PrinterStatus?,
    busy: Boolean,
    btMode: ConnectionType,
    config: UiPrinterConfig,
    selectedId: String?,
    onBack: () -> Unit,
    onBtModeChange: (ConnectionType) -> Unit,
    onConfigChange: (UiPrinterConfig) -> Unit,
    onSelect: (PrinterDevice) -> Unit,
    onScan: () -> Unit,
    onStop: () -> Unit,
    onConnect: () -> Unit,
    onPrintSample: () -> Unit,
    onPrintText: (String) -> Unit,
    onPrintRawHex: (String) -> Unit,
    onCheckStatus: () -> Unit,
    onCutPaper: (Boolean) -> Unit,
    onOpenCashDrawer: () -> Unit,
    onDisconnect: () -> Unit,
    onClearLog: () -> Unit
) {
    val selected = devices.firstOrNull { it.id == selectedId }
    val isConnected = state is ConnectionState.Connected

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            AssistChip(onClick = onBack, label = { Text("← Back") })
            Text("  Bluetooth", style = MaterialTheme.typography.titleLarge)
        }

        ConnectionStateBanner(state)

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = btMode == ConnectionType.BLUETOOTH_CLASSIC,
                onClick = { onBtModeChange(ConnectionType.BLUETOOTH_CLASSIC) },
                label = { Text("Classic SPP") }
            )
            FilterChip(
                selected = btMode == ConnectionType.BLUETOOTH_LE,
                onClick = { onBtModeChange(ConnectionType.BLUETOOTH_LE) },
                label = { Text("BLE") }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onScan, modifier = Modifier.weight(1f)) { Text("Scan") }
            OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) { Text("Stop") }
        }

        DeviceList(
            devices = devices.filter { it.connectionType == btMode },
            selectedId = selectedId,
            onSelect = onSelect
        )

        PrinterConfigPanel(
            state = config,
            onChange = onConfigChange,
            showBluetoothSecure = btMode == ConnectionType.BLUETOOTH_CLASSIC
        )

        Button(
            enabled = !busy && selected != null && !isConnected,
            onClick = onConnect,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (selected != null) "Connect to ${selected.name}" else "Select a device") }

        if (isConnected) {
            PrintActionsPanel(
                enabled = !busy,
                onPrintSample = onPrintSample,
                onPrintText = onPrintText,
                onPrintRawHex = onPrintRawHex,
                onCheckStatus = onCheckStatus,
                onCutPaper = onCutPaper,
                onOpenCashDrawer = onOpenCashDrawer,
                onDisconnect = onDisconnect
            )
            StatusPanel(status)
        }

        LogPanel(log = log, onClear = onClearLog)
    }
}

// ----------------------------------------------------------------- previews

private val previewBtDevices = listOf(
    PrinterDevice(
        id = "AA:BB:CC:DD:EE:01",
        name = "Thermal-58",
        connectionType = ConnectionType.BLUETOOTH_CLASSIC,
        isPaired = true
    ),
    PrinterDevice(
        id = "AA:BB:CC:DD:EE:02",
        name = "RPP02N",
        connectionType = ConnectionType.BLUETOOTH_CLASSIC,
        rssi = -68
    ),
    PrinterDevice(
        id = "11:22:33:44:55:66",
        name = "BLE-Printer",
        connectionType = ConnectionType.BLUETOOTH_LE,
        rssi = -54
    )
)

@Preview(showBackground = true, name = "Bluetooth — idle", heightDp = 1400)
@Composable
private fun BluetoothScreenPreviewIdle() {
    UnifiedPrinterManagerTheme {
        BluetoothScreenContent(
            state = ConnectionState.Idle,
            devices = previewBtDevices,
            log = listOf(
                "Discovering BLUETOOTH_CLASSIC…",
                "Discovery complete (2 devices)"
            ),
            status = null,
            busy = false,
            btMode = ConnectionType.BLUETOOTH_CLASSIC,
            config = UiPrinterConfig(),
            selectedId = "AA:BB:CC:DD:EE:01",
            onBack = {}, onBtModeChange = {}, onConfigChange = {}, onSelect = {},
            onScan = {}, onStop = {}, onConnect = {},
            onPrintSample = {}, onPrintText = {}, onPrintRawHex = {},
            onCheckStatus = {}, onCutPaper = {}, onOpenCashDrawer = {},
            onDisconnect = {}, onClearLog = {}
        )
    }
}

@Preview(showBackground = true, name = "Bluetooth — connected", heightDp = 1800)
@Composable
private fun BluetoothScreenPreviewConnected() {
    val connectedDevice = previewBtDevices[0]
    UnifiedPrinterManagerTheme {
        BluetoothScreenContent(
            state = ConnectionState.Connected(connectedDevice, PrinterConfig(paperWidth = PaperWidth.MM_58)),
            devices = previewBtDevices,
            log = listOf(
                "Connecting to Thermal-58…",
                "Connected via BLUETOOTH_CLASSIC",
                "Sending Bluetooth sample…",
                "Bluetooth sample OK"
            ),
            status = PrinterStatus(
                reachable = true,
                online = PrinterStatus.TriState.YES,
                paperPresent = PrinterStatus.TriState.YES,
                coverClosed = PrinterStatus.TriState.YES
            ),
            busy = false,
            btMode = ConnectionType.BLUETOOTH_CLASSIC,
            config = UiPrinterConfig(paperWidth = PaperWidth.MM_58),
            selectedId = connectedDevice.id,
            onBack = {}, onBtModeChange = {}, onConfigChange = {}, onSelect = {},
            onScan = {}, onStop = {}, onConnect = {},
            onPrintSample = {}, onPrintText = {}, onPrintRawHex = {},
            onCheckStatus = {}, onCutPaper = {}, onOpenCashDrawer = {},
            onDisconnect = {}, onClearLog = {}
        )
    }
}
