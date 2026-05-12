package com.shahin.unifiedprintermanager.printer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Action buttons rendered once a connection is established. Reused by all 3 screens.
 */
@Composable
fun PrintActionsPanel(
    enabled: Boolean,
    onPrintSample: () -> Unit,
    onPrintText: (String) -> Unit,
    onPrintRawHex: (String) -> Unit,
    onCheckStatus: () -> Unit,
    onCutPaper: (Boolean) -> Unit,
    onOpenCashDrawer: () -> Unit,
    onDisconnect: () -> Unit
) {
    var customText by rememberSaveable { mutableStateOf("Hello from UPM!\nLine 2") }
    var rawHex by rememberSaveable { mutableStateOf("1B 40 48 69 0A") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Actions", style = MaterialTheme.typography.titleSmall)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = enabled, onClick = onPrintSample, modifier = Modifier.weight(1f)) {
                    Text("Print sample")
                }
                OutlinedButton(enabled = enabled, onClick = onCheckStatus, modifier = Modifier.weight(1f)) {
                    Text("Status")
                }
            }

            OutlinedTextField(
                value = customText,
                onValueChange = { customText = it },
                label = { Text("Custom text") },
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                enabled = enabled && customText.isNotBlank(),
                onClick = { onPrintText(customText) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Print text") }

            OutlinedTextField(
                value = rawHex,
                onValueChange = { rawHex = it },
                label = { Text("Raw hex bytes (space-separated)") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                enabled = enabled,
                onClick = { onPrintRawHex(rawHex) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Send raw bytes") }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(
                    onClick = { if (enabled) onCutPaper(true) },
                    label = { Text("Partial cut") }
                )
                AssistChip(
                    onClick = { if (enabled) onCutPaper(false) },
                    label = { Text("Full cut") }
                )
                AssistChip(
                    onClick = { if (enabled) onOpenCashDrawer() },
                    label = { Text("Cash drawer") }
                )
            }

            OutlinedButton(
                enabled = enabled,
                onClick = onDisconnect,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Disconnect") }
        }
    }
}
