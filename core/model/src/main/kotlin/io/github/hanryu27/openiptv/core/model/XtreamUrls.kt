package io.github.hanryu27.openiptv.core.model

import java.net.URLEncoder
import java.time.ZoneId

/**
 * URLs de una cuenta Xtream (ver `docs/formatos.md`, sección 2). Los canales de Xtream guardan solo una URL
 * simbólica con el `stream_id`; la real, que lleva el usuario y la contraseña, se construye al reproducir y nunca se
 * guarda ni se registra.
 */
object XtreamUrls {
    private const val STUB_PREFIX = "xtream://live/"

    /** URL simbólica que se guarda en [Channel.streamUrl]. */
    fun stub(streamId: Long): String = "$STUB_PREFIX$streamId"

    /** El `stream_id` de una URL simbólica, o `null` si [url] no lo es. */
    fun streamIdOf(url: String): Long? =
        if (url.startsWith(STUB_PREFIX)) url.removePrefix(STUB_PREFIX).toLongOrNull() else null

    /** `{server}/live/U/P/{stream_id}.{ext}`. */
    fun live(
        server: String,
        username: String,
        password: String,
        streamId: Long,
        format: XtreamFormat,
    ): String =
        "${server.trim().trimEnd('/')}/live/${segment(username)}/${segment(password)}/$streamId.${format.extension}"

    /** `{server}/movie/U/P/{id}.{ext}` o `{server}/series/U/P/{id}.{ext}` según el tipo de [request]. */
    fun vod(
        server: String,
        username: String,
        password: String,
        request: VodRequest,
    ): String {
        val path = if (request.kind == VodKind.MOVIE) "movie" else "series"
        val ext = request.extension?.takeIf { EXTENSION.matches(it) } ?: DEFAULT_EXTENSION
        return "${server.trim().trimEnd('/')}/$path/${segment(username)}/${segment(password)}/${request.id}.$ext"
    }

    /** URL de catch-up de una cuenta Xtream (`/timeshift/`), con la hora de inicio en la zona del servidor. */
    fun timeshift(
        server: String,
        login: Pair<String, String>,
        streamId: Long,
        window: CatchupWindow,
        zone: ZoneId,
    ): String =
        CatchupUrls.xtreamTimeshift(server, segment(login.first) to segment(login.second), streamId, window, zone)

    private val EXTENSION = Regex("[A-Za-z0-9]{1,5}")
    private const val DEFAULT_EXTENSION = "mp4"

    // `encode(String, Charset)` es de Java 10 (Android 13); con el nombre de la codificación vale en Android 8.
    private fun segment(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
