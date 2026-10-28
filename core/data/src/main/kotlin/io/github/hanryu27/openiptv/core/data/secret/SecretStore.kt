package io.github.hanryu27.openiptv.core.data.secret

/**
 * Guarda secretos (la contraseña de una cuenta Xtream) cifrados. Una fuente solo conserva la referencia
 * (`credentialRef`); el valor nunca va a Room ni a los logs (REQ-NF-04).
 */
interface SecretStore {
    fun put(
        ref: String,
        secret: String,
    )

    /** El secreto, o `null` si no existe o ya no se puede descifrar (clave invalidada, datos dañados). */
    fun get(ref: String): String?

    fun remove(ref: String)
}
