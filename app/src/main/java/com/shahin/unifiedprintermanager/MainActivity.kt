package com.shahin.unifiedprintermanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.shahin.unifiedprintermanager.printer.BluetoothScreen
import com.shahin.unifiedprintermanager.printer.BuiltInScreen
import com.shahin.unifiedprintermanager.printer.HomeScreen
import com.shahin.unifiedprintermanager.printer.PrinterViewModel
import com.shahin.unifiedprintermanager.printer.Screen
import com.shahin.unifiedprintermanager.printer.UsbScreen
import com.shahin.unifiedprintermanager.printer.WifiScreen
import com.shahin.unifiedprintermanager.ui.theme.UnifiedPrinterManagerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UnifiedPrinterManagerTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                    Box(Modifier.padding(padding)) {
                        AppRoot()
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val vm: PrinterViewModel = viewModel()
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    when (screen) {
        Screen.Home -> HomeScreen(vm) { screen = it }
        Screen.Bluetooth -> BluetoothScreen(vm) { screen = Screen.Home }
        Screen.Usb -> UsbScreen(vm) { screen = Screen.Home }
        Screen.Wifi -> WifiScreen(vm) { screen = Screen.Home }
        Screen.BuiltIn -> BuiltInScreen(vm) { screen = Screen.Home }
    }
}
