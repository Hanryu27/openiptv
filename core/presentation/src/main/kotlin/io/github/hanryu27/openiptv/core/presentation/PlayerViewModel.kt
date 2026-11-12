package io.github.hanryu27.openiptv.core.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.playback.PlaybackController
import io.github.hanryu27.openiptv.core.domain.usecase.AudioOnlySettingsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveChannelUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveFavoriteRefsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveNowNextUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ToggleFavoriteUseCase
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.NowNext
import io.github.hanryu27.openiptv.core.model.PlaybackState
import io.github.hanryu27.openiptv.core.model.ref
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlayerUiState(
    val playback: PlaybackState = PlaybackState(),
    val channel: Channel? = null,
    val isFavorite: Boolean = false,
    /** Programa actual y siguiente del canal, si tiene guía. */
    val nowNext: NowNext? = null,
    /** Hay que avisar de que el modo solo audio sigue descargando el vídeo (REQ-PLAY-08). */
    val showDataWarning: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions") // Un método por orden del reproductor: es su API hacia las pantallas.
@HiltViewModel
class PlayerViewModel
    @Inject
    constructor(
        private val playback: PlaybackController,
        observeChannel: ObserveChannelUseCase,
        observeNowNext: ObserveNowNextUseCase,
        observeFavoriteRefs: ObserveFavoriteRefsUseCase,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val audioOnly: AudioOnlySettingsUseCase,
    ) : ViewModel() {
        private val warning = MutableStateFlow(false)

        /** El `MediaController` conectado, para pintar el vídeo. */
        val player: StateFlow<Player?> = playback.player

        /** La lista completa de la que se eligió el canal, para mostrarla y elegir otro (zapping por lista). */
        val queue: StateFlow<List<Channel>> = playback.queue

        private val channel =
            playback.state
                .map { it.channelId }
                .distinctUntilChanged()
                .flatMapLatest { id -> if (id == null) flowOf(null) else observeChannel(id) }

        /** El canal con su programa; así, al cambiar de canal, el programa del anterior no se queda en pantalla. */
        private val channelWithProgramme =
            channel.flatMapLatest { current ->
                if (current == null) {
                    flowOf(null to null)
                } else {
                    observeNowNext(current).map { current to it }.onStart { emit(current to null) }
                }
            }

        val state: StateFlow<PlayerUiState> =
            combine(
                playback.state,
                channelWithProgramme,
                observeFavoriteRefs(),
                warning,
            ) { state, (current, programme), favorites, showWarning ->
                PlayerUiState(
                    playback = state,
                    channel = current,
                    isFavorite = current?.ref in favorites,
                    nowNext = programme,
                    showDataWarning = showWarning,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PlayerUiState())

        /** Salta al canal [index] de [queue]. */
        fun playQueueIndex(index: Int) {
            val list = playback.queue.value
            if (index in list.indices) playback.play(list, index)
        }

        fun togglePlayPause() = playback.togglePlayPause()

        /** Avanza o retrocede [deltaMs] en películas y episodios. */
        fun seekBy(deltaMs: Long) = playback.seekBy(deltaMs)

        fun seekTo(positionMs: Long) = playback.seekTo(positionMs)

        fun next() = playback.next()

        fun previous() = playback.previous()

        fun retry() = playback.retry()

        /** Sale del reproductor: se detiene la reproducción (el segundo plano es para cuando se abandona la app). */
        fun stop() = playback.stop()

        fun selectAudioTrack(id: String) = playback.selectAudioTrack(id)

        fun selectTextTrack(id: String?) = playback.selectTextTrack(id)

        fun toggleFavorite() {
            val current = state.value.channel ?: return
            viewModelScope.launch { toggleFavorite.invoke(current) }
        }

        /** Activa o desactiva el modo solo audio; la primera vez que se activa pide confirmar el aviso de datos. */
        fun toggleAudioOnly() {
            val enable = !state.value.playback.audioOnly
            if (!enable) {
                applyAudioOnly(false)
                return
            }
            viewModelScope.launch {
                if (audioOnly.dataWarningShown.first()) applyAudioOnly(true) else warning.value = true
            }
        }

        fun confirmDataWarning() {
            warning.value = false
            viewModelScope.launch { audioOnly.markDataWarningShown() }
            applyAudioOnly(true)
        }

        fun dismissDataWarning() {
            warning.value = false
        }

        private fun applyAudioOnly(enabled: Boolean) {
            playback.setAudioOnly(enabled)
            viewModelScope.launch { audioOnly.setAudioOnlyByDefault(enabled) }
        }
    }
