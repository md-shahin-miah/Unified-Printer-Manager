package com.shahin.unifiedprintermanager.printer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.shahin.unifiedprintermanager.ui.theme.UnifiedPrinterManagerTheme
import com.valt.upm.printer.domain.model.ConnectionState
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PaperWidth
import com.valt.upm.printer.domain.model.PrinterConfig
import com.valt.upm.printer.domain.model.PrinterDevice

@Composable
fun HomeScreen(vm: PrinterViewModel, onNavigate: (Screen) -> Unit) {
    val state by vm.connectionState.collectAsState()
    HomeScreenContent(state = state, onNavigate = onNavigate)
}

@Composable
fun HomeScreenContent(
    state: ConnectionState,
    onNavigate: (Screen) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Unified Printer Manager", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Test the library across three transports. The active connection is shared — connecting on one screen shows up on the others.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        ConnectionStateBanner(state)
        Spacer(Modifier.height(8.dp))
        Button(modifier = Modifier.fillMaxWidth(), onClick = { onNavigate(Screen.Bluetooth) }) {
            Text("Bluetooth (Classic + BLE)")
        }
        Button(modifier = Modifier.fillMaxWidth(), onClick = { onNavigate(Screen.Usb) }) {
            Text("USB")
        }
        Button(modifier = Modifier.fillMaxWidth(), onClick = { onNavigate(Screen.Wifi) }) {
            Text("Wi-Fi / LAN (TCP)")
        }
        Button(modifier = Modifier.fillMaxWidth(), onClick = { onNavigate(Screen.BuiltIn) }) {
            Text("Built-in (Sunmi / iMin / …)")
        }
        if (state is ConnectionState.Connected) {
            Text(
                "Currently connected via ${state.connectionType}.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

// ----------------------------------------------------------------- previews

@Preview(showBackground = true, name = "Home — idle")
@Composable
private fun HomeScreenPreviewIdle() {
    UnifiedPrinterManagerTheme {
        HomeScreenContent(state = ConnectionState.Idle, onNavigate = {})
    }
}

@Preview(showBackground = true, name = "Home — connected")
@Composable
private fun HomeScreenPreviewConnected() {
    UnifiedPrinterManagerTheme {
        HomeScreenContent(
            state = ConnectionState.Connected(
                device = PrinterDevice(
                    id = "AA:BB:CC:DD:EE:FF",
                    name = "Thermal-80",
                    connectionType = ConnectionType.BLUETOOTH_CLASSIC
                ),
                config = PrinterConfig(paperWidth = PaperWidth.MM_80)
            ),
            onNavigate = {}
        )
    }
}
