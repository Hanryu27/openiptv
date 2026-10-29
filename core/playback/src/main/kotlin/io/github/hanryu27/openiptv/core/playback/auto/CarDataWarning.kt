package io.github.hanryu27.openiptv.core.playback.auto

/**
 * La primera vez que se reproduce desde el coche con datos móviles se avisa de que también se descarga el vídeo
 * (REQ-AUTO-05, D6): en un stream IPTV el audio no viaja aparte. El aviso no detiene la reproducción y no se repite.
 */
class CarDataWarning(
    private val isMetered: () -> Boolean,
    private val alreadyShown: suspend () -> Boolean,
    private val markShown: suspend () -> Unit,
) {
    /** `true` si hay que avisar ahora; en ese caso queda anotado y no se vuelve a pedir. */
    suspend fun shouldWarn(): Boolean {
        if (!isMetered() || alreadyShown()) return false
        markShown()
        return true
    }
}
