package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.domain.playback.PlaybackController
import io.github.hanryu27.openiptv.core.domain.repository.EpgRepository
import io.github.hanryu27.openiptv.core.domain.repository.SourceRepository
import io.github.hanryu27.openiptv.core.model.CatchupRequest
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.EpgProgramme
import io.github.hanryu27.openiptv.core.model.NowNext
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** «Ahora» y «a continuación» de una lista de canales, por `id` de canal (REQ-EPG-05). */
class ObserveNowNextUseCase
    @Inject
    constructor(
        private val epg: EpgRepository,
    ) {
        operator fun invoke(channels: List<Channel>): Flow<Map<Long, NowNext>> = epg.observeNowNext(channels)

        operator fun invoke(channel: Channel): Flow<NowNext?> = epg.observeNowNext(channel)
    }

/** Programas de un canal en un intervalo, para la rejilla de la guía (REQ-EPG-06). */
class GetProgrammesUseCase
    @Inject
    constructor(
        private val epg: EpgRepository,
    ) {
        suspend operator fun invoke(
            channel: Channel,
            fromMillis: Long,
            toMillis: Long,
        ): List<EpgProgramme> = epg.programmes(channel, fromMillis, toMillis)
    }

/** Vuelve a importar en segundo plano la guía de una fuente. */
class RefreshGuideUseCase
    @Inject
    constructor(
        private val sources: SourceRepository,
    ) {
        suspend operator fun invoke(sourceId: Long) = sources.refreshGuide(sourceId)
    }

/** Fuentes cuya guía se está importando ahora. */
class ObserveGuideBusyUseCase
    @Inject
    constructor(
        private val sources: SourceRepository,
    ) {
        operator fun invoke(): Flow<Set<Long>> = sources.observeGuideBusy()
    }

/** Avisa de que se ha importado una guía, para que la rejilla vuelva a pedir sus programas. */
class ObserveGuideVersionUseCase
    @Inject
    constructor(
        private val epg: EpgRepository,
    ) {
        operator fun invoke(): Flow<Long?> = epg.observeGuideVersion()
    }

/** Reproduce desde el principio un programa pasado de la guía (REQ-PLAY-09); el servicio construye la URL. */
class PlayCatchupUseCase
    @Inject
    constructor(
        private val playback: PlaybackController,
    ) {
        operator fun invoke(
            channel: Channel,
            programme: EpgProgramme,
        ) = playback.playCatchup(
            CatchupRequest(
                channelId = channel.id,
                startMillis = programme.startMillis,
                stopMillis = programme.stopMillis,
                title = "${channel.name} · ${programme.title}",
                artworkUrl = channel.logoUrl,
            ),
        )
    }
