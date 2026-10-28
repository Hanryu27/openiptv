package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.model.BackupError
import io.github.hanryu27.openiptv.core.model.BackupException
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.XtreamFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Copia de seguridad: exportar e importar fuentes, favoritos y ajustes (REQ-NF-06). */
@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private lateinit var source: TestEnv
    private lateinit var target: TestEnv

    @Before
    fun setUp() {
        source = TestEnv()
        target = TestEnv()
    }

    @After
    fun tearDown() {
        source.close()
        target.close()
    }

    private val list =
        playlist(
            Triple("La 1", "http://h/1", "Nacionales"),
            Triple("La 2", "http://h/2", "Nacionales"),
            Triple("Eurosport", "http://h/3", "Deportes"),
        )

    /** Una fuente M3U con favoritos y un grupo oculto, y una cuenta Xtream con contraseña. */
    private suspend fun populate(env: TestEnv): Pair<Long, Long> {
        val m3u =
            env.sources.add(
                SourceDraft(
                    SourceType.M3U_URL,
                    "Mi lista",
                    "https://example.com/list.m3u",
                    userAgent = "Agente/1",
                    referer = "https://r.example/",
                    refreshInterval = RefreshInterval.HOURS_12,
                    epgUrl = "https://epg.example/g.xml",
                ),
            )
        env.opener.reply = Reply.Content(list)
        env.sources.refresh(m3u).getOrThrow()
        val channels =
            env.channels
                .observeAllChannels(m3u)
                .first()
                .associateBy { it.name }
        env.favorites.toggle(channels.getValue("Eurosport"))
        env.favorites.toggle(channels.getValue("La 1"))
        env.channels.setGroupHidden(m3u, "Deportes", true)
        val xtream =
            env.sources.add(
                SourceDraft(
                    SourceType.XTREAM,
                    "Cuenta",
                    "http://xt.example.com:8080",
                    username = "demo",
                    password = "s3cret-pass",
                    outputFormat = XtreamFormat.TS,
                ),
            )
        env.settings.setActiveSourceId(xtream)
        env.settings.setAudioOnlyByDefault(true)
        return m3u to xtream
    }

    private suspend fun exported(env: TestEnv): String =
        ByteArrayOutputStream().also { env.backup.export(it, now = 1_000L) }.toString(Charsets.UTF_8)

    @Test
    fun `the backup never contains the Xtream password`() =
        runTest {
            populate(source)

            val json = exported(source)

            assertFalse(json.contains("s3cret-pass"))
            assertTrue(json.contains("\"username\": \"demo\""))
            assertTrue(json.contains("\"version\": 1"))
        }

    @Test
    fun `a backup restores sources, favorites in order, hidden groups and settings`() =
        runTest {
            populate(source)
            val json = exported(source)

            val summary = target.backup.import(ByteArrayInputStream(json.toByteArray()))

            assertEquals(2, summary.sourcesAdded)
            assertEquals(1, summary.accountsNeedingPassword, "solo la cuenta Xtream pide contraseña")
            assertEquals(0, summary.sourcesAlreadyThere)
            assertEquals(2, summary.favoritesAdded)
            val sources = target.sources.observeSources().first()
            val m3u = sources.first { it.type == SourceType.M3U_URL }
            assertEquals("Mi lista", m3u.name)
            assertEquals("Agente/1", m3u.userAgent)
            assertEquals("https://r.example/", m3u.referer)
            assertEquals(RefreshInterval.HOURS_12, m3u.refreshInterval)
            assertEquals("https://epg.example/g.xml", m3u.epgUrl)
            val xtream = sources.first { it.type == SourceType.XTREAM }
            assertEquals("demo", xtream.username)
            assertEquals(XtreamFormat.TS, xtream.outputFormat)
            assertFalse(target.sources.hasPassword(xtream), "la contraseña hay que volver a escribirla")
            assertEquals(xtream.id, target.settings.activeSourceId.first())
            assertTrue(target.settings.audioOnlyByDefault.first())

            // Al descargar la lista, los favoritos reaparecen en su orden y el grupo sigue oculto.
            target.opener.reply = Reply.Content(list)
            target.sources.refresh(m3u.id).getOrThrow()
            assertEquals(
                listOf("Eurosport", "La 1"),
                target.favorites
                    .observe()
                    .first()
                    .map { it.name },
            )
            assertTrue(
                target.channels
                    .observeGroups(m3u.id)
                    .first()
                    .first { it.title == "Deportes" }
                    .hidden,
            )
        }

    @Test
    fun `importing twice does not duplicate anything`() =
        runTest {
            populate(source)
            val json = exported(source)

            target.backup.import(ByteArrayInputStream(json.toByteArray()))
            val second = target.backup.import(ByteArrayInputStream(json.toByteArray()))

            assertEquals(0, second.sourcesAdded)
            assertEquals(2, second.sourcesAlreadyThere)
            assertEquals(0, second.favoritesAdded)
            assertTrue(second.newSourceIds.isEmpty())
            assertEquals(
                2,
                target.sources
                    .observeSources()
                    .first()
                    .size,
            )
            assertEquals(
                2,
                target.database
                    .favoriteDao()
                    .getAll()
                    .size,
            )
        }

    @Test
    fun `importing adds to what is already there and keeps the existing favorites first`() =
        runTest {
            val (m3u, _) = populate(source)
            val json = exported(source)
            val mine =
                target.sources.add(
                    SourceDraft(SourceType.M3U_URL, "Ya existente", "https://otro.example.com/x.m3u"),
                )
            target.opener.reply = Reply.Content(playlist(Triple("Otro", "http://h/9", "G")))
            target.sources.refresh(mine).getOrThrow()
            target.favorites.toggle(
                target.channels
                    .observeAllChannels(mine)
                    .first()
                    .single(),
            )

            target.backup.import(ByteArrayInputStream(json.toByteArray()))

            assertEquals(
                3,
                target.sources
                    .observeSources()
                    .first()
                    .size,
            )
            assertEquals(
                3,
                target.database
                    .favoriteDao()
                    .getAll()
                    .size,
            )
            assertEquals(
                0,
                target.database
                    .favoriteDao()
                    .getAll()
                    .first()
                    .position,
            )
            assertNotNull(source.sources.getSource(m3u))
        }

    @Test
    fun `an empty database exports and imports as an empty backup`() =
        runTest {
            val json = exported(source)

            val summary = target.backup.import(ByteArrayInputStream(json.toByteArray()))

            assertEquals(0, summary.sourcesAdded)
            assertTrue(
                target.sources
                    .observeSources()
                    .first()
                    .isEmpty(),
            )
            assertNull(target.settings.activeSourceId.first())
        }

    @Test
    fun `files that are not a backup are rejected`() =
        runTest {
            fun load(text: String) = ByteArrayInputStream(text.toByteArray())
            for (text in listOf("", "no es json", "[1,2]", "{\"app\":\"otra\",\"version\":1}", "{\"sources\":5}")) {
                val e = assertFailsWith<BackupException>(text) { target.backup.import(load(text)) }
                assertEquals(BackupError.NOT_A_BACKUP, e.error)
            }
        }

    @Test
    fun `a backup from a newer version is rejected without touching the data`() =
        runTest {
            val e =
                assertFailsWith<BackupException> {
                    target.backup.import(ByteArrayInputStream("{\"app\":\"openiptv\",\"version\":99}".toByteArray()))
                }

            assertEquals(BackupError.UNSUPPORTED_VERSION, e.error)
            assertTrue(
                target.sources
                    .observeSources()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `unknown source types and unknown fields are skipped`() =
        runTest {
            val json =
                """
                {"app":"openiptv","version":1,"futuro":true,
                 "sources":[
                   {"type":"HOLOGRAMA","name":"x","location":"y"},
                   {"type":"M3U_URL","name":"Buena","location":"https://example.com/a.m3u","nuevo":1}],
                 "favorites":[{"source":0,"key":"k"},{"source":1,"key":"k2"}]}
                """.trimIndent()

            val summary = target.backup.import(ByteArrayInputStream(json.toByteArray()))

            assertEquals(1, summary.sourcesAdded)
            assertEquals(0, summary.accountsNeedingPassword)
            assertEquals(1, summary.favoritesAdded, "el favorito de la fuente desconocida se descarta")
            assertEquals(
                "Buena",
                target.sources
                    .observeSources()
                    .first()
                    .single()
                    .name,
            )
        }
}
