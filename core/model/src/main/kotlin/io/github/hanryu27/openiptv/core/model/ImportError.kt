package io.github.hanryu27.openiptv.core.model

/** Motivo por el que no se pudo importar una lista. La UI lo traduce a un mensaje comprensible. */
sealed interface ImportError {
    /** La dirección no es una URL http/https válida. */
    data object InvalidUrl : ImportError

    /** No se pudo conectar (sin red, DNS, tiempo de espera...). */
    data object Unreachable : ImportError

    /** El servidor respondió con un código HTTP de error. */
    data class Http(
        val code: Int,
    ) : ImportError

    /** El fichero local no existe o ya no tenemos permiso para leerlo. */
    data object FileUnavailable : ImportError

    /** La lista está vacía o no contiene canales. */
    data object Empty : ImportError

    /** El contenido no es una lista M3U. */
    data object NotPlaylist : ImportError

    data object Unknown : ImportError

    /** Forma compacta para guardarlo en la base de datos. */
    fun encode(): String =
        when (this) {
            InvalidUrl -> "invalid_url"
            Unreachable -> "unreachable"
            is Http -> "http:$code"
            FileUnavailable -> "file_unavailable"
            Empty -> "empty"
            NotPlaylist -> "not_playlist"
            Unknown -> "unknown"
        }

    companion object {
        fun decode(value: String?): ImportError? =
            when {
                value == null -> null
                value == "invalid_url" -> InvalidUrl
                value == "unreachable" -> Unreachable
                value.startsWith("http:") -> Http(value.removePrefix("http:").toIntOrNull() ?: 0)
                value == "file_unavailable" -> FileUnavailable
                value == "empty" -> Empty
                value == "not_playlist" -> NotPlaylist
                else -> Unknown
            }
    }
}

class ImportException(
    val error: ImportError,
    cause: Throwable? = null,
) : Exception(error.encode(), cause)
