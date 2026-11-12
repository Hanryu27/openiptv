package io.github.hanryu27.openiptv.core.domain.repository

import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceDraft
import kotlinx.coroutines.flow.Flow

/** Fuentes (listas M3U y cuentas Xtream) y su importación. */
interface SourceRepository {
    fun observeSources(): Flow<List<Source>>

    suspend fun getSource(id: Long): Source?

    fun hasPassword(source: Source): Boolean

    suspend fun add(draft: SourceDraft): Long

    suspend fun update(
        id: Long,
        draft: SourceDraft,
    )

    suspend fun refresh(id: Long): Result<Int>

    suspend fun delete(id: Long)

    suspend fun refreshGuide(id: Long)

    /** Ids de las fuentes cuya guía se está descargando. */
    fun observeGuideBusy(): Flow<Set<Long>>
}
