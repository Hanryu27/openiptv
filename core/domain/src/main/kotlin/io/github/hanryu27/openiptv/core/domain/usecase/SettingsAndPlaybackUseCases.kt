package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.domain.playback.PlaybackController
import io.github.hanryu27.openiptv.core.domain.repository.SettingsRepository
import io.github.hanryu27.openiptv.core.model.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class ObserveSelectedSourceUseCase
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) {
        operator fun invoke(): Flow<Long?> = settings.activeSourceId
    }

class SelectSourceUseCase
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) {
        suspend operator fun invoke(sourceId: Long?) = settings.setActiveSourceId(sourceId)
    }

class AudioOnlySettingsUseCase
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) {
        val audioOnlyByDefault: Flow<Boolean> get() = settings.audioOnlyByDefault
        val dataWarningShown: Flow<Boolean> get() = settings.dataWarningShown

        suspend fun setAudioOnlyByDefault(value: Boolean) = settings.setAudioOnlyByDefault(value)

        suspend fun markDataWarningShown() = settings.setDataWarningShown(true)
    }

/** Reproduce un canal dentro de la lista en la que se eligió, para poder hacer zapping con anterior/siguiente. */
class PlayChannelsUseCase
    @Inject
    constructor(
        private val playback: PlaybackController,
        private val settings: SettingsRepository,
    ) {
        suspend operator fun invoke(
            channels: List<Channel>,
            index: Int,
        ) {
            playback.setAudioOnly(settings.audioOnlyByDefault.first())
            playback.play(channels, index)
        }
    }
