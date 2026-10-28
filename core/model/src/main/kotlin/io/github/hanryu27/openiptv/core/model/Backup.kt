package io.github.hanryu27.openiptv.core.model

/** Por qué no se pudo leer una copia de seguridad. */
enum class BackupError {
    /** El fichero no es una copia de OpenIPTV (no es JSON o no tiene su estructura). */
    NOT_A_BACKUP,

    /** La copia viene de una versión más nueva de la app que no sabemos leer. */
    UNSUPPORTED_VERSION,
}

class BackupException(
    val error: BackupError,
    cause: Throwable? = null,
) : Exception(error.name, cause)

/** Qué hizo una importación (REQ-NF-06). [newSourceIds] son las fuentes creadas, que aún no tienen canales. */
data class BackupSummary(
    val sourcesAdded: Int,
    val sourcesAlreadyThere: Int,
    val favoritesAdded: Int,
    val newSourceIds: List<Long>,
    /** Cuentas Xtream creadas: no llevan contraseña y hay que escribirla al editarlas. */
    val accountsNeedingPassword: Int = 0,
)

/** Resultado de exportar o importar una copia de seguridad (REQ-NF-06). */
sealed interface BackupMessage {
    data object Exported : BackupMessage

    data class Imported(
        val summary: BackupSummary,
    ) : BackupMessage

    /** [error] es el motivo si el fichero no era una copia válida; `null` para cualquier otro fallo de lectura. */
    data class Failed(
        val error: BackupError?,
    ) : BackupMessage
}
