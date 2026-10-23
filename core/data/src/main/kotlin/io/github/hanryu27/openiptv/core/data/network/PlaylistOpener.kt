package io.github.hanryu27.openiptv.core.data.network

import android.content.ContentResolver
import androidx.core.net.toUri
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

/** Abre el contenido de una lista. Lanza [ImportException] si no puede hacerlo. */
interface PlaylistOpener {
    suspend fun open(source: Source): InputStream
}

const val DEFAULT_USER_AGENT = "OpenIPTV"

class DefaultPlaylistOpener
    @Inject
    constructor(
        private val client: OkHttpClient,
        private val contentResolver: ContentResolver,
    ) : PlaylistOpener {
        override suspend fun open(source: Source): InputStream =
            withContext(Dispatchers.IO) {
                when (source.type) {
                    SourceType.M3U_URL -> openUrl(source)
                    SourceType.M3U_FILE -> openFile(source)
                    SourceType.XTREAM -> throw ImportException(ImportError.Unknown)
                }
            }

        private fun openUrl(source: Source): InputStream {
            val url = source.location.trim().toHttpUrlOrNull() ?: throw ImportException(ImportError.InvalidUrl)
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", source.userAgent ?: DEFAULT_USER_AGENT)
                    .apply { source.referer?.let { header("Referer", it) } }
                    .build()
            try {
                val response = client.newCall(request).execute()
                if (!response.isSuccessful) {
                    response.close()
                    throw ImportException(ImportError.Http(response.code))
                }
                val body = response.body
                return body.byteStream()
            } catch (e: IOException) {
                throw ImportException(ImportError.Unreachable, e)
            }
        }

        private fun openFile(source: Source): InputStream {
            try {
                return contentResolver.openInputStream(source.location.toUri())
                    ?: throw ImportException(ImportError.FileUnavailable)
            } catch (e: FileNotFoundException) {
                throw ImportException(ImportError.FileUnavailable, e)
            } catch (e: SecurityException) {
                throw ImportException(ImportError.FileUnavailable, e)
            }
        }
    }
