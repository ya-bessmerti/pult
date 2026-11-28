package app.pult.remote.tv

import android.content.Context
import android.net.wifi.WifiManager
import app.pult.remote.model.TvInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.util.Collections

sealed interface SearchResult {
    data class Found(val tvs: List<TvInfo>) : SearchResult
    data object NoWifi : SearchResult
}

class TvFinder(context: Context) {
    private val app = context.applicationContext

    fun localIp(): String? = localIpv4()?.hostAddress

    suspend fun androidTvs(): SearchResult = withContext(Dispatchers.IO) {
        val local = localIpv4() ?: return@withContext SearchResult.NoWifi
        val ips = scanSubnet(local, 6466, 280)
        SearchResult.Found(
            ips.map { ip ->
                TvInfo(host = ip, name = "Hyundai", model = "", mac = "", tokenAuth = false)
            },
        )
    }

    suspend fun search(): SearchResult = withContext(Dispatchers.IO) {
        val local = localIpv4() ?: return@withContext SearchResult.NoWifi
        val ips = coroutineScope {
            val fromSsdp = async { ssdp() }
            val fromScan = async { scanSubnet(local, 8001, 280) }
            (fromSsdp.await() + fromScan.await()).distinct()
        }
        val tvs = coroutineScope {
            ips.map { ip -> async { TvProbe.fetch(ip) } }.awaitAll().filterNotNull()
        }
        SearchResult.Found(tvs.distinctBy { it.host })
    }

    private fun localIpv4(): Inet4Address? {
        val interfaces = try {
            Collections.list(NetworkInterface.getNetworkInterfaces())
        } catch (_: Exception) {
            emptyList()
        }
        return interfaces
            .asSequence()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { Collections.list(it.inetAddresses).asSequence() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
    }

    private fun ssdp(): List<String> {
        val targets = listOf(
            "urn:samsung.com:device:RemoteControlReceiver:1",
            "urn:dial-multiscreen-org:service:dial:1",
        )
        val wifi = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createMulticastLock("pult")?.apply { setReferenceCounted(false) }
        val found = linkedSetOf<String>()
        try {
            lock?.acquire()
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 400
                targets.forEach { target ->
                    val payload = searchMessage(target).toByteArray()
                    val packet = DatagramPacket(
                        payload,
                        payload.size,
                        InetAddress.getByName("239.255.255.250"),
                        1900,
                    )
                    socket.send(packet)
                }
                val deadline = System.currentTimeMillis() + 2_500
                val buffer = ByteArray(2048)
                while (System.currentTimeMillis() < deadline) {
                    val incoming = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(incoming)
                    } catch (_: Exception) {
                        continue
                    }
                    val text = String(incoming.data, 0, incoming.length, Charsets.UTF_8)
                    val interesting = text.contains("samsung", ignoreCase = true) ||
                        text.contains("Tizen", ignoreCase = true) ||
                        text.contains("RemoteControlReceiver", ignoreCase = true) ||
                        text.contains("dial", ignoreCase = true)
                    if (!interesting) continue
                    val location = header(text, "LOCATION")
                    val host = location?.let { runCatching { URI(it).host }.getOrNull() }
                        ?: incoming.address?.hostAddress
                    if (!host.isNullOrBlank() && ':' !in host) found += host
                }
            }
        } catch (_: Exception) {
            return found.toList()
        } finally {
            if (lock?.isHeld == true) lock.release()
        }
        return found.toList()
    }

    private suspend fun scanSubnet(local: Inet4Address, port: Int, timeoutMs: Int): List<String> = coroutineScope {
        val address = local.hostAddress ?: return@coroutineScope emptyList()
        val prefix = address.substringBeforeLast('.')
        val self = address.substringAfterLast('.').toIntOrNull()
        (1..254)
            .filter { it != self }
            .map { host ->
                async(Dispatchers.IO) {
                    val ip = "$prefix.$host"
                    if (portOpen(ip, port, timeoutMs)) ip else null
                }
            }
            .awaitAll()
            .filterNotNull()
    }

    private fun portOpen(ip: String, port: Int, timeoutMs: Int): Boolean =
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }

    private fun searchMessage(target: String) = buildString {
        append("M-SEARCH * HTTP/1.1\r\n")
        append("HOST: 239.255.255.250:1900\r\n")
        append("MAN: \"ssdp:discover\"\r\n")
        append("MX: 2\r\n")
        append("ST: $target\r\n")
        append("\r\n")
    }

    private fun header(message: String, name: String): String? =
        message.lineSequence()
            .firstOrNull { it.startsWith("$name:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
}
