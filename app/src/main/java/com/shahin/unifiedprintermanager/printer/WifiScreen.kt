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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
fun WifiScreen(vm: PrinterViewModel, onBack: () -> Unit) {
    val state by vm.connectionState.collectAsState()
    val devices by vm.devices.collectAsState()
    val log by vm.log.collectAsState()
    val status by vm.status.collectAsState()
    val busy by vm.isBusy.collectAsState()

    var config by remember { mutableStateOf(UiPrinterConfig()) }
    var host by rememberSaveable { mutableStateOf("192.168.1.100") }
    var port by rememberSaveable { mutableStateOf("9100") }
    var selectedId by remember { mutableStateOf<String?>(null) }

    WifiScreenContent(
        state = state,
        devices = devices,
        log = log,
        status = status,
        busy = busy,
        config = config,
        host = host,
        port = port,
        selectedId = selectedId,
        onBack = onBack,
        onConfigChange = { config = it },
        onHostChange = { host = it },
        onPortChange = { port = it.filter(Char::isDigit) },
        onAddManual = {
            val p = port.toIntOrNull() ?: 9100
            val trimmed = host.trim()
            vm.addManualTcp(trimmed, p)
            selectedId = "$trimmed:$p"
        },
        onSelect = { selectedId = it.id },
        onScan = { vm.discover(ConnectionType.TCP, timeoutMs = 20_000L) },
        onStop = vm::stopDiscovery,
        onConnect = {
            val device = devices.firstOrNull { it.id == selectedId } ?: return@WifiScreenContent
            vm.connect(device, config.toPrinterConfig())
        },
        onPrintSample = vm::printWifiSample,
        onPrintText = vm::printText,
        onPrintRawHex = vm::printRawHex,
        onCheckStatus = vm::checkStatus,
        onCutPaper = vm::cutPaper,
        onOpenCashDrawer = vm::openCashDrawer,
        onDisconnect = vm::disconnect,
        onClearLog = vm::clearLog
    )
}

@Composable
fun WifiScreenContent(
    state: ConnectionState,
    devices: List<PrinterDevice>,
    log: List<String>,
    status: PrinterStatus?,
    busy: Boolean,
    config: UiPrinterConfig,
    host: String,
    port: String,
    selectedId: String?,
    onBack: () -> Unit,
    onConfigChange: (UiPrinterConfig) -> Unit,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onAddManual: () -> Unit,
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
            Text("  Wi-Fi / LAN", style = MaterialTheme.typography.titleLarge)
        }

        ConnectionStateBanner(state)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Manual entry", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = onHostChange,
                        label = { Text("Host / IP") },
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = onPortChange,
                        label = { Text("Port") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(onClick = onAddManual, modifier = Modifier.fillMaxWidth()) {
                    Text("Add to list")
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onScan, modifier = Modifier.weight(1f)) {
                Text("Scan subnet (slow)")
            }
            OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) {
                Text("Stop")
            }
        }

        DeviceList(
            devices = devices.filter { it.connectionType == ConnectionType.TCP },
            selectedId = selectedId,
            onSelect = onSelect
        )

        PrinterConfigPanel(state = config, onChange = onConfigChange)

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

private val previewTcpDevices = listOf(
    PrinterDevice(
        id = "192.168.1.100:9100",
        name = "192.168.1.100:9100",
        connectionType = ConnectionType.TCP,
        address = "192.168.1.100:9100"
    ),
    PrinterDevice(
        id = "10.0.0.42:9100",
        name = "10.0.0.42:9100",
        connectionType = ConnectionType.TCP,
        address = "10.0.0.42:9100"
    )
)

@Preview(showBackground = true, name = "Wi-Fi — idle", heightDp = 1500)
@Composable
private fun WifiScreenPreviewIdle() {
    UnifiedPrinterManagerTheme {
        WifiScreenContent(
            state = ConnectionState.Idle,
            devices = previewTcpDevices,
            log = listOf("Added 192.168.1.100:9100"),
            status = null,
            busy = false,
            config = UiPrinterConfig(),
            host = "192.168.1.100",
            port = "9100",
            selectedId = previewTcpDevices[0].id,
            onBack = {}, onConfigChange = {}, onHostChange = {}, onPortChange = {},
            onAddManual = {}, onSelect = {}, onScan = {}, onStop = {}, onConnect = {},
            onPrintSample = {}, onPrintText = {}, onPrintRawHex = {},
            onCheckStatus = {}, onCutPaper = {}, onOpenCashDrawer = {},
            onDisconnect = {}, onClearLog = {}
        )
    }
}

@Preview(showBackground = true, name = "Wi-Fi — connected", heightDp = 2000)
@Composable
private fun WifiScreenPreviewConnected() {
    val device = previewTcpDevices[0]
    UnifiedPrinterManagerTheme {
        WifiScreenContent(
            state = ConnectionState.Connected(device, PrinterConfig(paperWidth = PaperWidth.MM_80)),
            devices = previewTcpDevices,
            log = listOf(
                "Connecting to 192.168.1.100:9100…",
                "Connected via TCP",
                "Sending Wi-Fi sample…",
                "Wi-Fi sample OK"
            ),
            status = PrinterStatus(
                reachable = true,
                online = PrinterStatus.TriState.YES,
                paperPresent = PrinterStatus.TriState.YES,
                coverClosed = PrinterStatus.TriState.YES
            ),
            busy = false,
            config = UiPrinterConfig(paperWidth = PaperWidth.MM_80),
            host = "192.168.1.100",
            port = "9100",
            selectedId = device.id,
            onBack = {}, onConfigChange = {}, onHostChange = {}, onPortChange = {},
            onAddManual = {}, onSelect = {}, onScan = {}, onStop = {}, onConnect = {},
            onPrintSample = {}, onPrintText = {}, onPrintRawHex = {},
            onCheckStatus = {}, onCutPaper = {}, onOpenCashDrawer = {},
            onDisconnect = {}, onClearLog = {}
        )
    }
}
