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
import app.pult.remote.protocol.androidKey
import app.pult.remote.store.RemoteStore
import app.pult.remote.tv.AtvConnect
import app.pult.remote.tv.AtvLink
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
    private val atv = AtvLink(app)
    private var pairingHost: String? = null

    private val _state = MutableStateFlow(RemoteUi())
    val state: StateFlow<RemoteUi> = _state.asStateFlow()

    private val sendMutex = Mutex()
    private var searchJob: Job? = null
    private var hyundaiJob: Job? = null
    private var connectGen = 0
    private var hyundaiGen = 0
    private var longConnect = false
    private var connectingHost: String? = null

    init {
        atv.onScreen = { on ->
            _state.update { current ->
                if (current.brand != TvBrand.HYUNDAI || !current.atvReady) {
                    current
                } else {
                    current.copy(atvOn = on)
                }
            }
        }
        atv.onDropped = {
            _state.update { current ->
                if (current.brand != TvBrand.HYUNDAI || !current.atvReady) {
                    current
                } else {
                    current.copy(
                        atvReady = false,
                        status = "Связь прервалась",
                        hint = "Нажмите шестерёнку и подключитесь снова",
                    )
                }
            }
        }
        val saved = store.load()
        val irOn = ir.available
        val brand = store.brand()
        _state.value = if (brand == TvBrand.HYUNDAI) {
            hyundaiUi(
                RemoteUi(
                    irAvailable = irOn,
                    irStyle = store.irStyle(),
                    saved = saved,
                    brand = brand,
                    atvHost = store.atvHost(),
                ),
            )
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
        if (brand == TvBrand.HYUNDAI) {
            startHyundai()
        } else if (saved != null) {
            connect(saved.host)
        } else {
            search(autoConnect = true)
        }
    }

    fun selectBrand(brand: TvBrand) {
        if (_state.value.brand == brand) return
        store.saveBrand(brand)
        if (brand == TvBrand.HYUNDAI) {
            searchJob?.cancel()
            longConnect = false
            connectGen += 1
            session.stop()
            _state.update {
                hyundaiUi(it.copy(brand = brand, sheet = null)).copy(atvHost = store.atvHost())
            }
            startHyundai()
        } else {
            hyundaiJob?.cancel()
            hyundaiGen += 1
            atv.close()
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
                    atvReady = false,
                    awaitingCode = false,
                    status = if (saved != null) "Подключаюсь…" else "Ищу телевизор…",
                    hint = "Телефон и телевизор в одной Wi-Fi сети",
                )
            }
            if (saved != null) connect(saved.host) else search(autoConnect = true)
        }
    }

    fun pressHyundai(key: HyundaiKey) {
        if (atv.ready) {
            viewModelScope.launch(Dispatchers.IO) {
                if (key == HyundaiKey.POWER && !atv.screenOn) {
                    if (ir.available) emitHyundai(key)
                    val woke = atv.key(if (ir.available) 224 else key.androidKey())
                    if (!woke) {
                        _state.update { it.copy(atvReady = false, atvOn = true, status = "Связь прервалась") }
                    }
                    return@launch
                }
                if (!atv.key(key.androidKey())) {
                    _state.update { it.copy(atvReady = false, atvOn = true, status = "Связь прервалась") }
                    if (ir.available) emitHyundai(key)
                }
            }
            return
        }
        if (_state.value.irAvailable) {
            viewModelScope.launch {
                if (!sendMutex.tryLock()) return@launch
                try {
                    emitHyundai(key)
                } finally {
                    sendMutex.unlock()
                }
            }
            return
        }
        if (!_state.value.busy && !_state.value.searching) searchHyundai()
        _state.update {
            it.copy(
                sheet = Sheet.Connect,
                error = "Сначала подключите Hyundai по Wi-Fi, в одной сети с телефоном.",
            )
        }
    }

    fun searchHyundai() {
        if (_state.value.brand != TvBrand.HYUNDAI) return
        hyundaiJob?.cancel()
        atv.close()
        val generation = ++hyundaiGen
        _state.update { if (it.brand != TvBrand.HYUNDAI) it else it.copy(
            searching = true,
            busy = false,
            atvReady = false,
            error = null,
            awaitingCode = false,
            status = "Ищу Hyundai…",
        ) }
        hyundaiJob = viewModelScope.launch {
            val result = finder.androidTvs()
            if (generation != hyundaiGen || _state.value.brand != TvBrand.HYUNDAI) return@launch
            when (result) {
                SearchResult.NoWifi -> _state.update {
                    if (it.brand != TvBrand.HYUNDAI || generation != hyundaiGen) it else it.copy(
                        searching = false,
                        error = "Телефон не в Wi-Fi",
                        status = if (it.irAvailable) "ИК-порт" else "Нет сети",
                        hint = "Подключите телефон к той же сети, что и телевизор",
                        sheet = Sheet.Connect,
                    )
                }
                is SearchResult.Found -> {
                    _state.update {
                        if (it.brand != TvBrand.HYUNDAI || generation != hyundaiGen) it
                        else it.copy(searching = false, atvFound = result.tvs)
                    }
                    if (generation != hyundaiGen || _state.value.brand != TvBrand.HYUNDAI) return@launch
                    when {
                        result.tvs.size == 1 -> connectHyundai(result.tvs.first().host)
                        result.tvs.isEmpty() -> _state.update {
                            if (it.brand != TvBrand.HYUNDAI || generation != hyundaiGen) it else it.copy(
                                status = if (it.irAvailable) "ИК-порт" else "Hyundai не найден",
                                hint = if (it.irAvailable) {
                                    "В сети не нашёлся. Кнопки идут через ИК-порт"
                                } else {
                                    "Введите IP из настроек телевизора"
                                },
                                error = if (it.irAvailable) null else "Hyundai не найден в этой сети",
                                sheet = Sheet.Connect,
                            )
                        }
                        else -> _state.update {
                            if (it.brand != TvBrand.HYUNDAI || generation != hyundaiGen) it else it.copy(
                                sheet = Sheet.Connect,
                                status = "Выберите телевизор",
                                hint = "Найден в вашей Wi-Fi сети",
                                error = null,
                            )
                        }
                    }
                }
            }
        }
    }

    fun connectHyundai(host: String) {
        openHyundai(host.trim(), scanIfMissing = false)
    }

    fun submitHyundaiCode(code: String) {
        val host = pairingHost ?: _state.value.atvHost ?: return
        val generation = hyundaiGen
        viewModelScope.launch {
            _state.update { if (it.brand != TvBrand.HYUNDAI) it else it.copy(busy = true, error = null) }
            val ok = withContext(Dispatchers.IO) { atv.finishPair(code) }
            if (generation != hyundaiGen || _state.value.brand != TvBrand.HYUNDAI) return@launch
            if (!ok) {
                _state.update {
                    it.copy(
                        busy = false,
                        error = "Код не подошёл. Введите шесть символов с экрана телевизора.",
                    )
                }
                return@launch
            }
            openHyundai(host, scanIfMissing = false)
        }
    }

    fun disconnectHyundai() {
        hyundaiGen += 1
        hyundaiJob?.cancel()
        atv.close()
        _state.update {
            it.copy(
                atvReady = false,
                atvOn = true,
                awaitingCode = false,
                busy = false,
                status = if (it.irAvailable) "ИК-порт" else "Нет связи",
                hint = if (it.irAvailable) "Кнопки идут через ИК-порт" else "Подключите телевизор по Wi-Fi",
                error = null,
            )
        }
    }

    private fun startHyundai() {
        val host = store.atvHost()
        if (host != null) openHyundai(host, scanIfMissing = true) else searchHyundai()
    }

    private fun openHyundai(host: String, scanIfMissing: Boolean) {
        if (!Ipv4.isValid(host)) {
            _state.update { it.copy(error = "Нужен адрес вида 192.168.0.20", busy = false, searching = false) }
            return
        }
        hyundaiJob?.cancel()
        val generation = ++hyundaiGen
        pairingHost = host
        _state.update {
            if (it.brand != TvBrand.HYUNDAI) it else it.copy(
                busy = true,
                searching = false,
                awaitingCode = false,
                error = null,
                status = "Подключаюсь…",
                hint = host,
            )
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { atv.connect(host) }
            if (generation != hyundaiGen || _state.value.brand != TvBrand.HYUNDAI) return@launch
            when (result) {
                AtvConnect.Ready -> {
                    store.saveAtvHost(host)
                    _state.update {
                        if (it.brand != TvBrand.HYUNDAI || generation != hyundaiGen) it else it.copy(
                            busy = false,
                            atvReady = true,
                            atvOn = atv.screenOn,
                            atvHost = host,
                            awaitingCode = false,
                            error = null,
                            sheet = null,
                            status = "Подключено",
                            hint = "Кнопки идут по Wi-Fi",
                        )
                    }
                }
                AtvConnect.NeedPair -> beginHyundaiPair(host, generation)
                AtvConnect.Offline -> {
                    if (scanIfMissing) {
                        _state.update {
                            if (it.brand != TvBrand.HYUNDAI || generation != hyundaiGen) it else it.copy(busy = false)
                        }
                        searchHyundai()
                    } else {
                        _state.update {
                            if (it.brand != TvBrand.HYUNDAI || generation != hyundaiGen) it else it.copy(
                                busy = false,
                                atvReady = false,
                                status = if (it.irAvailable) "ИК-порт" else "Нет связи",
                                error = "Телевизор не отвечает по адресу $host",
                                hint = if (it.irAvailable) {
                                    "Кнопки идут через ИК, пока нет Wi-Fi"
                                } else {
                                    "Проверьте, что он включён и в той же сети"
                                },
                                sheet = Sheet.Connect,
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun beginHyundaiPair(host: String, generation: Int) {
        _state.update { it.copy(busy = true, status = "Запрос кода…", sheet = Sheet.Connect, hint = host) }
        val started = withContext(Dispatchers.IO) { atv.beginPair(host) }
        if (generation != hyundaiGen || _state.value.brand != TvBrand.HYUNDAI) return
        if (!started) {
            _state.update {
                it.copy(
                    busy = false,
                    awaitingCode = false,
                    error = "Телевизор не показал код. Проверьте, что он включён.",
                    status = if (it.irAvailable) "ИК-порт" else "Нет связи",
                )
            }
            return
        }
        pairingHost = host
        _state.update {
            it.copy(
                busy = false,
                awaitingCode = true,
                atvHost = host,
                error = null,
                sheet = Sheet.Connect,
                status = "Код на экране",
                hint = "Введите шесть символов с телевизора",
            )
        }
    }

    private fun hyundaiUi(base: RemoteUi): RemoteUi {
        return base.copy(
            brand = TvBrand.HYUNDAI,
            link = Link.None,
            busy = false,
            searching = false,
            pendingAllow = false,
            atvReady = false,
            atvOn = true,
            awaitingCode = false,
            atvFound = emptyList(),
            error = null,
            status = "Ищу телевизор…",
            hint = "Телефон и Hyundai в одной Wi-Fi сети",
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
            if (_state.value.brand != TvBrand.SAMSUNG) return@launch
            when (val result = finder.search()) {
                SearchResult.NoWifi -> _state.update {
                    if (it.brand != TvBrand.SAMSUNG) it else it.copy(
                        searching = false,
                        phoneIp = null,
                        sheet = Sheet.Connect,
                        status = "Нет Wi-Fi",
                        hint = "Подключите телефон к сети телевизора",
                        error = "Телефон не в Wi-Fi. Нужна та же сеть, что у телевизора.",
                    )
                }
                is SearchResult.Found -> {
                    if (_state.value.brand != TvBrand.SAMSUNG) return@launch
                    _state.update {
                        if (it.brand != TvBrand.SAMSUNG) it else it.copy(searching = false, phoneIp = ip, found = result.tvs)
                    }
                    if (_state.value.brand != TvBrand.SAMSUNG) return@launch
                    when {
                        autoConnect && result.tvs.size == 1 -> connect(result.tvs.first().host)
                        result.tvs.isEmpty() -> _state.update {
                            if (it.brand != TvBrand.SAMSUNG) it else it.copy(
                                sheet = Sheet.Connect,
                                status = if (it.link is Link.Network) it.status else "Телевизор не найден",
                                hint = "Введите IP из меню телевизора",
                                error = "В этой Wi-Fi сети телевизор не нашёлся. Включите его и введите IP.",
                            )
                        }
                        else -> _state.update {
                            if (it.brand != TvBrand.SAMSUNG) it else it.copy(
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
        if (_state.value.brand != TvBrand.SAMSUNG) return
        val clean = host.trim()
        if (!Ipv4.isValid(clean)) {
            _state.update { it.copy(error = "Нужен адрес вида 192.168.0.10") }
            return
        }
        val generation = ++connectGen
        longConnect = true
        connectingHost = clean
        _state.update {
            if (it.brand != TvBrand.SAMSUNG) it else it.copy(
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
        if (_state.value.brand != TvBrand.SAMSUNG) return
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
        atv.close()
        session.stop()
        super.onCleared()
    }
}
