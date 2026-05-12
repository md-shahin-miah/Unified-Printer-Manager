package com.valt.upm.printer.data.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterError

/**
 * Stateless permission check. Returns the first missing permission as a
 * [PrinterError.PermissionDenied], or `null` if all required runtime permissions
 * for the given connection type are granted.
 *
 * The library never requests permissions itself — that responsibility stays with
 * the consumer app so it can present rationale UI consistently with its own UX.
 */
internal object PermissionGuard {

    fun check(context: Context, type: ConnectionType): PrinterError.PermissionDenied? {
        val required = required(type)
        for (perm in required) {
            if (context.checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
                return PrinterError.PermissionDenied(perm)
            }
        }
        return null
    }

    fun required(type: ConnectionType): List<String> = when (type) {
        ConnectionType.BLUETOOTH_CLASSIC, ConnectionType.BLUETOOTH_LE -> btPermissions()
        ConnectionType.USB, ConnectionType.TCP, ConnectionType.BUILT_IN -> emptyList()
    }

    private fun btPermissions(): List<String> = if (Build.VERSION.SDK_INT >= 31) {
        listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
    } else {
        listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
}
