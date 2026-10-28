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

/** Abre una guía XMLTV por URL con las cabeceras de su fuente. Lanza `ImportException` si no puede. */
interface EpgOpener {
    suspend fun open(
        source: Source,
        url: String,
    ): InputStream
}

class DefaultEpgOpener
    @Inject
    constructor(
        private val client: OkHttpClient,
    ) : EpgOpener {
        override suspend fun open(
            source: Source,
            url: String,
        ): InputStream =
            withContext(Dispatchers.IO) {
                val parsed = url.trim().toHttpUrlOrNull() ?: throw ImportException(ImportError.InvalidUrl)
                client.fetch(parsed, source.userAgent, source.referer)
            }
    }
