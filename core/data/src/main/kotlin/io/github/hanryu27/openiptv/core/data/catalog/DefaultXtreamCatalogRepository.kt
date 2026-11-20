package io.github.hanryu27.openiptv.core.data.catalog

import io.github.hanryu27.openiptv.core.data.epg.EpgClock
import io.github.hanryu27.openiptv.core.data.network.XtreamOpener
import io.github.hanryu27.openiptv.core.data.network.importError
import io.github.hanryu27.openiptv.core.data.repo.DefaultSourceRepository
import io.github.hanryu27.openiptv.core.data.secret.SecretStore
import io.github.hanryu27.openiptv.core.domain.repository.XtreamCatalogRepository
import io.github.hanryu27.openiptv.core.model.CatalogCategory
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.Episode
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.Movie
import io.github.hanryu27.openiptv.core.model.MovieDetail
import io.github.hanryu27.openiptv.core.model.SeriesDetail
import io.github.hanryu27.openiptv.core.model.SeriesSummary
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.parser.xtream.XtreamCatalogParser
import io.github.hanryu27.openiptv.core.parser.xtream.XtreamParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Catálogo de películas y series de una cuenta Xtream (REQ-XT-02, REQ-XT-03). No se guarda en Room: un catálogo
 * puede tener decenas de miles de títulos y cambia a menudo, así que se pide al abrir cada pantalla y se recuerda en
 * memoria unos minutos. Lanza [ImportException] con el motivo si no se puede obtener.
 */
@Singleton
class DefaultXtreamCatalogRepository
    @Inject
    constructor(
        private val sources: DefaultSourceRepository,
        private val opener: XtreamOpener,
        private val secrets: SecretStore,
        private val clock: EpgClock,
    ) : XtreamCatalogRepository {
        private data class Cached(
            val at: Long,
            val value: Any,
        )

        private val cache = ConcurrentHashMap<String, Cached>()

        override suspend fun categories(
            sourceId: Long,
            kind: CatalogKind,
        ): List<CatalogCategory> {
            val action = if (kind == CatalogKind.MOVIES) "get_vod_categories" else "get_series_categories"
            return remembered("$sourceId/$action") {
                request(sourceId, action).use(XtreamParser::parseCategories).map { CatalogCategory(it.id, it.name) }
            }
        }

        /** Películas de [categoryId], o todas si es `null`. */
        override suspend fun movies(
            sourceId: Long,
            categoryId: String?,
        ): List<Movie> =
            remembered("$sourceId/movies/$categoryId") {
                request(sourceId, "get_vod_streams", categoryParams(categoryId)).use { input ->
                    XtreamCatalogParser
                        .parseVodStreams(input)
                        .map { Movie(it.streamId, it.name, it.posterUrl, it.categoryId, it.rating, it.extension) }
                        .toList()
                }
            }

        override suspend fun series(
            sourceId: Long,
            categoryId: String?,
        ): List<SeriesSummary> =
            remembered("$sourceId/series/$categoryId") {
                request(sourceId, "get_series", categoryParams(categoryId)).use { input ->
                    XtreamCatalogParser
                        .parseSeries(input)
                        .map {
                            SeriesSummary(
                                it.seriesId,
                                it.name,
                                it.coverUrl,
                                it.categoryId,
                                it.plot,
                                it.rating,
                                it.genre,
                                it.releaseDate,
                            )
                        }.toList()
                }
            }

        /** La ficha de [movie]; si el servidor no la da, una con lo que ya se sabe. */
        override suspend fun movieDetail(
            sourceId: Long,
            movie: Movie,
        ): MovieDetail =
            remembered("$sourceId/movie/${movie.id}") {
                val info =
                    request(sourceId, "get_vod_info", mapOf("vod_id" to movie.id.toString()))
                        .use(XtreamCatalogParser::parseVodInfo)
                MovieDetail(
                    movie =
                        movie.copy(
                            title = movie.title.ifEmpty { info?.name.orEmpty() },
                            posterUrl = movie.posterUrl ?: info?.posterUrl,
                            extension = movie.extension ?: info?.extension,
                        ),
                    plot = info?.plot,
                    cast = info?.cast,
                    director = info?.director,
                    genre = info?.genre,
                    releaseDate = info?.releaseDate,
                    duration = info?.duration,
                    backdropUrl = info?.backdropUrl,
                )
            }

        override suspend fun seriesDetail(
            sourceId: Long,
            series: SeriesSummary,
        ): SeriesDetail =
            remembered("$sourceId/seriesInfo/${series.id}") {
                val info =
                    request(sourceId, "get_series_info", mapOf("series_id" to series.id.toString()))
                        .use(XtreamCatalogParser::parseSeriesInfo)
                        ?: throw ImportException(ImportError.Empty)
                SeriesDetail(
                    series =
                        series.copy(
                            title = series.title.ifEmpty { info.name.orEmpty() },
                            coverUrl = series.coverUrl ?: info.coverUrl,
                            plot = series.plot ?: info.plot,
                            genre = series.genre ?: info.genre,
                            releaseDate = series.releaseDate ?: info.releaseDate,
                            rating = series.rating ?: info.rating,
                        ),
                    cast = info.cast,
                    episodes =
                        info.episodes.map {
                            Episode(
                                it.id,
                                it.season,
                                it.number,
                                it.title,
                                it.plot,
                                it.duration,
                                it.imageUrl,
                                it.extension,
                            )
                        },
                )
            }

        /** Olvida lo recordado (p. ej. tras cambiar de cuenta o para forzar una recarga). */
        override fun clearCache() = cache.clear()

        private fun categoryParams(categoryId: String?) = categoryId?.let { mapOf("category_id" to it) }.orEmpty()

        private suspend fun request(
            sourceId: Long,
            action: String,
            params: Map<String, String> = emptyMap(),
        ): java.io.InputStream {
            val source = account(sourceId)
            val password = source.credentialRef?.let(secrets::get) ?: throw ImportException(ImportError.PasswordMissing)
            return try {
                withContext(Dispatchers.IO) { opener.api(source, password, action, params) }
            } catch (e: IOException) {
                throw ImportException(e.importError(), e)
            }
        }

        private suspend fun account(sourceId: Long): Source =
            sources.getSource(sourceId)?.takeIf { it.type == SourceType.XTREAM }
                ?: throw ImportException(ImportError.Unknown)

        @Suppress("UNCHECKED_CAST")
        private suspend fun <T : Any> remembered(
            key: String,
            load: suspend () -> T,
        ): T {
            val now = clock.now()
            cache[key]?.takeIf { now - it.at < TTL_MS }?.let { return it.value as T }
            val value = withContext(Dispatchers.IO) { load() }
            if (cache.size >= MAX_ENTRIES) cache.clear()
            cache[key] = Cached(now, value)
            return value
        }

        private companion object {
            const val TTL_MS = 10 * 60 * 1_000L
            const val MAX_ENTRIES = 50
        }
    }
