package io.github.hanryu27.openiptv.core.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.hanryu27.openiptv.core.domain.playback.PlaybackController
import io.github.hanryu27.openiptv.core.model.CatchupRequest
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.PlaybackFailure
import io.github.hanryu27.openiptv.core.model.PlaybackState
import io.github.hanryu27.openiptv.core.model.VodRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Cliente de [PlaybackService] basado en `MediaController`. Todo ocurre en el hilo principal. */
@Singleton
class MediaControllerPlaybackController
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : PlaybackController {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val _state = MutableStateFlow(PlaybackState())
        private val _player = MutableStateFlow<Player?>(null)
        private val _queue = MutableStateFlow<List<Channel>>(emptyList())
        private var window: QueueWindow<Channel>? = null
        private var future: ListenableFuture<MediaController>? = null
        private var controller: MediaController? = null

        override val state: StateFlow<PlaybackState> = _state.asStateFlow()
        override val player: StateFlow<Player?> = _player.asStateFlow()
        override val queue: StateFlow<List<Channel>> = _queue.asStateFlow()

        private val listener =
            object : MediaController.Listener, Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) = refresh()

                override fun onExtrasChanged(
                    controller: MediaController,
                    extras: Bundle,
                ) = refresh()

                override fun onDisconnected(controller: MediaController) {
                    clear()
                }
            }

        override fun connect() {
            if (future != null) return
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val pending = MediaController.Builder(context, token).setListener(listener).buildAsync()
            future = pending
            scope.launch {
                val connected = runCatching { pending.await() }.getOrNull()
                if (connected == null || future !== pending) {
                    connected?.release()
                    if (future === pending) clear()
                    return@launch
                }
                controller = connected
                connected.addListener(listener)
                startProgressTicker()
                _player.value = connected
                refresh()
            }
        }

        override fun disconnect() {
            val pending = future ?: return
            controller?.removeListener(listener)
            controller?.release() ?: MediaController.releaseFuture(pending)
            clear()
        }

        override fun play(
            channels: List<Channel>,
            startIndex: Int,
        ) {
            if (channels.isEmpty()) return
            val index = startIndex.coerceIn(channels.indices)
            val newWindow = QueueWindow(channels)
            val items = newWindow.open(index).map(ChannelMediaItems::request)
            window = newWindow
            _queue.value = channels
            withController { c ->
                c.setMediaItems(items, newWindow.windowIndexOf(index), C.TIME_UNSET)
                c.prepare()
                c.play()
            }
        }

        override fun playVod(
            requests: List<VodRequest>,
            startIndex: Int,
        ) {
            if (requests.isEmpty()) return
            window = null
            _queue.value = emptyList()
            withController { c ->
                c.setMediaItems(
                    requests.map(ChannelMediaItems::request),
                    startIndex.coerceIn(requests.indices),
                    C.TIME_UNSET,
                )
                c.prepare()
                c.play()
            }
        }

        override fun playCatchup(request: CatchupRequest) {
            window = null
            _queue.value = emptyList()
            withController { c ->
                c.setMediaItems(listOf(ChannelMediaItems.request(request)), 0, C.TIME_UNSET)
                c.prepare()
                c.play()
            }
        }

        override fun seekTo(positionMs: Long) = withController { c -> seek(c, positionMs) }

        override fun seekBy(deltaMs: Long) = withController { c -> seek(c, c.currentPosition + deltaMs) }

        /** Salta dentro de lo que suena sin pasarse del final (un salto justo al final cambia de episodio). */
        private fun seek(
            c: MediaController,
            positionMs: Long,
        ) {
            if (!c.isCurrentMediaItemSeekable) return
            val duration = c.duration
            val limit = if (duration == C.TIME_UNSET) Long.MAX_VALUE else (duration - END_MARGIN_MS).coerceAtLeast(0)
            c.seekTo(positionMs.coerceIn(0, limit))
        }

        override fun togglePlayPause() =
            withController { c ->
                when {
                    c.playerError != null -> {
                        c.prepare()
                        c.play()
                    }
                    c.playWhenReady -> c.pause()
                    else -> c.play()
                }
            }

        override fun next() = withController { it.seekToNextMediaItem() }

        override fun previous() = withController { it.seekToPreviousMediaItem() }

        override fun retry() =
            withController { c ->
                c.prepare()
                c.play()
            }

        override fun stop() =
            withController { c ->
                c.stop()
                c.clearMediaItems()
            }

        override fun setAudioOnly(audioOnly: Boolean) =
            withController { c ->
                c.trackSelectionParameters =
                    c.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
                        .build()
            }

        override fun selectAudioTrack(id: String) = withController { c -> select(c, C.TRACK_TYPE_AUDIO, id) }

        override fun selectTextTrack(id: String?) =
            withController { c ->
                if (id == null) {
                    c.trackSelectionParameters =
                        c.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .build()
                } else {
                    select(c, C.TRACK_TYPE_TEXT, id)
                }
            }

        private fun select(
            c: MediaController,
            type: Int,
            id: String,
        ) {
            val (groupIndex, trackIndex) =
                id.split(':').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 }
                    ?: return
            val group =
                c.currentTracks.groups
                    .getOrNull(groupIndex)
                    ?.takeIf { it.type == type } ?: return
            c.trackSelectionParameters =
                c.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(type, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
                    .build()
        }

        /** Ejecuta [block] en cuanto hay un controlador conectado (conecta si hace falta). */
        private fun withController(block: (MediaController) -> Unit) {
            controller?.let(block) ?: run {
                connect()
                val pending = future ?: return
                scope.launch { runCatching { pending.await() }.getOrNull()?.let(block) }
            }
        }

        private companion object {
            const val PROGRESS_MS = 500L
            const val END_MARGIN_MS = 1_000L
        }

        private fun isOnDemand(mediaId: String?) = VodRequest.isVod(mediaId) || CatchupRequest.isCatchup(mediaId)

        private fun clear() {
            future = null
            controller = null
            _player.value = null
            _state.value = PlaybackState()
        }

        /** Desplaza la ventana de la cola si el canal actual se ha acercado a uno de sus extremos. */
        private fun slideWindow(c: MediaController) {
            val slide = window?.slide(c.currentMediaItemIndex) ?: return
            if (slide.prepend.isNotEmpty()) c.addMediaItems(0, slide.prepend.map(ChannelMediaItems::request))
            if (slide.append.isNotEmpty()) c.addMediaItems(slide.append.map(ChannelMediaItems::request))
            if (slide.removeFirst > 0) c.removeMediaItems(0, slide.removeFirst)
            if (slide.removeLast > 0) c.removeMediaItems(c.mediaItemCount - slide.removeLast, c.mediaItemCount)
        }

        private fun refresh() {
            val c = controller ?: return
            slideWindow(c)
            val extras = c.sessionExtras
            val failure = if (c.playerError != null) SessionExtras.failure(extras) ?: PlaybackFailure.UNKNOWN else null
            val disabled = c.trackSelectionParameters.disabledTrackTypes
            _state.update {
                PlaybackState(
                    connected = true,
                    channelId = c.currentMediaItem?.mediaId?.toLongOrNull(),
                    playWhenReady = c.playWhenReady,
                    isPlaying = c.isPlaying,
                    isBuffering = c.playbackState == Player.STATE_BUFFERING,
                    hasPrevious = c.hasPreviousMediaItem(),
                    hasNext = c.hasNextMediaItem(),
                    audioOnly = C.TRACK_TYPE_VIDEO in disabled,
                    reconnectAttempt = SessionExtras.reconnectAttempt(extras),
                    failure = failure,
                    audioTracks = c.currentTracks.options(context, C.TRACK_TYPE_AUDIO),
                    textTracks = c.currentTracks.options(context, C.TRACK_TYPE_TEXT),
                    textEnabled = C.TRACK_TYPE_TEXT !in disabled,
                    isVod = isOnDemand(c.currentMediaItem?.mediaId) || c.isFiniteVideo(),
                    title =
                        c.currentMediaItem
                            ?.mediaMetadata
                            ?.title
                            ?.toString(),
                    positionMs = c.currentPosition.coerceAtLeast(0),
                    durationMs = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0,
                )
            }
        }

        /**
         * Un canal de lista que es en realidad una película (D40): no es directo, se puede mover y tiene duración, así
         * que se le ofrecen los controles de vídeo a la carta.
         */
        private fun MediaController.isFiniteVideo() =
            currentMediaItem != null &&
                !isCurrentMediaItemLive &&
                isCurrentMediaItemSeekable &&
                duration > 0 &&
                duration != C.TIME_UNSET

        /** Mientras suena un título con duración, la posición avanza sin eventos: se refresca cada medio segundo. */
        private fun startProgressTicker() {
            scope.launch {
                while (isActive) {
                    delay(PROGRESS_MS)
                    val c = controller ?: continue
                    if (_state.value.isVod && c.isPlaying) refresh()
                }
            }
        }
    }
