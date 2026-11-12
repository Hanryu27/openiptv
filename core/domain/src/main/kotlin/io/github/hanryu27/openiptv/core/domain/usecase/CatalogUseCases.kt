package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.domain.playback.PlaybackController
import io.github.hanryu27.openiptv.core.domain.repository.ListVideosRepository
import io.github.hanryu27.openiptv.core.domain.repository.XtreamCatalogRepository
import io.github.hanryu27.openiptv.core.model.CatalogCategory
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.CinemaGroup
import io.github.hanryu27.openiptv.core.model.ListEpisode
import io.github.hanryu27.openiptv.core.model.ListSeries
import io.github.hanryu27.openiptv.core.model.Movie
import io.github.hanryu27.openiptv.core.model.MovieDetail
import io.github.hanryu27.openiptv.core.model.SeriesDetail
import io.github.hanryu27.openiptv.core.model.SeriesSummary
import io.github.hanryu27.openiptv.core.model.VodRequest
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Catálogo de películas y series de una cuenta Xtream (REQ-XT-02, REQ-XT-03). Lanzan `ImportException`. */
class LoadCatalogUseCase
    @Inject
    constructor(
        private val catalog: XtreamCatalogRepository,
    ) {
        suspend fun categories(
            sourceId: Long,
            kind: CatalogKind,
        ): List<CatalogCategory> = catalog.categories(sourceId, kind)

        suspend fun movies(
            sourceId: Long,
            categoryId: String?,
        ): List<Movie> = catalog.movies(sourceId, categoryId)

        suspend fun series(
            sourceId: Long,
            categoryId: String?,
        ): List<SeriesSummary> = catalog.series(sourceId, categoryId)

        suspend fun movieDetail(
            sourceId: Long,
            movie: Movie,
        ): MovieDetail = catalog.movieDetail(sourceId, movie)

        suspend fun seriesDetail(
            sourceId: Long,
            series: SeriesSummary,
        ): SeriesDetail = catalog.seriesDetail(sourceId, series)

        fun reload() = catalog.clearCache()
    }

/** Reproduce películas o episodios; la lista es la cola (los episodios de una serie, para pasar al siguiente). */
class PlayVodUseCase
    @Inject
    constructor(
        private val playback: PlaybackController,
    ) {
        operator fun invoke(
            requests: List<VodRequest>,
            startIndex: Int,
        ) = playback.playVod(requests, startIndex)
    }

/** Películas y series que vienen dentro de una lista M3U, agrupadas como en la lista (D40). */
class LoadListVideosUseCase
    @Inject
    constructor(
        private val videos: ListVideosRepository,
    ) {
        suspend fun sources(): Set<Long> = videos.sourcesWithVideos()

        suspend fun categories(
            sourceId: Long,
            kind: CatalogKind,
        ): List<CatalogCategory> = videos.categories(sourceId, kind)

        suspend fun channels(
            sourceId: Long,
            kind: CatalogKind,
            groupTitle: String?,
        ): List<Channel> = videos.channels(sourceId, kind, groupTitle)

        suspend fun series(
            sourceId: Long,
            groupTitle: String?,
        ): List<ListSeries> = videos.series(sourceId, groupTitle)

        suspend fun episodes(
            sourceId: Long,
            channelId: Long,
        ): List<ListEpisode> = videos.episodes(sourceId, channelId)

        suspend fun isList(sourceId: Long): Boolean = videos.isList(sourceId)
    }

/** Los grupos que el usuario ha marcado para verse en Cine, y cómo marcarlos. */
class CinemaGroupsUseCase
    @Inject
    constructor(
        private val videos: ListVideosRepository,
    ) {
        fun observe(): Flow<Set<CinemaGroup>> = videos.markedGroups()

        suspend fun set(
            sourceId: Long?,
            title: String,
            shown: Boolean,
        ) = videos.setShownInCinema(sourceId, title, shown)
    }
