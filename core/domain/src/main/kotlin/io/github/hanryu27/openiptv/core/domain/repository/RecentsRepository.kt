package io.github.hanryu27.openiptv.core.domain.repository

import io.github.hanryu27.openiptv.core.model.Channel
import kotlinx.coroutines.flow.Flow

/** Canales vistos recientemente. */
interface RecentsRepository {
    fun observe(): Flow<List<Channel>>
}
