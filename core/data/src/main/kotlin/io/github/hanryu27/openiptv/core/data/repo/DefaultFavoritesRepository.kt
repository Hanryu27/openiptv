package io.github.hanryu27.openiptv.core.data.repo

import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.domain.repository.FavoritesRepository
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelRef
import io.github.hanryu27.openiptv.core.model.ref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultFavoritesRepository
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
    ) : FavoritesRepository {
        /** Favoritos en el orden elegido por el usuario. */
        override fun observe(): Flow<List<Channel>> =
            database.favoriteDao().observeChannels().map { rows -> rows.map { it.toModel() } }

        /** Referencias de todos los favoritos, para pintar la estrella en cualquier lista. */
        override fun observeRefs(): Flow<Set<ChannelRef>> =
            database.favoriteDao().observeAll().map { rows ->
                rows.mapTo(HashSet()) { ChannelRef(it.sourceId, it.stableKey) }
            }

        override suspend fun toggle(channel: Channel) {
            database.favoriteDao().toggle(channel.sourceId, channel.stableKey)
        }

        /** Guarda [ordered] como nuevo orden de favoritos. */
        override suspend fun reorder(ordered: List<Channel>) {
            database.favoriteDao().reorder(ordered.map { it.ref.sourceId to it.ref.stableKey })
        }
    }
