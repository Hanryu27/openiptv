package io.github.hanryu27.openiptv.core.data.catalog

import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.data.settings.DefaultSettingsRepository
import io.github.hanryu27.openiptv.core.domain.repository.ListVideosRepository
import io.github.hanryu27.openiptv.core.model.CatalogCategory
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.CinemaGroup
import io.github.hanryu27.openiptv.core.model.ListEpisode
import io.github.hanryu27.openiptv.core.model.ListSeries
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.parseEpisodeName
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
class DefaultListVideosRepository
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
        private val settings: DefaultSettingsRepository,
    ) : ListVideosRepository {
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
        override suspend fun sourcesWithVideos(): Set<Long> =
            database
                .sourceDao()
                .getAll()
                .filter { it.type != SourceType.XTREAM.name && videoGroups(it.id).isNotEmpty() }
                .map { it.id }
                .toSet()

        override suspend fun categories(
            sourceId: Long,
            kind: CatalogKind,
        ): List<CatalogCategory> =
            videoGroups(sourceId).filterValues { it == kind }.keys.map { CatalogCategory(it, it.trim()) }

        /** Los canales de [groupTitle], o los de todos los grupos de ese [kind] si es `null`. */
        override suspend fun channels(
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
        override fun markedGroups(): Flow<Set<CinemaGroup>> = settings.cinemaGroups

        /**
         * Las series de [groupTitle] (o de todos los grupos de serie si es `null`): los episodios con el mismo nombre
         * de serie, dentro de un grupo, se agrupan en una. Un canal con otro formato cuenta como una serie de un
         * episodio. Respeta el orden de la lista.
         */
        override suspend fun series(
            sourceId: Long,
            groupTitle: String?,
        ): List<ListSeries> {
            val grouped = LinkedHashMap<Pair<String, String>, MutableList<Channel>>()
            for (channel in channels(sourceId, CatalogKind.SERIES, groupTitle)) {
                val name = parseEpisodeName(channel.name)?.series ?: channel.name
                grouped.getOrPut(channel.groupTitle to name.lowercase()) { ArrayList() } += channel
            }
            return grouped.values.map { episodes ->
                val first = episodes.first()
                ListSeries(
                    firstChannelId = first.id,
                    title = parseEpisodeName(first.name)?.series ?: first.name,
                    logoUrl = episodes.firstNotNullOfOrNull { it.logoUrl },
                    episodeCount = episodes.size,
                )
            }
        }

        /** Los episodios de la serie a la que pertenece [channelId], por temporada y número. */
        override suspend fun episodes(
            sourceId: Long,
            channelId: Long,
        ): List<ListEpisode> {
            val first = database.channelDao().get(channelId)?.toModel() ?: return emptyList()
            val name = parseEpisodeName(first.name)?.series ?: return listOf(ListEpisode(first, 1, 1, ""))
            val inGroup = database.channelDao().inGroups(sourceId, listOf(first.groupTitle)).map { it.toModel() }
            return inGroup
                .mapNotNull { channel ->
                    parseEpisodeName(channel.name)
                        ?.takeIf { it.series.equals(name, ignoreCase = true) }
                        ?.let { ListEpisode(channel, it.season, it.number, it.title) }
                }.sortedWith(compareBy({ it.season }, { it.number }))
        }

        /** `true` si [sourceId] es una lista (no una cuenta Xtream). */
        override suspend fun isList(sourceId: Long): Boolean =
            database.sourceDao().get(sourceId)?.let { it.type != SourceType.XTREAM.name } ?: false

        /** Marca o desmarca [title] para Cine en [sourceId], o en todas las fuentes que lo tengan si es `null`. */
        override suspend fun setShownInCinema(
            sourceId: Long?,
            title: String,
            shown: Boolean,
        ) {
            val ids = sourceId?.let(::listOf) ?: database.groupDao().sourcesWithGroup(title)
            ids.forEach { settings.setCinemaGroup(CinemaGroup(it, title), shown) }
        }
    }
