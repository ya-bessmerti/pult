package app.pult.remote.store

import android.content.Context
import app.pult.remote.model.TvBrand
import app.pult.remote.model.TvInfo
import app.pult.remote.protocol.IrStyle

class RemoteStore(context: Context) {
    private val prefs = context.getSharedPreferences("pult", Context.MODE_PRIVATE)

    fun load(): TvInfo? {
        val host = prefs.getString(KEY_HOST, null) ?: return null
        return TvInfo(
            host = host,
            name = prefs.getString(KEY_NAME, "Samsung") ?: "Samsung",
            model = prefs.getString(KEY_MODEL, "") ?: "",
            mac = prefs.getString(KEY_MAC, "") ?: "",
            tokenAuth = true,
        )
    }

    fun save(info: TvInfo) {
        prefs.edit()
            .putString(KEY_HOST, info.host)
            .putString(KEY_NAME, info.name)
            .putString(KEY_MODEL, info.model)
            .putString(KEY_MAC, info.mac)
            .apply()
    }

    fun token(host: String): String? = prefs.getString(tokenKey(host), null)?.takeIf { it.isNotBlank() }

    fun saveToken(host: String, token: String) {
        if (token.isBlank()) return
        prefs.edit().putString(tokenKey(host), token).apply()
    }

    fun clearToken(host: String) {
        prefs.edit().remove(tokenKey(host)).apply()
    }

    fun irStyle(): IrStyle =
        if (prefs.getString(KEY_IR, "samsung") == "nec") IrStyle.NEC else IrStyle.SAMSUNG

    fun saveIrStyle(style: IrStyle) {
        prefs.edit().putString(KEY_IR, if (style == IrStyle.NEC) "nec" else "samsung").apply()
    }

    fun brand(): TvBrand =
        if (prefs.getString(KEY_BRAND, "samsung") == "hyundai") TvBrand.HYUNDAI else TvBrand.SAMSUNG

    fun saveBrand(brand: TvBrand) {
        prefs.edit().putString(KEY_BRAND, if (brand == TvBrand.HYUNDAI) "hyundai" else "samsung").apply()
    }

    fun atvHost(): String? = prefs.getString(KEY_ATV, null)?.takeIf { it.isNotBlank() }

    fun saveAtvHost(host: String) {
        prefs.edit().putString(KEY_ATV, host).apply()
    }

    private fun tokenKey(host: String) = "token_$host"

    private companion object {
        const val KEY_HOST = "host"
        const val KEY_NAME = "name"
        const val KEY_MODEL = "model"
        const val KEY_MAC = "mac"
        const val KEY_IR = "ir"
        const val KEY_BRAND = "brand"
        const val KEY_ATV = "atv_host"
    }
}
