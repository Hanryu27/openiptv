package io.github.hanryu27.openiptv.core.data.importer

import androidx.room.withTransaction
import io.github.hanryu27.openiptv.core.data.db.ChannelEntity
import io.github.hanryu27.openiptv.core.data.db.GroupEntity
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import javax.inject.Inject
import javax.inject.Singleton

/** Sustituye los canales y grupos de una fuente por los de una importación, en una sola transacción. */
@Singleton
class ChannelWriter
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
    ) {
        /**
         * Guarda [channels] (ya con su `sortIndex`) como los canales de [sourceId]. Los grupos salen de
         * `groupTitle`: primero los de [groupOrder] que tengan canales, y después los demás por orden de aparición.
         * Se conservan los grupos que el usuario ocultó. Devuelve el número de canales guardados.
         */
        suspend fun replace(
            sourceId: Long,
            channels: Iterator<ChannelEntity>,
            groupOrder: List<String> = emptyList(),
        ): Int {
            var total = 0
            database.withTransaction {
                val hidden = database.groupDao().hiddenTitles(sourceId).toSet()
                database.channelDao().deleteBySource(sourceId)
                database.groupDao().deleteBySource(sourceId)

                val used = LinkedHashSet<String>()
                val batch = ArrayList<ChannelEntity>(BATCH_SIZE)
                while (channels.hasNext()) {
                    val channel = channels.next()
                    used += channel.groupTitle
                    batch += channel
                    total++
                    if (batch.size == BATCH_SIZE) {
                        database.channelDao().insertAll(batch)
                        batch.clear()
                    }
                }
                if (batch.isNotEmpty()) database.channelDao().insertAll(batch)
                val ordered = groupOrder.filter { it in used }.distinct() + (used - groupOrder.toSet())
                database.groupDao().insertAll(
                    ordered.mapIndexed {
                        index,
                        title,
                        ->
                        GroupEntity(sourceId, title, index, hidden = title in hidden)
                    },
                )
            }
            return total
        }

        private companion object {
            const val BATCH_SIZE = 1_000
        }
    }
