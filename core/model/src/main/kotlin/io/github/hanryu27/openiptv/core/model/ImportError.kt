package io.github.hanryu27.openiptv.core.model

/** Motivo por el que no se pudo importar una lista. La UI lo traduce a un mensaje comprensible. */
sealed interface ImportError {
    /** La dirección no es una URL http/https válida. */
    data object InvalidUrl : ImportError

    /** No se pudo conectar (sin red, DNS, tiempo de espera...). */
    data object Unreachable : ImportError

    /** El servidor está en la red local y falta el permiso para acceder a ella (Android 17+, D54). */
    data object LocalNetworkDenied : ImportError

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

    /** El contenido no es una guía XMLTV. */
    data object NotGuide : ImportError

    /** El servidor no es una API Xtream (no devuelve `user_info`). */
    data object NotXtream : ImportError

    /** El servidor rechazó el usuario o la contraseña de Xtream. */
    data object AuthFailed : ImportError

    /** La cuenta de Xtream no tiene contraseña guardada (p. ej. viene de una copia, D30); no se llama al servidor. */
    data object PasswordMissing : ImportError

    /** La cuenta de Xtream no está activa (caducada, desactivada...). [status] es el que informa el servidor. */
    data class AccountInactive(
        val status: String?,
    ) : ImportError

    data object Unknown : ImportError

    /** Forma compacta para guardarlo en la base de datos. */
    fun encode(): String =
        when (this) {
            InvalidUrl -> "invalid_url"
            Unreachable -> "unreachable"
            LocalNetworkDenied -> "local_network"
            is Http -> "http:$code"
            FileUnavailable -> "file_unavailable"
            Empty -> "empty"
            NotPlaylist -> "not_playlist"
            NotGuide -> "not_guide"
            NotXtream -> "not_xtream"
            AuthFailed -> "auth_failed"
            PasswordMissing -> "password_missing"
            is AccountInactive -> "inactive:${status.orEmpty()}"
            Unknown -> "unknown"
        }

    companion object {
        /** Errores sin datos, por su forma compacta. */
        private val FIXED: Map<String, ImportError> by lazy {
            listOf(
                InvalidUrl,
                Unreachable,
                LocalNetworkDenied,
                FileUnavailable,
                Empty,
                NotPlaylist,
                NotGuide,
                NotXtream,
                AuthFailed,
                PasswordMissing,
            ).associateBy { it.encode() }
        }

        fun decode(value: String?): ImportError? =
            when {
                value == null -> null
                value.startsWith("http:") -> Http(value.removePrefix("http:").toIntOrNull() ?: 0)
                value.startsWith("inactive:") -> AccountInactive(value.removePrefix("inactive:").ifEmpty { null })
                else -> FIXED[value] ?: Unknown
            }
    }
}

class ImportException(
    val error: ImportError,
    cause: Throwable? = null,
) : Exception(error.encode(), cause)
