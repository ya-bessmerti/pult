package app.pult.remote.update

data class AppRelease(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
)

object AppUpdate {
    const val MANIFEST_URL =
        "https://raw.githubusercontent.com/ya-bessmerti/pult/main/dist/version.json"

    private val apkName = Regex("[A-Za-z0-9._-]+\\.apk")
    private val hosts = setOf(
        "raw.githubusercontent.com",
        "objects.githubusercontent.com",
        "media.githubusercontent.com",
        "github.com",
        "codeload.github.com",
    )

    fun parse(json: String, manifestUrl: String = MANIFEST_URL): AppRelease? {
        val code = Regex(""""versionCode"\s*:\s*(\d+)""")
            .find(json)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        if (code < 1) return null
        val apk = stringField(json, "apk")
        if (!apk.matches(apkName)) return null
        val folder = manifestUrl.substringBeforeLast('/')
        if (!folder.startsWith("https://raw.githubusercontent.com/ya-bessmerti/pult/main/dist")) {
            return null
        }
        return AppRelease(
            versionCode = code,
            versionName = stringField(json, "versionName").ifBlank { code.toString() },
            apkUrl = "$folder/$apk",
            notes = stringField(json, "notes"),
        )
    }

    fun resolve(base: String, target: String): String {
        if (target.startsWith("https://")) return target
        val root = base.substringBeforeLast('/')
        return "$root/${target.trimStart('/')}"
    }

    fun allowed(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val host = url.removePrefix("https://").substringBefore('/').substringBefore(':')
        return host in hosts
    }

    private fun stringField(json: String, name: String): String =
        Regex(""""$name"\s*:\s*"([^"\\]*)"""").find(json)?.groupValues?.get(1).orEmpty()
}
