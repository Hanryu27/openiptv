package io.github.hanryu27.openiptv.core.model

/** Un nombre de episodio de lista M3U separado en serie, temporada, número y título (D41). */
data class ParsedEpisodeName(
    val series: String,
    val season: Int,
    val number: Int,
    val title: String,
)

private val EPISODE_NAME =
    Regex("""^(.+?)[\s._-]+S(\d{1,3})\s?[._-]?\s?E(\d{1,4})(?!\d)[\s:._-]*(.*)$""", RegexOption.IGNORE_CASE)

/**
 * Lee nombres como `Mujer S01 E01`, `Mujer S01E01` o `Mujer - S01.E01 - Título`; devuelve `null` si el nombre no
 * tiene ese formato.
 */
fun parseEpisodeName(name: String): ParsedEpisodeName? {
    val match = EPISODE_NAME.matchEntire(name.trim()) ?: return null
    val series = match.groupValues[1].trim().trimEnd('-', ' ')
    if (series.isEmpty()) return null
    return ParsedEpisodeName(
        series = series,
        season = match.groupValues[2].toInt(),
        number = match.groupValues[3].toInt(),
        title = match.groupValues[4].trim(),
    )
}

/** Una serie que viene dentro de una lista M3U, con los episodios que se han encontrado (D41). */
data class ListSeries(
    /** Id del primer episodio: identifica la serie al abrir su ficha. */
    val firstChannelId: Long,
    val title: String,
    val logoUrl: String?,
    val episodeCount: Int,
)

/** Un episodio de una serie de lista: el canal que lo reproduce y su posición. */
data class ListEpisode(
    val channel: Channel,
    val season: Int,
    val number: Int,
    val title: String,
)
