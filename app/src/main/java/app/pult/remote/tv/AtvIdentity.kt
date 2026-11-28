package app.pult.remote.tv

import android.content.Context
import app.pult.remote.protocol.SelfSigned
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManager
import javax.net.ssl.KeyManagerFactory

/** The client certificate the TV remembers after pairing. One per install. */
class AtvIdentity(context: Context) {
    private val file = File(context.applicationContext.filesDir, "atv.p12")
    private val password = "pult-atv".toCharArray()

    @Volatile
    private var cached: Material? = null

    data class Material(
        val certificate: X509Certificate,
        val keyManagers: Array<KeyManager>,
    )

    fun material(): Material {
        cached?.let { return it }
        return synchronized(this) {
            cached?.let { return it }
            val store = KeyStore.getInstance("PKCS12")
            if (file.exists()) {
                file.inputStream().use { store.load(it, password) }
            } else {
                val (pair, certificate) = SelfSigned.rsa(uniqueName())
                store.load(null, null)
                store.setKeyEntry("pult", pair.private, password, arrayOf(certificate))
                file.outputStream().use { store.store(it, password) }
            }
            val certificate = store.getCertificate("pult") as X509Certificate
            val factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            factory.init(store, password)
            Material(certificate, factory.keyManagers).also { cached = it }
        }
    }

    fun certificate(): X509Certificate = material().certificate

    private fun uniqueName(): String {
        val bytes = ByteArray(4)
        SecureRandom().nextBytes(bytes)
        return "Pult-" + bytes.joinToString("") { "%02X".format(it) }
    }
}
