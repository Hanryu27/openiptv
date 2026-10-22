package io.github.hanryu27.openiptv.core.playback

import androidx.media3.common.Player
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.PlaybackState
import kotlinx.coroutines.flow.StateFlow

/**
 * Lo único que las pantallas conocen de la reproducción. Por debajo habla con `PlaybackService` mediante un
 * `MediaController`; nunca con ExoPlayer directamente.
 */
interface PlaybackController {
    val state: StateFlow<PlaybackState>

    /** El `MediaController` conectado, para pintar el vídeo; `null` mientras no hay conexión. */
    val player: StateFlow<Player?>

    /** Conecta con el servicio. Es idempotente y debe llamarse cuando la UI pasa a primer plano. */
    fun connect()

    /** Suelta la conexión (el servicio sigue reproduciendo si estaba sonando). */
    fun disconnect()

    /** Pone en cola [channels] (el grupo actual, para hacer zapping) y reproduce el de [startIndex]. */
    fun play(
        channels: List<Channel>,
        startIndex: Int,
    )

    fun togglePlayPause()

    fun next()

    fun previous()

    /** Reintenta tras un error. */
    fun retry()

    /** Para y vacía la cola. */
    fun stop()

    /** Desactiva o activa la pista de vídeo; el sonido sigue (REQ-PLAY-08). */
    fun setAudioOnly(audioOnly: Boolean)

    fun selectAudioTrack(id: String)

    /** Elige una pista de subtítulos, o los desactiva con `null`. */
    fun selectTextTrack(id: String?)
}
