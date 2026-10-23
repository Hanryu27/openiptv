package io.github.hanryu27.openiptv.core.model

/** Qué catálogo de una cuenta Xtream se explora (F4b). */
enum class CatalogKind { MOVIES, SERIES }

data class CatalogCategory(
    val id: String,
    val name: String,
)

/** Película del catálogo; [extension] es la del contenedor y sirve para construir la URL de reproducción. */
data class Movie(
    val id: Long,
    val title: String,
    val posterUrl: String?,
    val categoryId: String?,
    val rating: String?,
    val extension: String?,
)

/** Ficha de una película (REQ-XT-02): póster, sinopsis y datos. */
data class MovieDetail(
    val movie: Movie,
    val plot: String?,
    val cast: String?,
    val director: String?,
    val genre: String?,
    val releaseDate: String?,
    val duration: String?,
    val backdropUrl: String?,
)

data class SeriesSummary(
    val id: Long,
    val title: String,
    val coverUrl: String?,
    val categoryId: String?,
    val plot: String?,
    val rating: String?,
    val genre: String?,
    val releaseDate: String?,
)

data class Episode(
    val id: Long,
    val season: Int,
    val number: Int,
    val title: String,
    val plot: String?,
    val duration: String?,
    val imageUrl: String?,
    val extension: String?,
)

/** Ficha de una serie (REQ-XT-03): sus datos y todos los episodios, ordenados por temporada y número. */
data class SeriesDetail(
    val series: SeriesSummary,
    val cast: String?,
    val episodes: List<Episode>,
) {
    val seasons: List<Int> get() = episodes.map { it.season }.distinct().sorted()

    fun episodesOf(season: Int): List<Episode> = episodes.filter { it.season == season }
}

enum class VodKind { MOVIE, EPISODE }

/**
 * Lo que la UI pide reproducir de un catálogo: nunca una URL (lleva la contraseña), solo qué es. El servicio de
 * reproducción construye la URL real. Viaja como `mediaId` con la forma `vod:<tipo>:<fuente>:<id>:<extensión>`.
 */
data class VodRequest(
    val sourceId: Long,
    val kind: VodKind,
    val id: Long,
    val extension: String?,
    val title: String,
    val artworkUrl: String? = null,
) {
    val mediaId: String get() = "$PREFIX${kind.name}:$sourceId:$id:${extension.orEmpty()}"

    companion object {
        const val PREFIX = "vod:"

        fun isVod(mediaId: String?): Boolean = mediaId?.startsWith(PREFIX) == true

        /** Reconstruye la petición de un `mediaId`; el título y la carátula los pone quien llama. */
        fun parse(
            mediaId: String,
            title: String = "",
            artworkUrl: String? = null,
        ): VodRequest? {
            if (!isVod(mediaId)) return null
            val parts = mediaId.removePrefix(PREFIX).split(':')
            if (parts.size < PARTS) return null
            val kind = runCatching { VodKind.valueOf(parts[0]) }.getOrNull() ?: return null
            val sourceId = parts[1].toLongOrNull() ?: return null
            val id = parts[2].toLongOrNull() ?: return null
            return VodRequest(sourceId, kind, id, parts[3].ifEmpty { null }, title, artworkUrl)
        }

        private const val PARTS = 4
    }
}
