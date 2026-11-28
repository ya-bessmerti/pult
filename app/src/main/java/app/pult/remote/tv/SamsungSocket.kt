package app.pult.remote.tv

import kotlinx.coroutines.channels.Channel
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.util.Base64

sealed interface SocketEvent {
    data object Open : SocketEvent
    data class Message(val text: String) : SocketEvent
    data class Failure(val message: String) : SocketEvent
    data object Closed : SocketEvent
}

class SamsungSocket(private val client: OkHttpClient) {
    val events = Channel<SocketEvent>(Channel.UNLIMITED)

    @Volatile
    var ready: Boolean = false

    private var webSocket: WebSocket? = null

    fun connect(host: String, secure: Boolean, token: String?) {
        val name = URLEncoder.encode(
            Base64.getEncoder().encodeToString("Pult".toByteArray(Charsets.UTF_8)),
            "UTF-8",
        )
        val scheme = if (secure) "wss" else "ws"
        val port = if (secure) 8002 else 8001
        val tokenQuery = if (token.isNullOrBlank()) "" else "&token=" + URLEncoder.encode(token, "UTF-8")
        val url = "$scheme://$host:$port/api/v2/channels/samsung.remote.control?name=$name$tokenQuery"
        val request = Request.Builder().url(url).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                events.trySend(SocketEvent.Open)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                events.trySend(SocketEvent.Message(text))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                events.trySend(SocketEvent.Failure(t.message ?: "сбой соединения"))
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                events.trySend(SocketEvent.Closed)
            }
        })
    }

    fun send(json: String): Boolean = ready && webSocket?.send(json) == true

    fun close() {
        ready = false
        webSocket?.cancel()
        webSocket = null
        events.close()
    }
}
