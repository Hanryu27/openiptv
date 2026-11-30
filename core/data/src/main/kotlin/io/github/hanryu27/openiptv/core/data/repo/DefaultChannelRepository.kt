package io.github.hanryu27.openiptv.core.data.repo

import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.domain.repository.ChannelRepository
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelGroup
import io.github.hanryu27.openiptv.core.model.normalizeForSearch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultChannelRepository
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
    ) : ChannelRepository {
        /**
         * Grupos de [sourceId] (o de todas las fuentes si es `null`). Con varias fuentes, los grupos con el mismo
         * título se fusionan; un grupo fusionado está oculto solo si lo está en todas.
         */
        override fun observeGroups(sourceId: Long?): Flow<List<ChannelGroup>> =
            database.groupDao().observe(sourceId).map { rows ->
                val groups = rows.map { it.toModel() }
                if (sourceId != null) groups else merge(groups)
            }

        override fun observeChannels(
            sourceId: Long?,
            group: String,
        ): Flow<List<Channel>> =
            database.channelDao().observeByGroup(sourceId, group).map { rows -> rows.map { it.toModel() } }

        override fun observeAllChannels(
            sourceId: Long?,
            excludedGroups: Set<String>,
        ): Flow<List<Channel>> =
            database.channelDao().observeVisible(sourceId, excludedGroups).map { rows -> rows.map { it.toModel() } }

        /** Búsqueda por prefijo de palabras, sin distinguir mayúsculas ni tildes (REQ-CH-03). */
        override fun search(
            query: String,
            sourceId: Long?,
        ): Flow<List<Channel>> {
            val match = SearchQuery.toMatch(query.normalizeForSearch()) ?: return flowOf(emptyList())
            return database.channelDao().search(match, sourceId, SEARCH_LIMIT).map { rows -> rows.map { it.toModel() } }
        }

        override suspend fun getChannel(id: Long): Channel? = database.channelDao().get(id)?.toModel()

        /** El canal [id] y sus cambios (p. ej. cuando una guía nueva se empareja con él). */
        override fun observeChannel(id: Long): Flow<Channel?> = database.channelDao().observe(id).map { it?.toModel() }

        /** Canales por id, en el orden pedido; los ids que no existen se omiten. */
        suspend fun getChannels(ids: List<Long>): List<Channel> {
            val byId = ids.chunked(ID_CHUNK).flatMap { database.channelDao().getByIds(it) }.associateBy { it.id }
            return ids.mapNotNull { byId[it]?.toModel() }
        }

        override suspend fun setGroupHidden(
            sourceId: Long?,
            title: String,
            hidden: Boolean,
        ) {
            database.groupDao().setHidden(sourceId, title, hidden)
        }

        private fun merge(groups: List<ChannelGroup>): List<ChannelGroup> {
            val merged = LinkedHashMap<String, ChannelGroup>()
            for (group in groups) {
                val previous = merged[group.title]
                merged[group.title] =
                    if (previous == null) {
                        group
                    } else {
                        previous.copy(
                            channelCount = previous.channelCount + group.channelCount,
                            videoCount = previous.videoCount + group.videoCount,
                            hidden = previous.hidden && group.hidden,
                        )
                    }
            }
            return merged.values.toList()
        }

        private companion object {
            const val SEARCH_LIMIT = 500
            const val ID_CHUNK = 500
        }
    }

/** Convierte lo que escribe el usuario en una expresión `MATCH` de FTS4 segura. */
internal object SearchQuery {
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

    fun toMatch(normalized: String): String? {
        val tokens = normalized.split(NON_WORD).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" ") { "$it*" }
    }
}
