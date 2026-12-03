package io.github.hanryu27.openiptv.core.model

/** Por qué falló la reproducción (REQ-PLAY-07). */
enum class PlaybackFailure {
    /** Sin conexión, tiempo de espera o error del servidor (5xx). */
    NETWORK,

    /** El stream está en la red local y falta el permiso para acceder a ella (Android 17+, D54). */
    LOCAL_NETWORK,

    /** El servidor rechazó la petición (401/403). */
    FORBIDDEN,

    /** El stream no existe (404/410). */
    NOT_FOUND,

    /**
     * El servidor responde, pero lo que manda no es un stream reconocible: normalmente nada (canal caído) o una
     * página de error.
     */
    NO_STREAM,

    /** Contenedor o códec que el dispositivo no puede reproducir. */
    UNSUPPORTED_FORMAT,

    UNKNOWN,
}

/** Una pista de audio o de subtítulos que el usuario puede elegir. */
data class TrackOption(
    val id: String,
    val label: String,
    val selected: Boolean,
)

/** Estado de la reproducción tal y como lo ve la UI. */
data class PlaybackState(
    val connected: Boolean = false,
    /** Id del canal que suena (o está cargando), o `null` si no hay nada en cola. */
    val channelId: Long? = null,
    val playWhenReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val audioOnly: Boolean = false,
    /** Intento de reconexión en curso (1 a 3), o 0 si no se está reconectando. */
    val reconnectAttempt: Int = 0,
    val failure: PlaybackFailure? = null,
    val audioTracks: List<TrackOption> = emptyList(),
    val textTracks: List<TrackOption> = emptyList(),
    /** `true` si se están mostrando subtítulos. */
    val textEnabled: Boolean = false,
    /** `true` si suena una película, un episodio o un programa en diferido (F4b, F4c): no es un directo. */
    val isVod: Boolean = false,
    /** Título de lo que suena si no es un canal (películas y episodios). */
    val title: String? = null,
    val positionMs: Long = 0,
    /** Duración total, o 0 si aún no se conoce o es un directo. */
    val durationMs: Long = 0,
)
