package app.pult.remote

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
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
import app.pult.remote.tv.AtvPair
import app.pult.remote.tv.SearchResult
import app.pult.remote.tv.SessionState
import app.pult.remote.tv.TvClients
import app.pult.remote.tv.TvFinder
import app.pult.remote.tv.TvProbe
import app.pult.remote.tv.TvSession
import app.pult.remote.tv.WakeOnLan
import app.pult.remote.update.AppRelease
import app.pult.remote.update.UpdateClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    private var pendingRelease: AppRelease? = null

    init {
        TvClients.wifiContext = app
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
                    asleep = false,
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
                if (!sendMutex.tryLock()) return@launch
                try {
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
                } finally {
                    sendMutex.unlock()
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
                if (key == HyundaiKey.POWER) {
                    val host = _state.value.atvHost ?: store.atvHost()
                    if (host != null) openHyundai(host, scanIfMissing = false, alreadyWoke = true)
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
                        result.tvs.isEmpty() -> {
                            val saved = store.atvHost()
                            if (saved != null && _state.value.irAvailable) {
                                openHyundai(saved, scanIfMissing = false, alreadyWoke = false)
                            } else {
                                _state.update {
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
                            }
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
        openHyundai(host.trim(), scanIfMissing = false, alreadyWoke = false)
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
            openHyundai(host, scanIfMissing = false, alreadyWoke = false)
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
        if (host != null) openHyundai(host, scanIfMissing = true, alreadyWoke = false) else searchHyundai()
    }

    private fun openHyundai(host: String, scanIfMissing: Boolean, alreadyWoke: Boolean) {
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
            if (alreadyWoke && _state.value.irAvailable) {
                bringHyundaiOnline(host, generation, sendIr = false)
                return@launch
            }
            val result = withContext(Dispatchers.IO) { atv.connect(host) }
            if (!hyundaiCurrent(generation)) return@launch
            when (result) {
                AtvConnect.Ready -> showHyundaiReady(host, generation)
                AtvConnect.NeedPair -> followHyundaiPair(host, generation, canWake = !alreadyWoke)
                AtvConnect.Offline -> when {
                    _state.value.irAvailable -> bringHyundaiOnline(host, generation, sendIr = !alreadyWoke)
                    scanIfMissing -> {
                        _state.update {
                            if (!hyundaiCurrent(generation)) it else it.copy(busy = false, awaitingCode = false)
                        }
                        searchHyundai()
                    }
                    else -> showHyundaiOff(host, generation)
                }
            }
        }
    }

    private fun hyundaiCurrent(generation: Int): Boolean =
        generation == hyundaiGen && _state.value.brand == TvBrand.HYUNDAI

    private fun showHyundaiReady(host: String, generation: Int) {
        if (!hyundaiCurrent(generation)) return
        store.saveAtvHost(host)
        _state.update {
            if (!hyundaiCurrent(generation)) it else it.copy(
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

    private fun showHyundaiOff(host: String, generation: Int) {
        if (!hyundaiCurrent(generation)) return
        _state.update {
            if (!hyundaiCurrent(generation)) it else it.copy(
                busy = false,
                awaitingCode = false,
                atvReady = false,
                atvOn = false,
                status = "Выключен",
                hint = host,
                sheet = Sheet.Connect,
                error = if (it.irAvailable) {
                    "Экран не зажёгся. Держите верх телефона напротив Hyundai около минуты и нажмите питание ещё раз."
                } else {
                    "Телевизор выключен, а в телефоне нет ИК-порта. Включите его кнопкой на корпусе."
                },
            )
        }
    }

    private suspend fun bringHyundaiOnline(host: String, generation: Int, sendIr: Boolean) {
        if (!hyundaiCurrent(generation)) return
        if (sendIr) {
            if (!_state.value.irAvailable) {
                showHyundaiOff(host, generation)
                return
            }
            _state.update {
                if (!hyundaiCurrent(generation)) it else it.copy(
                    busy = true,
                    awaitingCode = false,
                    atvReady = false,
                    atvOn = false,
                    error = null,
                    status = "Включаю по ИК…",
                    hint = "Android TV загорается около минуты. Держите верх телефона на экране.",
                )
            }
            emitHyundai(HyundaiKey.POWER)
        } else {
            _state.update {
                if (!hyundaiCurrent(generation)) it else it.copy(
                    busy = true,
                    awaitingCode = false,
                    atvOn = false,
                    error = null,
                    status = "Жду включения…",
                    hint = "Android TV загорается около минуты. Держите верх телефона на экране.",
                )
            }
        }
        if (awaitHyundai(host, generation, longArrayOf(12_000, 16_000, 18_000, 20_000))) return
        if (!hyundaiCurrent(generation)) return
        if (_state.value.irAvailable) {
            _state.update {
                if (!hyundaiCurrent(generation)) it else it.copy(
                    busy = true,
                    awaitingCode = false,
                    status = "Ещё один сигнал включения…",
                    hint = "Верх телефона по-прежнему на телевизоре",
                    error = null,
                )
            }
            withContext(Dispatchers.IO) { ir.sendNec(HYUNDAI_POWER_ALT) }
            if (awaitHyundai(host, generation, longArrayOf(12_000, 16_000, 18_000))) return
        }
        if (hyundaiCurrent(generation)) showHyundaiOff(host, generation)
    }

    private suspend fun awaitHyundai(host: String, generation: Int, waits: LongArray): Boolean {
        var target = host
        for (wait in waits) {
            delay(wait)
            if (!hyundaiCurrent(generation)) return true
            _state.update {
                if (!hyundaiCurrent(generation)) it else it.copy(
                    busy = true,
                    awaitingCode = false,
                    status = "Подключаюсь по Wi-Fi…",
                    hint = target,
                    error = null,
                )
            }
            var result = withContext(Dispatchers.IO) { atv.connect(target) }
            if (!hyundaiCurrent(generation)) return true
            if (result == AtvConnect.Offline) {
                val found = finder.androidTvs()
                val next = (found as? SearchResult.Found)?.tvs
                    ?.firstOrNull { it.host == host }?.host
                    ?: (found as? SearchResult.Found)?.tvs?.firstOrNull()?.host
                if (next != null) {
                    target = next
                    result = withContext(Dispatchers.IO) { atv.connect(target) }
                    if (!hyundaiCurrent(generation)) return true
                }
            }
            when (result) {
                AtvConnect.Ready -> {
                    showHyundaiReady(target, generation)
                    return true
                }
                AtvConnect.NeedPair -> {
                    val settled = followHyundaiPair(target, generation, canWake = false)
                    if (settled) return true
                }
                AtvConnect.Offline -> Unit
            }
        }
        return false
    }

    private suspend fun followHyundaiPair(host: String, generation: Int, canWake: Boolean): Boolean {
        if (!hyundaiCurrent(generation)) return true
        _state.update {
            if (!hyundaiCurrent(generation)) it else it.copy(
                busy = true,
                awaitingCode = false,
                status = "Запрос кода…",
                hint = host,
                error = null,
            )
        }
        when (withContext(Dispatchers.IO) { atv.beginPair(host) }) {
            AtvPair.CodeReady -> {
                if (!hyundaiCurrent(generation)) return true
                pairingHost = host
                _state.update {
                    if (!hyundaiCurrent(generation)) it else it.copy(
                        busy = false,
                        awaitingCode = true,
                        atvHost = host,
                        error = null,
                        sheet = Sheet.Connect,
                        status = "Код на экране",
                        hint = "Введите шесть символов с телевизора",
                    )
                }
                return true
            }
            AtvPair.Rejected -> {
                if (!hyundaiCurrent(generation)) return true
                if (canWake && _state.value.irAvailable) {
                    bringHyundaiOnline(host, generation, sendIr = true)
                    return true
                }
                _state.update {
                    if (!hyundaiCurrent(generation)) it else it.copy(
                        busy = false,
                        awaitingCode = false,
                        error = "Код на экране не появился. Включите телевизор и нажмите «Подключить» ещё раз.",
                        status = "Нет кода",
                    )
                }
                return true
            }
            AtvPair.Unreachable -> {
                if (canWake && _state.value.irAvailable) {
                    bringHyundaiOnline(host, generation, sendIr = true)
                    return true
                }
                return false
            }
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
                        val saved = _state.value.saved
                        if (key == RemoteKey.POWER && saved != null && _state.value.asleep) {
                            turnOn(saved)
                        } else {
                            if (!_state.value.busy && !_state.value.searching) search(autoConnect = true)
                            _state.update { it.copy(sheet = Sheet.Connect) }
                        }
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
            if (generation != connectGen || _state.value.brand != TvBrand.SAMSUNG) return@launch
            if (probed == null) {
                showAsleep(knownTv(clean))
                return@launch
            }
            val info = knownTv(clean, probed)
            if (info.mac.isNotBlank()) store.save(info)
            _state.update {
                if (it.brand != TvBrand.SAMSUNG) it else it.copy(asleep = false, saved = info)
            }
            session.start(info, store.token(clean), allowWait = true)
        }
    }

    private fun turnOn(info: TvInfo) {
        val full = knownTv(info.host, info)
        if (_state.value.irAvailable) {
            viewModelScope.launch { emitIr(RemoteKey.POWER) }
        }
        wake(full, announce = false)
        val generation = ++connectGen
        longConnect = false
        session.stop()
        _state.update {
            if (it.brand != TvBrand.SAMSUNG) it else it.copy(
                busy = true,
                asleep = true,
                error = null,
                sheet = null,
                saved = full,
                status = "Включаю…",
                hint = if (full.mac.isNotBlank()) "Отправил включение по сети" else "Наведите верх телефона на телевизор",
            )
        }
        viewModelScope.launch {
            delay(2_000)
            var woke: TvInfo? = null
            for (attempt in 0 until 5) {
                if (generation != connectGen || _state.value.brand != TvBrand.SAMSUNG) return@launch
                val probed = withContext(Dispatchers.IO) { TvProbe.fetch(full.host) }
                if (probed != null) {
                    woke = probed
                    break
                }
                if (attempt < 4) delay(2_000)
            }
            if (generation != connectGen || _state.value.brand != TvBrand.SAMSUNG) return@launch
            val found = woke
            if (found == null) {
                showAsleep(full)
                return@launch
            }
            val ready = knownTv(found.host, found)
            if (ready.mac.isNotBlank()) store.save(ready)
            longConnect = true
            _state.update {
                if (it.brand != TvBrand.SAMSUNG) it else it.copy(
                    busy = true,
                    asleep = false,
                    error = null,
                    saved = ready,
                    status = "Подключаюсь…",
                    hint = ready.host,
                )
            }
            session.start(ready, store.token(ready.host), allowWait = true)
        }
    }

    private fun knownTv(host: String, extra: TvInfo? = null): TvInfo {
        val state = _state.value
        val found = state.found.firstOrNull { it.host == host }
        val saved = listOfNotNull(state.saved, store.load()).firstOrNull { it.host == host }
        val base = extra ?: found ?: saved ?: TvInfo(host, "Samsung", "", "", tokenAuth = true)
        fun pick(primary: String, vararg rest: String?): String =
            primary.ifBlank { rest.firstOrNull { !it.isNullOrBlank() }.orEmpty() }
        return base.copy(
            name = pick(base.name, saved?.name, found?.name).ifBlank { "Samsung" },
            model = pick(base.model, saved?.model, found?.model),
            mac = pick(base.mac, saved?.mac, found?.mac),
        )
    }

    private fun showAsleep(info: TvInfo) {
        val full = knownTv(info.host, info)
        if (full.mac.isNotBlank()) store.save(full)
        longConnect = false
        connectGen += 1
        session.stop()
        _state.update {
            if (it.brand != TvBrand.SAMSUNG) it else it.copy(
                busy = false,
                pendingAllow = false,
                searching = false,
                asleep = true,
                link = Link.None,
                error = null,
                saved = full,
                status = "Выключен",
                hint = if (full.mac.isNotBlank()) {
                    "Нажмите питание — включу по сети"
                } else {
                    "Нажмите питание. Для включения по сети на телевизоре нужна «Сеть в режиме ожидания»."
                },
                sheet = null,
            )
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
                asleep = false,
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
                asleep = false,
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
        if (key == RemoteKey.POWER && !session.ready) {
            wake(info, announce = false)
            if (_state.value.irAvailable) emitIr(key)
            if (!session.running) {
                longConnect = false
                connectGen += 1
                session.start(info, store.token(info.host), allowWait = false)
                session.awaitReady(6_000)
            }
            if (!session.ready) showAsleep(info)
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

    private fun wake(info: TvInfo, announce: Boolean = true) {
        if (info.mac.isBlank()) {
            if (announce) {
                _state.update { it.copy(hint = "Включите телевизор кнопкой на корпусе") }
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { WakeOnLan.send(info.mac, info.host) }
        }
        if (announce) _state.update { it.copy(hint = "Отправил включение по сети") }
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
                        asleep = false,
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
                val host = _state.value.saved?.host ?: _state.value.found.firstOrNull()?.host
                val refused = event.message.contains("отклонил")
                val cancelled = event.message.contains("отменено")
                if (host != null && !refused && !cancelled) {
                    showAsleep(knownTv(host))
                    return
                }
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

    fun updateApp() {
        if (_state.value.updateBusy) return
        val ready = pendingRelease
        val installed = installedVersionCode()
        if (ready != null && ready.versionCode > installed) {
            installRelease(ready)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(updateBusy = true, updateReady = false, updateMessage = null) }
            val result = runCatching { UpdateClient.fetch() }
            val release = result.getOrNull()
            when {
                release == null -> _state.update {
                    it.copy(
                        updateBusy = false,
                        updateReady = false,
                        updateMessage = result.exceptionOrNull()?.message ?: "Не удалось проверить обновление",
                    )
                }
                release.versionCode <= installed -> _state.update {
                    it.copy(updateBusy = false, updateReady = false, updateMessage = "Установлена последняя версия")
                }
                else -> {
                    pendingRelease = release
                    val note = release.notes.takeIf { text -> text.isNotBlank() }
                    _state.update {
                        it.copy(
                            updateBusy = false,
                            updateReady = true,
                            updateMessage = note ?: "Доступна версия ${release.versionName}. Нажмите ещё раз, чтобы установить.",
                        )
                    }
                }
            }
        }
    }

    private fun installRelease(release: AppRelease) {
        val app = getApplication<Application>()
        if (!app.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${app.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(settings) }
            _state.update {
                it.copy(updateMessage = "Разрешите установку из этого приложения и нажмите кнопку ещё раз")
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(updateBusy = true, updateMessage = "Скачиваю…") }
            val file = runCatching { UpdateClient.download(app, release.apkUrl) }.getOrElse { error ->
                _state.update {
                    it.copy(updateBusy = false, updateMessage = error.message ?: "Не скачалось")
                }
                return@launch
            }
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
            val install = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val opened = runCatching { app.startActivity(install) }
            _state.update {
                it.copy(
                    updateBusy = false,
                    updateMessage = if (opened.isSuccess) "Подтвердите установку" else "Не открылся установщик",
                )
            }
        }
    }

    private fun installedVersionCode(): Long {
        val app = getApplication<Application>()
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        return PackageInfoCompat.getLongVersionCode(info)
    }

    override fun onCleared() {
        atv.close()
        session.stop()
        super.onCleared()
    }
}

private const val HYUNDAI_POWER_ALT = 0x00FD40BFL
