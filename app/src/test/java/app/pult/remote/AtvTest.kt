package app.pult.remote

import app.pult.remote.protocol.AtvMessages
import app.pult.remote.protocol.AtvSecret
import app.pult.remote.protocol.HyundaiKey
import app.pult.remote.protocol.Proto
import app.pult.remote.protocol.SelfSigned
import app.pult.remote.protocol.androidKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey

class AtvTest {
    @Test
    fun featureMaskKeepsOnlyWhatTheTvOffered() {
        assertEquals(98, AtvMessages.featuresToRequest(622))
        assertEquals(3, AtvMessages.featuresToRequest(3))
        assertEquals(AtvMessages.WANTED, AtvMessages.featuresToRequest(0))
        assertEquals(AtvMessages.WANTED, AtvMessages.featuresToRequest(1))
    }

    @Test
    fun configureUsesTheFeatureWordTheTvAlreadyOffered() {
        val fields = Proto.parse(AtvMessages.configure(98))
        val nested = Proto.parse(fields.single().bytes)
        assertEquals(98, nested.first { it.number == 1 }.varint)
        val info = Proto.parse(nested.first { it.number == 2 }.bytes)
        assertEquals("atvremote", info.first { it.number == 5 }.bytes.toString(Charsets.UTF_8))
        val active = Proto.parse(Proto.parse(AtvMessages.setActive(98)).single().bytes)
        assertEquals(98, active.single().varint)
    }

    @Test
    fun keyInjectIsAShortPress() {
        val fields = Proto.parse(AtvMessages.key(26))
        assertEquals(10, fields.single().number)
        val nested = Proto.parse(fields.single().bytes)
        assertEquals(26, nested.first { it.number == 1 }.varint)
        assertEquals(3, nested.first { it.number == 2 }.varint)
    }

    @Test
    fun pairingRequestCarriesTheClientName() {
        val fields = Proto.parse(AtvMessages.pairingRequest("Pult"))
        assertEquals(2, fields.first { it.number == 1 }.varint)
        assertEquals(200, fields.first { it.number == 2 }.varint)
        val request = Proto.parse(fields.first { it.number == 10 }.bytes)
        assertEquals("atvremote", request.first { it.number == 1 }.bytes.toString(Charsets.UTF_8))
        assertEquals("Pult", request.first { it.number == 2 }.bytes.toString(Charsets.UTF_8))
    }

    @Test
    fun secretMatchesTheCodeTheTvWouldShow() {
        val client = SelfSigned.rsa("Pult-TEST").second
        val server = SelfSigned.rsa("AndroidTV").second
        client.verify(client.publicKey)
        assertTrue(client.subjectX500Principal.name.contains("Pult-TEST"))
        val nonce = byteArrayOf(0xAB.toByte(), 0xCD.toByte())
        val hash = hashOf(client.publicKey as RSAPublicKey, server.publicKey as RSAPublicKey, nonce)
        val code = "%02X%02X%02X".format(hash[0].toInt() and 0xFF, nonce[0].toInt() and 0xFF, nonce[1].toInt() and 0xFF)
        val digest = AtvSecret.digest(client, server, code)
        assertNotNull(digest)
        assertArrayEquals(hash, digest)
        assertNull(AtvSecret.digest(client, server, "000000"))
        assertNull(AtvSecret.digest(client, server, "abc"))
    }

    @Test
    fun unsignedStripsTheSignByte() {
        assertArrayEquals(byteArrayOf(1, 0, 1), AtvSecret.unsigned(BigInteger.valueOf(65537)))
    }

    @Test
    fun hyundaiKeysUseAndroidKeycodes() {
        assertEquals(26, HyundaiKey.POWER.androidKey())
        assertEquals(7, HyundaiKey.NUM_0.androidKey())
        assertEquals(16, HyundaiKey.NUM_9.androidKey())
        assertEquals(23, HyundaiKey.ENTER.androidKey())
        assertEquals(4, HyundaiKey.BACK.androidKey())
        assertEquals(164, HyundaiKey.MUTE.androidKey())
    }

    private fun hashOf(client: RSAPublicKey, server: RSAPublicKey, nonce: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(AtvSecret.unsigned(client.modulus))
        digest.update(AtvSecret.unsigned(client.publicExponent))
        digest.update(AtvSecret.unsigned(server.modulus))
        digest.update(AtvSecret.unsigned(server.publicExponent))
        digest.update(nonce)
        return digest.digest()
    }
}
