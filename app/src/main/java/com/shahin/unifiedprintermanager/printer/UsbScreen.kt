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
import androidx.compose.material3.MaterialTheme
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
fun UsbScreen(vm: PrinterViewModel, onBack: () -> Unit) {
    val state by vm.connectionState.collectAsState()
    val devices by vm.devices.collectAsState()
    val log by vm.log.collectAsState()
    val status by vm.status.collectAsState()
    val busy by vm.isBusy.collectAsState()

    var config by remember { mutableStateOf(UiPrinterConfig()) }
    var selectedId by remember { mutableStateOf<String?>(null) }

    UsbScreenContent(
        state = state,
        devices = devices,
        log = log,
        status = status,
        busy = busy,
        config = config,
        selectedId = selectedId,
        onBack = onBack,
        onConfigChange = { config = it },
        onSelect = { selectedId = it.id },
        onList = { vm.discover(ConnectionType.USB) },
        onConnect = {
            val device = devices.firstOrNull { it.id == selectedId } ?: return@UsbScreenContent
            vm.connect(device, config.toPrinterConfig())
        },
        onPrintSample = vm::printUsbSample,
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
fun UsbScreenContent(
    state: ConnectionState,
    devices: List<PrinterDevice>,
    log: List<String>,
    status: PrinterStatus?,
    busy: Boolean,
    config: UiPrinterConfig,
    selectedId: String?,
    onBack: () -> Unit,
    onConfigChange: (UiPrinterConfig) -> Unit,
    onSelect: (PrinterDevice) -> Unit,
    onList: () -> Unit,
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
            Text("  USB", style = MaterialTheme.typography.titleLarge)
        }

        ConnectionStateBanner(state)

        Button(onClick = onList, modifier = Modifier.fillMaxWidth()) {
            Text("List attached USB devices")
        }
        Text(
            "USB permission is requested per-device on connect. Plug the printer in via OTG and tap List.",
            style = MaterialTheme.typography.bodySmall
        )

        DeviceList(
            devices = devices.filter { it.connectionType == ConnectionType.USB },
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

private val previewUsbDevices = listOf(
    PrinterDevice(
        id = "/dev/bus/usb/001/004",
        name = "Generic USB Printer (04b8:0202)",
        connectionType = ConnectionType.USB,
        address = "/dev/bus/usb/001/004",
        extras = mapOf("vendorId" to "04b8", "productId" to "0202")
    ),
    PrinterDevice(
        id = "/dev/bus/usb/001/005",
        name = "TM-T20III",
        connectionType = ConnectionType.USB,
        address = "/dev/bus/usb/001/005"
    )
)

@Preview(showBackground = true, name = "USB — idle", heightDp = 1200)
@Composable
private fun UsbScreenPreviewIdle() {
    UnifiedPrinterManagerTheme {
        UsbScreenContent(
            state = ConnectionState.Idle,
            devices = previewUsbDevices,
            log = listOf("Discovering USB…", "Discovery complete (2 devices)"),
            status = null,
            busy = false,
            config = UiPrinterConfig(),
            selectedId = previewUsbDevices[1].id,
            onBack = {}, onConfigChange = {}, onSelect = {},
            onList = {}, onConnect = {},
            onPrintSample = {}, onPrintText = {}, onPrintRawHex = {},
            onCheckStatus = {}, onCutPaper = {}, onOpenCashDrawer = {},
            onDisconnect = {}, onClearLog = {}
        )
    }
}

@Preview(showBackground = true, name = "USB — connected", heightDp = 1800)
@Composable
private fun UsbScreenPreviewConnected() {
    val device = previewUsbDevices[1]
    UnifiedPrinterManagerTheme {
        UsbScreenContent(
            state = ConnectionState.Connected(device, PrinterConfig()),
            devices = previewUsbDevices,
            log = listOf(
                "Connecting to TM-T20III…",
                "Connected via USB",
                "Sending USB sample…",
                "USB sample OK"
            ),
            status = PrinterStatus(
                reachable = true,
                online = PrinterStatus.TriState.YES,
                paperPresent = PrinterStatus.TriState.YES,
                coverClosed = PrinterStatus.TriState.YES,
                cutterOk = PrinterStatus.TriState.YES
            ),
            busy = false,
            config = UiPrinterConfig(paperWidth = PaperWidth.MM_80),
            selectedId = device.id,
            onBack = {}, onConfigChange = {}, onSelect = {},
            onList = {}, onConnect = {},
            onPrintSample = {}, onPrintText = {}, onPrintRawHex = {},
            onCheckStatus = {}, onCutPaper = {}, onOpenCashDrawer = {},
            onDisconnect = {}, onClearLog = {}
        )
    }
}
