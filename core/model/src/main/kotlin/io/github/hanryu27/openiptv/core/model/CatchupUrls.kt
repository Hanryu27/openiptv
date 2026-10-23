package io.github.hanryu27.openiptv.core.model

import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Un programa pasado que se quiere ver: de [startMillis] a [stopMillis], pedido en [nowMillis]. */
data class CatchupWindow(
    val startMillis: Long,
    val stopMillis: Long,
    val nowMillis: Long,
)

/**
 * Catch-up (REQ-PLAY-09): construye la URL de un programa pasado a partir de la del canal en directo.
 *
 * Los tipos son los de `catchup` en las listas M3U (los de Kodi, `pvr.iptvsimple`): `default` (plantilla completa en
 * `catchup-source`), `append` (la plantilla se añade a la URL del canal), `shift` (`?utc=…&lutc=…`), `flussonic`,
 * `xc` (patrón de Xtream Codes) y `xtream` (cuentas Xtream importadas, que resuelve [xtreamTimeshift]).
 *
 * Plantillas: `{utc}` o `${start}` (inicio, segundos Unix), `{utcend}` o `${end}`, `{lutc}`, `${now}` o `${timestamp}`
 * (ahora), `{duration}` o `${duration}` (segundos), `{duration:60}` (minutos), `${offset}` (ahora − inicio) y
 * `{Y}{m}{d}{H}{M}{S}` (el inicio en UTC).
 */

object CatchupUrls {
    private const val DEFAULT_DAYS = 1
    private val SUPPORTED =
        setOf("default", "append", "shift", "flussonic", "flussonic-hls", "flussonic-ts", "fs", "xc", "xtream")

    /** `true` si [type] es un tipo de catch-up que sabemos construir. */
    fun supports(type: String?): Boolean = type?.trim()?.lowercase(Locale.ROOT) in SUPPORTED

    /**
     * `true` si un programa que empezó en [startMillis] se puede ver ahora desde el principio en un canal con ese tipo
     * y esos [days] de archivo (1 si el canal no dice cuántos): ya ha empezado y está dentro del archivo.
     */
    fun isAvailable(
        type: String?,
        days: Int?,
        startMillis: Long,
        nowMillis: Long,
    ): Boolean {
        if (!supports(type)) return false
        val window = TimeUnit.DAYS.toMillis((days ?: DEFAULT_DAYS).coerceAtLeast(1).toLong())
        return startMillis <= nowMillis && nowMillis - startMillis <= window
    }

    /**
     * La URL del programa de [startMillis] a [stopMillis] para un canal de lista M3U, o `null` si el tipo no se
     * conoce o falta la plantilla que necesita. [liveUrl] es la URL real del canal en directo.
     */
    fun build(
        type: String?,
        liveUrl: String,
        template: String?,
        window: CatchupWindow,
    ): String? {
        val time = Times(window)
        return when (type?.trim()?.lowercase(Locale.ROOT)) {
            "default" -> template?.takeIf { it.isNotBlank() }?.let { time.fill(it) }
            "append" -> template?.takeIf { it.isNotBlank() }?.let { liveUrl + time.fill(it) }
            "shift" -> liveUrl + queryJoin(liveUrl) + "utc=${time.start}&lutc=${time.now}"
            "flussonic", "flussonic-hls", "flussonic-ts", "fs" -> flussonic(liveUrl, time)
            "xc" -> xtreamCodesPattern(liveUrl, time)
            else -> null
        }
    }

    /**
     * `{server}/timeshift/U/P/{minutos}/{YYYY-MM-DD:HH-MM}/{stream_id}.ts` (formatos.md, sección 2). La hora de inicio
     * va en la zona horaria del servidor.
     */
    fun xtreamTimeshift(
        server: String,
        encodedCredentials: Pair<String, String>,
        streamId: Long,
        window: CatchupWindow,
        zone: ZoneId,
    ): String {
        val minutes = durationSeconds(window.startMillis, window.stopMillis) / SECONDS_PER_MINUTE
        val start = ZonedDateTime.ofInstant(Instant.ofEpochMilli(window.startMillis), zone)
        return "${server.trim().trimEnd('/')}/timeshift/${encodedCredentials.first}/${encodedCredentials.second}/" +
            "$minutes/${xcStamp(start)}/$streamId.ts"
    }

    private class Times(
        window: CatchupWindow,
    ) {
        val start = window.startMillis / MILLIS
        val end = window.stopMillis / MILLIS
        val now = window.nowMillis / MILLIS
        val duration = durationSeconds(window.startMillis, window.stopMillis)
        private val date = ZonedDateTime.ofInstant(Instant.ofEpochMilli(window.startMillis), ZoneOffset.UTC)

        fun fill(template: String): String =
            template
                .replace("\${start}", start.toString())
                .replace("\${end}", end.toString())
                .replace("\${timestamp}", now.toString())
                .replace("\${now}", now.toString())
                .replace("\${duration}", duration.toString())
                .replace("\${offset}", (now - start).toString())
                .replace("{utcend}", end.toString())
                .replace("{utc}", start.toString())
                .replace("{lutc}", now.toString())
                .replace("{duration:60}", (duration / SECONDS_PER_MINUTE).toString())
                .replace("{duration}", duration.toString())
                .replace("{Y}", "%04d".format(date.year))
                .replace("{m}", "%02d".format(date.monthValue))
                .replace("{d}", "%02d".format(date.dayOfMonth))
                .replace("{H}", "%02d".format(date.hour))
                .replace("{M}", "%02d".format(date.minute))
                .replace("{S}", "%02d".format(date.second))
    }

    private fun queryJoin(url: String) = if (url.contains('?')) "&" else "?"

    /** Flussonic: HLS `…/index-{inicio}-{duración}.m3u8`, MPEG-TS `…/archive-{inicio}-{duración}.ts`. */
    private fun flussonic(
        liveUrl: String,
        time: Times,
    ): String? {
        val uri = runCatching { URI(liveUrl) }.getOrNull() ?: return null
        val path = uri.rawPath.orEmpty()
        val folder = path.substringBeforeLast('/', "")
        val last = path.substringAfterLast('/')
        val file =
            when {
                last.endsWith(".m3u8", ignoreCase = true) -> "index-${time.start}-${time.duration}.m3u8"
                last.endsWith(
                    ".ts",
                    ignoreCase = true,
                ) ||
                    last == "mpegts" -> "archive-${time.start}-${time.duration}.ts"
                else -> return null
            }
        val authority = uri.rawAuthority?.let { "${uri.scheme}://$it" }.orEmpty()
        return authority + folder + "/" + file + uri.rawQuery?.let { "?$it" }.orEmpty()
    }

    /** `http://h/live/U/P/ID.ext` o `http://h/U/P/ID` → `http://h/timeshift/U/P/{min}/{Y-m-d:H-M}/ID.ts` (en UTC). */
    private fun xtreamCodesPattern(
        liveUrl: String,
        time: Times,
    ): String? {
        val match = XC_LIVE.matchEntire(liveUrl.substringBefore('?')) ?: return null
        val base = match.groups["base"]?.value ?: return null
        val user = match.groups["user"]?.value ?: return null
        val password = match.groups["password"]?.value ?: return null
        val id = match.groups["id"]?.value ?: return null
        val start = ZonedDateTime.ofInstant(Instant.ofEpochSecond(time.start), ZoneOffset.UTC)
        return "$base/timeshift/$user/$password/${time.duration / SECONDS_PER_MINUTE}/${xcStamp(start)}/$id.ts"
    }

    private fun xcStamp(start: ZonedDateTime) =
        "%04d-%02d-%02d:%02d-%02d".format(start.year, start.monthValue, start.dayOfMonth, start.hour, start.minute)

    private fun durationSeconds(
        startMillis: Long,
        stopMillis: Long,
    ) = ((stopMillis - startMillis) / MILLIS).coerceAtLeast(0)

    private val XC_LIVE =
        Regex("(?<base>https?://[^/]+)(?:/live)?/(?<user>[^/]+)/(?<password>[^/]+)/(?<id>\\d+)(?:\\.[A-Za-z0-9]+)?")
    private const val MILLIS = 1_000L
    private const val SECONDS_PER_MINUTE = 60L
}
