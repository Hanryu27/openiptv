package io.github.hanryu27.openiptv.core.domain.playback

import androidx.media3.common.Player
import io.github.hanryu27.openiptv.core.model.CatchupRequest
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.PlaybackState
import io.github.hanryu27.openiptv.core.model.VodRequest
import kotlinx.coroutines.flow.StateFlow

/**
 * Lo único que las pantallas conocen de la reproducción. Por debajo habla con `PlaybackService` mediante un
 * `MediaController`; nunca con ExoPlayer directamente.
 */
@Suppress("TooManyFunctions") // Una orden por función: es la API de la reproducción hacia las pantallas.
interface PlaybackController {
    val state: StateFlow<PlaybackState>

    /**
     * La lista completa de canales de la última orden [play]: la cola de zapping. El reproductor solo carga una
     * ventana de ella, pero las pantallas pueden mostrar y elegir cualquier canal de la lista.
     */
    val queue: StateFlow<List<Channel>>

    /** El `MediaController` conectado, para pintar el vídeo; `null` mientras no hay conexión. */
    val player: StateFlow<Player?>

    /** Conecta con el servicio. Es idempotente y debe llamarse cuando la UI pasa a primer plano. */
    fun connect()

    /** Suelta la conexión (el servicio sigue reproduciendo si estaba sonando). */
    fun disconnect()

    /** Pone en cola [channels] (el grupo actual, para hacer zapping) y reproduce el de [startIndex]. La lista puede
     * tener miles de canales: el reproductor carga solo una ventana alrededor del actual y la desplaza al avanzar. */
    fun play(
        channels: List<Channel>,
        startIndex: Int,
    )

    /**
     * Reproduce películas o episodios de un catálogo Xtream (F4b): [requests] es la cola (p. ej. los episodios de una
     * serie) y se empieza por [startIndex]. La UI solo envía qué se quiere ver; el servicio construye la URL.
     */
    fun playVod(
        requests: List<VodRequest>,
        startIndex: Int,
    )

    /** Reproduce un programa pasado desde el principio (REQ-PLAY-09); el servicio construye la URL de catch-up. */
    fun playCatchup(request: CatchupRequest)

    /** Salta a [positionMs] dentro de lo que suena (películas y episodios). */
    fun seekTo(positionMs: Long)

    /** Avanza o retrocede [deltaMs] (negativo para retroceder) sin salirse del contenido. */
    fun seekBy(deltaMs: Long)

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
