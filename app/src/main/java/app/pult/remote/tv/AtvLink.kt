package app.pult.remote.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.pult.remote.protocol.AtvMessages
import app.pult.remote.protocol.AtvSecret
import app.pult.remote.protocol.Proto
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

sealed interface AtvConnect {
    data object Ready : AtvConnect
    data object NeedPair : AtvConnect
    data object Offline : AtvConnect
}

sealed interface AtvPair {
    data object CodeReady : AtvPair
    data object Unreachable : AtvPair
    data object Rejected : AtvPair
}

/**
 * Android TV Remote v2: pair on 6467, then send keys on 6466.
 * The TV shows a six-character code the first time.
 */
class AtvLink(context: Context) {
    private val app = context.applicationContext
    private val identity = AtvIdentity(app)

    @Volatile
    var ready: Boolean = false
        private set

    @Volatile
    var screenOn: Boolean = false
        private set

    var onDropped: (() -> Unit)? = null
    var onScreen: ((Boolean) -> Unit)? = null

    private val writeLock = Any()
    private val life = Any()
    private var command: SSLSocket? = null
    private var pairing: SSLSocket? = null
    private var reader: Thread? = null
    @Volatile
    private var epoch = 0

    @Volatile
    private var intLength = false

    @Volatile
    private var closing = false

    fun connect(host: String): AtvConnect {
        val ticket = synchronized(life) {
            epoch += 1
            dropSockets()
            epoch
        }
        intLength = false
        val socket = try {
            handshake(host, COMMAND_PORT)
        } catch (_: SSLException) {
            return AtvConnect.NeedPair
        } catch (_: Exception) {
            return AtvConnect.Offline
        }
        val opened = CountDownLatch(1)
        val sawConfigure = AtomicBoolean(false)
        var accepted = false
        synchronized(life) {
            if (ticket != epoch) {
                try {
                    socket.close()
                } catch (_: Exception) {
                }
                return AtvConnect.Offline
            }
            command = socket
            reader = thread(name = "atv", isDaemon = true) {
                commandLoop(socket, ticket, opened, sawConfigure) { accepted = true }
            }
        }
        val finished = opened.await(8, TimeUnit.SECONDS)
        if (accepted && finished && ticket == epoch) return AtvConnect.Ready
        if (ticket == epoch) close()
        // The port answered. The TV is there, it just has not accepted this phone yet.
        return AtvConnect.NeedPair
    }

    fun beginPair(host: String): AtvPair {
        val ticket = synchronized(life) {
            epoch += 1
            dropSockets()
            epoch
        }
        intLength = false
        val socket = try {
            handshake(host, PAIR_PORT)
        } catch (_: Exception) {
            return AtvPair.Unreachable
        }
        synchronized(life) {
            if (ticket != epoch) {
                try {
                    socket.close()
                } catch (_: Exception) {
                }
                return AtvPair.Unreachable
            }
            pairing = socket
        }
        val readyForCode = try {
            write(socket, AtvMessages.pairingRequest("Pult"))
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8)
            var paired = false
            while (System.nanoTime() < deadline && !paired) {
                val left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()).toInt().coerceAtLeast(1)
                val message = readFrame(socket, left) ?: break
                val fields = Proto.parse(message)
                val status = fields.firstOrNull { it.number == 2 }?.varint
                if (status != null && status != 200L) break
                when {
                    fields.any { it.number == 11 } -> write(socket, AtvMessages.options())
                    fields.any { it.number == 20 } -> write(socket, AtvMessages.configuration())
                    fields.any { it.number == 31 } -> paired = true
                    else -> break
                }
            }
            paired
        } catch (_: Exception) {
            false
        }
        if (!readyForCode) {
            try {
                socket.close()
            } catch (_: Exception) {
            }
            if (pairing === socket) pairing = null
            return AtvPair.Rejected
        }
        return AtvPair.CodeReady
    }

    fun finishPair(code: String): Boolean {
        val socket = pairing ?: return false
        return try {
            val peer = socket.session.peerCertificates.firstOrNull() as? X509Certificate ?: return false
            val digest = AtvSecret.digest(identity.certificate(), peer, code) ?: return false
            write(socket, AtvMessages.secret(digest))
            val message = readFrame(socket, 8_000) ?: return false
            val fields = Proto.parse(message)
            val status = fields.firstOrNull { it.number == 2 }?.varint
            status == 200L && fields.any { it.number == 41 }
        } catch (_: Exception) {
            false
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
            if (pairing === socket) pairing = null
        }
    }

    fun key(code: Int): Boolean {
        val socket = command ?: return false
        if (!ready) return false
        return try {
            write(socket, AtvMessages.key(code))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun close() {
        synchronized(life) {
            epoch += 1
            closing = true
            dropSockets()
            closing = false
        }
    }

    private fun dropSockets() {
        ready = false
        val current = reader
        reader = null
        try {
            command?.close()
        } catch (_: Exception) {
        }
        try {
            pairing?.close()
        } catch (_: Exception) {
        }
        command = null
        pairing = null
        current?.interrupt()
    }

    private fun commandLoop(
        socket: SSLSocket,
        ticket: Int,
        opened: CountDownLatch,
        sawConfigure: AtomicBoolean,
        onReady: () -> Unit,
    ) {
        var becameReady = false
        var features = AtvMessages.WANTED
        try {
            while (!socket.isClosed && !Thread.currentThread().isInterrupted && ticket == epoch) {
                val message = try {
                    readFrame(socket, 20_000)
                } catch (_: java.net.SocketTimeoutException) {
                    continue
                } ?: break
                val fields = Proto.parse(message)
                when (fields.firstOrNull()?.number) {
                    1 -> {
                        sawConfigure.set(true)
                        val offered = Proto.parse(fields.first().bytes).firstOrNull { it.number == 1 }?.varint?.toInt() ?: 0
                        features = AtvMessages.featuresToRequest(offered)
                        write(socket, AtvMessages.configure(features))
                    }
                    2 -> {
                        write(socket, AtvMessages.setActive(features))
                        if (ticket == epoch && !becameReady) {
                            ready = true
                            becameReady = true
                            onReady()
                            opened.countDown()
                        }
                    }
                    40 -> {
                        val started = Proto.parse(fields.first().bytes).firstOrNull { it.number == 1 }?.varint == 1L
                        screenOn = started
                        onScreen?.invoke(started)
                        if (ticket == epoch && !becameReady) {
                            ready = true
                            becameReady = true
                            onReady()
                            opened.countDown()
                        }
                    }
                    8 -> {
                        val nested = Proto.parse(fields.first().bytes)
                        val first = nested.firstOrNull { it.number == 1 }?.varint?.toInt() ?: 0
                        write(socket, AtvMessages.ping(first, null))
                    }
                    3 -> break
                }
            }
        } catch (_: Exception) {
        } finally {
            if (ticket == epoch) ready = false
            opened.countDown()
            if (becameReady && ticket == epoch) onDropped?.invoke()
        }
    }

    private fun handshake(host: String, port: Int): SSLSocket {
        val material = identity.material()
        val trust = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        val context = SSLContext.getInstance("TLS")
        context.init(material.keyManagers, trust, SecureRandom())
        val socket = context.socketFactory.createSocket() as SSLSocket
        bindWifi(socket)
        try {
            socket.connect(InetSocketAddress(host, port), 5_000)
        } catch (error: Exception) {
            try {
                socket.close()
            } catch (_: Exception) {
            }
            throw error
        }
        try {
            socket.soTimeout = 8_000
            val protocols = socket.supportedProtocols.filter { it == "TLSv1.2" || it == "TLSv1.3" }
            if (protocols.isNotEmpty()) socket.enabledProtocols = protocols.toTypedArray()
            val params = socket.sslParameters
            params.endpointIdentificationAlgorithm = null
            socket.sslParameters = params
            socket.startHandshake()
        } catch (error: Exception) {
            try {
                socket.close()
            } catch (_: Exception) {
            }
            if (error is SSLException) throw error
            throw SSLHandshakeException("Телевизор закрыл защищённое соединение").apply { initCause(error) }
        }
        return socket
    }

    private fun bindWifi(socket: Socket) {
        val manager = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val wifi = manager.allNetworks.firstOrNull { network ->
            manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return
        try {
            wifi.bindSocket(socket)
        } catch (_: Exception) {
        }
    }

    private fun write(socket: SSLSocket, message: ByteArray) {
        val framed = if (intLength) {
            val size = message.size
            byteArrayOf(
                (size ushr 24).toByte(),
                (size ushr 16).toByte(),
                (size ushr 8).toByte(),
                size.toByte(),
            ) + message
        } else {
            Proto.frame(message)
        }
        synchronized(writeLock) {
            val output = socket.outputStream
            output.write(framed)
            output.flush()
        }
    }

    private fun readFrame(socket: SSLSocket, timeoutMs: Int): ByteArray? {
        socket.soTimeout = timeoutMs
        return readFrame(socket.inputStream)
    }

    private fun readFrame(input: InputStream): ByteArray? {
        val first = input.read()
        if (first < 0) return null
        val length = if (first == 0) {
            intLength = true
            val rest = ByteArray(3)
            if (!readFully(input, rest)) return null
            ((rest[0].toInt() and 0xFF) shl 16) or
                ((rest[1].toInt() and 0xFF) shl 8) or
                (rest[2].toInt() and 0xFF)
        } else {
            readVarintRest(input, first)
        } ?: return null
        if (length == 0 || length > 65_536) return null
        val buffer = ByteArray(length)
        if (!readFully(input, buffer)) return null
        return buffer
    }

    private fun readFully(input: InputStream, buffer: ByteArray): Boolean {
        var offset = 0
        while (offset < buffer.size) {
            val count = input.read(buffer, offset, buffer.size - offset)
            if (count < 0) return false
            offset += count
        }
        return true
    }

    private fun readVarintRest(input: InputStream, first: Int): Int? {
        var result = first and 0x7F
        var bits = first
        var shift = 7
        while (bits and 0x80 != 0 && shift < 32) {
            bits = input.read()
            if (bits < 0) return null
            result = result or ((bits and 0x7F) shl shift)
            shift += 7
        }
        return result
    }

    private companion object {
        const val COMMAND_PORT = 6466
        const val PAIR_PORT = 6467
    }
}
