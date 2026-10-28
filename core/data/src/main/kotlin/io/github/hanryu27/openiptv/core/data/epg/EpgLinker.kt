package io.github.hanryu27.openiptv.core.data.epg

import androidx.room.withTransaction
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import javax.inject.Inject
import javax.inject.Singleton

/** Guarda en cada canal de una fuente el canal de la guía que le corresponde. */
@Singleton
class EpgLinker
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
    ) {
        /**
         * Vuelve a emparejar los canales de [sourceId] con su guía actual. Se llama al terminar una importación de la
         * guía y de la lista, porque cualquiera de las dos puede cambiar el resultado.
         */
        suspend fun relink(sourceId: Long) {
            val epgChannels = database.epgDao().channelsOf(sourceId)
            val candidates = database.channelDao().epgCandidates(sourceId)
            val links = EpgLinking.link(candidates, epgChannels)
            database.withTransaction {
                if (epgChannels.isEmpty()) {
                    database.channelDao().clearEpgLinks(sourceId)
                } else {
                    for (candidate in candidates) {
                        val target = links[candidate.id]
                        if (target != candidate.epgChannelId) database.channelDao().setEpgChannel(candidate.id, target)
                    }
                }
            }
        }
    }
