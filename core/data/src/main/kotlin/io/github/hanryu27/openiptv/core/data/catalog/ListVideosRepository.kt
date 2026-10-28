package io.github.hanryu27.openiptv.core.data.catalog

import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.data.settings.CinemaGroup
import io.github.hanryu27.openiptv.core.data.settings.SettingsRepository
import io.github.hanryu27.openiptv.core.model.CatalogCategory
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Películas y series que vienen dentro de una lista M3U (D40). Un grupo cuenta como película o serie si la mayoría de
 * sus URLs son `/movie/` o `/series/`, o si el usuario lo ha marcado para Cine; sus elementos son canales normales y
 * se reproducen como tales, sin ficha ni temporadas.
 */
@Singleton
class ListVideosRepository
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
        private val settings: SettingsRepository,
    ) {
        /** Tipo de cada grupo de [sourceId] que debe verse en Cine, en el orden de la lista. */
        private suspend fun videoGroups(sourceId: Long): Map<String, CatalogKind> {
            val forced =
                settings.cinemaGroups
                    .first()
                    .filter { it.sourceId == sourceId }
                    .map(
                        CinemaGroup::title,
                    ).toSet()
            val result = LinkedHashMap<String, CatalogKind>()
            for (row in database.channelDao().videoGroups(sourceId)) {
                val kind =
                    when {
                        row.series > row.movies -> CatalogKind.SERIES
                        row.movies > 0 -> CatalogKind.MOVIES
                        row.title in forced -> CatalogKind.MOVIES
                        else -> null
                    }
                if (kind != null) result[row.title] = kind
            }
            return result
        }

        /** Las fuentes de lista con algún grupo para Cine. Las cuentas Xtream no cuentan: tienen su propio catálogo. */
        suspend fun sourcesWithVideos(): Set<Long> =
            database
                .sourceDao()
                .getAll()
                .filter { it.type != SourceType.XTREAM.name && videoGroups(it.id).isNotEmpty() }
                .map { it.id }
                .toSet()

        suspend fun categories(
            sourceId: Long,
            kind: CatalogKind,
        ): List<CatalogCategory> =
            videoGroups(sourceId).filterValues { it == kind }.keys.map { CatalogCategory(it, it.trim()) }

        /** Los canales de [groupTitle], o los de todos los grupos de ese [kind] si es `null`. */
        suspend fun channels(
            sourceId: Long,
            kind: CatalogKind,
            groupTitle: String?,
        ): List<Channel> {
            val groups =
                videoGroups(sourceId).filterValues { it == kind }.keys.filter { groupTitle == null || it == groupTitle }
            if (groups.isEmpty()) return emptyList()
            return database.channelDao().inGroups(sourceId, groups).map { it.toModel() }
        }

        /** Los grupos marcados para Cine por el usuario. */
        fun markedGroups(): Flow<Set<CinemaGroup>> = settings.cinemaGroups

        /** Marca o desmarca [title] para Cine en [sourceId], o en todas las fuentes que lo tengan si es `null`. */
        suspend fun setShownInCinema(
            sourceId: Long?,
            title: String,
            shown: Boolean,
        ) {
            val ids = sourceId?.let(::listOf) ?: database.groupDao().sourcesWithGroup(title)
            ids.forEach { settings.setCinemaGroup(CinemaGroup(it, title), shown) }
        }
    }
