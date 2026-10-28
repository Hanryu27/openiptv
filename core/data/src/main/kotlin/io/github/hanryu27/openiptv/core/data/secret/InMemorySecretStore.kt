package io.github.hanryu27.openiptv.core.data.secret

import java.util.concurrent.ConcurrentHashMap

/** [SecretStore] en memoria, sin cifrar: solo para pruebas (Robolectric no tiene Android Keystore). */
class InMemorySecretStore : SecretStore {
    private val values = ConcurrentHashMap<String, String>()

    override fun put(
        ref: String,
        secret: String,
    ) {
        values[ref] = secret
    }

    override fun get(ref: String): String? = values[ref]

    override fun remove(ref: String) {
        values.remove(ref)
    }
}
