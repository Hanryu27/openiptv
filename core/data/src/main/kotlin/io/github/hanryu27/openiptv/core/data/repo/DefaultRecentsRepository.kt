package io.github.hanryu27.openiptv.core.data.repo

import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.RecentEntity
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.domain.repository.RecentsRepository
import io.github.hanryu27.openiptv.core.model.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultRecentsRepository
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
    ) : RecentsRepository {
        override fun observe(): Flow<List<Channel>> =
            database.recentDao().observeChannels().map { rows -> rows.map { it.toModel() } }

        /** Anota que [channel] se está reproduciendo; solo se conservan los [MAX_RECENTS] últimos (REQ-CH-05). */
        suspend fun record(
            channel: Channel,
            playedAt: Long = System.currentTimeMillis(),
        ) {
            database.recentDao().record(RecentEntity(channel.sourceId, channel.stableKey, playedAt), MAX_RECENTS)
        }

        companion object {
            const val MAX_RECENTS = 20
        }
    }
