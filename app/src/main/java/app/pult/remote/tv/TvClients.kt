package app.pult.remote.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * [http] reads the TV info page on port 8001.
 * [socket] speaks only to the television the user chose. That socket uses the TV's
 * own certificate, so this client accepts it and is not used for any other host.
 */
object TvClients {
    @Volatile
    var wifiContext: Context? = null

    private val lanSockets: SocketFactory = object : SocketFactory() {
        private val base: SocketFactory = getDefault()

        override fun createSocket(): Socket = bind(base.createSocket())

        override fun createSocket(host: String, port: Int): Socket = bind(base.createSocket(host, port))

        override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket =
            bind(base.createSocket(host, port, local, localPort))

        override fun createSocket(host: InetAddress, port: Int): Socket = bind(base.createSocket(host, port))

        override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket =
            bind(base.createSocket(host, port, local, localPort))

        @Suppress("DEPRECATION")
        private fun bind(socket: Socket): Socket {
            val context = wifiContext ?: return socket
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return socket
            val wifi = manager.allNetworks.firstOrNull { network ->
                manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: return socket
            return try {
                wifi.bindSocket(socket)
                socket
            } catch (_: Exception) {
                socket
            }
        }
    }

    private val trustAll = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private val tls: SSLContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
    }

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(1500, TimeUnit.MILLISECONDS)
        .readTimeout(1500, TimeUnit.MILLISECONDS)
        .callTimeout(2500, TimeUnit.MILLISECONDS)
        .socketFactory(lanSockets)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    val socket: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .socketFactory(lanSockets)
        .followRedirects(false)
        .followSslRedirects(false)
        .sslSocketFactory(tls.socketFactory, trustAll)
        .hostnameVerifier { _, _ -> true }
        .build()
}
