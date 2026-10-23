package io.github.hanryu27.openiptv.core.data.secret

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [SecretStore] con AES-256-GCM. La clave vive en el Android Keystore y no sale de él; los secretos cifrados (vector
 * de inicialización + texto cifrado, en Base64) se guardan en un fichero de preferencias privado de la app, que
 * queda fuera de las copias de seguridad (`allowBackup="false"`): sin la clave de este dispositivo no valdrían.
 *
 * [key] da la clave de cifrado; en la app es la del Keystore y las pruebas pasan una clave en memoria.
 */
@Singleton
class KeystoreSecretStore internal constructor(
    context: Context,
    private val key: () -> SecretKey,
) : SecretStore {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(context, ::keystoreKey)

    private val preferences: SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    @Synchronized
    override fun put(
        ref: String,
        secret: String,
    ) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        val stored = Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
        preferences.edit(commit = true) { putString(ref, stored) }
    }

    @Synchronized
    override fun get(ref: String): String? {
        val stored = preferences.getString(ref, null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher =
                Cipher.getInstance(TRANSFORMATION).apply {
                    init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
                }
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    @Synchronized
    override fun remove(ref: String) {
        preferences.edit { remove(ref) }
    }

    private companion object {
        const val FILE = "secrets"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val IV_BYTES = 12
    }
}

private const val ANDROID_KEYSTORE = "AndroidKeyStore"
private const val KEY_ALIAS = "openiptv.secrets.v1"
private const val KEY_BITS = 256

/** La clave del Android Keystore; se crea la primera vez. */
private fun keystoreKey(): SecretKey {
    val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    return KeyGenerator
        .getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        .apply {
            init(
                KeyGenParameterSpec
                    .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BITS)
                    .build(),
            )
        }.generateKey()
}
