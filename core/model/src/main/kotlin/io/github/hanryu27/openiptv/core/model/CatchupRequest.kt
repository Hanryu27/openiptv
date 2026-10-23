package io.github.hanryu27.openiptv.core.model

/**
 * Un programa pasado que la UI pide ver desde el principio (REQ-PLAY-09). Como con las películas, la UI no maneja URLs:
 * solo envía este `mediaId` (`catchup:<canal>:<inicio>:<fin>`) y el servicio construye la URL con la contraseña.
 */
data class CatchupRequest(
    val channelId: Long,
    val startMillis: Long,
    val stopMillis: Long,
    val title: String,
    val artworkUrl: String? = null,
) {
    val mediaId: String get() = "$PREFIX$channelId:$startMillis:$stopMillis"

    companion object {
        const val PREFIX = "catchup:"

        fun isCatchup(mediaId: String?): Boolean = mediaId?.startsWith(PREFIX) == true

        /** Reconstruye la petición de un `mediaId`; el título y la carátula los pone quien llama. */
        fun parse(
            mediaId: String,
            title: String = "",
            artworkUrl: String? = null,
        ): CatchupRequest? {
            val parts = mediaId.removePrefix(PREFIX).split(':')
            if (!isCatchup(mediaId) || parts.size != PARTS) return null
            val channel = parts[INDEX_CHANNEL].toLongOrNull()
            val start = parts[INDEX_START].toLongOrNull()
            val stop = parts[INDEX_STOP].toLongOrNull()
            return if (channel == null || start == null || stop == null) {
                null
            } else {
                CatchupRequest(channel, start, stop, title, artworkUrl)
            }
        }

        private const val PARTS = 3
        private const val INDEX_CHANNEL = 0
        private const val INDEX_START = 1
        private const val INDEX_STOP = 2
    }
}

/** `true` si en el canal [Channel.catchupType] se puede ver desde el principio un programa que empezó en [startMillis]. */
fun Channel.canCatchUp(
    startMillis: Long,
    nowMillis: Long,
): Boolean = CatchupUrls.isAvailable(catchupType, catchupDays, startMillis, nowMillis)
