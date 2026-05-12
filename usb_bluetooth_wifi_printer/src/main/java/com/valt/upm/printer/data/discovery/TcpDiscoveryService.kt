package com.valt.upm.printer.data.discovery

import com.valt.upm.printer.domain.discovery.DiscoveryService
import com.valt.upm.printer.domain.model.ConnectionType
import com.valt.upm.printer.domain.model.PrinterDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/**
 * Discovers TCP/IP printers by sweeping the local /24 subnet for an open port 9100.
 * This is a best-effort scan — silent firewalls and odd subnets won't show up. For
 * production deployments, recommend mDNS (Bonjour) or a manual IP entry path.
 */
internal class TcpDiscoveryService(
    private val portsToProbe: List<Int> = listOf(9100, 9101, 9102, 631)
) : DiscoveryService {

    override val type: ConnectionType = ConnectionType.TCP

    override suspend fun known(): List<PrinterDevice> = emptyList()

    override fun discover(timeoutMs: Long): Flow<PrinterDevice> = flow {
        val localIps = localIpv4Addresses()
        for (local in localIps) {
            val prefix = local.substringBeforeLast('.') + "."
            val perHostTimeout = (timeoutMs / 254L).coerceAtLeast(40L).toInt()
            coroutineScope {
                val jobs = (1..254).map { host ->
                    async(Dispatchers.IO) {
                        val ip = prefix + host
                        for (port in portsToProbe) {
                            if (isPortOpen(ip, port, perHostTimeout)) {
                                return@async PrinterDevice(
                                    id = "$ip:$port",
                                    name = "$ip:$port",
                                    connectionType = ConnectionType.TCP,
                                    address = "$ip:$port"
                                )
                            }
                        }
                        null
                    }
                }
                jobs.awaitAll().filterNotNull().forEach { emit(it) }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun isPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun localIpv4Addresses(): List<String> {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList().flatMap { iface ->
                if (iface.isLoopback || !iface.isUp) emptyList()
                else iface.inetAddresses.toList()
                    .filter { !it.isLoopbackAddress && it.hostAddress?.contains(':') == false }
                    .mapNotNull { it.hostAddress }
            }
        }.getOrDefault(emptyList())
    }
}
