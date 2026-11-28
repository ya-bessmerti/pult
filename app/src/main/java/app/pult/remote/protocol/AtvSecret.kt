package app.pult.remote.protocol

import java.math.BigInteger
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey
import java.security.cert.X509Certificate

/**
 * Pairing code check for Android TV.
 * The TV shows hex(hash[0]) plus four hex characters of a nonce.
 * The hash is SHA-256 of both RSA public numbers and that nonce.
 */
object AtvSecret {
    fun digest(client: X509Certificate, server: X509Certificate, code: String): ByteArray? {
        val pin = code.trim().uppercase()
        if (pin.length != 6 || pin.any { it !in HEX }) return null
        val clientKey = client.publicKey as? RSAPublicKey ?: return null
        val serverKey = server.publicKey as? RSAPublicKey ?: return null
        val nonce = byteArrayOf(
            pin.substring(2, 4).toInt(16).toByte(),
            pin.substring(4, 6).toInt(16).toByte(),
        )
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(unsigned(clientKey.modulus))
        digest.update(unsigned(clientKey.publicExponent))
        digest.update(unsigned(serverKey.modulus))
        digest.update(unsigned(serverKey.publicExponent))
        digest.update(nonce)
        val hash = digest.digest()
        if ((hash[0].toInt() and 0xFF) != pin.substring(0, 2).toInt(16)) return null
        return hash
    }

    fun unsigned(number: BigInteger): ByteArray {
        val raw = number.toByteArray()
        var start = 0
        while (start < raw.size - 1 && raw[start] == 0.toByte()) start += 1
        return if (start == 0) raw else raw.copyOfRange(start, raw.size)
    }

    private const val HEX = "0123456789ABCDEF"
}
