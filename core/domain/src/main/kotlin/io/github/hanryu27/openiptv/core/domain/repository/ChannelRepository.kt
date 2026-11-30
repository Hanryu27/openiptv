package io.github.hanryu27.openiptv.core.domain.repository

import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelGroup
import kotlinx.coroutines.flow.Flow

/** Canales y grupos de las fuentes importadas. */
interface ChannelRepository {
    /**
     * Grupos de [sourceId] (o de todas las fuentes si es `null`). Con varias fuentes, los grupos con el mismo título
     * se fusionan; un grupo fusionado está oculto solo si lo está en todas.
     */
    fun observeGroups(sourceId: Long?): Flow<List<ChannelGroup>>

    fun observeChannels(
        sourceId: Long?,
        group: String,
    ): Flow<List<Channel>>

    /**
     * Canales de los grupos no ocultos de [sourceId] (o de todas las fuentes), en el orden de las listas, sin los de
     * los grupos [excludedGroups].
     */
    fun observeAllChannels(
        sourceId: Long?,
        excludedGroups: Set<String> = emptySet(),
    ): Flow<List<Channel>>

    /** Búsqueda por prefijo de palabras, sin distinguir mayúsculas ni tildes (REQ-CH-03). */
    fun search(
        query: String,
        sourceId: Long?,
    ): Flow<List<Channel>>

    suspend fun setGroupHidden(
        sourceId: Long?,
        title: String,
        hidden: Boolean,
    )

    suspend fun getChannel(id: Long): Channel?

    /** El canal [id] y sus cambios (p. ej. cuando una guía nueva se empareja con él). */
    fun observeChannel(id: Long): Flow<Channel?>
}
