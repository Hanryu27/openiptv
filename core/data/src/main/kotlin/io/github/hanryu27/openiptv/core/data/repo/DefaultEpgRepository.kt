package io.github.hanryu27.openiptv.core.data.repo

import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.ProgrammeEntity
import io.github.hanryu27.openiptv.core.data.epg.EpgClock
import io.github.hanryu27.openiptv.core.domain.repository.EpgRepository
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.EpgProgramme
import io.github.hanryu27.openiptv.core.model.NowNext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.transform
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Consultas a la guía: qué dan ahora y a continuación los canales, y la programación de un canal (REQ-EPG-05, 06). */
@Singleton
class DefaultEpgRepository
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
        private val clock: EpgClock,
    ) : EpgRepository {
        private val dao get() = database.epgDao()

        /**
         * «Ahora» y «a continuación» de cada canal de [channels] que tenga guía, por `id` de canal. Se actualiza cada
         * minuto y cuando se importa una guía nueva.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observeNowNext(channels: List<Channel>): Flow<Map<Long, NowNext>> {
            val linked = channels.filter { it.epgChannelId != null }
            if (linked.isEmpty()) return flowOf(emptyMap())
            return combine(minuteTicks(), imports()) { _, _ -> }
                .mapLatest { nowNext(linked) }
                .flowOn(Dispatchers.Default)
        }

        /** Lo mismo para un solo canal; `null` si no tiene guía. */
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observeNowNext(channel: Channel): Flow<NowNext?> {
            val linked = channel.epgChannelId?.let { listOf(channel) } ?: return flowOf(null)
            return combine(minuteTicks(), imports()) { _, _ -> }
                .mapLatest { nowNext(linked)[channel.id] }
                .flowOn(Dispatchers.Default)
        }

        /** Cambia al importarse una guía (con un respiro entre avisos); las pantallas la usan para recargar. */
        override fun observeGuideVersion(): Flow<Long?> = imports()

        /** Programas de [channel] que tocan `[fromMillis, toMillis)`, con el `tvg-shift` del canal aplicado. */
        override suspend fun programmes(
            channel: Channel,
            fromMillis: Long,
            toMillis: Long,
        ): List<EpgProgramme> {
            val epgId = channel.epgChannelId ?: return emptyList()
            val shift = shiftMillis(channel)
            return dao.between(epgId, fromMillis - shift, toMillis - shift).map { it.toModel(shift) }
        }

        private suspend fun nowNext(channels: List<Channel>): Map<Long, NowNext> {
            val now = clock.now()
            val result = HashMap<Long, NowNext>(channels.size)
            // Los canales se agrupan por desfase porque cada grupo mira un instante distinto de la guía.
            for ((shiftMinutes, group) in channels.groupBy { it.epgShiftMinutes }) {
                val shift = TimeUnit.MINUTES.toMillis(shiftMinutes.toLong())
                val at = now - shift
                val ids = group.mapNotNull { it.epgChannelId }.distinct()
                val airing = HashMap<Long, ProgrammeEntity>()
                val upcoming = HashMap<Long, ProgrammeEntity>()
                for (chunk in ids.chunked(ID_CHUNK)) {
                    // Si se solapan dos programas, manda el que empezó más tarde.
                    dao.airing(chunk, at).forEach {
                        airing.merge(it.epgChannelId, it) { a, b ->
                            if (b.start >
                                a.start
                            ) {
                                b
                            } else {
                                a
                            }
                        }
                    }
                    dao.upcoming(chunk, at).forEach { upcoming.putIfAbsent(it.epgChannelId, it) }
                }
                for (channel in group) {
                    val id = channel.epgChannelId ?: continue
                    val pair = NowNext(airing[id]?.toModel(shift), upcoming[id]?.toModel(shift))
                    if (pair.now != null || pair.next != null) result[channel.id] = pair
                }
            }
            return result
        }

        private fun shiftMillis(channel: Channel) = TimeUnit.MINUTES.toMillis(channel.epgShiftMinutes.toLong())

        /** Emite ya y después al comenzar cada minuto, que es cuando cambian las barras de progreso. */
        private fun minuteTicks(): Flow<Unit> =
            flow {
                while (true) {
                    emit(Unit)
                    delay(MINUTE_MS - clock.now() % MINUTE_MS)
                }
            }

        /**
         * Avisa de que hay programas nuevos. Una importación inserta miles de lotes seguidos: el primer aviso pasa en
         * el acto y los siguientes se agrupan, como mucho uno cada medio segundo.
         */
        private fun imports(): Flow<Long?> =
            dao
                .observeVersion()
                .conflate()
                .transform {
                    emit(it)
                    delay(IMPORT_THROTTLE_MS)
                }

        private fun ProgrammeEntity.toModel(shiftMillis: Long) =
            EpgProgramme(title, description, category, start + shiftMillis, stop + shiftMillis)

        private companion object {
            const val MINUTE_MS = 60_000L
            const val IMPORT_THROTTLE_MS = 500L
            const val ID_CHUNK = 400
        }
    }
