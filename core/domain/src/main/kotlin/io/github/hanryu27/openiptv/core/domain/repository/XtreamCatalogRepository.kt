package io.github.hanryu27.openiptv.core.domain.repository

import io.github.hanryu27.openiptv.core.model.CatalogCategory
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.Movie
import io.github.hanryu27.openiptv.core.model.MovieDetail
import io.github.hanryu27.openiptv.core.model.SeriesDetail
import io.github.hanryu27.openiptv.core.model.SeriesSummary

/** Catálogo de películas y series de una cuenta Xtream. */
interface XtreamCatalogRepository {
    suspend fun categories(
        sourceId: Long,
        kind: CatalogKind,
    ): List<CatalogCategory>

    suspend fun movies(
        sourceId: Long,
        categoryId: String?,
    ): List<Movie>

    suspend fun series(
        sourceId: Long,
        categoryId: String?,
    ): List<SeriesSummary>

    suspend fun movieDetail(
        sourceId: Long,
        movie: Movie,
    ): MovieDetail

    suspend fun seriesDetail(
        sourceId: Long,
        series: SeriesSummary,
    ): SeriesDetail

    fun clearCache()
}
