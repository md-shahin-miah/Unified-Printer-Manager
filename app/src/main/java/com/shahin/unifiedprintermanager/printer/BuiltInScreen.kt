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
fun BuiltInScreen(vm: PrinterViewModel, onBack: () -> Unit) {
    val state by vm.connectionState.collectAsState()
    val devices by vm.devices.collectAsState()
    val log by vm.log.collectAsState()
    val status by vm.status.collectAsState()
    val busy by vm.isBusy.collectAsState()

    var config by remember { mutableStateOf(UiPrinterConfig()) }
    var selectedId by remember { mutableStateOf<String?>(null) }

    BuiltInScreenContent(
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
        onDetect = { vm.discover(ConnectionType.BUILT_IN) },
        onConnect = {
            val device = devices.firstOrNull { it.id == selectedId } ?: return@BuiltInScreenContent
            vm.connect(device, config.toPrinterConfig())
        },
        onPrintSample = vm::printBuiltInSample,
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
fun BuiltInScreenContent(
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
    onDetect: () -> Unit,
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
    val builtInDevices = devices.filter { it.connectionType == ConnectionType.BUILT_IN }
    val selected = builtInDevices.firstOrNull { it.id == selectedId }
    val isConnected = state is ConnectionState.Connected

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            AssistChip(onClick = onBack, label = { Text("← Back") })
            Text("  Built-in printer", style = MaterialTheme.typography.titleLarge)
        }

        ConnectionStateBanner(state)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("About", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Built-in printers (Sunmi, iMin, PAX, Telpo, …) are accessed through their " +
                        "vendor's AIDL service, not USB or Bluetooth. The library auto-detects which " +
                        "vendor SDK is installed on this device.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "If no devices are listed, this device has no supported integrated printer " +
                        "service, or the vendor app isn't installed.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Button(onClick = onDetect, modifier = Modifier.fillMaxWidth()) {
            Text("Detect built-in printers")
        }

        DeviceList(
            devices = builtInDevices,
            selectedId = selectedId,
            onSelect = onSelect
        )

        PrinterConfigPanel(state = config, onChange = onConfigChange)

        Button(
            enabled = !busy && selected != null && !isConnected,
            onClick = onConnect,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (selected != null) "Bind ${selected.name}" else "Detect first") }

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

private val previewBuiltInDevice = PrinterDevice(
    id = "builtin:sunmi",
    name = "Sunmi built-in printer",
    connectionType = ConnectionType.BUILT_IN,
    address = "Sunmi",
    extras = mapOf("vendor" to "Sunmi")
)

@Preview(showBackground = true, name = "Built-in — idle", heightDp = 1300)
@Composable
private fun BuiltInScreenPreviewIdle() {
    UnifiedPrinterManagerTheme {
        BuiltInScreenContent(
            state = ConnectionState.Idle,
            devices = listOf(previewBuiltInDevice),
            log = listOf("Discovering BUILT_IN…", "Discovery complete (1 devices)"),
            status = null,
            busy = false,
            config = UiPrinterConfig(),
            selectedId = previewBuiltInDevice.id,
            onBack = {}, onConfigChange = {}, onSelect = {},
            onDetect = {}, onConnect = {},
            onPrintSample = {}, onPrintText = {}, onPrintRawHex = {},
            onCheckStatus = {}, onCutPaper = {}, onOpenCashDrawer = {},
            onDisconnect = {}, onClearLog = {}
        )
    }
}

@Preview(showBackground = true, name = "Built-in — connected", heightDp = 1800)
@Composable
private fun BuiltInScreenPreviewConnected() {
    UnifiedPrinterManagerTheme {
        BuiltInScreenContent(
            state = ConnectionState.Connected(previewBuiltInDevice, PrinterConfig(paperWidth = PaperWidth.MM_58)),
            devices = listOf(previewBuiltInDevice),
            log = listOf(
                "Connecting to Sunmi built-in printer…",
                "Connected via BUILT_IN",
                "Sending built-in sample…",
                "built-in sample OK"
            ),
            status = PrinterStatus(
                reachable = true,
                online = PrinterStatus.TriState.YES,
                paperPresent = PrinterStatus.TriState.YES,
                coverClosed = PrinterStatus.TriState.YES,
                cutterOk = PrinterStatus.TriState.YES
            ),
            busy = false,
            config = UiPrinterConfig(paperWidth = PaperWidth.MM_58),
            selectedId = previewBuiltInDevice.id,
            onBack = {}, onConfigChange = {}, onSelect = {},
            onDetect = {}, onConnect = {},
            onPrintSample = {}, onPrintText = {}, onPrintRawHex = {},
            onCheckStatus = {}, onCutPaper = {}, onOpenCashDrawer = {},
            onDisconnect = {}, onClearLog = {}
        )
    }
}
