package io.github.hanryu27.openiptv.core.data.network

import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.InputStream
import javax.inject.Inject

/** Abre las respuestas de `player_api.php` y `xmltv.php` de una cuenta Xtream. */
interface XtreamOpener {
    /**
     * `player_api.php` con [action] (o sin acción para el login). Lanza [ImportException] si no se puede abrir.
     * [password] es la contraseña en claro, descifrada justo antes de la petición.
     */
    suspend fun api(
        source: Source,
        password: String,
        action: String? = null,
        params: Map<String, String> = emptyMap(),
    ): InputStream

    /** `xmltv.php`: la guía completa de la cuenta. */
    suspend fun guide(
        source: Source,
        password: String,
    ): InputStream
}

class DefaultXtreamOpener
    @Inject
    constructor(
        private val client: OkHttpClient,
    ) : XtreamOpener {
        override suspend fun api(
            source: Source,
            password: String,
            action: String?,
            params: Map<String, String>,
        ): InputStream = open(source, password, "player_api.php", action, params)

        override suspend fun guide(
            source: Source,
            password: String,
        ): InputStream = open(source, password, "xmltv.php", null, emptyMap())

        private suspend fun open(
            source: Source,
            password: String,
            script: String,
            action: String?,
            params: Map<String, String>,
        ): InputStream =
            withContext(Dispatchers.IO) {
                val base = source.location.trim().toHttpUrlOrNull() ?: throw ImportException(ImportError.InvalidUrl)
                val url =
                    base
                        .newBuilder()
                        // Quita una barra final o un `/` suelto para no dejar un segmento vacío antes del script.
                        .apply { if (base.pathSegments.lastOrNull() == "") removePathSegment(base.pathSize - 1) }
                        .addPathSegment(script)
                        .addQueryParameter("username", source.username.orEmpty())
                        .addQueryParameter("password", password)
                        .apply { action?.let { addQueryParameter("action", it) } }
                        .apply { params.forEach { (key, value) -> addQueryParameter(key, value) } }
                        .build()
                client.fetch(url, source.userAgent, source.referer)
            }
    }
