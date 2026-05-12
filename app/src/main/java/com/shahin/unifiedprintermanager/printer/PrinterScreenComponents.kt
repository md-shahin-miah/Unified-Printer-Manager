package com.shahin.unifiedprintermanager.printer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.valt.upm.printer.domain.model.ConnectionState
import com.valt.upm.printer.domain.model.PaperWidth
import com.valt.upm.printer.domain.model.PrinterDevice
import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.model.Protocol

@Composable
fun ConnectionStateBanner(state: ConnectionState) {
    val (label, color) = when (state) {
        ConnectionState.Idle -> "Idle" to Color(0xFF9E9E9E)
        is ConnectionState.Connecting -> "Connecting to ${state.device.name}…" to Color(0xFFFFA000)
        is ConnectionState.Connected -> "Connected: ${state.device.name} · ${state.connectionType} · ${state.config.protocol}" to Color(0xFF2E7D32)
        is ConnectionState.Disconnecting -> "Disconnecting…" to Color(0xFFFFA000)
        is ConnectionState.Failed -> "Failed: ${state.error.message}" to Color(0xFFC62828)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(color, RoundedCornerShape(6.dp))
            .padding(12.dp)
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun PrinterConfigPanel(
    state: UiPrinterConfig,
    onChange: (UiPrinterConfig) -> Unit,
    showBluetoothSecure: Boolean = false
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Config", style = MaterialTheme.typography.titleSmall)

            Text("Paper width", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = state.paperWidth == PaperWidth.MM_58,
                    onClick = { onChange(state.copy(paperWidth = PaperWidth.MM_58)) },
                    label = { Text("58 mm") }
                )
                FilterChip(
                    selected = state.paperWidth == PaperWidth.MM_80,
                    onClick = { onChange(state.copy(paperWidth = PaperWidth.MM_80)) },
                    label = { Text("80 mm") }
                )
            }

            Text(
                "Protocol — leave on AUTO to let the library detect from the device",
                style = MaterialTheme.typography.labelMedium
            )
            // Two stable rows of 3 chips each — avoids FlowRow ABI fragility across
            // Compose foundation versions on older Android OEM images.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Protocol.entries.chunked(3).forEach { rowChips ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowChips.forEach { p ->
                            FilterChip(
                                selected = state.protocol == p,
                                onClick = { onChange(state.copy(protocol = p)) },
                                label = { Text(p.name) }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.charsetName,
                onValueChange = { onChange(state.copy(charsetName = it)) },
                label = { Text("Charset (UTF-8 / GBK / Shift_JIS …)") },
                modifier = Modifier.fillMaxWidth()
            )

            if (showBluetoothSecure) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Switch(
                        checked = state.bluetoothSecure,
                        onCheckedChange = { onChange(state.copy(bluetoothSecure = it)) }
                    )
                    Text("Secure RFCOMM (off = insecure, works on more devices)")
                }
            }
        }
    }
}

@Composable
fun DeviceList(
    devices: List<PrinterDevice>,
    selectedId: String?,
    onSelect: (PrinterDevice) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("Devices (${devices.size})", style = MaterialTheme.typography.titleSmall)
            if (devices.isEmpty()) {
                Text("No devices yet — tap Scan or List.", style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                    items(devices, key = { it.id }) { d ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(d) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = d.id == selectedId,
                                onClick = { onSelect(d) },
                                label = { Text(if (d.id == selectedId) "•" else " ") }
                            )
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(d.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${d.id}${d.rssi?.let { " · ${it}dBm" } ?: ""}${if (d.isPaired) " · paired" else ""}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
fun StatusPanel(status: PrinterStatus?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Last status", style = MaterialTheme.typography.titleSmall)
            if (status == null) {
                Text("None — tap Status to query.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("reachable: ${status.reachable}")
                Text("online: ${status.online}")
                Text("paper: ${status.paperPresent}")
                Text("cover: ${status.coverClosed}")
                Text("cutter: ${status.cutterOk}")
                Text("overheated: ${status.overheated}")
                Text("voltage: ${status.voltageOk}")
                status.rawAsbBytes?.let {
                    Text(
                        "raw: " + it.joinToString(" ") { b -> "%02X".format(b.toInt() and 0xFF) },
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
fun LogPanel(log: List<String>, onClear: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text("Log", style = MaterialTheme.typography.titleSmall)
                AssistChip(onClick = onClear, label = { Text("Clear") })
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                    .padding(8.dp)
            ) {
                items(log) { line ->
                    Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
