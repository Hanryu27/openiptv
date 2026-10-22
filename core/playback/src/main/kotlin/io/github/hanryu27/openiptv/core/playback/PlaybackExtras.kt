package io.github.hanryu27.openiptv.core.playback

import android.os.Bundle
import io.github.hanryu27.openiptv.core.model.PlaybackFailure

/** Claves del `Bundle` de extras de la sesión, con el que el servicio informa del estado de la conexión. */
internal object SessionExtras {
    private const val KEY_RECONNECT_ATTEMPT = "reconnect_attempt"
    private const val KEY_FAILURE = "failure"

    fun create(
        reconnectAttempt: Int,
        failure: PlaybackFailure?,
    ): Bundle =
        Bundle().apply {
            putInt(KEY_RECONNECT_ATTEMPT, reconnectAttempt)
            failure?.let { putString(KEY_FAILURE, it.name) }
        }

    fun reconnectAttempt(extras: Bundle?): Int = extras?.getInt(KEY_RECONNECT_ATTEMPT, 0) ?: 0

    fun failure(extras: Bundle?): PlaybackFailure? =
        extras?.getString(KEY_FAILURE)?.let { name -> PlaybackFailure.entries.firstOrNull { it.name == name } }
}

/** Cabeceras HTTP de un canal, guardadas en los extras de los metadatos de su `MediaItem`. */
internal object HeaderExtras {
    private const val PREFIX = "header:"

    fun put(
        extras: Bundle,
        headers: Map<String, String>,
    ) {
        headers.forEach { (name, value) -> extras.putString(PREFIX + name, value) }
    }

    fun read(extras: Bundle?): Map<String, String> {
        if (extras == null) return emptyMap()
        return extras
            .keySet()
            .filter { it.startsWith(PREFIX) }
            .mapNotNull { key -> extras.getString(key)?.let { key.removePrefix(PREFIX) to it } }
            .toMap()
    }
}
