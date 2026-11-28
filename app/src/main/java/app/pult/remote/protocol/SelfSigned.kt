package app.pult.remote.protocol

import java.io.ByteArrayInputStream
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** A small RSA certificate the Android TV accepts while pairing. */
object SelfSigned {
    fun rsa(commonName: String): Pair<KeyPair, X509Certificate> {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val pair = generator.generateKeyPair()
        return pair to certificate(pair, commonName)
    }

    fun certificate(pair: KeyPair, commonName: String): X509Certificate {
        val now = System.currentTimeMillis()
        val serial = ByteArray(8)
        java.security.SecureRandom().nextBytes(serial)
        serial[0] = (serial[0].toInt() and 0x7F).toByte()
        val body = sequence(
            tlv(0xA0, integer(byteArrayOf(2))),
            integer(serial),
            algorithm(),
            name(commonName),
            sequence(utc(now - DAY), utc(now + 20L * 365 * DAY)),
            name(commonName),
            (pair.public as RSAPublicKey).encoded,
        )
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(pair.private)
        signer.update(body)
        val der = sequence(body, algorithm(), bitString(signer.sign()))
        val factory = CertificateFactory.getInstance("X.509")
        return factory.generateCertificate(ByteArrayInputStream(der)) as X509Certificate
    }

    private fun name(commonName: String): ByteArray =
        sequence(tlv(0x31, sequence(oid(2, 5, 4, 3), tlv(0x13, commonName.toByteArray(Charsets.US_ASCII)))))

    private fun algorithm(): ByteArray = sequence(oid(1, 2, 840, 113549, 1, 1, 11), byteArrayOf(0x05, 0x00))

    private fun utc(millis: Long): ByteArray {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT"), Locale.US)
        calendar.timeInMillis = millis
        val text = String.format(
            Locale.US,
            "%02d%02d%02d%02d%02d%02dZ",
            calendar.get(Calendar.YEAR) % 100,
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
            calendar.get(Calendar.SECOND),
        )
        return tlv(0x17, text.toByteArray(Charsets.US_ASCII))
    }

    private fun oid(vararg arcs: Int): ByteArray {
        val body = ArrayList<Byte>()
        body.add((40 * arcs[0] + arcs[1]).toByte())
        for (arc in arcs.drop(2)) {
            val encoded = ArrayList<Byte>()
            var value = arc
            encoded.add((value and 0x7F).toByte())
            value = value ushr 7
            while (value > 0) {
                encoded.add(((value and 0x7F) or 0x80).toByte())
                value = value ushr 7
            }
            encoded.reverse()
            body.addAll(encoded)
        }
        return tlv(0x06, body.toByteArray())
    }

    private fun integer(value: ByteArray): ByteArray {
        val body = if (value.isEmpty() || value[0].toInt() and 0x80 != 0) byteArrayOf(0) + value else value
        return tlv(0x02, body)
    }

    private fun bitString(value: ByteArray): ByteArray = tlv(0x03, byteArrayOf(0) + value)

    private fun sequence(vararg parts: ByteArray): ByteArray = tlv(0x30, parts.reduce { a, b -> a + b })

    private fun tlv(tag: Int, body: ByteArray): ByteArray = byteArrayOf(tag.toByte()) + length(body.size) + body

    private fun length(size: Int): ByteArray = when {
        size < 128 -> byteArrayOf(size.toByte())
        size < 256 -> byteArrayOf(0x81.toByte(), size.toByte())
        else -> byteArrayOf(0x82.toByte(), (size shr 8).toByte(), size.toByte())
    }

    private const val DAY = 24L * 60 * 60 * 1000
}
