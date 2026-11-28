package app.pult.remote

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pult.remote.ir.IrTransmitter
import app.pult.remote.model.Link
import app.pult.remote.model.RemoteUi
import app.pult.remote.model.Sheet
import app.pult.remote.model.TvBrand
import app.pult.remote.model.TvInfo
import app.pult.remote.protocol.Commands
import app.pult.remote.protocol.HyundaiKey
import app.pult.remote.protocol.Ipv4
import app.pult.remote.protocol.IrStyle
import app.pult.remote.protocol.RemoteKey
import app.pult.remote.store.RemoteStore
import app.pult.remote.tv.SearchResult
import app.pult.remote.tv.SessionState
import app.pult.remote.tv.TvFinder
import app.pult.remote.tv.TvProbe
import app.pult.remote.tv.TvSession
import app.pult.remote.tv.WakeOnLan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

class RemoteViewModel(app: Application) : AndroidViewModel(app) {
    private val store = RemoteStore(app)
    private val ir = IrTransmitter(app)
    private val finder = TvFinder(app)
    private val session = TvSession(viewModelScope, ::onSession)

    private val _state = MutableStateFlow(RemoteUi())
    val state: StateFlow<RemoteUi> = _state.asStateFlow()

    private val sendMutex = Mutex()
    private var searchJob: Job? = null
    private var connectGen = 0
    private var longConnect = false
    private var connectingHost: String? = null

    init {
        val saved = store.load()
        val irOn = ir.available
        val brand = store.brand()
        _state.value = if (brand == TvBrand.HYUNDAI) {
            hyundaiUi(RemoteUi(irAvailable = irOn, irStyle = store.irStyle(), saved = saved, brand = brand))
        } else {
            RemoteUi(
                irAvailable = irOn,
                irStyle = store.irStyle(),
                saved = saved,
                link = Link.None,
                status = if (saved != null) "Подключаюсь…" else "Ищу телевизор…",
                hint = "Телефон и телевизор в одной Wi-Fi сети",
                busy = saved != null,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ip = finder.localIp()
            _state.update { it.copy(phoneIp = ip) }
        }
        if (brand == TvBrand.SAMSUNG) {
            if (saved != null) connect(saved.host) else search(autoConnect = true)
        }
    }

    fun selectBrand(brand: TvBrand) {
        if (_state.value.brand == brand) return
        store.saveBrand(brand)
        searchJob?.cancel()
        longConnect = false
        connectGen += 1
        session.stop()
        if (brand == TvBrand.HYUNDAI) {
            _state.update { hyundaiUi(it.copy(brand = brand, sheet = null)) }
        } else {
            val saved = _state.value.saved
            _state.update {
                it.copy(
                    brand = brand,
                    link = Link.None,
                    busy = saved != null,
                    searching = false,
                    pendingAllow = false,
                    error = null,
                    sheet = null,
                    status = if (saved != null) "Подключаюсь…" else "Ищу телевизор…",
                    hint = "Телефон и телевизор в одной Wi-Fi сети",
                )
            }
            if (saved != null) connect(saved.host) else search(autoConnect = true)
        }
    }

    fun pressHyundai(key: HyundaiKey) {
        viewModelScope.launch {
            if (!sendMutex.tryLock()) return@launch
            try {
                if (!_state.value.irAvailable) {
                    _state.update {
                        it.copy(error = "Hyundai управляется инфракрасным портом, а в этом телефоне его нет.")
                    }
                } else {
                    emitHyundai(key)
                }
            } finally {
                sendMutex.unlock()
            }
        }
    }

    private fun hyundaiUi(base: RemoteUi): RemoteUi {
        val irOn = base.irAvailable
        return base.copy(
            brand = TvBrand.HYUNDAI,
            link = if (irOn) Link.Infrared else Link.None,
            busy = false,
            searching = false,
            pendingAllow = false,
            error = null,
            status = if (irOn) "ИК-порт" else "Нет ИК",
            hint = if (irOn) "Наведите верх телефона на Hyundai" else "В этом телефоне нет инфракрасного порта",
        )
    }

    fun press(key: RemoteKey) {
        if (_state.value.brand == TvBrand.HYUNDAI) return
        viewModelScope.launch {
            if (!sendMutex.tryLock()) return@launch
            try {
                when (val link = _state.value.link) {
                    Link.Infrared -> emitIr(key)
                    is Link.Network -> deliver(link.info, key)
                    Link.None -> {
                        if (!_state.value.busy && !_state.value.searching) search(autoConnect = true)
                        _state.update { it.copy(sheet = Sheet.Connect) }
                    }
                }
            } finally {
                sendMutex.unlock()
            }
        }
    }

    fun sendText(value: String) {
        val text = value.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            if (!sendMutex.tryLock()) return@launch
            try {
                val link = _state.value.link
                if (link !is Link.Network || !session.ready) {
                    _state.update {
                        it.copy(error = "Сначала подключите телевизор по Wi-Fi, в одной сети с телефоном.")
                    }
                } else {
                    session.send(Commands.text(text))
                }
            } finally {
                sendMutex.unlock()
            }
        }
    }

    fun search(autoConnect: Boolean = false) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.update {
                val already = it.link is Link.Network
                it.copy(
                    searching = true,
                    error = null,
                    sheet = if (autoConnect) it.sheet else Sheet.Connect,
                    status = if (already) it.status else "Ищу телевизор…",
                    hint = if (already) it.hint else "Телефон и телевизор в одной Wi-Fi сети",
                )
            }
            val ip = withContext(Dispatchers.IO) { finder.localIp() }
            when (val result = finder.search()) {
                SearchResult.NoWifi -> _state.update {
                    it.copy(
                        searching = false,
                        phoneIp = null,
                        sheet = Sheet.Connect,
                        status = "Нет Wi-Fi",
                        hint = "Подключите телефон к сети телевизора",
                        error = "Телефон не в Wi-Fi. Нужна та же сеть, что у телевизора.",
                    )
                }
                is SearchResult.Found -> {
                    _state.update { it.copy(searching = false, phoneIp = ip, found = result.tvs) }
                    when {
                        autoConnect && result.tvs.size == 1 -> connect(result.tvs.first().host)
                        result.tvs.isEmpty() -> _state.update {
                            it.copy(
                                sheet = Sheet.Connect,
                                status = if (it.link is Link.Network) it.status else "Телевизор не найден",
                                hint = "Введите IP из меню телевизора",
                                error = "В этой Wi-Fi сети телевизор не нашёлся. Включите его и введите IP.",
                            )
                        }
                        else -> _state.update {
                            it.copy(
                                sheet = Sheet.Connect,
                                status = if (it.link is Link.Network) it.status else "Выберите телевизор",
                                hint = "Найден в вашей Wi-Fi сети",
                                error = null,
                            )
                        }
                    }
                }
            }
        }
    }

    fun connect(host: String) {
        val clean = host.trim()
        if (!Ipv4.isValid(clean)) {
            _state.update { it.copy(error = "Нужен адрес вида 192.168.0.10") }
            return
        }
        val generation = ++connectGen
        longConnect = true
        connectingHost = clean
        _state.update {
            it.copy(
                busy = true,
                pendingAllow = false,
                error = null,
                status = "Подключаюсь…",
                hint = clean,
            )
        }
        viewModelScope.launch {
            val probed = withContext(Dispatchers.IO) { TvProbe.fetch(clean) }
            if (generation != connectGen) return@launch
            val known = _state.value.found.firstOrNull { it.host == clean }
                ?: _state.value.saved?.takeIf { it.host == clean }
            val info = probed ?: known ?: TvInfo(clean, "Samsung", "", "", tokenAuth = true)
            session.start(info, store.token(clean), allowWait = true)
        }
    }

    fun useInfrared() {
        if (!_state.value.irAvailable) {
            _state.update { it.copy(error = "В этом телефоне нет инфракрасного порта.") }
            return
        }
        longConnect = false
        connectGen += 1
        session.stop()
        _state.update {
            it.copy(
                link = Link.Infrared,
                busy = false,
                pendingAllow = false,
                error = null,
                status = "ИК-порт",
                hint = "Наведите верх телефона на телевизор",
                sheet = null,
            )
        }
    }

    fun disconnect() {
        longConnect = false
        connectGen += 1
        session.stop()
        _state.update {
            it.copy(
                link = Link.None,
                busy = false,
                pendingAllow = false,
                error = null,
                status = "Нет связи",
                hint = "Телефон и телевизор в одной Wi-Fi сети",
            )
        }
    }

    fun setIrStyle(style: IrStyle) {
        store.saveIrStyle(style)
        _state.update { it.copy(irStyle = style) }
    }

    fun openSheet(sheet: Sheet) {
        _state.update { it.copy(sheet = sheet, error = null) }
    }

    fun closeSheet() {
        _state.update { it.copy(sheet = null) }
    }

    private suspend fun deliver(info: TvInfo, key: RemoteKey) {
        if (session.ready) {
            session.send(Commands.click(key.ws))
            return
        }
        if (key == RemoteKey.POWER && _state.value.irAvailable) {
            emitIr(key)
            return
        }
        if (session.running) return
        longConnect = false
        connectGen += 1
        session.start(info, store.token(info.host), allowWait = false)
        val ok = session.awaitReady(6_000)
        if (!ok) {
            if (key == RemoteKey.POWER) wake(info) else {
                _state.update {
                    it.copy(error = "Телевизор не отвечает", hint = "Проверьте, что он включён")
                }
            }
            return
        }
        session.send(Commands.click(key.ws))
    }

    private suspend fun emitHyundai(key: HyundaiKey) {
        withContext(Dispatchers.IO) { ir.sendHyundai(key) }
    }

    private suspend fun emitIr(key: RemoteKey) {
        val style = _state.value.irStyle
        try {
            withContext(Dispatchers.IO) { ir.send(key, style) }
        } catch (_: Exception) {
            _state.update { it.copy(error = "ИК-порт не принял сигнал") }
        }
    }

    private fun wake(info: TvInfo) {
        if (info.mac.isBlank()) {
            _state.update {
                it.copy(hint = "Включите телевизор кнопкой на корпусе")
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { WakeOnLan.send(info.mac, info.host) }
        }
        _state.update { it.copy(hint = "Отправил включение по сети") }
    }

    private fun onSession(event: SessionState) {
        when (event) {
            SessionState.Connecting -> {
                if (!longConnect) return
                _state.update {
                    it.copy(busy = true, pendingAllow = false, error = null, status = "Подключаюсь…")
                }
            }
            SessionState.NeedAllow -> {
                _state.update {
                    it.copy(
                        busy = true,
                        pendingAllow = true,
                        error = null,
                        status = "Ждём разрешение",
                        hint = "На телевизоре нажмите «Разрешить»",
                        sheet = Sheet.Connect,
                    )
                }
            }
            is SessionState.Ready -> {
                longConnect = false
                if (event.token.isNotBlank()) store.saveToken(event.info.host, event.token)
                store.save(event.info)
                _state.update {
                    it.copy(
                        busy = false,
                        pendingAllow = false,
                        error = null,
                        link = Link.Network(event.info),
                        saved = event.info,
                        status = event.info.title,
                        hint = listOf(event.info.model, event.info.host)
                            .filter { part -> part.isNotBlank() }
                            .joinToString(" · "),
                        sheet = null,
                    )
                }
            }
            SessionState.ForgetToken -> connectingHost?.let(store::clearToken)
            is SessionState.Failed -> {
                if (longConnect) {
                    longConnect = false
                    val irOn = _state.value.irAvailable
                    _state.update {
                        it.copy(
                            busy = false,
                            pendingAllow = false,
                            link = if (irOn) Link.Infrared else Link.None,
                            status = if (irOn) "ИК-порт" else "Нет связи",
                            hint = if (irOn) {
                                "По сети не вышло, команды идут через ИК"
                            } else {
                                "Включите телевизор и проверьте, что телефон в той же сети"
                            },
                            error = if (irOn) null else event.message,
                            sheet = if (irOn) it.sheet else Sheet.Connect,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(busy = false, pendingAllow = false, error = event.message)
                    }
                }
            }
            SessionState.Dropped -> {
                _state.update {
                    if (it.link is Link.Network) {
                        it.copy(busy = false, pendingAllow = false, hint = "Связь прервалась. Нажмите кнопку ещё раз")
                    } else {
                        it.copy(busy = false, pendingAllow = false)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        session.stop()
        super.onCleared()
    }
}
