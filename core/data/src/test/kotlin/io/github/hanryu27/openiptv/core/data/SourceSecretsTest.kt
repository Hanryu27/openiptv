package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.data.db.AccountUpdate
import io.github.hanryu27.openiptv.core.data.secret.KeystoreSecretStore
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.XtreamFormat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import javax.crypto.KeyGenerator
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La contraseña de Xtream va al almacén cifrado y nunca a la base de datos (REQ-NF-04). */
@RunWith(RobolectricTestRunner::class)
class SourceSecretsTest {
    private lateinit var env: TestEnv

    @Before
    fun setUp() {
        env = TestEnv()
    }

    @After
    fun tearDown() = env.close()

    private fun xtream(
        password: String? = "s3cret-pass",
        server: String = "http://xt.example.com:8080",
        user: String = "demo",
    ) = SourceDraft(
        type = SourceType.XTREAM,
        name = "Cuenta",
        location = server,
        username = user,
        password = password,
        outputFormat = XtreamFormat.TS,
    )

    /** Todo lo que hay en la fila de la fuente, como texto, para comprobar que la contraseña no aparece. */
    private suspend fun rowText(id: Long): String =
        env.database
            .sourceDao()
            .get(id)
            .toString()

    @Test
    fun `adding an Xtream source stores the password only in the secret store`() =
        runTest {
            val id = env.sources.add(xtream())

            val source = assertNotNull(env.sources.getSource(id))
            assertEquals(SourceType.XTREAM, source.type)
            assertEquals("demo", source.username)
            assertEquals(XtreamFormat.TS, source.outputFormat)
            val ref = assertNotNull(source.credentialRef)
            assertEquals("s3cret-pass", env.secrets.get(ref))
            assertFalse(rowText(id).contains("s3cret-pass"), "la contraseña no debe estar en Room")
            assertTrue(env.sources.hasPassword(source))
        }

    @Test
    fun `editing without a password keeps the stored one and a new password replaces it`() =
        runTest {
            val id = env.sources.add(xtream())
            val ref = assertNotNull(env.sources.getSource(id)?.credentialRef)

            env.sources.update(id, xtream(password = null, user = "demo"))
            assertEquals("s3cret-pass", env.secrets.get(ref))

            env.sources.update(id, xtream(password = "other-pass"))
            assertEquals("other-pass", env.secrets.get(ref))
            assertEquals(ref, env.sources.getSource(id)?.credentialRef, "la referencia no cambia")
        }

    @Test
    fun `changing the server or the credentials forgets the old account status`() =
        runTest {
            val id = env.sources.add(xtream())
            env.database.sourceDao().setAccount(
                AccountUpdate(id, "Active", 1_000L, false, 2, "m3u8,ts", "Europe/Madrid"),
            )
            assertNotNull(env.sources.getSource(id)?.account)

            env.sources.update(id, xtream(password = null))
            assertNotNull(env.sources.getSource(id)?.account, "sin cambios se conserva")

            env.sources.update(id, xtream(password = null, server = "http://other.example.com"))
            assertNull(env.sources.getSource(id)?.account)
        }

    @Test
    fun `deleting a source removes its secret`() =
        runTest {
            val id = env.sources.add(xtream())
            val ref = assertNotNull(env.sources.getSource(id)?.credentialRef)

            env.sources.delete(id)

            assertNull(env.secrets.get(ref))
        }

    @Test
    fun `M3U sources have no credential reference`() =
        runTest {
            val id = env.addUrlSource()
            assertNull(env.sources.getSource(id)?.credentialRef)
        }

    @Test
    fun `the draft never prints its password`() {
        assertFalse(xtream().toString().contains("s3cret-pass"))
    }

    @Test
    fun `the keystore store round trips, does not keep the clear text and survives a lost key`() {
        val context = RuntimeEnvironment.getApplication()
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = KeystoreSecretStore(context) { key }

        store.put("ref-1", "my-clear-secret")
        assertEquals("my-clear-secret", store.get("ref-1"))
        store.put("ref-1", "changed")
        assertEquals("changed", store.get("ref-1"))

        val raw = context.getSharedPreferences("secrets", 0).getString("ref-1", null)
        assertNotNull(raw)
        assertFalse(raw.contains("changed"))

        context
            .getSharedPreferences("secrets", 0)
            .edit()
            .putString("ref-2", "not-base64-!!")
            .commit()
        assertNull(store.get("ref-2"))
        assertNull(store.get("missing"))

        store.remove("ref-1")
        assertNull(store.get("ref-1"))

        // Con otra clave (p. ej. la del Keystore se perdió) el secreto deja de poder descifrarse, sin lanzar nada.
        store.put("ref-3", "another")
        val lost = KeystoreSecretStore(context) { KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() }
        assertNull(lost.get("ref-3"))
    }
}
