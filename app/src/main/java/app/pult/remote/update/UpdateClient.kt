package app.pult.remote.update

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

object UpdateClient {
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun fetch(): AppRelease {
        val body = text(AppUpdate.MANIFEST_URL)
        return AppUpdate.parse(body) ?: throw IllegalStateException("В репозитории нет описания версии")
    }

    fun download(context: Context, apkUrl: String): File {
        if (!AppUpdate.allowed(apkUrl)) {
            throw IllegalStateException("Файл обновления должен лежать в репозитории pult")
        }
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        val part = File(dir, "Pult.apk.part")
        val file = File(dir, "Pult.apk")
        bytes(apkUrl, part)
        if (part.length() < 100_000L) {
            part.delete()
            throw IllegalStateException("Скачанный файл слишком маленький")
        }
        if (file.exists() && !file.delete()) {
            throw IllegalStateException("Не удалось заменить прошлый файл")
        }
        if (!part.renameTo(file)) {
            throw IllegalStateException("Не удалось сохранить файл")
        }
        return file
    }

    private fun text(url: String): String = load(url).use { it.body?.string().orEmpty() }

    private fun bytes(url: String, dest: File) {
        load(url).use { response ->
            val body = response.body ?: throw IllegalStateException("Пустой файл")
            dest.outputStream().use { out -> body.byteStream().copyTo(out) }
        }
    }

    private fun load(start: String): okhttp3.Response {
        var current = start
        repeat(4) {
            if (!AppUpdate.allowed(current)) {
                throw IllegalStateException("Обновление скачивается только из репозитория pult")
            }
            val response = http.newCall(Request.Builder().url(current).build()).execute()
            if (response.isRedirect) {
                val next = response.header("Location").orEmpty()
                response.close()
                if (next.isBlank()) throw IllegalStateException("Пустой переход")
                current = if (next.startsWith("https://")) next else AppUpdate.resolve(current, next)
            } else if (!response.isSuccessful) {
                val code = response.code
                response.close()
                throw IllegalStateException("Репозиторий ответил $code")
            } else {
                return response
            }
        }
        throw IllegalStateException("Слишком много переходов")
    }
}
