package io.github.hanryu27.openiptv.core.parser.xmltv

/** Elemento leído de un fichero XMLTV. */
sealed interface XmlTvItem

/** `<channel>`: el [id] es el que usan los `<programme channel="...">`. */
data class XmlTvChannel(
    val id: String,
    val displayNames: List<String>,
    val iconUrl: String?,
) : XmlTvItem

/** `<programme>`, con las horas en milisegundos desde la época Unix (UTC). */
data class XmlTvProgramme(
    val channelId: String,
    val startMillis: Long,
    val stopMillis: Long,
    val title: String,
    val description: String?,
    val category: String?,
) : XmlTvItem

/** Intervalo `[fromMillis, toMillis)` de programas que interesan (REQ-EPG-03). */
data class TimeWindow(
    val fromMillis: Long,
    val toMillis: Long,
) {
    /** `true` si un programa de `start` a `stop` toca la ventana. */
    fun overlaps(
        startMillis: Long,
        stopMillis: Long,
    ): Boolean = stopMillis > fromMillis && startMillis < toMillis
}
