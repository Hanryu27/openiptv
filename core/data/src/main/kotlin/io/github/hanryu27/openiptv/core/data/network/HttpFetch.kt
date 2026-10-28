package io.github.hanryu27.openiptv.core.data.network

import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InputStream

/**
 * GET de [url] con el User-Agent y el Referer de la fuente (REQ-SRC-05). Devuelve el cuerpo; quien lo llama debe
 * cerrarlo. Lanza [ImportException] si no hay conexión o el servidor responde con error. Nunca registra la URL,
 * que puede llevar credenciales.
 */
internal fun OkHttpClient.fetch(
    url: HttpUrl,
    userAgent: String?,
    referer: String?,
): InputStream {
    val request =
        Request
            .Builder()
            .url(url)
            .header("User-Agent", userAgent ?: DEFAULT_USER_AGENT)
            .apply { referer?.let { header("Referer", it) } }
            .build()
    try {
        val response = newCall(request).execute()
        if (!response.isSuccessful) {
            response.close()
            throw ImportException(ImportError.Http(response.code))
        }
        return response.body.byteStream()
    } catch (e: IOException) {
        throw ImportException(ImportError.Unreachable, e)
    }
}
