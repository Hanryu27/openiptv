package io.github.hanryu27.openiptv.core.playback.auto

/**
 * Mientras haya un coche conectado no se dibuja vídeo (REQ-AUTO-03): se desactiva la pista de vídeo y, cuando se
 * desconecta el último, se deja como estaba (si el usuario ya tenía el modo solo audio, sigue activo).
 */
class CarAudioOnly(
    private val isVideoDisabled: () -> Boolean,
    private val setVideoDisabled: (Boolean) -> Unit,
) {
    private val cars = HashSet<Any>()

    /** Cómo estaba el vídeo antes de conectarse el primer coche. */
    private var videoWasDisabled = false

    fun onCarConnected(car: Any) {
        if (cars.isEmpty()) videoWasDisabled = isVideoDisabled()
        cars += car
        setVideoDisabled(true)
    }

    fun onCarDisconnected(car: Any) {
        if (!cars.remove(car) || cars.isNotEmpty()) return
        setVideoDisabled(videoWasDisabled)
    }

    val carConnected: Boolean get() = cars.isNotEmpty()
}
