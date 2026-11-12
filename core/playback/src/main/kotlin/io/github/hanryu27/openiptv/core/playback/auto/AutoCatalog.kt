package io.github.hanryu27.openiptv.core.playback.auto

import io.github.hanryu27.openiptv.core.data.repo.DefaultChannelRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultFavoritesRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultRecentsRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultSourceRepository
import io.github.hanryu27.openiptv.core.data.settings.DefaultSettingsRepository
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import javax.inject.Inject

/** Lo que Android Auto puede leer de la app: una foto del momento, no flujos (el coche pide cada lista al abrirla). */
interface AutoCatalog {
    suspend fun favorites(): List<Channel>

    suspend fun recents(): List<Channel>

    /** Grupos de la fuente activa en el móvil, o de todas fusionados si no hay ninguna (REQ-AUTO-06). */
    suspend fun groups(): List<ChannelGroup>

    /** Títulos de grupo que el usuario ha marcado para VOD (D40). */
    suspend fun markedVodTitles(): Set<String>

    suspend fun channelsOf(group: String): List<Channel>

    suspend fun search(query: String): List<Channel>

    /**
     * Avisa de qué rama del árbol ha cambiado ([AutoLibrary.FAVORITES], [AutoLibrary.RECENTS] o
     * [AutoLibrary.GROUPS]) para que el coche vuelva a pedirla: Android Auto guarda las listas que ya ha visto.
     */
    fun changes(): Flow<String>
}

class RepositoryAutoCatalog
    @Inject
    constructor(
        private val favorites: DefaultFavoritesRepository,
        private val recents: DefaultRecentsRepository,
        private val channels: DefaultChannelRepository,
        private val settings: DefaultSettingsRepository,
        private val sources: DefaultSourceRepository,
    ) : AutoCatalog {
        override suspend fun favorites(): List<Channel> = favorites.observe().first()

        override suspend fun recents(): List<Channel> = recents.observe().first()

        override suspend fun groups(): List<ChannelGroup> = channels.observeGroups(activeSource()).first()

        override suspend fun markedVodTitles(): Set<String> =
            settings.cinemaGroups
                .first()
                .mapTo(HashSet()) { it.title }

        override suspend fun channelsOf(group: String): List<Channel> =
            channels.observeChannels(activeSource(), group).first()

        override suspend fun search(query: String): List<Channel> = channels.search(query, activeSource()).first()

        /** La fuente elegida en el móvil, o `null` (todas) si no hay ninguna o ya no existe. */
        override fun changes(): Flow<String> =
            merge(
                favorites.observe().drop(1).map { AutoLibrary.FAVORITES },
                recents.observe().drop(1).map { AutoLibrary.RECENTS },
                // La fuente activa, los grupos marcados para VOD o los propios grupos (refresco, ocultar).
                combine(settings.activeSourceId, settings.cinemaGroups, channels.observeGroups(null)) { _, _, _ -> }
                    .drop(1)
                    .map { AutoLibrary.GROUPS },
            )

        private suspend fun activeSource(): Long? =
            settings.activeSourceId.first()?.takeIf { sources.getSource(it) != null }
    }
