package io.github.hanryu27.openiptv.core.playback

import io.github.hanryu27.openiptv.core.model.PlaybackFailure

/**
 * Decide qué hacer cuando falla la reproducción (REQ-PLAY-06 y 07): reintentar con esperas crecientes si es un
 * fallo de red, o publicar el error de inmediato si no tiene arreglo esperando.
 *
 * No depende de Media3: el servicio le da las acciones concretas, lo que permite probar la política entera.
 */
class ConnectionRecovery(
    private val policy: ReconnectPolicy,
    /** Programa [action] dentro de `delayMs` milisegundos. */
    private val schedule: (delayMs: Long, action: () -> Unit) -> Unit,
    private val cancelScheduled: () -> Unit,
    /** Vuelve a preparar el reproductor. */
    private val retry: () -> Unit,
    /** Informa a las UIs: intento de reconexión en curso (0 = ninguno) y fallo definitivo, si lo hay. */
    private val publish: (attempt: Int, failure: PlaybackFailure?) -> Unit,
) {
    fun onError(failure: PlaybackFailure) {
        val delay = if (FailureClassifier.isRetryable(failure)) policy.nextDelayMs() else null
        if (delay == null) {
            publish(0, failure)
            return
        }
        publish(policy.attempts, null)
        schedule(delay, retry)
    }

    /** El stream vuelve a sonar: se olvidan los intentos y se limpia el estado de error. */
    fun onReady() {
        policy.reset()
        publish(0, null)
    }

    /** Cambio de canal: lo pendiente del anterior ya no importa. */
    fun onItemChanged() {
        cancelScheduled()
        policy.reset()
        publish(0, null)
    }
}
