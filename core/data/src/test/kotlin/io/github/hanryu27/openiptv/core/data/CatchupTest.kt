package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.data.repo.StreamUrlResolver
import io.github.hanryu27.openiptv.core.model.CatchupRequest
import io.github.hanryu27.openiptv.core.model.CatchupWindow
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.canCatchUp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Catch-up (REQ-PLAY-09): qué canales lo admiten y cómo se construye la URL de cada tipo. */
@RunWith(RobolectricTestRunner::class)
class CatchupTest {
    private lateinit var env: TestEnv

    @Before
    fun setUp() {
        env = TestEnv()
    }

    @After
    fun tearDown() = env.close()

    private val start = Instant.parse("2026-10-22T18:30:00Z").toEpochMilli()
    private val stop = start + TimeUnit.HOURS.toMillis(1)
    private val now = stop + TimeUnit.MINUTES.toMillis(30)
    private val window = CatchupWindow(start, stop, now)

    private fun resource(name: String) =
        checkNotNull(javaClass.getResourceAsStream("/xtream/$name")) { "falta $name" }.bufferedReader().readText()

    private suspend fun importM3u(text: String): Pair<Long, Map<String, Channel>> {
        val id = env.addUrlSource()
        env.opener.reply = Reply.Content(text)
        env.sources.refresh(id).getOrThrow()
        return id to
            env.channels
                .observeAllChannels(id)
                .first()
                .associateBy { it.name }
    }

    @Test
    fun `channel attributes and the header defaults end up on the channels`() =
        runTest {
            val (_, channels) =
                importM3u(
                    "#EXTM3U catchup=\"append\" catchup-days=\"3\" catchup-source=\"?utc={utc}\"\n" +
                        "#EXTINF:-1 catchup=\"shift\" catchup-days=\"7\" group-title=\"G\",Propio\nhttp://h/1\n" +
                        "#EXTINF:-1 group-title=\"G\",Heredado\nhttp://h/2\n" +
                        "#EXTINF:-1 catchup-source=\"http://h/arc?s={utc}\" group-title=\"G\",Solo plantilla\n" +
                        "http://h/3\n",
                )

            assertEquals("shift", channels.getValue("Propio").catchupType)
            assertEquals(7, channels.getValue("Propio").catchupDays)
            assertEquals("append", channels.getValue("Heredado").catchupType)
            assertEquals(3, channels.getValue("Heredado").catchupDays)
            assertEquals("?utc={utc}", channels.getValue("Heredado").catchupSource)
            assertEquals("append", channels.getValue("Solo plantilla").catchupType, "la cabecera manda sobre «default»")
        }

    @Test
    fun `a template without a type is the default type when the header has none`() =
        runTest {
            val (_, channels) =
                importM3u(
                    "#EXTM3U\n#EXTINF:-1 catchup-source=\"http://h/arc?s={utc}\" group-title=\"G\",Canal\nhttp://h/1\n",
                )

            assertEquals("default", channels.getValue("Canal").catchupType)
        }

    @Test
    fun `M3U channels resolve their catch-up URL from their live URL`() =
        runTest {
            val (id, channels) =
                importM3u(
                    "#EXTM3U\n" +
                        "#EXTINF:-1 catchup=\"append\" catchup-source=\"?utc={utc}&lutc={lutc}\" " +
                        "group-title=\"G\",Anexo\n" +
                        "http://h/1.m3u8\n" +
                        "#EXTINF:-1 catchup=\"shift\" group-title=\"G\",Shift\nhttp://h/2.m3u8\n" +
                        "#EXTINF:-1 group-title=\"G\",Sin catch-up\nhttp://h/3.m3u8\n",
                )
            val source = assertNotNull(env.sources.getSource(id))
            val resolver = StreamUrlResolver(env.secrets)
            val startSeconds = start / 1000
            val nowSeconds = now / 1000

            assertEquals(
                "http://h/1.m3u8?utc=$startSeconds&lutc=$nowSeconds",
                resolver.resolveCatchup(channels.getValue("Anexo"), source, window),
            )
            assertEquals(
                "http://h/2.m3u8?utc=$startSeconds&lutc=$nowSeconds",
                resolver.resolveCatchup(channels.getValue("Shift"), source, window),
            )
            assertNull(resolver.resolveCatchup(channels.getValue("Sin catch-up"), source, window))
        }

    @Test
    fun `an Xtream account stores its time zone and builds timeshift URLs with the password`() =
        runTest {
            env.xtreamOpener.api[null] = resource("account-ok.json")
            env.xtreamOpener.api["get_live_categories"] = resource("categories.json")
            env.xtreamOpener.api["get_live_streams"] = resource("live-streams.json")
            val id =
                env.sources.add(
                    SourceDraft(
                        SourceType.XTREAM,
                        "X",
                        "http://xt.example.com",
                        username = "demo",
                        password = "s3cret-pass",
                    ),
                )
            env.sources.refresh(id).getOrThrow()
            val source = assertNotNull(env.sources.getSource(id))
            val laUno =
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .first { it.name == "La 1 HD" }
            val resolver = StreamUrlResolver(env.secrets)

            assertEquals("Europe/Madrid", source.account?.timezone)
            assertEquals("xtream", laUno.catchupType)
            assertEquals(3, laUno.catchupDays)
            // Madrid va dos horas por delante de UTC el 22 de octubre: 18:30 UTC son las 20:30 del servidor.
            assertEquals(
                "http://xt.example.com/timeshift/demo/s3cret-pass/60/2026-10-22:20-30/101.ts",
                resolver.resolveCatchup(laUno, source, window),
            )
            val noArchive =
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .first { it.name == "Deportes 1" }
            assertNull(resolver.resolveCatchup(noArchive, source, window), "sin tv_archive no hay catch-up")

            env.secrets.remove(assertNotNull(source.credentialRef))
            assertNull(resolver.resolveCatchup(laUno, source, window))
        }

    @Test
    fun `without a known time zone the server time is taken as UTC`() =
        runTest {
            env.xtreamOpener.api[null] = """{"user_info":{"auth":1,"status":"Active"}}"""
            env.xtreamOpener.api["get_live_categories"] = "[]"
            env.xtreamOpener.api["get_live_streams"] =
                """[{"name":"Canal","stream_id":5,"tv_archive":1,"tv_archive_duration":2}]"""
            val id =
                env.sources.add(
                    SourceDraft(SourceType.XTREAM, "X", "http://xt.example.com", username = "u", password = "p"),
                )
            env.sources.refresh(id).getOrThrow()
            val source = assertNotNull(env.sources.getSource(id))
            val channel =
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .single()

            assertNull(source.account?.timezone)
            assertEquals(
                "http://xt.example.com/timeshift/u/p/60/2026-10-22:18-30/5.ts",
                StreamUrlResolver(env.secrets).resolveCatchup(channel, source, window),
            )
        }

    @Test
    fun `a channel can be caught up only inside its archive and once the programme started`() {
        val channel =
            Channel(
                id = 1,
                sourceId = 1,
                streamUrl = "http://h/1",
                name = "Canal",
                catchupType = "append",
                catchupDays = 2,
                stableKey = "k",
            )
        val day = TimeUnit.DAYS.toMillis(1)

        assertTrue(channel.canCatchUp(now - day, now))
        assertFalse(channel.canCatchUp(now - 3 * day, now))
        assertFalse(channel.canCatchUp(now + 1000, now))
        assertFalse(channel.copy(catchupType = null).canCatchUp(now - 1000, now))
    }

    @Test
    fun `requests travel as ids and are rebuilt`() {
        val request = CatchupRequest(42, start, stop, "Telediario", "https://e/x.png")

        assertEquals("catchup:42:$start:$stop", request.mediaId)
        assertEquals(request.copy(title = "", artworkUrl = null), CatchupRequest.parse(request.mediaId))
        assertNull(CatchupRequest.parse("42"))
        assertNull(CatchupRequest.parse("catchup:42:1"))
        assertNull(CatchupRequest.parse("catchup:x:1:2"))
        assertTrue(CatchupRequest.isCatchup(request.mediaId))
        assertFalse(CatchupRequest.isCatchup("vod:MOVIE:1:2:mp4"))
    }
}
