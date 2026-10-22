package io.github.hanryu27.openiptv.core.playback

/**
 * Esperas crecientes entre reintentos cuando se corta un stream (REQ-PLAY-06): 1 s, 3 s y 8 s; después se
 * rinde y la UI muestra el error.
 */
class ReconnectPolicy(
    private val delaysMs: List<Long> = DEFAULT_DELAYS_MS,
) {
    /** Reintentos ya programados desde el último [reset]. */
    var attempts = 0
        private set

    /** Espera antes del siguiente reintento, o `null` si ya se agotaron. */
    fun nextDelayMs(): Long? {
        val delay = delaysMs.getOrNull(attempts) ?: return null
        attempts++
        return delay
    }

    fun reset() {
        attempts = 0
    }

    companion object {
        val DEFAULT_DELAYS_MS = listOf(1_000L, 3_000L, 8_000L)
    }
}
