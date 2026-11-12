package io.github.hanryu27.openiptv.core.domain.repository

import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.EpgProgramme
import io.github.hanryu27.openiptv.core.model.NowNext
import kotlinx.coroutines.flow.Flow

/** Guía de programación (EPG). */
interface EpgRepository {
    fun observeNowNext(channels: List<Channel>): Flow<Map<Long, NowNext>>

    fun observeNowNext(channel: Channel): Flow<NowNext?>

    /** Programas de [channel] que tocan `[fromMillis, toMillis)`, con el `tvg-shift` del canal aplicado. */
    suspend fun programmes(
        channel: Channel,
        fromMillis: Long,
        toMillis: Long,
    ): List<EpgProgramme>

    fun observeGuideVersion(): Flow<Long?>
}
