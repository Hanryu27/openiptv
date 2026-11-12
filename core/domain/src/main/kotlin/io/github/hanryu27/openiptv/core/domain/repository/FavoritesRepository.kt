package io.github.hanryu27.openiptv.core.domain.repository

import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelRef
import kotlinx.coroutines.flow.Flow

/** Canales favoritos, en el orden del usuario. */
interface FavoritesRepository {
    fun observe(): Flow<List<Channel>>

    fun observeRefs(): Flow<Set<ChannelRef>>

    suspend fun toggle(channel: Channel)

    suspend fun reorder(ordered: List<Channel>)
}
