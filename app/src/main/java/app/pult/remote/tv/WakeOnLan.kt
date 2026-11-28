package app.pult.remote.tv

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object WakeOnLan {
    fun send(mac: String, host: String) {
        val payload = magic(mac) ?: return
        DatagramSocket().use { socket ->
            socket.broadcast = true
            sendTo(socket, payload, "255.255.255.255")
            val parts = host.split('.')
            if (parts.size == 4) {
                sendTo(socket, payload, "${parts[0]}.${parts[1]}.${parts[2]}.255")
            }
        }
    }

    private fun sendTo(socket: DatagramSocket, payload: ByteArray, address: String) {
        val packet = DatagramPacket(payload, payload.size, InetAddress.getByName(address), 9)
        socket.send(packet)
    }

    fun magic(mac: String): ByteArray? {
        val hex = mac.trim().replace(":", "").replace("-", "").replace(".", "")
        if (hex.length != 12 || hex.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) {
            return null
        }
        val bytes = ByteArray(6) { index -> hex.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
        val packet = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (copy in 0 until 16) {
            bytes.copyInto(packet, destinationOffset = 6 + copy * 6)
        }
        return packet
    }
}
