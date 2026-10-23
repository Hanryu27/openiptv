package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.data.db.EpgChannelEntity
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Importación de la guía XMLTV, emparejado con los canales y consultas «ahora / a continuación». */
@RunWith(RobolectricTestRunner::class)
class EpgTest {
    private lateinit var env: TestEnv

    @Before
    fun setUp() {
        env = TestEnv()
    }

    @After
    fun tearDown() = env.close()

    private fun guideBytes(name: String = "guide.xml") =
        checkNotNull(javaClass.getResourceAsStream("/xmltv/$name")) { "falta $name" }.readBytes()

    private val epgUrl = "https://epg.example.com/guide.xml.gz"

    private fun gzip(bytes: ByteArray) =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

    /** Lista con cuatro canales: por tvg-id, por tvg-id en otras mayúsculas, por nombre y sin emparejar. */
    private val list =
        """
        #EXTM3U url-tvg="$epgUrl"
        #EXTINF:-1 tvg-id="la1.es" group-title="G",La 1 HD
        http://h/1
        #EXTINF:-1 tvg-id="canal2.es" group-title="G",Canal Dos
        http://h/2
        #EXTINF:-1 group-title="G",Canal Tres
        http://h/3
        #EXTINF:-1 tvg-id="x.es" group-title="G",Sin guía
        http://h/4
        """.trimIndent()

    private suspend fun listSource(): Long {
        val id = env.addUrlSource()
        env.opener.reply = Reply.Content(list)
        env.sources.refresh(id).getOrThrow()
        env.epgOpener.replies[epgUrl] = gzip(guideBytes())
        return id
    }

    private suspend fun channels(id: Long): Map<String, Channel> =
        env.channels
            .observeAllChannels(id)
            .first()
            .associateBy { it.name }

    @Test
    fun `the url of the guide is taken from the list header`() =
        runTest {
            val id = listSource()
            assertEquals(listOf(epgUrl), env.sources.getSource(id)?.detectedEpgUrls)
            assertEquals(listOf(id), env.guides.enqueued, "refreshing a list with guide schedules its import")
        }

    @Test
    fun `imports the guide, keeps only matching channels and the window of days`() =
        runTest {
            val id = listSource()

            val count = env.epgImporter.import(id).getOrThrow()

            // La 1: Hace 24 horas (aún toca la ventana), Anterior, Telediario y Cine; Canal 2; Otro.
            // Fuera: Dentro de 10 días (más allá de +7 días) y el canal que nadie tiene.
            assertEquals(6, count)
            val epgChannels = env.database.epgDao().channelsOf(id)
            assertEquals(setOf("la1.es", "CANAL2.ES", "otro.es"), epgChannels.map { it.xmltvId }.toSet())
            assertEquals(6, env.database.epgDao().countProgrammes(id))
            val source = assertNotNull(env.sources.getSource(id))
            assertEquals(FakeClock.DEFAULT_NOW, source.epgRefreshedAt)
            assertNull(source.epgError)
        }

    @Test
    fun `channels are matched by id, by id ignoring case and by name`() =
        runTest {
            val id = listSource()
            env.epgImporter.import(id).getOrThrow()

            val byName = channels(id)
            assertNotNull(byName.getValue("La 1 HD").epgChannelId, "tvg-id exacto")
            assertNotNull(byName.getValue("Canal Dos").epgChannelId, "tvg-id sin distinguir mayúsculas")
            assertNotNull(byName.getValue("Canal Tres").epgChannelId, "por el nombre «Canal Tres» de otro canal")
            assertNull(byName.getValue("Sin guía").epgChannelId)
        }

    @Test
    fun `now and next come from the guide and update with the clock`() =
        runTest {
            val id = listSource()
            env.epgImporter.import(id).getOrThrow()
            val la1 = channels(id).getValue("La 1 HD")

            val now =
                env.epg
                    .observeNowNext(listOf(la1))
                    .first()
                    .getValue(la1.id)
            assertEquals("Telediario", now.now?.title)
            assertEquals("Informativo.", now.now?.description)
            assertEquals("Cine", now.next?.title)
            // 12:00 en un programa de 11:30 a 13:00: un tercio.
            assertEquals(1f / 3f, now.now?.progress(env.clock.millis) ?: 0f, 0.001f)

            env.clock.millis += TimeUnit.MINUTES.toMillis(90)
            val later =
                env.epg
                    .observeNowNext(listOf(la1))
                    .first()
                    .getValue(la1.id)
            assertEquals("Cine", later.now?.title)
            assertNull(later.next)

            env.clock.millis += TimeUnit.HOURS.toMillis(5)
            assertTrue(
                env.epg
                    .observeNowNext(listOf(la1))
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `a channel without guide gets no entry`() =
        runTest {
            val id = listSource()
            env.epgImporter.import(id).getOrThrow()
            val without = channels(id).getValue("Sin guía")

            assertTrue(
                env.epg
                    .observeNowNext(listOf(without))
                    .first()
                    .isEmpty(),
            )
            assertNull(env.epg.observeNowNext(without).first())
        }

    @Test
    fun `tvg-shift moves the guide of a channel`() =
        runTest {
            val id = env.addUrlSource()
            env.opener.reply =
                Reply.Content(
                    "#EXTM3U url-tvg=\"$epgUrl\"\n" +
                        "#EXTINF:-1 tvg-id=\"la1.es\" tvg-shift=\"1\" group-title=\"G\",La 1 +1\nhttp://h/1\n" +
                        "#EXTINF:-1 tvg-id=\"la1.es\" group-title=\"G\",La 1\nhttp://h/2\n",
                )
            env.sources.refresh(id).getOrThrow()
            env.epgOpener.replies[epgUrl] = guideBytes()
            env.epgImporter.import(id).getOrThrow()
            val byName = channels(id)

            assertEquals(60, byName.getValue("La 1 +1").epgShiftMinutes)
            val result = env.epg.observeNowNext(byName.values.toList()).first()
            // Con +1 h las 12:00 ven lo que sin desfase sería a las 11:00: «Anterior» (10:00-11:30) +1 h = 11:00-12:30.
            assertEquals("Anterior", result.getValue(byName.getValue("La 1 +1").id).now?.title)
            assertEquals("Telediario", result.getValue(byName.getValue("La 1").id).now?.title)
            val shifted = result.getValue(byName.getValue("La 1 +1").id).now
            assertEquals(TimeUnit.MINUTES.toMillis(90), (shifted?.stopMillis ?: 0) - (shifted?.startMillis ?: 0))
        }

    @Test
    fun `the manual guide url wins over the one in the list`() =
        runTest {
            val id = listSource()
            env.sources.update(
                id,
                SourceDraft(
                    SourceType.M3U_URL,
                    "Test",
                    "https://example.com/list.m3u",
                    epgUrl = "https://mine.example/e.xml",
                ),
            )
            env.epgOpener.replies["https://mine.example/e.xml"] = guideBytes()

            env.epgImporter.import(id).getOrThrow()

            assertEquals(listOf("https://mine.example/e.xml"), env.epgOpener.opened)
        }

    @Test
    fun `several guide urls are merged and one failing does not stop the rest`() =
        runTest {
            val id = listSource()
            env.sources.update(
                id,
                SourceDraft(
                    SourceType.M3U_URL,
                    "Test",
                    "https://example.com/list.m3u",
                    epgUrl = "https://down.example/a.xml, https://ok.example/b.xml",
                ),
            )
            env.epgOpener.replies["https://ok.example/b.xml"] = guideBytes()

            val count = env.epgImporter.import(id).getOrThrow()

            assertEquals(6, count)
            assertEquals(listOf("https://down.example/a.xml", "https://ok.example/b.xml"), env.epgOpener.opened)
        }

    @Test
    fun `a failing import keeps the previous guide and records the error`() =
        runTest {
            val id = listSource()
            env.epgImporter.import(id).getOrThrow()

            env.epgOpener.replies.clear()
            val result = env.epgImporter.import(id)

            assertTrue(result.isFailure)
            assertEquals(ImportError.Unreachable, env.sources.getSource(id)?.epgError)
            assertEquals(6, env.database.epgDao().countProgrammes(id))
            assertNotNull(channels(id).getValue("La 1 HD").epgChannelId)
            assertEquals(
                FakeClock.DEFAULT_NOW,
                env.sources.getSource(id)?.epgRefreshedAt,
                "the date of the last good import stays",
            )
        }

    @Test
    fun `content that is not a guide is rejected and keeps the previous guide`() =
        runTest {
            val id = listSource()
            env.epgImporter.import(id).getOrThrow()

            env.clock.millis += 1_000
            env.epgOpener.replies[epgUrl] = "<html><body>nope</body></html>".toByteArray()
            assertTrue(env.epgImporter.import(id).isFailure)
            assertEquals(ImportError.NotGuide, env.sources.getSource(id)?.epgError)

            env.epgOpener.replies[epgUrl] = "this is not xml at all".toByteArray()
            assertTrue(env.epgImporter.import(id).isFailure)
            assertEquals(6, env.database.epgDao().countProgrammes(id))
        }

    @Test
    fun `a second import replaces the first one`() =
        runTest {
            val id = listSource()
            env.epgImporter.import(id).getOrThrow()
            env.clock.millis += 1_000

            env.epgImporter.import(id).getOrThrow()

            assertEquals(
                3,
                env.database
                    .epgDao()
                    .channelsOf(id)
                    .size,
            )
            assertEquals(6, env.database.epgDao().countProgrammes(id))
        }

    @Test
    fun `refreshing the list keeps the links to the guide`() =
        runTest {
            val id = listSource()
            env.epgImporter.import(id).getOrThrow()

            env.opener.reply = Reply.Content(list)
            env.sources.refresh(id).getOrThrow()

            assertNotNull(channels(id).getValue("La 1 HD").epgChannelId)
        }

    @Test
    fun `deleting the source removes its guide`() =
        runTest {
            val id = listSource()
            env.epgImporter.import(id).getOrThrow()

            env.sources.delete(id)

            assertTrue(
                env.database
                    .epgDao()
                    .channelsOf(id)
                    .isEmpty(),
            )
            assertEquals(0, env.database.epgDao().countProgrammes(id))
        }

    @Test
    fun `programmes of a channel come back in order for the grid`() =
        runTest {
            val id = listSource()
            env.epgImporter.import(id).getOrThrow()
            val la1 = channels(id).getValue("La 1 HD")

            val titles =
                env.epg
                    .programmes(
                        la1,
                        FakeClock.DEFAULT_NOW - TimeUnit.HOURS.toMillis(3),
                        FakeClock.DEFAULT_NOW + TimeUnit.HOURS.toMillis(3),
                    ).map { it.title }

            assertEquals(listOf("Anterior", "Telediario", "Cine"), titles)
        }

    @Test
    fun `a source without any guide url is not imported`() =
        runTest {
            val id = env.addUrlSource()
            env.opener.reply = Reply.Content(playlist(Triple("Canal", "http://h/1", "G")))
            env.sources.refresh(id).getOrThrow()

            assertTrue(env.guides.enqueued.isEmpty())
            assertEquals(0, env.epgImporter.import(id).getOrThrow())
            assertTrue(env.epgOpener.opened.isEmpty())
        }

    @Test
    fun `an Xtream account imports xmltv from its server`() =
        runTest {
            env.xtreamOpener.api[null] = """{"user_info":{"auth":1,"status":"Active"}}"""
            env.xtreamOpener.api["get_live_categories"] = """[{"category_id":"1","category_name":"Cine"}]"""
            env.xtreamOpener.api["get_live_streams"] =
                """[{"name":"La 1","stream_id":1,"epg_channel_id":"la1.es","category_id":"1"}]"""
            env.xtreamOpener.guide = String(guideBytes())
            val id =
                env.sources.add(
                    SourceDraft(SourceType.XTREAM, "X", "http://xt.example.com", username = "u", password = "p"),
                )
            env.sources.refresh(id).getOrThrow()
            assertEquals(listOf(id), env.guides.enqueued)

            env.epgImporter.import(id).getOrThrow()

            val channel =
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .single()
            assertNotNull(channel.epgChannelId)
            assertEquals(
                "Telediario",
                env.epg
                    .observeNowNext(channel)
                    .first()
                    ?.now
                    ?.title,
            )
        }

    @Test
    fun `matching ignores quality tags and accents`() =
        runTest {
            val id = env.addUrlSource()
            env.opener.reply =
                Reply.Content(
                    playlist(Triple("Película FHD", "http://h/1", "G"), Triple("Telecinco HD", "http://h/2", "G")),
                )
            env.sources.refresh(id).getOrThrow()
            val epgId =
                env.database
                    .epgDao()
                    .insertChannels(
                        listOf(
                            EpgChannelEntity(sourceId = id, xmltvId = "p1", displayName = "Pelicula\nCine", batch = 1),
                        ),
                    ).single()
            env.database.epgDao().insertChannels(
                listOf(EpgChannelEntity(sourceId = id, xmltvId = "t5", displayName = "Telecinco", batch = 1)),
            )

            env.linker.relink(id)

            val byName = channels(id)
            assertEquals(epgId, byName.getValue("Película FHD").epgChannelId)
            assertNotNull(byName.getValue("Telecinco HD").epgChannelId)
            assertFalse(byName.getValue("Telecinco HD").epgChannelId == epgId)
        }
}
