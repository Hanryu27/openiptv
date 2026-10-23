package io.github.hanryu27.openiptv.core.parser.m3u

/** Atributos de la línea `#EXTM3U`. */
data class M3uHeader(
    /** URLs de EPG declaradas en `url-tvg` o `x-tvg-url` (pueden ser varias separadas por comas). */
    val epgUrls: List<String> = emptyList(),
    val tvgShift: Double? = null,
    /** Catch-up por defecto de toda la lista (`catchup`, `catchup-days` y `catchup-source` en `#EXTM3U`). */
    val catchup: String? = null,
    val catchupDays: Int? = null,
    val catchupSource: String? = null,
)

/** Un canal tal y como aparece en la lista, sin ningún identificador de base de datos. */
data class M3uEntry(
    val url: String,
    val name: String,
    val tvgId: String? = null,
    val tvgName: String? = null,
    val logoUrl: String? = null,
    val channelNumber: Int? = null,
    val tvgShift: Double? = null,
    val groupTitle: String? = null,
    val catchup: String? = null,
    val catchupDays: Int? = null,
    val catchupSource: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
)

/**
 * Resultado de [M3uParser.parse].
 *
 * [entries] es de un solo uso (se lee del origen a medida que se recorre) y el origen debe seguir
 * abierto hasta consumirlo entero.
 *
 * Si [isHlsStream] es `true`, el contenido no era una lista de canales sino una playlist HLS: [entries]
 * contiene como mucho un canal (el que describe `streamUrl`, si se indicó) y la lista no debe importarse
 * como colección de canales.
 */
data class M3uPlaylist(
    val header: M3uHeader,
    val entries: Sequence<M3uEntry>,
    val isHlsStream: Boolean = false,
    /** `true` si el contenido empezaba por `#EXTM3U`. */
    val hasHeader: Boolean = false,
)
