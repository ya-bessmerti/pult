package app.pult.remote.tv

import app.pult.remote.model.TvInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.coroutineContext

sealed interface SessionState {
    data object Connecting : SessionState
    data object NeedAllow : SessionState
    data class Ready(val info: TvInfo, val token: String) : SessionState
    data object ForgetToken : SessionState
    data class Failed(val message: String) : SessionState
    data object Dropped : SessionState
}

/**
 * One websocket to a Samsung TV.
 * The first time, the TV asks to allow "Pult". After that the saved token connects quietly.
 * While the question is on screen the socket stays open: the allow arrives on that same socket.
 */
class TvSession(
    private val scope: CoroutineScope,
    private val onState: (SessionState) -> Unit,
) {
    @Volatile
    var ready: Boolean = false
        private set

    private var socket: SamsungSocket? = null
    private var job: Job? = null
    private var epoch = 0

    val running: Boolean
        get() = job?.isActive == true

    fun start(info: TvInfo, token: String?, allowWait: Boolean) {
        stop()
        val ticket = epoch
        onState(SessionState.Connecting)
        job = scope.launch {
            var tokenNow = token
            var stripped = false
            val deadline = System.currentTimeMillis() + if (allowWait) 50_000 else 8_000
            var lastError = "Телевизор не ответил"
            try {
                while (coroutineContext.isActive && System.currentTimeMillis() < deadline) {
                    val ports = if (info.tokenAuth) listOf(true, false) else listOf(false)
                    var reachedTv = false
                    for (secure in ports) {
                        when (
                            val result = runSocket(
                                info,
                                tokenNow,
                                secure,
                                holdMs = if (allowWait) 40_000 else 6_000,
                            )
                        ) {
                            Run.Established -> {
                                if (ticket == epoch) onState(SessionState.Dropped)
                                return@launch
                            }
                            Run.Denied -> {
                                reachedTv = true
                                lastError = "Телевизор отклонил пульт"
                                break
                            }
                            is Run.Failed -> lastError = result.message
                        }
                    }
                    if (!reachedTv || !allowWait) break
                    if (reachedTv && !tokenNow.isNullOrBlank() && !stripped) {
                        tokenNow = null
                        stripped = true
                        if (ticket == epoch) onState(SessionState.ForgetToken)
                    }
                    if (reachedTv && ticket == epoch) onState(SessionState.NeedAllow)
                    delay(1_200)
                }
                if (ticket == epoch) onState(SessionState.Failed(lastError))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (ticket == epoch) {
                    onState(SessionState.Failed(error.message ?: "сбой соединения"))
                }
            }
        }
    }

    fun send(json: String): Boolean = socket?.send(json) == true

    suspend fun awaitReady(timeoutMs: Long): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (ready) return true
            if (job?.isActive != true) return false
            delay(80)
        }
        return ready
    }

    fun stop() {
        epoch += 1
        job?.cancel()
        job = null
        ready = false
        socket?.close()
        socket = null
    }

    private suspend fun runSocket(info: TvInfo, token: String?, secure: Boolean, holdMs: Long): Run {
        val sock = SamsungSocket(TvClients.socket)
        socket = sock
        return try {
            sock.connect(info.host, secure, token)
            val started = System.currentTimeMillis()
            val deadline = started + holdMs
            var established = false
            var sawTv = false
            var prompted = false
            while (coroutineContext.isActive) {
                val waited = System.currentTimeMillis() - started
                if (!established && !prompted && waited > 8_000) {
                    return Run.Failed("нет ответа")
                }
                if (!established && System.currentTimeMillis() > deadline) {
                    return if (sawTv) Run.Denied else Run.Failed("нет ответа")
                }
                val received = withTimeoutOrNull(if (established) 60_000 else 6_000) {
                    sock.events.receiveCatching()
                }
                if (received == null) {
                    if (!established && !prompted && System.currentTimeMillis() - started > 8_000) {
                        return Run.Failed("нет ответа")
                    }
                    continue
                }
                val event = received.getOrNull() ?: return when {
                    established -> Run.Established
                    sawTv -> Run.Denied
                    else -> Run.Failed("соединение закрыто")
                }
                when (event) {
                    SocketEvent.Open -> sawTv = true
                    is SocketEvent.Message -> when (eventName(event.text)) {
                        "ms.channel.connect" -> {
                            sawTv = true
                            val fresh = tokenOf(event.text)
                            val kept = fresh.ifBlank { token.orEmpty() }
                            if (!established) {
                                established = true
                                sock.ready = true
                                ready = true
                                onState(SessionState.Ready(info, kept))
                            }
                        }
                        "ms.channel.unauthorized", "ms.channel.timeout" -> {
                            sawTv = true
                            prompted = true
                            if (!established) onState(SessionState.NeedAllow)
                            if (holdMs <= 8_000) return Run.Denied
                        }
                        else -> Unit
                    }
                    is SocketEvent.Failure -> {
                        return when {
                            established -> Run.Established
                            sawTv -> Run.Denied
                            else -> Run.Failed(event.message)
                        }
                    }
                    SocketEvent.Closed -> {
                        return when {
                            established -> Run.Established
                            sawTv -> Run.Denied
                            else -> Run.Failed("соединение закрыто")
                        }
                    }
                }
            }
            Run.Failed("отменено")
        } finally {
            sock.ready = false
            sock.close()
            if (socket === sock) {
                socket = null
                ready = false
            }
        }
    }

    private fun eventName(text: String): String =
        runCatching { JSONObject(text).optString("event") }.getOrDefault("")

    private fun tokenOf(text: String): String {
        val data = runCatching { JSONObject(text).optJSONObject("data") }.getOrNull() ?: return ""
        val raw = data.opt("token") ?: return ""
        if (raw == JSONObject.NULL) return ""
        return raw.toString()
    }

    private sealed interface Run {
        data object Established : Run
        data object Denied : Run
        data class Failed(val message: String) : Run
    }
}
