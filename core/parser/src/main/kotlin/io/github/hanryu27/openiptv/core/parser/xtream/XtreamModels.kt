package io.github.hanryu27.openiptv.core.parser.xtream

/** Respuesta de `player_api.php` sin acción: estado de la cuenta (REQ-SRC-07). */
data class XtreamAccountInfo(
    /** `true` si el servidor aceptó el usuario y la contraseña. */
    val authenticated: Boolean,
    /** Estado que informa el servidor (`Active`, `Expired`, `Banned`, `Disabled`...), o `null` si no lo dice. */
    val status: String?,
    /** Caducidad en segundos desde la época Unix; `null` = sin caducidad o no informada. */
    val expiresAtEpochSeconds: Long?,
    val isTrial: Boolean,
    val activeConnections: Int?,
    val maxConnections: Int?,
    /** Formatos de salida permitidos (`m3u8`, `ts`...), en minúsculas. Vacío si el servidor no los indica. */
    val allowedFormats: List<String>,
    /** Zona horaria del servidor (`server_info.timezone`, p. ej. `Europe/Madrid`), que usa el catch-up. */
    val timezone: String? = null,
) {
    /** `true` si el estado es `Active` o el servidor no informa de ninguno. */
    val isActive: Boolean get() = status == null || status.equals(STATUS_ACTIVE, ignoreCase = true)

    companion object {
        const val STATUS_ACTIVE = "Active"
    }
}

/** Categoría de `get_live_categories`. */
data class XtreamCategory(
    val id: String,
    val name: String,
)

/** Canal de `get_live_streams`. */
data class XtreamLiveStream(
    val streamId: Long,
    val name: String,
    val number: Int?,
    val iconUrl: String?,
    /** Identificador del canal en la EPG (`tvg-id`). */
    val epgChannelId: String?,
    val categoryId: String?,
    /** `true` si el canal ofrece archivo (`tv_archive`), para el catch-up de F4. */
    val hasArchive: Boolean,
    val archiveDays: Int?,
)

/** Película de `get_vod_streams`. */
data class XtreamVodStream(
    val streamId: Long,
    val name: String,
    val posterUrl: String?,
    val categoryId: String?,
    val rating: String?,
    /** Extensión del contenedor (`mp4`, `mkv`...), necesaria para construir la URL de reproducción. */
    val extension: String?,
)

/** Película de `get_vod_info`: la ficha. */
data class XtreamVodInfo(
    val streamId: Long?,
    val name: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val plot: String?,
    val cast: String?,
    val director: String?,
    val genre: String?,
    val releaseDate: String?,
    val duration: String?,
    val rating: String?,
    val extension: String?,
)

/** Serie de `get_series`. */
data class XtreamSeries(
    val seriesId: Long,
    val name: String,
    val coverUrl: String?,
    val categoryId: String?,
    val plot: String?,
    val rating: String?,
    val genre: String?,
    val releaseDate: String?,
)

/** Episodio de `get_series_info`. */
data class XtreamEpisode(
    val id: Long,
    val season: Int,
    val number: Int,
    val title: String,
    val plot: String?,
    val duration: String?,
    val imageUrl: String?,
    val extension: String?,
)

/** Respuesta de `get_series_info`: la ficha de la serie y todos sus episodios. */
data class XtreamSeriesInfo(
    val name: String?,
    val coverUrl: String?,
    val plot: String?,
    val cast: String?,
    val genre: String?,
    val releaseDate: String?,
    val rating: String?,
    val episodes: List<XtreamEpisode>,
)
