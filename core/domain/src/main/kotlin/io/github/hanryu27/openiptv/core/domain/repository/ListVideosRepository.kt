package io.github.hanryu27.openiptv.core.domain.repository

import io.github.hanryu27.openiptv.core.model.CatalogCategory
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.CinemaGroup
import io.github.hanryu27.openiptv.core.model.ListEpisode
import io.github.hanryu27.openiptv.core.model.ListSeries
import kotlinx.coroutines.flow.Flow

/** Películas y series de las listas M3U, para la pestaña Cine. */
interface ListVideosRepository {
    suspend fun sourcesWithVideos(): Set<Long>

    suspend fun categories(
        sourceId: Long,
        kind: CatalogKind,
    ): List<CatalogCategory>

    /** Los canales de [groupTitle], o los de todos los grupos de ese [kind] si es `null`. */
    suspend fun channels(
        sourceId: Long,
        kind: CatalogKind,
        groupTitle: String?,
    ): List<Channel>

    suspend fun series(
        sourceId: Long,
        groupTitle: String?,
    ): List<ListSeries>

    suspend fun episodes(
        sourceId: Long,
        channelId: Long,
    ): List<ListEpisode>

    suspend fun isList(sourceId: Long): Boolean

    fun markedGroups(): Flow<Set<CinemaGroup>>

    /** Marca o desmarca [title] para Cine en [sourceId], o en todas las fuentes que lo tengan si es `null`. */
    suspend fun setShownInCinema(
        sourceId: Long?,
        title: String,
        shown: Boolean,
    )
}
