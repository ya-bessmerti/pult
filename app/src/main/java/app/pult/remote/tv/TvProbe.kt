package app.pult.remote.tv

import app.pult.remote.model.TvInfo
import okhttp3.Request
import org.json.JSONObject

object TvProbe {
    fun fetch(host: String): TvInfo? {
        val request = Request.Builder().url("http://$host:8001/api/v2/").build()
        return try {
            TvClients.http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                if (!body.contains("Samsung") && !body.contains("Tizen") && !body.contains("device")) {
                    return null
                }
                val json = JSONObject(body)
                val device = json.optJSONObject("device")
                val name = device?.optString("name").orEmpty()
                    .ifBlank { json.optString("name") }
                    .ifBlank { "Samsung" }
                val model = device?.optString("modelName").orEmpty()
                val mac = device?.optString("wifiMac").orEmpty()
                val tokenAuth = device?.optString("TokenAuthSupport")?.equals("true", ignoreCase = true) ?: true
                TvInfo(host = host, name = name, model = model, mac = mac, tokenAuth = tokenAuth)
            }
        } catch (_: Exception) {
            null
        }
    }
}
