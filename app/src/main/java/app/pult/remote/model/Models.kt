package app.pult.remote.model

import app.pult.remote.protocol.IrStyle

data class TvInfo(
    val host: String,
    val name: String,
    val model: String,
    val mac: String,
    val tokenAuth: Boolean,
) {
    val title: String
        get() = name.removePrefix("[TV]").trim().ifBlank { "Samsung" }
}

sealed interface Link {
    data object None : Link
    data object Infrared : Link
    data class Network(val info: TvInfo) : Link
}

enum class Sheet { Connect }

enum class TvBrand { SAMSUNG, HYUNDAI }

data class RemoteUi(
    val irAvailable: Boolean = false,
    val irStyle: IrStyle = IrStyle.SAMSUNG,
    val link: Link = Link.None,
    val status: String = "Нет связи",
    val hint: String = "Нажмите, чтобы подключить",
    val busy: Boolean = false,
    val pendingAllow: Boolean = false,
    val searching: Boolean = false,
    val found: List<TvInfo> = emptyList(),
    val saved: TvInfo? = null,
    val error: String? = null,
    val sheet: Sheet? = null,
    val phoneIp: String? = null,
    val brand: TvBrand = TvBrand.SAMSUNG,
    val asleep: Boolean = false,
    val atvHost: String? = null,
    val atvFound: List<TvInfo> = emptyList(),
    val atvReady: Boolean = false,
    val atvOn: Boolean = true,
    val awaitingCode: Boolean = false,
    val updateBusy: Boolean = false,
    val updateReady: Boolean = false,
    val updateMessage: String? = null,
)
